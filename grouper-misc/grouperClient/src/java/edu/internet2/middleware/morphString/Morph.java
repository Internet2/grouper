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
 * $Id: Morph.java,v 1.3 2008-10-29 05:32:23 mchyzer Exp $
 *
 * Copyright University of Pennsylvania 2004
 */
package edu.internet2.middleware.morphString;

import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import edu.internet2.middleware.grouperClient.util.GrouperClientUtils;
import edu.internet2.middleware.morphString.MorphFormat.OriginalKeyVariant;

/**
 * Encrypts and decrypts passwords and secrets which Grouper stores (config values, the_password, OAuth client
 * secrets, etc).
 * <p>
 * New values are written with the encrypting key from {@link MorphKeys}: m2 once a key 2 or higher has started,
 * the original format while key 1 (encrypt.key) is the only key.  Decrypting reads m2 with any configured key
 * which is not retired, and the original format with key 1 until it retires.  Once key 1 is retired, or on a
 * site which never had it, the rule is simple: an m2 value is encrypted and anything else is plain text.
 * <p>
 * The original format has two variants of key 1: {@link #decrypt(String)} is for values Grouper wrote and
 * {@link #decryptClientValue(String)} for values grouperClient wrote (see {@link OriginalKeyVariant}).
 * <p>
 * When a value is read in the original format, or under a retired or unknown key, or an m2 value does not
 * decrypt, this logs where (the whereUsed of the caller, if given, and a short stack), once per caller and key
 * per JVM.  Values are never logged.
 * @author Chris Hyzer
 */
public class Morph {

  /** logger */
  private static final Log LOG = LogFactory.getLog(Morph.class);

  /**
   * morphString.properties key of key 1
   */
  public static final String ENCRYPT_KEY = MorphKeys.KEY_1_CONFIG;

  /** most log messages remembered, so a caller in a loop does not flood the log or grow memory */
  private static final int LOGGED_ONCE_MAX = 10000;

  /** stacks built for each kind, key and whereUsed, at most this many */
  private static final int STACK_LOOKUPS_MAX = 200;

  /** how many stacks were built for each kind, key and whereUsed */
  private static final Map<String, Integer> stackLookups = new HashMap<String, Integer>();

  /** messages already logged, by kind, key, whereUsed and stack */
  private static final Set<String> loggedOnce = Collections.synchronizedSet(new HashSet<String>());

  /**
   * Encrypt with the encrypting key (see {@link MorphKeys#encryptingKey()}).  The input is trimmed
   * @param in
   * @return the encrypted value: m2:N:... once a key 2+ has started, otherwise the original format
   */
  public static String encrypt(String in) {
    in = GrouperClientUtils.trimToEmpty(in);
    return encryptValue(in);
  }

  /**
   * Encrypt with a given key rather than the encrypting key, e.g. the key check rows which prove every server
   * has the same secret for a key number.  The key must be configured and not retired; it may be before its
   * start timestamp.  Key 1 writes the original format, keys 2+ m2.  The input is not trimmed
   * @param clearText
   * @param keyNumber
   * @return the encrypted value
   */
  public static String encryptWithKey(String clearText, int keyNumber) {
    MorphKey morphKey = MorphKeys.retrieve().key(keyNumber);
    if (morphKey == null) {
      throw new RuntimeException("morphString key " + keyNumber + " is not configured");
    }
    if (morphKey.isRetired(Instant.now())) {
      throw new RuntimeException("morphString key " + keyNumber + " is retired");
    }
    return morphKey.getFormat().encrypt(morphKey, clearText);
  }

