package edu.internet2.middleware.grouper.app.emma;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;

import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioner;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningEntity;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningGroup;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningMembership;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningObjectChange;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningObjectChangeAction;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningUpdatable;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.GrouperProvisionerDaoCapabilities;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.GrouperProvisionerTargetDaoBase;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoDeleteEntityRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoDeleteEntityResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoDeleteGroupRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoDeleteGroupResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoDeleteMembershipsRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoDeleteMembershipsResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoInsertEntityRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoInsertEntityResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoInsertGroupRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoInsertGroupResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoInsertMembershipsRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoInsertMembershipsResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveAllEntitiesRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveAllEntitiesResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveAllGroupsRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveAllGroupsResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveEntityRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveEntityResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveGroupRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveGroupResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveGroupsRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveGroupsResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveMembershipsByGroupRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveMembershipsByGroupResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoTimingInfo;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoUpdateEntityRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoUpdateEntityResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoUpdateGroupRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoUpdateGroupResponse;
import edu.internet2.middleware.grouper.util.GrouperHttpClient;
import edu.internet2.middleware.grouper.util.GrouperHttpClientLog;
import edu.internet2.middleware.grouper.util.GrouperUtil;

/**
 * Target DAO for Emma.  Groups and members are CRUD, memberships are inserted and deleted in batches per group
 * (Emma takes arrays of member ids) and retrieved per group.
 */
public class EmmaTargetDao extends GrouperProvisionerTargetDaoBase {

  /**
   * memberships per Emma add / remove call.  Emma documents no max number of member ids (just a 10MB body),
   * 500 matches the max page size
   */
  private static final int MEMBERSHIPS_BATCH_SIZE = 500;

  /**
   * logger
   */
  private static final Log LOG = GrouperUtil.getLog(EmmaTargetDao.class);

  /**
   * max number of member ids in a log message
   */
  private static final int MAX_MEMBER_IDS_TO_LOG = 20;

  /**
   * ids of the members which are opted out in Emma, from what was retrieved in this run (this object is for one run).
   * The memberStatusId attribute cannot be used for this, since attributes which are not configured are taken out of the target entity
   */
  private final Set<Long> optedOutMemberIds = Collections.synchronizedSet(new HashSet<Long>());

  /**
   * keep track of whether a member from Emma is opted out
   * @param emmaUser
   */
  private void trackOptedOut(EmmaUser emmaUser) {
    if (emmaUser == null || emmaUser.getId() == null) {
      return;
    }
    if (StringUtils.equals("o", emmaUser.getMemberStatusId())) {
      this.optedOutMemberIds.add(emmaUser.getId());
    } else {
      this.optedOutMemberIds.remove(emmaUser.getId());
    }
  }

  /**
   * Grouper does not undo an opt out, since it could be the person who unsubscribed.  So if an opted out member is added to a group, 
   * log a warning that the member will not get mailings
   * @param groupId
   * @param memberIds
   */
  private void warnIfOptedOut(String groupId, List<Long> memberIds) {
    List<Long> optedOut = new ArrayList<Long>();
    for (Long memberId : memberIds) {
      if (this.optedOutMemberIds.contains(memberId)) {
        optedOut.add(memberId);
      }
    }
    if (optedOut.size() == 0) {
      return;
    }
    GrouperUtil.mapAddValue(this.getGrouperProvisioner().getDebugMap(), "emmaOptedOutMembersAddedToGroups", optedOut.size());
    LOG.warn("Emma provisioner '" + this.getGrouperProvisioner().getConfigId() + "' added " + optedOut.size() + " opted out member(s) to Emma group " 
        + groupId + ".  They will not get mailings until they are opted in again in Emma, Grouper does not do that.  Member ids: "
        + StringUtils.join(optedOut.subList(0, Math.min(MAX_MEMBER_IDS_TO_LOG, optedOut.size())), ", ") 
        + (optedOut.size() > MAX_MEMBER_IDS_TO_LOG ? ", ..." : ""));
  }

  @Override
  public boolean loggingStart() {
    return GrouperHttpClient.logStart(new GrouperHttpClientLog());
  }

