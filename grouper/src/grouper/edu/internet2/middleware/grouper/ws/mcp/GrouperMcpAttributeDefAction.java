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

import java.util.Comparator;
import java.util.Set;
import java.util.TreeSet;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.apache.commons.logging.Log;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.attr.assign.AttributeAssignAction;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefFinder;
import edu.internet2.middleware.grouper.util.GrouperUtil;

/**
 * MCP tool handler for the actions of an attribute definition, and which actions imply which
 * (GRP-7607).
 *
 * <p>Every attribute definition has the action <code>assign</code>; a definition can have other
 * actions too (often a permission definition, e.g. read, write, admin).  One action can imply
 * another, e.g. admin implies read, so whoever has admin also has read.</p>
 *
 * <p>Removing an action also deletes, as root, every assignment which uses it.  So if any do,
 * nothing is removed unless the caller passes alsoDeleteAssignments, the refusal says what would
 * go, and the owner of each of those assignments must be one the caller may change through MCP
 * (see GrouperMcpAttributeDeleteImpact).</p>
 *
 * <p>Security: see GrouperMcpAttributeDefConfigSupport.  The core API does not check ATTR_ADMIN
 * when actions are made to imply each other, so this tool does, as the UI does.</p>
 */
public class GrouperMcpAttributeDefAction {

  /** logger */
  private static final Log LOG = GrouperUtil.getLog(GrouperMcpAttributeDefAction.class);

  /** the argument which allows deleting the assignments which use a removed action */
  public static final String ALSO_DELETE_ARGUMENT = "alsoDeleteAssignments";

  /** most characters in an action name, the size of the column */
  static final int MAX_ACTION_LENGTH = 40;

  /**
   * Return the MCP tool definition for attribute_def_action.
   * @return the tool definition as a Jackson ObjectNode conforming to the MCP tool schema
   */
  public static ObjectNode toolDefinition() {
    ObjectNode tool = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    tool.put("name", "attribute_def_action");
    tool.put("description",
        "View and manage the actions of a Grouper attribute definition, and which actions imply "
        + "which. Every attribute definition has the action 'assign'; others are used mostly by "
        + "permission definitions (e.g. read, write, admin). "
        + "Actions: get (list the actions and their implications), addAction, removeAction, "
        + "addImplication (actionName implies impliedActionName, e.g. admin implies read), "
        + "removeImplication. Changing anything needs ATTR_ADMIN on the attribute definition. "
        + "Removing an action deletes every assignment which uses it: if any do, nothing is removed "
        + "unless " + ALSO_DELETE_ARGUMENT + " is true, and the error says what would be deleted.");

    ObjectNode inputSchema = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    inputSchema.put("type", "object");

    ObjectNode properties = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();

    ObjectNode actionProp = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    actionProp.put("type", "string");
    ArrayNode actionEnum = GrouperMcpAttributeDefConfigSupport.objectMapper.createArrayNode();
    actionEnum.add("get");
    actionEnum.add("addAction");
    actionEnum.add("removeAction");
    actionEnum.add("addImplication");
    actionEnum.add("removeImplication");
    actionProp.set("enum", actionEnum);
    actionProp.put("description", "The operation to perform.");
    properties.set("action", actionProp);

    ObjectNode attributeDefNameProp = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    attributeDefNameProp.put("type", "string");
    attributeDefNameProp.put("description",
        "The fully qualified attribute definition name (e.g., 'app:myApp:permissions:myPermissionDef').");
    properties.set("attributeDefName", attributeDefNameProp);

    ObjectNode actionNameProp = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    actionNameProp.put("type", "string");
    actionNameProp.put("description",
        "The action to add or remove, or for addImplication and removeImplication the action which "
        + "implies the other one. At most " + MAX_ACTION_LENGTH + " characters.");
    properties.set("actionName", actionNameProp);

    ObjectNode impliedActionNameProp = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    impliedActionNameProp.put("type", "string");
    impliedActionNameProp.put("description",
        "For addImplication and removeImplication: the action which actionName implies.");
    properties.set("impliedActionName", impliedActionNameProp);

    ObjectNode alsoDeleteProp = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    alsoDeleteProp.put("type", "boolean");
    alsoDeleteProp.put("description",
        "For removeAction: set to true to also delete the assignments which use the action. "
        + "Default is false, which only removes an action nothing uses.");
    properties.set(ALSO_DELETE_ARGUMENT, alsoDeleteProp);

    inputSchema.set("properties", properties);

    ArrayNode required = GrouperMcpAttributeDefConfigSupport.objectMapper.createArrayNode();
    required.add("action");
    required.add("attributeDefName");
    inputSchema.set("required", required);

    tool.set("inputSchema", inputSchema);

    return tool;
  }

