package edu.internet2.middleware.grouper.app.tableSync;

import java.util.List;
import java.util.Map;

import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.collections.MultiKey;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSync;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncDao;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncGroup;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMember;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMembership;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMembershipDao;
import junit.textui.TestRunner;

/**
 * GRP-7699: sync memberships read from the database use the id strings of the cached sync groups and sync members
 * and the T and F constants, in the membership, its dbVersion copy and the cache key, so the strings read from each
 * row are not kept
 */
public class GcGrouperSyncMembershipDaoSharedStringsTest extends GrouperTest {

  /**
   * run from the IDE
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GcGrouperSyncMembershipDaoSharedStringsTest("testRetrieveAllSharesStrings"));
  }

  /**
   * @param name
   */
  public GcGrouperSyncMembershipDaoSharedStringsTest(String name) {
    super(name);
  }

  /**
   * provisioner name of the sync used in this test
   */
  private static final String PROVISIONER_NAME = "grp7699sharedStrings";

  /**
   * delete the sync and its objects if there
   */
  private static void deleteSync() {
    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveByProvisionerName(null, PROVISIONER_NAME);
    if (gcGrouperSync != null) {
      gcGrouperSync.getGcGrouperSyncMembershipDao().membershipDeleteAll(true);
      gcGrouperSync.getGcGrouperSyncGroupDao().groupDeleteAll(true, true);
      gcGrouperSync.getGcGrouperSyncMemberDao().memberDeleteAll(true, true);
      gcGrouperSync.getGcGrouperSyncDao().delete();
    }
  }

  /**
   * load sync groups, sync members, then sync memberships like a full sync does, and check the strings are shared
   */
  @SuppressWarnings("unchecked")
  public void testRetrieveAllSharesStrings() {

    deleteSync();

    try {
      GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveOrCreateByProvisionerName(null, PROVISIONER_NAME);
      gcGrouperSync.getGcGrouperSyncGroupDao().groupCreateByGroupId("group1");
      gcGrouperSync.getGcGrouperSyncGroupDao().groupCreateByGroupId("group2");
      gcGrouperSync.getGcGrouperSyncMemberDao().memberCreateByMemberId("member1");
      gcGrouperSync.getGcGrouperSyncMemberDao().memberCreateByMemberId("member2");

      GcGrouperSyncMembership inTarget = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveOrCreateByGroupIdAndMemberId("group1", "member1");
      inTarget.setInTarget(true);
      inTarget.setInTargetInsertOrExists(false);
      GcGrouperSyncMembership notInTarget = gcGrouperSync.getGcGrouperSyncMembershipDao().membershipRetrieveOrCreateByGroupIdAndMemberId("group2", "member2");
      notInTarget.setInTarget(false);
      notInTarget.setInTargetInsertOrExists(true);
      gcGrouperSync.getGcGrouperSyncDao().storeAllObjects();

      // new objects and caches, read in the same order as a full sync
      gcGrouperSync = GcGrouperSyncDao.retrieveOrCreateByProvisionerName(null, PROVISIONER_NAME);
      gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveAll();
      gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveAll();
      GcGrouperSyncMembershipDao gcGrouperSyncMembershipDao = gcGrouperSync.getGcGrouperSyncMembershipDao();
      List<GcGrouperSyncMembership> gcGrouperSyncMemberships = gcGrouperSyncMembershipDao.membershipRetrieveAll();
      assertEquals(2, gcGrouperSyncMemberships.size());

      Map<MultiKey, GcGrouperSyncMembership> cache = (Map<MultiKey, GcGrouperSyncMembership>) GrouperUtil.fieldValue(
          gcGrouperSyncMembershipDao, "internalCacheSyncMemberships");
      assertEquals(2, cache.size());

      for (MultiKey syncGroupIdSyncMemberId : cache.keySet()) {
        GcGrouperSyncMembership gcGrouperSyncMembership = cache.get(syncGroupIdSyncMemberId);
        GcGrouperSyncGroup gcGrouperSyncGroup = gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveByIdFromCache(gcGrouperSyncMembership.getGrouperSyncGroupId());
        GcGrouperSyncMember gcGrouperSyncMember = gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveByIdFromCache(gcGrouperSyncMembership.getGrouperSyncMemberId());
        assertNotNull(gcGrouperSyncGroup);
        assertNotNull(gcGrouperSyncMember);

        assertSame(gcGrouperSyncGroup.getId(), gcGrouperSyncMembership.getGrouperSyncGroupId());
        assertSame(gcGrouperSyncMember.getId(), gcGrouperSyncMembership.getGrouperSyncMemberId());
        assertSame(gcGrouperSyncGroup.getId(), syncGroupIdSyncMemberId.getKey(0));
        assertSame(gcGrouperSyncMember.getId(), syncGroupIdSyncMemberId.getKey(1));

        if ("group1".equals(gcGrouperSyncGroup.getGroupId())) {
          assertSame("T", gcGrouperSyncMembership.getInTargetDb());
          assertSame("F", gcGrouperSyncMembership.getInTargetInsertOrExistsDb());
        } else {
          assertEquals("group2", gcGrouperSyncGroup.getGroupId());
          assertSame("F", gcGrouperSyncMembership.getInTargetDb());
          assertSame("T", gcGrouperSyncMembership.getInTargetInsertOrExistsDb());
        }

        GcGrouperSyncMembership dbVersion = (GcGrouperSyncMembership) GrouperUtil.fieldValue(gcGrouperSyncMembership, "dbVersion");
        assertNotNull(dbVersion);
        assertSame(gcGrouperSyncGroup.getId(), dbVersion.getGrouperSyncGroupId());
        assertSame(gcGrouperSyncMember.getId(), dbVersion.getGrouperSyncMemberId());
        assertSame(gcGrouperSyncMembership.getInTargetDb(), dbVersion.getInTargetDb());
        assertSame(gcGrouperSyncMembership.getInTargetInsertOrExistsDb(), dbVersion.getInTargetInsertOrExistsDb());
        assertFalse(gcGrouperSyncMembership.dbVersionDifferent());
      }

      // nothing changed so nothing is stored
      assertEquals(0, gcGrouperSyncMembershipDao.internal_membershipStoreAll());

      // a change is still stored
      gcGrouperSyncMemberships.get(0).setErrorMessage("abc");
      assertTrue(gcGrouperSyncMemberships.get(0).dbVersionDifferent());
      assertEquals(1, gcGrouperSyncMembershipDao.internal_membershipStoreAll());

    } finally {
      deleteSync();
    }
  }

}
