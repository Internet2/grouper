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
import java.util.Arrays;

import org.apache.commons.lang3.StringUtils;

import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.morphString.Crypto;
import edu.internet2.middleware.morphString.Morph;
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

  /**
   * 
   */
  public void testMorph() {
    Morph.testMorphKey = "ert234mN54";
    String morphed = Morph.encrypt("whatever");
    assertFalse(StringUtils.equals(morphed, "whatever"));
    String unmorphed = Morph.decrypt(morphed);
    assertEquals(unmorphed, "whatever");
  }
  
  /**
   * test that decryptIfFile returns plain password unchanged
   */
  public void testDecryptIfFilePlainPassword() {
    Morph.testMorphKey = "ert234mN54";
    assertEquals("mypassword", Morph.decryptIfFile("mypassword"));
  }

  /**
   * test that decryptIfFile returns an encrypted password decrypted
   */
  public void testDecryptIfFileEncryptedPassword() {
    Morph.testMorphKey = "ert234mN54";
    String encrypted = Morph.encrypt("mypassword");
    assertEquals("mypassword", Morph.decryptIfFile(encrypted));
  }

  /**
   * test that decryptIfFile preserves password with equals sign in the middle
   */
  public void testDecryptIfFilePasswordWithEqualsInMiddle() {
    Morph.testMorphKey = "ert234mN54";
    assertEquals("passwo=rd", Morph.decryptIfFile("passwo=rd"));
  }

  /**
   * test that decryptIfFile preserves password with equals sign near the start
   */
  public void testDecryptIfFilePasswordWithEqualsNearStart() {
    Morph.testMorphKey = "ert234mN54";
    assertEquals("p=assword", Morph.decryptIfFile("p=assword"));
  }

  /**
   * test that decryptIfFile preserves password starting with equals sign
   */
  public void testDecryptIfFilePasswordStartingWithEquals() {
    Morph.testMorphKey = "ert234mN54";
    assertEquals("=password", Morph.decryptIfFile("=password"));
  }

  /**
   * test that decryptIfFile preserves password that is just an equals sign
   */
  public void testDecryptIfFilePasswordJustEquals() {
    Morph.testMorphKey = "ert234mN54";
    assertEquals("=", Morph.decryptIfFile("="));
  }

  /**
   * test that decryptIfFile handles null input
   */
  public void testDecryptIfFileNull() {
    Morph.testMorphKey = "ert234mN54";
    assertEquals("", Morph.decryptIfFile(null));
  }

  /**
   * test that decryptIfFile handles empty string input
   */
  public void testDecryptIfFileEmpty() {
    Morph.testMorphKey = "ert234mN54";
    assertEquals("", Morph.decryptIfFile(""));
  }

  /**
   * test that decryptIfFile preserves passwords with special characters
   */
  public void testDecryptIfFilePasswordWithSpecialChars() {
    Morph.testMorphKey = "ert234mN54";
    assertEquals("p@ss!w#rd$%^&*", Morph.decryptIfFile("p@ss!w#rd$%^&*"));
  }

  /**
   * test that encrypt then decryptIfFile round trips with equals in password
   */
  public void testEncryptDecryptIfFileRoundTripWithEquals() {
    Morph.testMorphKey = "ert234mN54";
    String password = "p=assword";
    String encrypted = Morph.encrypt(password);
    assertEquals(password, Morph.decryptIfFile(encrypted));
  }

  /**
   * test that Morph.decrypt throws on empty string input (base64 decodes to empty bytes)
   */
  public void testDecryptThrowsOnEmptyString() {
    Morph.testMorphKey = "ert234mN54";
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
    Morph.testMorphKey = "ert234mN54";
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
    Morph.testMorphKey = "ert234mN54";
    String encrypted = Morph.encrypt("whatever");
    assertTrue("real ciphertext should be detected as encrypted", Morph.isEncrypted(encrypted));
  }

  /**
   * null / empty are never encrypted
   */
  public void testIsEncryptedBlank() {
    Morph.testMorphKey = "ert234mN54";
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
    Morph.testMorphKey = "ert234mN54";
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
    Morph.testMorphKey = "ert234mN54";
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
    Morph.testMorphKey = "ert234mN54";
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
    Morph.testMorphKey = "ert234mN54";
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

  /** format 1 value of "Summer2026!" with key "abcd1234w" (secret abcd1234), made before format 2 existed */
  private static final String FORMAT_1_KNOWN_VALUE = "aGcn0LOBZ+dbxMB+BllRkw==";

  /**
   * format 1 is unchanged: a value encrypted before format 2 still decrypts, and format 1 still writes it
   */
  public void testFormat1Unchanged() {
    Crypto crypto = new Crypto("abcd1234w").assignWriteVersion(1);
    assertEquals("Summer2026!", crypto.decrypt(FORMAT_1_KNOWN_VALUE));
    assertEquals(FORMAT_1_KNOWN_VALUE, crypto.encrypt("Summer2026!"));
  }

  /**
   * format 2 round trips and has the m2:keyId: header
   */
  public void testFormat2RoundTrip() {
    Crypto crypto = new Crypto("ert234mN54w").assignWriteVersion(2);
    String encrypted = crypto.encrypt("whatever");
    assertTrue(encrypted, encrypted.matches("^m2:[0-9a-f]{8}:[A-Za-z0-9+/]+={0,2}$"));
    assertTrue(Crypto.isFormat2(encrypted));
    assertEquals("whatever", crypto.decrypt(encrypted));
    assertEquals("", crypto.decrypt(crypto.encrypt("")));
  }

  /**
   * format 2 encrypts the same value differently each time, with the same key id
   */
  public void testFormat2NotDeterministic() {
    Crypto crypto = new Crypto("ert234mN54w").assignWriteVersion(2);
    String encrypted1 = crypto.encrypt("whatever");
    String encrypted2 = crypto.encrypt("whatever");
    assertFalse(encrypted1.equals(encrypted2));
    assertEquals(encrypted1.substring(0, 12), encrypted2.substring(0, 12));
    assertEquals("whatever", crypto.decrypt(encrypted1));
    assertEquals("whatever", crypto.decrypt(encrypted2));
  }

  /**
   * format 2 is UTF-8, not the platform charset
   */
  public void testFormat2NonAscii() {
    Crypto crypto = new Crypto("Gr\u00fc\u00dfe-Geheim-xyz-w").assignWriteVersion(2);
    String clearText = "Pa\u00dfwort-\u00fc-\u65e5\u672c";
    assertEquals(clearText, crypto.decrypt(crypto.encrypt(clearText)));
  }

  /**
   * any change to a format 2 value is detected instead of decrypting to garbage
   */
  public void testFormat2ChangeDetected() {
    Crypto crypto = new Crypto("ert234mN54w").assignWriteVersion(2);
    String encrypted = crypto.encrypt("role=readonly...user=alice");

    // change one character of the encrypted part
    int index = encrypted.length() - 5;
    char replacement = encrypted.charAt(index) == 'A' ? 'B' : 'A';
    String changed = encrypted.substring(0, index) + replacement + encrypted.substring(index + 1);
    try {
      crypto.decrypt(changed);
      fail("a changed value must not decrypt");
    } catch (RuntimeException re) {
      // expected
    }

    // cut off the end
    try {
      crypto.decrypt(encrypted.substring(0, encrypted.length() - 8));
      fail("a cut off value must not decrypt");
    } catch (RuntimeException re) {
      // expected
    }
  }

  /**
   * a format 2 value from another secret is always refused, never garbage
   */
  public void testFormat2WrongKeyRefused() {
    String encrypted = new Crypto("ert234mN54w").assignWriteVersion(2).encrypt("whatever");
    try {
      new Crypto("someOtherSecretw").decrypt(encrypted);
      fail("a value from another secret must not decrypt");
    } catch (RuntimeException re) {
      assertTrue(re.getMessage(), re.getMessage().contains("key id"));
    }
  }

  /**
   * after the secret changes, values from the previous secret are read in both formats, and new values
   * use the new secret
   */
  public void testPreviousKey() {
    Crypto oldCrypto = new Crypto("ert234mN54w");
    String format1 = oldCrypto.assignWriteVersion(1).encrypt("old format 1 value");
    String format2 = oldCrypto.assignWriteVersion(2).encrypt("old format 2 value");

    Crypto newCrypto = new Crypto("aNewSecretValue123w", Arrays.asList("ert234mN54w")).assignWriteVersion(2);
    assertEquals("old format 1 value", newCrypto.decrypt(format1));
    assertEquals("old format 2 value", newCrypto.decrypt(format2));

    String newValue = newCrypto.encrypt("new value");
    assertFalse(newValue.substring(0, 12).equals(format2.substring(0, 12)));
    try {
      oldCrypto.decrypt(newValue);
      fail("the old secret must not decrypt values from the new secret");
    } catch (RuntimeException re) {
      // expected
    }
  }

  /**
   * a crypto object which writes format 2 still reads format 1
   */
  public void testFormat1ReadWhenWritingFormat2() {
    Crypto crypto = new Crypto("abcd1234w").assignWriteVersion(2);
    assertEquals("Summer2026!", crypto.decrypt(FORMAT_1_KNOWN_VALUE));
  }

  /**
   * only 1 and 2 are valid write versions
   */
  public void testInvalidWriteVersion() {
    try {
      new Crypto("ert234mN54w").assignWriteVersion(3).encrypt("whatever");
      fail("write version 3 must be refused");
    } catch (RuntimeException re) {
      assertTrue(re.getMessage(), re.getMessage().contains(Morph.WRITE_VERSION));
    }
  }

  /**
   * Morph writes format 2 when encrypt.writeVersion is 2, and isEncrypted and decryptIfFile handle it
   */
  public void testMorphFormat2FromConfig() {
    Morph.testMorphKey = "ert234mN54";
    MorphStringConfig.retrieveConfig().propertiesOverrideMap().put(Morph.WRITE_VERSION, "2");
    try {
      String encrypted = Morph.encrypt("whatever");
      assertTrue(encrypted, encrypted.startsWith(Crypto.FORMAT_2_PREFIX));
      assertEquals("whatever", Morph.decrypt(encrypted));
      assertTrue(Morph.isEncrypted(encrypted));
      assertEquals("whatever", Morph.decryptIfFile(encrypted));

      // looks like format 2 but is not a value of ours
      assertFalse(Morph.isEncrypted("m2:deadbeef:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"));
      assertFalse(Morph.isEncrypted("m2: some text"));
      // plain text which happens to start with the prefix is passed through like other plain text
      assertEquals("m2: some text", Morph.decryptIfFile("m2: some text"));
    } finally {
      MorphStringConfig.retrieveConfig().propertiesOverrideMap().remove(Morph.WRITE_VERSION);
    }
  }

  /**
   * a format 2 value which does not decrypt is an error from decryptIfFile, rather than the encrypted
   * text being used as if it were the password
   */
  public void testDecryptIfFileFormat2WrongKeyThrows() {
    Morph.testMorphKey = "ert234mN54";
    String encrypted = new Crypto("someOtherSecretw").assignWriteVersion(2).encrypt("whatever");
    try {
      Morph.decryptIfFile(encrypted);
      fail("a format 2 value from another secret must not be passed through");
    } catch (RuntimeException re) {
      // expected
    }
  }
  
}
