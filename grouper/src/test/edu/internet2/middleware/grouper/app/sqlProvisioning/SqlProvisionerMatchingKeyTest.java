package edu.internet2.middleware.grouper.app.sqlProvisioning;

import java.sql.Types;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.misc.SaveMode;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.StemSave;
import edu.internet2.middleware.grouper.app.config.check.ConfigurationCheckResult;
import edu.internet2.middleware.grouper.app.config.check.provisioning.SqlProvisionerMatchingKeyConfigurationCheck;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioner;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningType;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningAttributeValue;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningBaseTest;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningFullSyncJob;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningService;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningConsumer;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningValidationIssue;
import edu.internet2.middleware.grouper.cfg.dbConfig.GrouperDbConfig;
import edu.internet2.middleware.grouper.changeLog.esb.consumer.EsbConsumer;
import edu.internet2.middleware.grouper.ddl.DdlUtilsChangeDatabase;
import edu.internet2.middleware.grouper.ddl.DdlVersionBean;
import edu.internet2.middleware.grouper.ddl.GrouperDdlUtils;
import edu.internet2.middleware.grouper.ddl.GrouperTestDdl;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.Database;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.Table;
import edu.internet2.middleware.grouper.helper.SubjectTestHelper;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.collections.MultiKey;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import junit.textui.TestRunner;

/**
 * GRP-7683: membership table where the group and entity columns do not identify a row.  The groups
 * test:app_admin and test:app_member are both group_name "app" in the table, with role_name "admin"
 * and "member", and the primary key is (group_name, subject_id, role_name).
 *
 * <p>Runs against the database only, no Tomcat.</p>
 */
public class SqlProvisionerMatchingKeyTest extends GrouperProvisioningBaseTest {

  public static void main(String[] args) {
    TestRunner.run(new SqlProvisionerMatchingKeyTest("testUpdateAndDeleteOneRole"));
  }

  public SqlProvisionerMatchingKeyTest(String name) {
    super(name);
  }

  public SqlProvisionerMatchingKeyTest() {
    super();
  }

  @Override
  public String defaultConfigId() {
    return "sqlProvTest";
  }

  private GrouperSession grouperSession = null;

  private Group adminGroup = null;

  private Group memberGroup = null;

  @Override
  protected void setUp() {
    super.setUp();
    this.grouperSession = GrouperSession.startRootSession();
    createTable();
    new GcDbAccess().sql("delete from testgrouper_prov_mship4").executeSql();
  }

  @Override
  protected void tearDown() {
    GrouperSession.stopQuietly(this.grouperSession);
    super.tearDown();
  }

  private static void createTable() {
    final String tableName = "testgrouper_prov_mship4";
    try {
      new GcDbAccess().sql("select count(*) from " + tableName).select(int.class);
    } catch (Exception e) {
      GrouperDdlUtils.changeDatabase(GrouperTestDdl.V1.getObjectName(), new DdlUtilsChangeDatabase() {

        public void changeDatabase(DdlVersionBean ddlVersionBean) {
          Database database = ddlVersionBean.getDatabase();
          Table table = GrouperDdlUtils.ddlutilsFindOrCreateTable(database, tableName);
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(table, "group_name", Types.VARCHAR, "180", true, true);
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(table, "subject_id", Types.VARCHAR, "70", true, true);
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(table, "role_name", Types.VARCHAR, "70", true, true);
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(table, "note", Types.VARCHAR, "70", false, false);
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(table, "deleted", Types.VARCHAR, "1", false, false);
        }
      });
    }
  }

  private static void storeConfig(String suffix, String value) {
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest." + suffix).value(value).store();
  }

  private static void removeConfig(String suffix) {
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("provisioner.sqlProvTest." + suffix).delete();
  }

