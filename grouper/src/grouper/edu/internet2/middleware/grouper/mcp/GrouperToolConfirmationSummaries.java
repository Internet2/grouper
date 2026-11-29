/**
 * @author shilen
 * $Id$
 */
package edu.internet2.middleware.grouper.mcp;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;

import com.fasterxml.jackson.databind.JsonNode;

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupFinder;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.abac.GrouperAbacScriptedGroup;
import edu.internet2.middleware.grouper.privs.PrivilegeHelper;
import edu.internet2.middleware.grouper.ws.mcp.GrouperMcpAttributeDefAction;
import edu.internet2.middleware.grouper.ws.mcp.GrouperMcpAttributeDefDelete;
import edu.internet2.middleware.grouper.ws.mcp.GrouperMcpAttributeDefNameDelete;

/**
 * what a user is shown before a write tool runs.  built by code from the arguments, never by the
 * model, so what the user approves is what is about to happen.
 *
 * <p>each summary is a plain headline for the arguments that decide what the call does, read the
 * same way the tool reads them, so that for example a privilege call without "allowed" reads as a
 * revoke, because that is what it does.  every other argument the call was given is listed after
 * the headline, so nothing that affects the call is left out, including arguments a tool gains
 * after this was written.  an institutional tool's inputs, which can be many, follow on lines of
 * their own, one per input.</p>
 *
 * <p>a scripted group's summary also shows the script it replaces and how many members stay, read
 * from the group in the caller's session, and only when the caller may edit the group's script.
 * with no session it is left out.</p>
 */
public class GrouperToolConfirmationSummaries {

  /**
   * @param arguments group_add_member arguments
   * @return the summary
   */
  public static String groupAddMember(JsonNode arguments) {

    String target = membershipTarget(arguments);
    String subjects = subjects(arguments);

    String headline = null;
    if (argumentBoolean(arguments, "replaceAllExisting")) {
      headline = "Replace ALL existing members of " + target + " with " + subjects;
    } else {
      headline = "Add " + subjects + " to " + target;
    }

    return withOtherArguments(headline, arguments, "groupName", "fieldName", "subjects", "replaceAllExisting");
  }

  /**
   * @param arguments group_remove_member arguments
   * @return the summary
   */
  public static String groupRemoveMember(JsonNode arguments) {
    String headline = "Remove " + subjects(arguments) + " from " + membershipTarget(arguments);
    return withOtherArguments(headline, arguments, "groupName", "fieldName", "subjects");
  }

  /**
   * @param arguments group_delete arguments
   * @return the summary
   */
  public static String groupDelete(JsonNode arguments) {
    String headline = "Delete group " + quote(argumentText(arguments, "groupName"));
    return withOtherArguments(headline, arguments, "groupName");
  }

  /**
   * @param arguments folder_delete arguments
   * @return the summary
   */
  public static String folderDelete(JsonNode arguments) {
    String headline = "Delete folder " + quote(argumentText(arguments, "stemName"));
    return withOtherArguments(headline, arguments, "stemName");
  }

  /**
   * @param arguments folder_save arguments
   * @return the summary
   */
  public static String folderSave(JsonNode arguments) {

    String action = argumentText(arguments, "action");
    String folder = quote(argumentText(arguments, "stemName"));

    String headline = null;
    if (StringUtils.equals("createFolder", action)) {
      headline = "Create folder " + folder;
    } else if (StringUtils.equals("createOrUpdateFolder", action)) {
      headline = "Create or update folder " + folder;
    } else if (StringUtils.equals("updateFolderPart", action)) {
      headline = "Update folder " + folder;
    } else {
      headline = "Change folder " + folder + " with action " + quote(action);
    }

    return withOtherArguments(headline, arguments, "action", "stemName");
  }

  /**
   * @param arguments attribute_def_save arguments
   * @return the summary
   */
  public static String attributeDefSave(JsonNode arguments) {

    String action = argumentText(arguments, "action");
    String attributeDef = quote(argumentText(arguments, "attributeDefName"));

    String headline = null;
    if (Strings.CS.equals("createAttributeDef", action)) {
      headline = "Create attribute definition " + attributeDef;
    } else if (Strings.CS.equals("createOrUpdateAttributeDef", action)) {
      headline = "Create or update attribute definition " + attributeDef;
    } else if (Strings.CS.equals("updateAttributeDefPart", action)) {
      headline = "Update attribute definition " + attributeDef;
    } else {
      headline = "Change attribute definition " + attributeDef + " with action " + quote(action);
    }

    return withOtherArguments(headline, arguments, "action", "attributeDefName");
  }

