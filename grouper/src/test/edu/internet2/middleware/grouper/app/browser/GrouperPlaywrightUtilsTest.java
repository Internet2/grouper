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
package edu.internet2.middleware.grouper.app.browser;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import junit.framework.TestCase;
import junit.textui.TestRunner;

/**
 * GRP-7643: environment variables for the Playwright driver from grouper.properties.  No database or browser is needed
 */
public class GrouperPlaywrightUtilsTest extends TestCase {

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GrouperPlaywrightUtilsTest("testDefaults"));
  }

  /**
   * @param name
   */
  public GrouperPlaywrightUtilsTest(String name) {
    super(name);
  }

  /** config keys this test overrode, removed in tearDown */
  private Set<String> overriddenKeys = new LinkedHashSet<String>();

  @Override
  protected void tearDown() throws Exception {
    for (String key : this.overriddenKeys) {
      GrouperConfig.retrieveConfig().propertiesOverrideMap().remove(key);
    }
    super.tearDown();
  }

  /**
   * @param variableName environment variable name
   * @param value config value
   */
  private void overrideEnv(String variableName, String value) {
    String key = GrouperPlaywrightUtils.ENV_CONFIG_PREFIX + variableName;
    this.overriddenKeys.add(key);
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put(key, value);
  }

  /**
   * the defaults in grouper.base.properties quiet the unsupported OS, missing host libraries, and node warnings
   */
  public void testDefaults() {
    Map<String, String> env = GrouperPlaywrightUtils.retrievePlaywrightEnv(null);
    assertEquals("silent", env.get("npm_config_loglevel"));
    assertEquals("1", env.get("PLAYWRIGHT_SKIP_VALIDATE_HOST_REQUIREMENTS"));
    assertEquals("1", env.get("NODE_NO_WARNINGS"));
  }

  /**
   * a blank value does not pass the variable, and other variables can be configured
   */
  public void testBlankAndOtherVariables() {
    overrideEnv("npm_config_loglevel", "");
    overrideEnv("PLAYWRIGHT_BROWSERS_PATH", "/opt/ms-playwright");
    overrideEnv("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1");

    Map<String, String> env = GrouperPlaywrightUtils.retrievePlaywrightEnv(null);
    assertFalse(env.toString(), env.containsKey("npm_config_loglevel"));
    assertEquals("/opt/ms-playwright", env.get("PLAYWRIGHT_BROWSERS_PATH"));
    assertEquals("1", env.get("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD"));
    assertEquals("1", env.get("PLAYWRIGHT_SKIP_VALIDATE_HOST_REQUIREMENTS"));
  }

  /**
   * variables from the caller override configured ones, and a null value does not pass a configured one
   */
  public void testExtraEnv() {
    overrideEnv("PLAYWRIGHT_BROWSERS_PATH", "/opt/ms-playwright");

    Map<String, String> extraEnv = new HashMap<String, String>();
    extraEnv.put("PLAYWRIGHT_BROWSERS_PATH", "/tmp/browsers");
    extraEnv.put("NODE_NO_WARNINGS", null);
    extraEnv.put("DEBUG", "pw:browser");

    Map<String, String> env = GrouperPlaywrightUtils.retrievePlaywrightEnv(extraEnv);
    assertEquals("/tmp/browsers", env.get("PLAYWRIGHT_BROWSERS_PATH"));
    assertFalse(env.toString(), env.containsKey("NODE_NO_WARNINGS"));
    assertEquals("pw:browser", env.get("DEBUG"));
    assertEquals("silent", env.get("npm_config_loglevel"));
  }

}
