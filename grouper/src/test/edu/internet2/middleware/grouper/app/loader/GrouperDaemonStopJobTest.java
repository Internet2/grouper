/****
 * Copyright 2026 Internet2
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 ***/

package edu.internet2.middleware.grouper.app.loader;

import java.lang.reflect.Field;
import java.sql.Timestamp;
import java.util.Properties;

import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.Scheduler;
import org.quartz.SchedulerFactory;
import org.quartz.SimpleScheduleBuilder;
import org.quartz.Trigger;
import org.quartz.TriggerBuilder;
import org.quartz.impl.StdSchedulerFactory;

import edu.internet2.middleware.grouper.app.loader.db.Hib3GrouperLoaderLog;
import edu.internet2.middleware.grouper.cache.GrouperCacheDatabase;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.internal.util.GrouperUuid;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import junit.textui.TestRunner;

/**
 * stop a run of a daemon job, by its grouper_loader_log id
 */
public class GrouperDaemonStopJobTest extends GrouperTest {

  /**
   * other job config id of the test job
   */
  private static final String OTHER_JOB_CONFIG_ID = "junitStopJobTest";

  /**
   * quartz job name of the test job
   */
  private static final String JOB_NAME = GrouperLoaderType.OTHER_JOB.name() + "_" + OTHER_JOB_CONFIG_ID;

  /**
   *
   */
  public GrouperDaemonStopJobTest() {
  }

