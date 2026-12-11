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

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;
import org.quartz.CronTrigger;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.SimpleTrigger;
import org.quartz.Trigger;
import org.quartz.impl.matchers.GroupMatcher;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import edu.internet2.middleware.grouper.app.loader.GrouperLoader;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderConfig;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderType;
import edu.internet2.middleware.grouper.misc.GrouperCheckConfig;
import edu.internet2.middleware.grouper.util.GrouperUtil;

/**
 * MCP admin readonly tool admin_daemon_status (GRP-7655): whether daemon jobs are enabled or
 * disabled, and their schedule.
 *
 * <p>a daemon can be turned off two ways.  config decides whether the daemon schedules a Quartz
 * trigger for the job at all (e.g. otherJob.x.quartzCron blank), and disabling a daemon in the UI
 * pauses its Quartz trigger.  the daemon only applies config to Quartz when it schedules its jobs
 * (e.g. at startup), so the two can disagree for a while.  this reports both, derives enabled from
 * both, and warns when they disagree.</p>
 *
 * <p>Quartz is read from the shared grouper_QZ tables without starting a scheduler, the same way
 * admin_daemon_job_run checks a job is enabled.  config is read on the server answering the
 * call.</p>
 */
public class GrouperMcpAdminDaemonStatus {

  private static final Log LOG = GrouperUtil.getLog(GrouperMcpAdminDaemonStatus.class);

  private static final ObjectMapper objectMapper = new ObjectMapper();

  /** maximum number of jobs to return, each one costs a few queries */
  static final int MAX_RESULTS = 100;

  /** format of the times returned, the same as the date filters of admin_daemon_logs */
  static final String DATE_FORMAT = "yyyy/MM/dd HH:mm:ss";

  /**
   * return the MCP tool definition for admin_daemon_status
   * @return the tool definition as a Jackson ObjectNode
   */
  public static ObjectNode toolDefinition() {
    ObjectNode tool = objectMapper.createObjectNode();
    tool.put("name", "admin_daemon_status");
    tool.put("description",
        "Get whether daemon jobs are enabled or disabled, and their schedule. "
        + "Give jobName for one job, or searchString to search the names of jobs scheduled in "
        + "Quartz or configured in grouper-loader config. For each job returns: "
        + "enabled (true only if config does not turn the job off and Quartz has a trigger for "
        + "it which is not paused); "
        + "configEnabled (whether grouper-loader config turns the job on: for OTHER_JOB_ jobs the "
        + "class and quartzCron are set, for CHANGE_LOG_consumer_ and MESSAGE_LISTENER_ jobs the "
        + "class is set, for CHANGE_LOG_changeLogTempToChangeLog "
        + "changeLog.changeLogTempToChangeLog.enable is true; null for jobs config does not turn "
        + "on or off, such as group loader jobs); "
        + "quartzEnabled (Quartz has a trigger which is not paused; disabling a daemon in the UI "
        + "pauses its trigger); "
        + "triggers (triggerState NORMAL, PAUSED, BLOCKED (running), or ERROR, the CRON "
        + "expression or INTERVAL seconds, and next and previous fire time); "
        + "running and runningSince; "
        + "and warnings, e.g. when config and Quartz disagree. "
        + "Config is applied to Quartz when the daemon schedules its jobs (e.g. at startup), and "
        + "is read on the server answering this call. "
        + "Times are server time, format " + DATE_FORMAT + ". "
        + "Use admin_daemon_logs for what the job did.");

    ObjectNode inputSchema = objectMapper.createObjectNode();
    inputSchema.put("type", "object");

    ObjectNode properties = objectMapper.createObjectNode();

    ObjectNode jobNameProp = objectMapper.createObjectNode();
    jobNameProp.put("type", "string");
    jobNameProp.put("description",
        "Exact job name, e.g. CHANGE_LOG_consumer_grouperLoaderJexlScriptIncremental. "
        + "Give this or searchString.");
    properties.set("jobName", jobNameProp);

    ObjectNode searchStringProp = objectMapper.createObjectNode();
    searchStringProp.put("type", "string");
    searchStringProp.put("description",
        "Search string for job names. Split by whitespace into terms, all of which must match "
        + "(case-insensitive). Use '%' as a wildcard; a term without '%' matches anywhere in the "
        + "name. Returns up to " + MAX_RESULTS + " jobs. Give this or jobName.");
    properties.set("searchString", searchStringProp);

    inputSchema.set("properties", properties);

    tool.set("inputSchema", inputSchema);

    return tool;
  }

