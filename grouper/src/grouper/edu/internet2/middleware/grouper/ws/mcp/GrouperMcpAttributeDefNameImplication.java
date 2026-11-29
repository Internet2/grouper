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
import java.util.TreeSet;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.apache.commons.logging.Log;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.attr.AttributeDefName;
import edu.internet2.middleware.grouper.attr.AttributeDefType;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefNameFinder;
import edu.internet2.middleware.grouper.exception.GrouperSessionException;
import edu.internet2.middleware.grouper.misc.GrouperSessionHandler;
import edu.internet2.middleware.grouper.privs.PrivilegeHelper;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.subject.Subject;

/**
 * MCP tool handler for implied attribute def names, the name hierarchy of a permission attribute
 * definition (GRP-7607).
 *
 * <p>If name A implies name B, whoever is assigned A also has B, e.g. a permission for all of a
 * school implies the permission for each of its departments.  As in the UI, implications can
 * only be changed on permission (perm) attribute definitions, which are what use them.</p>
 *
 * <p>Security: get needs the caller to see the name's attribute definition, and only lists names
 * whose attribute definitions the caller can see.  Changing an implication needs ATTR_ADMIN on the
 * attribute definitions of both names (which the core API checks too), and the folders of both
 * names and both attribute definitions must not be protected from MCP and must be in the OAuth
 * readwrite scope.</p>
 */
public class GrouperMcpAttributeDefNameImplication {

  /** logger */
  private static final Log LOG = GrouperUtil.getLog(GrouperMcpAttributeDefNameImplication.class);

  /**
   * Return the MCP tool definition for attribute_def_name_implication.
   * @return the tool definition as a Jackson ObjectNode conforming to the MCP tool schema
   */
  public static ObjectNode toolDefinition() {
    ObjectNode tool = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    tool.put("name", "attribute_def_name_implication");
    tool.put("description",
        "View and manage implied attribute def names (the name hierarchy of a permission "
        + "attribute definition): if a name implies another, whoever is assigned the first also "
        + "has the second. Actions: get (what the name implies and what implies it), "
        + "addImplication (attributeDefNameName implies impliedAttributeDefNameName), "
        + "removeImplication. Changing implications is only for permission (perm) attribute "
        + "definitions, and needs ATTR_ADMIN on the attribute definitions of both names.");

    ObjectNode inputSchema = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    inputSchema.put("type", "object");

    ObjectNode properties = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();

    ObjectNode actionProp = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    actionProp.put("type", "string");
    ArrayNode actionEnum = GrouperMcpAttributeDefConfigSupport.objectMapper.createArrayNode();
    actionEnum.add("get");
    actionEnum.add("addImplication");
    actionEnum.add("removeImplication");
    actionProp.set("enum", actionEnum);
    actionProp.put("description", "The operation to perform.");
    properties.set("action", actionProp);

    ObjectNode nameProp = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    nameProp.put("type", "string");
    nameProp.put("description",
        "The fully qualified attribute def name to look at, or for addImplication and "
        + "removeImplication the name which implies the other (e.g., 'app:myApp:permissions:allDepartments').");
    properties.set("attributeDefNameName", nameProp);

    ObjectNode impliedNameProp = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    impliedNameProp.put("type", "string");
    impliedNameProp.put("description",
        "For addImplication and removeImplication: the attribute def name which attributeDefNameName implies.");
    properties.set("impliedAttributeDefNameName", impliedNameProp);

    inputSchema.set("properties", properties);

    ArrayNode required = GrouperMcpAttributeDefConfigSupport.objectMapper.createArrayNode();
    required.add("action");
    required.add("attributeDefNameName");
    inputSchema.set("required", required);

    tool.set("inputSchema", inputSchema);

    return tool;
  }