  /**
   * @param softDelete if rows are marked deleted rather than removed
   */
  private static void configure(boolean softDelete) {
    storeConfig("class", SqlProvisioner.class.getName());
    storeConfig("dbExternalSystemConfigId", "grouper");
    storeConfig("debugLog", "true");
    storeConfig("subjectSourcesToProvision", "jdbc");
    storeConfig("provisioningType", "membershipObjects");
    storeConfig("operateOnGrouperMemberships", "true");
    storeConfig("customizeMembershipCrud", "true");
    storeConfig("selectMemberships", "true");
    storeConfig("insertMemberships", "true");
    storeConfig("updateMemberships", "true");
    storeConfig("deleteMemberships", "true");
    storeConfig("deleteMembershipsIfNotExistInGrouper", "true");
    storeConfig("membershipTableName", "testgrouper_prov_mship4");
    storeConfig("membershipGroupForeignKeyColumn", "group_name");
    storeConfig("membershipEntityForeignKeyColumn", "subject_id");
    storeConfig("membershipMatchingIdExpression", "${new('edu.internet2.middleware.grouperClient.collections.MultiKey', "
        + "targetMembership.retrieveAttributeValueString('group_name'), targetMembership.retrieveAttributeValueString('subject_id'), "
        + "targetMembership.retrieveAttributeValueString('role_name'))}");
    storeConfig("numberOfMembershipAttributes", softDelete ? "5" : "4");

    storeConfig("targetMembershipAttribute.0.name", "group_name");
    storeConfig("targetMembershipAttribute.0.translateExpressionType", "translationScript");
    storeConfig("targetMembershipAttribute.0.translateExpression",
        "${grouperUtil.prefixOrSuffix(grouperUtil.extensionFromName(grouperProvisioningGroup.name), '_', true)}");

    storeConfig("targetMembershipAttribute.1.name", "subject_id");
    storeConfig("targetMembershipAttribute.1.translateExpressionType", "grouperProvisioningEntityField");
    storeConfig("targetMembershipAttribute.1.translateFromGrouperProvisioningEntityField", "subjectId");

    storeConfig("targetMembershipAttribute.2.name", "role_name");
    storeConfig("targetMembershipAttribute.2.translateExpressionType", "translationScript");
    storeConfig("targetMembershipAttribute.2.translateExpression",
        "${grouperUtil.prefixOrSuffix(grouperUtil.extensionFromName(grouperProvisioningGroup.name), '_', false)}");
    storeConfig("targetMembershipAttribute.2.showAdvancedAttribute", "true");
    storeConfig("targetMembershipAttribute.2.showAttributeValueSettings", "true");
    storeConfig("targetMembershipAttribute.2.matchingKey", "true");
    storeConfig("targetMembershipAttribute.2.showAttributeCrud", "true");
    storeConfig("targetMembershipAttribute.2.update", "false");

    storeConfig("targetMembershipAttribute.3.name", "note");
    storeConfig("targetMembershipAttribute.3.translateExpressionType", "grouperProvisioningGroupField");
    storeConfig("targetMembershipAttribute.3.translateFromGrouperProvisioningGroupField", "description");

    if (softDelete) {
      storeConfig("sqlDeletedColumnName", "deleted");
      storeConfig("targetMembershipAttribute.4.name", "deleted");
      storeConfig("targetMembershipAttribute.4.translateExpressionType", "staticValues");
      storeConfig("targetMembershipAttribute.4.translateFromStaticValues", "F");
    }

    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("otherJob.provisioner_full_sqlProvTest.class")
      .value(GrouperProvisioningFullSyncJob.class.getName()).store();
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("otherJob.provisioner_full_sqlProvTest.quartzCron")
      .value("9 59 23 31 12 ? 2099").store();
    new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName("otherJob.provisioner_full_sqlProvTest.provisionerConfigId")
      .value("sqlProvTest").store();
  }

  /**
   * a subject in both the admin and member groups
   */
  private void setUpGroups() {
    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    this.adminGroup = new GroupSave(this.grouperSession).assignName("test:app_admin").assignDescription("a1").save();
    this.memberGroup = new GroupSave(this.grouperSession).assignName("test:app_member").assignDescription("m1").save();
    this.adminGroup.addMember(SubjectTestHelper.SUBJ0, false);
    this.memberGroup.addMember(SubjectTestHelper.SUBJ0, false);

    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  }

  /**
   * @return role_name, note, deleted
   */
  private static Set<MultiKey> rows() {
    Set<MultiKey> result = new HashSet<MultiKey>();
    for (Object[] row : new GcDbAccess().sql("select role_name, note, deleted from testgrouper_prov_mship4").selectList(Object[].class)) {
      result.add(new MultiKey(row));
    }
    return result;
  }

  private static Set<MultiKey> expected(MultiKey... keys) {
    Set<MultiKey> result = new HashSet<MultiKey>();
    for (MultiKey key : keys) {
      result.add(key);
    }
    return result;
  }

  public void testUpdateAndDeleteOneRole() {
    configure(false);
    setUpGroups();

    fullProvision();
    assertEquals(expected(new MultiKey("admin", "a1", null), new MultiKey("member", "m1", null)), rows());

    // update only the admin row
    new GroupSave(this.grouperSession).assignName(this.adminGroup.getName()).assignDescription("a2")
      .assignSaveMode(SaveMode.UPDATE).save();
    fullProvision();
    assertEquals(expected(new MultiKey("admin", "a2", null), new MultiKey("member", "m1", null)), rows());

    // delete only the admin row
    this.adminGroup.deleteMember(SubjectTestHelper.SUBJ0, false);
    fullProvision();
    assertEquals(expected(new MultiKey("member", "m1", null)), rows());
  }

