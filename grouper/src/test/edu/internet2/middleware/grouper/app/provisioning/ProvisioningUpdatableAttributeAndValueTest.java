package edu.internet2.middleware.grouper.app.provisioning;

import java.util.HashSet;
import java.util.Set;

import edu.internet2.middleware.grouperClient.collections.MultiKey;
import junit.framework.TestCase;
import junit.textui.TestRunner;

/**
 * A membership matching id that is a MultiKey is compared on its keys as strings instead of keeping a compareValue
 * string of the whole MultiKey (to save memory).  Matching ids that were equal before (same MultiKey.toString()) must
 * still be equal, except where a key contains ", " and only the joined string matched.  No database is needed.
 */
public class ProvisioningUpdatableAttributeAndValueTest extends TestCase {

  /**
   * run from the IDE
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new ProvisioningUpdatableAttributeAndValueTest("testMembershipMultiKeyEquality"));
  }

  /**
   * @param name
   */
  public ProvisioningUpdatableAttributeAndValueTest(String name) {
    super(name);
  }

  /**
   * @param value
   * @return a membership matching id like idTargetMemberships makes
   */
  private static ProvisioningUpdatableAttributeAndValue membershipMatchingId(Object value) {
    ProvisioningUpdatableAttributeAndValue provisioningUpdatableAttributeAndValue = new ProvisioningUpdatableAttributeAndValue(
        null, "id", value, GrouperProvisioningConfigurationAttributeType.membership);
    provisioningUpdatableAttributeAndValue.setCurrentValue(true);
    return provisioningUpdatableAttributeAndValue;
  }

  /**
   * equal string keys match, different keys do not, and no compare string is kept
   */
  public void testMembershipMultiKeyEquality() {
    ProvisioningUpdatableAttributeAndValue grouperSide = membershipMatchingId(new MultiKey("group1", "entity1"));
    ProvisioningUpdatableAttributeAndValue targetSide = membershipMatchingId(new MultiKey("group1", "entity1"));
    ProvisioningUpdatableAttributeAndValue other = membershipMatchingId(new MultiKey("group1", "entity2"));

    assertNull(grouperSide.getCompareValue());
    assertEquals(grouperSide, targetSide);
    assertEquals(grouperSide.hashCode(), targetSide.hashCode());
    assertFalse(grouperSide.equals(other));

    Set<ProvisioningUpdatableAttributeAndValue> matchingIds = new HashSet<ProvisioningUpdatableAttributeAndValue>();
    matchingIds.add(grouperSide);
    assertTrue(matchingIds.contains(targetSide));
    assertFalse(matchingIds.contains(other));
  }

  /**
   * keys of different types with the same string still match, as they did when the MultiKey string was compared
   */
  public void testMembershipMultiKeyMixedTypes() {
    ProvisioningUpdatableAttributeAndValue numbers = membershipMatchingId(new MultiKey(123L, 456));
    ProvisioningUpdatableAttributeAndValue strings = membershipMatchingId(new MultiKey("123", "456"));
    assertEquals(numbers, strings);
    assertEquals(numbers.hashCode(), strings.hashCode());

    ProvisioningUpdatableAttributeAndValue nullKey = membershipMatchingId(new MultiKey(new Object[] {"group1", null}));
    ProvisioningUpdatableAttributeAndValue nullString = membershipMatchingId(new MultiKey("group1", "null"));
    assertEquals(nullKey, nullString);
  }

  /**
   * short numeric ids (e.g. from a SQL table) have few hash collisions, or matching many memberships is slow
   */
  public void testMembershipMultiKeyHashNumericIds() {
    Set<Integer> hashCodes = new HashSet<Integer>();
    for (int group = 0; group < 100; group++) {
      for (int entity = 0; entity < 1000; entity++) {
        hashCodes.add(membershipMatchingId(new MultiKey(String.valueOf(1000 + group), String.valueOf(10000 + entity))).hashCode());
      }
    }
    // 100000 matching ids.  hashing the MultiKey as a whole gives far fewer
    assertTrue("distinct hash codes: " + hashCodes.size(), hashCodes.size() > 90000);
  }

  /**
   * a key with ", " no longer matches a different split of the same joined string (it did before, by accident)
   */
  public void testMembershipMultiKeyCommaInKey() {
    ProvisioningUpdatableAttributeAndValue first = membershipMatchingId(new MultiKey("cn=a, ou=b", "x"));
    ProvisioningUpdatableAttributeAndValue second = membershipMatchingId(new MultiKey("cn=a", "ou=b, x"));
    assertEquals(new MultiKey("cn=a, ou=b", "x").toString(), new MultiKey("cn=a", "ou=b, x").toString());
    assertFalse(first.equals(second));
  }

  /**
   * a membership matching id that is not a MultiKey keeps its compare string, a clone is equal, and toString shows
   * what is compared
   */
  public void testMembershipNonMultiKeyCloneToString() {
    String value = "someMembershipId";
    ProvisioningUpdatableAttributeAndValue single = membershipMatchingId(value);
    assertSame(value, single.getCompareValue());
    assertEquals(single, membershipMatchingId("someMembershipId"));

    ProvisioningUpdatableAttributeAndValue multiKey = membershipMatchingId(new MultiKey("group1", "entity1"));
    ProvisioningUpdatableAttributeAndValue clone = (ProvisioningUpdatableAttributeAndValue)multiKey.clone();
    assertEquals(multiKey, clone);
    assertEquals(multiKey.hashCode(), clone.hashCode());
    assertTrue(multiKey.toString(), multiKey.toString().contains("compareVal: MultiKey[group1, entity1]"));

    assertFalse(multiKey.equals(membershipMatchingId(new MultiKey("group1", "entity1").toString())));
  }

}
