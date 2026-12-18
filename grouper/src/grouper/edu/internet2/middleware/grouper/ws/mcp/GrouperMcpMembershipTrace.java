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
package edu.internet2.middleware.grouper.ws.mcp;

import java.util.ArrayList;
import java.util.List;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.apache.commons.logging.Log;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.Field;
import edu.internet2.middleware.grouper.FieldFinder;
import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupFinder;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Member;
import edu.internet2.middleware.grouper.MemberFinder;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.StemFinder;
import edu.internet2.middleware.grouper.SubjectFinder;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningSettings;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefFinder;
import edu.internet2.middleware.grouper.audit.AuditEntry;
import edu.internet2.middleware.grouper.exception.GrouperSessionException;
import edu.internet2.middleware.grouper.exception.InsufficientPrivilegeException;
import edu.internet2.middleware.grouper.membership.MembershipTrace;
import edu.internet2.middleware.grouper.membership.MembershipTrace.MembershipTracePath;
import edu.internet2.middleware.grouper.membership.MembershipTrace.MembershipTraceStep;
import edu.internet2.middleware.grouper.membership.MembershipTraceHistory.MembershipTraceFormerStep;
import edu.internet2.middleware.grouper.membership.MembershipTraceHistory.MembershipTraceTimelineEvent;
import edu.internet2.middleware.grouper.membership.MembershipTraceHistory.MembershipTraceTimelineEventType;
import edu.internet2.middleware.grouper.membership.MembershipTraceHistory.MembershipTraceTimelineMoment;
import edu.internet2.middleware.grouper.membership.MembershipTraceHistory.MembershipTraceTimelineState;
import edu.internet2.middleware.grouper.misc.CompositeType;
import edu.internet2.middleware.grouper.misc.GrouperSessionHandler;
import edu.internet2.middleware.grouper.privs.NamingPrivilege;
import edu.internet2.middleware.grouper.privs.PrivilegeHelper;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouper.ws.coresoap.WsSubjectLookup;
import edu.internet2.middleware.grouper.ws.coresoap.WsSubjectLookup.SubjectFindResult;
import edu.internet2.middleware.subject.Subject;

/**
 * MCP tool membership_trace: explain why a subject is a member of a group, or has a privilege on a group, folder
 * or attribute definition, by returning up to 50 visible paths from the subject through nested groups and
 * composite factors.  The logic, including what the caller is allowed to see, is in {@link MembershipTrace}:
 * tracing members needs READ on the group, tracing a privilege needs ADMIN on the group, STEM_ADMIN on the folder
 * or ATTR_ADMIN on the attribute definition, paths through groups the caller cannot READ are only counted, and
 * the other factor of a composite is named only if the caller can VIEW it.
 *
 * For the members list of a group, the caller can also ask for history, which queries the point in time, audit
 * and provisioning tables and can be slow, so it is only run when asked for: the former path (includeFormer) and
 * the timeline (includeTimeline).  The API leaves out events and states for groups the caller cannot READ, and
 * provisioning events for targets the caller cannot view.  The timeline is returned field by field with only
 * what the UI trace screen shows (no IP address, server, audit description or provisioning metadata).
 *
 * @author shilen
 */
public class GrouperMcpMembershipTrace {

  /** logger */
  private static final Log LOG = GrouperUtil.getLog(GrouperMcpMembershipTrace.class);

  /** json */
  private static final ObjectMapper objectMapper = new ObjectMapper();

  /** at most this many paths are returned, the rest are counted */
  static final int MAX_PATHS = 50;

  /** at most this many events are returned for a timeline moment, the rest are counted (e.g. a loader run that
   * changed the subject in many groups at once) */
  static final int MAX_EVENTS_PER_MOMENT = 50;

  /** at most this many group states are returned for a timeline moment, the rest are counted (e.g. a subject in
   * the group through many subgroups) */
  static final int MAX_STATES_PER_MOMENT = 50;

