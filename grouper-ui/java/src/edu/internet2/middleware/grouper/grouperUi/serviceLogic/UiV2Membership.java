/*******************************************************************************
 * Copyright 2014 Internet2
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
package edu.internet2.middleware.grouper.grouperUi.serviceLogic;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.apache.commons.lang3.StringUtils;

import edu.internet2.middleware.grouper.Field;
import edu.internet2.middleware.grouper.FieldFinder;
import edu.internet2.middleware.grouper.FieldType;
import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Member;
import edu.internet2.middleware.grouper.MemberFinder;
import edu.internet2.middleware.grouper.Membership;
import edu.internet2.middleware.grouper.MembershipFinder;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningSettings;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.audit.AuditType;
import edu.internet2.middleware.grouper.audit.AuditTypeFinder;
import edu.internet2.middleware.grouper.exception.GrouperSessionException;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiAttributeDef;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiGcGrouperSyncMembership;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiGroup;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiMembership;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiMembershipSubjectContainer;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiPITGroup;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiStem;
import edu.internet2.middleware.grouper.grouperUi.beans.json.GuiResponseJs;
import edu.internet2.middleware.grouper.grouperUi.beans.json.GuiScreenAction;
import edu.internet2.middleware.grouper.grouperUi.beans.json.GuiScreenAction.GuiMessageType;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.GrouperRequestContainer;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.GuiAuditEntry;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.GuiGroupRestrictedFactor;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.MembershipGuiContainer;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.TextContainer;
import edu.internet2.middleware.grouper.membership.MembershipContainer;
import edu.internet2.middleware.grouper.membership.MembershipResult;
import edu.internet2.middleware.grouper.membership.MembershipSubjectContainer;
import edu.internet2.middleware.grouper.membership.MembershipTrace;
import edu.internet2.middleware.grouper.membership.MembershipTrace.MembershipTracePath;
import edu.internet2.middleware.grouper.membership.MembershipTrace.MembershipTraceStep;
import edu.internet2.middleware.grouper.membership.MembershipTraceHistory.MembershipTraceFormerStep;
import edu.internet2.middleware.grouper.membership.MembershipTraceHistory.MembershipTraceTimelineEvent;
import edu.internet2.middleware.grouper.membership.MembershipTraceHistory.MembershipTraceTimelineEventType;
import edu.internet2.middleware.grouper.membership.MembershipTraceHistory.MembershipTraceTimelineMoment;
import edu.internet2.middleware.grouper.membership.MembershipTraceHistory.MembershipTraceTimelineState;
import edu.internet2.middleware.grouper.membership.MembershipType;
import edu.internet2.middleware.grouper.misc.GrouperSessionHandler;
import edu.internet2.middleware.grouper.pit.PITGroup;
import edu.internet2.middleware.grouper.pit.PITMembershipView;
import edu.internet2.middleware.grouper.privs.AccessPrivilege;
import edu.internet2.middleware.grouper.privs.AttributeDefPrivilege;
import edu.internet2.middleware.grouper.ui.GrouperUiFilter;
import edu.internet2.middleware.grouper.ui.util.GrouperUiConfig;
import edu.internet2.middleware.grouper.ui.util.GrouperUiUserData;
import edu.internet2.middleware.grouper.userData.GrouperUserDataApi;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMembership;
import edu.internet2.middleware.subject.Subject;

/**
 * operations on memberships
 * @author mchyzer
 *
 */
public class UiV2Membership {

