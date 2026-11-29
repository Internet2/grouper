/*******************************************************************************
 * Copyright 2024 Internet2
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

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.misc.GrouperVersion;
import edu.internet2.middleware.grouper.privs.Privilege;
import edu.internet2.middleware.grouper.privs.PrivilegeType;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouper.ws.GrouperServiceLogic;
import edu.internet2.middleware.grouper.ws.coresoap.WsAssignGrouperPrivilegesLiteResult;
import edu.internet2.middleware.grouper.ws.coresoap.WsSubjectLookup;
import edu.internet2.middleware.subject.Subject;

/**
 * MCP tool handler for assigning or removing privileges on a Grouper group or stem.
 * Supports granting or revoking a privilege for a subject on a group or stem.
 * Delegates to the WS assignGrouperPrivilegesLite service logic for consistency.
 *
 * @author mchyzer
 */
public class GrouperMcpAssignGrouperPrivilegesLite {

  private static final Log LOG = GrouperUtil.getLog(GrouperMcpAssignGrouperPrivilegesLite.class);

  private static final ObjectMapper objectMapper = new ObjectMapper();

  /**
   * return the MCP tool definition for privilege_assign
   * @return the tool definition as a Jackson ObjectNode
   */
  public static ObjectNode toolDefinition() {
    ObjectNode tool = objectMapper.createObjectNode();
    tool.put("name", "privilege_assign");
    tool.put("description",
        "Assign or remove a privilege on a Grouper group, stem, or attribute definition for a subject. "
        + "Specify the subject, one of groupName, stemName or attributeDefName, the privilege type "
        + "and name, and whether to grant (allowed=true) or revoke (allowed=false) the privilege. "
        + "Privileges on an attribute definition need ATTR_ADMIN on it.");

    ObjectNode inputSchema = objectMapper.createObjectNode();
    inputSchema.put("type", "object");

    ObjectNode properties = objectMapper.createObjectNode();

    GrouperMcpSubjectUtils.addSubjectIdOrIdentifierProperty(properties,
        "The subject ID or identifier to assign the privilege to (e.g., login ID, netid, eppn, or subject ID).");
    GrouperMcpSubjectUtils.addSubjectIdTypeProperty(properties);
    GrouperMcpSubjectUtils.addSourceIdProperty(properties, null);

    ObjectNode groupNameProp = objectMapper.createObjectNode();
    groupNameProp.put("type", "string");
    groupNameProp.put("description",
        "The fully qualified group name to assign the privilege on "
        + "(e.g., 'stem1:stem2:groupName'). "
        + "Mutually exclusive with stemName.");
    properties.set("groupName", groupNameProp);

    ObjectNode stemNameProp = objectMapper.createObjectNode();
    stemNameProp.put("type", "string");
    stemNameProp.put("description",
        "The fully qualified stem name to assign the privilege on "
        + "(e.g., 'stem1:stem2'). "
        + "Mutually exclusive with groupName.");
    properties.set("stemName", stemNameProp);

    ObjectNode attributeDefNameProp = objectMapper.createObjectNode();
    attributeDefNameProp.put("type", "string");
    attributeDefNameProp.put("description",
        "The fully qualified attribute definition name to assign the privilege on "
        + "(e.g., 'app:myApp:attributes:myAttributeDef'). "
        + "Mutually exclusive with groupName and stemName. Use privilegeType attrDef.");
    properties.set("attributeDefName", attributeDefNameProp);

    ObjectNode privilegeTypeProp = objectMapper.createObjectNode();
    privilegeTypeProp.put("type", "string");
    ArrayNode privilegeTypeEnum = objectMapper.createArrayNode();
    privilegeTypeEnum.add("access");
    privilegeTypeEnum.add("naming");
    privilegeTypeEnum.add(GrouperMcpAttributeDefPrivileges.PRIVILEGE_TYPE);
    privilegeTypeProp.set("enum", privilegeTypeEnum);
    privilegeTypeProp.put("description",
        "The privilege type: 'access' for group privileges, "
        + "'naming' for stem privileges, 'attrDef' for attribute definition privileges.");
    properties.set("privilegeType", privilegeTypeProp);

    ObjectNode privilegeNameProp = objectMapper.createObjectNode();
    privilegeNameProp.put("type", "string");
    privilegeNameProp.put("description",
        "The specific privilege name to assign or remove. "
        + "For groups (access): read, view, update, admin, optin, optout, "
        + "groupAttrRead, groupAttrUpdate. "
        + "For stems (naming): stem, create, stemAdmin, stemAttrRead, stemAttrUpdate. "
        + "For attribute definitions (attrDef): " + GrouperMcpAttributeDefPrivileges.PRIVILEGE_NAMES
        + ". attrRead lets the subject read the attribute's values, attrUpdate lets it assign them.");
    properties.set("privilegeName", privilegeNameProp);

    ObjectNode allowedProp = objectMapper.createObjectNode();
    allowedProp.put("type", "boolean");
    allowedProp.put("description",
        "True to grant the privilege, false to revoke it.");
    properties.set("allowed", allowedProp);

    inputSchema.set("properties", properties);

    ArrayNode required = objectMapper.createArrayNode();
    required.add("privilegeType");
    required.add("privilegeName");
    required.add("allowed");
    inputSchema.set("required", required);

    tool.set("inputSchema", inputSchema);

    return tool;
  }

