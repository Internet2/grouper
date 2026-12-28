package edu.internet2.middleware.grouper.app.sqlProvisioning;

import java.io.File;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.management.ObjectName;

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.StemSave;
import edu.internet2.middleware.grouper.app.loader.GrouperLoader;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioner;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningAttributeValue;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningBaseTest;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningCompare;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningMatchingIdIndex;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningOutput;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningService;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningTranslator;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningMembership;
import edu.internet2.middleware.grouper.internal.util.GrouperUuid;
import edu.internet2.middleware.grouper.tableIndex.TableIndex;
import edu.internet2.middleware.grouper.tableIndex.TableIndexType;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import junit.textui.TestRunner;

/**
 * GRP-7703 step 0: measure the memory of a SQL provisioner full sync with many memberships, so we know where the
 * memory goes before designing a smaller membership model.  Not part of the test suite, run it by hand.
 *
 * <p>Groups are created with the API (so they are provisionable and have SQL cache rows).  Members and memberships are
 * batch inserted into grouper_members and grouper_sql_cache_mship, which is what the provisioner full sync reads, so
 * millions of memberships can be set up in minutes.  This skips grouper_memberships, so it is only valid for a full
 * sync.  The registry reset at the start of the next test removes the data.</p>
 *
 * <p>Target: groups (testgrouper_prov_group), entities (testgrouper_prov_entity) and memberships
 * (testgrouper_prov_mship2), matched on uuid.  Two full syncs are run and measured: the first inserts everything into
 * the target, the second finds nothing to change (the case GRP-7703 is about).</p>
 *
 * <p>The provisioner runs with debugLog on, so after each step it garbage collects and records the heap in use
 * (GRP-7696).  A test subclass of the provisioner adds steps after translating, indexing and comparing memberships, and
 * writes a class histogram at one step (default AfterCompare) to the temp dir.</p>
 *
 * <p>Size and options, as JVM system properties (defaults in parentheses):</p>
 * <ul>
 *   <li>provisioningMemoryTest.groupCount (1000)</li>
 *   <li>provisioningMemoryTest.membersPerGroup (1000), must not be more than distinctMembers</li>
 *   <li>provisioningMemoryTest.distinctMembers (100000)</li>
 *   <li>provisioningMemoryTest.histogramAt (AfterCompare), a step label, or none for no histogram</li>
 * </ul>
 *
 * <p>Run with a large enough heap, e.g. -Xmx8g, and to match the container -XX:+UseG1GC -XX:+UseStringDeduplication.
 * Needs the SQL provisioner test tables (created if missing).</p>
 */
public class SqlProvisionerMemoryTest extends GrouperProvisioningBaseTest {

  /**
   * run from the IDE
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new SqlProvisionerMemoryTest("testFullSyncMemory"));
  }

  /**
   * @param name
   */
  public SqlProvisionerMemoryTest(String name) {
    super(name);
  }

  @Override
  public String defaultConfigId() {
    return "sqlProvTest";
  }

  /**
   * number of groups
   */
  private static final int GROUP_COUNT = Integer.getInteger("provisioningMemoryTest.groupCount", 1000);

  /**
   * members in each group
   */
  private static final int MEMBERS_PER_GROUP = Integer.getInteger("provisioningMemoryTest.membersPerGroup", 1000);

  /**
   * number of distinct members, the members of each group are a window of these
   */
  private static final int DISTINCT_MEMBERS = Integer.getInteger("provisioningMemoryTest.distinctMembers", 100000);

  /**
   * step label to write a class histogram at, or none
   */
  private static final String HISTOGRAM_AT = System.getProperty("provisioningMemoryTest.histogramAt", "AfterCompare");

  /**
   * rows per batch insert
   */
  private static final int BATCH_SIZE = 10000;

  /**
   * steps in the order they run, the extra ones are added by the test provisioner
   */
  private static final List<String> STEP_LABELS = GrouperUtil.toList("Start", "AfterSyncGroups", "AfterSyncEntities",
      "AfterSyncMships", "AfterTargetData", "AfterGrouperEntities", "AfterGrouperMships", "AfterFixSyncObjects",
      "AfterRetrieveAllData", "AfterTranslateMships", "AfterIndexMships", "AfterCompare");

  /**
   * which full sync is running, for the histogram file name
   */
  private static int currentRun = 0;

