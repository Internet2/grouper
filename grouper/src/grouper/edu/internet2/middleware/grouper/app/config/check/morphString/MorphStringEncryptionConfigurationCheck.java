package edu.internet2.middleware.grouper.app.config.check.morphString;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.apache.commons.logging.Log;

import edu.internet2.middleware.grouper.app.config.check.ConfigurationCheckResult;
import edu.internet2.middleware.grouper.app.config.check.ConfigurationCheckSeverity;
import edu.internet2.middleware.grouper.app.config.check.GrouperConfigurationCheck;
import edu.internet2.middleware.grouper.app.morphString.MorphStringFinding;
import edu.internet2.middleware.grouper.app.morphString.MorphStringKeyCheckRows;
import edu.internet2.middleware.grouper.app.morphString.MorphStringKeyStatus;
import edu.internet2.middleware.grouper.app.morphString.MorphStringPasswordOverride;
import edu.internet2.middleware.grouper.app.morphString.MorphStringValueScanner;
import edu.internet2.middleware.grouper.app.morphString.MorphStringValueScanner.EncryptedSetting;
import edu.internet2.middleware.grouper.app.morphString.MorphStringValueScanner.ScanResult;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.morphString.MorphKey;
import edu.internet2.middleware.morphString.MorphKeys;

/**
 * SECURITY: the morphString keys (morphString.properties or env vars) protect every password and secret Grouper
 * stores.
 * <ul>
 *   <li>ERROR: the keys do not load (Grouper does not start).</li>
 *   <li>ERROR: key 1 is the only key, so values are written in the original format: add a generated key 2,
 *   which writes m2.</li>
 *   <li>ERROR / WARNING: key 1 is an example value / short, while it is in use.</li>
 *   <li>WARNING: the encrypting key is older than encrypt.rotateAfterDays (a reminder).</li>
 *   <li>WARNING: a retired key is still configured.</li>
 *   <li>ERROR / WARNING: the key check rows show this server disagrees with others about a key, or a start
 *   timestamp moved later than first recorded.</li>
 *   <li>WARNING, ERROR in the last 14 days: settings still encrypted with a key which retires, by setting and
 *   location.  ERROR: settings encrypted with a retired or unknown key.</li>
 *   <li>WARNING, ERROR in the last 14 days and once refused: grouperPasswordConfigOverride_*_pass settings which
 *   start with neither m2: nor plain:, which are refused once key 1 is not in use.</li>
 *   <li>WARNING: a password setting set in both a config file and database config (the database value is
 *   used).</li>
 * </ul>
 * Secrets and values are never put in a finding.  See also MorphStringKeyStatus, MorphStringKeyCheckRows and
 * MorphStringValueScanner, which the startup log shares.
 */
public class MorphStringEncryptionConfigurationCheck extends GrouperConfigurationCheck {

  /** logger */
  private static final Log LOG = GrouperUtil.getLog(MorphStringEncryptionConfigurationCheck.class);

  /** most settings listed in one finding */
  private static final int MAX_LISTED = 20;

  @Override
  public String getName() {
    return "morphStringEncryption";
  }

  @Override
  public List<ConfigurationCheckResult> checkConfiguration() {

    MorphKeys morphKeys = null;
    try {
      morphKeys = MorphKeys.retrieve();
    } catch (RuntimeException re) {
      List<ConfigurationCheckResult> results = new ArrayList<ConfigurationCheckResult>();
      results.add(new ConfigurationCheckResult(ConfigurationCheckSeverity.ERROR, this.getName(), null,
          MorphKeys.KEY_1_CONFIG, null, "The morphString keys do not load: " + re.getMessage(),
          "Fix morphString.properties (or the GROUPER_MORPHSTRING_ENCRYPT_KEY env vars) on every server.  Grouper does "
              + "not start until then."));
      return results;
    }
    Instant now = Instant.now();

    List<MorphStringFinding> findings = new ArrayList<MorphStringFinding>(MorphStringKeyStatus.evaluate(morphKeys, now, false));

    try {
      findings.addAll(MorphStringKeyCheckRows.verify(morphKeys, MorphStringKeyCheckRows.readRows(), now));
    } catch (RuntimeException re) {
      LOG.error("Could not read the morphString key check rows", re);
    }

    try {
      findings.addAll(valueFindings(morphKeys, MorphStringValueScanner.scan(), now));
    } catch (RuntimeException re) {
      LOG.error("Could not scan the encrypted settings", re);
    }

    try {
      findings.addAll(MorphStringPasswordOverride.evaluate(morphKeys, MorphStringPasswordOverride.findSettingsWithoutPrefix(), now));
    } catch (RuntimeException re) {
      LOG.error("Could not check the password settings in " + MorphStringValueScanner.HIBERNATE_CONFIG_FILE, re);
    }

    return this.toResults(findings);
  }

