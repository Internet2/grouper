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
 * unit tests for GrouperMcpAttributeDefNameDelete (attribute_def_name_delete MCP tool, GRP-7605)
 */
public class GrouperMcpAttributeDefNameDeleteTest extends GrouperTest {

  /**
   *
   */
  public GrouperMcpAttributeDefNameDeleteTest() {
    //empty
  }

  /**
   * @param name
   */
  public GrouperMcpAttributeDefNameDeleteTest(String name) {
    super(name);
  }

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GrouperMcpAttributeDefNameDeleteTest("testDeleteWithAssignments"));
  }

  /** json mapper */
  private static final ObjectMapper objectMapper = new ObjectMapper();

  /** grouper version */
  private static final GrouperVersion GROUPER_VERSION = GrouperVersion.valueOfIgnoreCase(
      GrouperWsConfig.retrieveConfig().propertyValueString("ws.testing.version"));

  /** a folder protected from MCP writes for these tests */
  private static final String PROTECTED_FOLDER = "test:mcpAttrDefNameDeleteProtected";

  /** the folder of the test attributes */
  private static final String PARENT_FOLDER = "test:mcpAttrDefNameDelete";

  /** attribute definition SUBJ0 is ATTR_ADMIN on */
  private AttributeDef attributeDef;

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

    this.attributeDef = createAttributeDef(PARENT_FOLDER + ":attrDef", AttributeDefPrivilege.ATTR_ADMIN);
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
      return GrouperMcpAttributeDefNameDelete.execute(arguments,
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
   * @param theAttributeDef the attribute definition
   * @param name the name
   * @return the attribute def name
   */
  private static AttributeDefName createAttributeDefName(AttributeDef theAttributeDef, String name) {
    return new AttributeDefNameSave(GrouperSession.staticGrouperSession(), theAttributeDef)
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
   * @param name attribute def name
   * @param alsoDelete alsoDeleteAssignments
   * @return the arguments
   */
  private static ObjectNode arguments(String name, boolean alsoDelete) {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("attributeDefNameName", name);
    if (alsoDelete) {
      arguments.put(GrouperMcpAttributeDefNameDelete.ALSO_DELETE_ARGUMENT, true);
    }
    return arguments;
  }

  /**
   * the tool definition is well formed
   */
  public void testToolDefinition() {
    ObjectNode toolDef = GrouperMcpAttributeDefNameDelete.toolDefinition();
    assertEquals("attribute_def_name_delete", toolDef.get("name").asText());
    assertNotNull(toolDef.get("description"));
    JsonNode properties = toolDef.get("inputSchema").get("properties");
    assertNotNull(properties.get("attributeDefNameName"));
    assertNotNull(properties.get(GrouperMcpAttributeDefNameDelete.ALSO_DELETE_ARGUMENT));
    JsonNode required = toolDef.get("inputSchema").get("required");
    assertEquals(1, required.size());
    assertEquals("attributeDefNameName", required.get(0).asText());
  }

  /**
   * a name which is not assigned anywhere is deleted without the flag, and its attribute
   * definition stays
   * @throws Exception
   */
  public void testDeleteUnassigned() throws Exception {
    AttributeDefName attributeDefName = createAttributeDefName(this.attributeDef, PARENT_FOLDER + ":unassigned");

    JsonNode response = successJson(executeAsSubj0(arguments(PARENT_FOLDER + ":unassigned", false), null));
    assertEquals("DELETE", response.get("resultCode").asText());
    assertEquals(attributeDefName.getId(), response.get("uuid").asText());
    assertEquals(PARENT_FOLDER + ":attrDef", response.get("attributeDefName").asText());
    assertEquals("nothing else", response.get("alsoDeleted").asText());
    assertNull(AttributeDefNameFinder.findByName(PARENT_FOLDER + ":unassigned", false));
    assertNotNull(AttributeDefFinder.findByName(PARENT_FOLDER + ":attrDef", false));
  }

  /**
   * assignments are only deleted with the flag, and the refusal and the response say what goes
   * @throws Exception
   */
  public void testDeleteWithAssignments() throws Exception {
    AttributeDefName attributeDefName = createAttributeDefName(this.attributeDef, PARENT_FOLDER + ":assigned");
    assignOnGroup(PARENT_FOLDER + ":group1", attributeDefName);
    assignOnGroup(PARENT_FOLDER + ":group2", attributeDefName);

    String error = errorText(executeAsSubj0(arguments(PARENT_FOLDER + ":assigned", false), null));
    assertTrue(error, error.startsWith("Not deleted"));
    assertTrue(error, error.contains("2 assignment(s)"));
    assertTrue(error, error.contains("2 value(s)"));
    assertTrue(error, error.contains(GrouperMcpAttributeDefNameDelete.ALSO_DELETE_ARGUMENT));
    assertNotNull(AttributeDefNameFinder.findByName(PARENT_FOLDER + ":assigned", false));

    JsonNode response = successJson(executeAsSubj0(arguments(PARENT_FOLDER + ":assigned", true), null));
    JsonNode counts = response.get("alsoDeletedCounts");
    assertEquals(2, counts.get("assignmentCount").asInt());
    assertEquals(2, counts.get("valueCount").asInt());
    assertNull("a name has no names under it", counts.get("attributeDefNameCount"));
    assertNull(AttributeDefNameFinder.findByName(PARENT_FOLDER + ":assigned", false));
  }

  /**
   * deleting needs ATTR_ADMIN on the attribute definition
   */
  public void testNeedsAttrAdmin() {
    AttributeDef viewOnlyDef = createAttributeDef(PARENT_FOLDER + ":viewOnlyDef", AttributeDefPrivilege.ATTR_VIEW);
    createAttributeDefName(viewOnlyDef, PARENT_FOLDER + ":viewOnlyName");
    String error = errorText(executeAsSubj0(arguments(PARENT_FOLDER + ":viewOnlyName", true), null));
    assertTrue(error, error.contains("needs ATTR_ADMIN"));
    assertNotNull(AttributeDefNameFinder.findByName(PARENT_FOLDER + ":viewOnlyName", false));

    AttributeDef hiddenDef = createAttributeDef(PARENT_FOLDER + ":hiddenDef", null);
    createAttributeDefName(hiddenDef, PARENT_FOLDER + ":hiddenName");
    error = errorText(executeAsSubj0(arguments(PARENT_FOLDER + ":hiddenName", true), null));
    assertEquals(GrouperMcpResolvedTargetGate.GENERIC_DENIED_MESSAGE, error);
    assertNotNull(AttributeDefNameFinder.findByName(PARENT_FOLDER + ":hiddenName", false));
  }

  /**
   * missing arguments and a name which is not there
   */
  public void testArgumentErrors() {
    assertTrue(errorText(executeAsSubj0(objectMapper.createObjectNode(), null)).contains("attributeDefNameName is required"));
    assertTrue(errorText(executeAsSubj0(arguments(PARENT_FOLDER + ":notThere", false), null)).contains("not found"));
  }

  /**
   * protected folders: the name's folder, its attribute definition's folder, and the owner of an
   * assignment which would go with it
   */
  public void testProtectedFolders() {
    createAttributeDefName(this.attributeDef, PROTECTED_FOLDER + ":protectedName");
    errorText(executeAsSubj0(arguments(PROTECTED_FOLDER + ":protectedName", true), null));
    assertNotNull(AttributeDefNameFinder.findByName(PROTECTED_FOLDER + ":protectedName", false));

    AttributeDef protectedDef = createAttributeDef(PROTECTED_FOLDER + ":protectedDef", AttributeDefPrivilege.ATTR_ADMIN);
    createAttributeDefName(protectedDef, PARENT_FOLDER + ":nameOfProtectedDef");
    errorText(executeAsSubj0(arguments(PARENT_FOLDER + ":nameOfProtectedDef", true), null));
    assertNotNull(AttributeDefNameFinder.findByName(PARENT_FOLDER + ":nameOfProtectedDef", false));

    AttributeDefName attributeDefName = createAttributeDefName(this.attributeDef, PARENT_FOLDER + ":assignedInProtected");
    assignOnGroup(PROTECTED_FOLDER + ":protectedGroup", attributeDefName);
    String error = errorText(executeAsSubj0(arguments(PARENT_FOLDER + ":assignedInProtected", true), null));
    assertTrue(error, error.contains("assigned to an object"));
    assertNotNull(AttributeDefNameFinder.findByName(PARENT_FOLDER + ":assignedInProtected", false));
  }

  /**
   * OAuth readwrite scope: the name, its attribute definition, and the owners of its assignments,
   * must be in scope
   * @throws Exception
   */
  public void testOAuthScope() throws Exception {
    AttributeDefName attributeDefName = createAttributeDefName(this.attributeDef, PARENT_FOLDER + ":scopedName");
    assignOnGroup(PARENT_FOLDER + ":other:group", attributeDefName);

    errorText(executeAsSubj0(arguments(PARENT_FOLDER + ":scopedName", true),
        oauthAuthUser(Arrays.asList("test:somethingElse"))));
    assertNotNull(AttributeDefNameFinder.findByName(PARENT_FOLDER + ":scopedName", false));

    successJson(executeAsSubj0(arguments(PARENT_FOLDER + ":scopedName", true),
        oauthAuthUser(Arrays.asList(PARENT_FOLDER))));
    assertNull(AttributeDefNameFinder.findByName(PARENT_FOLDER + ":scopedName", false));
  }

  /**
   * the confirmation summary says what would go, for a caller who is ATTR_ADMIN
   */
  public void testConfirmationSummary() {
    AttributeDefName attributeDefName = createAttributeDefName(this.attributeDef, PARENT_FOLDER + ":summaryName");
    assignOnGroup(PARENT_FOLDER + ":summaryGroup", attributeDefName);

    String summary = GrouperToolConfirmationSummaries.attributeDefNameDelete(arguments(PARENT_FOLDER + ":summaryName", true));
    assertTrue(summary, summary.startsWith("Permanently delete attribute name"));
    assertTrue(summary, summary.contains("together with its assignments"));
    assertTrue(summary, summary.contains("1 assignment(s)"));
  }
}
