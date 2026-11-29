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

import java.util.HashSet;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.StemSave;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.attr.AttributeDefNameSave;
import edu.internet2.middleware.grouper.attr.AttributeDefSave;
import edu.internet2.middleware.grouper.attr.AttributeDefValueType;
import edu.internet2.middleware.grouper.audit.GrouperEngineBuiltin;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.helper.SubjectTestHelper;
import edu.internet2.middleware.grouper.hibernate.GrouperContext;
import edu.internet2.middleware.grouper.misc.GrouperVersion;
import edu.internet2.middleware.grouper.misc.SaveMode;
import edu.internet2.middleware.grouper.privs.AttributeDefPrivilege;
import edu.internet2.middleware.grouper.ws.GrouperWsConfig;
import edu.internet2.middleware.grouper.ws.util.GrouperWsVersionUtils;
import edu.internet2.middleware.grouper.ws.util.RestClientSettings;
import junit.textui.TestRunner;

/**
 * unit tests for GrouperMcpFindAttributeDefs (attribute_def_find MCP tool, GRP-7604)
 *
 * @author mchyzer
 */
public class GrouperMcpFindAttributeDefsTest extends GrouperTest {

  /**
   *
   */
  public GrouperMcpFindAttributeDefsTest() {
    //empty
  }

