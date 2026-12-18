/**
 * Copyright 2022 Internet2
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apache.commons.logging.Log;

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.Membership;
import edu.internet2.middleware.grouper.app.loader.db.Hib3GrouperLoaderLog;
import edu.internet2.middleware.grouper.attr.assign.AttributeAssign;
import edu.internet2.middleware.grouper.audit.AuditEntry;
import edu.internet2.middleware.grouper.audit.AuditTypeBuiltin;
import edu.internet2.middleware.grouper.audit.AuditTypeIdentifier;
import edu.internet2.middleware.grouper.audit.GrouperEngineBuiltin;
import edu.internet2.middleware.grouper.externalSubjects.ExternalSubject;
import edu.internet2.middleware.grouper.group.GroupSet;
import edu.internet2.middleware.grouper.hibernate.AuditControl;
import edu.internet2.middleware.grouper.hibernate.GrouperContext;
import edu.internet2.middleware.grouper.hibernate.GrouperTransactionType;
import edu.internet2.middleware.grouper.hibernate.HibernateHandler;
import edu.internet2.middleware.grouper.hibernate.HibernateHandlerBean;
import edu.internet2.middleware.grouper.hibernate.HibernateSession;
import edu.internet2.middleware.grouper.hooks.logic.HookVeto;
import edu.internet2.middleware.grouper.internal.dao.GrouperDAOException;
import edu.internet2.middleware.grouper.membership.MembershipDateAudit;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.grouper.privs.AccessPrivilege;
import edu.internet2.middleware.grouper.privs.AttributeDefPrivilege;
import edu.internet2.middleware.grouper.privs.NamingPrivilege;
import edu.internet2.middleware.grouper.util.GrouperUtil;

/**
 * 
 */
public class GrouperDaemonEnabledDisabledCheck extends OtherJobBase {

  private static final Log LOG = GrouperUtil.getLog(GrouperDaemonEnabledDisabledCheck.class);
   
  private static long lastQuery = -1;
  
  private static Set<String> cachedMembershipIds = new HashSet<String>();
  private static Set<String> cachedAttributeAssignIds = new HashSet<String>();
  private static Set<String> cachedGroupIds = new HashSet<String>();
  
  @Override
  public OtherJobOutput run(OtherJobInput otherJobInput) {
    Hib3GrouperLoaderLog hib3GrouploaderLog = otherJobInput.getHib3GrouperLoaderLog();
    List<String> circularMembershipWarnings = new ArrayList<String>();
    int records = GrouperDaemonEnabledDisabledCheck.fixEnabledDisabled(circularMembershipWarnings);
    hib3GrouploaderLog.setUpdateCount(records);

    StringBuilder jobMessage = new StringBuilder("Ran enabled/disabled daemon, changed " + records + " records");
    if (circularMembershipWarnings.size() > 0) {
      hib3GrouploaderLog.setStatus(GrouperLoaderStatus.WARNING.name());
      jobMessage.append(", " + circularMembershipWarnings.size()
          + " memberships were not enabled since they would create a circular membership, remove them to clear this warning:");
      for (String circularMembershipWarning : circularMembershipWarnings) {
        jobMessage.append("\n").append(circularMembershipWarning);
      }
    }
    hib3GrouploaderLog.setJobMessage(jobMessage.toString());

    return null;
  }
  
  /**
   * @param hib3GrouploaderLog
   * @return number of updates
   */
  public synchronized static int fixEnabledDisabled() {
    return fixEnabledDisabled(null);
  }

  /**
   * @param circularMembershipWarnings if not null, a warning is added for each membership that was not enabled
   * since it would create a circular membership
   * @return number of updates
   */
  public synchronized static int fixEnabledDisabled(List<String> circularMembershipWarnings) {
    // label the audit entries written here with this daemon, not "Loader job".  The daemon JVM sets a
    // LOADER default context at startup that the job threads inherit, so swap it for this run and put
    // the previous one back after (job threads are reused)
    GrouperContext previousDefaultContext = GrouperContext.internal_retrieveDefaultContext();
    GrouperContext.createNewDefaultContext(GrouperEngineBuiltin.ENABLED_DISABLED, false, true);
    try {
      return fixEnabledDisabledHelper(circularMembershipWarnings);
    } finally {
      GrouperContext.internal_assignDefaultContext(previousDefaultContext);
    }
  }

