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
package edu.internet2.middleware.morphString;

import java.util.regex.Pattern;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

import org.apache.commons.codec.binary.Base64;

/**
 * The original Morph format: Base64 with no header.  Only key 1 (encrypt.key) reads it, and it is written only
 * while key 1 is the encrypting key, i.e. until a key 2 or higher is configured.  Values in it are moved to m2
 * by re-saving them (the conversion daemon does this for the database).
 * <p>
 * Nothing in this class may change: existing values depend on every detail of it, including the platform
 * charset of the original code.
 * <p>
 * Package private: callers use {@link Morph}.
 */
final class MorphFormatOriginal {

  /** strict Base64 with optional padding, the only characters an original format value has */
  private static final Pattern BASE64_PATTERN = Pattern.compile("^[A-Za-z0-9+/]+={0,2}$");

  /**
   * no instances
   */
  private MorphFormatOriginal() {
  }

  /**
   * Shape test only: strict Base64 whose decoded length is a whole number of 16 byte blocks.  Free text such as
   * a SQL query (spaces, commas, parentheses) never matches.  A short plain password can match by chance, so
   * this alone does not prove a value is encrypted.
   * @param value
   * @return true if the value could be an original format value
   */
  static boolean matchesShape(String value) {
    if (value == null || value.length() == 0 || value.length() % 4 != 0) {
      return false;
    }
    if (!BASE64_PATTERN.matcher(value).matches()) {
      return false;
    }
    int padding = value.endsWith("==") ? 2 : (value.endsWith("=") ? 1 : 0);
    int decodedLength = (value.length() / 4) * 3 - padding;
    return decodedLength >= 16 && decodedLength % 16 == 0;
  }

  /**
   * the AES key for an original format key string.  Do not change, existing values depend on it
   * @param originalFormatKey the secret with any suffix the caller's variant adds (see {@link MorphKey#originalFormatKey()})
   * @return the key
   */
  private static SecretKeySpec key(String originalFormatKey) {
    StringBuilder keyBuilder = new StringBuilder(originalFormatKey);
    // must be length 16 or 32
    while (keyBuilder.length() < 16) {
      keyBuilder.append("x");
    }
    if (keyBuilder.length() > 16) {
      while (keyBuilder.length() < 32) {
        keyBuilder.append("x");
      }
    }
    if (keyBuilder.length() > 32) {
      keyBuilder.delete(32, keyBuilder.length());
    }
    return new SecretKeySpec(keyBuilder.toString().getBytes(), "AES");
  }

  /**
   * @return the original format cipher
   */
  static Cipher cipher() {
    try {
      return Cipher.getInstance("AES");
    } catch (Exception e) {
      throw new RuntimeException("Failed to create the cipher", e);
    }
  }

  /**
   * @param originalFormatKey
   * @param encrypt true for encrypt mode
   * @return an initialized original format cipher (for the deprecated stream methods in {@link Crypto})
   */
  static Cipher initCipher(String originalFormatKey, boolean encrypt) {
    Cipher cipher = cipher();
    try {
      cipher.init(encrypt ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE, key(originalFormatKey));
    } catch (Exception e) {
      throw new RuntimeException("Failed to init cipher for " + (encrypt ? "encrypt" : "decrypt"), e);
    }
    return cipher;
  }

  /**
   * encrypt in the original format.  Only while key 1 is the encrypting key, or for the deprecated
   * grouperClient {@link Crypto#Crypto(String)} path
   * @param originalFormatKey
   * @param clearText
   * @return the encrypted value
   */
  static String encrypt(String originalFormatKey, String clearText) {
    try {
      Cipher cipher = initCipher(originalFormatKey, true);
      byte[] output = cipher.doFinal(clearText.getBytes());
      return new String(Base64.encodeBase64(output));
    } catch (RuntimeException re) {
      throw re;
    } catch (Exception e) {
      throw new RuntimeException("Failed to encrypt the value", e);
    }
  }

  /**
   * decrypt an original format value
   * @param originalFormatKey
   * @param cipherText
   * @return the clear text
   */
  static String decrypt(String originalFormatKey, String cipherText) {
    try {
      byte[] decodedBytes = Base64.decodeBase64(cipherText.getBytes());
      if (decodedBytes == null || decodedBytes.length == 0) {
        throw new RuntimeException("Base64 decode returned empty bytes, input is not valid ciphertext");
      }
      Cipher cipher = initCipher(originalFormatKey, false);
      byte[] clearBytes = cipher.doFinal(decodedBytes);
      return new String(clearBytes);
    } catch (Exception e) {
      throw new RuntimeException("Failed to decrypt the cipherText", e);
    }
  }
}
