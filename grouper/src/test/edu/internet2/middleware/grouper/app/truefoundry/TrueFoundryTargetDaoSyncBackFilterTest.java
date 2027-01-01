package edu.internet2.middleware.grouper.app.truefoundry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import edu.internet2.middleware.grouper.app.provisioning.ProvisioningEntity;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningGroup;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningMembership;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import junit.textui.TestRunner;

/**
 * GRP-7710: the sync-back mirror (grouper_prov_user / grouper_prov_group) keeps every target object,
 * including the ones the DAO does not manage (inactive users, ignored emails, roles which are not
 * account or tenant scoped, the team-manager role, ignored roles, the everyone team). When a full
 * sync is served from that mirror, {@link TrueFoundryTargetDao} filters the reconstructed objects with
 * the same rules as a live retrieve, using the captured tags. No Tomcat, no provisioning cycle.
 */
public class TrueFoundryTargetDaoSyncBackFilterTest extends GrouperTest {

  public TrueFoundryTargetDaoSyncBackFilterTest() {
  }

  public TrueFoundryTargetDaoSyncBackFilterTest(String name) {
    super(name);
  }

  public static void main(String[] args) {
    TestRunner.run(new TrueFoundryTargetDaoSyncBackFilterTest(
        "testFilterTargetGroupsFromSyncBackDropsUnmanagedRolesAndEveryoneTeam"));
  }

  /**
   * A live retrieve skips inactive users and ignored emails, so the cache-reconstructed users must
   * too. A row with no tags is kept.
   */
  public void testFilterTargetEntitiesFromSyncBackDropsInactiveAndIgnoredUsers() {
    ProvisioningEntity inactive = entity("u1", Boolean.FALSE, "gone@school.edu");
    ProvisioningEntity ignored = entity("u2", Boolean.TRUE, "Admin@School.edu");
    ProvisioningEntity managed = entity("u3", Boolean.TRUE, "jane@school.edu");
    ProvisioningEntity untagged = entity("u4", null, null);

    List<ProvisioningEntity> result = daoIgnoring("admin@school.edu", null).filterTargetEntitiesFromSyncBack(
        new ArrayList<ProvisioningEntity>(Arrays.asList(inactive, ignored, managed, untagged)));

    assertEquals(2, result.size());
    assertTrue("managed user kept", result.contains(managed));
    assertTrue("untagged row kept", result.contains(untagged));
    assertFalse("inactive user dropped", result.contains(inactive));
    assertFalse("ignored email dropped (case insensitive)", result.contains(ignored));
  }

  /**
   * A live retrieve skips roles which are not account or tenant scoped, the team-manager role, ignored
   * roles and the everyone team, so the cache-reconstructed groups must too.
   */
  public void testFilterTargetGroupsFromSyncBackDropsUnmanagedRolesAndEveryoneTeam() {
    ProvisioningGroup workspaceRole = group("r1", "workspace-admin", TrueFoundryGroup.GROUP_TYPE_ROLE, "workspace");
    ProvisioningGroup teamManager = group("r2", TrueFoundryApiCommands.ROLE_NAME_TEAM_MANAGER, TrueFoundryGroup.GROUP_TYPE_ROLE, "account");
    ProvisioningGroup ignoredRole = group("r3", "read-only-member", TrueFoundryGroup.GROUP_TYPE_ROLE, "account");
    ProvisioningGroup accountRole = group("r4", "member", TrueFoundryGroup.GROUP_TYPE_ROLE, "account");
    ProvisioningGroup tenantRole = group("r5", "tenant-admin", TrueFoundryGroup.GROUP_TYPE_ROLE, "tenant");
    ProvisioningGroup untaggedResourceTypeRole = group("r6", "custom", TrueFoundryGroup.GROUP_TYPE_ROLE, null);
    ProvisioningGroup everyone = group("t1", TrueFoundryApiCommands.TEAM_NAME_EVERYONE, TrueFoundryGroup.GROUP_TYPE_TEAM, null);
    ProvisioningGroup team = group("t2", "platform", TrueFoundryGroup.GROUP_TYPE_TEAM, null);

    List<ProvisioningGroup> result = daoIgnoring(null, "read-only-member").filterTargetGroupsFromSyncBack(
        new ArrayList<ProvisioningGroup>(Arrays.asList(workspaceRole, teamManager, ignoredRole, accountRole,
            tenantRole, untaggedResourceTypeRole, everyone, team)));

    assertEquals(4, result.size());
    assertTrue("account role kept", result.contains(accountRole));
    assertTrue("tenant role kept", result.contains(tenantRole));
    assertTrue("role with no resourceType tag kept", result.contains(untaggedResourceTypeRole));
    assertTrue("team kept", result.contains(team));
    assertFalse("workspace scoped role dropped", result.contains(workspaceRole));
    assertFalse("team-manager role dropped", result.contains(teamManager));
    assertFalse("ignored role dropped", result.contains(ignoredRole));
    assertFalse("everyone team dropped", result.contains(everyone));
  }

