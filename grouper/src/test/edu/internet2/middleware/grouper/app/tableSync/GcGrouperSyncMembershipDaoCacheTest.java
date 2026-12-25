package edu.internet2.middleware.grouper.app.tableSync;

import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSync;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMembership;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMembershipDao;
import junit.framework.TestCase;
import junit.textui.TestRunner;

/**
 * GRP-7698: the sync membership cache by id is built on first use from the cache by sync group id and
 * sync member id.  A deleted membership must not come back when that happens.  No database is needed,
 * only the cache methods are used.
 */
public class GcGrouperSyncMembershipDaoCacheTest extends TestCase {

  /**
   * run from the IDE
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GcGrouperSyncMembershipDaoCacheTest("testCacheByIdDoesNotReturnDeletedMembership"));
  }

  /**
   * @param name
   */
  public GcGrouperSyncMembershipDaoCacheTest(String name) {
    super(name);
  }

  /**
   * a sync membership like provisioning makes them, without a membership id
   * @param id
   * @param syncGroupId
   * @param syncMemberId
   * @return the sync membership
   */
  private static GcGrouperSyncMembership newSyncMembership(String id, String syncGroupId, String syncMemberId) {
    GcGrouperSyncMembership gcGrouperSyncMembership = new GcGrouperSyncMembership();
    gcGrouperSyncMembership.setId(id);
    gcGrouperSyncMembership.setGrouperSyncGroupId(syncGroupId);
    gcGrouperSyncMembership.setGrouperSyncMemberId(syncMemberId);
    return gcGrouperSyncMembership;
  }

  /**
   * delete before the cache by id is built.  Before the fix the delete left the membership in the cache by
   * sync group id and sync member id (it checked the membership id, which provisioning does not set), so
   * building the cache by id brought the deleted membership back
   */
  public void testCacheByIdDoesNotReturnDeletedMembership() {
    GcGrouperSyncMembershipDao gcGrouperSyncMembershipDao = new GcGrouperSync().getGcGrouperSyncMembershipDao();

    GcGrouperSyncMembership deleted = newSyncMembership("mship1", "syncGroup1", "syncMember1");
    GcGrouperSyncMembership kept = newSyncMembership("mship2", "syncGroup1", "syncMember2");
    assertNull(deleted.getMembershipId());

    gcGrouperSyncMembershipDao.internal_membershipCacheReplace(deleted);
    gcGrouperSyncMembershipDao.internal_membershipCacheReplace(kept);
    gcGrouperSyncMembershipDao.internal_membershipCacheDelete(deleted);

    assertNull(gcGrouperSyncMembershipDao.internal_membershipRetrieveFromCacheById("mship1"));
    assertSame(kept, gcGrouperSyncMembershipDao.internal_membershipRetrieveFromCacheById("mship2"));
  }

  /**
   * memberships cached before the cache by id is built are in it, and once built it is kept up to date
   */
  public void testCacheByIdBuiltOnFirstUseThenMaintained() {
    GcGrouperSyncMembershipDao gcGrouperSyncMembershipDao = new GcGrouperSync().getGcGrouperSyncMembershipDao();

    GcGrouperSyncMembership before = newSyncMembership("mship1", "syncGroup1", "syncMember1");
    gcGrouperSyncMembershipDao.internal_membershipCacheReplace(before);

    // builds the cache by id
    assertSame(before, gcGrouperSyncMembershipDao.internal_membershipRetrieveFromCacheById("mship1"));
    assertNull(gcGrouperSyncMembershipDao.internal_membershipRetrieveFromCacheById("mship2"));

    GcGrouperSyncMembership after = newSyncMembership("mship2", "syncGroup1", "syncMember2");
    gcGrouperSyncMembershipDao.internal_membershipCacheReplace(after);
    assertSame(after, gcGrouperSyncMembershipDao.internal_membershipRetrieveFromCacheById("mship2"));

    // another instance of the same row replaces the cached one
    GcGrouperSyncMembership reread = newSyncMembership("mship1", "syncGroup1", "syncMember1");
    gcGrouperSyncMembershipDao.internal_membershipCacheReplace(reread);
    assertSame(reread, gcGrouperSyncMembershipDao.internal_membershipRetrieveFromCacheById("mship1"));

    gcGrouperSyncMembershipDao.internal_membershipCacheDelete(after);
    assertNull(gcGrouperSyncMembershipDao.internal_membershipRetrieveFromCacheById("mship2"));
    assertSame(reread, gcGrouperSyncMembershipDao.internal_membershipRetrieveFromCacheById("mship1"));
  }

}
