package edu.internet2.middleware.grouper.app.provisioning;

import java.util.Collections;

import edu.internet2.middleware.grouperClient.collections.MultiKey;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMembership;
import junit.framework.TestCase;
import junit.textui.TestRunner;

/**
 * A membership wrapper keeps its group id / member id key and sync key when an equal key is set again, so the wrapper
 * and the index keyed with it share one MultiKey.  A matched target membership uses the grouper target membership's
 * matching id when they are equal.  No database is needed.
 */
public class ProvisioningMembershipSharedKeysTest extends TestCase {

  /**
   * run from the IDE
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new ProvisioningMembershipSharedKeysTest("testGroupIdMemberIdKeptWhenEqual"));
  }

  /**
   * @param name
   */
  public ProvisioningMembershipSharedKeysTest(String name) {
    super(name);
  }

  /**
   * an equal group id / member id key keeps the current instance, a different one replaces it
   */
  public void testGroupIdMemberIdKeptWhenEqual() {
    ProvisioningMembershipWrapper provisioningMembershipWrapper = new ProvisioningMembershipWrapper();
    MultiKey groupIdMemberId = new MultiKey("group1", "member1");
    provisioningMembershipWrapper.setGroupIdMemberId(groupIdMemberId);

    provisioningMembershipWrapper.setGroupIdMemberId(new MultiKey("group1", "member1"));
    assertSame(groupIdMemberId, provisioningMembershipWrapper.getGroupIdMemberId());

    ProvisioningMembership grouperProvisioningMembership = new ProvisioningMembership(false);
    grouperProvisioningMembership.setProvisioningGroupId("group1");
    grouperProvisioningMembership.setProvisioningEntityId("member1");
    provisioningMembershipWrapper.setGrouperProvisioningMembership(grouperProvisioningMembership);
    assertSame(groupIdMemberId, provisioningMembershipWrapper.getGroupIdMemberId());

    MultiKey other = new MultiKey("group1", "member2");
    provisioningMembershipWrapper.setGroupIdMemberId(other);
    assertSame(other, provisioningMembershipWrapper.getGroupIdMemberId());

    provisioningMembershipWrapper.setGroupIdMemberId(null);
    assertNull(provisioningMembershipWrapper.getGroupIdMemberId());
  }

  /**
   * setting the sync membership again, or an equal sync key, keeps the current sync key instance
   */
  public void testSyncKeyKeptWhenEqual() {
    ProvisioningMembershipWrapper provisioningMembershipWrapper = new ProvisioningMembershipWrapper();
    GcGrouperSyncMembership gcGrouperSyncMembership = new GcGrouperSyncMembership();
    gcGrouperSyncMembership.setGrouperSyncGroupId("syncGroup1");
    gcGrouperSyncMembership.setGrouperSyncMemberId("syncMember1");

    provisioningMembershipWrapper.setGcGrouperSyncMembership(gcGrouperSyncMembership);
    MultiKey syncKey = provisioningMembershipWrapper.getSyncGroupIdSyncMemberId();
    assertEquals(new MultiKey("syncGroup1", "syncMember1"), syncKey);

    provisioningMembershipWrapper.setGcGrouperSyncMembership(gcGrouperSyncMembership);
    provisioningMembershipWrapper.setSyncGroupIdSyncMemberId(new MultiKey("syncGroup1", "syncMember1"));
    assertSame(syncKey, provisioningMembershipWrapper.getSyncGroupIdSyncMemberId());

    gcGrouperSyncMembership.setGrouperSyncMemberId("syncMember2");
    provisioningMembershipWrapper.setGcGrouperSyncMembership(gcGrouperSyncMembership);
    assertEquals(new MultiKey("syncGroup1", "syncMember2"), provisioningMembershipWrapper.getSyncGroupIdSyncMemberId());
  }

  /**
   * @param value
   * @return a membership with a matching id like idTargetMemberships makes
   */
  private static ProvisioningMembership membershipWithMatchingId(Object value) {
    ProvisioningUpdatableAttributeAndValue provisioningUpdatableAttributeAndValue = new ProvisioningUpdatableAttributeAndValue(
        null, "id", value, GrouperProvisioningConfigurationAttributeType.membership);
    provisioningUpdatableAttributeAndValue.setCurrentValue(true);
    ProvisioningMembership provisioningMembership = new ProvisioningMembership(false);
    provisioningMembership.setMatchingIdAttributeNameToValues(Collections.singletonList(provisioningUpdatableAttributeAndValue));
    return provisioningMembership;
  }

  /**
   * an equal matching id is shared, a different one or one whose value is not equal (only its string is) is not
   */
  public void testMatchingIdSharedWhenEqual() {
    ProvisioningMembership grouperTargetMembership = membershipWithMatchingId(new MultiKey("group1", "entity1"));
    ProvisioningMembership targetMembership = membershipWithMatchingId(new MultiKey("group1", "entity1"));
    GrouperProvisioningMatchingIdIndex.shareMembershipMatchingIdIfEqual(grouperTargetMembership, targetMembership);
    assertSame(grouperTargetMembership.getMatchingIdAttributeNameToValues(), targetMembership.getMatchingIdAttributeNameToValues());

    ProvisioningMembership otherTarget = membershipWithMatchingId(new MultiKey("group1", "entity2"));
    GrouperProvisioningMatchingIdIndex.shareMembershipMatchingIdIfEqual(grouperTargetMembership, otherTarget);
    assertNotSame(grouperTargetMembership.getMatchingIdAttributeNameToValues(), otherTarget.getMatchingIdAttributeNameToValues());

    ProvisioningMembership numbers = membershipWithMatchingId(new MultiKey(123L, 456L));
    ProvisioningMembership strings = membershipWithMatchingId(new MultiKey("123", "456"));
    GrouperProvisioningMatchingIdIndex.shareMembershipMatchingIdIfEqual(numbers, strings);
    assertNotSame(numbers.getMatchingIdAttributeNameToValues(), strings.getMatchingIdAttributeNameToValues());

    ProvisioningMembership noMatchingId = new ProvisioningMembership(false);
    GrouperProvisioningMatchingIdIndex.shareMembershipMatchingIdIfEqual(grouperTargetMembership, noMatchingId);
    assertNull(noMatchingId.getMatchingIdAttributeNameToValues());
  }

}
