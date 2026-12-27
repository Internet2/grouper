package edu.internet2.middleware.grouper.app.loader;

import java.lang.ref.WeakReference;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;

import edu.internet2.middleware.grouper.app.loader.db.Hib3GrouperLoaderLog;
import edu.internet2.middleware.grouper.cache.GrouperCacheDatabase;
import edu.internet2.middleware.grouper.cache.GrouperCacheDatabaseClear;
import edu.internet2.middleware.grouper.cache.GrouperCacheDatabaseClearInput;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;

public class GrouperDaemonUtils {

  private static final Log LOG = GrouperUtil.getLog(GrouperDaemonUtils.class);
  
  private static ThreadLocal<WeakReference<Hib3GrouperLoaderLog>> threadLocalHib3GrouperLoaderLogOverall = new InheritableThreadLocal<>();

  private static Map<String, Date> pausedRunningJobs = new ConcurrentHashMap<String, Date>();
  
  /**
   * grouper_loader_log id of a run that should stop, to the millis since 1970 when this JVM received the request.
   * A run is identified by its loader log id so a stop only affects the run the user picked, not a later run of the job.
   * Entries stay until they expire, so every later checkpoint in that run throws too, even if the code catches the first exception
   */
  private static Map<String, Long> stopRequestedLoaderLogIds = new ConcurrentHashMap<String, Long>();

  /**
   * forget stop requests after this long. Loader log ids are unique, so an old entry can never match another run
   */
  private static final long STOP_REQUEST_EXPIRE_MILLIS = 7L * 24 * 60 * 60 * 1000;

  /**
   * custom cache name in grouper_cache_instance used to tell the daemon JVMs to stop a run.
   * The full cache name is custom__grouperDaemonStopJob____ followed by the grouper_loader_log id of the run
   */
  public static final String STOP_JOB_CACHE_NAME = "grouperDaemonStopJob";

  /**
   * grouper_loader_log ids are uuids without dashes, allow a little more but nothing that could break the cache name
   */
  private static final Pattern LOADER_LOG_ID_PATTERN = Pattern.compile("^[A-Za-z0-9\\-]{1,40}$");

  /**
   * if the stop job listener is registered with the cache database in this JVM
   */
  private static boolean stopJobListenerRegistered = false;

  private static boolean daemonPausedJobsCheckThreadShouldStop = false;

  private static Thread daemonPausedJobsCheckThread = new Thread(new Runnable() {

    @Override
    public void run() {
      while (true) {
        try {
          String sql = "select distinct gqft.job_name from grouper_QZ_TRIGGERS gqt, grouper_QZ_FIRED_TRIGGERS gqft where gqt.job_name=gqft.job_name and gqft.state='EXECUTING' and (gqt.trigger_state = 'PAUSED' or gqt.trigger_state='PAUSED_BLOCKED') and gqt.trigger_name not like 'MT_%'";
          
          GcDbAccess gcDbAccess = new GcDbAccess();
          List<String> currentPausedRunningJobs = gcDbAccess.sql(sql.toString()).selectList(String.class);
          Long currentTimeInMillis = System.currentTimeMillis();
          for (String jobName : pausedRunningJobs.keySet()) {
            if (!currentPausedRunningJobs.contains(jobName)) {
              pausedRunningJobs.remove(jobName);
            }
          }
          
          for (String jobName : currentPausedRunningJobs) {
            if (!pausedRunningJobs.containsKey(jobName)) {
              pausedRunningJobs.put(jobName, new Date(currentTimeInMillis));
            }
          }
        } catch (Exception e) {
          LOG.warn("Exception checking for paused jobs", e);
        }
        
        try {
          Thread.sleep(10000);
        } catch (InterruptedException e) {
          // ignore
        }
        
        if (daemonPausedJobsCheckThreadShouldStop) {
          break;
        }
      }
    }
  });
  
  public static void startDaemonPausedJobsCheckThread() {
    daemonPausedJobsCheckThreadShouldStop = false;
    if (daemonPausedJobsCheckThread.isAlive()) {
      return;
    }
    daemonPausedJobsCheckThread.setDaemon(true);
    daemonPausedJobsCheckThread.start();
  }
  
  /**
   * Throw an exception if the job running in this thread was disabled (paused in Quartz) after it started, or if this run
   * was stopped (e.g. from the UI).  Long running jobs call this at checkpoints so they end soon after a disable or stop.
   */
  public static void stopProcessingIfJobPaused() {
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = GrouperDaemonUtils.getThreadLocalHib3GrouperLoaderLogOverall();
    if (hib3GrouperLoaderLog == null) {
      return;
    }

    String loaderLogId = hib3GrouperLoaderLog.getId();
    if (loaderLogId != null && stopRequestedLoaderLogIds.containsKey(loaderLogId)) {
      throw new RuntimeException("Job " + hib3GrouperLoaderLog.getJobName() + " (grouper_loader_log id " + loaderLogId
          + ") was stopped.  This was likely done from the UI.");
    }

    if (hib3GrouperLoaderLog.getStartedTime() == null || hib3GrouperLoaderLog.getJobName() == null) {
      // can't do anything here
      return;
    }
    
    Date dateWhenDetectedPausedRunning = pausedRunningJobs.get(hib3GrouperLoaderLog.getJobName());
    
    if (dateWhenDetectedPausedRunning != null) {
      if (hib3GrouperLoaderLog.getStartedTime().getTime() < dateWhenDetectedPausedRunning.getTime()) {
        throw new RuntimeException("Job " + hib3GrouperLoaderLog.getJobName() + " is marked as disabled (paused in Quartz).  This was likely done from the UI.");
      }
    }
  }
  
