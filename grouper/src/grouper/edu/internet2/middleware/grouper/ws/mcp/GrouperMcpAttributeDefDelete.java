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

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefFinder;
import edu.internet2.middleware.grouper.privs.PrivilegeHelper;
import edu.internet2.middleware.grouper.util.GrouperUtil;

/**
 * MCP tool handler for deleting an attribute definition (GRP-7605).
 *
 * <p>Deleting an attribute definition also deletes its attribute def names, their assignments and
 * values, and the assignments on it.  So if anything would go with it, nothing is deleted unless
 * the caller passes alsoDeleteNamesAndAssignments, and the refusal says what would go, so the
 * caller can check with the user first.  The response says what went.</p>
 *
 * <p>Security: the caller needs ATTR_ADMIN on the attribute definition, which the core API checks
 * too.  The folder of the attribute definition, the folder of each of its names, and the owner of
 * each assignment which would be deleted must not be protected from MCP and must be in the OAuth
 * readwrite scope (see GrouperMcpAttributeDeleteImpact).</p>
 */
public class GrouperMcpAttributeDefDelete {

  /** logger */
  private static final Log LOG = GrouperUtil.getLog(GrouperMcpAttributeDefDelete.class);

  /** json mapper */
  private static final ObjectMapper objectMapper = new ObjectMapper();

  /** the argument which allows deleting the names and assignments too */
  public static final String ALSO_DELETE_ARGUMENT = "alsoDeleteNamesAndAssignments";

  /**
   * Return the MCP tool definition for attribute_def_delete.
   * @return the tool definition as a Jackson ObjectNode conforming to the MCP tool schema
   */
  public static ObjectNode toolDefinition() {
    ObjectNode tool = objectMapper.createObjectNode();
    tool.put("name", "attribute_def_delete");
    tool.put("description",
        "Permanently delete a Grouper attribute definition. This also deletes its attribute def "
        + "names, every assignment of those names with their values, and the attributes assigned "
        + "on the definition. If any of that exists, nothing is deleted unless "
        + ALSO_DELETE_ARGUMENT + " is true, and the error says what would be deleted, so you can "
        + "check with the user first. Needs ATTR_ADMIN on the attribute definition. Attribute "
        + "definitions, names or assignments in system folders, folders under the built-in objects "
        + "folder, or folders you may not change cannot be deleted.");

    ObjectNode inputSchema = objectMapper.createObjectNode();
    inputSchema.put("type", "object");

    ObjectNode properties = objectMapper.createObjectNode();

    ObjectNode attributeDefNameProp = objectMapper.createObjectNode();
    attributeDefNameProp.put("type", "string");
    attributeDefNameProp.put("description",
        "The fully qualified attribute definition name to delete (e.g., 'app:myApp:attributes:myAttributeDef').");
    properties.set("attributeDefName", attributeDefNameProp);

    ObjectNode alsoDeleteProp = objectMapper.createObjectNode();
    alsoDeleteProp.put("type", "boolean");
    alsoDeleteProp.put("description",
        "Set to true to also delete its attribute def names, their assignments and values, and the "
        + "attributes assigned on it. Default is false, which only deletes an attribute definition "
        + "nothing else depends on.");
    properties.set(ALSO_DELETE_ARGUMENT, alsoDeleteProp);

    inputSchema.set("properties", properties);

    ArrayNode required = objectMapper.createArrayNode();
    required.add("attributeDefName");
    inputSchema.set("required", required);

    tool.set("inputSchema", inputSchema);

    return tool;
  }