  /**
   * @param findings
   * @return configuration review results, information left out
   */
  public List<ConfigurationCheckResult> toResults(List<MorphStringFinding> findings) {
    List<ConfigurationCheckResult> results = new ArrayList<ConfigurationCheckResult>();
    for (MorphStringFinding finding : findings) {
      ConfigurationCheckResult result = finding.toConfigurationCheckResult(this.getName(), null);
      if (result != null) {
        results.add(result);
      }
    }
    return results;
  }

  /**
   * findings about encrypted settings: which still use a key that retires, which use a retired or unknown key,
   * which are set in a file and in the database
   * @param morphKeys
   * @param scanResult
   * @param now
   * @return the findings
   */
  public static List<MorphStringFinding> valueFindings(MorphKeys morphKeys, ScanResult scanResult, Instant now) {
    List<MorphStringFinding> findings = new ArrayList<MorphStringFinding>();
    MorphKey encryptingKey = morphKeys.encryptingKey(now);

    Map<Integer, List<EncryptedSetting>> byKeyNumber = new TreeMap<Integer, List<EncryptedSetting>>();
    for (EncryptedSetting encryptedSetting : scanResult.getEncryptedSettings()) {
      List<EncryptedSetting> settings = byKeyNumber.get(encryptedSetting.getKeyNumber());
      if (settings == null) {
        settings = new ArrayList<EncryptedSetting>();
        byKeyNumber.put(encryptedSetting.getKeyNumber(), settings);
      }
      settings.add(encryptedSetting);
    }

    for (Map.Entry<Integer, List<EncryptedSetting>> entry : byKeyNumber.entrySet()) {
      int keyNumber = entry.getKey();
      List<EncryptedSetting> settings = entry.getValue();
      MorphKey morphKey = morphKeys.key(keyNumber);
      String keyName = "key " + keyNumber + (keyNumber == 1 ? " (the original format)" : "");

      if (morphKey == null || morphKey.isRetired(now)) {
        findings.add(new MorphStringFinding(ConfigurationCheckSeverity.ERROR, null,
            settings.size() + " setting(s) are encrypted with morphString " + keyName + ", which is "
                + (morphKey == null ? "not configured on this server" : "retired") + ", so they do not decrypt: "
                + list(settings),
            "Enter each value again so it is encrypted with the current key."));
        continue;
      }
      if (encryptingKey == null || keyNumber >= encryptingKey.getNumber() || morphKey.getRetireTimestamp() == null) {
        continue;
      }
      long days = MorphStringKeyStatus.daysUntil(now, morphKey.getRetireTimestamp());
      findings.add(new MorphStringFinding(
          days <= MorphStringKeyStatus.RETIRE_ERROR_DAYS ? ConfigurationCheckSeverity.ERROR : ConfigurationCheckSeverity.WARNING,
          null,
          settings.size() + " setting(s) are still encrypted with morphString " + keyName + ", which retires "
              + MorphStringKeyStatus.formatUtcAndLocal(morphKey.getRetireTimestamp()) + ", in " + days + " days.  Then they "
              + (keyNumber == 1 ? "are used as plain text" : "stop decrypting") + ": " + list(settings),
          "Database values are re-encrypted by the morphString conversion daemon (run it now from the daemon screen).  Values "
              + "in config files: encrypt the value again (morphString Encrypt) and replace it in the file, or the daemon saves "
              + "them to database config " + MorphStringKeyStatus.FILE_VALUES_MOVED_DAYS_BEFORE_RETIRE + " days before the "
              + "key retires (only values Grouper uses, from the config files on the daemon server).  " + MorphStringValueScanner.HIBERNATE_CONFIG_FILE + " values, and values "
              + "from an expression (.elConfig, e.g. an environment variable), must be encrypted again by hand on every server.  "
              + "If hibernate.connection.password is not, a server which starts after the key retires cannot connect to the "
              + "database."));
    }

    if (scanResult.getFileAndDatabase().size() > 0) {
      findings.add(new MorphStringFinding(ConfigurationCheckSeverity.WARNING, null,
          scanResult.getFileAndDatabase().size() + " password setting(s) are set both in a config file and in database "
              + "config.  The database value is used, a change to the file value has no effect: "
              + listStrings(scanResult.getFileAndDatabase()),
          "Remove the value from the config file, or delete the database config entry to use the file value."));
    }
    return findings;
  }

  /**
   * @param settings
   * @return the settings, at most MAX_LISTED
   */
  private static String list(List<EncryptedSetting> settings) {
    List<String> strings = new ArrayList<String>();
    for (EncryptedSetting encryptedSetting : settings) {
      strings.add(encryptedSetting.toString());
    }
    return listStrings(strings);
  }

  /**
   * @param strings
   * @return comma separated, at most MAX_LISTED, then how many more
   */
  private static String listStrings(List<String> strings) {
    StringBuilder result = new StringBuilder();
    for (int i = 0; i < strings.size() && i < MAX_LISTED; i++) {
      if (i > 0) {
        result.append(", ");
      }
      result.append(strings.get(i));
    }
    if (strings.size() > MAX_LISTED) {
      result.append(", and ").append(strings.size() - MAX_LISTED).append(" more");
    }
    return result.toString();
  }

}
