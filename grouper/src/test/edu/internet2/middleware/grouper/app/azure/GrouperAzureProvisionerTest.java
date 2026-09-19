package edu.internet2.middleware.grouper.app.azure;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Member;
import edu.internet2.middleware.grouper.MemberFinder;
import edu.internet2.middleware.grouper.RegistrySubject;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.StemSave;
import edu.internet2.middleware.grouper.SubjectFinder;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderConfig;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioner;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningAttributeValue;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningBaseTest;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningDiagnosticsContainer;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningFullSyncJob;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningOutput;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningService;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningType;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningEntityWrapper;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningGroupWrapper;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningMembershipWrapper;
import edu.internet2.middleware.grouper.cfg.dbConfig.GrouperDbConfig;
import edu.internet2.middleware.grouper.helper.SubjectTestHelper;
import edu.internet2.middleware.grouper.hibernate.HibernateSession;
import edu.internet2.middleware.grouper.misc.GrouperStartup;
import edu.internet2.middleware.grouper.misc.SaveMode;
import edu.internet2.middleware.grouper.util.CommandLineExec;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.config.ConfigPropertiesCascadeBase;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSync;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncDao;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncErrorCode;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncGroup;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMember;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMembership;
import edu.internet2.middleware.subject.Subject;
import junit.textui.TestRunner;


public class GrouperAzureProvisionerTest extends GrouperProvisioningBaseTest {
  
  /**
   * set to true for large stress test
   */
  private static final boolean AZURE_STRESS = false; 

  /**
   * if all users and groups should be deleted before test
   */
  private static final boolean AZURE_DELETE_OBJECTS_BEFORE_TESTS = true; 
  

  /**
   * 
   */
  private static final int AZURE_USERS_TO_CREATE = AZURE_STRESS ? 5000 : 50;
  
  /**
   * 
   */
  private static final int AZURE_GROUPS_TO_CREATE = AZURE_STRESS ? 5000 : 50;
  
  /**
   * 
   */
  private static final int AZURE_MEMBERSHIPS_TO_CREATE = AZURE_STRESS ? 200000 : 2000;
  
  public static void main(String[] args) {
    TestRunner.run(new GrouperAzureProvisionerTest("testGroupTargetIdChangePureRecreateNotDetectedIncremental"));
    //realAzureAddUsers();
  }

  public GrouperAzureProvisionerTest(String name) {
    super(name);
  }

  public GrouperAzureProvisionerTest() {
    
  }
  
  public static boolean startTomcat = false;
  
  public void setUp() {
    super.setUp();

    // not sure why this is necessary since all caches are cleared in tests, but oh well
    AzureGrouperExternalSystem.clearCache();
    
    // this will create tables
    AzureMockServiceHandler.ensureAzureMockTables();

    new GcDbAccess().connectionName("grouper").sql("delete from mock_azure_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_azure_group").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_azure_user").executeSql();

  }
  
  @Override
  public String defaultConfigId() {
    return "myAzureProvisioner";
  }

  public static void realAzureAddUsers() {
    azureAddUsersHelper(5000, 5000 + AZURE_USERS_TO_CREATE);
  }

  public static void azureAddUsersHelper(int startNumber, int endNumber) {
    
    String domain = GrouperLoaderConfig.retrieveConfig().propertyValueStringRequired("grouper.azureConnector.myAzure.domain");

    List<GrouperAzureUser> azureUsersToCreate = new ArrayList<>();
    
//    List<GrouperAzureUser> azureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(name + "@" + domain), "userPrincipalName");
    
    for (int i=startNumber;i<endNumber;i++) {
      String name = "Fred" + i;
      
      
//      if (azureUsers == null || azureUsers.size()  == 0) {
        GrouperAzureUser grouperAzureUser = new GrouperAzureUser();
        grouperAzureUser.setUserPrincipalName(name + "@" + domain);
        grouperAzureUser.setDisplayName(name);
        grouperAzureUser.setMailNickname(name);
        
        azureUsersToCreate.add(grouperAzureUser);
//      } else {
//        break;
//      }
    }
    
    if (azureUsersToCreate.size() > 0) {
      GrouperAzureApiCommands.createAzureUsers("myAzure", azureUsersToCreate, null);
    }
  }

  public static void realAzureAddUsersAndGroups() {
    realAzureAddUsers();
    realAzureAddGroups();
  }

