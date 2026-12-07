/**
 * Copyright 2018 Internet2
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
 */

package edu.internet2.middleware.grouper.app.loader;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.commons.logging.Log;
import org.hibernate.type.LongType;
import org.hibernate.type.TimestampType;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.Stem.Scope;
import edu.internet2.middleware.grouper.StemFinder;
import edu.internet2.middleware.grouper.ai.agent.GrouperAiAgentUsage;
import edu.internet2.middleware.grouper.app.loader.db.Hib3GrouperLoaderLog;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioner;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningService;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningSettings;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningConfiguration;
import edu.internet2.middleware.grouper.attr.AttributeDefName;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefNameFinder;
import edu.internet2.middleware.grouper.authentication.GrouperOAuthSigningKeyRotate;
import edu.internet2.middleware.grouper.app.dataProvider.GrouperDataProviderLogic;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.cfg.dbConfig.GrouperConfigHibernate;
import edu.internet2.middleware.grouper.hibernate.HibUtils;
import edu.internet2.middleware.grouper.hibernate.HibernateSession;
import edu.internet2.middleware.grouper.instrumentation.InstrumentationDataInstance;
import edu.internet2.middleware.grouper.instrumentation.InstrumentationDataInstanceFinder;
import edu.internet2.middleware.grouper.instrumentation.InstrumentationDataUtils;
import edu.internet2.middleware.grouper.tableIndex.TableIndex;
import edu.internet2.middleware.grouper.tableIndex.TableIndexType;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSync;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncDao;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncGroup;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMember;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMembership;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcTableSyncColumnMetadata;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcTableSyncTableMetadata;


/**
 *
 */
public class GrouperDaemonDeleteOldRecords extends OtherJobBase {

  /** delete old records log */
  public static final String LOG_LABEL = "maintenanceDeleteOldRecords";



  @Override
  public OtherJobOutput run(OtherJobInput otherJobInput) {
    maintenanceDeleteOldRecords(otherJobInput.getHib3GrouperLoaderLog());
    return null;
  }
  
  /**
   * @param hib3GrouploaderLog
   */
  public static void maintenanceDeleteOldRecords(Hib3GrouperLoaderLog hib3GrouploaderLog) {

    boolean loggerInitted = GrouperLoaderLogger.initializeThreadLocalMap(LOG_LABEL);
    boolean error = false;
    try {
      StringBuilder jobMessage = new StringBuilder();
      try {
        deleteOldGrouperLoaderLogs(jobMessage, hib3GrouploaderLog);
      } catch (Exception e) {
        LOG.error("Error in deleteOldGrouperLoaderLogs", e);
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "errorInGrouperLoaderDelete", ExceptionUtils.getStackTrace(e));
        jobMessage.append("\nError in deleteOldGrouperLoaderLogs: " +ExceptionUtils.getStackTrace(e)  + "\n");
        error = true;
      }
      
      GrouperDaemonUtils.stopProcessingIfJobPaused();
      
      try {
        deleteOldChangeLogEntries(jobMessage, hib3GrouploaderLog);
      } catch (Exception e) {
        LOG.error("Error in deleteOldChangeLogEntries", e);
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "errorInChangeLogEntryDelete", ExceptionUtils.getStackTrace(e));
        jobMessage.append("\nError in deleteOldChangeLogEntries: " +ExceptionUtils.getStackTrace(e)  + "\n");
        error = true;
        
      }
      
      GrouperDaemonUtils.stopProcessingIfJobPaused();

