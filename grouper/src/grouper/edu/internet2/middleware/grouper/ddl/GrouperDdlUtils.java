/**
 * Copyright 2014 Internet2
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
/*
 * @author mchyzer $Id: GrouperDdlUtils.java,v 1.49 2009-12-05 06:39:07 mchyzer Exp $
 */
package edu.internet2.middleware.grouper.ddl;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.io.Reader;
import java.io.StringWriter;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.commons.logging.Log;
import org.hibernate.ObjectNotFoundException;
import org.hibernate.internal.SessionImpl;
import org.hibernate.type.StringType;
import org.quartz.impl.jdbcjobstore.PostgreSQLDelegate;
import org.quartz.impl.jdbcjobstore.StdJDBCDelegate;
import org.quartz.impl.jdbcjobstore.oracle.OracleDelegate;

import edu.internet2.middleware.grouper.FieldFinder;
import edu.internet2.middleware.grouper.GroupTypeFinder;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderConfig;
import edu.internet2.middleware.grouper.app.loader.db.GrouperLoaderDb;
import edu.internet2.middleware.grouper.app.loader.db.Hib3GrouperDdl;
import edu.internet2.middleware.grouper.cache.GrouperCacheUtils;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.cfg.GrouperHibernateConfig;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.Platform;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.PlatformFactory;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.Column;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.Database;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.ForeignKey;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.Index;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.IndexColumn;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.NonUniqueIndex;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.Reference;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.Table;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.UniqueConstraint;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.UniqueIndex;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.platform.SqlBuilder;
import edu.internet2.middleware.grouper.hibernate.AuditControl;
import edu.internet2.middleware.grouper.hibernate.GrouperRollbackType;
import edu.internet2.middleware.grouper.hibernate.GrouperTransactionType;
import edu.internet2.middleware.grouper.hibernate.HibUtils;
import edu.internet2.middleware.grouper.hibernate.HibernateHandler;
import edu.internet2.middleware.grouper.hibernate.HibernateHandlerBean;
import edu.internet2.middleware.grouper.hibernate.HibernateSession;
import edu.internet2.middleware.grouper.hooks.LifecycleHooks;
import edu.internet2.middleware.grouper.hooks.beans.HooksLifecycleDdlInitBean;
import edu.internet2.middleware.grouper.hooks.logic.GrouperHookType;
import edu.internet2.middleware.grouper.hooks.logic.GrouperHooksUtils;
import edu.internet2.middleware.grouper.internal.dao.GrouperDAOException;
import edu.internet2.middleware.grouper.misc.GrouperStartup;
import edu.internet2.middleware.grouper.misc.GrouperVersion;
import edu.internet2.middleware.grouper.registry.RegistryInitializeSchema;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.grouperClient.util.GrouperClientUtils;
import edu.internet2.middleware.morphString.Morph;

/**
 *
 */
public class GrouperDdlUtils {

  /**
   * 
   */
  private static ThreadLocal<DdlVersionBean> ddlVersionBeanThreadLocal = new InheritableThreadLocal<DdlVersionBean>();

  /**
   * 
   * @return the bean
   */
  public static DdlVersionBean ddlVersionBeanThreadLocal() {
    return ddlVersionBeanThreadLocal.get();
  }
  
  /**
   * @param ddlVersionBean
   */
  public static void ddlVersionBeanThreadLocalAssign(DdlVersionBean ddlVersionBean) {
    ddlVersionBeanThreadLocal.set(ddlVersionBean);
  }
  
  /**
   */
  public static void ddlVersionBeanThreadLocalClear() {
    ddlVersionBeanThreadLocal.remove();
  }
  
  /**
   * get the first page of a query from the grouper database
   * @param sql
   * @param pageSize
   * @return the new query, the page size will have a bind variable at end
   */
  public static String sqlPageFirstGrouper(String sql) {
    if (StringUtils.isBlank(sql)) {
      return sql;
    }
    if (isMysql()) {
      return sql + " limit ?";
    }
    if (isPostgres()) {
      return sql + " limit ?";
    }
    if (isOracle()) {
      //  select *
      //  from (
      //    select gscg.internal_id, gg.id, gscg.membership_size
      //    from grouper_sql_cache_group gscg,
      //         grouper_groups gg
      //    where gg.internal_id = gscg.group_internal_id 
      //    order by gscg.membership_size desc
      //  )
      //  where rownum <= 50;
      return "select * from ( " + sql + " ) where rownum <= ?";
    }
    throw new RuntimeException("Cannot find database type");
  }
  
  /**
   * returns mysql, postgres, oracle, or exception
   * @return database type
   */
  public static String databaseType() {
    if (GrouperDdlUtils.isMysql()) {
      return "mysql";
    }
    if (GrouperDdlUtils.isPostgres()) {
      return "postgres";
    }
    if (GrouperDdlUtils.isOracle()) {
      return "oracle";
    }
    throw new RuntimeException("Database type not expected");
  
  }
  
  /**
   * see if the config file seems to be postgres
   * @return see if postgres
   */
  public static boolean isPostgres() {
    return isPostgres(GrouperHibernateConfig.retrieveConfig().propertyValueString("hibernate.connection.url"));
  }
  
  /**
   * see if the config file seems to be postgres
   * @param connectionUrl
   * @return see if postgres
   */
  public static boolean isPostgres(String connectionUrl) {
    return GrouperClientUtils.isPostgres(connectionUrl);
  }
  
  /**
   * see if the config file seems to be oracle
   * @return see if oracle
   */
  public static boolean isOracle() {
    return isOracle(GrouperHibernateConfig.retrieveConfig().propertyValueString("hibernate.connection.url"));
  }
  
  /**
   * see if the config file seems to be oracle
   * @param connectionUrl
   * @return see if oracle
   */
  public static boolean isOracle(String connectionUrl) {
    return GrouperClientUtils.isOracle(connectionUrl);
  }
  
  /**
   * see if the config file seems to be mysql
   * @return see if mysql
   */
  public static boolean isMysql() {
    return isMysql(GrouperHibernateConfig.retrieveConfig().propertyValueString("hibernate.connection.url"));
  }
  
  /**
   * see if the config file seems to be mysql
   * @param connectionUrl
   * @return see if mysql
   */
  public static boolean isMysql(String connectionUrl) {
    return GrouperClientUtils.isMysql(connectionUrl);
  }
  
  /**
   * see if the config file seems to be sql server
   * @return see if sql server
   */
  public static boolean isSQLServer() {
    return isSQLServer(GrouperHibernateConfig.retrieveConfig().propertyValueString("hibernate.connection.url"));
  }
  
  /**
   * see if the config file seems to be sql server
   * @param connectionUrl
   * @return see if sql server
   */
  public static boolean isSQLServer(String connectionUrl) {
    return GrouperClientUtils.isSQLServer(connectionUrl);
  }
  
  /**
   * bean 
   */
  public static class DbMetadataBean {
    /** default table pattern, prefix in db metadata to retrieve objects */
    private String defaultTablePattern;
  
    /** schema to use for db metadata */
    private String schema;
  
    /**
     * default table pattern, prefix in db metadata to retrieve objects
     * @return string
     */
    public String getDefaultTablePattern() {
      return this.defaultTablePattern;
    }
  
    
    /**
     * default table pattern, prefix in db metadata to retrieve objects
     * @param defaultTablePattern1
     */
    public void setDefaultTablePattern(String defaultTablePattern1) {
      this.defaultTablePattern = defaultTablePattern1;
    }
  
    /**
     * schema to use for db metadata
     * @return the schema to use for db metadata
     */
    public String getSchema() {
      return this.schema;
    }
  
    /**
     * schema to use for db metadata
     * @param schema1
     */
    public void setSchema(String schema1) {
      this.schema = schema1;
    }
  }
  /**
   * 
   */
  static final String PLATFORM_NAME = "grouper";

  /** logger */
  private static final Log LOG = GrouperUtil.getLog(GrouperDdlUtils.class);

  /** if inside bootstrap, ok to use hibernate */
  static boolean insideBootstrap = false;
  
  /** if we are dropping tables then creating */
  public static boolean isDropBeforeCreate = false;

  /**
   * if we are inside the bootstrap, or if everything is ok, we are good to go
   * @return true if ok
   */
  public static boolean okToUseHibernate() {
    return justTesting || insideBootstrap || GrouperDdlEngine.everythingRightVersion || RegistryInitializeSchema.inInitSchema;
  }
  
  /** cache the platform */
  private static Platform cachedPlatform = null;

  /**
   * thread-local flag for whether the shared DDL model cache is active.  Only enabled
   * for read-only sweeps (e.g. the upgrade-task DDL detection) where no DDL is applied
   * while the cache is active.
   */
  private static final ThreadLocal<Boolean> ddlModelCacheActive = new ThreadLocal<Boolean>();

  /**
   * thread-local cache of the GROUPER% model read from the database, shared across
   * read-only assert* helpers while {@link #ddlModelCacheActive} is set.
   */
  private static final ThreadLocal<Database> ddlModelCache = new ThreadLocal<Database>();

  /**
   * Start sharing one GROUPER% model read across the read-only assert* helpers on this
   * thread.  Safe only when no DDL will be applied while the cache is active (the upgrade
   * sweep runs single-threaded under the DDL lock).  Always pair with {@link #ddlModelCacheStop()}
   * in a finally block.
   */
  public static void ddlModelCacheStart() {
    ddlModelCacheActive.set(Boolean.TRUE);
    ddlModelCache.remove();
  }

  /**
   * Invalidate the cached model so the next read goes back to the database.  Call this
   * whenever the schema may have changed while the cache is active.
   */
  public static void ddlModelCacheClear() {
    ddlModelCache.remove();
  }

  /**
   * Stop sharing the GROUPER% model on this thread and drop any cached model.
   */
  public static void ddlModelCacheStop() {
    ddlModelCacheActive.remove();
    ddlModelCache.remove();
  }

  /**
   * Read the GROUPER% model from the database, going through the thread-local cache when it
   * is active.  Each call reads the full model (one JDBC metadata round-trip per grouper table),
   * so callers doing several read-only lookups should wrap the work in
   * {@link #ddlModelCacheStart()}/{@link #ddlModelCacheStop()} to avoid redundant reads.
   * @return the database model
   */
  private static Database retrieveGrouperDatabaseModel() {

    if (Boolean.TRUE.equals(ddlModelCacheActive.get())) {
      Database cachedDatabase = ddlModelCache.get();
      if (cachedDatabase == null) {
        cachedDatabase = readGrouperDatabaseModelFromDatabase();
        ddlModelCache.set(cachedDatabase);
      }
      return cachedDatabase;
    }

    return readGrouperDatabaseModelFromDatabase();
  }

  /**
   * Read the GROUPER% model from the database without using the cache.
   * @return the database model
   */
  private static Database readGrouperDatabaseModelFromDatabase() {

    Platform platform = GrouperDdlUtils.retrievePlatform(false);

    int javaVersion = GrouperDdlUtils.retrieveDdlJavaVersion("Grouper");

    DdlVersionable ddlVersionableJava = GrouperDdlUtils.retieveVersion("Grouper", javaVersion);

    DbMetadataBean dbMetadataBean = GrouperDdlUtils.findDbMetadataBean(ddlVersionableJava);

    //to be safe lets only deal with tables related to this object
    platform.getModelReader().setDefaultTablePattern(dbMetadataBean.getDefaultTablePattern());
    //platform.getModelReader().setDefaultTableTypes(new String[]{"TABLES"});
    platform.getModelReader().setDefaultSchemaPattern(dbMetadataBean.getSchema());

    //convenience to get the url, user, etc of the grouper db, helps get db connection
    GrouperLoaderDb grouperDb = GrouperLoaderConfig.retrieveDbProfile("grouper");

    Connection connection = null;
    try {
      connection = grouperDb.connection();

      return platform.readModelFromDatabase(connection, GrouperDdlUtils.PLATFORM_NAME, null,
        null, null);
    } finally {
      GrouperUtil.closeQuietly(connection);
    }
  }

  /**
   * retrieve the ddl utils platform
   * @return the platform object
   */
  public static Platform retrievePlatform() {
    return retrievePlatform(true);
  }
  /**
   * retrieve the ddl utils platform
   * @param useCache if we should get from cache if it is available
   * @return the platform object
   */
  public static Platform retrievePlatform(boolean useCache) {
    return retrievePlatform(useCache, "grouper");
  }

  /**
   * retrieve the ddl utils platform
   * @param useCache if we should get from cache if it is available
   * @return the platform object
   */
  public static Platform retrievePlatform(boolean useCache, String databaseName) {
    
    if (cachedPlatform == null || !useCache) {
      
      String ddlUtilsDbnameOverride = GrouperConfig.retrieveConfig().propertyValueString("ddlutils.dbname.override");
  
      //convenience to get the url, user, etc of the grouper db
      GrouperLoaderDb grouperDb = GrouperLoaderConfig.retrieveDbProfile(databaseName);
  
      if (StringUtils.isBlank(ddlUtilsDbnameOverride)) {
        
        cachedPlatform = PlatformFactory.createNewPlatformInstance(grouperDb.getDriver(),
            grouperDb.getUrl());
      } else {
        cachedPlatform = PlatformFactory.createNewPlatformInstance(ddlUtilsDbnameOverride);
      }
    }
    return cachedPlatform;
  }

  /**
   * kick off bootstrap
   * @param args
   */
  public static void main(String[] args) {
    

    String functionBegin = "CREATE FUNCTION IF NOT EXISTS";
    String regex = "(?i)^" + functionBegin.replaceAll("\\s+", "\\\\s*") + ".*";
    System.out.println(regex);
    
    String regex1 = "(?i)^\s*CREATE\s*FUNCTION\s*IF\s*NOT\s*EXISTS.*";
//    
    boolean matches = Pattern.matches(regex1, "CREATE   FUNCTION   IF   NOT   EXISTS    ");
    System.out.println(matches);
//    GrouperStartup.startup();
  }
  
  
  /**
   * true to compare ddl from db version to the current java version, 
   * false to start over and find all diffs (without deleting existing) 
   */
  public static boolean compareFromDbDllVersion = true;

  /**
   * only run this once
   */
  private static boolean bootstrapDone = false;
  
  /** set to true if versions will mismatch but we want to continue anyways... */
  static boolean justTesting = false;
  
  /**
   * startup the process, if the version table is not there, print out that ddl
   * @param callFromCommandLine
   * @param installDefaultGrouperData 
   * @param promptUser prompt user to see if they really want to do this
   */
  @SuppressWarnings("unchecked")
  public static void bootstrap(boolean callFromCommandLine, boolean installDefaultGrouperData, boolean promptUser, boolean fromStartup) {
    if (bootstrapDone) {
      if (callFromCommandLine) {
        throw new RuntimeException("DDL bootstrap is already done, something is wrong...");
      }
      return;
    }

    try {
      //do here so we arent re-entrant
      bootstrapDone = true;
  
      new GrouperDdlEngine().assignCallFromCommandLine(callFromCommandLine)
        .assignCompareFromDbVersion(!callFromCommandLine || compareFromDbDllVersion)
        .assignInstallDefaultGrouperData(installDefaultGrouperData).assignPromptUser(promptUser)
        .assignFromStartup(fromStartup).runDdl();

    } catch (RuntimeException re) {
      GrouperDdlEngine.everythingRightVersion = false;
      throw re;
    }
  }

  /** keep track if we have already inserted a record here, then subsequent ones are updates */
  static Set<String> alreadyInsertedForObjectName = new HashSet<String>();
  
  /**
   * make a max version map
   * @param maxVersion
   * @return the map
   */
  static Map<String, DdlVersionable> maxVersionMap(DdlVersionable maxVersion) {
    Map<String, DdlVersionable> result = new HashMap<String, DdlVersionable>();
    result.put(maxVersion.getObjectName(), maxVersion);
    return result;
  }
  
  /** set this to false for testing */
  public static boolean internal_printDdlUpdateMessage = true;
  
  /** run a script file against the default database
   * 
   * @param scriptFile
   * @param fromUnitTest 
   * @param printErrorToStdOut 
   * @return the output
   */
  public static String sqlRun(File scriptFile, boolean fromUnitTest, boolean printErrorToStdOut) {
    GrouperDdlUtils.cachedDdls = null;
    
    GrouperLoaderDb grouperLoaderDb = GrouperLoaderConfig.retrieveDbProfile("grouper");
    
    String result = GrouperDdlUtils.sqlRun(scriptFile, grouperLoaderDb, fromUnitTest, printErrorToStdOut);
 
    if (GrouperDdlUtils.isMysql() && fromUnitTest) {
      GrouperUtil.sleep(3000);
    }
    return result;
  }
  
