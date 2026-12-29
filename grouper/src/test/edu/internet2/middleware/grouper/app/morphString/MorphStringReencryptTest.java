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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderConfig;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderStatus;
import edu.internet2.middleware.grouper.app.loader.OtherJobBase.OtherJobInput;
import edu.internet2.middleware.grouper.app.loader.db.Hib3GrouperLoaderLog;
import edu.internet2.middleware.grouper.authentication.GrouperPassword;
import edu.internet2.middleware.grouper.authentication.GrouperPasswordSave;
import edu.internet2.middleware.grouper.app.morphString.MorphStringValueScanner.FileValueUse;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.cfg.dbConfig.GrouperConfigHibernate;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.grouper.util.rijndael.MorphTestKeys;
import edu.internet2.middleware.grouperClient.config.ConfigPropertiesCascadeBase;
import edu.internet2.middleware.grouperClient.config.ConfigPropertiesCascadeBase.ConfigFile;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.morphString.Morph;
import edu.internet2.middleware.morphString.MorphKeys;
import junit.textui.TestRunner;

/**
 * tests for {@link MorphStringReencrypt}: database config rows and grouper_password rows are re-encrypted with
 * the key which encrypts now, only once a key 2+ encrypts, and values which do not decrypt or are not plausible
 * are left and reported
 */
public class MorphStringReencryptTest extends GrouperTest {

  /** prefix of the test config keys */
  private static final String KEY_PREFIX = "junit.morphStringReencrypt.";

