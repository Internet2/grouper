package edu.internet2.middleware.grouper.subj;

import java.util.Map;
import java.util.Set;

import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.util.ExpirableCache;
import edu.internet2.middleware.subject.config.SubjectConfig;
import edu.internet2.middleware.subject.provider.BaseSourceAdapter;
import edu.internet2.middleware.subject.provider.SourceManager;
import edu.internet2.middleware.subject.provider.SubjectImpl;
import junit.textui.TestRunner;

/**
 * Tests for {@link UnresolvableSubject}.
 * <p>
 * GRP-7644: an UnresolvableSubject (e.g. a member that was removed from LDAP) is built
 * with the plain SubjectImpl constructor, so it has no translation map.  If its source
 * has new-style translated (virtual) attributes, reading any attribute (which WS get
 * members does with retrieveSubjectDetail=T) threw an NPE on the null translation map.
 * </p>
 */
public class UnresolvableSubjectTest extends GrouperTest {

  /** source id (and config id) of the jdbc test subject source */
  private static final String SOURCE_CONFIG_ID = "jdbc";

  /** name of the translated attribute configured for this test */
  private static final String VIRTUAL_ATTRIBUTE_NAME = "grp7644virtual";

  /**
   * @param name
   */
  public UnresolvableSubjectTest(String name) {
    super(name);
  }

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new UnresolvableSubjectTest("testVirtualAttributesOnUnresolvableSubject"));
  }

  /**
   * @see GrouperTest#setUp()
   */
  @Override
  protected void setUp() {
    super.setUp();

    // configure one translated (virtual) attribute on the jdbc source
    Map<String, String> overrides = SubjectConfig.retrieveConfig().propertiesOverrideMap();
    String prefix = "subjectApi.source." + SOURCE_CONFIG_ID + ".";
    overrides.put(prefix + "numberOfAttributes", "1");
    overrides.put(prefix + "attribute.0.name", VIRTUAL_ATTRIBUTE_NAME);
    overrides.put(prefix + "attribute.0.translationType", "translation");
    overrides.put(prefix + "attribute.0.translation", "${'virtualValue'}");

    // virtual attribute definitions are cached per source, so drop the cached (empty) set
    clearVirtualAttributeCache();

    // UnresolvableSubject.getSource() is a LazySource whose getConfigId() is null, so it can
    // only see the translated attributes when the cache (keyed by source id) was already
    // filled by the real source.  In prod that happens whenever a resolvable subject of the
    // same source was processed in the last couple minutes, which is why the NPE was
    // intermittent.  Prime the cache the same way here.
    Map<String, String> realVirtualAttributes = BaseSourceAdapter.virtualAttributesForSource(
        SourceManager.getInstance().getSource(SOURCE_CONFIG_ID));
    assertTrue("translated attribute config not picked up for source " + SOURCE_CONFIG_ID,
        realVirtualAttributes.containsKey(VIRTUAL_ATTRIBUTE_NAME));
  }

  /**
   * @see GrouperTest#tearDown()
   */
  @Override
  protected void tearDown() {
    SubjectConfig.retrieveConfig().propertiesOverrideMap().clear();
    clearVirtualAttributeCache();
    super.tearDown();
  }

  /**
   * the virtual attribute cache in BaseSourceAdapter is private static with no clear method,
   * so clear it reflectively so config changes in this test take effect immediately
   */
  @SuppressWarnings("rawtypes")
  private static void clearVirtualAttributeCache() {
    ExpirableCache cache = (ExpirableCache) GrouperUtil.fieldValue(BaseSourceAdapter.class, null,
        "virtualAttributeForSource", false, true, false);
    cache.clear();
  }

  /**
   * reading attributes from an unresolvable subject whose source has translated attributes
   * should not throw an NPE (GRP-7644)
   */
  public void testVirtualAttributesOnUnresolvableSubject() {

    // the lazy source sees the translated attribute through the primed cache (see setUp)
    UnresolvableSubject subject = new UnresolvableSubject("grp7644notInSource", null, SOURCE_CONFIG_ID);
    Map<String, String> virtualAttributes = BaseSourceAdapter.virtualAttributesForSource(subject.getSource());
    assertTrue(virtualAttributes.containsKey(VIRTUAL_ATTRIBUTE_NAME));

    // this is the call that threw: initAttributesIfNeeded -> initVirtualAttributes -> translationMap.remove
    Map<String, Set<String>> attributes = subject.getAttributes();
    assertNotNull(attributes);
    assertEquals("virtualValue", subject.getAttributeValue(VIRTUAL_ATTRIBUTE_NAME));

    // the name and description still say unresolvable
    assertEquals("Unresolvable: grp7644notInSource", subject.getName());
  }

  /**
   * clearing the attribute init state on a subject with no translation map should not NPE
   * (GRP-7644, SubjectImpl.attributesInittedClear)
   */
  public void testAttributesInittedClearOnUnresolvableSubject() {

    // fresh subject, translation map never set
    SubjectImpl subject = new UnresolvableSubject("grp7644notInSource2", null, SOURCE_CONFIG_ID);
    subject.attributesInittedClear();

    // and it can still init afterwards
    assertEquals("virtualValue", subject.getAttributeValue(VIRTUAL_ATTRIBUTE_NAME));
  }
}
