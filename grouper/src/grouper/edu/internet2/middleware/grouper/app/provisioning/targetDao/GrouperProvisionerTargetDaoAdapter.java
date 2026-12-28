/**
 * 
 */
package edu.internet2.middleware.grouper.app.provisioning.targetDao;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;

import edu.internet2.middleware.grouper.app.loader.GrouperDaemonUtils;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioner;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningBehaviorMembershipType;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningConfiguration;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningConfigurationAttribute;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningConfigurationAttributeType;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningCrudOperationOrder;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningLists;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningType;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningAttribute;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningEntity;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningEntityWrapper;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningGroup;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningGroupWrapper;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningMembership;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningMembershipWrapper;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningObjectChange;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningObjectChangeAction;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningUpdatableAttributeAndValue;
import edu.internet2.middleware.grouper.util.GrouperCallable;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.collections.MultiKey;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncErrorCode;

/**
 * wraps the dao so it can convert methods and see if things are available
 * @author mchyzer-local
 *
 */
public class GrouperProvisionerTargetDaoAdapter extends GrouperProvisionerTargetDaoBase {

  @Override
  public boolean loggingStart() {
    return this.wrappedDao.loggingStart();
  }

  @Override
  public String loggingStop() {
    return this.wrappedDao.loggingStop();
  }


  public GrouperProvisionerTargetDaoBase wrappedDao;
  
  /** logger */
  private static final Log LOG = GrouperUtil.getLog(GrouperProvisionerTargetDaoAdapter.class);
  
  
  @Override
  public GrouperProvisionerDaoCapabilities getGrouperProvisionerDaoCapabilities() {
    return this.wrappedDao.getGrouperProvisionerDaoCapabilities();
  }

  @Override
  public void setGrouperProvisionerDaoCapabilities(
      GrouperProvisionerDaoCapabilities grouperProvisionerDaoCapabilities) {
    this.wrappedDao.setGrouperProvisionerDaoCapabilities(grouperProvisionerDaoCapabilities);
  }


  @Override
  public void addTargetDaoTimingInfo(TargetDaoTimingInfo targetDaoTimingInfo) {
    this.wrappedDao.addTargetDaoTimingInfo(targetDaoTimingInfo);
  }


  @Override
  public List<TargetDaoTimingInfo> getTargetDaoTimingInfos() {
    return this.wrappedDao.getTargetDaoTimingInfos();
  }


  @Override
  public void setTargetDaoTimingInfos(List<TargetDaoTimingInfo> targetDaoTimingInfos) {
    this.wrappedDao.setTargetDaoTimingInfos(targetDaoTimingInfos);
  }


  public GrouperProvisionerTargetDaoBase getWrappedDao() {
    return wrappedDao;
  }

  
  public void setWrappedDao(GrouperProvisionerTargetDaoBase wrappedDao) {
    this.wrappedDao = wrappedDao;
  }

  public GrouperProvisionerTargetDaoAdapter(GrouperProvisioner grouperProvisioner, GrouperProvisionerTargetDaoBase wrappedDao) {
    super();
    super.setGrouperProvisioner(grouperProvisioner);
    this.wrappedDao = wrappedDao;
  }

  /**
   *
   */
  public GrouperProvisionerTargetDaoAdapter() {
  }

  /**
   * Emits live "verb: N of M" progress labels on the target side as the parallel batches of a
   * write/retrieve operation complete.  All the batch loops in this adapter run their batches on the
   * executor thread pool, so completions arrive out of order and from multiple threads; the count is
   * an AtomicInteger and the label is last-writer-wins (advisory), which is fine for a status line
   * refreshed once a minute by the heartbeat.  One instance per operation, created before its loop.
   */
  private final class TargetProgressLabel {

    /** e.g. "inserting entities", "retrieving groups" */
    private final String verb;

    /** total objects across all batches */
    private final int total;

    /** objects completed so far across all batches */
    private final AtomicInteger done = new AtomicInteger(0);

    private TargetProgressLabel(String verb, int total) {
      this.verb = verb;
      this.total = total;
    }

    /**
     * record that a batch of the given size finished and refresh the label
     * @param count number of objects in the batch that just completed
     */
    private void batchCompleted(int count) {
      GrouperProvisionerTargetDaoAdapter.this.getGrouperProvisioner()
          .assignProgressLabelTarget(this.verb + ": " + this.done.addAndGet(count) + " of " + this.total);
    }
  }

  @Override
  public void registerGrouperProvisionerDaoCapabilities(
      GrouperProvisionerDaoCapabilities grouperProvisionerDaoCapabilities) {
    // this probably would never be called here, but just delegate just in case
    this.wrappedDao.registerGrouperProvisionerDaoCapabilities(grouperProvisionerDaoCapabilities);
  }


