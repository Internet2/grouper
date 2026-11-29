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

import java.util.Arrays;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.StemSave;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.attr.AttributeDefName;
import edu.internet2.middleware.grouper.attr.AttributeDefNameSave;
import edu.internet2.middleware.grouper.attr.AttributeDefSave;
import edu.internet2.middleware.grouper.attr.AttributeDefValueType;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefFinder;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefNameFinder;
import edu.internet2.middleware.grouper.audit.GrouperEngineBuiltin;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.helper.SubjectTestHelper;
import edu.internet2.middleware.grouper.hibernate.GrouperContext;
import edu.internet2.middleware.grouper.mcp.GrouperToolConfirmationSummaries;
import edu.internet2.middleware.grouper.misc.GrouperVersion;
import edu.internet2.middleware.grouper.misc.SaveMode;
import edu.internet2.middleware.grouper.privs.AttributeDefPrivilege;
import edu.internet2.middleware.grouper.privs.Privilege;
import edu.internet2.middleware.grouper.ws.GrouperWsConfig;
import edu.internet2.middleware.grouper.ws.util.GrouperWsVersionUtils;
import edu.internet2.middleware.grouper.ws.util.RestClientSettings;
import junit.textui.TestRunner;

/**
 * unit tests for GrouperMcpAttributeDefDelete (attribute_def_delete MCP tool, GRP-7605)
 */
public class GrouperMcpAttributeDefDeleteTest extends GrouperTest {

  /**
   *
   */
  public GrouperMcpAttributeDefDeleteTest() {
    //empty
  }

