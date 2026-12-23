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
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderConfig;
import edu.internet2.middleware.grouper.cfg.dbConfig.ConfigFileName;
import edu.internet2.middleware.grouper.util.GrouperUtil;

/**
 * a SQL provisioner membership attribute with matchingKey identifies the membership row, so the
 * provisioner needs a membership matching ID expression, and the attribute must be selected and not updated.
 */
public class SqlProvisionerMatchingKeyConfigurationCheck extends GrouperConfigurationCheck {

  /**
   * group 1 is the provisioner config id, group 2 is the attribute index
   */
  private static final Pattern PROPERTY_PATTERN =
      Pattern.compile("^provisioner\\.([^.]+)\\.targetMembershipAttribute\\.(\\d+)\\.matchingKey$");

  @Override
  public String getName() {
    return "sqlProvisionerMatchingKey";
  }

  @Override
  public List<ConfigurationCheckResult> checkConfiguration() {
    List<ConfigurationCheckResult> results = new ArrayList<ConfigurationCheckResult>();
    GrouperLoaderConfig config = GrouperLoaderConfig.retrieveConfig();
    Map<String, String> properties = config.propertiesMap(PROPERTY_PATTERN);
    for (String propertyName : properties.keySet()) {
      Matcher matcher = PROPERTY_PATTERN.matcher(propertyName);
      if (!GrouperUtil.booleanValue(properties.get(propertyName), false) || !matcher.matches()) {
        continue;
      }
      String prefix = "provisioner." + matcher.group(1) + ".";
      String attributePrefix = prefix + "targetMembershipAttribute." + matcher.group(2) + ".";
      String subject = "Provisioner '" + matcher.group(1) + "' membership attribute '"
          + config.propertyValueString(attributePrefix + "name") + "' has matchingKey set to true";

      if (StringUtils.isBlank(config.propertyValueString(prefix + "membershipMatchingIdExpression"))) {
        results.add(this.error(propertyName, "true",
            subject + ", but there is no membership matching ID expression, and the default one only has the group and entity",
            "Set " + prefix + "membershipMatchingIdExpression to an expression with the group, entity, and matchingKey attributes"));
      }

      // if the membership CRUD is customized and membership updates are off, nothing is updated
      if (config.propertyValueBoolean(prefix + "customizeMembershipCrud", false)
          && !config.propertyValueBoolean(prefix + "updateMemberships", false)) {
        if (config.propertyValueBoolean(attributePrefix + "showAttributeCrud", false)
            && !config.propertyValueBoolean(attributePrefix + "select", true)) {
          results.add(this.error(attributePrefix + "select", "false",
              subject + ", so it must be selected", "Remove " + attributePrefix + "select or set it to true"));
        }
        continue;
      }

      // select and update are only used if customizing the attribute crud, otherwise update is true
      if (!config.propertyValueBoolean(attributePrefix + "showAttributeCrud", false)) {
        results.add(this.error(attributePrefix + "update", "true",
            subject + ", so it cannot be updated, but update is true unless the attribute CRUD is customized",
            "Set " + attributePrefix + "showAttributeCrud to true and " + attributePrefix + "update to false"));
        continue;
      }
      if (!config.propertyValueBoolean(attributePrefix + "select", true)) {
        results.add(this.error(attributePrefix + "select", "false",
            subject + ", so it must be selected", "Remove " + attributePrefix + "select or set it to true"));
      }
      if (config.propertyValueBoolean(attributePrefix + "update", true)) {
        results.add(this.error(attributePrefix + "update", "true",
            subject + ", so it cannot be updated", "Set " + attributePrefix + "update to false (it defaults to true)"));
      }
    }
    return results;
  }

  /**
   * @param propertyName
   * @param value
   * @param message
   * @param recommendation
   * @return the error result
   */
  private ConfigurationCheckResult error(String propertyName, String value, String message, String recommendation) {
    return new ConfigurationCheckResult(ConfigurationCheckSeverity.ERROR, this.getName(),
        ConfigFileName.GROUPER_LOADER_PROPERTIES, propertyName, value, message, recommendation);
  }
}
