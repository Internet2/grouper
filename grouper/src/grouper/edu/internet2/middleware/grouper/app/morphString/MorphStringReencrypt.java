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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;

import edu.internet2.middleware.grouper.app.morphString.MorphStringValueScanner.EncryptedSetting;
import edu.internet2.middleware.grouper.app.morphString.MorphStringValueScanner.FileValueUse;
import edu.internet2.middleware.grouper.app.morphString.MorphStringValueScanner.ScanResult;
import edu.internet2.middleware.grouper.app.reports.GrouperReportInstanceAttributeNames;
import edu.internet2.middleware.grouper.app.reports.GrouperReportLogic;
import edu.internet2.middleware.grouper.app.reports.GrouperReportSettings;
import edu.internet2.middleware.grouper.app.workflow.GrouperWorkflowInstanceAttributeNames;
import edu.internet2.middleware.grouper.app.workflow.GrouperWorkflowInstanceService;
import edu.internet2.middleware.grouper.app.workflow.GrouperWorkflowSettings;
import edu.internet2.middleware.grouper.attr.value.AttributeAssignValue;
import edu.internet2.middleware.grouper.authentication.GrouperOAuthStore;
import edu.internet2.middleware.grouper.cfg.dbConfig.GrouperConfigHibernate;
import edu.internet2.middleware.grouper.ddl.GrouperDdlUtils;
import edu.internet2.middleware.grouper.file.GrouperFile;
import edu.internet2.middleware.grouper.file.GrouperFileDao;
import edu.internet2.middleware.grouper.file.GrouperFileEncryption;
import edu.internet2.middleware.grouper.file.GrouperFileInstanceReferences;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.config.ConfigPropertiesCascadeBase;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.morphString.Morph;
import edu.internet2.middleware.morphString.MorphFormat.OriginalKeyVariant;
import edu.internet2.middleware.morphString.MorphKey;
import edu.internet2.middleware.morphString.MorphKeys;

/**
 * Re-encrypts stored values with the key which encrypts now, so older keys (and the original format) can
 * retire.  Run daily by the daemon OTHER_JOB_morphStringReencrypt, or from GSH:
 * <pre>
 * new MorphStringReencrypt().assignDryRun(true).reencrypt()
 * </pre>
 * Sources: database config rows marked encrypted (including OAuth signing keys), grouper_password password hashes,
 * grouper_oauth_client secrets, report and workflow instance encryption keys.  From
 * {@link MorphStringKeyStatus#FILE_VALUES_MOVED_DAYS_BEFORE_RETIRE} days before an older key retires, values in
 * config files layered with database config are saved to database config, re-encrypted (the file value is then
 * no longer used).  Only the value Grouper uses is saved, never one which another file or database config overrides, and
 * only the config files of the server this runs on are seen.  grouper.hibernate.properties values are only reported.  Report and workflow files in
 * grouper_file in the original format are saved as plain text, or encrypted if grouper.properties
 * grouperFile.database.encrypt is true (GRP-7676), whatever key encrypts.
 * <p>
 * Writes nothing at all if a key on this server is a different secret than its key check row was written with
 * ({@link MorphStringKeyCheckRows}): the other servers could not read what it writes.
 * <p>
 * Except those files, only writes once a key 2+ encrypts.  A value is only rewritten when it decrypts with the key its format names
 * (never by trying keys), the clear text is plausible for the source, the new value decrypts back to the same
 * text, and the stored value has not changed meanwhile.  Database config and attribute values are saved normally
 * (audit and history), so a conversion can be reverted.  Values (clear or encrypted) are never logged, only where
 * they are.
 */
public class MorphStringReencrypt {

  /** logger */
  private static final Log LOG = GrouperUtil.getLog(MorphStringReencrypt.class);

  /** most locations listed per kind in the report */
  private static final int MAX_LISTED = 20;

  /** password hash: SHA-256 hex */
  private static final Pattern PASSWORD_HASH_PATTERN = Pattern.compile("^[0-9a-f]{64}$");

