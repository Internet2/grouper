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
package edu.internet2.middleware.grouper.app.morphString;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.app.config.check.ConfigurationCheckSeverity;
import edu.internet2.middleware.grouper.authentication.GrouperOAuthClient;
import edu.internet2.middleware.grouper.authentication.GrouperOAuthStore;
import edu.internet2.middleware.grouper.authentication.GrouperPassword;
import edu.internet2.middleware.grouper.cfg.GrouperHibernateConfig;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.j2ee.Authentication;
import edu.internet2.middleware.grouper.util.rijndael.MorphTestKeys;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.morphString.Morph;
import edu.internet2.middleware.morphString.MorphKeys;
import junit.textui.TestRunner;

/**
 * The stored text of a password or secret in the original format is never itself accepted after key 1 retires:
 * password overrides in grouper.hibernate.properties, and OAuth client secrets
 */
public class MorphStringPasswordOverrideTest extends GrouperTest {

  /** a key 1 which is not an example value */
  private static final String KEY_1 = "x8Hq2LmP0vZr7TnW4";

  /** start of the test users, each test uses its own users since good logins can be cached */
  private static final String USER_PREFIX = "junitOverride";

  /** client id of the test OAuth client */
  private static final String CLIENT_ID = "junitMorphOAuthClient";

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(MorphStringPasswordOverrideTest.class);
  }

  /**
   * @param name
   */
  public MorphStringPasswordOverrideTest(String name) {
    super(name);
  }

  /**
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#setUp()
   */
  @Override
  protected void setUp() {
    super.setUp();
    GrouperSession.startRootSession();
    MorphTestKeys.assignKey1(KEY_1);
    cleanUp();
  }

  /**
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#tearDown()
   */
  @Override
  protected void tearDown() {
    cleanUp();
    MorphTestKeys.removeKeys();
    super.tearDown();
  }

  /**
   * take out the test settings and the test client
   */
  private static void cleanUp() {
    MorphTestKeys.deleteKeyCheckRows();
    Map<String, String> overrideMap = GrouperHibernateConfig.retrieveConfig().propertiesOverrideMap();
    for (String configKey : new ArrayList<String>(overrideMap.keySet())) {
      if (configKey.contains(USER_PREFIX)) {
        overrideMap.remove(configKey);
      }
    }
    new GcDbAccess().sql("delete from grouper_oauth_client where client_id = ?").addBindVar(CLIENT_ID).executeSql();
  }

  /**
   * @param user
   * @return setting name
   */
  private static String configKey(String user) {
    return "grouperPasswordConfigOverride_WS_" + USER_PREFIX + user + "_pass";
  }

  /**
   * @param user
   * @param configuredValue
   */
  private static void assignOverride(String user, String configuredValue) {
    GrouperHibernateConfig.retrieveConfig().propertiesOverrideMap().put(configKey(user), configuredValue);
  }

  /**
   * @param user
   * @param password
   * @return true if the login works
   */
  private static boolean login(String user, String password) {
    String header = "Basic " + Base64.getEncoder().encodeToString(
        (USER_PREFIX + user + ":" + password).getBytes(StandardCharsets.UTF_8));
    return new Authentication().authenticate(header, GrouperPassword.Application.WS, "127.0.0.1");
  }

  /**
   * while key 1 is in use: no prefix works as before (plain text, or the original format), and the prefixes work
   */
  public void testKey1InUse() {
    assignOverride("A1", "abnf234");
    assertTrue(login("A1", "abnf234"));
    assertFalse(login("A1", "wrong"));

    String original = Morph.encrypt("originalPass");
    assertFalse(original, original.startsWith("m2:"));
    assignOverride("A2", original);
    assertTrue(login("A2", "originalPass"));
    assertFalse("the stored text is not the password", login("A2", original));

    assignOverride("A3", "plain:abnf234");
    assertTrue(login("A3", "abnf234"));
    assertFalse(login("A3", "plain:abnf234"));

    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    String m2 = Morph.encrypt("m2Pass");
    assignOverride("A4", m2);
    assertTrue(login("A4", "m2Pass"));
    assertFalse(login("A4", m2));
    // key 1 is still in use
    assignOverride("A5", "abnf234");
    assertTrue(login("A5", "abnf234"));
  }

  /**
   * key 1 retired: a value needs a prefix, and stored original format text is not a password
   */
  public void testKey1Retired() {
    String original = Morph.encrypt("originalPass");
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(MorphKeys.RETIRE_AFTER_DAYS + 1));

    assignOverride("B1", original);
    assertFalse("the stored text is not the password", login("B1", original));
    assertFalse(login("B1", "originalPass"));

    assignOverride("B2", "abnf234");
    assertFalse("no prefix", login("B2", "abnf234"));

    // a generated password has the shape of the original format, with plain: it is not a problem
    String generatedPassword = MorphKeys.generateKey();
    assignOverride("B3", "plain:" + generatedPassword);
    assertTrue(login("B3", generatedPassword));
    assertFalse(login("B3", "wrong"));

    String m2 = Morph.encrypt("m2Pass");
    assignOverride("B4", m2);
    assertTrue(login("B4", "m2Pass"));
    assertFalse(login("B4", m2));

    // nothing after the prefix is not an empty password
    assignOverride("B5", "plain:");
    assertFalse(login("B5", ""));
  }

  /**
   * an m2 value of a key which is not configured is refused, not used as the password
   */
  public void testUnknownKeyRefused() {
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    String unknownKey = Morph.encrypt("m2Pass").replace("m2:2:", "m2:9:");
    assignOverride("C1", unknownKey);
    assertFalse(login("C1", unknownKey));
    assertFalse(login("C1", "m2Pass"));
  }

  /**
   * the settings without a prefix are found and reported, never with a value
   */
  public void testFindings() {
    assignOverride("D1", "abnf234");
    assignOverride("D2", "plain:abnf234");
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    assignOverride("D3", Morph.encrypt("m2Pass"));

    List<String> settings = MorphStringPasswordOverride.findSettingsWithoutPrefix();
    assertTrue(settings.toString(), settings.contains(configKey("D1")));
    assertFalse(settings.toString(), settings.contains(configKey("D2")));
    assertFalse(settings.toString(), settings.contains(configKey("D3")));

    MorphStringFinding finding = MorphStringPasswordOverride.evaluate(MorphKeys.retrieve(), settings, Instant.now()).get(0);
    assertEquals(ConfigurationCheckSeverity.WARNING, finding.getSeverity());
    assertTrue(finding.getMessage(), finding.getMessage().contains(configKey("D1")));
    assertFalse(finding.getMessage(), finding.getMessage().contains("abnf234"));

    // key 1 retires within 14 days
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(MorphKeys.RETIRE_AFTER_DAYS - 5));
    finding = MorphStringPasswordOverride.evaluate(MorphKeys.retrieve(), settings, Instant.now()).get(0);
    assertEquals(ConfigurationCheckSeverity.ERROR, finding.getSeverity());

    // key 1 retired
    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(MorphKeys.RETIRE_AFTER_DAYS + 1));
    finding = MorphStringPasswordOverride.evaluate(MorphKeys.retrieve(), settings, Instant.now()).get(0);
    assertEquals(ConfigurationCheckSeverity.ERROR, finding.getSeverity());
    assertTrue(finding.getMessage(), finding.getMessage().contains("are refused, since"));

    assertEquals(0, MorphStringPasswordOverride.evaluate(MorphKeys.retrieve(), new ArrayList<String>(), Instant.now()).size());
  }

  /**
   * an OAuth client secret: encrypted, or a clear one as Grouper generates them.  Stored original format text is
   * not a secret after key 1 retires
   */
  public void testOAuthClientSecret() {
    String secret = GrouperOAuthStore.generateId();
    String original = Morph.encrypt(secret);
    GrouperOAuthClient client = new GrouperOAuthClient();
    client.setClientId(CLIENT_ID);

    client.setClientSecret(original);
    assertTrue(GrouperOAuthStore.clientSecretMatches(client, secret));
    assertFalse(GrouperOAuthStore.clientSecretMatches(client, original));

    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(MorphKeys.RETIRE_AFTER_DAYS + 1));
    assertFalse("the stored text is not the secret", GrouperOAuthStore.clientSecretMatches(client, original));
    assertFalse(GrouperOAuthStore.clientSecretMatches(client, secret));

    String m2 = Morph.encrypt(secret);
    client.setClientSecret(m2);
    assertTrue(GrouperOAuthStore.clientSecretMatches(client, secret));
    assertFalse(GrouperOAuthStore.clientSecretMatches(client, m2));

    // an old row with a clear secret
    client.setClientSecret(secret);
    assertTrue(GrouperOAuthStore.clientSecretMatches(client, secret));
    assertFalse(GrouperOAuthStore.clientSecretMatches(client, GrouperOAuthStore.generateId()));
  }

  /**
   * the daemon encrypts a clear OAuth client secret once a key 2 encrypts, and lists the client
   */
  public void testDaemonEncryptsClearOAuthSecret() {
    String secret = GrouperOAuthStore.generateId();
    GrouperOAuthClient client = new GrouperOAuthClient();
    client.setClientId(CLIENT_ID);
    client.setClientName("junit");
    client.setRedirectUrisDb("https://localhost/callback");
    client.setRegisteredMicros(System.currentTimeMillis() * 1000L);
    client.setClientSecret(secret);
    new GcDbAccess().storeToDatabase(client);

    // key 1 only: listed, not written
    MorphStringReencrypt morphStringReencrypt = new MorphStringReencrypt();
    morphStringReencrypt.reencrypt();
    assertTrue(morphStringReencrypt.count("oauthSecretsInPlainText") >= 1);
    assertEquals(secret, GrouperOAuthStore.retrieveClient(CLIENT_ID).getClientSecret());

    MorphTestKeys.assignNewKey(2, MorphTestKeys.daysAgo(1));
    String report = new MorphStringReencrypt().reencrypt();
    assertTrue(report, report.contains(CLIENT_ID));
    assertFalse(report, report.contains(secret));
    client = GrouperOAuthStore.retrieveClient(CLIENT_ID);
    assertTrue(client.getClientSecret(), client.getClientSecret().startsWith("m2:2:"));
    assertTrue(GrouperOAuthStore.clientSecretMatches(client, secret));
  }
}
