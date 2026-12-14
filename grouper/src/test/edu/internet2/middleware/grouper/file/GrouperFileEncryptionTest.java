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
package edu.internet2.middleware.grouper.file;

import java.util.Arrays;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

import com.amazonaws.auth.AWSStaticCredentialsProvider;
import com.amazonaws.auth.BasicAWSCredentials;
import com.amazonaws.services.s3.AmazonS3;

import junit.framework.TestCase;
import junit.textui.TestRunner;

/**
 * report and workflow file encryption (GRP-7676).  No database
 */
public class GrouperFileEncryptionTest extends TestCase {

  /** an instance key from before v7.11.0: 16 letters and digits */
  private static final String ORIGINAL_KEY = "abcdEFGH12345678";

  /** file contents */
  private static final String CONTENTS = "name,id\nJohn Smith,12345\n";

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GrouperFileEncryptionTest("testRoundTrip"));
  }

  /**
   * @param name
   */
  public GrouperFileEncryptionTest(String name) {
    super(name);
  }

  /**
   * a new key is base64 of 32 bytes, AES-256.  A key from before v7.11.0 is its 16 bytes, AES-128
   */
  public void testKeys() {
    String newKey = GrouperFileEncryption.generateInstanceKey();
    assertEquals(44, newKey.length());
    assertEquals(32, GrouperFileEncryption.secretKey(newKey).getEncoded().length);
    assertFalse(newKey.equals(GrouperFileEncryption.generateInstanceKey()));
    assertEquals(16, GrouperFileEncryption.secretKey(ORIGINAL_KEY).getEncoded().length);
  }

  /**
   * encrypt then decrypt gives the contents back, with either kind of key, and each file gets its own nonce
   */
  public void testRoundTrip() {
    for (String instanceKey : new String[] {GrouperFileEncryption.generateInstanceKey(), ORIGINAL_KEY}) {
      byte[] encrypted = GrouperFileEncryption.encrypt(CONTENTS.getBytes(), instanceKey);
      assertEquals(CONTENTS, new String(GrouperFileEncryption.decrypt(encrypted, instanceKey)));
      assertTrue("grouperFile2:".equals(new String(Arrays.copyOfRange(encrypted, 0, 13))));
      assertFalse(Arrays.equals(encrypted, GrouperFileEncryption.encrypt(CONTENTS.getBytes(), instanceKey)));
    }
  }

  /**
   * a changed file or the wrong key is an error
   */
  public void testTamperAndWrongKey() {
    String instanceKey = GrouperFileEncryption.generateInstanceKey();
    byte[] encrypted = GrouperFileEncryption.encrypt(CONTENTS.getBytes(), instanceKey);

    byte[] changed = encrypted.clone();
    changed[changed.length - 1] ^= 1;
    try {
      GrouperFileEncryption.decrypt(changed, instanceKey);
      fail("changed file decrypted");
    } catch (RuntimeException re) {
      // good
    }

    try {
      GrouperFileEncryption.decrypt(encrypted, GrouperFileEncryption.generateInstanceKey());
      fail("decrypted with the wrong key");
    } catch (RuntimeException re) {
      // good
    }
  }

  /**
   * a file in the original format, as written before v7.11.0, still opens
   * @throws Exception
   */
  public void testOriginalFormat() throws Exception {
    byte[] original = encryptOriginal(CONTENTS, ORIGINAL_KEY);
    assertEquals(CONTENTS, new String(GrouperFileEncryption.decrypt(original, ORIGINAL_KEY)));
  }

  /**
   * grouper_file values: plain text with a prefix, or base64 in the original format
   * @throws Exception
   */
  public void testDatabaseValue() throws Exception {
    String plain = GrouperFileEncryption.databaseValue(CONTENTS);
    assertTrue(GrouperFileEncryption.isDatabaseValuePlain(plain));
    assertEquals(CONTENTS, GrouperFileEncryption.databaseValueToContents(plain, null));
    assertEquals("", GrouperFileEncryption.databaseValueToContents(GrouperFileEncryption.databaseValue(null), null));

    String original = Base64.getEncoder().encodeToString(encryptOriginal(CONTENTS, ORIGINAL_KEY));
    assertFalse(GrouperFileEncryption.isDatabaseValuePlain(original));
    try {
      GrouperFileEncryption.databaseValueToContents(original, null);
      fail("original format without a key");
    } catch (RuntimeException re) {
      // good
    }
  }

  /**
   * the S3 client builds with either kind of key (no call to AWS)
   */
  public void testS3Client() {
    AWSStaticCredentialsProvider credentialsProvider = new AWSStaticCredentialsProvider(new BasicAWSCredentials("a", "b"));
    for (String instanceKey : new String[] {GrouperFileEncryption.generateInstanceKey(), ORIGINAL_KEY}) {
      AmazonS3 amazonS3 = GrouperFileEncryption.s3EncryptionClient(instanceKey, credentialsProvider, "us-east-1");
      assertEquals("AmazonS3EncryptionClientV2", amazonS3.getClass().getSimpleName());
    }
  }

  /**
   * @param contents
   * @param instanceKey
   * @return the contents encrypted the way files were before v7.11.0
   * @throws Exception
   */
  public static byte[] encryptOriginal(String contents, String instanceKey) throws Exception {
    Cipher cipher = Cipher.getInstance("AES");
    cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(instanceKey.getBytes(), "AES"));
    return cipher.doFinal(contents.getBytes());
  }
}
