package edu.internet2.middleware.grouper.app.freshServiceAgent;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.Map;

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

}