  /**
   * execute the admin_daemon_status tool
   * @param arguments the tool arguments from the MCP request
   * @param authUser the authenticated user
   * @return the MCP tool result
   */
  public static ObjectNode execute(JsonNode arguments, GrouperMcpAuthUser authUser) {

    String jobName = arguments != null && arguments.has("jobName")
        ? StringUtils.trimToNull(arguments.get("jobName").asText()) : null;
    String searchString = arguments != null && arguments.has("searchString")
        ? StringUtils.trimToNull(arguments.get("searchString").asText()) : null;

    if (jobName == null && searchString == null) {
      return buildErrorResult("jobName or searchString is required.");
    }

    try {
      Scheduler scheduler = GrouperLoader.schedulerFactory().getScheduler();

      Set<String> quartzJobNames = new TreeSet<String>();
      for (JobKey jobKey : scheduler.getJobKeys(GroupMatcher.anyJobGroup())) {
        quartzJobNames.add(jobKey.getName());
      }
      Set<String> configuredJobNames = configuredJobNames();

      Set<String> jobNames = new TreeSet<String>();
      if (jobName != null) {
        if (!quartzJobNames.contains(jobName) && !configuredJobNames.contains(jobName)) {
          return buildErrorResult("No daemon job named '" + jobName + "' is scheduled in Quartz "
              + "or configured in grouper-loader config. Use searchString or admin_daemon_names "
              + "to find job names.");
        }
        jobNames.add(jobName);
      } else {
        List<Pattern> termPatterns = new ArrayList<Pattern>();
        for (String term : searchString.split("\\s+")) {
          termPatterns.add(likePattern(term));
        }
        Set<String> allJobNames = new TreeSet<String>(quartzJobNames);
        allJobNames.addAll(configuredJobNames);
        for (String candidate : allJobNames) {
          if (matchesAllTerms(candidate, termPatterns)) {
            jobNames.add(candidate);
          }
        }
      }

      SimpleDateFormat simpleDateFormat = new SimpleDateFormat(DATE_FORMAT);

      ObjectNode resultNode = objectMapper.createObjectNode();
      resultNode.put("currentTime", simpleDateFormat.format(new Date()));
      resultNode.put("jobCount", jobNames.size());

      ArrayNode jobsArray = objectMapper.createArrayNode();
      for (String currentJobName : jobNames) {
        if (jobsArray.size() >= MAX_RESULTS) {
          resultNode.put("truncated", true);
          resultNode.put("message", "Returned the first " + MAX_RESULTS + " of "
              + jobNames.size() + " matching jobs. Use a more specific search to narrow results.");
          break;
        }
        jobsArray.add(jobStatus(scheduler, currentJobName,
            quartzJobNames.contains(currentJobName), simpleDateFormat));
      }
      resultNode.set("jobs", jobsArray);

      String resultText = objectMapper.writerWithDefaultPrettyPrinter()
          .writeValueAsString(resultNode);
      return buildSuccessResult(resultText);

    } catch (Exception e) {
      LOG.error("Error getting daemon job status via MCP", e);
      return buildErrorResult("Error getting daemon job status: " + e.getMessage()
          + GrouperMcpErrorUtils.stackTraceIfAllowed(authUser, e));
    }
  }

