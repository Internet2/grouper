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

import org.apache.commons.lang3.StringUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.StemSave;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.attr.AttributeDefName;
import edu.internet2.middleware.grouper.attr.AttributeDefNameSave;
import edu.internet2.middleware.grouper.attr.AttributeDefSave;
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
import edu.internet2.middleware.grouper.privs.NamingPrivilege;
import edu.internet2.middleware.grouper.ws.GrouperWsConfig;
import edu.internet2.middleware.grouper.ws.util.GrouperWsVersionUtils;
import edu.internet2.middleware.grouper.ws.util.RestClientSettings;
import junit.textui.TestRunner;

/**
 * unit tests for GrouperMcpAttributeDefNameSave (attribute_def_name_save MCP tool, GRP-7604)
 *
 * @author mchyzer
 */
public class GrouperMcpAttributeDefNameSaveTest extends GrouperTest {

  /**
   *
   */
  public GrouperMcpAttributeDefNameSaveTest() {
    //empty
  }

  /**
   * @param name
   */
  public GrouperMcpAttributeDefNameSaveTest(String name) {
    super(name);
  }

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GrouperMcpAttributeDefNameSaveTest("testCreateAttributeDefNameSuccess"));
  }

  /** json mapper */
  private static final ObjectMapper objectMapper = new ObjectMapper();

  /** grouper version */
  private static final GrouperVersion GROUPER_VERSION = GrouperVersion.valueOfIgnoreCase(
      GrouperWsConfig.retrieveConfig().propertyValueString("ws.testing.version"));

  /** a folder protected from MCP writes for these tests */
  private static final String PROTECTED_FOLDER = "test:mcpAttrDefNameSaveProtected";

  /** the folder the tests create attribute def names in, SUBJ0 can create in it */
  private static final String PARENT_FOLDER = "test:mcpAttrDefNameSave";

  /** attribute definition SUBJ0 is ATTR_ADMIN on */
  private static final String ATTRIBUTE_DEF = PARENT_FOLDER + ":attrDef";

  /** attribute definition SUBJ0 has no privileges on */
  private static final String OTHER_ATTRIBUTE_DEF = PARENT_FOLDER + ":otherAttrDef";

  /** the attribute definition SUBJ0 is ATTR_ADMIN on */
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

    // SUBJ0 can create in the parent folder, and is ATTR_ADMIN on one attribute definition
    Stem parentStem = new StemSave(GrouperSession.staticGrouperSession())
        .assignSaveMode(SaveMode.INSERT_OR_UPDATE)
        .assignName(PARENT_FOLDER)
        .assignCreateParentStemsIfNotExist(true).save();
    parentStem.grantPriv(SubjectTestHelper.SUBJ0, NamingPrivilege.CREATE, false);

    this.attributeDef = new AttributeDefSave(GrouperSession.staticGrouperSession())
        .assignName(ATTRIBUTE_DEF).assignToGroup(true).save();
    this.attributeDef.getPrivilegeDelegate().grantPriv(SubjectTestHelper.SUBJ0, AttributeDefPrivilege.ATTR_ADMIN, false);

    new AttributeDefSave(GrouperSession.staticGrouperSession())
        .assignName(OTHER_ATTRIBUTE_DEF).assignToGroup(true).save();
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
      return GrouperMcpAttributeDefNameSave.execute(arguments,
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
   * @param name attribute def name name
   * @return the attribute def name as root, or null
   */
  private static AttributeDefName findAttributeDefName(String name) {
    return AttributeDefNameFinder.findByName(name, false);
  }

  /**
   * the tool definition is well formed
   */
  public void testToolDefinition() {
    ObjectNode toolDef = GrouperMcpAttributeDefNameSave.toolDefinition();
    assertEquals("attribute_def_name_save", toolDef.get("name").asText());
    assertNotNull(toolDef.get("description"));
    JsonNode properties = toolDef.get("inputSchema").get("properties");
    assertNotNull(properties.get("action"));
    assertNotNull(properties.get("attributeDefNameName"));
    assertNotNull(properties.get("attributeDefName"));
    assertNotNull(properties.get("displayExtension"));
    assertNotNull(properties.get("description"));
    assertNotNull(properties.get("createParentFoldersIfNotExist"));
    assertEquals(3, properties.get("action").get("enum").size());

    JsonNode required = toolDef.get("inputSchema").get("required");
    assertEquals(2, required.size());
    assertEquals("action", required.get(0).asText());
    assertEquals("attributeDefNameName", required.get(1).asText());
  }

  /**
   * createAttributeDefName makes a name under the attribute definition
   * @throws Exception
   */
  public void testCreateAttributeDefNameSuccess() throws Exception {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "createAttributeDefName");
    arguments.put("attributeDefNameName", PARENT_FOLDER + ":stamp");
    arguments.put("attributeDefName", ATTRIBUTE_DEF);
    arguments.put("displayExtension", "Stamp");
    arguments.put("description", "made by mcp");

    JsonNode response = successJson(executeAsSubj0(arguments, null));
    assertEquals("INSERT", response.get("resultCode").asText());
    assertEquals(PARENT_FOLDER + ":stamp", response.get("name").asText());
    assertEquals("Stamp", response.get("displayExtension").asText());
    assertEquals(ATTRIBUTE_DEF, response.get("attributeDefName").asText());

    AttributeDefName attributeDefName = findAttributeDefName(PARENT_FOLDER + ":stamp");
    assertNotNull(attributeDefName);
    assertEquals("Stamp", attributeDefName.getDisplayExtension());
    assertEquals("made by mcp", attributeDefName.getDescription());
    assertEquals(this.attributeDef.getId(), attributeDefName.getAttributeDefId());
    assertEquals(attributeDefName.getId(), response.get("uuid").asText());
  }

  /**
   * creating needs the attribute definition, and ATTR_ADMIN on it
   */
  public void testCreateAttributeDefNameErrors() {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "createAttributeDefName");
    arguments.put("attributeDefNameName", PARENT_FOLDER + ":noDef");
    assertTrue(errorText(executeAsSubj0(arguments, null)).contains("is required when creating"));

    arguments.put("attributeDefName", PARENT_FOLDER + ":notThere");
    assertTrue(errorText(executeAsSubj0(arguments, null)).contains("not found"));

    arguments.put("attributeDefName", OTHER_ATTRIBUTE_DEF);
    errorText(executeAsSubj0(arguments, null));
    assertNull(findAttributeDefName(PARENT_FOLDER + ":noDef"));
  }

  /**
   * createAttributeDefName fails when it already exists, and does not change it
   */
  public void testCreateAttributeDefNameAlreadyExists() {
    new AttributeDefNameSave(GrouperSession.staticGrouperSession(), this.attributeDef)
        .assignName(PARENT_FOLDER + ":existing").assignDescription("original").save();

    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "createAttributeDefName");
    arguments.put("attributeDefNameName", PARENT_FOLDER + ":existing");
    arguments.put("attributeDefName", ATTRIBUTE_DEF);
    arguments.put("description", "changed");

    assertTrue(errorText(executeAsSubj0(arguments, null)).contains("already exists"));
    assertEquals("original", findAttributeDefName(PARENT_FOLDER + ":existing").getDescription());
  }

  /**
   * createOrUpdateAttributeDefName creates it, then on an existing one only changes what is passed in
   * @throws Exception
   */
  public void testCreateOrUpdateAttributeDefName() throws Exception {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "createOrUpdateAttributeDefName");
    arguments.put("attributeDefNameName", PARENT_FOLDER + ":createOrUpdate");
    arguments.put("attributeDefName", ATTRIBUTE_DEF);
    arguments.put("displayExtension", "Create or update");
    arguments.put("description", "first");

    assertEquals("INSERT", successJson(executeAsSubj0(arguments, null)).get("resultCode").asText());

    // the attribute definition is not needed to update
    arguments = objectMapper.createObjectNode();
    arguments.put("action", "createOrUpdateAttributeDefName");
    arguments.put("attributeDefNameName", PARENT_FOLDER + ":createOrUpdate");
    arguments.put("description", "second");

    assertEquals("UPDATE", successJson(executeAsSubj0(arguments, null)).get("resultCode").asText());

    AttributeDefName attributeDefName = findAttributeDefName(PARENT_FOLDER + ":createOrUpdate");
    assertEquals("second", attributeDefName.getDescription());
    assertEquals("display name not passed in, so not changed", "Create or update", attributeDefName.getDisplayExtension());

    // it cannot be moved to another attribute definition
    arguments.put("attributeDefName", OTHER_ATTRIBUTE_DEF);
    assertTrue(errorText(executeAsSubj0(arguments, null)).contains("cannot be moved"));
  }

  /**
   * updateAttributeDefNamePart needs ATTR_ADMIN on the attribute definition, and changes only what
   * is passed in
   * @throws Exception
   */
  public void testUpdateAttributeDefNamePart() throws Exception {
    AttributeDef otherAttributeDef = AttributeDefFinder.findByName(OTHER_ATTRIBUTE_DEF, true);
    new AttributeDefNameSave(GrouperSession.staticGrouperSession(), otherAttributeDef)
        .assignName(PARENT_FOLDER + ":update").assignDisplayExtension("Before")
        .assignDescription("original description").save();

    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "updateAttributeDefNamePart");
    arguments.put("attributeDefNameName", PARENT_FOLDER + ":update");
    arguments.put("displayExtension", "After");

    errorText(executeAsSubj0(arguments, null));
    assertEquals("Before", findAttributeDefName(PARENT_FOLDER + ":update").getDisplayExtension());

    otherAttributeDef.getPrivilegeDelegate().grantPriv(SubjectTestHelper.SUBJ0, AttributeDefPrivilege.ATTR_ADMIN, false);

    assertEquals("UPDATE", successJson(executeAsSubj0(arguments, null)).get("resultCode").asText());
    AttributeDefName attributeDefName = findAttributeDefName(PARENT_FOLDER + ":update");
    assertEquals("After", attributeDefName.getDisplayExtension());
    assertEquals("original description", attributeDefName.getDescription());
  }

  /**
   * updateAttributeDefNamePart on one that is not there, or with nothing to change
   */
  public void testUpdateAttributeDefNamePartErrors() {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "updateAttributeDefNamePart");
    arguments.put("attributeDefNameName", PARENT_FOLDER + ":notThere");
    arguments.put("description", "x");
    assertTrue(errorText(executeAsSubj0(arguments, null)).contains("not found"));

    new AttributeDefNameSave(GrouperSession.staticGrouperSession(), this.attributeDef)
        .assignName(PARENT_FOLDER + ":nothingToChange").save();
    arguments = objectMapper.createObjectNode();
    arguments.put("action", "updateAttributeDefNamePart");
    arguments.put("attributeDefNameName", PARENT_FOLDER + ":nothingToChange");
    assertTrue(errorText(executeAsSubj0(arguments, null)).contains("displayExtension and/or description"));
  }

  /**
   * missing and bad arguments
   */
  public void testArgumentErrors() {
    assertTrue(errorText(executeAsSubj0(null, null)).contains("action is required"));

    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "createAttributeDefName");
    assertTrue(errorText(executeAsSubj0(arguments, null)).contains("attributeDefNameName is required"));

    arguments.put("attributeDefNameName", "noFolder");
    assertTrue(errorText(executeAsSubj0(arguments, null)).contains("must be in a folder"));

    arguments = objectMapper.createObjectNode();
    arguments.put("action", "renameAttributeDefName");
    arguments.put("attributeDefNameName", PARENT_FOLDER + ":x");
    assertTrue(errorText(executeAsSubj0(arguments, null)).contains("Unknown action"));
  }

  /**
   * a name in a protected folder cannot be created, nor one under an attribute definition in a
   * protected folder
   */
  public void testProtectedFolders() {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "createAttributeDefName");
    arguments.put("attributeDefNameName", "etc:mcpAttrDefNameSave");
    arguments.put("attributeDefName", ATTRIBUTE_DEF);
    errorText(executeAsSubj0(arguments, null));
    assertNull(findAttributeDefName("etc:mcpAttrDefNameSave"));

    arguments.put("attributeDefNameName", PROTECTED_FOLDER + ":child:name");
    arguments.put("createParentFoldersIfNotExist", true);
    errorText(executeAsSubj0(arguments, null));
    assertNull(findAttributeDefName(PROTECTED_FOLDER + ":child:name"));

    // the attribute definition is in a protected folder, the name is not
    AttributeDef protectedAttributeDef = new AttributeDefSave(GrouperSession.staticGrouperSession())
        .assignName(PROTECTED_FOLDER + ":protectedDef").assignCreateParentStemsIfNotExist(true)
        .assignToGroup(true).save();
    protectedAttributeDef.getPrivilegeDelegate().grantPriv(SubjectTestHelper.SUBJ0, AttributeDefPrivilege.ATTR_ADMIN, false);

    arguments = objectMapper.createObjectNode();
    arguments.put("action", "createAttributeDefName");
    arguments.put("attributeDefNameName", PARENT_FOLDER + ":underProtectedDef");
    arguments.put("attributeDefName", PROTECTED_FOLDER + ":protectedDef");
    errorText(executeAsSubj0(arguments, null));
    assertNull(findAttributeDefName(PARENT_FOLDER + ":underProtectedDef"));
  }

  /**
   * OAuth readwrite scope: the folder of the name and of the attribute definition must be in scope
   * @throws Exception
   */
  public void testOAuthScope() throws Exception {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "createAttributeDefName");
    arguments.put("attributeDefNameName", PARENT_FOLDER + ":scoped:name");
    arguments.put("attributeDefName", ATTRIBUTE_DEF);
    arguments.put("createParentFoldersIfNotExist", true);

    // scope is a different folder
    errorText(executeAsSubj0(arguments, oauthAuthUser(Arrays.asList("test:somethingElse"))));

    // the name's folder is in scope, but the attribute definition's is not
    errorText(executeAsSubj0(arguments, oauthAuthUser(Arrays.asList(PARENT_FOLDER + ":scoped"))));
    assertNull(findAttributeDefName(PARENT_FOLDER + ":scoped:name"));

    successJson(executeAsSubj0(arguments, oauthAuthUser(Arrays.asList(PARENT_FOLDER))));
    assertNotNull(findAttributeDefName(PARENT_FOLDER + ":scoped:name"));

    // an update of it is out of scope too
    arguments = objectMapper.createObjectNode();
    arguments.put("action", "updateAttributeDefNamePart");
    arguments.put("attributeDefNameName", PARENT_FOLDER + ":scoped:name");
    arguments.put("description", "changed");
    errorText(executeAsSubj0(arguments, oauthAuthUser(Arrays.asList("test:somethingElse"))));
    assertTrue(StringUtils.isBlank(findAttributeDefName(PARENT_FOLDER + ":scoped:name").getDescription()));
  }

  /**
   * the confirmation summary names the action and the attribute def name
   */
  public void testConfirmationSummary() {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "updateAttributeDefNamePart");
    arguments.put("attributeDefNameName", PARENT_FOLDER + ":summaryName");
    arguments.put("description", "new description");
    String summary = GrouperToolConfirmationSummaries.attributeDefNameSave(arguments);
    assertTrue(summary, summary.startsWith("Update attribute name"));
    assertTrue(summary, summary.contains(PARENT_FOLDER + ":summaryName"));
    assertTrue(summary, summary.contains("new description"));
  }
}