  /**
   * if there is no driver class specified, then try to derive it from the URL
   * @param connectionUrl
   * @param driverClassName
   * @return the driver class
   */
  public static String convertUrlToDriverClassIfNeeded(String connectionUrl, String driverClassName) {
    return GrouperClientUtils.convertUrlToDriverClassIfNeeded(connectionUrl, driverClassName);
  }
  
  /**
   * if there is no quartz driver class specified, then try to derive it from the URL
   * @param connectionUrl
   * @param driverClassName
   * @return the driver class
   */
  public static String convertUrlToQuartzDriverDelegateClass() {
    if (GrouperDdlUtils.isMysql()) {
      return StdJDBCDelegate.class.getName();

    }
    if (GrouperDdlUtils.isOracle()) {
      return OracleDelegate.class.getName();

    }
    if (GrouperDdlUtils.isPostgres()) {
      return PostgreSQLDelegate.class.getName();
    }
    return null;
  }
  
  /**
   * if there is no driver class specified, then try to derive it from the URL
   * @param connectionUrl
   * @param hibernateDialect
   * @return the driver class
   */
  public static String convertUrlToHibernateDialectIfNeeded(String connectionUrl, String hibernateDialect) {
    //default some of the stuff
    if (StringUtils.isBlank(hibernateDialect)) {
      
      if (GrouperDdlUtils.isMysql()) {
        hibernateDialect = "org.hibernate.dialect.MySQL5Dialect";
      } else if (GrouperDdlUtils.isOracle()) {
        hibernateDialect = "org.hibernate.dialect.Oracle10gDialect";
      } else if (GrouperDdlUtils.isPostgres()) { 
        hibernateDialect = "org.hibernate.dialect.PostgreSQLDialect";
      } else {
        
        //if this is blank we will figure it out later
        if (!StringUtils.isBlank(connectionUrl)) {
        
          String error = "Cannot determine the hibernate dialect from database URL: " + connectionUrl;
          System.err.println(error);
          LOG.error(error);
          return null;
        }
      }
    }
    return hibernateDialect;

  }
  
  /**
   * run some sql
   * @param scriptFile
   * @param driver 
   * @param url 
   * @param user 
   * @param pass 
   * @param fromUnitTest 
   * @param printErrorToStdOut 
   * @return the output
   */
  public synchronized static String sqlRun(File scriptFile, GrouperLoaderDb grouperLoaderDb, boolean fromUnitTest, boolean printErrorToStdOut) {
    
    PrintStream err = System.err;
    PrintStream out = System.out;
    InputStream in = System.in;

    //dont let ant mess up or close the streams
    ByteArrayOutputStream baosOutErr = new ByteArrayOutputStream();
    PrintStream newOutErr = new PrintStream(baosOutErr);

    System.setErr(newOutErr);
    System.setOut(newOutErr);
    
//    SQLExec sqlExec = new SQLExec();
    
    boolean deleteScriptAfterward = false;
    
    if (grouperLoaderDb.isSQLServer()) {
      
      String script = GrouperUtil.readFileIntoString(scriptFile);
      //we need to strip these out
      if (script.contains("\ngo\n")) {
        
        script = StringUtils.replace(script, "\ngo\n", "\n");
        scriptFile = new File(scriptFile.getAbsolutePath() + ".tmp");
        GrouperUtil.saveStringIntoFile(scriptFile, script);
      }
      
    }
    String logMessage = null;
    
    
    try {
      InputStream inputStream = new FileInputStream(scriptFile);
      InputStreamReader reader = new InputStreamReader(inputStream);
      runStatements(grouperLoaderDb, reader, out);
      logMessage = "Script was executed successfully\n";
    } catch (Exception e) {
      
      newOutErr.print(e.getMessage());
      
      String error = "Error running script: " + scriptFile.getAbsolutePath();
      logMessage = error + ", " + ExceptionUtils.getStackTrace(e) + "\n";
      if (fromUnitTest) {
        throw new RuntimeException(error, e);
      }
    } finally {
    
      newOutErr.flush();
      newOutErr.close();
      
      System.setErr(err);
      System.setOut(out);
      System.setIn(in);
    }
    
    String antOutput = StringUtils.trimToEmpty(baosOutErr.toString());

    if (!StringUtils.isBlank(antOutput)) {
      logMessage += antOutput + "\n";
    }
    //if call from command line, print to screen
    if (LOG.isErrorEnabled() && !printErrorToStdOut) {
      LOG.error(logMessage);
    } else {
      if (internal_printDdlUpdateMessage) {
      System.out.println(logMessage);
    }
    }
    
    if (deleteScriptAfterward) {
      scriptFile.delete();
    }
    
    //clear all caches
    GrouperCacheUtils.clearAllCaches();
    
    return logMessage;
  } 

  /**
   * <pre>
   * helper method to run custom db ddl, which is more easily testable
   * TODO consolidate this code with the bootstrap code in the DdlVersionBean or somewhere
   * Here is an example:
   * 
   *     GrouperDdlUtils.changeDatabase(GrouperDdl.V1.getObjectName(), new DdlUtilsChangeDatabase() {
   * 
   *       public void changeDatabase(DdlVersionBean ddlVersionBean) {
   *         
   *         Database database = ddlVersionBean.getDatabase();
   *         {
   *           Table attributesTable = database.findTable(Attribute.TABLE_GROUPER_ATTRIBUTES);
   *           Column attributesFieldIdColumn = attributesTable.findColumn(Attribute.COLUMN_FIELD_ID);
   *           attributesTable.removeColumn(attributesFieldIdColumn);
   *         }
   *         
   *         {
   *           Table membershipsTable = database.findTable(Membership.TABLE_GROUPER_MEMBERSHIPS);
   *           Column membershipsFieldIdColumn = membershipsTable.findColumn(Membership.COLUMN_FIELD_ID);
   *           membershipsTable.removeColumn(membershipsFieldIdColumn);
   *         }
   *         
   *       }
   *       
   *     });
   * 
   * 
   * </pre>
   * @param objectName (from enum of ddl utils type)
   * @param ddlUtilsChangeDatabase is the callback to change the database
   * @return string
   */
  @SuppressWarnings("unchecked")
  public static String changeDatabase(String objectName, DdlUtilsChangeDatabase ddlUtilsChangeDatabase) {
    return changeDatabase(objectName, true, true, ddlUtilsChangeDatabase);
  }

  /**
   * <pre>
   * helper method to run custom db ddl, which is more easily testable
   * TODO consolidate this code with the bootstrap code in the DdlVersionBean or somewhere
   * Here is an example:
   * 
   *     GrouperDdlUtils.changeDatabase(GrouperDdl.V1.getObjectName(), new DdlUtilsChangeDatabase() {
   * 
   *       public void changeDatabase(DdlVersionBean ddlVersionBean) {
   *         
   *         Database database = ddlVersionBean.getDatabase();
   *         {
   *           Table attributesTable = database.findTable(Attribute.TABLE_GROUPER_ATTRIBUTES);
   *           Column attributesFieldIdColumn = attributesTable.findColumn(Attribute.COLUMN_FIELD_ID);
   *           attributesTable.removeColumn(attributesFieldIdColumn);
   *         }
   *         
   *         {
   *           Table membershipsTable = database.findTable(Membership.TABLE_GROUPER_MEMBERSHIPS);
   *           Column membershipsFieldIdColumn = membershipsTable.findColumn(Membership.COLUMN_FIELD_ID);
   *           membershipsTable.removeColumn(membershipsFieldIdColumn);
   *         }
   *         
   *       }
   *       
   *     });
   * 
   * 
   * </pre>
   * @param objectName (from enum of ddl utils type)
   * @param ddlUtilsChangeDatabase is the callback to change the database
   * @param dropViewsConstraintsFirst
   * @param runScript
   * @return string
   */
  @SuppressWarnings("unchecked")
  public static String changeDatabase(String objectName, boolean dropViewsConstraintsFirst, boolean runScript, DdlUtilsChangeDatabase ddlUtilsChangeDatabase) {
        
    String resultString = null;
    
    try {
      insideBootstrap = true;

      //clear out cache of object versions since if multiple calls from unit tests, can get bad data
      cachedDdls = null;
      
      //if we are messing with ddl, lets clear caches
      FieldFinder.clearCache();
      GroupTypeFinder.clearCache();
      
      Platform platform = retrievePlatform(false);
      
      //convenience to get the url, user, etc of the grouper db, helps get db connection
      GrouperLoaderDb grouperDb = GrouperLoaderConfig.retrieveDbProfile("grouper");
      
      Connection connection = null;
      
      String schema = grouperDb.getUser().toUpperCase();
      
      //postgres needs lower I think
      if (platform.getName().toLowerCase().contains("postgre")) {
        schema = schema.toLowerCase();
      }
      
      StringBuilder result = new StringBuilder();
      
      try {
        connection = grouperDb.connection();
  
        //this is the version in java
        int javaVersion = retrieveDdlJavaVersion(objectName); 
        
        DdlVersionable ddlVersionable = retieveVersion(objectName, javaVersion);
        
        DbMetadataBean dbMetadataBean = findDbMetadataBean(ddlVersionable);
        
        //to be safe lets only deal with tables related to this object
        platform.getModelReader().setDefaultTablePattern(dbMetadataBean.getDefaultTablePattern());
        //platform.getModelReader().setDefaultTableTypes(new String[]{"TABLES"});
        platform.getModelReader().setDefaultSchemaPattern(dbMetadataBean.getSchema());
        
        SqlBuilder sqlBuilder = platform.getSqlBuilder();
        
        {
          DdlVersionBean tempDdlVersionBean = new DdlVersionBean(objectName, platform, connection, schema, sqlBuilder,
              null, null, null, false, -1, result, 0);
          ddlVersionBeanThreadLocalAssign(tempDdlVersionBean);
          try {
            if (dropViewsConstraintsFirst) {
              ddlVersionable.dropAllViews(tempDdlVersionBean);
      
              //drop all foreign keys since ddlutils likes to do this anyways, lets do it before the script starts
              dropAllForeignKeysScript(dbMetadataBean, tempDdlVersionBean);
            }
          } finally {
            ddlVersionBeanThreadLocalClear();
          }
        }
        
        //it needs a name, just use "grouper"
        Database oldDatabase = platform.readModelFromDatabase(connection, PLATFORM_NAME, null,
            null, null);
        dropAllForeignKeys(oldDatabase);
          
        Database newDatabase = platform.readModelFromDatabase(connection, PLATFORM_NAME, null,
            null, null);
        dropAllForeignKeys(newDatabase);

        StringBuilder additionalScripts = new StringBuilder();
        //callback
        DdlVersionBean ddlVersionBean = new DdlVersionBean(objectName, platform, connection, schema, sqlBuilder, oldDatabase, newDatabase, additionalScripts, true, -1, result, 0);
        ddlVersionBeanThreadLocalAssign(ddlVersionBean);
        try {
          ddlUtilsChangeDatabase.changeDatabase(ddlVersionBean);
          
          String script = convertChangesToString(objectName, sqlBuilder, oldDatabase, newDatabase);
            
          if (!StringUtils.isBlank(script)) {
            //result.append("\n-- we are configured in grouper.properties to drop all tables \n");
            result.append(script).append("\n");
            //result.append("\n-- end drop all tables \n\n");
          }
          
          if (additionalScripts.length() > 0) {
            result.append(additionalScripts).append("\n");
            additionalScripts = new StringBuilder();
            ddlVersionBean.setAdditionalScripts(additionalScripts);
          }
          //add back in the foreign keys
          ddlVersionable.addAllForeignKeysViewsEtc(ddlVersionBean);
            
          //lets add table / col comments
          for (Table table : newDatabase.getTables()) {
            GrouperDdlUtils.ddlutilsTableComment(ddlVersionBean, table.getName(), table.getDescription());
            for (Column column : table.getColumns()) {
              GrouperDdlUtils.ddlutilsColumnComment(ddlVersionBean, table.getName(), column.getName(), column.getDescription());
            }
          }
        } finally {
          ddlVersionBeanThreadLocalClear();
        }

      } finally {
        GrouperUtil.closeQuietly(connection);
      }
  
      resultString = result.toString();
      
      runScriptIfShouldReturnString("grouper", resultString, runScript, false, true);
    } finally {
      insideBootstrap = false;
    }
    return resultString;
  }

  /**
   * only log once that the configured script directory cannot be used
   */
  private static boolean loggedScriptDirProblem = false;

  /**
   * Directory where SQL scripts are written.  This is ddlutils.directory.for.scripts from grouper.properties, or
   * ddlScripts in the Grouper temp directory if that is blank.  The webapp might not be writable, so if the
   * configured directory is relative (e.g. the old default of ddlScripts) and cannot be used, then use the temp directory.
   * @return the directory name
   */
  public static String scriptDirName() {

    String configuredDirName = GrouperConfig.retrieveConfig().propertyValueString("ddlutils.directory.for.scripts");

    if (!StringUtils.isBlank(configuredDirName)) {

      // an absolute path was picked on purpose, so do not silently write somewhere else.
      // if there is a problem with it then there will be an error when the file is created
      boolean absolute = configuredDirName.matches("^(/|\\\\|\\w:).*");
      File configuredDir = new File(GrouperUtil.fixRelativePath(configuredDirName));
      if (absolute || GrouperUtil.mkdirsIfWritable(configuredDir)) {
        return configuredDirName;
      }
    }

    String tempDirName = GrouperUtil.tmpDir(true);
    String scriptDirName = tempDirName + "ddlScripts";

    // the temp dir could be shared, and another user might own this directory, if so just use the temp dir itself
    if (!GrouperUtil.mkdirsIfWritable(new File(scriptDirName))) {
      scriptDirName = tempDirName;
    }

    if (!StringUtils.isBlank(configuredDirName) && !loggedScriptDirProblem) {
      loggedScriptDirProblem = true;
      LOG.warn("Cannot write to the directory in grouper.properties ddlutils.directory.for.scripts: '" + configuredDirName
          + "', using '" + scriptDirName + "' instead.  Set that property to blank or to an absolute path which is writable");
    }
    return scriptDirName;
  }

  public static String runScriptIfShouldReturnString(String connectionName, String script, boolean runScript, boolean deleteFileAfterwards, boolean printOut) {

    String scriptDirName = scriptDirName();
    
    File scriptFile = GrouperUtil.newFileUniqueName(scriptDirName, "grouperDdl", ".sql", true);
    GrouperUtil.saveStringIntoFile(scriptFile, script);
    String result = runScriptFileIfShouldReturnString(connectionName, scriptFile, runScript, printOut);
    if (deleteFileAfterwards) {
      GrouperUtil.deleteFile(scriptFile);
    }
    return result;
  }

  private static void runStatements(GrouperLoaderDb grouperLoaderDb, Reader reader, PrintStream out) throws IOException {
    StringBuffer sql = new StringBuffer();

    BufferedReader in = new BufferedReader(reader);
    boolean keepformat = true;
    String line;
    boolean insideFunction = false;
    while ((line = in.readLine()) != null) {
      if (!keepformat) {
        line = line.trim();
      }
      if (!keepformat) {
        if (line.startsWith("//")) {
          continue;
        }
        if (line.startsWith("--")) {
          continue;
        }
      }
      
      {
        String regex = "(?i)^\s*CREATE\s*FUNCTION.*";
        boolean matches = Pattern.matches(regex, line);
        if (matches) {
          sql.append(line);
          insideFunction = true;
          continue;
        }
      }
      
      sql.append(keepformat ? "\n" : " ").append(line);

      if (insideFunction) {
        if (grouperLoaderDb.isPostgres()) {
          String regex = "(?i)\\$\\$\\s*LANGUAGE\\s*plpgsql\\s*IMMUTABLE";
          boolean matches = Pattern.compile(regex).matcher(line).find();
          if (matches) {
            insideFunction = false;
          }
        } else if (grouperLoaderDb.isOracle() || grouperLoaderDb.isMysql()) {
          String regex = "(?i)END\\s*;\\s*--\\s*function.*";
          boolean matches = Pattern.compile(regex).matcher(line).find();
          if (matches) {
            insideFunction = false;
          }
        }
        if (!insideFunction) {          
          execSQL(grouperLoaderDb, sql.toString(), out);
          sql.replace(0, sql.length(), "");
        }
        continue;
      }

//    sql.append(keepformat ? "\n" : " ").append(line);

      // SQL defines "--" as a comment to EOL
      // and in Oracle it may contain a hint
      // so we cannot just remove it, instead we must end it
      if (!keepformat && line.contains("--")) {
        sql.append("\n");
      }
      int lastDelimPos = lastDelimiterPosition(sql, line);
      if (lastDelimPos > -1) {
        execSQL(grouperLoaderDb, sql.substring(0, lastDelimPos), out);
        sql.replace(0, sql.length(), "");
      }
    }
  }
  
