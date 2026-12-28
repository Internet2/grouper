package edu.internet2.middleware.grouper.app.emma;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.StemSave;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioner;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningAttributeValue;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningBaseTest;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningOutput;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningService;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningObjectChangeAction;
import edu.internet2.middleware.grouper.cfg.dbConfig.GrouperDbConfig;
import edu.internet2.middleware.grouper.helper.SubjectTestHelper;
import edu.internet2.middleware.grouper.misc.GrouperStartup;
import edu.internet2.middleware.grouper.misc.SaveMode;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.config.ConfigPropertiesCascadeBase;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import junit.textui.TestRunner;

/**
 * Tests for the Emma (e2ma) provisioner.  The first section exercises EmmaApiCommands directly
 * against the mock (which runs in the junit tomcat, see EmmaMockServiceHandler), the second section
 * runs full and incremental provisioning end to end.
 */
public class EmmaProvisionerTest extends GrouperProvisioningBaseTest {

  /**
   * run one test
   * @param args
   */
  public static void main(String[] args) {

    EmmaMockServiceHandler.ensureEmmaMockTables();
    TestRunner.run(new EmmaProvisionerTest("testRetrieveGroups"));

    System.exit(0);
  }

  @Override
  public String defaultConfigId() {
    return "emmaProvisioner";
  }

  /** external system config id used by the tests */
  private static final String CONFIG_ID = "emmaDev";

  /**
   * @param name
   */
  public EmmaProvisionerTest(String name) {
    super(name);
  }

  @Override
  protected void setUp() {
    super.setUp();

    EmmaMockServiceHandler.ensureEmmaMockTables();
    clearMockTables();
  }

  @Override
  protected void tearDown() {
    // dont leave a fast retry configured for other tests
    EmmaApiCommands.throttleSleepMillisForTesting = null;
    super.tearDown();
  }

  // ============================================================================
  // helpers
  // ============================================================================

  /**
   * delete everything from the mock tables
   */
  private static void clearMockTables() {
    new GcDbAccess().connectionName("grouper").sql("delete from mock_emma_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_emma_group").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_emma_user").executeSql();
  }

  /**
   * @return number of groups in the mock
   */
  private static int countGroups() {
    return new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_emma_group").select(int.class);
  }

  /**
   * @return number of members in the mock which are not archived
   */
  private static int countActiveUsers() {
    return new GcDbAccess().connectionName("grouper")
        .sql("select count(1) from mock_emma_user where deleted is null or deleted = 'F'").select(int.class);
  }

  /**
   * @return number of members in the mock including archived ones
   */
  private static int countAllUsers() {
    return new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_emma_user").select(int.class);
  }

  /**
   * @return number of group memberships in the mock
   */
  private static int countMemberships() {
    return new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_emma_membership").select(int.class);
  }

  /**
   * insert a group directly in the mock table
   * @param id
   * @param name
   */
  private static void insertMockGroup(long id, String name) {
    new GcDbAccess().connectionName("grouper").sql("insert into mock_emma_group (id, name) values (?, ?)")
        .addBindVar(id).addBindVar(name).executeSql();
  }

  /**
   * insert a member directly in the mock table
   * @param id
   * @param email
   * @param firstName
   * @param lastName
   * @param memberStatusId
   */
  private static void insertMockUser(long id, String email, String firstName, String lastName, String memberStatusId) {
    new GcDbAccess().connectionName("grouper")
        .sql("insert into mock_emma_user (id, email, first_name, last_name, member_status_id, deleted) values (?, ?, ?, ?, ?, 'F')")
        .addBindVar(id).addBindVar(email).addBindVar(firstName).addBindVar(lastName).addBindVar(memberStatusId).executeSql();
  }

  /**
   * create a member through the API
   * @param email
   * @param firstName
   * @param lastName
   * @return the member with id
   */
  private static EmmaUser createUser(String email, String firstName, String lastName) {
    EmmaUser emmaUser = new EmmaUser();
    emmaUser.setEmail(email);
    emmaUser.setFirstName(firstName);
    emmaUser.setLastName(lastName);
    EmmaUser created = EmmaApiCommands.createEmmaUser(CONFIG_ID, emmaUser);
    assertNotNull(created);
    assertNotNull(created.getId());
    return created;
  }

  /**
   * create a group through the API
   * @param name
   * @return the group with id
   */
  private static EmmaGroup createGroup(String name) {
    EmmaGroup emmaGroup = new EmmaGroup();
    emmaGroup.setName(name);
    EmmaGroup created = EmmaApiCommands.createEmmaGroup(CONFIG_ID, emmaGroup);
    assertNotNull(created);
    assertTrue(created.getId() > 0);
    return created;
  }

  /**
   * full or incremental provision
   * @param isFull
   */
  private void provision(boolean isFull) {
    if (isFull) {
      fullProvision();
    } else {
      incrementalProvision();
    }
  }

