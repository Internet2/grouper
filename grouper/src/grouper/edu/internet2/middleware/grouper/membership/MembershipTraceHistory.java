/*******************************************************************************
 * Copyright 2026 Internet2
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 ******************************************************************************/
package edu.internet2.middleware.grouper.membership;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.hibernate.criterion.Criterion;
import org.hibernate.criterion.Restrictions;

import edu.internet2.middleware.grouper.Field;
import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupFinder;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Member;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningService;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningSettings;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningTarget;
import edu.internet2.middleware.grouper.audit.AuditEntry;
import edu.internet2.middleware.grouper.audit.AuditType;
import edu.internet2.middleware.grouper.audit.AuditTypeFinder;
import edu.internet2.middleware.grouper.audit.UserAuditQuery;
import edu.internet2.middleware.grouper.exception.GrouperSessionException;
import edu.internet2.middleware.grouper.hibernate.HibUtils;
import edu.internet2.middleware.grouper.internal.dao.QueryOptions;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.grouper.misc.GrouperSessionHandler;
import edu.internet2.middleware.grouper.pit.PITField;
import edu.internet2.middleware.grouper.pit.PITGroup;
import edu.internet2.middleware.grouper.pit.PITGroupSet;
import edu.internet2.middleware.grouper.pit.PITMember;
import edu.internet2.middleware.grouper.pit.PITMembership;
import edu.internet2.middleware.grouper.pit.PITMembershipView;
import edu.internet2.middleware.grouper.privs.AccessPrivilege;
import edu.internet2.middleware.grouper.privs.PrivilegeHelper;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMembership;
import edu.internet2.middleware.subject.Subject;

/**
 * <pre>
 * The history part of a membership trace, from point in time data (moved from the UI trace screen,
 * UiV2Membership).  The point in time tables are read as root, and every group is checked for the caller:
 *
 *  - former membership: when the subject has no current path, the path of the most recent membership that
 *    ended, each step with its end date (null if that step is still current).  If the caller cannot READ any
 *    group on that path (or a group on it was deleted), no step is returned and formerPathNotTraceable is true.
 *    A wheel or root caller sees every group
 *  - timeline: the moments the subject was added to or removed from a group on the visible current paths (or
 *    the former path), most recent first.  For each moment, the events around it (user audits, point in time
 *    membership starts and ends, provisioning in target starts and ends, each type optional), and whether the
 *    subject was in each group at the end of it: the path groups, plus a few groups the events name.  An event
 *    is left out (one at a time) if the caller cannot READ its group, or for provisioning, cannot view the
 *    target
 * </pre>
 * @author shilen
 */
public class MembershipTraceHistory {

  /**
   * one step of a former path: the subject (or the group before it on the path) was in this group
   */
  public static class MembershipTraceFormerStep {

    /** the point in time group of this step */
    private PITGroup pitGroup;

    /** when this step ended, null if it is still current */
    private Timestamp endTime;

    /**
     * @return the point in time group of this step (the group may since have been deleted)
     */
    public PITGroup getPitGroup() {
      return this.pitGroup;
    }

    /**
     * @return when this step ended, null if it is still current
     */
    public Timestamp getEndTime() {
      return this.endTime;
    }
  }

  /**
   * what happened in a timeline event
   */
  public static enum MembershipTraceTimelineEventType {

    /** user audit: a membership was added */
    USER_AUDIT_ADD_MEMBERSHIP,

    /** user audit: a membership was updated (e.g. its dates) */
    USER_AUDIT_UPDATE_MEMBERSHIP,

    /** user audit: a membership was removed */
    USER_AUDIT_DELETE_MEMBERSHIP,

    /** user audit: a group on the path was deleted */
    USER_AUDIT_DELETE_GROUP,

    /** point in time: the subject's membership (any kind) in a group started */
    POINT_IN_TIME_MEMBERSHIP_START,

    /** point in time: the subject's membership (any kind) in a group ended */
    POINT_IN_TIME_MEMBERSHIP_END,

    /** provisioning: the membership was put in a target */
    PROVISIONING_IN_TARGET_START,

    /** provisioning: the membership was taken out of a target */
    PROVISIONING_IN_TARGET_END;
  }

  /**
   * one event near a moment of the timeline.  which fields are set depends on the type
   */
  public static class MembershipTraceTimelineEvent {

    /** what happened */
    private MembershipTraceTimelineEventType type;

    /** when it happened */
    private Timestamp time;

    /** for user audit events */
    private AuditEntry auditEntry;

    /** for point in time events */
    private PITMembershipView pitMembership;

    /** for point in time events: the group of the membership */
    private PITGroup pitGroup;

    /** for provisioning events */
    private GcGrouperSyncMembership gcGrouperSyncMembership;

    /**
     * @return what happened
     */
    public MembershipTraceTimelineEventType getType() {
      return this.type;
    }

    /**
     * @return when it happened
     */
    public Timestamp getTime() {
      return this.time;
    }