  private static void execSQL(GrouperLoaderDb grouperLoaderDb, String sql, PrintStream out) {
    sql = StringUtils.trimToEmpty(sql);
    out.println("SQL (" + grouperLoaderDb.getConnectionName() + "): "+sql);
    int count = new GcDbAccess().connectionName(grouperLoaderDb.getConnectionName()).sql(sql).executeSql();
  }
  
  /**
   * SQL Statement delimiter
   */
  private static final String delimiter = ";";
  
  public static int lastDelimiterPosition(StringBuffer buf, String currentLine) {
    if (endsWith(buf, delimiter)) {
      return buf.length() - delimiter.length();
    }
    // no match
    return -1;
}

  /**
   * see if a buffer ends with a suffix, without converting the buffer to a string
   * @param buffer
   * @param suffix
   * @return true if the buffer ends with the suffix
   */
  static boolean endsWith(StringBuffer buffer, String suffix) {
    int bufferLength = buffer.length();
    int suffixLength = suffix.length();
    if (suffixLength > bufferLength) {
      return false;
    }
    int offset = bufferLength - suffixLength;
    for (int i = 0; i < suffixLength; i++) {
      if (buffer.charAt(offset + i) != suffix.charAt(i)) {
        return false;
      }
    }
    return true;
  }

  public static synchronized String runScriptFileIfShouldReturnString(String connectionName, File scriptFile, boolean runScript, boolean printOut) {

    if (StringUtils.length(StringUtils.trim(GrouperUtil.readFileIntoString(scriptFile))) == 0) {
      return "";
    }
    
    String logMessage = (runScript ? "Ran" : "Run") + " this DDL:\n" + scriptFile.getAbsolutePath();

    if (!runScript) {
      
      if (printOut && !StringUtils.isBlank(logMessage)) {
        //if call from command line, print to screen
        LOG.error(logMessage);
        System.out.println(logMessage);
      }

      return logMessage;
    }
    logMessage = "";
 
    PrintStream err = System.err;
    PrintStream out = System.out;
    InputStream in = System.in;
 
    //dont let ant mess up or close the streams
    ByteArrayOutputStream baosOutErr = new ByteArrayOutputStream();
    PrintStream newOutErr = new PrintStream(baosOutErr);
 
    System.setErr(newOutErr);
    System.setOut(newOutErr);
    
    
//    SQLExec sqlExec = new SQLExec();
//    
//    sqlExec.setSrc(scriptFile);
//    
//    sqlExec.setDriver(GrouperDdlUtils.convertUrlToDriverClassIfNeeded(grouperDb.getUrl(), grouperDb.getDriver()));
// 
//    sqlExec.setUrl(grouperDb.getUrl());
//    sqlExec.setUserid(grouperDb.getUser());
//    sqlExec.setPassword(grouperDb.getPass());
 
//    Project project = new GrouperAntProject();
 
    //tell output where to go
//    DefaultLogger defaultLogger = new DefaultLogger();
//    defaultLogger.setErrorPrintStream(newOutErr);
//    defaultLogger.setOutputPrintStream(newOutErr);
//    project.addBuildListener(defaultLogger);
    
    try {
      GrouperLoaderDb grouperLoaderDb = GrouperLoaderConfig.retrieveDbProfile(connectionName);
      
      InputStream inputStream = new FileInputStream(scriptFile);
      InputStreamReader reader = new InputStreamReader(inputStream);
      runStatements(grouperLoaderDb, reader, newOutErr);
//      sqlExec.setProject(project);
// 
//      sqlExec.execute();
 
      logMessage += "Script was executed successfully\n";
    } catch (Exception e) {
      newOutErr.print(e.getMessage());      
      throw new RuntimeException("Error running script", e);
    } finally {
    
      newOutErr.flush();
      newOutErr.close();
      
      System.setErr(err);
      System.setOut(out);
      System.setIn(in);
    }
    
    String antOutput = StringUtils.trimToEmpty(baosOutErr.toString());
 
    if (!StringUtils.isBlank(antOutput)) {
      logMessage += antOutput + "\n";
    }
    
    if (printOut && !StringUtils.isBlank(logMessage)) {
      //if call from command line, print to screen
      LOG.error(logMessage);
      System.out.println(logMessage);
    }

    return logMessage;

  }
  
  /**
   * drop all foreign keys (database dependent), and generate the script
   * @param dbMetadataBean 
   * @param ddlVersionBean
   */
  public static void dropAllForeignKeysScript(DbMetadataBean dbMetadataBean, DdlVersionBean ddlVersionBean) {
    
    Connection connection = ddlVersionBean.getConnection();
    
    Platform platform = ddlVersionBean.getPlatform();
    
    StringBuilder fullScript = ddlVersionBean.getFullScript();

    if (platform.getName().toLowerCase().contains("oracle")) {
      
      for (String type : new String[]{"R", "U"}) {
        
        //for oracle, get the foreign keys from user_constraints, and drop check constraints while we are at it
        String sql = "select TABLE_NAME, CONSTRAINT_NAME from user_constraints where table_name like ? " +
            "and constraint_type = '" + type + "' order by table_name, constraint_name"; 
        PreparedStatement statement = null;
        ResultSet resultSet = null;
        try {
          statement = connection.prepareStatement(sql);
          statement.setString(1, platform.getModelReader().getDefaultTablePattern());
          resultSet = statement.executeQuery();
          
          while (resultSet.next()) {
            //ALTER TABLE grouper_composites DROP constraint fk_composites_right_factor;
            String tableName = resultSet.getString("TABLE_NAME");
            String constraintName = resultSet.getString("CONSTRAINT_NAME");
            String dropStatement = "ALTER TABLE " + tableName 
              + " DROP constraint " + constraintName + ";\n";
            fullScript.append(dropStatement);
          }
          
        } catch (SQLException sqle) {
          throw new RuntimeException(sqle);
        } finally {
          GrouperUtil.closeQuietly(resultSet);
          GrouperUtil.closeQuietly(statement);
        }
      }
    } else if (platform.getName().toLowerCase().contains("postgres")) {
      
      for (String type : new String[]{"FOREIGN KEY", "UNIQUE"}) {
        
        //for postgres, get the foreign keys from information_schema, and drop check constraints while we are at it
        String sql = "SELECT * FROM information_schema.table_constraints where constraint_type = '" + type 
          + "' and lower(table_name) like ?";
          
        boolean hasSchema = !StringUtils.isBlank(dbMetadataBean.getSchema());
        if (hasSchema) {
          sql += " and lower(table_schema) like ? ";
        }
        boolean hasPlatform = !StringUtils.isBlank(platform.getModelReader().getDefaultCatalogPattern());
        if (hasPlatform) {
          sql += " and lower(table_catalog) like ? ";
        }
        
        PreparedStatement statement = null;
        ResultSet resultSet = null;
        try {
          statement = connection.prepareStatement(sql);
          statement.setString(1, StringUtils.lowerCase(platform.getModelReader().getDefaultTablePattern()));
          
          int currentIndex = 2;
          if (hasSchema) {
            statement.setString(currentIndex++, StringUtils.lowerCase(dbMetadataBean.getSchema()));
          }
          if (hasPlatform) {
            statement.setString(currentIndex++, StringUtils.lowerCase(platform.getModelReader().getDefaultCatalogPattern()));

          }
          
          String sqlLogMessage = "Constraint SQL: " + sql + ", params: " + platform.getModelReader().getDefaultTablePattern()
              + ", " + dbMetadataBean.getSchema()
              + ", " + platform.getModelReader().getDefaultCatalogPattern();
          LOG.info(sqlLogMessage);
          
          resultSet = statement.executeQuery();
          
          while (resultSet.next()) {
            //ALTER TABLE grouper_composites DROP constraint fk_composites_right_factor;
            String tableName = resultSet.getString("TABLE_NAME");
            String constraintName = resultSet.getString("CONSTRAINT_NAME");
            String dropStatement = "ALTER TABLE " + tableName 
              + " DROP constraint " + constraintName + ";\n";
            fullScript.append(dropStatement);
          }
          
        } catch (SQLException sqle) {
          throw new RuntimeException(sqle);
        } finally {
          GrouperUtil.closeQuietly(resultSet);
          GrouperUtil.closeQuietly(statement);
        }
      }

    } else {
      //just get from jdbc metadata
      SqlBuilder sqlBuilder = ddlVersionBean.getSqlBuilder();
      
      String objectName = ddlVersionBean.getObjectName();
      
      //it needs a name, just use "grouper"
      Database oldDatabase = platform.readModelFromDatabase(connection, PLATFORM_NAME, null,
          null, null);
      
      Database newDatabase = platform.readModelFromDatabase(connection, PLATFORM_NAME, null,
          null, null);
      dropAllForeignKeys(newDatabase);
  
      String script = convertChangesToString(objectName, sqlBuilder, oldDatabase, newDatabase);
    
      if (!StringUtils.isBlank(script)) {
        //result.append("\n-- first drop all foreign keys\n");
        fullScript.append(script).append("\n");
        //result.append("\n-- end drop all foreign keys\n\n");
      }
    }  
    
  }
  
  /**
   * @param objectName
   * @param sqlBuilder
   * @param oldDatabase
   * @param newDatabase
   * @return string
   */
  static String convertChangesToString(String objectName, SqlBuilder sqlBuilder,
      Database oldDatabase, Database newDatabase) {
    String script;
    //upgrade to version: version
    //we need to upgrade from one version to another, but dont want to get the version from the DB, so 
    //call protected method via reflection
    StringWriter buffer = new StringWriter();
    sqlBuilder.setWriter(buffer);
    try {
      
      sqlBuilder.alterDatabase(oldDatabase, newDatabase, null);
    } catch (Exception e) {
      throw new RuntimeException("Problem with object name: " + objectName, e);
    }
    
    //GrouperUtil.callMethod(sqlBuilder.getClass(), sqlBuilder, "processTableStructureChanges",
    //  new Class[]{Database.class, Database.class, Table.class, Table.class, Map.class, List.class},
    //  new Object[]{oldDatabase, newDatabase, oldDatabase.findTable("grouper_ext_loader_log"), table, null, GrouperUtil.toList(addColumnChange)});

    script = buffer.toString();
    return script;
  }

  /**
   * remove all objects, the foreign keys, then the tables
   * @param database
   */
  public static void removeAllTables(Database database) {
    
    //delete all foreign keys
    for (Table table : GrouperUtil.nonNull(database.getTables(), Table.class)) {
      database.removeTable(table);
    }

  }
  
  /**
   * find history for a certain object name
   * @param objectName
   * @return the history or new stringbuilder if none available
   */
  public static StringBuilder retrieveHistory(String objectName) {
    retrieveDdlsFromCache();
    for (Hib3GrouperDdl hib3GrouperDdl : GrouperUtil.nonNull(cachedDdls)) {
      if (StringUtils.equals(objectName, hib3GrouperDdl.getObjectName())) {
        return hib3GrouperDdl.getHistory() == null ? new StringBuilder() 
          : new StringBuilder(hib3GrouperDdl.getHistory());
      }
    }
    return new StringBuilder();
  }
  
  /**
   * retrieve a version of a ddl object versionable
   * @param objectName
   * @param version
   * @return the ddl versionable
   */
  public static DdlVersionable retieveVersion(String objectName, int version) {
    
    if (version == 0) {
      return null;
    }
      
    String enumName = "V" + version;
    Class<Enum> enumClass = retrieveDdlEnum(objectName);
    
    try {
      return (DdlVersionable)Enum.valueOf(enumClass, enumName);
    } catch (Exception e) {
      throw new RuntimeException("Cant find version " + version + "(" + enumName 
          + ")  in objectName: " + objectName + ", " + enumClass.getName(), e);
    }
  }
  
  /** cache the ddls */
  static List<Hib3GrouperDdl> cachedDdls = null;

  /**
   * get the version of a ddl object in the DB
   * @param objectName
   * @return the version or -1 if not in the DB
   */
  public static int retrieveDdlJavaVersion(String objectName) {
    
    Class<Enum> objectEnum = retrieveDdlEnum(objectName);
    
    //call currentVersion with reflection
    Integer currentVersion = (Integer)GrouperUtil.callMethod(objectEnum, "currentVersion");
    
    return currentVersion;
    
  }
  
  /**
   * the relationship between object name and the enum is as follows.  If the object name
   * is "Grouper", then the enum is edu.internet2.middleware.grouper.ddl.GrouperDdl
   * @param objectName
   * @return the enum
   */
  @SuppressWarnings("unchecked")
  public static Class<Enum> retrieveDdlEnum(String objectName) {
    return GrouperUtil.forName("edu.internet2.middleware.grouper.ddl." + objectName + "Ddl");
  }
  
  /**
   * get the cached ddls from the db and update the hibernate version if they are there
   */
  private static void retrieveDdlsFromCache() {
    //lazy load the cached ddls
    if (cachedDdls == null) {
      try {
        cachedDdls = retrieveDdlsFromDb();
        
        for (Hib3GrouperDdl hib3GrouperDdl : GrouperUtil.nonNull(cachedDdls)) {
          
          String objectName = hib3GrouperDdl.getObjectName();
          
          int ddlJavaVersion = retrieveDdlJavaVersion(objectName);
          
          LOG.info("Current java version for ddl '" + objectName + "' is " + ddlJavaVersion);
        }
      } catch (Exception e) {

        //just log, maybe the table isnt there
        LOG.error("maybe the grouper_ddl table isnt there... if that is the reason its ok.  " +
            "info level logging will show underlying reason." + e.getMessage());
        //send this as info, since most of the time it isnt needed
        LOG.info("ddl issue: ", e);
      }
    
      cachedDdls = GrouperUtil.defaultIfNull(cachedDdls, new ArrayList<Hib3GrouperDdl>());
      
      //call hook so they can be removed or added
      GrouperHooksUtils.callHooksIfRegistered(GrouperHookType.LIFECYCLE, 
          LifecycleHooks.METHOD_DDL_INIT, HooksLifecycleDdlInitBean.class, 
          (Object)cachedDdls, List.class, null);

      
    }
  }

  /**
   * 
   * @param ddlName
   * @return true if record exists
   */
  static boolean containsDbRecord(String ddlName) {
    retrieveDdlsFromCache();
    for (Hib3GrouperDdl hib3GrouperDdl  : cachedDdls) {
      if (StringUtils.equals(hib3GrouperDdl.getObjectName(), ddlName)) {
        return true;
      }
    }
    return false;
  }
  
  /**
   * drop a view if it is detected as existing
   * @param ddlVersionBean
   * @param viewName
   * @param falseIfDropBeforeCreate 
   */
  public static void ddlutilsDropViewIfExists(DdlVersionBean ddlVersionBean, String viewName, boolean falseIfDropBeforeCreate) {
    boolean exists = assertTablesThere(ddlVersionBean, false, false, viewName, falseIfDropBeforeCreate);
    if (!exists) {
      viewName = viewName.toUpperCase();
      //MCH 20090131 mysql can be case sensitive, and we moved to lower case view names,
      //so see if the upper case one if there...
      //at some point (grouper 1.6 or 1.7?) we can remove this
      exists = assertTablesThere(ddlVersionBean, false, false, viewName, falseIfDropBeforeCreate);
    }
    if (exists) {
      if (ddlVersionBean.isPostgres()) {
        //GRP-459: postgres wont drop a view if other views depend on it
        //we need if exists since cascade might drop other dependent views
        ddlVersionBean.getFullScript().append("\nDROP VIEW IF EXISTS " + viewName + " cascade;\n");
      } else {
        ddlVersionBean.getFullScript().append("\nDROP VIEW " + viewName + ";\n");
      }
    }
    LOG.debug("View " + viewName + " exists? " + exists + ", will " + (exists ? "" : "not ") + "be dropped");
  }
  
