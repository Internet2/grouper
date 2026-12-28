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

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.spec.SecretKeySpec;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import edu.internet2.middleware.grouperClient.util.GrouperClientUtils;

/**
 * The numbered Morph keys, read from morphString.properties and env vars.
 * <ul>
 *   <li>Key 1 is encrypt.key (or env var GROUPER_MORPHSTRING_ENCRYPT_KEY).  It only reads and writes the
 *   original format and is optional: it is only needed while values in the original format exist.</li>
 *   <li>Keys 2 and higher are encrypt.key.N plus encrypt.key.N.encryptStartTimestamp (UTC, exactly
 *   yyyy-MM-ddTHH:mm:ssZ), or env vars GROUPER_MORPHSTRING_ENCRYPT_KEY_N (or _N_FILE) and
 *   GROUPER_MORPHSTRING_ENCRYPT_KEY_N_ENCRYPT_START_TIMESTAMP.  The config file wins over the env var.  Each
 *   must be a generated key: exactly the output of openssl rand -base64 32.  They write m2.</li>
 *   <li>A key decrypts as soon as it is configured.  The encrypting key is the highest numbered key whose
 *   encryptStartTimestamp has passed.  Adding key 2 is how a site moves to m2.</li>
 *   <li>Once a higher key has been encrypting for {@link #RETIRE_AFTER_DAYS} days, every lower key is retired:
 *   never used again, not even to decrypt.  encrypt.key.N.retireTimestamp can retire a key earlier, never
 *   later.</li>
 * </ul>
 * The keys do not load (so Grouper does not start) when no key is configured, a key 2+ has no start timestamp
 * or a malformed one, a start timestamp is more than {@link #MAX_START_HOURS_IN_FUTURE} hours in the future,
 * a key 2+ is not a generated key, or a retire timestamp is not allowed.
 * <p>
 * {@link #retrieve()} gives the current keys, cached and re-read when the config changes.
 * {@link #build(Map, Map, Instant)} builds keys from given values, for tests and checks.
 */
public class MorphKeys {

  /** logger */
  private static final Log LOG = LogFactory.getLog(MorphKeys.class);

  /** lower keys retire this many days after a higher key starts encrypting */
  public static final int RETIRE_AFTER_DAYS = 60;

  /** a start timestamp may be at most this many hours in the future (every node gets a config change within a day) */
  public static final int MAX_START_HOURS_IN_FUTURE = 24;

  /** config key: days after which the newest key should be replaced, a reminder only */
  public static final String ROTATE_AFTER_DAYS = "encrypt.rotateAfterDays";

  /** default for {@link #ROTATE_AFTER_DAYS} */
  public static final int ROTATE_AFTER_DAYS_DEFAULT = 730;

  /** config key of key 1 */
  public static final String KEY_1_CONFIG = "encrypt.key";

  /** config key prefix of keys 2+: encrypt.key.N */
  public static final String KEY_CONFIG_PREFIX = "encrypt.key.";

  /** config suffix of a start timestamp: encrypt.key.N.encryptStartTimestamp */
  public static final String ENCRYPT_START_TIMESTAMP_SUFFIX = ".encryptStartTimestamp";

  /** config suffix of an early retirement: encrypt.key.N.retireTimestamp (key 1: encrypt.key.retireTimestamp) */
  public static final String RETIRE_TIMESTAMP_SUFFIX = ".retireTimestamp";

  /** env var of key 1, read by the encrypt.key.elConfig in morphString.base.properties */
  public static final String ENV_VAR_KEY_1 = "GROUPER_MORPHSTRING_ENCRYPT_KEY";

  /** env var suffix of a secret in a file */
  private static final String ENV_VAR_FILE_SUFFIX = "_FILE";

  /** env var suffix of a start timestamp */
  private static final String ENV_VAR_START_SUFFIX = "_ENCRYPT_START_TIMESTAMP";

  /** env var suffix of an early retirement */
  private static final String ENV_VAR_RETIRE_SUFFIX = "_RETIRE_TIMESTAMP";

  /** config key: trim whitespace from secrets read from files */
  private static final String TRIM_WHITESPACE_CONFIG = "encrypt.trimWhitespaceFromMorphSecretFile";

  /** encrypt.key.N with optional suffix, after .elConfig is taken off */
  private static final Pattern KEY_CONFIG_PATTERN = Pattern.compile("^encrypt\\.key\\.([0-9]+)(\\..*)?$");

  /** GROUPER_MORPHSTRING_ENCRYPT_KEY_N with optional suffix */
  private static final Pattern KEY_ENV_VAR_PATTERN = Pattern.compile(
      "^GROUPER_MORPHSTRING_ENCRYPT_KEY_([0-9]+)(_FILE|_ENCRYPT_START_TIMESTAMP|_RETIRE_TIMESTAMP)?$");

  /** the only timestamp format allowed: UTC, to the second */
  private static final Pattern TIMESTAMP_PATTERN = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z$");

