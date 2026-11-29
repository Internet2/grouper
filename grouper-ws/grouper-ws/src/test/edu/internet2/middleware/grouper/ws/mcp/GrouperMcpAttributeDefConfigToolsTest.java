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

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.StemSave;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.attr.AttributeDefName;
import edu.internet2.middleware.grouper.attr.AttributeDefNameSave;
import edu.internet2.middleware.grouper.attr.AttributeDefSave;
import edu.internet2.middleware.grouper.attr.AttributeDefScope;
import edu.internet2.middleware.grouper.attr.AttributeDefScopeType;
import edu.internet2.middleware.grouper.attr.AttributeDefType;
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
 * unit tests for attribute_def_action, attribute_def_scope and attribute_def_name_implication (GRP-7607)
 */
public class GrouperMcpAttributeDefConfigToolsTest extends GrouperTest {

  /**
   *
   */
  public GrouperMcpAttributeDefConfigToolsTest() {
    //empty
  }

  /**
   * @param name
   */
  public GrouperMcpAttributeDefConfigToolsTest(String name) {
    super(name);
  }

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GrouperMcpAttributeDefConfigToolsTest("testActions"));
  }

  /** json mapper */
  private static final ObjectMapper objectMapper = new ObjectMapper();

  /** grouper version */
  private static final GrouperVersion GROUPER_VERSION = GrouperVersion.valueOfIgnoreCase(
      GrouperWsConfig.retrieveConfig().propertyValueString("ws.testing.version"));

  /** a folder protected from MCP writes for these tests */
  private static final String PROTECTED_FOLDER = "test:mcpAttrDefConfigProtected";

  /** the folder of the test attribute definitions */
  private static final String PARENT_FOLDER = "test:mcpAttrDefConfig";

  /** attr type, SUBJ0 is ATTR_ADMIN */
  private static final String ATTR_DEF = PARENT_FOLDER + ":attrDef";

  /** perm type, SUBJ0 is ATTR_ADMIN */
  private static final String PERM_DEF = PARENT_FOLDER + ":permDef";

  /** attr type, SUBJ0 can only view */
  private static final String VIEW_DEF = PARENT_FOLDER + ":viewDef";

  /** attr type, SUBJ0 cannot see */
  private static final String HIDDEN_DEF = PARENT_FOLDER + ":hiddenDef";

  /** attr type in a protected folder, SUBJ0 is ATTR_ADMIN */
  private static final String PROTECTED_DEF = PROTECTED_FOLDER + ":protectedDef";

  /** names of the perm definition */
  private static final String PERM_ALL = PARENT_FOLDER + ":permAll";

  /** names of the perm definition */
  private static final String PERM_PART = PARENT_FOLDER + ":permPart";

  /** a name of the attr definition */
  private static final String ATTR_NAME = PARENT_FOLDER + ":attrName";

  /** a name of the attr definition */
  private static final String ATTR_NAME2 = PARENT_FOLDER + ":attrName2";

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
        .assignName(PARENT_FOLDER + ":sub").assignCreateParentStemsIfNotExist(true).save();
    new StemSave(GrouperSession.staticGrouperSession()).assignSaveMode(SaveMode.INSERT_OR_UPDATE)
        .assignName(PROTECTED_FOLDER).assignCreateParentStemsIfNotExist(true).save();

    AttributeDef attrDef = createAttributeDef(ATTR_DEF, AttributeDefType.attr, AttributeDefPrivilege.ATTR_ADMIN);
    createAttributeDefName(attrDef, ATTR_NAME);
    createAttributeDefName(attrDef, ATTR_NAME2);
    AttributeDef permDef = createAttributeDef(PERM_DEF, AttributeDefType.perm, AttributeDefPrivilege.ATTR_ADMIN);
    createAttributeDefName(permDef, PERM_ALL);
    createAttributeDefName(permDef, PERM_PART);
    createAttributeDef(VIEW_DEF, AttributeDefType.attr, AttributeDefPrivilege.ATTR_VIEW);
    createAttributeDef(HIDDEN_DEF, AttributeDefType.attr, null);
    createAttributeDef(PROTECTED_DEF, AttributeDefType.attr, AttributeDefPrivilege.ATTR_ADMIN);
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
   * @param type attr or perm
   * @param privilege privilege for SUBJ0, or null
   * @return the attribute definition, assignable to groups
   */
  private static AttributeDef createAttributeDef(String name, AttributeDefType type, Privilege privilege) {
    AttributeDef attributeDef = new AttributeDefSave(GrouperSession.staticGrouperSession())
        .assignName(name).assignCreateParentStemsIfNotExist(true).assignAttributeDefType(type)
        .assignToGroup(true).save();
    if (privilege != null) {
      attributeDef.getPrivilegeDelegate().grantPriv(SubjectTestHelper.SUBJ0, privilege, false);
    }
    return attributeDef;
  }

  /**
   * @param attributeDef the definition
   * @param name the name
   * @return the attribute def name
   */
  private static AttributeDefName createAttributeDefName(AttributeDef attributeDef, String name) {
    return new AttributeDefNameSave(GrouperSession.staticGrouperSession(), attributeDef)
        .assignName(name).assignCreateParentStemsIfNotExist(true).save();
  }

  /** which tool to run */
  private static enum Tool {
    /** attribute_def_action */
    ACTION,
    /** attribute_def_scope */
    SCOPE,
    /** attribute_def_name_implication */
    IMPLICATION
  }

  /**
   * run a tool as SUBJ0
   * @param tool which
   * @param arguments arguments
   * @param authUser auth user, or null for a plain SUBJ0 one
   * @return the result
   */
  private static ObjectNode executeAsSubj0(Tool tool, ObjectNode arguments, GrouperMcpAuthUser authUser) {
    GrouperSession session = GrouperSession.start(SubjectTestHelper.SUBJ0);
    try {
      GrouperMcpAuthUser theAuthUser = authUser == null ? new GrouperMcpAuthUser(SubjectTestHelper.SUBJ0) : authUser;
      switch (tool) {
        case ACTION:
          return GrouperMcpAttributeDefAction.execute(arguments, theAuthUser);
        case SCOPE:
          return GrouperMcpAttributeDefScope.execute(arguments, theAuthUser);
        default:
          return GrouperMcpAttributeDefNameImplication.execute(arguments, theAuthUser);
      }
    } finally {
      GrouperSession.stopQuietly(session);
    }
  }

  /**
   * @param folders consented readwrite folders
   * @return an OAuth auth user for SUBJ0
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
   * @param keyValues argument names and values
   * @return the arguments
   */
  private static ObjectNode args(String... keyValues) {
    ObjectNode arguments = objectMapper.createObjectNode();
    for (int i = 0; i < keyValues.length; i += 2) {
      arguments.put(keyValues[i], keyValues[i + 1]);
    }
    return arguments;
  }

  /**
   * @param name attribute definition name
   * @return its action names, as root
   */
  private static Set<String> actionNames(String name) {
    return new HashSet<String>(AttributeDefFinder.findByName(name, true)
        .getAttributeDefActionDelegate().allowedActionStrings());
  }

  /**
   * @param response a response with an actions array
   * @param actionName an action
   * @return its json
   */
  private static JsonNode actionNode(JsonNode response, String actionName) {
    for (JsonNode actionNode : response.get("actions")) {
      if (actionName.equals(actionNode.get("name").asText())) {
        return actionNode;
      }
    }
    return null;
  }

  /**
   * the three tool definitions are well formed, and get is the only read
   */
  public void testToolDefinitions() {
    assertEquals("attribute_def_action", GrouperMcpAttributeDefAction.toolDefinition().get("name").asText());
    assertEquals("attribute_def_scope", GrouperMcpAttributeDefScope.toolDefinition().get("name").asText());
    assertEquals("attribute_def_name_implication",
        GrouperMcpAttributeDefNameImplication.toolDefinition().get("name").asText());
    assertTrue(GrouperMcpAttributeDefConfigSupport.isGet(args("action", "get")));
    assertFalse(GrouperMcpAttributeDefConfigSupport.isGet(args("action", "addAction")));
    assertFalse(GrouperMcpAttributeDefConfigSupport.isGet(args("action", "GET")));
    assertFalse(GrouperMcpAttributeDefConfigSupport.isGet(objectMapper.createObjectNode()));
  }

  /**
   * add, list, imply and remove actions
   * @throws Exception
   */
  public void testActions() throws Exception {
    JsonNode response = successJson(executeAsSubj0(Tool.ACTION, args("action", "addAction",
        "attributeDefName", PERM_DEF, "actionName", "read"), null));
    assertEquals("INSERT", response.get("resultCode").asText());
    successJson(executeAsSubj0(Tool.ACTION, args("action", "addAction",
        "attributeDefName", PERM_DEF, "actionName", "admin"), null));
    assertEquals("NO_CHANGE", successJson(executeAsSubj0(Tool.ACTION, args("action", "addAction",
        "attributeDefName", PERM_DEF, "actionName", "read"), null)).get("resultCode").asText());
    assertTrue(actionNames(PERM_DEF).containsAll(Arrays.asList("assign", "read", "admin")));

    // admin implies read
    response = successJson(executeAsSubj0(Tool.ACTION, args("action", "addImplication",
        "attributeDefName", PERM_DEF, "actionName", "admin", "impliedActionName", "read"), null));
    assertEquals("INSERT", response.get("resultCode").asText());
    assertTrue(actionNode(response, "admin").get("impliesImmediate").toString().contains("\"read\""));
    assertTrue(actionNode(response, "read").get("impliedByImmediate").toString().contains("\"admin\""));

    // get shows the same
    response = successJson(executeAsSubj0(Tool.ACTION, args("action", "get", "attributeDefName", PERM_DEF), null));
    assertTrue(actionNode(response, "admin").get("implies").toString().contains("\"read\""));

    response = successJson(executeAsSubj0(Tool.ACTION, args("action", "removeImplication",
        "attributeDefName", PERM_DEF, "actionName", "admin", "impliedActionName", "read"), null));
    assertEquals("DELETE", response.get("resultCode").asText());
    assertEquals(0, actionNode(response, "admin").get("impliesImmediate").size());

    // nothing uses it, so it goes without the flag
    response = successJson(executeAsSubj0(Tool.ACTION, args("action", "removeAction",
        "attributeDefName", PERM_DEF, "actionName", "admin"), null));
    assertEquals("DELETE", response.get("resultCode").asText());
    assertFalse(actionNames(PERM_DEF).contains("admin"));
  }

  /**
   * an action used by assignments is only removed with alsoDeleteAssignments, and the refusal says what goes
   * @throws Exception
   */
  public void testRemoveActionWithAssignments() throws Exception {
    AttributeDef attrDef = AttributeDefFinder.findByName(ATTR_DEF, true);
    attrDef.getAttributeDefActionDelegate().addAction("custom");
    Group group = new GroupSave(GrouperSession.staticGrouperSession()).assignName(PARENT_FOLDER + ":group")
        .assignSaveMode(SaveMode.INSERT_OR_UPDATE).save();
    group.getAttributeDelegate().assignAttribute("custom", AttributeDefNameFinder.findByName(ATTR_NAME, true));

    String error = errorText(executeAsSubj0(Tool.ACTION, args("action", "removeAction",
        "attributeDefName", ATTR_DEF, "actionName", "custom"), null));
    assertTrue(error, error.startsWith("Not removed"));
    assertTrue(error, error.contains("1 assignment(s)"));
    assertTrue(actionNames(ATTR_DEF).contains("custom"));

    ObjectNode arguments = args("action", "removeAction", "attributeDefName", ATTR_DEF, "actionName", "custom");
    arguments.put(GrouperMcpAttributeDefAction.ALSO_DELETE_ARGUMENT, true);
    JsonNode response = successJson(executeAsSubj0(Tool.ACTION, arguments, null));
    assertEquals(1, response.get("alsoDeletedCounts").get("assignmentCount").asInt());
    assertFalse(actionNames(ATTR_DEF).contains("custom"));
  }

  /**
   * removing an action assigned in a protected folder is refused, even with the flag
   */
  public void testRemoveActionAssignedInProtectedFolder() {
    AttributeDef attrDef = AttributeDefFinder.findByName(ATTR_DEF, true);
    attrDef.getAttributeDefActionDelegate().addAction("custom2");
    Group group = new GroupSave(GrouperSession.staticGrouperSession()).assignName(PROTECTED_FOLDER + ":group")
        .assignSaveMode(SaveMode.INSERT_OR_UPDATE).save();
    group.getAttributeDelegate().assignAttribute("custom2", AttributeDefNameFinder.findByName(ATTR_NAME, true));

    ObjectNode arguments = args("action", "removeAction", "attributeDefName", ATTR_DEF, "actionName", "custom2");
    arguments.put(GrouperMcpAttributeDefAction.ALSO_DELETE_ARGUMENT, true);
    String error = errorText(executeAsSubj0(Tool.ACTION, arguments, null));
    assertTrue(error, error.contains("assigned to an object"));
    assertTrue(actionNames(ATTR_DEF).contains("custom2"));
  }

  /**
   * action argument errors
   */
  public void testActionErrors() {
    assertTrue(errorText(executeAsSubj0(Tool.ACTION, args("action", "addAction", "attributeDefName", PERM_DEF), null))
        .contains("actionName is required"));
    assertTrue(errorText(executeAsSubj0(Tool.ACTION, args("action", "addAction", "attributeDefName", PERM_DEF,
        "actionName", "a,b"), null)).contains("comma"));
    assertTrue(errorText(executeAsSubj0(Tool.ACTION, args("action", "addImplication", "attributeDefName", PERM_DEF,
        "actionName", "assign", "impliedActionName", "assign"), null)).contains("cannot imply itself"));
    assertTrue(errorText(executeAsSubj0(Tool.ACTION, args("action", "addImplication", "attributeDefName", PERM_DEF,
        "actionName", "assign", "impliedActionName", "notThere"), null)).contains("Both actions must be"));
    assertTrue(errorText(executeAsSubj0(Tool.ACTION, args("action", "rename", "attributeDefName", PERM_DEF), null))
        .contains("Unknown action"));
  }

  /**
   * add, list and remove scopes of each kind
   * @throws Exception
   */
  public void testScopes() throws Exception {
    JsonNode response = successJson(executeAsSubj0(Tool.SCOPE, args("action", "addScope",
        "attributeDefName", ATTR_DEF, "scopeType", "inFolder", "value", PARENT_FOLDER + ":sub"), null));
    assertEquals("INSERT", response.get("resultCode").asText());
    successJson(executeAsSubj0(Tool.SCOPE, args("action", "addScope",
        "attributeDefName", ATTR_DEF, "scopeType", "folderSubtree", "value", PARENT_FOLDER), null));
    successJson(executeAsSubj0(Tool.SCOPE, args("action", "addScope",
        "attributeDefName", ATTR_DEF, "scopeType", "nameEquals", "value", PARENT_FOLDER + ":someGroup"), null));
    successJson(executeAsSubj0(Tool.SCOPE, args("action", "addScope",
        "attributeDefName", ATTR_DEF, "scopeType", "sourceId", "value", SubjectTestHelper.SUBJ0.getSourceId()), null));
    successJson(executeAsSubj0(Tool.SCOPE, args("action", "addScope",
        "attributeDefName", ATTR_DEF, "scopeType", "requiresAttribute", "value", ATTR_NAME2), null));
    assertEquals("NO_CHANGE", successJson(executeAsSubj0(Tool.SCOPE, args("action", "addScope",
        "attributeDefName", ATTR_DEF, "scopeType", "nameEquals", "value", PARENT_FOLDER + ":someGroup"), null))
        .get("resultCode").asText());

    response = successJson(executeAsSubj0(Tool.SCOPE, args("action", "get", "attributeDefName", ATTR_DEF), null));
    Set<String> kinds = new HashSet<String>();
    for (JsonNode scopeNode : response.get("scopes")) {
      kinds.add(scopeNode.get("scopeType").asText() + "=" + scopeNode.get("value").asText());
    }
    assertTrue(kinds.toString(), kinds.contains("inFolder=" + PARENT_FOLDER + ":sub"));
    assertTrue(kinds.toString(), kinds.contains("folderSubtree=" + PARENT_FOLDER));
    assertTrue(kinds.toString(), kinds.contains("nameEquals=" + PARENT_FOLDER + ":someGroup"));
    assertTrue(kinds.toString(), kinds.contains("sourceId=" + SubjectTestHelper.SUBJ0.getSourceId()));
    assertTrue(kinds.toString(), kinds.contains("requiresAttribute=" + ATTR_NAME2));

    // remove by kind and value, and by id
    response = successJson(executeAsSubj0(Tool.SCOPE, args("action", "removeScope",
        "attributeDefName", ATTR_DEF, "scopeType", "inFolder", "value", PARENT_FOLDER + ":sub"), null));
    assertEquals("DELETE", response.get("resultCode").asText());
    String scopeId = null;
    for (AttributeDefScope attributeDefScope : AttributeDefFinder.findByName(ATTR_DEF, true)
        .getAttributeDefScopeDelegate().retrieveAttributeDefScopes()) {
      if (attributeDefScope.getAttributeDefScopeType() == AttributeDefScopeType.nameEquals) {
        scopeId = attributeDefScope.getId();
      }
    }
    successJson(executeAsSubj0(Tool.SCOPE, args("action", "removeScope", "attributeDefName", ATTR_DEF,
        "scopeId", scopeId), null));
    assertEquals(3, AttributeDefFinder.findByName(ATTR_DEF, true).getAttributeDefScopeDelegate()
        .retrieveAttributeDefScopes().size());
  }

  /**
   * scope argument errors
   */
  public void testScopeErrors() {
    assertTrue(errorText(executeAsSubj0(Tool.SCOPE, args("action", "addScope", "attributeDefName", ATTR_DEF), null))
        .contains("scopeType and value are required"));
    assertTrue(errorText(executeAsSubj0(Tool.SCOPE, args("action", "addScope", "attributeDefName", ATTR_DEF,
        "scopeType", "idEquals", "value", "x"), null)).contains("Unknown scopeType"));
    assertTrue(errorText(executeAsSubj0(Tool.SCOPE, args("action", "addScope", "attributeDefName", ATTR_DEF,
        "scopeType", "inFolder", "value", PARENT_FOLDER + ":notThere"), null)).contains("Folder not found"));
    assertTrue(errorText(executeAsSubj0(Tool.SCOPE, args("action", "addScope", "attributeDefName", ATTR_DEF,
        "scopeType", "sourceId", "value", "noSuchSource"), null)).contains("Subject source not found"));
  }

  /**
   * add, list and remove implied attribute names on a perm definition; refused on an attr one
   * @throws Exception
   */
  public void testNameImplications() throws Exception {
    JsonNode response = successJson(executeAsSubj0(Tool.IMPLICATION, args("action", "addImplication",
        "attributeDefNameName", PERM_ALL, "impliedAttributeDefNameName", PERM_PART), null));
    assertEquals("INSERT", response.get("resultCode").asText());
    assertTrue(response.get("impliesImmediate").toString().contains(PERM_PART));

    response = successJson(executeAsSubj0(Tool.IMPLICATION, args("action", "get",
        "attributeDefNameName", PERM_PART), null));
    assertTrue(response.get("impliedByImmediate").toString().contains(PERM_ALL));

    response = successJson(executeAsSubj0(Tool.IMPLICATION, args("action", "removeImplication",
        "attributeDefNameName", PERM_ALL, "impliedAttributeDefNameName", PERM_PART), null));
    assertEquals("DELETE", response.get("resultCode").asText());
    assertEquals(0, response.get("impliesImmediate").size());

    String error = errorText(executeAsSubj0(Tool.IMPLICATION, args("action", "addImplication",
        "attributeDefNameName", ATTR_NAME, "impliedAttributeDefNameName", ATTR_NAME2), null));
    assertTrue(error, error.contains("perm"));

    error = errorText(executeAsSubj0(Tool.IMPLICATION, args("action", "addImplication",
        "attributeDefNameName", PERM_ALL, "impliedAttributeDefNameName", PERM_ALL), null));
    assertTrue(error, error.contains("cannot imply itself"));
  }

  /**
   * reading needs ATTR_VIEW, writing ATTR_ADMIN; a caller who cannot see the definition is not told it exists
   */
  public void testPrivileges() throws Exception {
    successJson(executeAsSubj0(Tool.ACTION, args("action", "get", "attributeDefName", VIEW_DEF), null));
    successJson(executeAsSubj0(Tool.SCOPE, args("action", "get", "attributeDefName", VIEW_DEF), null));

    String error = errorText(executeAsSubj0(Tool.ACTION, args("action", "addAction",
        "attributeDefName", VIEW_DEF, "actionName", "x"), null));
    assertTrue(error, error.contains("needs ATTR_ADMIN"));
    assertFalse(actionNames(VIEW_DEF).contains("x"));

    error = errorText(executeAsSubj0(Tool.SCOPE, args("action", "addScope", "attributeDefName", VIEW_DEF,
        "scopeType", "nameEquals", "value", "a:b"), null));
    assertTrue(error, error.contains("needs ATTR_ADMIN"));

    assertEquals(GrouperMcpResolvedTargetGate.GENERIC_DENIED_MESSAGE, errorText(executeAsSubj0(Tool.ACTION,
        args("action", "get", "attributeDefName", HIDDEN_DEF), null)));
    assertEquals(GrouperMcpResolvedTargetGate.GENERIC_DENIED_MESSAGE, errorText(executeAsSubj0(Tool.SCOPE,
        args("action", "addScope", "attributeDefName", HIDDEN_DEF, "scopeType", "nameEquals", "value", "a:b"), null)));
  }

  /**
   * a definition in a protected folder, or outside the OAuth readwrite scope, cannot be changed
   */
  public void testProtectedFolderAndOAuthScope() throws Exception {
    errorText(executeAsSubj0(Tool.ACTION, args("action", "addAction", "attributeDefName", PROTECTED_DEF,
        "actionName", "x"), null));
    assertFalse(actionNames(PROTECTED_DEF).contains("x"));

    errorText(executeAsSubj0(Tool.ACTION, args("action", "addAction", "attributeDefName", ATTR_DEF,
        "actionName", "y"), oauthAuthUser(Arrays.asList("test:somethingElse"))));
    assertFalse(actionNames(ATTR_DEF).contains("y"));

    successJson(executeAsSubj0(Tool.ACTION, args("action", "addAction", "attributeDefName", ATTR_DEF,
        "actionName", "y"), oauthAuthUser(Arrays.asList(PARENT_FOLDER))));
    assertTrue(actionNames(ATTR_DEF).contains("y"));
  }

  /**
   * the confirmation summaries name what changes
   */
  public void testConfirmationSummaries() {
    String summary = GrouperToolConfirmationSummaries.attributeDefAction(args("action", "addImplication",
        "attributeDefName", PERM_DEF, "actionName", "admin", "impliedActionName", "read"));
    assertTrue(summary, summary.contains("make action 'admin' imply action 'read'"));

    summary = GrouperToolConfirmationSummaries.attributeDefScope(args("action", "addScope",
        "attributeDefName", ATTR_DEF, "scopeType", "inFolder", "value", PARENT_FOLDER));
    assertTrue(summary, summary.startsWith("Add scope 'inFolder' '" + PARENT_FOLDER + "'"));

    summary = GrouperToolConfirmationSummaries.attributeDefNameImplication(args("action", "addImplication",
        "attributeDefNameName", PERM_ALL, "impliedAttributeDefNameName", PERM_PART));
    assertTrue(summary, summary.startsWith("Make attribute name '" + PERM_ALL + "' imply '" + PERM_PART + "'"));
  }
}
