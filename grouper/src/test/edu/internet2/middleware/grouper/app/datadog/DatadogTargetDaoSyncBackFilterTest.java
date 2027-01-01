package edu.internet2.middleware.grouper.app.datadog;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import edu.internet2.middleware.grouper.app.provisioning.ProvisioningEntity;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningGroup;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningMembership;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import junit.textui.TestRunner;

/**
 * GRP-7710: the sync-back mirror (grouper_prov_user / grouper_prov_group) keeps every target object,
 * including the ones the DAO does not manage (service accounts, disabled users, ignored emails,
 * ignored roles). When a full sync is served from that mirror, {@link DatadogTargetDao} filters the
 * reconstructed objects with the same rules as a live retrieve, using the captured tags. No Tomcat,
 * no provisioning cycle.
 */
public class DatadogTargetDaoSyncBackFilterTest extends GrouperTest {

  public DatadogTargetDaoSyncBackFilterTest() {
  }

  public DatadogTargetDaoSyncBackFilterTest(String name) {
    super(name);
  }

  public static void main(String[] args) {
    TestRunner.run(new DatadogTargetDaoSyncBackFilterTest(
        "testFilterTargetEntitiesFromSyncBackDropsUnmanagedUsers"));
  }

  /**
   * A live retrieve skips service accounts, disabled users and ignored emails (checked against email
   * and handle), so the cache-reconstructed users must too. A row with no tags is kept.
   */
  public void testFilterTargetEntitiesFromSyncBackDropsUnmanagedUsers() {
    ProvisioningEntity serviceAccount = entity("u1", Boolean.TRUE, Boolean.FALSE, "ci@school.edu", "ci@school.edu");
    ProvisioningEntity disabled = entity("u2", Boolean.FALSE, Boolean.TRUE, "gone@school.edu", "gone@school.edu");
    ProvisioningEntity ignoredEmail = entity("u3", Boolean.FALSE, Boolean.FALSE, "Admin@School.edu", "admin");
    ProvisioningEntity ignoredHandle = entity("u4", Boolean.FALSE, Boolean.FALSE, "other@school.edu", "admin@school.edu");
    ProvisioningEntity managed = entity("u5", Boolean.FALSE, Boolean.FALSE, "jane@school.edu", "jane@school.edu");
    ProvisioningEntity untagged = entity("u6", null, null, null, null);

    List<ProvisioningEntity> result = daoIgnoring("admin@school.edu", null).filterTargetEntitiesFromSyncBack(
        new ArrayList<ProvisioningEntity>(Arrays.asList(serviceAccount, disabled, ignoredEmail, ignoredHandle, managed, untagged)));

    assertEquals(2, result.size());
    assertTrue("managed user kept", result.contains(managed));
    assertTrue("untagged row kept", result.contains(untagged));
    assertFalse("service account dropped", result.contains(serviceAccount));
    assertFalse("disabled user dropped", result.contains(disabled));
    assertFalse("ignored email dropped (case insensitive)", result.contains(ignoredEmail));
    assertFalse("ignored handle dropped", result.contains(ignoredHandle));
  }

  /** A live retrieve skips ignored roles (not teams), so the cache-reconstructed groups must too. */
  public void testFilterTargetGroupsFromSyncBackDropsIgnoredRoles() {
    ProvisioningGroup ignoredRole = group("r1", "Datadog Admin Role", "role");
    ProvisioningGroup managedRole = group("r2", "Datadog Standard Role", "role");
    ProvisioningGroup teamWithIgnoredName = group("t1", "Datadog Admin Role", "team");
    ProvisioningGroup untagged = group("r3", null, null);

    List<ProvisioningGroup> result = daoIgnoring(null, "datadog admin role").filterTargetGroupsFromSyncBack(
        new ArrayList<ProvisioningGroup>(Arrays.asList(ignoredRole, managedRole, teamWithIgnoredName, untagged)));

    assertEquals(3, result.size());
    assertTrue("managed role kept", result.contains(managedRole));
    assertTrue("a team is not filtered by the role ignore list", result.contains(teamWithIgnoredName));
    assertTrue("untagged row kept", result.contains(untagged));
    assertFalse("ignored role dropped", result.contains(ignoredRole));
  }

