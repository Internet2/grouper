package edu.internet2.middleware.grouper.app.okta;

import java.io.IOException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
import edu.internet2.middleware.grouper.internal.util.GrouperUuid;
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
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSync;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncDao;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncErrorCode;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncGroup;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMember;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMembership;
import edu.internet2.middleware.subject.Subject;
import junit.textui.TestRunner;


public class GrouperOktaProvisionerTest extends GrouperProvisioningBaseTest {
  
  /**
   * 
   * @param args
   */
  public static void main(String[] args) {
    
    GrouperStartup.startup();
    TestRunner.run(new GrouperOktaProvisionerTest("testEntityTargetIdChangeDeletesMembershipRemovedInGrouperIncremental"));
    
  }
  
  @Override
  public String defaultConfigId() {
    return "myOktaProvisioner";
  }

  public GrouperOktaProvisionerTest(String name) {
    super(name);
  }
  
  private boolean startTomcat = false;
  
  
  public void testFullSyncOktaStartWithAndDiagnostics() {
    
    GrouperStartup.startup();
    
    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }
    try {
      
      new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership").executeSql();
      new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_group").executeSql();
      new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_user").executeSql();
      
      OktaProvisionerTestUtils.setupOktaExternalSystem();
      
      OktaProvisioningStartWith startWith = new OktaProvisioningStartWith();
      
      Map<String, String> startWithSuffixToValue = new HashMap<>();
      
      startWithSuffixToValue.put("oktaExternalSystemConfigId", "myOkta");
      startWithSuffixToValue.put("oktaPattern", "manageGroupsManageEntities");
      startWithSuffixToValue.put("userAttributesType", "core");
      startWithSuffixToValue.put("selectAllGroups", "true");
      startWithSuffixToValue.put("manageGroups", "true");
      startWithSuffixToValue.put("groupNameAttributeValue", "extension");
      startWithSuffixToValue.put("groupEmailAttributeValue", "name");
      startWithSuffixToValue.put("manageEntities", "true");
      startWithSuffixToValue.put("selectAllEntities", "true");
      startWithSuffixToValue.put("entityEmailSubjectAttribute", "email");
      startWithSuffixToValue.put("entityLastName", "name");
      startWithSuffixToValue.put("entityFirstName", "name");
      startWithSuffixToValue.put("entityLoginSubjectAttribute", "email");
      
      Map<String, Object> provisionerSuffixToValue = new HashMap<>();
      
      startWith.populateProvisionerConfigurationValuesFromStartWith(startWithSuffixToValue, provisionerSuffixToValue);
      
      startWith.manipulateProvisionerConfigurationValue("myOktaProvisioner", startWithSuffixToValue, provisionerSuffixToValue);
      
      for (String key: provisionerSuffixToValue.keySet()) {
        new GrouperDbConfig().configFileName("grouper-loader.properties")
          .propertyName("provisioner.myOktaProvisioner."+key)
          .value(GrouperUtil.stringValue(provisionerSuffixToValue.get(key))).store();
      }
      
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.myOktaProvisioner.debugLog").value("true").store();
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.myOktaProvisioner.logAllObjectsVerbose").value("true").store();
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.myOktaProvisioner.logCommandsAlways").value("true").store();
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.myOktaProvisioner.subjectSourcesToProvision").value("jdbc").store();

      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("otherJob.provisioner_full_myOktaProvisioner.class").value(GrouperProvisioningFullSyncJob.class.getName()).store();
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("otherJob.provisioner_full_myOktaProvisioner.quartzCron").value("9 59 23 31 12 ? 2099").store();
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("otherJob.provisioner_full_myOktaProvisioner.provisionerConfigId").value("myOktaProvisioner").store();
      
      GrouperSession grouperSession = GrouperSession.startRootSession();
      
      Stem stem = new StemSave(grouperSession).assignName("test").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
      
      testGroup.addMember(SubjectTestHelper.SUBJ0, false);
      testGroup.addMember(SubjectTestHelper.SUBJ1, false);
      
      GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myOktaProvisioner");
      attributeValue.setTargetName("myOktaProvisioner");
      attributeValue.setStemScopeString("sub");
      
      Map<String, Object> metadataNameValues = new HashMap<String, Object>();
      metadataNameValues.put("md_grouper_whoCanViewGroup", "ALL_MANAGERS_CAN_VIEW");
      attributeValue.setMetadataNameValues(metadataNameValues);
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
      //lets sync these over
      
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_okta_group").select(int.class));
  
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperOktaGroup").list(GrouperOktaGroup.class).size());
      
      GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      assertTrue(1 <= grouperProvisioningOutput.getInsert());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperOktaGroup").list(GrouperOktaGroup.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperOktaUser").list(GrouperOktaUser.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperOktaMembership").list(GrouperOktaMembership.class).size());
      GrouperOktaGroup grouperOktaGroup = HibernateSession.byHqlStatic().createQuery("from GrouperOktaGroup").list(GrouperOktaGroup.class).get(0);
      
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
      
      assertEquals("testGroup", grouperOktaGroup.getName());
      
      GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "myOktaProvisioner");
      assertEquals(1, gcGrouperSync.getGroupCount().intValue());
      
      GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
      assertEquals(testGroup.getId(), gcGrouperSyncGroup.getGroupId());
      assertEquals(testGroup.getName(), gcGrouperSyncGroup.getGroupName());
      assertEquals(grouperOktaGroup.getId(), gcGrouperSyncGroup.getGroupAttributeValueCache0());
      
      GrouperProvisioner provisioner = GrouperProvisioner.retrieveProvisioner("myOktaProvisioner");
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
  
  public void testIncrementalSyncOkta() throws IOException {
    
    OktaProvisionerTestUtils.setupOktaExternalSystem();
    OktaProvisionerTestUtils.configureOktaProvisioner(new OktaProvisionerTestConfigInput());
  
    GrouperStartup.startup();
    
    
    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }
    
    try {
      // this will create tables
//      List<GrouperOktaGroup> grouperOktaGroups = GrouperOktaApiCommands.retrieveOktaGroups("myOkta", null, null);
//  
      new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership").executeSql();
      new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_group").executeSql();
      new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_user").executeSql();
      new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_auth").executeSql();
//      
//      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_okta_group").select(int.class));
//      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperOktaGroup").list(GrouperOktaGroup.class).size());
      
      fullProvision();
      incrementalProvision();
      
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
      
      GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myOktaProvisioner");
      attributeValue.setTargetName("myOktaProvisioner");
      attributeValue.setStemScopeString("sub");
      
      Map<String, Object> metadataNameValues = new HashMap<String, Object>();
      metadataNameValues.put("md_grouper_whoCanViewGroup", "ALL_MANAGERS_CAN_VIEW");
      attributeValue.setMetadataNameValues(metadataNameValues);
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
      
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_okta_group").select(int.class));
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperOktaGroup").list(GrouperOktaGroup.class).size());
      
      incrementalProvision();
  
//      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperOktaGroup").list(GrouperOktaGroup.class).size());
//      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperOktaUser").list(GrouperOktaUser.class).size());
//      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperOktaMembership").list(GrouperOktaMembership.class).size());
//      GrouperOktaGroup grouperOktaGroup = HibernateSession.byHqlStatic().createQuery("from GrouperOktaGroup").list(GrouperOktaGroup.class).get(0);
//      
//      assertEquals("test:testGroup", grouperOktaGroup.getName());
//      
//      GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "myOktaProvisioner");
//      assertEquals(1, gcGrouperSync.getGroupCount().intValue());
//      
//      GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
//      assertEquals(testGroup.getId(), gcGrouperSyncGroup.getGroupId());
//      assertEquals(testGroup.getName(), gcGrouperSyncGroup.getGroupName());
//      assertEquals(grouperOktaGroup.getId(), gcGrouperSyncGroup.getGroupAttributeValueCache2());
      
      
      //now remove one of the subjects from the testGroup
      testGroup.deleteMember(SubjectTestHelper.SUBJ1);
      
      // now run the full sync again and the member should be deleted from mock_okta_membership also
      incrementalProvision();
      
//      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperOktaGroup").list(GrouperOktaGroup.class).size());
//      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperOktaUser").list(GrouperOktaUser.class).size());
//      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperOktaMembership").list(GrouperOktaMembership.class).size());
      
      
      //now add the same subject again
      testGroup.addMember(SubjectTestHelper.SUBJ1);
      incrementalProvision();
//      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperOktaGroup").list(GrouperOktaGroup.class).size());
//      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperOktaUser").list(GrouperOktaUser.class).size());
//      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperOktaMembership").list(GrouperOktaMembership.class).size());
      
      //now add one subject
      testGroup.addMember(SubjectTestHelper.SUBJ3);
      
      // now run the full sync again
      incrementalProvision();
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperOktaGroup").list(GrouperOktaGroup.class).size());
      assertEquals(3, HibernateSession.byHqlStatic().createQuery("from GrouperOktaUser").list(GrouperOktaUser.class).size());
      assertEquals(3, HibernateSession.byHqlStatic().createQuery("from GrouperOktaMembership").list(GrouperOktaMembership.class).size());
      
      
      // update group description and settings
      testGroup = new GroupSave(grouperSession).assignName(testGroup.getName())
          .assignUuid(testGroup.getUuid()).assignDescription("newDescription")
          .assignSaveMode(SaveMode.UPDATE).save();
      
      attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myOktaProvisioner");
      attributeValue.setTargetName("myOktaProvisioner");
      
      metadataNameValues = new HashMap<String, Object>();
      metadataNameValues.put("md_grouper_whoCanViewGroup", "ALL_MEMBERS_CAN_VIEW");
      attributeValue.setMetadataNameValues(metadataNameValues);
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, testGroup);
      