  /**
   * Execute the attribute_def_name_implication tool.
   * @param arguments the tool arguments from the MCP request (JSON object)
   * @param authUser the authenticated user
   * @return the MCP tool result
   */
  public static ObjectNode execute(JsonNode arguments, GrouperMcpAuthUser authUser) {

    String action = GrouperUtil.jsonJacksonGetString(arguments, "action");
    String nameName = StringUtils.trimToNull(GrouperUtil.jsonJacksonGetString(arguments, "attributeDefNameName"));
    String impliedNameName = StringUtils.trimToNull(GrouperUtil.jsonJacksonGetString(arguments, "impliedAttributeDefNameName"));

    if (StringUtils.isBlank(action)) {
      return GrouperMcpAttributeDefConfigSupport.errorResult("action is required.");
    }
    if (nameName == null) {
      return GrouperMcpAttributeDefConfigSupport.errorResult("attributeDefNameName is required.");
    }
    if (!GrouperUtil.toSet("get", "addImplication", "removeImplication").contains(action)) {
      return GrouperMcpAttributeDefConfigSupport.errorResult("Unknown action: " + action
          + ". Valid actions: get, addImplication, removeImplication.");
    }

    try {

      AttributeDefName nameAsRoot = GrouperMcpAttributeDefNameSave.findAttributeDefNameByNameAsRoot(nameName);
      if (nameAsRoot == null) {
        return GrouperMcpAttributeDefConfigSupport.errorResult("Attribute def name not found: " + nameName);
      }
      AttributeDef defAsRoot = GrouperMcpAttributeDefNameSave.findAttributeDefByIdAsRoot(nameAsRoot.getAttributeDefId());

      if (Strings.CS.equals("get", action)) {
        String error = GrouperMcpAttributeDefConfigSupport.readError(defAsRoot);
        if (error != null) {
          return GrouperMcpAttributeDefConfigSupport.errorResult(error);
        }
        return GrouperMcpAttributeDefConfigSupport.successJson(implicationsJson(nameAsRoot));
      }

      if (impliedNameName == null) {
        return GrouperMcpAttributeDefConfigSupport.errorResult("impliedAttributeDefNameName is required for " + action + ".");
      }
      AttributeDefName impliedAsRoot = GrouperMcpAttributeDefNameSave.findAttributeDefNameByNameAsRoot(impliedNameName);
      if (impliedAsRoot == null) {
        return GrouperMcpAttributeDefConfigSupport.errorResult("Attribute def name not found: " + impliedNameName);
      }
      AttributeDef impliedDefAsRoot = GrouperMcpAttributeDefNameSave.findAttributeDefByIdAsRoot(impliedAsRoot.getAttributeDefId());

      // protected-resource rules, read-write scope and ATTR_ADMIN on both names and their
      // attribute definitions, before anything else is said about them
      String what = "changing implied attribute names";
      String error = nameWriteError(authUser, nameAsRoot, defAsRoot, what);
      if (error == null) {
        error = nameWriteError(authUser, impliedAsRoot, impliedDefAsRoot, what);
      }
      if (error != null) {
        return GrouperMcpAttributeDefConfigSupport.errorResult(error);
      }

      if (defAsRoot.getAttributeDefType() != AttributeDefType.perm
          || impliedDefAsRoot.getAttributeDefType() != AttributeDefType.perm) {
        return GrouperMcpAttributeDefConfigSupport.errorResult("Implied attribute names can only be changed on "
            + "permission (perm) attribute definitions, as in the Grouper UI.");
      }
      if (Strings.CS.equals(nameAsRoot.getId(), impliedAsRoot.getId())) {
        return GrouperMcpAttributeDefConfigSupport.errorResult("An attribute def name cannot imply itself.");
      }

      // as the caller, by the ids that were checked.  the core API checks ATTR_ADMIN on both again
      AttributeDefName name = AttributeDefNameFinder.findById(nameAsRoot.getId(), false);
      AttributeDefName impliedName = AttributeDefNameFinder.findById(impliedAsRoot.getId(), false);
      if (name == null || impliedName == null) {
        return GrouperMcpAttributeDefConfigSupport.errorResult(GrouperMcpResolvedTargetGate.GENERIC_DENIED_MESSAGE);
      }

      boolean add = Strings.CS.equals("addImplication", action);
      boolean changed = add ? name.getAttributeDefNameSetDelegate().addToAttributeDefNameSet(impliedName)
          : name.getAttributeDefNameSetDelegate().removeFromAttributeDefNameSet(impliedName);

      ObjectNode resultNode = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
      resultNode.put("resultCode", changed ? (add ? "INSERT" : "DELETE") : "NO_CHANGE");
      resultNode.put("success", true);
      resultNode.setAll(implicationsJson(nameAsRoot));
      return GrouperMcpAttributeDefConfigSupport.successJson(resultNode);

    } catch (Exception e) {
      LOG.error("Error in attribute_def_name_implication action '" + action + "' for attribute def name: " + nameName, e);
      return GrouperMcpAttributeDefConfigSupport.errorResult("Error in attribute_def_name_implication action '"
          + action + "': " + e.getMessage() + GrouperMcpErrorUtils.stackTraceIfAllowed(authUser, e));
    }
  }

