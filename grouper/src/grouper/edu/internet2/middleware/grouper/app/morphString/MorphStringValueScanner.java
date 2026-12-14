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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;

import edu.internet2.middleware.grouper.cfg.GrouperHibernateConfig;
import edu.internet2.middleware.grouper.cfg.dbConfig.ConfigFileName;
import edu.internet2.middleware.grouper.cfg.dbConfig.ConfigItemMetadata;
import edu.internet2.middleware.grouper.cfg.dbConfig.GrouperConfigHibernate;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.config.ConfigPropertiesCascadeBase;
import edu.internet2.middleware.grouperClient.config.ConfigPropertiesCascadeBase.ConfigFile;
import edu.internet2.middleware.grouperClient.util.GrouperClientUtils;
import edu.internet2.middleware.morphString.Morph;
import edu.internet2.middleware.morphString.MorphFormat;
import edu.internet2.middleware.morphString.MorphFormat.OriginalKeyVariant;

/**
 * Finds encrypted settings by setting, not by waiting for something to decrypt them, so the configuration review
 * (and the conversion daemon) see values even if nothing read them since startup:
 * <ul>
 *   <li>config files layered with database config (grouper, grouper-loader, grouper-ui, grouper-ws, subject,
 *   grouper.client, cache): settings marked {valueType: "password"} (or sensitive) in the base properties,
 *   settings named like a password (pass, secret, credential, privateKey), and any whole m2 value.  A value
 *   which is a file name is read.</li>
 *   <li>database config: every row marked encrypted.</li>
 *   <li>grouper.hibernate.properties (no database layer): hibernate.connection.password and
 *   grouperPasswordConfigOverride_*_pass.</li>
 * </ul>
 * Never returns or logs a clear text value: only where it is, which key encrypted it, and (for the conversion
 * daemon) the encrypted value.
 */
public class MorphStringValueScanner {

  /** grouper.hibernate.properties settings which may be encrypted */
  private static final Pattern HIBERNATE_PASSWORD_PATTERN = Pattern.compile(
      "^(hibernate\\.connection\\.password|grouperPasswordConfigOverride_.+_pass)$");

  /** setting names which are probably passwords or secrets, for settings without metadata */
  private static final Pattern PASSWORD_NAME_PATTERN = Pattern.compile("(?i)(pass|secret|credential|privatekey)");

  /** name of the hibernate config file for messages */
  public static final String HIBERNATE_CONFIG_FILE = "grouper.hibernate.properties";

  /**
   * one encrypted setting
   */
  public static class EncryptedSetting {

    /** config file name, e.g. grouper-loader.properties */
    private final String configFileName;

    /** config key */
    private final String configKey;

    /** true if from database config, false if from a config file */
    private final boolean database;

    /** where it is, e.g. database, or file /opt/grouper/conf/grouper-loader.properties */
    private final String location;

    /** the key which encrypted it */
    private final int keyNumber;

    /** the encrypted value (read from the file if the setting names a file), never the clear text */
    private String encryptedValue;

    /** true if an original format value uses the grouperClient variant of key 1 */
    private boolean clientVariant;

    /**
     * @param configFileName1
     * @param configKey1
     * @param database1
     * @param location1
     * @param keyNumber1
     */
    public EncryptedSetting(String configFileName1, String configKey1, boolean database1, String location1,
        int keyNumber1) {
      this.configFileName = configFileName1;
      this.configKey = configKey1;
      this.database = database1;
      this.location = location1;
      this.keyNumber = keyNumber1;
    }

    /**
     * @return the encrypted value (not the clear text), for the conversion daemon.  Never log it
     */
    public String retrieveEncryptedValue() {
      return this.encryptedValue;
    }

    /**
     * @param encryptedValue1
     * @param clientVariant1 true if an original format value uses the grouperClient variant of key 1
     * @return this for chaining
     */
    public EncryptedSetting assignEncryptedValue(String encryptedValue1, boolean clientVariant1) {
      this.encryptedValue = encryptedValue1;
      this.clientVariant = clientVariant1;
      return this;
    }

