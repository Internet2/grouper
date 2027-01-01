package edu.internet2.middleware.grouper.app.remedyV2;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import edu.internet2.middleware.grouper.app.provisioning.ProvisioningGroup;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningMembership;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import junit.textui.TestRunner;

/**
 * GRP-7710: the sync-back mirror (grouper_prov_group) keeps every permission group, including the
 * ones which are not Enabled, which the DAO does not manage. When a full sync is served from that
 * mirror, {@link GrouperRemedyTargetDao} filters the reconstructed groups with the same rule as a
 * live retrieve, using the captured {@code status} tag. No Tomcat, no provisioning cycle.
 */
public class GrouperRemedyTargetDaoSyncBackFilterTest extends GrouperTest {

  public GrouperRemedyTargetDaoSyncBackFilterTest() {
  }

  public GrouperRemedyTargetDaoSyncBackFilterTest(String name) {
    super(name);
  }

  public static void main(String[] args) {
    TestRunner.run(new GrouperRemedyTargetDaoSyncBackFilterTest(
        "testFilterTargetGroupsFromSyncBackDropsGroupsWhichAreNotEnabled"));
  }

  /** A live retrieve skips permission groups which are not Enabled, so the cache-reconstructed groups must too. */
  public void testFilterTargetGroupsFromSyncBackDropsGroupsWhichAreNotEnabled() {
    ProvisioningGroup disabled = group("2000000001", "Disabled");
    ProvisioningGroup enabled = group("2000000002", "Enabled");
    ProvisioningGroup untagged = group("2000000003", null);

    List<ProvisioningGroup> result = new GrouperRemedyTargetDao().filterTargetGroupsFromSyncBack(
        new ArrayList<ProvisioningGroup>(Arrays.asList(disabled, enabled, untagged)));

    assertEquals(2, result.size());
    assertTrue("Enabled group kept", result.contains(enabled));
    assertTrue("untagged row kept", result.contains(untagged));
    assertFalse("group which is not Enabled dropped", result.contains(disabled));
  }

  /**
   * Memberships are filtered after groups are seeded: a cached membership of a dropped group is
   * dropped as well.
   */
  public void testFilterTargetMembershipsFromSyncBackDropsMembershipsOfDroppedGroups() {
    GrouperRemedyTargetDao dao = new GrouperRemedyTargetDao();

    dao.filterTargetGroupsFromSyncBack(new ArrayList<ProvisioningGroup>(Arrays.asList(
        group("2000000001", "Disabled"), group("2000000002", "Enabled"))));

    ProvisioningMembership inDisabled = membership("2000000001", "PPL000000000616");
    ProvisioningMembership managed = membership("2000000002", "PPL000000000616");

    List<ProvisioningMembership> result = dao.filterTargetMembershipsFromSyncBack(
        new ArrayList<ProvisioningMembership>(Arrays.asList(inDisabled, managed)));

    assertEquals(1, result.size());
    assertTrue("managed membership kept", result.contains(managed));
  }

  private static ProvisioningGroup group(String id, String status) {
    ProvisioningGroup group = new ProvisioningGroup();
    group.setId(id);
    if (status != null) {
      group.assignAttributeValue(GrouperRemedyProvisioningTargetNativeSync.ATTR_STATUS, status);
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
