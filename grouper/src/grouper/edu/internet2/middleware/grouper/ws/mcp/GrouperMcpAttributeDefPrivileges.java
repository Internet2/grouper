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

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefFinder;
import edu.internet2.middleware.grouper.exception.GrouperSessionException;
import edu.internet2.middleware.grouper.misc.GrouperSessionHandler;
import edu.internet2.middleware.grouper.privs.AttributeDefPrivilege;
import edu.internet2.middleware.grouper.privs.Privilege;
import edu.internet2.middleware.grouper.privs.PrivilegeContainer;
import edu.internet2.middleware.grouper.privs.PrivilegeHelper;
import edu.internet2.middleware.grouper.privs.PrivilegeSubjectContainer;
import edu.internet2.middleware.grouper.privs.PrivilegeType;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouper.ws.coresoap.WsSubjectLookup;
import edu.internet2.middleware.subject.Subject;

/**
 * attribute definition privileges for privilege_get and privilege_assign (GRP-7606).
 *
 * <p>The web service privilege calls those tools use only take a group or a folder, so attribute
 * definitions go to the core API here.  The rules follow the group and folder ones:</p>
 * <ul>
 *   <li>listing privileges needs ATTR_ADMIN on the attribute definition (or a sysadmin or
 *   readonly sysadmin), as the web service only shows group privileges to ADMINs and folder
 *   privileges to STEM holders</li>
 *   <li>assigning needs ATTR_ADMIN, and the attribute definition's folder must not be protected
 *   from MCP and must be in the OAuth readwrite scope, as must the subject</li>
 *   <li>a caller who cannot see the attribute definition is not told it exists</li>
 * </ul>
 */
public class GrouperMcpAttributeDefPrivileges {

  /** json mapper */
  private static final ObjectMapper objectMapper = new ObjectMapper();

  /** the privilegeType value for attribute definitions, as PrivilegeType.ATTRIBUTE_DEF names it */
  public static final String PRIVILEGE_TYPE = "attrDef";

  /** the attribute definition privilege names, for messages and descriptions */
  public static final String PRIVILEGE_NAMES = "attrAdmin, attrRead, attrUpdate, attrView, "
      + "attrOptin, attrOptout, attrDefAttrRead, attrDefAttrUpdate";

  /**
   * no instances
   */
  private GrouperMcpAttributeDefPrivileges() {
  }

  /**
   * @param privilegeType the privilegeType argument, may be blank
   * @return true if it names attribute definition privileges
   */
  public static boolean isAttributeDefPrivilegeType(String privilegeType) {
    return Strings.CI.equals(PRIVILEGE_TYPE, privilegeType) || Strings.CI.equals("attributeDef", privilegeType);
  }

  /**
   * @param privilegeName the privilege name
   * @return the privilege, or null if it is not an attribute definition privilege
   */
  static Privilege retrievePrivilege(String privilegeName) {
    try {
      return PrivilegeType.ATTRIBUTE_DEF.retrievePrivilege(privilegeName);
    } catch (RuntimeException re) {
      return null;
    }
  }

