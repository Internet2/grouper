package edu.internet2.middleware.grouper.app.sqlProvisioning;

import edu.internet2.middleware.grouper.StemFinder;
import edu.internet2.middleware.grouper.attr.assign.AttributeAssign;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.hibernate.criterion.Restrictions;

import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.Database;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.Table;

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Member;
import edu.internet2.middleware.grouper.MemberFinder;
import edu.internet2.middleware.grouper.RegistrySubject;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.StemSave;
import edu.internet2.middleware.grouper.SubjectFinder;
import edu.internet2.middleware.grouper.app.ldapProvisioning.LdapProvisionerTestUtils;
import edu.internet2.middleware.grouper.app.ldapProvisioning.ldapSyncDao.LdapSyncDaoForLdap;
import edu.internet2.middleware.grouper.app.loader.GrouperLoader;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderConfig;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderStatus;
import edu.internet2.middleware.grouper.app.loader.db.Hib3GrouperLoaderLog;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioner;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningAttributeNames;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningAttributeValue;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningBaseTest;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningLogicIncremental;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningOutput;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningService;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningType;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningConsumer;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningEntity;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningEntityWrapper;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningGroup;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningGroupWrapper;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningMembership;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningMembershipWrapper;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningObjectChange;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningObjectChangeAction;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoDeleteGroupsRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoInsertGroupsRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveAllEntitiesRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveAllEntitiesResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveAllGroupsRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveAllGroupsResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveGroupsRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoRetrieveGroupsResponse;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoUpdateGroupsRequest;
import edu.internet2.middleware.grouper.app.provisioning.targetDao.TargetDaoUpdateGroupsResponse;
import edu.internet2.middleware.grouper.app.scim.ScimProvisionerTestUtils;
import edu.internet2.middleware.grouper.app.usdu.UsduJob;
import edu.internet2.middleware.grouper.attr.AttributeDefSave;
import edu.internet2.middleware.grouper.cache.GrouperCacheUtils;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.cfg.dbConfig.GrouperDbConfig;
import edu.internet2.middleware.grouper.changeLog.esb.consumer.EsbConsumer;
import edu.internet2.middleware.grouper.dataField.GrouperDataProviderFullSyncJob;
import edu.internet2.middleware.grouper.dataField.GrouperDataProviderIncrementalSyncJob;
import edu.internet2.middleware.grouper.dataField.GrouperDataProviderTest;
import edu.internet2.middleware.grouper.ddl.DdlUtilsChangeDatabase;
import edu.internet2.middleware.grouper.ddl.DdlVersionBean;
import edu.internet2.middleware.grouper.ddl.GrouperDdlUtils;
import edu.internet2.middleware.grouper.ddl.GrouperTestDdl;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.helper.SubjectTestHelper;
import edu.internet2.middleware.grouper.hibernate.HibernateSession;
import edu.internet2.middleware.grouper.internal.dao.hib3.Hib3MemberDAO;
import edu.internet2.middleware.grouper.internal.util.GrouperUuid;
import edu.internet2.middleware.grouper.ldap.LdapAttribute;
import edu.internet2.middleware.grouper.ldap.LdapModificationItem;
import edu.internet2.middleware.grouper.ldap.LdapModificationResult;
import edu.internet2.middleware.grouper.ldap.LdapModificationType;
import edu.internet2.middleware.grouper.misc.GrouperFailsafe;
import edu.internet2.middleware.grouper.misc.GrouperStartup;
import edu.internet2.middleware.grouper.misc.M;
import edu.internet2.middleware.grouper.misc.SaveMode;
import edu.internet2.middleware.grouper.privs.AccessPrivilege;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.collections.MultiKey;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSync;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncDao;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncDependencyGroupGroupDao;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncDependencyGroupUserDao;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncErrorCode;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncGroup;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncJob;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncJobState;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMember;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMembership;
import edu.internet2.middleware.grouperClient.util.GrouperClientConfig;
import org.apache.commons.lang3.StringUtils;
import edu.internet2.middleware.subject.Subject;
import edu.internet2.middleware.subject.SubjectNotFoundException;
import edu.internet2.middleware.subject.SubjectNotUniqueException;
import junit.textui.TestRunner;

/**
 * 
 * @author mchyzer
 *
 */
public class SqlProvisionerTest extends GrouperProvisioningBaseTest {

  /**
   * 
   */
  @Override
  public String defaultConfigId() {
    return "sqlProvTest";
  }

  /**
   * 
   * @param args
   */
  public static void main(String[] args) {
    
//    GrouperStartup.startup();
//    
//    GrouperSession grouperSession = GrouperSession.startRootSession();
//
//    //RegistryReset rr = new RegistryReset();
//
//   // rr._addSubjects();
//
//    
//
//    
//    SqlMembershipProvisionerTest sqlMembershipProvisionerTest = new SqlMembershipProvisionerTest();
//    sqlMembershipProvisionerTest.ensureTableSyncTables();
//
//    new GcDbAccess().sql("delete from testgrouper_prov_group");
//    new GcDbAccess().sql("delete from testgrouper_prov_mship0");
//    new GcDbAccess().sql("delete from testgrouper_prov_mship1");
//
//    sqlMembershipProvisionerTest.grouperSession = grouperSession;
//    sqlMembershipProvisionerTest.testSimpleGroupMembershipProvisioningFull_1();

    GrouperStartup.startup();
    // testSimpleGroupLdapPa
    TestRunner.run(new SqlProvisionerTest("testSimpleGroupLdapPaDuplicateTargetEntityMatchingError"));
//    TestRunner.run(new SqlProvisionerTest("testSimpleGroupLdapPa"));
    
  }
  
  public SqlProvisionerTest() {
    super();
    // TODO Auto-generated constructor stub
  }

  /**
   * 
   * @param name
   */
  public SqlProvisionerTest(String name) {
    super(name);
  }

  /**
   * grouper session
   */
  private GrouperSession grouperSession = null;

  /**
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#setUp()
   */
  @Override
  protected void setUp() {
    super.setUp();
    
    try {

      this.grouperSession = GrouperSession.startRootSession();
      
      ensureTableSyncTables();
  
      new GcDbAccess().sql("delete from testgrouper_pro_ldap_group_attr").executeSql();
      new GcDbAccess().sql("delete from testgrouper_pro_ldap_group_att1").executeSql();
      new GcDbAccess().sql("delete from testgrouper_prov_ldap_group").executeSql();
      new GcDbAccess().sql("delete from testgrouper_prov_ldap_group1").executeSql();
      new GcDbAccess().sql("delete from testgrouper_pro_dap_entity_attr").executeSql();
      new GcDbAccess().sql("delete from testgrouper_pro_dap_entity_att1").executeSql();
      new GcDbAccess().sql("delete from testgrouper_prov_ldap_entity").executeSql();
      new GcDbAccess().sql("delete from testgrouper_prov_ldap_entity1").executeSql();
      new GcDbAccess().sql("delete from testgrouper_prov_group").executeSql();
      new GcDbAccess().sql("delete from testgrouper_prov_entity").executeSql();
      new GcDbAccess().sql("delete from testgrouper_prov_mship0").executeSql();
      new GcDbAccess().sql("delete from testgrouper_prov_mship1").executeSql();
      new GcDbAccess().sql("delete from testgrouper_prov_mship2").executeSql();
      new GcDbAccess().sql("delete from testgrouper_prov_mship3").executeSql();
      
      failsafeGroups.clear();
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
    
  }

  /**
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#tearDown()
   */
  @Override
  protected void tearDown() {
    super.tearDown();
    
    GrouperClientConfig.retrieveConfig().propertiesOverrideMap().clear();
    
// TODO   dropTableSyncTables();
    GrouperSession.stopQuietly(this.grouperSession);

  }

  /**
   * 
   */
  public void dropTableSyncTables() {
    
    dropTableSyncTable("testgrouper_pro_ldap_group_attr");
    dropTableSyncTable("testgrouper_pro_ldap_group_attr1");
    dropTableSyncTable("testgrouper_prov_ldap_group");
    dropTableSyncTable("testgrouper_prov_ldap_group1");
    dropTableSyncTable("testgrouper_pro_dap_entity_attr");
    dropTableSyncTable("testgrouper_pro_dap_entity_attr1");
    dropTableSyncTable("testgrouper_prov_ldap_entity");
    dropTableSyncTable("testgrouper_prov_ldap_entity1");
    dropTableSyncTable("testgrouper_prov_group");
    dropTableSyncTable("testgrouper_prov_mship0");
    dropTableSyncTable("testgrouper_prov_mship1");
    
  }
  
  public void testSqlProvisionerWithDeleteMembershipsIfGroupUnmarkedProvisionableFalseFull() {
    sqlProvisionerWithDeleteMembershipsIfGroupUnmarkedProvisionableFalse(true);
  }

  public void testSqlProvisionerWithDeleteMembershipsIfGroupUnmarkedProvisionableFalseIncremental() {
    sqlProvisionerWithDeleteMembershipsIfGroupUnmarkedProvisionableFalse(false);
  }
  
  public void sqlProvisionerWithDeleteMembershipsIfGroupUnmarkedProvisionableFalse(boolean isFull) {
    
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignMembershipTableName("testgrouper_prov_mship0")
        .assignMembershipAttributeCount(2)
    );

    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.deleteMembershipsIfGroupUnmarkedProvisionable").value("false").store();

    if (!isFull) {
      fullProvision();
      incrementalProvision();
    }
    
    new StemSave(this.grouperSession).assignName("test").save();
    
    // mark some groups to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test:testGroup2").save();
    Group testGroup3 = new GroupSave(this.grouperSession).assignName("test:testGroup3").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0);
    testGroup.addMember(SubjectTestHelper.SUBJ1);
    
    testGroup2.addMember(SubjectTestHelper.SUBJ0);
    testGroup2.addMember(SubjectTestHelper.SUBJ2);
    
    testGroup3.addMember(SubjectTestHelper.SUBJ1);
    testGroup3.addMember(SubjectTestHelper.SUBJ2);
    
    final GrouperProvisioningAttributeValue attributeValueProvision = new GrouperProvisioningAttributeValue();
    attributeValueProvision.setDirectAssignment(true);
    attributeValueProvision.setDoProvision("sqlProvTest");
    attributeValueProvision.setTargetName("sqlProvTest");
    
    final GrouperProvisioningAttributeValue attributeValueNotProvision = new GrouperProvisioningAttributeValue();
    attributeValueNotProvision.setDirectAssignment(true);
    attributeValueNotProvision.setDoProvision(null);
    attributeValueNotProvision.setTargetName("sqlProvTest");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValueProvision, testGroup);
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValueProvision, testGroup2);
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValueProvision, testGroup3);
    
    //lets sync these over

    if (isFull) {
      fullProvision();
    } else {
      incrementalProvision();
    }
    
    String sql = "select group_name, subject_id from testgrouper_prov_mship0";
    
    List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    Set<MultiKey> membershipsInTable = new HashSet<MultiKey>();    
    for (Object[] row: dataInTable) {
      membershipsInTable.add(new MultiKey(row));
    }
    
    assertEquals(6, membershipsInTable.size());
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "test.subject.0")));
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "test.subject.1")));
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup2", "test.subject.0")));
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup2", "test.subject.2")));
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup3", "test.subject.1")));
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup3", "test.subject.2")));

    
    // mark as do not provision
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValueNotProvision, testGroup);
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValueNotProvision, testGroup2);

    if (isFull) {
      fullProvision();
    } else {
      incrementalProvision();
    }
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    membershipsInTable = new HashSet<MultiKey>();    
    for (Object[] row: dataInTable) {
      membershipsInTable.add(new MultiKey(row));
    }
    
    assertEquals(6, membershipsInTable.size());
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "test.subject.0")));
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "test.subject.1")));
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup2", "test.subject.0")));
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup2", "test.subject.2")));
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup3", "test.subject.1")));
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup3", "test.subject.2")));

    // check group sync objects
    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");
    assertFalse(gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId()).isProvisionable());
    assertFalse(gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup2.getId()).isProvisionable());
    assertTrue(gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup3.getId()).isProvisionable());
    
    // membership changes shouldn't update unmarked groups
    testGroup.addMember(SubjectTestHelper.SUBJ3);
    testGroup2.addMember(SubjectTestHelper.SUBJ3);
    testGroup3.addMember(SubjectTestHelper.SUBJ3);
    testGroup.deleteMember(SubjectTestHelper.SUBJ0);
    
    if (isFull) {
      fullProvision();
    } else {
      incrementalProvision();
    }
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    membershipsInTable = new HashSet<MultiKey>();    
    for (Object[] row: dataInTable) {
      membershipsInTable.add(new MultiKey(row));
    }
    
    assertEquals(7, membershipsInTable.size());
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "test.subject.0")));
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "test.subject.1")));
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup2", "test.subject.0")));
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup2", "test.subject.2")));
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup3", "test.subject.1")));
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup3", "test.subject.2")));
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup3", "test.subject.3")));

    // check group sync objects
    gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");
    assertFalse(gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId()).isProvisionable());
    assertFalse(gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup2.getId()).isProvisionable());
    assertTrue(gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup3.getId()).isProvisionable());
    
    
    // delete groups
    testGroup.delete();
    testGroup3.delete();
    
    if (isFull) {
      fullProvision();
    } else {
      incrementalProvision();
    }

    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    membershipsInTable = new HashSet<MultiKey>();    
    for (Object[] row: dataInTable) {
      membershipsInTable.add(new MultiKey(row));
    }
    
    assertEquals(2, membershipsInTable.size());
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup2", "test.subject.0")));
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup2", "test.subject.2")));

    // check group sync objects
    gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");
    assertFalse(gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId()).isProvisionable());
    assertFalse(gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup2.getId()).isProvisionable());
    assertFalse(gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup3.getId()).isProvisionable());
  }

  
  public void testSimpleMembershipGroupNameSubjectId() {
    
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignMembershipTableName("testgrouper_prov_mship0")
//        .assignMembershipTableIdColumn("group_name, subject_id")
//        .assignMembershipGroupForeignKeyColumn("group_name")
//        .assignMembershipEntityForeignKeyColumn("subject_id")
        .assignMembershipAttributeCount(2)
    );

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    Stem stem2 = new StemSave(this.grouperSession).assignName("test2").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test2:testGroup2").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
    testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    //AttributeAssign attributeAssign = stem.getAttributeDelegate().addAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker()).getAttributeAssign();
    //attributeAssign.getAttributeValueDelegate().assignValueString(GrouperProvisioningAttributeNames.retrieveAttributeDefNameDoProvision())
    
    //lets sync these over
    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    String sql = "select group_name, subject_id from testgrouper_prov_mship0";
    
    List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> membershipsInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      membershipsInTable.add(new MultiKey(row));
    }
    
    assertEquals(2, membershipsInTable.size());
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "test.subject.0")));
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "test.subject.1")));

  }
  
  public void testMembershipGroupNameSubjectIdWithDataFieldFull() {
    internal_testMembershipGroupNameSubjectIdWithDataField(true);
  }
  
  public void testMembershipGroupNameSubjectIdWithDataFieldIncremental() {
    internal_testMembershipGroupNameSubjectIdWithDataField(false);
  }
  
  private void internal_testMembershipGroupNameSubjectIdWithDataField(boolean isFull) {
    
    // setup
    GrouperDataProviderTest.createTableAffiliation();
    GrouperDataProviderTest.createTableAttributesMulti();
    GrouperDataProviderTest.createTableChangeLog();
    
    // configure data fields
    List<List<Object>> batchBindVars = new ArrayList<List<Object>>();
    batchBindVars.add(GrouperUtil.toList("test.subject.0", "123"));
    batchBindVars.add(GrouperUtil.toList("test.subject.0", "234"));
    batchBindVars.add(GrouperUtil.toList("test.subject.1", "123"));
    batchBindVars.add(GrouperUtil.toList("test.subject.1", "456"));
    batchBindVars.add(GrouperUtil.toList("test.subject.2", "234"));
    batchBindVars.add(GrouperUtil.toList("test.subject.3", "789"));
    batchBindVars.add(GrouperUtil.toList("test.subject.3", "456"));
    new GcDbAccess().sql("insert into testgrouper_field_attr_multi (subject_id, attribute_value) values (?, ?)").batchBindVars(batchBindVars).executeBatchSql();
    
    batchBindVars.clear();
    
    batchBindVars.add(GrouperUtil.toList("test.subject.0", "staff", "T", "engl"));
    batchBindVars.add(GrouperUtil.toList("test.subject.0", "alum", "T", "math"));
    batchBindVars.add(GrouperUtil.toList("test.subject.0", "affiliate", "T", "span"));
    batchBindVars.add(GrouperUtil.toList("test.subject.1", "stu", "F", "comp"));
    batchBindVars.add(GrouperUtil.toList("test.subject.1", "contr", "T", "phys"));
    batchBindVars.add(GrouperUtil.toList("test.subject.3", "fac", "T", "engl"));
    batchBindVars.add(GrouperUtil.toList("test.subject.3", "staff", "T", "math"));
    new GcDbAccess().sql("insert into testgrouper_field_row_affil (subject_id, affiliation_code, active, org) values (?, ?, ?, ?)").batchBindVars(batchBindVars).executeBatchSql();
    
    if (isFull) {
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("otherJob.dataProvider1.class").value("edu.internet2.middleware.grouper.dataField.GrouperDataProviderFullSyncJob").store();
    } else {
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("otherJob.dataProvider1.class").value("edu.internet2.middleware.grouper.dataField.GrouperDataProviderIncrementalSyncJob").store();
    }
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("otherJob.dataProvider1.dataProviderConfigId").value("idm").store();

    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperPrivacyRealm.public.privacyRealmName").value("public").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperPrivacyRealm.public.privacyRealmPublic").value("true").store();
        
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.jobNumber.fieldAliases").value("jobNumber, jobNumberAlias").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.jobNumber.fieldDataType").value("integer").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.jobNumber.fieldDataStorePit").value("true").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.jobNumber.fieldMultiValued").value("true").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.jobNumber.fieldPrivacyRealm").value("public").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.jobNumber.descriptionHtml").value("<b>description html </b>").store();

    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.title.fieldAliases").value("title, titleAlias").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.title.fieldDataType").value("string").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.title.fieldDataStorePit").value("true").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.title.fieldMultiValued").value("false").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.title.fieldPrivacyRealm").value("public").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.title.descriptionHtml").value("<b>description html </b>").store();
    
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationCode.fieldAliases").value("affiliationCode, affiliationCodeAlias").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationCode.fieldDataStructure").value("rowColumn").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationCode.fieldPrivacyRealm").value("public").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationCode.descriptionHtml").value("<b>description html </b>").store();

    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationActive.fieldAliases").value("affiliationActive").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationActive.fieldDataStructure").value("rowColumn").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationActive.fieldDataType").value("boolean").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationActive.fieldPrivacyRealm").value("public").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationActive.descriptionHtml").value("<b>description html </b>").store();

    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationOrg.fieldAliases").value("affiliationOrg, affiliationOrgAlias").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationOrg.fieldDataStructure").value("rowColumn").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationOrg.fieldPrivacyRealm").value("public").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationOrg.descriptionHtml").value("<b>description html </b>").store();
    
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationCode2.fieldAliases").value("affiliationCode2, affiliationCodeAlias2").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationCode2.fieldDataStructure").value("rowColumn").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationCode2.fieldPrivacyRealm").value("public").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationCode2.descriptionHtml").value("<b>description html </b>").store();

    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationActive2.fieldAliases").value("affiliationActive2").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationActive2.fieldDataStructure").value("rowColumn").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationActive2.fieldDataType").value("boolean").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationActive2.fieldPrivacyRealm").value("public").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationActive2.descriptionHtml").value("<b>description html </b>").store();

    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationOrg2.fieldAliases").value("affiliationOrg2, affiliationOrgAlias2").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationOrg2.fieldDataStructure").value("rowColumn").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationOrg2.fieldPrivacyRealm").value("public").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationOrg2.descriptionHtml").value("<b>description html </b>").store();

    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation.rowPrivacyRealm").value("public").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation.rowAliases").value("affiliation, affiliationAlias").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation.rowNumberOfDataFields").value("3").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation.rowDataField.0.colDataFieldConfigId").value("affiliationCode").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation.rowDataField.0.rowKeyField").value("true").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation.rowDataField.1.colDataFieldConfigId").value("affiliationActive").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation.rowDataField.2.colDataFieldConfigId").value("affiliationOrg").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation.descriptionHtml").value("<b>description html </b>").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation.rowDataStorePit").value("true").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation.rowDataStorePitDays").value("800").store();

    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation2.rowPrivacyRealm").value("public").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation2.rowAliases").value("affiliation2, affiliationAlias2").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation2.rowNumberOfDataFields").value("3").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation2.rowDataField.0.colDataFieldConfigId").value("affiliationCode2").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation2.rowDataField.0.rowKeyField").value("true").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation2.rowDataField.1.colDataFieldConfigId").value("affiliationActive2").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation2.rowDataField.2.colDataFieldConfigId").value("affiliationOrg2").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation2.descriptionHtml").value("<b>description html </b>").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation2.rowDataStorePit").value("true").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation2.rowDataStorePitDays").value("800").store();
    
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProvider.idm.name").value("idm").store();

    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttr.providerConfigId").value("idm").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttr.providerQueryType").value("sql").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttr.providerQuerySqlConfigId").value("grouper").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttr.providerQuerySqlQuery").value("SELECT 'test.subject.0' AS subject_id, 'title0' AS title UNION ALL SELECT 'test.subject.1', 'title1' UNION ALL SELECT 'test.subject.2', 'title2'").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttr.providerQueryDataStructure").value("attribute").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttr.providerQuerySubjectIdAttribute").value("subject_id").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttr.providerQuerySubjectIdType").value("subjectId").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttr.providerQuerySubjectSourceId").value("jdbc").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttr.providerQueryNumberOfDataFields").value("1").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttr.providerQueryDataField.0.providerDataFieldConfigId").value("title").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttr.providerQueryDataField.0.providerDataFieldMappingType").value("attribute").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttr.providerQueryDataField.0.providerDataFieldAttribute").value("title").store();
    
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttrMulti.providerConfigId").value("idm").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttrMulti.providerQueryType").value("sql").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttrMulti.providerQuerySqlConfigId").value("grouper").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttrMulti.providerQuerySqlQuery").value("select subject_id, attribute_value as job_number from testgrouper_field_attr_multi").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttrMulti.providerQueryDataStructure").value("attribute").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttrMulti.providerQuerySubjectIdAttribute").value("subject_id").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttrMulti.providerQuerySubjectIdType").value("subjectId").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttrMulti.providerQuerySubjectSourceId").value("jdbc").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttrMulti.providerQueryNumberOfDataFields").value("1").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttrMulti.providerQueryDataField.0.providerDataFieldConfigId").value("jobNumber").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttrMulti.providerQueryDataField.0.providerDataFieldMappingType").value("attribute").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAttrMulti.providerQueryDataField.0.providerDataFieldAttribute").value("job_number").store();

    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerConfigId").value("idm").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryType").value("sql").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQuerySqlConfigId").value("grouper").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQuerySqlQuery").value("select subject_id, affiliation_code, active, org from testgrouper_field_row_affil").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryDataStructure").value("row").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryRowConfigId").value("affiliation").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQuerySubjectIdAttribute").value("subject_id").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQuerySubjectIdType").value("subjectId").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQuerySubjectSourceId").value("jdbc").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryNumberOfDataFields").value("3").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryDataField.0.providerDataFieldConfigId").value("affiliationCode").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryDataField.0.providerDataFieldMappingType").value("attribute").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryDataField.0.providerDataFieldAttribute").value("affiliation_code").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryDataField.1.providerDataFieldConfigId").value("affiliationActive").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryDataField.1.providerDataFieldMappingType").value("attribute").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryDataField.1.providerDataFieldAttribute").value("active").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryDataField.2.providerDataFieldConfigId").value("affiliationOrg").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryDataField.2.providerDataFieldMappingType").value("attribute").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryDataField.2.providerDataFieldAttribute").value("org").store();
        
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations2.providerConfigId").value("idm").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations2.providerQueryType").value("sql").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations2.providerQuerySqlConfigId").value("grouper").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations2.providerQuerySqlQuery").value("SELECT 'test.subject.2' AS subject_id, 'staff' AS affiliation_code, 'F' as active, 'engl' as org").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations2.providerQueryDataStructure").value("row").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations2.providerQueryRowConfigId").value("affiliation2").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations2.providerQuerySubjectIdAttribute").value("subject_id").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations2.providerQuerySubjectIdType").value("subjectId").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations2.providerQuerySubjectSourceId").value("jdbc").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations2.providerQueryNumberOfDataFields").value("3").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations2.providerQueryDataField.0.providerDataFieldConfigId").value("affiliationCode2").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations2.providerQueryDataField.0.providerDataFieldMappingType").value("attribute").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations2.providerQueryDataField.0.providerDataFieldAttribute").value("affiliation_code").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations2.providerQueryDataField.1.providerDataFieldConfigId").value("affiliationActive2").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations2.providerQueryDataField.1.providerDataFieldMappingType").value("attribute").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations2.providerQueryDataField.1.providerDataFieldAttribute").value("active").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations2.providerQueryDataField.2.providerDataFieldConfigId").value("affiliationOrg2").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations2.providerQueryDataField.2.providerDataFieldMappingType").value("attribute").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations2.providerQueryDataField.2.providerDataFieldAttribute").value("org").store();
    
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderChangeLogQuery.cl1.providerConfigId").value("idm").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderChangeLogQuery.cl1.providerChangeLogQueryType").value("sql").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderChangeLogQuery.cl1.providerChangeLogQuerySqlConfigId").value("grouper").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderChangeLogQuery.cl1.providerChangeLogQuerySqlQuery").value("select id, subject_id, create_timestamp1 from testgrouper_dp_changelog").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderChangeLogQuery.cl1.providerChangeLogQueryPrimaryKeyAttribute").value("id").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderChangeLogQuery.cl1.providerChangeLogQueryTimestampAttribute").value("create_timestamp1").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderChangeLogQuery.cl1.providerChangeLogQuerySubjectIdAttribute").value("subject_id").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderChangeLogQuery.cl1.providerChangeLogQuerySubjectIdType").value("subjectId").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderChangeLogQuery.cl1.providerChangeLogQuerySubjectSourceId").value("jdbc").store();
        
    // configure provisioner
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignMembershipTableName("testgrouper_prov_mship0")
        .assignMembershipAttributeCount(2)
        .assignCacheDataFieldTranslation(true)
    );
    
    if (!isFull) {
      // init stuff
      incrementalProvision();
    }
    
    // load data
    if (isFull) {
      GrouperDataProviderFullSyncJob.runDaemonStandalone("OTHER_JOB_dataProvider1");
    } else {
      List<List<Object>> batchBindVarsChangeLog = new ArrayList<List<Object>>();

      batchBindVarsChangeLog.add(GrouperUtil.toList(1, "test.subject.0", new Date()));
      batchBindVarsChangeLog.add(GrouperUtil.toList(2, "test.subject.1", new Date()));
      batchBindVarsChangeLog.add(GrouperUtil.toList(3, "test.subject.2", new Date()));
      batchBindVarsChangeLog.add(GrouperUtil.toList(4, "test.subject.3", new Date()));
      
      new GcDbAccess().sql("insert into testgrouper_dp_changelog (id, subject_id, create_timestamp1) values (?, ?, ?)").batchBindVars(batchBindVarsChangeLog).executeBatchSql();
            
      GrouperDataProviderIncrementalSyncJob.runDaemonStandalone("OTHER_JOB_dataProvider1");
    }
    
    assertEquals(3, new GcDbAccess().sql("select count(1) from grouper_data_field_assign_v where subject_id = 'test.subject.0'").select(int.class).intValue());
    assertEquals(3, new GcDbAccess().sql("select count(1) from grouper_data_row_assign_v where subject_id = 'test.subject.0' and data_row_config_id = 'affiliation'").select(int.class).intValue());

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    Stem stem2 = new StemSave(this.grouperSession).assignName("test2").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test2:testGroup2").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    testGroup.addMember(SubjectTestHelper.SUBJ2, false);
    
    testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
    
    Member member0 = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ0, false);
    Member member1 = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ1, false);
    Member member2 = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ2, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
    
    //lets sync these over
    if (isFull) {
      GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    } else {
      incrementalProvision();
    }
    
    String sql = "select group_name, subject_id from testgrouper_prov_mship0";
    
    List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> membershipsInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      membershipsInTable.add(new MultiKey(row));
    }
    
    assertEquals(3, membershipsInTable.size());
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "test.subject.0")));
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "test.subject.1")));
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "test.subject.2")));

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");
    GcGrouperSyncMember gcGrouperSyncMember0 = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member0.getId());
    GcGrouperSyncMember gcGrouperSyncMember1 = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member1.getId());
    GcGrouperSyncMember gcGrouperSyncMember2 = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member2.getId());
    assertEquals("test.subject.0 - title0 - [123, 234] - engl - ", gcGrouperSyncMember0.getEntityAttributeValueCache0());
    assertEquals("test.subject.1 - title1 - [123, 456] - comp - ", gcGrouperSyncMember1.getEntityAttributeValueCache0());
    assertEquals("test.subject.2 - title2 - [234] -  - engl", gcGrouperSyncMember2.getEntityAttributeValueCache0());
  }
  
  public void testFullWithUnresolvableDontInsertAndDontRemove() {
    
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignMembershipTableName("testgrouper_prov_mship0")
        .assignMembershipAttributeCount(2)
    );

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test:testGroup2").save();
    
    RegistrySubject.add(grouperSession, "newsubj1", "person", "newsubj1 name", "newsubj1 name", "newsubj1", null, null);

    Subject newsubj1 = SubjectFinder.findById("newsubj1", true);
    
    testGroup.addMember(newsubj1);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    String sql = "select group_name, subject_id from testgrouper_prov_mship0";
    
    {
      List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
      Set<MultiKey> membershipsInTable = new HashSet<MultiKey>();
      
      for (Object[] row: dataInTable) {
        membershipsInTable.add(new MultiKey(row));
      }
      
      assertEquals(1, membershipsInTable.size());
      assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "newsubj1")));
    }
    
    // don't insert and don't remove
    testGroup2.addMember(newsubj1);
    deleteSubject(newsubj1, true);
    grouperProvisioningOutput = fullProvision();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    {
      List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
      Set<MultiKey> membershipsInTable = new HashSet<MultiKey>();
      
      for (Object[] row: dataInTable) {
        membershipsInTable.add(new MultiKey(row));
      }
      
      assertEquals(1, membershipsInTable.size());
      assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "newsubj1")));
    }
    
    // delete membership should still work
    testGroup.deleteMember(newsubj1);
    grouperProvisioningOutput = fullProvision();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    {
      List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
      Set<MultiKey> membershipsInTable = new HashSet<MultiKey>();
      
      for (Object[] row: dataInTable) {
        membershipsInTable.add(new MultiKey(row));
      }
      
      assertEquals(0, membershipsInTable.size());
    }
  }
  
  public void testIncrementalWithUnresolvableDontInsertAndDontRemove() {
    
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignMembershipTableName("testgrouper_prov_mship0")
        .assignMembershipAttributeCount(2)
    );
    
    // init stuff
    incrementalProvision();

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test:testGroup2").save();
    
    RegistrySubject.add(grouperSession, "newsubj1", "person", "newsubj1 name", "newsubj1 name", "newsubj1", null, null);

    Subject newsubj1 = SubjectFinder.findById("newsubj1", true);
    
    testGroup.addMember(newsubj1);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    incrementalProvision();
    
    String sql = "select group_name, subject_id from testgrouper_prov_mship0";
    
    {
      List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
      Set<MultiKey> membershipsInTable = new HashSet<MultiKey>();
      
      for (Object[] row: dataInTable) {
        membershipsInTable.add(new MultiKey(row));
      }
      
      assertEquals(1, membershipsInTable.size());
      assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "newsubj1")));
    }
    
    // don't insert and don't remove
    testGroup2.addMember(newsubj1);
    deleteSubject(newsubj1, true);
    incrementalProvision();
    
    {
      List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
      Set<MultiKey> membershipsInTable = new HashSet<MultiKey>();
      
      for (Object[] row: dataInTable) {
        membershipsInTable.add(new MultiKey(row));
      }
      
      assertEquals(1, membershipsInTable.size());
      assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "newsubj1")));
    }
    
    // delete membership should still work
    testGroup.deleteMember(newsubj1);
    incrementalProvision();
    
    {
      List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
      Set<MultiKey> membershipsInTable = new HashSet<MultiKey>();
      
      for (Object[] row: dataInTable) {
        membershipsInTable.add(new MultiKey(row));
      }
      
      assertEquals(0, membershipsInTable.size());
    }
  }
  
  public void testPennDentalDatabase() {
    
    
    SqlProvisionerTestUtils.configureSqlProvisionerDentalDatabase(new SqlProvisionerTestConfigInput());
    
    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    incrementalProvision();
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    //lets sync these over
    incrementalProvision();
    
    assertEquals(1, new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_group").select(int.class).intValue());
    assertEquals(2, new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_entity").select(int.class).intValue());
    assertEquals(2, new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_mship3").select(int.class).intValue());
    
    testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup1").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ2, false);
    incrementalProvision();
    
    assertEquals(2, new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_group").select(int.class).intValue());
    assertEquals(3, new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_entity").select(int.class).intValue());
    assertEquals(4, new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_mship3").select(int.class).intValue());
  }
  
  public void testFullWithUnresolvableInsertAndDontRemove() {
    
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignMembershipTableName("testgrouper_prov_mship0")
        .assignMembershipAttributeCount(2)
        .addExtraConfig("unresolvableSubjectsInsert", "true")
    );

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test:testGroup2").save();
    
    RegistrySubject.add(grouperSession, "newsubj1", "person", "newsubj1 name", "newsubj1 name", "newsubj1", null, null);

    Subject newsubj1 = SubjectFinder.findById("newsubj1", true);
    
    testGroup.addMember(newsubj1);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    String sql = "select group_name, subject_id from testgrouper_prov_mship0";
    
    {
      List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
      Set<MultiKey> membershipsInTable = new HashSet<MultiKey>();
      
      for (Object[] row: dataInTable) {
        membershipsInTable.add(new MultiKey(row));
      }
      
      assertEquals(1, membershipsInTable.size());
      assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "newsubj1")));
    }
    
    // insert and don't remove
    testGroup2.addMember(newsubj1);
    deleteSubject(newsubj1, true);
    grouperProvisioningOutput = fullProvision();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    {
      List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
      Set<MultiKey> membershipsInTable = new HashSet<MultiKey>();
      
      for (Object[] row: dataInTable) {
        membershipsInTable.add(new MultiKey(row));
      }
      
      assertEquals(2, membershipsInTable.size());
      assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "newsubj1")));
      assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup2", "newsubj1")));
    }
  }
  
  public void testIncrementalWithUnresolvableInsertAndDontRemove() {
    
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignMembershipTableName("testgrouper_prov_mship0")
        .assignMembershipAttributeCount(2)
        .addExtraConfig("unresolvableSubjectsInsert", "true")
    );

    // init stuff
    incrementalProvision();
    
    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test:testGroup2").save();
    
    RegistrySubject.add(grouperSession, "newsubj1", "person", "newsubj1 name", "newsubj1 name", "newsubj1", null, null);

    Subject newsubj1 = SubjectFinder.findById("newsubj1", true);
    
    testGroup.addMember(newsubj1);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    incrementalProvision();
    
    String sql = "select group_name, subject_id from testgrouper_prov_mship0";
    
    {
      List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
      Set<MultiKey> membershipsInTable = new HashSet<MultiKey>();
      
      for (Object[] row: dataInTable) {
        membershipsInTable.add(new MultiKey(row));
      }
      
      assertEquals(1, membershipsInTable.size());
      assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "newsubj1")));
    }
    
    // insert and don't remove
    testGroup2.addMember(newsubj1);
    deleteSubject(newsubj1, true);
    incrementalProvision();
    
    {
      List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
      Set<MultiKey> membershipsInTable = new HashSet<MultiKey>();
      
      for (Object[] row: dataInTable) {
        membershipsInTable.add(new MultiKey(row));
      }
      
      assertEquals(2, membershipsInTable.size());
      assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "newsubj1")));
      assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup2", "newsubj1")));
    }
  }
  
  public void testFullWithUnresolvableRemove() {
    
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignMembershipTableName("testgrouper_prov_mship0")
        .assignMembershipAttributeCount(2)
        .addExtraConfig("unresolvableSubjectsRemove", "true")
    );

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test:testGroup2").save();
    
    RegistrySubject.add(grouperSession, "newsubj1", "person", "newsubj1 name", "newsubj1 name", "newsubj1", null, null);

    Subject newsubj1 = SubjectFinder.findById("newsubj1", true);
    
    testGroup.addMember(newsubj1);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    String sql = "select group_name, subject_id from testgrouper_prov_mship0";
    
    {
      List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
      Set<MultiKey> membershipsInTable = new HashSet<MultiKey>();
      
      for (Object[] row: dataInTable) {
        membershipsInTable.add(new MultiKey(row));
      }
      
      assertEquals(1, membershipsInTable.size());
      assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "newsubj1")));
    }
    
    // remove
    testGroup2.addMember(newsubj1);
    deleteSubject(newsubj1, true);
    grouperProvisioningOutput = fullProvision();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    {
      List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
      Set<MultiKey> membershipsInTable = new HashSet<MultiKey>();
      
      for (Object[] row: dataInTable) {
        membershipsInTable.add(new MultiKey(row));
      }
      
      assertEquals(0, membershipsInTable.size());
    }
  }
  
  public void testIncrementalSyncSqlProvisionerFailsafe() {
    
    
    setupFailsafeJob();

    GrouperStartup.startup();
    
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.failsafeMinGroupSize").value("8").store();
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.failsafeMaxOverallPercentMembershipsRemove").value("20").store();
        
    assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_group").select(int.class));
    
    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    
    incrementalProvision();
    
    GrouperSession grouperSession = GrouperSession.startRootSession();

    
    //lets sync these over
    String jobName = "OTHER_JOB_provisioner_full_sqlProvTest";
    fullProvision();
    
    assertFalse(GrouperFailsafe.isFailsafeIssue(jobName));
    
    List<Object[]> groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(10, groups.size());
    
    List<Object[]> entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity order by name").selectList(Object[].class);
    assertEquals(10, entities.size());
    
    List<Object[]> memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(100, memberships.size());
    
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.failsafeMaxOverallPercentMembershipsRemove").value("25").store();
    
    for (int i=0;i<5;i++) {
      failsafeGroups.get(i).delete();
    }
    try {
      GrouperLoader.runOnceByJobName(this.grouperSession, jobName);
      fail();
    } catch(Exception e) {
    }
    
    assertTrue(GrouperFailsafe.isFailsafeIssue(jobName));

    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("ERROR_FAILSAFE", hib3GrouperLoaderLog.getStatus());

    this.failsafeGroups.get(6).deleteMember(SubjectTestHelper.SUBJ3);
    try {
      // incremental will fail after the full fails with failsafe
      incrementalProvision();
      fail();
    } catch (Exception e) {
    }
        
    groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(10, groups.size());
    
    entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity order by name").selectList(Object[].class);
    assertEquals(10, entities.size());
    
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(100, memberships.size());
    
    GrouperUtil.sleep(1000);
    
    assertFalse(GrouperFailsafe.isApproved(jobName));
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.failsafeMaxOverallPercentMembershipsRemove").value("60").store();
  
    GrouperLoader.runOnceByJobName(this.grouperSession, jobName);
  
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());
    assertFalse(GrouperFailsafe.isFailsafeIssue(jobName));
  
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    
    assertEquals(49, memberships.size());
    
    groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(5, groups.size());
    
    entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity order by name").selectList(Object[].class);
    assertEquals(10, entities.size());
    
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(49, memberships.size());
    
  }
  
  public void testIncrementalSyncSqlProvisioner() {
    
    GrouperStartup.startup();
    

    try {
      SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
          .assignEntityDeleteType("deleteEntitiesIfNotExistInGrouper")
          .assignGroupDeleteType("deleteGroupsIfNotExistInGrouper")
          .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
          .assignGroupTableName("testgrouper_prov_group")
          .assignGroupTableIdColumn("uuid")
          .assignEntityTableName("testgrouper_prov_entity")
          .assignEntityTableIdColumn("uuid")
          .assignMembershipTableName("testgrouper_prov_mship2")
          .assignMembershipTableIdColumn("uuid")
          .assignMembershipGroupForeignKeyColumn("group_uuid")
          .assignMembershipEntityForeignKeyColumn("entity_uuid")
          .assignHasTargetEntityLink(true)
          .assignHasTargetGroupLink(true)
          .assignEntityAttributeCount(5)
          .assignGroupAttributeCount(4)
          .assignMembershipAttributeCount(3)
          );

      
      
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_group").select(int.class));
      
      GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();

      incrementalProvision();
      
      GrouperSession grouperSession = GrouperSession.startRootSession();
      
      Stem stem = new StemSave(grouperSession).assignName("test").save();
      Stem stem2 = new StemSave(grouperSession).assignName("test2").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").assignDescription("old description").save();
      Group testGroup2 = new GroupSave(grouperSession).assignName("test2:testGroup2").save();
      
      testGroup.addMember(SubjectTestHelper.SUBJ0, false);
      testGroup.addMember(SubjectTestHelper.SUBJ1, false);
      
      testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
      testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
      
      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("sqlProvTest");
      attributeValue.setTargetName("sqlProvTest");
      attributeValue.setStemScopeString("sub");
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_group").select(int.class));
      // assertEquals(0, HibernateSession.byHqlStatic().createQuery("from GrouperAzureGroup").list(GrouperAzureGroup.class).size());
      
      incrementalProvision();
      
      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_group").select(int.class));
      assertEquals(new Integer(2), new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_entity").select(int.class));
      assertEquals(new Integer(2), new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_mship2").select(int.class));
      
      //now remove one of the subjects from the testGroup
      testGroup.deleteMember(SubjectTestHelper.SUBJ1);
      incrementalProvision();
      
      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_group").select(int.class));
      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_entity").select(int.class));
      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_mship2").select(int.class));
      
      testGroup.addMember(SubjectTestHelper.SUBJ3);
      incrementalProvision();
      
      assertEquals(new Integer(1), new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_group").select(int.class));
      assertEquals(new Integer(2), new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_entity").select(int.class));
      assertEquals(new Integer(2), new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_mship2").select(int.class));
      
      // change the description
      assertEquals("old description", new GcDbAccess().sql("select description from testgrouper_prov_group where name = 'test:testGroup'").select(String.class));
      testGroup = new GroupSave().assignName(testGroup.getName()).assignDescription("new description").assignReplaceAllSettings(false).save();
      incrementalProvision();

      assertEquals("new description", new GcDbAccess().sql("select description from testgrouper_prov_group where name = 'test:testGroup'").select(String.class));
      
      
      
      //now delete the group and sync again
      testGroup.delete();
      incrementalProvision();
      
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_group").select(int.class));
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_entity").select(int.class));
      assertEquals(new Integer(0), new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_mship2").select(int.class));


    } finally {
    }

  }

  /**
   * GRP-7561: when the incremental retrieves memberships for a group (or member) being recalculated, a group/member
   * pair that the recalc already covers is skipped.  the memberships returned must be the same as without the pairs,
   * each returned once, and a membership removed in grouper must not come back
   */
  public void testIncrementalRetrieveMembershipsSkipsPairsCoveredByRecalc() {

    GrouperStartup.startup();

    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignEntityDeleteType("deleteEntitiesIfNotExistInGrouper")
        .assignGroupDeleteType("deleteGroupsIfNotExistInGrouper")
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignGroupTableName("testgrouper_prov_group")
        .assignGroupTableIdColumn("uuid")
        .assignEntityTableName("testgrouper_prov_entity")
        .assignEntityTableIdColumn("uuid")
        .assignMembershipTableName("testgrouper_prov_mship2")
        .assignMembershipTableIdColumn("uuid")
        .assignMembershipGroupForeignKeyColumn("group_uuid")
        .assignMembershipEntityForeignKeyColumn("entity_uuid")
        .assignHasTargetEntityLink(true)
        .assignHasTargetGroupLink(true)
        .assignEntityAttributeCount(5)
        .assignGroupAttributeCount(4)
        .assignMembershipAttributeCount(3)
        );

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(grouperSession).assignName("test").save();

    Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(grouperSession).assignName("test:testGroup2").save();

    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);

    testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ3, false);

    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    incrementalProvision();
    fullProvision();

    assertEquals(new Integer(4), new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_mship2").select(int.class));

    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();

    String groupId = testGroup.getId();
    String groupId2 = testGroup2.getId();
    String memberId0 = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ0, true).getId();
    String memberId1 = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ1, true).getId();
    String memberId2 = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ2, true).getId();

    // group recalc alone
    List<ProvisioningMembership> groupOnly = grouperProvisioner.retrieveGrouperDao().retrieveMemberships(
        false, GrouperUtil.toSet(groupId), null, null);
    assertEquals(2, groupOnly.size());

    // group recalc plus pairs for its existing memberships (as an LDAP recalc has), plus a pair in another group
    Set<MultiKey> pairs = new HashSet<MultiKey>();
    pairs.add(new MultiKey(groupId, memberId0));
    pairs.add(new MultiKey(groupId, memberId1));
    pairs.add(new MultiKey(groupId2, memberId2));
    List<ProvisioningMembership> groupAndPairs = grouperProvisioner.retrieveGrouperDao().retrieveMemberships(
        false, GrouperUtil.toSet(groupId), null, pairs);

    // each membership once: the group's two, plus the pair in the other group
    assertEquals(3, groupAndPairs.size());
    Set<String> groupAndPairsIds = new HashSet<String>();
    Set<MultiKey> groupAndPairsKeys = new HashSet<MultiKey>();
    for (ProvisioningMembership provisioningMembership : groupAndPairs) {
      groupAndPairsIds.add(provisioningMembership.getId());
      groupAndPairsKeys.add(new MultiKey(provisioningMembership.getProvisioningGroupId(), provisioningMembership.getProvisioningEntityId()));
    }
    assertEquals(3, groupAndPairsIds.size());
    for (ProvisioningMembership provisioningMembership : groupOnly) {
      assertTrue(groupAndPairsIds.contains(provisioningMembership.getId()));
    }
    assertTrue(groupAndPairsKeys.contains(new MultiKey(groupId2, memberId2)));

    // member recalc plus a pair for that member and a pair for another member
    Set<MultiKey> memberPairs = new HashSet<MultiKey>();
    memberPairs.add(new MultiKey(groupId2, memberId2));
    memberPairs.add(new MultiKey(groupId, memberId0));
    List<ProvisioningMembership> memberAndPairs = grouperProvisioner.retrieveGrouperDao().retrieveMemberships(
        false, null, GrouperUtil.toSet(memberId2), memberPairs);
    assertEquals(2, memberAndPairs.size());

    // remove a member in grouper: the stale pair must not bring the membership back with the group recalc
    testGroup.deleteMember(SubjectTestHelper.SUBJ1);
    incrementalProvision();

    List<ProvisioningMembership> afterRemove = grouperProvisioner.retrieveGrouperDao().retrieveMemberships(
        false, GrouperUtil.toSet(groupId), null, pairs);
    Set<MultiKey> afterRemoveKeys = new HashSet<MultiKey>();
    for (ProvisioningMembership provisioningMembership : afterRemove) {
      afterRemoveKeys.add(new MultiKey(provisioningMembership.getProvisioningGroupId(), provisioningMembership.getProvisioningEntityId()));
    }
    assertEquals(2, afterRemove.size());
    assertTrue(afterRemoveKeys.contains(new MultiKey(groupId, memberId0)));
    assertFalse(afterRemoveKeys.contains(new MultiKey(groupId, memberId1)));
    assertTrue(afterRemoveKeys.contains(new MultiKey(groupId2, memberId2)));

    // and the target no longer has it
    assertEquals(new Integer(3), new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_mship2").select(int.class));
  }

  /**
   * just do a simple full sync of groups and memberships
   */
  public void testSimpleGroupMembershipProvisioningFull_1_GlobalResolvers() {
    if (!GrouperConfig.retrieveConfig().propertyValueBoolean("junit.test.ldap.dinkel", false)) {
      System.out.println("Not running testSimpleGroupMembershipProvisioningFull_1_GlobalResolvers since grouper.properties junit.test.ldap.dinkel = false");
      return;
    }
    stopAndStartLdapContainer();
    
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignEntityDeleteType("deleteEntitiesIfNotExistInGrouper")
        .assignGroupDeleteType("deleteGroupsIfNotExistInGrouper")
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignEntityResolverGlobal(true)
        .assignGroupTableName("testgrouper_prov_group")
        .assignGroupTableIdColumn("uuid")
        .assignEntityTableName("testgrouper_prov_entity")
        .assignEntityTableIdColumn("uuid")
        .assignMembershipTableName("testgrouper_prov_mship2")
        .assignMembershipTableIdColumn("uuid")
        .assignMembershipGroupForeignKeyColumn("group_uuid")
        .assignMembershipEntityForeignKeyColumn("entity_uuid")
        .assignHasTargetEntityLink(true)
        .assignEntityAttributeCount(6)
        .assignGroupAttributeCount(4)
        .assignMembershipAttributeCount(3)
        );
    
    new GcDbAccess().sql("delete from testgrouper_prov_entity1").executeSql();
    
    new GcDbAccess().sql("insert into testgrouper_prov_entity1 values (?, ?, ?)").addBindVar("test.subject.0")
    .addBindVar("school0")
    .addBindVar("jdbc")
    .executeSql();
    
    new GcDbAccess().sql("insert into testgrouper_prov_entity1 values (?, ?, ?)").addBindVar("test.subject.1")
    .addBindVar("school1")
    .addBindVar("jdbc")
    .executeSql();
    
    new GcDbAccess().sql("insert into testgrouper_prov_entity1 values (?, ?, ?)").addBindVar("test.subject.2")
    .addBindVar("school2")
    .addBindVar("invalidSource")
    .executeSql();
    
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("ldap.personLdap.url").value("ldap://localhost:389").store();
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("ldap.personLdap.user").value("cn=admin,dc=example,dc=edu").store();
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("ldap.personLdap.pass").value("secret").store();
    
    LdapAttribute replaceAttribute = new LdapAttribute("mail");
    replaceAttribute.addStringValues(Arrays.asList("test.subject.1"));
    
    LdapModificationItem item = new LdapModificationItem(LdapModificationType.REPLACE_ATTRIBUTE, replaceAttribute);
   
    List<LdapModificationItem> ldapModificationItems = new ArrayList<LdapModificationItem>();
    ldapModificationItems.add(item);
   
    LdapSyncDaoForLdap ldapSyncDaoForLdap = new LdapSyncDaoForLdap();
    LdapModificationResult result = ldapSyncDaoForLdap.modify("personLdap", "uid=aanderson,ou=People,dc=example,dc=edu", ldapModificationItems);
    
    replaceAttribute = new LdapAttribute("mail");
    replaceAttribute.addStringValues(Arrays.asList("test.subject.0"));
    
    item = new LdapModificationItem(LdapModificationType.REPLACE_ATTRIBUTE, replaceAttribute);
   
    ldapModificationItems = new ArrayList<LdapModificationItem>();
    ldapModificationItems.add(item);
   
    ldapSyncDaoForLdap = new LdapSyncDaoForLdap();
    result = ldapSyncDaoForLdap.modify("personLdap", "uid=aanderson727,ou=People,dc=example,dc=edu", ldapModificationItems);
    
    
    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    Stem stem2 = new StemSave(this.grouperSession).assignName("test2").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").assignDescription("oldDescription").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test2:testGroup2").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    testGroup.addMember(SubjectTestHelper.SUBJ2, false);
    
    testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    //AttributeAssign attributeAssign = stem.getAttributeDelegate().addAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker()).getAttributeAssign();
    //attributeAssign.getAttributeValueDelegate().assignValueString(GrouperProvisioningAttributeNames.retrieveAttributeDefNameDoProvision())
    
    //lets sync these over
    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    List<Object[]> groups = new GcDbAccess().sql("select uuid, posix_id, name, description from testgrouper_prov_group").selectList(Object[].class);
    assertEquals(1, groups.size());
    
    String testGroupUuidInTarget = groups.get(0)[0].toString();
    assertNotNull(testGroupUuidInTarget);
    
    assertEquals(testGroup.getIdIndex().longValue(), ((BigDecimal)groups.get(0)[1]).longValue());
    assertEquals(testGroup.getName(), groups.get(0)[2]);
    assertEquals(testGroup.getDescription(), groups.get(0)[3]);
    
    List<Object[]> entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description, school from testgrouper_prov_entity").selectList(Object[].class);
    assertEquals(3, entities.size());
    
    String subject0EntityUUID = null;
    String subject1EntityUUID = null;
    String subject2EntityUUID = null;
    
    Map<String, Object[]> entityNameToAllAttributes = new HashMap<String, Object[]>();
    for (Object[] entityAttributes: entities) {
      entityNameToAllAttributes.put(entityAttributes[1].toString(), entityAttributes);
      if (StringUtils.equals(entityAttributes[1].toString(), SubjectTestHelper.SUBJ0.getName())) {
        subject0EntityUUID = entityAttributes[0].toString();
      }
      if (StringUtils.equals(entityAttributes[1].toString(), SubjectTestHelper.SUBJ1.getName())) {
        subject1EntityUUID = entityAttributes[0].toString();
      }
      if (StringUtils.equals(entityAttributes[1].toString(), SubjectTestHelper.SUBJ2.getName())) {
        subject2EntityUUID = entityAttributes[0].toString();
      }
    }
    
    assertTrue(entityNameToAllAttributes.containsKey(SubjectTestHelper.SUBJ0.getName()));
    assertTrue(entityNameToAllAttributes.containsKey(SubjectTestHelper.SUBJ1.getName()));
    assertTrue(entityNameToAllAttributes.containsKey(SubjectTestHelper.SUBJ2.getName()));
    
    String schoolForSubject0 = new GcDbAccess().sql("select school from testgrouper_prov_entity where uuid = '"+subject0EntityUUID+"'").select(String.class);
    assertNotNull(schoolForSubject0);
    
    String schoolForSubject1 = new GcDbAccess().sql("select school from testgrouper_prov_entity where uuid = '"+subject1EntityUUID+"'").select(String.class);
    assertNotNull(schoolForSubject1);
    
    // for subject2EntityUUID, school is going to be null because subject source for that entity in the entity attributes table is not jdbc
    String schoolForSubject2 = new GcDbAccess().sql("select school from testgrouper_prov_entity where uuid = '"+subject2EntityUUID+"'").select(String.class);
    assertNull(schoolForSubject2);
    
    List<Object[]> memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    
    Set<MultiKey> groupIdSubjectIdsInTable = new HashSet<MultiKey>();
    
    for (Object[] membershipAttributes: memberships) {
      groupIdSubjectIdsInTable.add(new MultiKey(membershipAttributes[0], membershipAttributes[1]));
    }
    
    assertEquals(3, groupIdSubjectIdsInTable.size());
    
    assertTrue(groupIdSubjectIdsInTable.contains(new MultiKey(testGroupUuidInTarget, subject0EntityUUID)));
    assertTrue(groupIdSubjectIdsInTable.contains(new MultiKey(testGroupUuidInTarget, subject1EntityUUID)));
    assertTrue(groupIdSubjectIdsInTable.contains(new MultiKey(testGroupUuidInTarget, subject2EntityUUID)));
    
    // delete two members from testGroup and reprovision
    testGroup.deleteMember(SubjectTestHelper.SUBJ1);
    testGroup.deleteMember(SubjectTestHelper.SUBJ2);
    
    grouperProvisioningOutput = fullProvision();
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity").selectList(Object[].class);
    assertEquals(1, entities.size());
    
    assertEquals(subject0EntityUUID, entities.get(0)[0].toString());
