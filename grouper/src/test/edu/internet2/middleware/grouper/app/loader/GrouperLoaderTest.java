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
 * $Id: GrouperLoaderTest.java,v 1.12 2009-11-09 03:12:18 mchyzer Exp $
 */
package edu.internet2.middleware.grouper.app.loader;

import java.sql.Connection;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.Database;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.Table;
import org.quartz.CronTrigger;
import org.quartz.JobDetail;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.Trigger;
import org.quartz.impl.matchers.GroupMatcher;

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupFinder;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GroupTypeFinder;
import edu.internet2.middleware.grouper.GrouperAPI;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Member;
import edu.internet2.middleware.grouper.MemberFinder;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.StemFinder;
import edu.internet2.middleware.grouper.StemSave;
import edu.internet2.middleware.grouper.SubjectFinder;
import edu.internet2.middleware.grouper.app.loader.db.GrouperLoaderDb;
import edu.internet2.middleware.grouper.app.loader.db.Hib3GrouperLoaderLog;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.attr.AttributeDefName;
import edu.internet2.middleware.grouper.attr.AttributeDefNameSet;
import edu.internet2.middleware.grouper.attr.AttributeDefSave;
import edu.internet2.middleware.grouper.attr.assign.AttributeAssign;
import edu.internet2.middleware.grouper.attr.assign.AttributeAssignAction;
import edu.internet2.middleware.grouper.attr.assign.AttributeAssignActionSet;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefFinder;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefNameFinder;
import edu.internet2.middleware.grouper.changeLog.ChangeLogEntry;
import edu.internet2.middleware.grouper.changeLog.ChangeLogLabels;
import edu.internet2.middleware.grouper.changeLog.ChangeLogTypeBuiltin;
import edu.internet2.middleware.grouper.privs.AccessPrivilege;
import edu.internet2.middleware.grouper.cache.EhcacheController;
import edu.internet2.middleware.grouper.cache.GrouperCacheUtils;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.cfg.GrouperHibernateConfig;
import edu.internet2.middleware.grouper.ddl.DdlUtilsChangeDatabase;
import edu.internet2.middleware.grouper.ddl.DdlVersionBean;
import edu.internet2.middleware.grouper.ddl.GrouperDdlUtils;
import edu.internet2.middleware.grouper.ddl.GrouperTestDdl;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.helper.SubjectTestHelper;
import edu.internet2.middleware.grouper.hibernate.GrouperContext;
import edu.internet2.middleware.grouper.hibernate.HibernateSession;
import edu.internet2.middleware.grouper.internal.dao.QueryOptions;
import edu.internet2.middleware.grouper.misc.GrouperCheckConfig;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.grouper.misc.GrouperFailsafe;
import edu.internet2.middleware.grouper.misc.GrouperStartup;
import edu.internet2.middleware.grouper.misc.SaveMode;
import edu.internet2.middleware.grouper.session.GrouperSessionResult;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.collections.MultiKey;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.grouperClient.util.ExpirableCache;
import edu.internet2.middleware.grouperClient.util.GrouperClientConfig;
import edu.internet2.middleware.morphString.Morph;
import edu.internet2.middleware.subject.config.SubjectConfig;
import edu.internet2.middleware.subject.provider.SourceManager;
import junit.textui.TestRunner;


/**
 * 
 */
public class GrouperLoaderTest extends GrouperTest {

  /**
   * @param name
   */
  public GrouperLoaderTest(String name) {
    super(name);
  }

  /**
   * grouper session
   */
  private GrouperSession grouperSession = null;
  
  /**
   * 
   * @param args
   */
  public static void main(String[] args) {

//    GrouperSession grouperSession = GrouperSession.startRootSession();

//    Group loaderGroup = GroupFinder.findByName(grouperSession, "test:testLoader", true);
//
//    for (Member member : loaderGroup.getMembers()) {
//      loaderGroup.deleteMember(member);
//    }

//    Group loaderGroup = GroupFinder.findByName(grouperSession, "test:testLoaderLdapSimple", true);
//
//    for (Member member : loaderGroup.getMembers()) {
//      loaderGroup.deleteMember(member);
//    }

    
    
//    Group loaderGroup = GroupFinder.findByName(grouperSession, "test:testGroupListLoader", false);
//
//    for (String groupName : new String[]{"test:testGroup1", "test:testGroup2"}) {
//      Group group = GroupFinder.findByName(grouperSession, groupName, false);
//      if (group != null
//        group.delete();
//      }
//    }
//    
//    GrouperLoader.runJobOnceForGroup(grouperSession, loaderGroup);


//    TestRunner.run(new GrouperLoaderTest("testConnectionsLoaderAndClient"));
//    new GrouperLoaderTest("whatever").ensureTestgrouperLoaderTables();
//    performanceRunSetupLoaderTables();
//    performanceRun();
    
    TestRunner.run(new GrouperLoaderTest("testLoaderGroupsLikeFailsafeWithoutLoaderMetadata"));
  }