    /**
     * @return true if an original format value uses the grouperClient variant of key 1
     */
    public boolean isClientVariant() {
      return this.clientVariant;
    }

    /**
     * @return config file name, e.g. grouper-loader.properties
     */
    public String getConfigFileName() {
      return this.configFileName;
    }

    /**
     * @return config key
     */
    public String getConfigKey() {
      return this.configKey;
    }

    /**
     * @return true if from database config
     */
    public boolean isDatabase() {
      return this.database;
    }

    /**
     * @return where it is, e.g. database, or file /opt/grouper/conf/grouper-loader.properties
     */
    public String getLocation() {
      return this.location;
    }

    /**
     * @return the key which encrypted it
     */
    public int getKeyNumber() {
      return this.keyNumber;
    }

    /**
     * @see java.lang.Object#toString()
     */
    @Override
    public String toString() {
      return this.configFileName + " " + this.configKey + " (" + this.location + ")";
    }
  }

  /**
   * what a scan found
   */
  public static class ScanResult {

    /** encrypted settings */
    private final List<EncryptedSetting> encryptedSettings = new ArrayList<EncryptedSetting>();

    /** password settings set in a config file and in database config: "file key (file path)" */
    private final List<String> fileAndDatabase = new ArrayList<String>();

    /**
     * @return encrypted settings
     */
    public List<EncryptedSetting> getEncryptedSettings() {
      return this.encryptedSettings;
    }

    /**
     * @return password settings set in both a config file and database config (the database value is used)
     */
    public List<String> getFileAndDatabase() {
      return this.fileAndDatabase;
    }
  }

  /**
   * no instances
   */
  private MorphStringValueScanner() {
  }

  /**
   * @return what was found
   */
  public static ScanResult scan() {
    ScanResult scanResult = new ScanResult();

    // database config rows marked encrypted, by file and key
    Set<String> databaseFileAndKeys = new HashSet<String>();
    Set<GrouperConfigHibernate> grouperConfigHibernates = GrouperDAOFactory.getFactory().getConfig().findAll(null, null, null);
    for (GrouperConfigHibernate grouperConfigHibernate : GrouperUtil.nonNull(grouperConfigHibernates)) {
      databaseFileAndKeys.add(grouperConfigHibernate.getConfigFileNameDb() + "|" + grouperConfigHibernate.getConfigKey());
      if (!grouperConfigHibernate.isConfigEncrypted()) {
        continue;
      }
      // database values are always encrypted by the server
      Integer keyNumber = Morph.keyNumberOf(grouperConfigHibernate.retrieveValue(), OriginalKeyVariant.SERVER);
      if (keyNumber != null) {
        scanResult.encryptedSettings.add(new EncryptedSetting(grouperConfigHibernate.getConfigFileNameDb(),
            grouperConfigHibernate.getConfigKey(), true, "database", keyNumber)
            .assignEncryptedValue(grouperConfigHibernate.retrieveValue(), false));
      }
    }

    // config files layered with the database
    for (ConfigFileName configFileName : ConfigFileName.values()) {
      if (configFileName.getConfigFileName().startsWith("grouper.text.")) {
        continue;
      }
      ConfigPropertiesCascadeBase config = configFileName.getConfig();
      boolean client = configFileName == ConfigFileName.GROUPER_CLIENT_PROPERTIES;
      for (ConfigFile configFile : GrouperUtil.nonNull(config.internalRetrieveConfigFiles())) {
        if (isDatabaseOrBase(configFile)) {
          continue;
        }
        Properties properties = configFile.getProperties();
        if (properties == null) {
          continue;
        }
        for (String configKey : properties.stringPropertyNames()) {
          if (configKey.endsWith(".elConfig")) {
            continue;
          }
          String value = properties.getProperty(configKey);
          if (StringUtils.isBlank(value)) {
            continue;
          }
          if (!isPasswordSetting(configFileName, configKey, value)) {
            continue;
          }
          if (databaseFileAndKeys.contains(configFileName.getConfigFileName() + "|" + configKey)) {
            scanResult.fileAndDatabase.add(configFileName.getConfigFileName() + " " + configKey + " (file "
                + configFile.getOriginalConfig() + ")");
          }
          addFileValue(scanResult, configFileName.getConfigFileName(), configKey, value, configFile.getOriginalConfig(),
              client);
        }
      }
    }

    // grouper.hibernate.properties, no database layer
    for (ConfigFile configFile : GrouperUtil.nonNull(GrouperHibernateConfig.retrieveConfig().internalRetrieveConfigFiles())) {
      if (isDatabaseOrBase(configFile) || configFile.getProperties() == null) {
        continue;
      }
      for (String configKey : configFile.getProperties().stringPropertyNames()) {
        if (HIBERNATE_PASSWORD_PATTERN.matcher(configKey).matches()) {
          addFileValue(scanResult, HIBERNATE_CONFIG_FILE, configKey, configFile.getProperties().getProperty(configKey),
              configFile.getOriginalConfig(), false);
        }
      }
    }

    return scanResult;
  }

