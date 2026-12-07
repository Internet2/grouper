/**
 * @author mchyzer
 * $Id$
 */
package edu.internet2.middleware.grouper.app.loader;

import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.Set;

import junit.textui.TestRunner;
import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupFinder;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Member;
import edu.internet2.middleware.grouper.MemberFinder;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.StemFinder;
import edu.internet2.middleware.grouper.SubjectFinder;
import edu.internet2.middleware.grouper.audit.AuditEntry;
import edu.internet2.middleware.grouper.audit.AuditType;
import edu.internet2.middleware.grouper.cfg.dbConfig.ConfigFileName;
import edu.internet2.middleware.grouper.cfg.dbConfig.GrouperConfigHibernate;
import edu.internet2.middleware.grouper.changeLog.ChangeLogTempToEntity;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.hibernate.HibernateSession;
import edu.internet2.middleware.grouper.internal.dao.AuditTypeDAO;
import edu.internet2.middleware.grouper.internal.util.GrouperUuid;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.grouper.pit.PITGroup;
import edu.internet2.middleware.grouper.pit.PITMembership;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.morphString.Morph;


/**
 *
 */
public class GrouperDaemonDeleteOldRecordsTest extends GrouperTest {

  /**
   * 
   */
  public GrouperDaemonDeleteOldRecordsTest() {
  }

  /**
   * @param name
   */
  public GrouperDaemonDeleteOldRecordsTest(String name) {
    super(name);

  }

  /**
   * @param args
   */
  public static void main(String[] args) {
    
    TestRunner.run(new GrouperDaemonDeleteOldRecordsTest("testObliterateOldStemsWithPointInTime"));
    
//    //lets get a date
//    Calendar calendar = GregorianCalendar.getInstance();
//    //get however many days in the past
//    calendar.add(Calendar.DAY_OF_YEAR, -1 * 7);
//    //note, this is *1000 so that we can differentiate conflicting records
//    long timeInMillis = calendar.getTimeInMillis();
//
//    GrouperDAOFactory.getFactory().getPITGroup().deleteInactiveRecords(new Timestamp(timeInMillis));
    
  }

