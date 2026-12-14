/**
 * Copyright 2026 Internet2
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package edu.internet2.middleware.grouper.app.morphString;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import edu.internet2.middleware.grouper.app.config.check.ConfigurationCheckSeverity;
import edu.internet2.middleware.morphString.MorphKey;
import edu.internet2.middleware.morphString.MorphKeys;

/**
 * Findings about the morphString keys themselves (not the values encrypted with them), for the startup log and
 * the configuration review:
 * <ul>
 *   <li>ERROR: key 1 is the only key, so values are written in the original format (add key 2).</li>
 *   <li>ERROR: no key encrypts yet (a new install whose first key starts later).</li>
 *   <li>ERROR / WARNING: key 1 is an example value / shorter than {@link #KEY_1_MIN_LENGTH}, while it is in use.</li>
 *   <li>WARNING: the encrypting key is older than encrypt.rotateAfterDays.</li>
 *   <li>WARNING: a key is retired but still configured (remove it).</li>
 *   <li>WARNING, then ERROR in the last {@link #RETIRE_ERROR_DAYS} days: a key retires soon (startup log only;
 *   the configuration review reports the values which still use it instead).</li>
 *   <li>WARNING: settings which are no longer used.</li>
 *   <li>information (startup log): each key, when it starts, when it retires.</li>
 * </ul>
 */
public class MorphStringKeyStatus {

  /** key 1 shorter than this is a warning */
  public static final int KEY_1_MIN_LENGTH = 16;

  /** a key retiring within this many days is an error rather than a warning */
  public static final int RETIRE_ERROR_DAYS = 14;

  /**
   * the conversion daemon saves file values, re-encrypted, to database config this many days before the key
   * they use retires
   */
  public static final int FILE_VALUES_MOVED_DAYS_BEFORE_RETIRE = 21;

  /** local time format for messages */
  private static final DateTimeFormatter LOCAL_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z");

  /**
   * no instances
   */
  private MorphStringKeyStatus() {
  }

  /**
   * @param instant
   * @return e.g. 2027-01-15T05:00:00Z (2027-01-15 00:00:00 EST server time)
   */
  public static String formatUtcAndLocal(Instant instant) {
    if (instant == null) {
      return null;
    }
    return MorphKeys.formatTimestamp(instant) + " (" + LOCAL_FORMAT.format(instant.atZone(ZoneId.systemDefault()))
        + " server time)";
  }

  /**
   * @param now
   * @param later
   * @return whole days from now until later, rounded up, at least 0
   */
  public static long daysUntil(Instant now, Instant later) {
    long seconds = Duration.between(now, later).getSeconds();
    if (seconds <= 0) {
      return 0;
    }
    return (seconds + 86399) / 86400;
  }

  /**
   * @param keyNumber
   * @return the setting name of a key, encrypt.key or encrypt.key.N
   */
  public static String keySettingName(int keyNumber) {
    return keyNumber == 1 ? MorphKeys.KEY_1_CONFIG : MorphKeys.KEY_CONFIG_PREFIX + keyNumber;
  }