  @Override
  public String loggingStop() {
    return GrouperHttpClient.logEnd();
  }

  /**
   * @return the Emma specific configuration
   */
  private EmmaConfiguration emmaConfiguration() {
    return (EmmaConfiguration) this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration();
  }

  /**
   * @return the external system config id
   */
  private String configId() {
    return this.emmaConfiguration().getEmmaExternalSystemConfigId();
  }

  /**
   * mark an object and its changes as provisioned or not
   * @param provisioningUpdatable
   * @param provisioned
   */
  private static void markProvisioned(ProvisioningUpdatable provisioningUpdatable, boolean provisioned) {
    provisioningUpdatable.setProvisioned(provisioned);
    for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(provisioningUpdatable.getInternal_objectChanges())) {
      provisioningObjectChange.setProvisioned(provisioned);
    }
  }

  // ==================== Groups ====================

  @Override
  public TargetDaoRetrieveAllGroupsResponse retrieveAllGroups(TargetDaoRetrieveAllGroupsRequest targetDaoRetrieveAllGroupsRequest) {
    List<ProvisioningGroup> results = new ArrayList<ProvisioningGroup>();
    long startNanos = System.nanoTime();

    try {
      for (EmmaGroup emmaGroup : EmmaApiCommands.retrieveEmmaGroups(this.configId())) {
        results.add(emmaGroup.toProvisioningGroup());
      }
      return new TargetDaoRetrieveAllGroupsResponse(results);
    } finally {
      this.addTargetDaoTimingInfo(new TargetDaoTimingInfo("retrieveAllGroups", startNanos));
    }
  }

  @Override
  public TargetDaoRetrieveGroupResponse retrieveGroup(TargetDaoRetrieveGroupRequest targetDaoRetrieveGroupRequest) {
    long startNanos = System.nanoTime();

    try {
      String configId = this.configId();

      if (StringUtils.equals("id", targetDaoRetrieveGroupRequest.getSearchAttribute())) {
        EmmaGroup emmaGroup = EmmaApiCommands.retrieveEmmaGroup(configId,
            GrouperUtil.longValue(targetDaoRetrieveGroupRequest.getSearchAttributeValue()));
        return new TargetDaoRetrieveGroupResponse(emmaGroup == null ? null : emmaGroup.toProvisioningGroup());
      } else if (StringUtils.equals("name", targetDaoRetrieveGroupRequest.getSearchAttribute())) {
        // Emma has no lookup of a group by name, so scan the groups
        String name = GrouperUtil.stringValue(targetDaoRetrieveGroupRequest.getSearchAttributeValue());
        for (EmmaGroup emmaGroup : EmmaApiCommands.retrieveEmmaGroups(configId)) {
          if (StringUtils.equals(emmaGroup.getName(), name)) {
            return new TargetDaoRetrieveGroupResponse(emmaGroup.toProvisioningGroup());
          }
        }
      } else {
        throw new RuntimeException("id or name is required as a group search attribute");
      }
      return new TargetDaoRetrieveGroupResponse();
    } finally {
      this.addTargetDaoTimingInfo(new TargetDaoTimingInfo("retrieveGroup", startNanos));
    }
  }

  @Override
  public TargetDaoInsertGroupResponse insertGroup(TargetDaoInsertGroupRequest targetDaoInsertGroupRequest) {
    long startNanos = System.nanoTime();
    ProvisioningGroup targetGroup = targetDaoInsertGroupRequest.getTargetGroup();

    try {
      EmmaGroup emmaGroup = EmmaGroup.fromProvisioningGroup(targetGroup, null);
      EmmaGroup createdGroup = EmmaApiCommands.createEmmaGroup(this.configId(), emmaGroup);

      targetGroup.setId(String.valueOf(createdGroup.getId()));
      markProvisioned(targetGroup, true);

      return new TargetDaoInsertGroupResponse();
    } catch (Exception e) {
      markProvisioned(targetGroup, false);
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
      // collect the field names and actions that need to be updated from the provisioning object changes
      Map<String, ProvisioningObjectChangeAction> fieldsToUpdate = new LinkedHashMap<String, ProvisioningObjectChangeAction>();
      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(targetGroup.getInternal_objectChanges())) {
        fieldsToUpdate.put(provisioningObjectChange.getAttributeName(), provisioningObjectChange.getProvisioningObjectChangeAction());
      }

      EmmaGroup emmaGroup = EmmaGroup.fromProvisioningGroup(targetGroup, null);
      EmmaApiCommands.updateEmmaGroup(this.configId(), emmaGroup, fieldsToUpdate);

      markProvisioned(targetGroup, true);

      // sync-back: groups are captured on the read path only, so mark this updated group for the end-of-run
      // sync-back re-read so grouper_prov_group converges.  No-op when group sync-back is off
      this.getGrouperProvisioner().retrieveGrouperProvisioningTargetNativeSync()
          .recordTargetNativeGroupWrite(targetGroup.getId(), null);

      return new TargetDaoUpdateGroupResponse();
    } catch (Exception e) {
      markProvisioned(targetGroup, false);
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
      EmmaGroup emmaGroup = EmmaGroup.fromProvisioningGroup(targetGroup, null);
      EmmaApiCommands.deleteEmmaGroup(this.configId(), emmaGroup.getId());

      markProvisioned(targetGroup, true);

      return new TargetDaoDeleteGroupResponse();
    } catch (Exception e) {
      markProvisioned(targetGroup, false);
      throw e;
    } finally {
      this.addTargetDaoTimingInfo(new TargetDaoTimingInfo("deleteGroup", startNanos));
    }
  }

  // ==================== Entities (Emma members) ====================

  @Override
  public TargetDaoRetrieveAllEntitiesResponse retrieveAllEntities(TargetDaoRetrieveAllEntitiesRequest targetDaoRetrieveAllEntitiesRequest) {
    List<ProvisioningEntity> results = new ArrayList<ProvisioningEntity>();
    long startNanos = System.nanoTime();

    try {
      for (EmmaUser emmaUser : EmmaApiCommands.retrieveEmmaUsers(this.configId())) {
        this.trackOptedOut(emmaUser);
        results.add(emmaUser.toProvisioningEntity());
      }
      return new TargetDaoRetrieveAllEntitiesResponse(results);
    } finally {
      this.addTargetDaoTimingInfo(new TargetDaoTimingInfo("retrieveAllEntities", startNanos));
    }
  }

  @Override
  public TargetDaoRetrieveEntityResponse retrieveEntity(TargetDaoRetrieveEntityRequest targetDaoRetrieveEntityRequest) {
    long startNanos = System.nanoTime();

    try {
      EmmaUser emmaUser = EmmaApiCommands.retrieveEmmaUserByAttribute(this.configId(),
          targetDaoRetrieveEntityRequest.getSearchAttribute(),
          targetDaoRetrieveEntityRequest.getSearchAttributeValue());
      this.trackOptedOut(emmaUser);

      TargetDaoRetrieveEntityResponse targetDaoRetrieveEntityResponse = new TargetDaoRetrieveEntityResponse(
          emmaUser == null ? null : emmaUser.toProvisioningEntity());
      if (targetDaoRetrieveEntityRequest.isIncludeNativeEntity()) {
        targetDaoRetrieveEntityResponse.setTargetNativeEntity(emmaUser);
      }
      return targetDaoRetrieveEntityResponse;
    } finally {
      this.addTargetDaoTimingInfo(new TargetDaoTimingInfo("retrieveEntity", startNanos));
    }
  }

  @Override
  public TargetDaoInsertEntityResponse insertEntity(TargetDaoInsertEntityRequest targetDaoInsertEntityRequest) {
    long startNanos = System.nanoTime();
    ProvisioningEntity targetEntity = targetDaoInsertEntityRequest.getTargetEntity();

    try {
      EmmaUser emmaUser = EmmaUser.fromProvisioningEntity(targetEntity, null);

      // Emma members/add is keyed on email: it creates the member, or updates the member with that email
      EmmaUser createdUser = EmmaApiCommands.createEmmaUser(this.configId(), emmaUser);

      this.trackOptedOut(createdUser);

      targetEntity.setId(String.valueOf(createdUser.getId()));

      // the member was already in Emma (e.g. not found since matching on a custom field), so Grouper did not create it
      targetEntity.setInsertFoundExisting(createdUser.getAdded() != null && !createdUser.getAdded());
      markProvisioned(targetEntity, true);

      return new TargetDaoInsertEntityResponse();
    } catch (Exception e) {
      markProvisioned(targetEntity, false);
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
      // collect the field names that need to be updated from the provisioning object changes
      Set<String> fieldNamesToUpdate = new HashSet<String>();
      for (ProvisioningObjectChange provisioningObjectChange : GrouperUtil.nonNull(targetEntity.getInternal_objectChanges())) {
        fieldNamesToUpdate.add(provisioningObjectChange.getAttributeName());
      }

      EmmaUser emmaUser = EmmaUser.fromProvisioningEntity(targetEntity, null);
      EmmaApiCommands.updateEmmaUser(this.configId(), emmaUser, fieldNamesToUpdate);

      markProvisioned(targetEntity, true);

      // sync-back: members are captured on the read path only, so mark this updated member for the end-of-run
      // sync-back re-read so grouper_prov_user converges.  No-op when entity sync-back is off
      this.getGrouperProvisioner().retrieveGrouperProvisioningTargetNativeSync()
          .recordTargetNativeUserWrite(targetEntity.getId(), null);

      return new TargetDaoUpdateEntityResponse();
    } catch (Exception e) {
      markProvisioned(targetEntity, false);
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
      EmmaUser emmaUser = EmmaUser.fromProvisioningEntity(targetEntity, null);
      String configId = this.configId();

      // emmaDeleteEntityStrategy: archive (default), optOut, or purge
      switch (this.emmaConfiguration().getEmmaDeleteEntityStrategy()) {
        case optOut:
          // opted out members are still listed in Emma, so dont opt out again if already opted out
          if (this.optedOutMemberIds.contains(emmaUser.getId())) {
            GrouperUtil.mapAddValue(this.getGrouperProvisioner().getDebugMap(), "emmaOptOutSkippedAlreadyOptedOut", 1);
          } else {
            EmmaApiCommands.optOutEmmaUser(configId, emmaUser.getId());
            this.optedOutMemberIds.add(emmaUser.getId());
          }
          break;
        case purge:
          EmmaApiCommands.purgeEmmaUsers(configId, GrouperUtil.toList(emmaUser.getId()));
          break;
        case archive:
        default:
          EmmaApiCommands.archiveEmmaUser(configId, emmaUser.getId());
          break;
      }

      markProvisioned(targetEntity, true);

      return new TargetDaoDeleteEntityResponse();
    } catch (Exception e) {
      markProvisioned(targetEntity, false);
      throw e;
    } finally {
      this.addTargetDaoTimingInfo(new TargetDaoTimingInfo("deleteEntity", startNanos));
    }
  }

  // ==================== Memberships ====================

  /**
   * collate memberships by target group id
   * @param targetMemberships
   * @return group id to memberships
   */
  private static Map<String, List<ProvisioningMembership>> membershipsByGroupId(List<ProvisioningMembership> targetMemberships) {
    Map<String, List<ProvisioningMembership>> groupIdToMemberships = new LinkedHashMap<String, List<ProvisioningMembership>>();
    for (ProvisioningMembership targetMembership : GrouperUtil.nonNull(targetMemberships)) {
      String groupId = targetMembership.getProvisioningGroupId();
      List<ProvisioningMembership> memberships = groupIdToMemberships.get(groupId);
      if (memberships == null) {
        memberships = new ArrayList<ProvisioningMembership>();
        groupIdToMemberships.put(groupId, memberships);
      }
      memberships.add(targetMembership);
    }
    return groupIdToMemberships;
  }

  /**
   * the member ids of these memberships
   * @param memberships
   * @return the ids
   */
  private static List<Long> memberIds(List<ProvisioningMembership> memberships) {
    List<Long> memberIds = new ArrayList<Long>();
    for (ProvisioningMembership membership : memberships) {
      memberIds.add(GrouperUtil.longValue(membership.getProvisioningEntityId()));
    }
    return memberIds;
  }

  /**
   * insert memberships, one Emma call per group (PUT /groups/{id}/members with an array of member ids).
   * If a call fails, the memberships of that group get the exception and the other groups continue
   */
  @Override
  public TargetDaoInsertMembershipsResponse insertMemberships(TargetDaoInsertMembershipsRequest targetDaoInsertMembershipsRequest) {
    long startNanos = System.nanoTime();

    try {
      String configId = this.configId();

      Map<String, List<ProvisioningMembership>> groupIdToMemberships = membershipsByGroupId(targetDaoInsertMembershipsRequest.getTargetMemberships());

      for (String groupId : groupIdToMemberships.keySet()) {
        List<ProvisioningMembership> memberships = groupIdToMemberships.get(groupId);
        RuntimeException runtimeException = null;
        try {
          List<Long> memberIds = memberIds(memberships);
          EmmaApiCommands.addEmmaGroupMemberships(configId, GrouperUtil.longValue(groupId), memberIds);
          this.warnIfOptedOut(groupId, memberIds);
        } catch (RuntimeException e) {
          runtimeException = e;
        }
        for (ProvisioningMembership membership : memberships) {
          markProvisioned(membership, runtimeException == null);
          membership.setException(runtimeException);
          if (runtimeException == null) {
            // sync-back: memberships are write-tracked from successful writes, no-op when off
            EmmaProvisioningTargetNativeSync.captureMembershipInsertFromCurrentProvisioner(groupId, membership.getProvisioningEntityId());
          }
        }
      }

      return new TargetDaoInsertMembershipsResponse();
    } finally {
      this.addTargetDaoTimingInfo(new TargetDaoTimingInfo("insertMemberships", startNanos));
    }
  }

  /**
   * delete memberships, one Emma call per group (PUT /groups/{id}/members/remove with an array of member ids).
   * If a call fails, the memberships of that group get the exception and the other groups continue
   */
  @Override
  public TargetDaoDeleteMembershipsResponse deleteMemberships(TargetDaoDeleteMembershipsRequest targetDaoDeleteMembershipsRequest) {
    long startNanos = System.nanoTime();

    try {
      String configId = this.configId();

      Map<String, List<ProvisioningMembership>> groupIdToMemberships = membershipsByGroupId(targetDaoDeleteMembershipsRequest.getTargetMemberships());

      for (String groupId : groupIdToMemberships.keySet()) {
        List<ProvisioningMembership> memberships = groupIdToMemberships.get(groupId);
        RuntimeException runtimeException = null;
        try {
          EmmaApiCommands.removeEmmaGroupMemberships(configId, GrouperUtil.longValue(groupId), memberIds(memberships));
        } catch (RuntimeException e) {
          runtimeException = e;
        }
        for (ProvisioningMembership membership : memberships) {
          markProvisioned(membership, runtimeException == null);
          membership.setException(runtimeException);
          if (runtimeException == null) {
            // sync-back: memberships are write-tracked from successful writes, no-op when off
            EmmaProvisioningTargetNativeSync.captureMembershipDeleteFromCurrentProvisioner(groupId, membership.getProvisioningEntityId());
          }
        }
      }

      return new TargetDaoDeleteMembershipsResponse();
    } finally {
      this.addTargetDaoTimingInfo(new TargetDaoTimingInfo("deleteMemberships", startNanos));
    }
  }

  @Override
  public TargetDaoRetrieveMembershipsByGroupResponse retrieveMembershipsByGroup(TargetDaoRetrieveMembershipsByGroupRequest targetDaoRetrieveMembershipsByGroupRequest) {
    long startNanos = System.nanoTime();
    ProvisioningGroup targetGroup = targetDaoRetrieveMembershipsByGroupRequest.getTargetGroup();

    List<ProvisioningMembership> provisioningMemberships = new ArrayList<ProvisioningMembership>();

    try {
      String targetGroupId = resolveTargetGroupId(targetGroup, this.getGrouperProvisioner());

      if (StringUtils.isBlank(targetGroupId)) {
        return new TargetDaoRetrieveMembershipsByGroupResponse(provisioningMemberships);
      }

      List<EmmaUser> emmaUsers = EmmaApiCommands.retrieveEmmaGroupMembers(this.configId(), GrouperUtil.longValue(targetGroupId));

      for (EmmaUser emmaUser : emmaUsers) {
        ProvisioningMembership targetMembership = new ProvisioningMembership();
        targetMembership.setProvisioningGroupId(targetGroupId);
        targetMembership.setProvisioningEntityId(emmaUser.getId() == null ? null : Long.toString(emmaUser.getId()));
        provisioningMemberships.add(targetMembership);
      }

      // sync-back: Emma memberships come back per group, so capture them here while the members are in scope
      EmmaProvisioningTargetNativeSync.captureMembershipsForGroupForCurrentProvisioner(targetGroupId, emmaUsers);

      return new TargetDaoRetrieveMembershipsByGroupResponse(provisioningMemberships);

    } finally {
      this.addTargetDaoTimingInfo(new TargetDaoTimingInfo("retrieveMembershipsByGroup", startNanos));
    }
  }

  /**
   * get the target group id, from the group or by looking up the group
   * @param targetGroup
   * @param grouperProvisioner
   * @return the id or null if not found
   */
  public String resolveTargetGroupId(ProvisioningGroup targetGroup, GrouperProvisioner grouperProvisioner) {
    if (targetGroup == null) {
      return null;
    }

    if (StringUtils.isNotBlank(targetGroup.getId())) {
      return targetGroup.getId();
    }

    TargetDaoRetrieveGroupsRequest targetDaoRetrieveGroupsRequest = new TargetDaoRetrieveGroupsRequest();
    targetDaoRetrieveGroupsRequest.setTargetGroups(GrouperUtil.toList(targetGroup));
    targetDaoRetrieveGroupsRequest.setIncludeAllMembershipsIfApplicable(false);
    TargetDaoRetrieveGroupsResponse targetDaoRetrieveGroupsResponse = grouperProvisioner.retrieveGrouperProvisioningTargetDaoAdapter().retrieveGroups(
        targetDaoRetrieveGroupsRequest);

    if (targetDaoRetrieveGroupsResponse == null || GrouperUtil.length(targetDaoRetrieveGroupsResponse.getTargetGroups()) == 0) {
      return null;
    }

    return targetDaoRetrieveGroupsResponse.getTargetGroups().get(0).getId();
  }

  @Override
  public void registerGrouperProvisionerDaoCapabilities(GrouperProvisionerDaoCapabilities grouperProvisionerDaoCapabilities) {
    grouperProvisionerDaoCapabilities.setCanRetrieveAllEntities(true);
    grouperProvisionerDaoCapabilities.setCanRetrieveEntity(true);
    grouperProvisionerDaoCapabilities.setCanInsertEntity(true);
    grouperProvisionerDaoCapabilities.setCanUpdateEntity(true);
    grouperProvisionerDaoCapabilities.setCanDeleteEntity(true);
    grouperProvisionerDaoCapabilities.setCanRetrieveAllGroups(true);
    grouperProvisionerDaoCapabilities.setCanRetrieveGroup(true);
    grouperProvisionerDaoCapabilities.setCanInsertGroup(true);
    grouperProvisionerDaoCapabilities.setCanUpdateGroup(true);
    grouperProvisionerDaoCapabilities.setCanDeleteGroup(true);
    // Emma adds and removes arrays of member ids per group, so batch the memberships (one call per group)
    grouperProvisionerDaoCapabilities.setCanInsertMemberships(true);
    grouperProvisionerDaoCapabilities.setInsertMembershipsBatchSize(MEMBERSHIPS_BATCH_SIZE);
    grouperProvisionerDaoCapabilities.setCanDeleteMemberships(true);
    grouperProvisionerDaoCapabilities.setDeleteMembershipsBatchSize(MEMBERSHIPS_BATCH_SIZE);
    grouperProvisionerDaoCapabilities.setCanRetrieveMembershipsAllByGroup(true);
    // groups and members are captured from the raw Emma JSON at the EmmaApiCommands read seams,
    // memberships group-centric in this DAO, see EmmaProvisioningTargetNativeSync
    grouperProvisionerDaoCapabilities.setCanSyncBack(true);
  }

}