  /**
   * return the MCP tool definition for membership_trace
   * @return the tool definition
   */
  public static ObjectNode toolDefinition() {
    ObjectNode tool = objectMapper.createObjectNode();
    tool.put("name", "membership_trace");
    tool.put("description",
        "Explain why a subject is a member of a group, or has a privilege on a group, folder or attribute "
        + "definition: returns up to " + MAX_PATHS + " visible paths from the subject, through nested groups and "
        + "composite factors, in one call.  Use "
        + "this instead of following memberships group by group.  Each path has the steps and a "
        + "plain-language explanation, and each direct membership (not a privilege grant) has its "
        + "startTime and endTime if it has them.  Tracing members needs READ on the group, tracing a privilege needs "
        + "ADMIN on the group (STEM_ADMIN on a folder, ATTR_ADMIN on an attribute definition).  Paths through "
        + "groups you cannot read are counted in pathsHiddenCount, not shown, "
        + "except paths through a composite factor you cannot read, which are neither shown nor counted.  "
        + "isMember and hasPrivilege come from Grouper's own check: if no path can explain them, "
        + "pathsNotTraceable is true.  "
        + "A privilege trace includes privileges granted to everyone (EveryEntity), marked throughEveryone, "
        + "and implied privileges (e.g. admin implies update).  Sysadmins have every privilege without a "
        + "path.  A scripted (ABAC) group's members show as direct members, marked scriptedGroup if you can "
        + "read the group's attributes.  "
        + "History (members of a group only): includeFormer and includeTimeline query the point in time, audit "
        + "and provisioning history and can be slow, so leave them out of a normal trace.  Only set them when "
        + "the user asks about a membership that ended, when the subject joined or left, or who added or removed "
        + "them.");

    ObjectNode inputSchema = objectMapper.createObjectNode();
    inputSchema.put("type", "object");
    ObjectNode properties = objectMapper.createObjectNode();

    ObjectNode groupNameProp = objectMapper.createObjectNode();
    groupNameProp.put("type", "string");
    groupNameProp.put("description", "The fully qualified group name to trace (e.g., 'stem1:stem2:groupName').  "
        + "Give one of groupName, stemName or attributeDefName.");
    properties.set("groupName", groupNameProp);

    ObjectNode stemNameProp = objectMapper.createObjectNode();
    stemNameProp.put("type", "string");
    stemNameProp.put("description", "The fully qualified folder name, to trace a folder privilege instead of a "
        + "group.  Needs privilegeListName (a folder privilege).");
    properties.set("stemName", stemNameProp);

    ObjectNode attributeDefNameProp = objectMapper.createObjectNode();
    attributeDefNameProp.put("type", "string");
    attributeDefNameProp.put("description", "The fully qualified attribute definition name, to trace an attribute "
        + "definition privilege instead of a group.  Needs privilegeListName (an attribute definition privilege).");
    properties.set("attributeDefName", attributeDefNameProp);

    GrouperMcpSubjectUtils.addSubjectIdOrIdentifierProperty(properties, null);
    GrouperMcpSubjectUtils.addSubjectIdTypeProperty(properties);
    GrouperMcpSubjectUtils.addSourceIdProperty(properties, null);

    ObjectNode privilegeProp = objectMapper.createObjectNode();
    privilegeProp.put("type", "string");
    ArrayNode privilegeEnum = objectMapper.createArrayNode();
    privilegeEnum.add(Field.FIELD_NAME_ADMINS);
    privilegeEnum.add(Field.FIELD_NAME_UPDATERS);
    privilegeEnum.add(Field.FIELD_NAME_READERS);
    privilegeEnum.add(Field.FIELD_NAME_VIEWERS);
    privilegeEnum.add(Field.FIELD_NAME_OPTINS);
    privilegeEnum.add(Field.FIELD_NAME_OPTOUTS);
    privilegeEnum.add(Field.FIELD_NAME_GROUP_ATTR_READERS);
    privilegeEnum.add(Field.FIELD_NAME_GROUP_ATTR_UPDATERS);
    privilegeEnum.add(Field.FIELD_NAME_STEM_ADMINS);
    privilegeEnum.add(Field.FIELD_NAME_CREATORS);
    privilegeEnum.add(Field.FIELD_NAME_STEM_ATTR_READERS);
    privilegeEnum.add(Field.FIELD_NAME_STEM_ATTR_UPDATERS);
    privilegeEnum.add(Field.FIELD_NAME_ATTR_ADMINS);
    privilegeEnum.add(Field.FIELD_NAME_ATTR_UPDATERS);
    privilegeEnum.add(Field.FIELD_NAME_ATTR_READERS);
    privilegeEnum.add(Field.FIELD_NAME_ATTR_VIEWERS);
    privilegeEnum.add(Field.FIELD_NAME_ATTR_OPTINS);
    privilegeEnum.add(Field.FIELD_NAME_ATTR_OPTOUTS);
    privilegeEnum.add(Field.FIELD_NAME_ATTR_DEF_ATTR_READERS);
    privilegeEnum.add(Field.FIELD_NAME_ATTR_DEF_ATTR_UPDATERS);
    privilegeProp.set("enum", privilegeEnum);
    privilegeProp.put("description",
        "Privilege list to trace instead of membership, e.g. updaters for why the subject can update the "
        + "group's members.  Leave out to trace membership of a group.  Required with stemName (stemAdmins, "
        + "creators, stemAttrReaders, stemAttrUpdaters) or attributeDefName (the attr... lists).");
    properties.set("privilegeListName", privilegeProp);

    ObjectNode includeFormerProp = objectMapper.createObjectNode();
    includeFormerProp.put("type", "boolean");
    includeFormerProp.put("description", "Default false.  Slow, leave out unless asked.  Members of a group only: "
        + "when the subject has no current path, also return the path of their most recent membership that "
        + "ended, with when each step ended.");
    properties.set("includeFormer", includeFormerProp);

    ObjectNode includeTimelineProp = objectMapper.createObjectNode();
    includeTimelineProp.put("type", "boolean");
    includeTimelineProp.put("description", "Default false.  Slow, leave out unless asked.  Members of a group only: "
        + "also return a timeline, most recent first, of when the subject joined or left a group on the path, "
        + "the events around each moment (who made the change, how, provisioning) and whether the subject was in "
        + "each group after it.  At most the 11 most recent moments: olderMomentsNotShown is true if there were "
        + "more, so the history is not complete.  A pointInTime membershipPathEnded event means one path ended; "
        + "statesAfter says whether the subject is still a member.  At most " + MAX_EVENTS_PER_MOMENT + " events and "
        + MAX_STATES_PER_MOMENT + " states per moment, with eventsNotShownCount and statesNotShownCount for the rest.");
    properties.set("includeTimeline", includeTimelineProp);

    String[][] timelineEventOptions = new String[][] {
      {"timelineUserAudit", "user audits: who added, updated or removed a membership, and with what (UI, MCP, "
          + "loader...)"},
      {"timelinePointInTime", "point in time records: when the subject's membership in each group started and "
          + "ended, including indirect memberships"},
      {"timelineProvisioning", "provisioning: when the membership was put in or taken out of a provisioning target "
          + "you can view (only if provisioning is turned on in the UI)"}};
    for (String[] timelineEventOption : timelineEventOptions) {
      ObjectNode timelineEventProp = objectMapper.createObjectNode();
      timelineEventProp.put("type", "boolean");
      timelineEventProp.put("description", "Default true.  Only with includeTimeline true (an error otherwise): "
          + "include " + timelineEventOption[1] + " in the timeline.");
      properties.set(timelineEventOption[0], timelineEventProp);
    }

    inputSchema.set("properties", properties);
    ArrayNode required = objectMapper.createArrayNode();
    required.add("subjectIdOrIdentifier");
    inputSchema.set("required", required);
    tool.set("inputSchema", inputSchema);
    return tool;
  }

