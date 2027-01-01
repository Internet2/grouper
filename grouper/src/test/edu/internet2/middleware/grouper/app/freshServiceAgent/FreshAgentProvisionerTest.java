package edu.internet2.middleware.grouper.app.freshServiceAgent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.TreeSet;

import com.fasterxml.jackson.databind.JsonNode;

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.StemSave;
import edu.internet2.middleware.grouper.app.freshServiceRequester.FreshRequesterMockServiceHandler;
import edu.internet2.middleware.grouper.app.freshServiceRequester.FreshRequesterUser;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningAttributeValue;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningBaseTest;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningOutput;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningService;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningObjectChangeAction;
import edu.internet2.middleware.grouper.cfg.dbConfig.GrouperDbConfig;
import edu.internet2.middleware.grouper.helper.SubjectTestHelper;
import edu.internet2.middleware.grouper.hibernate.HibernateSession;
import edu.internet2.middleware.grouper.misc.GrouperStartup;
import edu.internet2.middleware.grouper.misc.SaveMode;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.config.ConfigPropertiesCascadeBase;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSync;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncDao;
import junit.textui.TestRunner;

public class FreshAgentProvisionerTest extends GrouperProvisioningBaseTest {

  public static void main(String[] args) {

    FreshAgentMockServiceHandler.ensureFreshserviceMockTables();
    TestRunner.run(new FreshAgentProvisionerTest("testRetrieveAgentUserByCustomAttribute"));

    System.exit(0);
  }

  @Override
  public String defaultConfigId() {
    return "freshAgentProvisioner";
  }

  public static boolean startTomcat = false;

  public FreshAgentProvisionerTest(String name) {
    super(name);
  }