  /**
   * privilege_get on an attribute definition
   * @param authUser the caller
   * @param attributeDefName the attribute definition name
   * @param wsSubjectLookup the subject to get privileges for, or null for everyone
   * @param typedSubject what the caller sent for the subject, for messages
   * @param privilegeName a privilege to filter by, or blank
   * @return the result, from the helper methods of the calling tool
   * @throws Exception if the json cannot be written
   */
  static Result get(GrouperMcpAuthUser authUser, String attributeDefName, WsSubjectLookup wsSubjectLookup,
      String typedSubject, String privilegeName) throws Exception {

    final Privilege privilege = StringUtils.isBlank(privilegeName) ? null : retrievePrivilege(privilegeName);
    if (StringUtils.isNotBlank(privilegeName) && privilege == null) {
      return Result.error("Unknown attribute definition privilege: '" + privilegeName + "'. Valid privileges: "
          + PRIVILEGE_NAMES + ".");
    }

    final AttributeDef attributeDef = GrouperMcpAttributeDefSave.findAttributeDefByNameAsRoot(attributeDefName);
    if (attributeDef == null) {
      return Result.error("Attribute definition not found: " + attributeDefName);
    }

    GrouperSession grouperSession = GrouperSession.staticGrouperSession();
    Subject callerSubject = grouperSession.getSubject();
    if (!PrivilegeHelper.canAttrAdmin(grouperSession, attributeDef, callerSubject)
        && !PrivilegeHelper.isWheelOrRootOrReadonlyRoot(callerSubject)) {
      if (!PrivilegeHelper.canAttrView(grouperSession, attributeDef, callerSubject)) {
        return Result.error(GrouperMcpResolvedTargetGate.GENERIC_DENIED_MESSAGE);
      }
      return Result.error("Access denied: seeing the privileges on attribute definition "
          + attributeDef.getName() + " needs ATTR_ADMIN on it.");
    }

    final Subject subject;
    if (wsSubjectLookup != null) {
      subject = wsSubjectLookup.retrieveSubject();
      if (subject == null) {
        return Result.error("Subject not found: " + typedSubject + " ("
            + wsSubjectLookup.retrieveSubjectFindResult() + ").");
      }
    } else {
      subject = null;
    }

    // the caller has been allowed to see them above, which includes a readonly sysadmin the core
    // API would not let list them, so they are read as root
    final ArrayNode resultsArray = objectMapper.createArrayNode();
    GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {

      @Override
      public Object callback(GrouperSession rootSession) throws GrouperSessionException {

        if (subject != null) {
          // effective privileges of one subject, including through groups and everyone
          Set<String> names = new TreeSet<String>();
          for (AttributeDefPrivilege attributeDefPrivilege : rootSession.getAttributeDefResolver()
              .getPrivileges(attributeDef, subject)) {
            names.add(attributeDefPrivilege.getName());
          }
          for (String name : names) {
            if (privilege == null || Strings.CS.equals(privilege.getName(), name)) {
              resultsArray.add(privilegeJson(name, null, subject, attributeDef));
            }
          }
          return null;
        }

        Set<Privilege> privileges = privilege == null ? null : GrouperUtil.toSet(privilege);
        for (PrivilegeSubjectContainer privilegeSubjectContainer : rootSession.getAttributeDefResolver()
            .retrievePrivileges(attributeDef, privileges, null, null, null)) {
          Map<String, PrivilegeContainer> privilegeContainers = privilegeSubjectContainer.getPrivilegeContainers();
          for (String name : new TreeSet<String>(privilegeContainers.keySet())) {
            if (privilege != null && !Strings.CS.equals(privilege.getName(), name)) {
              continue;
            }
            PrivilegeContainer privilegeContainer = privilegeContainers.get(name);
            String assignType = privilegeContainer.getPrivilegeAssignType() == null ? null
                : privilegeContainer.getPrivilegeAssignType().name();
            resultsArray.add(privilegeJson(name, assignType, privilegeSubjectContainer.getSubject(), attributeDef));
          }
        }
        return null;
      }
    });