  /**
   * the status of one job
   * @param scheduler the Quartz scheduler
   * @param jobName the job name
   * @param inQuartz true if Quartz has a job by this name
   * @param simpleDateFormat to format times
   * @return the job node
   * @throws SchedulerException
   */
  private static ObjectNode jobStatus(Scheduler scheduler, String jobName, boolean inQuartz,
      SimpleDateFormat simpleDateFormat) throws SchedulerException {

    Boolean configEnabled = configEnabled(jobName);

    boolean quartzEnabled = false;
    Date nextFireTime = null;
    Date previousFireTime = null;
    ArrayNode triggersArray = objectMapper.createArrayNode();
    List<String> warnings = new ArrayList<String>();

    List<? extends Trigger> triggers = inQuartz
        ? scheduler.getTriggersOfJob(new JobKey(jobName)) : new ArrayList<Trigger>();

    for (Trigger trigger : triggers) {

      Date triggerPreviousFireTime = trigger.getPreviousFireTime();
      if (triggerPreviousFireTime != null
          && (previousFireTime == null || triggerPreviousFireTime.after(previousFireTime))) {
        previousFireTime = triggerPreviousFireTime;
      }

      Trigger.TriggerState triggerState = scheduler.getTriggerState(trigger.getKey());

      // a one time trigger which has fired, e.g. from run now, like the UI daemon screen
      if (triggerState == Trigger.TriggerState.COMPLETE) {
        continue;
      }

      ObjectNode triggerNode = objectMapper.createObjectNode();
      triggerNode.put("triggerName", trigger.getKey().getName());
      triggerNode.put("triggerState", triggerState.name());
      putSchedule(triggerNode, trigger, simpleDateFormat);
      putDate(triggerNode, "nextFireTime", trigger.getNextFireTime(), simpleDateFormat);
      putDate(triggerNode, "previousFireTime", triggerPreviousFireTime, simpleDateFormat);
      triggersArray.add(triggerNode);

      // the same rule as GrouperLoader.isJobEnabled() and the UI daemon screen
      if (triggerState != Trigger.TriggerState.PAUSED) {
        quartzEnabled = true;
        Date triggerNextFireTime = trigger.getNextFireTime();
        if (triggerNextFireTime != null
            && (nextFireTime == null || triggerNextFireTime.before(nextFireTime))) {
          nextFireTime = triggerNextFireTime;
        }
      }

      if (triggerState == Trigger.TriggerState.ERROR) {
        warnings.add("Trigger " + trigger.getKey().getName() + " is in the ERROR state, so it "
            + "does not fire until it is fixed (see schedulerCheckDaemon.handleErrorState).");
      }
    }

    boolean enabled = !Boolean.FALSE.equals(configEnabled) && quartzEnabled;

    Date runningSince = inQuartz ? GrouperLoader.internal_getJobStartTimeIfRunning(jobName) : null;

    if (Boolean.FALSE.equals(configEnabled) && quartzEnabled) {
      warnings.add("Config turns this job off, but Quartz still has an active trigger for it, "
          + "so it may still run until the daemon schedules its jobs again (e.g. when it starts).");
    }
    if (Boolean.TRUE.equals(configEnabled) && triggersArray.size() == 0) {
      warnings.add("Config turns this job on, but it is not scheduled in Quartz, so it does not "
          + "run until the daemon schedules its jobs again (e.g. when it starts).");
    }
    if (!enabled && runningSince != null) {
      warnings.add("This job is disabled but a run is still in progress.");
    }

    ObjectNode jobNode = objectMapper.createObjectNode();
    jobNode.put("jobName", jobName);
    jobNode.put("enabled", enabled);
    if (configEnabled == null) {
      jobNode.putNull("configEnabled");
    } else {
      jobNode.put("configEnabled", configEnabled.booleanValue());
    }
    jobNode.put("quartzEnabled", quartzEnabled);
    jobNode.put("running", runningSince != null);
    putDate(jobNode, "runningSince", runningSince, simpleDateFormat);
    // like the UI, there is no next run if nothing would fire
    putDate(jobNode, "nextFireTime", quartzEnabled ? nextFireTime : null, simpleDateFormat);
    putDate(jobNode, "previousFireTime", previousFireTime, simpleDateFormat);
    jobNode.set("triggers", triggersArray);
    if (warnings.size() > 0) {
      ArrayNode warningsArray = objectMapper.createArrayNode();
      for (String warning : warnings) {
        warningsArray.add(warning);
      }
      jobNode.set("warnings", warningsArray);
    }
    return jobNode;
  }