  /**
   * backup a table into another table (which should not exist)
   * @param ddlVersionBean
   * @param tableName
   * @param backupTableName 
   */
  public static void ddlutilsBackupTable(DdlVersionBean ddlVersionBean, String tableName, 
      String backupTableName) {
    
    boolean backupThere = tableExists(backupTableName);
    if (backupThere) {
      throw new RuntimeException("Backup table already exists... something is wrong (if not, manually " +
          "delete that table and try again): " + backupTableName);
    }
    
    String script;
    
    script = "\ncreate table " + backupTableName + " as (select * from " + tableName + ");\n";
    
    //not sure if this works on all dbs... it does work on mysql, oracle, and postgres
    ddlVersionBean.appendAdditionalScriptUnique(script);
  }
  
  /**
   * add a view if the DB supports it
   * @param ddlVersionBean
   * @param viewName
   * @param viewComment 
   * @param aliases
   * @param columnComments 
   * @param sql should not have a semicolon at end
   */
  public static void ddlutilsCreateOrReplaceView(DdlVersionBean ddlVersionBean, String viewName, 
      String viewComment, Set<String> aliases, Set<String> columnComments, String sql) {
    
    if (aliases.size() != columnComments.size()) {
      throw new RuntimeException("Alias size " + aliases.size() 
          + " doesnt match up with column comment size " + columnComments.size()
          + " for db view: " + viewName);
    }

    // theres no discovery here, have to keep track
    GrouperDdlCompareResult grouperDdlCompareResult = ddlVersionBean.getGrouperDdlCompareResult();
    if (grouperDdlCompareResult != null) {
      
      GrouperDdlCompareView grouperDdlCompareView = new GrouperDdlCompareView();
      
      grouperDdlCompareView.setName(viewName);
      for (String alias : aliases) {

        GrouperDdlCompareColumn grouperDdlCompareColumn = new GrouperDdlCompareColumn();
        grouperDdlCompareColumn.setName(alias);
        grouperDdlCompareView.getGrouperDdlCompareColumns().add(grouperDdlCompareColumn);
      }
      
      grouperDdlCompareResult.getGrouperViewsInJava().put(grouperDdlCompareView.getName().toLowerCase(), grouperDdlCompareView);
      
    }
    // views are required now
    // if (GrouperConfig.retrieveConfig().propertyValueBoolean("ddlutils.disableViews", false)) {
    //  return;
    // }
    
    //if this is postgres, we need to drop first because if the number of columns change, it bombs
    //if (ddlVersionBean.isPostgres()) {
    //  boolean exists = assertTablesThere(false, false, viewName);
    //  if (exists) {
    //    ddlVersionBean.appendAdditionalScriptUnique("\nDROP VIEW " + viewName + ";\n");
    //  }
    //  LOG.debug("Postgres, and view " + viewName + " exists? " + exists);
    //}
    String aliasesString = StringUtils.join(aliases.iterator(), ", ");
    
    String fullSql;
    fullSql = "\nCREATE VIEW ";
    
    fullSql += viewName + " (" + aliasesString + ") AS " + sql + ";\n";
    ddlVersionBean.appendAdditionalScriptUnique(fullSql);

    ddlutilsViewComment(ddlVersionBean, viewName, viewComment);
    
    Iterator<String> aliasIterator = aliases.iterator();
    Iterator<String> columnCommentsIterator = columnComments.iterator();
    
    while (aliasIterator.hasNext() && columnCommentsIterator.hasNext()) {
      String alias = aliasIterator.next();
      String columnComment = columnCommentsIterator.next();
      ddlutilsColumnComment(ddlVersionBean, viewName, alias, columnComment);
    }
  }

  /**
   * add a table comment if the DB supports it
   * @param ddlVersionBean
   * @param tableName 
   * @param tableComment 
   */
  public static void ddlutilsTableComment(DdlVersionBean ddlVersionBean, String tableName, 
      String tableComment) {
    ddlutilsTableViewCommentHelper(ddlVersionBean, tableName, tableComment, true);
  }

  /**
   * add a view comment if the DB supports it
   * @param ddlVersionBean
   * @param viewName 
   * @param tableComment 
   */
  public static void ddlutilsViewComment(DdlVersionBean ddlVersionBean, String viewName, 
      String tableComment) {
    ddlutilsTableViewCommentHelper(ddlVersionBean, viewName, tableComment, false);
  }

  /**
   * <pre>
   * add a table or view column comment if the DB supports it
   *   COMMENT ON COLUMN zip_code.zip_code IS '5 Digit Zip Code';
   * </pre>
   * @param ddlVersionBean
   * @param objectName 
   * @param comment 
   * @param columnName 
   */
  public static void ddlutilsColumnComment(DdlVersionBean ddlVersionBean, String objectName, 
      String columnName,
      String comment) {
    
    if (GrouperConfig.retrieveConfig().propertyValueBoolean("ddlutils.disableComments", false)) {
      return;
    }

    //only do this if oracle, or postgres
    if (!supportsComments(ddlVersionBean)) {
      return;
    }

    if (StringUtils.isBlank(comment)) {
      LOG.warn("No comment for db column " + objectName + "." + columnName);
      return;
    }
    
      
    //dont let a single quote mess up the sql...
    comment = StringUtils.replace(comment, "'", "^");
    
    String sql = null;
    
    sql = "\nCOMMENT ON COLUMN " + objectName + "." + columnName + " IS '" + comment + "';\n";

    ddlVersionBean.appendAdditionalScriptUnique(sql);
  }

  /**
   * if supports comments
   * @param ddlVersionBean
   * @return true if supports comments
   */
  public static boolean supportsComments(DdlVersionBean ddlVersionBean) {
    boolean isOracle = ddlVersionBean.isOracle();
    boolean isPostgres = ddlVersionBean.isPostgres();
    return isOracle || isPostgres;
  }
  
  /**
   * add a table or view comment if the DB supports it
   * @param ddlVersionBean
   * @param objectName 
   * @param comment 
   * @param tableNotView 
   */
  private static void ddlutilsTableViewCommentHelper(DdlVersionBean ddlVersionBean, String objectName, 
      String comment, boolean tableNotView) {
    
    if (GrouperConfig.retrieveConfig().propertyValueBoolean("ddlutils.disableComments", false)) {
      return;
    }
    if (!supportsComments(ddlVersionBean)) {
      return;
    }
    if (StringUtils.isBlank(comment)) {
      LOG.debug("No comment for db object " + objectName);
      return;
    }
    
    //only do this if oracle, or postgres
    boolean isPostgres = ddlVersionBean.isPostgres();
      
    //dont let a single quote mess up the sql...
    comment = StringUtils.replace(comment, "'", "^");
    
    String sql = null;
    
    String objectString = "TABLE";
    if (!tableNotView && isPostgres) {
      objectString = "VIEW";
    }

    sql = "\nCOMMENT ON " + objectString + " " + objectName + " IS '" + comment + "';\n";

    ddlVersionBean.appendAdditionalScriptUnique(sql);
    
  }
  
  
  /**
   * get the object names from the 
   * @return the list of object names
   */
  public static List<String> retrieveObjectNames() {
    //init stuff
    retrieveDdlsFromCache();
    
    List<String> objectNames = new ArrayList<String>();
    for (Hib3GrouperDdl hib3GrouperDdl : cachedDdls) {
      objectNames.add(hib3GrouperDdl.getObjectName());
    }
    
    //make sure Grouper is in there
    if (!objectNames.contains("Grouper")) {
      objectNames.add("Grouper");
    }
    if (!objectNames.contains("Subject")) {
      objectNames.add("Subject");
    }
    if (!objectNames.contains("GrouperOrg")) {
      objectNames.add("GrouperOrg");
    }
    if (GrouperConfig.retrieveConfig().propertyValueBoolean("ddlutils.exclude.subject.tables", false)) {
      objectNames.remove("Subject");
    }
    if (!GrouperConfig.retrieveConfig().propertyValueBoolean("orgs.includePocOrgsTablesInDdl", false)) {
      objectNames.remove("GrouperOrg");
    }
    
    return objectNames;
  }
  
  /**
   * get the version of a ddl object in the DB
   * @param objectName
   * @return the version or -1 if not in the DB
   */
  public static int retrieveDdlDbVersion(String objectName) {

    //init stuff
    retrieveDdlsFromCache();
    
    //find the ddl in the list
    Hib3GrouperDdl hib3GrouperDdl = Hib3GrouperDdl.findInList(cachedDdls, objectName);
    if (hib3GrouperDdl != null) {
      return hib3GrouperDdl.getDbVersion();
    }
    return 0;
    
  }

  /**
   * @param id
   * @return the ddl
   */
  public static Hib3GrouperDdl retrieveDdlByIdFromDatabase(final String id) {
    try {
      return HibernateSession.byObjectStatic().load(Hib3GrouperDdl.class, id);
    } catch (ObjectNotFoundException onfe) {
      return null;
    } catch (GrouperDAOException gde) {
      if (gde.getCause() != null && gde.getCause() instanceof ObjectNotFoundException) {
        return null;
      }
      throw gde;
    }
    
  }

  /**
   * @param id
   */
  public static void deleteDdlById(final String id) {
    HibernateSession.bySqlStatic().executeSql("delete from grouper_ddl where id = ?", GrouperUtil.toListObject(id), HibUtils.listType(StringType.INSTANCE));
  }

  /**
   * delete all utf ddls
   */
  public static void deleteUtfDdls() {
    HibernateSession.bySqlStatic().executeSql("delete from grouper_ddl where object_name like 'grouperUtf%'");
  }

  /**
   * retrieve a DDL by name
   * @param objectName
   * @return the ddl or null
   */
  public static Hib3GrouperDdl retrieveDdlByNameFromDatabase(String objectName) {
    
    Hib3GrouperDdl hib3GrouperDdl = HibernateSession.byHqlStatic().createQuery(
        "select theHib3GrouperDdl from Hib3GrouperDdl as theHib3GrouperDdl where objectName = :theObjectName")
        .setCacheable(false)
        .setString("theObjectName", objectName).uniqueResult(Hib3GrouperDdl.class);

    return hib3GrouperDdl;
    
  }

  /**
   * store and read a utf string, but dont commit it so its doesnt stay in the database
   * @param someUtfString
   * @param id
   * @param name
   * @return the ddl if it is found
   */
  public static Hib3GrouperDdl storeAndReadUtfString(final String someUtfString,
      final String id, final String name) {
    Hib3GrouperDdl grouperDdl = (Hib3GrouperDdl)HibernateSession.callbackHibernateSession(GrouperTransactionType.READ_WRITE_NEW, 
        AuditControl.WILL_NOT_AUDIT, new HibernateHandler() {

      public Object callback(HibernateHandlerBean hibernateHandlerBean)
          throws GrouperDAOException {

        Hib3GrouperDdl grouperDdl = storeDdl(hibernateHandlerBean.getHibernateSession(), 
            id, name, someUtfString);

        hibernateHandlerBean.getHibernateSession().getSession().flush();
        
        grouperDdl = hibernateHandlerBean.getHibernateSession().byObject().load(Hib3GrouperDdl.class, id);
        
        hibernateHandlerBean.getHibernateSession().rollback(GrouperRollbackType.ROLLBACK_NOW);
        return grouperDdl;
      }

    });
    return grouperDdl;
  }

  /**
   * @param someUtfString
   * @param id
   * @param name
   * @param hibernateSession
   * @return the object
   */
  public static Hib3GrouperDdl storeDdl(HibernateSession hibernateSession, 
      final String id,
      final String name, final String someUtfString) {
    //try to store to database
    Hib3GrouperDdl grouperDdl = new Hib3GrouperDdl();
    
    grouperDdl.setId(id);
    grouperDdl.setObjectName(name);
    grouperDdl.setHistory(someUtfString);
    
    hibernateSession.bySql().executeSql(
        "insert into grouper_ddl (id, object_name, " +
        "history, db_version) values (?, ?, ?, 0)", GrouperUtil.toListObject(
            id, name, someUtfString), 
            HibUtils.listType(StringType.INSTANCE, StringType.INSTANCE, StringType.INSTANCE));
    
    return grouperDdl;
  }

  /**
   * get all the ddls, put grouper at the front
   * @return the ddls
   */
  @SuppressWarnings("unchecked")
  public static List<Hib3GrouperDdl> retrieveDdlsFromDb() {

    List<Hib3GrouperDdl> grouperDdls = HibernateSession.byCriteriaStatic().list(Hib3GrouperDdl.class, null); 

    Iterator<Hib3GrouperDdl> iterator = grouperDdls.iterator();

    //dont look at utf entries if there are any
    while (iterator.hasNext()) {
      Hib3GrouperDdl hib3GrouperDdl = iterator.next();
      if (hib3GrouperDdl.getObjectName() != null && hib3GrouperDdl.getObjectName().toLowerCase().startsWith("grouperutf_")) {
        iterator.remove();
      }
    }

    //move the grouper one to the front
    if (grouperDdls != null) {
      for (int i = 0; i < GrouperUtil.length(grouperDdls); i++) {
        Hib3GrouperDdl hib3GrouperDdl = grouperDdls.get(i);
        if (StringUtils.equals(hib3GrouperDdl.getObjectName(), "Grouper")) {
          grouperDdls.remove(i);
          grouperDdls.add(0, hib3GrouperDdl);
          break;
        }
      }
    }
    return grouperDdls;

  }

  public static String findScriptOverrideDatabase() {
    return findScriptOverrideDatabase("grouper");
  }

  public static String findScriptOverrideDatabase(String connectionName) {
    String url = null;
    if (StringUtils.equals("grouper", connectionName)) {
      url = GrouperHibernateConfig.retrieveConfig().propertyValueString("hibernate.connection.url");
    } else {
      url = GrouperLoaderConfig.retrieveConfig().propertyValueString("db." + connectionName + ".url");
    }
    if (isPostgres(url)) {
      return "postgres";
    }
    if (isOracle(url)) {
      return "oracle";
    }
    if (isMysql(url)) {
      return "mysql";
    }
    throw new RuntimeException("Not expecting database type, should be oracle, mysql, or postgres! '" + 
        url + "'");
  }

  /**
   * <pre>
   * File name must be objectName.V#.dbname.sql
   * e.g. Grouper.5.oracle10.sql
   * 
   * The dbname must be a valid ddlutils dbname:
   * axion, cloudscape, db2, db2v8, derby, firebird, interbase, maxdb, mckoi, 
   * mssql, mysql, mysql5, oracle, oracle10, oracle9, postgresql, sapdb, sybase, sybasease15
   *
   * Also the following catchalls are acceptable: oracleall, mysqlall, db2all, sybaseall
   * </pre>
   * @param dbObjectVersion e.g. Grouper or GrouperLoader
   * @param dbname e.g. oracle10 or mysql5
   * @return the script or blank if it is not found
   */
  public static String findScriptOverride(DdlVersionable dbObjectVersion, String dbname) {
    String objectName = dbObjectVersion.getObjectName();
    int version = dbObjectVersion.getVersion();
    //lets see if there is a specific one:
    String script = findScriptOverride(objectName, version, dbname);
    if (StringUtils.isBlank(script)) {
      //now see if there is a general one...
      String generalName = null;
      //this is not an exact science...  but here is the algorithm
      if (dbname.startsWith("oracle")) {
        generalName = "oracleall";
      } else if (dbname.startsWith("mysql")) {
        generalName = "mysqlall";
      } else if (dbname.startsWith("db2")) {
        generalName = "db2all";
      } else if (dbname.startsWith("sybase")) {
        generalName = "sybaseall";
      }
      if (StringUtils.isNotBlank(generalName)) {
        script = findScriptOverride(objectName, version, generalName);
      }
    }
    return script;
  }

  /**
   * <pre>
   * get an override file (exact, dont look for the all ones like oracleall)
   * File name must be objectName.V#.dbname.sql
   * e.g. Grouper.5.oracle10.sql
   * 
   * </pre>
   * @param objectName
   * @param version
   * @param dbNameExact
   * @return the script or null if none found
   */
  public static String findScriptOverride(String objectName, int version, String dbNameExact) {
    String resourceName = "/ddl/" + objectName + "." + version + "." + dbNameExact + ".sql";
    String script = null;
    script = GrouperUtil.readResourceIntoString(resourceName, true);
    return script;
  }
  
