package edu.internet2.middleware.grouper.app.freshServiceAgent;

import java.util.List;

import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningLogic;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningGroup;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveMembershipsByGroupsRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveMembershipsByGroupsResponse;
import edu.internet2.middleware.grouper.util.GrouperUtil;

/**
 * An agent only has a role if it is in the workspace of the Grouper group.  A full sync retrieves the target data before
 * the Grouper data, so the workspace of a role is not known yet.  The memberships of roles are retrieved
 * after the target roles are matched with the Grouper groups
 */
public class FreshAgentProvisioningLogic extends GrouperProvisioningLogic {

  /**
   * @return the Freshservice dao
   */
  private FreshAgentTargetDao freshAgentTargetDao() {
    return (FreshAgentTargetDao) this.getGrouperProvisioner().retrieveGrouperProvisioningTargetDaoAdapter().getWrappedDao();
  }

  /**
   * retrieve everything except the memberships of roles
   */
  @Override
  public void retrieveAllData() {
    this.freshAgentTargetDao().setDeferRoleMemberships(true);
    try {
      super.retrieveAllData();
    } finally {
      this.freshAgentTargetDao().setDeferRoleMemberships(false);
    }
  }

  /**
   * the groups are matched, so retrieve the memberships of the roles which were skipped in retrieveAllData
   */
  @Override
  public void retrieveFullIndividualTargetMemberships() {
    List<ProvisioningGroup> targetRoles = this.freshAgentTargetDao().retrieveAndClearDeferredRoles();
    if (GrouperUtil.length(targetRoles) > 0) {
      TargetDaoRetrieveMembershipsByGroupsResponse targetDaoRetrieveMembershipsByGroupsResponse =
          this.getGrouperProvisioner().retrieveGrouperProvisioningTargetDaoAdapter().retrieveMembershipsByGroups(
              new TargetDaoRetrieveMembershipsByGroupsRequest(targetRoles));
      if (targetDaoRetrieveMembershipsByGroupsResponse != null) {
        this.processTargetDataMemberships(targetDaoRetrieveMembershipsByGroupsResponse.getTargetMemberships(), false);
      }
    }
    super.retrieveFullIndividualTargetMemberships();
  }

}
