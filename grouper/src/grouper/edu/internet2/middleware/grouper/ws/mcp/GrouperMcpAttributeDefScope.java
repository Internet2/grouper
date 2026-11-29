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

import java.util.Set;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.apache.commons.logging.Log;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.StemFinder;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.attr.AttributeDefName;
import edu.internet2.middleware.grouper.attr.AttributeDefScope;
import edu.internet2.middleware.grouper.attr.AttributeDefScopeType;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefFinder;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefNameFinder;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.subject.Source;
import edu.internet2.middleware.subject.provider.SourceManager;

/**
 * MCP tool handler for the assignment scopes of an attribute definition (GRP-7607).
 *
 * <p>A scope limits where the attribute definition's attributes can be assigned.  With no scopes
 * they can be assigned anywhere the definition's assignTo settings allow; with scopes, an
 * assignment is allowed if any one of them matches.</p>
 *
 * <p>Scopes are given by name, in the kinds below, and stored as Grouper's scope types:</p>
 * <ul>
 *   <li><b>inFolder</b> - directly in a folder (inStem, by the folder's id)</li>
 *   <li><b>folderSubtree</b> - anywhere under a folder (nameLike 'folder:%')</li>
 *   <li><b>nameEquals</b> - an object with exactly this name (nameEquals)</li>
 *   <li><b>sourceId</b> - members from this subject source (sourceId)</li>
 *   <li><b>requiresAttribute</b> - only where another attribute is assigned
 *       (attributeDefNameIdAssigned), optionally with one of its actions</li>
 * </ul>
 * <p>Other scopes, e.g. idEquals, are shown by get and can be removed by scopeId, but not added
 * here.</p>
 *
 * <p>Security: see GrouperMcpAttributeDefConfigSupport.  A folder or attribute name in a scope is
 * looked up as the caller, so one the caller cannot see is not found.  requiresAttribute also needs
 * ATTR_ADMIN on the other attribute's definition, which the core API checks.</p>
 */
public class GrouperMcpAttributeDefScope {

  /** logger */
  private static final Log LOG = GrouperUtil.getLog(GrouperMcpAttributeDefScope.class);

  /** the scope kinds this tool adds and removes by name */
  static final String SCOPE_TYPES = "inFolder, folderSubtree, nameEquals, sourceId, requiresAttribute";

  /**
   * Return the MCP tool definition for attribute_def_scope.
   * @return the tool definition as a Jackson ObjectNode conforming to the MCP tool schema
   */
  public static ObjectNode toolDefinition() {
    ObjectNode tool = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    tool.put("name", "attribute_def_scope");
    tool.put("description",
        "View and manage the assignment scopes of a Grouper attribute definition. A scope limits "
        + "where its attributes can be assigned; with several, an assignment is allowed if any one "
        + "matches; with none, anywhere its assignTo settings allow. "
        + "Actions: get (list the scopes), addScope, removeScope (by scopeType and value, or by "
        + "scopeId from get). Scope types: inFolder (directly in a folder), folderSubtree (anywhere "
        + "under a folder), nameEquals (an object with exactly this name), sourceId (members from a "
        + "subject source), requiresAttribute (only where another attribute is assigned). "
        + "Changing scopes needs ATTR_ADMIN on the attribute definition.");

    ObjectNode inputSchema = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    inputSchema.put("type", "object");

    ObjectNode properties = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();

    ObjectNode actionProp = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    actionProp.put("type", "string");
    ArrayNode actionEnum = GrouperMcpAttributeDefConfigSupport.objectMapper.createArrayNode();
    actionEnum.add("get");
    actionEnum.add("addScope");
    actionEnum.add("removeScope");
    actionProp.set("enum", actionEnum);
    actionProp.put("description", "The operation to perform.");
    properties.set("action", actionProp);

    ObjectNode attributeDefNameProp = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    attributeDefNameProp.put("type", "string");
    attributeDefNameProp.put("description",
        "The fully qualified attribute definition name (e.g., 'app:myApp:attributes:myAttributeDef').");
    properties.set("attributeDefName", attributeDefNameProp);

    ObjectNode scopeTypeProp = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    scopeTypeProp.put("type", "string");
    ArrayNode scopeTypeEnum = GrouperMcpAttributeDefConfigSupport.objectMapper.createArrayNode();
    for (String scopeType : GrouperUtil.splitTrim(SCOPE_TYPES, ",")) {
      scopeTypeEnum.add(scopeType);
    }
    scopeTypeProp.set("enum", scopeTypeEnum);
    scopeTypeProp.put("description", "For addScope and removeScope: the kind of scope.");
    properties.set("scopeType", scopeTypeProp);

    ObjectNode valueProp = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    valueProp.put("type", "string");
    valueProp.put("description",
        "For addScope and removeScope: the folder name (inFolder, folderSubtree), the object name "
        + "(nameEquals), the subject source id (sourceId), or the attribute def name "
        + "(requiresAttribute).");
    properties.set("value", valueProp);

    ObjectNode requiredActionProp = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    requiredActionProp.put("type", "string");
    requiredActionProp.put("description",
        "For requiresAttribute: optionally, the action the other attribute must be assigned with.");
    properties.set("requiredAction", requiredActionProp);

    ObjectNode scopeIdProp = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    scopeIdProp.put("type", "string");
    scopeIdProp.put("description",
        "For removeScope: the id of the scope from get, instead of scopeType and value. Use it for "
        + "scopes of other types, or one whose folder no longer exists.");
    properties.set("scopeId", scopeIdProp);

    inputSchema.set("properties", properties);

    ArrayNode required = GrouperMcpAttributeDefConfigSupport.objectMapper.createArrayNode();
    required.add("action");
    required.add("attributeDefName");
    inputSchema.set("required", required);

    tool.set("inputSchema", inputSchema);

    return tool;
  }

