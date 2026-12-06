/*******************************************************************************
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
 ******************************************************************************/
package edu.internet2.middleware.grouper.authentication;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.apache.commons.logging.Log;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.audit.AuditType;
import edu.internet2.middleware.grouper.audit.AuditTypeBuiltin;
import edu.internet2.middleware.grouper.authentication.GrouperOAuthSigningKey.SigningKey;
import edu.internet2.middleware.grouper.authentication.GrouperOAuthSigningKey.SigningKeySet;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.cfg.dbConfig.ConfigFileName;
import edu.internet2.middleware.grouper.cfg.dbConfig.GrouperConfigHibernate;
import edu.internet2.middleware.grouper.exception.GrouperSessionException;
import edu.internet2.middleware.grouper.misc.GrouperSessionHandler;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;

/**
 * GRP-7652: rotate the OAuth access token signing key.  The rotation daemon
 * (OTHER_JOB_oauthSigningKeyRotateDaemon) runs this every day with no options, and it only acts when
 * something is due:
 * <ul>
 * <li>create the next key when the newest key is close to grouper.oauth.signingKey.rotateEveryDays old.
 *   The new key starts signing grouper.oauth.signingKey.publishDelayHours later, so every container
 *   has loaded it (and could publish it) before any token names it.</li>
 * <li>remove a key once a newer key has been signing for longer than the access token lifetime
 *   (grouper.oauth.accessToken.expirationSeconds) plus an hour, since every token it signed has expired.</li>
 * <li>delete point in time config rows and config audit entries of signing keys which are older than
 *   grouper.oauth.signingKey.historyRetentionDays.</li>
 * </ul>
 * Nothing is stored about the daemon's own runs: each key's state comes from its activation time, so a
 * missed run just catches up on the next one.
 *
 * <p>From GSH:</p>
 * <pre>
 * // what the daemon does
 * new GrouperOAuthSigningKeyRotate().execute();
 *
 * // create a new key now, even if not due; it still waits the publish delay before signing
 * new GrouperOAuthSigningKeyRotate().assignForce(true).execute();
 *
 * // suspected compromise: the new key signs now, and every other key is removed now.  Outstanding
 * // tokens stop working and MCP clients have to authorize again
 * new GrouperOAuthSigningKeyRotate().assignActivateImmediately(true).assignRemoveOldKeysImmediately(true).execute();
 * </pre>
 */
public class GrouperOAuthSigningKeyRotate {

  /** logger */
  private static final Log LOG = GrouperUtil.getLog(GrouperOAuthSigningKeyRotate.class);

  /** extra time a retired key is kept after its last token expired, for clock skew and config caches */
  private static final long RETIRED_KEY_MARGIN_MILLIS = 60 * 60 * 1000L;

  /** an audit entry column name we put in SQL, checked so nothing else can be */
  private static final Pattern AUDIT_STRING_FIELD_PATTERN = Pattern.compile("^string0[1-8]$");

  /** config file of the signing keys */
  private static final String CONFIG_FILE_NAME = ConfigFileName.GROUPER_PROPERTIES.getConfigFileName();

  /**
   * the config keys of signing key material, as SQL like patterns: the private key, public key and
   * activation time of every kid key, and the legacy private and public key (the % may be empty).
   * Other grouper.oauth.signingKey.* settings (rotateEveryDays etc) are not matched, so the history of
   * admins changing them is kept.
   */
  private static final String[] KEY_MATERIAL_LIKE_PATTERNS = new String[] {
      GrouperOAuthSigningKey.CONFIG_PREFIX + "%privateKey",
      GrouperOAuthSigningKey.CONFIG_PREFIX + "%publicKey",
      GrouperOAuthSigningKey.CONFIG_PREFIX + "%" + GrouperOAuthSigningKey.SUFFIX_ACTIVATE_MILLIS.substring(1)};

  /** create a new key even if one is not due */
  private boolean force = false;

  /** the new key signs right away instead of after the publish delay; implies force */
  private boolean activateImmediately = false;

  /** remove every key except the new one right away; requires activateImmediately */
  private boolean removeOldKeysImmediately = false;

  /** delete old point in time config rows and audit entries of signing keys */
  private boolean cleanupHistory = true;