  /**
   * @param circularMembershipWarnings if not null, a warning is added for each membership that was not enabled
   * since it would create a circular membership
   * @return number of updates
   */
  private static int fixEnabledDisabledHelper(List<String> circularMembershipWarnings) {
    int records = 0;
    
    if (System.currentTimeMillis() > lastQuery) {
      long queryTime = System.currentTimeMillis() + (1000L * GrouperLoaderConfig.retrieveConfig().propertyValueInt("otherJob.enabledDisabled.queryIntervalInSeconds", 3600));
      
      records += internal_groupsFixEnabledDisabled(queryTime);
      GrouperDaemonUtils.stopProcessingIfJobPaused();

      records += internal_membershipsFixEnabledDisabled(queryTime, circularMembershipWarnings);
      GrouperDaemonUtils.stopProcessingIfJobPaused();

      records += internal_attributeAssignsFixEnabledDisabled(queryTime);
      GrouperDaemonUtils.stopProcessingIfJobPaused();

      lastQuery = queryTime;
    } else {
      records += internal_groupsFixEnabledDisabledUsingCache();
      GrouperDaemonUtils.stopProcessingIfJobPaused();

      records += internal_membershipsFixEnabledDisabledUsingCache(circularMembershipWarnings);
      GrouperDaemonUtils.stopProcessingIfJobPaused();

      records += internal_attributeAssignsFixEnabledDisabledUsingCache();
      GrouperDaemonUtils.stopProcessingIfJobPaused();
    }

    // hopefully this is always quick anyways, if not need to adjust it
    records += ExternalSubject.internal_fixDisabled();

    return records;
  }
  
  /**
   * for testing
   */
  public static void internal_clearCache() {
    lastQuery = -1;
  }
  
  private static int internal_groupsFixEnabledDisabledUsingCache() {
    int updates = 0;
    
    if (LOG.isDebugEnabled()) {
      LOG.debug("Checking " + cachedGroupIds.size() + " cached groups.");
    }
    
    if (cachedGroupIds.size() > 0) {
      Set<Group> groups = GrouperDAOFactory.getFactory().getGroup().findByUuids(cachedGroupIds, false);
      for (Group group : groups) {
        boolean isEnabledUsingTimestamps = group.internal_isEnabledUsingTimestamps();
        
        if (isEnabledUsingTimestamps != group.isEnabled()) {
          group.setEnabled(isEnabledUsingTimestamps);
          group.store();
          updates++;
          cachedGroupIds.remove(group.getId());
          
          if (LOG.isDebugEnabled()) {
            LOG.debug("Updated group " + group.getId() + " with enabled=" + isEnabledUsingTimestamps);
          }
        }
      }
    }
    
    return updates;
  }
  
  private static int internal_attributeAssignsFixEnabledDisabledUsingCache() {
    int updates = 0;
    
    if (LOG.isDebugEnabled()) {
      LOG.debug("Checking " + cachedAttributeAssignIds.size() + " cached attribute assigns.");
    }
    
    if (cachedAttributeAssignIds.size() > 0) {
      Set<AttributeAssign> attributeAssigns = GrouperDAOFactory.getFactory().getAttributeAssign().findByIds(cachedAttributeAssignIds, null, false);
      for (AttributeAssign attributeAssign : attributeAssigns) {
        boolean isEnabledUsingTimestamps = attributeAssign.internal_isEnabledUsingTimestamps();
        
        if (isEnabledUsingTimestamps != attributeAssign.isEnabled()) {
          attributeAssign.setEnabled(isEnabledUsingTimestamps);
          GrouperDAOFactory.getFactory().getAttributeAssign().saveOrUpdate(attributeAssign);
          updates++;
          cachedAttributeAssignIds.remove(attributeAssign.getId());
          
          if (LOG.isDebugEnabled()) {
            LOG.debug("Updated attribute assign " + attributeAssign.getId() + " with enabled=" + isEnabledUsingTimestamps);
          }
        }
      }
    }
    
    return updates;
  }
  
