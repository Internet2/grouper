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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.audit.GrouperEngineBuiltin;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.helper.SubjectTestHelper;
import edu.internet2.middleware.grouper.hibernate.GrouperContext;
import edu.internet2.middleware.grouper.misc.GrouperVersion;
import edu.internet2.middleware.grouper.misc.SaveMode;
import edu.internet2.middleware.grouper.privs.AccessPrivilege;
import edu.internet2.middleware.grouper.ws.GrouperWsConfig;
import edu.internet2.middleware.grouper.ws.util.GrouperWsVersionUtils;
import edu.internet2.middleware.grouper.ws.util.RestClientSettings;
import junit.textui.TestRunner;

/**
 * GRP-6747: group_get_members, memberships_get and privilege_get return subject attributes when
 * asked (subjectAttributeNames, includeSubjectDetail), and not when not asked.  The test subjects
 * have an email attribute of subjectId@somewhere.someSchool.edu
 *
 * @author shilen
 */
public class GrouperMcpSubjectAttributesTest extends GrouperTest {

  /**
   *
   */
  public GrouperMcpSubjectAttributesTest() {
    //empty
  }

  /**
   * @param name
   */
  public GrouperMcpSubjectAttributesTest(String name) {
    super(name);
  }

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(GrouperMcpSubjectAttributesTest.class);
  }

  /** object mapper */
  private static final ObjectMapper objectMapper = new ObjectMapper();

  /** grouper version */
  private static final GrouperVersion GROUPER_VERSION = GrouperVersion.valueOfIgnoreCase(
      GrouperWsConfig.retrieveConfig().propertyValueString("ws.testing.version"));

  /** test group */
  private static final String GROUP_NAME = "test:mcpSubjectAttributesGroup";

  /**
   * @see junit.framework.TestCase#setUp()
   */
  @Override
  protected void setUp() {
    super.setUp();
    RestClientSettings.resetData();

    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("groups.create.grant.all.read", "false");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("groups.create.grant.all.view", "false");

    GrouperWsVersionUtils.assignCurrentClientVersion(GROUPER_VERSION, new StringBuilder());

    GrouperContext.createNewDefaultContext(GrouperEngineBuiltin.MCP, false, false);
  }

  /**
   * @see junit.framework.TestCase#tearDown()
   */
  @Override
  protected void tearDown() {
    GrouperWsConfig.retrieveConfig().propertiesOverrideMap().remove(GrouperWsConfig.WS_SUBJECT_RESULT_ATTRIBUTE_NAMES);
    super.tearDown();
    GrouperContext.deleteDefaultContext();
  }

  /**
   * group with SUBJ0 and SUBJ1 as members and SUBJ0 as admin
   */
  private void setupGroup() {
    Group group = new GroupSave(GrouperSession.staticGrouperSession())
        .assignSaveMode(SaveMode.INSERT_OR_UPDATE)
        .assignGroupNameToEdit(GROUP_NAME)
        .assignName(GROUP_NAME)
        .assignCreateParentStemsIfNotExist(true).save();
    group.addMember(SubjectTestHelper.SUBJ0);
    group.addMember(SubjectTestHelper.SUBJ1);
    group.grantPriv(SubjectTestHelper.SUBJ0, AccessPrivilege.ADMIN, false);
  }

  /**
   * run a tool as SUBJ0 and return the parsed result
   * @param toolName group_get_members, memberships_get or privilege_get
   * @param arguments the arguments
   * @return the parsed result text
   */
  private JsonNode runAsSubj0(String toolName, ObjectNode arguments) {
    GrouperSession session = GrouperSession.start(SubjectTestHelper.SUBJ0);
    try {
      GrouperMcpAuthUser authUser = new GrouperMcpAuthUser(SubjectTestHelper.SUBJ0);
      ObjectNode result = null;
      if ("group_get_members".equals(toolName)) {
        result = GrouperMcpGetMembersLite.execute(arguments, authUser);
      } else if ("memberships_get".equals(toolName)) {
        result = GrouperMcpGetMemberships.execute(arguments, authUser);
      } else {
        result = GrouperMcpGetGrouperPrivilegesLite.execute(arguments, authUser);
      }
      assertFalse("Expected success, got: " + result.toString(), result.get("isError").asBoolean());
      return objectMapper.readTree(result.get("content").get(0).get("text").asText());
    } catch (Exception e) {
      throw new RuntimeException(e);
    } finally {
      GrouperSession.stopQuietly(session);
    }
  }

  /**
   * each node has the email of its subject in attributes, or no attributes at all
   * @param nodes the subjects, memberships or privileges, each with a subjectId
   * @param expectEmail true if the email should be there
   */
  private static void assertEmails(JsonNode nodes, boolean expectEmail) {
    assertTrue(nodes.isArray());
    assertTrue(nodes.size() > 0);
    for (int i = 0; i < nodes.size(); i++) {
      JsonNode node = nodes.get(i);
      String subjectId = node.get("subjectId").asText();
      if (expectEmail) {
        assertEquals(node.toString(), subjectId + "@somewhere.someSchool.edu",
            node.get("attributes").get("email").asText());
      } else {
        assertNull(node.toString(), node.get("attributes"));
      }
    }
  }

  /**
   * group_get_members returns the email of each member when asked, and nothing extra when not
   */
  public void testGetMembersSubjectAttributes() {
    setupGroup();

    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("groupName", GROUP_NAME);
    assertEmails(runAsSubj0("group_get_members", arguments).get("subjects"), false);

    arguments.putArray("subjectAttributeNames").add("email");
    JsonNode subjects = runAsSubj0("group_get_members", arguments).get("subjects");
    assertEquals(2, subjects.size());
    assertEmails(subjects, true);

    // includeSubjectDetail adds the detail attributes (by default name and description)
    arguments.put("includeSubjectDetail", true);
    subjects = runAsSubj0("group_get_members", arguments).get("subjects");
    assertEmails(subjects, true);
    assertNotNull(subjects.get(0).get("attributes").get("description"));
  }

  /**
   * memberships_get puts the subject name and email on each membership when asked
   */
  public void testGetMembershipsSubjectAttributes() {
    setupGroup();

    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.putArray("groupNames").add(GROUP_NAME);
    JsonNode memberships = runAsSubj0("memberships_get", arguments).get("memberships");
    assertEmails(memberships, false);
    assertNull(memberships.get(0).get("subjectName"));

    arguments.putArray("subjectAttributeNames").add("email");
    memberships = runAsSubj0("memberships_get", arguments).get("memberships");
    assertEquals(2, memberships.size());
    assertEmails(memberships, true);
    for (int i = 0; i < memberships.size(); i++) {
      assertEquals("my name is " + memberships.get(i).get("subjectId").asText(),
          memberships.get(i).get("subjectName").asText());
    }

    // includeSubjectDetail alone adds the configured detail attributes (by default name and description)
    arguments.remove("subjectAttributeNames");
    arguments.put("includeSubjectDetail", true);
    memberships = runAsSubj0("memberships_get", arguments).get("memberships");
    for (int i = 0; i < memberships.size(); i++) {
      assertEquals(memberships.get(i).toString(), "description." + memberships.get(i).get("subjectId").asText(),
          memberships.get(i).get("attributes").get("description").asText());
      assertNull(memberships.get(i).toString(), memberships.get(i).get("attributes").get("email"));
    }
  }

  /**
   * with a WS default attribute configured, the tools still return no attributes unless asked
   */
  public void testWsDefaultAttributesOnlyWhenAsked() {
    setupGroup();
    GrouperWsConfig.retrieveConfig().propertiesOverrideMap().put(
        GrouperWsConfig.WS_SUBJECT_RESULT_ATTRIBUTE_NAMES, "email");

    ObjectNode membersArguments = objectMapper.createObjectNode();
    membersArguments.put("groupName", GROUP_NAME);
    assertEmails(runAsSubj0("group_get_members", membersArguments).get("subjects"), false);

    ObjectNode membershipsArguments = objectMapper.createObjectNode();
    membershipsArguments.putArray("groupNames").add(GROUP_NAME);
    assertEmails(runAsSubj0("memberships_get", membershipsArguments).get("memberships"), false);

    ObjectNode privilegesArguments = objectMapper.createObjectNode();
    privilegesArguments.put("groupName", GROUP_NAME);
    privilegesArguments.put("privilegeType", "access");
    privilegesArguments.put("privilegeName", "admin");
    assertEmails(runAsSubj0("privilege_get", privilegesArguments), false);

    // asking for detail also brings the configured default (email) along
    membersArguments.put("includeSubjectDetail", true);
    assertEmails(runAsSubj0("group_get_members", membersArguments).get("subjects"), true);
    membershipsArguments.put("includeSubjectDetail", true);
    assertEmails(runAsSubj0("memberships_get", membershipsArguments).get("memberships"), true);
    privilegesArguments.put("includeSubjectDetail", true);
    assertEmails(runAsSubj0("privilege_get", privilegesArguments), true);
  }

  /**
   * privilege_get puts the email of the subject on each privilege when asked
   */
  public void testGetPrivilegesSubjectAttributes() {
    setupGroup();

    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("groupName", GROUP_NAME);
    arguments.put("privilegeType", "access");
    arguments.put("privilegeName", "admin");
    assertEmails(runAsSubj0("privilege_get", arguments), false);

    arguments.putArray("subjectAttributeNames").add("email");
    JsonNode privileges = runAsSubj0("privilege_get", arguments);
    assertEmails(privileges, true);
  }

  /**
   * the three tools advertise the attribute parameters
   */
  public void testToolDefinitions() {
    ObjectNode[] toolDefinitions = new ObjectNode[] {
        GrouperMcpGetMembersLite.toolDefinition(),
        GrouperMcpGetMemberships.toolDefinition(),
        GrouperMcpGetGrouperPrivilegesLite.toolDefinition()};
    for (ObjectNode toolDefinition : toolDefinitions) {
      JsonNode properties = toolDefinition.get("inputSchema").get("properties");
      assertNotNull(toolDefinition.get("name").asText(), properties.get("includeSubjectDetail"));
      assertNotNull(toolDefinition.get("name").asText(), properties.get("subjectAttributeNames"));
    }
  }
}