  /**
   * configure the provisioner, start grouper, create test:testGroup and mark the test folder as provisionable.
   * @param configInput
   * @param isFull if incremental, a full and incremental run first to initialize the provisioner
   * @param subjectsToAdd
   * @return the test group
   */
  private Group setupProvisioning(EmmaProvisionerTestConfigInput configInput, boolean isFull, boolean initializeIncremental,
      edu.internet2.middleware.subject.Subject... subjectsToAdd) {

    EmmaProvisionerTestUtils.setupEmmaExternalSystem();
    EmmaProvisionerTestUtils.configureEmmaProvisioner(configInput);

    GrouperUtil.sleep(5000);

    GrouperStartup.startup();

    // this will create tables in the mock
    EmmaApiCommands.retrieveEmmaUsers(CONFIG_ID);

    clearMockTables();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();

    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();

    for (edu.internet2.middleware.subject.Subject subject : GrouperUtil.nonNull(subjectsToAdd, edu.internet2.middleware.subject.Subject.class)) {
      testGroup.addMember(subject, false);
    }

    // if incremental, initialize provisioner state before attaching provisioning attribute
    if (!isFull && initializeIncremental) {
      fullProvision();
      incrementalProvision();
    }

    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configInput.getConfigId());
    attributeValue.setTargetName(configInput.getConfigId());
    attributeValue.setStemScopeString("sub");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    return testGroup;
  }

  // ============================================================================
  // Group API tests
  // ============================================================================

  public void testRetrieveGroups() {

    EmmaProvisionerTestUtils.setupEmmaExternalSystem();

    insertMockGroup(1001, "IT Support");
    insertMockGroup(1002, "HR Team");
    insertMockGroup(1003, "Engineering");

    List<EmmaGroup> groups = EmmaApiCommands.retrieveEmmaGroups(CONFIG_ID);

    assertEquals(3, groups.size());

    Map<Long, EmmaGroup> groupById = new HashMap<Long, EmmaGroup>();
    for (EmmaGroup group : groups) {
      groupById.put(group.getId(), group);
    }

    assertEquals("IT Support", groupById.get(1001L).getName());
    assertEquals("HR Team", groupById.get(1002L).getName());
    assertEquals("Engineering", groupById.get(1003L).getName());
  }

  /**
   * groups and members are paged with start/end, make sure all pages are retrieved
   */
  public void testRetrievePaging() {

    EmmaProvisionerTestUtils.setupEmmaExternalSystem();

    // small page size so 5 objects take 3 pages
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("grouper.wsBearerToken." + CONFIG_ID + ".pageSize").value("2").store();
    ConfigPropertiesCascadeBase.clearCache();

    try {
      for (int i = 0; i < 5; i++) {
        insertMockGroup(1001 + i, "group" + i);
        insertMockUser(2001 + i, "user" + i + "@test.edu", "First" + i, "Last" + i, "a");
        new GcDbAccess().connectionName("grouper").sql("insert into mock_emma_membership (id, group_id, user_id) values (?, ?, ?)")
            .addBindVar(3001L + i).addBindVar(1001L).addBindVar(2001L + i).executeSql();
      }

      assertEquals(5, EmmaApiCommands.retrieveEmmaGroups(CONFIG_ID).size());
      assertEquals(5, EmmaApiCommands.retrieveEmmaUsers(CONFIG_ID).size());
      assertEquals(5, EmmaApiCommands.retrieveEmmaGroupMembers(CONFIG_ID, 1001L).size());

      // exactly one page boundary
      new GcDbAccess().connectionName("grouper").sql("delete from mock_emma_membership where id = 3005").executeSql();
      assertEquals(4, EmmaApiCommands.retrieveEmmaGroupMembers(CONFIG_ID, 1001L).size());
    } finally {
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("grouper.wsBearerToken." + CONFIG_ID + ".pageSize").delete();
      ConfigPropertiesCascadeBase.clearCache();
    }
  }

  /**
   * Emma signals rate limiting with a 403, make sure the call is retried
   */
  public void testRateLimit403Retry() {

    EmmaProvisionerTestUtils.setupEmmaExternalSystem();

    insertMockGroup(1001, "IT Support");

    // retry quickly in the test
    EmmaApiCommands.throttleSleepMillisForTesting = 500L;

    // the mock returns 403 once for each new token
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperTest.exampleEmma.mock.throttleToken")
        .value("throttle_" + System.currentTimeMillis()).store();
    ConfigPropertiesCascadeBase.clearCache();

    try {
      List<EmmaGroup> groups = EmmaApiCommands.retrieveEmmaGroups(CONFIG_ID);
      assertEquals(1, groups.size());
      assertEquals("IT Support", groups.get(0).getName());
    } finally {
      new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperTest.exampleEmma.mock.throttleToken").delete();
      ConfigPropertiesCascadeBase.clearCache();
    }
  }

  public void testRetrieveGroup() {

    EmmaProvisionerTestUtils.setupEmmaExternalSystem();

    insertMockGroup(1001, "IT Support");

    EmmaGroup group = EmmaApiCommands.retrieveEmmaGroup(CONFIG_ID, 1001L);

    assertNotNull(group);
    assertEquals(1001L, (long)group.getId());
    assertEquals("IT Support", group.getName());

    // not found is null (404)
    assertNull(EmmaApiCommands.retrieveEmmaGroup(CONFIG_ID, 9999L));
  }

  public void testCreateGroup() {

    EmmaProvisionerTestUtils.setupEmmaExternalSystem();

    EmmaGroup createdGroup = createGroup("Branch Managers");
    assertEquals("Branch Managers", createdGroup.getName());

    EmmaGroup retrievedGroup = EmmaApiCommands.retrieveEmmaGroup(CONFIG_ID, createdGroup.getId());

    assertNotNull(retrievedGroup);
    assertEquals(createdGroup.getId(), retrievedGroup.getId());
    assertEquals("Branch Managers", retrievedGroup.getName());
  }

  public void testUpdateGroup() {

    EmmaProvisionerTestUtils.setupEmmaExternalSystem();

    EmmaGroup createdGroup = createGroup("Original Name");

    EmmaGroup groupToUpdate = new EmmaGroup();
    groupToUpdate.setId(createdGroup.getId());
    groupToUpdate.setName("Human Resources");

    Map<String, ProvisioningObjectChangeAction> fieldsToUpdate = new HashMap<String, ProvisioningObjectChangeAction>();
    fieldsToUpdate.put("name", ProvisioningObjectChangeAction.update);

    EmmaApiCommands.updateEmmaGroup(CONFIG_ID, groupToUpdate, fieldsToUpdate);

    EmmaGroup retrievedGroup = EmmaApiCommands.retrieveEmmaGroup(CONFIG_ID, createdGroup.getId());
    assertNotNull(retrievedGroup);
    assertEquals("Human Resources", retrievedGroup.getName());

    // no id is an error
    EmmaGroup badGroup = new EmmaGroup();
    badGroup.setName("No Id");
    try {
      EmmaApiCommands.updateEmmaGroup(CONFIG_ID, badGroup, fieldsToUpdate);
      fail("Should have thrown exception for group with unset id");
    } catch (RuntimeException e) {
      assertTrue(e.getMessage(), GrouperUtil.getFullStackTrace(e).contains("null or 0"));
    }

    // group not in target is an error
    EmmaGroup missingGroup = new EmmaGroup();
    missingGroup.setId(9999L);
    missingGroup.setName("Missing");
    try {
      EmmaApiCommands.updateEmmaGroup(CONFIG_ID, missingGroup, fieldsToUpdate);
      fail("Should have thrown exception for group not in target");
    } catch (RuntimeException e) {
      assertTrue(e.getMessage(), GrouperUtil.getFullStackTrace(e).contains("does not exist"));
    }
  }

  public void testDeleteGroup() {

    EmmaProvisionerTestUtils.setupEmmaExternalSystem();

    EmmaGroup createdGroup = createGroup("Temp Group");

    assertNotNull(EmmaApiCommands.retrieveEmmaGroup(CONFIG_ID, createdGroup.getId()));

    EmmaApiCommands.deleteEmmaGroup(CONFIG_ID, createdGroup.getId());

    assertNull(EmmaApiCommands.retrieveEmmaGroup(CONFIG_ID, createdGroup.getId()));

    // delete again is ok (404 allowed)
    EmmaApiCommands.deleteEmmaGroup(CONFIG_ID, createdGroup.getId());
  }

  // ============================================================================
  // Member API tests
  // ============================================================================

  public void testRetrieveUsers() {

    EmmaProvisionerTestUtils.setupEmmaExternalSystem();

    insertMockUser(2001, "jsmith@test.edu", "John", "Smith", "a");
    insertMockUser(2002, "jdoe@test.edu", "Jane", "Doe", "a");
    insertMockUser(2003, "bwilson@test.edu", "Bob", "Wilson", "o");

    List<EmmaUser> users = EmmaApiCommands.retrieveEmmaUsers(CONFIG_ID);

    assertEquals(3, users.size());

    Map<Long, EmmaUser> userById = new HashMap<Long, EmmaUser>();
    for (EmmaUser user : users) {
      userById.put(user.getId(), user);
    }

    EmmaUser user2001 = userById.get(2001L);
    assertEquals("jsmith@test.edu", user2001.getEmail());
    assertEquals("John", user2001.getFirstName());
    assertEquals("Smith", user2001.getLastName());
    assertEquals("a", user2001.getMemberStatusId());

    assertEquals("jdoe@test.edu", userById.get(2002L).getEmail());
    assertEquals("o", userById.get(2003L).getMemberStatusId());

    // archived members are not returned
    new GcDbAccess().connectionName("grouper").sql("update mock_emma_user set deleted = 'T' where id = 2003").executeSql();
    assertEquals(2, EmmaApiCommands.retrieveEmmaUsers(CONFIG_ID).size());
  }

  public void testRetrieveUserById() {

    EmmaProvisionerTestUtils.setupEmmaExternalSystem();

    insertMockUser(2001, "jsmith@test.edu", "John", "Smith", "a");

    EmmaUser user = EmmaApiCommands.retrieveEmmaUserById(CONFIG_ID, 2001L);

    assertNotNull(user);
    assertEquals(2001L, (long)user.getId());
    assertEquals("jsmith@test.edu", user.getEmail());
    assertEquals("John", user.getFirstName());
    assertEquals("Smith", user.getLastName());

    assertNull(EmmaApiCommands.retrieveEmmaUserById(CONFIG_ID, 9999L));
  }

  public void testRetrieveUserByEmail() {

    EmmaProvisionerTestUtils.setupEmmaExternalSystem();

    insertMockUser(2001, "jsmith@test.edu", "John", "Smith", "a");
    insertMockUser(2002, "jdoe@test.edu", "Jane", "Doe", "a");

    EmmaUser user = EmmaApiCommands.retrieveEmmaUserByEmail(CONFIG_ID, "jsmith@test.edu");

    assertNotNull(user);
    assertEquals(2001L, (long)user.getId());
    assertEquals("John", user.getFirstName());

    assertNull(EmmaApiCommands.retrieveEmmaUserByEmail(CONFIG_ID, "nobody@test.edu"));
    assertNull(EmmaApiCommands.retrieveEmmaUserByEmail(CONFIG_ID, ""));
  }

  public void testRetrieveUserByAttribute() {

    EmmaProvisionerTestUtils.setupEmmaExternalSystem();

    insertMockUser(2001, "jsmith@test.edu", "John", "Smith", "a");
    new GcDbAccess().connectionName("grouper").sql("update mock_emma_user set custom_fields = ? where id = 2001")
        .addBindVar("{\"penn_id\":\"12345678\"}").executeSql();

    EmmaUser byId = EmmaApiCommands.retrieveEmmaUserByAttribute(CONFIG_ID, "id", 2001L);
    assertEquals("jsmith@test.edu", byId.getEmail());

    EmmaUser byEmail = EmmaApiCommands.retrieveEmmaUserByAttribute(CONFIG_ID, "email", "jsmith@test.edu");
    assertEquals(2001L, (long)byEmail.getId());

    EmmaUser byCustomField = EmmaApiCommands.retrieveEmmaUserByAttribute(CONFIG_ID, EmmaUser.CUSTOM_FIELD_ATTRIBUTE_PREFIX + "penn_id", "12345678");
    assertNotNull(byCustomField);
    assertEquals(2001L, (long)byCustomField.getId());

    assertNull(EmmaApiCommands.retrieveEmmaUserByAttribute(CONFIG_ID, EmmaUser.CUSTOM_FIELD_ATTRIBUTE_PREFIX + "penn_id", "99999999"));

    assertNull(EmmaApiCommands.retrieveEmmaUserByAttribute(CONFIG_ID, "id", null));

    try {
      EmmaApiCommands.retrieveEmmaUserByAttribute(CONFIG_ID, "", "x");
      fail("Should have thrown for blank attribute name");
    } catch (RuntimeException e) {
      assertTrue(e.getMessage().contains("attributeName is required"));
    }

    try {
      EmmaApiCommands.retrieveEmmaUserByAttribute(CONFIG_ID, "firstName", "John");
      fail("Should have thrown for unsupported attribute name");
    } catch (RuntimeException e) {
      assertTrue(e.getMessage().contains("Unsupported attributeName"));
    }
  }

  /**
   * add on a new email creates the member and returns the id and member status
   */
  public void testCreateUser() {

    EmmaProvisionerTestUtils.setupEmmaExternalSystem();

    EmmaUser created = createUser("newmember@test.edu", "New", "Member");
    assertTrue(created.getId() > 0);
    assertEquals("a", created.getMemberStatusId());

    EmmaUser retrieved = EmmaApiCommands.retrieveEmmaUserById(CONFIG_ID, created.getId());
    assertNotNull(retrieved);
    assertEquals("newmember@test.edu", retrieved.getEmail());
    assertEquals("New", retrieved.getFirstName());
    assertEquals("Member", retrieved.getLastName());
  }

  /**
   * Emma keys member add on email, so adding an existing email updates that member
   */
  public void testCreateUserUpdatesExistingByEmail() {

    EmmaProvisionerTestUtils.setupEmmaExternalSystem();

    EmmaUser seeded = createUser("existing@test.edu", "Existing", "Member");

    EmmaUser result = createUser("existing@test.edu", "Updated", "Member");

    assertEquals(seeded.getId(), result.getId());
    assertEquals(1, countAllUsers());

    EmmaUser retrieved = EmmaApiCommands.retrieveEmmaUserById(CONFIG_ID, seeded.getId());
    assertEquals("Updated", retrieved.getFirstName());
  }

  public void testCreateUserEmailRequired() {

    EmmaProvisionerTestUtils.setupEmmaExternalSystem();

    EmmaUser emmaUser = new EmmaUser();
    emmaUser.setFirstName("No");
    emmaUser.setLastName("Email");

    try {
      EmmaApiCommands.createEmmaUser(CONFIG_ID, emmaUser);
      fail("Should have thrown for missing email");
    } catch (RuntimeException e) {
      assertTrue(e.getMessage(), GrouperUtil.getFullStackTrace(e).contains("email is required"));
    }

    assertEquals(0, EmmaApiCommands.retrieveEmmaUsers(CONFIG_ID).size());
  }

  /**
   * custom fields round trip, and odd values (decimals) do not break the read
   */
  public void testCreateUserCustomFields() {

    EmmaProvisionerTestUtils.setupEmmaExternalSystem();

    EmmaUser emmaUser = new EmmaUser();
    emmaUser.setEmail("jsmith@test.edu");
    emmaUser.setFirstName("John");
    emmaUser.setLastName("Smith");
    emmaUser.getCustomFields().put("pennkey", "jsmith");
    emmaUser.getCustomFields().put("penn_id", 12345678L);
    emmaUser.getCustomFields().put("is_staff", true);

    EmmaUser created = EmmaApiCommands.createEmmaUser(CONFIG_ID, emmaUser);

    EmmaUser retrieved = EmmaApiCommands.retrieveEmmaUserById(CONFIG_ID, created.getId());
    assertEquals("jsmith", retrieved.getCustomFields().get("pennkey"));
    assertEquals(12345678L, ((Number)retrieved.getCustomFields().get("penn_id")).longValue());
    assertEquals(Boolean.TRUE, retrieved.getCustomFields().get("is_staff"));

    // a decimal and a multi select array in the target should not break retrieving
    new GcDbAccess().connectionName("grouper").sql("update mock_emma_user set custom_fields = ? where id = ?")
        .addBindVar("{\"pennkey\":\"jsmith\",\"gpa\":3.5,\"colors\":[\"red\",\"blue\"]}").addBindVar(created.getId()).executeSql();

    retrieved = EmmaApiCommands.retrieveEmmaUserById(CONFIG_ID, created.getId());
    assertEquals("jsmith", retrieved.getCustomFields().get("pennkey"));
    assertEquals("3.5", GrouperUtil.stringValue(retrieved.getCustomFields().get("gpa")));
    assertEquals(1, EmmaApiCommands.retrieveEmmaUsers(CONFIG_ID).size());
  }

  public void testUpdateUser() {

    EmmaProvisionerTestUtils.setupEmmaExternalSystem();

    EmmaUser emmaUser = new EmmaUser();
    emmaUser.setEmail("jsmith@test.edu");
    emmaUser.setFirstName("John");
    emmaUser.setLastName("Smith");
    emmaUser.getCustomFields().put("pennkey", "jsmith");
    emmaUser.getCustomFields().put("penn_id", "12345678");

    EmmaUser createdUser = EmmaApiCommands.createEmmaUser(CONFIG_ID, emmaUser);

    // update email + firstName only
    EmmaUser userToUpdate = new EmmaUser();
    userToUpdate.setId(createdUser.getId());
    userToUpdate.setEmail("jsmith2@test.edu");
    userToUpdate.setFirstName("Johnny");

    Set<String> fieldsToUpdate = new LinkedHashSet<String>();
    fieldsToUpdate.add("email");
    fieldsToUpdate.add("firstName");

    EmmaApiCommands.updateEmmaUser(CONFIG_ID, userToUpdate, fieldsToUpdate);

    EmmaUser retrievedUser = EmmaApiCommands.retrieveEmmaUserById(CONFIG_ID, createdUser.getId());
    assertEquals("jsmith2@test.edu", retrievedUser.getEmail());
    assertEquals("Johnny", retrievedUser.getFirstName());
    // last name untouched
    assertEquals("Smith", retrievedUser.getLastName());

    // update one custom field, the other is preserved
    EmmaUser userToUpdate2 = new EmmaUser();
    userToUpdate2.setId(createdUser.getId());
    userToUpdate2.getCustomFields().put("pennkey", "jsmith2");

    Set<String> fieldsToUpdate2 = new LinkedHashSet<String>();
    fieldsToUpdate2.add(EmmaUser.CUSTOM_FIELD_ATTRIBUTE_PREFIX + "pennkey");

    EmmaApiCommands.updateEmmaUser(CONFIG_ID, userToUpdate2, fieldsToUpdate2);

    EmmaUser retrievedUser2 = EmmaApiCommands.retrieveEmmaUserById(CONFIG_ID, createdUser.getId());
    assertEquals("jsmith2", retrievedUser2.getCustomFields().get("pennkey"));
    assertEquals("12345678", retrievedUser2.getCustomFields().get("penn_id"));

    // remove a custom field
    EmmaUser userToUpdate3 = new EmmaUser();
    userToUpdate3.setId(createdUser.getId());

    Set<String> fieldsToUpdate3 = new LinkedHashSet<String>();
    fieldsToUpdate3.add(EmmaUser.CUSTOM_FIELD_ATTRIBUTE_PREFIX + "penn_id");

    EmmaApiCommands.updateEmmaUser(CONFIG_ID, userToUpdate3, fieldsToUpdate3);

    EmmaUser retrievedUser3 = EmmaApiCommands.retrieveEmmaUserById(CONFIG_ID, createdUser.getId());
    assertEquals("jsmith2", retrievedUser3.getCustomFields().get("pennkey"));
    assertNull(retrievedUser3.getCustomFields().get("penn_id"));

    // update a member not in the target is an error
    EmmaUser nonExisting = new EmmaUser();
    nonExisting.setId(9999L);
    nonExisting.setFirstName("Nobody");

    Set<String> fieldsToUpdate4 = new LinkedHashSet<String>();
    fieldsToUpdate4.add("firstName");

    try {
      EmmaApiCommands.updateEmmaUser(CONFIG_ID, nonExisting, fieldsToUpdate4);
      fail("Should have thrown exception for non-existing member");
    } catch (RuntimeException e) {
      assertTrue(e.getMessage(), GrouperUtil.getFullStackTrace(e).contains("does not exist"));
    }
  }

  /**
   * DELETE /members/{id} archives, the member is no longer returned but is still in the account
   */
  public void testArchiveUser() {

    EmmaProvisionerTestUtils.setupEmmaExternalSystem();

    EmmaUser createdUser = createUser("jsmith@test.edu", "John", "Smith");

    EmmaApiCommands.archiveEmmaUser(CONFIG_ID, createdUser.getId());

    assertNull(EmmaApiCommands.retrieveEmmaUserById(CONFIG_ID, createdUser.getId()));
    assertEquals(0, countActiveUsers());
    assertEquals(1, countAllUsers());

    // archive again is ok
    EmmaApiCommands.archiveEmmaUser(CONFIG_ID, createdUser.getId());

    // adding the email again restores the same member
    EmmaUser readded = createUser("jsmith@test.edu", "John", "Smith");
    assertEquals(createdUser.getId(), readded.getId());
    assertEquals(1, countActiveUsers());
  }

  /**
   * opt out keeps the member but sets status o
   */
  public void testOptOutUser() {

    EmmaProvisionerTestUtils.setupEmmaExternalSystem();

    EmmaUser createdUser = createUser("jsmith@test.edu", "John", "Smith");

    EmmaApiCommands.optOutEmmaUser(CONFIG_ID, createdUser.getId());

    EmmaUser retrieved = EmmaApiCommands.retrieveEmmaUserById(CONFIG_ID, createdUser.getId());
    assertNotNull(retrieved);
    assertEquals("o", retrieved.getMemberStatusId());
  }

  /**
   * purge permanently removes members
   */
  public void testPurgeUsers() {

    EmmaProvisionerTestUtils.setupEmmaExternalSystem();

    EmmaUser user1 = createUser("jsmith@test.edu", "John", "Smith");
    EmmaUser user2 = createUser("jdoe@test.edu", "Jane", "Doe");
    createUser("bwilson@test.edu", "Bob", "Wilson");

    EmmaApiCommands.purgeEmmaUsers(CONFIG_ID, GrouperUtil.toList(user1.getId(), user2.getId()));

    assertEquals(1, countAllUsers());
    assertNull(EmmaApiCommands.retrieveEmmaUserById(CONFIG_ID, user1.getId()));
  }

  // ============================================================================
  // Membership API tests
  // ============================================================================

  /**
   * memberships are added and removed in batches, one call per group
   */
  public void testGroupMembershipsBatch() {

    EmmaProvisionerTestUtils.setupEmmaExternalSystem();

    EmmaGroup createdGroup = createGroup("IT Support");

    List<Long> memberIds = new ArrayList<Long>();
    for (int i = 0; i < 3; i++) {
      memberIds.add(createUser("user" + i + "@test.edu", "First" + i, "Last" + i).getId());
    }

    assertEquals(0, EmmaApiCommands.retrieveEmmaGroupMembers(CONFIG_ID, createdGroup.getId()).size());

    EmmaApiCommands.addEmmaGroupMemberships(CONFIG_ID, createdGroup.getId(), memberIds);

    assertEquals(3, countMemberships());

    // adding again does not duplicate
    EmmaApiCommands.addEmmaGroupMemberships(CONFIG_ID, createdGroup.getId(), memberIds);
    assertEquals(3, countMemberships());

    List<EmmaUser> members = EmmaApiCommands.retrieveEmmaGroupMembers(CONFIG_ID, createdGroup.getId());
    assertEquals(3, members.size());

    // remove two
    EmmaApiCommands.removeEmmaGroupMemberships(CONFIG_ID, createdGroup.getId(), memberIds.subList(0, 2));

    members = EmmaApiCommands.retrieveEmmaGroupMembers(CONFIG_ID, createdGroup.getId());
    assertEquals(1, members.size());
    assertEquals(memberIds.get(2), members.get(0).getId());

    // remove again, or remove someone not there, is ok
    EmmaApiCommands.removeEmmaGroupMemberships(CONFIG_ID, createdGroup.getId(), memberIds.subList(0, 2));
    EmmaApiCommands.removeEmmaGroupMemberships(CONFIG_ID, createdGroup.getId(), GrouperUtil.toList(9999L));

    // members of a group not there is empty
    assertEquals(0, EmmaApiCommands.retrieveEmmaGroupMembers(CONFIG_ID, 9999L).size());

    try {
      EmmaApiCommands.addEmmaGroupMemberships(CONFIG_ID, null, memberIds);
      fail("Should have thrown for null group id");
    } catch (RuntimeException e) {
      assertTrue(e.getMessage(), GrouperUtil.getFullStackTrace(e).contains("groupId is null"));
    }
  }

  // ============================================================================
  // End-to-end provisioning tests (require a running tomcat with the mock service)
  // ============================================================================

  public void testUpdateGroupNameFull() {
    updateGroupName(true);
  }

  public void testUpdateGroupNameIncremental() {
    updateGroupName(false);
  }

  /**
   * Emma groups only have a name, rename the grouper group extension
   * @param isFull
   */
  public void updateGroupName(boolean isFull) {

    if (!tomcatRunTests()) {
      return;
    }

    Group testGroup = setupProvisioning(new EmmaProvisionerTestConfigInput().assignConfigId("emmaProvisioner"),
        isFull, true, SubjectTestHelper.SUBJ0);

    provision(isFull);

    assertEquals(1, countGroups());

    String dbName = new GcDbAccess().connectionName("grouper").sql("select name from mock_emma_group").select(String.class);
    assertEquals("testGroup", dbName);

    Long groupId = new GcDbAccess().connectionName("grouper").sql("select id from mock_emma_group").select(Long.class);

    GrouperSession grouperSession = GrouperSession.staticGrouperSession();

    new GroupSave(grouperSession).assignUuid(testGroup.getUuid())
        .assignName("test:testGroupRenamed")
        .assignSaveMode(SaveMode.INSERT_OR_UPDATE).save();

    provision(isFull);

    // still only one group, with the new name and same id
    assertEquals(1, countGroups());

    EmmaGroup retrievedGroup = EmmaApiCommands.retrieveEmmaGroup(CONFIG_ID, groupId);
    assertNotNull(retrievedGroup);
    assertEquals("testGroupRenamed", retrievedGroup.getName());
  }

  public void testFullSyncProvisionGroupAndThenDeleteGroup() {
    provisionGroupAndThenDeleteGroup(true);
  }

  public void testIncrementalProvisionGroupAndThenDeleteGroup() {
    provisionGroupAndThenDeleteGroup(false);
  }

  /**
   * provision a group with members, remove and add members, then delete the group
   * @param isFull
   */
  public void provisionGroupAndThenDeleteGroup(boolean isFull) {

    if (!tomcatRunTests()) {
      return;
    }

    Group testGroup = setupProvisioning(new EmmaProvisionerTestConfigInput().assignConfigId("emmaProvisioner"),
        isFull, true, SubjectTestHelper.SUBJ0, SubjectTestHelper.SUBJ1);

    assertEquals(0, countGroups());
    assertEquals(0, countAllUsers());
    assertEquals(0, countMemberships());

    provision(isFull);

    assertEquals(1, countGroups());
    assertEquals(2, countActiveUsers());
    assertEquals(2, countMemberships());

    assertEquals("testGroup", new GcDbAccess().connectionName("grouper").sql("select name from mock_emma_group").select(String.class));

    // remove one member
    testGroup.deleteMember(SubjectTestHelper.SUBJ1);

    provision(isFull);

    assertEquals(1, countGroups());
    // deleteEntitiesIfNotExistInGrouper is on, so the member is archived (the default delete strategy)
    assertEquals(1, countActiveUsers());
    assertEquals(1, countMemberships());

    // add a different member
    testGroup.addMember(SubjectTestHelper.SUBJ2, false);

    provision(isFull);

    assertEquals(1, countGroups());
    assertEquals(2, countActiveUsers());
    assertEquals(2, countMemberships());

    // add three at once, they are batched into one call
    testGroup.addMember(SubjectTestHelper.SUBJ3, false);
    testGroup.addMember(SubjectTestHelper.SUBJ4, false);
    testGroup.addMember(SubjectTestHelper.SUBJ5, false);

    provision(isFull);

    assertEquals(5, countActiveUsers());
    assertEquals(5, countMemberships());

    // delete the group
    testGroup.delete();

    provision(isFull);

    assertEquals(0, countGroups());
    assertEquals(0, countMemberships());
    assertEquals(0, countActiveUsers());
  }

  public void testMemberAddRemoveReAddFull() {
    memberAddRemoveReAdd(true);
  }

  public void testMemberAddRemoveReAddIncremental() {
    memberAddRemoveReAdd(false);
  }

  /**
   * remove a member (archived), then add back (restored with the same Emma id)
   * @param isFull
   */
  public void memberAddRemoveReAdd(boolean isFull) {

    if (!tomcatRunTests()) {
      return;
    }

    Group testGroup = setupProvisioning(new EmmaProvisionerTestConfigInput().assignConfigId("emmaProvisioner"),
        isFull, true, SubjectTestHelper.SUBJ0);

    provision(isFull);

    assertEquals(1, countGroups());
    assertEquals(1, countActiveUsers());
    assertEquals(1, countMemberships());

    Long memberId = new GcDbAccess().connectionName("grouper").sql("select id from mock_emma_user").select(Long.class);
    Long groupId = new GcDbAccess().connectionName("grouper").sql("select id from mock_emma_group").select(Long.class);

    assertNotNull(EmmaApiCommands.retrieveEmmaUserById(CONFIG_ID, memberId));
    assertEquals(1, EmmaApiCommands.retrieveEmmaGroupMembers(CONFIG_ID, groupId).size());

    // remove member, member archived, membership deleted
    testGroup.deleteMember(SubjectTestHelper.SUBJ0);

    provision(isFull);

    assertEquals(1, countGroups());
    assertEquals(0, countActiveUsers());
    assertEquals(1, countAllUsers());
    assertEquals(0, countMemberships());

    assertNull(EmmaApiCommands.retrieveEmmaUserById(CONFIG_ID, memberId));
    assertEquals(0, EmmaApiCommands.retrieveEmmaGroupMembers(CONFIG_ID, groupId).size());

    // re-add, the archived member is restored
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);

    provision(isFull);

    assertEquals(1, countGroups());
    assertEquals(1, countActiveUsers());
    assertEquals(1, countAllUsers());
    assertEquals(1, countMemberships());

    assertNotNull(EmmaApiCommands.retrieveEmmaUserById(CONFIG_ID, memberId));
    assertEquals(1, EmmaApiCommands.retrieveEmmaGroupMembers(CONFIG_ID, groupId).size());
  }

  public void testDeleteStrategyOptOutFull() {
    deleteStrategy(true, EmmaDeleteEntityStrategy.optOut);
  }

  public void testDeleteStrategyOptOutIncremental() {
    deleteStrategy(false, EmmaDeleteEntityStrategy.optOut);
  }

  public void testDeleteStrategyPurgeFull() {
    deleteStrategy(true, EmmaDeleteEntityStrategy.purge);
  }

  public void testDeleteStrategyPurgeIncremental() {
    deleteStrategy(false, EmmaDeleteEntityStrategy.purge);
  }

  public void testDeleteStrategyArchiveFull() {
    deleteStrategy(true, EmmaDeleteEntityStrategy.archive);
  }

  /**
   * remove a member from grouper and see what happens in Emma based on emmaDeleteEntityStrategy
   * @param isFull
   * @param strategy
   */
  public void deleteStrategy(boolean isFull, EmmaDeleteEntityStrategy strategy) {

    if (!tomcatRunTests()) {
      return;
    }

    Group testGroup = setupProvisioning(new EmmaProvisionerTestConfigInput().assignConfigId("emmaProvisioner")
        .addExtraConfig("emmaDeleteEntityStrategy", strategy.name()),
        isFull, true, SubjectTestHelper.SUBJ0, SubjectTestHelper.SUBJ1);

    provision(isFull);

    assertEquals(2, countActiveUsers());
    assertEquals(2, countMemberships());

    Long memberId1 = new GcDbAccess().connectionName("grouper").sql("select id from mock_emma_user where email = ?")
        .addBindVar(SubjectTestHelper.SUBJ1.getAttributeValue("email")).select(Long.class);

    testGroup.deleteMember(SubjectTestHelper.SUBJ1);

    provision(isFull);

    assertEquals(1, countMemberships());

    switch (strategy) {
      case archive:
        assertEquals(1, countActiveUsers());
        assertEquals(2, countAllUsers());
        assertEquals("T", new GcDbAccess().connectionName("grouper").sql("select deleted from mock_emma_user where id = ?")
            .addBindVar(memberId1).select(String.class));
        break;
      case optOut:
        assertEquals(2, countActiveUsers());
        assertEquals("o", new GcDbAccess().connectionName("grouper").sql("select member_status_id from mock_emma_user where id = ?")
            .addBindVar(memberId1).select(String.class));

        // another run should not fail or re-opt-out.  The full sync tries to delete again since deleteEntitiesIfNotExistInGrouper
        provision(isFull);
        assertEquals(2, countActiveUsers());
        if (isFull) {
          assertEquals(1, GrouperUtil.intValue(GrouperProvisioner.retrieveInternalLastProvisioner().getDebugMap().get("emmaOptOutSkippedAlreadyOptedOut"), 0));
        }

        // if the person comes back then they are in the group, but Grouper does not opt them in.  There is a warning
        testGroup.addMember(SubjectTestHelper.SUBJ1);
        provision(isFull);
        assertEquals(2, countMemberships());
        assertEquals("o", new GcDbAccess().connectionName("grouper").sql("select member_status_id from mock_emma_user where id = ?")
            .addBindVar(memberId1).select(String.class));
        assertEquals(1, GrouperUtil.intValue(GrouperProvisioner.retrieveInternalLastProvisioner().getDebugMap().get("emmaOptedOutMembersAddedToGroups"), 0));
        break;
      case purge:
        assertEquals(1, countAllUsers());
        assertEquals(0, (int)new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_emma_user where id = ?")
            .addBindVar(memberId1).select(int.class));
        break;
      default:
        throw new RuntimeException("Not expecting: " + strategy);
    }
  }

  public void testFullSyncEditFirstName() {

    if (!tomcatRunTests()) {
      return;
    }

    setupProvisioning(new EmmaProvisionerTestConfigInput()
        .assignConfigId("emmaProvisioner")
        .addExtraConfig("numberOfEntityAttributes", "3")
        .addExtraConfig("targetEntityAttribute.2.name", "firstName")
        .addExtraConfig("targetEntityAttribute.2.translateExpressionType", "grouperProvisioningEntityField")
        .addExtraConfig("targetEntityAttribute.2.translateFromGrouperProvisioningEntityField", "subjectId"),
        true, false, SubjectTestHelper.SUBJ0);

    fullProvision();

    assertEquals(1, countActiveUsers());
    assertEquals(1, countMemberships());

    assertEquals("test.subject.0", new GcDbAccess().connectionName("grouper").sql("select first_name from mock_emma_user").select(String.class));

    Long memberId = new GcDbAccess().connectionName("grouper").sql("select id from mock_emma_user").select(Long.class);

    // map firstName to subject name instead of subject id
    new GrouperDbConfig().configFileName("grouper-loader.properties")
        .propertyName("provisioner.emmaProvisioner.targetEntityAttribute.2.translateFromGrouperProvisioningEntityField")
        .value("name").store();

    ConfigPropertiesCascadeBase.clearCache();

    GrouperUtil.sleep(7000);

    fullProvision();

    EmmaUser retrievedUser = EmmaApiCommands.retrieveEmmaUserById(CONFIG_ID, memberId);
    assertNotNull(retrievedUser);
    assertEquals("my name is test.subject.0", retrievedUser.getFirstName());
  }

  /**
   * Emma custom fields are entity attributes named customField_shortcutName
   */
  public void testFullSyncEditCustomField() {

    if (!tomcatRunTests()) {
      return;
    }

    setupProvisioning(new EmmaProvisionerTestConfigInput()
        .assignConfigId("emmaProvisioner")
        .addExtraConfig("numberOfEntityAttributes", "3")
        .addExtraConfig("targetEntityAttribute.2.name", EmmaUser.CUSTOM_FIELD_ATTRIBUTE_PREFIX + "penn_id")
        .addExtraConfig("targetEntityAttribute.2.translateExpressionType", "grouperProvisioningEntityField")
        .addExtraConfig("targetEntityAttribute.2.translateFromGrouperProvisioningEntityField", "subjectId"),
        true, false, SubjectTestHelper.SUBJ0);

    fullProvision();

    assertEquals(1, countActiveUsers());

    String dbFields = new GcDbAccess().connectionName("grouper").sql("select custom_fields from mock_emma_user").select(String.class);
    assertTrue(dbFields, dbFields.contains("penn_id"));
    assertTrue(dbFields, dbFields.contains("test.subject.0"));

    Long memberId = new GcDbAccess().connectionName("grouper").sql("select id from mock_emma_user").select(Long.class);

    assertEquals("test.subject.0", EmmaApiCommands.retrieveEmmaUserById(CONFIG_ID, memberId).getCustomFields().get("penn_id"));

    // map the custom field to subject name instead of subject id
    new GrouperDbConfig().configFileName("grouper-loader.properties")
        .propertyName("provisioner.emmaProvisioner.targetEntityAttribute.2.translateFromGrouperProvisioningEntityField")
        .value("name").store();

    ConfigPropertiesCascadeBase.clearCache();

    GrouperUtil.sleep(7000);

    fullProvision();

    assertEquals("my name is test.subject.0", EmmaApiCommands.retrieveEmmaUserById(CONFIG_ID, memberId).getCustomFields().get("penn_id"));
  }

  public void testFullSyncMatchByCustomField() {
    matchByCustomField(true);
  }

  public void testIncrementalSyncMatchByCustomField() {
    matchByCustomField(false);
  }

  /**
   * match existing Emma members on a custom field (e.g. an institutional id) instead of email
   * @param isFull
   */
  public void matchByCustomField(boolean isFull) {

    if (!tomcatRunTests()) {
      return;
    }

    EmmaProvisionerTestConfigInput configInput = new EmmaProvisionerTestConfigInput()
        .assignConfigId("emmaProvisioner")
        .addExtraConfig("numberOfEntityAttributes", "3")
        .addExtraConfig("targetEntityAttribute.2.name", EmmaUser.CUSTOM_FIELD_ATTRIBUTE_PREFIX + "penn_id")
        .addExtraConfig("targetEntityAttribute.2.translateExpressionType", "grouperProvisioningEntityField")
        .addExtraConfig("targetEntityAttribute.2.translateFromGrouperProvisioningEntityField", "subjectId")
        .addExtraConfig("entityMatchingAttributeCount", "2")
        .addExtraConfig("entityMatchingAttribute0name", "id")
        .addExtraConfig("entityMatchingAttribute1name", EmmaUser.CUSTOM_FIELD_ATTRIBUTE_PREFIX + "penn_id")
        .addExtraConfig("entityAttributeValueCache2has", "true")
        .addExtraConfig("entityAttributeValueCache2source", "target")
        .addExtraConfig("entityAttributeValueCache2type", "entityAttribute")
        .addExtraConfig("entityAttributeValueCache2entityAttribute", EmmaUser.CUSTOM_FIELD_ATTRIBUTE_PREFIX + "penn_id");

    Group testGroup = setupProvisioning(configInput, isFull, true, SubjectTestHelper.SUBJ0);

    // pre-seed a member that matches SUBJ0 by custom field but has a different email
    EmmaUser preexisting = new EmmaUser();
    preexisting.setEmail("old.address@test.edu");
    preexisting.setFirstName("Preexisting");
    preexisting.setLastName("Member");
    preexisting.getCustomFields().put("penn_id", "test.subject.0");
    EmmaUser seeded = EmmaApiCommands.createEmmaUser(CONFIG_ID, preexisting);

    provision(isFull);

    // no duplicate, the seeded member was linked and its email updated from grouper
    assertEquals(1, countAllUsers());
    assertEquals(1, countMemberships());

    EmmaUser after = EmmaApiCommands.retrieveEmmaUserById(CONFIG_ID, seeded.getId());
    assertNotNull(after);
    assertEquals(SubjectTestHelper.SUBJ0.getAttributeValue("email"), after.getEmail());

    Long groupId = new GcDbAccess().connectionName("grouper").sql("select id from mock_emma_group").select(Long.class);
    List<EmmaUser> members = EmmaApiCommands.retrieveEmmaGroupMembers(CONFIG_ID, groupId);
    assertEquals(1, members.size());
    assertEquals(seeded.getId(), members.get(0).getId());

    testGroup.deleteMember(SubjectTestHelper.SUBJ0);

    provision(isFull);

    assertEquals(0, countMemberships());
  }

  /**
   * GRP-7674: matching on a custom field, and someone already added the member to Emma by hand without the custom field.  Grouper does 
   * not find the member and adds it, and Emma says the email was already there.  Grouper did not create the member so should not 
   * archive it later.  A member which Grouper did create is archived, also after leaving and coming back
   */
  public void testFullSyncInsertFindsExistingMember() {

    if (!tomcatRunTests()) {
      return;
    }

    EmmaProvisionerTestConfigInput configInput = new EmmaProvisionerTestConfigInput()
        .assignConfigId("emmaProvisioner")
        .addExtraConfig("deleteEntitiesIfNotExistInGrouper", "false")
        .addExtraConfig("deleteEntitiesIfGrouperCreated", "true")
        .addExtraConfig("numberOfEntityAttributes", "3")
        .addExtraConfig("targetEntityAttribute.2.name", EmmaUser.CUSTOM_FIELD_ATTRIBUTE_PREFIX + "penn_id")
        .addExtraConfig("targetEntityAttribute.2.translateExpressionType", "grouperProvisioningEntityField")
        .addExtraConfig("targetEntityAttribute.2.translateFromGrouperProvisioningEntityField", "subjectId")
        .addExtraConfig("entityMatchingAttributeCount", "2")
        .addExtraConfig("entityMatchingAttribute0name", "id")
        .addExtraConfig("entityMatchingAttribute1name", EmmaUser.CUSTOM_FIELD_ATTRIBUTE_PREFIX + "penn_id")
        .addExtraConfig("entityAttributeValueCache2has", "true")
        .addExtraConfig("entityAttributeValueCache2source", "target")
        .addExtraConfig("entityAttributeValueCache2type", "entityAttribute")
        .addExtraConfig("entityAttributeValueCache2entityAttribute", EmmaUser.CUSTOM_FIELD_ATTRIBUTE_PREFIX + "penn_id");

    Group testGroup = setupProvisioning(configInput, true, true, SubjectTestHelper.SUBJ0, SubjectTestHelper.SUBJ1);

    // same email as SUBJ0 but no penn_id
    EmmaUser seeded = createUser(SubjectTestHelper.SUBJ0.getAttributeValue("email"), "Preexisting", "Member");

    // the second time SUBJ1 comes back after being archived
    for (int i = 0; i < 2; i++) {
      
      if (i == 1) {
        testGroup.addMember(SubjectTestHelper.SUBJ0);
        testGroup.addMember(SubjectTestHelper.SUBJ1);
      }

      provision(true);
  
      assertEquals("run " + i, 2, countActiveUsers());
      assertEquals("run " + i, 2, countAllUsers());
      assertEquals("run " + i, 2, countMemberships());
      
      testGroup.deleteMember(SubjectTestHelper.SUBJ0);
      testGroup.deleteMember(SubjectTestHelper.SUBJ1);
  
      provision(true);
  
      // SUBJ0 was there before so is still there, SUBJ1 was created by Grouper so is archived
      assertEquals("run " + i, 0, countMemberships());
      assertEquals("run " + i, 1, countActiveUsers());
      assertNotNull("run " + i, EmmaApiCommands.retrieveEmmaUserById(CONFIG_ID, seeded.getId()));
    }
  }

  public void testFullSyncLinksToExistingTargetMember() {
    linksToExistingTargetMember(true);
  }

  public void testIncrementalSyncLinksToExistingTargetMember() {
    linksToExistingTargetMember(false);
  }

  /**
   * a member with the same email already in Emma is linked (id adopted) and updated, not duplicated
   * @param isFull
   */
  public void linksToExistingTargetMember(boolean isFull) {

    if (!tomcatRunTests()) {
      return;
    }

    // the value SUBJ0 resolves to for both email and firstName (via subjectId translation)
    final String subj0Value = "test.subject.0";

    Group testGroup = setupProvisioning(new EmmaProvisionerTestConfigInput()
        .assignConfigId("emmaProvisioner")
        .addExtraConfig("targetEntityAttribute.1.translateFromGrouperProvisioningEntityField", "subjectId")
        .addExtraConfig("numberOfEntityAttributes", "3")
        .addExtraConfig("targetEntityAttribute.2.name", "firstName")
        .addExtraConfig("targetEntityAttribute.2.translateExpressionType", "grouperProvisioningEntityField")
        .addExtraConfig("targetEntityAttribute.2.translateFromGrouperProvisioningEntityField", "subjectId"),
        isFull, true, SubjectTestHelper.SUBJ0);

    EmmaUser seeded = createUser(subj0Value, "Preexisting", "Member");
    final Long seededId = seeded.getId();

    provision(isFull);

    assertEquals(1, countAllUsers());

    Long survivingId = new GcDbAccess().connectionName("grouper").sql("select id from mock_emma_user where email = ?")
        .addBindVar(subj0Value).select(Long.class);
    assertEquals(seededId, survivingId);

    EmmaUser after = EmmaApiCommands.retrieveEmmaUserById(CONFIG_ID, seededId);
    assertEquals(subj0Value, after.getFirstName());

    assertEquals(1, countGroups());
    assertEquals(1, countMemberships());

    Long groupId = new GcDbAccess().connectionName("grouper").sql("select id from mock_emma_group").select(Long.class);
    List<EmmaUser> members = EmmaApiCommands.retrieveEmmaGroupMembers(CONFIG_ID, groupId);
    assertEquals(1, members.size());
    assertEquals(seededId, members.get(0).getId());

    // keep the group reference used
    assertNotNull(testGroup);
  }

  // ============================================================================
  // Sync-back to the generic grouper_prov_* tables
  // ============================================================================

  /**
   * count rows for a given prov_* table scoped to a provisioner name
   * @param configId
   * @param tableName
   * @return the count
   */
  private static int countSyncBack(String configId, String tableName) {
    return new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from " + tableName
            + " where grouper_sync_internal_id in (select internal_id from grouper_sync where provisioner_name = ?)")
        .addBindVar(configId).select(int.class);
  }

  public void testFullSyncPopulatesGenericTables() {
    fullSyncPopulatesGenericTables(true);
  }

  /**
   * Might need to run individually.
   */
  public void testFullSyncSelectByIdsPopulatesGenericTables() {
    fullSyncPopulatesGenericTables(false);
  }

  /**
   * with the load*ToGenericGrouperTable flags on, a full provision populates grouper_prov_user / _group / _mship
   * from the Emma read path, and a membership removal converges
   * @param selectAll true to retrieve all groups and members, false to retrieve them by id
   */
  public void fullSyncPopulatesGenericTables(boolean selectAll) {

    if (!tomcatRunTests()) {
      return;
    }

    String configId = "emmaProvisioner";

    EmmaProvisionerTestConfigInput configInput = new EmmaProvisionerTestConfigInput()
        .assignConfigId(configId)
        .addExtraConfig("recalculateAllOperations", "true")
        .addExtraConfig("loadEntitiesToGenericGrouperTable", "true")
        .addExtraConfig("loadGroupsToGenericGrouperTable", "true")
        .addExtraConfig("loadMembershipsToGenericGrouperTable", "true");

    if (!selectAll) {
      configInput.addExtraConfig("selectAllGroups", "false")
        .addExtraConfig("selectAllEntities", "false")
        // the unrelated loadEntitiesToGrouperTable feature does not like a scoped retrieve returning null
        .addExtraConfig("loadEntitiesToGrouperTable", "false");
    }

    Group testGroup = setupProvisioning(configInput, true, false, SubjectTestHelper.SUBJ0, SubjectTestHelper.SUBJ1);

    assertEquals(0, countSyncBack(configId, "grouper_prov_group"));
    assertEquals(0, countSyncBack(configId, "grouper_prov_user"));
    assertEquals(0, countSyncBack(configId, "grouper_prov_mship"));

    // first pass writes to Emma, second pass reads back what was written and flushes
    GrouperProvisioningOutput out1 = fullProvision();
    assertEquals(0, out1.getRecordsWithErrors());
    GrouperProvisioningOutput out2 = fullProvision();
    assertEquals(0, out2.getRecordsWithErrors());

    assertEquals(1, countSyncBack(configId, "grouper_prov_group"));
    assertEquals(2, countSyncBack(configId, "grouper_prov_user"));
    assertEquals(2, countSyncBack(configId, "grouper_prov_mship"));

    int linkedGroups = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from grouper_prov_group "
            + "where grouper_sync_internal_id in (select internal_id from grouper_sync where provisioner_name = ?) "
            + "and group_internal_id is not null")
        .addBindVar(configId).select(int.class);
    assertEquals(1, linkedGroups);

    int linkedUsers = new GcDbAccess().connectionName("grouper")
        .sql("select count(*) from grouper_prov_user "
            + "where grouper_sync_internal_id in (select internal_id from grouper_sync where provisioner_name = ?) "
            + "and member_internal_id is not null")
        .addBindVar(configId).select(int.class);
    assertTrue("at least one prov_user row should be linked to a Grouper member", linkedUsers >= 1);

    // the group name default native attribute is captured
    List<String> mirroredNames = new GcDbAccess().connectionName("grouper")
        .sql("select value_string from grouper_prov_group_attr_v "
            + "where grouper_sync_id in (select id from grouper_sync where provisioner_name = ?) "
            + "and attribute_name = 'name'")
        .addBindVar(configId).selectList(String.class);
    assertEquals(GrouperUtil.toList("testGroup"), mirroredNames);

    // remove a member, the membership leaves the mirror (the member is archived so leaves too)
    testGroup.deleteMember(SubjectTestHelper.SUBJ1);

    assertEquals(0, fullProvision().getRecordsWithErrors());
    assertEquals(0, fullProvision().getRecordsWithErrors());

    assertEquals(1, countSyncBack(configId, "grouper_prov_mship"));
    assertEquals(1, countSyncBack(configId, "grouper_prov_user"));
  }

}