      incrementalProvision();
      
      GrouperOktaGroup groupWithUpdatedDescription = HibernateSession.byHqlStatic().createQuery("from GrouperOktaGroup").list(GrouperOktaGroup.class).get(0);
      assertEquals("newDescription", groupWithUpdatedDescription.getDescription());
      
      //now delete the group and sync again
      testGroup.delete();
      
      incrementalProvision();
      
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperOktaGroup").list(GrouperOktaGroup.class).size());
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperOktaUser").list(GrouperOktaUser.class).size());
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperOktaMembership").list(GrouperOktaMembership.class).size());
      
    } finally {
      
    }
    
  }
  
  
  public void testDoNotExistErrorCode() throws IOException {
    
    OktaProvisionerTestUtils.setupOktaExternalSystem();
    
    OktaProvisionerTestUtils.configureOktaProvisioner(new OktaProvisionerTestConfigInput()
        .addExtraConfig("makeChangesToEntities", "false")
        .addExtraConfig("deleteEntities", "false")
        .addExtraConfig("deleteEntitiesIfGrouperDeleted", "false")
        .addExtraConfig("updateEntities", "false")
        .addExtraConfig("errorHandlingShow", "true")
        .addExtraConfig("errorHandlingTargetObjectDoesNotExistIsAnError", "false")
        .addExtraConfig("insertEntities", "false"));
    
    GrouperStartup.startup();
    
    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }
    
    // this will create tables
    List<GrouperOktaGroup> grouperOktaGroups = GrouperOktaApiCommands.retrieveOktaGroups("myOkta", null, null);

    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_group").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_user").executeSql();
    //new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_auth").executeSql();
    
    GrouperSession grouperSession = GrouperSession.startRootSession();
    
    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Stem stem2 = new StemSave(grouperSession).assignName("test2").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("myOktaProvisioner");
    attributeValue.setTargetName("myOktaProvisioner");
    attributeValue.setStemScopeString("sub");
    
    Map<String, Object> metadataNameValues = new HashMap<String, Object>();
    metadataNameValues.put("md_grouper_whoCanViewGroup", "ALL_MANAGERS_CAN_VIEW");
    attributeValue.setMetadataNameValues(metadataNameValues);

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    //lets sync these over
    
    assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_okta_group").select(int.class));

    assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperOktaGroup").list(GrouperOktaGroup.class).size());
    
    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    
    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "myOktaProvisioner");
    assertEquals(1, gcGrouperSync.getGroupCount().intValue());
    
    List<GcGrouperSyncMembership> grouperSyncMemberships = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIds(GrouperUtil.toSet(testGroup.getId()));
    
    assertEquals(2, grouperSyncMemberships.size());
    
    for (GcGrouperSyncMembership gcGrouperSyncMembership: grouperSyncMemberships) {
      assertEquals("DNE", gcGrouperSyncMembership.getErrorCode().toString());
    }
    
  }

  /**
   * assign a provisioning attribute to a stem so everything under it is provisioned to configId
   */
  private static void assignOktaProvisioningToStem(String configId, Stem stem) {
    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(configId);
    attributeValue.setTargetName(configId);
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  }

  /**
   * GRP-7052: when a user's target id changes (the target account is recreated out of band with a
   * new id), incremental must recalc and re-send ALL of that user's memberships to the recreated
   * target object rather than waiting for a full sync.
   *
   * <p>The user is in two groups.  We simulate the state left by a prior incremental in which only
   * the test:testGroup membership failed to add (it carries an error); the test:testGroup2 membership
   * is still "in target" with no error.  On the next incremental the error path recalcs the entity,
   * which re-retrieves the target user and detects the stale->fresh target id.  The GRP-7050 behavior
   * alone would only retry the errored membership; the GRP-7052 fix additionally marks the entity's
   * memberships for recalc, so the NON-errored membership is ALSO re-sent to the recreated user.  The
   * fix-specific assertion is that test:testGroup2 contains the fresh user id.
   *
   * <p>(Okta caches the target user id in entityAttributeValueCache2 and matches entities by login.)
   */
  public void testEntityTargetIdChangeReSendsAllMembershipsIncremental() throws IOException {

    OktaProvisionerTestUtils.setupOktaExternalSystem();
    OktaProvisionerTestUtils.configureOktaProvisioner(new OktaProvisionerTestConfigInput());

    GrouperStartup.startup();

    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }

    String configId = "myOktaProvisioner";

    // this creates the mock tables
    GrouperOktaApiCommands.retrieveOktaGroups("myOkta", null, null);
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_group").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_user").executeSql();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(grouperSession).assignName("test:testGroup2").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ0, false);
    Member member = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ0, true);

    assignOktaProvisioningToStem(configId, stem);

    // full sync: both groups, the user, and both memberships are all in the target
    fullProvision(configId);

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    GcGrouperSyncMember gcGrouperSyncMember = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member.getId());
    // entityAttributeValueCache2 is the cached target id (okta entityAttributeValueCache2 = target "id")
    String staleUserId = gcGrouperSyncMember.getEntityAttributeValueCache2();
    assertNotNull(staleUserId);

    GcGrouperSyncGroup gcGrouperSyncGroup0 = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
    GcGrouperSyncGroup gcGrouperSyncGroup1 = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup2.getId());
    String group0TargetId = gcGrouperSyncGroup0.getGroupAttributeValueCache2();
    String group1TargetId = gcGrouperSyncGroup1.getGroupAttributeValueCache2();
    assertNotNull(group0TargetId);
    assertNotNull(group1TargetId);

    assertTrue(GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", group0TargetId).contains(staleUserId));
    assertTrue(GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", group1TargetId).contains(staleUserId));

    // ---- out-of-band target recreate: drop BOTH membership target rows, then give the target user a
    //      NEW id (keeping the same login), so the cached target id is now stale ----
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership where user_id = ?").addBindVar(staleUserId).executeSql();
    String freshUserId = java.util.UUID.randomUUID().toString();
    new GcDbAccess().connectionName("grouper").sql("update mock_okta_user set id = ? where id = ?").addBindVar(freshUserId).addBindVar(staleUserId).executeSql();
    assertFalse(staleUserId.equals(freshUserId));

    // ---- simulate the state left by a previous incremental that failed to add ONLY the test:testGroup
    //      membership: it carries an error and is not in the target, while test:testGroup2 is still "in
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
    assertEquals(freshUserId, gcGrouperSyncMember.getEntityAttributeValueCache2());

    // the errored test:testGroup membership was re-sent (GRP-7050 behavior)
    assertTrue(GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", group0TargetId).contains(freshUserId));

    // KEY (GRP-7052): the NON-errored test:testGroup2 membership was ALSO re-sent to the recreated user
    // because the target id changed -- without the fix it would stay "in target" and never reach the
    // new object until a full sync.
    assertTrue("non-errored membership must be re-sent after the target id change",
        GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", group1TargetId).contains(freshUserId));
  }

  /**
   * GRP-7052 follow up: when one user's target id changes, the incremental marks every group that user
   * is in for a full membership recalc (Okta retrieves memberships by group, so it bridges the entity
   * recalc to the groups).  Those groups also have OTHER members whose memberships are correct in the
   * target.  The incremental must not remove them: their memberships have to stay in the target.
   *
   * <p>Same scenario as testEntityTargetIdChangeReSendsAllMembershipsIncremental (SUBJ0's target user is
   * recreated with a new id and one of its memberships carries an error), but SUBJ1 is also a member of
   * both groups and nothing changes for SUBJ1.</p>
   */
  public void testEntityTargetIdChangeDoesNotRemoveOtherMembersIncremental() throws IOException {

    OktaProvisionerTestUtils.setupOktaExternalSystem();
    OktaProvisionerTestUtils.configureOktaProvisioner(new OktaProvisionerTestConfigInput());

    GrouperStartup.startup();

    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }

    String configId = "myOktaProvisioner";

    // this creates the mock tables
    GrouperOktaApiCommands.retrieveOktaGroups("myOkta", null, null);
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_group").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_user").executeSql();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(grouperSession).assignName("test:testGroup2").save();

    // SUBJ0 is the user whose target id will change, SUBJ1 is a bystander in both groups
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ1, false);
    Member member0 = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ0, true);
    Member member1 = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ1, true);

    assignOktaProvisioningToStem(configId, stem);

    // full sync: both groups, both users, and all four memberships are in the target
    fullProvision(configId);

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    String staleUser0Id = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member0.getId()).getEntityAttributeValueCache2();
    String user1Id = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member1.getId()).getEntityAttributeValueCache2();
    assertNotNull(staleUser0Id);
    assertNotNull(user1Id);

    String group0TargetId = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId()).getGroupAttributeValueCache2();
    String group1TargetId = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup2.getId()).getGroupAttributeValueCache2();
    assertNotNull(group0TargetId);
    assertNotNull(group1TargetId);

    assertTrue(GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", group0TargetId).contains(user1Id));
    assertTrue(GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", group1TargetId).contains(user1Id));

    // ---- out-of-band target recreate of SUBJ0 only: drop SUBJ0's membership rows and give SUBJ0's target
    //      user a NEW id (same login).  SUBJ1 is untouched ----
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership where user_id = ?").addBindVar(staleUser0Id).executeSql();
    String freshUser0Id = java.util.UUID.randomUUID().toString();
    new GcDbAccess().connectionName("grouper").sql("update mock_okta_user set id = ? where id = ?").addBindVar(freshUser0Id).addBindVar(staleUser0Id).executeSql();

    // ---- the test:testGroup membership of SUBJ0 failed on a previous incremental, which is what makes this
    //      incremental recalc SUBJ0 and notice its target id changed ----
    GcGrouperSyncMembership erroredMembership = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup.getId(), member0.getId());
    erroredMembership.setInTarget(false);
    erroredMembership.setErrorCode(GcGrouperSyncErrorCode.ERR);
    erroredMembership.setErrorMessage("could not add membership");
    erroredMembership.setErrorTimestamp(new Timestamp(System.currentTimeMillis()));
    gcGrouperSync.getGcGrouperSyncMembershipDao().internal_membershipStore(erroredMembership);

    incrementalProvision(configId, true, true, true);

    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    ProvisioningEntityWrapper provisioningEntityWrapper = grouperProvisioner.retrieveGrouperProvisioningDataIndex().getMemberUuidToProvisioningEntityWrapper().get(member0.getId());
    assertNotNull(provisioningEntityWrapper);
    // precondition: the id change was detected, so the recalc bridged to SUBJ0's groups
    assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isRecalcEntityMemberships());

    Set<String> group0Members = GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", group0TargetId);
    Set<String> group1Members = GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", group1TargetId);

    // SUBJ0 is back in both groups under the new id (what GRP-7052 is for)
    assertTrue(group0Members.contains(freshUser0Id));
    assertTrue(group1Members.contains(freshUser0Id));

    // KEY: the bystander SUBJ1 was not removed from either group by the group recalc
    assertTrue("other member must stay in test:testGroup: " + group0Members, group0Members.contains(user1Id));
    assertTrue("other member must stay in test:testGroup2: " + group1Members, group1Members.contains(user1Id));

    // and its sync memberships are still in target
    gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    assertTrue(gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup.getId(), member1.getId()).isInTarget());
    assertTrue(gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup2.getId(), member1.getId()).isInTarget());
  }

  /**
   * GRP-7464: when a user's target id changes, the incremental must retrieve just that user's memberships
   * (GET users/{id}/groups) instead of bridging to a full membership recalc of every group the user is in
   * (which reloads every member of those groups from grouper and every roster from okta).  The user's
   * memberships are still re-sent, bystanders stay, and the user's membership in an okta group that grouper
   * does not manage is not touched.
   */
  public void testEntityTargetIdChangeRetrievesMembershipsByEntityIncremental() throws IOException {

    OktaProvisionerTestUtils.setupOktaExternalSystem();
    OktaProvisionerTestUtils.configureOktaProvisioner(new OktaProvisionerTestConfigInput());

    GrouperStartup.startup();

    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }

    String configId = "myOktaProvisioner";

    // this creates the mock tables
    GrouperOktaApiCommands.retrieveOktaGroups("myOkta", null, null);
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_group").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_user").executeSql();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(grouperSession).assignName("test:testGroup2").save();

    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ1, false);
    Member member0 = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ0, true);
    Member member1 = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ1, true);

    assignOktaProvisioningToStem(configId, stem);

    fullProvision(configId);

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    String staleUser0Id = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member0.getId()).getEntityAttributeValueCache2();
    String user1Id = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member1.getId()).getEntityAttributeValueCache2();
    String group0TargetId = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId()).getGroupAttributeValueCache2();
    String group1TargetId = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup2.getId()).getGroupAttributeValueCache2();
    assertNotNull(staleUser0Id);
    assertNotNull(user1Id);
    assertNotNull(group0TargetId);
    assertNotNull(group1TargetId);

    // ---- out-of-band target recreate of SUBJ0 with a new id ----
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership where user_id = ?").addBindVar(staleUser0Id).executeSql();
    String freshUser0Id = java.util.UUID.randomUUID().toString();
    new GcDbAccess().connectionName("grouper").sql("update mock_okta_user set id = ? where id = ?").addBindVar(freshUser0Id).addBindVar(staleUser0Id).executeSql();

    // the recreated user is in an okta group that grouper does not manage
    GrouperOktaGroup unmanagedOktaGroup = new GrouperOktaGroup();
    unmanagedOktaGroup.setName("notManagedByGrouper");
    unmanagedOktaGroup.setDescription("notManagedByGrouper");
    unmanagedOktaGroup = GrouperOktaApiCommands.createOktaGroup("myOkta", unmanagedOktaGroup, null);
    assertTrue(GrouperOktaApiCommands.createOktaMembership("myOkta", unmanagedOktaGroup.getId(), freshUser0Id));

    // the users groups api works against the mock
    assertEquals(GrouperUtil.toSet(unmanagedOktaGroup.getId()), GrouperOktaApiCommands.retrieveOktaUserGroups("myOkta", freshUser0Id));

    // ---- error one membership so the incremental recalcs SUBJ0 and notices the target id change ----
    GcGrouperSyncMembership erroredMembership = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup.getId(), member0.getId());
    erroredMembership.setInTarget(false);
    erroredMembership.setErrorCode(GcGrouperSyncErrorCode.ERR);
    erroredMembership.setErrorMessage("could not add membership");
    erroredMembership.setErrorTimestamp(new Timestamp(System.currentTimeMillis()));
    gcGrouperSync.getGcGrouperSyncMembershipDao().internal_membershipStore(erroredMembership);

    incrementalProvision(configId, true, true, true);

    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();

    assertTrue(grouperProvisioner.retrieveGrouperProvisioningBehavior().isSelectMembershipsAllForEntity());

    ProvisioningEntityWrapper provisioningEntityWrapper = grouperProvisioner.retrieveGrouperProvisioningDataIndex().getMemberUuidToProvisioningEntityWrapper().get(member0.getId());
    assertNotNull(provisioningEntityWrapper);
    assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isRecalcEntityMemberships());
    // KEY (GRP-7464): the user's memberships are read by entity...
    assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isSelectAllMemberships());

    // ...and the user's groups were NOT bridged to a full group membership recalc
    for (Group group : new Group[] {testGroup, testGroup2}) {
      ProvisioningGroupWrapper provisioningGroupWrapper = grouperProvisioner.retrieveGrouperProvisioningDataIndex().getGroupUuidToProvisioningGroupWrapper().get(group.getId());
      if (provisioningGroupWrapper != null) {
        assertFalse("group should not be bridged to a full membership recalc: " + group.getName(),
            provisioningGroupWrapper.getProvisioningStateGroup().isRecalcGroupMemberships());
        assertFalse("group roster should not be selected: " + group.getName(),
            provisioningGroupWrapper.getProvisioningStateGroup().isSelectAllMemberships());
      }
    }

    Set<String> group0Members = GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", group0TargetId);
    Set<String> group1Members = GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", group1TargetId);

    // SUBJ0 is back in both groups under the new id
    assertTrue("SUBJ0 should be re-sent to test:testGroup: " + group0Members, group0Members.contains(freshUser0Id));
    assertTrue("SUBJ0 should be re-sent to test:testGroup2: " + group1Members, group1Members.contains(freshUser0Id));

    // the bystander was not removed
    assertTrue("SUBJ1 must stay in test:testGroup: " + group0Members, group0Members.contains(user1Id));
    assertTrue("SUBJ1 must stay in test:testGroup2: " + group1Members, group1Members.contains(user1Id));

    // the membership in the okta group grouper does not manage was not removed
    assertTrue("unmanaged okta group membership must not be removed",
        GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", unmanagedOktaGroup.getId()).contains(freshUser0Id));

    // the retried (errored) membership is recorded as in target with its error cleared, even though the reload
    // after the id change re-read its sync row
    gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    GcGrouperSyncMembership retriedMembership = gcGrouperSync.getGcGrouperSyncMembershipDao()
        .membershipRetrieveByGroupIdAndMemberId(testGroup.getId(), member0.getId());
    assertTrue("retried membership should be in target", retriedMembership.isInTarget());
    assertNull("retried membership error should be cleared", retriedMembership.getErrorCode());
  }

  /**
   * GRP-7464: users/{id}/groups is filtered to the groups the provisioner tracks.  A group the user was removed
   * from in grouper has no grouper membership left, only its sync membership, so it must still be in the tracked
   * set.  Otherwise the okta membership is filtered out of the user's (fully selected) memberships and is never deleted.
   *
   * <p>SUBJ0's okta id changes while the user stays in both groups in okta, and SUBJ0 is removed from
   * test:testGroup2 in grouper.  An error on the other membership makes the incremental recalc SUBJ0 and detect
   * the id change.  The test:testGroup2 membership (under the new id) must be deleted.</p>
   */
  public void testEntityTargetIdChangeDeletesMembershipRemovedInGrouperIncremental() throws IOException {

    OktaProvisionerTestUtils.setupOktaExternalSystem();
    OktaProvisionerTestUtils.configureOktaProvisioner(new OktaProvisionerTestConfigInput());

    GrouperStartup.startup();

    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }

    String configId = "myOktaProvisioner";

    // this creates the mock tables
    GrouperOktaApiCommands.retrieveOktaGroups("myOkta", null, null);
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_group").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_user").executeSql();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(grouperSession).assignName("test:testGroup2").save();

    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ1, false);
    Member member0 = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ0, true);
    Member member1 = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ1, true);

    assignOktaProvisioningToStem(configId, stem);

    fullProvision(configId);

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    String staleUser0Id = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member0.getId()).getEntityAttributeValueCache2();
    String user1Id = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member1.getId()).getEntityAttributeValueCache2();
    String group0TargetId = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId()).getGroupAttributeValueCache2();
    String group1TargetId = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup2.getId()).getGroupAttributeValueCache2();
    assertNotNull(staleUser0Id);
    assertNotNull(user1Id);
    assertNotNull(group0TargetId);
    assertNotNull(group1TargetId);
    assertTrue(GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", group1TargetId).contains(staleUser0Id));

    // start the incremental consumer so the next change is picked up (its first run only initializes)
    incrementalProvision(configId);

    // ---- out-of-band: SUBJ0's okta id changes and the user keeps both group memberships under the new id ----
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership where user_id = ?").addBindVar(staleUser0Id).executeSql();
    String freshUser0Id = java.util.UUID.randomUUID().toString();
    new GcDbAccess().connectionName("grouper").sql("update mock_okta_user set id = ? where id = ?").addBindVar(freshUser0Id).addBindVar(staleUser0Id).executeSql();
    assertTrue(GrouperOktaApiCommands.createOktaMembership("myOkta", group0TargetId, freshUser0Id));
    assertTrue(GrouperOktaApiCommands.createOktaMembership("myOkta", group1TargetId, freshUser0Id));

    // ---- remove SUBJ0 from test:testGroup2 in grouper (still in okta, its sync membership is still in target) ----
    testGroup2.deleteMember(SubjectTestHelper.SUBJ0, false);

    // ---- error the test:testGroup membership so the incremental recalcs SUBJ0 and detects the id change ----
    GcGrouperSyncMembership erroredMembership = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup.getId(), member0.getId());
    erroredMembership.setInTarget(false);
    erroredMembership.setErrorCode(GcGrouperSyncErrorCode.ERR);
    erroredMembership.setErrorMessage("could not add membership");
    erroredMembership.setErrorTimestamp(new Timestamp(System.currentTimeMillis()));
    gcGrouperSync.getGcGrouperSyncMembershipDao().internal_membershipStore(erroredMembership);

    incrementalProvision(configId, true, true, true);

    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    ProvisioningEntityWrapper provisioningEntityWrapper = grouperProvisioner.retrieveGrouperProvisioningDataIndex()
        .getMemberUuidToProvisioningEntityWrapper().get(member0.getId());
    assertNotNull(provisioningEntityWrapper);
    assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isSelectAllMemberships());

    Set<String> group0Members = GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", group0TargetId);
    Set<String> group1Members = GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", group1TargetId);

    // still in test:testGroup
    assertTrue("SUBJ0 should stay in test:testGroup: " + group0Members, group0Members.contains(freshUser0Id));
    // KEY: removed from test:testGroup2 (the group was in the tracked set via its sync membership)
    assertFalse("SUBJ0 should be deleted from test:testGroup2: " + group1Members, group1Members.contains(freshUser0Id));
    // the bystander stays
    assertTrue("SUBJ1 should stay in test:testGroup2: " + group1Members, group1Members.contains(user1Id));
  }

  /**
   * GRP-7464: with deleteMembershipsIfNotExistInGrouper=true and deleteMembershipsOnlyInTrackedGroups=false, a
   * user target id change must not remove the user from okta groups grouper does not manage (e.g. Everyone or a
   * directory group), even though users/{id}/groups returns them.
   */
  public void testEntityTargetIdChangeKeepsUntrackedMembershipsIncremental() throws IOException {

    OktaProvisionerTestUtils.setupOktaExternalSystem();
    OktaProvisionerTestUtils.configureOktaProvisioner(new OktaProvisionerTestConfigInput()
        .addExtraConfig("customizeMembershipCrud", "true")
        .addExtraConfig("deleteMembershipsIfNotExistInGrouper", "true")
        .addExtraConfig("deleteMembershipsOnlyInTrackedGroups", "false"));

    GrouperStartup.startup();

    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }

    String configId = "myOktaProvisioner";

    // this creates the mock tables
    GrouperOktaApiCommands.retrieveOktaGroups("myOkta", null, null);
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_group").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_user").executeSql();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    Member member0 = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ0, true);

    assignOktaProvisioningToStem(configId, stem);

    // full sync before the untracked groups exist (with this config a full sync would remove those memberships)
    fullProvision(configId);

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    String staleUser0Id = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member0.getId()).getEntityAttributeValueCache2();
    String group0TargetId = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId()).getGroupAttributeValueCache2();
    assertNotNull(staleUser0Id);
    assertNotNull(group0TargetId);

    // ---- out-of-band recreate of SUBJ0 in okta with a new id and no memberships ----
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership where user_id = ?").addBindVar(staleUser0Id).executeSql();
    String freshUser0Id = java.util.UUID.randomUUID().toString();
    new GcDbAccess().connectionName("grouper").sql("update mock_okta_user set id = ? where id = ?").addBindVar(freshUser0Id).addBindVar(staleUser0Id).executeSql();

    // ---- the new okta user is in groups grouper does not manage ----
    List<String> untrackedOktaGroupIds = new ArrayList<String>();
    for (String untrackedGroupName : new String[] {"Everyone", "directoryGroupNotManagedByGrouper"}) {
      GrouperOktaGroup untrackedOktaGroup = new GrouperOktaGroup();
      untrackedOktaGroup.setName(untrackedGroupName);
      untrackedOktaGroup.setDescription(untrackedGroupName);
      untrackedOktaGroup = GrouperOktaApiCommands.createOktaGroup("myOkta", untrackedOktaGroup, null);
      assertTrue(GrouperOktaApiCommands.createOktaMembership("myOkta", untrackedOktaGroup.getId(), freshUser0Id));
      untrackedOktaGroupIds.add(untrackedOktaGroup.getId());
    }

    // ---- error the membership so the incremental recalcs SUBJ0 and detects the id change ----
    GcGrouperSyncMembership erroredMembership = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup.getId(), member0.getId());
    erroredMembership.setInTarget(false);
    erroredMembership.setErrorCode(GcGrouperSyncErrorCode.ERR);
    erroredMembership.setErrorMessage("could not add membership");
    erroredMembership.setErrorTimestamp(new Timestamp(System.currentTimeMillis()));
    gcGrouperSync.getGcGrouperSyncMembershipDao().internal_membershipStore(erroredMembership);

    incrementalProvision(configId, true, true, true);

    // read the provisioner state before this thread makes any more okta calls
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    int untrackedSkipped = GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("oktaUserGroupsUntrackedSkipped"), 0);
    ProvisioningEntityWrapper provisioningEntityWrapper = grouperProvisioner.retrieveGrouperProvisioningDataIndex()
        .getMemberUuidToProvisioningEntityWrapper().get(member0.getId());
    assertNotNull(provisioningEntityWrapper);
    assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isSelectAllMemberships());
    assertEquals("the untracked okta groups are filtered out of users/{id}/groups", 2, untrackedSkipped);

    // SUBJ0 is back in its grouper group under the new id
    assertTrue(GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", group0TargetId).contains(freshUser0Id));

    // KEY: the untracked memberships survive
    for (String untrackedOktaGroupId : untrackedOktaGroupIds) {
      assertTrue("untracked okta group membership must not be removed: " + untrackedOktaGroupId,
          GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", untrackedOktaGroupId).contains(freshUser0Id));
    }
  }

  /**
   * GRP-7464 volume: a user whose okta id changes is in several large and medium groups (about 27K
   * memberships in total, the user's own groups hold about 25K of them).  Before GRP-7464 the incremental
   * flagged every one of the user's groups for a full membership recalc, so it loaded every member of those
   * groups from grouper (in 900 id batches) and every roster from okta.  Now it must read just the user's
   * groups from okta (users/{id}/groups), load just the user's memberships from grouper, re-send the user's
   * memberships, and leave the other ~27K memberships alone.
   *
   * <p>To keep setup fast the grouper memberships are built from 8 "atom" groups of 1000 users (8K direct
   * adds) nested into the provisioned groups, and the okta mock is seeded with matching users, groups and
   * memberships in batched sql, so the first full sync only links (no 35K http writes).</p>
   */
  public void testEntityTargetIdChangeLargeGroupsIncremental() throws IOException {

    int atomCount = 8;
    int atomSize = 1000;
    int targetSubjectIndex = 4 * atomSize + 17;

    OktaProvisionerTestUtils.setupOktaExternalSystem();
    OktaProvisionerTestUtils.configureOktaProvisioner(new OktaProvisionerTestConfigInput());

    GrouperStartup.startup();

    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }

    String configId = "myOktaProvisioner";

    // this creates the mock tables
    GrouperOktaApiCommands.retrieveOktaGroups("myOkta", null, null);
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_group").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_user").executeSql();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    long setupStart = System.currentTimeMillis();

    // atoms live outside the provisioned folder, they are only used to nest users into the provisioned groups
    new StemSave(grouperSession).assignName("oktaVolBase").save();
    Stem stem = new StemSave(grouperSession).assignName("test").save();

    List<Group> atoms = new ArrayList<Group>();
    List<List<String>> atomSubjectIds = new ArrayList<List<String>>();
    for (int a = 0; a < atomCount; a++) {
      Group atom = new GroupSave(grouperSession).assignName("oktaVolBase:atom" + a).save();
      List<String> subjectIds = new ArrayList<String>();
      for (int i = 0; i < atomSize; i++) {
        String subjectId = "oktaVol" + (a * atomSize + i);
        RegistrySubject.addOrUpdate(grouperSession, subjectId, "person", subjectId, "name." + subjectId, "id." + subjectId,
            "description." + subjectId, subjectId + "@somewhere.someSchool.edu");
        atom.addMember(SubjectFinder.findByIdAndSource(subjectId, "jdbc", true), false);
        subjectIds.add(subjectId);
      }
      atoms.add(atom);
      atomSubjectIds.add(subjectIds);
    }

    String targetSubjectId = "oktaVol" + targetSubjectIndex;
    Subject targetSubject = SubjectFinder.findByIdAndSource(targetSubjectId, "jdbc", true);
    Member targetMember = MemberFinder.findBySubject(grouperSession, targetSubject, true);

    // provisioned group name -> atoms nested in it.  The target user (atom 4) is in large1, large2, large3,
    // medium1, medium2 (and small1 directly), but not in medium3
    Map<String, int[]> groupNameToAtoms = new LinkedHashMap<String, int[]>();
    groupNameToAtoms.put("test:large1", new int[] {0, 1, 2, 3, 4, 5, 6, 7});
    groupNameToAtoms.put("test:large2", new int[] {0, 1, 2, 3, 4, 5, 6});
    groupNameToAtoms.put("test:large3", new int[] {1, 2, 3, 4, 5, 6, 7});
    groupNameToAtoms.put("test:medium1", new int[] {3, 4});
    groupNameToAtoms.put("test:medium2", new int[] {4});
    groupNameToAtoms.put("test:medium3", new int[] {5, 6});

    Map<String, Set<String>> groupNameToSubjectIds = new LinkedHashMap<String, Set<String>>();
    Map<String, Group> groupNameToGroup = new LinkedHashMap<String, Group>();
    for (String groupName : groupNameToAtoms.keySet()) {
      Group group = new GroupSave(grouperSession).assignName(groupName).save();
      Set<String> subjectIds = new HashSet<String>();
      for (int a : groupNameToAtoms.get(groupName)) {
        group.addMember(atoms.get(a).toSubject(), false);
        subjectIds.addAll(atomSubjectIds.get(a));
      }
      groupNameToGroup.put(groupName, group);
      groupNameToSubjectIds.put(groupName, subjectIds);
    }
    {
      Group small1 = new GroupSave(grouperSession).assignName("test:small1").save();
      Set<String> subjectIds = new HashSet<String>();
      for (String subjectId : new String[] {targetSubjectId, "oktaVol0", "oktaVol1"}) {
        small1.addMember(SubjectFinder.findByIdAndSource(subjectId, "jdbc", true), false);
        subjectIds.add(subjectId);
      }
      groupNameToGroup.put("test:small1", small1);
      groupNameToSubjectIds.put("test:small1", subjectIds);
    }

    int totalMemberships = 0;
    Set<String> targetUserGroupNames = new HashSet<String>();
    int targetUserGroupsMembershipCount = 0;
    for (String groupName : groupNameToSubjectIds.keySet()) {
      Set<String> subjectIds = groupNameToSubjectIds.get(groupName);
      totalMemberships += subjectIds.size();
      if (subjectIds.contains(targetSubjectId)) {
        targetUserGroupNames.add(groupName);
        targetUserGroupsMembershipCount += subjectIds.size();
      }
    }
    assertEquals(6, targetUserGroupNames.size());
    assertTrue("expecting a large volume: " + totalMemberships, totalMemberships > 25000);
    assertTrue("expecting the user's groups to be large: " + targetUserGroupsMembershipCount, targetUserGroupsMembershipCount > 20000);

    // ---- seed the okta mock to match grouper (login = email, firstName = lastName = name, group name =
    //      grouper name) so the full sync just links ----
    Map<String, String> subjectIdToOktaUserId = new HashMap<String, String>();
    {
      List<Object[]> memberRows = new GcDbAccess().connectionName("grouper").sql(
          "select subject_id, name, email0 from grouper_members where subject_source = 'jdbc' and subject_id like 'oktaVol%'")
          .selectList(Object[].class);
      assertEquals(atomCount * atomSize, memberRows.size());
      List<List<Object>> batchBindVars = new ArrayList<List<Object>>();
      for (Object[] memberRow : memberRows) {
        String subjectId = (String)memberRow[0];
        String name = (String)memberRow[1];
        String email = (String)memberRow[2];
        assertNotNull("member email0 is needed for login matching: " + subjectId, email);
        String oktaUserId = GrouperUuid.getUuid();
        subjectIdToOktaUserId.put(subjectId, oktaUserId);
        batchBindVars.add(GrouperUtil.toListObject(oktaUserId, email, email, name, name));
      }
      new GcDbAccess().connectionName("grouper").sql("insert into mock_okta_user (id, login, email, first_name, last_name) values (?, ?, ?, ?, ?)")
          .batchBindVars(batchBindVars).executeBatchSql();
    }
    Map<String, String> groupNameToOktaGroupId = new LinkedHashMap<String, String>();
    {
      List<List<Object>> groupBindVars = new ArrayList<List<Object>>();
      List<List<Object>> membershipBindVars = new ArrayList<List<Object>>();
      for (String groupName : groupNameToSubjectIds.keySet()) {
        String oktaGroupId = GrouperUuid.getUuid();
        groupNameToOktaGroupId.put(groupName, oktaGroupId);
        groupBindVars.add(GrouperUtil.toListObject(oktaGroupId, groupName, groupNameToGroup.get(groupName).getDescription()));
        for (String subjectId : groupNameToSubjectIds.get(groupName)) {
          membershipBindVars.add(GrouperUtil.toListObject(GrouperUuid.getUuid(), oktaGroupId, subjectIdToOktaUserId.get(subjectId)));
        }
      }
      new GcDbAccess().connectionName("grouper").sql("insert into mock_okta_group (id, name, description) values (?, ?, ?)")
          .batchBindVars(groupBindVars).executeBatchSql();
      new GcDbAccess().connectionName("grouper").sql("insert into mock_okta_membership (id, group_id, user_id) values (?, ?, ?)")
          .batchBindVars(membershipBindVars).executeBatchSql();
    }
    assertEquals(totalMemberships, oktaMockMembershipCount(null));

    assignOktaProvisioningToStem(configId, stem);

    System.out.println("GRP-7464 volume: setup " + totalMemberships + " memberships took " + (System.currentTimeMillis() - setupStart) + "ms");

    long fullStart = System.currentTimeMillis();
    fullProvision(configId);
    System.out.println("GRP-7464 volume: full sync took " + (System.currentTimeMillis() - fullStart) + "ms");

    // drain the change log so the measured incremental only has the id change
    incrementalProvision(configId);

    // the full sync linked everything and did not add or remove memberships
    assertEquals(totalMemberships, oktaMockMembershipCount(null));

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    String staleUserId = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(targetMember.getId()).getEntityAttributeValueCache2();
    assertEquals(subjectIdToOktaUserId.get(targetSubjectId), staleUserId);
    for (String groupName : groupNameToOktaGroupId.keySet()) {
      assertEquals(groupNameToOktaGroupId.get(groupName),
          gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(groupNameToGroup.get(groupName).getId()).getGroupAttributeValueCache2());
    }

    // ---- out-of-band recreate of the target user in okta: new id, no memberships ----
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership where user_id = ?").addBindVar(staleUserId).executeSql();
    String freshUserId = GrouperUuid.getUuid();
    new GcDbAccess().connectionName("grouper").sql("update mock_okta_user set id = ? where id = ?").addBindVar(freshUserId).addBindVar(staleUserId).executeSql();
    assertEquals(totalMemberships - targetUserGroupNames.size(), oktaMockMembershipCount(null));

    // ---- one of the user's memberships failed on a previous incremental, which makes this incremental
    //      recalc the user and notice its okta id changed ----
    GcGrouperSyncMembership erroredMembership = gcGrouperSync.getGcGrouperSyncMembershipDao()
        .membershipRetrieveByGroupIdAndMemberId(groupNameToGroup.get("test:large1").getId(), targetMember.getId());
    erroredMembership.setInTarget(false);
    erroredMembership.setErrorCode(GcGrouperSyncErrorCode.ERR);
    erroredMembership.setErrorMessage("could not add membership");
    erroredMembership.setErrorTimestamp(new Timestamp(System.currentTimeMillis()));
    gcGrouperSync.getGcGrouperSyncMembershipDao().internal_membershipStore(erroredMembership);

    long incrementalStart = System.currentTimeMillis();
    incrementalProvision(configId, true, true, true);
    long incrementalMillis = System.currentTimeMillis() - incrementalStart;

    // read the provisioner state before this thread makes any more okta calls (they would add to its counters)
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    Map<String, Object> debugMap = grouperProvisioner.getDebugMap();
    long groupRosterCalls = GrouperUtil.longValue(debugMap.get("retrieveOktaGroupMembers_calls"), 0);
    long userGroupsCalls = GrouperUtil.longValue(debugMap.get("retrieveOktaUserGroups_calls"), 0);
    int membershipWrapperCount = GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningMembershipWrappers());
    int entityWrapperCount = GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningEntityWrappers());

    System.out.println("GRP-7464 volume: incremental took " + incrementalMillis + "ms, okta group roster calls: " + groupRosterCalls
        + ", okta user groups calls: " + userGroupsCalls + ", membership wrappers: " + membershipWrapperCount
        + ", entity wrappers: " + entityWrapperCount + ", debugMap: " + debugMap);

    ProvisioningEntityWrapper provisioningEntityWrapper = grouperProvisioner.retrieveGrouperProvisioningDataIndex()
        .getMemberUuidToProvisioningEntityWrapper().get(targetMember.getId());
    assertNotNull(provisioningEntityWrapper);
    assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isRecalcEntityMemberships());
    assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isSelectAllMemberships());

    // KEY (GRP-7464): none of the user's groups were bridged to a full membership recalc...
    for (ProvisioningGroupWrapper provisioningGroupWrapper : GrouperUtil.nonNull(grouperProvisioner.retrieveGrouperProvisioningData().getProvisioningGroupWrappers())) {
      assertFalse("group should not be bridged to a full membership recalc: " + provisioningGroupWrapper.getGroupId(),
          provisioningGroupWrapper.getProvisioningStateGroup().isRecalcGroupMemberships());
      assertFalse("group roster should not be selected: " + provisioningGroupWrapper.getGroupId(),
          provisioningGroupWrapper.getProvisioningStateGroup().isSelectAllMemberships());
    }
    // ...so no okta group roster was read (one users/{id}/groups read instead)...
    assertEquals("no okta group rosters should be read", 0, groupRosterCalls);
    assertTrue("the user's okta groups should be read", userGroupsCalls >= 1);
    // ...and only the user's memberships were loaded from grouper, not the ~25K memberships of its groups
    assertTrue("only the user's memberships should be loaded, not its groups' rosters: " + membershipWrapperCount, membershipWrapperCount < 100);
    assertTrue("only a few entities should be loaded, not its groups' members: " + entityWrapperCount, entityWrapperCount < 100);

    // ---- correctness: the user is back in exactly its 6 groups under the new id ----
    Set<String> expectedOktaGroupIds = new HashSet<String>();
    for (String groupName : targetUserGroupNames) {
      expectedOktaGroupIds.add(groupNameToOktaGroupId.get(groupName));
    }
    assertEquals(expectedOktaGroupIds, GrouperOktaApiCommands.retrieveOktaUserGroups("myOkta", freshUserId));

    // nobody else was added or removed (every group roster is intact)
    assertEquals(totalMemberships, oktaMockMembershipCount(null));
    for (String groupName : groupNameToOktaGroupId.keySet()) {
      assertEquals("roster size of " + groupName, groupNameToSubjectIds.get(groupName).size(),
          oktaMockMembershipCount(groupNameToOktaGroupId.get(groupName)));
    }

    gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    assertEquals(freshUserId, gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(targetMember.getId()).getEntityAttributeValueCache2());
    for (String groupName : targetUserGroupNames) {
      GcGrouperSyncMembership gcGrouperSyncMembership = gcGrouperSync.getGcGrouperSyncMembershipDao()
          .membershipRetrieveByGroupIdAndMemberId(groupNameToGroup.get(groupName).getId(), targetMember.getId());
      assertTrue("sync membership should be in target: " + groupName, gcGrouperSyncMembership.isInTarget());
      assertNull("sync membership error should be cleared: " + groupName, gcGrouperSyncMembership.getErrorCode());
    }
  }

  /**
   * count rows in the okta mock membership table
   * @param oktaGroupId null for all groups
   * @return the count
   */
  private static int oktaMockMembershipCount(String oktaGroupId) {
    if (oktaGroupId == null) {
      return new GcDbAccess().connectionName("grouper").sql("select count(*) from mock_okta_membership").select(int.class);
    }
    return new GcDbAccess().connectionName("grouper").sql("select count(*) from mock_okta_membership where group_id = ?")
        .addBindVar(oktaGroupId).select(int.class);
  }

  /**
   * GRP-7412: when a user's target id changes (a target-only id that the target owns and can change at
   * any time, e.g. Okta) and that user's membership is then (re-)added, the incremental must NOT delete
   * the OTHER (unchanged) members of that group.
   *
   * <p>Same mechanics as {@link #testEntityTargetIdChangeDoesNotRemoveOtherMembersIncremental()} -- the
   * reliable way to model the ticket's "the first incremental errored, the second one retries it" is an
   * errored membership that the error-retry queue reprocesses -- but with the ticket's distinguishing
   * configuration: the provisioner matches entities on BOTH login AND id, matches groups on BOTH name
   * AND id, and runs with deleteMembershipsIfNotExistInGrouper=true.  That combination is what makes the
   * retry wrongly schedule the untouched bystander (SUBJ1) for deletion.</p>
   *
   * <p>Scenario: SUBJ0 and SUBJ1 are in both groups and fully synced.  SUBJ0's target user is recreated
   * with a new id (same login) and its membership rows are dropped; SUBJ0's test:testGroup membership is
   * marked errored/not-in-target (the failed first incremental).  The next incremental recalcs SUBJ0,
   * the link detects the new target id, and the retry re-sends SUBJ0's memberships to the recreated user.
   * The bug: the bystander SUBJ1 is removed from the target groups in the process.</p>
   *
   * <p>Fix-specific assertion: SUBJ1 remains a member of both groups in the target.</p>
   */
  public void testEntityTargetIdChangeReAddDoesNotDeleteOtherMembersIncremental() throws IOException {

    OktaProvisionerTestUtils.setupOktaExternalSystem();
    OktaProvisionerTestUtils.configureOktaProvisioner(new OktaProvisionerTestConfigInput()
        .addExtraConfig("customizeMembershipCrud", "true")
        .addExtraConfig("deleteMembershipsIfNotExistInGrouper", "true")
        .addExtraConfig("entityMatchingAttributeCount", "2")
        .addExtraConfig("entityMatchingAttribute1name", "id")
        .addExtraConfig("groupMatchingAttributeCount", "2")
        .addExtraConfig("groupMatchingAttribute1name", "id"));

    GrouperStartup.startup();

    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }

    String configId = "myOktaProvisioner";

    // this creates the mock tables
    GrouperOktaApiCommands.retrieveOktaGroups("myOkta", null, null);
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_group").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_user").executeSql();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(grouperSession).assignName("test:testGroup2").save();

    // SUBJ0 is the user whose target id will change; SUBJ1 is the bystander in both groups that must survive
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ1, false);
    Member member0 = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ0, true);
    Member member1 = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ1, true);

    assignOktaProvisioningToStem(configId, stem);

    // full sync: both groups, both users, and all four memberships are in the target
    fullProvision(configId);

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    String staleUser0Id = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member0.getId()).getEntityAttributeValueCache2();
    String user1Id = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member1.getId()).getEntityAttributeValueCache2();
    assertNotNull(staleUser0Id);
    assertNotNull(user1Id);

    String group0TargetId = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId()).getGroupAttributeValueCache2();
    String group1TargetId = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup2.getId()).getGroupAttributeValueCache2();
    assertNotNull(group0TargetId);
    assertNotNull(group1TargetId);

    assertTrue(GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", group0TargetId).contains(user1Id));
    assertTrue(GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", group1TargetId).contains(user1Id));

    // ---- out-of-band target recreate of SUBJ0 only: drop SUBJ0's membership rows and give SUBJ0's
    //      target user a NEW id (same login).  SUBJ1 is untouched; the link cache keeps the stale id. ----
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership where user_id = ?").addBindVar(staleUser0Id).executeSql();
    String freshUser0Id = java.util.UUID.randomUUID().toString();
    new GcDbAccess().connectionName("grouper").sql("update mock_okta_user set id = ? where id = ?").addBindVar(freshUser0Id).addBindVar(staleUser0Id).executeSql();
    assertFalse(staleUser0Id.equals(freshUser0Id));

    // ---- SUBJ0's test:testGroup membership failed on a previous incremental (the ticket's "first
    //      incremental errored"), which is what makes this incremental recalc SUBJ0 and notice its id change ----
    GcGrouperSyncMembership erroredMembership = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup.getId(), member0.getId());
    erroredMembership.setInTarget(false);
    erroredMembership.setErrorCode(GcGrouperSyncErrorCode.ERR);
    erroredMembership.setErrorMessage("could not add membership");
    erroredMembership.setErrorTimestamp(new Timestamp(System.currentTimeMillis()));
    gcGrouperSync.getGcGrouperSyncMembershipDao().internal_membershipStore(erroredMembership);

    // ---- the retry incremental (the ticket's "second incremental"): re-sends SUBJ0 to the recreated
    //      user.  The bug deletes the bystander SUBJ1 from the groups. ----
    incrementalProvision(configId, true, true, true);

    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    ProvisioningEntityWrapper provisioningEntityWrapper = grouperProvisioner.retrieveGrouperProvisioningDataIndex().getMemberUuidToProvisioningEntityWrapper().get(member0.getId());
    assertNotNull(provisioningEntityWrapper);
    // precondition: the id change was detected, so the recalc bridged to SUBJ0's groups
    assertTrue(provisioningEntityWrapper.getProvisioningStateEntity().isRecalcEntityMemberships());

    Set<String> group0Members = GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", group0TargetId);
    Set<String> group1Members = GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", group1TargetId);

    // SUBJ0 is back in both groups under the new id
    assertTrue("SUBJ0 should be re-sent to test:testGroup under new id: " + group0Members, group0Members.contains(freshUser0Id));
    assertTrue("SUBJ0 should be re-sent to test:testGroup2 under new id: " + group1Members, group1Members.contains(freshUser0Id));

    // KEY (GRP-7412): the untouched bystander SUBJ1 must NOT have been deleted from either group
    assertTrue("other member (SUBJ1) must not be deleted from test:testGroup: " + group0Members, group0Members.contains(user1Id));
    assertTrue("other member (SUBJ1) must not be deleted from test:testGroup2: " + group1Members, group1Members.contains(user1Id));

    // and SUBJ1's sync memberships must still be in target
    gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    assertTrue("SUBJ1 test:testGroup membership must still be in target",
        gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup.getId(), member1.getId()).isInTarget());
    assertTrue("SUBJ1 test:testGroup2 membership must still be in target",
        gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup2.getId(), member1.getId()).isInTarget());
  }

  /**
   * GRP-7052 (group side): when a group's target id changes (the target group is recreated out of
   * band with a new id), incremental must re-send ALL of that group's memberships to the recreated
   * target group.  The group has two members; only one member's membership carries an error.  The
   * error path recalcs the group, the link detects the target id change, and the fix re-sends the
   * NON-errored member's membership too.  (Okta caches the target group id in groupAttributeValueCache2
   * and matches groups by name.)
   */
  public void testGroupTargetIdChangeReSendsAllMembershipsIncremental() throws IOException {

    OktaProvisionerTestUtils.setupOktaExternalSystem();
    OktaProvisionerTestUtils.configureOktaProvisioner(new OktaProvisionerTestConfigInput());

    GrouperStartup.startup();

    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }

    String configId = "myOktaProvisioner";

    GrouperOktaApiCommands.retrieveOktaGroups("myOkta", null, null);
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_group").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_user").executeSql();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    Member member0 = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ0, true);
    Member member1 = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ1, true);

    assignOktaProvisioningToStem(configId, stem);

    fullProvision(configId);

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
    // groupAttributeValueCache2 is the cached target id (okta groupAttributeValueCache2 = target "id")
    String staleGroupId = gcGrouperSyncGroup.getGroupAttributeValueCache2();
    assertNotNull(staleGroupId);

    GcGrouperSyncMember gcGrouperSyncMember0 = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member0.getId());
    GcGrouperSyncMember gcGrouperSyncMember1 = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member1.getId());
    String user0Id = gcGrouperSyncMember0.getEntityAttributeValueCache2();
    String user1Id = gcGrouperSyncMember1.getEntityAttributeValueCache2();
    assertNotNull(user0Id);
    assertNotNull(user1Id);

    Set<String> staleMembers = GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", staleGroupId);
    assertTrue(staleMembers.contains(user0Id));
    assertTrue(staleMembers.contains(user1Id));

    // ---- out-of-band target recreate: drop both memberships, then give the target group a NEW id
    //      (keeping the same name), so the cached target group id is now stale ----
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership where group_id = ?").addBindVar(staleGroupId).executeSql();
    String freshGroupId = java.util.UUID.randomUUID().toString();
    new GcDbAccess().connectionName("grouper").sql("update mock_okta_group set id = ? where id = ?").addBindVar(freshGroupId).addBindVar(staleGroupId).executeSql();
    assertFalse(staleGroupId.equals(freshGroupId));

    // ---- error ONLY member0's membership; member1's stays "in target" with no error ----
    GcGrouperSyncMembership erroredMembership = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup.getId(), member0.getId());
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
    assertEquals(freshGroupId, gcGrouperSyncGroup.getGroupAttributeValueCache2());

    Set<String> freshMembers = GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", freshGroupId);
    // the errored membership was re-sent (GRP-7050 behavior)
    assertTrue(freshMembers.contains(user0Id));
    // KEY (GRP-7052): the NON-errored membership was ALSO re-sent to the recreated group because the
    // target id changed -- without the fix it would stay "in target" and never reach the new group
    // until a full sync.
    assertTrue("non-errored membership must be re-sent after the target id change",
        freshMembers.contains(user1Id));
  }

  /**
   * GRP-7052 characterization (entity, pure recreate, no triggering event): recreating the target
   * user with a new id and running incremental with NO grouper change does NOT proactively refresh the
   * link cache or re-send memberships.  Incremental only re-retrieves a non-recalc entity's link when
   * its cache is BLANK, so a stale-but-present id is not detected until something recalcs the entity.
   */
  public void testEntityTargetIdChangePureRecreateNotDetectedIncremental() throws IOException {

    OktaProvisionerTestUtils.setupOktaExternalSystem();
    OktaProvisionerTestUtils.configureOktaProvisioner(new OktaProvisionerTestConfigInput());

    GrouperStartup.startup();

    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }

    String configId = "myOktaProvisioner";

    GrouperOktaApiCommands.retrieveOktaGroups("myOkta", null, null);
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_group").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_user").executeSql();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    Member member = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ0, true);

    assignOktaProvisioningToStem(configId, stem);

    fullProvision(configId);

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    GcGrouperSyncMember gcGrouperSyncMember = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member.getId());
    String staleUserId = gcGrouperSyncMember.getEntityAttributeValueCache2();
    assertNotNull(staleUserId);
    GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
    String group0TargetId = gcGrouperSyncGroup.getGroupAttributeValueCache2();

    // recreate the target user with a new id, but generate NO grouper change / event
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership where user_id = ?").addBindVar(staleUserId).executeSql();
    String freshUserId = java.util.UUID.randomUUID().toString();
    new GcDbAccess().connectionName("grouper").sql("update mock_okta_user set id = ? where id = ?").addBindVar(freshUserId).addBindVar(staleUserId).executeSql();
    assertFalse(staleUserId.equals(freshUserId));

    incrementalProvision(configId);

    // current behavior: with no event to recalc the entity, the stale cache is NOT refreshed...
    gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    gcGrouperSyncMember = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member.getId());
    assertEquals("bare recreate is not proactively detected; cache stays stale", staleUserId, gcGrouperSyncMember.getEntityAttributeValueCache2());

    // ...and the membership is NOT re-sent to the recreated target user
    assertFalse("bare recreate does not re-send memberships until the entity is recalc'd",
        GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", group0TargetId).contains(freshUserId));
  }

  /**
   * GRP-7052 characterization (group, pure recreate, no triggering event): mirrors the entity
   * characterization test for a recreated target group.
   */
  public void testGroupTargetIdChangePureRecreateNotDetectedIncremental() throws IOException {

    OktaProvisionerTestUtils.setupOktaExternalSystem();
    OktaProvisionerTestUtils.configureOktaProvisioner(new OktaProvisionerTestConfigInput());

    GrouperStartup.startup();

    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }

    String configId = "myOktaProvisioner";

    GrouperOktaApiCommands.retrieveOktaGroups("myOkta", null, null);
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_group").executeSql();
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_user").executeSql();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();
    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    Member member = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ0, true);

    assignOktaProvisioningToStem(configId, stem);

    fullProvision(configId);

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
    String staleGroupId = gcGrouperSyncGroup.getGroupAttributeValueCache2();
    assertNotNull(staleGroupId);
    GcGrouperSyncMember gcGrouperSyncMember = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member.getId());
    String userId = gcGrouperSyncMember.getEntityAttributeValueCache2();

    // recreate the target group with a new id, but generate NO grouper change / event
    new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership where group_id = ?").addBindVar(staleGroupId).executeSql();
    String freshGroupId = java.util.UUID.randomUUID().toString();
    new GcDbAccess().connectionName("grouper").sql("update mock_okta_group set id = ? where id = ?").addBindVar(freshGroupId).addBindVar(staleGroupId).executeSql();
    assertFalse(staleGroupId.equals(freshGroupId));

    incrementalProvision(configId);

    // current behavior: with no event to recalc the group, the stale cache is NOT refreshed...
    gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
    gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
    assertEquals("bare recreate is not proactively detected; cache stays stale", staleGroupId, gcGrouperSyncGroup.getGroupAttributeValueCache2());

    // ...and the membership is NOT re-sent to the recreated target group
    assertFalse("bare recreate does not re-send memberships until the group is recalc'd",
        GrouperOktaApiCommands.retrieveOktaGroupMembers("myOkta", freshGroupId).contains(userId));
  }

  public void testFullSyncOkta() throws IOException {
    
    OktaProvisionerTestUtils.setupOktaExternalSystem();
    OktaProvisionerTestUtils.configureOktaProvisioner(new OktaProvisionerTestConfigInput());
    
    GrouperStartup.startup();
    
    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }
    
    try {
      // this will create tables
      List<GrouperOktaGroup> grouperOktaGroups = GrouperOktaApiCommands.retrieveOktaGroups("myOkta", null, null);
  
      new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_membership").executeSql();
      new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_group").executeSql();
      new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_user").executeSql();
      //new GcDbAccess().connectionName("grouper").sql("delete from mock_okta_auth").executeSql();
      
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
      
      GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myOktaProvisioner");
      attributeValue.setTargetName("myOktaProvisioner");
      attributeValue.setStemScopeString("sub");
      
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
      //lets sync these over
      
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from mock_okta_group").select(int.class));
  
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperOktaGroup").list(GrouperOktaGroup.class).size());
      
      GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      assertTrue(1 <= grouperProvisioningOutput.getInsert());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperOktaGroup").list(GrouperOktaGroup.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperOktaUser").list(GrouperOktaUser.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperOktaMembership").list(GrouperOktaMembership.class).size());
      GrouperOktaGroup grouperOktaGroup = HibernateSession.byHqlStatic().createQuery("from GrouperOktaGroup").list(GrouperOktaGroup.class).get(0);
      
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
      
      assertEquals("test:testGroup", grouperOktaGroup.getName());
      
      GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "myOktaProvisioner");
      assertEquals(1, gcGrouperSync.getGroupCount().intValue());
      
      GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
      assertEquals(testGroup.getId(), gcGrouperSyncGroup.getGroupId());
      assertEquals(testGroup.getName(), gcGrouperSyncGroup.getGroupName());
      assertEquals(grouperOktaGroup.getId(), gcGrouperSyncGroup.getGroupAttributeValueCache2());
      
      
      //now remove one of the subjects from the testGroup
      testGroup.deleteMember(SubjectTestHelper.SUBJ1);
      
      // now run the full sync again and the member should be deleted from mock_okta_membership also
      grouperProvisioningOutput = fullProvision();
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperOktaGroup").list(GrouperOktaGroup.class).size());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperOktaUser").list(GrouperOktaUser.class).size());
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperOktaMembership").list(GrouperOktaMembership.class).size());
      
      //now add the same subject again
      testGroup.addMember(SubjectTestHelper.SUBJ1);
      grouperProvisioningOutput = fullProvision();
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperOktaGroup").list(GrouperOktaGroup.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperOktaUser").list(GrouperOktaUser.class).size());
      assertEquals(2, HibernateSession.byHqlStatic().createQuery("from GrouperOktaMembership").list(GrouperOktaMembership.class).size());
      
      //now add one subject
      testGroup.addMember(SubjectTestHelper.SUBJ3);
      
      // now run the full sync again
      grouperProvisioningOutput = fullProvision();
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      assertEquals(1, HibernateSession.byHqlStatic().createQuery("from GrouperOktaGroup").list(GrouperOktaGroup.class).size());
      assertEquals(3, HibernateSession.byHqlStatic().createQuery("from GrouperOktaUser").list(GrouperOktaUser.class).size());
      assertEquals(3, HibernateSession.byHqlStatic().createQuery("from GrouperOktaMembership").list(GrouperOktaMembership.class).size());
      
      
      // update group description and settings
      testGroup = new GroupSave(grouperSession).assignName(testGroup.getName())
          .assignUuid(testGroup.getUuid()).assignDescription("newDescription")
          .assignSaveMode(SaveMode.UPDATE).save();
      
      attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myOktaProvisioner");
      attributeValue.setTargetName("myOktaProvisioner");
      
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, testGroup);
      grouperProvisioningOutput = fullProvision();
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
      GrouperOktaGroup groupWithUpdatedDescription = HibernateSession.byHqlStatic().createQuery("from GrouperOktaGroup").list(GrouperOktaGroup.class).get(0);
      assertEquals("newDescription", groupWithUpdatedDescription.getDescription());
      
      //now delete the group and sync again
      testGroup.delete();
      
      grouperProvisioningOutput = fullProvision();
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperOktaGroup").list(GrouperOktaGroup.class).size());
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperOktaUser").list(GrouperOktaUser.class).size());
      assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperOktaMembership").list(GrouperOktaMembership.class).size());
      
    } finally {
      
    }

  }
  
  public void atestFullSyncOktaReal() throws IOException {
    
    OktaProvisionerTestUtils.setupOktaExternalSystem();
    
    OktaProvisionerTestUtils.configureOktaProvisioner(
        new OktaProvisionerTestConfigInput()
        .addExtraConfig("deleteEntities", "true")
        .addExtraConfig("deleteEntitiesIfGrouperDeleted", "true"));
    
    GrouperStartup.startup();
    
    if (startTomcat) {
      CommandLineExec commandLineExec = tomcatStart();
    }
    
    try {
      // this will create tables
      List<GrouperOktaGroup> grouperOktaGroups = GrouperOktaApiCommands.retrieveOktaGroups("myOkta", null, null);
  
      GrouperSession grouperSession = GrouperSession.startRootSession();
      
      Stem stem = new StemSave(grouperSession).assignName("test").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
      
      testGroup.addMember(SubjectTestHelper.SUBJ0, false);
      testGroup.addMember(SubjectTestHelper.SUBJ1, false);
      
      GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("myOktaProvisioner");
      attributeValue.setTargetName("myOktaProvisioner");
      attributeValue.setStemScopeString("sub");
      
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
      GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      assertTrue(1 <= grouperProvisioningOutput.getInsert());
      
      testGroup.addMember(SubjectTestHelper.SUBJ3, false);
      grouperProvisioningOutput = fullProvision();
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      assertEquals(1, grouperProvisioningOutput.getInsert());
      
    } finally {
      
    }

  }

}
