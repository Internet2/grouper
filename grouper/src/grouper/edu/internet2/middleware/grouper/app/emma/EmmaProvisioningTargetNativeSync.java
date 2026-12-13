package edu.internet2.middleware.grouper.app.emma;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.apache.commons.lang3.StringUtils;

import com.fasterxml.jackson.databind.JsonNode;

import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioner;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningNativeAttributeConfig;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningTargetNativeGroup;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningTargetNativeMembership;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningTargetNativeSync;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningTargetNativeUser;
import edu.internet2.middleware.grouper.util.GrouperUtil;

/**
 * Emma specific {@link GrouperProvisioningTargetNativeSync}: builds native target reporting beans
 * for sync-back to the generic grouper_prov_group / grouper_prov_user / grouper_prov_mship tables.
 *
 * <p>Groups and members are captured from the raw Emma JSON (JSON Pointer paths) at the
 * {@link EmmaApiCommands} read seams (retrieveEmmaGroups / retrieveEmmaGroup / retrieveEmmaUsers /
 * retrieveEmmaUserById / retrieveEmmaUserByEmail) where the full per-object JSON node is in scope,
 * so no Emma field is lost that the typed {@link EmmaGroup} / {@link EmmaUser} beans do not model.
 * Operators can capture any JSON field via nativeAttributesGroups / nativeAttributesEntities with a
 * name and optional JSON Pointer path, e.g. /fields/some_custom_field or /member_since.</p>
 *
 * <p>The target id is /member_group_id for groups and /member_id for members, the same fields
 * {@link EmmaGroup#fromJson} and {@link EmmaUser#fromJson} parse.</p>
 *
 * <p>Memberships are group-centric: derived from the per-group member listing during DAO
 * translation ({@link #captureMembershipsForGroup}), and write-tracked from the batched
 * insertMemberships / deleteMemberships DAO methods on success.</p>
 */
public class EmmaProvisioningTargetNativeSync extends GrouperProvisioningTargetNativeSync {

  /**
   * Default per-attribute capture list for Emma members when nativeAttributesEntities is not
   * configured.  Excludes member_id (already the target_user_id column).  first and last name
   * are standard Emma fields nested in the "fields" object.
   */
  private static final List<GrouperProvisioningNativeAttributeConfig> DEFAULT_ENTITY_ATTRS =
      Collections.unmodifiableList(Arrays.asList(
          attrConfig("email"),
          attrConfigWithPath("memberStatusId", "/member_status_id"),
          attrConfigWithPath("firstName", "/fields/first_name"),
          attrConfigWithPath("lastName", "/fields/last_name")));

  /**
   * Default per-attribute capture list for Emma groups when nativeAttributesGroups is not
   * configured.  Excludes member_group_id (already the target_group_id column).
   */
  private static final List<GrouperProvisioningNativeAttributeConfig> DEFAULT_GROUP_ATTRS =
      Collections.unmodifiableList(Arrays.asList(
          attrConfigWithPath("name", "/group_name")));

  /**
   * native attribute config where the JSON path is "/" + name
   * @param name
   * @return the config
   */
  private static GrouperProvisioningNativeAttributeConfig attrConfig(String name) {
    return attrConfigWithPath(name, null);
  }

  /**
   * Build a native-attribute config with an explicit JSON Pointer path. When path
   * is null the JSON path defaults to "/" + name (see populateAttributesFromJson).
   * @param name
   * @param path
   * @return the config
   */
  private static GrouperProvisioningNativeAttributeConfig attrConfigWithPath(String name, String path) {
    GrouperProvisioningNativeAttributeConfig cfg = new GrouperProvisioningNativeAttributeConfig();
    cfg.setName(name);
    cfg.setPath(path);
    return cfg;
  }

  @Override
  protected List<GrouperProvisioningNativeAttributeConfig> getDefaultNativeAttributeConfigsEntities() {
    return DEFAULT_ENTITY_ATTRS;
  }

  @Override
  protected List<GrouperProvisioningNativeAttributeConfig> getDefaultNativeAttributeConfigsGroups() {
    return DEFAULT_GROUP_ATTRS;
  }

  // ----- build (raw Emma JSON -> native-reporting bean) ------------------------