//    subject0EntityUUID = entities.get(0)[0].toString();
    
    assertEquals(SubjectTestHelper.SUBJ0.getName(), entities.get(0)[1].toString());

    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    
    groupIdSubjectIdsInTable = new HashSet<MultiKey>();
    
    for (Object[] groupIdSubjectId: memberships) {
      groupIdSubjectIdsInTable.add(new MultiKey(groupIdSubjectId[0], groupIdSubjectId[1]));
    }
    
    assertEquals(1, groupIdSubjectIdsInTable.size());
    assertTrue(groupIdSubjectIdsInTable.contains(new MultiKey(testGroupUuidInTarget, subject0EntityUUID)));
    
    //update group and reprovision
    testGroup = new GroupSave(this.grouperSession).assignName(testGroup.getName())
        .assignUuid(testGroup.getUuid()).assignDescription("newDescription")
        .assignSaveMode(SaveMode.UPDATE).save();
    
    grouperProvisioningOutput = fullProvision();
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    groups = new GcDbAccess().sql("select uuid, posix_id, name, description from testgrouper_prov_group").selectList(Object[].class);
    assertEquals(1, groups.size());
    
    assertEquals(testGroupUuidInTarget, groups.get(0)[0].toString());
    
    assertEquals(testGroup.getIdIndex().longValue(), ((BigDecimal)groups.get(0)[1]).longValue());
    assertEquals(testGroup.getName(), groups.get(0)[2]);
    assertEquals(testGroup.getDescription(), groups.get(0)[3]);
    
    // now delete the group
    testGroup.delete();
    
    grouperProvisioningOutput = fullProvision();
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    groups = new GcDbAccess().sql("select uuid, posix_id, name, description from testgrouper_prov_group").selectList(Object[].class);
    assertEquals(0, groups.size());
    
    entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier from testgrouper_prov_entity").selectList(Object[].class);
    assertEquals(0, entities.size());
    
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(0, memberships.size());
  }
  
  /**
   * just do a simple full sync of groups and memberships
   */
  public void testSimpleGroupMembershipProvisioningFull_1_LocalResolvers() {
    
    stopAndStartLdapContainer();
    
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignEntityDeleteType("deleteEntitiesIfNotExistInGrouper")
        .assignGroupDeleteType("deleteGroupsIfNotExistInGrouper")
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignEntityResolverLocal(true)
        .assignGroupTableName("testgrouper_prov_group")
        .assignGroupTableIdColumn("uuid")
        .assignEntityTableName("testgrouper_prov_entity")
        .assignEntityTableIdColumn("uuid")
        .assignMembershipTableName("testgrouper_prov_mship2")
        .assignMembershipTableIdColumn("uuid")
        .assignMembershipGroupForeignKeyColumn("group_uuid")
        .assignMembershipEntityForeignKeyColumn("entity_uuid")
        .assignHasTargetEntityLink(true)
        .assignEntityAttributeCount(6)
        .assignGroupAttributeCount(4)
        .assignMembershipAttributeCount(3)
        );
    
    LdapAttribute replaceAttribute = new LdapAttribute("mail");
    replaceAttribute.addStringValues(Arrays.asList("test.subject.1"));
    
    LdapModificationItem item = new LdapModificationItem(LdapModificationType.REPLACE_ATTRIBUTE, replaceAttribute);
   
    List<LdapModificationItem> ldapModificationItems = new ArrayList<LdapModificationItem>();
    ldapModificationItems.add(item);
   
    LdapSyncDaoForLdap ldapSyncDaoForLdap = new LdapSyncDaoForLdap();
    LdapModificationResult result = ldapSyncDaoForLdap.modify("personLdap", "uid=aanderson,ou=People,dc=example,dc=edu", ldapModificationItems);
    
    replaceAttribute = new LdapAttribute("mail");
    replaceAttribute.addStringValues(Arrays.asList("test.subject.0"));
    
    item = new LdapModificationItem(LdapModificationType.REPLACE_ATTRIBUTE, replaceAttribute);
   
    ldapModificationItems = new ArrayList<LdapModificationItem>();
    ldapModificationItems.add(item);
   
    ldapSyncDaoForLdap = new LdapSyncDaoForLdap();
    result = ldapSyncDaoForLdap.modify("personLdap", "uid=aanderson727,ou=People,dc=example,dc=edu", ldapModificationItems);
    
        
    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    Stem stem2 = new StemSave(this.grouperSession).assignName("test2").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").assignDescription("oldDescription").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test2:testGroup2").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
    testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    //AttributeAssign attributeAssign = stem.getAttributeDelegate().addAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker()).getAttributeAssign();
    //attributeAssign.getAttributeValueDelegate().assignValueString(GrouperProvisioningAttributeNames.retrieveAttributeDefNameDoProvision())
    
    //lets sync these over
    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    List<Object[]> groups = new GcDbAccess().sql("select uuid, posix_id, name, description from testgrouper_prov_group").selectList(Object[].class);
    assertEquals(1, groups.size());
    
    String testGroupUuidInTarget = groups.get(0)[0].toString();
    assertNotNull(testGroupUuidInTarget);
    
    assertEquals(testGroup.getIdIndex().longValue(), ((BigDecimal)groups.get(0)[1]).longValue());
    assertEquals(testGroup.getName(), groups.get(0)[2]);
    assertEquals(testGroup.getDescription(), groups.get(0)[3]);
    
    List<Object[]> entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity").selectList(Object[].class);
    assertEquals(2, entities.size());
    
    String subject0EntityUUID = null;
    String subject1EntityUUID2 = null;
    
    Map<String, Object[]> entityNameToAllAttributes = new HashMap<String, Object[]>();
    for (Object[] entityAttributes: entities) {
      entityNameToAllAttributes.put(entityAttributes[1].toString(), entityAttributes);
      if (StringUtils.equals(entityAttributes[1].toString(), SubjectTestHelper.SUBJ0.getName())) {
        subject0EntityUUID = entityAttributes[0].toString();
      }
      if (StringUtils.equals(entityAttributes[1].toString(), SubjectTestHelper.SUBJ1.getName())) {
        subject1EntityUUID2 = entityAttributes[0].toString();
      }
    }
    
    assertTrue(entityNameToAllAttributes.containsKey(SubjectTestHelper.SUBJ0.getName()));
    assertTrue(entityNameToAllAttributes.containsKey(SubjectTestHelper.SUBJ1.getName()));
    
    List<Object[]> memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    
    Set<MultiKey> groupIdSubjectIdsInTable = new HashSet<MultiKey>();
    
    for (Object[] membershipAttributes: memberships) {
      groupIdSubjectIdsInTable.add(new MultiKey(membershipAttributes[0], membershipAttributes[1]));
    }
    
    assertEquals(2, groupIdSubjectIdsInTable.size());
    
    assertTrue(groupIdSubjectIdsInTable.contains(new MultiKey(testGroupUuidInTarget, subject0EntityUUID)));
    assertTrue(groupIdSubjectIdsInTable.contains(new MultiKey(testGroupUuidInTarget, subject1EntityUUID2)));
    
    // delete a member from testGroup and reprovision
    testGroup.deleteMember(SubjectTestHelper.SUBJ1);
    
    grouperProvisioningOutput = fullProvision();
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity").selectList(Object[].class);
    assertEquals(1, entities.size());
    
    assertEquals(subject0EntityUUID, entities.get(0)[0].toString());
