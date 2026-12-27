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
import com.amazonaws.services.s3.AmazonS3URI;

import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.morphString.Morph;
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

    // every byte: header, nonce, ciphertext, tag
    for (int i = 0; i < encrypted.length; i++) {
      byte[] changed = encrypted.clone();
      changed[i] ^= 1;
      assertNotDecrypted("byte " + i + " changed", changed, instanceKey);
    }
    // every shorter length, and a byte added
    for (int i = 0; i < encrypted.length; i++) {
      assertNotDecrypted("cut off at " + i, Arrays.copyOf(encrypted, i), instanceKey);
    }
    assertNotDecrypted("byte added", Arrays.copyOf(encrypted, encrypted.length + 1), instanceKey);

    assertNotDecrypted("wrong key", encrypted, GrouperFileEncryption.generateInstanceKey());
    assertNotDecrypted("wrong key", encrypted, ORIGINAL_KEY);
  }

  /**
   * a file which starts with the header is never read in the original format, even if it would decrypt that way
   * @throws Exception
   */
  public void testHeaderNeverOriginalFormat() throws Exception {
    // a whole block of padding: with this at the end, any blocks before it decrypt in the original format
    byte[] paddingBlock = encryptOriginal("", ORIGINAL_KEY);
    assertEquals(16, paddingBlock.length);

    // too short for a nonce and tag, and long enough
    for (int length : new int[] {32, 48, 160}) {
      byte[] crafted = new byte[length];
      System.arraycopy("grouperFile2:".getBytes("US-ASCII"), 0, crafted, 0, 13);
      System.arraycopy(paddingBlock, 0, crafted, length - 16, 16);

      Cipher cipher = Cipher.getInstance("AES");
      cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(ORIGINAL_KEY.getBytes(), "AES"));
      assertEquals("decrypts in the original format", length - 16, cipher.doFinal(crafted).length);

      assertNotDecrypted("length " + length, crafted, ORIGINAL_KEY);
    }
  }

  /**
   * a file without the header is not read with a new key, which never wrote the original format
   * @throws Exception
   */
  public void testNewKeyNeedsHeader() throws Exception {
    String newKey = GrouperFileEncryption.generateInstanceKey();
    Cipher cipher = Cipher.getInstance("AES");
    cipher.init(Cipher.ENCRYPT_MODE, GrouperFileEncryption.secretKey(newKey));
    assertNotDecrypted("no header", cipher.doFinal(CONTENTS.getBytes()), newKey);
  }

  /**
   * @param message
   * @param encryptedBytes
   * @param instanceKey
   */
  private static void assertNotDecrypted(String message, byte[] encryptedBytes, String instanceKey) {
    boolean decrypted = false;
    try {
      GrouperFileEncryption.decrypt(encryptedBytes, instanceKey);
      decrypted = true;
    } catch (RuntimeException re) {
      // good
    }
    assertFalse(message, decrypted);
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
    String plain = GrouperFileEncryption.databaseValue(CONTENTS, null);
    assertTrue(GrouperFileEncryption.isDatabaseValuePlain(plain));
    assertEquals(CONTENTS, GrouperFileEncryption.databaseValueToContents(plain, null));
    assertEquals("", GrouperFileEncryption.databaseValueToContents(GrouperFileEncryption.databaseValue(null, null), null));

    String original = Base64.getEncoder().encodeToString(encryptOriginal(CONTENTS, ORIGINAL_KEY));
    assertFalse(GrouperFileEncryption.isDatabaseValuePlain(original));
    assertTrue(GrouperFileEncryption.isDatabaseValueOriginal(original));
    assertFalse(GrouperFileEncryption.isDatabaseValueOriginal(plain));
    try {
      GrouperFileEncryption.databaseValueToContents(original, null);
      fail("original format without a key");
    } catch (RuntimeException re) {
      // good
    }
  }

  /**
   * grouper_file values are encrypted if configured, and read whatever the setting is then
   */
  public void testDatabaseValueEncrypted() {
    String contents = CONTENTS + "\u00e9\u4e2d\n";
    assertFalse("default", GrouperFileEncryption.isDatabaseEncrypt());
    for (String instanceKey : new String[] {GrouperFileEncryption.generateInstanceKey(), ORIGINAL_KEY}) {
      String stored = null;
      GrouperConfig.retrieveConfig().propertiesOverrideMap().put(GrouperFileEncryption.DATABASE_ENCRYPT_CONFIG, "true");
      try {
        stored = GrouperFileEncryption.databaseValue(contents, instanceKey);
      } finally {
        GrouperConfig.retrieveConfig().propertiesOverrideMap().remove(GrouperFileEncryption.DATABASE_ENCRYPT_CONFIG);
      }
      assertTrue(stored, stored.startsWith(GrouperFileEncryption.DATABASE_ENCRYPTED_PREFIX));
      assertFalse(stored, stored.contains("John"));
      assertFalse(GrouperFileEncryption.isDatabaseValuePlain(stored));
      assertFalse(GrouperFileEncryption.isDatabaseValueOriginal(stored));
      // the setting is false again
      assertEquals(contents, GrouperFileEncryption.databaseValueToContents(stored, Morph.encrypt(instanceKey)));
      assertDatabaseValueNotRead("no key", stored, null);
      assertDatabaseValueNotRead("wrong key", stored, Morph.encrypt(GrouperFileEncryption.generateInstanceKey()));
      assertDatabaseValueNotRead("no header after the prefix", GrouperFileEncryption.DATABASE_ENCRYPTED_PREFIX
          + Base64.getEncoder().encodeToString(new byte[48]), Morph.encrypt(instanceKey));
    }
  }

  /**
   * @param message
   * @param stored
   * @param encryptedInstanceKey
   */
  private static void assertDatabaseValueNotRead(String message, String stored, String encryptedInstanceKey) {
    boolean read = false;
    try {
      GrouperFileEncryption.databaseValueToContents(stored, encryptedInstanceKey);
      read = true;
    } catch (RuntimeException re) {
      // good
    }
    assertFalse(message, read);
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
   * the KMS client inside the S3 client gets the region too, so the AWS SDK does not have to find one in the environment,
   * and the region is found again from the URL of a saved file (no call to AWS)
   */
  public void testS3Region() {
    AWSStaticCredentialsProvider credentialsProvider = new AWSStaticCredentialsProvider(new BasicAWSCredentials("a", "b"));
    for (String region : new String[] {"us-west-2", "us-east-1"}) {
      assertEquals(region, GrouperFileEncryption.cryptoConfiguration(region).getAwsKmsRegion().getName());

      AmazonS3 amazonS3 = GrouperFileEncryption.s3EncryptionClient(GrouperFileEncryption.generateInstanceKey(),
          credentialsProvider, region);
      // the region is in the URL, except for us-east-1
      String url = amazonS3.getUrl("bucket", "folder/file.csv").toString();
      assertEquals(url, region, GrouperFileEncryption.s3Region(new AmazonS3URI(url)));
    }
    assertNull(GrouperFileEncryption.cryptoConfiguration(null).getAwsKmsRegion());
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
