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

import java.time.Instant;

import org.apache.commons.logging.Log;

import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.morphString.MorphKeys;

/**
 * morphString key checks when Grouper starts (UI, WS, daemon, GSH)
 */
public class MorphStringStartup {

  /** logger */
  private static final Log LOG = GrouperUtil.getLog(MorphStringStartup.class);

  /**
   * no instances
   */
  private MorphStringStartup() {
  }

  /**
   * Load the morphString keys and log their status.  Grouper does not start when the keys do not load: no key at
   * all, a key 2+ without a valid start timestamp or more than a day ahead, a key which is not generated, or a
   * retire timestamp which is not allowed.  Everything else (key 1 only, rotation due, a key retiring soon) is
   * logged and startup continues.  Dates are logged in UTC and server time
   * @throws RuntimeException if the keys do not load
   */
  public static void validateAndLog() {
    MorphKeys morphKeys = null;
    try {
      // read the config again, the keys may have been loaded before the config was complete
      MorphKeys.clearCache();
      morphKeys = MorphKeys.retrieve();
    } catch (RuntimeException re) {
      throw new RuntimeException("Grouper cannot start, morphString.properties: " + re.getMessage(), re);
    }
    for (MorphStringFinding finding : MorphStringKeyStatus.evaluate(morphKeys, Instant.now(), true)) {
      finding.log(LOG);
    }
    try {
      for (MorphStringFinding finding : MorphStringPasswordOverride.evaluate(morphKeys,
          MorphStringPasswordOverride.findSettingsWithoutPrefix(), Instant.now())) {
        finding.log(LOG);
      }
    } catch (RuntimeException re) {
      // only a report, startup continues
      LOG.error("Could not check the password settings in " + MorphStringValueScanner.HIBERNATE_CONFIG_FILE, re);
    }
  }

  /**
   * after the database is ready: write and verify the key check rows (never throws)
   */
  public static void checkKeyRows() {
    MorphStringKeyCheckRows.ensureAndVerifyAtStartup();
  }
}
