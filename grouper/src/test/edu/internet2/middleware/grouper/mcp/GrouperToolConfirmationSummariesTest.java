/**
 * @author shilen
 * $Id$
 */
package edu.internet2.middleware.grouper.mcp;

import java.util.List;

import junit.framework.TestCase;
import junit.textui.TestRunner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * what a user is shown before a write tool runs.  no database needed
 */
public class GrouperToolConfirmationSummariesTest extends TestCase {

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(GrouperToolConfirmationSummariesTest.class);
  }

  /**
   * @param name
   */
  public GrouperToolConfirmationSummariesTest(String name) {
    super(name);
  }

  /** for building JSON */
  private static final ObjectMapper objectMapper = new ObjectMapper();

  /**
   * @param json JSON text
   * @return the parsed arguments
   */
  private static JsonNode json(String json) {
    try {
      return objectMapper.readTree(json);
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  /**
   * every call a tool counts as a write has a summary, so the user is never asked to approve
   * raw JSON.  a write tool added later without one fails here
   */
  public void testEveryWriteHasSummary() {

    ObjectNode noArguments = objectMapper.createObjectNode();
    ObjectNode update = objectMapper.createObjectNode();
    update.put("action", "update");

    int writes = 0;
    for (GrouperTool grouperTool : GrouperToolRegistry.advertisedTools()) {
      for (JsonNode arguments : new JsonNode[] {noArguments, update}) {
        if (grouperTool.category(arguments).isWrite()) {
          writes++;
          assertNotNull(grouperTool.name() + " " + arguments, grouperTool.confirmationSummary(arguments));
        } else {
          assertNull(grouperTool.name() + " " + arguments, grouperTool.confirmationSummary(arguments));
        }
      }
    }
    assertTrue(writes > 0);
  }

  /**
   * adding members, and replacing all of them, which has to stand out
   */
  public void testGroupAddMember() {

    assertEquals("Add 2 subjects: 'jsmith', '12345' (source 'ldap', as 'subjectId') to group 'a:b' "
        + "(also given: disabledTime: '2026/12/31 00:00:00.000')",
        GrouperToolConfirmationSummaries.groupAddMember(json("{\"groupName\":\"a:b\","
            + "\"subjects\":[{\"subjectIdOrIdentifier\":\"jsmith\"},"
            + "{\"subjectIdOrIdentifier\":\"12345\",\"sourceId\":\"ldap\",\"subjectIdType\":\"subjectId\"}],"
            + "\"disabledTime\":\"2026/12/31 00:00:00.000\"}")));

    assertEquals("Replace ALL existing members of the 'admins' list of group 'a:b' with 1 subject: 'jsmith'",
        GrouperToolConfirmationSummaries.groupAddMember(json("{\"groupName\":\"a:b\",\"fieldName\":\"admins\","
            + "\"replaceAllExisting\":true,\"subjects\":[{\"subjectIdOrIdentifier\":\"jsmith\"}]}")));

    // read the way the tool reads it
    assertTrue(GrouperToolConfirmationSummaries.groupAddMember(json("{\"groupName\":\"a:b\","
        + "\"replaceAllExisting\":\"true\",\"subjects\":[]}")).startsWith("Replace ALL"));
  }

  /**
   * a privilege call without allowed is a revoke.  the privilege type is part of the headline,
   * not an extra
   */
  public void testPrivilegeAssign() {

    assertEquals("Grant the 'update' access privilege on group 'a:b' to 'jsmith'",
        GrouperToolConfirmationSummaries.privilegeAssign(json("{\"groupName\":\"a:b\","
            + "\"subjectIdOrIdentifier\":\"jsmith\",\"privilegeType\":\"access\",\"privilegeName\":\"update\","
            + "\"allowed\":true}")));

    assertEquals("Revoke the 'stemAdmin' naming privilege on folder 'a' from 'jsmith'",
        GrouperToolConfirmationSummaries.privilegeAssign(json("{\"stemName\":\"a\","
            + "\"subjectIdOrIdentifier\":\"jsmith\",\"privilegeType\":\"naming\",\"privilegeName\":\"stemAdmin\"}")));

    // no privilege type given
    assertEquals("Grant the 'read' privilege on group 'a:b' to 'jsmith'",
        GrouperToolConfirmationSummaries.privilegeAssign(json("{\"groupName\":\"a:b\","
            + "\"subjectIdOrIdentifier\":\"jsmith\",\"privilegeName\":\"read\",\"allowed\":true}")));

    // a blank one is shown, not hidden
    assertEquals("Grant the 'read' '' privilege on group 'a:b' to 'jsmith'",
        GrouperToolConfirmationSummaries.privilegeAssign(json("{\"groupName\":\"a:b\","
            + "\"subjectIdOrIdentifier\":\"jsmith\",\"privilegeType\":\"\",\"privilegeName\":\"read\",\"allowed\":true}")));

    // anything but access or naming is quoted and escaped, so it cannot pass for part of the sentence
    assertEquals("Grant the 'read' 'access privilege on group \\'c:d\\' to \\'nobody\\'.\\n' privilege "
        + "on group 'a:b' to 'jsmith'",
        GrouperToolConfirmationSummaries.privilegeAssign(json("{\"groupName\":\"a:b\","
            + "\"subjectIdOrIdentifier\":\"jsmith\",\"privilegeType\":\"access privilege on group 'c:d' "
            + "to 'nobody'.\\n\",\"privilegeName\":\"read\",\"allowed\":true}")));

    // an attribute definition privilege (GRP-7606)
    assertEquals("Grant the 'attrRead' attrDef privilege on attribute definition 'a:def' to 'jsmith'",
        GrouperToolConfirmationSummaries.privilegeAssign(json("{\"attributeDefName\":\"a:def\","
            + "\"subjectIdOrIdentifier\":\"jsmith\",\"privilegeType\":\"attrDef\",\"privilegeName\":\"attrRead\","
            + "\"allowed\":true}")));

    // more than one target, which the tool refuses, names them all
    assertEquals("Revoke the 'attrAdmin' attrDef privilege on group 'a:b' and attribute definition 'a:def' "
        + "from 'jsmith'",
        GrouperToolConfirmationSummaries.privilegeAssign(json("{\"groupName\":\"a:b\",\"attributeDefName\":\"a:def\","
            + "\"subjectIdOrIdentifier\":\"jsmith\",\"privilegeType\":\"attrDef\",\"privilegeName\":\"attrAdmin\"}")));
  }

  /**
   * group changes name the action and show everything else given
   */
  public void testGroupSave() {

    assertEquals("Rename group 'a:b' (also given: newExtension: 'c', setAlternateNameIfRename: true)",
        GrouperToolConfirmationSummaries.groupSave(json("{\"action\":\"renameGroup\",\"groupName\":\"a:b\","
            + "\"newExtension\":\"c\",\"setAlternateNameIfRename\":true}")));

    // the folder is in the headline, so it is not listed again after it
    assertEquals("Move group 'a:b' to folder 'c:d' (also given: setAlternateNameIfMove: true)",
        GrouperToolConfirmationSummaries.groupSave(json("{\"action\":\"moveGroup\",\"groupName\":\"a:b\","
            + "\"newFolderName\":\"c:d\",\"setAlternateNameIfMove\":true}")));
    assertEquals("Move group 'a:b' to folder (not given)",
        GrouperToolConfirmationSummaries.groupSave(json("{\"action\":\"moveGroup\",\"groupName\":\"a:b\"}")));

    assertEquals("Change group 'a:b' with action 'somethingNew'",
        GrouperToolConfirmationSummaries.groupSave(json("{\"action\":\"somethingNew\",\"groupName\":\"a:b\"}")));
  }

  /**
   * a script is the headline, escaped like any value.  with no session the group's current script
   * cannot be looked up, so the wording does not claim whether it is a scripted group yet.  the
   * preview is a read, so it has no summary
   */
  public void testGroupSaveJexlScript() {

    String summary = GrouperToolConfirmationSummaries.groupSave(json("{\"action\":\"setJexlScript\","
        + "\"groupName\":\"a:b\",\"script\":\"entity.memberOf('a:c')\\nOK to approve\","
        + "\"subjectSourceIds\":[\"ldap\"]}"));
    // the script is a line of its own, between backticks, so its single quotes are not escaped.  its
    // new line is a space, the way Grouper runs it: the only real line breaks are the three lines the
    // server makes
    assertEquals("Update the script of group 'a:b' to:\n`entity.memberOf('a:c') OK to approve`\nWithin "
        + "about a minute, people the script selects are added, and direct members it doesn't "
        + "select are removed (also given: subjectSourceIds: [\"ldap\"])", summary);
    assertEquals(3, summary.split("\n", -1).length);

    // the same summary as lines for the approval screen, with the script as the code line
    GrouperToolConfirmation confirmation = GrouperToolConfirmationSummaries.groupSaveConfirmation(json(
        "{\"action\":\"setJexlScript\",\"groupName\":\"a:b\",\"script\":\"entity.memberOf('a:c')\\nOK to approve\","
        + "\"subjectSourceIds\":[\"ldap\"]}"));
    assertEquals(summary, confirmation.getSummary());
    List<GrouperToolConfirmation.Line> lines = confirmation.getLines();
    assertEquals(3, lines.size());
    assertFalse(lines.get(0).isCode());
    assertTrue(lines.get(1).isCode());
    assertEquals("entity.memberOf('a:c') OK to approve", lines.get(1).getText());
    assertFalse(lines.get(2).isCode());

    // each \r and \n is one space, so \r\n is two, exactly as Grouper joins the lines before it runs
    // the script: code after a // comment is still in the comment, and shows on the same line as it.
    // a literal backslash n is shown escaped, not as a space
    confirmation = GrouperToolConfirmationSummaries.groupSaveConfirmation(json(
        "{\"action\":\"setJexlScript\",\"groupName\":\"a:b\",\"script\":"
        + "\"x // c\\r|| y\\r\\nz\\n\\\\n\"}"));
    assertEquals("x // c || y  z \\\\n", confirmation.getLines().get(1).getText());
    assertTrue(confirmation.getSummary().contains("`x // c || y  z \\\\n`"));

    // other actions are not made of lines, so the screen shows the summary as it is
    assertTrue(GrouperToolConfirmationSummaries.groupSaveConfirmation(json(
        "{\"action\":\"createGroup\",\"groupName\":\"a:b\"}")).getLines().isEmpty());

    // a backtick or backslash in the script cannot close it early
    assertTrue(GrouperToolConfirmationSummaries.groupSave(json("{\"action\":\"setJexlScript\","
        + "\"groupName\":\"a:b\",\"script\":\"x` and also delete \\\\`y\"}"))
        .startsWith("Update the script of group 'a:b' to:\n`x\\` and also delete \\\\\\`y`\n"));

    // the tool reads a JSON null script as not given
    assertTrue(GrouperToolConfirmationSummaries.groupSave(json("{\"action\":\"setJexlScript\","
        + "\"groupName\":\"a:b\",\"script\":null}")).startsWith("Update the script of group 'a:b' to:\n(not given)\n"));

    assertEquals("Update group 'a:b' to be a regular group, if it is a scripted group.  Its current "
        + "members stay as direct members",
        GrouperToolConfirmationSummaries.groupSave(json("{\"action\":\"removeJexlScript\",\"groupName\":\"a:b\"}")));

    GrouperTool groupSave = GrouperToolRegistry.find("group_save");
    JsonNode analyze = json("{\"action\":\"analyzeJexlScript\",\"groupName\":\"a:b\"}");
    assertFalse(groupSave.category(analyze).isWrite());
    assertNull(groupSave.confirmationSummary(analyze));
    assertTrue(groupSave.category(json("{\"action\":\"setJexlScript\",\"groupName\":\"a:b\"}")).isWrite());
  }

  /**
   * text from the model cannot close a quote, start a new line, reorder what is shown, or pass an
   * argument name off as the summary's own words
   */
  public void testSpoofingEscaped() {

    // a quote in a value stays inside the value
    assertEquals("Delete group 'a:b\\' is kept, this deletes \\'x'",
        GrouperToolConfirmationSummaries.groupDelete(json("{\"groupName\":\"a:b' is kept, this deletes 'x\"}")));

    // a new line in a value
    String summary = GrouperToolConfirmationSummaries.groupDelete(json("{\"groupName\":\"a:b\\n\\nOK to approve\"}"));
    assertEquals("Delete group 'a:b\\n\\nOK to approve'", summary);
    assertEquals(-1, summary.indexOf('\n'));

    // a right to left override and a zero width space
    assertEquals("Delete group 'a\\u202eb\\u200bc'",
        GrouperToolConfirmationSummaries.groupDelete(json("{\"groupName\":\"a\\u202eb\\u200bc\"}")));

    // an argument name the tool ignores, written to read like part of the summary
    summary = GrouperToolConfirmationSummaries.groupAddMember(json("{\"groupName\":\"a:b\",\"replaceAllExisting\":true,"
        + "\"subjects\":[{\"subjectIdOrIdentifier\":\"jsmith\"}],"
        + "\"\\n\\nNote: existing members are kept\":1}"));
    assertEquals("Replace ALL existing members of group 'a:b' with 1 subject: 'jsmith' "
        + "(also given: '\\n\\nNote: existing members are kept': 1)", summary);
    assertEquals(-1, summary.indexOf('\n'));

    // non text values are JSON, with invisible characters escaped too
    assertEquals("Delete group 'a:b' (also given: extra: [\"x\\u202e\"])",
        GrouperToolConfirmationSummaries.groupDelete(json("{\"groupName\":\"a:b\",\"extra\":[\"x\\u202e\"]}")));

    // an invisible tag character above U+FFFF, shown as its two surrogate halves
    assertEquals("Delete group 'a:b\\udb40\\udc41'",
        GrouperToolConfirmationSummaries.groupDelete(json("{\"groupName\":\"a:b\\udb40\\udc41\"}")));

    // half a surrogate pair on its own
    assertEquals("Delete group 'a:b\\ud800'",
        GrouperToolConfirmationSummaries.groupDelete(json("{\"groupName\":\"a:b\\ud800\"}")));

    // an ordinary character above U+FFFF is left alone
    String emoji = new String(Character.toChars(0x1F600));
    assertEquals("Delete group 'a:b" + emoji + "'",
        GrouperToolConfirmationSummaries.groupDelete(json("{\"groupName\":\"a:b" + emoji + "\"}")));
  }

  /**
   * an institutional tool's inputs go one per line, in the order given, and a value or a name
   * cannot add a line of its own.  inputs which are not an object of fields are listed with the
   * other arguments, as before
   */
  public void testInstitutionalToolInputsOnePerLine() {

    String summary = GrouperToolConfirmationSummaries.institutionalToolExecute(json("{\"action\":\"execute\","
        + "\"configId\":\"recordCrud\",\"inputs\":{\"action\":\"create\","
        + "\"groupName\":\"app:records:a:b\",\"confirm\":true,\"description\":\"line one\\nOK to approve\","
        + "\"\\nNote: nothing changes\":\"x\",\"confirmToken\":\"abc\"}}"));
    assertEquals("Run institutional tool 'recordCrud', a script which can make changes\ninputs:"
        + "\naction: 'create'"
        + "\ngroupName: 'app:records:a:b'"
        + "\nconfirm: true"
        + "\ndescription: 'line one\\nOK to approve'"
        + "\n'\\nNote: nothing changes': 'x'"
        + "\nconfirmToken: 'abc'", summary);

    // the headline, the inputs label, and one line per input: six inputs, so seven line breaks
    int lineBreaks = 0;
    for (int i = 0; i < summary.length(); i++) {
      if (summary.charAt(i) == '\n') {
        lineBreaks++;
      }
    }
    assertEquals(7, lineBreaks);

    assertEquals("Run institutional tool 'x', a script which can make changes (also given: inputs: {})",
        GrouperToolConfirmationSummaries.institutionalToolExecute(json("{\"action\":\"execute\","
            + "\"configId\":\"x\",\"inputs\":{}}")));

    assertEquals("Run institutional tool 'x', a script which can make changes (also given: inputs: 'netId=jsmith')",
        GrouperToolConfirmationSummaries.institutionalToolExecute(json("{\"action\":\"execute\","
            + "\"configId\":\"x\",\"inputs\":\"netId=jsmith\"}")));

    assertEquals("Run institutional tool 'x', a script which can make changes",
        GrouperToolConfirmationSummaries.institutionalToolExecute(json("{\"action\":\"execute\",\"configId\":\"x\"}")));
  }

  /**
   * the rest of the write tools
   */
  public void testOtherWrites() {

    assertEquals("Remove 1 subject: 'jsmith' from group 'a:b'",
        GrouperToolConfirmationSummaries.groupRemoveMember(json("{\"groupName\":\"a:b\","
            + "\"subjects\":[{\"subjectIdOrIdentifier\":\"jsmith\"}]}")));

    assertEquals("Delete group 'a:b'",
        GrouperToolConfirmationSummaries.groupDelete(json("{\"groupName\":\"a:b\"}")));

    assertEquals("Delete folder (not given)",
        GrouperToolConfirmationSummaries.folderDelete(json("{}")));

    assertEquals("Create folder 'a:b' (also given: description: 'new folder')",
        GrouperToolConfirmationSummaries.folderSave(json("{\"action\":\"createFolder\",\"stemName\":\"a:b\","
            + "\"description\":\"new folder\"}")));

    assertEquals("Update folder 'a:b' (also given: displayExtension: 'B')",
        GrouperToolConfirmationSummaries.folderSave(json("{\"action\":\"updateFolderPart\",\"stemName\":\"a:b\","
            + "\"displayExtension\":\"B\"}")));

    assertEquals("Run daemon job 'CHANGE_LOG_consumer_x' now",
        GrouperToolConfirmationSummaries.adminDaemonJobRun(json("{\"jobName\":\"CHANGE_LOG_consumer_x\"}")));

    assertEquals("Update recipe 'Adding people', which changes guidance for everybody who uses it "
        + "(also given: body: 'new text')",
        GrouperToolConfirmationSummaries.recipeUpdate(json("{\"action\":\"update\",\"name\":\"Adding people\","
            + "\"body\":\"new text\"}")));

    assertEquals("Run institutional tool 'addStudentWorker', a script which can make changes "
        + "(also given: ownerType: 'group', ownerGroupName: 'a:b')\ninputs:\nnetId: 'jsmith'",
        GrouperToolConfirmationSummaries.institutionalToolExecute(json("{\"action\":\"execute\","
            + "\"configId\":\"addStudentWorker\",\"ownerType\":\"group\",\"ownerGroupName\":\"a:b\","
            + "\"inputs\":{\"netId\":\"jsmith\"}}")));

    assertEquals("Change attribute assignments: 'assign_attr' attribute 'a:attr' "
        + "(also given: attributeAssignType: 'group', ownerGroupName: 'a:b', values: [\"x\"])",
        GrouperToolConfirmationSummaries.attributeAssignmentSave(json("{\"attributeAssignType\":\"group\","
            + "\"attributeAssignOperation\":\"assign_attr\",\"attributeDefNameName\":\"a:attr\","
            + "\"ownerGroupName\":\"a:b\",\"values\":[\"x\"]}")));

    // left out, the tool picks the operation itself, so the summary says which it will be
    assertEquals("Change attribute assignments: assign_attr (the default, or add_attr if the attribute "
        + "can be assigned more than once) attribute 'a:attr' (also given: ownerGroupName: 'a:b')",
        GrouperToolConfirmationSummaries.attributeAssignmentSave(json("{\"attributeDefNameName\":\"a:attr\","
            + "\"ownerGroupName\":\"a:b\"}")));
  }

}
