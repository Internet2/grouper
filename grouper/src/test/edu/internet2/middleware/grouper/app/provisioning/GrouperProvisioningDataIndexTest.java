package edu.internet2.middleware.grouper.app.provisioning;

import java.util.Map;

import edu.internet2.middleware.grouper.app.sqlProvisioning.SqlProvisioner;
import edu.internet2.middleware.grouperClient.collections.MultiKey;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMembership;
import junit.framework.TestCase;
import junit.textui.TestRunner;

/**
 * GRP-7698: the sync group id and sync member id to membership wrapper map is built when it is needed
 * instead of kept up to date for the whole run.  No database is needed.
 */
public class GrouperProvisioningDataIndexTest extends TestCase {

  /**
   * run from the IDE
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GrouperProvisioningDataIndexTest("testSyncIdMapFromWrappersAndGroupUuidIndex"));
  }

  /**
   * @param name
   */
  public GrouperProvisioningDataIndexTest(String name) {
    super(name);
  }

  /**
   * @param syncGroupId
   * @param syncMemberId
   * @return the sync membership
   */
  private static GcGrouperSyncMembership newSyncMembership(String syncGroupId, String syncMemberId) {
    GcGrouperSyncMembership gcGrouperSyncMembership = new GcGrouperSyncMembership();
    gcGrouperSyncMembership.setId(syncGroupId + "_" + syncMemberId);
    gcGrouperSyncMembership.setGrouperSyncGroupId(syncGroupId);
    gcGrouperSyncMembership.setGrouperSyncMemberId(syncMemberId);
    return gcGrouperSyncMembership;
  }

  /**
   * @param grouperProvisioner
   * @param groupId
   * @param memberId
   * @param gcGrouperSyncMembership or null
   * @return the wrapper, not added anywhere
   */
  private static ProvisioningMembershipWrapper newWrapper(GrouperProvisioner grouperProvisioner, String groupId, String memberId,
      GcGrouperSyncMembership gcGrouperSyncMembership) {
    ProvisioningMembershipWrapper provisioningMembershipWrapper = new ProvisioningMembershipWrapper();
    provisioningMembershipWrapper.setGrouperProvisioner(grouperProvisioner);
    provisioningMembershipWrapper.setGroupIdMemberId(new MultiKey(groupId, memberId));
    provisioningMembershipWrapper.setGcGrouperSyncMembership(gcGrouperSyncMembership);
    return provisioningMembershipWrapper;
  }

  /**
   * the map has the wrappers with a sync membership from the wrapper set and from the group uuid member uuid
   * index (diagnostics only puts its wrapper there), and not the ones without a sync membership or removed
   */
  public void testSyncIdMapFromWrappersAndGroupUuidIndex() {
    GrouperProvisioner grouperProvisioner = new SqlProvisioner();
    GrouperProvisioningData grouperProvisioningData = grouperProvisioner.retrieveGrouperProvisioningData();
    GrouperProvisioningDataIndex grouperProvisioningDataIndex = grouperProvisioner.retrieveGrouperProvisioningDataIndex();

    ProvisioningMembershipWrapper inSet = newWrapper(grouperProvisioner, "group1", "member1", newSyncMembership("syncGroup1", "syncMember1"));
    grouperProvisioningData.addAndIndexMembershipWrapper(inSet);

    ProvisioningMembershipWrapper noSyncMembership = newWrapper(grouperProvisioner, "group1", "member2", null);
    grouperProvisioningData.addAndIndexMembershipWrapper(noSyncMembership);

    ProvisioningMembershipWrapper onlyInGroupUuidIndex = newWrapper(grouperProvisioner, "group1", "member3", newSyncMembership("syncGroup1", "syncMember3"));
    grouperProvisioningDataIndex.getGroupUuidMemberUuidToProvisioningMembershipWrapper().put(onlyInGroupUuidIndex.getGroupIdMemberId(), onlyInGroupUuidIndex);

    ProvisioningMembershipWrapper removed = newWrapper(grouperProvisioner, "group1", "member4", newSyncMembership("syncGroup1", "syncMember4"));
    grouperProvisioningData.addAndIndexMembershipWrapper(removed);
    grouperProvisioningData.removeAndUnindexMembershipWrapper(removed);

    Map<MultiKey, ProvisioningMembershipWrapper> syncIdToWrapper = grouperProvisioningDataIndex.getGrouperSyncGroupIdGrouperSyncMemberIdToProvisioningMembershipWrapper();

    assertEquals(2, syncIdToWrapper.size());
    assertSame(inSet, syncIdToWrapper.get(new MultiKey("syncGroup1", "syncMember1")));
    assertSame(onlyInGroupUuidIndex, syncIdToWrapper.get(new MultiKey("syncGroup1", "syncMember3")));

    // a new map each call, changes to it are not kept
    syncIdToWrapper.clear();
    assertEquals(2, grouperProvisioningDataIndex.getGrouperSyncGroupIdGrouperSyncMemberIdToProvisioningMembershipWrapper().size());
    assertNotSame(syncIdToWrapper, grouperProvisioningDataIndex.getGrouperSyncGroupIdGrouperSyncMemberIdToProvisioningMembershipWrapper());
  }