  /**
   * Memberships are filtered after users and groups are seeded: a cached membership of a dropped
   * group or of a dropped user is dropped as well.
   */
  public void testFilterTargetMembershipsFromSyncBackDropsMembershipsOfUnmanagedObjects() {
    TrueFoundryTargetDao dao = daoIgnoring(null, null);

    dao.filterTargetGroupsFromSyncBack(new ArrayList<ProvisioningGroup>(Arrays.asList(
        group("t1", TrueFoundryApiCommands.TEAM_NAME_EVERYONE, TrueFoundryGroup.GROUP_TYPE_TEAM, null),
        group("t2", "platform", TrueFoundryGroup.GROUP_TYPE_TEAM, null))));
    dao.filterTargetEntitiesFromSyncBack(new ArrayList<ProvisioningEntity>(Arrays.asList(
        entity("u1", Boolean.FALSE, "gone@school.edu"), entity("u3", Boolean.TRUE, "jane@school.edu"))));

    ProvisioningMembership inEveryone = membership("t1", "u3");
    ProvisioningMembership ofInactive = membership("t2", "u1");
    ProvisioningMembership managed = membership("t2", "u3");

    List<ProvisioningMembership> result = dao.filterTargetMembershipsFromSyncBack(
        new ArrayList<ProvisioningMembership>(Arrays.asList(inEveryone, ofInactive, managed)));

    assertEquals(1, result.size());
    assertTrue("managed membership kept", result.contains(managed));
  }

  /**
   * @param ignoreUserEmail lower case email to ignore, or null
   * @param ignoreRole lower case role name to ignore, or null
   * @return a dao whose sync-back filters use these settings, with no provisioner
   */
  private static TrueFoundryTargetDao daoIgnoring(String ignoreUserEmail, String ignoreRole) {
    final TrueFoundrySettings settings = new TrueFoundrySettings();
    settings.setIgnoreUserEmails(ignoreUserEmail == null ? null : GrouperUtil.toSet(ignoreUserEmail));
    settings.setIgnoreRoleNames(ignoreRole == null ? null : GrouperUtil.toSet(ignoreRole));
    return new TrueFoundryTargetDao() {
      @Override
      protected TrueFoundrySettings trueFoundrySettingsForSyncBackFilter() {
        return settings;
      }
    };
  }

  private static ProvisioningEntity entity(String id, Boolean active, String email) {
    ProvisioningEntity entity = new ProvisioningEntity();
    entity.setId(id);
    if (active != null) {
      entity.assignAttributeValue(TrueFoundryProvisioningTargetNativeSync.ATTR_ACTIVE, active);
    }
    if (email != null) {
      entity.assignAttributeValue(TrueFoundryProvisioningTargetNativeSync.ATTR_EMAIL, email);
    }
    return entity;
  }

  private static ProvisioningGroup group(String id, String name, String groupType, String resourceType) {
    ProvisioningGroup group = new ProvisioningGroup();
    group.setId(id);
    group.assignAttributeValue(TrueFoundryProvisioningTargetNativeSync.ATTR_NAME, name);
    group.assignAttributeValue(TrueFoundryProvisioningTargetNativeSync.ATTR_GROUP_TYPE, groupType);
    if (resourceType != null) {
      group.assignAttributeValue(TrueFoundryProvisioningTargetNativeSync.ATTR_RESOURCE_TYPE, resourceType);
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
