package edu.internet2.middleware.grouper.app.freshServiceRequester;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import edu.internet2.middleware.grouper.app.provisioning.ProvisioningEntity;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningGroup;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningMembership;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import junit.textui.TestRunner;

/**
 * GRP-7691: the sync-back mirror (grouper_prov_user / grouper_prov_group) keeps every target object,
 * including the ones the DAO does not manage (agents, inactive requesters, rule-based groups). When a
 * full sync is served from that mirror, {@link FreshRequesterTargetDao} filters the reconstructed
 * objects with the same rules as a live retrieve, using the captured tags ({@code is_agent},
 * {@code active}, {@code type}). No Tomcat, no provisioning cycle.
 */
public class FreshRequesterTargetDaoSyncBackFilterTest extends GrouperTest {

  public FreshRequesterTargetDaoSyncBackFilterTest() {
  }

  public FreshRequesterTargetDaoSyncBackFilterTest(String name) {
    super(name);
  }

  public static void main(String[] args) {
    TestRunner.run(new FreshRequesterTargetDaoSyncBackFilterTest(
        "testFilterTargetEntitiesFromSyncBackDropsAgentsAndInactiveRequesters"));
  }

  /**
   * A live retrieve skips agents and inactive requesters, so the cache-reconstructed users must too.
   * A row with no tags (captured before the tags existed, when only managed users were captured) is
   * kept.
   */
  public void testFilterTargetEntitiesFromSyncBackDropsAgentsAndInactiveRequesters() {
    ProvisioningEntity agent = entity("5001", Boolean.TRUE, Boolean.TRUE);
    ProvisioningEntity inactive = entity("5002", Boolean.FALSE, Boolean.FALSE);
    ProvisioningEntity managed = entity("5003", Boolean.FALSE, Boolean.TRUE);
    ProvisioningEntity untagged = entity("5004", null, null);

    List<ProvisioningEntity> result = new FreshRequesterTargetDao().filterTargetEntitiesFromSyncBack(
        new ArrayList<ProvisioningEntity>(Arrays.asList(agent, inactive, managed, untagged)));

    assertEquals(2, result.size());
    assertTrue("managed requester kept", result.contains(managed));
    assertTrue("untagged (pre-upgrade) row kept", result.contains(untagged));
    assertFalse("agent dropped", result.contains(agent));
    assertFalse("inactive requester dropped", result.contains(inactive));
  }

  /** A live retrieve skips rule-based groups, so the cache-reconstructed groups must too. */
  public void testFilterTargetGroupsFromSyncBackDropsRuleBasedGroups() {
    ProvisioningGroup ruleBased = group("9001", "rule_based");
    ProvisioningGroup manual = group("9002", "manual");
    ProvisioningGroup untagged = group("9003", null);

    List<ProvisioningGroup> result = new FreshRequesterTargetDao().filterTargetGroupsFromSyncBack(
        new ArrayList<ProvisioningGroup>(Arrays.asList(ruleBased, manual, untagged)));

    assertEquals(2, result.size());
    assertTrue("manual group kept", result.contains(manual));
    assertTrue("untagged (pre-upgrade) row kept", result.contains(untagged));
    assertFalse("rule-based group dropped", result.contains(ruleBased));
  }

  /**
   * Memberships are filtered after users and groups are seeded: a cached membership of a dropped
   * rule-based group or of a dropped agent / inactive requester is dropped as well.
   */
  public void testFilterTargetMembershipsFromSyncBackDropsMembershipsOfUnmanagedObjects() {
    FreshRequesterTargetDao dao = new FreshRequesterTargetDao();

    dao.filterTargetGroupsFromSyncBack(new ArrayList<ProvisioningGroup>(Arrays.asList(
        group("9001", "rule_based"), group("9002", "manual"))));
    dao.filterTargetEntitiesFromSyncBack(new ArrayList<ProvisioningEntity>(Arrays.asList(
        entity("5001", Boolean.TRUE, Boolean.TRUE), entity("5002", Boolean.FALSE, Boolean.FALSE),
        entity("5003", Boolean.FALSE, Boolean.TRUE))));

    ProvisioningMembership inRuleBasedGroup = membership("9001", "5003");
    ProvisioningMembership ofAgent = membership("9002", "5001");
    ProvisioningMembership ofInactive = membership("9002", "5002");
    ProvisioningMembership managed = membership("9002", "5003");

    List<ProvisioningMembership> result = dao.filterTargetMembershipsFromSyncBack(
        new ArrayList<ProvisioningMembership>(Arrays.asList(inRuleBasedGroup, ofAgent, ofInactive, managed)));

    assertEquals(1, result.size());
    assertTrue("managed membership kept", result.contains(managed));
  }

  private static ProvisioningEntity entity(String id, Boolean isAgent, Boolean active) {
    ProvisioningEntity entity = new ProvisioningEntity();
    entity.setId(id);
    if (isAgent != null) {
      entity.assignAttributeValue("is_agent", isAgent);
    }
    if (active != null) {
      entity.assignAttributeValue("active", active);
    }
    return entity;
  }

  private static ProvisioningGroup group(String id, String type) {
    ProvisioningGroup group = new ProvisioningGroup();
    group.setId(id);
    if (type != null) {
      group.assignAttributeValue("type", type);
    }
    return group;
  }

  private static ProvisioningMembership membership(String groupId, String userId) {
    ProvisioningMembership membership = new ProvisioningMembership();
    membership.setProvisioningGroupId(groupId);
    membership.setProvisioningEntityId(userId);
    return membership;
  }

}