      try {
        deleteOldInstrumentationData(jobMessage, hib3GrouploaderLog);
      } catch (Exception e) {
        LOG.error("Error in deleteOldInstrumentation", e);
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "errorInInstrumentationDelete", ExceptionUtils.getStackTrace(e));
        jobMessage.append("\nError in deleteOldInstrumentation: " +ExceptionUtils.getStackTrace(e)  + "\n");
        error = true;
      }
      
      GrouperDaemonUtils.stopProcessingIfJobPaused();

      try {
        deleteOldAuditEntryNoLoggedInUser(jobMessage, hib3GrouploaderLog);
      } catch (Exception e) {
        LOG.error("Error in deleteOldAuditEntryNoLoggedInUser", e);
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "errorInAuditEntryNoLoggedInUserDelete", ExceptionUtils.getStackTrace(e));
        jobMessage.append("\nError in deleteOldAuditEntryNoLoggedInUser: " +ExceptionUtils.getStackTrace(e)  + "\n");
        error = true;
        
      }
      
      GrouperDaemonUtils.stopProcessingIfJobPaused();
  
      try {
        deleteOldAuditEntry(jobMessage, hib3GrouploaderLog);
      } catch (Exception e) {
        LOG.error("Error in deleteOldAuditEntry", e);
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "errorInAuditEntryDelete", ExceptionUtils.getStackTrace(e));
        jobMessage.append("\nError in deleteOldAuditEntry: " +ExceptionUtils.getStackTrace(e)  + "\n");
        error = true;

      }

      GrouperDaemonUtils.stopProcessingIfJobPaused();

      try {
        deleteOldMcpToolLogs(jobMessage, hib3GrouploaderLog);
      } catch (Exception e) {
        LOG.error("Error in deleteOldMcpToolLogs", e);
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "errorInMcpToolLogDelete", ExceptionUtils.getStackTrace(e));
        jobMessage.append("\nError in deleteOldMcpToolLogs: " +ExceptionUtils.getStackTrace(e)  + "\n");
        error = true;
      }

      GrouperDaemonUtils.stopProcessingIfJobPaused();

      try {
        deleteOldAiAgentUsage(jobMessage, hib3GrouploaderLog);
      } catch (Exception e) {
        LOG.error("Error in deleteOldAiAgentUsage", e);
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "errorInAiAgentUsageDelete", ExceptionUtils.getStackTrace(e));
        jobMessage.append("\nError in deleteOldAiAgentUsage: " +ExceptionUtils.getStackTrace(e)  + "\n");
        error = true;
      }

      GrouperDaemonUtils.stopProcessingIfJobPaused();

      try {
        deleteOldAiAgentCallLogs(jobMessage, hib3GrouploaderLog);
      } catch (Exception e) {
        LOG.error("Error in deleteOldAiAgentCallLogs", e);
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "errorInAiAgentCallLogDelete", ExceptionUtils.getStackTrace(e));
        jobMessage.append("\nError in deleteOldAiAgentCallLogs: " +ExceptionUtils.getStackTrace(e)  + "\n");
        error = true;
      }

      GrouperDaemonUtils.stopProcessingIfJobPaused();

      try {
        if (GrouperLoaderConfig.retrieveConfig().propertyValueBoolean(
            "loader.removeMultiAttributeValuesIfSingleValuedAttribute", true)) {
          
          //# if daemon should remove old values which are multi-assigned if the attribute is single valued
          boolean logOnly = GrouperLoaderConfig.retrieveConfig().propertyValueBoolean("loader.removeMultiAttributeValuesIfSingleValuedAttributeLogOnly", true);
          boolean[] errorArray = new boolean[]{false};
          GrouperDaemonDeleteMultipleCorruption.fixValues(jobMessage, logOnly, errorArray, hib3GrouploaderLog);
          if (errorArray[0]) {
            error = true;
          }
        } else {
          if (jobMessage != null) {
            jobMessage.append("Configured to not remove multi assigned values if single valued attribute.\n");
          }
        }
      } catch (Exception e) {
        LOG.error("Error in removeMultiAttributeValuesIfSingleValuedAttribute", e);
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "errorInRemoveMultiAttributeValuesIfSingleValuedAttribute", ExceptionUtils.getStackTrace(e));
        jobMessage.append("\nError in removeMultiAttributeValuesIfSingleValuedAttribute: " +ExceptionUtils.getStackTrace(e)  + "\n");
        error = true;
      }

      GrouperDaemonUtils.stopProcessingIfJobPaused();

      try {
        if (GrouperLoaderConfig.retrieveConfig().propertyValueBoolean(
            "loader.removeMultiAttributeAssignIfSingleAssignAttribute", true)) {

          //# if daemon should remove old assignments which are multi-assigned if the attribute is single assign
          boolean logOnly = GrouperLoaderConfig.retrieveConfig().propertyValueBoolean("loader.removeMultiAttributeAssignIfSingleAssignAttributeLogOnly", true);

          boolean[] errorArray = new boolean[]{false};
          GrouperDaemonDeleteMultipleCorruption.fixAssigns(jobMessage, logOnly, errorArray, hib3GrouploaderLog);
          if (errorArray[0]) {
            error = true;
          }
        } else {
          if (jobMessage != null) {
            jobMessage.append("Configured to not remove multi attribute assign if single assigned attribute.\n");
          }
        }
      } catch (Exception e) {
        LOG.error("Error in removeMultiAttributeAssignIfSingleAssignAttribute", e);
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "errorInRemoveMultiAttributeAssignIfSingleAssignAttribute", ExceptionUtils.getStackTrace(e));
        jobMessage.append("\nError in removeMultiAttributeAssignIfSingleAssignAttribute: " +ExceptionUtils.getStackTrace(e)  + "\n");
        error = true;
      }

      GrouperDaemonUtils.stopProcessingIfJobPaused();

      try {
        deleteOldDeletedPointInTimeObjects(jobMessage, hib3GrouploaderLog);
      } catch (Exception e) {
        LOG.error("Error in deleteOldDeletedPointInTime", e);
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "errorInDeletedPointInTimeDelete", ExceptionUtils.getStackTrace(e));
        jobMessage.append("\nError in deleteOldDeletedPointInTime: " +ExceptionUtils.getStackTrace(e)  + "\n");
        error = true;
      }

      GrouperDaemonUtils.stopProcessingIfJobPaused();

      // GRP-7652: history of OAuth signing key material (each key rotation adds several rows)
      try {
        deleteOldOAuthSigningKeyHistory(jobMessage, hib3GrouploaderLog);
      } catch (Exception e) {
        LOG.error("Error in deleteOldOAuthSigningKeyHistory", e);
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "errorInOAuthSigningKeyHistoryDelete", ExceptionUtils.getStackTrace(e));
        jobMessage.append("\nError in deleteOldOAuthSigningKeyHistory: " +ExceptionUtils.getStackTrace(e)  + "\n");
        error = true;
      }

      GrouperDaemonUtils.stopProcessingIfJobPaused();

      // old values of encrypted (password) config settings in point in time config history
      try {
        deleteOldEncryptedConfigHistory(jobMessage, hib3GrouploaderLog);
      } catch (Exception e) {
        LOG.error("Error in deleteOldEncryptedConfigHistory", e);
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "errorInEncryptedConfigHistoryDelete", ExceptionUtils.getStackTrace(e));
        jobMessage.append("\nError in deleteOldEncryptedConfigHistory: " +ExceptionUtils.getStackTrace(e)  + "\n");
        error = true;
      }

      GrouperDaemonUtils.stopProcessingIfJobPaused();

      try {
        boolean[] errorArray = new boolean[]{false};
        obliterateOldStemsDirectlyInStem(jobMessage, errorArray, hib3GrouploaderLog);
        if (errorArray[0]) {
          error = true;
          GrouperLoaderLogger.addLogEntry(LOG_LABEL, "obliterateOldStems.error", true);
        }
      } catch (Exception e) {
        LOG.error("Error in deleteOldDeletedPointInTime", e);
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "errorInDeletedPointInTimeDelete", ExceptionUtils.getStackTrace(e));
        jobMessage.append("\nError in deleteOldDeletedPointInTime: " +ExceptionUtils.getStackTrace(e)  + "\n");
        error = true;
      }
      
      GrouperDaemonUtils.stopProcessingIfJobPaused();

      try {
        boolean everythingOk = verifyTableIdIndexes(jobMessage, hib3GrouploaderLog);
        if (!everythingOk) {
          error = true;
        }
      } catch (Exception e) {
        LOG.error("Error in verifyTableIdIndexes", e);
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "errorInVerifyTableIdIndexes", ExceptionUtils.getStackTrace(e));
        jobMessage.append("\nError in verifyTableIdIndexes: " +ExceptionUtils.getStackTrace(e)  + "\n");
        error = true;
      }

      GrouperDaemonUtils.stopProcessingIfJobPaused();

      try {
        int count = GrouperProvisioningService.deleteInvalidConfigs();
        if (hib3GrouploaderLog != null) {
          hib3GrouploaderLog.addDeleteCount(count);
        }
        if (jobMessage != null) {
          jobMessage.append("Deleted " + count + " invalid provisionable assignments\n");
        }

      } catch (Exception e) {
        LOG.error("Error deleting invalid provisioning assignments", e);
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "errorInDeleteInvalidProvisioningConfigs", ExceptionUtils.getStackTrace(e));
        jobMessage.append("\nError deleting invalid provisioning assignments: " +ExceptionUtils.getStackTrace(e)  + "\n");
        error = true;
      }

      GrouperDaemonUtils.stopProcessingIfJobPaused();

      try {
        GrouperLoaderType.cleanupStaleLoaderMetadataAttributes(jobMessage, hib3GrouploaderLog);
      } catch (Exception e) {
        LOG.error("Error cleaning up stale loaderMetadata attributes", e);
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "errorInCleanupStaleLoaderMetadata", ExceptionUtils.getStackTrace(e));
        jobMessage.append("\nError cleaning up stale loaderMetadata attributes: " +ExceptionUtils.getStackTrace(e)  + "\n");
        error = true;
      }

      GrouperDaemonUtils.stopProcessingIfJobPaused();
      
      try {
        GrouperDataProviderLogic.deleteOldDataFieldRowHistory(jobMessage, hib3GrouploaderLog);
      } catch (Exception e) {
        LOG.error("Error in deleteOldDataFieldRowHistory", e);
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "errorInDeleteOldDataFieldRowHistory", ExceptionUtils.getStackTrace(e));
        jobMessage.append("\nError in deleteOldDataFieldRowHistory: " +ExceptionUtils.getStackTrace(e)  + "\n");
        error = true;
      }

      GrouperDaemonUtils.stopProcessingIfJobPaused();

      try {
        deleteOldSyncData(jobMessage, hib3GrouploaderLog);
      } catch (Exception e) {
        LOG.error("Error deleting old sync data", e);
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "errorInDeleteOldSyncData", ExceptionUtils.getStackTrace(e));
        jobMessage.append("\nError deleting old sync data: " +ExceptionUtils.getStackTrace(e)  + "\n");
        error = true;
      }
  
      GrouperDaemonUtils.stopProcessingIfJobPaused();

      if (error || StringUtils.equals(GrouperLoaderStatus.ERROR.name(), hib3GrouploaderLog.getStatus())) {
        hib3GrouploaderLog.setStatus(GrouperLoaderStatus.ERROR.name());
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "status", "error");
      } else {
        hib3GrouploaderLog.setStatus(GrouperLoaderStatus.SUCCESS.name());
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "status", "success");
      }
      hib3GrouploaderLog.setJobMessage(jobMessage.toString());
    } finally {
      if (loggerInitted) {
        GrouperLoaderLogger.doTheLogging(LOG_LABEL);
      }

    }
  }

  /**
   * delete old sync data
   */
  public static void deleteOldSyncData(StringBuilder jobMessage) {
    deleteOldSyncData(jobMessage, null);
  }

  /**
   * delete old sync data
   */
  public static void deleteOldSyncData(StringBuilder jobMessage, Hib3GrouperLoaderLog hib3GrouploaderLog) {

    Timestamp weekAgo = new Timestamp(System.currentTimeMillis() - (1000L * 60 * 60 * 24 * 7));
    
    // do this for things more than a week old
    Set<String> configIds = new HashSet<String>(new GcDbAccess().sql("""
        select provisioner_name 
        from grouper_sync where sync_engine = 'provisioning' and last_updated < ? 
        and (last_full_sync_run is null or last_full_sync_run < ?) 
        and (last_full_sync_start is null or last_full_sync_start < ?)
        and (last_incremental_sync_run is null or last_incremental_sync_run < ?)
        """).addBindVar(weekAgo).addBindVar(weekAgo).addBindVar(weekAgo).addBindVar(weekAgo).selectList(String.class));
 
    Iterator<String> iterator = configIds.iterator();
    
    while (iterator.hasNext()) {
      String configId = iterator.next();
      String provisionerClassName = GrouperLoaderConfig.retrieveConfig().propertyValueString("provisioner." + configId + ".class");

      // its configured
      if (!StringUtils.isBlank(provisionerClassName)) {
        iterator.remove();
      }
    }
    
    for (String configId : configIds) {
      ProvisioningConfiguration.deleteProvisionerSyncRecords(configId, jobMessage, hib3GrouploaderLog);
    }

    // GRP-6680: for active provisioners, clean up stale sync rows that are no longer provisionable and not in target
    deleteOldStaleSyncRows(jobMessage, hib3GrouploaderLog);
  }

  /**
   * for active provisioners, clean up stale sync rows (groups, members, memberships)
   * that are no longer provisionable and not in target.
   * use 2x the timeout (and at least 2 weeks) to avoid conflicting with the provisioner's own cleanup
   */
  public static void deleteOldStaleSyncRows(StringBuilder jobMessage, Hib3GrouperLoaderLog hib3GrouploaderLog) {

    Set<String> activeConfigIds = GrouperProvisioningSettings.getTargets(true).keySet();

    for (String configId : activeConfigIds) {
      try {
        // lightweight config read
        int removeSyncRowsAfterSecondsOutOfTarget = GrouperLoaderConfig.retrieveConfig().propertyValueInt(
            "provisioner." + configId + ".removeSyncRowsAfterSecondsOutOfTarget",
            GrouperLoaderConfig.retrieveConfig().propertyValueInt(
                "grouper.provisioning.removeSyncRowsAfterSecondsOutOfTarget", 60*60*24*7));

        // multiply by 2, and at least 2 weeks
        int effectiveTimeoutSeconds = Math.max(removeSyncRowsAfterSecondsOutOfTarget * 2, 60*60*24*14);

        Timestamp cutoff = new Timestamp(System.currentTimeMillis() - (1000L * effectiveTimeoutSeconds));

        GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, configId);
        if (gcGrouperSync == null) {
          continue;
        }

        // delete stale sync groups (and their memberships and logs via DAO)
        {
          List<GcGrouperSyncGroup> staleGroups = new GcDbAccess().connectionName(gcGrouperSync.getConnectionName())
              .sql("""
                  select * from grouper_sync_group where grouper_sync_id = ?
                  and (provisionable is null or provisionable != 'T')
                  and (in_target is null or in_target != 'T')
                  and (in_target_end is null or in_target_end < ?)
                  and (provisionable_end is null or provisionable_end < ?)
                  and (last_updated is null or last_updated < ?)
                  and coalesce(in_target_end, provisionable_end, last_updated) is not null
                  """)
              .addBindVar(gcGrouperSync.getId()).addBindVar(cutoff).addBindVar(cutoff).addBindVar(cutoff)
              .selectList(GcGrouperSyncGroup.class);

          for (GcGrouperSyncGroup staleGroup : GrouperUtil.nonNull(staleGroups)) {
            staleGroup.setGrouperSync(gcGrouperSync);
          }

          if (GrouperUtil.length(staleGroups) > 0) {
            int rows = gcGrouperSync.getGcGrouperSyncGroupDao().groupDelete(staleGroups, true, true);
            if (hib3GrouploaderLog != null) {
              hib3GrouploaderLog.addDeleteCount(rows);
            }
            if (jobMessage != null) {
              jobMessage.append("Deleted " + GrouperUtil.length(staleGroups) + " stale sync groups from provisioner " + configId + "\n");
            }
          }
        }

        // delete stale sync members (and their memberships and logs via DAO)
        {
          List<GcGrouperSyncMember> staleMembers = new GcDbAccess().connectionName(gcGrouperSync.getConnectionName())
              .sql("""
                  select * from grouper_sync_member where grouper_sync_id = ?
                  and (provisionable is null or provisionable != 'T')
                  and (in_target is null or in_target != 'T')
                  and (in_target_end is null or in_target_end < ?)
                  and (provisionable_end is null or provisionable_end < ?)
                  and (last_updated is null or last_updated < ?)
                  and coalesce(in_target_end, provisionable_end, last_updated) is not null
                  """)
              .addBindVar(gcGrouperSync.getId()).addBindVar(cutoff).addBindVar(cutoff).addBindVar(cutoff)
              .selectList(GcGrouperSyncMember.class);

          for (GcGrouperSyncMember staleMember : GrouperUtil.nonNull(staleMembers)) {
            staleMember.setGrouperSync(gcGrouperSync);
          }

          if (GrouperUtil.length(staleMembers) > 0) {
            int rows = gcGrouperSync.getGcGrouperSyncMemberDao().memberDelete(staleMembers, true, true);
            if (hib3GrouploaderLog != null) {
              hib3GrouploaderLog.addDeleteCount(rows);
            }
            if (jobMessage != null) {
              jobMessage.append("Deleted " + GrouperUtil.length(staleMembers) + " stale sync members from provisioner " + configId + "\n");
            }
          }
        }

        // delete stale sync memberships (no provisionable flag, just in_target)
        {
          List<GcGrouperSyncMembership> staleMemberships = new GcDbAccess().connectionName(gcGrouperSync.getConnectionName())
              .sql("""
                  select * from grouper_sync_membership where grouper_sync_id = ?
                  and (in_target is null or in_target != 'T')
                  and (in_target_end is null or in_target_end < ?)
                  and (last_updated is null or last_updated < ?)
                  and coalesce(in_target_end, last_updated) is not null
                  """)
              .addBindVar(gcGrouperSync.getId()).addBindVar(cutoff).addBindVar(cutoff)
              .selectList(GcGrouperSyncMembership.class);

          for (GcGrouperSyncMembership staleMembership : GrouperUtil.nonNull(staleMemberships)) {
            staleMembership.setGrouperSync(gcGrouperSync);
          }

          if (GrouperUtil.length(staleMemberships) > 0) {
            int rows = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipDelete(staleMemberships, true);
            if (hib3GrouploaderLog != null) {
              hib3GrouploaderLog.addDeleteCount(rows);
            }
            if (jobMessage != null) {
              jobMessage.append("Deleted " + GrouperUtil.length(staleMemberships) + " stale sync memberships from provisioner " + configId + "\n");
            }
          }
        }

      } catch (Exception e) {
        LOG.error("Error deleting stale sync rows for provisioner " + configId, e);
        if (jobMessage != null) {
          jobMessage.append("Error deleting stale sync rows for provisioner " + configId + ": " + ExceptionUtils.getStackTrace(e) + "\n");
        }
      }
    }
  }

  /**
   * @param jobMessage
   */
  private static void deleteOldInstrumentationData(StringBuilder jobMessage, Hib3GrouperLoaderLog hib3GrouploaderLog) {
    boolean loggerInitted = GrouperLoaderLogger.initializeThreadLocalMap(LOG_LABEL);
    
    try {

      int daysToKeepLogs = GrouperConfig.retrieveConfig().propertyValueInt("instrumentation.retainData.days", 30);
      GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldInstrumentationData", daysToKeepLogs);
      if (daysToKeepLogs != -1) {
        Calendar calendar = GregorianCalendar.getInstance();
        calendar.add(Calendar.DAY_OF_YEAR, -1 * daysToKeepLogs);
   
        String attributeDefNameName = InstrumentationDataUtils.grouperInstrumentationDataStemName() + ":" + InstrumentationDataUtils.INSTRUMENTATION_DATA_INSTANCE_COUNTS_ATTR;
   
        long records = HibernateSession.byHqlStatic().createQuery(
              "select aav.id from AttributeAssignValue aav, AttributeAssign aa, AttributeDefName adn where aav.attributeAssignId = aa.id and adn.id = aa.attributeDefNameId and adn.nameDb = :attributeDefNameName and aav.createdOnDb < :createdOn ")
              .setLong("createdOn", calendar.getTimeInMillis())
              .setString("attributeDefNameName", attributeDefNameName)
              .deleteInBatches(String.class, "AttributeAssignValue", "id");
   
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldInstrumentationDataCount", records);
   
        jobMessage.append("Deleted " + records + " instrumentation records older than " + daysToKeepLogs + " days old. (" + calendar.getTimeInMillis() + ").\n");
        if (hib3GrouploaderLog != null) {
          hib3GrouploaderLog.addDeleteCount(GrouperUtil.intValue(records));
        }
        
        // remove instances that haven't had activity in a while
        long instrumentationInstanceDeletes = 0;
        int daysToKeepInactiveInstances = GrouperConfig.retrieveConfig().propertyValueInt("instrumentation.retainInactiveInstances.days", 365);

        if (daysToKeepInactiveInstances != -1) {
          Date deleteDate = new Date(System.currentTimeMillis() - (daysToKeepInactiveInstances * 24 * 60 * 60 * 1000L));
  
          List<InstrumentationDataInstance> instances = InstrumentationDataInstanceFinder.findAll(false);
          for (InstrumentationDataInstance instance : instances) {
            if (instance.getLastUpdate() == null || instance.getLastUpdate().before(deleteDate)) {
              String instanceDefNameName = InstrumentationDataUtils.grouperInstrumentationDataStemName() + ":" + InstrumentationDataUtils.INSTRUMENTATION_DATA_INSTANCES_FOLDER + ":" + instance.getUuid();
              AttributeDefName instanceDefName = AttributeDefNameFinder.findByName(instanceDefNameName, true);
              if (instanceDefName.getCreatedOn() == null) {
                LOG.warn("Attribute def name " + instanceDefName.getName() + " doesn't have a created on value!");
              } else {
                if (instanceDefName.getCreatedOn().before(deleteDate)) {
                  instanceDefName.delete();
                  instrumentationInstanceDeletes++;
                }
              }
            }
          }
  
          if (hib3GrouploaderLog != null) {
            hib3GrouploaderLog.addDeleteCount(GrouperUtil.intValue(instrumentationInstanceDeletes));
          }
          jobMessage.append("Deleted " + instrumentationInstanceDeletes + " instrumentation instances older than " + daysToKeepInactiveInstances + " days old.\n");
        }
      } else {
        jobMessage.append("Configured to not delete old instrumentation data.\n");
      }
    } finally {
      if (loggerInitted) {
        GrouperLoaderLogger.doTheLogging(LOG_LABEL);
      }
    }

  }


  /**
   * @param jobMessage
   */
  private static void deleteOldChangeLogEntries(StringBuilder jobMessage, Hib3GrouperLoaderLog hib3GrouploaderLog) {
    boolean loggerInitted = GrouperLoaderLogger.initializeThreadLocalMap(LOG_LABEL);

    try {
      int daysToKeepLogs = GrouperLoaderConfig.retrieveConfig().propertyValueInt("loader.retain.db.change_log_entry.days", 14);
      GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldChangeLogEntriesDays", daysToKeepLogs);
      if (daysToKeepLogs != -1) {
        //lets get a date
        Calendar calendar = GregorianCalendar.getInstance();
        //get however many days in the past
        calendar.add(Calendar.DAY_OF_YEAR, -1 * daysToKeepLogs);
        //note, this is *1000 so that we can differentiate conflicting records
        long time = calendar.getTimeInMillis()*1000L;
        //run a query to delete (note, dont retrieve records to java, just delete)
        long records = -1; 
        
        if (GrouperConfig.retrieveConfig().propertyValueBoolean("grouperDeleteRecordsInBatches", true)) {
   
          records = HibernateSession.byHqlStatic().createQuery(
              "select cle.sequenceNumber from ChangeLogEntryEntity cle where cle.createdOnDb < :createdOn ").setLong("createdOn", time)
              .deleteInBatches(long.class, "ChangeLogEntryEntity", "sequenceNumber");
          
        } else {
   
          // this is the old way that can go away at some point
          records = HibernateSession.bySqlStatic().executeSql("delete from grouper_change_log_entry where created_on < ?", 
              HibUtils.listObject(new Long(time)), HibUtils.listType(LongType.INSTANCE));
          
        }
      
        if (hib3GrouploaderLog != null) {
          hib3GrouploaderLog.addDeleteCount(GrouperUtil.intValue(records));
        }

        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldChangeLogEntriesCount", records);
        jobMessage.append("Deleted " + records + " records from grouper_change_log_entry older than " + daysToKeepLogs + " days old. (" + time + ").\n");
      } else {
        jobMessage.append("Configured to not delete records from grouper_change_log_entry table.\n");
      }
    } finally {
      if (loggerInitted) {
        GrouperLoaderLogger.doTheLogging(LOG_LABEL);
      }
    }
  }

  /**
   * @param jobMessage
   */
  private static void deleteOldGrouperLoaderLogs(StringBuilder jobMessage, Hib3GrouperLoaderLog hib3GrouploaderLog) {
    boolean loggerInitted = GrouperLoaderLogger.initializeThreadLocalMap(LOG_LABEL);
    
    try {

      int daysToKeepLogs = GrouperLoaderConfig.retrieveConfig().propertyValueInt(GrouperLoaderConfig.LOADER_RETAIN_DB_LOGS_DAYS, 7);
      GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldGrouperLoaderLogsDays", daysToKeepLogs);
      if (daysToKeepLogs != -1) {
        //lets get a date
        Calendar calendar = GregorianCalendar.getInstance();
        //get however many days in the past
        calendar.add(Calendar.DAY_OF_YEAR, -1 * daysToKeepLogs);
        //run a query to delete (note, dont retrieve records to java, just delete)
        long records = -1;
        if (GrouperConfig.retrieveConfig().propertyValueBoolean("grouperDeleteRecordsInBatches", true)) {
          records = HibernateSession.byHqlStatic().createQuery(
              "select gll.id from Hib3GrouperLoaderLog gll where gll.lastUpdated < :lastUpdated ").setTimestamp("lastUpdated", new Timestamp(calendar.getTimeInMillis()))
              .deleteInBatches(String.class, "Hib3GrouperLoaderLog", "id");
        } else {
          //this is the old way that we can get rid of at some point
          records = HibernateSession.bySqlStatic().executeSql("delete from grouper_loader_log where last_updated < ?", 
              HibUtils.listObject(new Timestamp(calendar.getTimeInMillis())), HibUtils.listType(TimestampType.INSTANCE));
        }

        if (hib3GrouploaderLog != null) {
          hib3GrouploaderLog.addDeleteCount(GrouperUtil.intValue(records));
        }
        
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldGrouperLoaderLogsCount", records);

        jobMessage.append("Deleted " + records + " records from grouper_loader_log older than " + daysToKeepLogs + " days old.\n");
        
      } else {
        jobMessage.append("Configured to not delete records from grouper_loader_log table.\n");
      }
    } finally {
      if (loggerInitted) {
        GrouperLoaderLogger.doTheLogging(LOG_LABEL);
      }
    }
  }

  /**
   * @return records deleted
   */
  public static long deleteOldAuditEntryNoLoggedInUser() {
    return deleteOldAuditEntryNoLoggedInUser(null, null);
  }
  
  /**
   * @param jobMessage
   * @return recordsDeleted
   */
  public static long deleteOldAuditEntryNoLoggedInUser(StringBuilder jobMessage, Hib3GrouperLoaderLog hib3GrouploaderLog) {
    int daysToKeepLogs = GrouperLoaderConfig.retrieveConfig().propertyValueInt("loader.retain.db.audit_entry_no_logged_in_user.days", -1);
    return deleteOldAuditEntryNoLoggedInUser(jobMessage, daysToKeepLogs, hib3GrouploaderLog);
  }

  /**
   * @param jobMessage
   * @param daysToKeepLogs
   * @return records deleted
   */
  public static long deleteOldDeletedPointInTimeObjects(StringBuilder jobMessage,
      int daysToKeepLogs) {
    return deleteOldDeletedPointInTimeObjects(jobMessage,
        daysToKeepLogs, null);
  }
  /**
   * @param jobMessage
   * @param daysToKeepLogs
   * @return records deleted
   */
  public static long deleteOldDeletedPointInTimeObjects(StringBuilder jobMessage,
      int daysToKeepLogs, Hib3GrouperLoaderLog hib3GrouploaderLog) {
    
    boolean loggerInitted = GrouperLoaderLogger.initializeThreadLocalMap(LOG_LABEL);
    
    try {
      GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteDeletedPointInTimeObjectsDays", daysToKeepLogs);
      
      long records = -1; 
  
      if (daysToKeepLogs != -1) {
        //lets get a date
        Calendar calendar = GregorianCalendar.getInstance();
        //get however many days in the past
        calendar.add(Calendar.DAY_OF_YEAR, -1 * daysToKeepLogs);
        //note, this is *1000 so that we can differentiate conflicting records
        long time = calendar.getTimeInMillis();

        records = edu.internet2.middleware.grouper.pit.PITUtils.deleteInactiveRecords(new Date(time), false);
      
        if (hib3GrouploaderLog != null) {
          hib3GrouploaderLog.addDeleteCount(GrouperUtil.intValue(records));
        }
        
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteDeletedPointInTimeObjectsCount", records);
  
        if (jobMessage != null) {
          jobMessage.append("Deleted " + records + " records from DeletedPointInTimeObjects older than " + daysToKeepLogs + " days old. (" + time + ").\n");
        }
      } else {
        if (jobMessage != null) {
          jobMessage.append("Configured to not delete records from DeletedPointInTimeObjects.\n");
        }
      }
      
      return records;
    } finally {
      if (loggerInitted) {
        GrouperLoaderLogger.doTheLogging(LOG_LABEL);
      }
    }
  }

  /**
   * @param daysToKeepLogs
   * @return records deleted
   */
  public static long deleteOldAuditEntryNoLoggedInUser(int daysToKeepLogs) {
    return deleteOldAuditEntryNoLoggedInUser(null, daysToKeepLogs, null);
  }

  /**
   * @param daysToKeepLogs
   * @return records deleted
   */
  public static long deleteOldAuditEntryNoLoggedInUser(int daysToKeepLogs, Hib3GrouperLoaderLog hib3GrouploaderLog) {
    return deleteOldAuditEntryNoLoggedInUser(null, daysToKeepLogs, hib3GrouploaderLog);
  }

  /**
   * @param jobMessage
   * @param daysToKeepLogs
   * @return records deleted
   */
  public static long deleteOldAuditEntryNoLoggedInUser(StringBuilder jobMessage,
      int daysToKeepLogs) {
    return deleteOldAuditEntryNoLoggedInUser(jobMessage,
        daysToKeepLogs, null);
  }
  /**
   * @param jobMessage
   * @param daysToKeepLogs
   * @return records deleted
   */
  public static long deleteOldAuditEntryNoLoggedInUser(StringBuilder jobMessage,
      int daysToKeepLogs, Hib3GrouperLoaderLog hib3GrouploaderLog) {
    
    boolean loggerInitted = GrouperLoaderLogger.initializeThreadLocalMap(LOG_LABEL);
    
    try {
      GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldAuditNotLoggedInDays", daysToKeepLogs);
      
      long records = -1; 
  
      if (daysToKeepLogs != -1) {
        //lets get a date
        Calendar calendar = GregorianCalendar.getInstance();
        //get however many days in the past
        calendar.add(Calendar.DAY_OF_YEAR, -1 * daysToKeepLogs);
        //note, this is *1000 so that we can differentiate conflicting records
        long time = calendar.getTimeInMillis();
        //run a query to delete (note, dont retrieve records to java, just delete)
        
        records = HibernateSession.byHqlStatic().createQuery(
            "select ae.id from AuditEntry ae where ae.createdOnDb < :createdOn and ae.loggedInMemberId is null").setLong("createdOn", time)
            .deleteInBatches(String.class, "AuditEntry", "id");
      
        if (hib3GrouploaderLog != null) {
          hib3GrouploaderLog.addDeleteCount(GrouperUtil.intValue(records));
        }
        
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldAuditNotLoggedInCount", records);
  
        if (jobMessage != null) {
          jobMessage.append("Deleted " + records + " records from audit_entry with null logged in member id and older than " + daysToKeepLogs + " days old. (" + time + ").\n");
        }
      } else {
        if (jobMessage != null) {
          jobMessage.append("Configured to not delete records from audit_entry table with null logged in member id.\n");
        }
      }
      
      return records;
    } finally {
      if (loggerInitted) {
        GrouperLoaderLogger.doTheLogging(LOG_LABEL);
      }
    }
  }

  /**
   * @return records deleted
   */
  public static long deleteOldAuditEntry() {
    return deleteOldAuditEntry(null, null);
  }

  /**
   * @param daysToKeepLogs
   * @return records deleted
   */
  public static long deleteOldAuditEntry(int daysToKeepLogs) {
    return deleteOldAuditEntry(null, daysToKeepLogs, null);
  }

  /**
   * @param jobMessage
   * @return recordsDeleted
   */
  public static long deleteOldAuditEntry(StringBuilder jobMessage, Hib3GrouperLoaderLog hib3GrouploaderLog) {
    int daysToKeepLogs = GrouperLoaderConfig.retrieveConfig().propertyValueInt("loader.retain.db.audit_entry.days", -1);
    return deleteOldAuditEntry(jobMessage, daysToKeepLogs, hib3GrouploaderLog);
  }

  /**
   * @param jobMessage
   * @param daysToKeepLogs
   * @return records deleted
   */
  public static long deleteOldAuditEntry(StringBuilder jobMessage,
      int daysToKeepLogs) {
    return deleteOldAuditEntry(jobMessage,
        daysToKeepLogs, null);
  }
  /**
   * @param jobMessage
   * @param daysToKeepLogs
   * @return records deleted
   */
  public static long deleteOldAuditEntry(StringBuilder jobMessage,
      int daysToKeepLogs, Hib3GrouperLoaderLog hib3GrouploaderLog) {
    
    boolean loggerInitted = GrouperLoaderLogger.initializeThreadLocalMap(LOG_LABEL);
    
    try {
      GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldAuditDays", daysToKeepLogs);
      
      long records = -1; 
  
      if (daysToKeepLogs != -1) {
        //lets get a date
        Calendar calendar = GregorianCalendar.getInstance();
        //get however many days in the past
        calendar.add(Calendar.DAY_OF_YEAR, -1 * daysToKeepLogs);
        //note, this is *1000 so that we can differentiate conflicting records
        long time = calendar.getTimeInMillis();

        //run a query to delete (note, dont retrieve records to java, just delete)
        records = HibernateSession.byHqlStatic().createQuery(
            "select ae.id from AuditEntry ae where ae.createdOnDb < :createdOn").setLong("createdOn", time)
            .deleteInBatches(String.class, "AuditEntry", "id");
      
        if (hib3GrouploaderLog != null) {
          hib3GrouploaderLog.addDeleteCount(GrouperUtil.intValue(records));
        }
        
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldAuditCount", records);
  
        if (jobMessage != null) {
          jobMessage.append("Deleted " + records + " records from audit_entry older than " + daysToKeepLogs + " days old. (" + time + ").\n");
        }
      } else {
        if (jobMessage != null) {
          jobMessage.append("Configured to not delete records from audit_entry table.\n");
        }
      }
      
      return records;
    } finally {
      if (loggerInitted) {
        GrouperLoaderLogger.doTheLogging(LOG_LABEL);
      }
    }
  }

  /**
   * @return records deleted
   */
  public static long deleteOldDeletedPointInTimeObjects() {
    return deleteOldDeletedPointInTimeObjects(null);
  }

  /**
   * @param daysToKeepLogs
   * @return records deleted
   */
  public static long deleteOldDeletedPointInTimeObjects(int daysToKeepLogs) {
    return deleteOldDeletedPointInTimeObjects(null, daysToKeepLogs, null);
  }


  /**
   * @param jobMessage
   * @return recordsDeleted
   */
  public static long deleteOldDeletedPointInTimeObjects(StringBuilder jobMessage) {
    return deleteOldDeletedPointInTimeObjects(jobMessage, null);
  }

  /**
   * @param jobMessage
   * @return recordsDeleted
   */
  public static long deleteOldDeletedPointInTimeObjects(StringBuilder jobMessage, Hib3GrouperLoaderLog hib3GrouploaderLog) {
    int daysToKeepLogs = GrouperLoaderConfig.retrieveConfig().propertyValueInt("loader.retain.db.point_in_time_deleted_objects.days", -1);
    return deleteOldDeletedPointInTimeObjects(jobMessage, daysToKeepLogs, hib3GrouploaderLog);
  }

  /**
   * logger 
   */
  private static final Log LOG = GrouperUtil.getLog(GrouperDaemonDeleteOldRecords.class);


  /**
   * @return records deleted
   */
  public static long obliterateOldStemsDirectlyInStem() {
    return obliterateOldStemsDirectlyInStem((StringBuilder)null, (boolean[])null);
  }

  /**
   * @param deleteOldStems
   * @return records deleted
   */
  public static long obliterateOldStemsDirectlyInStem(Set<DeleteOldStems> deleteOldStems) {
    return obliterateOldStemsDirectlyInStem(null, deleteOldStems);
  }

  /**
   * 
   */
  public static class DeleteOldStems {
    
    /**
     * 
     */
    public DeleteOldStems() {
      super();
      
    }

    /**
     * @param configKey
     * @param folderName
     * @param days
     * @param deletePointInTime
     */
    public DeleteOldStems(String configKey, String folderName, Integer days,
        Boolean deletePointInTime) {
      super();
      this.configKey = configKey;
      this.folderName = folderName;
      this.days = days;
      this.deletePointInTime = deletePointInTime;
    }

    /**
     * 
     */
    private String configKey;
    
    /**
     * 
     */
    private Integer days;

    /**
     * 
     */
    private String folderName;
    
    /**
     * 
     */
    private Boolean deletePointInTime;
    
    /**
     * @return the configKey
     */
    public String getConfigKey() {
      return this.configKey;
    }
    
    /**
     * @param configKey the configKey to set
     */
    public void setConfigKey(String configKey) {
      this.configKey = configKey;
    }
    
    /**
     * @return the days
     */
    public Integer getDays() {
      return this.days;
    }
    
    /**
     * @param days the days to set
     */
    public void setDays(Integer days) {
      this.days = days;
    }
    
    /**
     * @return the folder
     */
    public String getFolderName() {
      return this.folderName;
    }
    
    /**
     * @param folderName1 the folder to set
     */
    public void setFolderName(String folderName1) {
      this.folderName = folderName1;
    }
    
    /**
     * @return the deletePointInTime
     */
    public Boolean getDeletePointInTime() {
      return this.deletePointInTime;
    }
    
    /**
     * @param deletePointInTime the deletePointInTime to set
     */
    public void setDeletePointInTime(Boolean deletePointInTime) {
      this.deletePointInTime = deletePointInTime;
    }
    
    
    
  }
  
  /**
   * @param jobMessage
   * @param error 
   * @return recordsDeleted
   */
  public static long obliterateOldStemsDirectlyInStem(StringBuilder jobMessage, boolean[] error) {
    return obliterateOldStemsDirectlyInStem(jobMessage, error, null);
  }
  
  /**
   * @param jobMessage
   * @param error 
   * @return recordsDeleted
   */
  public static long obliterateOldStemsDirectlyInStem(StringBuilder jobMessage, boolean[] error, Hib3GrouperLoaderLog hib3GrouploaderLog) {
    
    Pattern daysPattern = Pattern.compile("^loader\\.retain\\.db\\.folder\\.(.*)\\.days$");

    //  loader.retain.db.folder.courses.days=1825
    //  loader.retain.db.folder.courses.parentFolderName=my:folder:for:courses
    GrouperLoaderConfig grouperLoaderConfig = GrouperLoaderConfig.retrieveConfig();
    Map<String, String> daysMap = grouperLoaderConfig.propertiesMap( daysPattern );
    
    Set<DeleteOldStems> deleteOldStemsSet = new LinkedHashSet<DeleteOldStems>();
    int index = 0;
    for(String daysKey: daysMap.keySet()) {

      try {
        Matcher matcher = daysPattern.matcher(daysKey);
        matcher.matches();
        String variableName = matcher.group(1);
        
        int days = grouperLoaderConfig.propertyValueInt(daysKey);
        String folder = grouperLoaderConfig.propertyValueStringRequired("loader.retain.db.folder." + variableName + ".parentFolderName");
        boolean deletePointInTime = grouperLoaderConfig.propertyValueBoolean("loader.retain.db.folder." + variableName + ".deletePointInTime");
  
        DeleteOldStems deleteOldStems = new DeleteOldStems();
        deleteOldStems.setConfigKey(variableName);
        deleteOldStems.setDays(days);
        deleteOldStems.setFolderName(folder);
        deleteOldStems.setDeletePointInTime(deletePointInTime);
        
        deleteOldStemsSet.add(deleteOldStems);
      } catch (Exception e) {
        LOG.error("Error with obliterate folder key: " + daysKey, e);
        if (jobMessage != null) {
          jobMessage.append("Error in folder: " + daysKey + ", " + ExceptionUtils.getStackTrace(e));
        }
        if (GrouperUtil.length(error) == 1) {
          error[0] = true;
        }
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "obliterateOldStems." + index + ".stem.error", ExceptionUtils.getStackTrace(e));

      }
      index++;
    }
    
    long foldersDeleted = obliterateOldStemsDirectlyInStem(jobMessage, deleteOldStemsSet, error);
    if (hib3GrouploaderLog != null) {
      hib3GrouploaderLog.addDeleteCount(GrouperUtil.intValue(foldersDeleted));
    }
    return foldersDeleted;
  }

  /**
   * @param jobMessage
   * @param deleteOldStemsSet
   * @return records deleted
   */
  public static long obliterateOldStemsDirectlyInStem(StringBuilder jobMessage,
      Set<DeleteOldStems> deleteOldStemsSet) {
    return obliterateOldStemsDirectlyInStem(jobMessage,
        deleteOldStemsSet, null);
  }

  /**
   * @param jobMessage
   * @param deleteOldStemsSet
   * @param error put if error if something there
   * @return folders deleted
   */
  public static long obliterateOldStemsDirectlyInStem(StringBuilder jobMessage,
      Set<DeleteOldStems> deleteOldStemsSet, boolean[] error) {
    
    boolean loggerInitted = GrouperLoaderLogger.initializeThreadLocalMap(LOG_LABEL);
    
    int foldersDeleted = 0;
    
    try {
      
      GrouperLoaderLogger.addLogEntry(LOG_LABEL, "obliterateOldStemsCount", GrouperUtil.length(deleteOldStemsSet));

      int index = 0;
      
      for (DeleteOldStems deleteOldStems : GrouperUtil.nonNull(deleteOldStemsSet)) {

        if (deleteOldStems == null) {
          
          GrouperLoaderLogger.addLogEntry(LOG_LABEL, "obliterateOldStems." + index + ".stem.deleteOldStemsCorrupt", true);
          continue;
        }
        
        String folderName = deleteOldStems.getFolderName();

        if (StringUtils.isBlank(folderName)) {
          GrouperLoaderLogger.addLogEntry(LOG_LABEL, "obliterateOldStems." + index + ".stem.deleteOldStemsFolderCorrupt", true);
          continue;
          
        }
        
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "obliterateOldStems." + index + ".stem", folderName);
                
        if (deleteOldStems.getDays() == null || deleteOldStems.getDays() < 1) {
          
          GrouperLoaderLogger.addLogEntry(LOG_LABEL, "obliterateOldStems." + index + ".stem.daysToKeepCorrupt", true);
          continue;
        }

        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "obliterateOldStems." + index + ".days", deleteOldStems.getDays());

        if (deleteOldStems.getDeletePointInTime() == null) {

          GrouperLoaderLogger.addLogEntry(LOG_LABEL, "obliterateOldStems." + index + ".deletePointInTimeCorrupt", true);
          continue;
        }

        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "obliterateOldStems." + index + ".deletePointInTime", deleteOldStems.getDeletePointInTime());

        try {

          Stem parentStem = StemFinder.findByName(GrouperSession.staticGrouperSession(), folderName, true);
          
          //get child stems
          Set<Stem> stems = new StemFinder().assignParentStemId(parentStem.getId()).assignStemScope(Scope.ONE).findStems();
          GrouperLoaderLogger.addLogEntry(LOG_LABEL, "obliterateOldStems." + index + ".stem.subFolderCount", GrouperUtil.length(stems));
          
          int count=-1;
          for (Stem stem : GrouperUtil.nonNull(stems)) {
            count++;
            try {


              long stemCreateTime = stem.getCreateTimeLong();
              if (stemCreateTime < 1) {
                GrouperLoaderLogger.addLogEntry(LOG_LABEL, "obliterateOldStems." + index + ".stem." + stem.getExtension() + ".createTimeCorrupt", true);
                continue;
              }
  
              //lets get a date
              Calendar calendar = GregorianCalendar.getInstance();
              //get however many days in the past
              calendar.add(Calendar.DAY_OF_YEAR, -1 * deleteOldStems.getDays());
              if (stemCreateTime < calendar.getTimeInMillis()) {
  
                GrouperLoaderLogger.addLogEntry(LOG_LABEL, "obliterateOldStems." + index + ".stem." + stem.getExtension() + ".deleting", true);
                GrouperLoaderLogger.addLogEntry(LOG_LABEL, "obliterateOldStems." + index + ".stem." + stem.getExtension() + ".folderCreatedOn", new Timestamp(stemCreateTime));
  
                stem.obliterate(false, false, deleteOldStems.getDeletePointInTime());
  
                foldersDeleted++;
              } else {
                if (count < 30) {
                  GrouperLoaderLogger.addLogEntry(LOG_LABEL, "obliterateOldStems." + index + ".stem." + stem.getExtension() + ".notOldEnoughToDelete", true);
                } else {
                  GrouperLoaderLogger.addLogEntry(LOG_LABEL, "onlyLogging30stems", true);
                }
              }
            } catch (Exception e) {
              LOG.error("Error obliterating: " + stem.getName(), e);
              if (GrouperUtil.length(error) == 1) {
                error[0] = true;
              }
              if (jobMessage != null) {
                jobMessage.append("Error in folder: " + stem.getName() + ", " + ExceptionUtils.getStackTrace(e));
              }
              GrouperLoaderLogger.addLogEntry(LOG_LABEL, "obliterateOldStems." + index + ".stem." + stem.getExtension() + ".error", ExceptionUtils.getStackTrace(e));
            }
          }
          
        } catch (Exception e) {
          LOG.error("Error obliterating: " + folderName, e);
          if (GrouperUtil.length(error) == 1) {
            error[0] = true;
          }
          if (jobMessage != null) {
            jobMessage.append("Error in folder: " + folderName + ", " + ExceptionUtils.getStackTrace(e));
          }
          GrouperLoaderLogger.addLogEntry(LOG_LABEL, "obliterateOldStems." + index + ".stem.error", ExceptionUtils.getStackTrace(e));
          
        }
        
        index++;
      }
      
    } finally {
      if (loggerInitted) {
        GrouperLoaderLogger.doTheLogging(LOG_LABEL);
      }
    }
    return foldersDeleted;
  }

  /**
   * verify that table id indexes
   */
  public static void verifyTableIdIndexes(StringBuilder jobMessage) {
    verifyTableIdIndexes(jobMessage, null);
    
  }

  /**
   * verify that table id indexes
   * @return true if of, and false if there was an error
   */
  public static boolean verifyTableIdIndexes(StringBuilder jobMessage, Hib3GrouperLoaderLog hib3GrouploaderLog) {

    boolean everythingOk = true;
    
    //lets see if there are any nulls
    for (TableIndexType tableIndexType : TableIndexType.values()) {
      
      if (!tableIndexType.isHasIdColumn()) {
        continue;
      }
      
      try {

        // maybe this table doesnt have an id col
      GcTableSyncTableMetadata gcTableSyncTableMetadata = null;
      
      try {
        gcTableSyncTableMetadata = GcTableSyncTableMetadata.retrieveTableMetadataFromCacheOrDatabase("grouper", tableIndexType.tableName());
      } catch (RuntimeException e) {
        String errorMessage = "Error finding table metadata for table '" + tableIndexType.tableName() + "'.  Note; this is expected if you are in the middle of an upgrade";
        LOG.error(errorMessage, e);
        if (jobMessage != null) {
          jobMessage.append("\n\n" + errorMessage + "\n" + GrouperUtil.getFullStackTrace(e) + "\n\n");
        }
        if (hib3GrouploaderLog != null) {
          hib3GrouploaderLog.setStatus(GrouperLoaderStatus.ERROR.name());
        }
        everythingOk = false;
        continue;
      }
        if (gcTableSyncTableMetadata != null) {
          GcTableSyncColumnMetadata gcTableSyncColumnMetadata = gcTableSyncTableMetadata.lookupColumn("id", false);
          if (gcTableSyncColumnMetadata == null) {
            continue;
          }
        }
        
        List<String> ids = HibernateSession.bySqlStatic().listSelect(
            String.class, "select " + tableIndexType.getIdColumnName() + " from " + tableIndexType.tableName() + " where " + tableIndexType.getIncrementingColumn() + " is null order by " + tableIndexType.getIdColumnName(), null, null);

        if (hib3GrouploaderLog != null) {
          hib3GrouploaderLog.addUpdateCount(GrouperUtil.length(ids));
        }

        if (GrouperUtil.length(ids) > 0) {
          String message = "Found " + GrouperUtil.length(ids) + " " + tableIndexType.name() + " records with null " + tableIndexType.getIncrementingColumn() + "... correcting...";
          LOG.error(message);
          if (jobMessage != null) {
            jobMessage.append("\n" + message + "\n");
          }
          
          int numberOfBatches = GrouperUtil.batchNumberOfBatches(ids, 1000, false);
          List<Long> idIndexes = TableIndex.reserveIds(tableIndexType, ids.size());
          int idIndexIndex = 0;
          for (int i=0;i<numberOfBatches; i++) {
            List<String> idBatch = GrouperUtil.batchList(ids, 1000, i);
            String sql = "update " + tableIndexType.tableName() 
                + " set " + tableIndexType.getIncrementingColumn() + " = ? where " + tableIndexType.getIdColumnName() + " = ?";
            List<List<Object>> batchBindVars = new ArrayList<List<Object>>();
            for (String id : idBatch) {
              batchBindVars.add(GrouperUtil.toListObject(idIndexes.get(idIndexIndex++), id));
            }
            new GcDbAccess().sql(sql).batchBindVars(batchBindVars).executeBatchSql();
            if (i+1 % 100 == 0) {
              LOG.warn("Updated " + ((i+1)*1000) + "/" + GrouperUtil.length(ids) + " " + tableIndexType + " " + tableIndexType.getIncrementingColumn() + " records...");
            }
          }
          LOG.warn("Finished " + GrouperUtil.length(ids) + " " + tableIndexType + " " + tableIndexType.getIncrementingColumn() + " records...");
        }
      } catch (RuntimeException e) {
        GrouperUtil.injectInException(e, "tableIndexType: "+tableIndexType.name() + ", tableName: "+tableIndexType.tableName());
        throw e;
      }

    }
    return everythingOk;
  }

  /**
   * GRP-7652: delete point in time config rows and config audit entries of OAuth signing key material
   * (private key, public key and activation time of each key) which are older than
   * loader.retain.db.oauth_signing_key_history.days (default 60, -1 keeps them forever).  The rotation
   * daemon adds several of these each time it creates or removes a key.  Rows of keys still in config are
   * active and are never deleted, and the history of the other signing key settings is kept.  The SQL is
   * in GrouperOAuthSigningKeyRotate, which knows which config keys are key material.  Public for tests
   * @param jobMessage may be null
   * @param hib3GrouploaderLog may be null
   * @return point in time rows plus audit entries deleted, or -1 if configured to keep them forever
   */
  public static int deleteOldOAuthSigningKeyHistory(StringBuilder jobMessage,
      Hib3GrouperLoaderLog hib3GrouploaderLog) {

    boolean loggerInitted = GrouperLoaderLogger.initializeThreadLocalMap(LOG_LABEL);

    try {
      int daysToKeep = GrouperLoaderConfig.retrieveConfig()
          .propertyValueInt("loader.retain.db.oauth_signing_key_history.days", 60);

      GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldOAuthSigningKeyHistoryDays", daysToKeep);

      // any negative number keeps the history (a negative cutoff would be in the future and delete all of it)
      if (daysToKeep < 0) {
        if (jobMessage != null) {
          jobMessage.append("Configured to not delete old OAuth signing key history.\n");
        }
        return -1;
      }

      long cutoffMillis = System.currentTimeMillis() - daysToKeep * 24L * 60L * 60L * 1000L;

      int pitRows = GrouperOAuthSigningKeyRotate.deletePitConfigHistory(cutoffMillis);
      int auditEntries = GrouperOAuthSigningKeyRotate.deleteAuditHistory(cutoffMillis);

      if (hib3GrouploaderLog != null) {
        hib3GrouploaderLog.addDeleteCount(pitRows + auditEntries);
      }
      GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldOAuthSigningKeyHistoryPitCount", pitRows);
      GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldOAuthSigningKeyHistoryAuditCount", auditEntries);

      if (jobMessage != null) {
        jobMessage.append("Deleted " + pitRows + " point in time config rows and " + auditEntries
            + " audit entries of OAuth signing key material older than " + daysToKeep + " days.\n");
      }
      return pitRows + auditEntries;
    } finally {
      if (loggerInitted) {
        GrouperLoaderLogger.doTheLogging(LOG_LABEL);
      }
    }
  }

  /**
   * Old values of encrypted (password) config settings are kept in grouper_pit_config: in rows which are
   * no longer active, and as the previous value of the active row.  The config history screen masks them,
   * so they only matter as stored secrets nobody needs.  Once they are older than
   * loader.retain.db.encrypted_config_history.days (default 60, -1 keeps them forever):
   * <ul>
   *   <li>inactive point in time rows of encrypted settings are deleted.  A config delete leaves a marker
   *   row with no end time, which goes by its start time</li>
   *   <li>the previous value of an active row whose value was set before the cutoff is replaced with the
   *   masked placeholder (the screen shows the same thing), and the current value is not touched</li>
   * </ul>
   * Audit entries are kept: they record who changed what and when, and their values are already masked.
   * Public for tests
   * @param jobMessage may be null
   * @param hib3GrouploaderLog may be null
   * @return rows deleted plus rows masked, or -1 if configured to keep them forever
   */
  public static int deleteOldEncryptedConfigHistory(StringBuilder jobMessage,
      Hib3GrouperLoaderLog hib3GrouploaderLog) {

    boolean loggerInitted = GrouperLoaderLogger.initializeThreadLocalMap(LOG_LABEL);

    try {
      int daysToKeep = GrouperLoaderConfig.retrieveConfig()
          .propertyValueInt("loader.retain.db.encrypted_config_history.days", 60);

      GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldEncryptedConfigHistoryDays", daysToKeep);

      // any negative number keeps the history (a negative cutoff would be in the future and delete all of it)
      if (daysToKeep < 0) {
        if (jobMessage != null) {
          jobMessage.append("Configured to not delete old encrypted config history.\n");
        }
        return -1;
      }

      // point in time start and end times are in micros
      long cutoffMicros = (System.currentTimeMillis() - daysToKeep * 24L * 60L * 60L * 1000L) * 1000L;

      int deleted = new GcDbAccess().sql("delete from grouper_pit_config where config_encrypted = 'T' and active = 'F' "
          + "and ((end_time is not null and end_time < ?) or (end_time is null and start_time < ?))")
        .addBindVar(cutoffMicros)
        .addBindVar(cutoffMicros)
        .executeSql();

      // only rows which still hold a real previous value, so a second run changes nothing
      int masked = new GcDbAccess().sql("update grouper_pit_config set prev_config_value = ?, prev_config_value_clob = null "
          + "where config_encrypted = 'T' and active = 'T' and start_time < ? "
          + "and (prev_config_value_clob is not null or (prev_config_value is not null and prev_config_value <> ?))")
        .addBindVar(GrouperConfigHibernate.ESCAPED_PASSWORD)
        .addBindVar(cutoffMicros)
        .addBindVar(GrouperConfigHibernate.ESCAPED_PASSWORD)
        .executeSql();

      if (hib3GrouploaderLog != null) {
        hib3GrouploaderLog.addDeleteCount(deleted);
        hib3GrouploaderLog.addUpdateCount(masked);
      }
      GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldEncryptedConfigHistoryDeleteCount", deleted);
      GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldEncryptedConfigHistoryMaskCount", masked);

      if (jobMessage != null) {
        jobMessage.append("Deleted " + deleted + " and masked the previous value of " + masked
            + " point in time config rows of encrypted settings older than " + daysToKeep + " days.\n");
      }
      return deleted + masked;
    } finally {
      if (loggerInitted) {
        GrouperLoaderLogger.doTheLogging(LOG_LABEL);
      }
    }
  }

  /**
   * delete old MCP tool log entries from grouper_mcp_tool_log
   * @param jobMessage
   * @param hib3GrouploaderLog
   */
  private static void deleteOldMcpToolLogs(StringBuilder jobMessage,
      Hib3GrouperLoaderLog hib3GrouploaderLog) {

    boolean loggerInitted = GrouperLoaderLogger.initializeThreadLocalMap(LOG_LABEL);

    try {
      int daysToKeep = GrouperLoaderConfig.retrieveConfig()
          .propertyValueInt("loader.retain.db.mcp_tool_log.days", 365);

      GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldMcpToolLogDays", daysToKeep);

      if (daysToKeep != -1) {
        Calendar calendar = GregorianCalendar.getInstance();
        calendar.add(Calendar.DAY_OF_YEAR, -1 * daysToKeep);
        long cutoffMicros = calendar.getTimeInMillis() * 1000L;

        int records = new GcDbAccess()
            .sql("delete from grouper_mcp_tool_log where started_micros < ?")
            .addBindVar(cutoffMicros)
            .executeSql();

        if (hib3GrouploaderLog != null) {
          hib3GrouploaderLog.addDeleteCount(records);
        }
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldMcpToolLogCount", records);

        if (jobMessage != null) {
          jobMessage.append("Deleted " + records
              + " MCP tool log records older than " + daysToKeep + " days.\n");
        }
      } else {
        if (jobMessage != null) {
          jobMessage.append("Configured to not delete old MCP tool log records.\n");
        }
      }
    } finally {
      if (loggerInitted) {
        GrouperLoaderLogger.doTheLogging(LOG_LABEL);
      }
    }
  }

  /**
   * delete old AI agent usage rows from grouper_ai_agent_usage.  the daily token limit only reads
   * today's row, so how long rows are kept only matters for looking back at usage.  public for tests
   * @param jobMessage may be null
   * @param hib3GrouploaderLog may be null
   */
  public static void deleteOldAiAgentUsage(StringBuilder jobMessage,
      Hib3GrouperLoaderLog hib3GrouploaderLog) {

    boolean loggerInitted = GrouperLoaderLogger.initializeThreadLocalMap(LOG_LABEL);

    try {
      int daysToKeep = GrouperLoaderConfig.retrieveConfig()
          .propertyValueInt("loader.retain.db.ai_agent_usage.days", 365);

      GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldAiAgentUsageDays", daysToKeep);

      if (daysToKeep != -1) {
        // usage_day is yyyymmdd in the agent's time zone, so the cutoff is worked out the same way
        Calendar calendar = GregorianCalendar.getInstance(GrouperAiAgentUsage.timeZone());
        calendar.add(Calendar.DAY_OF_YEAR, -1 * daysToKeep);
        long cutoffDay = Long.parseLong(GrouperAiAgentUsage.dayFormat().format(calendar.getTime()));

        int records = new GcDbAccess()
            .sql("delete from grouper_ai_agent_usage where usage_day < ?")
            .addBindVar(cutoffDay)
            .executeSql();

        if (hib3GrouploaderLog != null) {
          hib3GrouploaderLog.addDeleteCount(records);
        }
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldAiAgentUsageCount", records);

        if (jobMessage != null) {
          jobMessage.append("Deleted " + records
              + " AI agent usage records older than " + daysToKeep + " days.\n");
        }
      } else {
        if (jobMessage != null) {
          jobMessage.append("Configured to not delete old AI agent usage records.\n");
        }
      }
    } finally {
      if (loggerInitted) {
        GrouperLoaderLogger.doTheLogging(LOG_LABEL);
      }
    }
  }

  /**
   * delete old AI agent call log rows from grouper_ai_agent_call_log.  public for tests
   * @param jobMessage may be null
   * @param hib3GrouploaderLog may be null
   */
  public static void deleteOldAiAgentCallLogs(StringBuilder jobMessage,
      Hib3GrouperLoaderLog hib3GrouploaderLog) {

    boolean loggerInitted = GrouperLoaderLogger.initializeThreadLocalMap(LOG_LABEL);

    try {
      int daysToKeep = GrouperLoaderConfig.retrieveConfig()
          .propertyValueInt("loader.retain.db.ai_agent_call_log.days", 365);

      GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldAiAgentCallLogDays", daysToKeep);

      if (daysToKeep != -1) {
        Calendar calendar = GregorianCalendar.getInstance();
        calendar.add(Calendar.DAY_OF_YEAR, -1 * daysToKeep);
        long cutoffMicros = calendar.getTimeInMillis() * 1000L;

        int records = new GcDbAccess()
            .sql("delete from grouper_ai_agent_call_log where started_micros < ?")
            .addBindVar(cutoffMicros)
            .executeSql();

        if (hib3GrouploaderLog != null) {
          hib3GrouploaderLog.addDeleteCount(records);
        }
        GrouperLoaderLogger.addLogEntry(LOG_LABEL, "deleteOldAiAgentCallLogCount", records);

        if (jobMessage != null) {
          jobMessage.append("Deleted " + records
              + " AI agent call log records older than " + daysToKeep + " days.\n");
        }
      } else {
        if (jobMessage != null) {
          jobMessage.append("Configured to not delete old AI agent call log records.\n");
        }
      }
    } finally {
      if (loggerInitted) {
        GrouperLoaderLogger.doTheLogging(LOG_LABEL);
      }
    }
  }

}
