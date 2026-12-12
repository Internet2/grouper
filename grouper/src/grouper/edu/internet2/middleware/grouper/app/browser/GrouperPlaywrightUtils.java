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

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;

import com.microsoft.playwright.Playwright;

import edu.internet2.middleware.grouper.cfg.GrouperConfig;

/**
 * Start Playwright with the driver environment variables from grouper.properties (grouper.playwright.env.*), by default
 * without the unsupported OS and missing host libraries warnings.  The first Playwright start in a JVM installs the driver
 * and decides its environment for the rest of the JVM, so all Grouper code, including GSH templates, should start
 * Playwright with this instead of Playwright.create().
 * <pre>
 * try (Playwright playwright = GrouperPlaywrightUtils.createPlaywright()) {
 *   Browser browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true));
 *   ...
 * }
 * </pre>
 */
public class GrouperPlaywrightUtils {

  /**
   * config key prefix of an environment variable for the Playwright driver, the rest of the key is the variable name
   */
  public static final String ENV_CONFIG_PREFIX = "grouper.playwright.env.";

  /**
   * matches config keys of environment variables for the Playwright driver
   */
  private static final Pattern ENV_CONFIG_PATTERN = Pattern.compile("^grouper\\.playwright\\.env\\.[^.]+$");

  /**
   * start Playwright with the driver environment variables from grouper.properties
   * @return the playwright, close it when done
   */
  public static Playwright createPlaywright() {
    return createPlaywright(null);
  }

  /**
   * start Playwright with the driver environment variables from grouper.properties and these
   * @param extraEnv environment variables which override the configured ones, a null value does not pass a configured
   * variable, or null for none.  Only used if this is the first Playwright start in the JVM
   * @return the playwright, close it when done
   */
  public static Playwright createPlaywright(Map<String, String> extraEnv) {
    return Playwright.create(new Playwright.CreateOptions().setEnv(retrievePlaywrightEnv(extraEnv)));
  }

  /**
   * environment variables for the Playwright driver from grouper.properties (blank values are not passed), overridden by these
   * @param extraEnv environment variables which override the configured ones, a null value does not pass a configured
   * variable, or null for none
   * @return the environment variables, added to the environment of the JVM by Playwright
   */
  public static Map<String, String> retrievePlaywrightEnv(Map<String, String> extraEnv) {
    Map<String, String> result = new LinkedHashMap<String, String>();
    Map<String, String> configEnv = GrouperConfig.retrieveConfig().propertiesMap(ENV_CONFIG_PATTERN);
    for (String configKey : configEnv.keySet()) {
      String value = configEnv.get(configKey);
      if (!StringUtils.isBlank(value)) {
        result.put(configKey.substring(ENV_CONFIG_PREFIX.length()), value);
      }
    }
    if (extraEnv != null) {
      for (String name : extraEnv.keySet()) {
        String value = extraEnv.get(name);
        if (value == null) {
          result.remove(name);
        } else {
          result.put(name, value);
        }
      }
    }
    return result;
  }

}
