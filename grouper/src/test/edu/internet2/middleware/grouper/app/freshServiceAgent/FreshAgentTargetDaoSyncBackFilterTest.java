package edu.internet2.middleware.grouper.app.freshServiceAgent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import edu.internet2.middleware.grouper.app.provisioning.ProvisioningEntity;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningMembership;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import junit.textui.TestRunner;

/**
 * GRP-7710: the sync-back mirror (grouper_prov_user) keeps every agent, including the inactive ones
 * the DAO does not manage. When a full sync is served from that mirror, {@link FreshAgentTargetDao}
 * filters the reconstructed agents with the same rule as a live retrieve, using the captured
 * {@code active} tag. No Tomcat, no provisioning cycle.
 */
public class FreshAgentTargetDaoSyncBackFilterTest extends GrouperTest {

  public FreshAgentTargetDaoSyncBackFilterTest() {
  }

  public FreshAgentTargetDaoSyncBackFilterTest(String name) {
    super(name);
  }

  public static void main(String[] args) {
    TestRunner.run(new FreshAgentTargetDaoSyncBackFilterTest(
        "testFilterTargetEntitiesFromSyncBackDropsInactiveAgents"));
  }

  /** A live retrieve skips inactive agents, so the cache-reconstructed users must too. Untagged rows are kept. */
  public void testFilterTargetEntitiesFromSyncBackDropsInactiveAgents() {
    ProvisioningEntity inactive = entity("5001", Boolean.FALSE);
    ProvisioningEntity active = entity("5002", Boolean.TRUE);
    ProvisioningEntity untagged = entity("5003", null);

    List<ProvisioningEntity> result = new FreshAgentTargetDao().filterTargetEntitiesFromSyncBack(
        new ArrayList<ProvisioningEntity>(Arrays.asList(inactive, active, untagged)));

    assertEquals(2, result.size());
    assertTrue("active agent kept", result.contains(active));
    assertTrue("untagged row kept", result.contains(untagged));
    assertFalse("inactive agent dropped", result.contains(inactive));
  }

  /**
   * Memberships are filtered after users are seeded: a cached group or role membership of a dropped
   * inactive agent is dropped as well.
   */
  public void testFilterTargetMembershipsFromSyncBackDropsMembershipsOfInactiveAgents() {
    FreshAgentTargetDao dao = new FreshAgentTargetDao();

    dao.filterTargetEntitiesFromSyncBack(new ArrayList<ProvisioningEntity>(Arrays.asList(
        entity("5001", Boolean.FALSE), entity("5002", Boolean.TRUE))));

    ProvisioningMembership groupOfInactive = membership("8070026", "5001");
    ProvisioningMembership roleOfInactive = membership("role_123", "5001");
    ProvisioningMembership managed = membership("8070026", "5002");

    List<ProvisioningMembership> result = dao.filterTargetMembershipsFromSyncBack(
        new ArrayList<ProvisioningMembership>(Arrays.asList(groupOfInactive, roleOfInactive, managed)));

    assertEquals(1, result.size());
    assertTrue("managed membership kept", result.contains(managed));
  }

  private static ProvisioningEntity entity(String id, Boolean active) {
    ProvisioningEntity entity = new ProvisioningEntity();
    entity.setId(id);
    if (active != null) {
      entity.assignAttributeValue(FreshAgentProvisioningTargetNativeSync.ATTR_ACTIVE, active);
    }
    return entity;
  }

  private static ProvisioningMembership membership(String groupId, String userId) {
    ProvisioningMembership membership = new ProvisioningMembership();
    membership.setProvisioningGroupId(groupId);
    membership.setProvisioningEntityId(userId);
    return membership;
  }

}
