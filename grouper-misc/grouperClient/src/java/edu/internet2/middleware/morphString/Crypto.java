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
package edu.internet2.middleware.morphString;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.CipherOutputStream;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

import edu.internet2.middleware.grouperClient.util.GrouperClientUtils;
import org.apache.commons.codec.binary.Base64;


/**
 * The purpose of this class is to provide encryption 
 * and decryption using standard Java libraries, for potentially 
 * large amounts of data.
 * <p>
 * Strings are written in one of two formats, picked by encrypt.writeVersion in
 * morphString.properties.  Both formats are always read.
 * <ul>
 *   <li>Format 1 (the original): AES in ECB mode, the key is the secret padded with "x" to 16
 *   or 32 characters.  The same value always encrypts the same way and changes are not detected.</li>
 *   <li>Format 2: m2:&lt;keyId&gt;:&lt;base64 of nonce, ciphertext and tag&gt;.  AES-256-GCM with a
 *   random nonce per value, so the same value encrypts differently each time and any change is
 *   detected.  The key is derived from the secret with PBKDF2, and the key id says which secret
 *   encrypted the value, so the secret can be changed while values from the previous secret are still
 *   read (see encrypt.previousKey.N).  Text is UTF-8 regardless of the platform charset.</li>
 * </ul>
 * <p>
 * This class works in one of two ways, (1) in memory using Strings, or (2) via 
 * I/O streams (preferred for large amounts of data).  The streams are format 1 only.
 * <p>
 * Crypo objects, or more specifically the default ciphers they create, are not 
 * threadsafe and are not computationally cheap, so a threadlocal factory 
 * method is provided for convenience.  This is the preferred means of usage,
 * but feel free to create these objects however you please.
 * <p>
 * Note that you can encrypt BLOB fields by specifying encryption in the 
 * configurator (Crypto is the default encryption mechanism for that).
 * <p> 
 */
public class Crypto {
  /** threadlocal provided for conveniency */
  private static final ThreadLocal<Crypto> threadLocalCrypto = new ThreadLocal<Crypto>();
  
  /** @return a non-null thread-safe crypto object from a ThreadLocal */
  public static Crypto getThreadLocalCrypto() {
    Crypto crypto = threadLocalCrypto.get();
    if (crypto == null) {
      crypto = new Crypto();
      threadLocalCrypto.set(crypto);
    }
    return crypto;
  }
  
  /**
   * Generate a key.
   * @param cipherName the name of the cipher, if null will default to "AES"
   * @param keybits the number of bits in the key, if null will default to 128
   * @return the bytes comprising the key
   */
  public static byte[] generateKeyBytes(String cipherName, Integer keybits) {
    KeyGenerator keyGenerator = null;
    cipherName = cipherName == null ? "AES" : cipherName;
    try {
      keyGenerator = KeyGenerator.getInstance(cipherName);
    } catch (NoSuchAlgorithmException e) {
      throw new RuntimeException("Failed to create KeyGenerator for cipherName="+cipherName, e);
    }
    keyGenerator.init(keybits == null ? 128 : keybits); // 192 and 256 bits may not be available
    
    // Generate the secret key specs.
    SecretKey secretKey = keyGenerator.generateKey();
    byte[] keyBytes = secretKey.getEncoded();
    
    return keyBytes;    
  }

  /**
   * format 2 values start with this, e.g. m2:1a2b3c4d:base64.  A colon is not in the Base64 alphabet,
   * so a format 1 value can never start with it
   */
  public static final String FORMAT_2_PREFIX = "m2:";

  /**
   * a whole format 2 value: prefix, 8 hex character key id, colon, strict Base64
   */
  private static final Pattern FORMAT_2_PATTERN = Pattern.compile("^m2:([0-9a-f]{8}):([A-Za-z0-9+/]+={0,2})$");

  /** GCM nonce length, 96 bits as recommended for GCM */
  private static final int FORMAT_2_NONCE_BYTES = 12;

  /** GCM authentication tag length */
  private static final int FORMAT_2_TAG_BITS = 128;

  /**
   * PBKDF2-HMAC-SHA256 iterations (the OWASP recommendation).  Part of format 2: changing it would
   * make existing format 2 values unreadable, so a change needs a new format
   */
  private static final int FORMAT_2_PBKDF2_ITERATIONS = 600000;

  /**
   * PBKDF2 salt.  Fixed, since there is one secret per installation and the derived key is reused for
   * every value.  It keeps keys derived here separate from any other use of the same secret
   */
  private static final byte[] FORMAT_2_PBKDF2_SALT = "edu.internet2.middleware.morphString.format2".getBytes(StandardCharsets.UTF_8);

  /** random source for nonces */
  private static final SecureRandom secureRandom = new SecureRandom();

