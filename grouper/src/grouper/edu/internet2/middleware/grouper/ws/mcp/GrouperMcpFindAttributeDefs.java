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
import java.util.Collections;
import java.util.List;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.apache.commons.logging.Log;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.Stem.Scope;
import edu.internet2.middleware.grouper.StemFinder;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.attr.AttributeDefName;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefFinder;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefNameFinder;
import edu.internet2.middleware.grouper.internal.dao.QueryOptions;
import edu.internet2.middleware.grouper.privs.AttributeDefPrivilege;
import edu.internet2.middleware.grouper.util.GrouperUtil;

/**
 * MCP tool handler for finding attribute definitions and showing their settings (GRP-7604).
 *
 * <p>Calls AttributeDefFinder directly rather than the WS findAttributeDefs operation, since the
 * WS bean does not carry what an attribute definition can be assigned to, which is the setting a
 * caller most often needs before assigning or creating attributes.</p>
 *
 * <p>Security: runs as the calling user and only returns attribute definitions the caller can
 * see (ATTR_VIEW or better), as the WS operation does.</p>
 */
public class GrouperMcpFindAttributeDefs {

  /** logger */
  private static final Log LOG = GrouperUtil.getLog(GrouperMcpFindAttributeDefs.class);

  /** json mapper */
  private static final ObjectMapper objectMapper = new ObjectMapper();

  /** most attribute def names listed for one attribute definition with includeAttributeDefNames */
  static final int MAX_ATTRIBUTE_DEF_NAMES_PER_DEF = 100;

  /**
   * what an attribute definition can be assigned to, in the words attribute assign types use
   * (see attribute_def_name_find and attribute_assignment_save)
   */
  public static final List<String> ASSIGN_TO_VALUES = Collections.unmodifiableList(GrouperUtil.toList(
      "group", "group_asgn", "stem", "stem_asgn", "member", "member_asgn",
      "imm_mem", "imm_mem_asgn", "any_mem", "any_mem_asgn", "attr_def", "attr_def_asgn"));

  /** attribute def types, for the tool schemas */
  static final List<String> ATTRIBUTE_DEF_TYPE_VALUES = Collections.unmodifiableList(GrouperUtil.toList(
      "attr", "domain", "limit", "perm", "service", "type"));

  /** attribute def value types, for the tool schemas */
  static final List<String> VALUE_TYPE_VALUES = Collections.unmodifiableList(GrouperUtil.toList(
      "marker", "string", "integer", "floating", "timestamp", "memberId"));

  /**
   * return the MCP tool definition for attribute_def_find
   * @return the tool definition as a Jackson ObjectNode
   */
  public static ObjectNode toolDefinition() {
    ObjectNode tool = objectMapper.createObjectNode();
    tool.put("name", "attribute_def_find");
    tool.put("description",
        "Find attribute definitions in Grouper by scope (partial name match), exact name, or "
        + "parent folder, and show their settings: attributeDefType, valueType, multiValued, "
        + "multiAssignable, and assignTo (what the attribute can be assigned to, e.g. group, "
        + "stem, imm_mem). Optionally lists the attribute def names under each definition. "
        + "Only attribute definitions you can view are returned.");

    ObjectNode inputSchema = objectMapper.createObjectNode();
    inputSchema.put("type", "object");

    ObjectNode properties = objectMapper.createObjectNode();

    ObjectNode scopeProp = objectMapper.createObjectNode();
    scopeProp.put("type", "string");
    scopeProp.put("description",
        "Search scope for partial name matching "
        + "(e.g., 'app:myApp' to find attribute definitions whose name contains that string).");
    properties.set("scope", scopeProp);

    ObjectNode splitScopeProp = objectMapper.createObjectNode();
    splitScopeProp.put("type", "boolean");
    splitScopeProp.put("description",
        "If true, split the scope by whitespace and find attribute definitions matching every term.");
    properties.set("splitScope", splitScopeProp);

    ObjectNode attributeDefNameProp = objectMapper.createObjectNode();
    attributeDefNameProp.put("type", "string");
    attributeDefNameProp.put("description",
        "Exact attribute definition name to look up (e.g., 'app:myApp:attributes:myAttributeDef').");
    properties.set("attributeDefName", attributeDefNameProp);

    ObjectNode parentStemNameProp = objectMapper.createObjectNode();
    parentStemNameProp.put("type", "string");
    parentStemNameProp.put("description",
        "Only attribute definitions in this folder (see parentStemNameScope).");
    properties.set("parentStemName", parentStemNameProp);

    ObjectNode parentStemNameScopeProp = objectMapper.createObjectNode();
    parentStemNameScopeProp.put("type", "string");
    ArrayNode parentStemNameScopeEnum = objectMapper.createArrayNode();
    parentStemNameScopeEnum.add("ONE_LEVEL");
    parentStemNameScopeEnum.add("ALL_IN_SUBTREE");
    parentStemNameScopeProp.set("enum", parentStemNameScopeEnum);
    parentStemNameScopeProp.put("description",
        "With parentStemName: ONE_LEVEL is only directly in the folder, ALL_IN_SUBTREE (the "
        + "default) is anywhere under it.");
    properties.set("parentStemNameScope", parentStemNameScopeProp);

    ObjectNode includeNamesProp = objectMapper.createObjectNode();
    includeNamesProp.put("type", "boolean");
    includeNamesProp.put("description",
        "If true, also list the attribute def names under each attribute definition (up to "
        + MAX_ATTRIBUTE_DEF_NAMES_PER_DEF + " each). Use it to check that an attribute name "
        + "exists before relying on it. Default is false.");
    properties.set("includeAttributeDefNames", includeNamesProp);

    ObjectNode pageSizeProp = objectMapper.createObjectNode();
    pageSizeProp.put("type", "integer");
    pageSizeProp.put("description",
        "Number of results per page. Default is 50.");
    pageSizeProp.put("default", 50);
    properties.set("pageSize", pageSizeProp);

    ObjectNode pageNumberProp = objectMapper.createObjectNode();
    pageNumberProp.put("type", "integer");
    pageNumberProp.put("description",
        "Page number to retrieve (1-based). Default is 1.");
    pageNumberProp.put("default", 1);
    properties.set("pageNumber", pageNumberProp);

    inputSchema.set("properties", properties);

    tool.set("inputSchema", inputSchema);

    return tool;
  }

