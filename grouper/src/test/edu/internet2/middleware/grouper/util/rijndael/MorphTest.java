/**
 * Copyright 2014 Internet2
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
/*
 * @author mchyzer
 * $Id: MorphTest.java,v 1.5 2009-03-20 19:56:42 mchyzer Exp $
 */
package edu.internet2.middleware.grouper.util.rijndael;

import junit.textui.TestRunner;

import java.io.File;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;

import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.util.GrouperClientUtils;
import edu.internet2.middleware.morphString.Crypto;
import edu.internet2.middleware.morphString.Morph;
import edu.internet2.middleware.morphString.MorphFormat;
import edu.internet2.middleware.morphString.MorphKeys;
import edu.internet2.middleware.morphString.MorphStringConfig;



/**
 * test morphing
 */
public class MorphTest extends GrouperTest {

  /**
   * @param name
   */
  public MorphTest(String name) {
    super(name);
  }

  /**
   * 
   */
  public MorphTest() {
  }

  /**
   * @param args
   */
  public static void main(String[] args) {
    //TestRunner.run(MorphTest.class);
    TestRunner.run(new MorphTest("testMorphFromFile"));
  }

  /** key 1 for these tests */
  private static final String TEST_KEY_1 = "ert234mN54";

  /**
   * every test starts with key 1 only
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#setUp()
   */
  @Override
  protected void setUp() {
    super.setUp();
    MorphTestKeys.removeKeys();
    MorphTestKeys.assignKey1(TEST_KEY_1);
  }

  /**
   * back to the test config's keys
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#tearDown()
   */
  @Override
  protected void tearDown() {
    MorphTestKeys.removeKeys();
    super.tearDown();
  }

  /**
   * 
   */
  public void testMorph() {
    String morphed = Morph.encrypt("whatever");
    assertFalse(StringUtils.equals(morphed, "whatever"));
    String unmorphed = Morph.decrypt(morphed);
    assertEquals(unmorphed, "whatever");
  }
  
  /**
   * test that decryptIfFile returns plain password unchanged
   */
  public void testDecryptIfFilePlainPassword() {
    assertEquals("mypassword", Morph.decryptIfFile("mypassword"));
  }

  /**
   * test that decryptIfFile returns an encrypted password decrypted
   */
  public void testDecryptIfFileEncryptedPassword() {
    String encrypted = Morph.encrypt("mypassword");
    assertEquals("mypassword", Morph.decryptIfFile(encrypted));
  }

  /**
   * test that decryptIfFile preserves password with equals sign in the middle
   */
  public void testDecryptIfFilePasswordWithEqualsInMiddle() {
    assertEquals("passwo=rd", Morph.decryptIfFile("passwo=rd"));
  }

  /**
   * test that decryptIfFile preserves password with equals sign near the start
   */
  public void testDecryptIfFilePasswordWithEqualsNearStart() {
    assertEquals("p=assword", Morph.decryptIfFile("p=assword"));
  }

  /**
   * test that decryptIfFile preserves password starting with equals sign
   */
  public void testDecryptIfFilePasswordStartingWithEquals() {
    assertEquals("=password", Morph.decryptIfFile("=password"));
  }

  /**
   * test that decryptIfFile preserves password that is just an equals sign
   */
  public void testDecryptIfFilePasswordJustEquals() {
    assertEquals("=", Morph.decryptIfFile("="));
  }

  /**
   * test that decryptIfFile handles null input
   */
  public void testDecryptIfFileNull() {
    assertEquals("", Morph.decryptIfFile(null));
  }

  /**
   * test that decryptIfFile handles empty string input
   */
  public void testDecryptIfFileEmpty() {
    assertEquals("", Morph.decryptIfFile(""));
  }

  /**
   * test that decryptIfFile preserves passwords with special characters
   */
  public void testDecryptIfFilePasswordWithSpecialChars() {
    assertEquals("p@ss!w#rd$%^&*", Morph.decryptIfFile("p@ss!w#rd$%^&*"));
  }

  /**
   * test that encrypt then decryptIfFile round trips with equals in password
   */
  public void testEncryptDecryptIfFileRoundTripWithEquals() {
    String password = "p=assword";
    String encrypted = Morph.encrypt(password);
    assertEquals(password, Morph.decryptIfFile(encrypted));
  }

  /**
   * test that Morph.decrypt throws on empty string input (base64 decodes to empty bytes)
   */
  public void testDecryptThrowsOnEmptyString() {
    try {
      Morph.decrypt("");
      fail("Expected RuntimeException for empty string decrypt");
    } catch (RuntimeException e) {
      // expected
    }
  }