  public static void realAzureAddGroups() {
        
    String domain = GrouperLoaderConfig.retrieveConfig().propertyValueStringRequired("grouper.azureConnector.myAzure.domain");
    
//    assertTrue(GrouperUtil.length(grouperAzureUsers) > 210);
    
    for (int i=AZURE_GROUPS_TO_CREATE;i<AZURE_GROUPS_TO_CREATE*2;i++) {
      String name = "test" + i;
      List<GrouperAzureGroup> grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(name),  "displayName", false, new HashSet<String>());
      if (grouperAzureGroups == null || grouperAzureGroups.size() == 0) {
        GrouperAzureGroup grouperAzureGroup = new GrouperAzureGroup();
        grouperAzureGroup.setDisplayName(name);
        grouperAzureGroup.setMailNickname(name);
        
        Map<GrouperAzureGroup, Set<String>> map = new HashMap<>();
        map.put(grouperAzureGroup, null);
        
        GrouperAzureApiCommands.createAzureGroups("myAzure", map);
      } else {
        break;
      }
    }

  }
  
  
  public void azureUpdateGroupDescriptionFull() {
    azureUpdateGroupDescription(true);
  }
  
  public void azureUpdateGroupDescriptionIncremental() {
    azureUpdateGroupDescription(false);
  }
  
  public void azureUpdateGroupDescription(boolean isFull) {
    
    GrouperSession grouperSession = GrouperSession.startRootSession();
    
    AzureProvisionerTestUtils.configureAzureProvisioner(
        new AzureProvisionerTestConfigInput().assignGroupAttributeCount(3).assignEntityAttributeCount(2)
        .assignUdelUseCase(true)
        .assignDisplayNameMapping("extension")
        .addExtraConfig("azureGroupType", "true")
        .addExtraConfig("selectAllGroups", "false")
        .addExtraConfig("selectAllEntities", "false")
        );
    
    Stem stem = new StemSave(grouperSession).assignName("test").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").assignDescription("test description").save();
    
    if (!isFull) {
      fullProvision();
      incrementalProvision();
    }
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("myAzureProvisioner");
    attributeValue.setTargetName("myAzureProvisioner");
    attributeValue.setStemScopeString("sub");
    Map<String, Object> metadataNameValues = new HashMap<String, Object>();
    metadataNameValues.put("md_grouper_allowOnlyMembersToPost", true);
    metadataNameValues.put("md_grouper_resourceProvisioningOptionsTeam", true);
    attributeValue.setMetadataNameValues(metadataNameValues);

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    
    if (!isFull) {
      incrementalProvision();
    } else {
      fullProvision();
    }
    
    //lets sync these over
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    GrouperProvisioningOutput grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();
    
    assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
    GrouperAzureGroup grouperAzureGroup = HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).get(0);
    
    assertEquals("testGroup", grouperAzureGroup.getDisplayName());
    assertEquals("test description", grouperAzureGroup.getDescription());
    
    incrementalProvision();
    
    new GroupSave(grouperSession).assignUuid(testGroup.getUuid()).assignDescription("new description 1").assignSaveMode(SaveMode.INSERT_OR_UPDATE).save();
    
    if (!isFull) {
      incrementalProvision();
    } else {
      fullProvision();
    }
    
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();
    assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
    grouperAzureGroup = HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).get(0);
    
    assertEquals("testGroup", grouperAzureGroup.getDisplayName());
    assertEquals("new description 1", grouperAzureGroup.getDescription());
  }
  
  public static void realAzureDeleteUsersAndGroups() {
    
    GrouperSession.startRootSession();
    
    AzureProvisionerTestUtils.configureAzureProvisioner(
        new AzureProvisionerTestConfigInput().assignGroupAttributeCount(3).assignEntityAttributeCount(2).assignRealAzure(true).assignUdelUseCase(true)
        .assignDisplayNameMapping("extension").addExtraConfig("azureGroupType", "true"));
    
    List<GrouperAzureUser> grouperAzureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure");
    
    List<GrouperAzureUser> grouperAzureUsersToDelete = new ArrayList<>();
    for (GrouperAzureUser grouperAzureUser: grouperAzureUsers) {
      if (grouperAzureUser.getUserPrincipalName().startsWith("Fred")) {
        grouperAzureUsersToDelete.add(grouperAzureUser);
      }
    }
    
    GrouperAzureApiCommands.deleteAzureUsers("myAzure", grouperAzureUsersToDelete);

    List<GrouperAzureGroup> grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
    
    GrouperAzureApiCommands.deleteAzureGroups("myAzure", grouperAzureGroups);

//    for (int i=0;i<350;i++) {
//      String name = "Fred" + i;
//      List<GrouperAzureUser> grouperAzureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(name + "@" + domain), "userPrincipalName");
//      if (grouperAzureUsers != null && grouperAzureUsers.size() > 0) {
//        GrouperAzureApiCommands.deleteAzureUsers("myAzure", grouperAzureUsers);
//      }
//    }
//    
//    for (int i=0;i<350;i++) {
//      String name = "test" + i;
//      List<GrouperAzureGroup> grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(name), "displayName");
//      if (grouperAzureGroups != null && grouperAzureGroups.size() > 0) {
//        GrouperAzureApiCommands.deleteAzureGroups("myAzure", grouperAzureGroups);
//      }
//    }

  }
  
  /**
   * Simple full-sync test that uses certificate-based auth against the mock Azure service.
   * Confirms that the cert-auth flow (fresh keypair, signed JWT, v2.0 token endpoint, scope param)
   * round-trips through retrieveBearerTokenForAzureConfigId and the Azure mock service handler.
   */
  public void testFullSyncAzureCertAuth() {

    GrouperStartup.startup();

    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }

    try {
      // configure provisioner first (writes the standard config-secret setup)...
      AzureProvisionerTestUtils.configureAzureProvisioner(new AzureProvisionerTestConfigInput()
          .assignGroupAttributeCount(3));

      // ...then flip the external system to cert-based auth
      AzureProvisionerTestUtils.setupAzureExternalSystemCertAuth();

      GrouperSession grouperSession = GrouperSession.startRootSession();

      Stem stem = new StemSave(grouperSession).assignName("test").save();

      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroupCertAuth").save();
      testGroup.addMember(SubjectTestHelper.SUBJ0, false);
      testGroup.addMember(SubjectTestHelper.SUBJ1, false);

      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myAzureProvisioner");
      attributeValue.setTargetName("myAzureProvisioner");
      attributeValue.setStemScopeString("sub");

      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_azure_group").select(int.class));
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());

      GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();

      // group + 2 entities + 2 memberships should all have made it through cert-authenticated calls
      assertTrue(1 <= grouperProvisioningOutput.getInsert());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());

      GrouperAzureGroup grouperAzureGroup = HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).get(0);
      assertEquals("test:testGroupCertAuth", grouperAzureGroup.getDisplayName());

    } finally {
    }
  }

  public void testUdelFull() {
    udelHelper(true);
  }

  public void testUdelIncremental() {
    udelHelper(false);
  }
  
  public void testDeleteMembershipsInTrackedGroupsOnlyFalse() {
    
    GrouperStartup.startup();
    
    GrouperSession grouperSession = GrouperSession.startRootSession();
    String domain = GrouperLoaderConfig.retrieveConfig().propertyValueStringRequired("grouper.azureConnector.myAzure.domain");
    
    Stem stem = new StemSave(grouperSession).assignName("test").save();
    
    AzureProvisionerTestUtils.configureAzureProvisioner(
        new AzureProvisionerTestConfigInput().assignGroupAttributeCount(3).assignEntityAttributeCount(2)
        .assignRealAzure(false).assignUdelUseCase(true)
        .assignDisplayNameMapping("extension").addExtraConfig("azureGroupType", "true").addExtraConfig("makeChangesToEntities", "true")
        .addExtraConfig("welcomeEmailDisabled", "true")
        .addExtraConfig("customizeMembershipCrud", "true")
        .addExtraConfig("deleteMembershipsIfNotExistInGrouper", "true")
        .addExtraConfig("deleteMembershipsIfGrouperDeleted", "true")
        .addExtraConfig("customizeGroupCrud", "true")
        .addExtraConfig("deleteGroupsIfGrouperDeleted", "true")
        .addExtraConfig("deleteMembershipsOnlyInTrackedGroups", "false")
        .addExtraConfig("logCommandsAlways", "false")
        );
    
    RegistrySubject.add(grouperSession, "Fred400@" + domain, "person", "Fred400@" + domain);
    Subject fred = SubjectFinder.findById("Fred400@" + domain, true);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("myAzureProvisioner");
    attributeValue.setTargetName("myAzureProvisioner");
    attributeValue.setStemScopeString("sub");
    Map<String, Object> metadataNameValues = new HashMap<String, Object>();
    metadataNameValues.put("md_grouper_azureGroupType", "security");

    attributeValue.setMetadataNameValues(metadataNameValues);

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
    
    Map<GrouperAzureGroup, Set<String>> groupToFieldNamesToInsert = new HashMap<>();
    
    GrouperAzureGroup azureGroup = new GrouperAzureGroup();
    azureGroup.setDisplayName("testDisplayName");
    azureGroup.setDescription("test description");
    azureGroup.setMailNickname("mailNickName");
    groupToFieldNamesToInsert.put(azureGroup, null);
    
    Map<GrouperAzureGroup, Exception> azureGroups = GrouperAzureApiCommands.createAzureGroups("myAzure", groupToFieldNamesToInsert);
    
    List<GrouperAzureUser> azureUsersToCreate = new ArrayList<>();
  
    String name = "Fred";
  
    GrouperAzureUser grouperAzureUser = new GrouperAzureUser();
    grouperAzureUser.setUserPrincipalName(name + "@" + domain);
    grouperAzureUser.setDisplayName(name);
    grouperAzureUser.setMailNickname(name);
    
    azureUsersToCreate.add(grouperAzureUser);
    Map<GrouperAzureUser, Exception> azureUsers = GrouperAzureApiCommands.createAzureUsers("myAzure", azureUsersToCreate, null);
    
    List<GrouperAzureUser> users = GrouperAzureApiCommands.retrieveAzureUsers("myAzure");
    
    List<String> userIds = new ArrayList<>();
    
    for (GrouperAzureUser azureUser : users) {
      if (azureUser.getUserPrincipalName().startsWith("Fred")) {
        userIds.add(azureUser.getId());
      }
    }
    
    GrouperAzureApiCommands.createAzureMemberships("myAzure", azureGroup.getId(), userIds);
    
    GrouperProvisioningOutput grouperProvisioningOutput = null;
    GrouperProvisioner grouperProvisioner = null;
    
    fullProvision();
 
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();
    
    Set<String> groupMembers = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", azureGroups.keySet().iterator().next().getId());
    
    assertEquals(0, groupMembers.size());
    
  }
  
  //need to run individually
  public void testDeleteMembershipsInTrackedGroupsOnlyTrue() {
    
    GrouperStartup.startup();
    
    GrouperSession grouperSession = GrouperSession.startRootSession();
    String domain = GrouperLoaderConfig.retrieveConfig().propertyValueStringRequired("grouper.azureConnector.myAzure.domain");
    
    Stem stem = new StemSave(grouperSession).assignName("test").save();
    
    AzureProvisionerTestUtils.configureAzureProvisioner(
        new AzureProvisionerTestConfigInput().assignGroupAttributeCount(3).assignEntityAttributeCount(2)
        .assignRealAzure(false).assignUdelUseCase(true)
        .assignDisplayNameMapping("extension").addExtraConfig("azureGroupType", "true").addExtraConfig("makeChangesToEntities", "true")
        .addExtraConfig("welcomeEmailDisabled", "true")
        .addExtraConfig("customizeMembershipCrud", "true")
        .addExtraConfig("deleteMembershipsIfNotExistInGrouper", "true")
        .addExtraConfig("deleteMembershipsIfGrouperDeleted", "true")
        .addExtraConfig("customizeGroupCrud", "true")
        .addExtraConfig("deleteGroupsIfGrouperDeleted", "true")
        .addExtraConfig("deleteMembershipsOnlyInTrackedGroups", "true")
        );
    
    RegistrySubject.add(grouperSession, "Fred400@" + domain, "person", "Fred400@" + domain);
    Subject fred = SubjectFinder.findById("Fred400@" + domain, true);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("myAzureProvisioner");
    attributeValue.setTargetName("myAzureProvisioner");
    attributeValue.setStemScopeString("sub");
    Map<String, Object> metadataNameValues = new HashMap<String, Object>();
    metadataNameValues.put("md_grouper_azureGroupType", "security");

    attributeValue.setMetadataNameValues(metadataNameValues);

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
    
    Map<GrouperAzureGroup, Set<String>> groupToFieldNamesToInsert = new HashMap<>();
    
    GrouperAzureGroup azureGroup = new GrouperAzureGroup();
    azureGroup.setDisplayName("testDisplayName");
    azureGroup.setDescription("test description");
    azureGroup.setMailNickname("mailNickName");
    groupToFieldNamesToInsert.put(azureGroup, null);
    
    Map<GrouperAzureGroup, Exception> azureGroups = GrouperAzureApiCommands.createAzureGroups("myAzure", groupToFieldNamesToInsert);
    
    List<GrouperAzureUser> azureUsersToCreate = new ArrayList<>();
  
    String name = "Fred";
  
    GrouperAzureUser grouperAzureUser = new GrouperAzureUser();
    grouperAzureUser.setUserPrincipalName(name + "@" + domain);
    grouperAzureUser.setDisplayName(name);
    grouperAzureUser.setMailNickname(name);
    
    azureUsersToCreate.add(grouperAzureUser);
    Map<GrouperAzureUser, Exception> azureUsers = GrouperAzureApiCommands.createAzureUsers("myAzure", azureUsersToCreate, null);
    
    List<GrouperAzureUser> users = GrouperAzureApiCommands.retrieveAzureUsers("myAzure");
    
    List<String> userIds = new ArrayList<>();
    
    for (GrouperAzureUser azureUser : users) {
      if (azureUser.getUserPrincipalName().startsWith("Fred")) {
        userIds.add(azureUser.getId());
      }
    }
    
    GrouperAzureApiCommands.createAzureMemberships("myAzure", azureGroup.getId(), userIds);
    
    GrouperProvisioningOutput grouperProvisioningOutput = null;
    GrouperProvisioner grouperProvisioner = null;
    
    fullProvision();
 
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();
    
    Set<String> groupMembers = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", azureGroups.keySet().iterator().next().getId());
    
    assertEquals(1, groupMembers.size());
    
  }
  
  //it runs against real system
  public void atestUdelLargeOperationsFull() {
    assertEquals("memberships must be divisible by 2", 0, AZURE_MEMBERSHIPS_TO_CREATE%2);
    assertTrue("memberships must be less than equals users * groups", AZURE_MEMBERSHIPS_TO_CREATE <= (AZURE_USERS_TO_CREATE*AZURE_GROUPS_TO_CREATE));
    
    GrouperStartup.startup();
    GrouperSession grouperSession = GrouperSession.startRootSession();
    
    if (AZURE_DELETE_OBJECTS_BEFORE_TESTS) {
      realAzureDeleteUsersAndGroups();
      GrouperUtil.sleep(10000);
    }
    
    List<GrouperAzureUser> azureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure");
    int initialUserSize = GrouperUtil.length(azureUsers);

    
    String domain = GrouperLoaderConfig.retrieveConfig().propertyValueStringRequired("grouper.azureConnector.myAzure.domain");
    
    AzureProvisionerTestUtils.configureAzureProvisioner(
        new AzureProvisionerTestConfigInput().assignGroupAttributeCount(3).assignEntityAttributeCount(2).assignRealAzure(true).assignUdelUseCase(true)
        .assignDisplayNameMapping("extension").addExtraConfig("azureGroupType", "true").addExtraConfig("makeChangesToEntities", "true")
        .addExtraConfig("welcomeEmailDisabled", "true")
        .addExtraConfig("deleteMembershipsOnlyInTrackedGroups", "false")
        );
    
    Stem stem = new StemSave(grouperSession).assignName("test").save();
    
    List<Group> groups = new ArrayList<>();
    for (int i=0;i<AZURE_GROUPS_TO_CREATE;i++) {
      Group testGroup = new GroupSave(grouperSession).assignName("test:test"+i).save();
      groups.add(testGroup);
    }
    
    for (int i=0;i<AZURE_USERS_TO_CREATE;i++) {
      RegistrySubject.add(grouperSession, "Fred"+i+"@" + domain, "person", "Fred"+i+"@" + domain);
    }
    
    int membershipCount = 0;
    int userIndex = 0;
    int loopCount = 0;
    OUTER: while(true) {
      userIndex = loopCount;
      for (Group testGroup: groups) {
        
        Subject fred = SubjectFinder.findById("Fred"+userIndex+"@" + domain, true);
        if (!testGroup.hasMember(fred)) {
          testGroup.addMember(fred, false);
          membershipCount++;
          if (membershipCount >= AZURE_MEMBERSHIPS_TO_CREATE) {
            break OUTER;
          }
        }
        userIndex++;
        if (userIndex>=AZURE_USERS_TO_CREATE) {
          userIndex = 0;
        }
      }
      loopCount++;
    }
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("myAzureProvisioner");
    attributeValue.setTargetName("myAzureProvisioner");
    attributeValue.setStemScopeString("sub");
    Map<String, Object> metadataNameValues = new HashMap<String, Object>();
    metadataNameValues.put("md_grouper_azureGroupType", "security");
//    metadataNameValues.put("md_grouper_welcomeEmailDisabled", true);

    attributeValue.setMetadataNameValues(metadataNameValues);

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    GrouperProvisioningOutput grouperProvisioningOutput = null;
    GrouperProvisioner grouperProvisioner = null;
    fullProvision();
    GrouperUtil.sleep(10000);
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();

    List<GrouperAzureGroup> azureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
    assertEquals(AZURE_GROUPS_TO_CREATE, azureGroups.size());
    
    azureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure");
    assertTrue(""+azureUsers.size(), azureUsers.size() >= AZURE_USERS_TO_CREATE);

    membershipCount = 0;
    for (GrouperAzureGroup azureGroup: azureGroups) {
      Set<String> groupMembers = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", azureGroup.getId());
      membershipCount += groupMembers.size();
    }

    assertEquals(AZURE_MEMBERSHIPS_TO_CREATE, membershipCount);
    
    // now delete half the members
    membershipCount = 0;
    userIndex = 0;
    loopCount = 0;
    OUTER: while(true) {
      userIndex = loopCount;
      for (Group testGroup: groups) {
        
        Subject fred = SubjectFinder.findById("Fred"+userIndex+"@" + domain, true);
        if (testGroup.hasMember(fred)) {
          testGroup.deleteMember(fred, false);
          membershipCount++;
          if (membershipCount >= AZURE_MEMBERSHIPS_TO_CREATE/2) {
            break OUTER;
          }
        }
        userIndex++;
        if (userIndex>=AZURE_USERS_TO_CREATE) {
          userIndex = 0;
        }
      }
      loopCount++;
    }

    fullProvision();
    GrouperUtil.sleep(10000);
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();

    azureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
    assertTrue(azureGroups.size() == AZURE_GROUPS_TO_CREATE);
    
    azureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure");
    assertTrue(azureUsers.size()+"", azureUsers.size() >= AZURE_USERS_TO_CREATE);

    membershipCount = 0;
    for (GrouperAzureGroup azureGroup: azureGroups) {
      Set<String> groupMembers = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", azureGroup.getId());
      membershipCount += groupMembers.size();
    }

    assertEquals(AZURE_MEMBERSHIPS_TO_CREATE/2, membershipCount);
    
    //delete all the groups
    for (Group testGroup: groups) {
      testGroup.delete();
    }
    fullProvision();
    GrouperUtil.sleep(10000);
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();

    azureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
    assertTrue(azureGroups.size() == 0);

    azureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure");
    // maybe there are a few there but not a lot
    assertEquals(initialUserSize, azureUsers.size());

  }
  
  public void testDeleteEntityFromAzureAndThenRunProvisionerAgainFull() {
    deleteEntityFromAzureAndThenRunProvisionerAgainHelper(true, false);
  }
  
  public void testDeleteEntityFromAzureAndThenRunProvisionerAgainIncremental() {
    deleteEntityFromAzureAndThenRunProvisionerAgainHelper(false, false);
  }
  
  public void testDeleteEntityFromAzureAndThenRunProvisionerAgainFullSelectAllGroups() {
    deleteEntityFromAzureAndThenRunProvisionerAgainHelper(true, true);
  }
  
  public void testDeleteEntityFromAzureAndThenRunProvisionerAgainIncrementalSelectAllGroups() {
    deleteEntityFromAzureAndThenRunProvisionerAgainHelper(false, true);
  }
  
  public void deleteEntityFromAzureAndThenRunProvisionerAgainHelper(boolean isFull, boolean selectAllGroups) {
    
    GrouperStartup.startup();
    
    GrouperSession grouperSession = GrouperSession.startRootSession();
    String domain = GrouperLoaderConfig.retrieveConfig().propertyValueStringRequired("grouper.azureConnector.myAzure.domain");
    
    AzureProvisionerTestUtils.configureAzureProvisioner(
        new AzureProvisionerTestConfigInput().assignGroupAttributeCount(3).assignEntityAttributeCount(2)
          .assignRealAzure(false)
          .assignProvisioningStrategy("michiganAzure")
          .addExtraConfig("errorHandlingShow", "true")
          .addExtraConfig("selectAllGroups", String.valueOf(selectAllGroups))
          .addExtraConfig("errorHandlingTargetObjectDoesNotExistIsAnError", "false")
        );
    
    RegistrySubject.add(grouperSession, "Fred400", "person", "Fred400");
    Subject fred = SubjectFinder.findById("Fred400", true);
    
    boolean sleep = false;
    List<GrouperAzureGroup> grouperAzureGroups1 = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList("test:test0"), "displayName", false, new HashSet<String>());
    if (grouperAzureGroups1 != null && grouperAzureGroups1.size() > 0) {
      GrouperAzureApiCommands.deleteAzureGroups("myAzure", grouperAzureGroups1);
      sleep = true;
    }

    List<GrouperAzureUser> grouperAzureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred.getId() + "@" + domain), "userPrincipalName");
    if (GrouperUtil.length(grouperAzureUsers) == 0) {
      GrouperAzureUser grouperAzureUser = new GrouperAzureUser();
      grouperAzureUser.setUserPrincipalName(fred.getId() + "@" + domain);
      grouperAzureUser.setDisplayName("Fred400");
      grouperAzureUser.setMailNickname("Fred400");
      
      GrouperAzureApiCommands.createAzureUsers("myAzure", GrouperUtil.toList(grouperAzureUser), null);
      sleep = true;
    }
    if (sleep) {
      GrouperUtil.sleep(10000);
    }
    
    if (!isFull) {
      fullProvision();
      incrementalProvision();
    }
    if (sleep) {
      GrouperUtil.sleep(10000);
    }

    // this will create tables
    List<GrouperAzureGroup> grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(grouperSession).assignName("test:test0").save();
    
    testGroup.addMember(fred, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("myAzureProvisioner");
    attributeValue.setTargetName("myAzureProvisioner");
    attributeValue.setStemScopeString("sub");
    Map<String, Object> metadataNameValues = new HashMap<String, Object>();
    metadataNameValues.put("md_grouper_azureGroupType", "security");
//    metadataNameValues.put("md_grouper_welcomeEmailDisabled", true);

    attributeValue.setMetadataNameValues(metadataNameValues);

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    //lets sync these over
    
    grouperAzureGroups1 = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
    if (grouperAzureGroups1 != null && grouperAzureGroups1.size() > 0) {
      GrouperAzureApiCommands.deleteAzureGroups("myAzure", grouperAzureGroups1);
      GrouperUtil.sleep(10000);
    }
    
    GrouperProvisioningOutput grouperProvisioningOutput = null;
    GrouperProvisioner grouperProvisioner = null;
    if (isFull) {
      fullProvision();
    } else {
      incrementalProvision();
    }
    GrouperUtil.sleep(10000);

    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();
    
    assertTrue(1 <= grouperProvisioningOutput.getInsert());
    grouperAzureGroups1 = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
    assertEquals(1, grouperAzureGroups1.size());

    grouperAzureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred.getId() + "@" + domain), "userPrincipalName");
    assertEquals(1, grouperAzureUsers.size());

    Set<String> userIds = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", grouperAzureGroups1.get(0).getId());
    assertEquals(1, GrouperUtil.length(userIds));
    assertTrue(userIds.contains(grouperAzureUsers.get(0).getId()));
    
    
    if (isFull) {
      fullProvision();
    } else {
      incrementalProvision();
    }
    GrouperUtil.sleep(10000);

    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();
    
    assertEquals(0, grouperProvisioningOutput.getInsert());
    grouperAzureGroups1 = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
    assertEquals(1, grouperAzureGroups1.size());

    grouperAzureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred.getId() + "@" + domain), "userPrincipalName");
    assertEquals(1, grouperAzureUsers.size());

    userIds = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", grouperAzureGroups1.get(0).getId());
    assertEquals(1, GrouperUtil.length(userIds));
    assertTrue(userIds.contains(grouperAzureUsers.get(0).getId()));
    
    
    GrouperAzureApiCommands.deleteAzureUsers("myAzure", grouperAzureUsers);
    
    //now remove one of the subjects from the testGroup
    testGroup.deleteMember(fred);
    
    if (isFull) {
      fullProvision();
    } else {
      incrementalProvision();
    }
    GrouperUtil.sleep(10000);

    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();

    grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
    assertEquals(1, grouperAzureGroups1.size());
    
  }

  //need to run individually
  public void testAddManyMembershipsUncgHelperFull() {
    addManyMembershipsUncgHelper(true);
  }
  
  public void testAddManyMembershipsUncgHelperIncremental() {
    addManyMembershipsUncgHelper(false);
  }
  
  public void addManyMembershipsUncgHelper(boolean isFull) {
    
    int userCount = 650;
    
    GrouperStartup.startup();
    
    GrouperSession grouperSession = GrouperSession.startRootSession();
    String domain = GrouperLoaderConfig.retrieveConfig().propertyValueStringRequired("grouper.azureConnector.myAzure.domain");

    // assume real azure add users has been called from 5000 - 9999
    
    List<Subject> subjects = new ArrayList<Subject>();
    for (int i=5000;i<5000+userCount;i++) {

      RegistrySubject.add(grouperSession, "Fred" + i, "person", "Fred" + i);
      Subject fred = SubjectFinder.findById("Fred" + i, true);
      subjects.add(fred);
    }
    
    boolean sleep = false;

    String configId = "azureUNCGSpartan";
    AzureProvisionerTestUtils.configureAzureProvisioner(
        new AzureProvisionerTestConfigInput()
          //.assignRealAzure(true)
          .assignConfigId(configId)
          .assignProvisioningStrategy("uncgAzure")
        );
        
    azureAddUsersHelper(5000, 5000+userCount);

    List<GrouperAzureGroup> grouperAzureGroups1 = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList("test_test0"), "displayName", false, new HashSet<String>());
    if (grouperAzureGroups1 != null && grouperAzureGroups1.size() > 0) {
      GrouperAzureApiCommands.deleteAzureGroups("myAzure", grouperAzureGroups1);
      sleep = true;
    }

    if (sleep == true) {
      GrouperUtil.sleep(10000);
    }
    
    fullProvision(configId);
    incrementalProvision(configId);

    // this will create tables
    List<GrouperAzureGroup> grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(grouperSession).assignName("test:test0").save();
    
    testGroup.addMember(subjects.get(0), false);

    Group testGroup1 = new GroupSave(grouperSession).assignName("test:test1").save();
    for (Subject subject : subjects) {
      testGroup1.addMember(subject);
    }
    

    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);

    Map<String, Object> metadataNameValues = new HashMap<String, Object>();
    
    metadataNameValues.put("md_grouper_resourceProvisioningOptionsTeam", true);
    metadataNameValues.put("md_grouper_azureGroupType", "security");