  private static int internal_membershipsFixEnabledDisabledUsingCache(List<String> circularMembershipWarnings) {
    int updates = 0;
    
    if (LOG.isDebugEnabled()) {
      LOG.debug("Checking " + cachedMembershipIds.size() + " cached memberships.");
    }
    
    if (cachedMembershipIds.size() > 0) {
      Set<Membership> memberships = GrouperDAOFactory.getFactory().getMembership().findByImmediateUuids(cachedMembershipIds);
      for (Membership membership : memberships) {
        boolean isEnabledUsingTimestamps = membership.internal_isEnabledUsingTimestamps();
        
        if (isEnabledUsingTimestamps != membership.isEnabled()) {
          membership.setEnabled(isEnabledUsingTimestamps);
          if (!updateMembershipWithAuditingUnlessCircular(membership, circularMembershipWarnings)) {
            // leave it in the cache so it is checked (and warned about) again next run
            continue;
          }
          updates++;
          cachedMembershipIds.remove(membership.getImmediateMembershipId());
          
          if (LOG.isDebugEnabled()) {
            LOG.debug("Updated membership " + membership.getImmediateMembershipId() + " with enabled=" + isEnabledUsingTimestamps);
          }
        }
      }
    }
    
    return updates;
  }
  
  /**
   * fix enabled and disabled groups, and return the count of how many were fixed
   * @param queryTime
   * @return the number of records affected
   */
  public static int internal_groupsFixEnabledDisabled(long queryTime) {

    cachedGroupIds = new HashSet<String>();
    
    int updates = 0;
    Set<Group> groups = GrouperDAOFactory.getFactory().getGroup().findAllEnabledDisabledMismatch(queryTime);
    
    if (LOG.isDebugEnabled()) {
      LOG.debug("Found " + groups.size() + " groups with mismatch using query time: " + queryTime);
    }
    
    for (Group group : groups) {
      boolean isEnabledUsingTimestamps = group.internal_isEnabledUsingTimestamps();
      
      if (isEnabledUsingTimestamps != group.isEnabled()) {
        group.setEnabled(isEnabledUsingTimestamps);
        group.store();
        updates++;
        
        if (LOG.isDebugEnabled()) {
          LOG.debug("Updated group " + group.getId() + " with enabled=" + isEnabledUsingTimestamps);
        }
      } else {
        // cache to check later
        cachedGroupIds.add(group.getId());
      }
    }

    return updates;
  }
  

  /**
   * fix enabled and disabled attribute assigns, and return the count of how many were fixed
   * @param queryTime
   * @return the number of records affected
   */
  public static int internal_attributeAssignsFixEnabledDisabled(long queryTime) {
    cachedAttributeAssignIds = new HashSet<String>();
    
    int updates = 0;
    Set<AttributeAssign> attributeAssigns = GrouperDAOFactory.getFactory().getAttributeAssign().findAllEnabledDisabledMismatch(queryTime);
    
    if (LOG.isDebugEnabled()) {
      LOG.debug("Found " + attributeAssigns.size() + " attribute assigns with mismatch using query time: " + queryTime);
    }
    
    for (AttributeAssign attributeAssign : attributeAssigns) {
      boolean isEnabledUsingTimestamps = attributeAssign.internal_isEnabledUsingTimestamps();

      if (isEnabledUsingTimestamps != attributeAssign.isEnabled()) {
        attributeAssign.setEnabled(isEnabledUsingTimestamps);
        GrouperDAOFactory.getFactory().getAttributeAssign().saveOrUpdate(attributeAssign);
        updates++;
        
        if (LOG.isDebugEnabled()) {
          LOG.debug("Updated attribute assign " + attributeAssign.getId() + " with enabled=" + isEnabledUsingTimestamps);
        }
      } else {
        // cache to check later
        cachedAttributeAssignIds.add(attributeAssign.getId());
      }
    }
    
    return updates;
  }
  
  /**
   * fix enabled and disabled memberships, and return the count of how many were fixed
   * @param queryTime
   * @return the number of records affected
   */
  public static int internal_membershipsFixEnabledDisabled(long queryTime) {
    return internal_membershipsFixEnabledDisabled(queryTime, null);
  }

