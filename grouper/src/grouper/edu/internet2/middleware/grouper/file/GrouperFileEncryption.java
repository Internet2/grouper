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

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.apache.commons.lang3.StringUtils;

import com.amazonaws.auth.AWSCredentialsProvider;
import com.amazonaws.regions.RegionUtils;
import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.AmazonS3EncryptionClientV2Builder;
import com.amazonaws.services.s3.AmazonS3URI;
import com.amazonaws.services.s3.model.CryptoConfigurationV2;
import com.amazonaws.services.s3.model.CryptoMode;
import com.amazonaws.services.s3.model.EncryptionMaterials;
import com.amazonaws.services.s3.model.StaticEncryptionMaterialsProvider;

import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.morphString.Morph;

/**
 * How report and workflow instance files are stored (GRP-7676).
 *
 * <ul>
 *   <li>Grouper database (grouper_file): plain text, with {@link #DATABASE_PLAIN_PREFIX} in front so it is
 *   told apart from a row in the original format (base64, which never has a colon).  If grouper.properties
 *   {@link #DATABASE_ENCRYPT_CONFIG} is true (default false): {@link #DATABASE_ENCRYPTED_PREFIX} and then, in base64, the
 *   same bytes as a file on the file system.  A row says which it is, so both are read whatever the setting.  The
 *   morphString re-encrypt daemon converts rows in the original format to whichever is configured, and leaves the others
 *   as they are.</li>
 *   <li>File system: AES-256-GCM (or AES-128-GCM with an instance key from before v7.11.0) with a random 12 byte
 *   nonce per file and a 128 bit tag.  The file is {@link #HEADER} + nonce + ciphertext and tag, and the header
 *   is the additional authenticated data.  A file without the header is in the original format and still
 *   opens, with an instance key from before v7.11.0.</li>
 *   <li>S3: the AWS SDK S3 encryption client V2 in authenticated encryption mode, which also reads objects the
 *   earlier client wrote.</li>
 * </ul>
 *
 * Instance keys: new ones are 32 random bytes in base64 ({@link #generateInstanceKey()}), saved encrypted with
 * morphString.  An instance key from before v7.11.0 is 16 letters and digits, used as the key bytes.
 */
public class GrouperFileEncryption {

  /** in front of a plain text report or workflow file in grouper_file */
  public static final String DATABASE_PLAIN_PREFIX = "plain:";

  /** in front of an encrypted report or workflow file in grouper_file */
  public static final String DATABASE_ENCRYPTED_PREFIX = "grouperFile2:";

  /** grouper.properties setting: true to encrypt report and workflow files saved in grouper_file */
  public static final String DATABASE_ENCRYPT_CONFIG = "grouperFile.database.encrypt";

  /** first bytes of an encrypted file: "grouperFile2:" */
  private static final byte[] HEADER = "grouperFile2:".getBytes(StandardCharsets.US_ASCII);

  /** GCM nonce bytes */
  private static final int NONCE_BYTES = 12;

  /** GCM tag bits */
  private static final int TAG_BITS = 128;

  /** bytes of an instance key since v7.11.0, one from before is 16 */
  private static final int NEW_KEY_BYTES = 32;

  /** for nonces */
  private static final SecureRandom SECURE_RANDOM = new SecureRandom();

  /**
   * no instances
   */
  private GrouperFileEncryption() {
  }

  /**
   * @return a new instance key: 32 random bytes in base64 (save it encrypted with Morph.encrypt)
   */
  public static String generateInstanceKey() {
    return Morph.generateKey();
  }

  /**
   * The AES key for an instance key.  A new key (base64 of 32 bytes) is AES-256, a key from before v7.11.0
   * (16 letters and digits) is its bytes, AES-128
   * @param instanceKey the decrypted instance key
   * @return the AES key
   */
  public static SecretKey secretKey(String instanceKey) {
    if (StringUtils.isBlank(instanceKey)) {
      throw new RuntimeException("instance key is blank");
    }
    if (instanceKey.length() == 44) {
      try {
        byte[] keyBytes = Base64.getDecoder().decode(instanceKey);
        if (keyBytes.length == NEW_KEY_BYTES) {
          return new SecretKeySpec(keyBytes, "AES");
        }
      } catch (IllegalArgumentException iae) {
        // not base64, use the bytes below
      }
    }
    return new SecretKeySpec(instanceKey.getBytes(), "AES");
  }