  /**
   * execute the privilege_assign tool by delegating to the WS service logic
   * @param arguments the tool arguments from the MCP request
   * @param authUser the authenticated user
   * @return the MCP tool result
   */
  public static ObjectNode execute(JsonNode arguments, GrouperMcpAuthUser authUser) {

    String subjectIdOrIdentifier = arguments != null && arguments.has("subjectIdOrIdentifier")
        ? arguments.get("subjectIdOrIdentifier").asText() : null;
    String subjectIdType = arguments != null && arguments.has("subjectIdType")
        ? arguments.get("subjectIdType").asText() : null;
    String sourceId = arguments != null && arguments.has("sourceId")
        ? arguments.get("sourceId").asText() : null;
    String groupName = arguments != null && arguments.has("groupName")
        ? arguments.get("groupName").asText() : null;
    String stemName = arguments != null && arguments.has("stemName")
        ? arguments.get("stemName").asText() : null;
    String privilegeTypeString = arguments != null && arguments.has("privilegeType")
        ? arguments.get("privilegeType").asText() : null;
    String privilegeNameString = arguments != null && arguments.has("privilegeName")
        ? arguments.get("privilegeName").asText() : null;
    boolean allowed = arguments != null && arguments.has("allowed")
        && arguments.get("allowed").asBoolean(false);

    if (StringUtils.isBlank(subjectIdOrIdentifier)) {
      return buildErrorResult("subjectIdOrIdentifier is required.");
    }

    // validate subjectIdType if provided
    String subjectIdTypeError = GrouperMcpSubjectUtils.validateSubjectIdType(subjectIdType);
    if (subjectIdTypeError != null) {
      return buildErrorResult(subjectIdTypeError);
    }

    // create the WsSubjectLookup to extract the right subjectId/subjectIdentifier fields
    WsSubjectLookup wsSubjectLookup = GrouperMcpSubjectUtils.createSubjectLookup(
        subjectIdOrIdentifier, subjectIdType, sourceId);
    String subjectId = wsSubjectLookup.getSubjectId();
    String subjectIdentifier = wsSubjectLookup.getSubjectIdentifier();
    String subjectSourceId = wsSubjectLookup.getSubjectSourceId();
    String attributeDefName = StringUtils.trimToNull(GrouperUtil.jsonJacksonGetString(arguments, "attributeDefName"));
    if (StringUtils.isBlank(groupName) && StringUtils.isBlank(stemName) && attributeDefName == null) {
      return buildErrorResult("One of groupName, stemName or attributeDefName is required.");
    }
    if (StringUtils.isBlank(privilegeTypeString)) {
      return buildErrorResult("privilegeType is required.");
    }
    if (StringUtils.isBlank(privilegeNameString)) {
      return buildErrorResult("privilegeName is required.");
    }

    boolean attrDefPrivilegeType = GrouperMcpAttributeDefPrivileges.isAttributeDefPrivilegeType(privilegeTypeString);
    if (attributeDefName != null || attrDefPrivilegeType) {
      if (attributeDefName == null) {
        return buildErrorResult("attributeDefName is required for privilegeType attrDef.");
      }
      if (StringUtils.isNotBlank(groupName) || StringUtils.isNotBlank(stemName)) {
        return buildErrorResult("Give only one of groupName, stemName or attributeDefName.");
      }
      if (!attrDefPrivilegeType) {
        return buildErrorResult("privilegeType must be attrDef with attributeDefName.");
      }
      try {
        GrouperMcpAttributeDefPrivileges.Result result = GrouperMcpAttributeDefPrivileges.assign(
            authUser, attributeDefName, wsSubjectLookup, subjectIdOrIdentifier, privilegeNameString, allowed);
        return result.isError() ? buildErrorResult(result.getText()) : buildSuccessResult(result.getText());
      } catch (Exception e) {
        LOG.error("Error assigning attribute definition privilege", e);
        return buildErrorResult("Error assigning privilege: " + e.getMessage()
            + GrouperMcpErrorUtils.stackTraceIfAllowed(authUser, e));
      }
    }

    // protected-resource rules and read-write scope on the group or folder the name really
    // resolves to (it can be an alternate, old, name), see GrouperMcpResolvedTargetGate.  the
    // write below uses that object's uuid, so the object checked is the object changed
    String groupUuid = null;
    String stemUuid = null;
    if (StringUtils.isNotBlank(groupName)) {
      GrouperMcpResolvedTargetGate.Target target =
          GrouperMcpResolvedTargetGate.checkGroupByName(authUser, groupName, false);
      if (target.getError() != null) {
        return buildErrorResult(target.getError());
      }
      groupUuid = target.getUuid();
    }
    if (StringUtils.isNotBlank(stemName)) {
      GrouperMcpResolvedTargetGate.Target target =
          GrouperMcpResolvedTargetGate.checkStemByName(authUser, stemName, false);
      if (target.getError() != null) {
        return buildErrorResult(target.getError());
      }
      stemUuid = target.getUuid();
    }

    // the subject, by source and id, resolved by the same lookup the write is built from
    String subjectError = GrouperMcpResolvedTargetGate.checkSubjectLookup(
        authUser, wsSubjectLookup, subjectIdOrIdentifier, false);
    if (subjectError != null) {
      return buildErrorResult(subjectError);
    }

    // when the scope check resolved the subject, pass its id and source rather than the typed
    // value, so the web service logic cannot resolve the value to a different subject
    if (authUser.isConsentScopeEnforced() && authUser.isSubjectReadwriteScopeLimited()) {
      Subject resolvedSubject = wsSubjectLookup.retrieveSubject();
      if (resolvedSubject != null) {
        subjectId = resolvedSubject.getId();
        subjectSourceId = resolvedSubject.getSourceId();
        subjectIdentifier = null;
      }
    }

    // by uuid when the name resolved; the web service lookup takes the name or the uuid
    String groupNameForWrite = groupUuid != null ? null : groupName;
    String stemNameForWrite = stemUuid != null ? null : stemName;

    try {

      PrivilegeType privilegeTypeEnum = PrivilegeType.valueOfIgnoreCase(privilegeTypeString);
      Privilege privilegeEnum = privilegeTypeEnum.retrievePrivilege(privilegeNameString);

      WsAssignGrouperPrivilegesLiteResult wsResult = GrouperServiceLogic.assignGrouperPrivilegesLite(
          GrouperVersion.currentVersion(),
          subjectId, subjectSourceId, subjectIdentifier,
          groupNameForWrite, groupUuid,
          stemNameForWrite, stemUuid,
          privilegeTypeEnum, privilegeEnum,
          allowed,
          null, null, null,  // actAs
          false, null,  // includeSubjectDetail
          false,  // includeGroupDetail
          null, null, null, null  // params
      );

      // check for overall errors
      if (wsResult.getResultMetadata() != null
          && !"T".equals(wsResult.getResultMetadata().getSuccess())) {
        return buildErrorResult(wsResult.getResultMetadata().getResultMessage());
      }

      // build clean MCP-friendly result
      ObjectNode resultNode = objectMapper.createObjectNode();
      if (wsResult.getResultMetadata() != null) {
        resultNode.put("resultCode", wsResult.getResultMetadata().getResultCode());
        resultNode.put("success", "T".equals(wsResult.getResultMetadata().getSuccess()));
      }
      String resultText = objectMapper.writerWithDefaultPrettyPrinter()
          .writeValueAsString(resultNode);
      return buildSuccessResult(resultText);

    } catch (Exception e) {
      LOG.error("Error assigning privilege", e);
      return buildErrorResult("Error assigning privilege: " + e.getMessage()
          + GrouperMcpErrorUtils.stackTraceIfAllowed(authUser, e));
    }
  }

  /**
   * build a successful MCP tool result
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
