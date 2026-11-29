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

import java.util.LinkedHashSet;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.apache.commons.logging.Log;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.attr.AttributeDefSave;
import edu.internet2.middleware.grouper.attr.AttributeDefType;
import edu.internet2.middleware.grouper.attr.AttributeDefValueType;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefFinder;
import edu.internet2.middleware.grouper.exception.GrouperSessionException;
import edu.internet2.middleware.grouper.misc.GrouperSessionHandler;
import edu.internet2.middleware.grouper.misc.SaveMode;
import edu.internet2.middleware.grouper.misc.SaveResultType;
import edu.internet2.middleware.grouper.privs.PrivilegeHelper;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;

/**
 * MCP tool handler for creating and updating an attribute definition (GRP-7604).
 *
 * <p>Like folder_save, this tool is action based and calls AttributeDefSave directly, so an update
 * only changes the settings that are passed in.</p>
 *
 * <p>Supported actions:</p>
 * <ul>
 *   <li><b>createAttributeDef</b> - create a new attribute definition (fails if it exists)</li>
 *   <li><b>createOrUpdateAttributeDef</b> - create one, or update the settings passed in on an
 *       existing one</li>
 *   <li><b>updateAttributeDefPart</b> - update the settings passed in on an existing one</li>
 * </ul>
 *
 * <p>Not supported here: renaming, moving or deleting an attribute definition, and the privileges
 * granted to everyone (privAll*) and attributeDefPublic, which open the definition to every
 * subject.  Those are done in the UI where the caller can see what changes.</p>
 *
 * <p>Security: AttributeDefSave runs as the calling user, so creating needs CREATE on the parent
 * folder and updating needs ATTR_ADMIN on the attribute definition.  The parent folder (and any
 * parent folder the call would create) of a new definition, and the parent folder of an existing
 * one, must not be protected from MCP and must be in the OAuth readwrite scope.</p>
 *
 */
public class GrouperMcpAttributeDefSave {

  /** logger */
  private static final Log LOG = GrouperUtil.getLog(GrouperMcpAttributeDefSave.class);

  /** json mapper */
  private static final ObjectMapper objectMapper = new ObjectMapper();