  /**
   * test that Morph.decrypt throws on input that base64 decodes to empty bytes (equals at start)
   */
  public void testDecryptThrowsOnEqualsAtStart() {
    try {
      Morph.decrypt("=password");
      fail("Expected RuntimeException for input that base64 decodes to empty bytes");
    } catch (RuntimeException e) {
      // expected
    }
  }

  /**
   * a real encrypted value must be detected as encrypted
   */
  public void testIsEncryptedRealCiphertext() {
    String encrypted = Morph.encrypt("whatever");
    assertTrue("real ciphertext should be detected as encrypted", Morph.isEncrypted(encrypted));
  }

  /**
   * null / empty are never encrypted
   */
  public void testIsEncryptedBlank() {
    assertFalse(Morph.isEncrypted(null));
    assertFalse(Morph.isEncrypted(""));
    assertFalse(Morph.isEncrypted("   "));
  }

  /**
   * free-form text with non-Base64 characters (spaces, commas, parens) must not
   * be misdetected as ciphertext.  This is the data-provider-query SQL bug:
   * Base64.decodeBase64 silently strips the punctuation and the remaining
   * letters/digits could "decrypt" to garbage, so the SQL was stored encrypted.
   */
  public void testIsEncryptedSqlQueryNotDetected() {
    String sql = "SELECT C.CAMPUS_ID as SUBJECT_ID, HR_STATUS AS empl_hrstatus, deptid AS empl_deptid, "
        + "Position_nbr AS empl_positionnbr, jobcode AS empl_jobcode, empl_class as empl_emplclass, "
        + "reports_to AS empl_reportsto FROM PS_ISU_CS_JOB_VW A, PSOPRDEFN B, SYSADM.PS_PERSON_SA C "
        + "WHERE ( A.EFFDT = (SELECT MAX(A_ED.EFFDT) FROM PS_ISU_CS_JOB_VW A_ED WHERE A.EMPLID = A_ED.EMPLID "
        + "AND A.EMPL_RCD = A_ED.EMPL_RCD AND A_ED.EFFDT <= SYSDATE) AND A.HR_STATUS = 'A' AND A.JOB_INDICATOR = 'P')";
    assertFalse("a SQL query must not be detected as encrypted", Morph.isEncrypted(sql));
  }

  /**
   * a value containing whitespace can never be our (non-chunked Base64)
   * ciphertext, so it must not be detected as encrypted
   */
  public void testIsEncryptedTextWithSpacesNotDetected() {
    assertFalse(Morph.isEncrypted("this is a plain sentence"));
    assertFalse(Morph.isEncrypted("empl_class = 'APN'"));
  }

  /**
   * Deterministic regression for the bug: take a value that really IS our
   * ciphertext (so it decrypts by construction), then insert a space.
   * Base64.decodeBase64 silently strips the space, so the OLD "did decrypt()
   * not throw?" logic would still report this as encrypted (this assertion goes
   * RED if the strict-Base64 gate in Morph.isEncrypted is removed).  The fix
   * rejects it because a real Morph value never contains whitespace.  This does
   * not depend on the encryption key, unlike an arbitrary plaintext that only
   * accidentally decrypts.
   */
  public void testIsEncryptedRejectsCiphertextWithEmbeddedSpace() {
    String ciphertext = Morph.encrypt("secretvalue");
    // sanity: the untouched ciphertext must still be detected as encrypted
    assertTrue(Morph.isEncrypted(ciphertext));
    int mid = ciphertext.length() / 2;
    String withSpace = ciphertext.substring(0, mid) + " " + ciphertext.substring(mid);
    // sanity: the stripped-and-decoded bytes are identical, so it still decrypts
    assertEquals("secretvalue", Morph.decrypt(withSpace));
    // but it must NOT be classified as an encrypted value
    assertFalse("ciphertext with an embedded space must not be detected as encrypted",
        Morph.isEncrypted(withSpace));
  }

  /**
   *
   */
  public void testMorphFromFile() {
    String morphed = Morph.encrypt("whatever");
    
    //System.out.println("'" + morphed + "'");
    
    File tempFile = new File(GrouperUtil.tmpDir(true) + "morph_" + GrouperUtil.uniqueId() + ".pass");
    try {
      GrouperUtil.saveStringIntoFile(tempFile, morphed);
      
      assertFalse(StringUtils.equals(morphed, "whatever"));
  
      String unmorphed = Morph.decryptIfFile(tempFile.getAbsolutePath());
      assertEquals(unmorphed, "whatever");
    } finally {    
      GrouperUtil.deleteFile(tempFile);
    }
  }