  /**
   * encrypt file contents for the file system
   * @param clearBytes
   * @param instanceKey the decrypted instance key
   * @return header + nonce + ciphertext and tag
   */
  public static byte[] encrypt(byte[] clearBytes, String instanceKey) {
    try {
      byte[] nonce = new byte[NONCE_BYTES];
      SECURE_RANDOM.nextBytes(nonce);
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.ENCRYPT_MODE, secretKey(instanceKey), new GCMParameterSpec(TAG_BITS, nonce));
      cipher.updateAAD(HEADER);
      byte[] cipherText = cipher.doFinal(clearBytes);
      byte[] result = new byte[HEADER.length + NONCE_BYTES + cipherText.length];
      System.arraycopy(HEADER, 0, result, 0, HEADER.length);
      System.arraycopy(nonce, 0, result, HEADER.length, NONCE_BYTES);
      System.arraycopy(cipherText, 0, result, HEADER.length + NONCE_BYTES, cipherText.length);
      return result;
    } catch (GeneralSecurityException gse) {
      throw new RuntimeException("Cannot encrypt file", gse);
    }
  }

  /**
   * decrypt file contents from the file system, or from a grouper_file row in the original format (base64
   * decoded first).  A file with the header is only ever opened with GCM.  The original format is only read with an
   * instance key from before v7.11.0, since files written with a new key always have the header
   * @param encryptedBytes
   * @param instanceKey the decrypted instance key
   * @return the clear bytes
   */
  public static byte[] decrypt(byte[] encryptedBytes, String instanceKey) {
    SecretKey secretKey = secretKey(instanceKey);
    if (hasHeader(encryptedBytes)) {
      if (encryptedBytes.length < HEADER.length + NONCE_BYTES + TAG_BITS / 8) {
        throw new RuntimeException("Cannot decrypt file (it is cut off)");
      }
      try {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(TAG_BITS, encryptedBytes, HEADER.length, NONCE_BYTES));
        cipher.updateAAD(HEADER);
        return cipher.doFinal(encryptedBytes, HEADER.length + NONCE_BYTES, encryptedBytes.length - HEADER.length - NONCE_BYTES);
      } catch (GeneralSecurityException gse) {
        throw new RuntimeException("Cannot decrypt file (wrong key or the file was changed)", gse);
      }
    }
    if (secretKey.getEncoded().length == NEW_KEY_BYTES) {
      throw new RuntimeException("Cannot decrypt file (the file was changed: it does not start with the header)");
    }
    return decryptOriginal(encryptedBytes, secretKey);
  }

  /**
   * @param encryptedBytes
   * @return true if the bytes start with the header
   */
  private static boolean hasHeader(byte[] encryptedBytes) {
    if (encryptedBytes == null || encryptedBytes.length < HEADER.length) {
      return false;
    }
    return Arrays.equals(Arrays.copyOfRange(encryptedBytes, 0, HEADER.length), HEADER);
  }

  /**
   * decrypt the original format, which is only read
   * @param encryptedBytes
   * @param secretKey
   * @return the clear bytes
   */
  private static byte[] decryptOriginal(byte[] encryptedBytes, SecretKey secretKey) {
    try {
      // the original format, as written before v7.11.0
      Cipher cipher = Cipher.getInstance("AES");
      cipher.init(Cipher.DECRYPT_MODE, secretKey);
      return cipher.doFinal(encryptedBytes);
    } catch (GeneralSecurityException gse) {
      throw new RuntimeException("Cannot decrypt file (wrong key or the file was changed)", gse);
    }
  }

  /**
   * @return true if report and workflow files saved in grouper_file are encrypted, default false
   */
  public static boolean isDatabaseEncrypt() {
    return GrouperConfig.retrieveConfig().propertyValueBoolean(DATABASE_ENCRYPT_CONFIG, false);
  }

  /**
   * @param contents file contents
   * @param instanceKey the decrypted instance key, only needed if {@link #isDatabaseEncrypt()}
   * @return the value to save in grouper_file: plain text, or encrypted if configured
   */
  public static String databaseValue(String contents, String instanceKey) {
    if (!isDatabaseEncrypt()) {
      return DATABASE_PLAIN_PREFIX + StringUtils.defaultString(contents);
    }
    return DATABASE_ENCRYPTED_PREFIX + Base64.getEncoder().encodeToString(
        encrypt(StringUtils.defaultString(contents).getBytes(StandardCharsets.UTF_8), instanceKey));
  }

  /**
   * @param value from grouper_file
   * @return true if plain text
   */
  public static boolean isDatabaseValuePlain(String value) {
    return value != null && value.startsWith(DATABASE_PLAIN_PREFIX);
  }

  /**
   * @param value from grouper_file
   * @return true if in the original format, i.e. neither plain text nor encrypted by v7.11.0+
   */
  public static boolean isDatabaseValueOriginal(String value) {
    return value != null && !isDatabaseValuePlain(value) && !value.startsWith(DATABASE_ENCRYPTED_PREFIX);
  }

  /**
   * file contents from a grouper_file value: plain, encrypted, or in the original format
   * @param value from grouper_file
   * @param encryptedInstanceKey the instance key as saved (encrypted with morphString), not needed for
   * plain text
   * @return the file contents
   */
  public static String databaseValueToContents(String value, String encryptedInstanceKey) {
    if (value == null) {
      return null;
    }
    if (isDatabaseValuePlain(value)) {
      return value.substring(DATABASE_PLAIN_PREFIX.length());
    }
    if (StringUtils.isBlank(encryptedInstanceKey)) {
      throw new RuntimeException("File is encrypted but the instance has no key");
    }
    String instanceKey = Morph.decrypt(encryptedInstanceKey);
    if (value.startsWith(DATABASE_ENCRYPTED_PREFIX)) {
      byte[] encryptedBytes = Base64.getDecoder().decode(value.substring(DATABASE_ENCRYPTED_PREFIX.length()));
      if (!hasHeader(encryptedBytes)) {
        // never the original format
        throw new RuntimeException("Cannot decrypt file (the file was changed: it does not start with the header)");
      }
      return new String(decrypt(encryptedBytes, instanceKey), StandardCharsets.UTF_8);
    }
    // the original format was written with the platform charset, so read it the same way
    return new String(decrypt(Base64.getMimeDecoder().decode(value), instanceKey));
  }

  /**
   * @param amazonS3Uri of a saved file
   * @return the region of the bucket.  The AWS SDK leaves the region out of the URL only for us-east-1
   */
  public static String s3Region(AmazonS3URI amazonS3Uri) {
    return StringUtils.defaultIfBlank(amazonS3Uri.getRegion(), "us-east-1");
  }

  /**
   * The V2 client always creates a KMS client, though KMS is not used here.  Without its region that client looks for one
   * in the environment, and if there is none the S3 client is not created
   * @param region of the bucket, may be blank
   * @return the settings of the S3 encryption client
   */
  static CryptoConfigurationV2 cryptoConfiguration(String region) {
    CryptoConfigurationV2 cryptoConfiguration = new CryptoConfigurationV2().withCryptoMode(CryptoMode.AuthenticatedEncryption);
    if (!StringUtils.isBlank(region)) {
      cryptoConfiguration.withAwsKmsRegion(RegionUtils.getRegion(region));
    }
    return cryptoConfiguration;
  }

  /**
   * An S3 client which encrypts new objects with AES-GCM and the instance key, and reads objects written
   * before v7.11.0 too
   * @param instanceKey the decrypted instance key
   * @param credentialsProvider
   * @param region of the bucket.  If blank, the AWS SDK looks for one, e.g. in the AWS_REGION environment variable
   * @return the client
   */
  public static AmazonS3 s3EncryptionClient(String instanceKey, AWSCredentialsProvider credentialsProvider, String region) {
    EncryptionMaterials encryptionMaterials = new EncryptionMaterials(secretKey(instanceKey));
    return AmazonS3EncryptionClientV2Builder.standard()
        .withRegion(region)
        .withCredentials(credentialsProvider)
        .withCryptoConfiguration(cryptoConfiguration(region))
        .withEncryptionMaterialsProvider(new StaticEncryptionMaterialsProvider(encryptionMaterials))
        .build();
  }
}
