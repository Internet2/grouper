package edu.internet2.middleware.grouper.app.sqlProvisioning;

import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningConfigurationAttribute;

public class SqlGrouperProvisioningConfigurationAttribute extends GrouperProvisioningConfigurationAttribute {
  
  private String storageType;
  
  /**
   * if this membership attribute is in the WHERE clause of membership updates and deletes,
   * in addition to the membership group and entity foreign key columns
   */
  private boolean matchingKey;

  /**
   * if this membership attribute is in the WHERE clause of membership updates and deletes
   * @return true if so
   */
  public boolean isMatchingKey() {
    return matchingKey;
  }

  /**
   * if this membership attribute is in the WHERE clause of membership updates and deletes
   * @param matchingKey
   */
  public void setMatchingKey(boolean matchingKey) {
    this.matchingKey = matchingKey;
  }

  
  public String getStorageType() {
    return storageType;
  }

  
  public void setStorageType(String storageType) {
    this.storageType = storageType;
  }
  
}
