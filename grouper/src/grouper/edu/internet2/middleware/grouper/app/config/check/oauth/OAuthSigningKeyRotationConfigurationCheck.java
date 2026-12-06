package edu.internet2.middleware.grouper.app.config.check.oauth;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;

import edu.internet2.middleware.grouper.app.config.check.ConfigurationCheckResult;
import edu.internet2.middleware.grouper.app.config.check.ConfigurationCheckSeverity;
import edu.internet2.middleware.grouper.app.config.check.GrouperConfigurationCheck;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderConfig;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.cfg.dbConfig.ConfigFileName;

/**
 * GRP-7652: the OAuth access token signing key is rotated by a daemon.  If OAuth access tokens are in
 * use (there is a signing key in config) and rotation is turned off, the same key signs forever.  That
 * is valid but not recommended, so each way of turning it off is a WARNING:
 * <ul>
 * <li>grouper.oauth.signingKey.rotateEveryDays is 0 or less</li>
 * <li>the daemon is disabled: otherJob.oauthSigningKeyRotateDaemon.quartzCron (or .class) is blank</li>
 * </ul>
 * Nothing is reported when there is no signing key, since OAuth access tokens have not been issued.
 */
public class OAuthSigningKeyRotationConfigurationCheck extends GrouperConfigurationCheck {

  /** any signing key public key, the legacy one or a kid one */
  private static final Pattern SIGNING_PUBLIC_KEY_PATTERN =
      Pattern.compile("^grouper\\.oauth\\.signingKey\\.([^.]+\\.)?publicKey$");

  /** rotation period key */
  public static final String ROTATE_EVERY_DAYS_KEY = "grouper.oauth.signingKey.rotateEveryDays";

  /** daemon cron key */
  public static final String DAEMON_CRON_KEY = "otherJob.oauthSigningKeyRotateDaemon.quartzCron";

  /** daemon class key */
  public static final String DAEMON_CLASS_KEY = "otherJob.oauthSigningKeyRotateDaemon.class";

  @Override
  public String getName() {
    return "oauthSigningKeyRotation";
  }

  @Override
  public List<ConfigurationCheckResult> checkConfiguration() {

    List<ConfigurationCheckResult> results = new ArrayList<ConfigurationCheckResult>();

    // ---- only matters once OAuth access tokens are issued (the first key is created on first use)
    Map<String, String> publicKeys = GrouperConfig.retrieveConfig().propertiesMap(SIGNING_PUBLIC_KEY_PATTERN);
    boolean hasSigningKey = false;
    for (String value : publicKeys.values()) {
      if (StringUtils.isNotBlank(value)) {
        hasSigningKey = true;
        break;
      }
    }
    if (!hasSigningKey) {
      return results;
    }

    // ---- rotation period
    int rotateEveryDays = GrouperConfig.retrieveConfig().propertyValueInt(ROTATE_EVERY_DAYS_KEY, 7);
    if (rotateEveryDays <= 0) {
      results.add(new ConfigurationCheckResult(ConfigurationCheckSeverity.WARNING, this.getName(),
          ConfigFileName.GROUPER_PROPERTIES, ROTATE_EVERY_DAYS_KEY, Integer.toString(rotateEveryDays),
          "Scheduled rotation of the OAuth access token signing key is off, so the same key signs access "
              + "tokens indefinitely.",
          "Set " + ROTATE_EVERY_DAYS_KEY + " to a number of days (default 7), or leave it blank for the default."));
    }

    // ---- the daemon which does the rotating
    String cron = GrouperLoaderConfig.retrieveConfig().propertyValueString(DAEMON_CRON_KEY);
    String className = GrouperLoaderConfig.retrieveConfig().propertyValueString(DAEMON_CLASS_KEY);
    if (StringUtils.isBlank(cron) || StringUtils.isBlank(className)) {
      String blankKey = StringUtils.isBlank(cron) ? DAEMON_CRON_KEY : DAEMON_CLASS_KEY;
      results.add(new ConfigurationCheckResult(ConfigurationCheckSeverity.WARNING, this.getName(),
          ConfigFileName.GROUPER_LOADER_PROPERTIES, blankKey, StringUtils.isBlank(cron) ? cron : className,
          "The OAuth access token signing key rotation daemon is disabled, so the signing key is not rotated "
              + "and retired keys are not removed.",
          "Remove the override of " + blankKey + " in grouper-loader.properties so the daemon runs daily "
              + "(it only creates a key when one is due)."));
    }

    return results;
  }

}
