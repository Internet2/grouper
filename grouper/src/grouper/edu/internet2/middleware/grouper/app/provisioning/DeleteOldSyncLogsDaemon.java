package edu.internet2.middleware.grouper.app.provisioning;

import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.quartz.DisallowConcurrentExecution;

import edu.internet2.middleware.grouper.app.loader.GrouperDaemonUtils;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderConfig;
import edu.internet2.middleware.grouper.app.loader.OtherJobBase;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncLogDao;
import edu.internet2.middleware.grouperClient.util.GrouperClientUtils;

@DisallowConcurrentExecution
public class DeleteOldSyncLogsDaemon extends OtherJobBase {

  @Override
  public OtherJobOutput run(OtherJobInput otherJobInput) {

    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();
    
    try {
      String jobName = otherJobInput.getJobName();
      // jobName = OTHER_JOB_deleteOldSyncLogs
      jobName = GrouperClientUtils.stripPrefix(jobName, "OTHER_JOB_");
  
      int keepEntriesForSeconds = GrouperLoaderConfig.retrieveConfig().propertyValueInt("otherJob." + jobName + ".keepEntriesForSeconds", 604800);
      
      debugMap.put("keepEntriesForSeconds", keepEntriesForSeconds);
      
      if (keepEntriesForSeconds < 0) {
        return null;
      }
      long millisSince1970beforeWhichDelete = System.currentTimeMillis() - (keepEntriesForSeconds * 1000L);
      
      List<String> idsToDelete = new GcDbAccess().sql("select id from grouper_sync_log where last_updated < ?").addBindVar(new Timestamp(millisSince1970beforeWhichDelete)).selectList(String.class);

      debugMap.put("idsToDeleteSize", GrouperUtil.length(idsToDelete));
      GrouperDaemonUtils.stopProcessingIfJobPaused();

      if (GrouperUtil.length(idsToDelete) > 0) {
        int deleted = GcGrouperSyncLogDao.internal_logDeleteByIds(idsToDelete);
        debugMap.put("deleted", deleted);
        otherJobInput.getHib3GrouperLoaderLog().setDeleteCount(deleted);
      }        
      
    } finally {
      // the daemon logs screen shows the job message, not the job description.  If there is an exception, the
      // stack trace is appended to the message by OtherJobBase
      otherJobInput.getHib3GrouperLoaderLog().setJobMessage(GrouperUtil.mapToString(debugMap));
    }
    return null;
  }

}
