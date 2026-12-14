package edu.internet2.middleware.grouper.app.config.check.morphString;

import java.util.ArrayList;
import java.util.List;

import edu.internet2.middleware.grouper.app.config.check.ConfigurationCheckResult;
import edu.internet2.middleware.grouper.app.config.check.ConfigurationCheckSeverity;
import edu.internet2.middleware.grouper.app.config.check.GrouperConfigurationCheck;
import edu.internet2.middleware.morphString.Morph;
import edu.internet2.middleware.morphString.MorphKey;
import edu.internet2.middleware.morphString.MorphKeys;

/**
 * SECURITY: the morphString secret (encrypt.key in morphString.properties, or env var
 * GROUPER_MORPHSTRING_ENCRYPT_KEY) protects every encrypted password and secret Grouper stores.
 * Anyone with a copy of the encrypted values (a database dump or backup) and a guessable secret can
 * decrypt all of them offline.
 * <ul>
 *   <li>ERROR: the secret is an example value from documentation or test configs.</li>
 *   <li>WARNING: the secret is shorter than {@link #MIN_RECOMMENDED_LENGTH} characters.</li>
 * </ul>
 * The secret itself is never put in a finding.
 */
public class MorphStringEncryptionConfigurationCheck extends GrouperConfigurationCheck {

  /**
   * secrets shorter than this are flagged
   */
  public static final int MIN_RECOMMENDED_LENGTH = 16;

  @Override
  public String getName() {
    return "morphStringEncryption";
  }

  @Override
  public List<ConfigurationCheckResult> checkConfiguration() {

    MorphKey key1 = null;
    try {
      key1 = MorphKeys.retrieve().key(1);
    } catch (RuntimeException re) {
      // keys not configured or not valid: reported at startup
    }

    return this.checkValues(key1 == null ? 0 : key1.secretLength(), key1 != null && key1.isExampleSecret());
  }

  /**
   * the checks on facts about key 1 (separate so they can be unit tested without changing the keys of the JVM)
   * @param key1SecretLength length of key 1's secret, 0 if key 1 is not configured
   * @param key1IsExampleSecret true if key 1 is an example value
   * @return the findings
   */
  public List<ConfigurationCheckResult> checkValues(int key1SecretLength, boolean key1IsExampleSecret) {

    List<ConfigurationCheckResult> results = new ArrayList<ConfigurationCheckResult>();

    if (key1SecretLength > 0) {
      if (key1IsExampleSecret) {
        results.add(new ConfigurationCheckResult(ConfigurationCheckSeverity.ERROR, this.getName(),
            null, Morph.ENCRYPT_KEY, null,
            "The morphString secret (" + Morph.ENCRYPT_KEY + " in morphString.properties or env var "
                + "GROUPER_MORPHSTRING_ENCRYPT_KEY) is an example value from the Grouper documentation or test "
                + "configs.  Anyone with a copy of the encrypted values (e.g. a database backup) can decrypt every "
                + "stored password and secret.",
            "Add a generated key 2 (encrypt.key.2 and encrypt.key.2.encryptStartTimestamp in morphString.properties) "
                + "so values are re-encrypted with it, then remove " + Morph.ENCRYPT_KEY + " once it is retired."));
      } else if (key1SecretLength < MIN_RECOMMENDED_LENGTH) {
        results.add(new ConfigurationCheckResult(ConfigurationCheckSeverity.WARNING, this.getName(),
            null, Morph.ENCRYPT_KEY, null,
            "The morphString secret (" + Morph.ENCRYPT_KEY + " in morphString.properties or env var "
                + "GROUPER_MORPHSTRING_ENCRYPT_KEY) is " + key1SecretLength + " characters.  A short secret can be "
                + "guessed offline by anyone with a copy of the encrypted values (e.g. a database backup), which "
                + "decrypts every stored password and secret.",
            "Add a generated key 2 (encrypt.key.2 and encrypt.key.2.encryptStartTimestamp in morphString.properties) "
                + "so values are re-encrypted with it, then remove " + Morph.ENCRYPT_KEY + " once it is retired."));
      }
    }

    return results;
  }

}
