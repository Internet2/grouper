package edu.internet2.middleware.grouper.app.emma;

import java.util.Arrays;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;

import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningNativeAttributeConfig;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningTargetNativeGroup;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningTargetNativeUser;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import junit.textui.TestRunner;

/**
 * Unit tests for {@link EmmaProvisioningTargetNativeSync}: exercise the raw-JSON build path
 * (group + member) in isolation -- no Tomcat, no provisioning cycle, no mock.
 *
 * <p>Locks in the default capture list (email, member status, first/last name nested under
 * "fields", group name from group_name), exclusion of the id fields (they are the target id
 * columns), type coercion, and that an operator can capture any Emma JSON field by name/path,
 * including custom fields under /fields/ which the typed bean only models generically.</p>
 */
public class EmmaProvisioningTargetNativeSyncTest extends GrouperTest {

  /**
   *
   */
  public EmmaProvisioningTargetNativeSyncTest() {
  }

  /**
   * @param name
   */
  public EmmaProvisioningTargetNativeSyncTest(String name) {
    super(name);
  }

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new EmmaProvisioningTargetNativeSyncTest("testBuildNativeUserAppliesDefaults"));
  }

  /**
   * A sample Emma member JSON as returned by GET /members/{id}
   */
  private static final String USER_JSON = "{"
      + "\"member_id\":200,"
      + "\"account_id\":123456,"
      + "\"email\":\"jsmith@test.edu\","
      + "\"member_status_id\":\"a\","
      + "\"status\":\"active\","
      + "\"member_since\":\"@D:2026-01-01T00:00:00\","
      + "\"last_modified_at\":null,"
      + "\"deleted_at\":null,"
      + "\"fields\":{\"first_name\":\"Jane\",\"last_name\":\"Smith\",\"penn_id\":\"12345678\",\"gpa\":3.5}"
      + "}";

  /**
   * A sample Emma group JSON as returned by GET /groups/{id}
   */
  private static final String GROUP_JSON = "{"
      + "\"member_group_id\":150,"
      + "\"account_id\":123456,"
      + "\"group_name\":\"testGroup\","
      + "\"group_type\":\"g\","
      + "\"active_count\":7,"
      + "\"error_count\":0,"
      + "\"optout_count\":1,"
      + "\"deleted_at\":null,"
      + "\"purged_at\":null"
      + "}";

  // ===================== member build (JSON -> native bean) =====================

  public void testBuildNativeUserNullReturnsNull() {
    assertNull(defaultsSync().buildNativeUserFromJson(null));
  }

  public void testBuildNativeUserMissingIdReturnsNull() {
    JsonNode user = GrouperUtil.jsonJacksonNode("{\"email\":\"alice@test.edu\"}");
    assertNull("member without /member_id should not produce a bean", defaultsSync().buildNativeUserFromJson(user));
  }

  /**
   * defaults: email, memberStatusId, firstName, lastName
   */
  public void testBuildNativeUserAppliesDefaults() {
    GrouperProvisioningTargetNativeUser bean = defaultsSync().buildNativeUserFromJson(GrouperUtil.jsonJacksonNode(USER_JSON));

    assertEquals("200", bean.getTargetId());
    assertEquals("jsmith@test.edu", bean.getAttributes().get("email"));
    assertEquals("a", bean.getAttributes().get("memberStatusId"));
    assertEquals("Jane", bean.getAttributes().get("firstName"));
    assertEquals("Smith", bean.getAttributes().get("lastName"));
    assertFalse("member_id is the target_user_id column, not an attribute", bean.getAttributes().containsKey("member_id"));
    assertFalse("penn_id is not a default", bean.getAttributes().containsKey("penn_id"));
    assertEquals(4, bean.getAttributes().size());
  }

  /**
   * a default field absent from the JSON writes no attribute
   */
  public void testBuildNativeUserSkipsMissingDefaults() {
    JsonNode user = GrouperUtil.jsonJacksonNode("{\"member_id\":222,\"email\":\"x@y.edu\"}");
    GrouperProvisioningTargetNativeUser bean = defaultsSync().buildNativeUserFromJson(user);

    assertEquals("222", bean.getTargetId());
    assertEquals("x@y.edu", bean.getAttributes().get("email"));
    assertFalse(bean.getAttributes().containsKey("firstName"));
    assertFalse(bean.getAttributes().containsKey("memberStatusId"));
  }

  /**
   * operator configured fields, including custom fields by path
   */
  public void testBuildNativeUserCapturesOperatorConfiguredFields() {
    EmmaProvisioningTargetNativeSync sync = syncWithEntityAttrs(Arrays.asList(
        attr("pennId", "/fields/penn_id", null),
        attr("gpa", "/fields/gpa", null),
        attr("member_since", null, "timestamp")));
    GrouperProvisioningTargetNativeUser bean = sync.buildNativeUserFromJson(GrouperUtil.jsonJacksonNode(USER_JSON));

    assertEquals("12345678", bean.getAttributes().get("pennId"));
    assertEquals(Double.valueOf(3.5), bean.getAttributes().get("gpa"));
    assertEquals("@D:2026-01-01T00:00:00", bean.getAttributes().get("member_since"));
  }

  // ===================== group build (JSON -> native bean) =====================

  public void testBuildNativeGroupNullReturnsNull() {
    assertNull(defaultsSync().buildNativeGroupFromJson(null));
  }

  public void testBuildNativeGroupMissingIdReturnsNull() {
    JsonNode group = GrouperUtil.jsonJacksonNode("{\"group_name\":\"g\"}");
    assertNull("group without /member_group_id should not produce a bean", defaultsSync().buildNativeGroupFromJson(group));
  }

  /**
   * default: name from /group_name
   */
  public void testBuildNativeGroupAppliesDefaults() {
    GrouperProvisioningTargetNativeGroup bean = defaultsSync().buildNativeGroupFromJson(GrouperUtil.jsonJacksonNode(GROUP_JSON));

    assertEquals("150", bean.getTargetId());
    assertEquals("testGroup", bean.getAttributes().get("name"));
    assertFalse("member_group_id is the target_group_id column, not an attribute", bean.getAttributes().containsKey("member_group_id"));
    assertFalse("active_count is not a default", bean.getAttributes().containsKey("active_count"));
    assertEquals(1, bean.getAttributes().size());
  }

  /**
   * operator configured group fields with coercion
   */
  public void testBuildNativeGroupCapturesOperatorConfiguredFieldsWithCoercion() {
    EmmaProvisioningTargetNativeSync sync = syncWithGroupAttrs(Arrays.asList(
        attr("active_count", null, "integer"),
        attr("optout_count", null, "string"),
        attr("group_type", null, null)));
    GrouperProvisioningTargetNativeGroup bean = sync.buildNativeGroupFromJson(GrouperUtil.jsonJacksonNode(GROUP_JSON));

    assertEquals(Long.valueOf(7L), bean.getAttributes().get("active_count"));
    assertEquals("1", bean.getAttributes().get("optout_count"));
    assertEquals("g", bean.getAttributes().get("group_type"));
  }

  // ===================== static dispatchers (no provisioner on ThreadLocal) =====================

  public void testCaptureFromCurrentProvisionerNoCrashWhenNoProvisioner() {
    EmmaProvisioningTargetNativeSync.captureUserJsonFromCurrentProvisioner(GrouperUtil.jsonJacksonNode(USER_JSON));
    EmmaProvisioningTargetNativeSync.captureGroupJsonFromCurrentProvisioner(GrouperUtil.jsonJacksonNode(GROUP_JSON));
    EmmaProvisioningTargetNativeSync.captureMembershipInsertFromCurrentProvisioner("150", "200");
    EmmaProvisioningTargetNativeSync.captureMembershipDeleteFromCurrentProvisioner("150", "200");
    EmmaProvisioningTargetNativeSync.captureMembershipsForGroupForCurrentProvisioner("150", null);
  }

  // ===================== helpers =====================

  /**
   * @param name
   * @param path
   * @param type
   * @return the config
   */
  private static GrouperProvisioningNativeAttributeConfig attr(String name, String path, String type) {
    GrouperProvisioningNativeAttributeConfig cfg = new GrouperProvisioningNativeAttributeConfig();
    cfg.setName(name);
    cfg.setPath(path);
    cfg.setType(type);
    return cfg;
  }

  /**
   * sync that returns the built-in Emma defaults without consulting a live provisioner
   * @return the sync
   */
  private static EmmaProvisioningTargetNativeSync defaultsSync() {
    return new EmmaProvisioningTargetNativeSync() {
      @Override
      public List<GrouperProvisioningNativeAttributeConfig> effectiveNativeAttributeConfigsEntities() {
        return getDefaultNativeAttributeConfigsEntities();
      }
      @Override
      public List<GrouperProvisioningNativeAttributeConfig> effectiveNativeAttributeConfigsGroups() {
        return getDefaultNativeAttributeConfigsGroups();
      }
    };
  }

  /**
   * sync whose entity capture list is exactly entityAttrs (simulates operator config)
   * @param entityAttrs
   * @return the sync
   */
  private static EmmaProvisioningTargetNativeSync syncWithEntityAttrs(final List<GrouperProvisioningNativeAttributeConfig> entityAttrs) {
    return new EmmaProvisioningTargetNativeSync() {
      @Override
      public List<GrouperProvisioningNativeAttributeConfig> effectiveNativeAttributeConfigsEntities() {
        return entityAttrs;
      }
    };
  }

  /**
   * sync whose group capture list is exactly groupAttrs (simulates operator config)
   * @param groupAttrs
   * @return the sync
   */
  private static EmmaProvisioningTargetNativeSync syncWithGroupAttrs(final List<GrouperProvisioningNativeAttributeConfig> groupAttrs) {
    return new EmmaProvisioningTargetNativeSync() {
      @Override
      public List<GrouperProvisioningNativeAttributeConfig> effectiveNativeAttributeConfigsGroups() {
        return groupAttrs;
      }
    };
  }

}