    /**
     * @return the user audit, for user audit events
     */
    public AuditEntry getAuditEntry() {
      return this.auditEntry;
    }

    /**
     * @return the point in time membership, for point in time events
     */
    public PITMembershipView getPitMembership() {
      return this.pitMembership;
    }

    /**
     * @return the group of the point in time membership, for point in time events
     */
    public PITGroup getPitGroup() {
      return this.pitGroup;
    }

    /**
     * @return the provisioning membership, for provisioning events
     */
    public GcGrouperSyncMembership getGcGrouperSyncMembership() {
      return this.gcGrouperSyncMembership;
    }
  }

  /**
   * whether the subject was in a group at the end of a moment
   */
  public static class MembershipTraceTimelineState {

    /** the group */
    private PITGroup pitGroup;

    /** true if the subject was in the group */
    private boolean member;

    /**
     * @return the group
     */
    public PITGroup getPitGroup() {
      return this.pitGroup;
    }

    /**
     * @return true if the subject was in the group at the end of the moment
     */
    public boolean isMember() {
      return this.member;
    }
  }

  /**
   * a moment of the timeline: the subject was added to or removed from a path group around then
   */
  public static class MembershipTraceTimelineMoment {

    /** the moment, rounded to the second */
    private Timestamp momentOfInterest;

    /** start of the window events are looked for in */
    private Timestamp fromDate;

    /** end of the window events are looked for in, and the time the states are for */
    private Timestamp toDate;

    /** the events, by time */
    private List<MembershipTraceTimelineEvent> events = new ArrayList<MembershipTraceTimelineEvent>();

    /** whether the subject was in each group at toDate */
    private List<MembershipTraceTimelineState> states = new ArrayList<MembershipTraceTimelineState>();

    /**
     * @return the moment, rounded to the second
     */
    public Timestamp getMomentOfInterest() {
      return this.momentOfInterest;
    }

    /**
     * @return start of the window events are looked for in
     */
    public Timestamp getFromDate() {
      return this.fromDate;
    }

    /**
     * @return end of the window events are looked for in, and the time the states are for
     */
    public Timestamp getToDate() {
      return this.toDate;
    }

    /**
     * @return the events, by time
     */
    public List<MembershipTraceTimelineEvent> getEvents() {
      return this.events;
    }

    /**
     * @return whether the subject was in each group at toDate: the path groups first, then groups the events name
     */
    public List<MembershipTraceTimelineState> getStates() {
      return this.states;
    }
  }

  /** the caller, whose access is checked */
  private Subject callingSubject;

  /** ids of the groups on the visible current paths, for the timeline */
  private Set<String> currentPathGroupIds = new LinkedHashSet<String>();

  /** include user audit events in the timeline */
  private boolean timelineUserAudit = true;

  /** include point in time events in the timeline */
  private boolean timelinePointInTime = true;

  /** include provisioning events in the timeline */
  private boolean timelineProvisioning = true;

  /** how many groups the events name can be added to the states */
  private int timelineAdditionalStatesCount = 10;

  /** events are looked for this many seconds before and after each moment */
  private int timelineEventsTimeRangeInSeconds = 90;

  /** the timeline, most recent moment first, null if not asked for or the subject is not in point in time */
  private List<MembershipTraceTimelineMoment> timelineMoments = null;

  /** true if the timeline stopped at its most recent moments and older ones were left out */
  private boolean timelineOlderMomentsNotShown = false;

  /** point in time group of the traced group, null if not in point in time yet */
  private PITGroup pitGroup;

  /** point in time member of the subject, null if not in point in time yet */
  private PITMember pitMember;

  /** point in time field */
  private PITField pitField;

  /** the former path, null if there is none or it cannot be shown */
  private List<MembershipTraceFormerStep> formerSteps = null;

  /** true if there is a former path but the caller cannot see all of it */
  private boolean formerPathNotTraceable = false;

  /**
   * @param group the traced group
   * @param member the traced member
   * @param field the members list
   * @param callingSubject the caller
   */
  MembershipTraceHistory(Group group, Member member, Field field, Subject callingSubject) {
    this.callingSubject = callingSubject;
    this.pitGroup = GrouperDAOFactory.getFactory().getPITGroup().findBySourceIdActive(group.getId(), false);
    this.pitMember = GrouperDAOFactory.getFactory().getPITMember().findBySourceIdActive(member.getId(), false);
    this.pitField = GrouperDAOFactory.getFactory().getPITField().findBySourceIdActive(field.getId(), true);
  }

  /**
   * @return the former path, from the group the subject was directly in to the traced group, null if there is
   * no former membership or it cannot be shown (see isFormerPathNotTraceable)
   */
  public List<MembershipTraceFormerStep> getFormerSteps() {
    return this.formerSteps;
  }

  /**
   * @return true if there is a former membership but a group on its path cannot be read by the caller (or was
   * deleted), or the point in time records do not line up, so it is not shown
   */
  public boolean isFormerPathNotTraceable() {
    return this.formerPathNotTraceable;
  }

