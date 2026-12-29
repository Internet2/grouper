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

import java.util.Set;

import com.auth0.jwt.JWT;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.app.loader.GrouperDaemonDeleteOldRecords;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderConfig;
import edu.internet2.middleware.grouper.app.upgradeTasks.UpgradeTaskV38;
import edu.internet2.middleware.grouper.app.upgradeTasks.UpgradeTasksJob;
import edu.internet2.middleware.grouper.audit.AuditTypeBuiltin;
import edu.internet2.middleware.grouper.authentication.GrouperOAuthSigningKey.SigningKey;
import edu.internet2.middleware.grouper.authentication.GrouperOAuthSigningKey.SigningKeySet;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.cfg.dbConfig.ConfigFileName;
import edu.internet2.middleware.grouper.cfg.dbConfig.GrouperConfigHibernate;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import junit.textui.TestRunner;

/**
 * GRP-7652: OAuth access token signing keys with a key id (kid), and their rotation.  Each test starts
 * and ends with no signing keys in the database config.
 */
public class GrouperOAuthSigningKeyRotateTest extends GrouperTest {

  /** a day in millis */
  private static final long DAY_MILLIS = 24L * 60L * 60L * 1000L;

  /** an hour in millis */
  private static final long HOUR_MILLIS = 60L * 60L * 1000L;

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GrouperOAuthSigningKeyRotateTest("testScheduledRotation"));
  }

  /**
   * @param name
   */
  public GrouperOAuthSigningKeyRotateTest(String name) {
    super(name);
  }

  /**
   * the issuer and audience of tokens come from these, and fixed settings so the schedule math is known
   */
  @Override
  protected void setUp() {
    super.setUp();
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("grouper.ws.url", "https://server.example.edu/grouper-ws");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("grouper.ui.url", "https://server.example.edu/grouper/");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("grouper.oauth.accessToken.expirationSeconds", "3600");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("grouper.oauth.signingKey.rotateEveryDays", "7");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("grouper.oauth.signingKey.publishDelayHours", "24");
    removeAllSigningKeys();
  }

  /**
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#tearDown()
   */
  @Override
  protected void tearDown() {
    removeAllSigningKeys();
    GrouperConfig.retrieveConfig().propertiesOverrideMap().remove("grouper.ws.url");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().remove("grouper.ui.url");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().remove("grouper.oauth.accessToken.expirationSeconds");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().remove("grouper.oauth.signingKey.rotateEveryDays");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().remove("grouper.oauth.signingKey.publishDelayHours");
    super.tearDown();
  }

  /**
   * delete every signing key entry (kid keys and legacy key) from the database config and the caches
   */
  private static void removeAllSigningKeys() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      Set<GrouperConfigHibernate> configs = GrouperDAOFactory.getFactory().getConfig()
          .findAll(ConfigFileName.GROUPER_PROPERTIES, null, null);
      for (GrouperConfigHibernate config : GrouperUtil.nonNull(configs)) {
        String key = config.getConfigKey();
        if (key.startsWith(GrouperOAuthSigningKey.CONFIG_PREFIX)
            && (key.endsWith("privateKey") || key.endsWith("publicKey") || key.endsWith("activateMillis"))) {
          config.delete();
        }
      }
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    reloadKeys();
  }

  /**
   * drop config and key caches so the next read comes from the database
   */
  private static void reloadKeys() {
    GrouperConfigHibernate.clearConfigsInMemory(ConfigFileName.GROUPER_PROPERTIES.getConfigFileName());
    GrouperOAuthSigningKey.clearKeySetCache();
  }

  /**
   * @return a token signed the way production signs them
   */
  private static String signToken() {
    return GrouperOAuthSigningKey.createSignedJwt("testSubject", "jdbc", "testClient", null);
  }

  /**
   * with no keys at all, the first token creates a kid key which signs right away
   */
  public void testFirstUseCreatesKidKey() {
    assertTrue(GrouperOAuthSigningKey.loadKeySetFromConfig().isEmpty());

    String token = signToken();
    String kid = JWT.decode(token).getKeyId();
    assertNotNull("token has a kid", kid);
    assertNotNull("token verifies", GrouperOAuthSigningKey.verifyAndDecodeJwt(token));

    reloadKeys();
    SigningKeySet keySet = GrouperOAuthSigningKey.loadKeySetFromConfig();
    assertEquals(1, keySet.getKeys().size());
    assertEquals(kid, keySet.getKeys().get(0).getKid());
  }

  /**
   * the upgrade task which adds the OAuth tables has no DDL to do when the tables are there, whatever signing keys there are.
   * If it is run, it creates the first key
   */
  public void testUpgradeTaskV38IgnoresSigningKeys() {
    assertTrue(GrouperOAuthSigningKey.loadKeySetFromConfig().isEmpty());
    assertFalse("no keys", UpgradeTasksJob.upgradeTaskHasDdlWorkToDo(new UpgradeTaskV38()));

    new UpgradeTaskV38().updateVersionFromPrevious(null);
    reloadKeys();
    SigningKeySet keySet = GrouperOAuthSigningKey.loadKeySetFromConfig();
    assertEquals(1, keySet.getKeys().size());
    String kid = keySet.getKeys().get(0).getKid();
    assertNotNull("not the legacy key", kid);
    assertFalse("only a key with a kid", UpgradeTasksJob.upgradeTaskHasDdlWorkToDo(new UpgradeTaskV38()));

    // running it again keeps the key
    new UpgradeTaskV38().updateVersionFromPrevious(null);
    reloadKeys();
    keySet = GrouperOAuthSigningKey.loadKeySetFromConfig();
    assertEquals(1, keySet.getKeys().size());
    assertEquals(kid, keySet.getKeys().get(0).getKid());
  }

  /**
   * a token from the key with no kid (before GRP-7652) keeps verifying after rotation, until the old
   * keys are removed
   */
  public void testLegacyKeyStillVerifiesAfterRotation() {
    String[] publicPrivate = GrouperUtil.generateRsaKeypair(2048);
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      GrouperOAuthSigningKey.saveConfigValue(GrouperOAuthSigningKey.CONFIG_KEY_PUBLIC_KEY, publicPrivate[0]);
      GrouperOAuthSigningKey.saveConfigValue(GrouperOAuthSigningKey.CONFIG_KEY_PRIVATE_KEY, publicPrivate[1]);
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    reloadKeys();

    String legacyToken = signToken();
    assertNull("legacy key signs with no kid", JWT.decode(legacyToken).getKeyId());
    assertNotNull(GrouperOAuthSigningKey.verifyAndDecodeJwt(legacyToken));

    // the daemon replaces the legacy key even though it was never "due" by age
    GrouperOAuthSigningKeyRotateResult result = new GrouperOAuthSigningKeyRotate().execute();
    assertNotNull(result.toString(), result.getCreatedKid());
    assertEquals("legacy key signs until the new key activates", "legacy", result.getSigningKid());

    // a new key which signs now: the legacy token still verifies
    result = new GrouperOAuthSigningKeyRotate().assignActivateImmediately(true).execute();
    String newKid = result.getCreatedKid();
    assertEquals(newKid, result.getSigningKid());
    String newToken = signToken();
    assertEquals(newKid, JWT.decode(newToken).getKeyId());
    assertNotNull(GrouperOAuthSigningKey.verifyAndDecodeJwt(newToken));
    assertNotNull("legacy token still verifies", GrouperOAuthSigningKey.verifyAndDecodeJwt(legacyToken));

    // compromise: everything but a brand new key is removed, so both tokens stop working
    result = new GrouperOAuthSigningKeyRotate().assignActivateImmediately(true).assignRemoveOldKeysImmediately(true).execute();
    assertTrue(result.toString(), result.getRemovedKids().contains("legacy"));
    assertTrue(result.toString(), result.getRemovedKids().contains(newKid));
    assertNull(GrouperOAuthSigningKey.verifyAndDecodeJwt(legacyToken));
    assertNull(GrouperOAuthSigningKey.verifyAndDecodeJwt(newToken));
    assertNotNull(GrouperOAuthSigningKey.verifyAndDecodeJwt(signToken()));

    reloadKeys();
    assertEquals(1, GrouperOAuthSigningKey.loadKeySetFromConfig().getKeys().size());
  }

  /**
   * the daemon schedule: nothing early, next key created a publish delay before it is due, it signs
   * once activated, and the old key is removed once its tokens expired (lifetime 1 hour plus 1 hour margin)
   */
  public void testScheduledRotation() {
    signToken();
    reloadKeys();
    SigningKey firstKey = GrouperOAuthSigningKey.loadKeySetFromConfig().getKeys().get(0);
    long t0 = firstKey.getActivateMillis();

    GrouperOAuthSigningKeyRotateResult result = new GrouperOAuthSigningKeyRotate().assignNowMillis(t0 + DAY_MILLIS).execute();
    assertNull("not due after a day: " + result, result.getCreatedKid());
    assertTrue(result.getRemovedKids().isEmpty());

    // rotateEveryDays 7 minus publishDelayHours 24 is 6 days
    long createTime = t0 + 6 * DAY_MILLIS + 60000;
    result = new GrouperOAuthSigningKeyRotate().assignNowMillis(createTime).execute();
    String secondKid = result.getCreatedKid();
    assertNotNull("due after 6 days: " + result, secondKid);
    assertEquals(createTime + DAY_MILLIS, result.getCreatedKeyActivateMillis().longValue());
    assertEquals("old key signs until the new one activates", firstKey.getKid(), result.getSigningKid());

    result = new GrouperOAuthSigningKeyRotate().assignNowMillis(createTime + 60000).execute();
    assertNull("a key is already waiting: " + result, result.getCreatedKid());

    reloadKeys();
    SigningKeySet keySet = GrouperOAuthSigningKey.loadKeySetFromConfig();
    long secondActivate = keySet.findByKid(secondKid).getActivateMillis();
    assertEquals(firstKey.getKid(), keySet.signingKey(secondActivate - 1).getKid());
    assertEquals(secondKid, keySet.signingKey(secondActivate).getKid());

    // not yet: the old key's last tokens may still be valid
    result = new GrouperOAuthSigningKeyRotate().assignNowMillis(secondActivate + 2 * HOUR_MILLIS - 60000).execute();
    assertTrue(result.toString(), result.getRemovedKids().isEmpty());

    result = new GrouperOAuthSigningKeyRotate().assignNowMillis(secondActivate + 2 * HOUR_MILLIS + 60000).execute();
    assertEquals(result.toString(), 1, result.getRemovedKids().size());
    assertEquals(firstKey.getKid(), result.getRemovedKids().get(0));
    assertEquals(secondKid, result.getSigningKid());
  }

  /**
   * a token naming a kid we do not have, or naming one key but signed by another, is refused
   */
  public void testWrongKidRefused() {
    signToken();
    reloadKeys();
    SigningKey firstKey = GrouperOAuthSigningKey.loadKeySetFromConfig().getKeys().get(0);
    String secondKid = new GrouperOAuthSigningKeyRotate().assignActivateImmediately(true).execute().getCreatedKid();

    // signed by the first key but claiming to be the second
    String swapped = JWT.create().withKeyId(secondKid).withSubject("testSubject")
        .withIssuer(GrouperOAuthStore.retrieveIssuerIdentifier())
        .withAudience(GrouperOAuthStore.retrieveMcpResourceIdentifier())
        .sign(firstKey.getSigningAlgorithm());
    assertNull(GrouperOAuthSigningKey.verifyAndDecodeJwt(swapped));

    // same but naming the first key: verifies, so the refusal above is because of the kid
    String matching = JWT.create().withKeyId(firstKey.getKid()).withSubject("testSubject")
        .withIssuer(GrouperOAuthStore.retrieveIssuerIdentifier())
        .withAudience(GrouperOAuthStore.retrieveMcpResourceIdentifier())
        .sign(firstKey.getSigningAlgorithm());
    assertNotNull(GrouperOAuthSigningKey.verifyAndDecodeJwt(matching));

    String unknown = JWT.create().withKeyId("notAKid").withSubject("testSubject")
        .withIssuer(GrouperOAuthStore.retrieveIssuerIdentifier())
        .withAudience(GrouperOAuthStore.retrieveMcpResourceIdentifier())
        .sign(firstKey.getSigningAlgorithm());
    assertNull(GrouperOAuthSigningKey.verifyAndDecodeJwt(unknown));

    // no kid and there is no legacy key
    String noKid = JWT.create().withSubject("testSubject")
        .withIssuer(GrouperOAuthStore.retrieveIssuerIdentifier())
        .withAudience(GrouperOAuthStore.retrieveMcpResourceIdentifier())
        .sign(firstKey.getSigningAlgorithm());
    assertNull(GrouperOAuthSigningKey.verifyAndDecodeJwt(noKid));
  }

  /**
   * a key removed on another JVM is refused here as soon as the config change notification arrives,
   * without waiting for the key cache to expire
   */
  public void testRemovedKeyRefusedAfterConfigChange() {
    String token = signToken();
    SigningKeySet keySet = GrouperOAuthSigningKey.retrieveKeySet();
    assertNotNull(GrouperOAuthSigningKey.verifyAndDecodeJwt(token));

    // the keys are cached while the config does not change
    assertSame(GrouperOAuthSigningKey.retrieveKeySet(), GrouperOAuthSigningKey.retrieveKeySet());

    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      GrouperOAuthSigningKey.createKey(System.currentTimeMillis());
      GrouperOAuthSigningKey.deleteKey(keySet.findByKid(JWT.decode(token).getKeyId()));
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

    // what the other JVMs do when they are notified.  the key cache itself is not cleared
    new GrouperConfigHibernate().clear(null);

    assertNull("removed key is refused", GrouperOAuthSigningKey.verifyAndDecodeJwt(token));
    assertNotNull("new key signs and verifies", GrouperOAuthSigningKey.verifyAndDecodeJwt(signToken()));
  }

  /**
   * without any key (OAuth never used) the daemon does nothing, and removing old keys needs an
   * immediately active new key
   */
  public void testNotDueWithoutKeysAndOptionChecks() {
    GrouperOAuthSigningKeyRotateResult result = new GrouperOAuthSigningKeyRotate().execute();
    assertNull(result.getCreatedKid());
    assertTrue(result.getNotRotatedReason(), result.getNotRotatedReason().contains("no signing keys"));
    assertNull(result.getSigningKid());

    try {
      new GrouperOAuthSigningKeyRotate().assignForce(true).assignRemoveOldKeysImmediately(true).execute();
      fail("removeOldKeysImmediately without activateImmediately should fail");
    } catch (RuntimeException re) {
      assertTrue(re.getMessage(), re.getMessage().contains("activateImmediately"));
    }
  }

  /**
   * the clean logs daemon (otherJob.cleanLogs) deletes old point in time config rows and audit entries of
   * key material; those of other signing key settings, and recent ones, are kept.  -1 keeps everything
   */
  public void testHistoryCleanup() {
    String materialKey = GrouperOAuthSigningKey.CONFIG_PREFIX + "testHistoryKid.publicKey";
    String settingKey = "grouper.oauth.signingKey.publishDelayHours";
    String retentionKey = "loader.retain.db.oauth_signing_key_history.days";

    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      // each add and delete writes a point in time row (ended by the delete) and audit entries
      GrouperOAuthSigningKey.saveConfigValue(materialKey, "abc");
      GrouperOAuthSigningKey.deleteConfigValue(materialKey);
      GrouperOAuthSigningKey.saveConfigValue(settingKey, "24");
      GrouperOAuthSigningKey.deleteConfigValue(settingKey);
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    reloadKeys();

    long now = System.currentTimeMillis();

    // nothing is old yet (default retention, 60 days)
    GrouperDaemonDeleteOldRecords.deleteOldOAuthSigningKeyHistory(null, null);
    assertTrue(pitCount(materialKey) > 0);

    // age both keys' history past the cutoff by shifting every time back 61 days.  Shift, not set: the
    // add row and the delete marker row of a key share a source id, and (start_time, source_id) is
    // unique.  The delete marker rows keep their null end time, so they are found by start time like in
    // production
    long shiftMicros = 61 * DAY_MILLIS * 1000L;
    new GcDbAccess().sql("update grouper_pit_config set start_time = start_time - ?, "
        + "end_time = end_time - ? where config_key in (?, ?)")
      .addBindVar(shiftMicros).addBindVar(shiftMicros).addBindVar(materialKey).addBindVar(settingKey).executeSql();
    long old = now - 61 * DAY_MILLIS;
    assertTrue("a delete marker row with no end time exists",
        new GcDbAccess().sql("select count(1) from grouper_pit_config where config_key = ? and end_time is null")
          .addBindVar(materialKey).select(int.class) > 0);
    String keyField = AuditTypeBuiltin.CONFIGURATION_ADD.getAuditType().retrieveAuditEntryFieldForLabel("key");
    new GcDbAccess().sql("update grouper_audit_entry set created_on = ? where " + keyField + " in (?, ?)")
      .addBindVar(old).addBindVar(materialKey).addBindVar(settingKey).executeSql();
    int settingAuditsBefore = auditCount(keyField, settingKey);
    int materialPitBefore = pitCount(materialKey);

    // -1 keeps the history even though it is old
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put(retentionKey, "-1");
    try {
      StringBuilder jobMessage = new StringBuilder();
      assertEquals(-1, GrouperDaemonDeleteOldRecords.deleteOldOAuthSigningKeyHistory(jobMessage, null));
      assertTrue(jobMessage.toString(), jobMessage.toString().contains("not delete old OAuth signing key history"));
      assertEquals(materialPitBefore, pitCount(materialKey));
    } finally {
      GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().remove(retentionKey);
    }

    StringBuilder jobMessage = new StringBuilder();
    int deleted = GrouperDaemonDeleteOldRecords.deleteOldOAuthSigningKeyHistory(jobMessage, null);

    assertTrue(jobMessage.toString(), deleted > 0);
    assertTrue(jobMessage.toString(), jobMessage.toString().contains("OAuth signing key material older than 60 days"));
    assertEquals(0, pitCount(materialKey));
    assertEquals(0, auditCount(keyField, materialKey));
    assertTrue("setting history is kept", pitCount(settingKey) > 0);
    assertEquals("setting audits are kept", settingAuditsBefore, auditCount(keyField, settingKey));

    // clean up this test's own rows
    new GcDbAccess().sql("delete from grouper_pit_config where config_key = ?").addBindVar(settingKey).executeSql();
  }

  /**
   * @param configKey
   * @return point in time config rows for the key
   */
  private static int pitCount(String configKey) {
    return new GcDbAccess().sql("select count(1) from grouper_pit_config where config_key = ?")
        .addBindVar(configKey).select(int.class);
  }

  /**
   * @param keyField audit column with the config key
   * @param configKey
   * @return audit entries for the key
   */
  private static int auditCount(String keyField, String configKey) {
    return new GcDbAccess().sql("select count(1) from grouper_audit_entry where " + keyField + " = ?")
        .addBindVar(configKey).select(int.class);
  }
}