  /**
   * Decrypt a value written by {@link #encryptWithKey(String, int)}, with that key only and without logging the
   * read, e.g. the key check rows.  An m2 value must name that key number in its header
   * @param cipherText
   * @param keyNumber
   * @return the clear text
   * @throws RuntimeException if the key is not configured or is retired, the value is not in the key's format, or it does not
   * decrypt (e.g. a different secret)
   */
  public static String decryptWithKey(String cipherText, int keyNumber) {
    MorphKey morphKey = MorphKeys.retrieve().key(keyNumber);
    if (morphKey == null) {
      throw new RuntimeException("morphString key " + keyNumber + " is not configured");
    }
    if (morphKey.isRetired(Instant.now())) {
      throw new RuntimeException("morphString key " + keyNumber + " is retired");
    }
    String trimmed = GrouperClientUtils.trimToEmpty(cipherText);
    MorphFormat morphFormat = morphKey.getFormat();
    if (!morphFormat.matches(trimmed)
        || (morphFormat == MorphFormat.M2 && MorphFormatM2.keyNumber(trimmed) != keyNumber)) {
      throw new RuntimeException("Value is not in the format of morphString key " + keyNumber);
    }
    return morphFormat.decrypt(morphKey, trimmed);
  }

  /**
   * encrypt without trimming
   * @param clearText
   * @return the encrypted value
   */
  static String encryptValue(String clearText) {
    MorphKeys morphKeys = MorphKeys.retrieve();
    Instant now = Instant.now();
    MorphKey encryptingKey = morphKeys.encryptingKey(now);
    if (encryptingKey == null) {
      MorphKey firstKey = morphKeys.keys().get(0);
      throw new RuntimeException("No morphString key encrypts yet: " + firstKey + " starts encrypting at "
          + MorphKeys.formatTimestamp(firstKey.getEncryptStartTimestamp()));
    }
    return encryptingKey.getFormat().encrypt(encryptingKey, clearText);
  }

  /**
   * Decrypt a value Grouper wrote.  The input is trimmed.  An m2 value must decrypt; a value in the original
   * format must decrypt while key 1 is in use; after key 1 is retired (or when it was never configured)
   * anything not in m2 is returned as is
   * @param in
   * @return the clear text
   */
  public static String decrypt(String in) {
    return decrypt(in, null);
  }

  /**
   * Decrypt a value Grouper wrote, see {@link #decrypt(String)}
   * @param in
   * @param whereUsed where the value comes from, for log messages, e.g. "grouper-loader.properties
   * ldap.personLdap.pass (database)".  May be null
   * @return the clear text
   */
  public static String decrypt(String in, String whereUsed) {
    return decryptHelper(GrouperClientUtils.trim(in), whereUsed, OriginalKeyVariant.SERVER);
  }

  /**
   * Decrypt a value grouperClient wrote (e.g. GrouperClient --operation=encryptPassword), whose original format
   * uses the grouperClient variant of key 1.  Same rules as {@link #decrypt(String)}; m2 values are the same
   * @param in
   * @return the clear text
   */
  public static String decryptClientValue(String in) {
    return decryptClientValue(in, null);
  }

  /**
   * see {@link #decryptClientValue(String)}
   * @param in
   * @param whereUsed where the value comes from, for log messages.  May be null
   * @return the clear text
   */
  public static String decryptClientValue(String in, String whereUsed) {
    return decryptHelper(GrouperClientUtils.trim(in), whereUsed, OriginalKeyVariant.CLIENT);
  }

  /**
   * @param in already trimmed
   * @param whereUsed
   * @param originalKeyVariant which key 1 variant an original format value uses
   * @return the clear text
   */
  private static String decryptHelper(String in, String whereUsed, OriginalKeyVariant originalKeyVariant) {
    try {
      if (in != null && in.startsWith(MorphFormatM2.PREFIX)) {
        if (!MorphFormatM2.matches(in)) {
          throw new RuntimeException("The value starts with " + MorphFormatM2.PREFIX + " but is not a complete value");
        }
        return decryptM2(in, whereUsed);
      }
      MorphKey originalFormatKey = originalFormatKey(originalKeyVariant);
      if (originalFormatKey == null) {
        // the original format is retired or there never was a key 1: it is plain text
        return in;
      }
      String result = MorphFormat.ORIGINAL.decrypt(originalFormatKey, in);
      logOriginalFormatRead(whereUsed, originalKeyVariant);
      return result;
    } catch (RuntimeException re) {
      throw new RuntimeException("Problem decrypting string"
          + (GrouperClientUtils.isBlank(whereUsed) ? "" : " (" + whereUsed + ")") + ": " + re.getMessage(), re);
    }
  }