  /** current time, can be set for tests */
  private Long nowMillis = null;

  /**
   * create a new key even if one is not due (and even if OAuth has never been used).  The new key still
   * waits grouper.oauth.signingKey.publishDelayHours before signing, unless activateImmediately.
   * @param theForce
   * @return this for chaining
   */
  public GrouperOAuthSigningKeyRotate assignForce(boolean theForce) {
    this.force = theForce;
    return this;
  }

  /**
   * the new key signs right away instead of after the publish delay.  Implies force.  Other containers
   * may not have loaded the key yet; they reload the keys when a token names a kid they do not know.
   * @param theActivateImmediately
   * @return this for chaining
   */
  public GrouperOAuthSigningKeyRotate assignActivateImmediately(boolean theActivateImmediately) {
    this.activateImmediately = theActivateImmediately;
    return this;
  }

  /**
   * remove every key except the new one right away, so tokens they signed stop working.  For a
   * suspected key compromise.  Requires activateImmediately, so there is a key which signs.
   * @param theRemoveOldKeysImmediately
   * @return this for chaining
   */
  public GrouperOAuthSigningKeyRotate assignRemoveOldKeysImmediately(boolean theRemoveOldKeysImmediately) {
    this.removeOldKeysImmediately = theRemoveOldKeysImmediately;
    return this;
  }

  /**
   * delete point in time config rows and config audit entries of signing keys older than
   * grouper.oauth.signingKey.historyRetentionDays (default true)
   * @param theCleanupHistory
   * @return this for chaining
   */
  public GrouperOAuthSigningKeyRotate assignCleanupHistory(boolean theCleanupHistory) {
    this.cleanupHistory = theCleanupHistory;
    return this;
  }

  /**
   * for tests: the time to treat as now
   * @param theNowMillis
   * @return this for chaining
   */
  GrouperOAuthSigningKeyRotate assignNowMillis(long theNowMillis) {
    this.nowMillis = theNowMillis;
    return this;
  }

  /**
   * @return grouper.oauth.signingKey.rotateEveryDays, 0 or less means scheduled rotation is off
   */
  static int rotateEveryDays() {
    return GrouperConfig.retrieveConfig().propertyValueInt("grouper.oauth.signingKey.rotateEveryDays", 7);
  }

  /**
   * @return grouper.oauth.signingKey.publishDelayHours
   */
  static int publishDelayHours() {
    return Math.max(0, GrouperConfig.retrieveConfig().propertyValueInt("grouper.oauth.signingKey.publishDelayHours", 24));
  }

  /**
   * @return grouper.oauth.signingKey.historyRetentionDays, 0 or less means do not delete history
   */
  static int historyRetentionDays() {
    return GrouperConfig.retrieveConfig().propertyValueInt("grouper.oauth.signingKey.historyRetentionDays", 60);
  }

  /**
   * @return the access token lifetime in millis, same config and default as when tokens are signed
   */
  static long tokenLifetimeMillis() {
    return GrouperConfig.retrieveConfig().propertyValueInt("grouper.oauth.accessToken.expirationSeconds", 3600) * 1000L;
  }