  /**
   * @param authUser the caller
   * @param attributeDefName a name, found as root
   * @param attributeDef its attribute definition, found as root
   * @param what what is being done, for the message
   * @return error, or null if the caller may change it through MCP
   */
  private static String nameWriteError(GrouperMcpAuthUser authUser, AttributeDefName attributeDefName,
      AttributeDef attributeDef, String what) {
    String error = GrouperMcpResolvedTargetGate.checkStemByName(authUser,
        GrouperUtil.parentStemNameFromName(attributeDefName.getName(), false)).getError();
    if (error == null) {
      error = GrouperMcpAttributeDefConfigSupport.writeError(authUser, attributeDef, what);
    }
    return error;
  }

  /**
   * @param attributeDefName the name
   * @return what it implies and what implies it, only names whose attribute definitions the
   * caller can see
   */
  static ObjectNode implicationsJson(final AttributeDefName attributeDefName) {

    final Subject subject = GrouperSession.staticGrouperSession().getSubject();
    final boolean seesAll = PrivilegeHelper.isWheelOrRootOrReadonlyRoot(subject);

    final ObjectNode resultNode = GrouperMcpAttributeDefConfigSupport.objectMapper.createObjectNode();
    resultNode.put("attributeDefNameName", attributeDefName.getName());

    GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {

      @Override
      public Object callback(GrouperSession rootSession) throws GrouperSessionException {
        resultNode.set("impliesImmediate", visibleNames(attributeDefName.getAttributeDefNameSetDelegate()
            .getAttributeDefNamesImpliedByThisImmediate(), attributeDefName, subject, seesAll, rootSession));
        resultNode.set("implies", visibleNames(attributeDefName.getAttributeDefNameSetDelegate()
            .getAttributeDefNamesImpliedByThis(), attributeDefName, subject, seesAll, rootSession));
        resultNode.set("impliedByImmediate", visibleNames(attributeDefName.getAttributeDefNameSetDelegate()
            .getAttributeDefNamesThatImplyThisImmediate(), attributeDefName, subject, seesAll, rootSession));
        resultNode.set("impliedBy", visibleNames(attributeDefName.getAttributeDefNameSetDelegate()
            .getAttributeDefNamesThatImplyThis(), attributeDefName, subject, seesAll, rootSession));
        return null;
      }
    });
    return resultNode;
  }

  /**
   * @param names names
   * @param self the name being looked at, left out
   * @param subject the caller
   * @param seesAll if the caller is a sysadmin or readonly sysadmin
   * @param rootSession a root session, to check the caller's privileges in
   * @return the sorted names whose attribute definitions the caller can see
   */
  private static ArrayNode visibleNames(Set<AttributeDefName> names, AttributeDefName self, Subject subject,
      boolean seesAll, GrouperSession rootSession) {
    Set<String> result = new TreeSet<String>();
    for (AttributeDefName name : GrouperUtil.nonNull(names)) {
      if (Strings.CS.equals(self.getId(), name.getId())) {
        continue;
      }
      if (seesAll || PrivilegeHelper.canAttrView(rootSession, name.getAttributeDef(), subject)) {
        result.add(name.getName());
      }
    }
    return GrouperMcpAttributeDefConfigSupport.sortedArray(result);
  }
}
