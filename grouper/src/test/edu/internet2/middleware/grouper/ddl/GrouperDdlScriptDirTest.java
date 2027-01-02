package edu.internet2.middleware.grouper.ddl;

import java.io.File;

import org.apache.commons.io.FileUtils;

import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import junit.textui.TestRunner;

/**
 * Test where DDL and SQL scripts are written.  The webapp might not be writable, so these need to
 * go to the temp directory unless a site configures another place.  Does not run any DDL.
 */
public class GrouperDdlScriptDirTest extends GrouperTest {

  /** property being tested */
  private static final String SCRIPT_DIR_KEY = "ddlutils.directory.for.scripts";

  /** temp directory just for this test, so nothing outside of it is changed */
  private File testTempDir = null;

  /**
   * @param name
   */
  public GrouperDdlScriptDirTest(String name) {
    super(name);
  }

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(GrouperDdlScriptDirTest.class);
  }

  /**
   * use a new Grouper temp directory for each test
   */
  @Override
  protected void setUp() {
    super.setUp();
    this.testTempDir = new File(GrouperUtil.tmpDir(true) + "grouperDdlScriptDirTest_" + GrouperUtil.uniqueId());
    GrouperUtil.mkdirs(this.testTempDir);
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("grouper.tmp.dir", this.testTempDir.getAbsolutePath());
  }

  /**
   * remove the temp directory and the overrides
   */
  @Override
  protected void tearDown() {
    GrouperConfig.retrieveConfig().propertiesOverrideMap().remove("grouper.tmp.dir");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().remove(SCRIPT_DIR_KEY);
    FileUtils.deleteQuietly(this.testTempDir);
    super.tearDown();
  }

  /**
   * blank means ddlScripts in the temp directory, and a script can be written there
   */
  public void testBlankUsesTempDir() {
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put(SCRIPT_DIR_KEY, "");

    String scriptDirName = GrouperDdlUtils.scriptDirName();

    File expectedDir = new File(this.testTempDir, "ddlScripts");
    assertEquals(expectedDir.getAbsolutePath(), new File(scriptDirName).getAbsolutePath());
    assertTrue(expectedDir.isDirectory());

    File scriptFile = GrouperUtil.newFileUniqueName(scriptDirName, "grouperDdl", ".sql", true);
    assertEquals(expectedDir.getAbsolutePath(), scriptFile.getParentFile().getAbsolutePath());
    assertTrue(scriptFile.exists());
  }

  /**
   * if ddlScripts in the temp directory cannot be used then use the temp directory itself
   */
  public void testTempSubdirNotUsable() {
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put(SCRIPT_DIR_KEY, "");

    // a file is in the way, so the directory cannot be created, even if the test runs as root
    GrouperUtil.saveStringIntoFile(new File(this.testTempDir, "ddlScripts"), "not a directory");

    assertEquals(this.testTempDir.getAbsolutePath(), new File(GrouperDdlUtils.scriptDirName()).getAbsolutePath());
  }

  /**
   * an absolute path is always used as is, even if there is a problem with it
   */
  public void testAbsolutePath() {
    String absolutePath = new File(this.testTempDir, "siteScripts").getAbsolutePath();
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put(SCRIPT_DIR_KEY, absolutePath);
    assertEquals(absolutePath, GrouperDdlUtils.scriptDirName());

    File notDirectory = new File(this.testTempDir, "notDirectory");
    GrouperUtil.saveStringIntoFile(notDirectory, "not a directory");
    absolutePath = new File(notDirectory, "siteScripts").getAbsolutePath();
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put(SCRIPT_DIR_KEY, absolutePath);
    assertEquals(absolutePath, GrouperDdlUtils.scriptDirName());

    try {
      GrouperUtil.newFileUniqueName(absolutePath, "grouperDdl", ".sql", true);
      fail("Should not be able to create the directory");
    } catch (RuntimeException re) {
      // the message should have the directory and should not tell people to make the webapp writable
      assertTrue(re.getMessage(), re.getMessage().contains(absolutePath));
      assertFalse(re.getMessage(), re.getMessage().contains("chown"));
    }
  }

  /**
   * a relative path is used if it works, otherwise the temp directory is used
   */
  public void testRelativePath() {
    String relativeName = "grouperDdlScriptDirTest_" + GrouperUtil.uniqueId();
    File relativeFile = new File(GrouperUtil.fixRelativePath(relativeName));

    try {
      GrouperConfig.retrieveConfig().propertiesOverrideMap().put(SCRIPT_DIR_KEY, relativeName);
      assertEquals(relativeName, GrouperDdlUtils.scriptDirName());
      assertTrue(relativeFile.isDirectory());

      // put a file in the way so the relative directory cannot be created
      FileUtils.deleteQuietly(relativeFile);
      GrouperUtil.saveStringIntoFile(relativeFile, "not a directory");
      assertEquals(new File(this.testTempDir, "ddlScripts").getAbsolutePath(),
          new File(GrouperDdlUtils.scriptDirName()).getAbsolutePath());
    } finally {
      FileUtils.deleteQuietly(relativeFile);
    }
  }
}