  /**
   * execute the attribute_def_find tool as the calling user
   * @param arguments the tool arguments from the MCP request
   * @param authUser the authenticated user
   * @return the MCP tool result
   */
  public static ObjectNode execute(JsonNode arguments, GrouperMcpAuthUser authUser) {

    String scope = GrouperUtil.jsonJacksonGetString(arguments, "scope");
    boolean splitScope = arguments != null && arguments.path("splitScope").asBoolean(false);
    String attributeDefName = GrouperUtil.jsonJacksonGetString(arguments, "attributeDefName");
    String parentStemName = GrouperUtil.jsonJacksonGetString(arguments, "parentStemName");
    String parentStemNameScope = GrouperUtil.jsonJacksonGetString(arguments, "parentStemNameScope");
    boolean includeAttributeDefNames = arguments != null
        && arguments.path("includeAttributeDefNames").asBoolean(false);
    int pageSize = arguments != null && arguments.has("pageSize")
        ? arguments.get("pageSize").asInt() : 50;
    int pageNumber = arguments != null && arguments.has("pageNumber")
        ? arguments.get("pageNumber").asInt() : 1;

    if (splitScope && StringUtils.isBlank(scope)) {
      return buildErrorResult("splitScope needs a scope.");
    }

    try {

      GrouperSession grouperSession = GrouperSession.staticGrouperSession();

      AttributeDefFinder attributeDefFinder = new AttributeDefFinder()
          .assignSubject(grouperSession.getSubject())
          .assignPrivileges(AttributeDefPrivilege.ATTR_VIEW_PRIVILEGES);

      if (StringUtils.isNotBlank(scope)) {
        attributeDefFinder.assignScope(scope).assignSplitScope(splitScope);
      }

      if (StringUtils.isNotBlank(attributeDefName)) {
        attributeDefFinder.addNameOfAttributeDef(attributeDefName.trim());
      }

      if (StringUtils.isNotBlank(parentStemName)) {
        Scope stemScope = null;
        if (StringUtils.isBlank(parentStemNameScope) || Strings.CS.equals("ALL_IN_SUBTREE", parentStemNameScope)) {
          stemScope = Scope.SUB;
        } else if (Strings.CS.equals("ONE_LEVEL", parentStemNameScope)) {
          stemScope = Scope.ONE;
        } else {
          return buildErrorResult("parentStemNameScope must be ONE_LEVEL or ALL_IN_SUBTREE.");
        }
        Stem parentStem = StemFinder.findByName(grouperSession, parentStemName.trim(), false);
        if (parentStem == null) {
          return buildErrorResult("Folder not found: " + parentStemName);
        }
        attributeDefFinder.assignParentStemId(parentStem.getUuid()).assignStemScope(stemScope);
      }

      if (pageSize > 0) {
        attributeDefFinder.assignQueryOptions(new QueryOptions().paging(pageSize, Math.max(pageNumber, 1), false));
      }

      Set<AttributeDef> attributeDefs = attributeDefFinder.findAttributes();

      if (GrouperUtil.length(attributeDefs) == 0) {
        return buildSuccessResult("No attribute definitions found.");
      }

      ArrayNode resultsArray = objectMapper.createArrayNode();
      for (AttributeDef attributeDef : attributeDefs) {
        ObjectNode attributeDefNode = attributeDefToJson(attributeDef);
        if (includeAttributeDefNames) {
          addAttributeDefNames(attributeDefNode, attributeDef);
        }
        resultsArray.add(attributeDefNode);
      }
      String resultText = objectMapper.writerWithDefaultPrettyPrinter()
          .writeValueAsString(resultsArray);
      return buildSuccessResult(resultText);

    } catch (Exception e) {
      LOG.error("Error finding attribute definitions", e);
      return buildErrorResult("Error finding attribute definitions: " + e.getMessage()
          + GrouperMcpErrorUtils.stackTraceIfAllowed(authUser, e));
    }
  }