  /**
   * @return the timeline, most recent moment first (at most 11), null if not asked for or the subject is not in
   * point in time yet, empty if there is nothing to show (e.g. the group is not in point in time yet)
   */
  public List<MembershipTraceTimelineMoment> getTimelineMoments() {
    return this.timelineMoments;
  }

  /**
   * @return true if the timeline stopped at its most recent moments (at most 11) and older ones were left out
   */
  public boolean isTimelineOlderMomentsNotShown() {
    return this.timelineOlderMomentsNotShown;
  }

  /**
   * @param groupIds ids of groups on the visible current paths, whose membership changes make the moments
   */
  void addCurrentPathGroupIds(Collection<String> groupIds) {
    this.currentPathGroupIds.addAll(groupIds);
  }

  /**
   * @param theTimelineUserAudit include user audit events
   */
  void assignTimelineUserAudit(boolean theTimelineUserAudit) {
    this.timelineUserAudit = theTimelineUserAudit;
  }

  /**
   * @param theTimelinePointInTime include point in time events
   */
  void assignTimelinePointInTime(boolean theTimelinePointInTime) {
    this.timelinePointInTime = theTimelinePointInTime;
  }

  /**
   * @param theTimelineProvisioning include provisioning events
   */
  void assignTimelineProvisioning(boolean theTimelineProvisioning) {
    this.timelineProvisioning = theTimelineProvisioning;
  }

  /**
   * @param theTimelineAdditionalStatesCount how many groups the events name can be added to the states
   */
  void assignTimelineAdditionalStatesCount(int theTimelineAdditionalStatesCount) {
    this.timelineAdditionalStatesCount = theTimelineAdditionalStatesCount;
  }

  /**
   * @param theTimelineEventsTimeRangeInSeconds events are looked for this many seconds before and after each moment
   */
  void assignTimelineEventsTimeRangeInSeconds(int theTimelineEventsTimeRangeInSeconds) {
    this.timelineEventsTimeRangeInSeconds = theTimelineEventsTimeRangeInSeconds;
  }

  /**
   * build the timeline (moved from UiV2Membership.traceMembershipsHelperTimeline).  call after traceFormer
   * if the former path is wanted in it
   */
  void traceTimeline() {

    this.timelineMoments = null;
    this.timelineOlderMomentsNotShown = false;

    if (this.pitMember == null) {
      // not in point in time (yet)
      return;
    }

    // the groups whose memberships make the moments, and the members (subject and groups) the audits are about
    final Set<PITGroup> pitGroupsForTimelineStates = new LinkedHashSet<PITGroup>();
    final Set<String> memberIdsForTimelineAuditQuery = new LinkedHashSet<String>();
    memberIdsForTimelineAuditQuery.add(this.pitMember.getSourceId());

    if (this.currentPathGroupIds.size() > 0) {
      boolean isWheelOrRoot = PrivilegeHelper.isWheelOrRoot(this.callingSubject);
      for (PITGroup currentPathPITGroup : GrouperDAOFactory.getFactory().getPITGroup().findBySourceIdsActive(this.currentPathGroupIds)) {
        // until the change log catches up, the active point in time group can still be a deleted group with the same id
        if (isWheelOrRoot || this.canReadPITGroup(currentPathPITGroup)) {
          pitGroupsForTimelineStates.add(currentPathPITGroup);
        }
      }
      for (Member member : GrouperDAOFactory.getFactory().getMember().findBySubjectIds(this.currentPathGroupIds, "g:gsa")) {
        memberIdsForTimelineAuditQuery.add(member.getId());
      }
    }

    for (MembershipTraceFormerStep formerStep : GrouperUtil.nonNull(this.formerSteps)) {
      pitGroupsForTimelineStates.add(formerStep.pitGroup);
      for (PITMember currPITMember : GrouperDAOFactory.getFactory().getPITMember()
          .findPITMembersBySubjectIdSourceAndType(formerStep.pitGroup.getSourceId(), "g:gsa", "group")) {
        memberIdsForTimelineAuditQuery.add(currPITMember.getSourceId());
      }
    }

    final List<MembershipTraceTimelineMoment> moments = new ArrayList<MembershipTraceTimelineMoment>();

    GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {

      @Override
      public Object callback(GrouperSession theGrouperSession) throws GrouperSessionException {
        MembershipTraceHistory.this.traceTimelineAsRoot(pitGroupsForTimelineStates, memberIdsForTimelineAuditQuery, moments);
        return null;
      }
    });

