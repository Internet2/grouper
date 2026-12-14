package edu.internet2.middleware.grouper.app.reports;

import static edu.internet2.middleware.grouper.app.reports.GrouperReportConfigAttributeNames.GROUPER_REPORT_CONFIG_ATTRIBUTE_NAME;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.apache.commons.logging.Log;
import org.quartz.DisallowConcurrentExecution;

import edu.internet2.middleware.grouper.GroupFinder;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.StemFinder;
import edu.internet2.middleware.grouper.app.loader.GrouperDaemonUtils;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderStatus;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderType;
import edu.internet2.middleware.grouper.app.loader.OtherJobBase;
import edu.internet2.middleware.grouper.app.loader.db.Hib3GrouperLoaderLog;
import edu.internet2.middleware.grouper.app.workflow.GrouperWorkflowInstanceService;
import edu.internet2.middleware.grouper.exception.GrouperSessionException;
import edu.internet2.middleware.grouper.file.GrouperFileInstanceReferences;
import edu.internet2.middleware.grouper.misc.GrouperObject;
import edu.internet2.middleware.grouper.misc.GrouperSessionHandler;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;

@DisallowConcurrentExecution
public class GrouperReportClearJob extends OtherJobBase {
  
  /** logger */
  private static final Log LOG = GrouperUtil.getLog(GrouperReportClearJob.class);

  @Override
  public OtherJobOutput run(OtherJobInput otherJobInput) {
    
    int instancesDeleted = clearOldReports();
    
    // emailed group members exports: delete the whole stale export (config and job too), the
    // instance cleanup above leaves the config and job behind
    int exportsDeleted = GroupMembersExportRequestLimiter.deleteStaleExports();

    // GRP-7677: report and workflow files in grouper_file which no instance points to
    int orphanFilesDeleted = deleteOrphanFiles();
    
    otherJobInput.getHib3GrouperLoaderLog().store();
    otherJobInput.getHib3GrouperLoaderLog().setJobMessage("Deleted "+instancesDeleted+" of grouper reports, "
        + exportsDeleted + " stale group members exports, " + orphanFilesDeleted + " report and workflow files no instance points to");
    
    return null;
  }
  
  
  /**
   * run the daemon
   * @param args
   */
  public static void main(String[] args) {
    runDaemonStandalone();
  }
  