  /**
   * @param arguments attribute_def_action arguments, not get
   * @return the summary
   */
  public static String attributeDefAction(JsonNode arguments) {
    String action = argumentText(arguments, "action");
    String attributeDef = quote(argumentText(arguments, "attributeDefName"));
    String actionName = quote(argumentText(arguments, "actionName"));
    String impliedActionName = quote(argumentText(arguments, "impliedActionName"));

    String headline = null;
    if (Strings.CS.equals("addAction", action)) {
      headline = "Add action " + actionName + " to attribute definition " + attributeDef;
    } else if (Strings.CS.equals("removeAction", action)) {
      headline = "Remove action " + actionName + " from attribute definition " + attributeDef
          + (argumentBoolean(arguments, GrouperMcpAttributeDefAction.ALSO_DELETE_ARGUMENT)
              ? ", deleting the assignments which use it" : ", only if no assignment uses it");
    } else if (Strings.CS.equals("addImplication", action)) {
      headline = "On attribute definition " + attributeDef + ", make action " + actionName
          + " imply action " + impliedActionName;
    } else if (Strings.CS.equals("removeImplication", action)) {
      headline = "On attribute definition " + attributeDef + ", stop action " + actionName
          + " implying action " + impliedActionName;
    } else {
      headline = "Change the actions of attribute definition " + attributeDef + " with action " + quote(action);
    }
    return withOtherArguments(headline, arguments, "action", "attributeDefName", "actionName",
        "impliedActionName", GrouperMcpAttributeDefAction.ALSO_DELETE_ARGUMENT);
  }

  /**
   * @param arguments attribute_def_scope arguments, not get
   * @return the summary
   */
  public static String attributeDefScope(JsonNode arguments) {
    String action = argumentText(arguments, "action");
    String attributeDef = quote(argumentText(arguments, "attributeDefName"));
    String scope = StringUtils.isBlank(argumentText(arguments, "scopeId"))
        ? quote(argumentText(arguments, "scopeType")) + " " + quote(argumentText(arguments, "value"))
        : "with id " + quote(argumentText(arguments, "scopeId"));

    String headline = null;
    if (Strings.CS.equals("addScope", action)) {
      headline = "Add scope " + scope + " to attribute definition " + attributeDef
          + ", which limits where its attributes can be assigned";
    } else if (Strings.CS.equals("removeScope", action)) {
      headline = "Remove scope " + scope + " from attribute definition " + attributeDef;
    } else {
      headline = "Change the scopes of attribute definition " + attributeDef + " with action " + quote(action);
    }
    return withOtherArguments(headline, arguments, "action", "attributeDefName", "scopeType", "value", "scopeId");
  }

  /**
   * @param arguments attribute_def_name_implication arguments, not get
   * @return the summary
   */
  public static String attributeDefNameImplication(JsonNode arguments) {
    String action = argumentText(arguments, "action");
    String name = quote(argumentText(arguments, "attributeDefNameName"));
    String impliedName = quote(argumentText(arguments, "impliedAttributeDefNameName"));

    String headline = null;
    if (Strings.CS.equals("addImplication", action)) {
      headline = "Make attribute name " + name + " imply " + impliedName
          + ", so whoever is assigned the first also has the second";
    } else if (Strings.CS.equals("removeImplication", action)) {
      headline = "Stop attribute name " + name + " implying " + impliedName;
    } else {
      headline = "Change what attribute name " + name + " implies with action " + quote(action);
    }
    return withOtherArguments(headline, arguments, "action", "attributeDefNameName", "impliedAttributeDefNameName");
  }

  /**
   * @param arguments attribute_def_delete arguments
   * @return the summary
   */
  public static String attributeDefDelete(JsonNode arguments) {
    String attributeDefName = argumentText(arguments, "attributeDefName");
    String headline = attributeDelete("attribute definition", attributeDefName,
        argumentBoolean(arguments, GrouperMcpAttributeDefDelete.ALSO_DELETE_ARGUMENT),
        "its attribute names and their assignments",
        GrouperMcpAttributeDefDelete.alsoDeletedForConfirmation(attributeDefName));
    return withOtherArguments(headline, arguments, "attributeDefName",
        GrouperMcpAttributeDefDelete.ALSO_DELETE_ARGUMENT);
  }

