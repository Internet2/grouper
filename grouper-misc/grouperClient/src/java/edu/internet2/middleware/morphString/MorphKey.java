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

import java.time.Instant;

import javax.crypto.spec.SecretKeySpec;

/**
 * One numbered Morph key from morphString.properties or env vars (see {@link MorphKeys}).  Immutable apart from
 * the derived key cache.  The secret never leaves this package and is never logged: callers outside get facts
 * about it (length, example value) instead.
 */
public class MorphKey {

  /** key number, 1 is encrypt.key */
  private final int number;

  /** the secret (key 1 any text, keys 2+ a generated Base64 key) */
  private final String secret;

  /**
   * the key the original format uses, null for keys 2+ (only key 1 reads the original format).  The server
   * variant of key 1 is the secret plus "w"
   */
  private final String originalFormatKey;

  /** when the key starts encrypting, null for key 1 (which starts when there is no key 2) */
  private final Instant encryptStartTimestamp;

  /** encrypt.key.N.retireTimestamp: retire this key early, or null */
  private final Instant earlyRetireTimestamp;

  /** where the secret came from, e.g. morphString.properties encrypt.key.2, for messages */
  private final String source;

  /** when this key is retired (computed by {@link MorphKeys}), or null if it is not scheduled */
  private Instant retireTimestamp;

  /** m2 key derived from the secret, lazily */
  private SecretKeySpec m2Key;

  /**
   * @param number1
   * @param secret1
   * @param originalFormatKey1
   * @param encryptStartTimestamp1
   * @param earlyRetireTimestamp1
   * @param source1
   */
  MorphKey(int number1, String secret1, String originalFormatKey1, Instant encryptStartTimestamp1,
      Instant earlyRetireTimestamp1, String source1) {
    this.number = number1;
    this.secret = secret1;
    this.originalFormatKey = originalFormatKey1;
    this.encryptStartTimestamp = encryptStartTimestamp1;
    this.earlyRetireTimestamp = earlyRetireTimestamp1;
    this.source = source1;
  }

  /**
   * key 1 as grouperClient used it: the original format with the grouperClient variant of the key
   * @param clientOriginalFormatKey what GrouperClientUtils.encryptKey() returns
   * @param retireTimestamp1 when key 1 retires, or null
   * @return the key, which only decrypts the original format
   */
  static MorphKey forClientVariant(String clientOriginalFormatKey, Instant retireTimestamp1) {
    MorphKey morphKey = new MorphKey(1, null, clientOriginalFormatKey, null, null, "grouperClient encrypt.key");
    morphKey.retireTimestamp = retireTimestamp1;
    return morphKey;
  }

  /**
   * @return key number, 1 is encrypt.key
   */
  public int getNumber() {
    return this.number;
  }

  /**
   * @return when the key starts encrypting (UTC), null for key 1.  A key decrypts as soon as it is configured
   */
  public Instant getEncryptStartTimestamp() {
    return this.encryptStartTimestamp;
  }

  /**
   * @return encrypt.key.N.retireTimestamp if set, which retires the key early
   */
  public Instant getEarlyRetireTimestamp() {
    return this.earlyRetireTimestamp;
  }

  /**
   * @return when this key is retired: the early retire timestamp, or 60 days after a higher key starts,
   * whichever is first.  Null if no higher key is configured
   */
  public Instant getRetireTimestamp() {
    return this.retireTimestamp;
  }

  /**
   * @param retireTimestamp1
   */
  void assignRetireTimestamp(Instant retireTimestamp1) {
    this.retireTimestamp = retireTimestamp1;
  }

  /**
   * @return where the secret came from, e.g. morphString.properties encrypt.key.2 or env var
   * GROUPER_MORPHSTRING_ENCRYPT_KEY_2.  Never the secret
   */
  public String getSource() {
    return this.source;
  }

  /**
   * @return the format this key writes
   */
  public MorphFormat getFormat() {
    return MorphFormat.forKeyNumber(this.number);
  }

  /**
   * @param now
   * @return true if the key is retired at that time: it is never used again, not even to decrypt
   */
  public boolean isRetired(Instant now) {
    return this.retireTimestamp != null && !now.isBefore(this.retireTimestamp);
  }

  /**
   * @param now
   * @return true if the key's encryptStartTimestamp has passed (key 1 always)
   */
  public boolean isStarted(Instant now) {
    return this.encryptStartTimestamp == null || !now.isBefore(this.encryptStartTimestamp);
  }

  /**
   * @return the secret's length, for configuration checks
   */
  public int secretLength() {
    return this.secret == null ? 0 : this.secret.length();
  }

  /**
   * @return true if the secret is a value from documentation, example config or tests
   */
  public boolean isExampleSecret() {
    return MorphKeys.isExampleSecret(this.secret);
  }

  /**
   * @return why the secret is not a generated key (see {@link MorphKeys#generatedKeyProblem(String)}), or null
   * if it is one.  Keys 2+ always are, or they would not have loaded
   */
  public String generatedKeyProblem() {
    return MorphKeys.generatedKeyProblem(this.secret);
  }

  /**
   * @return the secret, package only, never log it
   */
  String secret() {
    return this.secret;
  }

  /**
   * @return the key the original format uses (key 1 only)
   */
  String originalFormatKey() {
    if (this.originalFormatKey == null) {
      throw new RuntimeException("Only key 1 reads or writes the original format, not key " + this.number);
    }
    return this.originalFormatKey;
  }

  /**
   * @return the m2 AES key, derived once per key
   */
  synchronized SecretKeySpec m2Key() {
    if (this.number < 2) {
      throw new RuntimeException("Key 1 only reads and writes the original format, m2 uses keys 2 and higher");
    }
    if (this.m2Key == null) {
      this.m2Key = MorphKeys.derivedM2Key(this.secret);
    }
    return this.m2Key;
  }

  /**
   * never includes the secret
   * @see java.lang.Object#toString()
   */
  @Override
  public String toString() {
    return "key " + this.number + " (" + this.source + ")";
  }
}