  /** a generated key: 44 Base64 characters ending in one =, the output of openssl rand -base64 32 */
  private static final Pattern GENERATED_KEY_PATTERN = Pattern.compile("^[A-Za-z0-9+/]{43}=$");

  /** largest key number accepted */
  private static final int MAX_KEY_NUMBER = 999999;

  /** settings which are no longer used, reported as warnings */
  private static final Pattern OBSOLETE_CONFIG_PATTERN = Pattern.compile("^encrypt\\.(writeVersion|previousKey\\..*)$");

  /** example secrets from documentation, example config files and test configs */
  private static final Set<String> EXAMPLE_SECRETS = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
      "abcd1234", "je49jwna2jDNcb3", "fh43IRJ4Nf5jn4Qp9k2", "fh43IRJ4Nf5", "not_a_random_key", "sdf97s9gf87d9fg87")));

  /** config file on the classpath with the keys */
  private static final String MORPH_STRING_PROPERTIES = "morphString.properties";

  /** how often {@link #retrieve()} re-reads the config when nothing changed in the test override maps */
  private static final long RECHECK_MILLIS = 60 * 1000L;

  /** random source for generated keys */
  private static final SecureRandom secureRandom = new SecureRandom();

  /**
   * derived m2 keys by SHA-256 of the secret, so a re-read of the config does not derive again.  Bounded, keys
   * are few
   */
  private static final Map<String, SecretKeySpec> derivedM2KeyCache = Collections.synchronizedMap(
      new LinkedHashMap<String, SecretKeySpec>() {

        /** */
        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, SecretKeySpec> eldest) {
          return this.size() > 100;
        }
      });

  /** the cached keys, or the problem loading them */
  private static volatile Holder holder = null;

  /** keys by number */
  private final TreeMap<Integer, MorphKey> keys;

  /** encrypt.rotateAfterDays, less than 1 means off */
  private final int rotateAfterDays;

  /** problems which do not stop loading, e.g. settings which are no longer used */
  private final List<String> warnings;

  /**
   * @param keys1
   * @param rotateAfterDays1
   * @param warnings1
   */
  private MorphKeys(TreeMap<Integer, MorphKey> keys1, int rotateAfterDays1, List<String> warnings1) {
    this.keys = keys1;
    this.rotateAfterDays = rotateAfterDays1;
    this.warnings = Collections.unmodifiableList(warnings1);
  }

  /**
   * the cached keys with what they were built from
   */
  private static class Holder {

    /** keys, or null if they did not load */
    private final MorphKeys morphKeys;

    /** why the keys did not load, or null */
    private final RuntimeException problem;

    /** SHA-256 of the values the keys were built from */
    private final String fingerprint;

    /** the test override maps when last checked */
    private final String overrideFingerprint;

    /** when the config was last read */
    private final long checkedMillis;

    /**
     * @param morphKeys1
     * @param problem1
     * @param fingerprint1
     * @param overrideFingerprint1
     * @param checkedMillis1
     */
    private Holder(MorphKeys morphKeys1, RuntimeException problem1, String fingerprint1,
        String overrideFingerprint1, long checkedMillis1) {
      this.morphKeys = morphKeys1;
      this.problem = problem1;
      this.fingerprint = fingerprint1;
      this.overrideFingerprint = overrideFingerprint1;
      this.checkedMillis = checkedMillis1;
    }

    /**
     * @return the keys, or throw why they did not load
     */
    private MorphKeys result() {
      if (this.problem != null) {
        // keep the type: callers fall back to grouper.client.properties encrypt.key when no key is configured
        if (this.problem instanceof MorphKeysNotConfiguredException) {
          throw new MorphKeysNotConfiguredException(this.problem.getMessage(), this.problem);
        }
        throw new RuntimeException(this.problem.getMessage(), this.problem);
      }
      return this.morphKeys;
    }
  }

  /**
   * thrown when no key at all is configured, so a caller with another source of an original format key
   * (grouperClient) can tell this apart from a key which is configured wrong
   */
  public static class MorphKeysNotConfiguredException extends RuntimeException {

    /** */
    private static final long serialVersionUID = 1L;

    /**
     * @param message
     */
    public MorphKeysNotConfiguredException(String message) {
      super(message);
    }

    /**
     * @param message
     * @param cause
     */
    public MorphKeysNotConfiguredException(String message, Throwable cause) {
      super(message, cause);
    }
  }

  /**
   * the current keys from morphString.properties and env vars.  Cached: the config is read again every minute,
   * and right away when the test override maps change.  The keys are only rebuilt when a value changed
   * @return the keys
   * @throws RuntimeException with every problem found if the keys are not valid
   */
  public static MorphKeys retrieve() {
    String overrideFingerprint = overrideFingerprint();
    long nowMillis = System.currentTimeMillis();
    Holder current = holder;
    if (current != null && current.overrideFingerprint.equals(overrideFingerprint)
        && nowMillis - current.checkedMillis < RECHECK_MILLIS) {
      return current.result();
    }
    synchronized (MorphKeys.class) {
      current = holder;
      if (current != null && current.overrideFingerprint.equals(overrideFingerprint)
          && nowMillis - current.checkedMillis < RECHECK_MILLIS) {
        return current.result();
      }
      Map<String, String> configValues = readConfigValues();
      Map<String, String> envValues = readEnvValues();
      String fingerprint = fingerprint(configValues, envValues);
      if (current != null && fingerprint.equals(current.fingerprint)) {
        holder = new Holder(current.morphKeys, current.problem, fingerprint, overrideFingerprint, nowMillis);
        return holder.result();
      }
      try {
        MorphKeys morphKeys = build(configValues, envValues, Instant.now());
        for (String warning : morphKeys.warnings) {
          LOG.warn(warning);
        }
        holder = new Holder(morphKeys, null, fingerprint, overrideFingerprint, nowMillis);
        return morphKeys;
      } catch (RuntimeException re) {
        holder = new Holder(null, re, fingerprint, overrideFingerprint, nowMillis);
        throw re;
      }
    }
  }

  /**
   * forget the cached keys, so the next {@link #retrieve()} reads the config again (tests)
   */
  public static void clearCache() {
    holder = null;
  }

  /**
   * @return the morphString test override maps, so tests which change them see new keys right away
   */
  private static String overrideFingerprint() {
    try {
      MorphStringConfig morphStringConfig = MorphStringConfig.retrieveConfig();
      return morphStringConfig.propertiesOverrideMap().toString() + "|"
          + morphStringConfig.propertiesThreadLocalOverrideMap().toString();
    } catch (RuntimeException re) {
      return "";
    }
  }

  /**
   * @return the morphString.properties settings this class reads (encrypt.key, encrypt.key.N...,
   * encrypt.rotateAfterDays, obsolete settings), values with expression language evaluated.  Empty if there is no
   * morphString.properties: a standalone grouperClient can have its key only in grouper.client.properties
   */
  private static Map<String, String> readConfigValues() {
    Map<String, String> result = new TreeMap<String, String>();
    if (GrouperClientUtils.computeUrl(MORPH_STRING_PROPERTIES, true) == null) {
      // the config does not load without this file
      return result;
    }
    MorphStringConfig morphStringConfig = MorphStringConfig.retrieveConfig();
    for (String propertyName : morphStringConfig.propertyNames()) {
      String baseName = propertyName.endsWith(".elConfig")
          ? propertyName.substring(0, propertyName.length() - ".elConfig".length()) : propertyName;
      if (KEY_1_CONFIG.equals(baseName) || baseName.startsWith(KEY_CONFIG_PREFIX) || ROTATE_AFTER_DAYS.equals(baseName)
          || TRIM_WHITESPACE_CONFIG.equals(baseName) || OBSOLETE_CONFIG_PATTERN.matcher(baseName).matches()) {
        String value = morphStringConfig.propertyValueString(baseName);
        if (value != null) {
          result.put(baseName, value);
        }
      }
    }
    return result;
  }

  /**
   * @return env vars this class reads (GROUPER_MORPHSTRING_ENCRYPT_KEY_...).  Key 1's env var is read by the
   * encrypt.key.elConfig in morphString.base.properties instead
   */
  private static Map<String, String> readEnvValues() {
    Map<String, String> result = new TreeMap<String, String>();
    for (Map.Entry<String, String> entry : System.getenv().entrySet()) {
      if (entry.getKey().startsWith(ENV_VAR_KEY_1 + "_") && entry.getValue() != null) {
        result.put(entry.getKey(), entry.getValue());
      }
    }
    return result;
  }

  /**
   * @param configValues
   * @param envValues
   * @return SHA-256 hex of the values, so the cache can tell if anything changed without keeping another copy
   */
  private static String fingerprint(Map<String, String> configValues, Map<String, String> envValues) {
    StringBuilder all = new StringBuilder();
    for (Map.Entry<String, String> entry : new TreeMap<String, String>(configValues).entrySet()) {
      all.append(entry.getKey()).append('\u0000').append(entry.getValue()).append('\u0000');
    }
    all.append('\u0001');
    for (Map.Entry<String, String> entry : new TreeMap<String, String>(envValues).entrySet()) {
      all.append(entry.getKey()).append('\u0000').append(entry.getValue()).append('\u0000');
    }
    return sha256Hex(all.toString());
  }

  /**
   * the key settings gathered for one key number while building
   */
  private static class KeySettings {

    /** the secret's setting value (secret or file name) */
    private String secretValue;

    /** where the secret came from */
    private String secretSource;

    /** true if secretValue is a file name from an env var _FILE */
    private boolean secretFromEnvFile;

    /** start timestamp value */
    private String startValue;

    /** where the start timestamp came from */
    private String startSource;

    /** retire timestamp value */
    private String retireValue;

    /** where the retire timestamp came from */
    private String retireSource;
  }

  /**
   * build and validate keys from given values
   * @param configValues morphString.properties settings: encrypt.key, encrypt.key.N,
   * encrypt.key.N.encryptStartTimestamp, encrypt.key.N.retireTimestamp, encrypt.key.retireTimestamp,
   * encrypt.rotateAfterDays, encrypt.trimWhitespaceFromMorphSecretFile.  A secret may be a file name
   * @param envValues env vars GROUPER_MORPHSTRING_ENCRYPT_KEY_N, _N_FILE, _N_ENCRYPT_START_TIMESTAMP,
   * _N_RETIRE_TIMESTAMP and GROUPER_MORPHSTRING_ENCRYPT_KEY_RETIRE_TIMESTAMP
   * @param now the time to check start timestamps against
   * @return the keys
   * @throws RuntimeException naming every problem found
   */
  public static MorphKeys build(Map<String, String> configValues, Map<String, String> envValues, Instant now) {

    List<String> errors = new ArrayList<String>();
    List<String> warnings = new ArrayList<String>();
    boolean generatedKeyFailed = false;

    String trimValue = trimToNull(configValues.get(TRIM_WHITESPACE_CONFIG));
    boolean trimWhitespace = trimValue == null || GrouperClientUtils.booleanValue(trimValue, true);

    TreeMap<Integer, KeySettings> settingsByNumber = new TreeMap<Integer, KeySettings>();

    // config file settings
    for (Map.Entry<String, String> entry : configValues.entrySet()) {
      String name = entry.getKey();
      String value = trimToNull(entry.getValue());
      if (OBSOLETE_CONFIG_PATTERN.matcher(name).matches()) {
        warnings.add("morphString.properties " + name + " is no longer used and can be removed.  To move to the "
            + "m2 format add encrypt.key.2 with an encrypt.key.2.encryptStartTimestamp");
        continue;
      }
      if (KEY_1_CONFIG.equals(name)) {
        if (value != null) {
          // not trimmed here.  this is already the secret, whitespace included, if it is from the file in env var
          // GROUPER_MORPHSTRING_ENCRYPT_KEY_FILE.  resolveSecret trims it unless the setting says not to
          settingsFor(settingsByNumber, 1).secretValue = entry.getValue();
          settingsFor(settingsByNumber, 1).secretSource = "morphString.properties " + KEY_1_CONFIG;
        }
        continue;
      }
      if ((KEY_1_CONFIG + RETIRE_TIMESTAMP_SUFFIX).equals(name)) {
        if (value != null) {
          settingsFor(settingsByNumber, 1).retireValue = value;
          settingsFor(settingsByNumber, 1).retireSource = "morphString.properties " + name;
        }
        continue;
      }
      if (!name.startsWith(KEY_CONFIG_PREFIX)) {
        continue;
      }
      Matcher matcher = KEY_CONFIG_PATTERN.matcher(name);
      if (!matcher.matches()) {
        if (value != null) {
          errors.add("morphString.properties " + name + " is not a known setting.  Keys are " + KEY_1_CONFIG
              + " (key 1) and encrypt.key.N with encrypt.key.N.encryptStartTimestamp (keys 2 and higher)");
        }
        continue;
      }
      Integer keyNumber = keyNumber(matcher.group(1), "morphString.properties " + name, errors);
      if (keyNumber == null || value == null) {
        continue;
      }
      String suffix = matcher.group(2);
      KeySettings keySettings = settingsFor(settingsByNumber, keyNumber);
      if (suffix == null) {
        keySettings.secretValue = value;
        keySettings.secretSource = "morphString.properties " + name;
      } else if (ENCRYPT_START_TIMESTAMP_SUFFIX.equals(suffix)) {
        keySettings.startValue = value;
        keySettings.startSource = "morphString.properties " + name;
      } else if (RETIRE_TIMESTAMP_SUFFIX.equals(suffix)) {
        keySettings.retireValue = value;
        keySettings.retireSource = "morphString.properties " + name;
      } else {
        errors.add("morphString.properties " + name + " is not a known setting.  Keys 2 and higher have "
            + "encrypt.key.N, encrypt.key.N.encryptStartTimestamp and optionally encrypt.key.N.retireTimestamp");
      }
    }

    // env vars, used for anything the config file does not set
    for (Map.Entry<String, String> entry : envValues.entrySet()) {
      String name = entry.getKey();
      String value = trimToNull(entry.getValue());
      if (value == null) {
        continue;
      }
      if ((ENV_VAR_KEY_1 + ENV_VAR_RETIRE_SUFFIX).equals(name)) {
        KeySettings keySettings = settingsFor(settingsByNumber, 1);
        if (keySettings.retireValue == null) {
          keySettings.retireValue = value;
          keySettings.retireSource = "env var " + name;
        }
        continue;
      }
      Matcher matcher = KEY_ENV_VAR_PATTERN.matcher(name);
      if (!matcher.matches()) {
        continue;
      }
      Integer keyNumber = keyNumber(matcher.group(1), "env var " + name, errors);
      if (keyNumber == null) {
        continue;
      }
      String suffix = matcher.group(2);
      KeySettings keySettings = settingsFor(settingsByNumber, keyNumber);
      if (suffix == null || ENV_VAR_FILE_SUFFIX.equals(suffix)) {
        // the config file wins, and the plain env var wins over _FILE
        if (keySettings.secretValue == null || (keySettings.secretFromEnvFile && suffix == null)) {
          keySettings.secretValue = value;
          keySettings.secretSource = "env var " + name;
          keySettings.secretFromEnvFile = suffix != null;
        }
      } else if (ENV_VAR_START_SUFFIX.equals(suffix)) {
        if (keySettings.startValue == null) {
          keySettings.startValue = value;
          keySettings.startSource = "env var " + name;
        }
      } else if (ENV_VAR_RETIRE_SUFFIX.equals(suffix)) {
        if (keySettings.retireValue == null) {
          keySettings.retireValue = value;
          keySettings.retireSource = "env var " + name;
        }
      }
    }

    // make the keys
    TreeMap<Integer, MorphKey> keys = new TreeMap<Integer, MorphKey>();
    Map<String, Integer> numberBySecret = new LinkedHashMap<String, Integer>();
    for (Map.Entry<Integer, KeySettings> entry : settingsByNumber.entrySet()) {
      int keyNumber = entry.getKey();
      KeySettings keySettings = entry.getValue();

      String secret = null;
      if (keySettings.secretValue != null) {
        try {
          secret = resolveSecret(keySettings.secretValue, keySettings.secretFromEnvFile, trimWhitespace);
        } catch (RuntimeException re) {
          errors.add("Cannot read key " + keyNumber + " from " + keySettings.secretSource + ": " + re.getMessage());
          continue;
        }
      }
      if (GrouperClientUtils.isBlank(secret)) {
        if (keySettings.startValue != null || keySettings.retireValue != null) {
          errors.add("Key " + keyNumber + " has a "
              + (keySettings.startValue != null ? keySettings.startSource : keySettings.retireSource)
              + " but no key is set (" + (keyNumber == 1 ? KEY_1_CONFIG : KEY_CONFIG_PREFIX + keyNumber)
              + " in morphString.properties or env var " + envVarName(keyNumber) + ")");
        }
        continue;
      }

      Instant start = null;
      if (keyNumber == 1) {
        if (keySettings.startValue != null) {
          errors.add("Key 1 (" + KEY_1_CONFIG + ") has no start timestamp, remove " + keySettings.startSource);
        }
      } else {
        if (keySettings.startValue == null) {
          errors.add("Key " + keyNumber + " (" + keySettings.secretSource + ") needs a start timestamp: "
              + KEY_CONFIG_PREFIX + keyNumber + ENCRYPT_START_TIMESTAMP_SUFFIX + " in morphString.properties or env var "
              + envVarName(keyNumber) + ENV_VAR_START_SUFFIX + ", in UTC, e.g. " + formatTimestamp(now));
        } else {
          try {
            start = parseTimestamp(keySettings.startValue);
            if (start.isAfter(now.plus(MAX_START_HOURS_IN_FUTURE, ChronoUnit.HOURS))) {
              errors.add(keySettings.startSource + " is " + keySettings.startValue + ", which is more than "
                  + MAX_START_HOURS_IN_FUTURE + " hours in the future.  Set it to a time within the next "
                  + MAX_START_HOURS_IN_FUTURE + " hours, after every server has the key");
              start = null;
            }
          } catch (RuntimeException re) {
            errors.add(keySettings.startSource + ": " + re.getMessage());
          }
        }
        String problem = generatedKeyProblem(secret);
        if (problem != null) {
          errors.add("Key " + keyNumber + " (" + keySettings.secretSource + ") is not a generated key: " + problem);
          generatedKeyFailed = true;
        }
      }

      Instant earlyRetire = null;
      if (keySettings.retireValue != null) {
        try {
          earlyRetire = parseTimestamp(keySettings.retireValue);
        } catch (RuntimeException re) {
          errors.add(keySettings.retireSource + ": " + re.getMessage());
        }
      }

      Integer otherKeyNumber = numberBySecret.get(secret);
      if (otherKeyNumber != null) {
        errors.add("Key " + keyNumber + " (" + keySettings.secretSource + ") is the same secret as key "
            + otherKeyNumber + ".  Each key must be a new secret");
      } else {
        numberBySecret.put(secret, keyNumber);
      }

      if (keyNumber >= 2 && start == null) {
        // already reported
        continue;
      }
      String originalFormatKey = keyNumber == 1 ? secret + "w" : null;
      keys.put(keyNumber, new MorphKey(keyNumber, secret, originalFormatKey, start, earlyRetire,
          keySettings.secretSource));
    }

    if (keys.size() == 0 && errors.size() == 0) {
      throw new MorphKeysNotConfiguredException("No morphString encryption key is configured.  Set encrypt.key.2 and "
          + "encrypt.key.2.encryptStartTimestamp in morphString.properties (or env vars "
          + envVarName(2) + " and " + envVarName(2) + ENV_VAR_START_SUFFIX + ").  Generate the key with: "
          + "openssl rand -base64 32");
    }

    // retirement
    for (MorphKey morphKey : keys.values()) {
      Instant natural = null;
      Instant firstHigherStart = null;
      for (MorphKey higherKey : keys.tailMap(morphKey.getNumber(), false).values()) {
        Instant higherRetires = higherKey.getEncryptStartTimestamp().plus(RETIRE_AFTER_DAYS, ChronoUnit.DAYS);
        if (natural == null || higherRetires.isBefore(natural)) {
          natural = higherRetires;
        }
        if (firstHigherStart == null || higherKey.getEncryptStartTimestamp().isBefore(firstHigherStart)) {
          firstHigherStart = higherKey.getEncryptStartTimestamp();
        }
      }
      Instant early = morphKey.getEarlyRetireTimestamp();
      Instant retire = natural;
      if (early != null) {
        if (natural == null) {
          errors.add("Key " + morphKey.getNumber() + " has a retire timestamp but is the newest key.  Add a new key "
              + "first; the newest key cannot be retired");
        } else if (early.isAfter(natural)) {
          errors.add("Key " + morphKey.getNumber() + " retire timestamp " + formatTimestamp(early) + " is after it "
              + "retires anyway (" + formatTimestamp(natural) + ").  A retire timestamp can only retire a key early; "
              + "remove it");
        } else if (early.isBefore(firstHigherStart)) {
          errors.add("Key " + morphKey.getNumber() + " retire timestamp " + formatTimestamp(early) + " is before the "
              + "next key starts encrypting (" + formatTimestamp(firstHigherStart) + "), so no key would encrypt");
        } else {
          retire = early;
        }
      }
      morphKey.assignRetireTimestamp(retire);
    }

    int rotateAfterDays = ROTATE_AFTER_DAYS_DEFAULT;
    String rotateAfterDaysString = trimToNull(configValues.get(ROTATE_AFTER_DAYS));
    if (rotateAfterDaysString != null) {
      try {
        rotateAfterDays = Integer.parseInt(rotateAfterDaysString);
      } catch (NumberFormatException nfe) {
        errors.add("morphString.properties " + ROTATE_AFTER_DAYS + " must be a number of days (or -1 for off), not '"
            + rotateAfterDaysString + "'");
      }
    }

    if (errors.size() > 0) {
      StringBuilder message = new StringBuilder("The morphString encryption keys are not configured correctly: ");
      for (int i = 0; i < errors.size(); i++) {
        if (i > 0) {
          message.append("; ");
        }
        message.append(errors.get(i));
      }
      if (generatedKeyFailed) {
        // never put a generated key in here, this message goes to the logs
        message.append(".  A key must be exactly the output of: openssl rand -base64 32 (or in GSH on a server which "
            + "starts: MorphStringGsh.generateKey())");
      }
      throw new RuntimeException(message.toString());
    }

    return new MorphKeys(keys, rotateAfterDays, warnings);
  }

  /**
   * @param value
   * @return the value trimmed, or null if blank
   */
  private static String trimToNull(String value) {
    String trimmed = GrouperClientUtils.trimToEmpty(value);
    return trimmed.length() == 0 ? null : trimmed;
  }

  /**
   * @param settingsByNumber
   * @param keyNumber
   * @return the settings for the key number, added if not there
   */
  private static KeySettings settingsFor(Map<Integer, KeySettings> settingsByNumber, int keyNumber) {
    KeySettings keySettings = settingsByNumber.get(keyNumber);
    if (keySettings == null) {
      keySettings = new KeySettings();
      settingsByNumber.put(keyNumber, keySettings);
    }
    return keySettings;
  }

  /**
   * @param numberString digits from a setting name
   * @param settingName for errors
   * @param errors add a problem here
   * @return the key number (2 or more), or null if not allowed
   */
  private static Integer keyNumber(String numberString, String settingName, List<String> errors) {
    if (numberString.startsWith("0") || numberString.length() > 6) {
      errors.add(settingName + ": the key number must be 2 to " + MAX_KEY_NUMBER + " with no leading zero");
      return null;
    }
    int keyNumber = Integer.parseInt(numberString);
    if (keyNumber == 1) {
      errors.add(settingName + ": key 1 is " + KEY_1_CONFIG + " (env var " + ENV_VAR_KEY_1 + "), new keys start at 2");
      return null;
    }
    return keyNumber;
  }

  /**
   * @param keyNumber
   * @return the env var of a key, e.g. GROUPER_MORPHSTRING_ENCRYPT_KEY_2
   */
  private static String envVarName(int keyNumber) {
    return keyNumber == 1 ? ENV_VAR_KEY_1 : ENV_VAR_KEY_1 + "_" + keyNumber;
  }

  /**
   * @param value a secret or a file name
   * @param fromEnvFile true if the value is a file name from an env var ending in _FILE
   * @param trimWhitespace trim what is read
   * @return the secret
   */
  private static String resolveSecret(String value, boolean fromEnvFile, boolean trimWhitespace) {
    String secret = null;
    if (fromEnvFile) {
      secret = GrouperClientUtils.readFileIntoStringUtf8(new File(value));
    } else {
      // like key 1 always has: the setting can be the name of a file which holds the secret
      secret = GrouperClientUtils.readFromFileIfFileUtf8(value, false);
    }
    if (trimWhitespace) {
      secret = GrouperClientUtils.trim(secret);
    }
    return secret;
  }

  /**
   * @param value
   * @return the instant
   * @throws RuntimeException if the value is not exactly yyyy-MM-ddTHH:mm:ssZ (UTC) or not a real time
   */
  public static Instant parseTimestamp(String value) {
    String trimmed = GrouperClientUtils.trimToEmpty(value);
    if (!TIMESTAMP_PATTERN.matcher(trimmed).matches()) {
      throw new RuntimeException("'" + trimmed + "' must be a UTC time in exactly the format yyyy-MM-ddTHH:mm:ssZ, "
          + "e.g. 2027-01-15T05:00:00Z");
    }
    try {
      return Instant.parse(trimmed);
    } catch (DateTimeParseException dtpe) {
      throw new RuntimeException("'" + trimmed + "' is not a valid time, e.g. 2027-01-15T05:00:00Z", dtpe);
    }
  }

  /**
   * @param instant
   * @return the instant in UTC as yyyy-MM-ddTHH:mm:ssZ
   */
  public static String formatTimestamp(Instant instant) {
    return instant == null ? null : instant.truncatedTo(ChronoUnit.SECONDS).toString();
  }

  /**
   * @param secret
   * @return true if the secret is a value from documentation, example config or tests
   */
  public static boolean isExampleSecret(String secret) {
    return secret != null && EXAMPLE_SECRETS.contains(secret);
  }

  /**
   * Checks that a key 2+ is a generated key: exactly the output of openssl rand -base64 32, and the 32 bytes look
   * random.  Each byte check is set so a truly random key fails it about once in a billion or less:
   * <ul>
   *   <li>at least 20 distinct byte values</li>
   *   <li>between 80 and 176 one bits</li>
   *   <li>fewer than 29 printable ASCII bytes (a typed password run through base64 is mostly printable)</li>
   *   <li>the longest run of the same bit is under 40</li>
   *   <li>no 6 byte sequence appears twice</li>
   *   <li>not an example value</li>
   * </ul>
   * These catch typed and patterned values.  A hash of a weak password cannot be told apart from random by any
   * test, so generate keys, do not make them.
   * @param secret
   * @return why it is not a generated key, or null if it is one
   */
  public static String generatedKeyProblem(String secret) {
    String notGenerated = "it must be exactly the output of openssl rand -base64 32 (44 Base64 characters ending in =)";
    if (secret == null || !GENERATED_KEY_PATTERN.matcher(secret).matches()) {
      return notGenerated;
    }
    byte[] bytes = null;
    try {
      bytes = Base64.getDecoder().decode(secret);
    } catch (IllegalArgumentException iae) {
      return notGenerated;
    }
    if (bytes.length != 32 || !Base64.getEncoder().encodeToString(bytes).equals(secret)) {
      return notGenerated;
    }
    if (isExampleSecret(secret)) {
      return "it is an example value";
    }

    boolean[] seen = new boolean[256];
    int distinct = 0;
    int ones = 0;
    int printable = 0;
    for (byte b : bytes) {
      int unsigned = b & 0xff;
      if (!seen[unsigned]) {
        seen[unsigned] = true;
        distinct++;
      }
      ones += Integer.bitCount(unsigned);
      if (unsigned >= 0x20 && unsigned <= 0x7e) {
        printable++;
      }
    }
    if (distinct < 20) {
      return "it has only " + distinct + " distinct byte values, a random key has about 30";
    }
    if (ones < 80 || ones > 176) {
      return "it has " + ones + " one bits of 256, a random key has about 128";
    }
    if (printable >= 29) {
      return "it is mostly printable text, e.g. a password run through base64";
    }

    int longestRun = 0;
    int run = 0;
    int previousBit = -1;
    for (byte b : bytes) {
      for (int bitIndex = 7; bitIndex >= 0; bitIndex--) {
        int bit = (b >> bitIndex) & 1;
        run = bit == previousBit ? run + 1 : 1;
        previousBit = bit;
        if (run > longestRun) {
          longestRun = run;
        }
      }
    }
    if (longestRun >= 40) {
      return "it has " + longestRun + " of the same bit in a row";
    }

    Set<String> sequences = new HashSet<String>();
    for (int i = 0; i + 6 <= bytes.length; i++) {
      String sequence = Base64.getEncoder().encodeToString(Arrays.copyOfRange(bytes, i, i + 6));
      if (!sequences.add(sequence)) {
        return "it repeats a 6 byte sequence";
      }
    }
    return null;
  }

  /**
   * @return a new random key for encrypt.key.N: 32 bytes from SecureRandom, Base64, the same shape as
   * openssl rand -base64 32
   */
  public static String generateKey() {
    while (true) {
      byte[] bytes = new byte[32];
      secureRandom.nextBytes(bytes);
      String key = Base64.getEncoder().encodeToString(bytes);
      // a random key fails the checks about twice in a billion, roll again if so
      if (generatedKeyProblem(key) == null) {
        return key;
      }
    }
  }

  /**
   * @param secret
   * @return the m2 key for a secret, derived once per JVM
   */
  static SecretKeySpec derivedM2Key(String secret) {
    String cacheKey = sha256Hex(secret);
    SecretKeySpec key = derivedM2KeyCache.get(cacheKey);
    if (key == null) {
      key = MorphFormatM2.deriveKey(secret);
      derivedM2KeyCache.put(cacheKey, key);
    }
    return key;
  }

  /**
   * @param input
   * @return lower case hex SHA-256 of the UTF-8 bytes
   */
  private static String sha256Hex(String input) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
      StringBuilder result = new StringBuilder();
      for (byte b : digest) {
        result.append(String.format("%02x", b));
      }
      return result.toString();
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  /**
   * @return every configured key, lowest number first
   */
  public List<MorphKey> keys() {
    return new ArrayList<MorphKey>(this.keys.values());
  }

  /**
   * @param keyNumber
   * @return the key, or null if not configured
   */
  public MorphKey key(int keyNumber) {
    return this.keys.get(keyNumber);
  }

  /**
   * @return the highest key number configured
   */
  public int highestKeyNumber() {
    return this.keys.lastKey();
  }

  /**
   * @param now
   * @return the key which encrypts at that time: the highest numbered key whose start timestamp has passed and
   * which is not retired, or null if none (only before a new install's first key starts)
   */
  public MorphKey encryptingKey(Instant now) {
    for (MorphKey morphKey : this.keys.descendingMap().values()) {
      if (morphKey.isStarted(now) && !morphKey.isRetired(now)) {
        return morphKey;
      }
    }
    return null;
  }

  /**
   * @return the key which encrypts now, see {@link #encryptingKey(Instant)}
   */
  public MorphKey encryptingKey() {
    return this.encryptingKey(Instant.now());
  }

  /**
   * @return when key 1 and the original format retire: 60 days after the first key 2+ starts, or key 1's
   * retire timestamp if earlier.  Null if no key 2+ is configured.  Set whether or not key 1 is configured, since
   * grouperClient values use key 1 too
   */
  public Instant originalFormatRetireTimestamp() {
    MorphKey key1 = this.keys.get(1);
    if (key1 != null) {
      return key1.getRetireTimestamp();
    }
    Instant result = null;
    for (MorphKey morphKey : this.keys.values()) {
      Instant retires = morphKey.getEncryptStartTimestamp().plus(RETIRE_AFTER_DAYS, ChronoUnit.DAYS);
      if (result == null || retires.isBefore(result)) {
        result = retires;
      }
    }
    return result;
  }

  /**
   * @param now
   * @return true if the original format is retired at that time, so a value not in m2 is plain text
   */
  public boolean isOriginalFormatRetired(Instant now) {
    Instant retire = this.originalFormatRetireTimestamp();
    return retire != null && !now.isBefore(retire);
  }

  /**
   * @return encrypt.rotateAfterDays: the newest key should be replaced after this many days (a reminder only),
   * less than 1 means off
   */
  public int getRotateAfterDays() {
    return this.rotateAfterDays;
  }

  /**
   * @param now
   * @return true if the encrypting key is a key 2+ which started more than encrypt.rotateAfterDays ago
   */
  public boolean isRotationDue(Instant now) {
    if (this.rotateAfterDays < 1) {
      return false;
    }
    MorphKey encryptingKey = this.encryptingKey(now);
    if (encryptingKey == null || encryptingKey.getEncryptStartTimestamp() == null) {
      return false;
    }
    return encryptingKey.getEncryptStartTimestamp().plus(this.rotateAfterDays, ChronoUnit.DAYS).isBefore(now);
  }

  /**
   * @return problems which did not stop the keys loading, e.g. settings which are no longer used
   */
  public List<String> getWarnings() {
    return this.warnings;
  }
}
