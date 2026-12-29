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

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;

import edu.internet2.middleware.grouper.app.config.check.ConfigurationCheckSeverity;
import edu.internet2.middleware.grouper.cfg.dbConfig.ConfigFileName;
import edu.internet2.middleware.grouper.cfg.dbConfig.GrouperConfigHibernate;
import edu.internet2.middleware.grouper.ddl.GrouperDdlEngine;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.morphString.Morph;
import edu.internet2.middleware.morphString.MorphKey;
import edu.internet2.middleware.morphString.MorphKeys;

/**
 * Key check rows: one database config row per morphString key number, in the grouper.properties layer, so
 * servers which disagree about a key are noticed.
 * <p>
 * morphString.keyCheck.N is a fixed text encrypted with key N (key 1 in the original format, keys 2+ in m2),
 * stored as is (not marked encrypted: it already is ciphertext).  For keys 2+ the text also records the
 * key's encryptStartTimestamp when the row was written.  Every server decrypts every row at startup:
 * <ul>
 *   <li>ERROR: a key the rows show is in use is not configured on this server.</li>
 *   <li>ERROR: this server's secret for a key number is not the one the row was written with (also stops a key
 *   number being reused with a new secret).</li>
 *   <li>WARNING: this server's encryptStartTimestamp for a key is later than the one first recorded, which keeps
 *   the older key from retiring (e.g. to restore an old backup).  Fine if intended.</li>
 * </ul>
 * Rows are written once per key number: read without a lock, and only if a row is missing take the DDL lock,
 * read again, and write what is still missing.  A racing insert from another server fails on the unique index
 * and the row which won is verified instead.  Startup always continues.
 */
public class MorphStringKeyCheckRows {

  /** logger */
  private static final Log LOG = GrouperUtil.getLog(MorphStringKeyCheckRows.class);

  /** config key prefix in grouper.properties database config: morphString.keyCheck.N */
  public static final String CONFIG_KEY_PREFIX = "morphString.keyCheck.";

  /** hierarchy of the rows, like other database config */
  private static final String CONFIG_HIERARCHY = "INSTITUTION";

  /** the fixed text, then the start timestamp (none for key 1) */
  private static final String CHECK_TEXT = "morphString key check, first encryptStartTimestamp: ";

  /** morphString.keyCheck.N */
  private static final Pattern CONFIG_KEY_PATTERN = Pattern.compile("^morphString\\.keyCheck\\.([0-9]+)$");

  /**
   * no instances
   */
  private MorphStringKeyCheckRows() {
  }

  /**
   * at startup: write rows for keys which have none, then verify every row and log the findings.  Never throws
   */
  public static void ensureAndVerifyAtStartup() {
    try {
      for (MorphStringFinding finding : ensureAndVerify()) {
        finding.log(LOG);
      }
    } catch (RuntimeException re) {
      LOG.error("morphString: could not check the key check rows (" + CONFIG_KEY_PREFIX + "N in database config), "
          + "will try again at the next startup", re);
    }
  }

  /**
   * write rows for keys which have none, then verify every row
   * @return the findings
   */
  public static List<MorphStringFinding> ensureAndVerify() {
    MorphKeys morphKeys = MorphKeys.retrieve();
    Instant now = Instant.now();
    Map<Integer, GrouperConfigHibernate> rows = readRows();
    List<Integer> missing = missingRows(morphKeys, rows, now);
    List<MorphStringFinding> findings = new ArrayList<MorphStringFinding>();

    if (missing.size() > 0) {
      GrouperDdlEngine grouperDdlEngine = new GrouperDdlEngine();
      try {
        // waits for another server holding the lock
        boolean locked = grouperDdlEngine.acquireDatabaseLock();
        // another server may have written them meanwhile
        rows = readRows();
        missing = missingRows(morphKeys, rows, now);
        if (locked) {
          for (Integer keyNumber : missing) {
            insertRow(morphKeys.key(keyNumber));
          }
        } else if (missing.size() > 0) {
          findings.add(new MorphStringFinding(ConfigurationCheckSeverity.WARNING, CONFIG_KEY_PREFIX + missing.get(0),
              "Could not get the DDL lock to write the key check rows for keys " + missing + ", will try again at the next "
                  + "startup.", null));
        }
      } finally {
        grouperDdlEngine.releaseDatabaseLock();
      }
      rows = readRows();
    }

    findings.addAll(verify(morphKeys, rows, now));
    return findings;
  }

