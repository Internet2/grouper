package edu.internet2.middleware.grouper.app.config.check.ws;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;

import edu.internet2.middleware.grouper.app.config.check.ConfigurationCheckResult;
import edu.internet2.middleware.grouper.app.config.check.ConfigurationCheckSeverity;
import edu.internet2.middleware.grouper.app.config.check.GrouperConfigurationCheck;
import edu.internet2.middleware.grouper.authentication.GrouperPassword.EncryptionType;
import edu.internet2.middleware.grouper.authentication.GrouperSelfServiceJwtKeys;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.cfg.dbConfig.ConfigFileName;

/**
 * GRP-7653: self-service (local entity) WS JWT key types and signing algorithms.
 *
 * grouper.selfService.jwt.allowedAlgorithms: ERROR for entries that are not supported (they are ignored,
 * e.g. HS256 or none), ERROR if no supported entry is left (every self-service JWT login fails), WARNING if
 * RS256 is left out (clients of existing RSA keys usually sign with RS256).
 *
 * grouper.selfService.jwt.defaultKeyType: ERROR if it is not a public key type, or if no allowed algorithm
 * fits it (keys the UI generates could not log in).
 */
public class WsSelfServiceJwtAlgorithmsConfigurationCheck extends GrouperConfigurationCheck {

  @Override
  public String getName() {
    return "wsSelfServiceJwtAlgorithms";
  }

  @Override
  public List<ConfigurationCheckResult> checkConfiguration() {

    List<ConfigurationCheckResult> results = new ArrayList<ConfigurationCheckResult>();

    GrouperConfig grouperConfig = GrouperConfig.retrieveConfig();

    // ---- allowed algorithms
    String allowedKey = GrouperSelfServiceJwtKeys.ALLOWED_ALGORITHMS_CONFIG_KEY;
    String allowedValue = grouperConfig.propertyValueString(allowedKey, null);
    Set<String> allowed = GrouperSelfServiceJwtKeys.parseAllowedAlgorithms(allowedValue);

    List<String> unsupported = GrouperSelfServiceJwtKeys.unsupportedAlgorithms(allowedValue);
    if (unsupported.size() > 0) {
      results.add(new ConfigurationCheckResult(ConfigurationCheckSeverity.ERROR, this.getName(),
          ConfigFileName.GROUPER_PROPERTIES, allowedKey, allowedValue,
          allowedKey + " has entries that are not supported and are ignored: " + StringUtils.join(unsupported, ", ") + ".",
          "Use only these values: " + StringUtils.join(GrouperSelfServiceJwtKeys.SUPPORTED_ALGORITHMS, ", ")
              + ".  Leave it blank for the default."));
    }

    if (allowed.size() == 0) {
      results.add(new ConfigurationCheckResult(ConfigurationCheckSeverity.ERROR, this.getName(),
          ConfigFileName.GROUPER_PROPERTIES, allowedKey, allowedValue,
          allowedKey + " has no supported algorithm, so every self-service JWT login fails.",
          "Leave it blank for the default, or list supported algorithms such as RS256, PS256, ES256."));
    } else if (!allowed.contains("RS256")) {
      results.add(new ConfigurationCheckResult(ConfigurationCheckSeverity.WARNING, this.getName(),
          ConfigFileName.GROUPER_PROPERTIES, allowedKey, allowedValue,
          allowedKey + " does not include RS256.  Clients of RSA keys made before more algorithms were "
              + "supported usually sign with RS256 and will fail to log in.",
          "Make sure each self-service JWT client signs with an allowed algorithm before removing RS256."));
    }

    // ---- default key type for the UI
    String keyTypeKey = GrouperSelfServiceJwtKeys.DEFAULT_KEY_TYPE_CONFIG_KEY;
    String keyTypeValue = grouperConfig.propertyValueString(keyTypeKey, null);
    EncryptionType keyType = GrouperSelfServiceJwtKeys.parseKeyType(keyTypeValue);
    if (keyType == null) {
      results.add(new ConfigurationCheckResult(ConfigurationCheckSeverity.ERROR, this.getName(),
          ConfigFileName.GROUPER_PROPERTIES, keyTypeKey, keyTypeValue,
          keyTypeKey + " is not a supported key type, so RS_3072 is used.",
          "Use one of RS_2048, RS_3072, RS_4096, EC_P256, EC_P384, EC_P521, or leave it blank for RS_3072."));
    } else if (allowed.size() > 0) {
      boolean fits = false;
      for (String alg : allowed) {
        if (GrouperSelfServiceJwtKeys.isAlgorithmCompatible(alg, keyType.getKeyFamily(), keyType.getKeySize())) {
          fits = true;
          break;
        }
      }
      if (!fits) {
        results.add(new ConfigurationCheckResult(ConfigurationCheckSeverity.ERROR, this.getName(),
            ConfigFileName.GROUPER_PROPERTIES, keyTypeKey, keyTypeValue,
            "No algorithm in " + allowedKey + " fits the default key type " + keyType
                + ", so keys the UI generates cannot be used to log in.",
            "Allow an algorithm for that key type (RSA: RS* or PS*, EC_P256: ES256, EC_P384: ES384, EC_P521: ES512), "
                + "or change " + keyTypeKey + "."));
      }
    }

    return results;
  }

}