  /**
   * loader job should abort when it is trying to remove more number of members than
   * configured in the loader.failsafe.maxPercentRemove and also when the group size is more than
   *  loader.failsafe.minGroupSize
   * @throws Exception 
   */
  @SuppressWarnings("deprecation")
  public void testLoaderShouldAbortListWithoutChangingMembershipsMaxGroupPercentRemove() throws Exception {
    
    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    Group[] groups = new Group[10];
    for (int i=0;i<10;i++) {
      
      groups[i] = new GroupSave(this.grouperSession).assignName("loader:group" + i).assignCreateParentStemsIfNotExist(true).save();
      
      for (int j=0;j<=i;j++) {
        TestgrouperLoader subj = new TestgrouperLoader("test.subject." + j, "loader:group" + i, null);
        testDataList.add(subj);
      }
    }
    //group0 has 1 member, group9 has 10 members
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
  
    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_TYPE, "SQL_GROUP_LIST");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_DB_NAME, "grouper");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as SUBJECT_ID, col2 as group_name from testgrouper_loader "); //where col1 in ('test.subject.0', 'test.subject.1')
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, "CRON");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUARTZ_CRON, "0 0 4 * * ?");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_FAILSAFE_USE, "T");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_GROUP_PERCENT_REMOVE, "20");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_OVERALL_PERCENT_GROUPS_REMOVE, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_OVERALL_PERCENT_MEMBERSHIPS_REMOVE, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_GROUP_SIZE, "6");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_MANAGED_GROUPS, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_OVERALL_NUMBER_OF_MEMBERS, "-1");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    //group0 has 1 member, group9 has 10 members
    assertEquals(1, GrouperUtil.length(groups[0].getMembers()));
    assertEquals(4, GrouperUtil.length(groups[3].getMembers()));
    assertEquals(10, GrouperUtil.length(groups[9].getMembers()));
    assertTrue(groups[0].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(groups[9].hasMember(SubjectTestHelper.SUBJ5));

    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as SUBJECT_ID, col2 as group_name from testgrouper_loader where col2 not in ('loader:group3', 'loader:group9') or col1 = 'test.subject.0'");

    GrouperUtil.sleep(1000);

    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
      fail();
    }
    catch(RuntimeException e) {
    }
    // group3 has been cleared except test.subject.0
    for (int i=0;i<10;i++) {
      groups[i] = GroupFinder.findByName("loader:group" + i, false);
    }
    assertEquals(1, GrouperUtil.length(groups[0].getMembers()));
    assertEquals(1, GrouperUtil.length(groups[3].getMembers()));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ0));
    assertEquals(10, GrouperUtil.length(groups[9].getMembers()));
    assertTrue(groups[0].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[9].hasMember(SubjectTestHelper.SUBJ5));

    String jobName = "SQL_GROUP_LIST__" + loaderGroup.getName() + "__" + loaderGroup.getId();
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("ERROR_FAILSAFE", hib3GrouperLoaderLog.getStatus());

    assertTrue(GrouperFailsafe.isFailsafeIssue(jobName));

    String subJobName = "subjobFor_loader:group9";
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(subJobName);
    assertEquals("ERROR_FAILSAFE", hib3GrouperLoaderLog.getStatus());

    assertTrue(GrouperFailsafe.isFailsafeIssue(subJobName));

    GrouperUtil.sleep(1000);
    
    assertFalse(GrouperFailsafe.isApproved(jobName));
    GrouperFailsafe.assignApproveNextRun(jobName);
    assertTrue(GrouperFailsafe.isApproved(jobName));
    
    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    }
    catch(RuntimeException e) {
      e.printStackTrace();
      fail();
    }
    
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    
    // group3, 4, 5, 9 has been cleared
    for (int i=0;i<10;i++) {
      groups[i] = GroupFinder.findByName("loader:group" + i, false);
    }
    assertEquals(1, GrouperUtil.length(groups[0].getMembers()));
    assertEquals(1, GrouperUtil.length(groups[3].getMembers()));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ0));
    assertNotNull(groups[4]);
    assertTrue(groups[0].hasMember(SubjectTestHelper.SUBJ0));
    assertEquals(1, GrouperUtil.length(groups[9].getMembers()));
    assertTrue(groups[9].hasMember(SubjectTestHelper.SUBJ0));
  
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());
    
    subJobName = "subjobFor_loader:group9";
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(subJobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());

    assertFalse(GrouperFailsafe.isApproved(jobName));
  
  }
  
  /**
   * loader job should abort when it is trying to remove more number of members than
   * configured in the loader.failsafe.maxPercentRemove and also when the group size is more than
   *  loader.failsafe.minGroupSize
   * @throws Exception 
   */
  @SuppressWarnings("deprecation")
  public void testLoaderShouldAbortListWithoutChangingMembershipsMinOverallMemberships() throws Exception {
    
    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    Group[] groups = new Group[10];
    for (int i=0;i<10;i++) {
      
      groups[i] = new GroupSave(this.grouperSession).assignName("loader:group" + i).assignCreateParentStemsIfNotExist(true).save();
      
      for (int j=0;j<=i;j++) {
        TestgrouperLoader subj = new TestgrouperLoader("test.subject." + j, "loader:group" + i, null);
        testDataList.add(subj);
      }
    }
    //group0 has 1 member, group9 has 10 members
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
  
    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_TYPE, "SQL_GROUP_LIST");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_DB_NAME, "grouper");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as SUBJECT_ID, col2 as group_name from testgrouper_loader "); //where col1 in ('test.subject.0', 'test.subject.1')
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, "CRON");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUARTZ_CRON, "0 0 4 * * ?");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_FAILSAFE_USE, "T");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_GROUP_PERCENT_REMOVE, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_OVERALL_PERCENT_GROUPS_REMOVE, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_OVERALL_PERCENT_MEMBERSHIPS_REMOVE, "10");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_GROUP_SIZE, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_MANAGED_GROUPS, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_OVERALL_NUMBER_OF_MEMBERS, "-1");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    //group0 has 1 member, group9 has 10 members
    assertEquals(1, GrouperUtil.length(groups[0].getMembers()));
    assertEquals(4, GrouperUtil.length(groups[3].getMembers()));
    assertEquals(10, GrouperUtil.length(groups[9].getMembers()));
    assertTrue(groups[0].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(groups[9].hasMember(SubjectTestHelper.SUBJ5));

    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as SUBJECT_ID, col2 as group_name from testgrouper_loader where col2 not in ('loader:group3', 'loader:group4', 'loader:group5', 'loader:group9')");

    GrouperUtil.sleep(1000);

    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
      fail();
    }
    catch(RuntimeException e) {
    }
    // nothing has been cleared
    for (int i=0;i<10;i++) {
      groups[i] = GroupFinder.findByName("loader:group" + i, false);
    }
    assertEquals(1, GrouperUtil.length(groups[0].getMembers()));
    assertEquals(4, GrouperUtil.length(groups[3].getMembers()));
    assertEquals(10, GrouperUtil.length(groups[9].getMembers()));
    assertTrue(groups[0].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(groups[9].hasMember(SubjectTestHelper.SUBJ5));
  
    String jobName = "SQL_GROUP_LIST__" + loaderGroup.getName() + "__" + loaderGroup.getId();
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("ERROR_FAILSAFE", hib3GrouperLoaderLog.getStatus());
    
    GrouperUtil.sleep(1000);
    
    assertFalse(GrouperFailsafe.isApproved(jobName));
    GrouperFailsafe.assignApproveNextRun(jobName);
    assertTrue(GrouperFailsafe.isApproved(jobName));
    
    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    }
    catch(RuntimeException e) {
      fail();
    }
    
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    
    // group3, 4, 5, 9 has been cleared
    for (int i=0;i<10;i++) {
      groups[i] = GroupFinder.findByName("loader:group" + i, false);
    }
    assertEquals(1, GrouperUtil.length(groups[0].getMembers()));
    assertNull(groups[3]);
    assertNull(groups[4]);
    assertNull(groups[5]);
    assertTrue(groups[0].hasMember(SubjectTestHelper.SUBJ0));
    assertNull(groups[9]);
  
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());
    
    String subJobName = "subjobFor_loader:group0";
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(subJobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());

    assertFalse(GrouperFailsafe.isApproved(jobName));
  
  }
  
  /**
   * loader job should abort when it is trying to remove more number of members than
   * configured in the loader.failsafe.maxPercentRemove and also when the group size is more than
   *  loader.failsafe.minGroupSize
   * @throws Exception 
   */
  @SuppressWarnings("deprecation")
  public void testLoaderShouldAbortListWithoutChangingMembershipsOverallMinManagedGroups() throws Exception {
    
    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    Group[] groups = new Group[10];
    for (int i=0;i<10;i++) {
      
      groups[i] = new GroupSave(this.grouperSession).assignName("loader:group" + i).assignCreateParentStemsIfNotExist(true).save();
      
      for (int j=0;j<=i;j++) {
        TestgrouperLoader subj = new TestgrouperLoader("test.subject." + j, "loader:group" + i, null);
        testDataList.add(subj);
      }
    }
    //group0 has 1 member, group9 has 10 members
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
  
    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_TYPE, "SQL_GROUP_LIST");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_DB_NAME, "grouper");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as SUBJECT_ID, col2 as group_name from testgrouper_loader "); //where col1 in ('test.subject.0', 'test.subject.1')
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, "CRON");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUARTZ_CRON, "0 0 4 * * ?");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_FAILSAFE_USE, "T");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_GROUP_PERCENT_REMOVE, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_OVERALL_PERCENT_GROUPS_REMOVE, "10");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_OVERALL_PERCENT_MEMBERSHIPS_REMOVE, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_GROUP_SIZE, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_MANAGED_GROUPS, "8");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_OVERALL_NUMBER_OF_MEMBERS, "-1");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    //group0 has 1 member, group9 has 10 members
    assertEquals(1, GrouperUtil.length(groups[0].getMembers()));
    assertEquals(4, GrouperUtil.length(groups[3].getMembers()));
    assertEquals(10, GrouperUtil.length(groups[9].getMembers()));
    assertTrue(groups[0].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(groups[9].hasMember(SubjectTestHelper.SUBJ5));

    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as SUBJECT_ID, col2 as group_name from testgrouper_loader where col2 not in ('loader:group3', 'loader:group4', 'loader:group5', 'loader:group9')");

    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
      fail();
    }
    catch(RuntimeException e) {
    }
    // nothing has been cleared
    for (int i=0;i<10;i++) {
      groups[i] = GroupFinder.findByName("loader:group" + i, false);
    }
    assertEquals(1, GrouperUtil.length(groups[0].getMembers()));
    assertEquals(4, GrouperUtil.length(groups[3].getMembers()));
    assertEquals(10, GrouperUtil.length(groups[9].getMembers()));
    assertTrue(groups[0].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(groups[9].hasMember(SubjectTestHelper.SUBJ5));
  
    String jobName = "SQL_GROUP_LIST__" + loaderGroup.getName() + "__" + loaderGroup.getId();
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("ERROR_FAILSAFE", hib3GrouperLoaderLog.getStatus());
    
    GrouperUtil.sleep(1000);
    
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_MANAGED_GROUPS, "12");
    assertFalse(GrouperFailsafe.isApproved(jobName));
    
    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    }
    catch(RuntimeException e) {
      fail();
    }
    
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    
    // group3, 4, 5, 9 has been cleared
    for (int i=0;i<10;i++) {
      groups[i] = GroupFinder.findByName("loader:group" + i, false);
    }
    assertEquals(1, GrouperUtil.length(groups[0].getMembers()));
    assertNull(groups[3]);
    assertNull(groups[4]);
    assertNull(groups[5]);
    assertTrue(groups[0].hasMember(SubjectTestHelper.SUBJ0));
    assertNull(groups[9]);
  
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());
    
    String subJobName = "subjobFor_loader:group0";
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(subJobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());

    assertFalse(GrouperFailsafe.isApproved(jobName));
  
  }
  
  /**
   * loader job should abort when it is trying to remove more number of members than
   * configured in the loader.failsafe.maxPercentRemove and also when the group size is more than
   *  loader.failsafe.minGroupSize
   * @throws Exception 
   */
  @SuppressWarnings("deprecation")
  public void testLoaderShouldAbortListWithoutChangingMembershipsOverallMinMemberships() throws Exception {
    
    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    Group[] groups = new Group[10];
    for (int i=0;i<10;i++) {
      
      groups[i] = new GroupSave(this.grouperSession).assignName("loader:group" + i).assignCreateParentStemsIfNotExist(true).save();
      
      for (int j=0;j<=i;j++) {
        TestgrouperLoader subj = new TestgrouperLoader("test.subject." + j, "loader:group" + i, null);
        testDataList.add(subj);
      }
    }
    //group0 has 1 member, group9 has 10 members
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
  
    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_TYPE, "SQL_GROUP_LIST");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_DB_NAME, "grouper");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as SUBJECT_ID, col2 as group_name from testgrouper_loader "); //where col1 in ('test.subject.0', 'test.subject.1')
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, "CRON");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUARTZ_CRON, "0 0 4 * * ?");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_FAILSAFE_USE, "T");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_GROUP_PERCENT_REMOVE, "20");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_OVERALL_PERCENT_GROUPS_REMOVE, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_OVERALL_PERCENT_MEMBERSHIPS_REMOVE, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_GROUP_SIZE, "6");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_MANAGED_GROUPS, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_OVERALL_NUMBER_OF_MEMBERS, "45");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    //group0 has 1 member, group9 has 10 members
    assertEquals(1, GrouperUtil.length(groups[0].getMembers()));
    assertEquals(4, GrouperUtil.length(groups[3].getMembers()));
    assertEquals(10, GrouperUtil.length(groups[9].getMembers()));
    assertTrue(groups[0].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(groups[9].hasMember(SubjectTestHelper.SUBJ5));

    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as SUBJECT_ID, col2 as group_name from testgrouper_loader where col2 not in ('loader:group3', 'loader:group9')");

    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
      fail();
    }
    catch(RuntimeException e) {
    }
    // nothing has been cleared
    for (int i=0;i<10;i++) {
      groups[i] = GroupFinder.findByName("loader:group" + i, false);
    }
    assertEquals(1, GrouperUtil.length(groups[0].getMembers()));
    assertEquals(4, GrouperUtil.length(groups[3].getMembers()));
    assertEquals(10, GrouperUtil.length(groups[9].getMembers()));
    assertTrue(groups[0].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(groups[9].hasMember(SubjectTestHelper.SUBJ5));
  
    String jobName = "SQL_GROUP_LIST__" + loaderGroup.getName() + "__" + loaderGroup.getId();
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("ERROR_FAILSAFE", hib3GrouperLoaderLog.getStatus());
    
    GrouperUtil.sleep(1000);
    
    assertFalse(GrouperFailsafe.isApproved(jobName));
    GrouperFailsafe.assignApproveNextRun(jobName);
    assertTrue(GrouperFailsafe.isApproved(jobName));
    
    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    }
    catch(RuntimeException e) {
      fail();
    }
    
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    
    // group3 has been cleared, group9 has not
    for (int i=0;i<10;i++) {
      groups[i] = GroupFinder.findByName("loader:group" + i, false);
    }
    assertEquals(1, GrouperUtil.length(groups[0].getMembers()));
    assertNull(groups[3]);
    assertTrue(groups[0].hasMember(SubjectTestHelper.SUBJ0));
    assertNull(groups[9]);
  
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());
    
    String subJobName = "subjobFor_loader:group9";
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(subJobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());

    assertFalse(GrouperFailsafe.isApproved(jobName));
  
  }
  
  /**
   * loader job should abort when it is trying to remove more number of members than
   * configured in the loader.failsafe.maxPercentRemove and also when the group size is more than
   *  loader.failsafe.minGroupSize
   * @throws Exception 
   */
  @SuppressWarnings("deprecation")
  public void testLoaderShouldAbortListWithoutChangingMembershipsOverallMinMemberships2() throws Exception {
    
    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    Group[] groups = new Group[10];
    for (int i=0;i<10;i++) {
      
      groups[i] = new GroupSave(this.grouperSession).assignName("loader:group" + i).assignCreateParentStemsIfNotExist(true).save();
      
      for (int j=0;j<=i;j++) {
        TestgrouperLoader subj = new TestgrouperLoader("test.subject." + j, "loader:group" + i, null);
        testDataList.add(subj);
      }
    }
    //group0 has 1 member, group9 has 10 members
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
  
    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_TYPE, "SQL_GROUP_LIST");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_DB_NAME, "grouper");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as SUBJECT_ID, col2 as group_name from testgrouper_loader "); //where col1 in ('test.subject.0', 'test.subject.1')
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, "CRON");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUARTZ_CRON, "0 0 4 * * ?");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_FAILSAFE_USE, "T");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_GROUP_PERCENT_REMOVE, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_OVERALL_PERCENT_GROUPS_REMOVE, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_OVERALL_PERCENT_MEMBERSHIPS_REMOVE, "5");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_GROUP_SIZE, "6");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_MANAGED_GROUPS, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_OVERALL_NUMBER_OF_MEMBERS, "-1");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    //group0 has 1 member, group9 has 10 members
    assertEquals(1, GrouperUtil.length(groups[0].getMembers()));
    assertEquals(4, GrouperUtil.length(groups[3].getMembers()));
    assertEquals(10, GrouperUtil.length(groups[9].getMembers()));
    assertTrue(groups[0].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(groups[9].hasMember(SubjectTestHelper.SUBJ5));

    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as SUBJECT_ID, col2 as group_name from testgrouper_loader where col1 in ('test.subject.0')");

    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
      fail();
    }
    catch(RuntimeException e) {
    }
    // nothing has been cleared
    for (int i=0;i<10;i++) {
      groups[i] = GroupFinder.findByName("loader:group" + i, false);
    }
    assertEquals(1, GrouperUtil.length(groups[0].getMembers()));
    assertEquals(4, GrouperUtil.length(groups[3].getMembers()));
    assertEquals(10, GrouperUtil.length(groups[9].getMembers()));
    assertTrue(groups[0].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(groups[9].hasMember(SubjectTestHelper.SUBJ5));
  
    String jobName = "SQL_GROUP_LIST__" + loaderGroup.getName() + "__" + loaderGroup.getId();
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("ERROR_FAILSAFE", hib3GrouperLoaderLog.getStatus());
    
    GrouperUtil.sleep(1000);
    
    assertFalse(GrouperFailsafe.isApproved(jobName));
    GrouperFailsafe.assignApproveNextRun(jobName);
    assertTrue(GrouperFailsafe.isApproved(jobName));
    
    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    }
    catch(RuntimeException e) {
      fail();
    }
    
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    
    // no groups cleared
    for (int i=0;i<10;i++) {
      groups[i] = GroupFinder.findByName("loader:group" + i, false);
    }
    assertEquals(1, GrouperUtil.length(groups[0].getMembers()));
    assertNotNull(groups[3]);
    assertEquals(1, GrouperUtil.length(groups[3].getMembers()));
    assertTrue(groups[0].hasMember(SubjectTestHelper.SUBJ0));
    assertNotNull(groups[9]);
    assertEquals(1, GrouperUtil.length(groups[9].getMembers()));
  
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());
    
    String subJobName = "subjobFor_loader:group9";
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(subJobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());

    assertFalse(GrouperFailsafe.isApproved(jobName));
  
  }
  
  /**
   * loader job should abort when it is trying to remove more number of members than
   * configured in the loader.failsafe.maxPercentRemove and also when the group size is more than
   *  loader.failsafe.minGroupSize
   * @throws Exception 
   */
  @SuppressWarnings("deprecation")
  public void testLoaderShouldAbortListWithoutChangingMembershipsGroupMaxPercentRemove() throws Exception {
    
    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    Group[] groups = new Group[10];
    for (int i=0;i<10;i++) {
      
      groups[i] = new GroupSave(this.grouperSession).assignName("loader:group" + i).assignCreateParentStemsIfNotExist(true).save();
      
      for (int j=0;j<=i;j++) {
        TestgrouperLoader subj = new TestgrouperLoader("test.subject." + j, "loader:group" + i, null);
        testDataList.add(subj);
      }
    }
    //group0 has 1 member, group9 has 10 members
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
  
    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_TYPE, "SQL_GROUP_LIST");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_DB_NAME, "grouper");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as SUBJECT_ID, col2 as group_name from testgrouper_loader "); //where col1 in ('test.subject.0', 'test.subject.1')
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, "CRON");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUARTZ_CRON, "0 0 4 * * ?");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_FAILSAFE_USE, "T");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_GROUP_PERCENT_REMOVE, "20");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_OVERALL_PERCENT_GROUPS_REMOVE, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_OVERALL_PERCENT_MEMBERSHIPS_REMOVE, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_GROUP_SIZE, "6");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_MANAGED_GROUPS, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_OVERALL_NUMBER_OF_MEMBERS, "-1");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    //group0 has 1 member, group9 has 10 members
    assertEquals(1, GrouperUtil.length(groups[0].getMembers()));
    assertEquals(4, GrouperUtil.length(groups[3].getMembers()));
    assertEquals(10, GrouperUtil.length(groups[9].getMembers()));
    assertTrue(groups[0].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[3].hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(groups[9].hasMember(SubjectTestHelper.SUBJ5));

    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as SUBJECT_ID, col2 as group_name from testgrouper_loader where col2 not in ('loader:group3', 'loader:group9')");

    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
      fail();
    }
    catch(RuntimeException e) {
    }
    // group3 has been cleared, group9 has not
    for (int i=0;i<10;i++) {
      groups[i] = GroupFinder.findByName("loader:group" + i, false);
    }
    assertEquals(1, GrouperUtil.length(groups[0].getMembers()));
    assertNull(groups[3]);
    assertEquals(10, GrouperUtil.length(groups[9].getMembers()));
    assertTrue(groups[0].hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groups[9].hasMember(SubjectTestHelper.SUBJ5));
  
    String jobName = "SQL_GROUP_LIST__" + loaderGroup.getName() + "__" + loaderGroup.getId();
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("ERROR_FAILSAFE", hib3GrouperLoaderLog.getStatus());
    
    String subJobName = "subjobFor_loader:group9";
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(subJobName);
    assertEquals("ERROR_FAILSAFE", hib3GrouperLoaderLog.getStatus());

    subJobName = "subjobFor_loader:group3";
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(subJobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());

    GrouperUtil.sleep(1000);
    
    assertFalse(GrouperFailsafe.isApproved(jobName));
    GrouperFailsafe.assignApproveNextRun(jobName);
    assertTrue(GrouperFailsafe.isApproved(jobName));
    
    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    }
    catch(RuntimeException e) {
      fail();
    }
    
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    
    // group3 has been cleared, group9 has not
    for (int i=0;i<10;i++) {
      groups[i] = GroupFinder.findByName("loader:group" + i, false);
    }
    assertEquals(1, GrouperUtil.length(groups[0].getMembers()));
    assertNull(groups[3]);
    assertTrue(groups[0].hasMember(SubjectTestHelper.SUBJ0));
    assertNull(groups[9]);
  
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());
    
    subJobName = "subjobFor_loader:group9";
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(subJobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());

    assertFalse(GrouperFailsafe.isApproved(jobName));
  
  }
  

  public void testLoaderExit() {
    GrouperLoader.scheduleJobs();
  }
  
  /**
   * test the loader
   * @throws Exception 
   */
  public void testLoaderSqlGroupList() throws Exception {
    
    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    
    TestgrouperLoader group1subj0 = new TestgrouperLoader("loader2:a:group1", SubjectTestHelper.SUBJ0_ID, null);
    testDataList.add(group1subj0);
    TestgrouperLoader group1subj1 = new TestgrouperLoader("loader2:a:group1", SubjectTestHelper.SUBJ1_ID, null);
    testDataList.add(group1subj1);
    TestgrouperLoader group2subj1 = new TestgrouperLoader("loader2:b:group2", SubjectTestHelper.SUBJ1_ID, null);
    testDataList.add(group2subj1);
    TestgrouperLoader group2subj2 = new TestgrouperLoader("loader2:b:group2", SubjectTestHelper.SUBJ2_ID, null);
    testDataList.add(group2subj2);
    TestgrouperLoader group3subj2 = new TestgrouperLoader("loader2:c:group3", SubjectTestHelper.SUBJ2_ID, null);
    testDataList.add(group3subj2);
    TestgrouperLoader group3subj3 = new TestgrouperLoader("loader2:c:group3", SubjectTestHelper.SUBJ3_ID, null);
    testDataList.add(group3subj3);
    TestgrouperLoader group4subj3 = new TestgrouperLoader("loader2:d:group4", SubjectTestHelper.SUBJ3_ID, null);
    testDataList.add(group4subj3);
    TestgrouperLoader group4subj4 = new TestgrouperLoader("loader2:d:group4", SubjectTestHelper.SUBJ4_ID, null);
    testDataList.add(group4subj4);
    TestgrouperLoader group6subj5 = new TestgrouperLoader("loader2:f:group6", SubjectTestHelper.SUBJ5_ID, null);
    testDataList.add(group6subj5);
    TestgrouperLoader group6subj6 = new TestgrouperLoader("loader2:f:group6", SubjectTestHelper.SUBJ6_ID, null);
    testDataList.add(group6subj6);

    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_DB_NAME, 
        "grouper");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_TYPE, 
        "SQL_GROUP_LIST");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, 
        "START_TO_START_INTERVAL");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_INTERVAL_SECONDS, 
        "86400");
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
 
    Group overallGroup1 = GroupFinder.findByName(this.grouperSession, "loader2:a:group1", true);
    assertTrue(overallGroup1.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(overallGroup1.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ6));
    
    Group overallGroup2 = GroupFinder.findByName(this.grouperSession, "loader2:b:group2", true);
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(overallGroup2.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(overallGroup2.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ6));
    
    Group overallGroup3 = GroupFinder.findByName(this.grouperSession, "loader2:c:group3", true);
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ6));
  }
  /**
   * 
   */
  public void testConnectionsLoaderAndClient() {
    
    if (!GrouperConfig.retrieveConfig().propertyValueBoolean("test.db.connect.multiple.dbs", false)) {
      return;
    }
    
    String grouperUrl = GrouperHibernateConfig.retrieveConfig().propertyValueString("hibernate.connection.url");
    String grouperUser = GrouperHibernateConfig.retrieveConfig().propertyValueString("hibernate.connection.username");
    String grouperPass = GrouperHibernateConfig.retrieveConfig().propertyValueString("hibernate.connection.password");
    grouperPass = Morph.decryptIfFile(grouperPass);
    
    String postgresUrl = "jdbc:postgresql://localhost:5432/postgres?currentSchema=grouper";
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("db.loaderConnection.url", postgresUrl);
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("db.loaderConnection.user", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("db.loaderConnection.pass", "grouper1");

    GrouperClientConfig.retrieveConfig().propertiesOverrideMap().put("grouperClient.jdbc.clientConnection.url", postgresUrl);
    GrouperClientConfig.retrieveConfig().propertiesOverrideMap().put("grouperClient.jdbc.clientConnection.user", "grouper2");
    GrouperClientConfig.retrieveConfig().propertiesOverrideMap().put("grouperClient.jdbc.clientConnection.pass", "grouper21");
  
    GrouperLoaderDb grouperLoaderDb = new GrouperLoaderDb("grouper");
    Connection connection = grouperLoaderDb.connection();
    GrouperUtil.closeQuietly(connection);
    
    assertEquals(grouperUrl, grouperLoaderDb.getUrl());
    assertEquals(grouperUser, grouperLoaderDb.getUser());
    assertEquals(grouperPass, grouperLoaderDb.getPass());

    new GcDbAccess().sql("select count(1) from grouper_groups").select(int.class);
    new GcDbAccess().connectionName("grouper").sql("select count(1) from grouper_groups").select(int.class);

    grouperLoaderDb = new GrouperLoaderDb("loaderConnection");
    connection = grouperLoaderDb.connection();
    GrouperUtil.closeQuietly(connection);
    
    assertEquals(postgresUrl, grouperLoaderDb.getUrl());
    assertEquals("grouper", grouperLoaderDb.getUser());
    assertEquals("grouper1", grouperLoaderDb.getPass());

    new GcDbAccess().connectionName("loaderConnection").sql("select count(1) from test1").select(int.class);
    
    grouperLoaderDb = new GrouperLoaderDb("clientConnection");
    connection = grouperLoaderDb.connection();
    GrouperUtil.closeQuietly(connection);
    
    assertEquals(postgresUrl, grouperLoaderDb.getUrl());
    assertEquals("grouper2", grouperLoaderDb.getUser());
    assertEquals("grouper21", grouperLoaderDb.getPass());

    new GcDbAccess().connectionName("loaderConnection").sql("select count(1) from test1").select(int.class);
        
  }
  
  /**
   * 
   */
  public static void performanceRunSetupLoaderTables() {
    
    GrouperSessionResult grouperSessionResult = GrouperSession.startRootSessionIfNotStarted();
    GrouperSession grouperSession = grouperSessionResult.getGrouperSession();
    try {
    
      HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader").executeUpdate();
      HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoaderGroups").executeUpdate();
    
      
      for (int i=0;i<200;i++) {
        List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
  
        for (int j=0;j<10;j++) {
          TestgrouperLoader group1subj0 = new TestgrouperLoader("loader:group_" + i + "_systemOfRecord", "test.subject." + j, null);
          testDataList.add(group1subj0);
        }
    
        HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
        
      }
  
      //lets add a group which will load these
      Group loaderGroup = new GroupSave(grouperSession).assignName("loader:owner").assignCreateParentStemsIfNotExist(true).save();
      loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true), false);
      loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
          "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    } finally {
      grouperSessionResult.stopQuietlyIfCreated();
    }
  }
  
  /**
   * 
   */
  public static void performanceRun() {
      
    GrouperSession grouperSession = GrouperSession.startRootSession();

    try {
      Group loaderGroup = GroupFinder.findByName(grouperSession, "loader:owner", true);

      loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
          "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");

      //prime the pump
      performanceRunClearOutSomeMembers(grouperSession);
  
      GrouperLoader.runJobOnceForGroup(grouperSession, loaderGroup);

      performanceRunClearOutAllMembers(grouperSession);

      GrouperSession.stopQuietly(grouperSession);
      SubjectFinder.flushCache();
      EhcacheController.ehcacheController().flushCache();
      grouperSession =  GrouperSession.startRootSession();
      
      long now = System.nanoTime();
      long queryCount = GrouperContext.totalQueryCount;
      
      GrouperLoader.runJobOnceForGroup(grouperSession, loaderGroup);
      
      long tookMillis = (System.nanoTime() - now) / 1000000;
      
      System.out.println("All took: " + tookMillis + "ms, " + (GrouperContext.totalQueryCount - queryCount) + " queries");
      
      performanceRunClearOutSomeMembers(grouperSession);

      GrouperSession.stopQuietly(grouperSession);
      SubjectFinder.flushCache();
      EhcacheController.ehcacheController().flushCache();
      grouperSession =  GrouperSession.startRootSession();

      now = System.nanoTime();
      queryCount = GrouperContext.totalQueryCount;
      
      GrouperLoader.runJobOnceForGroup(grouperSession, loaderGroup);
      
      tookMillis = (System.nanoTime() - now) / 1000000;
      
      System.out.println("Some took: " + tookMillis + "ms, " + (GrouperContext.totalQueryCount - queryCount) + " queries");

      loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
          "select col1 as GROUP_NAME, col2 as SUBJECT_ID, 'jdbc' as SUBJECT_SOURCE_ID from testgrouper_loader");

      System.out.println("\nAdded subject_source_id to query...\n");
      
      performanceRunClearOutAllMembers(grouperSession);

      GrouperSession.stopQuietly(grouperSession);
      SubjectFinder.flushCache();
      EhcacheController.ehcacheController().flushCache();
      grouperSession =  GrouperSession.startRootSession();
      
      now = System.nanoTime();
      queryCount = GrouperContext.totalQueryCount;
      
      GrouperLoader.runJobOnceForGroup(grouperSession, loaderGroup);
      
      tookMillis = (System.nanoTime() - now) / 1000000;
      
      System.out.println("All took: " + tookMillis + "ms, " + (GrouperContext.totalQueryCount - queryCount) + " queries");
      
      performanceRunClearOutSomeMembers(grouperSession);

      GrouperSession.stopQuietly(grouperSession);
      SubjectFinder.flushCache();
      EhcacheController.ehcacheController().flushCache();
      grouperSession =  GrouperSession.startRootSession();
      
      now = System.nanoTime();
      queryCount = GrouperContext.totalQueryCount;
      
      GrouperLoader.runJobOnceForGroup(grouperSession, loaderGroup);
      
      tookMillis = (System.nanoTime() - now) / 1000000;
      
      System.out.println("Some took: " + tookMillis + "ms, " + (GrouperContext.totalQueryCount - queryCount) + " queries");


    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * @param grouperSession
   */
  public static void performanceRunClearOutAllMembers(GrouperSession grouperSession) {
    //clear out the groups
    for (int i=0;i<10;i++) {
      String groupName = "loader:group_" + i + "_systemOfRecord";
      Group group = GroupFinder.findByName(grouperSession, groupName, false);
      if (group != null) {
        for (Member member : group.getImmediateMembers()) {
          group.deleteMember(member);
        }
      }
          
    }
  }
  
  /**
   * @param grouperSession
   */
  public static void performanceRunClearOutSomeMembers(GrouperSession grouperSession) {
    //clear out the groups
    for (int i=0;i<10;i++) {
      String groupName = "loader:group_" + i + "_systemOfRecord";
      Group group = GroupFinder.findByName(grouperSession, groupName, false);
      if (group != null) {
        group.deleteMember(SubjectTestHelper.SUBJ0, false);
        group.addMember(SubjectTestHelper.SUBJR, false);
      }
          
    }
  }
  
  /**
   * test the loader
   * @throws Exception 
   */
  public void testLoaderTypesGroupMeta() throws Exception {
    
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    
    TestgrouperLoader group1subj0 = new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ0_ID, null);
    testDataList.add(group1subj0);
    TestgrouperLoader group1subj1 = new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ1_ID, null);
    testDataList.add(group1subj1);
    TestgrouperLoader group2subj1 = new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ1_ID, null);
    testDataList.add(group2subj1);
    TestgrouperLoader group2subj2 = new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ2_ID, null);
    testDataList.add(group2subj2);
    TestgrouperLoader group3subj2 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ2_ID, null);
    testDataList.add(group3subj2);
    TestgrouperLoader group3subj3 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ3_ID, null);
    testDataList.add(group3subj3);
    TestgrouperLoader group4subj3 = new TestgrouperLoader("loader:group4_systemOfRecord", SubjectTestHelper.SUBJ3_ID, null);
    testDataList.add(group4subj3);
    TestgrouperLoader group4subj4 = new TestgrouperLoader("loader:group4_systemOfRecord", SubjectTestHelper.SUBJ4_ID, null);
    testDataList.add(group4subj4);
    TestgrouperLoader group6subj5 = new TestgrouperLoader("loader:group6_systemOfRecord", SubjectTestHelper.SUBJ5_ID, null);
    testDataList.add(group6subj5);
    TestgrouperLoader group6subj6 = new TestgrouperLoader("loader:group6_systemOfRecord", SubjectTestHelper.SUBJ6_ID, null);
    testDataList.add(group6subj6);
    
    // this one is not in the groupQuery so the group won't be added...
    TestgrouperLoader group5subj6 = new TestgrouperLoader("loader:group5_systemOfRecord", SubjectTestHelper.SUBJ6_ID, null);
    testDataList.add(group5subj6);

    TestgrouperLoaderGroups group1meta = new TestgrouperLoaderGroups("loader:group1_systemOfRecord", 
        "The loader:group 1 system of record", "This is the first group");
    testDataList.add(group1meta);
    TestgrouperLoaderGroups group2meta = new TestgrouperLoaderGroups("loader:group2_systemOfRecord", 
        "The loader:group 2 system of record", null);
    testDataList.add(group2meta);
    TestgrouperLoaderGroups group3meta = new TestgrouperLoaderGroups("loader:group3_systemOfRecord", 
        "The loader:group3_systemOfRecord", "This is the third group");
    testDataList.add(group3meta);
    TestgrouperLoaderGroups group4meta = new TestgrouperLoaderGroups("loader:group4_systemOfRecord", 
        "The loader:group4_systemOfRecord", "This is the forth group");
    testDataList.add(group4meta);
    TestgrouperLoaderGroups group6meta = new TestgrouperLoaderGroups("loader:group6_systemOfRecord", 
        "The loader:group6_systemOfRecord", "This is the sixth group");
    testDataList.add(group6meta);
    TestgrouperLoaderGroups group7meta = new TestgrouperLoaderGroups("loader:group7_systemOfRecord", 
        "The loader:group7_systemOfRecord", "This is the seventh group");
    testDataList.add(group7meta);
    
    
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader2:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_TYPES,
        "addIncludeExclude");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
      "select group_name, group_display_name, group_description from testgrouper_loader_groups");
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    Group overallGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1", true);
    assertEquals("The loader:group 1", overallGroup1.getDisplayName());
    Group systemOfRecordGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1_systemOfRecord", true);
    assertEquals("This is the first group", systemOfRecordGroup1.getDescription());
    assertEquals("The loader:group 1 system of record", systemOfRecordGroup1.getDisplayName());
    assertTrue(GrouperUtil.toStringForLog(overallGroup1.getMembers()), overallGroup1.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(GrouperUtil.toStringForLog(overallGroup1.getMembers()), overallGroup1.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ6));
    
    Group overallGroup2 = GroupFinder.findByName(this.grouperSession, "loader:group2", true);

    assertEquals("The loader:group 2", overallGroup2.getDisplayName());
    Group systemOfRecordGroup2 = GroupFinder.findByName(this.grouperSession, "loader:group2_systemOfRecord", true);
    assertTrue(systemOfRecordGroup2.getDescription().length() > 0);
    assertEquals("The loader:group 2 system of record", systemOfRecordGroup2.getDisplayName());

    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(overallGroup2.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(overallGroup2.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ6));
    
    //THIS FAILED SOMETIMES, RUN IT SEPARATELY IT WILL PASS
    Group overallGroup3 = GroupFinder.findByName(this.grouperSession, "loader:group3", true);
    assertEquals("The loader:group3", overallGroup3.getDisplayName());
    Group systemOfRecordGroup3 = GroupFinder.findByName(this.grouperSession, "loader:group3_systemOfRecord", true);
    assertEquals("This is the third group", systemOfRecordGroup3.getDescription());
    assertEquals("The loader:group3_systemOfRecord", systemOfRecordGroup3.getDisplayName());

    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ6));

    Group overallGroup4 = GroupFinder.findByName(this.grouperSession, "loader:group4", true);
    assertEquals("The loader:group4", overallGroup4.getDisplayName());
    Group systemOfRecordGroup4 = GroupFinder.findByName(this.grouperSession, "loader:group4_systemOfRecord", true);
    assertTrue(systemOfRecordGroup4.getDescription().length() > 0);
    assertEquals("The loader:group4_systemOfRecord", systemOfRecordGroup4.getDisplayName());
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(overallGroup4.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(overallGroup4.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ6));

    Group overallGroup5 = GroupFinder.findByName(this.grouperSession, "loader:group5", false);
    assertNull(overallGroup5);
    
    //lets use the includes/excludes for group6
    Group group6includes = GroupFinder.findByName(this.grouperSession, "loader:group6_includes", true);
    group6includes.addMember(SubjectTestHelper.SUBJ9);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    Group overallGroup6 = GroupFinder.findByName(this.grouperSession, "loader:group6", true);
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ6));
    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ9));
    
    // group seven should exist without any members
    Group overallGroup7 = GroupFinder.findByName(this.grouperSession, "loader:group7_systemOfRecord", true);
    assertEquals(0, overallGroup7.getMembers().size());
    
    //lets make sure the security groups dont exist
    new StemSave(this.grouperSession).assignName("loaderSecurity")
      .assignSaveMode(SaveMode.INSERT).save();
    
    Group admins = GroupFinder.findByName(this.grouperSession, "loaderSecurity:admins", false);
    assertNull(admins);
    Group readers = GroupFinder.findByName(this.grouperSession, "loaderSecurity:readers", false);
    assertNull(readers);
    Group updaters = GroupFinder.findByName(this.grouperSession, "loaderSecurity:updaters", false);
    assertNull(updaters);
    Group viewers = GroupFinder.findByName(this.grouperSession, "loaderSecurity:viewers", false);
    assertNull(viewers);
    Group optins = GroupFinder.findByName(this.grouperSession, "loaderSecurity:optins", false);
    assertNull(optins);
    Group optouts = GroupFinder.findByName(this.grouperSession, "loaderSecurity:optouts", false);
    assertNull(optouts);
    Group groupAttrReaders = GroupFinder.findByName(this.grouperSession, "loaderSecurity:groupAttrReaders", false);
    assertNull(groupAttrReaders);
    Group groupAttrUpdaters = GroupFinder.findByName(this.grouperSession, "loaderSecurity:groupAttrUpdaters", false);
    assertNull(groupAttrUpdaters);
    
    //change the query to include all these groups
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
      "select group_name, group_display_name, group_description, 'loaderSecurity:groupAttrReaders' as group_attr_readers, 'loaderSecurity:groupAttrUpdaters' as group_attr_updaters, 'loaderSecurity:admins' as admins, 'loaderSecurity:readers' as readers, 'loaderSecurity:viewers' as viewers, 'loaderSecurity:updaters' as updaters, 'loaderSecurity:optins' as optins, 'loaderSecurity:optouts' as optouts from testgrouper_loader_groups");
    loaderGroup.store();
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    admins = GroupFinder.findByName(this.grouperSession, "loaderSecurity:admins", false);
    assertNotNull(admins);
    readers = GroupFinder.findByName(this.grouperSession, "loaderSecurity:readers", false);
    assertNotNull(readers);
    updaters = GroupFinder.findByName(this.grouperSession, "loaderSecurity:updaters", false);
    assertNotNull(updaters);
    viewers = GroupFinder.findByName(this.grouperSession, "loaderSecurity:viewers", false);
    assertNotNull(viewers);
    optins = GroupFinder.findByName(this.grouperSession, "loaderSecurity:optins", false);
    assertNotNull(optins);
    optouts = GroupFinder.findByName(this.grouperSession, "loaderSecurity:optouts", false);
    assertNotNull(optouts);
    groupAttrReaders = GroupFinder.findByName(this.grouperSession, "loaderSecurity:groupAttrReaders", false);
    assertNotNull(groupAttrReaders);
    groupAttrUpdaters = GroupFinder.findByName(this.grouperSession, "loaderSecurity:groupAttrUpdaters", false);
    assertNotNull(groupAttrUpdaters);
    
    //make sure they have the privilege
    overallGroup4 = GroupFinder.findByName(this.grouperSession, "loader:group4", true);
    assertTrue(overallGroup4.hasRead(readers.toSubject()));
    assertFalse(overallGroup4.hasAdmin(viewers.toSubject()));
    assertTrue(overallGroup4.hasView(viewers.toSubject()));
    //note, on include/exclude groups, shouldnt have update on overall group...
    assertFalse(overallGroup4.hasUpdate(updaters.toSubject()));
    assertTrue(overallGroup4.hasOptin(optins.toSubject()));
    assertTrue(overallGroup4.hasOptout(optouts.toSubject()));
    assertTrue(overallGroup4.hasAdmin(admins.toSubject()));
    assertTrue(overallGroup4.hasGroupAttrRead(groupAttrReaders.toSubject()));
    assertTrue(overallGroup4.hasGroupAttrUpdate(groupAttrUpdaters.toSubject()));
    assertFalse(overallGroup4.hasGroupAttrRead(groupAttrUpdaters.toSubject()));
    assertFalse(overallGroup4.hasGroupAttrUpdate(groupAttrReaders.toSubject()));
    
    Group includesGroup4 = GroupFinder.findByName(this.grouperSession, "loader:group4_includes", true);
    assertTrue(includesGroup4.hasRead(readers.toSubject()));
    assertFalse(includesGroup4.hasAdmin(viewers.toSubject()));
    assertTrue(includesGroup4.hasView(viewers.toSubject()));
    //note, on include/exclude groups, should have update on overall group...
    assertTrue(includesGroup4.hasUpdate(updaters.toSubject()));
    assertTrue(includesGroup4.hasOptin(optins.toSubject()));
    assertTrue(includesGroup4.hasOptout(optouts.toSubject()));
    assertTrue(includesGroup4.hasAdmin(admins.toSubject()));
    assertTrue(includesGroup4.hasGroupAttrRead(groupAttrReaders.toSubject()));
    assertTrue(includesGroup4.hasGroupAttrUpdate(groupAttrUpdaters.toSubject()));
    assertFalse(includesGroup4.hasGroupAttrRead(groupAttrUpdaters.toSubject()));
    assertFalse(includesGroup4.hasGroupAttrUpdate(groupAttrReaders.toSubject()));
    
    Group excludesGroup4 = GroupFinder.findByName(this.grouperSession, "loader:group4_excludes", true);
    assertTrue(excludesGroup4.hasRead(readers.toSubject()));
    assertFalse(excludesGroup4.hasAdmin(viewers.toSubject()));
    assertTrue(excludesGroup4.hasView(viewers.toSubject()));
    //note, on include/exclude groups, should have update on overall group...
    assertTrue(excludesGroup4.hasUpdate(updaters.toSubject()));
    assertTrue(excludesGroup4.hasOptin(optins.toSubject()));
    assertTrue(excludesGroup4.hasOptout(optouts.toSubject()));
    assertTrue(excludesGroup4.hasAdmin(admins.toSubject()));
    assertTrue(excludesGroup4.hasGroupAttrRead(groupAttrReaders.toSubject()));
    assertTrue(excludesGroup4.hasGroupAttrUpdate(groupAttrUpdaters.toSubject()));
    assertFalse(excludesGroup4.hasGroupAttrRead(groupAttrUpdaters.toSubject()));
    assertFalse(excludesGroup4.hasGroupAttrUpdate(groupAttrReaders.toSubject()));

    systemOfRecordGroup4 = GroupFinder.findByName(this.grouperSession, "loader:group4_systemOfRecord", true);
    assertTrue(systemOfRecordGroup4.hasRead(readers.toSubject()));
    assertFalse(systemOfRecordGroup4.hasAdmin(viewers.toSubject()));
    assertTrue(systemOfRecordGroup4.hasView(viewers.toSubject()));
    //note, on include/exclude groups, shouldnt have update on overall group...
    assertFalse(systemOfRecordGroup4.hasUpdate(updaters.toSubject()));
    assertTrue(systemOfRecordGroup4.hasOptin(optins.toSubject()));
    assertTrue(systemOfRecordGroup4.hasOptout(optouts.toSubject()));
    assertTrue(systemOfRecordGroup4.hasAdmin(admins.toSubject()));
    assertTrue(systemOfRecordGroup4.hasGroupAttrRead(groupAttrReaders.toSubject()));
    assertTrue(systemOfRecordGroup4.hasGroupAttrUpdate(groupAttrUpdaters.toSubject()));
    assertFalse(systemOfRecordGroup4.hasGroupAttrRead(groupAttrUpdaters.toSubject()));
    assertFalse(systemOfRecordGroup4.hasGroupAttrUpdate(groupAttrReaders.toSubject()));

    
    //make sure they have the privilege -- check group with no members
    overallGroup7 = GroupFinder.findByName(this.grouperSession, "loader:group7", true);
    assertTrue(overallGroup7.hasRead(readers.toSubject()));
    assertFalse(overallGroup7.hasAdmin(viewers.toSubject()));
    assertTrue(overallGroup7.hasView(viewers.toSubject()));
    //note, on include/exclude groups, shouldnt have update on overall group...
    assertFalse(overallGroup7.hasUpdate(updaters.toSubject()));
    assertTrue(overallGroup7.hasOptin(optins.toSubject()));
    assertTrue(overallGroup7.hasOptout(optouts.toSubject()));
    assertTrue(overallGroup7.hasAdmin(admins.toSubject()));
    assertTrue(overallGroup7.hasGroupAttrRead(groupAttrReaders.toSubject()));
    assertTrue(overallGroup7.hasGroupAttrUpdate(groupAttrUpdaters.toSubject()));
    assertFalse(overallGroup7.hasGroupAttrRead(groupAttrUpdaters.toSubject()));
    assertFalse(overallGroup7.hasGroupAttrUpdate(groupAttrReaders.toSubject()));
    
    Group includesGroup7 = GroupFinder.findByName(this.grouperSession, "loader:group7_includes", true);
    assertTrue(includesGroup7.hasRead(readers.toSubject()));
    assertFalse(includesGroup7.hasAdmin(viewers.toSubject()));
    assertTrue(includesGroup7.hasView(viewers.toSubject()));
    //note, on include/exclude groups, should have update on overall group...
    assertTrue(includesGroup7.hasUpdate(updaters.toSubject()));
    assertTrue(includesGroup7.hasOptin(optins.toSubject()));
    assertTrue(includesGroup7.hasOptout(optouts.toSubject()));
    assertTrue(includesGroup7.hasAdmin(admins.toSubject()));
    assertTrue(includesGroup7.hasGroupAttrRead(groupAttrReaders.toSubject()));
    assertTrue(includesGroup7.hasGroupAttrUpdate(groupAttrUpdaters.toSubject()));
    assertFalse(includesGroup7.hasGroupAttrRead(groupAttrUpdaters.toSubject()));
    assertFalse(includesGroup7.hasGroupAttrUpdate(groupAttrReaders.toSubject()));
    
    Group excludesGroup7 = GroupFinder.findByName(this.grouperSession, "loader:group7_excludes", true);
    assertTrue(excludesGroup7.hasRead(readers.toSubject()));
    assertFalse(excludesGroup7.hasAdmin(viewers.toSubject()));
    assertTrue(excludesGroup7.hasView(viewers.toSubject()));
    //note, on include/exclude groups, should have update on overall group...
    assertTrue(excludesGroup7.hasUpdate(updaters.toSubject()));
    assertTrue(excludesGroup7.hasOptin(optins.toSubject()));
    assertTrue(excludesGroup7.hasOptout(optouts.toSubject()));
    assertTrue(excludesGroup7.hasAdmin(admins.toSubject()));
    assertTrue(excludesGroup7.hasGroupAttrRead(groupAttrReaders.toSubject()));
    assertTrue(excludesGroup7.hasGroupAttrUpdate(groupAttrUpdaters.toSubject()));
    assertFalse(excludesGroup7.hasGroupAttrRead(groupAttrUpdaters.toSubject()));
    assertFalse(excludesGroup7.hasGroupAttrUpdate(groupAttrReaders.toSubject()));
    
    Group systemOfRecordGroup7 = GroupFinder.findByName(this.grouperSession, "loader:group7_systemOfRecord", true);
    assertTrue(systemOfRecordGroup7.hasRead(readers.toSubject()));
    assertFalse(systemOfRecordGroup7.hasAdmin(viewers.toSubject()));
    assertTrue(systemOfRecordGroup7.hasView(viewers.toSubject()));
    //note, on include/exclude groups, shouldnt have update on overall group...
    assertFalse(systemOfRecordGroup7.hasUpdate(updaters.toSubject()));
    assertTrue(systemOfRecordGroup7.hasOptin(optins.toSubject()));
    assertTrue(systemOfRecordGroup7.hasOptout(optouts.toSubject()));
    assertTrue(systemOfRecordGroup7.hasAdmin(admins.toSubject()));
    assertTrue(systemOfRecordGroup7.hasGroupAttrRead(groupAttrReaders.toSubject()));
    assertTrue(systemOfRecordGroup7.hasGroupAttrUpdate(groupAttrUpdaters.toSubject()));
    assertFalse(systemOfRecordGroup7.hasGroupAttrRead(groupAttrUpdaters.toSubject()));
    assertFalse(systemOfRecordGroup7.hasGroupAttrUpdate(groupAttrReaders.toSubject()));
    
    // add a member to group7 and make sure it gets deleted by the loader job
    systemOfRecordGroup7.addMember(SubjectTestHelper.SUBJ0);
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    systemOfRecordGroup7 = GroupFinder.findByName(this.grouperSession, "loader:group7_systemOfRecord", true);
    assertEquals(0, systemOfRecordGroup7.getMembers().size());
  }
  /**
   * test the loader
   * @throws Exception 
   */
  public void testLoaderTypes() throws Exception {
    
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    
    TestgrouperLoader group1subj0 = new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ0_ID, null);
    testDataList.add(group1subj0);
    TestgrouperLoader group1subj1 = new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ1_ID, null);
    testDataList.add(group1subj1);
    TestgrouperLoader group2subj1 = new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ1_ID, null);
    testDataList.add(group2subj1);
    TestgrouperLoader group2subj2 = new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ2_ID, null);
    testDataList.add(group2subj2);
    TestgrouperLoader group3subj2 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ2_ID, null);
    testDataList.add(group3subj2);
    TestgrouperLoader group3subj3 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ3_ID, null);
    testDataList.add(group3subj3);
    TestgrouperLoader group4subj3 = new TestgrouperLoader("loader:group4_systemOfRecord", SubjectTestHelper.SUBJ3_ID, null);
    testDataList.add(group4subj3);
    TestgrouperLoader group4subj4 = new TestgrouperLoader("loader:group4_systemOfRecord", SubjectTestHelper.SUBJ4_ID, null);
    testDataList.add(group4subj4);
    TestgrouperLoader group6subj5 = new TestgrouperLoader("loader:group6_systemOfRecord", SubjectTestHelper.SUBJ5_ID, null);
    testDataList.add(group6subj5);
    TestgrouperLoader group6subj6 = new TestgrouperLoader("loader:group6_systemOfRecord", SubjectTestHelper.SUBJ6_ID, null);
    testDataList.add(group6subj6);

    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_TYPES,
        "addIncludeExclude");
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    Group overallGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1", true);
    assertTrue(overallGroup1.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(overallGroup1.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ6));
    
    Group overallGroup2 = GroupFinder.findByName(this.grouperSession, "loader:group2", true);
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(overallGroup2.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(overallGroup2.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ6));
    
    Group overallGroup3 = GroupFinder.findByName(this.grouperSession, "loader:group3", true);
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ6));

    Group overallGroup4 = GroupFinder.findByName(this.grouperSession, "loader:group4", true);
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(overallGroup4.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(overallGroup4.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ6));

    Group overallGroup5 = GroupFinder.findByName(this.grouperSession, "loader:group5", false);
    assertNull(overallGroup5);
    
    //lets use the includes/excludes for group6
    Group group6includes = GroupFinder.findByName(this.grouperSession, "loader:group6_includes", true);
    group6includes.addMember(SubjectTestHelper.SUBJ9);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    Group overallGroup6 = GroupFinder.findByName(this.grouperSession, "loader:group6", true);
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ6));
    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ9));

    
    //#########################################################
    //change around the groups for another run
    
    // now lets use a group in another group
    Group anotherGroup = Group.saveGroup(this.grouperSession, "aStem:anotherGroup", null, 
        "aStem:anotherGroup", null, null, null, true);
    anotherGroup.addMember(SubjectFinder.findById(overallGroup1.getUuid(), true));
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    //now lets change around the memberships...
    //delete group1, group2, and group3subj2
    HibernateSession.byObjectStatic().delete(GrouperUtil.toList(group1subj0, 
        group1subj1, group2subj1, group2subj2, group3subj2, group6subj5, group6subj6));
    
    //add group3subj4
    TestgrouperLoader group3subj4 = new TestgrouperLoader(
        "loader:group3_systemOfRecord", SubjectTestHelper.SUBJ4_ID, null);
    
    //add group5subj4, group5subj5
    TestgrouperLoader group5subj4 = new TestgrouperLoader(
        "loader:group5_systemOfRecord", SubjectTestHelper.SUBJ4_ID, null);
    TestgrouperLoader group5subj5 = new TestgrouperLoader(
        "loader:group5_systemOfRecord", SubjectTestHelper.SUBJ5_ID, null);
    
    HibernateSession.byObjectStatic().saveOrUpdate(GrouperUtil.toList(group3subj4, group5subj4, group5subj5));

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    //###################################################################
    //we didnt add the attribute yet, so nothing should work yet
    
    //group1 is used in another group, so it should exist, with no members
    overallGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1", true);
    assertTrue(overallGroup1.hasMember(SubjectTestHelper.SUBJ0));
    
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%_systemOfRecord");
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    //###################################################################
    //make sure everything worked...
    
    //group1 is used in another group, so it should exist, with no members
    overallGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1", true);
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ6));
    
    //group2 should be removed
    overallGroup2 = GroupFinder.findByName(this.grouperSession, "loader:group2", false);
    assertNull(overallGroup2);
    
    //group3 should remove subj2 and add subj4
    overallGroup3 = GroupFinder.findByName(this.grouperSession, "loader:group3", true);
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ6));

    //group4 should be unchanged
    overallGroup4 = GroupFinder.findByName(this.grouperSession, "loader:group4", true);
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(overallGroup4.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(overallGroup4.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ6));
    
    //group5 should be added, with subj4 and subj5
    overallGroup5 = GroupFinder.findByName(this.grouperSession, "loader:group5", true);
    assertFalse(overallGroup5.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup5.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup5.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup5.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(overallGroup5.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(overallGroup5.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup5.hasMember(SubjectTestHelper.SUBJ6));

    //group6 should be removed, and the excludes, but not the includes
    group6includes = GroupFinder.findByName(this.grouperSession, "loader:group6_includes", true);
    assertTrue(group6includes.hasMember(SubjectTestHelper.SUBJ9));

    overallGroup6 = GroupFinder.findByName(this.grouperSession, "loader:group6", false);
    assertNull(overallGroup6);
    
    Group group6excludes = GroupFinder.findByName(this.grouperSession, "loader:group6_excludes", false);
    assertNull(group6excludes);

  }

  /**
   * 
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#setUp()
   */
  @Override
  protected void setUp() {

    super.setUp();
    
    try {
      GrouperDdlUtils.internal_printDdlUpdateMessage = false;
      this.grouperSession = GrouperSession.startRootSession();
      
      ensureTestgrouperLoaderTables();
  
      HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader").executeUpdate();
      HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoaderGroups").executeUpdate();
      HibernateSession.byHqlStatic().createQuery("delete from TestgrouperIncrementalLoader").executeUpdate();
      HibernateSession.byHqlStatic().createQuery("delete from TestgrouperIncrementalLoaderGroup").executeUpdate();

      setupTestConfigForIncludeExclude();
      
      GrouperStartup.initIncludeExcludeType();

      GrouperCheckConfig.checkObjects();
      
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  
  
  /**
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#setupConfigs()
   */
  @Override
  protected void setupConfigs() {
    super.setupConfigs();
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("groups.create.grant.all.read", "false");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("groups.create.grant.all.view", "false");

    //GrouperConfig.retrieveConfig().propertiesOverrideMap().put("grouper.attribute.rootStem", "my:attrRoot");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("grouper.attribute.loader.autoconfigure", "true");

    
    //override whatever is in the config
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("loader.autoadd.typesAttributes", "true");
  }

  /**
   * 
   */
  public static void ensureTestgrouperLoaderTables() {
    //we need to delete the test table if it is there, and create a new one
    //drop field id col, first drop foreign keys
    GrouperDdlUtils.changeDatabase(GrouperTestDdl.V1.getObjectName(), new DdlUtilsChangeDatabase() {

      public void changeDatabase(DdlVersionBean ddlVersionBean) {
        
        Database database = ddlVersionBean.getDatabase();

        {
          Table loaderTable = GrouperDdlUtils.ddlutilsFindOrCreateTable(database,"testgrouper_loader");
          
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "id", 
              Types.VARCHAR, "255", true, true);
  
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "hibernate_version_number", 
              Types.BIGINT, "12", false, true);
  
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "col1", 
              Types.VARCHAR, "255", false, false);
      
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "col2", 
              Types.VARCHAR, "255", false, false);
      
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "col3", 
              Types.VARCHAR, "255", false, false);
      
          GrouperDdlUtils.ddlutilsTableComment(ddlVersionBean, 
              "testgrouper_loader", "sample table that can be used by loader");
      
          GrouperDdlUtils.ddlutilsColumnComment(ddlVersionBean, "testgrouper_loader", "col1", 
              "col1");
      
          GrouperDdlUtils.ddlutilsColumnComment(ddlVersionBean, "testgrouper_loader", "col2", 
              "col2");
          GrouperDdlUtils.ddlutilsColumnComment(ddlVersionBean, "testgrouper_loader", "col3", 
              "col3");
        }
        {      
          Table loaderGroupsTable = GrouperDdlUtils.ddlutilsFindOrCreateTable(database,"testgrouper_loader_groups");
          
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderGroupsTable, "id", 
              Types.VARCHAR, "255", true, true);
  
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderGroupsTable, "hibernate_version_number", 
              Types.BIGINT, "12", false, true);
  
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderGroupsTable, "group_name", 
              Types.VARCHAR, "255", false, false);
      
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderGroupsTable, "group_display_name", 
              Types.VARCHAR, "255", false, false);
      
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderGroupsTable, "group_description", 
              Types.VARCHAR, "255", false, false);
      
          GrouperDdlUtils.ddlutilsTableComment(ddlVersionBean, 
              "testgrouper_loader_groups", "sample group metadata table that can be used by loader");
      
          GrouperDdlUtils.ddlutilsColumnComment(ddlVersionBean, "testgrouper_loader_groups", "group_name", 
              "name of a group in loader");
      
          GrouperDdlUtils.ddlutilsColumnComment(ddlVersionBean, "testgrouper_loader_groups", "group_display_name", 
              "display name of group in loader");
          GrouperDdlUtils.ddlutilsColumnComment(ddlVersionBean, "testgrouper_loader_groups", "group_description", 
              "description of group in loader");
        }
        {
          Table loaderTable = GrouperDdlUtils.ddlutilsFindOrCreateTable(database,"testgrouper_incremental_loader");
          
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "id", 
              Types.BIGINT, "255", true, true);
  
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "hibernate_version_number", 
              Types.BIGINT, null, false, true);
  
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "subject_id", 
              Types.VARCHAR, "255", false, false);
          
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "subject_identifier", 
              Types.VARCHAR, "255", false, false);
          
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "subject_id_or_identifier", 
              Types.VARCHAR, "255", false, false);
          
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "subject_source_id", 
              Types.VARCHAR, "255", false, false);
          
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "loader_group_name", 
              Types.VARCHAR, "255", false, true);
      
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "timestamp", 
              Types.BIGINT, "20", false, true);
          
          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "completed_timestamp",
              Types.BIGINT, "20", false, false);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "mship_recalc_group_name",
              Types.VARCHAR, "255", false, false);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "mship_recalc_type",
              Types.VARCHAR, "255", false, false);
        }
        {
          Table loaderGroupTable = GrouperDdlUtils.ddlutilsFindOrCreateTable(database,"testgrouper_incremental_loader_group");

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderGroupTable, "id",
              Types.BIGINT, "255", true, true);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderGroupTable, "hibernate_version_number",
              Types.BIGINT, null, false, true);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderGroupTable, "loader_group_name",
              Types.VARCHAR, "255", false, true);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderGroupTable, "group_name",
              Types.VARCHAR, "255", false, true);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderGroupTable, "timestamp",
              Types.BIGINT, "20", false, true);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderGroupTable, "completed_timestamp",
              Types.BIGINT, "20", false, false);

          GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderGroupTable, "sync_type",
              Types.VARCHAR, "255", false, false);
        }
      }

    });
  }

  /**
   * 
   */
  public void dropTestgrouperLoaderTables() {
    //we need to delete the test table if it is there, and create a new one
    //drop field id col, first drop foreign keys
    GrouperDdlUtils.changeDatabase(GrouperTestDdl.V1.getObjectName(), new DdlUtilsChangeDatabase() {

      public void changeDatabase(DdlVersionBean ddlVersionBean) {
        
        Database database = ddlVersionBean.getDatabase();

        {
          Table loaderTable = database.findTable("testgrouper_loader");
          
          if (loaderTable != null) {
            database.removeTable(loaderTable);
          }
        }
        {
          Table loaderGroupsTable = database.findTable("testgrouper_loader_groups");
          
          if (loaderGroupsTable != null) {
            database.removeTable(loaderGroupsTable);
          }
          
        }
        {
          Table loaderTable = database.findTable("testgrouper_incremental_loader");

          if (loaderTable != null) {
            database.removeTable(loaderTable);
          }
        }
        {
          Table loaderTable = database.findTable("testgrouper_incremental_loader_group");

          if (loaderTable != null) {
            database.removeTable(loaderTable);
          }
        }

      }

    });
  }

  /**
   * 
   * @see edu.internet2.middleware.grouper.helper.GrouperTest#tearDown()
   */
  @Override
  protected void tearDown() {
    //TODO dropTestgrouperLoaderTables();
    GrouperSession.stopQuietly(this.grouperSession);
    GrouperDdlUtils.internal_printDdlUpdateMessage = true;

    // these are static, so put them back or they leak into the tests that run after this one
    GrouperLoaderIncrementalJob.testingWithCaseInSensitiveSubjectSource = false;
    GrouperLoaderIncrementalJob.testingRunGroupQueryOnLoaderSource = false;
    GrouperLoaderIncrementalJob.testingGroupNameBatchSize = -1;
    GrouperLoaderIncrementalJob.testingGroupQueryOnLoaderSourceCount = 0;

    super.tearDown();
    
    // sleep to allow loader jobs to finish
    try {
      Thread.sleep(1000);
    } catch (InterruptedException e) {
      // ignore
    }
  }

  /**
   * test the loader
   * @throws Exception 
   */
  public void testLoaderAttributeDef() throws Exception {
    
    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    
    TestgrouperLoader aToB = new TestgrouperLoader("a:a", "a:b:b", null);
    testDataList.add(aToB);
    TestgrouperLoader aToC = new TestgrouperLoader("a:a", "a:c:c", null);
    testDataList.add(aToC);
    TestgrouperLoader bToD = new TestgrouperLoader("a:b:b", "a:b:d:d", null);
    testDataList.add(bToD);
  
    TestgrouperLoaderGroups attributeDefNameA = new TestgrouperLoaderGroups("a:a", 
        "theA:theA", "This is the a attributeDefName");
    testDataList.add(attributeDefNameA);
    TestgrouperLoaderGroups attributeDefNameB = new TestgrouperLoaderGroups("a:b:b", 
        "theA:theB:theB", "This is the b attributeDefName");
    testDataList.add(attributeDefNameB);
    TestgrouperLoaderGroups attributeDefNameC = new TestgrouperLoaderGroups("a:c:c", 
        "theA:theC:theC", "This is the c attributeDefName");
    testDataList.add(attributeDefNameC);
    TestgrouperLoaderGroups attributeDefNameD = new TestgrouperLoaderGroups("a:b:d:d", 
        "theA:theB:theD:theD", "This is the d attributeDefName");
    testDataList.add(attributeDefNameD);
    TestgrouperLoaderGroups attributeDefNameE = new TestgrouperLoaderGroups("a:b:e:e", 
        "theA:theB:theE:theE", "This is the e attributeDefName");
    testDataList.add(attributeDefNameE);
    TestgrouperLoaderGroups attributeDefNameF = new TestgrouperLoaderGroups("a:f:f", 
        "theA:theF:theF", "This is the f attributeDefName");
    testDataList.add(attributeDefNameF);
    
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
  
    //lets add an attributeDef which will load these
    AttributeDef orgsAttributeDef = new AttributeDefSave(this.grouperSession)
      .assignName("loader:orgs").assignCreateParentStemsIfNotExist(true).save();

    //assign the type
    orgsAttributeDef.getAttributeDelegate().assignAttributeByName(
        GrouperCheckConfig.attributeLoaderStemName() + ":attributeLoader");

    //now we can configure the loader
    orgsAttributeDef.getAttributeValueDelegate().assignValue(
        GrouperCheckConfig.attributeLoaderStemName() + ":attributeLoaderType", "ATTR_SQL_SIMPLE");
    orgsAttributeDef.getAttributeValueDelegate().assignValue(
        GrouperCheckConfig.attributeLoaderStemName() + ":attributeLoaderQuartzCron", "0 0 0 0 0 ?");
    orgsAttributeDef.getAttributeValueDelegate().assignValue(
        GrouperCheckConfig.attributeLoaderStemName() + ":attributeLoaderAttrQuery", 
        "select group_name as attr_name, group_display_name as attr_display_name, " +
        "group_description as attr_description from testgrouper_loader_groups");
    orgsAttributeDef.getAttributeValueDelegate().assignValue(
        GrouperCheckConfig.attributeLoaderStemName() + ":attributeLoaderAttrSetQuery", 
        "select col1 as if_has_attr_name, col2 as then_has_attr_name from testgrouper_loader");
    
    //we should have 0 attributeDefNames now
    Set<AttributeDefName> attributeDefNames = GrouperDAOFactory.getFactory().getAttributeDefName().findByAttributeDef(orgsAttributeDef.getId());
    
    assertEquals(0, attributeDefNames.size());
    
    //we should have 1 action
    Set<String> actionNames = orgsAttributeDef.getAttributeDefActionDelegate().allowedActionStrings();
    
    assertEquals(1, actionNames.size());
    assertEquals("assign", actionNames.iterator().next());
    
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = GrouperLoader._internal_runJobOnceForAttributeDef(this.grouperSession, orgsAttributeDef);

    //now we should have 6 orgs and 3 relationships
    List<AttributeDefName> attributeDefNamesList = new ArrayList<AttributeDefName>(GrouperDAOFactory.getFactory().getAttributeDefName().findByAttributeDef(orgsAttributeDef.getId()));
    
    Map<String, AttributeDefName> attributeDefNamesById = new HashMap<String, AttributeDefName>();
    for (AttributeDefName attributeDefName : attributeDefNamesList) {
      attributeDefNamesById.put(attributeDefName.getId(), attributeDefName);
    }
    
    
    assertEquals(6, attributeDefNamesList.size());
    assertEquals("a:a", attributeDefNamesList.get(0).getName());
    assertEquals("a:b:b", attributeDefNamesList.get(1).getName());
    assertEquals("a:b:d:d", attributeDefNamesList.get(2).getName());
    assertEquals("a:b:e:e", attributeDefNamesList.get(3).getName());
    assertEquals("a:c:c", attributeDefNamesList.get(4).getName());
    assertEquals("a:f:f", attributeDefNamesList.get(5).getName());

    
    Set<AttributeDefNameSet> attributeDefNameSets = GrouperDAOFactory.getFactory()
      .getAttributeDefNameSet().findByDepthOneForAttributeDef(orgsAttributeDef.getId());
    
    Set<MultiKey> attributeDefNameSetMultiKeyNames = new HashSet<MultiKey>();
    
    for (AttributeDefNameSet attributeDefNameSet : attributeDefNameSets) {
      AttributeDefName ifHasAttributeDefName = attributeDefNamesById.get(attributeDefNameSet.getIfHasAttributeDefNameId());
      AttributeDefName thenHasAttributeDefName = attributeDefNamesById.get(attributeDefNameSet.getThenHasAttributeDefNameId());
      attributeDefNameSetMultiKeyNames.add(new MultiKey(ifHasAttributeDefName.getName(), thenHasAttributeDefName.getName()));
    }
    
    assertEquals(3, attributeDefNameSets.size());
    assertTrue(attributeDefNameSetMultiKeyNames.contains(new MultiKey("a:a", "a:b:b")));
    assertTrue(attributeDefNameSetMultiKeyNames.contains(new MultiKey("a:a", "a:c:c")));
    assertTrue(attributeDefNameSetMultiKeyNames.contains(new MultiKey("a:b:b", "a:b:d:d")));
    
    assertEquals(9, hib3GrouperLoaderLog.getTotalCount().intValue());
    assertEquals(9, hib3GrouperLoaderLog.getInsertCount().intValue());
    assertEquals(0, hib3GrouperLoaderLog.getUpdateCount().intValue());
    assertEquals(0, hib3GrouperLoaderLog.getDeleteCount().intValue());

    //#########################################
    //## do nothing, should do nothing
    
    hib3GrouperLoaderLog = GrouperLoader._internal_runJobOnceForAttributeDef(this.grouperSession, orgsAttributeDef);

    //now we should have 6 orgs and 3 relationships
    attributeDefNamesList = new ArrayList<AttributeDefName>(GrouperDAOFactory.getFactory().getAttributeDefName().findByAttributeDef(orgsAttributeDef.getId()));
    
    attributeDefNamesById = new HashMap<String, AttributeDefName>();
    for (AttributeDefName attributeDefName : attributeDefNamesList) {
      attributeDefNamesById.put(attributeDefName.getId(), attributeDefName);
    }
    
    
    assertEquals(6, attributeDefNamesList.size());
    assertEquals("a:a", attributeDefNamesList.get(0).getName());
    assertEquals("a:b:b", attributeDefNamesList.get(1).getName());
    assertEquals("a:b:d:d", attributeDefNamesList.get(2).getName());
    assertEquals("a:b:e:e", attributeDefNamesList.get(3).getName());
    assertEquals("a:c:c", attributeDefNamesList.get(4).getName());
    assertEquals("a:f:f", attributeDefNamesList.get(5).getName());

    
    attributeDefNameSets = GrouperDAOFactory.getFactory()
      .getAttributeDefNameSet().findByDepthOneForAttributeDef(orgsAttributeDef.getId());
    
    attributeDefNameSetMultiKeyNames = new HashSet<MultiKey>();
    
    for (AttributeDefNameSet attributeDefNameSet : attributeDefNameSets) {
      AttributeDefName ifHasAttributeDefName = attributeDefNamesById.get(attributeDefNameSet.getIfHasAttributeDefNameId());
      AttributeDefName thenHasAttributeDefName = attributeDefNamesById.get(attributeDefNameSet.getThenHasAttributeDefNameId());
      attributeDefNameSetMultiKeyNames.add(new MultiKey(ifHasAttributeDefName.getName(), thenHasAttributeDefName.getName()));
    }
    
    assertEquals(3, attributeDefNameSets.size());
    assertTrue(attributeDefNameSetMultiKeyNames.contains(new MultiKey("a:a", "a:b:b")));
    assertTrue(attributeDefNameSetMultiKeyNames.contains(new MultiKey("a:a", "a:c:c")));
    assertTrue(attributeDefNameSetMultiKeyNames.contains(new MultiKey("a:b:b", "a:b:d:d")));
    
    assertEquals(9, hib3GrouperLoaderLog.getTotalCount().intValue());
    assertEquals(0, hib3GrouperLoaderLog.getInsertCount().intValue());
    assertEquals(0, hib3GrouperLoaderLog.getUpdateCount().intValue());
    assertEquals(0, hib3GrouperLoaderLog.getDeleteCount().intValue());
    

    //#########################################
    //## Add one, delete one (update if applicable)
    
    HibernateSession.byObjectStatic().delete(aToC);
    TestgrouperLoader bToE = new TestgrouperLoader("a:b:b", "a:b:e:e", null);
    HibernateSession.byObjectStatic().saveOrUpdate(bToE);
  
    attributeDefNameA.setGroupDescription("new description");
    HibernateSession.byObjectStatic().saveOrUpdate(attributeDefNameA);
    
    HibernateSession.byObjectStatic().delete(attributeDefNameF);
    TestgrouperLoaderGroups attributeDefNameG = new TestgrouperLoaderGroups("a:g:g", 
        "theA:theG:theG", "This is the g attributeDefName");
    HibernateSession.byObjectStatic().saveOrUpdate(attributeDefNameG);
    
    hib3GrouperLoaderLog = GrouperLoader._internal_runJobOnceForAttributeDef(this.grouperSession, orgsAttributeDef);

    //now we should have 7 orgs and 3 relationships
    attributeDefNamesList = new ArrayList<AttributeDefName>(GrouperDAOFactory.getFactory().getAttributeDefName().findByAttributeDef(orgsAttributeDef.getId()));
    
    attributeDefNamesById = new HashMap<String, AttributeDefName>();
    for (AttributeDefName attributeDefName : attributeDefNamesList) {
      attributeDefNamesById.put(attributeDefName.getId(), attributeDefName);
    }
    
    //not deleted yet since no like string
    assertEquals(7, attributeDefNamesList.size());
    assertEquals("a:a", attributeDefNamesList.get(0).getName());
    assertEquals("a:b:b", attributeDefNamesList.get(1).getName());
    assertEquals("a:b:d:d", attributeDefNamesList.get(2).getName());
    assertEquals("a:b:e:e", attributeDefNamesList.get(3).getName());
    assertEquals("a:c:c", attributeDefNamesList.get(4).getName());
    assertEquals("a:f:f", attributeDefNamesList.get(5).getName());
    assertEquals("a:g:g", attributeDefNamesList.get(6).getName());

    
    attributeDefNameSets = GrouperDAOFactory.getFactory()
      .getAttributeDefNameSet().findByDepthOneForAttributeDef(orgsAttributeDef.getId());
    
    attributeDefNameSetMultiKeyNames = new HashSet<MultiKey>();
    
    for (AttributeDefNameSet attributeDefNameSet : attributeDefNameSets) {
      AttributeDefName ifHasAttributeDefName = attributeDefNamesById.get(attributeDefNameSet.getIfHasAttributeDefNameId());
      AttributeDefName thenHasAttributeDefName = attributeDefNamesById.get(attributeDefNameSet.getThenHasAttributeDefNameId());
      attributeDefNameSetMultiKeyNames.add(new MultiKey(ifHasAttributeDefName.getName(), thenHasAttributeDefName.getName()));
    }
    
    assertEquals(4, attributeDefNameSets.size());
    assertTrue(attributeDefNameSetMultiKeyNames.contains(new MultiKey("a:a", "a:b:b")));
    assertTrue(attributeDefNameSetMultiKeyNames.contains(new MultiKey("a:a", "a:c:c")));
    assertTrue(attributeDefNameSetMultiKeyNames.contains(new MultiKey("a:b:b", "a:b:e:e")));
    assertTrue(attributeDefNameSetMultiKeyNames.contains(new MultiKey("a:b:b", "a:b:d:d")));
    
    //this is 9 since it doesnt count existing values...
    assertEquals(9, hib3GrouperLoaderLog.getTotalCount().intValue());
    assertEquals(2, hib3GrouperLoaderLog.getInsertCount().intValue());
    assertEquals(1, hib3GrouperLoaderLog.getUpdateCount().intValue());
    assertEquals(0, hib3GrouperLoaderLog.getDeleteCount().intValue());


    //#########################################
    //## Set the like string, and it should delete
    
    orgsAttributeDef.getAttributeValueDelegate().assignValue(
        GrouperCheckConfig.attributeLoaderStemName() + ":attributeLoaderAttrsLike", "%");

    hib3GrouperLoaderLog = GrouperLoader._internal_runJobOnceForAttributeDef(this.grouperSession, orgsAttributeDef);

    //now we should have 6 orgs and 3 relationships
    attributeDefNamesList = new ArrayList<AttributeDefName>(GrouperDAOFactory.getFactory().getAttributeDefName().findByAttributeDef(orgsAttributeDef.getId()));
    
    attributeDefNamesById = new HashMap<String, AttributeDefName>();
    for (AttributeDefName attributeDefName : attributeDefNamesList) {
      attributeDefNamesById.put(attributeDefName.getId(), attributeDefName);
    }
    
    //not deleted yet since no like string
    assertEquals(6, attributeDefNamesList.size());
    assertEquals("a:a", attributeDefNamesList.get(0).getName());
    assertEquals("a:b:b", attributeDefNamesList.get(1).getName());
    assertEquals("a:b:d:d", attributeDefNamesList.get(2).getName());
    assertEquals("a:b:e:e", attributeDefNamesList.get(3).getName());
    assertEquals("a:c:c", attributeDefNamesList.get(4).getName());
    assertEquals("a:g:g", attributeDefNamesList.get(5).getName());

    
    attributeDefNameSets = GrouperDAOFactory.getFactory()
      .getAttributeDefNameSet().findByDepthOneForAttributeDef(orgsAttributeDef.getId());
    
    attributeDefNameSetMultiKeyNames = new HashSet<MultiKey>();
    
    for (AttributeDefNameSet attributeDefNameSet : attributeDefNameSets) {
      AttributeDefName ifHasAttributeDefName = attributeDefNamesById.get(attributeDefNameSet.getIfHasAttributeDefNameId());
      AttributeDefName thenHasAttributeDefName = attributeDefNamesById.get(attributeDefNameSet.getThenHasAttributeDefNameId());
      attributeDefNameSetMultiKeyNames.add(new MultiKey(ifHasAttributeDefName.getName(), thenHasAttributeDefName.getName()));
    }
    
    assertEquals(3, attributeDefNameSets.size());
    assertTrue(attributeDefNameSetMultiKeyNames.contains(new MultiKey("a:a", "a:b:b")));
    assertTrue(attributeDefNameSetMultiKeyNames.contains(new MultiKey("a:b:b", "a:b:e:e")));
    assertTrue(attributeDefNameSetMultiKeyNames.contains(new MultiKey("a:b:b", "a:b:d:d")));
    
    assertEquals(9, hib3GrouperLoaderLog.getTotalCount().intValue());
    assertEquals(0, hib3GrouperLoaderLog.getInsertCount().intValue());
    assertEquals(0, hib3GrouperLoaderLog.getUpdateCount().intValue());
    assertEquals(2, hib3GrouperLoaderLog.getDeleteCount().intValue());

    //##########################
    // try different like string to run query
    
    orgsAttributeDef.getAttributeValueDelegate().assignValue(
        GrouperCheckConfig.attributeLoaderStemName() + ":attributeLoaderAttrsLike", "%%");

    hib3GrouperLoaderLog = GrouperLoader._internal_runJobOnceForAttributeDef(this.grouperSession, orgsAttributeDef);

    
//    Group overallGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1", true);
//    assertEquals("The loader:group 1", overallGroup1.getDisplayName());
//    Group systemOfRecordGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1_systemOfRecord", true);
//    assertEquals("This is the first group", systemOfRecordGroup1.getDescription());
//    assertEquals("The loader:group 1 system of record", systemOfRecordGroup1.getDisplayName());
//    assertTrue(overallGroup1.hasMember(SubjectTestHelper.SUBJ0));
//    assertTrue(overallGroup1.hasMember(SubjectTestHelper.SUBJ1));
//    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ2));
//    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ3));
//    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ4));
//    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ5));
//    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ6));
    
  
  
  }

  /**
     * test the loader
     * @throws Exception 
     */
    public void testLoaderAttributeDefActions() throws Exception {
      
      List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
      
      TestgrouperLoader aToB = new TestgrouperLoader("a:a", "a:b:b", null);
      testDataList.add(aToB);
      TestgrouperLoader aToC = new TestgrouperLoader("a:a", "a:c:c", null);
      testDataList.add(aToC);
      TestgrouperLoader bToD = new TestgrouperLoader("a:b:b", "a:b:d:d", null);
      testDataList.add(bToD);
    
      TestgrouperLoaderGroups attributeDefNameA = new TestgrouperLoaderGroups("a:a", 
          null, null);
      testDataList.add(attributeDefNameA);
      TestgrouperLoaderGroups attributeDefNameB = new TestgrouperLoaderGroups("a:b:b", 
          null, null);
      testDataList.add(attributeDefNameB);
      TestgrouperLoaderGroups attributeDefNameC = new TestgrouperLoaderGroups("a:c:c", 
          null, null);
      testDataList.add(attributeDefNameC);
      TestgrouperLoaderGroups attributeDefNameD = new TestgrouperLoaderGroups("a:b:d:d", 
          null, null);
      testDataList.add(attributeDefNameD);
      TestgrouperLoaderGroups attributeDefNameE = new TestgrouperLoaderGroups("a:b:e:e", 
          null, null);
      testDataList.add(attributeDefNameE);
      TestgrouperLoaderGroups attributeDefNameF = new TestgrouperLoaderGroups("a:f:f", 
          null, null);
      testDataList.add(attributeDefNameF);
      
      HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
    
      //lets add an attributeDef which will load these
      AttributeDef orgsAttributeDef = new AttributeDefSave(this.grouperSession)
        .assignName("loader:orgs").assignCreateParentStemsIfNotExist(true).save();
  
      //assign the type
      orgsAttributeDef.getAttributeDelegate().assignAttributeByName(
          GrouperCheckConfig.attributeLoaderStemName() + ":attributeLoader");
  
      //now we can configure the loader
      orgsAttributeDef.getAttributeValueDelegate().assignValue(
          GrouperCheckConfig.attributeLoaderStemName() + ":attributeLoaderType", "ATTR_SQL_SIMPLE");
      orgsAttributeDef.getAttributeValueDelegate().assignValue(
          GrouperCheckConfig.attributeLoaderStemName() + ":attributeLoaderQuartzCron", "0 0 0 0 0 ?");
      orgsAttributeDef.getAttributeValueDelegate().assignValue(
          GrouperCheckConfig.attributeLoaderStemName() + ":attributeLoaderActionQuery", 
          "select group_name as action_name from testgrouper_loader_groups");
      orgsAttributeDef.getAttributeValueDelegate().assignValue(
          GrouperCheckConfig.attributeLoaderStemName() + ":attributeLoaderActionSetQuery", 
          "select col1 as if_has_action_name, col2 as then_has_action_name from testgrouper_loader");
      
      //we should have 0 attributeDefNames now
      Set<AttributeAssignAction> attributeActions = orgsAttributeDef.getAttributeDefActionDelegate().allowedActions();
      
      assertEquals(1, attributeActions.size());
      
      //we should have 1 action
      Set<String> actionNames = orgsAttributeDef.getAttributeDefActionDelegate().allowedActionStrings();
      
      assertEquals(1, actionNames.size());
      assertEquals("assign", actionNames.iterator().next());
      
      Hib3GrouperLoaderLog hib3GrouperLoaderLog = GrouperLoader._internal_runJobOnceForAttributeDef(this.grouperSession, orgsAttributeDef);
  
      //its cached in the delegate, so get another
      orgsAttributeDef = AttributeDefFinder.findById(orgsAttributeDef.getUuid(), true);
      
      //now we should have 6 actions and 3 relationships
      List<AttributeAssignAction> attributeActionsList = new ArrayList<AttributeAssignAction>(orgsAttributeDef.getAttributeDefActionDelegate().allowedActions());
      
      Map<String, AttributeAssignAction> attributeActionsById = new HashMap<String, AttributeAssignAction>();
      for (AttributeAssignAction attributeAction : attributeActionsList) {
        attributeActionsById.put(attributeAction.getId(), attributeAction);
      }
      
      
      assertEquals(6, attributeActionsList.size());
      assertEquals("a:a", attributeActionsList.get(0).getName());
      assertEquals("a:b:b", attributeActionsList.get(1).getName());
      assertEquals("a:b:d:d", attributeActionsList.get(2).getName());
      assertEquals("a:b:e:e", attributeActionsList.get(3).getName());
      assertEquals("a:c:c", attributeActionsList.get(4).getName());
      assertEquals("a:f:f", attributeActionsList.get(5).getName());
  
      
      Set<AttributeAssignActionSet> attributeActionSets = GrouperDAOFactory.getFactory()
        .getAttributeAssignActionSet().findByDepthOneForAttributeDef(orgsAttributeDef.getId());
      
      Set<MultiKey> attributeActionSetMultiKeyNames = new HashSet<MultiKey>();
      
      for (AttributeAssignActionSet attributeActionSet : attributeActionSets) {
        AttributeAssignAction ifHasAction = attributeActionsById.get(attributeActionSet.getIfHasAttrAssignActionId());
        AttributeAssignAction thenHasAction = attributeActionsById.get(attributeActionSet.getThenHasAttrAssignActionId());
        attributeActionSetMultiKeyNames.add(new MultiKey(ifHasAction.getName(), thenHasAction.getName()));
      }
      
      assertEquals(3, attributeActionSets.size());
      assertTrue(attributeActionSetMultiKeyNames.contains(new MultiKey("a:a", "a:b:b")));
      assertTrue(attributeActionSetMultiKeyNames.contains(new MultiKey("a:a", "a:c:c")));
      assertTrue(attributeActionSetMultiKeyNames.contains(new MultiKey("a:b:b", "a:b:d:d")));
      
      assertEquals(9, hib3GrouperLoaderLog.getTotalCount().intValue());
      assertEquals(9, hib3GrouperLoaderLog.getInsertCount().intValue());
      assertEquals(0, hib3GrouperLoaderLog.getUpdateCount().intValue());
      //deletes "assign"
      assertEquals(1, hib3GrouperLoaderLog.getDeleteCount().intValue());
  
      //#########################################
      //## do nothing, should do nothing
      
      hib3GrouperLoaderLog = GrouperLoader._internal_runJobOnceForAttributeDef(this.grouperSession, orgsAttributeDef);
  
      //its cached in the delegate, so get another
      orgsAttributeDef = AttributeDefFinder.findById(orgsAttributeDef.getUuid(), true);
      
      //now we should have 6 orgs and 3 relationships
      attributeActionsList = new ArrayList<AttributeAssignAction>(orgsAttributeDef.getAttributeDefActionDelegate().allowedActions());
      
      attributeActionsById = new HashMap<String, AttributeAssignAction>();
      for (AttributeAssignAction attributeAction : attributeActionsList) {
        attributeActionsById.put(attributeAction.getId(), attributeAction);
      }
      
      
      assertEquals(6, attributeActionsList.size());
      assertEquals("a:a", attributeActionsList.get(0).getName());
      assertEquals("a:b:b", attributeActionsList.get(1).getName());
      assertEquals("a:b:d:d", attributeActionsList.get(2).getName());
      assertEquals("a:b:e:e", attributeActionsList.get(3).getName());
      assertEquals("a:c:c", attributeActionsList.get(4).getName());
      assertEquals("a:f:f", attributeActionsList.get(5).getName());
  
      
      attributeActionSets = GrouperDAOFactory.getFactory()
        .getAttributeAssignActionSet().findByDepthOneForAttributeDef(orgsAttributeDef.getId());
      
      attributeActionSetMultiKeyNames = new HashSet<MultiKey>();
      
      for (AttributeAssignActionSet attributeActionSet : attributeActionSets) {
        AttributeAssignAction ifHasAction = attributeActionsById.get(attributeActionSet.getIfHasAttrAssignActionId());
        AttributeAssignAction thenHasAction = attributeActionsById.get(attributeActionSet.getThenHasAttrAssignActionId());
        attributeActionSetMultiKeyNames.add(new MultiKey(ifHasAction.getName(), thenHasAction.getName()));
      }      

      assertEquals(3, attributeActionSets.size());
      assertTrue(attributeActionSetMultiKeyNames.contains(new MultiKey("a:a", "a:b:b")));
      assertTrue(attributeActionSetMultiKeyNames.contains(new MultiKey("a:a", "a:c:c")));
      assertTrue(attributeActionSetMultiKeyNames.contains(new MultiKey("a:b:b", "a:b:d:d")));
      
      assertEquals(9, hib3GrouperLoaderLog.getTotalCount().intValue());
      assertEquals(0, hib3GrouperLoaderLog.getInsertCount().intValue());
      assertEquals(0, hib3GrouperLoaderLog.getUpdateCount().intValue());
      assertEquals(0, hib3GrouperLoaderLog.getDeleteCount().intValue());
      
  
      //#########################################
      //## Add one, delete one (update if applicable)
      
      HibernateSession.byObjectStatic().delete(aToC);
      TestgrouperLoader bToE = new TestgrouperLoader("a:b:b", "a:b:e:e", null);
      HibernateSession.byObjectStatic().saveOrUpdate(bToE);
    
      attributeDefNameA.setGroupDescription("new description");
      HibernateSession.byObjectStatic().saveOrUpdate(attributeDefNameA);
      
      HibernateSession.byObjectStatic().delete(attributeDefNameF);
      TestgrouperLoaderGroups attributeDefNameG = new TestgrouperLoaderGroups("a:g:g", 
          "theA:theG:theG", "This is the g attributeDefName");
      HibernateSession.byObjectStatic().saveOrUpdate(attributeDefNameG);
      
      hib3GrouperLoaderLog = GrouperLoader._internal_runJobOnceForAttributeDef(this.grouperSession, orgsAttributeDef);
  
      //its cached in the delegate, so get another
      orgsAttributeDef = AttributeDefFinder.findById(orgsAttributeDef.getUuid(), true);
      
      //now we should have 7 orgs and 3 relationships
      attributeActionsList = new ArrayList<AttributeAssignAction>(orgsAttributeDef.getAttributeDefActionDelegate().allowedActions());
      
      attributeActionsById = new HashMap<String, AttributeAssignAction>();
      for (AttributeAssignAction attributeAction : attributeActionsList) {
        attributeActionsById.put(attributeAction.getId(), attributeAction);
      }
      
      assertEquals(6, attributeActionsList.size());
      assertEquals("a:a", attributeActionsList.get(0).getName());
      assertEquals("a:b:b", attributeActionsList.get(1).getName());
      assertEquals("a:b:d:d", attributeActionsList.get(2).getName());
      assertEquals("a:b:e:e", attributeActionsList.get(3).getName());
      assertEquals("a:c:c", attributeActionsList.get(4).getName());
      assertEquals("a:g:g", attributeActionsList.get(5).getName());
  
      
      attributeActionSets = GrouperDAOFactory.getFactory()
        .getAttributeAssignActionSet().findByDepthOneForAttributeDef(orgsAttributeDef.getId());
      
      attributeActionSetMultiKeyNames = new HashSet<MultiKey>();
      
      for (AttributeAssignActionSet attributeActionSet : attributeActionSets) {
        AttributeAssignAction ifHasAction = attributeActionsById.get(attributeActionSet.getIfHasAttrAssignActionId());
        AttributeAssignAction thenHasAction = attributeActionsById.get(attributeActionSet.getThenHasAttrAssignActionId());
        attributeActionSetMultiKeyNames.add(new MultiKey(ifHasAction.getName(), thenHasAction.getName()));
      }      
      
      assertEquals(3, attributeActionSets.size());
      assertTrue(attributeActionSetMultiKeyNames.contains(new MultiKey("a:a", "a:b:b")));
      assertTrue(attributeActionSetMultiKeyNames.contains(new MultiKey("a:b:b", "a:b:e:e")));
      assertTrue(attributeActionSetMultiKeyNames.contains(new MultiKey("a:b:b", "a:b:d:d")));
      
      //this is 9 since it doesnt count existing values...
      assertEquals(9, hib3GrouperLoaderLog.getTotalCount().intValue());
      assertEquals(2, hib3GrouperLoaderLog.getInsertCount().intValue());
      assertEquals(0, hib3GrouperLoaderLog.getUpdateCount().intValue());
      assertEquals(2, hib3GrouperLoaderLog.getDeleteCount().intValue());
  
  
    
    }

  /**
   * test the loader
   * @throws Exception 
   */
  public void testLoaderMultipleSubjectIdentifiers() throws Exception {

    try {
      SubjectConfig.retrieveConfig().propertiesOverrideMap().put("subjectApi.source.jdbc.search.searchSubjectByIdentifier.param.sql.value", SubjectConfig.retrieveConfig().propertyValueString("subjectApi.source.jdbc.search.searchSubjectByIdentifier.param.sql.value").replace("a.name='loginid'", "a.name in ('loginid', 'name', 'description')"));
      SubjectConfig.retrieveConfig().propertiesOverrideMap().put("subjectApi.source.jdbc.param.subjectIdentifierAttribute1.value", "lfname");
      SubjectConfig.retrieveConfig().propertiesOverrideMap().put("subjectApi.source.jdbc.param.subjectIdentifierAttribute2.value", "description");
      SubjectConfig.retrieveConfig().propertiesOverrideMap().put("subjectApi.source.jdbc.param.identifierAttributes.value", "LOGINID, LFNAME, DESCRIPTION");
      ExpirableCache.clearAll();
      SourceManager.getInstance().reloadSource("jdbc");
      SourceManager.getInstance().loadSource(SubjectConfig.retrieveConfig().retrieveSourceConfigs().get("jdbc"));
      
      List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
      
      TestgrouperLoader subj0 = new TestgrouperLoader("id.test.subject.0", null, null);
      testDataList.add(subj0);
      TestgrouperLoader subj1 = new TestgrouperLoader("name.test.subject.1", null, null);
      testDataList.add(subj1);
      TestgrouperLoader subj2 = new TestgrouperLoader("description.test.subject.2", null, null);
      testDataList.add(subj2);
    
      HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
    
      //lets add a group which will load these
      Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
          "loader:owner",null, null, null, true);
      loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
      loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
          "select col1 as SUBJECT_IDENTIFIER from testgrouper_loader");
      
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
      
      assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
      assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
      assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
          
      HibernateSession.byObjectStatic().delete(subj2);
      
      TestgrouperLoader subj3 = new TestgrouperLoader("description.test.subject.3", null, null);
      HibernateSession.byObjectStatic().save(subj3);
      
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

      assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
      assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
      assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
      assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ3));
    
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

      assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
      assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
      assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
      assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ3));
    } finally {
      SubjectConfig.retrieveConfig().propertiesOverrideMap().clear();
      SourceManager.getInstance().internal_removeSource("jdbc");
      SourceManager.getInstance().reloadSource("jdbc");
      SourceManager.getInstance().loadSource(SubjectConfig.retrieveConfig().retrieveSourceConfigs().get("jdbc"));
    }
  }
  
  /**
   * test the loader
   * @throws Exception 
   */
  public void testLoaderSubjectIdentifier() throws Exception {
    
    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    
    TestgrouperLoader subj0 = new TestgrouperLoader("id.test.subject.0", null, null);
    testDataList.add(subj0);
    TestgrouperLoader subj1 = new TestgrouperLoader("id.test.subject.1", null, null);
    testDataList.add(subj1);
    TestgrouperLoader subj2 = new TestgrouperLoader("id.test.subject.2", null, null);
    testDataList.add(subj2);
  
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
  
    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as SUBJECT_IDENTIFIER from testgrouper_loader");
    
    System.out.println(GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup));
    System.out.println(GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup));
    
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
  
  }

  /**
   * loader job should abort when it is trying to remove more number of members than
   * configured in the loader.failsafe.maxPercentRemove and also when the group size is more than
   *  loader.failsafe.minGroupSize
   * @throws Exception 
   */
  @SuppressWarnings("deprecation")
  public void testLoaderShouldAbortWithoutChangingMemberships() throws Exception {
    
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.failsafe.use", "true");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.failsafe.minGroupSize", "8");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.failsafe.maxPercentRemove", "20");
    

    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
  
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
  
    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as SUBJECT_IDENTIFIER from testgrouper_loader");
    
    loaderGroup.addMember(SubjectTestHelper.SUBJ0);
    loaderGroup.addMember(SubjectTestHelper.SUBJ1);
    loaderGroup.addMember(SubjectTestHelper.SUBJ2);
    loaderGroup.addMember(SubjectTestHelper.SUBJ3);
    loaderGroup.addMember(SubjectTestHelper.SUBJ4);
    loaderGroup.addMember(SubjectTestHelper.SUBJ5);
    loaderGroup.addMember(SubjectTestHelper.SUBJ6);
    loaderGroup.addMember(SubjectTestHelper.SUBJ7);
    loaderGroup.addMember(SubjectTestHelper.SUBJ8);
    loaderGroup.addMember(SubjectTestHelper.SUBJ9);
    
    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
      fail();
    }
    catch(RuntimeException e) {
    }
    // Loader failed and group still has all the subjects.
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ7));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ8));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ9));
    
  }
  
  /**
   * loader job should abort when it is trying to remove more number of members than
   * configured in the loader.failsafe.maxPercentRemove and also when the group size is more than
   *  loader.failsafe.minGroupSize
   * @throws Exception 
   */
  @SuppressWarnings("deprecation")
  public void testLoaderShouldAbortWithoutChangingMembershipsMinGroupNumberOfMembersRemove() throws Exception {
    
    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    for (int i=0;i<10;i++) {
      TestgrouperLoader subj = new TestgrouperLoader("test.subject." + i, null, null);
      testDataList.add(subj);
    }

    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
  
    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as SUBJECT_ID from testgrouper_loader where col1 in ('test.subject.0', 'test.subject.1')");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_FAILSAFE_USE, "T");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_GROUP_SIZE, "6");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_GROUP_PERCENT_REMOVE, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_GROUP_NUMBER_OF_MEMBERS, "8");
    
    loaderGroup.addMember(SubjectTestHelper.SUBJ0);
    loaderGroup.addMember(SubjectTestHelper.SUBJ1);
    loaderGroup.addMember(SubjectTestHelper.SUBJ2);
    loaderGroup.addMember(SubjectTestHelper.SUBJ3);
    loaderGroup.addMember(SubjectTestHelper.SUBJ4);
    loaderGroup.addMember(SubjectTestHelper.SUBJ5);
    loaderGroup.addMember(SubjectTestHelper.SUBJ6);
    loaderGroup.addMember(SubjectTestHelper.SUBJ7);
    loaderGroup.addMember(SubjectTestHelper.SUBJ8);
    loaderGroup.addMember(SubjectTestHelper.SUBJ9);
    
    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
      fail();
    }
    catch(RuntimeException e) {
    }
    // Loader failed and group still has all the subjects.
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ7));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ8));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ9));

    String jobName = "SQL_SIMPLE__" + loaderGroup.getName() + "__" + loaderGroup.getId();
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);

    assertEquals("ERROR_FAILSAFE", hib3GrouperLoaderLog.getStatus());
    
    GrouperUtil.sleep(1000);
    
    assertFalse(GrouperFailsafe.isApproved(jobName));
    GrouperFailsafe.assignApproveNextRun(jobName);
    assertTrue(GrouperFailsafe.isApproved(jobName));
    
    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    }
    catch(RuntimeException e) {
      fail();
    }
    
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    
    // Loader failed and group still has all the subjects.
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ7));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ8));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ9));

    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());
    assertFalse(GrouperFailsafe.isApproved(jobName));

  }
  
  /**
   * loader job should abort when it is trying to remove more number of members than
   * configured in the loader.failsafe.maxPercentRemove and also when the group size is more than
   *  loader.failsafe.minGroupSize
   * @throws Exception 
   */
  @SuppressWarnings("deprecation")
  public void testLoaderShouldAbortWithoutChangingMembershipsMaxPercentRemove() throws Exception {
    
    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    for (int i=0;i<10;i++) {
      TestgrouperLoader subj = new TestgrouperLoader("test.subject." + i, null, null);
      testDataList.add(subj);
    }

    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
  
    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as SUBJECT_ID from testgrouper_loader where col1 in ('test.subject.0', 'test.subject.1')");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_FAILSAFE_USE, "T");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_GROUP_SIZE, "8");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_GROUP_PERCENT_REMOVE, "20");
    
    loaderGroup.addMember(SubjectTestHelper.SUBJ0);
    loaderGroup.addMember(SubjectTestHelper.SUBJ1);
    loaderGroup.addMember(SubjectTestHelper.SUBJ2);
    loaderGroup.addMember(SubjectTestHelper.SUBJ3);
    loaderGroup.addMember(SubjectTestHelper.SUBJ4);
    loaderGroup.addMember(SubjectTestHelper.SUBJ5);
    loaderGroup.addMember(SubjectTestHelper.SUBJ6);
    loaderGroup.addMember(SubjectTestHelper.SUBJ7);
    loaderGroup.addMember(SubjectTestHelper.SUBJ8);
    loaderGroup.addMember(SubjectTestHelper.SUBJ9);
    
    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
      fail();
    }
    catch(RuntimeException e) {
    }
    // Loader failed and group still has all the subjects.
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ7));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ8));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ9));

    String jobName = "SQL_SIMPLE__" + loaderGroup.getName() + "__" + loaderGroup.getId();
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);

    assertEquals("ERROR_FAILSAFE", hib3GrouperLoaderLog.getStatus());
    
    GrouperUtil.sleep(1000);
    
    assertFalse(GrouperFailsafe.isApproved(jobName));
    GrouperFailsafe.assignApproveNextRun(jobName);
    assertTrue(GrouperFailsafe.isApproved(jobName));
    
    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    }
    catch(RuntimeException e) {
      fail();
    }
    
    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    
    // Loader failed and group still has all the subjects.
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ7));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ8));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ9));

    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());
    assertFalse(GrouperFailsafe.isApproved(jobName));

  }
  
  
  /**
   * loader job should abort when it is trying to remove more number of members than
   * configured in the loader.failsafe.maxPercentRemove and also when the group size is more than
   *  loader.failsafe.minGroupSize
   * @throws Exception 
   */
  @SuppressWarnings("deprecation")
  public void testLoaderShouldAbortWithoutChangingMembershipsIgnoreMinGroupSize() throws Exception {
    
    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    for (int i=0;i<10;i++) {
      TestgrouperLoader subj = new TestgrouperLoader("test.subject." + i, null, null);
      testDataList.add(subj);
    }
    
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
  
    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as SUBJECT_ID from testgrouper_loader where col1 in ('test.subject.0', 'test.subject.1')");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_FAILSAFE_USE, "T");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_GROUP_SIZE, "12");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_GROUP_PERCENT_REMOVE, "20");
    
    loaderGroup.addMember(SubjectTestHelper.SUBJ0);
    loaderGroup.addMember(SubjectTestHelper.SUBJ1);
    loaderGroup.addMember(SubjectTestHelper.SUBJ2);
    loaderGroup.addMember(SubjectTestHelper.SUBJ3);
    loaderGroup.addMember(SubjectTestHelper.SUBJ4);
    loaderGroup.addMember(SubjectTestHelper.SUBJ5);
    loaderGroup.addMember(SubjectTestHelper.SUBJ6);
    loaderGroup.addMember(SubjectTestHelper.SUBJ7);
    loaderGroup.addMember(SubjectTestHelper.SUBJ8);
    loaderGroup.addMember(SubjectTestHelper.SUBJ9);
    
    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    }
    catch(RuntimeException e) {
      fail();
    }
    // Loader failed and group still has all the subjects.
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ7));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ8));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ9));

    String jobName = "SQL_SIMPLE__" + loaderGroup.getName() + "__" + loaderGroup.getId();
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);

    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());

    assertFalse(GrouperFailsafe.isApproved(jobName));
    assertFalse(GrouperFailsafe.isFailsafeIssue(jobName));


  }
  
  /**
   * loader job should empty the group due to the values set in loader.failsafe.maxPercentRemove
   * and loader.failsafe.minGroupSize
   * @throws Exception
   */
  @SuppressWarnings("deprecation")
  public void testLoaderShouldEmptyTheGroup() throws Exception {
    
    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as SUBJECT_IDENTIFIER from testgrouper_loader");
    
    loaderGroup.addMember(SubjectTestHelper.SUBJ0);
    loaderGroup.addMember(SubjectTestHelper.SUBJ1);
    loaderGroup.addMember(SubjectTestHelper.SUBJ2);
    loaderGroup.addMember(SubjectTestHelper.SUBJ3);
    loaderGroup.addMember(SubjectTestHelper.SUBJ4);
    loaderGroup.addMember(SubjectTestHelper.SUBJ5);
    loaderGroup.addMember(SubjectTestHelper.SUBJ6);
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
  
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));
    
  }
  
  /**
   * with loader.membership.applyOrder=insertsFirst, all membership adds for a group should be
   * applied (and recorded in the change log) before any deletes for that same group.
   * @throws Exception
   */
  @SuppressWarnings("deprecation")
  public void testLoaderMembershipApplyOrderInsertsFirst() throws Exception {
    runMembershipApplyOrderScenario("insertsFirst");
  }

  /**
   * with loader.membership.applyOrder=deletesFirst (the default), all membership deletes for a
   * group should be applied (and recorded in the change log) before any adds for that same group.
   * @throws Exception
   */
  @SuppressWarnings("deprecation")
  public void testLoaderMembershipApplyOrderDeletesFirst() throws Exception {
    runMembershipApplyOrderScenario("deletesFirst");
  }

  /**
   * Runs a full sync that both removes and adds members to the same group with membership
   * threads enabled, then verifies (via change log sequence numbers) that the configured
   * loader.membership.applyOrder was honored: with insertsFirst every add precedes every delete,
   * with deletesFirst every delete precedes every add.
   * @param applyOrder either "insertsFirst" or "deletesFirst"
   * @throws Exception
   */
  @SuppressWarnings("deprecation")
  private void runMembershipApplyOrderScenario(String applyOrder) throws Exception {

    //exercise the threaded apply path so the phase drain (not just inline ordering) is tested
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.use.membershipThreads", "true");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.membershipThreadPoolSize", "5");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.membership.applyOrder", applyOrder);

    //initial source: SUBJ0..SUBJ3
    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    testDataList.add(new TestgrouperLoader(SubjectTestHelper.SUBJ0_ID, null, null));
    testDataList.add(new TestgrouperLoader(SubjectTestHelper.SUBJ1_ID, null, null));
    testDataList.add(new TestgrouperLoader(SubjectTestHelper.SUBJ2_ID, null, null));
    testDataList.add(new TestgrouperLoader(SubjectTestHelper.SUBJ3_ID, null, null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null,
        "loader:owner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as SUBJECT_ID from testgrouper_loader");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    loaderGroup = GroupFinder.findByName(this.grouperSession, "loader:owner", true);
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ3));

    //flush the change log and capture the baseline sequence number (everything so far is excluded)
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    long baselineSequence = GrouperUtil.defaultIfNull(ChangeLogEntry.maxSequenceNumber(false), 0L);

    //change source: remove SUBJ0 and SUBJ1, add SUBJ4 and SUBJ5
    HibernateSession.byHqlStatic().createQuery(
        "delete from TestgrouperLoader where col1='" + SubjectTestHelper.SUBJ0_ID + "' or col1='" + SubjectTestHelper.SUBJ1_ID + "'").executeUpdate();
    List<TestgrouperLoader> newData = new ArrayList<TestgrouperLoader>();
    newData.add(new TestgrouperLoader(SubjectTestHelper.SUBJ4_ID, null, null));
    newData.add(new TestgrouperLoader(SubjectTestHelper.SUBJ5_ID, null, null));
    HibernateSession.byObjectStatic().saveOrUpdate(newData);

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    GrouperCacheUtils.clearAllCaches();

    //verify final membership is correct regardless of order
    loaderGroup = GroupFinder.findByName(this.grouperSession, "loader:owner", true);
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));

    //flush the change log for the second run so the add/delete entries get sequence numbers
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);

    //collect the add/delete membership change log entries for this group since the baseline
    List<ChangeLogEntry> entries = GrouperDAOFactory.getFactory().getChangeLogEntry().retrieveBatch(baselineSequence, 100000);
    long maxAddSeq = -1;
    long minAddSeq = Long.MAX_VALUE;
    long maxDeleteSeq = -1;
    long minDeleteSeq = Long.MAX_VALUE;
    int addCount = 0;
    int deleteCount = 0;
    for (ChangeLogEntry entry : entries) {
      if (entry.equalsCategoryAndAction(ChangeLogTypeBuiltin.MEMBERSHIP_ADD)
          && "loader:owner".equals(entry.retrieveValueForLabel(ChangeLogLabels.MEMBERSHIP_ADD.groupName.name()))) {
        long seq = entry.getSequenceNumber();
        maxAddSeq = Math.max(maxAddSeq, seq);
        minAddSeq = Math.min(minAddSeq, seq);
        addCount++;
      } else if (entry.equalsCategoryAndAction(ChangeLogTypeBuiltin.MEMBERSHIP_DELETE)
          && "loader:owner".equals(entry.retrieveValueForLabel(ChangeLogLabels.MEMBERSHIP_DELETE.groupName.name()))) {
        long seq = entry.getSequenceNumber();
        maxDeleteSeq = Math.max(maxDeleteSeq, seq);
        minDeleteSeq = Math.min(minDeleteSeq, seq);
        deleteCount++;
      }
    }

    assertEquals("expected two membership adds", 2, addCount);
    assertEquals("expected two membership deletes", 2, deleteCount);

    if ("insertsFirst".equals(applyOrder)) {
      assertTrue("with insertsFirst all adds (max seq " + maxAddSeq + ") should come before all deletes (min seq "
          + minDeleteSeq + ")", maxAddSeq < minDeleteSeq);
    } else {
      assertTrue("with deletesFirst all deletes (max seq " + maxDeleteSeq + ") should come before all adds (min seq "
          + minAddSeq + ")", maxDeleteSeq < minAddSeq);
    }
  }

  /**
   * with loader.deleteGroupsNoLongerInSource=true, a group-list loader run should apply changes in the
   * order add groups -&gt; remove memberships -&gt; add memberships -&gt; remove groups.  This verifies
   * (via change log sequence numbers) that deleting a group that is no longer in the source happens
   * AFTER memberships have been added to the groups that remain.
   * @throws Exception
   */
  @SuppressWarnings("deprecation")
  public void testLoaderDeleteGroupsNoLongerInSourceOrder() throws Exception {

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.deleteGroupsNoLongerInSource", "true");

    try {

      //initial source: group1 (SUBJ0) and group2 (SUBJ1), both defined in the group query
      List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
      testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ0_ID, null));
      testDataList.add(new TestgrouperLoader("loader:group2", SubjectTestHelper.SUBJ1_ID, null));
      testDataList.add(new TestgrouperLoaderGroups("loader:group1", "loader:group1", null));
      testDataList.add(new TestgrouperLoaderGroups("loader:group2", "loader:group2", null));
      HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

      Group loaderGroup = Group.saveGroup(this.grouperSession, null, null,
          "loader:owner", null, null, null, true);
      loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
      loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_TYPE, "SQL_GROUP_LIST");
      loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_DB_NAME, "grouper");
      loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
          "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
      loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
          "select group_name, group_display_name, group_description from testgrouper_loader_groups");
      loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, "CRON");
      loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUARTZ_CRON, "0 0 4 * * ?");

      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

      //both groups exist with their members after the first run
      Group group1 = GroupFinder.findByName(this.grouperSession, "loader:group1", true);
      Group group2 = GroupFinder.findByName(this.grouperSession, "loader:group2", true);
      assertTrue(group1.hasMember(SubjectTestHelper.SUBJ0));
      assertTrue(group2.hasMember(SubjectTestHelper.SUBJ1));

      //flush the change log and capture the baseline sequence number (first run excluded)
      GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
      long baselineSequence = GrouperUtil.defaultIfNull(ChangeLogEntry.maxSequenceNumber(false), 0L);

      //change source: drop group2 entirely (from both queries) and add SUBJ2 to group1
      HibernateSession.byHqlStatic().createQuery(
          "delete from TestgrouperLoader where col1='loader:group2'").executeUpdate();
      HibernateSession.byHqlStatic().createQuery(
          "delete from TestgrouperLoaderGroups where groupName='loader:group2'").executeUpdate();
      HibernateSession.byObjectStatic().saveOrUpdate(
          new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ2_ID, null));

      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

      GrouperCacheUtils.clearAllCaches();

      //verify final state: group2 deleted, group1 has SUBJ0 and SUBJ2
      group1 = GroupFinder.findByName(this.grouperSession, "loader:group1", true);
      assertTrue(group1.hasMember(SubjectTestHelper.SUBJ0));
      assertTrue(group1.hasMember(SubjectTestHelper.SUBJ2));
      assertNull(GroupFinder.findByName(this.grouperSession, "loader:group2", false));

      //flush the change log for the second run so the add/delete entries get sequence numbers
      GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);

      //the membership add to group1 must be recorded before the group2 delete (remove groups last)
      List<ChangeLogEntry> entries = GrouperDAOFactory.getFactory().getChangeLogEntry().retrieveBatch(baselineSequence, 100000);
      long maxGroup1AddSeq = -1;
      long group2DeleteSeq = -1;
      int group1AddCount = 0;
      int group2DeleteCount = 0;
      for (ChangeLogEntry entry : entries) {
        if (entry.equalsCategoryAndAction(ChangeLogTypeBuiltin.MEMBERSHIP_ADD)
            && "loader:group1".equals(entry.retrieveValueForLabel(ChangeLogLabels.MEMBERSHIP_ADD.groupName.name()))) {
          maxGroup1AddSeq = Math.max(maxGroup1AddSeq, entry.getSequenceNumber());
          group1AddCount++;
        } else if (entry.equalsCategoryAndAction(ChangeLogTypeBuiltin.GROUP_DELETE)
            && "loader:group2".equals(entry.retrieveValueForLabel(ChangeLogLabels.GROUP_DELETE.name.name()))) {
          group2DeleteSeq = entry.getSequenceNumber();
          group2DeleteCount++;
        }
      }

      assertEquals("expected one membership add to loader:group1", 1, group1AddCount);
      assertEquals("expected loader:group2 to be deleted once", 1, group2DeleteCount);
      assertTrue("the membership add to loader:group1 (seq " + maxGroup1AddSeq
          + ") should be recorded before the delete of loader:group2 (seq " + group2DeleteSeq + ")",
          maxGroup1AddSeq < group2DeleteSeq);

    } finally {
      GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().remove("loader.deleteGroupsNoLongerInSource");
    }
  }
  
  
  /**
   * GRP-7538: the group-count failsafe must detect an empty source even when the populated groups
   * matching the groups-like string have no loader metadata.
   * @throws Exception
   */
  public void testLoaderGroupsLikeFailsafeWithoutLoaderMetadata() throws Exception {
    checkLoaderGroupsLikeFailsafeWithoutLoaderMetadata(true);
  }

  /**
   * GRP-7538: partial source loss must also count groups without loader metadata.
   * @throws Exception
   */
  public void testLoaderGroupsLikeFailsafePartialSourceWithoutLoaderMetadata() throws Exception {
    checkLoaderGroupsLikeFailsafeWithoutLoaderMetadata(false);
  }

  @SuppressWarnings("deprecation")
  private void checkLoaderGroupsLikeFailsafeWithoutLoaderMetadata(boolean emptySource) throws Exception {
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("grouperLoader.updateLoaderMetadataAttributes", "false");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.failsafe.sendEmail", "false");

    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    testDataList.add(new TestgrouperLoader("test:loaderFailsafe:group0", SubjectTestHelper.SUBJ0_ID, null));
    testDataList.add(new TestgrouperLoader("test:loaderFailsafe:group1", SubjectTestHelper.SUBJ1_ID, null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null,
        "test:loaderFailsafeOwner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_TYPE, "SQL_GROUP_LIST");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_DB_NAME, "grouper");
    String membershipQuery = "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader";
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, membershipQuery);
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "test:loaderFailsafe:%");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, "CRON");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUARTZ_CRON, "0 0 4 * * ?");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_FAILSAFE_USE, "T");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_OVERALL_PERCENT_GROUPS_REMOVE, "30");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_MANAGED_GROUPS, "-1");

    // Isolate the group-count failsafe so membership-based checks cannot mask the issue.
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_GROUP_PERCENT_REMOVE, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_OVERALL_PERCENT_MEMBERSHIPS_REMOVE, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_GROUP_SIZE, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_OVERALL_NUMBER_OF_MEMBERS, "-1");

    String jobName = "SQL_GROUP_LIST__" + loaderGroup.getName() + "__" + loaderGroup.getId();
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    Hib3GrouperLoaderLog initialLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertNotNull(initialLog);
    assertEquals("SUCCESS", initialLog.getStatus());

    Group group0 = GroupFinder.findByName(this.grouperSession, "test:loaderFailsafe:group0", true);
    Group group1 = GroupFinder.findByName(this.grouperSession, "test:loaderFailsafe:group1", true);
    assertEquals(1, group0.getImmediateMembers().size());
    assertEquals(1, group1.getImmediateMembers().size());
    assertTrue(group0.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1.hasMember(SubjectTestHelper.SUBJ1));
    assertNull(loaderMetadataGroupIdForGroup(group0));
    assertNull(loaderMetadataGroupIdForGroup(group1));
    assertFalse(GrouperFailsafe.isApproved(jobName));

    // An already-empty group must not dilute the percentage of populated groups disappearing.
    Group emptyGroup = new GroupSave(this.grouperSession).assignName("test:loaderFailsafe:empty").save();
    assertEquals(0, emptyGroup.getImmediateMembers().size());

    String sourceLossQuery = membershipQuery
        + (emptySource ? " where 1 = 0" : " where col1 = 'test:loaderFailsafe:group0'");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, sourceLossQuery);
    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    } catch (RuntimeException e) {
      // Verify the persisted status below so an unrelated loader error cannot satisfy the test.
    }

    Hib3GrouperLoaderLog sourceLossLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertNotNull(sourceLossLog);
    assertFalse("The source-loss run must create a new loader log", initialLog.getId().equals(sourceLossLog.getId()));

    GrouperCacheUtils.clearAllCaches();
    group0 = GroupFinder.findByName(this.grouperSession, "test:loaderFailsafe:group0", true);
    group1 = GroupFinder.findByName(this.grouperSession, "test:loaderFailsafe:group1", true);
    assertEquals(1, group0.getImmediateMembers().size());
    assertEquals(1, group1.getImmediateMembers().size());
    assertTrue(group0.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1.hasMember(SubjectTestHelper.SUBJ1));

    assertEquals("Source loss must trigger the group-count failsafe without loader metadata",
        "ERROR_FAILSAFE", sourceLossLog.getStatus());
    assertTrue(sourceLossLog.getJobMessage().contains("Can't clear out " + (emptySource ? 2 : 1)
        + " groups (totalManagedGroupsWithMembersCount: 2)"));
    assertTrue(GrouperFailsafe.isFailsafeIssue(jobName));

    // Approval bypasses the failsafe, not the metadata ownership protection.
    GrouperFailsafe.assignApproveNextRun(jobName);
    assertTrue(GrouperFailsafe.isApproved(jobName));
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    Hib3GrouperLoaderLog approvedLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertNotNull(approvedLog);
    assertEquals("SUCCESS", approvedLog.getStatus());
    assertEquals(0, approvedLog.getDeleteCount().intValue());
    assertFalse(GrouperFailsafe.isApproved(jobName));
    assertFalse(GrouperFailsafe.isFailsafeIssue(jobName));

    GrouperCacheUtils.clearAllCaches();
    group0 = GroupFinder.findByName(this.grouperSession, "test:loaderFailsafe:group0", true);
    group1 = GroupFinder.findByName(this.grouperSession, "test:loaderFailsafe:group1", true);
    assertTrue(group0.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1.hasMember(SubjectTestHelper.SUBJ1));
    assertEquals(1, group0.getImmediateMembers().size());
    assertEquals(1, group1.getImmediateMembers().size());
    assertNotNull(GroupFinder.findByName(this.grouperSession, emptyGroup.getName(), false));

    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_FAILSAFE_USE, "F");
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    Hib3GrouperLoaderLog disabledLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertNotNull(disabledLog);
    assertEquals("SUCCESS", disabledLog.getStatus());
    assertEquals(0, disabledLog.getDeleteCount().intValue());

    GrouperCacheUtils.clearAllCaches();
    group0 = GroupFinder.findByName(this.grouperSession, "test:loaderFailsafe:group0", true);
    group1 = GroupFinder.findByName(this.grouperSession, "test:loaderFailsafe:group1", true);
    assertTrue(group0.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1.hasMember(SubjectTestHelper.SUBJ1));
    assertEquals(1, group0.getImmediateMembers().size());
    assertEquals(1, group1.getImmediateMembers().size());
    assertNull(loaderMetadataGroupIdForGroup(group0));
    assertNull(loaderMetadataGroupIdForGroup(group1));
    assertNotNull(GroupFinder.findByName(this.grouperSession, emptyGroup.getName(), false));
  }

  /**
   * GRP-7073: a SQL_GROUP_LIST loader with a grouperLoaderGroupsLike string should only delete groups
   * that carry this loader's metadata (grouperLoaderMetadataGroupId = this loader group and
   * grouperLoaderMetadataLoaded=true).  A group whose name matches the like pattern but that this loader
   * never created must be left alone (protected from deletion), and the run must report
   * "Skipped 1 group(s) matching the groups like pattern that do not have loader metadata for this loader."
   * This covers the delete, skip, and report cases in a single run.
   * @throws Exception
   */
  @SuppressWarnings("deprecation")
  public void testLoaderGroupsLikeDeletesOnlyGroupsWithLoaderMetadata() throws Exception {

    //initial source: grp1 (with a member) and grp2 (from the group query only), both under the like pattern
    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("test:loaderSmoke:grp1", SubjectTestHelper.SUBJ0_ID, null));
    testDataList.add(new TestgrouperLoaderGroups("test:loaderSmoke:grp1", "test:loaderSmoke:grp1", null));
    testDataList.add(new TestgrouperLoaderGroups("test:loaderSmoke:grp2", "test:loaderSmoke:grp2", null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "test:testGroup2", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_TYPE, "SQL_GROUP_LIST");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_DB_NAME, "grouper");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description from testgrouper_loader_groups");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "test:loaderSmoke:%");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, "CRON");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUARTZ_CRON, "0 0 4 * * ?");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    //both loader groups exist after the first run, stamped with this loader's metadata
    Group grp1 = GroupFinder.findByName(this.grouperSession, "test:loaderSmoke:grp1", true);
    Group grp2 = GroupFinder.findByName(this.grouperSession, "test:loaderSmoke:grp2", true);
    assertTrue(grp1.hasMember(SubjectTestHelper.SUBJ0));
    assertEquals(loaderGroup.getId(), loaderMetadataGroupIdForGroup(grp1));
    assertEquals(loaderGroup.getId(), loaderMetadataGroupIdForGroup(grp2));

    //hand-create an unmanaged group which matches the like pattern but has no loader metadata
    Group manualGroup = Group.saveGroup(this.grouperSession, null, null, "test:loaderSmoke:manual", null, null, null, true);
    manualGroup.addMember(SubjectTestHelper.SUBJ1);
    assertNull(loaderMetadataGroupIdForGroup(manualGroup));

    //drop grp2 from both queries (it is no longer in the source)
    HibernateSession.byHqlStatic().createQuery(
        "delete from TestgrouperLoaderGroups where groupName='test:loaderSmoke:grp2'").executeUpdate();

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    GrouperCacheUtils.clearAllCaches();

    //grp2 was owned by this loader and removed from the source, so it is deleted
    assertNull(GroupFinder.findByName(this.grouperSession, "test:loaderSmoke:grp2", false));

    //grp1 is still in the source, so it survives with its member
    grp1 = GroupFinder.findByName(this.grouperSession, "test:loaderSmoke:grp1", true);
    assertTrue(grp1.hasMember(SubjectTestHelper.SUBJ0));

    //the manual (unmanaged) group matches the pattern but has no loader metadata, so it is protected
    manualGroup = GroupFinder.findByName(this.grouperSession, "test:loaderSmoke:manual", true);
    assertTrue(manualGroup.hasMember(SubjectTestHelper.SUBJ1));

    //and the run reports exactly one skipped group (guards against a false positive)
    String jobName = "SQL_GROUP_LIST__" + loaderGroup.getName() + "__" + loaderGroup.getId();
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    String jobMessage = hib3GrouperLoaderLog.getJobMessage();
    assertNotNull(jobMessage);
    assertTrue("job message should report exactly one skipped unmanaged group but was: " + jobMessage,
        jobMessage.contains("Skipped 1 group(s) matching the groups like pattern that do not have loader metadata for this loader."));
    assertTrue("job message should list the skipped group name but was: " + jobMessage,
        jobMessage.contains("test:loaderSmoke:manual"));
  }


  /**
   * GRP-7073: when a grouperLoaderGroupsLike loader deletes a group it owns and there are no unmanaged
   * groups matching the pattern, the run must NOT report the "... do not have loader metadata for this
   * loader" message.  This guards against the false-positive skip message from the ticket.
   * @throws Exception
   */
  @SuppressWarnings("deprecation")
  public void testLoaderGroupsLikeNoUnmanagedGroupsNoSkipMessage() throws Exception {

    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("test:loaderSmoke:grp1", SubjectTestHelper.SUBJ0_ID, null));
    testDataList.add(new TestgrouperLoaderGroups("test:loaderSmoke:grp1", "test:loaderSmoke:grp1", null));
    testDataList.add(new TestgrouperLoaderGroups("test:loaderSmoke:grp2", "test:loaderSmoke:grp2", null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "test:testGroup2", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_TYPE, "SQL_GROUP_LIST");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_DB_NAME, "grouper");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description from testgrouper_loader_groups");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "test:loaderSmoke:%");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, "CRON");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUARTZ_CRON, "0 0 4 * * ?");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    assertNotNull(GroupFinder.findByName(this.grouperSession, "test:loaderSmoke:grp1", false));
    assertNotNull(GroupFinder.findByName(this.grouperSession, "test:loaderSmoke:grp2", false));

    //drop grp2 from both queries (no unmanaged group matches the pattern)
    HibernateSession.byHqlStatic().createQuery(
        "delete from TestgrouperLoaderGroups where groupName='test:loaderSmoke:grp2'").executeUpdate();

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    GrouperCacheUtils.clearAllCaches();

    //grp2 (loader-owned, removed from source) is deleted, grp1 survives
    assertNull(GroupFinder.findByName(this.grouperSession, "test:loaderSmoke:grp2", false));
    assertNotNull(GroupFinder.findByName(this.grouperSession, "test:loaderSmoke:grp1", false));

    //there was no unmanaged group matching the pattern, so there must be no "skipped" report
    String jobName = "SQL_GROUP_LIST__" + loaderGroup.getName() + "__" + loaderGroup.getId();
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    String jobMessage = hib3GrouperLoaderLog.getJobMessage();
    if (jobMessage != null) {
      assertFalse("job message should not report any skipped groups but was: " + jobMessage,
          jobMessage.contains("do not have loader metadata for this loader"));
    }
  }


  /**
   * GRP-7073: the common (~90%) happy path for a grouperLoaderGroupsLike loader: the folder contains only
   * groups loaded by this loader, the like string is correct, and nothing is out of the ordinary.  Every
   * matching group is loader-managed, so the run must succeed with no error, sync memberships correctly,
   * delete nothing, and NOT report any skipped groups.  A second unchanged run must stay in that same
   * clean steady state.
   * @throws Exception
   */
  @SuppressWarnings("deprecation")
  public void testLoaderGroupsLikeHappyPathAllLoadedGroupsSuccess() throws Exception {

    //folder will contain only loader-managed groups, all present in the source
    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("test:loaderSmoke:grp1", SubjectTestHelper.SUBJ0_ID, null));
    testDataList.add(new TestgrouperLoader("test:loaderSmoke:grp1", SubjectTestHelper.SUBJ1_ID, null));
    testDataList.add(new TestgrouperLoader("test:loaderSmoke:grp2", SubjectTestHelper.SUBJ2_ID, null));
    testDataList.add(new TestgrouperLoaderGroups("test:loaderSmoke:grp1", "test:loaderSmoke:grp1", null));
    testDataList.add(new TestgrouperLoaderGroups("test:loaderSmoke:grp2", "test:loaderSmoke:grp2", null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "test:testGroup2", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_TYPE, "SQL_GROUP_LIST");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_DB_NAME, "grouper");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description from testgrouper_loader_groups");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "test:loaderSmoke:%");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, "CRON");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUARTZ_CRON, "0 0 4 * * ?");

    String jobName = "SQL_GROUP_LIST__" + loaderGroup.getName() + "__" + loaderGroup.getId();

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    //both groups created with the correct memberships
    Group grp1 = GroupFinder.findByName(this.grouperSession, "test:loaderSmoke:grp1", true);
    Group grp2 = GroupFinder.findByName(this.grouperSession, "test:loaderSmoke:grp2", true);
    assertTrue(grp1.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(grp1.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(grp2.hasMember(SubjectTestHelper.SUBJ2));

    //the run succeeded with no error and skipped nothing
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());
    String jobMessage = hib3GrouperLoaderLog.getJobMessage();
    if (jobMessage != null) {
      assertFalse("job message should not report any skipped groups but was: " + jobMessage,
          jobMessage.contains("do not have loader metadata for this loader"));
    }

    //second, unchanged run: still clean steady state, nothing deleted or skipped, still SUCCESS
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    GrouperCacheUtils.clearAllCaches();

    grp1 = GroupFinder.findByName(this.grouperSession, "test:loaderSmoke:grp1", true);
    grp2 = GroupFinder.findByName(this.grouperSession, "test:loaderSmoke:grp2", true);
    assertTrue(grp1.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(grp1.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(grp2.hasMember(SubjectTestHelper.SUBJ2));

    hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    assertEquals("SUCCESS", hib3GrouperLoaderLog.getStatus());
    jobMessage = hib3GrouperLoaderLog.getJobMessage();
    if (jobMessage != null) {
      assertFalse("job message should not report any skipped groups but was: " + jobMessage,
          jobMessage.contains("do not have loader metadata for this loader"));
    }
  }


  /**
   * GRP-7073: an empty group that is defined only in the group query (so it carries this loader's
   * metadata but has no members, and therefore is not in the membership query) is a legitimate
   * loader-managed group.  It must NOT be counted or reported as a skipped "group ... that do not have
   * loader metadata for this loader", because it is still in the group query and does carry this loader's
   * metadata.
   *
   * NOTE: this is expected to FAIL against the current code, which counts every like-matching group that
   * is not in the membership query and is not a delete candidate (including empty group-query groups that
   * DO have metadata) toward the "skipped for no loader metadata" count.
   * @throws Exception
   */
  @SuppressWarnings("deprecation")
  public void testLoaderGroupsLikeEmptyGroupInGroupQueryNotCountedAsSkipped() throws Exception {

    //grp1 has a member; grp2 is defined only via the group query and stays empty
    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("test:loaderSmoke:grp1", SubjectTestHelper.SUBJ0_ID, null));
    testDataList.add(new TestgrouperLoaderGroups("test:loaderSmoke:grp1", "test:loaderSmoke:grp1", null));
    testDataList.add(new TestgrouperLoaderGroups("test:loaderSmoke:grp2", "test:loaderSmoke:grp2", null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "test:testGroup2", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_TYPE, "SQL_GROUP_LIST");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_DB_NAME, "grouper");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description from testgrouper_loader_groups");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "test:loaderSmoke:%");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, "CRON");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUARTZ_CRON, "0 0 4 * * ?");

    String jobName = "SQL_GROUP_LIST__" + loaderGroup.getName() + "__" + loaderGroup.getId();

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    //grp2 was created empty and carries this loader's metadata
    Group grp2 = GroupFinder.findByName(this.grouperSession, "test:loaderSmoke:grp2", true);
    assertEquals(0, grp2.getImmediateMembers().size());
    assertEquals(loaderGroup.getId(), loaderMetadataGroupIdForGroup(grp2));

    //second, unchanged run: grp2 is still empty and still in the group query, so it must not be treated as
    //an unmanaged group and must not be reported as skipped for missing loader metadata
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    GrouperCacheUtils.clearAllCaches();

    assertNotNull(GroupFinder.findByName(this.grouperSession, "test:loaderSmoke:grp1", false));
    grp2 = GroupFinder.findByName(this.grouperSession, "test:loaderSmoke:grp2", true);
    assertEquals(0, grp2.getImmediateMembers().size());

    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog(jobName);
    String jobMessage = hib3GrouperLoaderLog.getJobMessage();
    if (jobMessage != null) {
      assertFalse("an empty group-query group has loader metadata and must not be reported as skipped, but was: "
          + jobMessage, jobMessage.contains("do not have loader metadata for this loader"));
    }
  }


  /**
   * GRP-7074: setting the per-loader grouperLoaderDeletePreviouslyManagedGroups attribute to true on a
   * SQL_GROUP_LIST loader (with no groups like string) should delete groups previously managed by this
   * loader once they are no longer in the source.
   * @throws Exception
   */
  @SuppressWarnings("deprecation")
  public void testLoaderDeletePreviouslyManagedGroupsAttributeDeletesGroup() throws Exception {

    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ0_ID, null));
    testDataList.add(new TestgrouperLoader("loader:group2", SubjectTestHelper.SUBJ1_ID, null));
    testDataList.add(new TestgrouperLoaderGroups("loader:group1", "loader:group1", null));
    testDataList.add(new TestgrouperLoaderGroups("loader:group2", "loader:group2", null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:owner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_TYPE, "SQL_GROUP_LIST");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_DB_NAME, "grouper");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description from testgrouper_loader_groups");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_DELETE_PREVIOUSLY_MANAGED_GROUPS, "true");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, "CRON");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUARTZ_CRON, "0 0 4 * * ?");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    Group group1 = GroupFinder.findByName(this.grouperSession, "loader:group1", true);
    Group group2 = GroupFinder.findByName(this.grouperSession, "loader:group2", true);
    assertTrue(group1.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group2.hasMember(SubjectTestHelper.SUBJ1));

    //drop group2 from both queries
    HibernateSession.byHqlStatic().createQuery(
        "delete from TestgrouperLoader where col1='loader:group2'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery(
        "delete from TestgrouperLoaderGroups where groupName='loader:group2'").executeUpdate();

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    GrouperCacheUtils.clearAllCaches();

    //group2 is deleted because it was previously managed by this loader and is no longer in the source
    assertNull(GroupFinder.findByName(this.grouperSession, "loader:group2", false));
    //group1 is still in the source, so it survives with its member
    group1 = GroupFinder.findByName(this.grouperSession, "loader:group1", true);
    assertTrue(group1.hasMember(SubjectTestHelper.SUBJ0));
  }


  /**
   * a previously managed group which cannot be deleted since it is a member of another group: the subjob log is a
   * warning, and the job message (which the daemon logs screen shows) has the reason
   * @throws Exception
   */
  @SuppressWarnings("deprecation")
  public void testLoaderDeletePreviouslyManagedGroupsInUseReasonInJobMessage() throws Exception {

    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ0_ID, null));
    testDataList.add(new TestgrouperLoader("loader:group2", SubjectTestHelper.SUBJ1_ID, null));
    testDataList.add(new TestgrouperLoaderGroups("loader:group1", "loader:group1", null));
    testDataList.add(new TestgrouperLoaderGroups("loader:group2", "loader:group2", null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:owner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_TYPE, "SQL_GROUP_LIST");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_DB_NAME, "grouper");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description from testgrouper_loader_groups");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_DELETE_PREVIOUSLY_MANAGED_GROUPS, "true");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, "CRON");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUARTZ_CRON, "0 0 4 * * ?");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    //group2 is used in another group
    Group group2 = GroupFinder.findByName(this.grouperSession, "loader:group2", true);
    Group usesGroup2 = Group.saveGroup(this.grouperSession, null, null, "loader:usesGroup2", null, null, null, true);
    usesGroup2.addMember(group2.toSubject());

    //drop group2 from both queries
    HibernateSession.byHqlStatic().createQuery(
        "delete from TestgrouperLoader where col1='loader:group2'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery(
        "delete from TestgrouperLoaderGroups where groupName='loader:group2'").executeUpdate();

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    GrouperCacheUtils.clearAllCaches();

    assertNotNull(GroupFinder.findByName(this.grouperSession, "loader:group2", false));

    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog("subjobFor_loader:group2");
    String jobMessage = hib3GrouperLoaderLog.getJobMessage();
    assertEquals(jobMessage, GrouperLoaderStatus.WARNING.name(), hib3GrouperLoaderLog.getStatus());
    assertNotNull(jobMessage);
    assertTrue(jobMessage, jobMessage.contains("Not deleting group: loader:group2 since used in 1 immediate memberships"));
  }


  /**
   * GRP-7074: without the grouperLoaderDeletePreviouslyManagedGroups attribute (and with the global
   * loader.deleteGroupsNoLongerInSource left at its default of false), a SQL_GROUP_LIST loader with no
   * groups like string must NOT delete a group that is no longer in the source.
   * @throws Exception
   */
  @SuppressWarnings("deprecation")
  public void testLoaderDeletePreviouslyManagedGroupsDefaultKeepsGroup() throws Exception {

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.deleteGroupsNoLongerInSource", "false");

    try {

      List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
      testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ0_ID, null));
      testDataList.add(new TestgrouperLoader("loader:group2", SubjectTestHelper.SUBJ1_ID, null));
      testDataList.add(new TestgrouperLoaderGroups("loader:group1", "loader:group1", null));
      testDataList.add(new TestgrouperLoaderGroups("loader:group2", "loader:group2", null));
      HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

      Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:owner", null, null, null, true);
      loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
      loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_TYPE, "SQL_GROUP_LIST");
      loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_DB_NAME, "grouper");
      loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
          "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
      loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
          "select group_name, group_display_name, group_description from testgrouper_loader_groups");
      loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, "CRON");
      loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUARTZ_CRON, "0 0 4 * * ?");

      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

      Group group1 = GroupFinder.findByName(this.grouperSession, "loader:group1", true);
      Group group2 = GroupFinder.findByName(this.grouperSession, "loader:group2", true);
      assertTrue(group1.hasMember(SubjectTestHelper.SUBJ0));
      assertTrue(group2.hasMember(SubjectTestHelper.SUBJ1));

      //drop group2 from both queries
      HibernateSession.byHqlStatic().createQuery(
          "delete from TestgrouperLoader where col1='loader:group2'").executeUpdate();
      HibernateSession.byHqlStatic().createQuery(
          "delete from TestgrouperLoaderGroups where groupName='loader:group2'").executeUpdate();

      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

      GrouperCacheUtils.clearAllCaches();

      //group2 is NOT deleted because neither the per-loader attribute nor the global property is set
      assertNotNull(GroupFinder.findByName(this.grouperSession, "loader:group2", false));
      assertNotNull(GroupFinder.findByName(this.grouperSession, "loader:group1", false));

    } finally {
      GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().remove("loader.deleteGroupsNoLongerInSource");
    }
  }


  /**
   * read this loader's metadata group id (grouperLoaderMetadataGroupId) from a managed group, or null if
   * the group carries no loader metadata.
   * @param group
   * @return the loader metadata group id or null
   */
  private String loaderMetadataGroupIdForGroup(Group group) {
    AttributeDefName loaderMetadataMarkerAttributeDefName = AttributeDefNameFinder.findByName(
        GrouperCheckConfig.loaderMetadataStemName() + ":" + GrouperLoader.LOADER_METADATA_VALUE_DEF, false);
    if (loaderMetadataMarkerAttributeDefName == null) {
      return null;
    }
    AttributeAssign attributeAssign = group.getAttributeDelegate().retrieveAssignment(
        null, loaderMetadataMarkerAttributeDefName, false, false);
    if (attributeAssign == null) {
      return null;
    }
    return attributeAssign.getAttributeValueDelegate().retrieveValueString(
        GrouperCheckConfig.loaderMetadataStemName() + ":" + GrouperLoader.ATTRIBUTE_GROUPER_LOADER_METADATA_GROUP_ID);
  }


  /**
   * loader job should change the display name of the group where type is addIncludeExclude.
   * @throws Exception
   */
  @SuppressWarnings("deprecation")
  public void testLoaderDisplayNameChangeForAddIncludeExclueGroup() throws Exception {
    
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    
    TestgrouperLoader group1subj0 = new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ0_ID, null);
    testDataList.add(group1subj0);

    TestgrouperLoaderGroups group1meta = new TestgrouperLoaderGroups("loader:group1_systemOfRecord", 
        "The loader:group 1 system of record", "This is the first group");
    testDataList.add(group1meta);
    
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader2:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_TYPES,
        "addIncludeExclude");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
      "select group_name, group_display_name, group_description from testgrouper_loader_groups");
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    Group overallGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1", true);
    assertEquals("The loader:group 1", overallGroup1.getDisplayName());
    Group systemOfRecordGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1_systemOfRecord", true);
    assertEquals("This is the first group", systemOfRecordGroup1.getDescription());
    assertEquals("The loader:group 1 system of record", systemOfRecordGroup1.getDisplayName());
    
    Group group1Includes = GroupFinder.findByName(this.grouperSession, "loader:group1_includes", true);
    assertNotNull(group1Includes);
    assertEquals("The loader:group 1 includes", group1Includes.getDisplayName());
    
    Group group1Excludes = GroupFinder.findByName(this.grouperSession, "loader:group1_excludes", true);
    assertNotNull(group1Excludes);
    assertEquals("The loader:group 1 excludes", group1Excludes.getDisplayName());
    
    Group group1SystemOfRecordIncludes = GroupFinder.findByName(this.grouperSession, "loader:group1_systemOfRecordAndIncludes", true);
    assertNotNull(group1SystemOfRecordIncludes);
    assertEquals("The loader:group 1 system of record and includes", group1SystemOfRecordIncludes.getDisplayName());
    
    HibernateSession.byObjectStatic().delete(group1meta);
    
    group1meta = new TestgrouperLoaderGroups("loader:group1_systemOfRecord",
        "The loader:group 2 system of record", "This is the first group");
    
    HibernateSession.byObjectStatic().saveOrUpdate(group1meta);
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    overallGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1", true, new QueryOptions().secondLevelCache(false));
    assertEquals("The loader:group 2", overallGroup1.getDisplayName());
    systemOfRecordGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1_systemOfRecord", true, new QueryOptions().secondLevelCache(false));
    assertEquals("This is the first group", systemOfRecordGroup1.getDescription());
    assertEquals("The loader:group 2 system of record", systemOfRecordGroup1.getDisplayName());
    
    group1Includes = GroupFinder.findByName(this.grouperSession, "loader:group1_includes", true, new QueryOptions().secondLevelCache(false));
    assertNotNull(group1Includes);
    assertEquals("The loader:group 2 includes", group1Includes.getDisplayName());
    
    group1Excludes = GroupFinder.findByName(this.grouperSession, "loader:group1_excludes", true, new QueryOptions().secondLevelCache(false));
    assertNotNull(group1Excludes);
    assertEquals("The loader:group 2 excludes", group1Excludes.getDisplayName());
    
    group1SystemOfRecordIncludes = GroupFinder.findByName(this.grouperSession, "loader:group1_systemOfRecordAndIncludes", true, new QueryOptions().secondLevelCache(false));
    assertNotNull(group1SystemOfRecordIncludes);
    assertEquals("The loader:group 2 system of record and includes", group1SystemOfRecordIncludes.getDisplayName());
    
  }
  
  /**
   * loader job should change the display name of the group where type is requireInGroups.
   * @throws Exception
   */
  @SuppressWarnings("deprecation")
  public void testLoaderDisplayNameChangeForRequireInGroups() throws Exception {
    
    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    
    TestgrouperLoader groupsubj0 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ0_ID, null);
    testDataList.add(groupsubj0);

    TestgrouperLoaderGroups groupMeta = new TestgrouperLoaderGroups("loader:group3_systemOfRecord", 
        "loader:group 3 system of record", "This is the third group");
    testDataList.add(groupMeta);
    
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader1:owner1",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_TYPES,
        "requireInGroups");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
      "select group_name, group_display_name, group_description from testgrouper_loader_groups");
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    Group overallGroup = GroupFinder.findByName(this.grouperSession, "loader:group3", true);
    assertEquals("loader:group 3", overallGroup.getDisplayName());
    Group systemOfRecordGroup = GroupFinder.findByName(this.grouperSession, "loader:group3_systemOfRecord", true);
    assertEquals("This is the third group", systemOfRecordGroup.getDescription());
    assertEquals("loader:group 3 system of record", systemOfRecordGroup.getDisplayName());
    
    HibernateSession.byObjectStatic().delete(groupMeta);

    groupMeta = new TestgrouperLoaderGroups("loader:group3_systemOfRecord",
        "loader:group 4 system of record", "This is the fourth group");
    
    HibernateSession.byObjectStatic().saveOrUpdate(groupMeta);
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    systemOfRecordGroup = GroupFinder.findByName(this.grouperSession, "loader:group3_systemOfRecord", true, new QueryOptions().secondLevelCache(false));
    assertEquals("This is the fourth group", systemOfRecordGroup.getDescription());
    assertEquals("loader:group 4 system of record", systemOfRecordGroup.getDisplayName());
    overallGroup = GroupFinder.findByName(this.grouperSession, "loader:group3", true, new QueryOptions().secondLevelCache(false));
    assertEquals("group 4", overallGroup.getDisplayExtension());
    
  }
   
  /**
   * @throws Exception
   */
  @SuppressWarnings("deprecation")
  public void testLoaderDisplayNameAndDescriptionManagedByLoader() throws Exception {
    
    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    
    TestgrouperLoader groupsubj0 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ0_ID, null);
    testDataList.add(groupsubj0);

    TestgrouperLoaderGroups groupMeta = new TestgrouperLoaderGroups("loader:group3_systemOfRecord", 
        "loader:group 3 system of record", "This is the third group");
    testDataList.add(groupMeta);
    
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    //lets add a group which will load this
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader1:owner1",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
      "select group_name, group_display_name, group_description from testgrouper_loader_groups");
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    Group systemOfRecordGroup = GroupFinder.findByName(this.grouperSession, "loader:group3_systemOfRecord", true);
    assertEquals("This is the third group", systemOfRecordGroup.getDescription());
    assertEquals("loader:group 3 system of record", systemOfRecordGroup.getDisplayName());
    assertEquals("group 3 system of record", systemOfRecordGroup.getDisplayExtension());
    
    systemOfRecordGroup.setDisplayExtension("something else display extension");
    systemOfRecordGroup.setDescription("something else description");
    systemOfRecordGroup.store();
    
    // update cache for loader
    GroupFinder.findByName(this.grouperSession, "loader:group3_systemOfRecord", true, new QueryOptions().secondLevelCache(false));
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    systemOfRecordGroup = GroupFinder.findByName(this.grouperSession, "loader:group3_systemOfRecord", true, new QueryOptions().secondLevelCache(false));
    assertEquals("This is the third group", systemOfRecordGroup.getDescription());
    assertEquals("loader:group 3 system of record", systemOfRecordGroup.getDisplayName());
    assertEquals("group 3 system of record", systemOfRecordGroup.getDisplayExtension());
  }
  
  /**
   * @throws Exception
   */
  @SuppressWarnings("deprecation")
  public void testLoaderDisplayNameAndDescriptionNotManagedByLoader() throws Exception {
    
    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    
    TestgrouperLoader groupsubj0 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ0_ID, null);
    testDataList.add(groupsubj0);

    TestgrouperLoaderGroups groupMeta = new TestgrouperLoaderGroups("loader:group3_systemOfRecord", 
        "loader:group 3 system of record", "This is the third group");
    testDataList.add(groupMeta);
    
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    //lets add a group which will load this
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader1:owner1",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
      "select group_name from testgrouper_loader_groups");
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    Group systemOfRecordGroup = GroupFinder.findByName(this.grouperSession, "loader:group3_systemOfRecord", true);
    assertEquals("group3_systemOfRecord auto-created by grouperLoader", systemOfRecordGroup.getDescription());
    assertEquals("loader:group3_systemOfRecord", systemOfRecordGroup.getDisplayName());
    assertEquals("group3_systemOfRecord", systemOfRecordGroup.getDisplayExtension());
    
    systemOfRecordGroup.setDisplayExtension("something else display extension");
    systemOfRecordGroup.setDescription("something else description");
    systemOfRecordGroup.store();
    
    // update cache for loader
    GroupFinder.findByName(this.grouperSession, "loader:group3_systemOfRecord", true, new QueryOptions().secondLevelCache(false));
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    systemOfRecordGroup = GroupFinder.findByName(this.grouperSession, "loader:group3_systemOfRecord", true, new QueryOptions().secondLevelCache(false));
    assertEquals("something else description", systemOfRecordGroup.getDescription());
    assertEquals("loader:something else display extension", systemOfRecordGroup.getDisplayName());
    assertEquals("something else display extension", systemOfRecordGroup.getDisplayExtension());
  }
  
  /**
   * @throws Exception
   */
  @SuppressWarnings("deprecation")
  public void testLoaderDescriptionNotManagedByLoader() throws Exception {
    
    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    
    TestgrouperLoader groupsubj0 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ0_ID, null);
    testDataList.add(groupsubj0);

    TestgrouperLoaderGroups groupMeta = new TestgrouperLoaderGroups("loader:group3_systemOfRecord", 
        "loader:group 3 system of record", "This is the third group");
    testDataList.add(groupMeta);
    
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    //lets add a group which will load this
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader1:owner1",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
      "select group_name, group_display_name from testgrouper_loader_groups");
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    Group systemOfRecordGroup = GroupFinder.findByName(this.grouperSession, "loader:group3_systemOfRecord", true);
    assertEquals("group 3 system of record auto-created by grouperLoader", systemOfRecordGroup.getDescription());
    assertEquals("loader:group 3 system of record", systemOfRecordGroup.getDisplayName());
    assertEquals("group 3 system of record", systemOfRecordGroup.getDisplayExtension());
    
    systemOfRecordGroup.setDisplayExtension("something else display extension");
    systemOfRecordGroup.setDescription("something else description");
    systemOfRecordGroup.store();
    
    // update cache for loader
    GroupFinder.findByName(this.grouperSession, "loader:group3_systemOfRecord", true, new QueryOptions().secondLevelCache(false));
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    systemOfRecordGroup = GroupFinder.findByName(this.grouperSession, "loader:group3_systemOfRecord", true, new QueryOptions().secondLevelCache(false));
    assertEquals("something else description", systemOfRecordGroup.getDescription());
    assertEquals("loader:group 3 system of record", systemOfRecordGroup.getDisplayName());
    assertEquals("group 3 system of record", systemOfRecordGroup.getDisplayExtension());
  }
  
  /**
   * @throws Exception
   */
  @SuppressWarnings("deprecation")
  public void testLoaderDisplayNameNotManagedByLoader() throws Exception {
    
    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    
    TestgrouperLoader groupsubj0 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ0_ID, null);
    testDataList.add(groupsubj0);

    TestgrouperLoaderGroups groupMeta = new TestgrouperLoaderGroups("loader:group3_systemOfRecord", 
        "loader:group 3 system of record", "This is the third group");
    testDataList.add(groupMeta);
    
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    //lets add a group which will load this
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader1:owner1",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
      "select group_name, group_description from testgrouper_loader_groups");
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    Group systemOfRecordGroup = GroupFinder.findByName(this.grouperSession, "loader:group3_systemOfRecord", true);
    assertEquals("This is the third group", systemOfRecordGroup.getDescription());
    assertEquals("loader:group3_systemOfRecord", systemOfRecordGroup.getDisplayName());
    assertEquals("group3_systemOfRecord", systemOfRecordGroup.getDisplayExtension());
    
    systemOfRecordGroup.setDisplayExtension("something else display extension");
    systemOfRecordGroup.setDescription("something else description");
    systemOfRecordGroup.store();
    
    // update cache for loader
    GroupFinder.findByName(this.grouperSession, "loader:group3_systemOfRecord", true, new QueryOptions().secondLevelCache(false));
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    systemOfRecordGroup = GroupFinder.findByName(this.grouperSession, "loader:group3_systemOfRecord", true, new QueryOptions().secondLevelCache(false));
    assertEquals("This is the third group", systemOfRecordGroup.getDescription());
    assertEquals("loader:something else display extension", systemOfRecordGroup.getDisplayName());
    assertEquals("something else display extension", systemOfRecordGroup.getDisplayExtension());
  }
  
  
  /**
   * test the loader
   * @throws Exception 
   */
  public void testLoaderUnresolvable() throws Exception {
    
    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    
    TestgrouperLoader subj0 = new TestgrouperLoader("test.subject.0", null, null);
    testDataList.add(subj0);
    TestgrouperLoader subj1 = new TestgrouperLoader("test.subject.1", null, null);
    testDataList.add(subj1);
    TestgrouperLoader subj2 = new TestgrouperLoader("test.subject.2", null, null);
    testDataList.add(subj2);
  
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
  
    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as SUBJECT_ID from testgrouper_loader");
    
    System.out.println(GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup));
    System.out.println(GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup));
    
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
  
    GrouperSession grouperSession = GrouperSession.startRootSession();
    
    //now make a member unresolvable
    Member member = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ0, false);
    //set the subject ID to make unresolvable
    member.setSubjectId("whateverYall");
    member.store();

    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
    
    assertEquals(3, loaderGroup.getMembers().size());
    
    //run it again, it should remove that person, and add another
    System.out.println(GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup));
    System.out.println(GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup));
    
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
    assertEquals(3, loaderGroup.getMembers().size());
    
  }
  
  