  /**
   * decrypt an m2 value, or throw with a clear reason
   * @param in a value which matches the m2 shape
   * @param whereUsed
   * @return the clear text
   */
  private static String decryptM2(String in, String whereUsed) {
    MorphKeys morphKeys = MorphKeys.retrieve();
    int keyNumber = MorphFormatM2.keyNumber(in);
    MorphKey morphKey = morphKeys.key(keyNumber);
    Instant now = Instant.now();
    if (morphKey == null) {
      String message = "The value was encrypted with key " + keyNumber + ", which is not configured on this server"
          + " (configured: " + morphKeys.keys() + ").  "
          + (keyNumber < morphKeys.highestKeyNumber() ? "If the key was retired and removed, enter the value again"
              : "Add encrypt.key." + keyNumber + " from the other servers to morphString.properties");
      logOnce("unknownKey", keyNumber, whereUsed, message);
      throw new RuntimeException(message);
    }
    if (morphKey.isRetired(now)) {
      String message = "The value was encrypted with key " + keyNumber + ", which was retired at "
          + MorphKeys.formatTimestamp(morphKey.getRetireTimestamp()) + " and is no longer used.  Enter the value again "
          + "so it is encrypted with the current key";
      logOnce("retiredKey", keyNumber, whereUsed, message);
      throw new RuntimeException(message);
    }
    try {
      return MorphFormat.M2.decrypt(morphKey, in);
    } catch (RuntimeException re) {
      logOnce("m2Failed", keyNumber, whereUsed, re.getMessage());
      throw re;
    }
  }

  /**
   * @param originalKeyVariant
   * @return the key 1 to read the original format with, or null if the original format is not read: key 1 is
   * retired, or (for the server variant) not configured
   */
  private static MorphKey originalFormatKey(OriginalKeyVariant originalKeyVariant) {
    MorphKeys morphKeys = null;
    try {
      morphKeys = MorphKeys.retrieve();
    } catch (MorphKeys.MorphKeysNotConfiguredException mknce) {
      if (originalKeyVariant == OriginalKeyVariant.SERVER) {
        throw mknce;
      }
      // a standalone grouperClient with only grouper.client.properties encrypt.key
    }
    Instant now = Instant.now();
    if (morphKeys != null && morphKeys.isOriginalFormatRetired(now)) {
      return null;
    }
    if (originalKeyVariant == OriginalKeyVariant.SERVER) {
      return morphKeys.key(1);
    }
    String clientKey = null;
    try {
      clientKey = clientOriginalFormatKey();
    } catch (RuntimeException re) {
      // no key 1 for grouperClient
    }
    if (GrouperClientUtils.isBlank(clientKey)) {
      if (morphKeys == null) {
        throw new RuntimeException("No encryption key is configured: set encrypt.key in morphString.properties "
            + "or grouper.client.properties");
      }
      return null;
    }
    return MorphKey.forClientVariant(clientKey,
        morphKeys == null ? null : morphKeys.originalFormatRetireTimestamp());
  }

  /**
   * @return the grouperClient variant of key 1, exactly as grouperClient always built it
   */
  @SuppressWarnings("deprecation")
  private static String clientOriginalFormatKey() {
    return GrouperClientUtils.encryptKey();
  }