  /**
   * find a version from an enum version int
   * @param ddlVersion
   * @return the version
   */
  public static int versionIntFromEnum(Enum ddlVersion) {
    String name = ddlVersion.name();
    if (!name.startsWith("V")) {
      throw new RuntimeException("Version enums must start with V: " + name);
    }
    String version = name.substring(1);
    return GrouperUtil.intValue(version);

  }
  
  
  /**
   * find the object name from the db object version
   * @param dbObjectVersion
   * @return the object name
   */
  public static String objectName(Enum dbObjectVersion) {
    String className = dbObjectVersion.getDeclaringClass().getSimpleName();
    
    //now we have GrouperEnum, strip off the Enum part
    if (!className.endsWith("Ddl")) {
      throw new RuntimeException("Db object version classes MUST end in Ddl! '" + className + "'");
    }
    String objectName = className.substring(0, className.length()-3);
    return objectName;
  }

  /**
   * get a database object of a certain version based on the existing database, and tack on
   * all the enums up to the version we want (if any)
   * @param baseVersion
   * @param oldVersion old version if there is one, null if not
   * @param baseDatabaseVersion
   * @param objectName
   * @param upgradeToVersion eventual upgrade version
   * @param additionalScripts 
   * @param fullScript so far
   * @param platform 
   * @param connection 
   * @param schema 
   * @param sqlBuilder 
   */
  public static void upgradeDatabaseVersion(Database baseVersion, Database oldVersion, int baseDatabaseVersion, 
      String objectName, int upgradeToVersion, StringBuilder additionalScripts, 
      StringBuilder fullScript, Platform platform, Connection connection, String schema, SqlBuilder sqlBuilder) {
    upgradeDatabaseVersion(baseVersion, oldVersion, baseDatabaseVersion, 
        objectName, upgradeToVersion, additionalScripts, 
        fullScript, platform, connection, schema, sqlBuilder, null);
  }

  /**
   * get a database object of a certain version based on the existing database, and tack on
   * all the enums up to the version we want (if any)
   * @param baseVersion
   * @param oldVersion old version if there is one, null if not
   * @param baseDatabaseVersion
   * @param objectName
   * @param upgradeToVersion eventual upgrade version
   * @param additionalScripts 
   * @param fullScript so far
   * @param platform 
   * @param connection 
   * @param schema 
   * @param sqlBuilder 
   */
  public static void upgradeDatabaseVersion(Database baseVersion, Database oldVersion, int baseDatabaseVersion, 
      String objectName, int upgradeToVersion, StringBuilder additionalScripts, 
      StringBuilder fullScript, Platform platform, Connection connection, String schema, 
      SqlBuilder sqlBuilder, GrouperDdlCompareResult grouperDdlCompareResult) {

    if (baseDatabaseVersion == upgradeToVersion) {
      return;
    }
    //loop up to the version we need
    for (int version = baseDatabaseVersion+1; version<=upgradeToVersion; version++) {
      //get the enum
      DdlVersionable ddlVersionable = retieveVersion(objectName, version);
      //do an incremental update
      DdlVersionBean ddlVersionBean = new DdlVersionBean(objectName, platform, connection, schema, sqlBuilder, oldVersion, baseVersion, additionalScripts, 
          version == upgradeToVersion, upgradeToVersion, fullScript, baseDatabaseVersion);
      ddlVersionBean.setGrouperDdlCompareResult(grouperDdlCompareResult);

      ddlVersionBeanThreadLocalAssign(ddlVersionBean);
      try {
        ddlVersionable.updateVersionFromPrevious(baseVersion, ddlVersionBean);
      } finally {
        ddlVersionBeanThreadLocalClear();
      }
    }
  }
  
  /**
   * find or create table
   * @param database
   * @param tableName
   * @return the table
   */
  public static Table ddlutilsFindOrCreateTable(Database database, String tableName) {
    Table table = database.findTable(tableName);
    if (table == null) {
      table = new Table();
      table.setName(tableName);
      database.addTable(table);
    }
    return table;
  }

  static Boolean autoDdl2_5orAbove = null;
  
  public static boolean autoDdl2_5orAbove() {
    if (autoDdl2_5orAbove == null) {
      String autoDdlUpToVersion = GrouperHibernateConfig.retrieveConfig().propertyValueString("registry.auto.ddl.upToVersion");
      if (StringUtils.isBlank(autoDdlUpToVersion)) {
        
        if (!GrouperHibernateConfig.retrieveConfig().propertyValueBoolean("registry.auto.ddl.dontRemindMeAboutUpToVersion", false)) {
          LOG.error("You should set grouper.hibernate.properties registry.auto.ddl.upToVersion to the recommended value "
              + "of at least 2.5.* (whatever minor version you are on)     You can set registry.auto.ddl.dontRemindMeAboutUpToVersion "
              + "to true to stop seeing this message");
        }
        
        autoDdl2_5orAbove = false;
      } else {
        if (autoDdlUpToVersion.endsWith(".*.*")) {
          autoDdlUpToVersion = StringUtils.replace(autoDdlUpToVersion, ".*.*", ".0.0");
        }
        if (autoDdlUpToVersion.endsWith(".*")) {
          autoDdlUpToVersion = StringUtils.replace(autoDdlUpToVersion, ".*", ".0");
        }
        GrouperVersion configVersion = new GrouperVersion(autoDdlUpToVersion);
        autoDdl2_5orAbove = configVersion.greaterOrEqualToArg("2.5.0");
      }
    }
    return autoDdl2_5orAbove;
  }
  
  public static boolean autoDdlFor(GrouperVersion grouperVersion) {
    
    String autoDdlUpToVersionString = GrouperHibernateConfig.retrieveConfig().propertyValueString("registry.auto.ddl.upToVersion");
    if (StringUtils.isBlank(autoDdlUpToVersionString)) {
      return false;
    }
    if (autoDdlUpToVersionString.endsWith(".*.*")) {
      autoDdlUpToVersionString = StringUtils.replace(autoDdlUpToVersionString, ".*.*", ".9999.9999");
    }
    if (autoDdlUpToVersionString.endsWith(".*")) {
      autoDdlUpToVersionString = StringUtils.replace(autoDdlUpToVersionString, ".*", ".9999");
    }
    GrouperVersion autoDdlUpToVersion = new GrouperVersion(autoDdlUpToVersionString);
    return autoDdlUpToVersion.greaterOrEqualToArg(grouperVersion);
    
  }
  
  /**
   * add an index on a table.  drop a misnamed or a misuniqued index which is existing
   * @param database
   * @param tableName
   * @param indexName 
   * @param unique
   * @param columnNames
   * @return the index which is the new one, or existing one if it already exists, or null if a custom index
   */
  public static Index ddlutilsFindOrCreateIndex(Database database,  
      String tableName, String indexName, 
      boolean unique, String... columnNames) {
    return ddlutilsFindOrCreateIndex(database, GrouperDdlUtils.ddlVersionBeanThreadLocal(), tableName, indexName, null, unique, columnNames);
  }

  private static Pattern columnNameWithMaxLengthPattern = Pattern.compile("^([^(]+)\\(([^)]+)\\)$");
  
  /**
   * <pre>
   * input: col1, col2, col3(40), col4
   * output:
   * object[]
   *   string[]: col1, col2, col3, col4
   *   integer[]: null, null, 40, null
   * </pre>
   * return the string array of column names and the Integer[] of max lengths
   * @param columnNamesWithMaxLength
   * @return the array of arrays
   */
  public static Object[] columnNamesWithoutMaxLength(String[] columnNamesWithMaxLength) {
    
    final int inputLength = GrouperUtil.length(columnNamesWithMaxLength);
    
    if (inputLength == 0) {
      return null;
    }
    
    Object[] result = new Object[2];
    final String[] columnNames = new String[inputLength];
    result[0] = columnNames;
    final Integer[] columnSizes = new Integer[inputLength];
    result[1] = columnSizes;
    
    for (int i=0;i<inputLength;i++) {
      String columnNameWithMaxLength = columnNamesWithMaxLength[i];
      Matcher matcher = columnNameWithMaxLengthPattern.matcher(columnNameWithMaxLength);
      if (matcher.matches()) {
        String columnName = GrouperUtil.trim(matcher.group(1));
        columnNames[i] = columnName;
        Integer size = GrouperUtil.intObjectValue(GrouperUtil.trim(matcher.group(2)), false);
        columnSizes[i] = size;
        
      } else {
        columnNames[i] = columnNameWithMaxLength;
      }
    }
    return result;
    
  }

  /**
   * see if an index has a column, if index isnt there its an exception
   * @param tableName
   * @param indexName
   * @param columnName
   * @return true or false
   */
  public static boolean assertIndexHasColumn(String tableName, String indexName, String columnName) {

    Database database = GrouperDdlUtils.retrieveGrouperDatabaseModel();

    Table membersTable = GrouperDdlUtils.ddlutilsFindTable(database, tableName, true);

    Index index = GrouperDdlUtils.ddlutilsFindIndex(database, membersTable.getName(), indexName);

    if (index == null) {
      throw new NullPointerException("Cant find index '" + indexName + "' on table: '" + tableName + "'");
    }

    for (IndexColumn indexColumn : index.getColumns()) {
      if (StringUtils.equalsIgnoreCase(columnName, indexColumn.getName())) {
        return true;
      }
    }
    return false;
  }
  
  /**
   * see if an index has a column, if index isnt there its an exception
   * @param tableName
   * @param indexName
   * @param columnName
   * @return true or false
   */
  public static boolean assertIndexExists(String tableName, String indexName) {

    Database database = GrouperDdlUtils.retrieveGrouperDatabaseModel();

    Table membersTable = GrouperDdlUtils.ddlutilsFindTable(database, tableName, false);

    if (membersTable == null) {
      return false;
    }

    Index index = GrouperDdlUtils.ddlutilsFindIndex(database, membersTable.getName(), indexName);

    if (index == null) {
      return false;
    }

    return true;
  }
  
  public static String catalogName(Connection connection) {
    if (isMysql()) {
      try {        
        return connection.getCatalog();
      } catch (Exception e) {
        throw new RuntimeException(e);
      }
    }
    return null;
  }
  
  /**
   * see if an foreign key with the given name exists
   * @param tableName
   * @param foreignKey
   * @return true or false
   */
  public static boolean assertForeignKeyExists(String tableName, String foreignKeyName) {

    Database database = GrouperDdlUtils.retrieveGrouperDatabaseModel();

    Table membersTable = GrouperDdlUtils.ddlutilsFindTable(database, tableName, false);

    if (membersTable == null) {
      return false;
    }

    ForeignKey foreignKey = GrouperDdlUtils.ddlutilsForeignKeyExists(database, membersTable.getName(), foreignKeyName);

    if (foreignKey == null) {
      return false;
    }

    return true;
  }
  
  /**
   * See if table has a primary key
   * @param tableName
   * @return true or false
   */
  public static boolean assertPrimaryKeyExists(String tableName) {

    Database database = GrouperDdlUtils.retrieveGrouperDatabaseModel();

    Table table = GrouperDdlUtils.ddlutilsFindTable(database, tableName, false);

    if (table == null) {
      return false;
    }

    return table.hasPrimaryKey();
  }
  
  /**
   * add an index on a table.  drop a misnamed or a misuniqued index which is existing
   * @param database
   * @param ddlVersionBean can be null unless custom script
   * @param tableName
   * @param indexName 
   * @param customScript use this script to create the index, not ddlutils
   * @param unique
   * @param columnNames or column names with max length
   * @return the index which is the new one, or existing one if it already exists, or null if a custom index
   */
  public static Index ddlutilsFindIndex(Database database,
      String tableName, String indexName) {

    Table table = GrouperDdlUtils.ddlutilsFindTable(database,tableName, true);

    //at this point, there should not be one of the same name in there
    for (Index existingIndex : table.getIndices()) {
      //if same name but not same, then get rid of it
      if (StringUtils.equalsIgnoreCase(existingIndex.getName(), indexName)) {
        return existingIndex;
      }
    }
    return null;
  }
  
  
  public static ForeignKey ddlutilsForeignKeyExists(Database database,
      String tableName, String foreignKey) {

    Table table = GrouperDdlUtils.ddlutilsFindTable(database,tableName, true);

    //at this point, there should not be one of the same name in there
    for (ForeignKey fk : table.getForeignKeys()) {
      //if same name but not same, then get rid of it
      if (StringUtils.equalsIgnoreCase(fk.getName(), foreignKey)) {
        return fk;
      }
    }
    return null;
  }
  
  
  /**
   * add an index on a table.  drop a misnamed or a misuniqued index which is existing
   * @param database
   * @param ddlVersionBean can be null unless custom script
   * @param tableName
   * @param indexName 
   * @param customScript use this script to create the index, not ddlutils
   * @param unique
   * @param columnNames or column names with max length
   * @return the index which is the new one, or existing one if it already exists, or null if a custom index
   */
  public static Index ddlutilsFindOrCreateIndex(Database database, DdlVersionBean ddlVersionBean, 
      String tableName, String indexName, String customScript,
      boolean unique, String... columnNames) {
    Table table = GrouperDdlUtils.ddlutilsFindTable(database,tableName, true);

    Object[] columnsAndSizes = columnNamesWithoutMaxLength(columnNames);
    String[] columnNamesWithoutMaxlength = (String[])columnsAndSizes[0];
    Integer[] maxlength = (Integer[])columnsAndSizes[1];
    
    //search for the index
    OUTERLOOP:
    for (Index existingIndex : table.getIndices()) {

      if (existingIndex.getColumnCount() == columnNames.length) {
        
        //no need to check if unique.  you dont want two of the same index, one unique, the other not
        //look through existing columns (order is important)
        //see if this is not a match
        for (int i=0;i<columnNames.length;i++) {
          if (!StringUtils.equalsIgnoreCase(existingIndex.getColumn(i).getName(), columnNamesWithoutMaxlength[i])) {
            
            continue OUTERLOOP;
          }
        }
        
        //if we made it this far, it is the same index!
        
        //if exactly the same, leave it be (dont rename if already there)
        if (unique == existingIndex.isUnique()) {
          return existingIndex;
        }
        
        table.removeIndex(existingIndex);
      }
    }
    
    //at this point, there should not be one of the same name in there
    for (Index existingIndex : table.getIndices()) {
      //if same name but not same, then get rid of it
      if (StringUtils.equalsIgnoreCase(existingIndex.getName(), indexName)) {
        table.removeIndex(existingIndex);
      }
    }
    
    if (!StringUtils.isBlank(customScript)) {
      //this better be there
      ddlVersionBean.appendAdditionalScriptUnique(customScript);
      return null;
    }
    
    // see if we have one with custom col lengths
    boolean customColumnLengths = false;
    for (int i=0;i<maxlength.length;i++) {
      if (maxlength[i] != null) {
        customColumnLengths = true;
      }
    }

    if (ddlVersionBean.isSmallIndexes() && customColumnLengths) {
//      "\nCREATE unique INDEX group_name_idx " +
//          "ON grouper_groups (name(255));\n" :
      
      StringBuilder indexScript = new StringBuilder();
      indexScript.append("\nCREATE " + (unique ? "unique " : "") + "INDEX " + indexName + " " +
          "ON " + tableName + " (");
      for (int i=0; i<columnNames.length;i++) {
        if (i!=0) {
          indexScript.append(", ");
        }
        indexScript.append(columnNamesWithoutMaxlength[i]);
        if (maxlength[i] != null) {
          // name(255)
          indexScript.append("(").append(maxlength[i]).append(")");
        }
      }
      
      indexScript.append(");\n");
      
      //this better be there
      ddlVersionBean.appendAdditionalScriptUnique(indexScript.toString());
      return null;
    }
    
    //add this index with ddl utils
    Index index = unique ? new UniqueIndex() : new NonUniqueIndex();
    index.setName(indexName);

    for (String columnName : columnNamesWithoutMaxlength) {
      
      Column column = GrouperDdlUtils.ddlutilsFindColumn(table, columnName, true);
      IndexColumn nameColumn = new IndexColumn(column);
      index.addColumn(nameColumn);
      
    }
    
    table.addIndex(index);
    return index;
  }

