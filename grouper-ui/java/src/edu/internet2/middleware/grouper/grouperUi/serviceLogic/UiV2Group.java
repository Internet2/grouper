/*******************************************************************************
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
 ******************************************************************************/
package edu.internet2.middleware.grouper.grouperUi.serviceLogic;

import java.io.IOException;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.QuoteMode;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;

import edu.internet2.middleware.grouper.Composite;
import edu.internet2.middleware.grouper.CompositeFinder;
import edu.internet2.middleware.grouper.Field;
import edu.internet2.middleware.grouper.FieldFinder;
import edu.internet2.middleware.grouper.FieldType;
import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupCopy;
import edu.internet2.middleware.grouper.GroupFinder;
import edu.internet2.middleware.grouper.GroupMove;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.GrouperSourceAdapter;
import edu.internet2.middleware.grouper.Member;
import edu.internet2.middleware.grouper.MemberFinder;
import edu.internet2.middleware.grouper.Membership;
import edu.internet2.middleware.grouper.MembershipFinder;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.StemFinder;
import edu.internet2.middleware.grouper.SubjectFinder;
import edu.internet2.middleware.grouper.app.attestation.GrouperAttestationJob;
import edu.internet2.middleware.grouper.app.config.GrouperConfigurationModuleAttribute;
import edu.internet2.middleware.grouper.app.grouperTypes.GrouperObjectTypesAttributeValue;
import edu.internet2.middleware.grouper.app.grouperTypes.GrouperObjectTypesConfiguration;
import edu.internet2.middleware.grouper.app.loader.GrouperLoader;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderConfig;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderType;
import edu.internet2.middleware.grouper.app.loader.ldap.LoaderLdapUtils;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningAttributeValue;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningService;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningSettings;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningTarget;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.attr.AttributeDefName;
import edu.internet2.middleware.grouper.attr.assign.AttributeAssign;
import edu.internet2.middleware.grouper.attr.finder.AttributeAssignValueFinder;
import edu.internet2.middleware.grouper.attr.finder.AttributeAssignValueFinder.AttributeAssignValueFinderResult;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefFinder;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefNameFinder;
import edu.internet2.middleware.grouper.audit.AuditEntry;
import edu.internet2.middleware.grouper.audit.UserAuditQuery;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.cfg.dbConfig.ConfigItemFormElement;
import edu.internet2.middleware.grouper.cfg.dbConfig.GrouperConfigHibernate;
import edu.internet2.middleware.grouper.exception.GroupDeleteException;
import edu.internet2.middleware.grouper.exception.GroupNotFoundException;
import edu.internet2.middleware.grouper.exception.GrouperReferentialIntegrityException;
import edu.internet2.middleware.grouper.exception.GrouperSessionException;
import edu.internet2.middleware.grouper.exception.GrouperValidationException;
import edu.internet2.middleware.grouper.exception.InsufficientPrivilegeException;
import edu.internet2.middleware.grouper.group.TypeOfGroup;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiGroup;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiMembershipSubjectContainer;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiPITMembershipView;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiRuleDefinition;
import edu.internet2.middleware.grouper.grouperUi.beans.api.GuiSubject;
import edu.internet2.middleware.grouper.grouperUi.beans.api.objectTypes.GuiGrouperObjectTypesAttributeValue;
import edu.internet2.middleware.grouper.grouperUi.beans.api.provisioning.GuiGrouperProvisioningAttributeValue;
import edu.internet2.middleware.grouper.grouperUi.beans.dojo.DojoComboLogic;
import edu.internet2.middleware.grouper.grouperUi.beans.dojo.DojoComboQueryLogicBase;
import edu.internet2.middleware.grouper.grouperUi.beans.json.GuiPaging;
import edu.internet2.middleware.grouper.grouperUi.beans.json.GuiResponseJs;
import edu.internet2.middleware.grouper.grouperUi.beans.json.GuiScreenAction;
import edu.internet2.middleware.grouper.grouperUi.beans.json.GuiScreenAction.GuiMessageType;
import edu.internet2.middleware.grouper.grouperUi.beans.json.GuiSorting;
import edu.internet2.middleware.grouper.grouperUi.beans.preferences.UiV2Preference;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.GroupContainer;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.GuiGroupUserLifecyclePolicyEdit;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.GroupSummaryContainer;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.GroupSummaryRelatedGroups;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.GroupTypeForEdit;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.GrouperLoaderContainer;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.GrouperRequestContainer;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.GuiAuditEntry;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.GuiLoaderManagedGroup;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.RulesContainer;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.TextContainer;
import edu.internet2.middleware.grouper.hooks.examples.MembershipCannotAddSelfToGroupHook;
import edu.internet2.middleware.grouper.internal.dao.QueryOptions;
import edu.internet2.middleware.grouper.internal.dao.hib3.Hib3AttributeAssignDAO;
import edu.internet2.middleware.grouper.internal.util.GrouperUuid;
import edu.internet2.middleware.grouper.membership.MembershipResult;
import edu.internet2.middleware.grouper.membership.MembershipSubjectContainer;
import edu.internet2.middleware.grouper.membership.MembershipType;
import edu.internet2.middleware.grouper.misc.CompositeType;
import edu.internet2.middleware.grouper.misc.GrouperCheckConfig;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.grouper.misc.GrouperSessionHandler;
import edu.internet2.middleware.grouper.misc.SaveMode;
import edu.internet2.middleware.grouper.misc.SaveResultType;
import edu.internet2.middleware.grouper.pit.PITMembershipView;
import edu.internet2.middleware.grouper.privs.AccessPrivilege;
import edu.internet2.middleware.grouper.privs.AttributeDefPrivilege;
import edu.internet2.middleware.grouper.privs.NamingPrivilege;
import edu.internet2.middleware.grouper.privs.Privilege;
import edu.internet2.middleware.grouper.privs.PrivilegeHelper;
import edu.internet2.middleware.grouper.rules.RuleConfig;
import edu.internet2.middleware.grouper.rules.RuleDefinition;
import edu.internet2.middleware.grouper.rules.RuleEngine;
import edu.internet2.middleware.grouper.rules.RuleFinder;
import edu.internet2.middleware.grouper.rules.RulePattern;
import edu.internet2.middleware.grouper.rules.RuleService;
import edu.internet2.middleware.grouper.sqlCache.SqlCacheDependencyDao;
import edu.internet2.middleware.grouper.sqlCache.SqlCacheGroup;
import edu.internet2.middleware.grouper.sqlCache.SqlCacheGroupDao;
import edu.internet2.middleware.grouper.subj.GrouperSubject;
import edu.internet2.middleware.grouper.subj.SubjectBean;
import edu.internet2.middleware.grouper.subj.SubjectHelper;
import edu.internet2.middleware.grouper.subj.UnresolvableSubject;
import edu.internet2.middleware.grouper.ui.GrouperUiFilter;
import edu.internet2.middleware.grouper.ui.customizeUi.GroupViewLogicInput;
import edu.internet2.middleware.grouper.ui.customizeUi.JavaUiCustomizer;
import edu.internet2.middleware.grouper.ui.exceptions.ControllerDone;
import edu.internet2.middleware.grouper.ui.tags.GrouperPagingTag2;
import edu.internet2.middleware.grouper.ui.util.GrouperUiConfig;
import edu.internet2.middleware.grouper.ui.util.GrouperUiUserData;
import edu.internet2.middleware.grouper.ui.util.GrouperUiUtils;
import edu.internet2.middleware.grouper.ui.util.HttpContentType;
import edu.internet2.middleware.grouper.ui.util.ProgressBean;
import edu.internet2.middleware.grouper.userData.GrouperUserDataApi;
import edu.internet2.middleware.grouper.userLifecycle.UserLifecycleService;
import edu.internet2.middleware.grouper.util.GrouperCallable;
import edu.internet2.middleware.grouper.util.GrouperFuture;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.collections.MultiKey;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.grouperClient.util.ExpirableCache;
import edu.internet2.middleware.subject.Source;
import edu.internet2.middleware.subject.Subject;
import edu.internet2.middleware.subject.SubjectNotUniqueException;
import edu.internet2.middleware.subject.provider.SourceManager;

/**
 * operations in the group screen
 * @author mchyzer
 *
 */
public class UiV2Group {

  /**
   * Used for chart data in the audit log membership history graphs
   * @param date the date buckets, evenly divided from start time and end time
   * @param direct counts of direct member adds in each date slice
   * @param indirect counts of indirect member adds in each date slice
   */
  public record ChartTimelineData(List<Long> date, List<Integer> direct, List<Integer> indirect) {}

  /**
   * results from retrieving results
   *
   */
  public static class RetrieveGroupHelperResult {
  
    /**
     * group
     */
    private Group group;
  
    /**
     * group
     * @return group
     */
    public Group getGroup() {
      return this.group;
    }
  
    /**
     * group
     * @param group1
     */
    public void setGroup(Group group1) {
      this.group = group1;
    }
    
    /**
     * if added error to screen
     */
    private boolean addedError;
  
    /**
     * if added error to screen
     * @return if error
     */
    public boolean isAddedError() {
      return this.addedError;
    }
  
    /**
     * if added error to screen
     * @param addedError1
     */
    public void setAddedError(boolean addedError1) {
      this.addedError = addedError1;
    }
  }

  
  /**
   * view this groups privileges inherited from folders
   * @param request
   * @param response
   */
  public void thisGroupMembersPrivilegesInheritedFromFolders(HttpServletRequest request, HttpServletResponse response) {
    //TODO 
    
  }
  
  /**
   * view this groups privileges inherited from folders
   * @param request
   * @param response
   */
  public void thisGroupsPrivilegesInheritedFromFolders(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();
      
      if (group == null) {
        return;
      }
  
      if (!GrouperRequestContainer.retrieveFromRequestOrCreate().getGroupContainer().isCanReadPrivilegeInheritance()) {
        throw new RuntimeException("Not allowed to read privilege inheritance! " + GrouperUtil.subjectToString(loggedInSubject));
      }

      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

      RulesContainer rulesContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getRulesContainer();
      
      Set<GuiRuleDefinition> guiRuleDefinitions = new TreeSet<GuiRuleDefinition>();
      {
        Set<RuleDefinition> groupRuleDefinitions  = RuleFinder.findGroupPrivilegeInheritRules(group.getParentStem());
        for (RuleDefinition ruleDefinition : GrouperUtil.nonNull(groupRuleDefinitions)) {
          GuiRuleDefinition guiRuleDefinition = new GuiRuleDefinition(ruleDefinition);
          if (guiRuleDefinition.getOwnerGuiStem() != null) {
            guiRuleDefinitions.add(guiRuleDefinition);
          }
        }
      }
      
      for (GuiRuleDefinition guiRuleDefinition : guiRuleDefinitions) {
        if (StringUtils.equals(group.getParentStem().getUuid(), guiRuleDefinition.getOwnerGuiStem().getStem().getUuid())) {
          guiRuleDefinition.setDirect(true);
        }
      }
      rulesContainer.setGuiRuleDefinitions(guiRuleDefinitions);

      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/group/thisGroupsPrivilegesInheritedFromFolders.jsp"));

    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
  }

  
  /**
   * view group
   * @param request
   * @param response
   */
  public void viewGroup(HttpServletRequest request, HttpServletResponse response) {
    
    // see if we are defaulting to the summary tab
    boolean defaultToSummaryTab = GrouperUiConfig.retrieveConfig().propertyValueBoolean("uiV2.group.viewGroupDefaultToSummaryTab", true);
    
    if (defaultToSummaryTab) {
      viewGroupSummary(request, response);
    } else {
      viewGroupMembers(request, response);
    }
    
  }

 
  /**
   * view group
   * @param request
   * @param response
   */
  public void viewGroupSummary(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();
      
      if (group == null) {
        return;
      }

      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
      
      // if the user has customized something
      GroupViewLogicInput groupViewLogicInput = new GroupViewLogicInput(request, response);
      //add the group
      groupViewLogicInput.setGroup(group);
      JavaUiCustomizer.retrieveInstance().groupViewLogic(groupViewLogicInput);
      
      if (group.getTypeOfGroup() == TypeOfGroup.entity) {
        guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Subject.viewSubject&sourceId=grouperEntities&subjectId=" + group.getId() + "')"));
        return;
      }
      
      if (retrieveGroupHelper(request, AccessPrivilege.UPDATE, false).getGroup() != null) {
        UiV2Attestation.setupAttestation(group);            
      }
      
      boolean isAdmin = group.canHavePrivilege(loggedInSubject, AccessPrivilege.ADMIN.getName(), false);
      boolean isRead = group.canHavePrivilege(loggedInSubject, AccessPrivilege.READ.getName(), false);

      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/group/viewGroup.jsp"));

      if (GrouperUiUtils.isMenuRefreshOnView()) {
        guiResponseJs.addAction(GuiScreenAction.newScript("openFolderTreePathToObject(" + GrouperUiUtils.pathArrayToCurrentObject(grouperSession, group) + ")"));
      }
      
      GroupSummaryContainer groupSummaryContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getGroupSummaryContainer();
      
      //types section
      {
        List<GrouperObjectTypesAttributeValue> attributeValuesForGroup = GrouperObjectTypesConfiguration.getGrouperObjectTypesAttributeValues(group);
        GuiGrouperObjectTypesAttributeValue.convertFromGrouperObjectTypesAttributeValues(attributeValuesForGroup);
        GrouperRequestContainer.retrieveFromRequestOrCreate().getObjectTypeContainer().setGuiConfiguredGrouperObjectTypesAttributeValues(GuiGrouperObjectTypesAttributeValue.convertFromGrouperObjectTypesAttributeValues(attributeValuesForGroup));
      }
      
      //memberships section
      {
        if (isRead) {
          
          // set can read
          groupSummaryContainer.setCanRead(true);
          
          SqlCacheGroup sqlCacheGroup = SqlCacheGroupDao.retrieveByGroupInternalIdFieldInternalId(group.getInternalId(), Group.getDefaultList().getInternalId(), null);
          groupSummaryContainer.setTotalMembersCount((int)(sqlCacheGroup == null ? 0 : sqlCacheGroup.getMembershipSize()));
        }
      }
      
      
      //Loader section
      {
        // nothing to do
      }
      
      //ABAC scripted section
      {
        if (isAdmin) {
          int countGroupUsage = SqlCacheDependencyDao.countGroupUsageInOtherAbacs(group);
          // security: list and count only the dependent ABAC groups the user can VIEW (ADMIN on this
          // group does not authorize seeing the names of other groups whose scripts use it)
          Set<Group> groups = null;
          if (countGroupUsage > 0 && !GroupSummaryRelatedGroups.canViewAllGroups(loggedInSubject)) {
            groups = GroupSummaryRelatedGroups.viewableGroups(SqlCacheDependencyDao.retrieveGroupIdsForDependentGroupUsage(group));
            countGroupUsage = groups.size();
          }
          groupSummaryContainer.setAbacScriptedGroupDependenciesCount(countGroupUsage);
          if (countGroupUsage > 0 && countGroupUsage <= 5) {

            if (groups == null) {
              groups = GroupSummaryRelatedGroups.viewableGroups(SqlCacheDependencyDao.retrieveGroupIdsForDependentGroupUsage(group));
            }
            if (GrouperUtil.length(groups) > 0) {
              Set<GuiGroup> guiAbacScriptedGroupDependencies = GuiGroup.convertFromGroups(groups);
              groupSummaryContainer.setAbacScriptedGroupDependencies(guiAbacScriptedGroupDependencies);
            }
          }
        }
      }
      
      //composite section
      {
        if (isAdmin) {
          Composite composite = group.getComposite(false);
          if (composite != null) {
            groupSummaryContainer.setComposite(true);
            // the user can be ADMIN on the composite owner and still not have VIEW on a factor group.
            // Composite.getLeftGroup()/getRightGroup() throw GroupNotFoundException in that case, so
            // catch it here and let the screen say the factors cannot be viewed instead of blowing up
            // the whole summary tab
            try {
              Group leftGroup = composite.getLeftGroup();
              GuiGroup guiLeftGroup = new GuiGroup(leftGroup);
              groupSummaryContainer.setCompositeLeftGroup(guiLeftGroup);
              Group rightGroup = composite.getRightGroup();
              GuiGroup guiRightGroup = new GuiGroup(rightGroup);
              groupSummaryContainer.setCompositeRightGroup(guiRightGroup);
              CompositeType compositeType = composite.getType();
              groupSummaryContainer.setCompositeType(compositeType);
            } catch (GroupNotFoundException gnfe) {
              groupSummaryContainer.setCompositeFactorsNotViewable(true);
            }
          }

          //get the composites
          Set<Composite> composites = CompositeFinder.findAsFactor(group);
          groupSummaryContainer.setCompositeSize(composites.size());
          //if composites size is less than 5, then show the factors otherwise just show the count
          if (composites.size() < 5) {
            Set<GuiGroup> compositeOwners = new HashSet<GuiGroup>();
            for (Composite composie: composites) {
              // note: CompositeFinder.findAsFactor() already filters to composites whose owner
              // this session can view, so getOwnerGroup() will not throw here
              compositeOwners.add(new GuiGroup(composie.getOwnerGroup()));
            }
            groupSummaryContainer.setComposites(compositeOwners);
          }
        }
      }
      
      //attestation section
      {
        if (group.canHavePrivilege(loggedInSubject, AccessPrivilege.UPDATE.getName(), false)) {
          
          final Group GROUP = group;
          
          GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {
            
            @Override
            public Object callback(GrouperSession grouperSession) throws GrouperSessionException {

              try {            
                
                GROUP.getAttributeDelegate().assertCanReadAttributeDefName(GrouperAttestationJob.retrieveAttributeDefNameValueDef());
                AttributeAssign attributeAssign = GROUP.getAttributeDelegate().retrieveAssignment(null, 
                    GrouperAttestationJob.retrieveAttributeDefNameValueDef(), true, false);
                
                if (attributeAssign != null) {
                  //attestation configured
                  groupSummaryContainer.setAttestation(true);
                  
                  AttributeDefName attributeDefNameDateCertified = GrouperAttestationJob.retrieveAttributeDefNameDateCertified();
                  String attestationDateCertified = attributeAssign.getAttributeValueDelegate().retrieveValueString(attributeDefNameDateCertified.getName());
                  groupSummaryContainer.setAttestationDateCertified(attestationDateCertified);
                } 
              } catch (Exception e) {
                LOG.debug("error with attestation for group: " + GROUP.getName(), e);
              }

              return null;
            }
          });
          
        }
        
      }
      