  /**
   * execute membership_trace as the logged in user
   * @param arguments the tool arguments
   * @param authUser the authenticated user
   * @return the MCP tool result
   */
  public static ObjectNode execute(JsonNode arguments, GrouperMcpAuthUser authUser) {

    String groupName = textArgument(arguments, "groupName");
    String stemName = textArgument(arguments, "stemName");
    String attributeDefName = textArgument(arguments, "attributeDefName");
    String subjectIdOrIdentifier = textArgument(arguments, "subjectIdOrIdentifier");
    String subjectIdType = textArgument(arguments, "subjectIdType");
    String sourceId = textArgument(arguments, "sourceId");
    String privilegeListName = textArgument(arguments, "privilegeListName");

    int ownerCount = (StringUtils.isBlank(groupName) ? 0 : 1) + (StringUtils.isBlank(stemName) ? 0 : 1)
        + (StringUtils.isBlank(attributeDefName) ? 0 : 1);
    if (ownerCount != 1) {
      return buildErrorResult("Give one of groupName, stemName or attributeDefName.");
    }
    if (StringUtils.isBlank(subjectIdOrIdentifier)) {
      return buildErrorResult("subjectIdOrIdentifier is required.");
    }
    String subjectIdTypeError = GrouperMcpSubjectUtils.validateSubjectIdType(subjectIdType);
    if (subjectIdTypeError != null) {
      return buildErrorResult(subjectIdTypeError);
    }

    // history is off unless asked for by name, and the timeline event options only mean something with the
    // timeline, so passing them without it is an error rather than silently doing nothing
    boolean includeFormer;
    boolean includeTimeline;
    Boolean timelineUserAudit;
    Boolean timelinePointInTime;
    Boolean timelineProvisioning;
    try {
      includeFormer = GrouperUtil.booleanValue(booleanArgument(arguments, "includeFormer"), false);
      includeTimeline = GrouperUtil.booleanValue(booleanArgument(arguments, "includeTimeline"), false);
      timelineUserAudit = booleanArgument(arguments, "timelineUserAudit");
      timelinePointInTime = booleanArgument(arguments, "timelinePointInTime");
      timelineProvisioning = booleanArgument(arguments, "timelineProvisioning");
    } catch (IllegalArgumentException iae) {
      return buildErrorResult(iae.getMessage());
    }
    if (!includeTimeline && (timelineUserAudit != null || timelinePointInTime != null || timelineProvisioning != null)) {
      return buildErrorResult("timelineUserAudit, timelinePointInTime and timelineProvisioning only apply with "
          + "includeTimeline true.");
    }
    boolean membersTrace = StringUtils.isBlank(stemName) && StringUtils.isBlank(attributeDefName)
        && StringUtils.isBlank(privilegeListName);
    if ((includeFormer || includeTimeline) && !membersTrace) {
      return buildErrorResult("includeFormer and includeTimeline are for the members of a group only, not for a "
          + "privilege trace.");
    }
    if (StringUtils.isBlank(groupName) && StringUtils.isBlank(privilegeListName)) {
      return buildErrorResult("privilegeListName is required with stemName or attributeDefName.");
    }

    String ownerName = StringUtils.defaultIfBlank(groupName, StringUtils.defaultIfBlank(stemName, attributeDefName));

    try {
      Field field = null;
      if (!StringUtils.isBlank(privilegeListName)) {
        field = FieldFinder.find(privilegeListName, false);
        if (!StringUtils.isBlank(groupName) && (field == null || !field.isGroupAccessField())) {
          return buildErrorResult("privilegeListName must be a group privilege list (admins, updaters, readers, "
              + "viewers, optins, optouts, groupAttrReaders, groupAttrUpdaters): '" + privilegeListName + "'.");
        }
        // the API cannot trace the folder view privilege
        if (!StringUtils.isBlank(stemName) && (field == null || !field.isStemListField()
            || field.equals(NamingPrivilege.STEM_VIEW.getField()))) {
          return buildErrorResult("privilegeListName must be a folder privilege list (stemAdmins, creators, "
              + "stemAttrReaders, stemAttrUpdaters): '" + privilegeListName + "'.");
        }
        if (!StringUtils.isBlank(attributeDefName) && (field == null || !field.isAttributeDefListField())) {
          return buildErrorResult("privilegeListName must be an attribute definition privilege list (attrAdmins, "
              + "attrUpdaters, attrReaders, attrViewers, attrOptins, attrOptouts, attrDefAttrReaders, "
              + "attrDefAttrUpdaters): '" + privilegeListName + "'.");
        }
      }

      // as the logged in user: not found and not viewable look the same
      Group group = null;
      Stem stem = null;
      AttributeDef attributeDef = null;
      if (!StringUtils.isBlank(groupName)) {
        group = GroupFinder.findByName(GrouperSession.staticGrouperSession(), groupName, false);
        if (group == null) {
          return buildErrorResult("Group not found or you are not allowed to view it: '" + groupName + "'.");
        }
      } else if (!StringUtils.isBlank(stemName)) {
        stem = StemFinder.findByName(GrouperSession.staticGrouperSession(), stemName, false);
        // the folder lookup does not check folder view privileges (and matches old names too): a folder the caller
        // cannot see is not found, like the UI folder screens, so the STEM_ADMIN error cannot confirm it or give its
        // current name
        if (stem != null && !PrivilegeHelper.canViewStemOrObjectInside(
            GrouperSession.staticGrouperSession().getSubject(), stem)) {
          stem = null;
        }
        if (stem == null) {
          return buildErrorResult("Folder not found or you are not allowed to view it: '" + stemName + "'.");
        }
      } else {
        attributeDef = AttributeDefFinder.findByName(attributeDefName, false);
        if (attributeDef == null) {
          return buildErrorResult("Attribute definition not found or you are not allowed to view it: '"
              + attributeDefName + "'.");
        }
      }

      // the subject is looked up as the logged in user, so subject privacy settings apply
      WsSubjectLookup subjectLookup = GrouperMcpSubjectUtils.createSubjectLookup(subjectIdOrIdentifier,
          subjectIdType, sourceId);
      Subject subject = subjectLookup.retrieveSubject();
      if (subject == null) {
        if (subjectLookup.retrieveSubjectFindResult() == SubjectFindResult.SUBJECT_DUPLICATE) {
          return buildErrorResult("More than one subject matches '" + subjectIdOrIdentifier
              + "': give the sourceId.");
        }
        return buildErrorResult("Subject not found: '" + subjectIdOrIdentifier + "'"
            + (StringUtils.isBlank(sourceId) ? "" : " in source '" + sourceId + "'") + ".");
      }

      // the history options are only passed through when asked for: a normal trace runs no history queries.
      // the timeline needs the former path when there is no current path (its groups make the moments), like the
      // trace screen, which always asks for it.  the former path is only returned if it was asked for.
      // provisioning events follow the UI setting, like the trace screen
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(group).assignStem(stem)
          .assignAttributeDef(attributeDef).assignSubject(subject).assignField(field).assignMaxPaths(MAX_PATHS)
          .assignIncludeFormer(includeFormer || includeTimeline).assignIncludeTimeline(includeTimeline);
      if (includeTimeline) {
        membershipTrace.assignTimelineUserAudit(GrouperUtil.booleanValue(timelineUserAudit, true))
          .assignTimelinePointInTime(GrouperUtil.booleanValue(timelinePointInTime, true))
          .assignTimelineProvisioning(GrouperUtil.booleanValue(timelineProvisioning, true)
              && GrouperProvisioningSettings.provisioningInUiEnabled());
      }
      membershipTrace.trace();

      ObjectNode resultNode = convertToJson(membershipTrace, group, stem, attributeDef, subject, field,
          includeFormer, includeTimeline);
      return buildSuccessResult(objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(resultNode));

    } catch (InsufficientPrivilegeException ipe) {
      return buildErrorResult(ipe.getMessage());
    } catch (Exception e) {
      LOG.error("Error tracing membership in: " + ownerName, e);
      return buildErrorResult("Error tracing membership in: " + ownerName + ": " + e.getMessage()
          + GrouperMcpErrorUtils.stackTraceIfAllowed(authUser, e));
    }
  }