//  /**
//   * test the loader to make sure you can apply security to include/exclude
//   * without removing custom members
//   * @throws Exception 
//   */
//  public void testLoaderTypesGroupMetaDontRemove() throws Exception {
//    
//    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
//    
//    TestgrouperLoader group1subj0 = new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ0_ID, null);
//    testDataList.add(group1subj0);
//    TestgrouperLoader group1subj1 = new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ1_ID, null);
//    testDataList.add(group1subj1);
//    TestgrouperLoader group2subj1 = new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ1_ID, null);
//    testDataList.add(group2subj1);
//    TestgrouperLoader group2subj2 = new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ2_ID, null);
//    testDataList.add(group2subj2);
//    TestgrouperLoader group3subj2 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ2_ID, null);
//    testDataList.add(group3subj2);
//    TestgrouperLoader group3subj3 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ3_ID, null);
//    testDataList.add(group3subj3);
//    TestgrouperLoader group4subj3 = new TestgrouperLoader("loader:group4_systemOfRecord", SubjectTestHelper.SUBJ3_ID, null);
//    testDataList.add(group4subj3);
//    TestgrouperLoader group4subj4 = new TestgrouperLoader("loader:group4_systemOfRecord", SubjectTestHelper.SUBJ4_ID, null);
//    testDataList.add(group4subj4);
//    TestgrouperLoader group6subj5 = new TestgrouperLoader("loader:group6_systemOfRecord", SubjectTestHelper.SUBJ5_ID, null);
//    testDataList.add(group6subj5);
//    TestgrouperLoader group6subj6 = new TestgrouperLoader("loader:group6_systemOfRecord", SubjectTestHelper.SUBJ6_ID, null);
//    testDataList.add(group6subj6);
//  
//    TestgrouperLoaderGroups group1meta = new TestgrouperLoaderGroups("loader:group1_systemOfRecord", 
//        "The loader:group 1 system of record", "This is the first group");
//    testDataList.add(group1meta);
//    TestgrouperLoaderGroups group2meta = new TestgrouperLoaderGroups("loader:group2_systemOfRecord", 
//        "The loader:group 2 system of record", null);
//    testDataList.add(group2meta);
//    TestgrouperLoaderGroups group3meta = new TestgrouperLoaderGroups("loader:group3_systemOfRecord", 
//        null, "This is the third group");
//    testDataList.add(group3meta);
//    
//    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
//  
//    //lets add a group which will load these
//    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
//        "loader2:owner",null, null, null, true);
//    loaderGroup.addType(GroupTypeFinder.find("grouperLoader"));
//    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
//        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
//    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_TYPES,
//        "addIncludeExclude");
//    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
//      "select group_name, group_display_name, group_description from testgrouper_loader_groups");
//    
//    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
//    
//    Group overallGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1");
//    assertEquals("The loader:group 1", overallGroup1.getDisplayName());
//    Group systemOfRecordGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1_systemOfRecord");
//    assertEquals("This is the first group", systemOfRecordGroup1.getDescription());
//    assertEquals("The loader:group 1 system of record", systemOfRecordGroup1.getDisplayName());
//    assertTrue(overallGroup1.hasMember(SubjectTestHelper.SUBJ0));
//    assertTrue(overallGroup1.hasMember(SubjectTestHelper.SUBJ1));
//    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ2));
//    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ3));
//    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ4));
//    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ5));
//    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ6));
//    
//    Group overallGroup2 = GroupFinder.findByName(this.grouperSession, "loader:group2");
//  
//    assertEquals("The loader:group 2", overallGroup2.getDisplayName());
//    Group systemOfRecordGroup2 = GroupFinder.findByName(this.grouperSession, "loader:group2_systemOfRecord");
//    assertTrue(systemOfRecordGroup2.getDescription().length() > 0);
//    assertEquals("The loader:group 2 system of record", systemOfRecordGroup2.getDisplayName());
//  
//    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ0));
//    assertTrue(overallGroup2.hasMember(SubjectTestHelper.SUBJ1));
//    assertTrue(overallGroup2.hasMember(SubjectTestHelper.SUBJ2));
//    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ3));
//    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ4));
//    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ5));
//    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ6));
//    
//    Group overallGroup3 = GroupFinder.findByName(this.grouperSession, "loader:group3");
//    assertEquals("The loader:group3", overallGroup3.getDisplayName());
//    Group systemOfRecordGroup3 = GroupFinder.findByName(this.grouperSession, "loader:group3_systemOfRecord");
//    assertEquals("This is the third group", systemOfRecordGroup3.getDescription());
//    assertEquals("The loader:group3_systemOfRecord", systemOfRecordGroup3.getDisplayName());
//  
//    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ0));
//    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ1));
//    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ2));
//    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ3));
//    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ4));
//    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ5));
//    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ6));
//  
//    Group overallGroup4 = GroupFinder.findByName(this.grouperSession, "loader:group4");
//    assertEquals("The loader:group4", overallGroup4.getDisplayName());
//    Group systemOfRecordGroup4 = GroupFinder.findByName(this.grouperSession, "loader:group4_systemOfRecord");
//    assertTrue(systemOfRecordGroup4.getDescription().length() > 0);
//    assertEquals("The loader:group4_systemOfRecord", systemOfRecordGroup4.getDisplayName());
//    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ0));
//    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ1));
//    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ2));
//    assertTrue(overallGroup4.hasMember(SubjectTestHelper.SUBJ3));
//    assertTrue(overallGroup4.hasMember(SubjectTestHelper.SUBJ4));
//    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ5));
//    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ6));
//  
//    Group overallGroup5 = GroupFinder.findByName(this.grouperSession, "loader:group5", false);
//    assertNull(overallGroup5);
//    
//    //lets use the includes/excludes for group6
//    Group group6includes = GroupFinder.findByName(this.grouperSession, "loader:group6_includes");
//    group6includes.addMember(SubjectTestHelper.SUBJ9);
//  
//    Group overallGroup6 = GroupFinder.findByName(this.grouperSession, "loader:group6");
//    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ0));
//    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ1));
//    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ2));
//    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ3));
//    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ4));
//    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ5));
//    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ6));
//    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ9));
//    
//    //lets make sure the security groups dont exist
//    new StemSave(this.grouperSession).assignName("loaderSecurity")
//      .assignSaveMode(SaveMode.INSERT).saveUnchecked();
//    
//    Group admins = GroupFinder.findByName(this.grouperSession, "loaderSecurity:admins", false);
//    assertNull(admins);
//    Group readers = GroupFinder.findByName(this.grouperSession, "loaderSecurity:readers", false);
//    assertNull(readers);
//    Group updaters = GroupFinder.findByName(this.grouperSession, "loaderSecurity:updaters", false);
//    assertNull(updaters);
//    Group viewers = GroupFinder.findByName(this.grouperSession, "loaderSecurity:viewers", false);
//    assertNull(viewers);
//    Group optins = GroupFinder.findByName(this.grouperSession, "loaderSecurity:optins", false);
//    assertNull(optins);
//    Group optouts = GroupFinder.findByName(this.grouperSession, "loaderSecurity:optouts", false);
//    assertNull(optouts);
//  
//    //add a record to the includes
//    Group group4includes = GroupFinder.findByName(this.grouperSession, "loader:group4_includes", true);
//    group4includes.addMember(SubjectTestHelper.SUBJ8);
//    
//    //change the query to include all these groups
//    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
//      "select group_name, group_display_name, group_description, 'loaderSecurity:admins' as admins, " +
//      "'loaderSecurity:readers' as readers, 'loaderSecurity:viewers' as viewers, " +
//      "'loaderSecurity:updaters' as updaters, 'loaderSecurity:optins' as optins, " +
//      "'loaderSecurity:optouts' as optouts, 'T' as manage_deletes from testgrouper_loader_groups union " +
//      "select 'loader:group4_includes' as group_name, 'loader:group4 includes' as group_display_name, " +
//      "null as group_description, 'loaderSecurity:admins' as admins, " +
//      "'loaderSecurity:readers' as readers, 'loaderSecurity:viewers' as viewers, " +
//      "'loaderSecurity:updaters' as updaters, 'loaderSecurity:optins' as optins, " +
//      "'loaderSecurity:optouts' as optouts, 'F' as manage_deletes from testgrouper_loader_groups where group_name = 'loader:group4_systemOfRecord' ");
//    loaderGroup.store();
//    
//    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
//  
//    admins = GroupFinder.findByName(this.grouperSession, "loaderSecurity:admins", false);
//    assertNotNull(admins);
//    readers = GroupFinder.findByName(this.grouperSession, "loaderSecurity:readers", false);
//    assertNotNull(readers);
//    updaters = GroupFinder.findByName(this.grouperSession, "loaderSecurity:updaters", false);
//    assertNotNull(updaters);
//    viewers = GroupFinder.findByName(this.grouperSession, "loaderSecurity:viewers", false);
//    assertNotNull(viewers);
//    optins = GroupFinder.findByName(this.grouperSession, "loaderSecurity:optins", false);
//    assertNotNull(optins);
//    optouts = GroupFinder.findByName(this.grouperSession, "loaderSecurity:optouts", false);
//    assertNotNull(optouts);
//    
//    //make sure they have the privilege
//    overallGroup4 = GroupFinder.findByName(this.grouperSession, "loader:group4");
//    assertTrue(overallGroup4.hasRead(readers.toSubject()));
//    assertFalse(overallGroup4.hasAdmin(viewers.toSubject()));
//    assertTrue(overallGroup4.hasView(viewers.toSubject()));
//    assertTrue(overallGroup4.hasUpdate(updaters.toSubject()));
//    assertTrue(overallGroup4.hasOptin(optins.toSubject()));
//    assertTrue(overallGroup4.hasOptout(optouts.toSubject()));
//    assertTrue(overallGroup4.hasAdmin(admins.toSubject()));
//    
//    Group overallGroup4includes = GroupFinder.findByName(this.grouperSession, "loader:group4_includes");
//    assertTrue(overallGroup4includes.hasRead(readers.toSubject()));
//    assertFalse(overallGroup4includes.hasAdmin(viewers.toSubject()));
//    assertTrue(overallGroup4includes.hasView(viewers.toSubject()));
//    assertTrue(overallGroup4includes.hasUpdate(updaters.toSubject()));
//    assertTrue(overallGroup4includes.hasOptin(optins.toSubject()));
//    assertTrue(overallGroup4includes.hasOptout(optouts.toSubject()));
//    assertTrue(overallGroup4includes.hasAdmin(admins.toSubject()));
//    
//    Group overallGroup4excludes = GroupFinder.findByName(this.grouperSession, "loader:group4_excludes");
//    assertFalse(overallGroup4excludes.hasRead(readers.toSubject()));
//    assertFalse(overallGroup4excludes.hasView(viewers.toSubject()));
//    assertFalse(overallGroup4excludes.hasUpdate(updaters.toSubject()));
//    assertFalse(overallGroup4excludes.hasOptin(optins.toSubject()));
//    assertFalse(overallGroup4excludes.hasOptout(optouts.toSubject()));
//    assertFalse(overallGroup4excludes.hasAdmin(admins.toSubject()));
//    
//    //make sure the member is still there
//    group4includes = GroupFinder.findByName(this.grouperSession, "loader:group4_includes", true);
//    assertTrue(group4includes.hasMember(SubjectTestHelper.SUBJ8));
//    
//    //set manage deletes to true
//    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
//        "select group_name, group_display_name, group_description, 'loaderSecurity:admins' as admins, " +
//        "'loaderSecurity:readers' as readers, 'loaderSecurity:viewers' as viewers, " +
//        "'loaderSecurity:updaters' as updaters, 'loaderSecurity:optins' as optins, " +
//        "'loaderSecurity:optouts' as optouts, 'T' as manage_deletes from testgrouper_loader_groups union " +
//        "select 'loader:group4_includes' as group_name, 'loader:group4 includes' as group_display_name, " +
//        "null as group_description, 'loaderSecurity:admins' as admins, " +
//        "'loaderSecurity:readers' as readers, 'loaderSecurity:viewers' as viewers, " +
//        "'loaderSecurity:updaters' as updaters, 'loaderSecurity:optins' as optins, " +
//        "'loaderSecurity:optouts' as optouts, 'T' as manage_deletes from testgrouper_loader_groups where group_name = 'loader:group4_systemOfRecord' ");
//    loaderGroup.store();
//      
//    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
//    
//    group4includes = GroupFinder.findByName(this.grouperSession, "loader:group4_includes", true);
//    assertFalse(group4includes.hasMember(SubjectTestHelper.SUBJ8));
//
//    
//  }
  
  /**
   * test the loader
   * @throws Exception 
   */
  public void testLoaderUnresolvablesInLoaderDBOneGroup() throws Exception {
    
    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    
    TestgrouperLoader subj0 = new TestgrouperLoader("test.subject.0", null, null);
    testDataList.add(subj0);
    TestgrouperLoader subj1 = new TestgrouperLoader("test.subject.1", null, null);
    testDataList.add(subj1);
    TestgrouperLoader subj2 = new TestgrouperLoader("test.subject.2", null, null);
    testDataList.add(subj2);
    TestgrouperLoader subj3 = new TestgrouperLoader("test.subject.3", null, null);
    testDataList.add(subj3);
    TestgrouperLoader subj4 = new TestgrouperLoader("test.subject.4", null, null);
    testDataList.add(subj4);
    TestgrouperLoader subj5 = new TestgrouperLoader("test.subject.5", null, null);
    testDataList.add(subj5);
    TestgrouperLoader subj6 = new TestgrouperLoader("test.subject.6", null, null);
    testDataList.add(subj6);
    TestgrouperLoader subj7 = new TestgrouperLoader("test.subject.7", null, null);
    testDataList.add(subj7);
    TestgrouperLoader subj8 = new TestgrouperLoader("test.subject.8", null, null);
    testDataList.add(subj8);
    TestgrouperLoader subj9 = new TestgrouperLoader("test.subject.9", null, null);
    testDataList.add(subj9);
    TestgrouperLoader u1 = new TestgrouperLoader("unresolvable1", null, null);
    testDataList.add(u1);
    TestgrouperLoader u2 = new TestgrouperLoader("unresolvable2", null, null);
    testDataList.add(u2);
    TestgrouperLoader u3 = new TestgrouperLoader("unresolvable3", null, null);
    testDataList.add(u3);
  
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
  
    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as SUBJECT_ID from testgrouper_loader");
    
    // no issues since high group size limit
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.unresolvables.minGroupSize", "14");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.unresolvables.maxPercentForSuccess", "22");
    assertFalse(GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup).contains("with subject problems"));

    // no issues since high percentage
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.unresolvables.minGroupSize", "13");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.unresolvables.maxPercentForSuccess", "23");
    assertFalse(GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup).contains("with subject problems"));

    // now this should be a problem
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.unresolvables.minGroupSize", "13");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.unresolvables.maxPercentForSuccess", "22");
    assertTrue(GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup).contains("with subject problems"));    
  }
 
  /**
   * test the loader
   * @throws Exception 
   */
  public void testLoaderUnresolvablesInLoaderDBGroupList() throws Exception {
    
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    
    TestgrouperLoader group1subj0 = new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ0_ID, null);
    testDataList.add(group1subj0);
    TestgrouperLoader group1subj1 = new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ1_ID, null);
    testDataList.add(group1subj1);
    TestgrouperLoader group2subj1 = new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ1_ID, null);
    testDataList.add(group2subj1);
    TestgrouperLoader group2subj2 = new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ2_ID, null);
    testDataList.add(group2subj2);
    TestgrouperLoader group3subj2 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ2_ID, null);
    testDataList.add(group3subj2);
    TestgrouperLoader group3subj3 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ3_ID, null);
    testDataList.add(group3subj3);
    TestgrouperLoader group4subj3 = new TestgrouperLoader("loader:group4_systemOfRecord", SubjectTestHelper.SUBJ3_ID, null);
    testDataList.add(group4subj3);
    TestgrouperLoader group4subj4 = new TestgrouperLoader("loader:group4_systemOfRecord", SubjectTestHelper.SUBJ4_ID, null);
    testDataList.add(group4subj4);
    TestgrouperLoader group6subj5 = new TestgrouperLoader("loader:group6_systemOfRecord", SubjectTestHelper.SUBJ5_ID, null);
    testDataList.add(group6subj5);
    TestgrouperLoader group6subj6 = new TestgrouperLoader("loader:group6_systemOfRecord", SubjectTestHelper.SUBJ6_ID, null);
    testDataList.add(group6subj6);
    
    // this one is not in the groupQuery so the group won't be added...
    TestgrouperLoader group5subj6 = new TestgrouperLoader("loader:group5_systemOfRecord", SubjectTestHelper.SUBJ6_ID, null);
    testDataList.add(group5subj6);
    
    // unresolvables
    TestgrouperLoader u1 = new TestgrouperLoader("loader:group6_systemOfRecord", "unresolvable1", null);
    testDataList.add(u1);
    TestgrouperLoader u2 = new TestgrouperLoader("loader:group6_systemOfRecord", "unresolvable2", null);
    testDataList.add(u2);
    TestgrouperLoader u3 = new TestgrouperLoader("loader:group6_systemOfRecord", "unresolvable3", null);
    testDataList.add(u3);

    TestgrouperLoaderGroups group1meta = new TestgrouperLoaderGroups("loader:group1_systemOfRecord", 
        "The loader:group 1 system of record", "This is the first group");
    testDataList.add(group1meta);
    TestgrouperLoaderGroups group2meta = new TestgrouperLoaderGroups("loader:group2_systemOfRecord", 
        "The loader:group 2 system of record", null);
    testDataList.add(group2meta);
    TestgrouperLoaderGroups group3meta = new TestgrouperLoaderGroups("loader:group3_systemOfRecord", 
        "The loader:group3_systemOfRecord", "This is the third group");
    testDataList.add(group3meta);
    TestgrouperLoaderGroups group4meta = new TestgrouperLoaderGroups("loader:group4_systemOfRecord", 
        "The loader:group4_systemOfRecord", "This is the forth group");
    testDataList.add(group4meta);
    TestgrouperLoaderGroups group6meta = new TestgrouperLoaderGroups("loader:group6_systemOfRecord", 
        "The loader:group6_systemOfRecord", "This is the sixth group");
    testDataList.add(group6meta);
    TestgrouperLoaderGroups group7meta = new TestgrouperLoaderGroups("loader:group7_systemOfRecord", 
        "The loader:group7_systemOfRecord", "This is the seventh group");
    testDataList.add(group7meta);
    
    
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader2:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_TYPES,
        "addIncludeExclude");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
      "select group_name, group_display_name, group_description from testgrouper_loader_groups");
    
    // no issues since high group size limit
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.unresolvables.minGroupSize", "14");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.unresolvables.maxPercentForSuccess", "22");
    assertFalse(GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup).contains("with subject problems"));
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    // no issues since high percentage
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.unresolvables.minGroupSize", "13");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.unresolvables.maxPercentForSuccess", "23");
    assertFalse(GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup).contains("with subject problems"));
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    // now this should be a problem
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.unresolvables.minGroupSize", "13");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.unresolvables.maxPercentForSuccess", "22");
    assertTrue(GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup).contains("with subject problems"));  
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
  }
  
  /**
   * test the loader
   * @throws Exception 
   */
  public void testLoaderFailsafeGroupListManagedGroupsOK1() throws Exception {
    
    // this should be okay because the minManagedGroups is high
    
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.failsafe.use", "true");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.failsafe.groupList.managedGroups.maxPercentGroupsRemove", "85");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.failsafe.groupList.managedGroups.maxPercentMembershipsRemove", "85");
    
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    
    TestgrouperLoader group1subj0 = new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ0_ID, null);
    testDataList.add(group1subj0);
    TestgrouperLoader group1subj1 = new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ1_ID, null);
    testDataList.add(group1subj1);
    TestgrouperLoader group2subj1 = new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ1_ID, null);
    testDataList.add(group2subj1);
    TestgrouperLoader group2subj2 = new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ2_ID, null);
    testDataList.add(group2subj2);
    TestgrouperLoader group3subj2 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ2_ID, null);
    testDataList.add(group3subj2);
    TestgrouperLoader group3subj3 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ3_ID, null);
    testDataList.add(group3subj3);
    TestgrouperLoader group4subj3 = new TestgrouperLoader("loader:group4_systemOfRecord", SubjectTestHelper.SUBJ3_ID, null);
    testDataList.add(group4subj3);
    TestgrouperLoader group4subj4 = new TestgrouperLoader("loader:group4_systemOfRecord", SubjectTestHelper.SUBJ4_ID, null);
    testDataList.add(group4subj4);
    TestgrouperLoader group6subj5 = new TestgrouperLoader("loader:group6_systemOfRecord", SubjectTestHelper.SUBJ5_ID, null);
    testDataList.add(group6subj5);
    TestgrouperLoader group6subj6 = new TestgrouperLoader("loader:group6_systemOfRecord", SubjectTestHelper.SUBJ6_ID, null);
    testDataList.add(group6subj6);

    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_TYPES,
        "addIncludeExclude");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    Group overallGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1", true);
    assertTrue(overallGroup1.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(overallGroup1.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ6));
    
    Group overallGroup2 = GroupFinder.findByName(this.grouperSession, "loader:group2", true);
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(overallGroup2.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(overallGroup2.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ6));
    
    Group overallGroup3 = GroupFinder.findByName(this.grouperSession, "loader:group3", true);
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ6));

    Group overallGroup4 = GroupFinder.findByName(this.grouperSession, "loader:group4", true);
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(overallGroup4.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(overallGroup4.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ6));

    Group overallGroup5 = GroupFinder.findByName(this.grouperSession, "loader:group5", false);
    assertNull(overallGroup5);
    
    //lets use the includes/excludes for group6
    Group group6includes = GroupFinder.findByName(this.grouperSession, "loader:group6_includes", true);
    group6includes.addMember(SubjectTestHelper.SUBJ9);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);

    Group overallGroup6 = GroupFinder.findByName(this.grouperSession, "loader:group6", true);
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ6));
    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ9));

    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group1_systemOfRecord'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group2_systemOfRecord'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group3_systemOfRecord'").executeUpdate();
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    // verify
    Group sorGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1_systemOfRecord", false);
    assertNull(sorGroup1);
    
    Group sorGroup2 = GroupFinder.findByName(this.grouperSession, "loader:group2_systemOfRecord", false);
    assertNull(sorGroup2);
    
    Group sorGroup3 = GroupFinder.findByName(this.grouperSession, "loader:group3_systemOfRecord", false);
    assertNull(sorGroup3);

    Group sorGroup4 = GroupFinder.findByName(this.grouperSession, "loader:group4_systemOfRecord", true);
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(sorGroup4.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(sorGroup4.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ6));

    Group sorGroup5 = GroupFinder.findByName(this.grouperSession, "loader:group5_systemOfRecord", false);
    assertNull(sorGroup5);

    Group sorGroup6 = GroupFinder.findByName(this.grouperSession, "loader:group6_systemOfRecord", true);
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(sorGroup6.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(sorGroup6.hasMember(SubjectTestHelper.SUBJ6));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ9));
  }
  
  /**
   * test the loader
   * @throws Exception 
   */
  public void testLoaderFailsafeGroupListManagedGroupsOK2() throws Exception {
    
    // this should be okay because the maxPercentRemove is high
    
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.failsafe.use", "true");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.failsafe.groupList.managedGroups.maxPercentGroupsRemove", "85");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.failsafe.groupList.managedGroups.maxPercentMembershipsRemove", "85");
    
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    
    TestgrouperLoader group1subj0 = new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ0_ID, null);
    testDataList.add(group1subj0);
    TestgrouperLoader group1subj1 = new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ1_ID, null);
    testDataList.add(group1subj1);
    TestgrouperLoader group2subj1 = new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ1_ID, null);
    testDataList.add(group2subj1);
    TestgrouperLoader group2subj2 = new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ2_ID, null);
    testDataList.add(group2subj2);
    TestgrouperLoader group3subj2 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ2_ID, null);
    testDataList.add(group3subj2);
    TestgrouperLoader group3subj3 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ3_ID, null);
    testDataList.add(group3subj3);
    TestgrouperLoader group4subj3 = new TestgrouperLoader("loader:group4_systemOfRecord", SubjectTestHelper.SUBJ3_ID, null);
    testDataList.add(group4subj3);
    TestgrouperLoader group4subj4 = new TestgrouperLoader("loader:group4_systemOfRecord", SubjectTestHelper.SUBJ4_ID, null);
    testDataList.add(group4subj4);
    TestgrouperLoader group6subj5 = new TestgrouperLoader("loader:group6_systemOfRecord", SubjectTestHelper.SUBJ5_ID, null);
    testDataList.add(group6subj5);
    TestgrouperLoader group6subj6 = new TestgrouperLoader("loader:group6_systemOfRecord", SubjectTestHelper.SUBJ6_ID, null);
    testDataList.add(group6subj6);

    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_TYPES,
        "addIncludeExclude");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    Group overallGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1", true);
    assertTrue(overallGroup1.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(overallGroup1.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ6));
    
    Group overallGroup2 = GroupFinder.findByName(this.grouperSession, "loader:group2", true);
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(overallGroup2.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(overallGroup2.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ6));
    
    Group overallGroup3 = GroupFinder.findByName(this.grouperSession, "loader:group3", true);
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ6));

    Group overallGroup4 = GroupFinder.findByName(this.grouperSession, "loader:group4", true);
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(overallGroup4.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(overallGroup4.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ6));

    Group overallGroup5 = GroupFinder.findByName(this.grouperSession, "loader:group5", false);
    assertNull(overallGroup5);
    
    //lets use the includes/excludes for group6
    Group group6includes = GroupFinder.findByName(this.grouperSession, "loader:group6_includes", true);
    group6includes.addMember(SubjectTestHelper.SUBJ9);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    Group overallGroup6 = GroupFinder.findByName(this.grouperSession, "loader:group6", true);
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ6));
    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ9));

    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group1_systemOfRecord'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group2_systemOfRecord'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group3_systemOfRecord'").executeUpdate();
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    // verify
    Group sorGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1_systemOfRecord", false);
    assertNull(sorGroup1);
    
    Group sorGroup2 = GroupFinder.findByName(this.grouperSession, "loader:group2_systemOfRecord", false);
    assertNull(sorGroup2);
    
    Group sorGroup3 = GroupFinder.findByName(this.grouperSession, "loader:group3_systemOfRecord", false);
    assertNull(sorGroup3);

    Group sorGroup4 = GroupFinder.findByName(this.grouperSession, "loader:group4_systemOfRecord", true);
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(sorGroup4.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(sorGroup4.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ6));

    Group sorGroup5 = GroupFinder.findByName(this.grouperSession, "loader:group5_systemOfRecord", false);
    assertNull(sorGroup5);

    Group sorGroup6 = GroupFinder.findByName(this.grouperSession, "loader:group6_systemOfRecord", true);
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(sorGroup6.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(sorGroup6.hasMember(SubjectTestHelper.SUBJ6));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ9));
  }
  
  /**
   * test the loader
   * @throws Exception 
   */
  public void testLoaderFailsafeGroupListManagedGroupsFail1() throws Exception {
    
    // this should fail - both numbers under threshold
    
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.failsafe.use", "true");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.failsafe.groupList.managedGroups.maxPercentMembershipsRemove", "59");
    
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    
    TestgrouperLoader group1subj0 = new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ0_ID, null);
    testDataList.add(group1subj0);
    TestgrouperLoader group1subj1 = new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ1_ID, null);
    testDataList.add(group1subj1);
    TestgrouperLoader group2subj1 = new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ1_ID, null);
    testDataList.add(group2subj1);
    TestgrouperLoader group2subj2 = new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ2_ID, null);
    testDataList.add(group2subj2);
    TestgrouperLoader group3subj2 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ2_ID, null);
    testDataList.add(group3subj2);
    TestgrouperLoader group3subj3 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ3_ID, null);
    testDataList.add(group3subj3);
    TestgrouperLoader group4subj3 = new TestgrouperLoader("loader:group4_systemOfRecord", SubjectTestHelper.SUBJ3_ID, null);
    testDataList.add(group4subj3);
    TestgrouperLoader group4subj4 = new TestgrouperLoader("loader:group4_systemOfRecord", SubjectTestHelper.SUBJ4_ID, null);
    testDataList.add(group4subj4);
    TestgrouperLoader group6subj5 = new TestgrouperLoader("loader:group6_systemOfRecord", SubjectTestHelper.SUBJ5_ID, null);
    testDataList.add(group6subj5);
    TestgrouperLoader group6subj6 = new TestgrouperLoader("loader:group6_systemOfRecord", SubjectTestHelper.SUBJ6_ID, null);
    testDataList.add(group6subj6);

    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_TYPES,
        "addIncludeExclude");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    Group overallGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1", true);
    assertTrue(overallGroup1.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(overallGroup1.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ6));
    
    Group overallGroup2 = GroupFinder.findByName(this.grouperSession, "loader:group2", true);
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(overallGroup2.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(overallGroup2.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ6));
    
    Group overallGroup3 = GroupFinder.findByName(this.grouperSession, "loader:group3", true);
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ6));

    Group overallGroup4 = GroupFinder.findByName(this.grouperSession, "loader:group4", true);
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(overallGroup4.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(overallGroup4.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ6));

    Group overallGroup5 = GroupFinder.findByName(this.grouperSession, "loader:group5", false);
    assertNull(overallGroup5);
    
    //lets use the includes/excludes for group6
    Group group6includes = GroupFinder.findByName(this.grouperSession, "loader:group6_includes", true);
    group6includes.addMember(SubjectTestHelper.SUBJ9);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    Group overallGroup6 = GroupFinder.findByName(this.grouperSession, "loader:group6", true);
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ6));
    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ9));

    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group1_systemOfRecord'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group2_systemOfRecord'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group3_systemOfRecord'").executeUpdate();
    
    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
      fail("Didn't throw exception");
    } catch (RuntimeException e) {
      // ok
    }
    
    // verify
    Group sorGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1_systemOfRecord", true);
    assertTrue(sorGroup1.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(sorGroup1.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(sorGroup1.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(sorGroup1.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(sorGroup1.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(sorGroup1.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(sorGroup1.hasMember(SubjectTestHelper.SUBJ6));
    
    Group sorGroup2 = GroupFinder.findByName(this.grouperSession, "loader:group2_systemOfRecord", true);
    assertFalse(sorGroup2.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(sorGroup2.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(sorGroup2.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(sorGroup2.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(sorGroup2.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(sorGroup2.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(sorGroup2.hasMember(SubjectTestHelper.SUBJ6));
    
    Group sorGroup3 = GroupFinder.findByName(this.grouperSession, "loader:group3_systemOfRecord", true);
    assertFalse(sorGroup3.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(sorGroup3.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(sorGroup3.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(sorGroup3.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(sorGroup3.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(sorGroup3.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(sorGroup3.hasMember(SubjectTestHelper.SUBJ6));

    Group sorGroup4 = GroupFinder.findByName(this.grouperSession, "loader:group4_systemOfRecord", true);
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(sorGroup4.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(sorGroup4.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ6));

    Group sorGroup5 = GroupFinder.findByName(this.grouperSession, "loader:group5_systemOfRecord", false);
    assertNull(sorGroup5);

    Group sorGroup6 = GroupFinder.findByName(this.grouperSession, "loader:group6_systemOfRecord", true);
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(sorGroup6.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(sorGroup6.hasMember(SubjectTestHelper.SUBJ6));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ9));
  }
  
  /**
   * test the loader
   * @throws Exception 
   */
  public void testLoaderFailsafeGroupListManagedGroupsFail2() throws Exception {
    
    // make sure still fails if there are a bunch of empty groups.  that shouldn't lower the percentage
    
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.sqlTable.likeString.removeGroupIfNotUsed", "false");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.failsafe.use", "true");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.failsafe.groupList.managedGroups.maxPercentMembershipsRemove", "59");
    
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    
    TestgrouperLoader group1subj0 = new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ0_ID, null);
    testDataList.add(group1subj0);
    TestgrouperLoader group1subj1 = new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ1_ID, null);
    testDataList.add(group1subj1);
    TestgrouperLoader group2subj1 = new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ1_ID, null);
    testDataList.add(group2subj1);
    TestgrouperLoader group2subj2 = new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ2_ID, null);
    testDataList.add(group2subj2);
    TestgrouperLoader group3subj2 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ2_ID, null);
    testDataList.add(group3subj2);
    TestgrouperLoader group3subj3 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ3_ID, null);
    testDataList.add(group3subj3);
    TestgrouperLoader group4subj3 = new TestgrouperLoader("loader:group4_systemOfRecord", SubjectTestHelper.SUBJ3_ID, null);
    testDataList.add(group4subj3);
    TestgrouperLoader group4subj4 = new TestgrouperLoader("loader:group4_systemOfRecord", SubjectTestHelper.SUBJ4_ID, null);
    testDataList.add(group4subj4);
    TestgrouperLoader group6subj5 = new TestgrouperLoader("loader:group6_systemOfRecord", SubjectTestHelper.SUBJ5_ID, null);
    testDataList.add(group6subj5);
    TestgrouperLoader group6subj6 = new TestgrouperLoader("loader:group6_systemOfRecord", SubjectTestHelper.SUBJ6_ID, null);
    testDataList.add(group6subj6);

    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_TYPES,
        "addIncludeExclude");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%");
    
    Stem loaderStem = StemFinder.findByName(this.grouperSession, "loader", true);
    loaderStem.addChildGroup("group7_systemOfRecord", "group7_systemOfRecord");
    loaderStem.addChildGroup("group8_systemOfRecord", "group8_systemOfRecord");
    loaderStem.addChildGroup("group9_systemOfRecord", "group9_systemOfRecord");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    Group overallGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1", true);
    assertTrue(overallGroup1.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(overallGroup1.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ6));
    
    Group overallGroup2 = GroupFinder.findByName(this.grouperSession, "loader:group2", true);
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(overallGroup2.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(overallGroup2.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ6));
    
    Group overallGroup3 = GroupFinder.findByName(this.grouperSession, "loader:group3", true);
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ6));

    Group overallGroup4 = GroupFinder.findByName(this.grouperSession, "loader:group4", true);
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(overallGroup4.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(overallGroup4.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ6));

    Group overallGroup5 = GroupFinder.findByName(this.grouperSession, "loader:group5", false);
    assertNull(overallGroup5);
    
    //lets use the includes/excludes for group6
    Group group6includes = GroupFinder.findByName(this.grouperSession, "loader:group6_includes", true);
    group6includes.addMember(SubjectTestHelper.SUBJ9);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    Group overallGroup6 = GroupFinder.findByName(this.grouperSession, "loader:group6", true);
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ6));
    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ9));

    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group1_systemOfRecord'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group2_systemOfRecord'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group3_systemOfRecord'").executeUpdate();
    
    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
      fail("Didn't throw exception");
    } catch (RuntimeException e) {
      // ok
    }
    
    // verify
    Group sorGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1_systemOfRecord", true);
    assertTrue(sorGroup1.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(sorGroup1.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(sorGroup1.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(sorGroup1.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(sorGroup1.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(sorGroup1.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(sorGroup1.hasMember(SubjectTestHelper.SUBJ6));
    
    Group sorGroup2 = GroupFinder.findByName(this.grouperSession, "loader:group2_systemOfRecord", true);
    assertFalse(sorGroup2.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(sorGroup2.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(sorGroup2.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(sorGroup2.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(sorGroup2.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(sorGroup2.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(sorGroup2.hasMember(SubjectTestHelper.SUBJ6));
    
    Group sorGroup3 = GroupFinder.findByName(this.grouperSession, "loader:group3_systemOfRecord", true);
    assertFalse(sorGroup3.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(sorGroup3.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(sorGroup3.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(sorGroup3.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(sorGroup3.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(sorGroup3.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(sorGroup3.hasMember(SubjectTestHelper.SUBJ6));

    Group sorGroup4 = GroupFinder.findByName(this.grouperSession, "loader:group4_systemOfRecord", true);
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(sorGroup4.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(sorGroup4.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ6));

    Group sorGroup5 = GroupFinder.findByName(this.grouperSession, "loader:group5_systemOfRecord", false);
    assertNull(sorGroup5);

    Group sorGroup6 = GroupFinder.findByName(this.grouperSession, "loader:group6_systemOfRecord", true);
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(sorGroup6.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(sorGroup6.hasMember(SubjectTestHelper.SUBJ6));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ9));
  }
  
  /**
   * test the loader
   * @throws Exception 
   */
  public void testLoaderFailsafeGroupListManagedGroupsOK3() throws Exception {
    
    // the current code will not use the fail safe if the group table gets truncated but also doesn't 
    // do anything in that case.  so no fail safe needed.  but adding a check just in case that logic
    // changes in the future and we need to adjust the fail safe.
    
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.failsafe.use", "true");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.failsafe.groupList.managedGroups.maxPercentMembershipsRemove", "59");
    
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    
    TestgrouperLoader group1subj0 = new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ0_ID, null);
    testDataList.add(group1subj0);
    TestgrouperLoader group1subj1 = new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ1_ID, null);
    testDataList.add(group1subj1);
    TestgrouperLoader group2subj1 = new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ1_ID, null);
    testDataList.add(group2subj1);
    TestgrouperLoader group2subj2 = new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ2_ID, null);
    testDataList.add(group2subj2);
    TestgrouperLoader group3subj2 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ2_ID, null);
    testDataList.add(group3subj2);
    TestgrouperLoader group3subj3 = new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ3_ID, null);
    testDataList.add(group3subj3);
    TestgrouperLoader group4subj3 = new TestgrouperLoader("loader:group4_systemOfRecord", SubjectTestHelper.SUBJ3_ID, null);
    testDataList.add(group4subj3);
    TestgrouperLoader group4subj4 = new TestgrouperLoader("loader:group4_systemOfRecord", SubjectTestHelper.SUBJ4_ID, null);
    testDataList.add(group4subj4);
    TestgrouperLoader group6subj5 = new TestgrouperLoader("loader:group6_systemOfRecord", SubjectTestHelper.SUBJ5_ID, null);
    testDataList.add(group6subj5);
    TestgrouperLoader group6subj6 = new TestgrouperLoader("loader:group6_systemOfRecord", SubjectTestHelper.SUBJ6_ID, null);
    testDataList.add(group6subj6);
    
    TestgrouperLoaderGroups group1meta = new TestgrouperLoaderGroups("loader:group1_systemOfRecord", 
        "The loader:group 1 system of record", "This is the first group");
    testDataList.add(group1meta);
    TestgrouperLoaderGroups group2meta = new TestgrouperLoaderGroups("loader:group2_systemOfRecord", 
        "The loader:group 2 system of record", null);
    testDataList.add(group2meta);
    TestgrouperLoaderGroups group3meta = new TestgrouperLoaderGroups("loader:group3_systemOfRecord", 
        "The loader:group3_systemOfRecord", "This is the third group");
    testDataList.add(group3meta);
    TestgrouperLoaderGroups group4meta = new TestgrouperLoaderGroups("loader:group4_systemOfRecord", 
        "The loader:group4_systemOfRecord", "This is the forth group");
    testDataList.add(group4meta);
    TestgrouperLoaderGroups group6meta = new TestgrouperLoaderGroups("loader:group6_systemOfRecord", 
        "The loader:group6_systemOfRecord", "This is the sixth group");
    testDataList.add(group6meta);
    TestgrouperLoaderGroups group7meta = new TestgrouperLoaderGroups("loader:group7_systemOfRecord", 
        "The loader:group7_systemOfRecord", "This is the seventh group");
    testDataList.add(group7meta);

    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_TYPES,
        "addIncludeExclude");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description from testgrouper_loader_groups");
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    Group overallGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1", true);
    assertTrue(overallGroup1.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(overallGroup1.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup1.hasMember(SubjectTestHelper.SUBJ6));
    
    Group overallGroup2 = GroupFinder.findByName(this.grouperSession, "loader:group2", true);
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(overallGroup2.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(overallGroup2.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup2.hasMember(SubjectTestHelper.SUBJ6));
    
    Group overallGroup3 = GroupFinder.findByName(this.grouperSession, "loader:group3", true);
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup3.hasMember(SubjectTestHelper.SUBJ6));

    Group overallGroup4 = GroupFinder.findByName(this.grouperSession, "loader:group4", true);
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(overallGroup4.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(overallGroup4.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(overallGroup4.hasMember(SubjectTestHelper.SUBJ6));

    Group overallGroup5 = GroupFinder.findByName(this.grouperSession, "loader:group5", false);
    assertNull(overallGroup5);
    
    //lets use the includes/excludes for group6
    Group group6includes = GroupFinder.findByName(this.grouperSession, "loader:group6_includes", true);
    group6includes.addMember(SubjectTestHelper.SUBJ9);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    Group overallGroup6 = GroupFinder.findByName(this.grouperSession, "loader:group6", true);
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(overallGroup6.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ6));
    assertTrue(overallGroup6.hasMember(SubjectTestHelper.SUBJ9));

    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoaderGroups").executeUpdate();
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);
    
    // verify
    Group sorGroup1 = GroupFinder.findByName(this.grouperSession, "loader:group1_systemOfRecord", true);
    assertTrue(sorGroup1.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(sorGroup1.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(sorGroup1.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(sorGroup1.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(sorGroup1.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(sorGroup1.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(sorGroup1.hasMember(SubjectTestHelper.SUBJ6));
    
    Group sorGroup2 = GroupFinder.findByName(this.grouperSession, "loader:group2_systemOfRecord", true);
    assertFalse(sorGroup2.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(sorGroup2.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(sorGroup2.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(sorGroup2.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(sorGroup2.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(sorGroup2.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(sorGroup2.hasMember(SubjectTestHelper.SUBJ6));
    
    Group sorGroup3 = GroupFinder.findByName(this.grouperSession, "loader:group3_systemOfRecord", true);
    assertFalse(sorGroup3.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(sorGroup3.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(sorGroup3.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(sorGroup3.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(sorGroup3.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(sorGroup3.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(sorGroup3.hasMember(SubjectTestHelper.SUBJ6));

    Group sorGroup4 = GroupFinder.findByName(this.grouperSession, "loader:group4_systemOfRecord", true);
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(sorGroup4.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(sorGroup4.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(sorGroup4.hasMember(SubjectTestHelper.SUBJ6));

    Group sorGroup5 = GroupFinder.findByName(this.grouperSession, "loader:group5_systemOfRecord", false);
    assertNull(sorGroup5);

    Group sorGroup6 = GroupFinder.findByName(this.grouperSession, "loader:group6_systemOfRecord", true);
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(sorGroup6.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(sorGroup6.hasMember(SubjectTestHelper.SUBJ6));
    assertFalse(sorGroup6.hasMember(SubjectTestHelper.SUBJ9));
  }
  
  /**
   * test the loader
   * @throws Exception 
   */
  public void testIncrementalLoaderSimpleSubjectId() throws Exception {
    
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ0_ID, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ1_ID, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ2_ID, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ3_ID, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ4_ID, null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:group1", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col2 as SUBJECT_ID from testgrouper_loader");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));

    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col2='test.subject.0'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col2='test.subject.1'").executeUpdate();

    testDataList = new ArrayList<TestgrouperLoader>();
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ5_ID, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ6_ID, null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
    
    List<TestgrouperIncrementalLoader> testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();    
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(1, SubjectTestHelper.SUBJ0_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(2, null, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(3, SubjectTestHelper.SUBJ1_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(4, SubjectTestHelper.SUBJ5_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(5, SubjectTestHelper.SUBJ6_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(6, null, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);
    
    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");
    
    // verify
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));
  }
  
  /**
   * test the loader
   * @throws Exception 
   */
  public void testIncrementalLoaderSimpleSubjectIdFailsafe() throws Exception {
    
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ0_ID, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ1_ID, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ2_ID, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ3_ID, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ4_ID, null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:group1", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_FAILSAFE_USE, "T");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_GROUP_PERCENT_REMOVE, "20");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_OVERALL_PERCENT_GROUPS_REMOVE, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MAX_OVERALL_PERCENT_MEMBERSHIPS_REMOVE, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_GROUP_SIZE, "2");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_MANAGED_GROUPS, "-1");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_MIN_OVERALL_NUMBER_OF_MEMBERS, "-1");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));

    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col2='test.subject.0'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col2='test.subject.1'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col2='test.subject.2'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col2='test.subject.3'").executeUpdate();

    try {
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
      fail("Should be failsafe");
    } catch (Exception e) {
      // good
    }
    
    testDataList = new ArrayList<TestgrouperLoader>();
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ5_ID, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ6_ID, null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
    
    List<TestgrouperIncrementalLoader> testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();    
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(1, SubjectTestHelper.SUBJ0_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(2, null, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(3, SubjectTestHelper.SUBJ1_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(4, SubjectTestHelper.SUBJ5_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(5, SubjectTestHelper.SUBJ6_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(6, null, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);
    
    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");
    
    // verify nothing changed due to failsafe
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));
  }
  
  /**
   * test the loader
   * @throws Exception 
   */
  public void testIncrementalLoaderSimpleSubjectIdWithAndGroups() throws Exception {
    
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ0_ID, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ1_ID, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ2_ID, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ3_ID, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ4_ID, null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
    
    Group andGroup1 = Group.saveGroup(this.grouperSession, null, null, "loader:andgroup1", null, null, null, true);
    andGroup1.addMember(SubjectTestHelper.SUBJ0);
    andGroup1.addMember(SubjectTestHelper.SUBJ1);
    andGroup1.addMember(SubjectTestHelper.SUBJ2);
    andGroup1.addMember(SubjectTestHelper.SUBJ3);
    andGroup1.addMember(SubjectTestHelper.SUBJ4);
    andGroup1.addMember(SubjectTestHelper.SUBJ5);
    andGroup1.addMember(SubjectTestHelper.SUBJ6);
    andGroup1.addMember(SubjectTestHelper.SUBJ7);
    andGroup1.addMember(SubjectTestHelper.SUBJ8);
    andGroup1.addMember(SubjectTestHelper.SUBJ9);
    Group andGroup2 = Group.saveGroup(this.grouperSession, null, null, "loader:andgroup2", null, null, null, true);
    andGroup2.addMember(SubjectTestHelper.SUBJ0);
    andGroup2.addMember(SubjectTestHelper.SUBJ2);
    andGroup2.addMember(SubjectTestHelper.SUBJ4);
    andGroup2.addMember(SubjectTestHelper.SUBJ6);
    andGroup2.addMember(SubjectTestHelper.SUBJ8);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:group1", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col2 as SUBJECT_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_AND_GROUPS, "loader:andgroup1,loader:andgroup2");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ7));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ8));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ9));

    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col2='test.subject.0'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col2='test.subject.1'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col2='test.subject.2'").executeUpdate();

    testDataList = new ArrayList<TestgrouperLoader>();
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ5_ID, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ6_ID, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ7_ID, null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
    
    List<TestgrouperIncrementalLoader> testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();    
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(1, SubjectTestHelper.SUBJ0_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(2, SubjectTestHelper.SUBJ1_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(3, SubjectTestHelper.SUBJ2_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(4, SubjectTestHelper.SUBJ3_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(5, SubjectTestHelper.SUBJ4_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(6, SubjectTestHelper.SUBJ5_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(7, SubjectTestHelper.SUBJ6_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(8, SubjectTestHelper.SUBJ7_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(9, SubjectTestHelper.SUBJ8_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(10, SubjectTestHelper.SUBJ9_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);
    
    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");
    
    // verify
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ7));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ8));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ9));
  }
  
  /**
   * test the loader
   * @throws Exception 
   */
  public void testIncrementalLoaderSimpleSubjectIdAndSource() throws Exception {
    
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ0_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ1_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ2_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ3_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ4_ID, "jdbc"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:group1", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col2 as SUBJECT_ID, col3 as SUBJECT_SOURCE_ID from testgrouper_loader");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));

    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col2='test.subject.0'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col2='test.subject.1'").executeUpdate();

    testDataList = new ArrayList<TestgrouperLoader>();
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ5_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ6_ID, "jdbc"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
    
    List<TestgrouperIncrementalLoader> testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();    
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(1, SubjectTestHelper.SUBJ0_ID, null, null, "jdbc", "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(2, SubjectTestHelper.SUBJ1_ID, null, null, "jdbc", "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(3, SubjectTestHelper.SUBJ5_ID, null, null, "jdbc", "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(4, SubjectTestHelper.SUBJ6_ID, null, null, "jdbc", "loader:group1", System.currentTimeMillis(), null));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);
    
    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");
    
    // verify
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));
  }
  
  /**
   * test the loader
   * @throws Exception 
   */
  public void testIncrementalLoaderSimpleSubjectIdAndSourceCaseInsensitive() throws Exception {
    
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.caseInsensitiveSubjectLookupsInDataSource", "true");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    GrouperLoaderIncrementalJob.testingWithCaseInSensitiveSubjectSource = true;
    
    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    
    testDataList.add(new TestgrouperLoader("loader:group1", "test.subject.0", "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1", "test.subject.1", "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1", "test.subject.2", "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1", "test.subject.3", "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1", "test.subject.4", "jdbc"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:group1", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col2 as SUBJECT_ID, col3 as SUBJECT_SOURCE_ID from testgrouper_loader");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));

    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col2='test.subject.0'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col2='test.subject.1'").executeUpdate();

    testDataList = new ArrayList<TestgrouperLoader>();
    testDataList.add(new TestgrouperLoader("loader:group1", "test.subject.5", "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1", "test.subject.6", "jdbc"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
    
    List<TestgrouperIncrementalLoader> testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();    
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(1, "TEst.subject.0", null, null, "jdbc", "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(2, "TEst.subject.1", null, null, "jdbc", "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(3, "TEst.subject.5", null, null, "jdbc", "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(4, "TEst.subject.6", null, null, "jdbc", "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(5, "TEst.subject.2", null, null, "jdbc", "loader:group1", System.currentTimeMillis(), null));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);
    
    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");
    
    // verify
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
    
    // make sure subjects aren't removed
    testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();    
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(6, "TEst.subject.0", null, null, "jdbc", "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(7, "TEst.subject.1", null, null, "jdbc", "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(8, "TEst.subject.5", null, null, "jdbc", "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(9, "TEst.subject.6", null, null, "jdbc", "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(10, "TEst.subject.2", null, null, "jdbc", "loader:group1", System.currentTimeMillis(), null));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);
    
    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");
    
    // verify
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
  }
  
  /**
   * test the loader
   * @throws Exception 
   */
  public void testIncrementalLoaderSimpleSubjectIdentifier() throws Exception {
    
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ0_IDENTIFIER, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ1_IDENTIFIER, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ2_IDENTIFIER, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ3_IDENTIFIER, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ4_IDENTIFIER, null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:group1", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col2 as SUBJECT_IDENTIFIER from testgrouper_loader");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));

    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col2='id.test.subject.0'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col2='id.test.subject.1'").executeUpdate();

    testDataList = new ArrayList<TestgrouperLoader>();
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ5_IDENTIFIER, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ6_IDENTIFIER, null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
    
    List<TestgrouperIncrementalLoader> testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();    
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(1, null, SubjectTestHelper.SUBJ0_IDENTIFIER, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(2, null, SubjectTestHelper.SUBJ1_IDENTIFIER, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(3, null, SubjectTestHelper.SUBJ5_IDENTIFIER, null, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(4, null, SubjectTestHelper.SUBJ6_IDENTIFIER, null, null, "loader:group1", System.currentTimeMillis(), null));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);
    
    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");
    
    // verify
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));
  }
  
  /**
   * test the loader
   * @throws Exception 
   */
  public void testIncrementalLoaderSimpleSubjectIdOrIdentifier() throws Exception {
    
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ0_ID, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ1_IDENTIFIER, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ2_ID, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ3_IDENTIFIER, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ4_ID, null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:group1", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col2 as SUBJECT_ID_OR_IDENTIFIER from testgrouper_loader");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ4));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));

    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col2='test.subject.0'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col2='id.test.subject.1'").executeUpdate();

    testDataList = new ArrayList<TestgrouperLoader>();
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ5_IDENTIFIER, null));
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ6_ID, null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
    
    List<TestgrouperIncrementalLoader> testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();    
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(1, null, null, SubjectTestHelper.SUBJ0_ID, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(2, null, null, SubjectTestHelper.SUBJ1_IDENTIFIER, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(3, null, null, SubjectTestHelper.SUBJ5_IDENTIFIER, null, "loader:group1", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(4, null, null, SubjectTestHelper.SUBJ6_ID, null, "loader:group1", System.currentTimeMillis(), null));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);
    
    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");
    
    // verify
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ6));
  }
  
  /**
   * test the loader
   * @throws Exception 
   */
  public void testIncrementalLoaderListSubjectIdAndSourceId() throws Exception {
    
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ0_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ1_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ2_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group2x", SubjectTestHelper.SUBJ2_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group2x", SubjectTestHelper.SUBJ3_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group3x", SubjectTestHelper.SUBJ3_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group3x", SubjectTestHelper.SUBJ4_ID, "jdbc"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:owner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID, col3 as SUBJECT_SOURCE_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%x");
    Group groupOther = Group.saveGroup(this.grouperSession, null, null, "loader:groupOther", null, null, null, true);

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    
    Group group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    Group group2x = GroupFinder.findByName(grouperSession, "loader:group2x", true);
    Group group3x = GroupFinder.findByName(grouperSession, "loader:group3x", true);
    
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(group3x.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(group3x.hasMember(SubjectTestHelper.SUBJ4));
    
    groupOther.addMember(SubjectTestHelper.SUBJ0);
    groupOther.addMember(SubjectTestHelper.SUBJ1);
    groupOther.addMember(SubjectTestHelper.SUBJ2);
    groupOther.addMember(SubjectTestHelper.SUBJ3);


    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group1x' and col2='test.subject.0'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group3x'").executeUpdate();

    testDataList = new ArrayList<TestgrouperLoader>();
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ5_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ6_ID, "jdbc"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
    
    List<TestgrouperIncrementalLoader> testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();    
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(1, SubjectTestHelper.SUBJ0_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(2, SubjectTestHelper.SUBJ3_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(3, SubjectTestHelper.SUBJ4_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(4, SubjectTestHelper.SUBJ5_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(5, SubjectTestHelper.SUBJ6_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);
    
    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");
    
    // verify
    assertFalse(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ6));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(group3x.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(group3x.hasMember(SubjectTestHelper.SUBJ4));
    
    // make sure we're not killing off other memberships
    assertTrue(groupOther.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groupOther.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(groupOther.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(groupOther.hasMember(SubjectTestHelper.SUBJ3));
  }
  
  /**
   * GRP-7184/GRP-7326: if the loader's group query has to run on the loader's own connection
   * because that is not grouper's database, the incremental loader should run it there and match
   * the group names it returns against grouper in batches, and only run that query once per run
   * @throws Exception
   */
  public void testIncrementalLoaderListGroupQueryOnLoaderSource() throws Exception {

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    // act like the loader's tables are on another database, and batch the group names two at a
    // time so more than one batch is used for the three groups below
    GrouperLoaderIncrementalJob.testingRunGroupQueryOnLoaderSource = true;
    GrouperLoaderIncrementalJob.testingGroupNameBatchSize = 2;

    List<TestgrouperLoaderGroups> testGroupList = new ArrayList<TestgrouperLoaderGroups>();
    testGroupList.add(new TestgrouperLoaderGroups("loader:group1x", "loader:group1x", "group1x"));
    testGroupList.add(new TestgrouperLoaderGroups("loader:group2x", "loader:group2x", "group2x"));
    testGroupList.add(new TestgrouperLoaderGroups("loader:group3x", "loader:group3x", "group3x"));
    HibernateSession.byObjectStatic().saveOrUpdate(testGroupList);

    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();

    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ0_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ1_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ2_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group2x", SubjectTestHelper.SUBJ2_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group2x", SubjectTestHelper.SUBJ3_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group3x", SubjectTestHelper.SUBJ3_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group3x", SubjectTestHelper.SUBJ4_ID, "jdbc"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:owner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID, col3 as SUBJECT_SOURCE_ID from testgrouper_loader");
    // a group query and no groups like string, so the group names can only come from the query
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description from testgrouper_loader_groups");
    Group groupOther = Group.saveGroup(this.grouperSession, null, null, "loader:groupOther", null, null, null, true);

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    Group group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    Group group2x = GroupFinder.findByName(grouperSession, "loader:group2x", true);
    Group group3x = GroupFinder.findByName(grouperSession, "loader:group3x", true);

    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(group3x.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(group3x.hasMember(SubjectTestHelper.SUBJ4));

    groupOther.addMember(SubjectTestHelper.SUBJ0);
    groupOther.addMember(SubjectTestHelper.SUBJ1);
    groupOther.addMember(SubjectTestHelper.SUBJ2);
    groupOther.addMember(SubjectTestHelper.SUBJ3);

    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group1x' and col2='test.subject.0'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group3x'").executeUpdate();

    testDataList = new ArrayList<TestgrouperLoader>();
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ5_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ6_ID, "jdbc"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    List<TestgrouperIncrementalLoader> testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(1, SubjectTestHelper.SUBJ0_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(2, SubjectTestHelper.SUBJ3_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(3, SubjectTestHelper.SUBJ4_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(4, SubjectTestHelper.SUBJ5_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(5, SubjectTestHelper.SUBJ6_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);

    GrouperLoaderIncrementalJob.testingGroupQueryOnLoaderSourceCount = 0;

    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");

    // verify
    assertFalse(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ6));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(group3x.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(group3x.hasMember(SubjectTestHelper.SUBJ4));

    // make sure we're not killing off other memberships
    assertTrue(groupOther.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groupOther.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(groupOther.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(groupOther.hasMember(SubjectTestHelper.SUBJ3));

    // five rows were processed, but the group query only runs once for the job run
    assertEquals(1, GrouperLoaderIncrementalJob.testingGroupQueryOnLoaderSourceCount);
  }

  /**
   * test the loader
   * @throws Exception 
   */
  public void testIncrementalLoaderListSubjectIdAndSourceIdCaseInsensitive() throws Exception {
    
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.caseInsensitiveSubjectLookupsInDataSource", "true");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    GrouperLoaderIncrementalJob.testingWithCaseInSensitiveSubjectSource = true;

    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ0_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ1_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ2_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group2x", SubjectTestHelper.SUBJ2_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group2x", SubjectTestHelper.SUBJ3_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group3x", SubjectTestHelper.SUBJ3_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group3x", SubjectTestHelper.SUBJ4_ID, "jdbc"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:owner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID, col3 as SUBJECT_SOURCE_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%x");
    Group groupOther = Group.saveGroup(this.grouperSession, null, null, "loader:groupOther", null, null, null, true);

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    
    Group group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    Group group2x = GroupFinder.findByName(grouperSession, "loader:group2x", true);
    Group group3x = GroupFinder.findByName(grouperSession, "loader:group3x", true);
    
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(group3x.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(group3x.hasMember(SubjectTestHelper.SUBJ4));
    
    groupOther.addMember(SubjectTestHelper.SUBJ0);
    groupOther.addMember(SubjectTestHelper.SUBJ1);
    groupOther.addMember(SubjectTestHelper.SUBJ2);
    groupOther.addMember(SubjectTestHelper.SUBJ3);


    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group1x' and col2='test.subject.0'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group3x'").executeUpdate();

    testDataList = new ArrayList<TestgrouperLoader>();
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ5_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ6_ID, "jdbc"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
    
    List<TestgrouperIncrementalLoader> testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();    
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(1, "TEst.subject.0", null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(2, "TEst.subject.3", null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(3, "TEst.subject.4", null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(4, "TEst.subject.5", null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(5, "TEst.subject.6", null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);
    
    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");
    
    // verify
    assertFalse(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ6));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(group3x.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(group3x.hasMember(SubjectTestHelper.SUBJ4));
    
    // make sure we're not killing off other memberships
    assertTrue(groupOther.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groupOther.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(groupOther.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(groupOther.hasMember(SubjectTestHelper.SUBJ3));
    
    // make sure nothing gets removed
    testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();    
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(6, "TEst.subject.0", null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(7, "TEst.subject.3", null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(8, "TEst.subject.4", null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(9, "TEst.subject.5", null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(10, "TEst.subject.6", null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);
    
    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");
    
    // verify
    assertFalse(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ6));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(group3x.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(group3x.hasMember(SubjectTestHelper.SUBJ4));
    
    // make sure we're not killing off other memberships
    assertTrue(groupOther.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groupOther.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(groupOther.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(groupOther.hasMember(SubjectTestHelper.SUBJ3));
  }
  
  
  /**
   * test the loader
   * @throws Exception 
   */
  public void testIncrementalLoaderListSubjectIdentifierWithAndGroups() throws Exception {
    
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");    
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ0_IDENTIFIER, null));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ1_IDENTIFIER, null));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ2_IDENTIFIER, null));
    testDataList.add(new TestgrouperLoader("loader:group2x", SubjectTestHelper.SUBJ2_IDENTIFIER, null));
    testDataList.add(new TestgrouperLoader("loader:group2x", SubjectTestHelper.SUBJ3_IDENTIFIER, null));
    testDataList.add(new TestgrouperLoader("loader:group3x", SubjectTestHelper.SUBJ3_IDENTIFIER, null));
    testDataList.add(new TestgrouperLoader("loader:group3x", SubjectTestHelper.SUBJ4_IDENTIFIER, null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group andGroup1 = Group.saveGroup(this.grouperSession, null, null, "loader:andgroup1", null, null, null, true);
    andGroup1.addMember(SubjectTestHelper.SUBJ0);
    andGroup1.addMember(SubjectTestHelper.SUBJ1);
    andGroup1.addMember(SubjectTestHelper.SUBJ2);
    andGroup1.addMember(SubjectTestHelper.SUBJ3);
    andGroup1.addMember(SubjectTestHelper.SUBJ4);
    andGroup1.addMember(SubjectTestHelper.SUBJ5);
    andGroup1.addMember(SubjectTestHelper.SUBJ6);
    andGroup1.addMember(SubjectTestHelper.SUBJ7);
    andGroup1.addMember(SubjectTestHelper.SUBJ8);
    andGroup1.addMember(SubjectTestHelper.SUBJ9);
    Group andGroup2 = Group.saveGroup(this.grouperSession, null, null, "loader:andgroup2", null, null, null, true);
    andGroup2.addMember(SubjectTestHelper.SUBJ0);
    andGroup2.addMember(SubjectTestHelper.SUBJ2);
    andGroup2.addMember(SubjectTestHelper.SUBJ4);
    andGroup2.addMember(SubjectTestHelper.SUBJ6);
    andGroup2.addMember(SubjectTestHelper.SUBJ8);
    
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:owner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as GROUP_NAME, col2 as SUBJECT_IDENTIFIER from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%x");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_AND_GROUPS, "loader:andgroup1,loader:andgroup2");
    Group groupOther = Group.saveGroup(this.grouperSession, null, null, "loader:groupOther", null, null, null, true);

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    
    Group group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    Group group2x = GroupFinder.findByName(grouperSession, "loader:group2x", true);
    Group group3x = GroupFinder.findByName(grouperSession, "loader:group3x", true);
    
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(group2x.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(group3x.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(group3x.hasMember(SubjectTestHelper.SUBJ4));
    
    groupOther.addMember(SubjectTestHelper.SUBJ0);
    groupOther.addMember(SubjectTestHelper.SUBJ1);
    groupOther.addMember(SubjectTestHelper.SUBJ2);
    groupOther.addMember(SubjectTestHelper.SUBJ3);


    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group1x' and col2='id.test.subject.0'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group3x'").executeUpdate();

    testDataList = new ArrayList<TestgrouperLoader>();
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ5_IDENTIFIER, null));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ6_IDENTIFIER, null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
    
    List<TestgrouperIncrementalLoader> testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();    
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(1, null, SubjectTestHelper.SUBJ0_IDENTIFIER, null, null, "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(2, null, SubjectTestHelper.SUBJ3_IDENTIFIER, null, null, "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(3, null, SubjectTestHelper.SUBJ4_IDENTIFIER, null, null, "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(4, null, SubjectTestHelper.SUBJ5_IDENTIFIER, null, null, "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(5, null, SubjectTestHelper.SUBJ6_IDENTIFIER, null, null, "loader:owner", System.currentTimeMillis(), null));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);
    
    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");
    
    // verify
    assertFalse(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(group1x.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ6));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ2));
    assertFalse(group2x.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(group3x.hasMember(SubjectTestHelper.SUBJ3));
    assertFalse(group3x.hasMember(SubjectTestHelper.SUBJ4));
    
    // make sure we're not killing off other memberships
    assertTrue(groupOther.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(groupOther.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(groupOther.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(groupOther.hasMember(SubjectTestHelper.SUBJ3));
  }
  
  public void testGroupRename() throws Exception {
    Scheduler scheduler = GrouperLoader.schedulerFactory().getScheduler();

    try {
      List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
      
      testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ0_ID, null));
      HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
  
      Group loaderGroup1 = Group.saveGroup(this.grouperSession, null, null, "loader:group1", null, null, null, true);
      loaderGroup1.addType(GroupTypeFinder.find("grouperLoader", true));
      loaderGroup1.setAttribute(GrouperLoader.GROUPER_LOADER_TYPE, "SQL_SIMPLE");
      loaderGroup1.setAttribute(GrouperLoader.GROUPER_LOADER_DB_NAME, "grouper");
      loaderGroup1.setAttribute(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, "CRON");
      loaderGroup1.setAttribute(GrouperLoader.GROUPER_LOADER_QUARTZ_CRON, "0 41 3 * * ?");
      loaderGroup1.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, "select col2 as SUBJECT_ID from testgrouper_loader where col1='loader:group1'");
      
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup1);
      GrouperLoaderType.validateAndScheduleSqlLoad(loaderGroup1, null, false);
      
      JobKey jobKey = new JobKey("SQL_SIMPLE__loader:group1__" + loaderGroup1.getUuid());
      JobDetail jobDetails = scheduler.getJobDetail(jobKey);
      assertNotNull(jobDetails);
      scheduler.pauseJob(jobKey);
      
      assertEquals(1, scheduler.getTriggersOfJob(jobKey).size());
      Trigger trigger = scheduler.getTriggersOfJob(jobKey).get(0);
      Trigger.TriggerState triggerState = scheduler.getTriggerState(trigger.getKey());
      assertEquals("triggerFor_SQL_SIMPLE__loader:group1__" + loaderGroup1.getUuid(), trigger.getKey().getName());
      assertEquals("0 41 3 * * ?", ((CronTrigger)trigger).getCronExpression());
      assertEquals(Trigger.TriggerState.PAUSED, triggerState);
      
      assertEquals(1, (int)HibernateSession.bySqlStatic().select(int.class, "select count(1) from grouper_loader_log where job_name = 'SQL_SIMPLE__loader:group1__" + loaderGroup1.getUuid() + "'"));
      
      loaderGroup1.setExtension("group1x");
      loaderGroup1.store();

      jobDetails = scheduler.getJobDetail(jobKey);
      assertNull(jobDetails);
      
      jobKey = new JobKey("SQL_SIMPLE__loader:group1x__" + loaderGroup1.getUuid());
      jobDetails = scheduler.getJobDetail(jobKey);
      assertNotNull(jobDetails);
      
      assertEquals(1, scheduler.getTriggersOfJob(jobKey).size());
      trigger = scheduler.getTriggersOfJob(jobKey).get(0);
      triggerState = scheduler.getTriggerState(trigger.getKey());
      assertEquals("triggerFor_SQL_SIMPLE__loader:group1x__" + loaderGroup1.getUuid(), trigger.getKey().getName());
      assertEquals("0 41 3 * * ?", ((CronTrigger)trigger).getCronExpression());
      assertEquals(Trigger.TriggerState.PAUSED, triggerState);
      
      assertEquals(1, (int)HibernateSession.bySqlStatic().select(int.class, "select count(1) from grouper_loader_log where job_name = 'SQL_SIMPLE__loader:group1x__" + loaderGroup1.getUuid() + "'"));
    } finally {      
      for (JobKey jobKey : scheduler.getJobKeys(GroupMatcher.jobGroupEquals("DEFAULT"))) {
        
        String jobName = jobKey.getName();
        
        if ((jobName.startsWith(GrouperLoaderType.SQL_SIMPLE.name() + "__") ||
            jobName.startsWith(GrouperLoaderType.SQL_GROUP_LIST.name() + "__"))) {
          scheduler.deleteJob(new JobKey(jobName));
        }
      }

      GrouperLoader.schedulerFactory().getScheduler().shutdown(true);
    }
  }
  
  /**
   * test the loader
   * @throws Exception 
   */
  public void testIncrementalLoaderSimpleFullSyncThreshold() throws Exception {

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.fullSyncThreshold", "4");

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    try {
      List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
      
      testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ0_ID, null));
      testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ1_ID, null));
      testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ2_ID, null));
      testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ3_ID, null));
      testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ4_ID, null));
      testDataList.add(new TestgrouperLoader("loader:group2", SubjectTestHelper.SUBJ0_ID, null));
      testDataList.add(new TestgrouperLoader("loader:group2", SubjectTestHelper.SUBJ1_ID, null));
      testDataList.add(new TestgrouperLoader("loader:group2", SubjectTestHelper.SUBJ2_ID, null));
      testDataList.add(new TestgrouperLoader("loader:group2", SubjectTestHelper.SUBJ3_ID, null));
      testDataList.add(new TestgrouperLoader("loader:group2", SubjectTestHelper.SUBJ4_ID, null));
      HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
  
      Group loaderGroup1 = Group.saveGroup(this.grouperSession, null, null, "loader:group1", null, null, null, true);
      loaderGroup1.addType(GroupTypeFinder.find("grouperLoader", true));
      loaderGroup1.setAttribute(GrouperLoader.GROUPER_LOADER_TYPE, "SQL_SIMPLE");
      loaderGroup1.setAttribute(GrouperLoader.GROUPER_LOADER_DB_NAME, "grouper");
      loaderGroup1.setAttribute(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, "START_TO_START_INTERVAL");
      loaderGroup1.setAttribute(GrouperLoader.GROUPER_LOADER_INTERVAL_SECONDS, "300000");
      loaderGroup1.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, "select col2 as SUBJECT_ID from testgrouper_loader where col1='loader:group1'");
      
      Group loaderGroup2 = Group.saveGroup(this.grouperSession, null, null, "loader:group2", null, null, null, true);
      loaderGroup2.addType(GroupTypeFinder.find("grouperLoader", true));
      loaderGroup2.setAttribute(GrouperLoader.GROUPER_LOADER_TYPE, "SQL_SIMPLE");
      loaderGroup2.setAttribute(GrouperLoader.GROUPER_LOADER_DB_NAME, "grouper");
      loaderGroup2.setAttribute(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, "START_TO_START_INTERVAL");
      loaderGroup2.setAttribute(GrouperLoader.GROUPER_LOADER_INTERVAL_SECONDS, "300000");
      loaderGroup2.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, "select col2 as SUBJECT_ID from testgrouper_loader where col1='loader:group2'");
  
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup1);
      GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup2);
      GrouperLoaderType.validateAndScheduleSqlLoad(loaderGroup1, null, false);
      GrouperLoaderType.validateAndScheduleSqlLoad(loaderGroup2, null, false);
      
      assertTrue(loaderGroup1.hasMember(SubjectTestHelper.SUBJ0));
      assertTrue(loaderGroup1.hasMember(SubjectTestHelper.SUBJ1));
      assertTrue(loaderGroup1.hasMember(SubjectTestHelper.SUBJ2));
      assertTrue(loaderGroup1.hasMember(SubjectTestHelper.SUBJ3));
      assertTrue(loaderGroup1.hasMember(SubjectTestHelper.SUBJ4));
      assertFalse(loaderGroup1.hasMember(SubjectTestHelper.SUBJ5));
      assertFalse(loaderGroup1.hasMember(SubjectTestHelper.SUBJ6));
      assertTrue(loaderGroup2.hasMember(SubjectTestHelper.SUBJ0));
      assertTrue(loaderGroup2.hasMember(SubjectTestHelper.SUBJ1));
      assertTrue(loaderGroup2.hasMember(SubjectTestHelper.SUBJ2));
      assertTrue(loaderGroup2.hasMember(SubjectTestHelper.SUBJ3));
      assertTrue(loaderGroup2.hasMember(SubjectTestHelper.SUBJ4));
      assertFalse(loaderGroup2.hasMember(SubjectTestHelper.SUBJ5));
      assertFalse(loaderGroup2.hasMember(SubjectTestHelper.SUBJ6));
  
      HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group1' and col2='test.subject.0'").executeUpdate();
      HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group1' and col2='test.subject.1'").executeUpdate();
      HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group2' and col2='test.subject.0'").executeUpdate();
      HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group2' and col2='test.subject.1'").executeUpdate();
      
      testDataList = new ArrayList<TestgrouperLoader>();
      testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ5_ID, null));
      testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ6_ID, null));
      testDataList.add(new TestgrouperLoader("loader:group2", SubjectTestHelper.SUBJ5_ID, null));
      HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
      
      List<TestgrouperIncrementalLoader> testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();    
      testIncrementalDataList.add(new TestgrouperIncrementalLoader(1, SubjectTestHelper.SUBJ0_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
      testIncrementalDataList.add(new TestgrouperIncrementalLoader(2, SubjectTestHelper.SUBJ1_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
      testIncrementalDataList.add(new TestgrouperIncrementalLoader(3, SubjectTestHelper.SUBJ5_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
      testIncrementalDataList.add(new TestgrouperIncrementalLoader(4, SubjectTestHelper.SUBJ6_ID, null, null, null, "loader:group1", System.currentTimeMillis(), null));
      testIncrementalDataList.add(new TestgrouperIncrementalLoader(5, SubjectTestHelper.SUBJ0_ID, null, null, null, "loader:group2", System.currentTimeMillis(), null));
      testIncrementalDataList.add(new TestgrouperIncrementalLoader(6, SubjectTestHelper.SUBJ1_ID, null, null, null, "loader:group2", System.currentTimeMillis(), null));
      testIncrementalDataList.add(new TestgrouperIncrementalLoader(7, SubjectTestHelper.SUBJ5_ID, null, null, null, "loader:group2", System.currentTimeMillis(), null));
 
      HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);
      
      GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");
      
      // verify
      assertTrue(loaderGroup1.hasMember(SubjectTestHelper.SUBJ0));
      assertTrue(loaderGroup1.hasMember(SubjectTestHelper.SUBJ1));
      assertTrue(loaderGroup1.hasMember(SubjectTestHelper.SUBJ2));
      assertTrue(loaderGroup1.hasMember(SubjectTestHelper.SUBJ3));
      assertTrue(loaderGroup1.hasMember(SubjectTestHelper.SUBJ4));
      assertFalse(loaderGroup1.hasMember(SubjectTestHelper.SUBJ5));
      assertFalse(loaderGroup1.hasMember(SubjectTestHelper.SUBJ6));
      assertFalse(loaderGroup2.hasMember(SubjectTestHelper.SUBJ0));
      assertFalse(loaderGroup2.hasMember(SubjectTestHelper.SUBJ1));
      assertTrue(loaderGroup2.hasMember(SubjectTestHelper.SUBJ2));
      assertTrue(loaderGroup2.hasMember(SubjectTestHelper.SUBJ3));
      assertTrue(loaderGroup2.hasMember(SubjectTestHelper.SUBJ4));
      assertTrue(loaderGroup2.hasMember(SubjectTestHelper.SUBJ5));
      assertFalse(loaderGroup2.hasMember(SubjectTestHelper.SUBJ6));
    } finally {
      Scheduler scheduler = GrouperLoader.schedulerFactory().getScheduler();
      
      for (JobKey jobKey : scheduler.getJobKeys(GroupMatcher.jobGroupEquals("DEFAULT"))) {
        
        String jobName = jobKey.getName();
        
        if ((jobName.startsWith(GrouperLoaderType.SQL_SIMPLE.name() + "__") ||
            jobName.startsWith(GrouperLoaderType.SQL_GROUP_LIST.name() + "__"))) {
          scheduler.deleteJob(new JobKey(jobName));
        }
      }

      GrouperLoader.schedulerFactory().getScheduler().shutdown(true);
    }
  }

  /**
   * test the loader
   * @throws Exception 
   */
  public void testLoaderNoAuditsChangeLogForAttributes() throws Exception {
    
    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    
    TestgrouperLoader subj0 = new TestgrouperLoader("id.test.subject.0", null, null);
    testDataList.add(subj0);
    TestgrouperLoader subj1 = new TestgrouperLoader("id.test.subject.1", null, null);
    testDataList.add(subj1);
    TestgrouperLoader subj2 = new TestgrouperLoader("id.test.subject.2", null, null);
    testDataList.add(subj2);
  
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
  
    //lets add a group which will load these
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, 
        "loader:owner",null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as SUBJECT_IDENTIFIER from testgrouper_loader");
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup); 

    //should be set.  make sure to pause so attributes will update to a different time
    GrouperUtil.sleep(20000);
    
    int changeLogTempSize = HibernateSession.bySqlStatic().select(int.class, "select count(1) from grouper_change_log_entry_temp");
    int auditSize = HibernateSession.bySqlStatic().select(int.class, "select count(1) from grouper_audit_entry");
    
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup); 
    
    assertEquals(changeLogTempSize, (int)HibernateSession.bySqlStatic().select(int.class, "select count(1) from grouper_change_log_entry_temp"));
    assertEquals(auditSize, (int)HibernateSession.bySqlStatic().select(int.class, "select count(1) from grouper_audit_entry"));
    
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ1));
  
  }
  
  public void testSyncFolderListNoSyncConfig() {
    
    GrouperSession grouperSession = GrouperSession.startRootSession();
    
    new GroupSave(grouperSession).assignName("a:b:c:d:group1").assignDisplayName("A:B:C:D:GROUP1").assignCreateParentStemsIfNotExist(true).save();
    
    Set<String> groupNamesToSync = GrouperUtil.toSet("a:b:c:d:group1");
    Map<String, String> groupNameToDisplayName = GrouperUtil.toMap("a:b:c:d:group1", "A1:B1:C1:D1:GROUP11");
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = new Hib3GrouperLoaderLog();
    GrouperLoaderStatus[] grouperLoaderStatuses = new GrouperLoaderStatus[1];

    GrouperLoaderType.syncFolderList(groupNamesToSync, groupNameToDisplayName, null, null, null, hib3GrouperLoaderLog, grouperLoaderStatuses);
    
    Stem stem = StemFinder.findByName(grouperSession, "a:b:c:d", true);
    
    assertEquals("A:B:C:D", stem.getDisplayName());
  }
  
  public void testSyncFolderListBaseFolderConfig() {
    
    GrouperSession grouperSession = GrouperSession.startRootSession();
    
    new GroupSave(grouperSession).assignName("a:b:c:d:group1").assignDisplayName("A:B:C:D:GROUP1").assignCreateParentStemsIfNotExist(true).save();
    
    Set<String> groupNamesToSync = GrouperUtil.toSet("a:b:c:d:group1", "a:b:c:e:group2");
    Map<String, String> groupNameToDisplayName = GrouperUtil.toMap("a:b:c:d:group1", "A1:B1:C1:D1:GROUP11", "a:b:c:e:group2", "A1:B1:C1:E1:GROUP12");
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = new Hib3GrouperLoaderLog();
    GrouperLoaderStatus[] grouperLoaderStatuses = new GrouperLoaderStatus[1];
    GrouperLoaderType.syncFolderList(groupNamesToSync, groupNameToDisplayName, GrouperLoaderDisplayNameSyncType.BASE_FOLDER_NAME, 
        "a:b:c:d:e", null, hib3GrouperLoaderLog, grouperLoaderStatuses);
    
    Stem stem = StemFinder.findByName(grouperSession, "a:b:c:d", true);
    
    assertEquals("A:B:C:D", stem.getDisplayName());
    
    stem = StemFinder.findByName(grouperSession, "a:b:c:e", true);
    
    assertEquals("A:B:C:E1", stem.getDisplayName());
    
    GrouperLoaderType.syncFolderList(groupNamesToSync, groupNameToDisplayName, GrouperLoaderDisplayNameSyncType.BASE_FOLDER_NAME, 
        "a:b", null, hib3GrouperLoaderLog, grouperLoaderStatuses);
    
    stem = StemFinder.findByName(grouperSession, "a:b:c:d", true);
    
    assertEquals("A:B:C1:D1", stem.getDisplayName());
    
    GrouperLoaderType.syncFolderList(groupNamesToSync, groupNameToDisplayName, GrouperLoaderDisplayNameSyncType.BASE_FOLDER_NAME, 
        "a", null, hib3GrouperLoaderLog, grouperLoaderStatuses);
    
    stem = StemFinder.findByName(grouperSession, "a:b:c:d", true);
    
    assertEquals("A:B1:C1:D1", stem.getDisplayName());
    
    
    GrouperLoaderType.syncFolderList(groupNamesToSync, groupNameToDisplayName, GrouperLoaderDisplayNameSyncType.BASE_FOLDER_NAME, 
        "root", null, hib3GrouperLoaderLog, grouperLoaderStatuses); // root means everything
    
    stem = StemFinder.findByName(grouperSession, "a:b:c:d", true);
    
    assertEquals("A1:B1:C1:D1", stem.getDisplayName());
    
  }
  
  public void testSyncFolderListLevelsConfig() {
    
    GrouperSession grouperSession = GrouperSession.startRootSession();
    
    new GroupSave(grouperSession).assignName("a:b:c:d:group1").assignDisplayName("A:B:C:D:GROUP1").assignCreateParentStemsIfNotExist(true).save();
    
    Set<String> groupNamesToSync = GrouperUtil.toSet("a:b:c:d:group1", "a:b:c:e:group2");
    Map<String, String> groupNameToDisplayName = GrouperUtil.toMap("a:b:c:d:group1", "A1:B1:C1:D1:GROUP11", "a:b:c:e:group2", "A1:B1:C1:E1:GROUP12");
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = new Hib3GrouperLoaderLog();

    GrouperLoaderStatus[] grouperLoaderStatuses = new GrouperLoaderStatus[1];

    
    GrouperLoaderType.syncFolderList(groupNamesToSync, groupNameToDisplayName, GrouperLoaderDisplayNameSyncType.LEVELS, 
       null, 3, hib3GrouperLoaderLog, grouperLoaderStatuses);
    
    Stem stem = StemFinder.findByName(grouperSession, "a:b:c:d", true);
    
    assertEquals("A:B:C1:D1", stem.getDisplayName());
    
    stem = StemFinder.findByName(grouperSession, "a:b:c:e", true);
    
    assertEquals("A:B:C1:E1", stem.getDisplayName());
    
    GrouperLoaderType.syncFolderList(groupNamesToSync, groupNameToDisplayName, GrouperLoaderDisplayNameSyncType.LEVELS, 
        null, 4, hib3GrouperLoaderLog, grouperLoaderStatuses);
    
    stem = StemFinder.findByName(grouperSession, "a:b:c:d", true);
    
    assertEquals("A:B1:C1:D1", stem.getDisplayName());
    
    
    GrouperLoaderType.syncFolderList(groupNamesToSync, groupNameToDisplayName, GrouperLoaderDisplayNameSyncType.LEVELS, 
        null, 10, hib3GrouperLoaderLog, grouperLoaderStatuses); // everything
    
    stem = StemFinder.findByName(grouperSession, "a:b:c:d", true);
    
    assertEquals("A1:B1:C1:D1", stem.getDisplayName());
    
  }


  public void testIncrementalLoaderListGroupDoesntExist() throws Exception {
    
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.runFullSyncIfGroupDoesntExist", "false");

    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ0_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ1_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ2_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group2x", SubjectTestHelper.SUBJ2_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group2x", SubjectTestHelper.SUBJ3_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group3x", SubjectTestHelper.SUBJ3_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group3x", SubjectTestHelper.SUBJ4_ID, "jdbc"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:owner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY, 
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID, col3 as SUBJECT_SOURCE_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%x");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    
    Group group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    Group group2x = GroupFinder.findByName(grouperSession, "loader:group2x", true);
    Group group3x = GroupFinder.findByName(grouperSession, "loader:group3x", true);
    
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(group3x.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(group3x.hasMember(SubjectTestHelper.SUBJ4));
    
    // now add a new group
    testDataList = new ArrayList<TestgrouperLoader>();
    testDataList.add(new TestgrouperLoader("loader:group4x", SubjectTestHelper.SUBJ0_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group4x", SubjectTestHelper.SUBJ1_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group4x", SubjectTestHelper.SUBJ2_ID, "jdbc"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);
        
    List<TestgrouperIncrementalLoader> testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();    
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(1, SubjectTestHelper.SUBJ0_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(2, SubjectTestHelper.SUBJ1_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(3, SubjectTestHelper.SUBJ2_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);
    
    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");
    
    // verify
    Group group4x = GroupFinder.findByName(grouperSession, "loader:group4x", true);
    assertTrue(group4x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group4x.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(group4x.hasMember(SubjectTestHelper.SUBJ2));
  }

  public void testIncrementalLoaderListGroupDoesntExistWithMetadataFull() throws Exception {

    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.runFullSyncIfGroupDoesntExist", "false");

    // create security groups for privilege testing
    new StemSave(this.grouperSession).assignName("loaderSecurity")
      .assignSaveMode(SaveMode.INSERT_OR_UPDATE).save();
    Group admins = Group.saveGroup(this.grouperSession, null, null, "loaderSecurity:admins", null, null, null, true);
    Group readers = Group.saveGroup(this.grouperSession, null, null, "loaderSecurity:readers", null, null, null, true);
    Group viewers = Group.saveGroup(this.grouperSession, null, null, "loaderSecurity:viewers", null, null, null, true);
    Group updaters = Group.saveGroup(this.grouperSession, null, null, "loaderSecurity:updaters", null, null, null, true);

    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();

    // membership data for initial groups
    testDataList.add(new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ0_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ1_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ2_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ3_ID, "jdbc"));

    // group metadata for initial groups
    testDataList.add(new TestgrouperLoaderGroups("loader:group1_systemOfRecord",
        "The loader:group 1 system of record", "First group description"));
    testDataList.add(new TestgrouperLoaderGroups("loader:group2_systemOfRecord",
        "The loader:group 2 system of record", "Second group description"));

    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    // configure the loader group (use loader2 stem to avoid pre-creating the loader stem,
    // which would prevent the display name from being set correctly on the loader stem)
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader2:owner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID, col3 as SUBJECT_SOURCE_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%_systemOfRecord");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_TYPES, "addIncludeExclude");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description, "
        + "'loaderSecurity:admins' as admins, 'loaderSecurity:readers' as readers, "
        + "'loaderSecurity:viewers' as viewers, 'loaderSecurity:updaters' as updaters "
        + "from testgrouper_loader_groups");

    // run full sync to establish initial groups
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);

    // verify initial groups were created correctly
    Group group1sor = GroupFinder.findByName(grouperSession, "loader:group1_systemOfRecord", true);
    assertEquals("The loader:group 1 system of record", group1sor.getDisplayName());
    assertEquals("First group description", group1sor.getDescription());
    Group overallGroup1 = GroupFinder.findByName(grouperSession, "loader:group1", true);
    assertTrue(overallGroup1.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(overallGroup1.hasMember(SubjectTestHelper.SUBJ1));

    // verify group3 doesn't exist yet
    assertNull(GroupFinder.findByName(grouperSession, "loader:group3_systemOfRecord", false));
    assertNull(GroupFinder.findByName(grouperSession, "loader:group3", false));

    // now add membership data and group metadata for the new group
    testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ4_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ5_ID, "jdbc"));
    testDataList.add(new TestgrouperLoaderGroups("loader:group3_systemOfRecord",
        "The loader:group 3 system of record", "Third group description"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    // add incremental rows to trigger the incremental job for the new group
    List<TestgrouperIncrementalLoader> testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(1, SubjectTestHelper.SUBJ4_ID, null, null, "jdbc", "loader2:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(2, SubjectTestHelper.SUBJ5_ID, null, null, "jdbc", "loader2:owner", System.currentTimeMillis(), null));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);

    // run incremental loader
    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);

    // verify the new group was created
    Group group3sor = GroupFinder.findByName(grouperSession, "loader:group3_systemOfRecord", true);
    assertNotNull(group3sor);

    // verify display name and description
    assertEquals("The loader:group 3 system of record", group3sor.getDisplayName());
    assertEquals("Third group description", group3sor.getDescription());

    // verify addIncludeExclude type was applied (includes/excludes groups exist)
    Group overallGroup3 = GroupFinder.findByName(grouperSession, "loader:group3", true);
    assertNotNull(overallGroup3);
    Group group3includes = GroupFinder.findByName(grouperSession, "loader:group3_includes", true);
    assertNotNull(group3includes);
    Group group3excludes = GroupFinder.findByName(grouperSession, "loader:group3_excludes", true);
    assertNotNull(group3excludes);

    // verify memberships on the systemOfRecord group
    assertTrue(group3sor.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(group3sor.hasMember(SubjectTestHelper.SUBJ5));

    // verify memberships on the overall group (via composite)
    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(overallGroup3.hasMember(SubjectTestHelper.SUBJ5));

    // verify privileges were set on the systemOfRecord group
    assertTrue(group3sor.hasAdmin(admins.toSubject()));
    assertTrue(group3sor.hasRead(readers.toSubject()));
    assertTrue(group3sor.hasView(viewers.toSubject()));

    // verify privileges on the overall group
    assertTrue(overallGroup3.hasAdmin(admins.toSubject()));
    assertTrue(overallGroup3.hasRead(readers.toSubject()));
    assertTrue(overallGroup3.hasView(viewers.toSubject()));

    // verify privileges on the includes group (should have update)
    assertTrue(group3includes.hasAdmin(admins.toSubject()));
    assertTrue(group3includes.hasRead(readers.toSubject()));
    assertTrue(group3includes.hasView(viewers.toSubject()));
    assertTrue(group3includes.hasUpdate(updaters.toSubject()));

    // verify privileges on the excludes group (should have update)
    assertTrue(group3excludes.hasAdmin(admins.toSubject()));
    assertTrue(group3excludes.hasRead(readers.toSubject()));
    assertTrue(group3excludes.hasView(viewers.toSubject()));
    assertTrue(group3excludes.hasUpdate(updaters.toSubject()));

    // verify the overall group display name (derived from systemOfRecord)
    assertEquals("The loader:group 3", overallGroup3.getDisplayName());
  }
  
  public void testIncrementalLoaderListGroupDoesntExistWithMetadataOnlyDisplayName() throws Exception {

    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.runFullSyncIfGroupDoesntExist", "false");

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.allowBlankGroupDescriptions", "true");

    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();

    // membership data for initial groups
    testDataList.add(new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ0_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1_systemOfRecord", SubjectTestHelper.SUBJ1_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ2_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group2_systemOfRecord", SubjectTestHelper.SUBJ3_ID, "jdbc"));

    // group metadata for initial groups
    testDataList.add(new TestgrouperLoaderGroups("loader:group1_systemOfRecord",
        "The loader:Group 1 system of record", "First group description"));
    testDataList.add(new TestgrouperLoaderGroups("loader:group2_systemOfRecord",
        "The loader:Group 2 system of record", "Second group description"));

    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    // configure the loader group (use loader2 stem to avoid pre-creating the loader stem,
    // which would prevent the display name from being set correctly on the loader stem)
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader2:owner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID, col3 as SUBJECT_SOURCE_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%_systemOfRecord");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name from testgrouper_loader_groups");

    // run full sync to establish initial groups
    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);

    // verify initial groups were created correctly
    Group group1sor = GroupFinder.findByName(grouperSession, "loader:group1_systemOfRecord", true);
    assertEquals("The loader:Group 1 system of record", group1sor.getDisplayName());
    assertEquals("", group1sor.getDescription());

    // verify group3/group4 don't exist yet
    assertNull(GroupFinder.findByName(grouperSession, "loader:group3_systemOfRecord", false));
    assertNull(GroupFinder.findByName(grouperSession, "loader:group4", false));

    // now add membership data and group metadata for the new group
    testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ4_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group3_systemOfRecord", SubjectTestHelper.SUBJ5_ID, "jdbc"));
    testDataList.add(new TestgrouperLoaderGroups("loader:group3_systemOfRecord",
        "The loader:Group 3 system of record", "Third group description"));
    
    testDataList.add(new TestgrouperLoader("loader:group4", SubjectTestHelper.SUBJ5_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group4", SubjectTestHelper.SUBJ6_ID, "jdbc"));
    testDataList.add(new TestgrouperLoaderGroups("loader:group4",
        "The loader:The Group 4", null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    // add incremental rows to trigger the incremental job for the new group
    List<TestgrouperIncrementalLoader> testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(1, SubjectTestHelper.SUBJ4_ID, null, null, "jdbc", "loader2:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(2, SubjectTestHelper.SUBJ5_ID, null, null, "jdbc", "loader2:owner", System.currentTimeMillis(), null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(3, SubjectTestHelper.SUBJ6_ID, null, null, "jdbc", "loader2:owner", System.currentTimeMillis(), null));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);

    // run incremental loader
    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_changeLogTempToChangeLog", false);
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "CHANGE_LOG_consumer_compositeMemberships", false);

    // verify the new group was created
    Group group3sor = GroupFinder.findByName(grouperSession, "loader:group3_systemOfRecord", true);
    assertNotNull(group3sor);
    
    Group group4sor = GroupFinder.findByName(grouperSession, "loader:group4", true);
    assertNotNull(group4sor);

    // verify display name and description
    assertEquals("The loader:Group 3 system of record", group3sor.getDisplayName());
    assertEquals("", group3sor.getDescription());
    
    assertEquals("The loader:The Group 4", group4sor.getDisplayName());
    assertEquals("", group4sor.getDescription());

    // verify memberships on the systemOfRecord group
    assertTrue(group3sor.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(group3sor.hasMember(SubjectTestHelper.SUBJ5));
    
    assertTrue(group4sor.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(group4sor.hasMember(SubjectTestHelper.SUBJ6));
  }
  
  /**
   * test cleanupStaleLoaderMetadataAttributes removes metadata in the right scenarios:
   * 1. loader group no longer has loader configured
   * 2. grouperLoaderMetadataLoaded is false
   * 3. last full load older than 6 months
   * 4. healthy group should NOT have metadata removed
   * @throws Exception
   */
  @SuppressWarnings("deprecation")
  public void testCleanupStaleLoaderMetadataAttributes() throws Exception {
    
    String loaderMetadataStemName = GrouperCheckConfig.loaderMetadataStemName();
    
    // look up the loaderMetadata attribute def names
    AttributeDefName loaderMetadataMarker = AttributeDefNameFinder.findByName(
        loaderMetadataStemName + ":" + GrouperLoader.LOADER_METADATA_VALUE_DEF, true);
    AttributeDefName loaderMetadataLoaded = AttributeDefNameFinder.findByName(
        loaderMetadataStemName + ":" + GrouperLoader.ATTRIBUTE_GROUPER_LOADER_METADATA_LOADED, true);
    AttributeDefName loaderMetadataGroupId = AttributeDefNameFinder.findByName(
        loaderMetadataStemName + ":" + GrouperLoader.ATTRIBUTE_GROUPER_LOADER_METADATA_GROUP_ID, true);
    AttributeDefName loaderMetadataLastFullMillis = AttributeDefNameFinder.findByName(
        loaderMetadataStemName + ":" + GrouperLoader.ATTRIBUTE_GROUPER_LOADER_METADATA_LAST_FULL_MILLIS, true);
    
    // create a real loader group (has loader configured)
    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null,
        "loader:realLoaderGroup", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as SUBJECT_ID from testgrouper_loader");
    
    // create a non-loader group (no loader configured)
    Group nonLoaderGroup = new GroupSave(this.grouperSession).assignName("loader:nonLoaderGroup")
        .assignCreateParentStemsIfNotExist(true).save();
    
    // --- Scenario 1: managed group pointing to a group with no loader configured ---
    Group managedGroupNoLoader = new GroupSave(this.grouperSession).assignName("loader:managedNoLoader")
        .assignCreateParentStemsIfNotExist(true).save();
    managedGroupNoLoader.getAttributeDelegate().assignAttribute(loaderMetadataMarker);
    AttributeAssign assignNoLoader = managedGroupNoLoader.getAttributeDelegate()
        .retrieveAssignment(null, loaderMetadataMarker, false, false);
    assignNoLoader.getAttributeValueDelegate().assignValue(loaderMetadataLoaded.getName(), "true");
    assignNoLoader.getAttributeValueDelegate().assignValue(loaderMetadataGroupId.getName(), nonLoaderGroup.getId());
    assignNoLoader.getAttributeValueDelegate().assignValue(loaderMetadataLastFullMillis.getName(), 
        String.valueOf(System.currentTimeMillis()));
    
    // --- Scenario 2: managed group with loaded=false ---
    Group managedGroupLoadedFalse = new GroupSave(this.grouperSession).assignName("loader:managedLoadedFalse")
        .assignCreateParentStemsIfNotExist(true).save();
    managedGroupLoadedFalse.getAttributeDelegate().assignAttribute(loaderMetadataMarker);
    AttributeAssign assignLoadedFalse = managedGroupLoadedFalse.getAttributeDelegate()
        .retrieveAssignment(null, loaderMetadataMarker, false, false);
    assignLoadedFalse.getAttributeValueDelegate().assignValue(loaderMetadataLoaded.getName(), "false");
    assignLoadedFalse.getAttributeValueDelegate().assignValue(loaderMetadataGroupId.getName(), loaderGroup.getId());
    
    // --- Scenario 3: managed group with last full load > 6 months ago ---
    Group managedGroupOldLoad = new GroupSave(this.grouperSession).assignName("loader:managedOldLoad")
        .assignCreateParentStemsIfNotExist(true).save();
    managedGroupOldLoad.getAttributeDelegate().assignAttribute(loaderMetadataMarker);
    AttributeAssign assignOldLoad = managedGroupOldLoad.getAttributeDelegate()
        .retrieveAssignment(null, loaderMetadataMarker, false, false);
    assignOldLoad.getAttributeValueDelegate().assignValue(loaderMetadataLoaded.getName(), "true");
    assignOldLoad.getAttributeValueDelegate().assignValue(loaderMetadataGroupId.getName(), loaderGroup.getId());
    // set last full millis to 7 months ago
    long sevenMonthsAgoMillis = System.currentTimeMillis() - (1000L * 60 * 60 * 24 * 210);
    assignOldLoad.getAttributeValueDelegate().assignValue(loaderMetadataLastFullMillis.getName(), 
        String.valueOf(sevenMonthsAgoMillis));
    
    // --- Scenario 4: healthy managed group (should NOT be removed) ---
    Group managedGroupHealthy = new GroupSave(this.grouperSession).assignName("loader:managedHealthy")
        .assignCreateParentStemsIfNotExist(true).save();
    managedGroupHealthy.getAttributeDelegate().assignAttribute(loaderMetadataMarker);
    AttributeAssign assignHealthy = managedGroupHealthy.getAttributeDelegate()
        .retrieveAssignment(null, loaderMetadataMarker, false, false);
    assignHealthy.getAttributeValueDelegate().assignValue(loaderMetadataLoaded.getName(), "true");
    assignHealthy.getAttributeValueDelegate().assignValue(loaderMetadataGroupId.getName(), loaderGroup.getId());
    assignHealthy.getAttributeValueDelegate().assignValue(loaderMetadataLastFullMillis.getName(), 
        String.valueOf(System.currentTimeMillis()));
    
    // verify all 4 groups have loaderMetadata before cleanup
    assertTrue(managedGroupNoLoader.getAttributeDelegate().hasAttribute(loaderMetadataMarker));
    assertTrue(managedGroupLoadedFalse.getAttributeDelegate().hasAttribute(loaderMetadataMarker));
    assertTrue(managedGroupOldLoad.getAttributeDelegate().hasAttribute(loaderMetadataMarker));
    assertTrue(managedGroupHealthy.getAttributeDelegate().hasAttribute(loaderMetadataMarker));
    
    // run cleanup
    StringBuilder jobMessage = new StringBuilder();
    Hib3GrouperLoaderLog hib3GrouploaderLog = new Hib3GrouperLoaderLog();
    GrouperLoaderType.cleanupStaleLoaderMetadataAttributes(jobMessage, hib3GrouploaderLog);
    
    // re-read groups to pick up attribute changes
    managedGroupNoLoader = GroupFinder.findByName(this.grouperSession, "loader:managedNoLoader", true);
    managedGroupLoadedFalse = GroupFinder.findByName(this.grouperSession, "loader:managedLoadedFalse", true);
    managedGroupOldLoad = GroupFinder.findByName(this.grouperSession, "loader:managedOldLoad", true);
    managedGroupHealthy = GroupFinder.findByName(this.grouperSession, "loader:managedHealthy", true);
    
    // scenario 1: should be removed (loader group has no loader configured)
    assertFalse("Metadata should be removed when loader group has no loader configured",
        managedGroupNoLoader.getAttributeDelegate().hasAttribute(loaderMetadataMarker));
    
    // scenario 2: should be removed (loaded=false)
    assertFalse("Metadata should be removed when grouperLoaderMetadataLoaded is false",
        managedGroupLoadedFalse.getAttributeDelegate().hasAttribute(loaderMetadataMarker));
    
    // scenario 3: should be removed (last full load > 6 months ago)
    assertFalse("Metadata should be removed when last full load is older than 6 months",
        managedGroupOldLoad.getAttributeDelegate().hasAttribute(loaderMetadataMarker));
    
    // scenario 4: should NOT be removed (healthy)
    assertTrue("Metadata should NOT be removed for healthy managed group",
        managedGroupHealthy.getAttributeDelegate().hasAttribute(loaderMetadataMarker));
    
    // verify delete count (3 removed)
    assertEquals(3, (long) hib3GrouploaderLog.getDeleteCount());

    assertTrue(jobMessage.toString().contains("Removed 3 stale loaderMetadata attributes"));
  }

  public void testIncrementalLoaderGroupSync() throws Exception {

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.groupTableName", "testgrouper_incremental_loader_group");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();

    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ0_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ1_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group2x", SubjectTestHelper.SUBJ2_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group2x", SubjectTestHelper.SUBJ3_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group3x", SubjectTestHelper.SUBJ4_ID, "jdbc"));

    testDataList.add(new TestgrouperLoaderGroups("loader:group1x", "Group 1 Display", "Group 1 description"));
    testDataList.add(new TestgrouperLoaderGroups("loader:group2x", "Group 2 Display", "Group 2 description"));
    testDataList.add(new TestgrouperLoaderGroups("loader:group3x", "Group 3 Display", "Group 3 description"));

    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:owner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID, col3 as SUBJECT_SOURCE_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%x");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description from testgrouper_loader_groups");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    Group group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    Group group2x = GroupFinder.findByName(grouperSession, "loader:group2x", true);
    Group group3x = GroupFinder.findByName(grouperSession, "loader:group3x", true);

    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ3));
    assertTrue(group3x.hasMember(SubjectTestHelper.SUBJ4));
    assertEquals("Group 1 Display", group1x.getDisplayExtension());
    assertEquals("Group 1 description", group1x.getDescription());

    // --- Scenario 1: new group added to source ---
    testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("loader:group4x", SubjectTestHelper.SUBJ5_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group4x", SubjectTestHelper.SUBJ6_ID, "jdbc"));
    testDataList.add(new TestgrouperLoaderGroups("loader:group4x", "Group 4 Display", "Group 4 description"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    // --- Scenario 2: group removed from source ---
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group3x'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoaderGroups where groupName='loader:group3x'").executeUpdate();

    // --- Scenario 3: membership changes in existing group ---
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group1x' and col2='test.subject.0'").executeUpdate();
    testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ7_ID, "jdbc"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    // --- Scenario 4: metadata update on group2 ---
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoaderGroups where groupName='loader:group2x'").executeUpdate();
    testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoaderGroups("loader:group2x", "Group 2 Updated Display", "Group 2 updated description"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    // Add rows to the incremental group sync table
    List<TestgrouperIncrementalLoaderGroup> testGroupIncrDataList = new ArrayList<TestgrouperIncrementalLoaderGroup>();
    testGroupIncrDataList.add(new TestgrouperIncrementalLoaderGroup(1, "loader:owner", "loader:group4x", System.currentTimeMillis(), null));
    testGroupIncrDataList.add(new TestgrouperIncrementalLoaderGroup(2, "loader:owner", "loader:group3x", System.currentTimeMillis(), null));
    testGroupIncrDataList.add(new TestgrouperIncrementalLoaderGroup(3, "loader:owner", "loader:group1x", System.currentTimeMillis(), null));
    testGroupIncrDataList.add(new TestgrouperIncrementalLoaderGroup(4, "loader:owner", "loader:group2x", System.currentTimeMillis(), null));
    HibernateSession.byObjectStatic().saveOrUpdate(testGroupIncrDataList);

    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");

    // Verify scenario 1: new group created with correct members and metadata
    Group group4x = GroupFinder.findByName(grouperSession, "loader:group4x", false);
    assertNotNull(group4x);
    assertTrue(group4x.hasMember(SubjectTestHelper.SUBJ5));
    assertTrue(group4x.hasMember(SubjectTestHelper.SUBJ6));
    assertEquals("Group 4 Display", group4x.getDisplayExtension());
    assertEquals("Group 4 description", group4x.getDescription());

    // Verify scenario 2: group3x deleted
    assertNull(GroupFinder.findByName(grouperSession, "loader:group3x", false));

    // Verify scenario 3: group1x membership changes
    group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    assertFalse(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ7));

    // Verify scenario 4: group2x metadata updated, members unchanged
    group2x = GroupFinder.findByName(grouperSession, "loader:group2x", true);
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ3));
    assertEquals("Group 2 Updated Display", group2x.getDisplayExtension());
    assertEquals("Group 2 updated description", group2x.getDescription());

    // Verify incremental rows are marked complete
    long uncompletedCount = new GcDbAccess().sql("select count(*) from testgrouper_incremental_loader_group where completed_timestamp is null").select(long.class);
    assertEquals(0, uncompletedCount);
  }

  public void testIncrementalLoaderGroupSyncNonGroupListSkipped() throws Exception {

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.groupTableName", "testgrouper_incremental_loader_group");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();
    testDataList.add(new TestgrouperLoader("loader:group1", SubjectTestHelper.SUBJ0_ID, null));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:group1", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col2 as SUBJECT_ID from testgrouper_loader");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));

    // Add a group sync row for a SQL_SIMPLE loader - should be skipped with a warning
    List<TestgrouperIncrementalLoaderGroup> testGroupIncrDataList = new ArrayList<TestgrouperIncrementalLoaderGroup>();
    testGroupIncrDataList.add(new TestgrouperIncrementalLoaderGroup(1, "loader:group1", "loader:someGroup", System.currentTimeMillis(), null));
    HibernateSession.byObjectStatic().saveOrUpdate(testGroupIncrDataList);

    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");

    // Verify the row was marked complete even though it was skipped
    long uncompletedCount = new GcDbAccess().sql("select count(*) from testgrouper_incremental_loader_group where completed_timestamp is null").select(long.class);
    assertEquals(0, uncompletedCount);

    // Verify the loader group was not affected
    assertTrue(loaderGroup.hasMember(SubjectTestHelper.SUBJ0));
  }

  public void testIncrementalLoaderGroupSyncDisplayNameChange() throws Exception {

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.groupTableName", "testgrouper_incremental_loader_group");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ0_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ1_ID, "jdbc"));
    testDataList.add(new TestgrouperLoaderGroups("loader:group1x", "Group 1 Original Display", "Group 1 original description"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:owner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID, col3 as SUBJECT_SOURCE_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%x");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description from testgrouper_loader_groups");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    Group group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    assertEquals("Group 1 Original Display", group1x.getDisplayExtension());
    assertEquals("Group 1 original description", group1x.getDescription());
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));

    // Change display name and description in source metadata
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoaderGroups where groupName='loader:group1x'").executeUpdate();
    testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoaderGroups("loader:group1x", "Group 1 Updated Display", "Group 1 updated description"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    // Add incremental group sync row
    List<TestgrouperIncrementalLoaderGroup> testGroupIncrDataList = new ArrayList<TestgrouperIncrementalLoaderGroup>();
    testGroupIncrDataList.add(new TestgrouperIncrementalLoaderGroup(1, "loader:owner", "loader:group1x", System.currentTimeMillis(), null));
    HibernateSession.byObjectStatic().saveOrUpdate(testGroupIncrDataList);

    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");
    
    GrouperCacheUtils.clearAllCaches();
    
    // Verify display name and description changed
    group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    assertEquals("Group 1 Updated Display", group1x.getDisplayExtension());
    assertEquals("Group 1 updated description", group1x.getDescription());

    // Verify members unchanged
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));

    // Verify incremental rows are marked complete
    long uncompletedCount = new GcDbAccess().sql("select count(*) from testgrouper_incremental_loader_group where completed_timestamp is null").select(long.class);
    assertEquals(0, uncompletedCount);
  }

  public void testIncrementalLoaderGroupSyncPrivilegeChange() throws Exception {

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.groupTableName", "testgrouper_incremental_loader_group");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    // Create security groups for privileges
    new StemSave(this.grouperSession).assignName("loaderSecurity")
      .assignSaveMode(SaveMode.INSERT_OR_UPDATE).save();
    Group readers = Group.saveGroup(this.grouperSession, null, null, "loaderSecurity:readers", null, null, null, true);
    Group viewers = Group.saveGroup(this.grouperSession, null, null, "loaderSecurity:viewers", null, null, null, true);

    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ0_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ1_ID, "jdbc"));
    testDataList.add(new TestgrouperLoaderGroups("loader:group1x", "Group 1 Display", "Group 1 description"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:owner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID, col3 as SUBJECT_SOURCE_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%x");
    // Start with no privilege columns in group query
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description from testgrouper_loader_groups");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    // Verify group1x created without special privileges
    Group group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    assertNotNull(group1x);    
    assertFalse(group1x.getReaders().contains(readers.toSubject()));
    assertFalse(group1x.getViewers().contains(viewers.toSubject()));

    // Now update the group query to include privilege columns
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description, "
        + "'loaderSecurity:readers' as readers, 'loaderSecurity:viewers' as viewers "
        + "from testgrouper_loader_groups");
    loaderGroup.store();

    // Add incremental group sync row
    List<TestgrouperIncrementalLoaderGroup> testGroupIncrDataList = new ArrayList<TestgrouperIncrementalLoaderGroup>();
    testGroupIncrDataList.add(new TestgrouperIncrementalLoaderGroup(1, "loader:owner", "loader:group1x", System.currentTimeMillis(), null));
    HibernateSession.byObjectStatic().saveOrUpdate(testGroupIncrDataList);

    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");

    // Verify privileges were applied
    group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    assertTrue(group1x.getReaders().contains(readers.toSubject()));
    assertTrue(group1x.getViewers().contains(viewers.toSubject()));

    // Verify members unchanged
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));

    // Verify incremental rows are marked complete
    long uncompletedCount = new GcDbAccess().sql("select count(*) from testgrouper_incremental_loader_group where completed_timestamp is null").select(long.class);
    assertEquals(0, uncompletedCount);
  }

  public void testIncrementalLoaderGroupSyncThreshold() throws Exception {

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.groupTableName", "testgrouper_incremental_loader_group");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.fullSyncThreshold", "3");

    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ0_ID, "jdbc"));
    testDataList.add(new TestgrouperLoaderGroups("loader:group1x", "Group 1 Display", "Group 1 description"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:owner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_TYPE, "SQL_GROUP_LIST");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_DB_NAME, "grouper");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_SCHEDULE_TYPE, "CRON");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUARTZ_CRON, "0 41 3 * * ?");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID, col3 as SUBJECT_SOURCE_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%x");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description from testgrouper_loader_groups");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);
    GrouperLoaderType.validateAndScheduleSqlLoad(loaderGroup, null, false);

    try {
      // Add more group rows than the threshold
      List<TestgrouperIncrementalLoaderGroup> testGroupIncrDataList = new ArrayList<TestgrouperIncrementalLoaderGroup>();
      testGroupIncrDataList.add(new TestgrouperIncrementalLoaderGroup(1, "loader:owner", "loader:groupAx", System.currentTimeMillis(), null));
      testGroupIncrDataList.add(new TestgrouperIncrementalLoaderGroup(2, "loader:owner", "loader:groupBx", System.currentTimeMillis(), null));
      testGroupIncrDataList.add(new TestgrouperIncrementalLoaderGroup(3, "loader:owner", "loader:groupCx", System.currentTimeMillis(), null));
      HibernateSession.byObjectStatic().saveOrUpdate(testGroupIncrDataList);

      GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");

      // All rows should be marked complete even though threshold triggered full sync
      long uncompletedCount = new GcDbAccess().sql("select count(*) from testgrouper_incremental_loader_group where completed_timestamp is null").select(long.class);
      assertEquals(0, uncompletedCount);
    } finally {
      Scheduler scheduler = GrouperLoader.schedulerFactory().getScheduler();

      for (JobKey jobKey : scheduler.getJobKeys(GroupMatcher.jobGroupEquals("DEFAULT"))) {

        String jobName = jobKey.getName();

        if ((jobName.startsWith(GrouperLoaderType.SQL_SIMPLE.name() + "__") ||
            jobName.startsWith(GrouperLoaderType.SQL_GROUP_LIST.name() + "__"))) {
          scheduler.deleteJob(new JobKey(jobName));
        }
      }

      GrouperLoader.schedulerFactory().getScheduler().shutdown(true);
    }
  }

  public void testIncrementalLoaderListGroupNameColumn() throws Exception {

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    List<TestgrouperLoader> testDataList = new ArrayList<TestgrouperLoader>();

    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ0_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ1_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group2x", SubjectTestHelper.SUBJ0_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group2x", SubjectTestHelper.SUBJ2_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group3x", SubjectTestHelper.SUBJ3_ID, "jdbc"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:owner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID, col3 as SUBJECT_SOURCE_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%x");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    Group group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    Group group2x = GroupFinder.findByName(grouperSession, "loader:group2x", true);
    Group group3x = GroupFinder.findByName(grouperSession, "loader:group3x", true);

    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group3x.hasMember(SubjectTestHelper.SUBJ3));

    // Phase 1: recalc_member scoped to group1x only
    // Remove SUBJ0 from both group1x and group2x in source, add SUBJ4 to group1x
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col2='test.subject.0'").executeUpdate();
    testDataList = new ArrayList<TestgrouperLoader>();
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ4_ID, "jdbc"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    List<TestgrouperIncrementalLoader> testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(1, SubjectTestHelper.SUBJ0_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null, "loader:group1x", "recalc_member"));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(2, SubjectTestHelper.SUBJ4_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null, "loader:group1x", "recalc_member"));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);

    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");

    assertFalse(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group3x.hasMember(SubjectTestHelper.SUBJ3));

    // Phase 2: null mship_recalc_group_name still syncs all groups (backward compatible)
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperIncrementalLoader").executeUpdate();
    testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(3, SubjectTestHelper.SUBJ0_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null, null, null));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);

    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");

    assertFalse(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(group2x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group3x.hasMember(SubjectTestHelper.SUBJ3));

    // Phase 3: add_member — directly add without checking source
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperIncrementalLoader").executeUpdate();
    testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(4, SubjectTestHelper.SUBJ0_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null, "loader:group1x", "add_member"));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);

    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");

    // SUBJ0 added to group1x even though not in source data
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(group2x.hasMember(SubjectTestHelper.SUBJ0));

    // Phase 4: delete_member — directly delete without checking source
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperIncrementalLoader").executeUpdate();
    testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(5, SubjectTestHelper.SUBJ0_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null, "loader:group1x", "delete_member"));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);

    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");

    // SUBJ0 removed from group1x
    assertFalse(group1x.hasMember(SubjectTestHelper.SUBJ0));
    // Others untouched
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group3x.hasMember(SubjectTestHelper.SUBJ3));

    // Phase 5: mship_recalc_group_name set with null mship_recalc_type — recalc behavior scoped to group
    // SUBJ0 is NOT in source for group1x, so recalc should not add it
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperIncrementalLoader").executeUpdate();
    testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(6, SubjectTestHelper.SUBJ0_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null, "loader:group1x", null));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);

    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");

    assertFalse(group1x.hasMember(SubjectTestHelper.SUBJ0));
    // group2x should not be affected since mship_recalc_group_name scoped to group1x
    assertFalse(group2x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ4));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ2));
    assertTrue(group3x.hasMember(SubjectTestHelper.SUBJ3));

    // Phase 6: mship_recalc_group_name set with null type — subject IS in source, should be added
    testDataList = new ArrayList<TestgrouperLoader>();
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ0_ID, "jdbc"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperIncrementalLoader").executeUpdate();
    testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(7, SubjectTestHelper.SUBJ0_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null, "loader:group1x", null));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);

    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");

    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ0));
    // group2x still should not have SUBJ0 since scoped to group1x
    assertFalse(group2x.hasMember(SubjectTestHelper.SUBJ0));
  }

  public void testIncrementalLoaderGroupSyncTypeMetadata() throws Exception {

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.groupTableName", "testgrouper_incremental_loader_group");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    new StemSave(this.grouperSession).assignName("loaderSecurity")
      .assignSaveMode(SaveMode.INSERT_OR_UPDATE).save();
    Group readers = Group.saveGroup(this.grouperSession, null, null, "loaderSecurity:readers", null, null, null, true);

    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ0_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ1_ID, "jdbc"));
    testDataList.add(new TestgrouperLoaderGroups("loader:group1x", "Group 1 Original Display", "Group 1 original description"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:owner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID, col3 as SUBJECT_SOURCE_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%x");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description from testgrouper_loader_groups");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    Group group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    assertEquals("Group 1 Original Display", group1x.getDisplayExtension());
    assertEquals("Group 1 original description", group1x.getDescription());
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(group1x.getReaders().contains(readers.toSubject()));

    // Change metadata AND membership in source, and add privilege columns to group query
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoaderGroups where groupName='loader:group1x'").executeUpdate();
    testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoaderGroups("loader:group1x", "Group 1 Updated Display", "Group 1 updated description"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description, "
        + "'loaderSecurity:readers' as readers "
        + "from testgrouper_loader_groups");
    loaderGroup.store();

    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group1x' and col2='test.subject.0'").executeUpdate();
    testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ2_ID, "jdbc"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    // Add incremental group sync row with sync_type=metadata
    List<TestgrouperIncrementalLoaderGroup> testGroupIncrDataList = new ArrayList<TestgrouperIncrementalLoaderGroup>();
    testGroupIncrDataList.add(new TestgrouperIncrementalLoaderGroup(1, "loader:owner", "loader:group1x", System.currentTimeMillis(), null, "metadata"));
    HibernateSession.byObjectStatic().saveOrUpdate(testGroupIncrDataList);

    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");

    GrouperCacheUtils.clearAllCaches();

    // Verify metadata was updated
    group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    assertEquals("Group 1 Updated Display", group1x.getDisplayExtension());
    assertEquals("Group 1 updated description", group1x.getDescription());

    // Verify privileges were applied (metadata includes privileges)
    assertTrue(group1x.getReaders().contains(readers.toSubject()));

    // Verify memberships were NOT changed (still old state since sync_type=metadata)
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(group1x.hasMember(SubjectTestHelper.SUBJ2));

    long uncompletedCount = new GcDbAccess().sql("select count(*) from testgrouper_incremental_loader_group where completed_timestamp is null").select(long.class);
    assertEquals(0, uncompletedCount);
  }

  public void testIncrementalLoaderGroupSyncTypeMemberships() throws Exception {

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.groupTableName", "testgrouper_incremental_loader_group");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    new StemSave(this.grouperSession).assignName("loaderSecurity")
      .assignSaveMode(SaveMode.INSERT_OR_UPDATE).save();
    Group readers = Group.saveGroup(this.grouperSession, null, null, "loaderSecurity:readers", null, null, null, true);

    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ0_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ1_ID, "jdbc"));
    testDataList.add(new TestgrouperLoaderGroups("loader:group1x", "Group 1 Original Display", "Group 1 original description"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:owner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID, col3 as SUBJECT_SOURCE_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%x");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description, "
        + "'loaderSecurity:readers' as readers "
        + "from testgrouper_loader_groups");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    Group group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    assertEquals("Group 1 Original Display", group1x.getDisplayExtension());
    assertEquals("Group 1 original description", group1x.getDescription());
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(group1x.getReaders().contains(readers.toSubject()));

    // Remove the readers privilege manually so we can verify sync_type=memberships does NOT restore it
    group1x.revokePriv(readers.toSubject(), AccessPrivilege.READ);
    group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    assertFalse(group1x.getReaders().contains(readers.toSubject()));

    // Change metadata AND membership in source
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoaderGroups where groupName='loader:group1x'").executeUpdate();
    testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoaderGroups("loader:group1x", "Group 1 Updated Display", "Group 1 updated description"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group1x' and col2='test.subject.0'").executeUpdate();
    testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ2_ID, "jdbc"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    // Add incremental group sync row with sync_type=memberships
    List<TestgrouperIncrementalLoaderGroup> testGroupIncrDataList = new ArrayList<TestgrouperIncrementalLoaderGroup>();
    testGroupIncrDataList.add(new TestgrouperIncrementalLoaderGroup(1, "loader:owner", "loader:group1x", System.currentTimeMillis(), null, "memberships"));
    HibernateSession.byObjectStatic().saveOrUpdate(testGroupIncrDataList);

    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");

    GrouperCacheUtils.clearAllCaches();

    // Verify memberships WERE updated
    group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    assertFalse(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ2));

    // Verify metadata was NOT changed (still original since sync_type=memberships)
    assertEquals("Group 1 Original Display", group1x.getDisplayExtension());
    assertEquals("Group 1 original description", group1x.getDescription());

    // Verify privileges were NOT restored (sync_type=memberships should not touch privileges)
    assertFalse(group1x.getReaders().contains(readers.toSubject()));

    long uncompletedCount = new GcDbAccess().sql("select count(*) from testgrouper_incremental_loader_group where completed_timestamp is null").select(long.class);
    assertEquals(0, uncompletedCount);
  }

  public void testIncrementalLoaderGroupSyncTypeAll() throws Exception {

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.groupTableName", "testgrouper_incremental_loader_group");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    new StemSave(this.grouperSession).assignName("loaderSecurity")
      .assignSaveMode(SaveMode.INSERT_OR_UPDATE).save();
    Group readers = Group.saveGroup(this.grouperSession, null, null, "loaderSecurity:readers", null, null, null, true);

    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ0_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ1_ID, "jdbc"));
    testDataList.add(new TestgrouperLoaderGroups("loader:group1x", "Group 1 Original Display", "Group 1 original description"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:owner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID, col3 as SUBJECT_SOURCE_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%x");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description from testgrouper_loader_groups");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    Group group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    assertEquals("Group 1 Original Display", group1x.getDisplayExtension());
    assertEquals("Group 1 original description", group1x.getDescription());
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertFalse(group1x.getReaders().contains(readers.toSubject()));

    // Change metadata AND membership in source, and add privilege columns to group query
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoaderGroups where groupName='loader:group1x'").executeUpdate();
    testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoaderGroups("loader:group1x", "Group 1 Updated Display", "Group 1 updated description"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description, "
        + "'loaderSecurity:readers' as readers "
        + "from testgrouper_loader_groups");
    loaderGroup.store();

    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group1x' and col2='test.subject.0'").executeUpdate();
    testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ2_ID, "jdbc"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    // Add incremental group sync row with sync_type=all
    List<TestgrouperIncrementalLoaderGroup> testGroupIncrDataList = new ArrayList<TestgrouperIncrementalLoaderGroup>();
    testGroupIncrDataList.add(new TestgrouperIncrementalLoaderGroup(1, "loader:owner", "loader:group1x", System.currentTimeMillis(), null, "all"));
    HibernateSession.byObjectStatic().saveOrUpdate(testGroupIncrDataList);

    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");

    GrouperCacheUtils.clearAllCaches();

    // Verify BOTH metadata and memberships were updated
    group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    assertEquals("Group 1 Updated Display", group1x.getDisplayExtension());
    assertEquals("Group 1 updated description", group1x.getDescription());
    assertFalse(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ2));

    // Verify privileges were applied (sync_type=all includes metadata)
    assertTrue(group1x.getReaders().contains(readers.toSubject()));

    long uncompletedCount = new GcDbAccess().sql("select count(*) from testgrouper_incremental_loader_group where completed_timestamp is null").select(long.class);
    assertEquals(0, uncompletedCount);
  }

  /**
   * Verifies that when a group is fully sync'd via the group table (sync_type=memberships or all),
   * any membership rows scoped to that group via mship_recalc_group_name are skipped as redundant.
   */
  public void testIncrementalLoaderGroupSyncSkipsRedundantMembershipRows() throws Exception {

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.groupTableName", "testgrouper_incremental_loader_group");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ0_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group2x", SubjectTestHelper.SUBJ1_ID, "jdbc"));
    testDataList.add(new TestgrouperLoaderGroups("loader:group1x", "Group 1 Display", "Group 1 description"));
    testDataList.add(new TestgrouperLoaderGroups("loader:group2x", "Group 2 Display", "Group 2 description"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:owner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID, col3 as SUBJECT_SOURCE_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%x");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description from testgrouper_loader_groups");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    Group group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    Group group2x = GroupFinder.findByName(grouperSession, "loader:group2x", true);
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ1));

    // Change source: SUBJ2 should be in group1x instead of SUBJ0, and group2x stays the same
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group1x'").executeUpdate();
    testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ2_ID, "jdbc"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    // Queue a group-level sync for group1x with sync_type=memberships
    List<TestgrouperIncrementalLoaderGroup> testGroupIncrDataList = new ArrayList<TestgrouperIncrementalLoaderGroup>();
    testGroupIncrDataList.add(new TestgrouperIncrementalLoaderGroup(1, "loader:owner", "loader:group1x", System.currentTimeMillis(), null, "memberships"));
    HibernateSession.byObjectStatic().saveOrUpdate(testGroupIncrDataList);

    // Queue a redundant membership row scoped to group1x (same group that's getting fully sync'd)
    // AND a non-redundant membership row scoped to group2x
    List<TestgrouperIncrementalLoader> testIncrementalDataList = new ArrayList<TestgrouperIncrementalLoader>();
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(1, SubjectTestHelper.SUBJ0_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null, "loader:group1x", null));
    testIncrementalDataList.add(new TestgrouperIncrementalLoader(2, SubjectTestHelper.SUBJ1_ID, null, null, "jdbc", "loader:owner", System.currentTimeMillis(), null, "loader:group2x", null));
    HibernateSession.byObjectStatic().saveOrUpdate(testIncrementalDataList);

    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");

    GrouperCacheUtils.clearAllCaches();

    // group1x was fully sync'd via group table: SUBJ0 removed, SUBJ2 added
    group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    assertFalse(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ2));

    // group2x untouched: SUBJ1 still a member
    group2x = GroupFinder.findByName(grouperSession, "loader:group2x", true);
    assertTrue(group2x.hasMember(SubjectTestHelper.SUBJ1));

    // All rows should be marked complete
    long uncompletedMembershipCount = new GcDbAccess().sql("select count(*) from testgrouper_incremental_loader where completed_timestamp is null").select(long.class);
    assertEquals(0, uncompletedMembershipCount);
    long uncompletedGroupCount = new GcDbAccess().sql("select count(*) from testgrouper_incremental_loader_group where completed_timestamp is null").select(long.class);
    assertEquals(0, uncompletedGroupCount);
  }

  /**
   * Verifies that sync_type=memberships empties the group's members when the group is missing from source,
   * but does NOT delete the group itself (since metadata is not being synced).
   */
  public void testIncrementalLoaderGroupSyncTypeMembershipsEmptiesWhenAbsent() throws Exception {

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.groupTableName", "testgrouper_incremental_loader_group");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ0_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ1_ID, "jdbc"));
    testDataList.add(new TestgrouperLoaderGroups("loader:group1x", "Group 1 Display", "Group 1 description"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:owner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID, col3 as SUBJECT_SOURCE_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%x");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description from testgrouper_loader_groups");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    Group group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));

    // Remove the group entirely from source (no rows in either testgrouper_loader or testgrouper_loader_groups)
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group1x'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoaderGroups where groupName='loader:group1x'").executeUpdate();

    // Queue a group-level sync with sync_type=memberships
    List<TestgrouperIncrementalLoaderGroup> testGroupIncrDataList = new ArrayList<TestgrouperIncrementalLoaderGroup>();
    testGroupIncrDataList.add(new TestgrouperIncrementalLoaderGroup(1, "loader:owner", "loader:group1x", System.currentTimeMillis(), null, "memberships"));
    HibernateSession.byObjectStatic().saveOrUpdate(testGroupIncrDataList);

    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");

    GrouperCacheUtils.clearAllCaches();

    // Group should STILL EXIST (sync_type=memberships does not delete the group itself)
    group1x = GroupFinder.findByName(grouperSession, "loader:group1x", false);
    assertNotNull("Group should still exist since sync_type=memberships should not delete the group", group1x);

    // But members should be GONE (emptied because source has no members for this group)
    assertFalse(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(group1x.hasMember(SubjectTestHelper.SUBJ1));

    long uncompletedGroupCount = new GcDbAccess().sql("select count(*) from testgrouper_incremental_loader_group where completed_timestamp is null").select(long.class);
    assertEquals(0, uncompletedGroupCount);
  }

  public void testIncrementalLoaderGroupSyncDeleteRespectConfig() throws Exception {

    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.class", "edu.internet2.middleware.grouper.app.loader.GrouperLoaderIncrementalJob");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.databaseName", "grouper");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.tableName", "testgrouper_incremental_loader");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.groupTableName", "testgrouper_incremental_loader_group");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("otherJob.incrementalLoader1.skipIfFullSyncDisabled", "false");

    // Disable group deletion
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.sqlTable.likeString.removeGroupIfNotUsed", "false");

    List<GrouperAPI> testDataList = new ArrayList<GrouperAPI>();
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ0_ID, "jdbc"));
    testDataList.add(new TestgrouperLoader("loader:group1x", SubjectTestHelper.SUBJ1_ID, "jdbc"));
    testDataList.add(new TestgrouperLoaderGroups("loader:group1x", "Group 1 Display", "Group 1 description"));
    HibernateSession.byObjectStatic().saveOrUpdate(testDataList);

    Group loaderGroup = Group.saveGroup(this.grouperSession, null, null, "loader:owner", null, null, null, true);
    loaderGroup.addType(GroupTypeFinder.find("grouperLoader", true));
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_QUERY,
        "select col1 as GROUP_NAME, col2 as SUBJECT_ID, col3 as SUBJECT_SOURCE_ID from testgrouper_loader");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUPS_LIKE, "loader:group%x");
    loaderGroup.setAttribute(GrouperLoader.GROUPER_LOADER_GROUP_QUERY,
        "select group_name, group_display_name, group_description from testgrouper_loader_groups");

    GrouperLoader.runJobOnceForGroup(this.grouperSession, loaderGroup);

    Group group1x = GroupFinder.findByName(grouperSession, "loader:group1x", true);
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertTrue(group1x.hasMember(SubjectTestHelper.SUBJ1));

    // Remove group from source entirely
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoader where col1='loader:group1x'").executeUpdate();
    HibernateSession.byHqlStatic().createQuery("delete from TestgrouperLoaderGroups where groupName='loader:group1x'").executeUpdate();

    List<TestgrouperIncrementalLoaderGroup> testGroupIncrDataList = new ArrayList<TestgrouperIncrementalLoaderGroup>();
    testGroupIncrDataList.add(new TestgrouperIncrementalLoaderGroup(1, "loader:owner", "loader:group1x", System.currentTimeMillis(), null));
    HibernateSession.byObjectStatic().saveOrUpdate(testGroupIncrDataList);

    GrouperLoaderIncrementalJob.runJob(this.grouperSession, "OTHER_JOB_incrementalLoader1");

    // Group should still exist since removeGroupIfNotUsed=false
    group1x = GroupFinder.findByName(grouperSession, "loader:group1x", false);
    assertNotNull(group1x);

    // But members should be removed
    assertFalse(group1x.hasMember(SubjectTestHelper.SUBJ0));
    assertFalse(group1x.hasMember(SubjectTestHelper.SUBJ1));

    long uncompletedCount = new GcDbAccess().sql("select count(*) from testgrouper_incremental_loader_group where completed_timestamp is null").select(long.class);
    assertEquals(0, uncompletedCount);
  }
}