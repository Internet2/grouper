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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.attr.AttributeDefName;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;

/**
 * what else goes when an attribute definition or an attribute def name is deleted (GRP-7605).
 *
 * <p>Deleting an attribute definition deletes its attribute def names, the assignments of those
 * names and their values, the assignments on those assignments, and the assignments of other
 * attributes on the definition itself.  Deleting an attribute def name deletes its assignments,
 * their values and the assignments on them.  The core API does that removal as root, so the MCP
 * tools work out here what would go, tell the caller, and gate every object which would change:
 * the folder of each attribute def name, and the owner of each assignment.  Otherwise deleting a
 * name could remove attributes from a group in a protected folder or outside the readwrite
 * scope, which attribute_assignment_save would refuse.</p>
 *
 * <p>Counts are read with SQL as they are, so build this only for a caller who has already been
 * allowed to know (ATTR_ADMIN on the attribute definition).</p>
 */
public class GrouperMcpAttributeDeleteImpact {

  /** json mapper */
  private static final ObjectMapper objectMapper = new ObjectMapper();

  /**
   * most assignments, or attribute def names, a delete checks one by one.  more than this is
   * refused, and the delete is left to the UI
   */
  static final int MAX_TO_CHECK = 1000;

  /** most attribute def names listed by name in a message or a response */
  static final int MAX_NAMES_LISTED = 100;

  /** attribute def names which would be deleted, sorted, all of them if not too many */
  private List<String> attributeDefNameNames = new ArrayList<String>();

  /** how many attribute def names would be deleted */
  private int attributeDefNameCount;

  /** how many assignments of the names would be deleted */
  private int assignmentCount;

  /** how many assignments of other attributes on the attribute definition itself would be deleted */
  private int assignmentsOnAttributeDefCount;

  /** how many assignments on the assignments above would be deleted */
  private int assignmentsOnAssignmentsCount;

  /** how many values of the assignments of the names would be deleted */
  private int valueCount;

  /** ids of the assignments of the names, whose owners are gated, if not too many */
  private List<String> assignmentIds = new ArrayList<String>();

  /**
   * no instances from outside
   */
  private GrouperMcpAttributeDeleteImpact() {
  }

  /**
   * what goes with an attribute definition
   * @param attributeDef the attribute definition
   * @return the impact
   */
  static GrouperMcpAttributeDeleteImpact forAttributeDef(AttributeDef attributeDef) {

    String attributeDefId = attributeDef.getId();
    GrouperMcpAttributeDeleteImpact impact = new GrouperMcpAttributeDeleteImpact();

    impact.attributeDefNameCount = new GcDbAccess().sql(
        "select count(1) from grouper_attribute_def_name where attribute_def_id = ?")
        .addBindVar(attributeDefId).select(int.class);
    if (impact.attributeDefNameCount <= MAX_TO_CHECK) {
      impact.attributeDefNameNames = new GcDbAccess().sql(
          "select name from grouper_attribute_def_name where attribute_def_id = ? order by name")
          .addBindVar(attributeDefId).selectList(String.class);
    }

    String namesAssignmentsFrom = " from grouper_attribute_assign aa, grouper_attribute_def_name adn "
        + "where aa.attribute_def_name_id = adn.id and adn.attribute_def_id = ?";

    impact.assignmentCount = new GcDbAccess().sql("select count(1)" + namesAssignmentsFrom)
        .addBindVar(attributeDefId).select(int.class);
    if (impact.assignmentCount <= MAX_TO_CHECK) {
      impact.assignmentIds = new GcDbAccess().sql("select aa.id" + namesAssignmentsFrom)
          .addBindVar(attributeDefId).selectList(String.class);
    }

    impact.assignmentsOnAttributeDefCount = new GcDbAccess().sql(
        "select count(1) from grouper_attribute_assign where owner_attribute_def_id = ?")
        .addBindVar(attributeDefId).select(int.class);

    impact.assignmentsOnAssignmentsCount = new GcDbAccess().sql(
        "select count(1) from grouper_attribute_assign aa2 where aa2.owner_attribute_assign_id in "
        + "(select aa.id" + namesAssignmentsFrom + ")")
        .addBindVar(attributeDefId).select(int.class);

    impact.valueCount = GrouperMcpAttributeDefSave.countValues(attributeDefId);

    return impact;
  }