  /**
   * @param arguments attribute_def_name_delete arguments
   * @return the summary
   */
  public static String attributeDefNameDelete(JsonNode arguments) {
    String attributeDefNameName = argumentText(arguments, "attributeDefNameName");
    String headline = attributeDelete("attribute name", attributeDefNameName,
        argumentBoolean(arguments, GrouperMcpAttributeDefNameDelete.ALSO_DELETE_ARGUMENT),
        "its assignments",
        GrouperMcpAttributeDefNameDelete.alsoDeletedForConfirmation(attributeDefNameName));
    return withOtherArguments(headline, arguments, "attributeDefNameName",
        GrouperMcpAttributeDefNameDelete.ALSO_DELETE_ARGUMENT);
  }

  /**
   * @param what "attribute definition" or "attribute name"
   * @param name its name from the arguments
   * @param alsoDelete whether the call may delete what depends on it
   * @param dependents what depends on it, in words
   * @param alsoDeleted what would go with it now, or null if not known to this caller
   * @return the headline
   */
  private static String attributeDelete(String what, String name, boolean alsoDelete,
      String dependents, String alsoDeleted) {
    StringBuilder headline = new StringBuilder("Permanently delete " + what + " " + quote(name));
    headline.append(alsoDelete ? ", together with " + dependents : ", only if nothing depends on it");
    if (alsoDeleted != null) {
      headline.append(" (now: ").append(alsoDeleted).append(")");
    }
    return headline.toString();
  }

  /**
   * @param arguments attribute_def_name_save arguments
   * @return the summary
   */
  public static String attributeDefNameSave(JsonNode arguments) {

    String action = argumentText(arguments, "action");
    String attributeDefName = quote(argumentText(arguments, "attributeDefNameName"));

    String headline = null;
    if (Strings.CS.equals("createAttributeDefName", action)) {
      headline = "Create attribute name " + attributeDefName;
    } else if (Strings.CS.equals("createOrUpdateAttributeDefName", action)) {
      headline = "Create or update attribute name " + attributeDefName;
    } else if (Strings.CS.equals("updateAttributeDefNamePart", action)) {
      headline = "Update attribute name " + attributeDefName;
    } else {
      headline = "Change attribute name " + attributeDefName + " with action " + quote(action);
    }

    return withOtherArguments(headline, arguments, "action", "attributeDefNameName");
  }

  /**
   * @param arguments privilege_assign arguments
   * @return the summary
   */
  public static String privilegeAssign(JsonNode arguments) {

    String groupName = argumentText(arguments, "groupName");
    String stemName = argumentText(arguments, "stemName");
    String attributeDefName = argumentText(arguments, "attributeDefName");

    // every target given is named, so a call naming more than one (which the tool refuses) cannot
    // read as if it were about only one of them
    List<String> targets = new ArrayList<String>();
    if (!StringUtils.isBlank(groupName)) {
      targets.add("group " + quote(groupName));
    }
    if (!StringUtils.isBlank(stemName)) {
      targets.add("folder " + quote(stemName));
    }
    if (!StringUtils.isBlank(attributeDefName)) {
      targets.add("attribute definition " + quote(attributeDefName));
    }
    String on = targets.size() == 0 ? "group " + quote(groupName) : StringUtils.join(targets, " and ");

    String subject = subject(argumentText(arguments, "subjectIdOrIdentifier"),
        argumentText(arguments, "sourceId"), argumentText(arguments, "subjectIdType"));

    // access for a group privilege, naming for a folder one, attrDef for an attribute definition
    // one.  part of the headline rather than an extra, since it is an ordinary argument of the tool.
    // the real values are shown as words; anything else the model wrote, even blank, is quoted, so
    // it is neither hidden nor able to read as part of the sentence
    String privilegeType = argumentText(arguments, "privilegeType");
    String privilegeTypeText = "";
    if (Strings.CS.equals("access", privilegeType) || Strings.CS.equals("naming", privilegeType)
        || Strings.CS.equals("attrDef", privilegeType)) {
      privilegeTypeText = " " + privilegeType;
    } else if (privilegeType != null) {
      privilegeTypeText = " " + quote(privilegeType);
    }
    String privilege = quote(argumentText(arguments, "privilegeName")) + privilegeTypeText + " privilege";

    // the tool revokes unless allowed is true, so a missing allowed is a revoke
    String headline = null;
    if (argumentBoolean(arguments, "allowed")) {
      headline = "Grant the " + privilege + " on " + on + " to " + subject;
    } else {
      headline = "Revoke the " + privilege + " on " + on + " from " + subject;
    }

    return withOtherArguments(headline, arguments, "groupName", "stemName", "attributeDefName",
        "subjectIdOrIdentifier", "sourceId", "subjectIdType", "privilegeName", "privilegeType", "allowed");
  }

