/**
 * Copyright 2014 Internet2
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
/*
 * @author mchyzer
 * $Id: GrouperLoaderType.java,v 1.24 2009-11-02 03:50:50 mchyzer Exp $
 */
package edu.internet2.middleware.grouper.app.loader;

import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.commons.logging.Log;
import org.quartz.Job;
import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.JobExecutionException;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.SimpleTrigger;
import org.quartz.Trigger;
import org.quartz.TriggerKey;
import org.quartz.impl.matchers.GroupMatcher;

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupFinder;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GroupType;
import edu.internet2.middleware.grouper.GroupTypeFinder;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Member;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.StemFinder;
import edu.internet2.middleware.grouper.StemSave;
import edu.internet2.middleware.grouper.SubjectFinder;
import edu.internet2.middleware.grouper.app.deprovisioning.GrouperDeprovisioningLogic;
import edu.internet2.middleware.grouper.app.loader.db.GrouperLoaderDb;
import edu.internet2.middleware.grouper.app.loader.db.GrouperLoaderResultset;
import edu.internet2.middleware.grouper.app.loader.db.GrouperLoaderResultset.Row;
import edu.internet2.middleware.grouper.app.loader.db.Hib3GrouperLoaderLog;
import edu.internet2.middleware.grouper.app.loader.ldap.LoaderLdapUtils;
import edu.internet2.middleware.grouper.app.reports.GrouperReportJob;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.attr.AttributeDefName;
import edu.internet2.middleware.grouper.attr.AttributeDefNameSave;
import edu.internet2.middleware.grouper.attr.AttributeDefNameSet;
import edu.internet2.middleware.grouper.attr.assign.AttributeAssign;
import edu.internet2.middleware.grouper.attr.assign.AttributeAssignAction;
import edu.internet2.middleware.grouper.attr.assign.AttributeAssignActionSet;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefFinder;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefNameFinder;
import edu.internet2.middleware.grouper.audit.GrouperEngineBuiltin;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.changeLog.ChangeLogHelper;
import edu.internet2.middleware.grouper.changeLog.ChangeLogTempToEntity;
import edu.internet2.middleware.grouper.exception.GrouperSessionException;
import edu.internet2.middleware.grouper.hibernate.GrouperCommitType;
import edu.internet2.middleware.grouper.hibernate.GrouperContext;
import edu.internet2.middleware.grouper.hibernate.GrouperTransaction;
import edu.internet2.middleware.grouper.hibernate.GrouperTransactionHandler;
import edu.internet2.middleware.grouper.hibernate.GrouperTransactionType;
import edu.internet2.middleware.grouper.hibernate.HibernateSession;
import edu.internet2.middleware.grouper.hooks.examples.GroupTypeTupleIncludeExcludeHook;
import edu.internet2.middleware.grouper.internal.dao.GrouperDAOException;
import edu.internet2.middleware.grouper.messaging.MessagingListenerBase;
import edu.internet2.middleware.grouper.messaging.MessagingListenerController;
import edu.internet2.middleware.grouper.misc.GrouperCheckConfig;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.grouper.misc.GrouperFailsafe;
import edu.internet2.middleware.grouper.misc.GrouperFailsafeBean;
import edu.internet2.middleware.grouper.misc.GrouperSessionHandler;
import edu.internet2.middleware.grouper.misc.SaveMode;
import edu.internet2.middleware.grouper.misc.SaveResultType;
import edu.internet2.middleware.grouper.privs.AccessPrivilege;
import edu.internet2.middleware.grouper.privs.Privilege;
import edu.internet2.middleware.grouper.subj.SubjectHelper;
import edu.internet2.middleware.grouper.util.GrouperCallable;
import edu.internet2.middleware.grouper.util.GrouperFuture;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.collections.MultiKey;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.grouperClient.util.GrouperClientUtils;
import edu.internet2.middleware.subject.Subject;


/**
 * type of loaders (e.g. sql simple)
 */
public enum GrouperLoaderType {

  /** 
   * simple sql query where all results are all members of group.
   * must have a subject_id col, and optionally a subject_source_id col
   */
  SQL_SIMPLE {
    
    /**
     * 
     * @see edu.internet2.middleware.grouper.app.loader.GrouperLoaderType#attributeRequired(java.lang.String)
     */
    @Override
    public boolean attributeRequired(String attributeName) {
      return StringUtils.equals(GrouperLoader.GROUPER_LOADER_DB_NAME, attributeName)
          || StringUtils.equals(GrouperLoader.GROUPER_LOADER_QUERY, attributeName)
          || StringUtils.equals(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, attributeName);
    }

    /**
     * 
     * @see edu.internet2.middleware.grouper.app.loader.GrouperLoaderType#attributeOptional(java.lang.String)
     */
    @Override
    public boolean attributeOptional(String attributeName) {
      return StringUtils.equals(GrouperLoader.GROUPER_LOADER_PRIORITY, attributeName)
          || StringUtils.equals(GrouperLoader.GROUPER_LOADER_INTERVAL_SECONDS, attributeName)
          || StringUtils.equals(GrouperLoader.GROUPER_LOADER_AND_GROUPS, attributeName)
          || StringUtils.equals(GrouperLoader.GROUPER_LOADER_QUARTZ_CRON, attributeName);
    }
    
    /**
     * sync up a group membership based on query and db
     */
    @SuppressWarnings("unchecked")
    @Override
    public void runJob(LoaderJobBean loaderJobBean) {
      
      GrouperContext.createNewDefaultContext(GrouperEngineBuiltin.LOADER, false, true);

//      String groupName, GrouperLoaderDb grouperLoaderDb, String query, 
//      Hib3GrouperLoaderLog hib3GrouploaderLog, long startTime, GrouperSession grouperSession, 
//      List<Group> andGroups, List<GroupType> groupTypes, String groupLikeString, String groupQuery
      
      //get a resultset from the db
      final GrouperLoaderResultset grouperLoaderResultset = new GrouperLoaderResultset(
          loaderJobBean.getGrouperLoaderDb(), loaderJobBean.getQuery(), loaderJobBean.getHib3GrouploaderLogOverall().getJobName(), 
          loaderJobBean.getHib3GrouploaderLogOverall());
      
      syncOneGroupMembership(loaderJobBean.getGroupNameOverall(), loaderJobBean.getGroupNameOverall(), null, null, 
          loaderJobBean.getHib3GrouploaderLogOverall(), loaderJobBean.getStartTime(),
          grouperLoaderResultset, false, loaderJobBean.getGrouperSession(), 
          loaderJobBean.getAndGroups(), loaderJobBean.getGroupTypes(), null, loaderJobBean.getGrouperFailsafeBean());
      
    }
  }, 
  
  /**
   * grouper reports
   */
  grouper_report {

    @Override
    public boolean attributeRequired(String attributeName) {
      return false;
    }

    @Override
    public void runJob(LoaderJobBean loaderJobBean) {
      try {
        GrouperReportJob.runJob(loaderJobBean.getHib3GrouploaderLogOverall(), loaderJobBean.getHib3GrouploaderLogOverall().getJobName());
      } catch (JobExecutionException e) {
        throw new RuntimeException(e);
      }
    }

    @Override
    public boolean attributeOptional(String attributeName) {
      return false;
    }
    
  },
  
  /**
   * other job
   */
  OTHER_JOB {

    @Override
    public boolean attributeRequired(String attributeName) {
      return false;
    }

    @Override
    public void runJob(LoaderJobBean loaderJobBean) {
      
      // OTHER_JOB_attestationDaemon
      String jobName = loaderJobBean.getHib3GrouploaderLogOverall().getJobName();
      
      String otherJobConfigName = null;
      
      if (jobName.startsWith(GrouperLoaderType.GROUPER_OTHER_JOB_PREFIX)) {
        otherJobConfigName = jobName.substring(GrouperLoaderType.GROUPER_OTHER_JOB_PREFIX.length());
      }
      
      String classKey = "otherJob." + otherJobConfigName + ".class";

      String jobClassName = GrouperLoaderConfig.retrieveConfig().propertyValueStringRequired(classKey);
      Class<Job> jobClass = GrouperUtil.forName(jobClassName);
      Job job = GrouperUtil.newInstance(jobClass);
      
      if (job instanceof OtherJobBase) {
        ((OtherJobBase)job).execute(jobName, loaderJobBean.getHib3GrouploaderLogOverall());
      } else {
        throw new RuntimeException("The OtherJob should extend " + OtherJobBase.class.getName() 
            + ", but it is: " + job.getClass().getName());
      }
      
    }

    @Override
    public boolean attributeOptional(String attributeName) {
      return false;
    }
    
  },
    
    /** 
     * sql query where there is a column for group_name (which is the
     * extension of each stem, and the extension of the group, separated
     * by colons)
     * must have a subject_id col, and optionally a subject_source_id col.
     * note the query should have no order by, and if there is a where clause, it
     * should have "where" separated by whitespace on both side so it can be detected
     */
    SQL_GROUP_LIST {
      
      /**
       * 
       * @see edu.internet2.middleware.grouper.app.loader.GrouperLoaderType#attributeRequired(java.lang.String)
       */
      @Override
      public boolean attributeRequired(String attributeName) {
        return StringUtils.equals(GrouperLoader.GROUPER_LOADER_DB_NAME, attributeName)
            || StringUtils.equals(GrouperLoader.GROUPER_LOADER_QUERY, attributeName)
            || StringUtils.equals(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, attributeName);
      }
  
      /**
       * 
       * @see edu.internet2.middleware.grouper.app.loader.GrouperLoaderType#attributeOptional(java.lang.String)
       */
      @Override
      public boolean attributeOptional(String attributeName) {
        return StringUtils.equals(GrouperLoader.GROUPER_LOADER_PRIORITY, attributeName)
            || StringUtils.equals(GrouperLoader.GROUPER_LOADER_INTERVAL_SECONDS, attributeName)
            || StringUtils.equals(GrouperLoader.GROUPER_LOADER_AND_GROUPS, attributeName)
            || StringUtils.equals(GrouperLoader.GROUPER_LOADER_DELETE_PREVIOUSLY_MANAGED_GROUPS, attributeName)
            || StringUtils.equals(GrouperLoader.GROUPER_LOADER_QUARTZ_CRON, attributeName);
      }
      
      /**
       * 
       * @see edu.internet2.middleware.grouper.app.loader.GrouperLoaderType#runJob(LoaderJobBean)
       */
      @SuppressWarnings("unchecked")
      @Override
      public void runJob(LoaderJobBean loaderJobBean) {
        
        GrouperContext.createNewDefaultContext(GrouperEngineBuiltin.LOADER, false, true);

        String groupNameOverall = loaderJobBean.getGroupNameOverall();
        GrouperLoaderDb grouperLoaderDb = loaderJobBean.getGrouperLoaderDb();
        String query = loaderJobBean.getQuery();
        Hib3GrouperLoaderLog hib3GrouploaderLogOverall = loaderJobBean.getHib3GrouploaderLogOverall();
        long startTime = loaderJobBean.getStartTime();
        
        GrouperSession grouperSession = loaderJobBean.getGrouperSession();
        List<Group> andGroups = loaderJobBean.getAndGroups();
        List<GroupType> groupTypes = GrouperUtil.nonNull(loaderJobBean.getGroupTypes());
        String groupLikeString = loaderJobBean.getGroupLikeString();
        String groupQuery = loaderJobBean.getGroupQuery();

        if (LOG.isDebugEnabled()) {
          LOG.debug(groupNameOverall + ": start syncing membership");
        }
        
        GrouperLoaderStatus[] statusOverall = new GrouperLoaderStatus[]{GrouperLoaderStatus.SUCCESS};
        
        try {
          
          boolean orderByGroupName = GrouperLoaderConfig.retrieveConfig().propertyValueBoolean("grouper.loader.auto.order.by", false);

          //get a resultset from the db
          final GrouperLoaderResultset grouperLoaderResultsetOverall = new GrouperLoaderResultset(grouperLoaderDb, 
              query + (orderByGroupName ? " order by group_name" : ""), loaderJobBean.getHib3GrouploaderLogOverall().getJobName(), 
              loaderJobBean.getHib3GrouploaderLogOverall());
          
          if (LOG.isDebugEnabled()) {
            LOG.debug(groupNameOverall + ": found " + grouperLoaderResultsetOverall.numberOfRows() + " members overall");
          }

          hib3GrouploaderLogOverall.setMillisGetData((int)(System.currentTimeMillis()-startTime));

          grouperLoaderResultsetOverall.bulkLookupSubjects();
          GrouperDaemonUtils.stopProcessingIfJobPaused();

          //#######################################
          //Get group metadata
          int groupMetadataNumberOfRows = 0;
          Map<String, String> groupNameToDisplayName = new LinkedHashMap<String, String>();
          Map<String, String> groupNameToDescription = new LinkedHashMap<String, String>();
          
          boolean loaderManagesDisplayNameForGroupList = false;
          boolean loaderManagesDescriptionForGroupList = false;
          
          Map<String, Subject> subjectCache = new HashMap<String, Subject>();
          Map<String, Map<Privilege, List<Subject>>> privsToAdd = new LinkedHashMap<String, Map<Privilege, List<Subject>>>();
          Set<String> groupNamesFromGroupQuery = null;
          if (!StringUtils.isBlank(groupQuery)) {
            
            groupNamesFromGroupQuery = new LinkedHashSet<String>();
            
            //get a resultset from the db
            final GrouperLoaderResultset grouperLoaderGroupsResultset = new GrouperLoaderResultset(
                grouperLoaderDb, groupQuery + (orderByGroupName ? " order by group_name" : ""), hib3GrouploaderLogOverall.getJobName(), 
                hib3GrouploaderLogOverall);
            
            if (grouperLoaderGroupsResultset.hasColumnName(GrouperLoaderResultset.GROUP_DISPLAY_NAME_COL)) {
              loaderManagesDisplayNameForGroupList = true;
            }
            
            if (grouperLoaderGroupsResultset.hasColumnName(GrouperLoaderResultset.GROUP_DESCRIPTION_COL)) {
              loaderManagesDescriptionForGroupList = true;
            }
            
            groupMetadataNumberOfRows = grouperLoaderGroupsResultset.numberOfRows();
            for (int i=0;i<groupMetadataNumberOfRows;i++) {
              
              String groupName = (String)grouperLoaderGroupsResultset.getCell(i, GrouperLoaderResultset.GROUP_NAME_COL, true);
              groupNamesFromGroupQuery.add(groupName);
              String groupDisplayName = (String)grouperLoaderGroupsResultset.getCell(i, GrouperLoaderResultset.GROUP_DISPLAY_NAME_COL, false);
              groupNameToDisplayName.put(groupName, groupDisplayName);
              String groupDescription = (String)grouperLoaderGroupsResultset.getCell(i, GrouperLoaderResultset.GROUP_DESCRIPTION_COL, false);
              groupNameToDescription.put(groupName, groupDescription);
              Map<Privilege, List<Subject>> privsToAddForGroup = new HashMap<Privilege, List<Subject>>();
              privsToAdd.put(groupName, privsToAddForGroup);
              {
                String groupViewers = (String)grouperLoaderGroupsResultset.getCell(i, GrouperLoaderResultset.GROUP_VIEWERS_COL, false);
                if (!StringUtils.isBlank(groupViewers)) {
                  List<Subject> viewerSubjects = lookupSubject(subjectCache, groupViewers);
                  privsToAddForGroup.put(AccessPrivilege.VIEW, viewerSubjects);
                }
            }
              {
                String groupReaders = (String)grouperLoaderGroupsResultset.getCell(i, GrouperLoaderResultset.GROUP_READERS_COL, false);
                if (!StringUtils.isBlank(groupReaders)) {
                  List<Subject> readerSubjects = lookupSubject(subjectCache, groupReaders);
                  privsToAddForGroup.put(AccessPrivilege.READ, readerSubjects);
                }
              }
              {
                String groupUpdaters = (String)grouperLoaderGroupsResultset.getCell(i, GrouperLoaderResultset.GROUP_UPDATERS_COL, false);
                if (!StringUtils.isBlank(groupUpdaters)) {
                  List<Subject> updaterSubjects = lookupSubject(subjectCache, groupUpdaters);
                  privsToAddForGroup.put(AccessPrivilege.UPDATE, updaterSubjects);
                }
              }
              {
                String groupAdmins = (String)grouperLoaderGroupsResultset.getCell(i, GrouperLoaderResultset.GROUP_ADMINS_COL, false);
                if (!StringUtils.isBlank(groupAdmins)) {
                  List<Subject> adminSubjects = lookupSubject(subjectCache, groupAdmins);
                  privsToAddForGroup.put(AccessPrivilege.ADMIN, adminSubjects);
                }
              }
              {
                String groupOptins = (String)grouperLoaderGroupsResultset.getCell(i, GrouperLoaderResultset.GROUP_OPTINS_COL, false);
                if (!StringUtils.isBlank(groupOptins)) {
                  List<Subject> optinSubjects = lookupSubject(subjectCache, groupOptins);
                  privsToAddForGroup.put(AccessPrivilege.OPTIN, optinSubjects);
                }
              }
              {
                String groupOptouts = (String)grouperLoaderGroupsResultset.getCell(i, GrouperLoaderResultset.GROUP_OPTOUTS_COL, false);
                if (!StringUtils.isBlank(groupOptouts)) {
                  List<Subject> optoutSubjects = lookupSubject(subjectCache, groupOptouts);
                  privsToAddForGroup.put(AccessPrivilege.OPTOUT, optoutSubjects);
                }
              }
              {
                String groupAttrReaders = (String)grouperLoaderGroupsResultset.getCell(i, GrouperLoaderResultset.GROUP_ATTR_READERS_COL, false);
                if (!StringUtils.isBlank(groupAttrReaders)) {
                  List<Subject> groupAttrReadSubjects = lookupSubject(subjectCache, groupAttrReaders);
                  privsToAddForGroup.put(AccessPrivilege.GROUP_ATTR_READ, groupAttrReadSubjects);
                }
              }
              {
                String groupAttrUpdaters = (String)grouperLoaderGroupsResultset.getCell(i, GrouperLoaderResultset.GROUP_ATTR_UPDATERS_COL, false);
                if (!StringUtils.isBlank(groupAttrUpdaters)) {
                  List<Subject> groupAttrUpdateSubjects = lookupSubject(subjectCache, groupAttrUpdaters);
                  privsToAddForGroup.put(AccessPrivilege.GROUP_ATTR_UPDATE, groupAttrUpdateSubjects);
                }
              }
            }
            GrouperLoaderLogger.addLogEntry("overallLog", "groupNameFromGroupQueryCount", groupNamesFromGroupQuery.size());
            
          }
      
          if (LOG.isDebugEnabled()) {
            LOG.debug(groupNameOverall + ": found " + groupMetadataNumberOfRows + " number of metadata rows");
          }
          GrouperLoaderLogger.addLogEntry("overallLog", "metadataRowCount", groupMetadataNumberOfRows);
      
          if (!loaderManagesDisplayNameForGroupList) {
            groupNameToDisplayName = null;
          }
          
          if (!loaderManagesDescriptionForGroupList) {
            groupNameToDescription = null;
          }
          
          //End group metadata
          //#######################################

          syncGroupList(grouperLoaderResultsetOverall, startTime, grouperSession,
              andGroups, groupTypes, groupLikeString, groupNameOverall, hib3GrouploaderLogOverall,
              statusOverall, loaderJobBean.getGrouperLoaderDb(), groupNameToDisplayName,
              groupNameToDescription, privsToAdd, groupNamesFromGroupQuery,
              loaderJobBean.getGrouperLoaderDisplayNameSyncType(),
              loaderJobBean.getDisplayNameSyncBaseFolderName(), loaderJobBean.getDisplayNameSyncLevels(), loaderJobBean.getGrouperFailsafeBean(),
              this
              );
          
        } finally {
          hib3GrouploaderLogOverall.setStatus(statusOverall[0].name());
        }
      }
    }, 
    
    /** 
     * various change log jobs on the system
     */
    CHANGE_LOG {
          
          /**
           * 
           * @see edu.internet2.middleware.grouper.app.loader.GrouperLoaderType#attributeRequired(java.lang.String)
           */
          @Override
          public boolean attributeRequired(String attributeName) {
            return false;
          }
      
          /**
           * 
           * @see edu.internet2.middleware.grouper.app.loader.GrouperLoaderType#attributeOptional(java.lang.String)
           */
          @Override
          public boolean attributeOptional(String attributeName) {
            return false;
          }
          
          /**
           * sync up a group membership based on query and db
           * @param loaderJobBean
           */
          @SuppressWarnings("unchecked")
          @Override
          public void runJob(LoaderJobBean loaderJobBean) {
            
            Map<String, Object> debugMap = LOG.isDebugEnabled() ? new LinkedHashMap<String, Object>() : null;

            if (LOG.isDebugEnabled()) {
              debugMap.put("operation", "runJob");
            }
            
            try {
            GrouperContext.createNewDefaultContext(GrouperEngineBuiltin.LOADER, false, true);

            Hib3GrouperLoaderLog hib3GrouploaderLog = loaderJobBean.getHib3GrouploaderLogOverall();
            
              if (LOG.isDebugEnabled()) {
                debugMap.put("jobName", hib3GrouploaderLog.getJobName());
              }
              
            if (StringUtils.equals(GROUPER_CHANGE_LOG_TEMP_TO_CHANGE_LOG, hib3GrouploaderLog.getJobName())) {
    
                int recordsProcessed = ChangeLogTempToEntity.convertRecordsWrapper(hib3GrouploaderLog);
                
                if (LOG.isDebugEnabled()) {
                  debugMap.put("success", true);
                  debugMap.put("recordsProcessed", recordsProcessed);
                }
            } else if (hib3GrouploaderLog.getJobName().startsWith(GROUPER_CHANGE_LOG_CONSUMER_PREFIX)) {
              ChangeLogHelper.processRecordsWrapper(hib3GrouploaderLog);
            } else {
              throw new RuntimeException("Cant find implementation for job: " + hib3GrouploaderLog.getJobName());
            }
            } finally {
              if (LOG.isDebugEnabled()) {
                LOG.debug(GrouperUtil.mapToString(debugMap));
              }
            }
          }
        }, 
        
  /** 
   * various messaging jobs on the system
   */
  MESSAGE_LISTENER {

    /**
     * 
     * @see edu.internet2.middleware.grouper.app.loader.GrouperLoaderType#attributeRequired(java.lang.String)
     */
    @Override
    public boolean attributeRequired(String attributeName) {
      return false;
    }

    /**
     * 
     * @see edu.internet2.middleware.grouper.app.loader.GrouperLoaderType#attributeOptional(java.lang.String)
     */
    @Override
    public boolean attributeOptional(String attributeName) {
      return false;
    }

    /**
     * sync up a group membership based on query and db
     * @param loaderJobBean
     */
    @SuppressWarnings("unchecked")
    @Override
    public void runJob(LoaderJobBean loaderJobBean) {

      Map<String, Object> debugMap = LOG.isDebugEnabled() ? new LinkedHashMap<String, Object>()
          : null;

      if (LOG.isDebugEnabled()) {
        debugMap.put("operation", "runMessagingJob");
      }

      try {
        GrouperContext.createNewDefaultContext(GrouperEngineBuiltin.LOADER, false, true);

        Hib3GrouperLoaderLog hib3GrouploaderLog = loaderJobBean
            .getHib3GrouploaderLogOverall();

        if (LOG.isDebugEnabled()) {
          debugMap.put("jobName", hib3GrouploaderLog.getJobName());
        }

        if (hib3GrouploaderLog.getJobName().startsWith(
            GROUPER_MESSAGING_LISTENER_PREFIX)) {

          String listenerName = hib3GrouploaderLog.getJobName().substring(
              GROUPER_MESSAGING_LISTENER_PREFIX.length());

          if (LOG.isDebugEnabled()) {
            debugMap.put("listenerName", listenerName);
          }

          try {
            //ok, we have the sequence, and the job name, lets get the change log records after that sequence, and give them to the 
            //consumer
            String theClassName = GrouperLoaderConfig.retrieveConfig()
                .propertyValueString("messaging.listener." + listenerName + ".class");

            if (LOG.isDebugEnabled()) {
              debugMap.put("className", theClassName);
            }

            Class<?> theClass = GrouperUtil.forName(theClassName);

            if (LOG.isDebugEnabled()) {
              debugMap.put("class found", true);
            }

            MessagingListenerBase messagingListenerBase = (MessagingListenerBase) GrouperUtil
                .newInstance(theClass);

            if (LOG.isDebugEnabled()) {
              debugMap.put("instance created", true);
            }

            MessagingListenerController.processRecords(listenerName, hib3GrouploaderLog,
                messagingListenerBase);

            if (LOG.isDebugEnabled()) {
              debugMap.put("success", true);
              debugMap.put("recordsProcessed", hib3GrouploaderLog.getTotalCount());
            }
          } catch (RuntimeException re) {
            LOG.error("Problem with change log consumer: " + listenerName, re);
            throw re;
          }
        } else {
          throw new RuntimeException("Cant find implementation for job: "
              + hib3GrouploaderLog.getJobName());
        }
      } finally {
        if (LOG.isDebugEnabled()) {
          LOG.debug(GrouperUtil.mapToString(debugMap));
        }
      }
    }
  },

    /** 
     * simple sql query where all results are all members of group.
     * must have a subject_id col, and optionally a subject_source_id col
     */
    ATTR_SQL_SIMPLE{
      
      /**
       * 
       * @see edu.internet2.middleware.grouper.app.loader.GrouperLoaderType#attributeRequired(java.lang.String)
       */
      @Override
      public boolean attributeRequired(String attributeName) {
        //cant think of a required one
        return false;
      }
    
      /**
       * 
       * @see edu.internet2.middleware.grouper.app.loader.GrouperLoaderType#attributeOptional(java.lang.String)
       */
      @Override
      public boolean attributeOptional(String attributeName) {
        return StringUtils.equals(GrouperLoader.ATTRIBUTE_LOADER_ATTR_QUERY, attributeName)
            || StringUtils.equals(GrouperLoader.ATTRIBUTE_LOADER_ATTR_SET_QUERY, attributeName)
            || StringUtils.equals(GrouperLoader.ATTRIBUTE_LOADER_ATTRS_LIKE, attributeName)
            || StringUtils.equals(GrouperLoader.ATTRIBUTE_LOADER_DB_NAME, attributeName)
            || StringUtils.equals(GrouperLoader.ATTRIBUTE_LOADER_INTERVAL_SECONDS, attributeName)
            || StringUtils.equals(GrouperLoader.ATTRIBUTE_LOADER_PRIORITY, attributeName)
            || StringUtils.equals(GrouperLoader.ATTRIBUTE_LOADER_QUARTZ_CRON, attributeName)
            || StringUtils.equals(GrouperLoader.ATTRIBUTE_LOADER_SCHEDULE_TYPE, attributeName)
            || StringUtils.equals(GrouperLoader.ATTRIBUTE_LOADER_TYPE, attributeName)
            || StringUtils.equals(GrouperLoader.ATTRIBUTE_LOADER_ACTION_QUERY, attributeName)
            || StringUtils.equals(GrouperLoader.ATTRIBUTE_LOADER_ACTION_SET_QUERY, attributeName);
      }
      
      /**
       * sync up an attributeDefinition membership based on query and db
       */
      @SuppressWarnings("unchecked")
      @Override
      public void runJob(LoaderJobBean loaderJobBean) {

        GrouperContext.createNewDefaultContext(GrouperEngineBuiltin.LOADER, false, true);

        //      GrouperLoaderDb grouperLoaderDb, attributeDefName
        //      Hib3GrouperLoaderLog hib3GrouploaderLog, long startTime, GrouperSession grouperSession, 
        //      attributeLoaderAttrQuery, attributeLoaderAttrSetQuery, attributeLoaderAttrsLike
        //   attributeLoaderActionQuery, attributeLoaderActionSetQuery
        
        syncOneAttributeDef(loaderJobBean.getAttributeDefName(), loaderJobBean.getHib3GrouploaderLogOverall(), 
            loaderJobBean.getGrouperLoaderDb(), 
            loaderJobBean.getStartTime(), loaderJobBean.getGrouperSession(), 
            loaderJobBean.getAttributeLoaderAttrsLike(), loaderJobBean.getAttributeLoaderAttrQuery(), 
            loaderJobBean.getAttributeLoaderAttrSetQuery(), loaderJobBean.getAttributeLoaderActionQuery(), 
            loaderJobBean.getAttributeLoaderActionSetQuery());
        
      }
    }, 
    
    /** 
     * simple ldap query where all results are all members of group.
     * must have a subject id attribute
     */
    LDAP_SIMPLE {
      
      /**
       * 
       * @see edu.internet2.middleware.grouper.app.loader.GrouperLoaderType#attributeRequired(java.lang.String)
       */
      @Override
      public boolean attributeRequired(String attributeName) {
        return StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapServerIdName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapFilterName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapQuartzCronName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapSubjectAttributeName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapTypeName(), attributeName);
      }