  /**
   * whether grouper-loader config turns this job on, as GrouperLoader decides when it schedules
   * jobs.  only the job types whose schedule comes from those properties
   * @param jobName the job name
   * @return true or false, or null if config does not turn this kind of job on or off
   */
  static Boolean configEnabled(String jobName) {

    GrouperLoaderConfig grouperLoaderConfig = GrouperLoaderConfig.retrieveConfig();

    if (StringUtils.equals(GrouperLoaderType.GROUPER_CHANGE_LOG_TEMP_TO_CHANGE_LOG, jobName)) {
      return grouperLoaderConfig.propertyValueBoolean(
          "changeLog.changeLogTempToChangeLog.enable", false);
    }

    if (jobName.startsWith(GrouperLoaderType.GROUPER_OTHER_JOB_PREFIX)) {
      // a blank quartzCron means GrouperLoader does not schedule it
      String otherJobName = jobName.substring(GrouperLoaderType.GROUPER_OTHER_JOB_PREFIX.length());
      return StringUtils.isNotBlank(grouperLoaderConfig.propertyValueString(
          "otherJob." + otherJobName + ".class"))
          && StringUtils.isNotBlank(grouperLoaderConfig.propertyValueString(
              "otherJob." + otherJobName + ".quartzCron"));
    }

    if (jobName.startsWith(GrouperLoaderType.GROUPER_CHANGE_LOG_CONSUMER_PREFIX)) {
      // a blank quartzCron gets a default, so only the class matters
      String consumerName = jobName.substring(
          GrouperLoaderType.GROUPER_CHANGE_LOG_CONSUMER_PREFIX.length());
      return StringUtils.isNotBlank(grouperLoaderConfig.propertyValueString(
          "changeLog.consumer." + consumerName + ".class"));
    }

    if (jobName.startsWith(GrouperLoaderType.GROUPER_MESSAGING_LISTENER_PREFIX)) {
      // a blank quartzCron gets a default, so only the class matters
      String listenerName = jobName.substring(
          GrouperLoaderType.GROUPER_MESSAGING_LISTENER_PREFIX.length());
      return StringUtils.isNotBlank(grouperLoaderConfig.propertyValueString(
          "messaging.listener." + listenerName + ".class"));
    }

    return null;
  }

  /**
   * the names of the jobs grouper-loader config has entries for, whether or not they are turned
   * on, so a job config turns on which is not in Quartz yet can be found
   * @return the job names
   */
  static Set<String> configuredJobNames() {

    Set<String> jobNames = new TreeSet<String>();
    GrouperLoaderConfig grouperLoaderConfig = GrouperLoaderConfig.retrieveConfig();

    addConfiguredJobNames(jobNames, grouperLoaderConfig,
        GrouperCheckConfig.grouperLoaderOtherJobPattern, GrouperLoaderType.GROUPER_OTHER_JOB_PREFIX);
    addConfiguredJobNames(jobNames, grouperLoaderConfig,
        GrouperCheckConfig.grouperLoaderConsumerPattern,
        GrouperLoaderType.GROUPER_CHANGE_LOG_CONSUMER_PREFIX);
    addConfiguredJobNames(jobNames, grouperLoaderConfig,
        GrouperCheckConfig.messagingListenerConsumerPattern,
        GrouperLoaderType.GROUPER_MESSAGING_LISTENER_PREFIX);

    if (grouperLoaderConfig.propertyValueBoolean("changeLog.changeLogTempToChangeLog.enable",
        false)) {
      jobNames.add(GrouperLoaderType.GROUPER_CHANGE_LOG_TEMP_TO_CHANGE_LOG);
    }

    return jobNames;
  }

  /**
   * add a job name for each name the pattern finds in config
   * @param jobNames add here
   * @param grouperLoaderConfig the config
   * @param pattern whose first group is the name in config
   * @param jobNamePrefix put before the name in config to make the job name
   */
  private static void addConfiguredJobNames(Set<String> jobNames,
      GrouperLoaderConfig grouperLoaderConfig, Pattern pattern, String jobNamePrefix) {
    for (String propertyName : grouperLoaderConfig.propertiesMap(pattern).keySet()) {
      Matcher matcher = pattern.matcher(propertyName);
      if (matcher.matches()) {
        jobNames.add(jobNamePrefix + matcher.group(1));
      }
    }
  }