//    subject0EntityUUID = entities.get(0)[0].toString();
    
    assertEquals(SubjectTestHelper.SUBJ0.getName(), entities.get(0)[1].toString());

    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    
    groupIdSubjectIdsInTable = new HashSet<MultiKey>();
    
    for (Object[] groupIdSubjectId: memberships) {
      groupIdSubjectIdsInTable.add(new MultiKey(groupIdSubjectId[0], groupIdSubjectId[1]));
    }
    
    assertEquals(1, groupIdSubjectIdsInTable.size());
    assertTrue(groupIdSubjectIdsInTable.contains(new MultiKey(testGroupUuidInTarget, subject0EntityUUID)));
    
    //update group and reprovision
    testGroup = new GroupSave(this.grouperSession).assignName(testGroup.getName())
        .assignUuid(testGroup.getUuid()).assignDescription("newDescription")
        .assignSaveMode(SaveMode.UPDATE).save();
    
    grouperProvisioningOutput = fullProvision();
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    groups = new GcDbAccess().sql("select uuid, posix_id, name, description from testgrouper_prov_group").selectList(Object[].class);
    assertEquals(1, groups.size());
    
    assertEquals(testGroupUuidInTarget, groups.get(0)[0].toString());
    
    assertEquals(testGroup.getIdIndex().longValue(), ((BigDecimal)groups.get(0)[1]).longValue());
    assertEquals(testGroup.getName(), groups.get(0)[2]);
    assertEquals(testGroup.getDescription(), groups.get(0)[3]);
    
    // now delete the group
    testGroup.delete();
    
    grouperProvisioningOutput = fullProvision();
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    groups = new GcDbAccess().sql("select uuid, posix_id, name, description from testgrouper_prov_group").selectList(Object[].class);
    assertEquals(0, groups.size());
    
    entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier from testgrouper_prov_entity").selectList(Object[].class);
    assertEquals(0, entities.size());
    
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(0, memberships.size());
  }
  
  public void testSimpleGroupMembershipProvisioningFullWithAttributesTable() {
        
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignEntityDeleteType("deleteEntitiesIfNotExistInGrouper")
        .assignGroupDeleteType("deleteGroupsIfNotExistInGrouper")
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignEntityAttributesTable(true)
        .assignGroupAttributesTable(true)
        .assignGroupTableName("testgrouper_prov_group")
        .assignGroupTableIdColumn("uuid")
        .assignEntityTableName("testgrouper_prov_entity")
        .assignEntityTableIdColumn("uuid")
        .assignMembershipTableName("testgrouper_prov_mship2")
        .assignMembershipTableIdColumn("uuid")
        .assignMembershipGroupForeignKeyColumn("group_uuid")
        .assignMembershipEntityForeignKeyColumn("entity_uuid")
        .assignHasTargetEntityLink(true)
        .assignHasTargetGroupLink(true)
        .assignEntityAttributeCount(5)
        .assignGroupAttributeCount(4)
        .assignMembershipAttributeCount(3)
        );

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    Stem stem2 = new StemSave(this.grouperSession).assignName("test2").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").assignDescription("testDescription1").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test2:testGroup2").assignDescription("testDescription2").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
    testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    //AttributeAssign attributeAssign = stem.getAttributeDelegate().addAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker()).getAttributeAssign();
    //attributeAssign.getAttributeValueDelegate().assignValueString(GrouperProvisioningAttributeNames.retrieveAttributeDefNameDoProvision())
    
    //lets sync these over
    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    List<Object[]> groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group").selectList(Object[].class);
    assertEquals(1, groups.size());
    
    String testGroupUuidInTarget = groups.get(0)[0].toString();
    assertNotNull(testGroupUuidInTarget);
    
    assertEquals(testGroup.getIdIndex().longValue(), ((BigDecimal)groups.get(0)[1]).longValue());
    assertEquals(testGroup.getName(), groups.get(0)[2]);
    
    List<Object[]> groupAttributes = new GcDbAccess().sql("select attribute_name, attribute_value from testgrouper_pro_ldap_group_attr where group_uuid = '"+testGroupUuidInTarget+"'").selectList(Object[].class);
    assertEquals(1, groupAttributes.size());
    
    assertEquals("description", groupAttributes.get(0)[0]);
    assertEquals(testGroup.getDescription(), groupAttributes.get(0)[1]);
    
    List<Object[]> entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity").selectList(Object[].class);
    assertEquals(2, entities.size());
    
    String subject0EntityUUID = null;
    String subject1EntityUUID2 = null;
    
    Map<String, Object[]> entityNameToAllAttributes = new HashMap<String, Object[]>();
    for (Object[] entityAttributes: entities) {
      entityNameToAllAttributes.put(entityAttributes[1].toString(), entityAttributes);
      if (StringUtils.equals(entityAttributes[1].toString(), SubjectTestHelper.SUBJ0.getName())) {
        subject0EntityUUID = entityAttributes[0].toString();
      }
      if (StringUtils.equals(entityAttributes[1].toString(), SubjectTestHelper.SUBJ1.getName())) {
        subject1EntityUUID2 = entityAttributes[0].toString();
      }
    }
    
    assertTrue(entityNameToAllAttributes.containsKey(SubjectTestHelper.SUBJ0.getName()));
    assertTrue(entityNameToAllAttributes.containsKey(SubjectTestHelper.SUBJ1.getName()));
    
    List<Object[]> memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    
    Set<MultiKey> groupIdSubjectIdsInTable = new HashSet<MultiKey>();
    
    for (Object[] membershipAttributes: memberships) {
      groupIdSubjectIdsInTable.add(new MultiKey(membershipAttributes[0], membershipAttributes[1]));
    }
    
    assertEquals(2, groupIdSubjectIdsInTable.size());
    
    assertTrue(groupIdSubjectIdsInTable.contains(new MultiKey(testGroupUuidInTarget, subject0EntityUUID)));
    assertTrue(groupIdSubjectIdsInTable.contains(new MultiKey(testGroupUuidInTarget, subject1EntityUUID2)));
    
    // delete a member from testGroup and reprovision
    testGroup.deleteMember(SubjectTestHelper.SUBJ1);
    
    grouperProvisioningOutput = fullProvision();
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());

    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    
    groupIdSubjectIdsInTable = new HashSet<MultiKey>();
    
    for (Object[] groupIdSubjectId: memberships) {
      groupIdSubjectIdsInTable.add(new MultiKey(groupIdSubjectId[0], groupIdSubjectId[1]));
    }
    
    assertEquals(1, groupIdSubjectIdsInTable.size());
    
    //update group description and reprovision
    testGroup = new GroupSave(this.grouperSession).assignName(testGroup.getName())
        .assignUuid(testGroup.getUuid()).assignDescription("newDescription")
        .assignSaveMode(SaveMode.UPDATE).save();
    
    grouperProvisioningOutput = fullProvision();
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group").selectList(Object[].class);
    assertEquals(1, groups.size());
    
    assertEquals(testGroupUuidInTarget, groups.get(0)[0].toString());
    
    assertEquals(testGroup.getIdIndex().longValue(), ((BigDecimal)groups.get(0)[1]).longValue());
    assertEquals(testGroup.getName(), groups.get(0)[2]);
    
    groupAttributes = new GcDbAccess().sql("select attribute_name, attribute_value from testgrouper_pro_ldap_group_attr where group_uuid = '"+testGroupUuidInTarget+"'").selectList(Object[].class);
    assertEquals(1, groupAttributes.size());
    
    assertEquals("description", groupAttributes.get(0)[0]);
    assertEquals(testGroup.getDescription(), groupAttributes.get(0)[1]);
    
    
    //update entity description and reprovision
    new GcDbAccess().sql("update subjectattribute set value = 'newTestDescription' where subjectid = 'test.subject.0' and name = 'description' ").executeSql();
    GrouperCacheUtils.clearAllCaches();
    SubjectFinder.findById("test.subject.0", true);
    grouperProvisioningOutput = fullProvision();
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    String testSubject0Id = new GcDbAccess().sql("select uuid from testgrouper_prov_entity where subject_id_or_identifier = 'test.subject.0' ").select(String.class);

    List<Object[]> entityAttributes = new GcDbAccess().sql("select entity_attribute_name, entity_attribute_value from testgrouper_pro_dap_entity_attr where entity_uuid = '"+testSubject0Id+"'").selectList(Object[].class);
    assertEquals(1, entityAttributes.size());
    
    assertEquals("description", entityAttributes.get(0)[0]);
    assertEquals("newTestDescription", entityAttributes.get(0)[1]);
    
    // now delete the group
    testGroup.delete();
    
    grouperProvisioningOutput = fullProvision();
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    groups = new GcDbAccess().sql("select uuid, posix_id, name, description from testgrouper_prov_group").selectList(Object[].class);
    assertEquals(0, groups.size());
    
    groupAttributes = new GcDbAccess().sql("select attribute_name, attribute_value from testgrouper_pro_ldap_group_attr where group_uuid = '"+testGroupUuidInTarget+"'").selectList(Object[].class);
    assertEquals(0, groupAttributes.size());
    
    entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier from testgrouper_prov_entity").selectList(Object[].class);
    assertEquals(0, entities.size());
    
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(0, memberships.size());
    
  }

  public void testGroupEntityMembershipRenameGroupFullMatchOnOld() {
    
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignEntityDeleteType("deleteEntitiesIfNotExistInGrouper")
        .assignGroupDeleteType("deleteGroupsIfNotExistInGrouper")
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignEntityAttributesTable(true)
        .assignGroupAttributesTable(true)
        .assignGroupTableName("testgrouper_prov_group")
        .assignGroupTableIdColumn("uuid")
        .assignEntityTableName("testgrouper_prov_entity")
        .assignEntityTableIdColumn("uuid")
        .assignMembershipTableName("testgrouper_prov_mship2")
        .assignMembershipTableIdColumn("uuid")
        .assignMembershipGroupForeignKeyColumn("group_uuid")
        .assignMembershipEntityForeignKeyColumn("entity_uuid")
        .assignHasTargetEntityLink(true)
        .assignHasTargetGroupLink(true)
  // TODO      .assignCacheObjects(true)
        .assignEntityAttributeCount(5)
        .assignGroupAttributeCount(4)
        .assignMembershipAttributeCount(3)
        .addExtraConfig("targetGroupAttribute.2.translateFromGrouperProvisioningGroupField", "displayName")
        .addExtraConfig("groupMatchingAttributeSameAsSearchAttribute", "false")
        .addExtraConfig("groupMatchingAttribute0name", "name")
        );

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    Stem stem2 = new StemSave(this.grouperSession).assignName("test2").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").assignDescription("testDescription1").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test2:testGroup2").assignDescription("testDescription2").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
    testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    //AttributeAssign attributeAssign = stem.getAttributeDelegate().addAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker()).getAttributeAssign();
    //attributeAssign.getAttributeValueDelegate().assignValueString(GrouperProvisioningAttributeNames.retrieveAttributeDefNameDoProvision())
    
    //lets sync these over
    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    List<Object[]> groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group").selectList(Object[].class);
    assertEquals(1, groups.size());
    
    String testGroupUuidInTarget = groups.get(0)[0].toString();
    assertNotNull(testGroupUuidInTarget);
    
    assertEquals(testGroup.getIdIndex().longValue(), ((BigDecimal)groups.get(0)[1]).longValue());
    assertEquals(testGroup.getName(), groups.get(0)[2]);
    
    List<Object[]> groupAttributes = new GcDbAccess().sql("select attribute_name, attribute_value from testgrouper_pro_ldap_group_attr where group_uuid = '"+testGroupUuidInTarget+"'").selectList(Object[].class);
    assertEquals(1, groupAttributes.size());
    
    assertEquals("description", groupAttributes.get(0)[0]);
    assertEquals(testGroup.getDescription(), groupAttributes.get(0)[1]);
    
    List<Object[]> entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity").selectList(Object[].class);
    assertEquals(2, entities.size());
    
    String subject0EntityUUID = null;
    String subject1EntityUUID2 = null;
    
    Map<String, Object[]> entityNameToAllAttributes = new HashMap<String, Object[]>();
    for (Object[] entityAttributes: entities) {
      entityNameToAllAttributes.put(entityAttributes[1].toString(), entityAttributes);
      if (StringUtils.equals(entityAttributes[1].toString(), SubjectTestHelper.SUBJ0.getName())) {
        subject0EntityUUID = entityAttributes[0].toString();
      }
      if (StringUtils.equals(entityAttributes[1].toString(), SubjectTestHelper.SUBJ1.getName())) {
        subject1EntityUUID2 = entityAttributes[0].toString();
      }
    }
    
    assertTrue(entityNameToAllAttributes.containsKey(SubjectTestHelper.SUBJ0.getName()));
    assertTrue(entityNameToAllAttributes.containsKey(SubjectTestHelper.SUBJ1.getName()));
    
    List<Object[]> memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    
    Set<MultiKey> groupIdSubjectIdsInTable = new HashSet<MultiKey>();
    
    for (Object[] membershipAttributes: memberships) {
      groupIdSubjectIdsInTable.add(new MultiKey(membershipAttributes[0], membershipAttributes[1]));
    }
    
    assertEquals(2, groupIdSubjectIdsInTable.size());
    
    assertTrue(groupIdSubjectIdsInTable.contains(new MultiKey(testGroupUuidInTarget, subject0EntityUUID)));
    assertTrue(groupIdSubjectIdsInTable.contains(new MultiKey(testGroupUuidInTarget, subject1EntityUUID2)));
    
    // rename the group in grouper
    testGroup = new GroupSave().assignUuid(testGroup.getUuid()).assignDisplayName(testGroup.getDisplayName() + "New").assignReplaceAllSettings(false).save();
    
    grouperProvisioningOutput = fullProvision();
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());

    groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group").selectList(Object[].class);
    assertEquals(1, groups.size());
    
    testGroupUuidInTarget = groups.get(0)[0].toString();
    assertNotNull(testGroupUuidInTarget);
    
    assertEquals(testGroup.getIdIndex().longValue(), ((BigDecimal)groups.get(0)[1]).longValue());
    assertEquals(testGroup.getDisplayName(), groups.get(0)[2]);
    
  }

  public void testGroupEntityMembershipRenameGroupIncrementalMatchOnOld() {
    
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignEntityDeleteType("deleteEntitiesIfNotExistInGrouper")
        .assignGroupDeleteType("deleteGroupsIfNotExistInGrouper")
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignEntityAttributesTable(true)
        .assignGroupAttributesTable(true)
        .assignGroupTableName("testgrouper_prov_group")
        .assignGroupTableIdColumn("uuid")
        .assignEntityTableName("testgrouper_prov_entity")
        .assignEntityTableIdColumn("uuid")
        .assignMembershipTableName("testgrouper_prov_mship2")
        .assignMembershipTableIdColumn("uuid")
        .assignMembershipGroupForeignKeyColumn("group_uuid")
        .assignMembershipEntityForeignKeyColumn("entity_uuid")
        .assignHasTargetEntityLink(true)
        .assignHasTargetGroupLink(true)
        .assignEntityAttributeCount(5)
        .assignGroupAttributeCount(4)
        .assignMembershipAttributeCount(3)
        .addExtraConfig("targetGroupAttribute.2.translateFromGrouperProvisioningGroupField", "displayName")
        .addExtraConfig("groupMatchingAttributeSameAsSearchAttribute", "false")
        .addExtraConfig("groupMatchingAttribute0name", "name")
        .addExtraConfig("recalculateAllOperations", "true")
        );

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    Stem stem2 = new StemSave(this.grouperSession).assignName("test2").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").assignDescription("testDescription1").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test2:testGroup2").assignDescription("testDescription2").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
    testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    //AttributeAssign attributeAssign = stem.getAttributeDelegate().addAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker()).getAttributeAssign();
    //attributeAssign.getAttributeValueDelegate().assignValueString(GrouperProvisioningAttributeNames.retrieveAttributeDefNameDoProvision())
    
    //lets sync these over
    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    incrementalProvision();

    List<Object[]> groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group").selectList(Object[].class);
    assertEquals(1, groups.size());
    
    String testGroupUuidInTarget = groups.get(0)[0].toString();
    assertNotNull(testGroupUuidInTarget);
    
    assertEquals(testGroup.getIdIndex().longValue(), ((BigDecimal)groups.get(0)[1]).longValue());
    assertEquals(testGroup.getName(), groups.get(0)[2]);
    
    List<Object[]> groupAttributes = new GcDbAccess().sql("select attribute_name, attribute_value from testgrouper_pro_ldap_group_attr where group_uuid = '"+testGroupUuidInTarget+"'").selectList(Object[].class);
    assertEquals(1, groupAttributes.size());
    
    assertEquals("description", groupAttributes.get(0)[0]);
    assertEquals(testGroup.getDescription(), groupAttributes.get(0)[1]);
    
    List<Object[]> entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity").selectList(Object[].class);
    assertEquals(2, entities.size());
    
    String subject0EntityUUID = null;
    String subject1EntityUUID2 = null;
    
    Map<String, Object[]> entityNameToAllAttributes = new HashMap<String, Object[]>();
    for (Object[] entityAttributes: entities) {
      entityNameToAllAttributes.put(entityAttributes[1].toString(), entityAttributes);
      if (StringUtils.equals(entityAttributes[1].toString(), SubjectTestHelper.SUBJ0.getName())) {
        subject0EntityUUID = entityAttributes[0].toString();
      }
      if (StringUtils.equals(entityAttributes[1].toString(), SubjectTestHelper.SUBJ1.getName())) {
        subject1EntityUUID2 = entityAttributes[0].toString();
      }
    }
    
    assertTrue(entityNameToAllAttributes.containsKey(SubjectTestHelper.SUBJ0.getName()));
    assertTrue(entityNameToAllAttributes.containsKey(SubjectTestHelper.SUBJ1.getName()));
    
    List<Object[]> memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    
    Set<MultiKey> groupIdSubjectIdsInTable = new HashSet<MultiKey>();
    
    for (Object[] membershipAttributes: memberships) {
      groupIdSubjectIdsInTable.add(new MultiKey(membershipAttributes[0], membershipAttributes[1]));
    }
    
    assertEquals(2, groupIdSubjectIdsInTable.size());
    
    assertTrue(groupIdSubjectIdsInTable.contains(new MultiKey(testGroupUuidInTarget, subject0EntityUUID)));
    assertTrue(groupIdSubjectIdsInTable.contains(new MultiKey(testGroupUuidInTarget, subject1EntityUUID2)));
    
    // rename the group in grouper
    testGroup = new GroupSave().assignUuid(testGroup.getUuid()).assignDisplayName(testGroup.getDisplayName() + "New").assignReplaceAllSettings(false).save();
    
    incrementalProvision();
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    assertEquals(1, GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("retrieveGroupsFromCache"), -1));
    
    groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group").selectList(Object[].class);
    assertEquals(1, groups.size());
    
    testGroupUuidInTarget = groups.get(0)[0].toString();
    assertNotNull(testGroupUuidInTarget);
    
    assertEquals(testGroup.getIdIndex().longValue(), ((BigDecimal)groups.get(0)[1]).longValue());
    assertEquals(testGroup.getDisplayName(), groups.get(0)[2]);
    
  }

  /**
   * @param tableName
   */
  public static void dropTableSyncTable(final String tableName) {
    try {
      // if you cant connrc to it, its not there
      HibernateSession.bySqlStatic().select(Integer.class, "select count(1) from " + tableName);
    } catch (Exception e) {
      return;
    }
    try {
      HibernateSession.bySqlStatic().executeSql("drop table " + tableName);
    } catch (Exception e) {
      return;
    }
    try {
      // if you cant connrc to it, its not there
      HibernateSession.bySqlStatic().select(Integer.class, "select count(1) from " + tableName);
    } catch (Exception e) {
      return;
    }
    //we need to delete the test table if it is there, and create a new one
    //drop field id col, first drop foreign keys
    GrouperDdlUtils.changeDatabase(GrouperTestDdl.V1.getObjectName(), new DdlUtilsChangeDatabase() {
  
      public void changeDatabase(DdlVersionBean ddlVersionBean) {
        
        Database database = ddlVersionBean.getDatabase();
  
        {
          Table loaderTable = database.findTable(tableName);
          
          if (loaderTable != null) {
            database.removeTable(loaderTable);
          }
        }
                
      }
      
    });
  }

  /**
   * 
   */
  public void ensureTableSyncTables() {
    
    createTableLdapGroup("");
    createTableLdapGroup("1");
    createTableLdapGroupAttr("", "testgrouper_pro_ldap_group_attr", "testgrouper_prov_ldap_group");
    createTableLdapGroupAttr("1", "testgrouper_pro_ldap_group_att1", "testgrouper_prov_ldap_group1");
    createTableLdapEntity("");
    createTableLdapEntity("1");
    createTableLdapEntityAttr("", "testgrouper_pro_dap_entity_attr", "testgrouper_prov_ldap_entity");
    createTableLdapEntityAttr("1", "testgrouper_pro_dap_entity_att1", "testgrouper_prov_ldap_entity1");

    createTableGroup();
    
    createTableEntity();
    
    createTableMship0();
    
    createTableMship1();

    createTableMship2();

    createTableMship3();
  }

  /**
   * @param ddlVersionBean
   * @param database
   */
  public void createTableGroup() {
  
    final String tableName = "testgrouper_prov_group";
  
    try {
      new GcDbAccess().sql("select count(*) from " + tableName).select(int.class);
    } catch (Exception e) {
      //we need to delete the test table if it is there, and create a new one
      //drop field id col, first drop foreign keys
      GrouperDdlUtils.changeDatabase(GrouperTestDdl.V1.getObjectName(), new DdlUtilsChangeDatabase() {
    
        public void changeDatabase(DdlVersionBean ddlVersionBean) {
          
          Database database = ddlVersionBean.getDatabase();
    
          
          Table loaderTable = GrouperDdlUtils.ddlutilsFindOrCreateTable(database, tableName);
          
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "uuid", Types.VARCHAR, "1024", true, true);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "posix_id", Types.BIGINT, "10", false, false);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "name", Types.VARCHAR, "1024", false, false);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "display_name", Types.VARCHAR, "1024", false, false);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "description", Types.VARCHAR, "1024", false, false);
          
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "last_modified", Types.TIMESTAMP, "200", false, false);
        }
        
      });
    }
  }
  
  public void stopAndStartLdapContainer() {
    
    LdapProvisionerTestUtils.stopAndRemoveLdapContainer();
    LdapProvisionerTestUtils.startLdapContainer();
    LdapProvisionerTestUtils.setupLdapExternalSystem();
    
  }
  
  /**
   * @param ddlVersionBean
   * @param database
   */
  public void createTableEntity() {
  
    final String tableName = "testgrouper_prov_entity";
  
    try {
      new GcDbAccess().sql("select count(*) from " + tableName).select(int.class);
    } catch (Exception e) {
      //we need to delete the test table if it is there, and create a new one
      //drop field id col, first drop foreign keys
      GrouperDdlUtils.changeDatabase(GrouperTestDdl.V1.getObjectName(), new DdlUtilsChangeDatabase() {
    
        public void changeDatabase(DdlVersionBean ddlVersionBean) {
          
          Database database = ddlVersionBean.getDatabase();
          
          Table loaderTable = GrouperDdlUtils.ddlutilsFindOrCreateTable(database, tableName);
          
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "uuid", Types.VARCHAR, "40", true, true);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "name", Types.VARCHAR, "1024", false, false);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "subject_id_or_identifier", Types.VARCHAR, "1024", false, false);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "email", Types.VARCHAR, "1024", false, false);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "description", Types.VARCHAR, "1024", false, false);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "school", Types.VARCHAR, "1024", false, false);

        }
        
      });
    }
    
    
    final String tableName1 = "testgrouper_prov_entity1";
    
    try {
      new GcDbAccess().sql("select count(*) from " + tableName1).select(int.class);
    } catch (Exception e) {
      //we need to delete the test table if it is there, and create a new one
      //drop field id col, first drop foreign keys
      GrouperDdlUtils.changeDatabase(GrouperTestDdl.V1.getObjectName(), new DdlUtilsChangeDatabase() {
    
        public void changeDatabase(DdlVersionBean ddlVersionBean) {
          
          Database database = ddlVersionBean.getDatabase();
          
          Table loaderTable = GrouperDdlUtils.ddlutilsFindOrCreateTable(database, tableName1);
          
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "subject_id_or_identifier", Types.VARCHAR, "1024", false, false);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "school", Types.VARCHAR, "1024", false, false);
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "subject_source_id", Types.VARCHAR, "1024", false, false);
          
        }
        
      });
    }
  }
  
  /**
   * @param ddlVersionBean
   * @param database
   */
  public void createTableLdapGroup(String suffix) {

    final String tableName = "testgrouper_prov_ldap_group" + StringUtils.trimToEmpty(suffix);

    try {
      new GcDbAccess().sql("select count(*) from " + tableName).select(int.class);
    } catch (Exception e) {
      //we need to delete the test table if it is there, and create a new one
      //drop field id col, first drop foreign keys
      GrouperDdlUtils.changeDatabase(GrouperTestDdl.V1.getObjectName(), new DdlUtilsChangeDatabase() {
    
        public void changeDatabase(DdlVersionBean ddlVersionBean) {
          
          Database database = ddlVersionBean.getDatabase();
    
          
          Table loaderTable = GrouperDdlUtils.ddlutilsFindOrCreateTable(database, tableName);
          
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "uuid", Types.VARCHAR, "40", true, true);
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "last_modified", Types.TIMESTAMP, "200", false, false);
        }
        
      });
    }
    
  }
  
  /**
   * @param ddlVersionBean
   * @param database
   */
  public void createTableLdapEntity(String suffix) {
  
    String tableName = "testgrouper_prov_ldap_entity" + StringUtils.trimToEmpty(suffix);
    
    try {
      new GcDbAccess().sql("select count(*) from " + tableName).select(int.class);
    } catch (Exception e) {
      //we need to delete the test table if it is there, and create a new one
      //drop field id col, first drop foreign keys
      GrouperDdlUtils.changeDatabase(GrouperTestDdl.V1.getObjectName(), new DdlUtilsChangeDatabase() {
    
        public void changeDatabase(DdlVersionBean ddlVersionBean) {
          
          Database database = ddlVersionBean.getDatabase();
    
          Table loaderTable = GrouperDdlUtils.ddlutilsFindOrCreateTable(database, tableName);
          
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "entity_uuid", Types.VARCHAR, "40", true, true);
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "last_modified", Types.TIMESTAMP, "200", false, false);
        }
        
      });
    }
    
  }
  
  /**
   * @param ddlVersionBean
   * @param database
   */
  public void createTableLdapGroupAttr(String suffix, String tableName, String groupTableName) {
  
    
    try {
      new GcDbAccess().sql("select count(*) from " + tableName).select(int.class);
    } catch (Exception e) {
      //we need to delete the test table if it is there, and create a new one
      //drop field id col, first drop foreign keys
      GrouperDdlUtils.changeDatabase(GrouperTestDdl.V1.getObjectName(), new DdlUtilsChangeDatabase() {
    
        public void changeDatabase(DdlVersionBean ddlVersionBean) {
          
          Database database = ddlVersionBean.getDatabase();

          Table loaderTable = GrouperDdlUtils.ddlutilsFindOrCreateTable(database, tableName);

          // no primary key
          
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "group_uuid", Types.VARCHAR, "40", false, false);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "attribute_name", Types.VARCHAR, "200", false, false);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "attribute_value", Types.VARCHAR, "200", false, false);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "last_modified", Types.TIMESTAMP, "200", false, false);

        }
        
      });
      
      // GrouperDdlUtils does not find the table that was created right above so we're relying on GcDbAccess
      new GcDbAccess().sql("CREATE INDEX testgrouper_pro_ldap_gidx0"+StringUtils.trimToEmpty(suffix)+ " ON "+tableName+" (group_uuid,attribute_name)").executeSql();
      
//      new GcDbAccess().sql("alter table "+tableName + " add CONSTRAINT testgrouper_pro_ldap_gfk"+StringUtils.trimToEmpty(suffix) + " FOREIGN KEY (group_uuid) REFERENCES "+groupTableName+"(uuid) ON DELETE CASCADE ON UPDATE CASCADE").executeSql();
      
    }
    
  }

  /**
   * @param ddlVersionBean
   * @param database
   */
  public void createTableMship1() {
  
    String tableName = "testgrouper_prov_mship1";
    
    try {
      new GcDbAccess().sql("select count(*) from " + tableName).select(int.class);
    } catch (Exception e) {
      //we need to delete the test table if it is there, and create a new one
      //drop field id col, first drop foreign keys
      GrouperDdlUtils.changeDatabase(GrouperTestDdl.V1.getObjectName(), new DdlUtilsChangeDatabase() {
    
        public void changeDatabase(DdlVersionBean ddlVersionBean) {
          
          Database database = ddlVersionBean.getDatabase();

          Table loaderTable = GrouperDdlUtils.ddlutilsFindOrCreateTable(database, tableName);
          
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "uuid", Types.VARCHAR, "40", true, true);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "group_uuid", Types.VARCHAR, "40", false, true);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "subject_id", Types.VARCHAR, "1024", false, true);
          
        }
        
      });
    }
  }
  
  /**
   * @param ddlVersionBean
   * @param database
   */
  public void createTableMship2() {
  
    String tableName = "testgrouper_prov_mship2";
    
    try {
      new GcDbAccess().sql("select count(*) from " + tableName).select(int.class);
    } catch (Exception e) {
      //we need to delete the test table if it is there, and create a new one
      //drop field id col, first drop foreign keys
      GrouperDdlUtils.changeDatabase(GrouperTestDdl.V1.getObjectName(), new DdlUtilsChangeDatabase() {
    
        public void changeDatabase(DdlVersionBean ddlVersionBean) {
          
          Database database = ddlVersionBean.getDatabase();

          Table loaderTable = GrouperDdlUtils.ddlutilsFindOrCreateTable(database, tableName);
          
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "uuid", Types.VARCHAR, "40", true, true);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "group_uuid", Types.VARCHAR, "40", false, true);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "entity_uuid", Types.VARCHAR, "1024", false, true);
          
        }
        
      });
    }
  }

  /**
   * @param ddlVersionBean
   * @param database
   */
  public void createTableMship3() {
  
    String tableName = "testgrouper_prov_mship3";
    
    try {
      new GcDbAccess().sql("select count(*) from " + tableName).select(int.class);
    } catch (Exception e) {
      //we need to delete the test table if it is there, and create a new one
      //drop field id col, first drop foreign keys
      GrouperDdlUtils.changeDatabase(GrouperTestDdl.V1.getObjectName(), new DdlUtilsChangeDatabase() {
    
        public void changeDatabase(DdlVersionBean ddlVersionBean) {
          
          Database database = ddlVersionBean.getDatabase();

          Table loaderTable = GrouperDdlUtils.ddlutilsFindOrCreateTable(database, tableName);
          
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "group_uuid", Types.VARCHAR, "40", true, true);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "entity_uuid", Types.VARCHAR, "1024", true, true);
          
        }
        
      });
    }
  }

  /**
   * @param ddlVersionBean
   * @param database
   */
  public void createTableMship0() {
  
    String tableName = "testgrouper_prov_mship0";
    
    try {
      new GcDbAccess().sql("select count(*) from " + tableName).select(int.class);
    } catch (Exception e) {
      //we need to delete the test table if it is there, and create a new one
      //drop field id col, first drop foreign keys
      GrouperDdlUtils.changeDatabase(GrouperTestDdl.V1.getObjectName(), new DdlUtilsChangeDatabase() {
    
        public void changeDatabase(DdlVersionBean ddlVersionBean) {
          
          Database database = ddlVersionBean.getDatabase();

          Table loaderTable = GrouperDdlUtils.ddlutilsFindOrCreateTable(database, tableName);
          
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "group_name", Types.VARCHAR, "180", true, true);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "subject_id", Types.VARCHAR, "70", true, true);
          
        }
        
      });
    }
  }

  /**
     * just do a simple full sync of groups and memberships
     */
    public void testSimpleGroupLdap() {
      
      SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
          .assignGroupDeleteType("deleteGroupsIfNotExistInGrouper")
          .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
          .assignGroupAttributesTable(true)
          .assignGroupTableName("testgrouper_prov_ldap_group")
          .assignGroupTableIdColumn("uuid")
          .assignHasTargetGroupLink(true)
          .assignGroupAttributeCount(4)
          .assignPosixId(false)
          .assignProvisioningType("groupAttributes")
      );

      Stem stem = new StemSave(this.grouperSession).assignName("test").save();
      Stem stem2 = new StemSave(this.grouperSession).assignName("test2").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
      Group testGroup2 = new GroupSave(this.grouperSession).assignName("test2:testGroup2").save();
      
      testGroup.addMember(SubjectTestHelper.SUBJ0, false);
      testGroup.addMember(SubjectTestHelper.SUBJ1, false);
      
      testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
      testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
      
      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("sqlProvTest");
      attributeValue.setTargetName("sqlProvTest");
      attributeValue.setStemScopeString("sub");
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
      //AttributeAssign attributeAssign = stem.getAttributeDelegate().addAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker()).getAttributeAssign();
      //attributeAssign.getAttributeValueDelegate().assignValueString(GrouperProvisioningAttributeNames.retrieveAttributeDefNameDoProvision())
      
      //lets sync these over
      GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
      
      String sql = "select uuid from testgrouper_prov_ldap_group";
      
      List<String> stringsInTable = new GcDbAccess().sql(sql).selectList(String.class);
            
      assertEquals(1, stringsInTable.size());
      String uuid = stringsInTable.get(0);
      sql = "select group_uuid, attribute_name, attribute_value from testgrouper_pro_ldap_group_attr";
      
      List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
      
      Set<MultiKey> attributesInTable = new HashSet<MultiKey>();
      
      for (Object[] row: dataInTable) {
        attributesInTable.add(new MultiKey(row));
      }
      
      assertEquals(3, attributesInTable.size());
      assertTrue(attributesInTable.contains(new MultiKey(uuid, "name", "test:testGroup")));
      assertTrue(attributesInTable.contains(new MultiKey(uuid, "subjectId", "test.subject.0")));
      assertTrue(attributesInTable.contains(new MultiKey(uuid, "subjectId", "test.subject.1")));
    }

  /**
       * just do a simple full sync of groups and memberships
       */
      public void testSimpleGroupLdapInsertUpdateDeleteFullSync() {

        simpleGroupLdapConfigure();    
            
        Stem stem = new StemSave(this.grouperSession).assignName("test").save();
        Stem stem2 = new StemSave(this.grouperSession).assignName("test2").save();
        Stem stem3 = new StemSave(this.grouperSession).assignName("test3").save();
        Stem stem4 = new StemSave(this.grouperSession).assignName("test4").save();
        
        // mark some folders to provision
        Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
        Group testGroup2 = new GroupSave(this.grouperSession).assignName("test2:testGroup2").save();
        Group testGroup3 = new GroupSave(this.grouperSession).assignName("test3:testGroup3").save();
        Group testGroup4 = new GroupSave(this.grouperSession).assignName("test4:testGroup4").save();
        
        testGroup.addMember(SubjectTestHelper.SUBJ0, false);
        testGroup.addMember(SubjectTestHelper.SUBJ1, false);

        testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
        testGroup2.addMember(SubjectTestHelper.SUBJ3, false);

        testGroup3.addMember(SubjectTestHelper.SUBJ4, false);
        testGroup3.addMember(SubjectTestHelper.SUBJ5, false);

        testGroup4.addMember(SubjectTestHelper.SUBJ6, false);
        testGroup4.addMember(SubjectTestHelper.SUBJ7, false);
        
        final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
        attributeValue.setDirectAssignment(true);
        attributeValue.setDoProvision("sqlProvTest");
        attributeValue.setTargetName("sqlProvTest");
        attributeValue.setStemScopeString("sub");
    
        GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
        GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem3);
    
        //lets sync these over
        GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
        GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
        assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());

        String sql = "select uuid from testgrouper_prov_ldap_group";
        
        List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
        
        Set<MultiKey> groupNamesInTable = new HashSet<MultiKey>();
        
        for (Object[] row: dataInTable) {
          groupNamesInTable.add(new MultiKey(row));
        }
        
        assertEquals(2, groupNamesInTable.size());
        assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test:testGroup"})));
        assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test3:testGroup3"})));
  
        sql = "select group_uuid, attribute_name, attribute_value from testgrouper_pro_ldap_group_attr";
        
        dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
        
        Set<MultiKey> attributesInTable = new HashSet<MultiKey>();
        
        for (Object[] row: dataInTable) {
          attributesInTable.add(new MultiKey(row));
        }
        
        assertEquals(6, attributesInTable.size());
        assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "groupName", "test:testGroup")));
        assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "subjectId", "test.subject.0")));
        assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "subjectId", "test.subject.1")));
        assertTrue(attributesInTable.contains(new MultiKey("test3:testGroup3", "groupName", "test3:testGroup3")));
        assertTrue(attributesInTable.contains(new MultiKey("test3:testGroup3", "subjectId", "test.subject.4")));
        assertTrue(attributesInTable.contains(new MultiKey("test3:testGroup3", "subjectId", "test.subject.5")));

        // add 4
        GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem4);

        // remove 3
        stem3.getAttributeDelegate().removeAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker());
        GrouperProvisioningService.deleteInvalidConfigs();
        // add member, remove member
        testGroup.addMember(SubjectTestHelper.SUBJ8, false);
        testGroup.deleteMember(SubjectTestHelper.SUBJ1, false);

        grouperProvisioningOutput = fullProvision();
        grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
        assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());

        sql = "select uuid from testgrouper_prov_ldap_group";
        
        dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
        
        groupNamesInTable = new HashSet<MultiKey>();
        
        for (Object[] row: dataInTable) {
          groupNamesInTable.add(new MultiKey(row));
        }
        
        assertEquals(2, groupNamesInTable.size());
        assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test:testGroup"})));
        assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test4:testGroup4"})));
  
        sql = "select group_uuid, attribute_name, attribute_value from testgrouper_pro_ldap_group_attr";
        
        dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
        
        attributesInTable = new HashSet<MultiKey>();
        
        for (Object[] row: dataInTable) {
          attributesInTable.add(new MultiKey(row));
        }
        
        assertEquals(6, attributesInTable.size());
        assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "groupName", "test:testGroup")));
        assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "subjectId", "test.subject.0")));
        assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "subjectId", "test.subject.8")));
        assertTrue(attributesInTable.contains(new MultiKey("test4:testGroup4", "groupName", "test4:testGroup4")));
        assertTrue(attributesInTable.contains(new MultiKey("test4:testGroup4", "subjectId", "test.subject.6")));
        assertTrue(attributesInTable.contains(new MultiKey("test4:testGroup4", "subjectId", "test.subject.7")));
        
      }

  /**
   * just do a simple full sync of groups and memberships
   */
  public void testSimpleGroupLdapInsertUpdateDeleteRealTime() {
    
    simpleGroupLdapConfigure();

    
    
    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    Stem stem2 = new StemSave(this.grouperSession).assignName("test2").save();
    Stem stem3 = new StemSave(this.grouperSession).assignName("test3").save();
    Stem stem4 = new StemSave(this.grouperSession).assignName("test4").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test2:testGroup2").save();
    Group testGroup3 = new GroupSave(this.grouperSession).assignName("test3:testGroup3").save();
    Group testGroup4 = new GroupSave(this.grouperSession).assignName("test4:testGroup4").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
  
    testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
  
    testGroup3.addMember(SubjectTestHelper.SUBJ4, false);
    testGroup3.addMember(SubjectTestHelper.SUBJ5, false);
  
    testGroup4.addMember(SubjectTestHelper.SUBJ6, false);
    testGroup4.addMember(SubjectTestHelper.SUBJ7, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");
  
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem3);
  
    //lets sync these over
    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());

    Hib3GrouperLoaderLog hib3GrouperLoaderLog = grouperProvisioner.retrieveGrouperProvisioningOutput().getHib3GrouperLoaderLog();
    // we have 4 memberships and 2 groups.  the users arent in the target
    assertEquals(6, GrouperUtil.intValue(hib3GrouperLoaderLog.getTotalCount(), -1));
    assertEquals(0, GrouperUtil.intValue(hib3GrouperLoaderLog.getDeleteCount(), -1));
    // insert those
    assertEquals(6, GrouperUtil.intValue(hib3GrouperLoaderLog.getInsertCount(), -1));
    // had to update the two groups
    assertEquals(0, GrouperUtil.intValue(hib3GrouperLoaderLog.getUpdateCount(), -1));


    String sql = "select uuid from testgrouper_prov_ldap_group";
    
    List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> groupNamesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      groupNamesInTable.add(new MultiKey(row));
    }
    
    assertEquals(2, groupNamesInTable.size());
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test:testGroup"})));
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test3:testGroup3"})));
  
    sql = "select group_uuid, attribute_name, attribute_value from testgrouper_pro_ldap_group_attr";
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> attributesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      attributesInTable.add(new MultiKey(row));
    }
    
    assertEquals(6, attributesInTable.size());
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "groupName", "test:testGroup")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "subjectId", "test.subject.0")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "subjectId", "test.subject.1")));
    assertTrue(attributesInTable.contains(new MultiKey("test3:testGroup3", "groupName", "test3:testGroup3")));
    assertTrue(attributesInTable.contains(new MultiKey("test3:testGroup3", "subjectId", "test.subject.4")));
    assertTrue(attributesInTable.contains(new MultiKey("test3:testGroup3", "subjectId", "test.subject.5")));
  
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("changeLog.consumer." + JOB_NAME + ".class", 
        EsbConsumer.class.getName());
    
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("changeLog.consumer." + JOB_NAME + ".publisher.class", 
        ProvisioningConsumer.class.getName());
    
    //something that will never fire
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("changeLog.consumer." + JOB_NAME + ".quartzCron", 
        "9 59 23 31 12 ? 2099");

    // we dont need an EL filter
//    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("changeLog.consumer." + JOB_NAME + ".elfilter", 
//        "(event.eventType == 'MEMBERSHIP_DELETE' || event.eventType == 'MEMBERSHIP_ADD' || event.eventType == 'MEMBERSHIP_UPDATE')  && event.sourceId == 'jdbc' ");

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("changeLog.consumer." + JOB_NAME + ".provisionerConfigId", "sqlProvTest");

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("changeLog.consumer." + JOB_NAME + ".provisionerJobSyncType", 
        GrouperProvisioningType.incrementalProvisionChangeLog.name());

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("changeLog.consumer." + JOB_NAME + ".publisher.debug", "true");

    //clear out changelog
    // run the provisioner, it will init
    hib3GrouperLoaderLog = incrementalProvision();
    assertEquals(0, GrouperUtil.intValue(hib3GrouperLoaderLog.getTotalCount(), -1));
    assertEquals(0, GrouperUtil.intValue(hib3GrouperLoaderLog.getInsertCount(), -1));
    assertEquals(0, GrouperUtil.intValue(hib3GrouperLoaderLog.getUpdateCount(), -1));
    assertEquals(0, GrouperUtil.intValue(hib3GrouperLoaderLog.getDeleteCount(), -1));

    // add 3
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem4);
  
    // remove 3
    stem3.getAttributeDelegate().removeAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker());
    GrouperProvisioningService.deleteInvalidConfigs();
    // add member, remove member
    testGroup.addMember(SubjectTestHelper.SUBJ8, false);
    testGroup.deleteMember(SubjectTestHelper.SUBJ1, false);

    //make sure unexpected events are handled
    new AttributeDefSave(grouperSession).assignName("test:whateverDef").assignCreateParentStemsIfNotExist(true).save();
    
    // run the provisioner
    hib3GrouperLoaderLog = incrementalProvision();

    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());

    assertTrue(10 < GrouperUtil.intValue(hib3GrouperLoaderLog.getTotalCount(), -1));
    assertEquals(4, GrouperUtil.intValue(hib3GrouperLoaderLog.getDeleteCount(), -1));
    assertEquals(4, GrouperUtil.intValue(hib3GrouperLoaderLog.getInsertCount(), -1));
    assertEquals(1, GrouperUtil.intValue(hib3GrouperLoaderLog.getUpdateCount(), -1));

