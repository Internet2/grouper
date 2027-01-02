package edu.internet2.middleware.grouper.app.config.check.container;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;

import edu.internet2.middleware.grouper.app.config.check.ConfigurationCheckResult;
import edu.internet2.middleware.grouper.app.config.check.ConfigurationCheckSeverity;
import edu.internet2.middleware.grouper.app.config.check.GrouperConfigurationCheck;
import edu.internet2.middleware.grouper.util.GrouperUtil;

/**
 * GRP-7734: in the Grouper container, the Grouper process should not be able to change its own webapp,
 * configuration, Tomcat files, or the container scripts.  This check looks at the permissions of those
 * files and has one WARNING if any are writable.  It never writes anything.  It does nothing outside
 * of the container (e.g. a developer Tomcat).
 *
 * The configuration review only runs in the UI, so {@link #logAtStartup()} logs the same finding when
 * any Grouper server starts, which covers web services and the daemon.
 */
public class ContainerFilesWritableConfigurationCheck extends GrouperConfigurationCheck {

  /** logger */
  private static final Log LOG = GrouperUtil.getLog(ContainerFilesWritableConfigurationCheck.class);

  /**
   * if this directory exists then this is the Grouper container
   */
  static final String CONTAINER_WEB_INF = "opt/grouper/grouperWebapp/WEB-INF";

  /**
   * directories to look at, relative to the root directory.  If the directory itself is not writable
   * then look at the files directly in it, since those have their own permissions.  Does not include
   * directories which are supposed to be writable (logs, temp, Tomcat work)
   */
  private static final String[] DIRECTORIES = new String[] {
      "opt/grouper",
      "opt/grouper/grouperWebapp",
      CONTAINER_WEB_INF,
      CONTAINER_WEB_INF + "/classes",
      CONTAINER_WEB_INF + "/lib",
      CONTAINER_WEB_INF + "/bin",
      "opt/tomcat",
      "opt/tomcat/bin",
      "opt/tomcat/conf",
      "opt/tomcat/conf/Catalina/localhost",
      "opt/tomcat/lib",
      "opt/tomcat/webapps",
      "usr/local/bin"
  };

  /**
   * do not list more paths than this in the message
   */
  static final int MAX_PATHS_IN_MESSAGE = 10;

  /**
   * root of the file system, a unit test can use another directory
   */
  private File rootDir;

  /**
   * check the files of this container
   */
  public ContainerFilesWritableConfigurationCheck() {
    this(new File("/"));
  }

  /**
   * @param theRootDir is the directory to use as the root of the file system, for unit tests
   */
  public ContainerFilesWritableConfigurationCheck(File theRootDir) {
    this.rootDir = theRootDir;
  }

  @Override
  public String getName() {
    return "containerFilesWritable";
  }

  /**
   * if Grouper runs as root, then file permissions do not matter.  Protected so a unit test can override it
   * @return true if running as root
   */
  protected boolean isRunningAsRoot() {
    return StringUtils.equals("root", System.getProperty("user.name"));
  }

  /**
   * find the files and directories which this process can write to and should not be able to
   * @return the absolute paths, empty if none or if this is not the Grouper container
   */
  List<String> retrieveWritablePaths() {

    List<String> writablePaths = new ArrayList<String>();

    if (!new File(this.rootDir, CONTAINER_WEB_INF).isDirectory()) {
      return writablePaths;
    }

    for (String directoryName : DIRECTORIES) {
      File directory = new File(this.rootDir, directoryName);
      if (!directory.isDirectory()) {
        continue;
      }

      // files can be added or replaced here, so there is no need to list the files too
      if (Files.isWritable(directory.toPath())) {
        writablePaths.add(directory.getAbsolutePath());
        continue;
      }

      // null if the directory cannot be read
      File[] children = directory.listFiles();
      if (children == null) {
        continue;
      }
      Arrays.sort(children);
      for (File child : children) {
        // subdirectories which matter are in the list above, others could be writable on purpose (e.g. logs)
        if (child.isFile() && Files.isWritable(child.toPath())) {
          writablePaths.add(child.getAbsolutePath());
        }
      }
    }
    return writablePaths;
  }

  @Override
  public List<ConfigurationCheckResult> checkConfiguration() {

    List<ConfigurationCheckResult> results = new ArrayList<ConfigurationCheckResult>();

    List<String> writablePaths = this.retrieveWritablePaths();
    if (writablePaths.size() == 0) {
      return results;
    }

    int pathsToShow = Math.min(writablePaths.size(), MAX_PATHS_IN_MESSAGE);
    String paths = StringUtils.join(writablePaths.subList(0, pathsToShow), ", ");
    if (writablePaths.size() > pathsToShow) {
      paths += ", and " + (writablePaths.size() - pathsToShow) + " more";
    }

    String recommendation = null;
    if (this.isRunningAsRoot()) {
      recommendation = "Grouper is running as root.  Do not set GROUPER_RUN_PROCESSES_AS_USERS to false, so that the "
          + "container runs Grouper as the tomcat user and the files are owned by root.";
    } else {
      recommendation = "Start the container as root (Grouper still runs as the tomcat user) and do not set "
          + "GROUPER_CHOWN_DIRS to false, so the container can make these files not writable before Grouper starts.  "
          + "If your platform does not allow the container to start as root (e.g. OpenShift), the container cannot do this.";
    }

    results.add(new ConfigurationCheckResult(ConfigurationCheckSeverity.WARNING, this.getName(), null, null, null,
        "Grouper can change its own program or configuration files in the container.  It can write to: " + paths + ".",
        recommendation));

    return results;
  }

  /**
   * log a warning if Grouper can write to its own files.  This is called once when Grouper starts.
   * A problem with the check does not stop Grouper from starting
   */
  public static void logAtStartup() {
    try {
      for (ConfigurationCheckResult result : new ContainerFilesWritableConfigurationCheck().checkConfiguration()) {
        LOG.warn(result.getMessage() + "  " + result.getRecommendation());
      }
    } catch (Exception e) {
      LOG.error("Problem checking if container files are writable", e);
    }
  }

}
