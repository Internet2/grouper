package edu.internet2.middleware.grouper.app.membershipRequire;

import java.sql.Timestamp;

import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import junit.textui.TestRunner;

/**
 * test the membership require change log dao
 */
public class GrouperMembershipRequireChangeDaoTest extends GrouperTest {

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GrouperMembershipRequireChangeDaoTest("testDeleteOldRecordsDefaultDays"));
  }

  /**
   * @param name
   */
  public GrouperMembershipRequireChangeDaoTest(String name) {
    super(name);
  }

  /**
   * the default of 90 days in millis does not fit in an int, only records older than that should be deleted
   */
  public void testDeleteOldRecordsDefaultDays() {
    Long idNow = createChange(0);
    Long id89days = createChange(89);
    Long id91days = createChange(91);

    GrouperMembershipRequireChangeDao.deleteOldRecords();

    assertEquals(1, countChange(idNow));
    assertEquals(1, countChange(id89days));
    assertEquals(0, countChange(id91days));
  }

  /**
   * @param daysOld
   * @return the id of the record
   */
  private static Long createChange(int daysOld) {
    GrouperMembershipRequireChange grouperMembershipRequireChange = new GrouperMembershipRequireChange();
    grouperMembershipRequireChange.setMemberId("junitMemberId");
    grouperMembershipRequireChange.setGroupId("junitGroupId");
    grouperMembershipRequireChange.setConfigId("junitConfigId");
    grouperMembershipRequireChange.setEngineDb("H");
    grouperMembershipRequireChange.setTheTimestamp(new Timestamp(System.currentTimeMillis() - daysOld * 24L * 60 * 60 * 1000));
    grouperMembershipRequireChange.store();
    return grouperMembershipRequireChange.getId();
  }

  /**
   * @param id
   * @return 1 if the record exists, 0 if not
   */
  private static int countChange(Long id) {
    return new GcDbAccess().sql("select count(1) from grouper_mship_req_change where id = ?").addBindVar(id).select(int.class);
  }

}