  /**
   * fix enabled and disabled memberships, and return the count of how many were fixed
   * @param queryTime
   * @param circularMembershipWarnings if not null, a warning is added for each membership that was not enabled
   * since it would create a circular membership
   * @return the number of records affected
   */
  public static int internal_membershipsFixEnabledDisabled(long queryTime, List<String> circularMembershipWarnings) {
    cachedMembershipIds = new HashSet<String>();
    
    int updates = 0;
    Set<Membership> memberships = GrouperDAOFactory.getFactory().getMembership().findAllEnabledDisabledMismatch(queryTime);
    
    if (LOG.isDebugEnabled()) {
      LOG.debug("Found " + memberships.size() + " memberships with mismatch using query time: " + queryTime);
    }
    
    for (Membership membership : memberships) {
      boolean isEnabledUsingTimestamps = membership.internal_isEnabledUsingTimestamps();
      
      if (isEnabledUsingTimestamps != membership.isEnabled()) {
        membership.setEnabled(isEnabledUsingTimestamps);
        if (!updateMembershipWithAuditingUnlessCircular(membership, circularMembershipWarnings)) {
          // cache it so it is checked (and warned about) again next run
          cachedMembershipIds.add(membership.getImmediateMembershipId());
          continue;
        }
        updates++;

        if (LOG.isDebugEnabled()) {
          LOG.debug("Updated membership " + membership.getImmediateMembershipId() + " with enabled=" + isEnabledUsingTimestamps);
        }
      } else {
        // cache to check later
        cachedMembershipIds.add(membership.getImmediateMembershipId());
      }
    }

    return updates;
  }
  
  /**
   * update the membership, unless enabling it would create a circular membership, in which case it stays disabled
   * @param membership
   * @param circularMembershipWarnings if not null, a warning is added if the membership would be circular
   * @return true if updated, false if not since it would create a circular membership
   */
  private static boolean updateMembershipWithAuditingUnlessCircular(Membership membership, List<String> circularMembershipWarnings) {
    try {
      updateMembershipWithAuditing(membership);
      return true;
    } catch (RuntimeException re) {
      HookVeto hookVeto = GroupSet.retrieveCircularMembershipVeto(re);
      if (hookVeto == null) {
        throw re;
      }
      String warning = "Membership " + membership.getImmediateMembershipId() + ": " + hookVeto.getReason();
      LOG.warn(warning);
      if (circularMembershipWarnings != null) {
        circularMembershipWarnings.add(warning);
      }
      return false;
    }
  }

  /**
   * start of the audit description: what the daemon did and why, e.g.
   * "Disabled membership by the enabled/disabled daemon, end date reached"
   * @param isEnabled true if the daemon enabled the membership, false if it disabled it
   * @param what e.g. "membership" or "privilege"
   * @param enabledTime enabled (start) time of the membership, or null
   * @param disabledTime disabled (end) time of the membership, or null
   * @return the description start
   */
  static String daemonAuditDescriptionPrefix(boolean isEnabled, String what, Timestamp enabledTime, Timestamp disabledTime) {
    long now = System.currentTimeMillis();
    String reason = "based on its start and end dates";
    if (isEnabled) {
      if (enabledTime != null && enabledTime.getTime() <= now) {
        reason = "start date reached";
      }
    } else if (disabledTime != null && disabledTime.getTime() <= now) {
      reason = "end date reached";
    } else if (enabledTime != null && enabledTime.getTime() > now) {
      reason = "start date is in the future";
    }
    return (isEnabled ? "Enabled " : "Disabled ") + what + " by the enabled/disabled daemon, " + reason;
  }

