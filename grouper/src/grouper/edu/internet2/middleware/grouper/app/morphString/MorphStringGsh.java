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
import java.time.temporal.ChronoUnit;

import edu.internet2.middleware.grouperClient.util.GrouperClientUtils;
import edu.internet2.middleware.morphString.Morph;
import edu.internet2.middleware.morphString.MorphKey;
import edu.internet2.middleware.morphString.MorphKeys;

/**
 * GSH helpers for the morphString keys, e.g.
 * <pre>
 * gsh 0% MorphStringGsh.newKeySettings()
 * gsh 1% MorphStringGsh.encrypt()
 * </pre>
 * Values which only a config file can hold (grouper.hibernate.properties hibernate.connection.password and
 * grouperPasswordConfigOverride_*_pass) are encrypted here and pasted into the file by hand, on every server.
 * Other passwords are best saved in database config (the configuration screen), which encrypts them.
 */
public class MorphStringGsh {

  /**
   * no instances
   */
  private MorphStringGsh() {
  }

  /**
   * @return a new random key for encrypt.key.N, the same shape as openssl rand -base64 32
   */
  public static String generateKey() {
    return MorphKeys.generateKey();
  }

  /**
   * @return the settings for the next key number, with a new generated key and a start time one to two hours from now (on
   * the hour, UTC), to put in morphString.properties on every server before then.  Not saved anywhere
   */
  public static String newKeySettings() {
    MorphKeys morphKeys = MorphKeys.retrieve();
    int next = Math.max(2, morphKeys.highestKeyNumber() + 1);
    Instant start = Instant.now().plus(2, ChronoUnit.HOURS).truncatedTo(ChronoUnit.HOURS);
    StringBuilder result = new StringBuilder();
    result.append("Add to morphString.properties on every server (UI, WS, daemon, GSH) before ")
        .append(MorphStringKeyStatus.formatUtcAndLocal(start)).append(", and keep the key secret:\n\n");
    result.append(MorphKeys.KEY_CONFIG_PREFIX).append(next).append(" = ").append(MorphKeys.generateKey()).append("\n");
    result.append(MorphKeys.KEY_CONFIG_PREFIX).append(next).append(MorphKeys.ENCRYPT_START_TIMESTAMP_SUFFIX).append(" = ")
        .append(MorphKeys.formatTimestamp(start)).append("\n\n");
    result.append("The start may be at most ").append(MorphKeys.MAX_START_HOURS_IN_FUTURE)
        .append(" hours ahead when a server starts; change it to a later time if needed.  Key ").append(next)
        .append(" encrypts new values from then on, and the older keys retire ").append(MorphKeys.RETIRE_AFTER_DAYS)
        .append(" days later.  The morphString conversion daemon re-encrypts database values; values in "
            + MorphStringValueScanner.HIBERNATE_CONFIG_FILE + " must be encrypted again by hand (MorphStringGsh.encrypt()).");
    return result.toString();
  }

  /**
   * prompt for a value (not echoed, so not in the GSH history) and encrypt it with the key which encrypts now
   * @return the encrypted value to paste into a config file
   */
  public static String encrypt() {
    String clearText = GrouperClientUtils.retrievePasswordFromStdin(false,
        "Type the value to encrypt (pasting might echo it back): ");
    return encrypt(clearText);
  }

  /**
   * encrypt a value with the key which encrypts now.  The value is in the GSH history if typed in a command:
   * {@link #encrypt()} prompts for it instead
   * @param clearText
   * @return the encrypted value to paste into a config file, with which key encrypted it and when it retires
   */
  public static String encrypt(String clearText) {
    MorphKeys morphKeys = MorphKeys.retrieve();
    MorphKey encryptingKey = morphKeys.encryptingKey();
    String encrypted = Morph.encrypt(clearText);
    StringBuilder result = new StringBuilder();
    result.append(encrypted).append("\n\n");
    result.append("Encrypted with morphString key ").append(encryptingKey.getNumber());
    if (encryptingKey.getNumber() == 1) {
      result.append(" in the original format.  Add a key 2 (MorphStringGsh.newKeySettings()) to use the m2 format");
    } else {
      result.append(" in the m2 format");
    }
    result.append(".  Encrypt it again when a newer key starts: this key then retires ").append(MorphKeys.RETIRE_AFTER_DAYS)
        .append(" days later.");
    return result.toString();
  }

}