  @Override
  public TargetDaoRetrieveAllGroupsResponse retrieveAllGroups(
      TargetDaoRetrieveAllGroupsRequest targetDaoRetrieveAllGroupsRequest) {
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveAllGroups(), false)) {
      boolean hasError = false;
      boolean commandLogStarted = false;
      try {
        commandLogStarted = commandLogStartLoggingIfConfigured();
  
        GrouperUtil.mapAddValue(GrouperProvisionerTargetDaoAdapter.this.getGrouperProvisioner().getDebugMap(), "targetRetrieveAllGroups", 1);
        TargetDaoRetrieveAllGroupsResponse targetDaoRetrieveAllGroupsResponse = this.wrappedDao.retrieveAllGroups(targetDaoRetrieveAllGroupsRequest);
        
        hasError = logGroups(targetDaoRetrieveAllGroupsResponse.getTargetGroups());
        return targetDaoRetrieveAllGroupsResponse;
      } catch (RuntimeException e) {
        hasError = true;
        throw e;
      } finally {
        commandLogFinallyBlock(commandLogStarted, hasError, "retrieveAllGroups");
      }

    }
    throw new RuntimeException("Dao cannot retrieve all groups");
  }

  /**
   * finally block for command logging
   * @param hasError
   * @param method
   */
  public void commandLogFinallyBlock(boolean commandLogStarted, boolean hasError, String method) {
    if (!commandLogStarted) {
      return;
    }
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isLogCommandsAlways()
        || (hasError && this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isLogCommandsOnError())) {
      String debugInfo = this.getGrouperProvisioner().retrieveGrouperProvisioningTargetDaoAdapter().loggingStop();
      debugInfo = StringUtils.defaultString(debugInfo, "None implemented for this DAO");
      String theLog = "Command log for provisioner '" + this.getGrouperProvisioner().getConfigId() 
          + "' - '" + this.getGrouperProvisioner().getInstanceId() + "', " + method + ": " + debugInfo;
      if (hasError) {
        this.getGrouperProvisioner().retrieveGrouperProvisioningLogCommands().errorLog(theLog);
      } else {
        this.getGrouperProvisioner().retrieveGrouperProvisioningLogCommands().infoLog(theLog);
      }     
    }
  }


  @Override
  public TargetDaoRetrieveAllEntitiesResponse retrieveAllEntities(
      TargetDaoRetrieveAllEntitiesRequest targetDaoRetrieveAllEntitiesRequest) {
    
    if (!targetDaoRetrieveAllEntitiesRequest.isIncludeNativeEntity()) {
      if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningType() == GrouperProvisioningType.fullProvisionFull
          && this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isLoadEntitiesToGrouperTable()) {
        targetDaoRetrieveAllEntitiesRequest.setIncludeNativeEntity(true);
      }
    }

    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveAllEntities(), false)) {
      boolean hasError = false;
      boolean commandLogStarted = false;
      try {
        commandLogStarted = commandLogStartLoggingIfConfigured();

        GrouperUtil.mapAddValue(GrouperProvisionerTargetDaoAdapter.this.getGrouperProvisioner().getDebugMap(), "targetRetrieveAllEntities", 1);
        TargetDaoRetrieveAllEntitiesResponse targetDaoRetrieveAllEntitiesResponse = this.wrappedDao.retrieveAllEntities(targetDaoRetrieveAllEntitiesRequest);
        hasError = logEntities(targetDaoRetrieveAllEntitiesResponse.getTargetEntities());
        return targetDaoRetrieveAllEntitiesResponse;
      } catch (RuntimeException e) {
        hasError = true;
        throw e;
      } finally {
        commandLogFinallyBlock(commandLogStarted, hasError, "retrieveAllEntities");
      }
        
    }
    
    throw new RuntimeException("Dao cannot retrieve all entities");
    
  }

  public boolean commandLogStartLoggingIfConfigured() {
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isLogCommandsAlways()
        || this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isLogCommandsOnError()) {
      return this.getGrouperProvisioner().retrieveGrouperProvisioningTargetDaoAdapter().loggingStart();
    }
    return false;
  }


  @Override
  public TargetDaoRetrieveAllMembershipsResponse retrieveAllMemberships(
      TargetDaoRetrieveAllMembershipsRequest targetDaoRetrieveAllMembershipsRequest) {

      boolean hasError = false;
      boolean commandLogStarted = false;
      try {
        commandLogStarted = commandLogStartLoggingIfConfigured();
      
        TargetDaoRetrieveAllMembershipsResponse targetDaoRetrieveAllMembershipsResponse = null;
        
        // if the capability to retrieve all memberships is there, call that
        if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isSelectMembershipsAllWithRetrieveAllMembershipsDao()) {
          GrouperUtil.mapAddValue(GrouperProvisionerTargetDaoAdapter.this.getGrouperProvisioner().getDebugMap(), "targetRetrieveAllMemberships", 1);
          targetDaoRetrieveAllMembershipsResponse = this.wrappedDao.retrieveAllMemberships(targetDaoRetrieveAllMembershipsRequest);
          
        } else if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isSelectMembershipsAllForGroup()) {
          GrouperUtil.mapAddValue(GrouperProvisionerTargetDaoAdapter.this.getGrouperProvisioner().getDebugMap(), "targetRetrieveAllMembershipsByGroups", 1);

          TargetDaoRetrieveMembershipsByGroupsRequest groupsRequest = new TargetDaoRetrieveMembershipsByGroupsRequest();
          
          List<ProvisioningGroup> targetProvisioningGroups = this.getGrouperProvisioner().retrieveGrouperProvisioningData().retrieveTargetProvisioningGroups();
          
          groupsRequest.setTargetGroups(targetProvisioningGroups);
          TargetDaoRetrieveMembershipsByGroupsResponse targetDaoRetrieveMembershipsByGroupsResponse = retrieveMembershipsByGroups(groupsRequest);
          targetDaoRetrieveAllMembershipsResponse = new TargetDaoRetrieveAllMembershipsResponse(targetDaoRetrieveMembershipsByGroupsResponse.getTargetMemberships());
          
          for (ProvisioningGroup targetGroup: targetProvisioningGroups) {
            targetGroup.getProvisioningGroupWrapper().getProvisioningStateGroup().setSelectAllMembershipsResultProcessed(true);
          }
          
        } else if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isSelectMembershipsAllForEntity()) {
          GrouperUtil.mapAddValue(GrouperProvisionerTargetDaoAdapter.this.getGrouperProvisioner().getDebugMap(), "targetRetrieveAllMembershipsByEntities", 1);
          
          List<ProvisioningEntity> targetProvisioningEntities = this.getGrouperProvisioner().retrieveGrouperProvisioningData().retrieveTargetProvisioningEntities();
          
          TargetDaoRetrieveMembershipsByEntitiesRequest entitiesRequest = new TargetDaoRetrieveMembershipsByEntitiesRequest();
          entitiesRequest.setTargetEntities(targetProvisioningEntities);
          
          TargetDaoRetrieveMembershipsByEntitiesResponse targetDaoRetrieveMembershipsByEntitiesResponse = retrieveMembershipsByEntities(entitiesRequest);
          targetDaoRetrieveAllMembershipsResponse = new TargetDaoRetrieveAllMembershipsResponse(targetDaoRetrieveMembershipsByEntitiesResponse.getTargetMemberships());
          
          for (ProvisioningEntity targetEntity: targetProvisioningEntities) {
            targetEntity.getProvisioningEntityWrapper().getProvisioningStateEntity().setSelectAllMembershipResultProcessed(true);
          }
          
        } else {
          throw new RuntimeException("Dao cannot retrieve all memberships");
        }

        
        hasError = logMemberships(targetDaoRetrieveAllMembershipsResponse.getTargetMemberships());
        return targetDaoRetrieveAllMembershipsResponse;
      } catch (RuntimeException e) {
        hasError = true;
        throw e;
      } finally {
        commandLogFinallyBlock(commandLogStarted, hasError, "retrieveAllMemberships");
      }

    }


  /**
   * dont call this, call the plural
   */
  @Override
  public TargetDaoDeleteGroupResponse deleteGroup(
      TargetDaoDeleteGroupRequest targetDaoDeleteGroupRequest) {
    throw new RuntimeException("Dont call this, call the plural");
  }

  private int errorCountForDbLogs = 0;

  public void logError(String error) {
    LOG.error(error);
    if (errorCountForDbLogs++ < 100) {
      this.getGrouperProvisioner().retrieveGrouperProvisioningObjectLog().getObjectLog().append(new Timestamp(System.currentTimeMillis())).append(": ERROR: ").append(error).append("\n\n");
    }
  }
  
  /**
   * 
   * @param targetGroup
   */
  public void insertGroupHelper(ProvisioningGroup targetGroup) {
    TargetDaoInsertGroupRequest targetDaoInsertGroupRequest = new TargetDaoInsertGroupRequest(targetGroup);
    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();

      this.wrappedDao.insertGroup(targetDaoInsertGroupRequest);
      hasError = logGroup(targetGroup);
      if (targetGroup.getProvisioned() == null) {
        throw new RuntimeException("Dao did not set inserted group as provisioned: " + this.wrappedDao);
      }
    } catch (RuntimeException e) {
      GrouperUtil.injectInException(e, targetGroup.toString());
      hasError = true;

      if (this.getGrouperProvisioner().retrieveGrouperProvisioningLog().shouldLogError("groupInsert")) {
        logError(this.getGrouperProvisioner().retrieveGrouperProvisioningLog().prefixLogLinesWithInstanceId(
            "Error inserting group " + GrouperUtil.getFullStackTrace(e)));
      }

      if (targetGroup.getProvisioned() == null) {
        targetGroup.setProvisioned(false);
      }
      if (targetGroup.getException() == null) {
        targetGroup.setException(e);
      }
      logGroup(targetGroup);
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "insertGroup");
    }

  }
  
  @Override
  public TargetDaoInsertGroupResponse insertGroup(TargetDaoInsertGroupRequest targetDaoInsertGroupRequest) {

    throw new RuntimeException("Dont call this, call the plural");

  }

  @Override
  public TargetDaoSendChangesToTargetResponse sendChangesToTarget(
      TargetDaoSendChangesToTargetRequest targetDaoSendChangesToTargetRequest) {
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()) {
      return null;
    }
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanSendChangesToTarget(), false)) {
      boolean hasError = false;
      boolean commandLogStarted = false;
      try {
        commandLogStarted = commandLogStartLoggingIfConfigured();

        this.wrappedDao.sendChangesToTarget(targetDaoSendChangesToTargetRequest);
        if (logProvisioningLists(targetDaoSendChangesToTargetRequest.getTargetObjectInserts())) {
          hasError = true;
        }
        if (logProvisioningLists(targetDaoSendChangesToTargetRequest.getTargetObjectUpdates())) {
          hasError = true;
        }
        if (logProvisioningLists(targetDaoSendChangesToTargetRequest.getTargetObjectDeletes())) {
          hasError = true;
        }
        
        GrouperDaemonUtils.stopProcessingIfJobPaused();
      } catch (RuntimeException e) {
        hasError = true;
        throw e;
      } finally {
        commandLogFinallyBlock(commandLogStarted, hasError, "sendChangesToTarget");
      }

    } else if (this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getCrudOperationOrder() 
        == GrouperProvisioningCrudOperationOrder.insertsFirst) {
      sendChangesToTargetInsertsFirst(targetDaoSendChangesToTargetRequest);
    } else {
      sendChangesToTargetDeletesFirst(targetDaoSendChangesToTargetRequest);
    }
    return null;

  }

  /**
   * send the changes to the target with removing operations before creating operations.  Membership
   * deletes go first so a group is emptied before it is deleted, and so capacity limited targets have
   * room freed up before the inserts run.  This is the default order.
   * @param targetDaoSendChangesToTargetRequest
   */
  private void sendChangesToTargetDeletesFirst(
      TargetDaoSendChangesToTargetRequest targetDaoSendChangesToTargetRequest) {

    boolean sendAllMembershipChangesAtOnce = GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanSendMembershipChangesToTarget(), false);
    
    if (sendAllMembershipChangesAtOnce) {
      TargetDaoSendMembershipChangesToTargetRequest targetDaoSendMembershipChangesToTargetRequest = new TargetDaoSendMembershipChangesToTargetRequest(
          targetDaoSendChangesToTargetRequest.getTargetObjectInserts().getProvisioningMemberships(), 
          targetDaoSendChangesToTargetRequest.getTargetObjectUpdates().getProvisioningMemberships(),
          targetDaoSendChangesToTargetRequest.getTargetObjectDeletes().getProvisioningMemberships(),
          targetDaoSendChangesToTargetRequest.getTargetObjectReplaces().getProvisioningMemberships());
      sendMembershipChangesToTarget(targetDaoSendMembershipChangesToTargetRequest);
      
    } else {
      TargetDaoSendMembershipChangesToTargetRequest targetDaoSendMembershipChangesToTargetRequest = new TargetDaoSendMembershipChangesToTargetRequest(
          new ArrayList<>(), 
          new ArrayList<>(),
          targetDaoSendChangesToTargetRequest.getTargetObjectDeletes().getProvisioningMemberships(),
          new HashMap<>());
      sendMembershipChangesToTarget(targetDaoSendMembershipChangesToTargetRequest);
    }
    
    {
      TargetDaoSendGroupChangesToTargetRequest targetDaoSendGroupChangesToTargetRequest = new TargetDaoSendGroupChangesToTargetRequest(
          targetDaoSendChangesToTargetRequest.getTargetObjectInserts().getProvisioningGroups(), 
          targetDaoSendChangesToTargetRequest.getTargetObjectUpdates().getProvisioningGroups(),
          targetDaoSendChangesToTargetRequest.getTargetObjectDeletes().getProvisioningGroups());
      sendGroupChangesToTarget(targetDaoSendGroupChangesToTargetRequest);
    }
    {
      TargetDaoSendEntityChangesToTargetRequest targetDaoSendEntityChangesToTargetRequest = new TargetDaoSendEntityChangesToTargetRequest(
          targetDaoSendChangesToTargetRequest.getTargetObjectInserts().getProvisioningEntities(), 
          targetDaoSendChangesToTargetRequest.getTargetObjectUpdates().getProvisioningEntities(),
          targetDaoSendChangesToTargetRequest.getTargetObjectDeletes().getProvisioningEntities());
      sendEntityChangesToTarget(targetDaoSendEntityChangesToTargetRequest);
    }
    if (!sendAllMembershipChangesAtOnce) {
      TargetDaoSendMembershipChangesToTargetRequest targetDaoSendMembershipChangesToTargetRequest = new TargetDaoSendMembershipChangesToTargetRequest(
          targetDaoSendChangesToTargetRequest.getTargetObjectInserts().getProvisioningMemberships(), 
          targetDaoSendChangesToTargetRequest.getTargetObjectUpdates().getProvisioningMemberships(),
          new ArrayList<>(),
          targetDaoSendChangesToTargetRequest.getTargetObjectReplaces().getProvisioningMemberships());
      sendMembershipChangesToTarget(targetDaoSendMembershipChangesToTargetRequest);
    }
  }

  /**
   * send the changes to the target with every creating operation before every removing operation, so
   * that entities gaining access do not wait behind the entire delete queue.  Membership inserts stay
   * after the group and entity inserts since they depend on them, and membership deletes stay ahead of
   * the group and entity deletes so a group is emptied before it is removed.
   * 
   * Note: a rename within a single run (old object deleted, new object inserted carrying the same
   * unique name) will collide here since the old object is still in the target when the insert runs.
   * Capacity capped targets have the same exposure.  That is why this is opt in.
   * @param targetDaoSendChangesToTargetRequest
   */
  private void sendChangesToTargetInsertsFirst(
      TargetDaoSendChangesToTargetRequest targetDaoSendChangesToTargetRequest) {

    boolean sendAllMembershipChangesAtOnce = GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanSendMembershipChangesToTarget(), false);

    List<ProvisioningGroup> groupInserts = targetDaoSendChangesToTargetRequest.getTargetObjectInserts().getProvisioningGroups();
    List<ProvisioningGroup> groupUpdates = targetDaoSendChangesToTargetRequest.getTargetObjectUpdates().getProvisioningGroups();
    List<ProvisioningGroup> groupDeletes = targetDaoSendChangesToTargetRequest.getTargetObjectDeletes().getProvisioningGroups();

    List<ProvisioningEntity> entityInserts = targetDaoSendChangesToTargetRequest.getTargetObjectInserts().getProvisioningEntities();
    List<ProvisioningEntity> entityUpdates = targetDaoSendChangesToTargetRequest.getTargetObjectUpdates().getProvisioningEntities();
    List<ProvisioningEntity> entityDeletes = targetDaoSendChangesToTargetRequest.getTargetObjectDeletes().getProvisioningEntities();

    // group inserts and updates.  skip the call if there is nothing to do so a dao which implements
    // canSendGroupChangesToTarget does not get an extra no-op invocation
    if (GrouperUtil.length(groupInserts) > 0 || GrouperUtil.length(groupUpdates) > 0) {
      sendGroupChangesToTarget(new TargetDaoSendGroupChangesToTargetRequest(
          groupInserts, groupUpdates, new ArrayList<>()));
    }

    // entity inserts and updates
    if (GrouperUtil.length(entityInserts) > 0 || GrouperUtil.length(entityUpdates) > 0) {
      sendEntityChangesToTarget(new TargetDaoSendEntityChangesToTargetRequest(
          entityInserts, entityUpdates, new ArrayList<>()));
    }

    if (sendAllMembershipChangesAtOnce) {
      // the dao receives all the membership changes in one call and picks its own order
      sendMembershipChangesToTarget(new TargetDaoSendMembershipChangesToTargetRequest(
          targetDaoSendChangesToTargetRequest.getTargetObjectInserts().getProvisioningMemberships(), 
          targetDaoSendChangesToTargetRequest.getTargetObjectUpdates().getProvisioningMemberships(),
          targetDaoSendChangesToTargetRequest.getTargetObjectDeletes().getProvisioningMemberships(),
          targetDaoSendChangesToTargetRequest.getTargetObjectReplaces().getProvisioningMemberships()));
    } else {
      // membership inserts, updates, replaces
      sendMembershipChangesToTarget(new TargetDaoSendMembershipChangesToTargetRequest(
          targetDaoSendChangesToTargetRequest.getTargetObjectInserts().getProvisioningMemberships(), 
          targetDaoSendChangesToTargetRequest.getTargetObjectUpdates().getProvisioningMemberships(),
          new ArrayList<>(),
          targetDaoSendChangesToTargetRequest.getTargetObjectReplaces().getProvisioningMemberships()));

      // then membership deletes
      sendMembershipChangesToTarget(new TargetDaoSendMembershipChangesToTargetRequest(
          new ArrayList<>(), 
          new ArrayList<>(),
          targetDaoSendChangesToTargetRequest.getTargetObjectDeletes().getProvisioningMemberships(),
          new HashMap<>()));
    }

    // group deletes
    if (GrouperUtil.length(groupDeletes) > 0) {
      sendGroupChangesToTarget(new TargetDaoSendGroupChangesToTargetRequest(
          new ArrayList<>(), new ArrayList<>(), groupDeletes));
    }

    // entity deletes
    if (GrouperUtil.length(entityDeletes) > 0) {
      sendEntityChangesToTarget(new TargetDaoSendEntityChangesToTargetRequest(
          new ArrayList<>(), new ArrayList<>(), entityDeletes));
    }
  }


  @Override
  public TargetDaoSendGroupChangesToTargetResponse sendGroupChangesToTarget(
      TargetDaoSendGroupChangesToTargetRequest targetDaoSendGroupChangesToTargetRequest) {

    if (this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()) {
      return null;
    }

    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanSendGroupChangesToTarget(), false)) {
      boolean hasError = false;
      boolean commandLogStarted = false;
      try {
        commandLogStarted = commandLogStartLoggingIfConfigured();

        TargetDaoSendGroupChangesToTargetResponse targetDaoSendGroupChangesToTargetResponse = this.wrappedDao.sendGroupChangesToTarget(targetDaoSendGroupChangesToTargetRequest);
        if (logGroups(targetDaoSendGroupChangesToTargetRequest.getTargetGroupInserts())) {
          hasError = true;
        }
        if (logGroups(targetDaoSendGroupChangesToTargetRequest.getTargetGroupUpdates())) {
          hasError = true;
        }
        if (logGroups(targetDaoSendGroupChangesToTargetRequest.getTargetGroupDeletes())) {
          hasError = true;
        }
        
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        Set<ProvisioningGroupWrapper> provisioningGroupWrappersSuccessfullyUpdated = new HashSet<ProvisioningGroupWrapper>();
        for (ProvisioningGroup provisioningGroup : targetDaoSendGroupChangesToTargetRequest.getTargetGroupInserts()) { 
          if (provisioningGroup.getProvisioned() != null && provisioningGroup.getProvisioned()) {
            provisioningGroupWrappersSuccessfullyUpdated.add(provisioningGroup.getProvisioningGroupWrapper());
          }
        }
        
        for (ProvisioningGroup provisioningGroup : targetDaoSendGroupChangesToTargetRequest.getTargetGroupUpdates()) { 
          if (provisioningGroup.getProvisioned() != null && provisioningGroup.getProvisioned()) {
            provisioningGroupWrappersSuccessfullyUpdated.add(provisioningGroup.getProvisioningGroupWrapper());
          }
        }
        
        for (ProvisioningGroup provisioningGroup : targetDaoSendGroupChangesToTargetRequest.getTargetGroupDeletes()) { 
          if (provisioningGroup.getProvisioned() != null && provisioningGroup.getProvisioned()) {
            provisioningGroupWrappersSuccessfullyUpdated.add(provisioningGroup.getProvisioningGroupWrapper());
          }
        }
        
        // update the cache
        this.getGrouperProvisioner().retrieveGrouperProvisioningLinkLogic().updateGroupLink(provisioningGroupWrappersSuccessfullyUpdated, false);
        
        return targetDaoSendGroupChangesToTargetResponse;

      } catch (RuntimeException e) {
        hasError = true;
        throw e;
      } finally {
        commandLogFinallyBlock(commandLogStarted, hasError, "sendGroupChangesToTarget");
      }

    }
    if (GrouperUtil.length(targetDaoSendGroupChangesToTargetRequest.getTargetGroupDeletes()) > 0){
      List<ProvisioningGroup> targetGroupDeletes = targetDaoSendGroupChangesToTargetRequest.getTargetGroupDeletes();
      TargetDaoDeleteGroupsRequest targetDaoDeleteGroupsRequest = new TargetDaoDeleteGroupsRequest();
      targetDaoDeleteGroupsRequest.setTargetGroups(targetGroupDeletes);
      this.deleteGroups(targetDaoDeleteGroupsRequest);
    }

    if (GrouperUtil.length(targetDaoSendGroupChangesToTargetRequest.getTargetGroupInserts()) > 0){
      List<ProvisioningGroup> targetGroupInserts = targetDaoSendGroupChangesToTargetRequest.getTargetGroupInserts();
      
      this.insertGroups(new TargetDaoInsertGroupsRequest(targetGroupInserts));
    }
    if (GrouperUtil.length(targetDaoSendGroupChangesToTargetRequest.getTargetGroupUpdates()) > 0){
      List<ProvisioningGroup> targetGroupUpdates = targetDaoSendGroupChangesToTargetRequest.getTargetGroupUpdates();
      
      this.updateGroups(new TargetDaoUpdateGroupsRequest(targetGroupUpdates));
    }
    return null;

  }

  public TargetDaoUpdateGroupsResponse updateGroupsHelper(
      TargetDaoUpdateGroupsRequest targetDaoUpdateGroupsRequest) {
    
    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();

      TargetDaoUpdateGroupsResponse targetDaoUpdateGroupsResponse = this.wrappedDao.updateGroups(targetDaoUpdateGroupsRequest);
      hasError = logGroups(targetDaoUpdateGroupsRequest.getTargetGroups());
      
      for (ProvisioningGroup provisioningGroup : targetDaoUpdateGroupsRequest.getTargetGroups()) { 
        if (provisioningGroup.getProvisioned() == null) {
          throw new RuntimeException("Dao did not set updated group as provisioned: " + this.wrappedDao);
        }
      }

      return targetDaoUpdateGroupsResponse;
    } catch (RuntimeException e) {
      boolean first = true;
      hasError = true;

      for (ProvisioningGroup targetGroup : targetDaoUpdateGroupsRequest.getTargetGroups()) { 
        
        if(first) {
          if (this.getGrouperProvisioner().retrieveGrouperProvisioningLog().shouldLogError("entityUpdate")) {
            logError(this.getGrouperProvisioner().retrieveGrouperProvisioningLog().prefixLogLinesWithInstanceId(
                "Error updating groups, e.g. " + (targetGroup == null ? null : targetGroup.toString())+ "\n" + GrouperUtil.getFullStackTrace(e)));
          }
        }
        first = false;

        if (targetGroup.getProvisioned() == null) {
          targetGroup.setProvisioned(false);
        }
        if (targetGroup.getException() == null) {
          targetGroup.setException(e);
        }
        setExceptionForMembershipsWhenGroupOrEntityAttributes(null, targetGroup, e);
      }
      logGroups(targetDaoUpdateGroupsRequest.getTargetGroups());
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "updateGroups");
    }
    return null;
  }


  @Override
  public TargetDaoUpdateGroupsResponse updateGroups(
      TargetDaoUpdateGroupsRequest targetDaoUpdateGroupsRequest) {
    
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()
        || GrouperUtil.length(targetDaoUpdateGroupsRequest.getTargetGroups()) == 0) {
      return new TargetDaoUpdateGroupsResponse();
    }
    List<ProvisioningGroup> targetGroups = targetDaoUpdateGroupsRequest.getTargetGroups();
    List<GrouperCallable<Void>> grouperCallables = new ArrayList<GrouperCallable<Void>>();
    
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanUpdateGroups(), false)) {
      
      int batchSize = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getProvisionerBatchingUpdateGroups();
      int numberOfBatches = GrouperUtil.batchNumberOfBatches(targetGroups, batchSize, true);

      final TargetProgressLabel progressLabel = new TargetProgressLabel("updating groups", GrouperUtil.length(targetGroups));

      for (int i=0;i<numberOfBatches;i++) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        final List<ProvisioningGroup> batchTargetGroups = GrouperUtil.batchList(targetGroups, batchSize, i);
        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("updateGroups_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

          @Override
          public Void callLogic() {
            TargetDaoUpdateGroupsRequest targetDaoUpdateGroupsRequestLocal = new TargetDaoUpdateGroupsRequest();
            targetDaoUpdateGroupsRequestLocal.setTargetGroups(batchTargetGroups);
            updateGroupsHelper(targetDaoUpdateGroupsRequestLocal);
            progressLabel.batchCompleted(GrouperUtil.length(batchTargetGroups));
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanUpdateGroup(), false)) {

      for (ProvisioningGroup targetGroup : targetGroups) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("updateGroup_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {
  
          @Override
          public Void callLogic() {
            TargetDaoUpdateGroupRequest targetDaoUpdateGroupRequest = new TargetDaoUpdateGroupRequest();
            targetDaoUpdateGroupRequest.setTargetGroup(targetGroup);
            updateGroupHelper(targetDaoUpdateGroupRequest);
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else {

      throw new RuntimeException("Dao cannot update group or groups");
    }
    
    GrouperUtil.executorServiceSubmit(this.getGrouperProvisioner().retrieveExecutorService(), grouperCallables);
    
    Set<ProvisioningGroupWrapper> provisioningGroupWrappersSuccessfullyUpdateed = new HashSet<ProvisioningGroupWrapper>();
    for (ProvisioningGroup targetGroup : targetGroups) { 
      if (targetGroup.getProvisioned() != null && targetGroup.getProvisioned()) {
        provisioningGroupWrappersSuccessfullyUpdateed.add(targetGroup.getProvisioningGroupWrapper());
      }

    }

    // update the cache
    this.getGrouperProvisioner().retrieveGrouperProvisioningLinkLogic().updateGroupLink(provisioningGroupWrappersSuccessfullyUpdateed, false);
    
    return new TargetDaoUpdateGroupsResponse();

  }

  public void deleteMembershipsHelper(List<ProvisioningMembership> targetMemberships) {
    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();

      TargetDaoDeleteMembershipsRequest targetDaoDeleteMembershipsRequest = new TargetDaoDeleteMembershipsRequest(targetMemberships);

      this.wrappedDao.deleteMemberships(targetDaoDeleteMembershipsRequest);

      for (ProvisioningMembership provisioningMembership : targetMemberships) { 
        if (provisioningMembership.getProvisioned() == null) {
          throw new RuntimeException("Dao did not set deleted membership as provisioned: " + this.wrappedDao);
        }
      }

      hasError = logMemberships(targetMemberships);

    } catch (RuntimeException e) {
      hasError = true;
      boolean first = true;
      for (ProvisioningMembership targetMembership : targetMemberships) { 
        if(first) {
          if (this.getGrouperProvisioner().retrieveGrouperProvisioningLog().shouldLogError("membershipDelete")) {
            logError(this.getGrouperProvisioner().retrieveGrouperProvisioningLog().prefixLogLinesWithInstanceId(
                "Error deleting memberships, e.g. " + (targetMembership == null ? null : targetMembership.toString()) + "\n" + GrouperUtil.getFullStackTrace(e)));
          }
        }
        
        first = false;

        if (targetMembership.getProvisioned() == null) {
          targetMembership.setProvisioned(false);
        }
        if (targetMembership.getException() == null) {
          targetMembership.setException(e);
        }
      }
      logMemberships(targetMemberships);
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "deleteMemberships");
    }

  }

  @Override
  public TargetDaoDeleteMembershipsResponse deleteMemberships(
      TargetDaoDeleteMembershipsRequest targetDaoDeleteMembershipsRequest) {

    if (this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()
        || GrouperUtil.length(targetDaoDeleteMembershipsRequest.getTargetMemberships()) == 0) {
      return new TargetDaoDeleteMembershipsResponse();
    }
    List<ProvisioningMembership> targetMemberships = targetDaoDeleteMembershipsRequest.getTargetMemberships();
    List<GrouperCallable<Void>> grouperCallables = new ArrayList<GrouperCallable<Void>>();
    
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanDeleteMemberships(), false)) {
      
      int batchSize = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getProvisionerBatchingDeleteMemberships();
      int numberOfBatches = GrouperUtil.batchNumberOfBatches(targetMemberships, batchSize, true);

      final TargetProgressLabel progressLabel = new TargetProgressLabel("deleting memberships", GrouperUtil.length(targetMemberships));

      for (int i=0;i<numberOfBatches;i++) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        final List<ProvisioningMembership> batchTargetMemberships = GrouperUtil.batchList(targetMemberships, batchSize, i);
        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("deleteMemberships_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

          @Override
          public Void callLogic() {

            deleteMembershipsHelper(batchTargetMemberships);
            progressLabel.batchCompleted(GrouperUtil.length(batchTargetMemberships));
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanDeleteMembership(), false)) {

      for (ProvisioningMembership targetMembership : targetMemberships) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("deleteMembership_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {
  
          @Override
          public Void callLogic() {
            
            deleteMembershipHelper(targetMembership);
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else {

      throw new RuntimeException("Dao cannot delete membership or memberships");
    }
    
    GrouperUtil.executorServiceSubmit(this.getGrouperProvisioner().retrieveExecutorService(), grouperCallables);
    
    return new TargetDaoDeleteMembershipsResponse();
    
  }


  @Override
  public TargetDaoRetrieveAllDataResponse retrieveAllData(
      TargetDaoRetrieveAllDataRequest targetDaoRetrieveAllDataRequest) {

    if (!targetDaoRetrieveAllDataRequest.isIncludeNativeEntity()) {
      if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningType() == GrouperProvisioningType.fullProvisionFull
          && this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isLoadEntitiesToGrouperTable()) {
        targetDaoRetrieveAllDataRequest.setIncludeNativeEntity(true);
      }
    }

    // only retrieve all data if we can and if we're selecting all groups or can't select individual groups
    // and if we're selecting all entities or can't select individual entities
    
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isSelectAllData()) {
      this.getGrouperProvisioner().getDebugMap().put("retrieveAllData", true);
      boolean hasError = false;
      boolean commandLogStarted = false;
      try {
        commandLogStarted = commandLogStartLoggingIfConfigured();
        GrouperUtil.mapAddValue(GrouperProvisionerTargetDaoAdapter.this.getGrouperProvisioner().getDebugMap(), "targetRetrieveAll", 1);
        TargetDaoRetrieveAllDataResponse targetDaoRetrieveAllDataResponse = this.wrappedDao.retrieveAllData(targetDaoRetrieveAllDataRequest);
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        this.getGrouperProvisioner().getProvisioningStateGlobal().setSelectResultProcessedEntities(true);
        this.getGrouperProvisioner().getProvisioningStateGlobal().setSelectResultProcessedGroups(true);
        this.getGrouperProvisioner().getProvisioningStateGlobal().setSelectResultProcessedMemberships(true);
        
        if (targetDaoRetrieveAllDataResponse.getTargetData() != null) {
          if (logEntities(targetDaoRetrieveAllDataResponse.getTargetData().getProvisioningEntities())) {
            hasError = true;
          }
          if (logGroups(targetDaoRetrieveAllDataResponse.getTargetData().getProvisioningGroups())) {
            hasError = true;
          }
          if (logMemberships(targetDaoRetrieveAllDataResponse.getTargetData().getProvisioningMemberships())) {
            hasError = true;
          }
          
          // retrieve all the target data and put in GrouperProvisioningDataTarget
          GrouperProvisioningLists targetData = targetDaoRetrieveAllDataResponse.getTargetData();

          this.getGrouperProvisioner().retrieveGrouperProvisioningData().getTargetEntityToTargetNativeEntity().putAll(
              GrouperUtil.nonNull(targetDaoRetrieveAllDataResponse.getTargetEntityToTargetNativeEntity()));
          
          this.getGrouperProvisioner().retrieveGrouperProvisioningData().getTargetGroupToTargetNativeGroup().putAll(
              GrouperUtil.nonNull(targetDaoRetrieveAllDataResponse.getTargetGroupToTargetNativeGroup()));
          
          this.getGrouperProvisioner().retrieveGrouperProvisioningLogic().processTargetDataGroups(targetData.getProvisioningGroups(), false);
          this.getGrouperProvisioner().retrieveGrouperProvisioningLogic().processTargetDataEntities(targetData.getProvisioningEntities(), false);
          this.getGrouperProvisioner().retrieveGrouperProvisioningLogic().processTargetDataMemberships(targetData.getProvisioningMemberships(), false);
          
          // we retrieved all we could from target, so everything that came back, is select result processed
          for (ProvisioningGroup provisioningGroup :  GrouperUtil.nonNull(targetData.getProvisioningGroups())) {
            provisioningGroup.getProvisioningGroupWrapper().getProvisioningStateGroup().setSelectResultProcessed(true);
          }
          
          for (ProvisioningEntity provisioningEntity :  GrouperUtil.nonNull(targetData.getProvisioningEntities())) {
            provisioningEntity.getProvisioningEntityWrapper().getProvisioningStateEntity().setSelectResultProcessed(true);
          }

          for (ProvisioningMembership provisioningMembership :  GrouperUtil.nonNull(targetData.getProvisioningMemberships())) {
            provisioningMembership.getProvisioningMembershipWrapper().getProvisioningStateMembership().setSelectResultProcessed(true);
          }

          
        } else {
          targetDaoRetrieveAllDataResponse.setTargetData(new GrouperProvisioningLists());
        }
        
        return targetDaoRetrieveAllDataResponse;
      } catch (RuntimeException e) {
        hasError = true;
        throw e;
      } finally {
        commandLogFinallyBlock(commandLogStarted, hasError, "retrieveAllData");
      }
        
    }

    GrouperProvisioningLists targetObjects = new GrouperProvisioningLists();
    TargetDaoRetrieveAllDataResponse result = new TargetDaoRetrieveAllDataResponse(targetObjects);
    
    // GRP-7048: cache-first on the per-axis path too. When serving groups from the sync-back cache
    // this run, skip the bulk group pull -- the framework seeds groups from the cache and re-reads any
    // missing ones individually later. Without this, a config that lands on the per-axis path
    // (isSelectAllData false, so the combined path above was not taken) would pull ALL groups here AND
    // seed from the cache, duplicating them. Guarded by the from-cache decision, which itself requires
    // the DAO's canFullSyncGroupsFromSyncBack capability + a warm cache, so it is a no-op for
    // provisioners not using the feature.
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isSelectGroupsAll()
        && !this.getGrouperProvisioner().retrieveGrouperProvisioningLogic().isGroupsFromSyncBackCacheThisRun()) {

      TargetDaoRetrieveAllGroupsResponse targetDaoRetrieveAllGroupsResponse = this.retrieveAllGroups(new TargetDaoRetrieveAllGroupsRequest(true));
      GrouperDaemonUtils.stopProcessingIfJobPaused();

      List<ProvisioningGroup> targetGroups = targetDaoRetrieveAllGroupsResponse == null ? null : targetDaoRetrieveAllGroupsResponse.getTargetGroups();
      targetObjects.setProvisioningGroups(targetGroups);

      this.getGrouperProvisioner().retrieveGrouperProvisioningData().getTargetGroupToTargetNativeGroup().putAll(
          GrouperUtil.nonNull(targetDaoRetrieveAllGroupsResponse.getTargetGroupToTargetNativeGroup()));
      
      this.getGrouperProvisioner().retrieveGrouperProvisioningLogic().processTargetDataGroups(targetObjects.getProvisioningGroups(), false);
      this.getGrouperProvisioner().getProvisioningStateGlobal().setSelectResultProcessedGroups(true);
      
      // we retrieved all we could from target based on grouper target groups, so every wrapper, is select result processed
      for (ProvisioningGroup provisioningGroup :  GrouperUtil.nonNull(targetGroups)) {
        provisioningGroup.getProvisioningGroupWrapper().getProvisioningStateGroup().setSelectResultProcessed(true);
      }
    }
    
    
    
    // GRP-7048: cache-first on the per-axis path too (see the groups block above). When serving
    // entities from the sync-back cache this run, skip the bulk user pull -- the framework seeds
    // entities from the cache and re-reads any missing ones individually later -- so we do not pull
    // all users here and then also seed from cache (which would duplicate them).
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isSelectEntitiesAll()
        && !this.getGrouperProvisioner().retrieveGrouperProvisioningLogic().isEntitiesFromSyncBackCacheThisRun()) {

      TargetDaoRetrieveAllEntitiesResponse targetDaoRetrieveAllEntitiesResponse = this.retrieveAllEntities(new TargetDaoRetrieveAllEntitiesRequest(true));
      GrouperDaemonUtils.stopProcessingIfJobPaused();

      List<ProvisioningEntity> targetEntities = targetDaoRetrieveAllEntitiesResponse == null ? null : targetDaoRetrieveAllEntitiesResponse.getTargetEntities();
      targetObjects.setProvisioningEntities(targetEntities);

      this.getGrouperProvisioner().retrieveGrouperProvisioningData().getTargetEntityToTargetNativeEntity().putAll(
          GrouperUtil.nonNull(targetDaoRetrieveAllEntitiesResponse.getTargetEntityToTargetNativeEntity()));
      
      this.getGrouperProvisioner().retrieveGrouperProvisioningLogic().processTargetDataEntities(targetObjects.getProvisioningEntities(), false);
      this.getGrouperProvisioner().getProvisioningStateGlobal().setSelectResultProcessedEntities(true);
      
      // we retrieved all we could from target based on grouper target entities, so every wrapper, is select result processed
      for (ProvisioningEntity provisioningEntity :  GrouperUtil.nonNull(targetObjects.getProvisioningEntities())) {
        provisioningEntity.getProvisioningEntityWrapper().getProvisioningStateEntity().setSelectResultProcessed(true);
      }


    }
    
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() 
        == GrouperProvisioningBehaviorMembershipType.entityAttributes) {
      if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isSelectMembershipsWithEntity() && 
          this.getGrouperProvisioner().getProvisioningStateGlobal().isSelectResultProcessedEntities()) {
        this.getGrouperProvisioner().getProvisioningStateGlobal().setSelectResultProcessedMemberships(true);
      }
    }
    
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() 
        == GrouperProvisioningBehaviorMembershipType.groupAttributes) {
      if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isSelectMembershipsWithGroup() && 
          this.getGrouperProvisioner().getProvisioningStateGlobal().isSelectResultProcessedGroups()) {
        this.getGrouperProvisioner().getProvisioningStateGlobal().setSelectResultProcessedMemberships(true);
      }
    }
    
    // GRP-7048: cache-first on the per-axis path too (see the groups/entities blocks above). Skip the
    // bulk membership pull when serving memberships from the sync-back cache this run. (Group-centric
    // targets like Okta/Google retrieve memberships via the combined retrieveAllData path, which
    // already honors the skip flag; this covers the standalone retrieve-all-memberships case.)
    if (!this.getGrouperProvisioner().getProvisioningStateGlobal().isSelectResultProcessedMemberships()
        && this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isSelectMembershipsAll()
        && !this.getGrouperProvisioner().retrieveGrouperProvisioningLogic().isMembershipsFromSyncBackCacheThisRun()) {

      // if we are getting this with groups or entities then dont do it here
      if (!this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isSelectMembershipsWithEntity()
          && !this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isSelectMembershipsWithGroup()) {

        TargetDaoRetrieveAllMembershipsResponse targetDaoRetrieveAllMembershipsResponse = this.retrieveAllMemberships(new TargetDaoRetrieveAllMembershipsRequest());
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        List<ProvisioningMembership> targetMemberships = targetDaoRetrieveAllMembershipsResponse == null ? null : targetDaoRetrieveAllMembershipsResponse.getTargetMemberships();
        targetObjects.setProvisioningMemberships(targetMemberships);
  
        this.getGrouperProvisioner().retrieveGrouperProvisioningLogic().processTargetDataMemberships(targetObjects.getProvisioningMemberships(), false);
        this.getGrouperProvisioner().getProvisioningStateGlobal().setSelectResultProcessedMemberships(true);
        
        // we retrieved all we could from target based on grouper target groups or entities, so every wrapper, is select result processed
        for (ProvisioningMembership provisioningMembership :  GrouperUtil.nonNull(targetObjects.getProvisioningMemberships())) {
          provisioningMembership.getProvisioningMembershipWrapper().getProvisioningStateMembership().setSelectResultProcessed(true);
        }
  
      }
    }    
    return result;
  }


  @Override
  public TargetDaoRetrieveIncrementalDataResponse retrieveIncrementalData(
      TargetDaoRetrieveIncrementalDataRequest targetDaoRetrieveIncementalDataRequest) {
    
    TargetDaoRetrieveIncrementalDataResponse result = null;
    
    targetDaoRetrieveIncementalDataRequest.setTargetEntitiesForEntityAllMembershipSync(convertToTargetEntityIfPossible(targetDaoRetrieveIncementalDataRequest.getTargetEntitiesForEntityAllMembershipSync()));
    targetDaoRetrieveIncementalDataRequest.setTargetEntitiesForEntityOnly(convertToTargetEntityIfPossible(targetDaoRetrieveIncementalDataRequest.getTargetEntitiesForEntityOnly()));
    targetDaoRetrieveIncementalDataRequest.setTargetEntitiesForEntitySomeMembershipSync(convertToTargetEntityIfPossible(targetDaoRetrieveIncementalDataRequest.getTargetEntitiesForEntitySomeMembershipSync()));
    
    targetDaoRetrieveIncementalDataRequest.setTargetGroupsForGroupAllMembershipSync(convertToTargetGroupIfPossible(targetDaoRetrieveIncementalDataRequest.getTargetGroupsForGroupAllMembershipSync()));
    targetDaoRetrieveIncementalDataRequest.setTargetGroupsForGroupOnly(convertToTargetGroupIfPossible(targetDaoRetrieveIncementalDataRequest.getTargetGroupsForGroupOnly()));
    targetDaoRetrieveIncementalDataRequest.setTargetGroupsForGroupSomeMembershipSync(convertToTargetGroupIfPossible(targetDaoRetrieveIncementalDataRequest.getTargetGroupsForGroupSomeMembershipSync()));
    targetDaoRetrieveIncementalDataRequest.setTargetGroupsForSomeMembershipSync(convertToTargetGroupIfPossible(targetDaoRetrieveIncementalDataRequest.getTargetGroupsForSomeMembershipSync()));
    
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveIncrementalData(), false)) {
      boolean hasError = false;
      boolean commandLogStarted = false;
      try {
        commandLogStarted = commandLogStartLoggingIfConfigured();

        result = this.wrappedDao.retrieveIncrementalData(targetDaoRetrieveIncementalDataRequest);

        if (logEntities(result.getProvisioningEntities())) {
          hasError = true;
        }
        if (logGroups(result.getProvisioningGroups())) {
          hasError = true;
        }
        if (logMemberships(result.getProvisioningMemberships())) {
          hasError = true;
        }
        
        GrouperDaemonUtils.stopProcessingIfJobPaused();
      } catch (RuntimeException e) {
        hasError = true;
        throw e;
      } finally {
        commandLogFinallyBlock(commandLogStarted, hasError, "retrieveIncrementalData");
      }
        
    } else {
      result = new TargetDaoRetrieveIncrementalDataResponse();
      result.setProvisioningGroups(new ArrayList<ProvisioningGroup>());
      result.setProvisioningEntities(new ArrayList<ProvisioningEntity>());
      result.setProvisioningMemberships(new ArrayList<ProvisioningMembership>());
      boolean gotMembershipsFromGroups = false;
      boolean gotMembershipsFromEntities = false;
      
      if (this.wrappedDao.getGrouperProvisionerDaoCapabilities().isCanRetrieveMembershipsWithGroup()) {
        List<ProvisioningGroup> targetGroups = null;
        targetGroups = targetDaoRetrieveIncementalDataRequest.getTargetGroupsForGroupAllMembershipSync();
        if (GrouperUtil.length(targetGroups) > 0) {
          // if there are groups then this must be implemented
          TargetDaoRetrieveGroupsResponse targetDaoRetrieveGroupsResponse = this.retrieveGroups(
              new TargetDaoRetrieveGroupsRequest(targetGroups, true));
          List<ProvisioningGroup> targetGroupsResult = targetDaoRetrieveGroupsResponse == null ? null : targetDaoRetrieveGroupsResponse.getTargetGroups();
          result.getProvisioningGroups().addAll(GrouperUtil.nonNull(targetGroupsResult));
          gotMembershipsFromGroups = true;
        }
      }
      if (this.wrappedDao.getGrouperProvisionerDaoCapabilities().isCanRetrieveMembershipsWithEntity()) {
        List<ProvisioningEntity> targetEntities = null;
        targetEntities = targetDaoRetrieveIncementalDataRequest.getTargetEntitiesForEntityAllMembershipSync();
        if (GrouperUtil.length(targetEntities) > 0) {
          // if there are Entities then this must be implemented
          TargetDaoRetrieveEntitiesResponse targetDaoRetrieveEntitiesResponse = this.retrieveEntities(
              new TargetDaoRetrieveEntitiesRequest(targetEntities, true));
          List<ProvisioningEntity> targetEntitiesResult = targetDaoRetrieveEntitiesResponse == null ? null : targetDaoRetrieveEntitiesResponse.getTargetEntities();
          result.getProvisioningEntities().addAll(GrouperUtil.nonNull(targetEntitiesResult));
          gotMembershipsFromEntities = true;
        }
      }
          
      if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isSelectGroups()) {
        List<ProvisioningGroup> targetGroups = null;
        targetGroups = targetDaoRetrieveIncementalDataRequest.getTargetGroupsForGroupOnly();
        if (GrouperUtil.length(targetGroups) > 0) {
          targetGroups = new ArrayList<ProvisioningGroup>(targetGroups);
          
          if (!gotMembershipsFromGroups) {
            targetGroups.addAll(GrouperUtil.nonNull(targetDaoRetrieveIncementalDataRequest.getTargetGroupsForGroupAllMembershipSync()));
          }
          // if there are groups then this must be implemented
          TargetDaoRetrieveGroupsResponse targetDaoRetrieveGroupsResponse = this.retrieveGroups(
              new TargetDaoRetrieveGroupsRequest(targetGroups, false));
          List<ProvisioningGroup> targetGroupsResult = targetDaoRetrieveGroupsResponse == null ? null : targetDaoRetrieveGroupsResponse.getTargetGroups();
          result.getProvisioningGroups().addAll(GrouperUtil.nonNull(targetGroupsResult));
        }
      }
      if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isSelectEntities()) {
        List<ProvisioningEntity> targetEntities = null;
        targetEntities = targetDaoRetrieveIncementalDataRequest.getTargetEntitiesForEntityOnly();
        if (GrouperUtil.length(targetEntities) > 0) {
          targetEntities = new ArrayList<ProvisioningEntity>(targetEntities);
          
          if (!gotMembershipsFromEntities) {
            targetEntities.addAll(GrouperUtil.nonNull(targetDaoRetrieveIncementalDataRequest.getTargetEntitiesForEntityAllMembershipSync()));
          }
          // if there are Entities then this must be implemented
          TargetDaoRetrieveEntitiesResponse targetDaoRetrieveEntitiesResponse = this.retrieveEntities(
              new TargetDaoRetrieveEntitiesRequest(targetEntities, false));
          List<ProvisioningEntity> targetEntitiesResult = targetDaoRetrieveEntitiesResponse == null ? null : targetDaoRetrieveEntitiesResponse.getTargetEntities();
          result.getProvisioningEntities().addAll(GrouperUtil.nonNull(targetEntitiesResult));
        }
      }
      
      if (!gotMembershipsFromGroups && (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipsAllByGroup(), false)
                  || GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipsAllByGroups(), false))) {
        List<ProvisioningGroup> targetGroups = targetDaoRetrieveIncementalDataRequest.getTargetGroupsForGroupAllMembershipSync();

        if (GrouperUtil.length(targetGroups) > 0) {
          TargetDaoRetrieveMembershipsByGroupsResponse retrieveMembershipsByGroups = this.retrieveMembershipsByGroups(new TargetDaoRetrieveMembershipsByGroupsRequest(targetGroups));
          if (retrieveMembershipsByGroups != null && GrouperUtil.length(retrieveMembershipsByGroups.getTargetMemberships()) > 0) {
            result.getProvisioningGroups().addAll(GrouperUtil.nonNull(retrieveMembershipsByGroups.getTargetGroups()));
            result.getProvisioningMemberships().addAll(GrouperUtil.nonNull(retrieveMembershipsByGroups.getTargetMemberships()));
          }
        }

      }
      
      if (!gotMembershipsFromEntities && (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipsAllByEntity(), false)
                  || GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipsAllByEntities(), false))) {
        List<ProvisioningEntity> targetEntities = targetDaoRetrieveIncementalDataRequest.getTargetEntitiesForEntityAllMembershipSync();

        if (GrouperUtil.length(targetEntities) > 0) {
          TargetDaoRetrieveMembershipsByEntitiesResponse retrieveMembershipsByEntities = this.retrieveMembershipsByEntities(new TargetDaoRetrieveMembershipsByEntitiesRequest(targetEntities));
          if (retrieveMembershipsByEntities != null && GrouperUtil.length(retrieveMembershipsByEntities.getTargetMemberships()) > 0) {
            result.getProvisioningEntities().addAll(GrouperUtil.nonNull(retrieveMembershipsByEntities.getTargetEntities()));
            result.getProvisioningMemberships().addAll(GrouperUtil.nonNull(retrieveMembershipsByEntities.getTargetMemberships()));
          }
        }

      }
      
      if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isSelectMembershipsForMembership()) {
        
        TargetDaoRetrieveMembershipsRequest targetDaoRetrieveMembershipsRequest = new TargetDaoRetrieveMembershipsRequest();
        boolean hasData = false;
        
        if ((GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembership(), false)
            || GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMemberships(), false))
            && GrouperUtil.length(targetDaoRetrieveIncementalDataRequest.getTargetMembershipObjectsForMembershipSync()) > 0) {
          hasData = true;
          targetDaoRetrieveMembershipsRequest.setTargetMemberships(targetDaoRetrieveIncementalDataRequest.getTargetMembershipObjectsForMembershipSync());
        }
        if ((GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipOneByGroup(), false)
            || GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipOneByGroups(), false)
            || GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipsSomeByGroup(), false)
            || GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipsSomeByGroups(), false))
            && GrouperUtil.length(targetDaoRetrieveIncementalDataRequest.getTargetGroupsForGroupSomeMembershipSync()) > 0) {
          hasData = true;
          targetDaoRetrieveMembershipsRequest.setTargetGroups(targetDaoRetrieveIncementalDataRequest.getTargetGroupsForGroupSomeMembershipSync());
        }
        if ((GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipOneByEntity(), false)
            || GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipOneByEntities(), false)
            || GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipsSomeByEntity(), false)
            || GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipsSomeByEntities(), false))
            && GrouperUtil.length(targetDaoRetrieveIncementalDataRequest.getTargetGroupsForGroupSomeMembershipSync()) > 0) {
          hasData = true;
          targetDaoRetrieveMembershipsRequest.setTargetEntities(targetDaoRetrieveIncementalDataRequest.getTargetEntitiesForEntitySomeMembershipSync());
        }

        if (hasData) {
          TargetDaoRetrieveMembershipsResponse retrieveMembershipsResponse = this.retrieveMemberships(targetDaoRetrieveMembershipsRequest);
          result.getProvisioningGroups().addAll(GrouperUtil.nonNull(retrieveMembershipsResponse.getTargetGroups()));
          result.getProvisioningMemberships().addAll(GrouperUtil.nonNull(retrieveMembershipsResponse.getTargetMemberships()));
          result.getProvisioningEntities().addAll(GrouperUtil.nonNull(retrieveMembershipsResponse.getTargetEntities()));
        }

      }

    }
    
    return result;

  }

  private List<ProvisioningEntity> convertToTargetEntityIfPossible(
      List<ProvisioningEntity> targetEntitiesForEntityAllMembershipSync) {
    
    List<ProvisioningEntity> result = new ArrayList<>();
    
    for (ProvisioningEntity provisioningEntity: GrouperUtil.nonNull(targetEntitiesForEntityAllMembershipSync)) {
      if (provisioningEntity.getProvisioningEntityWrapper() != null && provisioningEntity.getProvisioningEntityWrapper().getTargetProvisioningEntity() != null) {
        if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() == GrouperProvisioningBehaviorMembershipType.entityAttributes) {
          // clone target entity 
          // add in all the membership attributes
          ProvisioningEntity targetEntityClone = provisioningEntity.getProvisioningEntityWrapper().getTargetProvisioningEntity().cloneWithoutMemberships();
          String membershipAttributeName = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getAttributeNameForMemberships();
          Set<?> attributesForMemberships = provisioningEntity.retrieveAttributeValueSetForMemberships();
          if (GrouperUtil.length(attributesForMemberships) > 0) {            
            targetEntityClone.assignAttributeValue(membershipAttributeName, attributesForMemberships);
          }
          result.add(targetEntityClone);
        } else {
          result.add(provisioningEntity.getProvisioningEntityWrapper().getTargetProvisioningEntity());
        }
      } else {
        result.add(provisioningEntity);
      }
    }
    
    return result;
  }

  private List<ProvisioningGroup> convertToTargetGroupIfPossible(
      List<ProvisioningGroup> targetGroupsForGroupAllMembershipSync) {
    
    List<ProvisioningGroup> result = new ArrayList<>();
    
    for (ProvisioningGroup provisioningGroup: GrouperUtil.nonNull(targetGroupsForGroupAllMembershipSync)) {
      if (provisioningGroup.getProvisioningGroupWrapper() != null && provisioningGroup.getProvisioningGroupWrapper().getTargetProvisioningGroup() != null) {
        if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() == GrouperProvisioningBehaviorMembershipType.groupAttributes) {
          // clone target group 
          // add in all the membership attributes if it's group attributes 
          ProvisioningGroup targetGroupClone = provisioningGroup.getProvisioningGroupWrapper().getTargetProvisioningGroup().cloneWithoutMemberships();
          String membershipAttributeName = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getAttributeNameForMemberships();
          Set<?> attributesForMemberships = provisioningGroup.retrieveAttributeValueSetForMemberships();
          if (GrouperUtil.length(attributesForMemberships) > 0) {            
            targetGroupClone.assignAttributeValue(membershipAttributeName, attributesForMemberships);
          }
          result.add(targetGroupClone);
        } else {
          result.add(provisioningGroup.getProvisioningGroupWrapper().getTargetProvisioningGroup());
        }
        
      } else {
        result.add(provisioningGroup);
      }
    }
    
    return result;
  }

  public TargetDaoRetrieveGroupsResponse retrieveGroupsHelper(
      TargetDaoRetrieveGroupsRequest targetDaoRetrieveGroupsRequest) {
    
    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();
      
      if (GrouperUtil.length(this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getGroupSearchAttributes()) == 0) {
        TargetDaoRetrieveGroupsResponse targetDaoRetrieveGroupsResponse = this.wrappedDao.retrieveGroups(targetDaoRetrieveGroupsRequest);
        hasError = logGroups(targetDaoRetrieveGroupsResponse.getTargetGroups());
        return targetDaoRetrieveGroupsResponse;
      }
      
      TargetDaoRetrieveGroupsResponse overallResponse = new TargetDaoRetrieveGroupsResponse();
      
      List<ProvisioningGroup> targetGroupsFound = new ArrayList<ProvisioningGroup>();
      
      Set<ProvisioningGroup> groupsRemainingToFind = new HashSet<ProvisioningGroup>(targetDaoRetrieveGroupsRequest.getTargetGroups());

      // cycle through search attributes and past values
      int retrieveGroupsFromCache = 0;
      int retrieveGroupsFromAlternateSearchAttr = 0;
      int retrieveGroupsAmbiguousSearchValue = 0;
      boolean first = true;
      
      // GRP-7664: target groups that active grouper groups found, so a grouper group which is being deleted is not linked to them
      Set<MultiKey> targetKeysOfActive = new HashSet<MultiKey>();

      // active grouper groups first, then the ones being deleted (like the matching id index does), since something
      // deleted and recreated has the same search value.  For each: current value or historical values
      OUTER: for (boolean[] deletedAndCurrentValue : new boolean[][] {{false, true}, {false, false}, {true, true}, {true, false}}) {
        boolean deleted = deletedAndCurrentValue[0];
        boolean currentValue = deletedAndCurrentValue[1];
        if (currentValue) {
          first = true;
        }
      
        for (GrouperProvisioningConfigurationAttribute searchAttribute : this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getGroupSearchAttributes()) {
          String searchAttributeName = searchAttribute.getName();

          Set<Object> searchAttributeValues = new HashSet<Object>();
          // more than one grouper group can have the same search value, keep all of them so that is not hidden
          Map<String, List<ProvisioningGroup>> searchValueToSearchGrouperTargetGroups = new HashMap<String, List<ProvisioningGroup>>();
          Set<ProvisioningGroup> grouperTargetGroupsToSearch = new LinkedHashSet<ProvisioningGroup>();
          for (ProvisioningGroup grouperTargetGroup : groupsRemainingToFind) {
            
            if (deleted != isDeleteGroup(grouperTargetGroup)) {
              continue;
            }
            
            for (ProvisioningUpdatableAttributeAndValue provisioningUpdatableAttributeAndValue : GrouperUtil.nonNull(grouperTargetGroup.getSearchIdAttributeNameToValues())) {

              if (currentValue != provisioningUpdatableAttributeAndValue.getCurrentValue().booleanValue()) {
                continue;
              }
              if (!StringUtils.equals(searchAttributeName, provisioningUpdatableAttributeAndValue.getAttributeName())) {
                continue;
              }

              List<ProvisioningGroup> grouperTargetGroupsForValue = searchValueToSearchGrouperTargetGroups.get(provisioningUpdatableAttributeAndValue.getCompareValue());
              if (grouperTargetGroupsForValue == null) {
                grouperTargetGroupsForValue = new ArrayList<ProvisioningGroup>();
                searchValueToSearchGrouperTargetGroups.put(provisioningUpdatableAttributeAndValue.getCompareValue(), grouperTargetGroupsForValue);
              }
              if (!grouperTargetGroupsForValue.contains(grouperTargetGroup)) {
                grouperTargetGroupsForValue.add(grouperTargetGroup);
              }
              grouperTargetGroupsToSearch.add(grouperTargetGroup);

              searchAttributeValues.add(provisioningUpdatableAttributeAndValue.getAttributeValue());
            }              
          }
          if (searchValueToSearchGrouperTargetGroups.size() > 0) {
            // search based on those
            TargetDaoRetrieveGroupsRequest targetDaoRetrieveGroupsRequestNew = new TargetDaoRetrieveGroupsRequest();
            targetDaoRetrieveGroupsRequestNew.setIncludeAllMembershipsIfApplicable(targetDaoRetrieveGroupsRequest.isIncludeAllMembershipsIfApplicable());
            targetDaoRetrieveGroupsRequestNew.setTargetGroups(new ArrayList<ProvisioningGroup>(grouperTargetGroupsToSearch));
            targetDaoRetrieveGroupsRequestNew.setSearchAttribute(searchAttributeName);
            targetDaoRetrieveGroupsRequestNew.setSearchAttributeValues(searchAttributeValues);
            
            TargetDaoRetrieveGroupsResponse targetDaoRetrieveGroupsResponse = this.wrappedDao.retrieveGroups(targetDaoRetrieveGroupsRequestNew);
            hasError = logGroups(targetDaoRetrieveGroupsResponse.getTargetGroups()) || hasError;
            
            // GRP-7664: group the retrieved groups by search value first.  If a value matches more than one target group,
            // or more than one grouper group, do not link an arbitrary one (a full sync gives a MAT error for that, and
            // the incremental would clear the error and provision the wrong object).  Give the grouper groups a MAT error
            // and leave the ambiguous target groups out of the result so nothing is inserted, updated, or deleted
            Map<String, List<ProvisioningGroup>> searchValueToRetrievedTargetGroups = new LinkedHashMap<String, List<ProvisioningGroup>>();
            for (ProvisioningGroup retrievedTargetGroup : GrouperUtil.nonNull(targetDaoRetrieveGroupsResponse.getTargetGroups())) {
              Object targetGroupValue = retrievedTargetGroup.retrieveAttributeValue(searchAttributeName);
              if (GrouperUtil.isBlank(targetGroupValue)) {
                targetGroupsFound.add(retrievedTargetGroup);
                continue;
              }
              String targetGroupValueString = this.getGrouperProvisioner().retrieveGrouperProvisioningCompare().attributeValueForCompareGroup(
                  searchAttributeName, targetGroupValue);
              List<ProvisioningGroup> retrievedTargetGroupsForValue = searchValueToRetrievedTargetGroups.get(targetGroupValueString);
              if (retrievedTargetGroupsForValue == null) {
                retrievedTargetGroupsForValue = new ArrayList<ProvisioningGroup>();
                searchValueToRetrievedTargetGroups.put(targetGroupValueString, retrievedTargetGroupsForValue);
              }
              retrievedTargetGroupsForValue.add(retrievedTargetGroup);
            }

            // pluck each one out from the remaining groups to find
            for (String targetGroupValueString : searchValueToRetrievedTargetGroups.keySet()) {
              List<ProvisioningGroup> retrievedTargetGroupsForValue = searchValueToRetrievedTargetGroups.get(targetGroupValueString);
              List<ProvisioningGroup> grouperTargetGroupsForValue = searchValueToSearchGrouperTargetGroups.get(targetGroupValueString);
              if (GrouperUtil.length(grouperTargetGroupsForValue) == 0) {
                targetGroupsFound.addAll(retrievedTargetGroupsForValue);
                continue;
              }
              if (deleted) {
                // an active grouper group has this target group (or conflicts on it), so the one being deleted cannot have it.
                // Keep looking for the one being deleted, its own target group might be found by another attribute
                Iterator<ProvisioningGroup> iterator = retrievedTargetGroupsForValue.iterator();
                while (iterator.hasNext()) {
                  if (!Collections.disjoint(targetKeysOfActive, targetKeysGroup(iterator.next(), searchAttributeName, targetGroupValueString))) {
                    iterator.remove();
                  }
                }
                if (retrievedTargetGroupsForValue.size() == 0) {
                  continue;
                }
              } else {
                for (ProvisioningGroup retrievedTargetGroup : retrievedTargetGroupsForValue) {
                  targetKeysOfActive.addAll(targetKeysGroup(retrievedTargetGroup, searchAttributeName, targetGroupValueString));
                }
              }
              groupsRemainingToFind.removeAll(grouperTargetGroupsForValue);

              if (retrievedTargetGroupsForValue.size() > 1 || grouperTargetGroupsForValue.size() > 1) {
                String errorMessage = "Search attribute " + searchAttributeName + " value '" + targetGroupValueString + "' matches "
                    + retrievedTargetGroupsForValue.size() + " target groups and " + grouperTargetGroupsForValue.size() + " grouper groups, not linking";
                boolean assignedError = false;
                for (ProvisioningGroup grouperTargetGroup : grouperTargetGroupsForValue) {
                  if (assignGroupMatchError(grouperTargetGroup, errorMessage)) {
                    assignedError = true;
                  }
                }
                // without a wrapper there is nothing to protect, return the data like before
                if (!assignedError) {
                  targetGroupsFound.addAll(retrievedTargetGroupsForValue);
                }
                retrieveGroupsAmbiguousSearchValue++;
                continue;
              }

              ProvisioningGroup retrievedTargetGroup = retrievedTargetGroupsForValue.get(0);
              ProvisioningGroup grouperTargetGroup = grouperTargetGroupsForValue.get(0);
              targetGroupsFound.add(retrievedTargetGroup);
              if (!currentValue) {
                retrieveGroupsFromCache++;
              } else if (!first) {
                retrieveGroupsFromAlternateSearchAttr++;
              }
              ProvisioningGroupWrapper provisioningGroupWrapper = grouperTargetGroup.getProvisioningGroupWrapper();
              if (provisioningGroupWrapper != null) {
                // if its not null, we should not mess up the object model...
                if (provisioningGroupWrapper.getTargetProvisioningGroup() == null) {
                  provisioningGroupWrapper.setTargetProvisioningGroup(retrievedTargetGroup);
                  retrievedTargetGroup.setProvisioningGroupWrapper(provisioningGroupWrapper);
                  if (targetDaoRetrieveGroupsResponse.getTargetGroupToTargetNativeGroup() != null) {
                    provisioningGroupWrapper.setTargetNativeGroup(targetDaoRetrieveGroupsResponse.getTargetGroupToTargetNativeGroup().get(retrievedTargetGroup));
                  }
                }
              }
            }
          }
          if (groupsRemainingToFind.size() == 0) {
            break OUTER;
          }
        }
        first = false;
      }
      
      if (retrieveGroupsFromAlternateSearchAttr > 0) {
        Integer oldCount = GrouperUtil.defaultIfNull((Integer)this.getGrouperProvisioner().getDebugMap().get("retrieveGroupsFromAlternateSearchAttr"), 0);
        this.getGrouperProvisioner().getDebugMap().put("retrieveGroupsFromAlternateSearchAttr", oldCount + retrieveGroupsFromAlternateSearchAttr);
      }
      if (retrieveGroupsFromCache > 0) {
        Integer oldCount = GrouperUtil.defaultIfNull((Integer)this.getGrouperProvisioner().getDebugMap().get("retrieveGroupsFromCache"), 0);
        this.getGrouperProvisioner().getDebugMap().put("retrieveGroupsFromCache", oldCount + retrieveGroupsFromCache);
      }
      if (retrieveGroupsAmbiguousSearchValue > 0) {
        Integer oldCount = GrouperUtil.defaultIfNull((Integer)this.getGrouperProvisioner().getDebugMap().get("retrieveGroupsAmbiguousSearchValue"), 0);
        this.getGrouperProvisioner().getDebugMap().put("retrieveGroupsAmbiguousSearchValue", oldCount + retrieveGroupsAmbiguousSearchValue);
      }
      overallResponse.setTargetGroups(targetGroupsFound);
      return overallResponse;
    } catch (RuntimeException e) {
      hasError = true;
      throw e;
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "retrieveGroups");
    }
  }


  @Override
  public TargetDaoRetrieveGroupsResponse retrieveGroups(
      TargetDaoRetrieveGroupsRequest targetDaoRetrieveGroupsRequest) {
    
    List<ProvisioningGroup> targetGroups = new ArrayList<ProvisioningGroup>(GrouperUtil.nonNull(targetDaoRetrieveGroupsRequest.getTargetGroups()));
    TargetDaoRetrieveGroupsResponse targetDaoRetrieveGroupsResponse = new TargetDaoRetrieveGroupsResponse();
    
    if (GrouperUtil.length(targetGroups) == 0) {
      return targetDaoRetrieveGroupsResponse;
    }
    List<GrouperCallable<Void>> grouperCallables = new ArrayList<GrouperCallable<Void>>();
    
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveGroups(), false)) {
      
      int batchSize = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getProvisionerBatchingRetrieveGroups();
      int numberOfBatches = GrouperUtil.batchNumberOfBatches(targetGroups, batchSize, true);

      final TargetProgressLabel progressLabel = new TargetProgressLabel("retrieving groups", GrouperUtil.length(targetGroups));

      for (int i=0;i<numberOfBatches;i++) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        final List<ProvisioningGroup> batchTargetGroups = GrouperUtil.batchList(targetGroups, batchSize, i);
        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("retrieveGroups_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

          @Override
          public Void callLogic() {
            TargetDaoRetrieveGroupsRequest targetDaoRetrieveGroupsRequestLocal = new TargetDaoRetrieveGroupsRequest();
            targetDaoRetrieveGroupsRequestLocal.setIncludeAllMembershipsIfApplicable(targetDaoRetrieveGroupsRequest.isIncludeAllMembershipsIfApplicable());
            targetDaoRetrieveGroupsRequestLocal.setTargetGroups(batchTargetGroups);
            TargetDaoRetrieveGroupsResponse targetDaoRetrieveGroupsResponseLocal = retrieveGroupsHelper(targetDaoRetrieveGroupsRequestLocal);
            synchronized(targetDaoRetrieveGroupsResponse) {
              if (targetDaoRetrieveGroupsResponse.getTargetGroups() == null) {
                targetDaoRetrieveGroupsResponse.setTargetGroups(new ArrayList<ProvisioningGroup>());
              }
              if (targetDaoRetrieveGroupsResponse.getTargetGroupToTargetNativeGroup() == null) {
                targetDaoRetrieveGroupsResponse.setTargetGroupToTargetNativeGroup(new HashMap<ProvisioningGroup,Object>());
              }
              targetDaoRetrieveGroupsResponse.getTargetGroups().addAll(GrouperUtil.nonNull(targetDaoRetrieveGroupsResponseLocal.getTargetGroups()));
              targetDaoRetrieveGroupsResponse.getTargetGroupToTargetNativeGroup().putAll(GrouperUtil.nonNull(targetDaoRetrieveGroupsResponseLocal.getTargetGroupToTargetNativeGroup()));
            }
            progressLabel.batchCompleted(GrouperUtil.length(batchTargetGroups));
            return null;
          }
        };
        grouperCallables.add(grouperCallable);

      }
    } else if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveGroup(), false)) {

      for (ProvisioningGroup targetGroup : targetGroups) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("retrieveGroup_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {
  
          @Override
          public Void callLogic() {
            
            TargetDaoRetrieveGroupRequest targetDaoRetrieveGroupRequestLocal = new TargetDaoRetrieveGroupRequest();
            targetDaoRetrieveGroupRequestLocal.setIncludeAllMembershipsIfApplicable(targetDaoRetrieveGroupsRequest.isIncludeAllMembershipsIfApplicable());
            targetDaoRetrieveGroupRequestLocal.setTargetGroup(targetGroup);
            TargetDaoRetrieveGroupResponse targetDaoRetrieveGroupResponseLocal = retrieveGroupHelper(targetDaoRetrieveGroupRequestLocal);
            synchronized(targetDaoRetrieveGroupsResponse) {
              if (targetDaoRetrieveGroupsResponse.getTargetGroups() == null) {
                targetDaoRetrieveGroupsResponse.setTargetGroups(new ArrayList<ProvisioningGroup>());
              }
              if (targetDaoRetrieveGroupsResponse.getTargetGroupToTargetNativeGroup() == null) {
                targetDaoRetrieveGroupsResponse.setTargetGroupToTargetNativeGroup(new HashMap<ProvisioningGroup,Object>());
              }
              if (targetDaoRetrieveGroupResponseLocal.getTargetGroup() != null) {
                targetDaoRetrieveGroupsResponse.getTargetGroups().add(targetDaoRetrieveGroupResponseLocal.getTargetGroup());
                if (targetDaoRetrieveGroupResponseLocal.getTargetNativeGroup() != null) {
                  targetDaoRetrieveGroupsResponse.getTargetGroupToTargetNativeGroup().put(targetDaoRetrieveGroupResponseLocal.getTargetGroup(), targetDaoRetrieveGroupResponseLocal.getTargetNativeGroup());
                }
              }
            }
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveAllGroups(), false)) {

      // Fallback for DAOs that can neither read a single group nor a batch of groups, but CAN
      // retrieve all groups in one call (e.g. Adobe: there is no by-id group endpoint -- the only
      // group read returns the whole org, and it never carries memberships). Rather than have the
      // DAO fake a single-group read, it declares canRetrieveGroup=false / canRetrieveGroups=false
      // / canRetrieveAllGroups=true, and the framework retrieves every group (without memberships)
      // and matches the requested ones out of the full list. Done synchronously (one bulk call),
      // so no grouperCallables are queued for this branch.
      retrieveGroupsFromRetrieveAllGroups(targetGroups, targetDaoRetrieveGroupsResponse);

    } else {

      throw new RuntimeException("Dao cannot retrieve group or groups");
    }

    GrouperUtil.executorServiceSubmit(this.getGrouperProvisioner().retrieveExecutorService(), grouperCallables);
    
    Set<ProvisioningGroupWrapper> provisioningGroupWrappersSuccessfullyRetrieved = new HashSet<ProvisioningGroupWrapper>();
    for (ProvisioningGroup targetGroup : GrouperUtil.nonNull(targetDaoRetrieveGroupsResponse.getTargetGroups())) { 
      if (targetGroup.getProvisioningGroupWrapper() != null) {
        provisioningGroupWrappersSuccessfullyRetrieved.add(targetGroup.getProvisioningGroupWrapper());
      }
    }
    
    for (ProvisioningGroup provisioningGroup : targetDaoRetrieveGroupsRequest.getTargetGroups()) {
      if (provisioningGroup.getProvisioningGroupWrapper() != null) {        
        provisioningGroup.getProvisioningGroupWrapper().getProvisioningStateGroup().setSelectResultProcessed(true);
      }
    }

    // update the cache
    this.getGrouperProvisioner().retrieveGrouperProvisioningLinkLogic().updateGroupLink(provisioningGroupWrappersSuccessfullyRetrieved, false);

    return targetDaoRetrieveGroupsResponse;

  }

  /**
   * Satisfy a scoped {@link #retrieveGroups} request for a DAO that can only retrieve ALL groups
   * (no single- or batch-group read): retrieve every group once (without memberships) and match
   * the requested groups out of the full result by their search-id attribute value(s). Each match
   * has its {@link ProvisioningGroupWrapper} linked exactly as the single-group path does
   * (see {@link #retrieveGroupHelper}), so downstream link/select-result processing is identical
   * whether the groups came from a single read or from this fallback.
   *
   * @param targetGroups requested grouper target groups (carry search ids and wrappers)
   * @param targetDaoRetrieveGroupsResponse response to populate with matched groups + native map
   */
  private void retrieveGroupsFromRetrieveAllGroups(
      List<ProvisioningGroup> targetGroups,
      TargetDaoRetrieveGroupsResponse targetDaoRetrieveGroupsResponse) {

    if (targetDaoRetrieveGroupsResponse.getTargetGroups() == null) {
      targetDaoRetrieveGroupsResponse.setTargetGroups(new ArrayList<ProvisioningGroup>());
    }
    if (targetDaoRetrieveGroupsResponse.getTargetGroupToTargetNativeGroup() == null) {
      targetDaoRetrieveGroupsResponse.setTargetGroupToTargetNativeGroup(new HashMap<ProvisioningGroup, Object>());
    }

    // one bulk read of every group in the target; this fallback only applies to DAOs whose group
    // read never carries memberships, so request without memberships
    TargetDaoRetrieveAllGroupsResponse targetDaoRetrieveAllGroupsResponse =
        this.retrieveAllGroups(new TargetDaoRetrieveAllGroupsRequest(false));
    List<ProvisioningGroup> allTargetGroups = targetDaoRetrieveAllGroupsResponse == null
        ? null : targetDaoRetrieveAllGroupsResponse.getTargetGroups();
    if (GrouperUtil.length(allTargetGroups) == 0) {
      return;
    }
    Map<ProvisioningGroup, Object> allTargetGroupToNativeGroup =
        targetDaoRetrieveAllGroupsResponse.getTargetGroupToTargetNativeGroup();

    for (ProvisioningGroup requestedTargetGroup : GrouperUtil.nonNull(targetGroups)) {

      ProvisioningGroup matchedTargetGroup = null;

      // match on any of the requested group's search-id attribute values (id, name, etc.)
      MATCH:
      for (ProvisioningUpdatableAttributeAndValue searchIdAttributeAndValue
          : GrouperUtil.nonNull(requestedTargetGroup.getSearchIdAttributeNameToValues())) {
        String searchAttributeName = searchIdAttributeAndValue.getAttributeName();
        String searchAttributeValue = GrouperUtil.stringValue(searchIdAttributeAndValue.getAttributeValue());
        if (searchAttributeValue == null) {
          continue;
        }
        for (ProvisioningGroup candidateTargetGroup : allTargetGroups) {
          if (StringUtils.equals(searchAttributeValue,
              retrieveTargetGroupSearchValue(candidateTargetGroup, searchAttributeName))) {
            matchedTargetGroup = candidateTargetGroup;
            break MATCH;
          }
        }
      }

      if (matchedTargetGroup == null) {
        continue;
      }

      Object matchedTargetNativeGroup = allTargetGroupToNativeGroup == null
          ? null : allTargetGroupToNativeGroup.get(matchedTargetGroup);

      // link the wrapper exactly like the single-group path (retrieveGroupHelper); never clobber
      // an existing link
      ProvisioningGroupWrapper provisioningGroupWrapper = requestedTargetGroup.getProvisioningGroupWrapper();
      if (provisioningGroupWrapper != null && provisioningGroupWrapper.getTargetProvisioningGroup() == null) {
        provisioningGroupWrapper.setTargetProvisioningGroup(matchedTargetGroup);
        matchedTargetGroup.setProvisioningGroupWrapper(provisioningGroupWrapper);
        provisioningGroupWrapper.setTargetNativeGroup(matchedTargetNativeGroup);
      }

      targetDaoRetrieveGroupsResponse.getTargetGroups().add(matchedTargetGroup);
      if (matchedTargetNativeGroup != null) {
        targetDaoRetrieveGroupsResponse.getTargetGroupToTargetNativeGroup().put(matchedTargetGroup, matchedTargetNativeGroup);
      }
    }
  }

  /**
   * Read a target group's value for a named search attribute, used to match requested groups
   * against the full list in {@link #retrieveGroupsFromRetrieveAllGroups}: {@code "id"} maps to
   * the target id, {@code "name"} to the group name, anything else to the group's translated
   * attribute value.
   *
   * @param provisioningGroup candidate target group from retrieveAllGroups
   * @param searchAttributeName the search attribute being matched on
   * @return the candidate's value for that attribute, or null
   */
  private static String retrieveTargetGroupSearchValue(ProvisioningGroup provisioningGroup, String searchAttributeName) {
    if (provisioningGroup == null || searchAttributeName == null) {
      return null;
    }
    if (StringUtils.equals("id", searchAttributeName)) {
      return provisioningGroup.getId();
    }
    if (StringUtils.equals("name", searchAttributeName)) {
      return provisioningGroup.getName();
    }
    return provisioningGroup.retrieveAttributeValueString(searchAttributeName);
  }


  public TargetDaoRetrieveMembershipsByGroupsResponse retrieveMembershipsByGroupsHelper(
      TargetDaoRetrieveMembershipsByGroupsRequest targetDaoRetrieveMembershipsByGroupsRequest) {
    
    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();

      TargetDaoRetrieveMembershipsByGroupsResponse overallResponse = new TargetDaoRetrieveMembershipsByGroupsResponse();

      if (GrouperUtil.length(this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getGroupSearchAttributes()) == 0) {
        TargetDaoRetrieveMembershipsByGroupsResponse targetDaoRetrieveMembershipsByGroupsResponse = this.wrappedDao.retrieveMembershipsByGroups(targetDaoRetrieveMembershipsByGroupsRequest);
        hasError = logMemberships(targetDaoRetrieveMembershipsByGroupsResponse.getTargetMemberships());
        return overallResponse;
      }
              
      List<ProvisioningGroup> targetGroupsFound = new ArrayList<ProvisioningGroup>();
      
      Set<ProvisioningGroup> groupsRemainingToFind = new HashSet<ProvisioningGroup>(targetDaoRetrieveMembershipsByGroupsRequest.getTargetGroups());

      // cycle through search attributes and past values
      int retrieveGroupsFromCache = 0;
      int retrieveGroupsFromAlternateSearchAttr = 0;
      boolean first = true;
      // current value or historical values
      OUTER: for (boolean currentValue : new boolean[] {true, false}) {
        for (GrouperProvisioningConfigurationAttribute searchAttribute : this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getGroupSearchAttributes()) {
          String searchAttributeName = searchAttribute.getName();

          Set<Object> searchAttributeValues = new HashSet<Object>();
          Map<Object, ProvisioningGroup> searchValueToSearchGrouperTargetGroup = new HashMap<Object, ProvisioningGroup>();
          for (ProvisioningGroup grouperTargetGroup : groupsRemainingToFind) {
            for (ProvisioningUpdatableAttributeAndValue provisioningUpdatableAttributeAndValue : GrouperUtil.nonNull(grouperTargetGroup.getSearchIdAttributeNameToValues())) {

              if (currentValue != provisioningUpdatableAttributeAndValue.getCurrentValue().booleanValue()) {
                continue;
              }
              if (!StringUtils.equals(searchAttributeName, provisioningUpdatableAttributeAndValue.getAttributeName())) {
                continue;
              }

              searchValueToSearchGrouperTargetGroup.put(provisioningUpdatableAttributeAndValue.getCompareValue(), grouperTargetGroup);
              searchAttributeValues.add(provisioningUpdatableAttributeAndValue.getAttributeValue());
            }              
            
          }
          if (searchValueToSearchGrouperTargetGroup.size() > 0) {
            // search based on those
            TargetDaoRetrieveMembershipsByGroupsRequest targetDaoRetrieveMembershipsByGroupsRequestNew = new TargetDaoRetrieveMembershipsByGroupsRequest();
            targetDaoRetrieveMembershipsByGroupsRequestNew.setTargetGroups(new ArrayList<ProvisioningGroup>(searchValueToSearchGrouperTargetGroup.values()));
            targetDaoRetrieveMembershipsByGroupsRequestNew.setSearchAttribute(searchAttributeName);
            targetDaoRetrieveMembershipsByGroupsRequestNew.setSearchAttributeValues(searchAttributeValues);
            
            TargetDaoRetrieveMembershipsByGroupsResponse targetDaoRetrieveMembershipsByGroupsResponse = this.wrappedDao.retrieveMembershipsByGroups(targetDaoRetrieveMembershipsByGroupsRequestNew);
            hasError = logMemberships(targetDaoRetrieveMembershipsByGroupsResponse.getTargetMemberships()) || hasError;

            // we cant keep track of what groups were retrieved if not doing group memberships
            if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() != GrouperProvisioningBehaviorMembershipType.groupAttributes) {
              return targetDaoRetrieveMembershipsByGroupsResponse;
            }

            // add these to the overall result
            for (Object membershipObject : GrouperUtil.nonNull(targetDaoRetrieveMembershipsByGroupsResponse.getTargetMemberships())) {
              ProvisioningGroup retrievedTargetGroup = (ProvisioningGroup)membershipObject;
              targetGroupsFound.add(retrievedTargetGroup);

              // pluck each one out from the remaining groups to find
              Object targetGroupValue = retrievedTargetGroup.retrieveAttributeValue(searchAttributeName);
              if(!GrouperUtil.isBlank(targetGroupValue)) {

                String targetGroupValueString = this.getGrouperProvisioner().retrieveGrouperProvisioningCompare().attributeValueForCompareGroup(
                    searchAttributeName, targetGroupValue);
                
                ProvisioningGroup grouperTargetGroup = searchValueToSearchGrouperTargetGroup.get(targetGroupValueString);
                if (grouperTargetGroup != null) {
                  if (!currentValue) {
                    retrieveGroupsFromCache++;
                  } else if (!first) {
                    retrieveGroupsFromAlternateSearchAttr++;
                  }
                  groupsRemainingToFind.remove(grouperTargetGroup);
                  ProvisioningGroupWrapper provisioningGroupWrapper = grouperTargetGroup.getProvisioningGroupWrapper();
                  if (provisioningGroupWrapper != null) {
                    // if its not null, we should not mess up the object model...
                    if (provisioningGroupWrapper.getTargetProvisioningGroup() == null) {
                      provisioningGroupWrapper.setTargetProvisioningGroup(retrievedTargetGroup);
                      retrievedTargetGroup.setProvisioningGroupWrapper(provisioningGroupWrapper);
                      if (targetDaoRetrieveMembershipsByGroupsResponse.getTargetGroupToTargetNativeGroup() != null) {
                        provisioningGroupWrapper.setTargetNativeGroup(targetDaoRetrieveMembershipsByGroupsResponse.getTargetGroupToTargetNativeGroup().get(retrievedTargetGroup));
                      }
                    }
                  }

                }
              }
            }
          }
          if (groupsRemainingToFind.size() == 0) {
            break OUTER;
          }
        }
        first = false;
      }
      
      if (retrieveGroupsFromAlternateSearchAttr > 0) {
        Integer oldCount = GrouperUtil.defaultIfNull((Integer)this.getGrouperProvisioner().getDebugMap().get("retrieveGroupsFromAlternateSearchAttr"), 0);
        this.getGrouperProvisioner().getDebugMap().put("retrieveGroupsFromAlternateSearchAttr", oldCount + retrieveGroupsFromAlternateSearchAttr);
      }
      if (retrieveGroupsFromCache > 0) {
        Integer oldCount = GrouperUtil.defaultIfNull((Integer)this.getGrouperProvisioner().getDebugMap().get("retrieveGroupsFromCache"), 0);
        this.getGrouperProvisioner().getDebugMap().put("retrieveGroupsFromCache", oldCount + retrieveGroupsFromCache);
      }
      overallResponse.setTargetGroups(targetGroupsFound);
      return overallResponse;
      
    } catch (RuntimeException e) {
      hasError = true;
      throw e;
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "retrieveMembershipsByGroups");
    }
  }


  @Override
  public TargetDaoRetrieveMembershipsByGroupsResponse retrieveMembershipsByGroups(
      TargetDaoRetrieveMembershipsByGroupsRequest targetDaoRetrieveMembershipsByGroupsRequest) {
    
    List<ProvisioningGroup> targetGroups = new ArrayList<ProvisioningGroup>(GrouperUtil.nonNull(targetDaoRetrieveMembershipsByGroupsRequest.getTargetGroups()));
    TargetDaoRetrieveMembershipsByGroupsResponse targetDaoRetrieveMembershipsByGroupsResponse = new TargetDaoRetrieveMembershipsByGroupsResponse();
    
    if (GrouperUtil.length(targetGroups) == 0) {
      return targetDaoRetrieveMembershipsByGroupsResponse;
    }
    List<GrouperCallable<Void>> grouperCallables = new ArrayList<GrouperCallable<Void>>();
    
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipsAllByGroups(), false)) {
      
      int batchSize = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getProvisionerBatchingRetrieveGroups();
      int numberOfBatches = GrouperUtil.batchNumberOfBatches(targetGroups, batchSize, true);

      final TargetProgressLabel progressLabel = new TargetProgressLabel("retrieving memberships by group", GrouperUtil.length(targetGroups));

      for (int i=0;i<numberOfBatches;i++) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        final List<ProvisioningGroup> batchTargetGroups = GrouperUtil.batchList(targetGroups, batchSize, i);
        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("retrieveGroups_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

          @Override
          public Void callLogic() {
            TargetDaoRetrieveMembershipsByGroupsRequest targetDaoRetrieveMembershipsByGroupsRequestLocal = new TargetDaoRetrieveMembershipsByGroupsRequest();
            targetDaoRetrieveMembershipsByGroupsRequestLocal.setTargetGroups(batchTargetGroups);
            TargetDaoRetrieveMembershipsByGroupsResponse targetDaoRetrieveGroupsResponseLocal = retrieveMembershipsByGroupsHelper(targetDaoRetrieveMembershipsByGroupsRequestLocal);
            synchronized(targetDaoRetrieveMembershipsByGroupsResponse) {
              if (targetDaoRetrieveMembershipsByGroupsResponse.getTargetMemberships() == null) {
                targetDaoRetrieveMembershipsByGroupsResponse.setTargetMemberships(new ArrayList<ProvisioningMembership>());
              }
              if (targetDaoRetrieveMembershipsByGroupsResponse.getTargetGroupToTargetNativeGroup() == null) {
                targetDaoRetrieveMembershipsByGroupsResponse.setTargetGroupToTargetNativeGroup(new HashMap<ProvisioningGroup,Object>());
              }
              targetDaoRetrieveMembershipsByGroupsResponse.getTargetMemberships().addAll(GrouperUtil.nonNull(targetDaoRetrieveGroupsResponseLocal.getTargetMemberships()));
              targetDaoRetrieveMembershipsByGroupsResponse.getTargetGroupToTargetNativeGroup().putAll(GrouperUtil.nonNull(targetDaoRetrieveGroupsResponseLocal.getTargetGroupToTargetNativeGroup()));
            }
            progressLabel.batchCompleted(GrouperUtil.length(batchTargetGroups));
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipsAllByGroup(), false)) {

      for (ProvisioningGroup targetGroup : targetGroups) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("retrieveGroup_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {
  
          @Override
          public Void callLogic() {
            
            TargetDaoRetrieveMembershipsByGroupRequest targetDaoRetrieveMembershipsByGroupRequestLocal = new TargetDaoRetrieveMembershipsByGroupRequest();
            targetDaoRetrieveMembershipsByGroupRequestLocal.setTargetGroup(targetGroup);
            TargetDaoRetrieveMembershipsByGroupResponse targetDaoRetrieveMembershipsByGroupResponseLocal = retrieveMembershipsByGroupHelper(targetDaoRetrieveMembershipsByGroupRequestLocal);
            synchronized(targetDaoRetrieveMembershipsByGroupsResponse) {
              if (targetDaoRetrieveMembershipsByGroupsResponse.getTargetMemberships() == null) {
                targetDaoRetrieveMembershipsByGroupsResponse.setTargetMemberships(new ArrayList<ProvisioningMembership>());
              }
              if (targetDaoRetrieveMembershipsByGroupsResponse.getTargetGroupToTargetNativeGroup() == null) {
                targetDaoRetrieveMembershipsByGroupsResponse.setTargetGroupToTargetNativeGroup(new HashMap<ProvisioningGroup,Object>());
              }
              targetDaoRetrieveMembershipsByGroupsResponse.getTargetMemberships().addAll(GrouperUtil.nonNull(targetDaoRetrieveMembershipsByGroupResponseLocal.getTargetMemberships()));
              if (targetDaoRetrieveMembershipsByGroupResponseLocal.getTargetNativeGroup() != null) {
                targetDaoRetrieveMembershipsByGroupsResponse.getTargetGroupToTargetNativeGroup().put(targetGroup, targetDaoRetrieveMembershipsByGroupResponseLocal.getTargetNativeGroup());
              }
            }
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else {

      throw new RuntimeException("Dao cannot retrieve memberships by group or groups");
    }
    
    GrouperUtil.executorServiceSubmit(this.getGrouperProvisioner().retrieveExecutorService(), grouperCallables);
    
    for (ProvisioningGroup provisioningGroup :  GrouperUtil.nonNull(targetGroups)) {
      provisioningGroup.getProvisioningGroupWrapper().getProvisioningStateGroup().setSelectAllMembershipsResultProcessed(true);
    }

    return targetDaoRetrieveMembershipsByGroupsResponse;
  }


  public TargetDaoRetrieveMembershipsByGroupResponse retrieveMembershipsByGroupHelper(
      TargetDaoRetrieveMembershipsByGroupRequest targetDaoRetrieveMembershipsByGroupRequest) {

    boolean hasError = false;
    boolean commandLogStarted = false;

    int retrieveGroupsFromCache = 0;
    int retrieveGroupsFromAlternateSearchAttr = 0;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();
      
      if (GrouperUtil.length(this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getGroupSearchAttributes()) == 0) {

        TargetDaoRetrieveMembershipsByGroupResponse targetDaoRetrieveMembershipsByGroupResponse = this.wrappedDao.retrieveMembershipsByGroup(targetDaoRetrieveMembershipsByGroupRequest);
        hasError = logGroup(targetDaoRetrieveMembershipsByGroupRequest.getTargetGroup());
        return targetDaoRetrieveMembershipsByGroupResponse;
      }
      
      TargetDaoRetrieveMembershipsByGroupResponse targetDaoRetrieveMembershipsByGroupResponse = new TargetDaoRetrieveMembershipsByGroupResponse();
      
      // cycle through search attributes and past values and find the first one
      boolean first = true;
      // current value or historical values
      for (boolean currentValue : new boolean[] {true, false}) {
      
        for (GrouperProvisioningConfigurationAttribute searchAttribute : this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getGroupSearchAttributes()) {
          String searchAttributeName = searchAttribute.getName();

          Set<Object> searchAttributeValues = new HashSet<Object>();
          
          for (ProvisioningUpdatableAttributeAndValue provisioningUpdatableAttributeAndValue : GrouperUtil.nonNull(
              targetDaoRetrieveMembershipsByGroupRequest.getTargetGroup().getSearchIdAttributeNameToValues())) {

            if (currentValue != provisioningUpdatableAttributeAndValue.getCurrentValue().booleanValue()) {
              continue;
            }
            if (!StringUtils.equals(searchAttributeName, provisioningUpdatableAttributeAndValue.getAttributeName())) {
              continue;
            }

            searchAttributeValues.add(provisioningUpdatableAttributeAndValue.getAttributeValue());
          }              

          for (Object searchAttributeValue : searchAttributeValues) {
            // search based on those
            TargetDaoRetrieveMembershipsByGroupRequest targetDaoRetrieveMembershipsByGroupRequestNew = new TargetDaoRetrieveMembershipsByGroupRequest();
            targetDaoRetrieveMembershipsByGroupRequestNew.setTargetGroup(targetDaoRetrieveMembershipsByGroupRequest.getTargetGroup());
            targetDaoRetrieveMembershipsByGroupRequestNew.setSearchAttribute(searchAttributeName);
            targetDaoRetrieveMembershipsByGroupRequestNew.setSearchAttributeValue(searchAttributeValue);
            
            targetDaoRetrieveMembershipsByGroupResponse = this.wrappedDao.retrieveMembershipsByGroup(targetDaoRetrieveMembershipsByGroupRequestNew);
            hasError = logMemberships(targetDaoRetrieveMembershipsByGroupResponse.getTargetMemberships()) || hasError;
            
            // if not group attributes, as soon as we find a value, just run that and return.  if the group cant be found it will do a full recalc
            if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() != GrouperProvisioningBehaviorMembershipType.groupAttributes) {
              return targetDaoRetrieveMembershipsByGroupResponse;
            }

            if (GrouperUtil.length(targetDaoRetrieveMembershipsByGroupResponse.getTargetMemberships()) > 0) {
              if (!currentValue) {
                retrieveGroupsFromCache++;
              } else if (!first) {
                retrieveGroupsFromAlternateSearchAttr++;
              }
              ProvisioningGroupWrapper provisioningGroupWrapper = targetDaoRetrieveMembershipsByGroupRequest.getTargetGroup().getProvisioningGroupWrapper();
              if (provisioningGroupWrapper != null && GrouperUtil.length(targetDaoRetrieveMembershipsByGroupResponse.getTargetGroups()) == 1 ){
                // if its not null, we should not mess up the object model...
                if (provisioningGroupWrapper.getTargetProvisioningGroup() == null) {
                  provisioningGroupWrapper.setTargetProvisioningGroup((ProvisioningGroup)targetDaoRetrieveMembershipsByGroupResponse.getTargetGroups().get(0));
                  (targetDaoRetrieveMembershipsByGroupResponse.getTargetGroups().get(0)).setProvisioningGroupWrapper(provisioningGroupWrapper);
                  provisioningGroupWrapper.setTargetNativeGroup(targetDaoRetrieveMembershipsByGroupResponse.getTargetNativeGroup());
                }
              }

              return targetDaoRetrieveMembershipsByGroupResponse;
            }

          }
        }
        first = false;
      }
      if (retrieveGroupsFromAlternateSearchAttr > 0) {
        Integer oldCount = GrouperUtil.defaultIfNull((Integer)this.getGrouperProvisioner().getDebugMap().get("retrieveGroupsFromAlternateSearchAttr"), 0);
        this.getGrouperProvisioner().getDebugMap().put("retrieveGroupsFromAlternateSearchAttr", oldCount + retrieveGroupsFromAlternateSearchAttr);
      }
      if (retrieveGroupsFromCache > 0) {
        Integer oldCount = GrouperUtil.defaultIfNull((Integer)this.getGrouperProvisioner().getDebugMap().get("retrieveGroupsFromCache"), 0);
        this.getGrouperProvisioner().getDebugMap().put("retrieveGroupsFromCache", oldCount + retrieveGroupsFromCache);
      }

      return targetDaoRetrieveMembershipsByGroupResponse;
    } catch (RuntimeException e) {
      hasError = true;
      throw e;
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "retrieveMembershipsByGroup");
    }

  }

  @Override
  public TargetDaoRetrieveMembershipsByGroupResponse retrieveMembershipsByGroup(
      TargetDaoRetrieveMembershipsByGroupRequest targetDaoRetrieveMembershipsByGroupRequest) {
    
    throw new RuntimeException("Dont call this, call the plural");

  }

  public TargetDaoRetrieveMembershipsByEntitiesResponse retrieveMembershipsByEntitiesHelper(
      TargetDaoRetrieveMembershipsByEntitiesRequest targetDaoRetrieveMembershipsByEntitiesRequest) {
    
    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();

      TargetDaoRetrieveMembershipsByEntitiesResponse overallResponse = new TargetDaoRetrieveMembershipsByEntitiesResponse();

      if (GrouperUtil.length(this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getEntitySearchAttributes()) == 0) {
        TargetDaoRetrieveMembershipsByEntitiesResponse targetDaoRetrieveMembershipsByEntitiesResponse = this.wrappedDao.retrieveMembershipsByEntities(targetDaoRetrieveMembershipsByEntitiesRequest);
        hasError = logMemberships(targetDaoRetrieveMembershipsByEntitiesResponse.getTargetMemberships());
        return overallResponse;
      }
              
      List<ProvisioningEntity> targetEntitiesFound = new ArrayList<ProvisioningEntity>();
      
      Set<ProvisioningEntity> entitiesRemainingToFind = new HashSet<ProvisioningEntity>(targetDaoRetrieveMembershipsByEntitiesRequest.getTargetEntities());

      // cycle through search attributes and past values
      int retrieveEntitiesFromCache = 0;
      int retrieveEntitiesFromAlternateSearchAttr = 0;
      boolean first = true;
      // current value or historical values
      OUTER: for (boolean currentValue : new boolean[] {true, false}) {
        for (GrouperProvisioningConfigurationAttribute searchAttribute : this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getEntitySearchAttributes()) {
          String searchAttributeName = searchAttribute.getName();

          Set<Object> searchAttributeValues = new HashSet<Object>();
          Map<Object, ProvisioningEntity> searchValueToSearchGrouperTargetEntity = new HashMap<Object, ProvisioningEntity>();
          for (ProvisioningEntity grouperTargetEntity : entitiesRemainingToFind) {
            for (ProvisioningUpdatableAttributeAndValue provisioningUpdatableAttributeAndValue : GrouperUtil.nonNull(grouperTargetEntity.getSearchIdAttributeNameToValues())) {

              if (currentValue != provisioningUpdatableAttributeAndValue.getCurrentValue().booleanValue()) {
                continue;
              }
              if (!StringUtils.equals(searchAttributeName, provisioningUpdatableAttributeAndValue.getAttributeName())) {
                continue;
              }

              searchValueToSearchGrouperTargetEntity.put(provisioningUpdatableAttributeAndValue.getCompareValue(), grouperTargetEntity);
              searchAttributeValues.add(provisioningUpdatableAttributeAndValue.getAttributeValue());
            }              
            
          }
          if (searchValueToSearchGrouperTargetEntity.size() > 0) {
            // search based on those
            TargetDaoRetrieveMembershipsByEntitiesRequest targetDaoRetrieveMembershipsByEntitiesRequestNew = new TargetDaoRetrieveMembershipsByEntitiesRequest();
            targetDaoRetrieveMembershipsByEntitiesRequestNew.setTargetEntities(new ArrayList<ProvisioningEntity>(searchValueToSearchGrouperTargetEntity.values()));
            targetDaoRetrieveMembershipsByEntitiesRequestNew.setSearchAttribute(searchAttributeName);
            targetDaoRetrieveMembershipsByEntitiesRequestNew.setSearchAttributeValues(searchAttributeValues);
            
            TargetDaoRetrieveMembershipsByEntitiesResponse targetDaoRetrieveMembershipsByEntitiesResponse = this.wrappedDao.retrieveMembershipsByEntities(targetDaoRetrieveMembershipsByEntitiesRequestNew);
            hasError = logMemberships(targetDaoRetrieveMembershipsByEntitiesResponse.getTargetMemberships()) || hasError;

            // we cant keep track of what entities were retrieved if not doing entity memberships
            if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() != GrouperProvisioningBehaviorMembershipType.entityAttributes) {
              return targetDaoRetrieveMembershipsByEntitiesResponse;
            }

            // add these to the overall result
            for (Object membershipObject : GrouperUtil.nonNull(targetDaoRetrieveMembershipsByEntitiesResponse.getTargetMemberships())) {
              ProvisioningEntity retrievedTargetEntity = (ProvisioningEntity)membershipObject;
              targetEntitiesFound.add(retrievedTargetEntity);

              // pluck each one out from the remaining entities to find
              Object targetEntityValue = retrievedTargetEntity.retrieveAttributeValue(searchAttributeName);
              if(!GrouperUtil.isBlank(targetEntityValue)) {
                 String targetEntityValueString = this.getGrouperProvisioner().retrieveGrouperProvisioningCompare().attributeValueForCompareEntity(
                    searchAttributeName, targetEntityValue);
                ProvisioningEntity grouperTargetEntity = searchValueToSearchGrouperTargetEntity.get(targetEntityValueString);
                if (grouperTargetEntity != null) {
                  if (!currentValue) {
                    retrieveEntitiesFromCache++;
                  } else if (!first) {
                    retrieveEntitiesFromAlternateSearchAttr++;
                  }
                  entitiesRemainingToFind.remove(grouperTargetEntity);
                  ProvisioningEntityWrapper provisioningEntityWrapper = grouperTargetEntity.getProvisioningEntityWrapper();
                  if (provisioningEntityWrapper != null) {
                    // if its not null, we should not mess up the object model...
                    if (provisioningEntityWrapper.getTargetProvisioningEntity() == null) {
                      provisioningEntityWrapper.setTargetProvisioningEntity(retrievedTargetEntity);
                      retrievedTargetEntity.setProvisioningEntityWrapper(provisioningEntityWrapper);
                      if (targetDaoRetrieveMembershipsByEntitiesResponse.getTargetEntityToTargetNativeEntity() != null) {
                        provisioningEntityWrapper.setTargetNativeEntity(targetDaoRetrieveMembershipsByEntitiesResponse.getTargetEntityToTargetNativeEntity().get(retrievedTargetEntity));
                      }
                    }
                  }

                }
              }
            }
          }
          if (entitiesRemainingToFind.size() == 0) {
            break OUTER;
          }
        }
        first = false;
      }
      
      if (retrieveEntitiesFromAlternateSearchAttr > 0) {
        Integer oldCount = GrouperUtil.defaultIfNull((Integer)this.getGrouperProvisioner().getDebugMap().get("retrieveEntitiesFromAlternateSearchAttr"), 0);
        this.getGrouperProvisioner().getDebugMap().put("retrieveEntitiesFromAlternateSearchAttr", oldCount + retrieveEntitiesFromAlternateSearchAttr);
      }
      if (retrieveEntitiesFromCache > 0) {
        Integer oldCount = GrouperUtil.defaultIfNull((Integer)this.getGrouperProvisioner().getDebugMap().get("retrieveEntitiesFromCache"), 0);
        this.getGrouperProvisioner().getDebugMap().put("retrieveEntitiesFromCache", oldCount + retrieveEntitiesFromCache);
      }
      overallResponse.setTargetEntities(targetEntitiesFound);
      return overallResponse;
      
    } catch (RuntimeException e) {
      hasError = true;
      throw e;
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "retrieveMembershipsByEntities");
    }
  }


  @Override
  public TargetDaoRetrieveMembershipsByEntitiesResponse retrieveMembershipsByEntities(
      TargetDaoRetrieveMembershipsByEntitiesRequest targetDaoRetrieveMembershipsByEntitiesRequest) {
    
    List<ProvisioningEntity> targetEntities = new ArrayList<ProvisioningEntity>(GrouperUtil.nonNull(targetDaoRetrieveMembershipsByEntitiesRequest.getTargetEntities()));
    TargetDaoRetrieveMembershipsByEntitiesResponse targetDaoRetrieveMembershipsByEntitiesResponse = new TargetDaoRetrieveMembershipsByEntitiesResponse();
    
    if (GrouperUtil.length(targetEntities) == 0) {
      return targetDaoRetrieveMembershipsByEntitiesResponse;
    }
    List<GrouperCallable<Void>> grouperCallables = new ArrayList<GrouperCallable<Void>>();
    
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipsAllByEntities(), false)) {
      
      int batchSize = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getProvisionerBatchingRetrieveEntities();
      int numberOfBatches = GrouperUtil.batchNumberOfBatches(targetEntities, batchSize, true);

      final TargetProgressLabel progressLabel = new TargetProgressLabel("retrieving memberships by user", GrouperUtil.length(targetEntities));

      for (int i=0;i<numberOfBatches;i++) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        final List<ProvisioningEntity> batchTargetEntities = GrouperUtil.batchList(targetEntities, batchSize, i);
        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("retrieveEntities_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

          @Override
          public Void callLogic() {
            TargetDaoRetrieveMembershipsByEntitiesRequest targetDaoRetrieveMembershipsByEntitiesRequestLocal = new TargetDaoRetrieveMembershipsByEntitiesRequest();
            targetDaoRetrieveMembershipsByEntitiesRequestLocal.setTargetEntities(batchTargetEntities);
            TargetDaoRetrieveMembershipsByEntitiesResponse targetDaoRetrieveMembershipsByEntitiesResponseLocal = retrieveMembershipsByEntitiesHelper(targetDaoRetrieveMembershipsByEntitiesRequestLocal);
            synchronized(targetDaoRetrieveMembershipsByEntitiesResponse) {
              if (targetDaoRetrieveMembershipsByEntitiesResponse.getTargetMemberships() == null) {
                targetDaoRetrieveMembershipsByEntitiesResponse.setTargetMemberships(new ArrayList<ProvisioningMembership>());
              }
              if (targetDaoRetrieveMembershipsByEntitiesResponse.getTargetEntityToTargetNativeEntity() == null) {
                targetDaoRetrieveMembershipsByEntitiesResponse.setTargetEntityToTargetNativeEntity(new HashMap<ProvisioningEntity,Object>());
              }
              targetDaoRetrieveMembershipsByEntitiesResponse.getTargetMemberships().addAll(GrouperUtil.nonNull(targetDaoRetrieveMembershipsByEntitiesResponseLocal.getTargetMemberships()));
              targetDaoRetrieveMembershipsByEntitiesResponse.getTargetEntityToTargetNativeEntity().putAll(GrouperUtil.nonNull(targetDaoRetrieveMembershipsByEntitiesResponseLocal.getTargetEntityToTargetNativeEntity()));
            }
            progressLabel.batchCompleted(GrouperUtil.length(batchTargetEntities));
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipsAllByEntity(), false)) {

      for (ProvisioningEntity targetEntity : targetEntities) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("retrieveEntity_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {
  
          @Override
          public Void callLogic() {
            
            TargetDaoRetrieveMembershipsByEntityRequest targetDaoRetrieveMembershipsByEntityRequestLocal = new TargetDaoRetrieveMembershipsByEntityRequest();
            targetDaoRetrieveMembershipsByEntityRequestLocal.setTargetEntity(targetEntity);
            TargetDaoRetrieveMembershipsByEntityResponse targetDaoRetrieveMembershipsByEntityResponseLocal = retrieveMembershipsByEntityHelper(targetDaoRetrieveMembershipsByEntityRequestLocal);
            synchronized(targetDaoRetrieveMembershipsByEntitiesResponse) {
              if (targetDaoRetrieveMembershipsByEntitiesResponse.getTargetMemberships() == null) {
                targetDaoRetrieveMembershipsByEntitiesResponse.setTargetMemberships(new ArrayList<ProvisioningMembership>());
              }
              if (targetDaoRetrieveMembershipsByEntitiesResponse.getTargetEntityToTargetNativeEntity() == null) {
                targetDaoRetrieveMembershipsByEntitiesResponse.setTargetEntityToTargetNativeEntity(new HashMap<ProvisioningEntity,Object>());
              }
              if (targetDaoRetrieveMembershipsByEntityResponseLocal.getTargetNativeEntity() != null) {
                targetDaoRetrieveMembershipsByEntitiesResponse.getTargetEntityToTargetNativeEntity().put(targetEntity, targetDaoRetrieveMembershipsByEntityResponseLocal.getTargetNativeEntity());
              }
              targetDaoRetrieveMembershipsByEntitiesResponse.getTargetMemberships().addAll(GrouperUtil.nonNull(targetDaoRetrieveMembershipsByEntityResponseLocal.getTargetMemberships()));
            }
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else {

      throw new RuntimeException("Dao cannot retrieve memberships by entity or entities");
    }
    
    GrouperUtil.executorServiceSubmit(this.getGrouperProvisioner().retrieveExecutorService(), grouperCallables);
    
    for (ProvisioningEntity provisioningEntity :  GrouperUtil.nonNull(targetEntities)) {
      provisioningEntity.getProvisioningEntityWrapper().getProvisioningStateEntity().setSelectAllMembershipResultProcessed(true);
    }
    
    return targetDaoRetrieveMembershipsByEntitiesResponse;
  }

  /**
   * 
   * @param targetDaoRetrieveMembershipsByEntityRequest
   * @return result
   */
  public TargetDaoRetrieveMembershipsByEntityResponse retrieveMembershipsByEntityHelper(
      TargetDaoRetrieveMembershipsByEntityRequest targetDaoRetrieveMembershipsByEntityRequest) {
    boolean hasError = false;
    boolean commandLogStarted = false;

    int retrieveEntitiesFromCache = 0;
    int retrieveEntitiesFromAlternateSearchAttr = 0;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();
      
      if (GrouperUtil.length(this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getEntitySearchAttributes()) == 0) {

        TargetDaoRetrieveMembershipsByEntityResponse targetDaoRetrieveMembershipsByEntityResponse = this.wrappedDao.retrieveMembershipsByEntity(targetDaoRetrieveMembershipsByEntityRequest);
        hasError = logEntity(targetDaoRetrieveMembershipsByEntityRequest.getTargetEntity());
        return targetDaoRetrieveMembershipsByEntityResponse;
      }
      
      TargetDaoRetrieveMembershipsByEntityResponse targetDaoRetrieveMembershipsByEntityResponse = new TargetDaoRetrieveMembershipsByEntityResponse();
      
      // cycle through search attributes and past values and find the first one
      boolean first = true;
      // current value or historical values
      for (boolean currentValue : new boolean[] {true, false}) {
      
        for (GrouperProvisioningConfigurationAttribute searchAttribute : this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getEntitySearchAttributes()) {
          String searchAttributeName = searchAttribute.getName();

          Set<Object> searchAttributeValues = new HashSet<Object>();
          
          for (ProvisioningUpdatableAttributeAndValue provisioningUpdatableAttributeAndValue : GrouperUtil.nonNull(
              targetDaoRetrieveMembershipsByEntityRequest.getTargetEntity().getSearchIdAttributeNameToValues())) {

            if (currentValue != provisioningUpdatableAttributeAndValue.getCurrentValue().booleanValue()) {
              continue;
            }
            if (!StringUtils.equals(searchAttributeName, provisioningUpdatableAttributeAndValue.getAttributeName())) {
              continue;
            }

            searchAttributeValues.add(provisioningUpdatableAttributeAndValue.getAttributeValue());
          }              

          for (Object searchAttributeValue : searchAttributeValues) {
            // search based on those
            TargetDaoRetrieveMembershipsByEntityRequest targetDaoRetrieveMembershipsByEntityRequestNew = new TargetDaoRetrieveMembershipsByEntityRequest();
            targetDaoRetrieveMembershipsByEntityRequestNew.setTargetEntity(targetDaoRetrieveMembershipsByEntityRequest.getTargetEntity());
            targetDaoRetrieveMembershipsByEntityRequestNew.setSearchAttribute(searchAttributeName);
            targetDaoRetrieveMembershipsByEntityRequestNew.setSearchAttributeValue(searchAttributeValue);
            
            targetDaoRetrieveMembershipsByEntityResponse = this.wrappedDao.retrieveMembershipsByEntity(targetDaoRetrieveMembershipsByEntityRequestNew);
            hasError = logMemberships(targetDaoRetrieveMembershipsByEntityResponse.getTargetMemberships()) || hasError;
            
            // if not entity attributes, as soon as we find a value, just run that and return.  if the entity cant be found it will do a full recalc
            if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() != GrouperProvisioningBehaviorMembershipType.entityAttributes) {
              return targetDaoRetrieveMembershipsByEntityResponse;
            }

            if (GrouperUtil.length(targetDaoRetrieveMembershipsByEntityResponse.getTargetMemberships()) > 0) {
              if (!currentValue) {
                retrieveEntitiesFromCache++;
              } else if (!first) {
                retrieveEntitiesFromAlternateSearchAttr++;
              }
              ProvisioningEntityWrapper provisioningEntityWrapper = targetDaoRetrieveMembershipsByEntityRequest.getTargetEntity().getProvisioningEntityWrapper();
              if (provisioningEntityWrapper != null && GrouperUtil.length(targetDaoRetrieveMembershipsByEntityResponse.getTargetEntities()) == 1){
                // if its not null, we should not mess up the object model...
                if (provisioningEntityWrapper.getTargetProvisioningEntity() == null) {
                  provisioningEntityWrapper.setTargetProvisioningEntity(targetDaoRetrieveMembershipsByEntityResponse.getTargetEntities().get(0));
                  (targetDaoRetrieveMembershipsByEntityResponse.getTargetEntities().get(0)).setProvisioningEntityWrapper(provisioningEntityWrapper);
                  provisioningEntityWrapper.setTargetNativeEntity(targetDaoRetrieveMembershipsByEntityResponse.getTargetNativeEntity());
                }
              }

              return targetDaoRetrieveMembershipsByEntityResponse;
            }

          }
        }
        first = false;
      }
      if (retrieveEntitiesFromAlternateSearchAttr > 0) {
        Integer oldCount = GrouperUtil.defaultIfNull((Integer)this.getGrouperProvisioner().getDebugMap().get("retrieveEntitiesFromAlternateSearchAttr"), 0);
        this.getGrouperProvisioner().getDebugMap().put("retrieveEntitiesFromAlternateSearchAttr", oldCount + retrieveEntitiesFromAlternateSearchAttr);
      }
      if (retrieveEntitiesFromCache > 0) {
        Integer oldCount = GrouperUtil.defaultIfNull((Integer)this.getGrouperProvisioner().getDebugMap().get("retrieveEntitiesFromCache"), 0);
        this.getGrouperProvisioner().getDebugMap().put("retrieveEntitiesFromCache", oldCount + retrieveEntitiesFromCache);
      }

      return targetDaoRetrieveMembershipsByEntityResponse;
    } catch (RuntimeException e) {
      hasError = true;
      throw e;
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "retrieveMembershipsByEntity");
    }
    
  }

  @Override
  public TargetDaoRetrieveMembershipsByEntityResponse retrieveMembershipsByEntity(
      TargetDaoRetrieveMembershipsByEntityRequest targetDaoRetrieveMembershipsByEntityRequest) {
    
    throw new RuntimeException("Dont call this, call the plural");

  }

  public TargetDaoRetrieveMembershipsResponse retrieveMembershipsHelper(
      TargetDaoRetrieveMembershipsRequest targetDaoRetrieveMembershipsRequest) {
    
      
    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();

      TargetDaoRetrieveMembershipsResponse targetDaoRetrieveMembershipsResponse = this.wrappedDao.retrieveMemberships(targetDaoRetrieveMembershipsRequest);
      hasError = logMemberships(targetDaoRetrieveMembershipsResponse.getTargetMemberships());
      return targetDaoRetrieveMembershipsResponse;
    } catch (RuntimeException e) {
      hasError = true;
      throw e;
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "retrieveMemberships");
    }
  }
  

  @Override
  public TargetDaoRetrieveMembershipsResponse retrieveMemberships(
      TargetDaoRetrieveMembershipsRequest targetDaoRetrieveMembershipsRequest) {

    TargetDaoRetrieveMembershipsResponse targetDaoRetrieveMembershipsResponse = new TargetDaoRetrieveMembershipsResponse();
    
    targetDaoRetrieveMembershipsResponse.setTargetMemberships(new ArrayList<ProvisioningMembership>());
    targetDaoRetrieveMembershipsResponse.setTargetGroups(new ArrayList<ProvisioningGroup>());
    targetDaoRetrieveMembershipsResponse.setTargetEntities(new ArrayList<ProvisioningEntity>());

    
    if (GrouperUtil.length(targetDaoRetrieveMembershipsRequest.getTargetMemberships()) == 0 &&
        GrouperUtil.length(targetDaoRetrieveMembershipsRequest.getTargetGroups()) == 0 && 
        GrouperUtil.length(targetDaoRetrieveMembershipsRequest.getTargetEntities()) == 0) {
      return targetDaoRetrieveMembershipsResponse;
    }

    List<ProvisioningMembership> targetMemberships = GrouperUtil.nonNull(targetDaoRetrieveMembershipsRequest.getTargetMemberships());
    List<ProvisioningGroup> targetGroups = GrouperUtil.nonNull(targetDaoRetrieveMembershipsRequest.getTargetGroups());
    List<ProvisioningEntity> targetEntities = GrouperUtil.nonNull(targetDaoRetrieveMembershipsRequest.getTargetEntities());

    if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() == GrouperProvisioningBehaviorMembershipType.membershipObjects) {

      retrieveMembershipObjects(targetDaoRetrieveMembershipsResponse, targetMemberships);
    } else if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() == GrouperProvisioningBehaviorMembershipType.groupAttributes) {
      retrieveMembershipsGroupAttributes(targetDaoRetrieveMembershipsResponse, targetGroups);
      
    } else if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() == GrouperProvisioningBehaviorMembershipType.entityAttributes) {
      retrieveMembershipsEntityAttributes(targetDaoRetrieveMembershipsResponse, targetEntities);
      
    }
    
    for (ProvisioningMembership provisioningMembership : GrouperUtil.nonNull(targetDaoRetrieveMembershipsRequest.getTargetMemberships())) {
      if (provisioningMembership != null && provisioningMembership.getProvisioningMembershipWrapper() != null) {        
        provisioningMembership.getProvisioningMembershipWrapper().getProvisioningStateMembership().setSelectResultProcessed(true);
      }
    }
    
    for (ProvisioningMembership provisioningMembership : targetDaoRetrieveMembershipsResponse.getTargetMemberships()) {
      if (provisioningMembership != null && provisioningMembership.getProvisioningMembershipWrapper() != null) {        
        provisioningMembership.getProvisioningMembershipWrapper().getProvisioningStateMembership().setSelectResultProcessed(true);
      }
    }
    
    return targetDaoRetrieveMembershipsResponse;

  }

  public void retrieveMembershipsGroupAttributes(
      TargetDaoRetrieveMembershipsResponse targetDaoRetrieveMembershipsResponse,
      List<ProvisioningGroup> targetGroups) {
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipsSomeByGroups(), false)) {
      retrieveMembershipsGroupAttributeSomePlural(targetDaoRetrieveMembershipsResponse,
          targetGroups);
    } else if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipsSomeByGroup(), false)) {
      retrieveMembershipsGroupAttributesSomeIndividual(
          targetGroups, targetDaoRetrieveMembershipsResponse);
    } else if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipOneByGroups(), false)
        || GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipOneByGroup(), false)) {
      retrieveMembershipsGroupAttributesOne(
          targetGroups, targetDaoRetrieveMembershipsResponse);
    }
    
    
  }

  public void retrieveMembershipsEntityAttributes(
      TargetDaoRetrieveMembershipsResponse targetDaoRetrieveMembershipsResponse,
      List<ProvisioningEntity> targetEntities) {
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipsSomeByEntities(), false)) {
      retrieveMembershipsEntityAttributeSomePlural(targetDaoRetrieveMembershipsResponse, targetEntities);
    } else if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipsSomeByEntity(), false)) {
      retrieveMembershipsEntityAttributesSomeIndividual(targetEntities, targetDaoRetrieveMembershipsResponse);
    } else if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipOneByEntities(), false)
        || GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipOneByEntity(), false)) {
      retrieveMembershipsEntityAttributesOne(targetEntities, targetDaoRetrieveMembershipsResponse);
    }
    
    
  }

  public void retrieveMembershipsGroupAttributesSomeIndividual(
      List<ProvisioningGroup> targetGroupsRequest,
      TargetDaoRetrieveMembershipsResponse targetDaoRetrieveMembershipsResponse) {
    
    List<GrouperCallable<Void>> grouperCallables = new ArrayList<GrouperCallable<Void>>();

    for (ProvisioningGroup group: GrouperUtil.nonNull(targetGroupsRequest)) {
      GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("retrieveMembership_" + 
          this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

        @Override
        public Void callLogic() {
          TargetDaoRetrieveMembershipRequest targetDaoRetrieveMembershipRequestLocal = new TargetDaoRetrieveMembershipRequest();
          targetDaoRetrieveMembershipRequestLocal.setTargetGroup(group);
          TargetDaoRetrieveMembershipResponse targetDaoRetrieveMembershipResponseLocal = retrieveMembershipHelper(targetDaoRetrieveMembershipRequestLocal);
          synchronized(targetDaoRetrieveMembershipsResponse) {
            if (targetDaoRetrieveMembershipResponseLocal.getTargetGroup() != null) {
              targetDaoRetrieveMembershipsResponse.getTargetGroups().add(targetDaoRetrieveMembershipResponseLocal.getTargetGroup());
            }
          }

          return null;
        }
      };
      grouperCallables.add(grouperCallable);
    }
    GrouperUtil.executorServiceSubmit(this.getGrouperProvisioner().retrieveExecutorService(), grouperCallables);

  }

  public void retrieveMembershipsEntityAttributesSomeIndividual(
      List<ProvisioningEntity> targetEntitiesRequest,
      TargetDaoRetrieveMembershipsResponse targetDaoRetrieveMembershipsResponse) {
    
    List<GrouperCallable<Void>> grouperCallables = new ArrayList<GrouperCallable<Void>>();

    for (ProvisioningEntity entity: GrouperUtil.nonNull(targetEntitiesRequest)) {
      GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("retrieveMembership_" + 
          this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

        @Override
        public Void callLogic() {
          TargetDaoRetrieveMembershipRequest targetDaoRetrieveMembershipRequestLocal = new TargetDaoRetrieveMembershipRequest();
          targetDaoRetrieveMembershipRequestLocal.setTargetEntity(entity);
          TargetDaoRetrieveMembershipResponse targetDaoRetrieveMembershipResponseLocal = retrieveMembershipHelper(targetDaoRetrieveMembershipRequestLocal);
          synchronized(targetDaoRetrieveMembershipsResponse) {
            if (targetDaoRetrieveMembershipResponseLocal.getTargetEntity() != null) {
              targetDaoRetrieveMembershipsResponse.getTargetEntities().add(targetDaoRetrieveMembershipResponseLocal.getTargetEntity());
            }
          }

          return null;
        }
      };
      grouperCallables.add(grouperCallable);
    }
    GrouperUtil.executorServiceSubmit(this.getGrouperProvisioner().retrieveExecutorService(), grouperCallables);

  }

  public void retrieveMembershipsGroupAttributesOnePlural(
      List<GrouperCallable<Void>> grouperCallables, List<ProvisioningGroup> inputGroupsWithOneMembership, List<ProvisioningGroup> resultGroupsWithOneMembership) {
    
    int batchSize = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getProvisionerBatchingRetrieveGroups();
    int numberOfBatches = GrouperUtil.batchNumberOfBatches(inputGroupsWithOneMembership, batchSize, true);

    final TargetProgressLabel progressLabel = new TargetProgressLabel("retrieving memberships", GrouperUtil.length(inputGroupsWithOneMembership));

    for (int i=0;i<numberOfBatches;i++) {
      GrouperDaemonUtils.stopProcessingIfJobPaused();

      final List<ProvisioningGroup> batchTargetGroups = GrouperUtil.batchList(inputGroupsWithOneMembership, batchSize, i);
      GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("retrieveMemberships_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

        @Override
        public Void callLogic() {
          TargetDaoRetrieveMembershipsRequest targetDaoRetrieveMembershipsRequestLocal = new TargetDaoRetrieveMembershipsRequest();
          targetDaoRetrieveMembershipsRequestLocal.setTargetGroups(batchTargetGroups);
          TargetDaoRetrieveMembershipsResponse targetDaoRetrieveMembershipsResponseLocal = retrieveMembershipsHelper(targetDaoRetrieveMembershipsRequestLocal);
          synchronized(resultGroupsWithOneMembership) {
            resultGroupsWithOneMembership.addAll(GrouperUtil.nonNull(targetDaoRetrieveMembershipsResponseLocal.getTargetGroups()));
          }
          progressLabel.batchCompleted(GrouperUtil.length(batchTargetGroups));
          return null;
        }
      };
      grouperCallables.add(grouperCallable);
    }

    
  }

  
  public void retrieveMembershipsGroupAttributesOne(
      List<ProvisioningGroup> targetGroupsRequest,
      TargetDaoRetrieveMembershipsResponse targetDaoRetrieveMembershipsResponse) {
    
    List<GrouperCallable<Void>> grouperCallables = new ArrayList<GrouperCallable<Void>>();

    // convert to groups with one membership
    List<ProvisioningGroup> inputGroupsWithOneMembership = ProvisioningGroup.cloneWithOneMembership(targetGroupsRequest);
  
    if (GrouperUtil.length(inputGroupsWithOneMembership) == 0) {
      return;
    }
  
    List<ProvisioningGroup> resultGroupsWithOneMembership = new ArrayList<ProvisioningGroup>();
    
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipOneByGroups(), false)) {
  
      retrieveMembershipsGroupAttributesOnePlural(grouperCallables, inputGroupsWithOneMembership, resultGroupsWithOneMembership);
      
    } else if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipOneByGroup(), false)) {

      retrieveMembershipsGroupAttributesOneIndividual(grouperCallables, inputGroupsWithOneMembership, resultGroupsWithOneMembership);

    }
    
    GrouperUtil.executorServiceSubmit(this.getGrouperProvisioner().retrieveExecutorService(), grouperCallables);

    // now we have a list of groups with one membership
    List<ProvisioningGroup> resultGroupsNotIded = new ArrayList<ProvisioningGroup>();
    for (ProvisioningGroup provisioningGroup : resultGroupsWithOneMembership) {
      if (GrouperUtil.length(provisioningGroup.getMatchingIdAttributeNameToValues()) == 0) {
        resultGroupsNotIded.add(provisioningGroup);
      }
    }
    this.getGrouperProvisioner().retrieveGrouperProvisioningAttributeManipulation().manipulateDefaultsFilterAttributesGroups(resultGroupsNotIded, false, true, false, false);

    this.getGrouperProvisioner().retrieveGrouperProvisioningTranslator().idTargetGroups(resultGroupsNotIded);
    
    List<ProvisioningGroup> mergedTargetGroups = this.getGrouperProvisioner().retrieveGrouperProvisioningMatchingIdIndex().mergeInNewTargetGroupsForMemberships(resultGroupsWithOneMembership);

    targetDaoRetrieveMembershipsResponse.getTargetGroups().addAll(GrouperUtil.nonNull(mergedTargetGroups));
  }

  public void retrieveMembershipsEntityAttributesOne(
      List<ProvisioningEntity> targetEntitiesRequest,
      TargetDaoRetrieveMembershipsResponse targetDaoRetrieveMembershipsResponse) {
    
    List<GrouperCallable<Void>> grouperCallables = new ArrayList<GrouperCallable<Void>>();

    // convert to Entities with one membership
    List<ProvisioningEntity> inputEntitiesWithOneMembership = ProvisioningEntity.cloneWithOneMembership(targetEntitiesRequest);
  
    if (GrouperUtil.length(inputEntitiesWithOneMembership) == 0) {
      return;
    }
  
    List<ProvisioningEntity> resultEntitiesWithOneMembership = new ArrayList<ProvisioningEntity>();
    
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipOneByEntities(), false)) {
  
      retrieveMembershipsEntityAttributesOnePlural(grouperCallables, inputEntitiesWithOneMembership, resultEntitiesWithOneMembership);
      
    } else if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembershipOneByEntity(), false)) {

      retrieveMembershipsEntityAttributesOneIndividual(grouperCallables, inputEntitiesWithOneMembership, resultEntitiesWithOneMembership);

    }
    
    GrouperUtil.executorServiceSubmit(this.getGrouperProvisioner().retrieveExecutorService(), grouperCallables);

    // now we have a list of Entities with one membership
    List<ProvisioningEntity> resultEntitiesNotIded = new ArrayList<ProvisioningEntity>();
    for (ProvisioningEntity provisioningEntity : resultEntitiesWithOneMembership) {
      if (GrouperUtil.length(provisioningEntity.getMatchingIdAttributeNameToValues()) == 0) {
        resultEntitiesNotIded.add(provisioningEntity);
      }
    }
    this.getGrouperProvisioner().retrieveGrouperProvisioningAttributeManipulation().manipulateDefaultsFilterAttributesEntities(resultEntitiesNotIded, false, true, false, false);

    this.getGrouperProvisioner().retrieveGrouperProvisioningTranslator().idTargetEntities(resultEntitiesNotIded);
    
    List<ProvisioningEntity> mergedTargetEntities = this.getGrouperProvisioner().retrieveGrouperProvisioningMatchingIdIndex().mergeInNewTargetEntitiesForMemberships(resultEntitiesWithOneMembership);

    targetDaoRetrieveMembershipsResponse.getTargetEntities().addAll(GrouperUtil.nonNull(mergedTargetEntities));
  }

  public void retrieveMembershipsGroupAttributesOneIndividual(
      List<GrouperCallable<Void>> grouperCallables,
      List<ProvisioningGroup> inputGroupsWithOneMembership,
      List<ProvisioningGroup> resultGroupsWithOneMembership) {
    
    for (ProvisioningGroup group: GrouperUtil.nonNull(inputGroupsWithOneMembership)) {
      GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("retrieveMembership_" + 
          this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

        @Override
        public Void callLogic() {
          TargetDaoRetrieveMembershipRequest targetDaoRetrieveMembershipRequestLocal = new TargetDaoRetrieveMembershipRequest();
          targetDaoRetrieveMembershipRequestLocal.setTargetGroup(group);
          TargetDaoRetrieveMembershipResponse targetDaoRetrieveMembershipResponseLocal = retrieveMembershipHelper(targetDaoRetrieveMembershipRequestLocal);
          synchronized(resultGroupsWithOneMembership) {
            if (targetDaoRetrieveMembershipResponseLocal.getTargetGroup() != null) {
              resultGroupsWithOneMembership.add(targetDaoRetrieveMembershipResponseLocal.getTargetGroup());
            }
          }

          return null;
        }
      };
      grouperCallables.add(grouperCallable);
    }

  }

  public void retrieveMembershipsGroupAttributeSomePlural(
      TargetDaoRetrieveMembershipsResponse targetDaoRetrieveMembershipsResponse,
      List<ProvisioningGroup> targetGroups) {
    
    List<GrouperCallable<Void>> grouperCallables = new ArrayList<GrouperCallable<Void>>();

    
    int batchSize = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getProvisionerBatchingRetrieveGroups();
    int numberOfBatches = GrouperUtil.batchNumberOfBatches(targetGroups, batchSize, true);

    final TargetProgressLabel progressLabel = new TargetProgressLabel("retrieving memberships", GrouperUtil.length(targetGroups));

    for (int i=0;i<numberOfBatches;i++) {
      GrouperDaemonUtils.stopProcessingIfJobPaused();

      final List<ProvisioningGroup> batchTargetGroups = GrouperUtil.batchList(targetGroups, batchSize, i);
      GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("retrieveMemberships_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

        @Override
        public Void callLogic() {
          TargetDaoRetrieveMembershipsRequest targetDaoRetrieveMembershipsRequestLocal = new TargetDaoRetrieveMembershipsRequest();
          targetDaoRetrieveMembershipsRequestLocal.setTargetGroups(batchTargetGroups);
          TargetDaoRetrieveMembershipsResponse targetDaoRetrieveMembershipsResponseLocal = retrieveMembershipsHelper(targetDaoRetrieveMembershipsRequestLocal);
          synchronized(targetDaoRetrieveMembershipsResponse) {
            targetDaoRetrieveMembershipsResponse.getTargetGroups().addAll(GrouperUtil.nonNull(targetDaoRetrieveMembershipsResponseLocal.getTargetGroups()));
          }
          progressLabel.batchCompleted(GrouperUtil.length(batchTargetGroups));
          return null;
        }
      };
      grouperCallables.add(grouperCallable);
    }
    
    GrouperUtil.executorServiceSubmit(this.getGrouperProvisioner().retrieveExecutorService(), grouperCallables);

  }

  public void retrieveMembershipsEntityAttributeSomePlural(
      TargetDaoRetrieveMembershipsResponse targetDaoRetrieveMembershipsResponse,
      List<ProvisioningEntity> targetEntities) {
    
    List<GrouperCallable<Void>> grouperCallables = new ArrayList<GrouperCallable<Void>>();

    
    int batchSize = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getProvisionerBatchingRetrieveEntities();
    int numberOfBatches = GrouperUtil.batchNumberOfBatches(targetEntities, batchSize, true);

    final TargetProgressLabel progressLabel = new TargetProgressLabel("retrieving memberships", GrouperUtil.length(targetEntities));

    for (int i=0;i<numberOfBatches;i++) {
      GrouperDaemonUtils.stopProcessingIfJobPaused();

      final List<ProvisioningEntity> batchTargetEntities = GrouperUtil.batchList(targetEntities, batchSize, i);
      GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("retrieveMemberships_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

        @Override
        public Void callLogic() {
          TargetDaoRetrieveMembershipsRequest targetDaoRetrieveMembershipsRequestLocal = new TargetDaoRetrieveMembershipsRequest();
          targetDaoRetrieveMembershipsRequestLocal.setTargetEntities(batchTargetEntities);
          TargetDaoRetrieveMembershipsResponse targetDaoRetrieveMembershipsResponseLocal = retrieveMembershipsHelper(targetDaoRetrieveMembershipsRequestLocal);
          synchronized(targetDaoRetrieveMembershipsResponse) {
            targetDaoRetrieveMembershipsResponse.getTargetEntities().addAll(GrouperUtil.nonNull(targetDaoRetrieveMembershipsResponseLocal.getTargetEntities()));
          }
          progressLabel.batchCompleted(GrouperUtil.length(batchTargetEntities));
          return null;
        }
      };
      grouperCallables.add(grouperCallable);
    }
    
    GrouperUtil.executorServiceSubmit(this.getGrouperProvisioner().retrieveExecutorService(), grouperCallables);

  }

  public void retrieveMembershipObjects(
      TargetDaoRetrieveMembershipsResponse targetDaoRetrieveMembershipsResponse,
      List<ProvisioningMembership> targetMemberships) {
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMemberships(), false)) {
      retrieveMembershipObjectsPlural(targetDaoRetrieveMembershipsResponse,
          targetMemberships);
    } else if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveMembership(), false)) {
      retrieveMembershipObjectsIndividual(targetMemberships,
          targetDaoRetrieveMembershipsResponse);

    }
  }

  public void retrieveMembershipObjectsIndividual(
      List<ProvisioningMembership> membershipsForRequest,
      TargetDaoRetrieveMembershipsResponse targetDaoRetrieveMembershipsResponse) {
    List<GrouperCallable<Void>> grouperCallables = new ArrayList<GrouperCallable<Void>>();

    for (ProvisioningMembership membership: GrouperUtil.nonNull(membershipsForRequest)) {
      GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("retrieveMembership_" + 
          this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

        @Override
        public Void callLogic() {
          TargetDaoRetrieveMembershipRequest targetDaoRetrieveMembershipRequestLocal = new TargetDaoRetrieveMembershipRequest();
          targetDaoRetrieveMembershipRequestLocal.setTargetMembership(membership);
          TargetDaoRetrieveMembershipResponse targetDaoRetrieveMembershipResponseLocal = retrieveMembershipHelper(targetDaoRetrieveMembershipRequestLocal);
          synchronized(targetDaoRetrieveMembershipsResponse) {
            if (targetDaoRetrieveMembershipResponseLocal.getTargetMembership() != null) {
              targetDaoRetrieveMembershipsResponse.getTargetMemberships().add(targetDaoRetrieveMembershipResponseLocal.getTargetMembership());
            }
          }

          return null;
        }
      };
      grouperCallables.add(grouperCallable);
    }
    GrouperUtil.executorServiceSubmit(this.getGrouperProvisioner().retrieveExecutorService(), grouperCallables);

  }

  public void retrieveMembershipObjectsPlural(
      TargetDaoRetrieveMembershipsResponse targetDaoRetrieveMembershipsResponse,
      List<ProvisioningMembership> targetMemberships) {
    
    List<GrouperCallable<Void>> grouperCallables = new ArrayList<GrouperCallable<Void>>();


    int batchSize = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getProvisionerBatchingRetrieveMemberships();
    int numberOfBatches = GrouperUtil.batchNumberOfBatches(targetMemberships, batchSize, true);

    final TargetProgressLabel progressLabel = new TargetProgressLabel("retrieving memberships", GrouperUtil.length(targetMemberships));

    for (int i=0;i<numberOfBatches;i++) {
      GrouperDaemonUtils.stopProcessingIfJobPaused();

      final List<ProvisioningMembership> batchTargetMemberships = GrouperUtil.batchList(targetMemberships, batchSize, i);
      GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("retrieveMemberships_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

        @Override
        public Void callLogic() {
          TargetDaoRetrieveMembershipsRequest targetDaoRetrieveMembershipsRequestLocal = new TargetDaoRetrieveMembershipsRequest();
          targetDaoRetrieveMembershipsRequestLocal.setTargetMemberships(batchTargetMemberships);
          TargetDaoRetrieveMembershipsResponse targetDaoRetrieveMembershipsResponseLocal = retrieveMembershipsHelper(targetDaoRetrieveMembershipsRequestLocal);
          synchronized(targetDaoRetrieveMembershipsResponse) {
            targetDaoRetrieveMembershipsResponse.getTargetMemberships().addAll(GrouperUtil.nonNull(targetDaoRetrieveMembershipsResponseLocal.getTargetMemberships()));
          }
          progressLabel.batchCompleted(GrouperUtil.length(batchTargetMemberships));
          return null;
        }
      };
      grouperCallables.add(grouperCallable);
    }
    
    GrouperUtil.executorServiceSubmit(this.getGrouperProvisioner().retrieveExecutorService(), grouperCallables);

  }


    
  public TargetDaoRetrieveEntitiesResponse retrieveEntitiesHelper(
      TargetDaoRetrieveEntitiesRequest targetDaoRetrieveEntitiesRequest) {
    
    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();
      
      if (GrouperUtil.length(this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getEntitySearchAttributes()) == 0) {
        TargetDaoRetrieveEntitiesResponse targetDaoRetrieveEntitiesResponse = this.wrappedDao.retrieveEntities(targetDaoRetrieveEntitiesRequest);
        hasError = logEntities(targetDaoRetrieveEntitiesResponse.getTargetEntities());
        return targetDaoRetrieveEntitiesResponse;
      }
      
      TargetDaoRetrieveEntitiesResponse overallResponse = new TargetDaoRetrieveEntitiesResponse();
      
      List<ProvisioningEntity> targetEntitiesFound = new ArrayList<ProvisioningEntity>();
      
      Set<ProvisioningEntity> entitiesRemainingToFind = new HashSet<ProvisioningEntity>(targetDaoRetrieveEntitiesRequest.getTargetEntities());

      // cycle through search attributes and past values
      int retrieveEntitiesFromCache = 0;
      int retrieveEntitiesFromAlternateSearchAttr = 0;
      int retrieveEntitiesAmbiguousSearchValue = 0;
      boolean first = true;
      
      // GRP-7664: target entities that active grouper entities found, so a grouper entity which is being deleted is not linked to them
      Set<MultiKey> targetKeysOfActive = new HashSet<MultiKey>();

      // active grouper entities first, then the ones being deleted (like the matching id index does), since something
      // deleted and recreated has the same search value.  For each: current value or historical values
      OUTER: for (boolean[] deletedAndCurrentValue : new boolean[][] {{false, true}, {false, false}, {true, true}, {true, false}}) {
        boolean deleted = deletedAndCurrentValue[0];
        boolean currentValue = deletedAndCurrentValue[1];
        if (currentValue) {
          first = true;
        }
      
        for (GrouperProvisioningConfigurationAttribute searchAttribute : this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getEntitySearchAttributes()) {
          String searchAttributeName = searchAttribute.getName();

          Set<Object> searchAttributeValues = new HashSet<Object>();
          // more than one grouper entity can have the same search value, keep all of them so that is not hidden
          Map<String, List<ProvisioningEntity>> searchValueToSearchGrouperTargetEntities = new HashMap<String, List<ProvisioningEntity>>();
          Set<ProvisioningEntity> grouperTargetEntitiesToSearch = new LinkedHashSet<ProvisioningEntity>();
          for (ProvisioningEntity grouperTargetEntity : entitiesRemainingToFind) {
            
            if (deleted != isDeleteEntity(grouperTargetEntity)) {
              continue;
            }
            
            for (ProvisioningUpdatableAttributeAndValue provisioningUpdatableAttributeAndValue : GrouperUtil.nonNull(grouperTargetEntity.getSearchIdAttributeNameToValues())) {

              if (currentValue != provisioningUpdatableAttributeAndValue.getCurrentValue().booleanValue()) {
                continue;
              }
              if (!StringUtils.equals(searchAttributeName, provisioningUpdatableAttributeAndValue.getAttributeName())) {
                continue;
              }

              List<ProvisioningEntity> grouperTargetEntitiesForValue = searchValueToSearchGrouperTargetEntities.get(provisioningUpdatableAttributeAndValue.getCompareValue());
              if (grouperTargetEntitiesForValue == null) {
                grouperTargetEntitiesForValue = new ArrayList<ProvisioningEntity>();
                searchValueToSearchGrouperTargetEntities.put(provisioningUpdatableAttributeAndValue.getCompareValue(), grouperTargetEntitiesForValue);
              }
              if (!grouperTargetEntitiesForValue.contains(grouperTargetEntity)) {
                grouperTargetEntitiesForValue.add(grouperTargetEntity);
              }
              grouperTargetEntitiesToSearch.add(grouperTargetEntity);
              
              searchAttributeValues.add(provisioningUpdatableAttributeAndValue.getAttributeValue());
            }              
          }
          if (searchValueToSearchGrouperTargetEntities.size() > 0) {
            // search based on those
            TargetDaoRetrieveEntitiesRequest targetDaoRetrieveEntitiesRequestNew = new TargetDaoRetrieveEntitiesRequest();
            targetDaoRetrieveEntitiesRequestNew.setIncludeNativeEntity(targetDaoRetrieveEntitiesRequest.isIncludeNativeEntity());
            targetDaoRetrieveEntitiesRequestNew.setIncludeAllMembershipsIfApplicable(targetDaoRetrieveEntitiesRequest.isIncludeAllMembershipsIfApplicable());
            targetDaoRetrieveEntitiesRequestNew.setTargetEntities(new ArrayList<ProvisioningEntity>(grouperTargetEntitiesToSearch));
            targetDaoRetrieveEntitiesRequestNew.setSearchAttribute(searchAttributeName);
            targetDaoRetrieveEntitiesRequestNew.setSearchAttributeValues(searchAttributeValues);
            
            TargetDaoRetrieveEntitiesResponse targetDaoRetrieveEntitiesResponse = this.wrappedDao.retrieveEntities(targetDaoRetrieveEntitiesRequestNew);
            hasError = logEntities(targetDaoRetrieveEntitiesResponse.getTargetEntities()) || hasError;
            
            // GRP-7664: group the retrieved entities by search value first.  If a value matches more than one target entity,
            // or more than one grouper entity, do not link an arbitrary one (a full sync gives a MAT error for that, and
            // the incremental would clear the error and provision the wrong object).  Give the grouper entities a MAT error
            // and leave the ambiguous target entities out of the result so nothing is inserted, updated, or deleted
            Map<String, List<ProvisioningEntity>> searchValueToRetrievedTargetEntities = new LinkedHashMap<String, List<ProvisioningEntity>>();
            for (ProvisioningEntity retrievedTargetEntity : GrouperUtil.nonNull(targetDaoRetrieveEntitiesResponse.getTargetEntities())) {
              Object targetEntityValue = retrievedTargetEntity.retrieveAttributeValue(searchAttributeName);
              if (GrouperUtil.isBlank(targetEntityValue)) {
                targetEntitiesFound.add(retrievedTargetEntity);
                continue;
              }
              String targetEntityValueString = this.getGrouperProvisioner().retrieveGrouperProvisioningCompare().attributeValueForCompareEntity(
                  searchAttributeName, targetEntityValue);
              List<ProvisioningEntity> retrievedTargetEntitiesForValue = searchValueToRetrievedTargetEntities.get(targetEntityValueString);
              if (retrievedTargetEntitiesForValue == null) {
                retrievedTargetEntitiesForValue = new ArrayList<ProvisioningEntity>();
                searchValueToRetrievedTargetEntities.put(targetEntityValueString, retrievedTargetEntitiesForValue);
              }
              retrievedTargetEntitiesForValue.add(retrievedTargetEntity);
            }

            // pluck each one out from the remaining entities to find
            for (String targetEntityValueString : searchValueToRetrievedTargetEntities.keySet()) {
              List<ProvisioningEntity> retrievedTargetEntitiesForValue = searchValueToRetrievedTargetEntities.get(targetEntityValueString);
              List<ProvisioningEntity> grouperTargetEntitiesForValue = searchValueToSearchGrouperTargetEntities.get(targetEntityValueString);
              if (GrouperUtil.length(grouperTargetEntitiesForValue) == 0) {
                targetEntitiesFound.addAll(retrievedTargetEntitiesForValue);
                continue;
              }
              if (deleted) {
                // an active grouper entity has this target entity (or conflicts on it), so the one being deleted cannot have it.
                // Keep looking for the one being deleted, its own target entity might be found by another attribute
                Iterator<ProvisioningEntity> iterator = retrievedTargetEntitiesForValue.iterator();
                while (iterator.hasNext()) {
                  if (!Collections.disjoint(targetKeysOfActive, targetKeysEntity(iterator.next(), searchAttributeName, targetEntityValueString))) {
                    iterator.remove();
                  }
                }
                if (retrievedTargetEntitiesForValue.size() == 0) {
                  continue;
                }
              } else {
                for (ProvisioningEntity retrievedTargetEntity : retrievedTargetEntitiesForValue) {
                  targetKeysOfActive.addAll(targetKeysEntity(retrievedTargetEntity, searchAttributeName, targetEntityValueString));
                }
              }
              entitiesRemainingToFind.removeAll(grouperTargetEntitiesForValue);

              if (retrievedTargetEntitiesForValue.size() > 1 || grouperTargetEntitiesForValue.size() > 1) {
                String errorMessage = "Search attribute " + searchAttributeName + " value '" + targetEntityValueString + "' matches "
                    + retrievedTargetEntitiesForValue.size() + " target entities and " + grouperTargetEntitiesForValue.size() + " grouper entities, not linking";
                boolean assignedError = false;
                for (ProvisioningEntity grouperTargetEntity : grouperTargetEntitiesForValue) {
                  if (assignEntityMatchError(grouperTargetEntity, errorMessage)) {
                    assignedError = true;
                  }
                }
                // without a wrapper there is nothing to protect (e.g. retrieveEntitiesBySearchValues), return the data like before
                if (!assignedError) {
                  targetEntitiesFound.addAll(retrievedTargetEntitiesForValue);
                }
                retrieveEntitiesAmbiguousSearchValue++;
                continue;
              }

              ProvisioningEntity retrievedTargetEntity = retrievedTargetEntitiesForValue.get(0);
              ProvisioningEntity grouperTargetEntity = grouperTargetEntitiesForValue.get(0);
              targetEntitiesFound.add(retrievedTargetEntity);
              if (!currentValue) {
                retrieveEntitiesFromCache++;
              } else if (!first) {
                retrieveEntitiesFromAlternateSearchAttr++;
              }
              ProvisioningEntityWrapper provisioningEntityWrapper = grouperTargetEntity.getProvisioningEntityWrapper();
              if (provisioningEntityWrapper != null) {
                // if its not null, we should not mess up the object model...
                if (provisioningEntityWrapper.getTargetProvisioningEntity() == null) {
                  provisioningEntityWrapper.setTargetProvisioningEntity(retrievedTargetEntity);
                  retrievedTargetEntity.setProvisioningEntityWrapper(provisioningEntityWrapper);
                  if (targetDaoRetrieveEntitiesResponse.getTargetEntityToTargetNativeEntity() != null) {
                    provisioningEntityWrapper.setTargetNativeEntity(targetDaoRetrieveEntitiesResponse
                        .getTargetEntityToTargetNativeEntity().get(retrievedTargetEntity));
                  }
                }
              }
            }
          }
          if (entitiesRemainingToFind.size() == 0) {
            break OUTER;
          }
        }
        first = false;
      }
      
      if (retrieveEntitiesFromAlternateSearchAttr > 0) {
        Integer oldCount = GrouperUtil.defaultIfNull((Integer)this.getGrouperProvisioner().getDebugMap().get("retrieveEntitiesFromAlternateSearchAttr"), 0);
        this.getGrouperProvisioner().getDebugMap().put("retrieveEntitiesFromAlternateSearchAttr", oldCount + retrieveEntitiesFromAlternateSearchAttr);
      }
      if (retrieveEntitiesFromCache > 0) {
        Integer oldCount = GrouperUtil.defaultIfNull((Integer)this.getGrouperProvisioner().getDebugMap().get("retrieveEntitiesFromCache"), 0);
        this.getGrouperProvisioner().getDebugMap().put("retrieveEntitiesFromCache", oldCount + retrieveEntitiesFromCache);
      }
      if (retrieveEntitiesAmbiguousSearchValue > 0) {
        Integer oldCount = GrouperUtil.defaultIfNull((Integer)this.getGrouperProvisioner().getDebugMap().get("retrieveEntitiesAmbiguousSearchValue"), 0);
        this.getGrouperProvisioner().getDebugMap().put("retrieveEntitiesAmbiguousSearchValue", oldCount + retrieveEntitiesAmbiguousSearchValue);
      }
      overallResponse.setTargetEntities(targetEntitiesFound);
      return overallResponse;
    } catch (RuntimeException e) {
      hasError = true;
      throw e;
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "retrieveEntities");
    }

  }

  /**
   * GRP-7664: see if a grouper group is being deleted from the target
   * @param grouperTargetGroup
   * @return true if being deleted, false if active or if there is no wrapper
   */
  private boolean isDeleteGroup(ProvisioningGroup grouperTargetGroup) {
    ProvisioningGroupWrapper provisioningGroupWrapper = grouperTargetGroup.getProvisioningGroupWrapper();
    return provisioningGroupWrapper != null && provisioningGroupWrapper.getProvisioningStateGroup().isDelete();
  }

  /**
   * GRP-7664: identify a target group, since each search returns a new object.  Two retrieved objects are the same target group
   * if they share a key: the value they were found by, or the values of all the search attributes (an attribute which is
   * not selected is only there when it is the one searched on, so those are not used)
   * @param targetGroup
   * @param searchAttributeName attribute the target group was found by
   * @param searchValue value the target group was found by
   * @return the keys
   */
  private Set<MultiKey> targetKeysGroup(ProvisioningGroup targetGroup, String searchAttributeName, String searchValue) {
    Set<MultiKey> result = new HashSet<MultiKey>();
    result.add(new MultiKey(new Object[] {"searchValue", searchAttributeName, searchValue}));
    
    boolean hasValue = false;
    List<Object> values = new ArrayList<Object>();
    values.add("allSearchValues");
    for (GrouperProvisioningConfigurationAttribute searchAttribute : this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getGroupSearchAttributes()) {
      Object value = searchAttribute.isSelect() ? targetGroup.retrieveAttributeValue(searchAttribute.getName()) : null;
      if (GrouperUtil.isBlank(value)) {
        values.add(null);
        continue;
      }
      hasValue = true;
      values.add(this.getGrouperProvisioner().retrieveGrouperProvisioningCompare().attributeValueForCompareGroup(searchAttribute.getName(), value));
    }
    if (hasValue) {
      result.add(new MultiKey(values.toArray()));
    }
    return result;
  }

  /**
   * GRP-7664: see if a grouper entity is being deleted from the target
   * @param grouperTargetEntity
   * @return true if being deleted, false if active or if there is no wrapper
   */
  private boolean isDeleteEntity(ProvisioningEntity grouperTargetEntity) {
    ProvisioningEntityWrapper provisioningEntityWrapper = grouperTargetEntity.getProvisioningEntityWrapper();
    return provisioningEntityWrapper != null && provisioningEntityWrapper.getProvisioningStateEntity().isDelete();
  }

  /**
   * GRP-7664: identify a target entity, since each search returns a new object.  Two retrieved objects are the same target entity
   * if they share a key: the value they were found by, or the values of all the search attributes (an attribute which is
   * not selected is only there when it is the one searched on, so those are not used)
   * @param targetEntity
   * @param searchAttributeName attribute the target entity was found by
   * @param searchValue value the target entity was found by
   * @return the keys
   */
  private Set<MultiKey> targetKeysEntity(ProvisioningEntity targetEntity, String searchAttributeName, String searchValue) {
    Set<MultiKey> result = new HashSet<MultiKey>();
    result.add(new MultiKey(new Object[] {"searchValue", searchAttributeName, searchValue}));
    
    boolean hasValue = false;
    List<Object> values = new ArrayList<Object>();
    values.add("allSearchValues");
    for (GrouperProvisioningConfigurationAttribute searchAttribute : this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getEntitySearchAttributes()) {
      Object value = searchAttribute.isSelect() ? targetEntity.retrieveAttributeValue(searchAttribute.getName()) : null;
      if (GrouperUtil.isBlank(value)) {
        values.add(null);
        continue;
      }
      hasValue = true;
      values.add(this.getGrouperProvisioner().retrieveGrouperProvisioningCompare().attributeValueForCompareEntity(searchAttribute.getName(), value));
    }
    if (hasValue) {
      result.add(new MultiKey(values.toArray()));
    }
    return result;
  }

  /**
   * GRP-7664: a search value matched more than one target group or more than one grouper group.  Assign a MAT error
   * to the grouper group (like the matching id index does in a full sync) so it is not inserted, updated, or linked
   * @param grouperTargetGroup
   * @param errorMessage
   * @return true if there was a wrapper to assign the error to
   */
  private boolean assignGroupMatchError(ProvisioningGroup grouperTargetGroup, String errorMessage) {
    ProvisioningGroupWrapper provisioningGroupWrapper = grouperTargetGroup.getProvisioningGroupWrapper();
    if (provisioningGroupWrapper == null) {
      return false;
    }
    if (provisioningGroupWrapper.getGcGrouperSyncGroup() != null) {
      this.getGrouperProvisioner().retrieveGrouperProvisioningValidation().assignGroupError(provisioningGroupWrapper, GcGrouperSyncErrorCode.MAT, errorMessage);
    } else if (provisioningGroupWrapper.getErrorCode() == null) {
      provisioningGroupWrapper.setErrorCode(GcGrouperSyncErrorCode.MAT);
    }
    return true;
  }

  /**
   * GRP-7664: a search value matched more than one target entity or more than one grouper entity.  Assign a MAT error
   * to the grouper entity (like the matching id index does in a full sync) so it is not inserted, updated, or linked
   * @param grouperTargetEntity
   * @param errorMessage
   * @return true if there was a wrapper to assign the error to
   */
  private boolean assignEntityMatchError(ProvisioningEntity grouperTargetEntity, String errorMessage) {
    ProvisioningEntityWrapper provisioningEntityWrapper = grouperTargetEntity.getProvisioningEntityWrapper();
    if (provisioningEntityWrapper == null) {
      return false;
    }
    if (provisioningEntityWrapper.getGcGrouperSyncMember() != null) {
      this.getGrouperProvisioner().retrieveGrouperProvisioningValidation().assignEntityError(provisioningEntityWrapper, GcGrouperSyncErrorCode.MAT, errorMessage);
    } else if (provisioningEntityWrapper.getErrorCode() == null) {
      provisioningEntityWrapper.setErrorCode(GcGrouperSyncErrorCode.MAT);
    }
    return true;
  }

  /**
   * retrieve entities based on search values. Use preferred search attribute or the first search attribute.
   * for e.g. if the user has owners metadata and listing values, look up entities based on those values
   * @param searchValues
   * @return
   */
  public TargetDaoRetrieveEntitiesByValuesResponse retrieveEntitiesBySearchValues(TargetDaoRetrieveEntitiesByValuesRequest targetDaoRetrieveEntitiesByValuesRequest) {
    
    
    String searchAttributeName = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getSearchAttributeNameToRetrieveEntities();
    
    if (StringUtils.isBlank(searchAttributeName)) {
      List<GrouperProvisioningConfigurationAttribute> entitySearchAttributes = this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getEntitySearchAttributes();
      searchAttributeName = entitySearchAttributes.get(0).getName();
    }
  
    Set<Object> searchValues = targetDaoRetrieveEntitiesByValuesRequest.getSearchValues();
    
    List<ProvisioningEntity> entitiesToSearch = new ArrayList<>();
    for (Object searchValue: GrouperUtil.nonNull(searchValues)) {
      ProvisioningEntity targetEntity = new ProvisioningEntity(false);
      targetEntity.assignAttributeValue(searchAttributeName, searchValue);
      
      ProvisioningUpdatableAttributeAndValue provisioningUpdatableAttributeAndValue = 
          new ProvisioningUpdatableAttributeAndValue(this.getGrouperProvisioner(), searchAttributeName, searchValue,
              GrouperProvisioningConfigurationAttributeType.entity);
      provisioningUpdatableAttributeAndValue.setCurrentValue(true);
      
      List<ProvisioningUpdatableAttributeAndValue> provisioningUpdatableAttributeAndValues = new ArrayList<>(1);
      provisioningUpdatableAttributeAndValues.add(provisioningUpdatableAttributeAndValue);
      
      targetEntity.setSearchIdAttributeNameToValues(provisioningUpdatableAttributeAndValues);
      entitiesToSearch.add(targetEntity);
    }
    
 
    TargetDaoRetrieveEntitiesRequest targetDaoRetrieveEntitiesRequest = new TargetDaoRetrieveEntitiesRequest();
    targetDaoRetrieveEntitiesRequest.setTargetEntities(entitiesToSearch);
    targetDaoRetrieveEntitiesRequest.setIncludeAllMembershipsIfApplicable(false);
    TargetDaoRetrieveEntitiesResponse targetDaoRetrieveEntitiesResponse = this.getGrouperProvisioner().retrieveGrouperProvisioningTargetDaoAdapter().retrieveEntities(
        targetDaoRetrieveEntitiesRequest);
    
    TargetDaoRetrieveEntitiesByValuesResponse byValuesResponse = new TargetDaoRetrieveEntitiesByValuesResponse();
    Map<Object, ProvisioningEntity> searchValueToTargetEntity = new HashMap<>();
    
    for (ProvisioningEntity provisioningEntity : GrouperUtil.nonNull(targetDaoRetrieveEntitiesResponse.getTargetEntities())) {
      Object value = provisioningEntity.retrieveAttributeValue(searchAttributeName);
      if (searchValues.contains(value)) {
        searchValueToTargetEntity.put(value, provisioningEntity);
      }
    }
    
    byValuesResponse.setSearchValueToTargetEntity(searchValueToTargetEntity);
    
    return byValuesResponse;
  }

  @Override
  public TargetDaoRetrieveEntitiesResponse retrieveEntities(
      TargetDaoRetrieveEntitiesRequest targetDaoRetrieveEntitiesRequest) {
    
    if (!targetDaoRetrieveEntitiesRequest.isIncludeNativeEntity()) {
      if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningType() == GrouperProvisioningType.fullProvisionFull
          && this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().isLoadEntitiesToGrouperTable()) {
        targetDaoRetrieveEntitiesRequest.setIncludeNativeEntity(true);
      }
    }
    
    List<ProvisioningEntity> targetEntities = new ArrayList<ProvisioningEntity>(GrouperUtil.nonNull(targetDaoRetrieveEntitiesRequest.getTargetEntities()));
    TargetDaoRetrieveEntitiesResponse targetDaoRetrieveEntitiesResponse = new TargetDaoRetrieveEntitiesResponse();
    
    if (GrouperUtil.length(targetEntities) == 0) {
      return targetDaoRetrieveEntitiesResponse;
    }
    List<GrouperCallable<Void>> grouperCallables = new ArrayList<GrouperCallable<Void>>();
    
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveEntities(), false)) {
      
      int batchSize = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getProvisionerBatchingRetrieveEntities();
      int numberOfBatches = GrouperUtil.batchNumberOfBatches(targetEntities, batchSize, true);

      final TargetProgressLabel progressLabel = new TargetProgressLabel("retrieving users", GrouperUtil.length(targetEntities));

      for (int i=0;i<numberOfBatches;i++) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        final List<ProvisioningEntity> batchTargetEntities = GrouperUtil.batchList(targetEntities, batchSize, i);
        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("retrieveEntities_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

          @Override
          public Void callLogic() {
            TargetDaoRetrieveEntitiesRequest targetDaoRetrieveEntitiesRequestLocal = new TargetDaoRetrieveEntitiesRequest();
            targetDaoRetrieveEntitiesRequestLocal.setIncludeAllMembershipsIfApplicable(targetDaoRetrieveEntitiesRequest.isIncludeAllMembershipsIfApplicable());
            targetDaoRetrieveEntitiesRequestLocal.setIncludeNativeEntity(targetDaoRetrieveEntitiesRequest.isIncludeNativeEntity());
            targetDaoRetrieveEntitiesRequestLocal.setTargetEntities(batchTargetEntities);
            TargetDaoRetrieveEntitiesResponse targetDaoRetrieveEntitiesResponseLocal = retrieveEntitiesHelper(targetDaoRetrieveEntitiesRequestLocal);
            synchronized(targetDaoRetrieveEntitiesResponse) {
              if (targetDaoRetrieveEntitiesResponse.getTargetEntities() == null) {
                targetDaoRetrieveEntitiesResponse.setTargetEntities(new ArrayList<ProvisioningEntity>());
              }
              if (targetDaoRetrieveEntitiesResponse.getTargetEntityToTargetNativeEntity() == null) {
                targetDaoRetrieveEntitiesResponse.setTargetEntityToTargetNativeEntity(new HashMap<ProvisioningEntity,Object>());
              }
              targetDaoRetrieveEntitiesResponse.getTargetEntities().addAll(GrouperUtil.nonNull(targetDaoRetrieveEntitiesResponseLocal.getTargetEntities()));
              targetDaoRetrieveEntitiesResponse.getTargetEntityToTargetNativeEntity().putAll(GrouperUtil.nonNull(targetDaoRetrieveEntitiesResponseLocal.getTargetEntityToTargetNativeEntity()));
            }
            progressLabel.batchCompleted(GrouperUtil.length(batchTargetEntities));
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanRetrieveEntity(), false)) {

      for (ProvisioningEntity targetEntity : targetEntities) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("retrieveEntity_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {
  
          @Override
          public Void callLogic() {
            
            TargetDaoRetrieveEntityRequest targetDaoRetrieveEntityRequestLocal = new TargetDaoRetrieveEntityRequest();
            targetDaoRetrieveEntityRequestLocal.setIncludeAllMembershipsIfApplicable(targetDaoRetrieveEntitiesRequest.isIncludeAllMembershipsIfApplicable());
            targetDaoRetrieveEntityRequestLocal.setIncludeNativeEntity(targetDaoRetrieveEntitiesRequest.isIncludeNativeEntity());
            targetDaoRetrieveEntityRequestLocal.setTargetEntity(targetEntity);
            TargetDaoRetrieveEntityResponse targetDaoRetrieveEntityResponseLocal = retrieveEntityHelper(targetDaoRetrieveEntityRequestLocal);
            synchronized(targetDaoRetrieveEntitiesResponse) {
              if (targetDaoRetrieveEntitiesResponse.getTargetEntities() == null) {
                targetDaoRetrieveEntitiesResponse.setTargetEntities(new ArrayList<ProvisioningEntity>());
              }
              if (targetDaoRetrieveEntitiesResponse.getTargetEntityToTargetNativeEntity() == null) {
                targetDaoRetrieveEntitiesResponse.setTargetEntityToTargetNativeEntity(new HashMap<ProvisioningEntity,Object>());
              }
              if (targetDaoRetrieveEntityResponseLocal.getTargetEntity() != null) {
                targetDaoRetrieveEntitiesResponse.getTargetEntities().add(targetDaoRetrieveEntityResponseLocal.getTargetEntity());
                if (targetDaoRetrieveEntityResponseLocal.getTargetNativeEntity() != null) {
                  targetDaoRetrieveEntitiesResponse.getTargetEntityToTargetNativeEntity().put(targetDaoRetrieveEntityResponseLocal.getTargetEntity(), targetDaoRetrieveEntityResponseLocal.getTargetNativeEntity());
                }
              }
            }
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else {

      throw new RuntimeException("Dao cannot retrieve entity or entities");
    }
    
    GrouperUtil.executorServiceSubmit(this.getGrouperProvisioner().retrieveExecutorService(), grouperCallables);
    
    Set<ProvisioningEntityWrapper> provisioningEntityWrappersSuccessfullyRetrieved = new HashSet<ProvisioningEntityWrapper>();
    for (ProvisioningEntity targetEntity : GrouperUtil.nonNull(targetDaoRetrieveEntitiesResponse.getTargetEntities())) { 
      if (targetEntity.getProvisioningEntityWrapper() != null) {
        provisioningEntityWrappersSuccessfullyRetrieved.add(targetEntity.getProvisioningEntityWrapper());
      }
    }
    
    for (ProvisioningEntity provisioningEntity : targetDaoRetrieveEntitiesRequest.getTargetEntities()) {
      if (provisioningEntity.getProvisioningEntityWrapper() != null) {        
        provisioningEntity.getProvisioningEntityWrapper().getProvisioningStateEntity().setSelectResultProcessed(true);
      }
    }

    // update the cache
    this.getGrouperProvisioner().retrieveGrouperProvisioningLinkLogic().updateEntityLink(provisioningEntityWrappersSuccessfullyRetrieved, false);
    
    return targetDaoRetrieveEntitiesResponse;

  }

  /**
   * @param targetDaoRetrieveGroupRequest 
   * @return result
   * 
   */
  public TargetDaoRetrieveGroupResponse retrieveGroupHelper(
      TargetDaoRetrieveGroupRequest targetDaoRetrieveGroupRequest) {
    
    boolean hasError = false;
    boolean commandLogStarted = false;
    int retrieveGroupsFromCache = 0;
    int retrieveGroupsFromAlternateSearchAttr = 0;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();
      
      if (GrouperUtil.length(this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getGroupSearchAttributes()) == 0) {

        TargetDaoRetrieveGroupResponse targetDaoRetrieveGroupResponse = this.wrappedDao.retrieveGroup(targetDaoRetrieveGroupRequest);
        hasError = logGroup(targetDaoRetrieveGroupRequest.getTargetGroup());
        return targetDaoRetrieveGroupResponse;
      }
      
      TargetDaoRetrieveGroupResponse targetDaoRetrieveGroupResponse = new TargetDaoRetrieveGroupResponse();
      
      // cycle through search attributes and past values
      boolean first = true;
      // current value or historical values
      for (boolean currentValue : new boolean[] {true, false}) {
      
        for (GrouperProvisioningConfigurationAttribute searchAttribute : this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getGroupSearchAttributes()) {
          String searchAttributeName = searchAttribute.getName();

          for (ProvisioningUpdatableAttributeAndValue provisioningUpdatableAttributeAndValue : GrouperUtil.nonNull(targetDaoRetrieveGroupRequest.getTargetGroup().getSearchIdAttributeNameToValues())) {
            if (currentValue != provisioningUpdatableAttributeAndValue.getCurrentValue().booleanValue()) {
              continue;
            }
            if (!StringUtils.equals(searchAttributeName, provisioningUpdatableAttributeAndValue.getAttributeName())) {
              continue;
            }
            // search based on those
            TargetDaoRetrieveGroupRequest targetDaoRetrieveGroupRequestNew = new TargetDaoRetrieveGroupRequest();
            targetDaoRetrieveGroupRequestNew.setIncludeAllMembershipsIfApplicable(targetDaoRetrieveGroupRequest.isIncludeAllMembershipsIfApplicable());
            targetDaoRetrieveGroupRequestNew.setTargetGroup(targetDaoRetrieveGroupRequest.getTargetGroup());
            targetDaoRetrieveGroupRequestNew.setSearchAttribute(searchAttributeName);
            targetDaoRetrieveGroupRequestNew.setSearchAttributeValue(provisioningUpdatableAttributeAndValue.getAttributeValue());
            
            targetDaoRetrieveGroupResponse = this.wrappedDao.retrieveGroup(targetDaoRetrieveGroupRequestNew);
            if (targetDaoRetrieveGroupResponse.getTargetGroup() != null) {
              if (!currentValue) {
                retrieveGroupsFromCache++;
              } else if (!first) {
                retrieveGroupsFromAlternateSearchAttr++;
              }
              hasError = logGroup(targetDaoRetrieveGroupResponse.getTargetGroup()) || hasError;
              ProvisioningGroupWrapper provisioningGroupWrapper = targetDaoRetrieveGroupRequest.getTargetGroup().getProvisioningGroupWrapper();
              if (provisioningGroupWrapper != null) {
                // if its not null, we should not mess up the object model...
                if (provisioningGroupWrapper.getTargetProvisioningGroup() == null) {
                  // if its not null, we should not mess up the object model...
                  if (provisioningGroupWrapper.getTargetProvisioningGroup() == null) {
                    provisioningGroupWrapper.setTargetProvisioningGroup(targetDaoRetrieveGroupResponse.getTargetGroup());
                    targetDaoRetrieveGroupResponse.getTargetGroup().setProvisioningGroupWrapper(provisioningGroupWrapper);
                    provisioningGroupWrapper.setTargetNativeGroup(targetDaoRetrieveGroupResponse.getTargetNativeGroup());
                  }                    
                }
              }
              return targetDaoRetrieveGroupResponse;
            }
          }
        }
        first = false;
      }
      
      return targetDaoRetrieveGroupResponse;
    } catch (RuntimeException e) {
      hasError = true;
      throw e;
    } finally {
      if (retrieveGroupsFromAlternateSearchAttr > 0) {
        Integer oldCount = GrouperUtil.defaultIfNull((Integer)this.getGrouperProvisioner().getDebugMap().get("retrieveGroupsFromAlternateSearchAttr"), 0);
        this.getGrouperProvisioner().getDebugMap().put("retrieveGroupsFromAlternateSearchAttr", oldCount + retrieveGroupsFromAlternateSearchAttr);
      }
      if (retrieveGroupsFromCache > 0) {
        Integer oldCount = GrouperUtil.defaultIfNull((Integer)this.getGrouperProvisioner().getDebugMap().get("retrieveGroupsFromCache"), 0);
        this.getGrouperProvisioner().getDebugMap().put("retrieveGroupsFromCache", oldCount + retrieveGroupsFromCache);
      }
      commandLogFinallyBlock(commandLogStarted, hasError, "retrieveGroups");
    }

  }
  
  @Override
  public TargetDaoRetrieveGroupResponse retrieveGroup(
      TargetDaoRetrieveGroupRequest targetDaoRetrieveGroupRequest) {
    
    throw new RuntimeException("Dont call this, call the plural");

  }

  /**
   * 
   * @param targetDaoRetrieveEntityRequest
   */
  private TargetDaoRetrieveEntityResponse retrieveEntityHelper(TargetDaoRetrieveEntityRequest targetDaoRetrieveEntityRequest) {
    
    boolean hasError = false;
    boolean commandLogStarted = false;
    int retrieveEntitiesFromCache = 0;
    int retrieveEntitiesFromAlternateSearchAttr = 0;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();

      if (GrouperUtil.length(this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getEntitySearchAttributes()) == 0) {

        TargetDaoRetrieveEntityResponse targetDaoRetrieveEntityResponse = this.wrappedDao.retrieveEntity(targetDaoRetrieveEntityRequest);
        hasError = logEntity(targetDaoRetrieveEntityRequest.getTargetEntity());
        return targetDaoRetrieveEntityResponse;
      }
      
      TargetDaoRetrieveEntityResponse targetDaoRetrieveEntityResponse = new TargetDaoRetrieveEntityResponse();
      
      // cycle through search attributes and past values
      boolean first = true;
      // current value or historical values
      for (boolean currentValue : new boolean[] {true, false}) {
      
        for (GrouperProvisioningConfigurationAttribute searchAttribute : this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().getEntitySearchAttributes()) {
          String searchAttributeName = searchAttribute.getName();

          for (ProvisioningUpdatableAttributeAndValue provisioningUpdatableAttributeAndValue : GrouperUtil.nonNull(targetDaoRetrieveEntityRequest.getTargetEntity().getSearchIdAttributeNameToValues())) {
            if (currentValue != provisioningUpdatableAttributeAndValue.getCurrentValue().booleanValue()) {
              continue;
            }
            if (!StringUtils.equals(searchAttributeName, provisioningUpdatableAttributeAndValue.getAttributeName())) {
              continue;
            }
            // search based on those
            TargetDaoRetrieveEntityRequest targetDaoRetrieveEntityRequestNew = new TargetDaoRetrieveEntityRequest();
            targetDaoRetrieveEntityRequestNew.setIncludeAllMembershipsIfApplicable(targetDaoRetrieveEntityRequest.isIncludeAllMembershipsIfApplicable());
            targetDaoRetrieveEntityRequestNew.setIncludeNativeEntity(targetDaoRetrieveEntityRequest.isIncludeNativeEntity());
            targetDaoRetrieveEntityRequestNew.setTargetEntity(targetDaoRetrieveEntityRequest.getTargetEntity());
            targetDaoRetrieveEntityRequestNew.setSearchAttribute(searchAttributeName);
            targetDaoRetrieveEntityRequestNew.setSearchAttributeValue(provisioningUpdatableAttributeAndValue.getAttributeValue());
            
            targetDaoRetrieveEntityResponse = this.wrappedDao.retrieveEntity(targetDaoRetrieveEntityRequestNew);
            if (targetDaoRetrieveEntityResponse.getTargetEntity() != null) {
              if (!currentValue) {
                retrieveEntitiesFromCache++;
              } else if (!first) {
                retrieveEntitiesFromAlternateSearchAttr++;
              }
              hasError = logEntity(targetDaoRetrieveEntityResponse.getTargetEntity()) || hasError;
              ProvisioningEntityWrapper provisioningEntityWrapper = targetDaoRetrieveEntityRequest.getTargetEntity().getProvisioningEntityWrapper();
              if (provisioningEntityWrapper != null) {
                // if its not null, we should not mess up the object model...
                if (provisioningEntityWrapper.getTargetProvisioningEntity() == null) {
                  provisioningEntityWrapper.setTargetProvisioningEntity(targetDaoRetrieveEntityResponse.getTargetEntity());
                  targetDaoRetrieveEntityResponse.getTargetEntity().setProvisioningEntityWrapper(provisioningEntityWrapper);
                  provisioningEntityWrapper.setTargetNativeEntity(targetDaoRetrieveEntityResponse.getTargetNativeEntity());
                }
              }
              return targetDaoRetrieveEntityResponse;
            }
          }
        }
        first = false;
      }
      
      return targetDaoRetrieveEntityResponse;
    } catch (RuntimeException e) {
      hasError = true;
      throw e;
    } finally {
      if (retrieveEntitiesFromAlternateSearchAttr > 0) {
        Integer oldCount = GrouperUtil.defaultIfNull((Integer)this.getGrouperProvisioner().getDebugMap().get("retrieveEntitiesFromAlternateSearchAttr"), 0);
        this.getGrouperProvisioner().getDebugMap().put("retrieveEntitiesFromAlternateSearchAttr", oldCount + retrieveEntitiesFromAlternateSearchAttr);
      }
      if (retrieveEntitiesFromCache > 0) {
        Integer oldCount = GrouperUtil.defaultIfNull((Integer)this.getGrouperProvisioner().getDebugMap().get("retrieveEntitiesFromCache"), 0);
        this.getGrouperProvisioner().getDebugMap().put("retrieveEntitiesFromCache", oldCount + retrieveEntitiesFromCache);
      }
      commandLogFinallyBlock(commandLogStarted, hasError, "retrieveEntities");
    }
    
  }

  @Override
  public TargetDaoRetrieveEntityResponse retrieveEntity(
      TargetDaoRetrieveEntityRequest targetDaoRetrieveEntityRequest) {
    
    throw new RuntimeException("Dont call this, call the plural");

  }

  /**
   * 
   * @param targetDaoRetrieveMembershipRequest
   * @return response
   */
  public TargetDaoRetrieveMembershipResponse retrieveMembershipHelper(
      TargetDaoRetrieveMembershipRequest targetDaoRetrieveMembershipRequest) {

    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();

      TargetDaoRetrieveMembershipResponse targetDaoRetrieveMembershipResponse = this.wrappedDao.retrieveMembership(targetDaoRetrieveMembershipRequest);
      hasError = logObject(targetDaoRetrieveMembershipResponse.getTargetMembership());
      return targetDaoRetrieveMembershipResponse;
    } catch (RuntimeException e) {
      hasError = true;
      throw e;
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "retrieveMembership");
    }
    
  }

  @Override
  public TargetDaoRetrieveMembershipResponse retrieveMembership(
      TargetDaoRetrieveMembershipRequest targetDaoRetrieveMembershipRequest) {
    
    throw new RuntimeException("Dont call this, call the plural");

  }

  public TargetDaoUpdateGroupResponse updateGroupHelper(
      TargetDaoUpdateGroupRequest targetDaoUpdateGroupRequest) {
    ProvisioningGroup targetGroup = targetDaoUpdateGroupRequest.getTargetGroup();

    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();

      TargetDaoUpdateGroupResponse targetDaoUpdateGroupResponse = this.wrappedDao.updateGroup(targetDaoUpdateGroupRequest);
      hasError = logGroup(targetGroup);
      if (targetGroup.getProvisioned() == null) {
        throw new RuntimeException("Dao did not set updated group as provisioned: " + this.wrappedDao);
      }

      return targetDaoUpdateGroupResponse;
    } catch (RuntimeException e) {
      GrouperUtil.injectInException(e, targetGroup.toString());
      hasError = true;

      if (this.getGrouperProvisioner().retrieveGrouperProvisioningLog().shouldLogError("groupUpdate")) {
        logError(this.getGrouperProvisioner().retrieveGrouperProvisioningLog().prefixLogLinesWithInstanceId(
            "Error updating group " + GrouperUtil.getFullStackTrace(e)));
      }

      if (targetGroup.getProvisioned() == null) {
        targetGroup.setProvisioned(false);
      }
      if (targetGroup.getException() == null) {
        targetGroup.setException(e);
      }
      
      setExceptionForMembershipsWhenGroupOrEntityAttributes(null, targetGroup, e);
      
      logGroup(targetGroup);
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "updateGroup");
    }
    return null;
  }

  @Override
  public TargetDaoUpdateGroupResponse updateGroup(
      TargetDaoUpdateGroupRequest targetDaoUpdateGroupRequest) {
    
    throw new RuntimeException("Dont call this, call the plural");

    
  }


  public TargetDaoInsertGroupsResponse insertGroupsHelper(
      TargetDaoInsertGroupsRequest targetDaoInsertGroupsRequest) {
    
    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();

      TargetDaoInsertGroupsResponse targetDaoInsertGroupsResponse = this.wrappedDao.insertGroups(targetDaoInsertGroupsRequest);
      hasError = logGroups(targetDaoInsertGroupsRequest.getTargetGroups());
      
      for (ProvisioningGroup provisioningGroup : targetDaoInsertGroupsRequest.getTargetGroups()) { 
        if (provisioningGroup.getProvisioned() == null) {
          throw new RuntimeException("Dao did not set inserted group as provisioned: " + this.wrappedDao);
        }
      }
      
      return targetDaoInsertGroupsResponse;
    } catch (RuntimeException e) {
      hasError = true;

      boolean first = true;
      for (ProvisioningGroup targetGroup : targetDaoInsertGroupsRequest.getTargetGroups()) { 
        if(first) {
          if (this.getGrouperProvisioner().retrieveGrouperProvisioningLog().shouldLogError("groupInsert")) {
            logError(this.getGrouperProvisioner().retrieveGrouperProvisioningLog().prefixLogLinesWithInstanceId(
                "Error inserting groups, e.g. " + (targetGroup == null ? null : targetGroup.toString()) + "\n" + GrouperUtil.getFullStackTrace(e)));
          }
        }
        first = false;

        if (targetGroup.getProvisioned() == null) {
          targetGroup.setProvisioned(false);
        }
        if (targetGroup.getException() == null) {
          targetGroup.setException(e);
        }
      }
      logGroups(targetDaoInsertGroupsRequest.getTargetGroups());
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "insertGroups");
    }
    return null;
  }

  @Override
  public TargetDaoInsertGroupsResponse insertGroups(
      TargetDaoInsertGroupsRequest targetDaoInsertGroupsRequest) {
    
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()
        || GrouperUtil.length(targetDaoInsertGroupsRequest.getTargetGroups()) == 0) {
      return new TargetDaoInsertGroupsResponse();
    }
    List<ProvisioningGroup> targetGroups = targetDaoInsertGroupsRequest.getTargetGroups();
    List<GrouperCallable<Void>> grouperCallables = new ArrayList<GrouperCallable<Void>>();
    
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanInsertGroups(), false)) {
      
      int batchSize = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getProvisionerBatchingInsertGroups();
      int numberOfBatches = GrouperUtil.batchNumberOfBatches(targetGroups, batchSize, true);

      final TargetProgressLabel progressLabel = new TargetProgressLabel("inserting groups", GrouperUtil.length(targetGroups));

      for (int i=0;i<numberOfBatches;i++) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        final List<ProvisioningGroup> batchTargetGroups = GrouperUtil.batchList(targetGroups, batchSize, i);
        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("insertGroups_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

          @Override
          public Void callLogic() {
            TargetDaoInsertGroupsRequest targetDaoInsertGroupsRequestLocal = new TargetDaoInsertGroupsRequest();
            targetDaoInsertGroupsRequestLocal.setTargetGroups(batchTargetGroups);
            insertGroupsHelper(targetDaoInsertGroupsRequestLocal);
            progressLabel.batchCompleted(GrouperUtil.length(batchTargetGroups));
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanInsertGroup(), false)) {

      for (ProvisioningGroup targetGroup : targetGroups) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("insertGroup_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {
  
          @Override
          public Void callLogic() {
            
            insertGroupHelper(targetGroup);
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else {

      throw new RuntimeException("Dao cannot insert group or groups");
    }
    
    GrouperUtil.executorServiceSubmit(this.getGrouperProvisioner().retrieveExecutorService(), grouperCallables);
    
    Set<ProvisioningGroupWrapper> provisioningGroupWrappersSuccessfullyInserted = new HashSet<ProvisioningGroupWrapper>();
    for (ProvisioningGroup targetGroup : targetGroups) { 
      if (targetGroup.getProvisioned() != null && targetGroup.getProvisioned()) {
        provisioningGroupWrappersSuccessfullyInserted.add(targetGroup.getProvisioningGroupWrapper());
      }

    }

    // update the cache
    this.getGrouperProvisioner().retrieveGrouperProvisioningLinkLogic().updateGroupLink(provisioningGroupWrappersSuccessfullyInserted, false);
    
    return new TargetDaoInsertGroupsResponse();

  }

  /**
   * 
   */
  @Override
  public TargetDaoDeleteEntityResponse deleteEntity(
      TargetDaoDeleteEntityRequest targetDaoDeleteEntityRequest) {
    
    throw new RuntimeException("Dont call this, call the plural");

  }

  /**
   * 
   * @param targetEntity
   */
  public void deleteEntityHelper(ProvisioningEntity targetEntity) {
    
    TargetDaoDeleteEntityRequest targetDaoDeleteEntityRequest = new TargetDaoDeleteEntityRequest(targetEntity);

    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();
      this.wrappedDao.deleteEntity(targetDaoDeleteEntityRequest);

      if (targetEntity.getProvisioned() == null) {
        throw new RuntimeException("Dao did not set deleted entity as provisioned: " + this.wrappedDao);
      }

      hasError = logEntity(targetEntity);
    } catch (RuntimeException e) {
      GrouperUtil.injectInException(e, targetEntity.toString());
      hasError = true;

      if (this.getGrouperProvisioner().retrieveGrouperProvisioningLog().shouldLogError("entityDelete")) {
        logError(this.getGrouperProvisioner().retrieveGrouperProvisioningLog().prefixLogLinesWithInstanceId(
            "Error deleting entity, " + GrouperUtil.getFullStackTrace(e)));
      }

      if (targetEntity.getProvisioned() == null) {
        targetEntity.setProvisioned(false);
      }
      if (targetEntity.getException() == null) {
        targetEntity.setException(e);
      }
      logEntity(targetEntity);
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "deleteEntity");
    }

  }
  
  /**
   * log grouper provisioning lists
   * @param grouperProvisioningLists
   */
  public boolean logProvisioningLists(GrouperProvisioningLists grouperProvisioningLists) {
    boolean hasError = false;
    if (grouperProvisioningLists != null) {
      if (logGroups(grouperProvisioningLists.getProvisioningGroups())) {
        hasError = true;
      }
      if (logEntities(grouperProvisioningLists.getProvisioningEntities())) {
        hasError = true;
      }
      if (logMemberships(grouperProvisioningLists.getProvisioningMemberships())) {
        hasError = true;
      }
    }
    return hasError;
  }

  /**
   * log errors in entity
   * @param provisioningEntities
   * @return if error
   */
  public boolean logEntities(List<ProvisioningEntity> provisioningEntities) {
    
    boolean hasError = false;
    for (ProvisioningEntity provisioningEntity : GrouperUtil.nonNull(provisioningEntities)) {
      if (logEntity(provisioningEntity)) {
        hasError = true;
      }
    }
    return hasError;
  }

  /**
   * log errors in entities
   * @param provisioningEntities
   * @return if error
   */
  public boolean logEntity(ProvisioningEntity provisioningEntity) {
    if (provisioningEntity != null && provisioningEntity.getException() != null) {
      logError(this.getGrouperProvisioner().retrieveGrouperProvisioningLog().prefixLogLinesWithInstanceId(
          "Error in provisioner '" + this.getGrouperProvisioner().getConfigId() + "' - '" + this.getGrouperProvisioner().getInstanceId() + "' with entity: " + provisioningEntity
           + "\n" + GrouperUtil.getFullStackTrace(provisioningEntity.getException())));
      if (this.getGrouperProvisioner().retrieveGrouperProvisioningDiagnosticsContainer().isInDiagnostics()) {
        this.getGrouperProvisioner().retrieveGrouperProvisioningDiagnosticsContainer().appendReportLineIfNotBlank("Error in entity: " + provisioningEntity + ", " + GrouperUtil.getFullStackTrace(provisioningEntity.getException()));
      }
      return true;
    }
    return false;
  }

  /**
   * log errors in groups
   * @param provisioningGroups
   * @return if has error
   */
  public boolean logGroups(List<ProvisioningGroup> provisioningGroups) {
    boolean hasError = false;
    for (ProvisioningGroup provisioningGroup : GrouperUtil.nonNull(provisioningGroups)) {
      if (logGroup(provisioningGroup)) {
        hasError = true;
      }
    }
    return hasError;
  }

  /**
   * log errors in group
   * @param provisioningEntities
   */
  public boolean logGroup(ProvisioningGroup provisioningGroup) {
    // TODO only log 10 based on config and type of log...
    if (provisioningGroup != null && provisioningGroup.getException() != null) {
      logError("Error in provisioner '" + this.getGrouperProvisioner().getConfigId() + "' - '" 
          + this.getGrouperProvisioner().getInstanceId() + "' with group: " + provisioningGroup + "\n" 
          + GrouperUtil.getFullStackTrace(provisioningGroup.getException()));
      if (this.getGrouperProvisioner().retrieveGrouperProvisioningDiagnosticsContainer().isInDiagnostics()) {
        this.getGrouperProvisioner().retrieveGrouperProvisioningDiagnosticsContainer().appendReportLineIfNotBlank("Error in group: " + provisioningGroup + ", " + GrouperUtil.getFullStackTrace(provisioningGroup.getException()));
      }
      return true;
    }
    return false;
  }

  /**
   * log errors in group
   * @param provisioningEntities
   */
  public boolean logObject(Object provisioningObject) {
    
    if (provisioningObject instanceof ProvisioningGroup) {
      return logGroup((ProvisioningGroup)provisioningObject);
    }
    if (provisioningObject instanceof ProvisioningEntity) {
      return logEntity((ProvisioningEntity)provisioningObject);
    }
    if (provisioningObject instanceof ProvisioningMembership) {
      return logMembership((ProvisioningMembership)provisioningObject);
    }
    return false;
  }

  /**
   * log errors in membership
   * @param provisioningMemberships
   */
  public boolean logMemberships(List<ProvisioningMembership> provisioningMemberships) {
    
    boolean hasError = false;
    for (ProvisioningMembership provisioningMembership : GrouperUtil.nonNull(provisioningMemberships)) {
      if (logMembership(provisioningMembership)) {
        hasError = true;
      }
    }
    return hasError;
  }

  /**
   * log errors in entities
   * @param provisioningEntities
   */
  public boolean logMembership(ProvisioningMembership provisioningMembership) {
    if (provisioningMembership != null && provisioningMembership.getException() != null) {
      logError(this.getGrouperProvisioner().retrieveGrouperProvisioningLog().prefixLogLinesWithInstanceId(
          "Error with provisioner '" + this.getGrouperProvisioner().getConfigId() + "' - '" + this.getGrouperProvisioner().getInstanceId() + "' with membership: " + provisioningMembership
          + "\n" + GrouperUtil.getFullStackTrace(provisioningMembership.getException())));
      if (this.getGrouperProvisioner().retrieveGrouperProvisioningDiagnosticsContainer().isInDiagnostics()) {
        this.getGrouperProvisioner().retrieveGrouperProvisioningDiagnosticsContainer().appendReportLineIfNotBlank("Error in membership: " + provisioningMembership + ", " + GrouperUtil.getFullStackTrace(provisioningMembership.getException()));
      }
      return true;
    }
    return false;
  }

  /**
   * delete entities logic
   * @param targetEntities
   */
  public void deleteEntitiesHelper(List<ProvisioningEntity> targetEntities) {
    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();

      TargetDaoDeleteEntitiesRequest targetDaoDeleteEntitiesRequest = new TargetDaoDeleteEntitiesRequest(targetEntities);

      this.wrappedDao.deleteEntities(targetDaoDeleteEntitiesRequest);
      for (ProvisioningEntity provisioningEntity : targetEntities) { 
        if (provisioningEntity.getProvisioned() == null) {
          throw new RuntimeException("Dao did not set deleted entity as provisioned: " + this.wrappedDao);
        }
      }
      
      hasError = logEntities(targetEntities);
      
    } catch (RuntimeException e) {
      hasError = true;
      boolean first = true;
      for (ProvisioningEntity targetEntity : targetEntities) { 
        if(first) {
          if (this.getGrouperProvisioner().retrieveGrouperProvisioningLog().shouldLogError("entityDelete")) {
            logError(this.getGrouperProvisioner().retrieveGrouperProvisioningLog().prefixLogLinesWithInstanceId(
                "Error deleting entities, e.g. " + (targetEntity == null ? null : targetEntity.toString()) + "\n" + GrouperUtil.getFullStackTrace(e)));
          }
        }
        
        first = false;
        if (targetEntity.getProvisioned() == null) {
          targetEntity.setProvisioned(false);
        }
        if (targetEntity.getException() == null) {
          targetEntity.setException(e);
        }
      }
      logEntities(targetEntities);
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "deleteEntities");
    }

  }

  @Override
  public TargetDaoDeleteEntitiesResponse deleteEntities(
      TargetDaoDeleteEntitiesRequest targetDaoDeleteEntitiesRequest) {

    if (this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()
        || GrouperUtil.length(targetDaoDeleteEntitiesRequest.getTargetEntities()) == 0) {
      return new TargetDaoDeleteEntitiesResponse();
    }
    List<ProvisioningEntity> targetEntities = targetDaoDeleteEntitiesRequest.getTargetEntities();
    List<GrouperCallable<Void>> grouperCallables = new ArrayList<GrouperCallable<Void>>();
    
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanDeleteEntities(), false)) {
      
      int batchSize = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getProvisionerBatchingDeleteEntities();
      int numberOfBatches = GrouperUtil.batchNumberOfBatches(targetEntities, batchSize, true);

      final TargetProgressLabel progressLabel = new TargetProgressLabel("deleting users", GrouperUtil.length(targetEntities));

      for (int i=0;i<numberOfBatches;i++) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        final List<ProvisioningEntity> batchTargetEntities = GrouperUtil.batchList(targetEntities, batchSize, i);
        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("deleteEntities_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

          @Override
          public Void callLogic() {

            deleteEntitiesHelper(batchTargetEntities);
            progressLabel.batchCompleted(GrouperUtil.length(batchTargetEntities));
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanDeleteEntity(), false)) {

      for (ProvisioningEntity targetEntity : targetEntities) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("deleteEntity_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {
  
          @Override
          public Void callLogic() {
            
            deleteEntityHelper(targetEntity);
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else {

      throw new RuntimeException("Dao cannot delete entity or entities");
    }
    
    GrouperUtil.executorServiceSubmit(this.getGrouperProvisioner().retrieveExecutorService(), grouperCallables);
    
    Set<ProvisioningEntityWrapper> provisioningEntityWrappersSuccessfullyDeleted = new HashSet<ProvisioningEntityWrapper>();
    for (ProvisioningEntity targetEntity : targetEntities) { 
      if (targetEntity.getProvisioned() != null && targetEntity.getProvisioned()) {
        provisioningEntityWrappersSuccessfullyDeleted.add(targetEntity.getProvisioningEntityWrapper());
      }

    }

    // update the cache
    this.getGrouperProvisioner().retrieveGrouperProvisioningLinkLogic().updateEntityLink(provisioningEntityWrappersSuccessfullyDeleted, false);
    
    return new TargetDaoDeleteEntitiesResponse();
        
  }

  /**
   * 
   * @param targetEntity
   */
  public void insertEntityHelper(ProvisioningEntity targetEntity) {
    
    TargetDaoInsertEntityRequest targetDaoInsertEntityRequest = new TargetDaoInsertEntityRequest(targetEntity);

    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();
      this.wrappedDao.insertEntity(targetDaoInsertEntityRequest);
      hasError = logEntity(targetEntity);
      if (targetEntity.getProvisioned() == null) {
        throw new RuntimeException("Dao did not set inserted entity as provisioned: " + this.wrappedDao);
      }
    } catch (RuntimeException e) {
      GrouperUtil.injectInException(e, targetEntity.toString());
      hasError = true;

      if (this.getGrouperProvisioner().retrieveGrouperProvisioningLog().shouldLogError("entityInsert")) {
        logError(this.getGrouperProvisioner().retrieveGrouperProvisioningLog().prefixLogLinesWithInstanceId(
            "Error inserting entity " + GrouperUtil.getFullStackTrace(e)));
      }

      if (targetEntity.getProvisioned() == null) {
        targetEntity.setProvisioned(false);
      }
      if (targetEntity.getException() == null) {
        targetEntity.setException(e);
      }
      logEntity(targetEntity);
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "insertEntity");
    }

  }

  @Override
  public TargetDaoInsertEntityResponse insertEntity(
      TargetDaoInsertEntityRequest targetDaoInsertEntityRequest) {

    throw new RuntimeException("Dont call this, call the plural");
  }

  /**
   * 
   * @param targetDaoInsertEntitiesRequest
   * @return response
   */
  public TargetDaoInsertEntitiesResponse insertEntitiesHelper(
      TargetDaoInsertEntitiesRequest targetDaoInsertEntitiesRequest) {

    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();
      TargetDaoInsertEntitiesResponse targetDaoInsertEntitiesResponse = this.wrappedDao.insertEntities(targetDaoInsertEntitiesRequest);
      hasError = logEntities(targetDaoInsertEntitiesRequest.getTargetEntityInserts());
      
      for (ProvisioningEntity provisioningEntity : targetDaoInsertEntitiesRequest.getTargetEntityInserts()) { 
        if (provisioningEntity.getProvisioned() == null) {
          throw new RuntimeException("Dao did not set inserted entity as provisioned: " + this.wrappedDao);
        }
      }
      
      return targetDaoInsertEntitiesResponse;
    } catch (RuntimeException e) {
      hasError = true;
      boolean first = true;
      for (ProvisioningEntity targetEntity : targetDaoInsertEntitiesRequest.getTargetEntityInserts()) { 
        if(first) {
          if (this.getGrouperProvisioner().retrieveGrouperProvisioningLog().shouldLogError("entityInsert")) {
            logError(this.getGrouperProvisioner().retrieveGrouperProvisioningLog().prefixLogLinesWithInstanceId(
                "Error inserting entities, e.g. " + (targetEntity == null ? null : targetEntity.toString()) + "\n" + GrouperUtil.getFullStackTrace(e)));
          }
        }
        first = false;

        if (targetEntity.getProvisioned() == null) {
          targetEntity.setProvisioned(false);
        }
        if (targetEntity.getException() == null) {
          targetEntity.setException(e);
        }
      }
      logEntities(targetDaoInsertEntitiesRequest.getTargetEntityInserts());
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "insertEntities");
    }
    return null;
  }


  @Override
  public TargetDaoInsertEntitiesResponse insertEntities(
      TargetDaoInsertEntitiesRequest targetDaoInsertEntitiesRequest) {

    List<ProvisioningEntity> targetEntities = targetDaoInsertEntitiesRequest.getTargetEntityInserts();
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()
        || GrouperUtil.length(targetEntities) == 0) {
      return new TargetDaoInsertEntitiesResponse();
    }
    List<GrouperCallable<Void>> grouperCallables = new ArrayList<GrouperCallable<Void>>();
    
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanInsertEntities(), false)) {
      
      int batchSize = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getProvisionerBatchingInsertEntities();
      int numberOfBatches = GrouperUtil.batchNumberOfBatches(targetEntities, batchSize, true);

      final TargetProgressLabel progressLabel = new TargetProgressLabel("inserting entities", GrouperUtil.length(targetEntities));

      for (int i=0;i<numberOfBatches;i++) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        final List<ProvisioningEntity> batchTargetEntities = GrouperUtil.batchList(targetEntities, batchSize, i);
        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("insertEntities_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

          @Override
          public Void callLogic() {
            TargetDaoInsertEntitiesRequest targetDaoInsertEntitiesRequestLocal = new TargetDaoInsertEntitiesRequest();
            targetDaoInsertEntitiesRequestLocal.setTargetEntityInserts(batchTargetEntities);
            insertEntitiesHelper(targetDaoInsertEntitiesRequestLocal);
            progressLabel.batchCompleted(GrouperUtil.length(batchTargetEntities));
            return null;
          }
        };
        grouperCallables.add(grouperCallable);

      }
    } else if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanInsertEntity(), false)) {

      for (ProvisioningEntity targetEntity : targetEntities) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("insertEntity_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {
  
          @Override
          public Void callLogic() {
            
            insertEntityHelper(targetEntity);
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else {

      throw new RuntimeException("Dao cannot insert entity or entities");
    }
    
    GrouperUtil.executorServiceSubmit(this.getGrouperProvisioner().retrieveExecutorService(), grouperCallables);
    
    Set<ProvisioningEntityWrapper> provisioningEntityWrappersSuccessfullyInserted = new HashSet<ProvisioningEntityWrapper>();
    for (ProvisioningEntity targetEntity : targetEntities) { 
      if (targetEntity.getProvisioned() != null && targetEntity.getProvisioned()) {
        provisioningEntityWrappersSuccessfullyInserted.add(targetEntity.getProvisioningEntityWrapper());
      }

    }

    // update the cache
    this.getGrouperProvisioner().retrieveGrouperProvisioningLinkLogic().updateEntityLink(provisioningEntityWrappersSuccessfullyInserted, false);
    
    return new TargetDaoInsertEntitiesResponse();
 
  }

  /**
   * 
   * @param targetDaoUpdateEntityRequest
   * @return response
   */
  public TargetDaoUpdateEntityResponse updateEntityHelper(TargetDaoUpdateEntityRequest targetDaoUpdateEntityRequest) {

    ProvisioningEntity targetEntity = targetDaoUpdateEntityRequest.getTargetEntity();
    
    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();

      TargetDaoUpdateEntityResponse targetDaoUpdateEntityResponse = this.wrappedDao.updateEntity(targetDaoUpdateEntityRequest);
      hasError = logEntity(targetEntity);
      if (targetEntity.getProvisioned() == null) {
        throw new RuntimeException("Dao did not set updateed entity as provisioned: " + this.wrappedDao);
      }

      return targetDaoUpdateEntityResponse;
    } catch (RuntimeException e) {
      GrouperUtil.injectInException(e, targetEntity.toString());
      hasError = true;
      if (this.getGrouperProvisioner().retrieveGrouperProvisioningLog().shouldLogError("entityUpdate")) {
        logError(this.getGrouperProvisioner().retrieveGrouperProvisioningLog().prefixLogLinesWithInstanceId(
            "Error updating entity " + GrouperUtil.getFullStackTrace(e)));
      }
      if (targetEntity.getProvisioned() == null) {
        targetEntity.setProvisioned(false);
      }
      if (targetEntity.getException() == null) {
        targetEntity.setException(e);
      }
      
      setExceptionForMembershipsWhenGroupOrEntityAttributes(targetEntity, null, e);
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "updateEntity");
    }
    return null;

  }
  
  
  @Override
  public TargetDaoUpdateEntityResponse updateEntity(
      TargetDaoUpdateEntityRequest targetDaoUpdateEntityRequest) {
    
    throw new RuntimeException("Dont call this, call the plural");

  }


  public void setExceptionForMembershipsWhenGroupOrEntityAttributes(ProvisioningEntity targetEntity, ProvisioningGroup targetGroup, Exception e) {
    
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() == GrouperProvisioningBehaviorMembershipType.entityAttributes) {
      
      Collection<ProvisioningObjectChange> provisionObjectChanges = targetEntity.getInternal_objectChanges();
      for (ProvisioningObjectChange provisioningObjectChange: provisionObjectChanges) {
        if (provisioningObjectChange.getException() != null) {
          
          ProvisioningAttribute provisioningAttribute = targetEntity.retrieveProvisioningAttribute(provisioningObjectChange.getAttributeName());
          
          if (provisioningAttribute != null) {
            Map<Object, ProvisioningMembershipWrapper> valueToProvisioningMembershipWrapper = provisioningAttribute.getValueToProvisioningMembershipWrapper();
            
            if (valueToProvisioningMembershipWrapper != null) {
              
              
              ProvisioningMembershipWrapper provisioningMembershipWrapper = null;
              if (provisioningObjectChange.getProvisioningObjectChangeAction() == ProvisioningObjectChangeAction.insert || 
                  provisioningObjectChange.getProvisioningObjectChangeAction() == ProvisioningObjectChangeAction.update) {
                
                provisioningMembershipWrapper = valueToProvisioningMembershipWrapper.get(provisioningObjectChange.getNewValue());
              } else {
                provisioningMembershipWrapper = valueToProvisioningMembershipWrapper.get(provisioningObjectChange.getOldValue());
              }
              
              if (provisioningMembershipWrapper.getGrouperTargetMembership() != null) {
                provisioningMembershipWrapper.getGrouperTargetMembership().setException(e);
                provisioningMembershipWrapper.getGrouperTargetMembership().setProvisioned(false);
              } else {
                if (provisioningMembershipWrapper.getGcGrouperSyncMembership() != null) {
                  this.getGrouperProvisioner().retrieveGrouperProvisioningValidation().assignMembershipError(provisioningMembershipWrapper,
                      GcGrouperSyncErrorCode.ERR, GrouperUtil.getFullStackTrace(e));
                }
                
              }
             
            }
          }
          
        }
        
      }
    }
    
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getGrouperProvisioningBehaviorMembershipType() == GrouperProvisioningBehaviorMembershipType.groupAttributes) {
      
      Collection<ProvisioningObjectChange> provisionObjectChanges = targetGroup.getInternal_objectChanges();
      for (ProvisioningObjectChange provisioningObjectChange: provisionObjectChanges) {
        if (provisioningObjectChange.getException() != null) {
          
          ProvisioningAttribute provisioningAttribute = targetGroup.retrieveProvisioningAttribute(provisioningObjectChange.getAttributeName());
          
          if (provisioningAttribute != null) {
            Map<Object, ProvisioningMembershipWrapper> valueToProvisioningMembershipWrapper = provisioningAttribute.getValueToProvisioningMembershipWrapper();
            
            if (valueToProvisioningMembershipWrapper != null) {
              
              ProvisioningMembershipWrapper provisioningMembershipWrapper = null;
              if (provisioningObjectChange.getProvisioningObjectChangeAction() == ProvisioningObjectChangeAction.insert || 
                  provisioningObjectChange.getProvisioningObjectChangeAction() == ProvisioningObjectChangeAction.update) {
                
                provisioningMembershipWrapper = valueToProvisioningMembershipWrapper.get(provisioningObjectChange.getNewValue());
              } else {
                provisioningMembershipWrapper = valueToProvisioningMembershipWrapper.get(provisioningObjectChange.getOldValue());
              }
              
              if (provisioningMembershipWrapper == null) {
                continue;
              }
              
              if (provisioningMembershipWrapper.getGrouperTargetMembership() != null) {
                provisioningMembershipWrapper.getGrouperTargetMembership().setException(e);
                provisioningMembershipWrapper.getGrouperTargetMembership().setProvisioned(false);
              } else {
                if (provisioningMembershipWrapper.getGcGrouperSyncMembership() != null) {
                  this.getGrouperProvisioner().retrieveGrouperProvisioningValidation().assignMembershipError(provisioningMembershipWrapper,
                      GcGrouperSyncErrorCode.ERR, GrouperUtil.getFullStackTrace(e));
                }
                
              }
              
             
            }
          }
          
        }
        
      }
    }
    
  }
  
  public TargetDaoUpdateEntitiesResponse updateEntitiesHelper(
      TargetDaoUpdateEntitiesRequest targetDaoUpdateEntitiesRequest) {
    
    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();
      TargetDaoUpdateEntitiesResponse targetDaoUpdateEntitiesResponse = this.wrappedDao.updateEntities(targetDaoUpdateEntitiesRequest);
      hasError = logEntities(targetDaoUpdateEntitiesRequest.getTargetEntities());
      
      for (ProvisioningEntity provisioningEntity : targetDaoUpdateEntitiesRequest.getTargetEntities()) { 
        if (provisioningEntity.getProvisioned() == null) {
          throw new RuntimeException("Dao did not set updated entity as provisioned: " + this.wrappedDao);
        }
      }
      
      return targetDaoUpdateEntitiesResponse;
    } catch (RuntimeException e) {
      hasError = true;

      boolean first = true;
      for (ProvisioningEntity targetEntity : targetDaoUpdateEntitiesRequest.getTargetEntities()) { 
        
        if(first) {
          if (this.getGrouperProvisioner().retrieveGrouperProvisioningLog().shouldLogError("entityUpdate")) {
            logError(this.getGrouperProvisioner().retrieveGrouperProvisioningLog().prefixLogLinesWithInstanceId(
                "Error updating entities, e.g. " + (targetEntity == null ? null : targetEntity.toString()) + "\n" + GrouperUtil.getFullStackTrace(e)));
          }
        }
        first = false;

        if (targetEntity.getProvisioned() == null) {
          targetEntity.setProvisioned(false);
        }
        if (targetEntity.getException() == null) {
          targetEntity.setException(e);
        }
        
        setExceptionForMembershipsWhenGroupOrEntityAttributes(targetEntity, null, e);
      }
      
      logEntities(targetDaoUpdateEntitiesRequest.getTargetEntities());
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "updateEntities");
    }
    return null;
  }


  @Override
  public TargetDaoUpdateEntitiesResponse updateEntities(
      TargetDaoUpdateEntitiesRequest targetDaoUpdateEntitiesRequest) {
    
    List<ProvisioningEntity> targetEntities = targetDaoUpdateEntitiesRequest.getTargetEntities();
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()
        || GrouperUtil.length(targetEntities) == 0) {
      return new TargetDaoUpdateEntitiesResponse();
    }
    List<GrouperCallable<Void>> grouperCallables = new ArrayList<GrouperCallable<Void>>();
    
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanUpdateEntities(), false)) {
      
      int batchSize = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getProvisionerBatchingUpdateEntities();
      int numberOfBatches = GrouperUtil.batchNumberOfBatches(targetEntities, batchSize, true);

      final TargetProgressLabel progressLabel = new TargetProgressLabel("updating users", GrouperUtil.length(targetEntities));

      for (int i=0;i<numberOfBatches;i++) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        final List<ProvisioningEntity> batchTargetEntities = GrouperUtil.batchList(targetEntities, batchSize, i);
        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("updateEntities_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

          @Override
          public Void callLogic() {
            TargetDaoUpdateEntitiesRequest targetDaoUpdateEntitiesRequestLocal = new TargetDaoUpdateEntitiesRequest();
            targetDaoUpdateEntitiesRequestLocal.setTargetEntities(batchTargetEntities);
            updateEntitiesHelper(targetDaoUpdateEntitiesRequestLocal);
            progressLabel.batchCompleted(GrouperUtil.length(batchTargetEntities));
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanUpdateEntity(), false)) {

      for (ProvisioningEntity targetEntity : targetEntities) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("updateEntity_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {
  
          @Override
          public Void callLogic() {
            TargetDaoUpdateEntityRequest targetDaoUpdateEntityRequestLocal = new TargetDaoUpdateEntityRequest();
            targetDaoUpdateEntityRequestLocal.setTargetEntity(targetEntity);
            updateEntityHelper(targetDaoUpdateEntityRequestLocal);
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else {

      throw new RuntimeException("Dao cannot update entity or entities");
    }
    
    GrouperUtil.executorServiceSubmit(this.getGrouperProvisioner().retrieveExecutorService(), grouperCallables);
    
    Set<ProvisioningEntityWrapper> provisioningEntityWrappersSuccessfullyUpdated = new HashSet<ProvisioningEntityWrapper>();
    for (ProvisioningEntity targetEntity : targetEntities) { 
      if (targetEntity.getProvisioned() != null && targetEntity.getProvisioned()) {
        provisioningEntityWrappersSuccessfullyUpdated.add(targetEntity.getProvisioningEntityWrapper());
      }

    }

    // update the cache
    this.getGrouperProvisioner().retrieveGrouperProvisioningLinkLogic().updateEntityLink(provisioningEntityWrappersSuccessfullyUpdated, false);
    
    return new TargetDaoUpdateEntitiesResponse();
 
  }

  /**
   * 
   * @param targetMembership
   */
  public void deleteMembershipHelper(ProvisioningMembership targetMembership) {
    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();
      TargetDaoDeleteMembershipRequest targetDaoDeleteMembershipRequest = new TargetDaoDeleteMembershipRequest(targetMembership);
      this.wrappedDao.deleteMembership(targetDaoDeleteMembershipRequest);
      
      if (targetMembership.getProvisioned() == null) {
        throw new RuntimeException("Dao did not set deleted membership as provisioned: " + this.wrappedDao);
      }

      hasError = logMembership(targetMembership);
    } catch (RuntimeException e) {
      GrouperUtil.injectInException(e, targetMembership.toString());
      hasError = true;

      if (this.getGrouperProvisioner().retrieveGrouperProvisioningLog().shouldLogError("membershipDelete")) {
        logError(this.getGrouperProvisioner().retrieveGrouperProvisioningLog().prefixLogLinesWithInstanceId(
            "Error deleting membership, " + GrouperUtil.getFullStackTrace(e)));
      }

      if (targetMembership.getProvisioned() == null) {
        targetMembership.setProvisioned(false);
      }
      if (targetMembership.getException() == null) {
        targetMembership.setException(e);
      }
      logMembership(targetMembership);
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "deleteMembership");
    }

  }

  @Override
  public TargetDaoDeleteMembershipResponse deleteMembership(
      TargetDaoDeleteMembershipRequest targetDaoDeleteMembershipRequest) {

    throw new RuntimeException("Dont call this, call the plural");

  }


  @Override
  public TargetDaoDeleteGroupsResponse deleteGroups(
      TargetDaoDeleteGroupsRequest targetDaoDeleteGroupsRequest) {

    if (this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()
        || GrouperUtil.length(targetDaoDeleteGroupsRequest.getTargetGroups()) == 0) {
      return new TargetDaoDeleteGroupsResponse();
    }
    List<ProvisioningGroup> targetGroups = targetDaoDeleteGroupsRequest.getTargetGroups();
    List<GrouperCallable<Void>> grouperCallables = new ArrayList<GrouperCallable<Void>>();
    
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanDeleteGroups(), false)) {
      
      int batchSize = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getProvisionerBatchingDeleteGroups();
      int numberOfBatches = GrouperUtil.batchNumberOfBatches(targetGroups, batchSize, true);

      final TargetProgressLabel progressLabel = new TargetProgressLabel("deleting groups", GrouperUtil.length(targetGroups));

      for (int i=0;i<numberOfBatches;i++) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        final List<ProvisioningGroup> batchTargetGroups = GrouperUtil.batchList(targetGroups, batchSize, i);
        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("deleteGroups_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

          @Override
          public Void callLogic() {

            deleteGroupsHelper(batchTargetGroups);
            progressLabel.batchCompleted(GrouperUtil.length(batchTargetGroups));
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanDeleteGroup(), false)) {

      for (ProvisioningGroup targetGroup : targetGroups) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("deleteGroup_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {
  
          @Override
          public Void callLogic() {
            
            deleteGroupHelper(targetGroup);
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else {

      throw new RuntimeException("Dao cannot delete group or groups");
    }
    
    GrouperUtil.executorServiceSubmit(this.getGrouperProvisioner().retrieveExecutorService(), grouperCallables);
    
    Set<ProvisioningGroupWrapper> provisioningGroupWrappersSuccessfullyDeleted = new HashSet<ProvisioningGroupWrapper>();
    for (ProvisioningGroup targetGroup : targetGroups) { 
      if (targetGroup.getProvisioned() != null && targetGroup.getProvisioned()) {
        provisioningGroupWrappersSuccessfullyDeleted.add(targetGroup.getProvisioningGroupWrapper());
      }

    }

    // update the cache
    this.getGrouperProvisioner().retrieveGrouperProvisioningLinkLogic().updateGroupLink(provisioningGroupWrappersSuccessfullyDeleted, false);
    
    return new TargetDaoDeleteGroupsResponse();

    
  }

  /**
   * delete groups logic
   * @param targetGroups
   */
  public void deleteGroupsHelper(List<ProvisioningGroup> targetGroups) {
    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();
      TargetDaoDeleteGroupsRequest targetDaoDeleteGroupsRequest = new TargetDaoDeleteGroupsRequest(targetGroups);
      this.wrappedDao.deleteGroups(targetDaoDeleteGroupsRequest);
      
      for (ProvisioningGroup targetGroup : targetGroups) { 
        if (targetGroup.getProvisioned() == null) {
          throw new RuntimeException("Dao did not set deleted group as provisioned: " + this.wrappedDao);
        }
      }
      
      hasError = logGroups(targetDaoDeleteGroupsRequest.getTargetGroups());

    } catch (RuntimeException e) {
      hasError = true;
      
      boolean first = true;

      for (ProvisioningGroup targetGroup : targetGroups) { 
        if(first) {
          if (this.getGrouperProvisioner().retrieveGrouperProvisioningLog().shouldLogError("groupDelete")) {
            logError(this.getGrouperProvisioner().retrieveGrouperProvisioningLog().prefixLogLinesWithInstanceId(
                "Error deleting groups, e.g. " + (targetGroup == null ? null : targetGroup.toString()) + "\n" + GrouperUtil.getFullStackTrace(e)));

          }
        }
        
        first = false;

        if (targetGroup.getProvisioned() == null) {
          targetGroup.setProvisioned(false);
        }
        if (targetGroup.getException() == null) {
          targetGroup.setException(e);
        }
      }
      logGroups(targetGroups);
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "deleteGroups");
    }

  }
  
  /**
   * logic to delete a group
   * @param targetGroup
   */
  public void deleteGroupHelper(ProvisioningGroup targetGroup) {
    TargetDaoDeleteGroupRequest targetDaoDeleteGroupRequest = new TargetDaoDeleteGroupRequest(targetGroup);
    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();
      this.wrappedDao.deleteGroup(targetDaoDeleteGroupRequest);

      if (targetGroup.getProvisioned() == null) {
        throw new RuntimeException("Dao did not set deleted group as provisioned: " + this.wrappedDao);
      }

      hasError = logGroup(targetGroup);
      
    } catch (RuntimeException e) {

      GrouperUtil.injectInException(e, targetGroup.toString());
      hasError = true;
      if (this.getGrouperProvisioner().retrieveGrouperProvisioningLog().shouldLogError("groupDelete")) {
        logError(this.getGrouperProvisioner().retrieveGrouperProvisioningLog().prefixLogLinesWithInstanceId(
            "Error deleting group, " + GrouperUtil.getFullStackTrace(e)));
      }

      if (targetGroup.getProvisioned() == null) {
        targetGroup.setProvisioned(false);
      }
      if (targetGroup.getException() == null) {
        targetGroup.setException(e);
      }
      logGroup(targetGroup);
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "deleteGroup");
    }

  }

  /**
   * 
   * @param targetMembership
   */
  public void insertMembershipHelper(ProvisioningMembership targetMembership) {
    
    TargetDaoInsertMembershipRequest targetDaoInsertMembershipRequest = new TargetDaoInsertMembershipRequest(targetMembership);
    
    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();
      this.wrappedDao.insertMembership(targetDaoInsertMembershipRequest);
      hasError = logMembership(targetMembership);
      if (targetMembership.getProvisioned() == null) {
        throw new RuntimeException("Dao did not set inserted membership as provisioned: " + this.wrappedDao);
      }
    } catch (RuntimeException e) {
      GrouperUtil.injectInException(e, targetMembership.toString());
      hasError = true;

      if (this.getGrouperProvisioner().retrieveGrouperProvisioningLog().shouldLogError("membershipInsert")) {
        logError(this.getGrouperProvisioner().retrieveGrouperProvisioningLog().prefixLogLinesWithInstanceId(
            "Error inserting membership " + (targetMembership == null ? null : targetMembership.toString()) + "\n" + GrouperUtil.getFullStackTrace(e)));
      }

      if (targetMembership.getProvisioned() == null) {
        targetMembership.setProvisioned(false);
      }
      if (targetMembership.getException() == null) {
        targetMembership.setException(e);
      }
      logMembership(targetMembership);
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "insertMembership");
    }
    

  }
  
  @Override
  public TargetDaoInsertMembershipResponse insertMembership(
      TargetDaoInsertMembershipRequest targetDaoInsertMembershipRequest) {

    throw new RuntimeException("Dont call this, call the plural");

  }

  public TargetDaoInsertMembershipsResponse insertMembershipsHelper(
      TargetDaoInsertMembershipsRequest targetDaoInsertMembershipsRequest) {
    
    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();
      TargetDaoInsertMembershipsResponse targetDaoInsertMembershipsResponse = this.wrappedDao.insertMemberships(targetDaoInsertMembershipsRequest);
      hasError = logMemberships(targetDaoInsertMembershipsRequest.getTargetMemberships());
      for (ProvisioningMembership provisioningMembership : targetDaoInsertMembershipsRequest.getTargetMemberships()) { 
        if (provisioningMembership.getProvisioned() == null) {
          throw new RuntimeException("Dao did not set inserted membership as provisioned: " + this.wrappedDao);
        }
      }
      return targetDaoInsertMembershipsResponse;
    } catch (RuntimeException e) {
      hasError = true;
      boolean first = true;
      for (ProvisioningMembership targetMembership : targetDaoInsertMembershipsRequest.getTargetMemberships()) { 
        if(first) {
          if (this.getGrouperProvisioner().retrieveGrouperProvisioningLog().shouldLogError("membershipInsert")) {
            logError(this.getGrouperProvisioner().retrieveGrouperProvisioningLog().prefixLogLinesWithInstanceId(
                "Error inserting memberships, e.g. " + (targetMembership == null ? null : targetMembership.toString()) + "\n" + GrouperUtil.getFullStackTrace(e)));
          }
        }
        first = false;

        if (targetMembership.getProvisioned() == null) {
          targetMembership.setProvisioned(false);
        }
        if (targetMembership.getException() == null) {
          targetMembership.setException(e);
        }
      }
      logMemberships(targetDaoInsertMembershipsRequest.getTargetMemberships());
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "insertMemberships");
    }
    return new TargetDaoInsertMembershipsResponse();
  }


  @Override
  public TargetDaoInsertMembershipsResponse insertMemberships(
      TargetDaoInsertMembershipsRequest targetDaoInsertMembershipsRequest) {

    if (this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()
        || GrouperUtil.length(targetDaoInsertMembershipsRequest.getTargetMemberships()) == 0) {
      return new TargetDaoInsertMembershipsResponse();
    }
    List<ProvisioningMembership> targetMemberships = targetDaoInsertMembershipsRequest.getTargetMemberships();
    List<GrouperCallable<Void>> grouperCallables = new ArrayList<GrouperCallable<Void>>();
    
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanInsertMemberships(), false)) {
      
      int batchSize = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getProvisionerBatchingInsertMemberships();
      int numberOfBatches = GrouperUtil.batchNumberOfBatches(targetMemberships, batchSize, true);

      final TargetProgressLabel progressLabel = new TargetProgressLabel("inserting memberships", GrouperUtil.length(targetMemberships));

      for (int i=0;i<numberOfBatches;i++) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        final List<ProvisioningMembership> batchTargetMemberships = GrouperUtil.batchList(targetMemberships, batchSize, i);
        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("insertMemberships_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

          @Override
          public Void callLogic() {
            TargetDaoInsertMembershipsRequest targetDaoInsertMembershipsRequestLocal = new TargetDaoInsertMembershipsRequest();
            targetDaoInsertMembershipsRequestLocal.setTargetMemberships(batchTargetMemberships);
            insertMembershipsHelper(targetDaoInsertMembershipsRequestLocal);
            progressLabel.batchCompleted(GrouperUtil.length(batchTargetMemberships));
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanInsertMembership(), false)) {

      for (ProvisioningMembership targetMembership : targetMemberships) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("insertMembership_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {
  
          @Override
          public Void callLogic() {
            
            insertMembershipHelper(targetMembership);
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else {

      throw new RuntimeException("Dao cannot insert membership or memberships");
    }
    
    GrouperUtil.executorServiceSubmit(this.getGrouperProvisioner().retrieveExecutorService(), grouperCallables);
    
    return new TargetDaoInsertMembershipsResponse();

  }


  /**
   * @param targetDaoUpdateMembershipRequest
   * @return response
   */
  public TargetDaoUpdateMembershipResponse updateMembershipHelper (
      TargetDaoUpdateMembershipRequest targetDaoUpdateMembershipRequest) {

    ProvisioningMembership targetMembership = targetDaoUpdateMembershipRequest.getTargetMembership();
    
    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();
      TargetDaoUpdateMembershipResponse targetDaoUpdateMembershipResponse = this.wrappedDao.updateMembership(targetDaoUpdateMembershipRequest);
      hasError = logMembership(targetDaoUpdateMembershipRequest.getTargetMembership());
      if (targetMembership.getProvisioned() == null) {
        throw new RuntimeException("Dao did not set updated membership as provisioned: " + this.wrappedDao);
      }
      return targetDaoUpdateMembershipResponse;
    } catch (RuntimeException e) {
      GrouperUtil.injectInException(e, targetMembership.toString());
      hasError = true;

      if (this.getGrouperProvisioner().retrieveGrouperProvisioningLog().shouldLogError("membershipUpdate")) {
        logError(this.getGrouperProvisioner().retrieveGrouperProvisioningLog().prefixLogLinesWithInstanceId(
            "Error updating membership " + GrouperUtil.getFullStackTrace(e)));
      }

      if (targetMembership.getProvisioned() == null) {
        targetMembership.setProvisioned(false);
      }
      if (targetMembership.getException() == null) {
        targetMembership.setException(e);
      }
      logMembership(targetDaoUpdateMembershipRequest.getTargetMembership());
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "methodName");
    }
    return null;
  }

  @Override
  public TargetDaoUpdateMembershipResponse updateMembership(
      TargetDaoUpdateMembershipRequest targetDaoUpdateMembershipRequest) {
    
    throw new RuntimeException("Dont call this, call the plural");
  }

  public TargetDaoUpdateMembershipsResponse updateMembershipsHelper(
      TargetDaoUpdateMembershipsRequest targetDaoUpdateMembershipsRequest) {
    
    boolean hasError = false;
    boolean commandLogStarted = false;
    try {
      commandLogStarted = commandLogStartLoggingIfConfigured();
      TargetDaoUpdateMembershipsResponse targetDaoUpdateMembershipsResponse = this.wrappedDao.updateMemberships(targetDaoUpdateMembershipsRequest);
      hasError = logMemberships(targetDaoUpdateMembershipsRequest.getTargetMemberships());
      for (ProvisioningMembership provisioningMembership : targetDaoUpdateMembershipsRequest.getTargetMemberships()) { 
        if (provisioningMembership.getProvisioned() == null) {
          throw new RuntimeException("Dao did not set updated membership as provisioned: " + this.wrappedDao);
        }
      }
      return targetDaoUpdateMembershipsResponse;
    } catch (RuntimeException e) {
      hasError = true;

      boolean first = true;
      for (ProvisioningMembership targetMembership : targetDaoUpdateMembershipsRequest.getTargetMemberships()) { 
        
        if(first) {
          if (this.getGrouperProvisioner().retrieveGrouperProvisioningLog().shouldLogError("membershipUpdate")) {
            logError(this.getGrouperProvisioner().retrieveGrouperProvisioningLog().prefixLogLinesWithInstanceId(
                "Error updating memberships, e.g. " + (targetMembership == null ? null : targetMembership.toString()) + "\n" + GrouperUtil.getFullStackTrace(e)));
          }
        }
        first = false;

        if (targetMembership.getProvisioned() == null) {
          targetMembership.setProvisioned(false);
        }
        if (targetMembership.getException() == null) {
          targetMembership.setException(e);
        }
      }
      logMemberships(targetDaoUpdateMembershipsRequest.getTargetMemberships());
    } finally {
      commandLogFinallyBlock(commandLogStarted, hasError, "updateMemberships");
    }
    return null;
  }

  @Override
  public TargetDaoUpdateMembershipsResponse updateMemberships(
      TargetDaoUpdateMembershipsRequest targetDaoUpdateMembershipsRequest) {
    
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()
        || GrouperUtil.length(targetDaoUpdateMembershipsRequest.getTargetMemberships()) == 0) {
      return new TargetDaoUpdateMembershipsResponse();
    }
    List<ProvisioningMembership> targetMemberships = targetDaoUpdateMembershipsRequest.getTargetMemberships();
    List<GrouperCallable<Void>> grouperCallables = new ArrayList<GrouperCallable<Void>>();
    
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanUpdateMemberships(), false)) {
      
      int batchSize = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getProvisionerBatchingUpdateMemberships();
      int numberOfBatches = GrouperUtil.batchNumberOfBatches(targetMemberships, batchSize, true);

      final TargetProgressLabel progressLabel = new TargetProgressLabel("updating memberships", GrouperUtil.length(targetMemberships));

      for (int i=0;i<numberOfBatches;i++) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        final List<ProvisioningMembership> batchTargetMemberships = GrouperUtil.batchList(targetMemberships, batchSize, i);
        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("updateMemberships_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

          @Override
          public Void callLogic() {
            TargetDaoUpdateMembershipsRequest targetDaoUpdateMembershipsRequestLocal = new TargetDaoUpdateMembershipsRequest();
            targetDaoUpdateMembershipsRequestLocal.setTargetMemberships(batchTargetMemberships);
            updateMembershipsHelper(targetDaoUpdateMembershipsRequestLocal);
            progressLabel.batchCompleted(GrouperUtil.length(batchTargetMemberships));
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanUpdateMembership(), false)) {

      for (ProvisioningMembership targetMembership : targetMemberships) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("updateMembership_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {
  
          @Override
          public Void callLogic() {
            TargetDaoUpdateMembershipRequest targetDaoUpdateMembershipRequestLocal = new TargetDaoUpdateMembershipRequest();
            targetDaoUpdateMembershipRequestLocal.setTargetMembership(targetMembership);
            updateMembershipHelper(targetDaoUpdateMembershipRequestLocal);
            return null;
          }
        };
        grouperCallables.add(grouperCallable);
        
      }
    } else {

      throw new RuntimeException("Dao cannot update membership or memberships");
    }
    
    GrouperUtil.executorServiceSubmit(this.getGrouperProvisioner().retrieveExecutorService(), grouperCallables);
    
    return new TargetDaoUpdateMembershipsResponse();
  }


  @Override
  public TargetDaoSendEntityChangesToTargetResponse sendEntityChangesToTarget(
      TargetDaoSendEntityChangesToTargetRequest targetDaoSendEntityChangesToTargetRequest) {
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()) {
      return null;
    }
    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanSendEntityChangesToTarget(), false)) {
      
      boolean hasError = false;
      boolean commandLogStarted = false;
      try {
        commandLogStarted = commandLogStartLoggingIfConfigured();

        TargetDaoSendEntityChangesToTargetResponse targetDaoSendEntityChangesToTargetResponse = this.wrappedDao.sendEntityChangesToTarget(targetDaoSendEntityChangesToTargetRequest);
        if (logEntities(targetDaoSendEntityChangesToTargetRequest.getTargetEntityInserts())) {
          hasError = true;
        }
        if (logEntities(targetDaoSendEntityChangesToTargetRequest.getTargetEntityUpdates())) {
          hasError = true;
        }
        if (logEntities(targetDaoSendEntityChangesToTargetRequest.getTargetEntityDeletes())) {
          hasError = true;
        }
        
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        Set<ProvisioningEntityWrapper> provisioningEntityWrappersSuccessfullyUpdated = new HashSet<ProvisioningEntityWrapper>();
        for (ProvisioningEntity provisioningEntity : targetDaoSendEntityChangesToTargetRequest.getTargetEntityInserts()) { 
          if (provisioningEntity.getProvisioned() != null && provisioningEntity.getProvisioned()) {
            provisioningEntityWrappersSuccessfullyUpdated.add(provisioningEntity.getProvisioningEntityWrapper());
          }
        }
        
        for (ProvisioningEntity provisioningEntity : targetDaoSendEntityChangesToTargetRequest.getTargetEntityUpdates()) { 
          if (provisioningEntity.getProvisioned() != null && provisioningEntity.getProvisioned()) {
            provisioningEntityWrappersSuccessfullyUpdated.add(provisioningEntity.getProvisioningEntityWrapper());
          }
        }
        
        for (ProvisioningEntity provisioningEntity : targetDaoSendEntityChangesToTargetRequest.getTargetEntityDeletes()) { 
          if (provisioningEntity.getProvisioned() != null && provisioningEntity.getProvisioned()) {
            provisioningEntityWrappersSuccessfullyUpdated.add(provisioningEntity.getProvisioningEntityWrapper());
          }
        }
        
        // update the cache
        this.getGrouperProvisioner().retrieveGrouperProvisioningLinkLogic().updateEntityLink(provisioningEntityWrappersSuccessfullyUpdated, false);
        
        return targetDaoSendEntityChangesToTargetResponse;
      } catch (RuntimeException e) {
        hasError = true;
        throw e;
      } finally {
        commandLogFinallyBlock(commandLogStarted, hasError, "sendEntityChangesToTarget");
      }
      
    }
    if (GrouperUtil.length(targetDaoSendEntityChangesToTargetRequest.getTargetEntityDeletes()) > 0){
      List<ProvisioningEntity> targetEntityDeletes = targetDaoSendEntityChangesToTargetRequest.getTargetEntityDeletes();
      TargetDaoDeleteEntitiesRequest targetDaoDeleteEntitiesRequest = new TargetDaoDeleteEntitiesRequest();
      targetDaoDeleteEntitiesRequest.setTargetEntities(targetEntityDeletes);
      this.deleteEntities(targetDaoDeleteEntitiesRequest);
    }

    if (GrouperUtil.length(targetDaoSendEntityChangesToTargetRequest.getTargetEntityInserts()) > 0) {
      List<ProvisioningEntity> targetEntityInserts = targetDaoSendEntityChangesToTargetRequest.getTargetEntityInserts();
      
      this.insertEntities(new TargetDaoInsertEntitiesRequest(targetEntityInserts));
    }
    if (GrouperUtil.length(targetDaoSendEntityChangesToTargetRequest.getTargetEntityUpdates()) > 0) {
      List<ProvisioningEntity> targetEntityUpdates = targetDaoSendEntityChangesToTargetRequest.getTargetEntityUpdates();
      
      this.updateEntities(new TargetDaoUpdateEntitiesRequest(targetEntityUpdates));
    }
    return null;
  }


  @Override
  public TargetDaoSendMembershipChangesToTargetResponse sendMembershipChangesToTarget(
      TargetDaoSendMembershipChangesToTargetRequest targetDaoSendMembershipChangesToTargetRequest) {

    if (this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()) {
      return null;
    }

    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanSendMembershipChangesToTarget(), false)) {
      
      boolean hasError = false;
      boolean commandLogStarted = false;
      try {
        commandLogStarted = commandLogStartLoggingIfConfigured();

        TargetDaoSendMembershipChangesToTargetResponse targetDaoSendMembershipChangesToTargetResponse = this.wrappedDao.sendMembershipChangesToTarget(targetDaoSendMembershipChangesToTargetRequest);
        if (logMemberships(targetDaoSendMembershipChangesToTargetRequest.getTargetMembershipInserts())) {
          hasError = true;
        }
        if (logMemberships(targetDaoSendMembershipChangesToTargetRequest.getTargetMembershipUpdates())) {
          hasError = true;
        }
        if (logMemberships(targetDaoSendMembershipChangesToTargetRequest.getTargetMembershipDeletes())) {
          hasError = true;
        }
        
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        Collection<List<ProvisioningMembership>> provisioningMembershipsLists = targetDaoSendMembershipChangesToTargetRequest.getTargetMembershipReplaces().values();
        
        List<ProvisioningMembership> provisioningMembershipsToLog = new ArrayList<ProvisioningMembership>();
        for (List<ProvisioningMembership> provisioningMemberships: provisioningMembershipsLists) {
          provisioningMembershipsToLog.addAll(provisioningMemberships);
        }
        
        if (logMemberships(provisioningMembershipsToLog)) {
          hasError = true;
        }
        return targetDaoSendMembershipChangesToTargetResponse;
      } catch (RuntimeException e) {
        hasError = true;
        throw e;
      } finally {
        commandLogFinallyBlock(commandLogStarted, hasError, "sendMembershipChangesToTarget");
      }

    }
    {
      List<ProvisioningMembership> targetMembershipDeletes = targetDaoSendMembershipChangesToTargetRequest.getTargetMembershipDeletes();
      TargetDaoDeleteMembershipsRequest targetDaoDeleteMembershipsRequest = new TargetDaoDeleteMembershipsRequest();
      targetDaoDeleteMembershipsRequest.setTargetMemberships(targetMembershipDeletes);
      this.deleteMemberships(targetDaoDeleteMembershipsRequest);
    }

    {
      List<ProvisioningMembership> targetMembershipInserts = targetDaoSendMembershipChangesToTargetRequest.getTargetMembershipInserts();
      
      this.insertMemberships(new TargetDaoInsertMembershipsRequest(targetMembershipInserts));
    }
    {
      List<ProvisioningMembership> targetMembershipUpdates = targetDaoSendMembershipChangesToTargetRequest.getTargetMembershipUpdates();
      
      this.updateMemberships(new TargetDaoUpdateMembershipsRequest(targetMembershipUpdates));
    }
    {
      Map<ProvisioningGroup, List<ProvisioningMembership>> targetMembershipReplaces = targetDaoSendMembershipChangesToTargetRequest.getTargetMembershipReplaces();
      
      for (ProvisioningGroup targetGroup: targetMembershipReplaces.keySet()) {
        
        this.replaceGroupMemberships(new TargetDaoReplaceGroupMembershipsRequest(targetGroup, targetMembershipReplaces.get(targetGroup)));
      }
      
      
    }
    return null;

  }

  @Override
  public TargetDaoReplaceGroupMembershipsResponse replaceGroupMemberships(TargetDaoReplaceGroupMembershipsRequest targetDaoReplaceGroupMembershipsRequest) {
    
    // note: an empty target membership list is NOT a no-op here. In replace mode a group is queued
    // for replacement precisely to make the target match Grouper, so an empty list means "the group
    // should have no members" and must still be sent (e.g. to clear the last remaining member).
    if (this.getGrouperProvisioner().retrieveGrouperProvisioningConfiguration().isReadOnly()) {
      return new TargetDaoReplaceGroupMembershipsResponse();
    }

    if (GrouperUtil.booleanValue(this.wrappedDao.getGrouperProvisionerDaoCapabilities().getCanReplaceGroupMemberships(), false)) {
      boolean hasError = false;
      boolean commandLogStarted = false;
      try {
        commandLogStarted = commandLogStartLoggingIfConfigured();
        TargetDaoReplaceGroupMembershipsResponse targetDaoReplaceGroupMembershipsResponse = this.wrappedDao.replaceGroupMemberships(targetDaoReplaceGroupMembershipsRequest);
        hasError = logMemberships(targetDaoReplaceGroupMembershipsRequest.getTargetMemberships());
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        for (ProvisioningMembership provisioningMembership : targetDaoReplaceGroupMembershipsRequest.getTargetMemberships()) { 
          if (provisioningMembership.getProvisioned() == null) {
            throw new RuntimeException("Dao did not set updated membership as provisioned: " + this.wrappedDao);
          }
        }
        // any delete memberships in this group are also processed
        for (ProvisioningMembershipWrapper provisioningMembershipWrapper: GrouperUtil.nonNull(this.getGrouperProvisioner().retrieveGrouperProvisioningData().getProvisioningMembershipWrappers())) { 
          
          if (provisioningMembershipWrapper.getProvisioningStateMembership().isDelete() 
                && StringUtils.equals(provisioningMembershipWrapper.getProvisioningGroupWrapper().getGroupId(), 
                    targetDaoReplaceGroupMembershipsRequest.getTargetGroup().getProvisioningGroupWrapper().getGroupId())) {
            provisioningMembershipWrapper.getTargetMembership().setProvisioned(true);
          }
        }

        return targetDaoReplaceGroupMembershipsResponse;
      } catch (RuntimeException e) {
        hasError = true;
        for (ProvisioningMembership targetMembership : targetDaoReplaceGroupMembershipsRequest.getTargetMemberships()) { 
          
          if (targetMembership.getProvisioned() == null) {
            targetMembership.setProvisioned(false);
          }
          if (targetMembership.getException() == null) {
            GrouperUtil.injectInException(e, targetMembership.toString());
            targetMembership.setException(e);
          }
        }
        logMemberships(targetDaoReplaceGroupMembershipsRequest.getTargetMemberships());
      } finally {
        commandLogFinallyBlock(commandLogStarted, hasError, "replaceGroupMemberships");
      }
      return null;
    }

    throw new RuntimeException("Dao cannot replace group memberships");
    
  }

  public void retrieveMembershipsEntityAttributesOneIndividual(
      List<GrouperCallable<Void>> GrouperCallables,
      List<ProvisioningEntity> inputEntitiesWithOneMembership,
      List<ProvisioningEntity> resultEntitiesWithOneMembership) {
    
    for (ProvisioningEntity entity: GrouperUtil.nonNull(inputEntitiesWithOneMembership)) {
      GrouperCallable<Void> GrouperCallable = new GrouperCallable<Void>("retrieveMembership_" + 
          this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {
  
        @Override
        public Void callLogic() {
          TargetDaoRetrieveMembershipRequest targetDaoRetrieveMembershipRequestLocal = new TargetDaoRetrieveMembershipRequest();
          targetDaoRetrieveMembershipRequestLocal.setTargetEntity(entity);
          TargetDaoRetrieveMembershipResponse targetDaoRetrieveMembershipResponseLocal = retrieveMembershipHelper(targetDaoRetrieveMembershipRequestLocal);
          synchronized(resultEntitiesWithOneMembership) {
            if (targetDaoRetrieveMembershipResponseLocal.getTargetEntity() != null) {
              resultEntitiesWithOneMembership.add(targetDaoRetrieveMembershipResponseLocal.getTargetEntity());
            }
          }
  
          return null;
        }
      };
      GrouperCallables.add(GrouperCallable);
    }
  
  }

  public void retrieveMembershipsEntityAttributesOnePlural(
      List<GrouperCallable<Void>> GrouperCallables, List<ProvisioningEntity> inputEntitiesWithOneMembership, List<ProvisioningEntity> resultEntitiesWithOneMembership) {
    
    int batchSize = this.getGrouperProvisioner().retrieveGrouperProvisioningBehavior().getProvisionerBatchingRetrieveEntities();
    int numberOfBatches = GrouperUtil.batchNumberOfBatches(inputEntitiesWithOneMembership, batchSize, true);

    final TargetProgressLabel progressLabel = new TargetProgressLabel("retrieving memberships", GrouperUtil.length(inputEntitiesWithOneMembership));

    for (int i=0;i<numberOfBatches;i++) {
      GrouperDaemonUtils.stopProcessingIfJobPaused();

      final List<ProvisioningEntity> batchTargetEntities = GrouperUtil.batchList(inputEntitiesWithOneMembership, batchSize, i);
      GrouperCallable<Void> GrouperCallable = new GrouperCallable<Void>("retrieveMemberships_" + this.getGrouperProvisioner().getConfigId() + "_" + this.getGrouperProvisioner().getInstanceId()) {

        @Override
        public Void callLogic() {
          TargetDaoRetrieveMembershipsRequest targetDaoRetrieveMembershipsRequestLocal = new TargetDaoRetrieveMembershipsRequest();
          targetDaoRetrieveMembershipsRequestLocal.setTargetEntities(batchTargetEntities);
          TargetDaoRetrieveMembershipsResponse targetDaoRetrieveMembershipsResponseLocal = retrieveMembershipsHelper(targetDaoRetrieveMembershipsRequestLocal);
          synchronized(resultEntitiesWithOneMembership) {
            resultEntitiesWithOneMembership.addAll(GrouperUtil.nonNull(targetDaoRetrieveMembershipsResponseLocal.getTargetEntities()));
          }
          progressLabel.batchCompleted(GrouperUtil.length(batchTargetEntities));
          return null;
        }
      };
      GrouperCallables.add(GrouperCallable);
    }
  
    
  }

}