  /** original format value of "Summer2026!" with key 1 secret abcd1234 (server variant) */
  private static final String ORIGINAL_KNOWN_VALUE = "aGcn0LOBZ+dbxMB+BllRkw==";

  /**
   * the original format is unchanged: a known value still decrypts, and while key 1 is the only key it is
   * still what is written
   */
  public void testOriginalFormatUnchanged() {
    MorphTestKeys.assignKey1("abcd1234");
    assertEquals("Summer2026!", Morph.decrypt(ORIGINAL_KNOWN_VALUE));
    assertEquals(ORIGINAL_KNOWN_VALUE, Morph.encrypt("Summer2026!"));
    assertTrue(Morph.isEncrypted(ORIGINAL_KNOWN_VALUE));
  }

  /**
   * once key 2 has started, values are written in m2 with key 2, and still read
   */
  public void testM2RoundTrip() {
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    String encrypted = Morph.encrypt("whatever");
    assertTrue(encrypted, encrypted.matches("^m2:2:[A-Za-z0-9+/]+={0,2}$"));
    assertEquals(MorphFormat.M2, MorphFormat.forValue(encrypted));
    assertEquals("whatever", Morph.decrypt(encrypted));
    assertEquals("", Morph.decrypt(Morph.encrypt("")));
    assertTrue(Morph.isEncrypted(encrypted));
    assertEquals("whatever", Morph.decryptIfFile(encrypted));
  }

  /**
   * m2 encrypts the same value differently each time
   */
  public void testM2NotDeterministic() {
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    String encrypted1 = Morph.encrypt("whatever");
    String encrypted2 = Morph.encrypt("whatever");
    assertFalse(encrypted1.equals(encrypted2));
    assertEquals("whatever", Morph.decrypt(encrypted1));
    assertEquals("whatever", Morph.decrypt(encrypted2));
  }

  /**
   * m2 is UTF-8, not the platform charset
   */
  public void testM2NonAscii() {
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    String clearText = "Pa\u00dfwort-\u00fc-\u65e5\u672c";
    assertEquals(clearText, Morph.decrypt(Morph.encrypt(clearText)));
  }

  /**
   * any change to an m2 value is detected instead of decrypting to garbage, including the key number
   */
  public void testM2ChangeDetected() {
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(10));
    String encrypted = Morph.encrypt("role=readonly...user=alice");

    int index = encrypted.length() - 5;
    char replacement = encrypted.charAt(index) == 'A' ? 'B' : 'A';
    String changed = encrypted.substring(0, index) + replacement + encrypted.substring(index + 1);
    try {
      Morph.decrypt(changed);
      fail("a changed value must not decrypt");
    } catch (RuntimeException re) {
      assertTrue(re.getMessage(), re.getMessage().contains("changed"));
    }

    try {
      Morph.decrypt(encrypted.substring(0, encrypted.length() - 8));
      fail("a cut off value must not decrypt");
    } catch (RuntimeException re) {
      // expected
    }

