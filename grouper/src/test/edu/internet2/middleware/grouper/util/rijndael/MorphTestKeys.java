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

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import edu.internet2.middleware.grouper.app.morphString.MorphStringKeyCheckRows;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.morphString.MorphKeys;
import edu.internet2.middleware.morphString.MorphStringConfig;

/**
 * Test helper (not a test): sets morphString keys in the morphString.properties test override map, so Morph
 * uses them right away.  Always call {@link #removeKeys()} in a finally block
 */
public class MorphTestKeys {

  /**
   * no instances
   */
  private MorphTestKeys() {
  }

  /**
   * set key 1 (encrypt.key)
   * @param secret
   */
  public static void assignKey1(String secret) {
    MorphStringConfig.retrieveConfig().propertiesOverrideMap().put(MorphKeys.KEY_1_CONFIG, secret);
    MorphKeys.clearCache();
  }

  /**
   * set a key 2+ with a new generated secret
   * @param keyNumber
   * @param encryptStartTimestamp
   * @return the secret
   */
  public static String assignNewKey(int keyNumber, Instant encryptStartTimestamp) {
    String secret = MorphKeys.generateKey();
    assignKey(keyNumber, secret, encryptStartTimestamp);
    return secret;
  }

  /**
   * set a key 2+
   * @param keyNumber
   * @param secret
   * @param encryptStartTimestamp
   */
  public static void assignKey(int keyNumber, String secret, Instant encryptStartTimestamp) {
    Map<String, String> overrideMap = MorphStringConfig.retrieveConfig().propertiesOverrideMap();
    overrideMap.put(MorphKeys.KEY_CONFIG_PREFIX + keyNumber, secret);
    overrideMap.put(MorphKeys.KEY_CONFIG_PREFIX + keyNumber + MorphKeys.ENCRYPT_START_TIMESTAMP_SUFFIX,
        MorphKeys.formatTimestamp(encryptStartTimestamp));
    MorphKeys.clearCache();
  }

  /**
   * @param days
   * @return now minus that many days
   */
  public static Instant daysAgo(int days) {
    return Instant.now().minus(days, ChronoUnit.DAYS);
  }

  /**
   * take out the key check rows in the database, since each test has its own secrets.  They are written again at the next
   * startup or re-encryption
   */
  public static void deleteKeyCheckRows() {
    new GcDbAccess().sql("delete from grouper_config where config_key like ?")
        .addBindVar(MorphStringKeyCheckRows.CONFIG_KEY_PREFIX + "%").executeSql();
  }

  /**
   * take every encrypt.* override out, back to the test config's keys
   */
  public static void removeKeys() {
    Map<String, String> overrideMap = MorphStringConfig.retrieveConfig().propertiesOverrideMap();
    List<String> names = new ArrayList<String>(overrideMap.keySet());
    for (String name : names) {
      if (name.startsWith("encrypt.")) {
        overrideMap.remove(name);
      }
    }
    MorphKeys.clearCache();
  }
}