  /** OAuth client secret: a UUID */
  private static final Pattern OAUTH_SECRET_PATTERN = Pattern.compile(
      "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

  /** report and workflow instance keys: 16 letters and digits, or (v7.11.0+) base64 of 32 bytes */
  private static final Pattern INSTANCE_KEY_PATTERN = Pattern.compile("^([A-Za-z0-9]{16}|[A-Za-z0-9+/]{43}=)$");

  /** grouper_file rows converted per batch */
  private static final int FILE_BATCH_SIZE = 20;

  /** true to count and report only */
  private boolean dryRun = false;

  /** when it runs, for tests */
  private Instant now = null;

  /** counts by name, in a stable order */
  private final Map<String, Integer> counts = new LinkedHashMap<String, Integer>();

  /** locations by kind of problem or action */
  private final Map<String, Set<String>> locations = new LinkedHashMap<String, Set<String>>();

  /** the key which encrypts, or null if nothing is written */
  private MorphKey encryptingKey = null;

  /**
   * @param dryRun1 true to count and report only
   * @return this for chaining
   */
  public MorphStringReencrypt assignDryRun(boolean dryRun1) {
    this.dryRun = dryRun1;
    return this;
  }

  /**
   * @param now1 when it runs (tests)
   * @return this for chaining
   */
  public MorphStringReencrypt assignNow(Instant now1) {
    this.now = now1;
    return this;
  }

  /**
   * @return counts by name: alreadyCurrent, convertedFromOriginal, convertedFromOldKey, notDecryptable,
   * suspicious, verifyFailed, changedMeanwhile, fileValuesOnOldKey, fileValuesMoved, hibernateFileValuesOnOldKey,
   * fileValuesNotUsed (overridden, remove them from the file), fileValuesToReplaceByHand (the file overrides database config,
   * or the value comes from an expression, e.g. an environment variable),
   * databaseFilesConverted, databaseFilesNoInstanceKey, oauthSecretsInPlainText (encrypted once a key 2+ encrypts),
   * keyCheckFailed (nothing was written)
   */
  public Map<String, Integer> getCounts() {
    return this.counts;
  }

  /**
   * @param name
   * @return the count, 0 if none
   */
  public int count(String name) {
    Integer count = this.counts.get(name);
    return count == null ? 0 : count;
  }

  /**
   * @return true if some values could not be converted (not decryptable, suspicious, or did not verify), or nothing
   * was since the key check failed
   */
  public boolean hasProblems() {
    return this.count("keyCheckFailed") > 0 || this.count("notDecryptable") > 0 || this.count("suspicious") > 0 || this.count("verifyFailed") > 0;
  }

  /**
   * @param name
   */
  private void increment(String name) {
    this.counts.put(name, this.count(name) + 1);
  }

  /**
   * @param kind
   * @param location e.g. grouper_password id abc, never a value
   */
  private void note(String kind, String location) {
    this.increment(kind);
    Set<String> set = this.locations.get(kind);
    if (set == null) {
      set = new TreeSet<String>();
      this.locations.put(kind, set);
    }
    set.add(location);
  }

  /**
   * re-encrypt everything which can be
   * @return the report, no values
   */
  public String reencrypt() {
    if (this.now == null) {
      this.now = Instant.now();
    }
    for (String name : new String[] {"alreadyCurrent", "convertedFromOriginal", "convertedFromOldKey", "notDecryptable",
        "suspicious", "verifyFailed", "changedMeanwhile"}) {
      this.counts.put(name, 0);
    }
    MorphKeys morphKeys = MorphKeys.retrieve();
    MorphKey currentKey = morphKeys.encryptingKey(this.now);
    if (currentKey != null && currentKey.getNumber() >= 2) {
      this.encryptingKey = currentKey;
    }

    String keyCheckProblem = this.checkKeys(morphKeys);
    if (keyCheckProblem != null) {
      this.increment("keyCheckFailed");
      LOG.error(keyCheckProblem);
      return keyCheckProblem;
    }

    this.reencryptConfigRows();
    this.reencryptPasswords();
    this.reencryptOAuthClientSecrets();
    // before the instance keys, and whatever key encrypts: this does not depend on key 2
    this.convertDatabaseFiles();
    this.reencryptInstanceKeys(GrouperReportSettings.reportConfigStemName() + ":"
        + GrouperReportInstanceAttributeNames.GROUPER_REPORT_INSTANCE_ENCRYPTION_KEY, "report instance key");
    this.reencryptInstanceKeys(GrouperWorkflowSettings.workflowStemName() + ":"
        + GrouperWorkflowInstanceAttributeNames.GROUPER_WORKFLOW_INSTANCE_ENCRYPTION_KEY, "workflow instance key");
    this.fileValues(morphKeys);

    String report = this.report(currentKey);
    if (this.hasProblems()) {
      LOG.error(report);
    } else {
      LOG.info(report);
    }
    return report;
  }

  /**
   * Compare this server's keys with the key check rows before anything is written.  If the encrypting key has no
   * row yet it is written first (not in a dry run)
   * @param morphKeys
   * @return why nothing may be written, or null if the keys are fine
   */
  private String checkKeys(MorphKeys morphKeys) {
    Map<Integer, GrouperConfigHibernate> rows = MorphStringKeyCheckRows.readRows();
    if (this.encryptingKey != null && !this.dryRun && !rows.containsKey(this.encryptingKey.getNumber())) {
      // takes the DDL lock.  Another server may write it at the same time, so read them again
      MorphStringKeyCheckRows.ensureAndVerify();
      rows = MorphStringKeyCheckRows.readRows();
      if (!rows.containsKey(this.encryptingKey.getNumber())) {
        return "Nothing re-encrypted: there is no key check row (database config " + MorphStringKeyCheckRows.CONFIG_KEY_PREFIX
            + this.encryptingKey.getNumber() + ") and it could not be written, so key " + this.encryptingKey.getNumber()
            + " cannot be compared with the other servers.  The next run tries again.";
      }
    }
    List<Integer> keyNumbers = MorphStringKeyCheckRows.findKeysWithDifferentSecret(morphKeys, rows, this.now);
    if (keyNumbers.size() == 0) {
      return null;
    }
    List<String> settings = new ArrayList<String>();
    for (Integer keyNumber : keyNumbers) {
      settings.add(MorphStringKeyStatus.keySettingName(keyNumber));
    }
    return "Nothing re-encrypted: on this server (" + GrouperUtil.hostname() + ") " + StringUtils.join(settings, ", ")
        + " in morphString.properties is a different secret than the key check row in the database (database config "
        + MorphStringKeyCheckRows.CONFIG_KEY_PREFIX + "N) was written with, so other servers could not read what this server "
        + "writes.  Use the same secret on every server.";
  }

  /**
   * @param currentKey the key which encrypts now, or null
   * @return the report, no values
   */
  private String report(MorphKey currentKey) {
    StringBuilder result = new StringBuilder();
    if (this.encryptingKey == null) {
      result.append("Nothing re-encrypted: ").append(currentKey == null ? "no key encrypts yet"
          : "key 1 is the only key, add a key 2 (MorphStringGsh.newKeySettings())").append(".  ");
    } else if (this.dryRun) {
      result.append("Dry run, nothing saved, would re-encrypt with key ").append(this.encryptingKey.getNumber()).append(".  ");
    } else {
      result.append("Re-encrypted with key ").append(this.encryptingKey.getNumber()).append(".  ");
    }
    result.append(GrouperUtil.mapToString(this.counts));
    for (Map.Entry<String, Set<String>> entry : this.locations.entrySet()) {
      result.append("\n").append(entry.getKey()).append(": ");
      int i = 0;
      for (String location : entry.getValue()) {
        if (i == MAX_LISTED) {
          result.append(", and ").append(entry.getValue().size() - MAX_LISTED).append(" more");
          break;
        }
        result.append(i == 0 ? "" : ", ").append(location);
        i++;
      }
    }
    result.append("\nConfig files were only checked on this server (").append(GrouperUtil.hostname())
        .append("), see the configuration review on the others.");
    return result.toString();
  }

  /**
   * whether a decrypted value looks like text Grouper encrypted: no control characters except tab, CR and LF,
   * and no replacement characters (bytes which were not valid text)
   * @param clearText
   * @return true if plausible
   */
  public static boolean isPlausibleText(String clearText) {
    if (clearText == null) {
      return false;
    }
    for (int i = 0; i < clearText.length(); i++) {
      char c = clearText.charAt(i);
      if (c == '\uFFFD') {
        return false;
      }
      if (Character.isISOControl(c) && c != '\t' && c != '\r' && c != '\n') {
        return false;
      }
    }
    return true;
  }

  /**
   * The new value for a stored value, or null if it is left as it is (counted, and noted if it is a problem)
   * @param stored the stored encrypted value
   * @param location where it is, for the report
   * @param shape the clear text must match this, or null for any plausible text
   * @return the value encrypted with the key which encrypts now, or null to leave it
   */
  private String newValue(String stored, String location, Pattern shape) {
    Integer keyNumber = Morph.keyNumberOf(stored, OriginalKeyVariant.SERVER);
    if (keyNumber == null) {
      // not encrypted, or the original format after key 1 retired
      this.note("notDecryptable", location);
      return null;
    }
    // decrypt even values on the current key: one encrypted with a different secret for that key number (e.g.
    // copied from another environment) does not work here and is reported
    String clearText = null;
    try {
      clearText = Morph.decryptWithKey(stored, keyNumber);
    } catch (RuntimeException re) {
      this.note("notDecryptable", location);
      return null;
    }
    if (this.encryptingKey != null && keyNumber == this.encryptingKey.getNumber()) {
      this.increment("alreadyCurrent");
      return null;
    }
    if (!isPlausibleText(clearText) || (shape != null && !shape.matcher(clearText).matches())) {
      this.note("suspicious", location);
      return null;
    }
    if (this.encryptingKey == null) {
      // nothing is written until a key 2+ encrypts
      this.increment(keyNumber == 1 ? "onOriginal" : "onOldKey");
      return null;
    }
    String encrypted = this.encryptAndVerify(clearText, location);
    if (encrypted != null) {
      this.increment(keyNumber == 1 ? "convertedFromOriginal" : "convertedFromOldKey");
    }
    return encrypted;
  }

  /**
   * encrypt with the key which encrypts now, and check that it decrypts to the same text
   * @param clearText
   * @param location where it is, for the report
   * @return the encrypted value, or null if it did not verify (noted)
   */
  private String encryptAndVerify(String clearText, String location) {
    String encrypted = Morph.encrypt(clearText);
    String check = null;
    try {
      check = Morph.decryptWithKey(encrypted, this.encryptingKey.getNumber());
    } catch (RuntimeException re) {
      // counted below
    }
    if (!StringUtils.equals(clearText, check)) {
      this.note("verifyFailed", location);
      return null;
    }
    return encrypted;
  }

  /**
   * database config rows marked encrypted, saved normally (audit and history)
   */
  private void reencryptConfigRows() {
    Set<GrouperConfigHibernate> grouperConfigHibernates = GrouperDAOFactory.getFactory().getConfig().findAll(null, null, null);
    boolean changed = false;
    for (GrouperConfigHibernate grouperConfigHibernate : GrouperUtil.nonNull(grouperConfigHibernates)) {
      if (!grouperConfigHibernate.isConfigEncrypted()) {
        continue;
      }
      String location = "database config " + grouperConfigHibernate.getConfigFileNameDb() + " "
          + grouperConfigHibernate.getConfigKey();
      String stored = grouperConfigHibernate.retrieveValue();
      String encrypted = this.newValue(stored, location, null);
      if (encrypted == null || this.dryRun) {
        continue;
      }
      // read it again, it may have been edited meanwhile
      GrouperConfigHibernate current = GrouperDAOFactory.getFactory().getConfig().findById(grouperConfigHibernate.getId(), false);
      if (current == null || !current.isConfigEncrypted() || !StringUtils.equals(stored, current.retrieveValue())) {
        this.note("changedMeanwhile", location);
        continue;
      }
      current.setValueToSave(encrypted);
      current.saveOrUpdate(false);
      changed = true;
    }
    if (changed) {
      ConfigPropertiesCascadeBase.clearCache();
    }
  }

  /**
   * grouper_password password hashes (public key rows are not encrypted).  Written in a batch, each row only if
   * it still has the value which was read
   */
  private void reencryptPasswords() {
    List<Object[]> rows = new GcDbAccess().sql("select id, username, the_password from grouper_password where is_hashed = 'T'")
        .selectList(Object[].class);
    List<List<Object>> batchBindVars = new ArrayList<List<Object>>();
    List<String> batchLocations = new ArrayList<String>();
    for (Object[] row : GrouperUtil.nonNull(rows)) {
      String location = "grouper_password " + row[1] + " (id " + row[0] + ")";
      String stored = (String)row[2];
      if (StringUtils.isBlank(stored)) {
        continue;
      }
      String encrypted = this.newValue(stored, location, PASSWORD_HASH_PATTERN);
      if (encrypted != null) {
        batchBindVars.add(GrouperUtil.toListObject(encrypted, row[0], stored));
        batchLocations.add(location);
      }
    }
    this.executeConditionalBatch("update grouper_password set the_password = ? where id = ? and the_password = ?",
        batchBindVars, batchLocations);
  }

  /**
   * grouper_oauth_client secrets.  Old rows may hold a clear secret: it is encrypted, and the client is listed since
   * it should be registered again (the secret was readable in the database).  Written in a batch, each row only if it
   * still has the value which was read
   */
  private void reencryptOAuthClientSecrets() {
    List<Object[]> rows = new GcDbAccess().sql(
        "select internal_id, client_id, client_secret from grouper_oauth_client where client_secret is not null")
        .selectList(Object[].class);
    List<List<Object>> batchBindVars = new ArrayList<List<Object>>();
    List<String> batchLocations = new ArrayList<String>();
    for (Object[] row : GrouperUtil.nonNull(rows)) {
      String stored = (String)row[2];
      if (StringUtils.isBlank(stored)) {
        continue;
      }
      String location = "grouper_oauth_client " + row[1];
      String encrypted = null;
      if (GrouperOAuthStore.isGeneratedSecret(stored)) {
        this.note("oauthSecretsInPlainText", location);
        if (this.encryptingKey != null) {
          encrypted = this.encryptAndVerify(stored, location);
        }
      } else {
        encrypted = this.newValue(stored, location, OAUTH_SECRET_PATTERN);
      }
      if (encrypted != null) {
        batchBindVars.add(GrouperUtil.toListObject(encrypted, row[0], stored));
        batchLocations.add(location);
      }
    }
    this.executeConditionalBatch(
        "update grouper_oauth_client set client_secret = ? where internal_id = ? and client_secret = ?",
        batchBindVars, batchLocations);
  }

  /**
   * run a batch of updates which each only apply if the row still has the old value
   * @param sql update ... set col = ? where id = ? and col = ?
   * @param batchBindVars new value, id, old value
   * @param batchLocations where each is, for the report
   */
  private void executeConditionalBatch(String sql, List<List<Object>> batchBindVars, List<String> batchLocations) {
    if (this.dryRun || batchBindVars.size() == 0) {
      return;
    }
    int[] results = new GcDbAccess().sql(sql).batchBindVars(batchBindVars).executeBatchSql();
    for (int i = 0; i < batchLocations.size() && results != null && i < results.length; i++) {
      // 0 rows: edited meanwhile (some drivers report SUCCESS_NO_INFO, which is less than 0)
      if (results[i] == 0) {
        this.note("changedMeanwhile", batchLocations.get(i));
      }
    }
  }

  /**
   * GRP-7676: report and workflow files in grouper_file in the original format are decrypted with their instance key
   * and saved as plain text, or encrypted if grouperFile.database.encrypt is true, in batches.  Rows which are already
   * plain text or encrypted by v7.11.0+ are left, whatever the setting.  A row whose instance (and so key) is not found
   * is counted and listed, it cannot be read anyway.  Contents are never logged
   */
  private void convertDatabaseFiles() {
    this.counts.put("databaseFilesConverted", 0);
    this.counts.put("databaseFilesNoInstanceKey", 0);

    // only rows in the original format, which has no prefix: varchar, or clob (the first characters)
    String plainLike = GrouperFileEncryption.DATABASE_PLAIN_PREFIX + "%";
    String encryptedLike = GrouperFileEncryption.DATABASE_ENCRYPTED_PREFIX + "%";
    int prefixLength = Math.max(GrouperFileEncryption.DATABASE_PLAIN_PREFIX.length(),
        GrouperFileEncryption.DATABASE_ENCRYPTED_PREFIX.length());
    String clobStart = GrouperDdlUtils.isOracle() ? "dbms_lob.substr(file_contents_clob, " + prefixLength + ", 1)"
        : "substr(file_contents_clob, 1, " + prefixLength + ")";
    List<String> fileIds = new GcDbAccess().sql("select id from grouper_file where system_name in (?, ?) and ("
        + "(file_contents_varchar is not null and file_contents_varchar not like ? "
        + "and file_contents_varchar not like ?) "
        + "or (file_contents_varchar is null and file_contents_clob is not null and " + clobStart + " not like ? "
        + "and " + clobStart + " not like ?))")
        .addBindVar(GrouperReportLogic.GROUPER_REPORT_SYSTEM_NAME).addBindVar(GrouperWorkflowInstanceService.GROUPER_WORKFLOW_SYSTEM_NAME)
        .addBindVar(plainLike).addBindVar(encryptedLike).addBindVar(plainLike).addBindVar(encryptedLike)
        .selectList(String.class);
    if (GrouperUtil.length(fileIds) == 0) {
      return;
    }

    Map<String, String> encryptedKeyByFileId = new HashMap<String, String>();
    try {
      encryptedKeyByFileId.putAll(GrouperFileInstanceReferences.reportFileKeys());
      encryptedKeyByFileId.putAll(GrouperFileInstanceReferences.workflowFileKeys());
    } catch (RuntimeException re) {
      LOG.error("Cannot find the report and workflow instance keys, not converting files", re);
      this.note("notDecryptable", "report and workflow files (instances could not be read)");
      return;
    }

    List<List<Object>> batchBindVars = new ArrayList<List<Object>>();
    List<String> batchLocations = new ArrayList<String>();
    for (String fileId : fileIds) {
      String location = "report or workflow file (grouper_file id " + fileId + ")";
      String encryptedKey = encryptedKeyByFileId.get(fileId);
      if (StringUtils.isBlank(encryptedKey)) {
        this.note("databaseFilesNoInstanceKey", location);
        continue;
      }
      GrouperFile grouperFile = GrouperFileDao.findById(fileId, false);
      if (grouperFile == null) {
        this.note("changedMeanwhile", location);
        continue;
      }
      String stored = grouperFile.retrieveValue();
      if (!GrouperFileEncryption.isDatabaseValueOriginal(stored)) {
        continue;
      }
      String contents = null;
      String newStored = null;
      try {
        contents = GrouperFileEncryption.databaseValueToContents(stored, encryptedKey);
      } catch (RuntimeException re) {
        // never log the value or the key
        this.note("notDecryptable", location);
        continue;
      }
      if (!isPlausibleText(contents)) {
        this.note("suspicious", location);
        continue;
      }
      try {
        newStored = GrouperFileEncryption.databaseValue(contents, Morph.decrypt(encryptedKey));
        if (!StringUtils.equals(contents, GrouperFileEncryption.databaseValueToContents(newStored, encryptedKey))) {
          this.note("verifyFailed", location);
          continue;
        }
      } catch (RuntimeException re) {
        this.note("verifyFailed", location);
        continue;
      }
      this.increment("databaseFilesConverted");
      if (this.dryRun) {
        continue;
      }
      // GrouperFile is optimistic locked, which the batch store does not do, so: an update which only applies if
      // the row has not changed since it was read (same version)
      Long oldVersion = grouperFile.getHibernateVersionNumber();
      grouperFile.setValueToSave(newStored);
      long nowMicros = System.currentTimeMillis() * 1000L;
      if (grouperFile.getUpdatedOnMicros() != null && nowMicros <= grouperFile.getUpdatedOnMicros()) {
        nowMicros = grouperFile.getUpdatedOnMicros() + 1;
      }
      batchBindVars.add(GrouperUtil.toListObject(grouperFile.getFileContentsVarcharDb(), grouperFile.getFileContentsClobDb(),
          grouperFile.getFileContentsBytes(), nowMicros, oldVersion == null ? 1L : oldVersion + 1, fileId, oldVersion));
      batchLocations.add(location);
      if (batchBindVars.size() == FILE_BATCH_SIZE) {
        this.executeFileBatch(batchBindVars, batchLocations);
        batchBindVars.clear();
        batchLocations.clear();
      }
    }
    if (batchBindVars.size() > 0) {
      this.executeFileBatch(batchBindVars, batchLocations);
    }
  }

  /**
   * save a batch of converted grouper_file rows, each only if its version did not change
   * @param batchBindVars varchar, clob, bytes, updated micros, new version, id, old version
   * @param batchLocations where each is, for the report
   */
  private void executeFileBatch(List<List<Object>> batchBindVars, List<String> batchLocations) {
    this.executeConditionalBatch("update grouper_file set file_contents_varchar = ?, file_contents_clob = ?, "
        + "file_contents_bytes = ?, updated_on_micros = ?, hibernate_version_number = ? "
        + "where id = ? and hibernate_version_number = ?", batchBindVars, batchLocations);
  }

  /**
   * report or workflow instance encryption keys, attribute values saved normally (history)
   * @param attributeDefNameName
   * @param label
   */
  private void reencryptInstanceKeys(String attributeDefNameName, String label) {
    List<Object[]> rows = new GcDbAccess().sql("select v.id, v.value_string from grouper_attribute_assign_value v, "
        + "grouper_attribute_assign a, grouper_attribute_def_name n where v.attribute_assign_id = a.id "
        + "and a.attribute_def_name_id = n.id and n.name = ? and v.value_string is not null")
        .addBindVar(attributeDefNameName).selectList(Object[].class);
    for (Object[] row : GrouperUtil.nonNull(rows)) {
      String id = (String)row[0];
      String stored = (String)row[1];
      String location = label + " (attribute value id " + id + ")";
      String encrypted = this.newValue(stored, location, INSTANCE_KEY_PATTERN);
      if (encrypted == null || this.dryRun) {
        continue;
      }
      AttributeAssignValue attributeAssignValue = GrouperDAOFactory.getFactory().getAttributeAssignValue().findById(id, false);
      if (attributeAssignValue == null || !StringUtils.equals(stored, attributeAssignValue.getValueString())) {
        this.note("changedMeanwhile", location);
        continue;
      }
      attributeAssignValue.setValueString(encrypted);
      attributeAssignValue.saveOrUpdate();
    }
  }

  /**
   * Values in config files on an older key: reported.  From FILE_VALUES_MOVED_DAYS_BEFORE_RETIRE days before the
   * key retires, saved re-encrypted to database config (same file and key).  A value which Grouper does not use, or which
   * database config would not replace, is only reported.  grouper.hibernate.properties has no database layer, so it is only reported
   * @param morphKeys
   */
  private void fileValues(MorphKeys morphKeys) {
    if (this.encryptingKey == null) {
      return;
    }
    ScanResult scanResult = MorphStringValueScanner.scan();
    for (EncryptedSetting encryptedSetting : scanResult.getEncryptedSettings()) {
      if (encryptedSetting.isDatabase() || encryptedSetting.getKeyNumber() >= this.encryptingKey.getNumber()) {
        continue;
      }
      if (StringUtils.equals(MorphStringValueScanner.HIBERNATE_CONFIG_FILE, encryptedSetting.getConfigFileName())) {
        this.note("hibernateFileValuesOnOldKey", encryptedSetting.toString());
        continue;
      }
      if (encryptedSetting.getFileValueUse() == FileValueUse.NOT_USED) {
        // saving it would replace the value Grouper uses with this one
        this.note("fileValuesNotUsed", encryptedSetting.toString());
        continue;
      }
      if (encryptedSetting.getFileValueUse() == FileValueUse.USED_AFTER_DATABASE
          || encryptedSetting.getFileValueUse() == FileValueUse.USED_FROM_EXPRESSION) {
        // a database entry would have no effect, or the value is e.g. in an environment variable
        this.note("fileValuesToReplaceByHand", encryptedSetting.toString());
        continue;
      }
      MorphKey oldKey = morphKeys.key(encryptedSetting.getKeyNumber());
      Instant retire = oldKey == null ? null : oldKey.getRetireTimestamp();
      boolean moveNow = retire != null
          && !this.now.isBefore(retire.minus(MorphStringKeyStatus.FILE_VALUES_MOVED_DAYS_BEFORE_RETIRE, ChronoUnit.DAYS));
      if (!moveNow) {
        this.note("fileValuesOnOldKey", encryptedSetting.toString());
        continue;
      }
      String clearText = null;
      try {
        clearText = encryptedSetting.isClientVariant() ? Morph.decryptClientValue(encryptedSetting.retrieveEncryptedValue())
            : Morph.decrypt(encryptedSetting.retrieveEncryptedValue());
      } catch (RuntimeException re) {
        this.note("notDecryptable", encryptedSetting.toString());
        continue;
      }
      if (!isPlausibleText(clearText)) {
        this.note("suspicious", encryptedSetting.toString());
        continue;
      }
      if (this.dryRun) {
        this.note("fileValuesToMove", encryptedSetting.toString());
        continue;
      }
      String encrypted = Morph.encrypt(clearText);
      if (!StringUtils.equals(clearText, Morph.decrypt(encrypted))) {
        this.note("verifyFailed", encryptedSetting.toString());
        continue;
      }
      GrouperConfigHibernate grouperConfigHibernate = new GrouperConfigHibernate();
      grouperConfigHibernate.setConfigEncrypted(true);
      grouperConfigHibernate.setConfigFileHierarchyDb("INSTITUTION");
      grouperConfigHibernate.setConfigFileNameDb(encryptedSetting.getConfigFileName());
      grouperConfigHibernate.setConfigKey(encryptedSetting.getConfigKey());
      grouperConfigHibernate.setConfigComment("Saved by the morphString conversion daemon, re-encrypted from the config "
          + "file, so the value keeps working after key " + encryptedSetting.getKeyNumber() + " retires.  To move it back: "
          + "copy this encrypted value into the file and delete this entry");
      grouperConfigHibernate.setValueToSave(encrypted);
      grouperConfigHibernate.saveOrUpdate(true);
      this.note("fileValuesMoved", encryptedSetting.toString() + ", the file value is no longer used: remove it");
    }
    ConfigPropertiesCascadeBase.clearCache();
  }
}