//TODO    assertEquals(0, this.esbConsumer.internal_esbConsumerTestingData.changeLogEntryListSize);
    
    sql = "select uuid from testgrouper_prov_ldap_group";
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    groupNamesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      groupNamesInTable.add(new MultiKey(row));
    }
    
    assertEquals(2, groupNamesInTable.size());
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test:testGroup"})));
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test4:testGroup4"})));
  
    sql = "select group_uuid, attribute_name, attribute_value from testgrouper_pro_ldap_group_attr";
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    attributesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      attributesInTable.add(new MultiKey(row));
    }
    
    assertEquals(6, attributesInTable.size());
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "groupName", "test:testGroup")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "subjectId", "test.subject.0")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "subjectId", "test.subject.8")));
    assertTrue(attributesInTable.contains(new MultiKey("test4:testGroup4", "groupName", "test4:testGroup4")));
    assertTrue(attributesInTable.contains(new MultiKey("test4:testGroup4", "subjectId", "test.subject.6")));
    assertTrue(attributesInTable.contains(new MultiKey("test4:testGroup4", "subjectId", "test.subject.7")));

    // do an incremental should do nothing
    hib3GrouperLoaderLog = incrementalProvision();
    assertEquals(0, GrouperUtil.intValue(hib3GrouperLoaderLog.getDeleteCount(), -1));
    assertEquals(0, GrouperUtil.intValue(hib3GrouperLoaderLog.getInsertCount(), -1));
    assertEquals(0, GrouperUtil.intValue(hib3GrouperLoaderLog.getUpdateCount(), -1));

    
    sql = "select uuid from testgrouper_prov_ldap_group";
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    groupNamesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      groupNamesInTable.add(new MultiKey(row));
    }
    
    assertEquals(2, groupNamesInTable.size());
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test:testGroup"})));
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test4:testGroup4"})));
  
    sql = "select group_uuid, attribute_name, attribute_value from testgrouper_pro_ldap_group_attr";
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    attributesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      attributesInTable.add(new MultiKey(row));
    }
    
    assertEquals(6, attributesInTable.size());
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "groupName", "test:testGroup")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "subjectId", "test.subject.0")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "subjectId", "test.subject.8")));
    assertTrue(attributesInTable.contains(new MultiKey("test4:testGroup4", "groupName", "test4:testGroup4")));
    assertTrue(attributesInTable.contains(new MultiKey("test4:testGroup4", "subjectId", "test.subject.6")));
    assertTrue(attributesInTable.contains(new MultiKey("test4:testGroup4", "subjectId", "test.subject.7")));

    // do a full should do nothing
    grouperProvisioningOutput = fullProvision();
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    sql = "select uuid from testgrouper_prov_ldap_group";
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    groupNamesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      groupNamesInTable.add(new MultiKey(row));
    }
    
    assertEquals(2, groupNamesInTable.size());
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test:testGroup"})));
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test4:testGroup4"})));
  
    sql = "select group_uuid, attribute_name, attribute_value from testgrouper_pro_ldap_group_attr";
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    attributesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      attributesInTable.add(new MultiKey(row));
    }
    
    assertEquals(6, attributesInTable.size());
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "groupName", "test:testGroup")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "subjectId", "test.subject.0")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "subjectId", "test.subject.8")));
    assertTrue(attributesInTable.contains(new MultiKey("test4:testGroup4", "groupName", "test4:testGroup4")));
    assertTrue(attributesInTable.contains(new MultiKey("test4:testGroup4", "subjectId", "test.subject.6")));
    assertTrue(attributesInTable.contains(new MultiKey("test4:testGroup4", "subjectId", "test.subject.7")));


  }

  private void simpleGroupLdapConfigure() {
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignGroupDeleteType("deleteGroupsIfNotExistInGrouper")
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignGroupAttributesTable(true)
        .assignGroupTableName("testgrouper_prov_ldap_group")
        .assignGroupTableIdColumn("uuid")
        .assignGroupAttributeCount(3)
        .assignProvisioningType("groupAttributes")
      );

  }

  /**
   * esb consumer
   */
  private EsbConsumer esbConsumer;

  /**
   * 
   */
  private final String JOB_NAME = "sqlProvisionerIncremental";

  /**
   * pa use case with group members ldap and user link
   */
  public void testSimpleGroupLdapInsertUpdateDeleteFullSync2() {
    
    simpleGroupLdapConfigure();
        
    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    Stem stem2 = new StemSave(this.grouperSession).assignName("test2").save();
    Stem stem3 = new StemSave(this.grouperSession).assignName("test3").save();
    Stem stem4 = new StemSave(this.grouperSession).assignName("test4").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test2:testGroup2").save();
    Group testGroup3 = new GroupSave(this.grouperSession).assignName("test3:testGroup3").save();
    Group testGroup4 = new GroupSave(this.grouperSession).assignName("test4:testGroup4").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
  
    testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
  
    testGroup3.addMember(SubjectTestHelper.SUBJ4, false);
    testGroup3.addMember(SubjectTestHelper.SUBJ5, false);
  
    testGroup4.addMember(SubjectTestHelper.SUBJ6, false);
    testGroup4.addMember(SubjectTestHelper.SUBJ7, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");
  
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem3);
  
    //lets sync these over
    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());

    String sql = "select uuid from testgrouper_prov_ldap_group";
    
    List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> groupNamesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      groupNamesInTable.add(new MultiKey(row));
    }
    
    assertEquals(2, groupNamesInTable.size());
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test:testGroup"})));
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test3:testGroup3"})));
  
    sql = "select group_uuid, attribute_name, attribute_value from testgrouper_pro_ldap_group_attr";
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> attributesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      attributesInTable.add(new MultiKey(row));
    }
    
    assertEquals(6, attributesInTable.size());
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "groupName", "test:testGroup")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "subjectId", "test.subject.0")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "subjectId", "test.subject.1")));
    assertTrue(attributesInTable.contains(new MultiKey("test3:testGroup3", "groupName", "test3:testGroup3")));
    assertTrue(attributesInTable.contains(new MultiKey("test3:testGroup3", "subjectId", "test.subject.4")));
    assertTrue(attributesInTable.contains(new MultiKey("test3:testGroup3", "subjectId", "test.subject.5")));
  
    // add 4
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem4);
  
    // remove 3
    stem3.getAttributeDelegate().removeAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker());
    GrouperProvisioningService.deleteInvalidConfigs();
    // add member, remove member
    testGroup.addMember(SubjectTestHelper.SUBJ8, false);
    testGroup.deleteMember(SubjectTestHelper.SUBJ1, false);
  
    grouperProvisioningOutput = fullProvision();
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());

    sql = "select uuid from testgrouper_prov_ldap_group";
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    groupNamesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      groupNamesInTable.add(new MultiKey(row));
    }
    
    assertEquals(2, groupNamesInTable.size());
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test:testGroup"})));
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test4:testGroup4"})));
  
    sql = "select group_uuid, attribute_name, attribute_value from testgrouper_pro_ldap_group_attr";
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    attributesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      attributesInTable.add(new MultiKey(row));
    }
    
    assertEquals(6, attributesInTable.size());
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "groupName", "test:testGroup")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "subjectId", "test.subject.0")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "subjectId", "test.subject.8")));
    assertTrue(attributesInTable.contains(new MultiKey("test4:testGroup4", "groupName", "test4:testGroup4")));
    assertTrue(attributesInTable.contains(new MultiKey("test4:testGroup4", "subjectId", "test.subject.6")));
    assertTrue(attributesInTable.contains(new MultiKey("test4:testGroup4", "subjectId", "test.subject.7")));
    
  }

  /**
     * just do a simple full sync of groups and memberships
     */
    public void testSimpleGroupLdapInsertUpdateDeleteRealTimeChangeLogSize() {
      
      simpleGroupLdapConfigure();
          
      Stem stem = new StemSave(this.grouperSession).assignName("test").save();
      Stem stem2 = new StemSave(this.grouperSession).assignName("test2").save();
      Stem stem3 = new StemSave(this.grouperSession).assignName("test3").save();
      Stem stem4 = new StemSave(this.grouperSession).assignName("test4").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
      Group testGroup2 = new GroupSave(this.grouperSession).assignName("test2:testGroup2").save();
      Group testGroup3 = new GroupSave(this.grouperSession).assignName("test3:testGroup3").save();
      Group testGroup4 = new GroupSave(this.grouperSession).assignName("test4:testGroup4").save();
      
      testGroup.addMember(SubjectTestHelper.SUBJ0, false);
      testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
      testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
      testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
    
      testGroup3.addMember(SubjectTestHelper.SUBJ4, false);
      testGroup3.addMember(SubjectTestHelper.SUBJ5, false);
    
      testGroup4.addMember(SubjectTestHelper.SUBJ6, false);
      testGroup4.addMember(SubjectTestHelper.SUBJ7, false);
      
      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("sqlProvTest");
      attributeValue.setTargetName("sqlProvTest");
      attributeValue.setStemScopeString("sub");
    
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem3);
    
    
      Hib3GrouperLoaderLog hib3GrouperLoaderLog = null;
      
      GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("changeLog.consumer." + JOB_NAME + ".class", 
          EsbConsumer.class.getName());
      
      GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("changeLog.consumer." + JOB_NAME + ".publisher.class", 
          ProvisioningConsumer.class.getName());
      
      //something that will never fire
      GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("changeLog.consumer." + JOB_NAME + ".quartzCron", 
          "9 59 23 31 12 ? 2099");
  
      // we dont need an EL filter
  //    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("changeLog.consumer." + JOB_NAME + ".elfilter", 
  //        "(event.eventType == 'MEMBERSHIP_DELETE' || event.eventType == 'MEMBERSHIP_ADD' || event.eventType == 'MEMBERSHIP_UPDATE')  && event.sourceId == 'jdbc' ");
  
      GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("changeLog.consumer." + JOB_NAME + ".provisionerConfigId", "sqlProvTest");
  
      GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("changeLog.consumer." + JOB_NAME + ".provisionerJobSyncType", 
          GrouperProvisioningType.incrementalProvisionChangeLog.name());
  
      GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("changeLog.consumer." + JOB_NAME + ".publisher.debug", "true");
  
      //clear out changelog
      // run the provisioner, it will init
      hib3GrouperLoaderLog = incrementalProvision();
      
      int changeLogTempSize = new GcDbAccess().sql("select count(1) from grouper_change_log_entry_temp").select(int.class);
      assertEquals(0, changeLogTempSize);
      
      // add group 4
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem4);
    
      // remove group 3
      stem3.getAttributeDelegate().removeAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker());
      GrouperProvisioningService.deleteInvalidConfigs();

      // add member, remove member
      testGroup.addMember(SubjectTestHelper.SUBJ8, false);
      testGroup.deleteMember(SubjectTestHelper.SUBJ1, false);
  
      int newChangeLogTempSize = new GcDbAccess().sql("select count(1) from grouper_change_log_entry_temp").select(int.class);
      
      assertTrue(newChangeLogTempSize + "", newChangeLogTempSize - changeLogTempSize < 50);
      
    }

  /**
   * just do a simple full sync of groups and memberships
   */
  public void testSimpleGroupLdapDao() {
    
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignEntityDeleteType("deleteEntitiesIfNotExistInGrouper")
        .assignGroupDeleteType("deleteGroupsIfNotExistInGrouper")
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignGroupAttributesTable(true)
        .assignGroupTableName("testgrouper_prov_ldap_group")
        .assignGroupTableIdColumn("uuid")
        .assignEntityAttributesTable(true)
        .assignEntityTableName("testgrouper_prov_ldap_entity")
        .assignEntityTableIdColumn("entity_uuid")
        .assignEntityAttributeCount(3)
        .assignGroupAttributeCount(3)
        .assignProvisioningType("groupAttributes")
        );
    
    int countFromGroupTable = -1;
    int countFromGroupAttributeTable = -1;
    countFromGroupTable = new GcDbAccess().sql("select count(*) from testgrouper_prov_ldap_group").select(int.class);
    assertEquals(0, countFromGroupTable);
    countFromGroupAttributeTable = new GcDbAccess().sql("select count(*) from testgrouper_pro_ldap_group_attr").select(int.class);
    assertEquals(0, countFromGroupAttributeTable);

    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveProvisioner("sqlProvTest");
    grouperProvisioner.retrieveGrouperProvisioningBehavior().setGrouperProvisioningType(GrouperProvisioningType.fullProvisionFull);
    grouperProvisioner.retrieveGrouperProvisioningConfiguration().configureProvisioner();
    // let the target dao tell the framework what it can do
    grouperProvisioner.retrieveGrouperProvisioningTargetDaoAdapter().getWrappedDao().registerGrouperProvisionerDaoCapabilities(
        grouperProvisioner.retrieveGrouperProvisioningTargetDaoAdapter().getWrappedDao().getGrouperProvisionerDaoCapabilities()
        );

    // let the provisioner tell the framework how the provisioner should behave with respect to the target
    grouperProvisioner.registerProvisioningBehaviors(grouperProvisioner.retrieveGrouperProvisioningBehavior());

    ProvisioningGroup provisioningGroup1 = new ProvisioningGroup(false);
    ProvisioningGroupWrapper provisioningGroupWrapper = new ProvisioningGroupWrapper();
    provisioningGroupWrapper.setGrouperProvisioner(grouperProvisioner);
    provisioningGroup1.setProvisioningGroupWrapper(provisioningGroupWrapper);
    provisioningGroup1.assignAttributeValue("uuid", "abc123");
    provisioningGroup1.assignAttributeValue("groupName", "a:b:c");
    provisioningGroup1.assignAttributeValue("subjectId", "subjectId0");
    provisioningGroup1.assignAttributeValue("subjectId", "subjectId1");

    provisioningGroup1.addInternal_objectChange(new ProvisioningObjectChange("uuid", ProvisioningObjectChangeAction.insert, null, "abc123"));
    provisioningGroup1.addInternal_objectChange(new ProvisioningObjectChange("groupName", ProvisioningObjectChangeAction.insert, null, "a:b:c"));
    provisioningGroup1.addInternal_objectChange(new ProvisioningObjectChange("subjectId", ProvisioningObjectChangeAction.insert, null, "subjectId0"));
    provisioningGroup1.addInternal_objectChange(new ProvisioningObjectChange("subjectId", ProvisioningObjectChangeAction.insert, null, "subjectId1"));

    ProvisioningGroup provisioningGroup2 = new ProvisioningGroup(false);
    provisioningGroupWrapper = new ProvisioningGroupWrapper();
    provisioningGroupWrapper.setGrouperProvisioner(grouperProvisioner);
    provisioningGroup2.setProvisioningGroupWrapper(provisioningGroupWrapper);
    provisioningGroup2.assignAttributeValue("uuid", "def456");
    provisioningGroup2.assignAttributeValue("groupName", "d:e:f");
    provisioningGroup2.assignAttributeValue("subjectId", "subjectId2");
    provisioningGroup2.assignAttributeValue("subjectId", "subjectId3");

    provisioningGroup2.addInternal_objectChange(new ProvisioningObjectChange("uuid", ProvisioningObjectChangeAction.insert, null, "def456"));
    provisioningGroup2.addInternal_objectChange(new ProvisioningObjectChange("groupName", ProvisioningObjectChangeAction.insert, null, "d:e:f"));
    provisioningGroup2.addInternal_objectChange(new ProvisioningObjectChange("subjectId", ProvisioningObjectChangeAction.insert, null, "subjectId2"));
    provisioningGroup2.addInternal_objectChange(new ProvisioningObjectChange("subjectId", ProvisioningObjectChangeAction.insert, null, "subjectId3"));
    
    ProvisioningGroup provisioningGroup3 = new ProvisioningGroup(false);
    provisioningGroupWrapper = new ProvisioningGroupWrapper();
    provisioningGroupWrapper.setGrouperProvisioner(grouperProvisioner);
    provisioningGroup3.setProvisioningGroupWrapper(provisioningGroupWrapper);
    provisioningGroup3.assignAttributeValue("uuid", "ghi789");
    provisioningGroup3.assignAttributeValue("groupName", "g:h:i");
    provisioningGroup3.assignAttributeValue("subjectId", "subjectId4");
    provisioningGroup3.assignAttributeValue("subjectId", "subjectId5");

    provisioningGroup3.addInternal_objectChange(new ProvisioningObjectChange("uuid", ProvisioningObjectChangeAction.insert, null, "ghi789"));
    provisioningGroup3.addInternal_objectChange(new ProvisioningObjectChange("groupName", ProvisioningObjectChangeAction.insert, null, "g:h:i"));
    provisioningGroup3.addInternal_objectChange(new ProvisioningObjectChange("subjectId", ProvisioningObjectChangeAction.insert, null, "subjectId4"));
    provisioningGroup3.addInternal_objectChange(new ProvisioningObjectChange("subjectId", ProvisioningObjectChangeAction.insert, null, "subjectId5"));
    
    grouperProvisioner.retrieveGrouperProvisioningTargetDaoAdapter().insertGroups(new TargetDaoInsertGroupsRequest(GrouperUtil.toList(provisioningGroup1, provisioningGroup2, provisioningGroup3)));

    Set<MultiKey> groupNamesInTable = selectGroupLikeLdapRecords();
    
    assertEquals(3, groupNamesInTable.size());
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"abc123"})));
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"def456"})));
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"ghi789"})));
  
    Set<MultiKey> attributesInTable = selectGroupLikeLdapAttributeRecords();
    
    assertEquals(9, attributesInTable.size());
    assertTrue(attributesInTable.contains(new MultiKey("abc123", "groupName", "a:b:c")));
    assertTrue(attributesInTable.contains(new MultiKey("abc123", "subjectId", "subjectId0")));
    assertTrue(attributesInTable.contains(new MultiKey("abc123", "subjectId", "subjectId1")));
    assertTrue(attributesInTable.contains(new MultiKey("def456", "groupName", "d:e:f")));
    assertTrue(attributesInTable.contains(new MultiKey("def456", "subjectId", "subjectId2")));
    assertTrue(attributesInTable.contains(new MultiKey("def456", "subjectId", "subjectId3")));
    assertTrue(attributesInTable.contains(new MultiKey("ghi789", "groupName", "g:h:i")));
    assertTrue(attributesInTable.contains(new MultiKey("ghi789", "subjectId", "subjectId4")));
    assertTrue(attributesInTable.contains(new MultiKey("ghi789", "subjectId", "subjectId5")));

    // retrieve all groups with memberships
    TargetDaoRetrieveAllGroupsResponse targetDaoRetrieveAllGroupsResponse = grouperProvisioner.retrieveGrouperProvisioningTargetDaoAdapter().retrieveAllGroups(new TargetDaoRetrieveAllGroupsRequest(true));
    Map<String, ProvisioningGroup> idToGroup = new HashMap<String, ProvisioningGroup>();
    for (ProvisioningGroup provisioningGroup : targetDaoRetrieveAllGroupsResponse.getTargetGroups()) {
      idToGroup.put(provisioningGroup.retrieveAttributeValueString("uuid"), provisioningGroup);
    }
    assertEquals(3, idToGroup.size());
    ProvisioningGroup provisioningGroup1retrieved = idToGroup.get("abc123");
    assertEquals("abc123", provisioningGroup1retrieved.retrieveAttributeValueString("uuid"));
    assertEquals("a:b:c", provisioningGroup1retrieved.retrieveAttributeValueString("groupName"));
    assertTrue(provisioningGroup1retrieved.retrieveAttributeValueSet("subjectId").contains("subjectId0"));
    assertTrue(provisioningGroup1retrieved.retrieveAttributeValueSet("subjectId").contains("subjectId1"));
    ProvisioningGroup provisioningGroup2retrieved = idToGroup.get("def456");
    assertEquals("def456", provisioningGroup2retrieved.retrieveAttributeValueString("uuid"));
    assertEquals("d:e:f", provisioningGroup2retrieved.retrieveAttributeValueString("groupName"));
    assertTrue(provisioningGroup2retrieved.retrieveAttributeValueSet("subjectId").contains("subjectId2"));
    assertTrue(provisioningGroup2retrieved.retrieveAttributeValueSet("subjectId").contains("subjectId3"));
    ProvisioningGroup provisioningGroup3retrieved = idToGroup.get("ghi789");
    assertEquals("ghi789", provisioningGroup3retrieved.retrieveAttributeValueString("uuid"));
    assertEquals("g:h:i", provisioningGroup3retrieved.retrieveAttributeValueString("groupName"));
    assertTrue(provisioningGroup3retrieved.retrieveAttributeValueSet("subjectId").contains("subjectId4"));
    assertTrue(provisioningGroup3retrieved.retrieveAttributeValueSet("subjectId").contains("subjectId5"));
    
    // retrieve some groups with memberships
    List<ProvisioningGroup> grouperTargetGroups = GrouperUtil.toList(provisioningGroup1, provisioningGroup2);
    grouperProvisioner.retrieveGrouperProvisioningTranslator().idTargetGroups(
        grouperTargetGroups);

    TargetDaoRetrieveGroupsRequest targetDaoRetrieveGroupsRequest = new TargetDaoRetrieveGroupsRequest(
        grouperTargetGroups, true);
    TargetDaoRetrieveGroupsResponse targetDaoRetrieveGroupsResponse = 
        grouperProvisioner.retrieveGrouperProvisioningTargetDaoAdapter().retrieveGroups(targetDaoRetrieveGroupsRequest);
    idToGroup = new HashMap<String, ProvisioningGroup>();
    for (ProvisioningGroup provisioningGroup : targetDaoRetrieveGroupsResponse.getTargetGroups()) {
      idToGroup.put(provisioningGroup.retrieveAttributeValueString("uuid"), provisioningGroup);
    }
    assertEquals(2, idToGroup.size());
    provisioningGroup1retrieved = idToGroup.get("abc123");
    assertEquals("abc123", provisioningGroup1retrieved.retrieveAttributeValueString("uuid"));
    assertEquals("a:b:c", provisioningGroup1retrieved.retrieveAttributeValueString("groupName"));
    assertTrue(provisioningGroup1retrieved.retrieveAttributeValueSet("subjectId").contains("subjectId0"));
    assertTrue(provisioningGroup1retrieved.retrieveAttributeValueSet("subjectId").contains("subjectId1"));
    provisioningGroup2retrieved = idToGroup.get("def456");
    assertEquals("def456", provisioningGroup2retrieved.retrieveAttributeValueString("uuid"));
    assertEquals("d:e:f", provisioningGroup2retrieved.retrieveAttributeValueString("groupName"));
    assertTrue(provisioningGroup2retrieved.retrieveAttributeValueSet("subjectId").contains("subjectId2"));
    assertTrue(provisioningGroup2retrieved.retrieveAttributeValueSet("subjectId").contains("subjectId3"));
    
    // retrieve some groups without memberships
    targetDaoRetrieveGroupsRequest = new TargetDaoRetrieveGroupsRequest(
        grouperTargetGroups, false);
    targetDaoRetrieveGroupsResponse = 
        grouperProvisioner.retrieveGrouperProvisioningTargetDaoAdapter().retrieveGroups(targetDaoRetrieveGroupsRequest);
    idToGroup = new HashMap<String, ProvisioningGroup>();
    for (ProvisioningGroup provisioningGroup : targetDaoRetrieveGroupsResponse.getTargetGroups()) {
      idToGroup.put(provisioningGroup.retrieveAttributeValueString("uuid"), provisioningGroup);
    }
    assertEquals(2, idToGroup.size());
    provisioningGroup1retrieved = idToGroup.get("abc123");
    assertEquals("abc123", provisioningGroup1retrieved.retrieveAttributeValueString("uuid"));
    assertEquals("a:b:c", provisioningGroup1retrieved.retrieveAttributeValueString("groupName"));
    assertFalse(provisioningGroup1retrieved.hasAttribute("subjectId"));
    provisioningGroup2retrieved = idToGroup.get("def456");
    assertEquals("def456", provisioningGroup2retrieved.retrieveAttributeValueString("uuid"));
    assertEquals("d:e:f", provisioningGroup2retrieved.retrieveAttributeValueString("groupName"));
    assertFalse(provisioningGroup2retrieved.hasAttribute("subjectId"));

    // update groups
    ProvisioningGroup provisioningGroup1update = new ProvisioningGroup(false);
    provisioningGroup1update.assignAttributeValue("uuid", "abc123");
    provisioningGroup1update.assignAttributeValue("groupName", "a:b:c");
    provisioningGroup1update.assignAttributeValue("subjectId", "subjectId0");
    provisioningGroup1update.assignAttributeValue("subjectId", "subjectId1");

    provisioningGroup1update.addInternal_objectChange(new ProvisioningObjectChange("groupName", ProvisioningObjectChangeAction.update, "a:b:c", "a:b:cu"));
    provisioningGroup1update.addInternal_objectChange(new ProvisioningObjectChange("subjectId", ProvisioningObjectChangeAction.insert, null, "subjectId0i"));
    provisioningGroup1update.addInternal_objectChange(new ProvisioningObjectChange("subjectId", ProvisioningObjectChangeAction.delete, "subjectId1", null));
    provisioningGroup1update.addInternal_objectChange(new ProvisioningObjectChange("subjectId", ProvisioningObjectChangeAction.update, "subjectId0", "subjectId0u"));

    ProvisioningGroup provisioningGroup2update = new ProvisioningGroup(false);
    provisioningGroup2update.assignAttributeValue("uuid", "def456");
    provisioningGroup2update.assignAttributeValue("groupName", "d:e:f");
    provisioningGroup2update.assignAttributeValue("subjectId", "subjectId2");
    provisioningGroup2update.assignAttributeValue("subjectId", "subjectId3");

    provisioningGroup2update.addInternal_objectChange(new ProvisioningObjectChange("groupName", ProvisioningObjectChangeAction.update, "d:e:f", "d:e:fu"));
    provisioningGroup2update.addInternal_objectChange(new ProvisioningObjectChange("subjectId", ProvisioningObjectChangeAction.insert, null, "subjectId2i"));
    provisioningGroup2update.addInternal_objectChange(new ProvisioningObjectChange("subjectId", ProvisioningObjectChangeAction.delete, "subjectId3", null));
    provisioningGroup2update.addInternal_objectChange(new ProvisioningObjectChange("subjectId", ProvisioningObjectChangeAction.update, "subjectId2", "subjectId2u"));

    TargetDaoUpdateGroupsRequest targetDaoUpdateGroupsRequest = new TargetDaoUpdateGroupsRequest(
        GrouperUtil.toList(provisioningGroup1update, provisioningGroup2update));

    TargetDaoUpdateGroupsResponse targetDaoUpdateGroupsResponse = 
        grouperProvisioner.retrieveGrouperProvisioningTargetDaoAdapter().updateGroups(targetDaoUpdateGroupsRequest);
    
    groupNamesInTable = selectGroupLikeLdapRecords();
    
    assertEquals(3, groupNamesInTable.size());
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"abc123"})));
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"def456"})));
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"ghi789"})));
  
    attributesInTable = selectGroupLikeLdapAttributeRecords();
    
    assertEquals(9, attributesInTable.size());
    assertTrue(attributesInTable.contains(new MultiKey("abc123", "groupName", "a:b:cu")));
    assertTrue(attributesInTable.contains(new MultiKey("abc123", "subjectId", "subjectId0i")));
    assertTrue(attributesInTable.contains(new MultiKey("abc123", "subjectId", "subjectId0u")));
    assertTrue(attributesInTable.contains(new MultiKey("def456", "groupName", "d:e:fu")));
    assertTrue(attributesInTable.contains(new MultiKey("def456", "subjectId", "subjectId2i")));
    assertTrue(attributesInTable.contains(new MultiKey("def456", "subjectId", "subjectId2u")));
    assertTrue(attributesInTable.contains(new MultiKey("ghi789", "groupName", "g:h:i")));
    assertTrue(attributesInTable.contains(new MultiKey("ghi789", "subjectId", "subjectId4")));
    assertTrue(attributesInTable.contains(new MultiKey("ghi789", "subjectId", "subjectId5")));

    
    // delete groups
    grouperProvisioner.retrieveGrouperProvisioningTargetDaoAdapter().deleteGroups(new TargetDaoDeleteGroupsRequest(
        grouperTargetGroups));

    groupNamesInTable = selectGroupLikeLdapRecords();
    
    assertEquals(1, groupNamesInTable.size());
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"ghi789"})));
  
    attributesInTable = selectGroupLikeLdapAttributeRecords();
    
    assertEquals(3, attributesInTable.size());
    assertTrue(attributesInTable.contains(new MultiKey("ghi789", "groupName", "g:h:i")));
    assertTrue(attributesInTable.contains(new MultiKey("ghi789", "subjectId", "subjectId4")));
    assertTrue(attributesInTable.contains(new MultiKey("ghi789", "subjectId", "subjectId5")));

    // insert some entities
    new GcDbAccess().sql("insert into testgrouper_prov_ldap_entity (entity_uuid) values (?)").addBindVar("subject0uuid").executeSql();
    new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
      .addBindVar("subject0uuid").addBindVar("dn").addBindVar("subject0").executeSql();
    new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
      .addBindVar("subject0uuid").addBindVar("employeeId").addBindVar("10021368").executeSql();
    
    new GcDbAccess().sql("insert into testgrouper_prov_ldap_entity (entity_uuid) values (?)").addBindVar("subject1uuid").executeSql();
    new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
      .addBindVar("subject1uuid").addBindVar("dn").addBindVar("subject1").executeSql();
    new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
      .addBindVar("subject1uuid").addBindVar("employeeId").addBindVar("12345678").executeSql();

    new GcDbAccess().sql("insert into testgrouper_prov_ldap_entity (entity_uuid) values (?)").addBindVar("subject2uuid").executeSql();
    new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
      .addBindVar("subject2uuid").addBindVar("dn").addBindVar("subject2").executeSql();
    new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
      .addBindVar("subject2uuid").addBindVar("employeeId").addBindVar("34567890").executeSql();

    // retrieve all entities
    TargetDaoRetrieveAllEntitiesResponse targetDaoRetrieveAllEntitiesResponse = grouperProvisioner.retrieveGrouperProvisioningTargetDaoAdapter().retrieveAllEntities(new TargetDaoRetrieveAllEntitiesRequest());
    Map<String, ProvisioningEntity> idToEntity = new HashMap<String, ProvisioningEntity>();
    for (ProvisioningEntity provisioningEntity : targetDaoRetrieveAllEntitiesResponse.getTargetEntities()) {
      idToEntity.put(provisioningEntity.retrieveAttributeValueString("entity_uuid"), provisioningEntity);
    }
    assertEquals(3, idToEntity.size());
    ProvisioningEntity provisioningEntity1retrieved = idToEntity.get("subject0uuid");
    assertEquals(provisioningEntity1retrieved.toString(), "subject0uuid", provisioningEntity1retrieved.retrieveAttributeValueString("entity_uuid"));
    assertEquals("subject0", provisioningEntity1retrieved.retrieveAttributeValueString("dn"));
    assertEquals("10021368", provisioningEntity1retrieved.retrieveAttributeValueString("employeeId"));
    ProvisioningEntity provisioningEntity2retrieved = idToEntity.get("subject1uuid");
    assertEquals("subject1", provisioningEntity2retrieved.retrieveAttributeValueString("dn"));
    assertEquals("12345678", provisioningEntity2retrieved.retrieveAttributeValueString("employeeId"));
    ProvisioningEntity provisioningEntity3retrieved = idToEntity.get("subject2uuid");
    assertEquals("subject2", provisioningEntity3retrieved.retrieveAttributeValueString("dn"));
    assertEquals("34567890", provisioningEntity3retrieved.retrieveAttributeValueString("employeeId"));
    
//    // retrieve some groups with memberships
//    TargetDaoRetrieveEntitiesRequest targetDaoRetrieveEntitiesRequest = new TargetDaoRetrieveEntitiesRequest(
//        GrouperUtil.toList(provisioningEntity1, provisioningEntity2), true);
//    TargetDaoRetrieveEntitiesResponse targetDaoRetrieveEntitiesResponse = 
//        grouperProvisioner.retrieveTargetDao().retrieveEntities(targetDaoRetrieveEntitiesRequest);
//    idToEntity = new HashMap<String, ProvisioningEntity>();
//    for (ProvisioningGroup provisioningGroup : targetDaoRetrieveEntitiesResponse.getTargetGroups()) {
//      idToEntity.put(provisioningGroup.getId(), provisioningGroup);
//    }
//    assertEquals(2, idToEntity.size());
//    provisioningEntity1retrieved = idToEntity.get("abc123");
//    assertEquals("abc123", provisioningEntity1retrieved.getId());
//    assertEquals("a:b:c", provisioningEntity1retrieved.retrieveAttributeValueString("groupName"));
//    assertTrue(provisioningEntity1retrieved.retrieveAttributeValueSet("subjectId").contains("subjectId0"));
//    assertTrue(provisioningEntity1retrieved.retrieveAttributeValueSet("subjectId").contains("subjectId1"));
//    provisioningEntity2retrieved = idToEntity.get("def456");
//    assertEquals("def456", provisioningEntity2retrieved.getId());
//    assertEquals("d:e:f", provisioningEntity2retrieved.retrieveAttributeValueString("groupName"));
//    assertTrue(provisioningEntity2retrieved.retrieveAttributeValueSet("subjectId").contains("subjectId2"));
//    assertTrue(provisioningEntity2retrieved.retrieveAttributeValueSet("subjectId").contains("subjectId3"));

    
  }

  public Set<MultiKey> selectGroupLikeLdapAttributeRecords() {
    String sql = "select group_uuid, attribute_name, attribute_value from testgrouper_pro_ldap_group_attr";
    
    List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> attributesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      attributesInTable.add(new MultiKey(row));
    }
    return attributesInTable;
  }

  public Set<MultiKey> selectGroupLikeLdapRecords() {
    String sql = "select uuid from testgrouper_prov_ldap_group";
    
    List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> groupNamesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      groupNamesInTable.add(new MultiKey(row));
    }
    return groupNamesInTable;
  }

  /**
   * @param ddlVersionBean
   * @param database
   */
  public void createTableLdapEntityAttr(String suffix, String tableName, String entityTableName) {
  
    try {
      new GcDbAccess().sql("select count(*) from " + tableName).select(int.class);
    } catch (Exception e) {
      //we need to delete the test table if it is there, and create a new one
      //drop field id col, first drop foreign keys
      GrouperDdlUtils.changeDatabase(GrouperTestDdl.V1.getObjectName(), new DdlUtilsChangeDatabase() {
    
        public void changeDatabase(DdlVersionBean ddlVersionBean) {
          
          Database database = ddlVersionBean.getDatabase();

          Table loaderTable = GrouperDdlUtils.ddlutilsFindOrCreateTable(database, tableName);
          
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "entity_uuid", Types.VARCHAR, "40", false, true);
        
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "entity_attribute_name", Types.VARCHAR, "200", false, true);
        
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "entity_attribute_value", Types.VARCHAR, "200", false, false);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "last_modified", Types.TIMESTAMP, "200", false, false);
        

        }
        
      });
      
      // GrouperDdlUtils does not find the table that was created right above so we're relying on GcDbAccess
      new GcDbAccess().sql("CREATE INDEX testgrouper_pro_ldap_eidx0"+StringUtils.trimToEmpty(suffix)+ " ON "+tableName+" (entity_uuid,entity_attribute_name)").executeSql();
      
