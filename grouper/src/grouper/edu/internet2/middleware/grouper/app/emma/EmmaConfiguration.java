package edu.internet2.middleware.grouper.app.emma;

import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningConfiguration;

/**
 * Emma (e2ma) provisioner specific configuration.  The only Emma specific setting is the
 * WS bearer token external system that holds the Emma endpoint (with the account id in the path)
 * and the public / private API keys (basic auth).
 */
public class EmmaConfiguration extends GrouperProvisioningConfiguration {

  /**
   * config id of the WS bearer token external system which points to Emma
   */
  private String emmaExternalSystemConfigId;

  /**
   * what to do in Emma when Grouper deletes an entity: archive (default), optOut, or purge
   */
  private EmmaDeleteEntityStrategy emmaDeleteEntityStrategy;

  @Override
  public void configureSpecificSettings() {
    this.emmaExternalSystemConfigId = this.retrieveConfigString("emmaExternalSystemConfigId", true);
    this.emmaDeleteEntityStrategy = EmmaDeleteEntityStrategy.valueOfIgnoreCase(
        this.retrieveConfigString("emmaDeleteEntityStrategy", false));
  }

  /**
   * what to do in Emma when Grouper deletes an entity
   * @return the strategy, never null
   */
  public EmmaDeleteEntityStrategy getEmmaDeleteEntityStrategy() {
    return emmaDeleteEntityStrategy == null ? EmmaDeleteEntityStrategy.archive : emmaDeleteEntityStrategy;
  }

  /**
   * what to do in Emma when Grouper deletes an entity
   * @param emmaDeleteEntityStrategy
   */
  public void setEmmaDeleteEntityStrategy(EmmaDeleteEntityStrategy emmaDeleteEntityStrategy) {
    this.emmaDeleteEntityStrategy = emmaDeleteEntityStrategy;
  }

  /**
   * Get the Emma external system config ID
   * @return the Emma external system config ID
   */
  public String getEmmaExternalSystemConfigId() {
    return emmaExternalSystemConfigId;
  }

  /**
   * Set the Emma external system config ID
   * @param emmaExternalSystemConfigId the external system config ID to set
   */
  public void setEmmaExternalSystemConfigId(String emmaExternalSystemConfigId) {
    this.emmaExternalSystemConfigId = emmaExternalSystemConfigId;
  }

}