  /**
   * @param configFileName
   * @param configKey
   * @param value
   * @return true if the setting may hold an encrypted value: marked password or sensitive in the base properties,
   * named like a password, or a whole m2 value (which is never plain text)
   */
  private static boolean isPasswordSetting(ConfigFileName configFileName, String configKey, String value) {
    ConfigItemMetadata configItemMetadata = configFileName.findConfigItemMetdataFromConfig(configKey);
    if (GrouperConfigHibernate.isPasswordHelper(configItemMetadata)) {
      return true;
    }
    if (PASSWORD_NAME_PATTERN.matcher(configKey).find()) {
      return true;
    }
    return MorphFormat.M2.matches(value.trim());
  }

  /**
   * @param configFile
   * @return true for the database layer or a base properties file (which has no real secrets)
   */
  private static boolean isDatabaseOrBase(ConfigFile configFile) {
    String originalConfig = StringUtils.defaultString(configFile.getOriginalConfig()).trim();
    // e.g. database:grouper in the config hierarchy
    if (originalConfig.toLowerCase().startsWith("database:")) {
      return true;
    }
    return originalConfig.endsWith(".base.properties") || originalConfig.endsWith("-ng.base.properties");
  }

  /**
   * add a config file value if it is encrypted
   * @param scanResult
   * @param configFileName
   * @param configKey
   * @param value the value, or the name of a file holding it
   * @param originalConfig where the config file is
   * @param client true for grouper.client.properties, whose values grouperClient may have encrypted
   */
  private static void addFileValue(ScanResult scanResult, String configFileName, String configKey, String value,
      String originalConfig, boolean client) {
    if (StringUtils.isBlank(value)) {
      return;
    }
    String location = "file " + originalConfig;
    String resolved = value;
    try {
      String fromFile = GrouperClientUtils.readFromFileIfFileUtf8(value.trim(), false);
      if (!StringUtils.equals(fromFile, value.trim())) {
        location += ", value in file " + value.trim();
        resolved = fromFile;
      }
    } catch (RuntimeException re) {
      // not a readable file, use the value
    }
    Integer keyNumber = null;
    boolean clientVariant = false;
    if (client) {
      keyNumber = Morph.keyNumberOf(resolved, OriginalKeyVariant.CLIENT);
      clientVariant = keyNumber != null;
    }
    if (keyNumber == null) {
      keyNumber = Morph.keyNumberOf(resolved, OriginalKeyVariant.SERVER);
    }
    if (keyNumber != null) {
      scanResult.encryptedSettings.add(new EncryptedSetting(configFileName, configKey, false, location, keyNumber)
          .assignEncryptedValue(resolved.trim(), clientVariant));
    }
  }
}