  /**
   * write one row.  A racing insert from another server fails on the unique index, which is fine: the row which
   * won is verified next
   * @param morphKey
   */
  private static void insertRow(MorphKey morphKey) {
    String configKey = CONFIG_KEY_PREFIX + morphKey.getNumber();
    try {
      GrouperConfigHibernate grouperConfigHibernate = new GrouperConfigHibernate();
      // already ciphertext, so stored as is
      grouperConfigHibernate.setConfigEncrypted(false);
      grouperConfigHibernate.setConfigFileHierarchyDb(CONFIG_HIERARCHY);
      grouperConfigHibernate.setConfigFileNameDb(ConfigFileName.GROUPER_PROPERTIES.getConfigFileName());
      grouperConfigHibernate.setConfigKey(configKey);
      grouperConfigHibernate.setValueToSave(Morph.encryptWithKey(checkText(morphKey), morphKey.getNumber()));
      grouperConfigHibernate.saveOrUpdate(true);
      LOG.info("morphString: wrote key check row " + configKey);
    } catch (RuntimeException re) {
      LOG.warn("morphString: could not write key check row " + configKey + " (another server may have written it at "
          + "the same time): " + re.getMessage());
    }
  }

  /**
   * @param morphKey
   * @return the text to encrypt for a key's row
   */
  private static String checkText(MorphKey morphKey) {
    return CHECK_TEXT + (morphKey.getEncryptStartTimestamp() == null ? "none"
        : MorphKeys.formatTimestamp(morphKey.getEncryptStartTimestamp()));
  }

  /**
   * @param morphKeys
   * @param rows
   * @param now
   * @return numbers of keys configured here, not retired, with no row
   */
  private static List<Integer> missingRows(MorphKeys morphKeys, Map<Integer, GrouperConfigHibernate> rows, Instant now) {
    List<Integer> missing = new ArrayList<Integer>();
    for (MorphKey morphKey : morphKeys.keys()) {
      if (!morphKey.isRetired(now) && !rows.containsKey(morphKey.getNumber())) {
        missing.add(morphKey.getNumber());
      }
    }
    return missing;
  }

  /**
   * @return the rows by key number
   */
  public static Map<Integer, GrouperConfigHibernate> readRows() {
    Map<Integer, GrouperConfigHibernate> rows = new TreeMap<Integer, GrouperConfigHibernate>();
    Set<GrouperConfigHibernate> grouperConfigHibernates = GrouperDAOFactory.getFactory().getConfig()
        .findAll(ConfigFileName.GROUPER_PROPERTIES, null, null);
    for (GrouperConfigHibernate grouperConfigHibernate : GrouperUtil.nonNull(grouperConfigHibernates)) {
      String configKey = grouperConfigHibernate.getConfigKey();
      if (configKey == null || !configKey.startsWith(CONFIG_KEY_PREFIX)) {
        continue;
      }
      Matcher matcher = CONFIG_KEY_PATTERN.matcher(configKey);
      if (matcher.matches()) {
        rows.put(Integer.parseInt(matcher.group(1)), grouperConfigHibernate);
      }
    }
    return rows;
  }

  /**
   * @param morphKeys
   * @param keyNumber a key not configured here
   * @param now
   * @return true if the key would be retired: a higher key here has been encrypting for 60 days
   */
  private static boolean wouldBeRetired(MorphKeys morphKeys, int keyNumber, Instant now) {
    if (keyNumber == 1 && morphKeys.isOriginalFormatRetired(now)) {
      return true;
    }
    for (MorphKey morphKey : morphKeys.keys()) {
      if (morphKey.getNumber() > keyNumber && morphKey.getEncryptStartTimestamp() != null
          && !now.isBefore(morphKey.getEncryptStartTimestamp().plus(MorphKeys.RETIRE_AFTER_DAYS, ChronoUnit.DAYS))) {
        return true;
      }
    }
    return false;
  }

  /**
   * @param row
   * @param keyNumber a key configured here
   * @return the check text of the row, or null if this server's secret is not the one it was written with
   */
  private static String decryptRow(GrouperConfigHibernate row, int keyNumber) {
    String decrypted = null;
    try {
      decrypted = Morph.decryptWithKey(row.retrieveValue(), keyNumber);
    } catch (RuntimeException re) {
      // a different secret
    }
    return decrypted != null && decrypted.startsWith(CHECK_TEXT) ? decrypted : null;
  }

  /**
   * keys whose secret on this server is not the one the key check row was written with, read only.  Nothing shared
   * may be re-encrypted on such a server
   * @param morphKeys
   * @param rows from {@link #readRows()}
   * @param now
   * @return the key numbers, empty if none.  Retired keys and keys without a row are left out
   */
  public static List<Integer> findKeysWithDifferentSecret(MorphKeys morphKeys, Map<Integer, GrouperConfigHibernate> rows,
      Instant now) {
    List<Integer> keyNumbers = new ArrayList<Integer>();
    for (MorphKey morphKey : morphKeys.keys()) {
      GrouperConfigHibernate row = rows.get(morphKey.getNumber());
      if (row != null && !morphKey.isRetired(now) && decryptRow(row, morphKey.getNumber()) == null) {
        keyNumbers.add(morphKey.getNumber());
      }
    }
    return keyNumbers;
  }