  /**
   * @param arguments group_save arguments
   * @return the summary
   */
  public static String groupSave(JsonNode arguments) {

    String action = argumentText(arguments, "action");
    String group = quote(argumentText(arguments, "groupName"));

    String headline = null;
    if (StringUtils.equals("createGroup", action)) {
      headline = "Create group " + group;
    } else if (StringUtils.equals("createOrUpdateGroup", action)) {
      headline = "Create or update group " + group;
    } else if (StringUtils.equals("updateGroupPart", action)) {
      headline = "Update group " + group;
    } else if (StringUtils.equals("renameGroup", action)) {
      headline = "Rename group " + group;
    } else if (Strings.CS.equals("moveGroup", action)) {
      // the folder is part of the headline, so it is left out of the arguments listed after it
      return withOtherArguments("Move group " + group + " to folder "
          + quote(argumentText(arguments, "newFolderName")), arguments, "action", "groupName",
          "newFolderName");
    } else if (StringUtils.equals("addGroupType", action)) {
      headline = "Add a group type to group " + group;
    } else if (StringUtils.equals("removeGroupType", action)) {
      headline = "Remove a group type from group " + group;
    } else if (StringUtils.equals("addComposite", action)) {
      headline = "Make group " + group + " a composite";
    } else if (StringUtils.equals("updateComposite", action)) {
      headline = "Change the composite of group " + group;
    } else if (StringUtils.equals("removeComposite", action)) {
      headline = "Remove the composite from group " + group;
    } else if (StringUtils.equals("addEligibilityRequirement", action)) {
      headline = "Add an eligibility requirement to group " + group;
    } else if (StringUtils.equals("removeEligibilityRequirement", action)) {
      headline = "Remove an eligibility requirement from group " + group;
    } else if (StringUtils.equals("addProvisioner", action)) {
      headline = "Add a provisioner to group " + group;
    } else if (StringUtils.equals("removeProvisioner", action)) {
      headline = "Remove a provisioner from group " + group;
    } else if (Strings.CS.equals("setJexlScript", action)) {
      return GrouperToolConfirmation.joinLines(groupSaveSetJexlScriptLines(arguments));
    } else if (Strings.CS.equals("removeJexlScript", action)) {
      // whether it is a scripted group and how many members stay, if the user may see the group's
      // script settings
      Group scriptedGroup = groupWhoseScriptCanBeEdited(argumentText(arguments, "groupName"));
      group = scriptedGroupName(arguments, scriptedGroup);
      // by the marker, as the tool decides, not by whether there is a script
      if (scriptedGroup == null) {
        // not known whether it is one, since the user may not see the group's script settings
        headline = "Update group " + group + " to be a regular group, if it is a scripted group.  Its "
            + "current members stay as direct members";
      } else if (!GrouperAbacScriptedGroup.internal_isScriptedGroup(scriptedGroup)) {
        headline = "Group " + group + " is not a scripted group, so nothing changes";
      } else {
        headline = "Update scripted group " + group + " to be a regular group.  Its "
            + GrouperAbacScriptedGroup.internal_retrieveImmediateMemberCount(scriptedGroup)
            + " current members stay as direct members";
      }
    } else {
      headline = "Change group " + group + " with action " + quote(action);
    }

    return withOtherArguments(headline, arguments, "action", "groupName");
  }

  /**
   * group_save's confirmation: the summary, which for setJexlScript is made of lines, so the
   * approval screen can show its scripts in code blocks
   * @param arguments group_save arguments
   * @return the confirmation
   */
  public static GrouperToolConfirmation groupSaveConfirmation(JsonNode arguments) {
    if (Strings.CS.equals("setJexlScript", argumentText(arguments, "action"))) {
      return new GrouperToolConfirmation(groupSaveSetJexlScriptLines(arguments));
    }
    return new GrouperToolConfirmation(groupSave(arguments));
  }