//      new GcDbAccess().sql("alter table "+tableName + " add CONSTRAINT testgrouper_pro_ldap_efk"+StringUtils.trimToEmpty(suffix) + " FOREIGN KEY (entity_uuid) REFERENCES "+entityTableName+"(entity_uuid) ON DELETE CASCADE ON UPDATE CASCADE").executeSql();
      
    }

  }

  /**
   * just do a simple full sync of groups and memberships
   */
  public void testSimpleGroupLdapPa() {
    
    long started = System.currentTimeMillis();
    
    configureLdapPaTestCase();

        
    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    Stem stem2 = new StemSave(this.grouperSession).assignName("test2").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test2:testGroup2").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
    testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    // add some entities
    for (int i=0;i<10;i++) {
      String uuid = GrouperUuid.getUuid();
      String dn = "dn_test.subject." + i;
      new GcDbAccess().sql("insert into testgrouper_prov_ldap_entity (entity_uuid) values (?)").addBindVar(uuid).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("dn").addBindVar(dn).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("employeeId").addBindVar("test.subject." + i).executeSql();
    }
    
    
    //AttributeAssign attributeAssign = stem.getAttributeDelegate().addAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker()).getAttributeAssign();
    //attributeAssign.getAttributeValueDelegate().assignValueString(GrouperProvisioningAttributeNames.retrieveAttributeDefNameDoProvision())
    
    //lets sync these over
    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    
    // make sure some time has passed
    GrouperUtil.sleep(1000);
    
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());

    String sql = "select uuid from testgrouper_prov_ldap_group";
    
    List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> groupNamesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      groupNamesInTable.add(new MultiKey(row));
    }
    
    assertEquals(1, groupNamesInTable.size());
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test:testGroup"})));

    sql = "select group_uuid, attribute_name, attribute_value from testgrouper_pro_ldap_group_attr";
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> attributesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      attributesInTable.add(new MultiKey(row));
    }
    
    assertEquals(6, attributesInTable.size());
    
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "cn", "test:testGroup")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "dn", "cn=test:testGroup,OU=Grouper,OU=365Groups,DC=one,DC=upenn,DC=edu")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "gidNumber", "" + testGroup.getIdIndex())));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "objectClass", "group")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "member", "dn_test.subject.0")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "member", "dn_test.subject.1")));
    //object changes
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectInserts().getProvisioningGroups()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectInserts().getProvisioningEntities()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectInserts().getProvisioningMemberships()));
    assertEquals(1, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningGroups()));
    // 0, not 2.  entity_uuid is assigned by the target, so configureLdapPaTestCase blanks its
    // translation - Grouper no longer computes a value for it, so there is nothing to change.
    // (It used to translate from the Grouper entity id, which differed from the random uuid the
    // test seeds, producing one update per provisioned entity - hence the old expectation of 2.)
    // The other two entity attributes cannot produce an update either: dn is only read, into the
    // entity attribute value cache, and employeeId already equals the subjectId Grouper would write.
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningEntities()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningMemberships()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectDeletes().getProvisioningGroups()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectDeletes().getProvisioningEntities()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectDeletes().getProvisioningMemberships()));
    
    // field changes
    assertEquals(2, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningGroups().iterator().next().getInternal_objectChanges()));
    List<ProvisioningObjectChange> provisioningObjectChanges = new ArrayList<ProvisioningObjectChange>(
        grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningGroups().iterator().next().getInternal_objectChanges());
    assertEquals(ProvisioningObjectChangeAction.insert, provisioningObjectChanges.get(0).getProvisioningObjectChangeAction());
    assertEquals(ProvisioningObjectChangeAction.insert, provisioningObjectChanges.get(1).getProvisioningObjectChangeAction());
    assertEquals("member", provisioningObjectChanges.get(0).getAttributeName());
    assertEquals("member", provisioningObjectChanges.get(1).getAttributeName());

    //get the grouper_sync and check cols
    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");
    assertEquals(1, gcGrouperSync.getGroupCount().intValue());
    assertEquals(2, gcGrouperSync.getUserCount().intValue());
    assertEquals(2, gcGrouperSync.getRecordsCount().intValue());
    assertTrue(started <  gcGrouperSync.getLastFullSyncRun().getTime());
    assertTrue(new Timestamp(System.currentTimeMillis()) + " > " + new Timestamp(gcGrouperSync.getLastFullSyncRun().getTime()), System.currentTimeMillis() >  gcGrouperSync.getLastFullSyncRun().getTime());
    assertTrue(started < gcGrouperSync.getLastUpdated().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSync.getLastUpdated().getTime());
    
    GcGrouperSyncJob gcGrouperSyncJob = gcGrouperSync.getGcGrouperSyncJobDao().jobRetrieveBySyncType("fullProvisionFull");
    assertEquals(100, gcGrouperSyncJob.getPercentComplete().intValue());
    assertEquals(GcGrouperSyncJobState.notRunning, gcGrouperSyncJob.getJobState());
    assertTrue(started < gcGrouperSyncJob.getLastSyncTimestamp().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncJob.getLastSyncTimestamp().getTime());
    assertTrue(started < gcGrouperSyncJob.getLastTimeWorkWasDone().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncJob.getLastTimeWorkWasDone().getTime());
    assertTrue(started < gcGrouperSyncJob.getHeartbeat().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncJob.getHeartbeat().getTime());
    assertTrue(started < gcGrouperSyncJob.getLastUpdated().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncJob.getLastUpdated().getTime());
    assertNull(gcGrouperSyncJob.getErrorMessage());
    assertNull(gcGrouperSyncJob.getErrorTimestamp());
    
    GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
    assertEquals(testGroup.getId(), gcGrouperSyncGroup.getGroupId());
    assertEquals(testGroup.getName(), gcGrouperSyncGroup.getGroupName());
    assertEquals(testGroup.getIdIndex(), gcGrouperSyncGroup.getGroupIdIndex());
    assertEquals("T", gcGrouperSyncGroup.getProvisionableDb());
    assertEquals("T", gcGrouperSyncGroup.getInTargetDb());
    assertEquals("T", gcGrouperSyncGroup.getInTargetInsertOrExistsDb());
    assertTrue(started < gcGrouperSyncGroup.getInTargetStart().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncGroup.getInTargetStart().getTime());
    assertNull(gcGrouperSyncGroup.getInTargetEnd());
    assertTrue(started < gcGrouperSyncGroup.getProvisionableStart().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncGroup.getProvisionableStart().getTime());
    assertNull(gcGrouperSyncGroup.getProvisionableEnd());
    assertTrue(started < gcGrouperSyncGroup.getLastUpdated().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncGroup.getLastUpdated().getTime());
    assertEquals("cn=test:testGroup,OU=Grouper,OU=365Groups,DC=one,DC=upenn,DC=edu", gcGrouperSyncGroup.getGroupAttributeValueCache2());
    assertNull(gcGrouperSyncGroup.getGroupAttributeValueCache0());
    assertNull(gcGrouperSyncGroup.getGroupAttributeValueCache1());
    assertNull(gcGrouperSyncGroup.getGroupAttributeValueCache3());
    assertNotNull(gcGrouperSyncGroup.getLastGroupMetadataSync());
    assertNull(gcGrouperSyncGroup.getErrorMessage());
    assertNull(gcGrouperSyncGroup.getErrorTimestamp());
    assertNotNull(gcGrouperSyncGroup.getLastGroupSync());

    Member testSubject0member = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ0, true);
    
    GcGrouperSyncMember gcGrouperSyncMember = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(testSubject0member.getId());
    assertEquals(testSubject0member.getId(), gcGrouperSyncMember.getMemberId());
    assertEquals(testSubject0member.getSubjectId(), gcGrouperSyncMember.getSubjectId());
    assertEquals(testSubject0member.getSubjectSourceId(), gcGrouperSyncMember.getSourceId());
    assertEquals(testSubject0member.getSubjectIdentifier0(), gcGrouperSyncMember.getSubjectIdentifier());
    assertEquals("T", gcGrouperSyncMember.getProvisionableDb());
    assertEquals("T", gcGrouperSyncMember.getInTargetDb());
    assertEquals("F", gcGrouperSyncMember.getInTargetInsertOrExistsDb());
    assertTrue(started < gcGrouperSyncMember.getInTargetStart().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncMember.getInTargetStart().getTime());
    assertNull(gcGrouperSyncMember.getInTargetEnd());
    assertTrue(started < gcGrouperSyncMember.getProvisionableStart().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncMember.getProvisionableStart().getTime());
    assertNull(gcGrouperSyncMember.getProvisionableEnd());
    assertTrue(started < gcGrouperSyncMember.getLastUpdated().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncMember.getLastUpdated().getTime());
    assertNull(gcGrouperSyncMember.getEntityAttributeValueCache0());
    assertNull(gcGrouperSyncMember.getEntityAttributeValueCache1());
    assertEquals("dn_test.subject.0", gcGrouperSyncMember.getEntityAttributeValueCache2());
    assertNull(gcGrouperSyncMember.getEntityAttributeValueCache3());
    assertNull(gcGrouperSyncMember.getLastUserMetadataSync());
    assertNull(gcGrouperSyncMember.getErrorMessage());
    assertNull(gcGrouperSyncMember.getErrorTimestamp());
    assertNull(gcGrouperSyncMember.getLastUserSync());

    GcGrouperSyncMembership gcGrouperSyncMembership = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup.getId(), testSubject0member.getId());
    assertEquals("T", gcGrouperSyncMembership.getInTargetDb());
    assertEquals("T", gcGrouperSyncMembership.getInTargetInsertOrExistsDb());
    assertTrue(started < gcGrouperSyncMembership.getInTargetStart().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncMembership.getInTargetStart().getTime());
    assertNull(gcGrouperSyncMembership.getInTargetEnd());
    assertTrue(started < gcGrouperSyncMembership.getLastUpdated().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncMembership.getLastUpdated().getTime());
    assertNull(gcGrouperSyncMembership.getMembershipId());
    assertNull(gcGrouperSyncMembership.getMembershipId2());
    assertNull(gcGrouperSyncMembership.getErrorMessage());
    assertNull(gcGrouperSyncMembership.getErrorTimestamp());


  }


  /**
   * just do a simple full sync of groups and memberships, rename the group, find it with matching old values
   */
  public void testSimpleGroupLdapPaFullRenameMatchingOld() {
    
    long started = System.currentTimeMillis();
    
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignGroupDeleteType("deleteGroupsIfGrouperDeleted")
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignEntityAttributesTable(true)
        .assignGroupAttributesTable(true)
        .assignGroupTableName("testgrouper_prov_ldap_group")
        .assignGroupTableIdColumn("uuid")
        .assignEntityTableName("testgrouper_prov_ldap_entity")
        .assignEntityTableIdColumn("entity_uuid")
        .assignHasTargetEntityLink(true)
        .assignEntityAttributeCount(3)
        .assignGroupAttributeCount(6)
        .assignProvisioningType("groupAttributes")
        .addExtraConfig("logCommandsAlways", "false")
        );
    
        
    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    Stem stem2 = new StemSave(this.grouperSession).assignName("test2").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test2:testGroup2").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
    testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    // add some entities
    for (int i=0;i<10;i++) {
      String uuid = GrouperUuid.getUuid();
      String dn = "dn_test.subject." + i;
      new GcDbAccess().sql("insert into testgrouper_prov_ldap_entity (entity_uuid) values (?)").addBindVar(uuid).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("dn").addBindVar(dn).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("employeeId").addBindVar("test.subject." + i).executeSql();
    }
    
    
    //lets sync these over
    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    
    // make sure some time has passed
    GrouperUtil.sleep(1000);
    
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());

    String sql = "select uuid from testgrouper_prov_ldap_group";
    
    List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> groupNamesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      groupNamesInTable.add(new MultiKey(row));
    }
    
    assertEquals(1, groupNamesInTable.size());
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test:testGroup"})));

    sql = "select group_uuid, attribute_name, attribute_value from testgrouper_pro_ldap_group_attr";
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> attributesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      attributesInTable.add(new MultiKey(row));
    }
    
    assertEquals(6, attributesInTable.size());
    
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "cn", "test:testGroup")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "dn", "cn=test:testGroup,OU=Grouper,OU=365Groups,DC=one,DC=upenn,DC=edu")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "gidNumber", "" + testGroup.getIdIndex())));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "objectClass", "group")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "member", "dn_test.subject.0")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "member", "dn_test.subject.1")));
    //object changes
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectInserts().getProvisioningGroups()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectInserts().getProvisioningEntities()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectInserts().getProvisioningMemberships()));
    assertEquals(1, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningGroups()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningEntities()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningMemberships()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectDeletes().getProvisioningGroups()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectDeletes().getProvisioningEntities()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectDeletes().getProvisioningMemberships()));
    
    // field changes
    assertEquals(2, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningGroups().iterator().next().getInternal_objectChanges()));
    List<ProvisioningObjectChange> provisioningObjectChanges = new ArrayList<ProvisioningObjectChange>(
        grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningGroups().iterator().next().getInternal_objectChanges());
    assertEquals(ProvisioningObjectChangeAction.insert, provisioningObjectChanges.get(0).getProvisioningObjectChangeAction());
    assertEquals(ProvisioningObjectChangeAction.insert, provisioningObjectChanges.get(1).getProvisioningObjectChangeAction());
    assertEquals("member", provisioningObjectChanges.get(0).getAttributeName());
    assertEquals("member", provisioningObjectChanges.get(1).getAttributeName());

    //get the grouper_sync and check cols
    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");
    
    GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
    assertEquals("cn=test:testGroup,OU=Grouper,OU=365Groups,DC=one,DC=upenn,DC=edu", gcGrouperSyncGroup.getGroupAttributeValueCache2());

    Member testSubject0member = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ0, true);
    
    GcGrouperSyncMember gcGrouperSyncMember = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(testSubject0member.getId());
    assertEquals("dn_test.subject.0", gcGrouperSyncMember.getEntityAttributeValueCache2());

    new GroupSave().assignGroupNameToEdit(testGroup.getName()).assignName(testGroup.getName() + "New").save();

    //lets sync these over
    grouperProvisioningOutput = fullProvision();
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    
    // make sure some time has passed
    GrouperUtil.sleep(1000);
    
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());

    sql = "select uuid from testgrouper_prov_ldap_group";
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    groupNamesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      groupNamesInTable.add(new MultiKey(row));
    }
    
    assertEquals(1, groupNamesInTable.size());
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test:testGroupNew"})));

    sql = "select group_uuid, attribute_name, attribute_value from testgrouper_pro_ldap_group_attr";
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    attributesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      attributesInTable.add(new MultiKey(row));
    }
    
    assertEquals(6, attributesInTable.size());
    
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroupNew", "cn", "test:testGroupNew")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroupNew", "dn", "cn=test:testGroupNew,OU=Grouper,OU=365Groups,DC=one,DC=upenn,DC=edu")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroupNew", "gidNumber", "" + testGroup.getIdIndex())));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroupNew", "objectClass", "group")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroupNew", "member", "dn_test.subject.0")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroupNew", "member", "dn_test.subject.1")));
    //object changes
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectInserts().getProvisioningGroups()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectInserts().getProvisioningEntities()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectInserts().getProvisioningMemberships()));
    assertEquals(1, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningGroups()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningEntities()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningMemberships()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectDeletes().getProvisioningGroups()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectDeletes().getProvisioningEntities()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectDeletes().getProvisioningMemberships()));
    
    // field changes
    assertEquals(3, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningGroups().iterator().next().getInternal_objectChanges()));
    provisioningObjectChanges = new ArrayList<ProvisioningObjectChange>(
        grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningGroups().iterator().next().getInternal_objectChanges());
    assertEquals(ProvisioningObjectChangeAction.update, provisioningObjectChanges.get(0).getProvisioningObjectChangeAction());
    assertEquals(ProvisioningObjectChangeAction.update, provisioningObjectChanges.get(1).getProvisioningObjectChangeAction());
    assertEquals(ProvisioningObjectChangeAction.update, provisioningObjectChanges.get(2).getProvisioningObjectChangeAction());

    //get the grouper_sync and check cols
    gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");
    
    gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
    assertEquals("cn=test:testGroupNew,OU=Grouper,OU=365Groups,DC=one,DC=upenn,DC=edu", gcGrouperSyncGroup.getGroupAttributeValueCache2());

    testSubject0member = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ0, true);
    
    gcGrouperSyncMember = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(testSubject0member.getId());
    assertEquals("dn_test.subject.0", gcGrouperSyncMember.getEntityAttributeValueCache2());

  }


  public SqlProvisionerTestConfigInput configureLdapPaTestCase() {
    SqlProvisionerTestConfigInput sqlProvisionerTestConfigInput = new SqlProvisionerTestConfigInput()
        .assignGroupDeleteType("deleteGroupsIfGrouperDeleted")
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignEntityAttributesTable(true)
        .assignGroupAttributesTable(true)
        .assignGroupTableName("testgrouper_prov_ldap_group")
        .assignGroupTableIdColumn("uuid")
        .assignEntityTableName("testgrouper_prov_ldap_entity")
        .assignEntityTableIdColumn("entity_uuid")
        .assignHasTargetEntityLink(true)
        .assignEntityAttributeCount(3)
        .assignGroupAttributeCount(6)
        .addExtraConfig("customizeEntityCrud", "false")
        .addExtraConfig("makeChangesToEntities", "true")
        .assignProvisioningType("groupAttributes")
        .addExtraConfig("targetEntityAttribute.2.showAdvancedAttribute", "true")
        .addExtraConfig("targetEntityAttribute.2.showAttributeCrud", "true")
        .addExtraConfig("targetEntityAttribute.2.update", "false")
        .addExtraConfig("logAllObjectsVerboseForTheseSubjectIds", "test.subject.0")
        .addExtraConfig("logAllObjectsVerboseForTheseGroupNames", "test:testGroup")
        // entity_uuid is assigned by the target, so don't translate it from Grouper
        .addExtraConfig("targetEntityAttribute.2.translateExpressionType", "")
        .addExtraConfig("targetEntityAttribute.2.translateFromGrouperProvisioningEntityField", "");
    SqlProvisionerTestUtils.configureSqlProvisioner(sqlProvisionerTestConfigInput
        );
    return sqlProvisionerTestConfigInput;
  }
  

  /**
   * just do a simple full sync of groups and memberships
   */
  public void testSimpleGroupLdapPaRealTime() {
    
    long started = System.currentTimeMillis();

    configureLdapPaTestCase();

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    Stem stem2 = new StemSave(this.grouperSession).assignName("test2").save();
    Stem stem3 = new StemSave(this.grouperSession).assignName("test3").save();
    Stem stem4 = new StemSave(this.grouperSession).assignName("test4").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test2:testGroup2").save();
    Group testGroup3 = new GroupSave(this.grouperSession).assignName("test3:testGroup3").save();
    Group testGroup4 = new GroupSave(this.grouperSession).assignName("test4:testGroup4").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
  
    testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
  
    testGroup3.addMember(SubjectTestHelper.SUBJ4, false);
    testGroup3.addMember(SubjectTestHelper.SUBJ5, false);
  
    testGroup4.addMember(SubjectTestHelper.SUBJ6, false);
    testGroup4.addMember(SubjectTestHelper.SUBJ7, false);

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    // add some entities
    for (int i=0;i<10;i++) {
      String uuid = GrouperUuid.getUuid();
      String dn = "dn_test.subject." + i;
      new GcDbAccess().sql("insert into testgrouper_prov_ldap_entity (entity_uuid) values (?)").addBindVar(uuid).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("dn").addBindVar(dn).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("employeeId").addBindVar("test.subject." + i).executeSql();
    }
    
    
    //AttributeAssign attributeAssign = stem.getAttributeDelegate().addAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker()).getAttributeAssign();
    //attributeAssign.getAttributeValueDelegate().assignValueString(GrouperProvisioningAttributeNames.retrieveAttributeDefNameDoProvision())
    
    //lets sync these over
    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());

    String sql = "select uuid from testgrouper_prov_ldap_group";
    
    List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> groupNamesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      groupNamesInTable.add(new MultiKey(row));
    }
    
    assertEquals(1, groupNamesInTable.size());
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test:testGroup"})));

    sql = "select group_uuid, attribute_name, attribute_value from testgrouper_pro_ldap_group_attr";
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> attributesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      attributesInTable.add(new MultiKey(row));
    }
    
    assertEquals(6, attributesInTable.size());
    
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "cn", "test:testGroup")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "dn", "cn=test:testGroup,OU=Grouper,OU=365Groups,DC=one,DC=upenn,DC=edu")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "gidNumber", "" + testGroup.getIdIndex())));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "objectClass", "group")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "member", "dn_test.subject.0")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "member", "dn_test.subject.1")));
    
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = null;
    
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("changeLog.consumer." + JOB_NAME + ".class").value(EsbConsumer.class.getName()).store();
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("changeLog.consumer." + JOB_NAME + ".publisher.class").value(ProvisioningConsumer.class.getName()).store();
    
    //something that will never fire
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("changeLog.consumer." + JOB_NAME + ".quartzCron").value("9 59 23 31 12 ? 2099").store();
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("changeLog.consumer." + JOB_NAME + ".provisionerConfigId").value("sqlProvTest").store();
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("changeLog.consumer." + JOB_NAME + ".provisionerJobSyncType").value(GrouperProvisioningType.incrementalProvisionChangeLog.name()).store();
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("changeLog.consumer." + JOB_NAME + ".publisher.debug").value("true").store();
    
    //clear out changelog
    // run the provisioner, it will init
    hib3GrouperLoaderLog = incrementalProvision();
    
    // add 4
    attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem4);
  
    // remove 3:  note, its not on 3 so im not sure what this is doing
    stem3.getAttributeDelegate().removeAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker());
 
    GrouperProvisioningService.deleteInvalidConfigs();
    // add member, remove member
    testGroup.addMember(SubjectTestHelper.SUBJ8, false);
    testGroup.deleteMember(SubjectTestHelper.SUBJ1, false);

    //make sure unexpected events are handled
    new AttributeDefSave(grouperSession).assignName("test:whateverDef").assignCreateParentStemsIfNotExist(true).save();
    
    // run the provisioner
    hib3GrouperLoaderLog = incrementalProvision();

    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());
    
    //TODO add in all counts and look in target and make sure right
    // this includes fields and attributes etc
    assertEquals(1, GrouperUtil.intValue(hib3GrouperLoaderLog.getDeleteCount(), -1));


  }

  /**
   * just do a simple full sync of groups and memberships
   */
  public void testSimpleGroupLdapPaRealTimeAddMember() {
    
    long started = System.currentTimeMillis();

    configureLdapPaTestCase();

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    Stem stem2 = new StemSave(this.grouperSession).assignName("test2").save();
    Stem stem3 = new StemSave(this.grouperSession).assignName("test3").save();
    Stem stem4 = new StemSave(this.grouperSession).assignName("test4").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test2:testGroup2").save();
    Group testGroup3 = new GroupSave(this.grouperSession).assignName("test3:testGroup3").save();
    Group testGroup4 = new GroupSave(this.grouperSession).assignName("test4:testGroup4").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
  
    testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
  
    testGroup3.addMember(SubjectTestHelper.SUBJ4, false);
    testGroup3.addMember(SubjectTestHelper.SUBJ5, false);
  
    testGroup4.addMember(SubjectTestHelper.SUBJ6, false);
    testGroup4.addMember(SubjectTestHelper.SUBJ7, false);

    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    // add some entities
    for (int i=0;i<10;i++) {
      String uuid = GrouperUuid.getUuid();
      String dn = "dn_test.subject." + i;
      new GcDbAccess().sql("insert into testgrouper_prov_ldap_entity (entity_uuid) values (?)").addBindVar(uuid).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("dn").addBindVar(dn).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("employeeId").addBindVar("test.subject." + i).executeSql();
    }
    
    
    //AttributeAssign attributeAssign = stem.getAttributeDelegate().addAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker()).getAttributeAssign();
    //attributeAssign.getAttributeValueDelegate().assignValueString(GrouperProvisioningAttributeNames.retrieveAttributeDefNameDoProvision())
    
    //lets sync these over
    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    GrouperUtil.sleep(500);
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());

    assertLdapGroupNamesInTable(GrouperUtil.toSet("test:testGroup"));

    assertLdapAttributesInTable(GrouperUtil.toSet(
        new MultiKey("test:testGroup", "cn", "test:testGroup"),
        new MultiKey("test:testGroup", "dn", "cn=test:testGroup,OU=Grouper,OU=365Groups,DC=one,DC=upenn,DC=edu"),
        new MultiKey("test:testGroup", "gidNumber", "" + testGroup.getIdIndex()),
        new MultiKey("test:testGroup", "objectClass", "group"),
        new MultiKey("test:testGroup", "member", "dn_test.subject.0"),
        new MultiKey("test:testGroup", "member", "dn_test.subject.1")));
    
    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");

    GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
    assertEquals(testGroup.getId(), gcGrouperSyncGroup.getGroupId());
    assertEquals(testGroup.getName(), gcGrouperSyncGroup.getGroupName());
    assertEquals(testGroup.getIdIndex(), gcGrouperSyncGroup.getGroupIdIndex());
    assertEquals("T", gcGrouperSyncGroup.getProvisionableDb());
    assertEquals("T", gcGrouperSyncGroup.getInTargetDb());
    assertEquals("T", gcGrouperSyncGroup.getInTargetInsertOrExistsDb());
    assertTrue(started < gcGrouperSyncGroup.getInTargetStart().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncGroup.getInTargetStart().getTime());
    assertNull(gcGrouperSyncGroup.getInTargetEnd());
    assertTrue(started < gcGrouperSyncGroup.getProvisionableStart().getTime());
    assertEquals("cn=test:testGroup,OU=Grouper,OU=365Groups,DC=one,DC=upenn,DC=edu", gcGrouperSyncGroup.getGroupAttributeValueCache2());
    
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = null;
    
    //clear out changelog
    // run the provisioner, it will init
    hib3GrouperLoaderLog = incrementalProvision();
    
    assertLdapGroupNamesInTable(GrouperUtil.toSet("test:testGroup"));

    assertLdapAttributesInTable(GrouperUtil.toSet(
        new MultiKey("test:testGroup", "cn", "test:testGroup"),
        new MultiKey("test:testGroup", "dn", "cn=test:testGroup,OU=Grouper,OU=365Groups,DC=one,DC=upenn,DC=edu"),
        new MultiKey("test:testGroup", "gidNumber", "" + testGroup.getIdIndex()),
        new MultiKey("test:testGroup", "objectClass", "group"),
        new MultiKey("test:testGroup", "member", "dn_test.subject.0"),
        new MultiKey("test:testGroup", "member", "dn_test.subject.1")));
    

//    ProvisioningConsumer provisioningConsumer = (ProvisioningConsumer)this.esbConsumer.getEsbPublisherBase();
//
//    grouperProvisioner = provisioningConsumer.getGrouperProvisioner();
    
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    GrouperUtil.sleep(500);
    
    assertEquals(0, GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("messageCountForProvisioner"), 0));
    
    assertFalse((Boolean)grouperProvisioner.getDebugMap().get("hasIncrementalDataToProcess"));
    
    // add member
    testGroup.addMember(SubjectTestHelper.SUBJ8, false);

    // run the provisioner
    hib3GrouperLoaderLog = incrementalProvision();

//    provisioningConsumer = (ProvisioningConsumer)this.esbConsumer.getEsbPublisherBase();
//
//    grouperProvisioner = provisioningConsumer.getGrouperProvisioner();
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    GrouperUtil.sleep(500);
    
    assertEquals(0, GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("missingGroupsForCreate"), 0));

    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());

    assertLdapGroupNamesInTable(GrouperUtil.toSet("test:testGroup"));

    assertLdapAttributesInTable(GrouperUtil.toSet(
        new MultiKey("test:testGroup", "cn", "test:testGroup"),
        new MultiKey("test:testGroup", "dn", "cn=test:testGroup,OU=Grouper,OU=365Groups,DC=one,DC=upenn,DC=edu"),
        new MultiKey("test:testGroup", "gidNumber", "" + testGroup.getIdIndex()),
        new MultiKey("test:testGroup", "objectClass", "group"),
        new MultiKey("test:testGroup", "member", "dn_test.subject.0"),
        new MultiKey("test:testGroup", "member", "dn_test.subject.1"),
        new MultiKey("test:testGroup", "member", "dn_test.subject.8"))        
        );

    // this includes fields and attributes etc
    assertEquals(1, GrouperUtil.intValue(hib3GrouperLoaderLog.getInsertCount(), -1));

    // remove member
    testGroup.deleteMember(SubjectTestHelper.SUBJ1, false);

    // run the provisioner
    hib3GrouperLoaderLog = incrementalProvision();

//    provisioningConsumer = (ProvisioningConsumer)this.esbConsumer.getEsbPublisherBase();
//
//    grouperProvisioner = provisioningConsumer.getGrouperProvisioner();
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    GrouperUtil.sleep(500);

    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());

    assertLdapGroupNamesInTable(GrouperUtil.toSet("test:testGroup"));

    assertLdapAttributesInTable(GrouperUtil.toSet(
        new MultiKey("test:testGroup", "cn", "test:testGroup"),
        new MultiKey("test:testGroup", "dn", "cn=test:testGroup,OU=Grouper,OU=365Groups,DC=one,DC=upenn,DC=edu"),
        new MultiKey("test:testGroup", "gidNumber", "" + testGroup.getIdIndex()),
        new MultiKey("test:testGroup", "objectClass", "group"),
        new MultiKey("test:testGroup", "member", "dn_test.subject.0"),
        new MultiKey("test:testGroup", "member", "dn_test.subject.8"))        
        );

    // this includes fields and attributes etc
    assertEquals(1, GrouperUtil.intValue(hib3GrouperLoaderLog.getDeleteCount(), -1));
  }

  private void assertLdapAttributesInTable(Set<MultiKey> set) {
    String sql = "select group_uuid, attribute_name, attribute_value from testgrouper_pro_ldap_group_attr";
    
    List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> attributesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      attributesInTable.add(new MultiKey(row));
    }
    
    String errorMessage = "Expected: " + GrouperUtil.setToString(set) + "      ,     Actual: " + GrouperUtil.setToString(attributesInTable);

    assertEquals(errorMessage,set.size(), attributesInTable.size());
    for (MultiKey name: set) {
      if (!attributesInTable.contains(name)) {
        assertTrue(errorMessage, false);
      }
    }

  }
  
  private void assertLdapGroupNamesInTable(Set<String> set) {
    String sql = "select uuid from testgrouper_prov_ldap_group";

    List<String> dataInTable = new GcDbAccess().sql(sql).selectList(String.class);
    
    Set<String> groupNamesInTable = new HashSet<String>();
    
    for (String row: dataInTable) {
      groupNamesInTable.add(row);
    }
    
    String errorMessage = "Expected: " + GrouperUtil.setToString(set) + "      ,     Actual: " + GrouperUtil.setToString(groupNamesInTable);
    assertEquals(errorMessage,set.size(), groupNamesInTable.size());
    for (String name: set) {
      if (!groupNamesInTable.contains(name)) {
        assertTrue(errorMessage, false);
      }
    }
    
  }

  private void setupFailsafeJob() {

    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignEntityDeleteType("deleteEntitiesIfNotExistInGrouper")
        .assignGroupDeleteType("deleteGroupsIfNotExistInGrouper")
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignEntityAttributesTable(true)
        .assignGroupAttributesTable(true)
        .assignGroupTableName("testgrouper_prov_group")
        .assignGroupTableIdColumn("uuid")
        .assignEntityTableName("testgrouper_prov_entity")
        .assignEntityTableIdColumn("uuid")
        .assignMembershipTableName("testgrouper_prov_mship2")
        .assignMembershipTableIdColumn("uuid")
        .assignMembershipGroupForeignKeyColumn("group_uuid")
        .assignMembershipEntityForeignKeyColumn("entity_uuid")
        .assignHasTargetEntityLink(true)
        .assignHasTargetGroupLink(true)
        .assignEntityAttributeCount(5)
        .assignGroupAttributeCount(4)
        .assignMembershipAttributeCount(3)
        .assignFailsafeDefaults(true)
        );
    
    // this closes the grouper session
    GrouperLoader.scheduleJobs();     
    this.grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();

    // mark some folders to provision
    for (int i=0;i<10;i++) {
      failsafeGroups.add(new GroupSave(this.grouperSession).assignName("test:testGroup" + i).assignDescription("testDescription" + i).save());
      
      failsafeGroups.get(i).addMember(SubjectTestHelper.SUBJ0, false);
      failsafeGroups.get(i).addMember(SubjectTestHelper.SUBJ1, false);
      failsafeGroups.get(i).addMember(SubjectTestHelper.SUBJ2, false);
      failsafeGroups.get(i).addMember(SubjectTestHelper.SUBJ3, false);
      failsafeGroups.get(i).addMember(SubjectTestHelper.SUBJ4, false);
      failsafeGroups.get(i).addMember(SubjectTestHelper.SUBJ5, false);
      failsafeGroups.get(i).addMember(SubjectTestHelper.SUBJ6, false);
      failsafeGroups.get(i).addMember(SubjectTestHelper.SUBJ7, false);
      failsafeGroups.get(i).addMember(SubjectTestHelper.SUBJ8, false);
      failsafeGroups.get(i).addMember(SubjectTestHelper.SUBJ9, false);

    }
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");
  
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

  }
  
  private List<Group> failsafeGroups = new ArrayList<Group>();
  
  public void testSimpleGroupMembershipProvisioningFullWithAttributesTableFailsafe() {
    
    setupFailsafeJob();
    
    //AttributeAssign attributeAssign = stem.getAttributeDelegate().addAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker()).getAttributeAssign();
    //attributeAssign.getAttributeValueDelegate().assignValueString(GrouperProvisioningAttributeNames.retrieveAttributeDefNameDoProvision())
    
    //lets sync these over
    String jobName = "OTHER_JOB_provisioner_full_sqlProvTest";
    
    fullProvision();
    
    assertFalse(GrouperFailsafe.isFailsafeIssue(jobName));
    
    List<Object[]> groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(10, groups.size());
    
    List<Object[]> entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity order by name").selectList(Object[].class);
    assertEquals(10, entities.size());
    
    List<Object[]> memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(100, memberships.size());
    
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.failsafeMinOverallNumberOfMembers").value("85").store();
    
    for (int i=0;i<5;i++) {
      failsafeGroups.get(i).delete();
    }
    try {
      GrouperLoader.runOnceByJobName(this.grouperSession, jobName);
      fail();
    } catch(Exception e) {
    }
    
    assertTrue(GrouperFailsafe.isFailsafeIssue(jobName));

    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("ERROR_FAILSAFE", hib3GrouperLoaderLog.getStatus());
    
    groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(10, groups.size());
    
    entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity order by name").selectList(Object[].class);
    assertEquals(10, entities.size());
    
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(100, memberships.size());
    
    GrouperUtil.sleep(1000);
    
    assertFalse(GrouperFailsafe.isApproved(jobName));
    GrouperFailsafe.assignApproveNextRun(jobName);
    assertTrue(GrouperFailsafe.isApproved(jobName));

    GrouperLoader.runOnceByJobName(this.grouperSession, jobName);

    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());
    assertFalse(GrouperFailsafe.isFailsafeIssue(jobName));

    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    
    assertEquals(50, memberships.size());
    
    groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(5, groups.size());
    
    entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity order by name").selectList(Object[].class);
    assertEquals(10, entities.size());
    
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(50, memberships.size());

  }

  /**
   * GRP-7437: entity failsafes.  10 entities in the target; removing 5 subjects from every group
   * would delete 50% of them, over failsafeMaxOverallPercentEntitiesRemove=30, so the run trips and
   * nothing is deleted until it is approved.  Then failsafeMinOverallNumberOfEntities=4 trips a run
   * that would leave 3.
   */
  public void testFullFailsafeEntities() {

    setupFailsafeJob();

    String jobName = "OTHER_JOB_provisioner_full_sqlProvTest";

    fullProvision();
    assertFalse(GrouperFailsafe.isFailsafeIssue(jobName));
    assertEquals(new Integer(10), new GcDbAccess().sql("select count(1) from testgrouper_prov_entity").select(int.class));

    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.failsafeMaxOverallPercentEntitiesRemove").value("30").store();

    // subjects 0-4 leave every group, so their entities would be deleted (the group and membership
    // failsafes are -1 in this setup, so only the entity failsafe can trip)
    for (Group group : failsafeGroups) {
      for (Subject subject : new Subject[] {SubjectTestHelper.SUBJ0, SubjectTestHelper.SUBJ1, SubjectTestHelper.SUBJ2,
          SubjectTestHelper.SUBJ3, SubjectTestHelper.SUBJ4}) {
        group.deleteMember(subject, false);
      }
    }
    boolean tripped = false;
    try {
      GrouperLoader.runOnceByJobName(this.grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
      GrouperLoader.runOnceByJobName(this.grouperSession, jobName);
    } catch(Exception e) {
      tripped = true;
    }
    assertTrue("should trip, entities now: " + new GcDbAccess().sql("select count(1) from testgrouper_prov_entity").select(int.class)
        + ", debugMap: " + GrouperProvisioner.retrieveInternalLastProvisioner().getDebugMap(), tripped);

    assertTrue(GrouperFailsafe.isFailsafeIssue(jobName));
    assertEquals("ERROR_FAILSAFE", Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName).getStatus());
    assertEquals("nothing deleted", new Integer(10), new GcDbAccess().sql("select count(1) from testgrouper_prov_entity").select(int.class));
    assertEquals("nothing deleted", new Integer(100), new GcDbAccess().sql("select count(1) from testgrouper_prov_mship2").select(int.class));

    GrouperUtil.sleep(1000);
    GrouperFailsafe.assignApproveNextRun(jobName);
    GrouperLoader.runOnceByJobName(this.grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(this.grouperSession, jobName);

    assertEquals("SUCCESS", Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName).getStatus());
    assertFalse(GrouperFailsafe.isFailsafeIssue(jobName));
    assertEquals(new Integer(5), new GcDbAccess().sql("select count(1) from testgrouper_prov_entity").select(int.class));

    // min count: 5 entities, removing 2 more would leave 3, under 4
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.failsafeMaxOverallPercentEntitiesRemove").value("-1").store();
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.failsafeMinOverallNumberOfEntities").value("4").store();
    for (Group group : failsafeGroups) {
      group.deleteMember(SubjectTestHelper.SUBJ5, false);
      group.deleteMember(SubjectTestHelper.SUBJ6, false);
    }
    try {
      GrouperLoader.runOnceByJobName(this.grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
      GrouperLoader.runOnceByJobName(this.grouperSession, jobName);
      fail();
    } catch(Exception e) {
    }
    assertTrue(GrouperFailsafe.isFailsafeIssue(jobName));
    assertEquals("nothing deleted", new Integer(5), new GcDbAccess().sql("select count(1) from testgrouper_prov_entity").select(int.class));
  }

  public void testSimpleGroupMembershipProvisioningFullWithAttributesTableRequiredMembers() {
    
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignGroupDeleteType("deleteGroupsIfNotExistInGrouper")
        .assignGroupTableName("testgrouper_prov_group")
        .assignGroupTableIdColumn("uuid")
        .assignGroupAttributeCount(1)
        .addExtraConfig("group2advanced", "true")
        .addExtraConfig("groupsRequireMembers", "true")
        .assignOperateOnGrouperMemberships(false)
        .assignProvisioningType(null)
        );

    // this closes the grouper session
    GrouperLoader.scheduleJobs();     
    this.grouperSession = GrouperSession.startRootSession();

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();

    // mark some folders to provision
    for (int i=0;i<10;i++) {
      failsafeGroups.add(new GroupSave(this.grouperSession).assignName("test:testGroup" + i).assignDescription("testDescription" + i).save());
      
      failsafeGroups.get(i).addMember(SubjectTestHelper.SUBJ0, false);

    }

    // group with no members
    failsafeGroups.add(new GroupSave(this.grouperSession).assignName("test:testGroup" + 10).assignDescription("testDescription" + 10).save());
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");
  
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
    
    //lets sync these over
    String jobName = "OTHER_JOB_provisioner_full_sqlProvTest";
    
    fullProvision();
    
    List<Object[]> groups = new GcDbAccess().sql("select uuid from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(10, groups.size());
    
    for (int i=0;i<5;i++) {
      failsafeGroups.get(i).deleteMember(SubjectTestHelper.SUBJ0, true);
    }
    GrouperLoader.runOnceByJobName(this.grouperSession, jobName);
    
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());
    
    groups = new GcDbAccess().sql("select uuid from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(5, groups.size());
    
  }

  public void testSimpleGroupMembershipProvisioningFullWithAttributesTableFailsafeMinGroupSize() {
    
    setupFailsafeJob();
    
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.failsafeMinGroupSize").value("8").store();
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.failsafeMaxPercentRemove").value("20").store();
    
    //lets sync these over
    String jobName = "OTHER_JOB_provisioner_full_sqlProvTest";
    
    fullProvision();
    
    assertFalse(GrouperFailsafe.isFailsafeIssue(jobName));
    
    List<Object[]> groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(10, groups.size());
    
    List<Object[]> entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity order by name").selectList(Object[].class);
    assertEquals(10, entities.size());
    
    List<Object[]> memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(100, memberships.size());

    failsafeGroups.get(0).deleteMember(SubjectTestHelper.SUBJ0, false);
    failsafeGroups.get(0).deleteMember(SubjectTestHelper.SUBJ1, false);
    failsafeGroups.get(0).deleteMember(SubjectTestHelper.SUBJ2, false);
    failsafeGroups.get(0).deleteMember(SubjectTestHelper.SUBJ3, false);
    failsafeGroups.get(0).deleteMember(SubjectTestHelper.SUBJ4, false);

    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");

    try {
      GrouperLoader.runOnceByJobName(this.grouperSession, jobName);
      fail();
    } catch(Exception e) {
    }
    
    assertTrue(GrouperFailsafe.isFailsafeIssue(jobName));
  
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("ERROR_FAILSAFE", hib3GrouperLoaderLog.getStatus());

    groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(10, groups.size());
    
    entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity order by name").selectList(Object[].class);
    assertEquals(10, entities.size());
    
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(100, memberships.size());
    
    GrouperUtil.sleep(1000);
    
    assertFalse(GrouperFailsafe.isApproved(jobName));
    GrouperFailsafe.removeFailure(jobName);

    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.failsafeMinGroupSize").value("15").store();

    GrouperLoader.runOnceByJobName(this.grouperSession, jobName);

    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());
    assertFalse(GrouperFailsafe.isFailsafeIssue(jobName));
  
    groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(10, groups.size());
    
    entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity order by name").selectList(Object[].class);
    assertEquals(10, entities.size());
    
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(95, memberships.size());
  
  }

  public void atestSimpleGroupMembershipProvisioningFullWithAttributesTableFailsafe2() {
    
    setupFailsafeJob();
    
    //AttributeAssign attributeAssign = stem.getAttributeDelegate().addAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker()).getAttributeAssign();
    //attributeAssign.getAttributeValueDelegate().assignValueString(GrouperProvisioningAttributeNames.retrieveAttributeDefNameDoProvision())
    
    //lets sync these over
    String jobName = "OTHER_JOB_provisioner_full_sqlProvTest";
    fullProvision();
    
    assertFalse(GrouperFailsafe.isFailsafeIssue(jobName));
    
    List<Object[]> groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(10, groups.size());
    
    List<Object[]> entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity order by name").selectList(Object[].class);
    assertEquals(10, entities.size());
    
    List<Object[]> memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(100, memberships.size());
    
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.failsafeMinOverallNumberOfMembers").value("85").store();
    
    for (int i=0;i<5;i++) {
      failsafeGroups.get(i).delete();
    }
    try {
      GrouperLoader.runOnceByJobName(this.grouperSession, jobName);
      fail();
    } catch(Exception e) {
    }
    
    assertTrue(GrouperFailsafe.isFailsafeIssue(jobName));
  
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("ERROR_FAILSAFE", hib3GrouperLoaderLog.getStatus());
    
    groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(10, groups.size());
    
    entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity order by name").selectList(Object[].class);
    assertEquals(10, entities.size());
    
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(100, memberships.size());
    
    GrouperUtil.sleep(1000);
    
    assertFalse(GrouperFailsafe.isApproved(jobName));
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.failsafeMinOverallNumberOfMembers").value("45").store();
  
    GrouperLoader.runOnceByJobName(this.grouperSession, jobName);
  
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());
    assertFalse(GrouperFailsafe.isFailsafeIssue(jobName));
  
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    
    assertEquals(50, memberships.size());
    
    groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(5, groups.size());
    
    entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity order by name").selectList(Object[].class);
    assertEquals(10, entities.size());
    
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(50, memberships.size());
  
  }

  public void testSimpleGroupMembershipProvisioningFullWithAttributesTableFailsafeMinManagedGroups() {
    
    setupFailsafeJob();
    
    //lets sync these over
    String jobName = "OTHER_JOB_provisioner_full_sqlProvTest";
    fullProvision();
    
    assertFalse(GrouperFailsafe.isFailsafeIssue(jobName));
    
    List<Object[]> groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(10, groups.size());
    
    List<Object[]> entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity order by name").selectList(Object[].class);
    assertEquals(10, entities.size());
    
    List<Object[]> memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(100, memberships.size());
    
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.failsafeMaxOverallPercentGroupsRemove").value("25").store();
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.failsafeMinManagedGroups").value("8").store();
    
    for (int i=0;i<5;i++) {
      failsafeGroups.get(i).delete();
    }
    try {
      GrouperLoader.runOnceByJobName(this.grouperSession, jobName);
      fail();
    } catch(Exception e) {
    }
    
    assertTrue(GrouperFailsafe.isFailsafeIssue(jobName));
  
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("ERROR_FAILSAFE", hib3GrouperLoaderLog.getStatus());
    
    groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(10, groups.size());
    
    entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity order by name").selectList(Object[].class);
    assertEquals(10, entities.size());
    
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(100, memberships.size());
    
    GrouperUtil.sleep(1000);
    
    assertFalse(GrouperFailsafe.isApproved(jobName));
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.failsafeMinManagedGroups").value("12").store();
  
    GrouperLoader.runOnceByJobName(this.grouperSession, jobName);
  
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());
    assertFalse(GrouperFailsafe.isFailsafeIssue(jobName));
  
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    
    assertEquals(50, memberships.size());
    
    groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(5, groups.size());
    
    entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity order by name").selectList(Object[].class);
    assertEquals(10, entities.size());
    
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(50, memberships.size());
  
  }

  /**
   * GRP-7501: failsafeMaxOverallPercentGroupsRemove applies without failsafeMinManagedGroups
   */
  public void testSimpleGroupMembershipProvisioningFullWithAttributesTableFailsafeMaxOverallPercentGroupsRemoveOnly() {
    
    setupFailsafeJob();
    
    String jobName = "OTHER_JOB_provisioner_full_sqlProvTest";
    fullProvision();
    
    assertFalse(GrouperFailsafe.isFailsafeIssue(jobName));
    
    List<Object[]> groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(10, groups.size());
    
    List<Object[]> memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(100, memberships.size());
    
    // failsafeMinManagedGroups stays -1 from the failsafe defaults
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.failsafeMaxOverallPercentGroupsRemove").value("25").store();
    
    for (int i=0;i<5;i++) {
      failsafeGroups.get(i).delete();
    }
    try {
      GrouperLoader.runOnceByJobName(this.grouperSession, jobName);
      fail();
    } catch(Exception e) {
    }
    
    assertTrue(GrouperFailsafe.isFailsafeIssue(jobName));
  
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("ERROR_FAILSAFE", hib3GrouperLoaderLog.getStatus());
    
    groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(10, groups.size());
    
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(100, memberships.size());
    
    GrouperUtil.sleep(1000);
    
    assertFalse(GrouperFailsafe.isApproved(jobName));
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.failsafeMaxOverallPercentGroupsRemove").value("60").store();
  
    GrouperLoader.runOnceByJobName(this.grouperSession, jobName);
  
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());
    assertFalse(GrouperFailsafe.isFailsafeIssue(jobName));
  
    groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(5, groups.size());
    
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(50, memberships.size());
  
  }

  /**
   * GRP-7501: when the incremental converts to a full sync (scoreConvertToFullSyncThreshold) the provisioner
   * failsafes still apply, and the trip is recorded on the incremental job
   */
  public void testIncrementalConvertToFullSyncFailsafe() {
    
    setupFailsafeJob();
    
    String incrementalJobName = "CHANGE_LOG_consumer_provisioner_incremental_sqlProvTest";
    
    fullProvision();
    incrementalProvision();
    
    List<Object[]> groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(10, groups.size());
    
    List<Object[]> memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(100, memberships.size());
    
    assertFalse(GrouperFailsafe.isFailsafeIssue(incrementalJobName));
    
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.failsafeMaxOverallPercentMembershipsRemove").value("25").store();
    // any change converts the incremental to a full sync
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.scoreConvertToFullSyncThreshold").value("1").store();
    
    for (int i=0;i<5;i++) {
      failsafeGroups.get(i).delete();
    }
    
    incrementalProvision("sqlProvTest", true, true, true);
    
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertTrue(GrouperUtil.mapToString(grouperProvisioner.getDebugMap()), grouperProvisioner.retrieveGrouperProvisioningBehavior().getGrouperProvisioningType().isFullSync());
    
    assertTrue(GrouperFailsafe.isFailsafeIssue(incrementalJobName));
    
    groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(10, groups.size());
    
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(100, memberships.size());
  
  }

  /**
   * GRP-7524: a full sync does not start while another full sync for the provisioner is running, and does not
   * mark the other run's sync job row not running
   */
  public void testFullSyncFailsIfFullSyncAlreadyRunning() {
    
    setupFailsafeJob();
    
    String jobName = "OTHER_JOB_provisioner_full_sqlProvTest";
    fullProvision();
    
    String sqlFullSyncJobRow = " from grouper_sync_job where sync_type = ? and grouper_sync_id = "
        + "(select id from grouper_sync where provisioner_name = ?)";
    
    // pretend another full sync (e.g. an incremental converted to full) is running
    new GcDbAccess().sql("update grouper_sync_job set job_state = ?, heartbeat = ? where sync_type = ? and grouper_sync_id = "
        + "(select id from grouper_sync where provisioner_name = ?)")
      .addBindVar("running").addBindVar(new Timestamp(System.currentTimeMillis()))
      .addBindVar(GrouperProvisioningType.fullProvisionFull.name()).addBindVar("sqlProvTest").executeSql();
    
    try {
      GrouperLoader.runOnceByJobName(this.grouperSession, jobName);
      fail("expected full sync to not start");
    } catch (Exception e) {
      assertTrue(GrouperUtil.getFullStackTrace(e), GrouperUtil.getFullStackTrace(e).contains("A full sync is already running"));
    }
    
    assertEquals("the running full sync row is not changed", "running", new GcDbAccess().sql("select job_state" + sqlFullSyncJobRow)
        .addBindVar(GrouperProvisioningType.fullProvisionFull.name()).addBindVar("sqlProvTest").select(String.class));
    
    // once the other full sync is done, a full sync runs
    new GcDbAccess().sql("update grouper_sync_job set job_state = ? where sync_type = ? and grouper_sync_id = "
        + "(select id from grouper_sync where provisioner_name = ?)")
      .addBindVar("notRunning").addBindVar(GrouperProvisioningType.fullProvisionFull.name()).addBindVar("sqlProvTest").executeSql();
    
    GrouperLoader.runOnceByJobName(this.grouperSession, jobName);
    assertEquals("SUCCESS", Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName).getStatus());
  }

  public void testSimpleGroupMembershipProvisioningFullWithAttributesTableFailsafeOverallPercentRemoved() {
    
    setupFailsafeJob();
    
    //lets sync these over
    String jobName = "OTHER_JOB_provisioner_full_sqlProvTest";
    
    fullProvision();
    
    assertFalse(GrouperFailsafe.isFailsafeIssue(jobName));
    
    List<Object[]> groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(10, groups.size());
    
    List<Object[]> entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity order by name").selectList(Object[].class);
    assertEquals(10, entities.size());
    
    List<Object[]> memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(100, memberships.size());
    
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.failsafeMaxOverallPercentMembershipsRemove").value("25").store();
    
    for (int i=0;i<5;i++) {
      failsafeGroups.get(i).delete();
    }
    try {
      GrouperLoader.runOnceByJobName(this.grouperSession, jobName);
      fail();
    } catch(Exception e) {
    }
    
    assertTrue(GrouperFailsafe.isFailsafeIssue(jobName));
  
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("ERROR_FAILSAFE", hib3GrouperLoaderLog.getStatus());
    
    groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(10, groups.size());
    
    entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity order by name").selectList(Object[].class);
    assertEquals(10, entities.size());
    
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(100, memberships.size());
    
    GrouperUtil.sleep(1000);
    
    assertFalse(GrouperFailsafe.isApproved(jobName));
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.failsafeMaxOverallPercentMembershipsRemove").value("60").store();
  
    GrouperLoader.runOnceByJobName(this.grouperSession, jobName);
  
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());
    assertFalse(GrouperFailsafe.isFailsafeIssue(jobName));
  
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    
    assertEquals(50, memberships.size());
    
    groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group order by name").selectList(Object[].class);
    assertEquals(5, groups.size());
    
    entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity order by name").selectList(Object[].class);
    assertEquals(10, entities.size());
    
    memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    assertEquals(50, memberships.size());
  
  }

  /**
   * just do a simple full sync of groups and memberships
   */
  public void testSimpleGroupLdapPaMatchingIdMissingValidation() {
    
    long started = System.currentTimeMillis();
    
    configureLdapPaTestCase();

    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.scoreConvertToFullSyncThreshold").value("200").store();
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.targetGroupAttribute.2.translateExpressionType").value("translationScript").store();
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.targetGroupAttribute.2.translateExpression")
      .value("${grouperProvisioningGroup.name == 'test:testGroup' ? null : grouperProvisioningGroup.idIndex}").store();

    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.targetEntityAttribute.1.translateExpressionType").value("translationScript").store();
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.targetEntityAttribute.1.translateExpression")
    .value("${grouperProvisioningEntity.subjectId == 'test.subject.4' ? null : grouperProvisioningEntity.subjectId}").store();

    //lets sync these over
    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();

    incrementalProvision();

    
    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test:testGroup2").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
    testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ4, false);
    
    Member member0 = MemberFinder.findBySubject(this.grouperSession, SubjectTestHelper.SUBJ0, true);
    Member member1 = MemberFinder.findBySubject(this.grouperSession, SubjectTestHelper.SUBJ1, true);
    Member member2 = MemberFinder.findBySubject(this.grouperSession, SubjectTestHelper.SUBJ2, true);
    Member member3 = MemberFinder.findBySubject(this.grouperSession, SubjectTestHelper.SUBJ3, true);
    Member member4 = MemberFinder.findBySubject(this.grouperSession, SubjectTestHelper.SUBJ4, true);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");
  
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
    // add some entities
    for (int i=0;i<10;i++) {
      String uuid = GrouperUuid.getUuid();
      String dn = "dn_test.subject." + i;
      new GcDbAccess().sql("insert into testgrouper_prov_ldap_entity (entity_uuid) values (?)").addBindVar(uuid).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("dn").addBindVar(dn).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("employeeId").addBindVar("test.subject." + i).executeSql();
    }
    
    
    //AttributeAssign attributeAssign = stem.getAttributeDelegate().addAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker()).getAttributeAssign();
    //attributeAssign.getAttributeValueDelegate().assignValueString(GrouperProvisioningAttributeNames.retrieveAttributeDefNameDoProvision())
    
    //lets sync these over
    grouperProvisioningOutput = fullProvision("sqlProvTest", true);
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    
    // make sure some time has passed
    GrouperUtil.sleep(1000);
    
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog("OTHER_JOB_provisioner_full_sqlProvTest");
    assertEquals(GrouperLoaderStatus.ERROR.name(), hib3GrouperLoaderLog.getStatus());
    
    assertEquals(5, grouperProvisioningOutput.getRecordsWithErrors());
  
    String sql = "select uuid from testgrouper_prov_ldap_group";
    
    List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> groupNamesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      groupNamesInTable.add(new MultiKey(row));
    }
    
    assertEquals(1, groupNamesInTable.size());
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test:testGroup2"})));
  
    sql = "select group_uuid, attribute_name, attribute_value from testgrouper_pro_ldap_group_attr";
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> attributesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      attributesInTable.add(new MultiKey(row));
    }
    
    assertEquals(6, attributesInTable.size());
    
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup2", "cn", "test:testGroup2")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup2", "dn", "cn=test:testGroup2,OU=Grouper,OU=365Groups,DC=one,DC=upenn,DC=edu")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup2", "gidNumber", "" + testGroup2.getIdIndex())));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup2", "objectClass", "group")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup2", "member", "dn_test.subject.2")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup2", "member", "dn_test.subject.3")));
    //object changes
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectInserts().getProvisioningGroups()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectInserts().getProvisioningEntities()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectInserts().getProvisioningMemberships()));
    assertEquals(1, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningGroups()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningEntities()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningMemberships()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectDeletes().getProvisioningGroups()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectDeletes().getProvisioningEntities()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectDeletes().getProvisioningMemberships()));
    
    // field changes
    assertEquals(2, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningGroups().iterator().next().getInternal_objectChanges()));
    List<ProvisioningObjectChange> provisioningObjectChanges = new ArrayList<ProvisioningObjectChange>(
        grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningGroups().iterator().next().getInternal_objectChanges());
    assertEquals(ProvisioningObjectChangeAction.insert, provisioningObjectChanges.get(0).getProvisioningObjectChangeAction());
    assertEquals(ProvisioningObjectChangeAction.insert, provisioningObjectChanges.get(1).getProvisioningObjectChangeAction());
    assertEquals("member", provisioningObjectChanges.get(0).getAttributeName());
    assertEquals("member", provisioningObjectChanges.get(1).getAttributeName());
  
    //get the grouper_sync and check cols
    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");
    assertEquals(2, gcGrouperSync.getGroupCount().intValue());
    
    // 2 valid, 1 invalid, 2 in invalid group
    assertEquals(5, gcGrouperSync.getUserCount().intValue());
    assertEquals(5, gcGrouperSync.getRecordsCount().intValue());
    assertTrue(started <  gcGrouperSync.getLastFullSyncRun().getTime());
    assertTrue(new Timestamp(System.currentTimeMillis()) + " > " + new Timestamp(gcGrouperSync.getLastFullSyncRun().getTime()), System.currentTimeMillis() >  gcGrouperSync.getLastFullSyncRun().getTime());
    assertTrue(started < gcGrouperSync.getLastUpdated().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSync.getLastUpdated().getTime());
    
    GcGrouperSyncJob gcGrouperSyncJob = gcGrouperSync.getGcGrouperSyncJobDao().jobRetrieveBySyncType("fullProvisionFull");
    assertEquals(100, gcGrouperSyncJob.getPercentComplete().intValue());
    assertEquals(GcGrouperSyncJobState.notRunning, gcGrouperSyncJob.getJobState());
    assertTrue(started < gcGrouperSyncJob.getLastSyncTimestamp().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncJob.getLastSyncTimestamp().getTime());
    assertTrue(started < gcGrouperSyncJob.getLastTimeWorkWasDone().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncJob.getLastTimeWorkWasDone().getTime());
    assertTrue(started < gcGrouperSyncJob.getHeartbeat().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncJob.getHeartbeat().getTime());
    assertTrue(started < gcGrouperSyncJob.getLastUpdated().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncJob.getLastUpdated().getTime());
    assertNull(gcGrouperSyncJob.getErrorMessage());
    assertNull(gcGrouperSyncJob.getErrorTimestamp());
    
    {
      GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
      assertEquals(testGroup.getId(), gcGrouperSyncGroup.getGroupId());
      assertEquals(testGroup.getName(), gcGrouperSyncGroup.getGroupName());
      assertEquals(testGroup.getIdIndex(), gcGrouperSyncGroup.getGroupIdIndex());
      assertEquals("T", gcGrouperSyncGroup.getProvisionableDb());
      assertFalse("T".equals(gcGrouperSyncGroup.getInTargetDb()));
      assertFalse("T".equals(gcGrouperSyncGroup.getInTargetInsertOrExistsDb()));
      assertEquals(GcGrouperSyncErrorCode.MAT, gcGrouperSyncGroup.getErrorCode());
    }
    
    {
      GcGrouperSyncGroup gcGrouperSyncGroup2 = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup2.getId());
      assertEquals(testGroup2.getId(), gcGrouperSyncGroup2.getGroupId());
      assertEquals(testGroup2.getName(), gcGrouperSyncGroup2.getGroupName());
      assertEquals(testGroup2.getIdIndex(), gcGrouperSyncGroup2.getGroupIdIndex());
      assertEquals("T", gcGrouperSyncGroup2.getProvisionableDb());
      assertTrue("T".equals(gcGrouperSyncGroup2.getInTargetDb()));
      assertTrue("T".equals(gcGrouperSyncGroup2.getInTargetInsertOrExistsDb()));
      assertNull(gcGrouperSyncGroup2.getErrorCode());
    }
    
    {
      GcGrouperSyncMember gcGrouperSyncMember0 = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member0.getId());
      assertEquals(member0.getSubjectId(), gcGrouperSyncMember0.getSubjectId());
      assertEquals(member0.getSubjectSourceId(), gcGrouperSyncMember0.getSourceId());
      assertEquals("T", gcGrouperSyncMember0.getProvisionableDb());
      assertTrue("T".equals(gcGrouperSyncMember0.getInTargetDb()));
      assertTrue("F".equals(gcGrouperSyncMember0.getInTargetInsertOrExistsDb()));
      assertNull(gcGrouperSyncMember0.getErrorCode());
    }  
    
    {
      GcGrouperSyncMember gcGrouperSyncMember1 = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member1.getId());
      assertEquals(member1.getSubjectId(), gcGrouperSyncMember1.getSubjectId());
      assertEquals(member1.getSubjectSourceId(), gcGrouperSyncMember1.getSourceId());
      assertEquals("T", gcGrouperSyncMember1.getProvisionableDb());
      assertTrue("T".equals(gcGrouperSyncMember1.getInTargetDb()));
      assertTrue("F".equals(gcGrouperSyncMember1.getInTargetInsertOrExistsDb()));
      assertNull(gcGrouperSyncMember1.getErrorCode());
    }  
    
    {
      GcGrouperSyncMember gcGrouperSyncMember2 = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member2.getId());
      assertEquals(member2.getSubjectId(), gcGrouperSyncMember2.getSubjectId());
      assertEquals(member2.getSubjectSourceId(), gcGrouperSyncMember2.getSourceId());
      assertEquals("T", gcGrouperSyncMember2.getProvisionableDb());
      assertTrue("T".equals(gcGrouperSyncMember2.getInTargetDb()));
      assertTrue("F".equals(gcGrouperSyncMember2.getInTargetInsertOrExistsDb()));
      assertNull(gcGrouperSyncMember2.getErrorCode());
    }  
    
    {
      GcGrouperSyncMember gcGrouperSyncMember3 = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member3.getId());
      assertEquals(member3.getSubjectId(), gcGrouperSyncMember3.getSubjectId());
      assertEquals(member3.getSubjectSourceId(), gcGrouperSyncMember3.getSourceId());
      assertEquals("T", gcGrouperSyncMember3.getProvisionableDb());
      assertTrue("T".equals(gcGrouperSyncMember3.getInTargetDb()));
      assertTrue("F".equals(gcGrouperSyncMember3.getInTargetInsertOrExistsDb()));
      assertNull(gcGrouperSyncMember3.getErrorCode());
    }  
    
    {
      GcGrouperSyncMember gcGrouperSyncMember4 = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member4.getId());
      assertEquals(member4.getSubjectId(), gcGrouperSyncMember4.getSubjectId());
      assertEquals(member4.getSubjectSourceId(), gcGrouperSyncMember4.getSourceId());
      assertEquals("T", gcGrouperSyncMember4.getProvisionableDb());
      assertFalse("T".equals(gcGrouperSyncMember4.getInTargetDb()));
      assertFalse("F".equals(gcGrouperSyncMember4.getInTargetInsertOrExistsDb()));
      assertEquals(GcGrouperSyncErrorCode.MAT, gcGrouperSyncMember4.getErrorCode());
    }  
    
    {
      GcGrouperSyncMembership gcGrouperSyncMembership0 = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup.getId(), member0.getId());
      assertFalse("T".equals(gcGrouperSyncMembership0.getInTargetDb()));
      assertFalse("T".equals(gcGrouperSyncMembership0.getInTargetInsertOrExistsDb()));
      assertEquals(GcGrouperSyncErrorCode.MAT, gcGrouperSyncMembership0.getErrorCode());
    }  
    {
      GcGrouperSyncMembership gcGrouperSyncMembership1 = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup.getId(), member1.getId());
      assertFalse("T".equals(gcGrouperSyncMembership1.getInTargetDb()));
      assertFalse("T".equals(gcGrouperSyncMembership1.getInTargetInsertOrExistsDb()));
      assertEquals(GcGrouperSyncErrorCode.MAT, gcGrouperSyncMembership1.getErrorCode());
    }  
    
    {
      GcGrouperSyncMembership gcGrouperSyncMembership2 = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup2.getId(), member2.getId());
      assertTrue("T".equals(gcGrouperSyncMembership2.getInTargetDb()));
      assertTrue("T".equals(gcGrouperSyncMembership2.getInTargetInsertOrExistsDb()));
      assertNull(gcGrouperSyncMembership2.getErrorCode());
    }  
    
    {
      GcGrouperSyncMembership gcGrouperSyncMembership3 = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup2.getId(), member3.getId());
      assertTrue("T".equals(gcGrouperSyncMembership3.getInTargetDb()));
      assertTrue("T".equals(gcGrouperSyncMembership3.getInTargetInsertOrExistsDb()));
      assertNull(gcGrouperSyncMembership3.getErrorCode());
    }  
    
    {
      GcGrouperSyncMembership gcGrouperSyncMembership4 = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup2.getId(), member4.getId());
      assertFalse("T".equals(gcGrouperSyncMembership4.getInTargetDb()));
      assertFalse("T".equals(gcGrouperSyncMembership4.getInTargetInsertOrExistsDb()));
      assertEquals(GcGrouperSyncErrorCode.MAT, gcGrouperSyncMembership4.getErrorCode());
    }  

    // this should retry
    hib3GrouperLoaderLog = incrementalProvision(defaultConfigId(), true, true, true);
    assertEquals("ERROR", hib3GrouperLoaderLog.getStatus());
    
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertTrue(GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("addErrorsToQueue"), 0) > 0);
    assertTrue(GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("skippedEventsDueToFullSync"), 0) > 0);
    assertEquals(0, GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("messageCountForProvisioner"), 0));
    
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.errorHandlingShow").value("true").store();
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.errorHandlingMatchingValidationIsAnError").value("false").store();

    hib3GrouperLoaderLog = incrementalProvision(defaultConfigId(), true, true, true);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());

    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("addErrorsToQueue"), 0));
    