  /**
   * get the field from the request
   * @param request
   * @return the field or null if not found
   */
  public static Field retrieveFieldHelper(HttpServletRequest request, boolean displayErrorIfProblem) {
  
    //initialize the bean
    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
    
    MembershipGuiContainer guiMembershipContainer = grouperRequestContainer.getMembershipGuiContainer();

    Field field = null;
  
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

    String fieldId = request.getParameter("fieldId");
    String fieldName = request.getParameter("field");

    if (StringUtils.isBlank(fieldName)) {
      fieldName = request.getParameter("fieldName");
    }
    
    boolean addedError = false;
    
    if (StringUtils.isBlank(fieldId) && StringUtils.isBlank(fieldName)) {
      if (!displayErrorIfProblem) {
        return null;
      }
      guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
          TextContainer.retrieveFromRequest().getText().get("membershipCantFindFieldId")));
      addedError = true;
    }
    
    if (!StringUtils.isBlank(fieldId)) {
      field = FieldFinder.findById(fieldId, false);
    } else if (!StringUtils.isBlank(fieldName)) {
      field = FieldFinder.find(fieldName, false);
    }
    
    if (field != null) {
      guiMembershipContainer.setField(field);      

    } else {
      
      if (!addedError) {
        if (!displayErrorIfProblem) {
          return null;
        }
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("membershipCantFindField")));
        addedError = true;
      }
      
    }
  
    //go back to the main screen, cant find group
    if (addedError) {
      if (displayErrorIfProblem) {
        guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
            "/WEB-INF/grouperUi2/index/indexMain.jsp"));
      }
    }

    return field;
  }
  
  /**
   * trace membership
   * @param request
   * @param response
   */
  public void traceMembership(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;

    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
    
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);

      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

      Group group = UiV2Group.retrieveGroupHelper(request, AccessPrivilege.READ).getGroup();

      if (group == null) {
        return;
      }
  
      Subject subject = UiV2Subject.retrieveSubjectHelper(request, true);

      if (subject == null) {
        return;
      }
      
      Member member = MemberFinder.findBySubject(grouperSession, subject, false);

      if (member == null) {
        
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("membershipTraceNoMembershipFound")));
        
        return;
      }
      
      Field field = UiV2Membership.retrieveFieldHelper(request, true);
      
      if (field == null) {
        return;
      }

      // this screen traces the members list only (the screen's links always send it), not custom lists or privileges
      if (!field.equals(Group.getDefaultList())) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error,
            TextContainer.retrieveFromRequest().getText().get("membershipCantFindField")));
        return;
      }

      MembershipGuiContainer membershipGuiContainer = grouperRequestContainer.getMembershipGuiContainer();

      //see where to go back to
      if (StringUtils.equalsIgnoreCase(request.getParameter("backTo"), "subject")) {
        membershipGuiContainer.setTraceMembershipFromSubject(true);
      }
      if (StringUtils.equalsIgnoreCase(request.getParameter("backTo"), "membership")) {
        membershipGuiContainer.setTraceMembershipFromMembership(true);
      }
      
      membershipGuiContainer.setTraceMembershipTimelineShowUserAudit(GrouperUtil.booleanValue(request.getParameter("showUserAudit"), true));
      membershipGuiContainer.setTraceMembershipTimelineShowPITAudit(GrouperUtil.booleanValue(request.getParameter("showPITAudit"), true));
      membershipGuiContainer.setTraceMembershipTimelineShowProvisioningEvents(GrouperUtil.booleanValue(request.getParameter("showProvisioningEvents"), true));

      //this is a subobject
      grouperRequestContainer.getGroupContainer().getGuiGroup().setShowBreadcrumbLink(true);
      grouperRequestContainer.getSubjectContainer().getGuiSubject().setShowBreadcrumbLink(true);

      // the trace logic is in the API, this renders it.  the former path and timeline are only for the members list
      boolean showTimeline = GrouperUtil.booleanValue(request.getParameter("showTimeline"), false);
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(group).assignSubject(subject)
          .assignField(field).assignIncludeFormer(true).assignIncludeTimeline(showTimeline)
          .assignTimelineUserAudit(membershipGuiContainer.isTraceMembershipTimelineShowUserAudit())
          .assignTimelinePointInTime(membershipGuiContainer.isTraceMembershipTimelineShowPITAudit())
          // provisioning events only if provisioning is enabled in the UI, like the provisioning screens
          .assignTimelineProvisioning(membershipGuiContainer.isTraceMembershipTimelineShowProvisioningEvents()
              && GrouperProvisioningSettings.provisioningInUiEnabled())
          .assignTimelineAdditionalStatesCount(GrouperUiConfig.retrieveConfig().propertyValueInt("uiV2.membership.traceAdditionalStatesCount", 10))
          .assignTimelineEventsTimeRangeInSeconds(GrouperUiConfig.retrieveConfig().propertyValueInt("uiV2.membership.traceEventsTimeRangeInSeconds", 90))
          .trace();

      traceMembershipHelperCurrent(membershipTrace);
      traceMembershipsHelperFormer(membershipTrace.getFormerSteps());
      traceMembershipsHelperTimeline(membershipTrace.getTimelineMoments());

      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/membership/traceMembership.jsp"));

    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
  }
  
  /**
   * render the former path from the trace API (MembershipTraceHistory): nothing if there is none or the caller
   * cannot see all of it
   * @param formerSteps
   */
  private void traceMembershipsHelperFormer(List<MembershipTraceFormerStep> formerSteps) {

    if (GrouperUtil.length(formerSteps) == 0) {
      return;
    }

    // text should be rendered as the logged in user to ensure subject privacy
    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
    MembershipGuiContainer membershipGuiContainer = grouperRequestContainer.getMembershipGuiContainer();
    
    StringBuilder result = new StringBuilder();
    
    int pathLineNumber = 0;
    membershipGuiContainer.setLineNumber(pathLineNumber);
    
    for (int i = 0; i < formerSteps.size(); i++) {
      PITGroup memberPITGroup = formerSteps.get(i).getPitGroup();
      Timestamp endTime = formerSteps.get(i).getEndTime();

      if (i == 0) {
        if (endTime == null) {
          result.append(TextContainer.retrieveFromRequest().getText().get("pitMembershipTracePathFirstLineCurrentMembership")).append("\n");
        } else {
          membershipGuiContainer.setGuiAuditDateCurrent(endTime);
          result.append(TextContainer.retrieveFromRequest().getText().get("pitMembershipTracePathFirstLinePreviousMembership")).append("\n");
        }
      } else {
        if (endTime == null) {
          result.append(TextContainer.retrieveFromRequest().getText().get("pitMembershipTraceGroupMemberOfCurrentMembership")).append("\n");
        } else {
          membershipGuiContainer.setGuiAuditDateCurrent(endTime);
          result.append(TextContainer.retrieveFromRequest().getText().get("pitMembershipTraceGroupMemberOfPreviousMembership")).append("\n");
        }
      }
      
      pathLineNumber++;
      membershipGuiContainer.setLineNumber(pathLineNumber);

      membershipGuiContainer.setGuiPITGroupCurrent(new GuiPITGroup(memberPITGroup));
      
      result.append(TextContainer.retrieveFromRequest().getText().get("pitMembershipTraceGroupLine")).append("\n");
      
      pathLineNumber++;
      membershipGuiContainer.setLineNumber(pathLineNumber);
    }
    
    if (result.length() > 0) {
      grouperRequestContainer.getMembershipGuiContainer().setTracePITMembershipString(result.toString());
    }
  }
  
  /**
   * render the timeline from the trace API (MembershipTraceHistory)
   * @param timelineMoments
   */
  private void traceMembershipsHelperTimeline(List<MembershipTraceTimelineMoment> timelineMoments) {

    if (GrouperUtil.length(timelineMoments) == 0) {
      return;
    }

    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
    MembershipGuiContainer membershipGuiContainer = grouperRequestContainer.getMembershipGuiContainer();

    AuditType addGroupMembershipAuditType = AuditTypeFinder.find("membership", "addGroupMembership", true);
    AuditType updateGroupMembershipAuditType = AuditTypeFinder.find("membership", "updateGroupMembership", true);
    AuditType deleteGroupMembershipAuditType = AuditTypeFinder.find("membership", "deleteGroupMembership", true);
    AuditType deleteGroupAuditType = AuditTypeFinder.find("group", "deleteGroup", true);

    // the events by type for each moment, as the rendering below uses them
    List<Timestamp> momentsOfInterest = new ArrayList<Timestamp>();
    Map<Timestamp, List<GuiAuditEntry>> eventsUserAudits = new LinkedHashMap<Timestamp, List<GuiAuditEntry>>();
    Map<Timestamp, List<PITGroup>> eventsPITAddMembershipGroup = new LinkedHashMap<Timestamp, List<PITGroup>>();
    Map<Timestamp, List<PITMembershipView>> eventsPITAddMembership = new LinkedHashMap<Timestamp, List<PITMembershipView>>();
    Map<Timestamp, List<PITGroup>> eventsPITDeleteMembershipGroup = new LinkedHashMap<Timestamp, List<PITGroup>>();
    Map<Timestamp, List<PITMembershipView>> eventsPITDeleteMembership = new LinkedHashMap<Timestamp, List<PITMembershipView>>();
    Map<Timestamp, List<GcGrouperSyncMembership>> eventsProvisioningInTargetStart = new LinkedHashMap<Timestamp, List<GcGrouperSyncMembership>>();
    Map<Timestamp, List<GcGrouperSyncMembership>> eventsProvisioningInTargetEnd = new LinkedHashMap<Timestamp, List<GcGrouperSyncMembership>>();
    Map<Timestamp, Map<PITGroup, Boolean>> states = new LinkedHashMap<Timestamp, Map<PITGroup, Boolean>>();

    for (MembershipTraceTimelineMoment timelineMoment : timelineMoments) {

      Timestamp momentOfInterestTimestamp = timelineMoment.getMomentOfInterest();
      momentsOfInterest.add(momentOfInterestTimestamp);
      eventsUserAudits.put(momentOfInterestTimestamp, new ArrayList<GuiAuditEntry>());
      eventsPITAddMembership.put(momentOfInterestTimestamp, new ArrayList<PITMembershipView>());
      eventsPITAddMembershipGroup.put(momentOfInterestTimestamp, new ArrayList<PITGroup>());
      eventsPITDeleteMembership.put(momentOfInterestTimestamp, new ArrayList<PITMembershipView>());
      eventsPITDeleteMembershipGroup.put(momentOfInterestTimestamp, new ArrayList<PITGroup>());
      eventsProvisioningInTargetStart.put(momentOfInterestTimestamp, new ArrayList<GcGrouperSyncMembership>());
      eventsProvisioningInTargetEnd.put(momentOfInterestTimestamp, new ArrayList<GcGrouperSyncMembership>());
      states.put(momentOfInterestTimestamp, new LinkedHashMap<PITGroup, Boolean>());

      for (MembershipTraceTimelineEvent timelineEvent : timelineMoment.getEvents()) {
        switch (timelineEvent.getType()) {
          case USER_AUDIT_ADD_MEMBERSHIP:
          case USER_AUDIT_UPDATE_MEMBERSHIP:
          case USER_AUDIT_DELETE_MEMBERSHIP:
          case USER_AUDIT_DELETE_GROUP:
            eventsUserAudits.get(momentOfInterestTimestamp).add(traceTimelineGuiAuditEntry(timelineEvent));
            break;
          case POINT_IN_TIME_MEMBERSHIP_START:
            eventsPITAddMembership.get(momentOfInterestTimestamp).add(timelineEvent.getPitMembership());
            eventsPITAddMembershipGroup.get(momentOfInterestTimestamp).add(timelineEvent.getPitGroup());
            break;
          case POINT_IN_TIME_MEMBERSHIP_END:
            eventsPITDeleteMembership.get(momentOfInterestTimestamp).add(timelineEvent.getPitMembership());
            eventsPITDeleteMembershipGroup.get(momentOfInterestTimestamp).add(timelineEvent.getPitGroup());
            break;
          case PROVISIONING_IN_TARGET_START:
            eventsProvisioningInTargetStart.get(momentOfInterestTimestamp).add(timelineEvent.getGcGrouperSyncMembership());
            break;
          case PROVISIONING_IN_TARGET_END:
            eventsProvisioningInTargetEnd.get(momentOfInterestTimestamp).add(timelineEvent.getGcGrouperSyncMembership());
            break;
          default:
            throw new RuntimeException("Not expecting timeline event type: " + timelineEvent.getType());
        }
      }

      for (MembershipTraceTimelineState timelineState : timelineMoment.getStates()) {
        states.get(momentOfInterestTimestamp).put(timelineState.getPitGroup(), timelineState.isMember());
      }
    }
    
    StringBuilder result = new StringBuilder();
    result.append("<ul>\n");
    
    for (int i = 0; i < momentsOfInterest.size(); i++) {
      
      Timestamp momentOfInterestTimestamp = momentsOfInterest.get(i);
      List<GuiAuditEntry> currEventsUserAudits = eventsUserAudits.get(momentOfInterestTimestamp);
      List<PITMembershipView> currEventsPITAddMembership = eventsPITAddMembership.get(momentOfInterestTimestamp);
      List<PITGroup> currEventsPITAddMembershipGroup = eventsPITAddMembershipGroup.get(momentOfInterestTimestamp);
      List<PITMembershipView> currEventsPITDeleteMembership = eventsPITDeleteMembership.get(momentOfInterestTimestamp);
      List<PITGroup> currEventsPITDeleteMembershipGroup = eventsPITDeleteMembershipGroup.get(momentOfInterestTimestamp);
      List<GcGrouperSyncMembership> currEventsProvisioningInTargetStart = eventsProvisioningInTargetStart.get(momentOfInterestTimestamp);
      List<GcGrouperSyncMembership> currEventsProvisioningInTargetEnd = eventsProvisioningInTargetEnd.get(momentOfInterestTimestamp);
      Map<PITGroup, Boolean> currStates = states.get(momentOfInterestTimestamp);
      
      membershipGuiContainer.setGuiAuditDateCurrent(momentOfInterestTimestamp);
      result.append(TextContainer.retrieveFromRequest().getText().get("membershipTraceTimelineMomentOfInterest")).append("\n");
      
      result.append("<ul><li>" + TextContainer.retrieveFromRequest().getText().get("membershipTraceTimelineMomentOfInterestEventsLabel") + "</li>");
      result.append("<ul>");
      
      Map<Long, TreeSet<String>> sortedEvents = new TreeMap<Long, TreeSet<String>>();
      
      for (GuiAuditEntry guiUserAudit : currEventsUserAudits) {
        boolean isAddMembership = false;
        boolean isUpdateMembership = false;
        boolean isDeleteMembership = false;
        boolean isDeleteGroup = false;
        if (guiUserAudit.getAuditEntry().getAuditType().equals(addGroupMembershipAuditType)) {
          isAddMembership = true;
        } else if (guiUserAudit.getAuditEntry().getAuditType().equals(deleteGroupMembershipAuditType)) {
          isDeleteMembership = true;
        } else if (guiUserAudit.getAuditEntry().getAuditType().equals(updateGroupMembershipAuditType)) {
          isUpdateMembership = true;
        } else if (guiUserAudit.getAuditEntry().getAuditType().equals(deleteGroupAuditType)) {
          isDeleteGroup = true;
        } else {
          continue;
        }
        
        membershipGuiContainer.setGuiAuditEntryCurrent(guiUserAudit);
        long timestamp = guiUserAudit.getAuditEntry().getCreatedOn().getTime();
        
        if (sortedEvents.get(timestamp) == null) {
          sortedEvents.put(timestamp, new TreeSet<String>());
        }
        
        if (isAddMembership) {
          sortedEvents.get(timestamp).add(TextContainer.retrieveFromRequest().getText().get("membershipTraceTimelineUserAuditAddMembership"));
        } else if (isUpdateMembership) {
          sortedEvents.get(timestamp).add(TextContainer.retrieveFromRequest().getText().get("membershipTraceTimelineUserAuditUpdateMembership"));
        } else if (isDeleteMembership) {
          sortedEvents.get(timestamp).add(TextContainer.retrieveFromRequest().getText().get("membershipTraceTimelineUserAuditDeleteMembership"));
        } else if (isDeleteGroup) {
          sortedEvents.get(timestamp).add(TextContainer.retrieveFromRequest().getText().get("membershipTraceTimelineUserAuditDeleteGroup"));
        }
      }
      
      for (int j = 0; j < currEventsPITAddMembership.size(); j++) {
        PITMembershipView pitMembershipStarted = currEventsPITAddMembership.get(j);
        PITGroup currentPITGroup = currEventsPITAddMembershipGroup.get(j);
        
        membershipGuiContainer.setGuiPITGroupCurrent(new GuiPITGroup(currentPITGroup));
        membershipGuiContainer.setGuiAuditDateCurrent(pitMembershipStarted.getStartTime());
        
        long timestamp = pitMembershipStarted.getStartTime().getTime();
        
        if (sortedEvents.get(timestamp) == null) {
          sortedEvents.put(timestamp, new TreeSet<String>());
        }
        
        sortedEvents.get(timestamp).add(TextContainer.retrieveFromRequest().getText().get("membershipTraceTimelinePITAuditAddMembership"));
      }
      
      for (int j = 0; j < currEventsPITDeleteMembership.size(); j++) {
        PITMembershipView pitMembershipEnded = currEventsPITDeleteMembership.get(j);
        PITGroup currentPITGroup = currEventsPITDeleteMembershipGroup.get(j);
        
        membershipGuiContainer.setGuiPITGroupCurrent(new GuiPITGroup(currentPITGroup));
        membershipGuiContainer.setGuiAuditDateCurrent(pitMembershipEnded.getEndTime());
        
        long timestamp = pitMembershipEnded.getEndTime().getTime();
        
        if (sortedEvents.get(timestamp) == null) {
          sortedEvents.put(timestamp, new TreeSet<String>());
        }
        
        sortedEvents.get(timestamp).add(TextContainer.retrieveFromRequest().getText().get("membershipTraceTimelinePITAuditDeleteMembership"));
      }
      
      for (GcGrouperSyncMembership gcGrouperSyncMembership : currEventsProvisioningInTargetStart) {
        membershipGuiContainer.setGuiGcGrouperSyncMembershipCurrent(new GuiGcGrouperSyncMembership(gcGrouperSyncMembership));
        
        long timestamp = gcGrouperSyncMembership.getInTargetStart().getTime();
        
        if (sortedEvents.get(timestamp) == null) {
          sortedEvents.put(timestamp, new TreeSet<String>());
        }
        
        sortedEvents.get(timestamp).add(TextContainer.retrieveFromRequest().getText().get("membershipTraceTimelineProvisioningTargetStart"));
      }
      
      for (GcGrouperSyncMembership gcGrouperSyncMembership : currEventsProvisioningInTargetEnd) {
        membershipGuiContainer.setGuiGcGrouperSyncMembershipCurrent(new GuiGcGrouperSyncMembership(gcGrouperSyncMembership));
        
        long timestamp = gcGrouperSyncMembership.getInTargetEnd().getTime();
        
        if (sortedEvents.get(timestamp) == null) {
          sortedEvents.put(timestamp, new TreeSet<String>());
        }
        
        sortedEvents.get(timestamp).add(TextContainer.retrieveFromRequest().getText().get("membershipTraceTimelineProvisioningTargetEnd"));
      }
      
      for (long timestamp : sortedEvents.keySet()) {
        for (String event : sortedEvents.get(timestamp)) {
          result.append(event + "\n");
        }
      }
      
      result.append("</ul>");
      result.append("<li>" + TextContainer.retrieveFromRequest().getText().get("membershipTraceTimelineMomentOfInterestStateLabel") + "</li>");
      result.append("<ul>");
      
      for (PITGroup currState : currStates.keySet()) {
        membershipGuiContainer.setGuiPITGroupCurrent(new GuiPITGroup(currState));
        
        if (currStates.get(currState)) {
          result.append(TextContainer.retrieveFromRequest().getText().get("membershipTraceTimelineStateMembershipYes")).append("\n");
        } else {
          result.append(TextContainer.retrieveFromRequest().getText().get("membershipTraceTimelineStateMembershipNo")).append("\n");
        }
      }
      
      result.append("</ul>");
      
      result.append("</ul>");
    }
    
    result.append("</ul>\n");

    grouperRequestContainer.getMembershipGuiContainer().setTraceMembershipTimelineString(result.toString());
  }
  
  /**
   * render the current paths from the trace API
   * @param membershipTrace
   */
  private void traceMembershipHelperCurrent(MembershipTrace membershipTrace) {
    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
    MembershipGuiContainer membershipGuiContainer = grouperRequestContainer.getMembershipGuiContainer();

    StringBuilder result = new StringBuilder();

    // the API returns the paths the caller can see, and counts the others
    int membershipUnallowedCount = membershipTrace.getPathsHiddenCount();
    List<MembershipTracePath> membershipPathsAllowed = membershipTrace.getPaths();

    if (GrouperUtil.length(membershipPathsAllowed) == 0) {

      if (membershipUnallowedCount > 0) {
        result.append(TextContainer.retrieveFromRequest().getText().get("membershipTraceGroupNoPathsAllowed")).append("<br /><br />\n");
        
      } else {
        result.append(TextContainer.retrieveFromRequest().getText().get("membershipTraceGroupNoPaths")).append("<br /><br />\n");
      }
    } else if (membershipUnallowedCount > 0) {
      membershipGuiContainer.setPathCountNotAllowed(membershipUnallowedCount);
      result.append(TextContainer.retrieveFromRequest().getText().get("membershipTraceGroupPathsNotAllowed")).append("<br /><br />\n");
    }
    
    //<p>Danielle Knotts is an <a href="#"><span class="label label-inverse">indirect member</span></a> of</p>
    //<p style="margin-left:20px;"><i class="icon-circle-arrow-right"></i> <a href="#">Root : Departments : Information Technology : Staff</a></p>
    //<p style="margin-left:40px;"><i class="icon-circle-arrow-right"></i> which is a <a href="#"><span class="label label-info">direct member</span></a> of</p>
    //<p style="margin-left:60px"><i class="icon-circle-arrow-right"></i> Root : Applications : Wiki : Editors</p><a href="#" class="pull-right btn btn-primary btn-cancel">Back to previous page</a>
    //<hr />
    boolean firstPath = true;
    // loop through each membership path
    for (MembershipTracePath membershipPath : membershipPathsAllowed) {

      if (!firstPath) {
        result.append("<hr />\n");
      }

      int pathLineNumber = 0;
      membershipGuiContainer.setLineNumber(pathLineNumber);
      result.append(TextContainer.retrieveFromRequest().getText().get("membershipTracePathFirstLine")).append("\n");
      pathLineNumber++;
      membershipGuiContainer.setLineNumber(pathLineNumber);

      boolean firstNode = true;

      //loop through each node in the path
      for (MembershipTraceStep membershipTraceStep : membershipPath.getSteps()) {

        Group ownerGroup = membershipTraceStep.getGroup();

        if (!firstNode) {

          if (membershipTraceStep.isComposite()) {

            // security: the API returns the other factor only if the user can VIEW it, otherwise this shows it as hidden
            membershipGuiContainer.setGuiGroupFactor(GuiGroupRestrictedFactor.guiGroupIfViewable(membershipTraceStep.getOtherFactor(),
                GrouperSession.staticGrouperSession().getSubject()));

            switch(membershipTraceStep.getCompositeType()) {
              case UNION:
                
                result.append(TextContainer.retrieveFromRequest().getText().get("membershipTraceGroupCompositeOfUnion")).append("\n");
                break;
              case INTERSECTION:

                result.append(TextContainer.retrieveFromRequest().getText().get("membershipTraceGroupCompositeOfIntersection")).append("\n");
                break;
              case COMPLEMENT:
                
                result.append(TextContainer.retrieveFromRequest().getText().get("membershipTraceGroupCompositeOfMinus")).append("\n");
                break;
              default:
                throw new RuntimeException("Not expecting composite type: " + membershipTraceStep.getCompositeType());
            }

          } else {
            result.append(TextContainer.retrieveFromRequest().getText().get("membershipTraceGroupMemberOf")).append("\n");

          }

          pathLineNumber++;
          membershipGuiContainer.setLineNumber(pathLineNumber);

        }

        membershipGuiContainer.setGuiGroupCurrent(new GuiGroup(ownerGroup));

        // the subject's (or the previous group's) direct membership in this group, null for a composite
        membershipGuiContainer.setGuiMembershipCurrent(membershipTraceStep.getImmediateMembership() == null
            ? null : new GuiMembership(membershipTraceStep.getImmediateMembership()));

        result.append(TextContainer.retrieveFromRequest().getText().get("membershipTraceGroupLine")).append("\n");

        firstNode = false;
        pathLineNumber++;
        membershipGuiContainer.setLineNumber(pathLineNumber);
      }

      firstPath = false;
    }

    if (result.length() > 0) {
      grouperRequestContainer.getMembershipGuiContainer().setTraceMembershipsString(result.toString());
    }
  }

  /**
   * a user audit of the timeline, set up for display like the audit screens.  the group and member are looked up
   * as root, like before the trace moved to the API: the API already checked the caller can READ the group
   * @param timelineEvent
   * @return the gui audit entry
   */
  private static GuiAuditEntry traceTimelineGuiAuditEntry(final MembershipTraceTimelineEvent timelineEvent) {
    return (GuiAuditEntry)GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {

      @Override
      public Object callback(GrouperSession theGrouperSession) throws GrouperSessionException {
        GuiAuditEntry guiUserAudit = new GuiAuditEntry(timelineEvent.getAuditEntry());
        if (timelineEvent.getType() != MembershipTraceTimelineEventType.USER_AUDIT_DELETE_GROUP) {
          guiUserAudit.internal_setupMember();
        }
        guiUserAudit.internal_setupGroup();
        return guiUserAudit;
      }
    });
  }

  /**
   * trace group privileges
   * @param request
   * @param response
   */
  public void traceGroupPrivileges(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
    Subject subject = null;
  
    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
    
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
      group = UiV2Group.retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();
  
      if (group == null) {
        return;
      }
  
      subject = UiV2Subject.retrieveSubjectHelper(request, true);
  
      if (subject == null) {
        return;
      }
      
      Member member = MemberFinder.findBySubject(grouperSession, subject, false);
  
      if (member == null) {
        
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("privilegesTraceNoPrivilegesFound")));
        
        return;
      }
            
      MembershipGuiContainer membershipGuiContainer = grouperRequestContainer.getMembershipGuiContainer();
      
      //see where to go back to
      if (StringUtils.equalsIgnoreCase(request.getParameter("backTo"), "subject")) {
        membershipGuiContainer.setTraceMembershipFromSubject(true);
      }
  
      //this is a subobject
      grouperRequestContainer.getGroupContainer().getGuiGroup().setShowBreadcrumbLink(true);
      grouperRequestContainer.getSubjectContainer().getGuiSubject().setShowBreadcrumbLink(true);
  
      // all privileges of the subject and of everyone (EveryEntity), from the trace API
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(group).assignSubject(subject)
          .assignAllPrivileges(true).trace();
      int membershipUnallowedCount = membershipTrace.getPathsHiddenCount();
      List<MembershipTracePath> membershipPathsAllowed = membershipTrace.getPaths();

      if (membershipUnallowedCount > 0) {
        membershipGuiContainer.setPathCountNotAllowed(membershipUnallowedCount);
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.info,
            TextContainer.retrieveFromRequest().getText().get("privilegesTraceGroupPathsNotAllowed")));
      }
  
      if (GrouperUtil.length(membershipPathsAllowed) == 0) {
  
        if (membershipUnallowedCount > 0) {
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error,
              TextContainer.retrieveFromRequest().getText().get("privilegesTraceGroupNoPathsAllowed")));
        } else {
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error,
              TextContainer.retrieveFromRequest().getText().get("privilegesTraceGroupNoPaths")));
        }
      }
      
      tracePrivilegesHelper(membershipPathsAllowed, true, false, false);
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/membership/tracePrivileges.jsp"));
  
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
  }

  /**
   * render the privilege paths from the trace API
   * @param membershipPathsAllowed the paths the caller can see
   * @param isGroup
   * @param isStem
   * @param isAttributeDef
   */
  public void tracePrivilegesHelper(List<MembershipTracePath> membershipPathsAllowed, boolean isGroup, boolean isStem, boolean isAttributeDef) {

    StringBuilder result = new StringBuilder();

    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
    
    MembershipGuiContainer membershipGuiContainer = grouperRequestContainer.getMembershipGuiContainer();
    
    //<p>Danielle Knotts is an <a href="#"><span class="label label-inverse">indirect member</span></a> of</p>
    //<p style="margin-left:20px;"><i class="icon-circle-arrow-right"></i> <a href="#">Root : Departments : Information Technology : Staff</a></p>
    //<p style="margin-left:40px;"><i class="icon-circle-arrow-right"></i> which is a <a href="#"><span class="label label-info">direct member</span></a> of</p>
    //<p style="margin-left:60px"><i class="icon-circle-arrow-right"></i> Root : Applications : Wiki : Editors</p><a href="#" class="pull-right btn btn-primary btn-cancel">Back to previous page</a>
    //<hr />
    boolean firstPath = true;
    // loop through each membership path
    for (MembershipTracePath membershipPath : membershipPathsAllowed) {

      if (!firstPath) {
        result.append("<hr />\n");
      }

      int pathLineNumber = 0;
      membershipGuiContainer.setLineNumber(pathLineNumber);

      //get privs like ADMIN, READ.  sorted by name like before the trace moved to the API
      {
        StringBuilder privilegeNames = new StringBuilder();
        boolean first = true;
        for (Field field : new TreeSet<Field>(membershipPath.getFieldsIncludingImplied())) {
          if (!first) {
            privilegeNames.append(", ");
          }
          
          String textKey = "priv." + field.getName() + "Upper";

          String privilegeLabel = TextContainer.retrieveFromRequest().getText().get(textKey);
          
          privilegeNames.append(privilegeLabel);
          
          first = false;
        }
        
        membershipGuiContainer.setPrivilegeIncludingImpliedLabelsString(privilegeNames.toString());
      }

      //get privs like ADMIN, READ
      {
        StringBuilder privilegeNames = new StringBuilder();
        boolean first = true;
        for (Field field : new TreeSet<Field>(membershipPath.getFields())) {
          if (!first) {
            privilegeNames.append(", ");
          }

          String textKey = "priv." + field.getName() + "Upper";

          String privilegeLabel = TextContainer.retrieveFromRequest().getText().get(textKey);

          privilegeNames.append(privilegeLabel);

          first = false;
        }

        membershipGuiContainer.setPrivilegeLabelsString(privilegeNames.toString());
      }


      result.append(TextContainer.retrieveFromRequest().getText().get("privilegesTracePrivilegesLine")).append("\n");
      if (membershipPath.getMembershipType() == MembershipType.IMMEDIATE) {
        if (membershipPath.isEveryEntity()) {
          result.append(TextContainer.retrieveFromRequest().getText().get("privilegesTracePathEveryEntityFirstLine")).append("\n");
        } else {
          result.append(TextContainer.retrieveFromRequest().getText().get("privilegesTracePathFirstLine")).append("\n");
        }
      } else {
        if (membershipPath.isEveryEntity()) {
          result.append(TextContainer.retrieveFromRequest().getText().get("privilegesTraceMembershipPathEveryEntityFirstLine")).append("\n");
        } else {
          result.append(TextContainer.retrieveFromRequest().getText().get("membershipTracePathFirstLine")).append("\n");
        }
      }
      pathLineNumber++;
      membershipGuiContainer.setLineNumber(pathLineNumber);
      
      boolean firstNode = true;
      
      //loop through each node in the path
      for (int i = 0; i < GrouperUtil.length(membershipPath.getSteps()); i++) {

        MembershipTraceStep membershipTraceStep = membershipPath.getSteps().get(i);

        Group ownerGroup = membershipTraceStep.getGroup();
        Stem ownerStem = membershipTraceStep.getStem();
        AttributeDef ownerAttributeDef = membershipTraceStep.getAttributeDef();

        if (!firstNode) {

          if (membershipTraceStep.isComposite()) {

            // security: the API returns the other factor only if the user can VIEW it, otherwise this shows it as hidden
            membershipGuiContainer.setGuiGroupFactor(GuiGroupRestrictedFactor.guiGroupIfViewable(membershipTraceStep.getOtherFactor(),
                GrouperSession.staticGrouperSession().getSubject()));
            switch(membershipTraceStep.getCompositeType()) {
              case UNION:
                
                result.append(TextContainer.retrieveFromRequest().getText().get("membershipTraceGroupCompositeOfUnion")).append("\n");
                break;
              case INTERSECTION:
 
                result.append(TextContainer.retrieveFromRequest().getText().get("membershipTraceGroupCompositeOfIntersection")).append("\n");
                break;
              case COMPLEMENT:
                
                result.append(TextContainer.retrieveFromRequest().getText().get("membershipTraceGroupCompositeOfMinus")).append("\n");
                break;
              default:
                throw new RuntimeException("Not expecting composite type: " + membershipTraceStep.getCompositeType());
            }

          } else {

            //if last line
            if (i == GrouperUtil.length(membershipPath.getSteps()) - 1) {
              result.append(TextContainer.retrieveFromRequest().getText().get("privilegesTracePathLastLine")).append("\n");
              
            } else {
              result.append(TextContainer.retrieveFromRequest().getText().get("membershipTraceGroupMemberOf")).append("\n");
            }
            
            
          }
 
          pathLineNumber++;
          membershipGuiContainer.setLineNumber(pathLineNumber);
 
        }
        
        if (ownerGroup != null) {
          membershipGuiContainer.setGuiGroupCurrent(new GuiGroup(ownerGroup));
          result.append(TextContainer.retrieveFromRequest().getText().get("membershipTraceGroupLine")).append("\n");
        } else if (ownerStem != null) {
          membershipGuiContainer.setGuiStemCurrent(new GuiStem(ownerStem));
          result.append(TextContainer.retrieveFromRequest().getText().get("membershipTraceStemLine")).append("\n");
        } else if (ownerAttributeDef != null) {
          membershipGuiContainer.setGuiAttributeDefCurrent(new GuiAttributeDef(ownerAttributeDef));
          result.append(TextContainer.retrieveFromRequest().getText().get("membershipTraceAttributeDefLine")).append("\n");
        }
 
 
        firstNode = false;
        pathLineNumber++;
        membershipGuiContainer.setLineNumber(pathLineNumber);
      }
      
      firstPath = false;
    }
    
    grouperRequestContainer.getMembershipGuiContainer().setTraceMembershipsString(result.toString());
  }

  /**
   * trace stem privileges
   * @param request
   * @param response
   */
  public void traceStemPrivileges(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Stem stem = null;
    Subject subject = null;
  
    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
    
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
      stem = UiV2Stem.retrieveStemHelper(request, true).getStem();
  
      if (stem == null) {
        return;
      }
  
      subject = UiV2Subject.retrieveSubjectHelper(request, true);
  
      if (subject == null) {
        return;
      }
      
      Member member = MemberFinder.findBySubject(grouperSession, subject, false);
  
      if (member == null) {
        
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("privilegesTraceNoPrivilegesFound")));
        
        return;
      }
            
      MembershipGuiContainer membershipGuiContainer = grouperRequestContainer.getMembershipGuiContainer();
      
      //see where to go back to
      if (StringUtils.equalsIgnoreCase(request.getParameter("backTo"), "subject")) {
        membershipGuiContainer.setTraceMembershipFromSubject(true);
      }
  
      //this is a subobject
      grouperRequestContainer.getStemContainer().getGuiStem().setShowBreadcrumbLink(true);
      grouperRequestContainer.getSubjectContainer().getGuiSubject().setShowBreadcrumbLink(true);
  
      // all privileges of the subject and of everyone (EveryEntity), from the trace API
      MembershipTrace membershipTrace = new MembershipTrace().assignStem(stem).assignSubject(subject).trace();
      int membershipUnallowedCount = membershipTrace.getPathsHiddenCount();
      List<MembershipTracePath> membershipPathsAllowed = membershipTrace.getPaths();

      if (membershipUnallowedCount > 0) {
        membershipGuiContainer.setPathCountNotAllowed(membershipUnallowedCount);
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.info,
            TextContainer.retrieveFromRequest().getText().get("privilegesTraceGroupPathsNotAllowed")));
      }
  
      if (GrouperUtil.length(membershipPathsAllowed) == 0) {
  
        if (membershipUnallowedCount > 0) {
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error,
              TextContainer.retrieveFromRequest().getText().get("privilegesTraceGroupNoPathsAllowed")));
        } else {
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error,
              TextContainer.retrieveFromRequest().getText().get("privilegesTraceStemNoPaths")));
        }
      }
      
      tracePrivilegesHelper(membershipPathsAllowed, false, true, false);
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/membership/traceStemPrivileges.jsp"));
  
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
  }

  /**
   * trace attribute definition privileges
   * @param request
   * @param response
   */
  public void traceAttributeDefPrivileges(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    AttributeDef attributeDef = null;
    Subject subject = null;
  
    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
    
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
      attributeDef = UiV2AttributeDef.retrieveAttributeDefHelper(request, 
          AttributeDefPrivilege.ATTR_ADMIN, true).getAttributeDef();
  
      if (attributeDef == null) {
        return;
      }
  
      subject = UiV2Subject.retrieveSubjectHelper(request, true);
  
      if (subject == null) {
        return;
      }
      
      Member member = MemberFinder.findBySubject(grouperSession, subject, false);
  
      if (member == null) {
        
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("privilegesTraceNoPrivilegesFound")));
        
        return;
      }
            
      MembershipGuiContainer membershipGuiContainer = grouperRequestContainer.getMembershipGuiContainer();
      
      //see where to go back to
      if (StringUtils.equalsIgnoreCase(request.getParameter("backTo"), "subject")) {
        membershipGuiContainer.setTraceMembershipFromSubject(true);
      }
  
      //this is a subobject
      grouperRequestContainer.getAttributeDefContainer().getGuiAttributeDef().setShowBreadcrumbLink(true);
      grouperRequestContainer.getSubjectContainer().getGuiSubject().setShowBreadcrumbLink(true);
  
      // all privileges of the subject and of everyone (EveryEntity), from the trace API
      MembershipTrace membershipTrace = new MembershipTrace().assignAttributeDef(attributeDef).assignSubject(subject).trace();
      int membershipUnallowedCount = membershipTrace.getPathsHiddenCount();
      List<MembershipTracePath> membershipPathsAllowed = membershipTrace.getPaths();
  
      if (membershipUnallowedCount > 0) {
        membershipGuiContainer.setPathCountNotAllowed(membershipUnallowedCount);
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.info,
            TextContainer.retrieveFromRequest().getText().get("privilegesTraceGroupPathsNotAllowed")));
      }
  
      if (GrouperUtil.length(membershipPathsAllowed) == 0) {
  
        if (membershipUnallowedCount > 0) {
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error,
              TextContainer.retrieveFromRequest().getText().get("privilegesTraceGroupNoPathsAllowed")));
        } else {
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error,
              TextContainer.retrieveFromRequest().getText().get("privilegesTraceAttributeDefNoPaths")));
        }
      }
      
      tracePrivilegesHelper(membershipPathsAllowed, false, false, true);
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/membership/traceAttributeDefPrivileges.jsp"));
  
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
  }

  /**
   * save a membership
   * @param request
   * @param response
   */
  public void saveMembership(HttpServletRequest request, HttpServletResponse response) {

    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
    Subject subject = null;
    Field field = null;
  
    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
    
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
      group = UiV2Group.retrieveGroupHelper(request, AccessPrivilege.READ).getGroup();
  
      if (group == null) {
        return;
      }
  
      subject = UiV2Subject.retrieveSubjectHelper(request, true);
  
      if (subject == null) {
        return;
      }
      
      Member member = MemberFinder.findBySubject(grouperSession, subject, false);
  
      if (member == null) {
        
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("membershipEditNoMembershipFound")));
        
        return;
      }
      
      field = UiV2Membership.retrieveFieldHelper(request, true);
      
      if (field == null) {
        return;
      }      
      
      MembershipGuiContainer membershipGuiContainer = grouperRequestContainer.getMembershipGuiContainer();

      membershipGuiContainer.setField(field);
      
      
      String hasMembershipString = request.getParameter("hasMembership[]");
      boolean hasMembership = GrouperUtil.booleanValue(hasMembershipString, false);

      // the dates are only for a direct membership.  Group.addOrEditMember keeps (or adds) the membership
      // if a date is passed, so when direct member is unchecked, ignore the dates the screen filled in,
      // or the member would not be removed
      Date startDate = null;
      Date endDate = null;

      if (hasMembership) {
        try {
          String startDateString = request.getParameter("startDate");
          startDate = GrouperUtil.stringToTimestampTimeRequiredLocalDateTime(startDateString);
        } catch (Exception e) {
          guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error,
              "#member-start-date",
              TextContainer.retrieveFromRequest().getText().get("membershipEditFromDateInvalid")));
          return;
        }

        try {
          String endDateString = request.getParameter("endDate");
          endDate = GrouperUtil.stringToTimestampTimeRequiredLocalDateTime(endDateString);
        } catch (Exception e) {
          guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error,
              "#member-end-date",
              TextContainer.retrieveFromRequest().getText().get("membershipEditToDateInvalid")));
          return;
        }
      }

      if (startDate != null && endDate != null && !endDate.after(startDate)) {
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error,
            "#member-end-date",
            TextContainer.retrieveFromRequest().getText().get("membershipEditToDateAfterFromDateError")));
        return;
      }
      
      if (grouperRequestContainer.getGroupContainer().isCanAdmin()) { 
        boolean privOptins = GrouperUtil.booleanValue(request.getParameter("privilege_optins[]"), false);
        boolean privOptouts = GrouperUtil.booleanValue(request.getParameter("privilege_optouts[]"), false);
        boolean privViewers = GrouperUtil.booleanValue(request.getParameter("privilege_viewers[]"), false);
        boolean privReaders = GrouperUtil.booleanValue(request.getParameter("privilege_readers[]"), false);
        boolean privAdmins = GrouperUtil.booleanValue(request.getParameter("privilege_admins[]"), false);
        boolean privUpdaters = GrouperUtil.booleanValue(request.getParameter("privilege_updaters[]"), false);
        boolean privGroupAttrReaders = GrouperUtil.booleanValue(request.getParameter("privilege_groupAttrReaders[]"), false);
        boolean privGroupAttrUpdaters = GrouperUtil.booleanValue(request.getParameter("privilege_groupAttrUpdaters[]"), false);      
    
        if (!group.addOrEditMember(subject, false, hasMembership, privAdmins, privUpdaters, privReaders, privViewers, 
            privOptins, privOptouts, privGroupAttrReaders, privGroupAttrUpdaters, startDate, endDate, true)) {
    
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.info, 
              TextContainer.retrieveFromRequest().getText().get("membershipEditNoChange")));
          return;
        }
      } else {
        if (!group.addOrEditMember(subject, false, hasMembership, startDate, endDate, true)) {
    
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.info, 
              TextContainer.retrieveFromRequest().getText().get("membershipEditNoChange")));
          return;
        }
      }

      String backTo = request.getParameter("backTo");
      if (StringUtils.equals(backTo, "subject")) {
        guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Subject.viewSubject&memberId=" + member.getId() + "');"));
              
      } else if (StringUtils.equals(backTo, "group")) {
        guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Group.viewGroupMembers&groupId=" + group.getId() + "');"));

      } else {
        throw new RuntimeException("not expecting backTo: " + backTo);
      }

      guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
          TextContainer.retrieveFromRequest().getText().get("membershipEditSaveSuccess")));


    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

  }
  
  /**
   * edit membership
   * @param request
   * @param response
   */
  public void editMembership(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
    Subject subject = null;
    Field field = null;
  
    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
    
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
      group = UiV2Group.retrieveGroupHelper(request, AccessPrivilege.READ).getGroup();
  
      if (group == null) {
        return;
      }
  
      subject = UiV2Subject.retrieveSubjectHelper(request, true);
  
      if (subject == null) {
        return;
      }
      
      Member member = MemberFinder.findBySubject(grouperSession, subject, false);
  
      if (member == null) {
        
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("membershipEditNoMembershipFound")));
        
        return;
      }
      
      field = UiV2Membership.retrieveFieldHelper(request, true);
      
      if (field == null) {
        return;
      }      
      
      MembershipGuiContainer membershipGuiContainer = grouperRequestContainer.getMembershipGuiContainer();

      membershipGuiContainer.setField(field);
      
      //see where to go back to
      if (StringUtils.equalsIgnoreCase(request.getParameter("backTo"), "subject")) {
        membershipGuiContainer.setEditMembershipFromSubject(true);
      }
  
      //this is a subobject
      grouperRequestContainer.getGroupContainer().getGuiGroup().setShowBreadcrumbLink(true);
      grouperRequestContainer.getSubjectContainer().getGuiSubject().setShowBreadcrumbLink(true);

      // get the privileges for this subject
      MembershipResult membershipResult = new MembershipFinder().assignFieldType(FieldType.ACCESS)
          .addMemberId(member.getId()).addGroup(group).findMembershipResult();
      
      GuiMembershipSubjectContainer guiMembershipSubjectContainer = GuiMembershipSubjectContainer.convertOneFromFinder(membershipResult);
      
      if (guiMembershipSubjectContainer != null) {
        MembershipSubjectContainer privilegeMembershipSubjectContainer = guiMembershipSubjectContainer.getMembershipSubjectContainer();
        privilegeMembershipSubjectContainer.considerAccessPrivilegeInheritance();
        //reset the gui
        guiMembershipSubjectContainer = new GuiMembershipSubjectContainer(privilegeMembershipSubjectContainer);
        
        membershipGuiContainer.setPrivilegeGuiMembershipSubjectContainer(guiMembershipSubjectContainer);

      }
      
      membershipResult = new MembershipFinder().addField(field).addMemberId(member.getId()).addGroup(group).findMembershipResult();
      guiMembershipSubjectContainer = GuiMembershipSubjectContainer.convertOneFromFinder(membershipResult);
      
      if (guiMembershipSubjectContainer != null) {

        membershipGuiContainer.setGuiMembershipSubjectContainer(guiMembershipSubjectContainer);
        
        MembershipContainer membershipContainer = guiMembershipSubjectContainer.getMembershipSubjectContainer()
            .getMembershipContainers().get(Group.getDefaultList().getName());
        
        if (membershipContainer != null) {

          Membership immediateMembership = membershipContainer.getImmediateMembership();
          if (immediateMembership != null) {  
            membershipGuiContainer.setDirectGuiMembership(new GuiMembership(immediateMembership));
          }
          membershipGuiContainer.setDirectMembership(membershipContainer.getMembershipAssignType().isImmediate());
          membershipGuiContainer.setIndirectMembership(membershipContainer.getMembershipAssignType().isNonImmediate());
        }

      }

      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/membership/editMembership.jsp"));

      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, group);

    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

  }
}