//    metadataNameValues.put("md_grouper_welcomeEmailDisabled", true);

    attributeValue.setMetadataNameValues(metadataNameValues);

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, testGroup);
    
    GrouperProvisioningOutput grouperProvisioningOutput = null;
    GrouperProvisioner grouperProvisioner = null;
    if (isFull) {
      fullProvision(configId);
    } else {
      incrementalProvision(configId);
    }
    GrouperUtil.sleep(10000);

    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();
    
    assertTrue(1 <= grouperProvisioningOutput.getInsert());
    grouperAzureGroups1 = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList("test_test0"), "displayName", false, new HashSet<String>());
    assertEquals(1, grouperAzureGroups1.size());

    List<GrouperAzureUser> grouperAzureUsers = null;
    
    grouperAzureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(subjects.get(0).getId() + "@" + domain), "userPrincipalName");
    assertEquals(1, grouperAzureUsers.size());

    Set<String> userIds = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", grouperAzureGroups1.get(0).getId());
    assertEquals(1, GrouperUtil.length(userIds));
    assertTrue(userIds.contains(grouperAzureUsers.get(0).getId()));

    testGroup.addMember(testGroup1.toSubject());
    
    if (isFull) {
      fullProvision(configId);
    } else {
      incrementalProvision(configId);
    }
    GrouperUtil.sleep(10000);

    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();

    grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList("test_test0"), "displayName", false, new HashSet<String>());
    assertEquals(1, grouperAzureGroups1.size());

    grouperAzureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(subjects.get(1).getId() + "@" + domain), "userPrincipalName");
    assertEquals(1, grouperAzureUsers.size());

    userIds = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", grouperAzureGroups1.get(0).getId());
    assertEquals(userCount, GrouperUtil.length(userIds));
    assertTrue(userIds.contains(grouperAzureUsers.get(0).getId()));

  }

  /**
   * GRP-7153: when Graph returns 400 Directory_ExpiredPageToken while paging a group's members,
   * the provisioner must discard the dead cursor, restart the enumeration from page 1, and still
   * return the full membership -- instead of throwing an uncaught RuntimeException that aborts the
   * whole full-sync job.  We force paging with a small page size, provision a group with more
   * members than one page, then arm the mock to inject a one-shot expired-page-token 400 mid-walk.
   */
  public void testFullProvisionRecoversFromExpiredPageToken() {

    GrouperStartup.startup();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    AzureProvisionerTestUtils.configureAzureProvisioner(
        new AzureProvisionerTestConfigInput().assignGroupAttributeCount(3).assignEntityAttributeCount(2)
        .assignRealAzure(false).assignUdelUseCase(true)
        .assignDisplayNameMapping("extension").addExtraConfig("azureGroupType", "true").addExtraConfig("makeChangesToEntities", "true")
        .addExtraConfig("welcomeEmailDisabled", "true")
        );

    String domain = GrouperLoaderConfig.retrieveConfig().propertyValueStringRequired("grouper.azureConnector.myAzure.domain");

    // tiny page size so a 3-member group pages (page 1 issues one skiptoken for page 2)
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("azureGetMembershipPagingSize").value("2").store();
    ConfigPropertiesCascadeBase.clearCache();

    try {

      Stem stem = new StemSave(grouperSession).assignName("test").save();
      Group testGroup = new GroupSave(grouperSession).assignName("test:test0").save();

      for (int i = 0; i < 3; i++) {
        RegistrySubject.add(grouperSession, "Fred60" + i + "@" + domain, "person", "Fred60" + i + "@" + domain);
        testGroup.addMember(SubjectFinder.findById("Fred60" + i + "@" + domain, true), false);
      }

      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myAzureProvisioner");
      attributeValue.setTargetName("myAzureProvisioner");
      attributeValue.setStemScopeString("sub");
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

      // first full sync provisions the group and its 3 members into the mock target
      fullProvision();

      List<GrouperAzureGroup> grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups(
          "myAzure", Arrays.asList(testGroup.getExtension()), "displayName", false, new HashSet<String>());
      assertEquals(1, GrouperUtil.length(grouperAzureGroups));
      String azureGroupId = grouperAzureGroups.get(0).getId();

      // let the mock JVM pick up the small page size, then confirm the paged walk works with no injection
      GrouperUtil.sleep(10000);
      assertEquals(3, GrouperUtil.length(GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", azureGroupId)));

      // arm the mock to expire the page cursor once, mid-walk
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("azureMockExpireGroupMembersPageToken").value("true").store();
      ConfigPropertiesCascadeBase.clearCache();
      GrouperUtil.sleep(10000);

      // the walk now hits 400 Directory_ExpiredPageToken on page 2, discards the cursor, restarts
      // from page 1, and still returns all 3 members rather than throwing
      Set<String> userIds = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", azureGroupId);
      assertEquals(3, GrouperUtil.length(userIds));

      // and a full sync over the same group completes instead of aborting
      fullProvision();
      assertNotNull(GrouperProvisioner.retrieveInternalLastProvisioner().retrieveGrouperProvisioningOutput());

    } finally {
      // disarm so other tests in the suite are unaffected
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("azureMockExpireGroupMembersPageToken").value("false").store();
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("azureGetMembershipPagingSize").value("999").store();
      ConfigPropertiesCascadeBase.clearCache();
    }
  }

  public void udelHelper(boolean isFull) {

    GrouperStartup.startup();

    GrouperSession grouperSession = GrouperSession.startRootSession();
    String domain = GrouperLoaderConfig.retrieveConfig().propertyValueStringRequired("grouper.azureConnector.myAzure.domain");
    
   
    RegistrySubject.add(grouperSession, "Fred400@" + domain, "person", "Fred400@" + domain);
    Subject fred = SubjectFinder.findById("Fred400@" + domain, true);
    
    RegistrySubject.add(grouperSession, "Fred401@" + domain, "person", "Fred401@" + domain);
    Subject fred1 = SubjectFinder.findById("Fred401@" + domain, true);
    
    RegistrySubject.add(grouperSession, "Fred402@" + domain, "person", "Fred402@" + domain);
    Subject fred2 = SubjectFinder.findById("Fred402@" + domain, true);
    
    RegistrySubject.add(grouperSession, "Fred403@" + domain, "person", "Fred403@" + domain);
    Subject fred3 = SubjectFinder.findById("Fred403@" + domain, true);
    
    AzureProvisionerTestUtils.configureAzureProvisioner(
        new AzureProvisionerTestConfigInput().assignGroupAttributeCount(3).assignEntityAttributeCount(2)
        .assignRealAzure(false).assignUdelUseCase(true)
        .assignDisplayNameMapping("extension").addExtraConfig("azureGroupType", "true").addExtraConfig("makeChangesToEntities", "true")
        .addExtraConfig("welcomeEmailDisabled", "true")
        );
        
    if (!isFull) {
      fullProvision();
      incrementalProvision();
    }

    // this will create tables
    List<GrouperAzureGroup> grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Stem stem2 = new StemSave(grouperSession).assignName("test2").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(grouperSession).assignName("test:test0").save();
    Group testGroup2 = new GroupSave(grouperSession).assignName("test2:testGroup2").save();
    
    testGroup.addMember(fred, false);
    testGroup.addMember(fred1, false);
    
    testGroup2.addMember(fred2, false);
    testGroup2.addMember(fred3, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("myAzureProvisioner");
    attributeValue.setTargetName("myAzureProvisioner");
    attributeValue.setStemScopeString("sub");
    Map<String, Object> metadataNameValues = new HashMap<String, Object>();
    metadataNameValues.put("md_grouper_azureGroupType", "security");
//    metadataNameValues.put("md_grouper_welcomeEmailDisabled", true);

    attributeValue.setMetadataNameValues(metadataNameValues);

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    //lets sync these over
    
    List<GrouperAzureGroup> grouperAzureGroups1 = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(testGroup.getExtension()), "displayName", false, new HashSet<String>());
    if (grouperAzureGroups1 != null && grouperAzureGroups1.size() > 0) {
      GrouperAzureApiCommands.deleteAzureGroups("myAzure", grouperAzureGroups1);
      GrouperUtil.sleep(10000);
    }
    
    GrouperProvisioningOutput grouperProvisioningOutput = null;
    GrouperProvisioner grouperProvisioner = null;
    if (isFull) {
      fullProvision();
    } else {
      incrementalProvision();
    }
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();
    
    assertTrue(1 <= grouperProvisioningOutput.getInsert());
    grouperAzureGroups1 = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(testGroup.getExtension()), "displayName", false, new HashSet<String>());
    assertNotNull(grouperAzureGroups1);

    List<GrouperAzureUser> grouperAzureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred.getId()), "userPrincipalName");
    assertNotNull(grouperAzureUsers);
    assertTrue(grouperAzureUsers.size() > 0);
    List<GrouperAzureUser> grouperAzureUsers1 = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred1.getId()), "userPrincipalName");
    assertNotNull(grouperAzureUsers1);
    assertTrue(grouperAzureUsers1.size() > 0);

    Set<String> userIds = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", grouperAzureGroups1.get(0).getId());
    assertEquals(2, GrouperUtil.length(userIds));
    assertTrue(userIds.contains(grouperAzureUsers.get(0).getId()));
    assertTrue(userIds.contains(grouperAzureUsers1.get(0).getId()));
    
    assertTrue(GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningGroupWrappers()) > 0);
    
    for (ProvisioningGroupWrapper provisioningGroupWrapper: grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningGroupWrappers()) {
      assertTrue(provisioningGroupWrapper.getProvisioningStateGroup().isRecalcObject());
    }
    
    assertTrue(GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningEntityWrappers()) > 0);
    
    for (ProvisioningEntityWrapper provisioningEntityWrapper: grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningEntityWrappers()) {
      assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isRecalcObject());

    }
    
    assertTrue(GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningMembershipWrappers()) > 0);
    
    for (ProvisioningMembershipWrapper provisioningMembershipWrapper: grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningMembershipWrappers()) {
      if (isFull) {
        assertTrue(provisioningMembershipWrapper.getProvisioningStateMembership().isRecalcObject());
      }
    }
    
    GrouperAzureGroup grouperAzureGroup = grouperAzureGroups1.get(0);
    assertEquals("test0", grouperAzureGroup.getDisplayName());
    assertEquals("F", grouperAzureGroup.getResourceBehaviorOptionsAllowOnlyMembersToPostDb());
    assertEquals("F", grouperAzureGroup.getResourceBehaviorOptionsWelcomeEmailDisabledDb());
    assertEquals("F", grouperAzureGroup.getResourceProvisioningOptionsTeamDb());
    
    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "myAzureProvisioner");
    assertEquals(1, gcGrouperSync.getGroupCount().intValue());
    
    GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
    assertEquals(testGroup.getId(), gcGrouperSyncGroup.getGroupId());
    assertEquals(testGroup.getName(), gcGrouperSyncGroup.getGroupName());
    assertEquals(grouperAzureGroup.getId(), gcGrouperSyncGroup.getGroupAttributeValueCache2());
    
    
    //now remove one of the subjects from the testGroup
    testGroup.deleteMember(fred1);
    
    // now run the full sync again and the member should be deleted from mock_azure_membership also
    
    if (isFull) {
      fullProvision();
    } else {
      incrementalProvision();
    }
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();

    grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(testGroup.getExtension()), "displayName", false, new HashSet<String>());
    assertNotNull(grouperAzureGroups);
    assertTrue(grouperAzureGroups.size() > 0);
    
    grouperAzureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred.getId()), "userPrincipalName");
    assertNotNull(grouperAzureUsers);
    assertTrue(grouperAzureUsers.size() > 0);
    grouperAzureUsers1 = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred1.getId()), "userPrincipalName");
    assertNotNull(grouperAzureUsers1);
    assertEquals(0, grouperAzureUsers1.size());
    
    userIds = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", grouperAzureGroup.getId());
    assertEquals(1, GrouperUtil.length(userIds));
    assertTrue(userIds.contains(grouperAzureUsers.get(0).getId()));
    
    //now add one subject
    testGroup.addMember(fred3);
    
    // now run the full sync again
    if (isFull) {
      fullProvision();
    } else {
      incrementalProvision();
    }
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();

    grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(testGroup.getExtension()), "displayName", false, new HashSet<String>());
    assertNotNull(grouperAzureGroups);
    assertTrue(grouperAzureGroups.size() > 0);
    
    grouperAzureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred.getId()), "userPrincipalName");
    assertNotNull(grouperAzureUsers);
    assertTrue(grouperAzureUsers.size() > 0);
    grouperAzureUsers1 = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred1.getId()), "userPrincipalName");
    assertNotNull(grouperAzureUsers1);
    assertEquals(0, grouperAzureUsers1.size());
    List<GrouperAzureUser> grouperAzureUsers3 = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred3.getId()), "userPrincipalName");
    assertNotNull(grouperAzureUsers3);
    assertTrue(grouperAzureUsers3.size() > 0);

    userIds = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", grouperAzureGroup.getId());
    assertEquals(2, GrouperUtil.length(userIds));
    assertTrue(userIds.contains(grouperAzureUsers.get(0).getId()));
    assertTrue(userIds.contains(grouperAzureUsers3.get(0).getId()));

    //now delete the group and sync again
    testGroup.delete();
    
    if (isFull) {
      fullProvision();
    } else {
      incrementalProvision();
    }
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();
    
    grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(testGroup.getExtension()), "displayName", false, new HashSet<String>());
    assertTrue(grouperAzureGroups.size() == 0);
    
    grouperAzureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred.getId()), "userPrincipalName");
    assertNotNull(grouperAzureUsers);
    assertEquals(0, grouperAzureUsers.size());
    grouperAzureUsers1 = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred1.getId()), "userPrincipalName");
    assertNotNull(grouperAzureUsers1);
    assertEquals(0, grouperAzureUsers1.size());
    grouperAzureUsers3 = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred3.getId()), "userPrincipalName");
    assertNotNull(grouperAzureUsers3);
    assertEquals(0, grouperAzureUsers3.size());
    
  }
  
  public void testFullSyncAzureWhenGroupIsUnprovisioableDueToAnAttribute() {
    
    GrouperStartup.startup();
    
    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }
    
    try {
      AzureProvisionerTestUtils.configureAzureProvisioner(
          new AzureProvisionerTestConfigInput()
          .assignGroupAttributeCount(5)
          
          .addExtraConfig("targetGroupAttribute.2.showAdvancedAttribute", "true")
          .addExtraConfig("targetGroupAttribute.2.showAttributeValidation", "true")

          .addExtraConfig("targetEntityAttribute.1.showAdvancedAttribute", "true")
          .addExtraConfig("targetEntityAttribute.1.showAttributeValidation", "true")
          
          .addExtraConfig("targetGroupAttribute.2.translateFromGrouperProvisioningGroupField", "description") // group description is null
          .addExtraConfig("targetGroupAttribute.2.unprovisionableIfNull", "true") // due to group description being null, the testGroup shouldn't make it to the target
          
          .addExtraConfig("entityAttributeValueCache0translationScript", "${subject.id == 'test.subject.1' ? null : subject.getAttributeValue('email')}") // userPrincipalName is going to be null 
          .addExtraConfig("targetEntityAttribute.1.unprovisionableIfNull", "true") // due to userPrincipalName being null, the entity shouldn't make it to the target
          
          );
            
      GrouperSession grouperSession = GrouperSession.startRootSession();
      
      Stem stem = new StemSave(grouperSession).assignName("test").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
      Group testGroup2 = new GroupSave(grouperSession).assignName("test:testGroup2").assignDescription("test_group_2").save();
      
      testGroup.addMember(SubjectTestHelper.SUBJ0, false);
      testGroup.addMember(SubjectTestHelper.SUBJ1, false);

      testGroup2.addMember(SubjectTestHelper.SUBJ0, false);
      testGroup2.addMember(SubjectTestHelper.SUBJ1, false);
      
      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myAzureProvisioner");
      attributeValue.setTargetName("myAzureProvisioner");
      attributeValue.setStemScopeString("sub");
      Map<String, Object> metadataNameValues = new HashMap<String, Object>();
      metadataNameValues.put("md_grouper_allowOnlyMembersToPost", true);
      metadataNameValues.put("md_grouper_resourceProvisioningOptionsTeam", true);
      attributeValue.setMetadataNameValues(metadataNameValues);
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
      //lets sync these over
      
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_azure_group").select(int.class));
  
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      
      GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
      assertTrue(3 == grouperProvisioningOutput.getInsert());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
    } finally {
      
    }
    
  }
  
  public void testFullSyncAzureRemoveAccentedCharacters() {
    
    GrouperStartup.startup();
    
    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }
    
    try {
      AzureProvisionerTestUtils.configureAzureProvisioner(
          new AzureProvisionerTestConfigInput()
          .assignGroupAttributeCount(5)
          .addExtraConfig("removeAccentedChars", "true")
          .addExtraConfig("targetGroupAttribute.2.translateFromGrouperProvisioningGroupField", "description") // group description is null
          );
            
      GrouperSession grouperSession = GrouperSession.startRootSession();
      
      Stem stem = new StemSave(grouperSession).assignName("test").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").assignDescription("test ç").save();
      
      testGroup.addMember(SubjectTestHelper.SUBJ0, false);
      testGroup.addMember(SubjectTestHelper.SUBJ1, false);

      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myAzureProvisioner");
      attributeValue.setTargetName("myAzureProvisioner");
      attributeValue.setStemScopeString("sub");
      Map<String, Object> metadataNameValues = new HashMap<String, Object>();
      metadataNameValues.put("md_grouper_allowOnlyMembersToPost", true);
      metadataNameValues.put("md_grouper_resourceProvisioningOptionsTeam", true);
      attributeValue.setMetadataNameValues(metadataNameValues);
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
      //lets sync these over
      
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_azure_group").select(int.class));
  
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      
      GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
      assertTrue(5 == grouperProvisioningOutput.getInsert());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
      List<GrouperAzureGroup> groups = HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class);
      assertEquals("test c", groups.get(0).getMailNickname());
      
    } finally {
      
    }
    
  }
  
  public void testFullSyncAzure() {
    
    GrouperStartup.startup();
    
    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }
    
    try {
      AzureProvisionerTestUtils.configureAzureProvisioner(new AzureProvisionerTestConfigInput()
    		  .assignGroupAttributeCount(5)
    		  //.assignRealAzure(true)
    		  .addExtraConfig("loadEntitiesToGrouperTable", "true")
    		  );
            
      GrouperSession grouperSession = GrouperSession.startRootSession();
      
      Stem stem = new StemSave(grouperSession).assignName("test").save();
      Stem stem2 = new StemSave(grouperSession).assignName("test2").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
      Group testGroup2 = new GroupSave(grouperSession).assignName("test2:testGroup2").save();
      
      testGroup.addMember(SubjectTestHelper.SUBJ0, false);
      testGroup.addMember(SubjectTestHelper.SUBJ1, false);
      
      testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
      testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
      
      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myAzureProvisioner");
      attributeValue.setTargetName("myAzureProvisioner");
      attributeValue.setStemScopeString("sub");
      Map<String, Object> metadataNameValues = new HashMap<String, Object>();
      metadataNameValues.put("md_grouper_allowOnlyMembersToPost", true);
      metadataNameValues.put("md_grouper_resourceProvisioningOptionsTeam", true);
      attributeValue.setMetadataNameValues(metadataNameValues);
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
      //lets sync these over
      
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_azure_group").select(int.class));
  
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      
      GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
      assertTrue(1 <= grouperProvisioningOutput.getInsert());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      GrouperAzureGroup grouperAzureGroup = HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).get(0);
      
      assertTrue(GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningGroupWrappers()) > 0);
      
      for (ProvisioningGroupWrapper provisioningGroupWrapper: grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningGroupWrappers()) {
        assertTrue(provisioningGroupWrapper.getProvisioningStateGroup().isRecalcObject());
        assertTrue(provisioningGroupWrapper.getProvisioningStateGroup().isRecalcGroupMemberships());
      }
      
      assertTrue(GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningEntityWrappers()) > 0);
      
      for (ProvisioningEntityWrapper provisioningEntityWrapper: grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningEntityWrappers()) {
        assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isRecalcObject());
        assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isRecalcEntityMemberships());
      }
      
      assertTrue(GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningMembershipWrappers()) > 0);
      
      for (ProvisioningMembershipWrapper provisioningMembershipWrapper: grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningMembershipWrappers()) {
        assertTrue(provisioningMembershipWrapper.getProvisioningStateMembership().isRecalcObject());
      }
      
      assertEquals("test:testGroup", grouperAzureGroup.getDisplayName());
      assertEquals("T", grouperAzureGroup.getResourceBehaviorOptionsAllowOnlyMembersToPostDb());
      assertEquals("T", grouperAzureGroup.getResourceBehaviorOptionsWelcomeEmailDisabledDb());
      assertEquals("T", grouperAzureGroup.getResourceProvisioningOptionsTeamDb());
      
      GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "myAzureProvisioner");
      assertEquals(1, gcGrouperSync.getGroupCount().intValue());
      
      GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
      assertEquals(testGroup.getId(), gcGrouperSyncGroup.getGroupId());
      assertEquals(testGroup.getName(), gcGrouperSyncGroup.getGroupName());
      assertEquals(grouperAzureGroup.getId(), gcGrouperSyncGroup.getGroupAttributeValueCache2());
      
      
      //now remove one of the subjects from the testGroup
      testGroup.deleteMember(SubjectTestHelper.SUBJ1);
      
      // now run the full sync again and the member should be deleted from mock_azure_membership also
      
      grouperProvisioningOutput = fullProvision();
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
      //now add one subject
      testGroup.addMember(SubjectTestHelper.SUBJ3);
      
      // now run the full sync again
      grouperProvisioningOutput = fullProvision();
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();

      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(3, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
      //now delete the group and sync again
      testGroup.delete();
      
      grouperProvisioningOutput = fullProvision();
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(3, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
      assertEquals(0, GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("targetRetrieveAll"), 0));
      assertTrue(0 < GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("targetRetrieveAllGroups")));
      assertTrue(0 < GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("targetRetrieveAllEntities")));
      assertTrue(0 < GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("targetRetrieveAllMembershipsByGroups")));
      
    } finally {
      
    }

  }
  
  public void atestFullSyncAzureReal() {
    
    GrouperStartup.startup();
    
    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }
    
    try {
      AzureProvisionerTestUtils.configureAzureProvisioner(new AzureProvisionerTestConfigInput()
          .assignGroupAttributeCount(5)
          .assignRealAzure(true)
          .addExtraConfig("loadEntitiesToGrouperTable", "true")
          );
            
      GrouperSession grouperSession = GrouperSession.startRootSession();
      
      Stem stem = new StemSave(grouperSession).assignName("test").save();
      Stem stem2 = new StemSave(grouperSession).assignName("test2").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
      Group testGroup2 = new GroupSave(grouperSession).assignName("test2:testGroup2").save();
      
      testGroup.addMember(SubjectTestHelper.SUBJ0, false);
      testGroup.addMember(SubjectTestHelper.SUBJ1, false);
      
      testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
      testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
      
      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myAzureProvisioner");
      attributeValue.setTargetName("myAzureProvisioner");
      attributeValue.setStemScopeString("sub");
      Map<String, Object> metadataNameValues = new HashMap<String, Object>();
      metadataNameValues.put("md_grouper_allowOnlyMembersToPost", true);
      metadataNameValues.put("md_grouper_resourceProvisioningOptionsTeam", true);
      attributeValue.setMetadataNameValues(metadataNameValues);
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
      //lets sync these over
      
      GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
    } finally {
      
    }

  }
  
  public void testFullSyncAzureStartWith() {
    
    GrouperStartup.startup();
    
    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }
    try {
      AzureProvisionerTestUtils.setupAzureExternalSystem(false);
      
      AzureProvisioningStartWith startWith = new AzureProvisioningStartWith();
      
      Map<String, String> startWithSuffixToValue = new HashMap<>();
      
      startWithSuffixToValue.put("azureExternalSystemConfigId", "myAzure");
      startWithSuffixToValue.put("azurePattern", "manageGroupsManageEntities");
      startWithSuffixToValue.put("userAttributesType", "core");
      startWithSuffixToValue.put("selectAllGroups", "true");
      startWithSuffixToValue.put("groupDisplayNameAttributeValue", "name");
      startWithSuffixToValue.put("mailNicknameAttributeValue", "extension");
      startWithSuffixToValue.put("groupSearchMatchingAttribute", "displayName");
      startWithSuffixToValue.put("selectAllEntities", "true");
      startWithSuffixToValue.put("entityUserPrincipalName", "subjectId");
      startWithSuffixToValue.put("entityMailNickname", "subjectIdentifier0");
      startWithSuffixToValue.put("manageEntitiesInAzure", "true");
      startWithSuffixToValue.put("entityDisplayName", "name");
      startWithSuffixToValue.put("entitySearchMatchingAttribute", "userPrincipalName");
      startWithSuffixToValue.put("hasMetadataForAllowOnlyMembersToPost", "true");
      startWithSuffixToValue.put("hasMetadataForResourceProvisioningOptionsTeam", "true");
      
      Map<String, Object> provisionerSuffixToValue = new HashMap<>();
      
      startWith.populateProvisionerConfigurationValuesFromStartWith(startWithSuffixToValue, provisionerSuffixToValue);
      
      startWith.manipulateProvisionerConfigurationValue("myAzureProvisioner", startWithSuffixToValue, provisionerSuffixToValue);
      
      for (String key: provisionerSuffixToValue.keySet()) {
        new GrouperDbConfig().configFileName("grouper-loader.properties")
          .propertyName("provisioner.myAzureProvisioner."+key)
          .value(GrouperUtil.stringValue(provisionerSuffixToValue.get(key))).store();
      }
      
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.myAzureProvisioner.debugLog").value("true").store();
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.myAzureProvisioner.logAllObjectsVerbose").value("true").store();
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.myAzureProvisioner.logCommandsAlways").value("true").store();
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.myAzureProvisioner.subjectSourcesToProvision").value("jdbc").store();

      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("otherJob.provisioner_full_myAzureProvisioner.class").value(GrouperProvisioningFullSyncJob.class.getName()).store();
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("otherJob.provisioner_full_myAzureProvisioner.quartzCron").value("9 59 23 31 12 ? 2099").store();
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("otherJob.provisioner_full_myAzureProvisioner.provisionerConfigId").value("myAzureProvisioner").store();
            
      GrouperSession grouperSession = GrouperSession.startRootSession();
      
      Stem stem = new StemSave(grouperSession).assignName("test").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup1").save();
      
      testGroup.addMember(SubjectTestHelper.SUBJ0, false);
      testGroup.addMember(SubjectTestHelper.SUBJ1, false);
      
      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myAzureProvisioner");
      attributeValue.setTargetName("myAzureProvisioner");
      attributeValue.setStemScopeString("sub");
      Map<String, Object> metadataNameValues = new HashMap<String, Object>();
      metadataNameValues.put("md_grouper_allowOnlyMembersToPost", true);
      metadataNameValues.put("md_grouper_resourceProvisioningOptionsTeam", true);
      attributeValue.setMetadataNameValues(metadataNameValues);
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
      //lets sync these over
      
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_azure_group").select(int.class));
  
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      
      GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
      List<GrouperAzureGroup> azureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
     
      assertTrue(1 <= grouperProvisioningOutput.getInsert());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      GrouperAzureGroup grouperAzureGroup = HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).get(0);
      
      assertEquals("test:testGroup1", grouperAzureGroup.getDisplayName());
      assertEquals("T", grouperAzureGroup.getResourceBehaviorOptionsAllowOnlyMembersToPostDb());
      assertEquals("T", grouperAzureGroup.getResourceProvisioningOptionsTeamDb());
      
      GrouperProvisioner provisioner = GrouperProvisioner.retrieveProvisioner("myAzureProvisioner");
      provisioner.initialize(GrouperProvisioningType.diagnostics);
      GrouperProvisioningDiagnosticsContainer grouperProvisioningDiagnosticsContainer = provisioner.retrieveGrouperProvisioningDiagnosticsContainer();
      grouperProvisioningDiagnosticsContainer.getGrouperProvisioningDiagnosticsSettings().setDiagnosticsGroupName("test:testGroup2");
      grouperProvisioningDiagnosticsContainer.getGrouperProvisioningDiagnosticsSettings().setDiagnosticsSubjectIdOrIdentifier("test.subject.4");
      grouperProvisioningDiagnosticsContainer.getGrouperProvisioningDiagnosticsSettings().setDiagnosticsMembershipInsert(true);
      grouperProvisioningDiagnosticsContainer.getGrouperProvisioningDiagnosticsSettings().setDiagnosticsGroupInsert(true);
      grouperProvisioningDiagnosticsContainer.getGrouperProvisioningDiagnosticsSettings().setDiagnosticsEntityInsert(true);
      grouperProvisioningDiagnosticsContainer.getGrouperProvisioningDiagnosticsSettings().setDiagnosticsGroupsAllSelect(true);
      grouperProvisioningOutput = provisioner.provision(GrouperProvisioningType.diagnostics);
      assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
      validateNoErrors(grouperProvisioningDiagnosticsContainer);
      
    } finally {
      
    }
    
  }
  
  private void validateNoErrors(GrouperProvisioningDiagnosticsContainer grouperProvisioningDiagnosticsContainer) {
    String[] lines = grouperProvisioningDiagnosticsContainer.getReportFinal().split("\n"); 
    List<String> errorLines = new ArrayList<String>();
    for (String line : lines) {
      if (line.contains("'red'") || line.contains("Error:")) {
        errorLines.add(line);
      }
    }
    
    if (errorLines.size() > 0) {
      fail("There are " + errorLines.size() + " errors in report: " + errorLines);
    }
  }
  
  public void testFullSyncAzureWithOwners() {
    
    GrouperStartup.startup();
    
    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }
    try {
      AzureProvisionerTestUtils.configureAzureProvisioner(new AzureProvisionerTestConfigInput()
          .assignGroupAttributeCount(6));
            
      GrouperSession grouperSession = GrouperSession.startRootSession();
      
      Stem stem = new StemSave(grouperSession).assignName("test").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup1").save();
      
      testGroup.addMember(SubjectTestHelper.SUBJ0, false);
      testGroup.addMember(SubjectTestHelper.SUBJ1, false);
      
      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myAzureProvisioner");
      attributeValue.setTargetName("myAzureProvisioner");
      attributeValue.setStemScopeString("sub");
      Map<String, Object> metadataNameValues = new HashMap<String, Object>();
      metadataNameValues.put("md_grouper_allowOnlyMembersToPost", true);
      metadataNameValues.put("md_grouper_resourceProvisioningOptionsTeam", true);
      attributeValue.setMetadataNameValues(metadataNameValues);
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
      //lets sync these over
      
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_azure_group").select(int.class));
  
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      
      GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
      List<GrouperAzureGroup> azureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
     
      assertTrue(1 <= grouperProvisioningOutput.getInsert());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      GrouperAzureGroup grouperAzureGroup = HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).get(0);
      
      assertEquals("test:testGroup1", grouperAzureGroup.getDisplayName());
      assertEquals("T", grouperAzureGroup.getResourceBehaviorOptionsAllowOnlyMembersToPostDb());
      assertEquals("T", grouperAzureGroup.getResourceBehaviorOptionsWelcomeEmailDisabledDb());
      assertEquals("T", grouperAzureGroup.getResourceProvisioningOptionsTeamDb());
      
      Set<String> ownersSet = grouperAzureGroup.getOwners();
      
      assertTrue(ownersSet.contains("https://example.com/1"));
      assertTrue(ownersSet.contains("https://example.com/2"));
      assertTrue(ownersSet.contains("https://example.com/3"));
      
    } finally {
      
    }

  }
  

  public void testFullSyncAzureNonEditableUsers() {
    
    GrouperStartup.startup();
    
    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }
    
    try {
      AzureProvisionerTestUtils.configureAzureProvisioner(
          new AzureProvisionerTestConfigInput().assignGroupAttributeCount(5));
      
      // this will create tables
      List<GrouperAzureGroup> grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
      
      GrouperSession grouperSession = GrouperSession.startRootSession();
      
      Stem stem = new StemSave(grouperSession).assignName("test").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
      
      testGroup.addMember(SubjectTestHelper.SUBJ0, false);
      testGroup.addMember(SubjectTestHelper.SUBJ1, false);
      
      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myAzureProvisioner");
      attributeValue.setTargetName("myAzureProvisioner");
      attributeValue.setStemScopeString("sub");
      Map<String, Object> metadataNameValues = new HashMap<String, Object>();
      metadataNameValues.put("md_grouper_allowOnlyMembersToPost", true);
      metadataNameValues.put("md_grouper_resourceProvisioningOptionsTeam", true);
      attributeValue.setMetadataNameValues(metadataNameValues);
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
      //lets sync these over
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_azure_group").select(int.class));
  
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      
      GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
      assertTrue(1 <= grouperProvisioningOutput.getInsert());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      GrouperAzureGroup grouperAzureGroup = HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).get(0);
      
      assertTrue(GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningGroupWrappers()) > 0);
      
      for (ProvisioningGroupWrapper provisioningGroupWrapper: grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningGroupWrappers()) {
        assertTrue(provisioningGroupWrapper.getProvisioningStateGroup().isRecalcObject());
        
        // ? should this be here?
        assertTrue(provisioningGroupWrapper.getProvisioningStateGroup().isRecalcGroupMemberships());
      }
      
      assertTrue(GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningEntityWrappers()) > 0);
      
      for (ProvisioningEntityWrapper provisioningEntityWrapper: grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningEntityWrappers()) {
        assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isRecalcObject());
        // ? should this be here?
        assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isRecalcEntityMemberships());
      }
      
      assertTrue(GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningMembershipWrappers()) > 0);
      
      for (ProvisioningMembershipWrapper provisioningMembershipWrapper: grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningMembershipWrappers()) {
        assertTrue(provisioningMembershipWrapper.getProvisioningStateMembership().isRecalcObject());
      }
      
      assertEquals("test:testGroup", grouperAzureGroup.getDisplayName());
      assertEquals("T", grouperAzureGroup.getResourceBehaviorOptionsAllowOnlyMembersToPostDb());
      assertEquals("T", grouperAzureGroup.getResourceBehaviorOptionsWelcomeEmailDisabledDb());
      assertEquals("T", grouperAzureGroup.getResourceProvisioningOptionsTeamDb());
      
      GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "myAzureProvisioner");
      assertEquals(1, gcGrouperSync.getGroupCount().intValue());
      
      GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
      assertEquals(testGroup.getId(), gcGrouperSyncGroup.getGroupId());
      assertEquals(testGroup.getName(), gcGrouperSyncGroup.getGroupName());
      assertEquals(grouperAzureGroup.getId(), gcGrouperSyncGroup.getGroupAttributeValueCache2());
      
      //now remove one of the subjects from the testGroup
      testGroup.deleteMember(SubjectTestHelper.SUBJ1);
      
      // now run the full sync again and the member should be deleted from mock_azure_membership also
      grouperProvisioningOutput = fullProvision();
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
      //now add one subject
      testGroup.addMember(SubjectTestHelper.SUBJ3);
      
      // now run the full sync again
      grouperProvisioningOutput = fullProvision();
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(3, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
      // now edit the group
      testGroup = new GroupSave().assignUuid(testGroup.getUuid()).assignDisplayExtension("newDisplayExtension").assignReplaceAllSettings(false).save();
      
      grouperProvisioningOutput = fullProvision();
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(3, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
      GrouperAzureGroup azureGroup = HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).get(0);
      
      //now delete the group and sync again
//      testGroup.delete();
//      
//      grouperProvisioningOutput = fullProvision();
//      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
//      
//      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
//      assertEquals(3, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
//      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
    } finally {
      
    }
    
  }
  
  public void testFullSyncAzureWithOwnersWithMetadata() {
    
    GrouperStartup.startup();
    
    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }
    try {
      AzureProvisionerTestUtils.configureAzureProvisioner(new AzureProvisionerTestConfigInput()
          .assignGroupAttributeCount(5).addExtraConfig("groupOwners", "true"));
            
      GrouperSession grouperSession = GrouperSession.startRootSession();
      
      Stem stem = new StemSave(grouperSession).assignName("test").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
      
      testGroup.addMember(SubjectTestHelper.SUBJ0, false);
      testGroup.addMember(SubjectTestHelper.SUBJ1, false);
      
      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myAzureProvisioner");
      attributeValue.setTargetName("myAzureProvisioner");
      attributeValue.setStemScopeString("sub");
      Map<String, Object> metadataNameValues = new HashMap<String, Object>();
      metadataNameValues.put("md_grouper_allowOnlyMembersToPost", true);
      metadataNameValues.put("md_grouper_resourceProvisioningOptionsTeam", true);
      metadataNameValues.put("md_grouper_groupOwners", "https://a,https://b,https://c");
      attributeValue.setMetadataNameValues(metadataNameValues);
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
      //lets sync these over
      
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_azure_group").select(int.class));
  
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      
      GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
     
      assertTrue(1 <= grouperProvisioningOutput.getInsert());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      GrouperAzureGroup grouperAzureGroup = HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).get(0);
      
      assertEquals("test:testGroup", grouperAzureGroup.getDisplayName());
      assertEquals("T", grouperAzureGroup.getResourceBehaviorOptionsAllowOnlyMembersToPostDb());
      assertEquals("T", grouperAzureGroup.getResourceBehaviorOptionsWelcomeEmailDisabledDb());
      assertEquals("T", grouperAzureGroup.getResourceProvisioningOptionsTeamDb());
      
      Set<String> ownersSet = grouperAzureGroup.getOwners();
      
      assertTrue(ownersSet.contains("https://a"));
      assertTrue(ownersSet.contains("https://b"));
      assertTrue(ownersSet.contains("https://c"));
      
    } finally {
      
    }

  }
  
  public void testFullSyncAzureExternal() {
    GrouperStartup.startup();
    
    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }
    
    try {
      GrouperSession grouperSession = GrouperSession.startRootSession();
      
      RegistrySubject.add(grouperSession, "Fred@erviveksachdevagrouperoutlo.onmicrosoft.com", "person", "Fred@erviveksachdevagrouperoutlo.onmicrosoft.com");
      Subject fred = SubjectFinder.findById("Fred@erviveksachdevagrouperoutlo.onmicrosoft.com", true);
      
//      RegistrySubject.add(grouperSession, "Fred1@erviveksachdevagrouperoutlo.onmicrosoft.com", "person", "Fred1@erviveksachdevagrouperoutlo.onmicrosoft.com");
//      Subject fred1 = SubjectFinder.findById("Fred1@erviveksachdevagrouperoutlo.onmicrosoft.com", true);
//      
      RegistrySubject.add(grouperSession, "Fred2@erviveksachdevagrouperoutlo.onmicrosoft.com", "person", "Fred2@erviveksachdevagrouperoutlo.onmicrosoft.com");
      Subject fred2 = SubjectFinder.findById("Fred2@erviveksachdevagrouperoutlo.onmicrosoft.com", true);
//      
//      RegistrySubject.add(grouperSession, "Fred3@erviveksachdevagrouperoutlo.onmicrosoft.com", "person", "Fred3@erviveksachdevagrouperoutlo.onmicrosoft.com");
//      Subject fred3 = SubjectFinder.findById("Fred3@erviveksachdevagrouperoutlo.onmicrosoft.com", true);
      
      
      List<Subject> subjects = new ArrayList<>();
      
      for (int i=0; i<900; i++) {
        RegistrySubject.add(grouperSession, "Chris"+i+"@erviveksachdevagrouperoutlo.onmicrosoft.com", "person", "Chris"+i+"@erviveksachdevagrouperoutlo.onmicrosoft.com");
        Subject fred1 = SubjectFinder.findById("Chris"+i+"@erviveksachdevagrouperoutlo.onmicrosoft.com", true);
        subjects.add(fred1);
      }
      
      AzureProvisionerTestUtils.configureAzureProvisioner(
          new AzureProvisionerTestConfigInput()
          .assignRealAzure(false)
          .assignGroupAttributeCount(5));
      
      // this will create tables
      List<GrouperAzureGroup> grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
  
      Stem stem = new StemSave(grouperSession).assignName("test").save();
      Stem stem2 = new StemSave(grouperSession).assignName("test2").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
      Group testGroup2 = new GroupSave(grouperSession).assignName("test2:testGroup2").save();
      
      for (Subject subj: subjects) {
        testGroup.addMember(subj, false);
      }
      
      testGroup.addMember(fred, false);
//      testGroup.addMember(fred1, false);
      
//      testGroup2.addMember(fred2, false);
//      testGroup2.addMember(fred3, false);
      
//      testGroup.addMember(SubjectTestHelper.SUBJ0, false);
//      testGroup.addMember(SubjectTestHelper.SUBJ1, false);
//      
//      testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
//      testGroup2.addMember(SubjectTestHelper.SUBJ3, false);

      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myAzureProvisioner");
      attributeValue.setTargetName("myAzureProvisioner");
      attributeValue.setStemScopeString("sub");
      Map<String, Object> metadataNameValues = new HashMap<String, Object>();
      metadataNameValues.put("md_grouper_allowOnlyMembersToPost", true);
      metadataNameValues.put("md_grouper_resourceProvisioningOptionsTeam", true);
      attributeValue.setMetadataNameValues(metadataNameValues);
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
      //lets sync these over
      
//      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_azure_group").select(int.class));
//  
//      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      
      GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
//      assertTrue(1 <= grouperProvisioningOutput.getInsert());
//      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
//      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
//      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
//      GrouperAzureGroup grouperAzureGroup = HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).get(0);
//      
//      assertTrue(GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningGroupWrappers()) > 0);
//      
//      for (ProvisioningGroupWrapper provisioningGroupWrapper: grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningGroupWrappers()) {
//        assertTrue(provisioningGroupWrapper.isRecalcObject());
//        // ? should this be here?
//        assertTrue(provisioningGroupWrapper.isRecalcGroupMemberships());
//      }
//      
//      assertTrue(GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningEntityWrappers()) > 0);
      
//      for (ProvisioningEntityWrapper provisioningEntityWrapper: grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningEntityWrappers()) {
//        assertTrue(provisioningEntityWrapper.isRecalcObject());
//
//        // ? should this be here?
//        assertTrue(provisioningEntityWrapper.isRecalcEntityMemberships());
//      }
//      
//      assertTrue(GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningMembershipWrappers()) > 0);
//      
//      for (ProvisioningMembershipWrapper provisioningMembershipWrapper: grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningMembershipWrappers()) {
//        assertTrue(provisioningMembershipWrapper.isRecalcObject());
//      }
//      
//      assertEquals("test:testGroup", grouperAzureGroup.getDisplayName());
//      assertEquals("T", grouperAzureGroup.getResourceBehaviorOptionsAllowOnlyMembersToPostDb());
//      assertEquals("T", grouperAzureGroup.getResourceBehaviorOptionsWelcomeEmailDisabledDb());
//      assertEquals("T", grouperAzureGroup.getResourceProvisioningOptionsTeamDb());
//      
//      GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "myAzureProvisioner");
//      assertEquals(1, gcGrouperSync.getGroupCount().intValue());
//      
//      GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
//      assertEquals(testGroup.getId(), gcGrouperSyncGroup.getGroupId());
//      assertEquals(testGroup.getName(), gcGrouperSyncGroup.getGroupName());
//      assertEquals(grouperAzureGroup.getId(), gcGrouperSyncGroup.getGroupAttributeValueCache2());
      
      
      //now remove one of the subjects from the testGroup
      testGroup.deleteMember(fred);
      
      // now run the full sync again and the member should be deleted from mock_azure_membership also
      
      grouperProvisioningOutput = fullProvision();
//      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
//      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
//      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
//      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
      //now add one subject
      testGroup.addMember(fred2);
      
      // now run the full sync again
//      grouperProvisioningOutput = fullProvision();
//      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();

//      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
//      assertEquals(3, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
//      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
      //now delete the group and sync again
      testGroup.delete();
//      
      grouperProvisioningOutput = fullProvision();
//      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
//      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
//      assertEquals(3, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
//      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
    } finally {
      
    }


  }
  
  public void testFullSyncAzureDisplayName() {
    
    GrouperStartup.startup();
    
    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }
    
    try {
      AzureProvisionerTestUtils.configureAzureProvisioner(
          new AzureProvisionerTestConfigInput().assignGroupAttributeCount(5).assignDisplayNameMapping("displayName")
          .addExtraConfig("allowOnlyMembersToPost", "true")
          .addExtraConfig("resourceProvisioningOptionsTeam", "true"));
      
      // this will create tables
      List<GrouperAzureGroup> grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
  
      
      GrouperSession grouperSession = GrouperSession.startRootSession();
      
      Stem stem = new StemSave(grouperSession).assignName("test").save();
      Stem stem2 = new StemSave(grouperSession).assignName("test2").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
      Group testGroup2 = new GroupSave(grouperSession).assignName("test2:testGroup2").save();
      
      testGroup.addMember(SubjectTestHelper.SUBJ0, false);
      testGroup.addMember(SubjectTestHelper.SUBJ1, false);
      
      testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
      testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
      
      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myAzureProvisioner");
      attributeValue.setTargetName("myAzureProvisioner");
      attributeValue.setStemScopeString("sub");
      Map<String, Object> metadataNameValues = new HashMap<String, Object>();
      metadataNameValues.put("md_grouper_allowOnlyMembersToPost", true);
      metadataNameValues.put("md_grouper_resourceProvisioningOptionsTeam", true);
      attributeValue.setMetadataNameValues(metadataNameValues);
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
      //lets sync these over
      
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_azure_group").select(int.class));
  
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      
      GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
      assertTrue(1 <= grouperProvisioningOutput.getInsert());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      GrouperAzureGroup grouperAzureGroup = HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).get(0);
      
      assertTrue(GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningGroupWrappers()) > 0);
      
      for (ProvisioningGroupWrapper provisioningGroupWrapper: grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningGroupWrappers()) {
        assertTrue(provisioningGroupWrapper.getProvisioningStateGroup().isRecalcObject());
        
        // ? should this be here?
        assertTrue(provisioningGroupWrapper.getProvisioningStateGroup().isRecalcGroupMemberships());
      }
      
      assertTrue(GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningEntityWrappers()) > 0);
      
      for (ProvisioningEntityWrapper provisioningEntityWrapper: grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningEntityWrappers()) {
        assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isRecalcObject());
        // ? should this be here?
        assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isRecalcEntityMemberships());
      }
      
      assertTrue(GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningMembershipWrappers()) > 0);
      
      for (ProvisioningMembershipWrapper provisioningMembershipWrapper: grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningMembershipWrappers()) {
        assertTrue(provisioningMembershipWrapper.getProvisioningStateMembership().isRecalcObject());
      }
      
      assertEquals("test:testGroup", grouperAzureGroup.getDisplayName());
      assertEquals("T", grouperAzureGroup.getResourceBehaviorOptionsAllowOnlyMembersToPostDb());
      assertEquals("T", grouperAzureGroup.getResourceBehaviorOptionsWelcomeEmailDisabledDb());
      assertEquals("T", grouperAzureGroup.getResourceProvisioningOptionsTeamDb());
      
      GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "myAzureProvisioner");
      assertEquals(1, gcGrouperSync.getGroupCount().intValue());
      
      GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
      assertEquals(testGroup.getId(), gcGrouperSyncGroup.getGroupId());
      assertEquals(testGroup.getName(), gcGrouperSyncGroup.getGroupName());
      assertEquals(grouperAzureGroup.getId(), gcGrouperSyncGroup.getGroupAttributeValueCache2());
      
      
      //now remove one of the subjects from the testGroup
      testGroup.deleteMember(SubjectTestHelper.SUBJ1);
      
      // now run the full sync again and the member should be deleted from mock_azure_membership also
      grouperProvisioningOutput = fullProvision();
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
      //now add one subject
      testGroup.addMember(SubjectTestHelper.SUBJ3);
      
      // now run the full sync again
      grouperProvisioningOutput = fullProvision();
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(3, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
      // now edit the group
      testGroup = new GroupSave().assignUuid(testGroup.getUuid()).assignDisplayExtension("newDisplayExtension").assignReplaceAllSettings(false).save();
      
      grouperProvisioningOutput = fullProvision();
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(3, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
      GrouperAzureGroup azureGroup = HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).get(0);
      assertEquals("test:newDisplayExtension", azureGroup.getDisplayName());
      
      //now delete the group and sync again
      testGroup.delete();
      
      grouperProvisioningOutput = fullProvision();
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(3, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
    } finally {
      
    }

  }
  
  public void testIncrementalSyncAzure() {
    
    if (!tomcatRunTests()) {
      return;
    }

    
    AzureProvisionerTestUtils.configureAzureProvisioner(
       new AzureProvisionerTestConfigInput());

    GrouperStartup.startup();
    

    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }
    
    try {
      // this will create tables
      List<GrouperAzureGroup> grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
  
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_azure_group").select(int.class));
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      
      fullProvision();
      
      incrementalProvision();
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      GrouperProvisioningOutput grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput(); 

      GrouperSession grouperSession = GrouperSession.startRootSession();
      
      Stem stem = new StemSave(grouperSession).assignName("test").save();
      Stem stem2 = new StemSave(grouperSession).assignName("test2").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
      Group testGroup2 = new GroupSave(grouperSession).assignName("test2:testGroup2").save();
      
      testGroup.addMember(SubjectTestHelper.SUBJ0, false);
      testGroup.addMember(SubjectTestHelper.SUBJ1, false);
      
      testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
      testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
      
      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myAzureProvisioner");
      attributeValue.setTargetName("myAzureProvisioner");
      attributeValue.setStemScopeString("sub");
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_azure_group").select(int.class));
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      
      incrementalProvision();
      
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
      //now remove one of the subjects from the testGroup
      testGroup.deleteMember(SubjectTestHelper.SUBJ1);

      incrementalProvision();
      
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
      testGroup.addMember(SubjectTestHelper.SUBJ3);
      incrementalProvision();
      
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(3, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
      //now delete the group and sync again
      testGroup.delete();
      incrementalProvision();
      
      //assertEquals(1, grouperProvisioningOutput.getDelete());
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(3, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
    } finally {
//      tomcatStop();
//      if (commandLineExec != null) {
//        GrouperUtil.threadJoin(commandLineExec.getThread());
//      }
    }
    
  }
  
  public void testFullSyncAzureGroupType() {
    
    GrouperStartup.startup();
    
    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }
    
    try {
      AzureProvisionerTestUtils.configureAzureProvisioner(
          new AzureProvisionerTestConfigInput().assignGroupAttributeCount(5)
            .addExtraConfig("azureGroupType", "true")
            .addExtraConfig("allowOnlyMembersToPost", "true")
            .addExtraConfig("assignableToRole", "true")
            .addExtraConfig("resourceProvisioningOptionsTeam", "true"));
      
      // this will create tables
      List<GrouperAzureGroup> grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
  
      GrouperSession grouperSession = GrouperSession.startRootSession();
      
      Stem stem = new StemSave(grouperSession).assignName("test").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
      
      testGroup.addMember(SubjectTestHelper.SUBJ0, false);
      testGroup.addMember(SubjectTestHelper.SUBJ1, false);
      
      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myAzureProvisioner");
      attributeValue.setTargetName("myAzureProvisioner");
      attributeValue.setStemScopeString("sub");
      Map<String, Object> metadataNameValues = new HashMap<String, Object>();
      metadataNameValues.put("md_grouper_allowOnlyMembersToPost", true);
      metadataNameValues.put("md_grouper_resourceProvisioningOptionsTeam", true);
      metadataNameValues.put("md_grouper_azureGroupType", "security");
      metadataNameValues.put("md_grouper_assignableToRole", true);
      attributeValue.setMetadataNameValues(metadataNameValues);
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
      //lets sync these over
      
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_azure_group").select(int.class));
  
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      
      GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      assertTrue(1 <= grouperProvisioningOutput.getInsert());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      GrouperAzureGroup grouperAzureGroup = HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).get(0);
      
      assertTrue(GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningGroupWrappers()) > 0);
      
      for (ProvisioningGroupWrapper provisioningGroupWrapper: grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningGroupWrappers()) {
        assertTrue(provisioningGroupWrapper.getProvisioningStateGroup().isRecalcObject());
        // ? should this be here?
        assertTrue(provisioningGroupWrapper.getProvisioningStateGroup().isRecalcGroupMemberships());
      }
      
      assertTrue(GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningEntityWrappers()) > 0);
      
      for (ProvisioningEntityWrapper provisioningEntityWrapper: grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningEntityWrappers()) {
        assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isRecalcObject());
        // ? should this be here?
        assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isRecalcEntityMemberships());
      }
      
      assertTrue(GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningMembershipWrappers()) > 0);
      
      for (ProvisioningMembershipWrapper provisioningMembershipWrapper: grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningMembershipWrappers()) {
        assertTrue(provisioningMembershipWrapper.getProvisioningStateMembership().isRecalcObject());
      }
      
      assertEquals("test:testGroup", grouperAzureGroup.getDisplayName());
      assertEquals("T", grouperAzureGroup.getResourceBehaviorOptionsAllowOnlyMembersToPostDb());
      assertEquals("T", grouperAzureGroup.getResourceBehaviorOptionsWelcomeEmailDisabledDb());
      assertEquals("T", grouperAzureGroup.getResourceProvisioningOptionsTeamDb());
      
      assertTrue(grouperAzureGroup.isSecurityEnabled());
      assertFalse(grouperAzureGroup.isMailEnabled());
      assertFalse(grouperAzureGroup.isGroupTypeUnified());
      assertFalse(grouperAzureGroup.isGroupTypeDynamic());
      assertTrue(grouperAzureGroup.isAssignableToRole());
      
    } finally {
      
    }

  }

  //need to run individually
  public void testFullSyncAzureDontSelectAll() {
    
    GrouperStartup.startup();
    
    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }
    
    try {
      AzureProvisionerTestUtils.configureAzureProvisioner(new AzureProvisionerTestConfigInput()
          .assignGroupAttributeCount(5)
          .addExtraConfig("selectAllGroups", "false")
          .addExtraConfig("selectAllEntities", "false")
          );
      
      // this will create tables
      List<GrouperAzureGroup> grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
  
      GrouperSession grouperSession = GrouperSession.startRootSession();
      
      Stem stem = new StemSave(grouperSession).assignName("test").save();
      Stem stem2 = new StemSave(grouperSession).assignName("test2").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
      Group testGroup2 = new GroupSave(grouperSession).assignName("test2:testGroup2").save();
      
      testGroup.addMember(SubjectTestHelper.SUBJ0, false);
      testGroup.addMember(SubjectTestHelper.SUBJ1, false);
      
      testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
      testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
      
      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myAzureProvisioner");
      attributeValue.setTargetName("myAzureProvisioner");
      attributeValue.setStemScopeString("sub");
      Map<String, Object> metadataNameValues = new HashMap<String, Object>();
      metadataNameValues.put("md_grouper_allowOnlyMembersToPost", true);
      metadataNameValues.put("md_grouper_resourceProvisioningOptionsTeam", true);
      attributeValue.setMetadataNameValues(metadataNameValues);
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
      //lets sync these over
      
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_azure_group").select(int.class));
  
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      
      GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
      assertTrue(1 <= grouperProvisioningOutput.getInsert());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      GrouperAzureGroup grouperAzureGroup = HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).get(0);
      
      assertTrue(GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningGroupWrappers()) > 0);
      
      for (ProvisioningGroupWrapper provisioningGroupWrapper: grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningGroupWrappers()) {
        assertTrue(provisioningGroupWrapper.getProvisioningStateGroup().isRecalcObject());
        // ? should this be here?
        assertTrue(provisioningGroupWrapper.getProvisioningStateGroup().isRecalcGroupMemberships());
      }
      
      assertTrue(GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningEntityWrappers()) > 0);
      
      for (ProvisioningEntityWrapper provisioningEntityWrapper: grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningEntityWrappers()) {
        assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isRecalcObject());
  
        // ? should this be here?
        assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isRecalcEntityMemberships());
      }
      
      assertTrue(GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningMembershipWrappers()) > 0);
      
      for (ProvisioningMembershipWrapper provisioningMembershipWrapper: grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningMembershipWrappers()) {
        assertTrue(provisioningMembershipWrapper.getProvisioningStateMembership().isRecalcObject());
      }
      
      assertEquals("test:testGroup", grouperAzureGroup.getDisplayName());
      assertEquals("T", grouperAzureGroup.getResourceBehaviorOptionsAllowOnlyMembersToPostDb());
      assertEquals("T", grouperAzureGroup.getResourceBehaviorOptionsWelcomeEmailDisabledDb());
      assertEquals("T", grouperAzureGroup.getResourceProvisioningOptionsTeamDb());
      
      GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "myAzureProvisioner");
      assertEquals(1, gcGrouperSync.getGroupCount().intValue());
      
      GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
      assertEquals(testGroup.getId(), gcGrouperSyncGroup.getGroupId());
      assertEquals(testGroup.getName(), gcGrouperSyncGroup.getGroupName());
      assertEquals(grouperAzureGroup.getId(), gcGrouperSyncGroup.getGroupAttributeValueCache2());
      
      
      //now remove one of the subjects from the testGroup
      testGroup.deleteMember(SubjectTestHelper.SUBJ1);
      
      // now run the full sync again and the member should be deleted from mock_azure_membership also
      
      grouperProvisioningOutput = fullProvision();
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
      //now add one subject
      testGroup.addMember(SubjectTestHelper.SUBJ3);
      
      // now run the full sync again
      grouperProvisioningOutput = fullProvision();
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
  
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(3, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
      //now delete the group and sync again
      testGroup.delete();
      
      grouperProvisioningOutput = fullProvision();
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      assertEquals(3, HibernateSession.byHqlStatic().createQuery("from GrouperAzureUser").list(GrouperAzureUser.class).size());
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureMembership").list(GrouperAzureMembership.class).size());
      
      assertEquals(0, GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("targetRetrieveAll"), 0));
      assertEquals(0, GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("targetRetrieveAllGroups"), 0));
      assertEquals(0, GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("targetRetrieveAllEntities"), 0));
      assertEquals(0, GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("targetRetrieveAllMemberships"), 0));

    } finally {
      
    }
  
  }

  public void testAddUserNotExistMichiganIncremental() {
    
    addUserNotExistMichiganHelper(false);
    
  }

  public void addUserNotExistMichiganHelper(boolean isFull) {
            
      GrouperStartup.startup();
      
      GrouperSession grouperSession = GrouperSession.startRootSession();
      String domain = GrouperLoaderConfig.retrieveConfig().propertyValueStringRequired("grouper.azureConnector.myAzure.domain");
  
      int userCount = 1;
      
      // assume real azure add users has been called from 5000 - 9999
      
      List<Subject> subjects = new ArrayList<Subject>();
      for (int i=5000;i<5000 + userCount;i++) {
  
        RegistrySubject.add(grouperSession, "Fred" + i, "person", "Fred" + i);
        Subject fred = SubjectFinder.findById("Fred" + i, true);
        subjects.add(fred);
      }
      
      boolean sleep = false;
  
      String configId = "AZURE_AD";
      AzureProvisionerTestUtils.configureAzureProvisioner(
          new AzureProvisionerTestConfigInput()
            //.assignRealAzure(true)
            .assignConfigId(configId)
            .assignProvisioningStrategy("michiganAzure")
            .addExtraConfig("scoreConvertToFullSyncThreshold", "500"));
            
      String azureGroupDisplayName = "test:test0";
      List<GrouperAzureGroup> grouperAzureGroups1 = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(azureGroupDisplayName), "displayName", false, new HashSet<String>());
      if (grouperAzureGroups1 != null && grouperAzureGroups1.size() > 0) {
        GrouperAzureApiCommands.deleteAzureGroups("myAzure", grouperAzureGroups1);
        sleep = true;
      }
  
      if (sleep == true) {
        GrouperUtil.sleep(10000);
      }
      
      fullProvision(configId);
      incrementalProvision(configId);
  
      // this will create tables
      List<GrouperAzureGroup> grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
  
      Stem stem = new StemSave(grouperSession).assignName("test").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(grouperSession).assignName("test:test0").save();
      
      testGroup.addMember(subjects.get(0), false);
  
      Group testGroup1 = new GroupSave(grouperSession).assignName("test:test1").save();
      for (Subject subject : subjects) {
        testGroup1.addMember(subject);
      }
      
      Member member = MemberFinder.findBySubject(grouperSession, subjects.get(0), true);
  
      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision(configId);
      attributeValue.setTargetName(configId);
  
      Map<String, Object> metadataNameValues = new HashMap<String, Object>();
      
      metadataNameValues.put("md_grouper_resourceProvisioningOptionsTeam", true);
      metadataNameValues.put("md_grouper_azureGroupType", "security");
      // metadataNameValues.put("md_grouper_welcomeEmailDisabled", true);
  
      attributeValue.setMetadataNameValues(metadataNameValues);
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, testGroup);
      
      GrouperProvisioningOutput grouperProvisioningOutput = null;
      GrouperProvisioner grouperProvisioner = null;

      if (isFull) {
        fullProvision(configId);
      } else {
        incrementalProvision(configId);
      }
      GrouperUtil.sleep(10000);

      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();
      
      assertTrue(1 <= grouperProvisioningOutput.getInsert());
      grouperAzureGroups1 = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(azureGroupDisplayName), "displayName", false, new HashSet<String>());
      assertEquals(1, grouperAzureGroups1.size());
  
      List<GrouperAzureUser> grouperAzureUsers = null;
      
      grouperAzureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(subjects.get(0).getId() + "@" + domain), "userPrincipalName");
      assertEquals(0, grouperAzureUsers.size());
      
      GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
      assertEquals(1, gcGrouperSync.getGroupCount().intValue());

      GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
      

