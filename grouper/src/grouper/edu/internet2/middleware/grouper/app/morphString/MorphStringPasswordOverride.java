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
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;

import edu.internet2.middleware.grouper.app.config.check.ConfigurationCheckSeverity;
import edu.internet2.middleware.grouper.cfg.GrouperHibernateConfig;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.util.GrouperClientUtils;
import edu.internet2.middleware.morphString.Morph;
import edu.internet2.middleware.morphString.MorphFormat;
import edu.internet2.middleware.morphString.MorphKeys;

/**
 * Login passwords in grouper.hibernate.properties: grouperPasswordConfigOverride_APP_user_pass.  Grouper itself
 * checks these, so it must know what each value is:
 * <ul>
 *   <li>m2:N:... is encrypted (MorphStringGsh.encrypt())</li>
 *   <li>plain:thePassword is plain text</li>
 *   <li>no prefix: only while morphString key 1 is in use.  It is in the original format if key 1 decrypts it,
 *   otherwise plain text.  Once key 1 is retired or not configured these two cannot be told apart, so the login is
 *   refused until the value has one of the prefixes.</li>
 * </ul>
 * The value can be in a file, or come from an environment variable (.elConfig); the prefix is part of the value.
 */
public class MorphStringPasswordOverride {

  /** a password override which starts with this is plain text (the rest of the value) */
  public static final String PLAIN_PREFIX = "plain:";

  /** logger */
  private static final Log LOG = GrouperUtil.getLog(MorphStringPasswordOverride.class);

  /** password override settings */
  private static final Pattern CONFIG_KEY_PATTERN = Pattern.compile("^grouperPasswordConfigOverride_.+_pass$");

  /**
   * no instances
   */
  private MorphStringPasswordOverride() {
  }

  /**
   * @param morphKeys
   * @param now
   * @return true if key 1 is configured and not retired, so a value without a prefix is allowed
   */
  static boolean isPrefixOptional(MorphKeys morphKeys, Instant now) {
    return morphKeys.key(1) != null && !morphKeys.isOriginalFormatRetired(now);
  }

  /**
   * @param configuredValue the value, or the name of a file which holds it
   * @return the value, trimmed, empty if blank
   */
  private static String resolve(String configuredValue) {
    return GrouperClientUtils.trimToEmpty(
        GrouperClientUtils.readFromFileIfFileUtf8(GrouperClientUtils.trimToEmpty(configuredValue), false));
  }

  /**
   * @param resolvedValue
   * @return true if the value starts with m2: or plain:
   */
  private static boolean hasPrefix(String resolvedValue) {
    return resolvedValue.startsWith(MorphFormat.M2.prefix()) || resolvedValue.startsWith(PLAIN_PREFIX);
  }

  /**
   * the password a login is compared with
   * @param configKey e.g. grouperPasswordConfigOverride_WS_someUser_pass, for messages
   * @param configuredValue the value in grouper.hibernate.properties
   * @return the clear text password, or null if there is none or the value is refused (logged, never the value)
   * @throws RuntimeException if an m2 value does not decrypt
   */
  public static String retrievePassword(String configKey, String configuredValue) {
    String value = resolve(configuredValue);
    if (value.length() == 0) {
      return null;
    }
    if (value.startsWith(PLAIN_PREFIX)) {
      return StringUtils.trimToNull(value.substring(PLAIN_PREFIX.length()));
    }
    String whereUsed = MorphStringValueScanner.HIBERNATE_CONFIG_FILE + " " + configKey;
    if (value.startsWith(MorphFormat.M2.prefix())) {
      return StringUtils.trimToNull(Morph.decrypt(value, whereUsed));
    }
    if (!isPrefixOptional(MorphKeys.retrieve(), Instant.now())) {
      LOG.error(whereUsed + " is refused, so this user cannot log in with it.  morphString key 1 is not in use, so the value "
          + "must start with " + MorphFormat.M2.prefix() + " (encrypted, MorphStringGsh.encrypt()) or " + PLAIN_PREFIX
          + " (plain text)");
      return null;
    }
    return StringUtils.trimToNull(Morph.decryptIfFile(value, whereUsed));
  }

  /**
   * @return the password override settings, including those from environment variables, whose value does not start
   * with m2: or plain:
   */
  public static List<String> findSettingsWithoutPrefix() {
    List<String> result = new ArrayList<String>();
    GrouperHibernateConfig grouperHibernateConfig = GrouperHibernateConfig.retrieveConfig();
    for (String configKey : grouperHibernateConfig.propertyNames()) {
      if (!CONFIG_KEY_PATTERN.matcher(configKey).matches()) {
        continue;
      }
      try {
        String value = resolve(grouperHibernateConfig.propertyValueString(configKey));
        if (value.length() > 0 && !hasPrefix(value)) {
          result.add(configKey);
        }
      } catch (RuntimeException re) {
        // e.g. a file: value whose file does not exist, or a missing environment variable
        LOG.error("Cannot read " + MorphStringValueScanner.HIBERNATE_CONFIG_FILE + " " + configKey, re);
      }
    }
    return result;
  }

  /**
   * for the configuration review and the startup log
   * @param morphKeys
   * @param settingsWithoutPrefix from {@link #findSettingsWithoutPrefix()}
   * @param now
   * @return a finding if some settings have no prefix: ERROR if they are refused now or within
   * {@link MorphStringKeyStatus#RETIRE_ERROR_DAYS} days, otherwise WARNING
   */
  public static List<MorphStringFinding> evaluate(MorphKeys morphKeys, List<String> settingsWithoutPrefix, Instant now) {
    List<MorphStringFinding> findings = new ArrayList<MorphStringFinding>();
    if (settingsWithoutPrefix.size() == 0) {
      return findings;
    }
    Instant retire = morphKeys.originalFormatRetireTimestamp();
    ConfigurationCheckSeverity severity = ConfigurationCheckSeverity.WARNING;
    String effect = null;
    if (!isPrefixOptional(morphKeys, now)) {
      severity = ConfigurationCheckSeverity.ERROR;
      effect = "These logins are refused, since morphString key 1 is not in use";
    } else if (retire == null) {
      effect = "These logins are refused once morphString key 1 retires";
    } else {
      if (MorphStringKeyStatus.daysUntil(now, retire) <= MorphStringKeyStatus.RETIRE_ERROR_DAYS) {
        severity = ConfigurationCheckSeverity.ERROR;
      }
      effect = "These logins are refused once morphString key 1 retires, " + MorphStringKeyStatus.formatUtcAndLocal(retire);
    }
    findings.add(new MorphStringFinding(severity, null,
        settingsWithoutPrefix.size() + " password setting(s) in " + MorphStringValueScanner.HIBERNATE_CONFIG_FILE
            + " start with neither " + MorphFormat.M2.prefix() + " nor " + PLAIN_PREFIX + ".  " + effect + ": "
            + StringUtils.join(settingsWithoutPrefix, ", "),
        "On every server, encrypt the password with MorphStringGsh.encrypt() (once a key 2 encrypts), or put " + PLAIN_PREFIX
            + " in front of a plain text password."));
    return findings;
  }
}