  /**
   * log that a value in the original format was read: a warning once newer keys exist (key 1 retires), debug
   * while key 1 is the only key
   * @param whereUsed
   * @param originalKeyVariant
   */
  private static void logOriginalFormatRead(String whereUsed, OriginalKeyVariant originalKeyVariant) {
    Instant retire = null;
    try {
      retire = MorphKeys.retrieve().originalFormatRetireTimestamp();
    } catch (RuntimeException re) {
      // standalone grouperClient without morphString keys
    }
    if (retire == null) {
      if (LOG.isDebugEnabled()) {
        logOnce("original", 1, whereUsed, "Read a value in the original format ("
            + originalKeyVariant.name().toLowerCase() + " variant)");
      }
      return;
    }
    logOnce("original", 1, whereUsed, "Read a value in the original format ("
        + originalKeyVariant.name().toLowerCase() + " variant).  Key 1 and the original format retire at "
        + MorphKeys.formatTimestamp(retire) + ", after which this value is used as plain text.  Enter the value again "
        + "or let the morphString conversion daemon re-encrypt it");
  }

  /**
   * log a message with where it came from, once per kind, key and caller per JVM.  Never pass a value in
   * @param kind
   * @param keyNumber
   * @param whereUsed
   * @param message
   */
  private static void logOnce(String kind, int keyNumber, String whereUsed, String message) {
    // building the stack costs something, so only look at the first few times for each kind, key and whereUsed
    String cheapKey = kind + "|" + keyNumber + "|" + whereUsed;
    synchronized (stackLookups) {
      Integer count = stackLookups.get(cheapKey);
      count = count == null ? 1 : count + 1;
      if (count > STACK_LOOKUPS_MAX || stackLookups.size() >= LOGGED_ONCE_MAX) {
        return;
      }
      stackLookups.put(cheapKey, count);
    }
    String stack = callerStack();
    String onceKey = cheapKey + "|" + stack;
    if (loggedOnce.size() >= LOGGED_ONCE_MAX || !loggedOnce.add(onceKey)) {
      return;
    }
    String fullMessage = "morphString: " + message
        + (GrouperClientUtils.isBlank(whereUsed) ? "" : ", where used: " + whereUsed) + ", stack: " + stack;
    if ("original".equals(kind)) {
      if (hasNewerKeys()) {
        LOG.warn(fullMessage);
      } else {
        LOG.debug(fullMessage);
      }
    } else {
      LOG.error(fullMessage);
    }
  }

  /**
   * @return GrouperClientUtils.stack() without the frames of this package, so it starts at the caller
   */
  private static String callerStack() {
    String[] frames = GrouperClientUtils.splitTrim(GrouperClientUtils.stack(), ",");
    StringBuilder result = new StringBuilder();
    for (String frame : frames == null ? new String[0] : frames) {
      if (frame.startsWith("Morph.") || frame.startsWith("MorphKeys.") || frame.startsWith("MorphFormat")
          || frame.startsWith("Crypto.")) {
        continue;
      }
      if (result.length() > 0) {
        result.append(", ");
      }
      result.append(frame);
    }
    return result.toString();
  }

  /**
   * @return true if a key 2+ is configured, false if not or if the keys do not load
   */
  private static boolean hasNewerKeys() {
    try {
      return MorphKeys.retrieve().highestKeyNumber() >= 2;
    } catch (RuntimeException re) {
      return false;
    }
  }

  /**
   * Determine whether a value is one Morph encrypted, as opposed to plain text.
   * <ul>
   *   <li>A whole m2 value (m2:N:base64) is encrypted, even if key N is not configured here, so it is never
   *   encrypted a second time.</li>
   *   <li>While key 1 is in use, a value in the original format's shape (strict Base64 of whole blocks) which
   *   decrypts to non blank text is encrypted.  Free text such as a SQL query never has that shape.</li>
   *   <li>Anything else, including any non m2 value once key 1 is retired, is plain text.</li>
   * </ul>
   * @param in candidate value (may be null)
   * @return true if the value is encrypted
   */
  public static boolean isEncrypted(String in) {
    in = GrouperClientUtils.trimToEmpty(in);
    if (in.length() == 0) {
      return false;
    }
    if (MorphFormat.M2.matches(in)) {
      return true;
    }
    if (!MorphFormat.ORIGINAL.matches(in)) {
      return false;
    }
    try {
      MorphKey originalFormatKey = originalFormatKey(OriginalKeyVariant.SERVER);
      if (originalFormatKey == null) {
        return false;
      }
      return !GrouperClientUtils.isBlank(MorphFormat.ORIGINAL.decrypt(originalFormatKey, in));
    } catch (RuntimeException re) {
      // not decryptable, so it is not one of our encrypted values
      return false;
    }
  }

