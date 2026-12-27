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
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;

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
 *   <li>the same settings from an expression (.elConfig), e.g. an environment variable: the value Grouper uses.</li>
 * </ul>
 * Never returns or logs a clear text value: only where it is, which key encrypted it, and (for the conversion
 * daemon) the encrypted value.
 */
public class MorphStringValueScanner {

  /** logger */
  private static final Log LOG = GrouperUtil.getLog(MorphStringValueScanner.class);

  /** grouper.hibernate.properties settings which may be encrypted */
  private static final Pattern HIBERNATE_PASSWORD_PATTERN = Pattern.compile(
      "^(hibernate\\.connection\\.password|grouperPasswordConfigOverride_.+_pass)$");

  /** setting names which are probably passwords or secrets, for settings without metadata */
  private static final Pattern PASSWORD_NAME_PATTERN = Pattern.compile("(?i)(pass|secret|credential|privatekey)");

  /** suffix of a setting whose value is an expression */
  private static final String EL_CONFIG_SUFFIX = ".elConfig";

  /** name of the hibernate config file for messages */
  public static final String HIBERNATE_CONFIG_FILE = "grouper.hibernate.properties";

  /**
   * whether a value in a config file is the one Grouper uses.  The last file in the config hierarchy which has the
   * setting wins, even if its value is blank
   */
  public static enum FileValueUse {

    /** Grouper uses this value, and a database config entry would replace it */
    USED,

    /** another file later in the hierarchy, database config, or an .elConfig of the setting is used instead */
    NOT_USED,

    /** Grouper uses this value, which comes from an expression (.elConfig), e.g. an environment variable */
    USED_FROM_EXPRESSION,

    /** Grouper uses this value, but its file is after database config, so a database entry would have no effect */
    USED_AFTER_DATABASE;
  }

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

    /** for a config file value: whether Grouper uses it, and database config could replace it */
    private FileValueUse fileValueUse = FileValueUse.USED;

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
     * @param fileValueUse1
     * @return this for chaining
     */
    public EncryptedSetting assignFileValueUse(FileValueUse fileValueUse1) {
      this.fileValueUse = fileValueUse1;
      return this;
    }

