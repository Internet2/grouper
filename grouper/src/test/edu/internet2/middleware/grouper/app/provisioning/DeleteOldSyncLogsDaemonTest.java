package edu.internet2.middleware.grouper.app.provisioning;

import java.sql.Timestamp;

import edu.internet2.middleware.grouper.app.loader.GrouperLoaderConfig;
import edu.internet2.middleware.grouper.app.loader.OtherJobBase.OtherJobInput;
import edu.internet2.middleware.grouper.app.loader.db.Hib3GrouperLoaderLog;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSync;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncDao;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncJob;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncLog;
import junit.textui.TestRunner;

/**
 * test the daemon which deletes old sync logs
 */
public class DeleteOldSyncLogsDaemonTest extends GrouperTest {

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new DeleteOldSyncLogsDaemonTest("testKeepMoreThan24Days"));
  }

  /**
   * @param name
   */
  public DeleteOldSyncLogsDaemonTest(String name) {
    super(name);
  }

  /**
   * 30 days in millis does not fit in an int, only logs older than that should be deleted
   */
  public void testKeepMoreThan24Days() {
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put(
        "otherJob.deleteOldSyncLogs.keepEntriesForSeconds", "" + (30 * 24 * 60 * 60));

    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveOrCreateByProvisionerName(null, "junitDeleteOldSyncLogs");
    GcGrouperSyncJob gcGrouperSyncJob = gcGrouperSync.getGcGrouperSyncJobDao().jobRetrieveOrCreateBySyncType("junitDeleteOldSyncLogs");

    String idNow = createLog(gcGrouperSync, gcGrouperSyncJob, 0);
    String id20days = createLog(gcGrouperSync, gcGrouperSyncJob, 20);
    String id29days = createLog(gcGrouperSync, gcGrouperSyncJob, 29);
    String id31days = createLog(gcGrouperSync, gcGrouperSyncJob, 31);

    Hib3GrouperLoaderLog hib3GrouperLoaderLog = new Hib3GrouperLoaderLog();
    OtherJobInput otherJobInput = new OtherJobInput();
    otherJobInput.setJobName("OTHER_JOB_deleteOldSyncLogs");
    otherJobInput.setHib3GrouperLoaderLog(hib3GrouperLoaderLog);
    new DeleteOldSyncLogsDaemon().run(otherJobInput);

    assertEquals(hib3GrouperLoaderLog.getJobMessage(), 1, countLog(idNow));
    assertEquals(hib3GrouperLoaderLog.getJobMessage(), 1, countLog(id20days));
    assertEquals(hib3GrouperLoaderLog.getJobMessage(), 1, countLog(id29days));
    assertEquals(hib3GrouperLoaderLog.getJobMessage(), 0, countLog(id31days));
  }

  /**
   * @param gcGrouperSync
   * @param gcGrouperSyncJob
   * @param daysOld
   * @return the id of the log
   */
  private static String createLog(GcGrouperSync gcGrouperSync, GcGrouperSyncJob gcGrouperSyncJob, int daysOld) {
    GcGrouperSyncLog gcGrouperSyncLog = gcGrouperSync.getGcGrouperSyncLogDao().logCreateByOwnerId(gcGrouperSyncJob.getId());
    gcGrouperSync.getGcGrouperSyncLogDao().internal_logStore(gcGrouperSyncLog);
    // storing sets last updated to now
    new GcDbAccess().sql("update grouper_sync_log set last_updated = ? where id = ?")
        .addBindVar(new Timestamp(System.currentTimeMillis() - daysOld * 24L * 60 * 60 * 1000))
        .addBindVar(gcGrouperSyncLog.getId()).executeSql();
    return gcGrouperSyncLog.getId();
  }

  /**
   * @param id
   * @return 1 if the log exists, 0 if not
   */
  private static int countLog(String id) {
    return new GcDbAccess().sql("select count(1) from grouper_sync_log where id = ?").addBindVar(id).select(int.class);
  }

}