      //rules section
      {
        if (isRead) {
          
          final Group GROUP = group;
          
          GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {
            
            @Override
            public Object callback(GrouperSession grouperSession) throws GrouperSessionException {

              try {            
                
                AttributeDefName attributeDefName = AttributeDefNameFinder.findByName(GrouperConfig.retrieveConfig().propertyValueString("grouper.rootStemForBuiltinObjects", "etc") + ":attribute:rules:rule", false);
                if (attributeDefName != null) {
                  Set<AttributeAssign> ruleAssignments = GROUP.getAttributeDelegate().retrieveAssignments(attributeDefName);
                  if (GrouperUtil.length(ruleAssignments) > 0 ) {
                    groupSummaryContainer.setRulesCount(ruleAssignments.size());
                  }
                }
                
                //now show how many other groups/folders reference this group in a rule
                Set<RuleDefinition> ruleDefinitions = RuleFinder.retrieveRuleDefinitionsForGrouperObject(GROUP);
                if (GrouperUtil.length(ruleDefinitions) > 0) {          
                  groupSummaryContainer.setRulesCountWhereGroupIsUsed(ruleDefinitions.size());
                }
              } catch (Exception e) {
                LOG.debug("error with rules for group: " + GROUP.getName(), e);
              }

              return null;
            }
          });

        }
      }
            
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#groupFilterResultsId", 
          "/WEB-INF/grouperUi2/group/groupSummary.jsp"));
      
      guiResponseJs.addAction(GuiScreenAction.newScript("guiStripeTable('#groupDetailsTableId');"));

    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
  }
  
  /**
   * view group
   * @param request
   * @param response
   */
  public void viewGroupMembers(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();
      
      if (group == null) {
        return;
      }

      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
      
      if (group.getTypeOfGroup() == TypeOfGroup.entity) {
        guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Subject.viewSubject&sourceId=grouperEntities&subjectId=" + group.getId() + "')"));
        return;
      }
      
      if (retrieveGroupHelper(request, AccessPrivilege.UPDATE, false).getGroup() != null) {
        UiV2Attestation.setupAttestation(group);            
      }

      //load the per-user UI preference into the container BEFORE rendering viewGroupMembers.jsp,
      //so the membership-type dropdown and the lead description reflect the saved pref on navigation.
      //GuiScreenAction.newInnerHtmlFromJsp renders the JSP to a string at addAction-call time, so the
      //container must be populated by this point. filterHelper re-loads it for the other render paths.
      UiV2Preference uiV2Preference = GrouperUserDataApi.preferences(
          GrouperUiUserData.grouperUiGroupNameForUserData(),
          loggedInSubject, UiV2Preference.class);
      boolean defaultDirect = uiV2Preference != null
          && Boolean.TRUE.equals(uiV2Preference.getGroupMembersDefaultDirect());
      GrouperRequestContainer.retrieveFromRequestOrCreate().getGroupContainer()
          .setGroupMembersDefaultDirect(defaultDirect);

      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/group/viewGroupMembers.jsp"));

      if (GrouperUiUtils.isMenuRefreshOnView()) {
        guiResponseJs.addAction(GuiScreenAction.newScript("openFolderTreePathToObject(" + GrouperUiUtils.pathArrayToCurrentObject(grouperSession, group) + ")"));
      }

      if (GrouperRequestContainer.retrieveFromRequestOrCreate().getGroupContainer().isCanRead()) {
        filterHelper(request, response, group);
      }
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
  }

  /**
   * the filter button was pressed, or paging or sorting or something
   * @param request
   * @param response
   */
  public void filter(HttpServletRequest request, HttpServletResponse response) {
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
        
    GrouperSession grouperSession = null;
    
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
  
      Group group = retrieveGroupHelper(request, AccessPrivilege.READ).getGroup();
      
      if (group == null) {
        return;
      }
  
      filterHelper(request, response, group);
      
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
  }

  /**
   * the filter button was pressed, or paging or sorting, or view Group or something
   * @param request
   * @param response
   */
  public void removeMemberForThisGroupsMemberships(HttpServletRequest request, HttpServletResponse response) {
  
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
  
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
      final Group group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();
  
      if (group == null) {
        return;
      }

      String ownerGroupId = request.getParameter("ownerGroupId");
      
      Group ownerGroup = GroupFinder.findByUuid(grouperSession, ownerGroupId, false);

      //not sure why this would happen
      if (ownerGroup == null) {
        
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("groupDeleteMemberCantFindOwnerGroup")));
        
      } else {
      
        boolean madeChanges = ownerGroup.deleteMember(group.toSubject(), false);
        
        if (madeChanges) {
    
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
              TextContainer.retrieveFromRequest().getText().get("groupDeleteFromOwnerSuccess")));
              
        } else {
          
          //not sure why this would happen (race condition?)
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.info, 
              TextContainer.retrieveFromRequest().getText().get("groupDeleteFromOwnerNoChangesSuccess")));
    
        }
      }
      
      filterThisGroupsMembershipsHelper(request, response, group);

      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, group);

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
   * the remove from groups button was pressed
   * @param request
   * @param response
   */
  public void removeMembersForThisGroupsMemberships(HttpServletRequest request, HttpServletResponse response) {
  
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
  
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
      final Group group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();
  
      if (group == null) {
        return;
      }

      Set<String> membershipsIds = new HashSet<String>();
      
      for (int i=0;i<1000;i++) {
        String membershipId = request.getParameter("membershipRow_" + i + "[]");
        if (!StringUtils.isBlank(membershipId)) {
          membershipsIds.add(membershipId);
        }
      }

      if (membershipsIds.size() == 0) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("thisGroupsMembershipsRemoveNoGroupsSelects")));
        return;
      }
      int successes = 0;
      int failures = 0;
      
      Subject groupSubject = group.toSubject();
      for (String membershipId : membershipsIds) {
        try {
          Membership membership = new MembershipFinder().addMembershipId(membershipId).findMembership(false);
          
          if (membership == null) {
            continue;
          }
          Group ownerGroup = membership.getOwnerGroup();
          //dont worry about if no change, thats a success
          ownerGroup.deleteMember(groupSubject, false);
          successes++;
        } catch (Exception e) {
          LOG.warn("Error with membership: " + membershipId + ", user: " + loggedInSubject, e);
          failures++;
        }
      }

      GrouperRequestContainer.retrieveFromRequestOrCreate().getGroupContainer().setSuccessCount(successes);
      GrouperRequestContainer.retrieveFromRequestOrCreate().getGroupContainer().setFailureCount(failures);

      if (failures > 0) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("groupDeleteFromOwnerErrors")));
      } else {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
            TextContainer.retrieveFromRequest().getText().get("groupDeleteFromOwnerSuccesses")));
      }
      
      filterThisGroupsMembershipsHelper(request, response, group);

      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, group);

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
   * remove one member from the group
   * @param request
   * @param response
   */
  public void removeMember(HttpServletRequest request, HttpServletResponse response) {
  
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
  
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
      final Group group = retrieveGroupHelper(request, AccessPrivilege.UPDATE).getGroup();
  
      if (group == null) {
        return;
      }

      String memberId = request.getParameter("memberId");
      
      Member member = MemberFinder.findByUuid(grouperSession, memberId, false);

      //not sure why this would happen
      if (member == null) {
        
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("groupDeleteMemberCantFindMember")));
        
      } else {
      
        boolean madeChanges = group.deleteMember(member, false);
        
        if (madeChanges) {
          boolean membershipsMayPropagate = GrouperUtil.checkIfMembershipsMayPropagate(Collections.singleton(group));

          if (membershipsMayPropagate) {
            guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
                TextContainer.retrieveFromRequest().getText().get("groupDeleteMemberSuccessButPropagating")));
          } else {
            guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
                TextContainer.retrieveFromRequest().getText().get("groupDeleteMemberSuccess")));
          }
          
          GrouperLoaderContainer grouperLoaderContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getGrouperLoaderContainer();
          if (grouperLoaderContainer.isLoaderGroup()) {
            guiResponseJs.addAction(GuiScreenAction.newMessageAppend(GuiMessageType.info, 
                TextContainer.retrieveFromRequest().getText().get("loaderGroupDirectMembershipAddRemoveWarning")));
          }
              
        } else {
          
          //not sure why this would happen (race condition?)
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.info, 
              TextContainer.retrieveFromRequest().getText().get("groupDeleteMemberNoChangesSuccess")));
    
        }
      }
      
      filterHelper(request, response, group);

      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, group);

      GrouperUserDataApi.recentlyUsedMemberAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, member);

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
   * the filter button was pressed, or paging or sorting, or view Group or something
   * @param request
   * @param response
   * @param group
   */
  private void filterHelper(HttpServletRequest request, HttpServletResponse response, Group group) {
    
    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
    
    String filterText = request.getParameter("filterText");
    String membershipEnabledDisabledOptions = request.getParameter("membershipEnabledDisabledOptions");
    String membershipPITOptions = request.getParameter("membershipPITOptions");
    String membershipPITToDate = request.getParameter("membershipPITToDate");
    String membershipPITFromDate = request.getParameter("membershipPITFromDate");
    String membershipCustomCompositeOptions = request.getParameter("membershipCustomCompositeOptions");
    String membershipSubjectSourceId = request.getParameter("membershipSubjectSourceId");
    GroupContainer groupContainer = grouperRequestContainer.getGroupContainer();

    //load per-user UI preference so the membership-type dropdown, lead description, and the
    //default-to-direct filter behavior all reflect the saved state on every render path.
    //The preference itself is edited on the dedicated My preferences page (UiV2Main.myPreferences),
    //not from this filter form.
    Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    UiV2Preference uiV2Preference = GrouperUserDataApi.preferences(
        GrouperUiUserData.grouperUiGroupNameForUserData(),
        loggedInSubject, UiV2Preference.class);
    boolean defaultDirect = uiV2Preference != null
        && Boolean.TRUE.equals(uiV2Preference.getGroupMembersDefaultDirect());
    groupContainer.setGroupMembersDefaultDirect(defaultDirect);

    if (LOG.isDebugEnabled()) {
      LOG.debug("filterHelper loaded groupMembersDefaultDirect=" + defaultDirect
          + " for subject=" + GrouperUtil.subjectToString(loggedInSubject));
    }
    
    //if filtering by subjects that have a certain type
    String membershipTypeString = request.getParameter("membershipType");
    MembershipType membershipType = null;
    if (!StringUtils.isBlank(membershipTypeString)) {
      membershipType = MembershipType.valueOfIgnoreCase(membershipTypeString, true);
    } else if (membershipTypeString == null && groupContainer.isGroupMembersDefaultDirect()) {
      //no membershipType param submitted (initial load) and per-user pref is set: default to direct only
      membershipType = MembershipType.IMMEDIATE;
    }

    GuiPaging guiPaging = groupContainer.getGuiPaging();
    QueryOptions queryOptions = new QueryOptions();

    GrouperPagingTag2.processRequest(request, guiPaging, queryOptions);

    MembershipFinder membershipFinder = new MembershipFinder()
      .addGroupId(group.getId()).assignCheckSecurity(true)
      .assignHasFieldForMember(true)
      .assignQueryOptionsForMember(queryOptions)
      .assignSplitScopeForMember(true);
    
    if (!StringUtils.isBlank(filterText)) {
      membershipFinder.assignScopeForMember(filterText);
    }
    
    if (!StringUtils.isBlank(membershipSubjectSourceId)) {
      membershipFinder.addSourceId(membershipSubjectSourceId);
    }
    
    if ("yes".equals(membershipPITOptions)) {
      groupContainer.setShowPointInTimeAudit(true);
      groupContainer.setShowEnabledStatus(false);
      
      if (StringUtils.isNotBlank(membershipPITFromDate)) {
        membershipFinder.assignPointInTimeFrom(GrouperUtil.stringToTimestamp(membershipPITFromDate));
      }
      
      if (StringUtils.isNotBlank(membershipPITToDate)) {
        membershipFinder.assignPointInTimeTo(GrouperUtil.stringToTimestamp(membershipPITToDate));
      }
      
      //set of subjects, and what memberships each subject has
      Set<Object[]> result = membershipFinder.findPITMembershipsMembers();
      
      //lets get all the subjects by member id
      Map<String, Subject> memberIdToSubject = new HashMap<String, Subject>();

      {
        Map<String, SubjectBean> memberIdToSubjectBean = new HashMap<String, SubjectBean>();
        Set<SubjectBean> subjectBeans = new HashSet<SubjectBean>();
        for (Object[] membershipResult : result) {
          Member member = (Member)membershipResult[3];
          SubjectBean subjectBean = new SubjectBean(member.getSubjectId(), member.getSubjectSourceId());
          memberIdToSubjectBean.put(member.getUuid(), subjectBean);
          subjectBeans.add(subjectBean);
        }
        Map<SubjectBean, Subject> subjectBeanToSubject = SubjectFinder.findBySubjectBeans(subjectBeans);
    
        for (String memberId : memberIdToSubjectBean.keySet()) {
          SubjectBean subjectBean = memberIdToSubjectBean.get(memberId);
          Subject subject = subjectBeanToSubject.get(subjectBean);

          if (subject == null) {
            subject = new UnresolvableSubject(subjectBean.getId(), null, subjectBean.getSourceId());  
          }
          
          memberIdToSubject.put(memberId, subject);
        }
      }
      
      Set<GuiPITMembershipView> guiPITMembershipViews = new LinkedHashSet<GuiPITMembershipView>();
      
      for (Object[] membershipResult : result) {
        PITMembershipView pitMembershipView = (PITMembershipView)membershipResult[0];
        GuiPITMembershipView guiPITMembershipView = new GuiPITMembershipView(pitMembershipView);
        String memberId = pitMembershipView.getPITMember().getSourceId();
        Subject subject = memberIdToSubject.get(memberId);
        guiPITMembershipView.setGuiSubject(new GuiSubject(subject));
        guiPITMembershipView.setMemberId(memberId);
        guiPITMembershipViews.add(guiPITMembershipView);
      }

      groupContainer.setGuiPITMembershipViews(guiPITMembershipViews);
    } else {
      groupContainer.setShowPointInTimeAudit(false);
      membershipFinder.assignHasMembershipTypeForMember(true);
      
      if (membershipType != null) {
        membershipFinder.assignMembershipType(membershipType);
      }
      
      groupContainer.setShowEnabledStatus(true);
      
      if ("status".equals(membershipEnabledDisabledOptions)) {
        // include enabled and disabled memberships
        membershipFinder.assignEnabled(null);
      } else if ("disabled_dates".equals(membershipEnabledDisabledOptions)) {
        // include memberships that have a disabled date
        membershipFinder.assignHasDisabledDate(true);
      } else if ("enabled_dates".equals(membershipEnabledDisabledOptions)) {
        // include memberships that have an enabled date
        membershipFinder.assignHasEnabledDate(true);
      } else {
        // default
        membershipFinder.assignEnabled(true);
        groupContainer.setShowEnabledStatus(false);
      }
      
      if (!StringUtils.isBlank(membershipCustomCompositeOptions) && !"nothing".equals(membershipCustomCompositeOptions)) {
        String groupName = GrouperConfig.retrieveConfig().getProperty("grouper.membership.customComposite.groupName." + membershipCustomCompositeOptions, null);
        String compositeType = GrouperConfig.retrieveConfig().getProperty("grouper.membership.customComposite.compositeType." + membershipCustomCompositeOptions, null);
        Group customCompositeGroup = GroupFinder.findByName(GrouperSession.staticGrouperSession(), groupName, true);
        CompositeType customCompositeType = CompositeType.valueOfIgnoreCase(compositeType);
        membershipFinder.assignCustomCompositeGroup(customCompositeGroup).assignCustomCompositeType(customCompositeType);
      }
      
      //set of subjects, and what memberships each subject has
      Set<MembershipSubjectContainer> results = membershipFinder
          .findMembershipResult().getMembershipSubjectContainers();

      groupContainer.setGuiMembershipSubjectContainers(GuiMembershipSubjectContainer.convertFromMembershipSubjectContainers(results));
    }
    
    guiPaging.setTotalRecordCount(queryOptions.getQueryPaging().getTotalRecordCount());
    
    guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#groupFilterResultsId", 
        "/WEB-INF/grouperUi2/group/groupContents.jsp"));
  
  }

  /**
   * combo filter
   * @param request
   * @param response
   */
  public void addMemberFilter(HttpServletRequest request, HttpServletResponse response) {

    //run the combo logic
    DojoComboLogic.logic(request, response, new DojoComboQueryLogicBase<Subject>() {

      /**
       */
      @Override
      public Subject lookup(HttpServletRequest localRequest, GrouperSession grouperSession, String query) {

        //when we refer to subjects in the dropdown, we will use a sourceId / subject tuple
        
        Subject subject = null;
            
        try {
          GrouperSourceAdapter.searchForGroupsWithReadPrivilege(true);
          if (query != null && query.contains("||")) {
            String sourceId = GrouperUtil.prefixOrSuffix(query, "||", true);
            String subjectId = GrouperUtil.prefixOrSuffix(query, "||", false);
            subject =  SubjectFinder.findByIdOrIdentifierAndSource(subjectId, sourceId, false);
          } else {
            try { 
              
              final String requireSources = GrouperUiConfig.retrieveConfig().propertyValueString(
                  "uiV2.subjectLookupRequireSources");
              
              if (!StringUtils.isBlank(requireSources)) {
                Set<Source> sources = GrouperUtil.convertSources(requireSources);
                subject = SubjectFinder.findByIdOrIdentifierAndSource(query, sources, false);
              } else {
                
                subject = SubjectFinder.findByIdOrIdentifier(query, false);
              }
            } catch (SubjectNotUniqueException snue) {
              //ignore this...
              if (LOG.isDebugEnabled()) {
                LOG.debug("Find by id or identifier not unique: '" + query + "'");
              }
            }
          }
        } finally {
          GrouperSourceAdapter.clearSearchForGroupsWithReadPrivilege();
        }
        
        return subject;
      }

      /**
       * 
       */
      @Override
      public Collection<Subject> search(HttpServletRequest localRequest, GrouperSession grouperSession, String query) {
        
        Group group = UiV2Group.retrieveGroupHelper(localRequest, AccessPrivilege.UPDATE, false).getGroup();
        String stemName = null;
        if (group == null) {
          Stem stem = UiV2Stem.retrieveStemHelper(localRequest, true, false, false).getStem();
          stemName = stem == null ? null : stem.getName();
        } else {
          stemName = group.getParentStemName();
        }
        try {
          GrouperSourceAdapter.searchForGroupsWithReadPrivilege(true);
          
          final String requireSources = GrouperUiConfig.retrieveConfig().propertyValueString(
              "uiV2.subjectSearchRequireSources");
          
          Collection<Subject> results = null;
          if (!StringUtils.isBlank(requireSources)) {
            Set<Source> sources = GrouperUtil.convertSources(requireSources);
            results = StringUtils.isBlank(stemName) ? 
                SubjectFinder.findPage(query, sources).getResults()
                : SubjectFinder.findPageInStem(stemName, query, sources).getResults();
           
          } else {
            results = StringUtils.isBlank(stemName) ? 
                SubjectFinder.findPage(query).getResults()
                : SubjectFinder.findPageInStem(stemName, query).getResults();
          }
          return results;
        } finally {
          GrouperSourceAdapter.clearSearchForGroupsWithReadPrivilege();
        }
      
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
   * search for a subject to add to the group
   * @param request
   * @param response
   */
  public void addMemberSearch(HttpServletRequest request, HttpServletResponse response) {

    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
    GrouperSession grouperSession = null;
    
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
  
      GroupContainer groupContainer = grouperRequestContainer.getGroupContainer();
  
      String searchString = request.getParameter("addMemberSubjectSearch");
      
      Group group = retrieveGroupHelper(request, AccessPrivilege.UPDATE, false).getGroup();
      String stemName = null;
      if (group != null) {
        stemName = group.getParentStemName();
      } else {
        Stem stem = UiV2Stem.retrieveStemHelper(request, true, false, false).getStem();
        if (stem != null) {
          stemName = stem.getName();
        } else {
          AttributeDef attributeDef = UiV2AttributeDef.retrieveAttributeDefHelper(request, AttributeDefPrivilege.ATTR_ADMIN, true).getAttributeDef();
          if (attributeDef != null) {
            stemName = attributeDef.getParentStemName();
          }
        }
      }
      
      boolean searchOk = GrouperUiUtils.searchStringValid(searchString);
      if (!searchOk) {
        
        guiResponseJs.addAction(GuiScreenAction.newInnerHtml("#addMemberResults", 
            TextContainer.retrieveFromRequest().getText().get("groupAddMemberNotEnoughChars")));
        return;
      }

      String matchExactIdString = request.getParameter("matchExactId[]");
      boolean matchExactId = GrouperUtil.booleanValue(matchExactIdString, false);

      String sourceId = request.getParameter("sourceId");
      
      Set<Subject> subjects = null;
      if (matchExactId) {
        if (GrouperConfig.retrieveConfig().propertyValueBoolean("grouperQuerySubjectsMultipleQueriesCommaSeparated", true)) {
          Set<String> searchStrings = GrouperUtil.splitTrimToSet(searchString, ",");
          if (StringUtils.equals("all", sourceId)) {
            subjects = new LinkedHashSet<Subject>(GrouperUtil.nonNull(SubjectFinder.findByIdsOrIdentifiers(searchStrings)).values());
          } else {
            subjects = new LinkedHashSet<Subject>(GrouperUtil.nonNull(SubjectFinder.findByIdsOrIdentifiers(searchStrings, sourceId)).values());
          }
        } else {
          Subject subject = null;
          if (StringUtils.equals("all", sourceId)) {
            try {
              subject = SubjectFinder.findByIdOrIdentifier(searchString, false);
            } catch (SubjectNotUniqueException snue) {
              //ignore
            }
          } else {
            subject = SubjectFinder.findByIdOrIdentifierAndSource(searchString, sourceId, false);
          }

          subjects = new LinkedHashSet<Subject>();
          if (subject != null) {
            subjects.add(subject);
          }
        }
      } else {
        if (StringUtils.equals("all", sourceId)) {
          if (group != null) {
            subjects = SubjectFinder.findPageInStem(stemName, searchString).getResults();
          } else {
            subjects = SubjectFinder.findPage(searchString).getResults();
          }
        } else {
          Set<Source> sources = GrouperUtil.toSet(SourceManager.getInstance().getSource(sourceId));
          if (group != null) {
            subjects = SubjectFinder.findPageInStem(stemName, searchString, sources).getResults();
          } else {
            subjects = SubjectFinder.findPage(searchString, sources).getResults();
          }
        }
      }
      
      if (GrouperUtil.length(subjects) == 0) {

        guiResponseJs.addAction(GuiScreenAction.newInnerHtml("#addMemberResults", 
            TextContainer.retrieveFromRequest().getText().get("groupAddMemberNoSubjectsFound")));
        return;
      }
      
      Set<GuiSubject> guiSubjects = GuiSubject.convertFromSubjects(subjects, "uiV2.subjectSearchResults", 30);
      
      groupContainer.setGuiSubjectsAddMember(guiSubjects);
  
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#addMemberResults", 
          "/WEB-INF/grouperUi2/group/addMemberResults.jsp"));
      
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }
  
  /**
   * submit button on add member form pressed
   * @param request
   * @param response
   */
  public void addMemberSubmit(final HttpServletRequest request, final HttpServletResponse response) {

    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();

    GrouperSession grouperSession = null;

    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
      final Group group = retrieveGroupHelper(request, AccessPrivilege.UPDATE).getGroup();
  
      if (group == null) {
        return;
      }
    
      String subjectString = request.getParameter("groupAddMemberComboName");
      
      if (StringUtils.isBlank(subjectString)) {
        subjectString = request.getParameter("groupAddMemberComboNameDisplay");
      }
  
      Subject subject = null;
      
      if (subjectString != null && subjectString.contains("||")) {
        String sourceId = GrouperUtil.prefixOrSuffix(subjectString, "||", true);
        String subjectId = GrouperUtil.prefixOrSuffix(subjectString, "||", false);
        subject =  SubjectFinder.findByIdOrIdentifierAndSource(subjectId, sourceId, false);

      } else {
        try {
          subject = SubjectFinder.findByIdOrIdentifier(subjectString, false);
        } catch (SubjectNotUniqueException snue) {
          //ignore
        }
          
      }

      if (subject == null) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("groupAddMemberCantFindSubject")));
        return;
      }    
      
      final Timestamp startDate;
      try {
        String startDateString = request.getParameter("startDate");
        startDate = GrouperUtil.stringToTimestampTimeRequiredLocalDateTime(startDateString);
      } catch (Exception e) {
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error,
            "#member-start-date",
            TextContainer.retrieveFromRequest().getText().get("groupViewFromDateInvalid")));
        return;
      }

      final Timestamp endDate;
      try {
        String endDateString = request.getParameter("endDate");
        endDate = GrouperUtil.stringToTimestampTimeRequiredLocalDateTime(endDateString);
      } catch (Exception e) {
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error,
            "#member-end-date",
            TextContainer.retrieveFromRequest().getText().get("groupViewToDateInvalid")));
        return;
      }
      
      if (startDate != null && endDate != null && !endDate.after(startDate)) {
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error,
            "#member-end-date",
            TextContainer.retrieveFromRequest().getText().get("groupViewToDateAfterFromDateError")));
        return;
      }

      Boolean defaultPrivs = null;
      
      {
        String privilegeOptionsValue = request.getParameter("privilege-options[]");
        
        if (StringUtils.equals(privilegeOptionsValue, "default")) {
          defaultPrivs = true;
        } else if (StringUtils.equals(privilegeOptionsValue, "custom")) {
          defaultPrivs = false;
        } else {
          throw new RuntimeException("For privilege-options expecting default or custom but was: '" + privilegeOptionsValue + "'");
        }
      }
      
      boolean memberChecked = GrouperUtil.booleanValue(request.getParameter("privileges_members[]"), false);
      boolean adminChecked = GrouperUtil.booleanValue(request.getParameter("privileges_admins[]"), false);
      boolean updateChecked = GrouperUtil.booleanValue(request.getParameter("privileges_updaters[]"), false);
      boolean readChecked = GrouperUtil.booleanValue(request.getParameter("privileges_readers[]"), false);
      boolean viewChecked = GrouperUtil.booleanValue(request.getParameter("privileges_viewers[]"), false);
      boolean optinChecked = GrouperUtil.booleanValue(request.getParameter("privileges_optins[]"), false);
      boolean optoutChecked = GrouperUtil.booleanValue(request.getParameter("privileges_optouts[]"), false);
      boolean attrReadChecked = GrouperUtil.booleanValue(request.getParameter("privileges_groupAttrReaders[]"), false);
      boolean attrUpdateChecked = GrouperUtil.booleanValue(request.getParameter("privileges_groupAttrUpdaters[]"), false);
      
      if (!defaultPrivs && !memberChecked && !adminChecked && !updateChecked
          && !readChecked && !viewChecked && !optinChecked && !optoutChecked
          && !attrReadChecked && !attrUpdateChecked) {
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error,
            "#groupPrivsErrorId",
            TextContainer.retrieveFromRequest().getText().get("groupAddMemberPrivRequired")));
        return;
        
      }
      
      if (startDate != null || endDate != null) {
        if (adminChecked || updateChecked || readChecked || viewChecked || optinChecked || optoutChecked || attrReadChecked || attrUpdateChecked) {
          guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error,
              "#groupPrivsErrorId",
              TextContainer.retrieveFromRequest().getText().get("groupAddMemberPrivStartEndDateError")));
          return;
        }
      }

      boolean madeChanges = group.addOrEditMember(subject, defaultPrivs, memberChecked, adminChecked, 
          updateChecked, readChecked, viewChecked, optinChecked, optoutChecked, attrReadChecked, 
          attrUpdateChecked, startDate, endDate, false);
      
      if (madeChanges) {
        
        if (endDate != null) {          
          int queryInterval = GrouperLoaderConfig.retrieveConfig().propertyValueInt("otherJob.enabledDisabled.queryIntervalInSeconds", 3600);
          Timestamp minAllowedInFuture = new Timestamp(System.currentTimeMillis() + queryInterval * 1000);
          if (endDate.before(minAllowedInFuture)) {
            
            String warningMessage = TextContainer.retrieveFromRequest().getText().get("groupAddMemberMadeChangesEndDateBeforeChangeLogCanPickupWarn");
            warningMessage = StringUtils.replace(warningMessage, "##minsInFuture##", String.valueOf(queryInterval/60));
            guiResponseJs.addAction(GuiScreenAction.newMessageAppend(GuiMessageType.info, warningMessage));
          }
        }
        
        if (memberChecked && GrouperUtil.checkIfMembershipsMayPropagate(Collections.singleton(group))) {
          guiResponseJs.addAction(GuiScreenAction.newMessageAppend(GuiMessageType.success, 
              TextContainer.retrieveFromRequest().getText().get("groupAddMemberMadeChangesSuccessButPropagating")));
        } else {
          guiResponseJs.addAction(GuiScreenAction.newMessageAppend(GuiMessageType.success, 
              TextContainer.retrieveFromRequest().getText().get("groupAddMemberMadeChangesSuccess")));
          
        }

        //what subscreen are we on?
        String groupRefreshPart = request.getParameter("groupRefreshPart");
        if (StringUtils.equals(groupRefreshPart, "audits")) {
          viewAuditsFilter(request, response);
        } else if (StringUtils.equals(groupRefreshPart, "privileges")) {
          filterPrivilegesHelper(request, response, group);
        } else if (StringUtils.equals(groupRefreshPart, "thisGroupsAttributeDefPrivileges")) {
          //doesnt affect
        } else if (StringUtils.equals(groupRefreshPart, "thisGroupsGroupPrivileges")) {
          //doesnt affect
        } else if (StringUtils.equals(groupRefreshPart, "thisGroupsStemPrivileges")) {
          //doesnt affect
        } else if (StringUtils.equals(groupRefreshPart, "thisGroupsMemberships")) {
          //doesnt affect
        } else if (StringUtils.equals(groupRefreshPart, "members")) {
          filterHelper(request, response, group);
        } else if (StringUtils.equals(groupRefreshPart, "summary")) {
          //doesnt affect
        } else {
          guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Group.viewGroupMembers&groupId=" + group.getId() + "')"));
        }

      } else {

        guiResponseJs.addAction(GuiScreenAction.newMessageAppend(GuiMessageType.info, 
            TextContainer.retrieveFromRequest().getText().get("groupAddMemberNoChangesSuccess")));

      }

      //clear out the combo