  /**
   * the script is what decides the members, so it gets a line of its own, and a change shows the
   * script being replaced as well, since a small edit can add or remove many people.  the summary
   * is these lines joined with new lines, and the screen shows the scripts in code blocks
   * @param arguments group_save arguments with action setJexlScript
   * @return the lines
   */
  private static List<GrouperToolConfirmation.Line> groupSaveSetJexlScriptLines(JsonNode arguments) {

    // the tool reads a JSON null script as not given, and refuses the call
    JsonNode scriptNode = arguments == null ? null : arguments.get("script");
    GrouperToolConfirmation.Line script = scriptLine(scriptNode == null || scriptNode.isNull() ? null : scriptNode.asText());

    // only for a user who may edit the script, the same check the tool makes, so this shows nobody
    // a script they could not see in the UI
    Group scriptedGroup = groupWhoseScriptCanBeEdited(argumentText(arguments, "groupName"));
    String currentScript = scriptedGroup == null ? null : GrouperAbacScriptedGroup.internal_retrieveScript(scriptedGroup);
    String group = scriptedGroupName(arguments, scriptedGroup);

    List<GrouperToolConfirmation.Line> lines = new ArrayList<GrouperToolConfirmation.Line>();

    // whether it is a scripted group is decided by the marker, as removeJexlScript decides it, so a
    // group with the marker but no script is not told it is being made one
    if (scriptedGroup == null) {
      lines.add(new GrouperToolConfirmation.Line("Update the script of group " + group + " to:", false));
    } else if (!GrouperAbacScriptedGroup.internal_isScriptedGroup(scriptedGroup)) {
      lines.add(new GrouperToolConfirmation.Line("Update group " + group + " to be a scripted group, with script:", false));
    } else if (currentScript == null) {
      lines.add(new GrouperToolConfirmation.Line("Update the script of scripted group " + group + " to:", false));
    } else {
      lines.add(new GrouperToolConfirmation.Line("Update the script of scripted group " + group + " from:", false));
      lines.add(scriptLine(currentScript));
      lines.add(new GrouperToolConfirmation.Line("to:", false));
    }
    lines.add(script);

    // the tool refuses a composite and a group with another loader, so the approval does not promise
    // member changes which will not happen.  said only to a user who may edit the script, as above
    String outcome = null;
    String otherLoaderType = scriptedGroup == null ? null : GrouperAbacScriptedGroup.internal_retrieveOtherLoaderType(scriptedGroup);
    if (otherLoaderType != null) {
      outcome = "This will be refused: the group has a " + otherLoaderType;
    } else if (scriptedGroup != null && scriptedGroup.isHasComposite()) {
      outcome = "This will be refused: the group is a composite";
    } else {
      outcome = "Within about a minute, people the script selects are added, and direct members it "
          + "doesn't select are removed";
    }
    lines.add(new GrouperToolConfirmation.Line(
        withOtherArguments(outcome, arguments, "action", "groupName", "script"), false));

    return lines;
  }

  /**
   * the finder also matches a name the group used to have, and the tool acts on the group it finds,
   * so the user is shown the name it has now
   * @param arguments group_save arguments
   * @param scriptedGroup the group found, or null
   * @return the group's name, quoted, with the name given if that is different
   */
  private static String scriptedGroupName(JsonNode arguments, Group scriptedGroup) {
    String groupName = argumentText(arguments, "groupName");
    if (scriptedGroup == null || Strings.CS.equals(scriptedGroup.getName(), groupName)) {
      return quote(groupName);
    }
    return quote(scriptedGroup.getName()) + " (given as " + quote(groupName) + ")";
  }

  /**
   * @param groupName a group name from the arguments
   * @return the group, if there is a session to look it up in and its user may edit its script,
   * otherwise null
   */
  private static Group groupWhoseScriptCanBeEdited(String groupName) {
    GrouperSession grouperSession = GrouperSession.staticGrouperSession(false);
    if (grouperSession == null || StringUtils.isBlank(groupName)) {
      return null;
    }
    Group group = GroupFinder.findByName(grouperSession, groupName, false);
    if (group == null || !PrivilegeHelper.canEditAbacLoader(grouperSession.getSubject(), group)) {
      return null;
    }
    return group;
  }