    if (resultsArray.size() == 0) {
      return Result.success("No privileges found.");
    }
    return Result.success(objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(resultsArray));
  }

  /**
   * privilege_assign on an attribute definition
   * @param authUser the caller
   * @param attributeDefName the attribute definition name
   * @param wsSubjectLookup the subject
   * @param typedSubject what the caller sent for the subject, for messages
   * @param privilegeName the privilege
   * @param allowed true to grant, false to revoke
   * @return the result
   * @throws Exception if the assignment fails
   */
  static Result assign(GrouperMcpAuthUser authUser, String attributeDefName, WsSubjectLookup wsSubjectLookup,
      String typedSubject, String privilegeName, boolean allowed) throws Exception {

    Privilege privilege = retrievePrivilege(privilegeName);
    if (privilege == null) {
      return Result.error("Unknown attribute definition privilege: '" + privilegeName + "'. Valid privileges: "
          + PRIVILEGE_NAMES + ".");
    }

    AttributeDef attributeDefAsRoot = GrouperMcpAttributeDefSave.findAttributeDefByNameAsRoot(attributeDefName);
    if (attributeDefAsRoot == null) {
      return Result.error("Attribute definition not found: " + attributeDefName);
    }

    // protected-resource rules and read-write scope on its folder, and on the subject, as for a
    // group or folder privilege
    String error = GrouperMcpResolvedTargetGate.checkAttributeDef(authUser, attributeDefAsRoot, false);
    if (error == null) {
      error = GrouperMcpResolvedTargetGate.checkSubjectLookup(authUser, wsSubjectLookup, typedSubject, false);
    }
    if (error == null) {
      error = GrouperMcpAttributeDefDelete.attrAdminError(attributeDefAsRoot,
          "assigning privileges on an attribute definition");
    }
    if (error != null) {
      return Result.error(error);
    }

    Subject subject = wsSubjectLookup.retrieveSubject();
    if (subject == null) {
      return Result.error("Subject not found: " + typedSubject + " ("
          + wsSubjectLookup.retrieveSubjectFindResult() + ").");
    }

    // as the caller, by the id that was checked.  the core API checks ATTR_ADMIN again
    AttributeDef attributeDef = AttributeDefFinder.findById(attributeDefAsRoot.getId(), false);
    if (attributeDef == null) {
      return Result.error(GrouperMcpResolvedTargetGate.GENERIC_DENIED_MESSAGE);
    }

    String resultCode = null;
    if (allowed) {
      boolean added = attributeDef.getPrivilegeDelegate().grantPriv(subject, privilege, false);
      resultCode = added ? "SUCCESS_ALLOWED" : "SUCCESS_ALLOWED_ALREADY_EXISTED";
    } else {
      boolean removed = attributeDef.getPrivilegeDelegate().revokePriv(subject, privilege, false);
      resultCode = removed ? "SUCCESS_NOT_ALLOWED" : "SUCCESS_NOT_ALLOWED_DIDNT_EXIST";
    }

    ObjectNode resultNode = objectMapper.createObjectNode();
    resultNode.put("resultCode", resultCode);
    resultNode.put("success", true);
    resultNode.put("privilegeName", privilege.getName());
    resultNode.put("privilegeType", PRIVILEGE_TYPE);
    resultNode.put("allowed", allowed);
    resultNode.put("subjectId", subject.getId());
    resultNode.put("sourceId", subject.getSourceId());
    resultNode.put("attributeDefName", attributeDef.getName());
    return Result.success(objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(resultNode));
  }

  /**
   * one privilege, in the shape privilege_get returns for groups and folders
   * @param privilegeName the privilege
   * @param assignType IMMEDIATE, EFFECTIVE, or null if not known
   * @param subject who has it
   * @param attributeDef where
   * @return the json
   */
  private static ObjectNode privilegeJson(String privilegeName, String assignType, Subject subject,
      AttributeDef attributeDef) {
    ObjectNode resultNode = objectMapper.createObjectNode();
    resultNode.put("privilegeName", privilegeName);
    resultNode.put("privilegeType", PRIVILEGE_TYPE);
    resultNode.put("allowed", "T");
    if (assignType != null) {
      resultNode.put("assignType", assignType);
    }
    if (subject != null) {
      resultNode.put("subjectId", subject.getId());
      resultNode.put("sourceId", subject.getSourceId());
      if (StringUtils.isNotBlank(subject.getName())) {
        resultNode.put("subjectName", subject.getName());
      }
    }
    resultNode.put("attributeDefName", attributeDef.getName());
    return resultNode;
  }

  /**
   * what the calling tool turns into its own MCP result
   */
  static class Result {

    /** the text */
    private final String text;

    /** if an error */
    private final boolean error;

    /**
     * @param text1 the text
     * @param error1 if an error
     */
    private Result(String text1, boolean error1) {
      this.text = text1;
      this.error = error1;
    }

    /**
     * @param text the text
     * @return an error result
     */
    static Result error(String text) {
      return new Result(text, true);
    }

    /**
     * @param text the text
     * @return a success result
     */
    static Result success(String text) {
      return new Result(text, false);
    }

    /**
     * @return the text
     */
    String getText() {
      return this.text;
    }

    /**
     * @return true if an error
     */
    boolean isError() {
      return this.error;
    }
  }
}
