package edu.internet2.middleware.grouper.app.datadog;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;

import edu.internet2.middleware.grouper.app.provisioning.ProvisioningEntity;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningObjectChangeAction;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningGroup;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningGroupWrapper;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningMembership;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningObjectChange;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.GrouperProvisionerDaoCapabilities;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.GrouperProvisionerTargetDaoBase;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoDeleteGroupRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoDeleteGroupResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoDeleteMembershipRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoDeleteMembershipResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoInsertGroupRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoInsertGroupResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoInsertMembershipRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoInsertMembershipResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveAllEntitiesRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveAllEntitiesResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveEntityRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveEntityResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveAllGroupsRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveAllGroupsResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveGroupRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveGroupResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveMembershipsByGroupRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveMembershipsByGroupResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoTimingInfo;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoInsertEntityRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoInsertEntityResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoUpdateEntityRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoUpdateEntityResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoDeleteEntityRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoDeleteEntityResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoUpdateGroupRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoUpdateGroupResponse;
import edu.internet2.middleware.grouper.util.GrouperHttpClient;
import edu.internet2.middleware.grouper.util.GrouperHttpClientLog;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncErrorCode;

public class DatadogTargetDao extends GrouperProvisionerTargetDaoBase {

  /**
   * GRP-7710: ids of the cache-reconstructed users dropped this run (service accounts, disabled users,
   * ignored emails), so their cached memberships are dropped too
   */
  private Set<String> unmanagedUserIds = new HashSet<String>();

  /**
   * GRP-7710: ids of the cache-reconstructed groups dropped this run (ignored roles), so their cached
   * memberships are dropped too
   */
  private Set<String> unmanagedGroupIds = new HashSet<String>();

  /**
   * GRP-7710: the settings the sync-back filters apply (the ignore lists).  A seam so a test can run
   * the filters without a provisioner
   * @return the settings
   */
  protected DatadogSettings datadogSettingsForSyncBackFilter() {
    return buildDatadogSettings();
  }

  /**
   * GRP-7710: the sync-back mirror keeps every user the target returns, tagged with serviceAccount,
   * disabled, email and handle.  A full sync served from the mirror drops the ones a live retrieve
   * skips: service accounts, disabled users, and ignored emails (datadogIgnoreUserEmails, checked
   * against email and handle).  Untagged rows are kept.
   */
  @Override
  public List<ProvisioningEntity> filterTargetEntitiesFromSyncBack(List<ProvisioningEntity> targetEntities) {
    this.unmanagedUserIds.clear();
    DatadogSettings datadogSettings = this.datadogSettingsForSyncBackFilter();
    List<ProvisioningEntity> result = new ArrayList<ProvisioningEntity>();
    for (ProvisioningEntity targetEntity : GrouperUtil.nonNull(targetEntities)) {
      if (targetEntity == null) {
        continue;
      }
      Boolean serviceAccount = targetEntity.retrieveAttributeValueBoolean(DatadogProvisioningTargetNativeSync.ATTR_SERVICE_ACCOUNT);
      Boolean disabled = targetEntity.retrieveAttributeValueBoolean(DatadogProvisioningTargetNativeSync.ATTR_DISABLED);
      boolean ignored = datadogSettings != null
          && (datadogSettings.isIgnoredUserEmail(targetEntity.retrieveAttributeValueString(DatadogProvisioningTargetNativeSync.ATTR_EMAIL))
              || datadogSettings.isIgnoredUserEmail(targetEntity.retrieveAttributeValueString(DatadogProvisioningTargetNativeSync.ATTR_HANDLE)));
      if ((serviceAccount != null && serviceAccount) || (disabled != null && disabled) || ignored) {
        if (!StringUtils.isBlank(targetEntity.getId())) {
          this.unmanagedUserIds.add(targetEntity.getId());
        }
        continue;
      }
      result.add(targetEntity);
    }
    return result;
  }