  /**
   * format 2 keys by SHA-256 of the secret.  The derivation is slow on purpose and Crypto objects are
   * per thread, so derive once per secret per JVM
   */
  private static final Map<String, Format2Key> format2KeyCache = Collections.synchronizedMap(new HashMap<String, Format2Key>());

  /**
   * a format 2 key and its id
   */
  private static class Format2Key {

    /** AES-256 key derived from the secret */
    private final SecretKeySpec key;

    /** 8 hex characters which identify the key (not secret, does not help find the key) */
    private final String keyId;

    /**
     * @param key1
     * @param keyId1
     */
    private Format2Key(SecretKeySpec key1, String keyId1) {
      this.key = key1;
      this.keyId = keyId1;
    }
  }

  /** SecretKeySpec */
  private SecretKeySpec key;
  
  /** lazily constructed cipher */
  private Cipher cipher = null;

  /** the secret, format 2 keys are derived from it when first needed */
  private String secret;

  /** secrets which are only used to decrypt, so values from before a key change are still read */
  private List<String> previousSecrets = new ArrayList<String>();

  /** format to write (1 or 2), or null to use encrypt.writeVersion in morphString.properties */
  private Integer writeVersion = null;
    
  /**
   * Create the default cipher
   * @return the default cipher
   */
  public Cipher createDefaultCipher() {
    try {
      return Cipher.getInstance("AES");
    } catch(Exception x) {
      throw new RuntimeException("Failed to create the default cipher!", x);
    }
  }
  
  /** Default crypto object */
  public Crypto() {
    this(Morph.key(), Morph.previousKeys());
  }
  
  /** Default crypto object 
   * @param theKey used to encrypt/decrypt 
   */
  public Crypto(String theKey) {
    super();
    init(theKey);
  }

  /**
   * crypto object which can also decrypt values written with previous secrets
   * @param theKey used to encrypt/decrypt
   * @param thePreviousKeys only used to decrypt, may be null
   */
  public Crypto(String theKey, List<String> thePreviousKeys) {
    this(theKey);
    if (thePreviousKeys != null) {
      for (String previousKey : thePreviousKeys) {
        if (!GrouperClientUtils.isBlank(previousKey)) {
          this.previousSecrets.add(previousKey);
        }
      }
    }
  }

  /**
   * set the format to write, overriding encrypt.writeVersion in morphString.properties
   * @param theWriteVersion 1 or 2, or null to use the config
   * @return this for chaining
   */
  public Crypto assignWriteVersion(Integer theWriteVersion) {
    this.writeVersion = theWriteVersion;
    return this;
  }
  
  /** only warn once */
  private static boolean warned = false;
  
  /** initialize the key and cipher 
   * @param secret
   */
  protected void init(String secret) {
    
    if (GrouperClientUtils.isBlank(secret)) {
      throw new NullPointerException("Must supply a non blank encrypt.key");
    }
    if (!warned && secret.length() < 8) {
      //note we dont have a logger
      System.out.println("morphString warning: secret.key in morphString.properties should be at least 8 chars");
      warned = true;
    }
    this.secret = secret;
    this.key = format1Key(secret);
    this.cipher = this.createDefaultCipher();
  }

  /**
   * the format 1 key.  Do not change this, existing format 1 values depend on it
   * @param secret
   * @return the key
   */
  private static SecretKeySpec format1Key(String secret) {
    StringBuilder secretBuilder = new StringBuilder(secret);
    //secret must be length 16 or 32.  pad if not
    while (secretBuilder.length() < 16) {
      secretBuilder.append("x");
    }
    if (secretBuilder.length() > 16) {
      while (secretBuilder.length() < 32) {
        secretBuilder.append("x");
      }
    }
    if (secretBuilder.length() > 32) {
      secretBuilder.delete(32, secretBuilder.length());
    }
    return new SecretKeySpec(secretBuilder.toString().getBytes(), "AES");
  }

  /**
   * @param in
   * @return true if the value looks like a whole format 2 value (it might still not decrypt)
   */
  public static boolean isFormat2(String in) {
    return in != null && FORMAT_2_PATTERN.matcher(in).matches();
  }

  /**
   * @return the format to write, 1 or 2
   */
  private int writeVersion() {
    int theWriteVersion = this.writeVersion != null ? this.writeVersion : Morph.writeVersion();
    if (theWriteVersion != 1 && theWriteVersion != 2) {
      throw new RuntimeException(Morph.WRITE_VERSION + " in morphString.properties must be 1 or 2, not " + theWriteVersion);
    }
    return theWriteVersion;
  }
  