  /**
   * Return the MCP tool definition for attribute_def_save.
   * @return the tool definition as a Jackson ObjectNode conforming to the MCP tool schema
   */
  public static ObjectNode toolDefinition() {
    ObjectNode tool = objectMapper.createObjectNode();
    tool.put("name", "attribute_def_save");
    tool.put("description",
        "Create or update a Grouper attribute definition: its type, value type, multi valued, "
        + "multi assignable, and what it can be assigned to. "
        + "Use the 'action' parameter to specify which operation to perform. "
        + "Actions: createAttributeDef, createOrUpdateAttributeDef, updateAttributeDefPart. "
        + "Creating needs the CREATE privilege on the parent folder; updating needs ATTR_ADMIN on "
        + "the attribute definition. Only the settings passed in are changed. "
        + "Create the attribute names under it with attribute_def_name_save. "
        + "Renaming, moving or deleting, and privileges, are not supported. "
        + "System folders and folders under the built-in objects folder cannot be changed.");

    ObjectNode inputSchema = objectMapper.createObjectNode();
    inputSchema.put("type", "object");

    ObjectNode properties = objectMapper.createObjectNode();

    ObjectNode actionProp = objectMapper.createObjectNode();
    actionProp.put("type", "string");
    ArrayNode actionEnum = objectMapper.createArrayNode();
    actionEnum.add("createAttributeDef");
    actionEnum.add("createOrUpdateAttributeDef");
    actionEnum.add("updateAttributeDefPart");
    actionProp.set("enum", actionEnum);
    actionProp.put("description",
        "The operation to perform. "
        + "createAttributeDef = create a new attribute definition (fails if it exists). "
        + "createOrUpdateAttributeDef = create it, or update the settings passed in on an existing one. "
        + "updateAttributeDefPart = update the settings passed in on an existing attribute definition.");
    properties.set("action", actionProp);

    ObjectNode attributeDefNameProp = objectMapper.createObjectNode();
    attributeDefNameProp.put("type", "string");
    attributeDefNameProp.put("description",
        "The fully qualified attribute definition name (e.g., 'app:myApp:attributes:myAttributeDef'). "
        + "The part before the last colon is the parent folder.");
    properties.set("attributeDefName", attributeDefNameProp);

    ObjectNode descriptionProp = objectMapper.createObjectNode();
    descriptionProp.put("type", "string");
    descriptionProp.put("description", "The description of the attribute definition. An empty string clears it.");
    properties.set("description", descriptionProp);

    ObjectNode attributeDefTypeProp = objectMapper.createObjectNode();
    attributeDefTypeProp.put("type", "string");
    attributeDefTypeProp.set("enum", toArrayNode(GrouperMcpFindAttributeDefs.ATTRIBUTE_DEF_TYPE_VALUES));
    attributeDefTypeProp.put("description",
        "The type of attribute definition. Only used when creating, and cannot be changed later. "
        + "Default is attr, the usual type for attributes assigned to objects.");
    properties.set("attributeDefType", attributeDefTypeProp);

    ObjectNode valueTypeProp = objectMapper.createObjectNode();
    valueTypeProp.put("type", "string");
    valueTypeProp.set("enum", toArrayNode(GrouperMcpFindAttributeDefs.VALUE_TYPE_VALUES));
    valueTypeProp.put("description",
        "The type of value the attributes hold. marker means no value. When creating, default "
        + "is marker. It cannot be changed once any values are assigned.");
    properties.set("valueType", valueTypeProp);

    ObjectNode multiValuedProp = objectMapper.createObjectNode();
    multiValuedProp.put("type", "boolean");
    multiValuedProp.put("description",
        "If one assignment can hold more than one value. Not allowed with valueType marker. "
        + "When creating, default is false.");
    properties.set("multiValued", multiValuedProp);

    ObjectNode multiAssignableProp = objectMapper.createObjectNode();
    multiAssignableProp.put("type", "boolean");
    multiAssignableProp.put("description",
        "If the same attribute can be assigned to the same object more than once. "
        + "When creating, default is false.");
    properties.set("multiAssignable", multiAssignableProp);

    ObjectNode assignToProp = objectMapper.createObjectNode();
    assignToProp.put("type", "array");
    ObjectNode assignToItems = objectMapper.createObjectNode();
    assignToItems.put("type", "string");
    assignToItems.set("enum", toArrayNode(GrouperMcpFindAttributeDefs.ASSIGN_TO_VALUES));
    assignToProp.set("items", assignToItems);
    assignToProp.put("description",
        "What the attributes can be assigned to: group, stem (folder), member, imm_mem (immediate "
        + "membership), any_mem (group and member, i.e. effective membership), attr_def (attribute "
        + "definition), and the _asgn versions of each for an assignment on an assignment of that "
        + "kind. Required when creating. When updating, the list replaces what is there.");
    properties.set("assignTo", assignToProp);

    ObjectNode createParentsProp = objectMapper.createObjectNode();
    createParentsProp.put("type", "boolean");
    createParentsProp.put("description",
        "When creating, also create any parent folders that do not exist yet. Default is false, "
        + "in which case the parent folder must already exist.");
    properties.set("createParentFoldersIfNotExist", createParentsProp);

    inputSchema.set("properties", properties);

    ArrayNode required = objectMapper.createArrayNode();
    required.add("action");
    required.add("attributeDefName");
    inputSchema.set("required", required);

    tool.set("inputSchema", inputSchema);

    return tool;
  }

