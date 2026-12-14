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
import java.security.NoSuchAlgorithmException;
import java.time.Instant;

import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.CipherOutputStream;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

import edu.internet2.middleware.grouperClient.util.GrouperClientUtils;


/**
 * Routes string encryption to {@link Morph}, which knows the formats ({@link MorphFormat}) and keys
 * ({@link MorphKeys}).  New code should call {@link Morph} directly.
 * <ul>
 *   <li>{@link #Crypto()}: strings go through {@link Morph#encrypt(String)} and {@link Morph#decrypt(String)}.</li>
 *   <li>{@link #Crypto(String)}: the grouperClient way, an explicit original format key (what
 *   GrouperClientUtils.encryptKey() returns).  Encrypting writes the original format with that key.  Decrypting
 *   reads m2 values with the numbered keys, and other values with that key.</li>
 * </ul>
 * The stream methods only read and write the original format and are deprecated (Grouper does not use them).
 */
public class Crypto {

  /** threadlocal provided for conveniency */
  private static final ThreadLocal<Crypto> threadLocalCrypto = new ThreadLocal<Crypto>();
  
  /**
   * @return a non-null crypto object from a ThreadLocal
   * @deprecated use {@link Morph}, Crypto objects no longer hold state worth keeping per thread
   */
  @Deprecated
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

  /** explicit original format key (grouperClient), or null to use {@link Morph} */
  private String originalFormatKey = null;

  /**
   * @return the original format cipher
   * @deprecated only for the original format stream methods
   */
  @Deprecated
  public Cipher createDefaultCipher() {
    return MorphFormatOriginal.cipher();
  }
  
  /** crypto object which uses {@link Morph} and the numbered keys */
  public Crypto() {
  }
  
  /**
   * grouperClient crypto object with an explicit original format key
   * @param theKey the original format key, e.g. GrouperClientUtils.encryptKey()
   */
  public Crypto(String theKey) {
    if (GrouperClientUtils.isBlank(theKey)) {
      throw new NullPointerException("Must supply a non blank encrypt.key");
    }
    this.originalFormatKey = theKey;
  }

  /**
   * Encrypt the string
   * @param clearText
   * @return the encrypted String
   */
  public String encrypt(String clearText) {
    if (this.originalFormatKey == null) {
      return Morph.encryptValue(clearText);
    }
    return MorphFormatOriginal.encrypt(this.originalFormatKey, clearText);
  } 

  /**
   * Decrypt the string
   * @param cipherText
   * @return the decrypted string
   */
  public String decrypt(String cipherText) {
    if (this.originalFormatKey == null || (cipherText != null && cipherText.startsWith(MorphFormatM2.PREFIX))) {
      return Morph.decrypt(cipherText);
    }
    return MorphFormatOriginal.decrypt(this.originalFormatKey, cipherText);
  }

  /**
   * @param encrypt
   * @return an original format cipher with this object's key, or key 1 (server variant)
   */
  private Cipher streamCipher(boolean encrypt) {
    String theKey = this.originalFormatKey;
    if (theKey == null) {
      MorphKeys morphKeys = MorphKeys.retrieve();
      MorphKey key1 = morphKeys.key(1);
      if (key1 == null || morphKeys.isOriginalFormatRetired(Instant.now())) {
        throw new RuntimeException("The stream methods use the original format, which needs key 1 (encrypt.key), "
            + "and it is not configured or is retired");
      }
      theKey = key1.originalFormatKey();
    }
    return MorphFormatOriginal.initCipher(theKey, encrypt);
  }
 
  /**
   * Get the encrypted input stream (original format)
   * @param in
   * @return the encrypted input stream
   * @deprecated original format only, no Grouper callers
   */
  @Deprecated
  public InputStream encrypt(InputStream in) {
    return new CipherInputStream(in, this.streamCipher(true));
  }
  
  /**
   * the decrypted input stream (original format)
   * @param in
   * @return the decrypted input stream
   * @deprecated original format only, no Grouper callers
   */
  @Deprecated
  public InputStream decrypt(InputStream in) {
    return new CipherInputStream(in, this.streamCipher(false));
  }
  
  /**
   * the encrypted output stream (original format)
   * @param out
   * @return the encrypted output stream
   * @deprecated original format only, no Grouper callers
   */
  @Deprecated
  public OutputStream encrypt(OutputStream out) {
    return new CipherOutputStream(out, this.streamCipher(true));
  }
  
  /**
   * the decrypted output stream (original format)
   * @param out
   * @return the decrypted output stream
   * @deprecated original format only, no Grouper callers
   */
  @Deprecated
  public OutputStream decrypt(OutputStream out) {
    return new CipherOutputStream(out, this.streamCipher(false));
  }
}