  /**
   * convert the trace to the tool response
   * @param membershipTrace the trace
   * @param group the traced group, or null
   * @param stem the traced folder, or null
   * @param attributeDef the traced attribute definition, or null
   * @param subject the traced subject
   * @param field null for membership or the privilege list
   * @param includeFormer true if the former path was asked for
   * @param includeTimeline true if the timeline was asked for
   * @return the json
   */
  static ObjectNode convertToJson(MembershipTrace membershipTrace, Group group, Stem stem, AttributeDef attributeDef,
      Subject subject, Field field, boolean includeFormer, boolean includeTimeline) {
    ObjectNode resultNode = objectMapper.createObjectNode();
    if (group != null) {
      resultNode.put("groupName", group.getName());
    } else if (stem != null) {
      resultNode.put("stemName", stem.getName());
    } else {
      resultNode.put("attributeDefName", attributeDef.getName());
    }

    ObjectNode subjectNode = objectMapper.createObjectNode();
    subjectNode.put("subjectId", subject.getId());
    subjectNode.put("sourceId", subject.getSourceId());
    if (StringUtils.isNotBlank(subject.getName())) {
      subjectNode.put("name", subject.getName());
    }
    resultNode.set("subject", subjectNode);

    boolean privilegeTrace = membershipTrace.isPrivilegeTrace();
    resultNode.put("traced", privilegeTrace ? field.getName() : "members");
    resultNode.put(privilegeTrace ? "hasPrivilege" : "isMember", membershipTrace.isHasMembership());

    List<MembershipTracePath> paths = membershipTrace.getPaths();
    resultNode.put("pathCount", membershipTrace.getPathsVisibleCount());
    resultNode.put("pathsHiddenCount", membershipTrace.getPathsHiddenCount());
    if (membershipTrace.getPathsHiddenCount() > 0) {
      resultNode.put("pathsHiddenNote", "Paths through groups you cannot read are not shown.  Paths through "
          + "a composite factor you cannot read are not counted either.");
    }

    String subjectLabel = StringUtils.defaultIfBlank(subject.getName(), subject.getId());
    ArrayNode pathsArray = objectMapper.createArrayNode();
    for (MembershipTracePath path : paths) {
      pathsArray.add(convertPathToJson(path, subjectLabel, group));
    }
    resultNode.set("paths", pathsArray);
    if (membershipTrace.getPathsVisibleCount() > paths.size()) {
      resultNode.put("pathsTruncated", true);
      resultNode.put("pathsTruncatedNote", "Only the first " + paths.size() + " of "
          + membershipTrace.getPathsVisibleCount() + " paths are shown.");
    }
    if (!membershipTrace.isHasMembership()) {
      resultNode.put("note", privilegeTrace
          ? "The subject does not have this privilege."
          : "The subject is not a member of this group.");
    } else if (membershipTrace.isPathsNotTraceable()) {
      // the answer is from Grouper's own check, but no path explains it
      resultNode.put("pathsNotTraceable", true);
      resultNode.put("note", privilegeTrace
          ? "Grouper confirms the subject has this privilege, but the trace couldn't show a path (e.g. it "
            + "comes from being a Grouper sysadmin, or goes through a group you cannot read)."
          : "Grouper confirms the subject is a member, but the trace couldn't show a path (e.g. it goes "
            + "through a group you cannot read, such as a factor of a composite).");
    }
    if (includeFormer) {
      convertFormerToJson(membershipTrace, resultNode, subjectLabel);
    }
    if (includeTimeline) {
      // the timeline is for group traces only
      convertTimelineToJson(membershipTrace, resultNode, group.getId());
    }
    return resultNode;
  }