  /**
   * @param name
   */
  public GrouperMcpAttributeDefDeleteTest(String name) {
    super(name);
  }

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GrouperMcpAttributeDefDeleteTest("testDeleteWithNamesAndAssignments"));
  }

  /** json mapper */
  private static final ObjectMapper objectMapper = new ObjectMapper();

  /** grouper version */
  private static final GrouperVersion GROUPER_VERSION = GrouperVersion.valueOfIgnoreCase(
      GrouperWsConfig.retrieveConfig().propertyValueString("ws.testing.version"));

  /** a folder protected from MCP writes for these tests */
  private static final String PROTECTED_FOLDER = "test:mcpAttrDefDeleteProtected";

  /** the folder of the test attribute definitions */
  private static final String PARENT_FOLDER = "test:mcpAttrDefDelete";

  /**
   * @see junit.framework.TestCase#setUp()
   */
  @Override
  protected void setUp() {
    super.setUp();
    RestClientSettings.resetData();
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("attributeDefs.create.grant.all.attrView", "false");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("attributeDefs.create.grant.all.attrRead", "false");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put(
        GrouperMcpProtectedResources.PROTECTED_FOLDERS_CONFIG, PROTECTED_FOLDER);
    GrouperMcpProtectedResources.clearCache();
    GrouperWsVersionUtils.assignCurrentClientVersion(GROUPER_VERSION, new StringBuilder());
    GrouperContext.createNewDefaultContext(GrouperEngineBuiltin.MCP, false, false);

    new StemSave(GrouperSession.staticGrouperSession()).assignSaveMode(SaveMode.INSERT_OR_UPDATE)
        .assignName(PARENT_FOLDER).assignCreateParentStemsIfNotExist(true).save();
    new StemSave(GrouperSession.staticGrouperSession()).assignSaveMode(SaveMode.INSERT_OR_UPDATE)
        .assignName(PROTECTED_FOLDER).assignCreateParentStemsIfNotExist(true).save();
  }

  /**
   * @see junit.framework.TestCase#tearDown()
   */
  @Override
  protected void tearDown() {
    GrouperConfig.retrieveConfig().propertiesOverrideMap().remove(
        GrouperMcpProtectedResources.PROTECTED_FOLDERS_CONFIG);
    GrouperMcpProtectedResources.clearCache();
    super.tearDown();
    GrouperContext.deleteDefaultContext();
  }

  /**
   * run the tool as SUBJ0
   * @param arguments tool arguments
   * @param authUser the auth user, or null for a plain SUBJ0 auth user
   * @return the result
   */
  private static ObjectNode executeAsSubj0(ObjectNode arguments, GrouperMcpAuthUser authUser) {
    GrouperSession session = GrouperSession.start(SubjectTestHelper.SUBJ0);
    try {
      return GrouperMcpAttributeDefDelete.execute(arguments,
          authUser == null ? new GrouperMcpAuthUser(SubjectTestHelper.SUBJ0) : authUser);
    } finally {
      GrouperSession.stopQuietly(session);
    }
  }

  /**
   * an OAuth auth user for SUBJ0 restricted to these readwrite folders
   * @param folders consented readwrite folders
   * @return the auth user
   */
  private static GrouperMcpAuthUser oauthAuthUser(List<String> folders) {
    GrouperMcpAuthUser authUser = new GrouperMcpAuthUser(SubjectTestHelper.SUBJ0);
    authUser.setOAuthAuthenticated(true);
    authUser.setConsentScopeReadwrite(true);
    authUser.setConsentReadwriteScopeRestricted(true);
    authUser.setConsentReadwriteFolders(folders);
    return authUser;
  }

  /**
   * @param result tool result
   * @return the parsed json of a successful result
   * @throws Exception if not json
   */
  private static JsonNode successJson(ObjectNode result) throws Exception {
    assertFalse("Expected success, got: " + result, result.get("isError").asBoolean());
    return objectMapper.readTree(result.get("content").get(0).get("text").asText());
  }

  /**
   * @param result tool result
   * @return the error text
   */
  private static String errorText(ObjectNode result) {
    assertTrue("Expected error, got: " + result, result.get("isError").asBoolean());
    return result.get("content").get(0).get("text").asText();
  }

  /**
   * @param name attribute def name
   * @param privilege privilege to give SUBJ0, or null
   * @return a string attribute definition assignable to groups
   */
  private static AttributeDef createAttributeDef(String name, Privilege privilege) {
    AttributeDef attributeDef = new AttributeDefSave(GrouperSession.staticGrouperSession())
        .assignName(name).assignCreateParentStemsIfNotExist(true).assignToGroup(true)
        .assignValueType(AttributeDefValueType.string).save();
    if (privilege != null) {
      attributeDef.getPrivilegeDelegate().grantPriv(SubjectTestHelper.SUBJ0, privilege, false);
    }
    return attributeDef;
  }

  /**
   * @param attributeDef the attribute definition
   * @param name the name
   * @return the attribute def name
   */
  private static AttributeDefName createAttributeDefName(AttributeDef attributeDef, String name) {
    return new AttributeDefNameSave(GrouperSession.staticGrouperSession(), attributeDef)
        .assignName(name).assignCreateParentStemsIfNotExist(true).save();
  }

  /**
   * @param groupName group to assign on, created if needed
   * @param attributeDefName the attribute
   */
  private static void assignOnGroup(String groupName, AttributeDefName attributeDefName) {
    Group group = new GroupSave(GrouperSession.staticGrouperSession()).assignName(groupName)
        .assignSaveMode(SaveMode.INSERT_OR_UPDATE).assignCreateParentStemsIfNotExist(true).save();
    group.getAttributeValueDelegate().assignValue(attributeDefName.getName(), "abc");
  }

  /**
   * @param name attribute definition name
   * @param alsoDelete alsoDeleteNamesAndAssignments
   * @return the arguments
   */
  private static ObjectNode arguments(String name, boolean alsoDelete) {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("attributeDefName", name);
    if (alsoDelete) {
      arguments.put(GrouperMcpAttributeDefDelete.ALSO_DELETE_ARGUMENT, true);
    }
    return arguments;
  }

  /**
   * the tool definition is well formed
   */
  public void testToolDefinition() {
    ObjectNode toolDef = GrouperMcpAttributeDefDelete.toolDefinition();
    assertEquals("attribute_def_delete", toolDef.get("name").asText());
    assertNotNull(toolDef.get("description"));
    JsonNode properties = toolDef.get("inputSchema").get("properties");
    assertNotNull(properties.get("attributeDefName"));
    assertNotNull(properties.get(GrouperMcpAttributeDefDelete.ALSO_DELETE_ARGUMENT));
    JsonNode required = toolDef.get("inputSchema").get("required");
    assertEquals(1, required.size());
    assertEquals("attributeDefName", required.get(0).asText());
  }

  /**
   * an attribute definition nothing depends on is deleted without the flag
   * @throws Exception
   */
  public void testDeleteEmpty() throws Exception {
    AttributeDef attributeDef = createAttributeDef(PARENT_FOLDER + ":emptyDef", AttributeDefPrivilege.ATTR_ADMIN);

    JsonNode response = successJson(executeAsSubj0(arguments(PARENT_FOLDER + ":emptyDef", false), null));
    assertEquals("DELETE", response.get("resultCode").asText());
    assertEquals(attributeDef.getId(), response.get("uuid").asText());
    assertEquals("nothing else", response.get("alsoDeleted").asText());
    assertNull(AttributeDefFinder.findByName(PARENT_FOLDER + ":emptyDef", false));
  }

  /**
   * names and assignments are only deleted with the flag, and the refusal and the response say
   * what goes
   * @throws Exception
   */
  public void testDeleteWithNamesAndAssignments() throws Exception {
    AttributeDef attributeDef = createAttributeDef(PARENT_FOLDER + ":usedDef", AttributeDefPrivilege.ATTR_ADMIN);
    AttributeDefName attributeDefName = createAttributeDefName(attributeDef, PARENT_FOLDER + ":usedName");
    createAttributeDefName(attributeDef, PARENT_FOLDER + ":unusedName");
    assignOnGroup(PARENT_FOLDER + ":group", attributeDefName);

    String error = errorText(executeAsSubj0(arguments(PARENT_FOLDER + ":usedDef", false), null));
    assertTrue(error, error.startsWith("Not deleted"));
    assertTrue(error, error.contains("2 attribute name(s)"));
    assertTrue(error, error.contains(PARENT_FOLDER + ":usedName"));
    assertTrue(error, error.contains("1 assignment(s)"));
    assertTrue(error, error.contains("1 value(s)"));
    assertTrue(error, error.contains(GrouperMcpAttributeDefDelete.ALSO_DELETE_ARGUMENT));
    assertNotNull(AttributeDefFinder.findByName(PARENT_FOLDER + ":usedDef", false));

    JsonNode response = successJson(executeAsSubj0(arguments(PARENT_FOLDER + ":usedDef", true), null));
    assertEquals("DELETE", response.get("resultCode").asText());
    JsonNode counts = response.get("alsoDeletedCounts");
    assertEquals(2, counts.get("attributeDefNameCount").asInt());
    assertEquals(2, counts.get("attributeDefNames").size());
    assertEquals(1, counts.get("assignmentCount").asInt());
    assertEquals(1, counts.get("valueCount").asInt());
    assertNull(AttributeDefFinder.findByName(PARENT_FOLDER + ":usedDef", false));
    assertNull(AttributeDefNameFinder.findByName(PARENT_FOLDER + ":usedName", false));
  }

  /**
   * deleting needs ATTR_ADMIN.  a caller who cannot see the attribute definition is not told it exists
   */
  public void testNeedsAttrAdmin() {
    createAttributeDef(PARENT_FOLDER + ":viewOnlyDef", AttributeDefPrivilege.ATTR_VIEW);
    String error = errorText(executeAsSubj0(arguments(PARENT_FOLDER + ":viewOnlyDef", true), null));
    assertTrue(error, error.contains("needs ATTR_ADMIN"));
    assertNotNull(AttributeDefFinder.findByName(PARENT_FOLDER + ":viewOnlyDef", false));

    createAttributeDef(PARENT_FOLDER + ":hiddenDef", null);
    error = errorText(executeAsSubj0(arguments(PARENT_FOLDER + ":hiddenDef", true), null));
    assertEquals(GrouperMcpResolvedTargetGate.GENERIC_DENIED_MESSAGE, error);
    assertNotNull(AttributeDefFinder.findByName(PARENT_FOLDER + ":hiddenDef", false));
  }

  /**
   * missing arguments and an attribute definition which is not there
   */
  public void testArgumentErrors() {
    assertTrue(errorText(executeAsSubj0(objectMapper.createObjectNode(), null)).contains("attributeDefName is required"));
    assertTrue(errorText(executeAsSubj0(arguments(PARENT_FOLDER + ":notThere", false), null)).contains("not found"));
  }

  /**
   * protected folders: the attribute definition's own folder, the folder of one of its names, and
   * the owner of an assignment which would go with it
   */
  public void testProtectedFolders() {
    createAttributeDef(PROTECTED_FOLDER + ":protectedDef", AttributeDefPrivilege.ATTR_ADMIN);
    errorText(executeAsSubj0(arguments(PROTECTED_FOLDER + ":protectedDef", true), null));
    assertNotNull(AttributeDefFinder.findByName(PROTECTED_FOLDER + ":protectedDef", false));

    AttributeDef nameInProtectedDef = createAttributeDef(PARENT_FOLDER + ":nameInProtectedDef", AttributeDefPrivilege.ATTR_ADMIN);
    createAttributeDefName(nameInProtectedDef, PROTECTED_FOLDER + ":nameOfUnprotectedDef");
    String error = errorText(executeAsSubj0(arguments(PARENT_FOLDER + ":nameInProtectedDef", true), null));
    assertTrue(error, error.contains("attribute name under it"));
    assertNotNull(AttributeDefFinder.findByName(PARENT_FOLDER + ":nameInProtectedDef", false));

    AttributeDef assignedInProtectedDef = createAttributeDef(PARENT_FOLDER + ":assignedInProtectedDef", AttributeDefPrivilege.ATTR_ADMIN);
    AttributeDefName attributeDefName = createAttributeDefName(assignedInProtectedDef, PARENT_FOLDER + ":assignedInProtectedName");
    assignOnGroup(PROTECTED_FOLDER + ":protectedGroup", attributeDefName);
    error = errorText(executeAsSubj0(arguments(PARENT_FOLDER + ":assignedInProtectedDef", true), null));
    assertTrue(error, error.contains("assigned to an object"));
    assertNotNull(AttributeDefFinder.findByName(PARENT_FOLDER + ":assignedInProtectedDef", false));
  }

  /**
   * OAuth readwrite scope: the attribute definition, and the owners of its assignments, must be in scope
   * @throws Exception
   */
  public void testOAuthScope() throws Exception {
    AttributeDef attributeDef = createAttributeDef(PARENT_FOLDER + ":scope:scopedDef", AttributeDefPrivilege.ATTR_ADMIN);
    AttributeDefName attributeDefName = createAttributeDefName(attributeDef, PARENT_FOLDER + ":scope:scopedName");
    assignOnGroup(PARENT_FOLDER + ":other:group", attributeDefName);

    errorText(executeAsSubj0(arguments(PARENT_FOLDER + ":scope:scopedDef", true),
        oauthAuthUser(Arrays.asList("test:somethingElse"))));

    // the attribute definition is in scope, but the group its name is assigned to is not
    String error = errorText(executeAsSubj0(arguments(PARENT_FOLDER + ":scope:scopedDef", true),
        oauthAuthUser(Arrays.asList(PARENT_FOLDER + ":scope"))));
    assertTrue(error, error.contains("assigned to an object"));
    assertNotNull(AttributeDefFinder.findByName(PARENT_FOLDER + ":scope:scopedDef", false));

    successJson(executeAsSubj0(arguments(PARENT_FOLDER + ":scope:scopedDef", true),
        oauthAuthUser(Arrays.asList(PARENT_FOLDER))));
    assertNull(AttributeDefFinder.findByName(PARENT_FOLDER + ":scope:scopedDef", false));
  }

  /**
   * the confirmation summary says what would go, for a caller who is ATTR_ADMIN
   */
  public void testConfirmationSummary() {
    AttributeDef attributeDef = createAttributeDef(PARENT_FOLDER + ":summaryDef", null);
    createAttributeDefName(attributeDef, PARENT_FOLDER + ":summaryName");

    // the test runs as root here, who is ATTR_ADMIN on everything
    String summary = GrouperToolConfirmationSummaries.attributeDefDelete(arguments(PARENT_FOLDER + ":summaryDef", true));
    assertTrue(summary, summary.startsWith("Permanently delete attribute definition"));
    assertTrue(summary, summary.contains("together with"));
    assertTrue(summary, summary.contains("1 attribute name(s)"));

    summary = GrouperToolConfirmationSummaries.attributeDefDelete(arguments(PARENT_FOLDER + ":summaryDef", false));
    assertTrue(summary, summary.contains("only if nothing depends on it"));

    // SUBJ0 cannot see it, so is not told what depends on it
    GrouperSession session = GrouperSession.start(SubjectTestHelper.SUBJ0);
    try {
      summary = GrouperToolConfirmationSummaries.attributeDefDelete(arguments(PARENT_FOLDER + ":summaryDef", true));
      assertFalse(summary, summary.contains("attribute name(s)"));
    } finally {
      GrouperSession.stopQuietly(session);
    }
  }
}
