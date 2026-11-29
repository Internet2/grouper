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
import edu.internet2.middleware.grouper.attr.AttributeDefName;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefNameFinder;
import edu.internet2.middleware.grouper.util.GrouperUtil;

/**
 * MCP tool handler for deleting an attribute def name (GRP-7605).
 *
 * <p>Deleting an attribute def name also deletes its assignments, their values, and the
 * assignments on them.  So if it is assigned anywhere, nothing is deleted unless the caller passes
 * alsoDeleteAssignments, and the refusal says what would go, so the caller can check with the user
 * first.  The response says what went.</p>
 *
 * <p>Security: the caller needs ATTR_ADMIN on the attribute definition of the name, which the core
 * API checks too.  The folder of the name, the folder of its attribute definition, and the owner
 * of each assignment which would be deleted must not be protected from MCP and must be in the
 * OAuth readwrite scope (see GrouperMcpAttributeDeleteImpact).</p>
 */
public class GrouperMcpAttributeDefNameDelete {

  /** logger */
  private static final Log LOG = GrouperUtil.getLog(GrouperMcpAttributeDefNameDelete.class);

  /** json mapper */
  private static final ObjectMapper objectMapper = new ObjectMapper();

  /** the argument which allows deleting the assignments too */
  public static final String ALSO_DELETE_ARGUMENT = "alsoDeleteAssignments";

  /**
   * Return the MCP tool definition for attribute_def_name_delete.
   * @return the tool definition as a Jackson ObjectNode conforming to the MCP tool schema
   */
  public static ObjectNode toolDefinition() {
    ObjectNode tool = objectMapper.createObjectNode();
    tool.put("name", "attribute_def_name_delete");
    tool.put("description",
        "Permanently delete a Grouper attribute def name (the attribute that is assigned). This "
        + "also deletes every assignment of it with their values, and the attributes assigned on "
        + "those assignments. If it is assigned anywhere, nothing is deleted unless "
        + ALSO_DELETE_ARGUMENT + " is true, and the error says what would be deleted, so you can "
        + "check with the user first. Needs ATTR_ADMIN on its attribute definition. Names or "
        + "assignments in system folders, folders under the built-in objects folder, or folders "
        + "you may not change cannot be deleted.");

    ObjectNode inputSchema = objectMapper.createObjectNode();
    inputSchema.put("type", "object");

    ObjectNode properties = objectMapper.createObjectNode();

    ObjectNode attributeDefNameNameProp = objectMapper.createObjectNode();
    attributeDefNameNameProp.put("type", "string");
    attributeDefNameNameProp.put("description",
        "The fully qualified attribute def name to delete (e.g., 'app:myApp:attributes:myAttribute').");
    properties.set("attributeDefNameName", attributeDefNameNameProp);

    ObjectNode alsoDeleteProp = objectMapper.createObjectNode();
    alsoDeleteProp.put("type", "boolean");
    alsoDeleteProp.put("description",
        "Set to true to also delete its assignments and their values. Default is false, which "
        + "only deletes an attribute def name that is not assigned anywhere.");
    properties.set(ALSO_DELETE_ARGUMENT, alsoDeleteProp);

    inputSchema.set("properties", properties);

    ArrayNode required = objectMapper.createArrayNode();
    required.add("attributeDefNameName");
    inputSchema.set("required", required);

    tool.set("inputSchema", inputSchema);

    return tool;
  }