  /**
   * Execute the attribute_def_save tool.
   *
   * <p>Flow:
   * 1. Parse and validate the arguments
   * 2. Find the attribute definition as root, only to know what the call would change
   * 3. Check the parent folder (and any parent folders that would be created) is not protected
   *    from MCP and is in the OAuth readwrite scope
   * 4. Save it with AttributeDefSave as the calling user
   * 5. Return the result</p>
   *
   * @param arguments the tool arguments from the MCP request (JSON object)
   * @param authUser the authenticated user
   * @return the MCP tool result containing the operation result or an error message
   */
  public static ObjectNode execute(JsonNode arguments, GrouperMcpAuthUser authUser) {

    String action = GrouperUtil.jsonJacksonGetString(arguments, "action");
    String attributeDefName = GrouperUtil.jsonJacksonGetString(arguments, "attributeDefName");

    if (StringUtils.isBlank(action)) {
      return buildErrorResult("action is required.");
    }
    if (StringUtils.isBlank(attributeDefName)) {
      return buildErrorResult("attributeDefName is required.");
    }
    attributeDefName = attributeDefName.trim();

    if (!Strings.CS.equals("createAttributeDef", action)
        && !Strings.CS.equals("createOrUpdateAttributeDef", action)
        && !Strings.CS.equals("updateAttributeDefPart", action)) {
      return buildErrorResult("Unknown action: " + action
          + ". Valid actions: createAttributeDef, createOrUpdateAttributeDef, updateAttributeDefPart.");
    }

    String parentStemName = GrouperUtil.parentStemNameFromName(attributeDefName, false);
    if (!Strings.CS.contains(attributeDefName, ":") || StringUtils.isBlank(parentStemName)
        || Strings.CS.equals(parentStemName, ":")) {
      return buildErrorResult("attributeDefName must be in a folder, e.g. 'app:myApp:attributes:myAttributeDef'.");
    }

    AttributeDefType attributeDefType = null;
    String attributeDefTypeString = GrouperUtil.jsonJacksonGetString(arguments, "attributeDefType");
    if (StringUtils.isNotBlank(attributeDefTypeString)) {
      attributeDefType = AttributeDefType.valueOfIgnoreCase(attributeDefTypeString, false);
      if (attributeDefType == null) {
        return buildErrorResult("Unknown attributeDefType: " + attributeDefTypeString
            + ". Valid values: " + StringUtils.join(GrouperMcpFindAttributeDefs.ATTRIBUTE_DEF_TYPE_VALUES, ", ") + ".");
      }
    }

    AttributeDefValueType valueType = null;
    String valueTypeString = GrouperUtil.jsonJacksonGetString(arguments, "valueType");
    if (StringUtils.isNotBlank(valueTypeString)) {
      valueType = AttributeDefValueType.valueOfIgnoreCase(valueTypeString, false);
      if (valueType == null) {
        return buildErrorResult("Unknown valueType: " + valueTypeString
            + ". Valid values: " + StringUtils.join(GrouperMcpFindAttributeDefs.VALUE_TYPE_VALUES, ", ") + ".");
      }
    }

    Set<String> assignTo = null;
    if (arguments.hasNonNull("assignTo")) {
      JsonNode assignToNode = arguments.get("assignTo");
      if (!assignToNode.isArray()) {
        return buildErrorResult("assignTo must be an array, e.g. [\"group\", \"imm_mem\"].");
      }
      assignTo = new LinkedHashSet<String>();
      for (JsonNode assignToValueNode : assignToNode) {
        String assignToValue = StringUtils.trimToEmpty(assignToValueNode.asText());
        if (!GrouperMcpFindAttributeDefs.ASSIGN_TO_VALUES.contains(assignToValue)) {
          return buildErrorResult("Unknown assignTo value: '" + assignToValue + "'. Valid values: "
              + StringUtils.join(GrouperMcpFindAttributeDefs.ASSIGN_TO_VALUES, ", ") + ".");
        }
        assignTo.add(assignToValue);
      }
      if (assignTo.size() == 0) {
        return buildErrorResult("assignTo needs at least one value.");
      }
    }

    boolean createParentFolders = arguments.path("createParentFoldersIfNotExist").asBoolean(false);

    try {

      // as root, only to find out what the call would change.  the save runs as the caller
      AttributeDef existingAttributeDef = findAttributeDefByNameAsRoot(attributeDefName);

      if (existingAttributeDef != null) {

        // protected-resource rules and read-write scope on its parent folder, before anything
        // else is said about it
        String error = GrouperMcpResolvedTargetGate.checkAttributeDef(authUser, existingAttributeDef);
        if (error != null) {
          return buildErrorResult(error);
        }

        if (Strings.CS.equals("createAttributeDef", action)) {
          return buildErrorResult("Attribute definition already exists: " + attributeDefName
              + ". Use createOrUpdateAttributeDef or updateAttributeDefPart to change it.");
        }

        if (attributeDefType != null && attributeDefType != existingAttributeDef.getAttributeDefType()) {
          return buildErrorResult("attributeDefType cannot be changed once an attribute definition is created.");
        }

        // only an ATTR_ADMIN learns how many values there are.  anybody else is refused by the save
        GrouperSession grouperSession = GrouperSession.staticGrouperSession();
        if (valueType != null && valueType != existingAttributeDef.getValueType()
            && PrivilegeHelper.canAttrAdmin(grouperSession, existingAttributeDef, grouperSession.getSubject())) {
          int valueCount = countValues(existingAttributeDef.getId());
          if (valueCount > 0) {
            return buildErrorResult("valueType cannot be changed from "
                + existingAttributeDef.getValueType() + " to " + valueType + " since " + valueCount
                + " value(s) are assigned with this attribute definition. Remove the values first.");
          }
        }

        return executeUpdate(action, arguments, attributeDefName, valueType, assignTo);
      }

      if (Strings.CS.equals("updateAttributeDefPart", action)) {
        return buildErrorResult("Attribute definition not found: " + attributeDefName);
      }

      // the parent folder, and parent folders created as a side effect, get the folder checks
      String parentError = GrouperMcpResolvedTargetGate.checkStemByName(authUser, parentStemName).getError();
      if (parentError != null) {
        return buildErrorResult(parentError);
      }
      if (createParentFolders) {
        for (String missingParentName : GrouperMcpFolderSave.missingParentFolderNames(attributeDefName)) {
          String missingParentError = GrouperMcpResolvedTargetGate.checkStemByName(authUser, missingParentName).getError();
          if (missingParentError != null) {
            return buildErrorResult("Cannot create parent folder '" + missingParentName + "': " + missingParentError);
          }
        }
      }

      if (assignTo == null) {
        return buildErrorResult("assignTo is required when creating an attribute definition, "
            + "e.g. [\"group\"]. Valid values: " + StringUtils.join(GrouperMcpFindAttributeDefs.ASSIGN_TO_VALUES, ", ") + ".");
      }

      return executeCreate(action, arguments, attributeDefName, attributeDefType, valueType,
          assignTo, createParentFolders);

    } catch (Exception e) {
      LOG.error("Error in attribute_def_save action '" + action + "' for attribute def: " + attributeDefName, e);
      return buildErrorResult("Error in attribute_def_save action '" + action + "': " + e.getMessage()
          + GrouperMcpErrorUtils.stackTraceIfAllowed(authUser, e));
    }
  }