  /**
   * Execute the attribute_def_action tool.
   * @param arguments the tool arguments from the MCP request (JSON object)
   * @param authUser the authenticated user
   * @return the MCP tool result
   */
  public static ObjectNode execute(JsonNode arguments, GrouperMcpAuthUser authUser) {

    String action = GrouperUtil.jsonJacksonGetString(arguments, "action");
    String attributeDefName = StringUtils.trimToNull(GrouperUtil.jsonJacksonGetString(arguments, "attributeDefName"));
    String actionName = StringUtils.trimToNull(GrouperUtil.jsonJacksonGetString(arguments, "actionName"));
    String impliedActionName = StringUtils.trimToNull(GrouperUtil.jsonJacksonGetString(arguments, "impliedActionName"));

    if (StringUtils.isBlank(action)) {
      return GrouperMcpAttributeDefConfigSupport.errorResult("action is required.");
    }
    if (attributeDefName == null) {
      return GrouperMcpAttributeDefConfigSupport.errorResult("attributeDefName is required.");
    }
    if (!GrouperUtil.toSet("get", "addAction", "removeAction", "addImplication", "removeImplication").contains(action)) {
      return GrouperMcpAttributeDefConfigSupport.errorResult("Unknown action: " + action
          + ". Valid actions: get, addAction, removeAction, addImplication, removeImplication.");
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
        return GrouperMcpAttributeDefConfigSupport.successJson(actionsJson(attributeDefAsRoot));
      }

      String error = GrouperMcpAttributeDefConfigSupport.writeError(authUser, attributeDefAsRoot,
          "changing the actions of an attribute definition");
      if (error != null) {
        return GrouperMcpAttributeDefConfigSupport.errorResult(error);
      }

      if (actionName == null) {
        return GrouperMcpAttributeDefConfigSupport.errorResult("actionName is required for " + action + ".");
      }

      // as the caller, by the id that was checked
      AttributeDef attributeDef = AttributeDefFinder.findById(attributeDefAsRoot.getId(), false);
      if (attributeDef == null) {
        return GrouperMcpAttributeDefConfigSupport.errorResult(GrouperMcpResolvedTargetGate.GENERIC_DENIED_MESSAGE);
      }

      switch (action) {
        case "addAction":
          return executeAddAction(attributeDef, actionName);
        case "removeAction":
          return executeRemoveAction(authUser, attributeDef, actionName,
              arguments.path(ALSO_DELETE_ARGUMENT).asBoolean(false));
        default:
          return executeImplication(attributeDef, actionName, impliedActionName,
              Strings.CS.equals("addImplication", action));
      }

    } catch (Exception e) {
      LOG.error("Error in attribute_def_action action '" + action + "' for attribute def: " + attributeDefName, e);
      return GrouperMcpAttributeDefConfigSupport.errorResult("Error in attribute_def_action action '"
          + action + "': " + e.getMessage() + GrouperMcpErrorUtils.stackTraceIfAllowed(authUser, e));
    }
  }

  /**
   * @param attributeDef the attribute definition, as the caller
   * @param actionName the action to add
   * @return the result
   * @throws Exception if the json cannot be written
   */
  private static ObjectNode executeAddAction(AttributeDef attributeDef, String actionName) throws Exception {
    if (actionName.length() > MAX_ACTION_LENGTH || actionName.contains(",")) {
      return GrouperMcpAttributeDefConfigSupport.errorResult("actionName must be at most " + MAX_ACTION_LENGTH
          + " characters and cannot contain a comma.");
    }
    boolean existed = attributeDef.getAttributeDefActionDelegate().allowedActionStrings().contains(actionName);
    if (!existed) {
      attributeDef.getAttributeDefActionDelegate().addAction(actionName);
    }
    return changeResult(existed ? "NO_CHANGE" : "INSERT", attributeDef, null);
  }

  /**
   * @param authUser the caller
   * @param attributeDef the attribute definition, as the caller
   * @param actionName the action to remove
   * @param alsoDelete if the assignments which use it may be deleted too
   * @return the result
   * @throws Exception if the json cannot be written
   */
  private static ObjectNode executeRemoveAction(GrouperMcpAuthUser authUser, AttributeDef attributeDef,
      String actionName, boolean alsoDelete) throws Exception {

    AttributeAssignAction attributeAssignAction = attributeDef.getAttributeDefActionDelegate().findAction(actionName, false);
    if (attributeAssignAction == null) {
      return changeResult("NO_CHANGE", attributeDef, null);
    }

    GrouperMcpAttributeDeleteImpact impact = GrouperMcpAttributeDeleteImpact.forAttributeAssignAction(
        attributeAssignAction.getId());
    String error = impact.gate(authUser, false);
    if (error != null) {
      return GrouperMcpAttributeDefConfigSupport.errorResult(error);
    }
    if (!alsoDelete && !impact.isNothingElse(false)) {
      return GrouperMcpAttributeDefConfigSupport.errorResult("Not removed: removing action " + actionName
          + " from attribute definition " + attributeDef.getName() + " would also delete " + impact.describe(false)
          + ". To delete those too, call attribute_def_action again with " + ALSO_DELETE_ARGUMENT + " true.");
    }

    // checks ATTR_ADMIN again, and deletes the assignments which use it
    attributeDef.getAttributeDefActionDelegate().removeAction(actionName);
    return changeResult("DELETE", attributeDef, impact);
  }

  /**
   * add or remove an implication between two actions
   * @param attributeDef the attribute definition, as the caller
   * @param actionName the action which implies
   * @param impliedActionName the action which is implied
   * @param add true to add, false to remove
   * @return the result
   * @throws Exception if the json cannot be written
   */
  private static ObjectNode executeImplication(AttributeDef attributeDef, String actionName,
      String impliedActionName, boolean add) throws Exception {

    if (impliedActionName == null) {
      return GrouperMcpAttributeDefConfigSupport.errorResult("impliedActionName is required.");
    }
    if (Strings.CS.equals(actionName, impliedActionName)) {
      return GrouperMcpAttributeDefConfigSupport.errorResult("An action cannot imply itself.");
    }
    AttributeAssignAction ifHas = attributeDef.getAttributeDefActionDelegate().findAction(actionName, false);
    AttributeAssignAction thenHas = attributeDef.getAttributeDefActionDelegate().findAction(impliedActionName, false);
    if (ifHas == null || thenHas == null) {
      return GrouperMcpAttributeDefConfigSupport.errorResult("Both actions must be actions of attribute definition "
          + attributeDef.getName() + ". Its actions: "
          + StringUtils.join(new TreeSet<String>(attributeDef.getAttributeDefActionDelegate().allowedActionStrings()), ", ") + ".");
    }

    boolean changed = add ? ifHas.getAttributeAssignActionSetDelegate().addToAttributeAssignActionSet(thenHas)
        : ifHas.getAttributeAssignActionSetDelegate().removeFromAttributeAssignActionSet(thenHas);
    return changeResult(changed ? (add ? "INSERT" : "DELETE") : "NO_CHANGE", attributeDef, null);
  }

  /**
   * @param resultCode INSERT, DELETE or NO_CHANGE
   * @param attributeDef the attribute definition, as the caller
   * @param impact what went with a removed action, or null
   * @return the result, with the actions as they are now
   * @throws Exception if the json cannot be written
   */
  private static ObjectNode changeResult(String resultCode, AttributeDef attributeDef,
      GrouperMcpAttributeDeleteImpact impact) throws Exception {
    ObjectNode resultNode = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    resultNode.put("resultCode", resultCode);
    resultNode.put("success", true);
    if (impact != null) {
      resultNode.put("alsoDeleted", impact.describe(false));
      resultNode.set("alsoDeletedCounts", impact.toJson(false));
    }
    // read again, so the result shows what is there now
    AttributeDef current = GrouperMcpAttributeDefSave.findAttributeDefByNameAsRoot(attributeDef.getName());
    resultNode.setAll(actionsJson(current));
    return GrouperMcpAttributeDefConfigSupport.successJson(resultNode);
  }

  /**
   * @param attributeDef the attribute definition
   * @return its actions and their implications
   */
  static ObjectNode actionsJson(AttributeDef attributeDef) {
    ObjectNode resultNode = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    resultNode.put("attributeDefName", attributeDef.getName());
    ArrayNode actionsArray = GrouperMcpAttributeDefConfigSupport.objectMapper.createArrayNode();
    Set<AttributeAssignAction> actions = new TreeSet<AttributeAssignAction>(new Comparator<AttributeAssignAction>() {
      public int compare(AttributeAssignAction first, AttributeAssignAction second) {
        return first.getName().compareTo(second.getName());
      }
    });
    actions.addAll(GrouperUtil.nonNull(attributeDef.getAttributeDefActionDelegate().allowedActions()));
    for (AttributeAssignAction attributeAssignAction : actions) {
      ObjectNode actionNode = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
      actionNode.put("name", attributeAssignAction.getName());
      Set<String> impliesImmediate = attributeAssignAction.getAttributeAssignActionSetDelegate()
          .getAttributeAssignActionNamesImpliedByThisImmediate();
      Set<String> implies = new TreeSet<String>(GrouperUtil.nonNull(attributeAssignAction
          .getAttributeAssignActionSetDelegate().getAttributeAssignActionNamesImpliedByThis()));
      implies.remove(attributeAssignAction.getName());
      actionNode.set("impliesImmediate", GrouperMcpAttributeDefConfigSupport.sortedArray(impliesImmediate));
      actionNode.set("implies", GrouperMcpAttributeDefConfigSupport.sortedArray(implies));
      actionNode.set("impliedByImmediate", GrouperMcpAttributeDefConfigSupport.sortedArray(
          attributeAssignAction.getAttributeAssignActionSetDelegate().getAttributeAssignActionNamesThatImplyThisImmediate()));
      actionsArray.add(actionNode);
    }
    resultNode.set("actions", actionsArray);
    return resultNode;
  }
}