  /**
   * add the former path: the API only looks for one when the subject has no current path
   * @param membershipTrace the trace
   * @param resultNode add it here
   * @param subjectLabel name of the subject for the explanation
   */
  private static void convertFormerToJson(MembershipTrace membershipTrace, ObjectNode resultNode, String subjectLabel) {
    List<MembershipTraceFormerStep> formerSteps = membershipTrace.getFormerSteps();
    if (formerSteps != null && formerSteps.size() > 0) {
      ObjectNode formerPathNode = objectMapper.createObjectNode();
      ArrayNode stepsArray = objectMapper.createArrayNode();
      StringBuilder explanation = new StringBuilder(subjectLabel);
      for (int i = 0; i < formerSteps.size(); i++) {
        MembershipTraceFormerStep formerStep = formerSteps.get(i);
        ObjectNode stepNode = objectMapper.createObjectNode();
        String formerGroupName = currentGroupName(formerStep.getPitGroup().getSourceId(),
            formerStep.getPitGroup().getName());
        stepNode.put("groupName", formerGroupName);
        // the first step can be a direct or a composite membership, so not "direct"
        explanation.append(i == 0 ? " was a member of " : ", which was a member of ").append(formerGroupName);
        // null if this step is still current
        if (formerStep.getEndTime() != null) {
          stepNode.put("endTime", GrouperUtil.dateToString(formerStep.getEndTime()));
          explanation.append(" (ended ").append(GrouperUtil.dateToString(formerStep.getEndTime())).append(")");
        }
        stepsArray.add(stepNode);
      }
      explanation.append(".");
      formerPathNode.set("steps", stepsArray);
      formerPathNode.put("explanation", explanation.toString());
      resultNode.set("formerPath", formerPathNode);
    } else if (membershipTrace.isFormerPathNotTraceable()) {
      resultNode.put("formerPathNotShown", true);
      // also set when the point in time records do not line up, so this does not say there was a former membership
      resultNode.put("formerPathNote", "The former membership path could not be shown (a group on it may be one you "
          + "cannot read, or was deleted).");
    } else if (membershipTrace.isHasMembership()) {
      resultNode.put("formerPathNote", "The subject is a member now, so no former path was looked for.");
    } else {
      resultNode.put("formerPathNote", "No former membership was found.");
    }
  }