  /**
   * list the attribute def names of a definition the caller can see, up to a limit
   * @param attributeDefNode the json of the definition to add them to
   * @param attributeDef the definition
   */
  private static void addAttributeDefNames(ObjectNode attributeDefNode, AttributeDef attributeDef) {

    // one more than the limit, to know whether there are more
    Set<AttributeDefName> attributeDefNames = new AttributeDefNameFinder()
        .assignAttributeDefId(attributeDef.getId())
        .assignQueryOptions(new QueryOptions().paging(MAX_ATTRIBUTE_DEF_NAMES_PER_DEF + 1, 1, false))
        .findAttributeNames();

    ArrayNode namesArray = objectMapper.createArrayNode();
    int count = 0;
    for (AttributeDefName attributeDefName : GrouperUtil.nonNull(attributeDefNames)) {
      if (count >= MAX_ATTRIBUTE_DEF_NAMES_PER_DEF) {
        attributeDefNode.put("attributeDefNamesTruncated", true);
        break;
      }
      ObjectNode nameNode = objectMapper.createObjectNode();
      nameNode.put("name", attributeDefName.getName());
      nameNode.put("displayName", attributeDefName.getDisplayName());
      if (StringUtils.isNotBlank(attributeDefName.getDescription())) {
        nameNode.put("description", attributeDefName.getDescription());
      }
      nameNode.put("uuid", attributeDefName.getId());
      namesArray.add(nameNode);
      count++;
    }
    attributeDefNode.set("attributeDefNames", namesArray);
  }

  /**
   * the json for an attribute definition and its settings, also returned by attribute_def_save
   * @param attributeDef the attribute definition
   * @return the json
   */
  static ObjectNode attributeDefToJson(AttributeDef attributeDef) {
    ObjectNode resultNode = objectMapper.createObjectNode();
    resultNode.put("name", attributeDef.getName());
    resultNode.put("uuid", attributeDef.getId());
    if (StringUtils.isNotBlank(attributeDef.getDescription())) {
      resultNode.put("description", attributeDef.getDescription());
    }
    resultNode.put("attributeDefType", attributeDef.getAttributeDefType() == null
        ? null : attributeDef.getAttributeDefType().name());
    resultNode.put("valueType", attributeDef.getValueType() == null
        ? null : attributeDef.getValueType().name());
    resultNode.put("multiValued", attributeDef.isMultiValued());
    resultNode.put("multiAssignable", attributeDef.isMultiAssignable());
    resultNode.put("attributeDefPublic", attributeDef.isAttributeDefPublic());
    ArrayNode assignToArray = objectMapper.createArrayNode();
    for (String assignTo : assignToList(attributeDef)) {
      assignToArray.add(assignTo);
    }
    resultNode.set("assignTo", assignToArray);
    return resultNode;
  }

  /**
   * what an attribute definition can be assigned to
   * @param attributeDef the attribute definition
   * @return values from {@link #ASSIGN_TO_VALUES}, in that order
   */
  static List<String> assignToList(AttributeDef attributeDef) {
    List<String> result = new ArrayList<String>();
    if (attributeDef.isAssignToGroup()) {
      result.add("group");
    }
    if (attributeDef.isAssignToGroupAssn()) {
      result.add("group_asgn");
    }
    if (attributeDef.isAssignToStem()) {
      result.add("stem");
    }
    if (attributeDef.isAssignToStemAssn()) {
      result.add("stem_asgn");
    }
    if (attributeDef.isAssignToMember()) {
      result.add("member");
    }
    if (attributeDef.isAssignToMemberAssn()) {
      result.add("member_asgn");
    }
    if (attributeDef.isAssignToImmMembership()) {
      result.add("imm_mem");
    }
    if (attributeDef.isAssignToImmMembershipAssn()) {
      result.add("imm_mem_asgn");
    }
    if (attributeDef.isAssignToEffMembership()) {
      result.add("any_mem");
    }
    if (attributeDef.isAssignToEffMembershipAssn()) {
      result.add("any_mem_asgn");
    }
    if (attributeDef.isAssignToAttributeDef()) {
      result.add("attr_def");
    }
    if (attributeDef.isAssignToAttributeDefAssn()) {
      result.add("attr_def_asgn");
    }
    return result;
  }

  /**
   * build a successful MCP tool result
   * @param text the result text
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
   * @param errorMessage the error message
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
