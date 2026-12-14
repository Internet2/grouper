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
package edu.internet2.middleware.grouper.cfg.dbConfig;

import java.util.List;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouper.util.rijndael.MorphTestKeys;
import edu.internet2.middleware.grouperClient.config.ConfigPropertiesCascadeBase;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.morphString.Morph;
import edu.internet2.middleware.morphString.MorphKeys;
import junit.textui.TestRunner;

/**
 * Saving encrypted values in database config (DbConfigEngine) with m2: typing the same password again is not a
 * change, a different password is, and an m2 value from another server is refused
 */
public class DbConfigEngineEncryptedValueTest extends GrouperTest {

  /** a password setting in grouper.properties ({valueType: "password"}) */
  private static final String PASSWORD_KEY = "mail.smtp.pass";

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new DbConfigEngineEncryptedValueTest("testForeignM2Refused"));
  }

  /**
   *
   */
  public DbConfigEngineEncryptedValueTest() {
    super();
  }

  /**
   * @param name
   */
  public DbConfigEngineEncryptedValueTest(String name) {
    super(name);
  }

  /**
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#setUp()
   */
  @Override
  protected void setUp() {
    super.setUp();
    GrouperSession.startRootSession();
    MorphTestKeys.assignKey1("x8Hq2LmP0vZr7TnW4");
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    deleteRow();
  }

  /**
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#tearDown()
   */
  @Override
  protected void tearDown() {
    deleteRow();
    MorphTestKeys.removeKeys();
    ConfigPropertiesCascadeBase.clearCache();
    super.tearDown();
  }

  /**
   * take out the test row
   */
  private static void deleteRow() {
    new GcDbAccess().sql("delete from grouper_config where config_file_name = ? and config_key = ?")
        .addBindVar("grouper.properties").addBindVar(PASSWORD_KEY).executeSql();
  }

  /**
   * @return the stored value
   */
  private static String storedValue() {
    List<String> values = new GcDbAccess().sql("select config_value from grouper_config where config_file_name = ? and config_key = ?")
        .addBindVar("grouper.properties").addBindVar(PASSWORD_KEY).selectList(String.class);
    assertEquals(1, GrouperUtil.length(values));
    return values.get(0);
  }

  /**
   * @param value
   * @return the message from saving
   */
  private static String store(String value) {
    return new GrouperDbConfig().configFileName("grouper.properties").propertyName(PASSWORD_KEY).value(value).store();
  }

  /**
   * the same password again keeps the stored m2 value; a new password changes it
   */
  public void testSamePasswordNotChanged() {
    store("smtpSecret1");
    String first = storedValue();
    assertTrue(first, first.startsWith("m2:2:"));

    store("smtpSecret1");
    assertEquals("the same password should not be saved again", first, storedValue());

    store("smtpSecret2");
    String second = storedValue();
    assertFalse(first.equals(second));
    assertEquals("smtpSecret2", Morph.decrypt(second));

    ConfigPropertiesCascadeBase.clearCache();
    assertEquals("smtpSecret2", GrouperConfig.retrieveConfig().propertyValueString(PASSWORD_KEY));
  }

  /**
   * an m2 value from this server can be pasted in as is
   */
  public void testOwnM2Accepted() {
    String encrypted = Morph.encrypt("smtpSecret3");
    store(encrypted);
    assertEquals(encrypted, storedValue());
  }

  /**
   * an m2 value encrypted with a different secret is refused, not stored and not encrypted again
   */
  public void testForeignM2Refused() {
    String encrypted = Morph.encrypt("smtpSecret4");

    // a different secret for key 2, as on another environment
    MorphTestKeys.assignKey(2, MorphKeys.generateKey(), MorphTestKeys.daysAgo(1));
    try {
      store(encrypted);
      fail("expected the save to be refused");
    } catch (RuntimeException re) {
      assertTrue(re.getMessage(), re.getMessage().contains("was not saved"));
    }
    List<String> values = new GcDbAccess().sql("select config_value from grouper_config where config_file_name = ? and config_key = ?")
        .addBindVar("grouper.properties").addBindVar(PASSWORD_KEY).selectList(String.class);
    assertEquals(0, GrouperUtil.length(values));
  }

}