  /**
   * a pattern which matches a job name like SQL LIKE does, case-insensitive, with % as the
   * wildcard.  a term without % is wrapped with % on both sides, as admin_daemon_names does
   * @param term the search term
   * @return the pattern
   */
  static Pattern likePattern(String term) {
    String likeTerm = term.contains("%") ? term : "%" + term + "%";
    StringBuilder regex = new StringBuilder();
    String[] pieces = likeTerm.split("%", -1);
    for (int i = 0; i < pieces.length; i++) {
      if (i > 0) {
        regex.append(".*");
      }
      if (pieces[i].length() > 0) {
        regex.append(Pattern.quote(pieces[i]));
      }
    }
    return Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
  }

  /**
   * @param jobName the job name
   * @param termPatterns from {@link #likePattern(String)}
   * @return true if every pattern matches the job name
   */
  static boolean matchesAllTerms(String jobName, List<Pattern> termPatterns) {
    for (Pattern termPattern : termPatterns) {
      if (!termPattern.matcher(jobName).matches()) {
        return false;
      }
    }
    return true;
  }

  /**
   * put the schedule of a trigger: CRON with cronExpression, INTERVAL with intervalSeconds (and
   * repeatCount if it does not repeat forever), or ONE_TIME with startTime
   * @param triggerNode put here
   * @param trigger the trigger
   * @param simpleDateFormat to format times
   */
  private static void putSchedule(ObjectNode triggerNode, Trigger trigger,
      SimpleDateFormat simpleDateFormat) {
    if (trigger instanceof CronTrigger) {
      triggerNode.put("type", "CRON");
      triggerNode.put("cronExpression", ((CronTrigger) trigger).getCronExpression());
    } else if (trigger instanceof SimpleTrigger) {
      SimpleTrigger simpleTrigger = (SimpleTrigger) trigger;
      int repeatCount = simpleTrigger.getRepeatCount();
      if (repeatCount == 0) {
        triggerNode.put("type", "ONE_TIME");
        putDate(triggerNode, "startTime", simpleTrigger.getStartTime(), simpleDateFormat);
      } else {
        triggerNode.put("type", "INTERVAL");
        triggerNode.put("intervalSeconds", simpleTrigger.getRepeatInterval() / 1000);
        if (repeatCount != SimpleTrigger.REPEAT_INDEFINITELY) {
          triggerNode.put("repeatCount", repeatCount);
        }
      }
    } else {
      triggerNode.put("type", trigger.getClass().getSimpleName());
    }
  }

  /**
   * put a time, or null
   * @param node put here
   * @param fieldName the field
   * @param date the time, or null
   * @param simpleDateFormat to format it
   */
  private static void putDate(ObjectNode node, String fieldName, Date date,
      SimpleDateFormat simpleDateFormat) {
    if (date == null) {
      node.putNull(fieldName);
    } else {
      node.put(fieldName, simpleDateFormat.format(date));
    }
  }

  /**
   * build a successful MCP tool result
   */
  private static ObjectNode buildSuccessResult(String text) {
    ObjectNode result = objectMapper.createObjectNode();
    ArrayNode content = objectMapper.createArrayNode();
    ObjectNode textContent = objectMapper.createObjectNode();
    textContent.put("type", "text");
    textContent.put("text", text);
    content.add(textContent);
    result.set("content", content);
    result.put("isError", false);
    return result;
  }

  /**
   * build an error MCP tool result
   */
  private static ObjectNode buildErrorResult(String errorMessage) {
    ObjectNode result = objectMapper.createObjectNode();
    ArrayNode content = objectMapper.createArrayNode();
    ObjectNode textContent = objectMapper.createObjectNode();
    textContent.put("type", "text");
    textContent.put("text", errorMessage);
    content.add(textContent);
    result.set("content", content);
    result.put("isError", true);
    return result;
  }
}
