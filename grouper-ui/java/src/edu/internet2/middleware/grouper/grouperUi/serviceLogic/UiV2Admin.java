
/*******************************************************************************
 * Copyright 2017 Internet2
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
package edu.internet2.middleware.grouper.grouperUi.serviceLogic;

import java.io.IOException;
import java.io.PrintWriter;
import java.sql.Timestamp;
import java.text.DateFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.QuoteMode;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;
import org.hibernate.criterion.Criterion;
import org.hibernate.criterion.Junction;
import org.hibernate.criterion.Restrictions;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.impl.matchers.GroupMatcher;

import com.fasterxml.jackson.databind.node.ArrayNode;

import java.util.Collections;
import java.util.Comparator;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.cfg.dbConfig.GrouperConfigHibernate;
import edu.internet2.middleware.grouper.SubjectFinder;
import edu.internet2.middleware.grouper.app.daemon.GrouperDaemonConfiguration;
import edu.internet2.middleware.grouper.app.loader.GrouperDaemonUtils;
import edu.internet2.middleware.grouper.app.loader.GrouperLoader;
import edu.internet2.middleware.grouper.app.loader.db.Hib3GrouperLoaderLog;
import edu.internet2.middleware.grouper.audit.AuditEntry;
import edu.internet2.middleware.grouper.audit.AuditTypeBuiltin;
import edu.internet2.middleware.grouper.exception.GrouperSessionException;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiDaemonJob;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiHib3GrouperLoaderLog;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiInstrumentationDataInstance;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiSubject;
import edu.internet2.middleware.grouper.grouperUi.beans.dojo.DojoComboLogic;
import edu.internet2.middleware.grouper.grouperUi.beans.dojo.DojoComboQueryLogicBase;
import edu.internet2.middleware.grouper.grouperUi.beans.json.GuiPaging;
import edu.internet2.middleware.grouper.grouperUi.beans.json.GuiResponseJs;
import edu.internet2.middleware.grouper.grouperUi.beans.json.GuiScreenAction;
import edu.internet2.middleware.grouper.grouperUi.beans.json.GuiScreenAction.GuiMessageType;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.AdminContainer;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.GrouperLoaderContainer;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.GrouperRequestContainer;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.GuiGrouperDaemonConfiguration;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.SubjectSourceContainer;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.TextContainer;
import edu.internet2.middleware.grouper.hibernate.AuditControl;
import edu.internet2.middleware.grouper.hibernate.GrouperTransactionType;
import edu.internet2.middleware.grouper.hibernate.HibUtils;
import edu.internet2.middleware.grouper.hibernate.HibernateHandler;
import edu.internet2.middleware.grouper.hibernate.HibernateHandlerBean;
import edu.internet2.middleware.grouper.hibernate.HibernateSession;
import edu.internet2.middleware.grouper.internal.dao.GrouperDAOException;
import edu.internet2.middleware.grouper.instrumentation.InstrumentationDataInstance;
import edu.internet2.middleware.grouper.instrumentation.InstrumentationDataInstanceCounts;
import edu.internet2.middleware.grouper.instrumentation.InstrumentationDataInstanceFinder;
import edu.internet2.middleware.grouper.internal.dao.QueryOptions;
import edu.internet2.middleware.grouper.internal.dao.QuerySort;
import edu.internet2.middleware.grouper.misc.GrouperFailsafe;
import edu.internet2.middleware.grouper.misc.GrouperSessionHandler;
import edu.internet2.middleware.grouper.subj.SubjectHelper;
import edu.internet2.middleware.grouper.ui.GrouperUiFilter;
import edu.internet2.middleware.grouper.ui.exceptions.ControllerDone;
import edu.internet2.middleware.grouper.ui.tags.GrouperPagingTag2;
import edu.internet2.middleware.grouper.ui.util.GrouperUiConfig;
import edu.internet2.middleware.grouper.ui.util.GrouperUiUtils;
import edu.internet2.middleware.grouper.ui.util.HttpContentType;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.subject.Source;
import edu.internet2.middleware.subject.Subject;
import edu.internet2.middleware.subject.provider.SourceManager;

/**
 * main logic for ui
 */
public class UiV2Admin extends UiServiceLogicBase {

  /** logger */
  private static final Log LOG = edu.internet2.middleware.grouper.util.GrouperUtil.getLog(UiV2Admin.class);
  
  /**
   * show instrumentation screen
   * @param request
   * @param response
   */
  public void instrumentation(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    //initialize the bean
    GrouperRequestContainer.retrieveFromRequestOrCreate();
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
    
    GrouperSession grouperSession = null;
    
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
      
      //if the user is allowed
      if (!instrumentationAllowed()) {
        return;
      }

      AdminContainer adminContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getAdminContainer();
      
      List<GuiInstrumentationDataInstance> guiInstances = new ArrayList<GuiInstrumentationDataInstance>();
      
      if (StringUtils.isEmpty(request.getParameter("instanceId"))) {
        List<InstrumentationDataInstance> instances = InstrumentationDataInstanceFinder.findAll(true);
        for (InstrumentationDataInstance instance : GrouperUtil.nonNull(instances)) {
          GuiInstrumentationDataInstance guiInstance = new GuiInstrumentationDataInstance(instance);
          guiInstances.add(guiInstance);
        }
        
        String filterDate = !StringUtils.isEmpty(request.getParameter("filterDate")) ? request.getParameter("filterDate") : null;
        long increment = StringUtils.isEmpty(filterDate) ? 86400000 : 3600000;
        
        adminContainer.setGuiInstrumentationDataInstances(guiInstances);
        adminContainer.setGuiInstrumentationFilterDate(filterDate);
        instrumentationGraphResultsHelper(instances, increment, filterDate);

        guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", "/WEB-INF/grouperUi2/admin/adminInstrumentation.jsp"));
      } else {
        InstrumentationDataInstance instance = InstrumentationDataInstanceFinder.findById(request.getParameter("instanceId"), true, true);
        GuiInstrumentationDataInstance guiInstance = new GuiInstrumentationDataInstance(instance);
        guiInstances.add(guiInstance);

        String filterDate = !StringUtils.isEmpty(request.getParameter("filterDate")) ? request.getParameter("filterDate") : null;
        long increment = StringUtils.isEmpty(filterDate) ? 86400000 : 3600000;
        
        adminContainer.setGuiInstrumentationDataInstances(guiInstances);
        adminContainer.setGuiInstrumentationFilterDate(filterDate);
        instrumentationGraphResultsHelper(GrouperUtil.toList(instance), increment, filterDate);

        guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", "/WEB-INF/grouperUi2/admin/adminInstrumentationInstance.jsp"));
      }            
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }
  
