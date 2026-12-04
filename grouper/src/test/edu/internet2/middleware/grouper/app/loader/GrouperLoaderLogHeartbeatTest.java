package edu.internet2.middleware.grouper.app.loader;

import java.sql.Timestamp;
import java.util.List;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.app.loader.db.Hib3GrouperLoaderLog;
import edu.internet2.middleware.grouper.changeLog.ChangeLogConsumerBase;
import edu.internet2.middleware.grouper.changeLog.ChangeLogEntry;
import edu.internet2.middleware.grouper.changeLog.ChangeLogHelper;
import edu.internet2.middleware.grouper.changeLog.ChangeLogProcessorMetadata;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import junit.textui.TestRunner;

/**
 * GRP-7640: a long running change log job keeps its overall grouper_loader_log row fresh so a second run cannot claim it
 */
public class GrouperLoaderLogHeartbeatTest extends GrouperTest {

  /**
   * change log consumer used by this test
   */
  private static final String CONSUMER_NAME = "loaderLogHeartbeatTest";

  /**
   * job name of the change log consumer
   */
  private static final String JOB_NAME = GrouperLoaderType.GROUPER_CHANGE_LOG_CONSUMER_PREFIX + CONSUMER_NAME;

  /**
   * quartz scheduler name for the simulated quartz rows, so a real scheduler in this jvm ignores them
   */
  private static final String SCHED_NAME = "grouperLoaderLogHeartbeatTest";

  /**
   * quartz instance (daemon node) that is running the second (claiming) run
   */
  private static final String INSTANCE_NAME = "loaderLogHeartbeatTestNodeB";

  /**
   * quartz trigger for the job
   */
  private static final String TRIGGER_NAME = "loaderLogHeartbeatTestTrigger";