  /**
   * add the timeline: only what the UI trace screen shows, field by field.  the API already left out events and
   * states the caller cannot see
   * @param membershipTrace the trace
   * @param resultNode add it here
   * @param tracedGroupId id of the traced group, its state goes first
   */
  private static void convertTimelineToJson(MembershipTrace membershipTrace, ObjectNode resultNode,
      String tracedGroupId) {
    // null if the subject is not in point in time yet: shown the same as nothing to show, like the trace screen
    List<MembershipTraceTimelineMoment> moments = GrouperUtil.nonNull(membershipTrace.getTimelineMoments());
    ArrayNode timelineArray = objectMapper.createArrayNode();
    for (MembershipTraceTimelineMoment moment : moments) {
      ObjectNode momentNode = objectMapper.createObjectNode();
      momentNode.put("moment", GrouperUtil.dateToString(moment.getMomentOfInterest()));
      ArrayNode eventsArray = objectMapper.createArrayNode();
      List<MembershipTraceTimelineEvent> events = moment.getEvents();
      for (int i = 0; i < events.size() && i < MAX_EVENTS_PER_MOMENT; i++) {
        eventsArray.add(convertTimelineEventToJson(events.get(i)));
      }
      momentNode.set("events", eventsArray);
      if (events.size() > MAX_EVENTS_PER_MOMENT) {
        momentNode.put("eventsNotShownCount", events.size() - MAX_EVENTS_PER_MOMENT);
      }
      // the states are the groups on every visible path (not capped at the paths returned), plus groups the events
      // name: cap them like the events.  they are in no particular order, so the traced group goes first and is
      // never the one left out
      ArrayNode statesArray = objectMapper.createArrayNode();
      List<MembershipTraceTimelineState> states = new ArrayList<MembershipTraceTimelineState>();
      for (MembershipTraceTimelineState state : moment.getStates()) {
        if (Strings.CS.equals(tracedGroupId, state.getPitGroup().getSourceId())) {
          states.add(0, state);
        } else {
          states.add(state);
        }
      }
      if (states.size() > MAX_STATES_PER_MOMENT) {
        momentNode.put("statesNotShownCount", states.size() - MAX_STATES_PER_MOMENT);
      }
      for (int i = 0; i < states.size() && i < MAX_STATES_PER_MOMENT; i++) {
        MembershipTraceTimelineState state = states.get(i);
        ObjectNode stateNode = objectMapper.createObjectNode();
        stateNode.put("groupName", currentGroupName(state.getPitGroup().getSourceId(), state.getPitGroup().getName()));
        stateNode.put("isMember", state.isMember());
        statesArray.add(stateNode);
      }
      momentNode.set("statesAfter", statesArray);
      timelineArray.add(momentNode);
    }
    resultNode.set("timeline", timelineArray);
    if (membershipTrace.isTimelineOlderMomentsNotShown()) {
      resultNode.put("olderMomentsNotShown", true);
    }
    if (moments.size() == 0) {
      resultNode.put("timelineNote", "Nothing to show: no changes were found for the groups on the path that you "
          + "can read.");
    }
  }

  /**
   * one timeline event, with only the fields the trace screen shows
   * @param event the event
   * @return the json
   */
  private static ObjectNode convertTimelineEventToJson(MembershipTraceTimelineEvent event) {
    ObjectNode eventNode = objectMapper.createObjectNode();
    eventNode.put("time", GrouperUtil.dateToString(event.getTime()));
    switch (event.getType()) {
      case USER_AUDIT_ADD_MEMBERSHIP:
      case USER_AUDIT_UPDATE_MEMBERSHIP:
      case USER_AUDIT_DELETE_MEMBERSHIP:
      case USER_AUDIT_DELETE_GROUP: {
        AuditEntry auditEntry = event.getAuditEntry();
        eventNode.put("source", "userAudit");
        // the audit has the name at the time of the change: give the current name, like the trace screen, so a
        // group that was renamed or moved since does not show its old name or folder
        if (event.getType() == MembershipTraceTimelineEventType.USER_AUDIT_DELETE_GROUP) {
          eventNode.put("action", "groupDeleted");
          eventNode.put("groupName", currentGroupName(auditEntry.retrieveStringValue("id"),
              auditEntry.retrieveStringValue("name")));
        } else {
          eventNode.put("action", event.getType() == MembershipTraceTimelineEventType.USER_AUDIT_ADD_MEMBERSHIP
              ? "added" : (event.getType() == MembershipTraceTimelineEventType.USER_AUDIT_UPDATE_MEMBERSHIP
              ? "updated" : "removed"));
          eventNode.put("groupName", currentGroupName(auditEntry.retrieveStringValue("groupId"),
              auditEntry.retrieveStringValue("groupName")));
          ObjectNode memberNode = memberToJson(auditEntry.retrieveStringValue("memberId"));
          if (memberNode != null) {
            eventNode.set("member", memberNode);
          }
        }
        String performerMemberId = StringUtils.defaultIfBlank(auditEntry.getActAsMemberId(),
            auditEntry.getLoggedInMemberId());
        ObjectNode performedByNode = memberToJson(performerMemberId);
        if (performedByNode != null) {
          eventNode.set("performedBy", performedByNode);
        }
        if (!StringUtils.isBlank(auditEntry.getGrouperEngine())) {
          eventNode.put("engine", auditEntry.getGrouperEngine());
        }
        break;
      }
      case POINT_IN_TIME_MEMBERSHIP_START:
      case POINT_IN_TIME_MEMBERSHIP_END:
        // the traced subject's membership, direct or indirect.  point in time has a row per path, so one path can
        // end while another keeps the subject a member: statesAfter says whether they are a member
        eventNode.put("source", "pointInTime");
        eventNode.put("action", event.getType() == MembershipTraceTimelineEventType.POINT_IN_TIME_MEMBERSHIP_START
            ? "membershipPathStarted" : "membershipPathEnded");
        eventNode.put("groupName", currentGroupName(event.getPitGroup().getSourceId(), event.getPitGroup().getName()));
        break;
      case PROVISIONING_IN_TARGET_START:
      case PROVISIONING_IN_TARGET_END:
        // the traced subject's membership, in a target the caller can view
        eventNode.put("source", "provisioning");
        eventNode.put("action", event.getType() == MembershipTraceTimelineEventType.PROVISIONING_IN_TARGET_START
            ? "addedToTarget" : "removedFromTarget");
        // the sync row's name can be stale or empty
        eventNode.put("groupName", currentGroupName(event.getGcGrouperSyncMembership().getGrouperSyncGroup().getGroupId(),
            event.getGcGrouperSyncMembership().getGrouperSyncGroup().getGroupName()));
        eventNode.put("provisionerName", event.getGcGrouperSyncMembership().getGrouperSync().getProvisionerName());
        break;
      default:
        break;
    }
    return eventNode;
  }

