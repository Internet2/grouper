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
import edu.internet2.middleware.grouper.attr.AttributeDefNameSave;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefFinder;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefNameFinder;
import edu.internet2.middleware.grouper.exception.GrouperSessionException;
import edu.internet2.middleware.grouper.misc.GrouperSessionHandler;
import edu.internet2.middleware.grouper.misc.SaveMode;
import edu.internet2.middleware.grouper.misc.SaveResultType;
import edu.internet2.middleware.grouper.util.GrouperUtil;

/**
 * MCP tool handler for creating and updating an attribute def name (GRP-7604).
 *
 * <p>Like folder_save, this tool is action based and calls AttributeDefNameSave directly, so an
 * update only changes the fields that are passed in.</p>
 *
 * <p>Supported actions:</p>
 * <ul>
 *   <li><b>createAttributeDefName</b> - create a new attribute def name under an attribute
 *       definition (fails if it exists)</li>
 *   <li><b>createOrUpdateAttributeDefName</b> - create one, or update the display name and
 *       description of an existing one</li>
 *   <li><b>updateAttributeDefNamePart</b> - update the display name and/or description of an
 *       existing one</li>
 * </ul>
 *
 * <p>Renaming, moving, deleting, and moving a name to another attribute definition are not
 * supported here.</p>
 *
 * <p>Security: AttributeDefNameSave runs as the calling user, so creating needs ATTR_ADMIN on the
 * attribute definition and CREATE on the folder of the name, and updating needs ATTR_ADMIN on the
 * attribute definition.  Both the folder of the name (and any parent folder the call would
 * create) and the folder of the attribute definition must not be protected from MCP and must be
 * in the OAuth readwrite scope.</p>
 *
 * @author mchyzer
 */
public class GrouperMcpAttributeDefNameSave {

  /** logger */
  private static final Log LOG = GrouperUtil.getLog(GrouperMcpAttributeDefNameSave.class);

  /** json mapper */
  private static final ObjectMapper objectMapper = new ObjectMapper();

  /**
   * Return the MCP tool definition for attribute_def_name_save.
   * @return the tool definition as a Jackson ObjectNode conforming to the MCP tool schema
   */
  public static ObjectNode toolDefinition() {
    ObjectNode tool = objectMapper.createObjectNode();
    tool.put("name", "attribute_def_name_save");
    tool.put("description",
        "Create or update a Grouper attribute def name (the attribute that is assigned) under an "
        + "attribute definition. "
        + "Use the 'action' parameter to specify which operation to perform. "
        + "Actions: createAttributeDefName, createOrUpdateAttributeDefName, updateAttributeDefNamePart. "
        + "Creating needs ATTR_ADMIN on the attribute definition and CREATE on the folder of the "
        + "name; updating needs ATTR_ADMIN on the attribute definition. Only the fields passed in "
        + "are changed. Find or create the attribute definition with attribute_def_find and "
        + "attribute_def_save. Renaming, moving or deleting is not supported. "
        + "System folders and folders under the built-in objects folder cannot be changed.");

    ObjectNode inputSchema = objectMapper.createObjectNode();
    inputSchema.put("type", "object");

    ObjectNode properties = objectMapper.createObjectNode();

    ObjectNode actionProp = objectMapper.createObjectNode();
    actionProp.put("type", "string");
    ArrayNode actionEnum = objectMapper.createArrayNode();
    actionEnum.add("createAttributeDefName");
    actionEnum.add("createOrUpdateAttributeDefName");
    actionEnum.add("updateAttributeDefNamePart");
    actionProp.set("enum", actionEnum);
    actionProp.put("description",
        "The operation to perform. "
        + "createAttributeDefName = create a new attribute def name (fails if it exists). "
        + "createOrUpdateAttributeDefName = create it, or update the display name and description "
        + "of an existing one. "
        + "updateAttributeDefNamePart = update the display name and/or description of an existing one.");
    properties.set("action", actionProp);

    ObjectNode attributeDefNameNameProp = objectMapper.createObjectNode();
    attributeDefNameNameProp.put("type", "string");
    attributeDefNameNameProp.put("description",
        "The fully qualified attribute def name (e.g., 'app:myApp:attributes:myAttribute'). "
        + "The part before the last colon is its folder.");
    properties.set("attributeDefNameName", attributeDefNameNameProp);

    ObjectNode attributeDefNameProp = objectMapper.createObjectNode();
    attributeDefNameProp.put("type", "string");
    attributeDefNameProp.put("description",
        "The fully qualified name of the attribute definition the name belongs to (e.g., "
        + "'app:myApp:attributes:myAttributeDef'). Required when creating. When updating, if "
        + "given it must be the attribute definition the name already belongs to.");
    properties.set("attributeDefName", attributeDefNameProp);

    ObjectNode displayExtensionProp = objectMapper.createObjectNode();
    displayExtensionProp.put("type", "string");
    displayExtensionProp.put("description",
        "The friendly name of the attribute (the last part of its display name). "
        + "When creating, defaults to the last part of attributeDefNameName.");
    properties.set("displayExtension", displayExtensionProp);

    ObjectNode descriptionProp = objectMapper.createObjectNode();
    descriptionProp.put("type", "string");
    descriptionProp.put("description", "The description of the attribute def name. An empty string clears it.");
    properties.set("description", descriptionProp);

    ObjectNode createParentsProp = objectMapper.createObjectNode();
    createParentsProp.put("type", "boolean");
    createParentsProp.put("description",
        "When creating, also create any parent folders that do not exist yet. Default is false, "
        + "in which case the folder must already exist.");
    properties.set("createParentFoldersIfNotExist", createParentsProp);

    inputSchema.set("properties", properties);

    ArrayNode required = objectMapper.createArrayNode();
    required.add("action");
    required.add("attributeDefNameName");
    inputSchema.set("required", required);

    tool.set("inputSchema", inputSchema);

    return tool;
  }