  /**
   * Build a native group bean from the raw Emma group JSON.  targetId is read from /member_group_id.
   * @param groupNode
   * @return the bean or null when the JSON is missing or has no id
   */
  public GrouperProvisioningTargetNativeGroup buildNativeGroupFromJson(JsonNode groupNode) {
    if (groupNode == null || groupNode.isMissingNode()) {
      return null;
    }
    String targetId = resolveScalarAsString(groupNode, "/member_group_id");
    if (targetId == null) {
      return null;
    }
    GrouperProvisioningTargetNativeGroup bean = new GrouperProvisioningTargetNativeGroup();
    bean.setTargetId(targetId);
    populateAttributesFromJson(bean.getAttributes(), groupNode, effectiveNativeAttributeConfigsGroups());
    return bean;
  }

  /**
   * Build a native user bean from the raw Emma member JSON.  targetId is read from /member_id.
   * @param userNode
   * @return the bean or null when the JSON is missing or has no id
   */
  public GrouperProvisioningTargetNativeUser buildNativeUserFromJson(JsonNode userNode) {
    if (userNode == null || userNode.isMissingNode()) {
      return null;
    }
    String targetId = resolveScalarAsString(userNode, "/member_id");
    if (targetId == null) {
      return null;
    }
    GrouperProvisioningTargetNativeUser bean = new GrouperProvisioningTargetNativeUser();
    bean.setTargetId(targetId);
    populateAttributesFromJson(bean.getAttributes(), userNode, effectiveNativeAttributeConfigsEntities());
    return bean;
  }

  /**
   * For each attribute config, resolve its JSON Pointer ({@code path}, or {@code "/" + name})
   * against the raw Emma JSON (group or member) and put the coerced value under
   * {@code cfg.getName()}. Missing / null nodes are skipped (no attribute row written).
   */
  private static void populateAttributesFromJson(
      Map<String, Object> destinationAttributes,
      JsonNode resourceNode,
      List<GrouperProvisioningNativeAttributeConfig> nativeAttributeConfigs) {
    if (destinationAttributes == null || resourceNode == null) {
      return;
    }
    for (GrouperProvisioningNativeAttributeConfig cfg : GrouperUtil.nonNull(nativeAttributeConfigs)) {
      // JSON Pointer per RFC 6901: explicit path wins, else "/" + name (e.g. /name, /active)
      String pointer = StringUtils.defaultIfBlank(cfg.getPath(), "/" + cfg.getName());
      JsonNode node = resourceNode.at(pointer);
      if (node == null || node.isMissingNode() || node.isNull()) {
        continue;
      }
      Object value = coerceJsonValue(node, cfg.getType());
      if (value != null) {
        destinationAttributes.put(cfg.getName(), value);
      }
    }
  }

  private static String resolveScalarAsString(JsonNode resourceNode, String jsonPointer) {
    if (resourceNode == null) {
      return null;
    }
    JsonNode node = resourceNode.at(jsonPointer);
    if (node == null || node.isMissingNode() || node.isNull()) {
      return null;
    }
    return node.asText();
  }

  /**
   * Coerce a JsonNode to a scalar Object for storage in the attribute map. The declared type
   * ({@code "string"|"integer"|"boolean"|"timestamp"}) wins when present; otherwise the node's
   * intrinsic JSON type drives the choice.
   */
  private static Object coerceJsonValue(JsonNode node, String declaredType) {
    if (node == null || node.isMissingNode() || node.isNull()) {
      return null;
    }
    if (StringUtils.equalsIgnoreCase(declaredType, "integer")) {
      return Long.valueOf(node.asLong());
    }
    if (StringUtils.equalsIgnoreCase(declaredType, "boolean")) {
      return Boolean.valueOf(node.asBoolean());
    }
    if (StringUtils.equalsIgnoreCase(declaredType, "timestamp")) {
      // store as the source string; downstream coercion handled by the dictionary path
      return node.asText();
    }
    if (StringUtils.equalsIgnoreCase(declaredType, "string")) {
      return node.asText();
    }
    // auto-detect by intrinsic JSON type
    if (node.isBoolean()) {
      return Boolean.valueOf(node.asBoolean());
    }
    if (node.isIntegralNumber()) {
      return Long.valueOf(node.asLong());
    }
    if (node.isNumber()) {
      return Double.valueOf(node.asDouble());
    }
    return node.asText();
  }

  // ----- capture convenience (build + record) -----------------------------------------

  /**
   * Build + record an Emma group from its raw JSON. No-op when sync-back is off or id-less.
   * @param groupNode
   */
  public void captureGroupJson(JsonNode groupNode) {
    this.recordTargetNativeGroup(this.buildNativeGroupFromJson(groupNode));
  }

  /**
   * Build + record an Emma member from its raw JSON. No-op when sync-back is off or id-less.
   * @param userNode
   */
  public void captureUserJson(JsonNode userNode) {
    this.recordTargetNativeUser(this.buildNativeUserFromJson(userNode));
  }