//      guiResponseJs.addAction(GuiScreenAction.newScript(
//          "dijit.byId('groupAddMemberComboId').set('displayedValue', ''); " +
//          "dijit.byId('groupAddMemberComboId').set('value', '');"));
      
      guiResponseJs.addAction(GuiScreenAction.newScript(
        "$('#groupAddMemberComboId')[0].tomselect.clear(true);"));
      

      
      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, group);
      GrouperUserDataApi.recentlyUsedMemberAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, subject);

    } catch (RuntimeException re) {
      if (GrouperUiUtils.vetoHandle(guiResponseJs, re)) {
        return;
      }
      throw re;
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

  }
  
  /**
   * assign or remove a privilege from a user, and redraw the filter screen... put a success at top
   * @param request
   * @param response
   */
  public void assignPrivilege(HttpServletRequest request, HttpServletResponse response) {
  
    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
  
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
    
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
      Group group = retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();
  
      if (group == null) {
        return;
      }
  
      GroupContainer groupContainer = grouperRequestContainer.getGroupContainer();
  
      //?assign=false&groupId=${grouperRequestContainer.groupContainer.guiGroup.stem.id}&fieldName=${fieldName}&memberId=${guiMembershipSubjectContainer.guiMember.member.uuid}
      String assignString = request.getParameter("assign");
      boolean assign = GrouperUtil.booleanValue(assignString);
      String fieldName = request.getParameter("fieldName");
      String memberId = request.getParameter("memberId");
  
      Member member = MemberFinder.findByUuid(grouperSession, memberId, true);
      
      Privilege privilege = AccessPrivilege.listToPriv(fieldName);
      
      if (privilege == null) {
        throw new RuntimeException("Why is privilege not found???? " + fieldName);
      }
      
      //if someone revoked in the meantime, who cares...
      if (assign) {
        group.grantPriv(member.getSubject(), privilege, false);
        
        //set a success message
        //messes up screen
        //guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
        //    TextContainer.retrieveFromRequest().getText().get("stemSuccessGrantedPrivilege")));
        
      } else {
        group.revokePriv(member.getSubject(), privilege, false);
        
        //messes up screen
        //set a success message
        //guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
        //    TextContainer.retrieveFromRequest().getText().get("stemSuccessRevokedPrivilege")));
      }
  
      //reset the data (not really necessary, just in case)
      groupContainer.setPrivilegeGuiMembershipSubjectContainers(null);
      
      
      filterPrivilegesHelper(request, response, group);
  
      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, group);

      GrouperUserDataApi.recentlyUsedMemberAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, member);
    } catch (RuntimeException re) {
      if (GrouperUiUtils.vetoHandle(guiResponseJs, re)) {
        return;
      }
      throw re;

    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  
  
  }

  /**
   * join the current group
   * @param request
   * @param response
   */
  public void joinGroup(final HttpServletRequest request, final HttpServletResponse response) {

    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.OPTIN, false).getGroup();
      final GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
      
      if (group == null) {
        new UiV2GrouperWorkflow().showJoinGroupForm(request, response);
        // guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2GrouperWorkflow.showJoinGroupForm&groupId=" + group.getId() + "')"));
        return;
      } else {
        final Group GROUP = group;
        
        group.addMember(loggedInSubject, false);
        
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
            TextContainer.retrieveFromRequest().getText().get("groupJoinSuccess")));
        
        //redisplay so the button will change, note, this will not change the memberships
        guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#groupMoreActionsButtonContentsDivId", 
            "/WEB-INF/grouperUi2/group/groupMoreActionsButtonContents.jsp"));
        
        GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
            loggedInSubject, group);
        
        filterHelper(request, response, group);
      }
      
      
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

  }
  
  /**
   * leave the current group
   * @param request
   * @param response
   */
  public void leaveGroup(HttpServletRequest request, HttpServletResponse response) {

    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.OPTOUT).getGroup();
      
      if (group == null) {
        return;
      }

      group.deleteMember(loggedInSubject, false);

      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
      
      guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
          TextContainer.retrieveFromRequest().getText().get("groupLeaveSuccess")));

      //redisplay so the button will change, note, this will not change the memberships
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#groupMoreActionsButtonContentsDivId", 
          "/WEB-INF/grouperUi2/group/groupMoreActionsButtonContents.jsp"));

      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, group);
      
      filterHelper(request, response, group);

    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

  }
  
  /**
   * 
   * @param request
   * @param response
   */
  public void addToMyFavorites(HttpServletRequest request, HttpServletResponse response) {
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();
      
      if (group == null) {
        return;
      }

      GrouperUserDataApi.favoriteGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), loggedInSubject, group);

      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
      
      if (group.getTypeOfGroup() == TypeOfGroup.entity) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
            TextContainer.retrieveFromRequest().getText().get("localEntitySuccessAddedToMyFavorites")));
        //redisplay so the button will change
        guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#groupMoreActionsButtonContentsDivId", 
            "/WEB-INF/grouperUi2/localEntity/localEntityMoreActionsButtonContents.jsp"));
      } else {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
            TextContainer.retrieveFromRequest().getText().get("groupSuccessAddedToMyFavorites")));
        //redisplay so the button will change
        guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#groupMoreActionsButtonContentsDivId", 
            "/WEB-INF/grouperUi2/group/groupMoreActionsButtonContents.jsp"));
      }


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
   * ajax logic to remove from my favorites
   * @param request
   * @param response
   */
  public void removeFromMyFavorites(HttpServletRequest request, HttpServletResponse response) {
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();
      
      if (group == null) {
        return;
      }

      GrouperUserDataApi.favoriteGroupRemove(GrouperUiUserData.grouperUiGroupNameForUserData(), loggedInSubject, group);

      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
      
      if (group.getTypeOfGroup() == TypeOfGroup.entity) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
            TextContainer.retrieveFromRequest().getText().get("localEntitySuccessRemovedFromMyFavorites")));
        //redisplay so the button will change
        guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#groupMoreActionsButtonContentsDivId", 
            "/WEB-INF/grouperUi2/localEntity/localEntityMoreActionsButtonContents.jsp"));
      } else {

        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
            TextContainer.retrieveFromRequest().getText().get("groupSuccessRemovedFromMyFavorites")));
  
        //redisplay so the button will change
        guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#groupMoreActionsButtonContentsDivId", 
            "/WEB-INF/grouperUi2/group/groupMoreActionsButtonContents.jsp"));
      }
      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, group);

    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

  }
  
  /**
   * submit the main form on the privilege screen which can do batch operations on a number of rows
   * @param request
   * @param response
   */
  public void assignPrivilegeBatch(HttpServletRequest request, HttpServletResponse response) {
  
    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
  
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
    
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
      Group group = retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();
  
      if (group == null) {
        return;
      }
  
      GroupContainer groupContainer = grouperRequestContainer.getGroupContainer();
  
      //UiV2Group.assignPrivilegeBatch?groupId=${grouperRequestContainer.groupContainer.guiGroup.group.id}
      
      String groupPrivilegeBatchUpdateOperation = request.getParameter("groupPrivilegeBatchUpdateOperation");
      Pattern operationPattern = Pattern.compile("^(assign|revoke)_(.*)$");
      Matcher operationMatcher = operationPattern.matcher(groupPrivilegeBatchUpdateOperation);
      if (!operationMatcher.matches()) {
        throw new RuntimeException("Invalid submission, should have a valid operation: '" + groupPrivilegeBatchUpdateOperation + "'");
      }
      
      String assignOrRevokeString = operationMatcher.group(1);
      boolean assign = StringUtils.equals("assign", assignOrRevokeString);
      if (!assign && !StringUtils.equals("revoke", assignOrRevokeString)) {
        throw new RuntimeException("Cant find assign or revoke: '" + assignOrRevokeString + "'");
      }
      String fieldName = operationMatcher.group(2);
      
      boolean assignAll = StringUtils.equals(fieldName, "all");
      boolean readersUpdaters = StringUtils.equals(fieldName, "readersUpdaters");
      
      //lets see how many are on a page
      int pageSize = GrouperPagingTag2.pageSize(request);
      
      //lets loop and get all the checkboxes
      Set<Member> members = new LinkedHashSet<Member>();
      
      //loop through all the checkboxes and collect all the members
      for (int i=0;i<pageSize;i++) {
        String memberId = request.getParameter("privilegeSubjectRow_" + i + "[]");
        if (!StringUtils.isBlank(memberId)) {
          Member member = MemberFinder.findByUuid(grouperSession, memberId, true);
          members.add(member);
        }
      }
  
      if (GrouperUtil.length(members) == 0) {
  
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("stemErrorEntityRequired")));
        guiResponseJs.addAction(GuiScreenAction.newScript("guiScrollTop()"));
        return;
      }
      
      int changes = 0;

      Privilege[] privileges = null;
      if (assignAll) {
        if (assign) {
          privileges = new Privilege[]{AccessPrivilege.listToPriv(Field.FIELD_NAME_ADMINS)};
        } else {
          privileges = new Privilege[]{
                  AccessPrivilege.listToPriv(Field.FIELD_NAME_GROUP_ATTR_READERS),
                  AccessPrivilege.listToPriv(Field.FIELD_NAME_GROUP_ATTR_UPDATERS),
                  AccessPrivilege.listToPriv(Field.FIELD_NAME_OPTOUTS),
                  AccessPrivilege.listToPriv(Field.FIELD_NAME_READERS),
                  AccessPrivilege.listToPriv(Field.FIELD_NAME_VIEWERS),
                  AccessPrivilege.listToPriv(Field.FIELD_NAME_UPDATERS),
                  AccessPrivilege.listToPriv(Field.FIELD_NAME_OPTINS),
                  AccessPrivilege.listToPriv(Field.FIELD_NAME_ADMINS)
          };
        }
      } else {
        if (readersUpdaters) {
          privileges = new Privilege[]{AccessPrivilege.listToPriv(Field.FIELD_NAME_READERS),
                  AccessPrivilege.listToPriv(Field.FIELD_NAME_UPDATERS)};
        } else {
          privileges = new Privilege[]{AccessPrivilege.listToPriv(fieldName)};
        }
      }
      
      int count = 0;
      for (Member member : members) {
        
        for (Privilege privilege : privileges) {
          if (assign) {
            changes += group.grantPriv(member.getSubject(), privilege, false) ? 1 : 0;
          } else {
            changes += group.revokePriv(member.getSubject(), privilege, false) ? 1 : 0;
          }
        }
        
        if (count++ < 5) {
          GrouperUserDataApi.recentlyUsedMemberAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
              loggedInSubject, member);

        }
        
      }
      
      //reset the data (not really necessary, just in case)
      groupContainer.setPrivilegeGuiMembershipSubjectContainers(null);
  
      if (changes > 0) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
            TextContainer.retrieveFromRequest().getText().get(
                assign ? "groupSuccessGrantedPrivileges" : "groupSuccessRevokedPrivileges")));
      } else {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.info, 
            TextContainer.retrieveFromRequest().getText().get(
                assign ? "groupNoteNoGrantedPrivileges" : "groupNoteNoRevokedPrivileges")));
        
      }
      guiResponseJs.addAction(GuiScreenAction.newScript("guiScrollTop()"));

      // TODO 20180101 MCH: I think this should be "canAdmin" not "hasAdmin"
      if (group.hasAdmin(loggedInSubject)) {
        filterPrivilegesHelper(request, response, group);
      } else {
        guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Main.indexMain')"));
      }
  
      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, group);

    } catch (RuntimeException re) {
      if (GrouperUiUtils.vetoHandle(guiResponseJs, re)) {
        return;
      }
      throw re;
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  
  }

  /**
   * the filter button for privileges was pressed, or paging or sorting or something
   * @param request
   * @param response
   */
  public void filterPrivileges(HttpServletRequest request, HttpServletResponse response) {
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
    
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
  
      Group group = retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();
      
      if (group == null) {
        return;
      }
  
      filterPrivilegesHelper(request, response, group);
      
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
  }

  /**
   * the filter button for this groups memberships was pressed, or paging or sorting or something
   * @param request
   * @param response
   */
  public void filterThisGroupsMemberships(HttpServletRequest request, HttpServletResponse response) {
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
    
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
  
      Group group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();
      
      if (group == null) {
        return;
      }
  
      filterThisGroupsMembershipsHelper(request, response, group);
      
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
  }

  /**
   * the filter button was pressed for privileges, or paging or sorting, or view Group privileges or something
   * @param request
   * @param response
   * @param group 
   */
  private void filterPrivilegesHelper(HttpServletRequest request, HttpServletResponse response, Group group) {
    
    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
  
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
    //if filtering text in subjects
    String privilegeFilterText = request.getParameter("privilegeFilterText");
    
    String privilegeFieldName = request.getParameter("privilegeField");
    
    Field privilegeField = null;
    if (!StringUtils.isBlank(privilegeFieldName)) {
      privilegeField = FieldFinder.find(privilegeFieldName, true);
    }
    
    //if filtering by subjects that have a certain type
    String membershipTypeString = request.getParameter("privilegeMembershipType");
    MembershipType membershipType = null;
    if (!StringUtils.isBlank(membershipTypeString)) {
      membershipType = MembershipType.valueOfIgnoreCase(membershipTypeString, true);
    }

    GuiPaging guiPaging = grouperRequestContainer.getGroupContainer().getPrivilegeGuiPaging();
    QueryOptions queryOptions = new QueryOptions();
    
    GrouperPagingTag2.processRequest(request, guiPaging, queryOptions);
    
    MembershipFinder membershipFinder = new MembershipFinder()
      .addGroupId(group.getId()).assignCheckSecurity(true)
      .assignFieldType(FieldType.ACCESS)
      .assignEnabled(true)
      .assignHasFieldForMember(true)
      .assignHasMembershipTypeForMember(true)
      .assignQueryOptionsForMember(queryOptions)
      .assignSplitScopeForMember(true);
    
    if (membershipType != null) {
      membershipFinder.assignMembershipType(membershipType);
    }

    if (privilegeField != null) {
      membershipFinder.assignField(privilegeField);
    }

    if (!StringUtils.isBlank(privilegeFilterText)) {
      membershipFinder.assignScopeForMember(privilegeFilterText);
    }

    //set of subjects, and what privs each subject has
    Set<MembershipSubjectContainer> results = membershipFinder
        .findMembershipResult().getMembershipSubjectContainers();
    
    //inherit from grouperAll or Groupersystem or privilege inheritance
    MembershipSubjectContainer.considerAccessPrivilegeInheritance(results);

    grouperRequestContainer.getGroupContainer().setPrivilegeGuiMembershipSubjectContainers(
        GuiMembershipSubjectContainer.convertFromMembershipSubjectContainers(results));

    guiPaging.setTotalRecordCount(queryOptions.getQueryPaging().getTotalRecordCount());

    
    guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#groupPrivilegeFilterResultsId", 
        "/WEB-INF/grouperUi2/group/groupPrivilegeContents.jsp"));
  
  }

  /**
   * view group privileges
   * @param request
   * @param response
   */
  public void groupPrivileges(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();
      
      if (group == null) {
        return;
      }
  
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/group/groupPrivileges.jsp"));
      filterPrivilegesHelper(request, response, group);

    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * delete group (show confirm screen)
   * @param request
   * @param response
   */
  public void groupDelete(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();
      
      if (group == null) {
        return;
      }

      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
      
      if (GrouperUiConfig.retrieveConfig().propertyValueBoolean("uiV2.group.checkForFactorWhenDeletingGroup", true)) {
        Set<Composite> composites = CompositeFinder.findAsFactor(group);
        
        if (GrouperUtil.length(composites) > 0) {
          StringBuilder result = new StringBuilder();
          result.append(TextContainer.retrieveFromRequest().getText()
              .get("groupProblemDeleteWithCompositeFactor")).append(" ");
          boolean firstLine = true;
          for (Composite composite : composites) {
            
            try {
              if (!firstLine) {
                result.append(", ");
              }
              
              Group theGroup = composite.getOwnerGroup();
    
              GuiGroup guiGroup = new GuiGroup(theGroup);
              result.append(guiGroup.getShortLink());
              
            } catch (GroupNotFoundException gnfe) {
              result.append(TextContainer.retrieveFromRequest().getText().get("groupLabelNotAllowedToViewOwner"));
            }
            
            firstLine = false;
            
          }
          
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, result.toString()));
          return;
        }
      }
      
      
      Set<RuleDefinition> rulesToBeDeleted = RuleFinder.retrieveRuleDefinitionsDeleteCountForGrouperObjects(GrouperUtil.toSet(group));
      GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
      GroupContainer groupContainer = grouperRequestContainer.getGroupContainer();
      groupContainer.getGuiGroup().setRulesDeleteCount(rulesToBeDeleted.size());
      
      Set<GuiRuleDefinition> guiRules = new HashSet<>();
      
      for (RuleDefinition ruleDefinition: rulesToBeDeleted) {
        GuiRuleDefinition guiRuleDefinition = new GuiRuleDefinition(ruleDefinition);
        guiRules.add(guiRuleDefinition);
      }
      groupContainer.getGuiGroup().setRulesToBeDeleted(guiRules);
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/group/groupDelete.jsp"));
  
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * hit submit on the delete group screen
   * @param request
   * @param response
   */
  public void groupDeleteSubmit(HttpServletRequest request, HttpServletResponse response) {
  
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();
    
      if (group == null) {
        return;
      }
      
      String stemId = group.getParentUuid();
      
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
      try {
  
        //delete the group
        group.delete();
  
      } catch (InsufficientPrivilegeException ipe) {
        
        LOG.warn("Insufficient privilege exception for group delete: " + SubjectHelper.getPretty(loggedInSubject), ipe);
        
        //go to the view group screen
        guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Group.viewGroup&groupId=" + group.getId() + "')"));
    
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("groupDeleteInsufficientPrivileges")));
        return;
  
      } catch (GroupDeleteException sde) {
        
        LOG.warn("Error deleting group: " + SubjectHelper.getPretty(loggedInSubject) + ", " + group, sde);
        
        //go to the view group screen
        guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Group.viewGroup&groupId=" + group.getId() + "')"));
    
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error,
            TextContainer.retrieveFromRequest().getText().get("groupErrorCantDelete")));

        return;

      } catch (GrouperReferentialIntegrityException e) {

        guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Group.viewGroup&groupId=" + group.getId() + "')"));

        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, e.getMessage()));
        return;

      }

      //go to the view stem screen
      guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Stem.viewStem&stemId=" + stemId + "')"));
  
      //lets show a success message on the new screen
      guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
          TextContainer.retrieveFromRequest().getText().get("groupDeleteSuccess")));
      
      GrouperUserDataApi.recentlyUsedGroupRemove(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, group);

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
   * new group submit
   * @param request
   * @param response
   */
  public void newGroupSubmit(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();

    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);

      final boolean editIdChecked = GrouperUtil.booleanValue(request.getParameter("nameDifferentThanId[]"), false);
      final String displayExtension = request.getParameter("displayExtension");
      final String extension = editIdChecked ? request.getParameter("extension") : displayExtension;
      final String description = request.getParameter("description");
      final boolean adminChecked = GrouperUtil.booleanValue(request.getParameter("privileges_admins[]"), false);
      final boolean updateChecked = GrouperUtil.booleanValue(request.getParameter("privileges_updaters[]"), false);
      final boolean readChecked = GrouperUtil.booleanValue(request.getParameter("privileges_readers[]"), false);
      final boolean viewChecked = GrouperUtil.booleanValue(request.getParameter("privileges_viewers[]"), false);
      final boolean optinChecked = GrouperUtil.booleanValue(request.getParameter("privileges_optins[]"), false);
      final boolean optoutChecked = GrouperUtil.booleanValue(request.getParameter("privileges_optouts[]"), false);
      final boolean attrReadChecked = GrouperUtil.booleanValue(request.getParameter("privileges_groupAttrReaders[]"), false);
      final boolean attrUpdateChecked = GrouperUtil.booleanValue(request.getParameter("privileges_groupAttrUpdaters[]"), false);

      String groupType = request.getParameter("groupType[]");
      
      final TypeOfGroup typeOfGroup = TypeOfGroup.valueOfIgnoreCase(groupType, true);
      
      if (typeOfGroup != TypeOfGroup.group && typeOfGroup != TypeOfGroup.role) {
        throw new RuntimeException("Invalid group type, should be group or role: " + typeOfGroup);
      }

      String parentFolderId = request.getParameter("parentFolderComboName");
      
      //just get what they typed in
      if (StringUtils.isBlank(parentFolderId)) {
        parentFolderId = request.getParameter("parentFolderComboNameDisplay");
      }
      
      if (StringUtils.isBlank(parentFolderId)) {
        
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error,
            "#parentFolderComboErrorId",
            TextContainer.retrieveFromRequest().getText().get("groupCreateRequiredParentStemId")));
        return;
      }
      
      final Stem parentFolder = new StemFinder().assignPrivileges(NamingPrivilege.CREATE_PRIVILEGES)
          .assignSubject(loggedInSubject)
          .assignScope(parentFolderId).assignFindByUuidOrName(true).findStem();

      if (parentFolder == null) {
        
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error,
            "#parentFolderComboErrorId",
            TextContainer.retrieveFromRequest().getText().get("groupCreateCantFindParentStemId")));
        return;
        
      }
      
      if (StringUtils.isBlank(displayExtension)) {
        
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error, 
            "#groupName",
            TextContainer.retrieveFromRequest().getText().get("groupCreateErrorDisplayExtensionRequired")));
        return;
        
      }

      if (StringUtils.isBlank(extension)) {
        
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error, 
            "#groupId",
            TextContainer.retrieveFromRequest().getText().get("groupCreateErrorExtensionRequired")));
        return;
        
      }

      if (parentFolder.isRootStem()) {
        
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error, 
            "#parentFolderComboErrorId",
            TextContainer.retrieveFromRequest().getText().get("groupCreateCantCreateInRoot")));
        return;
        
      }

      final String groupName = parentFolder.getName() + ":" + extension;
      
      //search as an admin to see if the group exists
      group = (Group)GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {
        
        public Object callback(GrouperSession theGrouperSession) throws GrouperSessionException {
          
          return GroupFinder.findByName(theGrouperSession, groupName, false);
        }
      });

      if (group != null) {
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error, 
            editIdChecked ? "#groupId" : "#groupName",
            TextContainer.retrieveFromRequest().getText().get("groupCreateCantCreateAlreadyExists")));
        return;
      }
      
      try {

        //create the group
        group = new GroupSave(grouperSession).assignName(groupName).assignSaveMode(SaveMode.INSERT)
            .assignDisplayExtension(displayExtension).assignDescription(description).assignTypeOfGroup(typeOfGroup)
            .assignPrivAllAdmin(adminChecked).assignPrivAllAttrRead(attrReadChecked)
            .assignPrivAllAttrUpdate(attrUpdateChecked).assignPrivAllOptin(optinChecked)
            .assignPrivAllOptout(optoutChecked).assignPrivAllRead(readChecked)
            .assignPrivAllUpdate(updateChecked).assignPrivAllView(viewChecked)
            .save();
  
      } catch (GrouperValidationException gve) {
        handleGrouperValidationException(guiResponseJs, gve);
        return;

        
      } catch (InsufficientPrivilegeException ipe) {
        
        LOG.warn("Insufficient privilege exception for group create: " + SubjectHelper.getPretty(loggedInSubject), ipe);
        
        //dont change screens
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("groupCreateInsufficientPrivileges")));
        return;

        
      } catch (Exception sde) {
        
        LOG.warn("Error creating group: " + SubjectHelper.getPretty(loggedInSubject) + ", " + group, sde);
        
        if (GrouperUiUtils.vetoHandle(guiResponseJs, sde)) {
          return;
        }
        
        //dont change screens
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("groupCreateError") 
            + ": " + GrouperUtil.xmlEscape(sde.getMessage(), true)));

        return;

      }
      
      GroupContainer groupContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getGroupContainer();
      
      //set group types to create
      List<GroupTypeForEdit> typesForEdit = groupContainer.getGroupTypesForCreate();
      
      Map<String, String> attributeDefNameNameToConfigId = new HashMap<>();
      
      for (GroupTypeForEdit typeForEdit: GrouperUtil.nonNull(typesForEdit)) {
        attributeDefNameNameToConfigId.put(typeForEdit.getAttributeDefName().getName(), typeForEdit.getConfigId());
      }
      
      Set<String> topLevelMarkersSelected = new HashSet<>();
      
      for (GroupTypeForEdit typeForEdit: GrouperUtil.nonNull(typesForEdit)) {
        
        if (StringUtils.isNotBlank(typeForEdit.getScopeString()) && 
            !topLevelMarkersSelected.contains(typeForEdit.getScopeString())) {
          continue;
        }
        
        String newValue = request.getParameter(typeForEdit.getConfigId()+"__name");
        newValue = StringUtils.trim(newValue);
        
        if (typeForEdit.getFormElementType().equals("CHECKBOX")) {
          
          if (StringUtils.isNotBlank(newValue) && GrouperUtil.booleanValue(newValue)) {
            if (StringUtils.isBlank(typeForEdit.getScopeString())) {
              topLevelMarkersSelected.add(typeForEdit.getAttributeName());
            }
            
            group.getAttributeDelegate().assignAttribute(typeForEdit.getAttributeDefName());
          }
          
        } else if (typeForEdit.getFormElementType().equals("TEXTFIELD")) {
          
          if (StringUtils.isNotBlank(typeForEdit.getScopeString())) {
            // assignment on assignment
            AttributeDefName markerAttributeDefName = typeForEdit.getMarkerAttributeDefName();
            Set<AttributeAssign> assignments = group.getAttributeDelegate().retrieveAssignments(markerAttributeDefName);
            if (GrouperUtil.length(assignments) != 1) {
              continue;
            }
            
            if (StringUtils.isNotBlank(newValue)) {
              assignments.iterator().next().getAttributeValueDelegate()
                .assignValue(typeForEdit.getAttributeDefName().getName(), newValue);
            }
            
          } else {
            if (StringUtils.isNotBlank(newValue)) {
              group.getAttributeValueDelegate().assignValue(typeForEdit.getAttributeDefName().getName(), newValue);
            }
          }
          
        }
        
      }

      //go to the view group screen
      guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Group.viewGroup&groupId=" + group.getId() + "')"));

      //lets show a success message on the new screen
      guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
          TextContainer.retrieveFromRequest().getText().get("groupCreateSuccess")));

      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, group);
  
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
   * @param guiResponseJs
   * @param gve
   */
  public static void handleGrouperValidationException(GuiResponseJs guiResponseJs,
      GrouperValidationException gve) {
    //  groupValidation_groupDescriptionTooLong = Error, group description is too long
    //  groupValidation_groupDisplayExtensionTooLong = Error, group name is too long
    //  groupValidation_groupExtensionTooLong = Error, group ID is too long
    //  groupValidation_groupDisplayNameTooLong = Error, the group name causes the path to be too long, please shorten it
    //  groupValidation_groupNameTooLong = Error, the group ID causes the ID path to be too long, please shorten it
    
    if (StringUtils.equals(Group.VALIDATION_GROUP_DESCRIPTION_TOO_LONG_KEY, gve.getGrouperValidationKey())) {
      
      guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error, 
          "#groupDescription",
          TextContainer.retrieveFromRequest().getText().get("groupValidation_" + gve.getGrouperValidationKey())));
      return;
      
    } else if (StringUtils.equals(Group.VALIDATION_GROUP_EXTENSION_TOO_LONG_KEY, gve.getGrouperValidationKey())
        || StringUtils.equals(Group.VALIDATION_GROUP_NAME_TOO_LONG_KEY, gve.getGrouperValidationKey())) {

      guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error, 
          "#groupId",
          TextContainer.retrieveFromRequest().getText().get("groupValidation_" + gve.getGrouperValidationKey())));
      return;
      
    } else if (StringUtils.equals(Group.VALIDATION_GROUP_DISPLAY_EXTENSION_TOO_LONG_KEY, gve.getGrouperValidationKey())
        || StringUtils.equals(Group.VALIDATION_GROUP_DISPLAY_NAME_TOO_LONG_KEY, gve.getGrouperValidationKey())) {

      guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error, 
          "#groupName",
          TextContainer.retrieveFromRequest().getText().get("groupValidation_" + gve.getGrouperValidationKey())));
      return;
      
    } else {
      LOG.error("Non-fatal error, not expecting GrouperValidationException: " + gve.getGrouperValidationKey(), gve);
      guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, gve.getMessage()));
      return;
    }
  }

  
  /**
   * new group (show create screen)
   * @param request
   * @param response
   */
  public void newGroup(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      //see if there is a stem id for this
      String objectStemId = request.getParameter("objectStemId");
      
      Pattern pattern = Pattern.compile("^[a-zA-Z0-9-_]+$");
      
      if (!StringUtils.isBlank(objectStemId) && pattern.matcher(objectStemId).matches()) {
        
        GrouperRequestContainer.retrieveFromRequestOrCreate().getStemContainer().setObjectStemId(objectStemId);
        
      }
      
      UiV2Stem.retrieveStemHelper(request, false, false, false).getStem();
      
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/group/newGroup.jsp"));
  
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * edit a group, show the edit screen
   * @param request
   * @param response
   */
  public void groupEdit(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();
      
      if (group == null) {
        return;
      }
  
      GrouperRequestContainer.retrieveFromRequestOrCreate().getGroupContainer().getGuiGroup().setShowBreadcrumbLink(true);
      GrouperRequestContainer.retrieveFromRequestOrCreate().getGroupContainer().getGuiGroup().setShowBreadcrumbLinkSeparator(false);
      
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/group/groupEdit.jsp"));
  
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * edit group submit
   * @param request
   * @param response
   */
  public void groupEditSubmit(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

    GrouperSession grouperSession = null;

    Group group = null;

    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);

      group = retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();
      
      if (group == null) {
        return;
      }

      final GrouperSession GROUPER_SESSION = grouperSession;
      
      final String extension = request.getParameter("extension");
      final String displayExtension = request.getParameter("displayExtension");
      final String description = request.getParameter("description");
      final String alternateName = request.getParameter("alternateName");
      final boolean setAlternateNameIfRename = GrouperUtil.booleanValue(request.getParameter("setAlternateNameIfRename[]"), false);
      final boolean adminChecked = GrouperUtil.booleanValue(request.getParameter("privileges_admins[]"), false);
      final boolean updateChecked = GrouperUtil.booleanValue(request.getParameter("privileges_updaters[]"), false);
      final boolean readChecked = GrouperUtil.booleanValue(request.getParameter("privileges_readers[]"), false);
      final boolean viewChecked = GrouperUtil.booleanValue(request.getParameter("privileges_viewers[]"), false);
      final boolean optinChecked = GrouperUtil.booleanValue(request.getParameter("privileges_optins[]"), false);
      final boolean optoutChecked = GrouperUtil.booleanValue(request.getParameter("privileges_optouts[]"), false);
      final boolean attrReadChecked = GrouperUtil.booleanValue(request.getParameter("privileges_groupAttrReaders[]"), false);
      final boolean attrUpdateChecked = GrouperUtil.booleanValue(request.getParameter("privileges_groupAttrUpdaters[]"), false);
      final boolean cannotAddSelf = GrouperUtil.booleanValue(request.getParameter("groupCreateCannotAddSelfName"), false);
      String groupType = request.getParameter("groupType[]");
      
      final TypeOfGroup typeOfGroup = TypeOfGroup.valueOfIgnoreCase(groupType, true);
      
      if (typeOfGroup != TypeOfGroup.group && typeOfGroup != TypeOfGroup.role) {
        throw new RuntimeException("Invalid group type, should be group or role: " + typeOfGroup);
      }
      
      
      
      if (StringUtils.isBlank(displayExtension)) {
        
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error, 
            "#groupName",
            TextContainer.retrieveFromRequest().getText().get("groupCreateErrorDisplayExtensionRequired")));
        return;
        
      }
  
      if (StringUtils.isBlank(extension)) {
        
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error, 
            "#groupId",
            TextContainer.retrieveFromRequest().getText().get("groupCreateErrorExtensionRequired")));
        return;
        
      }
      
      Timestamp enabledDate = null;
      try {
        String enabledDateString = request.getParameter("enabledDate");
        enabledDate = GrouperUtil.stringToTimestampTimeRequiredLocalDateTime(enabledDateString);
      } catch (Exception e) {
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error,
            "#groupEnabledDate",
            TextContainer.retrieveFromRequest().getText().get("groupCreateErrorEnabledDateInvalid")));
        return;
      }

      Timestamp disabledDate = null;
      try {
        String disabledDateString = request.getParameter("disabledDate");
        disabledDate = GrouperUtil.stringToTimestampTimeRequiredLocalDateTime(disabledDateString);
      } catch (Exception e) {
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error,
            "#groupDisabledDate",
            TextContainer.retrieveFromRequest().getText().get("groupCreateErrorDisabledDateInvalid")));
        return;
      }
      
      if (enabledDate != null && disabledDate != null && !disabledDate.after(enabledDate)) {
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error,
            "#groupDisabledDate",
            TextContainer.retrieveFromRequest().getText().get("groupCreateErrorDisabledDateAfterEnabledDateError")));
        return;
      }
      
      // check the submitted user lifecycle policy before anything is saved, so a denied policy
      // change shows a validation message and leaves the group unchanged (security fix)
      if (!GuiGroupUserLifecyclePolicyEdit.validateGroupEditSubmit(group, request.getParameter("userLifecyclePolicy"), loggedInSubject)) {
        return;
      }
      
      try {
  
        //create the group
        GroupSave groupSave = new GroupSave(GROUPER_SESSION).assignUuid(group.getId())
            .assignSaveMode(SaveMode.UPDATE)
            .assignName(group.getParentStemName() + ":" + extension)
            .assignAlternateName(alternateName)
            .assignSetAlternateNameIfRename(setAlternateNameIfRename)
            .assignDisplayExtension(displayExtension).assignDescription(description).assignTypeOfGroup(typeOfGroup)
            .assignEnabledTimestamp(enabledDate)
            .assignDisabledTimestamp(disabledDate)
            .assignPrivAllAdmin(adminChecked).assignPrivAllAttrRead(attrReadChecked)
            .assignPrivAllAttrUpdate(attrUpdateChecked).assignPrivAllOptin(optinChecked)
            .assignPrivAllOptout(optoutChecked).assignPrivAllRead(readChecked)
            .assignPrivAllUpdate(updateChecked).assignPrivAllView(viewChecked);
        group = groupSave.save();

        boolean madeChange = groupSave.getSaveResultType() != SaveResultType.NO_CHANGE;
        
        GroupContainer groupContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getGroupContainer();
        if (groupContainer.isCannotAddSelfUserCanEdit()) {
          if (cannotAddSelf && !groupContainer.isCannotAddSelfAssignedToGroup()) {
            MembershipCannotAddSelfToGroupHook.cannotAddSelfAssign(group);
            madeChange = true;
          } else if (!cannotAddSelf && groupContainer.isCannotAddSelfAssignedToGroup()) {
            MembershipCannotAddSelfToGroupHook.cannotAddSelfRevoke(group);
            madeChange = true;
          }
        }
        
        
        //set user lifecycle policy if it was submitted from the ui
        String newPolicyConfigId = request.getParameter("userLifecyclePolicy");
        boolean attributeAssignedOrDeleted = UserLifecycleService.savePolicyConfigOnGroup(group, newPolicyConfigId, loggedInSubject);
        if (attributeAssignedOrDeleted) {
          madeChange = true;
        }
        
        //set group types to edit
        List<GroupTypeForEdit> typesForEdit = groupContainer.getGroupTypesForEdit();
        
        Map<String, String> attributeDefNameNameToConfigId = new HashMap<>();
        
        for (GroupTypeForEdit typeForEdit: GrouperUtil.nonNull(typesForEdit)) {
          attributeDefNameNameToConfigId.put(typeForEdit.getAttributeDefName().getName(), typeForEdit.getConfigId());
        }
        
        Set<String> topLevelMarkersSelected = new HashSet<>();
        
        for (GroupTypeForEdit typeForEdit: GrouperUtil.nonNull(typesForEdit)) {
          
          if (StringUtils.isNotBlank(typeForEdit.getScopeString()) && 
              !topLevelMarkersSelected.contains(typeForEdit.getScopeString())) {
            continue;
          }
          
          String oldValue = typeForEdit.getValue();
          oldValue = StringUtils.trim(oldValue);
          
          String newValue = request.getParameter(typeForEdit.getConfigId()+"__name");
          newValue = StringUtils.trim(newValue);
          
          madeChange = true;
          if (typeForEdit.getFormElementType().equals("CHECKBOX")) {
            
            if (StringUtils.isNotBlank(newValue) && GrouperUtil.booleanValue(newValue)) {
              if (StringUtils.isBlank(typeForEdit.getScopeString())) {
                topLevelMarkersSelected.add(typeForEdit.getAttributeName());
              }
              if (StringUtils.equals(oldValue, newValue)) {
                continue;
              }
              group.getAttributeDelegate().assignAttribute(typeForEdit.getAttributeDefName());
            } else {
              group.getAttributeDelegate().removeAttribute(typeForEdit.getAttributeDefName());
            }
            
          } else if (typeForEdit.getFormElementType().equals("TEXTFIELD")) {
            
            if (StringUtils.isNotBlank(typeForEdit.getScopeString())) {
              // assignment on assignment
              AttributeDefName markerAttributeDefName = typeForEdit.getMarkerAttributeDefName();
              Set<AttributeAssign> assignments = group.getAttributeDelegate().retrieveAssignments(markerAttributeDefName);
              if (GrouperUtil.length(assignments) != 1) {
                continue;
              }
              
              if (StringUtils.isNotBlank(newValue)) {
                assignments.iterator().next().getAttributeValueDelegate()
                  .assignValue(typeForEdit.getAttributeDefName().getName(), newValue);
              } else {
                assignments.iterator().next().getAttributeDelegate().removeAttribute(typeForEdit.getAttributeDefName());
              }
              
            } else {
              if (StringUtils.isNotBlank(newValue)) {
                group.getAttributeValueDelegate().assignValue(typeForEdit.getAttributeDefName().getName(), newValue);
              } else {
                group.getAttributeDelegate().removeAttribute(typeForEdit.getAttributeDefName());
              }
            }
            
          }
          
        }
        
        //go to the view group screen
        guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Group.viewGroup&groupId=" + group.getId() + "')"));
    
        //lets show a success message on the new screen
        if (!madeChange) {
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.info, 
              TextContainer.retrieveFromRequest().getText().get("groupEditNoChangeNote")));
        } else {
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
              TextContainer.retrieveFromRequest().getText().get("groupEditSuccess")));
        }
      
  
      } catch (GrouperValidationException gve) {
        handleGrouperValidationException(guiResponseJs, gve);
        return;

      } catch (InsufficientPrivilegeException ipe) {
        
        LOG.warn("Insufficient privilege exception for group edit: " + SubjectHelper.getPretty(loggedInSubject), ipe);
        
        //dont change screens
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("groupCreateInsufficientPrivileges")));
        return;
  
      } catch (Exception sde) {
        
        LOG.warn("Error edit group: " + SubjectHelper.getPretty(loggedInSubject) + ", " + group, sde);

        if (GrouperUiUtils.vetoHandle(guiResponseJs, sde)) {
          return;
        }

        //dont change screens
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("groupEditError") 
            + ": " + GrouperUtil.xmlEscape(sde.getMessage(), true)));
  
        return;
  
      }
    
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * copy group
   * @param request
   * @param response
   */
  public void groupCopy(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();
      
      if (group == null) {
        return;
      }
  
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/group/groupCopy.jsp"));
  
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * only allow known audit types, since the value is displayed on the screen.  Unknown values behave like "group"
   * @param auditType
   * @return the audit type, or "group" if not recognized
   */
  private static String normalizeAuditType(String auditType) {
    if ("membership".equals(auditType) || "actions".equals(auditType) || "privileges".equals(auditType)) {
      return auditType;
    }
    return "group";
  }

  /**
   * view audits for group
   * @param request
   * @param response
   */
  public void viewAudits(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();
      
      if (group == null) {
        return;
      }
  
      GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
      grouperRequestContainer.getGroupContainer().setAuditType(normalizeAuditType(request.getParameter("auditType")));
      
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/group/groupViewAudits.jsp"));
      
      viewAuditsHelper(request, response, group);

    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * move group
   * @param request
   * @param response
   */
  public void groupMove(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();
      
      if (group == null) {
        return;
      }
  
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/group/groupMove.jsp"));
  
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * 
   * @param request
   * @param response
   */
  public void groupMoveSubmit(HttpServletRequest request, HttpServletResponse response) {
  
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();
    
      if (group == null) {
        return;
      }
  
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
      String parentFolderId = request.getParameter("parentFolderComboName");
      
      //just get what they typed in
      if (StringUtils.isBlank(parentFolderId)) {
        parentFolderId = request.getParameter("parentFolderComboNameDisplay");
      }
      
      boolean moveChangeAlternateNames = GrouperUtil.booleanValue(request.getParameter("moveChangeAlternateNames[]"), false);
      
      final Stem parentFolder = new StemFinder().assignPrivileges(NamingPrivilege.CREATE_PRIVILEGES)
          .assignSubject(loggedInSubject)
          .assignScope(parentFolderId).assignFindByUuidOrName(true).findStem();
      
      if (parentFolder == null) {
        
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("groupCopyCantFindParentStemId")));
        return;
        
      }
  
      //MCH 20131224: dont need this since we are searching by stemmed folders above
      
      try {
  
        //get the new folder that was created
        new GroupMove(group, parentFolder).assignAlternateName(moveChangeAlternateNames).save();
  
      } catch (InsufficientPrivilegeException ipe) {
        
        LOG.warn("Insufficient privilege exception for group move: " + SubjectHelper.getPretty(loggedInSubject), ipe);
        
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("groupMoveInsufficientPrivileges")));
        return;
  
      }
      
      //go to the view group screen
      guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Group.viewGroup&groupId=" + group.getId() + "')"));
  
      //lets show a success message on the new screen
      guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
          TextContainer.retrieveFromRequest().getText().get("groupMoveSuccess")));
      
      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, group);
  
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
   * 
   * @param request
   * @param response
   */
  public void groupCopySubmit(HttpServletRequest request, HttpServletResponse response) {
  
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();
    
      if (group == null) {
        return;
      }
  
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
      String displayExtension = request.getParameter("displayExtension");
      String extension = request.getParameter("extension");
  
      boolean copyGroupAttributes = GrouperUtil.booleanValue(request.getParameter("copyGroupAttributes[]"), false);
      boolean copyListMemberships = GrouperUtil.booleanValue(request.getParameter("copyListMemberships[]"), false);
      boolean copyGroupPrivileges = GrouperUtil.booleanValue(request.getParameter("copyGroupPrivileges[]"), false);
      boolean copyListMembershipsInOtherGroups = GrouperUtil.booleanValue(request.getParameter("copyListMembershipsInOtherGroups[]"), false);
      boolean copyPrivsInOtherGroups = GrouperUtil.booleanValue(request.getParameter("copyPrivsInOtherGroups[]"), false);
      
      String parentFolderId = request.getParameter("parentFolderComboName");
      
      //just get what they typed in
      if (StringUtils.isBlank(parentFolderId)) {
        parentFolderId = request.getParameter("parentFolderComboNameDisplay");
      }
      
      if (StringUtils.isBlank(extension)) {
        extension = group.getExtension();
      }
      
      if (StringUtils.isBlank(displayExtension)) {
        displayExtension = group.getDisplayExtension();
      }
      
      final Stem parentFolder = StringUtils.isBlank(parentFolderId) ? null : new StemFinder()
          .assignPrivileges(NamingPrivilege.CREATE_PRIVILEGES)
          .assignSubject(loggedInSubject)
          .assignScope(parentFolderId).assignFindByUuidOrName(true).findStem();
      
      if (parentFolder == null) {
        
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("groupCopyCantFindParentStemId")));
  
        return;
        
      }
  
      Group newGroup = null;
      
      try {
  
        //get the new folder that was created
        newGroup = new GroupCopy(group, parentFolder).copyAttributes(copyGroupAttributes)
            .copyListGroupAsMember(copyListMembershipsInOtherGroups)
            .copyListMembersOfGroup(copyListMemberships)
            .copyPrivilegesOfGroup(copyGroupPrivileges)
            .copyGroupAsPrivilege(copyPrivsInOtherGroups)
            .setDisplayExtension(displayExtension)
            .setExtension(extension).save();
  
      } catch (InsufficientPrivilegeException ipe) {
        
        LOG.warn("Insufficient privilege exception for group copy: " + SubjectHelper.getPretty(loggedInSubject), ipe);
        
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("groupCopyInsufficientPrivileges")));
        return;
  
      }
      
      guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Group.viewGroup&groupId=" + newGroup.getId() + "')"));
  
      //lets show a success message on the new screen
      guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
          TextContainer.retrieveFromRequest().getText().get("groupCopySuccess")));
      
      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, group);
      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, newGroup);
  
    } catch (RuntimeException re) {
      if (GrouperUiUtils.vetoHandle(GuiResponseJs.retrieveGuiResponseJs(), re)) {
        return;
      }
      throw re;
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  
  }

  /** logger */
  protected static final Log LOG = edu.internet2.middleware.grouper.util.GrouperUtil.getLog(UiV2Group.class);


  /**
   * get the group from the request
   * @param request
   * @param requirePrivilege (view is automatic)
   * @return the group finder result
   */
  public static RetrieveGroupHelperResult retrieveGroupHelper(HttpServletRequest request, Privilege requirePrivilege) {
    
    return retrieveGroupHelper(request, requirePrivilege, true);
    
  }

  /**
   * get the group from the request
   * @param request
   * @param requirePrivilege (view is automatic)
   * @param errorIfNotFound will put an error on the screen if nothing passed in
   * @return the group finder result
   */
  public static RetrieveGroupHelperResult retrieveGroupHelper(HttpServletRequest request, Privilege requirePrivilege, boolean errorIfNotFound) {
  
    //initialize the bean
    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
    
    RetrieveGroupHelperResult result = new RetrieveGroupHelperResult();
  
    GrouperSession grouperSession = GrouperSession.staticGrouperSession();

    GroupContainer groupContainer = grouperRequestContainer.getGroupContainer();

    Group group = null;
  
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

    
    
    String groupId = request.getParameter("groupId");
    String groupIndex = request.getParameter("groupIndex");
    String groupName = request.getParameter("groupName");
    
    boolean addedError = false;
    
    if (!StringUtils.isBlank(groupId)) {
      group = GroupFinder.findByUuid(grouperSession, groupId, false);
    } else if (!StringUtils.isBlank(groupName)) {
      group = GroupFinder.findByName(grouperSession, groupName, false);
    } else if (!StringUtils.isBlank(groupIndex)) {
      long idIndex = GrouperUtil.longValue(groupIndex);
      group = GroupFinder.findByIdIndexSecure(idIndex, false, null);
    } else {
      
      //if viewing a subject, and that subject is a group, just show the group screen
      Subject subject = UiV2Subject.retrieveSubjectHelper(request, false);
      if (subject != null && GrouperSourceAdapter.groupSourceId().equals(subject.getSourceId())) {
        group = GroupFinder.findByUuid(grouperSession, subject.getId(), false);
      } else {
        if (errorIfNotFound) {
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
              TextContainer.retrieveFromRequest().getText().get("groupCantFindGroupId")));
          
          addedError = true;
        }
      }
    }
  
    if (group != null) {
      groupContainer.setGuiGroup(new GuiGroup(group));      
      boolean privsOk = true;

      if (requirePrivilege != null) {
        if (requirePrivilege.equals(AccessPrivilege.ADMIN) && !groupContainer.isCanAdmin()) {
          if (errorIfNotFound) {
            guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
                TextContainer.retrieveFromRequest().getText().get("groupNotAllowedToAdminGroup")));
            addedError = true;
            }
          privsOk = false;
        }
        else if (requirePrivilege.equals(AccessPrivilege.VIEW) && !groupContainer.isCanView()) {
          if (errorIfNotFound) {
            guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
                TextContainer.retrieveFromRequest().getText().get("groupNotAllowedToViewGroup")));
            addedError = true;
          }
          privsOk = false;
        }
        else if (requirePrivilege.equals(AccessPrivilege.READ) && !groupContainer.isCanRead()) {
          if (errorIfNotFound) {
            guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
                TextContainer.retrieveFromRequest().getText().get("groupNotAllowedToReadGroup")));
            addedError = true;
          }
          privsOk = false;
        } else if (requirePrivilege.equals(AccessPrivilege.OPTIN) && !groupContainer.isCanOptin()) {
          if (errorIfNotFound) {
            guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
                TextContainer.retrieveFromRequest().getText().get("groupNotAllowedToOptinGroup")));
            addedError = true;
          }
          privsOk = false;
        } else if (requirePrivilege.equals(AccessPrivilege.OPTOUT) && !groupContainer.isCanOptout()) {
          if (errorIfNotFound) {
            guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
                TextContainer.retrieveFromRequest().getText().get("groupNotAllowedToOptoutGroup")));
            addedError = true;
          }
          privsOk = false;
        } else if (requirePrivilege.equals(AccessPrivilege.UPDATE) && !groupContainer.isCanUpdate()) {
          if (errorIfNotFound) {
            guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
                TextContainer.retrieveFromRequest().getText().get("groupNotAllowedToUpdateGroup")));
            addedError = true;
          }
          privsOk = false;
        }  
      }
      
      if (privsOk) {
        result.setGroup(group);
        
        List<GrouperObjectTypesAttributeValue> attributeValuesForGroup = GrouperObjectTypesConfiguration.getGrouperObjectTypesAttributeValues(group);
        grouperRequestContainer.getObjectTypeContainer().setGuiConfiguredGrouperObjectTypesAttributeValues(GuiGrouperObjectTypesAttributeValue.convertFromGrouperObjectTypesAttributeValues(attributeValuesForGroup));
        
        GrouperLoaderContainer grouperLoaderContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getGrouperLoaderContainer();

        boolean canSeeLoader = grouperLoaderContainer.isCanSeeLoader();
        if (canSeeLoader) {
          UiV2GrouperLoader.setupLoaderManagedGroup(group, grouperLoaderContainer);
        }
        
      }

    } else {
      
      if (!addedError && (!StringUtils.isBlank(groupId) || !StringUtils.isBlank(groupName) || !StringUtils.isBlank(groupIndex))) {
        result.setAddedError(true);
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("groupCantFindGroup")));
        addedError = true;
      }
      
    }
    result.setAddedError(addedError);
  
    //go back to the main screen, cant find group
    if (addedError && errorIfNotFound) {
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/index/indexMain.jsp"));
    }

    return result;
  }

  
  
  /**
   * this groups memberships
   * @param request
   * @param response
   */
  public void thisGroupsMemberships(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();
      
      if (group == null) {
        return;
      }
  
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/group/thisGroupsMemberships.jsp"));
      filterThisGroupsMembershipsHelper(request, response, group);

    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * the filter button was pressed of this groups memberships screen, 
   * or paging or sorting, or view Group or something
   * @param request
   * @param response
   * @param group 
   */
  private void filterThisGroupsMembershipsHelper(HttpServletRequest request, HttpServletResponse response, Group group) {
    
    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
    
    String filterText = request.getParameter("filterText");
    GroupContainer groupContainer = grouperRequestContainer.getGroupContainer();
    
    //if filtering by subjects that have a certain type
    String membershipTypeString = request.getParameter("membershipType");
    MembershipType membershipType = null;
    if (!StringUtils.isBlank(membershipTypeString)) {
      membershipType = MembershipType.valueOfIgnoreCase(membershipTypeString, true);
    }

    GuiPaging guiPaging = groupContainer.getGuiPaging();
    QueryOptions queryOptions = new QueryOptions();
    
    GrouperPagingTag2.processRequest(request, guiPaging, queryOptions);
    
    MembershipFinder membershipFinder = new MembershipFinder()
      .addMemberId(group.toMember().getId())
      .assignCheckSecurity(true)
      .assignHasFieldForGroup(true)
      .assignEnabled(true)
      .assignHasMembershipTypeForGroup(true)
      .assignQueryOptionsForGroup(queryOptions)
      .assignSplitScopeForGroup(true);
    
    if (membershipType != null) {
      membershipFinder.assignMembershipType(membershipType);
    }
  
    if (!StringUtils.isBlank(filterText)) {
      membershipFinder.assignScopeForGroup(filterText);
    }
  
    //set of subjects, and what memberships each subject has
    Set<MembershipSubjectContainer> results = membershipFinder
        .findMembershipResult().getMembershipSubjectContainers();
  
    groupContainer.setGuiMembershipSubjectContainers(GuiMembershipSubjectContainer.convertFromMembershipSubjectContainers(results));
    
    guiPaging.setTotalRecordCount(queryOptions.getQueryPaging().getTotalRecordCount());
    
    guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#thisGroupsMembershipsFilterResultsId", 
        "/WEB-INF/grouperUi2/group/thisGroupsMembershipsContents.jsp"));
  
  }

  /**
   * the remove members button was pressed
   * @param request
   * @param response
   */
  public void removeMembers(HttpServletRequest request, HttpServletResponse response) {
  
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
  
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
      final Group group = retrieveGroupHelper(request, AccessPrivilege.UPDATE).getGroup();
  
      if (group == null) {
        return;
      }
  
      final Set<String> membershipsIds = new HashSet<String>();
      
      for (int i=0;i<1000;i++) {
        String membershipId = request.getParameter("membershipRow_" + i + "[]");
        if (!StringUtils.isBlank(membershipId)) {
          membershipsIds.add(membershipId);
        }
      }
  
      if (membershipsIds.size() == 0) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("groupMembershipsRemoveNoSubjectSelects")));
        return;
      }
      final int[] successes = new int[]{0};
      final int[] failures = new int[]{0};
      
      final int[] count = new int[]{0};
      
      //subject has update, so this operation as root in case removing affects the membership
      GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {
        
        public Object callback(GrouperSession grouperSession2) throws GrouperSessionException {
          for (String membershipId : membershipsIds) {
            try {
              Membership membership = new MembershipFinder().addMembershipId(membershipId).findMembership(false);
              
              if (membership == null) {
                continue;
              }
              Member member = membership.getMember();
              group.deleteMember(member, false);
              
              if (count[0]++ < 5 && group.canHavePrivilege(loggedInSubject, AccessPrivilege.VIEW.getName(), false)) {
                GrouperUserDataApi.recentlyUsedMemberAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
                    loggedInSubject, member);

              }
              
              successes[0]++;
            } catch (Exception e) {
              LOG.warn("Error with membership: " + membershipId + ", user: " + loggedInSubject, e);
              failures[0]++;
            }
          }
          
          if (group.canHavePrivilege(loggedInSubject, AccessPrivilege.VIEW.getName(), false)) {
            GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
              loggedInSubject, group);
          }
          
          return null;
        }
      });
      
      GrouperRequestContainer.retrieveFromRequestOrCreate().getGroupContainer().setSuccessCount(successes[0]);
      GrouperRequestContainer.retrieveFromRequestOrCreate().getGroupContainer().setFailureCount(failures[0]);


      if (!group.canHavePrivilege(loggedInSubject, AccessPrivilege.UPDATE.getName(), false) 
          || !group.canHavePrivilege(loggedInSubject, AccessPrivilege.READ.getName(), false)) {
        guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Main.indexMain')"));
      } else {
        filterHelper(request, response, group);
      }
      
      //put this after redirect
      if (failures[0] > 0) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("groupDeleteMembersErrors")));
      } else {
        if (successes[0] > 0 && GrouperUtil.checkIfMembershipsMayPropagate(Collections.singleton(group))) {
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
              TextContainer.retrieveFromRequest().getText().get("groupDeleteMembersSuccessesButPropagating")));
        } else {
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
              TextContainer.retrieveFromRequest().getText().get("groupDeleteMembersSuccesses"))); 
        }
      }
      
      GrouperLoaderContainer grouperLoaderContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getGrouperLoaderContainer();
      if (grouperLoaderContainer.isLoaderGroup()) {
        guiResponseJs.addAction(GuiScreenAction.newMessageAppend(GuiMessageType.info, 
            TextContainer.retrieveFromRequest().getText().get("loaderGroupDirectMembershipAddRemoveWarning")));
      }
     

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
   * this groups group privileges
   * @param request
   * @param response
   */
  public void thisGroupsGroupPrivileges(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();
      
      if (group == null) {
        return;
      }
  
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/group/thisGroupsGroupPrivileges.jsp"));
      filterThisGroupsGroupPrivilegesHelper(request, response, group);
  
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * the filter button for this groups privileges was pressed, or paging or sorting or something
   * @param request
   * @param response
   */
  public void filterThisGroupsGroupPrivileges(HttpServletRequest request, HttpServletResponse response) {
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
    
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
  
      Group group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();
      
      if (group == null) {
        return;
      }
  
      filterThisGroupsGroupPrivilegesHelper(request, response, group);

    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

  }

  /**
   * the filter button was pressed of this groups group privileges screen, 
   * or paging or sorting, or view Group or something
   * @param request
   * @param response
   * @param group 
   */
  private void filterThisGroupsGroupPrivilegesHelper(HttpServletRequest request, HttpServletResponse response, Group group) {

    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();

    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

    //if filtering text in subjects
    String privilegeFilterText = request.getParameter("privilegeFilterText");
    
    String privilegeFieldName = request.getParameter("privilegeField");
    
    Field privilegeField = null;
    if (!StringUtils.isBlank(privilegeFieldName)) {
      privilegeField = FieldFinder.find(privilegeFieldName, true);
    }
    
    //if filtering by subjects that have a certain type
    String membershipTypeString = request.getParameter("privilegeMembershipType");
    MembershipType membershipType = null;
    if (!StringUtils.isBlank(membershipTypeString)) {
      membershipType = MembershipType.valueOfIgnoreCase(membershipTypeString, true);
    }
    
    GuiPaging guiPaging = grouperRequestContainer.getGroupContainer().getPrivilegeGuiPaging();
    QueryOptions queryOptions = new QueryOptions();
    
    GrouperPagingTag2.processRequest(request, guiPaging, queryOptions); 
    
    MembershipFinder membershipFinder = new MembershipFinder()
      .addSubject(group.toSubject()).assignCheckSecurity(true)
      .assignFieldType(FieldType.ACCESS)
      .assignEnabled(true)
      .assignHasFieldForGroup(true)
      .assignHasMembershipTypeForGroup(true)
      .assignQueryOptionsForGroup(queryOptions)
      .assignSplitScopeForGroup(true);
    
    if (membershipType != null) {
      membershipFinder.assignMembershipType(membershipType);
    }

    if (privilegeField != null) {
      membershipFinder.assignField(privilegeField);
      membershipFinder.assignIncludeInheritedPrivileges(true);
    }

    if (!StringUtils.isBlank(privilegeFilterText)) {
      membershipFinder.assignScopeForGroup(privilegeFilterText);
    }

    //set of subjects, and what privs each subject has
    Set<MembershipSubjectContainer> results = membershipFinder
        .findMembershipResult().getMembershipSubjectContainers();

    MembershipSubjectContainer.considerAccessPrivilegeInheritance(results);

    grouperRequestContainer.getGroupContainer().setPrivilegeGuiMembershipSubjectContainers(
        GuiMembershipSubjectContainer.convertFromMembershipSubjectContainers(results));

    guiPaging.setTotalRecordCount(queryOptions.getQueryPaging().getTotalRecordCount());

    guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#thisGroupsGroupPrivilegesFilterResultsId", 
        "/WEB-INF/grouperUi2/group/thisGroupsGroupPrivilegesContents.jsp"));

  }

  /**
   * assign or remove a privilege from a group, on this groups privileges
   * @param request
   * @param response
   */
  public void thisGroupsPrivilegesAssignPrivilege(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
    
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
      Group group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();
  
      if (group == null) {
        return;
      }
  
      //?assign=false&groupId=${grouperRequestContainer.groupContainer.guiGroup.stem.id}&fieldName=${fieldName}&memberId=${guiMembershipSubjectContainer.guiMember.member.uuid}
      String assignString = request.getParameter("assign");
      boolean assign = GrouperUtil.booleanValue(assignString);
      String fieldName = request.getParameter("fieldName");
      String parentGroupId = request.getParameter("parentGroupId");
  
      Group parentGroup = GroupFinder.findByUuid(grouperSession, parentGroupId, false);
      
      if (parentGroup == null || !parentGroup.canHavePrivilege(loggedInSubject, AccessPrivilege.ADMIN.getName(), false)) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
            TextContainer.retrieveFromRequest().getText().get("groupNotAllowedToAdminAnotherGroup")));
        filterThisGroupsGroupPrivilegesHelper(request, response, group);
        return;
      }
      
      Privilege privilege = AccessPrivilege.listToPriv(fieldName);
      
      if (privilege == null) {
        throw new RuntimeException("Why is privilege not found???? " + fieldName);
      }
      
      //if someone revoked in the meantime, who cares...
      if (assign) {
        parentGroup.grantPriv(group.toSubject(), privilege, false);
        
        //set a success message
        //messes up screen
        //guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
        //    TextContainer.retrieveFromRequest().getText().get("stemSuccessGrantedPrivilege")));
        
      } else {
        parentGroup.revokePriv(group.toSubject(), privilege, false);
        
        //messes up screen
        //set a success message
        //guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
        //    TextContainer.retrieveFromRequest().getText().get("stemSuccessRevokedPrivilege")));
      }
  
      filterThisGroupsGroupPrivilegesHelper(request, response, group);
  
      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, group);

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
   * submit the main form on the this groups privilege screen which can do batch operations on a number of rows
   * @param request
   * @param response
   */
  public void thisGroupsPrivilegesAssignPrivilegeBatch(HttpServletRequest request, HttpServletResponse response) {
  
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
    
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
      Group group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();
  
      if (group == null) {
        return;
      }
        
      String groupPrivilegeBatchUpdateOperation = request.getParameter("groupPrivilegeBatchUpdateOperation");
      Pattern operationPattern = Pattern.compile("^(assign|revoke)_(.*)$");
      Matcher operationMatcher = operationPattern.matcher(groupPrivilegeBatchUpdateOperation);
      if (!operationMatcher.matches()) {
        throw new RuntimeException("Invalid submission, should have a valid operation: '" + groupPrivilegeBatchUpdateOperation + "'");
      }
      
      String assignOrRevokeString = operationMatcher.group(1);
      boolean assign = StringUtils.equals("assign", assignOrRevokeString);
      if (!assign && !StringUtils.equals("revoke", assignOrRevokeString)) {
        throw new RuntimeException("Cant find assign or revoke: '" + assignOrRevokeString + "'");
      }
      String fieldName = operationMatcher.group(2);
      
      boolean assignAll = StringUtils.equals(fieldName, "all");
      boolean readersUpdaters = StringUtils.equals(fieldName, "readersUpdaters");
      
      //lets see how many are on a page
      int pageSize = GrouperPagingTag2.pageSize(request);
      
      //lets loop and get all the checkboxes
      Set<Group> parentGroups = new LinkedHashSet<Group>();
      
      //loop through all the checkboxes and collect all the groups
      for (int i=0;i<pageSize;i++) {
        String parentGroupId = request.getParameter("privilegeSubjectRow_" + i + "[]");
        if (!StringUtils.isBlank(parentGroupId)) {
          
          Group parentGroup = GroupFinder.findByUuid(grouperSession, parentGroupId, false);
          
          if (parentGroup != null && parentGroup.canHavePrivilege(loggedInSubject, AccessPrivilege.ADMIN.getName(), false)) {
            parentGroups.add(parentGroup);
          }
        }
      }
  
      if (GrouperUtil.length(parentGroups) == 0) {
  
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("thisGroupsPrivilegesErrorGroupRequired")));
        guiResponseJs.addAction(GuiScreenAction.newScript("guiScrollTop()"));
        filterThisGroupsGroupPrivilegesHelper(request, response, group);
        return;
      }
      
      int changes = 0;
      
      Privilege[] privileges = assignAll ? (assign ? new Privilege[]{  
          AccessPrivilege.listToPriv(Field.FIELD_NAME_ADMINS)} : new Privilege[]{  
          AccessPrivilege.listToPriv(Field.FIELD_NAME_ADMINS),
          AccessPrivilege.listToPriv(Field.FIELD_NAME_GROUP_ATTR_READERS),
          AccessPrivilege.listToPriv(Field.FIELD_NAME_GROUP_ATTR_UPDATERS),
          AccessPrivilege.listToPriv(Field.FIELD_NAME_OPTOUTS),
          AccessPrivilege.listToPriv(Field.FIELD_NAME_READERS),
          AccessPrivilege.listToPriv(Field.FIELD_NAME_VIEWERS),
          AccessPrivilege.listToPriv(Field.FIELD_NAME_UPDATERS),
          AccessPrivilege.listToPriv(Field.FIELD_NAME_OPTINS)
          } ) : (readersUpdaters ? new Privilege[]{AccessPrivilege.listToPriv(Field.FIELD_NAME_READERS),
              AccessPrivilege.listToPriv(Field.FIELD_NAME_UPDATERS)
          } : new Privilege[]{AccessPrivilege.listToPriv(fieldName)});
      
      for (Group parentGroup : parentGroups) {
        
        for (Privilege privilege : privileges) {
          if (assign) {
            changes += parentGroup.grantPriv(group.toSubject(), privilege, false) ? 1 : 0;
          } else {
            changes += parentGroup.revokePriv(group.toSubject(), privilege, false) ? 1 : 0;
          }
        }
      }
      
      if (changes > 0) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
            TextContainer.retrieveFromRequest().getText().get(
                assign ? "groupSuccessGrantedPrivileges" : "groupSuccessRevokedPrivileges")));
      } else {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.info, 
            TextContainer.retrieveFromRequest().getText().get(
                assign ? "groupNoteNoGrantedPrivileges" : "groupNoteNoRevokedPrivileges")));
        
      }
      guiResponseJs.addAction(GuiScreenAction.newScript("guiScrollTop()"));
  
      filterThisGroupsGroupPrivilegesHelper(request, response, group);
  
      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, group);

    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  
  }

  /**
   * the filter button for this groups stem privileges was pressed, or paging or sorting or something
   * @param request
   * @param response
   */
  public void filterThisGroupsStemPrivileges(HttpServletRequest request, HttpServletResponse response) {
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
    
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
  
      Group group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();
      
      if (group == null) {
        return;
      }
  
      filterThisGroupsStemPrivilegesHelper(request, response, group);
  
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  
  }

  /**
   * the filter button was pressed of this groups stem privileges screen, 
   * or paging or sorting, or view Group or something
   * @param request
   * @param response
   * @param group 
   */
  private void filterThisGroupsStemPrivilegesHelper(HttpServletRequest request, HttpServletResponse response, Group group) {
  
    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
  
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
    //if filtering text in subjects
    String privilegeFilterText = request.getParameter("privilegeFilterText");
    
    String privilegeFieldName = request.getParameter("privilegeField");
    
    Field privilegeField = null;
    if (!StringUtils.isBlank(privilegeFieldName)) {
      privilegeField = FieldFinder.find(privilegeFieldName, true);
    }
    
    //if filtering by subjects that have a certain type
    String membershipTypeString = request.getParameter("privilegeMembershipType");
    MembershipType membershipType = null;
    if (!StringUtils.isBlank(membershipTypeString)) {
      membershipType = MembershipType.valueOfIgnoreCase(membershipTypeString, true);
    }
    
    GuiPaging guiPaging = grouperRequestContainer.getGroupContainer().getPrivilegeGuiPaging();
    QueryOptions queryOptions = new QueryOptions();
    GrouperPagingTag2.processRequest(request, guiPaging, queryOptions); 
      
    MembershipFinder membershipFinder = new MembershipFinder()
      .addSubject(group.toSubject()).assignCheckSecurity(true)
      .assignFieldType(FieldType.NAMING)
      .assignEnabled(true)
      .assignHasFieldForStem(true)
      .assignHasMembershipTypeForStem(true)
      .assignQueryOptionsForStem(queryOptions)
      .assignSplitScopeForStem(true);
    
    if (membershipType != null) {
      membershipFinder.assignMembershipType(membershipType);
    }
  
    if (privilegeField != null) {
      membershipFinder.assignField(privilegeField);
      membershipFinder.assignIncludeInheritedPrivileges(true);
    }
  
    if (!StringUtils.isBlank(privilegeFilterText)) {
      membershipFinder.assignScopeForStem(privilegeFilterText);
    }
  
    //set of subjects, and what privs each subject has
    Set<MembershipSubjectContainer> results = membershipFinder
        .findMembershipResult().getMembershipSubjectContainers();
  
    //inherit from grouperAll or Groupersystem or privilege inheritance
    MembershipSubjectContainer.considerNamingPrivilegeInheritance(results);
  
    grouperRequestContainer.getGroupContainer().setPrivilegeGuiMembershipSubjectContainers(
        GuiMembershipSubjectContainer.convertFromMembershipSubjectContainers(results));
  
    guiPaging.setTotalRecordCount(queryOptions.getQueryPaging().getTotalRecordCount());
  
    guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#thisGroupsStemPrivilegesFilterResultsId", 
        "/WEB-INF/grouperUi2/group/thisGroupsStemPrivilegesContents.jsp"));
  
  }

  /**
   * this groups stem privileges
   * @param request
   * @param response
   */
  public void thisGroupsStemPrivileges(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();
      
      if (group == null) {
        return;
      }
  
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/group/thisGroupsStemPrivileges.jsp"));
      filterThisGroupsStemPrivilegesHelper(request, response, group);
  
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * assign or remove a privilege from a stem, on this groups privileges
   * @param request
   * @param response
   */
  public void thisGroupsPrivilegesAssignStemPrivilege(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
    
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
      Group group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();
  
      if (group == null) {
        return;
      }
  
      //?assign=false&groupId=${grouperRequestContainer.groupContainer.guiGroup.stem.id}&fieldName=${fieldName}&memberId=${guiMembershipSubjectContainer.guiMember.member.uuid}
      String assignString = request.getParameter("assign");
      boolean assign = GrouperUtil.booleanValue(assignString);
      String fieldName = request.getParameter("fieldName");
      String parentStemId = request.getParameter("parentStemId");
  
      Stem parentStem = StemFinder.findByUuid(grouperSession, parentStemId, false);
      
      if (parentStem == null || !parentStem.canHavePrivilege(loggedInSubject, NamingPrivilege.STEM_ADMIN.getName(), false)) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
            TextContainer.retrieveFromRequest().getText().get("groupNotAllowedToAdminAnotherStem")));
        filterThisGroupsGroupPrivilegesHelper(request, response, group);
        return;
      }
      
      Privilege privilege = NamingPrivilege.listToPriv(fieldName);
      
      if (privilege == null) {
        throw new RuntimeException("Why is privilege not found???? " + fieldName);
      }
      
      //if someone revoked in the meantime, who cares...
      if (assign) {
        parentStem.grantPriv(group.toSubject(), privilege, false);
        
        //set a success message
        //messes up screen
        //guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
        //    TextContainer.retrieveFromRequest().getText().get("stemSuccessGrantedPrivilege")));
        
      } else {
        parentStem.revokePriv(group.toSubject(), privilege, false);
        
        //messes up screen
        //set a success message
        //guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
        //    TextContainer.retrieveFromRequest().getText().get("stemSuccessRevokedPrivilege")));
      }
  
      filterThisGroupsStemPrivilegesHelper(request, response, group);
  
      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, group);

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
   * submit the main form on the this groups stem privilege screen which can do batch operations on a number of rows
   * @param request
   * @param response
   */
  public void thisGroupsPrivilegesAssignStemPrivilegeBatch(HttpServletRequest request, HttpServletResponse response) {
  
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
    
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
      Group group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();
  
      if (group == null) {
        return;
      }
        
      String groupPrivilegeBatchUpdateOperation = request.getParameter("groupPrivilegeBatchUpdateOperation");
      Pattern operationPattern = Pattern.compile("^(assign|revoke)_(.*)$");
      Matcher operationMatcher = operationPattern.matcher(groupPrivilegeBatchUpdateOperation);
      if (!operationMatcher.matches()) {
        throw new RuntimeException("Invalid submission, should have a valid operation: '" + groupPrivilegeBatchUpdateOperation + "'");
      }
      
      String assignOrRevokeString = operationMatcher.group(1);
      boolean assign = StringUtils.equals("assign", assignOrRevokeString);
      if (!assign && !StringUtils.equals("revoke", assignOrRevokeString)) {
        throw new RuntimeException("Cant find assign or revoke: '" + assignOrRevokeString + "'");
      }
      String fieldName = operationMatcher.group(2);
      
      boolean assignAll = StringUtils.equals(fieldName, "all");
      
      //lets see how many are on a page
      int pageSize = GrouperPagingTag2.pageSize(request);
      
      //lets loop and get all the checkboxes
      Set<Stem> parentStems = new LinkedHashSet<Stem>();
      
      //loop through all the checkboxes and collect all the groups
      for (int i=0;i<pageSize;i++) {
        String parentStemId = request.getParameter("privilegeSubjectRow_" + i + "[]");
        if (!StringUtils.isBlank(parentStemId)) {
          
          Stem parentStem = StemFinder.findByUuid(grouperSession, parentStemId, false);
          
          if (parentStem != null && parentStem.canHavePrivilege(loggedInSubject, NamingPrivilege.STEM_ADMIN.getName(), false)) {
            parentStems.add(parentStem);
          }
        }
      }
  
      if (GrouperUtil.length(parentStems) == 0) {
  
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("thisGroupsPrivilegesErrorStemRequired")));
        guiResponseJs.addAction(GuiScreenAction.newScript("guiScrollTop()"));
        filterThisGroupsStemPrivilegesHelper(request, response, group);
        return;
      }
      
      int changes = 0;
      
      Privilege[] privileges = assignAll ? (assign ? new Privilege[]{  
          NamingPrivilege.listToPriv(Field.FIELD_NAME_STEM_ADMINS)} : new Privilege[]{  
            NamingPrivilege.listToPriv(Field.FIELD_NAME_STEM_ADMINS),
            NamingPrivilege.listToPriv(Field.FIELD_NAME_CREATORS),
            NamingPrivilege.listToPriv(Field.FIELD_NAME_STEM_ATTR_READERS),
            NamingPrivilege.listToPriv(Field.FIELD_NAME_STEM_ATTR_UPDATERS)
          } ) : new Privilege[]{NamingPrivilege.listToPriv(fieldName)};
      
      for (Stem parentStem : parentStems) {
        
        for (Privilege privilege : privileges) {
          if (assign) {
            changes += parentStem.grantPriv(group.toSubject(), privilege, false) ? 1 : 0;
          } else {
            changes += parentStem.revokePriv(group.toSubject(), privilege, false) ? 1 : 0;
          }
        }
      }
      
      if (changes > 0) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
            TextContainer.retrieveFromRequest().getText().get(
                assign ? "groupSuccessGrantedPrivileges" : "groupSuccessRevokedPrivileges")));
      } else {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.info, 
            TextContainer.retrieveFromRequest().getText().get(
                assign ? "groupNoteNoGrantedPrivileges" : "groupNoteNoRevokedPrivileges")));
        
      }
      guiResponseJs.addAction(GuiScreenAction.newScript("guiScrollTop()"));
  
      filterThisGroupsStemPrivilegesHelper(request, response, group);
  
      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, group);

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
   * the filter button for this groups attribute def privileges was pressed, or paging or sorting or something
   * @param request
   * @param response
   */
  public void filterThisGroupsAttributeDefPrivileges(HttpServletRequest request, HttpServletResponse response) {
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
    
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
  
      Group group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();
      
      if (group == null) {
        return;
      }
  
      filterThisGroupsAttributeDefPrivilegesHelper(request, response, group);
  
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  
  }

  /**
   * the filter button was pressed of this groups attributeDef privileges screen, 
   * or paging or sorting
   * @param request
   * @param response
   * @param group 
   */
  private void filterThisGroupsAttributeDefPrivilegesHelper(HttpServletRequest request, HttpServletResponse response, Group group) {
  
    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
  
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
    //if filtering text in subjects
    String privilegeFilterText = request.getParameter("privilegeFilterText");
    
    String privilegeFieldName = request.getParameter("privilegeField");
    
    Field privilegeField = null;
    if (!StringUtils.isBlank(privilegeFieldName)) {
      privilegeField = FieldFinder.find(privilegeFieldName, true);
    }
    
    //if filtering by subjects that have a certain type
    String membershipTypeString = request.getParameter("privilegeMembershipType");
    MembershipType membershipType = null;
    if (!StringUtils.isBlank(membershipTypeString)) {
      membershipType = MembershipType.valueOfIgnoreCase(membershipTypeString, true);
    }
    
    GuiPaging guiPaging = grouperRequestContainer.getGroupContainer().getPrivilegeGuiPaging();
    QueryOptions queryOptions = new QueryOptions();

    GrouperPagingTag2.processRequest(request, guiPaging, queryOptions); 
    
    MembershipFinder membershipFinder = new MembershipFinder()
      .addSubject(group.toSubject()).assignCheckSecurity(true)
      .assignFieldType(FieldType.ATTRIBUTE_DEF)
      .assignEnabled(true)
      .assignHasFieldForAttributeDef(true)
      .assignHasMembershipTypeForAttributeDef(true)
      .assignQueryOptionsForAttributeDef(queryOptions)
      .assignSplitScopeForAttributeDef(true);
    
    if (membershipType != null) {
      membershipFinder.assignMembershipType(membershipType);
    }
  
    if (privilegeField != null) {
      membershipFinder.assignField(privilegeField);
      membershipFinder.assignIncludeInheritedPrivileges(true);
    }
  
    if (!StringUtils.isBlank(privilegeFilterText)) {
      membershipFinder.assignScopeForAttributeDef(privilegeFilterText);
    }
  
    //set of subjects, and what privs each subject has
    Set<MembershipSubjectContainer> results = membershipFinder
        .findMembershipResult().getMembershipSubjectContainers();
  
    //inherit from grouperAll or Groupersystem or privilege inheritance
    MembershipSubjectContainer.considerAttributeDefPrivilegeInheritance(results);
  
    grouperRequestContainer.getGroupContainer().setPrivilegeGuiMembershipSubjectContainers(
        GuiMembershipSubjectContainer.convertFromMembershipSubjectContainers(results));
  
    guiPaging.setTotalRecordCount(queryOptions.getQueryPaging().getTotalRecordCount());
  
    guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#thisGroupsAttributeDefPrivilegesFilterResultsId", 
        "/WEB-INF/grouperUi2/group/thisGroupsAttributeDefPrivilegesContents.jsp"));
  
  }

  /**
   * assign or remove a privilege from a group, on this groups privileges
   * @param request
   * @param response
   */
  public void thisGroupsPrivilegesAssignAttributeDefPrivilege(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
    
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
      Group group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();
  
      if (group == null) {
        return;
      }
  
      //?assign=false&groupId=${grouperRequestContainer.groupContainer.guiGroup.stem.id}&fieldName=${fieldName}&memberId=${guiMembershipSubjectContainer.guiMember.member.uuid}
      String assignString = request.getParameter("assign");
      boolean assign = GrouperUtil.booleanValue(assignString);
      String fieldName = request.getParameter("fieldName");
      String parentAttributeDefId = request.getParameter("parentAttributeDefId");
  
      AttributeDef parentAttributeDef = AttributeDefFinder.findById(parentAttributeDefId, false);
      
      if (parentAttributeDef == null || !parentAttributeDef.getPrivilegeDelegate().canHavePrivilege(loggedInSubject, 
          AttributeDefPrivilege.ATTR_ADMIN.getName(), false)) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
            TextContainer.retrieveFromRequest().getText().get("groupNotAllowedToAdminAnotherAttributeDef")));
        filterThisGroupsAttributeDefPrivilegesHelper(request, response, group);
        return;
      }
      
      Privilege privilege = AttributeDefPrivilege.listToPriv(fieldName);
      
      if (privilege == null) {
        throw new RuntimeException("Why is privilege not found???? " + fieldName);
      }
      
      //if someone revoked in the meantime, who cares...
      if (assign) {
        parentAttributeDef.getPrivilegeDelegate().grantPriv(group.toSubject(), privilege, false);
        
        //set a success message
        //messes up screen
        //guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
        //    TextContainer.retrieveFromRequest().getText().get("stemSuccessGrantedPrivilege")));
        
      } else {
        parentAttributeDef.getPrivilegeDelegate().revokePriv(group.toSubject(), privilege, false);
        
        //messes up screen
        //set a success message
        //guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
        //    TextContainer.retrieveFromRequest().getText().get("stemSuccessRevokedPrivilege")));
      }
  
      filterThisGroupsAttributeDefPrivilegesHelper(request, response, group);
  
      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, group);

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
   * submit the main form on the this groups privilege screen which can do batch operations on a number of rows
   * @param request
   * @param response
   */
  public void thisGroupsPrivilegesAssignAttributeDefPrivilegeBatch(HttpServletRequest request, HttpServletResponse response) {
  
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
    
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
      Group group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();
  
      if (group == null) {
        return;
      }
        
      String groupPrivilegeBatchUpdateOperation = request.getParameter("groupPrivilegeBatchUpdateOperation");
      Pattern operationPattern = Pattern.compile("^(assign|revoke)_(.*)$");
      Matcher operationMatcher = operationPattern.matcher(groupPrivilegeBatchUpdateOperation);
      if (!operationMatcher.matches()) {
        throw new RuntimeException("Invalid submission, should have a valid operation: '" + groupPrivilegeBatchUpdateOperation + "'");
      }
      
      String assignOrRevokeString = operationMatcher.group(1);
      boolean assign = StringUtils.equals("assign", assignOrRevokeString);
      if (!assign && !StringUtils.equals("revoke", assignOrRevokeString)) {
        throw new RuntimeException("Cant find assign or revoke: '" + assignOrRevokeString + "'");
      }
      String fieldName = operationMatcher.group(2);
      
      boolean assignAll = StringUtils.equals(fieldName, "all");
      boolean readersUpdaters = StringUtils.equals(fieldName, "readersUpdaters");
      
      //lets see how many are on a page
      int pageSize = GrouperPagingTag2.pageSize(request);
      
      //lets loop and get all the checkboxes
      Set<AttributeDef> parentAttributeDefs = new LinkedHashSet<AttributeDef>();
      
      //loop through all the checkboxes and collect all the groups
      for (int i=0;i<pageSize;i++) {
        String parentAttributeDefId = request.getParameter("privilegeSubjectRow_" + i + "[]");
        if (!StringUtils.isBlank(parentAttributeDefId)) {
          
          AttributeDef parentAttributeDef = AttributeDefFinder.findById(parentAttributeDefId, false);
          
          if (parentAttributeDef != null && parentAttributeDef.getPrivilegeDelegate().canHavePrivilege(loggedInSubject, AttributeDefPrivilege.ATTR_ADMIN.getName(), false)) {
            parentAttributeDefs.add(parentAttributeDef);
          }
        }
      }
  
      if (GrouperUtil.length(parentAttributeDefs) == 0) {
  
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("thisGroupsPrivilegesErrorAttributeDefRequired")));
        guiResponseJs.addAction(GuiScreenAction.newScript("guiScrollTop()"));
        filterThisGroupsAttributeDefPrivilegesHelper(request, response, group);
        return;
      }
      
      int changes = 0;
      
      Privilege[] privileges = assignAll ? (assign ? new Privilege[]{  
          AttributeDefPrivilege.listToPriv(Field.FIELD_NAME_ATTR_ADMINS)} : new Privilege[]{  
            AttributeDefPrivilege.listToPriv(Field.FIELD_NAME_ATTR_ADMINS),
            AttributeDefPrivilege.listToPriv(Field.FIELD_NAME_ATTR_DEF_ATTR_READERS),
            AttributeDefPrivilege.listToPriv(Field.FIELD_NAME_ATTR_DEF_ATTR_UPDATERS),
            AttributeDefPrivilege.listToPriv(Field.FIELD_NAME_ATTR_OPTOUTS),
            AttributeDefPrivilege.listToPriv(Field.FIELD_NAME_ATTR_READERS),
            AttributeDefPrivilege.listToPriv(Field.FIELD_NAME_ATTR_VIEWERS),
            AttributeDefPrivilege.listToPriv(Field.FIELD_NAME_ATTR_UPDATERS),
            AttributeDefPrivilege.listToPriv(Field.FIELD_NAME_ATTR_OPTINS)
          } ) : (readersUpdaters ? new Privilege[]{AttributeDefPrivilege.listToPriv(Field.FIELD_NAME_ATTR_READERS),
              AttributeDefPrivilege.listToPriv(Field.FIELD_NAME_ATTR_UPDATERS)
          } : new Privilege[]{AttributeDefPrivilege.listToPriv(fieldName)});
      
      for (AttributeDef parentAttributeDef : parentAttributeDefs) {
        
        for (Privilege privilege : privileges) {
          if (assign) {
            changes += parentAttributeDef.getPrivilegeDelegate().grantPriv(group.toSubject(), privilege, false) ? 1 : 0;
          } else {
            changes += parentAttributeDef.getPrivilegeDelegate().revokePriv(group.toSubject(), privilege, false) ? 1 : 0;
          }
        }
      }
      
      if (changes > 0) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
            TextContainer.retrieveFromRequest().getText().get(
                assign ? "groupSuccessGrantedPrivileges" : "groupSuccessRevokedPrivileges")));
      } else {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.info, 
            TextContainer.retrieveFromRequest().getText().get(
                assign ? "groupNoteNoGrantedPrivileges" : "groupNoteNoRevokedPrivileges")));
        
      }
      guiResponseJs.addAction(GuiScreenAction.newScript("guiScrollTop()"));
  
      filterThisGroupsAttributeDefPrivilegesHelper(request, response, group);
  
      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, group);

    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  
  }

  /**
   * this groups attributeDef privileges
   * @param request
   * @param response
   */
  public void thisGroupsAttributeDefPrivileges(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();
      
      if (group == null) {
        return;
      }
  
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/group/thisGroupsAttributeDefPrivileges.jsp"));
      filterThisGroupsAttributeDefPrivilegesHelper(request, response, group);
  
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * combo filter create group folder.  Note, this cannot be composite (since you cant
   * add members to a composite)
   * @param request
   * @param response
   */
  public void groupUpdateFilter(final HttpServletRequest request, HttpServletResponse response) {
  
    //run the combo logic
    DojoComboLogic.logic(request, response, new DojoComboQueryLogicBase<Group>() {
  
      /**
       * 
       */
      @Override
      public Group lookup(HttpServletRequest localRequest, GrouperSession grouperSession, String query) {
        Subject loggedInSubject = grouperSession.getSubject();
        GroupFinder groupFinder = new GroupFinder().assignPrivileges(AccessPrivilege.UPDATE_PRIVILEGES)
            .assignSubject(loggedInSubject).assignCompositeOwner(false)
            .assignFindByUuidOrName(true).assignScope(query);
        
        String typeOfGroup = localRequest.getParameter("typeOfGroup");
        if (StringUtils.isNotBlank(typeOfGroup)) {
          TypeOfGroup groupType = TypeOfGroup.valueOfIgnoreCase(typeOfGroup, true);
          groupFinder.addTypeOfGroup(groupType);
        }
        
        return groupFinder.findGroup();
      }
  
      /**
       * 
       */
      @Override
      public Collection<Group> search(HttpServletRequest localRequest, GrouperSession grouperSession, String query) {
        Subject loggedInSubject = grouperSession.getSubject();
        
        int groupComboSize = GrouperUiConfig.retrieveConfig().propertyValueInt("uiV2.groupComboboxResultSize", 200);
        QueryOptions queryOptions = QueryOptions.create(null, null, 1, groupComboSize);
        GroupFinder groupFinder = new GroupFinder().assignPrivileges(AccessPrivilege.UPDATE_PRIVILEGES)
            .assignScope(query).assignSubject(loggedInSubject).assignCompositeOwner(false)
            .assignSplitScope(true).assignQueryOptions(queryOptions);
        
        String typeOfGroup = localRequest.getParameter("typeOfGroup");
        if (StringUtils.isNotBlank(typeOfGroup)) {
          TypeOfGroup groupType = TypeOfGroup.valueOfIgnoreCase(typeOfGroup, true);
          Set<TypeOfGroup> typesOfGroup = new HashSet<TypeOfGroup>();
          typesOfGroup.add(groupType);
          groupFinder.assignTypeOfGroups(typesOfGroup);
        }
        
        return groupFinder.findGroups();
        
      }
  
      /**
       * 
       * @param t
       * @return id
       */
      @Override
      public String retrieveId(GrouperSession grouperSession, Group t) {
        return t.getId();
      }
      
      /**
       * 
       */
      @Override
      public String retrieveLabel(GrouperSession grouperSession, Group t) {
        return t.getDisplayName();
      }
  
      /**
       * 
       */
      @Override
      public String retrieveHtmlLabel(GrouperSession grouperSession, Group t) {
        //description could be null?
        String label = GrouperUiUtils.escapeHtml(t.getDisplayName(), true);
        String htmlLabel = "<img src=\"../../grouperExternal/public/assets/images/group.gif\" /> " + label;
        return htmlLabel;
      }
  
    });
    
  }

  /**
   * filter audits for group
   * @param request
   * @param response
   */
  public void viewAuditsFilter(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();
      
      if (group == null) {
        return;
      }
  
      viewAuditsHelper(request, response, group);
  
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * the audit filter button was pressed, or paging or sorting, or view audits or something
   * @param request
   * @param response
   * @param group 
   */
  private void viewAuditsHelper(HttpServletRequest request, HttpServletResponse response, Group group) {
    
    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

    //all, on, before, between, or since
    String filterTypeString = request.getParameter("filterType");
  
    if (StringUtils.isBlank(filterTypeString)) {
      filterTypeString = "all";
    }
    
    String filterFromDateString = request.getParameter("filterFromDate");
    String filterToDateString = request.getParameter("filterToDate");

    //massage dates
    if (StringUtils.equals(filterTypeString, "all")) {
      guiResponseJs.addAction(GuiScreenAction.newFormFieldValue("filterFromDate", ""));
      filterFromDateString = null;
      guiResponseJs.addAction(GuiScreenAction.newFormFieldValue("filterToDate", ""));
      filterToDateString = null;
    } else if (StringUtils.equals(filterTypeString, "on")) {
      
      // if both dates are not blank (if they are same its ok) give a validation error
      if (StringUtils.isNotBlank(filterFromDateString) && StringUtils.isNotBlank(filterToDateString)
          && !StringUtils.equals(filterFromDateString, filterToDateString)) {
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error,
            "#from-date",
            TextContainer.retrieveFromRequest().getText().get("groupAuditLogFilterOnDateCantHaveToDate")));
        return;
        
        
      }
      
      // if from date is blank, and to date is not blank, set from date to to date
      if (StringUtils.isBlank(filterFromDateString) && StringUtils.isNotBlank(filterToDateString)) {
        filterFromDateString = filterToDateString;
        guiResponseJs.addAction(GuiScreenAction.newFormFieldValue("filterFromDate", filterFromDateString));
      }
      guiResponseJs.addAction(GuiScreenAction.newFormFieldValue("filterToDate", ""));
      filterToDateString = null;
    } else if (StringUtils.equals(filterTypeString, "before")) {

      // if both dates are not blank (if they are same its ok) give a validation error
      if (StringUtils.isNotBlank(filterFromDateString) && StringUtils.isNotBlank(filterToDateString)
          && !StringUtils.equals(filterFromDateString, filterToDateString)) {
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error,
            "#from-date",
            TextContainer.retrieveFromRequest().getText().get("groupAuditLogFilterOnDateCantHaveToDate")));
        return;
        
        
      }
      
      // if from date is blank, and to date is not blank, set from date to to date
      if (StringUtils.isBlank(filterFromDateString) && StringUtils.isNotBlank(filterToDateString)) {
        filterFromDateString = filterToDateString;
        guiResponseJs.addAction(GuiScreenAction.newFormFieldValue("filterFromDate", filterFromDateString));
      }
      guiResponseJs.addAction(GuiScreenAction.newFormFieldValue("filterToDate", ""));
      filterToDateString = null;
    } else if (StringUtils.equals(filterTypeString, "between")) {
    } else if (StringUtils.equals(filterTypeString, "since")) {

      // if both dates are not blank (if they are same its ok) give a validation error
      if (StringUtils.isNotBlank(filterFromDateString) && StringUtils.isNotBlank(filterToDateString)
          && !StringUtils.equals(filterFromDateString, filterToDateString)) {
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error,
            "#from-date",
            TextContainer.retrieveFromRequest().getText().get("groupAuditLogFilterOnDateCantHaveToDate")));
        return;
        
        
      }
      // if from date is blank, and to date is not blank, set from date to to date
      if (StringUtils.isBlank(filterFromDateString) && StringUtils.isNotBlank(filterToDateString)) {
        filterFromDateString = filterToDateString;
        guiResponseJs.addAction(GuiScreenAction.newFormFieldValue("filterFromDate", filterFromDateString));
      }

      
      guiResponseJs.addAction(GuiScreenAction.newFormFieldValue("filterToDate", ""));
      filterToDateString = null;
    } else {
      //should never happen
      throw new RuntimeException("Not expecting filterType string: " + filterTypeString);
    }

    Date filterFromDate = null;
    Date filterToDate = null;

    if (StringUtils.equals(filterTypeString, "on") || StringUtils.equals(filterTypeString, "before")
        || StringUtils.equals(filterTypeString, "between") || StringUtils.equals(filterTypeString, "since")) {
      if (StringUtils.isBlank(filterFromDateString)) {
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error,
            "#from-date",
            TextContainer.retrieveFromRequest().getText().get("groupAuditLogFilterFromDateRequired")));
        return;
      }
      try {
        filterFromDate = GrouperUtil.stringToTimestamp(filterFromDateString);
      } catch (Exception e) {
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error,
            "#from-date",
            TextContainer.retrieveFromRequest().getText().get("groupAuditLogFilterFromDateInvalid")));
        return;
      }
    }
    if (StringUtils.equals(filterTypeString, "between")) {
      if (StringUtils.isBlank(filterToDateString)) {
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error,
            "#to-date",
            TextContainer.retrieveFromRequest().getText().get("groupAuditLogFilterToDateRequired")));
        return;
      }
      try {
        filterToDate = GrouperUtil.stringToTimestamp(filterToDateString);
      } catch (Exception e) {
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error,
            "#to-date",
            TextContainer.retrieveFromRequest().getText().get("groupAuditLogFilterToDateInvalid")));
        return;
      }
    }
    
    boolean extendedResults = false;

    {
      String showExtendedResultsString = request.getParameter("showExtendedResults[]");
      if (!StringUtils.isBlank(showExtendedResultsString)) {
        extendedResults = GrouperUtil.booleanValue(showExtendedResultsString);
      }
    }
    
    GroupContainer groupContainer = grouperRequestContainer.getGroupContainer();
    
    GuiPaging guiPaging = groupContainer.getGuiPaging();
    QueryOptions queryOptions = new QueryOptions();
  
    GrouperPagingTag2.processRequest(request, guiPaging, queryOptions);
  
    UserAuditQuery query = new UserAuditQuery();

    //process dates
    if (StringUtils.equals(filterTypeString, "on")) {

      query.setOnDate(filterFromDate);
    } else  if (StringUtils.equals(filterTypeString, "between")) {
      query.setFromDate(filterFromDate);
      query.setToDate(filterToDate);
    } else  if (StringUtils.equals(filterTypeString, "since")) {
      query.setFromDate(filterFromDate);
    } else  if (StringUtils.equals(filterTypeString, "before")) {
      query.setToDate(filterFromDate);
    }
    
    query.setQueryOptions(queryOptions);

    queryOptions.sortDesc("lastUpdatedDb");
    
    GuiSorting guiSorting = new GuiSorting(queryOptions.getQuerySort());
    groupContainer.setGuiSorting(guiSorting);

    guiSorting.processRequest(request);
    
    String auditType = normalizeAuditType(request.getParameter("auditType"));
    Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    GrouperSession grouperSession = GrouperSession.startIfNotStarted(loggedInSubject).getGrouperSession();
    Subject subj = SubjectFinder.findById(group.getUuid(), true);
    Member member = MemberFinder.findBySubject(grouperSession, subj, false);
    
    if ("membership".equals(auditType)) {
      query.addAuditTypeFieldValue("memberId", member.getUuid());
    } else if ("actions".equals(auditType)) {
      query=query.loggedInMember(member);
      query=query.actAsMember(member);
    } else if ("privileges".equals(auditType)) {
      query=query.addAuditTypeCategory("privilege").addAuditTypeFieldValue("memberId", member.getUuid());
    } else {
      query.addAuditTypeFieldValue("groupId", group.getId());
    }
    
    groupContainer.setAuditType(auditType);
    
    List<AuditEntry> auditEntries = query.execute();

    groupContainer.setGuiAuditEntries(GuiAuditEntry.convertFromAuditEntries(auditEntries));

    guiPaging.setTotalRecordCount(queryOptions.getQueryPaging().getTotalRecordCount());

    if (GrouperUtil.length(auditEntries) == 0) {
      guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.info,
          TextContainer.retrieveFromRequest().getText().get("groupAuditLogNoEntriesFound")));
    }
    
    groupContainer.setAuditExtendedResults(extendedResults);
    guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#groupAuditFilterResultsId", 
        "/WEB-INF/grouperUi2/group/groupViewAuditsContents.jsp"));
  
  }

  /**
   * export group audit log entries to CSV
   * @param request
   * @param response
   */
  public void viewAuditsExport(HttpServletRequest request, HttpServletResponse response) {

    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();

    GrouperSession grouperSession = null;

    Group group = null;

    try {
      grouperSession = GrouperSession.start(loggedInSubject);

      group = retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();

      if (group == null) {
        return;
      }

      String filterTypeString = request.getParameter("filterType");

      if (StringUtils.isBlank(filterTypeString)) {
        filterTypeString = "all";
      }

      String filterFromDateString = request.getParameter("filterFromDate");
      String filterToDateString = request.getParameter("filterToDate");

      if (StringUtils.equals(filterTypeString, "all")) {
        filterFromDateString = null;
        filterToDateString = null;
      } else if (StringUtils.equals(filterTypeString, "on")) {
        if (StringUtils.isBlank(filterFromDateString) && StringUtils.isNotBlank(filterToDateString)) {
          filterFromDateString = filterToDateString;
        }
        filterToDateString = null;
      } else if (StringUtils.equals(filterTypeString, "before")) {
        if (StringUtils.isBlank(filterFromDateString) && StringUtils.isNotBlank(filterToDateString)) {
          filterFromDateString = filterToDateString;
        }
        filterToDateString = null;
      } else if (StringUtils.equals(filterTypeString, "between")) {
        // keep both
      } else if (StringUtils.equals(filterTypeString, "since")) {
        if (StringUtils.isBlank(filterFromDateString) && StringUtils.isNotBlank(filterToDateString)) {
          filterFromDateString = filterToDateString;
        }
        filterToDateString = null;
      }

      Date filterFromDate = null;
      Date filterToDate = null;

      if (StringUtils.equals(filterTypeString, "on") || StringUtils.equals(filterTypeString, "before")
          || StringUtils.equals(filterTypeString, "between") || StringUtils.equals(filterTypeString, "since")) {
        if (!StringUtils.isBlank(filterFromDateString)) {
          filterFromDate = GrouperUtil.stringToTimestamp(filterFromDateString);
        }
      }
      if (StringUtils.equals(filterTypeString, "between")) {
        if (!StringUtils.isBlank(filterToDateString)) {
          filterToDate = GrouperUtil.stringToTimestamp(filterToDateString);
        }
      }

      boolean extendedResults = GrouperUtil.booleanValue(request.getParameter("showExtendedResults"), false);

      UserAuditQuery query = new UserAuditQuery();

      if (StringUtils.equals(filterTypeString, "on")) {
        query.setOnDate(filterFromDate);
      } else if (StringUtils.equals(filterTypeString, "between")) {
        query.setFromDate(filterFromDate);
        query.setToDate(filterToDate);
      } else if (StringUtils.equals(filterTypeString, "since")) {
        query.setFromDate(filterFromDate);
      } else if (StringUtils.equals(filterTypeString, "before")) {
        query.setToDate(filterFromDate);
      }

      QueryOptions queryOptions = new QueryOptions();
      queryOptions.sortDesc("lastUpdatedDb");

      int maxExportEntries = GrouperConfig.retrieveConfig().propertyValueInt("grouper.audit.export.maximumGroupExportEntries", 10000);
      if (maxExportEntries != -1) {
        queryOptions.paging(maxExportEntries, 1, false);
      }

      query.setQueryOptions(queryOptions);

      String auditType = normalizeAuditType(request.getParameter("auditType"));
      Subject subj = SubjectFinder.findById(group.getUuid(), true);
      Member member = MemberFinder.findBySubject(grouperSession, subj, false);

      if ("membership".equals(auditType)) {
        query.addAuditTypeFieldValue("memberId", member.getUuid());
      } else if ("actions".equals(auditType)) {
        query = query.loggedInMember(member);
        query = query.actAsMember(member);
      } else if ("privileges".equals(auditType)) {
        query = query.addAuditTypeCategory("privilege").addAuditTypeFieldValue("memberId", member.getUuid());
      } else {
        query.addAuditTypeFieldValue("groupId", group.getId());
      }

      List<AuditEntry> auditEntries = query.execute();

      Set<GuiAuditEntry> guiAuditEntries = GuiAuditEntry.convertFromAuditEntries(auditEntries);

      response.setContentType("application/octet-stream");
      response.setHeader("Content-Disposition", "inline;filename=\"groupAuditLog_"
          + GrouperUiUtils.stripNonFilenameChars(group.getDisplayExtension()) + ".csv\"");

      try {
        PrintWriter out = response.getWriter();
        CSVPrinter csvPrinter = new CSVPrinter(out, CSVFormat.DEFAULT.withQuoteMode(QuoteMode.ALL));
        if (extendedResults) {
          csvPrinter.printRecord(
              TextContainer.retrieveFromRequest().getText().get("groupAuditLogExportDate"),
              TextContainer.retrieveFromRequest().getText().get("groupAuditLogExportActor"),
              TextContainer.retrieveFromRequest().getText().get("groupAuditLogExportEngine"),
              TextContainer.retrieveFromRequest().getText().get("groupAuditLogExportSummary"),
              TextContainer.retrieveFromRequest().getText().get("groupAuditLogExportDuration"),
              TextContainer.retrieveFromRequest().getText().get("groupAuditLogExportQueryCount"),
              TextContainer.retrieveFromRequest().getText().get("groupAuditLogExportServerUsername"),
              TextContainer.retrieveFromRequest().getText().get("groupAuditLogExportServer"),
              TextContainer.retrieveFromRequest().getText().get("groupAuditLogExportUserIpAddress"),
              TextContainer.retrieveFromRequest().getText().get("groupAuditLogExportEntryId"),
              TextContainer.retrieveFromRequest().getText().get("groupAuditLogExportRawDescription"));
        } else {
          csvPrinter.printRecord(
              TextContainer.retrieveFromRequest().getText().get("groupAuditLogExportDate"),
              TextContainer.retrieveFromRequest().getText().get("groupAuditLogExportActor"),
              TextContainer.retrieveFromRequest().getText().get("groupAuditLogExportEngine"),
              TextContainer.retrieveFromRequest().getText().get("groupAuditLogExportSummary"));
        }
        for (GuiAuditEntry guiAuditEntry : guiAuditEntries) {
          AuditEntry auditEntry = guiAuditEntry.getAuditEntry();
          String dateLabel = guiAuditEntry.getGuiDate();
          String actorLabel = guiAuditEntry.getGuiSubjectPerformedAction() != null
              ? guiAuditEntry.getGuiSubjectPerformedAction().getScreenLabel(): "";
          String engineLabel = guiAuditEntry.getGrouperEngineLabel() != null
              ? guiAuditEntry.getGrouperEngineLabel() : "";
          String summary = auditEntry.getDescription() != null
              ? auditEntry.getDescription() : "";
          if (extendedResults) {
            String durationLabel = guiAuditEntry.getDurationLabel() != null
                ? guiAuditEntry.getDurationLabel() : "";
            String queryCount = String.valueOf(auditEntry.getQueryCount());
            String serverUserName = auditEntry.getServerUserName() != null
                ? auditEntry.getServerUserName() : "";
            String serverHost = auditEntry.getServerHost() != null
                ? auditEntry.getServerHost() : "";
            String userIpAddress = auditEntry.getUserIpAddress() != null
                ? auditEntry.getUserIpAddress() : "";
            String entryId = auditEntry.getId() != null
                ? auditEntry.getId() : "";
            String rawDescription = auditEntry.getDescription() != null
                ? auditEntry.getDescription() : "";
            csvPrinter.printRecord(dateLabel, actorLabel, engineLabel, summary,
                durationLabel, queryCount, serverUserName, serverHost,
                userIpAddress, entryId, rawDescription);
          } else {
            csvPrinter.printRecord(dateLabel, actorLabel, engineLabel, summary);
          }
        }
        csvPrinter.close();
      } catch (IOException e) {
        throw new RuntimeException("Error occurred while writing response", e);
      }

      throw new ControllerDone();

    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * remove all members submit
   * @param request
   * @param response
   */
  public void groupRemoveAllMembersSubmit(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.UPDATE).getGroup();
    
      if (group == null) {
        return;
      }
      
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
  
      if(group.hasComposite()) {
        
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("groupProblemWithComposite")));
        return;
      }

      Set<Member> members = group.getImmediateMembers();
      for (Member member : members) {
        group.deleteMember(member);
      }
      
      //go to the view group screen
      guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Group.viewGroupMembers&groupId=" + group.getId() + "')"));
  
      //lets show a success message on the new screen
      guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
          TextContainer.retrieveFromRequest().getText().get("groupRemoveMembersSuccess")));
  
      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, group);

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
   * remove all members from a group (show confirm screen)
   * @param request
   * @param response
   */
  public void groupRemoveAllMembers(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.UPDATE).getGroup();
      
      if (group == null) {
        return;
      }
  
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/group/groupRemoveMembers.jsp"));
  
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * modal search form results for left group factor
   * @param request
   * @param response
   */
  public void leftGroupFactorSearch(HttpServletRequest request, HttpServletResponse response) {
    
    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
    GrouperSession grouperSession = null;
  
    GroupContainer groupContainer = grouperRequestContainer.getGroupContainer();
    
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
      String searchString = request.getParameter("leftFactorSearchName");
      
      boolean searchOk = GrouperUiUtils.searchStringValid(searchString);
      if (!searchOk) {
        
        guiResponseJs.addAction(GuiScreenAction.newInnerHtml("#leftFactorGroupResults", 
            TextContainer.retrieveFromRequest().getText().get("groupCompositeNotEnoughChars")));
        return;
      }

      String matchExactIdString = request.getParameter("matchExactId[]");
      boolean matchExactId = GrouperUtil.booleanValue(matchExactIdString, false);

      GuiPaging guiPaging = groupContainer.getGuiPaging();
      QueryOptions queryOptions = new QueryOptions();

      GrouperPagingTag2.processRequest(request, guiPaging, queryOptions); 

      Set<Group> groups = null;
    
    
      GroupFinder groupFinder = new GroupFinder().assignPrivileges(AccessPrivilege.READ_PRIVILEGES)
        .assignScope(searchString).assignSplitScope(true).assignQueryOptions(queryOptions);
      
      if (matchExactId) {
        groupFinder.assignFindByUuidOrName(true);
      }
      
      groups = groupFinder.findGroups();
      
      guiPaging.setTotalRecordCount(queryOptions.getQueryPaging().getTotalRecordCount());
      
      if (GrouperUtil.length(groups) == 0) {

        guiResponseJs.addAction(GuiScreenAction.newInnerHtml("#leftFactorGroupResults", 
            TextContainer.retrieveFromRequest().getText().get("groupCompositeSearchNoGroupsFound")));
        return;
      }
      
      Set<GuiGroup> guiGroups = GuiGroup.convertFromGroups(groups);
      
      groupContainer.setGuiGroups(guiGroups);
  
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#leftFactorGroupResults", 
          "/WEB-INF/grouperUi2/group/groupCompositeLeftFactorSearchResults.jsp"));
      
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
  }

  /**
   * combobox results for add composite factor filter search
   * @param request
   * @param response
   */
  public void groupCompositeFactorFilter(HttpServletRequest request, HttpServletResponse response) {
    this.groupReadFilter(request, response);
  }
  
  /**
   * edit a group composite, show the edit composite screen
   * @param request
   * @param response
   */
  public void groupEditComposite(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {

      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.UPDATE).getGroup();
      
      if (group == null) {
        return;
      }

      if (!group.canHavePrivilege(loggedInSubject, AccessPrivilege.READ.getName(), false)) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("groupNotAllowedToReadGroup")));
        return;
      }

      if (group.isHasMembers()) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("groupCompositeErrorCannotHaveMembers")));
        return;
      }

      GroupContainer groupContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getGroupContainer();
      groupContainer.getGuiGroup().setShowBreadcrumbLink(true);
      groupContainer.getGuiGroup().setShowBreadcrumbLinkSeparator(false);
      
      groupContainer.setCompositeOwnerGuiGroup(groupContainer.getGuiGroup());

      Composite composite = group.getComposite(false);
      
      if (composite != null) {

        // the user can have UPDATE/READ here and still not have VIEW on a factor group.  Composite
        // getLeftGroup()/getRightGroup() throw GroupNotFoundException in that case, so show a friendly
        // error instead of failing the whole screen
        try {
          groupContainer.setCompositeLeftFactorGuiGroup(new GuiGroup(composite.getLeftGroup()));
          groupContainer.setCompositeRightFactorGuiGroup(new GuiGroup(composite.getRightGroup()));
        } catch (GroupNotFoundException gnfe) {
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error,
              TextContainer.retrieveFromRequest().getText().get("groupLabelNotAllowedToViewAllGroups")));
          return;
        }

      }
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/group/groupEditComposite.jsp"));
  
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * combo filter read group folder
   * @param request
   * @param response
   */
  public void groupReadFilter(final HttpServletRequest request, HttpServletResponse response) {
  
    //run the combo logic
    DojoComboLogic.logic(request, response, new DojoComboQueryLogicBase<Group>() {
  
      /**
       * 
       */
      @Override
      public Group lookup(HttpServletRequest localRequest, GrouperSession grouperSession, String query) {
        Subject loggedInSubject = grouperSession.getSubject();
        Group theGroup = new GroupFinder().assignPrivileges(AccessPrivilege.READ_PRIVILEGES)
            .assignSubject(loggedInSubject)
            .assignFindByUuidOrName(true).assignScope(query).findGroup();
        return theGroup;
      }
  
      /**
       * 
       */
      @Override
      public Collection<Group> search(HttpServletRequest localRequest, GrouperSession grouperSession, String query) {
        Subject loggedInSubject = grouperSession.getSubject();
        int groupComboSize = GrouperUiConfig.retrieveConfig().propertyValueInt("uiV2.groupComboboxResultSize", 200);
        QueryOptions queryOptions = QueryOptions.create(null, null, 1, groupComboSize);
        return new GroupFinder().assignPrivileges(AccessPrivilege.READ_PRIVILEGES)
            .assignScope(query).assignSubject(loggedInSubject)
            .assignSplitScope(true).assignQueryOptions(queryOptions).findGroups();
      }
  
      /**
       * 
       * @param t
       * @return id
       */
      @Override
      public String retrieveId(GrouperSession grouperSession, Group t) {
        return t.getId();
      }
      
      /**
       * 
       */
      @Override
      public String retrieveLabel(GrouperSession grouperSession, Group t) {
        return t.getDisplayName();
      }
  
      /**
       * 
       */
      @Override
      public String retrieveHtmlLabel(GrouperSession grouperSession, Group t) {
        //description could be null?
        String label = GrouperUiUtils.escapeHtml(t.getDisplayName(), true);
        String htmlLabel = "<img src=\"../../grouperExternal/public/assets/images/group.gif\" /> " + label;
        return htmlLabel;
      }
  
    });
    
  }

  /**
   * modal search form results for right group factor
   * @param request
   * @param response
   */
  public void rightGroupFactorSearch(HttpServletRequest request, HttpServletResponse response) {
    
    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
    GrouperSession grouperSession = null;
  
    GroupContainer groupContainer = grouperRequestContainer.getGroupContainer();
    
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
  
      String searchString = request.getParameter("rightFactorSearchName");
      
      boolean searchOk = GrouperUiUtils.searchStringValid(searchString);
      if (!searchOk) {
        
        guiResponseJs.addAction(GuiScreenAction.newInnerHtml("#rightFactorGroupResults", 
            TextContainer.retrieveFromRequest().getText().get("groupCompositeNotEnoughChars")));
        return;
      }
  
      String matchExactIdString = request.getParameter("matchExactId[]");
      boolean matchExactId = GrouperUtil.booleanValue(matchExactIdString, false);
  
      GuiPaging guiPaging = groupContainer.getGuiPaging();
      QueryOptions queryOptions = new QueryOptions();
  
      GrouperPagingTag2.processRequest(request, guiPaging, queryOptions); 
  
      Set<Group> groups = null;
    
    
      GroupFinder groupFinder = new GroupFinder().assignPrivileges(AccessPrivilege.READ_PRIVILEGES)
        .assignScope(searchString).assignSplitScope(true).assignQueryOptions(queryOptions);
      
      if (matchExactId) {
        groupFinder.assignFindByUuidOrName(true);
      }
      
      groups = groupFinder.findGroups();
      
      guiPaging.setTotalRecordCount(queryOptions.getQueryPaging().getTotalRecordCount());
      
      if (GrouperUtil.length(groups) == 0) {
  
        guiResponseJs.addAction(GuiScreenAction.newInnerHtml("#rightFactorGroupResults", 
            TextContainer.retrieveFromRequest().getText().get("groupCompositeSearchNoGroupsFound")));
        return;
      }
      
      Set<GuiGroup> guiGroups = GuiGroup.convertFromGroups(groups);
      
      groupContainer.setGuiGroups(guiGroups);
  
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#rightFactorGroupResults", 
          "/WEB-INF/grouperUi2/group/groupCompositeRightFactorSearchResults.jsp"));
      
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
  }

  private static ExpirableCache<MultiKey, GroupContainer> compositeThreadProgress = new ExpirableCache<MultiKey, GroupContainer>(300);
  
  /**
   * edit group composite submit
   * @param request
   * @param response
   */
  public void groupEditCompositeSubmit(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
  
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.UPDATE).getGroup();
      
      if (group == null) {
        return;
      }
  
      //see if composite, should submit true or false
      boolean userSelectedComposite = GrouperUtil.booleanValue(request.getParameter("groupComposite[]"));
      
      if (!userSelectedComposite) {
        
        if (!group.isHasComposite()) {

          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.info, 
              TextContainer.retrieveFromRequest().getText().get("groupCompositeNoteNoChangesMade")));
          return;
          
        }
        
        //we need to remove the composite
        group.deleteCompositeMember();

        //go back to view group
        guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Group.viewGroup&groupId=" + group.getId() + "');"));

        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
            TextContainer.retrieveFromRequest().getText().get("groupCompositeSuccessRemovedComposite")));


        return;
      }

      //this should never happen unless race condition
      if (group.isHasMembers()) {
        //go back to view group
        guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Group.viewGroup&groupId=" + group.getId() + "');"));

        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
            TextContainer.retrieveFromRequest().getText().get("groupCompositeErrorCannotHaveMembers")));
        
      }
      
      Composite composite = group.getComposite(false);

      // Get left group and validate
      String leftFactorGroupId = request.getParameter("groupCompositeLeftFactorComboName");
      
      Group leftFactorGroup = StringUtils.isBlank(leftFactorGroupId) ? null : new GroupFinder()
          .assignScope(leftFactorGroupId).assignPrivileges(AccessPrivilege.READ_PRIVILEGES)
          .assignFindByUuidOrName(true).assignSubject(loggedInSubject).findGroup();
      
      if (leftFactorGroup == null) {
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error, 
          "#groupCompositeLeftFactorComboErrorId",
          TextContainer.retrieveFromRequest().getText().get("groupCompositeErrorLeftGroupProblem")));
        return;
        
        
      }
      
      // get operation and validate
      String compositeTypeString = request.getParameter("compositeOperation");
      CompositeType compositeType = StringUtils.isBlank(compositeTypeString) ? null : CompositeType.valueOfIgnoreCase(compositeTypeString);

      //we dont allow new groups to have union, or switch to union.  shouldnt be possible unles someone is hacking...
      if (compositeType != null && compositeType == CompositeType.UNION) {
        if (composite == null || composite.getType() != CompositeType.UNION) {
          compositeType = null;
        }
      }
      
      if (compositeType == null) {
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error, 
            "#compositeOperationId",
            TextContainer.retrieveFromRequest().getText().get("groupCompositeErrorOperationRequired")));
          return;
      }

      // get right group and validate
      String rightFactorGroupId = request.getParameter("groupCompositeRightFactorComboName");
      
      Group rightFactorGroup = StringUtils.isBlank(rightFactorGroupId) ? null : new GroupFinder()
          .assignScope(rightFactorGroupId).assignPrivileges(AccessPrivilege.READ_PRIVILEGES)
          .assignFindByUuidOrName(true).assignSubject(loggedInSubject).findGroup();
      
      if (rightFactorGroup == null) {
        guiResponseJs.addAction(GuiScreenAction.newValidationMessage(GuiMessageType.error, 
          "#groupCompositeRightFactorComboErrorId",
          TextContainer.retrieveFromRequest().getText().get("groupCompositeErrorRightGroupProblem")));
        return;
      }

      //lets see if no changes
      if (composite != null && StringUtils.equals(composite.getLeftFactorUuid(), leftFactorGroup.getId())
          && composite.getType() == compositeType && StringUtils.equals(composite.getRightFactorUuid(), rightFactorGroup.getId())) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.info, 
            TextContainer.retrieveFromRequest().getText().get("groupCompositeNoteNoChangesMade")));
        return;
        
      }

      final ProgressBean progressBean = new ProgressBean();
      progressBean.setStartedMillis(System.currentTimeMillis());

      GroupContainer groupContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getGroupContainer();
      groupContainer.setProgressBean(progressBean);

      GuiGroup guiGroup = new GuiGroup(group);
      groupContainer.setGuiGroup(guiGroup);
      
      // a group that already has members can now be converted to a composite in place: the existing
      // members are relabeled from direct to composite without change log/PIT churn (GRP-7187), so we
      // no longer block the operation when the group has members.

      int countOfFutureEnabledDeletedMemberships = 0;
      Set<Membership> memberships = group.getMemberships(false);
      for (Membership membership: GrouperUtil.nonNull(memberships)) {
        if (!membership.isEnabled()) {
          if (membership.getEnabledTime() != null && membership.getEnabledTime().after(new Date())) {
            countOfFutureEnabledDeletedMemberships++;
          }
        }
      }
      

      progressBean.setCountOfFutureEnabledDeletedMemberships(countOfFutureEnabledDeletedMemberships);
      final CompositeType COMPOSITE_TYPE = compositeType;
      GrouperCallable<Void> grouperCallable = new GrouperCallable<Void>("groupComposite") {
        
        @Override
        public Void callLogic() {
          try {
      
            //create or update the composite; convert any existing members in place so making a group
            //with members into a composite does not churn the change log/PIT (GRP-7187)
            new edu.internet2.middleware.grouper.CompositeSave()
                .assignOwnerGroup(guiGroup.getGroup())
                .assignLeftFactorGroup(leftFactorGroup)
                .assignRightFactorGroup(rightFactorGroup)
                .assignCompositeType(COMPOSITE_TYPE)
                .assignConvertMembersInPlace(true)
                .save();

            GrouperUtil.sleep(1000L * GrouperUiConfig.retrieveConfig().propertyValueInt("grouperUi.composite.pauseInCompositeSeconds", 0));
            
          } catch (RuntimeException re) {
            progressBean.setHasException(true);
            progressBean.setException(re);

            // log this since the thread will just end and will never get logged
            LOG.error("error", re);
          } finally {
            // we done
            progressBean.setComplete(true);
          }
          return null;
        }
      };     
       
      // see if running in thread
      boolean useThreads = GrouperUiConfig.retrieveConfig().propertyValueBooleanRequired("grouperUi.composite.useThread");
   
      if (useThreads) {
         
        GrouperFuture<Void> grouperFuture = GrouperUtil.executorServiceSubmit(GrouperUtil.retrieveExecutorService(), grouperCallable);
         
        Integer waitForCompleteForSeconds = GrouperUiConfig.retrieveConfig().propertyValueInt("grouperUi.composite.progressStartsInSeconds");
   
        GrouperFuture.waitForJob(grouperFuture, waitForCompleteForSeconds);
            
      } else {
        grouperCallable.callLogic();
      }

      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, guiGroup.getGroup());
      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, leftFactorGroup);
      GrouperUserDataApi.recentlyUsedGroupAdd(GrouperUiUserData.grouperUiGroupNameForUserData(), 
          loggedInSubject, rightFactorGroup);

      String sessionId = request.getSession().getId();
      
      // uniquely identifies this composite as opposed to other composite in other tabs
      String uniqueCompositeId = GrouperUuid.getUuid();
  
      groupContainer.setUniqueCompositeId(uniqueCompositeId);
      
      MultiKey reportMultiKey = new MultiKey(sessionId, uniqueCompositeId);
      
      compositeThreadProgress.put(reportMultiKey, groupContainer);

      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId",
          "/WEB-INF/grouperUi2/group/groupEditCompositeWrapper.jsp"));
       
      groupEditCompositeStatusHelper(sessionId, uniqueCompositeId);
      
          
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
   * force grouperLoader to update this loader group
   * don't throw exception, display success or error message directly on New Ui screen
   * @param request
   * @param response
   */
  public void updateLoaderGroup(HttpServletRequest request, HttpServletResponse response) {

    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();

    GrouperSession grouperSession = null;

    Group group = null;

    try {

      grouperSession = GrouperSession.start(loggedInSubject);

      group = UiV2Group.retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();

      if (group == null) {
        return;
      }

      // same rule MCP uses for running a loader job (GRP-7415)
      if (!PrivilegeHelper.canRunLoaderJob(loggedInSubject, group)) {
        return;
      }

      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

      try {
        final Group GROUP = group;
        GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {
          
          public Object callback(GrouperSession rootGrouperSession) throws GrouperSessionException {
            return GrouperLoader.runJobOnceForGroup(rootGrouperSession, GROUP, true);
          }
        });
         
      } catch (Exception e) {

        LOG.error("Error running loader job from ui for group: " + group.getName(), e);
        
        //lets show an error message on the new screen  
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error,
            TextContainer.retrieveFromRequest().getText().get("loaderGroupUpdateError") + "<br />"
                + e.getMessage()));
        return;
      }
              
      //lets show a success message on the new screen
      guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success,
          TextContainer.retrieveFromRequest().getText().get("loaderGroupUpdateSuccess")));

      filterHelper(request, response, group);

    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }
  
  /**
   * view all loader managed groups
   * @param request
   * @param response
   */
  public void viewAllLoaderManagedGroups(HttpServletRequest request, HttpServletResponse response) { 
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
    
    GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
    
    GrouperSession grouperSession = null;
  
    GroupContainer groupContainer = grouperRequestContainer.getGroupContainer();
    Set<GuiLoaderManagedGroup> guiLoaderManagedGroups = new LinkedHashSet<GuiLoaderManagedGroup>();
    
    try {
      grouperSession = GrouperSession.start(loggedInSubject);
      
      Group group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();

      if (group == null) {
        return;
      }
      
      final AttributeDefName[] loaderMetadataAttributeDefName = new AttributeDefName[1];
      final AttributeDefName[] loaderMetadataLoadedAttributeDefName = new AttributeDefName[1];
      final AttributeDefName[] loaderMetadataValueAttributeDefName = new AttributeDefName[1];

      GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {
        
        @Override
        public Object callback(GrouperSession grouperSession) throws GrouperSessionException {
          
          loaderMetadataAttributeDefName[0] = AttributeDefNameFinder.findByName(GrouperCheckConfig.loaderMetadataStemName()+":"+GrouperLoader.ATTRIBUTE_GROUPER_LOADER_METADATA_GROUP_ID, false);
          loaderMetadataLoadedAttributeDefName[0] = AttributeDefNameFinder.findByName(GrouperCheckConfig.loaderMetadataStemName()+":"+GrouperLoader.ATTRIBUTE_GROUPER_LOADER_METADATA_LOADED, false);
          loaderMetadataValueAttributeDefName[0] = AttributeDefNameFinder.findByName(GrouperCheckConfig.loaderMetadataStemName()+":"+GrouperLoader.LOADER_METADATA_VALUE_DEF, false);

          return null;
        }
      });
      

      //get all groups with settings
      int maxPageSize = GrouperUiConfig.retrieveConfig().propertyValueInt("grouperUi.grouperLoader.maxGroupsShown", 200);
      Set<Group> groupsWithLoaderMetadata = new GroupFinder().assignPrivileges(AccessPrivilege.VIEW_PRIVILEGES)
          .assignIdOfAttributeDefName(loaderMetadataAttributeDefName[0].getId())
          .assignAttributeValuesOnAssignment(GrouperUtil.toSetObjectType(group.getId()))
          .assignIdOfAttributeDefName2(loaderMetadataLoadedAttributeDefName[0].getId())
          .assignAttributeValuesOnAssignment2(GrouperUtil.toSetObjectType("true"))
          .assignAttributeCheckReadOnAttributeDef(false)
          .assignQueryOptions(QueryOptions.create("displayName", true, 1, maxPageSize))
          .findGroups();
      
      if (GrouperUtil.length(groupsWithLoaderMetadata) > 0) {
        
        AttributeAssignValueFinderResult attributeAssignValueFinderResult = new AttributeAssignValueFinder()
            .assignOwnerGroupsOfAssignAssign(groupsWithLoaderMetadata)
            .addAttributeDefNameId(loaderMetadataValueAttributeDefName[0].getId())
            .assignAttributeCheckReadOnAttributeDef(false)
            .findAttributeAssignValuesResult();
        
        guiLoaderManagedGroups.addAll(GuiLoaderManagedGroup.convertGroupIntoGuiLoaderManagedGroups(groupsWithLoaderMetadata, attributeAssignValueFinderResult));
        
      }
      
      groupContainer.setGuiLoaderManagedGroups(guiLoaderManagedGroups);
  
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId",
          "/WEB-INF/grouperUi2/group/loaderManagedGroupsTab.jsp"));
      
      if (GrouperUtil.length(groupsWithLoaderMetadata) == maxPageSize) {
        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.info,
            TextContainer.retrieveFromRequest().getText().get("loaderGroupMaxSize")));

      }
      
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
    
  }

  /**
   * schedule loader job
   * don't throw exception, display success or error message directly on New Ui screen
   * @param request
   * @param response
   */
  public void scheduleLoaderGroup(HttpServletRequest request, HttpServletResponse response) {

    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();

    GrouperSession grouperSession = null;

    Group group = null;

    try {

      grouperSession = GrouperSession.start(loggedInSubject);

      group = UiV2Group.retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();

      if (group == null) {
        return;
      }
      
      boolean canEditLoader = GrouperRequestContainer.retrieveFromRequestOrCreate().getGrouperLoaderContainer().isCanEditLoader();

      if (!canEditLoader) {
        return;
      }

      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();

      final Group GROUP = group;
      
      GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {
        
        @Override
        public Object callback(GrouperSession grouperSession) throws GrouperSessionException {

          try {
            boolean foundLoaderType = false;
        
            // check sql first
            AttributeDefName grouperLoader = GrouperDAOFactory.getFactory().getAttributeDefName()
                .findByNameSecure(GrouperConfig.retrieveConfig().propertyValueString("grouper.rootStemForBuiltinObjects", "etc") + ":legacy:attribute:legacyGroupType_grouperLoader", false);
        
            if (grouperLoader != null) {
              if (GROUP.getAttributeDelegate().hasAttribute(grouperLoader)) {
                foundLoaderType = true;
                GrouperLoaderType.validateAndScheduleSqlLoad(GROUP, null, false);
              }
            }
            
            // ok now check ldap
            if (!foundLoaderType) {
              AttributeDefName grouperLoaderLdapName = GrouperDAOFactory.getFactory().getAttributeDefName()
                  .findByNameSecure(LoaderLdapUtils.grouperLoaderLdapName(), false);
              
              if (grouperLoaderLdapName != null) {
                AttributeAssign assign = GROUP.getAttributeDelegate().retrieveAssignment("assign", grouperLoaderLdapName, true, false);
                if (assign != null) {
                  foundLoaderType = true;
                  GrouperLoaderType.validateAndScheduleLdapLoad(assign, null, false);
                }
              }
            }
            
            if (!foundLoaderType) {
              throw new RuntimeException("Group is not a loader group.");
            }
          } catch (Exception e) {

            LOG.error("Error scheduling loader job from ui for group: " + GROUP.getName(), e);
            
            //lets show an error message on the new screen  
            guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error,
                TextContainer.retrieveFromRequest().getText().get("loaderGroupScheduleError") + "<br />"
                    + e.getMessage()));
            return null;
          }

          return null;
        }
      });

      //lets show a success message on the new screen
      guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success,
          TextContainer.retrieveFromRequest().getText().get("loaderGroupScheduleSuccess")));

      filterHelper(request, response, group);

    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * this subjects privileges inherited from folders
   * @param request
   * @param response
   */
  public void inheritedPrivilegesAssignedToThisGroupFromFolders(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
    
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();

      if (group == null) {
        return;
      }

      // SECURITY: same gate as UiV2Subject.thisSubjectsPrivilegesInheritedFromFolders and the menu link
      // (uiV2.privilegeInheritanceReadRequireAdmin / ...ReadRequireGroup), so calling this operation
      // directly does not bypass a site's lockdown of the privilege inheritance screens
      if (!GrouperRequestContainer.retrieveFromRequestOrCreate().getRulesContainer().isCanReadPrivilegeInheritance()) {
        throw new RuntimeException("Not allowed to read privilege inheritance! " + GrouperUtil.subjectToString(loggedInSubject));
      }

      //if viewing a subject, and that subject is a group, just show the group screen
      GrouperSubject grouperSubject = new GrouperSubject(group);

      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
      RulesContainer rulesContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getRulesContainer();
      
      Set<GuiRuleDefinition> guiRuleDefinitions = new TreeSet<GuiRuleDefinition>();
      {
        Set<RuleDefinition> groupRuleDefinitions  = RuleFinder.findSubjectPrivilegeInheritRules(grouperSubject, true);
        for (RuleDefinition ruleDefinition : GrouperUtil.nonNull(groupRuleDefinitions)) {
          GuiRuleDefinition guiRuleDefinition = new GuiRuleDefinition(ruleDefinition);
          if (guiRuleDefinition.getOwnerGuiStem() != null) {
            guiRuleDefinitions.add(guiRuleDefinition);
          }
        }
      }
      
      rulesContainer.setGuiRuleDefinitions(guiRuleDefinitions);
  
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/group/assignedToGroupInheritedPrivilegesInvolvement.jsp"));
  
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }
  
  /**
   * convert group to role from permissions screen
   * @param request
   * @param response
   */
  public void convertGroupToRole(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
    
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();
      
      if (group == null) {
        return;
      }
      
      //update the group
      group.setTypeOfGroup(TypeOfGroup.role);
      group.store();

      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
      guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2GroupPermission.groupPermission&groupId=" + group.getId() + "')"));
      
      //lets show a success message on the new screen
      guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
          TextContainer.retrieveFromRequest().getText().get("groupConvertedToRoleSuccess")));
  
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
  }