  /**
   * @param arguments attribute_assignment_save arguments
   * @return the summary
   */
  public static String attributeAssignmentSave(JsonNode arguments) {
    // which owner applies depends on attributeAssignType, so the owners are listed as given rather
    // than one being picked here.  left out, the tool picks the operation the way it says here
    String operation = argumentText(arguments, "attributeAssignOperation");
    String operationText = StringUtils.isBlank(operation)
        ? "assign_attr (the default, or add_attr if the attribute can be assigned more than once)"
        : quote(operation);
    String headline = "Change attribute assignments: " + operationText
        + " attribute " + quote(argumentText(arguments, "attributeDefNameName"));
    return withOtherArguments(headline, arguments, "attributeAssignOperation", "attributeDefNameName");
  }

  /**
   * @param arguments recipe arguments with action update
   * @return the summary
   */
  public static String recipeUpdate(JsonNode arguments) {
    String headline = "Update recipe " + quote(argumentText(arguments, "name"))
        + ", which changes guidance for everybody who uses it";
    return withOtherArguments(headline, arguments, "action", "name");
  }

  /**
   * @param arguments institutional_tools arguments running a template which is not readonly
   * @return the summary
   */
  public static String institutionalToolExecute(JsonNode arguments) {
    // the owner and the inputs are what the script acts on, and are listed after the headline
    String headline = "Run institutional tool " + quote(argumentText(arguments, "configId"))
        + ", a script which can make changes";

    // a template can have many inputs, which run together unreadably on one line, so each goes on
    // a line of its own, in the order the model gave them.  a value cannot start a line of its own,
    // since escape shows a new line in it as \n.  anything other than an object of inputs is
    // listed with the other arguments as before
    JsonNode inputs = arguments == null ? null : arguments.get("inputs");
    if (inputs == null || !inputs.isObject() || inputs.size() == 0) {
      return withOtherArguments(headline, arguments, "action", "configId");
    }

    StringBuilder result = new StringBuilder(
        withOtherArguments(headline, arguments, "action", "configId", "inputs"));
    result.append("\ninputs:");
    Iterator<String> fieldNames = inputs.fieldNames();
    while (fieldNames.hasNext()) {
      String fieldName = fieldNames.next();
      result.append("\n").append(argumentName(fieldName)).append(": ")
        .append(argumentValue(inputs.get(fieldName)));
    }
    return result.toString();
  }

  /**
   * @param arguments admin_daemon_job_run arguments
   * @return the summary
   */
  public static String adminDaemonJobRun(JsonNode arguments) {
    String headline = "Run daemon job " + quote(argumentText(arguments, "jobName")) + " now";
    return withOtherArguments(headline, arguments, "jobName");
  }

  /**
   * @param arguments membership tool arguments
   * @return which list of which group, e.g. group 'a:b', or the 'updaters' list of group 'a:b'
   */
  private static String membershipTarget(JsonNode arguments) {
    String group = "group " + quote(argumentText(arguments, "groupName"));
    String fieldName = argumentText(arguments, "fieldName");
    if (StringUtils.isBlank(fieldName) || StringUtils.equals("members", fieldName)) {
      return group;
    }
    // a field other than members is a privilege list, so this grants or removes a privilege
    return "the " + quote(fieldName) + " list of " + group;
  }

  /**
   * @param arguments tool arguments with a subjects array
   * @return the subjects, e.g. 2 subjects: 'jsmith', 'jdoe' (source 'ldap')
   */
  private static String subjects(JsonNode arguments) {

    JsonNode subjects = arguments == null ? null : arguments.get("subjects");

    if (subjects == null || !subjects.isArray()) {
      return "subjects " + (subjects == null ? "(not given)" : escape(subjects.toString(), false));
    }

    StringBuilder result = new StringBuilder();
    result.append(subjects.size()).append(subjects.size() == 1 ? " subject: " : " subjects: ");
    for (int i = 0; i < subjects.size(); i++) {
      if (i > 0) {
        result.append(", ");
      }
      JsonNode subjectNode = subjects.get(i);
      if (!subjectNode.isObject()) {
        result.append(escape(subjectNode.toString(), false));
        continue;
      }
      result.append(subject(argumentText(subjectNode, "subjectIdOrIdentifier"),
          argumentText(subjectNode, "sourceId"), argumentText(subjectNode, "subjectIdType")));

      // anything else on a subject is shown too
      String otherFields = otherArguments(subjectNode, toSet("subjectIdOrIdentifier", "sourceId", "subjectIdType"));
      if (otherFields != null) {
        result.append(" (also given: ").append(otherFields).append(")");
      }
    }
    return result.toString();
  }

