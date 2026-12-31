package edu.internet2.middleware.grouper.app.freshServiceAgent;

import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioner;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningConfiguration;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningLogic;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningObjectMetadata;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningTargetNativeSync;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.GrouperProvisionerTargetDaoBase;
import edu.internet2.middleware.grouper.app.tableSync.GrouperProvisioningSyncIntegration;

public class FreshAgentProvisioner extends GrouperProvisioner {

  @Override
  protected Class<? extends GrouperProvisionerTargetDaoBase> grouperTargetDaoClass() {
    return FreshAgentTargetDao.class;
  }

  @Override
  protected Class<? extends GrouperProvisioningConfiguration> grouperProvisioningConfigurationClass() {
    return FreshAgentConfiguration.class;
  }

  @Override
  protected Class<? extends GrouperProvisioningTargetNativeSync> grouperProvisioningTargetNativeSyncClass() {
    return FreshAgentProvisioningTargetNativeSync.class;
  }

  /**
   * keeps the metadata of deleted groups
   */
  @Override
  protected Class<? extends GrouperProvisioningSyncIntegration> grouperProvisioningSyncIntegrationClass() {
    return FreshAgentProvisioningSyncIntegration.class;
  }

  /**
   * retrieves the memberships of roles after the groups are matched
   */
  @Override
  protected Class<? extends GrouperProvisioningLogic> grouperProvisioningLogicClass() {
    return FreshAgentProvisioningLogic.class;
  }

  /**
   * group type (agent group or role) and workspace id metadata if provisionRoles is on
   */
  @Override
  protected Class<? extends GrouperProvisioningObjectMetadata> grouperProvisioningObjectMetadataClass() {
    return FreshAgentSyncObjectMetadata.class;
  }

}
