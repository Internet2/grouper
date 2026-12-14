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

import org.apache.commons.logging.Log;

import edu.internet2.middleware.grouper.app.config.check.ConfigurationCheckResult;
import edu.internet2.middleware.grouper.app.config.check.ConfigurationCheckSeverity;
import edu.internet2.middleware.grouper.cfg.dbConfig.ConfigFileName;

/**
 * One finding about the morphString keys or encrypted values, shared by the startup log and the configuration
 * review.  A null severity is information for the startup log only.  Never holds a secret or a value
 */
public class MorphStringFinding {

  /** ERROR, WARNING, or null for information */
  private final ConfigurationCheckSeverity severity;

  /** the setting this is about, e.g. encrypt.key.2, or null */
  private final String propertyName;

  /** what is wrong, or the information */
  private final String message;

  /** what to do, or null */
  private final String recommendation;

  /**
   * @param severity1 ERROR, WARNING, or null for information
   * @param propertyName1
   * @param message1
   * @param recommendation1
   */
  public MorphStringFinding(ConfigurationCheckSeverity severity1, String propertyName1, String message1,
      String recommendation1) {
    this.severity = severity1;
    this.propertyName = propertyName1;
    this.message = message1;
    this.recommendation = recommendation1;
  }

  /**
   * @return ERROR, WARNING, or null for information
   */
  public ConfigurationCheckSeverity getSeverity() {
    return this.severity;
  }

  /**
   * @return the setting this is about, or null
   */
  public String getPropertyName() {
    return this.propertyName;
  }

  /**
   * @return what is wrong, or the information
   */
  public String getMessage() {
    return this.message;
  }

  /**
   * @return what to do, or null
   */
  public String getRecommendation() {
    return this.recommendation;
  }

  /**
   * log at the level of the severity: ERROR, WARN, or INFO for information
   * @param log
   */
  public void log(Log log) {
    String text = "morphString: " + this.message + (this.recommendation == null ? "" : "  " + this.recommendation);
    if (this.severity == ConfigurationCheckSeverity.ERROR) {
      log.error(text);
    } else if (this.severity == ConfigurationCheckSeverity.WARNING) {
      log.warn(text);
    } else {
      log.info(text);
    }
  }

  /**
   * @param checkName
   * @param configFileName file the setting is in, or null (morphString.properties is not one of the database
   * layered files)
   * @return the configuration review result, or null for information
   */
  public ConfigurationCheckResult toConfigurationCheckResult(String checkName, ConfigFileName configFileName) {
    if (this.severity == null) {
      return null;
    }
    return new ConfigurationCheckResult(this.severity, checkName, configFileName, this.propertyName, null,
        this.message, this.recommendation);
  }

  /**
   * @see java.lang.Object#toString()
   */
  @Override
  public String toString() {
    return (this.severity == null ? "INFO" : this.severity.name()) + ": " + this.message;
  }
}