  /**
   * Execute the attribute_def_name_save tool.
   *
   * <p>Flow:
   * 1. Parse and validate the arguments
   * 2. Find the attribute def name and its attribute definition as root, only to know what the
   *    call would change
   * 3. Check the folder of the name (and any parent folders that would be created) and the
   *    folder of the attribute definition are not protected from MCP and are in the OAuth
   *    readwrite scope
   * 4. Save it with AttributeDefNameSave as the calling user
   * 5. Return the result</p>
   *
   * @param arguments the tool arguments from the MCP request (JSON object)
   * @param authUser the authenticated user
   * @return the MCP tool result containing the operation result or an error message
   */
  public static ObjectNode execute(JsonNode arguments, GrouperMcpAuthUser authUser) {

    String action = GrouperUtil.jsonJacksonGetString(arguments, "action");
    String attributeDefNameName = GrouperUtil.jsonJacksonGetString(arguments, "attributeDefNameName");
    String attributeDefName = StringUtils.trimToNull(GrouperUtil.jsonJacksonGetString(arguments, "attributeDefName"));

    if (StringUtils.isBlank(action)) {
      return buildErrorResult("action is required.");
    }
    if (StringUtils.isBlank(attributeDefNameName)) {
      return buildErrorResult("attributeDefNameName is required.");
    }
    attributeDefNameName = attributeDefNameName.trim();

    if (!StringUtils.equals("createAttributeDefName", action)
        && !StringUtils.equals("createOrUpdateAttributeDefName", action)
        && !StringUtils.equals("updateAttributeDefNamePart", action)) {
      return buildErrorResult("Unknown action: " + action + ". Valid actions: createAttributeDefName, "
          + "createOrUpdateAttributeDefName, updateAttributeDefNamePart.");
    }

    String parentStemName = GrouperUtil.parentStemNameFromName(attributeDefNameName, false);
    if (!StringUtils.contains(attributeDefNameName, ":") || StringUtils.isBlank(parentStemName)
        || StringUtils.equals(parentStemName, ":")) {
      return buildErrorResult("attributeDefNameName must be in a folder, e.g. 'app:myApp:attributes:myAttribute'.");
    }

    boolean createParentFolders = arguments.path("createParentFoldersIfNotExist").asBoolean(false);

    try {

      // as root, only to find out what the call would change.  the save runs as the caller
      AttributeDefName existingAttributeDefName = findAttributeDefNameByNameAsRoot(attributeDefNameName);

      if (existingAttributeDefName != null) {

        AttributeDef existingAttributeDef = findAttributeDefByIdAsRoot(existingAttributeDefName.getAttributeDefId());

        // protected-resource rules and read-write scope on the folder of the name and of its
        // attribute definition, before anything else is said about it
        String error = GrouperMcpResolvedTargetGate.checkStemByName(authUser, parentStemName).getError();
        if (error == null) {
          error = GrouperMcpResolvedTargetGate.checkAttributeDef(authUser, existingAttributeDef);
        }
        if (error != null) {
          return buildErrorResult(error);
        }

        if (StringUtils.equals("createAttributeDefName", action)) {
          return buildErrorResult("Attribute def name already exists: " + attributeDefNameName
              + ". Use createOrUpdateAttributeDefName or updateAttributeDefNamePart to change it.");
        }

        if (attributeDefName != null && !StringUtils.equals(attributeDefName, existingAttributeDef.getName())) {
          return buildErrorResult("Attribute def name " + attributeDefNameName + " does not belong to "
              + "attribute definition " + attributeDefName + ", and cannot be moved to another attribute definition.");
        }

        return executeUpdate(action, arguments, attributeDefNameName, existingAttributeDef);
      }

      if (StringUtils.equals("updateAttributeDefNamePart", action)) {
        return buildErrorResult("Attribute def name not found: " + attributeDefNameName);
      }

      if (attributeDefName == null) {
        return buildErrorResult("attributeDefName (the attribute definition the name belongs to) is "
            + "required when creating an attribute def name.");
      }

      AttributeDef attributeDef = GrouperMcpAttributeDefSave.findAttributeDefByNameAsRoot(attributeDefName);
      if (attributeDef == null) {
        return buildErrorResult("Attribute definition not found: " + attributeDefName);
      }

      // the attribute definition, the folder of the name, and folders created as a side effect
      String error = GrouperMcpResolvedTargetGate.checkAttributeDef(authUser, attributeDef);
      if (error == null) {
        error = GrouperMcpResolvedTargetGate.checkStemByName(authUser, parentStemName).getError();
      }
      if (error != null) {
        return buildErrorResult(error);
      }
      if (createParentFolders) {
        for (String missingParentName : GrouperMcpFolderSave.missingParentFolderNames(attributeDefNameName)) {
          String missingParentError = GrouperMcpResolvedTargetGate.checkStemByName(authUser, missingParentName).getError();
          if (missingParentError != null) {
            return buildErrorResult("Cannot create parent folder '" + missingParentName + "': " + missingParentError);
          }
        }
      }

      return executeCreate(action, arguments, attributeDefNameName, attributeDef, createParentFolders);

    } catch (Exception e) {
      LOG.error("Error in attribute_def_name_save action '" + action + "' for attribute def name: " + attributeDefNameName, e);
      return buildErrorResult("Error in attribute_def_name_save action '" + action + "': " + e.getMessage()
          + GrouperMcpErrorUtils.stackTraceIfAllowed(authUser, e));
    }
  }