  private static void updateMembershipWithAuditing(Membership membership) {
    final boolean isEnabled = membership.isEnabled();
    final Timestamp enabledTime = membership.getEnabledTimeDb() == null ? null : new Timestamp(membership.getEnabledTimeDb());
    final Timestamp disabledTime = membership.getDisabledTimeDb() == null ? null : new Timestamp(membership.getDisabledTimeDb());
    final String timesDescription = MembershipDateAudit.timesDescription(enabledTime, disabledTime);
    
    HibernateSession.callbackHibernateSession(GrouperTransactionType.READ_WRITE_OR_USE_EXISTING, 
        AuditControl.WILL_AUDIT, new HibernateHandler() {
      public Object callback(HibernateHandlerBean hibernateHandlerBean) throws GrouperDAOException {
        GrouperDAOFactory.getFactory().getMembership().update(membership);
        
        if (membership.getField().isGroupListField() || membership.getField().isEntityListField()) {
          AuditTypeIdentifier auditTypeIdentifier = isEnabled ? AuditTypeBuiltin.MEMBERSHIP_GROUP_ADD : AuditTypeBuiltin.MEMBERSHIP_GROUP_DELETE;
          
          AuditEntry auditEntry = new AuditEntry(auditTypeIdentifier, 
              "id", membership.getUuid(), "fieldId", membership.getFieldId(),
                  "fieldName", membership.getField().getName(), "memberId",  membership.getMemberUuid(),
                  "membershipType", membership.getType(), 
                  "groupId", membership.getOwnerGroupId(), "groupName", membership.getOwnerGroup().getName());
          MembershipDateAudit.assignTimes(auditEntry, enabledTime, disabledTime);
          auditEntry.setDescription(daemonAuditDescriptionPrefix(isEnabled, "membership", enabledTime, disabledTime)
              + ": group: " + membership.getGroupName()
              + ", subject: " + membership.getMember().getSubjectSourceId() + "." + membership.getMemberSubjectId() + ", field: "
              + membership.getField().getName() + timesDescription);
          auditEntry.saveOrUpdate(true);

        } else if (membership.getField().isGroupAccessField()) {
          AuditTypeIdentifier auditTypeIdentifier = isEnabled ? AuditTypeBuiltin.PRIVILEGE_GROUP_ADD : AuditTypeBuiltin.PRIVILEGE_GROUP_DELETE;
          
          AuditEntry auditEntry = new AuditEntry(auditTypeIdentifier, 
              "privilegeType", "access",
                  "privilegeName", AccessPrivilege.listToPriv(membership.getField().getName()).getName(), "memberId",  membership.getMemberUuid(),
                  "groupId", membership.getOwnerGroupId(), "groupName", membership.getOwnerGroup().getName());
          
          auditEntry.setDescription(daemonAuditDescriptionPrefix(isEnabled, "privilege", enabledTime, disabledTime)
              + ": group: " + membership.getGroupName()
              + ", subject: " +  membership.getMember().getSubjectSourceId() + "." + membership.getMemberSubjectId() + ", privilege: "
              + AccessPrivilege.listToPriv(membership.getField().getName()).getName() + timesDescription);

          auditEntry.saveOrUpdate(true);

        } else if (membership.getField().isStemListField()) {
          AuditTypeIdentifier auditTypeIdentifier = isEnabled ? AuditTypeBuiltin.PRIVILEGE_STEM_ADD : AuditTypeBuiltin.PRIVILEGE_STEM_DELETE;
          
          AuditEntry auditEntry = new AuditEntry(auditTypeIdentifier, 
              "privilegeType", "naming",
                  "privilegeName", NamingPrivilege.listToPriv(membership.getField().getName()).getName(), "memberId",  membership.getMemberUuid(),
                  "stemId", membership.getOwnerStemId(), "stemName", membership.getOwnerStem().getName());
          
          auditEntry.setDescription(daemonAuditDescriptionPrefix(isEnabled, "privilege", enabledTime, disabledTime)
              + ": stem: " + membership.getOwnerStem().getName()
              + ", subject: " +  membership.getMember().getSubjectSourceId() + "." + membership.getMemberSubjectId() + ", privilege: "
              + NamingPrivilege.listToPriv(membership.getField().getName()).getName() + timesDescription);

          auditEntry.saveOrUpdate(true);
        } else if (membership.getField().isAttributeDefListField()) {
          AuditTypeIdentifier auditTypeIdentifier = isEnabled ? AuditTypeBuiltin.PRIVILEGE_ATTRIBUTE_DEF_ADD : AuditTypeBuiltin.PRIVILEGE_ATTRIBUTE_DEF_DELETE;
          
          AuditEntry auditEntry = new AuditEntry(auditTypeIdentifier, 
              "privilegeType", "attributeDef",
                  "privilegeName", AttributeDefPrivilege.listToPriv(membership.getField().getName()).getName(), "memberId",  membership.getMemberUuid(),
                  "attributeDefId", membership.getOwnerAttrDefId(), "attributeDefName", membership.getOwnerAttributeDef().getName());
          
          auditEntry.setDescription(daemonAuditDescriptionPrefix(isEnabled, "privilege", enabledTime, disabledTime)
              + ": attributeDef: " + membership.getOwnerAttributeDef().getName()
              + ", subject: " +  membership.getMember().getSubjectSourceId() + "." + membership.getMemberSubjectId() + ", privilege: "
              + AttributeDefPrivilege.listToPriv(membership.getField().getName()).getName() + timesDescription);

          auditEntry.saveOrUpdate(true);
        } else {
          LOG.error("Not expecting privilege: " + membership.getField());
        } 
        return null;
      }
    });
  }
}