  /**
   * GRP-7710: the sync-back mirror keeps every role and team the target returns, tagged with name and
   * groupType.  A full sync served from the mirror drops the roles a live retrieve skips (ignored roles,
   * datadogIgnoreRoles).  Untagged rows are kept.
   */
  @Override
  public List<ProvisioningGroup> filterTargetGroupsFromSyncBack(List<ProvisioningGroup> targetGroups) {
    this.unmanagedGroupIds.clear();
    DatadogSettings datadogSettings = this.datadogSettingsForSyncBackFilter();
    List<ProvisioningGroup> result = new ArrayList<ProvisioningGroup>();
    for (ProvisioningGroup targetGroup : GrouperUtil.nonNull(targetGroups)) {
      if (targetGroup == null) {
        continue;
      }
      if (datadogSettings != null
          && Strings.CS.equals("role", targetGroup.retrieveAttributeValueString(DatadogProvisioningTargetNativeSync.ATTR_GROUP_TYPE))
          && datadogSettings.isIgnoredRole(targetGroup.retrieveAttributeValueString(DatadogProvisioningTargetNativeSync.ATTR_NAME))) {
        if (!StringUtils.isBlank(targetGroup.getId())) {
          this.unmanagedGroupIds.add(targetGroup.getId());
        }
        continue;
      }
      result.add(targetGroup);
    }
    return result;
  }

  /**
   * GRP-7710: drop cached memberships of the users and groups the other sync-back filters dropped.
   * Called after users and groups are seeded.
   */
  @Override
  public List<ProvisioningMembership> filterTargetMembershipsFromSyncBack(List<ProvisioningMembership> targetMemberships) {
    List<ProvisioningMembership> result = new ArrayList<ProvisioningMembership>();
    for (ProvisioningMembership targetMembership : GrouperUtil.nonNull(targetMemberships)) {
      if (targetMembership == null
          || this.unmanagedGroupIds.contains(targetMembership.getProvisioningGroupId())
          || this.unmanagedUserIds.contains(targetMembership.getProvisioningEntityId())) {
        continue;
      }
      result.add(targetMembership);
    }
    return result;
  }

  @Override
  public boolean loggingStart() {
    return GrouperHttpClient.logStart(new GrouperHttpClientLog());
  }

  @Override
  public String loggingStop() {
    return GrouperHttpClient.logEnd();
  }

  private DatadogProvisionerConfiguration getDatadogConfiguration() {
    return (DatadogProvisionerConfiguration) this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration();
  }

  private DatadogSettings buildDatadogSettings() {
    DatadogSettings datadogSettings = new DatadogSettings();
    datadogSettings.loadFromDatadogProvisionerConfiguration(getDatadogConfiguration());
    return datadogSettings;
  }

  @Override
  public TargetDaoRetrieveAllGroupsResponse retrieveAllGroups(
      TargetDaoRetrieveAllGroupsRequest targetDaoRetrieveAllGroupsRequest) {

    long startNanos = System.nanoTime();

    try {
      DatadogProvisionerConfiguration datadogConfiguration = getDatadogConfiguration();
      String configId = datadogConfiguration.getDatadogExternalSystemConfigId();
      DatadogSettings datadogSettings = buildDatadogSettings();

      List<ProvisioningGroup> results = new ArrayList<ProvisioningGroup>();

      // retrieve roles
      List<DatadogGroup> roles = DatadogApiCommands.retrieveRoles(configId, datadogSettings);
      for (DatadogGroup role : GrouperUtil.nonNull(roles)) {
        role.setGroupType("role");
        ProvisioningGroup targetGroup = role.toProvisioningGroup();
        results.add(targetGroup);
        // generic provisioner sync-back: the native group is captured from the raw JSON:API
        // envelope at the DatadogApiCommands.retrieveRoles seam, not from this typed bean.
      }

      // retrieve teams
      boolean lookupAdmins = datadogConfiguration.isDatadogAddTeamAdminMetadata();
      List<DatadogGroup> teams = DatadogApiCommands.retrieveTeams(configId, datadogSettings);
      for (DatadogGroup team : GrouperUtil.nonNull(teams)) {
        team.setGroupType("team");
        if (lookupAdmins) {
          List<DatadogMembership> memberships = DatadogApiCommands.getTeamMemberships(configId, datadogSettings, team.getId());
          Set<String> adminUserIds = new LinkedHashSet<String>();
          for (DatadogMembership membership : GrouperUtil.nonNull(memberships)) {
            if ("admin".equals(membership.getRole())) {
              adminUserIds.add(membership.getUserId());
            }
          }
          team.setAdmins(adminUserIds);
        }
        ProvisioningGroup targetGroup = team.toProvisioningGroup();
        results.add(targetGroup);
        // generic provisioner sync-back: the native group is captured from the raw JSON:API
        // envelope at the DatadogApiCommands.retrieveTeams seam, not from this typed bean.
      }

      return new TargetDaoRetrieveAllGroupsResponse(results);
    } finally {
      this.addTargetDaoTimingInfo(
          new TargetDaoTimingInfo("retrieveAllGroups", startNanos));
    }
  }

