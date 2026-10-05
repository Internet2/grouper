package edu.internet2.middleware.grouper.app.okta;

import java.io.IOException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Member;
import edu.internet2.middleware.grouper.MemberFinder;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.StemSave;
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
import junit.textui.TestRunner;


public class GrouperOktaProvisionerTest extends GrouperProvisioningBaseTest {
  
  /**
   * 
   * @param args
   */
  public static void main(String[] args) {
    
    GrouperStartup.startup();
    TestRunner.run(new GrouperOktaProvisionerTest("testOktaFullSyncCapturesOrphanTargetEntities"));
    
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