  /**
   * run standalone
   */
  public static void runDaemonStandalone() {
    GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {

      @Override
      public Object callback(GrouperSession grouperSession) throws GrouperSessionException {
        Hib3GrouperLoaderLog hib3GrouperLoaderLog = new Hib3GrouperLoaderLog();
        
        hib3GrouperLoaderLog.setHost(GrouperUtil.hostname());
        String jobName = "OTHER_JOB_reportsClearDaemon";

        hib3GrouperLoaderLog.setJobName(jobName);
        hib3GrouperLoaderLog.setJobType(GrouperLoaderType.OTHER_JOB.name());
        hib3GrouperLoaderLog.setStatus(GrouperLoaderStatus.STARTED.name());
        hib3GrouperLoaderLog.store();
        
        OtherJobInput otherJobInput = new OtherJobInput();
        otherJobInput.setJobName(jobName);
        otherJobInput.setHib3GrouperLoaderLog(hib3GrouperLoaderLog);
        otherJobInput.setGrouperSession(grouperSession);
        new GrouperReportClearJob().run(otherJobInput);
        return null;
      }
    });
  }
  
  /** grouper_file rows deleted per batch */
  private static final int ORPHAN_FILE_DELETE_BATCH_SIZE = 100;

  /** only files older than this are deleted: a report or workflow file is saved just before its instance */
  private static final long ORPHAN_FILE_MIN_AGE_MILLIS = 24L * 60 * 60 * 1000;

  /**
   * GRP-7677: delete report and workflow files in grouper_file which no report or workflow instance points to and
   * which are more than a day old (or have no created time).  They were left when instances were deleted before
   * deleting an instance also deleted its file, and cannot be read.  Only for reports or workflow if their instance
   * attributes exist, else the files in use are not known
   * @return the number of rows deleted
   */
  public static int deleteOrphanFiles() {
    int deleted = 0;
    if (GrouperFileInstanceReferences.reportAttributesExist()) {
      deleted += deleteOrphanFiles(GrouperReportLogic.GROUPER_REPORT_SYSTEM_NAME,
          GrouperFileInstanceReferences.reportFileKeys().keySet());
    }
    if (GrouperFileInstanceReferences.workflowAttributesExist()) {
      deleted += deleteOrphanFiles(GrouperWorkflowInstanceService.GROUPER_WORKFLOW_SYSTEM_NAME,
          GrouperFileInstanceReferences.workflowFileKeys().keySet());
    }
    return deleted;
  }

  /**
   * @param systemName grouper_file system_name
   * @param fileIdsInUse ids (and other pointers) the instances point to
   * @return the number of rows deleted
   */
  private static int deleteOrphanFiles(String systemName, Set<String> fileIdsInUse) {
    long createdBeforeMicros = (System.currentTimeMillis() - ORPHAN_FILE_MIN_AGE_MILLIS) * 1000L;
    List<String> fileIds = new GcDbAccess().sql("select id from grouper_file where system_name = ? "
        + "and (created_on_micros < ? or created_on_micros is null)")
        .addBindVar(systemName).addBindVar(createdBeforeMicros).selectList(String.class);

    List<List<Object>> batchBindVars = new ArrayList<List<Object>>();
    int deleted = 0;
    for (String fileId : GrouperUtil.nonNull(fileIds)) {
      if (fileIdsInUse.contains(fileId)) {
        continue;
      }
      List<Object> bindVars = new ArrayList<Object>();
      bindVars.add(fileId);
      bindVars.add(systemName);
      batchBindVars.add(bindVars);
      if (batchBindVars.size() == ORPHAN_FILE_DELETE_BATCH_SIZE) {
        deleted += deleteOrphanFileBatch(batchBindVars);
        batchBindVars.clear();
      }
    }
    if (batchBindVars.size() > 0) {
      deleted += deleteOrphanFileBatch(batchBindVars);
    }
    if (deleted > 0) {
      LOG.info("Deleted " + deleted + " " + systemName + " files in grouper_file which no instance points to");
    }
    return deleted;
  }

  /**
   * @param batchBindVars id, system name
   * @return rows deleted
   */
  private static int deleteOrphanFileBatch(List<List<Object>> batchBindVars) {
    int[] results = new GcDbAccess().sql("delete from grouper_file where id = ? and system_name = ?")
        .batchBindVars(batchBindVars).executeBatchSql();
    int deleted = 0;
    for (int i = 0; results != null && i < results.length; i++) {
      // some drivers report SUCCESS_NO_INFO (less than 0): count it as deleted
      deleted += results[i] < 0 ? 1 : results[i];
    }
    return deleted;
  }

  /**
   * delete report instances that are old
   * @return number of deleted report instances
   */
  protected static int clearOldReports() {
    
    if (!GrouperReportSettings.grouperReportsEnabled()) {
      LOG.info("grouper reports are not enabled. not going to run the grouper reports clear job");
      return 0;
    }
    
    List<GrouperObject> grouperObjects = new ArrayList<GrouperObject>(new StemFinder().assignAttributeCheckReadOnAttributeDef(false)
        .assignNameOfAttributeDefName(GrouperReportSettings.reportConfigStemName()+":"+GROUPER_REPORT_CONFIG_ATTRIBUTE_NAME)
        .findStems());
    
    GrouperDaemonUtils.stopProcessingIfJobPaused();

    grouperObjects.addAll(new ArrayList<GrouperObject>(new GroupFinder().assignAttributeCheckReadOnAttributeDef(false)
        .assignNameOfAttributeDefName(GrouperReportSettings.reportConfigStemName()+":"+GROUPER_REPORT_CONFIG_ATTRIBUTE_NAME)
        .findGroups()));

    GrouperDaemonUtils.stopProcessingIfJobPaused();

    return clearOldReports(grouperObjects);
    
  }
  
  /**
   * @param grouperObjects
   * @return number of deleted reports
   */
  private static int clearOldReports(List<GrouperObject> grouperObjects) {
    
    int totalInstancesCleared = 0;
    for (GrouperObject grouperObject: grouperObjects) {
      GrouperDaemonUtils.stopProcessingIfJobPaused();

      List<GrouperReportConfigurationBean> reportConfigs = GrouperReportConfigService.getGrouperReportConfigs(grouperObject);
      
      for (GrouperReportConfigurationBean configBean: reportConfigs) {
        List<GrouperReportInstance> reportInstances = GrouperReportInstanceService.getReportInstances(grouperObject, configBean.getAttributeAssignmentMarkerId());
        int instancesClearedPerConfig = deleteOldInstances(new ArrayList<>(reportInstances));
        totalInstancesCleared = totalInstancesCleared + instancesClearedPerConfig;
      }
      
    }
    
    return totalInstancesCleared;
    
  }
  
  /**
   * pick old reports from given list of instances and delete them
   * @param reportInstances
   * @return number of deleted reports
   */
  private static int deleteOldInstances(List<GrouperReportInstance> reportInstances) {
    
    sortInstancesByReportGeneratedTime(reportInstances);
    int instancesCleared = 0;
    // only keep 100 instances; delete rest
    if (reportInstances.size() > 100) {
      List<GrouperReportInstance> toBeDeleted = reportInstances.subList(100, reportInstances.size());
      GrouperReportInstanceService.deleteReportInstances(toBeDeleted);
      instancesCleared = instancesCleared + toBeDeleted.size();
      reportInstances.subList(100, reportInstances.size()).clear();
    }
    
    // delete instances that were generated more than 30 days ago
    for (GrouperReportInstance reportInstance: reportInstances) {
      long reportGeneratedTime = reportInstance.getReportInstanceMillisSince1970();
      long today = new Date().getTime();
      long diff = today - reportGeneratedTime;
      long diffInDays = TimeUnit.DAYS.convert(diff, TimeUnit.MILLISECONDS);
      if (diffInDays > 30) {
        GrouperReportInstanceService.deleteReportInstances(Arrays.asList(reportInstance));
        instancesCleared = instancesCleared + 1;
      }
    }
    
    return instancesCleared;
    
  }
  
  /**
   * @param instances
   */
  private static void sortInstancesByReportGeneratedTime(List<GrouperReportInstance> instances) {
    
    instances.sort(new Comparator<GrouperReportInstance>() {
      @Override
      public int compare(GrouperReportInstance o1, GrouperReportInstance o2) {
        return new Long(o1.getReportInstanceMillisSince1970()).compareTo(new Long(o2.getReportInstanceMillisSince1970()));
      }
    });
    
  }
  
}
