package edu.internet2.middleware.grouper.app.okta;

import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningConfiguration;
import edu.internet2.middleware.grouper.util.GrouperUtil;


public class GrouperOktaConfiguration extends GrouperProvisioningConfiguration {
  
  private String oktaExternalSystemConfigId;
  

  public String getOktaExternalSystemConfigId() {
    return oktaExternalSystemConfigId;
  }
  
  public void setOktaExternalSystemConfigId(String oktaExternalSystemConfigId) {
    this.oktaExternalSystemConfigId = oktaExternalSystemConfigId;
  }
  

  /**
   * if true, add fields=id to the skinny_users member retrieval so Okta returns only user ids.
   * Okta has to enable this per tenant, so it is opt-in (default false)
   */
  private boolean skinnyUsersFieldsIdOnly = false;

  /**
   * if true, add fields=id to the skinny_users member retrieval so Okta returns only user ids
   * @return true if only ids should be requested
   */
  public boolean isSkinnyUsersFieldsIdOnly() {
    return this.skinnyUsersFieldsIdOnly;
  }

  /**
   * if true, add fields=id to the skinny_users member retrieval so Okta returns only user ids
   * @param skinnyUsersFieldsIdOnly
   */
  public void setSkinnyUsersFieldsIdOnly(boolean skinnyUsersFieldsIdOnly) {
    this.skinnyUsersFieldsIdOnly = skinnyUsersFieldsIdOnly;
  }

  @Override
  public void configureSpecificSettings() {
    this.oktaExternalSystemConfigId = this.retrieveConfigString("oktaExternalSystemConfigId", true);
    this.skinnyUsersFieldsIdOnly = GrouperUtil.booleanValue(this.retrieveConfigBoolean("skinnyUsersFieldsIdOnly", false), false);
  }
  
  @Override
  public int getDaoSleepBeforeSelectAfterInsertMillis() {
    return GrouperUtil.intValue(this.retrieveConfigInt("sleepBeforeSelectAfterInsertMillis", false), 15000);
  }
  
  @Override
  public void configureAfterMetadata() {
    super.configureAfterMetadata();
  }

}