  /**
   * @param loaderLogId
   * @return true if the id looks like a grouper_loader_log id
   */
  public static boolean isLoaderLogIdValid(String loaderLogId) {
    return loaderLogId != null && LOADER_LOG_ID_PATTERN.matcher(loaderLogId).matches();
  }

  /**
   * @param jobName
   * @return the grouper_loader_log id of the run of this job in progress (STARTED or RUNNING), or null if none
   */
  public static String retrieveRunningLoaderLogId(String jobName) {
    List<String> ids = new GcDbAccess().sql("select id from grouper_loader_log where job_name = ? and status in ('STARTED', 'RUNNING') "
        + "order by started_time desc")
        .addBindVar(jobName).selectList(String.class);
    return GrouperUtil.length(ids) == 0 ? null : ids.get(0);
  }

  /**
   * @param jobName
   * @param loaderLogId
   * @return true if this grouper_loader_log row is a run of this job that is in progress (STARTED or RUNNING)
   */
  public static boolean isRunInProgress(String jobName, String loaderLogId) {
    if (!isLoaderLogIdValid(loaderLogId)) {
      return false;
    }
    int count = new GcDbAccess().sql("select count(1) from grouper_loader_log where id = ? and job_name = ? and status in ('STARTED', 'RUNNING')")
        .addBindVar(loaderLogId).addBindVar(jobName).select(int.class);
    return count > 0;
  }

  /**
   * Ask whichever daemon JVM is running this run of a job to stop it.  This can be called from any JVM (e.g. the UI).
   * The daemon JVMs see the request within grouper.cache.database.checkIncrementalAfterSeconds (default 10 seconds),
   * and the run stops at its next checkpoint (stopProcessingIfJobPaused())
   * @param loaderLogId grouper_loader_log id of the run to stop
   */
  public static void requestStopJob(String loaderLogId) {
    if (!isLoaderLogIdValid(loaderLogId)) {
      throw new RuntimeException("Invalid grouper_loader_log id: '" + loaderLogId + "'");
    }
    // false so this JVM also gets the notification, in case the daemon runs in the same JVM as the UI
    GrouperCacheDatabase.notifyDatabaseOfCacheUpdate("custom__" + STOP_JOB_CACHE_NAME + "____" + loaderLogId, false);
  }

  /**
   * Record that a run should stop at its next checkpoint, in this JVM
   * @param loaderLogId
   */
  static void recordStopRequest(String loaderLogId) {
    long now = System.currentTimeMillis();
    Iterator<Map.Entry<String, Long>> iterator = stopRequestedLoaderLogIds.entrySet().iterator();
    while (iterator.hasNext()) {
      Map.Entry<String, Long> entry = iterator.next();
      if (now - entry.getValue() > STOP_REQUEST_EXPIRE_MILLIS) {
        iterator.remove();
      }
    }
    stopRequestedLoaderLogIds.put(loaderLogId, now);
  }

  /**
   * @param loaderLogId
   * @return true if this JVM has a stop request for this run
   */
  static boolean isStopRequested(String loaderLogId) {
    return stopRequestedLoaderLogIds.containsKey(loaderLogId);
  }

  /**
   * Listen for stop requests from other JVMs.  Call this when the daemon starts.  Calling it again does nothing
   */
  public static synchronized void registerStopJobListener() {
    if (stopJobListenerRegistered) {
      return;
    }
    GrouperCacheDatabase.customRegisterDatabaseClearable(STOP_JOB_CACHE_NAME, new GrouperCacheDatabaseClear() {

      @Override
      public void clear(GrouperCacheDatabaseClearInput grouperCacheDatabaseClearInput) {
        String cacheName = grouperCacheDatabaseClearInput.getCacheName();
        String loaderLogId = StringUtils.removeStart(cacheName, STOP_JOB_CACHE_NAME + "____");
        if (StringUtils.equals(cacheName, loaderLogId) || !isLoaderLogIdValid(loaderLogId)) {
          LOG.warn("Ignoring invalid stop job request: '" + cacheName + "'");
          return;
        }
        LOG.warn("Stop requested for grouper_loader_log id: " + loaderLogId);
        recordStopRequest(loaderLogId);
      }
    });
    stopJobListenerRegistered = true;
  }

  public static void stopDaemonPausedJobsCheckThread() {
    daemonPausedJobsCheckThreadShouldStop = true;
    
    while (true) {
      if (!daemonPausedJobsCheckThread.isAlive()) {
        return;
      }
      
      try {
        Thread.sleep(1000);
      } catch (InterruptedException e) {
        // ignore
      }
    }
  }

  /**
   * Set the overall grouper loader log in a threadlocal
   * @param hib3GrouperLoaderLog
   */
  public static void setThreadLocalHib3GrouperLoaderLogOverall(Hib3GrouperLoaderLog hib3GrouperLoaderLog) {
    threadLocalHib3GrouperLoaderLogOverall.set(new WeakReference<Hib3GrouperLoaderLog>(hib3GrouperLoaderLog));
  }
  
  /**
   * @return overall grouper loader log
   */
  public static Hib3GrouperLoaderLog getThreadLocalHib3GrouperLoaderLogOverall() {
    WeakReference<Hib3GrouperLoaderLog> weakReference = threadLocalHib3GrouperLoaderLogOverall.get();
    return weakReference == null ? null : weakReference.get();
  }
  
  /**
   * Clear the overall grouper loader log in a threadlocal
   */
  public static void clearThreadLocalHib3GrouperLoaderLogOverall() {
    threadLocalHib3GrouperLoaderLogOverall.remove();
  }
}
