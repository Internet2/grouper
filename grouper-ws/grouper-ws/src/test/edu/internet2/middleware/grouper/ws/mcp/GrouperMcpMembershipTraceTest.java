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

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupFinder;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Member;
import edu.internet2.middleware.grouper.MemberFinder;
import edu.internet2.middleware.grouper.MembershipSave;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.StemSave;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderConfig;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningSettings;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.attr.AttributeDefType;
import edu.internet2.middleware.grouper.audit.GrouperEngineBuiltin;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.changeLog.ChangeLogTempToEntity;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.helper.SubjectTestHelper;
import edu.internet2.middleware.grouper.hibernate.GrouperContext;
import edu.internet2.middleware.grouper.misc.CompositeType;
import edu.internet2.middleware.grouper.misc.GrouperVersion;
import edu.internet2.middleware.grouper.privs.AccessPrivilege;
import edu.internet2.middleware.grouper.privs.AttributeDefPrivilege;
import edu.internet2.middleware.grouper.privs.NamingPrivilege;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouper.ws.GrouperWsConfig;
import edu.internet2.middleware.grouper.ws.util.GrouperWsVersionUtils;
import edu.internet2.middleware.grouper.ws.util.RestClientSettings;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSync;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncDao;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMembership;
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
    // groupName is one of groupName, stemName and attributeDefName
    assertEquals(1, required.size());
    assertEquals("subjectIdOrIdentifier", required.get(0).asText());
    JsonNode properties = tool.get("inputSchema").get("properties");
    for (String property : new String[] {"privilegeListName", "stemName", "attributeDefName", "includeFormer",
        "includeTimeline", "timelineUserAudit", "timelinePointInTime", "timelineProvisioning"}) {
      assertTrue(property, properties.has(property));
    }
    assertTrue(tool.get("description").asText().contains("leave them out of a normal trace"));
  }

  /**
   * SUBJ2 was in staff (so in dept) and left, and was in contractors (which SUBJ1 cannot read) at the same time.
   * Point in time is filled in after each change
   */
  private static void addFormerMembership() {
    // SUBJ9 makes the changes: the audit has no performer for root
    GrouperSession rootSession = GrouperSession.startRootSession();
    try {
      GroupFinder.findByName(rootSession, "test:mcpTrace:staff", true)
        .grantPriv(SubjectTestHelper.SUBJ9, AccessPrivilege.UPDATE, false);
      GroupFinder.findByName(rootSession, "test:mcpTrace:contractors", true)
        .grantPriv(SubjectTestHelper.SUBJ9, AccessPrivilege.UPDATE, false);
    } finally {
      GrouperSession.stopQuietly(rootSession);
    }
    GrouperSession grouperSession = GrouperSession.start(SubjectTestHelper.SUBJ9);
    try {
      Group staff = GroupFinder.findByName(grouperSession, "test:mcpTrace:staff", true);
      Group contractors = GroupFinder.findByName(grouperSession, "test:mcpTrace:contractors", true);
      staff.addMember(SubjectTestHelper.SUBJ2);
      contractors.addMember(SubjectTestHelper.SUBJ2);
      ChangeLogTempToEntity.convertRecords();
      GrouperUtil.sleep(100);
      staff.deleteMember(SubjectTestHelper.SUBJ2);
      contractors.deleteMember(SubjectTestHelper.SUBJ2);
      ChangeLogTempToEntity.convertRecords();
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * @param includeFormer
   * @param includeTimeline
   * @return arguments to trace SUBJ2 in dept
   */
  private static ObjectNode formerArguments(boolean includeFormer, boolean includeTimeline) {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("groupName", "test:mcpTrace:dept");
    arguments.put("subjectIdOrIdentifier", SubjectTestHelper.SUBJ2_ID);
    if (includeFormer) {
      arguments.put("includeFormer", true);
    }
    if (includeTimeline) {
      arguments.put("includeTimeline", true);
    }
    return arguments;
  }

  /**
   * the timeline event fields are only these, like the trace screen
   */
  private static final Set<String> TIMELINE_EVENT_FIELDS = GrouperUtil.toSet("time", "source", "action",
      "groupName", "member", "performedBy", "engine", "provisionerName");

  /**
   * @param response the response
   * @param source userAudit, pointInTime or provisioning
   * @return the events of the timeline from this source, checking each has only the allowed fields
   */
  private static List<JsonNode> timelineEvents(JsonNode response, String source) {
    List<JsonNode> events = new ArrayList<JsonNode>();
    for (JsonNode moment : response.get("timeline")) {
      for (JsonNode event : moment.get("events")) {
        Iterator<String> fieldNames = event.fieldNames();
        while (fieldNames.hasNext()) {
          String fieldName = fieldNames.next();
          assertTrue(event.toString(), TIMELINE_EVENT_FIELDS.contains(fieldName));
        }
        if (source.equals(event.get("source").asText())) {
          events.add(event);
        }
      }
    }
    return events;
  }

  /**
   * a normal trace does not look at history: nothing about a former path or a timeline in the response
   */
  public void testHistoryOnlyWhenAsked() {
    addFormerMembership();
    JsonNode response = parse(run(true, formerArguments(false, false)));
    assertFalse(response.get("isMember").asBoolean());
    for (String field : new String[] {"formerPath", "formerPathNote", "formerPathNotShown", "timeline", "timelineNote"}) {
      assertFalse(field + ": " + response, response.has(field));
    }
  }

  /**
   * as root: the former path and the timeline, with user audit and point in time events
   */
  public void testFormerAndTimeline() {
    addFormerMembership();
    JsonNode response = parse(run(true, formerArguments(true, true)));

    JsonNode formerSteps = response.get("formerPath").get("steps");
    assertEquals(response.toString(), 2, formerSteps.size());
    assertEquals("test:mcpTrace:staff", formerSteps.get(0).get("groupName").asText());
    assertTrue("SUBJ2 left staff", formerSteps.get(0).has("endTime"));
    assertEquals("test:mcpTrace:dept", formerSteps.get(1).get("groupName").asText());
    assertFalse("staff is still in dept", formerSteps.get(1).has("endTime"));
    String explanation = response.get("formerPath").get("explanation").asText();
    assertTrue(explanation, explanation.contains("was a member of test:mcpTrace:staff (ended "));

    assertEquals(response.toString(), 1, response.get("timeline").size());
    JsonNode moment = response.get("timeline").get(0);
    assertTrue(moment.has("moment"));
    // the traced group's state is first, so a cap never leaves it out
    assertEquals(moment.toString(), "test:mcpTrace:dept", moment.get("statesAfter").get(0).get("groupName").asText());

    boolean addedToStaff = false;
    for (JsonNode event : timelineEvents(response, "userAudit")) {
      if ("added".equals(event.get("action").asText()) && "test:mcpTrace:staff".equals(event.get("groupName").asText())) {
        addedToStaff = true;
        assertEquals(SubjectTestHelper.SUBJ2_ID, event.get("member").get("subjectId").asText());
        assertTrue(event.toString(), event.has("performedBy"));
      }
    }
    assertTrue(response.toString(), addedToStaff);
    assertTrue(response.toString(), timelineEvents(response, "pointInTime").size() > 0);
    // point in time is per path: not "added" or "removed"
    for (JsonNode event : timelineEvents(response, "pointInTime")) {
      String action = event.get("action").asText();
      assertTrue(action, "membershipPathStarted".equals(action) || "membershipPathEnded".equals(action));
    }
    assertFalse(response.toString(), response.has("olderMomentsNotShown"));
    assertTrue("root sees groups off the path", response.toString().contains("test:mcpTrace:contractors"));

    boolean staffStateFound = false;
    for (JsonNode state : moment.get("statesAfter")) {
      if ("test:mcpTrace:staff".equals(state.get("groupName").asText())) {
        staffStateFound = true;
        assertFalse(state.get("isMember").asBoolean());
      }
    }
    assertTrue(moment.toString(), staffStateFound);
  }

  /**
   * SUBJ3 was never in dept: no former path and an empty timeline, each with a note
   */
  public void testNoHistory() {
    ObjectNode arguments = formerArguments(true, true);
    arguments.put("subjectIdOrIdentifier", SubjectTestHelper.SUBJ3_ID);
    JsonNode response = parse(run(true, arguments));
    assertFalse(response.get("isMember").asBoolean());
    assertFalse(response.toString(), response.has("formerPath"));
    assertEquals("No former membership was found.", response.get("formerPathNote").asText());
    assertEquals(0, response.get("timeline").size());
    assertTrue(response.toString(), response.has("timelineNote"));
  }

  /**
   * staff is renamed after the history: the former path and the timeline give its current name, not the old one
   * stored in the audit and point in time records
   */
  public void testHistoryShowsCurrentGroupName() {
    addFormerMembership();
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      new GroupSave(grouperSession).assignGroupNameToEdit("test:mcpTrace:staff")
        .assignName("test:mcpTrace:staffRenamed").save();
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    JsonNode response = parse(run(true, formerArguments(true, true)));
    assertEquals("test:mcpTrace:staffRenamed", response.get("formerPath").get("steps").get(0).get("groupName").asText());
    assertTrue(response.toString(), timelineEvents(response, "userAudit").size() > 0);
    // the group names (not the member's subject name, which comes from the subject lookup)
    for (String source : new String[] {"userAudit", "pointInTime"}) {
      for (JsonNode event : timelineEvents(response, source)) {
        assertFalse(event.toString(), "test:mcpTrace:staff".equals(event.get("groupName").asText()));
      }
    }
    for (JsonNode state : response.get("timeline").get(0).get("statesAfter")) {
      assertFalse(state.toString(), "test:mcpTrace:staff".equals(state.get("groupName").asText()));
    }
  }

  /**
   * SUBJ1 can read staff and dept but not contractors: its events and state are left out
   */
  public void testTimelineCallerCannotReadGroup() {
    addFormerMembership();
    ObjectNode result = run(false, formerArguments(true, true));
    JsonNode response = parse(result);
    assertEquals(2, response.get("formerPath").get("steps").size());
    assertTrue(response.toString(), timelineEvents(response, "pointInTime").size() > 0);
    assertFalse(result.toString(), result.toString().contains("contractors"));
  }

  /**
   * the timeline event options choose the events
   */
  public void testTimelineEventOptions() {
    addFormerMembership();
    ObjectNode arguments = formerArguments(false, true);
    arguments.put("timelineUserAudit", false);
    JsonNode response = parse(run(true, arguments));
    assertEquals(0, timelineEvents(response, "userAudit").size());
    assertTrue(response.toString(), timelineEvents(response, "pointInTime").size() > 0);
    // the timeline looks up the former path, but it is only returned if asked for
    assertFalse(response.toString(), response.has("formerPath"));
    assertFalse(response.toString(), response.has("formerPathNote"));
    assertFalse(response.toString(), response.has("formerPathNotShown"));

    // the former path without the timeline
    response = parse(run(true, formerArguments(true, false)));
    assertTrue(response.toString(), response.has("formerPath"));
    assertFalse(response.toString(), response.has("timeline"));
    assertFalse(response.toString(), response.has("timelineNote"));

    arguments = formerArguments(false, true);
    arguments.put("timelinePointInTime", false);
    response = parse(run(true, arguments));
    assertEquals(0, timelineEvents(response, "pointInTime").size());
    assertTrue(response.toString(), timelineEvents(response, "userAudit").size() > 0);
  }

  /**
   * provisioning events follow the UI setting, like the trace screen, and have only the provisioner name
   */
  public void testTimelineProvisioning() {
    // only members of an empty group can view the target, so SUBJ1 cannot (root can view every target)
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("provisioner.mcpTraceTarget.class",
        "edu.internet2.middleware.grouper.app.sqlProvisioning.SqlProvisioner");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("provisioner.mcpTraceTarget.groupAllowedToView",
        "test:mcpTrace:provisioningViewers");
    GrouperProvisioningSettings.clearTargetsCache();
    try {
      addFormerMembership();
      GrouperSession grouperSession = GrouperSession.startRootSession();
      try {
        new GroupSave(grouperSession).assignName("test:mcpTrace:provisioningViewers").assignCreateParentStemsIfNotExist(true).save();
        Group staff = GroupFinder.findByName(grouperSession, "test:mcpTrace:staff", true);
        Member member = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ2, true);
        GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveOrCreateByProvisionerName(null, "mcpTraceTarget");
        gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveOrCreateByGroupId(staff.getId());
        gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveOrCreateByMemberId(member.getId());
        GcGrouperSyncMembership gcGrouperSyncMembership = gcGrouperSync.getGcGrouperSyncMembershipDao()
            .membershipRetrieveOrCreateByGroupIdAndMemberId(staff.getId(), member.getId());
        gcGrouperSyncMembership.setInTarget(false);
        // in the window of the moment SUBJ2 left staff, and after the group was created
        long now = System.currentTimeMillis();
        gcGrouperSyncMembership.setInTargetStart(new Timestamp(now + 1000));
        gcGrouperSyncMembership.setInTargetEnd(new Timestamp(now + 2000));
        gcGrouperSync.getGcGrouperSyncDao().storeAllObjects();
      } finally {
        GrouperSession.stopQuietly(grouperSession);
      }

      ObjectNode arguments = formerArguments(false, true);
      arguments.put("timelineUserAudit", false);
      arguments.put("timelinePointInTime", false);

      GrouperConfig.retrieveConfig().propertiesOverrideMap().put("provisioningInUi.enable", "false");
      JsonNode response = parse(run(true, arguments));
      assertEquals("provisioning is off in the UI", 0, timelineEvents(response, "provisioning").size());

      GrouperConfig.retrieveConfig().propertiesOverrideMap().put("provisioningInUi.enable", "true");
      response = parse(run(true, arguments));
      List<JsonNode> provisioningEvents = timelineEvents(response, "provisioning");
      assertEquals(response.toString(), 2, provisioningEvents.size());
      for (JsonNode event : provisioningEvents) {
        assertEquals("mcpTraceTarget", event.get("provisionerName").asText());
        assertEquals("test:mcpTrace:staff", event.get("groupName").asText());
      }

      // SUBJ1 can read staff and dept, so gets the timeline, but cannot view the target
      response = parse(run(false, arguments));
      assertTrue(response.toString(), response.get("timeline").size() > 0);
      assertEquals(response.toString(), 0, timelineEvents(response, "provisioning").size());
    } finally {
      // the targets are cached for minutes: don't leave this test target for the next tests
      GrouperProvisioningSettings.clearTargetsCache();
    }
  }

  /**
   * folder and attribute definition privileges: staff has STEM_ADMIN and ATTR_ADMIN, so SUBJ0 has them
   */
  public void testFolderAndAttributeDefPrivileges() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      Group staff = GroupFinder.findByName(grouperSession, "test:mcpTrace:staff", true);
      Stem folder = new StemSave(grouperSession).assignName("test:mcpTrace:folder").assignCreateParentStemsIfNotExist(true).save();
      folder.grantPriv(staff.toSubject(), NamingPrivilege.STEM_ADMIN, false);
      AttributeDef attributeDef = folder.addChildAttributeDef("attrDef", AttributeDefType.attr);
      attributeDef.getPrivilegeDelegate().grantPriv(staff.toSubject(), AttributeDefPrivilege.ATTR_ADMIN, false);
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("stemName", "test:mcpTrace:folder");
    arguments.put("subjectIdOrIdentifier", SubjectTestHelper.SUBJ0_ID);
    arguments.put("privilegeListName", "stemAdmins");
    JsonNode response = parse(run(true, arguments));
    assertEquals("test:mcpTrace:folder", response.get("stemName").asText());
    assertTrue(response.toString(), response.get("hasPrivilege").asBoolean());
    JsonNode steps = response.get("paths").get(0).get("steps");
    assertEquals("test:mcpTrace:staff", steps.get(0).get("groupName").asText());
    assertEquals("privilege", steps.get(1).get("relation").asText());
    assertEquals("test:mcpTrace:folder", steps.get(1).get("stemName").asText());
    assertTrue(response.toString(), response.get("paths").get(0).get("explanation").asText().contains("on test:mcpTrace:folder"));

    // SUBJ1 cannot see the folder: not found, not "needs STEM_ADMIN", so its existence is not confirmed
    ObjectNode result = run(false, arguments);
    assertTrue(result.get("isError").asBoolean());
    assertTrue(result.toString(), result.toString().contains("not found"));
    assertFalse(result.toString(), result.toString().contains("STEM_ADMIN"));

    arguments = objectMapper.createObjectNode();
    arguments.put("attributeDefName", "test:mcpTrace:folder:attrDef");
    arguments.put("subjectIdOrIdentifier", SubjectTestHelper.SUBJ0_ID);
    arguments.put("privilegeListName", "attrAdmins");
    response = parse(run(true, arguments));
    assertEquals("test:mcpTrace:folder:attrDef", response.get("attributeDefName").asText());
    assertTrue(response.toString(), response.get("hasPrivilege").asBoolean());
    steps = response.get("paths").get(0).get("steps");
    assertEquals("test:mcpTrace:folder:attrDef", steps.get(1).get("attributeDefName").asText());

    // SUBJ1 is not an attribute definition admin
    assertTrue(run(false, arguments).get("isError").asBoolean());
  }

  /**
   * errors for the history and folder / attribute definition options, before anything is looked up
   */
  public void testOptionErrors() {
    // timeline event options without the timeline
    ObjectNode arguments = formerArguments(false, false);
    arguments.put("timelineProvisioning", false);
    ObjectNode result = run(true, arguments);
    assertTrue(result.get("isError").asBoolean());
    assertTrue(result.toString(), result.toString().contains("only apply with includeTimeline"));

    // history on a privilege trace
    arguments = formerArguments(true, false);
    arguments.put("privilegeListName", "updaters");
    result = run(true, arguments);
    assertTrue(result.get("isError").asBoolean());
    assertTrue(result.toString(), result.toString().contains("members of a group only"));

    arguments = objectMapper.createObjectNode();
    arguments.put("stemName", "test:mcpTrace");
    arguments.put("subjectIdOrIdentifier", SubjectTestHelper.SUBJ0_ID);
    arguments.put("privilegeListName", "stemAdmins");
    arguments.put("includeTimeline", true);
    assertTrue(run(true, arguments).get("isError").asBoolean());

    // not true or false
    arguments = formerArguments(false, false);
    arguments.put("includeFormer", "maybe");
    result = run(true, arguments);
    assertTrue(result.get("isError").asBoolean());
    assertTrue(result.toString(), result.toString().contains("true or false"));

    // two owners, and a folder without a privilege
    arguments = formerArguments(false, false);
    arguments.put("stemName", "test:mcpTrace");
    assertTrue(run(true, arguments).get("isError").asBoolean());
    arguments.remove("groupName");
    result = run(true, arguments);
    assertTrue(result.get("isError").asBoolean());
    assertTrue(result.toString(), result.toString().contains("privilegeListName is required"));

    // a group privilege on a folder, and the folder view privilege
    arguments.put("privilegeListName", "updaters");
    assertTrue(run(true, arguments).get("isError").asBoolean());
    arguments.put("privilegeListName", "stemViewers");
    assertTrue(run(true, arguments).get("isError").asBoolean());
  }
}
