package edu.internet2.middleware.grouper.app.loader;

import java.sql.Timestamp;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;

import edu.internet2.middleware.grouper.app.loader.db.Hib3GrouperLoaderLog;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;

/**
 * <pre>
 * GRP-7640: keep the last_updated column of a running job's grouper_loader_log row fresh.
 *
 * GrouperLoader.isJobRunning() (and so claimJobIfNotRunning()) only treats a STARTED or RUNNING row as running
 * if last_updated is within loader.assumeJobKilledIfNoUpdateInSecondsV2.  Jobs that loop for a long time (e.g. the
 * change log jobs, which log their progress on subjob rows) do not update their overall row until they end, so
 * after that window another run could claim the job if Quartz cluster recovery released the non-concurrent block.
 *
 * This runs a daemon thread that updates only last_updated, and only while the row is STARTED or RUNNING, so it does
 * not overwrite the job's own updates or a status set by another process (e.g. the scheduler check daemon).
 * The interval is a quarter of loader.assumeJobKilledIfNoUpdateInSecondsV2 (at least one second) so it always stays
 * inside that window.
 * </pre>
 */
public class GrouperLoaderLogHeartbeat {

  /**
   * logger
   */
  private static final Log LOG = GrouperUtil.getLog(GrouperLoaderLogHeartbeat.class);

  /**
   * id of the grouper_loader_log row to keep fresh
   */
  private final String loaderLogId;

  /**
   * lock to wait on between heartbeats, notified when stopped
   */
  private final Object lock = new Object();

  /**
   * set when the heartbeat should stop
   */
  private volatile boolean done = false;

  /**
   * heartbeat thread
   */
  private Thread thread = null;

  /**
   * @param loaderLogId1
   */
  private GrouperLoaderLogHeartbeat(String loaderLogId1) {
    this.loaderLogId = loaderLogId1;
  }

  /**
   * @return the thread, for testing
   */
  Thread getThread() {
    return this.thread;
  }

  /**
   * @return millis between heartbeats: a quarter of loader.assumeJobKilledIfNoUpdateInSecondsV2, at least one second
   */
  public static long heartbeatIntervalMillis() {
    int assumeJobKilledIfNoUpdateInSeconds = GrouperLoaderConfig.retrieveConfig().propertyValueInt("loader.assumeJobKilledIfNoUpdateInSecondsV2", 50);
    return Math.max(1000L, (assumeJobKilledIfNoUpdateInSeconds * 1000L) / 4);
  }

  /**
   * set last_updated to now if the row is still STARTED or RUNNING
   * @param loaderLogId
   * @return the number of rows updated
   */
  public static int refreshLastUpdated(String loaderLogId) {
    return new GcDbAccess().sql("update grouper_loader_log set last_updated = ? where id = ? and status in ('STARTED', 'RUNNING')")
        .addBindVar(new Timestamp(System.currentTimeMillis()))
        .addBindVar(loaderLogId)
        .executeSql();
  }

  /**
   * start a heartbeat for this loader log row.  Call stop() in a finally block when the job is done
   * @param hib3GrouperLoaderLog must already be stored
   * @return the heartbeat, or null if the loader log is not stored
   */
  public static GrouperLoaderLogHeartbeat start(Hib3GrouperLoaderLog hib3GrouperLoaderLog) {
    if (hib3GrouperLoaderLog == null || StringUtils.isBlank(hib3GrouperLoaderLog.getId())) {
      return null;
    }

    final GrouperLoaderLogHeartbeat heartbeat = new GrouperLoaderLogHeartbeat(hib3GrouperLoaderLog.getId());
    final long intervalMillis = heartbeatIntervalMillis();

    heartbeat.thread = new Thread(new Runnable() {

      @Override
      public void run() {
        while (true) {
          synchronized (heartbeat.lock) {
            if (!heartbeat.done) {
              try {
                heartbeat.lock.wait(intervalMillis);
              } catch (InterruptedException ie) {
                return;
              }
            }
            if (heartbeat.done) {
              return;
            }
          }
          try {
            refreshLastUpdated(heartbeat.loaderLogId);
          } catch (RuntimeException re) {
            // keep going, the next heartbeat might work (e.g. the database was briefly unavailable)
            LOG.error("Error refreshing last_updated of grouper_loader_log id: " + heartbeat.loaderLogId, re);
          }
        }
      }
    }, "grouperLoaderLogHeartbeat_" + hib3GrouperLoaderLog.getJobName());

    heartbeat.thread.setDaemon(true);
    heartbeat.thread.start();
    return heartbeat;
  }

  /**
   * stop the heartbeat and wait for its thread to end
   * @param heartbeat can be null
   */
  public static void stop(GrouperLoaderLogHeartbeat heartbeat) {
    if (heartbeat == null) {
      return;
    }
    synchronized (heartbeat.lock) {
      heartbeat.done = true;
      heartbeat.lock.notifyAll();
    }
    if (heartbeat.thread != null) {
      try {
        // do not interrupt, the thread might be in a jdbc call.  dont wait forever if the database is hung
        heartbeat.thread.join(60000);
      } catch (InterruptedException ie) {
        // ignore
      }
    }
  }
}