  @Override
  public TargetDaoRetrieveAllEntitiesResponse retrieveAllEntities(
      TargetDaoRetrieveAllEntitiesRequest targetDaoRetrieveAllEntitiesRequest) {

    long startNanos = System.nanoTime();

    try {
      DatadogProvisionerConfiguration datadogConfiguration = getDatadogConfiguration();
      String configId = datadogConfiguration.getDatadogExternalSystemConfigId();
      DatadogSettings datadogSettings = buildDatadogSettings();

      List<ProvisioningEntity> results = new ArrayList<ProvisioningEntity>();

      List<DatadogUser> datadogUsers = DatadogApiCommands.retrieveUsers(configId, datadogSettings);

      for (DatadogUser datadogUser : GrouperUtil.nonNull(datadogUsers)) {
        ProvisioningEntity targetEntity = datadogUser.toProvisioningEntity();
        results.add(targetEntity);
        // generic provisioner sync-back: the native user is captured from the raw JSON:API
        // envelope at the DatadogApiCommands.retrieveUsers seam, not from this typed bean.
      }

      return new TargetDaoRetrieveAllEntitiesResponse(results);
    } finally {
      this.addTargetDaoTimingInfo(
          new TargetDaoTimingInfo("retrieveAllEntities", startNanos));
    }
  }

  @Override
  public TargetDaoRetrieveEntityResponse retrieveEntity(TargetDaoRetrieveEntityRequest targetDaoRetrieveEntityRequest) {

    long startNanos = System.nanoTime();

    try {
      DatadogProvisionerConfiguration datadogConfiguration = getDatadogConfiguration();
      String configId = datadogConfiguration.getDatadogExternalSystemConfigId();
      DatadogSettings datadogSettings = buildDatadogSettings();

      String searchAttribute = targetDaoRetrieveEntityRequest.getSearchAttribute();
      String searchAttributeValue = GrouperUtil.stringValue(targetDaoRetrieveEntityRequest.getSearchAttributeValue());

      DatadogUser foundUser = null;

      List<DatadogUser> datadogUsers = DatadogApiCommands.retrieveUsers(configId, datadogSettings);
      for (DatadogUser datadogUser : GrouperUtil.nonNull(datadogUsers)) {
        if (StringUtils.equals("id", searchAttribute) && StringUtils.equals(datadogUser.getId(), searchAttributeValue)) {
          foundUser = datadogUser;
          break;
        } else if (StringUtils.equals("email", searchAttribute) && StringUtils.equals(datadogUser.getEmail(), searchAttributeValue)) {
          foundUser = datadogUser;
          break;
        }
      }

      ProvisioningEntity targetEntity = foundUser == null ? null : foundUser.toProvisioningEntity();

      // generic provisioner sync-back: the native users are captured from the raw JSON:API
      // envelopes at the DatadogApiCommands.retrieveUsers seam (called above), not from this bean.

      return new TargetDaoRetrieveEntityResponse(targetEntity);

    } finally {
      this.addTargetDaoTimingInfo(new TargetDaoTimingInfo("retrieveEntity", startNanos));
    }
  }

  @Override
  public TargetDaoRetrieveGroupResponse retrieveGroup(TargetDaoRetrieveGroupRequest targetDaoRetrieveGroupRequest) {

    long startNanos = System.nanoTime();

    try {
      DatadogProvisionerConfiguration datadogConfiguration = getDatadogConfiguration();
      String configId = datadogConfiguration.getDatadogExternalSystemConfigId();
      DatadogSettings datadogSettings = buildDatadogSettings();

      String searchAttribute = targetDaoRetrieveGroupRequest.getSearchAttribute();
      String searchAttributeValue = GrouperUtil.stringValue(targetDaoRetrieveGroupRequest.getSearchAttributeValue());

      // determine groupType from the target group
      ProvisioningGroup grouperTargetGroup = targetDaoRetrieveGroupRequest.getTargetGroup();
      String groupType = grouperTargetGroup == null ? null : grouperTargetGroup.retrieveAttributeValueString("groupType");

      DatadogGroup foundGroup = null;

      if ("team".equals(groupType)) {
        List<DatadogGroup> teams = DatadogApiCommands.retrieveTeams(configId, datadogSettings);
        for (DatadogGroup team : GrouperUtil.nonNull(teams)) {
          team.setGroupType("team");
          if (StringUtils.equals("id", searchAttribute) && StringUtils.equals(team.getId(), searchAttributeValue)) {
            foundGroup = team;
            break;
          } else if (StringUtils.equals("name", searchAttribute) && StringUtils.equals(team.getName(), searchAttributeValue)) {
            foundGroup = team;
            break;
          }
        }
      } else if ("role".equals(groupType)) {
        List<DatadogGroup> roles = DatadogApiCommands.retrieveRoles(configId, datadogSettings);
        for (DatadogGroup role : GrouperUtil.nonNull(roles)) {
          role.setGroupType("role");
          if (StringUtils.equals("id", searchAttribute) && StringUtils.equals(role.getId(), searchAttributeValue)) {
            foundGroup = role;
            break;
          } else if (StringUtils.equals("name", searchAttribute) && StringUtils.equals(role.getName(), searchAttributeValue)) {
            foundGroup = role;
            break;
          }
        }
      } else {
        throw new RuntimeException("Not expecting groupType '" + groupType + "' for retrieveGroup search");
      }

      ProvisioningGroup targetGroup = foundGroup == null ? null : foundGroup.toProvisioningGroup();

      // generic provisioner sync-back: the native groups are captured from the raw JSON:API
      // envelopes at the DatadogApiCommands.retrieveTeams/retrieveRoles seams (called above),
      // not from this bean.

      return new TargetDaoRetrieveGroupResponse(targetGroup);

    } finally {
      this.addTargetDaoTimingInfo(new TargetDaoTimingInfo("retrieveGroup", startNanos));
    }
  }

