/**
 * Copyright 2026 Internet2
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package edu.internet2.middleware.grouper.app.config.check;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import org.apache.commons.io.FileUtils;

import edu.internet2.middleware.grouper.app.config.check.container.ContainerFilesWritableConfigurationCheck;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import junit.textui.TestRunner;

/**
 * GRP-7734 tests for {@link ContainerFilesWritableConfigurationCheck}.  Makes a small copy of the container
 * directories in the temp directory and changes the permissions.  Cannot run as root, since root can write everywhere.
 */
public class ContainerFilesWritableConfigurationCheckTest extends GrouperTest {

  /** acts as the root of the container file system */
  private File rootDir;

  /** not writable after lock() */
  private File classesDir;

  /** not writable after lock() */
  private File propertiesFile;

  /**
   * @param name
   */
  public ContainerFilesWritableConfigurationCheckTest(String name) {
    super(name);
  }

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(ContainerFilesWritableConfigurationCheckTest.class);
  }

  @Override
  protected void setUp() {
    super.setUp();
    this.rootDir = new File(GrouperUtil.tmpDir(true) + "containerFilesTest_" + GrouperUtil.uniqueId());
    this.classesDir = new File(this.rootDir, "opt/grouper/grouperWebapp/WEB-INF/classes");
    GrouperUtil.mkdirs(this.classesDir);
    GrouperUtil.mkdirs(new File(this.rootDir, "opt/grouper/logs"));
    GrouperUtil.mkdirs(new File(this.rootDir, "opt/tomcat/conf"));
    GrouperUtil.mkdirs(new File(this.rootDir, "opt/tomcat/work"));
    this.propertiesFile = new File(this.classesDir, "grouper.properties");
    GrouperUtil.saveStringIntoFile(this.propertiesFile, "a = b");
  }

  @Override
  protected void tearDown() {
    // directories have to be writable to delete what is in them
    setWritable(this.rootDir, true);
    FileUtils.deleteQuietly(this.rootDir);
    super.tearDown();
  }

  /**
   * change the permissions of a directory and everything in it
   * @param file
   * @param writable
   */
  private static void setWritable(File file, boolean writable) {
    file.setWritable(writable);
    File[] children = file.listFiles();
    if (children != null) {
      for (File child : children) {
        setWritable(child, writable);
      }
    }
  }

  /**
   * make the files like the container does: only logs and work are writable
   */
  private void lock() {
    setWritable(this.rootDir, false);
    new File(this.rootDir, "opt/grouper/logs").setWritable(true);
    new File(this.rootDir, "opt/tomcat/work").setWritable(true);
  }

  /**
   * @return the findings
   */
  private List<ConfigurationCheckResult> check() {
    return new ContainerFilesWritableConfigurationCheck(this.rootDir).checkConfiguration();
  }

  /**
   * @param results
   * @return the message of the only finding, which should be a warning
   */
  private static String assertOneWarning(List<ConfigurationCheckResult> results) {
    assertEquals(results.toString(), 1, results.size());
    assertEquals(ConfigurationCheckSeverity.WARNING, results.get(0).getSeverity());
    return results.get(0).getMessage();
  }

  /**
   * no finding if this is not the container, even if everything is writable
   */
  public void testNotContainer() {
    FileUtils.deleteQuietly(new File(this.rootDir, "opt/grouper"));
    assertEquals(0, check().size());
  }

  /**
   * no finding if files are locked, though logs and work are writable
   */
  public void testLocked() {
    lock();
    List<ConfigurationCheckResult> results = check();
    assertEquals(results.toString(), 0, results.size());
  }

  /**
   * one finding with the directories if nothing is locked
   */
  public void testNotLocked() {
    String message = assertOneWarning(check());
    assertTrue(message, message.contains(this.classesDir.getAbsolutePath()));
    assertTrue(message, message.contains(new File(this.rootDir, "opt/tomcat/conf").getAbsolutePath()));

    // do not list files if the directory is listed, and do not list directories which should be writable
    assertFalse(message, message.contains(this.propertiesFile.getAbsolutePath()));
    assertFalse(message, message.contains("opt/tomcat/work"));
    assertFalse(message, message.contains("opt/grouper/logs"));
  }

  /**
   * a file can be writable in a directory which is not
   */
  public void testOneWritableFile() {
    lock();
    this.propertiesFile.setWritable(true);
    String message = assertOneWarning(check());
    assertTrue(message, message.contains(this.propertiesFile.getAbsolutePath()));
    assertFalse(message, message.contains("opt/tomcat"));
  }

  /**
   * the message does not list every path if there are a lot
   */
  public void testManyWritableFiles() {
    List<File> files = new ArrayList<File>();
    for (int i = 0; i < 15; i++) {
      File file = new File(this.classesDir, "file" + i + ".properties");
      GrouperUtil.saveStringIntoFile(file, "a = b");
      files.add(file);
    }
    lock();
    for (File file : files) {
      file.setWritable(true);
    }
    String message = assertOneWarning(check());
    assertTrue(message, message.contains("and 5 more"));
  }

  /**
   * the recommendation is different if Grouper runs as root
   */
  public void testRunningAsRoot() {
    List<ConfigurationCheckResult> results = new ContainerFilesWritableConfigurationCheck(this.rootDir) {
      @Override
      protected boolean isRunningAsRoot() {
        return true;
      }
    }.checkConfiguration();
    assertOneWarning(results);
    assertTrue(results.get(0).getRecommendation(), results.get(0).getRecommendation().contains("GROUPER_RUN_PROCESSES_AS_USERS"));

    assertTrue(check().get(0).getRecommendation(), check().get(0).getRecommendation().contains("GROUPER_CHOWN_DIRS"));
  }
}
