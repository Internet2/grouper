package edu.internet2.middleware.grouper.app.config.check;

import java.util.List;

import edu.internet2.middleware.grouper.app.config.check.ws.WsSelfServiceJwtAlgorithmsConfigurationCheck;
import edu.internet2.middleware.grouper.authentication.GrouperSelfServiceJwtKeys;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import junit.textui.TestRunner;

/**
 * GRP-7653: configuration review of the self-service JWT allowed algorithms and default key type
 */
public class WsSelfServiceJwtAlgorithmsConfigurationCheckTest extends GrouperTest {

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new WsSelfServiceJwtAlgorithmsConfigurationCheckTest("testDefaultsNoFinding"));
  }

  /**
   *
   */
  public WsSelfServiceJwtAlgorithmsConfigurationCheckTest() {
    super();
  }

  /**
   * @param name
   */
  public WsSelfServiceJwtAlgorithmsConfigurationCheckTest(String name) {
    super(name);
  }

  @Override
  protected void tearDown() {
    GrouperConfig.retrieveConfig().propertiesOverrideMap().remove(GrouperSelfServiceJwtKeys.ALLOWED_ALGORITHMS_CONFIG_KEY);
    GrouperConfig.retrieveConfig().propertiesOverrideMap().remove(GrouperSelfServiceJwtKeys.DEFAULT_KEY_TYPE_CONFIG_KEY);
    super.tearDown();
  }

  /**
   * @param key config key
   * @param value value
   */
  private static void override(String key, String value) {
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put(key, value);
  }

  /**
   * @param results findings
   * @param severity severity of the one finding
   * @param propertyName key of the one finding
   */
  private static void assertOneResult(List<ConfigurationCheckResult> results, ConfigurationCheckSeverity severity, String propertyName) {
    assertEquals("expected exactly one finding but got " + results, 1, results.size());
    assertEquals(severity, results.get(0).getSeverity());
    assertEquals(propertyName, results.get(0).getPropertyName());
  }

  /**
   * blank settings (the defaults) have no findings
   */
  public void testDefaultsNoFinding() {
    override(GrouperSelfServiceJwtKeys.ALLOWED_ALGORITHMS_CONFIG_KEY, "");
    override(GrouperSelfServiceJwtKeys.DEFAULT_KEY_TYPE_CONFIG_KEY, "");
    List<ConfigurationCheckResult> results = new WsSelfServiceJwtAlgorithmsConfigurationCheck().checkConfiguration();
    assertEquals("expected no findings but got " + results, 0, results.size());
  }

  /**
   * an unsupported algorithm is an error
   */
  public void testUnsupportedAlgorithmError() {
    override(GrouperSelfServiceJwtKeys.ALLOWED_ALGORITHMS_CONFIG_KEY, "RS256, HS256");
    assertOneResult(new WsSelfServiceJwtAlgorithmsConfigurationCheck().checkConfiguration(),
        ConfigurationCheckSeverity.ERROR, GrouperSelfServiceJwtKeys.ALLOWED_ALGORITHMS_CONFIG_KEY);
  }

  /**
   * a list with nothing usable is an error (two: unsupported entries, and nothing left)
   */
  public void testNothingUsableError() {
    override(GrouperSelfServiceJwtKeys.ALLOWED_ALGORITHMS_CONFIG_KEY, "none");
    List<ConfigurationCheckResult> results = new WsSelfServiceJwtAlgorithmsConfigurationCheck().checkConfiguration();
    assertEquals("expected two findings but got " + results, 2, results.size());
    for (ConfigurationCheckResult result : results) {
      assertEquals(ConfigurationCheckSeverity.ERROR, result.getSeverity());
    }
  }

  /**
   * leaving out RS256 is a warning
   */
  public void testNoRs256Warning() {
    override(GrouperSelfServiceJwtKeys.ALLOWED_ALGORITHMS_CONFIG_KEY, "PS256, ES256");
    assertOneResult(new WsSelfServiceJwtAlgorithmsConfigurationCheck().checkConfiguration(),
        ConfigurationCheckSeverity.WARNING, GrouperSelfServiceJwtKeys.ALLOWED_ALGORITHMS_CONFIG_KEY);
  }

  /**
   * an invalid default key type is an error
   */
  public void testInvalidDefaultKeyTypeError() {
    override(GrouperSelfServiceJwtKeys.DEFAULT_KEY_TYPE_CONFIG_KEY, "RS_1024");
    assertOneResult(new WsSelfServiceJwtAlgorithmsConfigurationCheck().checkConfiguration(),
        ConfigurationCheckSeverity.ERROR, GrouperSelfServiceJwtKeys.DEFAULT_KEY_TYPE_CONFIG_KEY);
  }

  /**
   * a default key type that no allowed algorithm fits is an error
   */
  public void testDefaultKeyTypeWithoutAlgorithmError() {
    override(GrouperSelfServiceJwtKeys.ALLOWED_ALGORITHMS_CONFIG_KEY, "RS256, ES256");
    override(GrouperSelfServiceJwtKeys.DEFAULT_KEY_TYPE_CONFIG_KEY, "EC_P384");
    assertOneResult(new WsSelfServiceJwtAlgorithmsConfigurationCheck().checkConfiguration(),
        ConfigurationCheckSeverity.ERROR, GrouperSelfServiceJwtKeys.DEFAULT_KEY_TYPE_CONFIG_KEY);
  }

}
