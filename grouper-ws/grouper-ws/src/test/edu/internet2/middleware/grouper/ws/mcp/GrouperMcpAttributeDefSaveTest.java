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
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.StemSave;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.attr.AttributeDefName;
import edu.internet2.middleware.grouper.attr.AttributeDefNameSave;
import edu.internet2.middleware.grouper.attr.AttributeDefSave;
import edu.internet2.middleware.grouper.attr.AttributeDefValueType;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefFinder;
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
 * unit tests for GrouperMcpAttributeDefSave (attribute_def_save MCP tool, GRP-7604)
 *
 * @author mchyzer
 */
public class GrouperMcpAttributeDefSaveTest extends GrouperTest {

  /**
   *
   */
  public GrouperMcpAttributeDefSaveTest() {
    //empty
  }

  /**
   * @param name
   */
  public GrouperMcpAttributeDefSaveTest(String name) {
    super(name);
  }

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GrouperMcpAttributeDefSaveTest("testCreateAttributeDefSuccess"));
  }

  /** json mapper */
  private static final ObjectMapper objectMapper = new ObjectMapper();

  /** grouper version */
  private static final GrouperVersion GROUPER_VERSION = GrouperVersion.valueOfIgnoreCase(
      GrouperWsConfig.retrieveConfig().propertyValueString("ws.testing.version"));

  /** a folder protected from MCP writes for these tests */
  private static final String PROTECTED_FOLDER = "test:mcpAttrDefSaveProtected";

  /** the folder the tests create attribute definitions in, SUBJ0 can create in it */
  private static final String PARENT_FOLDER = "test:mcpAttrDefSave";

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

    // SUBJ0 can create in the parent folder, and nothing else
    Stem parentStem = new StemSave(GrouperSession.staticGrouperSession())
        .assignSaveMode(SaveMode.INSERT_OR_UPDATE)
        .assignName(PARENT_FOLDER)
        .assignCreateParentStemsIfNotExist(true).save();
    parentStem.grantPriv(SubjectTestHelper.SUBJ0, NamingPrivilege.CREATE, false);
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
      return GrouperMcpAttributeDefSave.execute(arguments,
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
   * @return the attribute def as root, or null
   */
  private static AttributeDef findAttributeDef(String name) {
    return AttributeDefFinder.findByName(name, false);
  }

  /**
   * @param values assign to values
   * @return the json array
   */
  private static ArrayNode assignTo(String... values) {
    ArrayNode arrayNode = objectMapper.createArrayNode();
    for (String value : values) {
      arrayNode.add(value);
    }
    return arrayNode;
  }

  /**
   * the tool definition is well formed
   */
  public void testToolDefinition() {
    ObjectNode toolDef = GrouperMcpAttributeDefSave.toolDefinition();
    assertEquals("attribute_def_save", toolDef.get("name").asText());
    assertNotNull(toolDef.get("description"));
    JsonNode properties = toolDef.get("inputSchema").get("properties");
    assertNotNull(properties.get("action"));
    assertNotNull(properties.get("attributeDefName"));
    assertNotNull(properties.get("description"));
    assertNotNull(properties.get("attributeDefType"));
    assertNotNull(properties.get("valueType"));
    assertNotNull(properties.get("multiValued"));
    assertNotNull(properties.get("multiAssignable"));
    assertNotNull(properties.get("assignTo"));
    assertNotNull(properties.get("createParentFoldersIfNotExist"));
    assertNull("privileges are not offered", properties.get("privAllRead"));
    assertNull("attributeDefPublic is not offered", properties.get("attributeDefPublic"));
    assertEquals(3, properties.get("action").get("enum").size());
    assertEquals(12, properties.get("assignTo").get("items").get("enum").size());

    JsonNode required = toolDef.get("inputSchema").get("required");
    assertEquals(2, required.size());
    assertEquals("action", required.get(0).asText());
    assertEquals("attributeDefName", required.get(1).asText());
  }

  /**
   * createAttributeDef makes an attribute definition with the settings passed in, like the one in
   * the ticket: timestamp, multi valued, assignable to immediate memberships
   * @throws Exception
   */
  public void testCreateAttributeDefSuccess() throws Exception {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "createAttributeDef");
    arguments.put("attributeDefName", PARENT_FOLDER + ":stampDef");
    arguments.put("description", "made by mcp");
    arguments.put("valueType", "timestamp");
    arguments.put("multiValued", true);
    arguments.set("assignTo", assignTo("imm_mem"));

    JsonNode response = successJson(executeAsSubj0(arguments, null));
    assertEquals("INSERT", response.get("resultCode").asText());
    assertEquals(PARENT_FOLDER + ":stampDef", response.get("name").asText());
    assertEquals("attr", response.get("attributeDefType").asText());
    assertEquals("timestamp", response.get("valueType").asText());
    assertTrue(response.get("multiValued").asBoolean());
    assertFalse(response.get("multiAssignable").asBoolean());
    assertEquals(1, response.get("assignTo").size());
    assertEquals("imm_mem", response.get("assignTo").get(0).asText());

    AttributeDef attributeDef = findAttributeDef(PARENT_FOLDER + ":stampDef");
    assertNotNull(attributeDef);
    assertEquals("made by mcp", attributeDef.getDescription());
    assertEquals(AttributeDefValueType.timestamp, attributeDef.getValueType());
    assertTrue(attributeDef.isMultiValued());
    assertTrue(attributeDef.isAssignToImmMembership());
    assertFalse(attributeDef.isAssignToGroup());
    assertEquals(attributeDef.getId(), response.get("uuid").asText());
  }

  /**
   * createAttributeDef fails when it already exists, and does not change it
   */
  public void testCreateAttributeDefAlreadyExists() {
    new AttributeDefSave(GrouperSession.staticGrouperSession()).assignName(PARENT_FOLDER + ":existing")
        .assignToGroup(true).assignDescription("original").save();

    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "createAttributeDef");
    arguments.put("attributeDefName", PARENT_FOLDER + ":existing");
    arguments.put("description", "changed");
    arguments.set("assignTo", assignTo("group"));

    assertTrue(errorText(executeAsSubj0(arguments, null)).contains("already exists"));
    assertEquals("original", findAttributeDef(PARENT_FOLDER + ":existing").getDescription());
  }

  /**
   * creating needs CREATE on the parent folder
   */
  public void testCreateAttributeDefNoPrivilege() {
    new StemSave(GrouperSession.staticGrouperSession()).assignName("test:mcpAttrDefSaveNoPriv")
        .assignCreateParentStemsIfNotExist(true).save();

    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "createAttributeDef");
    arguments.put("attributeDefName", "test:mcpAttrDefSaveNoPriv:def");
    arguments.set("assignTo", assignTo("group"));

    errorText(executeAsSubj0(arguments, null));
    assertNull(findAttributeDef("test:mcpAttrDefSaveNoPriv:def"));
  }

  /**
   * creating needs assignTo, and marker cannot be multi valued
   */
  public void testCreateAttributeDefValidation() {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "createAttributeDef");
    arguments.put("attributeDefName", PARENT_FOLDER + ":noAssignTo");
    assertTrue(errorText(executeAsSubj0(arguments, null)).contains("assignTo is required"));
    assertNull(findAttributeDef(PARENT_FOLDER + ":noAssignTo"));

    arguments.set("assignTo", assignTo("group"));
    arguments.put("multiValued", true);
    errorText(executeAsSubj0(arguments, null));
    assertNull(findAttributeDef(PARENT_FOLDER + ":noAssignTo"));
  }

  /**
   * createOrUpdateAttributeDef creates it, then on an existing one only changes what is passed in,
   * and assignTo replaces what is there
   * @throws Exception
   */
  public void testCreateOrUpdateAttributeDef() throws Exception {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "createOrUpdateAttributeDef");
    arguments.put("attributeDefName", PARENT_FOLDER + ":createOrUpdate");
    arguments.put("description", "first");
    arguments.put("valueType", "string");
    arguments.set("assignTo", assignTo("group", "stem"));

    assertEquals("INSERT", successJson(executeAsSubj0(arguments, null)).get("resultCode").asText());

    // SUBJ0 created it, so has ATTR_ADMIN on it.  only the description is passed in this time
    arguments = objectMapper.createObjectNode();
    arguments.put("action", "createOrUpdateAttributeDef");
    arguments.put("attributeDefName", PARENT_FOLDER + ":createOrUpdate");
    arguments.put("description", "second");

    assertEquals("UPDATE", successJson(executeAsSubj0(arguments, null)).get("resultCode").asText());

    AttributeDef attributeDef = findAttributeDef(PARENT_FOLDER + ":createOrUpdate");
    assertEquals("second", attributeDef.getDescription());
    assertEquals("not passed in, so not changed", AttributeDefValueType.string, attributeDef.getValueType());
    assertTrue(attributeDef.isAssignToGroup());
    assertTrue(attributeDef.isAssignToStem());

    // assignTo replaces the list
    arguments = objectMapper.createObjectNode();
    arguments.put("action", "createOrUpdateAttributeDef");
    arguments.put("attributeDefName", PARENT_FOLDER + ":createOrUpdate");
    arguments.set("assignTo", assignTo("member"));
    successJson(executeAsSubj0(arguments, null));

    attributeDef = findAttributeDef(PARENT_FOLDER + ":createOrUpdate");
    assertTrue(attributeDef.isAssignToMember());
    assertFalse(attributeDef.isAssignToGroup());
    assertFalse(attributeDef.isAssignToStem());
    assertEquals("second", attributeDef.getDescription());
  }

  /**
   * updateAttributeDefPart needs ATTR_ADMIN, and changes only what is passed in
   * @throws Exception
   */
  public void testUpdateAttributeDefPart() throws Exception {
    AttributeDef attributeDef = new AttributeDefSave(GrouperSession.staticGrouperSession())
        .assignName(PARENT_FOLDER + ":update").assignToGroup(true)
        .assignDescription("original description").save();

    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "updateAttributeDefPart");
    arguments.put("attributeDefName", PARENT_FOLDER + ":update");
    arguments.put("multiAssignable", true);

    // CREATE on the folder is not enough to change an attribute definition
    errorText(executeAsSubj0(arguments, null));
    assertFalse(findAttributeDef(PARENT_FOLDER + ":update").isMultiAssignable());

    attributeDef.getPrivilegeDelegate().grantPriv(SubjectTestHelper.SUBJ0, AttributeDefPrivilege.ATTR_ADMIN, false);

    assertEquals("UPDATE", successJson(executeAsSubj0(arguments, null)).get("resultCode").asText());
    attributeDef = findAttributeDef(PARENT_FOLDER + ":update");
    assertTrue(attributeDef.isMultiAssignable());
    assertTrue(attributeDef.isAssignToGroup());
    assertEquals("original description", attributeDef.getDescription());
  }

  /**
   * updateAttributeDefPart on one that is not there, or with nothing to change, or changing the type
   */
  public void testUpdateAttributeDefPartErrors() {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "updateAttributeDefPart");
    arguments.put("attributeDefName", PARENT_FOLDER + ":notThere");
    arguments.put("description", "x");
    assertTrue(errorText(executeAsSubj0(arguments, null)).contains("not found"));

    AttributeDef attributeDef = new AttributeDefSave(GrouperSession.staticGrouperSession())
        .assignName(PARENT_FOLDER + ":nothingToChange").assignToGroup(true).save();
    attributeDef.getPrivilegeDelegate().grantPriv(SubjectTestHelper.SUBJ0, AttributeDefPrivilege.ATTR_ADMIN, false);

    arguments = objectMapper.createObjectNode();
    arguments.put("action", "updateAttributeDefPart");
    arguments.put("attributeDefName", PARENT_FOLDER + ":nothingToChange");
    assertTrue(errorText(executeAsSubj0(arguments, null)).contains("needs at least one"));

    arguments.put("attributeDefType", "perm");
    assertTrue(errorText(executeAsSubj0(arguments, null)).contains("attributeDefType cannot be changed"));
  }

  /**
   * the value type cannot be changed once values are assigned, but can be before
   * @throws Exception
   */
  public void testValueTypeChange() throws Exception {

    // no values yet, so it can change
    AttributeDef noValuesDef = new AttributeDefSave(GrouperSession.staticGrouperSession())
        .assignName(PARENT_FOLDER + ":noValuesDef").assignToGroup(true)
        .assignValueType(AttributeDefValueType.string).save();
    noValuesDef.getPrivilegeDelegate().grantPriv(SubjectTestHelper.SUBJ0, AttributeDefPrivilege.ATTR_ADMIN, false);

    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "updateAttributeDefPart");
    arguments.put("attributeDefName", PARENT_FOLDER + ":noValuesDef");
    arguments.put("valueType", "integer");

    successJson(executeAsSubj0(arguments, null));
    assertEquals(AttributeDefValueType.integer, findAttributeDef(PARENT_FOLDER + ":noValuesDef").getValueType());

    // a value is assigned, so it cannot
    AttributeDef attributeDef = new AttributeDefSave(GrouperSession.staticGrouperSession())
        .assignName(PARENT_FOLDER + ":valueTypeDef").assignToGroup(true)
        .assignValueType(AttributeDefValueType.string).save();
    attributeDef.getPrivilegeDelegate().grantPriv(SubjectTestHelper.SUBJ0, AttributeDefPrivilege.ATTR_ADMIN, false);
    AttributeDefName attributeDefName = new AttributeDefNameSave(GrouperSession.staticGrouperSession(), attributeDef)
        .assignName(PARENT_FOLDER + ":valueTypeName").save();

    Group group = new GroupSave(GrouperSession.staticGrouperSession()).assignName(PARENT_FOLDER + ":group").save();
    group.getAttributeValueDelegate().assignValue(attributeDefName.getName(), "abc");

    arguments = objectMapper.createObjectNode();
    arguments.put("action", "updateAttributeDefPart");
    arguments.put("attributeDefName", PARENT_FOLDER + ":valueTypeDef");
    arguments.put("valueType", "integer");
    String error = errorText(executeAsSubj0(arguments, null));
    assertTrue(error, error.contains("valueType cannot be changed"));
    assertEquals(AttributeDefValueType.string, findAttributeDef(PARENT_FOLDER + ":valueTypeDef").getValueType());
  }

  /**
   * missing and bad arguments
   */
  public void testArgumentErrors() {
    assertTrue(errorText(executeAsSubj0(null, null)).contains("action is required"));

    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "createAttributeDef");
    assertTrue(errorText(executeAsSubj0(arguments, null)).contains("attributeDefName is required"));

    arguments.put("attributeDefName", "noFolder");
    assertTrue(errorText(executeAsSubj0(arguments, null)).contains("must be in a folder"));

    arguments.put("attributeDefName", PARENT_FOLDER + ":x");
    arguments.set("assignTo", assignTo("groups"));
    assertTrue(errorText(executeAsSubj0(arguments, null)).contains("Unknown assignTo value"));

    arguments.set("assignTo", assignTo());
    assertTrue(errorText(executeAsSubj0(arguments, null)).contains("at least one"));

    arguments.set("assignTo", assignTo("group"));
    arguments.put("valueType", "date");
    assertTrue(errorText(executeAsSubj0(arguments, null)).contains("Unknown valueType"));

    arguments.remove("valueType");
    arguments.put("attributeDefType", "attribute");
    assertTrue(errorText(executeAsSubj0(arguments, null)).contains("Unknown attributeDefType"));

    arguments = objectMapper.createObjectNode();
    arguments.put("action", "renameAttributeDef");
    arguments.put("attributeDefName", PARENT_FOLDER + ":x");
    assertTrue(errorText(executeAsSubj0(arguments, null)).contains("Unknown action"));
    assertNull(findAttributeDef(PARENT_FOLDER + ":x"));
  }

  /**
   * attribute definitions in etc and in a protected folder cannot be created or changed,
   * including through a parent folder that would be created
   */
  public void testProtectedFolders() {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "createAttributeDef");
    arguments.put("attributeDefName", "etc:mcpAttrDefSave");
    arguments.set("assignTo", assignTo("group"));
    errorText(executeAsSubj0(arguments, null));
    assertNull(findAttributeDef("etc:mcpAttrDefSave"));

    arguments.put("attributeDefName", PROTECTED_FOLDER + ":child:def");
    arguments.put("createParentFoldersIfNotExist", true);
    errorText(executeAsSubj0(arguments, null));
    assertNull(findAttributeDef(PROTECTED_FOLDER + ":child:def"));

    // an existing one in a protected folder cannot be changed, even by an ATTR_ADMIN
    AttributeDef attributeDef = new AttributeDefSave(GrouperSession.staticGrouperSession())
        .assignName(PROTECTED_FOLDER + ":existingDef").assignCreateParentStemsIfNotExist(true)
        .assignToGroup(true).save();
    attributeDef.getPrivilegeDelegate().grantPriv(SubjectTestHelper.SUBJ0, AttributeDefPrivilege.ATTR_ADMIN, false);

    arguments = objectMapper.createObjectNode();
    arguments.put("action", "updateAttributeDefPart");
    arguments.put("attributeDefName", PROTECTED_FOLDER + ":existingDef");
    arguments.put("description", "changed");
    errorText(executeAsSubj0(arguments, null));
    assertTrue(StringUtils.isBlank(findAttributeDef(PROTECTED_FOLDER + ":existingDef").getDescription()));
  }

  /**
   * OAuth readwrite scope: the parent folder must be in scope
   * @throws Exception
   */
  public void testOAuthScope() throws Exception {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "createAttributeDef");
    arguments.put("attributeDefName", PARENT_FOLDER + ":scopedDef");
    arguments.set("assignTo", assignTo("group"));

    errorText(executeAsSubj0(arguments, oauthAuthUser(Arrays.asList("test:somethingElse"))));
    assertNull(findAttributeDef(PARENT_FOLDER + ":scopedDef"));

    successJson(executeAsSubj0(arguments, oauthAuthUser(Arrays.asList(PARENT_FOLDER))));
    assertNotNull(findAttributeDef(PARENT_FOLDER + ":scopedDef"));

    // an update of it is out of scope too
    arguments = objectMapper.createObjectNode();
    arguments.put("action", "updateAttributeDefPart");
    arguments.put("attributeDefName", PARENT_FOLDER + ":scopedDef");
    arguments.put("description", "changed");
    errorText(executeAsSubj0(arguments, oauthAuthUser(Arrays.asList("test:somethingElse"))));
    assertTrue(StringUtils.isBlank(findAttributeDef(PARENT_FOLDER + ":scopedDef").getDescription()));
  }

  /**
   * the confirmation summary names the action and the attribute definition
   */
  public void testConfirmationSummary() {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("action", "createAttributeDef");
    arguments.put("attributeDefName", PARENT_FOLDER + ":summaryDef");
    arguments.put("valueType", "timestamp");
    String summary = GrouperToolConfirmationSummaries.attributeDefSave(arguments);
    assertTrue(summary, summary.startsWith("Create attribute definition"));
    assertTrue(summary, summary.contains(PARENT_FOLDER + ":summaryDef"));
    assertTrue(summary, summary.contains("timestamp"));
  }
}