  /**
   * Execute the attribute_def_scope tool.
   * @param arguments the tool arguments from the MCP request (JSON object)
   * @param authUser the authenticated user
   * @return the MCP tool result
   */
  public static ObjectNode execute(JsonNode arguments, GrouperMcpAuthUser authUser) {

    String action = GrouperUtil.jsonJacksonGetString(arguments, "action");
    String attributeDefName = StringUtils.trimToNull(GrouperUtil.jsonJacksonGetString(arguments, "attributeDefName"));

    if (StringUtils.isBlank(action)) {
      return GrouperMcpAttributeDefConfigSupport.errorResult("action is required.");
    }
    if (attributeDefName == null) {
      return GrouperMcpAttributeDefConfigSupport.errorResult("attributeDefName is required.");
    }
    if (!GrouperUtil.toSet("get", "addScope", "removeScope").contains(action)) {
      return GrouperMcpAttributeDefConfigSupport.errorResult("Unknown action: " + action
          + ". Valid actions: get, addScope, removeScope.");
    }

    try {

      AttributeDef attributeDefAsRoot = GrouperMcpAttributeDefSave.findAttributeDefByNameAsRoot(attributeDefName);
      if (attributeDefAsRoot == null) {
        return GrouperMcpAttributeDefConfigSupport.errorResult("Attribute definition not found: " + attributeDefName);
      }

      if (Strings.CS.equals("get", action)) {
        String error = GrouperMcpAttributeDefConfigSupport.readError(attributeDefAsRoot);
        if (error != null) {
          return GrouperMcpAttributeDefConfigSupport.errorResult(error);
        }
        return GrouperMcpAttributeDefConfigSupport.successJson(scopesJson(attributeDefAsRoot));
      }

      String error = GrouperMcpAttributeDefConfigSupport.writeError(authUser, attributeDefAsRoot,
          "changing the scopes of an attribute definition");
      if (error != null) {
        return GrouperMcpAttributeDefConfigSupport.errorResult(error);
      }

      // as the caller, by the id that was checked
      AttributeDef attributeDef = AttributeDefFinder.findById(attributeDefAsRoot.getId(), false);
      if (attributeDef == null) {
        return GrouperMcpAttributeDefConfigSupport.errorResult(GrouperMcpResolvedTargetGate.GENERIC_DENIED_MESSAGE);
      }

      if (Strings.CS.equals("removeScope", action)) {
        String scopeId = StringUtils.trimToNull(GrouperUtil.jsonJacksonGetString(arguments, "scopeId"));
        if (scopeId != null) {
          return executeRemoveById(attributeDef, scopeId);
        }
      }

      ScopeSpec scopeSpec = new ScopeSpec();
      error = scopeSpec.resolve(arguments);
      if (error != null) {
        return GrouperMcpAttributeDefConfigSupport.errorResult(error);
      }

      if (Strings.CS.equals("addScope", action)) {
        boolean existed = attributeDef.getAttributeDefScopeDelegate().retrieveAttributeDefScope(
            scopeSpec.type, scopeSpec.scopeString, scopeSpec.scopeString2) != null;
        if (!existed) {
          if (scopeSpec.requiredAttributeDefName != null) {
            // checks ATTR_ADMIN on the other attribute's definition too
            attributeDef.getAttributeDefScopeDelegate().assignTypeDependence(
                scopeSpec.requiredAttributeDefName, scopeSpec.scopeString2);
          } else {
            attributeDef.getAttributeDefScopeDelegate().assignScope(
                scopeSpec.type, scopeSpec.scopeString, scopeSpec.scopeString2);
          }
        }
        return changeResult(existed ? "NO_CHANGE" : "INSERT", attributeDef, 0);
      }

      // inFolder is stored with the folder name too, which can be out of date, so it is matched on
      // the folder id alone.  requiresAttribute without an action removes it for every action
      Set<AttributeDefScope> removed = scopeSpec.matchScopeString2
          ? attributeDef.getAttributeDefScopeDelegate().removeScope(scopeSpec.type, scopeSpec.scopeString, scopeSpec.scopeString2)
          : attributeDef.getAttributeDefScopeDelegate().removeScope(scopeSpec.type, scopeSpec.scopeString);
      return changeResult(GrouperUtil.length(removed) > 0 ? "DELETE" : "NO_CHANGE", attributeDef, GrouperUtil.length(removed));

    } catch (Exception e) {
      LOG.error("Error in attribute_def_scope action '" + action + "' for attribute def: " + attributeDefName, e);
      return GrouperMcpAttributeDefConfigSupport.errorResult("Error in attribute_def_scope action '"
          + action + "': " + e.getMessage() + GrouperMcpErrorUtils.stackTraceIfAllowed(authUser, e));
    }
  }