  /**
   * loader.assumeJobKilledIfNoUpdateInSecondsV2 for this test, so the heartbeat runs every second
   */
  private static final int ASSUME_JOB_KILLED_SECONDS = 4;

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GrouperLoaderLogHeartbeatTest("testLongRunningChangeLogJobCannotBeClaimedTwice"));
  }

  /**
   * @param name
   */
  public GrouperLoaderLogHeartbeatTest(String name) {
    super(name);
  }

  /**
   * consumer that processes whatever is in the change log and does nothing with it
   */
  public static class HeartbeatTestChangeLogConsumer extends ChangeLogConsumerBase {

    /**
     * @see ChangeLogConsumerBase#processChangeLogEntries(List, ChangeLogProcessorMetadata)
     */
    @Override
    public long processChangeLogEntries(List<ChangeLogEntry> changeLogEntryList,
        ChangeLogProcessorMetadata changeLogProcessorMetadata) {
      if (changeLogEntryList.size() == 0) {
        return -1;
      }
      return changeLogEntryList.get(changeLogEntryList.size() - 1).getSequenceNumber();
    }
  }

  /**
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#setUp()
   */
  @Override
  protected void setUp() {
    super.setUp();
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.assumeJobKilledIfNoUpdateInSecondsV2", "" + ASSUME_JOB_KILLED_SECONDS);
    deleteTestRows();
  }

  /**
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#tearDown()
   */
  @Override
  protected void tearDown() {
    deleteTestRows();
    super.tearDown();
  }

  /**
   * 
   */
  public void testHeartbeatIntervalMillis() {
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.assumeJobKilledIfNoUpdateInSecondsV2", "20");
    assertEquals(5000L, GrouperLoaderLogHeartbeat.heartbeatIntervalMillis());

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.assumeJobKilledIfNoUpdateInSecondsV2", "50");
    assertEquals(12500L, GrouperLoaderLogHeartbeat.heartbeatIntervalMillis());

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.assumeJobKilledIfNoUpdateInSecondsV2", "2");
    assertEquals(1000L, GrouperLoaderLogHeartbeat.heartbeatIntervalMillis());
  }

  /**
   * the heartbeat only touches last_updated of a row that is still running
   */
  public void testRefreshOnlyWhileRunning() {
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = new Hib3GrouperLoaderLog();
    hib3GrouperLoaderLog.setJobName(JOB_NAME);
    hib3GrouperLoaderLog.setHost(GrouperUtil.hostname());
    hib3GrouperLoaderLog.setStartedTime(new Timestamp(System.currentTimeMillis()));
    hib3GrouperLoaderLog.setStatus(GrouperLoaderStatus.STARTED.name());
    hib3GrouperLoaderLog.store();

    makeLastUpdatedStale(hib3GrouperLoaderLog.getId());
    assertFalse(isLastUpdatedFresh(hib3GrouperLoaderLog.getId()));

    assertEquals(1, GrouperLoaderLogHeartbeat.refreshLastUpdated(hib3GrouperLoaderLog.getId()));
    assertTrue(isLastUpdatedFresh(hib3GrouperLoaderLog.getId()));

    // e.g. the scheduler check daemon marked it as an error, dont touch it
    new GcDbAccess().sql("update grouper_loader_log set status = 'ERROR' where id = ?").addBindVar(hib3GrouperLoaderLog.getId()).executeSql();
    makeLastUpdatedStale(hib3GrouperLoaderLog.getId());

    assertEquals(0, GrouperLoaderLogHeartbeat.refreshLastUpdated(hib3GrouperLoaderLog.getId()));
    assertFalse(isLastUpdatedFresh(hib3GrouperLoaderLog.getId()));
    assertEquals("ERROR", new GcDbAccess().sql("select status from grouper_loader_log where id = ?")
        .addBindVar(hib3GrouperLoaderLog.getId()).select(String.class));
  }

  /**
   * Without the heartbeat: once the running job's row is older than loader.assumeJobKilledIfNoUpdateInSecondsV2,
   * a second run can claim the job even though Quartz shows it executing.  This also shows the simulated quartz rows
   * are not what stops the claim in testLongRunningChangeLogJobCannotBeClaimedTwice
   */
  public void testStaleRowCanBeClaimed() {
    Hib3GrouperLoaderLog firstRun = new Hib3GrouperLoaderLog();
    assertTrue(GrouperLoader.claimJobIfNotRunning(JOB_NAME, firstRun));

    insertQuartzRowsForClaimingRun();

    assertTrue(GrouperLoader.isJobRunning(JOB_NAME, true));

    makeLastUpdatedStale(firstRun.getId());

    assertFalse(GrouperLoader.isJobRunning(JOB_NAME, true));
    Hib3GrouperLoaderLog secondRun = new Hib3GrouperLoaderLog();
    assertTrue(GrouperLoader.claimJobIfNotRunning(JOB_NAME, secondRun));
  }

  /**
   * Start a long running change log consumer, wait well past loader.assumeJobKilledIfNoUpdateInSecondsV2, and simulate
   * a second run after Quartz cluster recovery (the first run's fired trigger was deleted, only the second run's
   * executing fired trigger is left).  The second run must not be able to claim the job.
   * @throws Exception
   */
  public void testLongRunningChangeLogJobCannotBeClaimedTwice() throws Exception {

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("changeLog.consumer." + CONSUMER_NAME + ".class", HeartbeatTestChangeLogConsumer.class.getName());
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("changeLog.consumer." + CONSUMER_NAME + ".longRunning", "true");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("changeLog.consumer." + CONSUMER_NAME + ".longRunningRuntimeSeconds", "12");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("changeLog.consumer." + CONSUMER_NAME + ".longRunningSleepInBetweenMillis", "200");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("changeLog.consumer." + CONSUMER_NAME + ".longRunningNewLoaderLogIntervalSeconds", "60");

    final Hib3GrouperLoaderLog firstRun = new Hib3GrouperLoaderLog();
    assertTrue(GrouperLoader.claimJobIfNotRunning(JOB_NAME, firstRun));

    final RuntimeException[] jobException = new RuntimeException[1];
    Thread jobThread = new Thread(new Runnable() {

      @Override
      public void run() {
        GrouperSession grouperSession = GrouperSession.startRootSession();
        try {
          ChangeLogHelper.processRecordsWrapper(firstRun);
        } catch (RuntimeException re) {
          jobException[0] = re;
        } finally {
          GrouperSession.stopQuietly(grouperSession);
        }
      }
    });
    jobThread.start();

    try {
      GrouperUtil.sleep(ASSUME_JOB_KILLED_SECONDS * 1000L * 2 + 1000L);

      assertTrue("job should still be looping", jobThread.isAlive());

      insertQuartzRowsForClaimingRun();

      assertTrue("overall row should be kept fresh while the job loops", isLastUpdatedFresh(firstRun.getId()));
      assertTrue(GrouperLoader.isJobRunning(JOB_NAME, true));

      Hib3GrouperLoaderLog secondRun = new Hib3GrouperLoaderLog();
      assertFalse("second run should not claim a running job", GrouperLoader.claimJobIfNotRunning(JOB_NAME, secondRun));
      assertNull(secondRun.getId());
    } finally {
      jobThread.join(60000);
    }

    assertFalse(jobThread.isAlive());
    if (jobException[0] != null) {
      throw jobException[0];
    }
    assertEquals(GrouperLoaderStatus.SUCCESS.name(), firstRun.getStatus());

    // the heartbeat thread ends with the job
    for (Thread thread : Thread.getAllStackTraces().keySet()) {
      if (thread.isAlive() && ("grouperLoaderLogHeartbeat_" + JOB_NAME).equals(thread.getName())) {
        fail("heartbeat thread should have stopped");
      }
    }
  }

  /**
   * @param loaderLogId
   * @return true if last_updated is within loader.assumeJobKilledIfNoUpdateInSecondsV2
   */
  private static boolean isLastUpdatedFresh(String loaderLogId) {
    int count = new GcDbAccess().sql("select count(1) from grouper_loader_log where id = ? and last_updated > ?")
        .addBindVar(loaderLogId)
        .addBindVar(new Timestamp(System.currentTimeMillis() - ASSUME_JOB_KILLED_SECONDS * 1000L))
        .select(int.class);
    return count > 0;
  }

  /**
   * @param loaderLogId
   */
  private static void makeLastUpdatedStale(String loaderLogId) {
    new GcDbAccess().sql("update grouper_loader_log set last_updated = ? where id = ?")
        .addBindVar(new Timestamp(System.currentTimeMillis() - (ASSUME_JOB_KILLED_SECONDS + 10) * 1000L))
        .addBindVar(loaderLogId)
        .executeSql();
  }

  /**
   * quartz rows as they are after cluster recovery released the job to another node: the job and trigger,
   * the claiming run's executing fired trigger, and its live scheduler.  The first run's fired trigger is gone
   */
  private static void insertQuartzRowsForClaimingRun() {
    long now = System.currentTimeMillis();

    new GcDbAccess().sql("insert into grouper_QZ_JOB_DETAILS (sched_name, job_name, job_group, job_class_name, is_durable, "
        + "is_nonconcurrent, is_update_data, requests_recovery) values (?, ?, ?, ?, ?, ?, ?, ?)")
        .addBindVar(SCHED_NAME).addBindVar(JOB_NAME).addBindVar("DEFAULT").addBindVar(GrouperLoaderJob.class.getName())
        .addBindVar(Boolean.TRUE).addBindVar(Boolean.TRUE).addBindVar(Boolean.TRUE).addBindVar(Boolean.FALSE)
        .executeSql();

    new GcDbAccess().sql("insert into grouper_QZ_TRIGGERS (sched_name, trigger_name, trigger_group, job_name, job_group, "
        + "priority, trigger_state, trigger_type, start_time) values (?, ?, ?, ?, ?, ?, ?, ?, ?)")
        .addBindVar(SCHED_NAME).addBindVar(TRIGGER_NAME).addBindVar("DEFAULT").addBindVar(JOB_NAME).addBindVar("DEFAULT")
        .addBindVar(5L).addBindVar("BLOCKED").addBindVar("SIMPLE").addBindVar(now)
        .executeSql();

    new GcDbAccess().sql("insert into grouper_QZ_FIRED_TRIGGERS (sched_name, entry_id, trigger_name, trigger_group, instance_name, "
        + "fired_time, sched_time, priority, state, job_name, job_group, is_nonconcurrent, requests_recovery) "
        + "values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")
        .addBindVar(SCHED_NAME).addBindVar(INSTANCE_NAME + now).addBindVar(TRIGGER_NAME).addBindVar("DEFAULT").addBindVar(INSTANCE_NAME)
        .addBindVar(now).addBindVar(now).addBindVar(5L).addBindVar("EXECUTING").addBindVar(JOB_NAME).addBindVar("DEFAULT")
        .addBindVar(Boolean.TRUE).addBindVar(Boolean.FALSE)
        .executeSql();

    new GcDbAccess().sql("insert into grouper_QZ_SCHEDULER_STATE (sched_name, instance_name, last_checkin_time, checkin_interval) "
        + "values (?, ?, ?, ?)")
        .addBindVar(SCHED_NAME).addBindVar(INSTANCE_NAME).addBindVar(now).addBindVar(20000L)
        .executeSql();
  }

  /**
   * 
   */
  private static void deleteTestRows() {
    new GcDbAccess().sql("delete from grouper_QZ_FIRED_TRIGGERS where sched_name = ?").addBindVar(SCHED_NAME).executeSql();
    new GcDbAccess().sql("delete from grouper_QZ_SCHEDULER_STATE where sched_name = ?").addBindVar(SCHED_NAME).executeSql();
    new GcDbAccess().sql("delete from grouper_QZ_TRIGGERS where sched_name = ?").addBindVar(SCHED_NAME).executeSql();
    new GcDbAccess().sql("delete from grouper_QZ_JOB_DETAILS where sched_name = ?").addBindVar(SCHED_NAME).executeSql();
    new GcDbAccess().sql("delete from grouper_loader_log where job_name = ? or parent_job_name = ?")
        .addBindVar(JOB_NAME).addBindVar(JOB_NAME).executeSql();
    new GcDbAccess().sql("delete from grouper_change_log_consumer where name = ?").addBindVar(CONSUMER_NAME).executeSql();
  }

}