  /**
   * grouper session
   */
  private GrouperSession grouperSession = null;

  @Override
  protected void setUp() {
    super.setUp();
    this.grouperSession = GrouperSession.startRootSession();

    new SqlProvisionerTest().ensureTableSyncTables();
    for (String table : new String[] {"testgrouper_prov_mship2", "testgrouper_prov_group", "testgrouper_prov_entity"}) {
      new GcDbAccess().sql("delete from " + table).executeSql();
    }
  }

  @Override
  protected void tearDown() {
    GrouperSession.stopQuietly(this.grouperSession);
    super.tearDown();
  }

  /**
   * record the heap at a step like the provisioner does, and write a class histogram if this is the step for it
   * @param grouperProvisioner
   * @param label
   */
  private static void memoryCheckpoint(GrouperProvisioner grouperProvisioner, String label) {
    grouperProvisioner.retrieveGrouperProvisioningLogic().logMemory(label);
    if (label.equals(HISTOGRAM_AT)) {
      writeClassHistogram(label);
    }
  }

  /**
   * write a class histogram of live objects (this does a full garbage collection) to the temp dir and print the top
   * @param label
   */
  private static void writeClassHistogram(String label) {
    try {
      ObjectName diagnosticCommand = new ObjectName("com.sun.management:type=DiagnosticCommand");
      String histogram = (String)ManagementFactory.getPlatformMBeanServer().invoke(diagnosticCommand, "gcClassHistogram",
          new Object[] {new String[0]}, new String[] {String[].class.getName()});
      File file = new File(System.getProperty("java.io.tmpdir"), "provisioningMemoryTest_run" + currentRun + "_" + label + ".txt");
      GrouperUtil.saveStringIntoFile(file, histogram);
      System.out.println("Class histogram at " + label + " (run " + currentRun + "): " + file.getAbsolutePath());
      String[] lines = GrouperUtil.splitTrim(histogram, "\n");
      for (int i = 0; i < Math.min(35, lines.length); i++) {
        System.out.println(lines[i]);
      }
    } catch (Exception e) {
      System.out.println("Could not write class histogram: " + e);
    }
  }

  /**
   * SQL provisioner that records the heap after translating, indexing and comparing memberships
   */
  public static class MemoryCheckpointSqlProvisioner extends SqlProvisioner {

    @Override
    protected Class<? extends GrouperProvisioningTranslator> grouperTranslatorClass() {
      return MemoryCheckpointTranslator.class;
    }

    @Override
    protected Class<? extends GrouperProvisioningMatchingIdIndex> grouperProvisioningMatchingIdIndexClass() {
      return MemoryCheckpointMatchingIdIndex.class;
    }

    @Override
    protected Class<? extends GrouperProvisioningCompare> grouperProvisioningCompareClass() {
      return MemoryCheckpointCompare.class;
    }
  }

  /**
   * records the heap after translating memberships
   */
  public static class MemoryCheckpointTranslator extends GrouperProvisioningTranslator {

    @Override
    public List<ProvisioningMembership> translateGrouperToTargetMemberships(
        List<ProvisioningMembership> grouperProvisioningMemberships, boolean includeDelete) {
      List<ProvisioningMembership> result = super.translateGrouperToTargetMemberships(grouperProvisioningMemberships, includeDelete);
      memoryCheckpoint(this.getGrouperProvisioner(), "AfterTranslateMships");
      return result;
    }
  }

  /**
   * records the heap after indexing (matching) memberships
   */
  public static class MemoryCheckpointMatchingIdIndex extends GrouperProvisioningMatchingIdIndex {

    @Override
    public void indexMatchingIdMemberships(List<ProvisioningMembership> useTheseTargetProvisioningMemberships) {
      super.indexMatchingIdMemberships(useTheseTargetProvisioningMemberships);
      memoryCheckpoint(this.getGrouperProvisioner(), "AfterIndexMships");
    }
  }

  /**
   * records the heap after comparing
   */
  public static class MemoryCheckpointCompare extends GrouperProvisioningCompare {

    @Override
    public void compareTargetObjects() {
      super.compareTargetObjects();
      memoryCheckpoint(this.getGrouperProvisioner(), "AfterCompare");
    }
  }

