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

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderConfig;
import edu.internet2.middleware.grouper.authentication.GrouperPassword;
import edu.internet2.middleware.grouper.authentication.GrouperPasswordSave;
import edu.internet2.middleware.grouper.cfg.dbConfig.GrouperConfigHibernate;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.grouper.util.rijndael.MorphTestKeys;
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
   * take out the test config rows
   */
  private static void deleteRows() {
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
   * the daemon is configured in the base config, daily
   */
  public void testDaemonConfigured() {
    assertEquals(MorphStringReencryptDaemon.class.getName(),
        GrouperLoaderConfig.retrieveConfig().propertyValueString("otherJob.morphStringReencrypt.class"));
  }

}