  /**
   * create a new attribute definition with AttributeDefSave in INSERT mode, which fails if it exists
   * @param action the action that was run
   * @param arguments the MCP request arguments
   * @param attributeDefName the name
   * @param attributeDefType the type or null for attr
   * @param valueType the value type or null for marker
   * @param assignTo what it can be assigned to
   * @param createParentFolders if missing parent folders should be created
   * @return the result
   * @throws Exception if the save fails
   */
  private static ObjectNode executeCreate(String action, JsonNode arguments, String attributeDefName,
      AttributeDefType attributeDefType, AttributeDefValueType valueType, Set<String> assignTo,
      boolean createParentFolders) throws Exception {

    AttributeDefSave attributeDefSave = new AttributeDefSave(GrouperSession.staticGrouperSession())
        .assignName(attributeDefName)
        .assignSaveMode(SaveMode.INSERT)
        .assignCreateParentStemsIfNotExist(createParentFolders)
        .assignAttributeDefType(attributeDefType == null ? AttributeDefType.attr : attributeDefType)
        .assignValueType(valueType == null ? AttributeDefValueType.marker : valueType)
        .assignMultiValued(arguments.path("multiValued").asBoolean(false))
        .assignMultiAssignable(arguments.path("multiAssignable").asBoolean(false));
    if (arguments.hasNonNull("description")) {
      attributeDefSave.assignDescription(arguments.get("description").asText());
    }
    assignAssignTo(attributeDefSave, assignTo);

    AttributeDef attributeDef = attributeDefSave.save();
    return buildAttributeDefResult(action, attributeDefSave.getSaveResultType(), attributeDef);
  }

  /**
   * update an existing attribute definition, only changing the settings passed in
   * @param action the action that was run
   * @param arguments the MCP request arguments
   * @param attributeDefName the name
   * @param valueType the value type or null to leave it
   * @param assignTo what it can be assigned to, or null to leave it
   * @return the result
   * @throws Exception if the save fails
   */
  private static ObjectNode executeUpdate(String action, JsonNode arguments, String attributeDefName,
      AttributeDefValueType valueType, Set<String> assignTo) throws Exception {

    if (Strings.CS.equals("updateAttributeDefPart", action) && !arguments.hasNonNull("description")
        && valueType == null && !arguments.hasNonNull("multiValued")
        && !arguments.hasNonNull("multiAssignable") && assignTo == null) {
      return buildErrorResult("updateAttributeDefPart needs at least one of description, valueType, "
          + "multiValued, multiAssignable or assignTo.");
    }

    AttributeDefSave attributeDefSave = new AttributeDefSave(GrouperSession.staticGrouperSession())
        .assignAttributeDefNameToEdit(attributeDefName)
        .assignName(attributeDefName)
        .assignReplaceAllSettings(false)
        .assignSaveMode(SaveMode.UPDATE);
    if (arguments.hasNonNull("description")) {
      attributeDefSave.assignDescription(arguments.get("description").asText());
    }
    if (valueType != null) {
      attributeDefSave.assignValueType(valueType);
    }
    if (arguments.hasNonNull("multiValued")) {
      attributeDefSave.assignMultiValued(arguments.get("multiValued").asBoolean());
    }
    if (arguments.hasNonNull("multiAssignable")) {
      attributeDefSave.assignMultiAssignable(arguments.get("multiAssignable").asBoolean());
    }
    if (assignTo != null) {
      assignAssignTo(attributeDefSave, assignTo);
    }

    AttributeDef attributeDef = attributeDefSave.save();
    return buildAttributeDefResult(action, attributeDefSave.getSaveResultType(), attributeDef);
  }