  /** key 1 for the tests */
  private static final String KEY_1 = "x8Hq2LmP0vZr7TnW4";

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new MorphStringReencryptTest("testConvertAndIdempotent"));
  }

  /**
   *
   */
  public MorphStringReencryptTest() {
    super();
  }

  /**
   * @param name
   */
  public MorphStringReencryptTest(String name) {
    super(name);
  }

  /**
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#setUp()
   */
  @Override
  protected void setUp() {
    super.setUp();
    GrouperSession.startRootSession();
    MorphTestKeys.assignKey1(KEY_1);
    deleteRows();
  }

  /**
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#tearDown()
   */
  @Override
  protected void tearDown() {
    deleteRows();
    MorphTestKeys.removeKeys();
    super.tearDown();
  }

  /**
   * take out the test config rows and the key check rows
   */
  private static void deleteRows() {
    MorphTestKeys.deleteKeyCheckRows();
    new GcDbAccess().sql("delete from grouper_config where config_key like ?").addBindVar(KEY_PREFIX + "%").executeSql();
  }

  /**
   * @param name
   * @param encryptedValue
   */
  private static void insertEncryptedRow(String name, String encryptedValue) {
    GrouperConfigHibernate grouperConfigHibernate = new GrouperConfigHibernate();
    grouperConfigHibernate.setConfigEncrypted(true);
    grouperConfigHibernate.setConfigFileHierarchyDb("INSTITUTION");
    grouperConfigHibernate.setConfigFileNameDb("grouper.properties");
    grouperConfigHibernate.setConfigKey(KEY_PREFIX + name);
    grouperConfigHibernate.setValueToSave(encryptedValue);
    grouperConfigHibernate.saveOrUpdate(true);
  }

  /**
   * @param name
   * @return the stored value
   */
  private static String storedValue(String name) {
    return new GcDbAccess().sql("select config_value from grouper_config where config_file_name = ? and config_key = ?")
        .addBindVar("grouper.properties").addBindVar(KEY_PREFIX + name).select(String.class);
  }

  /**
   * plausible text: no control characters except tab, CR, LF
   */
  public void testPlausibleText() {
    assertTrue(MorphStringReencrypt.isPlausibleText("pass word\twith\r\nlines"));
    assertFalse(MorphStringReencrypt.isPlausibleText("bad\u0001"));
    assertFalse(MorphStringReencrypt.isPlausibleText("bad\uFFFD"));
    assertFalse(MorphStringReencrypt.isPlausibleText(null));
  }

  /**
   * with key 1 only nothing is written, values on the original format are counted
   */
  public void testKey1OnlyWritesNothing() {
    String original = Morph.encrypt("secretOne");
    insertEncryptedRow("one", original);

    MorphStringReencrypt morphStringReencrypt = new MorphStringReencrypt();
    String report = morphStringReencrypt.reencrypt();
    assertEquals(original, storedValue("one"));
    assertTrue(morphStringReencrypt.count("onOriginal") >= 1);
    assertTrue(report, report.contains("key 1 is the only key"));
  }

  /**
   * once key 2 encrypts, an original format value is re-encrypted; a second run changes nothing
   */
  public void testConvertAndIdempotent() {
    insertEncryptedRow("one", Morph.encrypt("secretOne"));
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));

    MorphStringReencrypt morphStringReencrypt = new MorphStringReencrypt();
    String report = morphStringReencrypt.reencrypt();
    String converted = storedValue("one");
    assertTrue(converted, converted.startsWith("m2:2:"));
    assertEquals("secretOne", Morph.decrypt(converted));
    assertTrue(morphStringReencrypt.count("convertedFromOriginal") >= 1);
    assertFalse(report, report.contains("secretOne"));

    new MorphStringReencrypt().reencrypt();
    assertEquals(converted, storedValue("one"));
  }

  /**
   * a dry run saves nothing
   */
  public void testDryRun() {
    String original = Morph.encrypt("secretOne");
    insertEncryptedRow("one", original);
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));

    String report = new MorphStringReencrypt().assignDryRun(true).reencrypt();
    assertEquals(original, storedValue("one"));
    assertTrue(report, report.contains("Dry run"));
  }

  /**
   * after rotating to key 3, a key 2 value is re-encrypted with key 3
   */
  public void testRotation() {
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(10));
    insertEncryptedRow("one", Morph.encrypt("secretOne"));
    assertTrue(storedValue("one").startsWith("m2:2:"));

    MorphTestKeys.assignNewKey(3, MorphTestKeys.daysAgo(1));
    MorphStringReencrypt morphStringReencrypt = new MorphStringReencrypt();
    morphStringReencrypt.reencrypt();
    String converted = storedValue("one");
    assertTrue(converted, converted.startsWith("m2:3:"));
    assertEquals("secretOne", Morph.decrypt(converted));
    assertTrue(morphStringReencrypt.count("convertedFromOldKey") >= 1);
  }

  /**
   * a value encrypted with a different secret is left, reported by setting, and the run has problems
   */
  public void testNotDecryptableLeft() {
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    String foreign = Morph.encrypt("secretTwo");
    MorphTestKeys.assignKey(2, MorphKeys.generateKey(), MorphTestKeys.daysAgo(1));
    insertEncryptedRow("two", foreign);

    MorphStringReencrypt morphStringReencrypt = new MorphStringReencrypt();
    String report = morphStringReencrypt.reencrypt();
    assertEquals(foreign, storedValue("two"));
    assertTrue(morphStringReencrypt.hasProblems());
    assertTrue(report, report.contains(KEY_PREFIX + "two"));
    assertFalse(report, report.contains(foreign));
  }

  /**
   * a server whose key 2 is a different secret than the other servers' writes nothing, until it has the right one
   */
  public void testDifferentKey2WritesNothing() {
    String original = Morph.encrypt("secretOne");
    insertEncryptedRow("one", original);
    String secret = MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    // another server wrote the key check rows
    MorphStringKeyCheckRows.ensureAndVerify();

    String wrongSecret = MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    for (boolean dryRun : new boolean[] {true, false}) {
      MorphStringReencrypt morphStringReencrypt = new MorphStringReencrypt().assignDryRun(dryRun);
      String report = morphStringReencrypt.reencrypt();
      assertEquals(original, storedValue("one"));
      assertTrue(morphStringReencrypt.hasProblems());
      assertEquals(1, morphStringReencrypt.count("keyCheckFailed"));
      assertTrue(report, report.contains("encrypt.key.2 "));
      assertFalse(report, report.contains(secret));
      assertFalse(report, report.contains(wrongSecret));
    }

    MorphTestKeys.assignKey(2, secret, MorphTestKeys.daysAgo(1));
    MorphStringReencrypt morphStringReencrypt = new MorphStringReencrypt();
    morphStringReencrypt.reencrypt();
    assertEquals(0, morphStringReencrypt.count("keyCheckFailed"));
    assertTrue(storedValue("one"), storedValue("one").startsWith("m2:2:"));
  }

  /**
   * a different key 1 also writes nothing: it could decrypt original format values to the wrong text
   */
  public void testDifferentKey1WritesNothing() {
    String original = Morph.encrypt("secretOne");
    insertEncryptedRow("one", original);
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    MorphStringKeyCheckRows.ensureAndVerify();

    MorphTestKeys.assignKey1("aDifferentKey1Secret");
    MorphStringReencrypt morphStringReencrypt = new MorphStringReencrypt();
    morphStringReencrypt.reencrypt();
    assertEquals(original, storedValue("one"));
    assertEquals(1, morphStringReencrypt.count("keyCheckFailed"));
  }

  /**
   * the key check row is written before the first value, but not in a dry run
   */
  public void testKeyCheckRowWrittenFirst() {
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    new MorphStringReencrypt().assignDryRun(true).reencrypt();
    assertFalse(MorphStringKeyCheckRows.readRows().containsKey(2));
    new MorphStringReencrypt().reencrypt();
    assertTrue(MorphStringKeyCheckRows.readRows().containsKey(2));
  }

  /**
   * a value of a key which is retired but still configured is left and reported
   */
  public void testRetiredKeyLeft() {
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(100));
    String fromKey2 = Morph.encrypt("secretOne");
    insertEncryptedRow("one", fromKey2);
    MorphTestKeys.assignNewKey(3, MorphTestKeys.daysAgo(MorphKeys.RETIRE_AFTER_DAYS + 1));

    MorphStringReencrypt morphStringReencrypt = new MorphStringReencrypt();
    String report = morphStringReencrypt.reencrypt();
    assertEquals(fromKey2, storedValue("one"));
    assertTrue(morphStringReencrypt.hasProblems());
    assertTrue(report, report.contains(KEY_PREFIX + "one"));
  }

  /**
   * a value which decrypts to control characters is left as suspicious
   */
  public void testSuspiciousLeft() {
    String original = Morph.encrypt("bad\u0001value");
    insertEncryptedRow("three", original);
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));

    MorphStringReencrypt morphStringReencrypt = new MorphStringReencrypt();
    String report = morphStringReencrypt.reencrypt();
    assertEquals(original, storedValue("three"));
    assertTrue(report, report.contains("suspicious: "));
    assertTrue(report, report.contains("database config grouper.properties " + KEY_PREFIX + "three"));
  }

  /**
   * a grouper_password hash on the original format is re-encrypted, and still authenticates the same hash
   */
  public void testPasswordConverted() {
    new GrouperPasswordSave().assignUsername("GrouperSystem").assignPassword("morphPass123")
        .assignEntityType("username").assignApplication(GrouperPassword.Application.WS).save();
    GrouperPassword before = GrouperDAOFactory.getFactory().getGrouperPassword()
        .findByUsernameApplication("GrouperSystem", GrouperPassword.Application.WS.name());
    String hash = Morph.decrypt(before.getThePassword());

    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    new MorphStringReencrypt().reencrypt();

    GrouperPassword after = GrouperDAOFactory.getFactory().getGrouperPassword()
        .findByUsernameApplication("GrouperSystem", GrouperPassword.Application.WS.name());
    assertTrue(after.getThePassword(), after.getThePassword().startsWith("m2:2:"));
    assertEquals(hash, Morph.decrypt(after.getThePassword()));
  }

  /**
   * @param originalConfig e.g. classpath:grouper.properties
   * @param namesAndValues
   * @return a layer of a config hierarchy
   */
  private static ConfigFile layer(String originalConfig, String... namesAndValues) {
    ConfigFile configFile = new ConfigFile(originalConfig);
    Properties properties = new Properties();
    for (int i = 0; i < namesAndValues.length; i += 2) {
      properties.setProperty(namesAndValues[i], namesAndValues[i + 1]);
    }
    configFile.setProperties(properties);
    return configFile;
  }

  /**
   * the last layer which has a setting wins
   */
  public void testFindFileValueUse() {
    ConfigFile low = layer("classpath:grouper.properties", "a.pass", "low", "b.pass", "low", "c.pass", "low", "d.pass", "low",
        "e.pass", "low", "e.pass.elConfig", "${1}");
    ConfigFile high = layer("file:/opt/grouper/override.properties", "b.pass", "high", "c.pass", "", "d.pass.elConfig", "${1}");
    ConfigFile database = layer("database:grouper", "f.pass", "database");
    List<ConfigFile> configFiles = new ArrayList<ConfigFile>();
    configFiles.add(low);
    configFiles.add(high);
    configFiles.add(database);

    assertEquals(FileValueUse.USED, MorphStringValueScanner.findFileValueUse(configFiles, 0, "a.pass", false));
    assertEquals("overridden", FileValueUse.NOT_USED, MorphStringValueScanner.findFileValueUse(configFiles, 0, "b.pass", false));
    assertEquals(FileValueUse.USED, MorphStringValueScanner.findFileValueUse(configFiles, 1, "b.pass", false));
    assertEquals("overridden by blank", FileValueUse.NOT_USED, MorphStringValueScanner.findFileValueUse(configFiles, 0, "c.pass", false));
    assertEquals("overridden by elConfig", FileValueUse.NOT_USED, MorphStringValueScanner.findFileValueUse(configFiles, 0, "d.pass", false));
    assertEquals("elConfig in the same file", FileValueUse.NOT_USED, MorphStringValueScanner.findFileValueUse(configFiles, 0, "e.pass", false));
    assertEquals("in a loaded database layer", FileValueUse.NOT_USED, MorphStringValueScanner.findFileValueUse(configFiles, 0, "f.pass", false));
    assertEquals("in the database, not loaded yet", FileValueUse.NOT_USED, MorphStringValueScanner.findFileValueUse(configFiles, 0, "a.pass", true));

    // a file after the database
    configFiles.remove(database);
    configFiles.add(1, database);
    assertEquals(FileValueUse.USED_AFTER_DATABASE, MorphStringValueScanner.findFileValueUse(configFiles, 2, "b.pass", true));
    assertEquals(FileValueUse.USED, MorphStringValueScanner.findFileValueUse(configFiles, 0, "a.pass", false));
  }

  /**
   * settings whose value comes from an .elConfig, unless a later layer has a plain one
   */
  public void testFindExpressionSettings() {
    List<ConfigFile> configFiles = new ArrayList<ConfigFile>();
    configFiles.add(layer("classpath:grouper.base.properties", "base.pass.elConfig", "${1}"));
    configFiles.add(layer("classpath:grouper.properties", "a.pass.elConfig", "${1}", "b.pass.elConfig", "${1}", "c.pass", "x"));
    configFiles.add(layer("database:grouper", "b.pass", "x", "c.pass.elConfig", "${1}"));

    Map<String, String> settings = MorphStringValueScanner.findExpressionSettings(configFiles);
    assertEquals(settings.toString(), 2, settings.size());
    assertEquals("classpath:grouper.properties", settings.get("a.pass"));
    assertEquals("database", settings.get("c.pass"));
  }

  /**
   * a value from an expression (e.g. an environment variable) on an old key is reported, and not saved to database config
   */
  public void testExpressionValueReported() {
    String encrypted = Morph.encrypt("fromExpression");
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(MorphKeys.RETIRE_AFTER_DAYS - 10));
    // anything else in the test database first, since converting it clears the config cache
    new MorphStringReencrypt().reencrypt();
    String configKey = KEY_PREFIX + "expression.pass";
    try {
      List<ConfigFile> configFiles = GrouperConfig.retrieveConfig().internalRetrieveConfigFiles();
      configFiles.add(configFiles.size() - 1, layer("file:/junit/expression.properties", configKey + ".elConfig", "${'x'}"));
      // the value the expression gives
      GrouperConfig.retrieveConfig().propertiesOverrideMap().put(configKey + ".elConfig", "${'" + encrypted + "'}");

      MorphStringReencrypt morphStringReencrypt = new MorphStringReencrypt();
      String report = morphStringReencrypt.reencrypt();
      assertTrue(report, report.contains("fileValuesToReplaceByHand"));
      assertTrue(report, report.contains(configKey));
      assertFalse(report, report.contains(encrypted));
      assertNull(report, storedValue("expression.pass"));
    } finally {
      GrouperConfig.retrieveConfig().propertiesOverrideMap().remove(configKey + ".elConfig");
      ConfigPropertiesCascadeBase.clearCache();
    }
  }

  /**
   * shortly before key 1 retires, the file value Grouper uses is saved to database config, never one which another
   * file overrides
   */
  public void testOnlyUsedFileValueMoved() {
    String lowEncrypted = Morph.encrypt("lowValue");
    String highEncrypted = Morph.encrypt("highValue");
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(MorphKeys.RETIRE_AFTER_DAYS - 10));
    // anything else in the test database first, since converting it clears the config cache
    new MorphStringReencrypt().reencrypt();
    try {
      // layers in memory: both files have "both", only the higher one is used.  "overridden" is plain in the higher one
      List<ConfigFile> configFiles = GrouperConfig.retrieveConfig().internalRetrieveConfigFiles();
      int databaseIndex = -1;
      for (int i = 0; i < configFiles.size(); i++) {
        if (configFiles.get(i).getOriginalConfig().startsWith("database:")) {
          databaseIndex = i;
        }
      }
      assertTrue(databaseIndex >= 0);
      configFiles.add(databaseIndex, layer("file:/junit/high.properties", KEY_PREFIX + "both.pass", highEncrypted,
          KEY_PREFIX + "overridden.pass", "plainValue"));
      configFiles.add(databaseIndex, layer("file:/junit/low.properties", KEY_PREFIX + "both.pass", lowEncrypted,
          KEY_PREFIX + "overridden.pass", lowEncrypted, KEY_PREFIX + "single.pass", lowEncrypted));

      MorphStringReencrypt morphStringReencrypt = new MorphStringReencrypt();
      String report = morphStringReencrypt.reencrypt();
      assertEquals(report, "highValue", Morph.decrypt(storedValue("both.pass")));
      assertEquals(report, "lowValue", Morph.decrypt(storedValue("single.pass")));
      assertNull(report, storedValue("overridden.pass"));
      assertTrue(report, morphStringReencrypt.count("fileValuesNotUsed") >= 2);
      assertTrue(report, morphStringReencrypt.count("fileValuesMoved") >= 2);
      assertFalse(report, report.contains("highValue"));
    } finally {
      ConfigPropertiesCascadeBase.clearCache();
    }
  }

  /**
   * the daemon log has the report in the job message (which the daemon logs screen shows), and ends in error if a
   * value cannot be converted.  Once that value is gone the report does not list it
   */
  public void testDaemonReportInJobMessage() {
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    String foreign = Morph.encrypt("secretTwo");
    MorphTestKeys.assignKey(2, MorphKeys.generateKey(), MorphTestKeys.daysAgo(1));
    insertEncryptedRow("two", foreign);

    Hib3GrouperLoaderLog hib3GrouperLoaderLog = runDaemon();
    assertEquals(GrouperLoaderStatus.ERROR.name(), hib3GrouperLoaderLog.getStatus());
    String jobMessage = hib3GrouperLoaderLog.getJobMessage();
    assertNotNull(jobMessage);
    assertTrue(jobMessage, jobMessage.contains("notDecryptable: "));
    assertTrue(jobMessage, jobMessage.contains(KEY_PREFIX + "two"));
    assertFalse(jobMessage, jobMessage.contains(foreign));

    deleteRows();
    hib3GrouperLoaderLog = runDaemon();
    jobMessage = hib3GrouperLoaderLog.getJobMessage();
    assertNotNull(jobMessage);
    assertFalse(jobMessage, jobMessage.contains(KEY_PREFIX + "two"));
    assertTrue(jobMessage, jobMessage.contains("Re-encrypted with key 2."));
  }

  /**
   * run the daemon logic
   * @return the daemon log, not stored
   */
  private static Hib3GrouperLoaderLog runDaemon() {
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = new Hib3GrouperLoaderLog();
    OtherJobInput otherJobInput = new OtherJobInput();
    otherJobInput.setJobName("OTHER_JOB_morphStringReencrypt");
    otherJobInput.setHib3GrouperLoaderLog(hib3GrouperLoaderLog);
    new MorphStringReencryptDaemon().run(otherJobInput);
    return hib3GrouperLoaderLog;
  }

  /**
   * the daemon is configured in the base config, daily
   */
  public void testDaemonConfigured() {
    assertEquals(MorphStringReencryptDaemon.class.getName(),
        GrouperLoaderConfig.retrieveConfig().propertyValueString("otherJob.morphStringReencrypt.class"));
  }

}