  /**
   * Execute the attribute_def_delete tool.
   *
   * <p>Flow:
   * 1. Find the attribute definition as root, only to know what would change
   * 2. Check its folder is not protected from MCP and is in the OAuth readwrite scope
   * 3. Check the caller is ATTR_ADMIN on it, before saying anything about what depends on it
   * 4. Work out what else would be deleted, and gate each of those objects
   * 5. Refuse if something else would go and the caller did not allow it
   * 6. Delete it as the caller and say what went</p>
   *
   * @param arguments the tool arguments from the MCP request (JSON object)
   * @param authUser the authenticated user
   * @return the MCP tool result containing the operation result or an error message
   */
  public static ObjectNode execute(JsonNode arguments, GrouperMcpAuthUser authUser) {

    String attributeDefName = StringUtils.trimToNull(GrouperUtil.jsonJacksonGetString(arguments, "attributeDefName"));
    if (attributeDefName == null) {
      return buildErrorResult("attributeDefName is required.");
    }
    boolean alsoDelete = arguments.path(ALSO_DELETE_ARGUMENT).asBoolean(false);

    try {

      AttributeDef attributeDefAsRoot = GrouperMcpAttributeDefSave.findAttributeDefByNameAsRoot(attributeDefName);
      if (attributeDefAsRoot == null) {
        return buildErrorResult("Attribute definition not found: " + attributeDefName);
      }

      String error = GrouperMcpResolvedTargetGate.checkAttributeDef(authUser, attributeDefAsRoot);
      if (error == null) {
        error = attrAdminError(attributeDefAsRoot, "deleting an attribute definition");
      }
      if (error != null) {
        return buildErrorResult(error);
      }

      GrouperMcpAttributeDeleteImpact impact = GrouperMcpAttributeDeleteImpact.forAttributeDef(attributeDefAsRoot);

      error = impact.gate(authUser, true);
      if (error != null) {
        return buildErrorResult(error);
      }

      if (!alsoDelete && !impact.isNothingElse(true)) {
        return buildErrorResult("Not deleted: deleting attribute definition " + attributeDefName
            + " would also delete " + impact.describe(true) + ". To delete all of that too, call "
            + "attribute_def_delete again with " + ALSO_DELETE_ARGUMENT + " true.");
      }

      // as the caller, by the id that was checked
      AttributeDef attributeDef = AttributeDefFinder.findById(attributeDefAsRoot.getId(), false);
      if (attributeDef == null) {
        return buildErrorResult(GrouperMcpResolvedTargetGate.GENERIC_DENIED_MESSAGE);
      }

      // checks ATTR_ADMIN again, and removes the names and assignments
      attributeDef.delete();

      ObjectNode resultNode = objectMapper.createObjectNode();
      resultNode.put("resultCode", "DELETE");
      resultNode.put("success", true);
      resultNode.put("name", attributeDef.getName());
      resultNode.put("uuid", attributeDef.getId());
      resultNode.put("alsoDeleted", impact.describe(true));
      resultNode.set("alsoDeletedCounts", impact.toJson(true));

      String resultText = objectMapper.writerWithDefaultPrettyPrinter()
          .writeValueAsString(resultNode);
      return buildSuccessResult(resultText);

    } catch (Exception e) {
      LOG.error("Error in attribute_def_delete for attribute def: " + attributeDefName, e);
      return buildErrorResult("Error in attribute_def_delete: " + e.getMessage()
          + GrouperMcpErrorUtils.stackTraceIfAllowed(authUser, e));
    }
  }

  /**
   * what else a delete would remove, for the summary the UI shows before the call runs.  only for
   * a caller in a session who is ATTR_ADMIN on the attribute definition, since it tells how many
   * assignments there are
   * @param attributeDefName the attribute definition name from the arguments
   * @return the description, or null if there is nothing to say or it may not be said
   */
  public static String alsoDeletedForConfirmation(String attributeDefName) {
    if (GrouperSession.staticGrouperSession(false) == null || StringUtils.isBlank(attributeDefName)) {
      return null;
    }
    AttributeDef attributeDef = GrouperMcpAttributeDefSave.findAttributeDefByNameAsRoot(attributeDefName.trim());
    if (attributeDef == null || attrAdminError(attributeDef, "") != null) {
      return null;
    }
    return GrouperMcpAttributeDeleteImpact.forAttributeDef(attributeDef).describe(true);
  }

  /**
   * whether the caller may delete things of this attribute definition.  a caller who cannot see it
   * gets the generic denial, so it does not confirm it exists
   * @param attributeDef the attribute definition
   * @param what what is being done, for the message
   * @return error, or null if the caller is ATTR_ADMIN
   */
  static String attrAdminError(AttributeDef attributeDef, String what) {
    GrouperSession grouperSession = GrouperSession.staticGrouperSession();
    if (PrivilegeHelper.canAttrAdmin(grouperSession, attributeDef, grouperSession.getSubject())) {
      return null;
    }
    if (!PrivilegeHelper.canAttrView(grouperSession, attributeDef, grouperSession.getSubject())) {
      return GrouperMcpResolvedTargetGate.GENERIC_DENIED_MESSAGE;
    }
    return "Access denied: " + what + " needs ATTR_ADMIN on attribute definition " + attributeDef.getName() + ".";
  }

  /**
   * Build a successful MCP tool result with the standard content array format.
   * @param text the result text (typically JSON) to return to the MCP client
   * @return ObjectNode with isError=false and a content array containing the text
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
   * Build an error MCP tool result with the standard content array format.
   * @param errorMessage the error message to return to the MCP client
   * @return ObjectNode with isError=true and a content array containing the error message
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