  /**
   * Encrypt the string
   * @param clearText
   * @return the encrypted String
   */
  public String encrypt(String clearText) {
    if (this.writeVersion() == 2) {
      return this.encryptFormat2(clearText);
    }
    byte[] input = clearText.getBytes();
    try {
      this.initCipher(true);
      byte[] output = this.cipher.doFinal(input);
      byte[] encoded = Base64.encodeBase64(output);      
      return new String(encoded);
    } catch(Exception x) {
      throw new RuntimeException("Failed to encrypt string", x);
    }
  } 

  /**
   * encrypt in format 2
   * @param clearText
   * @return m2:keyId:base64(nonce, ciphertext and tag)
   */
  private String encryptFormat2(String clearText) {
    try {
      Format2Key format2Key = format2Key(this.secret);

      byte[] nonce = new byte[FORMAT_2_NONCE_BYTES];
      secureRandom.nextBytes(nonce);

      String header = FORMAT_2_PREFIX + format2Key.keyId + ":";

      Cipher gcmCipher = Cipher.getInstance("AES/GCM/NoPadding");
      gcmCipher.init(Cipher.ENCRYPT_MODE, format2Key.key, new GCMParameterSpec(FORMAT_2_TAG_BITS, nonce));
      // the header is authenticated too, so the key id cannot be changed without detection
      gcmCipher.updateAAD(header.getBytes(StandardCharsets.UTF_8));
      byte[] encrypted = gcmCipher.doFinal(clearText.getBytes(StandardCharsets.UTF_8));

      byte[] output = new byte[nonce.length + encrypted.length];
      System.arraycopy(nonce, 0, output, 0, nonce.length);
      System.arraycopy(encrypted, 0, output, nonce.length, encrypted.length);

      return header + new String(Base64.encodeBase64(output), StandardCharsets.US_ASCII);
    } catch(Exception x) {
      throw new RuntimeException("Failed to encrypt string", x);
    }
  }
   
  /**
   * Decrypt the string
   * @param cipherText
   * @return the decrypted string
   */
  public String decrypt(String cipherText) {
    if (cipherText != null && cipherText.startsWith(FORMAT_2_PREFIX)) {
      return this.decryptFormat2(cipherText);
    }
    try {
      return this.decryptFormat1(this.key, cipherText);
    } catch (RuntimeException re) {
      // a value from before the secret was changed.  Format 1 has no key id, so try each previous secret
      for (String previousSecret : this.previousSecrets) {
        try {
          return this.decryptFormat1(format1Key(previousSecret), cipherText);
        } catch (RuntimeException re2) {
          // not this one
        }
      }
      throw re;
    }
  }

  /**
   * decrypt a format 1 value
   * @param theKey
   * @param cipherText
   * @return the decrypted string
   */
  private String decryptFormat1(SecretKeySpec theKey, String cipherText) {
    try {
        byte[] cipherBytes = cipherText.getBytes();
        byte[] decodedBytes = Base64.decodeBase64(cipherBytes);
        if (decodedBytes == null || decodedBytes.length == 0) {
          throw new RuntimeException("Base64 decode returned empty bytes, input is not valid ciphertext");
        }
        this.cipher.init(Cipher.DECRYPT_MODE, theKey);
        byte[] clearBytes = this.cipher.doFinal(decodedBytes);
        return new String(clearBytes);
    } catch(Exception x) {
      throw new RuntimeException("Failed to decrypt the cipherText", x);
    }
  }

  /**
   * decrypt a format 2 value
   * @param cipherText
   * @return the decrypted string
   */
  private String decryptFormat2(String cipherText) {

    Matcher matcher = FORMAT_2_PATTERN.matcher(cipherText);
    if (!matcher.matches()) {
      throw new RuntimeException("Failed to decrypt the cipherText, it starts with " + FORMAT_2_PREFIX
          + " but is not a complete format 2 value");
    }
    String keyId = matcher.group(1);

    Format2Key format2Key = this.findFormat2Key(keyId);
    if (format2Key == null) {
      throw new RuntimeException("Failed to decrypt the cipherText, it was encrypted with key id " + keyId
          + " which is not encrypt.key (key id " + format2Key(this.secret).keyId
          + ") or one of the encrypt.previousKey.N settings in morphString.properties");
    }

    try {
      byte[] input = Base64.decodeBase64(matcher.group(2));
      if (input.length < FORMAT_2_NONCE_BYTES + (FORMAT_2_TAG_BITS / 8)) {
        throw new RuntimeException("Value is too short");
      }

      Cipher gcmCipher = Cipher.getInstance("AES/GCM/NoPadding");
      gcmCipher.init(Cipher.DECRYPT_MODE, format2Key.key, new GCMParameterSpec(FORMAT_2_TAG_BITS, input, 0, FORMAT_2_NONCE_BYTES));
      gcmCipher.updateAAD((FORMAT_2_PREFIX + keyId + ":").getBytes(StandardCharsets.UTF_8));
      byte[] clearBytes = gcmCipher.doFinal(input, FORMAT_2_NONCE_BYTES, input.length - FORMAT_2_NONCE_BYTES);
      return new String(clearBytes, StandardCharsets.UTF_8);
    } catch(Exception x) {
      throw new RuntimeException("Failed to decrypt the cipherText, it was changed or is not complete", x);
    }
  }

