package edu.internet2.middleware.grouper.app.tableSync;

import java.sql.Timestamp;

import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSync;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMembership;
import junit.framework.TestCase;
import junit.textui.TestRunner;

/**
 * GRP-7702: GcGrouperSyncMembership keeps a hash of the fields compared to the database instead of a full copy.
 * A change to any compared field must be stored, and no change, or a change set back, must not be stored.
 * No database is needed.
 */
public class GcGrouperSyncMembershipDbVersionTest extends TestCase {

  /**
   * run from the IDE
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GcGrouperSyncMembershipDbVersionTest("testEachComparedFieldChangeIsDifferent"));
  }

  /**
   * @param name
   */
  public GcGrouperSyncMembershipDbVersionTest(String name) {
    super(name);
  }

  /**
   * @return a membership with every compared field set, like one read from the database
   */
  private static GcGrouperSyncMembership newMembership() {
    GcGrouperSyncMembership gcGrouperSyncMembership = new GcGrouperSyncMembership();
    gcGrouperSyncMembership.setId("mship1");
    gcGrouperSyncMembership.setGrouperSyncGroupId("syncGroup1");
    gcGrouperSyncMembership.setGrouperSyncMemberId("syncMember1");
    gcGrouperSyncMembership.setErrorCodeDb("ERR");
    gcGrouperSyncMembership.setErrorMessage("some error");
    gcGrouperSyncMembership.setErrorTimestamp(new Timestamp(1000L));
    gcGrouperSyncMembership.setInTargetDb("T");
    gcGrouperSyncMembership.setInTargetInsertOrExistsDb("F");
    gcGrouperSyncMembership.setInTargetStart(new Timestamp(2000L));
    gcGrouperSyncMembership.setInTargetEnd(new Timestamp(3000L));
    gcGrouperSyncMembership.setMembershipId("abc");
    gcGrouperSyncMembership.setMembershipId2("def");
    gcGrouperSyncMembership.setMetadataUpdated(new Timestamp(4000L));
    return gcGrouperSyncMembership;
  }

  /**
   * new objects are stored, after a reset nothing is stored, after a delete it is stored again
   */
  public void testNewResetDelete() {
    GcGrouperSyncMembership gcGrouperSyncMembership = newMembership();
    assertTrue(gcGrouperSyncMembership.dbVersionDifferent());

    gcGrouperSyncMembership.dbVersionReset();
    assertFalse(gcGrouperSyncMembership.dbVersionDifferent());

    gcGrouperSyncMembership.dbVersionDelete();
    assertTrue(gcGrouperSyncMembership.dbVersionDifferent());

    GcGrouperSyncMembership empty = new GcGrouperSyncMembership();
    assertTrue(empty.dbVersionDifferent());
    empty.dbVersionReset();
    assertFalse(empty.dbVersionDifferent());
  }

  /**
   * each compared field: a change is different, setting it back is not
   */
  public void testEachComparedFieldChangeIsDifferent() {
    GcGrouperSyncMembership m = newMembership();
    m.dbVersionReset();

    m.setId("mship2");
    assertTrue(m.dbVersionDifferent());
    m.setId("mship1");
    assertFalse(m.dbVersionDifferent());

    m.setGrouperSyncGroupId("syncGroup2");
    assertTrue(m.dbVersionDifferent());
    m.setGrouperSyncGroupId("syncGroup1");
    assertFalse(m.dbVersionDifferent());

    m.setGrouperSyncMemberId("syncMember2");
    assertTrue(m.dbVersionDifferent());
    m.setGrouperSyncMemberId("syncMember1");
    assertFalse(m.dbVersionDifferent());

    m.setErrorCodeDb(null);
    assertTrue(m.dbVersionDifferent());
    m.setErrorCodeDb("ERR");
    assertFalse(m.dbVersionDifferent());

    m.setErrorMessage("some error2");
    assertTrue(m.dbVersionDifferent());
    m.setErrorMessage("some error");
    assertFalse(m.dbVersionDifferent());

    m.setErrorTimestamp(new Timestamp(1001L));
    assertTrue(m.dbVersionDifferent());
    m.setErrorTimestamp(new Timestamp(1000L));
    assertFalse(m.dbVersionDifferent());

    m.setInTargetDb("F");
    assertTrue(m.dbVersionDifferent());
    m.setInTargetDb("T");
    assertFalse(m.dbVersionDifferent());

    m.setInTargetInsertOrExistsDb("T");
    assertTrue(m.dbVersionDifferent());
    m.setInTargetInsertOrExistsDb("F");
    assertFalse(m.dbVersionDifferent());

    m.setInTargetStart(null);
    assertTrue(m.dbVersionDifferent());
    m.setInTargetStart(new Timestamp(2000L));
    assertFalse(m.dbVersionDifferent());

    m.setInTargetEnd(new Timestamp(3001L));
    assertTrue(m.dbVersionDifferent());
    m.setInTargetEnd(new Timestamp(3000L));
    assertFalse(m.dbVersionDifferent());

    m.setMembershipId("abd");
    assertTrue(m.dbVersionDifferent());
    m.setMembershipId("abc");
    assertFalse(m.dbVersionDifferent());

    m.setMembershipId2(null);
    assertTrue(m.dbVersionDifferent());
    m.setMembershipId2("def");
    assertFalse(m.dbVersionDifferent());

    m.setMetadataUpdated(new Timestamp(4001L));
    assertTrue(m.dbVersionDifferent());
    m.setMetadataUpdated(new Timestamp(4000L));
    assertFalse(m.dbVersionDifferent());
  }

  /**
   * values are compared, not object identity, and the fields that were not compared before still are not
   */
  public void testEqualValuesAndFieldsNotCompared() {
    GcGrouperSyncMembership m = newMembership();
    m.dbVersionReset();

    m.setErrorMessage(new String("some error"));
    m.setInTargetStart(new Timestamp(2000L));
    assertFalse(m.dbVersionDifferent());

    m.setLastUpdated(new Timestamp(5000L));
    m.setConnectionName("someConnection");
    m.setGrouperSync(new GcGrouperSync());
    m.setGrouperSyncId("someSyncId");
    assertFalse(m.dbVersionDifferent());
  }

  /**
   * null and empty string are different, a Timestamp that differs only in nanos is different (like Timestamp.equals),
   * and moving a value from one field to another is different
   */
  public void testNullEmptyNanosAndSwappedFields() {
    GcGrouperSyncMembership m = newMembership();
    m.setMembershipId2(null);
    m.dbVersionReset();
    m.setMembershipId2("");
    assertTrue(m.dbVersionDifferent());

    m = newMembership();
    m.dbVersionReset();
    Timestamp nanos = new Timestamp(2000L);
    nanos.setNanos(nanos.getNanos() + 1);
    m.setInTargetStart(nanos);
    assertTrue(m.dbVersionDifferent());

    m = newMembership();
    m.dbVersionReset();
    m.setMembershipId("def");
    m.setMembershipId2("abc");
    assertTrue(m.dbVersionDifferent());
  }

  /**
   * a Timestamp changed in place is now seen as a change (the old copy shared the Timestamp object so it was not)
   */
  public void testTimestampChangedInPlaceIsDifferent() {
    GcGrouperSyncMembership m = newMembership();
    m.dbVersionReset();
    m.getInTargetEnd().setTime(9000L);
    assertTrue(m.dbVersionDifferent());
  }

}