  /**
   * schedule jobs
   * @param request
   * @param response
   */
  public void daemonJobsSchedule(HttpServletRequest request, HttpServletResponse response) {
  
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
      //if the user is allowed
      if (!daemonJobsAllowed()) {
        return;
      }

      int changesMade = GrouperLoader.scheduleJobs();
      GrouperRequestContainer.retrieveFromRequestOrCreate().getAdminContainer().setScheduleChanges(changesMade);
      
      guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
          TextContainer.retrieveFromRequest().getText().get("adminJobScheduleSuccess")));
  
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }
  
  /**
   * daemon jobs
   * @param request
   * @param response
   */
  public void daemonJobs(HttpServletRequest request, HttpServletResponse response) {
  
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
      // GRP-7503: this screen is reached by navigation (the url), so it never runs a job action
      if (!daemonJobsHelper(request, response, false)) {
        return;
      }
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", "/WEB-INF/grouperUi2/admin/adminDaemonJobs.jsp"));          
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#daemonJobsResultsId", "/WEB-INF/grouperUi2/admin/adminDaemonJobsContents.jsp"));

  
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }
  

  /**
   * daemon jobs reset button
   * @param request
   * @param response
   */
  public void daemonJobsReset(HttpServletRequest request, HttpServletResponse response) {
  
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
      //clear out form
      guiResponseJs.addAction(GuiScreenAction.newFormFieldValue("daemonJobsFilter", ""));
      guiResponseJs.addAction(GuiScreenAction.newFormFieldValue("daemonJobsStatusFilter", ""));
      guiResponseJs.addAction(GuiScreenAction.newFormFieldValue("daemonJobsFilterShowExtendedResults", ""));
      
      //get the unfiltered jobs
      if (!daemonJobsHelper(request, response, false)) {
        return;
      }
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#daemonJobsResultsId", "/WEB-INF/grouperUi2/admin/adminDaemonJobsContents.jsp"));

      
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * daemon jobs
   * @param request
   * @param response
   */
  public void daemonJobsSubmit(HttpServletRequest request, HttpServletResponse response) {
  
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      if (!daemonJobsHelper(request, response, true)) {
        return;
      }
      
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

      String source = request.getParameter("source");
      if (StringUtils.equals(source, "logs")) {
        viewLogsHelperSetup(request, response, false);
        guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
            "/WEB-INF/grouperUi2/admin/adminDaemonJobsViewLogs.jsp"));
        guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#adminDaemonJobsMoreActionsId", 
            "/WEB-INF/grouperUi2/admin/adminDaemonJobsViewLogsMoreActions.jsp"));
        viewLogsHelper(request, response);
      } else if (StringUtils.equals(source, "reports")) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, TextContainer.retrieveFromRequest().getText().get("daemonJobRun")));
      } else {
        guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#daemonJobsResultsId", "/WEB-INF/grouperUi2/admin/adminDaemonJobsContents.jsp"));
      }
      

  
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }
  
  /**
   * show daemon jobs screen
   * @param request
   * @param response
   * @param performAction true to run the action/jobName request params (run now, disable, enable, failsafe approve).
   * Only daemonJobsSubmit (ajax) passes true, so a daemonJobs url with those params does not change anything
   * @return true if ok, false if not allowed
   */
  private boolean daemonJobsHelper(HttpServletRequest request, HttpServletResponse response, boolean performAction) {
        
    //initialize the bean
    GrouperRequestContainer.retrieveFromRequestOrCreate();
    
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

    try {
      //if the user is allowed
      if (!daemonJobsAllowed()) {
        return false;
      }

      Scheduler scheduler = GrouperLoader.schedulerFactory().getScheduler();

      {
        String action = request.getParameter("action");
        String jobName = request.getParameter("jobName");
        if (performAction && !StringUtils.isEmpty(action) && !StringUtils.isEmpty(jobName)) {
          if (!isJobNameValid(jobName)) {
            throw new RuntimeException("Invalid job name '" + jobName + "'");
          }
          JobKey jobKey = new JobKey(jobName);
          if ("runNow".equals(action)) {
            if (GrouperLoader.isJobRunning(jobName, false)) {
              guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, TextContainer.retrieveFromRequest().getText().get("daemonJobRunButRunning")));
            } else {
              scheduler.triggerJob(jobKey);
            }
          } else if ("disable".equals(action)) {
            scheduler.pauseJob(jobKey);
            AuditEntry auditEntry = new AuditEntry(AuditTypeBuiltin.DAEMON_JOB_DISABLE, "jobName", jobName);
            auditEntry.setDescription("Disabled daemon job " + jobName);
            daemonJobSaveAudit(auditEntry);
            guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, TextContainer.retrieveFromRequest().getText().get("daemonJobDisabledSuccess")));
          } else if ("enable".equals(action)) {
            scheduler.resumeJob(jobKey);
            AuditEntry auditEntry = new AuditEntry(AuditTypeBuiltin.DAEMON_JOB_ENABLE, "jobName", jobName);
            auditEntry.setDescription("Enabled daemon job " + jobName);
            daemonJobSaveAudit(auditEntry);
            guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, TextContainer.retrieveFromRequest().getText().get("daemonJobEnabledSuccess")));
          } else if ("stop".equals(action)) {
            // stop the run the user picked, by its grouper_loader_log id, so a later run of the job is never stopped
            String loaderLogId = request.getParameter("loaderLogId");
            if (!GrouperDaemonUtils.isLoaderLogIdValid(loaderLogId)) {
              throw new RuntimeException("Invalid loaderLogId");
            }
            // not GrouperLoader.isJobRunning(), which also needs a recent last_updated in grouper_loader_log, and jobs
            // without a heartbeat do not update that while they run
            if (!GrouperDaemonUtils.isRunInProgress(jobName, loaderLogId)) {
              guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, TextContainer.retrieveFromRequest().getText().get("daemonJobStopButNotRunning")));
            } else {
              GrouperDaemonUtils.requestStopJob(loaderLogId);
              AuditEntry auditEntry = new AuditEntry(AuditTypeBuiltin.DAEMON_JOB_STOP, "jobName", jobName);
              auditEntry.setDescription("Stopped running daemon job " + jobName + ", grouper_loader_log id " + loaderLogId);
              daemonJobSaveAudit(auditEntry);
              guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, TextContainer.retrieveFromRequest().getText().get("daemonJobStopRequestedSuccess")));
            }
          } else if ("failsafeApprove".equals(action)) {
            GrouperFailsafe.assignApproveNextRun(jobName);
            guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, TextContainer.retrieveFromRequest().getText().get("failsafeApproved")));

          } else {
            throw new RuntimeException("Unexpected action: " + action);
          }
        }
      }


      AdminContainer adminContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getAdminContainer();

      List<GuiDaemonJob> guiDaemonJobs = new ArrayList<GuiDaemonJob>();

      // action was taken from logs screen
      String source = request.getParameter("source");
      if (StringUtils.equals(source, "logs")) {
        String jobName = request.getParameter("jobName");
        GuiDaemonJob guiDaemonJob = new GuiDaemonJob(jobName);
        // see which jobs are not failsafe approved and need approval so the failsafe
        // approve action stays visible on the logs screen after other submit actions
        Set<String> jobNamesNeedApprovalNotApproved = GrouperFailsafe.retrieveJobNamesNeedApprovalNotApproved();
        guiDaemonJob.assignFailsafeNeedsApproval(jobNamesNeedApprovalNotApproved.contains(jobName));
        guiDaemonJobs.add(guiDaemonJob);
        adminContainer.setGuiDaemonJobs(guiDaemonJobs);
        return true;
      }

      String daemonJobsFilter = StringUtils.trimToEmpty(request.getParameter("daemonJobsFilter"));
      adminContainer.setDaemonJobsFilter(daemonJobsFilter);

      String daemonJobsCommonFilter = StringUtils.trimToEmpty(request.getParameter("daemonJobsCommonFilter"));
      adminContainer.setDaemonJobsCommonFilter(daemonJobsCommonFilter);

      String daemonJobsStatusFilter = StringUtils.trimToEmpty(request.getParameter("daemonJobsStatusFilter"));
      adminContainer.setDaemonJobsStatusFilter(daemonJobsStatusFilter);

      String showExtendedResults = request.getParameter("daemonJobsFilterShowExtendedResults");
      adminContainer.setDaemonJobsShowExtendedResults(StringUtils.equals(showExtendedResults, "on"));

      Set<JobKey> jobKeys = scheduler.getJobKeys(GroupMatcher.anyJobGroup());

      List<String> allJobNamesAfterFilter = new ArrayList<String>();
      for (JobKey jobKey : jobKeys) {
        String jobName = jobKey.getName();
        Boolean shouldAdd = null;
        if (!StringUtils.isBlank(daemonJobsFilter)) {
          shouldAdd = jobName.toLowerCase().contains(daemonJobsFilter.toLowerCase());
        }
        // not a false yet
        if (shouldAdd == null || shouldAdd) {
          if (!StringUtils.isBlank(daemonJobsCommonFilter)) {
            if (StringUtils.equals("INTERNAL_LOADER", daemonJobsCommonFilter)) {
              shouldAdd = jobName.toLowerCase().contains("sql_simple_")
                  || jobName.toLowerCase().contains("sql_group_list_")
                  || jobName.toLowerCase().contains("ldap_simple_")
                  || jobName.toLowerCase().contains("ldap_group_list_")
                  || jobName.toLowerCase().contains("ldap_groups_from_attributes_");
            } else {
              shouldAdd = jobName.toLowerCase().contains(daemonJobsCommonFilter.toLowerCase());
            }
          }
        }

        if (shouldAdd == null || shouldAdd) {
          allJobNamesAfterFilter.add(jobName);
        }
      }

      Collections.sort(allJobNamesAfterFilter);

      // see which jobs are not failsafe approved and need approval
      Set<String> jobNamesNeedApprovalNotApproved = GrouperFailsafe.retrieveJobNamesNeedApprovalNotApproved();

        if (!StringUtils.isBlank(daemonJobsStatusFilter)) {
          // i guess get all, and filter from there
          for (String jobName : allJobNamesAfterFilter) {

            boolean wasAdded = false;

            GuiDaemonJob guiDaemonJob = new GuiDaemonJob(jobName);

            if (StringUtils.equals("ENABLED", daemonJobsStatusFilter)) {
              if (guiDaemonJob.isEnabled()) {
                guiDaemonJobs.add(guiDaemonJob);
                wasAdded = true;
              }
            }
            if (!wasAdded && StringUtils.equals("DISABLED", daemonJobsStatusFilter)) {
              if (!guiDaemonJob.isEnabled()) {
                guiDaemonJobs.add(guiDaemonJob);
                wasAdded = true;
              }
            }
            if (!wasAdded && StringUtils.equals("RUNNING", daemonJobsStatusFilter)) {
              if (StringUtils.equals("RUNNING", guiDaemonJob.getState())) {
                guiDaemonJobs.add(guiDaemonJob);
                wasAdded = true;
              }
            }
            if (!wasAdded && StringUtils.equals("ANY_ERROR", daemonJobsStatusFilter)) {
              if ((guiDaemonJob.getOverallStatus() != null && guiDaemonJob.getOverallStatus().toLowerCase().contains("error"))
                      || (guiDaemonJob.getLastRunStatus() != null && guiDaemonJob.getLastRunStatus().toLowerCase().contains("error"))) {
                guiDaemonJobs.add(guiDaemonJob);
                wasAdded = true;
              }
            }
            if (!wasAdded && (StringUtils.equals(guiDaemonJob.getOverallStatus(), daemonJobsStatusFilter)
                      || (StringUtils.equals(guiDaemonJob.getLastRunStatus(), daemonJobsStatusFilter)))) {
              guiDaemonJobs.add(guiDaemonJob);
              wasAdded = true;
            }
          }

          //ok lets do paging
          GuiPaging guiPaging = adminContainer.getDaemonJobsGuiPaging();
          GrouperPagingTag2.processRequest(request, guiPaging, null, "pager.pagesize.daemon.default");
          guiPaging.setTotalRecordCount(guiDaemonJobs.size());

          // screen is too slow so let's fetch only 10 records
//          String pageSizeString = request.getParameter("pagingTagPageSize");
//          if (StringUtils.isBlank(pageSizeString) && guiPaging.getPageSize() > 10) {
//            guiPaging.setPageSize(10);
//          }

          guiDaemonJobs = GrouperUtil.batchList(guiDaemonJobs, guiPaging.getPageSize(), (guiPaging.getPageNumber() - 1));
        } else {
          GuiPaging guiPaging = adminContainer.getDaemonJobsGuiPaging();
          GrouperPagingTag2.processRequest(request, guiPaging, null, "pager.pagesize.daemon.default");
          guiPaging.setTotalRecordCount(allJobNamesAfterFilter.size());

          // screen is too slow so let's fetch only 10 records
//          String pageSizeString = request.getParameter("pagingTagPageSize");
//          if (StringUtils.isBlank(pageSizeString) && guiPaging.getPageSize() > 10) {
//            guiPaging.setPageSize(10);
//          }

          List<String> currentJobNames = GrouperUtil.batchList(allJobNamesAfterFilter, guiPaging.getPageSize(), (guiPaging.getPageNumber() - 1));

          for (String jobName : currentJobNames) {

            GuiDaemonJob guiDaemonJob = new GuiDaemonJob(jobName);
            guiDaemonJobs.add(guiDaemonJob);
          }
        }

      for (GuiDaemonJob guiDaemonJob : GrouperUtil.nonNull(guiDaemonJobs)) {
        guiDaemonJob.assignFailsafeNeedsApproval(jobNamesNeedApprovalNotApproved.contains(guiDaemonJob.getJobName()));
      }
      
      if (GrouperUtil.length(guiDaemonJobs) == 0) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, TextContainer.retrieveFromRequest().getText().get("daemonJobsNoResultsFound")));
      }
      
      adminContainer.setGuiDaemonJobs(guiDaemonJobs);
      
      return true;
    } catch (SchedulerException e) {
      throw new RuntimeException(e);
    }
  }
  
  /**
   * save an audit entry for a daemon job action
   * @param auditEntry
   */
  private static void daemonJobSaveAudit(final AuditEntry auditEntry) {
    HibernateSession.callbackHibernateSession(
        GrouperTransactionType.READ_WRITE_OR_USE_EXISTING, AuditControl.WILL_AUDIT,
          new HibernateHandler() {
              public Object callback(HibernateHandlerBean hibernateHandlerBean)
                  throws GrouperDAOException {
                auditEntry.saveOrUpdate(true);
                return null;
              }
        });
  }
  
  /**
   * show screen to add a new daemon 
   * @param request
   * @param response
   */
  public void addDaemon(final HttpServletRequest request, final HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();

    AdminContainer adminContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getAdminContainer();
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

    GrouperSession grouperSession = null;

    try {
      grouperSession = GrouperSession.start(loggedInSubject);
    
      //if the user is allowed
      if (!daemonJobsAllowed()) {
        return;
      }

      //only a sysadmin can add a daemon, so do not show or submit the form for a non sysadmin,
      //e.g. from a bookmarked or typed URL (the save also refuses it)
      if (!GrouperRequestContainer.retrieveFromRequestOrCreate().getAdminContainer().isCanAddDaemon()) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error,
            edu.internet2.middleware.grouper.app.daemon.GrouperDaemonCodeAuthorization.NOT_ALLOWED_MESSAGE));
        return;
      }

      String daemonConfigType = request.getParameter("daemonConfigType");
      String daemonConfigId = request.getParameter("daemonConfigId");
      String enable = request.getParameter("daemonConfigEnable");
      
      if (StringUtils.isNotBlank(daemonConfigType) && StringUtils.equals("loader", daemonConfigType)) {
        adminContainer.setGrouperDaemonLoader(true);
      }
      
      if (StringUtils.isNotBlank(daemonConfigType) && !StringUtils.equals("loader", daemonConfigType)) {

        if (!GrouperDaemonConfiguration.grouperDaemonConfigClassNames.contains(daemonConfigType)) {
          throw new RuntimeException("Invalid daemonConfigType "+daemonConfigType);
        }
        
        if (StringUtils.isBlank(daemonConfigId)) {
          guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error, 
              "#daemonConfigId",
              TextContainer.retrieveFromRequest().getText().get("grouperDaemonConfigCreateErrorConfigIdRequired")));
          return;
        }

        if (GrouperConfigHibernate.containsPasswordRelatedWords(daemonConfigId)) {
          guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error, 
              "#configId",
              TextContainer.retrieveFromRequest().getText().get("grouperConfigurationValidationConfigIdPasswordRelatedWords")));
        }

        Class<GrouperDaemonConfiguration> klass = (Class<GrouperDaemonConfiguration>) GrouperUtil.forName(daemonConfigType);
        GrouperDaemonConfiguration grouperDaemonConfiguration = (GrouperDaemonConfiguration) GrouperUtil.newInstance(klass);
        
        if (!grouperDaemonConfiguration.isMultiple()) {
          throw new RuntimeException("Configs can be added when multiple is set to true");
        }
        
        grouperDaemonConfiguration.setConfigId(daemonConfigId);
        
        String previousDaemonConfigId = request.getParameter("previousDaemonConfigId");
        String previousDaemonConfigType = request.getParameter("previousDaemonConfigType");
        if (StringUtils.isBlank(previousDaemonConfigId) 
            || !StringUtils.equals(daemonConfigType, previousDaemonConfigType)) {
          // first time loading the screen or
          // daemon config type changed
          // let's get values from config files/database
        } else {
          grouperDaemonConfiguration.populateConfigurationValuesFromUi(request);
        }
  
        GuiGrouperDaemonConfiguration guiGrouperDaemonConfiguration = GuiGrouperDaemonConfiguration.convertFromGrouperDaemonConfiguration(grouperDaemonConfiguration);
        guiGrouperDaemonConfiguration.setEnabled(GrouperUtil.booleanValue(enable));
        adminContainer.setGuiGrouperDaemonConfiguration(guiGrouperDaemonConfiguration);
        
      }
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId",
          "/WEB-INF/grouperUi2/admin/adminDaemonJobAdd.jsp"));
      
      } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
  }
  
  /**
   * submit daemon config
   * @param request
   * @param response
   */
  public void addDaemonSubmit(final HttpServletRequest request, final HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();

    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

    GrouperSession grouperSession = null;

    try {
      grouperSession = GrouperSession.start(loggedInSubject);
    
      //if the user is allowed
      if (!daemonJobsAllowed()) {
        return;
      }

      //only a sysadmin can add a daemon, so do not show or submit the form for a non sysadmin,
      //e.g. from a bookmarked or typed URL (the save also refuses it)
      if (!GrouperRequestContainer.retrieveFromRequestOrCreate().getAdminContainer().isCanAddDaemon()) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error,
            edu.internet2.middleware.grouper.app.daemon.GrouperDaemonCodeAuthorization.NOT_ALLOWED_MESSAGE));
        return;
      }

      String daemonConfigType = request.getParameter("daemonConfigType");
      String daemonConfigId = request.getParameter("daemonConfigId");
      String enable = request.getParameter("daemonConfigEnable");
      
      if (StringUtils.isBlank(daemonConfigId)) {
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error, "#daemonConfigId",
            TextContainer.retrieveFromRequest().getText().get("grouperDaemonConfigCreateErrorConfigIdRequired")));
        return;
      }
      
      if (StringUtils.isBlank(daemonConfigType)) {
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error, "#daemonTypeId",
            TextContainer.retrieveFromRequest().getText().get("grouperDaemonConfigCreateErrorConfigTypeRequired")));
        return;
      }
        
      if (!GrouperDaemonConfiguration.grouperDaemonConfigClassNames.contains(daemonConfigType)) {  
        throw new RuntimeException("Invalid daemonConfigType "+daemonConfigType);
      }

      Class<GrouperDaemonConfiguration> klass = (Class<GrouperDaemonConfiguration>) GrouperUtil.forName(daemonConfigType);
      GrouperDaemonConfiguration grouperDaemonConfiguration = (GrouperDaemonConfiguration) GrouperUtil.newInstance(klass);
      
      if (!grouperDaemonConfiguration.isMultiple()) {
        throw new RuntimeException("Configs can be added when multiple is set to true");
      }
      
      if (grouperDaemonConfiguration.isMultiple() && StringUtils.isNotBlank(daemonConfigId)) {
        grouperDaemonConfiguration.setConfigId(daemonConfigId);
      }
      
      if (grouperDaemonConfiguration.isMultiple() && 
          (!StringUtils.equals(enable, "true") && !StringUtils.equals(enable, "false"))) {
        throw new RuntimeException("enable value can be true or false only");
      }
      
      grouperDaemonConfiguration.populateConfigurationValuesFromUi(request);
      
      StringBuilder message = new StringBuilder();
      List<String> errorsToDisplay = new ArrayList<String>();
      Map<String, String> validationErrorsToDisplay = new HashMap<String, String>();
      
      grouperDaemonConfiguration.insertConfig(true, message, errorsToDisplay, validationErrorsToDisplay, new ArrayList<String>());
      
      if (errorsToDisplay.size() > 0 || validationErrorsToDisplay.size() > 0) {

        for (String errorToDisplay: errorsToDisplay) {
          guiResponseJs.addAction(GuiScreenAction.newMessageAppend(GuiMessageType.error, errorToDisplay));
        }
        for (String validationKey: validationErrorsToDisplay.keySet()) {
          guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error, validationKey, 
              validationErrorsToDisplay.get(validationKey)));
        }

        return;
      }
      
      int changesMade = GrouperLoader.scheduleJobs();
      if (grouperDaemonConfiguration.isMultiple() && enable.equals("false")) {
        Scheduler scheduler = GrouperLoader.schedulerFactory().getScheduler();
        String jobName = grouperDaemonConfiguration.getDaemonJobPrefix() + daemonConfigId;
        JobKey jobKey = new JobKey(jobName);
        scheduler.pauseJob(jobKey);
      }
      
      guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Admin.daemonJobs')"));
      
      guiResponseJs.addAction(GuiScreenAction.newMessageAppend(GuiMessageType.success, 
          TextContainer.retrieveFromRequest().getText().get("grouperDaemonConfigAddEditSuccess")));
            
      } catch (SchedulerException e) {
        throw new RuntimeException(e);
      } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
  }
  
  /**
   * delete a daemon config
   * @param request
   * @param response
   */
  public void deleteDaemon(final HttpServletRequest request, final HttpServletResponse response) {
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();

    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

    GrouperSession grouperSession = null;

    try {
      grouperSession = GrouperSession.start(loggedInSubject);

      //if the user is allowed
      if (!daemonJobsAllowed()) {
        return;
      }

      String jobName = request.getParameter("jobName");

      if (StringUtils.isBlank(jobName)) {
        throw new RuntimeException("jobName cannnot be blank");
      }
      if (!isJobNameValid(jobName)) {
        throw new RuntimeException("Invalid job name '" + jobName + "'");
      }

      GrouperDaemonConfiguration configToDelete = GrouperDaemonConfiguration.retrieveImplementationFromJobName(jobName);

      if (configToDelete.isMultiple() && StringUtils.isBlank(configToDelete.getConfigId())) {
        // every known job type can determine its configId; not expected to get here
        throw new RuntimeException("Unable to determine configId for job '" + jobName + "'");
      }

      configToDelete.deleteConfig(true);

      Scheduler scheduler = GrouperLoader.schedulerFactory().getScheduler();
      JobKey jobKey = new JobKey(jobName);
      scheduler.deleteJob(jobKey);

      guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Admin.daemonJobs')"));

      guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
          TextContainer.retrieveFromRequest().getText().get("grouperDaemonConfigDeleteSuccess")));

    } catch(SchedulerException e) {
      throw new RuntimeException("Error removing job from scheduler", e);
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }
  
  /**
   * show edit daemon config screen
   * @param request
   * @param response
   */
  public void editDaemon(final HttpServletRequest request, final HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();

    AdminContainer adminContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getAdminContainer();
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

    GrouperSession grouperSession = null;

    try {
      grouperSession = GrouperSession.start(loggedInSubject);

      //if the user is allowed
      if (!daemonJobsAllowed()) {
        return;
      }
      
      String jobName = request.getParameter("jobName");
      String enable = request.getParameter("daemonConfigEnable");
      // String daemonConfigType = request.getParameter("daemonConfigType");
      
      if (StringUtils.isBlank(jobName)) {
        throw new RuntimeException("jobName cannnot be blank");
      }

      if (!isJobNameValid(jobName)) {
        throw new RuntimeException("Invalid job name '" + jobName + "'");
      }

      // clear cache since the EL variables need to be cleared and other things
      GrouperDaemonConfiguration.clearImplementationJobNameCache();
      GrouperDaemonConfiguration configToEdit = GrouperDaemonConfiguration.retrieveImplementationFromJobName(jobName);

      // daemon is already set config id in retrieveImplementationFromJobName()
      //  String configId = jobName.substring(jobName.lastIndexOf("_")+1, jobName.length());
      //  if (configToEdit.isMultiple()) {
      //    configToEdit.setConfigId(configId);
      //  }
        
      String previousJobName = request.getParameter("previousJobName");
      
      // change was made on the form
      if (StringUtils.isNotBlank(previousJobName)) {
        configToEdit.populateConfigurationValuesFromUi(request);
      }
      
      GuiGrouperDaemonConfiguration guiGrouperDaemonConfiguration = GuiGrouperDaemonConfiguration.convertFromGrouperDaemonConfiguration(configToEdit);
      
      if (StringUtils.isBlank(enable)) {
        boolean isJobEnabled = new GuiDaemonJob(jobName).isShowMoreActionsDisable();
        guiGrouperDaemonConfiguration.setEnabled(GrouperUtil.booleanValue(isJobEnabled));
      } else {
        guiGrouperDaemonConfiguration.setEnabled(GrouperUtil.booleanValue(enable));
      }
      
      adminContainer.setGuiGrouperDaemonConfiguration(guiGrouperDaemonConfiguration);
      
      guiGrouperDaemonConfiguration.setJobName(jobName);
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId",
          "/WEB-INF/grouperUi2/admin/adminDaemonJobEdit.jsp"));

    } catch (SchedulerException re) {
      throw new RuntimeException("Failure looking up job name", re);
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }
  
  /**
   * submit daemon config
   * @param request
   * @param response
   */
  public void editDaemonSubmit(final HttpServletRequest request, final HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();

    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

    GrouperSession grouperSession = null;

    try {
      grouperSession = GrouperSession.start(loggedInSubject);
    
      //if the user is allowed
      if (!daemonJobsAllowed()) {
        return;
      }
      
      String daemonConfigId = request.getParameter("daemonConfigId");
      String jobName = request.getParameter("previousJobName");
      // String daemonConfigType = request.getParameter("daemonConfigType");
      
      if (StringUtils.isBlank(jobName)) {
        throw new RuntimeException("jobName cannnot be blank");
      }

      if (!isJobNameValid(jobName)) {
        throw new RuntimeException("Invalid job name '" + jobName + "'");
      }

      // clear cache since the EL variables need to be cleared and other things
      GrouperDaemonConfiguration.clearImplementationJobNameCache();
      GrouperDaemonConfiguration configToEdit = GrouperDaemonConfiguration.retrieveImplementationFromJobName(jobName);
      
      //  String configId = jobName.substring(jobName.lastIndexOf("_")+1, jobName.length());
      //  if (configToEdit.isMultiple()) {
      //    configToEdit.setConfigId(configId);
      //  }
      
      configToEdit.populateConfigurationValuesFromUi(request);
      
      StringBuilder message = new StringBuilder();
      List<String> errorsToDisplay = new ArrayList<String>();
      Map<String, String> validationErrorsToDisplay = new HashMap<String, String>();
      List<String> actionsPerformed = new ArrayList<String>();

      configToEdit.editConfig(true, message, errorsToDisplay, validationErrorsToDisplay, actionsPerformed);
      
      if (errorsToDisplay.size() > 0 || validationErrorsToDisplay.size() > 0) {

        for (String errorToDisplay: errorsToDisplay) {
          guiResponseJs.addAction(GuiScreenAction.newMessageAppend(GuiMessageType.error, errorToDisplay));
        }
        for (String validationKey: validationErrorsToDisplay.keySet()) {
          guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error, validationKey, 
              validationErrorsToDisplay.get(validationKey)));
        }

        return;
      }
      
      int changesMade = GrouperLoader.scheduleJobs();
      
      String enable = request.getParameter("daemonConfigEnable");
      Scheduler scheduler = GrouperLoader.schedulerFactory().getScheduler();
      JobKey jobKey = new JobKey(jobName);
      if ("false".equals(enable)) {
        scheduler.pauseJob(jobKey);
      } else {
        scheduler.resumeJob(jobKey);
      }
      
      guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Admin.viewLogs&jobName=" + GrouperUtil.escapeUrlEncode(jobName) + "')"));

      guiResponseJs.addAction(GuiScreenAction.newMessageAppend(GuiMessageType.success, 
          TextContainer.retrieveFromRequest().getText().get("grouperDaemonConfigAddEditSuccess")));
      
      
      } catch (SchedulerException e) {
        throw new RuntimeException("Error scheduling job");
      } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
  }
  
  public void jobHistoryChart(HttpServletRequest request, HttpServletResponse response) {
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();

    //initialize the bean
    GrouperRequestContainer.retrieveFromRequestOrCreate();
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

    GrouperSession grouperSession = null;

    try {
      grouperSession = GrouperSession.start(loggedInSubject);

      //if the user is allowed
      GrouperLoaderContainer grouperLoaderContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getGrouperLoaderContainer();
      boolean canSeeLoader = grouperLoaderContainer.isCanSeeLoader();

      if (!canSeeLoader) {
        
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("adminJobHistoryErrorNotAllowed")));
        guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
            "/WEB-INF/grouperUi2/index/indexMain.jsp"));
        return;
      }
      
      // todo return message if can't view

      jobHistoryChartHelper(request, response);

    //todo move this to the helper
    } catch (ParseException e) {
      throw new RuntimeException("Unable to parse date: " + e.getMessage());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  private void jobHistoryChartHelper(HttpServletRequest request, HttpServletResponse response) throws ParseException {
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

    //int maxLogs = GrouperUiConfig.retrieveConfig().propertyValueInt("uiV2.loader.logs.maxSize", 400);

    AdminContainer adminContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getAdminContainer();

    String dateFrom;
    if (!StringUtils.isEmpty(request.getParameter("dateFrom"))) {
      dateFrom = request.getParameter("dateFrom");
    } else {
      final Calendar cal = Calendar.getInstance();
      cal.add(Calendar.DATE, -1);
      DateFormat dateFormat = new SimpleDateFormat(GrouperUtil.DATE_FORMAT2);
      dateFrom = dateFormat.format(cal.getTime());
    }
    adminContainer.setGuiJobHistoryDateFrom(dateFrom);

    String timeFrom;
    if (!StringUtils.isEmpty(request.getParameter("timeFrom"))) {
      timeFrom = request.getParameter("timeFrom");
    } else {
      final Calendar cal = Calendar.getInstance();
      cal.add(Calendar.DATE, -1);
      DateFormat dateFormat = new SimpleDateFormat("HH:mm:ss");
      timeFrom = dateFormat.format(cal.getTime());
    }
    adminContainer.setGuiJobHistoryTimeFrom(timeFrom);

    // (throws ParseException)
    Date dateFromDate = new SimpleDateFormat(GrouperUtil.DATE_MINUTES_SECONDS_FORMAT).parse(dateFrom + " " + timeFrom);

    String dateTo;
    if (!StringUtils.isEmpty(request.getParameter("dateTo"))) {
      dateTo = request.getParameter("dateTo");
    } else {
      final Calendar cal = Calendar.getInstance();
      DateFormat dateFormat = new SimpleDateFormat(GrouperUtil.DATE_FORMAT2);
      dateTo = dateFormat.format(cal.getTime());
    }
    adminContainer.setGuiJobHistoryDateTo(dateTo);

    String timeTo;
    if (!StringUtils.isEmpty(request.getParameter("dateTo"))) {
      timeTo = request.getParameter("timeTo");
    } else {
      final Calendar cal = Calendar.getInstance();
      DateFormat dateFormat = new SimpleDateFormat("HH:mm:ss");
      timeTo = dateFormat.format(cal.getTime());
    }
    adminContainer.setGuiJobHistoryTimeTo(timeTo);

    // (throws ParseException)
    Date dateToDate = new SimpleDateFormat(GrouperUtil.DATE_MINUTES_SECONDS_FORMAT).parse(dateTo + " " + timeTo);

    String minElapsedString = !StringUtils.isEmpty(request.getParameter("minElapsedSeconds"))
      ? request.getParameter("minElapsedSeconds")
      : "5";
    adminContainer.setGuiJobHistoryMinimumElapsedSeconds(minElapsedString);
    int minElapsed = Integer.parseInt(minElapsedString);

    String namesLikeFilterString = request.getParameter("namesLikeFilter");
    adminContainer.setGuiJobHistoryNamesLikeFilter(namesLikeFilterString);

    Junction allCriteria = Restrictions.conjunction().add(
            Restrictions.disjunction().add(
                    Restrictions.ge("millis", minElapsed * 1000)).add(
                    Restrictions.isNull("millis"))
            ).add(
                    Restrictions.isNull("parentJobId")
            ).add(
                    Restrictions.disjunction().add(
                            Restrictions.between("startedTime", dateFromDate, dateToDate)).add(
                            Restrictions.between("lastUpdated", dateFromDate, dateToDate))
            );

    if (!GrouperUtil.isEmpty(namesLikeFilterString)) {
      Junction namesLikeCriteria = Restrictions.disjunction();
      String[] filterStrings = GrouperUtil.splitTrim(namesLikeFilterString, ",");
      for (int i = 0; i < filterStrings.length; ++i) {
        namesLikeCriteria.add(Restrictions.like("jobName", filterStrings[i]));
      }
      allCriteria.add(namesLikeCriteria);
    }

    QueryOptions queryOptions = new QueryOptions().sort(new QuerySort("startedTime", true));

    List<Hib3GrouperLoaderLog> loaderLogs = HibernateSession.byCriteriaStatic().options(queryOptions).list(Hib3GrouperLoaderLog.class, allCriteria);

    ArrayNode ganttJobs = GrouperUtil.jsonJacksonArrayNode();

    //add to the ordered array based on the first occurrence of the task, so it will be ordered by start time
    Set<String> ganttJobNameSet = new HashSet<>();
    List<String> ganttJobNameList = new ArrayList<>();

    final DateFormat dateFormat = new SimpleDateFormat(GrouperUtil.DATE_MINUTES_SECONDS_FORMAT);

    for (Hib3GrouperLoaderLog log : loaderLogs) {
      String jobShortName = log.getGroupNameFromJobName();
      Map<String, String> ganttJob = new HashMap<>();
      ganttJob.put("startDateString", log.getStartedTime() != null ? dateFormat.format(log.getStartedTime()) : "null");
      ganttJob.put("endDateString", log.getEndedTime() != null ? dateFormat.format(log.getEndedTime()) : "null");
      ganttJob.put("lastUpdatedDateString", log.getLastUpdated() != null ? dateFormat.format(log.getLastUpdated()) : "null");
      ganttJob.put("taskName", jobShortName);
      ganttJob.put("status", log.getStatus());

      if (!GrouperUtil.isBlank(log.getGroupUuid())) {
        ganttJob.put("url", "?operation=UiV2Group.viewGroup&groupId=" + log.getGroupUuid());
      }

      // job name and status are stored data (a group loader job name holds the group name):
      // UiV2AdminJobHistoryTooltip escapes them, the browser inserts the tooltip as HTML
      ganttJob.put("tooltip", UiV2AdminJobHistoryTooltip.tooltipHtml(log, ganttJob.get("startDateString"),
          ganttJob.get("endDateString"), ganttJob.get("lastUpdatedDateString"), TextContainer.retrieveFromRequest().getText()));

      ganttJobs.addPOJO(ganttJob);
      if (!ganttJobNameSet.contains(jobShortName)) {
        ganttJobNameList.add(jobShortName);
      }
    }

    Map<String, String> jobHistorySettings = new HashMap<>();
    jobHistorySettings.put("startDateString", dateFormat.format(dateFromDate));
    jobHistorySettings.put("endDateString", dateFormat.format(dateToDate));
    long hoursRange = TimeUnit.HOURS.convert(dateToDate.getTime() - dateFromDate.getTime(), TimeUnit.MILLISECONDS);
    if (hoursRange > 24 * 10) {
      jobHistorySettings.put("dateFormat", "%m-%d");
//    } else if (hoursRange > 36) {
//      jobHistorySettings.put("dateFormat", "%m-%d %H:%M");
    } else {
      jobHistorySettings.put("dateFormat", "%H:%M");
    }

    guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", "/WEB-INF/grouperUi2/admin/adminJobHistoryChart.jsp"));

    guiResponseJs.addAction(GuiScreenAction.newAssign("jobHistoryTasks", ganttJobs));

    guiResponseJs.addAction(GuiScreenAction.newAssign("jobHistoryTaskNames", ganttJobNameList));

    guiResponseJs.addAction(GuiScreenAction.newAssign("jobHistoryChartSettings", jobHistorySettings));

    guiResponseJs.addAction(GuiScreenAction.newScript("jobHistoryChartInit()"));

    //guiResponseJs.addAction(GuiScreenAction.newScript("gantt(tasks);"));
  }

  /**
   * view the logs filter for the daemon job
   * @param request
   * @param response
   */
  public void viewLogsFilter(HttpServletRequest request, HttpServletResponse response) {
  
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
    
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
      
      //if the user is allowed: check before the job and the actions menu are rendered, so a user who
      //cannot see daemon jobs cannot see a job's state and actions menu
      if (!daemonJobsAllowed()) {
        return;
      }

      String jobName = request.getParameter("jobName");
      
      AdminContainer adminContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getAdminContainer();
      List<GuiDaemonJob> guiDaemonJobs = new ArrayList<GuiDaemonJob>();
      guiDaemonJobs.add(new GuiDaemonJob(jobName));
      adminContainer.setGuiDaemonJobs(guiDaemonJobs);
      
      viewLogsHelperSetup(request, response, true);

      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#adminDaemonJobsMoreActionsId", 
          "/WEB-INF/grouperUi2/admin/adminDaemonJobsViewLogsMoreActions.jsp"));
      
      viewLogsHelper(request, response);
      
    } catch (RuntimeException re) {
      if (GrouperUiUtils.vetoHandle(GuiResponseJs.retrieveGuiResponseJs(), re)) {
        return;
      }
      throw re;
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  private void viewLogsHelperSetup(HttpServletRequest request, HttpServletResponse response, boolean formSubmission) {
    
    //if the user is allowed
    if (!daemonJobsAllowed()) {
      return;
    }

    String jobName = request.getParameter("jobName");
    
    AdminContainer adminContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getAdminContainer();

    boolean showSubJobs = false;
    if (formSubmission) {
      showSubJobs = StringUtils.equals("true", request.getParameter("showSubjobsName"));
    } else {
      if ("CHANGE_LOG_changeLogTempToChangeLog".equals(jobName) || "CHANGE_LOG_consumer_compositeMemberships".equals(jobName)) {
        showSubJobs = true;
      }
    }
    
    adminContainer.setDaemonLogsShowSubJobs(showSubJobs);
  }
  
  /**
   * view logs from filter or not
   * @param request 
   * @param response 
   */
  private void viewLogsHelper(HttpServletRequest request, HttpServletResponse response) {

    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
    
    //if the user is allowed
    if (!daemonJobsAllowed()) {
      return;
    }

    String jobName = request.getParameter("jobName");

    AdminContainer adminContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getAdminContainer();

    List<Criterion> criterionList = new ArrayList<Criterion>();

    if (adminContainer.isDaemonLogsShowSubJobs()) {

      criterionList.add(HibUtils.listCritOr(
          Restrictions.eq("jobName", jobName),
          Restrictions.eq("parentJobName", jobName)
          ));

    } else {

      criterionList.add(Restrictions.eq("jobName", jobName));
      
    }
    
    

    {
      String startTimeFrom = request.getParameter("startTimeFromName");
      
      if (!StringUtils.isBlank(startTimeFrom)) {
        Timestamp startTimeFromTimestamp = UiV2GrouperLoader.convertFormInputToTimestamp(startTimeFrom);
        if (startTimeFromTimestamp != null) {
          criterionList.add(Restrictions.ge("startedTime", startTimeFromTimestamp));
        }
      }
    }

    {
      String startTimeTo = request.getParameter("startTimeToName");
      
      if (!StringUtils.isBlank(startTimeTo)) {
        Timestamp startTimeToTimestamp = UiV2GrouperLoader.convertFormInputToTimestamp(startTimeTo);
        if (startTimeToTimestamp != null) {
          criterionList.add(Restrictions.le("startedTime", startTimeToTimestamp));
        }
      }
    }

    {
      String endTimeFrom = request.getParameter("endTimeFromName");
      
      if (!StringUtils.isBlank(endTimeFrom)) {
        Timestamp endTimeFromTimestamp = UiV2GrouperLoader.convertFormInputToTimestamp(endTimeFrom);
        if (endTimeFromTimestamp != null) {
          criterionList.add(Restrictions.ge("endedTime", endTimeFromTimestamp));
        }
      }
    }

    {
      String endTimeTo = request.getParameter("endTimeToName");
      
      if (!StringUtils.isBlank(endTimeTo)) {
        Timestamp endTimeToTimestamp = UiV2GrouperLoader.convertFormInputToTimestamp(endTimeTo);
        if (endTimeToTimestamp != null) {
          criterionList.add(Restrictions.le("endedTime", endTimeToTimestamp));
        }
      }
    }

    {
      String lastUpdateTimeFrom = request.getParameter("lastUpdateTimeFromName");
      
      if (!StringUtils.isBlank(lastUpdateTimeFrom)) {
        Timestamp lastUpdateTimeFromTimestamp = UiV2GrouperLoader.convertFormInputToTimestamp(lastUpdateTimeFrom);
        if (lastUpdateTimeFromTimestamp != null) {
          criterionList.add(Restrictions.ge("lastUpdated", lastUpdateTimeFromTimestamp));
        }
      }
    }

    {
      String lastUpdateTimeTo = request.getParameter("lastUpdateTimeToName");
      
      if (!StringUtils.isBlank(lastUpdateTimeTo)) {
        Timestamp lastUpdateTimeToTimestamp = UiV2GrouperLoader.convertFormInputToTimestamp(lastUpdateTimeTo);
        if (lastUpdateTimeToTimestamp != null) {
          criterionList.add(Restrictions.le("lastUpdated", lastUpdateTimeToTimestamp));
        }
      }
    }

    String statusFilter = request.getParameter("daemonLogsStatusFilter");
    if (!GrouperUtil.isBlank(statusFilter)) {
      switch (statusFilter) {
        case "CONFIG_ERROR":
        case "ERROR_FAILSAFE":
        case "RUNNING":
        case "STARTED":
        case "SUBJECT_PROBLEMS":
        case "SUCCESS":
        case "WARNING":
          criterionList.add(Restrictions.eq("status", statusFilter));
          break;
        case "ANY_ERROR":
          criterionList.add(Restrictions.or(
                  Restrictions.eq("status", "ERROR"),
                  Restrictions.eq("status", "ERROR_FAILSAFE"),
                  Restrictions.eq("status", "SUBJECT_PROBLEMS"),
                  Restrictions.eq("status", "WARNING")
          ));
          break;
        default:
          break;
      }
    }

    if (org.apache.commons.lang3.StringUtils.equals("true", request.getParameter("filterZeroCountTotal"))) {
      criterionList.add(Restrictions.ne("totalCount", 0));
    }
    if (org.apache.commons.lang3.StringUtils.equals("true", request.getParameter("filterZeroCountCrud"))) {
      criterionList.add(Restrictions.or(
              Restrictions.ne("insertCount", 0),
              Restrictions.ne("updateCount", 0),
              Restrictions.ne("deleteCount", 0),
              Restrictions.ne("unresolvableSubjectCount", 0)
      ));
    }

    QueryOptions queryOptions = null;
    
    {
      int maxLogs = GrouperUiConfig.retrieveConfig().propertyValueInt("uiV2.loader.logs.maxSize", 400);
      
      String numberOfRows = request.getParameter("numberOfRowsName");
      numberOfRows = StringUtils.trimToNull(numberOfRows);
      
      if (!StringUtils.isBlank(numberOfRows)) {
        
        try {
          maxLogs = GrouperUtil.intValue(numberOfRows);
          
          int maxMaxLogs = GrouperUiConfig.retrieveConfig().propertyValueInt("uiV2.loader.logs.maxMaxSize", 5000);
          if (maxLogs > maxMaxLogs) {
            maxLogs = maxMaxLogs;
            guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
                TextContainer.retrieveFromRequest().getText().get("grouperLoaderLogsNumberOfRowsOverMax") + " " + maxLogs));
            
          }
          
        } catch (Exception e) {
          LOG.info("Not an integer: '" + numberOfRows + "'", e);
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
              TextContainer.retrieveFromRequest().getText().get("grouperLoaderLogsCannotParseNumberOfRows") + " " + GrouperUtil.xmlEscape(numberOfRows)));
        }
        
      }
      
      queryOptions = QueryOptions.create("startedTime", false, 1, maxLogs);
      
      
    }
    
    Criterion allCriteria = HibUtils.listCrit(criterionList);
    
    List<Hib3GrouperLoaderLog> loaderLogs = HibernateSession.byCriteriaStatic()
      .options(queryOptions).list(Hib3GrouperLoaderLog.class, allCriteria);

    List<GuiHib3GrouperLoaderLog> guiLoaderLogs = GuiHib3GrouperLoaderLog.convertFromHib3GrouperLoaderLogs(loaderLogs);
    
    adminContainer.setGuiHib3GrouperLoaderLogs(guiLoaderLogs);
    
    guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperLoaderLogsResultsId", 
        "/WEB-INF/grouperUi2/admin/adminDaemonJobsViewLogsResults.jsp"));

  }
  
  /**
   * view the logs for the daemon job
   * @param request
   * @param response
   */
  public void viewLogs(HttpServletRequest request, HttpServletResponse response) {
  
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
  
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
      
      //if the user is allowed: check before the job lookup and before the logs page and the actions
      //menu are rendered, so a user who cannot see daemon jobs cannot probe job names or see a job's
      //state and actions menu
      if (!daemonJobsAllowed()) {
        return;
      }

      String jobName = request.getParameter("jobName");
      if (!isJobNameValid(jobName)) {
        throw new RuntimeException("Invalid job name '" + jobName + "'");
      }

      AdminContainer adminContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getAdminContainer();
      List<GuiDaemonJob> guiDaemonJobs = new ArrayList<GuiDaemonJob>();
      guiDaemonJobs.add(new GuiDaemonJob(jobName));
      
      // see which jobs are not failsafe approved and need approval
      Set<String> jobNamesNeedApprovalNotApproved = GrouperFailsafe.retrieveJobNamesNeedApprovalNotApproved();
      
      for (GuiDaemonJob guiDaemonJob : GrouperUtil.nonNull(guiDaemonJobs)) {
        guiDaemonJob.assignFailsafeNeedsApproval(jobNamesNeedApprovalNotApproved.contains(guiDaemonJob.getJobName()));
      }
      
      viewLogsHelperSetup(request, response, false);

      adminContainer.setGuiDaemonJobs(guiDaemonJobs);
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/admin/adminDaemonJobsViewLogs.jsp"));
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#adminDaemonJobsMoreActionsId", 
          "/WEB-INF/grouperUi2/admin/adminDaemonJobsViewLogsMoreActions.jsp"));
      
      viewLogsHelper(request, response);
    } catch (SchedulerException re) {
      throw new RuntimeException("Failure looking up job name", re);
    } catch (RuntimeException re) {
      if (GrouperUiUtils.vetoHandle(GuiResponseJs.retrieveGuiResponseJs(), re)) {
        return;
      }
      throw re;
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * Chart data for the daemon performance graph
   * @param date the started time of each run (epoch seconds)
   * @param millis how long that run took in milliseconds
   */
  public record DaemonPerformanceChartData(List<Long> date, List<Long> millis) {}

  /**
   * show the daemon performance chart page
   * @param request
   * @param response
   */
  public void viewPerformanceChart(HttpServletRequest request, HttpServletResponse response) {

    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();

    GrouperSession grouperSession = null;

    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

    try {
      grouperSession = GrouperSession.start(loggedInSubject);

      //if the user is allowed: same check as viewPerformanceChartResults and viewLogs, so a user who
      //cannot see daemon jobs cannot probe job names or see a job's state and actions menu
      if (!daemonJobsAllowed()) {
        return;
      }

      String jobName = request.getParameter("jobName");
      if (!isJobNameValid(jobName)) {
        throw new RuntimeException("Invalid job name '" + jobName + "'");
      }

      AdminContainer adminContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getAdminContainer();
      List<GuiDaemonJob> guiDaemonJobs = new ArrayList<GuiDaemonJob>();
      guiDaemonJobs.add(new GuiDaemonJob(jobName));

      // see which jobs are not failsafe approved and need approval
      Set<String> jobNamesNeedApprovalNotApproved = GrouperFailsafe.retrieveJobNamesNeedApprovalNotApproved();

      for (GuiDaemonJob guiDaemonJob : GrouperUtil.nonNull(guiDaemonJobs)) {
        guiDaemonJob.assignFailsafeNeedsApproval(jobNamesNeedApprovalNotApproved.contains(guiDaemonJob.getJobName()));
      }

      viewLogsHelperSetup(request, response, false);

      adminContainer.setGuiDaemonJobs(guiDaemonJobs);

      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId",
          "/WEB-INF/grouperUi2/admin/adminDaemonJobsPerformanceChart.jsp"));

      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#adminDaemonJobsMoreActionsId",
          "/WEB-INF/grouperUi2/admin/adminDaemonJobsViewLogsMoreActions.jsp"));

    } catch (SchedulerException re) {
      throw new RuntimeException("Failure looking up job name", re);
    } catch (RuntimeException re) {
      if (GrouperUiUtils.vetoHandle(GuiResponseJs.retrieveGuiResponseJs(), re)) {
        return;
      }
      throw re;
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * compute and render the daemon performance chart (or export the data)
   * @param request
   * @param response
   */
  public void viewPerformanceChartResults(HttpServletRequest request, HttpServletResponse response) {

    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();

    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

    GrouperSession grouperSession = null;

    try {
      grouperSession = GrouperSession.start(loggedInSubject);

      //if the user is allowed
      if (!daemonJobsAllowed()) {
        return;
      }

      String jobName = request.getParameter("jobName");
      if (!isJobNameValid(jobName)) {
        throw new RuntimeException("Invalid job name '" + jobName + "'");
      }

      // some jobs (e.g. change log) record their run millis on subjobs (parentJobName), not the
      // overall job row.  Mirror the logs screen so we include those runs.
      boolean showSubJobs = StringUtils.equals("true", request.getParameter("showSubjobsName"))
          || "CHANGE_LOG_changeLogTempToChangeLog".equals(jobName)
          || "CHANGE_LOG_consumer_compositeMemberships".equals(jobName);

      Date dateFromDate;
      Date dateToDate;

      if ("absolute".equals(request.getParameter("dateRangeType"))) {
        // absolute dates are formatted by the date picker as ISO
        DateTimeFormatter formatter = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

        if (!GrouperUtil.isEmpty(request.getParameter("dateFromAbsolute"))) {
          String dateFromString = request.getParameter("dateFromAbsolute");
          try {
            GrouperUtil.assertNotIncompleteDateTime(dateFromString);
            LocalDateTime localDateTime = LocalDateTime.parse(dateFromString, formatter);
            dateFromDate = Date.from(localDateTime.atZone(ZoneId.systemDefault()).toInstant());
          } catch (Exception e) {
            guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error, "#dateFromAbsoluteId",
                TextContainer.retrieveFromRequest().getText().get("groupHistoryChartTimePeriodFromInvalid")));
            return;
          }
        } else {
          dateFromDate = null;
        }

        if (!GrouperUtil.isEmpty(request.getParameter("dateToAbsolute"))) {
          String dateToString = request.getParameter("dateToAbsolute");
          try {
            GrouperUtil.assertNotIncompleteDateTime(dateToString);
            LocalDateTime localDateTime = LocalDateTime.parse(dateToString, formatter);
            dateToDate = Date.from(localDateTime.atZone(ZoneId.systemDefault()).toInstant());
          } catch (Exception e) {
            guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error, "#dateToAbsoluteId",
                TextContainer.retrieveFromRequest().getText().get("groupHistoryChartTimePeriodToInvalid")));
            return;
          }
        } else {
          dateToDate = new Date();
        }
      } else {
        // assume relative
        int defaultRelativeDays = -1 * GrouperUiConfig.retrieveConfig().propertyValueInt("grouperUi.daemonPerformanceChart.defaultDays", 7);
        String dateFromRelative = request.getParameter("dateFromRelative");
        int dateFromRelativeValue = GrouperUtil.isEmpty(dateFromRelative) ? defaultRelativeDays : -1 * Integer.parseInt(dateFromRelative);
        String dateScale = request.getParameter("dateFromRelativeScale");

        dateFromDate = GrouperUiUtils.offsetCalendar(
                null,
                dateFromRelativeValue,
                GrouperUtil.isEmpty(request.getParameter("dateFromRelativeScale")) ? "days" : dateScale);

        dateToDate = new Date();
      }

      // if there was no input start date, use the earliest run for this job
      if (dateFromDate == null) {
        List<Criterion> earliestCriteria = new ArrayList<Criterion>();
        if (showSubJobs) {
          earliestCriteria.add(HibUtils.listCritOr(
              Restrictions.eq("jobName", jobName),
              Restrictions.eq("parentJobName", jobName)));
        } else {
          earliestCriteria.add(Restrictions.eq("jobName", jobName));
        }
        earliestCriteria.add(Restrictions.ne("status", "STARTED"));
        earliestCriteria.add(Restrictions.isNotNull("startedTime"));

        List<Hib3GrouperLoaderLog> earliestLogs = HibernateSession.byCriteriaStatic()
            .options(QueryOptions.create("startedTime", true, 1, 1))
            .list(Hib3GrouperLoaderLog.class, HibUtils.listCrit(earliestCriteria));

        if (GrouperUtil.length(earliestLogs) == 0 || earliestLogs.get(0).getStartedTime() == null) {
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.info,
              TextContainer.retrieveFromRequest().getText().get("daemonPerformanceChartNoData")));
          return;
        }

        dateFromDate = new Date(earliestLogs.get(0).getStartedTime().getTime());
      }

      int maxLogs = GrouperUiConfig.retrieveConfig().propertyValueInt("uiV2.loader.logs.maxMaxSize", 5000);

      List<Criterion> criterionList = new ArrayList<Criterion>();
      if (showSubJobs) {
        criterionList.add(HibUtils.listCritOr(
            Restrictions.eq("jobName", jobName),
            Restrictions.eq("parentJobName", jobName)));
      } else {
        criterionList.add(Restrictions.eq("jobName", jobName));
      }
      criterionList.add(Restrictions.ne("status", "STARTED"));
      criterionList.add(Restrictions.isNotNull("millis"));
      criterionList.add(Restrictions.ge("startedTime", new Timestamp(dateFromDate.getTime())));
      criterionList.add(Restrictions.le("startedTime", new Timestamp(dateToDate.getTime())));

      List<Hib3GrouperLoaderLog> loaderLogs = HibernateSession.byCriteriaStatic()
          .options(QueryOptions.create("startedTime", true, 1, maxLogs))
          .list(Hib3GrouperLoaderLog.class, HibUtils.listCrit(criterionList));

      List<Long> dateData = new ArrayList<Long>();
      List<Long> millisData = new ArrayList<Long>();

      for (Hib3GrouperLoaderLog loaderLog : GrouperUtil.nonNull(loaderLogs)) {
        if (loaderLog.getStartedTime() == null || loaderLog.getMillis() == null) {
          continue;
        }
        dateData.add(loaderLog.getStartedTime().getTime() / 1000);
        millisData.add((long) loaderLog.getMillis().intValue());
      }

      if (dateData.size() == 0) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.info,
            TextContainer.retrieveFromRequest().getText().get("daemonPerformanceChartNoData")));
        return;
      }

      DaemonPerformanceChartData daemonPerformanceData = new DaemonPerformanceChartData(dateData, millisData);

      if ("export".equals(request.getParameter("action"))) {
        exportDaemonPerformanceToBrowser(response, jobName, daemonPerformanceData);
        throw new ControllerDone();
      }

      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperDaemonPerformanceChartDivId",
          "/WEB-INF/grouperUi2/admin/adminDaemonJobsPerformanceChartContents.jsp"));

      guiResponseJs.addAction(GuiScreenAction.newAssign("daemonPerformanceData", daemonPerformanceData));

      guiResponseJs.addAction(GuiScreenAction.newScript("drawDaemonPerformanceChartD3()"));

    } catch (SchedulerException e) {
      throw new RuntimeException("Failure looking up job name", e);
    } catch (NumberFormatException e) {
      throw new RuntimeException("Unable to parse integer: " + e.getMessage());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * export the daemon performance chart data as CSV
   * @param response
   * @param jobName
   * @param performanceData date slices (epoch seconds) and millis for each run
   */
  public static void exportDaemonPerformanceToBrowser(HttpServletResponse response, String jobName, DaemonPerformanceChartData performanceData) {
    response.setContentType(HttpContentType.TEXT_CSV.getContentType());

    String fileName = "daemonPerformance_" + GrouperUiUtils.stripNonFilenameChars(jobName) + ".csv";

    response.setHeader("Content-Disposition", "inline;filename=\"" + fileName + "\"");

    PrintWriter out;
    try {
      out = response.getWriter();
    } catch (Exception e) {
      throw new RuntimeException("Can't get response.getWriter: ", e);
    }

    CSVFormat csvFileFormat = CSVFormat.DEFAULT.withQuoteMode(QuoteMode.ALL);

    DateFormat dateFormat = new SimpleDateFormat(GrouperUtil.DATE_MINUTES_SECONDS_FORMAT);

    try {
      CSVPrinter csvPrinter = new CSVPrinter(out, csvFileFormat);

      csvPrinter.printRecord("Row", "Started", "Millis");

      for (int c = 0; c < performanceData.date().size(); c++) {
        String dateString = dateFormat.format(performanceData.date().get(c) * 1000);
        csvPrinter.printRecord(c + 1, dateString, performanceData.millis().get(c));
      }

      csvPrinter.close();

    } catch (IOException e) {
      throw new RuntimeException("Can't get CSVPrinter: ", e);
    }
  }

  /**
   * 
   */
  private void instrumentationGraphResultsHelper(List<InstrumentationDataInstance> instances, long displayIncrement, String filterDate) {
    
    Map<String, Map<String, Long>> formattedData = new TreeMap<String, Map<String, Long>>();
    Set<String> daysWithData = new TreeSet<String>();
      
    long firstTime = 9999999999999L;
    long lastTime = 0L;
    
    SimpleDateFormat sdfDateTimeUTC = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
    sdfDateTimeUTC.setTimeZone(TimeZone.getTimeZone("UTC"));
    SimpleDateFormat sdfDateUTC = new SimpleDateFormat("yyyy-MM-dd");
    sdfDateUTC.setTimeZone(TimeZone.getTimeZone("UTC"));
    
    Map<String, Set<Long>> allStartTimesByType = new HashMap<String, Set<Long>>();

    for (InstrumentationDataInstance instance : instances) {
      List<InstrumentationDataInstanceCounts> instanceCountsList = instance.getCounts();
        
      for (InstrumentationDataInstanceCounts instanceCounts : instanceCountsList) {
        for (String type : instanceCounts.getCounts().keySet()) {
          Long count = instanceCounts.getCounts().get(type);
          
          long startTime = (instanceCounts.getStartTime().getTime() / displayIncrement) * displayIncrement;
          
          String formattedDateTimeUTC = sdfDateTimeUTC.format(new Date(startTime));
          String formattedDateUTC = sdfDateUTC.format(new Date(startTime));
          daysWithData.add(formattedDateUTC);
          
          if (StringUtils.isEmpty(filterDate) || filterDate.equals(formattedDateUTC)) {
            if (formattedData.get(type) == null) {
              formattedData.put(type, new TreeMap<String, Long>());
              allStartTimesByType.put(type, new HashSet<Long>());
            }
            
            if (formattedData.get(type).get(formattedDateTimeUTC) == null) {
              formattedData.get(type).put(formattedDateTimeUTC, 0L);
              
              firstTime = Math.min(startTime, firstTime);
              lastTime = Math.max(startTime, lastTime);
              allStartTimesByType.get(type).add(startTime);
            }
            
            formattedData.get(type).put(formattedDateTimeUTC, formattedData.get(type).get(formattedDateTimeUTC) + count);
          }
        }
      }
    }
    
    // fill in any gaps with 0s
    for (String type : formattedData.keySet()) {
      for (long i = firstTime; i <= lastTime; i = i + displayIncrement) {
        if (!allStartTimesByType.get(type).contains(i)) {
          String formattedDateUTC = sdfDateTimeUTC.format(new Date(i));
          formattedData.get(type).put(formattedDateUTC, 0L);
        }
      }
    }
    
    AdminContainer adminContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getAdminContainer();
    adminContainer.setGuiInstrumentationGraphResults(formattedData);
    adminContainer.setGuiInstrumentationDaysWithData(daysWithData);
  }

  /**
   * when the source id changes fill in subject ids etc
   * @param request
   * @param response
   */
  public void subjectApiDiagnosticsSourceIdChanged(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
    GrouperSession grouperSession = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);

      //if the user allowed
      if (!subjectApiDiagnosticsAllowed()) {
        return;
      }

      final String sourceId = request.getParameter("subjectApiSourceIdName");

      String subjectId = null;
      String subjectIdentifier = null;
      String searchString = null;
      
      if (!StringUtils.isBlank(sourceId)) {
        
        Source source = SourceManager.getInstance().getSource(sourceId);
        
        if (source == null) {
          throw new RuntimeException("Cant find source by id: '" + sourceId + "'");
        }
        
        SubjectSourceContainer subjectSourceContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getSubjectSourceContainer();
        subjectSourceContainer.setSource(source);
        subjectSourceContainer.setSubjectSourceId(sourceId);
        
        subjectId = source.getInitParam("subjectIdToFindOnCheckConfig");
        subjectId = StringUtils.defaultIfBlank(subjectId, "someSubjectId");

        subjectIdentifier = source.getInitParam("subjectIdentifierToFindOnCheckConfig");
        subjectIdentifier = StringUtils.defaultIfBlank(subjectIdentifier, "someSubjectIdentifier");

        searchString = source.getInitParam("stringToFindOnCheckConfig");
        searchString = StringUtils.defaultIfBlank(searchString, "first last");
        
        if (subjectSourceContainer.isDisabledGrouperDataFieldSource()) {
          List<Source> allSources = new ArrayList<Source>(SubjectFinder.getSources(true));
          List<Source> otherSources = new ArrayList<Source>();
          for (Source theSource : allSources) {
            if (!"g:gsa".equals(theSource.getId()) &&
                !"g:isa".equals(theSource.getId()) &&
                !"grouperEntities".equals(theSource.getId()) &&
                !"grouperExternal".equals(theSource.getId())) {
              otherSources.add(theSource);
            }
          }
          
          Collections.sort(otherSources, new Comparator<Source>() {

            @Override
            public int compare(Source o1, Source o2) {
              return GrouperUtil.compare(o1.getId().toLowerCase(), o2.getId().toLowerCase());
            }
          });
          
          subjectSourceContainer.setSources(otherSources);
        }
      }
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/admin/adminSubjectApiDiagnostics.jsp"));
      
      // change the textfields
      guiResponseJs.addAction(GuiScreenAction.newFormFieldValue("subjectIdName", subjectId));
      guiResponseJs.addAction(GuiScreenAction.newFormFieldValue("subjectIdentifierName", subjectIdentifier));
      guiResponseJs.addAction(GuiScreenAction.newFormFieldValue("searchStringName", searchString));
      
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * combo filter
   * @param request
   * @param response
   */
  public void subjectApiDiagnosticsActAsCombo(HttpServletRequest request, HttpServletResponse response) {

    //run the combo logic
    DojoComboLogic.logic(request, response, new DojoComboQueryLogicBase<Subject>() {

      /**
       */
      @Override
      public Subject lookup(HttpServletRequest localRequest, GrouperSession grouperSessionPrevious, final String query) {

        //when we refer to subjects in the dropdown, we will use a sourceId / subject tuple
        
        return (Subject)GrouperSession.callbackGrouperSession(grouperSessionPrevious.internal_getRootSession(), new GrouperSessionHandler() {
          
          public Object callback(GrouperSession grouperSession) throws GrouperSessionException {
            Subject subject = null;
            
            if (query != null && query.contains("||")) {
              String sourceId = GrouperUtil.prefixOrSuffix(query, "||", true);
              String subjectId = GrouperUtil.prefixOrSuffix(query, "||", false);
              subject =  SubjectFinder.findByIdOrIdentifierAndSource(subjectId, sourceId, false);
            } else {
              subject = SubjectFinder.findByIdOrIdentifierAndSource(query, SubjectHelper.nonGroupSources(), false);
            }
            
            return subject;
          }
        });
      

      }

      /**
       * 
       */
      @SuppressWarnings("unchecked")
      @Override
      public Collection<Subject> search(final HttpServletRequest localRequest, 
          final GrouperSession grouperSessionPrevious, final String query) {
        
        return (Collection<Subject>)GrouperSession.callbackGrouperSession(grouperSessionPrevious.internal_getRootSession(), new GrouperSessionHandler() {
          
          public Object callback(GrouperSession grouperSession) throws GrouperSessionException {
            Collection<Subject> results = 
                SubjectFinder.findPage(query, SubjectHelper.nonGroupSources()).getResults();
            return results;
          }
        });
      
      }

      /**
       * 
       * @param t
       * @return source with id
       */
      @Override
      public String retrieveId(GrouperSession grouperSession, Subject t) {
        return t.getSourceId() + "||" + t.getId();
      }
      
      /**
       * 
       */
      @Override
      public String retrieveLabel(GrouperSession grouperSession, Subject t) {
        return new GuiSubject(t).getScreenLabelLong();
      }

      /**
       * 
       */
      @Override
      public String retrieveHtmlLabel(GrouperSession grouperSession, Subject t) {
        String value = new GuiSubject(t).getScreenLabelLongWithIcon();
        return value;
      }

      /**
       * 
       */
      @Override
      public String initialValidationError(HttpServletRequest localRequest, GrouperSession grouperSession) {

        //MCH 20140316
        //Group group = retrieveGroupHelper(request, AccessPrivilege.UPDATE).getGroup();
        //
        //if (group == null) {
        //  
        //  return "Not allowed to edit group";
        //}
        //
        return null;
      }
    });

              
  }
  
  /**
   * 
   * @return true if ok, false if not allowed
   */
  private boolean subjectApiDiagnosticsAllowed() {
    
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
    
    AdminContainer adminContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getAdminContainer();
    
    //if the user allowed
    if (!adminContainer.isSubjectApiDiagnosticsShow()) {
      guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
          TextContainer.retrieveFromRequest().getText().get("adminSubjectApiDiagnosticsErrorNotAllowed")));
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/index/indexMain.jsp"));
      return false;
    }
    return true;

  }
  
  /**
   * 
   * @return true if ok, false if not allowed
   */
  private boolean instrumentationAllowed() {
    
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
    
    AdminContainer adminContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getAdminContainer();
    
    //if the user allowed
    if (!adminContainer.isInstrumentationShow()) {
      guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
          TextContainer.retrieveFromRequest().getText().get("adminInstrumentationErrorNotAllowed")));
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/index/indexMain.jsp"));
      return false;
    }
    return true;

  }
  
  /**
   * 
   * @return true if ok, false if not allowed
   */
  private boolean daemonJobsAllowed() {
    
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
    
    AdminContainer adminContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getAdminContainer();
    
    //if the user allowed
    if (!adminContainer.isDaemonJobsShow()) {
      guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
          TextContainer.retrieveFromRequest().getText().get("adminDaemonJobsErrorNotAllowed")));
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/index/indexMain.jsp"));
      return false;
    }
    return true;

  }
  
  /**
   * run
   * @param request
   * @param response
   */
  public void subjectApiDiagnosticsRun(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    //initialize the bean
    GrouperRequestContainer.retrieveFromRequestOrCreate();
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
    
    GrouperSession grouperSession = null;
    
    try {
      
      grouperSession = GrouperSession.start(loggedInSubject);
      
      //if the user allowed
      if (!subjectApiDiagnosticsAllowed()) {
        return;
      }
      
      Subject actAsSubject = null;
      { 
        String actAsComboName = StringUtils.trim(request.getParameter("actAsComboName"));
        if (!StringUtils.isBlank(actAsComboName)) {
          GrouperSession.stopQuietly(grouperSession);
          grouperSession = GrouperSession.startRootSession();
          try {
            if (actAsComboName != null && actAsComboName.contains("||")) {
              String theSourceId = GrouperUtil.prefixOrSuffix(actAsComboName, "||", true);
              String theSubjectId = GrouperUtil.prefixOrSuffix(actAsComboName, "||", false);
              actAsSubject =  SubjectFinder.findByIdOrIdentifierAndSource(theSubjectId, theSourceId, true);
            } else {
              actAsSubject = SubjectFinder.findByIdOrIdentifierAndSource(actAsComboName, SubjectHelper.nonGroupSources(), true);
            }
            
          } finally {
            GrouperSession.stopQuietly(grouperSession);
          }
        }
      }
      
      //if there is an act as, use that, otherwise logged in
      grouperSession = GrouperSession.start(GrouperUtil.defaultIfNull(actAsSubject, loggedInSubject));
      
      String sourceId = StringUtils.trim(request.getParameter("subjectApiSourceIdName"));
      String subjectId = StringUtils.trim(request.getParameter("subjectIdName"));
      String subjectIdentifier = StringUtils.trim(request.getParameter("subjectIdentifierName"));
      String searchString = StringUtils.trim(request.getParameter("searchStringName"));
      String oldSourceId = StringUtils.trim(request.getParameter("otherSubjectApiSourceIdId"));
      
      StringBuilder subjectApiReport = new SubjectSourceDiagnostics().assignSourceId(sourceId)
          .assignOldSourceId(oldSourceId)
          .assignSubjectId(subjectId).assignSubjectIdentifier(subjectIdentifier).assignSearchString(searchString)
          .subjectSourceDiagnostics();
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtml("#subjectApiDiagnosticsResultsId", subjectApiReport.toString()));
      
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }
  
  private boolean isJobNameValid(String jobName) throws SchedulerException {
    return GrouperLoader.schedulerFactory().getScheduler().checkExists(new JobKey(jobName));
  }
}