  /**
   * If the value is a file name, read the file.  Then decrypt the value if it is encrypted, otherwise return it
   * as is.  An m2 value which does not decrypt is an error, rather than the encrypted text being used as if
   * it were the password
   * @param in
   * @return the clear text
   */
  public static String decryptIfFile(String in) {
    return decryptIfFile(in, null);
  }

  /**
   * see {@link #decryptIfFile(String)}
   * @param in
   * @param whereUsed where the value comes from, for log messages, e.g. "grouper-loader.properties
   * ldap.personLdap.pass (file)".  May be null
   * @return the clear text
   */
  public static String decryptIfFile(String in, String whereUsed) {

    in = GrouperClientUtils.trimToEmpty(in);
    String newIn = GrouperClientUtils.readFromFileIfFileUtf8(in, false);

    if (MorphFormat.M2.matches(newIn)) {
      return decryptHelper(newIn, whereUsed, OriginalKeyVariant.SERVER);
    }
    MorphKey originalFormatKey = null;
    try {
      originalFormatKey = originalFormatKey(OriginalKeyVariant.SERVER);
    } catch (MorphKeys.MorphKeysNotConfiguredException mknce) {
      // no key at all: nothing can be encrypted, so the value is plain text (startup reports the missing key)
      return newIn;
    }
    if (originalFormatKey == null) {
      return newIn;
    }
    String result = null;
    try {
      result = MorphFormat.ORIGINAL.decrypt(originalFormatKey, newIn);
    } catch (RuntimeException re) {
      // not encrypted
      return newIn;
    }
    logOriginalFormatRead(whereUsed, OriginalKeyVariant.SERVER);
    return result;
  }

  /**
   * Which key a stored value is encrypted with, for reports (configuration review, conversion daemon).  Does not
   * log and does not return the clear text.
   * <ul>
   *   <li>an m2 value: the key number in its header (whether or not that key is configured or retired)</li>
   *   <li>a value in the original format's shape which decrypts to non blank text with key 1 (the given variant),
   *   while key 1 is not retired: 1</li>
   *   <li>anything else (plain text, or the original format can no longer be read): null</li>
   * </ul>
   * @param value a stored value (not a file name)
   * @param originalKeyVariant which key 1 variant an original format value would use
   * @return the key number, or null if the value is not encrypted (or cannot be told apart from plain text)
   */
  public static Integer keyNumberOf(String value, OriginalKeyVariant originalKeyVariant) {
    String trimmed = GrouperClientUtils.trimToEmpty(value);
    if (MorphFormat.M2.matches(trimmed)) {
      return MorphFormatM2.keyNumber(trimmed);
    }
    if (!MorphFormat.ORIGINAL.matches(trimmed)) {
      return null;
    }
    try {
      MorphKey originalFormatKey = originalFormatKey(originalKeyVariant);
      if (originalFormatKey == null) {
        return null;
      }
      return GrouperClientUtils.isBlank(MorphFormat.ORIGINAL.decrypt(originalFormatKey, trimmed)) ? null : 1;
    } catch (RuntimeException re) {
      return null;
    }
  }

  /**
   * @return a new random key for encrypt.key.N, the same shape as openssl rand -base64 32
   */
  public static String generateKey() {
    return MorphKeys.generateKey();
  }

  /**
   * Constructor for Morph.
   */
  private Morph() {
  }

}