  /**
   * Execute the attribute_def_name_delete tool.
   *
   * <p>Flow:
   * 1. Find the attribute def name and its attribute definition as root, only to know what would
   *    change
   * 2. Check the folder of the name and of the attribute definition are not protected from MCP
   *    and are in the OAuth readwrite scope
   * 3. Check the caller is ATTR_ADMIN on the attribute definition, before saying anything about
   *    the assignments
   * 4. Work out what else would be deleted, and gate the owner of each assignment
   * 5. Refuse if something else would go and the caller did not allow it
   * 6. Delete it as the caller and say what went</p>
   *
   * @param arguments the tool arguments from the MCP request (JSON object)
   * @param authUser the authenticated user
   * @return the MCP tool result containing the operation result or an error message
   */
  public static ObjectNode execute(JsonNode arguments, GrouperMcpAuthUser authUser) {

    String attributeDefNameName = StringUtils.trimToNull(GrouperUtil.jsonJacksonGetString(arguments, "attributeDefNameName"));
    if (attributeDefNameName == null) {
      return buildErrorResult("attributeDefNameName is required.");
    }
    boolean alsoDelete = arguments.path(ALSO_DELETE_ARGUMENT).asBoolean(false);

    try {

      AttributeDefName attributeDefNameAsRoot = GrouperMcpAttributeDefNameSave.findAttributeDefNameByNameAsRoot(attributeDefNameName);
      if (attributeDefNameAsRoot == null) {
        return buildErrorResult("Attribute def name not found: " + attributeDefNameName);
      }
      AttributeDef attributeDefAsRoot = GrouperMcpAttributeDefNameSave.findAttributeDefByIdAsRoot(
          attributeDefNameAsRoot.getAttributeDefId());

      String error = GrouperMcpResolvedTargetGate.checkStemByName(authUser,
          GrouperUtil.parentStemNameFromName(attributeDefNameAsRoot.getName(), false)).getError();
      if (error == null) {
        error = GrouperMcpResolvedTargetGate.checkAttributeDef(authUser, attributeDefAsRoot);
      }
      if (error == null) {
        error = GrouperMcpAttributeDefDelete.attrAdminError(attributeDefAsRoot, "deleting an attribute def name");
      }
      if (error != null) {
        return buildErrorResult(error);
      }

      GrouperMcpAttributeDeleteImpact impact = GrouperMcpAttributeDeleteImpact.forAttributeDefName(attributeDefNameAsRoot);

      error = impact.gate(authUser, false);
      if (error != null) {
        return buildErrorResult(error);
      }

      if (!alsoDelete && !impact.isNothingElse(false)) {
        return buildErrorResult("Not deleted: deleting attribute def name " + attributeDefNameName
            + " would also delete " + impact.describe(false) + ". To delete those too, call "
            + "attribute_def_name_delete again with " + ALSO_DELETE_ARGUMENT + " true.");
      }

      // as the caller, by the id that was checked
      AttributeDefName attributeDefName = AttributeDefNameFinder.findById(attributeDefNameAsRoot.getId(), false);
      if (attributeDefName == null) {
        return buildErrorResult(GrouperMcpResolvedTargetGate.GENERIC_DENIED_MESSAGE);
      }

      // checks ATTR_ADMIN again, and removes the assignments
      attributeDefName.delete();

      ObjectNode resultNode = objectMapper.createObjectNode();
      resultNode.put("resultCode", "DELETE");
      resultNode.put("success", true);
      resultNode.put("name", attributeDefName.getName());
      resultNode.put("uuid", attributeDefName.getId());
      resultNode.put("attributeDefName", attributeDefAsRoot.getName());
      resultNode.put("alsoDeleted", impact.describe(false));
      resultNode.set("alsoDeletedCounts", impact.toJson(false));

      String resultText = objectMapper.writerWithDefaultPrettyPrinter()
          .writeValueAsString(resultNode);
      return buildSuccessResult(resultText);

    } catch (Exception e) {
      LOG.error("Error in attribute_def_name_delete for attribute def name: " + attributeDefNameName, e);
      return buildErrorResult("Error in attribute_def_name_delete: " + e.getMessage()
          + GrouperMcpErrorUtils.stackTraceIfAllowed(authUser, e));
    }
  }

  /**
   * what else a delete would remove, for the summary the UI shows before the call runs.  only for
   * a caller in a session who is ATTR_ADMIN on the attribute definition of the name, since it
   * tells how many assignments there are
   * @param attributeDefNameName the attribute def name from the arguments
   * @return the description, or null if there is nothing to say or it may not be said
   */
  public static String alsoDeletedForConfirmation(String attributeDefNameName) {
    if (GrouperSession.staticGrouperSession(false) == null || StringUtils.isBlank(attributeDefNameName)) {
      return null;
    }
    AttributeDefName attributeDefName = GrouperMcpAttributeDefNameSave.findAttributeDefNameByNameAsRoot(
        attributeDefNameName.trim());
    if (attributeDefName == null) {
      return null;
    }
    AttributeDef attributeDef = GrouperMcpAttributeDefNameSave.findAttributeDefByIdAsRoot(attributeDefName.getAttributeDefId());
    if (attributeDef == null || GrouperMcpAttributeDefDelete.attrAdminError(attributeDef, "") != null) {
      return null;
    }
    return GrouperMcpAttributeDeleteImpact.forAttributeDefName(attributeDefName).describe(false);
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