  /**
   * Memberships are filtered after users and groups are seeded: a cached membership of a dropped
   * role or of a dropped user is dropped as well.
   */
  public void testFilterTargetMembershipsFromSyncBackDropsMembershipsOfUnmanagedObjects() {
    DatadogTargetDao dao = daoIgnoring(null, "datadog admin role");

    dao.filterTargetGroupsFromSyncBack(new ArrayList<ProvisioningGroup>(Arrays.asList(
        group("r1", "Datadog Admin Role", "role"), group("r2", "Datadog Standard Role", "role"))));
    dao.filterTargetEntitiesFromSyncBack(new ArrayList<ProvisioningEntity>(Arrays.asList(
        entity("u1", Boolean.TRUE, Boolean.FALSE, "ci@school.edu", null),
        entity("u2", Boolean.FALSE, Boolean.TRUE, "gone@school.edu", null),
        entity("u5", Boolean.FALSE, Boolean.FALSE, "jane@school.edu", null))));

    ProvisioningMembership inIgnoredRole = membership("r1", "u5");
    ProvisioningMembership ofServiceAccount = membership("r2", "u1");
    ProvisioningMembership ofDisabled = membership("r2", "u2");
    ProvisioningMembership managed = membership("r2", "u5");

    List<ProvisioningMembership> result = dao.filterTargetMembershipsFromSyncBack(
        new ArrayList<ProvisioningMembership>(Arrays.asList(inIgnoredRole, ofServiceAccount, ofDisabled, managed)));

    assertEquals(1, result.size());
    assertTrue("managed membership kept", result.contains(managed));
  }

  /**
   * @param ignoreUserEmail lower case email to ignore, or null
   * @param ignoreRole lower case role name to ignore, or null
   * @return a dao whose sync-back filters use these settings, with no provisioner
   */
  private static DatadogTargetDao daoIgnoring(String ignoreUserEmail, String ignoreRole) {
    final DatadogSettings datadogSettings = new DatadogSettings();
    if (ignoreUserEmail != null) {
      datadogSettings.getIgnoreUserEmails().add(ignoreUserEmail);
    }
    if (ignoreRole != null) {
      datadogSettings.getIgnoreRoles().add(ignoreRole);
    }
    return new DatadogTargetDao() {
      @Override
      protected DatadogSettings datadogSettingsForSyncBackFilter() {
        return datadogSettings;
      }
    };
  }

  private static ProvisioningEntity entity(String id, Boolean serviceAccount, Boolean disabled, String email, String handle) {
    ProvisioningEntity entity = new ProvisioningEntity();
    entity.setId(id);
    if (serviceAccount != null) {
      entity.assignAttributeValue(DatadogProvisioningTargetNativeSync.ATTR_SERVICE_ACCOUNT, serviceAccount);
    }
    if (disabled != null) {
      entity.assignAttributeValue(DatadogProvisioningTargetNativeSync.ATTR_DISABLED, disabled);
    }
    if (email != null) {
      entity.assignAttributeValue(DatadogProvisioningTargetNativeSync.ATTR_EMAIL, email);
    }
    if (handle != null) {
      entity.assignAttributeValue(DatadogProvisioningTargetNativeSync.ATTR_HANDLE, handle);
    }
    return entity;
  }

  private static ProvisioningGroup group(String id, String name, String groupType) {
    ProvisioningGroup group = new ProvisioningGroup();
    group.setId(id);
    if (name != null) {
      group.assignAttributeValue(DatadogProvisioningTargetNativeSync.ATTR_NAME, name);
    }
    if (groupType != null) {
      group.assignAttributeValue(DatadogProvisioningTargetNativeSync.ATTR_GROUP_TYPE, groupType);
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