  /**
   * Add a unique CONSTRAINT (not a unique index) on a table in the expected model.
   *
   * Unlike a unique index, a unique constraint can be referenced by a foreign key
   * on databases (Oracle, PostgreSQL) that require the parent key to be a
   * constraint rather than a bare unique index. The database-compare emits this as
   * <code>ALTER TABLE ... ADD CONSTRAINT name UNIQUE (cols)</code> and reads it
   * back from the catalog so it stays idempotent.
   *
   * Migration note: when converting an existing unique index to a unique
   * constraint, stop declaring the unique index (remove the corresponding
   * ddlutilsFindOrCreateIndex call) and declare this constraint instead. On a
   * database that still has the old unique index, the compare will drop the index
   * and add the constraint.
   *
   * Unique constraints are modeled for ORACLE ONLY. Oracle is the only one of our
   * databases that requires a foreign key's referenced columns to be backed by a
   * unique/PK CONSTRAINT (a bare unique index gives ORA-02270); PostgreSQL and
   * MySQL accept a foreign key against the unique INDEX that these tables already
   * have, and MySQL cannot even represent a constraint apart from an index. So on
   * any non-Oracle database this method is a no-op (returns null) and the table's
   * existing unique index continues to provide the uniqueness; on Oracle it adds
   * the constraint, which reuses the existing same-column unique index.
   *
   * The usingIndexName pins the constraint to an existing, separately-named unique
   * index via an Oracle "ADD CONSTRAINT ... UNIQUE (cols) USING INDEX name" clause,
   * so the constraint reuses that index rather than relying on Oracle's column-match
   * auto-reuse. Pass the same index name that ddlutilsFindOrCreateIndex declared for
   * these columns. The index must be created before the constraint (the compare and
   * the createTable path both emit indices before constraints).
   *
   * @param database the database model
   * @param tableName the table to add the unique constraint to
   * @param uniqueConstraintName the name of the unique constraint
   * @param usingIndexName the name of the existing unique index to back this
   *   constraint (USING INDEX), or null to let Oracle pick/create one
   * @param columnNames the columns making up the unique constraint, in order
   * @return the unique constraint (new or existing) on Oracle; null on every other
   *   database (no constraint is modeled there)
   */
  public static UniqueConstraint ddlutilsFindOrCreateUniqueConstraint(Database database,
      String tableName, String uniqueConstraintName, String usingIndexName, String... columnNames) {

    //unique constraints are modeled for Oracle only (see javadoc); elsewhere the unique index suffices
    if (!GrouperDdlUtils.isOracle()) {
      return null;
    }

    Table table = GrouperDdlUtils.ddlutilsFindTable(database, tableName, true);

    //search for an existing unique constraint with the same columns (order matters)
    OUTERLOOP:
    for (UniqueConstraint existingUniqueConstraint : table.getUniqueConstraints()) {

      if (existingUniqueConstraint.getColumnCount() == columnNames.length) {

        for (int i = 0; i < columnNames.length; i++) {
          if (!StringUtils.equalsIgnoreCase(existingUniqueConstraint.getColumn(i).getName(), columnNames[i])) {
            continue OUTERLOOP;
          }
        }

        //same columns, leave it be (dont rename if already there)
        return existingUniqueConstraint;
      }
    }

    //at this point, drop any constraint with the same name but different columns
    for (UniqueConstraint existingUniqueConstraint : table.getUniqueConstraints()) {
      if (StringUtils.equalsIgnoreCase(existingUniqueConstraint.getName(), uniqueConstraintName)) {
        table.removeUniqueConstraint(existingUniqueConstraint);
      }
    }

    //add the unique constraint to the model with ddl utils
    UniqueConstraint uniqueConstraint = new UniqueConstraint();
    uniqueConstraint.setName(uniqueConstraintName);
    uniqueConstraint.setUsingIndexName(usingIndexName);

    for (String columnName : columnNames) {
      Column column = GrouperDdlUtils.ddlutilsFindColumn(table, columnName, true);
      IndexColumn indexColumn = new IndexColumn(column);
      uniqueConstraint.addColumn(indexColumn);
    }

    table.addUniqueConstraint(uniqueConstraint);
    return uniqueConstraint;
  }

  /**
   * add a foreign key on a table.  drop a misnamed foreign key which is existing
   * @param database
   * @param tableName
   * @param foreignKeyName
   * @param foreignTableName 
   * @param localColumnName
   * @param foreignColumnName 
   * @return the foreign key which is the new one, or existing one if it already exists
   */
  public static ForeignKey ddlutilsFindOrCreateForeignKey(Database database, String tableName, String foreignKeyName, 
      String foreignTableName, String localColumnName, String foreignColumnName) {
    return ddlutilsFindOrCreateForeignKey(database, tableName, foreignKeyName, foreignTableName, 
        GrouperUtil.toList(localColumnName), GrouperUtil.toList(foreignColumnName));
  }

  /**
   * add a foreign key on a table.  drop a misnamed foreign key which is existing
   * @param database
   * @param tableName
   * @param foreignKeyName 
   * @param foreignTableName 
   * @param localColumnNames 
   * @param foreignColumnNames 
   * @return the foreign key which is the new one, or existing one if it already exists
   */
  public static ForeignKey ddlutilsFindOrCreateForeignKey(Database database, String tableName, String foreignKeyName, 
      String foreignTableName, List<String> localColumnNames, List<String> foreignColumnNames) {
    
    //validate inputs
    if (localColumnNames.size() != foreignColumnNames.size()) {
      throw new RuntimeException("Local col size must equal foreign col size: " 
          + localColumnNames.size() + " != " + foreignColumnNames.size());
    }
    
    Table table = GrouperDdlUtils.ddlutilsFindTable(database,tableName, true);
    Table foreignTable = GrouperDdlUtils.ddlutilsFindTable(database,foreignTableName, true);
    
    //search for the foreign key
    OUTERLOOP:
    for (ForeignKey foreignKey : table.getForeignKeys()) {
      if (foreignKey.getReferences().length == localColumnNames.size()) {
        for (int i=0;i<localColumnNames.size();i++) {

          Reference reference = foreignKey.getReferences()[i];
          
          //if this isnt a match
          if (!StringUtils.equalsIgnoreCase(reference.getForeignColumnName(), foreignColumnNames.get(i))
              || !StringUtils.equalsIgnoreCase(reference.getLocalColumnName(), localColumnNames.get(i))) {
            continue OUTERLOOP;
          }
        }
        
        //if we made it this far, it is the same foreign key!
        
        //if exactly the same, leave it be
        if (StringUtils.equalsIgnoreCase(foreignKeyName, foreignKey.getName())) {
          return foreignKey;
        }
        
        table.removeForeignKey(foreignKey);
      }
    }
    
    ForeignKey foreignKey = new ForeignKey(foreignKeyName);
    foreignKey.setForeignTableName(foreignTableName);
    
    for (int i=0;i<localColumnNames.size();i++) {
      
      Column localColumn = GrouperDdlUtils.ddlutilsFindColumn(table, localColumnNames.get(i), true);
      Column foreignColumn = GrouperDdlUtils.ddlutilsFindColumn(foreignTable, foreignColumnNames.get(i), true);
      
      Reference reference = new Reference(localColumn, foreignColumn);
      
      foreignKey.addReference(reference);
    }
    
    table.addForeignKey(foreignKey);
    return foreignKey;
  }
  
  /**
   * drop all foreign keys from a ddlutils database object
   * @param database
   */
  public static void dropAllForeignKeys(Database database) {
    for (Table table : GrouperUtil.nonNull(database.getTables(), Table.class)) {
      for (ForeignKey foreignKey : GrouperUtil.nonNull(table.getForeignKeys(), ForeignKey.class)) {
        table.removeForeignKey(foreignKey);
      }
    }
  }
  
  /**
   * find table, if not exist, throw exception
   * @param database
   * @param tableName
   * @param exceptionOnNotFound 
   * @return the table
   */
  public static Table ddlutilsFindTable(Database database, String tableName, boolean exceptionOnNotFound) {
    Table table = database.findTable(tableName);
    if (table == null && exceptionOnNotFound) {
      throw new RuntimeException("Cant find table: '" + tableName 
          + "', perhaps you need to rollback your ddl version in the DB and sync up");
    }
    return table;
  }
  
  /**
   * find table, if not exist, throw exception
   * @param database
   * @param tableName
   * @param columnName 
   * @param exceptionIfNotFound 
   * @return the table
   */
  public static Column ddlutilsFindColumn(Database database, String tableName, 
      String columnName, boolean exceptionIfNotFound) {
    
    Table table = database.findTable(tableName);
    if (table == null) {
      if (exceptionIfNotFound) {
        throw new RuntimeException("Cant find table: '" + tableName 
            + "', perhaps you need to rollback your ddl version in the DB and sync up");
      }
      return null;
    }
    Column column = table.findColumn(columnName);
    if (column == null) {
      if (exceptionIfNotFound) {
        throw new RuntimeException("Cant find column '" + columnName + "' in table '" + tableName + "'," +
            " perhaps you need to rollback your ddl version in the DB and sync up");
      }
      return null;
    }
    return column;
  }

  /**
   * find column, if not exist, throw exception
   * @param table table to get column from
   * @param columnName column name of column (case insensitive)
   * @param exceptionOnNotFound 
   * @return the column
   */
  public static Column ddlutilsFindColumn(Table table, String columnName, boolean exceptionOnNotFound) {
    Column[] columns = table.getColumns();
    
    for (Column column : GrouperUtil.nonNull(columns, Column.class)) {
      
      if (StringUtils.equalsIgnoreCase(columnName, column.getName())) {
        return column;
      }
    }
    if (exceptionOnNotFound) {
      throw new RuntimeException("Cant find table: '" + table.getName() 
          + "' columns: '" + columnName + "', perhaps you need to rollback your ddl version in the DB and sync up");
    }
    return null;
  }
  
  /**
   * find or create column with various properties
   * @param table 
   * @param columnName 
   * @param typeCode from java.sql.Types
   * @param size string, can be a simple int, or comma separated, see ddlutils docs
   * @param primaryKey this should only be true for new tables
   * @param required this should probably only be true for new tables (since ddlutils will copy to temp table)
   * @return the column
   */
  public static Column ddlutilsFindOrCreateColumn(Table table, String columnName, 
      int typeCode, String size, boolean primaryKey, boolean required) {
    return ddlutilsFindOrCreateColumn(table, columnName, 
        typeCode, size, primaryKey, required, null);
  }
  
  /**
   * find or create column with various properties
   * @param table 
   * @param columnName 
   * @param typeCode from java.sql.Types
   * @param size string, can be a simple int, or comma separated, see ddlutils docs
   * @param primaryKey this should only be true for new tables
   * @param required this should probably only be true for new tables (since ddlutils will copy to temp table)
   * @param defaultValue is null for none, or something for default value
   * @return the column
   */
  public static Column ddlutilsFindOrCreateColumn(Table table, String columnName, 
      int typeCode, String size, boolean primaryKey, boolean required, String defaultValue) {

    Column column = table.findColumn(columnName);
    
    if (column == null) {
      column = new Column();
      column.setName(columnName);
      //just add to end of columns
      table.addColumn(column);
      
      //eave this stuff in here so it doesnt mess up existing columns and drop/create tables
      column.setRequired(required);
      column.setTypeCode(typeCode);
      if (!StringUtils.equals(size, column.getSize())) {
        column.setSize(size);
      }
      if (defaultValue != null) {
        column.setDefaultValue(defaultValue);
      }
    }

    column.setPrimaryKey(primaryKey);

    return column;
  }
  
  /**
   * find or create column with various properties
   * @param table 
   * @param columnName 
   * @param typeCode from java.sql.Types
   * @param size string, can be a simple int, or comma separated, see ddlutils docs
   * @param primaryKey this should only be true for new tables
   * @param required this should probably only be true for new tables (since ddlutils will copy to temp table)
   * @return the column
   */
  public static Column ddlutilsFixSizeColumn(Table table, String columnName, 
      int typeCode, String size, boolean primaryKey, boolean required) {
    return ddlutilsFixSizeColumn(table, columnName, typeCode, size, primaryKey, required, null);
  }
  
  /**
   * find or create column with various properties
   * @param table 
   * @param columnName 
   * @param typeCode from java.sql.Types
   * @param size string, can be a simple int, or comma separated, see ddlutils docs
   * @param primaryKey this should only be true for new tables
   * @param required this should probably only be true for new tables (since ddlutils will copy to temp table)
   * @param defaultValue is null for none, or something for default value
   * @return the column
   */
  public static Column ddlutilsFixSizeColumn(Table table, String columnName, 
      int typeCode, String size, boolean primaryKey, boolean required, String defaultValue) {

    Column column = table.findColumn(columnName);
    
    if (column == null) {
      column = new Column();
      column.setName(columnName);
      //just add to end of columns
      table.addColumn(column);
      column.setRequired(required);
    }
    
    column.setTypeCode(typeCode);
    if (!StringUtils.equals(size, column.getSize())) {
      column.setSize(size);
    }
    if (defaultValue != null) {
      column.setDefaultValue(defaultValue);
    }

    column.setPrimaryKey(primaryKey);

    return column;
  }
  
  /**
   * find and drop a column if it is there.   If table not there, thats ok
   * also drop all related indexes
   * @param database
   * @param tableName
   * @param ddlVersionBean 
   * @param columnName 
   */
  public static void ddlutilsDropColumn(Database database, String tableName, String columnName, DdlVersionBean ddlVersionBean) {
    Table table = database.findTable(tableName);
    if (table != null) {
      ddlutilsDropColumn(table, columnName, ddlVersionBean);
    }
  }

  /**
   * find and drop a table if it is there
   * @param ddlVersionBean 
   * @param tableName
   * @param falseIfDropBeforeCreate 
   */
  public static void ddlutilsDropTable(DdlVersionBean ddlVersionBean, String tableName, boolean falseIfDropBeforeCreate) {
    if (GrouperDdlUtils.assertTablesThere(ddlVersionBean, false, false, tableName, falseIfDropBeforeCreate)) {
      if (ddlVersionBean.isOracle()) {
        ddlVersionBean.appendAdditionalScriptUnique("\ndrop table " + tableName + " cascade constraints;\n");
      } else {
        //this is tested for postgres or mysql, and might work with other db's, who knows
        ddlVersionBean.appendAdditionalScriptUnique("\ndrop table " + tableName + " cascade;\n");
      }
    }
  }

  /**
   * find and drop a column if it is there
   * also drop all related indexes
   * @param table 
   * @param columnName 
   * @param ddlVersionBean 
   */
  public static void ddlutilsDropColumn(Table table, String columnName, DdlVersionBean ddlVersionBean) {
    ddlutilsDropIndexes(table, columnName);
    
    Column column = table.findColumn(columnName);
    
    if (column != null) {
      table.removeColumn(column);
      
      //if we dont move this column to the end of the old table, then ddlutils will think we are moving it
      Database oldDatabase = ddlVersionBean.getOldDatabase();
      Table oldTable = oldDatabase == null ? null : oldDatabase.findTable(table.getName());
      Column oldColumn = oldTable == null ? null : oldTable.findColumn(columnName);
      if (oldColumn != null) {
        //move to end
        oldTable.removeColumn(oldColumn);
        oldTable.addColumn(oldColumn);
      }
    }

  }
  
  /**
   * drop all indexes by column name (e.g. if removing column)
   * @param table 
   * @param columnName 
   */
  public static void ddlutilsDropIndexes(Table table, String columnName) {
    if (table == null) {
      return;
    }
    for (Index index: table.getIndices()) {
      for (IndexColumn indexColumn : index.getColumns()) {
        if (StringUtils.equalsIgnoreCase(columnName, indexColumn.getName())) {
          table.removeIndex(index);
          break;
        }
      }
    }
  }
  
  /**
   * see if tables are there (at least the grouper groups one)
   * @param ddlVersionBean 
   * @param expectRecords 
   * @param expectTrue pritn exception if expecting true
   * @return true if expect records, and records there.  false if records not there.  exception
   * if exception is thrown and expect true.false if exception and not expect true
   */
  public static boolean assertTablesThere(DdlVersionBean ddlVersionBean, boolean expectRecords, boolean expectTrue) {
    return assertTablesThere(ddlVersionBean, expectRecords, expectTrue, "grouper_stems", false);
  }