  /**
   * if the wrapper set and the group uuid member uuid index have different wrappers for the same sync membership,
   * the one in the index wins, it was the last one put in the old index (e.g. diagnostics)
   */
  public void testSyncIdMapGroupUuidIndexWins() {
    GrouperProvisioner grouperProvisioner = new SqlProvisioner();
    GrouperProvisioningData grouperProvisioningData = grouperProvisioner.retrieveGrouperProvisioningData();
    GrouperProvisioningDataIndex grouperProvisioningDataIndex = grouperProvisioner.retrieveGrouperProvisioningDataIndex();

    GcGrouperSyncMembership gcGrouperSyncMembership = newSyncMembership("syncGroup1", "syncMember1");

    ProvisioningMembershipWrapper inSet = newWrapper(grouperProvisioner, "group1", "member1", gcGrouperSyncMembership);
    grouperProvisioningData.addAndIndexMembershipWrapper(inSet);

    ProvisioningMembershipWrapper inGroupUuidIndex = newWrapper(grouperProvisioner, "group1", "member1", gcGrouperSyncMembership);
    grouperProvisioningDataIndex.getGroupUuidMemberUuidToProvisioningMembershipWrapper().put(inGroupUuidIndex.getGroupIdMemberId(), inGroupUuidIndex);

    Map<MultiKey, ProvisioningMembershipWrapper> syncIdToWrapper = grouperProvisioningDataIndex.getGrouperSyncGroupIdGrouperSyncMemberIdToProvisioningMembershipWrapper();

    assertEquals(1, syncIdToWrapper.size());
    assertSame(inGroupUuidIndex, syncIdToWrapper.get(new MultiKey("syncGroup1", "syncMember1")));
  }

  /**
   * the target group id target entity id index is no longer maintained, but adding a wrapper with a target
   * membership still sets the group id member id from the target membership and the deprecated getter lazily
   * builds the map from the wrappers
   */
  @SuppressWarnings("deprecation")
  public void testAddWrapperWithTargetMembershipSetsGroupIdMemberId() {
    GrouperProvisioner grouperProvisioner = new SqlProvisioner();
    GrouperProvisioningData grouperProvisioningData = grouperProvisioner.retrieveGrouperProvisioningData();
    GrouperProvisioningDataIndex grouperProvisioningDataIndex = grouperProvisioner.retrieveGrouperProvisioningDataIndex();

    ProvisioningMembership targetProvisioningMembership = new ProvisioningMembership();
    targetProvisioningMembership.setProvisioningGroupId("targetGroup1");
    targetProvisioningMembership.setProvisioningEntityId("targetEntity1");

    ProvisioningMembershipWrapper provisioningMembershipWrapper = new ProvisioningMembershipWrapper();
    provisioningMembershipWrapper.setGrouperProvisioner(grouperProvisioner);
    provisioningMembershipWrapper.setTargetProvisioningMembership(targetProvisioningMembership);

    grouperProvisioningData.addAndIndexMembershipWrapper(provisioningMembershipWrapper);

    assertEquals(new MultiKey("targetGroup1", "targetEntity1"), provisioningMembershipWrapper.getGroupIdMemberId());
    assertTrue(grouperProvisioningData.getProvisioningMembershipWrappers().contains(provisioningMembershipWrapper));

    ProvisioningMembership blankTargetMembership = new ProvisioningMembership();
    blankTargetMembership.setProvisioningGroupId("targetGroup2");
    ProvisioningMembershipWrapper blankTargetWrapper = new ProvisioningMembershipWrapper();
    blankTargetWrapper.setGrouperProvisioner(grouperProvisioner);
    blankTargetWrapper.setTargetProvisioningMembership(blankTargetMembership);
    grouperProvisioningData.addAndIndexMembershipWrapper(blankTargetWrapper);

    ProvisioningMembership removedTargetMembership = new ProvisioningMembership();
    removedTargetMembership.setProvisioningGroupId("targetGroup3");
    removedTargetMembership.setProvisioningEntityId("targetEntity3");
    ProvisioningMembershipWrapper removedTargetWrapper = new ProvisioningMembershipWrapper();
    removedTargetWrapper.setGrouperProvisioner(grouperProvisioner);
    removedTargetWrapper.setTargetProvisioningMembership(removedTargetMembership);
    grouperProvisioningData.addAndIndexMembershipWrapper(removedTargetWrapper);
    grouperProvisioningData.removeAndUnindexMembershipWrapper(removedTargetWrapper);

    Map<MultiKey, ProvisioningMembershipWrapper> targetIdToWrapper = grouperProvisioningDataIndex.getTargetGroupIdTargetEntityIdToProvisioningMembershipWrapper();
    assertEquals(1, targetIdToWrapper.size());
    assertSame(provisioningMembershipWrapper, targetIdToWrapper.get(new MultiKey("targetGroup1", "targetEntity1")));

    // a new map each call, changes to it are not kept
    targetIdToWrapper.clear();
    assertEquals(1, grouperProvisioningDataIndex.getTargetGroupIdTargetEntityIdToProvisioningMembershipWrapper().size());
    assertNotSame(targetIdToWrapper, grouperProvisioningDataIndex.getTargetGroupIdTargetEntityIdToProvisioningMembershipWrapper());
  }

}