//      // few of them have errors
//      for (int i=0;i<5;i++) {
//        if (isFull) {
//          fullProvision(configId);
//        } else {
//          incrementalProvision(configId);
//        }
//        
//        grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
//        grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();
//        
//        assertEquals(0, grouperProvisioningOutput.getInsert());
//        grouperAzureGroups1 = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(azureGroupDisplayName), "displayName");
//        assertEquals(1, grouperAzureGroups1.size());
//    
//        grouperAzureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(subjects.get(0).getId() + "@" + domain), "userPrincipalName");
//        assertEquals(0, grouperAzureUsers.size());
//
//      }  
      
      // add user
      azureAddUsersHelper(5000, 5001);
      GrouperUtil.sleep(10000);

      if (isFull) {
        fullProvision(configId);
      } else {
        incrementalProvision(configId);
      }
      
      
      GrouperUtil.sleep(10000);
  
      Set<String> userIds = null;
      
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();

      Map<String, Object> debugMap = grouperProvisioner.getDebugMap();
      assertEquals(1, GrouperUtil.intValue(debugMap.get("addErrorsToQueue")));
      
      gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
      assertEquals(1, gcGrouperSync.getGroupCount().intValue());

      ProvisioningGroupWrapper provisioningGroupWrapper = grouperProvisioner.retrieveGrouperProvisioningDataIndex().getGroupUuidToProvisioningGroupWrapper().get(testGroup.getId());
      assertFalse(provisioningGroupWrapper.getProvisioningStateGroup().isRecalcObject());
      assertFalse(provisioningGroupWrapper.getProvisioningStateGroup().isRecalcGroupMemberships());

      ProvisioningEntityWrapper provisioningEntityWrapper = grouperProvisioner.retrieveGrouperProvisioningDataIndex().getMemberUuidToProvisioningEntityWrapper().get(member.getId());
      assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isRecalcObject());
      assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isRecalcEntityMemberships());
      
      grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(azureGroupDisplayName), "displayName", false, new HashSet<String>());
      assertEquals(1, grouperAzureGroups1.size());

      grouperAzureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(subjects.get(0).getId() + "@" + domain), "userPrincipalName");
      assertEquals(1, grouperAzureUsers.size());

      userIds = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", grouperAzureGroups1.get(0).getId());
      assertEquals(userCount, GrouperUtil.length(userIds));
      assertTrue(userIds.contains(grouperAzureUsers.get(0).getId()));

    }

  /**
   * A membership add that keeps failing because the entity link cache holds a stale target id
   * (e.g. the target account was recreated with a new id out of band) must not retry forever with
   * the same stale data.  addErrorsToQueue should recalc the errored membership's entity so the
   * link cache is refreshed and the membership retry succeeds.
   */
  public void testStaleEntityCacheMembershipErrorRetriesEntityIncremental() {

    GrouperStartup.startup();

    GrouperSession grouperSession = GrouperSession.startRootSession();
    String domain = GrouperLoaderConfig.retrieveConfig().propertyValueStringRequired("grouper.azureConnector.myAzure.domain");

    RegistrySubject.add(grouperSession, "Fred5000", "person", "Fred5000");
    Subject fred = SubjectFinder.findById("Fred5000", true);

    String configId = "AZURE_AD";
    AzureProvisionerTestUtils.configureAzureProvisioner(
        new AzureProvisionerTestConfigInput()
          .assignConfigId(configId)
          .assignProvisioningStrategy("michiganAzure")
          .addExtraConfig("scoreConvertToFullSyncThreshold", "500"));

    String azureGroupDisplayName = "test:test0";
    List<GrouperAzureGroup> existingAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(azureGroupDisplayName), "displayName", false, new HashSet<String>());
    if (existingAzureGroups != null && existingAzureGroups.size() > 0) {
      GrouperAzureApiCommands.deleteAzureGroups("myAzure", existingAzureGroups);
    }

    fullProvision(configId);
    incrementalProvision(configId);

    // the target user exists up front, so the entity links cleanly on the full sync below (no member error);
    // only the membership add will later fail due to the stale link cache
    azureAddUsersHelper(5000, 5001);

    new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:test0").save();
    testGroup.addMember(fred, false);
    Member member = MemberFinder.findBySubject(grouperSession, fred, true);

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);
    Map<String, Object> metadataNameValues = new HashMap<String, Object>();
    metadataNameValues.put("md_grouper_resourceProvisioningOptionsTeam", true);
    metadataNameValues.put("md_grouper_azureGroupType", "security");
    attributeValue.setMetadataNameValues(metadataNameValues);
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, testGroup);

    // full sync: group, user and membership are all in the target and the entity link cache holds the current target user id
    fullProvision(configId);

    List<GrouperAzureGroup> azureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(azureGroupDisplayName), "displayName", false, new HashSet<String>());
    assertEquals(1, azureGroups.size());
    String azureGroupId = azureGroups.get(0).getId();

    List<GrouperAzureUser> azureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred.getId() + "@" + domain), "userPrincipalName");
    assertEquals(1, azureUsers.size());
    String staleUserId = azureUsers.get(0).getId();

    Set<String> memberIds = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", azureGroupId);
    assertTrue(memberIds.contains(staleUserId));

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    GcGrouperSyncMember gcGrouperSyncMember = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member.getId());
    // entityAttributeValueCache0 is the cached target id (michiganAzure entityAttributeValueCache0 = target "id")
    assertEquals(staleUserId, gcGrouperSyncMember.getEntityAttributeValueCache0());
    assertNull(gcGrouperSyncMember.getErrorCode());

    // ---- simulate an out-of-band target recreate: drop the membership, delete the user, then recreate
    //      the user with the SAME userPrincipalName but a NEW id, so the cached target id is now stale ----
    new GcDbAccess().connectionName("grouper").sql("delete from mock_azure_membership where user_id = ?").addBindVar(staleUserId).executeSql();
    GrouperAzureApiCommands.deleteAzureUsers("myAzure", azureUsers);

    azureAddUsersHelper(5000, 5001);
    List<GrouperAzureUser> recreatedAzureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred.getId() + "@" + domain), "userPrincipalName");
    assertEquals(1, recreatedAzureUsers.size());
    String freshUserId = recreatedAzureUsers.get(0).getId();
    assertFalse(staleUserId.equals(freshUserId));

    // ---- simulate the state left by a previous incremental that failed to add the membership: the
    //      membership carries an error and is not in the target, but the member sync object is clean
    //      (still "in target" with the stale link cache), so nothing would recalc the entity on its own ----
    GcGrouperSyncMembership gcGrouperSyncMembership = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup.getId(), member.getId());
    gcGrouperSyncMembership.setInTarget(false);
    gcGrouperSyncMembership.setErrorCode(GcGrouperSyncErrorCode.ERR);
    gcGrouperSyncMembership.setErrorMessage("could not add membership");
    gcGrouperSyncMembership.setErrorTimestamp(new Timestamp(System.currentTimeMillis()));
    gcGrouperSync.getGcGrouperSyncMembershipDao().internal_membershipStore(gcGrouperSyncMembership);

    // ---- run incremental with NO grouper changes: addErrorsToQueue picks up the errored membership and
    //      (with the fix) also recalcs its entity so the stale link cache is refreshed before the retry ----
    incrementalProvision(configId, true, true, true);

    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    Map<String, Object> debugMap = grouperProvisioner.getDebugMap();
    assertTrue(GrouperUtil.intValue(debugMap.get("addErrorsToQueue"), 0) > 0);

    // the entity was forced to recalc off the membership error
    ProvisioningEntityWrapper provisioningEntityWrapper = grouperProvisioner.retrieveGrouperProvisioningDataIndex().getMemberUuidToProvisioningEntityWrapper().get(member.getId());
    assertNotNull(provisioningEntityWrapper);
    assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isRecalcObject());

    // the stale link cache was refreshed to the recreated target user id
    gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    gcGrouperSyncMember = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member.getId());
    assertEquals(freshUserId, gcGrouperSyncMember.getEntityAttributeValueCache0());

    // membership add now succeeded against the fresh id, and the membership error is cleared
    memberIds = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", azureGroupId);
    assertTrue(memberIds.contains(freshUserId));

    gcGrouperSyncMembership = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup.getId(), member.getId());
    assertTrue("T".equals(gcGrouperSyncMembership.getInTargetDb()));
    assertNull(gcGrouperSyncMembership.getErrorCode());
  }

  /**
   * assign a michiganAzure (security team) provisioning attribute to a group so it is provisioned to configId
   */
  private static void assignMichiganAzureProvisioning(String configId, Group group) {
    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);
    Map<String, Object> metadataNameValues = new HashMap<String, Object>();
    metadataNameValues.put("md_grouper_resourceProvisioningOptionsTeam", true);
    metadataNameValues.put("md_grouper_azureGroupType", "security");
    attributeValue.setMetadataNameValues(metadataNameValues);
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, group);
  }

  /**
   * GRP-7052: when a user's target id changes (the target account is recreated out of band with a
   * new id), incremental must recalc and re-send ALL of that user's memberships to the recreated
   * target object rather than waiting for a full sync.
   *
   * <p>The user is in two groups.  We simulate the state left by a prior incremental in which only
   * the test:test0 membership failed to add (it carries an error); the test:test1 membership is still
   * "in target" with no error.  On the next incremental the error path recalcs the entity, which
   * re-retrieves the target user and detects the stale->fresh target id.  The GRP-7050 behavior alone
   * would only retry the errored test:test0 membership; the GRP-7052 fix additionally marks the
   * entity's memberships for recalc, so the NON-errored test:test1 membership is ALSO re-sent to the
   * recreated user.  The fix-specific assertion is that test:test1 contains the fresh user id.
   */
  public void testEntityTargetIdChangeReSendsAllMembershipsIncremental() {

    GrouperStartup.startup();

    GrouperSession grouperSession = GrouperSession.startRootSession();
    String domain = GrouperLoaderConfig.retrieveConfig().propertyValueStringRequired("grouper.azureConnector.myAzure.domain");

    RegistrySubject.add(grouperSession, "Fred5052", "person", "Fred5052");
    Subject fred = SubjectFinder.findById("Fred5052", true);

    String configId = "AZURE_AD";
    AzureProvisionerTestUtils.configureAzureProvisioner(
        new AzureProvisionerTestConfigInput()
          .assignConfigId(configId)
          .assignProvisioningStrategy("michiganAzure")
          .addExtraConfig("scoreConvertToFullSyncThreshold", "500"));

    List<GrouperAzureGroup> existingAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList("test:test0", "test:test1"), "displayName", false, new HashSet<String>());
    if (existingAzureGroups != null && existingAzureGroups.size() > 0) {
      GrouperAzureApiCommands.deleteAzureGroups("myAzure", existingAzureGroups);
    }

    fullProvision(configId);
    incrementalProvision(configId);

    // pre-create the target user so the entity links cleanly on the full sync below (no member error)
    azureAddUsersHelper(5052, 5053);

    new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:test0").save();
    Group testGroup2 = new GroupSave(grouperSession).assignName("test:test1").save();
    testGroup.addMember(fred, false);
    testGroup2.addMember(fred, false);
    Member member = MemberFinder.findBySubject(grouperSession, fred, true);

    assignMichiganAzureProvisioning(configId, testGroup);
    assignMichiganAzureProvisioning(configId, testGroup2);

    // full sync: both groups, the user, and both memberships are all in the target;
    // the entity link cache holds the current target user id
    fullProvision(configId);

    List<GrouperAzureGroup> azureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList("test:test0", "test:test1"), "displayName", false, new HashSet<String>());
    assertEquals(2, azureGroups.size());
    String testGroup0AzureId = null;
    String testGroup1AzureId = null;
    for (GrouperAzureGroup azureGroup : azureGroups) {
      if ("test:test0".equals(azureGroup.getDisplayName())) {
        testGroup0AzureId = azureGroup.getId();
      } else if ("test:test1".equals(azureGroup.getDisplayName())) {
        testGroup1AzureId = azureGroup.getId();
      }
    }
    assertNotNull(testGroup0AzureId);
    assertNotNull(testGroup1AzureId);

    List<GrouperAzureUser> azureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred.getId() + "@" + domain), "userPrincipalName");
    assertEquals(1, azureUsers.size());
    String staleUserId = azureUsers.get(0).getId();

    assertTrue(GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", testGroup0AzureId).contains(staleUserId));
    assertTrue(GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", testGroup1AzureId).contains(staleUserId));

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    GcGrouperSyncMember gcGrouperSyncMember = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member.getId());
    // entityAttributeValueCache0 is the cached target id (michiganAzure entityAttributeValueCache0 = target "id")
    assertEquals(staleUserId, gcGrouperSyncMember.getEntityAttributeValueCache0());

    // ---- out-of-band target recreate: drop BOTH membership target rows, delete the user, then recreate
    //      the user with the SAME userPrincipalName but a NEW id, so the cached target id is now stale ----
    new GcDbAccess().connectionName("grouper").sql("delete from mock_azure_membership where user_id = ?").addBindVar(staleUserId).executeSql();
    GrouperAzureApiCommands.deleteAzureUsers("myAzure", azureUsers);

    azureAddUsersHelper(5052, 5053);
    List<GrouperAzureUser> recreatedAzureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred.getId() + "@" + domain), "userPrincipalName");
    assertEquals(1, recreatedAzureUsers.size());
    String freshUserId = recreatedAzureUsers.get(0).getId();
    assertFalse(staleUserId.equals(freshUserId));

    // ---- simulate the state left by a previous incremental that failed to add ONLY the test:test0
    //      membership: it carries an error and is not in the target, while test:test1 is still "in
    //      target" with no error.  The member sync object is clean (stale link cache), so only the
    //      membership error will recalc the entity this run. ----
    GcGrouperSyncMembership erroredMembership = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup.getId(), member.getId());
    erroredMembership.setInTarget(false);
    erroredMembership.setErrorCode(GcGrouperSyncErrorCode.ERR);
    erroredMembership.setErrorMessage("could not add membership");
    erroredMembership.setErrorTimestamp(new Timestamp(System.currentTimeMillis()));
    gcGrouperSync.getGcGrouperSyncMembershipDao().internal_membershipStore(erroredMembership);

    incrementalProvision(configId, true, true, true);

    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    Map<String, Object> debugMap = grouperProvisioner.getDebugMap();
    assertTrue(GrouperUtil.intValue(debugMap.get("addErrorsToQueue"), 0) > 0);

    ProvisioningEntityWrapper provisioningEntityWrapper = grouperProvisioner.retrieveGrouperProvisioningDataIndex().getMemberUuidToProvisioningEntityWrapper().get(member.getId());
    assertNotNull(provisioningEntityWrapper);
    assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isRecalcObject());
    // the target id changed on re-link, so the entity's memberships were marked for recalc (the fix)
    assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isRecalcEntityMemberships());

    // the stale link cache was refreshed to the recreated target user id
    gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    gcGrouperSyncMember = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member.getId());
    assertEquals(freshUserId, gcGrouperSyncMember.getEntityAttributeValueCache0());

    // the errored test:test0 membership was re-sent (GRP-7050 behavior)
    assertTrue(GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", testGroup0AzureId).contains(freshUserId));

    // KEY (GRP-7052): the NON-errored test:test1 membership was ALSO re-sent to the recreated user
    // because the target id changed -- without the fix it would stay "in target" and never reach the
    // new object until a full sync.
    assertTrue("non-errored membership must be re-sent after the target id change",
        GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", testGroup1AzureId).contains(freshUserId));
  }

  /**
   * GRP-7052 (group side): when a group's target id changes (the target group is recreated out of
   * band with a new id), incremental must re-send ALL of that group's memberships to the recreated
   * target group.
   *
   * <p>The group has two members.  We simulate the state left by a prior incremental in which only
   * one member's membership failed to add (it carries an error); the other membership is still "in
   * target" with no error.  On the next incremental the error path recalcs the group, which
   * re-retrieves the target group and detects the stale->fresh target id.  The GRP-7050 behavior
   * alone would only retry the errored membership; the GRP-7052 fix additionally marks the group's
   * memberships for recalc, so the NON-errored membership is ALSO re-sent to the recreated group.
   * The fix-specific assertion is that the recreated group contains the non-errored member.
   */
  public void testGroupTargetIdChangeReSendsAllMembershipsIncremental() {

    GrouperStartup.startup();

    GrouperSession grouperSession = GrouperSession.startRootSession();
    String domain = GrouperLoaderConfig.retrieveConfig().propertyValueStringRequired("grouper.azureConnector.myAzure.domain");

    RegistrySubject.add(grouperSession, "Fred5053", "person", "Fred5053");
    RegistrySubject.add(grouperSession, "Fred5054", "person", "Fred5054");
    Subject fred1 = SubjectFinder.findById("Fred5053", true);
    Subject fred2 = SubjectFinder.findById("Fred5054", true);

    String configId = "AZURE_AD";
    AzureProvisionerTestUtils.configureAzureProvisioner(
        new AzureProvisionerTestConfigInput()
          .assignConfigId(configId)
          .assignProvisioningStrategy("michiganAzure")
          .addExtraConfig("scoreConvertToFullSyncThreshold", "500"));

    String azureGroupDisplayName = "test:test0";
    List<GrouperAzureGroup> existingAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(azureGroupDisplayName), "displayName", false, new HashSet<String>());
    if (existingAzureGroups != null && existingAzureGroups.size() > 0) {
      GrouperAzureApiCommands.deleteAzureGroups("myAzure", existingAzureGroups);
    }

    fullProvision(configId);
    incrementalProvision(configId);

    // pre-create the target users so they link cleanly (only the group target id will change)
    azureAddUsersHelper(5053, 5055);

    new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:test0").save();
    testGroup.addMember(fred1, false);
    testGroup.addMember(fred2, false);
    Member member1 = MemberFinder.findBySubject(grouperSession, fred1, true);
    Member member2 = MemberFinder.findBySubject(grouperSession, fred2, true);

    assignMichiganAzureProvisioning(configId, testGroup);

    fullProvision(configId);

    List<GrouperAzureGroup> azureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(azureGroupDisplayName), "displayName", false, new HashSet<String>());
    assertEquals(1, azureGroups.size());
    String staleGroupId = azureGroups.get(0).getId();

    List<GrouperAzureUser> azureUsers1 = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred1.getId() + "@" + domain), "userPrincipalName");
    List<GrouperAzureUser> azureUsers2 = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred2.getId() + "@" + domain), "userPrincipalName");
    assertEquals(1, azureUsers1.size());
    assertEquals(1, azureUsers2.size());
    String user1Id = azureUsers1.get(0).getId();
    String user2Id = azureUsers2.get(0).getId();

    Set<String> staleMembers = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", staleGroupId);
    assertTrue(staleMembers.contains(user1Id));
    assertTrue(staleMembers.contains(user2Id));

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
    // groupAttributeValueCache0 is the cached target id (michiganAzure groupAttributeValueCache0 = target "id")
    assertEquals(staleGroupId, gcGrouperSyncGroup.getGroupAttributeValueCache0());

    // ---- out-of-band target recreate: drop both memberships, delete the group, then recreate the
    //      group with the SAME displayName but a NEW id, so the cached target group id is now stale ----
    new GcDbAccess().connectionName("grouper").sql("delete from mock_azure_membership where group_id = ?").addBindVar(staleGroupId).executeSql();
    GrouperAzureApiCommands.deleteAzureGroups("myAzure", azureGroups);

    Map<GrouperAzureGroup, Set<String>> groupToFieldNamesToInsert = new HashMap<GrouperAzureGroup, Set<String>>();
    GrouperAzureGroup recreatedGroup = new GrouperAzureGroup();
    recreatedGroup.setDisplayName(azureGroupDisplayName);
    recreatedGroup.setMailNickname("test_test0");
    groupToFieldNamesToInsert.put(recreatedGroup, null);
    GrouperAzureApiCommands.createAzureGroups("myAzure", groupToFieldNamesToInsert);

    List<GrouperAzureGroup> recreatedAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(azureGroupDisplayName), "displayName", false, new HashSet<String>());
    assertEquals(1, recreatedAzureGroups.size());
    String freshGroupId = recreatedAzureGroups.get(0).getId();
    assertFalse(staleGroupId.equals(freshGroupId));

    // ---- simulate the state left by a previous incremental that failed to add ONLY fred1's membership:
    //      it carries an error and is not in the target, while fred2's is still "in target" with no
    //      error.  The group sync object is clean (stale link cache), so only the membership error will
    //      recalc the group this run. ----
    GcGrouperSyncMembership erroredMembership = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup.getId(), member1.getId());
    erroredMembership.setInTarget(false);
    erroredMembership.setErrorCode(GcGrouperSyncErrorCode.ERR);
    erroredMembership.setErrorMessage("could not add membership");
    erroredMembership.setErrorTimestamp(new Timestamp(System.currentTimeMillis()));
    gcGrouperSync.getGcGrouperSyncMembershipDao().internal_membershipStore(erroredMembership);

    incrementalProvision(configId, true, true, true);

    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    Map<String, Object> debugMap = grouperProvisioner.getDebugMap();
    assertTrue(GrouperUtil.intValue(debugMap.get("addErrorsToQueue"), 0) > 0);

    ProvisioningGroupWrapper provisioningGroupWrapper = grouperProvisioner.retrieveGrouperProvisioningDataIndex().getGroupUuidToProvisioningGroupWrapper().get(testGroup.getId());
    assertNotNull(provisioningGroupWrapper);
    assertTrue(provisioningGroupWrapper.getProvisioningStateGroup().isRecalcObject());
    // the target id changed on re-link, so the group's memberships were marked for recalc (the fix)
    assertTrue(provisioningGroupWrapper.getProvisioningStateGroup().isRecalcGroupMemberships());

    // the stale link cache was refreshed to the recreated target group id
    gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
    assertEquals(freshGroupId, gcGrouperSyncGroup.getGroupAttributeValueCache0());

    Set<String> freshMembers = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", freshGroupId);
    // the errored membership was re-sent (GRP-7050 behavior)
    assertTrue(freshMembers.contains(user1Id));
    // KEY (GRP-7052): the NON-errored membership was ALSO re-sent to the recreated group because the
    // target id changed -- without the fix it would stay "in target" and never reach the new group
    // until a full sync.
    assertTrue("non-errored membership must be re-sent after the target id change",
        freshMembers.contains(user2Id));
  }

  /**
   * GRP-7052 characterization (entity, pure recreate, no triggering event): recreating the target
   * user with a new id and running incremental with NO grouper change does NOT proactively refresh
   * the link cache or re-send memberships.  Incremental only re-retrieves a non-recalc entity's link
   * when its cache is BLANK (retrieveIncrementalNonRecalcTargetEntitiesThatNeedLinks), so a
   * stale-but-present id is not detected until something recalcs the entity.  This documents the gap:
   * the fix helps once the object is recalc'd, but a bare recreate still waits for a full sync.
   */
  public void testEntityTargetIdChangePureRecreateNotDetectedIncremental() {

    GrouperStartup.startup();

    GrouperSession grouperSession = GrouperSession.startRootSession();
    String domain = GrouperLoaderConfig.retrieveConfig().propertyValueStringRequired("grouper.azureConnector.myAzure.domain");

    RegistrySubject.add(grouperSession, "Fred5054", "person", "Fred5054");
    Subject fred = SubjectFinder.findById("Fred5054", true);

    String configId = "AZURE_AD";
    AzureProvisionerTestUtils.configureAzureProvisioner(
        new AzureProvisionerTestConfigInput()
          .assignConfigId(configId)
          .assignProvisioningStrategy("michiganAzure")
          .addExtraConfig("scoreConvertToFullSyncThreshold", "500"));

    String azureGroupDisplayName = "test:test0";
    List<GrouperAzureGroup> existingAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(azureGroupDisplayName), "displayName", false, new HashSet<String>());
    if (existingAzureGroups != null && existingAzureGroups.size() > 0) {
      GrouperAzureApiCommands.deleteAzureGroups("myAzure", existingAzureGroups);
    }

    fullProvision(configId);
    incrementalProvision(configId);

    azureAddUsersHelper(5054, 5055);

    new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:test0").save();
    testGroup.addMember(fred, false);
    Member member = MemberFinder.findBySubject(grouperSession, fred, true);

    assignMichiganAzureProvisioning(configId, testGroup);

    fullProvision(configId);

    List<GrouperAzureGroup> azureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(azureGroupDisplayName), "displayName", false, new HashSet<String>());
    assertEquals(1, azureGroups.size());
    String testGroup0AzureId = azureGroups.get(0).getId();

    List<GrouperAzureUser> azureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred.getId() + "@" + domain), "userPrincipalName");
    assertEquals(1, azureUsers.size());
    String staleUserId = azureUsers.get(0).getId();

    // recreate the target user with a new id, but generate NO grouper change / event
    new GcDbAccess().connectionName("grouper").sql("delete from mock_azure_membership where user_id = ?").addBindVar(staleUserId).executeSql();
    GrouperAzureApiCommands.deleteAzureUsers("myAzure", azureUsers);
    azureAddUsersHelper(5054, 5055);
    List<GrouperAzureUser> recreatedAzureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred.getId() + "@" + domain), "userPrincipalName");
    String freshUserId = recreatedAzureUsers.get(0).getId();
    assertFalse(staleUserId.equals(freshUserId));

    incrementalProvision(configId);

    // current behavior: with no event to recalc the entity, the stale cache is NOT refreshed...
    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    GcGrouperSyncMember gcGrouperSyncMember = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member.getId());
    assertEquals("bare recreate is not proactively detected; cache stays stale", staleUserId, gcGrouperSyncMember.getEntityAttributeValueCache0());

    // ...and the membership is NOT re-sent to the recreated target user
    assertFalse("bare recreate does not re-send memberships until the entity is recalc'd",
        GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", testGroup0AzureId).contains(freshUserId));
  }

  /**
   * GRP-7052 characterization (group, pure recreate, no triggering event): recreating the target
   * group with a new id and running incremental with NO grouper change does NOT proactively refresh
   * the group link cache or re-send memberships.  Mirrors
   * {@link #testEntityTargetIdChangePureRecreateNotDetectedIncremental} for groups.
   */
  public void testGroupTargetIdChangePureRecreateNotDetectedIncremental() {

    GrouperStartup.startup();

    GrouperSession grouperSession = GrouperSession.startRootSession();
    String domain = GrouperLoaderConfig.retrieveConfig().propertyValueStringRequired("grouper.azureConnector.myAzure.domain");

    RegistrySubject.add(grouperSession, "Fred5055", "person", "Fred5055");
    Subject fred = SubjectFinder.findById("Fred5055", true);

    String configId = "AZURE_AD";
    AzureProvisionerTestUtils.configureAzureProvisioner(
        new AzureProvisionerTestConfigInput()
          .assignConfigId(configId)
          .assignProvisioningStrategy("michiganAzure")
          .addExtraConfig("scoreConvertToFullSyncThreshold", "500"));

    String azureGroupDisplayName = "test:test0";
    List<GrouperAzureGroup> existingAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(azureGroupDisplayName), "displayName", false, new HashSet<String>());
    if (existingAzureGroups != null && existingAzureGroups.size() > 0) {
      GrouperAzureApiCommands.deleteAzureGroups("myAzure", existingAzureGroups);
    }

    fullProvision(configId);
    incrementalProvision(configId);

    azureAddUsersHelper(5055, 5056);

    new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:test0").save();
    testGroup.addMember(fred, false);

    assignMichiganAzureProvisioning(configId, testGroup);

    fullProvision(configId);

    List<GrouperAzureGroup> azureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(azureGroupDisplayName), "displayName", false, new HashSet<String>());
    assertEquals(1, azureGroups.size());
    String staleGroupId = azureGroups.get(0).getId();

    List<GrouperAzureUser> azureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred.getId() + "@" + domain), "userPrincipalName");
    assertEquals(1, azureUsers.size());
    String userId = azureUsers.get(0).getId();

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
    assertEquals(staleGroupId, gcGrouperSyncGroup.getGroupAttributeValueCache0());

    // recreate the target group with a new id, but generate NO grouper change / event
    new GcDbAccess().connectionName("grouper").sql("delete from mock_azure_membership where group_id = ?").addBindVar(staleGroupId).executeSql();
    GrouperAzureApiCommands.deleteAzureGroups("myAzure", azureGroups);
    Map<GrouperAzureGroup, Set<String>> groupToFieldNamesToInsert = new HashMap<GrouperAzureGroup, Set<String>>();
    GrouperAzureGroup recreatedGroup = new GrouperAzureGroup();
    recreatedGroup.setDisplayName(azureGroupDisplayName);
    recreatedGroup.setMailNickname("test_test0");
    groupToFieldNamesToInsert.put(recreatedGroup, null);
    GrouperAzureApiCommands.createAzureGroups("myAzure", groupToFieldNamesToInsert);
    List<GrouperAzureGroup> recreatedAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(azureGroupDisplayName), "displayName", false, new HashSet<String>());
    String freshGroupId = recreatedAzureGroups.get(0).getId();
    assertFalse(staleGroupId.equals(freshGroupId));

    incrementalProvision(configId);

    // current behavior: with no event to recalc the group, the stale cache is NOT refreshed...
    gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
    assertEquals("bare recreate is not proactively detected; cache stays stale", staleGroupId, gcGrouperSyncGroup.getGroupAttributeValueCache0());

    // ...and the membership is NOT re-sent to the recreated target group
    assertFalse("bare recreate does not re-send memberships until the group is recalc'd",
        GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", freshGroupId).contains(userId));
  }

  public void testDeleteGroupMichiganFull() {
    deleteGroupMichiganHelper(true);
  }

  public void testDeleteGroupMichiganIncremental() {
    deleteGroupMichiganHelper(false);
  }

  public void deleteGroupMichiganHelper(boolean isFull) {
    
    GrouperStartup.startup();
    
    GrouperSession grouperSession = GrouperSession.startRootSession();
    String domain = GrouperLoaderConfig.retrieveConfig().propertyValueStringRequired("grouper.azureConnector.myAzure.domain");

    int userCount = 3;
    
    // assume real azure add users has been called from 5000 - 9999
    
    List<Subject> subjects = new ArrayList<Subject>();
    for (int i=5000;i<5000 + userCount;i++) {

      RegistrySubject.add(grouperSession, "Fred" + i, "person", "Fred" + i);
      Subject fred = SubjectFinder.findById("Fred" + i, true);
      subjects.add(fred);
    }
    
    boolean sleep = false;

    String configId = "AZURE_AD";
    AzureProvisionerTestUtils.configureAzureProvisioner(
        new AzureProvisionerTestConfigInput()
          //.assignRealAzure(true)
          .assignConfigId(configId)
          .assignProvisioningStrategy("michiganAzure")
        );
          
    String azureGroupDisplayName0 = "test:test0";
    String azureGroupDisplayName1 = "test:test1";
    List<GrouperAzureGroup> grouperAzureGroups0 = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(azureGroupDisplayName0), "displayName", false, new HashSet<String>());
    if (grouperAzureGroups0 != null && grouperAzureGroups0.size() > 0) {
      GrouperAzureApiCommands.deleteAzureGroups("myAzure", grouperAzureGroups0);
      sleep = true;
    }
    List<GrouperAzureGroup> grouperAzureGroups1 = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(azureGroupDisplayName1), "displayName", false, new HashSet<String>());
    if (grouperAzureGroups1 != null && grouperAzureGroups1.size() > 0) {
      GrouperAzureApiCommands.deleteAzureGroups("myAzure", grouperAzureGroups1);
      sleep = true;
    }

    if (sleep == true) {
      GrouperUtil.sleep(10000);
    }
    
    fullProvision(configId);
    incrementalProvision(configId);

    // this will create tables
    GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    
    // mark some folders to provision
    Group testGroup0 = new GroupSave(grouperSession).assignName("test:test0").save();
    testGroup0.addMember(subjects.get(0), false);

    Group testGroup1 = new GroupSave(grouperSession).assignName("test:test1").save();
    testGroup1.addMember(subjects.get(1));
    
    Group testGroup2 = new GroupSave(grouperSession).assignName("test:test2").save();
    testGroup2.addMember(subjects.get(2));
    
    Member member0 = MemberFinder.findBySubject(grouperSession, subjects.get(0), true);
    Member member1 = MemberFinder.findBySubject(grouperSession, subjects.get(1), true);
    Member member2 = MemberFinder.findBySubject(grouperSession, subjects.get(2), true);

    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);

    Map<String, Object> metadataNameValues = new HashMap<String, Object>();
    
    metadataNameValues.put("md_grouper_resourceProvisioningOptionsTeam", true);
    metadataNameValues.put("md_grouper_azureGroupType", "security");
    // metadataNameValues.put("md_grouper_welcomeEmailDisabled", true);

    attributeValue.setMetadataNameValues(metadataNameValues);

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, testGroup0);
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, testGroup1);
    
    GrouperProvisioningOutput grouperProvisioningOutput = null;
    GrouperProvisioner grouperProvisioner = null;

    // add user
    azureAddUsersHelper(5000, 5000 + userCount);
    GrouperUtil.sleep(2000);

    if (isFull) {
      fullProvision(configId);
    } else {
      incrementalProvision(configId);
    }
    
    GrouperUtil.sleep(2000);

    Set<String> userIds = null;
    
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();

    grouperAzureGroups0 = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(azureGroupDisplayName0), "displayName", false, new HashSet<String>());
    assertEquals(1, grouperAzureGroups0.size());

    grouperAzureGroups1 = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(azureGroupDisplayName1), "displayName", false, new HashSet<String>());
    assertEquals(1, grouperAzureGroups1.size());

    List<GrouperAzureUser> grouperAzureUsers0 = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(subjects.get(0).getId() + "@" + domain), "userPrincipalName");
    assertEquals(1, grouperAzureUsers0.size());
    
    List<GrouperAzureUser> grouperAzureUsers1 = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(subjects.get(1).getId() + "@" + domain), "userPrincipalName");
    assertEquals(1, grouperAzureUsers1.size());

    userIds = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", grouperAzureGroups0.get(0).getId());
    assertEquals(1, GrouperUtil.length(userIds));
    assertContainsString(userIds, grouperAzureUsers0.get(0).getId());

    userIds = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", grouperAzureGroups1.get(0).getId());
    assertEquals(1, GrouperUtil.length(userIds));
    assertContainsString(userIds, grouperAzureUsers1.get(0).getId());
    
    GrouperProvisioningService.deleteAttributeAssign(testGroup0, "AZURE_AD");

    if (isFull) {
      fullProvision(configId);
    } else {
      incrementalProvision(configId);
    }

    GrouperUtil.sleep(2000);

    grouperAzureGroups0 = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(azureGroupDisplayName0), "displayName", false, new HashSet<String>());
    assertEquals(0, grouperAzureGroups0.size());

    grouperAzureGroups1 = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList(azureGroupDisplayName1), "displayName", false, new HashSet<String>());
    assertEquals(1, grouperAzureGroups1.size());

    grouperAzureUsers0 = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(subjects.get(0).getId() + "@" + domain), "userPrincipalName");
    assertEquals(1, grouperAzureUsers0.size());
    
    grouperAzureUsers1 = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(subjects.get(1).getId() + "@" + domain), "userPrincipalName");
    assertEquals(1, grouperAzureUsers1.size());

    userIds = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", grouperAzureGroups1.get(0).getId());
    assertEquals(1, GrouperUtil.length(userIds));
    assertTrue(userIds.contains(grouperAzureUsers1.get(0).getId()));
    
    
  }

  public void addEntityFailsTranslationCheckHelper(boolean isFull) {
      
      GrouperStartup.startup();
      
      GrouperSession grouperSession = GrouperSession.startRootSession();
      String domain = GrouperLoaderConfig.retrieveConfig().propertyValueStringRequired("grouper.azureConnector.myAzure.domain");
      
      AzureProvisionerTestUtils.configureAzureProvisioner(
          new AzureProvisionerTestConfigInput().assignGroupAttributeCount(3).assignEntityAttributeCount(2)
            .assignRealAzure(false)
            .assignProvisioningStrategy("michiganAzure")
            .addExtraConfig("errorHandlingShow", "true")
            .addExtraConfig("errorHandlingMatchingValidationIsAnError", "false")
          );
      
      RegistrySubject.add(grouperSession, "Fred400", "person", "Fred400");
      Subject fred = SubjectFinder.findById("Fred400", true);
      
      boolean sleep = false;
      List<GrouperAzureGroup> grouperAzureGroups1 = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", Arrays.asList("test:test0"), "displayName", false, new HashSet<String>());
      if (grouperAzureGroups1 != null && grouperAzureGroups1.size() > 0) {
        GrouperAzureApiCommands.deleteAzureGroups("myAzure", grouperAzureGroups1);
        sleep = true;
      }
  
      List<GrouperAzureUser> grouperAzureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred.getId() + "@" + domain), "userPrincipalName");
      if (GrouperUtil.length(grouperAzureUsers) == 0) {
        GrouperAzureUser grouperAzureUser = new GrouperAzureUser();
        grouperAzureUser.setUserPrincipalName(fred.getId() + "@" + domain);
        grouperAzureUser.setDisplayName("Fred400");
        grouperAzureUser.setMailNickname("Fred400");
        
        GrouperAzureApiCommands.createAzureUsers("myAzure", GrouperUtil.toList(grouperAzureUser), null);
        sleep = true;
      }
      if (sleep) {
        GrouperUtil.sleep(10000);
      }
      
      if (!isFull) {
        fullProvision();
        incrementalProvision();
      }
      if (sleep) {
        GrouperUtil.sleep(10000);
      }
  
      // this will create tables
      List<GrouperAzureGroup> grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
  
      Stem stem = new StemSave(grouperSession).assignName("test").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(grouperSession).assignName("test:test0").save();
      
      testGroup.addMember(fred, false);
      
      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myAzureProvisioner");
      attributeValue.setTargetName("myAzureProvisioner");
      attributeValue.setStemScopeString("sub");
      Map<String, Object> metadataNameValues = new HashMap<String, Object>();
      metadataNameValues.put("md_grouper_azureGroupType", "security");
  //    metadataNameValues.put("md_grouper_welcomeEmailDisabled", true);
  
      attributeValue.setMetadataNameValues(metadataNameValues);
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
      //lets sync these over
      
      grouperAzureGroups1 = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
      if (grouperAzureGroups1 != null && grouperAzureGroups1.size() > 0) {
        GrouperAzureApiCommands.deleteAzureGroups("myAzure", grouperAzureGroups1);
        GrouperUtil.sleep(10000);
      }
      
      GrouperProvisioningOutput grouperProvisioningOutput = null;
      GrouperProvisioner grouperProvisioner = null;
      if (isFull) {
        fullProvision();
      } else {
        incrementalProvision();
      }
      GrouperUtil.sleep(10000);
  
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();
      
      assertTrue(1 <= grouperProvisioningOutput.getInsert());
      grouperAzureGroups1 = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
      assertEquals(1, grouperAzureGroups1.size());
  
      grouperAzureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred.getId() + "@" + domain), "userPrincipalName");
      assertEquals(1, grouperAzureUsers.size());
  
      Set<String> userIds = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", grouperAzureGroups1.get(0).getId());
      assertEquals(1, GrouperUtil.length(userIds));
      assertTrue(userIds.contains(grouperAzureUsers.get(0).getId()));
      
      // add something else
      testGroup.addMember(SubjectTestHelper.SUBJ0);
            
      if (isFull) {
        fullProvision();
      } else {
        incrementalProvision();
      }
      GrouperUtil.sleep(10000);
  
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();
  
      grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
      assertEquals(1, grouperAzureGroups1.size());

      grouperAzureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred.getId() + "@" + domain), "userPrincipalName");
      assertEquals(1, grouperAzureUsers.size());
  
      userIds = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", grouperAzureGroups1.get(0).getId());
      assertEquals(1, GrouperUtil.length(userIds));
      assertTrue(userIds.contains(grouperAzureUsers.get(0).getId()));

    }

  public void testAddEntityFailsTranslationCheckFull() {
    addEntityFailsTranslationCheckHelper(true);
  }

  public void testAddEntityFailsTranslationCheckIncremental() {
    addEntityFailsTranslationCheckHelper(false);
  }

  /**
   * GRP-6865: when a user is deleted from Azure but still a member of a Grouper group,
   * incremental sync should handle the 404 from getMemberGroups gracefully
   * instead of throwing an exception
   */
  public void testEntityDeletedFromAzureIncrementalHandles404() {

    GrouperStartup.startup();

    GrouperSession grouperSession = GrouperSession.startRootSession();
    String domain = GrouperLoaderConfig.retrieveConfig().propertyValueStringRequired("grouper.azureConnector.myAzure.domain");

    AzureProvisionerTestUtils.configureAzureProvisioner(
        new AzureProvisionerTestConfigInput().assignGroupAttributeCount(3).assignEntityAttributeCount(2)
          .assignRealAzure(false)
          .assignProvisioningStrategy("michiganAzure")
          .addExtraConfig("errorHandlingShow", "true")
          .addExtraConfig("errorHandlingTargetObjectDoesNotExistIsAnError", "false")
        );

    RegistrySubject.add(grouperSession, "Fred400", "person", "Fred400");
    Subject fred = SubjectFinder.findById("Fred400", true);

    RegistrySubject.add(grouperSession, "Fred401", "person", "Fred401");
    Subject fred2 = SubjectFinder.findById("Fred401", true);

    // create user in mock Azure
    GrouperAzureUser grouperAzureUser = new GrouperAzureUser();
    grouperAzureUser.setUserPrincipalName(fred.getId() + "@" + domain);
    grouperAzureUser.setDisplayName("Fred400");
    grouperAzureUser.setMailNickname("Fred400");
    GrouperAzureApiCommands.createAzureUsers("myAzure", GrouperUtil.toList(grouperAzureUser), null);

    GrouperAzureUser grouperAzureUser2 = new GrouperAzureUser();
    grouperAzureUser2.setUserPrincipalName(fred2.getId() + "@" + domain);
    grouperAzureUser2.setDisplayName("Fred401");
    grouperAzureUser2.setMailNickname("Fred401");
    GrouperAzureApiCommands.createAzureUsers("myAzure", GrouperUtil.toList(grouperAzureUser2), null);

    Stem stem = new StemSave(grouperSession).assignName("test").save();

    Group testGroup = new GroupSave(grouperSession).assignName("test:test0").save();
    testGroup.addMember(fred, false);

    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("myAzureProvisioner");
    attributeValue.setTargetName("myAzureProvisioner");
    attributeValue.setStemScopeString("sub");
    Map<String, Object> metadataNameValues = new HashMap<String, Object>();
    metadataNameValues.put("md_grouper_azureGroupType", "security");
    attributeValue.setMetadataNameValues(metadataNameValues);
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    // full provision to sync everything
    fullProvision();
    GrouperUtil.sleep(10000);

    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    GrouperProvisioningOutput grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();
    assertTrue(1 <= grouperProvisioningOutput.getInsert());

    List<GrouperAzureGroup> grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
    assertEquals(1, grouperAzureGroups.size());

    Set<String> userIds = GrouperAzureApiCommands.retrieveAzureGroupMembers("myAzure", grouperAzureGroups.get(0).getId());
    assertEquals(1, GrouperUtil.length(userIds));

    // delete Fred400 from mock Azure only (not from the Grouper group)
    List<GrouperAzureUser> azureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred.getId() + "@" + domain), "userPrincipalName");
    assertEquals(1, azureUsers.size());
    GrouperAzureApiCommands.deleteAzureUsers("myAzure", azureUsers);

    // verify user is gone from Azure
    azureUsers = GrouperAzureApiCommands.retrieveAzureUsers("myAzure", Arrays.asList(fred.getId() + "@" + domain), "userPrincipalName");
    assertEquals(0, azureUsers.size());

    // add another member to trigger incremental sync activity
    testGroup.addMember(fred2, false);

    // run incremental - this should NOT throw an exception even though Fred400
    // no longer exists in Azure and getMemberGroups returns 404
    incrementalProvision();

    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();

    // the provisioner should have completed successfully
    // Fred401 should be added to the Azure group
    grouperAzureGroups = GrouperAzureApiCommands.retrieveAzureGroups("myAzure", false, new HashSet<String>());
    assertEquals(1, grouperAzureGroups.size());

    // verify retrieveAzureUserGroups handles 404 by returning empty set
    Set<String> deletedUserGroups = GrouperAzureApiCommands.retrieveAzureUserGroups("myAzure", "nonExistentUserId12345");
    assertEquals(0, deletedUserGroups.size());
  }

}
