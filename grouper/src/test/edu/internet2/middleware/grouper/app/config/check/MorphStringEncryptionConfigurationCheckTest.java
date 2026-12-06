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
package edu.internet2.middleware.grouper.app.config.check;

import java.util.List;

import edu.internet2.middleware.grouper.app.config.check.morphString.MorphStringEncryptionConfigurationCheck;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.morphString.Morph;
import edu.internet2.middleware.morphString.MorphStringConfig;
import junit.textui.TestRunner;

/**
 * tests for {@link MorphStringEncryptionConfigurationCheck}.  Drives the check with values rather than
 * changing the morphString secret of the JVM, which thread local Crypto objects keep
 */
public class MorphStringEncryptionConfigurationCheckTest extends GrouperTest {

  /**
   *
   */
  public MorphStringEncryptionConfigurationCheckTest() {
    super();
  }

  /**
   * @param name
   */
  public MorphStringEncryptionConfigurationCheckTest(String name) {
    super(name);
  }

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new MorphStringEncryptionConfigurationCheckTest("testExampleSecretError"));
  }

  /** a strong secret */
  private static final String STRONG_SECRET = "q8Zr2LkW0vTn5YbH3sJd7FgP";

  /**
   * @param results
   * @param propertyName
   * @return the finding for the property, or null
   */
  private static ConfigurationCheckResult findingFor(List<ConfigurationCheckResult> results, String propertyName) {
    for (ConfigurationCheckResult result : results) {
      if (propertyName.equals(result.getPropertyName())) {
        return result;
      }
    }
    return null;
  }

  /**
   * strong secret and format 2: nothing to report
   */
  public void testStrongSecretFormat2NoFinding() {
    List<ConfigurationCheckResult> results = new MorphStringEncryptionConfigurationCheck().checkValues(STRONG_SECRET, 2, null);
    assertEquals("expected no findings but got " + results, 0, results.size());
  }

  /**
   * an example secret is an error, and the secret is not put in the finding
   */
  public void testExampleSecretError() {
    List<ConfigurationCheckResult> results = new MorphStringEncryptionConfigurationCheck().checkValues("abcd1234", 2, null);
    assertEquals("expected one finding but got " + results, 1, results.size());
    ConfigurationCheckResult result = findingFor(results, Morph.ENCRYPT_KEY);
    assertNotNull(result);
    assertEquals(ConfigurationCheckSeverity.ERROR, result.getSeverity());
    assertNull(result.getCurrentValue());
    assertFalse(result.getMessage().contains("abcd1234"));
    assertFalse(result.getRecommendation().contains("abcd1234"));
  }

  /**
   * a short secret is a warning
   */
  public void testShortSecretWarning() {
    List<ConfigurationCheckResult> results = new MorphStringEncryptionConfigurationCheck().checkValues("Xk29fjQp", 2, null);
    ConfigurationCheckResult result = findingFor(results, Morph.ENCRYPT_KEY);
    assertNotNull("expected a finding but got " + results, result);
    assertEquals(ConfigurationCheckSeverity.WARNING, result.getSeverity());
    assertNull(result.getCurrentValue());
    assertFalse(result.getMessage().contains("Xk29fjQp"));
  }

  /**
   * no secret configured is not reported here
   */
  public void testNoSecretNoSecretFinding() {
    List<ConfigurationCheckResult> results = new MorphStringEncryptionConfigurationCheck().checkValues(null, 2, null);
    assertNull(findingFor(results, Morph.ENCRYPT_KEY));
  }

  /**
   * the original format is a warning
   */
  public void testWriteVersion1Warning() {
    List<ConfigurationCheckResult> results = new MorphStringEncryptionConfigurationCheck().checkValues(STRONG_SECRET, 1, null);
    assertEquals("expected one finding but got " + results, 1, results.size());
    ConfigurationCheckResult result = findingFor(results, Morph.WRITE_VERSION);
    assertNotNull(result);
    assertEquals(ConfigurationCheckSeverity.WARNING, result.getSeverity());
  }

  /**
   * a write version other than 1 or 2 makes encrypting fail, so it is an error
   */
  public void testWriteVersionInvalidError() {
    List<ConfigurationCheckResult> results = new MorphStringEncryptionConfigurationCheck().checkValues(STRONG_SECRET, 3, null);
    ConfigurationCheckResult result = findingFor(results, Morph.WRITE_VERSION);
    assertNotNull("expected a finding but got " + results, result);
    assertEquals(ConfigurationCheckSeverity.ERROR, result.getSeverity());
  }

  /**
   * a write version which cannot be read is an error
   */
  public void testWriteVersionUnreadableError() {
    List<ConfigurationCheckResult> results = new MorphStringEncryptionConfigurationCheck().checkValues(STRONG_SECRET, null, "not an integer");
    ConfigurationCheckResult result = findingFor(results, Morph.WRITE_VERSION);
    assertNotNull("expected a finding but got " + results, result);
    assertEquals(ConfigurationCheckSeverity.ERROR, result.getSeverity());
    assertTrue(result.getMessage().contains("not an integer"));
  }

  /**
   * the check is registered with the engine
   */
  public void testRegisteredWithEngine() {
    // format 1 always gives the write version warning, whatever the secret is
    MorphStringConfig.retrieveConfig().propertiesOverrideMap().put(Morph.WRITE_VERSION, "1");
    try {
      boolean found = false;
      for (ConfigurationCheckResult result : GrouperConfigurationCheckEngine.checkConfiguration()) {
        if ("morphStringEncryption".equals(result.getCheckName())) {
          found = true;
        }
      }
      assertTrue("expected a morphStringEncryption finding from the engine", found);
    } finally {
      MorphStringConfig.retrieveConfig().propertiesOverrideMap().remove(Morph.WRITE_VERSION);
    }
  }

}
