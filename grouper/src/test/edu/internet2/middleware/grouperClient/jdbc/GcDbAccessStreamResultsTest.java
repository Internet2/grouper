package edu.internet2.middleware.grouperClient.jdbc;

import java.sql.ResultSet;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

import edu.internet2.middleware.grouper.ddl.DdlUtilsChangeDatabase;
import edu.internet2.middleware.grouper.ddl.DdlVersionBean;
import edu.internet2.middleware.grouper.ddl.GrouperDdlUtils;
import edu.internet2.middleware.grouper.ddl.GrouperTestDdl;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.Database;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.Table;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import junit.textui.TestRunner;

/**
 * GRP-7701: GcDbAccess.streamResults() runs a select with autocommit off on Postgres so the driver reads the rows in
 * batches of the fetch size instead of buffering the whole result.  Only on a connection the call opens, and the
 * connection is put back to autocommit afterwards.  Uses its own test table with more rows than the fetch size of 1000.
 * The tests of the rows read run on all databases, the tests of autocommit only on Postgres.
 */
public class GcDbAccessStreamResultsTest extends GrouperTest {

  /**
   * test table: id, a value, and a group name to filter on
   */
  private static final String TABLE_NAME = "testgrouper_stream_results";

  /**
   * number of rows in the test table, more than two fetches of 1000
   */
  private static final int ROW_COUNT = 2500;

  /**
   * row of the test table
   */
  @GcPersistableClass(tableName=TABLE_NAME, defaultFieldPersist=GcPersist.doPersist)
  public static class StreamRow {

    /** primary key */
    @GcPersistableField(primaryKey=true, primaryKeyManuallyAssigned=true)
    private String id;

    /** some data */
    private String theValue;

    /** group1 or group2 */
    private String groupName;

    /** */
    public StreamRow() {
    }
  }

  /**
   * run from the IDE
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GcDbAccessStreamResultsTest("testStreamResultsReadsAllRowsWithAutoCommitOff"));
  }

  /**
   * @param name
   */
  public GcDbAccessStreamResultsTest(String name) {
    super(name);
  }

  /**
   * @param i
   * @return the id of row i, padded so ids sort in row order
   */
  private static String id(int i) {
    return "id" + String.format("%04d", i);
  }

  /**
   * @param i
   * @return the group name of row i, half the rows in each
   */
  private static String groupName(int i) {
    return i % 2 == 0 ? "group2" : "group1";
  }

  /**
   * create the test table if needed and fill it
   */
  @Override
  public void setUp() {
    super.setUp();
    try {
      new GcDbAccess().sql("select count(*) from " + TABLE_NAME).select(int.class);
    } catch (Exception e) {
      GrouperDdlUtils.changeDatabase(GrouperTestDdl.V1.getObjectName(), new DdlUtilsChangeDatabase() {
        public void changeDatabase(DdlVersionBean ddlVersionBean) {
          Database database = ddlVersionBean.getDatabase();
          Table table = GrouperDdlUtils.ddlutilsFindOrCreateTable(database, TABLE_NAME);
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(table, "id", Types.VARCHAR, "40", true, true);
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(table, "the_value", Types.VARCHAR, "100", false, false);
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(table, "group_name", Types.VARCHAR, "40", false, false);
        }
      });
    }
    new GcDbAccess().sql("delete from " + TABLE_NAME).executeSql();

    List<List<Object>> batchBindVars = new ArrayList<List<Object>>();
    for (int i = 1; i <= ROW_COUNT; i++) {
      List<Object> bindVars = new ArrayList<Object>();
      bindVars.add(id(i));
      bindVars.add("value" + i);
      bindVars.add(groupName(i));
      batchBindVars.add(bindVars);
    }
    new GcDbAccess().sql("insert into " + TABLE_NAME + " (id, the_value, group_name) values (?, ?, ?)")
        .batchBindVars(batchBindVars).executeBatchSql();
  }

  /**
   * reads the rows and returns the autocommit of the connection while reading, and the number of rows
   */
  private static class AutoCommitAndCountCallback extends GcResultSetCallback<Object[]> {

    @Override
    public Object[] callback(ResultSet resultSet) throws Exception {
      boolean autoCommit = resultSet.getStatement().getConnection().getAutoCommit();
      int count = 0;
      while (resultSet.next()) {
        count++;
      }
      return new Object[] {autoCommit, count};
    }
  }

  /**
   * @param streamResults
   * @return autocommit while reading the test table, and the number of rows
   */
  private static Object[] autoCommitAndCount(boolean streamResults) {
    return new GcDbAccess().sql("select id from " + TABLE_NAME).streamResults(streamResults)
        .callbackResultSet(new AutoCommitAndCountCallback());
  }

