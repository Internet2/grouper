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
import edu.internet2.middleware.grouper.GroupFinder;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.MembershipSave;
import edu.internet2.middleware.grouper.audit.GrouperEngineBuiltin;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.helper.SubjectTestHelper;
import edu.internet2.middleware.grouper.hibernate.GrouperContext;
import edu.internet2.middleware.grouper.misc.CompositeType;
import edu.internet2.middleware.grouper.misc.GrouperVersion;
import edu.internet2.middleware.grouper.privs.AccessPrivilege;
import edu.internet2.middleware.grouper.ws.GrouperWsConfig;
import edu.internet2.middleware.grouper.ws.util.GrouperWsVersionUtils;
import edu.internet2.middleware.grouper.ws.util.RestClientSettings;
import junit.textui.TestRunner;

/**
 * membership_trace: the response for a nested group and a composite, a privilege trace, and the errors.
 * What a caller is allowed to see is tested in MembershipTraceTest
 *
 * @author shilen
 */
public class GrouperMcpMembershipTraceTest extends GrouperTest {

  /**
   *
   */
  public GrouperMcpMembershipTraceTest() {
    //empty
  }

  /**
   * @param name
   */
  public GrouperMcpMembershipTraceTest(String name) {
    super(name);
  }

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(GrouperMcpMembershipTraceTest.class);
  }

  /** object mapper */
  private static final ObjectMapper objectMapper = new ObjectMapper();

  /** grouper version */
  private static final GrouperVersion GROUPER_VERSION = GrouperVersion.valueOfIgnoreCase(
      GrouperWsConfig.retrieveConfig().propertyValueString("ws.testing.version"));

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

    // staff (SUBJ0) is in dept, appUsers = dept minus contractors, SUBJ1 can read the groups but not contractors
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      // the first run of the consumer starts at the end of the change log, so run it before making changes
      runCompositeMembershipChangeLogConsumer();

      Group staff = new GroupSave(grouperSession).assignName("test:mcpTrace:staff").assignCreateParentStemsIfNotExist(true).save();
      Group dept = new GroupSave(grouperSession).assignName("test:mcpTrace:dept").assignCreateParentStemsIfNotExist(true).save();
      Group contractors = new GroupSave(grouperSession).assignName("test:mcpTrace:contractors").assignCreateParentStemsIfNotExist(true).save();
      Group appUsers = new GroupSave(grouperSession).assignName("test:mcpTrace:appUsers").assignCreateParentStemsIfNotExist(true).save();
      staff.addMember(SubjectTestHelper.SUBJ0);
      // staff is in dept until a date in the future
      new MembershipSave().assignGroup(dept).assignSubject(staff.toSubject())
        .assignImmediateMshipDisabledTime(System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000).save();
      appUsers.addCompositeMember(CompositeType.COMPLEMENT, dept, contractors);
      appUsers.grantPriv(staff.toSubject(), AccessPrivilege.ADMIN, false);
      for (Group group : new Group[] {staff, dept, appUsers}) {
        group.grantPriv(SubjectTestHelper.SUBJ1, AccessPrivilege.READ, false);
      }

      // needs an open session
      runCompositeMembershipChangeLogConsumer();
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * @see junit.framework.TestCase#tearDown()
   */
  @Override
  protected void tearDown() {
    super.tearDown();
    GrouperContext.deleteDefaultContext();
  }

  /**
   * run the tool as root or as SUBJ1
   * @param asRoot true to run as root, false as SUBJ1
   * @param arguments the arguments
   * @return the result
   */
  private ObjectNode run(boolean asRoot, ObjectNode arguments) {
    GrouperSession session = asRoot ? GrouperSession.startRootSession() : GrouperSession.start(SubjectTestHelper.SUBJ1);
    try {
      GrouperMcpAuthUser authUser = new GrouperMcpAuthUser(session.getSubject());
      return GrouperMcpMembershipTrace.execute(arguments, authUser);
    } finally {
      GrouperSession.stopQuietly(session);
    }
  }

  /**
   * @param result a successful result
   * @return the parsed text
   */
  private static JsonNode parse(ObjectNode result) {
    assertFalse("Expected success, got: " + result.toString(), result.get("isError").asBoolean());
    try {
      return objectMapper.readTree(result.get("content").get(0).get("text").asText());
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  /**
   * the path through the nested group and the composite, with steps and an explanation
   */
  public void testMembership() {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("groupName", "test:mcpTrace:appUsers");
    arguments.put("subjectIdOrIdentifier", SubjectTestHelper.SUBJ0_ID);
    JsonNode response = parse(run(true, arguments));

    assertEquals("members", response.get("traced").asText());
    assertTrue(response.get("isMember").asBoolean());
    assertEquals(1, response.get("pathCount").asInt());
    assertEquals(0, response.get("pathsHiddenCount").asInt());

    JsonNode path = response.get("paths").get(0);
    JsonNode steps = path.get("steps");
    assertEquals(3, steps.size());
    assertEquals("test:mcpTrace:staff", steps.get(0).get("groupName").asText());
    assertEquals("directMember", steps.get(0).get("relation").asText());
    assertEquals("test:mcpTrace:dept", steps.get(1).get("groupName").asText());
    assertEquals("memberOf", steps.get(1).get("relation").asText());
    assertFalse(steps.get(0).has("endTime"));
    assertTrue(steps.get(1).toString(), steps.get(1).has("endTime"));
    assertEquals("test:mcpTrace:appUsers", steps.get(2).get("groupName").asText());
    assertEquals("compositeFactor", steps.get(2).get("relation").asText());
    assertEquals("complement", steps.get(2).get("compositeType").asText());
    assertEquals("left", steps.get(2).get("pathThroughFactor").asText());
    assertEquals("test:mcpTrace:contractors", steps.get(2).get("otherFactorGroupName").asText());

    String explanation = path.get("explanation").asText();
    assertTrue(explanation, explanation.contains("is a direct member of test:mcpTrace:staff"));
    assertTrue(explanation, explanation.contains("which is a member of test:mcpTrace:dept (until "));
    assertTrue(explanation, explanation.contains("test:mcpTrace:dept minus test:mcpTrace:contractors"));
    assertTrue(explanation, explanation.contains("not in test:mcpTrace:contractors"));
  }

  /**
   * a caller who cannot view the other factor does not get its name
   */
  public void testOtherFactorHidden() {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("groupName", "test:mcpTrace:appUsers");
    arguments.put("subjectIdOrIdentifier", SubjectTestHelper.SUBJ0_ID);
    ObjectNode result = run(false, arguments);
    JsonNode response = parse(result);

    JsonNode compositeStep = response.get("paths").get(0).get("steps").get(2);
    assertTrue(compositeStep.get("otherFactorHidden").asBoolean());
    assertFalse(compositeStep.has("otherFactorGroupName"));
    assertFalse(result.toString(), result.toString().contains("contractors"));
  }

  /**
   * update is implied by admin, which staff has
   */
  public void testPrivilege() {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("groupName", "test:mcpTrace:appUsers");
    arguments.put("subjectIdOrIdentifier", SubjectTestHelper.SUBJ0_ID);
    arguments.put("privilegeListName", "updaters");
    JsonNode response = parse(run(true, arguments));

    assertEquals("updaters", response.get("traced").asText());
    assertTrue(response.get("hasPrivilege").asBoolean());
    // only through staff: a privilege on the composite appUsers does not come from its factors
    assertEquals(response.toString(), 1, response.get("pathCount").asInt());
    JsonNode path = response.get("paths").get(0);
    assertTrue(path.get("privilegesAssigned").toString(), path.get("privilegesAssigned").toString().contains("admins"));
    assertTrue(path.get("privilegesIncludingImplied").toString().contains("updaters"));
    JsonNode steps = path.get("steps");
    assertEquals("test:mcpTrace:staff", steps.get(0).get("groupName").asText());
    assertEquals("privilege", steps.get(1).get("relation").asText());
    assertTrue(path.get("explanation").asText(), path.get("explanation").asText().contains("which has admins on test:mcpTrace:appUsers"));
  }

  /**
   * appUsers grants update to its own members: after the composite step the explanation names appUsers, not the
   * composite's other factor
   */
  public void testCompositePrivilegeOnItself() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      Group appUsers = GroupFinder.findByName(grouperSession, "test:mcpTrace:appUsers", true);
      appUsers.grantPriv(appUsers.toSubject(), AccessPrivilege.UPDATE, false);
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("groupName", "test:mcpTrace:appUsers");
    arguments.put("subjectIdOrIdentifier", SubjectTestHelper.SUBJ0_ID);
    arguments.put("privilegeListName", "updaters");
    JsonNode response = parse(run(true, arguments));

    // the path through the membership in appUsers, not the one through staff's admin grant
    String explanation = null;
    for (JsonNode path : response.get("paths")) {
      if (path.get("explanation").asText().contains(" minus ")) {
        explanation = path.get("explanation").asText();
      }
    }
    assertNotNull(response.toString(), explanation);
    assertTrue(explanation, explanation.contains("; test:mcpTrace:appUsers has updaters on test:mcpTrace:appUsers"));
    assertFalse(explanation, explanation.contains("contractors, which"));
  }

  /**
   * SUBJ1 can read appUsers but not the factor dept, so no path can be shown, but SUBJ0 is a member
   */
  public void testMemberNotTraceable() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      Group dept = GroupFinder.findByName(grouperSession, "test:mcpTrace:dept", true);
      dept.revokePriv(SubjectTestHelper.SUBJ1, AccessPrivilege.READ);
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("groupName", "test:mcpTrace:appUsers");
    arguments.put("subjectIdOrIdentifier", SubjectTestHelper.SUBJ0_ID);
    JsonNode response = parse(run(false, arguments));
    assertTrue(response.toString(), response.get("isMember").asBoolean());
    assertTrue(response.get("pathsNotTraceable").asBoolean());
    assertEquals(0, response.get("paths").size());
    assertTrue(response.get("note").asText(), response.get("note").asText().contains("cannot read"));
  }

  /**
   * errors: missing arguments, a group that is not there, a bad privilege, and no access
   */
  public void testErrors() {
    ObjectNode arguments = objectMapper.createObjectNode();
    ObjectNode result = run(true, arguments);
    assertTrue(result.get("isError").asBoolean());

    arguments.put("groupName", "test:mcpTrace:notThere");
    arguments.put("subjectIdOrIdentifier", SubjectTestHelper.SUBJ0_ID);
    result = run(true, arguments);
    assertTrue(result.get("isError").asBoolean());
    assertTrue(result.toString(), result.toString().contains("not found"));

    arguments.put("groupName", "test:mcpTrace:appUsers");
    arguments.put("privilegeListName", "members");
    result = run(true, arguments);
    assertTrue(result.get("isError").asBoolean());

    // SUBJ1 can read appUsers but not admin it
    arguments.put("privilegeListName", "updaters");
    result = run(false, arguments);
    assertTrue(result.get("isError").asBoolean());
    assertTrue(result.toString(), result.toString().contains("ADMIN"));
  }

  /**
   * the definition
   */
  public void testToolDefinition() {
    ObjectNode tool = GrouperMcpMembershipTrace.toolDefinition();
    assertEquals("membership_trace", tool.get("name").asText());
    JsonNode required = tool.get("inputSchema").get("required");
    assertEquals(2, required.size());
    assertTrue(tool.get("inputSchema").get("properties").has("privilegeListName"));
  }
}