  public void testSoftDeleteAndReinsertOneRole() {
    configure(true);
    setUpGroups();

    fullProvision();
    assertEquals(expected(new MultiKey("admin", "a1", "F"), new MultiKey("member", "m1", "F")), rows());

    this.adminGroup.deleteMember(SubjectTestHelper.SUBJ0, false);
    fullProvision();
    assertEquals(expected(new MultiKey("admin", "a1", "T"), new MultiKey("member", "m1", "F")), rows());

    this.memberGroup.deleteMember(SubjectTestHelper.SUBJ0, false);
    fullProvision();
    assertEquals(expected(new MultiKey("admin", "a1", "T"), new MultiKey("member", "m1", "T")), rows());

    // re-adding the admin replaces its soft deleted row and leaves the other one
    this.adminGroup.addMember(SubjectTestHelper.SUBJ0, false);
    fullProvision();
    assertEquals(expected(new MultiKey("admin", "a1", "F"), new MultiKey("member", "m1", "T")), rows());
  }

  /**
   * an incremental sync of one role which selects the membership from the target does not touch the row of
   * the other role, even if memberships not in Grouper are deleted and not only in tracked groups
   */
  public void testIncrementalOneRole() {
    configure(false);
    storeConfig("showAdvanced", "true");
    storeConfig("recalculateAllOperations", "true");
    storeConfig("deleteMembershipsOnlyInTrackedGroups", "false");
    String consumerPrefix = "changeLog.consumer.provisioner_incremental_sqlProvTest.";
    for (String[] suffixAndValue : new String[][] {
        {"class", EsbConsumer.class.getName()},
        {"quartzCron", "9 59 23 31 12 ? 2099"},
        {"provisionerConfigId", "sqlProvTest"},
        {"publisher.class", ProvisioningConsumer.class.getName()},
        {"publisher.debug", "true"}}) {
      new GrouperDbConfig().configFileName("grouper-loader.properties").propertyName(consumerPrefix + suffixAndValue[0]).value(suffixAndValue[1]).store();
    }
    setUpGroups();

    fullProvision();
    incrementalProvision();
    assertEquals(expected(new MultiKey("admin", "a1", null), new MultiKey("member", "m1", null)), rows());

    this.adminGroup.deleteMember(SubjectTestHelper.SUBJ0, false);
    incrementalProvision();
    assertEquals(expected(new MultiKey("member", "m1", null)), rows());

    this.adminGroup.addMember(SubjectTestHelper.SUBJ0, false);
    incrementalProvision();
    assertEquals(expected(new MultiKey("admin", "a1", null), new MultiKey("member", "m1", null)), rows());
  }

  /**
   * more key values than fit in one query (900 bind vars, so 300 rows with three columns)
   */
  public void testSelectInBatches() {
    List<Object> keys = new ArrayList<Object>();
    for (int i=0; i<700; i++) {
      keys.add(new Object[] {"app", "subject" + i, "admin"});
    }
    // one row in each of the three batches
    List<List<Object>> batchBindVars = new ArrayList<List<Object>>();
    for (int i : new int[] {0, 450, 699}) {
      batchBindVars.add(GrouperUtil.toListObject("app", "subject" + i, "admin"));
    }
    new GcDbAccess().sql("insert into testgrouper_prov_mship4 (group_name, subject_id, role_name) values (?, ?, ?)")
      .batchBindVars(batchBindVars).executeBatchSql();
    List<Object[]> results = SqlProvisionerCommands.retrieveObjectsColumnFilter("grouper", GrouperUtil.toList("subject_id"),
        "testgrouper_prov_mship4", null, null, GrouperUtil.toList("group_name", "subject_id", "role_name"), keys, null, false);
    Set<Object> subjectIds = new HashSet<Object>();
    for (Object[] row : results) {
      subjectIds.add(row[0]);
    }
    assertEquals(3, results.size());
    assertEquals(GrouperUtil.toSet("subject0", "subject450", "subject699"), subjectIds);
  }