/**
   * combo filter create group folder.  Note, this cannot be composite (since you cant
   * add members to a composite)
   * @param request
   * @param response
   */
  public void groupRoleAssignPermissionFilter(final HttpServletRequest request, HttpServletResponse response) {
  
    //run the combo logic
    DojoComboLogic.logic(request, response, new DojoComboQueryLogicBase<Group>() {
  
      /**
       * 
       */
      @Override
      public Group lookup(HttpServletRequest localRequest, GrouperSession grouperSession, String query) {
        Subject loggedInSubject = grouperSession.getSubject();
        GroupFinder groupFinder = new GroupFinder().assignPrivileges(AccessPrivilege.ATTRIBUTE_UPDATE_PRIVILEGES)
            .assignSubject(loggedInSubject)
            .assignFindByUuidOrName(true).assignScope(query).addTypeOfGroup(TypeOfGroup.role);
        
        return groupFinder.findGroup();
      }
  
      /**
       * 
       */
      @Override
      public Collection<Group> search(HttpServletRequest localRequest, GrouperSession grouperSession, String query) {
        Subject loggedInSubject = grouperSession.getSubject();
        
        int groupComboSize = GrouperUiConfig.retrieveConfig().propertyValueInt("uiV2.groupComboboxResultSize", 200);
        QueryOptions queryOptions = QueryOptions.create(null, null, 1, groupComboSize);
        GroupFinder groupFinder = new GroupFinder().assignPrivileges(AccessPrivilege.ATTRIBUTE_UPDATE_PRIVILEGES)
            .assignScope(query).assignSubject(loggedInSubject)
            .assignSplitScope(true).assignQueryOptions(queryOptions).addTypeOfGroup(TypeOfGroup.role);
        
        return groupFinder.findGroups();
        
      }
  
      /**
       * 
       * @param t
       * @return id
       */
      @Override
      public String retrieveId(GrouperSession grouperSession, Group t) {
        return t.getId();
      }
      
      /**
       * 
       */
      @Override
      public String retrieveLabel(GrouperSession grouperSession, Group t) {
        return t.getDisplayName();
      }
  
      /**
       * 
       */
      @Override
      public String retrieveHtmlLabel(GrouperSession grouperSession, Group t) {
        //description could be null?
        String label = GrouperUiUtils.escapeHtml(t.getDisplayName(), true);
        String htmlLabel = "<img src=\"../../grouperExternal/public/assets/images/group.gif\" /> " + label;
        return htmlLabel;
      }
  
    });
    
  }

  /**
   * get the status of a report
   * @param request
   * @param response
   */
  public void groupEditCompositeStatus(HttpServletRequest request, HttpServletResponse response) {
    String sessionId = request.getSession().getId();
    String uniqueCompositeId = request.getParameter("uniqueCompositeId");
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    GrouperSession grouperSession = GrouperSession.start(loggedInSubject);

    try {
      groupEditCompositeStatusHelper(sessionId, uniqueCompositeId);
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

  }
  
  /**
   * get the status of a report
   */
  private void groupEditCompositeStatusHelper(String sessionId, String uniqueCompositeId) {
    
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();
    
    debugMap.put("method", "groupEditCompositeStatusHelper");
    debugMap.put("sessionId", GrouperUtil.abbreviate(sessionId, 8));
    debugMap.put("uniqueCompositeId", GrouperUtil.abbreviate(uniqueCompositeId, 8));
  
    long startNanos = System.nanoTime();
    try {
      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
  
      MultiKey reportMultiKey = new MultiKey(sessionId, uniqueCompositeId);
      
      GroupContainer groupContainer = compositeThreadProgress.get(reportMultiKey);
  
  
      if (groupContainer != null) {
        
        GrouperRequestContainer.retrieveFromRequestOrCreate().setGroupContainer(groupContainer);
        
        //show the report screen
        guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#id_"+uniqueCompositeId, 
            "/WEB-INF/grouperUi2/group/groupEditCompositeProgress.jsp"));
        
        ProgressBean progressBean = groupContainer.getProgressBean();

        // endless loop?
        if (progressBean.isThisLastStatus()) {
          return;
        }
        
        if (progressBean.isHasException()) {
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, 
              TextContainer.retrieveFromRequest().getText().get("groupCompositeException")));
          // it has an exception, leave it be
          compositeThreadProgress.put(reportMultiKey, null);
          return;
        }
        // kick it off again?
        debugMap.put("complete", progressBean.isComplete());
        if (!progressBean.isComplete()) {
          int progressRefreshSeconds = GrouperUiConfig.retrieveConfig().propertyValueInt("grouperUi.composite.progressRefreshSeconds");
          progressRefreshSeconds = Math.max(progressRefreshSeconds, 1);
          progressRefreshSeconds *= 1000;
          guiResponseJs.addAction(GuiScreenAction.newScript("setTimeout(function() {ajax('../app/UiV2Group.groupEditCompositeStatus?uniqueCompositeId=" + uniqueCompositeId + "')}, " + progressRefreshSeconds + ")"));
        } else {
          // it is complete, leave it be
          compositeThreadProgress.put(reportMultiKey, null);
          
          //go back to view group
          guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Group.viewGroup&groupId=" + groupContainer.getGuiGroup().getGroup().getId() + "');"));
          
          if (progressBean.getCountOfFutureEnabledDeletedMemberships() > 0) {
            guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
                TextContainer.retrieveFromRequest().getText().get("groupCompositeCountOfFutureEnabledDeletedMembershipsGreaterThanZero")));
          } else {
            guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
                TextContainer.retrieveFromRequest().getText().get("groupCompositeSuccess")));
          }
  
        }
      } else {
        //go back to main screen
        guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Main.indexMain');"));
      }
    } catch (RuntimeException re) {
      debugMap.put("exception", GrouperUtil.getFullStackTrace(re));
      throw re;
    } finally {
      if (LOG.isDebugEnabled()) {
        debugMap.put("tookMillis", (System.nanoTime()-startNanos)/1000000);
        LOG.debug(GrouperUtil.mapToString(debugMap));
      }
    }
  
  
  }
  
  /**
   * view rules screen on a folder
   * @param request
   * @param response
   */
  public void viewGroupRules(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;

    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
            
      group = retrieveGroupHelper(request, AccessPrivilege.READ).getGroup();
      
      if (group == null) {
        return;
      }
      
      final GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs(); 
      
      final GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
      RulesContainer rulesContainer = grouperRequestContainer.getRulesContainer();
      
      Set<RuleDefinition> ruleDefinitions = RuleFinder.retrieveRuleDefinitionsForGrouperObject(group);
      
      Set<GuiRuleDefinition> guiRules = new TreeSet<>();
      
      for (RuleDefinition ruleDefinition: ruleDefinitions) {
        GuiRuleDefinition guiRuleDefinition = new GuiRuleDefinition(ruleDefinition);
        guiRules.add(guiRuleDefinition);
      }
      
      rulesContainer.setGuiRuleDefinitions(guiRules);
      
      boolean isRefOrBasis = grouperRequestContainer.getObjectTypeContainer().isRefOrBasisType();
      boolean canAdmin = grouperRequestContainer.getGroupContainer().isCanAdmin();
      String groupNamesRestrictRules = GrouperConfig.retrieveConfig().propertyValueString("rules.groupNamesRestrictRules", "");
      boolean groupInRestrictList = false;
      if (StringUtils.isNotBlank(groupNamesRestrictRules)) {
        Set<String> groupNamesSet = GrouperUtil.splitTrimToSet(groupNamesRestrictRules, ",");
        if (groupNamesSet.contains(group.getName())) {
          groupInRestrictList = true;
        }
      }
      rulesContainer.setNeedsViewPrivilegeOnCheckConditionResult((isRefOrBasis || groupInRestrictList) && !canAdmin);
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/group/groupRules.jsp"));
      
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
  }
  
  /**
   * show add rule screen
   * @param request
   * @param response
   */
  public void addRuleOnGroup(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;

    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
            
      group = retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();
      
      if (group == null) {
        return;
      }
      
      final GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
      RulesContainer rulesContainer = grouperRequestContainer.getRulesContainer();
      
      if (!rulesContainer.isCanAddRule()) {
        throw new RuntimeException("You don't have the right privileges to add/edit rules.");
      }
      
      String attributeAssignId = request.getParameter("ruleId");
      rulesContainer.setAttributeAssignId(attributeAssignId);
      
      final GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();  
      RuleConfig ruleConfig = new RuleConfig(loggedInSubject, group);
      populateRuleConfigFromScreen(request, ruleConfig);
      
      rulesContainer.setRuleConfig(ruleConfig);
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/group/addGroupRule.jsp"));
      
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
  }
  
  /**
   * show edit rule screen
   * @param request
   * @param response
   */
  public void editRuleOnGroup(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;

    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
            
      group = retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();
      
      if (group == null) {
        return;
      }
      
      final GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
      RulesContainer rulesContainer = grouperRequestContainer.getRulesContainer();
      
      if (!rulesContainer.isCanAddRule()) {
        throw new RuntimeException("You don't have the right privileges to add/edit rules.");
      }
      
      String attributeAssignId = request.getParameter("ruleId");
      
      final Group GROUP = group;
      RuleConfig ruleConfig = (RuleConfig) GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {
        
        @Override
        public Object callback(GrouperSession theGrouperSession) throws GrouperSessionException {
          return RuleService.getRuleConfig(GROUP, attributeAssignId, loggedInSubject);
        }
      });
      
      final GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();  
      
      Set<RuleDefinition> ruleDefinitions = RuleFinder.retrieveRuleDefinitionsForGrouperObject(group);
      RuleDefinition ruleDef = null;
      for (RuleDefinition ruleDefinition: ruleDefinitions) {
        if ( StringUtils.equals(ruleDefinition.getAttributeAssignType().getId(), attributeAssignId)) {
          ruleDef = ruleDefinition;
          break;
        }
      }
      
      if (ruleDef == null) {
        throw new RuntimeException("Invalid ruleId "+attributeAssignId); 
      }
      
      if (ruleDef.getPattern() != null) {
        ruleConfig.setPattern(ruleDef.getPattern().name());
      } else {
        ruleConfig.setPattern("custom");
      }
      ruleConfig.setRuleDefinition(ruleDef);
      
      String previousRuleId = request.getParameter("previousRuleId");
      
      if (StringUtils.isBlank(previousRuleId)) {
        // first time loading the screen. nothing to do
      } else {
        populateRuleConfigFromScreen(request, ruleConfig);
      }
      
      rulesContainer.setRuleConfig(ruleConfig);
      rulesContainer.setAttributeAssignId(attributeAssignId);
      
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", 
          "/WEB-INF/grouperUi2/group/addGroupRule.jsp"));
      
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
  }
  
  private void populateRuleConfigFromScreen(HttpServletRequest request, RuleConfig ruleConfig) {

    String grouperRulePattern = request.getParameter("grouperRulePattern");
    ruleConfig.setPattern(grouperRulePattern);

    boolean isCustom = StringUtils.isBlank(grouperRulePattern) || StringUtils.equals(grouperRulePattern, "custom");

    if (!isCustom) {

      // SECURITY (GRP-7359): a pattern only displays its own declared form elements, so read ONLY
      // those.  Do NOT read the raw check/if/then/arg/EL parameters for a pattern submit -- those
      // belong to the custom builder (which is wheel/root only), and reading them here would let a
      // crafted request smuggle extra rule attributes in under a pattern.  RuleService double-checks
      // that the built rule matches the claimed pattern (ruleMatchesClaimedPattern).
      List<GrouperConfigurationModuleAttribute> elementsToShow = RulePattern.valueOf(grouperRulePattern).getElementsToShow(ruleConfig.getGrouperObject(), ruleConfig.getRuleDefinition());

      for (GrouperConfigurationModuleAttribute attribute: elementsToShow) {
        String htmlElementName = "config_"+attribute.getConfigSuffix();

        if (attribute.getFormElement() == ConfigItemFormElement.CHECKBOX) {
          String[] parameterValues = request.getParameterValues(htmlElementName+"[]");
          if (parameterValues != null) {
            Arrays.sort(parameterValues);
            String join = GrouperUtil.join(parameterValues, ",");
            ruleConfig.getPatternPropertiesValues().put(attribute.getConfigSuffix(), join);
          }
        } else if (attribute.getFormElement() == ConfigItemFormElement.GROUPCOMBOBOX
            || attribute.getFormElement() == ConfigItemFormElement.STEMCOMBOBOX) {
          String value = request.getParameter(htmlElementName+"Name");
          if (StringUtils.isBlank(value)) {
            value = request.getParameter(htmlElementName+"NameDisplay");
          }
          ruleConfig.getPatternPropertiesValues().put(attribute.getConfigSuffix(), value);
        } else {
          String value = request.getParameter(htmlElementName);
          ruleConfig.getPatternPropertiesValues().put(attribute.getConfigSuffix(), value);
        }

      }

    } else {

      // custom rule (wheel/root only): the custom builder shows the raw check/if/then/arg/EL fields,
      // so read them here
      String ruleCheckType = request.getParameter("grouperRuleCheckType");
      ruleConfig.setCheckType(ruleCheckType);

      String grouperRuleCheckOwner = request.getParameter("grouperRuleCheckOwner");
      ruleConfig.setCheckOwner(grouperRuleCheckOwner);

      String grouperRuleCheckOwnerUuidOrName = request.getParameter("grouperRuleCheckOwnerUuidOrNameComboName");
      if (StringUtils.isBlank(grouperRuleCheckOwnerUuidOrName)) {
        grouperRuleCheckOwnerUuidOrName = request.getParameter("grouperRuleCheckOwnerUuidOrNameComboNameDisplay");
      }
      if (StringUtils.isBlank(grouperRuleCheckOwnerUuidOrName)) {
        grouperRuleCheckOwnerUuidOrName = request.getParameter("grouperRuleCheckOwnerUuidOrName");
      }
      ruleConfig.setCheckOwnerUuidOrName(grouperRuleCheckOwnerUuidOrName);

      String grouperRuleCheckOwnerStemScope = request.getParameter("grouperRuleCheckOwnerStemScope");
      ruleConfig.setCheckOwnerStemScope(grouperRuleCheckOwnerStemScope);

      String grouperRuleIfConditionOption = request.getParameter("grouperRuleIfConditionOption");
      ruleConfig.setIfConditionOption(grouperRuleIfConditionOption);

      String grouperRuleIfConditionOwner = request.getParameter("grouperRuleIfConditionOwner");
      ruleConfig.setIfConditionOwner(grouperRuleIfConditionOwner);

      String grouperRuleIfConditionEL = request.getParameter("grouperRuleIfConditionEL");
      ruleConfig.setIfConditionEl(grouperRuleIfConditionEL);

      String grouperRuleIfConditionOwnerUuidOrName = request.getParameter("grouperRuleIfConditionOwnerUuidOrNameComboName");
      if (StringUtils.isBlank(grouperRuleIfConditionOwnerUuidOrName)) {
        grouperRuleIfConditionOwnerUuidOrName = request.getParameter("grouperRuleIfConditionOwnerUuidOrNameComboNameDisplay");
      }
      if (StringUtils.isBlank(grouperRuleIfConditionOwnerUuidOrName)) {
        grouperRuleIfConditionOwnerUuidOrName = request.getParameter("grouperRuleIfConditionOwnerUuidOrName");
      }
      ruleConfig.setIfConditionOwnerUuidOrName(grouperRuleIfConditionOwnerUuidOrName);

      String grouperRuleIfConditionOwnerStemScope = request.getParameter("grouperRuleIfConditionOwnerStemScope");
      ruleConfig.setIfConditionOwnerStemScope(grouperRuleIfConditionOwnerStemScope);

      String grouperRuleThenOption = request.getParameter("grouperRuleThenOption");
      ruleConfig.setThenOption(grouperRuleThenOption);

      String grouperRuleThenEL = request.getParameter("grouperRuleThenEL");
      ruleConfig.setThenEl(grouperRuleThenEL);

      String grouperRuleCheckArg0 = request.getParameter("grouperRuleCheckArg0");
      ruleConfig.setCheckArg0(grouperRuleCheckArg0);

      String grouperRuleCheckArg1 = request.getParameter("grouperRuleCheckArg1");
      ruleConfig.setCheckArg1(grouperRuleCheckArg1);

      String grouperRuleIfConditionArg0 = request.getParameter("grouperRuleIfConditionArg0");
      ruleConfig.setIfConditionArg0(grouperRuleIfConditionArg0);

      String grouperRuleIfConditionArg1 = request.getParameter("grouperRuleIfConditionArg1");
      ruleConfig.setIfConditionArg1(grouperRuleIfConditionArg1);

      String grouperRuleThenArg0 = request.getParameter("grouperRuleThenArg0");
      ruleConfig.setThenArg0(grouperRuleThenArg0);

      String grouperRuleThenArg1 = request.getParameter("grouperRuleThenArg1");
      ruleConfig.setThenArg1(grouperRuleThenArg1);

      String grouperRuleThenArg2 = request.getParameter("grouperRuleThenArg2");
      ruleConfig.setThenArg2(grouperRuleThenArg2);

    }

    // the run-daemon checkbox is a separate control shown for both patterns and custom rules
    String grouperRuleRunDaemon = request.getParameter("grouperRuleRunDaemon");
    ruleConfig.setRunDaemon(GrouperUtil.booleanObjectValue(grouperRuleRunDaemon));

  }
  
  /**
   * delete rule
   * @param request
   * @param response
   */
  public void deleteRuleOnGroup(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;

    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
            
      group = retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();
      
      if (group == null) {
        return;
      }
      
      final GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
      
      final GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
      RulesContainer rulesContainer = grouperRequestContainer.getRulesContainer();
      
      String attributeAssignId = request.getParameter("ruleId");
      
      Set<RuleDefinition> ruleDefinitions = RuleFinder.retrieveRuleDefinitionsForGrouperObject(group);
      RuleDefinition ruleDef = null;
      for (RuleDefinition ruleDefinition: ruleDefinitions) {
        if ( StringUtils.equals(ruleDefinition.getAttributeAssignType().getId(), attributeAssignId)) {
          ruleDef = ruleDefinition;
          break;
        }
      }
      
      if (ruleDef == null) {
        throw new RuntimeException("Invalid ruleId "+attributeAssignId); 
      }
      
      GuiRuleDefinition guiRuleDefinition = new GuiRuleDefinition(ruleDef);
      if (!guiRuleDefinition.isCanEditRule()) {
        throw new RuntimeException("Cannot edit rule");
      }

      // SECURITY (GRP-7359): a custom rule (one that matches no predefined pattern, including every
      // EL rule) runs arbitrary logic as GrouperSystem, so only wheel/root may delete one.  The
      // delete below runs in a root session, so enforce this against the real logged in user here.
      if (!RuleService.allowedToManageRule(loggedInSubject, ruleDef)) {
        throw new RuntimeException("Only a Grouper administrator can delete a custom rule.");
      }

      GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {

        @Override
        public Object callback(GrouperSession theGrouperSession) throws GrouperSessionException {

          RuleService.deleteRuleAttributes(attributeAssignId);
          return null;
        }
      });

      RuleEngine.clearRuleEngineCache();
      
      guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Group.viewGroupRules&groupId=" + group.getId() + "')"));
      guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, 
          TextContainer.retrieveFromRequest().getText().get("grouperRuleConfigDeleteSuccess")));
     
      
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
  }
  
  /**
   * submit add rule screen
   * @param request
   * @param response
   */
  @SuppressWarnings({ "unchecked" })
  public void addRuleOnGroupSubmit(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;

    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
            
      group = retrieveGroupHelper(request, AccessPrivilege.ADMIN).getGroup();
      
      if (group == null) {
        return;
      }
      
      final GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
      
      final GrouperRequestContainer grouperRequestContainer = GrouperRequestContainer.retrieveFromRequestOrCreate();
      RulesContainer rulesContainer = grouperRequestContainer.getRulesContainer();
      
      if (!rulesContainer.isCanAddRule()) {
        throw new RuntimeException("You don't have the right privileges to add/edit rules.");
      }
      
      String attributeAssignId = request.getParameter("ruleId");
      
      RuleConfig ruleConfig = new RuleConfig(loggedInSubject, group);
      populateRuleConfigFromScreen(request, ruleConfig);
      
      rulesContainer.setRuleConfig(ruleConfig);
      
      Map<String, List<String>> typeWithMessages = null;
      if (StringUtils.isNotBlank(ruleConfig.getPattern()) && !StringUtils.equals(ruleConfig.getPattern(), "custom")) {
        
        List<String> errorsDuringValidation = ruleConfig.getRulePattern().validate(ruleConfig, loggedInSubject);
        if (errorsDuringValidation.size() > 0) {
          for (String error: errorsDuringValidation) {
            guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, GrouperUiUtils.escapeHtml(error, true)));
          }
          return;
        }
        
        typeWithMessages =  (Map<String, List<String>>) GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {
          
          @Override
          public Object callback(GrouperSession theGrouperSession) throws GrouperSessionException {
            
            return ruleConfig.getRulePattern().save(ruleConfig, attributeAssignId);
          }
        });
        
      } else {
        Group GROUP = group;
        typeWithMessages =  (Map<String, List<String>>) GrouperSession.internal_callbackRootGrouperSession(new GrouperSessionHandler() {
          @Override
          public Object callback(GrouperSession theGrouperSession) throws GrouperSessionException {
            return RuleService.saveOrUpdateRuleAttributes(ruleConfig, GROUP, attributeAssignId);
          }
        });
                
      }
      
      if (typeWithMessages.get("ERROR") != null && typeWithMessages.get("ERROR").size() > 0) {
        
        for (String error: typeWithMessages.get("ERROR")) {
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error, GrouperUiUtils.escapeHtml(error, true)));
        }
        
        return;
      } else if (typeWithMessages.get("WARN") != null && typeWithMessages.get("WARN").size() > 0) {
        guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Group.viewGroupRules&groupId=" + group.getId() + "')"));
        for (String warning: typeWithMessages.get("WARN")) {
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.info, GrouperUiUtils.escapeHtml(warning, true)));
        }
      } else if (typeWithMessages.get("SUCCESS") != null && typeWithMessages.get("SUCCESS").size() > 0) {
        guiResponseJs.addAction(GuiScreenAction.newScript("guiV2link('operation=UiV2Group.viewGroupRules&groupId=" + group.getId() + "')"));
        for (String successMessages: typeWithMessages.get("SUCCESS")) {
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success, successMessages));
        }
      }