  /**
   * @param keyId
   * @return the current or previous format 2 key with this id, or null if none
   */
  private Format2Key findFormat2Key(String keyId) {
    Format2Key format2Key = format2Key(this.secret);
    if (format2Key.keyId.equals(keyId)) {
      return format2Key;
    }
    for (String previousSecret : this.previousSecrets) {
      format2Key = format2Key(previousSecret);
      if (format2Key.keyId.equals(keyId)) {
        return format2Key;
      }
    }
    return null;
  }

  /**
   * @param theSecret
   * @return the format 2 key for the secret, from the cache or derived
   */
  private static Format2Key format2Key(String theSecret) {
    String cacheKey = hex(sha256(theSecret.getBytes(StandardCharsets.UTF_8)));
    Format2Key format2Key = format2KeyCache.get(cacheKey);
    if (format2Key == null) {
      format2Key = deriveFormat2Key(theSecret);
      format2KeyCache.put(cacheKey, format2Key);
    }
    return format2Key;
  }

  /**
   * derive the format 2 key from the secret with PBKDF2, so guessing the secret from an encrypted value
   * is slow even if the secret is short
   * @param theSecret
   * @return the key and its id
   */
  private static Format2Key deriveFormat2Key(String theSecret) {
    PBEKeySpec pbeKeySpec = new PBEKeySpec(theSecret.toCharArray(), FORMAT_2_PBKDF2_SALT, FORMAT_2_PBKDF2_ITERATIONS, 256);
    try {
      byte[] keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(pbeKeySpec).getEncoded();

      // the key id is a hash of the key with a label, so it says which key was used without revealing it
      byte[] label = "morphString format 2 key id".getBytes(StandardCharsets.UTF_8);
      byte[] labelAndKey = new byte[label.length + keyBytes.length];
      System.arraycopy(label, 0, labelAndKey, 0, label.length);
      System.arraycopy(keyBytes, 0, labelAndKey, label.length, keyBytes.length);
      String keyId = hex(sha256(labelAndKey)).substring(0, 8);

      return new Format2Key(new SecretKeySpec(keyBytes, "AES"), keyId);
    } catch (Exception x) {
      throw new RuntimeException("Failed to derive the encryption key", x);
    } finally {
      pbeKeySpec.clearPassword();
    }
  }

  /**
   * @param input
   * @return SHA-256 of the input
   */
  private static byte[] sha256(byte[] input) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(input);
    } catch (NoSuchAlgorithmException e) {
      throw new RuntimeException(e);
    }
  }

  /**
   * @param bytes
   * @return lower case hex
   */
  private static String hex(byte[] bytes) {
    StringBuilder result = new StringBuilder();
    for (byte b : bytes) {
      result.append(String.format("%02x", b));
    }
    return result.toString();
  }
  
  /**
   * Initialize the cipher for encryption or decryption
   * @param encrypt true to encrypt, false to decrypt
   */
  private void initCipher(boolean encrypt) {
    try {
      if ( encrypt ) {
        this.cipher.init(Cipher.ENCRYPT_MODE, this.key);
      } else {
        this.cipher.init(Cipher.DECRYPT_MODE, this.key);
      }
    } catch(Exception x) {
      throw new RuntimeException("Failed to init cipher for "+(encrypt ? "encrypt" : "decrypt"), x);
    }
  }
 
  /**
   * Get the encrypted input stream
   * @param in
   * @return the encrypted input stream
   */
  public InputStream encrypt(InputStream in) {
    this.initCipher(true);
    return new CipherInputStream(in, this.cipher);
  }
  
  /**
   * the decrypted input stream
   * @param in
   * @return the decrypted input stream
   */
  public InputStream decrypt(InputStream in) {
    this.initCipher(false);
    return new CipherInputStream(in, this.cipher);
  }
  
  /**
   * the encrypted output stream
   * @param out
   * @return the encrypted output stream
   */
  public OutputStream encrypt(OutputStream out) {
    this.initCipher(true);
    return new CipherOutputStream(out, this.cipher);
  }
  
  /**
   * the decrypted output stream
   * @param out
   * @return the decrypted output stream
   */
  public OutputStream decrypt(OutputStream out) {
    this.initCipher(false);
    return new CipherOutputStream(out, this.cipher);
  }
}