  @Override
  public TargetDaoInsertGroupResponse insertGroup(TargetDaoInsertGroupRequest targetDaoInsertGroupRequest) {

    long startNanos = System.nanoTime();
    ProvisioningGroup targetGroup = targetDaoInsertGroupRequest.getTargetGroup();

    try {
      DatadogProvisionerConfiguration datadogConfiguration = getDatadogConfiguration();
      String configId = datadogConfiguration.getDatadogExternalSystemConfigId();
      DatadogSettings datadogSettings = buildDatadogSettings();

      DatadogGroup datadogGroup = DatadogGroup.fromProvisioningGroup(targetGroup, null);

      DatadogGroup createdGroup;
      if ("team".equals(datadogGroup.getGroupType())) {
        createdGroup = DatadogApiCommands.createTeam(configId, datadogSettings, datadogGroup);
      } else if ("role".equals(datadogGroup.getGroupType())) {
        createdGroup = DatadogApiCommands.createRole(configId, datadogSettings, datadogGroup);
      } else {
        throw new RuntimeException("Invalid groupType: '" + datadogGroup.getGroupType() + "', expected 'team' or 'role'");
      }

      targetGroup.setId(createdGroup.getId());
      targetGroup.setProvisioned(true);

      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(targetGroup.getInternal_objectChanges())) {
        provisioningObjectChange.setProvisioned(true);
      }

      return new TargetDaoInsertGroupResponse();
    } catch (Exception e) {
      targetGroup.setProvisioned(false);
      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(targetGroup.getInternal_objectChanges())) {
        provisioningObjectChange.setProvisioned(false);
      }
      throw e;
    } finally {
      this.addTargetDaoTimingInfo(new TargetDaoTimingInfo("insertGroup", startNanos));
    }
  }

  @Override
  public TargetDaoUpdateGroupResponse updateGroup(TargetDaoUpdateGroupRequest targetDaoUpdateGroupRequest) {

    long startNanos = System.nanoTime();
    ProvisioningGroup targetGroup = targetDaoUpdateGroupRequest.getTargetGroup();

    try {
      DatadogProvisionerConfiguration datadogConfiguration = getDatadogConfiguration();
      String configId = datadogConfiguration.getDatadogExternalSystemConfigId();
      DatadogSettings datadogSettings = buildDatadogSettings();

      Set<String> fieldNamesToUpdate = new HashSet<String>();
      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(targetGroup.getInternal_objectChanges())) {
        String fieldName = provisioningObjectChange.getAttributeName();
        fieldNamesToUpdate.add(fieldName);
      }

      DatadogGroup datadogGroup = DatadogGroup.fromProvisioningGroup(targetGroup, fieldNamesToUpdate);

      if ("team".equals(datadogGroup.getGroupType())) {
        DatadogApiCommands.updateTeam(configId, datadogSettings, datadogGroup, fieldNamesToUpdate);
      } else if ("role".equals(datadogGroup.getGroupType())) {
        DatadogApiCommands.updateRole(configId, datadogSettings, datadogGroup, fieldNamesToUpdate);
      } else {
        throw new RuntimeException("Invalid groupType: '" + datadogGroup.getGroupType() + "', expected 'team' or 'role'");
      }

      targetGroup.setProvisioned(true);

      // handle admins attribute changes (Google-style: admins as multi-valued group attribute)
      if ("team".equals(datadogGroup.getGroupType()) && datadogConfiguration.isDatadogAddTeamAdminMetadata()) {
        for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(targetGroup.getInternal_objectChanges())) {
          String fieldName = provisioningObjectChange.getAttributeName();
          if (StringUtils.equals(fieldName, "admins")) {
            if (provisioningObjectChange.getProvisioningObjectChangeAction() == ProvisioningObjectChangeAction.insert) {
              String userId = (String) provisioningObjectChange.getNewValue();
              if (StringUtils.isNotBlank(userId)) {
                DatadogApiCommands.updateTeamMembershipRole(configId, datadogSettings, datadogGroup.getId(), userId, "admin");
              }
            } else if (provisioningObjectChange.getProvisioningObjectChangeAction() == ProvisioningObjectChangeAction.delete) {
              String userId = (String) provisioningObjectChange.getOldValue();
              if (StringUtils.isNotBlank(userId)) {
                DatadogApiCommands.updateTeamMembershipRole(configId, datadogSettings, datadogGroup.getId(), userId, null);
              }
            }
          }
        }
      }

      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(targetGroup.getInternal_objectChanges())) {
        provisioningObjectChange.setProvisioned(true);
      }

      // sync-back: groups are captured on the READ path only (from the raw JSON:API envelopes),
      // so an attribute update alone never refreshes the grouper_prov_group mirror. Mark this
      // group for the end-of-run sync-back drain re-read so the mirror converges to the new value.
      // No-op when sync-back (isLoadGroupsToGenericGrouperTable) is off.
      this.getGrouperProvisioner().retrieveGrouperProvisioningTargetNativeSync()
          .recordTargetNativeGroupWrite(targetGroup.getId(), null);

      return new TargetDaoUpdateGroupResponse();
    } catch (Exception e) {
      targetGroup.setProvisioned(false);
      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(targetGroup.getInternal_objectChanges())) {
        provisioningObjectChange.setProvisioned(false);
      }
      throw e;
    } finally {
      this.addTargetDaoTimingInfo(new TargetDaoTimingInfo("updateGroup", startNanos));
    }
  }

  @Override
  public TargetDaoDeleteGroupResponse deleteGroup(TargetDaoDeleteGroupRequest targetDaoDeleteGroupRequest) {

    long startNanos = System.nanoTime();
    ProvisioningGroup targetGroup = targetDaoDeleteGroupRequest.getTargetGroup();

    try {
      DatadogProvisionerConfiguration datadogConfiguration = getDatadogConfiguration();
      String configId = datadogConfiguration.getDatadogExternalSystemConfigId();
      DatadogSettings datadogSettings = buildDatadogSettings();

      DatadogGroup datadogGroup = DatadogGroup.fromProvisioningGroup(targetGroup, null);

      if ("team".equals(datadogGroup.getGroupType())) {
        DatadogApiCommands.deleteTeam(configId, datadogSettings, datadogGroup);
      } else if ("role".equals(datadogGroup.getGroupType())) {
        DatadogApiCommands.deleteRole(configId, datadogSettings, datadogGroup);
      } else {
        throw new RuntimeException("Invalid groupType: '" + datadogGroup.getGroupType() + "', expected 'team' or 'role'");
      }

      targetGroup.setProvisioned(true);
      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(targetGroup.getInternal_objectChanges())) {
        provisioningObjectChange.setProvisioned(true);
      }

      return new TargetDaoDeleteGroupResponse();
    } catch (Exception e) {
      targetGroup.setProvisioned(false);
      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(targetGroup.getInternal_objectChanges())) {
        provisioningObjectChange.setProvisioned(false);
      }
      throw e;
    } finally {
      this.addTargetDaoTimingInfo(new TargetDaoTimingInfo("deleteGroup", startNanos));
    }
  }

  @Override
  public TargetDaoInsertMembershipResponse insertMembership(TargetDaoInsertMembershipRequest targetDaoInsertMembershipRequest) {

    long startNanos = System.nanoTime();
    ProvisioningMembership targetMembership = targetDaoInsertMembershipRequest.getTargetMembership();

    try {
      DatadogProvisionerConfiguration datadogConfiguration = getDatadogConfiguration();
      String configId = datadogConfiguration.getDatadogExternalSystemConfigId();
      DatadogSettings datadogSettings = buildDatadogSettings();

      String groupId = targetMembership.getProvisioningGroupId();
      String userId = targetMembership.getProvisioningEntityId();

      // determine if role or team membership based on group's groupType attribute
      ProvisioningGroup provisioningGroup = targetMembership.getProvisioningGroup();
      String groupType = provisioningGroup == null ? null : provisioningGroup.retrieveAttributeValueString("groupType");

      if ("team".equals(groupType)) {
        DatadogApiCommands.addUserToTeam(configId, datadogSettings, groupId, userId);
      } else if ("role".equals(groupType)) {
        DatadogApiCommands.addUserToRole(configId, datadogSettings, groupId, userId);
      } else {
        throw new RuntimeException("Invalid groupType: '" + groupType + "', expected 'team' or 'role'");
      }

      targetMembership.setProvisioned(true);
      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(targetMembership.getInternal_objectChanges())) {
        provisioningObjectChange.setProvisioned(true);
      }

      // sync-back: write-track the added membership into the native mirror (memberships are tracked
      // from writes, never re-read). Keys are the same Datadog group + user target ids just sent to
      // the membership API call above.
      DatadogProvisioningTargetNativeSync.captureMembershipInsertFromCurrentProvisioner(groupId, userId);

      return new TargetDaoInsertMembershipResponse();
    } catch (Exception e) {
      targetMembership.setProvisioned(false);
      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(targetMembership.getInternal_objectChanges())) {
        provisioningObjectChange.setProvisioned(false);
      }
      throw e;
    } finally {
      this.addTargetDaoTimingInfo(new TargetDaoTimingInfo("insertMembership", startNanos));
    }
  }

  @Override
  public TargetDaoDeleteMembershipResponse deleteMembership(TargetDaoDeleteMembershipRequest targetDaoDeleteMembershipRequest) {

    long startNanos = System.nanoTime();
    ProvisioningMembership targetMembership = targetDaoDeleteMembershipRequest.getTargetMembership();

    try {
      DatadogProvisionerConfiguration datadogConfiguration = getDatadogConfiguration();
      String configId = datadogConfiguration.getDatadogExternalSystemConfigId();
      DatadogSettings datadogSettings = buildDatadogSettings();

      String groupId = targetMembership.getProvisioningGroupId();
      String userId = targetMembership.getProvisioningEntityId();

      ProvisioningGroup provisioningGroup = targetMembership.getProvisioningGroup();
      String groupType = provisioningGroup == null ? null : provisioningGroup.retrieveAttributeValueString("groupType");

      if ("team".equals(groupType)) {
        DatadogApiCommands.removeUserFromTeam(configId, datadogSettings, groupId, userId);
      } else if ("role".equals(groupType)) {
        DatadogApiCommands.removeUserFromRole(configId, datadogSettings, groupId, userId);
      } else {
        throw new RuntimeException("Invalid groupType: '" + groupType + "', expected 'team' or 'role'");
      }

      targetMembership.setProvisioned(true);
      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(targetMembership.getInternal_objectChanges())) {
        provisioningObjectChange.setProvisioned(true);
      }

      // sync-back: write-track the removed membership out of the native mirror (memberships are
      // tracked from writes, never re-read). Keys are the same Datadog group + user target ids just
      // sent to the membership API call above.
      DatadogProvisioningTargetNativeSync.captureMembershipDeleteFromCurrentProvisioner(groupId, userId);

      return new TargetDaoDeleteMembershipResponse();
    } catch (Exception e) {
      targetMembership.setProvisioned(false);
      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(targetMembership.getInternal_objectChanges())) {
        provisioningObjectChange.setProvisioned(false);
      }
      throw new RuntimeException("Failed to delete Datadog membership (groupId '" + targetMembership.getProvisioningGroupId() + "', userId '" + targetMembership.getProvisioningEntityId() + "')", e);
    } finally {
      this.addTargetDaoTimingInfo(new TargetDaoTimingInfo("deleteMembership", startNanos));
    }
  }

  @Override
  public TargetDaoRetrieveMembershipsByGroupResponse retrieveMembershipsByGroup(
      TargetDaoRetrieveMembershipsByGroupRequest targetDaoRetrieveMembershipsByGroupRequest) {

    long startNanos = System.nanoTime();
    ProvisioningGroup targetGroup = targetDaoRetrieveMembershipsByGroupRequest.getTargetGroup();

    try {
      DatadogProvisionerConfiguration datadogConfiguration = getDatadogConfiguration();
      String configId = datadogConfiguration.getDatadogExternalSystemConfigId();
      DatadogSettings datadogSettings = buildDatadogSettings();

      String groupId = targetGroup.getId();

      if (StringUtils.isBlank(groupId)) {
        return new TargetDaoRetrieveMembershipsByGroupResponse(new ArrayList<ProvisioningMembership>());
      }

      String groupType = targetGroup.retrieveAttributeValueString("groupType");

      List<ProvisioningMembership> provisioningMemberships = new ArrayList<ProvisioningMembership>();

      if ("team".equals(groupType)) {
        List<DatadogMembership> teamMemberships = DatadogApiCommands.getTeamMemberships(configId, datadogSettings, groupId);
        for (DatadogMembership membership : GrouperUtil.nonNull(teamMemberships)) {
          ProvisioningMembership targetMembership = new ProvisioningMembership(false);
          targetMembership.setProvisioningGroupId(groupId);
          targetMembership.setProvisioningEntityId(membership.getUserId());
          provisioningMemberships.add(targetMembership);
        }
        // generic provisioner sync back: capture team memberships while beans are in scope
        DatadogProvisioningTargetNativeSync.captureTeamMembershipsFromCurrentProvisioner(groupId, teamMemberships);
      } else if ("role".equals(groupType)) {
        List<DatadogUser> roleUsers = DatadogApiCommands.getRoleUsers(configId, datadogSettings, groupId);
        for (DatadogUser user : GrouperUtil.nonNull(roleUsers)) {
          ProvisioningMembership targetMembership = new ProvisioningMembership(false);
          targetMembership.setProvisioningGroupId(groupId);
          targetMembership.setProvisioningEntityId(user.getId());
          provisioningMemberships.add(targetMembership);
        }
        // capture the role membership edges from the parsed beans (there is no membership-from-JSON
        // capture for Datadog). The role-member users themselves are captured from the raw JSON:API
        // envelopes at the DatadogApiCommands.getRoleUsers seam (called above), not from the beans.
        DatadogProvisioningTargetNativeSync.captureRoleMembershipsFromCurrentProvisioner(groupId, roleUsers);
      } else {
        throw new RuntimeException("Invalid groupType: '" + groupType + "', expected 'team' or 'role'");
      }

      return new TargetDaoRetrieveMembershipsByGroupResponse(provisioningMemberships);
    } finally {
      this.addTargetDaoTimingInfo(new TargetDaoTimingInfo("retrieveMembershipsByGroup", startNanos));
    }
  }

  @Override
  public TargetDaoInsertEntityResponse insertEntity(TargetDaoInsertEntityRequest targetDaoInsertEntityRequest) {

    long startNanos = System.nanoTime();
    ProvisioningEntity targetEntity = targetDaoInsertEntityRequest.getTargetEntity();

    try {
      DatadogProvisionerConfiguration datadogConfiguration = getDatadogConfiguration();
      String configId = datadogConfiguration.getDatadogExternalSystemConfigId();
      DatadogSettings datadogSettings = buildDatadogSettings();

      DatadogUser datadogUser = DatadogUser.fromProvisioningEntity(targetEntity, null);

      DatadogUser createdUser = DatadogApiCommands.createUser(configId, datadogSettings, datadogUser);

      targetEntity.setId(createdUser.getId());
      targetEntity.setProvisioned(true);

      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(targetEntity.getInternal_objectChanges())) {
        provisioningObjectChange.setProvisioned(true);
      }

      return new TargetDaoInsertEntityResponse();
    } catch (Exception e) {
      targetEntity.setProvisioned(false);
      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(targetEntity.getInternal_objectChanges())) {
        provisioningObjectChange.setProvisioned(false);
      }
      // GRP-7710: a service account has this email, which Grouper does not manage: skipped (SKP), shown
      // on the entity, and not an error unless errorHandlingSkipIfTargetGroupExistsIsAnError
      if (e instanceof DatadogTargetObjectNotManagedException && targetEntity.getProvisioningEntityWrapper() != null
          && targetEntity.getProvisioningEntityWrapper().getGcGrouperSyncMember() != null) {
        this.getGrouperProvisioner().retrieveGrouperProvisioningValidation().assignEntityError(
            targetEntity.getProvisioningEntityWrapper(), GcGrouperSyncErrorCode.SKP, e.getMessage());
      }
      throw e;
    } finally {
      this.addTargetDaoTimingInfo(new TargetDaoTimingInfo("insertEntity", startNanos));
    }
  }

  @Override
  public TargetDaoUpdateEntityResponse updateEntity(TargetDaoUpdateEntityRequest targetDaoUpdateEntityRequest) {

    long startNanos = System.nanoTime();
    ProvisioningEntity targetEntity = targetDaoUpdateEntityRequest.getTargetEntity();

    try {
      DatadogProvisionerConfiguration datadogConfiguration = getDatadogConfiguration();
      String configId = datadogConfiguration.getDatadogExternalSystemConfigId();
      DatadogSettings datadogSettings = buildDatadogSettings();

      Set<String> fieldNamesToUpdate = new LinkedHashSet<String>();
      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(targetEntity.getInternal_objectChanges())) {
        String fieldName = provisioningObjectChange.getAttributeName();
        if (!StringUtils.isBlank(fieldName)) {
          fieldNamesToUpdate.add(fieldName);
        }
      }

      DatadogUser datadogUser = DatadogUser.fromProvisioningEntity(targetEntity, fieldNamesToUpdate);

      DatadogApiCommands.updateUser(configId, datadogSettings, datadogUser, fieldNamesToUpdate);

      targetEntity.setProvisioned(true);

      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(targetEntity.getInternal_objectChanges())) {
        provisioningObjectChange.setProvisioned(true);
      }

      // sync-back: users are captured on the READ path only (from the raw JSON:API envelopes),
      // so an attribute update alone never refreshes the grouper_prov_user mirror. Mark this
      // user for the end-of-run sync-back drain re-read so the mirror converges to the new value.
      // No-op when sync-back (isLoadEntitiesToGenericGrouperTable) is off.
      this.getGrouperProvisioner().retrieveGrouperProvisioningTargetNativeSync()
          .recordTargetNativeUserWrite(targetEntity.getId(), null);

      return new TargetDaoUpdateEntityResponse();
    } catch (Exception e) {
      targetEntity.setProvisioned(false);
      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(targetEntity.getInternal_objectChanges())) {
        provisioningObjectChange.setProvisioned(false);
      }
      throw e;
    } finally {
      this.addTargetDaoTimingInfo(new TargetDaoTimingInfo("updateEntity", startNanos));
    }
  }

  @Override
  public TargetDaoDeleteEntityResponse deleteEntity(TargetDaoDeleteEntityRequest targetDaoDeleteEntityRequest) {

    long startNanos = System.nanoTime();
    ProvisioningEntity targetEntity = targetDaoDeleteEntityRequest.getTargetEntity();

    try {
      DatadogProvisionerConfiguration datadogConfiguration = getDatadogConfiguration();
      String configId = datadogConfiguration.getDatadogExternalSystemConfigId();
      DatadogSettings datadogSettings = buildDatadogSettings();

      DatadogUser datadogUser = DatadogUser.fromProvisioningEntity(targetEntity, null);

      DatadogApiCommands.disableUser(configId, datadogSettings, datadogUser);

      targetEntity.setProvisioned(true);

      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(targetEntity.getInternal_objectChanges())) {
        provisioningObjectChange.setProvisioned(true);
      }

      return new TargetDaoDeleteEntityResponse();
    } catch (Exception e) {
      targetEntity.setProvisioned(false);
      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(targetEntity.getInternal_objectChanges())) {
        provisioningObjectChange.setProvisioned(false);
      }
      throw e;
    } finally {
      this.addTargetDaoTimingInfo(new TargetDaoTimingInfo("deleteEntity", startNanos));
    }
  }

  @Override
  public void registerGrouperProvisionerDaoCapabilities(
      GrouperProvisionerDaoCapabilities grouperProvisionerDaoCapabilities) {
    grouperProvisionerDaoCapabilities.setCanDeleteEntity(true);
    grouperProvisionerDaoCapabilities.setCanDeleteGroup(true);
    grouperProvisionerDaoCapabilities.setCanDeleteMembership(true);
    grouperProvisionerDaoCapabilities.setCanInsertEntity(true);
    grouperProvisionerDaoCapabilities.setCanInsertGroup(true);
    grouperProvisionerDaoCapabilities.setCanInsertMembership(true);
    grouperProvisionerDaoCapabilities.setCanRetrieveAllEntities(true);
    grouperProvisionerDaoCapabilities.setCanRetrieveAllGroups(true);
    grouperProvisionerDaoCapabilities.setCanRetrieveEntity(true);
    grouperProvisionerDaoCapabilities.setCanRetrieveGroup(true);
    grouperProvisionerDaoCapabilities.setCanRetrieveMembershipsAllByGroup(true);
    grouperProvisionerDaoCapabilities.setCanUpdateEntity(true);
    grouperProvisionerDaoCapabilities.setCanUpdateGroup(true);
    // read path captures groups/users from the raw JSON:API envelopes at the DatadogApiCommands
    // seams (DatadogProvisioningTargetNativeSync.captureGroupJson/captureUserJson...); membership
    // edges are still recorded from the parsed beans in retrieveMembershipsByGroup
    grouperProvisionerDaoCapabilities.setCanSyncBack(true);
  }

}
