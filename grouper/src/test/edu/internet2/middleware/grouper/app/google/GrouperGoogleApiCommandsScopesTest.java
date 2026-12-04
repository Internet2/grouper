package edu.internet2.middleware.grouper.app.google;

import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import junit.textui.TestRunner;

/**
 * Tests for the configurable Google OAuth scopes on the Google external system
 * (grouper.googleConnector.&lt;configId&gt;.directoryScopes and .groupSettingsScopes).  Drives the
 * config through the grouper.properties override map, which tearDown clears.
 */
public class GrouperGoogleApiCommandsScopesTest extends GrouperTest {

  /** test google external system config id */
  private static final String CONFIG_ID = "googleScopesTest";

  /** directory scopes config key */
  private static final String DIRECTORY_SCOPES_KEY = "grouper.googleConnector." + CONFIG_ID + ".directoryScopes";

  /** group settings scopes config key */
  private static final String GROUP_SETTINGS_SCOPES_KEY = "grouper.googleConnector." + CONFIG_ID + ".groupSettingsScopes";

  /** the read-only setup from the request: groups and memberships read/write, users read-only */
  private static final String READ_ONLY_USER_SCOPES = "https://www.googleapis.com/auth/admin.directory.group "
      + "https://www.googleapis.com/auth/admin.directory.group.member https://www.googleapis.com/auth/admin.directory.user.readonly";

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GrouperGoogleApiCommandsScopesTest("testDirectoryScopesConfigured"));
  }

  /**
   * @param name
   */
  public GrouperGoogleApiCommandsScopesTest(String name) {
    super(name);
  }

  @Override
  protected void tearDown() {
    GrouperConfig.retrieveConfig().propertiesOverrideMap().remove(DIRECTORY_SCOPES_KEY);
    GrouperConfig.retrieveConfig().propertiesOverrideMap().remove(GROUP_SETTINGS_SCOPES_KEY);
    super.tearDown();
  }

  /**
   * no setting requests exactly the scopes that were hard-coded before, so existing setups are unaffected
   */
  public void testDefaultScopesUnchanged() {
    assertEquals("https://www.googleapis.com/auth/admin.directory.user https://www.googleapis.com/auth/admin.directory.group "
        + "https://www.googleapis.com/auth/admin.directory.group.member", GrouperGoogleApiCommands.directoryScopes(CONFIG_ID));
    assertEquals("https://www.googleapis.com/auth/apps.groups.settings", GrouperGoogleApiCommands.groupSettingsScopes(CONFIG_ID));

    // blank is the same as not set
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put(DIRECTORY_SCOPES_KEY, "  ");
    assertEquals(GrouperGoogleApiCommands.DIRECTORY_SCOPES_DEFAULT, GrouperGoogleApiCommands.directoryScopes(CONFIG_ID));
  }

  /**
   * configured scopes are used, with whitespace and commas normalized to single spaces
   */
  public void testDirectoryScopesConfigured() {
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put(DIRECTORY_SCOPES_KEY,
        "  https://www.googleapis.com/auth/admin.directory.group\n https://www.googleapis.com/auth/admin.directory.group.member,"
        + "https://www.googleapis.com/auth/admin.directory.user.readonly  ");
    assertEquals(READ_ONLY_USER_SCOPES, GrouperGoogleApiCommands.directoryScopes(CONFIG_ID));
    assertFalse(GrouperGoogleApiCommands.scopesIncludeDirectoryUserWrite(GrouperGoogleApiCommands.directoryScopes(CONFIG_ID)));

    GrouperConfig.retrieveConfig().propertiesOverrideMap().put(GROUP_SETTINGS_SCOPES_KEY, "https://www.googleapis.com/auth/apps.groups.settings.custom");
    assertEquals("https://www.googleapis.com/auth/apps.groups.settings.custom", GrouperGoogleApiCommands.groupSettingsScopes(CONFIG_ID));
  }

  /**
   * only the exact read/write user scope counts as user write access, not the readonly scope
   */
  public void testScopesIncludeDirectoryUserWrite() {
    assertTrue(GrouperGoogleApiCommands.scopesIncludeDirectoryUserWrite(GrouperGoogleApiCommands.DIRECTORY_SCOPES_DEFAULT));
    assertFalse(GrouperGoogleApiCommands.scopesIncludeDirectoryUserWrite(READ_ONLY_USER_SCOPES));
    assertFalse(GrouperGoogleApiCommands.scopesIncludeDirectoryUserWrite(null));
    assertFalse(GrouperGoogleApiCommands.scopesIncludeDirectoryUserWrite(""));
  }

  /**
   * the token cache key changes when the scopes change, so a config change without a restart gets a new token
   */
  public void testTokenCacheKeyIncludesScopes() {
    String defaultKey = GrouperGoogleApiCommands.tokenCacheKey(CONFIG_ID, GrouperGoogleApiCommands.directoryScopes(CONFIG_ID));

    GrouperConfig.retrieveConfig().propertiesOverrideMap().put(DIRECTORY_SCOPES_KEY, READ_ONLY_USER_SCOPES);
    String readOnlyKey = GrouperGoogleApiCommands.tokenCacheKey(CONFIG_ID, GrouperGoogleApiCommands.directoryScopes(CONFIG_ID));

    assertFalse(defaultKey.equals(readOnlyKey));
    assertEquals(readOnlyKey, GrouperGoogleApiCommands.tokenCacheKey(CONFIG_ID, READ_ONLY_USER_SCOPES));
  }

}