  /**
   * the current name of a group in the history, like the trace screen, which links the current group.  found as
   * root: the API already checked the caller can READ the group the history item is about
   * @param groupId the group id, may be blank
   * @param storedName the name stored with the history item, used when the group no longer exists
   * @return the name
   */
  private static String currentGroupName(final String groupId, String storedName) {
    if (StringUtils.isBlank(groupId)) {
      return storedName;
    }
    Group group = (Group)GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {

      @Override
      public Object callback(GrouperSession grouperSession) throws GrouperSessionException {
        return GroupFinder.findByUuid(grouperSession, groupId, false);
      }
    });
    return group == null ? storedName : group.getName();
  }

  /**
   * the subject of a member in a timeline event (the member of the membership, or who made the change).  the
   * member is found as root, like the trace screen (the API already checked the caller can READ the group), and
   * the subject as the caller, so subject privacy settings apply: if the caller cannot see the subject, only its
   * id and source are given
   * @param memberId the member id, may be blank
   * @return the json, or null if there is no member
   */
  private static ObjectNode memberToJson(final String memberId) {
    if (StringUtils.isBlank(memberId)) {
      return null;
    }
    Member member = (Member)GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {

      @Override
      public Object callback(GrouperSession grouperSession) throws GrouperSessionException {
        return MemberFinder.findByUuid(grouperSession, memberId, false);
      }
    });
    if (member == null) {
      return null;
    }
    ObjectNode memberNode = objectMapper.createObjectNode();
    memberNode.put("subjectId", member.getSubjectId());
    memberNode.put("sourceId", member.getSubjectSourceId());
    // an old audit can name a subject whose source is down, removed or not unique: give the id and source only,
    // rather than failing the whole trace
    Subject subject = null;
    try {
      subject = SubjectFinder.findByIdAndSource(member.getSubjectId(), member.getSubjectSourceId(), false);
    } catch (RuntimeException re) {
      LOG.debug("Cannot look up subject " + member.getSubjectSourceId() + " / " + member.getSubjectId(), re);
    }
    if (subject != null && StringUtils.isNotBlank(subject.getName())) {
      memberNode.put("name", subject.getName());
    }
    return memberNode;
  }

  /**
   * convert one path
   * @param path the path
   * @param subjectLabel name of the subject for the explanation
   * @param group the traced group
   * @return the json
   */
  private static ObjectNode convertPathToJson(MembershipTracePath path, String subjectLabel, Group group) {
    ObjectNode pathNode = objectMapper.createObjectNode();
    pathNode.put("membershipType", path.getMembershipType() == null ? null
        : path.getMembershipType().name().toLowerCase());
    if (path.isEveryEntity()) {
      pathNode.put("throughEveryone", true);
    }
    if (path.getFields().size() > 0) {
      ArrayNode privilegesArray = objectMapper.createArrayNode();
      for (Field privilegeField : path.getFields()) {
        privilegesArray.add(privilegeField.getName());
      }
      pathNode.set("privilegesAssigned", privilegesArray);
      ArrayNode impliedArray = objectMapper.createArrayNode();
      for (Field privilegeField : path.getFieldsIncludingImplied()) {
        impliedArray.add(privilegeField.getName());
      }
      pathNode.set("privilegesIncludingImplied", impliedArray);
    }

    ArrayNode stepsArray = objectMapper.createArrayNode();
    StringBuilder explanation = new StringBuilder(path.isEveryEntity() ? "Everyone (EveryEntity)" : subjectLabel);
    List<MembershipTraceStep> steps = path.getSteps();
    for (int i = 0; i < steps.size(); i++) {
      MembershipTraceStep step = steps.get(i);
      ObjectNode stepNode = objectMapper.createObjectNode();
      // the privilege step of a folder or attribute definition trace has no group
      String stepOwnerName;
      if (step.getStem() != null) {
        stepOwnerName = step.getStem().getName();
        stepNode.put("stemName", stepOwnerName);
      } else if (step.getAttributeDef() != null) {
        stepOwnerName = step.getAttributeDef().getName();
        stepNode.put("attributeDefName", stepOwnerName);
      } else {
        stepOwnerName = step.getGroup().getName();
        stepNode.put("groupName", stepOwnerName);
      }

      // a composite clause ends with its other factor, so "which" would point there: name the composite instead
      String connector = ", which ";
      if (i > 0 && steps.get(i - 1).isComposite()) {
        connector = "; " + steps.get(i - 1).getGroup().getName() + " ";
      }

      if (step.isPrivilege()) {
        stepNode.put("relation", "privilege");
        String privileges = GrouperUtil.join(fieldNames(path.getFields()).iterator(), ", ");
        explanation.append(i == 0 ? " has " : connector + "has ").append(privileges).append(" on ")
          .append(stepOwnerName);
      } else if (i == 0) {
        stepNode.put("relation", "directMember");
        explanation.append(" is a direct member of ").append(step.getGroup().getName());
        if (step.isScriptedGroup()) {
          stepNode.put("scriptedGroup", true);
          explanation.append(" (this is a scripted group; to see which parts of its script the subject "
              + "matches, use group_save action analyzeJexlScript with this subject, which needs readwrite "
              + "access and the privilege to edit the group's script)");
        }
      } else if (step.isComposite()) {
        stepNode.put("relation", "compositeFactor");
        stepNode.put("compositeType", step.getCompositeType().getName());
        stepNode.put("pathThroughFactor", step.isPathThroughLeftFactor() ? "left" : "right");
        String otherFactorLabel = step.isOtherFactorHidden() ? "a group you cannot view"
            : step.getOtherFactor().getName();
        if (step.isOtherFactorHidden()) {
          stepNode.put("otherFactorHidden", true);
        } else {
          stepNode.put("otherFactorGroupName", step.getOtherFactor().getName());
        }
        String previousGroupName = steps.get(i - 1).getGroup().getName();
        explanation.append(connector).append("is ");
        if (step.getCompositeType() == CompositeType.COMPLEMENT) {
          explanation.append("the left factor of composite ").append(step.getGroup().getName())
            .append(" (").append(previousGroupName).append(" minus ").append(otherFactorLabel)
            .append("), and the subject is not in ").append(otherFactorLabel);
        } else if (step.getCompositeType() == CompositeType.INTERSECTION) {
          explanation.append("a factor of composite ").append(step.getGroup().getName())
            .append(" (").append(previousGroupName).append(" and ").append(otherFactorLabel)
            .append("), and the subject is also in ").append(otherFactorLabel);
        } else {
          explanation.append("a factor of composite ").append(step.getGroup().getName())
            .append(" (").append(step.getCompositeType().getName()).append(")");
        }
      } else {
        stepNode.put("relation", "memberOf");
        explanation.append(connector).append("is a member of ").append(step.getGroup().getName());
      }

      // the direct membership's dates, named like memberships_get
      if (step.getEnabledTime() != null) {
        stepNode.put("startTime", GrouperUtil.dateToString(step.getEnabledTime()));
      }
      if (step.getDisabledTime() != null) {
        stepNode.put("endTime", GrouperUtil.dateToString(step.getDisabledTime()));
        explanation.append(" (until ").append(GrouperUtil.dateToString(step.getDisabledTime())).append(")");
      }
      stepsArray.add(stepNode);
    }
    explanation.append(".");
    pathNode.set("steps", stepsArray);
    pathNode.put("explanation", explanation.toString());
    return pathNode;
  }

  /**
   * @param fields privilege fields
   * @return their names
   */
  private static List<String> fieldNames(Iterable<Field> fields) {
    List<String> names = new ArrayList<String>();
    for (Field field : fields) {
      names.add(field.getName());
    }
    return names;
  }

  /**
   * @param arguments the arguments
   * @param name the argument name
   * @return the boolean value, or null if it is not given
   * @throws IllegalArgumentException if it is not true or false
   */
  private static Boolean booleanArgument(JsonNode arguments, String name) {
    if (arguments == null || !arguments.has(name) || arguments.get(name).isNull()) {
      return null;
    }
    JsonNode value = arguments.get(name);
    if (value.isBoolean()) {
      return value.booleanValue();
    }
    if (value.isTextual() && ("true".equalsIgnoreCase(value.asText()) || "false".equalsIgnoreCase(value.asText()))) {
      return "true".equalsIgnoreCase(value.asText());
    }
    throw new IllegalArgumentException(name + " must be true or false.");
  }

  /**
   * @param arguments the arguments
   * @param name the argument name
   * @return the text value or null
   */
  private static String textArgument(JsonNode arguments, String name) {
    return arguments != null && arguments.has(name) && !arguments.get(name).isNull()
        ? arguments.get(name).asText() : null;
  }

  /**
   * build a successful MCP tool result
   * @param text the text
   * @return the result
   */
  private static ObjectNode buildSuccessResult(String text) {
    ObjectNode result = objectMapper.createObjectNode();
    ArrayNode content = objectMapper.createArrayNode();
    ObjectNode textContent = objectMapper.createObjectNode();
    textContent.put("type", "text");
    textContent.put("text", text);
    content.add(textContent);
    result.set("content", content);
    result.put("isError", false);
    return result;
  }

  /**
   * build an error MCP tool result
   * @param errorMessage the message
   * @return the result
   */
  private static ObjectNode buildErrorResult(String errorMessage) {
    ObjectNode result = objectMapper.createObjectNode();
    ArrayNode content = objectMapper.createArrayNode();
    ObjectNode textContent = objectMapper.createObjectNode();
    textContent.put("type", "text");
    textContent.put("text", errorMessage);
    content.add(textContent);
    result.set("content", content);
    result.put("isError", true);
    return result;
  }
}
