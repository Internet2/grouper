package edu.internet2.middleware.grouper.app.tableSync;

import java.sql.Timestamp;
import java.util.List;

import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSync;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMember;
import junit.framework.TestCase;
import junit.textui.TestRunner;

/**
 * GcGrouperSyncMember keeps a hash of the fields compared to the database instead of a full copy (like
 * GcGrouperSyncMembership in GRP-7702).  A change to any compared field must be stored, and no change, or a change set
 * back, must not be stored.  No database is needed.
 */
public class GcGrouperSyncMemberDbVersionTest extends TestCase {

  /**
   * run from the IDE
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GcGrouperSyncMemberDbVersionTest("testEachComparedFieldChangeIsDifferent"));
  }

  /**
   * @param name
   */
  public GcGrouperSyncMemberDbVersionTest(String name) {
    super(name);
  }

  /**
   * the String fields compared to the database
   */
  private static final List<String> COMPARED_STRING_FIELDS = GrouperUtil.toList("errorCodeDb", "errorMessage",
      "grouperSyncId", "id", "inTargetDb", "inTargetInsertOrExistsDb", "entityAttributeValueCache0",
      "entityAttributeValueCache1", "memberId", "entityAttributeValueCache2", "entityAttributeValueCache3",
      "metadataJson", "provisionableDb", "sourceId", "subjectId", "subjectIdentifier");

  /**
   * the Timestamp fields compared to the database
   */
  private static final List<String> COMPARED_TIMESTAMP_FIELDS = GrouperUtil.toList("errorTimestamp", "inTargetEnd",
      "inTargetStart", "lastTimeWorkWasDone", "lastUserMetadataSync", "lastUserMetadataSyncStart", "lastUserSync",
      "lastUserSyncStart", "metadataUpdated", "provisionableEnd", "provisionableStart");

  /**
   * @return a member with every compared field set, like one read from the database
   */
  private static GcGrouperSyncMember newMember() {
    GcGrouperSyncMember gcGrouperSyncMember = new GcGrouperSyncMember();
    for (String fieldName : COMPARED_STRING_FIELDS) {
      GrouperUtil.assignField(gcGrouperSyncMember, fieldName, fieldName + "Value");
    }
    long millis = 1000L;
    for (String fieldName : COMPARED_TIMESTAMP_FIELDS) {
      GrouperUtil.assignField(gcGrouperSyncMember, fieldName, new Timestamp(millis));
      millis += 1000L;
    }
    return gcGrouperSyncMember;
  }

  /**
   * new members are stored, after a reset nothing is stored, after a delete it is stored again
   */
  public void testNewResetDelete() {
    GcGrouperSyncMember gcGrouperSyncMember = newMember();
    assertTrue(gcGrouperSyncMember.dbVersionDifferent());

    gcGrouperSyncMember.dbVersionReset();
    assertFalse(gcGrouperSyncMember.dbVersionDifferent());

    gcGrouperSyncMember.dbVersionDelete();
    assertTrue(gcGrouperSyncMember.dbVersionDifferent());
  }

  /**
   * each compared field: a change is different, setting it back (as a new equal object) is not, and null is different
   */
  public void testEachComparedFieldChangeIsDifferent() {
    GcGrouperSyncMember gcGrouperSyncMember = newMember();
    gcGrouperSyncMember.dbVersionReset();

    for (String fieldName : COMPARED_STRING_FIELDS) {
      String original = (String)GrouperUtil.fieldValue(gcGrouperSyncMember, fieldName);
      GrouperUtil.assignField(gcGrouperSyncMember, fieldName, original + "2");
      assertTrue(fieldName, gcGrouperSyncMember.dbVersionDifferent());
      GrouperUtil.assignField(gcGrouperSyncMember, fieldName, null);
      assertTrue(fieldName, gcGrouperSyncMember.dbVersionDifferent());
      GrouperUtil.assignField(gcGrouperSyncMember, fieldName, new String(original));
      assertFalse(fieldName, gcGrouperSyncMember.dbVersionDifferent());
    }

    for (String fieldName : COMPARED_TIMESTAMP_FIELDS) {
      Timestamp original = (Timestamp)GrouperUtil.fieldValue(gcGrouperSyncMember, fieldName);
      GrouperUtil.assignField(gcGrouperSyncMember, fieldName, new Timestamp(original.getTime() + 1));
      assertTrue(fieldName, gcGrouperSyncMember.dbVersionDifferent());
      GrouperUtil.assignField(gcGrouperSyncMember, fieldName, null);
      assertTrue(fieldName, gcGrouperSyncMember.dbVersionDifferent());
      GrouperUtil.assignField(gcGrouperSyncMember, fieldName, new Timestamp(original.getTime()));
      assertFalse(fieldName, gcGrouperSyncMember.dbVersionDifferent());
    }
  }

  /**
   * the fields that were not compared before still are not
   */
  public void testFieldsNotCompared() {
    GcGrouperSyncMember gcGrouperSyncMember = newMember();
    gcGrouperSyncMember.dbVersionReset();

    gcGrouperSyncMember.setLastUpdated(new Timestamp(99000L));
    gcGrouperSyncMember.setConnectionName("someConnection");
    assertFalse(gcGrouperSyncMember.dbVersionDifferent());

    gcGrouperSyncMember.setGrouperSync(new GcGrouperSync());
    // setGrouperSync also sets grouperSyncId, which is compared
    assertTrue(gcGrouperSyncMember.dbVersionDifferent());
  }

}
