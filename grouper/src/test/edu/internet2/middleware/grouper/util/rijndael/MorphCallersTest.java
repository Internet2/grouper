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
package edu.internet2.middleware.grouper.util.rijndael;

import java.io.File;

import edu.internet2.middleware.grouper.app.morphString.MorphStringGsh;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouperClient.api.GcGetMembers;
import edu.internet2.middleware.grouperClient.util.GrouperClientUtils;
import edu.internet2.middleware.morphString.Crypto;
import edu.internet2.middleware.morphString.Morph;
import edu.internet2.middleware.morphString.MorphKeys;
import junit.textui.TestRunner;

/**
 * Callers of Morph: grouperClient passwords read with the client variant of key 1 or m2, and the GSH helpers
 */
public class MorphCallersTest extends GrouperTest {

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new MorphCallersTest("testClientPassFileM2"));
  }

  /**
   *
   */
  public MorphCallersTest() {
    super();
  }

  /**
   * @param name
   */
  public MorphCallersTest(String name) {
    super(name);
  }

  /**
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#setUp()
   */
  @Override
  protected void setUp() {
    super.setUp();
    MorphTestKeys.assignKey1("x8Hq2LmP0vZr7TnW4");
  }

  /**
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#tearDown()
   */
  @Override
  protected void tearDown() {
    MorphTestKeys.removeKeys();
    super.tearDown();
  }

  /**
   * @param contents
   * @return a temp file holding the contents
   */
  private static File tempFile(String contents) {
    try {
      File file = File.createTempFile("morphCallersTest", ".pass");
      file.deleteOnExit();
      GrouperClientUtils.saveStringIntoFile(file, contents);
      return file;
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  /**
   * a pass file in the original format with the client variant of key 1 (as GrouperClient --operation=encryptPassword
   * wrote it) is read as before
   */
  @SuppressWarnings("deprecation")
  public void testClientPassFileOriginal() {
    String encrypted = new Crypto(GrouperClientUtils.encryptKey()).encrypt("wsPass1");
    File file = tempFile(encrypted);
    assertEquals("wsPass1", GrouperClientUtils.decryptFromFileIfFileExists(file.getAbsolutePath(), null));
    assertEquals("wsPass1", Morph.decryptClientValue(encrypted));
  }

  /**
   * a pass file in m2 is read once key 2 exists
   */
  public void testClientPassFileM2() {
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    String encrypted = Morph.encrypt("wsPass2");
    assertTrue(encrypted, encrypted.startsWith("m2:2:"));
    File file = tempFile(encrypted);
    assertEquals("wsPass2", GrouperClientUtils.decryptFromFileIfFileExists(file.getAbsolutePath(), null));

    // the grouperClient api reads it too (the pass is not readable back, so just check it does not fail)
    new GcGetMembers().assignWsPassEncrypted(encrypted);
  }

  /**
   * the GSH helpers: a generated key, the settings for the next key, and an encrypted value which decrypts
   */
  public void testGshHelpers() {
    String key = MorphStringGsh.generateKey();
    assertNull(MorphKeys.generatedKeyProblem(key));

    String settings = MorphStringGsh.newKeySettings();
    assertTrue(settings, settings.contains("encrypt.key.2 = "));
    assertTrue(settings, settings.contains("encrypt.key.2.encryptStartTimestamp = "));

    String result = MorphStringGsh.encrypt("dbPass1");
    String encrypted = result.substring(0, result.indexOf('\n'));
    assertEquals("dbPass1", Morph.decrypt(encrypted));
    assertTrue(result, result.contains("original format"));

    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    settings = MorphStringGsh.newKeySettings();
    assertTrue(settings, settings.contains("encrypt.key.3 = "));
    result = MorphStringGsh.encrypt("dbPass2");
    encrypted = result.substring(0, result.indexOf('\n'));
    assertTrue(encrypted, encrypted.startsWith("m2:2:"));
    assertEquals("dbPass2", Morph.decryptIfFile(encrypted));
  }

}