  /**
   * remove a scope by its id, of any type
   * @param attributeDef the attribute definition, as the caller
   * @param scopeId the scope id
   * @return the result
   * @throws Exception if the json cannot be written
   */
  private static ObjectNode executeRemoveById(AttributeDef attributeDef, String scopeId) throws Exception {
    for (AttributeDefScope attributeDefScope : attributeDef.getAttributeDefScopeDelegate().retrieveAttributeDefScopes()) {
      if (Strings.CS.equals(scopeId, attributeDefScope.getId())) {
        // checks ATTR_ADMIN.  removes this scope and any identical to it
        Set<AttributeDefScope> removed = attributeDef.getAttributeDefScopeDelegate().removeScope(
            attributeDefScope.getAttributeDefScopeType(), attributeDefScope.getScopeString(),
            attributeDefScope.getScopeString2());
        return changeResult("DELETE", attributeDef, GrouperUtil.length(removed));
      }
    }
    return changeResult("NO_CHANGE", attributeDef, 0);
  }

  /**
   * a scope given by name, resolved to how Grouper stores it
   */
  private static class ScopeSpec {

    /** the scope type */
    private AttributeDefScopeType type;

    /** the stored scope string */
    private String scopeString;

    /** the stored scope string 2 */
    private String scopeString2;

    /** whether a remove matches scope string 2 too */
    private boolean matchScopeString2;

    /** for requiresAttribute, the other attribute */
    private AttributeDefName requiredAttributeDefName;

    /**
     * @param arguments the tool arguments
     * @return error, or null if resolved
     */
    String resolve(JsonNode arguments) {

      String scopeType = StringUtils.trimToNull(GrouperUtil.jsonJacksonGetString(arguments, "scopeType"));
      String value = StringUtils.trimToNull(GrouperUtil.jsonJacksonGetString(arguments, "value"));
      String requiredAction = StringUtils.trimToNull(GrouperUtil.jsonJacksonGetString(arguments, "requiredAction"));

      if (scopeType == null || value == null) {
        return "scopeType and value are required (or scopeId for removeScope). Scope types: " + SCOPE_TYPES + ".";
      }

      switch (scopeType) {
        case "inFolder":
        case "folderSubtree": {
          Stem stem = StemFinder.findByName(GrouperSession.staticGrouperSession(), value, false);
          if (stem == null) {
            return "Folder not found: " + value;
          }
          if (Strings.CS.equals("inFolder", scopeType)) {
            this.type = AttributeDefScopeType.inStem;
            this.scopeString = stem.getUuid();
            this.scopeString2 = stem.getName();
          } else {
            this.type = AttributeDefScopeType.nameLike;
            this.scopeString = stem.getName() + ":%";
          }
          return null;
        }
        case "nameEquals":
          this.type = AttributeDefScopeType.nameEquals;
          this.scopeString = value;
          return null;
        case "sourceId": {
          Source source = null;
          try {
            source = SourceManager.getInstance().getSource(value);
          } catch (Exception e) {
            LOG.debug("No subject source: " + value, e);
          }
          if (source == null) {
            return "Subject source not found: " + value;
          }
          this.type = AttributeDefScopeType.sourceId;
          this.scopeString = source.getId();
          return null;
        }
        case "requiresAttribute": {
          AttributeDefName attributeDefName = AttributeDefNameFinder.findByName(value, false);
          if (attributeDefName == null) {
            return "Attribute def name not found: " + value;
          }
          this.type = AttributeDefScopeType.attributeDefNameIdAssigned;
          this.scopeString = attributeDefName.getId();
          this.scopeString2 = requiredAction;
          this.matchScopeString2 = requiredAction != null;
          this.requiredAttributeDefName = attributeDefName;
          return null;
        }
        default:
          return "Unknown scopeType: " + scopeType + ". Scope types: " + SCOPE_TYPES + ".";
      }
    }
  }

