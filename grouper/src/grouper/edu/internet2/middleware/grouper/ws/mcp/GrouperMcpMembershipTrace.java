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
import edu.internet2.middleware.grouper.exception.InsufficientPrivilegeException;
import edu.internet2.middleware.grouper.membership.MembershipTrace;
import edu.internet2.middleware.grouper.membership.MembershipTrace.MembershipTracePath;
import edu.internet2.middleware.grouper.membership.MembershipTrace.MembershipTraceStep;
import edu.internet2.middleware.grouper.misc.CompositeType;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouper.ws.coresoap.WsSubjectLookup;
import edu.internet2.middleware.grouper.ws.coresoap.WsSubjectLookup.SubjectFindResult;
import edu.internet2.middleware.subject.Subject;

/**
 * MCP tool membership_trace: explain why a subject is a member of a group, or has a privilege on it,
 * by returning up to 50 visible paths from the subject to the group through nested groups and composite factors.
 * The logic, including what the caller is allowed to see, is in {@link MembershipTrace}: tracing members
 * needs READ on the group, tracing a privilege needs ADMIN, paths through groups the caller cannot READ
 * are only counted, and the other factor of a composite is named only if the caller can VIEW it.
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

  /**
   * return the MCP tool definition for membership_trace
   * @return the tool definition
   */
  public static ObjectNode toolDefinition() {
    ObjectNode tool = objectMapper.createObjectNode();
    tool.put("name", "membership_trace");
    tool.put("description",
        "Explain why a subject is a member of a group, or has a privilege on it: returns up to "
        + MAX_PATHS + " visible paths from the subject to the group, through nested groups and composite "
        + "factors, in one call.  Use "
        + "this instead of following memberships group by group.  Each path has the steps and a "
        + "plain-language explanation, and each direct membership (not a privilege grant) has its "
        + "startTime and endTime if it has them.  Tracing members needs READ on the group, tracing a privilege needs "
        + "ADMIN.  Paths through groups you cannot read are counted in pathsHiddenCount, not shown, "
        + "except paths through a composite factor you cannot read, which are neither shown nor counted.  "
        + "isMember and hasPrivilege come from Grouper's own check: if no path can explain them, "
        + "pathsNotTraceable is true.  "
        + "A privilege trace includes privileges granted to everyone (EveryEntity), marked throughEveryone, "
        + "and implied privileges (e.g. admin implies update).  Sysadmins have every privilege without a "
        + "path.  A scripted (ABAC) group's members show as direct members, marked scriptedGroup if you can "
        + "read the group's attributes.");

    ObjectNode inputSchema = objectMapper.createObjectNode();
    inputSchema.put("type", "object");
    ObjectNode properties = objectMapper.createObjectNode();

    ObjectNode groupNameProp = objectMapper.createObjectNode();
    groupNameProp.put("type", "string");
    groupNameProp.put("description", "The fully qualified group name to trace (e.g., 'stem1:stem2:groupName').");
    properties.set("groupName", groupNameProp);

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
    privilegeProp.set("enum", privilegeEnum);
    privilegeProp.put("description",
        "Privilege list to trace instead of membership, e.g. updaters for why the subject can update the "
        + "group's members.  Leave out to trace membership.");
    properties.set("privilegeListName", privilegeProp);

    inputSchema.set("properties", properties);
    ArrayNode required = objectMapper.createArrayNode();
    required.add("groupName");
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
    String subjectIdOrIdentifier = textArgument(arguments, "subjectIdOrIdentifier");
    String subjectIdType = textArgument(arguments, "subjectIdType");
    String sourceId = textArgument(arguments, "sourceId");
    String privilegeListName = textArgument(arguments, "privilegeListName");

    if (StringUtils.isBlank(groupName)) {
      return buildErrorResult("groupName is required.");
    }
    if (StringUtils.isBlank(subjectIdOrIdentifier)) {
      return buildErrorResult("subjectIdOrIdentifier is required.");
    }
    String subjectIdTypeError = GrouperMcpSubjectUtils.validateSubjectIdType(subjectIdType);
    if (subjectIdTypeError != null) {
      return buildErrorResult(subjectIdTypeError);
    }

    try {
      Field field = null;
      if (!StringUtils.isBlank(privilegeListName)) {
        field = FieldFinder.find(privilegeListName, false);
        if (field == null || !field.isGroupAccessField()) {
          return buildErrorResult("privilegeListName must be a group privilege list (admins, updaters, readers, "
              + "viewers, optins, optouts, groupAttrReaders, groupAttrUpdaters): '" + privilegeListName + "'.");
        }
      }

      // as the logged in user: not found and not viewable look the same
      Group group = GroupFinder.findByName(GrouperSession.staticGrouperSession(), groupName, false);
      if (group == null) {
        return buildErrorResult("Group not found or you are not allowed to view it: '" + groupName + "'.");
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

      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(group).assignSubject(subject)
          .assignField(field).assignMaxPaths(MAX_PATHS).trace();

      ObjectNode resultNode = convertToJson(membershipTrace, group, subject, field);
      return buildSuccessResult(objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(resultNode));

    } catch (InsufficientPrivilegeException ipe) {
      return buildErrorResult(ipe.getMessage());
    } catch (Exception e) {
      LOG.error("Error tracing membership in group: " + groupName, e);
      return buildErrorResult("Error tracing membership in group: " + e.getMessage()
          + GrouperMcpErrorUtils.stackTraceIfAllowed(authUser, e));
    }
  }

  /**
   * convert the trace to the tool response
   * @param membershipTrace the trace
   * @param group the traced group
   * @param subject the traced subject
   * @param field null for membership or the privilege list
   * @return the json
   */
  static ObjectNode convertToJson(MembershipTrace membershipTrace, Group group, Subject subject, Field field) {
    ObjectNode resultNode = objectMapper.createObjectNode();
    resultNode.put("groupName", group.getName());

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
    return resultNode;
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
      stepNode.put("groupName", step.getGroup().getName());

      // a composite clause ends with its other factor, so "which" would point there: name the composite instead
      String connector = ", which ";
      if (i > 0 && steps.get(i - 1).isComposite()) {
        connector = "; " + steps.get(i - 1).getGroup().getName() + " ";
      }

      if (step.isPrivilege()) {
        stepNode.put("relation", "privilege");
        String privileges = GrouperUtil.join(fieldNames(path.getFields()).iterator(), ", ");
        explanation.append(i == 0 ? " has " : connector + "has ").append(privileges).append(" on ")
          .append(step.getGroup().getName());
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