  /**
   * @param morphKeys
   * @param now
   * @param includeRetireCountdown true for the startup log: a finding for each key which retires later
   * @return the findings, information first
   */
  public static List<MorphStringFinding> evaluate(MorphKeys morphKeys, Instant now, boolean includeRetireCountdown) {

    List<MorphStringFinding> info = new ArrayList<MorphStringFinding>();
    List<MorphStringFinding> findings = new ArrayList<MorphStringFinding>();
    MorphKey encryptingKey = morphKeys.encryptingKey(now);

    for (MorphKey morphKey : morphKeys.keys()) {
      StringBuilder line = new StringBuilder("key " + morphKey.getNumber() + " (" + morphKey.getSource() + ", "
          + morphKey.getFormat().name().toLowerCase() + " format)");
      if (morphKey.getEncryptStartTimestamp() != null) {
        line.append(morphKey.isStarted(now) ? " started encrypting " : " starts encrypting ")
            .append(formatUtcAndLocal(morphKey.getEncryptStartTimestamp()));
      }
      if (morphKey.getRetireTimestamp() != null) {
        line.append(morphKey.isRetired(now) ? ", retired " : ", retires ")
            .append(formatUtcAndLocal(morphKey.getRetireTimestamp()));
      }
      if (encryptingKey != null && encryptingKey.getNumber() == morphKey.getNumber()) {
        line.append(", encrypting now");
      }
      info.add(new MorphStringFinding(null, keySettingName(morphKey.getNumber()), line.toString(), null));
    }

    for (String warning : morphKeys.getWarnings()) {
      findings.add(new MorphStringFinding(ConfigurationCheckSeverity.WARNING, null, warning, null));
    }

    String addKey2 = "Add a generated key 2: encrypt.key.2 = <output of: openssl rand -base64 32> and "
        + "encrypt.key.2.encryptStartTimestamp = <a UTC time within the next day, e.g. " + MorphKeys.formatTimestamp(now)
        + "> in morphString.properties on every server (or env vars GROUPER_MORPHSTRING_ENCRYPT_KEY_2 and "
        + "GROUPER_MORPHSTRING_ENCRYPT_KEY_2_ENCRYPT_START_TIMESTAMP).  New values are then written in the m2 format, the "
        + "morphString conversion daemon re-encrypts stored values, and key 1 retires "
        + MorphKeys.RETIRE_AFTER_DAYS + " days after key 2 starts.";

    if (encryptingKey == null) {
      MorphKey firstKey = morphKeys.keys().get(0);
      findings.add(new MorphStringFinding(ConfigurationCheckSeverity.ERROR, keySettingName(firstKey.getNumber()),
          "No morphString key encrypts yet: key " + firstKey.getNumber() + " starts encrypting at "
              + formatUtcAndLocal(firstKey.getEncryptStartTimestamp()) + ".  Saving a password or secret fails until then.",
          "Set " + keySettingName(firstKey.getNumber()) + MorphKeys.ENCRYPT_START_TIMESTAMP_SUFFIX + " to a time which has passed."));
    } else if (encryptingKey.getNumber() == 1) {
      findings.add(new MorphStringFinding(ConfigurationCheckSeverity.ERROR, MorphKeys.KEY_1_CONFIG,
          "Passwords and secrets are encrypted with morphString key 1 (" + MorphKeys.KEY_1_CONFIG + ") in the original "
              + "format.  The m2 format (AES-256-GCM with a generated key) is used once a key 2 is configured.",
          addKey2));
    }

    MorphKey key1 = morphKeys.key(1);
    if (key1 != null && !key1.isRetired(now)) {
      if (key1.isExampleSecret()) {
        findings.add(new MorphStringFinding(ConfigurationCheckSeverity.ERROR, MorphKeys.KEY_1_CONFIG,
            "morphString key 1 (" + key1.getSource() + ") is an example value from the Grouper documentation or test "
                + "configs.  Anyone with a copy of the encrypted values (e.g. a database backup) can decrypt every stored "
                + "password and secret.",
            encryptingKey != null && encryptingKey.getNumber() == 1 ? addKey2
                : "Let the morphString conversion daemon re-encrypt stored values with the newer key, and retire key 1 early "
                    + "with encrypt.key.retireTimestamp once nothing uses it."));
      } else if (key1.secretLength() < KEY_1_MIN_LENGTH) {
        findings.add(new MorphStringFinding(ConfigurationCheckSeverity.WARNING, MorphKeys.KEY_1_CONFIG,
            "morphString key 1 (" + key1.getSource() + ") is " + key1.secretLength() + " characters.  A short secret can "
                + "be guessed offline by anyone with a copy of the encrypted values (e.g. a database backup).",
            encryptingKey != null && encryptingKey.getNumber() == 1 ? addKey2
                : "Let the morphString conversion daemon re-encrypt stored values with the newer key; key 1 retires "
                    + formatUtcAndLocal(key1.getRetireTimestamp()) + "."));
      }
    }

    if (morphKeys.isRotationDue(now)) {
      int next = morphKeys.highestKeyNumber() + 1;
      findings.add(new MorphStringFinding(ConfigurationCheckSeverity.WARNING, keySettingName(encryptingKey.getNumber()),
          "morphString key " + encryptingKey.getNumber() + " has been encrypting since "
              + formatUtcAndLocal(encryptingKey.getEncryptStartTimestamp()) + ", more than " + MorphKeys.ROTATE_AFTER_DAYS
              + " (" + morphKeys.getRotateAfterDays() + " days).",
          "Add a new generated key " + next + " (encrypt.key." + next + " and encrypt.key." + next
              + ".encryptStartTimestamp in morphString.properties on every server), or change " + MorphKeys.ROTATE_AFTER_DAYS
              + " (-1 turns this reminder off)."));
    }

    for (MorphKey morphKey : morphKeys.keys()) {
      Instant retire = morphKey.getRetireTimestamp();
      if (retire == null) {
        continue;
      }
      String setting = keySettingName(morphKey.getNumber());
      if (morphKey.isRetired(now)) {
        findings.add(new MorphStringFinding(ConfigurationCheckSeverity.WARNING, setting,
            "morphString key " + morphKey.getNumber() + " (" + morphKey.getSource() + ") was retired "
                + formatUtcAndLocal(retire) + " and is no longer used.",
            "Remove it from every server (keep a copy only as long as a backup you might restore needs it)."));
      } else if (includeRetireCountdown) {
        long days = daysUntil(now, retire);
        findings.add(new MorphStringFinding(
            days <= RETIRE_ERROR_DAYS ? ConfigurationCheckSeverity.ERROR : ConfigurationCheckSeverity.WARNING, setting,
            "morphString key " + morphKey.getNumber() + (morphKey.getNumber() == 1 ? " and the original format" : "")
                + " retire " + formatUtcAndLocal(retire) + ", in " + days + " days.  Values still encrypted with it then "
                + (morphKey.getNumber() == 1 ? "are used as plain text." : "stop decrypting."),
            "The morphString conversion daemon re-encrypts values in the database, and moves values from config files to "
                + "database config " + FILE_VALUES_MOVED_DAYS_BEFORE_RETIRE + " days before.  grouper.hibernate.properties values must be re-encrypted by hand.  "
                + "The configuration review lists the settings which still use it."));
      }
    }

    List<MorphStringFinding> result = new ArrayList<MorphStringFinding>(info);
    result.addAll(findings);
    return result;
  }
}