  /**
   * @param name
   */
  public GrouperDaemonStopJobTest(String name) {
    super(name);
  }

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GrouperDaemonStopJobTest("testStopRunningJob"));
  }

  /**
   * other job that loops at checkpoints until it is stopped, or gives up after a minute.  It catches the first stop
   * exception and keeps going, like some job code does, to show that later checkpoints in the run throw too
   */
  public static class StopJobTestOtherJob extends OtherJobBase {

    /**
     * set when the job is running
     */
    static volatile boolean started = false;

    /**
     * number of checkpoints that threw
     */
    static volatile int stopCount = 0;

    /**
     * set when the job ended, for any reason
     */
    static volatile boolean ended = false;

    @Override
    public OtherJobOutput run(OtherJobInput otherJobInput) {
      started = true;
      try {
        long giveUpMillis = System.currentTimeMillis() + 60000;
        while (System.currentTimeMillis() < giveUpMillis) {
          try {
            GrouperDaemonUtils.stopProcessingIfJobPaused();
          } catch (RuntimeException re) {
            stopCount++;
            if (stopCount >= 2) {
              throw re;
            }
            // swallow the first one, like code that catches exceptions and continues
          }
          GrouperUtil.sleep(100);
        }
        return null;
      } finally {
        ended = true;
      }
    }
  }

  /**
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#tearDown()
   */
  @Override
  protected void tearDown() {
    GrouperDaemonUtils.clearThreadLocalHib3GrouperLoaderLogOverall();
    super.tearDown();
  }

  /**
   * @param jobName
   * @return a loader log for the thread local, as if this run started a few seconds ago
   */
  private static Hib3GrouperLoaderLog newLoaderLog(String jobName) {
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = new Hib3GrouperLoaderLog();
    hib3GrouperLoaderLog.setId(GrouperUuid.getUuid());
    hib3GrouperLoaderLog.setJobName(jobName);
    hib3GrouperLoaderLog.setStartedTime(new Timestamp(System.currentTimeMillis() - 10000));
    return hib3GrouperLoaderLog;
  }

  /**
   * the checkpoint throws only for the run that was stopped, and keeps throwing for that run
   */
  public void testStopCheckpoint() {
    Hib3GrouperLoaderLog thisRun = newLoaderLog(JOB_NAME);
    GrouperDaemonUtils.setThreadLocalHib3GrouperLoaderLogOverall(thisRun);

    // not stopped
    GrouperDaemonUtils.stopProcessingIfJobPaused();

    // a stop for another run of the same job (e.g. the previous run) does not affect this run
    GrouperDaemonUtils.recordStopRequest(GrouperUuid.getUuid());
    GrouperDaemonUtils.stopProcessingIfJobPaused();

    GrouperDaemonUtils.recordStopRequest(thisRun.getId());

    // every later checkpoint in the run throws, even if code catches the first exception and continues
    for (int i = 0; i < 2; i++) {
      try {
        GrouperDaemonUtils.stopProcessingIfJobPaused();
        fail("should have thrown exception");
      } catch (RuntimeException re) {
        assertTrue(re.getMessage(), re.getMessage().contains("was stopped"));
        assertTrue(re.getMessage(), re.getMessage().contains(thisRun.getId()));
      }
    }

    // the next run of the job, with a new loader log id, is not affected
    GrouperDaemonUtils.setThreadLocalHib3GrouperLoaderLogOverall(newLoaderLog(JOB_NAME));
    GrouperDaemonUtils.stopProcessingIfJobPaused();
  }

  /**
   * only ids that look like loader log ids can be sent, so the cache name cannot be abused
   */
  public void testLoaderLogIdValid() {
    assertTrue(GrouperDaemonUtils.isLoaderLogIdValid(GrouperUuid.getUuid()));
    assertFalse(GrouperDaemonUtils.isLoaderLogIdValid(null));
    assertFalse(GrouperDaemonUtils.isLoaderLogIdValid(""));
    assertFalse(GrouperDaemonUtils.isLoaderLogIdValid("abc____def"));
    assertFalse(GrouperDaemonUtils.isLoaderLogIdValid("abc' or 1=1"));
    assertFalse(GrouperDaemonUtils.isLoaderLogIdValid("12345678901234567890123456789012345678901"));
    try {
      GrouperDaemonUtils.requestStopJob("abc____def");
      fail("should have thrown exception");
    } catch (RuntimeException re) {
      // ok
    }
  }

  /**
   * a stop request sent from this JVM reaches this JVM too (the UI and the daemon can be the same JVM)
   */
  public void testStopRequestSameJvm() {
    GrouperDaemonUtils.registerStopJobListener();
    // calling again is fine
    GrouperDaemonUtils.registerStopJobListener();

    // what the cache database thread does at startup, then every few seconds
    GrouperCacheDatabase.retrieveFull(true);

    String loaderLogId = GrouperUuid.getUuid();
    GrouperDaemonUtils.requestStopJob(loaderLogId);

    int rows = new GcDbAccess().sql("select count(1) from grouper_cache_instance where cache_name = ?")
        .addBindVar("custom__" + GrouperDaemonUtils.STOP_JOB_CACHE_NAME + "____" + loaderLogId).select(int.class);
    assertEquals(1, rows);

    assertFalse(GrouperDaemonUtils.isStopRequested(loaderLogId));
    GrouperCacheDatabase.retrieveIncremental();
    assertTrue(GrouperDaemonUtils.isStopRequested(loaderLogId));
  }

  /**
   * a running job is stopped through the database, ends with an error, and stays enabled
   * @throws Exception
   */
  public void testStopRunningJob() throws Exception {

    StopJobTestOtherJob.started = false;
    StopJobTestOtherJob.stopCount = 0;
    StopJobTestOtherJob.ended = false;

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob." + OTHER_JOB_CONFIG_ID + ".class", StopJobTestOtherJob.class.getName());

    GrouperDaemonUtils.registerStopJobListener();

    Field schedulerFactoryField = GrouperLoader.class.getDeclaredField("schedulerFactory");
    schedulerFactoryField.setAccessible(true);
    Object originalSchedulerFactory = schedulerFactoryField.get(null);

    Scheduler scheduler = null;
    try {
      // private in-memory scheduler, so this does not run the jobs which are in the shared Quartz tables,
      // and does not wait for them in the shutdown
      Properties quartzProperties = new Properties();
      quartzProperties.setProperty("org.quartz.scheduler.instanceName", "junitStopJobScheduler");
      quartzProperties.setProperty("org.quartz.scheduler.instanceId", "junitStopJob");
      quartzProperties.setProperty("org.quartz.threadPool.class", "org.quartz.simpl.SimpleThreadPool");
      quartzProperties.setProperty("org.quartz.threadPool.threadCount", "1");
      quartzProperties.setProperty("org.quartz.jobStore.class", "org.quartz.simpl.RAMJobStore");
      SchedulerFactory testSchedulerFactory = new StdSchedulerFactory(quartzProperties);
      scheduler = testSchedulerFactory.getScheduler();
      schedulerFactoryField.set(null, testSchedulerFactory);

      JobDetail jobDetail = JobBuilder.newJob(GrouperDaemonJob.class)
          .withIdentity(JOB_NAME)
          .build();

      Trigger trigger = TriggerBuilder.newTrigger()
          .withIdentity("triggerOtherJob_" + JOB_NAME)
          .withSchedule(SimpleScheduleBuilder.repeatHourlyForever())
          .startNow()
          .build();

      GrouperLoader.scheduleJobIfNeeded(jobDetail, trigger);

      scheduler.start();

      long waitUntil = System.currentTimeMillis() + 30000;
      while (!StopJobTestOtherJob.started && System.currentTimeMillis() < waitUntil) {
        Thread.sleep(100);
      }
      assertTrue("job should have started", StopJobTestOtherJob.started);

      // the UI finds the run in progress and sends its id
      String loaderLogId = GrouperDaemonUtils.retrieveRunningLoaderLogId(JOB_NAME);
      assertNotNull(loaderLogId);
      assertTrue(GrouperDaemonUtils.isRunInProgress(JOB_NAME, loaderLogId));
      assertFalse(GrouperDaemonUtils.isRunInProgress("someOtherJob", loaderLogId));
      GrouperDaemonUtils.requestStopJob(loaderLogId);

      // the cache database thread in the daemon does this when it sees the row change
      assertTrue(GrouperCacheDatabase.clearCacheFromDatabase("custom__" + GrouperDaemonUtils.STOP_JOB_CACHE_NAME + "____" + loaderLogId));

      waitUntil = System.currentTimeMillis() + 30000;
      while (!StopJobTestOtherJob.ended && System.currentTimeMillis() < waitUntil) {
        Thread.sleep(100);
      }
      assertTrue("job should have ended", StopJobTestOtherJob.ended);
      assertEquals("the checkpoint after a swallowed stop exception should throw too", 2, StopJobTestOtherJob.stopCount);

      // stopping does not disable the job
      assertNotSame("stopping should not pause the trigger", Trigger.TriggerState.PAUSED, scheduler.getTriggerState(trigger.getKey()));

      // the final status is stored after the run method of the job returns
      waitUntil = System.currentTimeMillis() + 30000;
      while (GrouperDaemonUtils.isRunInProgress(JOB_NAME, loaderLogId) && System.currentTimeMillis() < waitUntil) {
        Thread.sleep(100);
      }

      String status = new GcDbAccess().sql("select status from grouper_loader_log where id = ?")
          .addBindVar(loaderLogId).select(String.class);
      assertEquals(GrouperLoaderStatus.ERROR.name(), status);
      assertFalse(GrouperDaemonUtils.isRunInProgress(JOB_NAME, loaderLogId));
    } finally {
      if (scheduler != null) {
        scheduler.shutdown(true);
      }
      schedulerFactoryField.set(null, originalSchedulerFactory);
      GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().remove("otherJob." + OTHER_JOB_CONFIG_ID + ".class");
    }
  }
}
