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
import edu.internet2.middleware.morphString.MorphKeys;
import edu.internet2.middleware.morphString.MorphStringConfig;
import junit.textui.TestRunner;

/**
 * tests for {@link MorphStringEncryptionConfigurationCheck}.  Drives the check with values rather than
 * changing the morphString keys of the JVM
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
   * a long secret which is not an example: nothing to report
   */
  public void testStrongSecretNoFinding() {
    List<ConfigurationCheckResult> results = new MorphStringEncryptionConfigurationCheck().checkValues(24, false);
    assertEquals("expected no findings but got " + results, 0, results.size());
  }

  /**
   * an example secret is an error, and the secret is not put in the finding
   */
  public void testExampleSecretError() {
    List<ConfigurationCheckResult> results = new MorphStringEncryptionConfigurationCheck().checkValues(8, true);
    assertEquals("expected one finding but got " + results, 1, results.size());
    ConfigurationCheckResult result = findingFor(results, Morph.ENCRYPT_KEY);
    assertNotNull(result);
    assertEquals(ConfigurationCheckSeverity.ERROR, result.getSeverity());
    assertNull(result.getCurrentValue());
  }

  /**
   * a short secret is a warning
   */
  public void testShortSecretWarning() {
    List<ConfigurationCheckResult> results = new MorphStringEncryptionConfigurationCheck().checkValues(8, false);
    ConfigurationCheckResult result = findingFor(results, Morph.ENCRYPT_KEY);
    assertNotNull("expected a finding but got " + results, result);
    assertEquals(ConfigurationCheckSeverity.WARNING, result.getSeverity());
    assertNull(result.getCurrentValue());
  }

  /**
   * no key 1 configured is not reported here
   */
  public void testNoSecretNoSecretFinding() {
    List<ConfigurationCheckResult> results = new MorphStringEncryptionConfigurationCheck().checkValues(0, false);
    assertNull(findingFor(results, Morph.ENCRYPT_KEY));
  }

  /**
   * the check is registered with the engine (the test config's key 1 is an example value, so it reports)
   */
  public void testRegisteredWithEngine() {
    MorphStringConfig.retrieveConfig().propertiesOverrideMap().put(Morph.ENCRYPT_KEY, "abcd1234");
    MorphKeys.clearCache();
    try {
      boolean found = false;
      for (ConfigurationCheckResult result : GrouperConfigurationCheckEngine.checkConfiguration()) {
        if ("morphStringEncryption".equals(result.getCheckName())) {
          found = true;
        }
      }
      assertTrue("expected a morphStringEncryption finding from the engine", found);
    } finally {
      MorphStringConfig.retrieveConfig().propertiesOverrideMap().remove(Morph.ENCRYPT_KEY);
      MorphKeys.clearCache();
    }
  }

}
