package edu.internet2.middleware.grouper.app.config.check.provisioning;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;

import edu.internet2.middleware.grouper.app.config.check.ConfigurationCheckResult;
import edu.internet2.middleware.grouper.app.config.check.ConfigurationCheckSeverity;
import edu.internet2.middleware.grouper.app.config.check.GrouperConfigurationCheck;
import edu.internet2.middleware.grouper.app.google.GrouperGoogleApiCommands;
import edu.internet2.middleware.grouper.app.google.GrouperGoogleProvisioner;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderConfig;
import edu.internet2.middleware.grouper.cfg.dbConfig.ConfigFileName;
import edu.internet2.middleware.grouper.util.GrouperUtil;

/**
 * A Google external system can be set to request only a read-only user scope
 * (grouper.googleConnector.&lt;configId&gt;.directoryScopes without admin.directory.user), for sites that
 * manage only groups and memberships from Grouper.  A Google provisioner on that external system that
 * inserts, updates, or deletes users will get 403s from Google, so warn for each such provisioner.
 */
public class GoogleDirectoryUserScopeConfigurationCheck extends GrouperConfigurationCheck {

  /**
   * matches provisioner.&lt;configId&gt;.class, group 1 is the provisioner config id
   */
  private static final Pattern CLASS_PATTERN = Pattern.compile("^provisioner\\.([^.]+)\\.class$");

  @Override
  public String getName() {
    return "googleDirectoryUserScope";
  }

  @Override
  public List<ConfigurationCheckResult> checkConfiguration() {

    List<ConfigurationCheckResult> results = new ArrayList<ConfigurationCheckResult>();

    GrouperLoaderConfig config = GrouperLoaderConfig.retrieveConfig();
    Map<String, String> classProperties = config.propertiesMap(CLASS_PATTERN);

    for (String classPropertyName : classProperties.keySet()) {

      // only Google provisioners
      if (!GrouperGoogleProvisioner.class.getName().equals(StringUtils.trim(classProperties.get(classPropertyName)))) {
        continue;
      }

      Matcher matcher = CLASS_PATTERN.matcher(classPropertyName);
      if (!matcher.matches()) {
        continue;
      }
      String provisionerConfigId = matcher.group(1);
      String prefix = "provisioner." + provisionerConfigId + ".";

      if (!changesEntities(config, prefix)) {
        continue;
      }

      String externalSystemConfigId = config.propertyValueString(prefix + "googleExternalSystemConfigId");
      if (StringUtils.isBlank(externalSystemConfigId)) {
        // the provisioner's own validation reports a missing external system
        continue;
      }

      String scopes = GrouperGoogleApiCommands.directoryScopes(externalSystemConfigId);
      if (GrouperGoogleApiCommands.scopesIncludeDirectoryUserWrite(scopes)) {
        continue;
      }

      String scopesPropertyName = "grouper.googleConnector." + externalSystemConfigId + ".directoryScopes";

      results.add(new ConfigurationCheckResult(ConfigurationCheckSeverity.WARNING, this.getName(),
          ConfigFileName.GROUPER_PROPERTIES, scopesPropertyName, scopes,
          "Google provisioner '" + provisionerConfigId + "' inserts, updates, or deletes users, but its external system '"
              + externalSystemConfigId + "' does not request the " + GrouperGoogleApiCommands.DIRECTORY_USER_SCOPE
              + " scope, so Google will reject user changes with 403 errors.",
          "Either add " + GrouperGoogleApiCommands.DIRECTORY_USER_SCOPE + " to " + scopesPropertyName
              + " (and to the domain-wide delegation grant in Google), or turn off entity insert/update/delete on provisioner '"
              + provisionerConfigId + "'."));
    }

    return results;
  }

  /**
   * see if the provisioner config inserts, updates, or deletes entities.  Mirrors the defaulting in
   * GrouperProvisioningConfiguration: nothing happens to entities unless operateOnGrouperEntities, then
   * makeChangesToEntities turns on insert/update/delete, and customizeEntityCrud can override each.
   * @param config grouper-loader config
   * @param prefix provisioner.&lt;configId&gt;.
   * @return true if entities are inserted, updated, or deleted
   */
  static boolean changesEntities(GrouperLoaderConfig config, String prefix) {

    if (!GrouperUtil.booleanValue(config.propertyValueString(prefix + "operateOnGrouperEntities"), false)) {
      return false;
    }

    boolean makeChangesToEntities = GrouperUtil.booleanValue(config.propertyValueString(prefix + "makeChangesToEntities"), false);

    if (!GrouperUtil.booleanValue(config.propertyValueString(prefix + "customizeEntityCrud"), false)) {
      return makeChangesToEntities;
    }

    // customized: each setting defaults to what makeChangesToEntities set
    return GrouperUtil.booleanValue(config.propertyValueString(prefix + "insertEntities"), makeChangesToEntities)
        || GrouperUtil.booleanValue(config.propertyValueString(prefix + "updateEntities"), makeChangesToEntities)
        || GrouperUtil.booleanValue(config.propertyValueString(prefix + "deleteEntities"), makeChangesToEntities);
  }

}