  @Override
  protected void setUp() {
    super.setUp();

    FreshAgentMockServiceHandler.ensureFreshserviceMockTables();

    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_group").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_user").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_role").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_user_ws").executeSql();
  }

  /**
   * roles are read-only in Freshservice, so the mock roles are inserted with sql
   * @param roleId
   * @param name
   */
  private static void insertMockRole(long roleId, String name) {
    new GcDbAccess().connectionName("grouper").sql("insert into mock_freshagent_role (id, name, description) values (?, ?, ?)")
        .addBindVar(roleId).addBindVar(name).addBindVar("role " + name).executeSql();
  }

  /**
   * Freshservice requires a role when an agent is created, so assign one and create
   * @param freshAgentUser
   * @return the created agent
   */
  private static FreshAgentUser createAgentUserWithRole(FreshAgentUser freshAgentUser) {
    freshAgentUser.assignRole(1L, "entire_helpdesk");
    return FreshAgentApiCommands.createAgentUser("freshServiceDev", freshAgentUser, true);
  }

  public void testRetrieveAgentGroups() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    // insert some groups directly into the mock table
    new GcDbAccess().connectionName("grouper").sql("insert into mock_freshagent_group (id, name, description) values (1001, 'IT Support', 'IT support team group')").executeSql();
    new GcDbAccess().connectionName("grouper").sql("insert into mock_freshagent_group (id, name, description) values (1002, 'HR Team', 'Human resources department')").executeSql();
    new GcDbAccess().connectionName("grouper").sql("insert into mock_freshagent_group (id, name, description) values (1003, 'Engineering', 'Engineering department')").executeSql();

    List<FreshAgentGroup> groups = FreshAgentApiCommands.retrieveAgentGroups("freshServiceDev");

    assertEquals(3, groups.size());

    Map<Long, FreshAgentGroup> groupById = new HashMap<Long, FreshAgentGroup>();
    for (FreshAgentGroup group : groups) {
      groupById.put(group.getId(), group);
    }

    FreshAgentGroup group1001 = groupById.get(1001L);
    assertNotNull(group1001);
    assertEquals("IT Support", group1001.getName());
    assertEquals("IT support team group", group1001.getDescription());

    FreshAgentGroup group1002 = groupById.get(1002L);
    assertNotNull(group1002);
    assertEquals("HR Team", group1002.getName());
    assertEquals("Human resources department", group1002.getDescription());

    FreshAgentGroup group1003 = groupById.get(1003L);
    assertNotNull(group1003);
    assertEquals("Engineering", group1003.getName());
    assertEquals("Engineering department", group1003.getDescription());
  }

  public void testRetrieveAgentGroup() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    // insert a group directly into the mock table
    new GcDbAccess().connectionName("grouper").sql("insert into mock_freshagent_group (id, name, description) values (1001, 'IT Support', 'IT support team group')").executeSql();

    // retrieve existing group
    FreshAgentGroup group = FreshAgentApiCommands.retrieveAgentGroup("freshServiceDev", 1001L);

    assertNotNull(group);
    assertEquals(1001L, (long)group.getId());
    assertEquals("IT Support", group.getName());
    assertEquals("IT support team group", group.getDescription());

    // retrieve non-existing group should return null
    FreshAgentGroup notFound = FreshAgentApiCommands.retrieveAgentGroup("freshServiceDev", 9999L);

    assertNull(notFound);
  }

  public void testCreateAgentGroup() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    FreshAgentGroup groupToCreate = new FreshAgentGroup();
    groupToCreate.setName("Branch Managers");
    groupToCreate.setDescription("Agent group for branch managers across all locations");

    // create the group
    FreshAgentGroup createdGroup = FreshAgentApiCommands.createAgentGroup("freshServiceDev", groupToCreate);

    assertNotNull(createdGroup);
    assertTrue(createdGroup.getId() > 0);
    assertEquals("Branch Managers", createdGroup.getName());
    assertEquals("Agent group for branch managers across all locations", createdGroup.getDescription());

    // verify it can be retrieved
    FreshAgentGroup retrievedGroup = FreshAgentApiCommands.retrieveAgentGroup("freshServiceDev", createdGroup.getId());

    assertNotNull(retrievedGroup);
    assertEquals(createdGroup.getId(), retrievedGroup.getId());
    assertEquals("Branch Managers", retrievedGroup.getName());
    assertEquals("Agent group for branch managers across all locations", retrievedGroup.getDescription());

    // creating a group with the same name should throw an exception (409)
    FreshAgentGroup duplicateGroup = new FreshAgentGroup();
    duplicateGroup.setName("Branch Managers");
    duplicateGroup.setDescription("duplicate");

    try {
      FreshAgentApiCommands.createAgentGroup("freshServiceDev", duplicateGroup);
      fail("Should have thrown exception for duplicate group name");
    } catch (RuntimeException e) {
      assertTrue(e.getMessage().contains("already exists"));
    }
  }

  public void testDeleteAgentGroup() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    // create a group to delete
    FreshAgentGroup groupToCreate = new FreshAgentGroup();
    groupToCreate.setName("Temp Group");
    groupToCreate.setDescription("Temporary group for delete test");

    FreshAgentGroup createdGroup = FreshAgentApiCommands.createAgentGroup("freshServiceDev", groupToCreate);
    assertNotNull(createdGroup);
    assertTrue(createdGroup.getId() > 0);

    // verify it exists
    FreshAgentGroup retrievedGroup = FreshAgentApiCommands.retrieveAgentGroup("freshServiceDev", createdGroup.getId());
    assertNotNull(retrievedGroup);

    // delete the group
    FreshAgentApiCommands.deleteAgentGroup("freshServiceDev", createdGroup.getId());

    // verify it no longer exists
    FreshAgentGroup deletedGroup = FreshAgentApiCommands.retrieveAgentGroup("freshServiceDev", createdGroup.getId());
    assertNull(deletedGroup);

    // delete again should not throw an error (404 is acceptable)
    FreshAgentApiCommands.deleteAgentGroup("freshServiceDev", createdGroup.getId());
  }

  public void testUpdateAgentGroup() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    // create a group to update
    FreshAgentGroup groupToCreate = new FreshAgentGroup();
    groupToCreate.setName("Original Name");
    groupToCreate.setDescription("Original description");

    FreshAgentGroup createdGroup = FreshAgentApiCommands.createAgentGroup("freshServiceDev", groupToCreate);
    assertNotNull(createdGroup);
    assertTrue(createdGroup.getId() > 0);

    // update name only
    FreshAgentGroup groupToUpdate = new FreshAgentGroup();
    groupToUpdate.setId(createdGroup.getId());
    groupToUpdate.setName("Human Resources");

    Map<String, ProvisioningObjectChangeAction> fieldsToUpdate = new LinkedHashMap<String, ProvisioningObjectChangeAction>();
    fieldsToUpdate.put("name", ProvisioningObjectChangeAction.update);

    FreshAgentGroup updatedGroup = FreshAgentApiCommands.updateAgentGroup("freshServiceDev", groupToUpdate, fieldsToUpdate);

    assertNotNull(updatedGroup);
    assertEquals(createdGroup.getId(), updatedGroup.getId());
    assertEquals("Human Resources", updatedGroup.getName());
    assertEquals("Original description", updatedGroup.getDescription());

    // update description only
    FreshAgentGroup groupToUpdate2 = new FreshAgentGroup();
    groupToUpdate2.setId(createdGroup.getId());
    groupToUpdate2.setDescription("Agent group for HR employees");

    Map<String, ProvisioningObjectChangeAction> fieldsToUpdate2 = new LinkedHashMap<String, ProvisioningObjectChangeAction>();
    fieldsToUpdate2.put("description", ProvisioningObjectChangeAction.update);

    FreshAgentGroup updatedGroup2 = FreshAgentApiCommands.updateAgentGroup("freshServiceDev", groupToUpdate2, fieldsToUpdate2);

    assertNotNull(updatedGroup2);
    assertEquals(createdGroup.getId(), updatedGroup2.getId());
    assertEquals("Human Resources", updatedGroup2.getName());
    assertEquals("Agent group for HR employees", updatedGroup2.getDescription());

    // update both name and description
    FreshAgentGroup groupToUpdate3 = new FreshAgentGroup();
    groupToUpdate3.setId(createdGroup.getId());
    groupToUpdate3.setName("Engineering");
    groupToUpdate3.setDescription("Engineering department group");

    Map<String, ProvisioningObjectChangeAction> fieldsToUpdate3 = new LinkedHashMap<String, ProvisioningObjectChangeAction>();
    fieldsToUpdate3.put("name", ProvisioningObjectChangeAction.update);
    fieldsToUpdate3.put("description", ProvisioningObjectChangeAction.update);

    FreshAgentGroup updatedGroup3 = FreshAgentApiCommands.updateAgentGroup("freshServiceDev", groupToUpdate3, fieldsToUpdate3);

    assertNotNull(updatedGroup3);
    assertEquals(createdGroup.getId(), updatedGroup3.getId());
    assertEquals("Engineering", updatedGroup3.getName());
    assertEquals("Engineering department group", updatedGroup3.getDescription());

    // verify via retrieve that the final state persisted
    FreshAgentGroup retrievedGroup = FreshAgentApiCommands.retrieveAgentGroup("freshServiceDev", createdGroup.getId());
    assertNotNull(retrievedGroup);
    assertEquals("Engineering", retrievedGroup.getName());
    assertEquals("Engineering department group", retrievedGroup.getDescription());

    // update non-existing group should throw an exception
    FreshAgentGroup nonExistingGroup = new FreshAgentGroup();
    nonExistingGroup.setId(9999L);
    nonExistingGroup.setName("Does Not Exist");

    Map<String, ProvisioningObjectChangeAction> fieldsToUpdate4 = new LinkedHashMap<String, ProvisioningObjectChangeAction>();
    fieldsToUpdate4.put("name", ProvisioningObjectChangeAction.update);

    try {
      FreshAgentApiCommands.updateAgentGroup("freshServiceDev", nonExistingGroup, fieldsToUpdate4);
      fail("Should have thrown exception for non-existing group");
    } catch (RuntimeException e) {
      assertTrue(e.getMessage().contains("does not exist"));
    }
  }

  public void testRetrieveAgentUsers() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    // insert some users directly into the mock table
    new GcDbAccess().connectionName("grouper")
        .sql("insert into mock_freshagent_user (id, email, first_name, last_name, active) values (2001, 'jsmith@test.edu', 'John', 'Smith', 'T')")
        .executeSql();
    new GcDbAccess().connectionName("grouper")
        .sql("insert into mock_freshagent_user (id, email, first_name, last_name, active) values (2002, 'jdoe@test.edu', 'Jane', 'Doe', 'T')")
        .executeSql();
    new GcDbAccess().connectionName("grouper")
        .sql("insert into mock_freshagent_user (id, email, first_name, last_name, active) values (2003, 'bwilson@test.edu', 'Bob', 'Wilson', 'F')")
        .executeSql();

    List<FreshAgentUser> users = FreshAgentApiCommands.retrieveAgentUsers("freshServiceDev", true);

    assertEquals(3, users.size());

    Map<Long, FreshAgentUser> userById = new HashMap<Long, FreshAgentUser>();
    for (FreshAgentUser user : users) {
      userById.put(user.getId(), user);
    }

    FreshAgentUser user2001 = userById.get(2001L);
    assertNotNull(user2001);
    assertEquals("jsmith@test.edu", user2001.getEmail());
    assertEquals("John", user2001.getFirstName());
    assertEquals("Smith", user2001.getLastName());
    assertEquals(Boolean.TRUE, user2001.getActive());

    FreshAgentUser user2002 = userById.get(2002L);
    assertNotNull(user2002);
    assertEquals("jdoe@test.edu", user2002.getEmail());
    assertEquals("Jane", user2002.getFirstName());
    assertEquals("Doe", user2002.getLastName());
    assertEquals(Boolean.TRUE, user2002.getActive());

    FreshAgentUser user2003 = userById.get(2003L);
    assertNotNull(user2003);
    assertEquals("bwilson@test.edu", user2003.getEmail());
    assertEquals("Bob", user2003.getFirstName());
    assertEquals("Wilson", user2003.getLastName());
    assertEquals(Boolean.FALSE, user2003.getActive());
  }

  public void testRetrieveAgentUser() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    // insert a user directly into the mock table
    new GcDbAccess().connectionName("grouper")
        .sql("insert into mock_freshagent_user (id, email, first_name, last_name, active) values (2001, 'jsmith@test.edu', 'John', 'Smith', 'T')")
        .executeSql();

    // retrieve existing user
    FreshAgentUser user = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", 2001L, false);

    assertNotNull(user);
    assertEquals(2001L, (long)user.getId());
    assertEquals("jsmith@test.edu", user.getEmail());
    assertEquals("John", user.getFirstName());
    assertEquals("Smith", user.getLastName());
    assertEquals(Boolean.TRUE, user.getActive());

    // retrieve non-existing user should return null
    FreshAgentUser notFound = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", 9999L, false);

    assertNull(notFound);
  }

  public void testRetrieveAgentUserByEmail() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    // insert some users directly into the mock table
    new GcDbAccess().connectionName("grouper")
        .sql("insert into mock_freshagent_user (id, email, first_name, last_name, active) values (2001, 'jsmith@test.edu', 'John', 'Smith', 'T')")
        .executeSql();
    new GcDbAccess().connectionName("grouper")
        .sql("insert into mock_freshagent_user (id, email, first_name, last_name, active) values (2002, 'jdoe@test.edu', 'Jane', 'Doe', 'T')")
        .executeSql();

    // retrieve existing user by email
    FreshAgentUser user = FreshAgentApiCommands.retrieveAgentUserByEmail("freshServiceDev", "jsmith@test.edu", false);

    assertNotNull(user);
    assertEquals(2001L, (long)user.getId());
    assertEquals("jsmith@test.edu", user.getEmail());
    assertEquals("John", user.getFirstName());
    assertEquals("Smith", user.getLastName());

    // retrieve non-existing email should return null
    FreshAgentUser notFound = FreshAgentApiCommands.retrieveAgentUserByEmail("freshServiceDev", "nobody@test.edu", false);

    assertNull(notFound);
  }

  public void testRetrieveAgentUserByCustomAttribute() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    // insert some users directly into the mock table with custom_fields JSON
    // pennId is numeric (no quotes around the value in JSON)
    new GcDbAccess().connectionName("grouper")
        .sql("insert into mock_freshagent_user (id, email, first_name, last_name, active, custom_fields) values (2001, 'jsmith@test.edu', 'John', 'Smith', 'T', '{\"pennId\":12345678,\"pennkey\":\"jsmith\"}')")
        .executeSql();
    new GcDbAccess().connectionName("grouper")
        .sql("insert into mock_freshagent_user (id, email, first_name, last_name, active, custom_fields) values (2002, 'jdoe@test.edu', 'Jane', 'Doe', 'T', '{\"pennId\":87654321,\"pennkey\":\"jdoe\"}')")
        .executeSql();
    new GcDbAccess().connectionName("grouper")
        .sql("insert into mock_freshagent_user (id, email, first_name, last_name, active, custom_fields) values (2003, 'bwilson@test.edu', 'Bob', 'Wilson', 'T', null)")
        .executeSql();

    // retrieve existing user by custom field pennId as Long
    FreshAgentUser user = FreshAgentApiCommands.retrieveAgentUserByAttribute("freshServiceDev", "customField_pennId", 12345678L);

    assertNotNull(user);
    assertEquals(2001L, (long)user.getId());
    assertEquals("jsmith@test.edu", user.getEmail());
    assertEquals("John", user.getFirstName());
    assertEquals("Smith", user.getLastName());
    assertNotNull(user.getCustomFields());
    assertEquals(12345678L, user.getCustomFields().get("pennId"));
    assertEquals("jsmith", user.getCustomFields().get("pennkey"));

    // retrieve by a different custom field pennkey (String)
    FreshAgentUser user2 = FreshAgentApiCommands.retrieveAgentUserByAttribute("freshServiceDev", "customField_pennkey", "jdoe");

    assertNotNull(user2);
    assertEquals(2002L, (long)user2.getId());
    assertEquals("jdoe@test.edu", user2.getEmail());

    // retrieve non-existing custom field value should return null
    FreshAgentUser notFound = FreshAgentApiCommands.retrieveAgentUserByAttribute("freshServiceDev", "customField_pennId", 99999999L);

    assertNull(notFound);

    // retrieve by custom field when user has no custom_fields should return null
    FreshAgentUser notFoundNull = FreshAgentApiCommands.retrieveAgentUserByAttribute("freshServiceDev", "customField_pennId", 11111111L);

    assertNull(notFoundNull);
  }

  public void testCreateAgentUser() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    Map<String, Object> customFields = new HashMap<String, Object>();
    customFields.put("pennkey", "jsmith");
    customFields.put("penn_id", "12345678");

    FreshAgentUser userToCreate = new FreshAgentUser();
    userToCreate.setFirstName("John");
    userToCreate.setLastName("Smith");
    userToCreate.setEmail("jsmith@test.edu");
    userToCreate.setActive(true);
    userToCreate.setJobTitle("Worker");
    userToCreate.setDepartmentId(39000211201L);
    userToCreate.setCustomFields(customFields);

    // create the user
    FreshAgentUser createdUser = createAgentUserWithRole(userToCreate);

    assertNotNull(createdUser);
    assertTrue(createdUser.getId() > 0);
    assertEquals("John", createdUser.getFirstName());
    assertEquals("Smith", createdUser.getLastName());
    assertEquals("jsmith@test.edu", createdUser.getEmail());
    assertEquals("Worker", createdUser.getJobTitle());

    // verify it can be retrieved
    FreshAgentUser retrievedUser = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", createdUser.getId(), false);

    assertNotNull(retrievedUser);
    assertEquals(createdUser.getId(), retrievedUser.getId());
    assertEquals("John", retrievedUser.getFirstName());
    assertEquals("Smith", retrievedUser.getLastName());
    assertEquals("jsmith@test.edu", retrievedUser.getEmail());
    assertEquals("Worker", retrievedUser.getJobTitle());
    assertNotNull(retrievedUser.getCustomFields());
    assertEquals("jsmith", retrievedUser.getCustomFields().get("pennkey"));
    assertEquals("12345678", retrievedUser.getCustomFields().get("penn_id"));

    // creating a user with the same email should update the existing user
    FreshAgentUser duplicateUser = new FreshAgentUser();
    duplicateUser.setFirstName("Johnny");
    duplicateUser.setLastName("Smythe");
    duplicateUser.setEmail("jsmith@test.edu");
    duplicateUser.setJobTitle("Senior Worker");

    FreshAgentUser updatedUser = createAgentUserWithRole(duplicateUser);

    assertNotNull(updatedUser);
    // should be the same user id as the original
    assertEquals(createdUser.getId(), updatedUser.getId());
    // should have the updated fields
    assertEquals("Johnny", updatedUser.getFirstName());
    assertEquals("Smythe", updatedUser.getLastName());
    assertEquals("jsmith@test.edu", updatedUser.getEmail());
    assertEquals("Senior Worker", updatedUser.getJobTitle());

    // calling the helper directly with a duplicate email should throw an exception (409)
    FreshAgentUser duplicateUser2 = new FreshAgentUser();
    duplicateUser2.setFirstName("Jane");
    duplicateUser2.setLastName("Doe");
    duplicateUser2.setEmail("jsmith@test.edu");
    duplicateUser2.assignRole(1L, "entire_helpdesk");

    try {
      FreshAgentApiCommands.createAgentUserHelper("freshServiceDev", duplicateUser2);
      fail("Should have thrown exception for duplicate email");
    } catch (RuntimeException e) {
      assertTrue(e.getMessage().contains("already exists"));
    }
  }

  public void testDeactivateAgentUser() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    // create a user to deactivate
    FreshAgentUser userToCreate = new FreshAgentUser();
    userToCreate.setFirstName("John");
    userToCreate.setLastName("Smith");
    userToCreate.setEmail("jsmith@test.edu");
    userToCreate.setActive(true);

    FreshAgentUser createdUser = createAgentUserWithRole(userToCreate);
    assertNotNull(createdUser);
    assertTrue(createdUser.getId() > 0);

    // verify active is true
    FreshAgentUser retrievedUser = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", createdUser.getId(), false);
    assertNotNull(retrievedUser);
    assertEquals(Boolean.TRUE, retrievedUser.getActive());

    // deactivate the user
    FreshAgentApiCommands.deactivateAgentUser("freshServiceDev", createdUser.getId());

    // verify user still exists but active is now false (pass true to include inactive)
    FreshAgentUser deactivatedUser = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", createdUser.getId(), true);
    assertNotNull(deactivatedUser);
    assertEquals(createdUser.getId(), deactivatedUser.getId());
    assertEquals("jsmith@test.edu", deactivatedUser.getEmail());
    assertEquals(Boolean.FALSE, deactivatedUser.getActive());

    // deactivate again should not throw an error (still 204 since user exists but inactive)
    FreshAgentApiCommands.deactivateAgentUser("freshServiceDev", createdUser.getId());

    // deactivate non-existing user should not throw an error (404 is acceptable)
    FreshAgentApiCommands.deactivateAgentUser("freshServiceDev", 9999L);
  }

  public void testForgetAgentUser() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    // create a user to forget
    FreshAgentUser userToCreate = new FreshAgentUser();
    userToCreate.setFirstName("John");
    userToCreate.setLastName("Smith");
    userToCreate.setEmail("jsmith@test.edu");
    userToCreate.setActive(true);

    FreshAgentUser createdUser = createAgentUserWithRole(userToCreate);
    assertNotNull(createdUser);
    assertTrue(createdUser.getId() > 0);

    // verify it exists
    FreshAgentUser retrievedUser = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", createdUser.getId(), false);
    assertNotNull(retrievedUser);

    // forget (permanently delete) the user
    FreshAgentApiCommands.forgetAgentUser("freshServiceDev", createdUser.getId());

    // verify it no longer exists
    FreshAgentUser forgottenUser = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", createdUser.getId(), false);
    assertNull(forgottenUser);

    // forget again should not throw an error (404 is acceptable)
    FreshAgentApiCommands.forgetAgentUser("freshServiceDev", createdUser.getId());
  }

  public void testUpdateAgentUser() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    // create a user to update
    Map<String, Object> customFields = new HashMap<String, Object>();
    customFields.put("pennkey", "jsmith");
    customFields.put("penn_id", "12345678");

    FreshAgentUser userToCreate = new FreshAgentUser();
    userToCreate.setFirstName("John");
    userToCreate.setLastName("Smith");
    userToCreate.setEmail("jsmith@test.edu");
    userToCreate.setActive(true);
    userToCreate.setJobTitle("Worker");
    userToCreate.setDepartmentId(39000211201L);
    userToCreate.setCustomFields(customFields);

    FreshAgentUser createdUser = createAgentUserWithRole(userToCreate);
    assertNotNull(createdUser);
    assertTrue(createdUser.getId() > 0);

    // update email only
    FreshAgentUser userToUpdate = new FreshAgentUser();
    userToUpdate.setId(createdUser.getId());
    userToUpdate.setEmail("jsmith2@upenn.edu");

    Set<String> fieldsToUpdate = new java.util.LinkedHashSet<String>();
    fieldsToUpdate.add("email");

    FreshAgentUser updatedUser = FreshAgentApiCommands.updateAgentUser("freshServiceDev", userToUpdate, fieldsToUpdate);

    assertNotNull(updatedUser);
    assertEquals(createdUser.getId(), updatedUser.getId());
    assertEquals("jsmith2@upenn.edu", updatedUser.getEmail());
    assertEquals("John", updatedUser.getFirstName());
    assertEquals("Smith", updatedUser.getLastName());
    assertEquals("Worker", updatedUser.getJobTitle());

    // verify via retrieve
    FreshAgentUser retrievedUser = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", createdUser.getId(), false);
    assertNotNull(retrievedUser);
    assertEquals("jsmith2@upenn.edu", retrievedUser.getEmail());
    assertEquals("John", retrievedUser.getFirstName());
    assertEquals("Smith", retrievedUser.getLastName());
    assertEquals("Worker", retrievedUser.getJobTitle());

    // update multiple fields including custom_fields
    Map<String, Object> updatedCustomFields = new HashMap<String, Object>();
    updatedCustomFields.put("pennkey", "jsmith2");
    updatedCustomFields.put("penn_id", "12345679");

    FreshAgentUser userToUpdate2 = new FreshAgentUser();
    userToUpdate2.setId(createdUser.getId());
    userToUpdate2.setFirstName("Johnny");
    userToUpdate2.setJobTitle("Manager");
    userToUpdate2.setCustomFields(updatedCustomFields);

    Set<String> fieldsToUpdate2 = new java.util.LinkedHashSet<String>();
    fieldsToUpdate2.add("firstName");
    fieldsToUpdate2.add("jobTitle");
    fieldsToUpdate2.add("customField_pennkey");
    fieldsToUpdate2.add("customField_penn_id");

    FreshAgentUser updatedUser2 = FreshAgentApiCommands.updateAgentUser("freshServiceDev", userToUpdate2, fieldsToUpdate2);

    assertNotNull(updatedUser2);
    assertEquals(createdUser.getId(), updatedUser2.getId());
    assertEquals("Johnny", updatedUser2.getFirstName());
    assertEquals("Smith", updatedUser2.getLastName());
    assertEquals("jsmith2@upenn.edu", updatedUser2.getEmail());
    assertEquals("Manager", updatedUser2.getJobTitle());
    assertNotNull(updatedUser2.getCustomFields());
    assertEquals("jsmith2", updatedUser2.getCustomFields().get("pennkey"));
    assertEquals("12345679", updatedUser2.getCustomFields().get("penn_id"));

    // verify via retrieve that final state persisted
    FreshAgentUser retrievedUser2 = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", createdUser.getId(), false);
    assertNotNull(retrievedUser2);
    assertEquals("Johnny", retrievedUser2.getFirstName());
    assertEquals("Smith", retrievedUser2.getLastName());
    assertEquals("jsmith2@upenn.edu", retrievedUser2.getEmail());
    assertEquals("Manager", retrievedUser2.getJobTitle());
    assertNotNull(retrievedUser2.getCustomFields());
    assertEquals("jsmith2", retrievedUser2.getCustomFields().get("pennkey"));
    assertEquals("12345679", retrievedUser2.getCustomFields().get("penn_id"));

    // update non-existing user should throw an exception
    FreshAgentUser nonExistingUser = new FreshAgentUser();
    nonExistingUser.setId(9999L);
    nonExistingUser.setFirstName("Nobody");

    Set<String> fieldsToUpdate3 = new java.util.LinkedHashSet<String>();
    fieldsToUpdate3.add("firstName");

    try {
      FreshAgentApiCommands.updateAgentUser("freshServiceDev", nonExistingUser, fieldsToUpdate3);
      fail("Should have thrown exception for non-existing user");
    } catch (RuntimeException e) {
      assertTrue(e.getMessage().contains("does not exist"));
    }
  }

  public void testAddGroupMembership() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    // create a group and a user
    FreshAgentGroup groupToCreate = new FreshAgentGroup();
    groupToCreate.setName("IT Support");
    groupToCreate.setDescription("IT support team");

    FreshAgentGroup createdGroup = FreshAgentApiCommands.createAgentGroup("freshServiceDev", groupToCreate);
    assertNotNull(createdGroup);

    FreshAgentUser userToCreate = new FreshAgentUser();
    userToCreate.setFirstName("John");
    userToCreate.setLastName("Smith");
    userToCreate.setEmail("jsmith@test.edu");

    FreshAgentUser createdUser = createAgentUserWithRole(userToCreate);
    assertNotNull(createdUser);

    // verify no memberships exist yet
    int count = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from mock_freshagent_membership where group_id = ? and user_id = ?")
        .addBindVar(createdGroup.getId()).addBindVar(createdUser.getId())
        .select(int.class);
    assertEquals(0, count);

    // add membership
    FreshAgentApiCommands.addGroupMembership("freshServiceDev", createdGroup.getId(), createdUser.getId());

    // verify membership exists
    count = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from mock_freshagent_membership where group_id = ? and user_id = ?")
        .addBindVar(createdGroup.getId()).addBindVar(createdUser.getId())
        .select(int.class);
    assertEquals(1, count);

    // add same membership again should not throw an error (200 if already existed)
    FreshAgentApiCommands.addGroupMembership("freshServiceDev", createdGroup.getId(), createdUser.getId());

    // verify still only one membership row
    count = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from mock_freshagent_membership where group_id = ? and user_id = ?")
        .addBindVar(createdGroup.getId()).addBindVar(createdUser.getId())
        .select(int.class);
    assertEquals(1, count);
  }

  public void testRemoveGroupMembership() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    // create a group and two users
    FreshAgentGroup groupToCreate = new FreshAgentGroup();
    groupToCreate.setName("IT Support");
    groupToCreate.setDescription("IT support team");

    FreshAgentGroup createdGroup = FreshAgentApiCommands.createAgentGroup("freshServiceDev", groupToCreate);
    assertNotNull(createdGroup);

    FreshAgentUser user1 = new FreshAgentUser();
    user1.setFirstName("John");
    user1.setLastName("Smith");
    user1.setEmail("jsmith@test.edu");

    FreshAgentUser createdUser1 = createAgentUserWithRole(user1);
    assertNotNull(createdUser1);

    FreshAgentUser user2 = new FreshAgentUser();
    user2.setFirstName("Jane");
    user2.setLastName("Doe");
    user2.setEmail("jdoe@test.edu");

    FreshAgentUser createdUser2 = createAgentUserWithRole(user2);
    assertNotNull(createdUser2);

    // add both memberships
    FreshAgentApiCommands.addGroupMembership("freshServiceDev", createdGroup.getId(), createdUser1.getId());
    FreshAgentApiCommands.addGroupMembership("freshServiceDev", createdGroup.getId(), createdUser2.getId());

    // verify both exist
    int count = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from mock_freshagent_membership where group_id = ?")
        .addBindVar(createdGroup.getId())
        .select(int.class);
    assertEquals(2, count);

    // remove first membership
    FreshAgentApiCommands.removeGroupMembership("freshServiceDev", createdGroup.getId(), createdUser1.getId());

    // verify only second remains
    count = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from mock_freshagent_membership where group_id = ?")
        .addBindVar(createdGroup.getId())
        .select(int.class);
    assertEquals(1, count);

    count = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from mock_freshagent_membership where group_id = ? and user_id = ?")
        .addBindVar(createdGroup.getId()).addBindVar(createdUser2.getId())
        .select(int.class);
    assertEquals(1, count);

    // remove again should not throw (404 is acceptable)
    FreshAgentApiCommands.removeGroupMembership("freshServiceDev", createdGroup.getId(), createdUser1.getId());

    // remove non-existing membership should not throw (404 is acceptable)
    FreshAgentApiCommands.removeGroupMembership("freshServiceDev", createdGroup.getId(), 9999L);
  }

  public void testRetrieveMembershipsByGroup() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    // create a group and two users
    FreshAgentGroup groupToCreate = new FreshAgentGroup();
    groupToCreate.setName("Engineering");
    groupToCreate.setDescription("Engineering team");

    FreshAgentGroup createdGroup = FreshAgentApiCommands.createAgentGroup("freshServiceDev", groupToCreate);
    assertNotNull(createdGroup);

    FreshAgentUser user1 = new FreshAgentUser();
    user1.setFirstName("John");
    user1.setLastName("Smith");
    user1.setEmail("jsmith@test.edu");

    FreshAgentUser createdUser1 = createAgentUserWithRole(user1);
    assertNotNull(createdUser1);

    FreshAgentUser user2 = new FreshAgentUser();
    user2.setFirstName("Jane");
    user2.setLastName("Doe");
    user2.setEmail("jdoe@test.edu");

    FreshAgentUser createdUser2 = createAgentUserWithRole(user2);
    assertNotNull(createdUser2);

    // empty group should return empty list
    List<FreshAgentUser> members = FreshAgentApiCommands.retrieveMembershipsByGroup("freshServiceDev", createdGroup.getId());
    assertEquals(0, members.size());

    // add both memberships
    FreshAgentApiCommands.addGroupMembership("freshServiceDev", createdGroup.getId(), createdUser1.getId());
    FreshAgentApiCommands.addGroupMembership("freshServiceDev", createdGroup.getId(), createdUser2.getId());

    // retrieve members
    members = FreshAgentApiCommands.retrieveMembershipsByGroup("freshServiceDev", createdGroup.getId());
    assertEquals(2, members.size());

    Map<Long, FreshAgentUser> memberById = new HashMap<Long, FreshAgentUser>();
    for (FreshAgentUser member : members) {
      memberById.put(member.getId(), member);
    }

    // agent group members are a "members" array of agent ids, so the members only have the id
    assertNotNull(memberById.get(createdUser1.getId()));
    assertNotNull(memberById.get(createdUser2.getId()));
    assertNull(memberById.get(createdUser1.getId()).getEmail());

    // remove one membership and verify list shrinks
    FreshAgentApiCommands.removeGroupMembership("freshServiceDev", createdGroup.getId(), createdUser1.getId());

    members = FreshAgentApiCommands.retrieveMembershipsByGroup("freshServiceDev", createdGroup.getId());
    assertEquals(1, members.size());
    assertEquals(createdUser2.getId(), members.get(0).getId());
  }

  public void testUpdateGroupDescriptionFull() {
    updateGroupDescription(true);
  }

  public void testUpdateGroupDescriptionIncremental() {
    updateGroupDescription(false);
  }

  public void updateGroupDescription(boolean isFull) {

    if (!tomcatRunTests()) {
      return;
    }

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    FreshAgentProvisionerTestUtils.configureFreshAgentProvisioner(
        new FreshAgentProvisionerTestConfigInput()
            .assignConfigId("freshAgentProvisioner")
    );

    GrouperUtil.sleep(5000);

    GrouperStartup.startup();

    try {
      // this will create tables
      FreshAgentApiCommands.retrieveAgentUsers("freshServiceDev", false);

      new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_membership").executeSql();
      new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_group").executeSql();
      new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_user").executeSql();

      GrouperSession grouperSession = GrouperSession.startRootSession();

      Stem stem = new StemSave(grouperSession).assignName("test").save();

      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").assignDescription("test description").save();

      testGroup.addMember(SubjectTestHelper.SUBJ0, false);

      // if incremental, initialize provisioner state before attaching provisioning attribute
      if (!isFull) {
        fullProvision();
        incrementalProvision();
      }

      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("freshAgentProvisioner");
      attributeValue.setTargetName("freshAgentProvisioner");
      attributeValue.setStemScopeString("sub");

      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

      //
      // first provision: should create group with description "test description"
      //
      if (isFull) {
        fullProvision();
      } else {
        incrementalProvision();
      }

      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_group").select(int.class));

      String dbDescription = new GcDbAccess().connectionName("grouper")
          .sql("select description from mock_freshagent_group where name = ?").addBindVar("testGroup").select(String.class);
      assertEquals("test description", dbDescription);

      Long groupId = new GcDbAccess().connectionName("grouper")
          .sql("select id from mock_freshagent_group where name = ?").addBindVar("testGroup").select(Long.class);

      FreshAgentGroup retrievedGroup = FreshAgentApiCommands.retrieveAgentGroup("freshServiceDev", groupId);
      assertNotNull(retrievedGroup);
      assertEquals("test description", retrievedGroup.getDescription());

      //
      // update description to "new description 1"
      //
      new GroupSave(grouperSession).assignUuid(testGroup.getUuid()).assignDescription("new description 1").assignSaveMode(SaveMode.INSERT_OR_UPDATE).save();

      if (isFull) {
        fullProvision();
      } else {
        incrementalProvision();
      }

      dbDescription = new GcDbAccess().connectionName("grouper")
          .sql("select description from mock_freshagent_group where name = ?").addBindVar("testGroup").select(String.class);
      assertEquals("new description 1", dbDescription);

      retrievedGroup = FreshAgentApiCommands.retrieveAgentGroup("freshServiceDev", groupId);
      assertNotNull(retrievedGroup);
      assertEquals("new description 1", retrievedGroup.getDescription());

      //
      // set description to null
      //
      new GroupSave(grouperSession).assignUuid(testGroup.getUuid()).assignDescription(null).assignSaveMode(SaveMode.INSERT_OR_UPDATE).save();

      if (isFull) {
        fullProvision();
      } else {
        incrementalProvision();
      }

      dbDescription = new GcDbAccess().connectionName("grouper")
          .sql("select description from mock_freshagent_group where name = ?").addBindVar("testGroup").select(String.class);
      assertNull(dbDescription);

      retrievedGroup = FreshAgentApiCommands.retrieveAgentGroup("freshServiceDev", groupId);
      assertNotNull(retrievedGroup);
      assertNull(retrievedGroup.getDescription());

    } finally {

    }
  }

  public void testFullSyncProvisionGroupAndThenDeleteGroup() {
    provisionGroupAndThenDeleteGroup(true);
  }

  public void testIncrementalProvisionGroupAndThenDeleteGroup() {
    provisionGroupAndThenDeleteGroup(false);
  }

  public void provisionGroupAndThenDeleteGroup(boolean isFull) {

    if (!tomcatRunTests()) {
      return;
    }

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    FreshAgentProvisionerTestUtils.configureFreshAgentProvisioner(
        new FreshAgentProvisionerTestConfigInput()
            .assignConfigId("freshAgentProvisioner")
    );

    GrouperUtil.sleep(5000);

    GrouperStartup.startup();

    try {
      // this will create tables
      FreshAgentApiCommands.retrieveAgentUsers("freshServiceDev", false);

      new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_membership").executeSql();
      new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_group").executeSql();
      new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_user").executeSql();

      GrouperSession grouperSession = GrouperSession.startRootSession();

      Stem stem = new StemSave(grouperSession).assignName("test").save();

      // mark the stem to provision
      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();

      testGroup.addMember(SubjectTestHelper.SUBJ0, false);
      testGroup.addMember(SubjectTestHelper.SUBJ1, false);

      // if incremental, initialize provisioner state before attaching provisioning attribute
      if (!isFull) {
        fullProvision();
        incrementalProvision();
      }

      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("freshAgentProvisioner");
      attributeValue.setTargetName("freshAgentProvisioner");
      attributeValue.setStemScopeString("sub");

      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

      // assert mock tables are empty before sync
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_group").select(int.class));
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_user").select(int.class));
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_membership").select(int.class));

      //
      // first provision: should provision group, 2 users, 2 memberships
      //
      if (isFull) {
        fullProvision();
      } else {
        incrementalProvision();
      }

      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_group").select(int.class));
      assertEquals(new Integer(2), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_user where active = 'T'").select(int.class));
      assertEquals(new Integer(2), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_membership").select(int.class));

      String groupName = new GcDbAccess().connectionName("grouper").sql("select name from mock_freshagent_group").select(String.class);
      assertEquals("testGroup", groupName);

      //
      // remove one member and provision again
      //
      testGroup.deleteMember(SubjectTestHelper.SUBJ1);

      if (isFull) {
        fullProvision();
      } else {
        incrementalProvision();
      }

      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_group").select(int.class));
      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_user where active = 'T'").select(int.class));
      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_membership").select(int.class));

      //
      // add a different member and provision again
      //
      testGroup.addMember(SubjectTestHelper.SUBJ2, false);

      if (isFull) {
        fullProvision();
      } else {
        incrementalProvision();
      }

      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_group").select(int.class));
      assertEquals(new Integer(2), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_user where active = 'T'").select(int.class));
      assertEquals(new Integer(2), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_membership").select(int.class));

      //
      // delete the group entirely and provision again
      //
      testGroup.delete();

      if (isFull) {
        fullProvision();
      } else {
        incrementalProvision();
      }

      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_group").select(int.class));
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_membership").select(int.class));
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_user where active = 'T'").select(int.class));

    } finally {

    }
  }

  public void testMemberAddRemoveReAddFull() {
    memberAddRemoveReAdd(true);
  }

  public void testMemberAddRemoveReAddIncremental() {
    memberAddRemoveReAdd(false);
  }

  public void memberAddRemoveReAdd(boolean isFull) {

    if (!tomcatRunTests()) {
      return;
    }

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    FreshAgentProvisionerTestUtils.configureFreshAgentProvisioner(
        new FreshAgentProvisionerTestConfigInput()
            .assignConfigId("freshAgentProvisioner")
    );

    GrouperUtil.sleep(5000);

    GrouperStartup.startup();

    try {
      // this will create tables
      FreshAgentApiCommands.retrieveAgentUsers("freshServiceDev", false);

      new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_membership").executeSql();
      new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_group").executeSql();
      new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_user").executeSql();

      GrouperSession grouperSession = GrouperSession.startRootSession();

      Stem stem = new StemSave(grouperSession).assignName("test").save();

      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();

      testGroup.addMember(SubjectTestHelper.SUBJ0, false);

      // if incremental, initialize provisioner state before attaching provisioning attribute
      if (!isFull) {
        fullProvision();
        incrementalProvision();
      }

      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("freshAgentProvisioner");
      attributeValue.setTargetName("freshAgentProvisioner");
      attributeValue.setStemScopeString("sub");

      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

      //
      // first provision: should provision group, 1 user, 1 membership
      //
      if (isFull) {
        fullProvision();
      } else {
        incrementalProvision();
      }

      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_group").select(int.class));
      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_user where active = 'T'").select(int.class));
      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_membership").select(int.class));

      Long userId = new GcDbAccess().connectionName("grouper")
          .sql("select id from mock_freshagent_user where active = 'T'").select(Long.class);
      Long groupId = new GcDbAccess().connectionName("grouper")
          .sql("select id from mock_freshagent_group").select(Long.class);

      // verify via commands class
      FreshAgentUser retrievedUser = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", userId, false);
      assertNotNull(retrievedUser);
      assertEquals(Boolean.TRUE, retrievedUser.getActive());

      List<FreshAgentUser> members = FreshAgentApiCommands.retrieveMembershipsByGroup("freshServiceDev", groupId);
      assertEquals(1, members.size());

      //
      // remove member and provision again - user should be deactivated, memberships deleted
      //
      testGroup.deleteMember(SubjectTestHelper.SUBJ0);

      if (isFull) {
        fullProvision();
      } else {
        incrementalProvision();
      }

      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_group").select(int.class));
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_user where active = 'T'").select(int.class));
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_membership").select(int.class));

      // user still exists in mock table but is inactive
      String activeFlag = new GcDbAccess().connectionName("grouper")
          .sql("select active from mock_freshagent_user where id = ?").addBindVar(userId).select(String.class);
      assertEquals("F", activeFlag);

      // commands class: should not return inactive user without includeInactive flag
      FreshAgentUser inactiveUserFiltered = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", userId, false);
      assertNull(inactiveUserFiltered);

      // commands class: should return inactive user with includeInactive flag
      FreshAgentUser inactiveUser = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", userId, true);
      assertNotNull(inactiveUser);
      assertEquals(Boolean.FALSE, inactiveUser.getActive());

      // commands class: no memberships
      members = FreshAgentApiCommands.retrieveMembershipsByGroup("freshServiceDev", groupId);
      assertEquals(0, members.size());

      //
      // re-add the same member and provision again - user should be reactivated, membership re-created
      //
      testGroup.addMember(SubjectTestHelper.SUBJ0, false);

      if (isFull) {
        fullProvision();
      } else {
        incrementalProvision();
      }

      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_group").select(int.class));
      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_user where active = 'T'").select(int.class));
      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_membership").select(int.class));

      // commands class: user is active again
      FreshAgentUser reactivatedUser = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", userId, false);
      assertNotNull(reactivatedUser);
      assertEquals(Boolean.TRUE, reactivatedUser.getActive());

      // commands class: membership is back
      members = FreshAgentApiCommands.retrieveMembershipsByGroup("freshServiceDev", groupId);
      assertEquals(1, members.size());

    } finally {

    }
  }

  public void testFullSyncEditFirstName() {

    if (!tomcatRunTests()) {
      return;
    }

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    FreshAgentProvisionerTestUtils.configureFreshAgentProvisioner(
        new FreshAgentProvisionerTestConfigInput()
            .assignConfigId("freshAgentProvisioner")
            .addExtraConfig("numberOfEntityAttributes", "3")
            .addExtraConfig("targetEntityAttribute.2.name", "firstName")
            .addExtraConfig("targetEntityAttribute.2.translateExpressionType", "grouperProvisioningEntityField")
            .addExtraConfig("targetEntityAttribute.2.translateFromGrouperProvisioningEntityField", "subjectId")
    );

    GrouperUtil.sleep(5000);

    GrouperStartup.startup();

    try {
      // this will create tables
      FreshAgentApiCommands.retrieveAgentUsers("freshServiceDev", false);

      new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_membership").executeSql();
      new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_group").executeSql();
      new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_user").executeSql();

      GrouperSession grouperSession = GrouperSession.startRootSession();

      Stem stem = new StemSave(grouperSession).assignName("test").save();

      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();

      testGroup.addMember(SubjectTestHelper.SUBJ0, false);

      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("freshAgentProvisioner");
      attributeValue.setTargetName("freshAgentProvisioner");
      attributeValue.setStemScopeString("sub");

      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

      //
      // first full sync: firstName should be subject id (test.subject.0)
      //
      fullProvision();

      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_user where active = 'T'").select(int.class));
      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_membership").select(int.class));

      // check mock table for first_name = subject id
      String dbFirstName = new GcDbAccess().connectionName("grouper")
          .sql("select first_name from mock_freshagent_user where active = 'T'").select(String.class);
      assertEquals("test.subject.0", dbFirstName);

      // check via commands class WS
      Long userId = new GcDbAccess().connectionName("grouper")
          .sql("select id from mock_freshagent_user where active = 'T'").select(Long.class);

      FreshAgentUser retrievedUser = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", userId, false);
      assertNotNull(retrievedUser);
      assertEquals("test.subject.0", retrievedUser.getFirstName());

      //
      // change config to map firstName to subject name instead of subject id
      //
      new GrouperDbConfig().configFileName("grouper-loader.properties")
          .propertyName("provisioner.freshAgentProvisioner.targetEntityAttribute.2.translateFromGrouperProvisioningEntityField")
          .value("name").store();

      ConfigPropertiesCascadeBase.clearCache();

      GrouperUtil.sleep(7000);

      //
      // second full sync: firstName should now be subject name (my name is test.subject.0)
      //
      fullProvision();

      // check mock table for first_name = subject name
      dbFirstName = new GcDbAccess().connectionName("grouper")
          .sql("select first_name from mock_freshagent_user where active = 'T'").select(String.class);
      assertEquals("my name is test.subject.0", dbFirstName);

      // check via commands class WS
      retrievedUser = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", userId, false);
      assertNotNull(retrievedUser);
      assertEquals("my name is test.subject.0", retrievedUser.getFirstName());

    } finally {

    }
  }

  public void testFullSyncEditCustomFieldPennId() {

    if (!tomcatRunTests()) {
      return;
    }

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    FreshAgentProvisionerTestUtils.configureFreshAgentProvisioner(
        new FreshAgentProvisionerTestConfigInput()
            .assignConfigId("freshAgentProvisioner")
            .addExtraConfig("numberOfEntityAttributes", "3")
            .addExtraConfig("targetEntityAttribute.2.name.elConfig", "${'customField_pennId'}")
            .addExtraConfig("targetEntityAttribute.2.translateExpressionType", "grouperProvisioningEntityField")
            .addExtraConfig("targetEntityAttribute.2.translateFromGrouperProvisioningEntityField", "subjectId")
    );

    GrouperUtil.sleep(5000);

    GrouperStartup.startup();

    try {
      // this will create tables
      FreshAgentApiCommands.retrieveAgentUsers("freshServiceDev", false);

      new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_membership").executeSql();
      new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_group").executeSql();
      new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_user").executeSql();

      GrouperSession grouperSession = GrouperSession.startRootSession();

      Stem stem = new StemSave(grouperSession).assignName("test").save();

      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();

      testGroup.addMember(SubjectTestHelper.SUBJ0, false);

      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("freshAgentProvisioner");
      attributeValue.setTargetName("freshAgentProvisioner");
      attributeValue.setStemScopeString("sub");

      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

      //
      // first full sync: customField pennId should be subject id (test.subject.0)
      //
      fullProvision();

      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_user where active = 'T'").select(int.class));
      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_membership").select(int.class));

      // check mock table for custom_fields containing pennId = subject id
      String dbCustomFields = new GcDbAccess().connectionName("grouper")
          .sql("select custom_fields from mock_freshagent_user where active = 'T'").select(String.class);
      assertNotNull(dbCustomFields);
      assertTrue(dbCustomFields.contains("pennId"));
      assertTrue(dbCustomFields.contains("test.subject.0"));

      // check via commands class WS
      Long userId = new GcDbAccess().connectionName("grouper")
          .sql("select id from mock_freshagent_user where active = 'T'").select(Long.class);

      FreshAgentUser retrievedUser = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", userId, false);
      assertNotNull(retrievedUser);
      assertNotNull(retrievedUser.getCustomFields());
      assertEquals("test.subject.0", retrievedUser.getCustomFields().get("pennId"));

      //
      // change config to map customField pennId to subject name instead of subject id
      //
      new GrouperDbConfig().configFileName("grouper-loader.properties")
          .propertyName("provisioner.freshAgentProvisioner.targetEntityAttribute.2.translateFromGrouperProvisioningEntityField")
          .value("name").store();

      ConfigPropertiesCascadeBase.clearCache();

      GrouperUtil.sleep(7000);

      //
      // second full sync: customField pennId should now be subject name (my name is test.subject.0)
      //
      fullProvision();

      // check mock table for custom_fields containing pennId = subject name
      dbCustomFields = new GcDbAccess().connectionName("grouper")
          .sql("select custom_fields from mock_freshagent_user where active = 'T'").select(String.class);
      assertNotNull(dbCustomFields);
      assertTrue(dbCustomFields.contains("pennId"));
      assertTrue(dbCustomFields.contains("my name is test.subject.0"));

      // check via commands class WS
      retrievedUser = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", userId, false);
      assertNotNull(retrievedUser);
      assertNotNull(retrievedUser.getCustomFields());
      assertEquals("my name is test.subject.0", retrievedUser.getCustomFields().get("pennId"));

    } finally {

    }
  }

  public void testFullSyncMatchByCustomField() {
    matchByCustomFieldAddRemoveMembers(true);
  }

  public void testIncrementalSyncMatchByCustomField() {
    matchByCustomFieldAddRemoveMembers(false);
  }

  public void matchByCustomFieldAddRemoveMembers(boolean isFull) {

    if (!tomcatRunTests()) {
      return;
    }

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    FreshAgentProvisionerTestUtils.configureFreshAgentProvisioner(
        new FreshAgentProvisionerTestConfigInput()
            .assignConfigId("freshAgentProvisioner")
            .addExtraConfig("numberOfEntityAttributes", "3")
            .addExtraConfig("targetEntityAttribute.2.name.elConfig", "${'customField_pennId'}")
            .addExtraConfig("targetEntityAttribute.2.translateExpressionType", "grouperProvisioningEntityField")
            .addExtraConfig("targetEntityAttribute.2.translateFromGrouperProvisioningEntityField", "subjectId")
            .addExtraConfig("entityMatchingAttributeCount", "3")
            .addExtraConfig("entityMatchingAttribute2name", "customField_pennId")
            .addExtraConfig("entityAttributeValueCache2has", "true")
            .addExtraConfig("entityAttributeValueCache2source", "target")
            .addExtraConfig("entityAttributeValueCache2type", "entityAttribute")
            .addExtraConfig("entityAttributeValueCache2entityAttribute", "customField_pennId")
    );

    GrouperUtil.sleep(5000);

    GrouperStartup.startup();

    try {
      // this will create tables
      FreshAgentApiCommands.retrieveAgentUsers("freshServiceDev", false);

      new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_membership").executeSql();
      new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_group").executeSql();
      new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_user").executeSql();

      GrouperSession grouperSession = GrouperSession.startRootSession();

      Stem stem = new StemSave(grouperSession).assignName("test").save();

      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();

      testGroup.addMember(SubjectTestHelper.SUBJ0, false);
      testGroup.addMember(SubjectTestHelper.SUBJ1, false);

      // if incremental, initialize provisioner state before attaching provisioning attribute
      if (!isFull) {
        fullProvision();
        incrementalProvision();
      }

      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("freshAgentProvisioner");
      attributeValue.setTargetName("freshAgentProvisioner");
      attributeValue.setStemScopeString("sub");

      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

      // assert mock tables are empty before sync
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_group").select(int.class));
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_user").select(int.class));
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_membership").select(int.class));

      //
      // first provision: should create group, 2 users with customField_pennId, 2 memberships
      //
      if (isFull) {
        fullProvision();
      } else {
        incrementalProvision();
      }

      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_group").select(int.class));
      assertEquals(new Integer(2), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_user where active = 'T'").select(int.class));
      assertEquals(new Integer(2), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_membership").select(int.class));

      // verify customField_pennId is set to subjectId for both users
      String customFields0 = new GcDbAccess().connectionName("grouper")
          .sql("select custom_fields from mock_freshagent_user where email = ?")
          .addBindVar("test.subject.0@somewhere.someSchool.edu")
          .select(String.class);
      assertNotNull(customFields0);
      assertTrue(customFields0.contains("pennId"));
      assertTrue(customFields0.contains("test.subject.0"));

      String customFields1 = new GcDbAccess().connectionName("grouper")
          .sql("select custom_fields from mock_freshagent_user where email = ?")
          .addBindVar("test.subject.1@somewhere.someSchool.edu")
          .select(String.class);
      assertNotNull(customFields1);
      assertTrue(customFields1.contains("pennId"));
      assertTrue(customFields1.contains("test.subject.1"));

      // verify via commands class
      Long groupId = new GcDbAccess().connectionName("grouper")
          .sql("select id from mock_freshagent_group").select(Long.class);

      List<FreshAgentUser> members = FreshAgentApiCommands.retrieveMembershipsByGroup("freshServiceDev", groupId);
      assertEquals(2, members.size());

      // verify custom field via commands class attribute search
      FreshAgentUser user0 = FreshAgentApiCommands.retrieveAgentUserByAttribute("freshServiceDev", "customField_pennId", "test.subject.0");
      assertNotNull(user0);
      assertNotNull(user0.getCustomFields());
      assertEquals("test.subject.0", user0.getCustomFields().get("pennId"));

      FreshAgentUser user1 = FreshAgentApiCommands.retrieveAgentUserByAttribute("freshServiceDev", "customField_pennId", "test.subject.1");
      assertNotNull(user1);
      assertNotNull(user1.getCustomFields());
      assertEquals("test.subject.1", user1.getCustomFields().get("pennId"));

      //
      // remove one member and provision again
      //
      testGroup.deleteMember(SubjectTestHelper.SUBJ1);

      if (isFull) {
        fullProvision();
      } else {
        incrementalProvision();
      }

      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_group").select(int.class));
      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_user where active = 'T'").select(int.class));
      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_membership").select(int.class));

      // verify via commands class: only 1 membership remains
      members = FreshAgentApiCommands.retrieveMembershipsByGroup("freshServiceDev", groupId);
      assertEquals(1, members.size());

      // the remaining member should be SUBJ0
      FreshAgentUser remainingUser = FreshAgentApiCommands.retrieveAgentUserByAttribute("freshServiceDev", "customField_pennId", "test.subject.0");
      assertNotNull(remainingUser);
      assertEquals(Boolean.TRUE, remainingUser.getActive());

      //
      // add a new member and provision again
      //
      testGroup.addMember(SubjectTestHelper.SUBJ2, false);

      if (isFull) {
        fullProvision();
      } else {
        incrementalProvision();
      }

      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_group").select(int.class));
      assertEquals(new Integer(2), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_user where active = 'T'").select(int.class));
      assertEquals(new Integer(2), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_membership").select(int.class));

      // verify via commands class: 2 memberships
      members = FreshAgentApiCommands.retrieveMembershipsByGroup("freshServiceDev", groupId);
      assertEquals(2, members.size());

      // verify the new user has customField_pennId set
      FreshAgentUser user2 = FreshAgentApiCommands.retrieveAgentUserByAttribute("freshServiceDev", "customField_pennId", "test.subject.2");
      assertNotNull(user2);
      assertNotNull(user2.getCustomFields());
      assertEquals("test.subject.2", user2.getCustomFields().get("pennId"));

      //
      // remove all members and provision again
      //
      testGroup.deleteMember(SubjectTestHelper.SUBJ0);
      testGroup.deleteMember(SubjectTestHelper.SUBJ2);

      if (isFull) {
        fullProvision();
      } else {
        incrementalProvision();
      }

      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_group").select(int.class));
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_user where active = 'T'").select(int.class));
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_membership").select(int.class));

      // verify via commands class: 0 memberships
      members = FreshAgentApiCommands.retrieveMembershipsByGroup("freshServiceDev", groupId);
      assertEquals(0, members.size());

    } finally {

    }
  }

  public void testReactivateAgentUser() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    // create a user
    FreshAgentUser userToCreate = new FreshAgentUser();
    userToCreate.setFirstName("John");
    userToCreate.setLastName("Smith");
    userToCreate.setEmail("jsmith@test.edu");
    userToCreate.setActive(true);

    FreshAgentUser createdUser = createAgentUserWithRole(userToCreate);
    assertNotNull(createdUser);
    assertTrue(createdUser.getId() > 0);

    // deactivate the user
    FreshAgentApiCommands.deactivateAgentUser("freshServiceDev", createdUser.getId());

    // verify user is inactive
    FreshAgentUser deactivatedUser = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", createdUser.getId(), true);
    assertNotNull(deactivatedUser);
    assertEquals(Boolean.FALSE, deactivatedUser.getActive());

    // reactivate the user
    FreshAgentApiCommands.reactivateAgentUser("freshServiceDev", createdUser.getId(), false);

    // verify user is active again, and Freshservice reactivates as occasional
    FreshAgentUser reactivatedUser = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", createdUser.getId(), false);
    assertNotNull(reactivatedUser);
    assertEquals(Boolean.TRUE, reactivatedUser.getActive());
    assertEquals(Boolean.TRUE, reactivatedUser.getOccasional());

    // reactivate again should not throw (400 with body is allowed)
    FreshAgentApiCommands.reactivateAgentUser("freshServiceDev", createdUser.getId(), false);

    // verify still active
    reactivatedUser = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", createdUser.getId(), false);
    assertNotNull(reactivatedUser);
    assertEquals(Boolean.TRUE, reactivatedUser.getActive());
  }

  /**
   * Freshservice reactivates agents as occasional, reactivateAsFullTime sets them back to full-time
   */
  public void testReactivateAgentUserAsFullTime() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    FreshAgentUser userToCreate = new FreshAgentUser();
    userToCreate.setFirstName("John");
    userToCreate.setLastName("Smith");
    userToCreate.setEmail("jsmith@test.edu");

    FreshAgentUser createdUser = createAgentUserWithRole(userToCreate);
    assertEquals(Boolean.FALSE, createdUser.getOccasional());

    FreshAgentApiCommands.deactivateAgentUser("freshServiceDev", createdUser.getId());

    FreshAgentApiCommands.reactivateAgentUser("freshServiceDev", createdUser.getId(), true);

    FreshAgentUser reactivatedUser = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", createdUser.getId(), false);
    assertEquals(Boolean.TRUE, reactivatedUser.getActive());
    assertEquals(Boolean.FALSE, reactivatedUser.getOccasional());

    // creating an agent with the email of an inactive agent reactivates it
    FreshAgentApiCommands.deactivateAgentUser("freshServiceDev", createdUser.getId());

    FreshAgentUser userToCreateAgain = new FreshAgentUser();
    userToCreateAgain.setFirstName("Johnny");
    userToCreateAgain.setLastName("Smith");
    userToCreateAgain.setEmail("jsmith@test.edu");
    FreshAgentUser recreatedUser = createAgentUserWithRole(userToCreateAgain);

    assertEquals(createdUser.getId(), recreatedUser.getId());
    reactivatedUser = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", createdUser.getId(), false);
    assertEquals(Boolean.TRUE, reactivatedUser.getActive());
    assertEquals(Boolean.FALSE, reactivatedUser.getOccasional());
    assertEquals("Johnny", reactivatedUser.getFirstName());
  }

  /**
   * groups and agents are paged, use a small page size so it takes a few pages
   */
  public void testRetrieveGroupsAndAgentsPaging() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("grouper.wsBearerToken.freshServiceDev.pageSize").value("2").store();
    ConfigPropertiesCascadeBase.clearCache();

    try {
      for (int i = 0; i < 5; i++) {
        FreshAgentGroup groupToCreate = new FreshAgentGroup();
        groupToCreate.setName("Group " + i);
        FreshAgentApiCommands.createAgentGroup("freshServiceDev", groupToCreate);

        FreshAgentUser userToCreate = new FreshAgentUser();
        userToCreate.setFirstName("John" + i);
        userToCreate.setLastName("Smith");
        userToCreate.setEmail("jsmith" + i + "@test.edu");
        createAgentUserWithRole(userToCreate);
      }

      assertEquals(5, FreshAgentApiCommands.retrieveAgentGroups("freshServiceDev").size());
      assertEquals(5, FreshAgentApiCommands.retrieveAgentUsers("freshServiceDev", false).size());
    } finally {
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("grouper.wsBearerToken.freshServiceDev.pageSize").delete();
      ConfigPropertiesCascadeBase.clearCache();
    }
  }

  /**
   * Freshservice requires at least one role to create an agent
   */
  public void testCreateAgentUserRequiresRole() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    FreshAgentUser userToCreate = new FreshAgentUser();
    userToCreate.setFirstName("John");
    userToCreate.setLastName("Smith");
    userToCreate.setEmail("jsmith@test.edu");

    try {
      FreshAgentApiCommands.createAgentUser("freshServiceDev", userToCreate, true);
      fail("Should have thrown exception for missing role");
    } catch (RuntimeException e) {
      assertTrue(e.getMessage(), e.getMessage().contains("roles"));
    }
  }

  /**
   * Freshservice has one unique email across agents and requesters, so creating an agent with the
   * email of a requester converts the requester to an agent (same id)
   */
  public void testCreateAgentUserConvertsRequester() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    FreshRequesterMockServiceHandler.ensureFreshserviceMockTables();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshreq_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshreq_user").executeSql();

    FreshRequesterUser freshRequesterUser = new FreshRequesterUser();
    freshRequesterUser.setId(12345L);
    freshRequesterUser.setFirstName("John");
    freshRequesterUser.setLastName("Smith");
    freshRequesterUser.setEmail("jsmith@test.edu");
    freshRequesterUser.setIsAgent(false);
    freshRequesterUser.setActive(true);
    HibernateSession.byObjectStatic().save(freshRequesterUser);

    FreshAgentUser userToCreate = new FreshAgentUser();
    userToCreate.setFirstName("Johnny");
    userToCreate.setLastName("Smith");
    userToCreate.setEmail("jsmith@test.edu");
    userToCreate.setJobTitle("Worker");

    FreshAgentUser createdUser = createAgentUserWithRole(userToCreate);
    assertEquals(Long.valueOf(12345L), createdUser.getId());
    assertEquals("Johnny", createdUser.getFirstName());
    assertEquals("Worker", createdUser.getJobTitle());

    // requester is gone, the agent is full-time
    assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshreq_user").select(int.class));
    FreshAgentUser retrievedUser = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", 12345L, false);
    assertEquals(Boolean.TRUE, retrievedUser.getActive());
    assertEquals(Boolean.FALSE, retrievedUser.getOccasional());
  }

  /**
   * Sync-back smoke test: with all three load*ToGenericGrouperTable flags on, a full
   * provision populates grouper_prov_user / _group / _mship from the FreshAgent read
   * path. Asserts all three axes have rows and at least one row per axis is linked back to
   * its Grouper counterpart. Framework-detail coverage lives in the SCIM + LDAP suites.
   */
  public void testFreshAgentFullSyncPopulatesGenericTables() {

    if (!tomcatRunTests()) {
      return;
    }

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    String configId = "freshAgentProvisioner";
    FreshAgentProvisionerTestUtils.configureFreshAgentProvisioner(
        new FreshAgentProvisionerTestConfigInput()
            .assignConfigId(configId)
            .addExtraConfig("recalculateAllOperations", "true")
            .addExtraConfig("loadEntitiesToGenericGrouperTable", "true")
            .addExtraConfig("loadGroupsToGenericGrouperTable", "true")
            .addExtraConfig("loadMembershipsToGenericGrouperTable", "true"));

    GrouperUtil.sleep(5000);

    GrouperStartup.startup();

    // baseline: clean FreshAgent mock target + seed Grouper-side stems/groups/members
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_group").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_user").executeSql();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    assertEquals(0, countSyncBack(configId, "grouper_prov_group"));
    assertEquals(0, countSyncBack(configId, "grouper_prov_user"));
    assertEquals(0, countSyncBack(configId, "grouper_prov_mship"));

    // first pass writes to FreshAgent target; sync-back tables stay empty until next
    // read pass captures the new objects (read-state convergence contract).
    GrouperProvisioningOutput out1 = fullProvision();
    assertEquals(0, out1.getRecordsWithErrors());

    // second pass: reads back what we just wrote, captures through the sync hooks, flushes
    GrouperProvisioningOutput out2 = fullProvision();
    assertEquals(0, out2.getRecordsWithErrors());

    assertTrue("expected at least 1 prov_group row after sync-back",
        countSyncBack(configId, "grouper_prov_group") >= 1);
    assertTrue("expected at least 2 prov_user rows (SUBJ0 + SUBJ1)",
        countSyncBack(configId, "grouper_prov_user") >= 2);
    assertTrue("expected at least 2 prov_mship rows",
        countSyncBack(configId, "grouper_prov_mship") >= 2);

    int linkedGroups = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from grouper_prov_group "
            + "where grouper_sync_internal_id in (select internal_id from grouper_sync where provisioner_name = ?) "
            + "and group_internal_id is not null")
        .addBindVar(configId).select(int.class);
    assertTrue("at least one prov_group row should be linked to a Grouper group", linkedGroups >= 1);

    int linkedUsers = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from grouper_prov_user "
            + "where grouper_sync_internal_id in (select internal_id from grouper_sync where provisioner_name = ?) "
            + "and member_internal_id is not null")
        .addBindVar(configId).select(int.class);
    assertTrue("at least one prov_user row should be linked to a Grouper member", linkedUsers >= 1);
  }

  /**
   * Might need to run individually.
   * 
   * Sync-back smoke test for the scoped (selectAll=false) read path: with selectAllGroups and
   * selectAllEntities both false, full provision drives the per-id retrieveGroup /
   * retrieveEntity hooks (and per-group membership listing). After a write pass + a read pass,
   * the generic prov_* tables should be populated for all three axes.
   *
   * <p>Incremental test coverage is intentionally deferred — the framework today only captures
   * from reads, and writes converge on the next read pass.
   */
  public void testFreshAgentFullSyncSelectByIdsPopulatesGenericTables() {
    // MIGHT NEED TO RUN INDIVIDUALLY!
    if (!tomcatRunTests()) {
      return;
    }

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    String configId = "freshAgentProvisioner";
    FreshAgentProvisionerTestUtils.configureFreshAgentProvisioner(
        new FreshAgentProvisionerTestConfigInput()
            .assignConfigId(configId)
            .addExtraConfig("selectAllGroups", "false")
            .addExtraConfig("selectAllEntities", "false")
            // disable the unrelated "loadEntitiesToGrouperTable" feature — its loader NPEs
            // when a scoped retrieve returns null (same defensive override as Adobe).
            .addExtraConfig("loadEntitiesToGrouperTable", "false")
            .addExtraConfig("recalculateAllOperations", "true")
            .addExtraConfig("loadEntitiesToGenericGrouperTable", "true")
            .addExtraConfig("loadGroupsToGenericGrouperTable", "true")
            .addExtraConfig("loadMembershipsToGenericGrouperTable", "true"));

    GrouperUtil.sleep(5000);

    GrouperStartup.startup();

    // baseline: clean FreshAgent mock target + seed Grouper-side stems/groups/members
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_group").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_user").executeSql();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    assertEquals(0, countSyncBack(configId, "grouper_prov_group"));
    assertEquals(0, countSyncBack(configId, "grouper_prov_user"));
    assertEquals(0, countSyncBack(configId, "grouper_prov_mship"));

    // pass 1 inserts target objects; pass 2 reads them back via scoped retrieve and flushes.
    GrouperProvisioningOutput out1 = fullProvision();
    assertEquals(0, out1.getRecordsWithErrors());
    GrouperProvisioningOutput out2 = fullProvision();
    assertEquals(0, out2.getRecordsWithErrors());

    assertTrue("expected at least 1 prov_group row via scoped retrieve",
        countSyncBack(configId, "grouper_prov_group") >= 1);
    assertTrue("expected at least 2 prov_user rows via scoped retrieve",
        countSyncBack(configId, "grouper_prov_user") >= 2);
    assertTrue("expected at least 2 prov_mship rows via scoped retrieve",
        countSyncBack(configId, "grouper_prov_mship") >= 2);
  }

  /** count rows for a given prov_* table scoped to a provisioner name */
  private int countSyncBack(String configId, String tableName) {
    return new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from " + tableName
            + " where grouper_sync_internal_id in (select internal_id from grouper_sync where provisioner_name = ?)")
        .addBindVar(configId).select(int.class);
  }

  // ==========================================================================================
  // SCIM-parity sync-back CRUD / convergence tests for FreshService (Box pilot port).
  //
  // CAPABILITY MATRIX (from FreshAgentTargetDao.registerGrouperProvisionerDaoCapabilities):
  //   canInsertGroup / canUpdateGroup / canDeleteGroup ............ true  (full group CRUD)
  //   canInsertEntity / canUpdateEntity / canDeleteEntity ......... true  (entity delete == deactivate)
  //   canInsertMembership / canDeleteMembership ................... true
  //   canRetrieveAllGroups / canRetrieveGroup ..................... true
  //   canRetrieveAllEntities / canRetrieveEntity ................. true
  //   canRetrieveMembershipsAllByGroup ........................... true  (group-centric mship read)
  //   canSyncBack ................................................ true
  //   canReplaceMembership ....................................... NOT declared -> not tested
  //                                                                 (Box does not test it either)
  //
  // Unlike the prompt's worry, FreshService GROUP ops ARE fully supported (insert/update/delete all
  // hit real mock endpoints), so the group CRUD converge tests below are NOT skipped. The only axis
  // operation FreshService lacks is membership *replace* -- the framework decomposes membership sync
  // into insert+delete (both supported), so nothing is skipped for that reason.
  //
  // KEY FRESHSERVICE-SPECIFIC FACTS used below:
  //  * Sync-back captures groups/users from the raw Freshservice JSON at the read seam, and
  //    memberships group-centric from retrieveMembershipsByGroup -- so, exactly like Box, a freshly
  //    written object/membership shows up in the mirror on the NEXT READ pass (two-pass full).
  //  * Groups are matched by name (groupMatchingAttribute name=id,name). Per the Adobe lesson we do
  //    NOT mutate the match key, so there is NO rename-as-update test; the group update-converge test
  //    mutates DESCRIPTION (a mapped, NON-matching attribute).
  //  * Entity "delete" is a SOFT delete (deleteEntity -> deactivateAgentUser): a deleted user
  //    stays in mock_freshagent_user with active='F'. The framework's read path
  //    (retrieveAgentUsers includeInactive=false) does not return inactive users, so they leave
  //    the mirror once deactivated -- the assertions account for this.
  //  * FreshAgentProvisionerTestUtils.configureProvisioner already turns ON all delete-types
  //    (customize*Crud=true + delete*=true + delete*IfNotExistInGrouper / delete*IfGrouperDeleted).
  //    This is the OPPOSITE of Box's defaults. So the orphan-persistence tests below must DISABLE the
  //    relevant delete-types (customize*Crud=true + delete*=false) so target-drift orphans survive.
  //  * DEFAULT_*_ATTRS captured by the native sync (assert ONLY on these, not SCIM names):
  //       groups   -> name                    (FreshAgentProvisioningTargetNativeSync.DEFAULT_GROUP_ATTRS)
  //       entities -> email (/email), active   (DEFAULT_ENTITY_ATTRS)
  //
  // All tests gate on tomcatRunTests() like the existing FreshService sync-back tests (they need the
  // mock Tomcat for the WS round-trip).
  // ==========================================================================================

  /**
   * Shared setup for the FreshService sync-back tests: configure the provisioner with the three
   * load*ToGenericGrouperTable flags on (and recalculateAllOperations so every object/membership is
   * processed each run), then clean the FreshService mock target. The caller starts its own root
   * session and creates the Grouper-side stems/groups/members it needs. Mirrors Box's
   * setupBoxSyncBack.
   *
   * <p>NB the FreshService config util (configureProvisioner) turns delete-types ON by default
   * (opposite of Box). A caller that needs target-side orphans to persist must pass the disabling
   * suffixes via {@code extraConfig} (customize*Crud=true + delete*=false).
   *
   * @param configId the provisioner config id (always "freshAgentProvisioner" here)
   * @param extraConfig additional provisioner.&lt;configId&gt;.* suffixes to set (may be null)
   */
  private void setupFreshAgentSyncBack(String configId, Map<String, String> extraConfig) {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    FreshAgentProvisionerTestConfigInput configInput = new FreshAgentProvisionerTestConfigInput()
        .assignConfigId(configId)
        .addExtraConfig("recalculateAllOperations", "true")
        .addExtraConfig("loadEntitiesToGenericGrouperTable", "true")
        .addExtraConfig("loadGroupsToGenericGrouperTable", "true")
        .addExtraConfig("loadMembershipsToGenericGrouperTable", "true");
    if (extraConfig != null) {
      for (Map.Entry<String, String> entry : extraConfig.entrySet()) {
        configInput.addExtraConfig(entry.getKey(), entry.getValue());
      }
    }
    FreshAgentProvisionerTestUtils.configureFreshAgentProvisioner(configInput);

    // give the config store time to settle (same idiom the existing FreshService tomcat tests use)
    GrouperUtil.sleep(5000);

    GrouperStartup.startup();

    // this read creates the mock tables (same idiom as the existing FreshService tests) before wipe
    FreshAgentApiCommands.retrieveAgentUsers("freshServiceDev", false);

    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_group").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_user").executeSql();
  }

  /**
   * The single provisioned group's target_group_id (Freshservice group id) in the mirror, or null.
   * Mirrors Box's helper of the same name -- used by the update-converge test to prove the SAME
   * target object survives an update (in-place update, not delete + re-create).
   */
  private String mirroredGroupTargetId(String configId) {
    List<String> ids = new GcDbAccess().connectionName("grouper")
        .sql("select target_group_id from grouper_prov_group "
            + "where grouper_sync_internal_id in (select internal_id from grouper_sync where provisioner_name = ?)")
        .addBindVar(configId).selectList(String.class);
    return ids.isEmpty() ? null : ids.get(0);
  }

  /**
   * The single provisioned user's target_user_id (Freshservice agent id) in the mirror, or
   * null. USER-side analogue of {@link #mirroredGroupTargetId(String)} -- used by the entity
   * update-converge test to prove the SAME target user survives an update (in-place update, not
   * delete + re-create).
   */
  private String mirroredUserTargetId(String configId) {
    List<String> ids = new GcDbAccess().connectionName("grouper")
        .sql("select target_user_id from grouper_prov_user "
            + "where grouper_sync_internal_id in (select internal_id from grouper_sync where provisioner_name = ?)")
        .addBindVar(configId).selectList(String.class);
    return ids.isEmpty() ? null : ids.get(0);
  }

  /**
   * Resolved {@code name} attribute value for the single provisioned group in the mirror, or null.
   * Reads through the {@code grouper_prov_group_attr_v} reporting view (not the raw value table),
   * because the string is stored via a dictionary FK and only the view resolves it back to text
   * (column {@code value_string}). {@code name} IS a FreshService default group capture attribute
   * (DEFAULT_GROUP_ATTRS), so it is captured without any extra config.
   */
  private String mirroredGroupName(String configId) {
    List<String> values = new GcDbAccess().connectionName("grouper")
        .sql("select value_string from grouper_prov_group_attr_v "
            + "where grouper_sync_id in (select id from grouper_sync where provisioner_name = ?) "
            + "and attribute_name = 'name'")
        .addBindVar(configId).selectList(String.class);
    return values.isEmpty() ? null : values.get(0);
  }

  /**
   * Resolved {@code description} attribute value for the single provisioned group in the mirror, or
   * null. {@code description} is NOT a FreshService default capture attribute (only {@code name}
   * is), so the update-converge test must configure {@code nativeAttributesGroups=name,description}
   * for this to return non-null -- exactly the Box pattern.
   */
  private String mirroredGroupDescription(String configId) {
    List<String> values = new GcDbAccess().connectionName("grouper")
        .sql("select value_string from grouper_prov_group_attr_v "
            + "where grouper_sync_id in (select id from grouper_sync where provisioner_name = ?) "
            + "and attribute_name = 'description'")
        .addBindVar(configId).selectList(String.class);
    return values.isEmpty() ? null : values.get(0);
  }

  /**
   * Resolved {@code jobTitle} attribute value for the single provisioned user in the mirror, or
   * null. This is the USER-side analogue of {@link #mirroredGroupDescription(String)}: it reads
   * through the {@code grouper_prov_user_attr_v} reporting view (not the raw value table), because
   * the string is stored via a dictionary FK and only the view resolves it back to text (column
   * {@code value_string}). {@code jobTitle} is NOT a FreshService default entity capture attribute
   * (only {@code email} and {@code active} are -- DEFAULT_ENTITY_ATTRS), so the update-converge
   * test must configure {@code nativeAttributesEntities} to capture it -- and the Freshservice JSON
   * field is {@code job_title}, so the capture entry needs an explicit {@code path} of
   * {@code /job_title} (the default {@code "/" + name} pointer would be {@code /jobTitle}, which the
   * agent JSON does not have). Filters to the single Grouper-linked user so a target-drift
   * orphan (if any) does not collide -- unlike the group helpers there can be more than one user row.
   */
  private String mirroredUserJobTitle(String configId) {
    List<String> values = new GcDbAccess().connectionName("grouper")
        .sql("select value_string from grouper_prov_user_attr_v "
            + "where grouper_sync_id in (select id from grouper_sync where provisioner_name = ?) "
            + "and attribute_name = 'jobTitle'")
        .addBindVar(configId).selectList(String.class);
    return values.isEmpty() ? null : values.get(0);
  }

  /**
   * Sync-back convergence of a newly created GROUP, two-pass full (FreshService analogue of SCIM's
   * testGroupInsertConvergesSameRun / Box's testBoxGroupInsertConvergesNextRead). FreshService
   * captures objects on the READ path, and createGroupsAndEntitiesBeforeTranslatingMemberships +
   * selectGroups are on, so the just-inserted group is re-read (to link it) within the same run --
   * meaning it is already in the mirror after pass 1, linked back to its Grouper group. Pass 2 is
   * idempotent. {@code name} (a default capture attribute) round-trips through the reporting view.
   */
  public void testFreshAgentGroupInsertConvergesNextRead() {

    if (!tomcatRunTests()) {
      return;
    }

    String configId = "freshAgentProvisioner";
    setupFreshAgentSyncBack(configId, null);

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    // baseline: nothing in the mirror yet
    assertEquals(0, countSyncBack(configId, "grouper_prov_group"));

    // pass 1 inserts the group AND -- via the post-insert re-read that links it -- captures it, so
    // the group converges into the mirror within this same run
    GrouperProvisioningOutput out1 = fullProvision();
    assertEquals(0, out1.getRecordsWithErrors());
    assertEquals("group insert converges in the same run (post-insert re-read captures it)", 1,
        countSyncBack(configId, "grouper_prov_group"));

    // pass 2 re-reads; convergence is idempotent
    GrouperProvisioningOutput out2 = fullProvision();
    assertEquals(0, out2.getRecordsWithErrors());
    assertEquals("group insert should still be the single prov_group row", 1,
        countSyncBack(configId, "grouper_prov_group"));

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    assertNotNull("grouper_sync row should exist for " + configId, gcGrouperSync);
    long syncInternalId = gcGrouperSync.getInternalId();

    // captured via a read, so it is linked back to its Grouper group
    int groupRowsLinked = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from grouper_prov_group "
            + "where grouper_sync_internal_id = ? and group_internal_id is not null")
        .addBindVar(syncInternalId).select(int.class);
    assertEquals("converged prov_group row should be linked to its Grouper group", 1, groupRowsLinked);

    // name captured from the FreshService read response (a default group capture attribute)
    assertEquals("name should round-trip into the mirror as a default capture attribute",
        "testGroup", mirroredGroupName(configId));
  }

  /**
   * Sync-back convergence of an object DELETE, two-pass full (FreshService analogue of SCIM's
   * testGroupDeleteConvergesSameRun / Box's testBoxGroupDeleteConvergesNextRead). Seed
   * test:testGroup + SUBJ0 + their membership into the mirror, then delete the group in Grouper.
   * The default config has all delete-types ON, so the next full sync removes the group + its
   * membership from the target and DEACTIVATES the now-orphaned SUBJ0 (entity delete is a soft
   * delete) on pass A; the re-read pass (pass B) no longer sees the group or the membership, so the
   * full-replace flush drops both from the mirror. GRP-7710: the now-inactive user stays in the
   * mirror, tagged active=false (the read captures it before the inactive filter).
   */
  public void testFreshAgentGroupDeleteConvergesNextRead() {

    if (!tomcatRunTests()) {
      return;
    }

    String configId = "freshAgentProvisioner";
    // delete-types are already ON by default in configureProvisioner; pass null (no overrides).
    setupFreshAgentSyncBack(configId, null);

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    // seed: two passes converge the group + SUBJ0 + their membership into the mirror
    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals("seed: group", 1, countSyncBack(configId, "grouper_prov_group"));
    assertEquals("seed: SUBJ0", 1, countSyncBack(configId, "grouper_prov_user"));
    assertEquals("seed: membership", 1, countSyncBack(configId, "grouper_prov_mship"));

    // delete the group; SUBJ0 is now orphaned (no other provisioned group) and is deactivated too
    testGroup.delete();

    // pass A: the delete writes hit the target (group removed, membership removed, SUBJ0 deactivated)
    assertEquals(0, fullProvision().getRecordsWithErrors());
    // pass B: the re-read no longer sees the group or the membership; the full-replace flush drops
    // their mirror rows. The inactive SUBJ0 is still captured (GRP-7710), tagged active=false
    assertEquals(0, fullProvision().getRecordsWithErrors());

    assertEquals("group dropped from the mirror after the re-read pass", 0,
        countSyncBack(configId, "grouper_prov_group"));
    assertEquals("deactivated SUBJ0 stays in the mirror (GRP-7710: captured before the inactive filter)", 1,
        countSyncBack(configId, "grouper_prov_user"));
    Long subj0Active = new GcDbAccess().connectionName("grouper")
        .sql("select value_integer from grouper_prov_user_attr_v "
            + "where grouper_sync_id in (select id from grouper_sync where provisioner_name = ?) "
            + "and attribute_name = 'active'")
        .addBindVar(configId).select(Long.class);
    assertEquals("deactivated SUBJ0 is tagged active=false in the mirror", Long.valueOf(0L), subj0Active);
    assertEquals("membership dropped from the mirror after the re-read pass", 0,
        countSyncBack(configId, "grouper_prov_mship"));
  }

  /**
   * Sync-back convergence of an object UPDATE on a NON-matching attribute, two-pass full
   * (FreshService analogue of SCIM's testUserUpdateConvergesSameRun, but on a GROUP -- mirrors Box's
   * testBoxGroupUpdateConvergesNextRead). FreshService groups are matched by name, so per the Adobe
   * lesson we do NOT mutate the match key: we mutate the group's DESCRIPTION (mapped via
   * targetGroupAttribute.2, round-trips through the mock's updateGroup, and is NOT the matching
   * attribute). nativeAttributesGroups is set to "name,description" so the description value is
   * actually captured into the mirror (description is not a FreshService default capture attribute).
   *
   * <p>Asserts both that the description VALUE converges AND that it is an in-place update -- the
   * SAME target group id survives (not delete + re-create, which would assign a new Freshservice id).
   * Convergence is on the re-read pass (pass B), since FreshService captures on read.
   */
  public void testFreshAgentGroupUpdateConvergesNextRead() {

    if (!tomcatRunTests()) {
      return;
    }

    String configId = "freshAgentProvisioner";
    Map<String, String> extraConfig = new HashMap<String, String>();
    // capture description (not a FreshService default) so we can assert the updated value in the mirror
    extraConfig.put("nativeAttributesGroups", "name,description");
    setupFreshAgentSyncBack(configId, extraConfig);

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup")
        .assignDescription("originalDescription").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    // seed: group provisioned with description "originalDescription"
    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals("seed: group", 1, countSyncBack(configId, "grouper_prov_group"));
    String groupTargetIdBefore = mirroredGroupTargetId(configId);
    assertNotNull("group should have a target id after seed", groupTargetIdBefore);
    assertEquals("seed: original description captured", "originalDescription",
        mirroredGroupDescription(configId));

    // change the description (a NON-matching attribute) -> FreshService updateGroup
    testGroup = new GroupSave(grouperSession).assignName(testGroup.getName())
        .assignUuid(testGroup.getUuid()).assignDescription("newDescription")
        .assignSaveMode(SaveMode.UPDATE).save();

    // pass A: the description update reaches the target (updateGroup persists it)
    assertEquals(0, fullProvision().getRecordsWithErrors());
    // updateGroup now marks the updated group for the sync-back drain re-read, so the mirror
    // already converges on the write pass -- before the bulk re-read of pass B.
    assertEquals("update converges on the write pass via the drain re-read (before the bulk re-read)",
        "newDescription", mirroredGroupDescription(configId));
    // pass B: the re-read captures the target's actual new description into the mirror
    assertEquals(0, fullProvision().getRecordsWithErrors());

    // mirror side: still ONE group, the SAME group (same target id) -- in-place update, not delete +
    // re-create -- and its description converged to the new value.
    assertEquals("group still in the mirror", 1, countSyncBack(configId, "grouper_prov_group"));
    assertEquals("mirror tracks the same group through the update (update, not re-create)",
        groupTargetIdBefore, mirroredGroupTargetId(configId));
    assertEquals("mirror description should converge to the new value on the re-read pass",
        "newDescription", mirroredGroupDescription(configId));

    // NOTE: no rename-as-update test. FreshService groups are matched by name, so renaming would
    // mutate the match key (the Adobe lesson) and could not converge as an in-place update.
    // NOTE: the user (entity) update-converge analogue IS covered, by
    // testFreshAgentEntityUpdateConvergesNextRead below. FreshService users are matched by
    // id + email, so -- exactly like this group test avoids the name match key -- that test mutates
    // jobTitle, a mapped NON-matching entity attribute that round-trips through updateEntity and is
    // captured back into the mirror.
  }

  /**
   * Sync-back convergence of an ENTITY (user) UPDATE on a NON-matching attribute, two-pass full --
   * the USER-side analogue of {@link #testFreshAgentGroupUpdateConvergesNextRead()} (and of
   * SCIM's testUserUpdateConvergesSameRun, which likewise drives the user's value off group
   * membership). FreshService users are matched by id + email, so -- following the Adobe lesson the
   * group test cites -- we do NOT mutate a match key. Instead we mutate {@code jobTitle}, a mapped
   * NON-matching entity attribute:
   * <ul>
   *   <li>it round-trips through {@link FreshAgentTargetDao#updateEntity} -> the Freshservice
   *       {@code job_title} field (the DAO's updateAgentUser overlays it, the mock persists and
   *       re-serves it), and</li>
   *   <li>it is captured back into {@code grouper_prov_user} on the next read via
   *       {@code nativeAttributesEntities} (JSON field {@code /job_title}).</li>
   * </ul>
   *
   * <p>The mark that makes this converge is {@code FreshAgentTargetDao.updateEntity} calling
   * {@code recordTargetNativeUserWrite(id, null)} on success: like the group update mark, it drops
   * the user's captured snapshot and enrolls the id in the end-of-run sync-back drain re-read. That
   * mark is only safe because every FreshAgent user read seam (bulk
   * {@code retrieveAgentUsers} AND the scoped {@code retrieveAgentUserById} the drain uses)
   * re-captures the user into the mirror -- unlike Duo's by-name group cache path, there is no
   * serve-from-cache-without-capture seam for FreshAgent users. So the drain re-read on the
   * write pass repopulates jobTitle, and the mirror converges to the new value on pass A, before the
   * bulk re-read of pass B.
   *
   * <p>Asserts both that the jobTitle VALUE converges AND that it is an in-place update -- the SAME
   * target user id survives (not delete + re-create). {@code jobTitle} is NOT a FreshService default
   * capture attribute, so {@code nativeAttributesEntities} is configured to capture it (with the
   * explicit {@code /job_title} JSON path, since the default {@code /jobTitle} pointer would miss).
   * The Grouper-side driver is membership in a control group {@code test2:titleGroup} (which is NOT
   * itself provisioned): a translationScript maps that boolean to two distinct titles, so adding
   * SUBJ0 to the control group is a pure NON-matching attribute change on the provisioned user.
   */
  public void testFreshAgentEntityUpdateConvergesNextRead() {

    if (!tomcatRunTests()) {
      return;
    }

    String configId = "freshAgentProvisioner";
    Map<String, String> extraConfig = new HashMap<String, String>();
    // Add jobTitle (a mapped NON-matching entity attribute) on top of the util's default id + email.
    // The util's configureProvisionerSuffix skips its own value for any suffix present in extraConfig,
    // so putting numberOfEntityAttributes here overrides the util's "2" -> "3".
    extraConfig.put("numberOfEntityAttributes", "3");
    extraConfig.put("targetEntityAttribute.2.name", "jobTitle");
    extraConfig.put("targetEntityAttribute.2.translateExpressionType", "translationScript");
    // drive jobTitle off membership in a NON-provisioned control group, mirroring SCIM's active-off-
    // membership pattern. Two distinct titles so the update is a real value change.
    extraConfig.put("targetEntityAttribute.2.translateExpression",
        "${provisioningEntityWrapper.isInGroup('test2:titleGroup') ? 'Engineer' : 'Analyst'}");
    // capture jobTitle into the mirror. jobTitle is NOT a FreshService default capture attribute, so
    // configure it explicitly. JSON-array form is required because the Freshservice field is
    // job_title (the CSV form would default the pointer to /jobTitle, which the agent JSON lacks).
    extraConfig.put("nativeAttributesEntities",
        "[{\"name\":\"email\",\"path\":\"/email\"},"
        + "{\"name\":\"active\"},"
        + "{\"name\":\"jobTitle\",\"path\":\"/job_title\"}]");
    setupFreshAgentSyncBack(configId, extraConfig);

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);

    // jobTitle = isInGroup('test2:titleGroup') ? 'Engineer' : 'Analyst'. Create that control group
    // (it is NOT itself provisioned); its parent stem must exist first. SUBJ0 is not in it yet, so
    // the seeded title is 'Analyst'.
    new StemSave(grouperSession).assignName("test2").save();
    Group titleGroup = new GroupSave(grouperSession).assignName("test2:titleGroup").save();

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    // seed: user provisioned with jobTitle 'Analyst' (SUBJ0 not yet in the control group)
    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals("seed: SUBJ0", 1, countSyncBack(configId, "grouper_prov_user"));
    String userTargetIdBefore = mirroredUserTargetId(configId);
    assertNotNull("user should have a target id after seed", userTargetIdBefore);
    assertEquals("seed: original jobTitle captured", "Analyst", mirroredUserJobTitle(configId));

    // change jobTitle (a NON-matching attribute) by adding SUBJ0 to the control group -> the next
    // sync recomputes jobTitle to 'Engineer' -> FreshService updateEntity.
    titleGroup.addMember(SubjectTestHelper.SUBJ0, false);

    // pass A: the jobTitle update reaches the target (updateEntity persists it). updateEntity marks
    // the updated user for the sync-back drain re-read, so the mirror already converges on the write
    // pass -- before the bulk re-read of pass B.
    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals("update converges on the write pass via the drain re-read (before the bulk re-read)",
        "Engineer", mirroredUserJobTitle(configId));

    // pass B: the bulk re-read captures the target's actual new jobTitle into the mirror (idempotent)
    assertEquals(0, fullProvision().getRecordsWithErrors());

    // mirror side: still ONE user, the SAME user (same target id) -- in-place update, not delete +
    // re-create -- and its jobTitle converged to the new value.
    assertEquals("user still in the mirror", 1, countSyncBack(configId, "grouper_prov_user"));
    assertEquals("mirror tracks the same user through the update (update, not re-create)",
        userTargetIdBefore, mirroredUserTargetId(configId));
    assertEquals("mirror jobTitle should converge to the new value on the re-read pass",
        "Engineer", mirroredUserJobTitle(configId));
  }

  /**
   * Sync-back convergence of a membership ADD to an already-provisioned group, two-pass full
   * (FreshService analogue of SCIM's testMembershipAddConvergesSameRun / Box's
   * testBoxMembershipAddConvergesNextRead). Seed test:testGroup with SUBJ0, then add SUBJ1.
   * FreshService write-tracks memberships (insertMembership -> recordTargetNativeMembershipInsert),
   * so the add lands in grouper_prov_mship on the write pass; it is also re-derived read-side
   * (retrieveMembershipsByGroup). This test still drives it two-pass: pass A issues the membership
   * insert (+ SUBJ1 user insert) to the target, pass B re-reads the group's members and the flush
   * stays converged (testGroup, SUBJ1).
   */
  public void testFreshAgentMembershipAddConvergesNextRead() {

    if (!tomcatRunTests()) {
      return;
    }

    String configId = "freshAgentProvisioner";
    setupFreshAgentSyncBack(configId, null);

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    // seed: group + SUBJ0 + the one membership in the mirror
    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals("seed: group", 1, countSyncBack(configId, "grouper_prov_group"));
    assertEquals("seed: SUBJ0", 1, countSyncBack(configId, "grouper_prov_user"));
    assertEquals("seed: the single membership", 1, countSyncBack(configId, "grouper_prov_mship"));

    // add SUBJ1 to the already-provisioned group
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);

    // pass A: the membership insert (and SUBJ1's user insert) hit the target
    assertEquals(0, fullProvision().getRecordsWithErrors());
    // pass B: re-read sees both members; the flush converges the added membership
    assertEquals(0, fullProvision().getRecordsWithErrors());

    assertEquals("group should still be in the mirror", 1, countSyncBack(configId, "grouper_prov_group"));
    assertEquals("both users should be in the mirror after the add", 2,
        countSyncBack(configId, "grouper_prov_user"));
    assertEquals("the added membership should converge on the re-read pass", 2,
        countSyncBack(configId, "grouper_prov_mship"));
  }

  /**
   * Sync-back convergence of a membership REMOVE from a surviving group, two-pass full (FreshService
   * analogue of SCIM's testMembershipRemoveConvergesSameRun / Box's
   * testBoxMembershipRemoveConvergesNextRead). Two groups both hold SUBJ0; SUBJ0 is removed from
   * testGroup only (it survives in otherGroup, so its FreshService user is NOT deactivated). The
   * full-replace flush, fed by the re-read of each group's members, drops exactly testGroup's
   * membership while leaving otherGroup's intact.
   */
  public void testFreshAgentMembershipRemoveConvergesNextRead() {

    if (!tomcatRunTests()) {
      return;
    }

    String configId = "freshAgentProvisioner";
    // membership delete-types are already ON by default in configureProvisioner; pass null.
    setupFreshAgentSyncBack(configId, null);

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    Group otherGroup = new GroupSave(grouperSession).assignName("test:otherGroup").save();
    // SUBJ0 in BOTH groups so removing it from testGroup leaves it provisioned (still in otherGroup)
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    otherGroup.addMember(SubjectTestHelper.SUBJ0, false);

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    // seed: both groups + SUBJ0 + both memberships in the mirror
    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals("seed: both groups", 2, countSyncBack(configId, "grouper_prov_group"));
    assertEquals("seed: SUBJ0", 1, countSyncBack(configId, "grouper_prov_user"));
    assertEquals("seed: both memberships", 2, countSyncBack(configId, "grouper_prov_mship"));

    // remove SUBJ0 from testGroup only (still in otherGroup)
    testGroup.deleteMember(SubjectTestHelper.SUBJ0);

    // pass A: the membership-remove write hits the target
    assertEquals(0, fullProvision().getRecordsWithErrors());
    // pass B: re-read of testGroup's members no longer includes SUBJ0; the full-replace flush drops
    // (testGroup,SUBJ0) while otherGroup's SUBJ0 membership survives
    assertEquals(0, fullProvision().getRecordsWithErrors());

    assertEquals("both groups should still be in the mirror", 2,
        countSyncBack(configId, "grouper_prov_group"));
    assertEquals("SUBJ0 should still be in the mirror (still in otherGroup)", 1,
        countSyncBack(configId, "grouper_prov_user"));
    assertEquals("testGroup's membership should be gone, otherGroup's should remain", 1,
        countSyncBack(configId, "grouper_prov_mship"));
  }

  /**
   * Multi-sync coverage with data evolution between rounds, FreshService analogue of SCIM's
   * testFullProvisionReflectsDataChangesAcrossSyncs / Box's
   * testBoxFullSyncReflectsDataChangesAcrossSyncs. Round 1: testGroup with SUBJ0 only, seeded via
   * two passes. Round 2: add SUBJ1 (Grouper-side) AND insert a target-drift orphan group + orphan
   * user directly into the FreshService mock (with delete-types DISABLED so they persist). Round 3:
   * two more passes -> the mirror reflects the new state (3 users: SUBJ0, SUBJ1, orphan; 2 groups:
   * testGroup, orphan; 2 memberships in testGroup), and the orphan user's email value round-trips.
   */
  public void testFreshAgentFullSyncReflectsDataChangesAcrossSyncs() {

    if (!tomcatRunTests()) {
      return;
    }

    String configId = "freshAgentProvisioner";
    // DISABLE all delete-types (FreshService defaults them ON) so the Round 2 orphans persist across
    // syncs. Each axis: turn ON customize*Crud (so the explicit key is accepted by validation) and
    // set the umbrella delete*=false. This is the inverse of Box, which defaults delete-types off.
    Map<String, String> noDeletes = new HashMap<String, String>();
    noDeletes.put("customizeGroupCrud", "true");
    noDeletes.put("deleteGroups", "false");
    noDeletes.put("customizeEntityCrud", "true");
    noDeletes.put("deleteEntities", "false");
    noDeletes.put("customizeMembershipCrud", "true");
    noDeletes.put("deleteMemberships", "false");
    setupFreshAgentSyncBack(configId, noDeletes);

    GrouperSession grouperSession = GrouperSession.startRootSession();

    // ===================== ROUND 1: initial state =====================

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals(0, fullProvision().getRecordsWithErrors());

    assertEquals("round 1: 1 prov_user row for SUBJ0", 1, countSyncBack(configId, "grouper_prov_user"));
    assertEquals("round 1: 1 prov_group row for testGroup", 1, countSyncBack(configId, "grouper_prov_group"));
    assertEquals("round 1: 1 prov_mship row for SUBJ0 in testGroup", 1, countSyncBack(configId, "grouper_prov_mship"));

    // ===================== ROUND 2: data changes =====================

    // Grouper-side: add SUBJ1 to testGroup. next full sync inserts SUBJ1 + the membership.
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);

    // Target-side drift: insert an orphan group + orphan user directly into the FreshService mock
    // (same SQL idiom the existing FreshService forward tests use to seed the mock tables). These
    // are unknown to Grouper; with delete-types off they persist across the next sync. The orphan
    // user is active='T' so the read path returns it. id/name/email are explicit (NOT NULL columns).
    new GcDbAccess().connectionName("grouper")
        .sql("insert into mock_freshagent_group (id, name, description) values (8800001, 'orphanGroupAddedMidTest', 'drift group')")
        .executeSql();
    new GcDbAccess().connectionName("grouper")
        .sql("insert into mock_freshagent_user (id, email, first_name, last_name, active) "
            + "values (8800002, 'orphan.evolve@example.edu', 'Orphan', 'Evolve', 'T')")
        .executeSql();

    // ===================== ROUND 3: second full sync + assertions =====================

    // pass A writes SUBJ1 + membership to the target; pass B re-reads everything (Grouper's + the
    // drift orphans) and refreshes the mirror.
    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals(0, fullProvision().getRecordsWithErrors());

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    long syncInternalId = gcGrouperSync.getInternalId();

    assertEquals("round 3: 3 prov_user rows expected (SUBJ0, SUBJ1, orphan_user)", 3,
        countSyncBack(configId, "grouper_prov_user"));
    assertEquals("round 3: 2 prov_group rows expected (testGroup, orphan_group)", 2,
        countSyncBack(configId, "grouper_prov_group"));
    assertEquals("round 3: 2 prov_mship rows expected (SUBJ0 + SUBJ1 in testGroup)", 2,
        countSyncBack(configId, "grouper_prov_mship"));

    // the orphan group landed in the mirror, unlinked (no Grouper group)
    int orphanGroupRow = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from grouper_prov_group "
            + "where grouper_sync_internal_id = ? and target_group_id = ? and group_internal_id is null")
        .addBindVar(syncInternalId).addBindVar("8800001").select(int.class);
    assertEquals("orphan group should land in prov_group with group_internal_id IS NULL", 1,
        orphanGroupRow);

    // the orphan user's email value round-trips through the reporting view (proves target-drift
    // entities are captured with their actual attributes). email IS a FreshService default entity
    // capture attribute (DEFAULT_ENTITY_ATTRS, from /email).
    String orphanUserEmailInReporting = new GcDbAccess().connectionName("grouper")
        .sql("select value_string from grouper_prov_user_attr_v "
            + "where grouper_sync_id = (select id from grouper_sync where internal_id = ?) "
            + "and target_user_id = ? and attribute_name = 'email'")
        .addBindVar(syncInternalId).addBindVar("8800002").select(String.class);
    assertEquals("orphan user's email should round-trip through reporting", "orphan.evolve@example.edu",
        orphanUserEmailInReporting);
  }

  /**
   * Strict-native capture of orphan target objects, FreshService analogue of SCIM's
   * testFullProvisionCapturesOrphanTargetEntities / Box's testBoxFullSyncCapturesOrphanTargetEntities.
   * With delete-types DISABLED, an orphan group + orphan user that exist in the FreshService target
   * but are unknown to Grouper are still captured into the mirror -- with NULL Grouper-side linkage
   * (group_internal_id / member_internal_id) -- alongside Grouper's own testGroup + SUBJ0/SUBJ1,
   * which keep their linkage populated.
   */
  public void testFreshAgentFullSyncCapturesOrphanTargetEntities() {

    if (!tomcatRunTests()) {
      return;
    }

    String configId = "freshAgentProvisioner";
    // disable delete-types so the orphans persist across the run (FreshService defaults them ON)
    Map<String, String> noDeletes = new HashMap<String, String>();
    noDeletes.put("customizeGroupCrud", "true");
    noDeletes.put("deleteGroups", "false");
    noDeletes.put("customizeEntityCrud", "true");
    noDeletes.put("deleteEntities", "false");
    noDeletes.put("customizeMembershipCrud", "true");
    noDeletes.put("deleteMemberships", "false");
    setupFreshAgentSyncBack(configId, noDeletes);

    GrouperSession grouperSession = GrouperSession.startRootSession();

    // pre-populate orphans directly into the FreshService mock before the provisioner runs. The
    // orphan user is active='T' so the read path returns it.
    new GcDbAccess().connectionName("grouper")
        .sql("insert into mock_freshagent_group (id, name, description) values (8810001, 'orphanGroupNotInGrouper', 'orphan group')")
        .executeSql();
    new GcDbAccess().connectionName("grouper")
        .sql("insert into mock_freshagent_user (id, email, first_name, last_name, active) "
            + "values (8810002, 'orphan.user@example.edu', 'Orphan', 'User', 'T')")
        .executeSql();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    // two passes: pass 1 inserts Grouper's objects (orphans untouched, delete-types off); pass 2
    // reads orphans + Grouper's objects and the flush captures all of them.
    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals(0, fullProvision().getRecordsWithErrors());

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    long syncInternalId = gcGrouperSync.getInternalId();

    // orphan group landed with NULL group_internal_id
    int orphanGroupRowsTotal = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from grouper_prov_group "
            + "where grouper_sync_internal_id = ? and target_group_id = ?")
        .addBindVar(syncInternalId).addBindVar("8810001").select(int.class);
    assertEquals("expected exactly 1 prov_group row for the orphan group", 1, orphanGroupRowsTotal);

    int orphanGroupRowsUnlinked = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from grouper_prov_group "
            + "where grouper_sync_internal_id = ? and target_group_id = ? and group_internal_id is null")
        .addBindVar(syncInternalId).addBindVar("8810001").select(int.class);
    assertEquals("orphan group's prov_group row must have group_internal_id IS NULL", 1,
        orphanGroupRowsUnlinked);

    // orphan user landed with NULL member_internal_id
    int orphanUserRowsTotal = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from grouper_prov_user "
            + "where grouper_sync_internal_id = ? and target_user_id = ?")
        .addBindVar(syncInternalId).addBindVar("8810002").select(int.class);
    assertEquals("expected exactly 1 prov_user row for the orphan user", 1, orphanUserRowsTotal);

    int orphanUserRowsUnlinked = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from grouper_prov_user "
            + "where grouper_sync_internal_id = ? and target_user_id = ? and member_internal_id is null")
        .addBindVar(syncInternalId).addBindVar("8810002").select(int.class);
    assertEquals("orphan user's prov_user row must have member_internal_id IS NULL", 1,
        orphanUserRowsUnlinked);

    // Grouper's own testGroup + 2 members land alongside, with linkage populated
    int testGroupRowsLinked = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from grouper_prov_group "
            + "where grouper_sync_internal_id = ? and target_group_id != ? and group_internal_id is not null")
        .addBindVar(syncInternalId).addBindVar("8810001").select(int.class);
    assertEquals("Grouper's testGroup prov_group row must have group_internal_id linked", 1,
        testGroupRowsLinked);

    int nonOrphanUserRowsLinked = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from grouper_prov_user "
            + "where grouper_sync_internal_id = ? and target_user_id != ? and member_internal_id is not null")
        .addBindVar(syncInternalId).addBindVar("8810002").select(int.class);
    assertEquals("Grouper-provisioned prov_user rows (SUBJ0 + SUBJ1) must have member_internal_id linked",
        2, nonOrphanUserRowsLinked);

    // a FreshService default group attribute (name) is captured in the catalog
    int nameCatalog = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from grouper_prov_group_attr "
            + "where grouper_sync_internal_id = ? and attribute_name = 'name'")
        .addBindVar(syncInternalId).select(int.class);
    assertEquals("default group attribute 'name' should be in the per-provisioner catalog", 1,
        nameCatalog);

    // sanity: 'id' must NOT be captured as an attribute -- it is already the target_group_id column
    int idAsGroupAttrRows = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from grouper_prov_group_attr "
            + "where grouper_sync_internal_id = ? and attribute_name = 'id'")
        .addBindVar(syncInternalId).select(int.class);
    assertEquals("'id' must not appear in grouper_prov_group_attr (already target_group_id column)", 0,
        idAsGroupAttrRows);
  }

  /**
   * Strict-native capture on the MEMBERSHIP axis, FreshService analogue of SCIM's
   * testFullProvisionCapturesMembershipsFromOrphanGroup / Box's
   * testBoxFullSyncCapturesMembershipsFromOrphanGroup. An orphan group with an orphan member
   * (neither known to Grouper) is wired in the FreshService mock (mock_freshagent_membership).
   * FreshService memberships are group-centric, so when the daemon lists groups it also reads the
   * orphan group's members (retrieveMembershipsByGroup) -- that membership must land in
   * grouper_prov_mship alongside Grouper's own, proving strict-native membership capture is
   * independent of Grouper knowledge.
   */
  public void testFreshAgentFullSyncCapturesMembershipsFromOrphanGroup() {

    if (!tomcatRunTests()) {
      return;
    }

    String configId = "freshAgentProvisioner";
    // disable delete-types so the orphan group + its membership persist (FreshService defaults ON)
    Map<String, String> noDeletes = new HashMap<String, String>();
    noDeletes.put("customizeGroupCrud", "true");
    noDeletes.put("deleteGroups", "false");
    noDeletes.put("customizeEntityCrud", "true");
    noDeletes.put("deleteEntities", "false");
    noDeletes.put("customizeMembershipCrud", "true");
    noDeletes.put("deleteMemberships", "false");
    setupFreshAgentSyncBack(configId, noDeletes);

    GrouperSession grouperSession = GrouperSession.startRootSession();

    // orphan group + orphan user + the membership wiring them, all in the FreshService mock. The
    // membership FKs require the group and user rows to exist first (mock_freshagent_mship_*_fkey).
    new GcDbAccess().connectionName("grouper")
        .sql("insert into mock_freshagent_group (id, name, description) values (8820001, 'orphanGroupWithMembers', 'orphan group')")
        .executeSql();
    new GcDbAccess().connectionName("grouper")
        .sql("insert into mock_freshagent_user (id, email, first_name, last_name, active) "
            + "values (8820002, 'orphan.mship@example.edu', 'Orphan', 'Mship', 'T')")
        .executeSql();
    new GcDbAccess().connectionName("grouper")
        .sql("insert into mock_freshagent_membership (id, group_id, user_id) values (8820003, 8820001, 8820002)")
        .executeSql();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals(0, fullProvision().getRecordsWithErrors());

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    long syncInternalId = gcGrouperSync.getInternalId();

    // the orphan group's membership lands in prov_mship (join through prov_group/prov_user, which
    // hold the target ids -- prov_mship itself only has the FK internal ids)
    int orphanMshipRows = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from grouper_prov_mship pm "
            + "join grouper_prov_group pg on pg.internal_id = pm.prov_group_internal_id "
            + "join grouper_prov_user pu on pu.internal_id = pm.prov_user_internal_id "
            + "where pm.grouper_sync_internal_id = ? and pg.target_group_id = ? and pu.target_user_id = ?")
        .addBindVar(syncInternalId).addBindVar("8820001").addBindVar("8820002")
        .select(int.class);
    assertEquals("expected 1 prov_mship row for orphan group -> orphan user", 1, orphanMshipRows);

    // Grouper's own memberships land alongside (3 total: SUBJ0 + SUBJ1 in testGroup + the orphan)
    assertEquals("expected 3 prov_mship rows total (2 from testGroup + 1 orphan)", 3,
        countSyncBack(configId, "grouper_prov_mship"));
  }

  /**
   * !selectAll* scope excludes orphans, FreshService analogue of SCIM's
   * testSelectAllFalseExcludesOrphans / Box's testBoxSelectAllFalseExcludesOrphans. With
   * selectAllGroups=false and selectAllEntities=false the daemon fetches only the resources mapped
   * to Grouper-provisioned objects (by id/name), never a server-wide listing -- so an orphan
   * group/user that the FreshService target has but Grouper does not must NOT land in the mirror.
   */
  public void testFreshAgentSelectAllFalseExcludesOrphans() {

    if (!tomcatRunTests()) {
      return;
    }

    String configId = "freshAgentProvisioner";
    Map<String, String> extraConfig = new HashMap<String, String>();
    extraConfig.put("selectAllGroups", "false");
    extraConfig.put("selectAllEntities", "false");
    // disable the unrelated loadEntitiesToGrouperTable feature -- its loader NPEs when a scoped
    // retrieve returns null (same defensive override the existing FreshService scoped sync-back
    // test, testFreshAgentFullSyncSelectByIdsPopulatesGenericTables, applies).
    extraConfig.put("loadEntitiesToGrouperTable", "false");
    setupFreshAgentSyncBack(configId, extraConfig);

    GrouperSession grouperSession = GrouperSession.startRootSession();

    // pre-populate an orphan group + orphan user -- must NOT appear in reporting because
    // selectAll=false makes the daemon fetch only by id/name (Grouper-known resources only).
    new GcDbAccess().connectionName("grouper")
        .sql("insert into mock_freshagent_group (id, name, description) values (8830001, 'orphanGroupSelectAllFalse', 'orphan group')")
        .executeSql();
    new GcDbAccess().connectionName("grouper")
        .sql("insert into mock_freshagent_user (id, email, first_name, last_name, active) "
            + "values (8830002, 'orphan.selnone@example.edu', 'Orphan', 'SelNone', 'T')")
        .executeSql();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals(0, fullProvision().getRecordsWithErrors());

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    long syncInternalId = gcGrouperSync.getInternalId();

    // Grouper-known resources still captured
    assertTrue("Grouper-provisioned testGroup should still be in prov_group",
        countSyncBack(configId, "grouper_prov_group") >= 1);
    assertTrue("Grouper-provisioned SUBJ0/SUBJ1 should still be in prov_user",
        countSyncBack(configId, "grouper_prov_user") >= 2);

    // orphans must NOT be captured (selectAll=false -> no server-wide listing -> no capture)
    int orphanGroupRows = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from grouper_prov_group "
            + "where grouper_sync_internal_id = ? and target_group_id = ?")
        .addBindVar(syncInternalId).addBindVar("8830001").select(int.class);
    assertEquals("orphan group must NOT be captured when selectAllGroups=false", 0, orphanGroupRows);

    int orphanUserRows = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from grouper_prov_user "
            + "where grouper_sync_internal_id = ? and target_user_id = ?")
        .addBindVar(syncInternalId).addBindVar("8830002").select(int.class);
    assertEquals("orphan user must NOT be captured when selectAllEntities=false", 0, orphanUserRows);
  }

  /**
   * Broken-target delete stays in the mirror, FreshService analogue of SCIM's
   * testUserDeleteBrokenTargetStaysInMirror / Box's testBoxUserDeleteBrokenTargetStaysInMirror. A
   * target object the daemon did NOT remove must STAY captured on the re-read ("verify, don't
   * assume": FreshService re-reads and finds it still present).
   *
   * <p>FreshService analogue mechanism: we have no mock knob to fake a broken delete, so instead we
   * DISABLE entity deletion. SUBJ0 is removed from testGroup in Grouper, but with deleteEntities
   * off the daemon never deactivates the user in the target -- so the user (still active) and its
   * group remain, and the re-read keeps them in the mirror. The group itself is never deleted, so
   * it stays too. NB delete-types are ON by default for FreshService, so we override entity delete
   * to OFF (customizeEntityCrud=true + deleteEntities=false).
   */
  public void testFreshAgentUserDeleteBrokenTargetStaysInMirror() {

    if (!tomcatRunTests()) {
      return;
    }

    String configId = "freshAgentProvisioner";
    // Disable entity deletion so the daemon will NOT deactivate SUBJ0 in the target once SUBJ0
    // becomes unprovisionable. customizeEntityCrud stays ON (it already is by default) so the
    // explicit deleteEntities=false key is accepted by validation.
    Map<String, String> noEntityDelete = new HashMap<String, String>();
    noEntityDelete.put("customizeEntityCrud", "true");
    noEntityDelete.put("deleteEntities", "false");
    setupFreshAgentSyncBack(configId, noEntityDelete);

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    // seed: group + SUBJ0 + their membership in the mirror
    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals("seed: group", 1, countSyncBack(configId, "grouper_prov_group"));
    assertEquals("seed: SUBJ0", 1, countSyncBack(configId, "grouper_prov_user"));

    // remove SUBJ0 from the group in Grouper. With entity-delete off the daemon does not deactivate
    // the user in the target, so the target still has an ACTIVE SUBJ0 (and the membership).
    testGroup.deleteMember(SubjectTestHelper.SUBJ0);

    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals(0, fullProvision().getRecordsWithErrors());

    // the group was never deleted -> still in the mirror
    assertEquals("group row should stay (group was not deleted)", 1,
        countSyncBack(configId, "grouper_prov_group"));

    // confirm the target still has the user ACTIVE (the daemon did not deactivate it), so the
    // re-read (includeInactive=false) keeps it
    int mockActiveUserRows = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from mock_freshagent_user where active = 'T'").select(int.class);
    assertEquals("the user row should remain ACTIVE in the target (entity delete is off)", 1,
        mockActiveUserRows);

    assertEquals("user should STAY in the mirror (its deactivate was never performed)", 1,
        countSyncBack(configId, "grouper_prov_user"));
  }

  /**
   * loadGroupsToGenericGrouperTable in isolation, FreshService analogue of SCIM's
   * testLoadGroupsFlagInIsolation / Box's testBoxLoadGroupsFlagInIsolation. Only the groups flag is
   * on -> only grouper_prov_group rows are written; prov_user and prov_mship stay empty even though
   * the daemon still reads users (for provisioning) and memberships (for diffing).
   */
  public void testFreshAgentLoadGroupsFlagInIsolation() {

    if (!tomcatRunTests()) {
      return;
    }

    String configId = "freshAgentProvisioner";
    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();
    FreshAgentProvisionerTestUtils.configureFreshAgentProvisioner(
        new FreshAgentProvisionerTestConfigInput()
            .assignConfigId(configId)
            .addExtraConfig("recalculateAllOperations", "true")
            .addExtraConfig("loadGroupsToGenericGrouperTable", "true")
            .addExtraConfig("loadEntitiesToGenericGrouperTable", "false")
            .addExtraConfig("loadMembershipsToGenericGrouperTable", "false"));
    GrouperUtil.sleep(5000);
    GrouperStartup.startup();

    FreshAgentApiCommands.retrieveAgentUsers("freshServiceDev", false);
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_group").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_user").executeSql();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals(0, fullProvision().getRecordsWithErrors());

    assertTrue("expected >=1 prov_group row when groups capture is on",
        countSyncBack(configId, "grouper_prov_group") >= 1);
    assertEquals("expected 0 prov_user rows when entities capture is off", 0,
        countSyncBack(configId, "grouper_prov_user"));
    assertEquals("expected 0 prov_mship rows when memberships capture is off", 0,
        countSyncBack(configId, "grouper_prov_mship"));
  }

  /**
   * loadEntitiesToGenericGrouperTable in isolation, FreshService analogue of SCIM's
   * testLoadEntitiesFlagInIsolation / Box's testBoxLoadEntitiesFlagInIsolation. Only the entities
   * flag is on -> only grouper_prov_user rows are written; prov_group and prov_mship stay empty.
   */
  public void testFreshAgentLoadEntitiesFlagInIsolation() {

    if (!tomcatRunTests()) {
      return;
    }

    String configId = "freshAgentProvisioner";
    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();
    FreshAgentProvisionerTestUtils.configureFreshAgentProvisioner(
        new FreshAgentProvisionerTestConfigInput()
            .assignConfigId(configId)
            .addExtraConfig("recalculateAllOperations", "true")
            .addExtraConfig("loadGroupsToGenericGrouperTable", "false")
            .addExtraConfig("loadEntitiesToGenericGrouperTable", "true")
            .addExtraConfig("loadMembershipsToGenericGrouperTable", "false"));
    GrouperUtil.sleep(5000);
    GrouperStartup.startup();

    FreshAgentApiCommands.retrieveAgentUsers("freshServiceDev", false);
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_group").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_user").executeSql();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals(0, fullProvision().getRecordsWithErrors());

    assertEquals("expected 0 prov_group rows when groups capture is off", 0,
        countSyncBack(configId, "grouper_prov_group"));
    assertTrue("expected >=2 prov_user rows (SUBJ0 + SUBJ1) when entities capture is on",
        countSyncBack(configId, "grouper_prov_user") >= 2);
    assertEquals("expected 0 prov_mship rows when memberships capture is off", 0,
        countSyncBack(configId, "grouper_prov_mship"));
  }

  /**
   * loadMembershipsToGenericGrouperTable off, FreshService analogue of SCIM's
   * testLoadMembershipsFlagOff / Box's testBoxLoadMembershipsFlagOff. Both object loads on but
   * memberships off -> prov_group and prov_user populate, prov_mship stays empty. Proves the
   * membership gate is independent of the object gates.
   */
  public void testFreshAgentLoadMembershipsFlagOff() {

    if (!tomcatRunTests()) {
      return;
    }

    String configId = "freshAgentProvisioner";
    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();
    FreshAgentProvisionerTestUtils.configureFreshAgentProvisioner(
        new FreshAgentProvisionerTestConfigInput()
            .assignConfigId(configId)
            .addExtraConfig("recalculateAllOperations", "true")
            .addExtraConfig("loadGroupsToGenericGrouperTable", "true")
            .addExtraConfig("loadEntitiesToGenericGrouperTable", "true")
            .addExtraConfig("loadMembershipsToGenericGrouperTable", "false"));
    GrouperUtil.sleep(5000);
    GrouperStartup.startup();

    FreshAgentApiCommands.retrieveAgentUsers("freshServiceDev", false);
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_group").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_user").executeSql();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals(0, fullProvision().getRecordsWithErrors());

    assertTrue("expected >=1 prov_group row", countSyncBack(configId, "grouper_prov_group") >= 1);
    assertTrue("expected >=2 prov_user rows (SUBJ0 + SUBJ1)",
        countSyncBack(configId, "grouper_prov_user") >= 2);
    assertEquals("expected 0 prov_mship rows when memberships capture is off", 0,
        countSyncBack(configId, "grouper_prov_mship"));
  }

  /**
   * INCREMENTAL sync-back coverage for FreshService (FreshService analogue of Box's
   * testBoxIncrementalSyncBackNoSpuriousDeletes). FreshService captures groups/users on the READ
   * path, and now also captures memberships on the WRITE path (the DAO's insertMembership /
   * deleteMembership success paths write-track the (group,user) target ids into the native mirror,
   * matching adobe/scim2/dropbox/okta) -- feeding GRP-7048 "memberships from sync-back cache". An
   * incremental cycle re-reads only the changed objects (it has canRetrieveGroup/Entity, so the
   * adapter decomposes to per-id reads that fire the object capture seams), and the incremental flush
   * is a SCOPED upsert (it does NOT full-replace, so it will not wrongly delete untouched mirror rows).
   *
   * <p>After seeding via full sync and priming the changelog consumer, adding a member drives an
   * incremental that (a) re-reads the changed group/entity and so does NOT shrink the existing
   * GROUP/USER mirror (no spurious deletes -- the regression the scoped incremental flush guards
   * against) and (b) captures the newly added member's user object into prov_user. It intentionally
   * does NOT assert prov_mship on this incremental cycle: even with write-side membership capture, the
   * incremental scoped membership flush plus read-before-write timing can transiently clear the
   * changed group's rows, re-converging on the next full sync (the ~1-cycle lag). Same-run membership
   * convergence is covered by the two-pass full tests above (which assert on the write pass).
   */
  public void testFreshAgentIncrementalSyncBackNoSpuriousDeletes() {

    if (!tomcatRunTests()) {
      return;
    }

    String configId = "freshAgentProvisioner";
    setupFreshAgentSyncBack(configId, null);

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    // seed via full sync: group + SUBJ0 + SUBJ1 + their memberships in the mirror
    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals(0, fullProvision().getRecordsWithErrors());

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    long syncInternalId = gcGrouperSync.getInternalId();

    int provGroupRowsBefore = countSyncBack(configId, "grouper_prov_group");
    int provUserRowsBefore = countSyncBack(configId, "grouper_prov_user");
    int provMshipRowsBefore = countSyncBack(configId, "grouper_prov_mship");
    assertTrue("seed should have >=1 prov_group row", provGroupRowsBefore >= 1);
    assertEquals("seed should have 2 prov_user rows", 2, provUserRowsBefore);
    assertEquals("seed should have 2 prov_mship rows", 2, provMshipRowsBefore);

    // prime the changelog consumer: its FIRST run only initializes its changelog position
    // (processes nothing), so without this priming pass the change below is never consumed.
    incrementalProvision();

    // incremental add: a third member. The incremental re-reads the changed group/entity, firing the
    // FreshService read-capture seams, and the scoped flush upserts -- it must NOT drop untouched rows.
    testGroup.addMember(SubjectTestHelper.SUBJ2, false);
    incrementalProvision();

    // (a) no spurious deletes on the GROUP axis: the scoped incremental flush left existing rows intact
    assertTrue("incremental must not shrink prov_group; before=" + provGroupRowsBefore
        + " after=" + countSyncBack(configId, "grouper_prov_group"),
        countSyncBack(configId, "grouper_prov_group") >= provGroupRowsBefore);
    // NB: prov_mship is intentionally NOT asserted on this incremental cycle. FreshService now
    // write-tracks memberships (so an add converges same-run on a FULL sync -- see the two-pass full
    // tests above, which assert on the write pass), but on an INCREMENTAL cycle the scoped membership
    // flush for the changed group, combined with read-before-write timing, can transiently clear
    // testGroup's rows and re-converge only on the next full sync (the ~1-cycle lag the other
    // provisioners' incremental tests also decline to assert). Here we only guard group/user no-shrink.

    // (b) the newly added member's user object is captured (object capture via the per-id re-read)
    assertEquals("SUBJ2's user object should be captured into prov_user this incremental cycle", 3,
        countSyncBack(configId, "grouper_prov_user"));

    // catalog stays deduped per (sync, attribute_name) after the incremental (the unique-key
    // regression guarded on the LDAP/SCIM side; FreshService shares the same generic flush code)
    int dupGroupAttr = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from (select grouper_sync_internal_id, attribute_name, count(*) c "
            + "from grouper_prov_group_attr where grouper_sync_internal_id = ? "
            + "group by grouper_sync_internal_id, attribute_name having count(*) > 1) t")
        .addBindVar(syncInternalId).select(int.class);
    assertEquals("group attr catalog should stay deduped per (sync,name) after incremental", 0,
        dupGroupAttr);
  }

  /**
   * roles are read-only in Freshservice: list and view only
   */
  public void testRetrieveAgentRoles() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    insertMockRole(1L, "Default agent");
    insertMockRole(101L, "Help desk");

    List<FreshAgentRole> roles = FreshAgentApiCommands.retrieveAgentRoles("freshServiceDev");
    assertEquals(2, roles.size());

    FreshAgentRole role = FreshAgentApiCommands.retrieveAgentRole("freshServiceDev", 101L);
    assertNotNull(role);
    assertEquals("Help desk", role.getName());
    assertEquals("role_101", role.toProvisioningGroup().getId());
    assertEquals("role", role.toProvisioningGroup().retrieveAttributeValueString("groupType"));

    assertNull(FreshAgentApiCommands.retrieveAgentRole("freshServiceDev", 999L));

    assertTrue(FreshAgentRole.isRoleTargetId("role_101"));
    assertFalse(FreshAgentRole.isRoleTargetId("101"));
    assertEquals(new Long(101L), FreshAgentRole.roleIdFromTargetId("role_101"));
  }

  /**
   * role memberships are the roles array on the agent: GET the agent, change the roles, PUT the roles back.
   * Agents need at least one role, so the last role is replaced with the fallback (default) role
   */
  public void testAddRemoveAgentRole() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    insertMockRole(1L, "Default agent");
    insertMockRole(101L, "Help desk");

    FreshAgentUser userToCreate = new FreshAgentUser();
    userToCreate.setFirstName("John");
    userToCreate.setLastName("Smith");
    userToCreate.setEmail("jsmith@test.edu");
    FreshAgentUser createdUser = createAgentUserWithRole(userToCreate);
    Long userId = createdUser.getId();

    // add a second role, the first is kept
    FreshAgentApiCommands.addAgentRole("freshServiceDev", userId, 101L, "entire_helpdesk");
    FreshAgentUser user = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", userId, false);
    assertTrue(user.hasRoleId(1L));
    assertTrue(user.hasRoleId(101L));
    assertEquals(1, FreshAgentApiCommands.retrieveMembershipsByRole("freshServiceDev", 101L, null).size());

    // adding again is a no-op
    FreshAgentApiCommands.addAgentRole("freshServiceDev", userId, 101L, "entire_helpdesk");

    // remove the default role, the other role is kept
    FreshAgentApiCommands.removeAgentRole("freshServiceDev", userId, 1L, 1L, "entire_helpdesk");
    user = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", userId, false);
    assertFalse(user.hasRoleId(1L));
    assertTrue(user.hasRoleId(101L));

    // remove the last role, it is replaced with the fallback role
    FreshAgentApiCommands.removeAgentRole("freshServiceDev", userId, 101L, 1L, "entire_helpdesk");
    user = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", userId, false);
    assertTrue(user.hasRoleId(1L));
    assertFalse(user.hasRoleId(101L));
    assertEquals(0, FreshAgentApiCommands.retrieveMembershipsByRole("freshServiceDev", 101L, null).size());

    // removing a role the agent does not have is a no-op
    FreshAgentApiCommands.removeAgentRole("freshServiceDev", userId, 101L, 1L, "entire_helpdesk");

    // cannot remove the last role if it is the fallback role
    try {
      FreshAgentApiCommands.removeAgentRole("freshServiceDev", userId, 1L, 1L, "entire_helpdesk");
      fail("should not be able to remove the last role");
    } catch (RuntimeException re) {
      assertTrue(re.getMessage(), re.getMessage().contains("at least one role"));
    }
    user = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", userId, false);
    assertTrue(user.hasRoleId(1L));
  }

  /**
   * Freshservice returns "groups": [] on roles that are not specified_groups, but gives an error if groups is
   * sent back on those roles.  Add and remove a role on an agent who has other roles.  The groups of a
   * specified_groups role are kept
   */
  public void testAddRemoveAgentRoleGroupsInvalidForAssignmentScope() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    insertMockRole(1L, "Default agent");
    insertMockRole(101L, "Help desk");
    insertMockRole(102L, "Specified groups role");

    FreshAgentUser userToCreate = new FreshAgentUser();
    userToCreate.setFirstName("John");
    userToCreate.setLastName("Smith");
    userToCreate.setEmail("jsmith@test.edu");
    userToCreate.setRolesJson("[{\"role_id\":1,\"assignment_scope\":\"entire_helpdesk\"},"
        + "{\"role_id\":102,\"assignment_scope\":\"specified_groups\",\"groups\":[1001,1002]}]");
    Long userId = FreshAgentApiCommands.createAgentUser("freshServiceDev", userToCreate, true).getId();

    // the agent comes back with an empty groups array on the entire_helpdesk role
    FreshAgentUser user = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", userId, false);
    assertEquals("[]", retrieveRoleGroups(user, 1L));
    assertEquals("[1001,1002]", retrieveRoleGroups(user, 102L));

    FreshAgentApiCommands.addAgentRole("freshServiceDev", userId, 101L, "entire_helpdesk");

    user = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", userId, false);
    assertTrue(user.hasRoleId(1L));
    assertTrue(user.hasRoleId(101L));
    assertEquals("[1001,1002]", retrieveRoleGroups(user, 102L));

    FreshAgentApiCommands.removeAgentRole("freshServiceDev", userId, 101L, 1L, "entire_helpdesk");

    user = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", userId, false);
    assertTrue(user.hasRoleId(1L));
    assertFalse(user.hasRoleId(101L));
    assertEquals("[1001,1002]", retrieveRoleGroups(user, 102L));
  }

  /**
   * updating an attribute GETs the agent and PUTs it back, that should not send the roles in a way that
   * Freshservice does not allow (see testAddRemoveAgentRoleGroupsInvalidForAssignmentScope), or change them
   */
  public void testUpdateAgentUserGroupsInvalidForAssignmentScope() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    FreshAgentUser userToCreate = new FreshAgentUser();
    userToCreate.setFirstName("John");
    userToCreate.setLastName("Smith");
    userToCreate.setEmail("jsmith@test.edu");
    userToCreate.setRolesJson("[{\"role_id\":1,\"assignment_scope\":\"entire_helpdesk\"},"
        + "{\"role_id\":102,\"assignment_scope\":\"specified_groups\",\"groups\":[1001,1002]}]");
    Long userId = FreshAgentApiCommands.createAgentUser("freshServiceDev", userToCreate, true).getId();

    FreshAgentUser userToUpdate = new FreshAgentUser();
    userToUpdate.setId(userId);
    userToUpdate.setJobTitle("Engineer");
    FreshAgentApiCommands.updateAgentUser("freshServiceDev", userToUpdate, GrouperUtil.toSet("jobTitle"));

    FreshAgentUser user = FreshAgentApiCommands.retrieveAgentUserById("freshServiceDev", userId, false);
    assertEquals("Engineer", user.getJobTitle());
    assertEquals("John", user.getFirstName());
    assertEquals("[]", retrieveRoleGroups(user, 1L));
    assertEquals("[1001,1002]", retrieveRoleGroups(user, 102L));
  }

  /**
   * @param user
   * @param roleId
   * @return the groups array of a role of the agent as json, or null if the agent does not have the role
   */
  private static String retrieveRoleGroups(FreshAgentUser user, long roleId) {
    JsonNode rolesNode = GrouperUtil.jsonJacksonNode(user.getRolesJson());
    for (int i = 0; i < rolesNode.size(); i++) {
      if (roleId == GrouperUtil.jsonJacksonGetLong(rolesNode.get(i), "role_id")) {
        return GrouperUtil.jsonJacksonToString(rolesNode.get(i).get("groups"));
      }
    }
    return null;
  }

  /**
   * a folder with group type metadata "role" provisions its groups to existing roles, another folder
   * provisions to agent groups.  A role that does not exist is skipped with an error, everything else
   * is provisioned, and the job ends in error
   */
  public void testFullSyncRoles() {

    if (!tomcatRunTests()) {
      return;
    }

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    FreshAgentProvisionerTestUtils.configureFreshAgentProvisioner(
        new FreshAgentProvisionerTestConfigInput()
            .assignConfigId("freshAgentProvisioner")
            .addExtraConfig("provisionRoles", "true")
    );

    GrouperUtil.sleep(5000);

    GrouperStartup.startup();

    // this will create tables
    FreshAgentApiCommands.retrieveAgentUsers("freshServiceDev", false);

    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_group").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_user").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_role").executeSql();

    // role 1 is the defaultAgentRoleId of the test provisioner
    insertMockRole(1L, "Default agent");
    insertMockRole(101L, "roleGroup");

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem rolesStem = new StemSave(grouperSession).assignName("test:roles").assignCreateParentStemsIfNotExist(true).save();
    Stem groupsStem = new StemSave(grouperSession).assignName("test:groups").assignCreateParentStemsIfNotExist(true).save();

    Group roleGroup = new GroupSave(grouperSession).assignName("test:roles:roleGroup").save();
    Group missingRoleGroup = new GroupSave(grouperSession).assignName("test:roles:missingRole").save();
    Group agentGroup = new GroupSave(grouperSession).assignName("test:groups:agentGroup").save();

    roleGroup.addMember(SubjectTestHelper.SUBJ0, false);
    roleGroup.addMember(SubjectTestHelper.SUBJ1, false);
    missingRoleGroup.addMember(SubjectTestHelper.SUBJ0, false);
    agentGroup.addMember(SubjectTestHelper.SUBJ0, false);
    agentGroup.addMember(SubjectTestHelper.SUBJ1, false);

    // the roles folder has group type role metadata
    GrouperProvisioningAttributeValue rolesAttributeValue = new GrouperProvisioningAttributeValue();
    rolesAttributeValue.setDirectAssignment(true);
    rolesAttributeValue.setDoProvision("freshAgentProvisioner");
    rolesAttributeValue.setTargetName("freshAgentProvisioner");
    rolesAttributeValue.setStemScopeString("sub");
    Map<String, Object> metadataNameValues = new HashMap<String, Object>();
    metadataNameValues.put(FreshAgentSyncObjectMetadata.METADATA_GROUP_TYPE, FreshAgentRole.GROUP_TYPE_ROLE);
    rolesAttributeValue.setMetadataNameValues(metadataNameValues);
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(rolesAttributeValue, rolesStem);

    // the groups folder has no metadata so it is agent groups
    GrouperProvisioningAttributeValue groupsAttributeValue = new GrouperProvisioningAttributeValue();
    groupsAttributeValue.setDirectAssignment(true);
    groupsAttributeValue.setDoProvision("freshAgentProvisioner");
    groupsAttributeValue.setTargetName("freshAgentProvisioner");
    groupsAttributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(groupsAttributeValue, groupsStem);

    //
    // first provision: the missing role is an error, everything else is provisioned
    //
    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision("freshAgentProvisioner", true);

    assertTrue(grouperProvisioningOutput.getRecordsWithErrors() > 0);
    assertEquals("ERROR", grouperProvisioningOutput.getHib3GrouperLoaderLog().getStatus());

    // roles are never created, only the agent group was created
    assertEquals(new Integer(2), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_role").select(int.class));
    assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_group").select(int.class));
    assertEquals(new Integer(2), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_membership").select(int.class));

    // the role members have the role in their roles array, and keep the default role
    List<FreshAgentUser> roleMembers = FreshAgentApiCommands.retrieveMembershipsByRole("freshServiceDev", 101L, null);
    assertEquals(2, roleMembers.size());
    for (FreshAgentUser roleMember : roleMembers) {
      assertTrue(roleMember.hasRoleId(1L));
    }

    //
    // remove a role member, the agent loses the role and keeps the default role
    //
    roleGroup.deleteMember(SubjectTestHelper.SUBJ1);

    fullProvision("freshAgentProvisioner", true);

    assertEquals(1, FreshAgentApiCommands.retrieveMembershipsByRole("freshServiceDev", 101L, null).size());
    assertEquals(2, FreshAgentApiCommands.retrieveMembershipsByRole("freshServiceDev", 1L, null).size());
    assertEquals(new Integer(2), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_membership").select(int.class));

    //
    // create the missing role in Freshservice, now it links and there are no errors
    //
    insertMockRole(102L, "missingRole");

    grouperProvisioningOutput = fullProvision();

    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    assertEquals(1, FreshAgentApiCommands.retrieveMembershipsByRole("freshServiceDev", 102L, null).size());
    assertEquals(new Integer(3), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_role").select(int.class));
    assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_freshagent_group").select(int.class));
  }

  /**
   * roles are assigned in the workspace in the metadata of the group or folder, and an agent only has the role if it
   * is in that workspace.  The default role of a new agent, and the default role which replaces the last role, are
   * in the defaultAgentRoleWorkspaceId workspace
   */
  public void testFullSyncRolesWorkspace() {

    if (!tomcatRunTests()) {
      return;
    }

    Group roleGroup = setupRolesWorkspaceProvisioner("4", 3);

    //
    // the default role of the new agents, and the added role, have the right workspaces
    //
    fullProvision();

    assertEquals("101:3, 1:4", retrieveRolesAndWorkspaces("test.subject.0"));
    assertEquals("101:3, 1:4", retrieveRolesAndWorkspaces("test.subject.1"));
    // the agents are added to the workspaces of the roles, else Freshservice gives an error
    assertEquals("3, 4", retrieveAgentWorkspaces("test.subject.0"));

    //
    // the first agent has the role in another workspace, so it is added in workspace 3, and the other one is kept.
    // the second agent only has the role, and is removed from the group, so it is replaced with the default role
    //
    assignMockRoles("test.subject.0", "[{\"role_id\":1,\"assignment_scope\":\"entire_helpdesk\",\"workspace_id\":4},"
        + "{\"role_id\":101,\"assignment_scope\":\"entire_helpdesk\",\"workspace_id\":1}]");
    assignMockRoles("test.subject.1", "[{\"role_id\":101,\"assignment_scope\":\"entire_helpdesk\",\"workspace_id\":3}]");
    // the agents are not in the workspaces of the roles to be added, and are in another workspace which is kept
    assignMockWorkspaces("test.subject.0", 4L, 5L);
    assignMockWorkspaces("test.subject.1", 3L, 5L);
    roleGroup.deleteMember(SubjectTestHelper.SUBJ1);

    fullProvision();

    assertEquals("101:1, 101:3, 1:4", retrieveRolesAndWorkspaces("test.subject.0"));
    assertEquals("1:4", retrieveRolesAndWorkspaces("test.subject.1"));
    assertEquals("3, 4, 5", retrieveAgentWorkspaces("test.subject.0"));
    assertEquals("3, 4, 5", retrieveAgentWorkspaces("test.subject.1"));

    //
    // only the role in workspace 3 is removed
    //
    roleGroup.deleteMember(SubjectTestHelper.SUBJ0);

    fullProvision();

    assertEquals("101:1, 1:4", retrieveRolesAndWorkspaces("test.subject.0"));
    assertEquals("1:4", retrieveRolesAndWorkspaces("test.subject.1"));

    //
    // incremental also uses the workspace of the group
    //
    incrementalProvision();

    roleGroup.addMember(SubjectTestHelper.SUBJ0, false);

    incrementalProvision();

    assertEquals("101:1, 101:3, 1:4", retrieveRolesAndWorkspaces("test.subject.0"));

    roleGroup.deleteMember(SubjectTestHelper.SUBJ0);

    incrementalProvision();

    assertEquals("101:1, 1:4", retrieveRolesAndWorkspaces("test.subject.0"));
  }

  /**
   * if the Grouper group is deleted, the workspace is known from the sync data, so only the role in that workspace is removed
   */
  public void testFullSyncRolesWorkspaceGroupDeleted() {
    fullSyncRolesWorkspaceGroupDeletedHelper(true);
  }

  /**
   * same as testFullSyncRolesWorkspaceGroupDeleted if the provisioner does not delete groups
   */
  public void testFullSyncRolesWorkspaceGroupDeletedNoDeleteGroups() {
    fullSyncRolesWorkspaceGroupDeletedHelper(false);
  }

  /**
   * @param deleteGroups if the provisioner deletes groups
   */
  private void fullSyncRolesWorkspaceGroupDeletedHelper(boolean deleteGroups) {

    if (!tomcatRunTests()) {
      return;
    }

    Group roleGroup = setupRolesWorkspaceProvisioner("4", 3);
    if (!deleteGroups) {
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.freshAgentProvisioner.deleteGroups").value("false").store();
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.freshAgentProvisioner.deleteGroupsIfGrouperDeleted").delete();
    }

    fullProvision();

    assignMockRoles("test.subject.0", "[{\"role_id\":1,\"assignment_scope\":\"entire_helpdesk\",\"workspace_id\":4},"
        + "{\"role_id\":101,\"assignment_scope\":\"entire_helpdesk\",\"workspace_id\":1},"
        + "{\"role_id\":101,\"assignment_scope\":\"entire_helpdesk\",\"workspace_id\":3}]");

    roleGroup.delete();

    fullProvision();

    assertEquals("101:1, 1:4", retrieveRolesAndWorkspaces("test.subject.0"));
    assertEquals("1:4", retrieveRolesAndWorkspaces("test.subject.1"));
  }

  /**
   * if there is no workspace metadata, and defaultAgentRoleWorkspaceId is not configured, then roles are assigned in the
   * primary workspace.  An agent who already has the role in any workspace is left as is
   */
  public void testFullSyncRolesPrimaryWorkspace() {

    if (!tomcatRunTests()) {
      return;
    }

    Group roleGroup = setupRolesWorkspaceProvisioner(null, null);

    fullProvision();

    assertEquals("101:2, 1:2", retrieveRolesAndWorkspaces("test.subject.0"));
    assertEquals("101:2, 1:2", retrieveRolesAndWorkspaces("test.subject.1"));
    assertEquals("2", retrieveAgentWorkspaces("test.subject.0"));

    // the first agent has the role in another workspace.  the last role of the second agent is removed
    assignMockRoles("test.subject.0", "[{\"role_id\":1,\"assignment_scope\":\"entire_helpdesk\",\"workspace_id\":2},"
        + "{\"role_id\":101,\"assignment_scope\":\"entire_helpdesk\",\"workspace_id\":1}]");
    assignMockRoles("test.subject.1", "[{\"role_id\":101,\"assignment_scope\":\"entire_helpdesk\",\"workspace_id\":2}]");
    roleGroup.deleteMember(SubjectTestHelper.SUBJ1);

    fullProvision();

    assertEquals("101:1, 1:2", retrieveRolesAndWorkspaces("test.subject.0"));
    assertEquals("1:2", retrieveRolesAndWorkspaces("test.subject.1"));

    roleGroup.deleteMember(SubjectTestHelper.SUBJ0);

    fullProvision();

    assertEquals("1:2", retrieveRolesAndWorkspaces("test.subject.0"));
  }

  /**
   * the primary workspace, or null if there is not one
   */
  public void testRetrievePrimaryWorkspaceId() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    assertEquals(new Long(2L), FreshAgentApiCommands.retrievePrimaryWorkspaceId("freshServiceDev"));

    assertNull(FreshAgentApiCommands.primaryWorkspaceIdFromJson(null));
    assertNull(FreshAgentApiCommands.primaryWorkspaceIdFromJson(GrouperUtil.jsonJacksonNode("{}")));
    assertNull(FreshAgentApiCommands.primaryWorkspaceIdFromJson(GrouperUtil.jsonJacksonNode("{\"workspaces\":[]}")));
    assertNull(FreshAgentApiCommands.primaryWorkspaceIdFromJson(GrouperUtil.jsonJacksonNode("{\"workspaces\":[{\"id\":3,\"primary\":false}]}")));
  }

  /**
   * configure the provisioner with an agent group, and a role group, which both have two members.  The agent group
   * keeps the agents active when they are not in the role group
   * @param defaultAgentRoleWorkspaceId provisioner setting or null
   * @param metadataWorkspaceId metadata on the folder of the role group, or null
   * @return the role group
   */
  private Group setupRolesWorkspaceProvisioner(String defaultAgentRoleWorkspaceId, Integer metadataWorkspaceId) {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    FreshAgentProvisionerTestUtils.configureFreshAgentProvisioner(
        new FreshAgentProvisionerTestConfigInput()
            .assignConfigId("freshAgentProvisioner")
            .addExtraConfig("provisionRoles", "true")
            .addExtraConfig("defaultAgentRoleWorkspaceId", defaultAgentRoleWorkspaceId)
    );

    GrouperUtil.sleep(5000);

    GrouperStartup.startup();

    // role 1 is the defaultAgentRoleId of the test provisioner
    insertMockRole(1L, "Default agent");
    insertMockRole(101L, "roleGroup");

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem rolesStem = new StemSave(grouperSession).assignName("test:roles").assignCreateParentStemsIfNotExist(true).save();
    Stem groupsStem = new StemSave(grouperSession).assignName("test:groups").assignCreateParentStemsIfNotExist(true).save();

    Group roleGroup = new GroupSave(grouperSession).assignName("test:roles:roleGroup").save();
    Group agentGroup = new GroupSave(grouperSession).assignName("test:groups:agentGroup").save();

    roleGroup.addMember(SubjectTestHelper.SUBJ0, false);
    roleGroup.addMember(SubjectTestHelper.SUBJ1, false);
    agentGroup.addMember(SubjectTestHelper.SUBJ0, false);
    agentGroup.addMember(SubjectTestHelper.SUBJ1, false);

    GrouperProvisioningAttributeValue rolesAttributeValue = new GrouperProvisioningAttributeValue();
    rolesAttributeValue.setDirectAssignment(true);
    rolesAttributeValue.setDoProvision("freshAgentProvisioner");
    rolesAttributeValue.setTargetName("freshAgentProvisioner");
    rolesAttributeValue.setStemScopeString("sub");
    Map<String, Object> metadataNameValues = new HashMap<String, Object>();
    metadataNameValues.put(FreshAgentSyncObjectMetadata.METADATA_GROUP_TYPE, FreshAgentRole.GROUP_TYPE_ROLE);
    if (metadataWorkspaceId != null) {
      metadataNameValues.put(FreshAgentSyncObjectMetadata.METADATA_WORKSPACE_ID, metadataWorkspaceId);
    }
    rolesAttributeValue.setMetadataNameValues(metadataNameValues);
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(rolesAttributeValue, rolesStem);

    GrouperProvisioningAttributeValue groupsAttributeValue = new GrouperProvisioningAttributeValue();
    groupsAttributeValue.setDirectAssignment(true);
    groupsAttributeValue.setDoProvision("freshAgentProvisioner");
    groupsAttributeValue.setTargetName("freshAgentProvisioner");
    groupsAttributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(groupsAttributeValue, groupsStem);

    return roleGroup;
  }

  /**
   * if a workspace is not passed to the API commands, then it is not sent, and Freshservice uses workspace 1.
   * The workspaces of the other roles are kept
   */
  public void testAddRemoveAgentRoleWorkspaceNotSent() {

    FreshAgentProvisionerTestUtils.setupFreshAgentExternalSystem();

    insertMockRole(1L, "Default agent");
    insertMockRole(101L, "Help desk");

    FreshAgentUser userToCreate = new FreshAgentUser();
    userToCreate.setFirstName("John");
    userToCreate.setLastName("Smith");
    userToCreate.setEmail("jsmith@test.edu");
    userToCreate.setRolesJson("[{\"role_id\":1,\"assignment_scope\":\"entire_helpdesk\",\"workspace_id\":2}]");
    Long userId = FreshAgentApiCommands.createAgentUser("freshServiceDev", userToCreate, true).getId();

    FreshAgentApiCommands.addAgentRole("freshServiceDev", userId, 101L, "entire_helpdesk");
    assertEquals("101:1, 1:2", retrieveRolesAndWorkspaces("jsmith"));

    FreshAgentApiCommands.removeAgentRole("freshServiceDev", userId, 101L, 1L, "entire_helpdesk");
    assertEquals("1:2", retrieveRolesAndWorkspaces("jsmith"));
  }

  /**
   * @param emailPrefix
   * @return the roles of the agent as sorted roleId:workspaceId, e.g. 101:2, 1:2
   */
  private static String retrieveRolesAndWorkspaces(String emailPrefix) {
    String rolesJson = new GcDbAccess().connectionName("grouper").sql("select roles_json from mock_freshagent_user where email like ?")
        .addBindVar(emailPrefix + "@%").select(String.class);
    JsonNode rolesNode = GrouperUtil.jsonJacksonNode(rolesJson);
    Set<String> results = new TreeSet<String>();
    for (int i = 0; i < rolesNode.size(); i++) {
      results.add(GrouperUtil.jsonJacksonGetLong(rolesNode.get(i), "role_id") + ":" + GrouperUtil.jsonJacksonGetLong(rolesNode.get(i), "workspace_id"));
    }
    return GrouperUtil.join(results.iterator(), ", ");
  }

  /**
   * @param emailPrefix
   * @return the sorted workspaces that the agent is in, e.g. 2, 3
   */
  private static String retrieveAgentWorkspaces(String emailPrefix) {
    List<Long> workspaceIds = new GcDbAccess().connectionName("grouper").sql("select ws.workspace_id from mock_freshagent_user_ws ws, mock_freshagent_user u "
        + "where ws.user_id = u.id and u.email like ? order by ws.workspace_id").addBindVar(emailPrefix + "@%").selectList(Long.class);
    return GrouperUtil.join(workspaceIds.iterator(), ", ");
  }

  /**
   * @param emailPrefix
   * @param workspaceIds the workspaces that the agent is in
   */
  private static void assignMockWorkspaces(String emailPrefix, Long... workspaceIds) {
    Long userId = new GcDbAccess().connectionName("grouper").sql("select id from mock_freshagent_user where email like ?")
        .addBindVar(emailPrefix + "@%").select(Long.class);
    new GcDbAccess().connectionName("grouper").sql("delete from mock_freshagent_user_ws where user_id = ?").addBindVar(userId).executeSql();
    List<List<Object>> batchBindVars = new ArrayList<List<Object>>();
    for (Long workspaceId : workspaceIds) {
      batchBindVars.add(GrouperUtil.toList((Object) userId, workspaceId));
    }
    new GcDbAccess().connectionName("grouper").sql("insert into mock_freshagent_user_ws (user_id, workspace_id) values (?, ?)")
        .batchBindVars(batchBindVars).executeBatchSql();
  }

  /**
   * @param emailPrefix
   * @param rolesJson
   */
  private static void assignMockRoles(String emailPrefix, String rolesJson) {
    assertEquals(1, new GcDbAccess().connectionName("grouper").sql("update mock_freshagent_user set roles_json = ? where email like ?")
        .addBindVar(rolesJson).addBindVar(emailPrefix + "@%").executeSql());
  }

  /**
   * GRP-7710: the sync-back mirror reflects the target, not Grouper's managed view. An inactive agent
   * that the DAO declines to manage is still captured into grouper_prov_user, tagged active=false,
   * and unlinked from any Grouper member. Reconcile is unchanged: the daemon still does not see it,
   * so it leaves it alone (not reactivated) in the target.
   */
  public void testFreshAgentSyncBackCapturesInactiveAgentTagged() {

    if (!tomcatRunTests()) {
      return;
    }

    String configId = "freshAgentProvisioner";
    setupFreshAgentSyncBack(configId, null);

    GrouperSession grouperSession = GrouperSession.startRootSession();

    new GcDbAccess().connectionName("grouper")
        .sql("insert into mock_freshagent_user (id, email, first_name, last_name, active) "
            + "values (8890001, 'former.agent@example.edu', 'Former', 'Agent', 'F')")
        .executeSql();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals(0, fullProvision().getRecordsWithErrors());

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    long syncInternalId = gcGrouperSync.getInternalId();

    assertEquals("inactive agent captured into the mirror, unlinked", 1, new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from grouper_prov_user "
            + "where grouper_sync_internal_id = ? and target_user_id = ? and member_internal_id is null")
        .addBindVar(syncInternalId).addBindVar("8890001").select(int.class).intValue());
    assertEquals("inactive agent tagged active=false", Long.valueOf(0L), new GcDbAccess().connectionName("grouper")
        .sql("select value_integer from grouper_prov_user_attr_v "
            + "where grouper_sync_id in (select id from grouper_sync where provisioner_name = ?) "
            + "and target_user_id = ? and attribute_name = ?")
        .addBindVar(configId).addBindVar("8890001").addBindVar(FreshAgentProvisioningTargetNativeSync.ATTR_ACTIVE)
        .select(Long.class));

    // reconcile unchanged: the inactive agent was not reactivated in the target
    assertEquals("inactive agent still inactive in the target", "F", new GcDbAccess().connectionName("grouper")
        .sql("select active from mock_freshagent_user where id = 8890001").select(String.class));
  }

}