  /**
   * @param streamResults
   * @return the rows of the test table as id|value|group
   */
  private static List<String> selectListRows(boolean streamResults) {
    List<Object[]> rows = new GcDbAccess().sql("select id, the_value, group_name from " + TABLE_NAME + " order by id")
        .streamResults(streamResults).selectList(Object[].class);
    List<String> result = new ArrayList<String>();
    for (Object[] row : rows) {
      result.add(row[0] + "|" + row[1] + "|" + row[2]);
    }
    return result;
  }

  /**
   * selectList returns the same rows with and without streamResults, like the SQL provisioner target memberships
   */
  public void testSelectListSameRowsWithAndWithoutStreamResults() {
    List<String> streamed = selectListRows(true);
    assertEquals(ROW_COUNT, streamed.size());
    assertEquals(id(1) + "|value1|group1", streamed.get(0));
    assertEquals(id(ROW_COUNT) + "|value" + ROW_COUNT + "|" + groupName(ROW_COUNT), streamed.get(ROW_COUNT - 1));
    assertEquals(selectListRows(false), streamed);
  }

  /**
   * callbackEntity with a bind variable gets every matching row when streamed, like the sync memberships
   */
  public void testCallbackEntityWithBindVarStreamResults() {
    final List<StreamRow> streamRows = new ArrayList<StreamRow>();
    new GcDbAccess().sql("select * from " + TABLE_NAME + " where group_name = ? order by id").addBindVar("group1")
        .streamResults(true).callbackEntity(StreamRow.class, new GcEntityCallback<StreamRow>() {

          @Override
          public boolean callback(StreamRow streamRow) throws Exception {
            streamRows.add(streamRow);
            return true;
          }
        });

    assertEquals(ROW_COUNT / 2, streamRows.size());
    for (int j = 0; j < streamRows.size(); j++) {
      int i = j * 2 + 1;
      StreamRow streamRow = streamRows.get(j);
      assertEquals(id(i), streamRow.id);
      assertEquals("value" + i, streamRow.theValue);
      assertEquals("group1", streamRow.groupName);
    }
  }

  /**
   * streamed select reads all rows with autocommit off, and the next select has autocommit on
   */
  public void testStreamResultsReadsAllRowsWithAutoCommitOff() {
    if (!GrouperDdlUtils.isPostgres()) {
      return;
    }
    Object[] autoCommitAndCount = autoCommitAndCount(true);
    assertEquals(Boolean.FALSE, autoCommitAndCount[0]);
    assertEquals(ROW_COUNT, autoCommitAndCount[1]);

    assertEquals(Boolean.TRUE, autoCommitAndCount(false)[0]);
  }

  /**
   * without streamResults autocommit stays on (and the postgres driver buffers the whole result)
   */
  public void testWithoutStreamResultsAutoCommitStaysOn() {
    if (!GrouperDdlUtils.isPostgres()) {
      return;
    }
    Object[] autoCommitAndCount = autoCommitAndCount(false);
    assertEquals(Boolean.TRUE, autoCommitAndCount[0]);
    assertEquals(ROW_COUNT, autoCommitAndCount[1]);
  }

  /**
   * if the thread already has a connection for the connection name, it is not changed and the result is buffered
   */
  public void testStreamResultsSkippedOnSharedConnection() {
    if (!GrouperDdlUtils.isPostgres()) {
      return;
    }
    Object[] innerAutoCommitAndCount = new GcDbAccess().sql("select count(*) from " + TABLE_NAME)
        .callbackResultSet(new GcResultSetCallback<Object[]>() {

          @Override
          public Object[] callback(ResultSet resultSet) throws Exception {
            return autoCommitAndCount(true);
          }
        });
    assertEquals(Boolean.TRUE, innerAutoCommitAndCount[0]);
    assertEquals(ROW_COUNT, innerAutoCommitAndCount[1]);
  }

  /**
   * if the callback fails the error is thrown and the next select has autocommit on
   */
  public void testStreamResultsCallbackErrorRestoresAutoCommit() {
    if (!GrouperDdlUtils.isPostgres()) {
      return;
    }
    try {
      new GcDbAccess().sql("select id from " + TABLE_NAME).streamResults(true)
          .callbackResultSet(new GcResultSetCallback<Object>() {

            @Override
            public Object callback(ResultSet resultSet) throws Exception {
              resultSet.next();
              throw new RuntimeException("testStreamResultsCallbackError");
            }
          });
      fail("should throw");
    } catch (RuntimeException re) {
      assertTrue(re.getCause() != null && "testStreamResultsCallbackError".equals(re.getCause().getMessage()));
    }

    assertEquals(Boolean.TRUE, autoCommitAndCount(false)[0]);
  }

}