      /**
       * 
       * @see edu.internet2.middleware.grouper.app.loader.GrouperLoaderType#attributeOptional(java.lang.String)
       */
      @Override
      public boolean attributeOptional(String attributeName) {
        return StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapSearchDnName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapSearchScopeName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapSourceIdName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapAndGroupsName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapPriorityName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapSubjectIdTypeName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapSubjectExpressionName(), attributeName)
            ;
        // not allowed: || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapGroupAttributeName(), attributeName)
        // not allowed: || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapExtraAttributesName(), attributeName)
        // not allowed: || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapGroupNameExpressionName(), attributeName)
        // not allowed: || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapGroupDisplayExtensionExpressionName(), attributeName)
        // not allowed: || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapGroupDescriptionExpressionName(), attributeName)
        // not allowed: || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapReadersName(), attributeName)
        // not allowed: || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapViewersName(), attributeName)
        // not allowed: || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapAdminsName(), attributeName)
        // not allowed: || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapUpdatersName(), attributeName)
        // not allowed: || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapOptinsName(), attributeName)
        // not allowed: || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapOptoutsName(), attributeName)

      }
      
      /**
       * sync up an attributeDefinition membership based on query and db
       */
      @SuppressWarnings("unchecked")
      @Override
      public void runJob(LoaderJobBean loaderJobBean) {
    
        GrouperContext.createNewDefaultContext(GrouperEngineBuiltin.LOADER, false, true);
    
        //      GrouperLoaderDb grouperLoaderDb, attributeDefName
        //      Hib3GrouperLoaderLog hib3GrouploaderLog, long startTime, GrouperSession grouperSession, 
        //      attributeLoaderAttrQuery, attributeLoaderAttrSetQuery, attributeLoaderAttrsLike
        //   attributeLoaderActionQuery, attributeLoaderActionSetQuery
                
        final GrouperLoaderResultset grouperLoaderResultset = new GrouperLoaderResultset(loaderJobBean.getLdapServerId(), 
            loaderJobBean.getLdapFilter(), loaderJobBean.getLdapSearchDn(), loaderJobBean.getLdapSubjectAttribute(), 
            loaderJobBean.getLdapSourceId(), loaderJobBean.getLdapSubjectIdType(), loaderJobBean.getLdapSearchScope(), 
            loaderJobBean.getHib3GrouploaderLogOverall().getJobName(), 
            loaderJobBean.getHib3GrouploaderLogOverall(), loaderJobBean.getLdapSubjectExpression());
        
        syncOneGroupMembership(loaderJobBean.getGroupNameOverall(), loaderJobBean.getGroupNameOverall(), null, null, 
            loaderJobBean.getHib3GrouploaderLogOverall(), loaderJobBean.getStartTime(), 
            grouperLoaderResultset, false, loaderJobBean.getGrouperSession(), loaderJobBean.getAndGroups(), null, null, loaderJobBean.getGrouperFailsafeBean());
        
      }
    }, 
    
    /** 
     * ldap query where objects are group, and filter is for multi-valued object where all results are all members of group.
     * must have a subject id attribute
     */
    LDAP_GROUP_LIST {
      
      /**
       * 
       * @see edu.internet2.middleware.grouper.app.loader.GrouperLoaderType#attributeRequired(java.lang.String)
       */
      @Override
      public boolean attributeRequired(String attributeName) {
        
        return StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapServerIdName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapFilterName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapQuartzCronName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapSubjectAttributeName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapTypeName(), attributeName);
      }

      /**
       * 
       * @see edu.internet2.middleware.grouper.app.loader.GrouperLoaderType#attributeOptional(java.lang.String)
       */
      @Override
      public boolean attributeOptional(String attributeName) {
        return StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapSearchDnName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapSearchScopeName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapSourceIdName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapAndGroupsName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapPriorityName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapGroupsLikeName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapDeletePreviouslyManagedGroupsName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapSubjectIdTypeName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapExtraAttributesName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapGroupNameExpressionName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapGroupDisplayNameExpressionName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapGroupDescriptionExpressionName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapSubjectExpressionName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapGroupTypesName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapReadersName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapViewersName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapAdminsName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapUpdatersName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapOptinsName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapOptoutsName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapGroupAttrReadersName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapGroupAttrUpdatersName(), attributeName)
            ;
        
        //not allowed: StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapGroupAttributeName(), attributeName)
      }

      /**
       * sync up an attributeDefinition membership based on query and db
       */
      @SuppressWarnings("unchecked")
      @Override
      public void runJob(LoaderJobBean loaderJobBean) {
    
        GrouperContext.createNewDefaultContext(GrouperEngineBuiltin.LOADER, false, true);
    
        GrouperSession grouperSession = loaderJobBean.getGrouperSession();

        Hib3GrouperLoaderLog hib3GrouploaderLogOverall = loaderJobBean.getHib3GrouploaderLogOverall();
        GrouperLoaderStatus[] statusOverall = new GrouperLoaderStatus[]{GrouperLoaderStatus.SUCCESS};
        

        try {
        
          //      GrouperLoaderDb grouperLoaderDb, attributeDefName
          //      Hib3GrouperLoaderLog hib3GrouploaderLog, long startTime, GrouperSession grouperSession, 
          //      attributeLoaderAttrQuery, attributeLoaderAttrSetQuery, attributeLoaderAttrsLike
          //   attributeLoaderActionQuery, attributeLoaderActionSetQuery
            
          String ldapSubjectAttribute = loaderJobBean.getLdapSubjectAttribute();

          Map<String, String> groupNameToDisplayName = new LinkedHashMap<String, String>();
          Map<String, String> groupNameToDescription = new LinkedHashMap<String, String>();
          
          final GrouperLoaderResultset grouperLoaderResultsetOverall = new GrouperLoaderResultset();
          
          Set<String> groupNames = new HashSet<String>();
          
          grouperLoaderResultsetOverall.initForLdapListOfGroups(
              loaderJobBean.getLdapServerId(), 
              loaderJobBean.getLdapFilter(), loaderJobBean.getLdapSearchDn(), ldapSubjectAttribute, 
              loaderJobBean.getLdapSourceId(), loaderJobBean.getLdapSubjectIdType(), loaderJobBean.getLdapSearchScope(), 
              hib3GrouploaderLogOverall.getJobName(), 
              hib3GrouploaderLogOverall, 
              loaderJobBean.getLdapSubjectExpression(), loaderJobBean.getLdapExtraAttributes(),
              loaderJobBean.getLdapGroupNameExpression(), loaderJobBean.getLdapGroupDisplayNameExpression(),
              loaderJobBean.getLdapGroupDescriptionExpression(), groupNameToDisplayName, 
              groupNameToDescription, groupNames);
          
          if (StringUtils.isBlank(loaderJobBean.getLdapGroupDisplayNameExpression()) && groupNameToDisplayName.size() == 0) {
            // not managing display name
            groupNameToDisplayName = null;
          }
          
          if (StringUtils.isBlank(loaderJobBean.getLdapGroupDescriptionExpression()) && groupNameToDescription.size() == 0) {
            // not managing description
            groupNameToDescription = null;
          }
          
          String groupNameOverall = hib3GrouploaderLogOverall.getGroupNameFromJobName();
  
          GrouperContext.createNewDefaultContext(GrouperEngineBuiltin.LOADER, false, true);
  
          long startTime = loaderJobBean.getStartTime();
          
          List<Group> andGroups = loaderJobBean.getAndGroups();
          List<GroupType> groupTypes = GrouperUtil.nonNull(loaderJobBean.getGroupTypes());
          String groupLikeString = loaderJobBean.getGroupLikeString();

          Map<String, Subject> subjectCache = new HashMap<String, Subject>();
          Map<String, Map<Privilege, List<Subject>>> privsToAdd = new LinkedHashMap<String, Map<Privilege, List<Subject>>>();
          
          initPrivilegesForGroup(grouperLoaderResultsetOverall, privsToAdd, subjectCache, AccessPrivilege.VIEW, loaderJobBean.getLdapGroupViewers());
          initPrivilegesForGroup(grouperLoaderResultsetOverall, privsToAdd, subjectCache, AccessPrivilege.READ, loaderJobBean.getLdapGroupReaders());
          initPrivilegesForGroup(grouperLoaderResultsetOverall, privsToAdd, subjectCache, AccessPrivilege.ADMIN, loaderJobBean.getLdapGroupAdmins());
          initPrivilegesForGroup(grouperLoaderResultsetOverall, privsToAdd, subjectCache, AccessPrivilege.UPDATE, loaderJobBean.getLdapGroupUpdaters());
          initPrivilegesForGroup(grouperLoaderResultsetOverall, privsToAdd, subjectCache, AccessPrivilege.OPTIN, loaderJobBean.getLdapGroupOptins());
          initPrivilegesForGroup(grouperLoaderResultsetOverall, privsToAdd, subjectCache, AccessPrivilege.OPTOUT, loaderJobBean.getLdapGroupOptouts());
          initPrivilegesForGroup(grouperLoaderResultsetOverall, privsToAdd, subjectCache, AccessPrivilege.GROUP_ATTR_READ, loaderJobBean.getLdapGroupAttrReaders());
          initPrivilegesForGroup(grouperLoaderResultsetOverall, privsToAdd, subjectCache, AccessPrivilege.GROUP_ATTR_UPDATE, loaderJobBean.getLdapGroupAttrUpdaters());
          
          if (LOG.isDebugEnabled()) {
            LOG.debug(groupNameOverall + ": start syncing membership");
          }
        
          
          syncGroupList(grouperLoaderResultsetOverall, startTime, grouperSession,
              andGroups, groupTypes, groupLikeString, groupNameOverall, hib3GrouploaderLogOverall,
              statusOverall, loaderJobBean.getGrouperLoaderDb(), groupNameToDisplayName, groupNameToDescription,
              privsToAdd, groupNames, null, null, null, loaderJobBean.getGrouperFailsafeBean(), this);
          
        } finally {
          hib3GrouploaderLogOverall.setStatus(statusOverall[0].name());
        }


        
        
      }
    },
    /** 
     * ldap query where objects are users, and filter is for multi-valued object where all results are affiliations or 
     * something that represents the groups of users.
     */
    LDAP_GROUPS_FROM_ATTRIBUTES {
      
      /**
       * 
       * @see edu.internet2.middleware.grouper.app.loader.GrouperLoaderType#attributeRequired(java.lang.String)
       */
      @Override
      public boolean attributeRequired(String attributeName) {
        
        return StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapServerIdName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapFilterName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapQuartzCronName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapTypeName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapGroupAttributeName(), attributeName);
      }
    
      /**
       * 
       * @see edu.internet2.middleware.grouper.app.loader.GrouperLoaderType#attributeOptional(java.lang.String)
       */
      @Override
      public boolean attributeOptional(String attributeName) {
        return StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapSearchDnName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapSearchScopeName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapSourceIdName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapAndGroupsName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapPriorityName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapGroupsLikeName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapDeletePreviouslyManagedGroupsName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapSubjectIdTypeName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapExtraAttributesName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapSubjectAttributeName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapAttributeFilterExpressionName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapGroupNameExpressionName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapGroupDisplayNameExpressionName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapGroupDescriptionExpressionName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapSubjectExpressionName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapGroupTypesName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapReadersName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapViewersName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapAdminsName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapUpdatersName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapOptinsName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapOptoutsName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapGroupAttrReadersName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapGroupAttrUpdatersName(), attributeName)
            || StringUtils.equals(LoaderLdapUtils.grouperLoaderLdapResultsTransformationClassName(), attributeName)
            ;
      }
      
      /**
       * sync up an attributeDefinition membership based on query and db
       */
      @SuppressWarnings("unchecked")
      @Override
      public void runJob(LoaderJobBean loaderJobBean) {
    
        GrouperContext.createNewDefaultContext(GrouperEngineBuiltin.LOADER, false, true);
        
        GrouperSession grouperSession = loaderJobBean.getGrouperSession();

        Hib3GrouperLoaderLog hib3GrouploaderLogOverall = loaderJobBean.getHib3GrouploaderLogOverall();
        GrouperLoaderStatus[] statusOverall = new GrouperLoaderStatus[]{GrouperLoaderStatus.SUCCESS};
        

        try {
        
          //      GrouperLoaderDb grouperLoaderDb, attributeDefName
          //      Hib3GrouperLoaderLog hib3GrouploaderLog, long startTime, GrouperSession grouperSession, 
          //      attributeLoaderAttrQuery, attributeLoaderAttrSetQuery, attributeLoaderAttrsLike
          //   attributeLoaderActionQuery, attributeLoaderActionSetQuery
            
          Map<String, String> groupNameToDisplayName = new LinkedHashMap<String, String>();
          Map<String, String> groupNameToDescription = new LinkedHashMap<String, String>();

          final GrouperLoaderResultset grouperLoaderResultsetOverall = new GrouperLoaderResultset();
          grouperLoaderResultsetOverall.initForLdapGroupsFromAttributes(
              loaderJobBean.getLdapServerId(), 
              loaderJobBean.getLdapFilter(), loaderJobBean.getLdapSearchDn(), loaderJobBean.getLdapSubjectAttribute(), 
              loaderJobBean.getLdapGroupAttribute(), 
              loaderJobBean.getLdapSourceId(), loaderJobBean.getLdapSubjectIdType(), loaderJobBean.getLdapSearchScope(), 
              hib3GrouploaderLogOverall.getJobName(), 
              hib3GrouploaderLogOverall, 
              loaderJobBean.getLdapSubjectExpression(), loaderJobBean.getLdapExtraAttributes(),
              loaderJobBean.getLdapGroupNameExpression(), 
              loaderJobBean.getLdapGroupDisplayNameExpression(),
              loaderJobBean.getLdapGroupDescriptionExpression(),
              groupNameToDisplayName, groupNameToDescription, loaderJobBean.getLdapAttributeFilterExpression(),
              loaderJobBean.getLdapResultsTransformationClass());

          if (StringUtils.isBlank(loaderJobBean.getLdapGroupDisplayNameExpression()) && groupNameToDisplayName.size() == 0) {
            // not managing display name
            groupNameToDisplayName = null;
          }
          
          if (StringUtils.isBlank(loaderJobBean.getLdapGroupDescriptionExpression()) && groupNameToDescription.size() == 0) {
            // not managing description
            groupNameToDescription = null;
          }
          
          String groupNameOverall = hib3GrouploaderLogOverall.getGroupNameFromJobName();
  
          GrouperContext.createNewDefaultContext(GrouperEngineBuiltin.LOADER, false, true);
  
          long startTime = loaderJobBean.getStartTime();
          
          List<Group> andGroups = loaderJobBean.getAndGroups();
          List<GroupType> groupTypes = GrouperUtil.nonNull(loaderJobBean.getGroupTypes());
          String groupLikeString = loaderJobBean.getGroupLikeString();
          
          Map<String, Subject> subjectCache = new HashMap<String, Subject>();
          Map<String, Map<Privilege, List<Subject>>> privsToAdd = new LinkedHashMap<String, Map<Privilege, List<Subject>>>();
          
          initPrivilegesForGroup(grouperLoaderResultsetOverall, privsToAdd, subjectCache, AccessPrivilege.VIEW, loaderJobBean.getLdapGroupViewers());
          initPrivilegesForGroup(grouperLoaderResultsetOverall, privsToAdd, subjectCache, AccessPrivilege.READ, loaderJobBean.getLdapGroupReaders());
          initPrivilegesForGroup(grouperLoaderResultsetOverall, privsToAdd, subjectCache, AccessPrivilege.ADMIN, loaderJobBean.getLdapGroupAdmins());
          initPrivilegesForGroup(grouperLoaderResultsetOverall, privsToAdd, subjectCache, AccessPrivilege.UPDATE, loaderJobBean.getLdapGroupUpdaters());
          initPrivilegesForGroup(grouperLoaderResultsetOverall, privsToAdd, subjectCache, AccessPrivilege.OPTIN, loaderJobBean.getLdapGroupOptins());
          initPrivilegesForGroup(grouperLoaderResultsetOverall, privsToAdd, subjectCache, AccessPrivilege.OPTOUT, loaderJobBean.getLdapGroupOptouts());
          initPrivilegesForGroup(grouperLoaderResultsetOverall, privsToAdd, subjectCache, AccessPrivilege.GROUP_ATTR_READ, loaderJobBean.getLdapGroupAttrReaders());
          initPrivilegesForGroup(grouperLoaderResultsetOverall, privsToAdd, subjectCache, AccessPrivilege.GROUP_ATTR_UPDATE, loaderJobBean.getLdapGroupAttrUpdaters());

          if (LOG.isDebugEnabled()) {
            LOG.debug(groupNameOverall + ": start syncing membership");
          }
        
          
          syncGroupList(grouperLoaderResultsetOverall, startTime, grouperSession,
              andGroups, groupTypes, groupLikeString, groupNameOverall, hib3GrouploaderLogOverall,
              statusOverall, loaderJobBean.getGrouperLoaderDb(), groupNameToDisplayName,
              groupNameToDescription, privsToAdd, null, null, null, null, loaderJobBean.getGrouperFailsafeBean(), this);
          
        } finally {
          hib3GrouploaderLogOverall.setStatus(statusOverall[0].name());
        }
       
      }
    };


  /**
   * init the privilege for a group, add entries to the privsToAdd method
   * @param grouperLoaderResultsetOverall result set with groups
   * @param privsToAddForGroup map to add results to
   * @param subjectCache to help with resolving
   * @param privilege to add
   * @param subjectsWithPrivilege the subjects who have the privilege
   */
  public static void initPrivilegesForGroup(GrouperLoaderResultset grouperLoaderResultsetOverall, 
      Map<String, Map<Privilege, List<Subject>>> privsToAddForGroup, Map<String, Subject> subjectCache, 
      Privilege privilege, String subjectsWithPrivilege) {
    
    if (!StringUtils.isBlank(subjectsWithPrivilege)) {
      
      //same list for all groups
      List<Subject> subjectsWithPrivilegeList = lookupSubject(subjectCache, subjectsWithPrivilege);
      
      //first get the list of group names
      Set<String> groupNames = new LinkedHashSet<String>();
      for (int i = 0; i < grouperLoaderResultsetOverall.numberOfRows(); i++) {
        
        String groupName = (String)grouperLoaderResultsetOverall.retrieveRow(i).getCell("GROUP_NAME", true);
        
        if (StringUtils.isBlank(groupName)) {
          throw new RuntimeException("Why is group name blank???");
        }
        
        groupNames.add(groupName);
      }
      
      for (String groupName : groupNames) {
        
        //privs for a group
        Map<Privilege, List<Subject>> privsToAdd = privsToAddForGroup.get(groupName);
        if (privsToAdd == null) {
          privsToAdd = new HashMap<Privilege, List<Subject>>();
          privsToAddForGroup.put(groupName, privsToAdd);
          
        }
        //clone list just in case
        privsToAdd.put(privilege, new ArrayList<Subject>(subjectsWithPrivilegeList));
        
      }
    }

      
  }
  
    /**
   * 
   * @param members - members to be removed
   * @param group - group from which members need to be removed
   * @return true if at least one member was removed, false otherwise
   */
  private static boolean removeMembers(Set<Member> members, Group group) {
    
    boolean didSomething = false;
    
    for (Member member : members) {
      didSomething = true;
      GrouperLoaderLogger.initializeThreadLocalMap("membershipManagement");

      try {

        GrouperLoaderLogger.addLogEntry("membershipManagement", "groupName", group.getName());
        GrouperLoaderLogger.addLogEntry("membershipManagement", "subject", GrouperUtil.subjectToString(member.getSubject()));
        GrouperLoaderLogger.addLogEntry("membershipManagement", "operation", "remove");
        GrouperLoaderLogger.addLogEntry("membershipManagement", "reason", "groupNoLongerManaged");

        group.deleteMember(member);

        GrouperLoaderLogger.addLogEntry("membershipManagement", "success", true);
      } catch (RuntimeException re) {
        GrouperLoaderLogger.addLogEntry("membershipManagement", "success", false);
        GrouperLoaderLogger.addLogEntry("membershipManagement", "exception", ExceptionUtils.getStackTrace(re));
        throw re;
      } finally {
        GrouperLoaderLogger.doTheLogging("membershipManagement");
      }
      
    }
    
    return didSomething;
    
  }
  
  /**
   * remove members and delete groups only if all the conditions are met
   * @param grouperSession
   * @param groupsToBeDeleted
   * @param groupNamesFromGroupQuery
   * @param hib3GrouploaderLogOverall
   * @return set of deleted group names
   */
  private static Set<String> potentiallyDeleteGroups(final GrouperSession grouperSession, Set<Group> groupsToBeDeleted,
      final Set<String> groupNamesFromGroupQuery, final Hib3GrouperLoaderLog hib3GrouploaderLogOverall) {
    
    Set<String> deletedGroupNames = new HashSet<String>();
    
    for (Group group: groupsToBeDeleted) {
      // don't do anything to include/exclude, system of record groups
      if (GroupTypeTupleIncludeExcludeHook.nameIsIncludeExcludeRequireGroup(group.getName())) {
        continue;
      }
      
      long groupStartedMillis = System.currentTimeMillis();
      GrouperLoaderStatus status = GrouperLoaderStatus.SUCCESS;
      StringBuilder jobMessage = new StringBuilder();
      boolean didSomething = false;
      String groupName = group.getName();
      int memberCount = 0;
      long millisGetData = 0L;
      long millisSetData = 0L;
      
      GrouperLoaderLogger.initializeThreadLocalMap("groupManagement");

      try {

        GrouperLoaderLogger.addLogEntry("groupManagement", "groupNoLongerManaged", true);
        GrouperLoaderLogger.addLogEntry("groupManagement", "groupName", groupName);
      
        millisGetData = System.currentTimeMillis();
        Set<Member> members = GrouperUtil.nonNull(group.getImmediateMembers());
        millisGetData = System.currentTimeMillis() - millisGetData;
        memberCount = members.size();
        
        millisSetData = System.currentTimeMillis();
        didSomething = removeMembers(members, group);
        
        GrouperLoaderLogger.addLogEntry("groupManagement", "removeMemberCount", memberCount);
        
        boolean groupQueryContainsGroup = GrouperUtil.nonNull(groupNamesFromGroupQuery).contains(groupName);
        GrouperLoaderLogger.addLogEntry("groupManagement", "groupQueryContainsGroup", true);
        
        if (!groupQueryContainsGroup) {
          GrouperLoaderLogger.addLogEntry("groupManagement", "deleteGroup", true);

          //see if we need to log
          didSomething = true;
          StringBuilder theLog = new StringBuilder();
          int groupsDeleted = GroupTypeTupleIncludeExcludeHook.deleteGroupsIfNotUsed(grouperSession, 
              groupName, theLog, true);
          GrouperUtil.append(jobMessage, "\n", theLog.toString());
          if (groupsDeleted == 0) {
            //this is a problem, something is being used...  warning
            status = GrouperLoaderStatus.WARNING;
          } else {
            deletedGroupNames.add(groupName);
          }
        } else {
          GrouperLoaderLogger.addLogEntry("groupManagement", "deleteGroup", false);
        }
        millisSetData = System.currentTimeMillis() - millisSetData;
        
      } catch(Exception e) {
        didSomething = true;
        status = GrouperLoaderStatus.ERROR;
        LOG.error("Error on group: " + groupName, e);
        GrouperUtil.append(jobMessage, "\n", "Error: " + ExceptionUtils.getStackTrace(e));
      } finally {
        GrouperLoaderLogger.doTheLogging("groupManagement");
      }
      
      //if we did something, log it
      if (didSomething) {
        logPotentialGroupDelete(hib3GrouploaderLogOverall, groupStartedMillis, status, jobMessage,
            groupName, memberCount, millisGetData, millisSetData);
      }
      
    }
    return deletedGroupNames;
    
  }

  /**
   * @param hib3GrouploaderLogOverall
   * @param groupStartedMillis
   * @param status
   * @param jobMessage
   * @param groupName
   * @param memberCount
   * @param millisGetData
   * @param millisSetData
   */
  private static void logPotentialGroupDelete(final Hib3GrouperLoaderLog hib3GrouploaderLogOverall,
      long groupStartedMillis, GrouperLoaderStatus status, StringBuilder jobMessage,
      String groupName, int memberCount, long millisGetData, long millisSetData) {
    try {
      GrouperLoaderLogger.initializeThreadLocalMap("subjobLog");

      Hib3GrouperLoaderLog hib3GrouploaderLog = new Hib3GrouperLoaderLog();
      //make a new log object for this one subgroup
      hib3GrouploaderLog.setHost(GrouperUtil.hostname());
      hib3GrouploaderLog.setJobName("subjobFor_" + groupName);
      hib3GrouploaderLog.setStartedTime(new Timestamp(groupStartedMillis));
      hib3GrouploaderLog.setStatus(status.name());
      hib3GrouploaderLog.setParentJobId(hib3GrouploaderLogOverall.getId());
      hib3GrouploaderLog.setParentJobName(hib3GrouploaderLogOverall.getJobName());
      // the daemon logs screen shows the job message, not the job description
      hib3GrouploaderLog.setJobMessage(StringUtils.trimToNull(jobMessage.toString()));
      hib3GrouploaderLog.setDeleteCount(memberCount);
      long endTime = System.currentTimeMillis();
      hib3GrouploaderLog.setEndedTime(new Timestamp(endTime));
      hib3GrouploaderLog.setMillis((int)(endTime-groupStartedMillis));
      hib3GrouploaderLog.setMillisGetData(new Integer((int)millisGetData));
      hib3GrouploaderLog.setMillisLoadData(new Integer((int)millisSetData));
      
      hib3GrouploaderLog.setJobType(hib3GrouploaderLogOverall.getJobType());
      hib3GrouploaderLog.setJobScheduleType(hib3GrouploaderLogOverall.getJobScheduleType());
      hib3GrouploaderLog.setJobScheduleIntervalSeconds(hib3GrouploaderLogOverall.getJobScheduleIntervalSeconds());
      hib3GrouploaderLog.setJobSchedulePriority(hib3GrouploaderLogOverall.getJobSchedulePriority());
      hib3GrouploaderLog.setJobScheduleQuartzCron(hib3GrouploaderLogOverall.getJobScheduleQuartzCron());
      
      
      hib3GrouploaderLog.store();
      
      GrouperLoaderLogger.addLogEntry("subjobLog", "success", true);
    } catch (RuntimeException re) {
      GrouperLoaderLogger.addLogEntry("subjobLog", "success", false);
      GrouperLoaderLogger.addLogEntry("subjobLog", "exception", ExceptionUtils.getStackTrace(re));
      
      throw re;
    
    } finally {              
      GrouperLoaderLogger.doTheLogging("subjobLog");
    }            
    
    hib3GrouploaderLogOverall.addDeleteCount(memberCount);
    hib3GrouploaderLogOverall.store();
  }
  
  
  /**
   * sync a group list  
   * @param grouperLoaderResultsetOverall
   * @param startTime
   * @param grouperSession 
   * @param andGroups 
   * @param groupTypes 
   * @param groupLikeString 
   * @param groupNameOverall 
   * @param hib3GrouploaderLogOverall 
   * @param statusOverall 
   * @param grouperLoaderDb 
   * @param groupNameToDisplayName 
   * @param groupNameToDescription 
   * @param privsToAdd 
   * @param groupNamesFromGroupQuery if not null, this is the list of groups to sync
   */
  public static void syncGroupList(final GrouperLoaderResultset grouperLoaderResultsetOverall, long startTime,
      final GrouperSession grouperSession, final List<Group> andGroups, final List<GroupType> groupTypes, final String groupLikeString,
      final String groupNameOverall, final Hib3GrouperLoaderLog hib3GrouploaderLogOverall,
      final GrouperLoaderStatus[] statusOverall, final GrouperLoaderDb grouperLoaderDb,
      final Map<String, String> groupNameToDisplayName, final Map<String, String> groupNameToDescription,
      final Map<String, Map<Privilege, List<Subject>>> privsToAdd, final Set<String> groupNamesFromGroupQuery,
      final GrouperLoaderDisplayNameSyncType grouperLoaderDisplayNameSyncType, final String displayNameSyncBaseFolderName,
      final Integer displayNameSyncLevels, final GrouperFailsafeBean grouperFailsafeBean, final GrouperLoaderType grouperLoaderType) {
        
    long startTimeLoadData = 0;
    boolean failsafeProblem = false;

    // a group list loader saved by a delegated (non-wheel) loader editor may only write groups under
    // folders that editor administers: stop before anything is written otherwise (security fix)
    GrouperLoaderTargetAuthorization.assertRunAllowed(hib3GrouploaderLogOverall.getGroupUuid(),
        grouperLoaderResultsetOverall.groupNames(), groupNamesFromGroupQuery, andGroups, groupLikeString);
    try {
    
      if (LOG.isDebugEnabled()) {
        LOG.debug(groupNameOverall + ": found " + grouperLoaderResultsetOverall.numberOfRows() + " members overall");
      }
      
      GrouperLoaderLogger.addLogEntry("overallLog", "rowsFromExternal", grouperLoaderResultsetOverall.numberOfRows());

      hib3GrouploaderLogOverall.setMillisGetData((int)(System.currentTimeMillis()-startTime));
  
      startTimeLoadData =  System.currentTimeMillis();
  
      Set<String> groupNames = grouperLoaderResultsetOverall.groupNames();
      
      if (LOG.isDebugEnabled()) {
        LOG.debug(groupNameOverall + ": syncing membership for " + groupNames.size() + " groups");
      }
      GrouperLoaderLogger.addLogEntry("overallLog", "groupSizeExternal", groupNames.size());
      
      Set<String> groupNamesFromGroupQueryAndMembershipQuery = new HashSet<String>();
      groupNamesFromGroupQueryAndMembershipQuery.addAll(GrouperUtil.nonNull(groupNames));
      groupNamesFromGroupQueryAndMembershipQuery.addAll(GrouperUtil.nonNull(groupNamesFromGroupQuery));
      
      // for the (deprecated) groups like string path we must empty groups this loader created even if a
      // previous run already marked them grouperLoaderMetadataLoaded=false, so do not require loaded=true
      // there.  the deletePreviouslyManagedGroups / mark-loaded-false paths (blank like string) keep the
      // loaded=true requirement.
      Set<Group> groupsNoLongerManagedByLoader = getGroupsNoLongerMangedByLoader(
          groupNamesFromGroupQueryAndMembershipQuery, hib3GrouploaderLogOverall.getGroupUuid(),
          StringUtils.isBlank(groupLikeString));

      GrouperLoaderLogger.addLogEntry("overallLog", "groupsNoLongerManagedByLoaderCount", GrouperUtil.length(groupsNoLongerManagedByLoader));

      // determine (once) whether groups previously managed by this loader that are no longer in the
      // source should be deleted.  this uses the per-loader attribute (falling back to the global
      // config property).  only applies when there is no (deprecated) groups like string, which the
      // two are mutually exclusive.
      Group loaderGroupForDelete = StringUtils.isBlank(hib3GrouploaderLogOverall.getGroupUuid()) ? null
          : GroupFinder.findByUuid(grouperSession, hib3GrouploaderLogOverall.getGroupUuid(), false);
      boolean deletePreviouslyManagedGroups = StringUtils.isBlank(groupLikeString)
          && shouldDeletePreviouslyManagedGroups(loaderGroupForDelete, grouperLoaderType);

      if (grouperFailsafeBean != null && grouperFailsafeBean.isUseFailsafe()){
        // lets see what current membership count is and see if failsafe
        
        int currentMembershipsSize = -1;

        {
          String queryPrefix = "select count(1) from grouper_memberships gm, grouper_groups gg, grouper_fields gf "
              + " where gm.mship_type = 'immediate' and gg.id = gm.owner_group_id "
              + " and gf.id = gm.field_id and gf.name = 'members' and gg.name ";
            
          //lets see which type to do
          if (!StringUtils.isBlank(groupLikeString)) {
            
            currentMembershipsSize = new GcDbAccess().sql(queryPrefix + " like ?").addBindVar(groupLikeString).select(int.class);
                          
          } else {
            if (GrouperUtil.length(groupNamesFromGroupQueryAndMembershipQuery) == 0) {
              currentMembershipsSize = 0;
            } else {
              //just batch up the group names to get the results, in size of 100
              int numberOfBatches = GrouperUtil.batchNumberOfBatches(groupNamesFromGroupQueryAndMembershipQuery, 800);
    
              List<String> groupNamesList = new ArrayList<String>(groupNamesFromGroupQueryAndMembershipQuery);
    
              for (int i=0;i<numberOfBatches;i++) {
                
                List<String> groupNamesInBatch = GrouperUtil.batchList(groupNamesList, 800, i);
                
                GcDbAccess gcDbAccess = new GcDbAccess().sql(queryPrefix + " in ("+ GrouperClientUtils.appendQuestions(groupNamesInBatch.size()) + ")");
                for (String groupName : groupNamesInBatch) {
                  gcDbAccess.addBindVar(groupName);
                }
                currentMembershipsSize += gcDbAccess.select(int.class);
    
              }
            }
          }
        }
        
        int currentNumberOfGroups = -1;
        
        {
          String queryPrefix = "select count(1) from grouper_groups gg where gg.name ";

          if (!StringUtils.isBlank(groupLikeString)) {
            
            currentNumberOfGroups = new GcDbAccess().sql(queryPrefix + " like ?").addBindVar(groupLikeString).select(int.class);
                          
          } else {
            if (GrouperUtil.length(groupNamesFromGroupQueryAndMembershipQuery) == 0) {
              currentNumberOfGroups = 0;
            } else {
              //just batch up the group names to get the results, in size of 100
              int numberOfBatches = GrouperUtil.batchNumberOfBatches(groupNamesFromGroupQueryAndMembershipQuery, 800);
    
              List<String> groupNamesList = new ArrayList<String>(groupNamesFromGroupQueryAndMembershipQuery);
    
              for (int i=0;i<numberOfBatches;i++) {
                
                List<String> groupNamesInBatch = GrouperUtil.batchList(groupNamesList, 800, i);
                
                GcDbAccess gcDbAccess = new GcDbAccess().sql(queryPrefix + " in ("+ GrouperClientUtils.appendQuestions(groupNamesInBatch.size()) + ")");
                for (String groupName : groupNamesInBatch) {
                  gcDbAccess.addBindVar(groupName);
                }
                currentNumberOfGroups += gcDbAccess.select(int.class);
    
              }
            }
          }
        }
          
        int assumedAdditions = 0;
        int assumedDeletions = 0;
        if (grouperLoaderResultsetOverall.numberOfRows() > currentMembershipsSize) {
          assumedAdditions = grouperLoaderResultsetOverall.numberOfRows() - currentMembershipsSize;
        } else if (currentMembershipsSize > grouperLoaderResultsetOverall.numberOfRows()) {
          assumedDeletions = currentMembershipsSize - grouperLoaderResultsetOverall.numberOfRows();
        }
        
        if (grouperFailsafeBean != null 
            && grouperFailsafeBean.shouldAbortDueToTooManyOverallMembersRemoved(currentMembershipsSize, 
                assumedDeletions, assumedAdditions)) {
          statusOverall[0] = GrouperLoaderStatus.ERROR_FAILSAFE;
          hib3GrouploaderLogOverall.insertJobMessage("Failsafe error current mship count: " + currentMembershipsSize + ", assumed deletions: " + assumedDeletions + ", assumedInserts: " + assumedAdditions
              + " unless data problem is fixed, failsafe is approved, or failsafe settings changed");
          hib3GrouploaderLogOverall.setMillisLoadData((int)(System.currentTimeMillis()-startTimeLoadData));
          hib3GrouploaderLogOverall.store();
          failsafeProblem = true;
          return;
        } 

      }
      
      // when we are going to delete these groups (below, after membership sync) do NOT mark their
      // loaderMetadata grouperLoaderMetadataLoaded=false here.  the delete relies on that marker
      // (via getGroupsNoLongerMangedByLoader) being loaded=true, and if a delete fails (e.g. the
      // group is still in use) we want the group to remain a candidate for deletion on the next run.
      // this applies both to the deletePreviouslyManagedGroups option and to the (deprecated) groups
      // like string, which now only acts on groups carrying this loader's metadata.
      if (!deletePreviouslyManagedGroups && StringUtils.isBlank(groupLikeString)) {
        updateLoaderMetadataForGroupsNoLongerInLoader(groupsNoLongerManagedByLoader);
      }
      
      //#######################################
      //Delete records in groups not there anymore.  maybe delete group too
      if (!StringUtils.isBlank(groupLikeString)) {
        
        //lets see which names are not in that list
        Set<String> groupNamesManaged = HibernateSession.byHqlStatic()
          .createQuery("select g.nameDb from Group g where g.nameDb like :thePattern")
          .setString("thePattern", groupLikeString).listSet(String.class);
        
        int totalManagedGroupsCount = groupNamesManaged.size();
        int totalManagedGroupsBeingClearedCount = 0;
        int totalManagedGroupsAlreadyEmptyCount = 0;
        
        // cache data gathered during first round
        Map<String, Long> getDataTimes = new HashMap<String, Long>();
        Map<String, Set<Member>> immediateMembers = new HashMap<String, Set<Member>>();
        Map<String, Group> groups = new HashMap<String, Group>();
      
        //take out the ones which exist
        groupNamesManaged.removeAll(groupNames);
        // also take out the ones still in the group query: they are legitimately managed by this loader
        // (their memberships are synced below) even when they are currently empty, so they must not be
        // treated as emptying/delete candidates or counted as skipped for missing loader metadata.
        groupNamesManaged.removeAll(GrouperUtil.nonNull(groupNamesFromGroupQuery));
        
        // Failsafe counts use the groups-like scope even when loader metadata is missing.
        // Keep mutation candidates separate so the metadata ownership check still protects those groups.
        Set<String> groupNamesForFailsafe = new LinkedHashSet<String>(groupNamesManaged);

        // Only clear or delete groups carrying this loader's metadata group id, regardless of the
        // loaded flag. Groups merely matching the like pattern are left alone.
        {
          Set<String> groupNamesManagedByThisLoader = new HashSet<String>();
          for (Group groupNoLongerManaged : GrouperUtil.nonNull(groupsNoLongerManagedByLoader)) {
            groupNamesManagedByThisLoader.add(groupNoLongerManaged.getName());
          }
          // the groups we are about to drop (match the like pattern, not in either query, but not managed
          // by this loader) are the skipped groups
          Set<String> skippedGroupNames = new LinkedHashSet<String>(groupNamesManaged);
          skippedGroupNames.removeAll(groupNamesManagedByThisLoader);
          groupNamesManaged.retainAll(groupNamesManagedByThisLoader);
          int skippedForNoMetadataCount = skippedGroupNames.size();
          if (skippedForNoMetadataCount > 0) {
            List<String> skippedGroupNamesToShow = new ArrayList<String>(skippedGroupNames);
            if (skippedGroupNamesToShow.size() > 10) {
              skippedGroupNamesToShow = skippedGroupNamesToShow.subList(0, 10);
            }
            String skippedMessage = "Skipped " + skippedForNoMetadataCount
                + " group(s) matching the groups like pattern that do not have loader metadata for this loader."
                + " Skipped group name(s)" + (skippedForNoMetadataCount > 10 ? " (first 10)" : "") + ": "
                + StringUtils.join(skippedGroupNamesToShow, ", ");
            GrouperLoaderLogger.addLogEntry("overallLog", "groupsSkippedForNoLoaderMetadataCount", skippedForNoMetadataCount);
            hib3GrouploaderLogOverall.insertJobMessage(skippedMessage);
            if (LOG.isDebugEnabled()) {
              LOG.debug(groupNameOverall + ": " + skippedMessage);
            }
          }
        }
        
        if (grouperFailsafeBean == null || !grouperFailsafeBean.isUseFailsafe()) {
          groupNamesForFailsafe.retainAll(groupNamesManaged);
        }

        Boolean isIncludeExclude = null;
        
        for (String groupNameEmpty : groupNamesForFailsafe) {
          
          //if we need to figure this out
          if (isIncludeExclude == null) {
            isIncludeExclude = false;
            //if it ends in a suffix
            if (GroupTypeTupleIncludeExcludeHook.nameIsIncludeExcludeRequireGroup(groupNameEmpty)) {
              isIncludeExclude = true;
            } else {
              //else if there is a system of record for it
              if (GroupFinder.findByName(grouperSession, groupNameEmpty 
                  + GroupTypeTupleIncludeExcludeHook.systemOfRecordExtensionSuffix(), false) != null) {
                isIncludeExclude = true;
              }
            }
          }
  
          //now... if it is includeExclude
          if (isIncludeExclude) {
            //make sure this is the system of record group
            if (!groupNameEmpty.endsWith(GroupTypeTupleIncludeExcludeHook.systemOfRecordExtensionSuffix())) {
              groupNamesManaged.remove(groupNameEmpty);
              totalManagedGroupsCount--;
              continue;
            }
          }
          
          Long millisGetData = 0L;
          Group groupEmpty = GroupFinder.findByName(grouperSession, groupNameEmpty, false);
          if (groupEmpty == null) {
            continue;
          }
            
          millisGetData = System.currentTimeMillis();
          Set<Member> members = GrouperUtil.nonNull(groupEmpty.getImmediateMembers());
          millisGetData = System.currentTimeMillis() - millisGetData;

          if (members.size() > 0) {
            totalManagedGroupsBeingClearedCount++;
          } else {
            totalManagedGroupsAlreadyEmptyCount++;
          }
          
          getDataTimes.put(groupNameEmpty, millisGetData);
          immediateMembers.put(groupNameEmpty, members);
          groups.put(groupNameEmpty, groupEmpty);
        }
        
        int totalManagedGroupsWithMembersCount = totalManagedGroupsCount - totalManagedGroupsAlreadyEmptyCount;

        if (grouperFailsafeBean != null 
            && grouperFailsafeBean.shouldAbortDueToTooManyGroupListManagedGroupsBeingCleared(totalManagedGroupsWithMembersCount, totalManagedGroupsBeingClearedCount)) {
          statusOverall[0] = GrouperLoaderStatus.ERROR_FAILSAFE;
          hib3GrouploaderLogOverall.insertJobMessage("Can't clear out "
              + totalManagedGroupsBeingClearedCount + " groups (totalManagedGroupsWithMembersCount: "
              + totalManagedGroupsWithMembersCount + ")"
              + " unless data problem is fixed, failsafe is approved, or failsafe settings changed");
          hib3GrouploaderLogOverall.setMillisLoadData((int)(System.currentTimeMillis()-startTimeLoadData));
          hib3GrouploaderLogOverall.store();
          failsafeProblem = true;
          return;
        } 

        for (String groupNameEmpty : groupNamesManaged) {
          Group groupEmpty = groups.get(groupNameEmpty);
          if (groupEmpty == null) {
            continue;
          }
          
          long millisGetData = getDataTimes.get(groupNameEmpty);
          Set<Member> members = immediateMembers.get(groupNameEmpty);
          
          long groupStartedMillis = System.currentTimeMillis();
          int memberCount = 0;
          GrouperLoaderStatus status = GrouperLoaderStatus.SUCCESS;
          StringBuilder jobMessage = new StringBuilder();
          boolean didSomething = false;
          long millisSetData = 0;
          
          GrouperLoaderLogger.initializeThreadLocalMap("groupManagement");

          try {

            GrouperLoaderLogger.addLogEntry("groupManagement", "groupNoLongerManaged", true);
            GrouperLoaderLogger.addLogEntry("groupManagement", "groupName", groupNameEmpty);
            
            //first of all remove members
            millisSetData = System.currentTimeMillis();
            memberCount = members.size();

            if(grouperFailsafeBean != null && grouperFailsafeBean.shouldAbortDueToTooManyMembersRemoved(memberCount, memberCount, 0)) {
              status = GrouperLoaderStatus.ERROR_FAILSAFE;
              statusOverall[0] = GrouperLoaderStatus.ERROR_FAILSAFE;
              String error = "Can't remove "
                  + memberCount + " members from " + groupEmpty.getName() + " (originalGroupSize: "
                  + memberCount + ") "
                  + " unless the failsafe is approved or settings are adjusted.";
              jobMessage.append(error);
              LOG.error("Failsafe error in loader job: '" + groupNameOverall + "', " + error);
              GrouperFailsafe.assignFailed("subjobFor_" + groupEmpty.getName());
              didSomething = true;
              GrouperLoaderLogger.addLogEntry("groupManagement", "failsafe", true);
              failsafeProblem = true;
              hib3GrouploaderLogOverall.insertJobMessage("Failsafe issue: '" + groupEmpty.getName() + "', ");
            } else {

              didSomething = removeMembers(members, groupEmpty);
  
              GrouperLoaderLogger.addLogEntry("groupManagement", "removeMemberCount", memberCount);
  
              //see if we are deleting group.  It must not be in the group query (if exists), and it 
              //must be configured to do this in the grouper loader properties
              boolean groupQueryContainsGroup = GrouperUtil.nonNull(groupNamesFromGroupQuery).contains(groupNameEmpty);
              GrouperLoaderLogger.addLogEntry("groupManagement", "groupQueryContainsGroup", true);
              if (!groupQueryContainsGroup && GrouperLoaderConfig.retrieveConfig().propertyValueBoolean(
                  "loader.sqlTable.likeString.removeGroupIfNotUsed", true)) {
  
                GrouperLoaderLogger.addLogEntry("groupManagement", "deleteGroup", true);
  
                //see if we need to log
                didSomething = true;
                StringBuilder theLog = new StringBuilder();
                int groupsDeleted = GroupTypeTupleIncludeExcludeHook.deleteGroupsIfNotUsed(grouperSession, 
                    groupNameEmpty, theLog, true);
                GrouperUtil.append(jobMessage, "\n", theLog.toString());
  
                if (groupsDeleted == 0) {
                  //this is a problem, something is being used...  warning
                  status = GrouperLoaderStatus.WARNING;
                }
                GrouperFailsafe.assignSuccess("subjobFor_" + groupEmpty.getName());
              } else {
                GrouperLoaderLogger.addLogEntry("groupManagement", "deleteGroup", false);
  
              }
              millisSetData = System.currentTimeMillis() - millisSetData;
            }
          } catch (Exception e) {
            didSomething = true;
            status = GrouperLoaderStatus.ERROR;
            LOG.error("Error on group: " + groupNameEmpty, e);
            GrouperUtil.append(jobMessage, "\n", "Error: " + ExceptionUtils.getStackTrace(e));
          } finally {
            GrouperLoaderLogger.doTheLogging("groupManagement");
          }
          
          //if we did something, log it
          if (didSomething) {
            
            logPotentialGroupDelete(hib3GrouploaderLogOverall, groupStartedMillis, status, jobMessage,
                groupNameEmpty, memberCount, millisGetData, millisSetData);
              
          }
        }
        
      }
      //End delete records in groups not there anymore.  maybe delete group too
      //#######################################

// TODO
//      if (grouperFailsafeBean != null 
//          && grouperFailsafeBean.shouldAbortDueToTooManyOverallMembersRemoved(originalManagedGroupsWithMembersCount, originalTotalMembershipSize, overallMembersToRemoveCount, overallMembersToAddCount)) {
//        statusOverall[0] = GrouperLoaderStatus.ERROR;
//        hib3GrouploaderLogOverall.insertJobMessage("Can't clear out "
//            + totalManagedGroupsBeingClearedCount + " groups (totalManagedGroupsWithMembersCount: "
//            + totalManagedGroupsWithMembersCount + ")"
//            + " unless data problem is fixed, failsafe is approved, or failsafe settings changed");
//        hib3GrouploaderLogOverall.setMillisLoadData((int)(System.currentTimeMillis()-startTimeLoadData));
//        hib3GrouploaderLogOverall.store();
//        return;
//      }


      int count=1;
      
      final long groupStartedMillis = System.currentTimeMillis();
      
      //if we are configured to, get the group names in one fell swoop
      // && GrouperLoaderConfig.retrieveConfig().propertyValueBoolean(
      // "loader.getAllGroupListMembershipsAtOnce", false);
      //2010/05/02 I think this didnt pan out as a performance gain...
      boolean getMembershipsAtOnce = false;
      
      
      //set of immediate memberships in the regsitry, key is group name, multikey by subjectId, and optionally sourceId
      //final Map<String, Set<MultiKey>> membershipsInRegistry = new HashMap<String, Set<MultiKey>>();
      
      if (getMembershipsAtOnce) {
        /*
        String queryPrefix = "select distinct a.value, gm.subjectIdDb, gm.subjectSourceIdDb "
          + "from Attribute a, Field f, Membership gms, Member gm, Field mf "
          + "where f.name = 'name' and a.fieldId = f.uuid "
          + "and gms.ownerUuid = a.groupUuid and gms.memberUuid = gm.uuid "
          + "and gms.fieldId = mf.uuid and mf.name = 'members' and mf.typeString = 'list' "
          + "and gms.type = 'immediate' and a.value  ";
        
        List<Object[]> result = null;
        //lets see which type to do
        if (!StringUtils.isBlank(groupLikeString)) {
          
          result = HibernateSession.byHqlStatic()
            .createQuery(queryPrefix + " like :thePattern")
            .setString("thePattern", groupLikeString).list(Object[].class);
                        
        } else {
          //just batch up the group names to get the results, in size of 100
          int numberOfBatches = GrouperUtil.batchNumberOfBatches(groupNames, 100);
          result = new ArrayList<Object[]>();

          List<String> groupNamesList = groupNames instanceof List ? (List)groupNames : new ArrayList<String>(groupNames);

          for (int i=0;i<numberOfBatches;i++) {
            
            List<String> groupNamesInBatch = GrouperUtil.batchList(groupNamesList, 100, i);
            
            ByHqlStatic byHqlStatic = HibernateSession.byHqlStatic();
            String queryInClause = HibUtils.convertToInClause(groupNamesInBatch, byHqlStatic);
            byHqlStatic.createQuery(queryPrefix + " in (" + queryInClause + ")");
            result.addAll(byHqlStatic.list(Object[].class));
            
          }
          
          
        }
        
        for (Object[] resultLine : GrouperUtil.nonNull(result)) {
          String groupName = (String)resultLine[0];
          String subjectId = (String)resultLine[1];
          String sourceId = (String)resultLine[2];
          
          Set<MultiKey> members = membershipsInRegistry.get(groupName);
          
          if (members == null) {
            members = new HashSet<MultiKey>();
            membershipsInRegistry.put(groupName, members);
          }
           
          //here is the exact
          members.add(new MultiKey(subjectId, sourceId));
          
          //put in the subjectId, lets hope there arent duplicates going on
          //members.add(new MultiKey(new Object[]{subjectId}));
          
        }
  
        */
      }

      Set<String> groupNamesToSync = new LinkedHashSet<String>();
      if (groupNamesFromGroupQuery != null) {
        groupNamesToSync.addAll(groupNamesFromGroupQuery);
      } else {
        groupNamesToSync.addAll(groupNames);
      }
      
      final boolean useThreads = GrouperLoaderConfig.retrieveConfig().propertyValueBoolean("loader.use.groupThreads", true);

      //see when threads are done processing
      List<GrouperFuture> futures = new ArrayList<GrouperFuture>();

      //if there were thread problems, run those again
      List<GrouperCallable> callablesWithProblems = new ArrayList<GrouperCallable>();

      int groupThreadPoolSize = GrouperLoaderConfig.retrieveConfig().propertyValueInt("loader.groupThreadPoolSize", 20);

      final String OVERALL_LOGGER_ID = GrouperLoaderLogger.retrieveOverallId();

      syncFolderList(groupNamesToSync, groupNameToDisplayName, grouperLoaderDisplayNameSyncType, displayNameSyncBaseFolderName,
          displayNameSyncLevels, hib3GrouploaderLogOverall, statusOverall);
      
      final boolean approved = grouperFailsafeBean == null ? false : GrouperFailsafe.isApproved(grouperFailsafeBean.getJobName());
      
      for (final String groupName : groupNamesToSync) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        if (LOG.isDebugEnabled()) {
          LOG.debug(groupNameOverall + ": syncing membership for " + groupName + " " + count + " out of " + groupNamesToSync.size() + " groups");
        }
        
        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("syncLogicForOneGroup: " + groupName) {

          @Override
          public Void callLogic() {
            
            try {
              GrouperLoaderLogger.assignOverallId(OVERALL_LOGGER_ID);
              GrouperLoaderLogger.initializeThreadLocalMap("subjobLog");
              GrouperLoaderLogger.addLogEntry("subjobLog", "groupName", groupName);
              
              GrouperFailsafeBean grouperFailsafeBeanLocal = grouperFailsafeBean == null ? null : grouperFailsafeBean.clone();
              if (approved && grouperFailsafeBeanLocal == null) {
                grouperFailsafeBeanLocal = new GrouperFailsafeBean();
              }
              // let the overall approve flow through
              if (approved) {
                grouperFailsafeBeanLocal.setUseFailsafe(false);
              }
              grouperFailsafeBeanLocal.setJobName("subjobFor_" + groupName);
              
              syncGroupLogicForOneGroup(grouperLoaderResultsetOverall,
                  GrouperSession.staticGrouperSession(), andGroups, groupTypes, hib3GrouploaderLogOverall,
                  statusOverall, groupNameToDisplayName, groupNameToDescription, privsToAdd,
                  groupStartedMillis, groupName, groupNameOverall, grouperFailsafeBeanLocal);
              
              GrouperLoaderLogger.addLogEntry("subjobLog", "success", true);
            } catch (RuntimeException re) {
              GrouperLoaderLogger.addLogEntry("subjobLog", "success", false);
              GrouperLoaderLogger.addLogEntry("subjobLog", "exception", ExceptionUtils.getStackTrace(re));
              
              throw re;
            
            } finally {              
              GrouperLoaderLogger.doTheLogging("subjobLog");
              
            }
            return null;
          }
        };

        if (!useThreads) {
          grouperCallable.callLogic();
        } else {
          GrouperFuture<Void> future = GrouperUtil.executorServiceSubmit(GrouperUtil.retrieveExecutorService(), grouperCallable, true);
          futures.add(future);
          
          GrouperFuture.waitForJob(futures, groupThreadPoolSize, callablesWithProblems);

        }

        count++;
      }

      //wait for the rest
      GrouperFuture.waitForJob(futures, 0, callablesWithProblems);

      GrouperCallable.tryCallablesWithProblems(callablesWithProblems);
      
      // remove groups last: all groups are now created and their memberships reconciled, so it is safe
      // to delete groups that are no longer in the source.  this makes a run apply changes in the order
      // add groups -> remove memberships -> add memberships -> remove groups.
      if (deletePreviouslyManagedGroups) {
        potentiallyDeleteGroups(grouperSession, groupsNoLongerManagedByLoader,
            groupNamesFromGroupQuery, hib3GrouploaderLogOverall);
      }
      
      if (LOG.isDebugEnabled()) {
        LOG.debug(groupNameOverall + ": done syncing membership");
      }
      
      //clean up loaderMetadata attribute from groups where the grouperLoaderMetadataGroupId no longer is loader group
      //this is now handled by the maintenance daemon (GrouperDaemonDeleteOldRecords)
      

    } finally {
      hib3GrouploaderLogOverall.setMillisLoadData((int)(System.currentTimeMillis()-startTimeLoadData));
      statusOverall[0] = getFinalStatusAfterUnresolvables(statusOverall[0], 
          hib3GrouploaderLogOverall.getTotalCount(), hib3GrouploaderLogOverall.getUnresolvableSubjectCount());
      if (!failsafeProblem && statusOverall[0] != null && !statusOverall[0].isError()) {
        GrouperFailsafe.assignSuccess(hib3GrouploaderLogOverall.getJobName());
      }
      if (failsafeProblem || GrouperLoaderStatus.ERROR_FAILSAFE == statusOverall[0]) {
        GrouperFailsafe.assignFailed(hib3GrouploaderLogOverall.getJobName());
        grouperFailsafeBean.notifyEmailAboutFailsafe();
      }

    }
    
  }

  /**
   * input: 
   * name -> a:b:c:d
   * displayName -> A1:B1:C1:D1
   * 
   * output:
   * a -> A1
   * a:b -> A1:B1
   * a:b:c -> A1:B1:C1
   * a:b:c:d -> A1:B1:C1:D1
   */
  private static Map<String, String> seperateNamesAndDisplayNames(String name, String displayName) {
    
    Map<String, String> stemNamesAndDisplayNames = new HashMap<String, String>();
    
    stemNamesAndDisplayNames.put(name, displayName);
    
    List<String> parentStemNames = new ArrayList<String>(GrouperUtil.findParentStemNames(name));
    List<String> parentDisplayNames = new ArrayList<String>(GrouperUtil.findParentStemNames(displayName));
    
    if (parentStemNames != null && parentDisplayNames != null && parentStemNames.size() == parentDisplayNames.size()) {

      for (int i=0; i<parentStemNames.size(); i++) {
        String individualName = parentStemNames.get(i);
        if (!StringUtils.equals(":", individualName)) {
          String individualDisplayName = parentDisplayNames.get(i);
          stemNamesAndDisplayNames.put(individualName, individualDisplayName);
        }
      }
      
    }
    
    return stemNamesAndDisplayNames;
  }
  
  /**
   * 
   * @param groupNamesToSync
   * @param groupNameToDisplayName
   * @param grouperLoaderDisplayNameSyncType
   * @param displayNameSyncBaseFolderName
   * @param displayNameSyncLevels
   */
  protected static void syncFolderList(Set<String> groupNamesToSync, Map<String, String> groupNameToDisplayName, 
      final GrouperLoaderDisplayNameSyncType grouperLoaderDisplayNameSyncType,  final String displayNameSyncBaseFolderName,
      final Integer displayNameSyncLevels, final Hib3GrouperLoaderLog hib3GrouploaderLogOverall, final GrouperLoaderStatus[] statusOverall) {
    
    if (!GrouperConfig.retrieveConfig().propertyValueBoolean("loader.preCreateFolders", true)) {
      return;
    }
    groupNameToDisplayName = GrouperUtil.nonNull(groupNameToDisplayName);
    
    Map<String, String> folderNameToDisplayName = new LinkedHashMap<String, String>();
    Map<String, String> folderNameToGroupNameAdded = new LinkedHashMap<String, String>();
    Map<String, String> folderNameToGroupDisplayNameAdded = new LinkedHashMap<String, String>();
    
    for (String groupName : GrouperUtil.nonNull(groupNamesToSync)) {
      
      String groupDisplayName = groupNameToDisplayName.get(groupName);
      groupDisplayName = GrouperUtil.defaultIfBlank(groupDisplayName, groupName);
      
      String folderName = GrouperUtil.parentStemNameFromName(groupName, true);
      
      // shouldnt happen
      if (folderName == null) {
        continue;
      }
      
      String folderDisplayName = GrouperUtil.parentStemNameFromName(groupDisplayName, true);
      
      if (folderNameToDisplayName.containsKey(folderName)) {
        
        if (!StringUtils.equals(folderNameToDisplayName.get(folderName), folderDisplayName)) {
          String errorMessage = "How can the same stem: '"+folderName
            +"' have more than one display name in the same loader run: '"+folderNameToDisplayName.get(folderName) 
            +"' and '"+folderDisplayName+"', for groupName: '"+groupName+"' and display name: '"+groupDisplayName
            +"', vs previous groupName: " + folderNameToGroupNameAdded.get(folderName) 
            + " and display name: '" + folderNameToGroupDisplayNameAdded.get(folderName) + "'";
          GrouperLoaderLogger.addLogEntry("overallLog", "stemDisplayNameProblem", errorMessage);

          LOG.error(hib3GrouploaderLogOverall.getJobName() + ": " + errorMessage ); 
          hib3GrouploaderLogOverall.appendJobMessage(errorMessage);
          if (statusOverall[0] == null || !statusOverall[0].isError()) {
            statusOverall[0] = GrouperLoaderStatus.WARNING;
          }
        }        
        continue;
      }
      
      if (StringUtils.isBlank(folderDisplayName)) {
        // The loader is only providing the group's display extension (no parent folder
        // in the display name), so leave the parent folder's display name alone.
        // The folder is still created if needed during membership sync via
        // assignCreateParentStemsIfNotExist(true).  This restores the v4 behavior where
        // GROUP_DISPLAY_NAME could be just the desired group display extension.
        if (LOG.isDebugEnabled()) {
          LOG.debug(hib3GrouploaderLogOverall.getJobName()
              + ": leaving parent folder '" + folderName + "' display name alone because group '"
              + groupName + "' display name '" + groupDisplayName + "' has no folder path");
        }
        continue;
      }
      
      folderNameToDisplayName.put(folderName, folderDisplayName);
      folderNameToGroupNameAdded.put(folderName, groupName);
      folderNameToGroupDisplayNameAdded.put(folderName, groupDisplayName);
      
    }

    if (folderNameToDisplayName.size() == 0) {
      return;
    }
    
    Set<Stem> stems = StemFinder.findByNames(folderNameToDisplayName.keySet(), false);
    
    Map<String, Stem> stemNamesToStemsThatAlreadyExistInGrouper =  new HashMap<String, Stem>();
    
    for (Stem stem: stems) {
      stemNamesToStemsThatAlreadyExistInGrouper.put(stem.getName(), stem);
    }
    
    
    Map<String, String> stemNamesToNewDisplayNamesThatMightNeedToChange = new HashMap<String, String>();
    Map<String, String> stemNamesToDisplayNamesThatNeedToBeCreated = new HashMap<String, String>();

    //this is a subset of stemNamesToNewDisplayNamesThatMightNeedToChange that we are sure of need display name updated
    Map<String, String> stemNamesToNewDisplayExtensionsThatMustChange = new HashMap<String, String>();
    
    for (String folderNameThatMayOrMayNotExistInGrouper: folderNameToDisplayName.keySet()) {
      
      if (stemNamesToStemsThatAlreadyExistInGrouper.containsKey(folderNameThatMayOrMayNotExistInGrouper)) {
        stemNamesToNewDisplayNamesThatMightNeedToChange.put(folderNameThatMayOrMayNotExistInGrouper, folderNameToDisplayName.get(folderNameThatMayOrMayNotExistInGrouper));
      } else {
        stemNamesToDisplayNamesThatNeedToBeCreated.put(folderNameThatMayOrMayNotExistInGrouper, folderNameToDisplayName.get(folderNameThatMayOrMayNotExistInGrouper));
      }
      
    }
    
    // update display names only when display sync loader config is there
    if (grouperLoaderDisplayNameSyncType != null) {
      
      // recalculate base folder name for LEVELS because it might change from stem to stem
      boolean recalculateBaseFolderName = grouperLoaderDisplayNameSyncType == GrouperLoaderDisplayNameSyncType.BASE_FOLDER_NAME ? false: true;
      String baseFolderSystemName = null;
      if (grouperLoaderDisplayNameSyncType == GrouperLoaderDisplayNameSyncType.BASE_FOLDER_NAME) {
        baseFolderSystemName = displayNameSyncBaseFolderName;
        
        // 'root' means sync all display names 
        if (StringUtils.equals(displayNameSyncBaseFolderName, "root")) {
          baseFolderSystemName = ""; // blank internally means sync everything
        }
      }
      
      
      for (String stemName: stemNamesToNewDisplayNamesThatMightNeedToChange.keySet()) {
        
        if (recalculateBaseFolderName) {
          String[] stemNamesIndividualNodes = stemName.split(":");
          int length = stemNamesIndividualNodes.length;
          if (length < displayNameSyncLevels) {
            baseFolderSystemName = ""; // sync all folders display names; blank internally means sync everything
          } else {          
            int elementsToConsider = length - (displayNameSyncLevels - 1); // minus 1 because group starts with 1 and here we are dealing with parent stems only
            String[] stemNamesForBaseFolderName = Arrays.copyOf(stemNamesIndividualNodes, elementsToConsider);
            baseFolderSystemName = String.join(":", stemNamesForBaseFolderName);
          }
        }
        
        // now we know what's the base folder system name after which we need to sync the display names
        if (stemName.startsWith(baseFolderSystemName)) {
          
          String folderDisplayNameFromGrouper = stemNamesToStemsThatAlreadyExistInGrouper.get(stemName).getDisplayName();
          String folderDisplayNameFromSource = stemNamesToNewDisplayNamesThatMightNeedToChange.get(stemName);
          
          
          Map<String, String> namesAndDisplayNamesFromGrouper = seperateNamesAndDisplayNames(stemName, folderDisplayNameFromGrouper);
          
          Map<String, String> namesAndDisplayNamesFromSource = seperateNamesAndDisplayNames(stemName, folderDisplayNameFromSource);
          
          for (String oneStemPath: namesAndDisplayNamesFromGrouper.keySet()) {
            if (oneStemPath.length() > baseFolderSystemName.length()) { // ignore all the stem names that are shorter than base path because we don't want to change their display names
              
              String oldDisplayNameFromGrouper = namesAndDisplayNamesFromGrouper.get(oneStemPath);
              String newDisplayNameFromSource = namesAndDisplayNamesFromSource.get(oneStemPath);
              
              String oldDisplayExtensionFromGrouper = GrouperUtil.extensionFromName(oldDisplayNameFromGrouper);
              String newDisplayExtensionFromSource = GrouperUtil.extensionFromName(newDisplayNameFromSource);
              
              if (!StringUtils.equals(oldDisplayExtensionFromGrouper, newDisplayExtensionFromSource)) {
                stemNamesToNewDisplayExtensionsThatMustChange.put(oneStemPath, newDisplayExtensionFromSource);
              }
              
            }
          }
          
        }
        
      }
      
    }
    
    for (String folderName : stemNamesToDisplayNamesThatNeedToBeCreated.keySet()) {
      String folderDisplayName = folderNameToDisplayName.get(folderName);
      new StemSave().assignName(folderName).assignDisplayName(folderDisplayName).assignCreateParentStemsIfNotExist(true).save();
    }
    
    for (String folderName: stemNamesToNewDisplayExtensionsThatMustChange.keySet()) {
      String folderDisplayExtension = stemNamesToNewDisplayExtensionsThatMustChange.get(folderName);
      new StemSave().assignName(folderName).assignDisplayExtension(folderDisplayExtension)
      .assignSaveMode(SaveMode.UPDATE).save();
    }
    
    
  }

  /**
   * @param grouperLoaderResultsetOverall
   * @param grouperSession
   * @param andGroups
   * @param groupTypes
   * @param hib3GrouploaderLogOverall
   * @param statusOverall
   * @param groupNameToDisplayName
   * @param groupNameToDescription
   * @param privsToAdd
   * @param groupStartedMillis
   * @param groupName
   * @param groupNameOverall
   */
  private static void syncGroupLogicForOneGroup(
      GrouperLoaderResultset grouperLoaderResultsetOverall,
      GrouperSession grouperSession, List<Group> andGroups, List<GroupType> groupTypes,
      Hib3GrouperLoaderLog hib3GrouploaderLogOverall,
      GrouperLoaderStatus[] statusOverall, Map<String, String> groupNameToDisplayName,
      Map<String, String> groupNameToDescription,
      Map<String, Map<Privilege, List<Subject>>> privsToAdd, long groupStartedMillis,
      String groupName, String groupNameOverall, GrouperFailsafeBean grouperFailsafeBean) {
    Hib3GrouperLoaderLog hib3GrouploaderLog = new Hib3GrouperLoaderLog();
    try {
      GrouperLoaderResultset grouperLoaderResultset = new GrouperLoaderResultset(
          grouperLoaderResultsetOverall, groupName);
      //make a new log object for this one subgroup
      
      hib3GrouploaderLog.setHost(GrouperUtil.hostname());
      hib3GrouploaderLog.setJobName("subjobFor_" + groupName);
      hib3GrouploaderLog.setStartedTime(new Timestamp(groupStartedMillis));
      hib3GrouploaderLog.setStatus(GrouperLoaderStatus.STARTED.name());
      hib3GrouploaderLog.setParentJobId(hib3GrouploaderLogOverall.getId());
      hib3GrouploaderLog.setParentJobName(hib3GrouploaderLogOverall.getJobName());
 
      hib3GrouploaderLog.setJobType(hib3GrouploaderLogOverall.getJobType());
      hib3GrouploaderLog.setJobScheduleType(hib3GrouploaderLogOverall.getJobScheduleType());
      hib3GrouploaderLog.setJobScheduleIntervalSeconds(hib3GrouploaderLogOverall.getJobScheduleIntervalSeconds());
      hib3GrouploaderLog.setJobSchedulePriority(hib3GrouploaderLogOverall.getJobSchedulePriority());
      hib3GrouploaderLog.setJobScheduleQuartzCron(hib3GrouploaderLogOverall.getJobScheduleQuartzCron());
 
      hib3GrouploaderLog.store();
      
      String description = null;
      String displayName = null;
      boolean loaderManagesDisplayNameForGroupList = groupNameToDisplayName != null;
      boolean loaderManagesDescriptionForGroupList = groupNameToDescription != null;
      
      if (!loaderManagesDisplayNameForGroupList || !loaderManagesDescriptionForGroupList) {
        // get the current value of whichever isn't being managed
        Group theGroup = GroupFinder.findByName(grouperSession, groupName, false);
        if (theGroup != null) {
          if (!loaderManagesDisplayNameForGroupList) {
            displayName = theGroup.getDisplayName();
          }
          
          if (!loaderManagesDescriptionForGroupList) {
            description = theGroup.getDescription();
          }
        }
      }
      
      if (loaderManagesDisplayNameForGroupList) {
        displayName = groupNameToDisplayName.get(groupName);
      }
      
      if (loaderManagesDescriptionForGroupList) {
        description = groupNameToDescription.get(groupName);
      }
      
      //based on type, run query from the db and sync members
      syncOneGroupMembership(groupName, groupNameOverall, displayName, 
          description, hib3GrouploaderLog, groupStartedMillis,
          grouperLoaderResultset, true, grouperSession, andGroups, groupTypes, privsToAdd.get(groupName), grouperFailsafeBean);
      
      long endTime = System.currentTimeMillis();
      hib3GrouploaderLog.setEndedTime(new Timestamp(endTime));
      hib3GrouploaderLog.setMillis((int)(endTime-groupStartedMillis));
      
    } catch (Exception e) {
      hib3GrouploaderLog.setStatus(GrouperLoaderStatus.ERROR.name());
      LOG.error("Error in job for group: " + groupName, e);
    }
    //start next one now (so we dont lose time)
    groupStartedMillis = System.currentTimeMillis();
    hib3GrouploaderLog.store();
    
    //reconcile overall status
    //just take the first non-success code, but error trumps all
    GrouperLoaderStatus groupStatus = GrouperLoaderStatus.valueOfIgnoreCase(hib3GrouploaderLog.getStatus(), true);
    //default to error
    groupStatus = GrouperUtil.defaultIfNull(groupStatus, GrouperLoaderStatus.ERROR);
    
    synchronized (hib3GrouploaderLogOverall) {
      if (GrouperLoaderStatus.ERROR.equals(groupStatus) 
          || statusOverall[0] == GrouperLoaderStatus.SUCCESS) {
        statusOverall[0] = groupStatus;
      }
      
      //count all the stats
      hib3GrouploaderLogOverall.addDeleteCount(hib3GrouploaderLog.getDeleteCount());
      hib3GrouploaderLogOverall.addInsertCount(hib3GrouploaderLog.getInsertCount());
      hib3GrouploaderLogOverall.addUpdateCount(hib3GrouploaderLog.getUpdateCount());
      hib3GrouploaderLogOverall.addTotalCount(hib3GrouploaderLog.getTotalCount());
      hib3GrouploaderLogOverall.addUnresolvableSubjectCount(hib3GrouploaderLog.getUnresolvableSubjectCount());
      //store after each group to get progress
      hib3GrouploaderLogOverall.store();
      
    }
    
  }
  
  /**
   * determine whether groups that were previously managed by this loader but are no longer in the
   * loader source should be deleted.  checks the per-loader attribute
   * (grouperLoaderDeletePreviouslyManagedGroups for SQL loaders,
   * grouperLoaderLdapDeletePreviouslyManagedGroups for LDAP loaders); if that attribute is not set
   * on the loader group, falls back to the global config property loader.deleteGroupsNoLongerInSource.
   * This is mutually exclusive with the deprecated grouperLoaderGroupsLike setting (the caller only
   * uses this when the groups like string is blank).
   * @param loaderGroup the loader group (may be null)
   * @param grouperLoaderType the loader type of loaderGroup, so only the attribute applicable to that
   * type is checked (LDAP_GROUP_LIST / LDAP_GROUPS_FROM_ATTRIBUTES check grouperLoaderLdapDeletePreviouslyManagedGroups,
   * everything else checks the SQL-loader grouperLoaderDeletePreviouslyManagedGroups attribute)
   * @return true if groups no longer in the source should be deleted
   */
  public static boolean shouldDeletePreviouslyManagedGroups(Group loaderGroup, GrouperLoaderType grouperLoaderType) {
    String attributeValue = null;
    if (loaderGroup != null) {
      boolean isLdapLoader = grouperLoaderType == GrouperLoaderType.LDAP_GROUP_LIST
          || grouperLoaderType == GrouperLoaderType.LDAP_GROUPS_FROM_ATTRIBUTES;
      if (isLdapLoader) {
        // ldap loader attribute
        AttributeDefName grouperLoaderLdapTypeAttributeDefName = AttributeDefNameFinder.findByName(LoaderLdapUtils.grouperLoaderLdapName(), false);
        if (grouperLoaderLdapTypeAttributeDefName != null) {
          AttributeAssign attributeAssign = loaderGroup.getAttributeDelegate().retrieveAssignment(
              null, grouperLoaderLdapTypeAttributeDefName, false, false);
          if (attributeAssign != null) {
            attributeValue = attributeValueOrDefaultOrNull(attributeAssign, LoaderLdapUtils.grouperLoaderLdapDeletePreviouslyManagedGroupsName());
          }
        }
      } else {
        // sql loader attribute
        attributeValue = attributeValueOrDefaultOrNull(loaderGroup, GrouperLoader.GROUPER_LOADER_DELETE_PREVIOUSLY_MANAGED_GROUPS);
      }
    }
    if (!StringUtils.isBlank(attributeValue)) {
      return GrouperUtil.booleanValue(attributeValue, false);
    }
    return GrouperLoaderConfig.retrieveConfig().propertyValueBoolean("loader.deleteGroupsNoLongerInSource", false);
  }
  
  /**
   * get groups that are not managed by loader anymore.
   * @param groupNamesInLoader - group names that came back from loader query
   * @param groupIdConfigured
   * @param requireLoaded if true, only consider groups whose grouperLoaderMetadataLoaded=true.  if false,
   * consider every group carrying this loader's metadata group id regardless of the loaded flag.  the
   * (deprecated) groups like string path passes false so it still empties this loader's own groups even
   * when a prior run already marked them grouperLoaderMetadataLoaded=false.
   * @return the groups
   */
  private static Set<Group> getGroupsNoLongerMangedByLoader(Set<String> groupNamesInLoader, String groupIdConfigured, boolean requireLoaded) {
    
    Set<Group> groupsNoLongerManagedByLoader = new HashSet<Group>();
    AttributeDefName loaderMetadataAttributeDefName = AttributeDefNameFinder.findByName(
        GrouperCheckConfig.loaderMetadataStemName()+":"+GrouperLoader.ATTRIBUTE_GROUPER_LOADER_METADATA_GROUP_ID, true);
    //get all groups with settings
    GroupFinder groupFinder = new GroupFinder().assignPrivileges(null)
        .assignIdOfAttributeDefName(loaderMetadataAttributeDefName.getId())
        .assignAttributeValuesOnAssignment(GrouperUtil.toSetObjectType(groupIdConfigured))
        .assignAttributeCheckReadOnAttributeDef(false);
    if (requireLoaded) {
      AttributeDefName loaderMetadataLoadedAttributeDefName = AttributeDefNameFinder.findByName(
          GrouperCheckConfig.loaderMetadataStemName()+":"+GrouperLoader.ATTRIBUTE_GROUPER_LOADER_METADATA_LOADED, true);
      groupFinder = groupFinder.assignIdOfAttributeDefName2(loaderMetadataLoadedAttributeDefName.getId())
          .assignAttributeValuesOnAssignment2(GrouperUtil.toSetObjectType("true"));
    }
    Set<Group> groupsWithLoaderMetadata = groupFinder.findGroups();
    
    for (Group groupWithMetadata: groupsWithLoaderMetadata) {
      if (!groupNamesInLoader.contains(groupWithMetadata.getName())) {
        groupsNoLongerManagedByLoader.add(groupWithMetadata);
      }
    }
    
    return groupsNoLongerManagedByLoader;
  }
  
  /**
   * update ATTRIBUTE_GROUPER_LOADER_METADATA_LAODED to false for groups which are no longer in grouper loader.
   * @param groupsNoLongerManagedByLoader
   */
  private static void updateLoaderMetadataForGroupsNoLongerInLoader(Set<Group> groupsNoLongerManagedByLoader) {
    
      AttributeDefName attributeDefName = AttributeDefNameFinder.findByName(
          GrouperCheckConfig.loaderMetadataStemName()+":"+GrouperLoader.LOADER_METADATA_VALUE_DEF, true);
   
      AttributeDefName grouperLoaderMetadataLoaded = AttributeDefNameFinder.findByName(
          GrouperCheckConfig.loaderMetadataStemName()
          +":"+GrouperLoader.ATTRIBUTE_GROUPER_LOADER_METADATA_LOADED, true);
    
    for (Group groupWithMetadata: groupsNoLongerManagedByLoader) {
      try {
        AttributeAssign attributeAssign = groupWithMetadata.getAttributeDelegate().retrieveAssignment(null, attributeDefName, false, false);
        attributeAssign.getAttributeValueDelegate().assignValue(grouperLoaderMetadataLoaded.getName(), "false");
      } catch (Exception e) {
        LOG.warn("Non-fatal error removing metadata on group: " + groupWithMetadata.getName(), e);
      }
    }
  }
    
  /**
   * find all groups with loaderMetadata where grouperLoaderMetadataLoaded is true,
   * check if the referenced loader group (grouperLoaderMetadataGroupId) still has loader configured,
   * and if not, remove the loaderMetadata attribute from the managed group.
   * @param jobMessage optional, append status messages
   * @param hib3GrouploaderLog optional, update delete count
   */
  public static void cleanupStaleLoaderMetadataAttributes(StringBuilder jobMessage, Hib3GrouperLoaderLog hib3GrouploaderLog) {
    
    try {
      
      AttributeDefName loaderMetadataLoadedAttributeDefName = AttributeDefNameFinder.findByName(
          GrouperCheckConfig.loaderMetadataStemName() + ":" + GrouperLoader.ATTRIBUTE_GROUPER_LOADER_METADATA_LOADED, false);
      
      if (loaderMetadataLoadedAttributeDefName == null) {
        return;
      }
      
      AttributeDefName loaderMetadataGroupIdAttributeDefName = AttributeDefNameFinder.findByName(
          GrouperCheckConfig.loaderMetadataStemName() + ":" + GrouperLoader.ATTRIBUTE_GROUPER_LOADER_METADATA_GROUP_ID, false);
      
      if (loaderMetadataGroupIdAttributeDefName == null) {
        return;
      }
      
      AttributeDefName loaderMetadataMarkerAttributeDefName = AttributeDefNameFinder.findByName(
          GrouperCheckConfig.loaderMetadataStemName() + ":" + GrouperLoader.LOADER_METADATA_VALUE_DEF, false);
      
      if (loaderMetadataMarkerAttributeDefName == null) {
        return;
      }
      
      AttributeDefName loaderMetadataLastFullMillisAttributeDefName = AttributeDefNameFinder.findByName(
          GrouperCheckConfig.loaderMetadataStemName() + ":" + GrouperLoader.ATTRIBUTE_GROUPER_LOADER_METADATA_LAST_FULL_MILLIS, false);
      
      // 6 months in millis
      long sixMonthsAgoMillis = System.currentTimeMillis() - (1000L * 60 * 60 * 24 * 180);
      
      // find all groups where grouperLoaderMetadataLoaded = "true"
      Set<Group> groupsWithLoaderMetadata = new GroupFinder().assignPrivileges(null)
          .assignIdOfAttributeDefName(loaderMetadataLoadedAttributeDefName.getId())
          .assignAttributeValuesOnAssignment(GrouperUtil.toSetObjectType("true"))
          .assignAttributeCheckReadOnAttributeDef(false)
          .findGroups();
      
      // cache loader group id -> whether it still has loader configured
      Map<String, Boolean> loaderGroupIdToHasLoader = new HashMap<String, Boolean>();
      int deleteCount = 0;
      
      for (Group groupWithMetadata : groupsWithLoaderMetadata) {
        
        try {
          
          AttributeAssign attributeAssign = groupWithMetadata.getAttributeDelegate()
              .retrieveAssignment(null, loaderMetadataMarkerAttributeDefName, false, false);
          
          if (attributeAssign == null) {
            continue;
          }
          
          String loaderGroupId = attributeAssign.getAttributeValueDelegate()
              .retrieveValueString(loaderMetadataGroupIdAttributeDefName.getName());
          
          if (StringUtils.isBlank(loaderGroupId)) {
            continue;
          }
          
          boolean shouldRemove = false;
          String removeReason = null;
          
          if (!loaderGroupIdToHasLoader.containsKey(loaderGroupId)) {
            loaderGroupIdToHasLoader.put(loaderGroupId, isLoaderConfiguredOnGroup(loaderGroupId));
          }
          
          boolean loaderStillConfigured = loaderGroupIdToHasLoader.get(loaderGroupId);
          
          if (!loaderStillConfigured) {
            shouldRemove = true;
            removeReason = "loader group no longer has loader configured";
          }
          
          // also check if last full load was more than 6 months ago
          if (!shouldRemove && loaderMetadataLastFullMillisAttributeDefName != null) {
            String lastFullMillisString = attributeAssign.getAttributeValueDelegate()
                .retrieveValueString(loaderMetadataLastFullMillisAttributeDefName.getName());
            if (!StringUtils.isBlank(lastFullMillisString)) {
              try {
                long lastFullMillis = Long.parseLong(lastFullMillisString);
                if (lastFullMillis < sixMonthsAgoMillis) {
                  shouldRemove = true;
                  removeReason = "last full load was more than 6 months ago (" + lastFullMillisString + ")";
                }
              } catch (NumberFormatException nfe) {
                LOG.warn("Invalid grouperLoaderMetadataLastFullMillisSince1970 value on group: " 
                    + groupWithMetadata.getName() + ", value: " + lastFullMillisString);
              }
            }
          }
          
          if (shouldRemove) {
            groupWithMetadata.getAttributeDelegate().removeAttribute(loaderMetadataMarkerAttributeDefName);
            deleteCount++;
            if (LOG.isDebugEnabled()) {
              LOG.debug("Removed stale loaderMetadata from group: " + groupWithMetadata.getName() 
                  + " (referenced loader group id: " + loaderGroupId + ", reason: " + removeReason + ")");
            }
          }
          
        } catch (Exception e) {
          LOG.warn("Non-fatal error cleaning up stale loaderMetadata on group: " + groupWithMetadata.getName(), e);
        }
      }
      
      // second pass: remove loaderMetadata where grouperLoaderMetadataLoaded is "false"
      Set<Group> groupsWithLoadedFalse = new GroupFinder().assignPrivileges(null)
          .assignIdOfAttributeDefName(loaderMetadataLoadedAttributeDefName.getId())
          .assignAttributeValuesOnAssignment(GrouperUtil.toSetObjectType("false"))
          .assignAttributeCheckReadOnAttributeDef(false)
          .findGroups();
      
      for (Group groupWithLoadedFalse : GrouperUtil.nonNull(groupsWithLoadedFalse)) {
        try {
          groupWithLoadedFalse.getAttributeDelegate().removeAttribute(loaderMetadataMarkerAttributeDefName);
          deleteCount++;
          if (LOG.isDebugEnabled()) {
            LOG.debug("Removed loaderMetadata from group with loaded=false: " + groupWithLoadedFalse.getName());
          }
        } catch (Exception e) {
          LOG.warn("Non-fatal error removing loaderMetadata from group with loaded=false: " + groupWithLoadedFalse.getName(), e);
        }
      }
      
      if (hib3GrouploaderLog != null) {
        hib3GrouploaderLog.addDeleteCount(deleteCount);
      }
      if (jobMessage != null) {
        jobMessage.append("Removed " + deleteCount + " stale loaderMetadata attributes.\n");
      }
      
    } catch (Exception e) {
      LOG.warn("Non-fatal error during stale loaderMetadata cleanup", e);
    }
  }
  
  /**
   * remove loaderMetadata attribute from the given loader group and from all groups
   * previously managed by this loader (where grouperLoaderMetadataGroupId matches the loader group id).
   * @param loaderGroup the loader group whose config is being removed
   */
  public static void removeLoaderMetadataFromGroupAndManagedGroups(Group loaderGroup) {
    
    AttributeDefName loaderMetadataDefName = GrouperDAOFactory.getFactory().getAttributeDefName()
        .findByNameSecure(GrouperCheckConfig.loaderMetadataStemName() + ":" + GrouperLoader.LOADER_METADATA_VALUE_DEF, false);
    
    if (loaderMetadataDefName == null) {
      return;
    }
    
    // remove from the loader group itself
    if (loaderGroup.getAttributeDelegate().hasAttribute(loaderMetadataDefName)) {
      loaderGroup.getAttributeDelegate().removeAttribute(loaderMetadataDefName);
    }
    
    // remove from all previously managed groups where grouperLoaderMetadataGroupId matches this loader group
    AttributeDefName loaderMetadataGroupIdDefName = AttributeDefNameFinder.findByName(
        GrouperCheckConfig.loaderMetadataStemName() + ":" + GrouperLoader.ATTRIBUTE_GROUPER_LOADER_METADATA_GROUP_ID, false);
    
    if (loaderMetadataGroupIdDefName == null) {
      return;
    }
    
    Set<Group> managedGroups = new GroupFinder().assignPrivileges(null)
        .assignIdOfAttributeDefName(loaderMetadataGroupIdDefName.getId())
        .assignAttributeValuesOnAssignment(GrouperUtil.toSetObjectType(loaderGroup.getId()))
        .assignAttributeCheckReadOnAttributeDef(false)
        .findGroups();
    
    for (Group managedGroup : GrouperUtil.nonNull(managedGroups)) {
      try {
        managedGroup.getAttributeDelegate().removeAttribute(loaderMetadataDefName);
        if (LOG.isDebugEnabled()) {
          LOG.debug("Removed loaderMetadata from managed group: " + managedGroup.getName()
              + " (loader group: " + loaderGroup.getName() + ")");
        }
      } catch (Exception e) {
        LOG.warn("Non-fatal error removing loaderMetadata from managed group: " + managedGroup.getName(), e);
      }
    }
  }
  
  /**
   * check if a group (by uuid) still has loader configured (SQL or LDAP)
   * @param groupId
   * @return true if loader is configured on the group, false otherwise (including if the group does not exist)
   */
  static boolean isLoaderConfiguredOnGroup(String groupId) {
    
    Group loaderGroup = GroupFinder.findByUuid(GrouperSession.staticGrouperSession(), groupId, false);
    
    if (loaderGroup == null) {
      return false;
    }
    
    // check SQL loader
    AttributeDefName grouperLoader = GrouperDAOFactory.getFactory().getAttributeDefName()
        .findByNameSecure(GrouperConfig.retrieveConfig().propertyValueString("grouper.rootStemForBuiltinObjects", "etc") 
            + ":legacy:attribute:legacyGroupType_grouperLoader", false);
    if (grouperLoader != null && loaderGroup.getAttributeDelegate().hasAttribute(grouperLoader)) {
      return true;
    }
    
    // check LDAP loader
    AttributeDefName grouperLoaderLdapName = GrouperDAOFactory.getFactory().getAttributeDefName()
        .findByNameSecure(LoaderLdapUtils.grouperLoaderLdapName(), false);
    if (grouperLoaderLdapName != null && loaderGroup.getAttributeDelegate().hasAttribute(grouperLoaderLdapName)) {
      return true;
    }
    
    return false;
  }

  /**
   * if this job name is for this type
   * @param jobName
   * @return true if this name is for this type
   */
  public boolean nameForThisType(String jobName) {
    return jobName.startsWith(this.name());
  }

  /**
   * return the type for this job name, or null if not found
   * @param jobName
   * @return the type or null
   */
  public static GrouperLoaderType typeForThisNameOrNull(String jobName) {
    for (GrouperLoaderType grouperLoaderType : GrouperLoaderType.values()) {
      if (grouperLoaderType.nameForThisType(jobName)) {
        return grouperLoaderType;
      }
    }
    return null;
  }

  /**
   * return the type for this job name
   * @param jobName
   * @return the type
   */
  public static GrouperLoaderType typeForThisName(String jobName) {
    GrouperLoaderType result = typeForThisNameOrNull(jobName);
    if (result != null) {
      return result;
    }
    throw new RuntimeException("Cant find job type for this name: " + jobName);
  }
  
  /**
   * rules daemon
   */
  public static final String GROUPER_RULES = "OTHER_JOB_rules";

  /**
   * change log temp to change log
   */
  public static final String GROUPER_CHANGE_LOG_TEMP_TO_CHANGE_LOG = "CHANGE_LOG_changeLogTempToChangeLog";

  /**
   * change log consumer prefix
   */
  public static final String GROUPER_CHANGE_LOG_CONSUMER_PREFIX = "CHANGE_LOG_consumer_";

  /**
   * change log consumer prefix
   */
  public static final String GROUPER_MESSAGING_LISTENER_PREFIX = "MESSAGE_LISTENER_";

  /**
   * other jobs prefix
   */
  public static final String GROUPER_OTHER_JOB_PREFIX = "OTHER_JOB_";
  
  /**
   * esb http listener name
   */
  public static final String GROUPER_ESB_HTTP_LISTENER = "CHANGE_LOG_esb_http_listener";
  
  /**
   * esb xmpp listener name
   */
  public static final String GROUPER_ESB_XMMP_LISTENER = "CHANGE_LOG_esb_xmpp_listener";
  /**
  
  /**
   * see if an attribute if required or not
   * @param attributeName
   * @return true if required, false if not
   */
  public abstract boolean attributeRequired(String attributeName);

  /**
   * <pre>
   * sync up a group membership based on query and db.  Note, the first thing you should
   * do is set the context type:
   * 
   *             GrouperContext.createNewDefaultContext(GrouperEngineBuiltin.LOADER, false, true);
   * </pre>       
   * @param loaderJobBean is the bean data
   */
  public abstract void runJob(LoaderJobBean loaderJobBean);
  
  /**
   * see if an attribute if optional or not (if not, then it is either required or forbidden)
   * @param attributeName
   * @return true if optional, false if not
   */
  public abstract boolean attributeOptional(String attributeName);
  
  /**
   * take in a subject list, comma separated
   * @param subjectCache
   * @param subjectIdOrIdentifierList
   * @return the list of subjects (never null)
   */
  public static List<Subject> lookupSubject(Map<String, Subject> subjectCache, String subjectIdOrIdentifierList) {
    List<Subject> subjectList = new ArrayList<Subject>();
    if (!StringUtils.isBlank(subjectIdOrIdentifierList)) {
      String[] subjectIdsArray = GrouperUtil.splitTrim(subjectIdOrIdentifierList, ",");
      for (String subjectIdOrIdentifier : subjectIdsArray) {
        Subject subject = subjectCache.get(subjectIdOrIdentifier);
        if (subject == null) {
          
          //we need to find this or make it
          try {
            subject = SubjectFinder.findByIdOrIdentifier(subjectIdOrIdentifier, false);
          } catch (Exception e) {
            //ignore I guess
            LOG.error("error looking for subject: " + subjectIdOrIdentifier, e);
          }
          if (subject == null && StringUtils.contains(subjectIdOrIdentifier, ':')) {
            //if there is a colon, that is a group, it doesnt exist, so create it
            //note, not sure why insert_or_update and not just insert, but we were getting errors that the group existed, not sure why
            GrouperSession grouperSession = GrouperSession.staticGrouperSession();

            GrouperLoaderLogger.initializeThreadLocalMap("groupManagement");
  
            try {
  
              GrouperLoaderLogger.addLogEntry("groupManagement", "groupName", subjectIdOrIdentifier);
              GrouperLoaderLogger.addLogEntry("groupManagement", "operation", "groupCreate");
              GrouperLoaderLogger.addLogEntry("groupManagement", "reason", "memberOfGroup");
              Group group = new GroupSave(grouperSession).assignName(subjectIdOrIdentifier)
                .assignCreateParentStemsIfNotExist(true)  
                .assignGroupNameToEdit(subjectIdOrIdentifier)
                .assignSaveMode(SaveMode.INSERT_OR_UPDATE).save();
              subject = group.toSubject();
              GrouperLoaderLogger.addLogEntry("groupManagement", "success", true);
            } catch (RuntimeException re) {
              GrouperLoaderLogger.addLogEntry("groupManagement", "success", false);
              GrouperLoaderLogger.addLogEntry("groupManagement", "exception", ExceptionUtils.getStackTrace(re));
              throw re;
            } finally {
              GrouperLoaderLogger.doTheLogging("groupManagement");
            }
          }
        }
        if (subject != null) {
          subjectCache.put(subjectIdOrIdentifier, subject);
          if (!SubjectHelper.inList(subjectList, subject)) {
            subjectList.add(subject);
          }
        }
      }
    }
    return subjectList;
    
  }
  
  /**
   * logger 
   */
  private static final Log LOG = GrouperUtil.getLog(GrouperLoaderType.class);

  /**
   * make sure if an attribute is required that it exists (non blank).  throw exception if problem
   * @param group is the group to get the attribute from
   * @param attributeName
   * @return the attribute value
   */
  Integer attributeValueValidateRequiredInteger(Group group, String attributeName) {
    String attributeValueString = StringUtils.trim(attributeValueValidateRequired(group, attributeName));
    return GrouperUtil.intObjectValue(attributeValueString, true);
  }

  /**
   * make sure if an attribute is required that it exists (non blank).  throw exception if problem
   * @param attributeDef is the attributeDef to get the attribute from
   * @param attributeName
   * @return the attribute value
   */
  Integer attributeValueValidateRequiredAttrDefInteger(AttributeDef attributeDef, String attributeName) {
    String attributeValueString = StringUtils.trim(attributeValueValidateRequiredAttrDef(attributeDef, attributeName));
    return GrouperUtil.intObjectValue(attributeValueString, true);
  }

  /**
   * get an attribute value, or null, or a default if exists
   * @param group
   * @param attributeName
   * @return the attribute value
   */
  public static String attributeValueOrDefaultOrNull(Group group, String attributeName) {
    
    String attributeValue = group.getAttributeValue(attributeName, false, false);
    
    //if value, go with that
    if (!StringUtils.isBlank(attributeValue)) {
      return attributeValue;
    }
    
    if (StringUtils.equals(GrouperLoader.GROUPER_LOADER_TYPE, attributeName)) {
      String query = group.getAttributeValue(GrouperLoader.GROUPER_LOADER_QUERY, false, false);
      query = GrouperLoaderJob.substituteExpression(query);
      if (!StringUtils.isBlank(query)) {
        query = query.toLowerCase();
        String preFrom = GrouperUtil.prefixOrSuffix(query, "from", true);
        if (preFrom.contains("group_name")) {
          return GrouperLoaderType.SQL_GROUP_LIST.name();
        }
        return GrouperLoaderType.SQL_SIMPLE.name();
      }
    }
    
    if (StringUtils.equals(GrouperLoader.GROUPER_LOADER_DB_NAME, attributeName)) {
      String grouperLoaderTypeString = attributeValueOrDefaultOrNull(group, GrouperLoader.GROUPER_LOADER_TYPE);
      GrouperLoaderType grouperLoaderType = GrouperLoaderType.valueOfIgnoreCase(grouperLoaderTypeString, false);
      
      if (grouperLoaderType != null && 
          (grouperLoaderType.equals(GrouperLoaderType.SQL_GROUP_LIST) 
              || grouperLoaderType.equals(GrouperLoaderType.SQL_SIMPLE))) {
        //assume default database
        return "grouper";
      }
    }

    if (StringUtils.equals(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, attributeName)) {
      String cron = group.getAttributeValue(GrouperLoader.GROUPER_LOADER_QUARTZ_CRON, false, false);
      boolean hasCron = StringUtils.isNotBlank(cron); 
      String intervalSeconds = group.getAttributeValue(GrouperLoader.GROUPER_LOADER_INTERVAL_SECONDS, false, false);
      boolean hasIntervalSeconds = StringUtils.isNotBlank(intervalSeconds);
      
      if (!hasCron && !hasIntervalSeconds) {
        return GrouperLoaderScheduleType.START_TO_START_INTERVAL.name();
      }
      
    }
    
    if (StringUtils.equals(GrouperLoader.GROUPER_LOADER_INTERVAL_SECONDS, attributeName)) {
      String scheduleTypeString = attributeValueOrDefaultOrNull(group, GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE);
      GrouperLoaderScheduleType grouperLoaderScheduleType = GrouperLoaderScheduleType.valueOfIgnoreCase(scheduleTypeString, false);
      if (grouperLoaderScheduleType != null && grouperLoaderScheduleType.equals(GrouperLoaderScheduleType.START_TO_START_INTERVAL)) {

        //default to 1 day
        return Integer.toString(60 * 60 * 24);
      }
    }

    return attributeValue;
  }
  
  /**
   * make sure if an attribute is required that it exists (non blank).  throw exception if problem
   * @param group is the group to get the attribute from
   * @param attributeName
   * @return the attribute value
   */
  String attributeValueValidateRequired(Group group, String attributeName) {
    
    String attributeValue = group.getAttributeValue(attributeName, false, false);
    
    boolean hasValue = StringUtils.isNotBlank(attributeValue);
    boolean isRequired = this.attributeRequired(attributeName);
    boolean isOptional = this.attributeOptional(attributeName);
    
    //must have value if required
    if (!hasValue && isRequired) {
      throw new RuntimeException("Attribute '" + attributeName + "' is required, but is not set for loader type: " 
          + this.name() + ", groupName: " + group.getName());
    }
    
    // must not have value if not required or optional
    if (hasValue && !isRequired && !isOptional) {
      LOG.error("Attribute '" + attributeName + "' is not required or optional, " +
          "but is set to '" + attributeValue + "' for loader type: " 
          + this.name() + ", groupName: " + group.getName());
    }
    return attributeValue;
  }
  
  /**
   * make sure if an attribute is required that it exists (non blank).  throw exception if problem
   * @param attributeDef is the group to get the attribute from
   * @param attributeName
   * @return the attribute value
   */
  String attributeValueValidateRequiredAttrDef(AttributeDef attributeDef, String attributeName) {
    
    String attributeValue = attributeDef.getAttributeValueDelegate().retrieveValueString(GrouperCheckConfig.attributeLoaderStemName() + ":" + attributeName);
    
    boolean hasValue = StringUtils.isNotBlank(attributeValue);
    boolean isRequired = this.attributeRequired(attributeName);
    boolean isOptional = this.attributeOptional(attributeName);
    
    //must have value if required
    if (!hasValue && isRequired) {
      throw new RuntimeException("Attribute '" + attributeName + "' is required, but is not set for loader type: " 
          + this.name() + ", attributeDefName: " + attributeDef.getName());
    }
    
    // must not have value if not required or optional
    if (hasValue && !isRequired && !isOptional) {
      LOG.error("Attribute '" + attributeName + "' is not required or optional, " +
          "but is set to '" + attributeValue + "' for loader type: " 
          + this.name() + ", attributeDefName: " + attributeDef.getName());
    }
    return attributeValue;
  }
  
  /**
   * 
   * @param dayList
   * @return true if today is in day list, false if not
   */
  public boolean dayListContainsToday(String dayList) {
    if (StringUtils.isBlank(dayList)) {
      return false;
    }
    String weekday = new SimpleDateFormat("EEEE").format(new Date()).toLowerCase();

    dayList = dayList.toLowerCase();
    String[] days = GrouperUtil.splitTrim(dayList, ",");
    for (String day : days) {
      if (StringUtils.equals(weekday, day) || weekday.startsWith(day)) {
        return true;
      }
    }
    LOG.debug("Day: " + weekday + " is not in daylist: " + dayList);
    return false;
  }
  
  /**
   * make sure if an attribute is required that it exists (non blank).  throw exception if problem
   * @param attributeAssign attribute assignment to get the attribute from (attribute assigned to assignment)
   * @param underlyingObjectName for errors, to clarify
   * @param attributeName attribute def name
   * @return the attribute value
   */
  String attributeValueValidateRequiredAttributeAssign(AttributeAssign attributeAssign, String underlyingObjectName, String attributeName) {
    
    String attributeValue = attributeAssign.getAttributeValueDelegate().retrieveValueString(attributeName);
    
    boolean hasValue = StringUtils.isNotBlank(attributeValue);
    boolean isRequired = this.attributeRequired(attributeName);
    boolean isOptional = this.attributeOptional(attributeName);
    
    //must have value if required
    if (!hasValue && isRequired) {
      throw new RuntimeException("Attribute '" + attributeName + "' is required, but is not set for loader type: " 
          + this.name() + ", object name: " + underlyingObjectName);
    }
    
    // must not have value if not required or optional
    if (hasValue && !isRequired && !isOptional) {
      LOG.error("Attribute '" + attributeName + "' is not required or optional, " +
          "but is set to '" + attributeValue + "' for loader type: " 
          + this.name() + ", object name: " + underlyingObjectName);
    }
    return attributeValue;
  }

  /**
   * make sure if an attribute is required that it exists (non blank).  throw exception if problem
   * @param attributeAssign attribute assignment to get the attribute from (attribute assigned to assignment)
   * @param underlyingObjectName for errors, to clarify
   * @param attributeName attribute def name
   * @return the attribute value
   */
  Integer attributeValueValidateRequiredAttributeAssignInteger(AttributeAssign attributeAssign, String underlyingObjectName, String attributeName) {
    String attributeValueString = StringUtils.trim(attributeValueValidateRequiredAttributeAssign(attributeAssign, underlyingObjectName, attributeName));
    return GrouperUtil.intObjectValue(attributeValueString, true);
  }
  
  /**
   * @param group
   * @param jobNames
   * @param logErrorsToDb
   * @return true if made changes
   */
  public static boolean validateAndScheduleSqlLoad(Group group, Set<String> jobNames, boolean logErrorsToDb) {
    String jobName = null;
    String groupUuid = null;
    String grouperLoaderScheduleType = null;
    String grouperLoaderAndGroups = null;
    String grouperLoaderQuartzCron = null;
    Integer grouperLoaderIntervalSeconds = null;
    Integer grouperLoaderPriority = null;
    String grouperLoaderType = null;
    try {
      
      groupUuid = group.getUuid();
      //lets get all attribute values
      grouperLoaderType = group.getAttributeValue(GrouperLoader.GROUPER_LOADER_TYPE, false, false);

      GrouperLoaderType grouperLoaderTypeEnum = GrouperLoaderType.valueOfIgnoreCase(grouperLoaderType, true);

      jobName = grouperLoaderTypeEnum.name() + "__" + group.getName() + "__" + group.getUuid();
      
      if (jobNames != null) {
        jobNames.add(jobName);
      }
      
      grouperLoaderTypeEnum.attributeValueValidateRequired(group, GrouperLoader.GROUPER_LOADER_DB_NAME);
      grouperLoaderAndGroups = grouperLoaderTypeEnum.attributeValueValidateRequired(group, GrouperLoader.GROUPER_LOADER_AND_GROUPS);
      grouperLoaderTypeEnum.attributeValueValidateRequired(group, GrouperLoader.GROUPER_LOADER_QUERY);
      grouperLoaderScheduleType = grouperLoaderTypeEnum.attributeValueValidateRequired(group, GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE);
      grouperLoaderQuartzCron = grouperLoaderTypeEnum.attributeValueValidateRequired(group, GrouperLoader.GROUPER_LOADER_QUARTZ_CRON);
      grouperLoaderIntervalSeconds = grouperLoaderTypeEnum.attributeValueValidateRequiredInteger(group, GrouperLoader.GROUPER_LOADER_INTERVAL_SECONDS);
      grouperLoaderPriority = grouperLoaderTypeEnum.attributeValueValidateRequiredInteger(group, GrouperLoader.GROUPER_LOADER_PRIORITY);
      
      return scheduleJob(jobName, false, grouperLoaderScheduleType, grouperLoaderQuartzCron,
          grouperLoaderIntervalSeconds, grouperLoaderPriority);
      
    } catch (Exception e) {
      if (logErrorsToDb) {
        String errorMessage = null;
        
        //dont fail on all if any fail
        try {
          errorMessage = "Could not schedule group: '" + group.getName() + "', '" + group.getUuid() + "'";
          LOG.error(errorMessage, e);
          errorMessage += "\n" + ExceptionUtils.getStackTrace(e);
        } catch (Exception e2) {
          errorMessage = "Could not schedule group.";
          //dont let error message mess us up
          LOG.error(errorMessage, e);
          LOG.error(e2);
          errorMessage += "\n" + ExceptionUtils.getStackTrace(e) + "\n" + ExceptionUtils.getStackTrace(e2);
        }
        try {
          //lets enter a log entry so it shows up as error in the db
          Hib3GrouperLoaderLog hib3GrouploaderLog = new Hib3GrouperLoaderLog();
          hib3GrouploaderLog.setGroupUuid(groupUuid);
          hib3GrouploaderLog.setHost(GrouperUtil.hostname());
          hib3GrouploaderLog.setJobMessage(errorMessage);
          hib3GrouploaderLog.setJobName(jobName);
          hib3GrouploaderLog.setAndGroupNames(grouperLoaderAndGroups);
          hib3GrouploaderLog.setJobScheduleIntervalSeconds(grouperLoaderIntervalSeconds);
          hib3GrouploaderLog.setJobSchedulePriority(grouperLoaderPriority);
          hib3GrouploaderLog.setJobScheduleQuartzCron(grouperLoaderQuartzCron);
          hib3GrouploaderLog.setJobScheduleType(grouperLoaderScheduleType);
          hib3GrouploaderLog.setJobType(grouperLoaderType);
          hib3GrouploaderLog.setStatus(GrouperLoaderStatus.CONFIG_ERROR.name());
          hib3GrouploaderLog.store();
          
        } catch (Exception e2) {
          LOG.error("Problem logging to loader db log", e2);
        }
        return false;
      } else {
        throw new RuntimeException(e);
      }
    }
  }

  /**
   * for all jobs in this loader type, schedule them with quartz
   * @return number of changes made
   */
  public static int scheduleLoads() {

    final Set<String> jobNames = new HashSet<String>();

    final int[] changesMade = new int[1];
    
    GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {
      
      @Override
      public Object callback(GrouperSession grouperSession) throws GrouperSessionException {

        Set<Group> groups = retrieveGroups(grouperSession);
        
        for (Group group : groups) {
          if (validateAndScheduleSqlLoad(group, jobNames, true)) {
            changesMade[0]++;
          }
        }

        return null;
      }
    });
    
    // check to see if anything should be unscheduled.
    try {
      Scheduler scheduler = GrouperLoader.schedulerFactory().getScheduler();

      for (JobKey jobKey : scheduler.getJobKeys(GroupMatcher.jobGroupEquals("DEFAULT"))) {
        
        String jobName = jobKey.getName();
        
        if ((jobName.startsWith(GrouperLoaderType.SQL_SIMPLE.name() + "__") ||
            jobName.startsWith(GrouperLoaderType.SQL_GROUP_LIST.name() + "__")) && !jobNames.contains(jobName)) {
          try {
            String triggerName = "triggerFor_" + jobName;
            if (scheduler.unscheduleJob(TriggerKey.triggerKey(triggerName))) {
              changesMade[0]++;
            }
          } catch (Exception e) {
            String errorMessage = "Could not unschedule job: '" + jobName + "'";
            LOG.error(errorMessage, e);
            errorMessage += "\n" + ExceptionUtils.getStackTrace(e);
            try {
              //lets enter a log entry so it shows up as error in the db
              Hib3GrouperLoaderLog hib3GrouploaderLog = new Hib3GrouperLoaderLog();
              hib3GrouploaderLog.setHost(GrouperUtil.hostname());
              hib3GrouploaderLog.setJobMessage(errorMessage);
              hib3GrouploaderLog.setJobName(jobName);
              hib3GrouploaderLog.setStatus(GrouperLoaderStatus.CONFIG_ERROR.name());
              hib3GrouploaderLog.store();
              
            } catch (Exception e2) {
              LOG.error("Problem logging to loader db log", e2);
            }
          }
        }
      }
    } catch (Exception e) {
      
      String errorMessage = "Could not query sql jobs to see if any should be unscheduled.";
      LOG.error(errorMessage, e);
      errorMessage += "\n" + ExceptionUtils.getStackTrace(e);
      try {
        //lets enter a log entry so it shows up as error in the db
        Hib3GrouperLoaderLog hib3GrouploaderLog = new Hib3GrouperLoaderLog();
        hib3GrouploaderLog.setHost(GrouperUtil.hostname());
        hib3GrouploaderLog.setJobMessage(errorMessage);
        hib3GrouploaderLog.setStatus(GrouperLoaderStatus.CONFIG_ERROR.name());
        hib3GrouploaderLog.store();
        
      } catch (Exception e2) {
        LOG.error("Problem logging to loader db log", e2);
      }
    }
    return changesMade[0];
  }
    
  /**
   * @param groupName 
   * @param loaderGroupName - it's the same as groupName for SQL_SIMPLE and LDAP_SIMPLE. For SQL_GROUP_LIST, it's the group name that stores the loader definition.
   * @param groupDisplayNameForInsert can be null to default to group name or extension.  This is display names
   * if a group needs to be created.  But the display extension will be changed if different
   * @param groupDescription can be null to default to generated description, or the description of the group
   * @param hib3GrouploaderLog
   * @param startTime
   * @param grouperLoaderResultset
   * @param groupList if this is a list of groups, then do something else with group name and the resultset
   * @param grouperSession 
   * @param andGroups 
   * @param groupTypes comma separated group types
   * @param groupPrivsToAdd priv
   * @param grouperFailsafeBean
   * meaning get all members here
   */
  @SuppressWarnings("unchecked")
  protected static void syncOneGroupMembership(final String groupName,
      final String loaderGroupName,
      final String groupDisplayNameForInsert, final String groupDescription,
      final Hib3GrouperLoaderLog hib3GrouploaderLog, long startTime,
      final GrouperLoaderResultset grouperLoaderResultset, boolean groupList,
      final GrouperSession grouperSession, List<Group> andGroups, List<GroupType> groupTypes,
      Map<Privilege,List<Subject>> groupPrivsToAdd, GrouperFailsafeBean grouperFailsafeBean) {
    syncOneGroupMembership(groupName, loaderGroupName, groupDisplayNameForInsert, groupDescription,
        hib3GrouploaderLog, startTime, grouperLoaderResultset, groupList, grouperSession,
        andGroups, groupTypes, groupPrivsToAdd, grouperFailsafeBean, true, true);
  }

  /**
   * @param groupName
   * @param loaderGroupName
   * @param groupDisplayNameForInsert
   * @param groupDescription
   * @param hib3GrouploaderLog
   * @param startTime
   * @param grouperLoaderResultset
   * @param groupList
   * @param grouperSession
   * @param andGroups
   * @param groupTypes
   * @param groupPrivsToAdd
   * @param grouperFailsafeBean
   * @param syncMetadata if true, sync display name, description, privileges, group types
   * @param syncMemberships if true, sync memberships
   */
  protected static void syncOneGroupMembership(final String groupName,
      final String loaderGroupName,
      final String groupDisplayNameForInsert, final String groupDescription,
      final Hib3GrouperLoaderLog hib3GrouploaderLog, long startTime,
      final GrouperLoaderResultset grouperLoaderResultset, boolean groupList,
      final GrouperSession grouperSession, List<Group> andGroups, List<GroupType> groupTypes,
      Map<Privilege,List<Subject>> groupPrivsToAdd, GrouperFailsafeBean grouperFailsafeBean,
      boolean syncMetadata, boolean syncMemberships) {
    
    //keep this separate so we can prepend stuff inside...
    final StringBuilder jobMessage = new StringBuilder(StringUtils.defaultString(hib3GrouploaderLog.getJobMessage()));

    final String[] jobStatus = new String[1];
    
    //assume success
    GrouperLoaderStatus status = GrouperLoaderStatus.SUCCESS;
    if (!StringUtils.isBlank(hib3GrouploaderLog.getStatus()) 
        && !StringUtils.equals(GrouperLoaderStatus.STARTED.toString(), hib3GrouploaderLog.getStatus())
        && !StringUtils.equals(GrouperLoaderStatus.RUNNING.toString(), hib3GrouploaderLog.getStatus())) {
      status = GrouperLoaderStatus.valueOfIgnoreCase(hib3GrouploaderLog.getStatus(), true);
    }

    if (StringUtils.isBlank(hib3GrouploaderLog.getStatus()) || StringUtils.equals(GrouperLoaderStatus.STARTED.toString(), hib3GrouploaderLog.getStatus())) {
      hib3GrouploaderLog.setStatus(GrouperLoaderStatus.RUNNING.name());
    }
    if (LOG.isDebugEnabled()) {
      LOG.debug(groupName + " start syncing membership");
    }
    
    hib3GrouploaderLog.setMillisGetData((int)(System.currentTimeMillis()-startTime));

    long startTimeLoadData = System.currentTimeMillis();
    
    int totalCount = 0;
    
    try {

      final Group loaderGroup = GroupFinder.findByName(grouperSession, loaderGroupName, true);
      int numberOfRows = 0;
      if (syncMemberships) {
        numberOfRows = grouperLoaderResultset.numberOfRows();
        hib3GrouploaderLog.setTotalCount(numberOfRows);

        if (LOG.isDebugEnabled()) {
          LOG.debug(groupName + " syncing " + numberOfRows + " rows");
        }
        GrouperLoaderLogger.addLogEntry("overallOrSubjobLog", "rowsFromExternal", numberOfRows);
      }
      
      String groupExtension = StringUtils.isBlank(groupDisplayNameForInsert) ? GrouperUtil.extensionFromName(groupName) :
        GrouperUtil.extensionFromName(groupDisplayNameForInsert);

      if (syncMetadata) {
        //https://bugs.internet2.edu/jira/browse/GRP-1091
        String[] displayNameChangesAllowedUnder = GrouperUtil.splitTrim(GrouperLoaderConfig.retrieveConfig().propertyValueString("loader.allowStemDisplayNameChangesUnderStems", ""), ",");
        if (!ArrayUtils.isEmpty(displayNameChangesAllowedUnder) && !StringUtils.isBlank(groupDisplayNameForInsert)
              && groupName.contains(":") && groupDisplayNameForInsert.contains(":")) {
          String[] stems = groupName.split(":");
          String[] displayNamesStems = groupDisplayNameForInsert.split(":");
          if (stems.length == displayNamesStems.length) {
            String stemName = "";
            String displayName = "";
            for(int i=0; i<stems.length; i++) {
              stemName = stemName.equals("") ? stems[i]: (stemName+":"+stems[i]);
              displayName = displayName.equals("") ? displayNamesStems[i]: (displayName+":"+displayNamesStems[i]);
              Stem stem = StemFinder.findByName(grouperSession, stemName, false);
              if (stem != null && !stem.getDisplayName().equals(displayName) && isChangeAllowed(displayNameChangesAllowedUnder, stemName)) {

                GrouperLoaderLogger.initializeThreadLocalMap("groupManagement");

                try {

                  GrouperLoaderLogger.addLogEntry("groupManagement", "stemName", stem.getName());
                  GrouperLoaderLogger.addLogEntry("groupManagement", "operation", "updateStem");

                  StemSave stemSave = new StemSave(grouperSession)
                    .assignUuid(stem.getId())
                    .assignName(stem.getName())
                    .assignSaveMode(SaveMode.UPDATE)
                    .assignDisplayName(displayName)
                    .assignDisplayExtension(displayNamesStems[i]);
                  stem = stemSave.save();

                  GrouperLoaderLogger.addLogEntry("groupManagement", "success", true);
                } catch (RuntimeException re) {
                  GrouperLoaderLogger.addLogEntry("groupManagement", "success", false);
                  GrouperLoaderLogger.addLogEntry("groupManagement", "exception", ExceptionUtils.getStackTrace(re));

                } finally {
                  GrouperLoaderLogger.doTheLogging("groupManagement");
                }

              }
            }
          }
        }
      }

      Group theGroup = null;
      if (groupList && syncMetadata) {
        GroupSave groupSave = new GroupSave(grouperSession);
        groupSave.assignGroupNameToEdit(groupName).assignName(groupName);
        groupSave.assignDisplayExtension(groupExtension);
        groupSave.assignDisplayName(groupDisplayNameForInsert);

        String theGroupDescription = groupDescription;
        if (StringUtils.isBlank(theGroupDescription)
          && !GrouperLoaderConfig.retrieveConfig().propertyValueBoolean("loader.allowBlankGroupDescriptions", false)) {
          theGroupDescription = groupExtension + " auto-created by grouperLoader";
        }
        groupSave.assignDescription(theGroupDescription);

        groupSave.assignCreateParentStemsIfNotExist(true);

        GrouperLoaderLogger.initializeThreadLocalMap("groupManagement");

        try {

          GrouperLoaderLogger.addLogEntry("groupManagement", "groupName", groupName);

          theGroup = groupSave.save();

          GrouperLoaderLogger.addLogEntry("groupManagement", "operation", groupSave.getSaveResultType().name());

          GrouperLoaderLogger.addLogEntry("groupManagement", "success", true);
        } catch (RuntimeException re) {
          GrouperLoaderLogger.addLogEntry("groupManagement", "success", false);
          GrouperLoaderLogger.addLogEntry("groupManagement", "exception", ExceptionUtils.getStackTrace(re));
          throw re;
        } finally {
          if (groupSave.getSaveResultType() != SaveResultType.NO_CHANGE) {
            GrouperLoaderLogger.doTheLogging("groupManagement");
          } else {
            GrouperLoaderLogger.skipLogging("groupManagement");
          }
        }
        if (LOG.isDebugEnabled()) {
          LOG.debug(groupName + ": saving group if necessary, result type: " + groupSave.getSaveResultType());
        }
      } else {
        theGroup = GroupFinder.findByName(grouperSession, groupName, true);
      }

      final Group[] group = new Group[]{theGroup};
      
      if (syncMetadata) {
        //see if we are adding types
        if (GrouperUtil.length(groupTypes) > 0) {
          for (GroupType groupType : groupTypes) {
            boolean added = group[0].addType(groupType, false);
            if (added) {
              LOG.debug("Added type: " + groupType.getName() + " to group: " + group[0].getName());
            } else {
              if (GrouperLoaderConfig.retrieveConfig().propertyValueBoolean("loader.fixIncludeExcludes", false)) {
                if (StringUtils.equals("addIncludeExclude", groupType.getName())) {
                  group[0].manageIncludesExcludesRequiredGroups(grouperSession, true);
                }
              }
            }
          }
        }
      }

      if (syncMetadata && groupList) {
        if (groupPrivsToAdd != null && groupPrivsToAdd.size() > 0) {
          
          Set<Group> groupsForPrivs = GroupTypeTupleIncludeExcludeHook.relatedGroups(theGroup);
          
          boolean isIncludeExclude = false;
          if (groupsForPrivs.size() > 1) {
          for (Group groupForPriv : groupsForPrivs) {
              if (groupForPriv.getName().endsWith(GroupTypeTupleIncludeExcludeHook.includeExtensionSuffix())) {
                isIncludeExclude = true;
              }
            }
          }
          if (LOG.isDebugEnabled()) {
            LOG.debug("Related groups to " + theGroup.getName() 
                + ": " + GrouperUtil.toStringForLog(groupsForPrivs)
                + ", isIncludeExclude: " + isIncludeExclude + ", groupSize: " + groupsForPrivs.size());
          }
          
          for (Group groupForPriv : groupsForPrivs) {
            if (LOG.isDebugEnabled()) {
              LOG.debug("Cycling through privs, group: " + groupForPriv);
            }
            
            for (Privilege privilege : groupPrivsToAdd.keySet()) {
              if (LOG.isDebugEnabled()) {
                LOG.debug("Cycling through privs, priv: " + privilege.getName() + ", group: " + groupForPriv);
              }
              List<Subject> subjects = groupPrivsToAdd.get(privilege);
              for (Subject subject : subjects) {
                if (LOG.isDebugEnabled()) {
                  LOG.debug("Cycling through privs, subject: " + GrouperUtil.subjectToString(subject) 
                      + ", priv: " + privilege.getName() + ", group: " + groupForPriv);
                }
                //add the priv
                Boolean added = null;
                boolean skipPriv = false;
                try {
                  if (isIncludeExclude) {
                    if (AccessPrivilege.UPDATE.getName().equals(privilege.getName())) {
                      if (!groupForPriv.getName().endsWith(GroupTypeTupleIncludeExcludeHook.excludeExtensionSuffix())
                          && !groupForPriv.getName().endsWith(GroupTypeTupleIncludeExcludeHook.includeExtensionSuffix())) {
                        if (LOG.isDebugEnabled()) {
                          LOG.debug("Skipping priv: " + privilege + ", on group: " + groupForPriv.getName() 
                              + " since update and includeExclude group which is not the includes or excludes...");
                        }
                        skipPriv = true;
                      }
                    }
                  }
                  if (!skipPriv) {    
                    if (GrouperLoader.isDryRun()) {
                      //no sure if true or false
                      added = true;
                      GrouperLoader.dryRunWriteLine("Group: " + groupForPriv.getName() + " assign priv " + privilege.getName());
                    } else {
                      
                      GrouperLoaderLogger.initializeThreadLocalMap("membershipManagement");
                      try {
                        GrouperLoaderLogger.addLogEntry("membershipManagement", "groupName", groupForPriv.getName());
                        GrouperLoaderLogger.addLogEntry("membershipManagement", "subject", GrouperUtil.subjectToString(subject));
                        GrouperLoaderLogger.addLogEntry("membershipManagement", "operation", "grantPrivilege");
                        GrouperLoaderLogger.addLogEntry("membershipManagement", "privilege", privilege.getName());

                        added = groupForPriv.grantPriv(subject, privilege, false);

                        GrouperLoaderLogger.addLogEntry("membershipManagement", "success", true);
                      } catch (RuntimeException re) {
                        GrouperLoaderLogger.addLogEntry("membershipManagement", "success", false);
                        GrouperLoaderLogger.addLogEntry("membershipManagement", "exception", ExceptionUtils.getStackTrace(re));
                      
                      } finally {
                        if (added != null && added) {
                          GrouperLoaderLogger.doTheLogging("membershipManagement");
                        } else {
                          GrouperLoaderLogger.skipLogging("membershipManagement");
                        }                          
                      }
                    }
                  }
                  if (added != null && added) {
                    hib3GrouploaderLog.addInsertCount(1);
                  }
                } finally {
                  if (!skipPriv && LOG.isDebugEnabled()) {
                    String logMessage = "Granting privilege " + privilege + " to group: " + groupForPriv.getName() + " to subject: "
                          + GrouperUtil.subjectToString(subject) + " already existed? " + (added == null ? null : !added);

                    LOG.debug(logMessage);
                  }
                }
              }
            }
          }
        }
      }
      if (LOG.isDebugEnabled()) {
        LOG.debug("Done assigning privilege to related groups: " + theGroup.getName());
      }
      hib3GrouploaderLog.setGroupUuid(group[0].getUuid());

      if (syncMemberships) {

        Set<LoaderMemberWrapper> currentMembers = new LinkedHashSet<LoaderMemberWrapper>();
  
        //TODO put this in the DAO
        StringBuilder sql = new StringBuilder("select m.subjectIdDb, m.subjectSourceIdDb, m.subjectIdentifier0, m.subjectIdentifier1, m.subjectIdentifier2 "
            + " from Member m, MembershipEntry ms "
            + " where ms.ownerGroupId = :ownerGroupId and ms.memberUuid = m.uuid "
            + " and ms.type = 'immediate' and ms.enabledDb = 'T' "
            + " and ms.fieldId = '" + Group.getDefaultList().getUuid() + "'");
  
        GrouperDaemonUtils.stopProcessingIfJobPaused();
  
        Set<Object[]> results = HibernateSession.byHqlStatic().createQuery(sql.toString())
          .setString("ownerGroupId", group[0].getId()).listSet(Object[].class);
        
        for (Object[] row : GrouperUtil.nonNull(results)) {
          String subjectId = (String)row[0];
          String sourceId = (String)row[1];
          String subjectIdentifier0 = (String)row[2];
          String subjectIdentifier1 = (String)row[3];
          String subjectIdentifier2 = (String)row[4];
          currentMembers.add(new LoaderMemberWrapper(subjectId, sourceId, subjectIdentifier0, subjectIdentifier1, subjectIdentifier2));
        }
  
        GrouperLoaderLogger.addLogEntry("overallOrSubjobLog", "rowsFromGrouper", currentMembers.size());
  
        int originalGroupSize = currentMembers.size();
        
        //now lets remove data from each since the member is there and is supposed to be there
        Iterator<LoaderMemberWrapper> iterator = currentMembers.iterator();
        
        int count = 0;
        
        while (iterator.hasNext()) {
          
          LoaderMemberWrapper member = iterator.next();
          //see if it is in the current list
          Row row = grouperLoaderResultset.find(member.getSubjectId(), member.getSourceId(), member.getSubjectIdentifier0(), member.getSubjectIdentifier1(), member.getSubjectIdentifier2());
          
          //this means the member exists in query, and in membership, so maybe do nothing
          if (row != null) {
            boolean andGroupsDoesntHaveSubject = false;
            if (GrouperUtil.nonNull(andGroups).size() > 0) {
              Subject subject = row.getSubject(groupName);
              if (subject == null) {
                if (LOG.isDebugEnabled()) {
                  LOG.debug(groupName + " found unresolvable subject: " + row.getSubjectError() + ", " + count + " of " + numberOfRows + " subjects");
                }
                //keep track
                hib3GrouploaderLog.addUnresolvableSubjectCount(1);
                jobMessage.append(row.getSubjectError());
                hib3GrouploaderLog.setJobMessage(jobStatus[0] + ", " + jobMessage);
              } else {
                for (Group andGroup : andGroups) {
                  if (!andGroup.hasMember(subject)) {
                    if (LOG.isDebugEnabled()) {
                      LOG.debug(groupName + " subject not in andGroup: " + subject.getSource().getName() + "/" + subject.getId() + ", " + count + " of " + numberOfRows + " subjects");
                    }
                    andGroupsDoesntHaveSubject = true;
                    hib3GrouploaderLog.addTotalCount(-1);
                    break;
                  }
                }
              }
            }
            if (!andGroupsDoesntHaveSubject) {
              //if and groups is ok, then dont do anything with record
              iterator.remove();
            }
            //either way, we are done with the record in the resultset
            grouperLoaderResultset.remove(row);
          }
          count++;
          totalCount++;
          if (totalCount != 0 && totalCount % 500 == 0) {
            String logStatus = groupName + " processed " + totalCount + " records, finding new members to remove, " + count + " of " + numberOfRows + " subjects";
            LOG.info(logStatus);
            jobStatus[0] = logStatus;
            hib3GrouploaderLog.setJobMessage(jobStatus[0] + ", " + jobMessage);
            hib3GrouploaderLog.store();
          }
        }
        
        //lets lookup the subjects first
        final Set<Subject> subjectsToAdd = new HashSet<Subject>();
        
        //here are new members
        numberOfRows = grouperLoaderResultset.numberOfRows();
        
        grouperLoaderResultset.bulkLookupSubjects();
        GrouperDaemonUtils.stopProcessingIfJobPaused();
  
        count = 1;
        for (int i=0;i<numberOfRows;i++) {
          
          Row row = grouperLoaderResultset.retrieveRow(i);
          Subject subject = row.getSubject(groupName);
          if (subject != null) {
            //make sure it is not in the restricted list
            boolean andGroupsDoesntHaveSubject = false;
            for (Group andGroup : GrouperUtil.nonNull(andGroups)) {
              if (!andGroup.hasMember(subject)) {
                andGroupsDoesntHaveSubject = true;
                hib3GrouploaderLog.addTotalCount(-1);
                break;
              }
            }
            
            boolean addSubject = GrouperDeprovisioningLogic.shouldAddSubject(grouperSession, loaderGroup, subject);
            
            if (!andGroupsDoesntHaveSubject && addSubject) {
              if (LOG.isDebugEnabled()) {
                LOG.debug(groupName + " will add subject to group: " + subject.getSource().getName() + "/" + subject.getId() + ", " + count + " of " + numberOfRows + " subjects");
              }
              subjectsToAdd.add(subject);
              count++;
              totalCount++;
            }
          } else {
            
            //put something in log
            hib3GrouploaderLog.appendJobMessage(row.getSubjectError());
            hib3GrouploaderLog.addUnresolvableSubjectCount(1);  
            count++;
            totalCount++;
          }
          
          if (totalCount != 0 && totalCount % 500 == 0) {
            String logStatus = groupName + " processed " + totalCount + " records, finding new members, " + count + " of " + numberOfRows + " subjects";
            LOG.info(logStatus);
            jobStatus[0] = logStatus;
            hib3GrouploaderLog.setJobMessage(jobStatus[0] + ", " + jobMessage);
            hib3GrouploaderLog.store();
          }
  
        }
        
        // If somebody has a case problem between loader data and subject source, we may be adding and removing the same subjects
        // if the source is case insensitive.
        // If so, delete them from both lists.
        Map<MultiKey, Subject> subjectsToAddMap = new LinkedHashMap<MultiKey, Subject>();
        for (Subject subject : subjectsToAdd) {
          subjectsToAddMap.put(new MultiKey(subject.getSourceId(), subject.getId()), subject);
        }
  
        Iterator<LoaderMemberWrapper> currentMembersIter = currentMembers.iterator();
        while (currentMembersIter.hasNext()) {
          LoaderMemberWrapper member = currentMembersIter.next();
          Subject subjectToAdd = subjectsToAddMap.get(new MultiKey(member.getSourceId(), member.getSubjectId()));
          
          if (subjectToAdd != null) {
            subjectsToAdd.remove(subjectToAdd);
            currentMembersIter.remove();
            if (GrouperLoaderConfig.retrieveConfig().propertyValueBoolean("loader.log.subject.identifier.mismatch", true)) {
              LOG.warn("Subject " + member.getSubjectId() + " marked to be added and removed from group " + groupName + ".  Possible case issue between subject source and loader source.  Or loading based on subject identifier and identifier is not cached in Grouper's grouper_members table.");
            }
          }
        }
              
        
        //here are members to remove
        final List<LoaderMemberWrapper> membersToRemove = new ArrayList<LoaderMemberWrapper>(currentMembers);
     
        // GRP-1130
        if(grouperFailsafeBean != null && grouperFailsafeBean.shouldAbortDueToTooManyMembersRemoved(originalGroupSize, GrouperUtil.length(membersToRemove), GrouperUtil.length(subjectsToAdd))) {
          hib3GrouploaderLog.setStatus(GrouperLoaderStatus.ERROR_FAILSAFE.name());
          hib3GrouploaderLog.insertJobMessage("Can't remove "
              + GrouperUtil.length(membersToRemove) + " members from " + theGroup.getName() + " (originalGroupSize: "
              + originalGroupSize + ") "
              + " unless the failsafe is approved or settings are adjusted.");
          hib3GrouploaderLog.setMillisLoadData((int)(System.currentTimeMillis()-startTimeLoadData));
          hib3GrouploaderLog.store();
          
          // the group list will send one email
          if (!groupList) {
            grouperFailsafeBean.notifyEmailAboutFailsafe();
          }
          GrouperFailsafe.assignFailed(grouperFailsafeBean.getJobName());
          return;
        } 
        
        numberOfRows = currentMembers.size();
        count = 1;
        //first remove members
        for (LoaderMemberWrapper loaderMemberWrapper : GrouperUtil.nonNull(membersToRemove)) {
          if (LOG.isDebugEnabled()) {
            LOG.debug(groupName + " will remove subject from group: " + loaderMemberWrapper.getSourceId() + "/" + loaderMemberWrapper.getSubjectId() + ", " + count + " of " + numberOfRows + " members");
          }
          count++;
        }
        
        //now the currentMembers is full of members to remove, and the grouperLoaderResultset is full
        //of members to add
        //start a transaction
        final boolean useTransactions = GrouperLoaderConfig.retrieveConfig().propertyValueBoolean("loader.use.transactions", false);
  
        final boolean useThreads = !useTransactions && GrouperLoaderConfig.retrieveConfig().propertyValueBoolean("loader.use.membershipThreads", true);

        // loader.membership.applyOrder controls whether the remove phase or the add phase runs first
        // during membership reconciliation.  The failsafe diff/abort check above always runs before
        // either phase regardless of this setting.
        //   deletesFirst (default, historical behavior): removes members before adding them.  With
        //     loader.use.transactions=false the deletes commit first, so there is a window where the
        //     group is smaller than its final size (transient under-membership) that downstream
        //     provisioners and change-log consumers can react to.
        //   insertsFirst: adds members before removing them.  This avoids transient under-membership
        //     but briefly over-counts (the group is temporarily larger than its final size).
        final boolean insertsFirst = StringUtils.equalsIgnoreCase("insertsFirst",
            GrouperLoaderConfig.retrieveConfig().propertyValueString("loader.membership.applyOrder", "deletesFirst"));

        final int[] TOTAL_COUNT = new int[]{totalCount};
        final Hib3GrouperLoaderLog HIB3_GROUPER_LOADER_LOG = hib3GrouploaderLog;
        final GrouperTransactionType grouperTransactionType = useTransactions ? GrouperTransactionType.READ_WRITE_OR_USE_EXISTING 
            : GrouperTransactionType.NONE;
        GrouperTransaction.callbackGrouperTransaction(grouperTransactionType, new GrouperTransactionHandler() {
  
          public Object callback(GrouperTransaction grouperTransaction)
              throws GrouperDAOException {
            
            try {
              //see when threads are done processing
              List<GrouperFuture> futures = new ArrayList<GrouperFuture>();
  
              //if there were thread problems, run those again
              List<GrouperCallable> callablesWithProblems = new ArrayList<GrouperCallable>();
  
              int membershipThreadPoolSize = GrouperLoaderConfig.retrieveConfig().propertyValueInt("loader.membershipThreadPoolSize", 10);
  
              final String OVERALL_LOGGER_ID = GrouperLoaderLogger.retrieveOverallId();
              final String SUBJOB_LOGGER_ID = GrouperLoaderLogger.retrieveSubjobId();
              final Map<String, Object> OVERALL_LOG_MAP = GrouperLoaderLogger.retrieveMap("overallLog");
              final Map<String, Object> SUBJOB_LOG_MAP = GrouperLoaderLogger.retrieveMap("subjobLog");
  
              final int MEMBERSHIP_THREAD_POOL_SIZE = membershipThreadPoolSize;

              //remove phase: deletes members no longer in the source
              Runnable removePhase = new Runnable() {
                public void run() {
                  final int numberOfRows = membersToRemove.size();
                  final int[] count = new int[]{1};

                  for (final LoaderMemberWrapper member : membersToRemove) {
                    GrouperDaemonUtils.stopProcessingIfJobPaused();
                    
                    GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("syncOneMemberDeleteMemberLogic: " + groupName + ", " + member.getSubjectId()) {
  
                      @Override
                      public Void callLogic() {
                        
                        
                        GrouperLoaderLogger.assignSubjobId(SUBJOB_LOGGER_ID);
                        GrouperLoaderLogger.assignOverallId(OVERALL_LOGGER_ID);
                        
                        GrouperLoaderLogger.initializeThreadLocalMap("overallLog", OVERALL_LOG_MAP);
                        GrouperLoaderLogger.initializeThreadLocalMap("subjobLog", SUBJOB_LOG_MAP);
  
                        syncOneMemberDeleteMemberLogic(groupName, GrouperSession.staticGrouperSession(),
                            jobMessage, jobStatus, group, TOTAL_COUNT, HIB3_GROUPER_LOADER_LOG,
                            numberOfRows, count, member);
                        return null;
                      }
  
                    };
                    if (!useThreads || MEMBERSHIP_THREAD_POOL_SIZE == 1 || MEMBERSHIP_THREAD_POOL_SIZE == 0) {
                      grouperCallable.callLogic();
                    } else {
                      GrouperFuture<Void> future = GrouperUtil.executorServiceSubmit(GrouperUtil.retrieveExecutorService(), grouperCallable, true);
                      futures.add(future);
                      
                      GrouperFuture.waitForJob(futures, MEMBERSHIP_THREAD_POOL_SIZE, callablesWithProblems);
                    }
                    
                  }
                }
              };

              //add phase: inserts members that are in the source but not yet in the group
              Runnable addPhase = new Runnable() {
                public void run() {
                  final int numberOfRows = subjectsToAdd.size();
                  final int[] count = new int[]{1};

                  for (final Subject subject : subjectsToAdd) {
                    GrouperDaemonUtils.stopProcessingIfJobPaused();
  
                    GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("syncOneMemberAddMemberLogic: " + groupName + ", " + subject.getId()) {
                      
                      public Void callLogic() {
  
                        GrouperLoaderLogger.assignSubjobId(SUBJOB_LOGGER_ID);
                        GrouperLoaderLogger.assignOverallId(OVERALL_LOGGER_ID);
                        
                        GrouperLoaderLogger.initializeThreadLocalMap("overallLog", OVERALL_LOG_MAP);
                        GrouperLoaderLogger.initializeThreadLocalMap("subjobLog", SUBJOB_LOG_MAP);
                            
                        syncOneMemberAddMemberLogic(groupName, GrouperSession.staticGrouperSession(), jobMessage,
                            jobStatus, group, TOTAL_COUNT, HIB3_GROUPER_LOADER_LOG, numberOfRows,
                            count, subject);
  
                        return null;
                      }
                    };
                    
                    if (!useThreads) {
                      
                      grouperCallable.callLogic();
  
                    } else {
  
                      GrouperFuture<Void> future = GrouperUtil.executorServiceSubmit(GrouperUtil.retrieveExecutorService(), grouperCallable, true);
                      futures.add(future);
  
                      GrouperFuture.waitForJob(futures, MEMBERSHIP_THREAD_POOL_SIZE, callablesWithProblems);
  
                    }
  
                  }
                }
              };

              // run the two phases in the order configured by loader.membership.applyOrder (see above).
              // drain all phase-1 futures before starting phase-2 so the ordering is strict even when
              // membership threads are used; in inline/transactional mode this drain is a no-op.
              // NOTE: the futures list is local to this syncOneGroupMembership call, i.e. it only holds
              // this group's member add/remove tasks, so this drain only orders deletes vs adds WITHIN
              // the same group.  Ordering ACROSS groups (e.g. a delete in one group vs an add in another)
              // is intentionally not gated: the executor is shared and the group-of-groups loop tracks
              // each group in its own futures list, so different groups interleave freely.  Downstream
              // targets only care about a single group's trajectory, so cross-group ordering does not
              // need to be gated.
              if (insertsFirst) {
                addPhase.run();
                GrouperFuture.waitForJob(futures, 0, callablesWithProblems);
                removePhase.run();
              } else {
                removePhase.run();
                GrouperFuture.waitForJob(futures, 0, callablesWithProblems);
                addPhase.run();
              }
              
              //wait for the rest
              GrouperFuture.waitForJob(futures, 0, callablesWithProblems);
  
              GrouperCallable.tryCallablesWithProblems(callablesWithProblems);
              
              if (grouperTransactionType != GrouperTransactionType.NONE) {
                grouperTransaction.commit(GrouperCommitType.COMMIT_IF_NEW_TRANSACTION);
              }
            } catch (Exception e) {
              throw new RuntimeException(e);
            }
            
            
            return null;
          }
          
        });
        hib3GrouploaderLog.setInsertCount(subjectsToAdd.size());
        hib3GrouploaderLog.setDeleteCount(membersToRemove.size());
        hib3GrouploaderLog.setStatus(status.name());
        //take out the job status
        hib3GrouploaderLog.setJobMessage(jobMessage.toString());
  
        if (LOG.isInfoEnabled()) {
          LOG.info(groupName + " done syncing membership, processed " + totalCount + " records.  Total members: " 
              + hib3GrouploaderLog.getTotalCount() + ", inserts: " + hib3GrouploaderLog.getInsertCount()
              + ", deletes: " + hib3GrouploaderLog.getDeleteCount());
        }
        
        final Group THE_GROUP = theGroup;
        GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("processOneRow") {
          @Override
          public Void callLogic() {
            updateLoaderMetadataAttributes(hib3GrouploaderLog, THE_GROUP, loaderGroup);
            return null;
          }
        };
        
        GrouperUtil.executorServiceSubmit(GrouperUtil.retrieveExecutorService(), grouperCallable);
        
        if (!status.isError() && grouperFailsafeBean != null) {
          GrouperFailsafe.assignSuccess(grouperFailsafeBean.getJobName());
        }

      } // end if syncMemberships

    } catch (Exception e) {
      hib3GrouploaderLog.setStatus(GrouperLoaderStatus.ERROR.name());
      hib3GrouploaderLog.insertJobMessage(ExceptionUtils.getStackTrace(e));
      LOG.error("Problem with group: " + groupName, e);
      throw new RuntimeException("Problem with group: " + groupName, e);
    } finally {
      hib3GrouploaderLog.setMillisLoadData((int)(System.currentTimeMillis()-startTimeLoadData));
      hib3GrouploaderLog.setStatus(getFinalStatusAfterUnresolvables(GrouperLoaderStatus.valueOf(hib3GrouploaderLog.getStatus()), 
          hib3GrouploaderLog.getTotalCount(), hib3GrouploaderLog.getUnresolvableSubjectCount()).name());
      try {
        hib3GrouploaderLog.store();
      } catch (Exception e) {
        //dont worry, just trying to store the log at end
      }
    }
  }

  /**
   * @param hib3GrouploaderLog
   * @param groupBeingManaged
   * @param loaderGroup
   */
  private static void updateLoaderMetadataAttributes(Hib3GrouperLoaderLog hib3GrouploaderLog, Group groupBeingManaged, Group loaderGroup) {
    

    try {
      if (!GrouperLoaderConfig.retrieveConfig().propertyValueBoolean("grouperLoader.updateLoaderMetadataAttributes", true)) {
        return;
      }
      synchronized (groupBeingManaged.getUuid().intern()) {
        
        AttributeDefName attributeDefName = AttributeDefNameFinder.findByName(
            GrouperCheckConfig.loaderMetadataStemName()+":"+GrouperLoader.LOADER_METADATA_VALUE_DEF, true);
        if (!groupBeingManaged.getAttributeDelegate().hasAttributeByName(attributeDefName.getName())) {
          groupBeingManaged.getAttributeDelegate().assignAttribute(attributeDefName);
        }
        AttributeAssign attributeAssign = groupBeingManaged.getAttributeDelegate().retrieveAssignment(null, attributeDefName, false, false);
        AttributeDefName grouperLoaderMetadataLoaded = AttributeDefNameFinder.findByName(GrouperCheckConfig.loaderMetadataStemName()
            +":"+GrouperLoader.ATTRIBUTE_GROUPER_LOADER_METADATA_LOADED, true);
            
        attributeAssign.getAttributeValueDelegate().assignValue(grouperLoaderMetadataLoaded.getName(), "true");
        
        AttributeDefName grouperLoaderMetadataGroupId = AttributeDefNameFinder.findByName(
            GrouperCheckConfig.loaderMetadataStemName()+":"+GrouperLoader.ATTRIBUTE_GROUPER_LOADER_METADATA_GROUP_ID, true);
        attributeAssign.getAttributeValueDelegate().assignValue(grouperLoaderMetadataGroupId.getName(), loaderGroup.getId());
        
        AttributeDefName grouperLoaderMetadataLastFullMillisSince1970 = AttributeDefNameFinder.findByName(
            GrouperCheckConfig.loaderMetadataStemName()+":"+GrouperLoader.ATTRIBUTE_GROUPER_LOADER_METADATA_LAST_FULL_MILLIS, true);
        attributeAssign.getAttributeValueDelegate().assignValue(grouperLoaderMetadataLastFullMillisSince1970.getName(), String.valueOf(System.currentTimeMillis()));
        
        AttributeDefName grouperLoaderMetadataLastSummary = AttributeDefNameFinder.findByName(
            GrouperCheckConfig.loaderMetadataStemName()+":"+GrouperLoader.ATTRIBUTE_GROUPER_LOADER_METADATA_LAST_SUMMARY, true);
        attributeAssign.getAttributeValueDelegate().assignValue(grouperLoaderMetadataLastSummary.getName(),
            "total: "+hib3GrouploaderLog.getTotalCount() +", inserted: "+hib3GrouploaderLog.getInsertCount()+", deleted: "+ hib3GrouploaderLog.getDeleteCount()
            + ", updated: "+ hib3GrouploaderLog.getUpdateCount());
        loaderGroup = null;  
      }      
    } catch (Exception e) {
      LOG.warn("Non-fatal error updating metadata on group: " + groupBeingManaged.getName(), e);
    }

  }
  
  
  private static boolean isChangeAllowed(String[] changeAllowedUnder, String stemNameToBeChanged) {
    for(String stemUnderWhichChangeAllowed: changeAllowedUnder) {
      String stemUnderWhichChangeAllowedNoSpace = stemUnderWhichChangeAllowed.trim();
      if ( (stemNameToBeChanged.length() - stemUnderWhichChangeAllowedNoSpace.length() > 2)  
          && (stemNameToBeChanged.startsWith(stemUnderWhichChangeAllowedNoSpace))  
          && (stemNameToBeChanged.charAt(stemUnderWhichChangeAllowedNoSpace.length()) == ':') ) { 
            return true;
      }
    }
    return false;
  }

  /**
   * If the current status is success and there are too many unresolvables, the status should be subject problems.
   * @param currentStatus
   * @param membershipCount
   * @param unresolvableCount
   * @return final status
   */
  private static GrouperLoaderStatus getFinalStatusAfterUnresolvables(GrouperLoaderStatus currentStatus, int membershipCount, int unresolvableCount) {
    if (GrouperLoaderStatus.SUCCESS != currentStatus) {
      return currentStatus;
    }
    
    if (membershipCount < GrouperLoaderConfig.retrieveConfig().propertyValueInt("loader.unresolvables.minGroupSize")) {
      return currentStatus;
    }
    
    if ((unresolvableCount * 100) / membershipCount > GrouperLoaderConfig.retrieveConfig().propertyValueInt("loader.unresolvables.maxPercentForSuccess")) {
      return GrouperLoaderStatus.SUBJECT_PROBLEMS;
    }
    
    return currentStatus;
  }
  
  /**
   * get an attribute value, or null, or a default if exists
   * @param attributeAssign
   * @param attributeDefName
   * @return the attribute value
   */
  public static String attributeValueOrDefaultOrNull(AttributeAssign attributeAssign, String attributeDefName) {
    
    String attributeValue = attributeAssign.getAttributeValueDelegate().retrieveValueString(
        attributeDefName);
    return attributeValue;
  }
  
  /**
   * get an attribute value, or null, or a default if exists
   * @param attributeDef
   * @param attributeName
   * @return the attribute value
   */
  public static String attributeValueOrDefaultOrNullAttrDef(AttributeDef attributeDef, String attributeName) {
    
    String attributeValue = attributeDef.getAttributeValueDelegate().retrieveValueString(
        GrouperCheckConfig.attributeLoaderStemName() + ":" + attributeName);
    
    //if value, go with that
    if (!StringUtils.isBlank(attributeValue)) {
      return attributeValue;
    }
    
    if (StringUtils.equals(GrouperLoader.ATTRIBUTE_LOADER_TYPE, attributeName)) {
      //this is all we have so far
      return GrouperLoaderType.ATTR_SQL_SIMPLE.name();
    }
    
    if (StringUtils.equals(GrouperLoader.ATTRIBUTE_LOADER_DB_NAME, attributeName)) {
      //assume default database
      return "grouper";
    }
  
    if (StringUtils.equals(GrouperLoader.ATTRIBUTE_LOADER_SCHEDULE_TYPE, attributeName)) {
      String cron = attributeDef.getAttributeValueDelegate().retrieveValueString(
          GrouperCheckConfig.attributeLoaderStemName() + ":" + GrouperLoader.ATTRIBUTE_LOADER_QUARTZ_CRON);
      boolean hasCron = StringUtils.isNotBlank(cron); 
      String intervalSeconds = attributeDef.getAttributeValueDelegate().retrieveValueString(
          GrouperCheckConfig.attributeLoaderStemName() + ":" + GrouperLoader.ATTRIBUTE_LOADER_INTERVAL_SECONDS);
      boolean hasIntervalSeconds = StringUtils.isNotBlank(intervalSeconds);
      
      if (!hasCron && !hasIntervalSeconds) {
        return GrouperLoaderScheduleType.START_TO_START_INTERVAL.name();
      }

      if (hasCron && !hasIntervalSeconds) {
        return GrouperLoaderScheduleType.CRON.name();
      }

      if (!hasCron && hasIntervalSeconds) {
        return GrouperLoaderScheduleType.START_TO_START_INTERVAL.name();
      }
    }
    
    if (StringUtils.equals(GrouperLoader.ATTRIBUTE_LOADER_INTERVAL_SECONDS, attributeName)) {
      String scheduleTypeString = attributeValueOrDefaultOrNullAttrDef(attributeDef, GrouperLoader.ATTRIBUTE_LOADER_SCHEDULE_TYPE);
      GrouperLoaderScheduleType grouperLoaderScheduleType = GrouperLoaderScheduleType.valueOfIgnoreCase(scheduleTypeString, false);
      if (grouperLoaderScheduleType != null && grouperLoaderScheduleType.equals(GrouperLoaderScheduleType.START_TO_START_INTERVAL)) {
  
        //default to 1 day
        return Integer.toString(60 * 60 * 24);
      }
    }
  
    return attributeValue;
  }

  /**
   * @param attributeDefName
   * @param hib3GrouploaderLog
   * @param grouperLoaderDb 
   * @param startTime
   * @param grouperSession 
   * @param attributeLoaderAttrsLike 
   * @param attributeLoaderAttrQuery 
   * @param attributeLoaderAttrSetQuery 
   * @param attributeLoaderActionQuery 
   * @param attributeLoaderActionSetQuery 
   */
  @SuppressWarnings("unchecked")
  protected static void syncOneAttributeDef(final String attributeDefName,
      Hib3GrouperLoaderLog hib3GrouploaderLog, GrouperLoaderDb grouperLoaderDb, 
      long startTime,
      final GrouperSession grouperSession, String attributeLoaderAttrsLike, 
      String attributeLoaderAttrQuery, String attributeLoaderAttrSetQuery,
      String attributeLoaderActionQuery, String attributeLoaderActionSetQuery  ) {
    
    //keep this separate so we can prepend stuff inside...
    final StringBuilder jobMessage = new StringBuilder(StringUtils.defaultString(hib3GrouploaderLog.getJobMessage()));
    
    final String[] jobStatus = new String[1];
    
    hib3GrouploaderLog.setStatus(GrouperLoaderStatus.RUNNING.name());
    if (LOG.isDebugEnabled()) {
      LOG.debug(attributeDefName + " start syncing attributeDef");
    }
    
    hib3GrouploaderLog.setMillisGetData((int)(System.currentTimeMillis()-startTime));

    long startTimeLoadData = System.currentTimeMillis();
    
    int[] totalCount = new int[]{0};
    int[] processedCount = new int[]{0};
    
    //assume success
    GrouperLoaderStatus status = GrouperLoaderStatus.SUCCESS;
    
    try {
      
      AttributeDef theAttributeDef = AttributeDefFinder.findByName(attributeDefName, true);

      //####################################
      //## ALL ATTRIBUTE DEF NAMES AND LIKE
      //
      //lets get all of them
      Set<AttributeDefName> attributeDefNames = GrouperDAOFactory.getFactory()
        .getAttributeDefName().findByAttributeDef(theAttributeDef.getId());
      
      totalCount[0] += attributeDefNames.size();
      
      //easy lookups
      Map<String, AttributeDefName> attributeDefNamesById = new HashMap<String, AttributeDefName>();
      Map<String, AttributeDefName> attributeDefNamesByName = new HashMap<String, AttributeDefName>();
      for (AttributeDefName current : attributeDefNames) {
        attributeDefNamesById.put(current.getId(), current);
        attributeDefNamesByName.put(current.getName(), current);
      }
      
      helperSyncAttributeDefNames(attributeDefName, hib3GrouploaderLog, grouperLoaderDb,
          grouperSession, attributeLoaderAttrsLike, attributeLoaderAttrQuery, jobMessage,
          jobStatus, totalCount, processedCount, theAttributeDef, attributeDefNames,
          attributeDefNamesById, attributeDefNamesByName);
      
      helperSyncAttributeDefNameSets(attributeDefName, hib3GrouploaderLog,
          grouperLoaderDb, attributeLoaderAttrSetQuery, jobMessage, jobStatus,
          totalCount, processedCount, theAttributeDef, attributeDefNamesByName, 
          attributeDefNamesById, attributeLoaderAttrsLike);

      //####################################
      //## ALL ATTRIBUTE ACTIONS
      if (!StringUtils.isBlank(attributeLoaderActionQuery) || !StringUtils.isBlank(attributeLoaderActionSetQuery)) {
        //
        //lets get all of them
        Set<AttributeAssignAction> actions = null;
        Map<String, AttributeAssignAction> actionsByName = null;
        Map<String, AttributeAssignAction> actionsById = null;

        actions = GrouperDAOFactory.getFactory()
          .getAttributeAssignAction().findByAttributeDefId(theAttributeDef.getId());

        actionsByName = new HashMap<String, AttributeAssignAction>();
        actionsById = new HashMap<String, AttributeAssignAction>();

        for (AttributeAssignAction current : actions) {
          actionsByName.put(current.getName(), current);
          actionsById.put(current.getId(), current);
        }

        totalCount[0] += actions.size();
        
        
        helperSyncAttributeActions(attributeDefName, hib3GrouploaderLog, grouperLoaderDb,
            attributeLoaderActionQuery, jobMessage, jobStatus,
            totalCount, processedCount, theAttributeDef, actionsByName, actionsById);
        
        helperSyncAttributeActionSets(attributeDefName, hib3GrouploaderLog,
            grouperLoaderDb, attributeLoaderActionSetQuery, jobMessage, jobStatus,
            totalCount, processedCount, theAttributeDef, actions, actionsByName, actionsById);
        
      //###################################
      //## END ATTRIBUTE ACTIONS OVERALL
      }
      
      hib3GrouploaderLog.setStatus(status.name());
      //take out the job status
      hib3GrouploaderLog.setJobMessage(jobMessage.toString());

      if (LOG.isInfoEnabled()) {
        LOG.info(attributeDefName + " done syncing attributeDef, processed " + processedCount[0] + " records.  Total members: " 
            + totalCount[0] + ", inserts: " + hib3GrouploaderLog.getInsertCount()
            + ", deletes: " + hib3GrouploaderLog.getDeleteCount());
      }
    } catch (Exception e) {
      hib3GrouploaderLog.setStatus(GrouperLoaderStatus.ERROR.name());
      hib3GrouploaderLog.insertJobMessage(ExceptionUtils.getStackTrace(e));
      LOG.error("Problem with attributeDef: " + attributeDefName, e);
      throw new RuntimeException("Problem with attributeDef: " + attributeDefName, e);
    } finally {
      hib3GrouploaderLog.setMillisLoadData((int)(System.currentTimeMillis()-startTimeLoadData));
      try {
        hib3GrouploaderLog.store();
      } catch (Exception e) {
        //dont worry, just trying to store the log at end
      }
    }
  }

  /**
   * 
   * @param attributeDefName
   * @param hib3GrouploaderLog
   * @param grouperLoaderDb
   * @param attributeLoaderActionSetQuery
   * @param jobMessage
   * @param jobStatus
   * @param totalCount
   * @param processedCount
   * @param theAttributeDef
   * @param actions
   * @param actionsByName
   * @param actionsById 
   */
  private static void helperSyncAttributeActionSets(final String attributeDefName,
      Hib3GrouperLoaderLog hib3GrouploaderLog, GrouperLoaderDb grouperLoaderDb,
      String attributeLoaderActionSetQuery, final StringBuilder jobMessage,
      final String[] jobStatus, int[] totalCount, int[] processedCount,
      AttributeDef theAttributeDef, Set<AttributeAssignAction> actions,
      Map<String, AttributeAssignAction> actionsByName, Map<String, AttributeAssignAction> actionsById ) {
    if (!StringUtils.isBlank(attributeLoaderActionSetQuery)) {
      //####################################
      //## ALL ATTRIBUTE ACTION SETS
      //
      //lets get all of them
      Set<AttributeAssignActionSet> actionSets = null;
      Map<MultiKey, AttributeAssignActionSet> actionSetsByIfThenName = null;
      
      if (!StringUtils.isBlank(attributeLoaderActionSetQuery)) {
        actionSets = GrouperDAOFactory.getFactory()
          .getAttributeAssignActionSet().findByDepthOneForAttributeDef(theAttributeDef.getId());
        
        actionSetsByIfThenName = new HashMap<MultiKey, AttributeAssignActionSet>();
        
        for (AttributeAssignActionSet current : actionSets) {
          AttributeAssignAction ifHasAttributeAssignAction = actionsById.get(current.getIfHasAttrAssignActionId());
          AttributeAssignAction thenHasAttributeAssignAction = actionsById.get(current.getThenHasAttrAssignActionId());
          actionSetsByIfThenName.put(new MultiKey(ifHasAttributeAssignAction.getName(), thenHasAttributeAssignAction.getName()), current);
        }
        
        totalCount[0] += actions.size();
      }
      
      GrouperLoaderResultset attributeActionSetResultset = new GrouperLoaderResultset(
          grouperLoaderDb, attributeLoaderActionSetQuery, hib3GrouploaderLog.getJobName(), 
          hib3GrouploaderLog);
      
      int numberOfRows = attributeActionSetResultset.numberOfRows();
      hib3GrouploaderLog.addTotalCount(numberOfRows);

      if (LOG.isDebugEnabled()) {
        LOG.debug(attributeDefName + " syncing " + numberOfRows + " attributeActionSet rows");
      }
      
      int count = 0;
      
      //loop through new ones
      int numberOfAttributeActionSets = attributeActionSetResultset.numberOfRows();
      processedCount[0] += numberOfAttributeActionSets;
      
      for (int i=0; i<attributeActionSetResultset.numberOfRows(); i++) {
        
        String ifHasActionName = (String)attributeActionSetResultset.getCell(
            i, GrouperLoaderResultset.IF_HAS_ACTION_NAME_COL, true);
        
        String thenHasActionName = (String)attributeActionSetResultset.getCell(
            i, GrouperLoaderResultset.THEN_HAS_ACTION_NAME_COL, false);
        
        //see if ok
        MultiKey multiSetKey = new MultiKey(ifHasActionName, thenHasActionName);
        AttributeAssignActionSet existingAttributeActionSet = actionSetsByIfThenName.get(multiSetKey);
        
        if (existingAttributeActionSet != null) {
          
          //if found we are in sync
          actionSetsByIfThenName.remove(multiSetKey);
          
        } else {
                      
          AttributeAssignAction ifHasAttributeAction = actionsByName.get(ifHasActionName);
          AttributeAssignAction thenHasAttributeAction = actionsByName.get(thenHasActionName);
          
          if (ifHasAttributeAction == null || thenHasAttributeAction == null) {

            
            StringBuilder error = new StringBuilder();
            
            if (ifHasAttributeAction == null) {
              error.append(", Cant find ifHasActionName: " + ifHasActionName + ", ");
            }
            if (thenHasAttributeAction == null) {
              error.append(", Cant find thenHasActionName: " + thenHasActionName + ", ");
            }
            
            LOG.error(error);
            //insert so we dont run out of space
            jobMessage.insert(0, error);
            hib3GrouploaderLog.setJobMessage(jobMessage.toString());
            hib3GrouploaderLog.setStatus(GrouperLoaderStatus.ERROR.name());
            hib3GrouploaderLog.store();
          } else {

            if (LOG.isDebugEnabled()) {
              LOG.debug(attributeDefName + " will insert " + ifHasActionName + " --> " + thenHasActionName
                  + ", " + count + " of " + numberOfAttributeActionSets + " attributeActionSets");
            }
            
            totalCount[0]++;
          
            //this is an insert
            ifHasAttributeAction.getAttributeAssignActionSetDelegate().addToAttributeAssignActionSet(thenHasAttributeAction);
            
            hib3GrouploaderLog.addInsertCount(1);
            GrouperDaemonUtils.stopProcessingIfJobPaused();
          }                      
        }
        attributeActionSetResultset.remove(i);
        i--; //since we are removing a row, we need to decrement where we are...
        
        if (count != 0 && count % 500 == 0) {
          String logStatus = attributeDefName + " processed " + totalCount[0] 
            + " attributeActionSet records, finding new attributeActionSets to insert/remove, " + count 
            + " of " + numberOfAttributeActionSets + " attributeActionSets";
          LOG.info(logStatus);
          jobStatus[0] = logStatus;
          hib3GrouploaderLog.setJobMessage(jobStatus[0] + ", " + jobMessage);
          hib3GrouploaderLog.store();
        }

        count++;
        
        //###################################
        //## END ATTRIBUTE ACTION SET
      }
      
      
      //##########################
      //## Now we can remove ones in DB that shouldnt be there
      for (MultiKey current : GrouperUtil.nonNull(actionSetsByIfThenName).keySet()) {
        
        if (LOG.isDebugEnabled()) {
          LOG.debug(attributeDefName + " will delete action " + current.getKey(0) + " --> " + current.getKey(1));
        }
        totalCount[0]--;
        
        String ifHasActionName = (String)current.getKey(0);
        
        String thenHasActionName = (String)current.getKey(1);
          
        AttributeAssignAction ifHasAttributeAction = actionsByName.get(ifHasActionName);
        AttributeAssignAction thenHasAttributeAction = actionsByName.get(thenHasActionName);
        
        ifHasAttributeAction.getAttributeAssignActionSetDelegate().removeFromAttributeAssignActionSet(thenHasAttributeAction);
        
        hib3GrouploaderLog.addDeleteCount(1);
        GrouperDaemonUtils.stopProcessingIfJobPaused();
      }

      //###################################
      //## END ATTRIBUTE ACTION SET
    }
  }

  /**
   * 
   * @param attributeDefName
   * @param hib3GrouploaderLog
   * @param grouperLoaderDb
   * @param attributeLoaderActionQuery
   * @param jobMessage
   * @param jobStatus
   * @param totalCount
   * @param processedCount
   * @param theAttributeDef
   * @param actionsByName
   * @param actionsById 
   */
  private static void helperSyncAttributeActions(final String attributeDefName,
      Hib3GrouperLoaderLog hib3GrouploaderLog, GrouperLoaderDb grouperLoaderDb,
      String attributeLoaderActionQuery,
      final StringBuilder jobMessage, final String[] jobStatus, int[] totalCount,
      int[] processedCount, AttributeDef theAttributeDef,
      Map<String, AttributeAssignAction> actionsByName, Map<String, AttributeAssignAction> actionsById) {
    //####################################
    //## NEW ATTRIBUTE ACTIONS TO IMPORT
    //
    if (!StringUtils.isBlank(attributeLoaderActionQuery)) {
      
      Map<String, AttributeAssignAction> actionsToRemove = new HashMap<String, AttributeAssignAction>(actionsByName);
      
      GrouperLoaderResultset attributeActionResultset = new GrouperLoaderResultset(
          grouperLoaderDb, attributeLoaderActionQuery, hib3GrouploaderLog.getJobName(), 
          hib3GrouploaderLog);
      int numberOfRows = attributeActionResultset.numberOfRows();
      hib3GrouploaderLog.addTotalCount(numberOfRows);

      if (LOG.isDebugEnabled()) {
        LOG.debug(attributeDefName + " syncing " + numberOfRows + " attributeAction rows");
      }

      int count = 0;
      //loop through new ones
      int numberOfAttributeActions = attributeActionResultset.numberOfRows();
      processedCount[0] += numberOfAttributeActions;
      
      for (int i=0; i<attributeActionResultset.numberOfRows(); i++) {
        
        String action = (String)attributeActionResultset.getCell(
            i, GrouperLoaderResultset.ACTION_NAME_COL, true);
        
        //see if ok
        AttributeAssignAction existingAttributeAssignAction = actionsByName.get(action);
        
        if (existingAttributeAssignAction != null) {
          
          //if found we are in sync
          actionsToRemove.remove(action);
          
        } else {
                      
          if (LOG.isDebugEnabled()) {
            LOG.debug(attributeDefName + " will insert action " + action
                + ", " + count + " of " + numberOfAttributeActions + " attributeActions");
          }
          totalCount[0]++;
          
          //this is an insert
          AttributeAssignAction actionInserted = theAttributeDef.getAttributeDefActionDelegate().addAction(action);

          hib3GrouploaderLog.addInsertCount(1);
          GrouperDaemonUtils.stopProcessingIfJobPaused();
          
          actionsByName.put(action, actionInserted);
          actionsById.put(actionInserted.getId(), actionInserted);
                      
        }
        attributeActionResultset.remove(i);
        i--; //since we are removing a row, we need to decrement where we are...
        
        if (count != 0 && count % 500 == 0) {
          String logStatus = attributeDefName + " processed " + totalCount[0] 
            + " attributeAction records, finding new attributeActions to insert/remove, " + count 
            + " of " + numberOfAttributeActions + " attributeActions";
          LOG.info(logStatus);
          jobStatus[0] = logStatus;
          hib3GrouploaderLog.setJobMessage(jobStatus[0] + ", " + jobMessage);
          hib3GrouploaderLog.store();
        }

        count++;
        
        //###################################
        //## END ATTRIBUTE ACTION ADD
      }
      
      
      //##########################
      //## Now we can remove actions in DB that shouldnt be there
      for (String currentAction : actionsToRemove.keySet()) {
        if (LOG.isDebugEnabled()) {
          LOG.debug(attributeDefName + " will delete action " + currentAction);
        }
        totalCount[0]--;
          
        theAttributeDef.getAttributeDefActionDelegate().removeAction(currentAction);

        hib3GrouploaderLog.addDeleteCount(1);
        GrouperDaemonUtils.stopProcessingIfJobPaused();
      }

      
      //###################################
      //## END ATTRIBUTE ACTION OVERALL
    }
  }

  /**
   * 
   * @param attributeDefName
   * @param hib3GrouploaderLog
   * @param grouperLoaderDb
   * @param attributeLoaderAttrSetQuery
   * @param jobMessage
   * @param jobStatus
   * @param totalCount
   * @param processedCount
   * @param theAttributeDef
   * @param attributeDefNamesByName
   * @param attributeDefNamesById 
   * @param attributeLoaderAttrsLike 
   */
  private static void helperSyncAttributeDefNameSets(final String attributeDefName,
      Hib3GrouperLoaderLog hib3GrouploaderLog, GrouperLoaderDb grouperLoaderDb,
      String attributeLoaderAttrSetQuery, final StringBuilder jobMessage,
      final String[] jobStatus, int[] totalCount, int[] processedCount,
      AttributeDef theAttributeDef, Map<String, AttributeDefName> attributeDefNamesByName,
      Map<String, AttributeDefName> attributeDefNamesById, String attributeLoaderAttrsLike) {
    //###################################
    //## QUERY FOR ATTRIBUTE DEF NAME SET
    if (!StringUtils.isBlank(attributeLoaderAttrSetQuery)) {
      
      GrouperLoaderResultset attributeDefNameSetResultset = new GrouperLoaderResultset(
          grouperLoaderDb, attributeLoaderAttrSetQuery, hib3GrouploaderLog.getJobName(), 
          hib3GrouploaderLog);
      Set<AttributeDefNameSet> existingAttributeDefNameSets = GrouperDAOFactory.getFactory()
        .getAttributeDefNameSet().findByDepthOneForAttributeDef(theAttributeDef.getId());
      
      Map<MultiKey, AttributeDefNameSet> attributeDefNameSetMap = new HashMap<MultiKey,AttributeDefNameSet>();
      
      //make a lookup map
      for (AttributeDefNameSet attributeDefNameSet : existingAttributeDefNameSets) {
        
        AttributeDefName ifHasAttributeDefName = attributeDefNamesById.get(attributeDefNameSet.getIfHasAttributeDefNameId());
        AttributeDefName thenHasAttributeDefName = attributeDefNamesById.get(attributeDefNameSet.getThenHasAttributeDefNameId());
        
        attributeDefNameSetMap.put(new MultiKey(ifHasAttributeDefName.getName(), 
            thenHasAttributeDefName.getName()), attributeDefNameSet);
        
      }
      
      int numberOfRows = attributeDefNameSetResultset.numberOfRows();
      hib3GrouploaderLog.addTotalCount(numberOfRows);

      if (LOG.isDebugEnabled()) {
        LOG.debug(attributeDefName + " syncing " + numberOfRows + " attributeDefNameSet rows");
      }
      
      int count = 0;
      //loop through new ones
      int numberOfAttributeDefNameSets = attributeDefNameSetResultset.numberOfRows();
      processedCount[0] += numberOfAttributeDefNameSets;
      
      for (int i=0; i<attributeDefNameSetResultset.numberOfRows(); i++) {
        
        String ifHasDefNameName = (String)attributeDefNameSetResultset.getCell(
            i, GrouperLoaderResultset.IF_HAS_ATTR_NAME_COL, true);
        
        String thenHasDefNameName = (String)attributeDefNameSetResultset.getCell(
            i, GrouperLoaderResultset.THEN_HAS_ATTR_NAME_COL, false);
        
        //see if ok
        MultiKey multiSetKey = new MultiKey(ifHasDefNameName, thenHasDefNameName);
        AttributeDefNameSet existingAttributeDefNameSet = attributeDefNameSetMap.get(multiSetKey);
        
        if (existingAttributeDefNameSet != null) {
          
          //if found we are in sync
          attributeDefNameSetMap.remove(multiSetKey);
          
        } else {
                      
          AttributeDefName ifHasAttributeDefName = attributeDefNamesByName.get(ifHasDefNameName);
          AttributeDefName thenHasAttributeDefName = attributeDefNamesByName.get(thenHasDefNameName);
          
          if (ifHasAttributeDefName == null || thenHasAttributeDefName == null) {

            
            StringBuilder error = new StringBuilder();
            
            if (ifHasAttributeDefName == null) {
              error.append(", Cant find ifHasAttrDefName: " + ifHasDefNameName + ", ");
            }
            if (thenHasAttributeDefName == null) {
              error.append(", Cant find thenHasAttrDefName: " + thenHasDefNameName + ", ");
            }
            
            LOG.error(error);
            //insert so we dont run out of space
            jobMessage.insert(0, error);
            hib3GrouploaderLog.setJobMessage(jobMessage.toString());
            hib3GrouploaderLog.setStatus(GrouperLoaderStatus.ERROR.name());
            hib3GrouploaderLog.store();
          } else {

            if (LOG.isDebugEnabled()) {
              LOG.debug(attributeDefName + " will insert " + ifHasDefNameName + " --> " + thenHasDefNameName
                  + ", " + count + " of " + numberOfAttributeDefNameSets + " attributeDefNameSets");
            }
            
            totalCount[0]++;
            
            //this is an insert
            ifHasAttributeDefName.getAttributeDefNameSetDelegate().addToAttributeDefNameSet(thenHasAttributeDefName);

            hib3GrouploaderLog.addInsertCount(1);
            GrouperDaemonUtils.stopProcessingIfJobPaused();
            
          }
          
                      
        }
        attributeDefNameSetResultset.remove(i);
        i--; //since we are removing a row, we need to decrement where we are...
        
        if (count != 0 && count % 500 == 0) {
          String logStatus = attributeDefName + " processed " + totalCount[0] 
            + " attributeDefNameSet records, finding new attributeDefNameSets to insert/remove, " + count 
            + " of " + numberOfAttributeDefNameSets + " attributeDefNameSets";
          LOG.info(logStatus);
          jobStatus[0] = logStatus;
          hib3GrouploaderLog.setJobMessage(jobStatus[0] + ", " + jobMessage);
          hib3GrouploaderLog.store();
        }

        count++;
        
        //###################################
        //## END ATTRIBUTE DEF NAME SET
      }
      
      
      //##########################
      if (!StringUtils.isBlank(attributeLoaderAttrsLike)) {
        //## Now we can remove ones in DB that shouldnt be there
        for (MultiKey current : GrouperUtil.nonNull(attributeDefNameSetMap).keySet()) {
          String ifHasDefNameName = (String)current.getKey(0);
          
          String thenHasDefNameName = (String)current.getKey(1);
            
          //make sure these are covered
          if (GrouperUtil.matchSqlString(attributeLoaderAttrsLike, ifHasDefNameName)
              && GrouperUtil.matchSqlString(attributeLoaderAttrsLike, thenHasDefNameName)) {
            
            if (LOG.isDebugEnabled()) {
              LOG.debug(attributeDefName + " will delete " + ifHasDefNameName + " --> " + thenHasDefNameName);
            }

            AttributeDefName ifHasAttributeDefName = attributeDefNamesByName.get(ifHasDefNameName);
            AttributeDefName thenHasAttributeDefName = attributeDefNamesByName.get(thenHasDefNameName);
            
            totalCount[0]--;
            
            ifHasAttributeDefName.getAttributeDefNameSetDelegate().removeFromAttributeDefNameSet(thenHasAttributeDefName);

            hib3GrouploaderLog.addDeleteCount(1);
            GrouperDaemonUtils.stopProcessingIfJobPaused();
          } else {
            
            if (LOG.isDebugEnabled()) {
              LOG.debug(attributeDefName + " will not delete " + ifHasDefNameName + " --> " + thenHasDefNameName 
                  + ", since one or both doesnt match sql like string: '" + attributeLoaderAttrsLike + "'");
            }

          }
          
        }
        
      }
      
    }
  }

  /**
   * 
   * @param attributeDefName
   * @param hib3GrouploaderLog
   * @param grouperLoaderDb
   * @param grouperSession
   * @param attributeLoaderAttrsLike
   * @param attributeLoaderAttrQuery
   * @param jobMessage
   * @param jobStatus
   * @param totalCount
   * @param processedCount
   * @param theAttributeDef
   * @param attributeDefNames
   * @param attributeDefNamesById
   * @param attributeDefNamesByName
   */
  private static void helperSyncAttributeDefNames(final String attributeDefName,
      Hib3GrouperLoaderLog hib3GrouploaderLog, GrouperLoaderDb grouperLoaderDb,
      final GrouperSession grouperSession, String attributeLoaderAttrsLike,
      String attributeLoaderAttrQuery, final StringBuilder jobMessage,
      final String[] jobStatus, int[] totalCount, int[] processedCount,
      AttributeDef theAttributeDef, Set<AttributeDefName> attributeDefNames,
      Map<String, AttributeDefName> attributeDefNamesById,
      Map<String, AttributeDefName> attributeDefNamesByName) {
    //#############################
    // SYNC ATTRIBUTE DEF NAMES
    if (!StringUtils.isBlank(attributeLoaderAttrQuery)) {

      //lets find all like attributeDefNames managed
      Set<AttributeDefName> attributeDefNamesLike = null;
      
      if (!StringUtils.isBlank(attributeLoaderAttrsLike)) {
        if (StringUtils.equals("%", attributeLoaderAttrsLike)) {
          attributeDefNamesLike = new HashSet<AttributeDefName>(attributeDefNames);
        } else {
          attributeDefNamesLike = GrouperDAOFactory.getFactory().getAttributeDefName()
            .findByAttributeDefLike(theAttributeDef.getId(), attributeLoaderAttrsLike);
        }
      }
      
      //###################################
      //## QUERY FOR ATTRIBUTE DEF NAMES FROM QUERY (NEW LIST)
      GrouperLoaderResultset attributeDefNameResultset = null;
      
      if (!StringUtils.isBlank(attributeLoaderAttrQuery)) {
        attributeDefNameResultset = new GrouperLoaderResultset(
            grouperLoaderDb, attributeLoaderAttrQuery, hib3GrouploaderLog.getJobName(), 
            hib3GrouploaderLog);
      }
      
      int numberOfRows = attributeDefNameResultset.numberOfRows();
      hib3GrouploaderLog.addTotalCount(numberOfRows);

      if (LOG.isDebugEnabled()) {
        LOG.debug(attributeDefName + " syncing " + numberOfRows + " attributeDefName rows");
      }
      
      int count = 0;
      //loop through new ones
      int numberOfAttributeDefNames = attributeDefNameResultset.numberOfRows();
      processedCount[0] += numberOfAttributeDefNames;
      
      for (int i=0; i<attributeDefNameResultset.numberOfRows(); i++) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        //the size changes as we iterate through...  so check again
        if (i >= attributeDefNameResultset.numberOfRows()) {
          break;
        }
        
        String name = (String)attributeDefNameResultset.getCell(
            i, GrouperLoaderResultset.ATTR_NAME_COL, true);
        
        String displayName = (String)attributeDefNameResultset.getCell(
            i, GrouperLoaderResultset.ATTR_DISPLAY_NAME_COL, false);
        
        String description = (String)attributeDefNameResultset.getCell(
            i, GrouperLoaderResultset.ATTR_DESCRIPTION_COL, false);
        
        //see if ok
        AttributeDefName existingAttributeDefName = attributeDefNamesByName.get(name);
        
        if (existingAttributeDefName != null) {
          
          boolean hasChange = false;
          
          if (!StringUtils.isBlank(displayName)) {
            
            //get extension
            String displayExtension = GrouperUtil.extensionFromName(displayName);
            if (!StringUtils.equals(displayExtension, existingAttributeDefName.getDisplayExtension())) {
              existingAttributeDefName.setDisplayExtensionDb(displayExtension);
              hasChange = true;
            }
            
          }
          if (!StringUtils.isBlank(description)) {
            
            if (!StringUtils.equals(description, existingAttributeDefName.getDescription())) {
              existingAttributeDefName.setDescription(description);
              hasChange = true;
            }
          }

          if (hasChange) {
            if (LOG.isDebugEnabled()) {
              LOG.debug(attributeDefName + " will update " + (existingAttributeDefName == null ? null : existingAttributeDefName.getName() )
                  + ", " + count + " of " + numberOfAttributeDefNames + " attributeDefNames");
            }
            existingAttributeDefName.store();
            hib3GrouploaderLog.addUpdateCount(1);
          }
          
          //manage the list to remove
          attributeDefNames.remove(existingAttributeDefName);
          if (attributeDefNamesLike != null) {
            attributeDefNamesLike.remove(existingAttributeDefName);
          }
          
        } else {
          
          if (LOG.isDebugEnabled()) {
            LOG.debug(attributeDefName + " will insert " + (existingAttributeDefName == null ? null : existingAttributeDefName.getName() )
                + ", " + count + " of " + numberOfAttributeDefNames + " attributeDefNames");
          }
          totalCount[0]++;
          //this is an insert
          AttributeDefName insertAttributeDefName = new AttributeDefNameSave(grouperSession, theAttributeDef).assignName(name)
            .assignDisplayName(displayName).assignDescription(description).assignCreateParentStemsIfNotExist(true).save();
          hib3GrouploaderLog.addInsertCount(1);
          
          //might need these for foreign keys later
          attributeDefNamesById.put(insertAttributeDefName.getId(), insertAttributeDefName);
          attributeDefNamesByName.put(insertAttributeDefName.getName(), insertAttributeDefName);
          
        }
        attributeDefNameResultset.remove(i);
        i--; //since we are removing a row, we need to decrement where we are...
        
        if (count != 0 && count % 500 == 0) {
          String logStatus = attributeDefName + " processed " + totalCount[0] 
            + " records, finding new attributeDefNames to update/remove, " + count 
            + " of " + numberOfAttributeDefNames + " attributeDefNames";
          LOG.info(logStatus);
          jobStatus[0] = logStatus;
          hib3GrouploaderLog.setJobMessage(jobStatus[0] + ", " + jobMessage);
          hib3GrouploaderLog.store();
        }

        count++;
      }
      
      //##########################
      //## Now we can remove ones in DB that shouldnt be there
      for (AttributeDefName current : GrouperUtil.nonNull(attributeDefNamesLike)) {
        GrouperDaemonUtils.stopProcessingIfJobPaused();

        if (LOG.isDebugEnabled()) {
          LOG.debug(attributeDefName + " will delete " + current.getName());
        }
        totalCount[0]--;
        current.delete();
        hib3GrouploaderLog.addDeleteCount(1);
      }
      
    }
  }

  /**
   * for all attribute jobs in this loader type, schedule them with quartz
   * @return changes made
   */
  public static int scheduleAttributeLoads() {
    
    return (int)GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {

      @Override
      public Object callback(GrouperSession grouperSession) throws GrouperSessionException {
        
    Set<String> jobNames = new HashSet<String>();

    int changesMade = 0;
    
    try {

      //lets see if there is configuration
      String attrRootStem = GrouperConfig.retrieveConfig().propertyValueString("grouper.attribute.rootStem");
      if (StringUtils.isBlank(attrRootStem)) {
        return changesMade;
      }
      
      AttributeDefName attributeDefName = AttributeDefNameFinder.findByName(
          GrouperCheckConfig.attributeLoaderStemName() + ":attributeLoader", false);
      
      //see if attributeDef
      if (attributeDefName == null) {
        return changesMade;
      }
      
      //lets get the attributeDefs which have this type
      Set<AttributeDef> attributeDefs = GrouperDAOFactory.getFactory().getAttributeAssign()
        .findAttributeDefsByAttributeDefNameId(attributeDefName.getId());

      for (AttributeDef attributeDef : attributeDefs) {
        
        String jobName = null;
        String attributeDefUuid = null;
        String grouperLoaderScheduleType = null;
        String grouperLoaderAndGroups = null;
        String grouperLoaderQuartzCron = null;
        Integer grouperLoaderIntervalSeconds = null;
        Integer grouperLoaderPriority = null;
        String grouperLoaderType = null;
        try {
          
          attributeDefUuid = attributeDef.getUuid();
          //lets get all attribute values
          grouperLoaderType = attributeDef.getAttributeValueDelegate().retrieveValueString(GrouperCheckConfig.attributeLoaderStemName() + ":" + GrouperLoader.ATTRIBUTE_LOADER_TYPE);
          
          GrouperLoaderType grouperLoaderTypeEnum = GrouperLoaderType.valueOfIgnoreCase(grouperLoaderType, true);
  
          jobName = grouperLoaderTypeEnum.name() + "__" + attributeDef.getName() + "__" + attributeDef.getUuid();
          jobNames.add(jobName);
          
          //get the real attributes
          grouperLoaderTypeEnum.attributeValueValidateRequiredAttrDef(attributeDef, GrouperLoader.ATTRIBUTE_LOADER_DB_NAME);
          grouperLoaderTypeEnum.attributeValueValidateRequiredAttrDef(attributeDef, GrouperLoader.ATTRIBUTE_LOADER_ATTR_QUERY);
          grouperLoaderTypeEnum.attributeValueValidateRequiredAttrDef(attributeDef, GrouperLoader.ATTRIBUTE_LOADER_ATTRS_LIKE);
          grouperLoaderTypeEnum.attributeValueValidateRequiredAttrDef(attributeDef, GrouperLoader.ATTRIBUTE_LOADER_ATTR_SET_QUERY);
          grouperLoaderTypeEnum.attributeValueValidateRequiredAttrDef(attributeDef, GrouperLoader.ATTRIBUTE_LOADER_ACTION_QUERY);
          grouperLoaderTypeEnum.attributeValueValidateRequiredAttrDef(attributeDef, GrouperLoader.ATTRIBUTE_LOADER_ACTION_SET_QUERY);
          grouperLoaderScheduleType = grouperLoaderTypeEnum.attributeValueValidateRequiredAttrDef(attributeDef, GrouperLoader.ATTRIBUTE_LOADER_SCHEDULE_TYPE);
          grouperLoaderQuartzCron = grouperLoaderTypeEnum.attributeValueValidateRequiredAttrDef(attributeDef, GrouperLoader.ATTRIBUTE_LOADER_QUARTZ_CRON);
          grouperLoaderIntervalSeconds = grouperLoaderTypeEnum.attributeValueValidateRequiredAttrDefInteger(attributeDef, GrouperLoader.ATTRIBUTE_LOADER_INTERVAL_SECONDS);
          grouperLoaderPriority = grouperLoaderTypeEnum.attributeValueValidateRequiredAttrDefInteger(attributeDef, GrouperLoader.ATTRIBUTE_LOADER_PRIORITY);
          
          if (scheduleJob(jobName, false, grouperLoaderScheduleType, grouperLoaderQuartzCron,
              grouperLoaderIntervalSeconds, grouperLoaderPriority)) {
            changesMade++;
          }
          
        } catch (Exception e) {
          String errorMessage = null;
          
          //dont fail on all if any fail
          try {
            errorMessage = "Could not schedule attributeDef: '" + attributeDef.getName() + "', '" + attributeDef.getUuid() + "'";
            LOG.error(errorMessage, e);
            errorMessage += "\n" + ExceptionUtils.getStackTrace(e);
          } catch (Exception e2) {
            errorMessage = "Could not schedule attributeDef.";
            //dont let error message mess us up
            LOG.error(errorMessage, e);
            LOG.error(e2);
            errorMessage += "\n" + ExceptionUtils.getStackTrace(e) + "\n" + ExceptionUtils.getStackTrace(e2);
          }
          try {
            //lets enter a log entry so it shows up as error in the db
            Hib3GrouperLoaderLog hib3GrouploaderLog = new Hib3GrouperLoaderLog();
            hib3GrouploaderLog.setGroupUuid(attributeDefUuid);
            hib3GrouploaderLog.setHost(GrouperUtil.hostname());
            hib3GrouploaderLog.setJobMessage(errorMessage);
            hib3GrouploaderLog.setJobName(jobName);
            hib3GrouploaderLog.setAndGroupNames(grouperLoaderAndGroups);
            hib3GrouploaderLog.setJobScheduleIntervalSeconds(grouperLoaderIntervalSeconds);
            hib3GrouploaderLog.setJobSchedulePriority(grouperLoaderPriority);
            hib3GrouploaderLog.setJobScheduleQuartzCron(grouperLoaderQuartzCron);
            hib3GrouploaderLog.setJobScheduleType(grouperLoaderScheduleType);
            hib3GrouploaderLog.setJobType(grouperLoaderType);
            hib3GrouploaderLog.setStatus(GrouperLoaderStatus.CONFIG_ERROR.name());
            hib3GrouploaderLog.store();
            
          } catch (Exception e2) {
            LOG.error("Problem logging to loader db log", e2);
          }
        }
        
        
      }
    } catch (Exception e) {
      throw new RuntimeException(e);
      }
    // check to see if anything should be unscheduled.
    try {
      Scheduler scheduler = GrouperLoader.schedulerFactory().getScheduler();

      for (JobKey jobKey : scheduler.getJobKeys(GroupMatcher.jobGroupEquals("DEFAULT"))) {
        
        String jobName = jobKey.getName();
        
        if ((jobName.startsWith(GrouperLoaderType.ATTR_SQL_SIMPLE.name() + "__")) && !jobNames.contains(jobName)) {
          try {
            String triggerName = "triggerFor_" + jobName;
            if (scheduler.unscheduleJob(TriggerKey.triggerKey(triggerName))) {
              changesMade++;
            }
          } catch (Exception e) {
            String errorMessage = "Could not unschedule job: '" + jobName + "'";
            LOG.error(errorMessage, e);
            errorMessage += "\n" + ExceptionUtils.getStackTrace(e);
            try {
              //lets enter a log entry so it shows up as error in the db
              Hib3GrouperLoaderLog hib3GrouploaderLog = new Hib3GrouperLoaderLog();
              hib3GrouploaderLog.setHost(GrouperUtil.hostname());
              hib3GrouploaderLog.setJobMessage(errorMessage);
              hib3GrouploaderLog.setJobName(jobName);
              hib3GrouploaderLog.setStatus(GrouperLoaderStatus.CONFIG_ERROR.name());
              hib3GrouploaderLog.store();
              
            } catch (Exception e2) {
              LOG.error("Problem logging to loader db log", e2);
            }
          }
        }
      }
    } catch (Exception e) {
      
      String errorMessage = "Could not query attribute jobs to see if any should be unscheduled.";
      LOG.error(errorMessage, e);
      errorMessage += "\n" + ExceptionUtils.getStackTrace(e);
      try {
        //lets enter a log entry so it shows up as error in the db
        Hib3GrouperLoaderLog hib3GrouploaderLog = new Hib3GrouperLoaderLog();
        hib3GrouploaderLog.setHost(GrouperUtil.hostname());
        hib3GrouploaderLog.setJobMessage(errorMessage);
        hib3GrouploaderLog.setStatus(GrouperLoaderStatus.CONFIG_ERROR.name());
        hib3GrouploaderLog.store();
        
      } catch (Exception e2) {
        LOG.error("Problem logging to loader db log", e2);
      }
    }
    return changesMade;

      }
    });

  }
  
  /**
   * @param attributeAssign
   * @param jobNames
   * @param logErrorsToDb
   * @return true if made change
   */
  public static boolean validateAndScheduleLdapLoad(AttributeAssign attributeAssign, Set<String> jobNames, boolean logErrorsToDb) {
    String jobName = null;
    String groupId = null;
    String grouperLoaderAndGroups = null;
    String grouperLoaderQuartzCron = null;
    Integer grouperLoaderPriority = null;
    String grouperLoaderType = null;
    String groupName = null;

    try {
      
      Group group = attributeAssign.getOwnerGroup();
      groupId = group.getId();
      
      //lets get all attribute values
      grouperLoaderType = attributeAssign.getAttributeValueDelegate().retrieveValueString(LoaderLdapUtils.grouperLoaderLdapTypeName());
      
      GrouperLoaderType grouperLoaderTypeEnum = GrouperLoaderType.valueOfIgnoreCase(grouperLoaderType, true);

      groupName = group.getName();
      jobName = grouperLoaderTypeEnum.name() + "__" + groupName + "__" + group.getUuid();
      
      if (jobNames != null) {
        jobNames.add(jobName);
      }
      
      //get the real attributes
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapFilterName());
      grouperLoaderQuartzCron = grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, LoaderLdapUtils.grouperLoaderLdapQuartzCronName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName,
          LoaderLdapUtils.grouperLoaderLdapServerIdName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapSubjectAttributeName());
      
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName,
          LoaderLdapUtils.grouperLoaderLdapAndGroupsName());
      grouperLoaderPriority = grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssignInteger(
          attributeAssign, groupName, LoaderLdapUtils.grouperLoaderLdapPriorityName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapSearchDnName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapSearchScopeName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapSourceIdName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapSubjectIdTypeName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapGroupAttributeName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapAttributeFilterExpressionName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapExtraAttributesName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapGroupNameExpressionName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapGroupDisplayNameExpressionName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapGroupDescriptionExpressionName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapSubjectExpressionName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapGroupTypesName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapReadersName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapAdminsName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapUpdatersName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapViewersName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapOptinsName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapOptoutsName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapGroupAttrReadersName());
      grouperLoaderTypeEnum.attributeValueValidateRequiredAttributeAssign(attributeAssign, groupName, 
          LoaderLdapUtils.grouperLoaderLdapGroupAttrUpdatersName());
      
      return scheduleJob(jobName, false, "CRON", grouperLoaderQuartzCron,
          null, grouperLoaderPriority);
      
    } catch (Exception e) {
      if (logErrorsToDb) {
        String errorMessage = null;
        
        //dont fail on all if any fail
        try {
          errorMessage = "Could not schedule group: '" + groupName + "', groupId: '" + groupId + "', attributeAssignId: " + attributeAssign.getId();
          LOG.error(errorMessage, e);
          errorMessage += "\n" + ExceptionUtils.getStackTrace(e);
        } catch (Exception e2) {
          errorMessage = "Could not schedule group.";
          //dont let error message mess us up
          LOG.error(errorMessage, e);
          LOG.error(e2);
          errorMessage += "\n" + ExceptionUtils.getStackTrace(e) + "\n" + ExceptionUtils.getStackTrace(e2);
        }
        try {
          //lets enter a log entry so it shows up as error in the db
          Hib3GrouperLoaderLog hib3GrouploaderLog = new Hib3GrouperLoaderLog();
          hib3GrouploaderLog.setGroupUuid(groupId);
          hib3GrouploaderLog.setHost(GrouperUtil.hostname());
          hib3GrouploaderLog.setJobMessage(errorMessage);
          hib3GrouploaderLog.setJobName(jobName);
          hib3GrouploaderLog.setAndGroupNames(grouperLoaderAndGroups);
          hib3GrouploaderLog.setJobSchedulePriority(grouperLoaderPriority);
          hib3GrouploaderLog.setJobScheduleQuartzCron(grouperLoaderQuartzCron);
          hib3GrouploaderLog.setJobScheduleType("CRON");
          hib3GrouploaderLog.setJobType(grouperLoaderType);
          hib3GrouploaderLog.setStatus(GrouperLoaderStatus.CONFIG_ERROR.name());
          hib3GrouploaderLog.store();
          
        } catch (Exception e2) {
          LOG.error("Problem logging to loader db log", e2);
        }
      } else {
        throw new RuntimeException(e);
      }
    }
    return false;
  }

  /**
   * for all ldap jobs in this loader type, schedule them with quartz
   * @return changes made
   */
  public static int scheduleLdapLoads() {
    
    return (int)GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {

      @Override
      public Object callback(GrouperSession grouperSession) throws GrouperSessionException {
    Set<String> jobNames = new HashSet<String>();

    int changesMade = 0;
    
    try {

      Set<AttributeAssign> attributeAssigns = retrieveLdapAttributeAssigns();

      if (GrouperUtil.isBlank(attributeAssigns)) {
        return changesMade;
      }
      
      for (AttributeAssign attributeAssign : attributeAssigns) {
        if (validateAndScheduleLdapLoad(attributeAssign, jobNames, true)) {
          changesMade++;
        }
      }
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
    
    // check to see if anything should be unscheduled.
    try {
      Scheduler scheduler = GrouperLoader.schedulerFactory().getScheduler();

      for (JobKey jobKey : scheduler.getJobKeys(GroupMatcher.jobGroupEquals("DEFAULT"))) {
        
        String jobName = jobKey.getName();
        
        if ((jobName.startsWith(GrouperLoaderType.LDAP_GROUP_LIST.name() + "__") ||
            jobName.startsWith(GrouperLoaderType.LDAP_GROUPS_FROM_ATTRIBUTES.name() + "__") ||
            jobName.startsWith(GrouperLoaderType.LDAP_SIMPLE + "__")) && !jobNames.contains(jobName)) {
          try {
            String triggerName = "triggerFor_" + jobName;
            if (scheduler.unscheduleJob(TriggerKey.triggerKey(triggerName))) {
              changesMade++;
            }
          } catch (Exception e) {
            String errorMessage = "Could not unschedule job: '" + jobName + "'";
            LOG.error(errorMessage, e);
            errorMessage += "\n" + ExceptionUtils.getStackTrace(e);
            try {
              //lets enter a log entry so it shows up as error in the db
              Hib3GrouperLoaderLog hib3GrouploaderLog = new Hib3GrouperLoaderLog();
              hib3GrouploaderLog.setHost(GrouperUtil.hostname());
              hib3GrouploaderLog.setJobMessage(errorMessage);
              hib3GrouploaderLog.setJobName(jobName);
              hib3GrouploaderLog.setStatus(GrouperLoaderStatus.CONFIG_ERROR.name());
              hib3GrouploaderLog.store();
              
            } catch (Exception e2) {
              LOG.error("Problem logging to loader db log", e2);
            }
          }
        }
      }
    } catch (Exception e) {
      
      String errorMessage = "Could not query ldap jobs to see if any should be unscheduled.";
      LOG.error(errorMessage, e);
      errorMessage += "\n" + ExceptionUtils.getStackTrace(e);
      try {
        //lets enter a log entry so it shows up as error in the db
        Hib3GrouperLoaderLog hib3GrouploaderLog = new Hib3GrouperLoaderLog();
        hib3GrouploaderLog.setHost(GrouperUtil.hostname());
        hib3GrouploaderLog.setJobMessage(errorMessage);
        hib3GrouploaderLog.setStatus(GrouperLoaderStatus.CONFIG_ERROR.name());
        hib3GrouploaderLog.store();
        
      } catch (Exception e2) {
        LOG.error("Problem logging to loader db log", e2);
      }
    }
    return changesMade;
  }

    });
    
  }

  public static Set<AttributeAssign> retrieveLdapAttributeAssigns() {
    //lets see if there is configuration
    String attrRootStem = GrouperConfig.retrieveConfig().propertyValueString("grouper.attribute.rootStem");
    if (StringUtils.isBlank(attrRootStem)) {
      return new HashSet<AttributeAssign>();
    }
    
    AttributeDefName attributeDefName = AttributeDefNameFinder.findByName(LoaderLdapUtils.grouperLoaderLdapName(), false);
    
    //see if attributeDef
    if (attributeDefName == null) {
      return new HashSet<AttributeAssign>();
    }
    
    //lets get the attribute assignments of load type
    Set<AttributeAssign> attributeAssigns = GrouperDAOFactory.getFactory().getAttributeAssign()
      .findGroupAttributeAssignments(null, null, GrouperUtil.toSet(attributeDefName.getId()), null, null, true, false);
    return attributeAssigns;
  }


  /**
   * @param jobName 
   * @param unschedule 
   * @param grouperLoaderScheduleType 
   * @param grouperLoaderQuartzCron 
   * @param grouperLoaderIntervalSeconds 
   * @param grouperLoaderPriority 
   * @throws SchedulerException 
   * @return true if made changes
   */
  static boolean scheduleJob(String jobName, boolean unschedule, String grouperLoaderScheduleType,
      String grouperLoaderQuartzCron, Integer grouperLoaderIntervalSeconds, 
      Integer grouperLoaderPriority) throws SchedulerException {
    
    //at this point we have all the attributes and we know the required ones are there, and logged when 
    //forbidden ones are there
    Scheduler scheduler = GrouperLoader.schedulerFactory().getScheduler();

    JobDetail jobDetail = JobBuilder.newJob(GrouperLoaderJob.class)
      .withIdentity(jobName)
      .build();
    
    if (StringUtils.isBlank(grouperLoaderScheduleType)) {
      boolean hasCron = !StringUtils.isBlank(grouperLoaderQuartzCron);
      boolean hasInterval = grouperLoaderIntervalSeconds != null;
      if (hasCron != hasInterval) {
        if (hasCron) {
          grouperLoaderScheduleType = GrouperLoaderScheduleType.CRON.name();
        }
        if (hasInterval) {
          grouperLoaderScheduleType = GrouperLoaderScheduleType.START_TO_START_INTERVAL.name();
        }
      }
    }
    
    //schedule this job based on the schedule type and params
    String triggerName = "triggerFor_" + jobName;
    
    GrouperLoaderScheduleType grouperLoaderScheduleTypeEnum = GrouperLoaderScheduleType
      .valueOfIgnoreCase(grouperLoaderScheduleType, true);
    
    Trigger trigger = grouperLoaderScheduleTypeEnum.createTrigger(
        triggerName,
        grouperLoaderPriority != null ? grouperLoaderPriority : Trigger.DEFAULT_PRIORITY,
        grouperLoaderQuartzCron, 
        grouperLoaderIntervalSeconds);
    
    if (LOG.isDebugEnabled() && trigger instanceof SimpleTrigger) {
      LOG.debug("Starting job " + jobName + " at " + ((SimpleTrigger)trigger).getStartTime());
    }
    
    boolean madeChanges = false;
    if (unschedule) {
      if (scheduler.unscheduleJob(TriggerKey.triggerKey(triggerName))) {
        madeChanges = true;
      }
    }
    madeChanges = GrouperLoader.scheduleJobIfNeeded(jobDetail, trigger) || madeChanges;

    return madeChanges;
  }
  
  /**
   * retrieve all loader groups from the db
   * @return the groups (will not return null, only the empty set if none)
   * @param grouperSession
   */
  @SuppressWarnings("unchecked")
  public static Set<Group> retrieveGroups(GrouperSession grouperSession) {
    try {
      //find all groups with the attribute with this type
//      Set<Group> groupSet = new GroupAttributeExactFilter(GrouperLoader.GROUPER_LOADER_TYPE, this.name(), 
//          StemFinder.findRootStem(grouperSession)).getResults(grouperSession);
//      return GrouperUtil.nonNull(groupSet);
      GroupType groupType = GroupTypeFinder.find("grouperLoader", false);
      if (groupType == null) {
        LOG.warn("Group type grouperLoader does not exist, so no loader jobs about groups will be scheduled");
        return new HashSet<Group>();
      }
      Set<Group> groupSet = GroupFinder.findAllByType(grouperSession, groupType);
      return groupSet;
    } catch (Exception e) {
      throw new RuntimeException("Problem with finding loader groups", e);
    }
  }

  /**
   * do a case-insensitive matching
   * 
   * @param string
   * @param exceptionOnNull will not allow null or blank entries
   * @return the enum or null or exception if not found
   */
  public static GrouperLoaderType valueOfIgnoreCase(String string, boolean exceptionOnNull) {
    return GrouperUtil.enumValueOfIgnoreCase(GrouperLoaderType.class, 
        string, exceptionOnNull);

  }

  /**
   * @param groupName
   * @param grouperSession
   * @param jobMessage
   * @param jobStatus
   * @param group
   * @param TOTAL_COUNT
   * @param HIB3_GROUPER_LOADER_LOG
   * @param numberOfRows
   * @param count
   * @param member
   */
  private static void syncOneMemberDeleteMemberLogic(final String groupName,
      final GrouperSession grouperSession, final StringBuilder jobMessage,
      final String[] jobStatus, final Group[] group, final int[] TOTAL_COUNT,
      final Hib3GrouperLoaderLog HIB3_GROUPER_LOADER_LOG, final int numberOfRows, final int[] count,
      final LoaderMemberWrapper member) {
    
    GrouperLoaderLogger.initializeThreadLocalMap("membershipManagement");



    try {
      
      GrouperLoaderLogger.addLogEntry("membershipManagement", "groupName", group[0].getName());

      boolean alreadyDeleted = false;
      
      Subject theSubject = member.findOrGetSubject();
      
      GrouperLoaderLogger.addLogEntry("membershipManagement", "subject", GrouperUtil.subjectToString(theSubject));
      GrouperLoaderLogger.addLogEntry("membershipManagement", "operation", "remove");

      if (GrouperLoader.isDryRun()) {
        alreadyDeleted = !group[0].hasMember(theSubject);
        synchronized (HIB3_GROUPER_LOADER_LOG) {
          GrouperLoader.dryRunWriteLine("Group: " + groupName + " delete " + GrouperUtil.subjectToString(theSubject));
        }
      } else {
        //go from subject since large lists might be removed from cache
        alreadyDeleted = !group[0].deleteMember(theSubject, false);
        LOG.debug("Group: " + groupName + " delete " + GrouperUtil.subjectToString(theSubject) + ", alreadyDeleted? " + alreadyDeleted);
      }

      GrouperLoaderLogger.addLogEntry("membershipManagement", "alreadyDeleted", alreadyDeleted);
      GrouperLoaderLogger.addLogEntry("membershipManagement", "success", true);

      if (LOG.isInfoEnabled() && (count[0] != 0 && count[0] % 200 == 0)) {
        LOG.info(groupName + " removing: " + count[0] + " of " + numberOfRows + " members");
      }

    } catch (RuntimeException e) {
      GrouperLoaderLogger.addLogEntry("membershipManagement", "success", false);
      GrouperLoaderLogger.addLogEntry("membershipManagement", "exception", ExceptionUtils.getStackTrace(e));
      GrouperUtil.injectInException(e, "Problem deleting member: " 
          + member + ", ");
      throw e;
    } finally {
      GrouperLoaderLogger.doTheLogging("membershipManagement");
    }
    synchronized (HIB3_GROUPER_LOADER_LOG) {
      count[0]++;
    
      if (TOTAL_COUNT[0] != 0 && TOTAL_COUNT[0] % 500 == 0) {
        String logStatus = groupName + " processed " + TOTAL_COUNT[0] + " records, deleting members, " + count[0] + " of " + numberOfRows + " subjects";
        LOG.info(logStatus);
        jobStatus[0] = logStatus;
        HIB3_GROUPER_LOADER_LOG.setJobMessage(jobStatus[0] + ", " + jobMessage);
        HIB3_GROUPER_LOADER_LOG.store();
        //refresh group so it doesnt time out
        group[0] = GroupFinder.findByUuid(grouperSession, group[0].getUuid(), true);
      }
      TOTAL_COUNT[0]++;
    }
  }

  /**
   * @param groupName
   * @param grouperSession
   * @param jobMessage
   * @param jobStatus
   * @param group
   * @param TOTAL_COUNT
   * @param HIB3_GROUPER_LOADER_LOG
   * @param numberOfRows
   * @param count
   * @param subject
   */
  private static void syncOneMemberAddMemberLogic(final String groupName,
      final GrouperSession grouperSession, final StringBuilder jobMessage,
      final String[] jobStatus, final Group[] group, final int[] TOTAL_COUNT,
      final Hib3GrouperLoaderLog HIB3_GROUPER_LOADER_LOG, final int numberOfRows,
      final int[] count, Subject subject) {
    

    GrouperLoaderLogger.initializeThreadLocalMap("membershipManagement");
    
    boolean alreadyAdded = false;
    try {
      GrouperLoaderLogger.addLogEntry("membershipManagement", "groupName", group[0].getName());
      GrouperLoaderLogger.addLogEntry("membershipManagement", "subject", GrouperUtil.subjectToString(subject));
      GrouperLoaderLogger.addLogEntry("membershipManagement", "operation", "add");
      
      if (GrouperLoader.isDryRun()) {
        alreadyAdded = !group[0].hasMember(subject);
        GrouperLoader.dryRunWriteLine("Group: " + groupName + " add " + GrouperUtil.subjectToString(subject));
      } else {
        alreadyAdded = !group[0].addMember(subject, false);
        LOG.debug("Group: " + groupName + " add " + GrouperUtil.subjectToString(subject) + ", alreadyAdded: " + alreadyAdded);
      }
      
      GrouperLoaderLogger.addLogEntry("membershipManagement", "success", true);

      if (LOG.isInfoEnabled() && (count[0] != 0 && count[0] % 200 == 0)) {
        LOG.info(groupName + " adding: " + count[0] + " of " + numberOfRows + " subjects"
            + (alreadyAdded ? ", [note: was already added... weird]" : ""));
      }
    } catch (RuntimeException e) {
      e.printStackTrace();
      GrouperLoaderLogger.addLogEntry("membershipManagement", "success", false);
      GrouperLoaderLogger.addLogEntry("membershipManagement", "exception", ExceptionUtils.getStackTrace(e));
      GrouperUtil.injectInException(e, "Problem with " 
          + GrouperUtil.subjectToString(subject) + ", ");
      throw e;
    } finally {
      if (alreadyAdded) {
        GrouperLoaderLogger.skipLogging("membershipManagement");
      } else {
        GrouperLoaderLogger.doTheLogging("membershipManagement");
      }
    }
    
    count[0]++;
    
    if (TOTAL_COUNT[0] != 0 && TOTAL_COUNT[0] % 500 == 0) {
      String logStatus = groupName + " processed " + TOTAL_COUNT[0] + " records, adding members, " + count[0] + " of " + numberOfRows + " subjects";
      LOG.info(logStatus);
      jobStatus[0] = logStatus;
      HIB3_GROUPER_LOADER_LOG.setJobMessage(jobStatus[0] + ", " + jobMessage);
      HIB3_GROUPER_LOADER_LOG.store();
      //refresh group so it doesnt time out
      group[0] = GroupFinder.findByUuid(grouperSession, group[0].getUuid(), true);
    }
    TOTAL_COUNT[0]++;
  }
  
}