    this.timelineMoments = moments;
  }

  /**
   * build the timeline, in a root session: every group is checked for the caller here
   * @param pitGroupsForTimelineStates groups on the path
   * @param memberIdsForTimelineAuditQuery member ids of the subject and the path groups
   * @param moments the moments are added here
   */
  private void traceTimelineAsRoot(Set<PITGroup> pitGroupsForTimelineStates, Set<String> memberIdsForTimelineAuditQuery,
      List<MembershipTraceTimelineMoment> moments) {

    boolean isWheelOrRoot = PrivilegeHelper.isWheelOrRoot(this.callingSubject);

    // moments of interest are whenever the subject was added to or removed from a group on the path
    TreeSet<Long> preliminaryMomentsOfInterest = new TreeSet<Long>();
    for (PITGroup pitGroupForMoments : pitGroupsForTimelineStates) {
      Set<PITMembershipView> pitMemberships = GrouperDAOFactory.getFactory().getPITMembershipView()
          .findAllByPITOwnerAndPITMemberAndPITField(pitGroupForMoments.getId(), this.pitMember.getId(), this.pitField.getId(), null, null, null);
      for (PITMembershipView pitMembership : pitMemberships) {
        if (pitMembership.getEndTime() != null) {
          if (!viewOverlaps(pitMembership)) {
            // no overlap in membership and group set so ignoring as not useful
            continue;
          }
          preliminaryMomentsOfInterest.add(roundToSecond(pitMembership.getEndTime().getTime()));
        }
        preliminaryMomentsOfInterest.add(roundToSecond(pitMembership.getStartTime().getTime()));
      }
    }

    if (preliminaryMomentsOfInterest.size() == 0) {
      return;
    }

    AuditType addGroupMembershipAuditType = AuditTypeFinder.find("membership", "addGroupMembership", true);
    AuditType updateGroupMembershipAuditType = AuditTypeFinder.find("membership", "updateGroupMembership", true);
    AuditType deleteGroupMembershipAuditType = AuditTypeFinder.find("membership", "deleteGroupMembership", true);
    AuditType deleteGroupAuditType = AuditTypeFinder.find("group", "deleteGroup", true);

    int maxStatesCount = pitGroupsForTimelineStates.size() + this.timelineAdditionalStatesCount;
    Set<PITGroup> pitGroupsForTimelineStatesWithAdditional = new LinkedHashSet<PITGroup>(pitGroupsForTimelineStates);
    Set<String> foundGroupIdsForAdditionalStates = new LinkedHashSet<String>();

    Map<String, GrouperProvisioningTarget> allProvisioningTargets = this.timelineProvisioning
        ? GrouperProvisioningSettings.getTargets(true) : null;

    long rangeMillis = this.timelineEventsTimeRangeInSeconds * 1000L;

    List<Long> preliminaryMomentsOfInterestDescList = new ArrayList<Long>(preliminaryMomentsOfInterest.descendingSet());
    int count = 0;
    for (int i = 0; i < preliminaryMomentsOfInterestDescList.size(); i++) {
      // like the UI: at most 11 moments
      if (count > 10) {
        this.timelineOlderMomentsNotShown = true;
        break;
      }
      count++;

      long momentOfInterest = preliminaryMomentsOfInterestDescList.get(i);
      long fromLong = momentOfInterest - rangeMillis;
      long toLong = momentOfInterest + rangeMillis;

      // moments whose windows overlap are combined
      while (true) {
        if ((i + 1) >= preliminaryMomentsOfInterestDescList.size()) {
          break;
        }
        long nextMomentOfInterest = preliminaryMomentsOfInterestDescList.get(i + 1);
        long nextToLong = nextMomentOfInterest + rangeMillis;
        if (nextToLong >= fromLong) {
          fromLong = nextMomentOfInterest - rangeMillis;
          i++;
        } else {
          break;
        }
      }

      MembershipTraceTimelineMoment moment = new MembershipTraceTimelineMoment();
      moment.momentOfInterest = new Timestamp(momentOfInterest);
      moment.fromDate = new Timestamp(fromLong);
      moment.toDate = new Timestamp(toLong);
      moments.add(moment);

      if (this.timelineUserAudit) {
        UserAuditQuery userAuditQuery = new UserAuditQuery();
        userAuditQuery.setQueryOptions(new QueryOptions().sortAsc("lastUpdatedDb"));
        userAuditQuery.setFromDate(moment.fromDate);
        userAuditQuery.setToDate(moment.toDate);

        List<Criterion> extraCriterion = new ArrayList<Criterion>();

        // members list only: these audit types are also written for custom lists, which can need more than READ to read
        String membersListFieldId = Group.getDefaultList().getId();
        for (AuditType auditType : GrouperUtil.toList(addGroupMembershipAuditType, updateGroupMembershipAuditType, deleteGroupMembershipAuditType)) {
          Criterion auditTypeCriterion = Restrictions.eq(AuditEntry.FIELD_AUDIT_TYPE_ID, auditType.getId());
          String auditEntryField = auditType.retrieveAuditEntryFieldForLabel("memberId");
          Criterion auditEntryFieldCriterion = Restrictions.in(auditEntryField, memberIdsForTimelineAuditQuery);
          Criterion auditEntryListCriterion = Restrictions.eq(auditType.retrieveAuditEntryFieldForLabel("fieldId"), membersListFieldId);
          extraCriterion.add(HibUtils.listCrit(auditTypeCriterion, auditEntryFieldCriterion, auditEntryListCriterion));
        }

        // path groups that were deleted in this window
        Set<String> deletedGroupIds = new LinkedHashSet<String>();
        for (PITGroup pitGroupForState : pitGroupsForTimelineStates) {
          if (!pitGroupForState.isActive()) {
            if (pitGroupForState.getEndTime().getTime() >= fromLong && pitGroupForState.getEndTime().getTime() <= toLong) {
              deletedGroupIds.add(pitGroupForState.getSourceId());
            }
          }
        }

        if (deletedGroupIds.size() > 0) {
          Criterion auditTypeCriterion = Restrictions.eq(AuditEntry.FIELD_AUDIT_TYPE_ID, deleteGroupAuditType.getId());
          String auditEntryField = deleteGroupAuditType.retrieveAuditEntryFieldForLabel("id");
          Criterion auditEntryFieldCriterion = Restrictions.in(auditEntryField, deletedGroupIds);
          extraCriterion.add(HibUtils.listCrit(auditTypeCriterion, auditEntryFieldCriterion));
        }

        userAuditQuery.setExtraCriterion(HibUtils.listCritOr(extraCriterion));

        for (AuditEntry userAudit : userAuditQuery.execute()) {

          MembershipTraceTimelineEventType eventType = null;
          String groupIdLabel = "groupId";
          if (userAudit.getAuditTypeId().equals(addGroupMembershipAuditType.getId())) {
            eventType = MembershipTraceTimelineEventType.USER_AUDIT_ADD_MEMBERSHIP;
          } else if (userAudit.getAuditTypeId().equals(updateGroupMembershipAuditType.getId())) {
            eventType = MembershipTraceTimelineEventType.USER_AUDIT_UPDATE_MEMBERSHIP;
          } else if (userAudit.getAuditTypeId().equals(deleteGroupMembershipAuditType.getId())) {
            eventType = MembershipTraceTimelineEventType.USER_AUDIT_DELETE_MEMBERSHIP;
          } else if (userAudit.getAuditTypeId().equals(deleteGroupAuditType.getId())) {
            eventType = MembershipTraceTimelineEventType.USER_AUDIT_DELETE_GROUP;
            groupIdLabel = "id";
          } else {
            continue;
          }

          // a deleted group is not found, so only wheel or root sees its delete
          String userAuditGroupId = userAudit.retrieveStringValue(groupIdLabel);
          Group group = userAuditGroupId == null ? null : GroupFinder.findByUuid(userAuditGroupId, false);

          // an audit from before the group was created is about a deleted group with the same id
          if (!isWheelOrRoot && (group == null || beforeGroupCreated(userAudit.getCreatedOn(), group)
              || !group.canHavePrivilege(this.callingSubject, AccessPrivilege.READ.getName(), false))) {
            continue;
          }

          MembershipTraceTimelineEvent event = new MembershipTraceTimelineEvent();
          event.type = eventType;
          event.time = userAudit.getCreatedOn();
          event.auditEntry = userAudit;
          moment.events.add(event);

          if (group != null) {
            if (!foundGroupIdsForAdditionalStates.contains(group.getId()) && pitGroupsForTimelineStatesWithAdditional.size() < maxStatesCount) {
              foundGroupIdsForAdditionalStates.add(group.getId());
              PITGroup pitGroupForState = pitGroupForState(group.getId(), isWheelOrRoot);
              if (pitGroupForState != null) {
                pitGroupsForTimelineStatesWithAdditional.add(pitGroupForState);
              }
            }
          }
        }
      }

      if (this.timelinePointInTime) {
        Set<PITMembershipView> pitMembershipsStarted = GrouperDAOFactory.getFactory().getPITMembershipView()
            .findAllByPITMemberAndPITFieldAndStartTimeRange(this.pitMember.getId(), this.pitField.getId(), moment.fromDate, moment.toDate);
        for (PITMembershipView pitMembershipStarted : pitMembershipsStarted) {
          PITGroup currentPITGroup = GrouperDAOFactory.getFactory().getPITGroup().findById(pitMembershipStarted.getOwnerGroupId(), true);
          if (!isWheelOrRoot && !this.canReadPITGroup(currentPITGroup)) {
            continue;
          }
          MembershipTraceTimelineEvent event = new MembershipTraceTimelineEvent();
          event.type = MembershipTraceTimelineEventType.POINT_IN_TIME_MEMBERSHIP_START;
          event.time = pitMembershipStarted.getStartTime();
          event.pitMembership = pitMembershipStarted;
          event.pitGroup = currentPITGroup;
          moment.events.add(event);

          if (pitGroupsForTimelineStatesWithAdditional.size() < maxStatesCount) {
            pitGroupsForTimelineStatesWithAdditional.add(currentPITGroup);
          }
        }

        Set<PITMembershipView> pitMembershipsEnded = GrouperDAOFactory.getFactory().getPITMembershipView()
            .findAllByPITMemberAndPITFieldAndEndTimeRange(this.pitMember.getId(), this.pitField.getId(), moment.fromDate, moment.toDate);
        for (PITMembershipView pitMembershipEnded : pitMembershipsEnded) {
          PITGroup currentPITGroup = GrouperDAOFactory.getFactory().getPITGroup().findById(pitMembershipEnded.getOwnerGroupId(), true);
          if (!isWheelOrRoot && !this.canReadPITGroup(currentPITGroup)) {
            continue;
          }
          MembershipTraceTimelineEvent event = new MembershipTraceTimelineEvent();
          event.type = MembershipTraceTimelineEventType.POINT_IN_TIME_MEMBERSHIP_END;
          event.time = pitMembershipEnded.getEndTime();
          event.pitMembership = pitMembershipEnded;
          event.pitGroup = currentPITGroup;
          moment.events.add(event);

          if (pitGroupsForTimelineStatesWithAdditional.size() < maxStatesCount) {
            pitGroupsForTimelineStatesWithAdditional.add(currentPITGroup);
          }
        }
      }

      if (this.timelineProvisioning) {
        for (int startOrEnd = 0; startOrEnd < 2; startOrEnd++) {
          boolean start = startOrEnd == 0;
          List<GcGrouperSyncMembership> gcGrouperSyncMemberships = start
              ? GrouperProvisioningService.retrieveGcGrouperSyncMembershipsByMemberIdAndInTargetStartTimeRange(this.pitMember.getSourceId(), moment.fromDate, moment.toDate)
              : GrouperProvisioningService.retrieveGcGrouperSyncMembershipsByMemberIdAndInTargetEndTimeRange(this.pitMember.getSourceId(), moment.fromDate, moment.toDate);

          for (GcGrouperSyncMembership gcGrouperSyncMembership : GrouperUtil.nonNull(gcGrouperSyncMemberships)) {
            String currentGroupId = gcGrouperSyncMembership.getGrouperSyncGroup().getGroupId();

            Timestamp eventTime = start ? gcGrouperSyncMembership.getInTargetStart() : gcGrouperSyncMembership.getInTargetEnd();

            if (!isWheelOrRoot) {
              Group currentGroup = GroupFinder.findByUuid(currentGroupId, false);
              GrouperProvisioningTarget currentGrouperProvisioningTarget = allProvisioningTargets.get(gcGrouperSyncMembership.getGrouperSync().getProvisionerName());
              // a sync row from before the group was created is about a deleted group with the same id, also a removal
              // after it was created of a membership provisioned before
              if (currentGroup == null || currentGrouperProvisioningTarget == null || beforeGroupCreated(eventTime, currentGroup)
                  || beforeGroupCreated(gcGrouperSyncMembership.getInTargetStart(), currentGroup)
                  || !GrouperProvisioningService.isTargetViewable(currentGrouperProvisioningTarget, this.callingSubject, currentGroup)
                  || !currentGroup.canHavePrivilege(this.callingSubject, AccessPrivilege.READ.getName(), false)) {
                continue;
              }
            }

            MembershipTraceTimelineEvent event = new MembershipTraceTimelineEvent();
            event.type = start ? MembershipTraceTimelineEventType.PROVISIONING_IN_TARGET_START : MembershipTraceTimelineEventType.PROVISIONING_IN_TARGET_END;
            event.time = eventTime;
            event.gcGrouperSyncMembership = gcGrouperSyncMembership;
            moment.events.add(event);

            if (!foundGroupIdsForAdditionalStates.contains(currentGroupId) && pitGroupsForTimelineStatesWithAdditional.size() < maxStatesCount) {
              foundGroupIdsForAdditionalStates.add(currentGroupId);
              PITGroup pitGroupForState = pitGroupForState(currentGroupId, isWheelOrRoot);
              if (pitGroupForState != null) {
                pitGroupsForTimelineStatesWithAdditional.add(pitGroupForState);
              }
            }
          }
        }
      }

      // by time, the order found for the same time
      Collections.sort(moment.events, new Comparator<MembershipTraceTimelineEvent>() {

        @Override
        public int compare(MembershipTraceTimelineEvent event1, MembershipTraceTimelineEvent event2) {
          long time1 = event1.time == null ? 0 : event1.time.getTime();
          long time2 = event2.time == null ? 0 : event2.time.getTime();
          return time1 < time2 ? -1 : (time1 == time2 ? 0 : 1);
        }
      });
    }

    // the states, after every moment's events, since the events add groups to them
    for (MembershipTraceTimelineMoment moment : moments) {
      for (PITGroup pitGroupForState : pitGroupsForTimelineStatesWithAdditional) {
        Set<PITMembershipView> pitMembershipsForState = GrouperDAOFactory.getFactory().getPITMembershipView()
            .findAllByPITOwnerAndPITMemberAndPITField(pitGroupForState.getId(), this.pitMember.getId(), this.pitField.getId(),
                moment.toDate, moment.toDate, null);
        MembershipTraceTimelineState state = new MembershipTraceTimelineState();
        state.pitGroup = pitGroupForState;
        state.member = pitMembershipsForState.size() > 0;
        moment.states.add(state);
      }
    }
  }

  /**
   * like PITGroup.getMembers: the history of a deleted group is for wheel or root only.  a group recreated with the
   * same id has a new point in time group, so READ on it does not open the old one
   * @param pitGroup
   * @return true if the point in time group is the current one and the caller can READ the group
   */
  private boolean canReadPITGroup(PITGroup pitGroup) {
    if (!pitGroup.isActive()) {
      return false;
    }
    Group group = GroupFinder.findByUuid(pitGroup.getSourceId(), false);
    return group != null && samePITGroup(pitGroup, group)
        && group.canHavePrivilege(this.callingSubject, AccessPrivilege.READ.getName(), false);
  }

  /**
   * until the change log catches up, the point in time group of a deleted group is still active, so a group
   * recreated with the same id would match it.  the internal id is new for the new group
   * @param pitGroup
   * @param group
   * @return true only if both internal ids are known and equal (upgrade task V17 fills them in): fail closed
   */
  private static boolean samePITGroup(PITGroup pitGroup, Group group) {
    if (pitGroup.getSourceInternalId() == null || group.getInternalId() == null) {
      return false;
    }
    return pitGroup.getSourceInternalId().equals(group.getInternalId());
  }

  /**
   * @param pitMembershipView
   * @return when the membership and group set were both active, in microseconds as stored (the view's
   * getStartTime is rounded to milliseconds)
   */
  private static long viewStartMicros(PITMembershipView pitMembershipView) {
    return Math.max(pitMembershipView.getMembershipStartTimeDb(), pitMembershipView.getGroupSetStartTimeDb());
  }

  /**
   * @param pitMembershipView
   * @return when the membership or the group set ended first, in microseconds as stored, or null if neither ended
   */
  private static Long viewEndMicros(PITMembershipView pitMembershipView) {
    Long membershipEnd = pitMembershipView.getMembershipEndTimeDb();
    Long groupSetEnd = pitMembershipView.getGroupSetEndTimeDb();
    if (membershipEnd == null) {
      return groupSetEnd;
    }
    if (groupSetEnd == null) {
      return membershipEnd;
    }
    return Math.min(membershipEnd, groupSetEnd);
  }

  /**
   * the point in time view joins a membership with a group set even if one ended before the other started.  only
   * a row where they really overlapped means the subject was in the group through this path
   * @param pitMembershipView
   * @return true if the membership and the group set were active at the same time, compared in microseconds
   */
  private static boolean viewOverlaps(PITMembershipView pitMembershipView) {
    Long endMicros = viewEndMicros(pitMembershipView);
    return endMicros == null || viewStartMicros(pitMembershipView) < endMicros;
  }

  /**
   * a record that is part of a path was active for all of the path's time.  a record that only touches it (e.g.
   * a membership that started when the path ended) is not
   * @param startMicros
   * @param endMicros null if still active
   * @param pathStartMicros
   * @param pathEndMicros
   * @return true if the record started on or before the path started and ended on or after the path ended (or
   * has not ended), compared in microseconds as stored
   */
  private static boolean coversPath(Long startMicros, Long endMicros, long pathStartMicros, long pathEndMicros) {
    return startMicros != null && startMicros <= pathStartMicros && (endMicros == null || endMicros >= pathEndMicros);
  }

  /**
   * @param time
   * @param group
   * @return true if the time is before the group was created, i.e. it is about an older group with the same id
   */
  private static boolean beforeGroupCreated(Timestamp time, Group group) {
    return time != null && time.getTime() < group.getCreateTimeLong();
  }

  /**
   * @param groupId
   * @param isWheelOrRoot
   * @return the point in time group of the current group with this id.  wheel or root also get an older one if
   * there is no current one (the group was deleted).  null if none
   */
  private static PITGroup pitGroupForState(String groupId, boolean isWheelOrRoot) {
    PITGroup pitGroup = GrouperDAOFactory.getFactory().getPITGroup().findBySourceIdActive(groupId, false);
    if (isWheelOrRoot) {
      if (pitGroup == null) {
        Set<PITGroup> pitGroups = GrouperDAOFactory.getFactory().getPITGroup().findBySourceId(groupId, false);
        if (pitGroups.size() > 0) {
          pitGroup = pitGroups.iterator().next();
        }
      }
      return pitGroup;
    }
    // the history of a deleted group is for wheel or root only, also while the change log catches up
    if (pitGroup == null) {
      return null;
    }
    Group group = GroupFinder.findByUuid(groupId, false);
    if (group == null || !samePITGroup(pitGroup, group)) {
      return null;
    }
    return pitGroup;
  }

  /**
   * @param millis
   * @return the time rounded to the nearest second
   */
  private static long roundToSecond(long millis) {
    return ((millis + 500) / 1000) * 1000;
  }

  /**
   * find the path of the most recent membership that ended
   */
  void traceFormer() {

    this.formerSteps = null;
    this.formerPathNotTraceable = false;

    if (this.pitGroup == null || this.pitMember == null) {
      // not in point in time (yet)
      return;
    }

    final List<MembershipTraceFormerStep> steps = new ArrayList<MembershipTraceFormerStep>();

    String result = (String)GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {

      @Override
      public Object callback(GrouperSession theGrouperSession) throws GrouperSessionException {

        Set<PITMembershipView> pitMemberships = GrouperDAOFactory.getFactory().getPITMembershipView()
            .findAllByPITOwnerAndPITMemberAndPITField(MembershipTraceHistory.this.pitGroup.getId(),
                MembershipTraceHistory.this.pitMember.getId(), MembershipTraceHistory.this.pitField.getId(), null, null, null);

        // the most recent membership that ended
        PITMembershipView latestPITMembership = null;
        for (PITMembershipView pitMembership : pitMemberships) {
          if (pitMembership.getEndTime() != null) {
            if (!viewOverlaps(pitMembership)) {
              // the membership ended before the group set started (or the other way around): the subject was never
              // in the group through this path, like the timeline
              continue;
            }
            if (latestPITMembership == null || viewEndMicros(latestPITMembership) < viewEndMicros(pitMembership)) {
              latestPITMembership = pitMembership;
            }
          }
        }

        if (latestPITMembership == null) {
          return "none";
        }

        boolean isWheelOrRoot = PrivilegeHelper.isWheelOrRoot(MembershipTraceHistory.this.callingSubject);

        // each step is the record that was active for all of this path's time, not the most recent one: the subject
        // may have rejoined since, or a group may have left the next one later.  in microseconds, as stored
        final long pathStartMicros = viewStartMicros(latestPITMembership);
        final long pathEndMicros = viewEndMicros(latestPITMembership);

        // walk the group sets from the group the subject was directly in up to the traced group
        String pitGroupSetId = latestPITMembership.getGroupSetId();
        PITGroup previousMemberPITGroup = null;
        boolean firstNode = true;
        while (true) {
          PITGroupSet pitGroupSet = GrouperDAOFactory.getFactory().getPITGroupSet().findById(pitGroupSetId, true);
          PITGroup memberPITGroup = pitGroupSet.getMemberPITGroup();

          // the whole path or nothing: a step the caller cannot read (or a deleted group) hides the path
          if (!isWheelOrRoot && !MembershipTraceHistory.this.canReadPITGroup(memberPITGroup)) {
            return "notTraceable";
          }

          MembershipTraceFormerStep step = new MembershipTraceFormerStep();
          step.pitGroup = memberPITGroup;

          if (firstNode) {
            // the subject's own membership in this group, active for all of the path's time
            Set<PITMembership> immediatePITMemberships = GrouperDAOFactory.getFactory().getPITMembership()
                .findAllByPITOwnerAndPITMemberAndPITField(memberPITGroup.getId(), MembershipTraceHistory.this.pitMember.getId(),
                    MembershipTraceHistory.this.pitField.getId());
            PITMembership pathImmediatePITMembership = null;
            for (PITMembership immediatePITMembership : immediatePITMemberships) {
              if (coversPath(immediatePITMembership.getStartTimeDb(), immediatePITMembership.getEndTimeDb(), pathStartMicros, pathEndMicros)) {
                pathImmediatePITMembership = immediatePITMembership;
                break;
              }
            }
            if (pathImmediatePITMembership == null) {
              // the data does not line up: do not guess
              return "notTraceable";
            }
            step.endTime = pathImmediatePITMembership.getEndTime();
          } else {
            // this group's membership in the next group, active for all of the path's time
            Set<PITGroupSet> immediatePITGroupSets = GrouperDAOFactory.getFactory().getPITGroupSet()
                .findAllImmediateByPITOwnerAndPITMemberAndPITField(memberPITGroup.getId(), previousMemberPITGroup.getId(),
                    MembershipTraceHistory.this.pitField.getId());
            PITGroupSet pathImmediatePITGroupSet = null;
            for (PITGroupSet immediatePITGroupSet : immediatePITGroupSets) {
              if (coversPath(immediatePITGroupSet.getStartTimeDb(), immediatePITGroupSet.getEndTimeDb(), pathStartMicros, pathEndMicros)) {
                pathImmediatePITGroupSet = immediatePITGroupSet;
                break;
              }
            }
            if (pathImmediatePITGroupSet == null) {
              // the data does not line up: do not guess
              return "notTraceable";
            }
            step.endTime = pathImmediatePITGroupSet.getEndTime();
          }

          steps.add(step);
          firstNode = false;

          if (pitGroupSet.getDepth() < 1) {
            break;
          }
          pitGroupSetId = pitGroupSet.getParentId();
          previousMemberPITGroup = memberPITGroup;
        }
        return "found";
      }
    });

    if ("found".equals(result)) {
      this.formerSteps = steps;
    } else if ("notTraceable".equals(result)) {
      this.formerPathNotTraceable = true;
    }
  }
}
