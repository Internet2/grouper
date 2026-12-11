/*******************************************************************************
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
 ******************************************************************************/
package edu.internet2.middleware.grouper.ws.mcp;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.regex.Pattern;

import org.quartz.CronScheduleBuilder;
import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SimpleScheduleBuilder;
import org.quartz.Trigger;
import org.quartz.TriggerBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.SubjectFinder;
import edu.internet2.middleware.grouper.app.loader.GrouperDaemonJob;
import edu.internet2.middleware.grouper.app.loader.GrouperLoader;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderConfig;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderJob;
import edu.internet2.middleware.grouper.audit.GrouperEngineBuiltin;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.hibernate.GrouperContext;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import junit.textui.TestRunner;

/**
 * tests for GrouperMcpAdminDaemonStatus, the admin_daemon_status MCP tool (GRP-7655).  jobs are
 * put straight into Quartz with schedules far in the future, so they never fire during the test
 */
public class GrouperMcpAdminDaemonStatusTest extends GrouperTest {

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GrouperMcpAdminDaemonStatusTest("testPausedAndResumed"));
  }

  /**
   *
   */
  public GrouperMcpAdminDaemonStatusTest() {
  }

  /**
   * @param name
   */
  public GrouperMcpAdminDaemonStatusTest(String name) {
    super(name);
  }

  private static final ObjectMapper objectMapper = new ObjectMapper();

  /** name in config of the other job used by the tests */
  private static final String OTHER_JOB_CONFIG_NAME = "mcpDaemonStatusTest";

  /** the job name of the other job used by the tests */
  private static final String OTHER_JOB_NAME = "OTHER_JOB_" + OTHER_JOB_CONFIG_NAME;

  /** a group loader job, which config does not turn on or off */
  private static final String LOADER_JOB_NAME =
      "SQL_SIMPLE__test:mcpDaemonStatusTestGroup__mcpDaemonStatusTestUuid";

  /** fires once, in 2099, so it does not fire during the test */
  private static final String CRON = "0 0 5 1 1 ? 2099";

  /** the config keys the tests set */
  private static final String[] CONFIG_KEYS = new String[] {
      "otherJob." + OTHER_JOB_CONFIG_NAME + ".class",
      "otherJob." + OTHER_JOB_CONFIG_NAME + ".quartzCron"};

  /** the caller */
  private GrouperMcpAuthUser authUser;

  /**
   * @see junit.framework.TestCase#setUp()
   */
  @Override
  protected void setUp() {
    super.setUp();
    GrouperContext.createNewDefaultContext(GrouperEngineBuiltin.MCP, false, false);
    this.authUser = new GrouperMcpAuthUser(SubjectFinder.findRootSubject());
  }

  /**
   * @see junit.framework.TestCase#tearDown()
   */
  @Override
  protected void tearDown() {
    try {
      Scheduler scheduler = GrouperLoader.schedulerFactory().getScheduler();
      scheduler.deleteJob(new JobKey(OTHER_JOB_NAME));
      scheduler.deleteJob(new JobKey(LOADER_JOB_NAME));
    } catch (Exception e) {
      throw new RuntimeException(e);
    } finally {
      for (String configKey : CONFIG_KEYS) {
        GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().remove(configKey);
      }
      GrouperContext.deleteDefaultContext();
      super.tearDown();
    }
  }

  /**
   * jobName or searchString is required, and an unknown job is an error
   */
  public void testErrors() {

    ObjectNode result = GrouperMcpAdminDaemonStatus.execute(objectMapper.createObjectNode(),
        this.authUser);
    assertTrue(result.get("isError").asBoolean());
    assertTrue(resultText(result), resultText(result).contains("jobName or searchString"));

    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("jobName", "OTHER_JOB_mcpDaemonStatusNoSuchJob");
    result = GrouperMcpAdminDaemonStatus.execute(arguments, this.authUser);
    assertTrue(result.get("isError").asBoolean());
    assertTrue(resultText(result), resultText(result).contains("No daemon job named"));
  }

  /**
   * a job turned on in config and scheduled is enabled, pausing it in Quartz (what disable in the
   * UI does) disables it, and resuming it enables it again
   */
  public void testPausedAndResumed() throws Exception {

    configureOtherJob(CRON);
    scheduleOtherJob();

    JsonNode job = jobStatus(OTHER_JOB_NAME);
    assertTrue(job.toString(), job.get("enabled").asBoolean());
    assertTrue(job.get("configEnabled").asBoolean());
    assertTrue(job.get("quartzEnabled").asBoolean());
    assertFalse(job.get("running").asBoolean());
    assertFalse(job.get("nextFireTime").isNull());
    assertFalse(job.toString(), job.has("warnings"));
    assertEquals(1, job.get("triggers").size());
    JsonNode trigger = job.get("triggers").get(0);
    assertEquals("NORMAL", trigger.get("triggerState").asText());
    assertEquals("CRON", trigger.get("type").asText());
    assertEquals(CRON, trigger.get("cronExpression").asText());
    assertTrue(trigger.get("nextFireTime").asText().startsWith("2099/01/01"));

    Scheduler scheduler = GrouperLoader.schedulerFactory().getScheduler();
    scheduler.pauseJob(new JobKey(OTHER_JOB_NAME));

    job = jobStatus(OTHER_JOB_NAME);
    assertFalse(job.toString(), job.get("enabled").asBoolean());
    assertTrue(job.get("configEnabled").asBoolean());
    assertFalse(job.get("quartzEnabled").asBoolean());
    assertTrue("no next run while paused", job.get("nextFireTime").isNull());
    assertEquals("PAUSED", job.get("triggers").get(0).get("triggerState").asText());
    assertFalse(job.toString(), job.has("warnings"));

    scheduler.resumeJob(new JobKey(OTHER_JOB_NAME));

    job = jobStatus(OTHER_JOB_NAME);
    assertTrue(job.toString(), job.get("enabled").asBoolean());
    assertEquals("NORMAL", job.get("triggers").get(0).get("triggerState").asText());
  }

  /**
   * config turns the job off (blank quartzCron) while Quartz still has an active trigger: not
   * enabled, with a warning that it may still run
   */
  public void testConfigOffTriggerActive() throws Exception {

    configureOtherJob("");
    scheduleOtherJob();

    JsonNode job = jobStatus(OTHER_JOB_NAME);
    assertFalse(job.toString(), job.get("enabled").asBoolean());
    assertFalse(job.get("configEnabled").asBoolean());
    assertTrue(job.get("quartzEnabled").asBoolean());
    assertTrue(job.toString(), warnings(job).contains("Config turns this job off"));
  }

  /**
   * config turns the job on but the daemon has not scheduled it: not enabled, with a warning, and
   * the job is found from config even though it is not in Quartz
   */
  public void testConfigOnNotInQuartz() {

    configureOtherJob(CRON);

    JsonNode job = jobStatus(OTHER_JOB_NAME);
    assertFalse(job.toString(), job.get("enabled").asBoolean());
    assertTrue(job.get("configEnabled").asBoolean());
    assertFalse(job.get("quartzEnabled").asBoolean());
    assertEquals(0, job.get("triggers").size());
    assertTrue(job.toString(), warnings(job).contains("not scheduled in Quartz"));
  }

  /**
   * a group loader job on an interval: config does not turn it on or off, so configEnabled is
   * null and Quartz alone decides
   */
  public void testIntervalLoaderJob() throws Exception {

    scheduleLoaderJob();

    JsonNode job = jobStatus(LOADER_JOB_NAME);
    assertTrue(job.toString(), job.get("enabled").asBoolean());
    assertTrue(job.get("configEnabled").isNull());
    assertTrue(job.get("quartzEnabled").asBoolean());
    JsonNode triggerNode = job.get("triggers").get(0);
    assertEquals("INTERVAL", triggerNode.get("type").asText());
    assertEquals(300, triggerNode.get("intervalSeconds").asInt());
    assertFalse("repeats forever", triggerNode.has("repeatCount"));
  }

  /**
   * a search finds jobs in Quartz and in config, every term has to match, and % is a wildcard
   */
  public void testSearch() throws Exception {

    configureOtherJob(CRON);
    scheduleLoaderJob();

    List<String> jobNames = searchJobNames("mcpDaemonStatusTest");
    assertTrue(jobNames.toString(), jobNames.contains(OTHER_JOB_NAME));
    assertTrue(jobNames.toString(), jobNames.contains(LOADER_JOB_NAME));

    jobNames = searchJobNames("mcpdaemonstatustest other_job");
    assertTrue(jobNames.toString(), jobNames.contains(OTHER_JOB_NAME));
    assertFalse(jobNames.toString(), jobNames.contains(LOADER_JOB_NAME));

    jobNames = searchJobNames("SQL_SIMPLE%mcpDaemonStatusTestUuid");
    assertEquals(jobNames.toString(), 1, jobNames.size());
    assertEquals(LOADER_JOB_NAME, jobNames.get(0));

    assertEquals(0, searchJobNames("mcpDaemonStatusTestNothingMatches").size());
  }

  /**
   * search terms match like SQL LIKE, case-insensitive
   */
  public void testLikePattern() {
    Pattern pattern = GrouperMcpAdminDaemonStatus.likePattern("jexl");
    assertTrue(pattern.matcher("CHANGE_LOG_consumer_grouperLoaderJexlScriptIncremental").matches());
    assertFalse(pattern.matcher("OTHER_JOB_cleanLogs").matches());

    pattern = GrouperMcpAdminDaemonStatus.likePattern("CHANGE_LOG%incremental");
    assertTrue(pattern.matcher("CHANGE_LOG_consumer_grouperLoaderJexlScriptIncremental").matches());
    assertFalse("a term with % is anchored, like LIKE",
        pattern.matcher("x_CHANGE_LOG_consumer_grouperLoaderJexlScriptIncremental").matches());

    pattern = GrouperMcpAdminDaemonStatus.likePattern("a.b");
    assertFalse("regex characters are literal", pattern.matcher("axb").matches());
  }

  /**
   * set the other job's config
   * @param quartzCron the schedule, blank turns the job off
   */
  private static void configureOtherJob(String quartzCron) {
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put(CONFIG_KEYS[0],
        "edu.internet2.middleware.grouper.app.loader.GrouperDaemonDeleteOldRecords");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put(CONFIG_KEYS[1], quartzCron);
  }

  /**
   * put the other job in Quartz on a cron which does not fire during the test
   * @throws Exception
   */
  private static void scheduleOtherJob() throws Exception {
    JobDetail jobDetail = JobBuilder.newJob(GrouperDaemonJob.class)
        .withIdentity(OTHER_JOB_NAME).build();
    Trigger trigger = TriggerBuilder.newTrigger()
        .withIdentity("triggerOtherJob_" + OTHER_JOB_NAME)
        .withSchedule(CronScheduleBuilder.cronSchedule(CRON))
        .build();
    GrouperLoader.schedulerFactory().getScheduler().scheduleJob(jobDetail,
        GrouperUtil.toSet(trigger), true);
  }

  /**
   * put the group loader job in Quartz on a five minute interval starting tomorrow, so it does
   * not fire during the test
   * @throws Exception
   */
  private static void scheduleLoaderJob() throws Exception {
    JobDetail jobDetail = JobBuilder.newJob(GrouperLoaderJob.class)
        .withIdentity(LOADER_JOB_NAME).build();
    Trigger trigger = TriggerBuilder.newTrigger()
        .withIdentity("trigger_" + LOADER_JOB_NAME)
        .startAt(new Date(System.currentTimeMillis() + 24L * 60 * 60 * 1000))
        .withSchedule(SimpleScheduleBuilder.repeatSecondlyForever(300))
        .build();
    GrouperLoader.schedulerFactory().getScheduler().scheduleJob(jobDetail,
        GrouperUtil.toSet(trigger), true);
  }

  /**
   * @param jobName the job
   * @return the status of one job
   */
  private JsonNode jobStatus(String jobName) {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("jobName", jobName);
    JsonNode resultNode = successResult(GrouperMcpAdminDaemonStatus.execute(arguments,
        this.authUser));
    assertEquals(1, resultNode.get("jobCount").asInt());
    return resultNode.get("jobs").get(0);
  }

  /**
   * @param searchString the search
   * @return the job names found
   */
  private List<String> searchJobNames(String searchString) {
    ObjectNode arguments = objectMapper.createObjectNode();
    arguments.put("searchString", searchString);
    JsonNode resultNode = successResult(GrouperMcpAdminDaemonStatus.execute(arguments,
        this.authUser));
    List<String> jobNames = new ArrayList<String>();
    for (JsonNode job : resultNode.get("jobs")) {
      jobNames.add(job.get("jobName").asText());
    }
    return jobNames;
  }

  /**
   * @param result the tool result, which must not be an error
   * @return the parsed result text
   */
  private static JsonNode successResult(ObjectNode result) {
    assertFalse("Expected success, got: " + result, result.get("isError").asBoolean());
    try {
      return objectMapper.readTree(resultText(result));
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  /**
   * @param result the tool result
   * @return its text
   */
  private static String resultText(ObjectNode result) {
    return result.get("content").get(0).get("text").asText();
  }

  /**
   * @param job a job node
   * @return its warnings joined, or empty
   */
  private static String warnings(JsonNode job) {
    return job.has("warnings") ? job.get("warnings").toString() : "";
  }
}
