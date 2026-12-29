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
package edu.internet2.middleware.grouper.app.config.check;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import edu.internet2.middleware.grouper.app.config.check.morphString.MorphStringEncryptionConfigurationCheck;
import edu.internet2.middleware.grouper.app.morphString.MorphStringFinding;
import edu.internet2.middleware.grouper.app.morphString.MorphStringKeyCheckRows;
import edu.internet2.middleware.grouper.app.morphString.MorphStringKeyStatus;
import edu.internet2.middleware.grouper.app.morphString.MorphStringValueScanner.EncryptedSetting;
import edu.internet2.middleware.grouper.app.morphString.MorphStringValueScanner.ScanResult;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.util.rijndael.MorphTestKeys;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.morphString.MorphKeys;
import junit.textui.TestRunner;

/**
 * tests for {@link MorphStringEncryptionConfigurationCheck}, {@link MorphStringKeyStatus} and
 * {@link MorphStringKeyCheckRows}.  Key status and value findings are driven with built keys and a fixed time;
 * the key check rows use the test database and the morphString override map
 */
public class MorphStringEncryptionConfigurationCheckTest extends GrouperTest {

  /** fixed time for the tests which build keys */
  private static final Instant NOW = Instant.parse("2027-03-01T12:00:00Z");

  /** a generated key 2 */
  private static final String KEY_2 = MorphKeys.generateKey();

  /** a generated key 3 */
  private static final String KEY_3 = MorphKeys.generateKey();

  /**
   *
   */
  public MorphStringEncryptionConfigurationCheckTest() {
    super();
  }