  /**
   * create a new attribute def name with AttributeDefNameSave in INSERT mode, which fails if it
   * exists, and checks ATTR_ADMIN on the attribute definition as the caller
   * @param action the action that was run
   * @param arguments the MCP request arguments
   * @param attributeDefNameName the name
   * @param attributeDef the attribute definition it belongs to
   * @param createParentFolders if missing parent folders should be created
   * @return the result
   * @throws Exception if the save fails
   */
  private static ObjectNode executeCreate(String action, JsonNode arguments, String attributeDefNameName,
      AttributeDef attributeDef, boolean createParentFolders) throws Exception {

    AttributeDefNameSave attributeDefNameSave = new AttributeDefNameSave(GrouperSession.staticGrouperSession(), attributeDef)
        .assignName(attributeDefNameName)
        .assignSaveMode(SaveMode.INSERT)
        .assignCreateParentStemsIfNotExist(createParentFolders);
    assignDisplayExtensionAndDescription(attributeDefNameSave, arguments);

    AttributeDefName attributeDefName = attributeDefNameSave.save();
    return buildAttributeDefNameResult(action, attributeDefNameSave.getSaveResultType(), attributeDefName, attributeDef);
  }

  /**
   * update the display name and/or description of an existing attribute def name, only changing
   * the fields passed in
   * @param action the action that was run
   * @param arguments the MCP request arguments
   * @param attributeDefNameName the name
   * @param attributeDef the attribute definition it belongs to
   * @return the result
   * @throws Exception if the save fails
   */
  private static ObjectNode executeUpdate(String action, JsonNode arguments, String attributeDefNameName,
      AttributeDef attributeDef) throws Exception {

    if (StringUtils.equals("updateAttributeDefNamePart", action)
        && !arguments.hasNonNull("displayExtension") && !arguments.hasNonNull("description")) {
      return buildErrorResult("updateAttributeDefNamePart needs displayExtension and/or description.");
    }

    AttributeDefNameSave attributeDefNameSave = new AttributeDefNameSave(GrouperSession.staticGrouperSession(), attributeDef)
        .assignAttributeDefNameNameToEdit(attributeDefNameName)
        .assignName(attributeDefNameName)
        .assignReplaceAllSettings(false)
        .assignSaveMode(SaveMode.UPDATE);
    assignDisplayExtensionAndDescription(attributeDefNameSave, arguments);

    AttributeDefName attributeDefName = attributeDefNameSave.save();
    return buildAttributeDefNameResult(action, attributeDefNameSave.getSaveResultType(), attributeDefName, attributeDef);
  }