  /**
   * 
   */
  public void testDeleteOldAuditEntryNoLoggedInUser() {
    
    GrouperSession grouperSession = GrouperSession.startRootSession();
    
    //clear out
    AuditTypeDAO auditTypeDao = GrouperDAOFactory.getFactory().getAuditType();
    auditTypeDao.deleteEntriesAndTypesByCategoryAndAction("a", "b");
    
    final AuditType auditType = new AuditType("a", "b", null, "s1", "s2");
    auditType.setId(GrouperUuid.getUuid());
        
    auditTypeDao.saveOrUpdate(auditType);
    
    Member member = MemberFinder.findBySubject(grouperSession, SubjectFinder.findRootSubject(), true);
    
    Calendar sixDaysAgo = new GregorianCalendar();
    sixDaysAgo.setTimeInMillis(System.currentTimeMillis());
    sixDaysAgo.add(Calendar.DAY_OF_YEAR, -6);
    
    Calendar eightDaysAgo = new GregorianCalendar();
    eightDaysAgo.setTimeInMillis(System.currentTimeMillis());
    eightDaysAgo.add(Calendar.DAY_OF_YEAR, -8);
    
    AuditEntry auditEntryLoggedIn1 = new AuditEntry();
    auditEntryLoggedIn1.setAuditTypeId(auditType.getId());
    auditEntryLoggedIn1.setDescription("whatever");
    auditEntryLoggedIn1.setId(GrouperUuid.getUuid());
    auditEntryLoggedIn1.setString01("something");
    auditEntryLoggedIn1.setLoggedInMemberId(member.getId());
    auditEntryLoggedIn1.setCreatedOnDb(sixDaysAgo.getTimeInMillis());
    auditEntryLoggedIn1.saveOrUpdate(false);
    
    AuditEntry auditEntryLoggedIn2 = new AuditEntry();
    auditEntryLoggedIn2.setAuditTypeId(auditType.getId());
    auditEntryLoggedIn2.setDescription("whatever");
    auditEntryLoggedIn2.setId(GrouperUuid.getUuid());
    auditEntryLoggedIn2.setString01("something");
    auditEntryLoggedIn2.setLoggedInMemberId(member.getId());
    auditEntryLoggedIn2.setCreatedOnDb(eightDaysAgo.getTimeInMillis());
    auditEntryLoggedIn2.saveOrUpdate(false);
    
    AuditEntry auditEntryNotLoggedIn1 = new AuditEntry();
    auditEntryNotLoggedIn1.setAuditTypeId(auditType.getId());
    auditEntryNotLoggedIn1.setDescription("whatever");
    auditEntryNotLoggedIn1.setId(GrouperUuid.getUuid());
    auditEntryNotLoggedIn1.setString01("something");
    auditEntryNotLoggedIn1.setCreatedOnDb(sixDaysAgo.getTimeInMillis());
    auditEntryNotLoggedIn1.saveOrUpdate(false);
    
    AuditEntry auditEntryNotLoggedIn2 = new AuditEntry();
    auditEntryNotLoggedIn2.setAuditTypeId(auditType.getId());
    auditEntryNotLoggedIn2.setDescription("whatever");
    auditEntryNotLoggedIn2.setId(GrouperUuid.getUuid());
    auditEntryNotLoggedIn2.setString01("something");
    auditEntryNotLoggedIn2.setCreatedOnDb(eightDaysAgo.getTimeInMillis());
    auditEntryNotLoggedIn2.saveOrUpdate(false);
    
    // loader.retain.db.audit_entry_no_logged_in_user.days=1825
    // try turned off
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.retain.db.audit_entry_no_logged_in_user.days", "-1");
    assertEquals(-1, GrouperDaemonDeleteOldRecords.deleteOldAuditEntryNoLoggedInUser());
    
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryLoggedIn1.getId(), false));
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryLoggedIn2.getId(), false));
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryNotLoggedIn1.getId(), false));
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryNotLoggedIn2.getId(), false));

    // try 9 days ago
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.retain.db.audit_entry_no_logged_in_user.days", "9");
    assertEquals(0, GrouperDaemonDeleteOldRecords.deleteOldAuditEntryNoLoggedInUser());
    
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryLoggedIn1.getId(), false));
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryLoggedIn2.getId(), false));
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryNotLoggedIn1.getId(), false));
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryNotLoggedIn2.getId(), false));

    // try 7 days ago
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.retain.db.audit_entry_no_logged_in_user.days", "7");
    assertEquals(1, GrouperDaemonDeleteOldRecords.deleteOldAuditEntryNoLoggedInUser());
    
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryLoggedIn1.getId(), false));
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryLoggedIn2.getId(), false));
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryNotLoggedIn1.getId(), false));
    assertNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryNotLoggedIn2.getId(), false));

    // try 5 days ago
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.retain.db.audit_entry_no_logged_in_user.days", "5");
    assertEquals(1, GrouperDaemonDeleteOldRecords.deleteOldAuditEntryNoLoggedInUser());
    
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryLoggedIn1.getId(), false));
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryLoggedIn2.getId(), false));
    assertNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryNotLoggedIn1.getId(), false));
    assertNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryNotLoggedIn2.getId(), false));

    //clear out
    auditTypeDao.deleteEntriesAndTypesByCategoryAndAction("a", "b");

    GrouperSession.stopQuietly(grouperSession);
  }
  
  /**
   * 
   */
  public void testDeleteOldAuditEntry() {
    
    GrouperSession grouperSession = GrouperSession.startRootSession();
    
    //clear out
    AuditTypeDAO auditTypeDao = GrouperDAOFactory.getFactory().getAuditType();
    auditTypeDao.deleteEntriesAndTypesByCategoryAndAction("a", "b");
    
    final AuditType auditType = new AuditType("a", "b", null, "s1", "s2");
    auditType.setId(GrouperUuid.getUuid());
        
    auditTypeDao.saveOrUpdate(auditType);
    
    Member member = MemberFinder.findBySubject(grouperSession, SubjectFinder.findRootSubject(), true);
    
    Calendar sixDaysAgo = new GregorianCalendar();
    sixDaysAgo.setTimeInMillis(System.currentTimeMillis());
    sixDaysAgo.add(Calendar.DAY_OF_YEAR, -6);
    
    Calendar eightDaysAgo = new GregorianCalendar();
    eightDaysAgo.setTimeInMillis(System.currentTimeMillis());
    eightDaysAgo.add(Calendar.DAY_OF_YEAR, -8);
    
    AuditEntry auditEntryLoggedIn1 = new AuditEntry();
    auditEntryLoggedIn1.setAuditTypeId(auditType.getId());
    auditEntryLoggedIn1.setDescription("whatever");
    auditEntryLoggedIn1.setId(GrouperUuid.getUuid());
    auditEntryLoggedIn1.setString01("something");
    auditEntryLoggedIn1.setLoggedInMemberId(member.getId());
    auditEntryLoggedIn1.setCreatedOnDb(sixDaysAgo.getTimeInMillis());
    auditEntryLoggedIn1.saveOrUpdate(false);
    
    AuditEntry auditEntryLoggedIn2 = new AuditEntry();
    auditEntryLoggedIn2.setAuditTypeId(auditType.getId());
    auditEntryLoggedIn2.setDescription("whatever");
    auditEntryLoggedIn2.setId(GrouperUuid.getUuid());
    auditEntryLoggedIn2.setString01("something");
    auditEntryLoggedIn2.setLoggedInMemberId(member.getId());
    auditEntryLoggedIn2.setCreatedOnDb(eightDaysAgo.getTimeInMillis());
    auditEntryLoggedIn2.saveOrUpdate(false);
    
    AuditEntry auditEntryNotLoggedIn1 = new AuditEntry();
    auditEntryNotLoggedIn1.setAuditTypeId(auditType.getId());
    auditEntryNotLoggedIn1.setDescription("whatever");
    auditEntryNotLoggedIn1.setId(GrouperUuid.getUuid());
    auditEntryNotLoggedIn1.setString01("something");
    auditEntryNotLoggedIn1.setCreatedOnDb(sixDaysAgo.getTimeInMillis());
    auditEntryNotLoggedIn1.saveOrUpdate(false);
    
    AuditEntry auditEntryNotLoggedIn2 = new AuditEntry();
    auditEntryNotLoggedIn2.setAuditTypeId(auditType.getId());
    auditEntryNotLoggedIn2.setDescription("whatever");
    auditEntryNotLoggedIn2.setId(GrouperUuid.getUuid());
    auditEntryNotLoggedIn2.setString01("something");
    auditEntryNotLoggedIn2.setCreatedOnDb(eightDaysAgo.getTimeInMillis());
    auditEntryNotLoggedIn2.saveOrUpdate(false);
    
    //  ############################################
    //  ## Some think its ok to remove all audit entries over 10 (or X) years, but will default this 
    //  ## to never since even at large institutions there aren't that many records.  
    //  ## These are audits for things people do on the UI or WS generally (as a different to records with no logged in user) 
    //  ############################################
    //  
    //  # number of days to retain db rows in grouper_audit_entry.  -1 is forever.  suggested is -1 or ten years: 3650
    //  loader.retain.db.audit_entry.days=-1
    // try turned off
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.retain.db.audit_entry.days", "-1");
    assertEquals(-1, GrouperDaemonDeleteOldRecords.deleteOldAuditEntry());
    
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryLoggedIn1.getId(), false));
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryLoggedIn2.getId(), false));
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryNotLoggedIn1.getId(), false));
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryNotLoggedIn2.getId(), false));

    // try 9 days ago
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.retain.db.audit_entry.days", "9");
    assertEquals(0, GrouperDaemonDeleteOldRecords.deleteOldAuditEntry());
    
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryLoggedIn1.getId(), false));
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryLoggedIn2.getId(), false));
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryNotLoggedIn1.getId(), false));
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryNotLoggedIn2.getId(), false));

    // try 7 days ago
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.retain.db.audit_entry.days", "7");
    assertEquals(2, GrouperDaemonDeleteOldRecords.deleteOldAuditEntry());
    
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryLoggedIn1.getId(), false));
    assertNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryLoggedIn2.getId(), false));
    assertNotNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryNotLoggedIn1.getId(), false));
    assertNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryNotLoggedIn2.getId(), false));

    // try 5 days ago
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.retain.db.audit_entry.days", "5");
    assertEquals(2, GrouperDaemonDeleteOldRecords.deleteOldAuditEntry());
    
    assertNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryLoggedIn1.getId(), false));
    assertNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryLoggedIn2.getId(), false));
    assertNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryNotLoggedIn1.getId(), false));
    assertNull(GrouperDAOFactory.getFactory().getAuditEntry().findById(auditEntryNotLoggedIn2.getId(), false));

    //clear out
    auditTypeDao.deleteEntriesAndTypesByCategoryAndAction("a", "b");

    GrouperSession.stopQuietly(grouperSession);

    
  }
  
  /**
   * 
   */
  public void testDeleteOldDeletedPointInTime() {
    
    GrouperSession grouperSession = GrouperSession.startRootSession();
    
    //clear out
    Group group1 = new GroupSave(grouperSession).assignName("test:testGroup1").assignCreateParentStemsIfNotExist(true).save();
    
    group1.delete();

    Group group2 = new GroupSave(grouperSession).assignName("test:testGroup2").assignCreateParentStemsIfNotExist(true).save();
    
    group2.delete();

    //run the temp to change log
    ChangeLogTempToEntity.convertRecords();

    long sixDaysAgoMillisTime1000 = -1;
    
    {
      Calendar sixDaysAgo = new GregorianCalendar();
      sixDaysAgo.setTimeInMillis(System.currentTimeMillis());
      sixDaysAgo.add(Calendar.DAY_OF_YEAR, -6);
      sixDaysAgoMillisTime1000 = sixDaysAgo.getTimeInMillis()*1000;
    }
    
    long eightDaysAgoMillisTime1000 = -1;

    {
      Calendar eightDaysAgo = new GregorianCalendar();
      eightDaysAgo.setTimeInMillis(System.currentTimeMillis());
      eightDaysAgo.add(Calendar.DAY_OF_YEAR, -8);
      eightDaysAgoMillisTime1000 = eightDaysAgo.getTimeInMillis()*1000;
    }
    
    long tenDaysAgoMillisTime1000 = -1;

    {
      Calendar tenDaysAgo = new GregorianCalendar();
      tenDaysAgo.setTimeInMillis(System.currentTimeMillis());
      tenDaysAgo.add(Calendar.DAY_OF_YEAR, -10);
      tenDaysAgoMillisTime1000 = tenDaysAgo.getTimeInMillis()*1000;
    }
    
    Set<PITGroup> pitGroups1 = GrouperDAOFactory.getFactory().getPITGroup().findByName(group1.getName(), true);
    assertEquals(1, GrouperUtil.length(pitGroups1));
    PITGroup pitGroup1 = pitGroups1.iterator().next();
    pitGroup1.setStartTimeDb(tenDaysAgoMillisTime1000);
    pitGroup1.setEndTimeDb(sixDaysAgoMillisTime1000);
    pitGroup1.saveOrUpdate();
    
    Set<PITMembership> pitMemberships1 = GrouperDAOFactory.getFactory().getPITMembership().findAllByPITOwner(pitGroup1.getId());
    for (PITMembership pitMembership : pitMemberships1) {
      pitMembership.setStartTimeDb(tenDaysAgoMillisTime1000);
      pitMembership.setEndTimeDb(sixDaysAgoMillisTime1000);
      pitMembership.update();
    }
    
    Set<PITGroup> pitGroups2 = GrouperDAOFactory.getFactory().getPITGroup().findByName(group2.getName(), true);
    assertEquals(1, GrouperUtil.length(pitGroups2));
    PITGroup pitGroup2 = pitGroups2.iterator().next();
    pitGroup2.setStartTimeDb(tenDaysAgoMillisTime1000);
    pitGroup2.setEndTimeDb(eightDaysAgoMillisTime1000);
    pitGroup2.saveOrUpdate();

    Set<PITMembership> pitMemberships2 = GrouperDAOFactory.getFactory().getPITMembership().findAllByPITOwner(pitGroup2.getId());
    for (PITMembership pitMembership : pitMemberships2) {
      pitMembership.setStartTimeDb(tenDaysAgoMillisTime1000);
      pitMembership.setEndTimeDb(eightDaysAgoMillisTime1000);
      pitMembership.update();
    }
    

    //  ############################################
    //  ## After you delete an object in grouper, it is still in point in time.  So if you want to know who was in a group a year ago, you need this info
    //  ## However, after some time it might be ok to let it go.  So the default is 5 years
    //  ############################################
    //
    //  # number of days to retain db rows for point in time deleted objects.  -1 is forever.  suggested is 365.  default is five years: 1825
    //  loader.retain.db.point_in_time_deleted_objects.days=1825
    
    // try turned off
    int pitGroupsCountOrig = HibernateSession.bySqlStatic().select(int.class, "select count(1) from grouper_pit_groups");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.retain.db.point_in_time_deleted_objects.days", "-1");
    assertEquals(-1, GrouperDaemonDeleteOldRecords.deleteOldDeletedPointInTimeObjects());

    int pitGroupsCountNew = HibernateSession.bySqlStatic().select(int.class, "select count(1) from grouper_pit_groups");
    assertEquals(pitGroupsCountOrig, pitGroupsCountNew);
    
    pitGroups1 = GrouperDAOFactory.getFactory().getPITGroup().findByName(group1.getName(), true);
    assertEquals(1, GrouperUtil.length(pitGroups1));
    
    pitGroups2 = GrouperDAOFactory.getFactory().getPITGroup().findByName(group2.getName(), true);
    assertEquals(1, GrouperUtil.length(pitGroups2));
    
    ////////////////////////////////////////
    // try 9 days ago
    pitGroupsCountOrig = HibernateSession.bySqlStatic().select(int.class, "select count(1) from grouper_pit_groups");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.retain.db.point_in_time_deleted_objects.days", "9");
    assertEquals(0, GrouperDaemonDeleteOldRecords.deleteOldDeletedPointInTimeObjects());

    pitGroupsCountNew = HibernateSession.bySqlStatic().select(int.class, "select count(1) from grouper_pit_groups");
    assertEquals(pitGroupsCountOrig, pitGroupsCountNew);
    
    pitGroups1 = GrouperDAOFactory.getFactory().getPITGroup().findByName(group1.getName(), true);
    assertEquals(1, GrouperUtil.length(pitGroups1));
    
    pitGroups2 = GrouperDAOFactory.getFactory().getPITGroup().findByName(group2.getName(), true);
    assertEquals(1, GrouperUtil.length(pitGroups2));
    
    
    ////////////////////////////////////////
    // try 7 days ago
    pitGroupsCountOrig = HibernateSession.bySqlStatic().select(int.class, "select count(1) from grouper_pit_groups");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.retain.db.point_in_time_deleted_objects.days", "7");
    assertEquals(3, GrouperDaemonDeleteOldRecords.deleteOldDeletedPointInTimeObjects());

    pitGroupsCountNew = HibernateSession.bySqlStatic().select(int.class, "select count(1) from grouper_pit_groups");
    assertEquals(pitGroupsCountOrig, pitGroupsCountNew+1);
    
    pitGroups1 = GrouperDAOFactory.getFactory().getPITGroup().findByName(group1.getName(), true);
    assertEquals(1, GrouperUtil.length(pitGroups1));
    
    pitGroups2 = GrouperDAOFactory.getFactory().getPITGroup().findByName(group2.getName(), true);
    assertEquals(0, GrouperUtil.length(pitGroups2));
    
    ////////////////////////////////////////
    // try 5 days ago
    pitGroupsCountOrig = HibernateSession.bySqlStatic().select(int.class, "select count(1) from grouper_pit_groups");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.retain.db.point_in_time_deleted_objects.days", "5");
    assertEquals(3, GrouperDaemonDeleteOldRecords.deleteOldDeletedPointInTimeObjects());

    pitGroupsCountNew = HibernateSession.bySqlStatic().select(int.class, "select count(1) from grouper_pit_groups");
    assertEquals(pitGroupsCountOrig, pitGroupsCountNew+1);
    
    pitGroups1 = GrouperDAOFactory.getFactory().getPITGroup().findByName(group1.getName(), true);
    assertEquals(0, GrouperUtil.length(pitGroups1));
    
    pitGroups2 = GrouperDAOFactory.getFactory().getPITGroup().findByName(group2.getName(), true);
    assertEquals(0, GrouperUtil.length(pitGroups2));
    
    GrouperSession.stopQuietly(grouperSession);

  }

  /**
   * 
   */
  public void testObliterateOldStemsWithPointInTime() {
    
    Stem.testingRunChangeLogSooner = true;
    
    try {
      GrouperSession grouperSession = GrouperSession.startRootSession();
      
      //clear out
      Group group1 = new GroupSave(grouperSession).assignName("test:test1:testGroup1").assignCreateParentStemsIfNotExist(true).save();
      Stem stem1 = group1.getParentStem();
      
      Group group2 = new GroupSave(grouperSession).assignName("test:test2:testGroup2").assignCreateParentStemsIfNotExist(true).save();
      Stem stem2 = group2.getParentStem();
    
      Group anotherTestGroup = new GroupSave(grouperSession).assignName("anotherStem:anotherTestGroup").assignCreateParentStemsIfNotExist(true).save();
      Stem anotherStem = anotherTestGroup.getParentStem();
      
      long sixDaysAgoMillisTime = -1;
      
      {
        Calendar sixDaysAgo = new GregorianCalendar();
        sixDaysAgo.setTimeInMillis(System.currentTimeMillis());
        sixDaysAgo.add(Calendar.DAY_OF_YEAR, -6);
        sixDaysAgoMillisTime = sixDaysAgo.getTimeInMillis();
      }
      
      long eightDaysAgoMillisTime = -1;
    
      {
        Calendar eightDaysAgo = new GregorianCalendar();
        eightDaysAgo.setTimeInMillis(System.currentTimeMillis());
        eightDaysAgo.add(Calendar.DAY_OF_YEAR, -8);
        eightDaysAgoMillisTime = eightDaysAgo.getTimeInMillis();
      }
      
      long tenDaysAgoMillisTime = -1;
    
      {
        Calendar tenDaysAgo = new GregorianCalendar();
        tenDaysAgo.setTimeInMillis(System.currentTimeMillis());
        tenDaysAgo.add(Calendar.DAY_OF_YEAR, -10);
        tenDaysAgoMillisTime = tenDaysAgo.getTimeInMillis();
      }
  
      stem1.setCreateTimeLong(sixDaysAgoMillisTime);
      stem1.store();
      
      //set the parent folder as old to make sure it doesnt delete that!
      stem1.getParentStem().setCreateTimeLong(tenDaysAgoMillisTime);
      stem1.getParentStem().store();
  
      stem2.setCreateTimeLong(eightDaysAgoMillisTime);
      stem2.store();
      
      anotherStem.setCreateTimeLong(tenDaysAgoMillisTime);
      anotherStem.store();
      
      // try turned off
      assertEquals(0, GrouperDaemonDeleteOldRecords.obliterateOldStemsDirectlyInStem());
  
      ////////////////////////////////////////
      // try 9 days ago
      //  #loader.retain.db.folder.courses.days=1825
      //  #loader.retain.db.folder.courses.parentFolderName=my:folder:for:courses
      //  #loader.retain.db.folder.courses.deletePointInTime=true
      GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.retain.db.folder.test.days", "9");
      GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.retain.db.folder.test.parentFolderName", "test");
      GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.retain.db.folder.test.deletePointInTime", "true");
  
      assertEquals(0, GrouperDaemonDeleteOldRecords.obliterateOldStemsDirectlyInStem());
  
      assertNotNull(GroupFinder.findByName(grouperSession, group1.getName(), false));
      assertNotNull(StemFinder.findByName(grouperSession, group1.getParentStemName(), false));
      assertNotNull(GroupFinder.findByName(grouperSession, group2.getName(), false));
      assertNotNull(StemFinder.findByName(grouperSession, group2.getParentStemName(), false));
      assertNotNull(GroupFinder.findByName(grouperSession, anotherTestGroup.getName(), false));
  
      //run the temp to change log
      ChangeLogTempToEntity.convertRecords();
  
      Set<PITGroup> pitGroups1 = GrouperDAOFactory.getFactory().getPITGroup().findByName(group1.getName(), true);
      assertEquals(1, GrouperUtil.length(pitGroups1));
  
      Set<PITGroup> pitGroups2 = GrouperDAOFactory.getFactory().getPITGroup().findByName(group2.getName(), true);
      assertEquals(1, GrouperUtil.length(pitGroups2));
  
      Set<PITGroup> pitAnotherTestGroups = GrouperDAOFactory.getFactory().getPITGroup().findByName(anotherTestGroup.getName(), true);
      assertEquals(1, GrouperUtil.length(pitAnotherTestGroups));
  
      ////////////////////////////////////////
      // try 7 days ago
      GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.retain.db.folder.test.days", "7");
      assertEquals(1, GrouperDaemonDeleteOldRecords.obliterateOldStemsDirectlyInStem());
    
      assertNotNull(GroupFinder.findByName(grouperSession, group1.getName(), false));
      assertNull(GroupFinder.findByName(grouperSession, group2.getName(), false));
      assertNotNull(GroupFinder.findByName(grouperSession, anotherTestGroup.getName(), false));
  
      pitGroups1 = GrouperDAOFactory.getFactory().getPITGroup().findByName(group1.getName(), true);
      assertEquals(1, GrouperUtil.length(pitGroups1));
  
      pitGroups2 = GrouperDAOFactory.getFactory().getPITGroup().findByName(group2.getName(), true);
      assertEquals(0, GrouperUtil.length(pitGroups2));
  
      pitAnotherTestGroups = GrouperDAOFactory.getFactory().getPITGroup().findByName(anotherTestGroup.getName(), true);
      assertEquals(1, GrouperUtil.length(pitAnotherTestGroups));
      
      //run the temp to change log
      ChangeLogTempToEntity.convertRecords();
  
      pitGroups1 = GrouperDAOFactory.getFactory().getPITGroup().findByName(group1.getName(), true);
      assertEquals(1, GrouperUtil.length(pitGroups1));
  
      pitGroups2 = GrouperDAOFactory.getFactory().getPITGroup().findByName(group2.getName(), true);
      assertEquals(0, GrouperUtil.length(pitGroups2));
  
      pitAnotherTestGroups = GrouperDAOFactory.getFactory().getPITGroup().findByName(anotherTestGroup.getName(), true);
      assertEquals(1, GrouperUtil.length(pitAnotherTestGroups));
  
      ////////////////////////////////////////
      // try 5 days ago
      GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("loader.retain.db.folder.test.days", "5");
      assertEquals(1, GrouperDaemonDeleteOldRecords.obliterateOldStemsDirectlyInStem());
    
      assertNull(GroupFinder.findByName(grouperSession, group1.getName(), false));
      assertNull(GroupFinder.findByName(grouperSession, group2.getName(), false));
      assertNotNull(GroupFinder.findByName(grouperSession, anotherTestGroup.getName(), false));
  
      pitGroups1 = GrouperDAOFactory.getFactory().getPITGroup().findByName(group1.getName(), true);
      assertEquals(0, GrouperUtil.length(pitGroups1));
  
      pitGroups2 = GrouperDAOFactory.getFactory().getPITGroup().findByName(group2.getName(), true);
      assertEquals(0, GrouperUtil.length(pitGroups2));
  
      pitAnotherTestGroups = GrouperDAOFactory.getFactory().getPITGroup().findByName(anotherTestGroup.getName(), true);
      assertEquals(1, GrouperUtil.length(pitAnotherTestGroups));
      
      //run the temp to change log
      ChangeLogTempToEntity.convertRecords();
  
      pitGroups1 = GrouperDAOFactory.getFactory().getPITGroup().findByName(group1.getName(), true);
      assertEquals(0, GrouperUtil.length(pitGroups1));
  
      pitGroups2 = GrouperDAOFactory.getFactory().getPITGroup().findByName(group2.getName(), true);
      assertEquals(0, GrouperUtil.length(pitGroups2));
  
      pitAnotherTestGroups = GrouperDAOFactory.getFactory().getPITGroup().findByName(anotherTestGroup.getName(), true);
      assertEquals(1, GrouperUtil.length(pitAnotherTestGroups));
      
      GrouperSession.stopQuietly(grouperSession);
    } finally {
      Stem.testingRunChangeLogSooner = false;
    }
  }

  /**
   * old point in time history of encrypted config settings: inactive rows are deleted and the previous
   * value of the active row is masked once older than loader.retain.db.encrypted_config_history.days.
   * Current values, recent history, and history of settings which are not encrypted are kept.  -1 keeps
   * everything, and a second run changes nothing
   */
  public void testDeleteOldEncryptedConfigHistory() {

    String changedKey = "testEncryptedConfigHistory.changed.pass";
    String deletedKey = "testEncryptedConfigHistory.deleted.pass";
    String plainKey = "testEncryptedConfigHistory.plain";
    String retentionKey = "loader.retain.db.encrypted_config_history.days";
    long dayMicros = 24L * 60L * 60L * 1000L * 1000L;

    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      // changed: an encrypted value replaced by another, so an ended row and an active row with a previous value
      saveTestConfig(changedKey, "firstSecret", true);
      saveTestConfig(changedKey, "secondSecret", true);
      // deleted: an encrypted value which was removed, so only inactive rows
      saveTestConfig(deletedKey, "goneSecret", true);
      deleteTestConfig(deletedKey);
      // plain: not encrypted, its history is never touched
      saveTestConfig(plainKey, "a", false);
      saveTestConfig(plainKey, "b", false);

      String currentValue = pitValue(changedKey, "T", "config_value");
      String previousValue = pitValue(changedKey, "T", "prev_config_value");
      assertTrue(previousValue, Morph.isEncrypted(previousValue));

      // nothing is old yet (default retention, 60 days)
      GrouperDaemonDeleteOldRecords.deleteOldEncryptedConfigHistory(null, null);
      assertEquals(1, pitCount(changedKey, "F"));
      assertEquals(previousValue, pitValue(changedKey, "T", "prev_config_value"));
      assertTrue(pitCount(deletedKey, "F") > 0);

      // age every row of these keys 61 days.  Shift, not set: (start_time, source_id) is unique
      new GcDbAccess().sql("update grouper_pit_config set start_time = start_time - ?, end_time = end_time - ? "
          + "where config_key in (?, ?, ?)")
        .addBindVar(61 * dayMicros).addBindVar(61 * dayMicros)
        .addBindVar(changedKey).addBindVar(deletedKey).addBindVar(plainKey).executeSql();
      int plainInactiveBefore = pitCount(plainKey, "F");
      String plainPreviousBefore = pitValue(plainKey, "T", "prev_config_value");

      // -1 keeps the history even though it is old
      GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put(retentionKey, "-1");
      try {
        StringBuilder jobMessage = new StringBuilder();
        assertEquals(-1, GrouperDaemonDeleteOldRecords.deleteOldEncryptedConfigHistory(jobMessage, null));
        assertTrue(jobMessage.toString(), jobMessage.toString().contains("not delete old encrypted config history"));
        assertEquals(1, pitCount(changedKey, "F"));
        assertEquals(previousValue, pitValue(changedKey, "T", "prev_config_value"));
      } finally {
        GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().remove(retentionKey);
      }

      StringBuilder jobMessage = new StringBuilder();
      int changed = GrouperDaemonDeleteOldRecords.deleteOldEncryptedConfigHistory(jobMessage, null);
      assertTrue(jobMessage.toString(), changed > 0);
      assertTrue(jobMessage.toString(), jobMessage.toString().contains("older than 60 days"));

      // old encrypted history is gone, the current value is untouched and the previous value is masked
      assertEquals(0, pitCount(changedKey, "F"));
      assertEquals(1, pitCount(changedKey, "T"));
      assertEquals(currentValue, pitValue(changedKey, "T", "config_value"));
      assertEquals(GrouperConfigHibernate.ESCAPED_PASSWORD, pitValue(changedKey, "T", "prev_config_value"));
      assertEquals(0, pitCount(deletedKey, "F") + pitCount(deletedKey, "T"));

      // history of a setting which is not encrypted is kept
      assertEquals(plainInactiveBefore, pitCount(plainKey, "F"));
      assertEquals(plainPreviousBefore, pitValue(plainKey, "T", "prev_config_value"));

      // a second run finds nothing left to do
      assertEquals(0, GrouperDaemonDeleteOldRecords.deleteOldEncryptedConfigHistory(null, null));

    } finally {
      deleteTestConfig(changedKey);
      deleteTestConfig(plainKey);
      new GcDbAccess().sql("delete from grouper_pit_config where config_key in (?, ?, ?)")
        .addBindVar(changedKey).addBindVar(deletedKey).addBindVar(plainKey).executeSql();
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * save a grouper.properties database config value the way the config editor does, encrypted if asked
   * @param configKey
   * @param value
   * @param encrypted
   */
  private static void saveTestConfig(String configKey, String value, boolean encrypted) {
    Set<GrouperConfigHibernate> existing = GrouperDAOFactory.getFactory().getConfig()
        .findAll(ConfigFileName.GROUPER_PROPERTIES, null, configKey);
    boolean addNew = GrouperUtil.length(existing) == 0;
    GrouperConfigHibernate grouperConfigHibernate = addNew ? new GrouperConfigHibernate() : existing.iterator().next();
    if (addNew) {
      grouperConfigHibernate.setConfigFileHierarchyDb("INSTITUTION");
      grouperConfigHibernate.setConfigFileNameDb(ConfigFileName.GROUPER_PROPERTIES.getConfigFileName());
      grouperConfigHibernate.setConfigKey(configKey);
    }
    grouperConfigHibernate.setConfigEncrypted(encrypted);
    grouperConfigHibernate.setValueToSave(encrypted ? Morph.encrypt(value) : value);
    grouperConfigHibernate.saveOrUpdate(addNew);
  }

  /**
   * delete a grouper.properties database config value if it is there
   * @param configKey
   */
  private static void deleteTestConfig(String configKey) {
    Set<GrouperConfigHibernate> existing = GrouperDAOFactory.getFactory().getConfig()
        .findAll(ConfigFileName.GROUPER_PROPERTIES, null, configKey);
    for (GrouperConfigHibernate grouperConfigHibernate : GrouperUtil.nonNull(existing)) {
      grouperConfigHibernate.delete();
    }
  }

  /**
   * @param configKey
   * @param active T or F
   * @return point in time config rows of the key with that active flag
   */
  private static int pitCount(String configKey, String active) {
    return new GcDbAccess().sql("select count(1) from grouper_pit_config where config_key = ? and active = ?")
        .addBindVar(configKey).addBindVar(active).select(int.class);
  }

  /**
   * @param configKey
   * @param active T or F, there must be one row
   * @param column config_value or prev_config_value (a fixed name, not user input)
   * @return the column of the one point in time row of the key with that active flag
   */
  private static String pitValue(String configKey, String active, String column) {
    return new GcDbAccess().sql("select " + column + " from grouper_pit_config where config_key = ? and active = ?")
        .addBindVar(configKey).addBindVar(active).select(String.class);
  }

}
