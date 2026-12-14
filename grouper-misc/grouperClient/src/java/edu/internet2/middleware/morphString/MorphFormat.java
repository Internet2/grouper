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

/**
 * The formats of a Morph encrypted value.  Each constant knows its shape and how to encrypt and decrypt with a
 * {@link MorphKey}.  Which key encrypts, and whether a key may still decrypt, is decided by {@link MorphKeys}.
 * <ul>
 *   <li>{@link #ORIGINAL}: the original format, no header.  Only key 1 (encrypt.key) reads and writes it.  It
 *   has a server variant and a grouperClient variant of the key (see {@link OriginalKeyVariant}).</li>
 *   <li>{@link #M2}: m2:&lt;keyNumber&gt;:&lt;base64&gt;, AES-256-GCM with a random nonce per value, an
 *   authenticated header and a key derived with PBKDF2.  Keys 2 and higher write it.</li>
 * </ul>
 * A future format would be a new constant written only by keys an admin adds after upgrading, never a change to
 * an existing constant.
 */
public enum MorphFormat {

  /**
   * the original format: Base64 with no header, key 1 only
   */
  ORIGINAL {

    /**
     * @see MorphFormat#prefix()
     */
    @Override
    public String prefix() {
      return "";
    }

    /**
     * shape only: strict Base64 of whole 16 byte blocks.  A short plain password can have this shape too
     * @see MorphFormat#matches(String)
     */
    @Override
    public boolean matches(String value) {
      return !MorphFormatM2.matches(value) && MorphFormatOriginal.matchesShape(value);
    }

    /**
     * @see MorphFormat#encrypt(MorphKey, String)
     */
    @Override
    String encrypt(MorphKey morphKey, String clearText) {
      return MorphFormatOriginal.encrypt(morphKey.originalFormatKey(), clearText);
    }

    /**
     * @see MorphFormat#decrypt(MorphKey, String)
     */
    @Override
    String decrypt(MorphKey morphKey, String cipherText) {
      return MorphFormatOriginal.decrypt(morphKey.originalFormatKey(), cipherText);
    }
  },

  /**
   * m2:&lt;keyNumber&gt;:&lt;base64&gt;, keys 2 and higher
   */
  M2 {

    /**
     * @see MorphFormat#prefix()
     */
    @Override
    public String prefix() {
      return MorphFormatM2.PREFIX;
    }

    /**
     * @see MorphFormat#matches(String)
     */
    @Override
    public boolean matches(String value) {
      return MorphFormatM2.matches(value);
    }

    /**
     * @see MorphFormat#encrypt(MorphKey, String)
     */
    @Override
    String encrypt(MorphKey morphKey, String clearText) {
      return MorphFormatM2.encrypt(morphKey.getNumber(), morphKey.m2Key(), clearText);
    }

    /**
     * @see MorphFormat#decrypt(MorphKey, String)
     */
    @Override
    String decrypt(MorphKey morphKey, String cipherText) {
      if (MorphFormatM2.keyNumber(cipherText) != morphKey.getNumber()) {
        throw new RuntimeException("The value is for key " + MorphFormatM2.keyNumber(cipherText)
            + ", not key " + morphKey.getNumber());
      }
      return MorphFormatM2.decrypt(morphKey.m2Key(), cipherText);
    }
  };

  /**
   * Which key the original format uses.  The same secret gives two different original format keys: server code
   * (Morph) adds "w" to the secret, grouperClient code used the bare secret unless
   * encrypt.encryptLikeServer=true in grouper.client.properties.  A value is decrypted with exactly the
   * variant its caller says, never by trying both: a wrong key sometimes "works" and returns garbage.  m2 has
   * no variants.
   */
  public static enum OriginalKeyVariant {

    /** values written by Grouper (UI, WS, daemon, GSH): {@link Morph#decrypt(String)} */
    SERVER,

    /** values written by grouperClient, e.g. GrouperClient --operation=encryptPassword: {@link Morph#decryptClientValue(String)} */
    CLIENT;
  }

  /**
   * @return the prefix of values in this format (empty for the original format)
   */
  public abstract String prefix();

  /**
   * @param value
   * @return true if the value has this format's shape
   */
  public abstract boolean matches(String value);

  /**
   * @param morphKey
   * @param clearText
   * @return the encrypted value
   */
  abstract String encrypt(MorphKey morphKey, String clearText);

  /**
   * @param morphKey
   * @param cipherText
   * @return the clear text
   */
  abstract String decrypt(MorphKey morphKey, String cipherText);

  /**
   * @param value
   * @return {@link #M2} for a whole m2 value, {@link #ORIGINAL} for strict Base64 of whole 16 byte blocks
   * (which might still be a plain password), otherwise null
   */
  public static MorphFormat forValue(String value) {
    if (M2.matches(value)) {
      return M2;
    }
    if (ORIGINAL.matches(value)) {
      return ORIGINAL;
    }
    return null;
  }

  /**
   * @param keyNumber
   * @return the format a key writes: key 1 the original format, keys 2 and higher m2
   */
  public static MorphFormat forKeyNumber(int keyNumber) {
    return keyNumber == 1 ? ORIGINAL : M2;
  }
}