//      guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.success,
//          TextContainer.retrieveFromRequest().getText().get("grouperReportConfigAddEditSuccess")));

    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

  }

  public void viewHistoryChart(HttpServletRequest request, HttpServletResponse response) {
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();

    GrouperSession grouperSession = null;

    Group group = null;
    try {
      grouperSession = GrouperSession.start(loggedInSubject);

      group = retrieveGroupHelper(request, AccessPrivilege.READ).getGroup();

      if (group == null) {
        return;
      }

      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId", "/WEB-INF/grouperUi2/group/groupViewHistoryChart.jsp"));

    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  public void viewHistoryChartResults(HttpServletRequest request, HttpServletResponse response) {
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();

    //initialize the bean
    GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
    GroupContainer groupContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getGroupContainer();

    GrouperSession grouperSession = null;

    Group group = null;
    try {
      grouperSession = GrouperSession.start(loggedInSubject);

      group = retrieveGroupHelper(request, AccessPrivilege.READ).getGroup();

      if (group == null) {
        throw new RuntimeException("Group does not exist");
      }
      groupContainer.setGuiGroup(new GuiGroup(group));

      //if the user is allowed
      if (!GrouperRequestContainer.retrieveFromRequestOrCreate().getGroupContainer().isCanRead()) {

        guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.error,
                TextContainer.retrieveFromRequest().getText().get("groupNotAllowedToViewHistoryChart")));
        guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperMainContentDivId",
                "/WEB-INF/grouperUi2/group/viewGroup.jsp"));
        return;
      }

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
        int defaultRelativeDays = -1 * GrouperUiConfig.retrieveConfig().propertyValueInt("grouperUi.membershipHistoryChart.defaultDays", 7);

        String dateFromRelative = request.getParameter("dateFromRelative");
        int dateFromRelativeValue = GrouperUtil.isEmpty(dateFromRelative) ? defaultRelativeDays : -1 * Integer.parseInt(dateFromRelative);
        String dateScale = request.getParameter("dateFromRelativeScale");

        dateFromDate = GrouperUiUtils.offsetCalendar(
                null,
                dateFromRelativeValue,
                GrouperUtil.isEmpty(request.getParameter("dateFromRelativeScale")) ? "days" : dateScale);

        dateToDate = new Date();
      }

      // If there was no input start date, get the earliest date among all activity, direct/indirect, members/privileges
      if (dateFromDate == null) {
        String activityQuery = """
        select MIN(FLOOR(v.membership_start_time/(1e6*86400)) * 86400 * 1000) as start_time
        from grouper_pit_memberships_all_v v
        join grouper_pit_groups g on v.owner_group_id = g.id
        where g.source_id = ?
      """;

        Long dateFloorMillis = new GcDbAccess().sql(activityQuery).addBindVar(group.getId()).select(Long.class);
        if (dateFloorMillis == null) {
          // no member data
          guiResponseJs.addAction(GuiScreenAction.newMessage(GuiMessageType.info, "No data for this time period"));
          return;
        }

        dateFromDate = new Date(dateFloorMillis);
      }

      String memberAddQuery = """
      select trunc(v.membership_start_time / 1e6) as started_epoch,
       case when v.depth = 0 then 'direct' else 'indirect' end as is_direct
          from grouper_pit_memberships_all_v v
          join grouper_pit_fields f on v.field_id = f.id
          join grouper_pit_groups g on v.owner_group_id = g.id
          where g.source_id = ?
          and f.name = 'members'
          and v.membership_start_time between ? and ?
      """;

      // Create buckets for each time division
      long dateFromEpoch = dateFromDate.getTime() / 1000;
      long dateToEpoch = dateToDate.getTime() / 1000;

      int numBuckets = GrouperUiConfig.retrieveConfig().propertyValueInt("grouperUi.membershipHistoryChart.numTicks", 30);
      List<Integer> directAddData = new ArrayList<>(Collections.nCopies(numBuckets, 0));
      List<Integer> indirectAddData = new ArrayList<>(Collections.nCopies(numBuckets, 0));

      List<Object[]>  memberAddQueryResults = new GcDbAccess().sql(memberAddQuery)
              .addBindVar(group.getId())
              .addBindVar(dateFromEpoch * 1e6)
              .addBindVar(dateToEpoch * 1e6)
              .selectList(Object[].class);

      for (Object[] row : memberAddQueryResults) {
        long epoch = ((BigDecimal) row[0]).longValueExact();
        String type = (String) row[1];
        int bucket = new BigDecimal(numBuckets * (epoch - dateFromEpoch) / (dateToEpoch - dateFromEpoch)).intValue();
        if ("direct".equals(type)) {
          directAddData.set(bucket, directAddData.get(bucket) + 1);
        } else {
          indirectAddData.set(bucket, indirectAddData.get(bucket) + 1);
        }
      }

      List<Long> dateData = new ArrayList<>();
      for (long r = 0; r < numBuckets ; r++) {
        dateData.add(dateFromEpoch + (dateToEpoch - dateFromEpoch) * r / numBuckets);
      }

      ChartTimelineData memberAddData = new ChartTimelineData(dateData, directAddData, indirectAddData);


      String memberDeleteQuery = """
      select trunc(v.membership_end_time / 1e6) as ended_epoch,
       case when v.depth = 0 then 'direct' else 'indirect' end as is_direct
          from grouper_pit_memberships_all_v v
          join grouper_pit_fields f on v.field_id = f.id
          join grouper_pit_groups g on v.owner_group_id = g.id
          where g.source_id = ?
          and f.name = 'members'
          and v.membership_end_time between ? and ?
      """;

      // Create buckets for each time division
      List<Integer> directDeleteData = new ArrayList<>(Collections.nCopies(numBuckets, 0));
      List<Integer> indirectDeleteData = new ArrayList<>(Collections.nCopies(numBuckets, 0));

      List<Object[]>  memberDeleteQueryResults = new GcDbAccess().sql(memberDeleteQuery)
              .addBindVar(group.getId())
              .addBindVar(dateFromEpoch * 1e6)
              .addBindVar(dateToEpoch * 1e6)
              .selectList(Object[].class);

      for (Object[] row : memberDeleteQueryResults) {
        long epoch = ((BigDecimal) row[0]).longValueExact();
        String type = (String) row[1];
        int bucket = new BigDecimal(numBuckets * (epoch - dateFromEpoch) / (dateToEpoch - dateFromEpoch)).intValue();
        if ("direct".equals(type)) {
          directDeleteData.set(bucket, directDeleteData.get(bucket) + 1);
        } else {
          indirectDeleteData.set(bucket, indirectDeleteData.get(bucket) + 1);
        }
      }

      ChartTimelineData memberDeleteData = new ChartTimelineData(dateData, directDeleteData, indirectDeleteData);

      if ("export".equals(request.getParameter("action"))) {
        exportChartAllFieldsToBrowser(response, group, memberAddData, memberDeleteData);
        throw new ControllerDone();
      }

      guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#grouperhistoryChartDivId", "/WEB-INF/grouperUi2/group/groupVewHistoryChartContents.jsp"));

      guiResponseJs.addAction(GuiScreenAction.newAssign("memberAddData", memberAddData));
      guiResponseJs.addAction(GuiScreenAction.newAssign("memberDeleteData", memberDeleteData));

      guiResponseJs.addAction(GuiScreenAction.newScript("drawGraphModuleD3()"));
    } catch (NumberFormatException e) {
      throw new RuntimeException("Unable to parse integer: " + e.getMessage());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * view group
   * @param request
   * @param response
   */
  public void viewGroupSummaryMore(HttpServletRequest request, HttpServletResponse response) {
    
    final Subject loggedInSubject = GrouperUiFilter.retrieveSubjectLoggedIn();
    
    GrouperSession grouperSession = null;
  
    Group group = null;
  
    try {
  
      grouperSession = GrouperSession.start(loggedInSubject);
  
      group = retrieveGroupHelper(request, AccessPrivilege.VIEW).getGroup();
      
      if (group == null) {
        return;
      }

      GuiResponseJs guiResponseJs = GuiResponseJs.retrieveGuiResponseJs();
      
      GroupSummaryContainer groupSummaryContainer = GrouperRequestContainer.retrieveFromRequestOrCreate().getGroupSummaryContainer();
      
      boolean isAdmin = group.canHavePrivilege(loggedInSubject, AccessPrivilege.ADMIN.getName(), false);
      boolean isReader = group.canHavePrivilege(loggedInSubject, AccessPrivilege.READ.getName(), false);

      //memberships section
      {
        if (isReader) {
          // ok to include disabled sources so the summary isn't hiding that data?
          Collection<Source> sources = SourceManager.getInstance().getSources();
          Iterator<Source> iterator = sources.iterator();
          while (iterator.hasNext()) {
            Source source = iterator.next();
            if (source.getId().equals("g:gsa")) {
              //This is to filter group type members
              iterator.remove();
            }
          }
          
          // all counts and lists in the summary are enabled memberships only: a disabled membership
          // (e.g. its end date passed) does not make the subject a member

          // get not-group members count
          // count distinct members, not memberships: a subject with multiple paths has one row per path
          int directNotGroupMembersCount = new MembershipFinder().addField(Group.getDefaultList())
              .addGroup(group)
              .assignSources(new HashSet<Source>(sources))
              .assignEnabled(true)
              .findCountForMember();
          groupSummaryContainer.setNotGroupMembersCount(directNotGroupMembersCount); // members that are non-groups
           
           //get total members count (direct + indirect and subjects + groups)
           int totalMembersCount = new MembershipFinder().addField(Group.getDefaultList())
              .addGroup(group)
              .assignEnabled(true)
              .findCountForMember();
           groupSummaryContainer.setTotalMembersCount(totalMembersCount);
           
           
           //get total direct members count 
           QueryOptions queryOptions = new QueryOptions();
           queryOptions.retrieveCount(true);
           queryOptions.retrieveResults(false);
           new MembershipFinder().addField(Group.getDefaultList())
              .addGroup(group).assignQueryOptionsForMember(queryOptions)
              .assignMembershipType(MembershipType.IMMEDIATE)
              .assignEnabled(true)
              .findMembershipResult();
          
          int directMembersCount = queryOptions.getCount().intValue();
          groupSummaryContainer.setDirectMembersCount(directMembersCount); // members that are direct and subjects + groups
          
          // get direct group members count
          queryOptions = new QueryOptions();
          queryOptions.retrieveCount(true);
          queryOptions.retrieveResults(false);
          
          new MembershipFinder().addField(Group.getDefaultList())
          .addGroup(group).assignQueryOptionsForMember(queryOptions)
          .addSourceId("g:gsa")
          .assignMembershipType(MembershipType.IMMEDIATE)
          .assignEnabled(true)
          .findMembershipResult();
          
          int directGroupMembersCount = queryOptions.getCount().intValue();

          // security: list and count only the member groups the user can VIEW (READ on this group
          // does not authorize seeing the names of private member groups)
          boolean canViewAllGroups = GroupSummaryRelatedGroups.canViewAllGroups(loggedInSubject);

          if (directGroupMembersCount > 0 && (!canViewAllGroups || directGroupMembersCount < 5)) {

            MembershipResult membershipResult = new MembershipFinder()
            .addField(Group.getDefaultList())
            .addGroup(group)
            .addSourceId("g:gsa")
            .assignMembershipType(MembershipType.IMMEDIATE)
            .assignEnabled(true)
            .findMembershipResult();

            Set<Member> directGroupMembers = membershipResult.members();
            Set<String> groupIds = new HashSet<String>();
            for (Member member: directGroupMembers) {
              groupIds.add(member.getSubjectId());
            }
            Set<Group> directGroups = GroupSummaryRelatedGroups.viewableGroups(groupIds);
            if (!canViewAllGroups) {
              directGroupMembersCount = directGroups.size();
            }
            if (directGroupMembersCount < 5) {
              Set<GuiGroup> directGuiGroups = GuiGroup.convertFromGroups(directGroups);
              groupSummaryContainer.setDirectGroupMembers(directGuiGroups);
            }
          }
          groupSummaryContainer.setDirectGroupMembersCount(directGroupMembersCount);
          
          // find the number of groups where this group is being used as a member
          Member member = MemberFinder.findBySubject(grouperSession, group.toSubject(), false);
          if (member != null) {
            queryOptions = new QueryOptions();
            queryOptions.retrieveCount(true);
            queryOptions.retrieveResults(false);
            new MembershipFinder()
            .addField(Group.getDefaultList())
            .addMemberId(member.getId())
            .assignQueryOptionsForMember(queryOptions)
            .assignEnabled(true)
            .findMembershipResult();
            
            int countWhereTheGroupIsMember = queryOptions.getCount().intValue();
            groupSummaryContainer.setGroupAsMemberCount(countWhereTheGroupIsMember);
            
            
            if (countWhereTheGroupIsMember < 5) {
              //show the actual groups now
              MembershipResult membershipResult = new MembershipFinder()
              .addField(Group.getDefaultList())
              .addMemberId(member.getId())
              .assignEnabled(true)
              .findMembershipResult();
              
              Set<Group> groupsWhereTheCurrentGroupIsMemberOf = membershipResult.groups();
              Set<GuiGroup> guiGroupsWhereTheCurrentGroupIsMemberOf = GuiGroup.convertFromGroups(groupsWhereTheCurrentGroupIsMemberOf);
              groupSummaryContainer.setGroupsWhereTheCurrentGroupIsMemberOf(guiGroupsWhereTheCurrentGroupIsMemberOf);
            }
            
          }
        }
      }
      
      //privileges section
      {
        if (isAdmin) {
          
          int nonGroupTotalPrivilegesCount = MembershipFinder.retrieveNonGroupTotalPrivilegesCount(group.getId());
          groupSummaryContainer.setNonGroupTotalPrivilegesCount(nonGroupTotalPrivilegesCount);
          int totalPrivilegesCount = MembershipFinder.retrieveTotalPrivilegesCount(group.getId());
          groupSummaryContainer.setTotalPrivilegesCount(totalPrivilegesCount);
          int directPrivilegesCount = MembershipFinder.retrieveDirectPrivilegesCount(group.getId());
          groupSummaryContainer.setDirectPrivilegesCount(directPrivilegesCount);
          int directGroupPrivilegesCount = MembershipFinder.retrieveDirectGroupPrivilegesCount(group.getId());

          // security: the related group ids come from raw SQL; list and count only the groups the
          // user can VIEW (ADMIN on this group does not authorize seeing other private groups)
          boolean canViewAllGroups = GroupSummaryRelatedGroups.canViewAllGroups(loggedInSubject);

          if (directGroupPrivilegesCount > 0 && (!canViewAllGroups || directGroupPrivilegesCount < 5)) {
            Set<String> directGroupPrivileges = new TreeSet<String>(MembershipFinder.retrieveDirectGroupPrivileges(group.getId()));
            Set<Group> directGroupPrivilgesGroups = GroupSummaryRelatedGroups.viewableGroups(directGroupPrivileges);
            if (!canViewAllGroups) {
              directGroupPrivilegesCount = directGroupPrivilgesGroups.size();
            }

            if (directGroupPrivilegesCount > 0 && directGroupPrivilegesCount < 5) {
              // this is already sorted
              Set<GuiGroup> directGuiGroupPrivilgesGroups = GuiGroup.convertFromGroups(directGroupPrivilgesGroups);

              groupSummaryContainer.setDirectGroupPrivilegesGroups(directGuiGroupPrivilgesGroups);
            }
          }
          groupSummaryContainer.setDirectGroupPrivilegesCount(directGroupPrivilegesCount);
          int countOfWhereGroupIsBeingUsedInPrivileges = MembershipFinder.retrieveCountOfWhereGroupIsBeingUsedInPrivileges(group.getId());
          Set<Group> groupsWhereGroupIsBeingUsedInPrivileges = null;
          if (countOfWhereGroupIsBeingUsedInPrivileges > 0 && !canViewAllGroups) {
            groupsWhereGroupIsBeingUsedInPrivileges = GroupSummaryRelatedGroups.viewableGroups(
                MembershipFinder.retrieveGroupIdsWhereGroupIsBeingUsedInPrivileges(group.getId()));
            countOfWhereGroupIsBeingUsedInPrivileges = groupsWhereGroupIsBeingUsedInPrivileges.size();
          }
          groupSummaryContainer.setCountOfWhereGroupIsBeingUsedInPrivileges(countOfWhereGroupIsBeingUsedInPrivileges);
          if (countOfWhereGroupIsBeingUsedInPrivileges > 0 && countOfWhereGroupIsBeingUsedInPrivileges < 5) {
            if (groupsWhereGroupIsBeingUsedInPrivileges == null) {
              groupsWhereGroupIsBeingUsedInPrivileges = GroupSummaryRelatedGroups.viewableGroups(
                  MembershipFinder.retrieveGroupIdsWhereGroupIsBeingUsedInPrivileges(group.getId()));
            }
            Set<GuiGroup> guiGroupsWhereGroupIsBeingUsedInPrivileges = GuiGroup.convertFromGroups(groupsWhereGroupIsBeingUsedInPrivileges);
            groupSummaryContainer.setGroupsWhereGroupIsBeingUsedInPrivileges(guiGroupsWhereGroupIsBeingUsedInPrivileges);
          }
          
        }
      }
      
      if (isReader) {
        guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#groupMembershipSummaryCellId", 
            "/WEB-INF/grouperUi2/group/groupSummaryMoreMemberships.jsp"));
      }
      if (isAdmin) {
        // show the row from the jsp
        guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#groupPrivilegeSummaryCellId", 
            "/WEB-INF/grouperUi2/group/groupSummaryMorePrivileges.jsp"));
        
        // show the row with javascript
        guiResponseJs.addAction(GuiScreenAction.newScript("$('#groupPrivilegeSummaryRowId').show('slow');"));
      }
      
      //attributes section
      {
        
        if (group.canHavePrivilege(loggedInSubject, AccessPrivilege.GROUP_ATTR_READ.getName(), false)) {
          int countOfNonBuiltInAttributes = Hib3AttributeAssignDAO.countOfNonBuiltInAttributes(group.getId());
          groupSummaryContainer.setAttributeAssignmentsCount(countOfNonBuiltInAttributes);

          // show the row from the jsp
          guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#groupAttributesSummaryCellId", 
              "/WEB-INF/grouperUi2/group/groupSummaryMoreAttributes.jsp"));

          guiResponseJs.addAction(GuiScreenAction.newScript("$('#groupAttributesSummaryRowId').show('slow');"));
        }
      }
      
      //provisioning section
      {
        
        if (isAdmin) {
          List<GrouperProvisioningAttributeValue> provisioningAttributeValues = GrouperProvisioningService.getProvisioningAttributeValues(group);
          
          // remove values which are not provisionable
          Iterator<GrouperProvisioningAttributeValue> iterator = provisioningAttributeValues.iterator();
          while (iterator.hasNext()) {
            GrouperProvisioningAttributeValue grouperProvisioningAttributeValue = iterator.next();
            
            if (!grouperProvisioningAttributeValue.isDoProvision()) {
              iterator.remove();
            }
          }
          
          groupSummaryContainer.setProvisioningAssignmentCount(provisioningAttributeValues.size());
          
          if (provisioningAttributeValues.size() < 10) {
            Map<String, GrouperProvisioningTarget> allTargets = GrouperProvisioningSettings.getTargets(true);
            List<GrouperProvisioningAttributeValue> provisioningAttributeValuesViewable = new ArrayList<GrouperProvisioningAttributeValue>();
            Set<String> targetNamesAlreadyAdded = new HashSet<>();
            for (GrouperProvisioningAttributeValue grouperProvisioningAttributeValue: provisioningAttributeValues) {
              
              String localTargetName = grouperProvisioningAttributeValue.getTargetName();
              GrouperProvisioningTarget grouperProvisioningTarget = allTargets.get(localTargetName);
              if (grouperProvisioningTarget != null && GrouperProvisioningService.isTargetViewable(grouperProvisioningTarget, loggedInSubject, group)) {
                provisioningAttributeValuesViewable.add(grouperProvisioningAttributeValue);
                targetNamesAlreadyAdded.add(grouperProvisioningAttributeValue.getTargetName());
              }
            }
            
            // convert from raw to gui
            List<GuiGrouperProvisioningAttributeValue> guiGrouperProvisioningAttributeValues = GuiGrouperProvisioningAttributeValue.convertFromGrouperProvisioningAttributeValues(provisioningAttributeValuesViewable, group);
            
            Collections.sort(guiGrouperProvisioningAttributeValues, new Comparator<GuiGrouperProvisioningAttributeValue>() {

              @Override
              public int compare(GuiGrouperProvisioningAttributeValue o1,
                  GuiGrouperProvisioningAttributeValue o2) {
                return o1.getExternalizedName().compareTo(o2.getExternalizedName());
              }
            });
            
            groupSummaryContainer.setGuiGrouperProvisioningAttributeValues(guiGrouperProvisioningAttributeValues);
            
          }
          guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#groupProvisioningSummaryCellId", 
              "/WEB-INF/grouperUi2/group/groupSummaryMoreProvisioning.jsp"));

          guiResponseJs.addAction(GuiScreenAction.newScript("$('#groupConfigurationProvisioningRowId').show('slow');"));
          
        }
      }
      
      //recent memberships changes section
      if (isReader) {
        
        String sql = """
           select count(*) as added_membership_count
           from grouper_pit_memberships pitm
           join grouper_pit_groups pitg 
             on pitm.owner_group_id = pitg.id
           join grouper_pit_fields pitf 
             on pitm.field_id = pitf.id
             where pitg.source_id = ?
             and pitm.start_time >= ?
             and pitm.start_time < ?
             and pitf.name = 'members'
                  """;
        
        int newMembershipsInTheLastMonth = new GcDbAccess().sql(sql)
          .addBindVar(group.getId())
          .addBindVar((System.currentTimeMillis() - 30L * 24L * 60L * 60L * 1000L) * 1000L)
          .addBindVar(System.currentTimeMillis() * 1000L)
          .select(int.class);
        groupSummaryContainer.setNewMembershipsInTheLastMonth(newMembershipsInTheLastMonth);
       
        sql = """
             select count(*) as removed_membership_count
             from grouper_pit_memberships pitm
             join grouper_pit_groups pitg 
               on pitm.owner_group_id = pitg.id
             join grouper_pit_fields pitf 
               on pitm.field_id = pitf.id
             where pitg.source_id = ?
               and pitm.end_time is not null
               and pitm.end_time >= ?
               and pitm.end_time < ?
               and pitf.name = 'members'
             """;
       
        int membershipsRemovedInTheLastMonth = new GcDbAccess().sql(sql)
            .addBindVar(group.getId())
            .addBindVar((System.currentTimeMillis() - 30L * 24L * 60L * 60L * 1000L) * 1000L)
            .addBindVar(System.currentTimeMillis() * 1000L)
            .select(int.class);
        groupSummaryContainer.setMembershipsRemovedInTheLastMonth(membershipsRemovedInTheLastMonth);
        
        // show the row from the jsp
        guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#groupRecentMembershipsSummaryCellId", 
            "/WEB-INF/grouperUi2/group/groupSummaryMoreRecentMemberships.jsp"));

        guiResponseJs.addAction(GuiScreenAction.newScript("$('#groupRecentMembershipsSummaryRowId').show('slow');"));

      }
      
      //configuration section
      if (PrivilegeHelper.isWheelOrRoot(loggedInSubject)) {          
        Set<GrouperConfigHibernate> grouperConfigHibernates = GrouperDAOFactory.getFactory().getConfig().findByValue(group.getUuid());
        grouperConfigHibernates.addAll(GrouperDAOFactory.getFactory().getConfig().findByValue(group.getName()));
        if (grouperConfigHibernates.size() > 0) {
          groupSummaryContainer.setConfigurationUsedCount(grouperConfigHibernates.size());
          
          guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#groupConfigurationSummaryCellId", 
              "/WEB-INF/grouperUi2/group/groupSummaryMoreConfiguration.jsp"));

          guiResponseJs.addAction(GuiScreenAction.newScript("$('#groupConfigurationSummaryRowId').show('slow');"));
          
        }
      }
      
      //recent audits section
      if (isAdmin) {
        Timestamp fromDate = new Timestamp(System.currentTimeMillis() - 30 * 24 * 60 * 60 * 1000L); //30 days ago
        Timestamp toDate = new Timestamp(System.currentTimeMillis());
        
        QueryOptions queryOptions = new QueryOptions();
        queryOptions.retrieveCount(true);
        queryOptions.retrieveResults(false);
        
        UserAuditQuery query = new UserAuditQuery();
        query.setFromDate(fromDate);
        query.setToDate(toDate);
        query.setQueryOptions(queryOptions);
        query.addAuditTypeFieldValue("groupId", group.getId());
        
        query.execute();
        
        int auditsInTheLastMonth = queryOptions.getCount().intValue();
        groupSummaryContainer.setAuditsInTheLastMonth(auditsInTheLastMonth);
        
        guiResponseJs.addAction(GuiScreenAction.newInnerHtmlFromJsp("#groupAuditsSummaryCellId", 
            "/WEB-INF/grouperUi2/group/groupSummaryMoreAudits.jsp"));

        guiResponseJs.addAction(GuiScreenAction.newScript("$('#groupAuditsSummaryRowId').show('slow');"));

        
      }


      guiResponseJs.addAction(GuiScreenAction.newScript("guiStripeTable('#groupDetailsTableId');"));
      
      //      if (GrouperRequestContainer.retrieveFromRequestOrCreate().getGroupContainer().isCanRead()) {
      //        filterHelper(request, response, group);
      //      }
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
    
  }

  /**
   *
   * Export the data as CSV. For simplicity, the rows are driven by the date values in addData, so
   *   the data sizes for addData and deleteData should be equal (to avoid index out of bounds)
   *
   * @param group
   * @param addData data struct of date slices, and counts for direct and indirect adds
   * @param deleteData data struct of date slices, and counts for direct and indirect deletes
   */
  public static void exportChartAllFieldsToBrowser(HttpServletResponse response, Group group, ChartTimelineData addData, ChartTimelineData deleteData) {
    response.setContentType("text/html");
    response.setContentType(HttpContentType.TEXT_CSV.getContentType());
    String groupExtensionFileName = GuiGroup.getExportAllFileNameStatic(group);
    response.setHeader ("Content-Disposition", "inline;filename=\"" + groupExtensionFileName + "\"");

    PrintWriter out;
    try {
      out = response.getWriter();
    } catch (Exception e) {
      throw new RuntimeException("Can't get response.getWriter: ", e);
    }

    CSVFormat csvFileFormat = CSVFormat.DEFAULT.withQuoteMode(QuoteMode.ALL);

    CSVPrinter csvPrinter;
    DateFormat dateFormat = new SimpleDateFormat(GrouperUtil.DATE_MINUTES_SECONDS_FORMAT);

    try {
      csvPrinter = new CSVPrinter(out, csvFileFormat);

      csvPrinter.printRecord("Row", "Date", "Add Direct", "Add Indirect", "Delete Direct", "Delete Indirect");

      for (int c = 0; c < addData.date.size(); c++) {
        String dateString = dateFormat.format(addData.date.get(c) * 1000);
        Integer v1 = null;
        Integer v2 = null;
        Integer v3 = null;
        Integer v4 = null;

        try {
          v1 = addData.direct.get(c);
          v2 = addData.indirect.get(c);
          v3 = deleteData.direct.get(c);
          v4 = deleteData.indirect.get(c);
        } catch (IndexOutOfBoundsException e) {
          ;
        }

        csvPrinter.printRecord(c + 1, dateString, v1, v2, v3, v4);
      }

      csvPrinter.close();

    } catch (IOException e) {
      throw new RuntimeException("Can't get CSVPrinter: ", e);
    }
  }
}