  /**
   * Translate the Emma members of a group into native membership beans, and record them.
   * No-op when sync-back is off or input is empty.
   * @param targetGroupId
   * @param members
   */
  public void captureMembershipsForGroup(String targetGroupId, List<EmmaUser> members) {
    if (targetGroupId == null || members == null || members.isEmpty()) {
      return;
    }
    List<GrouperProvisioningTargetNativeMembership> memberships =
        new ArrayList<GrouperProvisioningTargetNativeMembership>();
    for (EmmaUser emmaUser : members) {
      if (emmaUser == null || emmaUser.getId() == null) {
        continue;
      }
      GrouperProvisioningTargetNativeMembership membership = new GrouperProvisioningTargetNativeMembership();
      membership.setTargetGroupId(targetGroupId);
      membership.setTargetUserId(String.valueOf(emmaUser.getId()));
      memberships.add(membership);
    }
    this.recordTargetNativeMemberships(memberships);
  }

  // ----- static dispatchers (called from EmmaApiCommands read seams and EmmaTargetDao) ---------

  /**
   * Capture an Emma group (from its raw JSON) against the current provisioner's sync.
   * No-op if there's no current provisioner or the active provisioner isn't an Emma one.
   * @param groupNode
   */
  public static void captureGroupJsonFromCurrentProvisioner(JsonNode groupNode) {
    EmmaProvisioningTargetNativeSync sync = emmaSyncForCurrentProvisioner();
    if (sync == null) {
      return;
    }
    sync.captureGroupJson(groupNode);
  }

  /**
   * Capture an Emma member (from its raw JSON) against the current provisioner's sync.
   * No-op if there's no current provisioner or the active provisioner isn't an Emma one.
   * @param userNode
   */
  public static void captureUserJsonFromCurrentProvisioner(JsonNode userNode) {
    EmmaProvisioningTargetNativeSync sync = emmaSyncForCurrentProvisioner();
    if (sync == null) {
      return;
    }
    sync.captureUserJson(userNode);
  }

  /**
   * Capture memberships for the given target group id against the current provisioner's sync.
   * @param targetGroupId
   * @param members
   */
  public static void captureMembershipsForGroupForCurrentProvisioner(String targetGroupId, List<EmmaUser> members) {
    EmmaProvisioningTargetNativeSync sync = emmaSyncForCurrentProvisioner();
    if (sync == null) {
      return;
    }
    sync.captureMembershipsForGroup(targetGroupId, members);
  }

  /**
   * Write-track a successful membership add so the end-of-run flush keeps grouper_prov_mship current.
   * Memberships are tracked from our own successful write (never re-read) so only call this on the
   * DAO success path.  No-op out of cycle, for a non-Emma provisioner, or when membership sync-back is off.
   * @param groupTargetId
   * @param userTargetId
   */
  public static void captureMembershipInsertFromCurrentProvisioner(String groupTargetId, String userTargetId) {
    EmmaProvisioningTargetNativeSync sync = emmaSyncForCurrentProvisioner();
    if (sync == null) {
      return;
    }
    sync.recordTargetNativeMembershipInsert(groupTargetId, userTargetId);
  }

  /**
   * Write-track a successful membership remove so the end-of-run flush deletes its grouper_prov_mship row.
   * Only call this on the DAO success path.  No-op out of cycle, for a non-Emma provisioner, or when
   * membership sync-back is off.
   * @param groupTargetId
   * @param userTargetId
   */
  public static void captureMembershipDeleteFromCurrentProvisioner(String groupTargetId, String userTargetId) {
    EmmaProvisioningTargetNativeSync sync = emmaSyncForCurrentProvisioner();
    if (sync == null) {
      return;
    }
    sync.recordTargetNativeMembershipDelete(groupTargetId, userTargetId);
  }

  /**
   * @return the Emma native sync of the current provisioner or null if not in an Emma provisioning cycle
   */
  private static EmmaProvisioningTargetNativeSync emmaSyncForCurrentProvisioner() {
    GrouperProvisioner provisioner = GrouperProvisioner.retrieveCurrentGrouperProvisioner();
    if (provisioner == null) {
      return null;
    }
    GrouperProvisioningTargetNativeSync sync = provisioner.retrieveGrouperProvisioningTargetNativeSync();
    if (sync instanceof EmmaProvisioningTargetNativeSync) {
      return (EmmaProvisioningTargetNativeSync) sync;
    }
    return null;
  }

}