  /**
   * @param subjectIdOrIdentifier id or identifier
   * @param sourceId source, may be null
   * @param subjectIdType how to read the id, may be null
   * @return e.g. 'jsmith' (source 'ldap')
   */
  private static String subject(String subjectIdOrIdentifier, String sourceId, String subjectIdType) {
    StringBuilder result = new StringBuilder(quote(subjectIdOrIdentifier));
    if (!StringUtils.isBlank(sourceId) || !StringUtils.isBlank(subjectIdType)) {
      result.append(" (");
      if (!StringUtils.isBlank(sourceId)) {
        result.append("source ").append(quote(sourceId));
      }
      if (!StringUtils.isBlank(subjectIdType)) {
        if (!StringUtils.isBlank(sourceId)) {
          result.append(", ");
        }
        result.append("as ").append(quote(subjectIdType));
      }
      result.append(")");
    }
    return result.toString();
  }

  /**
   * @param headline what the call does
   * @param arguments all the arguments
   * @param coveredNames arguments the headline already shows
   * @return the headline, then every other argument, labelled so they read as arguments and not
   * as part of the headline
   */
  static String withOtherArguments(String headline, JsonNode arguments, String... coveredNames) {
    String otherArguments = otherArguments(arguments, toSet(coveredNames));
    if (otherArguments == null) {
      return headline;
    }
    return headline + " (also given: " + otherArguments + ")";
  }

  /**
   * @param arguments an object
   * @param coveredNames fields to leave out
   * @return the other fields as name: value, or null if there are none
   */
  private static String otherArguments(JsonNode arguments, Set<String> coveredNames) {

    if (arguments == null || !arguments.isObject()) {
      return null;
    }

    StringBuilder result = new StringBuilder();
    Iterator<String> fieldNames = arguments.fieldNames();
    while (fieldNames.hasNext()) {
      String fieldName = fieldNames.next();
      if (coveredNames.contains(fieldName)) {
        continue;
      }
      if (result.length() > 0) {
        result.append(", ");
      }
      result.append(argumentName(fieldName)).append(": ").append(argumentValue(arguments.get(fieldName)));
    }

    return result.length() == 0 ? null : result.toString();
  }

  /**
   * @param value an argument's value
   * @return text in quotes, anything else as JSON, escaped either way
   */
  private static String argumentValue(JsonNode value) {
    return value.isTextual() ? quote(value.asText()) : escape(value.toString(), false);
  }

  /**
   * read a text argument the way the tools do.
   *
   * <p>this deliberately does not skip an explicit json null, even though
   * GrouperUtil.jsonJacksonGetString does.  the tools read their arguments as
   * arguments.has(x) ? arguments.get(x).asText() : null, and asText() on a json null is the string
   * "null", so a null stemName makes the tool act on a folder named "null".  the summary has to say
   * folder 'null' because that is what will run.  having the summary alone report "not given" would
   * let a user approve "on no folder" and get the privilege granted on a folder named "null".
   * the fix for the whole class of problem is to make the tools treat an explicit null as not given,
   * which is a change across every tool, not something to patch here.</p>
   *
   * @param arguments the arguments
   * @param name the argument
   * @return the text, or null if not given
   */
  private static String argumentText(JsonNode arguments, String name) {
    if (arguments == null || !arguments.has(name)) {
      return null;
    }
    return arguments.get(name).asText();
  }

  /**
   * read a boolean argument the way the tools do: true only if given and true
   * @param arguments the arguments
   * @param name the argument
   * @return the value
   */
  private static boolean argumentBoolean(JsonNode arguments, String name) {
    return arguments != null && arguments.has(name) && arguments.get(name).asBoolean(false);
  }

  /**
   * @param value a value from the arguments
   * @return it in quotes, escaped, or (not given)
   */
  private static String quote(String value) {
    if (value == null) {
      return "(not given)";
    }
    return "'" + escape(value, true) + "'";
  }

