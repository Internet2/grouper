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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.StemSave;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.attr.AttributeDefSave;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefFinder;
import edu.internet2.middleware.grouper.audit.GrouperEngineBuiltin;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.helper.SubjectTestHelper;
import edu.internet2.middleware.grouper.hibernate.GrouperContext;
import edu.internet2.middleware.grouper.misc.GrouperVersion;
import edu.internet2.middleware.grouper.misc.SaveMode;
import edu.internet2.middleware.grouper.privs.AttributeDefPrivilege;
import edu.internet2.middleware.grouper.privs.Privilege;
import edu.internet2.middleware.grouper.ws.GrouperWsConfig;
import edu.internet2.middleware.grouper.ws.util.GrouperWsVersionUtils;
import edu.internet2.middleware.grouper.ws.util.RestClientSettings;
import junit.textui.TestRunner;

/**
 * unit tests for attribute definition privileges in privilege_get and privilege_assign (GRP-7606)
 */
public class GrouperMcpAttributeDefPrivilegesTest extends GrouperTest {

  /**
   *
   */
  public GrouperMcpAttributeDefPrivilegesTest() {
    //empty
  }

  /**
   * @param name
   */
  public GrouperMcpAttributeDefPrivilegesTest(String name) {
    super(name);
  }

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GrouperMcpAttributeDefPrivilegesTest("testAssignGrantAndRevoke"));
  }

  /** json mapper */
  private static final ObjectMapper objectMapper = new ObjectMapper();

  /** grouper version */
  private static final GrouperVersion GROUPER_VERSION = GrouperVersion.valueOfIgnoreCase(
      GrouperWsConfig.retrieveConfig().propertyValueString("ws.testing.version"));

  /** a folder protected from MCP writes for these tests */
  private static final String PROTECTED_FOLDER = "test:mcpAttrDefPrivProtected";

  /** the folder of the test attribute definitions */
  private static final String PARENT_FOLDER = "test:mcpAttrDefPriv";

  /** SUBJ0 is ATTR_ADMIN */
  private static final String ADMIN_DEF = PARENT_FOLDER + ":adminDef";

  /** SUBJ0 can only view */
  private static final String VIEW_DEF = PARENT_FOLDER + ":viewDef";

  /** SUBJ0 cannot see */
  private static final String HIDDEN_DEF = PARENT_FOLDER + ":hiddenDef";

  /** SUBJ0 is ATTR_ADMIN, but the folder is protected */
  private static final String PROTECTED_DEF = PROTECTED_FOLDER + ":protectedDef";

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

    createAttributeDef(ADMIN_DEF, AttributeDefPrivilege.ATTR_ADMIN);
    createAttributeDef(VIEW_DEF, AttributeDefPrivilege.ATTR_VIEW);
    createAttributeDef(HIDDEN_DEF, null);
    createAttributeDef(PROTECTED_DEF, AttributeDefPrivilege.ATTR_ADMIN);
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
   * @param name attribute def name
   * @param privilege privilege to give SUBJ0, or null
   */
  private static void createAttributeDef(String name, Privilege privilege) {
    AttributeDef attributeDef = new AttributeDefSave(GrouperSession.staticGrouperSession())
        .assignName(name).assignCreateParentStemsIfNotExist(true).assignToGroup(true).save();
    if (privilege != null) {
      attributeDef.getPrivilegeDelegate().grantPriv(SubjectTestHelper.SUBJ0, privilege, false);
    }
  }

  /**
   * an OAuth auth user for SUBJ0 restricted to these readwrite folders and subjects
   * @param folders consented readwrite folders
   * @param subjects consented readwrite subjects, or null
   * @return the auth user
   */
  private static GrouperMcpAuthUser oauthAuthUser(List<String> folders, List<String> subjects) {
    GrouperMcpAuthUser authUser = new GrouperMcpAuthUser(SubjectTestHelper.SUBJ0);
    authUser.setOAuthAuthenticated(true);
    authUser.setConsentScopeReadwrite(true);
    authUser.setConsentReadwriteScopeRestricted(true);
    authUser.setConsentReadwriteFolders(folders);
    authUser.setConsentReadwriteSubjects(subjects);
    return authUser;
  }

  /**
   * privilege_assign as SUBJ0
   * @param arguments tool arguments
   * @param authUser the auth user, or null for a plain SUBJ0 auth user
   * @return the result
   */
  private static ObjectNode assignAsSubj0(ObjectNode arguments, GrouperMcpAuthUser authUser) {
    GrouperSession session = GrouperSession.start(SubjectTestHelper.SUBJ0);
    try {
      return GrouperMcpAssignGrouperPrivilegesLite.execute(arguments,
          authUser == null ? new GrouperMcpAuthUser(SubjectTestHelper.SUBJ0) : authUser);
    } finally {
      GrouperSession.stopQuietly(session);
    }
  }

  /**
   * privilege_get as SUBJ0
   * @param arguments tool arguments
   * @return the result
   */
  private static ObjectNode getAsSubj0(ObjectNode arguments) {
    GrouperSession session = GrouperSession.start(SubjectTestHelper.SUBJ0);
    try {
      return GrouperMcpGetGrouperPrivilegesLite.execute(arguments, new GrouperMcpAuthUser(SubjectTestHelper.SUBJ0));
    } finally {
      GrouperSession.stopQuietly(session);
    }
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
   * @param attributeDefName where
   * @param privilegeName which
   * @param allowed grant or revoke
   * @return privilege_assign arguments for SUBJ1
   */
  private static ObjectNode assignArguments(String attributeDefName, String privilegeName, boolean allowed) {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("attributeDefName", attributeDefName);
    arguments.put("subjectIdOrIdentifier", SubjectTestHelper.SUBJ1.getId());
    arguments.put("sourceId", SubjectTestHelper.SUBJ1.getSourceId());
    arguments.put("privilegeType", "attrDef");
    arguments.put("privilegeName", privilegeName);
    arguments.put("allowed", allowed);
    return arguments;
  }

  /**
   * @param name attribute def name
   * @return true if SUBJ1 has an immediate or effective attrRead
   */
  private static boolean subj1HasAttrRead(String name) {
    return AttributeDefFinder.findByName(name, true).getPrivilegeDelegate().hasAttrRead(SubjectTestHelper.SUBJ1);
  }

  /**
   * @param results privilege_get results
   * @return privilege names for SUBJ1
   */
  private static Set<String> subj1PrivilegeNames(JsonNode results) {
    Set<String> names = new HashSet<String>();
    for (JsonNode result : results) {
      if (SubjectTestHelper.SUBJ1.getId().equals(result.path("subjectId").asText())) {
        names.add(result.get("privilegeName").asText());
      }
    }
    return names;
  }

  /**
   * both tool definitions offer attribute definitions
   */
  public void testToolDefinitions() {
    for (ObjectNode toolDef : new ObjectNode[] {GrouperMcpGetGrouperPrivilegesLite.toolDefinition(),
        GrouperMcpAssignGrouperPrivilegesLite.toolDefinition()}) {
      JsonNode properties = toolDef.get("inputSchema").get("properties");
      assertNotNull(properties.get("attributeDefName"));
      assertTrue(properties.get("privilegeType").get("enum").toString().contains("\"attrDef\""));
      assertTrue(properties.get("privilegeName").get("description").asText().contains("attrDefAttrUpdate"));
    }
  }

  /**
   * grant and revoke, including when there is nothing to do
   * @throws Exception
   */
  public void testAssignGrantAndRevoke() throws Exception {
    JsonNode response = successJson(assignAsSubj0(assignArguments(ADMIN_DEF, "attrRead", true), null));
    assertEquals("SUCCESS_ALLOWED", response.get("resultCode").asText());
    assertEquals("attrRead", response.get("privilegeName").asText());
    assertEquals(ADMIN_DEF, response.get("attributeDefName").asText());
    assertTrue(subj1HasAttrRead(ADMIN_DEF));

    response = successJson(assignAsSubj0(assignArguments(ADMIN_DEF, "attrRead", true), null));
    assertEquals("SUCCESS_ALLOWED_ALREADY_EXISTED", response.get("resultCode").asText());

    response = successJson(assignAsSubj0(assignArguments(ADMIN_DEF, "attrRead", false), null));
    assertEquals("SUCCESS_NOT_ALLOWED", response.get("resultCode").asText());
    assertFalse(subj1HasAttrRead(ADMIN_DEF));

    response = successJson(assignAsSubj0(assignArguments(ADMIN_DEF, "attrRead", false), null));
    assertEquals("SUCCESS_NOT_ALLOWED_DIDNT_EXIST", response.get("resultCode").asText());
  }

  /**
   * assigning needs ATTR_ADMIN, and a caller who cannot see the attribute definition is not told it exists
   */
  public void testAssignNeedsAttrAdmin() {
    String error = errorText(assignAsSubj0(assignArguments(VIEW_DEF, "attrRead", true), null));
    assertTrue(error, error.contains("needs ATTR_ADMIN"));
    assertFalse(subj1HasAttrRead(VIEW_DEF));

    error = errorText(assignAsSubj0(assignArguments(HIDDEN_DEF, "attrRead", true), null));
    assertEquals(GrouperMcpResolvedTargetGate.GENERIC_DENIED_MESSAGE, error);
    assertFalse(subj1HasAttrRead(HIDDEN_DEF));
  }

  /**
   * an attribute definition in a protected folder cannot have its privileges changed through MCP
   */
  public void testAssignProtectedFolder() {
    errorText(assignAsSubj0(assignArguments(PROTECTED_DEF, "attrRead", true), null));
    assertFalse(subj1HasAttrRead(PROTECTED_DEF));
  }

  /**
   * OAuth readwrite scope: the attribute definition's folder and the subject must be in scope
   * @throws Exception
   */
  public void testAssignOAuthScope() throws Exception {
    errorText(assignAsSubj0(assignArguments(ADMIN_DEF, "attrRead", true),
        oauthAuthUser(Arrays.asList("test:somethingElse"), null)));
    assertFalse(subj1HasAttrRead(ADMIN_DEF));

    String error = errorText(assignAsSubj0(assignArguments(ADMIN_DEF, "attrRead", true),
        oauthAuthUser(Arrays.asList(PARENT_FOLDER), Arrays.asList("allowedSubjectOnly"))));
    assertTrue(error, error.contains("outside your consented read-write scope"));
    assertFalse(subj1HasAttrRead(ADMIN_DEF));

    successJson(assignAsSubj0(assignArguments(ADMIN_DEF, "attrRead", true),
        oauthAuthUser(Arrays.asList(PARENT_FOLDER), null)));
    assertTrue(subj1HasAttrRead(ADMIN_DEF));
  }

  /**
   * bad and conflicting arguments
   */
  public void testAssignArgumentErrors() {
    ObjectNode arguments = assignArguments(ADMIN_DEF, "attrRead", true);
    arguments.remove("attributeDefName");
    assertTrue(errorText(assignAsSubj0(arguments, null)).contains("One of groupName, stemName or attributeDefName"));

    arguments.put("stemName", PARENT_FOLDER);
    assertTrue(errorText(assignAsSubj0(arguments, null)).contains("attributeDefName is required"));

    arguments = assignArguments(ADMIN_DEF, "attrRead", true);
    arguments.put("groupName", PARENT_FOLDER + ":someGroup");
    assertTrue(errorText(assignAsSubj0(arguments, null)).contains("only one of"));

    arguments = assignArguments(ADMIN_DEF, "read", true);
    arguments.put("privilegeType", "access");
    assertTrue(errorText(assignAsSubj0(arguments, null)).contains("privilegeType must be attrDef"));

    arguments = assignArguments(ADMIN_DEF, "read", true);
    assertTrue(errorText(assignAsSubj0(arguments, null)).contains("Unknown attribute definition privilege"));

    arguments = assignArguments(PARENT_FOLDER + ":notThere", "attrRead", true);
    assertTrue(errorText(assignAsSubj0(arguments, null)).contains("not found"));
  }

  /**
   * privilege_get lists who has which privilege, for everyone, one subject, or one privilege
   * @throws Exception
   */
  public void testGet() throws Exception {
    AttributeDefFinder.findByName(ADMIN_DEF, true).getPrivilegeDelegate()
        .grantPriv(SubjectTestHelper.SUBJ1, AttributeDefPrivilege.ATTR_UPDATE, false);

    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("attributeDefName", ADMIN_DEF);
    JsonNode results = successJson(getAsSubj0(arguments));
    assertTrue(results.toString(), subj1PrivilegeNames(results).contains("attrUpdate"));
    for (JsonNode result : results) {
      assertEquals("attrDef", result.get("privilegeType").asText());
      assertEquals(ADMIN_DEF, result.get("attributeDefName").asText());
    }

    // one subject
    arguments.put("subjectIdOrIdentifier", SubjectTestHelper.SUBJ1.getId());
    arguments.put("sourceId", SubjectTestHelper.SUBJ1.getSourceId());
    results = successJson(getAsSubj0(arguments));
    assertTrue(results.toString(), subj1PrivilegeNames(results).contains("attrUpdate"));
    assertEquals(results.toString(), results.size(), subj1PrivilegeNames(results).size());

    // one privilege
    arguments = objectMapper.createObjectNode();
    arguments.put("attributeDefName", ADMIN_DEF);
    arguments.put("privilegeType", "attrDef");
    arguments.put("privilegeName", "attrUpdate");
    results = successJson(getAsSubj0(arguments));
    for (JsonNode result : results) {
      assertEquals("attrUpdate", result.get("privilegeName").asText());
    }
    assertTrue(results.toString(), subj1PrivilegeNames(results).contains("attrUpdate"));
  }

  /**
   * seeing the privileges needs ATTR_ADMIN.  a caller who cannot see the attribute definition is
   * not told it exists
   */
  public void testGetNeedsAttrAdmin() {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("attributeDefName", VIEW_DEF);
    assertTrue(errorText(getAsSubj0(arguments)).contains("needs ATTR_ADMIN"));

    arguments.put("attributeDefName", HIDDEN_DEF);
    assertEquals(GrouperMcpResolvedTargetGate.GENERIC_DENIED_MESSAGE, errorText(getAsSubj0(arguments)));
  }

  /**
   * bad and conflicting arguments
   */
  public void testGetArgumentErrors() {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("privilegeType", "attrDef");
    assertTrue(errorText(getAsSubj0(arguments)).contains("One of groupName, stemName or attributeDefName"));

    arguments.put("stemName", PARENT_FOLDER);
    assertTrue(errorText(getAsSubj0(arguments)).contains("attributeDefName is required"));

    arguments = objectMapper.createObjectNode();
    arguments.put("attributeDefName", ADMIN_DEF);
    arguments.put("privilegeName", "admin");
    assertTrue(errorText(getAsSubj0(arguments)).contains("Unknown attribute definition privilege"));
  }
}