  /**
   * select by group and entity, which is two bind vars per membership, so 450 memberships fit in one query.
   * The number of batches was computed with 450 but the batches were sliced with 900, so any select of more than
   * 450 memberships ended with an empty batch and ran the invalid sql: where (  )
   */
  public void testSelectInBatchesTwoColumns() {
    // on each side of the batch boundaries, and the size of the select which failed at an institution
    int[] keyCounts = new int[] {0, 1, 450, 451, 900, 901, 1800, 1801, 2335};
    int maxKeyCount = 2335;

    List<Object> allKeys = new ArrayList<Object>();
    List<List<Object>> batchBindVars = new ArrayList<List<Object>>();
    for (int i=0; i<maxKeyCount; i++) {
      allKeys.add(new Object[] {"app", "subject" + i});
      batchBindVars.add(GrouperUtil.toListObject("app", "subject" + i, "admin"));
    }
    new GcDbAccess().sql("insert into testgrouper_prov_mship4 (group_name, subject_id, role_name) values (?, ?, ?)")
      .batchBindVars(batchBindVars).executeBatchSql();

    for (int keyCount : keyCounts) {
      List<Object> keys = new ArrayList<Object>(allKeys.subList(0, keyCount));
      List<Object[]> results = null;
      try {
        results = SqlProvisionerCommands.retrieveObjectsColumnFilter("grouper", GrouperUtil.toList("subject_id"),
            "testgrouper_prov_mship4", null, null, GrouperUtil.toList("group_name", "subject_id"), keys, null, false);
      } catch (RuntimeException e) {
        // say which size failed
        throw new RuntimeException("Error selecting " + keyCount + " memberships", e);
      }

      // every membership is selected, and only once
      Set<Object> expectedSubjectIds = new HashSet<Object>();
      for (int i=0; i<keyCount; i++) {
        expectedSubjectIds.add("subject" + i);
      }
      Set<Object> subjectIds = new HashSet<Object>();
      for (Object[] row : results) {
        subjectIds.add(row[0]);
      }
      assertEquals("keyCount: " + keyCount, keyCount, results.size());
      assertEquals("keyCount: " + keyCount, expectedSubjectIds, subjectIds);
    }
  }

  /**
   * @return the validation messages for the current config
   */
  private static String validationMessages() {
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveProvisioner("sqlProvTest");
    List<ProvisioningValidationIssue> issues = grouperProvisioner.retrieveGrouperProvisioningConfigurationValidation().validate();
    StringBuilder result = new StringBuilder();
    for (ProvisioningValidationIssue issue : issues) {
      result.append(issue.getMessage()).append('\n');
    }
    return result.toString();
  }

  public void testValidation() {
    configure(false);
    String messages = validationMessages();
    assertFalse(messages, messages.contains("extraneous"));
    assertFalse(messages, messages.contains("WHERE clause"));

    // the key columns are part of the configuration which is logged
    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveProvisioner("sqlProvTest");
    grouperProvisioner.initialize(GrouperProvisioningType.fullProvisionFull);
    String configuration = grouperProvisioner.retrieveGrouperProvisioningConfiguration().toString();
    assertTrue(configuration, configuration.contains("membershipKeyColumns = 'group column 'group_name'"));
    assertTrue(configuration, configuration.contains("extra column 'role_name' (explicit), update/delete WHERE columns [group_name, subject_id, role_name]"));

    // update defaults to true and the default is not stored
    removeConfig("targetMembershipAttribute.2.update");
    messages = validationMessages();
    assertTrue(messages, messages.contains("so it cannot be updated"));

    // update is true unless the attribute crud is customized
    removeConfig("targetMembershipAttribute.2.showAttributeCrud");
    messages = validationMessages();
    assertTrue(messages, messages.contains("so it cannot be updated"));

    storeConfig("targetMembershipAttribute.2.showAttributeCrud", "true");
    storeConfig("targetMembershipAttribute.2.update", "true");
    storeConfig("targetMembershipAttribute.2.select", "false");
    storeConfig("membershipMatchingIdExpression", "");
    messages = validationMessages();
    assertTrue(messages, messages.contains("so it cannot be updated"));
    assertTrue(messages, messages.contains("so it must be selected"));
    assertTrue(messages, messages.contains("so configure a membership matching ID expression"));

    // membership updates are off, so the attribute update option is not shown and nothing is updated
    storeConfig("updateMemberships", "false");
    messages = validationMessages();
    assertFalse(messages, messages.contains("so it cannot be updated"));
    assertTrue(messages, messages.contains("so it must be selected"));
  }

  public void testConfigurationCheck() {
    configure(false);
    assertEquals(0, new SqlProvisionerMatchingKeyConfigurationCheck().checkConfiguration().size());

    removeConfig("targetMembershipAttribute.2.update");
    assertEquals(1, new SqlProvisionerMatchingKeyConfigurationCheck().checkConfiguration().size());

    removeConfig("targetMembershipAttribute.2.showAttributeCrud");
    assertEquals(1, new SqlProvisionerMatchingKeyConfigurationCheck().checkConfiguration().size());

    storeConfig("targetMembershipAttribute.2.showAttributeCrud", "true");
    storeConfig("targetMembershipAttribute.2.update", "true");
    storeConfig("targetMembershipAttribute.2.select", "false");
    storeConfig("membershipMatchingIdExpression", "");
    List<ConfigurationCheckResult> results = new SqlProvisionerMatchingKeyConfigurationCheck().checkConfiguration();
    assertEquals(3, results.size());

    storeConfig("updateMemberships", "false");
    assertEquals(2, new SqlProvisionerMatchingKeyConfigurationCheck().checkConfiguration().size());
  }

}