  /**
   * set every assign to flag from the list, so the list replaces what is there
   * @param attributeDefSave the save
   * @param assignTo values from GrouperMcpFindAttributeDefs.ASSIGN_TO_VALUES
   */
  private static void assignAssignTo(AttributeDefSave attributeDefSave, Set<String> assignTo) {
    attributeDefSave.assignToGroup(assignTo.contains("group"));
    attributeDefSave.assignToGroupAssn(assignTo.contains("group_asgn"));
    attributeDefSave.assignToStem(assignTo.contains("stem"));
    attributeDefSave.assignToStemAssn(assignTo.contains("stem_asgn"));
    attributeDefSave.assignToMember(assignTo.contains("member"));
    attributeDefSave.assignToMemberAssn(assignTo.contains("member_asgn"));
    attributeDefSave.assignToImmMembership(assignTo.contains("imm_mem"));
    attributeDefSave.assignToImmMembershipAssn(assignTo.contains("imm_mem_asgn"));
    attributeDefSave.assignToEffMembership(assignTo.contains("any_mem"));
    attributeDefSave.assignToEffMembershipAssn(assignTo.contains("any_mem_asgn"));
    attributeDefSave.assignToAttributeDef(assignTo.contains("attr_def"));
    attributeDefSave.assignToAttributeDefAssn(assignTo.contains("attr_def_asgn"));
  }

  /**
   * how many values are assigned with an attribute definition, on any of its names
   * @param attributeDefId the attribute definition id
   * @return the count
   */
  static int countValues(String attributeDefId) {
    return new GcDbAccess().sql("select count(1) from grouper_attribute_assign_value aav, "
        + "grouper_attribute_assign aa, grouper_attribute_def_name adn "
        + "where aav.attribute_assign_id = aa.id and aa.attribute_def_name_id = adn.id "
        + "and adn.attribute_def_id = ?").addBindVar(attributeDefId).select(int.class);
  }

  /**
   * find an attribute definition by name as root.  Root because whether it exists and where it is
   * does not depend on whether the caller can see it; the save itself runs as the caller
   * @param name the name
   * @return the attribute definition or null
   */
  static AttributeDef findAttributeDefByNameAsRoot(final String name) {
    return (AttributeDef) GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {

      @Override
      public Object callback(GrouperSession grouperSession) throws GrouperSessionException {
        return AttributeDefFinder.findByName(name, false);
      }
    });
  }

  /**
   * build the success result for a saved attribute definition
   * @param action the action that was run
   * @param saveResultType INSERT, UPDATE, or NO_CHANGE
   * @param attributeDef the saved attribute definition
   * @return the MCP tool result
   * @throws Exception if the json cannot be written
   */
  private static ObjectNode buildAttributeDefResult(String action, SaveResultType saveResultType,
      AttributeDef attributeDef) throws Exception {
    ObjectNode resultNode = objectMapper.createObjectNode();
    resultNode.put("action", action);
    resultNode.put("resultCode", saveResultType.name());
    resultNode.put("success", true);
    resultNode.setAll(GrouperMcpFindAttributeDefs.attributeDefToJson(attributeDef));

    String resultText = objectMapper.writerWithDefaultPrettyPrinter()
        .writeValueAsString(resultNode);
    return buildSuccessResult(resultText);
  }

  /**
   * @param values strings
   * @return a json array of them
   */
  static ArrayNode toArrayNode(Iterable<String> values) {
    ArrayNode arrayNode = objectMapper.createArrayNode();
    for (String value : values) {
      arrayNode.add(value);
    }
    return arrayNode;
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