  /**
   * groups, entities and memberships matched on uuid.  No translation scripts that need a subject, since the
   * members are not real subjects, and no verbose object logging
   */
  private static void configureProvisioner() {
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
        // uuid (create only), group_uuid from groupAttributeValueCache0, entity_uuid from entityAttributeValueCache0
        .assignMembershipAttributeCount(3)
        .addExtraConfig("class", MemoryCheckpointSqlProvisioner.class.getName())
        .addExtraConfig("logAllObjectsVerbose", "false")

        .addExtraConfig("operateOnGrouperGroups", "true")
        .addExtraConfig("insertGroups", "true")
        .addExtraConfig("selectGroups", "true")
        .addExtraConfig("updateGroups", "true")
        .addExtraConfig("numberOfGroupAttributes", "2")
        .addExtraConfig("targetGroupAttribute.0.name", "uuid")
        .addExtraConfig("targetGroupAttribute.0.translateExpressionType", "grouperProvisioningGroupField")
        .addExtraConfig("targetGroupAttribute.0.translateFromGrouperProvisioningGroupField", "id")
        .addExtraConfig("targetGroupAttribute.1.name", "name")
        .addExtraConfig("targetGroupAttribute.1.translateExpressionType", "grouperProvisioningGroupField")
        .addExtraConfig("targetGroupAttribute.1.translateFromGrouperProvisioningGroupField", "name")
        .addExtraConfig("groupMatchingAttributeCount", "1")
        .addExtraConfig("groupMatchingAttribute0name", "uuid")
        .addExtraConfig("groupAttributeValueCacheHas", "true")
        .addExtraConfig("groupAttributeValueCache0has", "true")
        .addExtraConfig("groupAttributeValueCache0source", "grouper")
        .addExtraConfig("groupAttributeValueCache0type", "groupAttribute")
        .addExtraConfig("groupAttributeValueCache0groupAttribute", "uuid")

        .addExtraConfig("operateOnGrouperEntities", "true")
        .addExtraConfig("makeChangesToEntities", "true")
        .addExtraConfig("selectEntities", "true")
        .addExtraConfig("selectAllEntities", "true")
        .addExtraConfig("numberOfEntityAttributes", "2")
        .addExtraConfig("targetEntityAttribute.0.name", "uuid")
        .addExtraConfig("targetEntityAttribute.0.translateExpressionType", "grouperProvisioningEntityField")
        .addExtraConfig("targetEntityAttribute.0.translateFromGrouperProvisioningEntityField", "id")
        .addExtraConfig("targetEntityAttribute.1.name", "subject_id_or_identifier")
        .addExtraConfig("targetEntityAttribute.1.translateExpressionType", "grouperProvisioningEntityField")
        .addExtraConfig("targetEntityAttribute.1.translateFromGrouperProvisioningEntityField", "subjectId")
        .addExtraConfig("entityMatchingAttributeCount", "1")
        .addExtraConfig("entityMatchingAttribute0name", "uuid")
        .addExtraConfig("entityAttributeValueCacheHas", "true")
        .addExtraConfig("entityAttributeValueCache0has", "true")
        .addExtraConfig("entityAttributeValueCache0source", "grouper")
        .addExtraConfig("entityAttributeValueCache0type", "entityAttribute")
        .addExtraConfig("entityAttributeValueCache0entityAttribute", "uuid"));
  }

  /**
   * mark the "test" folder provisionable to sqlProvTest
   */
  private void provisionTestFolder() {
    Stem stem = new StemSave(this.grouperSession).assignName("test").save();
    GrouperProvisioningAttributeValue attributeValue = new GrouperProvisioningAttributeValue();
    attributeValue.setDirectAssignment(true);
    attributeValue.setDoProvision("sqlProvTest");
    attributeValue.setTargetName("sqlProvTest");
    attributeValue.setStemScopeString("sub");
    GrouperProvisioningService.saveOrUpdateProvisioningAttributes(attributeValue, stem);
  }

  /**
   * @param values
   * @return a list of bind variables
   */
  private static List<Object> bindVars(Object... values) {
    return new ArrayList<Object>(Arrays.asList(values));
  }

  /**
   * insert a batch if it is full or this is the last row
   * @param sql
   * @param batchBindVars
   * @param lastRow
   */
  private static void insertBatchIfReady(String sql, List<List<Object>> batchBindVars, boolean lastRow) {
    if (batchBindVars.size() >= BATCH_SIZE || (lastRow && batchBindVars.size() > 0)) {
      new GcDbAccess().sql(sql).batchBindVars(batchBindVars).executeBatchSql();
      batchBindVars.clear();
    }
  }

  /**
   * create the groups, members and memberships
   */
  private void seedGrouperData() {

    long start = System.currentTimeMillis();
    for (int g = 0; g < GROUP_COUNT; g++) {
      new GroupSave(this.grouperSession).assignName(groupName(g)).save();
      if ((g + 1) % 100 == 0) {
        System.out.println("Created " + (g + 1) + " of " + GROUP_COUNT + " groups");
      }
    }

    // the group add change log entries create the sql cache group rows
    GrouperLoader.runOnceByJobName(this.grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");

    Map<String, Long> groupNameToSqlCacheGroupInternalId = new HashMap<String, Long>();
    List<Object[]> rows = new GcDbAccess().sql("select gg.name, gscg.internal_id from grouper_groups gg, grouper_sql_cache_group gscg "
        + "where gscg.group_internal_id = gg.internal_id and gscg.field_internal_id = ? and gg.name like 'test:perfGroup%'")
        .addBindVar(Group.getDefaultList().getInternalId()).selectList(Object[].class);
    for (Object[] row : rows) {
      groupNameToSqlCacheGroupInternalId.put((String)row[0], GrouperUtil.longValue(row[1]));
    }
    assertEquals("sql cache group rows for the groups", GROUP_COUNT, groupNameToSqlCacheGroupInternalId.size());

    long[] sqlCacheGroupInternalIds = new long[GROUP_COUNT];
    for (int g = 0; g < GROUP_COUNT; g++) {
      sqlCacheGroupInternalIds[g] = groupNameToSqlCacheGroupInternalId.get(groupName(g));
    }
    System.out.println("Created " + GROUP_COUNT + " groups in " + (System.currentTimeMillis() - start) / 1000 + "s");

    start = System.currentTimeMillis();
    List<Long> idIndexes = TableIndex.reserveIds(TableIndexType.member, DISTINCT_MEMBERS);
    List<Long> internalIds = TableIndex.reserveIds(TableIndexType.memberInternalId, DISTINCT_MEMBERS);
    long[] memberInternalIds = new long[DISTINCT_MEMBERS];

    String insertMemberSql = "insert into grouper_members (id, subject_id, subject_source, subject_type, hibernate_version_number, "
        + "subject_identifier0, id_index, internal_id, name, description, subject_resolution_deleted, subject_resolution_resolvable, "
        + "subject_resolution_eligible) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    List<List<Object>> batchBindVars = new ArrayList<List<Object>>();
    for (int i = 0; i < DISTINCT_MEMBERS; i++) {
      String subjectId = "perf.subject." + i;
      memberInternalIds[i] = internalIds.get(i);
      batchBindVars.add(bindVars(GrouperUuid.getUuid(), subjectId, "jdbc", "person", 0L, subjectId, idIndexes.get(i),
          internalIds.get(i), "Perf Subject " + i, "Perf Subject " + i, "F", "T", "T"));
      insertBatchIfReady(insertMemberSql, batchBindVars, i == DISTINCT_MEMBERS - 1);
    }
    System.out.println("Inserted " + DISTINCT_MEMBERS + " members in " + (System.currentTimeMillis() - start) / 1000 + "s");

    start = System.currentTimeMillis();
    String insertMembershipSql = "insert into grouper_sql_cache_mship (sql_cache_group_internal_id, member_internal_id, "
        + "flattened_add_timestamp) values (?, ?, ?)";
    long flattenedAddMicros = System.currentTimeMillis() * 1000;
    for (int g = 0; g < GROUP_COUNT; g++) {
      for (int j = 0; j < MEMBERS_PER_GROUP; j++) {
        int memberIndex = (int)(((long)g * MEMBERS_PER_GROUP + j) % DISTINCT_MEMBERS);
        batchBindVars.add(bindVars(sqlCacheGroupInternalIds[g], memberInternalIds[memberIndex], flattenedAddMicros));
        insertBatchIfReady(insertMembershipSql, batchBindVars, g == GROUP_COUNT - 1 && j == MEMBERS_PER_GROUP - 1);
      }
      if ((g + 1) % 100 == 0) {
        System.out.println("Inserted memberships for " + (g + 1) + " of " + GROUP_COUNT + " groups");
      }
    }
    System.out.println("Inserted " + membershipCount() + " memberships in " + (System.currentTimeMillis() - start) / 1000 + "s");
  }

  /**
   * @param g
   * @return the name of group number g
   */
  private static String groupName(int g) {
    return "test:perfGroup" + String.format("%05d", g);
  }

  /**
   * @return number of memberships
   */
  private static long membershipCount() {
    return (long)GROUP_COUNT * MEMBERS_PER_GROUP;
  }

  /**
   * @return number of distinct members in at least one group
   */
  private static long entityCount() {
    return Math.min(DISTINCT_MEMBERS, membershipCount());
  }

  /**
   * @param table
   * @return row count
   */
  private static long count(String table) {
    return GrouperUtil.longValue(new GcDbAccess().sql("select count(1) from " + table).select(Long.class));
  }

  /**
   * run a full sync and print the heap at each step
   * @param run 1 or 2
   * @return the output
   */
  private GrouperProvisioningOutput fullSyncAndReport(int run) {
    currentRun = run;
    long start = System.currentTimeMillis();
    GrouperProvisioningOutput output = fullProvision();
    long millis = System.currentTimeMillis() - start;

    Map<String, Object> debugMap = GrouperProvisioner.retrieveInternalLastProvisioner().getDebugMap();

    StringBuilder report = new StringBuilder();
    report.append("\n==== Full sync run ").append(run).append(": ").append(GROUP_COUNT).append(" groups, ")
      .append(entityCount()).append(" entities, ").append(membershipCount()).append(" memberships, ")
      .append(millis / 1000).append("s, heapMax ").append(Runtime.getRuntime().maxMemory() / (1024 * 1024)).append(" MB ====\n");
    report.append("inserts ").append(output.getInsert()).append(", updates ").append(output.getUpdate())
      .append(", deletes ").append(output.getDelete()).append(", errors ").append(output.getRecordsWithErrors()).append("\n");
    report.append(String.format("%-22s %14s %14s %16s %18s%n", "step", "heapUsedMb", "afterGcMb", "deltaFromStartMb", "deltaBytesPerMship"));

    Long startBytes = (Long)debugMap.get("memoryStartBytes");
    for (String label : STEP_LABELS) {
      Object heapUsedMb = debugMap.get("heapUsed" + label + "Mb");
      Long bytes = (Long)debugMap.get("memory" + label + "Bytes");
      if (heapUsedMb == null && bytes == null) {
        continue;
      }
      String afterGcMb = bytes == null ? "" : Long.toString(bytes / (1024 * 1024));
      String deltaMb = bytes == null || startBytes == null ? "" : Long.toString((bytes - startBytes) / (1024 * 1024));
      String deltaPerMship = bytes == null || startBytes == null ? "" : Long.toString((bytes - startBytes) / membershipCount());
      report.append(String.format("%-22s %14s %14s %16s %18s%n", label, heapUsedMb == null ? "" : heapUsedMb, afterGcMb, deltaMb, deltaPerMship));
    }
    System.out.println(report);
    return output;
  }

  /**
   * seed Grouper, run a full sync that inserts everything, then a full sync that finds nothing to change, and print
   * the heap at each step of both
   */
  public void testFullSyncMemory() {
    assertTrue("membersPerGroup must not be more than distinctMembers", MEMBERS_PER_GROUP <= DISTINCT_MEMBERS);

    configureProvisioner();
    provisionTestFolder();
    seedGrouperData();

    fullSyncInsertsEverything();
    fullSyncNothingChanged();
  }

  /**
   * run 1: everything is inserted.  The output refers to the provisioner and all its data, so it is only kept in this
   * method, and run 2 is not measured with run 1 still in memory
   */
  private void fullSyncInsertsEverything() {
    GrouperProvisioningOutput output = fullSyncAndReport(1);
    assertEquals(0, output.getRecordsWithErrors());
    assertEquals(GROUP_COUNT, count("testgrouper_prov_group"));
    assertEquals(entityCount(), count("testgrouper_prov_entity"));
    assertEquals(membershipCount(), count("testgrouper_prov_mship2"));
  }

  /**
   * run 2: nothing changed
   */
  private void fullSyncNothingChanged() {
    GrouperProvisioningOutput output = fullSyncAndReport(2);
    assertEquals(0, output.getRecordsWithErrors());
    assertEquals(0, output.getInsert());
    assertEquals(0, output.getDelete());
    assertEquals(membershipCount(), count("testgrouper_prov_mship2"));
  }

}