    /**
     * @return for a config file value: whether Grouper uses it, and database config could replace it
     */
    public FileValueUse getFileValueUse() {
      return this.fileValueUse;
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
      List<ConfigFile> configFiles = GrouperUtil.nonNull(config.internalRetrieveConfigFiles());
      for (int i = 0; i < configFiles.size(); i++) {
        ConfigFile configFile = configFiles.get(i);
        if (isDatabaseOrBase(configFile)) {
          continue;
        }
        Properties properties = configFile.getProperties();
        if (properties == null) {
          continue;
        }
        for (String configKey : properties.stringPropertyNames()) {
          if (configKey.endsWith(EL_CONFIG_SUFFIX)) {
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
          boolean inDatabase = databaseFileAndKeys.contains(configFileName.getConfigFileName() + "|" + configKey)
              || databaseFileAndKeys.contains(configFileName.getConfigFileName() + "|" + configKey + EL_CONFIG_SUFFIX);
          addFileValue(scanResult, configFileName.getConfigFileName(), configKey, value, configFile.getOriginalConfig(),
              client, findFileValueUse(configFiles, i, configKey, inDatabase));
        }
      }
      for (Map.Entry<String, String> entry : findExpressionSettings(configFiles).entrySet()) {
        // no value yet, so by metadata or name only
        if (isPasswordSetting(configFileName, entry.getKey(), "")) {
          addExpressionValue(scanResult, configFileName.getConfigFileName(), config, entry.getKey(), entry.getValue(), client);
        }
      }
    }

    // grouper.hibernate.properties, no database layer
    ConfigPropertiesCascadeBase hibernateConfig = GrouperHibernateConfig.retrieveConfig();
    for (Map.Entry<String, String> entry : findExpressionSettings(
        GrouperUtil.nonNull(hibernateConfig.internalRetrieveConfigFiles())).entrySet()) {
      if (HIBERNATE_PASSWORD_PATTERN.matcher(entry.getKey()).matches()) {
        addExpressionValue(scanResult, HIBERNATE_CONFIG_FILE, hibernateConfig, entry.getKey(), entry.getValue(), false);
      }
    }
    for (ConfigFile configFile : GrouperUtil.nonNull(hibernateConfig.internalRetrieveConfigFiles())) {
      if (isDatabaseOrBase(configFile) || configFile.getProperties() == null) {
        continue;
      }
      for (String configKey : configFile.getProperties().stringPropertyNames()) {
        if (HIBERNATE_PASSWORD_PATTERN.matcher(configKey).matches()) {
          addFileValue(scanResult, HIBERNATE_CONFIG_FILE, configKey, configFile.getProperties().getProperty(configKey),
              configFile.getOriginalConfig(), false, FileValueUse.USED);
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
   * whether the value of a setting in one file of a config hierarchy is the one Grouper uses
   * @param configFiles the hierarchy, a later one overrides an earlier one
   * @param index of the file which has the setting
   * @param configKey without .elConfig
   * @param inDatabase true if database config has the setting (or its .elConfig), whether or not it is loaded yet
   * @return the use
   */
  static FileValueUse findFileValueUse(List<ConfigFile> configFiles, int index, String configKey, boolean inDatabase) {
    if (hasProperty(configFiles.get(index), configKey + EL_CONFIG_SUFFIX)) {
      // both in one file, the .elConfig is used if it is read last, so do not count on this value
      return FileValueUse.NOT_USED;
    }
    boolean databaseIsLater = false;
    for (int i = index + 1; i < configFiles.size(); i++) {
      ConfigFile configFile = configFiles.get(i);
      if (hasProperty(configFile, configKey) || hasProperty(configFile, configKey + EL_CONFIG_SUFFIX)) {
        return FileValueUse.NOT_USED;
      }
      if (isDatabase(configFile)) {
        databaseIsLater = true;
      }
    }
    if (!databaseIsLater) {
      return FileValueUse.USED_AFTER_DATABASE;
    }
    return inDatabase ? FileValueUse.NOT_USED : FileValueUse.USED;
  }

  /**
   * settings whose value comes from an expression: the last layer which has the setting has its .elConfig
   * @param configFiles the hierarchy, a later one overrides an earlier one
   * @return where the expression is, by setting name without .elConfig.  Base properties are left out
   */
  static Map<String, String> findExpressionSettings(List<ConfigFile> configFiles) {
    Map<String, String> locationByConfigKey = new TreeMap<String, String>();
    for (ConfigFile configFile : configFiles) {
      if (configFile.getProperties() == null) {
        continue;
      }
      for (String propertyName : configFile.getProperties().stringPropertyNames()) {
        if (!propertyName.endsWith(EL_CONFIG_SUFFIX)) {
          if (!hasProperty(configFile, propertyName + EL_CONFIG_SUFFIX)) {
            locationByConfigKey.remove(propertyName);
          }
          continue;
        }
        String configKey = StringUtils.removeEnd(propertyName, EL_CONFIG_SUFFIX);
        if (isDatabase(configFile)) {
          locationByConfigKey.put(configKey, "database");
        } else if (isDatabaseOrBase(configFile)) {
          locationByConfigKey.remove(configKey);
        } else {
          locationByConfigKey.put(configKey, configFile.getOriginalConfig());
        }
      }
    }
    return locationByConfigKey;
  }

  /**
   * add the value Grouper uses for a setting with an expression, if it is encrypted
   * @param scanResult
   * @param configFileName
   * @param config
   * @param configKey without .elConfig
   * @param originalConfig where the expression is
   * @param client true for grouper.client.properties
   */
  private static void addExpressionValue(ScanResult scanResult, String configFileName, ConfigPropertiesCascadeBase config,
      String configKey, String originalConfig, boolean client) {
    String value = null;
    try {
      value = config.propertyValueString(configKey);
    } catch (RuntimeException re) {
      // e.g. the environment variable is not set here.  The message could have the value, so leave it out
      LOG.warn("Cannot evaluate " + configFileName + " " + configKey + EL_CONFIG_SUFFIX + ": " + re.getClass().getName());
      return;
    }
    addFileValue(scanResult, configFileName, configKey, value, originalConfig + ", from the expression in " + configKey
        + EL_CONFIG_SUFFIX, client, FileValueUse.USED_FROM_EXPRESSION);
  }

  /**
   * @param configFile
   * @param propertyName
   * @return true if the file has the property, blank or not
   */
  private static boolean hasProperty(ConfigFile configFile, String propertyName) {
    return configFile.getProperties() != null && configFile.getProperties().containsKey(propertyName);
  }

  /**
   * @param configFile
   * @return true for the database layer, e.g. database:grouper in the config hierarchy
   */
  private static boolean isDatabase(ConfigFile configFile) {
    return StringUtils.defaultString(configFile.getOriginalConfig()).trim().toLowerCase().startsWith("database:");
  }

  /**
   * @param configFile
   * @return true for the database layer or a base properties file (which has no real secrets)
   */
  private static boolean isDatabaseOrBase(ConfigFile configFile) {
    String originalConfig = StringUtils.defaultString(configFile.getOriginalConfig()).trim();
    if (isDatabase(configFile)) {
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
   * @param fileValueUse whether Grouper uses the value
   */
  private static void addFileValue(ScanResult scanResult, String configFileName, String configKey, String value,
      String originalConfig, boolean client, FileValueUse fileValueUse) {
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
          .assignEncryptedValue(resolved.trim(), clientVariant).assignFileValueUse(fileValueUse));
    }
  }
}
