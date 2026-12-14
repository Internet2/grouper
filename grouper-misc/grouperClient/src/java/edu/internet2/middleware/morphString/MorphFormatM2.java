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

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * The m2 format: m2:&lt;keyNumber&gt;:&lt;base64 of nonce, ciphertext and tag&gt;
 * <ul>
 *   <li>AES-256-GCM with a random 12 byte nonce per value and a 128 bit authentication tag, so the same value
 *   encrypts differently each time and any change to a stored value is detected rather than decrypting to
 *   something else.</li>
 *   <li>The header (m2:&lt;keyNumber&gt;:) is authenticated too (GCM additional data), so the key number cannot
 *   be changed without detection.</li>
 *   <li>The AES key is derived from the configured secret with PBKDF2-HMAC-SHA256 and a fixed salt.</li>
 *   <li>Text is UTF-8 whatever the platform charset is.</li>
 * </ul>
 * This recipe is fixed.  Any change to it, even the iteration count, would make stored values unreadable, so a
 * change is a new format (m3) used by a new key, never an edit here.
 * <p>
 * Package private: callers use {@link Morph}.  This class only knows the recipe; which key to use and whether
 * a key is retired is decided by {@link MorphKeys}.
 */
final class MorphFormatM2 {

  /** every m2 value starts with this.  A colon is not in the Base64 alphabet, so an original format value never does */
  static final String PREFIX = "m2:";

  /**
   * a whole m2 value: prefix, key number, colon, strict Base64.  The key number has no leading zero, so each
   * value has exactly one header
   */
  private static final Pattern PATTERN = Pattern.compile("^m2:([1-9][0-9]{0,5}):([A-Za-z0-9+/]+={0,2})$");

  /** GCM nonce length, 96 bits as recommended for GCM */
  private static final int NONCE_BYTES = 12;

  /** GCM authentication tag length in bits */
  private static final int TAG_BITS = 128;

  /** PBKDF2-HMAC-SHA256 iterations.  Part of the m2 recipe, never change it */
  private static final int PBKDF2_ITERATIONS = 5000;

  /** derived key length in bits (AES-256) */
  private static final int KEY_BITS = 256;

  /**
   * PBKDF2 salt.  Fixed: each secret is its own key and the derived key is used for every value.  It keeps keys
   * derived here apart from any other use of the same secret
   */
  private static final byte[] PBKDF2_SALT = "edu.internet2.middleware.morphString.m2".getBytes(StandardCharsets.UTF_8);

  /** random source for nonces */
  private static final SecureRandom secureRandom = new SecureRandom();

  /**
   * no instances
   */
  private MorphFormatM2() {
  }

  /**
   * @param value
   * @return true if the value is a whole m2 value: the header, then strict Base64 long enough for a nonce and a
   * tag.  It might still not decrypt (unknown key, changed value)
   */
  static boolean matches(String value) {
    if (value == null || !value.startsWith(PREFIX)) {
      return false;
    }
    Matcher matcher = PATTERN.matcher(value);
    if (!matcher.matches()) {
      return false;
    }
    String base64 = matcher.group(2);
    if (base64.length() % 4 != 0) {
      return false;
    }
    // nonce and tag are at least 28 bytes, which is at least 40 Base64 characters
    return base64.length() >= 40;
  }

  /**
   * @param value a value which {@link #matches(String)}
   * @return the key number in the header
   */
  static int keyNumber(String value) {
    Matcher matcher = PATTERN.matcher(value);
    if (!matcher.matches()) {
      throw new RuntimeException("Not an m2 value");
    }
    return Integer.parseInt(matcher.group(1));
  }

  /**
   * derive the AES key for a secret.  Callers cache the result (see {@link MorphKey})
   * @param secret
   * @return the AES-256 key
   */
  static SecretKeySpec deriveKey(String secret) {
    PBEKeySpec pbeKeySpec = new PBEKeySpec(secret.toCharArray(), PBKDF2_SALT, PBKDF2_ITERATIONS, KEY_BITS);
    try {
      byte[] keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(pbeKeySpec).getEncoded();
      return new SecretKeySpec(keyBytes, "AES");
    } catch (Exception e) {
      throw new RuntimeException("Failed to derive the encryption key", e);
    } finally {
      pbeKeySpec.clearPassword();
    }
  }

  /**
   * @param keyNumber
   * @return the header for a key number, which is also the GCM additional data
   */
  private static String header(int keyNumber) {
    return PREFIX + keyNumber + ":";
  }

  /**
   * encrypt a value
   * @param keyNumber number of the key, goes in the header
   * @param key AES key derived from that key's secret
   * @param clearText
   * @return m2:keyNumber:base64(nonce | ciphertext | tag)
   */
  static String encrypt(int keyNumber, SecretKeySpec key, String clearText) {
    try {
      byte[] nonce = new byte[NONCE_BYTES];
      secureRandom.nextBytes(nonce);

      String header = header(keyNumber);

      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, nonce));
      cipher.updateAAD(header.getBytes(StandardCharsets.UTF_8));
      byte[] encrypted = cipher.doFinal(clearText.getBytes(StandardCharsets.UTF_8));

      byte[] output = new byte[nonce.length + encrypted.length];
      System.arraycopy(nonce, 0, output, 0, nonce.length);
      System.arraycopy(encrypted, 0, output, nonce.length, encrypted.length);

      return header + Base64.getEncoder().encodeToString(output);
    } catch (Exception e) {
      throw new RuntimeException("Failed to encrypt the value", e);
    }
  }

  /**
   * decrypt a value
   * @param key AES key derived from the secret of the key number in the header
   * @param cipherText a value which {@link #matches(String)}
   * @return the clear text
   * @throws MorphDecryptException if the tag does not match: the value was changed or cut off, or the key
   * with that number here is a different secret than the one which encrypted it
   */
  static String decrypt(SecretKeySpec key, String cipherText) {
    Matcher matcher = PATTERN.matcher(cipherText);
    if (!matcher.matches()) {
      throw new RuntimeException("Not an m2 value");
    }
    int keyNumber = Integer.parseInt(matcher.group(1));
    byte[] input = Base64.getDecoder().decode(matcher.group(2));
    if (input.length < NONCE_BYTES + (TAG_BITS / 8)) {
      throw new MorphDecryptException("The encrypted value is not complete");
    }
    try {
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, input, 0, NONCE_BYTES));
      cipher.updateAAD(header(keyNumber).getBytes(StandardCharsets.UTF_8));
      byte[] clearBytes = cipher.doFinal(input, NONCE_BYTES, input.length - NONCE_BYTES);
      return new String(clearBytes, StandardCharsets.UTF_8);
    } catch (AEADBadTagException e) {
      throw new MorphDecryptException("The encrypted value was changed or is not complete, or key " + keyNumber
          + " on this server is a different secret than the one which encrypted it", e);
    } catch (Exception e) {
      throw new RuntimeException("Failed to decrypt the value", e);
    }
  }

  /**
   * a value which is shaped right but does not decrypt
   */
  static class MorphDecryptException extends RuntimeException {

    /** */
    private static final long serialVersionUID = 1L;

    /**
     * @param message
     */
    MorphDecryptException(String message) {
      super(message);
    }

    /**
     * @param message
     * @param cause
     */
    MorphDecryptException(String message, Throwable cause) {
      super(message, cause);
    }
  }
}