  /**
   * what goes with an attribute def name
   * @param attributeDefName the attribute def name
   * @return the impact
   */
  static GrouperMcpAttributeDeleteImpact forAttributeDefName(AttributeDefName attributeDefName) {

    String attributeDefNameId = attributeDefName.getId();
    GrouperMcpAttributeDeleteImpact impact = new GrouperMcpAttributeDeleteImpact();

    impact.attributeDefNameCount = 1;
    impact.attributeDefNameNames.add(attributeDefName.getName());

    String assignmentsFrom = " from grouper_attribute_assign aa where aa.attribute_def_name_id = ?";

    impact.assignmentCount = new GcDbAccess().sql("select count(1)" + assignmentsFrom)
        .addBindVar(attributeDefNameId).select(int.class);
    if (impact.assignmentCount <= MAX_TO_CHECK) {
      impact.assignmentIds = new GcDbAccess().sql("select aa.id" + assignmentsFrom)
          .addBindVar(attributeDefNameId).selectList(String.class);
    }

    impact.assignmentsOnAssignmentsCount = new GcDbAccess().sql(
        "select count(1) from grouper_attribute_assign aa2 where aa2.owner_attribute_assign_id in "
        + "(select aa.id" + assignmentsFrom + ")")
        .addBindVar(attributeDefNameId).select(int.class);

    impact.valueCount = new GcDbAccess().sql("select count(1) from grouper_attribute_assign_value aav, "
        + "grouper_attribute_assign aa where aav.attribute_assign_id = aa.id and aa.attribute_def_name_id = ?")
        .addBindVar(attributeDefNameId).select(int.class);

    return impact;
  }

  /**
   * what goes with an action of an attribute definition: the assignments which use it, their
   * values, and the assignments on them (GRP-7607)
   * @param attributeAssignActionId the action id
   * @return the impact
   */
  static GrouperMcpAttributeDeleteImpact forAttributeAssignAction(String attributeAssignActionId) {

    GrouperMcpAttributeDeleteImpact impact = new GrouperMcpAttributeDeleteImpact();

    String assignmentsFrom = " from grouper_attribute_assign aa where aa.attribute_assign_action_id = ?";

    impact.assignmentCount = new GcDbAccess().sql("select count(1)" + assignmentsFrom)
        .addBindVar(attributeAssignActionId).select(int.class);
    if (impact.assignmentCount <= MAX_TO_CHECK) {
      impact.assignmentIds = new GcDbAccess().sql("select aa.id" + assignmentsFrom)
          .addBindVar(attributeAssignActionId).selectList(String.class);
    }

    impact.assignmentsOnAssignmentsCount = new GcDbAccess().sql(
        "select count(1) from grouper_attribute_assign aa2 where aa2.owner_attribute_assign_id in "
        + "(select aa.id" + assignmentsFrom + ")")
        .addBindVar(attributeAssignActionId).select(int.class);

    impact.valueCount = new GcDbAccess().sql("select count(1) from grouper_attribute_assign_value aav, "
        + "grouper_attribute_assign aa where aav.attribute_assign_id = aa.id and aa.attribute_assign_action_id = ?")
        .addBindVar(attributeAssignActionId).select(int.class);

    return impact;
  }