  /**
   * @param resultCode INSERT, DELETE or NO_CHANGE
   * @param attributeDef the attribute definition
   * @param removedCount how many scopes were removed
   * @return the result, with the scopes as they are now
   * @throws Exception if the json cannot be written
   */
  private static ObjectNode changeResult(String resultCode, AttributeDef attributeDef, int removedCount) throws Exception {
    ObjectNode resultNode = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    resultNode.put("resultCode", resultCode);
    resultNode.put("success", true);
    if (removedCount > 0) {
      resultNode.put("removedCount", removedCount);
    }
    resultNode.setAll(scopesJson(attributeDef));
    return GrouperMcpAttributeDefConfigSupport.successJson(resultNode);
  }

  /**
   * @param attributeDef the attribute definition
   * @return its scopes, in the kinds this tool uses where they fit
   */
  static ObjectNode scopesJson(AttributeDef attributeDef) {
    ObjectNode resultNode = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    resultNode.put("attributeDefName", attributeDef.getName());
    ArrayNode scopesArray = GrouperMcpAttributeDefConfigSupport.objectMapper.createArrayNode();
    for (AttributeDefScope attributeDefScope : GrouperUtil.nonNull(
        attributeDef.getAttributeDefScopeDelegate().retrieveAttributeDefScopes())) {
      scopesArray.add(scopeJson(attributeDefScope));
    }
    resultNode.set("scopes", scopesArray);
    resultNode.put("note", scopesArray.size() == 0
        ? "No scopes: its attributes can be assigned anywhere its assignTo settings allow."
        : "An assignment is allowed if any one of these scopes matches.");
    return resultNode;
  }

  /**
   * @param attributeDefScope a scope
   * @return its json
   */
  private static ObjectNode scopeJson(AttributeDefScope attributeDefScope) {
    ObjectNode scopeNode = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    scopeNode.put("scopeId", attributeDefScope.getId());
    AttributeDefScopeType type = attributeDefScope.getAttributeDefScopeType();
    String scopeString = attributeDefScope.getScopeString();
    String scopeString2 = attributeDefScope.getScopeString2();
    scopeNode.put("storedType", type == null ? null : type.name());

    if (type == AttributeDefScopeType.inStem) {
      scopeNode.put("scopeType", "inFolder");
      scopeNode.put("value", StringUtils.defaultIfBlank(scopeString2, scopeString));
    } else if (type == AttributeDefScopeType.nameLike && scopeString != null && scopeString.endsWith(":%")
        && scopeString.indexOf('%') == scopeString.length() - 1) {
      scopeNode.put("scopeType", "folderSubtree");
      scopeNode.put("value", scopeString.substring(0, scopeString.length() - 2));
    } else if (type == AttributeDefScopeType.nameEquals) {
      scopeNode.put("scopeType", "nameEquals");
      scopeNode.put("value", scopeString);
    } else if (type == AttributeDefScopeType.sourceId) {
      scopeNode.put("scopeType", "sourceId");
      scopeNode.put("value", scopeString);
    } else if (type == AttributeDefScopeType.attributeDefNameIdAssigned) {
      scopeNode.put("scopeType", "requiresAttribute");
      // by name only if the caller can see it
      AttributeDefName attributeDefName = AttributeDefNameFinder.findById(scopeString, false);
      scopeNode.put("value", attributeDefName == null ? scopeString : attributeDefName.getName());
      if (StringUtils.isNotBlank(scopeString2)) {
        scopeNode.put("requiredAction", scopeString2);
      }
    } else {
      scopeNode.put("scopeString", scopeString);
      if (StringUtils.isNotBlank(scopeString2)) {
        scopeNode.put("scopeString2", scopeString2);
      }
    }
    return scopeNode;
  }
}
