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
package edu.internet2.middleware.grouper.util.rijndael;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import edu.internet2.middleware.grouperClient.util.GrouperClientUtils;
import edu.internet2.middleware.morphString.MorphFormat;
import edu.internet2.middleware.morphString.MorphKey;
import edu.internet2.middleware.morphString.MorphKeys;
import junit.framework.TestCase;
import junit.textui.TestRunner;

/**
 * tests for {@link MorphKeys}: which key encrypts, start timestamps, retirement, generated key checks.  Builds
 * keys from given values, so it does not touch the JVM's keys or need a database
 */
public class MorphKeysTest extends TestCase {

  /**
   * @param name
   */
  public MorphKeysTest(String name) {
    super(name);
  }

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new MorphKeysTest("testRetirement"));
  }

  /** a fixed now for the tests */
  private static final Instant NOW = Instant.parse("2027-03-01T12:00:00Z");

  /** key 1 secret */
  private static final String KEY_1 = "q8Zr2LkW0vTn5YbH3sJd";

  /**
   * @param days
   * @return NOW minus days
   */
  private static String daysAgo(int days) {
    return MorphKeys.formatTimestamp(NOW.minus(days, ChronoUnit.DAYS));
  }

  /**
   * @param config
   * @return the keys, no env vars
   */
  private static MorphKeys build(Map<String, String> config) {
    return MorphKeys.build(config, new HashMap<String, String>(), NOW);
  }

  /**
   * @param config
   * @param expectedInMessage
   */
  private static void assertBuildFails(Map<String, String> config, String expectedInMessage) {
    try {
      build(config);
      fail("expected the keys not to load: " + expectedInMessage);
    } catch (RuntimeException re) {
      assertTrue(re.getMessage(), re.getMessage().contains(expectedInMessage));
    }
  }

  /**
   * @param config
   * @param keyNumber
   * @param start
   * @return the new secret
   */
  private static String putKey(Map<String, String> config, int keyNumber, String start) {
    String secret = MorphKeys.generateKey();
    config.put("encrypt.key." + keyNumber, secret);
    if (start != null) {
      config.put("encrypt.key." + keyNumber + ".encryptStartTimestamp", start);
    }
    return secret;
  }

  /**
   * only key 1: it encrypts in the original format and nothing retires
   */
  public void testOnlyKey1() {
    Map<String, String> config = new TreeMap<String, String>();
    config.put("encrypt.key", KEY_1);
    MorphKeys morphKeys = build(config);
    MorphKey encryptingKey = morphKeys.encryptingKey(NOW);
    assertEquals(1, encryptingKey.getNumber());
    assertEquals(MorphFormat.ORIGINAL, encryptingKey.getFormat());
    assertNull(morphKeys.originalFormatRetireTimestamp());
    assertFalse(morphKeys.isOriginalFormatRetired(NOW));
    assertFalse(morphKeys.isRotationDue(NOW));
  }

  /**
   * whitespace around key 1 is part of the secret only if encrypt.trimWhitespaceFromMorphSecretFile is false, whether
   * encrypt.key is what was read from the file in env var GROUPER_MORPHSTRING_ENCRYPT_KEY_FILE, or is a file name
   * @throws Exception
   */
  public void testKey1Whitespace() throws Exception {
    File keyFile = File.createTempFile("morphKeysTest", ".txt");
    try {
      GrouperClientUtils.saveStringIntoFile(keyFile, KEY_1 + "\n");
      for (String encryptKey : new String[] {KEY_1 + "\n", keyFile.getAbsolutePath()}) {
        Map<String, String> config = new TreeMap<String, String>();
        config.put("encrypt.key", encryptKey);

        // trimmed by default
        assertEquals(KEY_1.length(), build(config).key(1).secretLength());
        config.put("encrypt.trimWhitespaceFromMorphSecretFile", "true");
        assertEquals(KEY_1.length(), build(config).key(1).secretLength());

        config.put("encrypt.trimWhitespaceFromMorphSecretFile", "false");
        // the newline is part of the secret
        assertEquals(KEY_1.length() + 1, build(config).key(1).secretLength());
      }

      // only whitespace is not a key
      Map<String, String> config = new TreeMap<String, String>();
      config.put("encrypt.key", " \n");
      config.put("encrypt.trimWhitespaceFromMorphSecretFile", "false");
      try {
        build(config);
        fail("expected no keys to fail");
      } catch (MorphKeys.MorphKeysNotConfiguredException mknce) {
        // good
      }
    } finally {
      keyFile.delete();
    }
  }

  /**
   * no key at all does not load, and says so with its own exception
   */
  public void testNoKeys() {
    try {
      build(new TreeMap<String, String>());
      fail("expected no keys to fail");
    } catch (MorphKeys.MorphKeysNotConfiguredException mknce) {
      assertTrue(mknce.getMessage(), mknce.getMessage().contains("openssl rand -base64 32"));
    }
  }

  /**
   * key 2 whose start has passed encrypts in m2; key 1 still decrypts until 60 days after key 2 starts
   */
  public void testKey2Encrypts() {
    Map<String, String> config = new TreeMap<String, String>();
    config.put("encrypt.key", KEY_1);
    putKey(config, 2, daysAgo(10));
    MorphKeys morphKeys = build(config);
    MorphKey encryptingKey = morphKeys.encryptingKey(NOW);
    assertEquals(2, encryptingKey.getNumber());
    assertEquals(MorphFormat.M2, encryptingKey.getFormat());
    assertEquals(NOW.plus(50, ChronoUnit.DAYS), morphKeys.originalFormatRetireTimestamp());
    assertFalse(morphKeys.key(1).isRetired(NOW));
    assertFalse(morphKeys.isOriginalFormatRetired(NOW));
    assertNull(morphKeys.key(2).getRetireTimestamp());
  }

  /**
   * a key before its start timestamp is loaded (so it decrypts) but does not encrypt
   */
  public void testKeyBeforeStartDoesNotEncrypt() {
    Map<String, String> config = new TreeMap<String, String>();
    config.put("encrypt.key", KEY_1);
    putKey(config, 2, MorphKeys.formatTimestamp(NOW.plus(23, ChronoUnit.HOURS)));
    MorphKeys morphKeys = build(config);
    assertNotNull(morphKeys.key(2));
    assertEquals(1, morphKeys.encryptingKey(NOW).getNumber());
    assertEquals(2, morphKeys.encryptingKey(NOW.plus(1, ChronoUnit.DAYS)).getNumber());
  }

  /**
   * a new install with key 2 only, start not passed yet: nothing encrypts until it starts
   */
  public void testNothingEncryptsBeforeFirstStart() {
    Map<String, String> config = new TreeMap<String, String>();
    putKey(config, 2, MorphKeys.formatTimestamp(NOW.plus(1, ChronoUnit.HOURS)));
    MorphKeys morphKeys = build(config);
    assertNull(morphKeys.encryptingKey(NOW));
  }

  /**
   * start timestamp rules: required, exact UTC format, a real time, at most 24 hours ahead
   */
  public void testStartTimestampRules() {
    Map<String, String> config = new TreeMap<String, String>();
    putKey(config, 2, null);
    assertBuildFails(config, "needs a start timestamp");

    for (String bad : new String[] {"2027-01-15 05:00:00", "2027-01-15T05:00:00.000Z", "2027-01-15T05:00:00+01:00",
        "2027-01-15T05:00Z", "15/01/2027"}) {
      config.put("encrypt.key.2.encryptStartTimestamp", bad);
      assertBuildFails(config, "yyyy-MM-ddTHH:mm:ssZ");
    }

    config.put("encrypt.key.2.encryptStartTimestamp", "2027-13-01T00:00:00Z");
    assertBuildFails(config, "not a valid time");

    config.put("encrypt.key.2.encryptStartTimestamp", MorphKeys.formatTimestamp(NOW.plus(25, ChronoUnit.HOURS)));
    assertBuildFails(config, "more than 24 hours in the future");

    config.put("encrypt.key.2.encryptStartTimestamp", MorphKeys.formatTimestamp(NOW.plus(24, ChronoUnit.HOURS)));
    build(config);

    config.put("encrypt.key.2.encryptStartTimestamp", "2001-01-01T00:00:00Z");
    build(config);
  }

  /**
   * once a higher key has encrypted for 60 days every lower key retires; the encrypting key moves up
   */
  public void testRetirement() {
    Map<String, String> config = new TreeMap<String, String>();
    config.put("encrypt.key", KEY_1);
    putKey(config, 2, daysAgo(100));
    putKey(config, 3, daysAgo(61));
    putKey(config, 4, daysAgo(5));
    MorphKeys morphKeys = build(config);

    assertTrue(morphKeys.key(1).isRetired(NOW));
    assertTrue(morphKeys.isOriginalFormatRetired(NOW));
    assertTrue(morphKeys.key(2).isRetired(NOW));
    assertEquals(NOW.minus(1, ChronoUnit.DAYS), morphKeys.key(2).getRetireTimestamp());
    assertFalse(morphKeys.key(3).isRetired(NOW));
    assertEquals(NOW.plus(55, ChronoUnit.DAYS), morphKeys.key(3).getRetireTimestamp());
    assertEquals(4, morphKeys.encryptingKey(NOW).getNumber());
    assertNull(morphKeys.key(4).getRetireTimestamp());
  }

  /**
   * key numbers can skip, retirement uses the next higher key whatever its number
   */
  public void testRetirementWithGap() {
    Map<String, String> config = new TreeMap<String, String>();
    putKey(config, 2, daysAgo(100));
    putKey(config, 5, daysAgo(10));
    MorphKeys morphKeys = build(config);
    assertEquals(NOW.plus(50, ChronoUnit.DAYS), morphKeys.key(2).getRetireTimestamp());
    assertEquals(5, morphKeys.encryptingKey(NOW).getNumber());
    // no key 1 configured: the original format still retires on the same schedule (grouperClient values)
    assertEquals(NOW.minus(40, ChronoUnit.DAYS), morphKeys.originalFormatRetireTimestamp());
  }

  /**
   * a retire timestamp can retire a key early, not later, not the newest key, and not before the next key starts
   */
  public void testEarlyRetire() {
    Map<String, String> config = new TreeMap<String, String>();
    config.put("encrypt.key", KEY_1);
    putKey(config, 2, daysAgo(10));
    config.put("encrypt.key.retireTimestamp", daysAgo(1));
    MorphKeys morphKeys = build(config);
    assertTrue(morphKeys.key(1).isRetired(NOW));
    assertTrue(morphKeys.isOriginalFormatRetired(NOW));

    config.put("encrypt.key.retireTimestamp", MorphKeys.formatTimestamp(NOW.plus(51, ChronoUnit.DAYS)));
    assertBuildFails(config, "can only retire a key early");

    config.put("encrypt.key.retireTimestamp", daysAgo(11));
    assertBuildFails(config, "no key would encrypt");

    config.remove("encrypt.key.retireTimestamp");
    config.put("encrypt.key.2.retireTimestamp", daysAgo(1));
    assertBuildFails(config, "newest key");
  }

  /**
   * keys can come from env vars, a config file setting wins
   */
  public void testEnvVars() {
    Map<String, String> config = new TreeMap<String, String>();
    config.put("encrypt.key", KEY_1);
    Map<String, String> env = new HashMap<String, String>();
    String key3 = MorphKeys.generateKey();
    env.put("GROUPER_MORPHSTRING_ENCRYPT_KEY_3", key3);
    env.put("GROUPER_MORPHSTRING_ENCRYPT_KEY_3_ENCRYPT_START_TIMESTAMP", daysAgo(2));
    // something which is not a key env var is ignored
    env.put("GROUPER_MORPHSTRING_ENCRYPT_KEY_PREVIOUS", "whatever");
    MorphKeys morphKeys = MorphKeys.build(config, env, NOW);
    assertEquals(3, morphKeys.encryptingKey(NOW).getNumber());
    assertEquals("env var GROUPER_MORPHSTRING_ENCRYPT_KEY_3", morphKeys.key(3).getSource());

    putKey(config, 3, daysAgo(1));
    morphKeys = MorphKeys.build(config, env, NOW);
    assertEquals("morphString.properties encrypt.key.3", morphKeys.key(3).getSource());
    assertEquals(NOW.minus(1, ChronoUnit.DAYS), morphKeys.key(3).getEncryptStartTimestamp());
  }

  /**
   * key numbers: key 1 is encrypt.key, no leading zeros, unknown suffixes are errors
   */
  public void testKeyNumberRules() {
    Map<String, String> config = new TreeMap<String, String>();
    config.put("encrypt.key", KEY_1);
    putKey(config, 1, daysAgo(1));
    assertBuildFails(config, "key 1 is encrypt.key");

    config = new TreeMap<String, String>();
    config.put("encrypt.key", KEY_1);
    putKey(config, 2, daysAgo(1));
    config.put("encrypt.key.02", MorphKeys.generateKey());
    assertBuildFails(config, "no leading zero");

    config.remove("encrypt.key.02");
    config.put("encrypt.key.2.somethingElse", "x");
    assertBuildFails(config, "is not a known setting");

    config.remove("encrypt.key.2.somethingElse");
    config.put("encrypt.key.3.encryptStartTimestamp", daysAgo(1));
    assertBuildFails(config, "no key is set");
  }

  /**
   * the same secret cannot be two keys
   */
  public void testDuplicateSecret() {
    Map<String, String> config = new TreeMap<String, String>();
    String key2 = putKey(config, 2, daysAgo(10));
    config.put("encrypt.key.3", key2);
    config.put("encrypt.key.3.encryptStartTimestamp", daysAgo(1));
    assertBuildFails(config, "same secret as key 2");
  }

  /**
   * a key 2+ which is not a generated key does not load, and the error offers a generated key
   */
  public void testNotGeneratedKeyRefused() {
    Map<String, String> config = new TreeMap<String, String>();
    config.put("encrypt.key.2", "mySecretPassword123");
    config.put("encrypt.key.2.encryptStartTimestamp", daysAgo(1));
    assertBuildFails(config, "is not a generated key");
    assertBuildFails(config, "MorphStringGsh.generateKey()");
  }

  /**
   * generated keys always pass
   */
  public void testGenerateKey() {
    for (int i = 0; i < 2000; i++) {
      String key = MorphKeys.generateKey();
      assertEquals(44, key.length());
      assertNull(key, MorphKeys.generatedKeyProblem(key));
    }
  }

  /**
   * each generated key check catches what it is for
   */
  public void testGeneratedKeyChecks() {
    // shape
    assertNotNull(MorphKeys.generatedKeyProblem(null));
    assertNotNull(MorphKeys.generatedKeyProblem("abc"));
    String good = MorphKeys.generateKey();
    assertNotNull(MorphKeys.generatedKeyProblem(good.substring(0, 43)));
    assertNotNull(MorphKeys.generatedKeyProblem(good + " "));
    assertNotNull(MorphKeys.generatedKeyProblem(Base64.getEncoder().encodeToString(new byte[24])));
    assertNotNull(MorphKeys.generatedKeyProblem(Base64.getEncoder().encodeToString(new byte[48])));

    // all zeros
    String problem = MorphKeys.generatedKeyProblem(Base64.getEncoder().encodeToString(new byte[32]));
    assertTrue(problem, problem.contains("distinct byte values"));

    // a typed password run through base64
    problem = MorphKeys.generatedKeyProblem(Base64.getEncoder().encodeToString(
        "aB3dE5gH7jK9mN1pQ2rS4tU6vW8xY0zZ".getBytes(StandardCharsets.UTF_8)));
    assertTrue(problem, problem.contains("printable"));

    // a long run of the same bit
    byte[] bytes = randomBytes(1);
    for (int i = 10; i < 15; i++) {
      bytes[i] = 0;
    }
    problem = MorphKeys.generatedKeyProblem(Base64.getEncoder().encodeToString(bytes));
    assertTrue(problem, problem.contains("same bit"));

    // a repeated 6 byte sequence
    bytes = randomBytes(2);
    System.arraycopy(bytes, 0, bytes, 20, 6);
    problem = MorphKeys.generatedKeyProblem(Base64.getEncoder().encodeToString(bytes));
    assertTrue(problem, problem.contains("repeats"));

    // too few or too many one bits
    bytes = randomBytes(3);
    for (int i = 0; i < 32; i++) {
      bytes[i] = (byte) (bytes[i] | 0xd5);
    }
    problem = MorphKeys.generatedKeyProblem(Base64.getEncoder().encodeToString(bytes));
    assertNotNull(problem);
  }

  /**
   * @param seed
   * @return 32 fixed pseudo random bytes which pass the checks
   */
  private static byte[] randomBytes(long seed) {
    byte[] bytes = new byte[32];
    new Random(seed).nextBytes(bytes);
    assertNull(MorphKeys.generatedKeyProblem(Base64.getEncoder().encodeToString(bytes)));
    return bytes;
  }

  /**
   * encrypt.rotateAfterDays: default 730, a reminder when the encrypting key is older, -1 off
   */
  public void testRotateAfterDays() {
    Map<String, String> config = new TreeMap<String, String>();
    putKey(config, 2, daysAgo(700));
    MorphKeys morphKeys = build(config);
    assertEquals(730, morphKeys.getRotateAfterDays());
    assertFalse(morphKeys.isRotationDue(NOW));

    putKey(config, 2, daysAgo(731));
    assertTrue(build(config).isRotationDue(NOW));

    config.put("encrypt.rotateAfterDays", "-1");
    assertFalse(build(config).isRotationDue(NOW));

    config.put("encrypt.rotateAfterDays", "100");
    assertTrue(build(config).isRotationDue(NOW));

    config.put("encrypt.rotateAfterDays", "two years");
    assertBuildFails(config, "encrypt.rotateAfterDays");
  }

  /**
   * settings which are no longer used are warnings, not errors
   */
  public void testObsoleteSettingsWarn() {
    Map<String, String> config = new TreeMap<String, String>();
    config.put("encrypt.key", KEY_1);
    config.put("encrypt.writeVersion", "2");
    config.put("encrypt.previousKey.0", "something");
    MorphKeys morphKeys = build(config);
    assertEquals(2, morphKeys.getWarnings().size());
    assertEquals(1, morphKeys.encryptingKey(NOW).getNumber());
  }

  /**
   * example secrets are recognized, and facts about a secret never include it
   */
  public void testExampleSecret() {
    Map<String, String> config = new TreeMap<String, String>();
    config.put("encrypt.key", "abcd1234");
    MorphKeys morphKeys = build(config);
    assertTrue(morphKeys.key(1).isExampleSecret());
    assertEquals(8, morphKeys.key(1).secretLength());
    assertFalse(morphKeys.key(1).toString().contains("abcd1234"));
  }

  /**
   * timestamps format back the way they are configured
   */
  public void testTimestampFormat() {
    assertEquals("2027-01-15T05:00:00Z", MorphKeys.formatTimestamp(MorphKeys.parseTimestamp("2027-01-15T05:00:00Z")));
    assertEquals("2027-01-15T05:00:00Z", MorphKeys.formatTimestamp(Instant.parse("2027-01-15T05:00:00.123Z")));
  }
}