  /**
   * rotate (if due or forced), remove retired keys, and clean up history.  Runs as root.
   * @return what was done
   */
  public GrouperOAuthSigningKeyRotateResult execute() {

    if (this.removeOldKeysImmediately && !this.activateImmediately) {
      throw new RuntimeException("removeOldKeysImmediately requires activateImmediately, otherwise no key would sign "
          + "until the new key activates");
    }

    return (GrouperOAuthSigningKeyRotateResult) GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {

      @Override
      public Object callback(GrouperSession grouperSession) throws GrouperSessionException {
        return GrouperOAuthSigningKeyRotate.this.executeAsRoot();
      }
    });
  }

  /**
   * the work of execute, in a root session
   * @return what was done
   */
  private GrouperOAuthSigningKeyRotateResult executeAsRoot() {

    GrouperOAuthSigningKeyRotateResult result = new GrouperOAuthSigningKeyRotateResult();

    long now = this.nowMillis != null ? this.nowMillis : System.currentTimeMillis();

    // read the keys from the database, not from this JVM's config cache, since another node may have
    // just changed them
    GrouperConfigHibernate.clearConfigsInMemory(CONFIG_FILE_NAME);
    SigningKeySet keySet = GrouperOAuthSigningKey.loadKeySetFromConfig();

    // ---- create the next key if due
    SigningKey createdKey = null;
    String notRotatedReason = this.rotationNotDueReason(keySet, now);
    if (notRotatedReason == null) {
      long activateMillis = this.activateImmediately ? now : now + publishDelayHours() * 60L * 60L * 1000L;
      createdKey = GrouperOAuthSigningKey.createKey(activateMillis);
      result.setCreatedKid(createdKey.getKid());
      result.setCreatedKeyActivateMillis(activateMillis);
      LOG.info("Created OAuth signing key " + createdKey.getKid() + ", signs from " + new java.util.Date(activateMillis));
    } else {
      result.setNotRotatedReason(notRotatedReason);
    }

    // ---- remove keys which are no longer needed
    List<SigningKey> keysToRemove = new ArrayList<SigningKey>();
    if (this.removeOldKeysImmediately) {
      keysToRemove.addAll(keySet.getKeys());
    } else {
      long retireAfterMillis = tokenLifetimeMillis() + RETIRED_KEY_MARGIN_MILLIS;
      for (SigningKey key : keySet.getKeys()) {
        if (isRetiredLongEnough(keySet, key, now, retireAfterMillis)) {
          keysToRemove.add(key);
        }
      }
    }
    for (SigningKey key : keysToRemove) {
      GrouperOAuthSigningKey.deleteKey(key);
      result.getRemovedKids().add(key.label());
      LOG.info("Removed OAuth signing key " + key.label());
    }

    // ---- history of key material older than the retention
    if (this.cleanupHistory) {
      int retentionDays = historyRetentionDays();
      if (retentionDays > 0) {
        long cutoffMillis = now - retentionDays * 24L * 60L * 60L * 1000L;
        result.setPitConfigRowsDeleted(deletePitConfigHistory(cutoffMillis));
        result.setAuditEntriesDeleted(deleteAuditHistory(cutoffMillis));
      }
    }

    // ---- this JVM uses the new keys right away; others pick them up from the config change notification
    // and their key cache (5 minutes), well within the publish delay
    GrouperConfigHibernate.clearConfigsInMemory(CONFIG_FILE_NAME);
    GrouperOAuthSigningKey.clearKeySetCache();

    SigningKey signingKey = GrouperOAuthSigningKey.loadKeySetFromConfig().signingKey(now);
    result.setSigningKid(signingKey == null ? null : signingKey.label());

    LOG.info("OAuth signing key rotation: " + result);
    return result;
  }

  /**
   * @param keySet
   * @param now
   * @return null if a new key should be created now, otherwise why not
   */
  private String rotationNotDueReason(SigningKeySet keySet, long now) {

    if (this.force || this.activateImmediately) {
      return null;
    }

    // a key is created on first use; until then OAuth is not in use, and there is nothing to rotate
    if (keySet.isEmpty()) {
      return "there are no signing keys yet (OAuth access tokens have not been issued)";
    }

    int rotateEveryDays = rotateEveryDays();
    if (rotateEveryDays <= 0) {
      return "scheduled rotation is off (grouper.oauth.signingKey.rotateEveryDays is " + rotateEveryDays + ")";
    }

    SigningKey newestKey = keySet.newestKey();

    // the key from before GRP-7652 has no kid and no known age: replace it
    if (newestKey.isLegacy()) {
      return null;
    }

    if (newestKey.getActivateMillis() > now) {
      return "key " + newestKey.getKid() + " is waiting to start signing at " + new java.util.Date(newestKey.getActivateMillis());
    }

    // create the next key early by the publish delay, so it starts signing when the newest key is
    // rotateEveryDays old
    long nextActivateMillis = newestKey.getActivateMillis() + rotateEveryDays * 24L * 60L * 60L * 1000L;
    long createAtMillis = nextActivateMillis - publishDelayHours() * 60L * 60L * 1000L;
    if (now < createAtMillis) {
      return "the next key is due at " + new java.util.Date(createAtMillis);
    }
    return null;
  }

  /**
   * A key has stopped signing once a newer key has activated.  It can be removed once that happened
   * longer ago than the token lifetime (plus a margin), since every token it signed has expired.  The
   * key which signs now never qualifies, and neither does a newer key waiting to activate.
   * @param keySet
   * @param key
   * @param now
   * @param retireAfterMillis
   * @return true if the key can be removed
   */
  static boolean isRetiredLongEnough(SigningKeySet keySet, SigningKey key, long now, long retireAfterMillis) {
    for (SigningKey other : keySet.getKeys()) {
      if (other == key) {
        continue;
      }
      if (other.getActivateMillis() > key.getActivateMillis()
          && other.getActivateMillis() + retireAfterMillis <= now) {
        return true;
      }
    }
    return false;
  }

  /**
   * delete inactive point in time config rows of signing key material from before the cutoff.  Rows of
   * keys still in config are active and are kept.  A config delete leaves two inactive rows: the row it
   * ended (end time set) and a marker row for the delete itself, which has no end time and carries the
   * deleted value as its previous value.  Both go, the marker by its start time.
   * @param cutoffMillis
   * @return rows deleted
   */
  static int deletePitConfigHistory(long cutoffMillis) {
    // point in time start and end times are in micros
    long cutoffMicros = cutoffMillis * 1000L;
    return new GcDbAccess().sql("delete from grouper_pit_config where config_file_name = ? and active = 'F' "
        + "and ((end_time is not null and end_time < ?) or (end_time is null and start_time < ?)) "
        + "and (config_key like ? or config_key like ? or config_key like ?)")
      .addBindVar(CONFIG_FILE_NAME)
      .addBindVar(cutoffMicros)
      .addBindVar(cutoffMicros)
      .addBindVar(KEY_MATERIAL_LIKE_PATTERNS[0])
      .addBindVar(KEY_MATERIAL_LIKE_PATTERNS[1])
      .addBindVar(KEY_MATERIAL_LIKE_PATTERNS[2])
      .executeSql();
  }

  /**
   * delete config add / update / delete audit entries of signing key material created before the
   * cutoff.  The private key value is already masked in these, but each rotation adds several.
   * @param cutoffMillis
   * @return entries deleted
   */
  static int deleteAuditHistory(long cutoffMillis) {
    int deleted = 0;
    AuditTypeBuiltin[] auditTypeBuiltins = new AuditTypeBuiltin[] {
        AuditTypeBuiltin.CONFIGURATION_ADD, AuditTypeBuiltin.CONFIGURATION_UPDATE, AuditTypeBuiltin.CONFIGURATION_DELETE};

    // one statement per audit type (three in all), since the config key and file can be in a different
    // column for each type
    for (AuditTypeBuiltin auditTypeBuiltin : auditTypeBuiltins) {
      AuditType auditType = auditTypeBuiltin.getAuditType();
      String keyField = auditType.retrieveAuditEntryFieldForLabel("key");
      String configFileField = auditType.retrieveAuditEntryFieldForLabel("configFile");

      // these go into the SQL text, so make sure they are column names
      if (!AUDIT_STRING_FIELD_PATTERN.matcher(keyField).matches()
          || !AUDIT_STRING_FIELD_PATTERN.matcher(configFileField).matches()) {
        throw new RuntimeException("Unexpected audit fields for " + auditTypeBuiltin + ": " + keyField + ", " + configFileField);
      }

      deleted += new GcDbAccess().sql("delete from grouper_audit_entry where audit_type_id = ? "
          + "and created_on < ? and " + configFileField + " = ? "
          + "and (" + keyField + " like ? or " + keyField + " like ? or " + keyField + " like ?)")
        .addBindVar(auditType.getId())
        .addBindVar(cutoffMillis)
        .addBindVar(CONFIG_FILE_NAME)
        .addBindVar(KEY_MATERIAL_LIKE_PATTERNS[0])
        .addBindVar(KEY_MATERIAL_LIKE_PATTERNS[1])
        .addBindVar(KEY_MATERIAL_LIKE_PATTERNS[2])
        .executeSql();
    }
    return deleted;
  }
}