  /**
   * @param name
   */
  public GrouperMcpFindAttributeDefsTest(String name) {
    super(name);
  }

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GrouperMcpFindAttributeDefsTest("testFindByName"));
  }

  /** json mapper */
  private static final ObjectMapper objectMapper = new ObjectMapper();

  /** grouper version */
  private static final GrouperVersion GROUPER_VERSION = GrouperVersion.valueOfIgnoreCase(
      GrouperWsConfig.retrieveConfig().propertyValueString("ws.testing.version"));

  /** the folder of the test attribute definitions */
  private static final String PARENT_FOLDER = "test:mcpAttrDefFind";

  /** attribute definition SUBJ0 can view */
  private static final String VISIBLE_DEF = PARENT_FOLDER + ":visibleDef";

  /** attribute definition SUBJ0 cannot view */
  private static final String HIDDEN_DEF = PARENT_FOLDER + ":hiddenDef";

  /** attribute definition SUBJ0 can view, one folder down */
  private static final String SUB_DEF = PARENT_FOLDER + ":sub:subDef";

  /**
   * @see junit.framework.TestCase#setUp()
   */
  @Override
  protected void setUp() {
    super.setUp();
    RestClientSettings.resetData();
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("attributeDefs.create.grant.all.attrView", "false");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("attributeDefs.create.grant.all.attrRead", "false");
    GrouperWsVersionUtils.assignCurrentClientVersion(GROUPER_VERSION, new StringBuilder());
    GrouperContext.createNewDefaultContext(GrouperEngineBuiltin.MCP, false, false);

    new StemSave(GrouperSession.staticGrouperSession()).assignSaveMode(SaveMode.INSERT_OR_UPDATE)
        .assignName(PARENT_FOLDER + ":sub").assignCreateParentStemsIfNotExist(true).save();

    AttributeDef visibleDef = new AttributeDefSave(GrouperSession.staticGrouperSession())
        .assignName(VISIBLE_DEF).assignDescription("visible").assignValueType(AttributeDefValueType.timestamp)
        .assignMultiValued(true).assignToImmMembership(true).assignToGroupAssn(true).save();
    visibleDef.getPrivilegeDelegate().grantPriv(SubjectTestHelper.SUBJ0, AttributeDefPrivilege.ATTR_VIEW, false);
    new AttributeDefNameSave(GrouperSession.staticGrouperSession(), visibleDef)
        .assignName(PARENT_FOLDER + ":visibleName1").save();
    new AttributeDefNameSave(GrouperSession.staticGrouperSession(), visibleDef)
        .assignName(PARENT_FOLDER + ":visibleName2").save();

    new AttributeDefSave(GrouperSession.staticGrouperSession())
        .assignName(HIDDEN_DEF).assignToGroup(true).save();

    AttributeDef subDef = new AttributeDefSave(GrouperSession.staticGrouperSession())
        .assignName(SUB_DEF).assignToStem(true).save();
    subDef.getPrivilegeDelegate().grantPriv(SubjectTestHelper.SUBJ0, AttributeDefPrivilege.ATTR_VIEW, false);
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
   * run the tool as SUBJ0
   * @param arguments tool arguments
   * @return the result
   */
  private static ObjectNode executeAsSubj0(ObjectNode arguments) {
    GrouperSession session = GrouperSession.start(SubjectTestHelper.SUBJ0);
    try {
      return GrouperMcpFindAttributeDefs.execute(arguments, new GrouperMcpAuthUser(SubjectTestHelper.SUBJ0));
    } finally {
      GrouperSession.stopQuietly(session);
    }
  }

  /**
   * @param result tool result
   * @return the text of the result
   */
  private static String successText(ObjectNode result) {
    assertFalse("Expected success, got: " + result, result.get("isError").asBoolean());
    return result.get("content").get(0).get("text").asText();
  }

  /**
   * @param result tool result
   * @return the names of the attribute definitions found
   * @throws Exception if not json
   */
  private static Set<String> names(ObjectNode result) throws Exception {
    Set<String> names = new HashSet<String>();
    for (JsonNode attributeDefNode : objectMapper.readTree(successText(result))) {
      names.add(attributeDefNode.get("name").asText());
    }
    return names;
  }

  /**
   * the tool definition is well formed
   */
  public void testToolDefinition() {
    ObjectNode toolDef = GrouperMcpFindAttributeDefs.toolDefinition();
    assertEquals("attribute_def_find", toolDef.get("name").asText());
    assertNotNull(toolDef.get("description"));
    JsonNode properties = toolDef.get("inputSchema").get("properties");
    assertNotNull(properties.get("scope"));
    assertNotNull(properties.get("attributeDefName"));
    assertNotNull(properties.get("parentStemName"));
    assertNotNull(properties.get("parentStemNameScope"));
    assertNotNull(properties.get("includeAttributeDefNames"));
    assertNotNull(properties.get("pageSize"));
    assertNotNull(properties.get("pageNumber"));
  }

  /**
   * an exact name returns the settings of the attribute definition
   * @throws Exception
   */
  public void testFindByName() throws Exception {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("attributeDefName", VISIBLE_DEF);

    JsonNode results = objectMapper.readTree(successText(executeAsSubj0(arguments)));
    assertEquals(1, results.size());
    JsonNode attributeDefNode = results.get(0);
    assertEquals(VISIBLE_DEF, attributeDefNode.get("name").asText());
    assertEquals("visible", attributeDefNode.get("description").asText());
    assertEquals("attr", attributeDefNode.get("attributeDefType").asText());
    assertEquals("timestamp", attributeDefNode.get("valueType").asText());
    assertTrue(attributeDefNode.get("multiValued").asBoolean());
    assertFalse(attributeDefNode.get("multiAssignable").asBoolean());
    assertEquals(2, attributeDefNode.get("assignTo").size());
    assertEquals("group_asgn", attributeDefNode.get("assignTo").get(0).asText());
    assertEquals("imm_mem", attributeDefNode.get("assignTo").get(1).asText());
    assertNull("names only when asked for", attributeDefNode.get("attributeDefNames"));
  }

  /**
   * an attribute definition the caller cannot view is not returned
   * @throws Exception
   */
  public void testHiddenNotReturned() throws Exception {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("attributeDefName", HIDDEN_DEF);
    assertEquals("No attribute definitions found.", successText(executeAsSubj0(arguments)));

    arguments = objectMapper.createObjectNode();
    arguments.put("scope", PARENT_FOLDER);
    Set<String> names = names(executeAsSubj0(arguments));
    assertTrue(names.contains(VISIBLE_DEF));
    assertTrue(names.contains(SUB_DEF));
    assertFalse(names.contains(HIDDEN_DEF));
  }

  /**
   * a parent folder, one level or the whole subtree
   * @throws Exception
   */
  public void testFindByParentFolder() throws Exception {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("parentStemName", PARENT_FOLDER);
    arguments.put("parentStemNameScope", "ONE_LEVEL");
    Set<String> names = names(executeAsSubj0(arguments));
    assertTrue(names.contains(VISIBLE_DEF));
    assertFalse(names.contains(SUB_DEF));

    arguments.put("parentStemNameScope", "ALL_IN_SUBTREE");
    names = names(executeAsSubj0(arguments));
    assertTrue(names.contains(VISIBLE_DEF));
    assertTrue(names.contains(SUB_DEF));

    arguments.put("parentStemNameScope", "TWO_LEVELS");
    assertTrue(executeAsSubj0(arguments).get("isError").asBoolean());

    arguments = objectMapper.createObjectNode();
    arguments.put("parentStemName", PARENT_FOLDER + ":notThere");
    assertTrue(executeAsSubj0(arguments).get("isError").asBoolean());
  }

  /**
   * includeAttributeDefNames lists the names under each attribute definition
   * @throws Exception
   */
  public void testIncludeAttributeDefNames() throws Exception {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("attributeDefName", VISIBLE_DEF);
    arguments.put("includeAttributeDefNames", true);

    JsonNode attributeDefNode = objectMapper.readTree(successText(executeAsSubj0(arguments))).get(0);
    JsonNode namesNode = attributeDefNode.get("attributeDefNames");
    assertEquals(2, namesNode.size());
    Set<String> names = new HashSet<String>();
    for (JsonNode nameNode : namesNode) {
      names.add(nameNode.get("name").asText());
    }
    assertTrue(names.contains(PARENT_FOLDER + ":visibleName1"));
    assertTrue(names.contains(PARENT_FOLDER + ":visibleName2"));
    assertNull(attributeDefNode.get("attributeDefNamesTruncated"));
  }

  /**
   * paging
   * @throws Exception
   */
  public void testPaging() throws Exception {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("scope", PARENT_FOLDER);
    arguments.put("pageSize", 1);
    arguments.put("pageNumber", 1);
    Set<String> page1 = names(executeAsSubj0(arguments));
    assertEquals(1, page1.size());

    arguments.put("pageNumber", 2);
    Set<String> page2 = names(executeAsSubj0(arguments));
    assertEquals(1, page2.size());
    assertFalse(page1.equals(page2));
  }

  /**
   * splitScope needs a scope
   */
  public void testSplitScopeNeedsScope() {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("splitScope", true);
    assertTrue(executeAsSubj0(arguments).get("isError").asBoolean());
  }
}