  /**
   * see if tables are there (at least the grouper groups one)
   * @param ddlVersionBean
   * @param expectRecords 
   * @param expectTrue pritn exception if expecting true
   * @param tableName 
   * @param falseIfDropBeforeCreate 
   * @return true if expect records, and records there.  false if records not there.  exception
   * if exception is thrown and expect true.false if exception and not expect true
   */
  public static boolean assertTablesThere(final DdlVersionBean ddlVersionBean, boolean expectRecords, boolean expectTrue, final String tableName, boolean falseIfDropBeforeCreate) {
    
    if (falseIfDropBeforeCreate && isDropBeforeCreate) {
      if (expectTrue) {
        throw new RuntimeException("isDropBeforeCreate set to true");
      }
      
      return false;
    }
    
    try {
      //first, see if tables are there
      int count = -1;
      
      if (expectRecords || GrouperConfig.retrieveConfig().propertyValueBoolean("grouperDdl.legacySeeIfTableExists", false) || ddlVersionBean == null) {
        
        count = HibernateSession.bySqlStatic().select(int.class, 
            "select count(*) from " + tableName);
        
      } else {
        
        Boolean result = (Boolean)HibernateSession.callbackHibernateSession(
            GrouperTransactionType.READ_WRITE_OR_USE_EXISTING, AuditControl.WILL_NOT_AUDIT, new HibernateHandler() {

          public Object callback(HibernateHandlerBean hibernateHandlerBean)
              throws GrouperDAOException {
            
            HibernateSession hibernateSession = hibernateHandlerBean.getHibernateSession();
            ResultSet rs1 = null;
            ResultSet rs2 = null;
            ResultSet rs3 = null;
            try {
              
              Connection connection = ((SessionImpl)hibernateSession.getSession()).connection();

              rs1 = connection.getMetaData().getTables(connection.getCatalog(), ddlVersionBean.getPlatform().getModelReader().getDefaultSchemaPattern(), tableName, null);
              if (rs1.next()) {
                return true;
              }
              
              rs2 = connection.getMetaData().getTables(connection.getCatalog(), ddlVersionBean.getPlatform().getModelReader().getDefaultSchemaPattern(), tableName.toUpperCase(), null);
              if (rs2.next()) {
                return true;
              }
              
              rs3 = connection.getMetaData().getTables(connection.getCatalog(), ddlVersionBean.getPlatform().getModelReader().getDefaultSchemaPattern(), tableName.toLowerCase(), null);
              if (rs3.next()) {
                return true;
              }
             
              return false;
            } catch (Exception e) {
              throw new RuntimeException(e);
            } finally {
              GrouperUtil.closeQuietly(rs1);
              GrouperUtil.closeQuietly(rs2);
              GrouperUtil.closeQuietly(rs3);
            }
          }
          
        });
        
        if (result) {
          return result;
        }
        
        // Do this check just in case the above didn't work.  If it really doesn't exist, it should be very quick.
        count = HibernateSession.bySqlStatic().select(int.class, 
            "select count(*) from " + tableName + " where 1=0");
        
      }
      if (!expectRecords) {
        return true;
      }
      return count > 0;
    } catch (RuntimeException e) {
      if (expectTrue) {
        throw e;
      }
      return false;
    }
  
  }

  /**
   * see if tables are there (at least the grouper groups one)
   * @param expectTrue what the expected outcome is
   * @param tableName 
   * @param columnName 
   * @return true if everything ok, false if not
   */
  public static boolean assertColumnThere(boolean expectTrue, String tableName, String columnName) {
    try {
      //first, see if column are there
      HibernateSession.bySqlStatic().select(int.class, 
          "select count(*) from " + tableName + " where " + columnName + " is null");
      if (expectTrue) {
        return true;
      }
      return false;
    } catch (RuntimeException e) {
      if (expectTrue) {
        return false;
      }
      return true;
    }
  
  }

  /**
   * see if table is there
   * @param expectTrue throw exception if expecting true and not there or vice versa
   * @param tableName 
   * @param columnName 
   * @return true if everything ok, false if not
   */
  public static boolean assertTableThere(boolean expectTrue, String tableName) {
    try {
      //first, see if column are there
      HibernateSession.bySqlStatic().select(int.class, 
          "select count(*) from " + tableName);
      if (expectTrue) {
        return true;
      }
      return false;
    } catch (RuntimeException e) {
      if (expectTrue) {
        return false;
      }
      return true;
    }
  
  }

  /**
   * see if tables are there (at least the grouper groups one)
   * @param tableName 
   * @return true if everything ok, false if not
   */
  public static boolean tableExists(String tableName) {
    try {
      //first, see if tables are there
      HibernateSession.bySqlStatic().select(int.class, 
          "select count(*) from " + tableName);
      return true;
    } catch (RuntimeException e) {
      return false;
    }
  
  }
  /**
   * find the correct metadata for the DB
   * @param ddlVersionable
   * @return the metadatabean
   */
  public static GrouperDdlUtils.DbMetadataBean findDbMetadataBean(DdlVersionable ddlVersionable) {
    final GrouperDdlUtils.DbMetadataBean dbMetadataBean = new GrouperDdlUtils.DbMetadataBean();

    //convenience to get the url, user, etc of the grouper db, helps get db connection
    GrouperLoaderDb grouperDb = GrouperLoaderConfig.retrieveDbProfile("grouper");
    
    String schema = grouperDb.getUser().toUpperCase();
  
  //    if (true) {
  //      dbMetadataBean.setDefaultTablePattern(ddlVersionable.getDefaultTablePattern());
  //      dbMetadataBean.setSchema(schema);
  //      return dbMetadataBean;
  //    }

    //see if the table is there
    final String[] sampleTablenames = ddlVersionable.getSampleTablenames();
    boolean tableThere = false;
    String sampleTableNameExists = null;
    for (String sampleTableName : sampleTablenames) {
      tableThere = assertTablesThere(null, false, false, sampleTableName, false);
      if (tableThere) {
        sampleTableNameExists = sampleTableName;
        break;
      }
    }
    
    //pattern to get only certain objects (e.g. GROUPERLOADER% )
    String defaultTablePattern = ddlVersionable.getDefaultTablePattern(); 
    
    Platform platform = retrievePlatform(false);
  
    String ddlUtilsSchemaOverride = StringUtils.trimToEmpty(GrouperConfig.retrieveConfig().propertyValueString("ddlutils.schema"));
  
    //in postgres, try public
    String extraSchema = "";
    
    //postgres needs lower I think
    if (platform.getName().toLowerCase().contains("postgre")) {
      schema = schema.toLowerCase();
      defaultTablePattern = defaultTablePattern.toLowerCase();
      extraSchema = "public";
    }
  
    if (platform.getName().toLowerCase().contains("mssql")) {
      extraSchema = "dbo";
    }
  
    if (!tableThere) {
      
      if (!StringUtils.isBlank(ddlUtilsSchemaOverride)) {
        schema = ddlUtilsSchemaOverride;
      } 
      dbMetadataBean.setSchema(schema);
      dbMetadataBean.setDefaultTablePattern(defaultTablePattern);
      
    } else {
      
      //lets do some trial and error to see what the values should be (since case sensitive)
      final Set<String> defaultTablePatterns = GrouperUtil.toSet(defaultTablePattern, defaultTablePattern.toLowerCase(), 
          defaultTablePattern.toUpperCase());
  
      final Set<String> schemas = GrouperUtil.toSet(
          ddlUtilsSchemaOverride, ddlUtilsSchemaOverride.toLowerCase(), ddlUtilsSchemaOverride.toUpperCase(),
          schema, StringUtils.lowerCase(schema), StringUtils.upperCase(schema), 
          extraSchema, StringUtils.lowerCase(extraSchema), StringUtils.lowerCase(extraSchema));
      
      final String sampleTableNameExistsFinal = sampleTableNameExists;
      
      HibernateSession.callbackHibernateSession(
          GrouperTransactionType.READ_WRITE_NEW, AuditControl.WILL_NOT_AUDIT, new HibernateHandler() {
  
        public Object callback(HibernateHandlerBean hibernateHandlerBean)
            throws GrouperDAOException {
          HibernateSession hibernateSession = hibernateHandlerBean.getHibernateSession();
          //try all combinations
          for (String theDefaultTablePattern : defaultTablePatterns) {
            for (String theSchema : schemas) {
              if (StringUtils.isBlank(theDefaultTablePattern) ) {
                continue;
              }
              Connection connection = ((SessionImpl)hibernateSession.getSession()).connection();
              
              DatabaseMetaData databaseMetaData = null;
              ResultSet fkData = null;
  
              try {
                databaseMetaData = connection.getMetaData();
                fkData = databaseMetaData.getTables(null, theSchema, theDefaultTablePattern, null);
                ResultSetMetaData resultSetMetaData = fkData.getMetaData();
                int columnCount = resultSetMetaData.getColumnCount();
                @SuppressWarnings("unused")
                int fk = 0;
                while (fkData.next()) {
                  //System.out.println(fk++ + ": ");
  
                  for (int i = 1; i <= columnCount; i++) {
                    //System.out.println("  " + resultSetMetaData.getColumnName(i) + ": "
                      //  + fkData.getString(i));
                    if (StringUtils.equalsIgnoreCase("TABLE_NAME", resultSetMetaData.getColumnName(i))) {
                      if (StringUtils.equalsIgnoreCase(sampleTableNameExistsFinal, fkData.getString(i))) {
                        //we found it!
                        dbMetadataBean.setSchema(theSchema);
                        dbMetadataBean.setDefaultTablePattern(theDefaultTablePattern);
                        return null;
                      }
                    }
                  }
                }
              } catch (Exception e) {
                throw new RuntimeException("Problem with db connection", e);
              } finally {
                GrouperUtil.closeQuietly(fkData);
                if (hibernateSession.isTransactionActive()) {
                  hibernateSession.rollback(GrouperRollbackType.ROLLBACK_NOW);
                }
              }
            }
          }
          //it never found the connection criteria!
          throw new RuntimeException("The table: '" + sampleTableNameExistsFinal + "' exists, but " +
              "cant find it with DB metadata... is the ddlutils.schema set correctly");
        }
        
      });
    }
    return dbMetadataBean;
    
  }
  
  /**
   * Returns the sql to concatenate these two fields separated by the separator
   * @param field1
   * @param field2
   * @param separator
   * @return sql for concatenation
   */
  public static String sqlConcatenation(String field1, String field2, String separator) {
    if (GrouperDdlUtils.isSQLServer()) {
      return field1 + " + '" + separator + "' + " + field2;
    } else if (GrouperDdlUtils.isMysql()) {
      return "concat(" + field1 + ", '" + separator + "', " + field2 + ")";
    } else {
      // this should work for Oracle, and Postgres
      return field1 + " || '" + separator + "' || " + field2;
    }
  }
  
  /**
   * Returns the sql to concatenate these two fields separated by the separator
   * @param field1
   * @param field2
   * @return sql for concatenation
   */
  public static String sqlConcatenation(String field1, String field2) {
    if (GrouperDdlUtils.isSQLServer()) {
      return field1 + " + " + field2;
    } else if (GrouperDdlUtils.isMysql()) {
      return "concat(" + field1 + "," + field2 + ")";
    } else {
      // this should work for Oracle, and Postgres
      return field1 + " || " + field2;
    }
  }

  /**
   * Get the number of records in a table
   * @param tableName
   * @param exceptionIfTableDoesNotExist
   * @return count
   */
  public static int getTableCount(String tableName, boolean exceptionIfTableDoesNotExist) {
    try {
      return HibernateSession.bySqlStatic().select(int.class, "select count(*) from " + tableName);
    } catch (RuntimeException e) {
      if (exceptionIfTableDoesNotExist) {
        throw e;
      }
      
      return 0;
    }
  }

  /**
   * Checks if the columnName in the given tableName is allowed to be null.
   * @param tableName
   * @param columnName
   * @param queryColumnName
   * @param queryColumnValue
   * @return
   */
  public static boolean isColumnNullable(String tableName, String columnName, String queryColumnName, String queryColumnValue) {
    GrouperLoaderDb grouperDb = GrouperLoaderConfig.retrieveDbProfile("grouper");
    Connection connection = null;
    PreparedStatement preparedStatement = null;
    ResultSet resultSet = null;
    try {
      connection = grouperDb.connection();
      preparedStatement = connection.prepareStatement("select " + columnName + " from " + tableName + " where " + queryColumnName + "= ?");
      preparedStatement.setString(1, queryColumnValue);
      resultSet = preparedStatement.executeQuery();
      ResultSetMetaData metadata = resultSet.getMetaData();
      if (metadata.isNullable(1) == ResultSetMetaData.columnNoNulls) {
        return false;
      }
      
      return true;
    } catch (SQLException e) {
      throw new RuntimeException(e);
    } finally {
      GrouperUtil.closeQuietly(resultSet);
      GrouperUtil.closeQuietly(preparedStatement);
      GrouperUtil.closeQuietly(connection);
    }
  }
  
  /**
   * Checks if the columnName in the given tableName is allowed to be null.
   * @param tableName
   * @param columnName
   * @param queryColumnName
   * @param queryColumnValue
   * @return
   */
  public static boolean isColumnNullable(String tableName, String columnName, String queryColumnName, long queryColumnValue) {
    GrouperLoaderDb grouperDb = GrouperLoaderConfig.retrieveDbProfile("grouper");
    Connection connection = null;
    PreparedStatement preparedStatement = null;
    ResultSet resultSet = null;
    try {
      connection = grouperDb.connection();
      preparedStatement = connection.prepareStatement("select " + columnName + " from " + tableName + " where " + queryColumnName + "= ?");
      preparedStatement.setLong(1, queryColumnValue);
      resultSet = preparedStatement.executeQuery();
      ResultSetMetaData metadata = resultSet.getMetaData();
      if (metadata.isNullable(1) == ResultSetMetaData.columnNoNulls) {
        return false;
      }
      
      return true;
    } catch (SQLException e) {
      throw new RuntimeException(e);
    } finally {
      GrouperUtil.closeQuietly(resultSet);
      GrouperUtil.closeQuietly(preparedStatement);
      GrouperUtil.closeQuietly(connection);
    }
  }
  
  /**
   * Returns the java.sql.Types value for the column
   * -5 is bigint.  93 is timestamp.  2 is numeric (number in Oracle).
   * @param tableName
   * @param columnName
   * @return
   */
  public static int getColumnType(String tableName, String columnName) {
    GrouperLoaderDb grouperDb = GrouperLoaderConfig.retrieveDbProfile("grouper");
    Connection connection = null;
    PreparedStatement preparedStatement = null;
    ResultSet resultSet = null;
    try {
      connection = grouperDb.connection();
      preparedStatement = connection.prepareStatement("select " + columnName + " from " + tableName + " where 1 = 2");
      resultSet = preparedStatement.executeQuery();
      ResultSetMetaData metadata = resultSet.getMetaData();
      return metadata.getColumnType(1);
    } catch (SQLException e) {
      throw new RuntimeException(e);
    } finally {
      GrouperUtil.closeQuietly(resultSet);
      GrouperUtil.closeQuietly(preparedStatement);
      GrouperUtil.closeQuietly(connection);
    }
  }

  /**
   * The sql of a view as the database stores it in its catalog (pg_views on postgres, user_views or all_views on
   * oracle, information_schema.views on mysql), read on every call.  Each database normalizes the text differently
   * (postgres adds AS and reformats, mysql adds backticks and AS, oracle keeps it about as written), so to look
   * for something in it use {@link #retrieveViewDefinitionNormalized(String)}.  Honors ddlutils.schema.
   * Useful for idempotent upgrade tasks that fix a view: only replace it if the old definition is there.
   * @param viewName
   * @return the view sql, or null if the view does not exist
   */
  public static String retrieveViewDefinition(String viewName) {
    String schemaOverride = StringUtils.trimToNull(GrouperConfig.retrieveConfig().propertyValueString("ddlutils.schema"));
    if (isOracle()) {
      // oracle stores unquoted names in upper case.  text is a LONG, which the driver reads as a string
      if (schemaOverride == null) {
        return new GcDbAccess().sql("select text from user_views where view_name = ?")
            .addBindVar(viewName.toUpperCase()).select(String.class);
      }
      return new GcDbAccess().sql("select text from all_views where owner = ? and view_name = ?")
          .addBindVar(schemaOverride.toUpperCase()).addBindVar(viewName.toUpperCase()).select(String.class);
    }
    if (isMysql()) {
      GcDbAccess gcDbAccess = new GcDbAccess();
      String schemaClause = "table_schema = database()";
      if (schemaOverride != null) {
        schemaClause = "lower(table_schema) = ?";
        gcDbAccess.addBindVar(schemaOverride.toLowerCase());
      }
      return gcDbAccess.sql("select view_definition from information_schema.views where " + schemaClause
          + " and lower(table_name) = ?").addBindVar(viewName.toLowerCase()).select(String.class);
    }
    // postgres.  pg_views.definition is the full text, information_schema.views can truncate it
    GcDbAccess gcDbAccess = new GcDbAccess();
    String schemaClause = "schemaname = current_schema()";
    if (schemaOverride != null) {
      schemaClause = "lower(schemaname) = ?";
      gcDbAccess.addBindVar(schemaOverride.toLowerCase());
    }
    return gcDbAccess.sql("select definition from pg_views where " + schemaClause + " and lower(viewname) = ?")
        .addBindVar(viewName.toLowerCase()).select(String.class);
  }