  /**
   * gate everything else the delete would change: the folder of each attribute def name, and the
   * owner of each assignment of them.  The attribute definition itself, and so the assignments on
   * it, is gated by the tool
   * @param authUser the caller
   * @param includeAttributeDefNameFolders true for a definition, whose names can be in other
   * folders.  a name's own folder is gated by the tool
   * @return error, or null if the delete may go ahead
   */
  String gate(GrouperMcpAuthUser authUser, boolean includeAttributeDefNameFolders) {

    if (this.assignmentCount > MAX_TO_CHECK
        || (includeAttributeDefNameFolders && this.attributeDefNameCount > MAX_TO_CHECK)) {
      return "Access denied: it has more than " + MAX_TO_CHECK + " attribute names or assignments, "
          + "too many to check through MCP. Delete it in the Grouper UI.";
    }

    if (includeAttributeDefNameFolders) {
      Set<String> folderNames = new LinkedHashSet<String>();
      for (String attributeDefNameName : this.attributeDefNameNames) {
        folderNames.add(GrouperUtil.parentStemNameFromName(attributeDefNameName, false));
      }
      for (String folderName : folderNames) {
        String error = GrouperMcpResolvedTargetGate.checkStemByName(authUser, folderName).getError();
        if (error != null) {
          return "Cannot delete: an attribute name under it is in a folder you may not change "
              + "through MCP. " + error;
        }
      }
    }

    for (String assignmentId : this.assignmentIds) {
      String error = GrouperMcpResolvedTargetGate.checkAttributeAssign(authUser, assignmentId);
      if (error != null) {
        return "Cannot delete: it is assigned to an object you may not change through MCP, and "
            + "the assignment would be deleted with it. " + error;
      }
    }
    return null;
  }

  /**
   * @param includeAttributeDefNames true for a definition, whose names go with it
   * @return true if nothing else would be deleted
   */
  boolean isNothingElse(boolean includeAttributeDefNames) {
    return (!includeAttributeDefNames || this.attributeDefNameCount == 0)
        && this.assignmentCount == 0 && this.assignmentsOnAttributeDefCount == 0
        && this.assignmentsOnAssignmentsCount == 0 && this.valueCount == 0;
  }

  /**
   * a sentence saying what else would be or was deleted
   * @param includeAttributeDefNames true for a definition, whose names go with it
   * @return the description
   */
  String describe(boolean includeAttributeDefNames) {
    List<String> parts = new ArrayList<String>();
    if (includeAttributeDefNames && this.attributeDefNameCount > 0) {
      parts.add(this.attributeDefNameCount + " attribute name(s)" + listedNames());
    }
    if (this.assignmentCount > 0) {
      parts.add(this.assignmentCount + " assignment(s) of "
          + (includeAttributeDefNames ? "those names" : "it"));
    }
    if (this.valueCount > 0) {
      parts.add(this.valueCount + " value(s) of those assignments");
    }
    if (this.assignmentsOnAssignmentsCount > 0) {
      parts.add(this.assignmentsOnAssignmentsCount + " assignment(s) of other attributes on those assignments");
    }
    if (this.assignmentsOnAttributeDefCount > 0) {
      parts.add(this.assignmentsOnAttributeDefCount + " assignment(s) of other attributes on the attribute definition");
    }
    return parts.size() == 0 ? "nothing else" : StringUtils.join(parts, ", ");
  }

  /**
   * @return the names, for a sentence
   */
  private String listedNames() {
    if (this.attributeDefNameNames.size() == 0) {
      return "";
    }
    List<String> listed = this.attributeDefNameNames.size() > MAX_NAMES_LISTED
        ? this.attributeDefNameNames.subList(0, MAX_NAMES_LISTED) : this.attributeDefNameNames;
    return ": " + StringUtils.join(listed, ", ")
        + (this.attributeDefNameCount > listed.size() ? ", ..." : "");
  }

  /**
   * the counts, for a response
   * @param includeAttributeDefNames true for a definition, whose names go with it
   * @return json
   */
  ObjectNode toJson(boolean includeAttributeDefNames) {
    ObjectNode node = objectMapper.createObjectNode();
    if (includeAttributeDefNames) {
      node.put("attributeDefNameCount", this.attributeDefNameCount);
      ArrayNode namesNode = objectMapper.createArrayNode();
      int count = 0;
      for (String attributeDefNameName : this.attributeDefNameNames) {
        if (count++ >= MAX_NAMES_LISTED) {
          node.put("attributeDefNamesTruncated", true);
          break;
        }
        namesNode.add(attributeDefNameName);
      }
      node.set("attributeDefNames", namesNode);
    }
    node.put("assignmentCount", this.assignmentCount);
    node.put("valueCount", this.valueCount);
    node.put("assignmentsOnAssignmentsCount", this.assignmentsOnAssignmentsCount);
    if (includeAttributeDefNames) {
      node.put("assignmentsOnAttributeDefCount", this.assignmentsOnAttributeDefCount);
    }
    return node;
  }
}