  /**
   * verify the rows against this server's keys, read only
   * @param morphKeys
   * @param rows from {@link #readRows()}
   * @param now
   * @return the findings
   */
  public static List<MorphStringFinding> verify(MorphKeys morphKeys, Map<Integer, GrouperConfigHibernate> rows, Instant now) {
    List<MorphStringFinding> findings = new ArrayList<MorphStringFinding>();

    for (Map.Entry<Integer, GrouperConfigHibernate> entry : rows.entrySet()) {
      int keyNumber = entry.getKey();
      String configKey = CONFIG_KEY_PREFIX + keyNumber;
      String setting = MorphStringKeyStatus.keySettingName(keyNumber);
      MorphKey morphKey = morphKeys.key(keyNumber);

      if (morphKey == null) {
        if (!wouldBeRetired(morphKeys, keyNumber, now)) {
          String recommendation = "If other servers have key " + keyNumber + ", configure the same " + setting
              + (keyNumber == 1 ? "" : " and " + setting + MorphKeys.ENCRYPT_START_TIMESTAMP_SUFFIX)
              + " in morphString.properties on this server.";
          // an older key could have been removed on purpose before it retired.  Not if this server does not have the
          // newer key yet
          MorphKey encryptingKey = morphKeys.encryptingKey(now);
          if (encryptingKey != null && encryptingKey.getNumber() > keyNumber) {
            recommendation += "  If you removed key " + keyNumber + " from every server on purpose, and the re-encrypt "
                + "daemon (OTHER_JOB_morphStringReencrypt) had already ended in SUCCESS, delete database config "
                + configKey + ".";
          }
          findings.add(new MorphStringFinding(ConfigurationCheckSeverity.ERROR, setting,
              "morphString key " + keyNumber + " has not retired yet, but is not configured on this server.  Database config "
                  + configKey + " shows that a server has used it.  Values still encrypted with it fail here.",
              recommendation));
        }
        continue;
      }
      if (morphKey.isRetired(now)) {
        continue;
      }

      String decrypted = decryptRow(entry.getValue(), keyNumber);
      if (decrypted == null) {
        findings.add(new MorphStringFinding(ConfigurationCheckSeverity.ERROR, setting,
            "morphString key " + keyNumber + " (" + morphKey.getSource() + ") on this server is a different secret than "
                + "the one database config " + configKey + " was written with.  Values encrypted on other servers fail "
                + "here, and values encrypted here fail there.",
            "Use the same " + setting + " on every server.  Never reuse a key number for a new secret: add a new key "
                + "number instead."));
        continue;
      }

      String recordedStartString = decrypted.substring(CHECK_TEXT.length());
      if (morphKey.getEncryptStartTimestamp() != null && !StringUtils.equals("none", recordedStartString)) {
        Instant recordedStart = null;
        try {
          recordedStart = MorphKeys.parseTimestamp(recordedStartString);
        } catch (RuntimeException re) {
          // not expected, the row is authenticated
        }
        if (recordedStart != null && morphKey.getEncryptStartTimestamp().isAfter(recordedStart)) {
          findings.add(new MorphStringFinding(ConfigurationCheckSeverity.WARNING,
              setting + MorphKeys.ENCRYPT_START_TIMESTAMP_SUFFIX,
              "morphString key " + keyNumber + " encryptStartTimestamp is "
                  + MorphKeys.formatTimestamp(morphKey.getEncryptStartTimestamp()) + ", later than when the key was first "
                  + "used (" + MorphKeys.formatTimestamp(recordedStart) + ").  This keeps the older keys from retiring "
                  + "until " + MorphKeys.RETIRE_AFTER_DAYS + " days after the new time.",
              "Fine if intended, e.g. while restoring an old backup.  Otherwise set it back to "
                  + MorphKeys.formatTimestamp(recordedStart) + "."));
        }
      }
    }

    for (MorphKey morphKey : morphKeys.keys()) {
      if (!morphKey.isRetired(now) && !rows.containsKey(morphKey.getNumber())) {
        findings.add(new MorphStringFinding(ConfigurationCheckSeverity.WARNING,
            MorphStringKeyStatus.keySettingName(morphKey.getNumber()),
            "There is no key check row (database config " + CONFIG_KEY_PREFIX + morphKey.getNumber() + ") for morphString key "
                + morphKey.getNumber() + " yet, so it cannot be compared with other servers.",
            "It is written at the next startup of a UI, WS, daemon or GSH."));
      }
    }
    return findings;
  }
}