    // the header is authenticated: the same bytes under key 3 do not decrypt
    MorphTestKeys.assignNewKey(3, MorphTestKeys.daysAgo(1));
    try {
      Morph.decrypt("m2:3:" + encrypted.substring("m2:2:".length()));
      fail("a changed key number must not decrypt");
    } catch (RuntimeException re) {
      // expected
    }
  }

  /**
   * a value from a different secret for the same key number is refused, never garbage
   */
  public void testM2DifferentSecretRefused() {
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    String encrypted = Morph.encrypt("whatever");
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    try {
      Morph.decrypt(encrypted);
      fail("a value from another secret must not decrypt");
    } catch (RuntimeException re) {
      assertTrue(re.getMessage(), re.getMessage().contains("different secret"));
    }
  }

  /**
   * after key 2 is added, original format values are still read and new values are m2
   */
  public void testOriginalReadAfterKey2() {
    String original = Morph.encrypt("old value");
    assertEquals(MorphFormat.ORIGINAL, MorphFormat.forValue(original));
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(5));
    assertEquals("old value", Morph.decrypt(original));
    assertEquals("old value", Morph.decryptIfFile(original));
    assertTrue(Morph.isEncrypted(original));
    assertTrue(Morph.encrypt("new value").startsWith("m2:2:"));
  }

  /**
   * a key before its start timestamp decrypts but does not encrypt
   */
  public void testKeyBeforeStartDecryptsOnly() {
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(10));
    String key3 = MorphTestKeys.assignNewKey(3, MorphTestKeys.daysAgo(1));
    String fromKey3 = Morph.encrypt("from key 3");
    assertTrue(fromKey3, fromKey3.startsWith("m2:3:"));

    // key 3 moved to start in an hour: it still decrypts, key 2 encrypts
    MorphTestKeys.assignKey(3, key3, Instant.now().plus(1, ChronoUnit.HOURS));
    assertEquals("from key 3", Morph.decrypt(fromKey3));
    assertTrue(Morph.encrypt("x").startsWith("m2:2:"));
  }

  /**
   * rotation: key 3 encrypts, key 2 values still read until key 2 retires
   */
  public void testRotation() {
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(100));
    String fromKey2 = Morph.encrypt("from key 2");
    MorphTestKeys.assignNewKey(3, MorphTestKeys.daysAgo(1));
    assertTrue(Morph.encrypt("x").startsWith("m2:3:"));
    assertEquals("from key 2", Morph.decrypt(fromKey2));
  }

  /**
   * a value under a retired key fails with a clear error
   */
  public void testRetiredKeyError() {
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(100));
    String fromKey2 = Morph.encrypt("from key 2");
    MorphTestKeys.assignNewKey(3, MorphTestKeys.daysAgo(61));
    try {
      Morph.decrypt(fromKey2, "grouper.properties some.secret (database)");
      fail("a value under a retired key must not decrypt");
    } catch (RuntimeException re) {
      assertTrue(re.getMessage(), re.getMessage().contains("retired"));
      assertTrue(re.getMessage(), re.getMessage().contains("grouper.properties some.secret (database)"));
    }
    // still counts as encrypted, so it is not encrypted again
    assertTrue(Morph.isEncrypted(fromKey2));
  }

  /**
   * decrypting with a named key also refuses a retired key: key 2 (m2) and key 1 (the original format)
   */
  public void testDecryptWithKeyRetired() {
    String fromKey1 = Morph.encryptWithKey("from key 1", 1);
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(59));
    String fromKey2 = Morph.encryptWithKey("from key 2", 2);
    assertEquals("from key 1", Morph.decryptWithKey(fromKey1, 1));
    assertEquals("from key 2", Morph.decryptWithKey(fromKey2, 2));

    // key 3 started 61 days ago, so keys 1 and 2 are retired but still configured
    MorphTestKeys.assignNewKey(3, MorphTestKeys.daysAgo(61));
    String[] values = new String[] {fromKey1, fromKey2};
    for (int i = 0; i < values.length; i++) {
      try {
        Morph.decryptWithKey(values[i], i + 1);
        fail("key " + (i + 1) + " is retired");
      } catch (RuntimeException re) {
        assertTrue(re.getMessage(), re.getMessage().contains("retired"));
      }
    }
    assertEquals("from key 3", Morph.decryptWithKey(Morph.encrypt("from key 3"), 3));
  }

  /**
   * an early retire timestamp retires a key before its 60 days
   */
  public void testEarlyRetire() {
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(100));
    String fromKey2 = Morph.encrypt("from key 2");
    MorphTestKeys.assignNewKey(3, MorphTestKeys.daysAgo(10));
    assertEquals("from key 2", Morph.decrypt(fromKey2));
    MorphStringConfig.retrieveConfig().propertiesOverrideMap().put("encrypt.key.2.retireTimestamp",
        MorphKeys.formatTimestamp(MorphTestKeys.daysAgo(1)));
    MorphKeys.clearCache();
    try {
      Morph.decrypt(fromKey2);
      fail("an early retired key must not decrypt");
    } catch (RuntimeException re) {
      assertTrue(re.getMessage(), re.getMessage().contains("retired"));
    }
  }

  /**
   * once key 1 is retired, anything not in m2 is plain text
   */
  public void testOriginalRetiredIsPlainText() {
    String original = Morph.encrypt("old value");
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(61));
    assertEquals(original, Morph.decrypt(original));
    assertEquals(original, Morph.decryptIfFile(original));
    assertFalse(Morph.isEncrypted(original));
    assertEquals("plain", Morph.decrypt("plain"));
    assertEquals("", Morph.decrypt(""));
  }

  /**
   * a site with no key 1: anything not in m2 is plain text
   */
  public void testNoKey1() {
    MorphTestKeys.assignKey1("");
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    assertEquals("plain", Morph.decrypt("plain"));
    assertEquals("whatever", Morph.decrypt(Morph.encrypt("whatever")));
  }

  /**
   * an m2 value under a key which is not configured: an error, but it counts as encrypted
   */
  public void testUnknownKey() {
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    String encrypted = Morph.encrypt("whatever");
    String unknown = "m2:7:" + encrypted.substring("m2:2:".length());
    assertTrue(Morph.isEncrypted(unknown));
    try {
      Morph.decrypt(unknown);
      fail("an unknown key must not decrypt");
    } catch (RuntimeException re) {
      assertTrue(re.getMessage(), re.getMessage().contains("not configured"));
    }
  }

  /**
   * shapes which start like m2 but are not a whole value
   */
  public void testM2LookAlikes() {
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    assertFalse(Morph.isEncrypted("m2:deadbeef:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"));
    assertFalse(Morph.isEncrypted("m2: some text"));
    assertFalse(Morph.isEncrypted("m2:2:short"));
    // plain text which happens to start with the prefix is passed through like other plain text
    assertEquals("m2: some text", Morph.decryptIfFile("m2: some text"));
    try {
      Morph.decrypt("m2:2:short");
      fail("an incomplete m2 value must not decrypt");
    } catch (RuntimeException re) {
      assertTrue(re.getMessage(), re.getMessage().contains("not a complete value"));
    }
  }

  /**
   * an m2 value which does not decrypt is an error from decryptIfFile, rather than the encrypted text being
   * used as if it were the password
   */
  public void testDecryptIfFileM2WrongKeyThrows() {
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    String encrypted = Morph.encrypt("whatever");
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    try {
      Morph.decryptIfFile(encrypted, "grouper-loader.properties ldap.personLdap.pass (file)");
      fail("an m2 value from another secret must not be passed through");
    } catch (RuntimeException re) {
      assertTrue(re.getMessage(), re.getMessage().contains("ldap.personLdap.pass"));
    }
  }

  /**
   * values grouperClient wrote use the grouperClient variant of key 1: decryptClientValue reads them, and m2
   * values are the same for both
   */
  public void testDecryptClientValue() {
    @SuppressWarnings("deprecation")
    String clientKey = GrouperClientUtils.encryptKey();
    String clientValue = new Crypto(clientKey).encrypt("client secret");
    assertEquals("client secret", Morph.decryptClientValue(clientValue));
    assertEquals("client secret", new Crypto(clientKey).decrypt(clientValue));

    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    String m2Value = Morph.encrypt("m2 secret");
    assertEquals("m2 secret", Morph.decryptClientValue(m2Value));
    // the grouperClient crypto object reads m2 too
    assertEquals("m2 secret", new Crypto(clientKey).decrypt(m2Value));
    assertEquals("client secret", Morph.decryptClientValue(clientValue));

    // after key 1 retires the client variant is plain text too
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(61));
    assertEquals(clientValue, Morph.decryptClientValue(clientValue));
  }

  /**
   * the default crypto object routes to Morph
   */
  public void testCryptoRoutesToMorph() {
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    String encrypted = new Crypto().encrypt("whatever");
    assertTrue(encrypted.startsWith("m2:2:"));
    assertEquals("whatever", new Crypto().decrypt(encrypted));
  }

  /**
   * a bad key 2 stops encrypting and decrypting with a clear error
   */
  public void testBadKeyConfigFails() {
    MorphStringConfig.retrieveConfig().propertiesOverrideMap().put("encrypt.key.2", "notAGeneratedKey");
    MorphStringConfig.retrieveConfig().propertiesOverrideMap().put("encrypt.key.2.encryptStartTimestamp",
        MorphKeys.formatTimestamp(MorphTestKeys.daysAgo(1)));
    MorphKeys.clearCache();
    try {
      Morph.encrypt("whatever");
      fail("a key which is not generated must not load");
    } catch (RuntimeException re) {
      assertTrue(re.getMessage(), re.getMessage().contains("not a generated key"));
      assertFalse(re.getMessage(), re.getMessage().contains("notAGeneratedKey"));
      // how to generate one, never a usable key since this goes to the logs
      assertTrue(re.getMessage(), re.getMessage().contains("openssl rand -base64 32"));
      assertFalse(re.getMessage(), Pattern.compile("[A-Za-z0-9+/]{43}=").matcher(re.getMessage()).find());
    }
  }

}