  /**
   * a JEXL script as a line of the summary.  in the summary it is between backticks rather than
   * single quotes: scripts are full of single quotes around group names, which quote() would show as
   * \' everywhere.  a script almost never has a backtick, so the backtick and the backslash are
   * escaped, which still keeps the model from closing the script early.
   *
   * <p>each \r and each \n is shown as a space, because that is how Grouper runs the script:
   * GrouperLoaderJexlScriptFullSync.analyzeJexlScript replaces each of them with a space before
   * parsing, so a // comment runs to the end of the whole script, not the end of its line.  showing
   * the script's lines would make code after a comment look live when it is not.  if analyzeJexlScript
   * ever keeps line breaks, show them here too.  every other control or invisible character, other
   * line separators included, is shown the way escape shows it</p>
   * @param script the script, may be null
   * @return a code line with the script escaped, or a line saying it was not given
   */
  private static GrouperToolConfirmation.Line scriptLine(String script) {
    if (script == null) {
      return new GrouperToolConfirmation.Line("(not given)", false);
    }
    StringBuilder result = new StringBuilder(script.length());
    int i = 0;
    while (i < script.length()) {
      int codePoint = script.codePointAt(i);
      int charCount = Character.charCount(codePoint);
      if (codePoint == '`' || codePoint == '\\') {
        result.append('\\').append((char)codePoint);
      } else if (codePoint == '\n' || codePoint == '\r') {
        // each one a space, exactly as analyzeJexlScript does, so \r\n is two
        result.append(' ');
      } else {
        // escape() leaves quotes alone when told to, and shows the rest as it always does
        result.append(escape(script.substring(i, i + charCount), false));
      }
      i += charCount;
    }
    return new GrouperToolConfirmation.Line(result.toString(), true);
  }

  /**
   * @param name an argument name
   * @return the name as is if it is a plain identifier, otherwise quoted and escaped
   */
  private static String argumentName(String name) {
    if (StringUtils.isEmpty(name)) {
      return quote(name);
    }
    for (int i = 0; i < name.length(); i++) {
      char c = name.charAt(i);
      boolean plain = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_';
      if (!plain) {
        return quote(name);
      }
    }
    return name;
  }

  /**
   * make text from the model safe to show inside a summary.  the model writes the arguments, and
   * one steered by something it read could otherwise use them to make the summary say something
   * other than what the call does: close a quote early and carry on in what looks like the
   * summary's own words, start what looks like a new line, or visually reorder the text with
   * invisible direction marks.  so quotes and backslashes are escaped, and control characters,
   * line and paragraph separators and invisible formatting characters are shown as \\uXXXX.
   * characters are checked whole, not per UTF-16 unit, so an invisible character above U+FFFF,
   * such as the Unicode tag characters used to hide text, is caught too and shown as its two
   * surrogate halves
   * @param text the text
   * @param escapeQuotes true for text shown inside single quotes, false for JSON, which already
   * escapes its own quotes
   * @return the escaped text
   */
  public static String escape(String text, boolean escapeQuotes) {
    StringBuilder result = new StringBuilder(text.length());
    int i = 0;
    while (i < text.length()) {
      int codePoint = text.codePointAt(i);
      int charCount = Character.charCount(codePoint);
      if (escapeQuotes && (codePoint == '\'' || codePoint == '\\')) {
        result.append('\\').append((char)codePoint);
      } else if (escapeQuotes && codePoint == '\n') {
        result.append("\\n");
      } else if (isHiddenOrControl(codePoint)) {
        for (int j = i; j < i + charCount; j++) {
          result.append(String.format("\\u%04x", (int)text.charAt(j)));
        }
      } else {
        result.append(text, i, i + charCount);
      }
      i += charCount;
    }
    return result.toString();
  }

  /**
   * @param codePoint a character
   * @return true if it is a control character, a line or paragraph separator, or an invisible
   * formatting character
   */
  private static boolean isHiddenOrControl(int codePoint) {
    int type = Character.getType(codePoint);
    // a surrogate here is one without its other half, which is not a character at all
    return Character.isISOControl(codePoint) || type == Character.FORMAT
        || type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR
        || type == Character.SURROGATE;
  }

  /**
   * @param values names
   * @return them as a set
   */
  private static Set<String> toSet(String... values) {
    Set<String> result = new HashSet<String>();
    for (String value : values) {
      result.add(value);
    }
    return result;
  }

}