//    hib3GrouperLoaderLog = incrementalProvision();
//    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());
//    
//    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
//    assertEquals(0, GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("addErrorsToQueue"), 0));
//    assertEquals(0, GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("skippedEventsDueToFullSync"), 0));
//    assertEquals(0, GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("messageCountForProvisioner"), 0));
    
  
  }

  /**
   * GRP-7664: an entity whose matching id matches two target entities gets a MAT error in the full sync.  The
   * incremental retries the error and must keep it, not clear it and link one of the two target entities
   */
  public void testSimpleGroupLdapPaDuplicateTargetEntityMatchingError() {
    
    configureLdapPaTestCase();

    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.scoreConvertToFullSyncThreshold").value("200").store();

    fullProvision();
    incrementalProvision();

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
    Member member0 = MemberFinder.findBySubject(this.grouperSession, SubjectTestHelper.SUBJ0, true);
    Member member1 = MemberFinder.findBySubject(this.grouperSession, SubjectTestHelper.SUBJ1, true);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");
  
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
    // add some entities
    for (int i=0;i<10;i++) {
      String uuid = GrouperUuid.getUuid();
      String dn = "dn_test.subject." + i;
      new GcDbAccess().sql("insert into testgrouper_prov_ldap_entity (entity_uuid) values (?)").addBindVar(uuid).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("dn").addBindVar(dn).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("employeeId").addBindVar("test.subject." + i).executeSql();
    }
    
    // test.subject.0 is in the target twice
    {
      String uuid = GrouperUuid.getUuid();
      new GcDbAccess().sql("insert into testgrouper_prov_ldap_entity (entity_uuid) values (?)").addBindVar(uuid).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("dn").addBindVar("dn_test.subject.0_duplicate").executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("employeeId").addBindVar("test.subject.0").executeSql();
    }
    
    fullProvision("sqlProvTest", true);
    
    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");
    {
      GcGrouperSyncMember gcGrouperSyncMember0 = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member0.getId());
      assertEquals(GcGrouperSyncErrorCode.MAT, gcGrouperSyncMember0.getErrorCode());
      assertTrue(gcGrouperSyncMember0.getErrorMessage(), gcGrouperSyncMember0.getErrorMessage().contains("matches 2 target entities"));
      GcGrouperSyncMember gcGrouperSyncMember1 = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member1.getId());
      assertNull(gcGrouperSyncMember1.getErrorCode());
    }
    
    String memberSql = "select attribute_value from testgrouper_pro_ldap_group_attr where group_uuid = ? and attribute_name = 'member'";
    
    Set<String> membersInTarget = new HashSet<String>(new GcDbAccess().sql(memberSql).addBindVar("test:testGroup").selectList(String.class));
    assertEquals(GrouperUtil.toStringForLog(membersInTarget), 1, membersInTarget.size());
    assertTrue(membersInTarget.contains("dn_test.subject.1"));

    // this retries the error, which is still there
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = incrementalProvision(defaultConfigId(), true, true, true);
    assertEquals("ERROR", hib3GrouperLoaderLog.getStatus());
    
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertTrue(GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("addErrorsToQueue"), 0) > 0);
    assertTrue(GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("retrieveEntitiesAmbiguousSearchValue"), 0) > 0);

    gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");
    {
      GcGrouperSyncMember gcGrouperSyncMember0 = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member0.getId());
      assertEquals(GcGrouperSyncErrorCode.MAT, gcGrouperSyncMember0.getErrorCode());
    }

    // neither target entity for test.subject.0 was linked and added to the group
    membersInTarget = new HashSet<String>(new GcDbAccess().sql(memberSql).addBindVar("test:testGroup").selectList(String.class));
    assertEquals(GrouperUtil.toStringForLog(membersInTarget), 1, membersInTarget.size());
    assertTrue(membersInTarget.contains("dn_test.subject.1"));
    
    // both target entities are still there
    int duplicateCount = new GcDbAccess().sql("select count(1) from testgrouper_pro_dap_entity_attr where entity_attribute_name = 'employeeId' and entity_attribute_value = ?")
        .addBindVar("test.subject.0").select(int.class);
    assertEquals(2, duplicateCount);

    // GRP-7664: the MAT error must not be sticky.  Remove the duplicate target entity, the next incremental retries
    // the error, finds exactly one target entity, clears the error, links it, and adds it to the group
    String duplicateUuid = new GcDbAccess().sql("select entity_uuid from testgrouper_pro_dap_entity_attr where entity_attribute_name = 'dn' and entity_attribute_value = ?")
        .addBindVar("dn_test.subject.0_duplicate").select(String.class);
    assertNotNull(duplicateUuid);
    new GcDbAccess().sql("delete from testgrouper_pro_dap_entity_attr where entity_uuid = ?").addBindVar(duplicateUuid).executeSql();
    new GcDbAccess().sql("delete from testgrouper_prov_ldap_entity where entity_uuid = ?").addBindVar(duplicateUuid).executeSql();

    // allow errors so the asserts below say what went wrong instead of the job status
    incrementalProvision(defaultConfigId(), true, true, true);

    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    // the error was picked up and retried, and the search value is no longer ambiguous
    assertTrue(GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("addErrorsToQueue"), 0) > 0);
    assertEquals(0, GrouperUtil.intValue(grouperProvisioner.getDebugMap().get("retrieveEntitiesAmbiguousSearchValue"), 0));

    gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");
    {
      GcGrouperSyncMember gcGrouperSyncMember0 = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member0.getId());
      assertNull(gcGrouperSyncMember0.getErrorMessage(), gcGrouperSyncMember0.getErrorCode());
      assertNull(gcGrouperSyncMember0.getErrorMessage());
    }

    // test.subject.0 is now linked to the one remaining target entity and is in the group
    membersInTarget = new HashSet<String>(new GcDbAccess().sql(memberSql).addBindVar("test:testGroup").selectList(String.class));
    assertEquals(GrouperUtil.toStringForLog(membersInTarget), 2, membersInTarget.size());
    assertTrue(membersInTarget.contains("dn_test.subject.0"));
    assertTrue(membersInTarget.contains("dn_test.subject.1"));
  }

  /**
   * GRP-7664: a user is provisioned, then a duplicate of the user shows up in the target, and entities are looked up one at a time.
   * The user has a MAT error, but should not lose the membership which is already there
   */
  public void testSimpleGroupLdapPaDuplicateTargetEntityKeepsMembershipSelectAllEntitiesFalse() {
    duplicateTargetEntityKeepsMembershipHelper(false);
  }

  /**
   * GRP-7664: a user is provisioned, then a duplicate of the user shows up in the target, and all entities are retrieved at once.
   * The user has a MAT error, but should not lose the membership which is already there
   */
  public void testSimpleGroupLdapPaDuplicateTargetEntityKeepsMembershipSelectAllEntitiesTrue() {
    duplicateTargetEntityKeepsMembershipHelper(true);
  }

  /**
   * @param selectAllEntities
   */
  private void duplicateTargetEntityKeepsMembershipHelper(boolean selectAllEntities) {

    configureLdapPaTestCase();

    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.selectAllEntities").value(selectAllEntities ? "true" : "false").store();

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");
  
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
    // two users, and the third is a duplicate of test.subject.0 which is added after the first sync
    String[][] dnsAndEmployeeIds = new String[][] {{"dn_test.subject.0", "test.subject.0"}, {"dn_test.subject.1", "test.subject.1"},
      {"dn_test.subject.0_duplicate", "test.subject.0"}};

    String memberSql = "select attribute_value from testgrouper_pro_ldap_group_attr where group_uuid = ? and attribute_name = 'member'";
    
    for (int i=0;i<dnsAndEmployeeIds.length;i++) {
      
      if (i == 2) {
        fullProvision();
        Set<String> membersInTarget = new HashSet<String>(new GcDbAccess().sql(memberSql).addBindVar("test:testGroup").selectList(String.class));
        assertEquals(GrouperUtil.toSet("dn_test.subject.0", "dn_test.subject.1"), membersInTarget);
      }

      String uuid = GrouperUuid.getUuid();
      new GcDbAccess().sql("insert into testgrouper_prov_ldap_entity (entity_uuid) values (?)").addBindVar(uuid).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("dn").addBindVar(dnsAndEmployeeIds[i][0]).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("employeeId").addBindVar(dnsAndEmployeeIds[i][1]).executeSql();
    }
    
    Member member0 = MemberFinder.findBySubject(this.grouperSession, SubjectTestHelper.SUBJ0, true);

    // the second time is important, since the first time could mark the user as not in target, which clears the cached dn
    for (int i=0;i<2;i++) {
      fullProvision("sqlProvTest", true);
  
      // make sure this tests the lookup it is supposed to
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      assertNull("" + grouperProvisioner.getDebugMap().get("exception"), grouperProvisioner.getDebugMap().get("exception"));
      assertEquals(selectAllEntities, grouperProvisioner.retrieveGrouperProvisioningBehavior().isSelectEntitiesAll());
  
      GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");
      GcGrouperSyncMember gcGrouperSyncMember0 = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member0.getId());
      String debugInfo = "sync " + i + ": " + gcGrouperSyncMember0.getErrorCode() + ", " + gcGrouperSyncMember0.getErrorMessage() 
          + ", " + GrouperUtil.mapToString(grouperProvisioner.getDebugMap());
      assertEquals(debugInfo, GcGrouperSyncErrorCode.MAT, gcGrouperSyncMember0.getErrorCode());
  
      Set<String> membersInTarget = new HashSet<String>(new GcDbAccess().sql(memberSql).addBindVar("test:testGroup").selectList(String.class));
      assertEquals(debugInfo, GrouperUtil.toSet("dn_test.subject.0", "dn_test.subject.1"), membersInTarget);
    }

    // if the user is really removed from the group, the membership is removed even though there is still a match error
    testGroup.deleteMember(member0);
    fullProvision("sqlProvTest", true);

    Set<String> membersInTarget = new HashSet<String>(new GcDbAccess().sql(memberSql).addBindVar("test:testGroup").selectList(String.class));
    assertEquals(GrouperUtil.toSet("dn_test.subject.1"), membersInTarget);
  }

  /**
   * GRP-7727: a user is provisioned, then a duplicate of the user shows up in the target.  The provisioner deletes target entities
   * which do not exist in grouper.  The user has a MAT error since it matches both target entities.  Neither should be
   * deleted, since the user exists in grouper
   */
  public void testSimpleGroupLdapPaDuplicateTargetEntityNotDeletedExistingUser() {
    duplicateTargetEntityNotDeletedHelper(true);
  }

  /**
   * GRP-7727: same as above, but the target has both entities before the user is ever provisioned
   */
  public void testSimpleGroupLdapPaDuplicateTargetEntityNotDeletedNewUser() {
    duplicateTargetEntityNotDeletedHelper(false);
  }

  /**
   * @param provisionBeforeDuplicate true to link the user to its target entity before the duplicate is added
   */
  private void duplicateTargetEntityNotDeletedHelper(boolean provisionBeforeDuplicate) {

    configureLdapPaTestCase();

    // delete target entities which are not in grouper, this needs to know about all target entities
    for (String[] suffixAndValue : new String[][] {{"makeChangesToEntities", "true"}, {"customizeEntityCrud", "true"}, {"insertEntities", "false"}, {"updateEntities", "false"},
      {"deleteEntities", "true"}, {"deleteEntitiesIfNotExistInGrouper", "true"}, {"selectAllEntities", "true"}}) {
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest." + suffixAndValue[0]).value(suffixAndValue[1]).store();
    }

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");
  
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
    // two users, a duplicate of test.subject.0, and an entity which is not in grouper
    String[][] dnsAndEmployeeIds = new String[][] {{"dn_test.subject.0", "test.subject.0"}, {"dn_test.subject.1", "test.subject.1"},
      {"dn_test.subject.0_duplicate", "test.subject.0"}, {"dn_notInGrouper", "notInGrouper"}};

    String dnSql = "select entity_attribute_value from testgrouper_pro_dap_entity_attr where entity_attribute_name = 'dn'";

    for (int i=0;i<dnsAndEmployeeIds.length;i++) {
      
      if (i == 2 && provisionBeforeDuplicate) {
        fullProvision();
        // nothing to delete yet
        Set<String> dnsInTarget = new HashSet<String>(new GcDbAccess().sql(dnSql).selectList(String.class));
        assertEquals(GrouperUtil.toSet("dn_test.subject.0", "dn_test.subject.1"), dnsInTarget);
      }

      String uuid = GrouperUuid.getUuid();
      new GcDbAccess().sql("insert into testgrouper_prov_ldap_entity (entity_uuid) values (?)").addBindVar(uuid).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("dn").addBindVar(dnsAndEmployeeIds[i][0]).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("employeeId").addBindVar(dnsAndEmployeeIds[i][1]).executeSql();
    }

    // allow errors since the user has a MAT error, and so the asserts below say what went wrong instead of the job status
    fullProvision("sqlProvTest", true);

    // make sure this tests what it is supposed to
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertNull("" + grouperProvisioner.getDebugMap().get("exception"), grouperProvisioner.getDebugMap().get("exception"));
    assertTrue(grouperProvisioner.retrieveGrouperProvisioningBehavior().isSelectEntitiesAll());
    assertTrue(grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteEntitiesIfNotExistInGrouper());

    Member member0 = MemberFinder.findBySubject(this.grouperSession, SubjectTestHelper.SUBJ0, true);
    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");
    GcGrouperSyncMember gcGrouperSyncMember0 = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member0.getId());
    String debugInfo = gcGrouperSyncMember0.getErrorCode() + ", " + gcGrouperSyncMember0.getErrorMessage() 
        + ", " + GrouperUtil.mapToString(grouperProvisioner.getDebugMap());
    assertEquals(debugInfo, GcGrouperSyncErrorCode.MAT, gcGrouperSyncMember0.getErrorCode());

    Set<String> dnsInTarget = new HashSet<String>(new GcDbAccess().sql(dnSql).selectList(String.class));

    // the entity which is not in grouper is deleted, so deletes do work in this test
    assertFalse("Setup problem, deletes did not run: " + dnsInTarget + ", " + debugInfo, dnsInTarget.contains("dn_notInGrouper"));

    // the user is in grouper, so neither of its target entities is deleted
    assertEquals("Target entities of a user in grouper were deleted: " + debugInfo, 
        GrouperUtil.toSet("dn_test.subject.0", "dn_test.subject.1", "dn_test.subject.0_duplicate"), dnsInTarget);
    int entityCount = new GcDbAccess().sql("select count(1) from testgrouper_prov_ldap_entity").select(int.class);
    assertEquals(debugInfo, 3, entityCount);
  }

  /**
   * GRP-7727: two users in grouper match the same target entity, so both have a MAT error and neither is linked.  The provisioner
   * deletes target entities which do not exist in grouper.  The target entity should not be deleted, since the users exist in grouper
   */
  public void testSimpleGroupLdapPaTargetEntityMatchesTwoUsersNotDeleted() {

    configureLdapPaTestCase();

    for (String[] suffixAndValue : new String[][] {{"makeChangesToEntities", "true"}, {"customizeEntityCrud", "true"}, {"insertEntities", "false"}, {"updateEntities", "false"},
      {"deleteEntities", "true"}, {"deleteEntitiesIfNotExistInGrouper", "true"}, {"selectAllEntities", "true"},
      // test.subject.2 has the employeeId of test.subject.1
      {"targetEntityAttribute.1.translateExpressionType", "translationScript"},
      {"targetEntityAttribute.1.translateExpression", 
        "${grouperProvisioningEntity.getSubjectId() == 'test.subject.2' ? 'test.subject.1' : grouperProvisioningEntity.getSubjectId()}"}}) {
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest." + suffixAndValue[0]).value(suffixAndValue[1]).store();
    }

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    testGroup.addMember(SubjectTestHelper.SUBJ2, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");
  
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
    String[][] dnsAndEmployeeIds = new String[][] {{"dn_test.subject.0", "test.subject.0"}, {"dn_test.subject.1", "test.subject.1"}, {"dn_notInGrouper", "notInGrouper"}};
    for (String[] dnAndEmployeeId : dnsAndEmployeeIds) {
      String uuid = GrouperUuid.getUuid();
      new GcDbAccess().sql("insert into testgrouper_prov_ldap_entity (entity_uuid) values (?)").addBindVar(uuid).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("dn").addBindVar(dnAndEmployeeId[0]).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("employeeId").addBindVar(dnAndEmployeeId[1]).executeSql();
    }

    // allow errors since the users have MAT errors
    fullProvision("sqlProvTest", true);

    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertNull("" + grouperProvisioner.getDebugMap().get("exception"), grouperProvisioner.getDebugMap().get("exception"));
    String debugInfo = GrouperUtil.mapToString(grouperProvisioner.getDebugMap());

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");
    for (Subject subject : new Subject[] {SubjectTestHelper.SUBJ1, SubjectTestHelper.SUBJ2}) {
      Member member = MemberFinder.findBySubject(this.grouperSession, subject, true);
      GcGrouperSyncMember gcGrouperSyncMember = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(member.getId());
      assertEquals(subject.getId() + ", " + debugInfo, GcGrouperSyncErrorCode.MAT, gcGrouperSyncMember.getErrorCode());
    }

    // only the entity which is not in grouper is deleted
    Set<String> dnsInTarget = new HashSet<String>(new GcDbAccess().sql(
        "select entity_attribute_value from testgrouper_pro_dap_entity_attr where entity_attribute_name = 'dn'").selectList(String.class));
    assertEquals(debugInfo, GrouperUtil.toSet("dn_test.subject.0", "dn_test.subject.1"), dnsInTarget);
  }

  /**
   * GRP-7727: a group is provisioned, then a duplicate of the group shows up in the target.  The provisioner deletes target groups
   * which do not exist in grouper.  The group has a MAT error since it matches both target groups.  Neither should be deleted or
   * lose its members, since the group exists in grouper
   */
  public void testSimpleGroupLdapPaDuplicateTargetGroupNotDeleted() {

    configureLdapPaTestCase();

    // delete target groups which are not in grouper, only one delete type is allowed
    for (String[] suffixAndValue : new String[][] {{"deleteGroups", "true"}, {"deleteGroupsIfGrouperDeleted", "false"}, 
      {"deleteGroupsIfNotExistInGrouper", "true"}, {"selectAllGroups", "true"}}) {
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest." + suffixAndValue[0]).value(suffixAndValue[1]).store();
    }

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");
  
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
    for (int i=0;i<2;i++) {
      String uuid = GrouperUuid.getUuid();
      new GcDbAccess().sql("insert into testgrouper_prov_ldap_entity (entity_uuid) values (?)").addBindVar(uuid).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("dn").addBindVar("dn_test.subject." + i).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("employeeId").addBindVar("test.subject." + i).executeSql();
    }
    
    fullProvision();

    String groupSql = "select uuid from testgrouper_prov_ldap_group";
    assertEquals(GrouperUtil.toList("test:testGroup"), new GcDbAccess().sql(groupSql).selectList(String.class));

    // copy the target group to a duplicate with the same matching id, and to a group which is not in grouper with another matching id
    for (String uuid : new String[] {"duplicateGroup", "notInGrouper"}) {
      new GcDbAccess().sql("insert into testgrouper_prov_ldap_group (uuid) values (?)").addBindVar(uuid).executeSql();
      List<Object[]> attributeNamesAndValues = new GcDbAccess().sql("select attribute_name, attribute_value from testgrouper_pro_ldap_group_attr where group_uuid = ?")
          .addBindVar("test:testGroup").selectList(Object[].class);
      assertTrue(attributeNamesAndValues.size() > 0);
      for (Object[] attributeNameAndValue : attributeNamesAndValues) {
        Object value = attributeNameAndValue[1];
        if ("notInGrouper".equals(uuid) && "gidNumber".equals(attributeNameAndValue[0])) {
          value = "99999999";
        }
        new GcDbAccess().sql("insert into testgrouper_pro_ldap_group_attr (group_uuid, attribute_name, attribute_value) values (?,?,?)")
          .addBindVar(uuid).addBindVar(attributeNameAndValue[0]).addBindVar(value).executeSql();
      }
    }

    // allow errors since the group has a MAT error
    fullProvision("sqlProvTest", true);

    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertNull("" + grouperProvisioner.getDebugMap().get("exception"), grouperProvisioner.getDebugMap().get("exception"));
    assertTrue(grouperProvisioner.retrieveGrouperProvisioningBehavior().isDeleteGroupsIfNotExistInGrouper());
    
    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");
    GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
    String debugInfo = gcGrouperSyncGroup.getErrorCode() + ", " + gcGrouperSyncGroup.getErrorMessage() 
        + ", " + GrouperUtil.mapToString(grouperProvisioner.getDebugMap());
    assertEquals(debugInfo, GcGrouperSyncErrorCode.MAT, gcGrouperSyncGroup.getErrorCode());

    // only the group which is not in grouper is deleted
    Set<String> groupsInTarget = new HashSet<String>(new GcDbAccess().sql(groupSql).selectList(String.class));
    assertFalse("Setup problem, deletes did not run: " + groupsInTarget + ", " + debugInfo, groupsInTarget.contains("notInGrouper"));
    assertEquals("Target groups of a group in grouper were deleted: " + debugInfo, GrouperUtil.toSet("test:testGroup", "duplicateGroup"), groupsInTarget);

    // the members are still there
    for (String uuid : groupsInTarget) {
      Set<String> membersInTarget = new HashSet<String>(new GcDbAccess().sql(
          "select attribute_value from testgrouper_pro_ldap_group_attr where group_uuid = ? and attribute_name = 'member'").addBindVar(uuid).selectList(String.class));
      assertEquals(uuid + ", " + debugInfo, GrouperUtil.toSet("dn_test.subject.0", "dn_test.subject.1"), membersInTarget);
    }
  }

  /**
   * GRP-7664: a group is deleted and another is created with the same name before the next full sync.  When groups are
   * looked up one at a time, both have the same search value.  The new group should be linked and provisioned, not get
   * a MAT error
   */
  public void testSimpleGroupLdapPaRecreateGroupSelectAllGroupsFalse() {
    recreateGroupHelper(false);
  }

  /**
   * GRP-7718: a group is deleted and another is created with the same name before the next full sync, and all groups are retrieved
   * at once.  The deleted group is looked up again by name and finds the target group of the new group.  The target group
   * should not be deleted
   */
  public void testSimpleGroupLdapPaRecreateGroupSelectAllGroupsTrue() {
    recreateGroupHelper(true);
  }

  /**
   * @param selectAllGroups
   */
  private void recreateGroupHelper(boolean selectAllGroups) {

    configureLdapPaTestCase();

    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.selectAllGroups").value(selectAllGroups ? "true" : "false").store();
    // match on the name (cn), not the id index (gidNumber), since the new group has a different id index
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.groupMatchingAttribute0name").value("cn").store();

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");
  
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
    // add some entities
    for (int i=0;i<3;i++) {
      String uuid = GrouperUuid.getUuid();
      new GcDbAccess().sql("insert into testgrouper_prov_ldap_entity (entity_uuid) values (?)").addBindVar(uuid).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("dn").addBindVar("dn_test.subject." + i).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("employeeId").addBindVar("test.subject." + i).executeSql();
    }
    
    fullProvision();

    String memberSql = "select attribute_value from testgrouper_pro_ldap_group_attr where group_uuid = ? and attribute_name = 'member'";
    
    Set<String> membersInTarget = new HashSet<String>(new GcDbAccess().sql(memberSql).addBindVar("test:testGroup").selectList(String.class));
    assertEquals(GrouperUtil.toSet("dn_test.subject.0", "dn_test.subject.1"), membersInTarget);

    // same name, different group, and test.subject.2 instead of test.subject.1
    String oldGroupId = testGroup.getId();
    testGroup.delete();
    Group newGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    newGroup.addMember(SubjectTestHelper.SUBJ0, false);
    newGroup.addMember(SubjectTestHelper.SUBJ2, false);
    assertFalse(oldGroupId.equals(newGroup.getId()));

    // allow errors so the asserts below say what went wrong instead of the job status
    fullProvision("sqlProvTest", true);

    // make sure this tests the lookup it is supposed to
    assertEquals(selectAllGroups, GrouperProvisioner.retrieveInternalLastProvisioner().retrieveGrouperProvisioningBehavior().isSelectGroupsAll());

    // the new group takes over the sync group of the deleted group
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertNull("" + grouperProvisioner.getDebugMap().get("exception"), grouperProvisioner.getDebugMap().get("exception"));
    ProvisioningGroupWrapper provisioningGroupWrapper = grouperProvisioner.retrieveGrouperProvisioningDataIndex()
        .getGroupUuidToProvisioningGroupWrapper().get(newGroup.getId());
    assertNotNull(provisioningGroupWrapper);
    String debugInfo = provisioningGroupWrapper.getErrorCode() + ", " + provisioningGroupWrapper.getGcGrouperSyncGroup().getErrorMessage() 
        + ", " + GrouperUtil.mapToString(grouperProvisioner.getDebugMap());
    assertNull(debugInfo, provisioningGroupWrapper.getErrorCode());
    assertNotNull(debugInfo, provisioningGroupWrapper.getTargetProvisioningGroup());

    List<String> syncGroupIds = new GcDbAccess().sql("select group_id from grouper_sync_group where group_name = ?").addBindVar("test:testGroup").selectList(String.class);
    assertEquals(debugInfo, GrouperUtil.toList(newGroup.getId()), syncGroupIds);

    // the target group is still there and has the members of the new group
    int groupCount = new GcDbAccess().sql("select count(1) from testgrouper_prov_ldap_group where uuid = ?").addBindVar("test:testGroup").select(int.class);
    assertEquals(debugInfo, 1, groupCount);
    membersInTarget = new HashSet<String>(new GcDbAccess().sql(memberSql).addBindVar("test:testGroup").selectList(String.class));
    assertEquals(debugInfo, GrouperUtil.toSet("dn_test.subject.0", "dn_test.subject.2"), membersInTarget);
  }

  /**
   * GRP-7664: a person leaves and another person takes over the same employeeId before the next full sync, and entities
   * are looked up one at a time.  The new person should be linked, not get a MAT error
   */
  public void testSimpleGroupLdapPaReuseEntityIdSelectAllEntitiesFalse() {
    reuseEntityIdHelper(false);
  }

  /**
   * GRP-7718: a person leaves and another person takes over the same employeeId before the next full sync, and all entities are
   * retrieved at once.  The person who left is looked up again and finds the target entity of the new person.  The target
   * entity should not be deleted
   */
  public void testSimpleGroupLdapPaReuseEntityIdSelectAllEntitiesTrue() {
    reuseEntityIdHelper(true);
  }

  /**
   * @param selectAllEntities
   */
  private void reuseEntityIdHelper(boolean selectAllEntities) {

    configureLdapPaTestCase();

    // delete entities when they are deleted in grouper
    for (String[] suffixAndValue : new String[][] {{"makeChangesToEntities", "true"}, {"customizeEntityCrud", "true"}, {"insertEntities", "false"}, {"updateEntities", "false"},
      {"deleteEntities", "true"}, {"deleteEntitiesIfGrouperDeleted", "true"}}) {
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest." + suffixAndValue[0]).value(suffixAndValue[1]).store();
    }

    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.selectAllEntities").value(selectAllEntities ? "true" : "false").store();
    // test.subject.2 has the employeeId of test.subject.1
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.targetEntityAttribute.1.translateExpressionType").value("translationScript").store();
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest.targetEntityAttribute.1.translateExpression")
      .value("${grouperProvisioningEntity.getSubjectId() == 'test.subject.2' ? 'test.subject.1' : grouperProvisioningEntity.getSubjectId()}").store();

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");
  
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
    // add some entities
    for (int i=0;i<2;i++) {
      String uuid = GrouperUuid.getUuid();
      new GcDbAccess().sql("insert into testgrouper_prov_ldap_entity (entity_uuid) values (?)").addBindVar(uuid).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("dn").addBindVar("dn_test.subject." + i).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("employeeId").addBindVar("test.subject." + i).executeSql();
    }
    
    fullProvision();

    String memberSql = "select attribute_value from testgrouper_pro_ldap_group_attr where group_uuid = ? and attribute_name = 'member'";
    
    Set<String> membersInTarget = new HashSet<String>(new GcDbAccess().sql(memberSql).addBindVar("test:testGroup").selectList(String.class));
    assertEquals(GrouperUtil.toSet("dn_test.subject.0", "dn_test.subject.1"), membersInTarget);

    testGroup.deleteMember(SubjectTestHelper.SUBJ1);
    testGroup.addMember(SubjectTestHelper.SUBJ2, false);

    // allow errors so the asserts below say what went wrong instead of the job status
    fullProvision("sqlProvTest", true);

    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertNull("" + grouperProvisioner.getDebugMap().get("exception"), grouperProvisioner.getDebugMap().get("exception"));
    assertEquals(selectAllEntities, grouperProvisioner.retrieveGrouperProvisioningBehavior().isSelectEntitiesAll());

    Member newMember = MemberFinder.findBySubject(this.grouperSession, SubjectTestHelper.SUBJ2, true);
    ProvisioningEntityWrapper provisioningEntityWrapper = grouperProvisioner.retrieveGrouperProvisioningDataIndex()
        .getMemberUuidToProvisioningEntityWrapper().get(newMember.getId());
    assertNotNull(provisioningEntityWrapper);
    String debugInfo = provisioningEntityWrapper.getErrorCode() + ", " + provisioningEntityWrapper.getGcGrouperSyncMember().getErrorMessage() 
        + ", " + GrouperUtil.mapToString(grouperProvisioner.getDebugMap());
    assertNull(debugInfo, provisioningEntityWrapper.getErrorCode());
    assertNotNull(debugInfo, provisioningEntityWrapper.getTargetProvisioningEntity());

    // the target entity is still there
    int entityCount = new GcDbAccess().sql("select count(1) from testgrouper_prov_ldap_entity").select(int.class);
    assertEquals(debugInfo, 2, entityCount);

    // same target entity, so still a member
    membersInTarget = new HashSet<String>(new GcDbAccess().sql(memberSql).addBindVar("test:testGroup").selectList(String.class));
    assertEquals(GrouperUtil.toSet("dn_test.subject.0", "dn_test.subject.1"), membersInTarget);
  }

  public void testSimpleMembershipGroupNameSubjectIdDeleteLogDaemon() {
    GrouperLoader.runOnceByJobName(grouperSession, "OTHER_JOB_deleteOldSyncLogs");
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog("OTHER_JOB_deleteOldSyncLogs");

    assertEquals(0, GrouperUtil.intValue(hib3GrouperLoaderLog.getDeleteCount(), 0));
    
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignMembershipTableName("testgrouper_prov_mship0")
  //        .assignMembershipTableIdColumn("group_name, subject_id")
  //        .assignMembershipGroupForeignKeyColumn("group_name")
  //        .assignMembershipEntityForeignKeyColumn("subject_id")
        .assignMembershipAttributeCount(2)
    );

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    Stem stem2 = new StemSave(this.grouperSession).assignName("test2").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test2:testGroup2").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
    testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");

    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);

    //AttributeAssign attributeAssign = stem.getAttributeDelegate().addAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker()).getAttributeAssign();
    //attributeAssign.getAttributeValueDelegate().assignValueString(GrouperProvisioningAttributeNames.retrieveAttributeDefNameDoProvision())
    
    //lets sync these over
    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    String sql = "select group_name, subject_id from testgrouper_prov_mship0";
    
    List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> membershipsInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      membershipsInTable.add(new MultiKey(row));
    }
    
    assertEquals(2, membershipsInTable.size());
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "test.subject.0")));
    assertTrue(membershipsInTable.contains(new MultiKey("test:testGroup", "test.subject.1")));

    // sleep so we can find most recent
    GrouperUtil.sleep(5000);
    GrouperLoader.runOnceByJobName(grouperSession, "OTHER_JOB_deleteOldSyncLogs");
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog("OTHER_JOB_deleteOldSyncLogs");

    assertEquals(0, GrouperUtil.intValue(hib3GrouperLoaderLog.getDeleteCount(), 0));

    int count = new GcDbAccess().sql("select count(1) from grouper_sync_log").select(int.class);
    assertTrue(count + "", count > 0);
    
    List<String> ids = new GcDbAccess().sql("select id from grouper_sync_log").selectList(String.class);
    String id = GrouperUtil.listPopOne(ids);
    
    new GcDbAccess().sql("update grouper_sync_log set last_updated = ? where id = ?").addBindVar(new Timestamp(System.currentTimeMillis() - (1000*60*60*24*8))).addBindVar(id).executeSql();
    
    // sleep so we can find most recent
    GrouperUtil.sleep(5000);
    GrouperLoader.runOnceByJobName(grouperSession, "OTHER_JOB_deleteOldSyncLogs");
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog("OTHER_JOB_deleteOldSyncLogs");

    assertEquals(1, GrouperUtil.intValue(hib3GrouperLoaderLog.getDeleteCount(), 0));
    // the daemon logs screen shows the job message
    assertTrue(hib3GrouperLoaderLog.getJobMessage(), StringUtils.contains(hib3GrouperLoaderLog.getJobMessage(), "idsToDeleteSize: 1"));
    assertEquals(count-1, new GcDbAccess().sql("select count(1) from grouper_sync_log").select(int.class).intValue());
    
  }

  public void testGroupEntityMembershipRenameEntityFullMatchOnOld() {
    
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignEntityDeleteType("deleteEntitiesIfNotExistInGrouper")
        .assignGroupDeleteType("deleteGroupsIfNotExistInGrouper")
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignEntityAttributesTable(true)
        .assignGroupAttributesTable(true)
        .assignGroupTableName("testgrouper_prov_group")
        .assignGroupTableIdColumn("uuid")
        .assignEntityTableName("testgrouper_prov_entity")
        .assignEntityTableIdColumn("uuid")
        .assignMembershipTableName("testgrouper_prov_mship2")
        .assignMembershipTableIdColumn("uuid")
        .assignMembershipGroupForeignKeyColumn("group_uuid")
        .assignMembershipEntityForeignKeyColumn("entity_uuid")
        .assignHasTargetEntityLink(true)
        .assignHasTargetGroupLink(true)
        .assignEntityAttributeCount(5)
        .assignGroupAttributeCount(4)
        .assignMembershipAttributeCount(3)
        .addExtraConfig("targetGroupAttribute.2.translateFromGrouperProvisioningGroupField", "displayName")
        .addExtraConfig("groupMatchingAttributeSameAsSearchAttribute", "false")
        .addExtraConfig("groupMatchingAttribute0name", "name")
        );
  
    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    Stem stem2 = new StemSave(this.grouperSession).assignName("test2").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").assignDescription("testDescription1").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test2:testGroup2").assignDescription("testDescription2").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
    testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");
  
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
    //AttributeAssign attributeAssign = stem.getAttributeDelegate().addAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker()).getAttributeAssign();
    //attributeAssign.getAttributeValueDelegate().assignValueString(GrouperProvisioningAttributeNames.retrieveAttributeDefNameDoProvision())
    
    //lets sync these over
    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    //get the grouper_sync and check cols
    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");
    
    Member testSubject0member = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ0, true);
    
    GcGrouperSyncMember gcGrouperSyncMember = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(testSubject0member.getId());
    assertEquals(SubjectTestHelper.SUBJ0.getName(), gcGrouperSyncMember.getEntityAttributeValueCache1());

    
    List<Object[]> groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group").selectList(Object[].class);
    assertEquals(1, groups.size());
    
    String testGroupUuidInTarget = groups.get(0)[0].toString();
    assertNotNull(testGroupUuidInTarget);
    
    assertEquals(testGroup.getIdIndex().longValue(), ((BigDecimal)groups.get(0)[1]).longValue());
    assertEquals(testGroup.getName(), groups.get(0)[2]);
    
    List<Object[]> groupAttributes = new GcDbAccess().sql("select attribute_name, attribute_value from testgrouper_pro_ldap_group_attr where group_uuid = '"+testGroupUuidInTarget+"'").selectList(Object[].class);
    assertEquals(1, groupAttributes.size());
    
    assertEquals("description", groupAttributes.get(0)[0]);
    assertEquals(testGroup.getDescription(), groupAttributes.get(0)[1]);
    
    List<Object[]> entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity").selectList(Object[].class);
    assertEquals(2, entities.size());
    
    String subject0EntityUUID = null;
    String subject1EntityUUID2 = null;
    
    Map<String, Object[]> entityNameToAllAttributes = new HashMap<String, Object[]>();
    for (Object[] entityAttributes: entities) {
      entityNameToAllAttributes.put(entityAttributes[1].toString(), entityAttributes);
      if (StringUtils.equals(entityAttributes[1].toString(), SubjectTestHelper.SUBJ0.getName())) {
        subject0EntityUUID = entityAttributes[0].toString();
      }
      if (StringUtils.equals(entityAttributes[1].toString(), SubjectTestHelper.SUBJ1.getName())) {
        subject1EntityUUID2 = entityAttributes[0].toString();
      }
    }

    assertEquals(subject0EntityUUID, gcGrouperSyncMember.getEntityAttributeValueCache0());

    assertTrue(entityNameToAllAttributes.containsKey(SubjectTestHelper.SUBJ0.getName()));
    assertTrue(entityNameToAllAttributes.containsKey(SubjectTestHelper.SUBJ1.getName()));
    
    List<Object[]> memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    
    Set<MultiKey> groupIdSubjectIdsInTable = new HashSet<MultiKey>();
    
    for (Object[] membershipAttributes: memberships) {
      groupIdSubjectIdsInTable.add(new MultiKey(membershipAttributes[0], membershipAttributes[1]));
    }
    
    assertEquals(2, groupIdSubjectIdsInTable.size());
    
    assertTrue(groupIdSubjectIdsInTable.contains(new MultiKey(testGroupUuidInTarget, subject0EntityUUID)));
    assertTrue(groupIdSubjectIdsInTable.contains(new MultiKey(testGroupUuidInTarget, subject1EntityUUID2)));
    
    // rename the entity in grouper
    
    HibernateSession.bySqlStatic().executeSql("update subject set name='my name is test.subject.0_new' where subjectid='test.subject.0'", null, null);
    HibernateSession.bySqlStatic().executeSql("update subjectattribute set value='my name is test.subject.0_new' where subjectid='test.subject.0' and name='name'", null, null);
    Hib3MemberDAO.membersCacheClear();
    SubjectFinder.flushCache();
    Subject subject = SubjectFinder.findById("test.subject.0", true);
    Member member = MemberFinder.findBySubject(GrouperSession.staticGrouperSession(), subject);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(true), "OTHER_JOB_usduDaemon");

    grouperProvisioningOutput = fullProvision(); 
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
  
    //get the grouper_sync and check cols
    gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");
    
    testSubject0member = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ0, true);
    
    gcGrouperSyncMember = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(testSubject0member.getId());
    assertEquals("my name is test.subject.0_new", gcGrouperSyncMember.getEntityAttributeValueCache1());

    entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity").selectList(Object[].class);
    assertEquals(2, entities.size());
    
    subject0EntityUUID = null;
    subject1EntityUUID2 = null;
    
    entityNameToAllAttributes = new HashMap<String, Object[]>();
    for (Object[] entityAttributes: entities) {
      entityNameToAllAttributes.put(entityAttributes[1].toString(), entityAttributes);
      if (StringUtils.equals(entityAttributes[1].toString(), SubjectTestHelper.SUBJ0.getName()+"_new")) {
        subject0EntityUUID = entityAttributes[0].toString();
      }
      if (StringUtils.equals(entityAttributes[1].toString(), SubjectTestHelper.SUBJ1.getName())) {
        subject1EntityUUID2 = entityAttributes[0].toString();
      }
    }
    
    assertEquals(subject0EntityUUID, gcGrouperSyncMember.getEntityAttributeValueCache0());

    assertTrue(entityNameToAllAttributes.containsKey(SubjectTestHelper.SUBJ0.getName()+"_new"));
    assertTrue(entityNameToAllAttributes.containsKey(SubjectTestHelper.SUBJ1.getName()));

    
  }

  //need to run individually due to timing issues. it usually works when running in debug mode
  // debug mode probably gives it some time to make db changes
  public void testGroupEntityMembershipRenameEntityIncrementalMatchOnOld() {
    
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignEntityDeleteType("deleteEntitiesIfNotExistInGrouper")
        .assignGroupDeleteType("deleteGroupsIfNotExistInGrouper")
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignEntityAttributesTable(true)
        .assignGroupAttributesTable(true)
        .assignGroupTableName("testgrouper_prov_group")
        .assignGroupTableIdColumn("uuid")
        .assignEntityTableName("testgrouper_prov_entity")
        .assignEntityTableIdColumn("uuid")
        .assignMembershipTableName("testgrouper_prov_mship2")
        .assignMembershipTableIdColumn("uuid")
        .assignMembershipGroupForeignKeyColumn("group_uuid")
        .assignMembershipEntityForeignKeyColumn("entity_uuid")
        .assignHasTargetEntityLink(true)
        .assignHasTargetGroupLink(true)
        .assignEntityAttributeCount(5)
        .assignGroupAttributeCount(4)
        .assignMembershipAttributeCount(3)
        .addExtraConfig("targetGroupAttribute.2.translateFromGrouperProvisioningGroupField", "displayName")
        .addExtraConfig("groupMatchingAttributeSameAsSearchAttribute", "false")
        .addExtraConfig("groupMatchingAttribute0name", "name")
        .addExtraConfig("scoreConvertToFullSyncThreshold", "200")
        );
  
    fullProvision();
    incrementalProvision();
    
    String subject0name = SubjectTestHelper.SUBJ0.getName()+"_new";

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    Stem stem2 = new StemSave(this.grouperSession).assignName("test2").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").assignDescription("testDescription1").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test2:testGroup2").assignDescription("testDescription2").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
    testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");
  
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
    //AttributeAssign attributeAssign = stem.getAttributeDelegate().addAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker()).getAttributeAssign();
    //attributeAssign.getAttributeValueDelegate().assignValueString(GrouperProvisioningAttributeNames.retrieveAttributeDefNameDoProvision())
    
    //lets sync these over
    incrementalProvision();
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    GrouperProvisioningOutput grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
    
    //get the grouper_sync and check cols
    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");
    
    Member testSubject0member = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ0, true);
    
    GcGrouperSyncMember gcGrouperSyncMember = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(testSubject0member.getId());
    assertEquals(SubjectTestHelper.SUBJ0.getName(), gcGrouperSyncMember.getEntityAttributeValueCache1());
  
    
    List<Object[]> groups = new GcDbAccess().sql("select uuid, posix_id, name from testgrouper_prov_group").selectList(Object[].class);
    assertEquals(1, groups.size());
    
    String testGroupUuidInTarget = groups.get(0)[0].toString();
    assertNotNull(testGroupUuidInTarget);
    
    assertEquals(testGroup.getIdIndex().longValue(), ((BigDecimal)groups.get(0)[1]).longValue());
    assertEquals(testGroup.getName(), groups.get(0)[2]);
    
    List<Object[]> groupAttributes = new GcDbAccess().sql("select attribute_name, attribute_value from testgrouper_pro_ldap_group_attr where group_uuid = '"+testGroupUuidInTarget+"'").selectList(Object[].class);
    assertEquals(1, groupAttributes.size());
    
    assertEquals("description", groupAttributes.get(0)[0]);
    assertEquals(testGroup.getDescription(), groupAttributes.get(0)[1]);
    
    List<Object[]> entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity").selectList(Object[].class);
    assertEquals(2, entities.size());
    
    String subject0EntityUUID = null;
    String subject1EntityUUID2 = null;
    
    Map<String, Object[]> entityNameToAllAttributes = new HashMap<String, Object[]>();
    for (Object[] entityAttributes: entities) {
      entityNameToAllAttributes.put(entityAttributes[1].toString(), entityAttributes);
      if (StringUtils.equals(entityAttributes[1].toString(), SubjectTestHelper.SUBJ0.getName())) {
        subject0EntityUUID = entityAttributes[0].toString();
      }
      if (StringUtils.equals(entityAttributes[1].toString(), SubjectTestHelper.SUBJ1.getName())) {
        subject1EntityUUID2 = entityAttributes[0].toString();
      }
    }
  
    assertEquals(subject0EntityUUID, gcGrouperSyncMember.getEntityAttributeValueCache0());
  
    assertTrue(entityNameToAllAttributes.containsKey(SubjectTestHelper.SUBJ0.getName()));
    assertTrue(entityNameToAllAttributes.containsKey(SubjectTestHelper.SUBJ1.getName()));
    
    List<Object[]> memberships = new GcDbAccess().sql("select group_uuid, entity_uuid from testgrouper_prov_mship2").selectList(Object[].class);
    
    Set<MultiKey> groupIdSubjectIdsInTable = new HashSet<MultiKey>();
    
    for (Object[] membershipAttributes: memberships) {
      groupIdSubjectIdsInTable.add(new MultiKey(membershipAttributes[0], membershipAttributes[1]));
    }
    
    assertEquals(2, groupIdSubjectIdsInTable.size());
    
    assertTrue(groupIdSubjectIdsInTable.contains(new MultiKey(testGroupUuidInTarget, subject0EntityUUID)));
    assertTrue(groupIdSubjectIdsInTable.contains(new MultiKey(testGroupUuidInTarget, subject1EntityUUID2)));
    
    // rename the entity in grouper
    
    HibernateSession.bySqlStatic().executeSql("update subject set name='my name is test.subject.0_new' where subjectid='test.subject.0'", null, null);
    HibernateSession.bySqlStatic().executeSql("update subjectattribute set value='my name is test.subject.0_new' where subjectid='test.subject.0' and name='name'", null, null);
    Hib3MemberDAO.membersCacheClear();
    SubjectFinder.flushCache();
    Subject subject = SubjectFinder.findById("test.subject.0", true);
    Member member = MemberFinder.findBySubject(GrouperSession.staticGrouperSession(), subject);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(true), "OTHER_JOB_usduDaemon");

    // clear the static message queue cache so the incremental provisioner sees the
    // message that the USDU daemon just sent (in production these run in different JVMs
    // so the cache is not shared, but in tests they share a JVM and the cache from the
    // previous incrementalProvision() call may still be valid)
    GrouperProvisioningLogicIncremental.clearProvisioningMessageQueuesWithMessagesCache();

    incrementalProvision();
    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput();
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());

    //get the grouper_sync and check cols
    gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");

    testSubject0member = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ0, true);

    gcGrouperSyncMember = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(testSubject0member.getId());
    assertEquals("my name is test.subject.0_new", gcGrouperSyncMember.getEntityAttributeValueCache1());
  
    entities = new GcDbAccess().sql("select uuid, name, subject_id_or_identifier, description from testgrouper_prov_entity").selectList(Object[].class);
    assertEquals(2, entities.size());
    
    subject0EntityUUID = null;
    subject1EntityUUID2 = null;
    
    entityNameToAllAttributes = new HashMap<String, Object[]>();
    for (Object[] entityAttributes: entities) {
      entityNameToAllAttributes.put(entityAttributes[1].toString(), entityAttributes);
      if (StringUtils.equals(entityAttributes[1].toString(), subject0name)) {
        subject0EntityUUID = entityAttributes[0].toString();
      }
      if (StringUtils.equals(entityAttributes[1].toString(), SubjectTestHelper.SUBJ1.getName())) {
        subject1EntityUUID2 = entityAttributes[0].toString();
      }
    }
    
    assertEquals(gcGrouperSyncMember.getEntityAttributeValueCache0(), subject0EntityUUID);
  
    assertTrue(entityNameToAllAttributes.containsKey(subject0name));
    assertTrue(entityNameToAllAttributes.containsKey(SubjectTestHelper.SUBJ1.getName()));
  
    
  }

  /**
   * @TODO rename this test once object cache is implemented
   * just do a simple full sync of groups and memberships
   */
  public void atestSimpleGroupLdapPaObjectCache() {
    
    long started = System.currentTimeMillis();
    
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignCacheObjects(true)
        .assignGroupDeleteType("deleteGroupsIfGrouperDeleted")
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignEntityAttributesTable(true)
        .assignGroupAttributesTable(true)
        .assignGroupTableName("testgrouper_prov_ldap_group")
        .assignGroupTableIdColumn("uuid")
        .assignEntityTableName("testgrouper_prov_ldap_entity")
        .assignEntityTableIdColumn("entity_uuid")
        .assignHasTargetEntityLink(true)
        .assignEntityAttributeCount(3)
        .assignGroupAttributeCount(6)
        .assignProvisioningType("groupAttributes")
        );

  
        
    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    Stem stem2 = new StemSave(this.grouperSession).assignName("test2").save();
    
    // mark some folders to provision
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test2:testGroup2").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
    testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
    testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");
  
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
    // add some entities
    for (int i=0;i<10;i++) {
      String uuid = GrouperUuid.getUuid();
      String dn = "dn_test.subject." + i;
      new GcDbAccess().sql("insert into testgrouper_prov_ldap_entity (entity_uuid) values (?)").addBindVar(uuid).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("dn").addBindVar(dn).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("employeeId").addBindVar("test.subject." + i).executeSql();
    }
    
    
    //AttributeAssign attributeAssign = stem.getAttributeDelegate().addAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker()).getAttributeAssign();
    //attributeAssign.getAttributeValueDelegate().assignValueString(GrouperProvisioningAttributeNames.retrieveAttributeDefNameDoProvision())
    
    //lets sync these over
    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    
    // make sure some time has passed
    GrouperUtil.sleep(1000);
    
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
  
    String sql = "select uuid from testgrouper_prov_ldap_group";
    
    List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> groupNamesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      groupNamesInTable.add(new MultiKey(row));
    }
    
    assertEquals(1, groupNamesInTable.size());
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test:testGroup"})));
  
    sql = "select group_uuid, attribute_name, attribute_value from testgrouper_pro_ldap_group_attr";
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> attributesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      attributesInTable.add(new MultiKey(row));
    }
    
    assertEquals(6, attributesInTable.size());
    
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "cn", "test:testGroup")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "dn", "cn=test:testGroup,OU=Grouper,OU=365Groups,DC=one,DC=upenn,DC=edu")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "gidNumber", "" + testGroup.getIdIndex())));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "objectClass", "group")));
    // THIS ISNT IMPLEMENTED YET!!! IMPLEMENT OBJECT CACHE
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "member", "dn_test.subject.0")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "member", "dn_test.subject.1")));
    //object changes
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectInserts().getProvisioningGroups()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectInserts().getProvisioningEntities()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectInserts().getProvisioningMemberships()));
    assertEquals(1, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningGroups()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningEntities()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningMemberships()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectDeletes().getProvisioningGroups()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectDeletes().getProvisioningEntities()));
    assertEquals(0, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectDeletes().getProvisioningMemberships()));
    
    // field changes
    assertEquals(2, GrouperUtil.length(grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningGroups().iterator().next().getInternal_objectChanges()));
    List<ProvisioningObjectChange> provisioningObjectChanges = new ArrayList<ProvisioningObjectChange>(
        grouperProvisioner.retrieveGrouperProvisioningDataChanges().getTargetObjectUpdates().getProvisioningGroups().iterator().next().getInternal_objectChanges());
    assertEquals(ProvisioningObjectChangeAction.insert, provisioningObjectChanges.get(0).getProvisioningObjectChangeAction());
    assertEquals(ProvisioningObjectChangeAction.insert, provisioningObjectChanges.get(1).getProvisioningObjectChangeAction());
    assertEquals("member", provisioningObjectChanges.get(0).getAttributeName());
    assertEquals("member", provisioningObjectChanges.get(1).getAttributeName());
  
    //get the grouper_sync and check cols
    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");
    assertEquals(1, gcGrouperSync.getGroupCount().intValue());
    assertEquals(2, gcGrouperSync.getUserCount().intValue());
    assertEquals(2, gcGrouperSync.getRecordsCount().intValue());
    assertTrue(started <  gcGrouperSync.getLastFullSyncRun().getTime());
    assertTrue(new Timestamp(System.currentTimeMillis()) + " > " + new Timestamp(gcGrouperSync.getLastFullSyncRun().getTime()), System.currentTimeMillis() >  gcGrouperSync.getLastFullSyncRun().getTime());
    assertTrue(started < gcGrouperSync.getLastUpdated().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSync.getLastUpdated().getTime());
    
    GcGrouperSyncJob gcGrouperSyncJob = gcGrouperSync.getGcGrouperSyncJobDao().jobRetrieveBySyncType("fullProvisionFull");
    assertEquals(100, gcGrouperSyncJob.getPercentComplete().intValue());
    assertEquals(GcGrouperSyncJobState.notRunning, gcGrouperSyncJob.getJobState());
    assertTrue(started < gcGrouperSyncJob.getLastSyncTimestamp().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncJob.getLastSyncTimestamp().getTime());
    assertTrue(started < gcGrouperSyncJob.getLastTimeWorkWasDone().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncJob.getLastTimeWorkWasDone().getTime());
    assertTrue(started < gcGrouperSyncJob.getHeartbeat().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncJob.getHeartbeat().getTime());
    assertTrue(started < gcGrouperSyncJob.getLastUpdated().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncJob.getLastUpdated().getTime());
    assertNull(gcGrouperSyncJob.getErrorMessage());
    assertNull(gcGrouperSyncJob.getErrorTimestamp());
    
    GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
    assertEquals(testGroup.getId(), gcGrouperSyncGroup.getGroupId());
    assertEquals(testGroup.getName(), gcGrouperSyncGroup.getGroupName());
    assertEquals(testGroup.getIdIndex(), gcGrouperSyncGroup.getGroupIdIndex());
    assertEquals("T", gcGrouperSyncGroup.getProvisionableDb());
    assertEquals("T", gcGrouperSyncGroup.getInTargetDb());
    assertEquals("T", gcGrouperSyncGroup.getInTargetInsertOrExistsDb());
    assertTrue(started < gcGrouperSyncGroup.getInTargetStart().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncGroup.getInTargetStart().getTime());
    assertNull(gcGrouperSyncGroup.getInTargetEnd());
    assertTrue(started < gcGrouperSyncGroup.getProvisionableStart().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncGroup.getProvisionableStart().getTime());
    assertNull(gcGrouperSyncGroup.getProvisionableEnd());
    assertTrue(started < gcGrouperSyncGroup.getLastUpdated().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncGroup.getLastUpdated().getTime());
    assertEquals("cn=test:testGroup,OU=Grouper,OU=365Groups,DC=one,DC=upenn,DC=edu", gcGrouperSyncGroup.getGroupAttributeValueCache2());
    assertNull(gcGrouperSyncGroup.getGroupAttributeValueCache0());
    assertNull(gcGrouperSyncGroup.getGroupAttributeValueCache1());
    assertNull(gcGrouperSyncGroup.getGroupAttributeValueCache3());
    assertNull(gcGrouperSyncGroup.getLastGroupMetadataSync());
    assertNull(gcGrouperSyncGroup.getErrorMessage());
    assertNull(gcGrouperSyncGroup.getErrorTimestamp());
    assertNull(gcGrouperSyncGroup.getLastGroupSync());
  
    Member testSubject0member = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ0, true);
    
    GcGrouperSyncMember gcGrouperSyncMember = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(testSubject0member.getId());
    assertEquals(testSubject0member.getId(), gcGrouperSyncMember.getMemberId());
    assertEquals(testSubject0member.getSubjectId(), gcGrouperSyncMember.getSubjectId());
    assertEquals(testSubject0member.getSubjectSourceId(), gcGrouperSyncMember.getSourceId());
    assertEquals(testSubject0member.getSubjectIdentifier0(), gcGrouperSyncMember.getSubjectIdentifier());
    assertEquals("T", gcGrouperSyncMember.getProvisionableDb());
    assertEquals("T", gcGrouperSyncMember.getInTargetDb());
    assertEquals("F", gcGrouperSyncMember.getInTargetInsertOrExistsDb());
    assertTrue(started < gcGrouperSyncMember.getInTargetStart().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncMember.getInTargetStart().getTime());
    assertNull(gcGrouperSyncMember.getInTargetEnd());
    assertTrue(started < gcGrouperSyncMember.getProvisionableStart().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncMember.getProvisionableStart().getTime());
    assertNull(gcGrouperSyncMember.getProvisionableEnd());
    assertTrue(started < gcGrouperSyncMember.getLastUpdated().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncMember.getLastUpdated().getTime());
    assertNull(gcGrouperSyncMember.getEntityAttributeValueCache0());
    assertNull(gcGrouperSyncMember.getEntityAttributeValueCache1());
    String cacheJson = gcGrouperSyncMember.getEntityAttributeValueCache2();
    ProvisioningEntity provisioningEntity = new ProvisioningEntity(false);
    provisioningEntity.fromJsonForCache(cacheJson);
    assertEquals("dn_test.subject.0", provisioningEntity.retrieveAttributeValue("dn"));
    assertNull(gcGrouperSyncMember.getEntityAttributeValueCache3());
    assertNull(gcGrouperSyncMember.getLastUserMetadataSync());
    assertNull(gcGrouperSyncMember.getErrorMessage());
    assertNull(gcGrouperSyncMember.getErrorTimestamp());
    assertNull(gcGrouperSyncMember.getLastUserSync());
  
    GcGrouperSyncMembership gcGrouperSyncMembership = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup.getId(), testSubject0member.getId());
    assertEquals("T", gcGrouperSyncMembership.getInTargetDb());
    assertEquals("T", gcGrouperSyncMembership.getInTargetInsertOrExistsDb());
    assertTrue(started < gcGrouperSyncMembership.getInTargetStart().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncMembership.getInTargetStart().getTime());
    assertNull(gcGrouperSyncMembership.getInTargetEnd());
    assertTrue(started < gcGrouperSyncMembership.getLastUpdated().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncMembership.getLastUpdated().getTime());
    assertNull(gcGrouperSyncMembership.getMembershipId());
    assertNull(gcGrouperSyncMembership.getMembershipId2());
    assertNull(gcGrouperSyncMembership.getErrorMessage());
    assertNull(gcGrouperSyncMembership.getErrorTimestamp());
  
  
  }
  
  private void deleteSubject(Subject subject, boolean runUsdu) {

    List<RegistrySubject> registrySubjects = HibernateSession.byCriteriaStatic()
      .list(RegistrySubject.class, Restrictions.eq("id", subject.getId()));

    for (RegistrySubject registrySubject : registrySubjects) {
      registrySubject.delete(GrouperSession.staticGrouperSession());
    }

    SubjectFinder.flushCache();

    try {
      SubjectFinder.findById(subject.getId(), true);
      fail("should not find subject " + subject.getId());
    } catch (SubjectNotFoundException e) {
      // OK
    } catch (SubjectNotUniqueException e) {
      fail("subject should be unique " + subject.getId());
    }
    
    Hib3MemberDAO.membersCacheClear();
    
    if (runUsdu) {
      UsduJob.runDaemonStandalone();
      Member member = MemberFinder.findBySubject(GrouperSession.staticGrouperSession(), subject, false);
      assertFalse(member.isSubjectResolutionResolvable());
    }
  }

  
  
  public void testFullSyncAcLille() {
    
    GrouperStartup.startup();
        
    try {
      SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
          .assignProvisioningStrategy("acLille")
          .assignConfigId("rsst_role")
      );
      
      
      GrouperSession grouperSession = GrouperSession.startRootSession();
      
      Stem stem = new StemSave(grouperSession).assignName("test").save();
      Stem stem2 = new StemSave(grouperSession).assignName("test2").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
      Group testGroup2 = new GroupSave(grouperSession).assignName("test2:testGroup2").save();
      
      testGroup.addMember(SubjectTestHelper.SUBJ1, false);
      testGroup.addMember(SubjectTestHelper.SUBJ2, false);
      testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
      testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
      
      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("rsst_role");
      attributeValue.setTargetName("rsst_role");
      attributeValue.setStemScopeString("sub");
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
      //lets sync these over
      
      assertEquals(0, new GcDbAccess().sql("select count(1) from testgrouper_prov_mship0").select(int.class).intValue());
        
      new GcDbAccess().sql("insert into testgrouper_prov_mship0 (group_name, subject_id) values (?, ?)").addBindVar("abc").addBindVar("123").executeSql();
      new GcDbAccess().sql("insert into testgrouper_prov_mship0 (group_name, subject_id) values (?, ?)").addBindVar("testGroup").addBindVar("234").executeSql();
      
      GrouperProvisioningOutput grouperProvisioningOutput = fullProvision("rsst_role");
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
      assertEquals(1, grouperProvisioningOutput.getDelete());
      assertEquals(2, grouperProvisioningOutput.getInsert());
      
      assertEquals(1, new GcDbAccess().sql("select count(1) from testgrouper_prov_mship0 where group_name = ? and subject_id = ?")
          .addBindVar("abc").addBindVar("123").select(int.class).intValue());
      assertEquals(0, new GcDbAccess().sql("select count(1) from testgrouper_prov_mship0 where group_name = ? and subject_id = ?")
          .addBindVar("testGroup").addBindVar("123").select(int.class).intValue());
      assertEquals(1, new GcDbAccess().sql("select count(1) from testgrouper_prov_mship0 where group_name = ? and subject_id = ?")
          .addBindVar("testGroup").addBindVar("test.subject.1").select(int.class).intValue());
      assertEquals(1, new GcDbAccess().sql("select count(1) from testgrouper_prov_mship0 where group_name = ? and subject_id = ?")
          .addBindVar("testGroup").addBindVar("test.subject.2").select(int.class).intValue());
      assertEquals(0, new GcDbAccess().sql("select count(1) from testgrouper_prov_mship0 where group_name = ? and subject_id = ?")
          .addBindVar("testGroup2").addBindVar("test.subject.2").select(int.class).intValue());
      assertEquals(0, new GcDbAccess().sql("select count(1) from testgrouper_prov_mship0 where group_name = ? and subject_id = ?")
          .addBindVar("testGroup2").addBindVar("test.subject.3").select(int.class).intValue());
      
      
      
    } finally {
      
    }
  
  }

  public void testFullSyncPennListserv() {
    
    GrouperStartup.startup();
        
    try {
      SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
          .assignProvisioningStrategy("pennListserv")
          .assignConfigId("listservIntegration")
      );
      
      
      GrouperSession grouperSession = GrouperSession.startRootSession();
      
      for (int i=0;i<1000;i++) {
        RegistrySubject.add(grouperSession, "subject_" + i, "person", "subjectName_" + i, "subjectName_" + i, "loginid_" + i, "description_" + i, "email_" + i + "@whatever.com");
      }

      Stem stem = new StemSave(grouperSession).assignName("test").save();
      Stem stem2 = new StemSave(grouperSession).assignName("test2").save();
      
      // mark some folders to provision
      Group testGroup = new GroupSave(grouperSession).assignName("test:testGroup").save();
      Group testGroup2 = new GroupSave(grouperSession).assignName("test2:testGroup2").save();
      
      for (int i=0;i<1000;i++) {
        Subject subject = SubjectFinder.findByIdAndSource("subject_" + i, "jdbc", true);
        testGroup.addMember(subject);
      }      
      testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
      testGroup2.addMember(SubjectTestHelper.SUBJ3, false);
      
      final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
      attributeValue.setDirectAssignment(true);
      attributeValue.setDoProvision("listservIntegration");
      attributeValue.setTargetName("listservIntegration");
      attributeValue.setStemScopeString("sub");
      Map<String, Object> metadataNameValues = new HashMap<String, Object>();
      metadataNameValues.put("md_grouper_emailListName", "someEmailList");
      attributeValue.setMetadataNameValues(metadataNameValues);
  
      GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
      //lets sync these over
      
      assertEquals(0, new GcDbAccess().sql("select count(1) from testgrouper_prov_group").select(int.class).intValue());
        
      GrouperProvisioningOutput grouperProvisioningOutput = fullProvision("listservIntegration");
      GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
      assertTrue(1 <= grouperProvisioningOutput.getInsert());
      assertEquals(1, new GcDbAccess().sql("select count(1) from testgrouper_prov_group").select(int.class).intValue());
      assertEquals(1000, new GcDbAccess().sql("select count(1) from testgrouper_prov_entity").select(int.class).intValue());
      assertEquals(1000, new GcDbAccess().sql("select count(1) from testgrouper_prov_mship3").select(int.class).intValue());
      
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
      
      assertEquals("test:testGroup", new GcDbAccess().sql("select name from testgrouper_prov_group where uuid = ?").addBindVar(testGroup.getId()).select(String.class));
      assertEquals("someEmailList", new GcDbAccess().sql("select display_name from testgrouper_prov_group where uuid = ?").addBindVar(testGroup.getId()).select(String.class));
      
      GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "listservIntegration");
      assertEquals(1, gcGrouperSync.getGroupCount().intValue());
      
      GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
      assertEquals(testGroup.getId(), gcGrouperSyncGroup.getGroupId());
      assertEquals(testGroup.getName(), gcGrouperSyncGroup.getGroupName());
      
      
      //now remove one of the subjects from the testGroup
      testGroup.deleteMember(SubjectFinder.findByIdAndSource("subject_" + 0, "jdbc", true));
      
      // now run the full sync again and the member should be deleted
      
      grouperProvisioningOutput = fullProvision("listservIntegration");
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
      assertEquals(1, new GcDbAccess().sql("select count(1) from testgrouper_prov_group").select(int.class).intValue());
      assertEquals(999, new GcDbAccess().sql("select count(1) from testgrouper_prov_entity").select(int.class).intValue());
      assertEquals(999, new GcDbAccess().sql("select count(1) from testgrouper_prov_mship3").select(int.class).intValue());
      
      //now add one subject
      testGroup.addMember(SubjectFinder.findByIdAndSource("subject_" + 0, "jdbc", true));
      
      // now run the full sync again
      grouperProvisioningOutput = fullProvision("listservIntegration");
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
  
      assertEquals(1, new GcDbAccess().sql("select count(1) from testgrouper_prov_group").select(int.class).intValue());
      assertEquals(1000, new GcDbAccess().sql("select count(1) from testgrouper_prov_entity").select(int.class).intValue());
      assertEquals(1000, new GcDbAccess().sql("select count(1) from testgrouper_prov_mship3").select(int.class).intValue());
      
      //now delete the group and sync again
      testGroup.delete();
      
      grouperProvisioningOutput = fullProvision("listservIntegration");
      grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
      
      assertEquals(0, new GcDbAccess().sql("select count(1) from testgrouper_prov_group").select(int.class).intValue());
      assertEquals(0, new GcDbAccess().sql("select count(1) from testgrouper_prov_entity").select(int.class).intValue());
      assertEquals(0, new GcDbAccess().sql("select count(1) from testgrouper_prov_mship3").select(int.class).intValue());
      
    } finally {
      
    }
  
  }

  public void testProvisionMembershipListsFull() {
    provisionMembershipLists(true);
  }
  
  public void testProvisionMembershipListsIncremental() {
    provisionMembershipLists(false);
  }
  
  /**
   * provision group and privilege lists as roles
   */
  public void provisionMembershipLists(boolean isFull) {
    
    long started = System.currentTimeMillis();
    
    SqlProvisionerTestConfigInput sqlProvisionerTestConfigInput1 = new SqlProvisionerTestConfigInput()
        .assignGroupDeleteType("deleteGroupsIfGrouperDeleted")
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignEntityAttributesTable(true)
        .assignGroupAttributesTable(true)
        .assignGroupTableName("testgrouper_prov_ldap_group1")
        .assignGroupTableIdColumn("uuid")
        .assignEntityTableName("testgrouper_prov_ldap_entity1")
        .assignEntityTableIdColumn("entity_uuid")
        .assignHasTargetEntityLink(true)
        .assignEntityAttributeCount(3)
        .assignGroupAttributeCount(6)
        .assignProvisioningType("groupAttributes")
        .addExtraConfig("customizeEntityCrud", "false")
        .addExtraConfig("makeChangesToEntities", "true")
        .addExtraConfig("groupAttributesTableName", "testgrouper_pro_ldap_group_attr1")
        .addExtraConfig("entityAttributesTableName", "testgrouper_pro_dap_entity_attr1")
        .assignConfigId("sqlProvTest1")
        .addExtraConfig("logAllObjectsVerboseForTheseSubjectIds", "test.subject.0")
        .addExtraConfig("logAllObjectsVerboseForTheseGroupNames", "test:testGroup")
        .addExtraConfig("scoreConvertToFullSyncThreshold", "200");
    SqlProvisionerTestUtils.configureSqlProvisioner(sqlProvisionerTestConfigInput1);
    
    SqlProvisionerTestUtils.configureProvisionerSuffix(sqlProvisionerTestConfigInput1, "numberOfGroupAttributes", "7");
    SqlProvisionerTestUtils.configureProvisionerSuffix(sqlProvisionerTestConfigInput1, "targetGroupAttribute.6.name", "admins");
    SqlProvisionerTestUtils.configureProvisionerSuffix(sqlProvisionerTestConfigInput1, "targetGroupAttribute.6.translateExpressionType", "translationScript");
    SqlProvisionerTestUtils.configureProvisionerSuffix(sqlProvisionerTestConfigInput1, "targetGroupAttribute.6.translateExpression", "${provisioningGroupWrapper.thisGroupPrivilegeHolders('admins', 'subjectId')}");
    SqlProvisionerTestUtils.configureProvisionerSuffix(sqlProvisionerTestConfigInput1, "targetGroupAttribute.6.showAdvancedAttribute", "true");
    SqlProvisionerTestUtils.configureProvisionerSuffix(sqlProvisionerTestConfigInput1, "targetGroupAttribute.6.showAttributeValueSettings", "true");
    SqlProvisionerTestUtils.configureProvisionerSuffix(sqlProvisionerTestConfigInput1, "targetGroupAttribute.6.multiValued", "true");
    SqlProvisionerTestUtils.configureProvisionerSuffix(sqlProvisionerTestConfigInput1, "targetGroupAttribute.6.storageType", "separateAttributesTable");
    
    SqlProvisionerTestConfigInput sqlProvisionerTestConfigInput = configureLdapPaTestCase();
  
    SqlProvisionerTestUtils.configureProvisionerSuffix(sqlProvisionerTestConfigInput, "numberOfGroupAttributes", "7");
    SqlProvisionerTestUtils.configureProvisionerSuffix(sqlProvisionerTestConfigInput, "targetGroupAttribute.6.name", "admins");
    SqlProvisionerTestUtils.configureProvisionerSuffix(sqlProvisionerTestConfigInput, "targetGroupAttribute.6.translateExpressionType", "translationScript");
    SqlProvisionerTestUtils.configureProvisionerSuffix(sqlProvisionerTestConfigInput, "targetGroupAttribute.6.translateExpression", "${provisioningGroupWrapper.thisGroupPrivilegeHolders('admins', 'subjectId')}");
    SqlProvisionerTestUtils.configureProvisionerSuffix(sqlProvisionerTestConfigInput, "targetGroupAttribute.6.showAdvancedAttribute", "true");
    SqlProvisionerTestUtils.configureProvisionerSuffix(sqlProvisionerTestConfigInput, "targetGroupAttribute.6.showAttributeValueSettings", "true");
    SqlProvisionerTestUtils.configureProvisionerSuffix(sqlProvisionerTestConfigInput, "targetGroupAttribute.6.multiValued", "true");
    SqlProvisionerTestUtils.configureProvisionerSuffix(sqlProvisionerTestConfigInput, "targetGroupAttribute.6.storageType", "separateAttributesTable");
    SqlProvisionerTestUtils.configureProvisionerSuffix(sqlProvisionerTestConfigInput, "scoreConvertToFullSyncThreshold", "200");
    
    if (!isFull) {
      fullProvision();
      GrouperUtil.sleep(2000);
  
      incrementalProvision();
    }

    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    Stem stem2 = new StemSave(this.grouperSession).assignName("test2").save();
    
    // mark some folders to provision
//    Group testGroup2 = new GroupSave(this.grouperSession).assignName("test2:testGroup2").save();
//    Group testGroup3 = new GroupSave(this.grouperSession).assignName("test:testGroup3").save();
//
//    testGroup3.addMember(SubjectTestHelper.SUBJ4, false);
//    testGroup3.addMember(SubjectTestHelper.SUBJ5, false);
//    testGroup3.addMember(SubjectTestHelper.SUBJ6, false);

//    testGroup2.addMember(SubjectTestHelper.SUBJ2, false);
//    testGroup2.addMember(SubjectTestHelper.SUBJ3, false);

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");
  
    // add some entities
    for (int i=0;i<10;i++) {
      String uuid = GrouperUuid.getUuid();
      String dn = "dn_test.subject." + i;
      new GcDbAccess().sql("insert into testgrouper_prov_ldap_entity (entity_uuid) values (?)").addBindVar(uuid).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("dn").addBindVar(dn).executeSql();
      new GcDbAccess().sql("insert into testgrouper_pro_dap_entity_attr (entity_uuid, entity_attribute_name, entity_attribute_value) values (?,?,?)")
        .addBindVar(uuid).addBindVar("employeeId").addBindVar("test.subject." + i).executeSql();
    }
    
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
    
    attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest1");
    attributeValue.setTargetName("sqlProvTest1");
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  

    fullProvision();

    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);

    testGroup.grantPriv(SubjectTestHelper.SUBJ4, AccessPrivilege.ADMIN, false);
    testGroup.grantPriv(SubjectTestHelper.SUBJ5, AccessPrivilege.ADMIN, false);
    
    
    //AttributeAssign attributeAssign = stem.getAttributeDelegate().addAttribute(GrouperProvisioningAttributeNames.retrieveAttributeDefNameMarker()).getAttributeAssign();
    //attributeAssign.getAttributeValueDelegate().assignValueString(GrouperProvisioningAttributeNames.retrieveAttributeDefNameDoProvision())
    
    GcGrouperSyncDependencyGroupGroupDao.internalTestingRetrieveAllCount = 0;
    GcGrouperSyncDependencyGroupGroupDao.internalTestingStoreCount = 0;
    GcGrouperSyncDependencyGroupGroupDao.internalTestingRetrieveByGroupIdFieldIdCount = 0;
    GcGrouperSyncDependencyGroupGroupDao.internalTestingRetrieveByGroupIdFieldIdProvisionableGroupIdCount = 0;
    
    if (!isFull) {
      incrementalProvision();
    } else {
      fullProvision();
    }

    GrouperUtil.sleep(2000);

    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    GrouperProvisioningOutput grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput(); 

    assertEquals(1,  new GcDbAccess().sql("select count(1) from grouper_sync_dep_group_group gsdgg, grouper_groups gg, grouper_fields gf, grouper_groups gg_dep "
        + " where gsdgg.group_id = gg.id and gsdgg.field_id = gf.id and gsdgg.provisionable_group_id = gg_dep.id and gg.name = 'test:testGroup' and gg_dep.name = 'test:testGroup' "
        + " and gf.name = 'admins'").select(int.class).intValue());
    assertEquals(1,  new GcDbAccess().sql("select count(1) from grouper_sync_dep_group_group gsdgg").select(int.class).intValue());

    assertEquals(isFull ? 1 : 0, GcGrouperSyncDependencyGroupGroupDao.internalTestingRetrieveAllCount);
    assertEquals(1, GcGrouperSyncDependencyGroupGroupDao.internalTestingStoreCount);
    if (isFull) {
      assertEquals(2, GcGrouperSyncDependencyGroupGroupDao.internalTestingRetrieveByGroupIdFieldIdProvisionableGroupIdCount);
    } else {
      assertEquals(1, GcGrouperSyncDependencyGroupGroupDao.internalTestingRetrieveByGroupIdFieldIdCount);
    }
    
    assertEquals(0, grouperProvisioningOutput.getRecordsWithErrors());
  
    String sql = "select uuid from testgrouper_prov_ldap_group";
    
    List<Object[]> dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> groupNamesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      groupNamesInTable.add(new MultiKey(row));
    }
    
    assertEquals(1, groupNamesInTable.size());
    assertTrue(groupNamesInTable.contains(new MultiKey(new Object[]{"test:testGroup"})));
  
    sql = "select group_uuid, attribute_name, attribute_value from testgrouper_pro_ldap_group_attr where attribute_name = 'admins'";
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    Set<MultiKey> attributesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      attributesInTable.add(new MultiKey(row));
    }
    
    assertEquals(2, attributesInTable.size());
    
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "admins", "test.subject.4")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "admins", "test.subject.5")));
    
    testGroup.grantPriv(SubjectTestHelper.SUBJ6, AccessPrivilege.ADMIN, false);
    testGroup.revokePriv(SubjectTestHelper.SUBJ5, AccessPrivilege.ADMIN, false);

    GcGrouperSyncDependencyGroupGroupDao.internalTestingRetrieveAllCount = 0;
    GcGrouperSyncDependencyGroupGroupDao.internalTestingStoreCount = 0;
    GcGrouperSyncDependencyGroupGroupDao.internalTestingRetrieveByGroupIdFieldIdProvisionableGroupIdCount = 0;
    GcGrouperSyncDependencyGroupGroupDao.internalTestingRetrieveByGroupIdFieldIdCount = 0;
    
    if (!isFull) {
      incrementalProvision();
    } else {
      fullProvision();
    }

    GrouperUtil.sleep(2000);

    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput(); 

    assertEquals(1,  new GcDbAccess().sql("select count(1) from grouper_sync_dep_group_group gsdgg, grouper_groups gg, grouper_fields gf, grouper_groups gg_dep "
        + " where gsdgg.group_id = gg.id and gsdgg.field_id = gf.id and gsdgg.provisionable_group_id = gg_dep.id and gg.name = 'test:testGroup' and gg_dep.name = 'test:testGroup' "
        + " and gf.name = 'admins'").select(int.class).intValue());
    assertEquals(1,  new GcDbAccess().sql("select count(1) from grouper_sync_dep_group_group gsdgg").select(int.class).intValue());

    assertEquals(isFull ? 1 : 0, GcGrouperSyncDependencyGroupGroupDao.internalTestingRetrieveAllCount);
    assertEquals(0, GcGrouperSyncDependencyGroupGroupDao.internalTestingStoreCount);
    if (isFull) {
      assertEquals(0, GcGrouperSyncDependencyGroupGroupDao.internalTestingRetrieveByGroupIdFieldIdProvisionableGroupIdCount);
    } else {
      assertEquals(1, GcGrouperSyncDependencyGroupGroupDao.internalTestingRetrieveByGroupIdFieldIdCount);
    }

    sql = "select group_uuid, attribute_name, attribute_value from testgrouper_pro_ldap_group_attr where attribute_name = 'admins'";
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    attributesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      attributesInTable.add(new MultiKey(row));
    }
    
    assertEquals(2, attributesInTable.size());
    
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "admins", "test.subject.4")));
    assertTrue(attributesInTable.contains(new MultiKey("test:testGroup", "admins", "test.subject.6")));

    testGroup.delete();
    
    
    GcGrouperSyncDependencyGroupGroupDao.internalTestingRetrieveAllCount = 0;
    GcGrouperSyncDependencyGroupGroupDao.internalTestingStoreCount = 0;
    GcGrouperSyncDependencyGroupGroupDao.internalTestingRetrieveByGroupIdFieldIdProvisionableGroupIdCount = 0;
    GcGrouperSyncDependencyGroupGroupDao.internalTestingRetrieveByGroupIdFieldIdCount = 0;
    
    if (!isFull) {
      incrementalProvision();
    } else {
      fullProvision();
    }

    GrouperUtil.sleep(2000);

    grouperProvisioner = GrouperProvisioner.retrieveInternalLastProvisioner();
    grouperProvisioningOutput = grouperProvisioner.retrieveGrouperProvisioningOutput(); 

    assertEquals(0,  new GcDbAccess().sql("select count(1) from grouper_sync_dep_group_group gsdgg, grouper_groups gg, grouper_fields gf, grouper_groups gg_dep "
        + " where gsdgg.group_id = gg.id and gsdgg.field_id = gf.id and gsdgg.provisionable_group_id = gg_dep.id and gg.name = 'test:testGroup' and gg_dep.name = 'test:testGroup' "
        + " and gf.name = 'admins'").select(int.class).intValue());
    assertEquals(0,  new GcDbAccess().sql("select count(1) from grouper_sync_dep_group_group gsdgg").select(int.class).intValue());

    assertEquals(isFull ? 1 : 0, GcGrouperSyncDependencyGroupGroupDao.internalTestingRetrieveAllCount);
    assertEquals(0, GcGrouperSyncDependencyGroupGroupDao.internalTestingStoreCount);
    if (isFull) {
      assertEquals(0, GcGrouperSyncDependencyGroupGroupDao.internalTestingRetrieveByGroupIdFieldIdProvisionableGroupIdCount);
    } else {
      assertEquals(1, GcGrouperSyncDependencyGroupGroupDao.internalTestingRetrieveByGroupIdFieldIdCount);
    }

    sql = "select group_uuid, attribute_name, attribute_value from testgrouper_pro_ldap_group_attr where attribute_name = 'admins'";
    
    dataInTable = new GcDbAccess().sql(sql).selectList(Object[].class);
    
    attributesInTable = new HashSet<MultiKey>();
    
    for (Object[] row: dataInTable) {
      attributesInTable.add(new MultiKey(row));
    }
    
    assertEquals(0, attributesInTable.size());
      
  }

  public void testPennDentalDatabaseMarkExistsFull() {
    pennDentalDatabaseMarkExists(true);
  }

  public void testPennDentalDatabaseMarkExistsIncremental() {
    pennDentalDatabaseMarkExists(false);
  }

  public void pennDentalDatabaseMarkExists(boolean isFull) {
    
    long started = System.currentTimeMillis();

    SqlProvisionerTestUtils.configureSqlProvisionerDentalDatabase(new SqlProvisionerTestConfigInput());
    
    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    
    Group testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup").save();
    
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ1, false);
    
    GrouperProvisioningOutput grouperProvisioningOutput = fullProvision();
    fullProvision();
    
    if (!isFull) {
      incrementalProvision();
    } 

    Member member0 = MemberFinder.findBySubject(GrouperSession.staticGrouperSession(), SubjectTestHelper.SUBJ0, false);
    
    new GcDbAccess().sql("insert into testgrouper_prov_group (uuid, name) values (?, ?)").addBindVar(testGroup.getId()).addBindVar(testGroup.getName()).executeSql();
    new GcDbAccess().sql("insert into testgrouper_prov_entity (uuid, name, subject_id_or_identifier) values (?, ?, ?)")
      .addBindVar(member0.getId()).addBindVar(member0.getName()).addBindVar(member0.getSubjectId()).executeSql();
    new GcDbAccess().sql("insert into testgrouper_prov_mship3 (group_uuid, entity_uuid) values (?, ?)").addBindVar(testGroup.getId()).addBindVar(member0.getId()).executeSql();
    
    final GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");
  
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  
    //lets sync these over
    if (isFull) {
      fullProvision();
    } else {
      incrementalProvision();
    } 
    
    assertEquals(1, new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_group").select(int.class).intValue());
    assertEquals(2, new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_entity").select(int.class).intValue());
    assertEquals(2, new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_mship3").select(int.class).intValue());
    
    //get the grouper_sync and check cols
    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, "sqlProvTest");
    
    GcGrouperSyncJob gcGrouperSyncJob = gcGrouperSync.getGcGrouperSyncJobDao().jobRetrieveBySyncType("fullProvisionFull");
    
    GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByGroupId(testGroup.getId());
    assertEquals(testGroup.getId(), gcGrouperSyncGroup.getGroupId());
    assertEquals("T", gcGrouperSyncGroup.getProvisionableDb());
    assertEquals("T", gcGrouperSyncGroup.getInTargetDb());
    assertEquals("F", gcGrouperSyncGroup.getInTargetInsertOrExistsDb());
    assertTrue(started < gcGrouperSyncGroup.getInTargetStart().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncGroup.getInTargetStart().getTime());
    assertNull(gcGrouperSyncGroup.getInTargetEnd());

    assertTrue(started < gcGrouperSyncGroup.getProvisionableStart().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncGroup.getProvisionableStart().getTime());
    assertNull(gcGrouperSyncGroup.getProvisionableEnd());


    Member testSubject0member = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ0, true);
    
    GcGrouperSyncMember gcGrouperSyncMember = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByMemberId(testSubject0member.getId());
    assertEquals(testSubject0member.getId(), gcGrouperSyncMember.getMemberId());
    assertEquals("T", gcGrouperSyncMember.getProvisionableDb());
    assertEquals("T", gcGrouperSyncMember.getInTargetDb());
    assertEquals("F", gcGrouperSyncMember.getInTargetInsertOrExistsDb());
    assertTrue(started < gcGrouperSyncMember.getInTargetStart().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncMember.getInTargetStart().getTime());
    assertNull(gcGrouperSyncMember.getInTargetEnd());
    assertTrue(started < gcGrouperSyncMember.getProvisionableStart().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncMember.getProvisionableStart().getTime());
    assertNull(gcGrouperSyncMember.getProvisionableEnd());
    assertTrue(started < gcGrouperSyncMember.getLastUpdated().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncMember.getLastUpdated().getTime());

    GcGrouperSyncMembership gcGrouperSyncMembership = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveByGroupIdAndMemberId(testGroup.getId(), testSubject0member.getId());
    assertEquals("T", gcGrouperSyncMembership.getInTargetDb());
    assertEquals("F", gcGrouperSyncMembership.getInTargetInsertOrExistsDb());
    assertTrue(started < gcGrouperSyncMembership.getInTargetStart().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncMembership.getInTargetStart().getTime());
    assertNull(gcGrouperSyncMembership.getInTargetEnd());
    assertTrue(started < gcGrouperSyncMembership.getLastUpdated().getTime());
    assertTrue(System.currentTimeMillis() > gcGrouperSyncMembership.getLastUpdated().getTime());
    
    testGroup = new GroupSave(this.grouperSession).assignName("test:testGroup1").save();
    testGroup.addMember(SubjectTestHelper.SUBJ0, false);
    testGroup.addMember(SubjectTestHelper.SUBJ2, false);

    //lets sync these over
    if (isFull) {
      fullProvision();
    } else {
      incrementalProvision();
    } 
    
    assertEquals(2, new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_group").select(int.class).intValue());
    assertEquals(3, new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_entity").select(int.class).intValue());
    assertEquals(4, new GcDbAccess().connectionName("grouper").sql("select count(1) from testgrouper_prov_mship3").select(int.class).intValue());
  }
  
  /**
   * GRP-7498: a do not provision folder saved with a blank scope (the UI hid the folder scope for do not
   * provision from 2022 until GRP-7498) is treated like scope one by the provisioning calculation, so groups
   * deeper than its direct children still inherit provisioning from a provisioned ancestor.  Re-saving the
   * folder with scope sub (the UI default now) has to write sub, and then those groups are removed.
   *
   * <pre>
   * test                       provision, scope sub
   *   test:g0                  provisioned
   *   test:dnpBlank            do not provision, blank scope
   *     test:dnpBlank:g1       not provisioned (direct child)
   *     test:dnpBlank:sub:g2   provisioned until the folder is re-saved with scope sub
   *   test:dnpSub              do not provision, scope sub
   *     test:dnpSub:g3         not provisioned
   *     test:dnpSub:sub:g4     not provisioned
   * </pre>
   */
  public void testDoNotProvisionFolderScope() {

    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignMembershipTableName("testgrouper_prov_mship0")
        .assignMembershipAttributeCount(2)
    );

    Stem test = new StemSave(this.grouperSession).assignName("test").save();
    Stem dnpBlank = new StemSave(this.grouperSession).assignName("test:dnpBlank").save();
    Stem dnpSub = new StemSave(this.grouperSession).assignName("test:dnpSub").save();

    // one group at each level, each with a member so it shows up in the membership table
    for (String groupName : new String[] {"test:g0", "test:dnpBlank:g1", "test:dnpBlank:sub:g2",
        "test:dnpSub:g3", "test:dnpSub:sub:g4"}) {
      Group group = new GroupSave(this.grouperSession).assignName(groupName).assignCreateParentStemsIfNotExist(true).save();
      group.addMember(SubjectTestHelper.SUBJ0, false);
    }

    assertTrue(saveFolderProvisioningSettings(test, "sqlProvTest", "sub", null));
    assertTrue(saveFolderProvisioningSettings(dnpBlank, null, null, null));
    assertTrue(saveFolderProvisioningSettings(dnpSub, null, "sub", null));

    fullProvision();

    Set<String> provisionedGroupNames = retrieveProvisionedGroupNamesMship0();

    assertTrue(provisionedGroupNames.toString(), provisionedGroupNames.contains("test:g0"));
    assertFalse(provisionedGroupNames.toString(), provisionedGroupNames.contains("test:dnpBlank:g1"));
    // blank scope only covers the direct children, so this inherits from the test folder
    assertTrue(provisionedGroupNames.toString(), provisionedGroupNames.contains("test:dnpBlank:sub:g2"));
    assertFalse(provisionedGroupNames.toString(), provisionedGroupNames.contains("test:dnpSub:g3"));
    assertFalse(provisionedGroupNames.toString(), provisionedGroupNames.contains("test:dnpSub:sub:g4"));

    // re-save like the UI does with the folder scope dropdown on its default, blank to sub must be a change and get written
    assertTrue(saveFolderProvisioningSettings(dnpBlank, null, "sub", null));
    assertEquals("sub", GrouperProvisioningService.getProvisioningAttributeValue(dnpBlank, "sqlProvTest").getStemScopeString());

    // saving the same thing again is not a change (the message lists the assignments if it is, to see which value differed)
    String assignmentsBefore = describeProvisioningAssignments(dnpBlank);
    boolean changed = saveFolderProvisioningSettings(dnpBlank, null, "sub", null);
    assertFalse("before: " + assignmentsBefore + ", after: " + describeProvisioningAssignments(dnpBlank), changed);

    fullProvision();

    provisionedGroupNames = retrieveProvisionedGroupNamesMship0();

    assertTrue(provisionedGroupNames.toString(), provisionedGroupNames.contains("test:g0"));
    assertFalse(provisionedGroupNames.toString(), provisionedGroupNames.contains("test:dnpBlank:g1"));
    assertFalse(provisionedGroupNames.toString(), provisionedGroupNames.contains("test:dnpBlank:sub:g2"));
  }

  /**
   * GRP-7339: provisioning folder regex override looked like it overrode a direct do not provision on a subfolder.
   * It is the blank scope from GRP-7498: deeper than a direct child the blank scope folder is skipped, and the
   * ancestor (with the regex) applies.  With scope sub the do not provision wins.
   *
   * <pre>
   * app:google                                             provision, scope sub, regex override groupExtension matches ^authorized$
   *   app:google:other:authorized                          provisioned
   *   app:google:grouper                                   do not provision, blank scope
   *     app:google:grouper:authorized                      not provisioned (direct child)
   *     app:google:grouper:directory:admins:authorized     provisioned until the folder is re-saved with scope sub
   *   app:google:grouperSub                                do not provision, scope sub
   *     app:google:grouperSub:directory:admins:authorized  not provisioned
   * </pre>
   */
  public void testDoNotProvisionFolderScopeWithRegexOverride() {

    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignMembershipTableName("testgrouper_prov_mship0")
        .assignMembershipAttributeCount(2)
        .addExtraConfig("allowProvisionableRegexOverride", "true")
    );

    Stem google = new StemSave(this.grouperSession).assignName("app:google").assignCreateParentStemsIfNotExist(true).save();
    Stem grouper = new StemSave(this.grouperSession).assignName("app:google:grouper").save();
    Stem grouperSub = new StemSave(this.grouperSession).assignName("app:google:grouperSub").save();

    for (String groupName : new String[] {"app:google:other:authorized", "app:google:grouper:authorized",
        "app:google:grouper:directory:admins:authorized", "app:google:grouperSub:directory:admins:authorized"}) {
      Group group = new GroupSave(this.grouperSession).assignName(groupName).assignCreateParentStemsIfNotExist(true).save();
      group.addMember(SubjectTestHelper.SUBJ0, false);
    }

    // app:google only provisions groups named authorized, as a folder override
    Map<String, Object> metadata = new HashMap<String, Object>();
    metadata.put("md_grouper_allowProvisionableRegexOverride", "groupExtension matches ^authorized$");
    assertTrue(saveFolderProvisioningSettings(google, "sqlProvTest", "sub", metadata));

    assertTrue(saveFolderProvisioningSettings(grouper, null, null, null));
    assertTrue(saveFolderProvisioningSettings(grouperSub, null, "sub", null));

    fullProvision();

    Set<String> provisionedGroupNames = retrieveProvisionedGroupNamesMship0();

    // the regex override on app:google works
    assertTrue(provisionedGroupNames.toString(), provisionedGroupNames.contains("app:google:other:authorized"));
    assertFalse(provisionedGroupNames.toString(), provisionedGroupNames.contains("app:google:grouper:authorized"));
    // blank scope: app:google and its regex apply
    assertTrue(provisionedGroupNames.toString(), provisionedGroupNames.contains("app:google:grouper:directory:admins:authorized"));
    // scope sub: the do not provision wins over the regex
    assertFalse(provisionedGroupNames.toString(), provisionedGroupNames.contains("app:google:grouperSub:directory:admins:authorized"));

    // re-save like the UI does now
    assertTrue(saveFolderProvisioningSettings(grouper, null, "sub", null));

    fullProvision();

    provisionedGroupNames = retrieveProvisionedGroupNamesMship0();

    assertTrue(provisionedGroupNames.toString(), provisionedGroupNames.contains("app:google:other:authorized"));
    assertFalse(provisionedGroupNames.toString(), provisionedGroupNames.contains("app:google:grouper:directory:admins:authorized"));
  }

  /**
   * describe every provisioning assignment on a folder, read fresh from the database, for test failure messages
   * @param stem
   * @return the assignments and their values
   */
  private static String describeProvisioningAssignments(Stem stem) {
    Stem freshStem = StemFinder.findByUuid(GrouperSession.staticGrouperSession(), stem.getId(), true);
    StringBuilder result = new StringBuilder();
    for (AttributeAssign attributeAssign : GrouperUtil.nonNull(freshStem.getAttributeDelegate().retrieveAssignments(
        GrouperProvisioningAttributeNames.retrieveAttributeDefNameBase()))) {
      GrouperProvisioningAttributeValue value = GrouperProvisioningService.buildGrouperProvisioningAttributeValue(attributeAssign);
      result.append("[assign ").append(attributeAssign.getId()).append(" target=").append(value.getTargetName())
        .append(" direct=").append(value.isDirectAssignment()).append(" doProvision=").append(value.getDoProvision())
        .append(" scope=").append(value.getStemScopeString()).append(" ownerStemId=").append(value.getOwnerStemId())
        .append(" metadata=").append(value.getMetadataNameValues()).append("]");
    }
    return result.toString();
  }

  /**
   * save direct provisioning settings on a folder for sqlProvTest, the same call the UI makes
   * @param stem
   * @param doProvision sqlProvTest to provision, null for do not provision
   * @param stemScope sub, one, or null to leave it blank
   * @param metadata folder metadata, or null for none
   * @return true if something changed
   */
  private static boolean saveFolderProvisioningSettings(Stem stem, String doProvision, String stemScope, Map<String, Object> metadata) {
    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision(doProvision);
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString(stemScope);
    attributeValue.setMetadataNameValues(metadata);
    return GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  }

  /**
   * @return the distinct group names in testgrouper_prov_mship0
   */
  private static Set<String> retrieveProvisionedGroupNamesMship0() {
    return new HashSet<String>(new GcDbAccess().sql("select distinct group_name from testgrouper_prov_mship0").selectList(String.class));
  }

}
