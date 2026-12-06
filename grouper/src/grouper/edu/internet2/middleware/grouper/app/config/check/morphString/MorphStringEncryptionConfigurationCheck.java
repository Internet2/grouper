package edu.internet2.middleware.grouper.app.config.check.morphString;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;

import edu.internet2.middleware.grouper.app.config.check.ConfigurationCheckResult;
import edu.internet2.middleware.grouper.app.config.check.ConfigurationCheckSeverity;
import edu.internet2.middleware.grouper.app.config.check.GrouperConfigurationCheck;
import edu.internet2.middleware.morphString.Morph;

/**
 * SECURITY: the morphString secret (encrypt.key in morphString.properties, or env var
 * GROUPER_MORPHSTRING_ENCRYPT_KEY) protects every encrypted password and secret Grouper stores.
 * Anyone with a copy of the encrypted values (a database dump or backup) and a guessable secret can
 * decrypt all of them offline.
 * <ul>
 *   <li>ERROR: the secret is an example value from documentation or test configs.</li>
 *   <li>WARNING: the secret is shorter than {@link #MIN_RECOMMENDED_LENGTH} characters.</li>
 *   <li>ERROR: encrypt.writeVersion is not 1 or 2, so encrypting fails.</li>
 *   <li>WARNING: encrypt.writeVersion is 1, so new values are written in the original format (AES ECB,
 *   the same value always encrypts the same way, changes are not detected, key is the padded secret).</li>
 * </ul>
 * The secret itself is never put in a finding.
 */
public class MorphStringEncryptionConfigurationCheck extends GrouperConfigurationCheck {

  /**
   * secrets shorter than this are flagged
   */
  public static final int MIN_RECOMMENDED_LENGTH = 16;

  /**
   * example secrets from the quickstart, the example and base config files, and test configs
   */
  private static final Set<String> EXAMPLE_SECRETS = new HashSet<String>(Arrays.asList(
      "abcd1234", "je49jwna2jDNcb3", "fh43IRJ4Nf5jn4Qp9k2", "fh43IRJ4Nf5", "not_a_random_key"));

  @Override
  public String getName() {
    return "morphStringEncryption";
  }

  @Override
  public List<ConfigurationCheckResult> checkConfiguration() {

    String secret = null;
    try {
      secret = Morph.secret();
    } catch (RuntimeException re) {
      // no secret configured: nothing which is encrypted could be read, which shows up elsewhere
    }

    Integer writeVersion = null;
    String writeVersionError = null;
    try {
      writeVersion = Morph.writeVersion();
    } catch (RuntimeException re) {
      writeVersionError = re.getMessage();
    }

    return this.checkValues(secret, writeVersion, writeVersionError);
  }

  /**
   * the checks on values already read from the config (separate so they can be unit tested without
   * changing the morphString secret of the JVM)
   * @param secret the morphString secret, or null if not configured
   * @param writeVersion encrypt.writeVersion, or null if it could not be read
   * @param writeVersionError why encrypt.writeVersion could not be read, or null
   * @return the findings
   */
  public List<ConfigurationCheckResult> checkValues(String secret, Integer writeVersion, String writeVersionError) {

    List<ConfigurationCheckResult> results = new ArrayList<ConfigurationCheckResult>();

    if (!StringUtils.isBlank(secret)) {
      if (EXAMPLE_SECRETS.contains(secret)) {
        results.add(new ConfigurationCheckResult(ConfigurationCheckSeverity.ERROR, this.getName(),
            null, Morph.ENCRYPT_KEY, null,
            "The morphString secret (" + Morph.ENCRYPT_KEY + " in morphString.properties or env var "
                + "GROUPER_MORPHSTRING_ENCRYPT_KEY) is an example value from the Grouper documentation or test "
                + "configs.  Anyone with a copy of the encrypted values (e.g. a database backup) can decrypt every "
                + "stored password and secret.",
            "Set a new random secret of at least " + MIN_RECOMMENDED_LENGTH + " characters (e.g. the output of "
                + "openssl rand -base64 32), put the old secret in " + Morph.PREVIOUS_KEY_PREFIX + "0 so existing "
                + "values can still be decrypted, then re-save the encrypted values."));
      } else if (secret.length() < MIN_RECOMMENDED_LENGTH) {
        results.add(new ConfigurationCheckResult(ConfigurationCheckSeverity.WARNING, this.getName(),
            null, Morph.ENCRYPT_KEY, null,
            "The morphString secret (" + Morph.ENCRYPT_KEY + " in morphString.properties or env var "
                + "GROUPER_MORPHSTRING_ENCRYPT_KEY) is " + secret.length() + " characters.  A short secret can be "
                + "guessed offline by anyone with a copy of the encrypted values (e.g. a database backup), which "
                + "decrypts every stored password and secret.",
            "Use a random secret of at least " + MIN_RECOMMENDED_LENGTH + " characters (e.g. the output of "
                + "openssl rand -base64 32), put the old secret in " + Morph.PREVIOUS_KEY_PREFIX + "0 so existing "
                + "values can still be decrypted, then re-save the encrypted values."));
      }
    }

    if (writeVersion == null || (writeVersion != 1 && writeVersion != 2)) {
      results.add(new ConfigurationCheckResult(ConfigurationCheckSeverity.ERROR, this.getName(),
          null, Morph.WRITE_VERSION, writeVersion == null ? null : writeVersion.toString(),
          Morph.WRITE_VERSION + " in morphString.properties must be 1 or 2"
              + (writeVersion == null ? " (" + writeVersionError + ")" : "") + ".  Encrypting passwords and secrets fails.",
          "Set " + Morph.WRITE_VERSION + " to 2 if every Grouper UI, WS, daemon and grouperClient which reads the "
              + "encrypted values is on this version or later, otherwise 1."));
    } else if (writeVersion == 1) {
      results.add(new ConfigurationCheckResult(ConfigurationCheckSeverity.WARNING, this.getName(),
          null, Morph.WRITE_VERSION, writeVersion.toString(),
          Morph.WRITE_VERSION + " is 1, so passwords and secrets are encrypted in the original format: the same "
              + "value always encrypts the same way (a copy of the database shows which values are equal), changes "
              + "are not detected, and the key is the secret padded rather than derived.",
          "Once every Grouper UI, WS, daemon and grouperClient which reads the encrypted values is on this version or "
              + "later, set " + Morph.WRITE_VERSION + "=2 in morphString.properties.  Values already stored in format "
              + "1 are still read."));
    }

    return results;
  }

}