  /**
   * The view sql from {@link #retrieveViewDefinition(String)} normalized so it can be searched the same way on all
   * databases: lower case, double quotes and backticks removed, the AS keyword removed, all whitespace collapsed to
   * one space.  e.g. postgres "gdr.internal_id AS data_row_internal_id" and mysql
   * "`gdr`.`internal_id` AS `data_row_internal_id`" both become "gdr.internal_id data_row_internal_id".
   * Note: mysql also qualifies table names with the schema, so search for column expressions, not "from x".
   * @param viewName
   * @return the normalized sql, or null if the view does not exist
   */
  public static String retrieveViewDefinitionNormalized(String viewName) {
    String definition = retrieveViewDefinition(viewName);
    if (definition == null) {
      return null;
    }
    String normalized = definition.toLowerCase().replace("`", "").replace("\"", "");
    normalized = normalized.replaceAll("\\s+", " ");
    normalized = normalized.replace(" as ", " ");
    return normalized.trim();
  }

  /**
   * Whether a column allows nulls, read from the database catalog on every call (information_schema on
   * postgres and mysql, user_tab_columns on oracle).  Use this in DDL upgrade tasks that alter nullability,
   * not {@link #isColumnNullable(String, String, String, String)}: that reads ResultSetMetaData, and the
   * postgres driver caches column nullability per connection, so after an ALTER ... SET NOT NULL a pooled
   * connection can keep reporting the old value (GRP-7439).
   * @param tableName
   * @param columnName
   * @return true if the column is nullable, false if NOT NULL
   * @throws RuntimeException if the column is not found
   */
  public static boolean isColumnNullableFromCatalog(String tableName, String columnName) {
    // honor the ddlutils.schema override (tables not in the connecting user's default schema)
    String schemaOverride = StringUtils.trimToNull(GrouperConfig.retrieveConfig().propertyValueString("ddlutils.schema"));
    String nullable = null;
    if (isOracle()) {
      // Y or N, oracle stores unquoted names in upper case
      if (schemaOverride == null) {
        nullable = new GcDbAccess().sql("select nullable from user_tab_columns where table_name = ? and column_name = ?")
            .addBindVar(tableName.toUpperCase()).addBindVar(columnName.toUpperCase()).select(String.class);
      } else {
        nullable = new GcDbAccess().sql("select nullable from all_tab_columns where owner = ? and table_name = ? and column_name = ?")
            .addBindVar(schemaOverride.toUpperCase()).addBindVar(tableName.toUpperCase()).addBindVar(columnName.toUpperCase())
            .select(String.class);
      }
    } else {
      // YES or NO
      GcDbAccess gcDbAccess = new GcDbAccess();
      String schemaClause = null;
      if (schemaOverride != null) {
        schemaClause = "lower(table_schema) = ?";
        gcDbAccess.addBindVar(schemaOverride.toLowerCase());
      } else {
        schemaClause = "table_schema = " + (isMysql() ? "database()" : "current_schema()");
      }
      nullable = gcDbAccess.sql("select is_nullable from information_schema.columns where " + schemaClause
          + " and lower(table_name) = ? and lower(column_name) = ?")
          .addBindVar(tableName.toLowerCase()).addBindVar(columnName.toLowerCase()).select(String.class);
    }
    if (StringUtils.isBlank(nullable)) {
      throw new RuntimeException("Cant find column " + tableName + "." + columnName);
    }
    return nullable.toUpperCase().startsWith("Y");
  }

  /**
   * The data type of a column, read from the database catalog (information_schema.columns data_type on postgres
   * and mysql, user_tab_columns / all_tab_columns on oracle).  Honors the ddlutils.schema override.  Use this in DDL
   * upgrade tasks that change a column type, JDBC metadata reports e.g. postgres text as varchar with a
   * driver-dependent size (GRP-7417)
   * @param tableName
   * @param columnName
   * @return the lower case data type e.g. text, character varying, mediumtext, longtext, clob, or null if the
   * column is not found
   */
  public static String columnDataTypeFromCatalog(String tableName, String columnName) {
    String schemaOverride = StringUtils.trimToNull(GrouperConfig.retrieveConfig().propertyValueString("ddlutils.schema"));
    String dataType = null;
    if (isOracle()) {
      // oracle stores unquoted names in upper case
      if (schemaOverride == null) {
        dataType = new GcDbAccess().sql("select data_type from user_tab_columns where table_name = ? and column_name = ?")
            .addBindVar(tableName.toUpperCase()).addBindVar(columnName.toUpperCase()).select(String.class);
      } else {
        dataType = new GcDbAccess().sql("select data_type from all_tab_columns where owner = ? and table_name = ? and column_name = ?")
            .addBindVar(schemaOverride.toUpperCase()).addBindVar(tableName.toUpperCase()).addBindVar(columnName.toUpperCase())
            .select(String.class);
      }
    } else {
      GcDbAccess gcDbAccess = new GcDbAccess();
      String schemaClause = null;
      if (schemaOverride != null) {
        schemaClause = "lower(table_schema) = ?";
        gcDbAccess.addBindVar(schemaOverride.toLowerCase());
      } else {
        schemaClause = "table_schema = " + (isMysql() ? "database()" : "current_schema()");
      }
      dataType = gcDbAccess.sql("select data_type from information_schema.columns where " + schemaClause
          + " and lower(table_name) = ? and lower(column_name) = ?")
          .addBindVar(tableName.toLowerCase()).addBindVar(columnName.toLowerCase()).select(String.class);
    }
    return StringUtils.isBlank(dataType) ? null : dataType.toLowerCase();
  }

  /**
   * qualify an index name with the ddlutils.schema override for DROP INDEX on postgres and oracle, where the index
   * is found by name in the search path / user schema.  MySQL drops an index ON its table so does not need this
   * @param indexName
   * @return schema.indexName if the override is set and this is not mysql, else the index name
   */
  public static String indexNameQualifiedWithSchemaOverride(String indexName) {
    String schemaOverride = StringUtils.trimToNull(GrouperConfig.retrieveConfig().propertyValueString("ddlutils.schema"));
    if (schemaOverride == null || isMysql()) {
      return indexName;
    }
    return schemaOverride + "." + indexName;
  }

  /**
   * Whether an index is unique, read from the database catalog on every call (pg_indexes on postgres,
   * information_schema.statistics on mysql, user_indexes on oracle).  Use this in DDL upgrade tasks that
   * drop and recreate an index, not the ddlutils model: the model can be cached for the length of an
   * upgrade run, so it would keep reporting the old index after the recreate (GRP-7445).
   * @param tableName
   * @param indexName
   * @return true if unique, false if non-unique, null if the index is not there
   */
  public static Boolean isIndexUniqueFromCatalog(String tableName, String indexName) {
    // honor the ddlutils.schema override (tables not in the connecting user's default schema)
    String schemaOverride = StringUtils.trimToNull(GrouperConfig.retrieveConfig().propertyValueString("ddlutils.schema"));
    if (isOracle()) {
      // UNIQUE or NONUNIQUE, oracle stores unquoted names in upper case
      String uniqueness = null;
      if (schemaOverride == null) {
        uniqueness = new GcDbAccess().sql("select uniqueness from user_indexes where table_name = ? and index_name = ?")
            .addBindVar(tableName.toUpperCase()).addBindVar(indexName.toUpperCase()).select(String.class);
      } else {
        uniqueness = new GcDbAccess().sql("select uniqueness from all_indexes where owner = ? and table_name = ? and index_name = ?")
            .addBindVar(schemaOverride.toUpperCase()).addBindVar(tableName.toUpperCase()).addBindVar(indexName.toUpperCase())
            .select(String.class);
      }
      if (StringUtils.isBlank(uniqueness)) {
        return null;
      }
      return StringUtils.equalsIgnoreCase("UNIQUE", uniqueness);
    }
    if (isMysql()) {
      // one row per index column, non_unique is the same on each: 0 unique, 1 non-unique
      GcDbAccess gcDbAccess = new GcDbAccess();
      String schemaClause = null;
      if (schemaOverride != null) {
        schemaClause = "lower(table_schema) = ?";
        gcDbAccess.addBindVar(schemaOverride.toLowerCase());
      } else {
        schemaClause = "table_schema = database()";
      }
      Integer nonUnique = gcDbAccess.sql("select max(non_unique) from information_schema.statistics where " + schemaClause
          + " and lower(table_name) = ? and lower(index_name) = ?")
          .addBindVar(tableName.toLowerCase()).addBindVar(indexName.toLowerCase()).select(Integer.class);
      if (nonUnique == null) {
        return null;
      }
      return nonUnique == 0;
    }
    // postgres, the index definition starts with CREATE UNIQUE INDEX or CREATE INDEX
    GcDbAccess gcDbAccess = new GcDbAccess();
    String schemaClause = null;
    if (schemaOverride != null) {
      schemaClause = "lower(schemaname) = ?";
      gcDbAccess.addBindVar(schemaOverride.toLowerCase());
    } else {
      schemaClause = "schemaname = current_schema()";
    }
    String indexDef = gcDbAccess.sql("select indexdef from pg_indexes where " + schemaClause
        + " and lower(tablename) = ? and lower(indexname) = ?")
        .addBindVar(tableName.toLowerCase()).addBindVar(indexName.toLowerCase()).select(String.class);
    if (StringUtils.isBlank(indexDef)) {
      return null;
    }
    return indexDef.toUpperCase().startsWith("CREATE UNIQUE ");
  }

  /**
   * Get the declared size (max length) of a column from the live database, e.g. 1024 for VARCHAR(1024).
   * Reads the column definition (not the data) via JDBC result set metadata, so it works the same across
   * postgres, oracle, and mysql.  Useful for idempotent DDL upgrade tasks that widen a column.
   * @param tableName
   * @param columnName
   * @return the declared column size (precision)
   */
  public static int getColumnSize(String tableName, String columnName) {
    GrouperLoaderDb grouperDb = GrouperLoaderConfig.retrieveDbProfile("grouper");
    Connection connection = null;
    PreparedStatement preparedStatement = null;
    ResultSet resultSet = null;
    try {
      connection = grouperDb.connection();
      preparedStatement = connection.prepareStatement("select " + columnName + " from " + tableName + " where 1 = 2");
      resultSet = preparedStatement.executeQuery();
      ResultSetMetaData metadata = resultSet.getMetaData();
      return metadata.getPrecision(1);
    } catch (SQLException e) {
      throw new RuntimeException(e);
    } finally {
      GrouperUtil.closeQuietly(resultSet);
      GrouperUtil.closeQuietly(preparedStatement);
      GrouperUtil.closeQuietly(connection);
    }
  }
  
  public static boolean doesConstraintExistOracle(String constraintName) {
    if (!GrouperDdlUtils.isOracle()) {
      throw new RuntimeException("Database not oracle!");
    }
    
    GrouperLoaderDb grouperDb = GrouperLoaderConfig.retrieveDbProfile("grouper");
    Connection connection = null;
    PreparedStatement preparedStatement = null;
    ResultSet resultSet = null;
    try {
      connection = grouperDb.connection();
      preparedStatement = connection.prepareStatement("select count(*) as count from user_constraints where upper(constraint_name) = ?");
      preparedStatement.setString(1, constraintName.toUpperCase());
      resultSet = preparedStatement.executeQuery();
      resultSet.next();
      int count = resultSet.getInt(1);
      
      if (count == 0) {
        return false;
      }
      
      return true;
    } catch (SQLException e) {
      throw new RuntimeException(e);
    } finally {
      GrouperUtil.closeQuietly(resultSet);
      GrouperUtil.closeQuietly(preparedStatement);
      GrouperUtil.closeQuietly(connection);
    }
  }
  
  public static boolean doesFunctionExist(String functionName) {
    if (isPostgres()) {
      return doesFunctionExistPostgres(functionName);
    } else if (isOracle()) {
      return doesFunctionExistOracle(functionName);
    } else if (isMysql()) {
      return doesFunctionExistMySql(functionName);
    } else {
      throw new RuntimeException("Unknown database");
    }
  }
  
  private static boolean doesFunctionExistPostgres(String functionName) {
    if (!GrouperDdlUtils.isPostgres()) {
      throw new RuntimeException("Database not postgres!");
    }
    
    GrouperLoaderDb grouperDb = GrouperLoaderConfig.retrieveDbProfile("grouper");
    Connection connection = null;
    PreparedStatement preparedStatement = null;
    ResultSet resultSet = null;
    try {
      connection = grouperDb.connection();
      preparedStatement = connection.prepareStatement("SELECT count(*) as count FROM information_schema.routines WHERE "
          + "routine_type = 'FUNCTION' AND routine_schema = current_schema and routine_name = ?");
      preparedStatement.setString(1, functionName);
      resultSet = preparedStatement.executeQuery();
      resultSet.next();
      int count = resultSet.getInt(1);
      
      if (count == 0) {
        return false;
      }
      
      return true;
    } catch (SQLException e) {
      throw new RuntimeException(e);
    } finally {
      GrouperUtil.closeQuietly(resultSet);
      GrouperUtil.closeQuietly(preparedStatement);
      GrouperUtil.closeQuietly(connection);
    }
  }
  
  private static boolean doesFunctionExistMySql(String functionName) {
    if (!GrouperDdlUtils.isMysql()) {
      throw new RuntimeException("Database not mysql!");
    }
    
    GrouperLoaderDb grouperDb = GrouperLoaderConfig.retrieveDbProfile("grouper");
    Connection connection = null;
    PreparedStatement preparedStatement = null;
    ResultSet resultSet = null;
    try {
      connection = grouperDb.connection();
      preparedStatement = connection.prepareStatement("SELECT count(*) as count FROM information_schema.routines WHERE "
          + "routine_type = 'FUNCTION' AND ROUTINE_SCHEMA = database() and routine_name = ?");
      preparedStatement.setString(1, functionName);
      resultSet = preparedStatement.executeQuery();
      resultSet.next();
      int count = resultSet.getInt(1);
      
      if (count == 0) {
        return false;
      }
      
      return true;
    } catch (SQLException e) {
      throw new RuntimeException(e);
    } finally {
      GrouperUtil.closeQuietly(resultSet);
      GrouperUtil.closeQuietly(preparedStatement);
      GrouperUtil.closeQuietly(connection);
    }
  }
  
  private static boolean doesFunctionExistOracle(String functionName) {
    if (!GrouperDdlUtils.isOracle()) {
      throw new RuntimeException("Database not oracle!");
    }
    
    GrouperLoaderDb grouperDb = GrouperLoaderConfig.retrieveDbProfile("grouper");
    Connection connection = null;
    PreparedStatement preparedStatement = null;
    ResultSet resultSet = null;
    try {
      connection = grouperDb.connection();
      preparedStatement = connection.prepareStatement("select count(*) as count from user_procedures where upper(object_name) = ?");
      preparedStatement.setString(1, functionName.toUpperCase());
      resultSet = preparedStatement.executeQuery();
      resultSet.next();
      int count = resultSet.getInt(1);
      
      if (count == 0) {
        return false;
      }
      
      return true;
    } catch (SQLException e) {
      throw new RuntimeException(e);
    } finally {
      GrouperUtil.closeQuietly(resultSet);
      GrouperUtil.closeQuietly(preparedStatement);
      GrouperUtil.closeQuietly(connection);
    }
  }

  /**
   * See if table has a primary key
   * @param tableName
   * @param primaryKeyColumnNamesLowerCase column names in primary key in lower case
   * @return true or false
   */
  public static boolean assertPrimaryKeyExists(String tableName, Set<String> primaryKeyColumnNamesLowerCase) {

    Database database = GrouperDdlUtils.retrieveGrouperDatabaseModel();

    Table table = GrouperDdlUtils.ddlutilsFindTable(database, tableName, false);

    if (table == null) {
      return false;
    }

    // get primary key columns
    Column[] primaryKeyColumns = table.getPrimaryKeyColumns();

    // if number of columns dont match, return false
    if (GrouperUtil.length(primaryKeyColumns) != primaryKeyColumnNamesLowerCase.size()) {
      return false;
    }

    // check if all primary key columns exist
    for (Column primaryKeyColumn : primaryKeyColumns) {
      if (!primaryKeyColumnNamesLowerCase.contains(primaryKeyColumn.getName().toLowerCase())) {
        return false;
      }
    }
    return true;
  }
}