  /**
   * assign the optional displayExtension and description from the arguments.  a description
   * that is passed in as an empty string clears it; one that is not passed in is left alone
   * @param attributeDefNameSave the save to assign to
   * @param arguments the MCP request arguments
   */
  private static void assignDisplayExtensionAndDescription(AttributeDefNameSave attributeDefNameSave, JsonNode arguments) {
    if (arguments.hasNonNull("displayExtension")
        && StringUtils.isNotBlank(arguments.get("displayExtension").asText())) {
      attributeDefNameSave.assignDisplayExtension(arguments.get("displayExtension").asText());
    }
    if (arguments.hasNonNull("description")) {
      attributeDefNameSave.assignDescription(arguments.get("description").asText());
    }
  }

  /**
   * find an attribute def name by name as root
   * @param name the name
   * @return the attribute def name or null
   */
  private static AttributeDefName findAttributeDefNameByNameAsRoot(final String name) {
    return (AttributeDefName) GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {

      @Override
      public Object callback(GrouperSession grouperSession) throws GrouperSessionException {
        return AttributeDefNameFinder.findByName(name, false);
      }
    });
  }

  /**
   * find an attribute definition by id as root
   * @param id the id
   * @return the attribute definition or null
   */
  private static AttributeDef findAttributeDefByIdAsRoot(final String id) {
    return (AttributeDef) GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {

      @Override
      public Object callback(GrouperSession grouperSession) throws GrouperSessionException {
        return AttributeDefFinder.findById(id, false);
      }
    });
  }

  /**
   * build the success result for a saved attribute def name
   * @param action the action that was run
   * @param saveResultType INSERT, UPDATE, or NO_CHANGE
   * @param attributeDefName the saved attribute def name
   * @param attributeDef the attribute definition it belongs to
   * @return the MCP tool result
   * @throws Exception if the json cannot be written
   */
  private static ObjectNode buildAttributeDefNameResult(String action, SaveResultType saveResultType,
      AttributeDefName attributeDefName, AttributeDef attributeDef) throws Exception {
    ObjectNode resultNode = objectMapper.createObjectNode();
    resultNode.put("action", action);
    resultNode.put("resultCode", saveResultType.name());
    resultNode.put("success", true);
    resultNode.put("name", attributeDefName.getName());
    resultNode.put("displayName", attributeDefName.getDisplayName());
    if (StringUtils.isNotBlank(attributeDefName.getDisplayExtension())) {
      resultNode.put("displayExtension", attributeDefName.getDisplayExtension());
    }
    if (StringUtils.isNotBlank(attributeDefName.getDescription())) {
      resultNode.put("description", attributeDefName.getDescription());
    }
    resultNode.put("uuid", attributeDefName.getId());
    resultNode.put("attributeDefName", attributeDef.getName());

    String resultText = objectMapper.writerWithDefaultPrettyPrinter()
        .writeValueAsString(resultNode);
    return buildSuccessResult(resultText);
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