  /**
   * @param name
   */
  public MorphStringEncryptionConfigurationCheckTest(String name) {
    super(name);
  }

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new MorphStringEncryptionConfigurationCheckTest("testKeyCheckRowsDifferentSecret"));
  }

  /**
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#setUp()
   */
  @Override
  protected void setUp() {
    super.setUp();
    deleteKeyCheckRows();
  }

  /**
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#tearDown()
   */
  @Override
  protected void tearDown() {
    MorphTestKeys.removeKeys();
    deleteKeyCheckRows();
    super.tearDown();
  }

  /**
   * take out the key check rows
   */
  private static void deleteKeyCheckRows() {
    new GcDbAccess().sql("delete from grouper_config where config_key like ?")
        .addBindVar(MorphStringKeyCheckRows.CONFIG_KEY_PREFIX + "%").executeSql();
  }

  /**
   * @param config
   * @return the keys, built at NOW
   */
  private static MorphKeys build(Map<String, String> config) {
    return MorphKeys.build(config, new HashMap<String, String>(), NOW);
  }

  /**
   * @param key1 key 1 secret or null
   * @param key2StartDaysAgo days before NOW key 2 starts, or null for no key 2
   * @return the config
   */
  private static Map<String, String> config(String key1, Integer key2StartDaysAgo) {
    Map<String, String> config = new HashMap<String, String>();
    if (key1 != null) {
      config.put(MorphKeys.KEY_1_CONFIG, key1);
    }
    if (key2StartDaysAgo != null) {
      config.put("encrypt.key.2", KEY_2);
      config.put("encrypt.key.2.encryptStartTimestamp",
          MorphKeys.formatTimestamp(NOW.minus(key2StartDaysAgo, ChronoUnit.DAYS)));
    }
    return config;
  }

  /**
   * @param findings
   * @param severity
   * @param messagePart
   * @return the finding with that severity whose message has the text, or null
   */
  private static MorphStringFinding find(List<MorphStringFinding> findings, ConfigurationCheckSeverity severity,
      String messagePart) {
    for (MorphStringFinding finding : findings) {
      if (finding.getSeverity() == severity && finding.getMessage().contains(messagePart)) {
        return finding;
      }
    }
    return null;
  }

  /**
   * @param findings
   * @return the number of errors and warnings
   */
  private static int problemCount(List<MorphStringFinding> findings) {
    int count = 0;
    for (MorphStringFinding finding : findings) {
      if (finding.getSeverity() != null) {
        count++;
      }
    }
    return count;
  }

  /**
   * key 1 only is an error which says to add key 2
   */
  public void testKey1OnlyError() {
    List<MorphStringFinding> findings = MorphStringKeyStatus.evaluate(build(config("x8Hq2LmP0vZr7TnW4", null)), NOW, false);
    MorphStringFinding finding = find(findings, ConfigurationCheckSeverity.ERROR, "original format");
    assertNotNull(findings.toString(), finding);
    assertTrue(finding.getRecommendation(), finding.getRecommendation().contains("encrypt.key.2"));
    assertEquals(findings.toString(), 1, problemCount(findings));
  }

  /**
   * an example key 1 is an error, a short one a warning, and the secret is never in a message
   */
  public void testKey1ExampleAndShort() {
    List<MorphStringFinding> findings = MorphStringKeyStatus.evaluate(build(config("abcd1234", null)), NOW, false);
    assertNotNull(findings.toString(), find(findings, ConfigurationCheckSeverity.ERROR, "example value"));
    for (MorphStringFinding finding : findings) {
      assertFalse(finding.getMessage().contains("abcd1234"));
    }

    findings = MorphStringKeyStatus.evaluate(build(config("x8Hq2LmP", null)), NOW, false);
    assertNotNull(findings.toString(), find(findings, ConfigurationCheckSeverity.WARNING, "8 characters"));
  }

  /**
   * key 1 and a started key 2: no problems in the configuration review, a countdown in the startup log
   */
  public void testKey2StartedNoProblems() {
    MorphKeys morphKeys = build(config("abcd1234", 10));
    List<MorphStringFinding> findings = MorphStringKeyStatus.evaluate(morphKeys, NOW, false);
    // key 1 is an example, but it is no longer used to encrypt
    assertNull(findings.toString(), find(findings, ConfigurationCheckSeverity.ERROR, "original format.  The m2"));

    findings = MorphStringKeyStatus.evaluate(morphKeys, NOW, true);
    MorphStringFinding countdown = find(findings, ConfigurationCheckSeverity.WARNING, "retire");
    assertNotNull(findings.toString(), countdown);
    assertTrue(countdown.getMessage(), countdown.getMessage().contains("in 50 days"));

    // information lines for each key
    int info = 0;
    for (MorphStringFinding finding : findings) {
      if (finding.getSeverity() == null) {
        info++;
      }
    }
    assertEquals(findings.toString(), 2, info);
  }

  /**
   * the retirement countdown is an error in the last 14 days
   */
  public void testRetireCountdownError() {
    List<MorphStringFinding> findings = MorphStringKeyStatus.evaluate(build(config("x8Hq2LmP0vZr7TnW4", 50)), NOW, true);
    assertNotNull(findings.toString(), find(findings, ConfigurationCheckSeverity.ERROR, "in 10 days"));
  }

  /**
   * a retired key still configured is a warning
   */
  public void testRetiredKeyStillConfigured() {
    List<MorphStringFinding> findings = MorphStringKeyStatus.evaluate(build(config("x8Hq2LmP0vZr7TnW4", 70)), NOW, false);
    assertNotNull(findings.toString(), find(findings, ConfigurationCheckSeverity.WARNING, "was retired"));
  }

  /**
   * the encrypting key older than encrypt.rotateAfterDays is a warning; -1 turns it off
   */
  public void testRotationDue() {
    Map<String, String> config = config(null, 800);
    List<MorphStringFinding> findings = MorphStringKeyStatus.evaluate(build(config), NOW, false);
    MorphStringFinding finding = find(findings, ConfigurationCheckSeverity.WARNING, MorphKeys.ROTATE_AFTER_DAYS);
    assertNotNull(findings.toString(), finding);
    assertTrue(finding.getRecommendation(), finding.getRecommendation().contains("encrypt.key.3"));

    config.put(MorphKeys.ROTATE_AFTER_DAYS, "-1");
    findings = MorphStringKeyStatus.evaluate(build(config), NOW, false);
    assertEquals(findings.toString(), 0, problemCount(findings));
  }

  /**
   * values on a key which retires are listed, a warning then an error in the last 14 days; values on a retired or
   * unknown key are an error; a password set in a file and the database is a warning
   */
  public void testValueFindings() {
    ScanResult scanResult = new ScanResult();
    scanResult.getEncryptedSettings().add(new EncryptedSetting("grouper-loader.properties", "ldap.personLdap.pass", false,
        "file /opt/grouper/conf/grouper-loader.properties", 1));
    scanResult.getEncryptedSettings().add(new EncryptedSetting("grouper.properties", "mail.smtp.pass", true, "database", 2));
    scanResult.getEncryptedSettings().add(new EncryptedSetting("grouper.properties", "other.pass", true, "database", 7));
    scanResult.getFileAndDatabase().add("grouper.properties mail.smtp.pass (file /opt/grouper/conf/grouper.properties)");

    List<MorphStringFinding> findings = MorphStringEncryptionConfigurationCheck.valueFindings(
        build(config("x8Hq2LmP0vZr7TnW4", 10)), scanResult, NOW);

    MorphStringFinding key1 = find(findings, ConfigurationCheckSeverity.WARNING, "still encrypted with morphString key 1");
    assertNotNull(findings.toString(), key1);
    assertTrue(key1.getMessage(), key1.getMessage().contains("grouper-loader.properties ldap.personLdap.pass (file "));
    assertTrue(key1.getMessage(), key1.getMessage().contains("plain text"));
    // key 2 is the encrypting key, nothing to do
    assertNull(findings.toString(), find(findings, ConfigurationCheckSeverity.WARNING, "morphString key 2"));
    assertNotNull(findings.toString(), find(findings, ConfigurationCheckSeverity.ERROR, "key 7, which is not configured"));
    assertNotNull(findings.toString(), find(findings, ConfigurationCheckSeverity.WARNING, "both in a config file"));

    findings = MorphStringEncryptionConfigurationCheck.valueFindings(build(config("x8Hq2LmP0vZr7TnW4", 55)), scanResult, NOW);
    assertNotNull(findings.toString(), find(findings, ConfigurationCheckSeverity.ERROR, "still encrypted with morphString key 1"));

    findings = MorphStringEncryptionConfigurationCheck.valueFindings(build(config("x8Hq2LmP0vZr7TnW4", 70)), scanResult, NOW);
    assertNotNull(findings.toString(), find(findings, ConfigurationCheckSeverity.ERROR, "key 1 (the original format), which is retired"));
  }

  /**
   * rows are written for key 1 and key 2, then verify cleanly; a second run writes nothing new
   */
  public void testKeyCheckRowsWrittenAndVerified() {
    MorphTestKeys.assignKey1("x8Hq2LmP0vZr7TnW4");
    MorphTestKeys.assignKey(2, KEY_2, MorphTestKeys.daysAgo(1));

    List<MorphStringFinding> findings = MorphStringKeyCheckRows.ensureAndVerify();
    assertEquals(findings.toString(), 0, problemCount(findings));
    assertTrue(MorphStringKeyCheckRows.readRows().containsKey(1));
    assertTrue(MorphStringKeyCheckRows.readRows().containsKey(2));
    // stored as is, not marked encrypted
    assertFalse(MorphStringKeyCheckRows.readRows().get(2).isConfigEncrypted());
    assertTrue(MorphStringKeyCheckRows.readRows().get(2).retrieveValue().startsWith("m2:2:"));

    findings = MorphStringKeyCheckRows.ensureAndVerify();
    assertEquals(findings.toString(), 0, problemCount(findings));
    assertEquals(2, MorphStringKeyCheckRows.readRows().size());
  }

  /**
   * a server with a different secret for key 2 gets an error, and the secret is not in it
   */
  public void testKeyCheckRowsDifferentSecret() {
    MorphTestKeys.assignKey1("x8Hq2LmP0vZr7TnW4");
    MorphTestKeys.assignKey(2, KEY_2, MorphTestKeys.daysAgo(1));
    MorphStringKeyCheckRows.ensureAndVerify();

    MorphTestKeys.assignKey(2, KEY_3, MorphTestKeys.daysAgo(1));
    List<MorphStringFinding> findings = MorphStringKeyCheckRows.ensureAndVerify();
    MorphStringFinding finding = find(findings, ConfigurationCheckSeverity.ERROR, "different secret");
    assertNotNull(findings.toString(), finding);
    assertFalse(finding.getMessage().contains(KEY_3));
    assertFalse(finding.getMessage().contains(KEY_2));
  }

  /**
   * a server without key 2 gets an error while key 2 is in use, and is not told to delete the row
   */
  public void testKeyCheckRowsKeyMissingHere() {
    MorphTestKeys.assignKey1("x8Hq2LmP0vZr7TnW4");
    MorphTestKeys.assignKey(2, KEY_2, MorphTestKeys.daysAgo(1));
    MorphStringKeyCheckRows.ensureAndVerify();

    MorphTestKeys.removeKeys();
    MorphTestKeys.assignKey1("x8Hq2LmP0vZr7TnW4");
    List<MorphStringFinding> findings = MorphStringKeyCheckRows.ensureAndVerify();
    MorphStringFinding finding = find(findings, ConfigurationCheckSeverity.ERROR, "key 2 has not retired yet, but is not configured on this server");
    assertNotNull(findings.toString(), finding);
    assertTrue(finding.getRecommendation(), finding.getRecommendation().contains("configure the same encrypt.key.2 and encrypt.key.2.encryptStartTimestamp"));
    assertFalse(finding.getRecommendation(), finding.getRecommendation().contains("delete database config"));
  }

  /**
   * key 1 removed before it retires is an error which says how to clear it, and deleting the row clears it
   */
  public void testKeyCheckRowsKey1RemovedEarly() {
    Instant key2Start = MorphTestKeys.daysAgo(1);
    MorphTestKeys.assignKey1("x8Hq2LmP0vZr7TnW4");
    MorphTestKeys.assignKey(2, KEY_2, key2Start);
    MorphStringKeyCheckRows.ensureAndVerify();

    // built here since the test config file has a key 1
    Map<String, String> config = new HashMap<String, String>();
    config.put("encrypt.key.2", KEY_2);
    config.put("encrypt.key.2.encryptStartTimestamp", MorphKeys.formatTimestamp(key2Start));
    Instant now = Instant.now();
    MorphKeys onlyKey2 = MorphKeys.build(config, new HashMap<String, String>(), now);

    List<MorphStringFinding> findings = MorphStringKeyCheckRows.verify(onlyKey2, MorphStringKeyCheckRows.readRows(), now);
    MorphStringFinding finding = find(findings, ConfigurationCheckSeverity.ERROR, "key 1 has not retired yet, but is not configured on this server");
    assertNotNull(findings.toString(), finding);
    assertTrue(finding.getRecommendation(), finding.getRecommendation().contains("delete database config morphString.keyCheck.1"));

    MorphStringKeyCheckRows.readRows().get(1).delete();
    findings = MorphStringKeyCheckRows.verify(onlyKey2, MorphStringKeyCheckRows.readRows(), now);
    assertEquals(findings.toString(), 0, problemCount(findings));
  }

  /**
   * a start timestamp later than first recorded is a warning (the restore procedure)
   */
  public void testKeyCheckRowsStartMovedLater() {
    MorphTestKeys.assignKey1("x8Hq2LmP0vZr7TnW4");
    MorphTestKeys.assignKey(2, KEY_2, MorphTestKeys.daysAgo(5));
    MorphStringKeyCheckRows.ensureAndVerify();

    MorphTestKeys.assignKey(2, KEY_2, MorphTestKeys.daysAgo(1));
    List<MorphStringFinding> findings = MorphStringKeyCheckRows.ensureAndVerify();
    assertNotNull(findings.toString(), find(findings, ConfigurationCheckSeverity.WARNING, "later than when the key was first used"));
  }

  /**
   * the check runs from the engine and reports key 1 only (the test config has no key 2)
   */
  public void testRegisteredWithEngine() {
    MorphTestKeys.assignKey1("abcd1234");
    boolean found = false;
    for (ConfigurationCheckResult result : GrouperConfigurationCheckEngine.checkConfiguration()) {
      if ("morphStringEncryption".equals(result.getCheckName())) {
        found = true;
        assertNull(result.getCurrentValue());
        assertFalse(result.getMessage(), result.getMessage().contains("abcd1234"));
      }
    }
    assertTrue("expected a morphStringEncryption finding from the engine", found);
  }

}
