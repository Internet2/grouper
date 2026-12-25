package edu.internet2.middleware.grouperClient.jdbc;


import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.sql.Blob;
import java.sql.CallableStatement;
import java.sql.Clob;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.sql.Types;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import edu.internet2.middleware.grouper.app.loader.db.GrouperLoaderDb;
import edu.internet2.middleware.grouperClient.collections.MultiKey;
import edu.internet2.middleware.grouperClient.util.GrouperClientConfig;
import edu.internet2.middleware.grouperClient.util.GrouperClientUtils;
import edu.internet2.middleware.morphString.Morph;


/**
 * <p>Use this class to get access to the global database connections, create a new connection, 
 * and execute sql against them.</p>
 * <p>Sample call
 * 
 * <blockquote>
 * <pre>
 * Timestamp lastSuccess = new GcDbAccess().sql("select max(ended_time) from grouper_loader_log where job_name = ?")
 *   .addBindVar("CHANGE_LOG_consumer_recentMemberships").select(Timestamp.class);
 * </pre>
 * </blockquote>
 * 
 * </p>
 * From a database external system
 * <blockquote>
 * <pre>
 * Integer theOne = new GcDbAccess().connectionName(externalSystemConfigId).sql("select 1 from dual")
 *   .select(Integer.class);
 * </pre>
 * </blockquote>
 * 
 */
public class GcDbAccess {

  private static ThreadLocal<SqlProvisioningCommandsLog> threadLocalLog = new InheritableThreadLocal<SqlProvisioningCommandsLog>();

  /**
   * start a static debug log
   * log start
   */
  public static boolean logStart(SqlProvisioningCommandsLog sqlProvisioningCommandsLog) {

    SqlProvisioningCommandsLog existing = threadLocalLog.get();
    if (existing != null) {
      if (existing.isDisabled()) {
        threadLocalLog.remove();
      } else {
        return false;
      }
    }
    threadLocalLog.set(sqlProvisioningCommandsLog);
    return true;

  }

  /**
   * get the current log
   * log start
   */
  public static SqlProvisioningCommandsLog logCurrent() {
    SqlProvisioningCommandsLog sqlProvisioningCommandsLog = threadLocalLog.get();
    return sqlProvisioningCommandsLog;
  }

  /**
   * cleanup logs
   * @param logMessage
   * @return the log message
   */
  public static String logCleanup(String logMessage) {
    if (logMessage == null) {
      return logMessage;
    }
    // loop through ten times and if has double newlines, clean it up
    for (int i=0;i<10;i++) {
      if (!logMessage.contains("\n\n")) {
        break;
      }
      logMessage = StringUtils.replace(logMessage, "\n\n", "\n");
    }
    return logMessage;
  }
  
  /**
   * stop a debug log in a finally block
   * @return the log message
   */
  public static String logEnd() {
    SqlProvisioningCommandsLog sqlProvisioningCommandsLog = threadLocalLog.get();
    StringBuilder log = sqlProvisioningCommandsLog == null ? null : sqlProvisioningCommandsLog.getLog();
    if (sqlProvisioningCommandsLog != null) {
      sqlProvisioningCommandsLog.setDisabled(true);
    }
    threadLocalLog.remove();
    return log == null ? null : log.toString();
  }

  /**
   * if grouper started
   */
  private static boolean grouperIsStarted = false;
  
  
  /**
   * if grouper started
   * @return the grouperIsStarted
   */
  public static boolean isGrouperIsStarted() {
    return grouperIsStarted;
  }
  
  /**
   * if grouper started
   * @param theGrouperIsStarted the grouperIsStarted to set
   */
  public static void setGrouperIsStarted(boolean theGrouperIsStarted) {
    GcDbAccess.grouperIsStarted = theGrouperIsStarted;
  }

  /**
   * if the version is checked for classes with an optimisticLockVersion field (see GcPersistableField).
   * If false the version is still incremented, but not checked in the where clause.
   * Grouper sets this at startup from grouper.properties dao.optimisticLocking (default true)
   */
  private static boolean optimisticLocking = true;

  /**
   * if the version is checked for classes with an optimisticLockVersion field
   * @return the optimisticLocking
   */
  public static boolean isOptimisticLocking() {
    return optimisticLocking;
  }

  /**
   * if the version is checked for classes with an optimisticLockVersion field.
   * If false the version is still incremented, but not checked in the where clause
   * @param theOptimisticLocking
   */
  public static void setOptimisticLocking(boolean theOptimisticLocking) {
    GcDbAccess.optimisticLocking = theOptimisticLocking;
  }


  /**
   * A map to cache result bean data in based on a key, and host it for a particular amount of time.
   */
  private static Map<MultiKey, GcDbQueryCache> dbQueryCacheMap = new GcDbQueryCacheMap();


  /**
   * How long the currently selected objects will be stored in the cache.
   */
  private Integer cacheMinutes;

  /**
   * If true, the map queryAndTime will be populated with date regarding the time spent in each unique query (unique by query string, not considering bind variable values).
   */
  private static boolean accumulateQueryMillis;

  /**
   * A map of the time spent in each unique query (unique by query string, not considering bind variable values).
   */
  private static Map<String, GcQueryReport> queriesAndMillis;


  /**
   * The amount of seconds that the query can run before being rolled back.
   */
  private Integer queryTimeoutSeconds;

  /**
   * The list of bind variable objects.
   */
  private List<Object> bindVars;

  /**
   * If you are executing a statement as a batch, this is the list of lists of bind variables to set.
   */
  private List<List<Object>> batchBindVars;

  /**
   * If you are executing a statement as a batch, this is the batch size
   */
  private int batchSize = -1;
  
  /**
   * Set to true if we're assuming inserts over updates without checking the database
   */
  private boolean isInsert = false;
  
  /**
   * If we're doing a batch store and there's an exception, should we retry
   */
  private boolean retryBatchStoreFailures = false;
  
  /**
   * If we're retrying a batch store and there are still failures, should we ignore it
   */
  private boolean ignoreRetriedBatchStoreFailures = false;

  /**
   * batch size
   * @param theBatchSize
   * @return this for chaining
   */
  public GcDbAccess batchSize(int theBatchSize) {
    this.batchSize = theBatchSize;
    return this;
  }
  
  /**
   * If we're doing a batch store and there's an exception, should we retry
   * @param retryBatchStoreFailures
   * @return this for chaining
   */
  public GcDbAccess retryBatchStoreFailures(boolean retryBatchStoreFailures) {
    this.retryBatchStoreFailures = retryBatchStoreFailures;
    return this;
  }
  
  public GcDbAccess ignoreRetriedBatchStoreFailures(boolean ignoreRetriedBatchStoreFailures) {
    this.ignoreRetriedBatchStoreFailures = ignoreRetriedBatchStoreFailures;
    return this;
  }
  
  /**
   * Set to true if we're assuming inserts over updates without checking the database
   * @param isInsert
   * @return this for chaining
   */
  public GcDbAccess isInsert(boolean isInsert) {
    this.isInsert = isInsert;
    return this;
  }
  
  /**
   * keep a query count in this thread
   */
  private static InheritableThreadLocal<Integer> queryCount = new InheritableThreadLocal<Integer>();

  /**
   * reset the query count
   */
  public static void threadLocalQueryCountReset() {
    queryCount.set(0);
  }
  
  /**
   * get the query count
   * @return query count
   */
  public static int threadLocalQueryCountRetrieve() {
    Integer queryCountInteger = queryCount.get();
    return queryCountInteger == null ? 0 : queryCountInteger;
  }

  /**
   * 
   * @param queriesToAdd
   */
  public synchronized static void threadLocalQueryCountIncrement(int queriesToAdd) {
    Integer queryCountInteger = queryCount.get();
    queryCount.set((queryCountInteger == null ? 0 : queryCountInteger) + queriesToAdd);
  }

  /**
   * The sql to execute.s
   */
  private String sql;
  
  /**
   * if you want to select rows in a batch based on one column, this is the column name
   * e.g.
   * <pre> 
   * List<String> deprovisioningStemAttributeAssignIds = new GcDbAccess().sql(
   * "select attribute_assign_id2 from grouper_aval_asn_asn_stem_v gaaasv")
   * .selectMultipleColumnName("attribute_assign_id2").addBindVars(attributeAssignIds).selectList(String.class);
   * </pre>
   */
  private String selectMultipleColumnName;

  /**
   * table name if not from annotation
   */
  private String tableName;
  
  /**
   * table name if not from annotation
   * @param theTableName
   * @return the table name
   */
  public GcDbAccess tableName(String theTableName) {
    this.tableName = theTableName;
    return this;
  }
  
  /**
   * use the table passed in or from annotation
   */
  private String tableName(Class<?> theClass) {
    if (!GrouperClientUtils.isBlank(this.tableName)) {
      return this.tableName;
    }
    return GcPersistableHelper.tableName(theClass);
  }
  
  /**
   * If selecting something by primary key, this is one or many keys.
   */
  private List<Object> primaryKeys;


  /**
   * connection name from the config file, or null for default
   */
  private String connectionName;

  /**
   * connection name from the config file, or null for default
   * @param theConnectionName
   * @return this for chaining
   */
  public GcDbAccess connectionName(String theConnectionName) {
    this.connectionName = theConnectionName;
    this.connectionProvided = false;
    return this;
  }

  /**
   * whether this connection should be set to read-only mode.
   * when true, connection.setReadOnly(true) is called on the JDBC connection,
   * which tells the JDBC driver to reject any write operations.
   */
  private boolean readOnly = false;

  /**
   * set the connection to read-only mode.  This calls connection.setReadOnly(true)
   * which tells the JDBC driver to reject any write operations.
   * Useful for defense-in-depth when running user-supplied SQL queries.
   * @param theReadOnly true for read-only
   * @return this for chaining
   */
  public GcDbAccess readOnly(boolean theReadOnly) {
    this.readOnly = theReadOnly;
    return this;
  }

  /**
   * if a select should read rows from the database in batches of the fetch size instead of buffering the whole result
   */
  private boolean streamResults = false;

  /**
   * GRP-7701: read the rows of a large select in batches of the fetch size instead of buffering the whole result in memory.
   * Only does something on Postgres, where the driver ignores the fetch size when autocommit is on.  The select runs
   * with autocommit off and the connection is put back to autocommit afterwards.  Only used if this call opens the
   * connection: if the thread already has a connection for this connection name, the result is buffered as usual
   * (in a transaction autocommit is already off so it is streamed anyways).  Do not run other SQL on this connection
   * name while reading the rows, e.g. in a callback.  MySQL is not handled: it streams only with a fetch size of
   * Integer.MIN_VALUE, and then no other statement can run on the connection until the result is read.
   * @param theStreamResults true to stream
   * @return this for chaining
   */
  public GcDbAccess streamResults(boolean theStreamResults) {
    this.streamResults = theStreamResults;
    return this;
  }

  /**
   * page number (1-based) for paging results.
   * use with pageSize via the paging() method.
   */
  private Integer pageNumber;

  /**
   * page size for paging results.
   * use with pageNumber via the paging() method.
   */
  private Integer pageSize;

  /**
   * set paging parameters for the query.
   * Page numbers are 1-based (first page is 1).
   * This appends vendor-appropriate LIMIT/OFFSET or FETCH FIRST/OFFSET
   * syntax to the SQL at execution time.
   * @param thePageNumber 1-based page number
   * @param thePageSize number of rows per page
   * @return this for chaining
   */
  public GcDbAccess paging(int thePageNumber, int thePageSize) {
    this.pageNumber = thePageNumber;
    this.pageSize = thePageSize;
    return this;
  }

  /**
   * end a transaction
   * @param transactionEnd
   * @param endOnlyIfStarted
   */
  public static void transactionEnd(GcTransactionEnd transactionEnd, boolean endOnlyIfStarted) {
    transactionEnd(transactionEnd, endOnlyIfStarted, null, false);
  }
  
  /**
   * end a transaction
   * @param transactionEnd
   * @param endOnlyIfStarted
   * @param connectionName 
   * @param connectionProvided if connection is provided
   */
  public static void transactionEnd(GcTransactionEnd transactionEnd, boolean endOnlyIfStarted, String connectionName) {
    transactionEnd(transactionEnd, endOnlyIfStarted, connectionName, false);
  }
  
  /**
   * end a transaction
   * @param transactionEnd
   * @param endOnlyIfStarted
   * @param connectionName 
   * @param connectionProvided if connection is provided
   */
  public static void transactionEnd(GcTransactionEnd transactionEnd, boolean endOnlyIfStarted, String connectionName, boolean connectionProvided) {
    
    if (connectionProvided) {
      return;
    }
    ConnectionBean connectionBean = connection(false, false, connectionName, false, null);
    
    Connection connection = connectionBean.getConnection();
    
    if (connection == null) {
      throw new RuntimeException("There is no connection!");
    }

    ConnectionBean.transactionEnd(connectionBean, transactionEnd, endOnlyIfStarted, true, false);
  }

  /**
   * If the connection is provided externally
   */
  private boolean connectionProvided;

  /**
   * The connection that we are using.
   */
  private Connection connection;

  /**
   * If selecting by example, set this and all column values will be used to create a where clause.
   */
  private Object example;


  /**
   * If selecting by example, set this and all column values of the given example object except null values will be used to create a where clause.
   */
  private boolean omitNullValuesForExample;


  /**
   * The number of rows touched if an update, delete, etc was executed.
   */
  private int numberOfRowsAffected;


  /**
   * The number of batch rows touched if an update, delete, etc was executed.
   */
  private int numberOfBatchRowsAffected[];


  /**
   * <pre>This is our helper to convert data to and from Oracle. It is externalized because it will likely be 
   * common that editing will need to be done on a per project basis.</pre>
   */
  private static GcBoundDataConversion boundDataConversion = new GcBoundDataConversionImpl();


  /**
   * Whether we registered all of the dbconnection classes yet or not.
   */
  private static boolean dbConnectionClassesRegistered = false;

  /**
   * This is the helper to convert data to and from Oracle, which has a default of BoundDataConversionImpl. 
   * If you encounter errors getting and setting data from oracle to java, you may need to override the default
   * and set your version here. Otherwise, nothing is needed.
   * @param _boundDataConversion the boundDataConversion to set.
   */
  public static void loadBoundDataConversion(GcBoundDataConversion _boundDataConversion) {
    boundDataConversion = _boundDataConversion;
  }



  /**
   * Create an in statement with the given number of bind variables: createInString(2) returns " (?,?) "
   * @param numberOfBindVariables is the number of bind variables to use.
   * @return the string.
   */
  public static String createInString(int numberOfBindVariables){
    StringBuilder results = new StringBuilder(" (");
    for (int i=0; i<numberOfBindVariables; i++){
      results.append("?,");
    }
    GrouperClientUtils.removeEnd(results, ",");
    results.append(") ");
    return results.toString();
  }


  
  public List<Object> getBindVars() {
    return bindVars;
  }

  
  /**
    /**
   * Set the list of bind variable objects, always replacing any that exist.
   * @param _bindVars are the variables to add to the list.
   * @return this.
   */
  public GcDbAccess bindVars(Object... _bindVars){
    this.bindVars = new ArrayList<Object>();

    for (Object bindVar : _bindVars){
      if (bindVar instanceof List){
        List<?> arrayData = (List<?>)bindVar;
        for (Object value : arrayData){
          this.bindVars.add(value);
        }             
      } else {
        this.bindVars.add(bindVar);
      }   
    }

    return this;
  }



  /**
   * Add to the list of bind variable objects, leaving any that exist there - if you use this in a transaction callback
   * you will have to clear bindvars between calls or they will accumulate.
   * @param _bindVar is the variable to add to the list.
   * @return this.
   */
  public GcDbAccess addBindVar(Object _bindVar){

    if (this.bindVars == null){
      this.bindVars = new ArrayList<Object>();
    }

    this.bindVars.add(_bindVar);

    return this;
  }

  /**
   * Add to the list of bind variable objects, leaving any that exist there - if you use this in a transaction callback
   * you will have to clear bindvars between calls or they will accumulate.
   * @param _bindVar is the variable to add to the list.
   * @return this.
   */
  public GcDbAccess addBindVars(Collection<?> _bindVar){

    if (this.bindVars == null){
      this.bindVars = new ArrayList<Object>();
    }

    this.bindVars.addAll(_bindVar);

    return this;
  }

  /**
   * If you are executing sql as a batch statement, set the batch bind variables here.
   */
  private String schema;

  /**
   * If you are executing sql as a batch statement, set the batch bind variables here.
   * @param _batchBindVars are the variables to set.
   * @return this.
   */
  public GcDbAccess batchBindVars(List<List<Object>> _batchBindVars){
    this.batchBindVars = _batchBindVars;
    return this;
  }

  /**
   * In snowflake if you are specifying a schema, that is different from the connection default schema (e.g. for temporary tables)
   * @param _schema are the variables to set.
   * @return this.
   */
  public GcDbAccess schema(String _schema){
    this.schema = _schema;
    return this;
  }


  /**
   * <pre>Cache the results of a SELECT query for the allotted minutes.
   * Note that cached objects are not immutable; if you modify them you are modifying them in the cache as well.</pre>
   * @param _cacheMinutes is how long to persist the object(s) in cache for after the initial selection.
   * @return this.
   */
  public GcDbAccess cacheMinutes(Integer _cacheMinutes){
    this.cacheMinutes = _cacheMinutes;
    return this;
  }


  /**
   * Set the sql to use.
   * @param _sql is the sql to use.
   * @return this.
   */
  public GcDbAccess sql(String _sql){
    this.sql = _sql;
    return this;
  }
  
  /**
   * Set the selectMultipleColumnName to use.
   * e.g. 
   * <pre> 
   * List<String> deprovisioningStemAttributeAssignIds = new GcDbAccess().sql(
   * "select attribute_assign_id2 from grouper_aval_asn_asn_stem_v gaaasv")
   * .selectMultipleColumnName("attribute_assign_id2").addBindVars(attributeAssignIds).selectList(String.class);
   * </pre>
   * @param selectMultipleColumnName is the sql column 
   * @return this.
   */
  public GcDbAccess selectMultipleColumnName(String selectMultipleColumnName){
    this.selectMultipleColumnName = selectMultipleColumnName;
    return this;
  }


  /**
   * If selecting by example, set this and all column values of the given example object except null values will be used to create a where clause.
   * @return this.
   */
  public GcDbAccess omitNullValuesForExample(){
    this.omitNullValuesForExample = true;
    return this;
  }




  /**
   * If selecting by example, set this and all column values will be used to create a where clause.
   * @param _example is the example to use.
   * @return this.
   */
  public GcDbAccess example(Object _example){
    this.example = _example;
    return this;
  }


  /**
   * The amount of seconds that the query can run before being rolled back.
   * @param _queryTimeoutSeconds is the amount of seconds to set.
   * @return this.
   */
  public GcDbAccess queryTimeoutSeconds(Integer _queryTimeoutSeconds){
    this.queryTimeoutSeconds = _queryTimeoutSeconds;
    return this;
  }



  /**
   * <pre>If true, the map queryAndTime will be populated with the time spent in each unique query (unique by query string, not considering bind variable values) 
   * - BE SURE TO TURN THIS OFF when done debugging, this is ONLY for debugging on the desktop!Turning it off CLEARS the stats, so write it off first!
   * Example:
   * 1. DbAccess.accumulateQueryMillis(true);
   * 2. use application normally
   * 3. Get the results: Map<String, Long> timeSpentInQueries = 
   * </pre>
   * @param _accumulateQueryMillis is whether to accumulate them or not.
   */
  public static void accumulateQueryMillis(boolean _accumulateQueryMillis){
    if (_accumulateQueryMillis){
      queriesAndMillis = new LinkedHashMap<String, GcQueryReport>();
    } else {
      queriesAndMillis.clear();
    }
    accumulateQueryMillis = _accumulateQueryMillis;
  }


  /**
   * <pre>Write the stats of queries and time spent in them to a file at the given location, then stop collection stats. accumulateQueryMillis(true)
   * must be called first to turn on debugging.</pre>
   * @param fileLocation is the location of the file to write.
   */
  public static void reportQueriesAndMillisAndTurnOffAccumulation(String fileLocation){
    if (!accumulateQueryMillis){
      throw new RuntimeException("accumulateQueryMillis must be set to true first!");
    }
    GcQueryReport.reportToFile(fileLocation, queriesAndMillis);
  }

  /**
   * Set the primary key to select by.
   * @param _primaryKey is the _primaryKey to use.
   * @return this.
   */
  public GcDbAccess primaryKey(Object... _primaryKey){
    this.primaryKeys = new ArrayList<Object>();

    if (_primaryKey != null && _primaryKey.length == 1 && _primaryKey[0] instanceof List){
      List<?> arrayData = (List<?>)_primaryKey[0];
      for (Object value : arrayData){
        this.primaryKeys.add(value);
      }
    } else if (_primaryKey != null){
      for (Object primaryKey : _primaryKey){
        this.primaryKeys.add(primaryKey);
      }
    }
    return this;
  }


  /**
   * Add information about the query that was just executed.
   * @param query is the query.
   * @param nanoTimeStarted is how many millis were spent executing the query.
   */
  private void addQueryToQueriesAndMillis(String query, Long nanoTimeStarted){
    if (!accumulateQueryMillis){
      return;
    }
    GcQueryReport queryReport = queriesAndMillis.get(query);
    if (queryReport == null){
      queryReport = new GcQueryReport();
      queryReport.setQuery(query);

      queriesAndMillis.put(query, queryReport);
    }

    queryReport.addExecutionTime((System.nanoTime() - nanoTimeStarted) / 1000000);
  }

  /**
   * <pre>Whether classes (all of which must have the same type) have already been saved to the database, looks for a field(s) with annotation @Persistable(primaryKeyField=true),
   * assumes that it is a number, and returns true if it is null or larger than 0.</pre>
   *  @param objects is the object to store to the database.
   * @return map of objects passed in to boolean if previously persisted
   */
  public Map<Object, Boolean> isPreviouslyPersisted(List<Object> objects) {
    Map<Object, Boolean> results = new LinkedHashMap<>();
    
    if (objects.size() == 0) {
      return results;
    }

    Field field = GcPersistableHelper.primaryKeyField(objects.get(0).getClass());
    List<Field> compoundPrimaryKeys =  GcPersistableHelper.compoundPrimaryKeyFields(objects.get(0).getClass());

    // Objects with no PK are never considered previously persisted.
    if (field == null && compoundPrimaryKeys.size() == 0){
      for (Object object : objects) {
        results.put(object, false);
      }
      
      return results;
    }

    List<Object> objectsToQueryDatabase = new ArrayList<Object>();

    // We have a single primary key.
    if (field != null) {
      for (Object object: objects) {
        Object fieldValue = null;
        try {
          fieldValue = field.get(object);
        } catch (Exception e) {
          throw new RuntimeException(e);
        } 
  
        if (fieldValue == null){
          results.put(object, false);
        } else if (GcPersistableHelper.primaryKeyManuallyAssigned(field)){

          // If it was manually assigned, we have to check the database.
          objectsToQueryDatabase.add(object);

        } else if (fieldValue != null && fieldValue instanceof String) {
          // if field is string, it must be not null
          results.put(object, true);
        } else {
          try {
            // If field is numeric, it must be > 0.
            Long theId = new Long(String.valueOf(fieldValue));
            results.put(object, theId > 0);
          } catch (Exception e){
            throw new RuntimeException("Expected primary key field of numeric type but got " + field.getName() + " of type " + field.getClass() + ". You need to override isPreviouslyPersisted() or provide a Persistable annotation for your primary key!", e);
          }
        }
      }
    }

    // We have multiple primary keys.
    if (compoundPrimaryKeys.size() > 0){
      objectsToQueryDatabase.addAll(objects);
    }
    
    if (objectsToQueryDatabase.size() > 0) {
      
      List<Field> fields = new ArrayList<>();
      if (field != null) {
        fields.add(field);
      } else {
        fields.addAll(compoundPrimaryKeys);
      }
      
      List<String> fieldNames = new ArrayList<>();
      for (Field currentField : fields) {
        fieldNames.add(GcPersistableHelper.columnName(currentField));
      }
      
      List<Object> theBindVariables = new ArrayList<Object>();

      String theSql = "select " + String.join(",", fieldNames) + " from " + this.tableName(objectsToQueryDatabase.get(0).getClass()) + " where ";

      Iterator<Object> objectsToQueryDatabaseIter = objectsToQueryDatabase.iterator();
      while (objectsToQueryDatabaseIter.hasNext()) {
        Object objectToQueryDatabase = objectsToQueryDatabaseIter.next();
        
        theSql += " ( ";
        
        Iterator<Field> fieldsIter = fields.iterator();
        while (fieldsIter.hasNext()) {
          Field currentField = fieldsIter.next();
          Object fieldValue = null;
          try {
            fieldValue = currentField.get(objectToQueryDatabase);
          } catch (Exception e) {
            throw new RuntimeException(e);
          } 
          theSql += GcPersistableHelper.columnName(currentField) + " = ? ";
          
          if (fieldsIter.hasNext()) {
            theSql += " and ";
          }
          
          theBindVariables.add(fieldValue);
        }
        
        theSql += " ) ";
        
        if (objectsToQueryDatabaseIter.hasNext()) {
          theSql += " or ";
        }
      }

      Long startTime = System.nanoTime();

      List<Object[]> queryResults = new GcDbAccess()
          .connection(this.connection)
          .sql(theSql)
          .bindVars(theBindVariables)
          .selectList(Object[].class);

      this.addQueryToQueriesAndMillis(theSql, startTime);
      
      // create a set of keys that were found in the database
      Set<MultiKey> foundKeys = new LinkedHashSet<MultiKey>();
      
      for (Object[] queryResult : queryResults) {
        
        Object[] key = new Object[fields.size()];
        for (int i = 0; i < queryResult.length; i++) {
          Object queryResultValue = queryResult[i];
          Field currentField = fields.get(i);
          
          if (currentField.getType() == Long.class || currentField.getType() == long.class) {
            Long value = ((Number)queryResultValue).longValue();
            key[i] = value;
          } else if (currentField.getType() == Integer.class || currentField.getType() == int.class) {
            Integer value = ((Number)queryResultValue).intValue();
            key[i] = value;
          } else if (currentField.getType() == String.class) {
            String value = (String)queryResultValue;
            key[i] = value;
          } else {
            key[i] = queryResultValue;
          }
        }
        
        foundKeys.add(new MultiKey(key));
      }
      
      // now check if the objects we queried were found or not
      for (Object object : objectsToQueryDatabase) {
        Object[] key = new Object[fields.size()];
        for (int i = 0; i < fields.size(); i++) {
          Field currentField = fields.get(i);
          Object fieldValue = null;
          try {
            fieldValue = currentField.get(object);
          } catch (Exception e) {
            throw new RuntimeException(e);
          } 

          key[i] = fieldValue;
        }
        
        if (foundKeys.contains(new MultiKey(key))) {
          results.put(object, true);
        } else {
          results.put(object, false);
        }
      }
    }
    
    return results;
  }
  
  
  /**
   * <pre>Whether this class has already been saved to the database, looks for a field(s) with annotation @Persistable(primaryKeyField=true),
   * assumes that it is a number, and returns true if it is null or larger than 0.</pre>
   *  @param o is the object to store to the database.
   * @return true if so.
   */
  public boolean isPreviouslyPersisted(Object o){
    List<Object> objects = new ArrayList<>();
    objects.add(o);
    Map<Object, Boolean> results = isPreviouslyPersisted(objects);
    return results.get(o);
  }

  public void deleteFromDatabaseMultiple(Collection<? extends Object> objects) {
    Map<Class<?>, List<Object>> typeToObjects = new HashMap<>();
    
    for(Object o: GrouperClientUtils.nonNull(objects)) {     
      List<Object> listOfObjects = typeToObjects.get(o.getClass());
      if (listOfObjects == null) {
        listOfObjects = new ArrayList<Object>();
        typeToObjects.put(o.getClass(), listOfObjects);
      }
      listOfObjects.add(o);
    }
    
    // note: this does not check the optimisticLockVersion of versioned classes, a bulk delete
    // deletes the rows by primary key even if someone else changed them (efficient batch delete)
    for (List<Object> listOfObjects: typeToObjects.values()) {

      // let the beans do pre delete work (e.g. set the context id)
      for (Object o : listOfObjects) {
        if (o instanceof GcDbAccessLifecycle) {
          ((GcDbAccessLifecycle)o).dbPreDelete();
        }
      }
      deleteFromDatabaseMultipleSameType(listOfObjects);
    }
    
  }
  
  private void deleteFromDatabaseMultipleSameType(Collection<? extends Object> objects) {
    
    if (GrouperClientUtils.nonNull(objects).size() == 0) {
      return;
    }
    
    ArrayList<? extends Object> objectsToBeDeleted = new ArrayList<>(objects);
    
    String primaryKeyColumnName = null;
    List<String> primaryKeyColumnNames = new ArrayList<String>();
    String tableName = null;
    List<List<Object>> primaryKeys = new ArrayList<>();
    List<List<Object>> compoundPrimaryKeysList = new ArrayList<>();
    
    Field primaryKeyField = null;
    List<Field> compoundPrimaryKeys = null;
    
    for (Object objectToBeDeleted: objectsToBeDeleted) {
      
      tableName = tableName != null ? tableName : this.tableName(objectToBeDeleted.getClass()); // it should be the same for every object in the list
      
      primaryKeyField = primaryKeyField != null ? primaryKeyField : GcPersistableHelper.primaryKeyField(objectToBeDeleted.getClass());
      compoundPrimaryKeys = compoundPrimaryKeys != null ? compoundPrimaryKeys : GcPersistableHelper.compoundPrimaryKeyFields(objectToBeDeleted.getClass());
      
      if (primaryKeyField == null && compoundPrimaryKeys.size() == 0) {
        throw new RuntimeException("Cannot delete a row with no primary key or compound primary keys - use sql to delete the row instead of the method deleteFromDatabase().");
      }
      
      if (primaryKeyField != null) {
        primaryKeyColumnName = primaryKeyColumnName != null ? primaryKeyColumnName : GcPersistableHelper.columnName(primaryKeyField); // it should be the same for every object in the list
        Object primaryKey = null;

        try {
          primaryKey = primaryKeyField.get(objectToBeDeleted);
        } catch (Exception e) {
          throw new RuntimeException(e);
        } 

        List<Object> primaryKeyList = new ArrayList<Object>();
        primaryKeyList.add(primaryKey);
        primaryKeys.add(primaryKeyList);
        
        
      } else {
        
        if (primaryKeyColumnNames.size() == 0) {
          for (Field compoundPrimaryKey : compoundPrimaryKeys){
            primaryKeyColumnNames.add(GcPersistableHelper.columnName(compoundPrimaryKey));
          }
        }
        
        List<Object> primaryKeyValues = new ArrayList<Object>();

        try {
          for (Field compoundPrimaryKey : compoundPrimaryKeys){
            Object primaryKeyValue = compoundPrimaryKey.get(objectToBeDeleted);
            primaryKeyValues.add(primaryKeyValue);
          }
          
        } catch (Exception e) {
          throw new RuntimeException(e);
        } 
        
        compoundPrimaryKeysList.add(primaryKeyValues);

      }

    }
    
    if (primaryKeys.size() > 0) {
      
      String sqlToUse = "delete from " + tableName + " where " + primaryKeyColumnName + " =  ? ";

      this.sql(sqlToUse);
      this.batchBindVars(primaryKeys);
      this.executeBatchSql();

      for (Object objectToBeDeleted: objectsToBeDeleted) {
        if (objectToBeDeleted instanceof GcDbVersionable) {
          ((GcDbVersionable)objectToBeDeleted).dbVersionDelete();
        }
      }
    } else if (compoundPrimaryKeysList.size() > 0) {
      
      StringBuilder sqlToUse = new StringBuilder("delete from " + tableName + " where ");
      
      boolean isFirst = true;
      
      for (String primaryKeyColumn: primaryKeyColumnNames) {
        if (!isFirst) {
          sqlToUse.append(" and ");
        }
        sqlToUse.append(primaryKeyColumn).append(" = ? ");
        isFirst = false;
      }
      
      this.sql(sqlToUse.toString());
      this.batchBindVars(compoundPrimaryKeysList);
      this.executeBatchSql();

      for (Object objectToBeDeleted: objectsToBeDeleted) {
        if (objectToBeDeleted instanceof GcDbVersionable) {
          ((GcDbVersionable)objectToBeDeleted).dbVersionDelete();
        }
      }
      
    }
    
    
  }
  

  /**
   * Delete the object from  the database if it has already been stored - the object should have appropriate annotations from the PersistableX annotations.
   * @see GcPersistableClass - this annotation must be placed at the class level.
   * @see GcPersistableField these annotations may be placed at the method level depending on your needs.
   *  @param o is the object to delete from the database.
   */
  public  void deleteFromDatabase(Object o){

    // versioned classes know from the version if they were stored (no select), unsaved means nothing to delete
    Field optimisticLockVersionField = GcPersistableHelper.optimisticLockVersionField(o.getClass());
    if (optimisticLockVersionField != null) {
      if (optimisticLockVersionUnsaved(optimisticLockVersionField, o)) {
        return;
      }
    } else if (!isPreviouslyPersisted(o)){
      if (!GcPersistableHelper.defaultUpdate(o.getClass())) {
        return;
      }
    }

    // let the bean do pre delete work (e.g. set the context id)
    if (o instanceof GcDbAccessLifecycle) {
      ((GcDbAccessLifecycle)o).dbPreDelete();
    }

    Field primaryKeyField = GcPersistableHelper.primaryKeyField(o.getClass());

    List<Field> compoundPrimaryKeys =  GcPersistableHelper.compoundPrimaryKeyFields(o.getClass());



    if (primaryKeyField == null && compoundPrimaryKeys.size() == 0){
      throw new RuntimeException("Cannot delete a row with no primary key or compound primary keys - use sql to delete the row instead of the method deleteFromDatabase().");
    }


    // Single primary key.
    if (primaryKeyField != null){
      String primaryKeyColumnName = GcPersistableHelper.columnName(primaryKeyField);

      Object primaryKey = null;

      try {
        primaryKey = primaryKeyField.get(o);
      } catch (Exception e) {
        throw new RuntimeException(e);
      } 

      String tableName = this.tableName(o.getClass());

      String sqlToUse = "delete from " + tableName + " where " + primaryKeyColumnName + " = ? ";

      List<Object> theBindVariables = new ArrayList<Object>();
      theBindVariables.add(primaryKey);

      // if versioned, only delete the version we loaded
      Field versionField = GcPersistableHelper.optimisticLockVersionField(o.getClass());
      sqlToUse += optimisticLockWhereClause(versionField, o, theBindVariables);

      this.sql(sqlToUse);
      this.bindVars(theBindVariables);
      int records = this.executeSql();

      optimisticLockCheckRecords(records, versionField, o, "delete");

      if (o instanceof GcDbVersionable) {
        ((GcDbVersionable)o).dbVersionDelete();
      }

      return;
    }



    // Multiple column primary key.
    if (compoundPrimaryKeys.size() > 0){
      List<Object> theBindVariables = new ArrayList<Object>();

      String theSql = "delete from " + this.tableName(o.getClass()) + " where ";

      // Get all of the fields that are involved in the compound keys and build the sql and get bind variables.
      for (Field compoundPrimaryKey : compoundPrimaryKeys){
        Object fieldValue = null;
        try {
          fieldValue = compoundPrimaryKey.get(o);
        } catch (Exception e) {
          throw new RuntimeException(e);
        } 
        theSql += GcPersistableHelper.columnName(compoundPrimaryKey) + " = ? and ";
        theBindVariables.add(fieldValue);
      }
      theSql = theSql.substring(0, theSql.length() - 4);

      // if versioned, only delete the version we loaded
      Field versionField = GcPersistableHelper.optimisticLockVersionField(o.getClass());
      theSql += optimisticLockWhereClause(versionField, o, theBindVariables);

      this.sql(theSql);
      this.bindVars(theBindVariables);
      int records = this.executeSql();

      optimisticLockCheckRecords(records, versionField, o, "delete");
    }

    if (o instanceof GcDbVersionable) {
      ((GcDbVersionable)o).dbVersionDelete();
    }
  }

  /**
   * if the class is versioned and optimistic locking is on, return the where clause part that checks
   * the version the object has (i.e. the version it was loaded with), and add the bind variable.
   * An unsaved version (null or negative, e.g. a manually assigned primary key object that was not loaded
   * from the db) is checked with "is null", so it will not blindly overwrite a versioned row.
   * @param versionField null if not versioned
   * @param o the object being updated or deleted
   * @param bindVariables add the version bind variable here
   * @return the sql to append, or empty string if no check
   */
  private static String optimisticLockWhereClause(Field versionField, Object o, List<Object> bindVariables) {
    if (versionField == null || !optimisticLocking) {
      return "";
    }
    Object currentVersion = null;
    try {
      currentVersion = versionField.get(o);
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
    String columnName = GcPersistableHelper.columnName(versionField);
    if (optimisticLockVersionUnsaved(versionField, o)) {
      return " and " + columnName + " is null ";
    }
    bindVariables.add(currentVersion);
    return " and " + columnName + " = ? ";
  }

  /**
   * if the class is versioned and optimistic locking is on, and no rows were affected, then someone else
   * changed or deleted the row since it was loaded, throw a stale exception
   * @param records number of rows updated or deleted
   * @param versionField null if not versioned
   * @param o the object being updated or deleted
   * @param action update or delete, for the message
   */
  private static void optimisticLockCheckRecords(int records, Field versionField, Object o, String action) {
    if (versionField == null || !optimisticLocking || records > 0) {
      return;
    }
    Object currentVersion = null;
    try {
      currentVersion = versionField.get(o);
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
    throw new GcStaleObjectException("Row was changed or deleted by someone else, cannot " + action + " "
        + o.getClass().getSimpleName() + " with " + GcPersistableHelper.columnName(versionField) + " " + currentVersion
        + ", reload and try again");
  }


  /**
   * Store the given objects to the database in one transaction - the object should have appropriate annotations from the PersistableX annotations.
   * @see GcPersistableClass - this annotation must be placed at the class level.
   * @see GcPersistableField these annotations may be placed at the method level depending on your needs.
   * @param <T> is the type to store.
   * @param objects are the object to store to the database.
   */
  public <T> void storeListToDatabase(final List<T> objects){
    storeBatchToDatabase(objects, 200);
  }


  /**
   * Store the given object to the database - the object should have appropriate annotations from the PersistableX annotations.
   * @see GcPersistableClass - this annotation must be placed at the class level.
   * @see GcPersistableField these annotations may be placed at the method level depending on your needs.
   * @param <T> is the type to store.
   * @param t is the object to store to the database.
   * @return true if stored and false if not
   */
  public <T> boolean storeToDatabase(T t){

    if (t instanceof GcDbVersionable) {
      
      // dont store
      if (!((GcDbVersionable)t).dbVersionDifferent()) {
        return false;
      }

    }

    if (!GrouperClientUtils.isBlank(this.sql)){
      throw new RuntimeException("Cannot use both sql and set an object to store.");
    }

    Map<String, Object> columnNamesAndValues = new HashMap<String, Object>();

    // Get the primary key.
    Field primaryKey = GcPersistableHelper.primaryKeyField(t.getClass());

    boolean defaultUpdate = GcPersistableHelper.defaultUpdate(t.getClass());

    boolean previouslyPersisted = false;
    
    try{
      
      // if versioned (optimistic locking), the version decides insert vs update like hibernate does:
      // an unsaved version (null or negative) is new.  This saves the select that isPreviouslyPersisted() does
      // for manually assigned primary keys, and a stale update never falls back to an insert (defaultUpdate)
      Field versionField = GcPersistableHelper.optimisticLockVersionField(t.getClass());
      if (versionField != null) {
        previouslyPersisted = !optimisticLockVersionUnsaved(versionField, t);
      } else if (defaultUpdate) {
        previouslyPersisted = true;
      } else {
        previouslyPersisted = isPreviouslyPersisted(t);
      }

      boolean keepPrimaryKeyColumns = t instanceof GcSqlAssignPrimaryKey && !previouslyPersisted;
      
      if (keepPrimaryKeyColumns) {
        ((GcSqlAssignPrimaryKey)t).gcSqlAssignNewPrimaryKeyForInsert();
      }

      // let the bean set context id, timestamps, etc before the field values are read.
      // unversioned defaultUpdate tries an update first, and calls this again if it falls back to insert
      if (t instanceof GcDbAccessLifecycle) {
        ((GcDbAccessLifecycle)t).dbPreStore(!previouslyPersisted);
      }

      // Get column names and values
      for (Field field: GcPersistableHelper.heirarchicalFields(t.getClass())){
        field.setAccessible(true);
        // We are putting everything in here except the primary key because we may have to go out and get a primary key shortly
        // unless the primary key is manually assigned, in which case it can go in here.
        if ((primaryKey == null && GcPersistableHelper.isPersist(field, t.getClass())) || ( GcPersistableHelper.isPersist(field, t.getClass()) && (keepPrimaryKeyColumns || GcPersistableHelper.primaryKeyManuallyAssigned(primaryKey) || !GcPersistableHelper.isPrimaryKey(field)))){
          columnNamesAndValues.put(GcPersistableHelper.columnName(field), GcDbTypedNull.convertNullForBind(field.getType(), field.get(t)));
        }
      }

      // Update if we are already saved.

      // versioned defaultUpdate classes already decided insert vs update above, and must not
      // fall back to insert when 0 rows are updated (that means stale, not new)
      if (defaultUpdate && versionField == null) {
        try {
          int records = this.storeToDatabaseUpdateHelper(t, columnNamesAndValues, primaryKey);
          if (records == 0) {
            throw new RuntimeException("");
          }
        } catch (RuntimeException re) {
          if (LOG.isDebugEnabled()) {
            LOG.debug("Error trying to update a defaultUpdate record: " + t, re);
          }

          // it is an insert after all, tell the bean, and re-read the values it might have changed
          if (t instanceof GcDbAccessLifecycle) {
            ((GcDbAccessLifecycle)t).dbPreStore(true);
            for (Field field: GcPersistableHelper.heirarchicalFields(t.getClass())){
              String columnName = GcPersistableHelper.columnName(field);
              if (columnNamesAndValues.containsKey(columnName)) {
                columnNamesAndValues.put(columnName, GcDbTypedNull.convertNullForBind(field.getType(), field.get(t)));
              }
            }
          }
          this.storeToDatabaseInsertHelper(t, columnNamesAndValues, primaryKey, keepPrimaryKeyColumns);
        }
      } else {
        if (previouslyPersisted){
          this.storeToDatabaseUpdateHelper(t, columnNamesAndValues, primaryKey);
        } else {

          // new versioned rows start at version 0.  Only set it on the object after the insert works,
          // so a failed insert does not leave the object looking previously persisted
          boolean setInitialVersion = versionField != null && optimisticLockVersionUnsaved(versionField, t);
          if (setInitialVersion) {
            columnNamesAndValues.put(GcPersistableHelper.columnName(versionField), 0L);
          }
          this.storeToDatabaseInsertHelper(t, columnNamesAndValues, primaryKey, keepPrimaryKeyColumns);
          if (setInitialVersion) {
            versionField.set(t, 0L);
          }
        }
      }

      if (t instanceof GcDbVersionable) {
        ((GcDbVersionable)t).dbVersionReset();
      }
      return true;
    } catch (GcStaleObjectException gsoe) {
      // dont wrap so callers can catch it
      throw gsoe;
    } catch (Exception e){
      throw new RuntimeException(e);
    }
  }

  /**
   * if the version field value means the object has not been stored: null or negative
   * (Grouper objects start with hibernateVersionNumber -1)
   * @param versionField
   * @param o
   * @return true if unsaved
   */
  private static boolean optimisticLockVersionUnsaved(Field versionField, Object o) {
    Object version = null;
    try {
      version = versionField.get(o);
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
    return version == null || ((Number)version).longValue() < 0;
  }

  /**
   * Insert into the database
   * @see GcPersistableClass - this annotation must be placed at the class level.
   * @see GcPersistableField these annotations may be placed at the method level depending on your needs.
   * @param <T> is the type to store.
   * @param t is the object to store to the database.
   */
  private <T> void storeToDatabaseInsertHelper(T t, Map<String, Object> columnNamesAndValues, Field primaryKey, boolean keepPrimaryKeyColumns){

    Object primaryKeyValue = null;
    List<Object> bindVarstoUse = new ArrayList<Object>();
    StringBuilder sqlToUse = new StringBuilder();
    try{
      
      // Else insert.
      sqlToUse.append(" insert into ").append(this.tableName(t.getClass())).append(" ( ");
      StringBuilder bindVarString = new StringBuilder("values (");
      for (String columnName : columnNamesAndValues.keySet()){
        sqlToUse.append(columnName + ",");
        bindVarString.append("?,");
        bindVarstoUse.add(columnNamesAndValues.get(columnName));
      }

      // Get a primary key from the sequence if it is not manually assigned.
      if (!keepPrimaryKeyColumns && primaryKey != null && !GcPersistableHelper.primaryKeyManuallyAssigned(primaryKey) && !GcPersistableHelper.findPersistableClassAnnotation(t.getClass()).hasNoPrimaryKey()){

        sqlToUse.append(GcPersistableHelper.columnName(primaryKey));
        sqlToUse.append(") ");

        primaryKeyValue = new GcDbAccess()
            .connection(this.connection)
            .sql(" select " + GcPersistableHelper.primaryKeySequenceName(primaryKey) + ".nextval from dual")
            .select(primaryKey.getType());

        bindVarstoUse.add(primaryKeyValue);
        bindVarString.append("?) ");

      } else {
        sqlToUse = new StringBuilder(GrouperClientUtils.removeEnd(sqlToUse.toString(), ",") + ") ");
        bindVarString = new StringBuilder(GrouperClientUtils.removeEnd(bindVarString.toString(), ",") + ") ");
      }


      sqlToUse.append(bindVarString);

      // Execute the insert or update.
      this.sql(sqlToUse.toString());
      this.bindVars(bindVarstoUse);
      this.executeSql();

      // Set the primary key if it was an insert and we grabbed a new one.
      if (primaryKeyValue != null){
        boundDataConversion.setFieldValue(t, primaryKey, primaryKeyValue);
      }

    } catch (Exception e){
      throw new RuntimeException(e);
    }
  }

  /**
   * Update the database
   * @see GcPersistableClass - this annotation must be placed at the class level.
   * @see GcPersistableField these annotations may be placed at the method level depending on your needs.
   * @param <T> is the type to store.
   * @param t is the object to store to the database.
   */
  private <T> int storeToDatabaseUpdateHelper(T t, Map<String, Object> columnNamesAndValues, Field primaryKey){

    List<Object> bindVarstoUse = new ArrayList<Object>();

    List<Field> compoundPrimaryKeys =  GcPersistableHelper.compoundPrimaryKeyFields(t.getClass());

    try{

      // versioned classes know from the version (no select)
      Field versionField = GcPersistableHelper.optimisticLockVersionField(t.getClass());

      // TODO follow up: for unversioned classes this repeats the isPreviouslyPersisted() that storeToDatabase()
      // just did (an extra select per update for manually assigned primary keys), and the column map below
      // rebuilds the one storeToDatabase() already built.  Could pass previouslyPersisted in from the caller
      boolean previouslyPersisted = versionField != null ? !optimisticLockVersionUnsaved(versionField, t) : isPreviouslyPersisted(t);

      boolean keepPrimaryKeyColumns = t instanceof GcSqlAssignPrimaryKey && !previouslyPersisted;
      
      if (keepPrimaryKeyColumns) {
        ((GcSqlAssignPrimaryKey)t).gcSqlAssignNewPrimaryKeyForInsert();
      }
      
      // Get column names and values
      for (Field field: GcPersistableHelper.heirarchicalFields(t.getClass())){
        field.setAccessible(true);
        // We are putting everything in here except the primary key because we may have to go out and get a primary key shortly
        // unless the primary key is manually assigned, in which case it can go in here.
        if ((primaryKey == null && GcPersistableHelper.isPersist(field, t.getClass())) || ( GcPersistableHelper.isPersist(field, t.getClass()) && (keepPrimaryKeyColumns || GcPersistableHelper.primaryKeyManuallyAssigned(primaryKey) || !GcPersistableHelper.isPrimaryKey(field)))){
          columnNamesAndValues.put(GcPersistableHelper.columnName(field), GcDbTypedNull.convertNullForBind(field.getType(), field.get(t)));
        }
      }

      // if versioned, set the version column to the next version.  The where clause below checks the current one
      Long newVersion = null;
      if (versionField != null) {
        newVersion = optimisticLockVersionUnsaved(versionField, t) ? 0L : ((Number)versionField.get(t)).longValue() + 1;
        columnNamesAndValues.put(GcPersistableHelper.columnName(versionField), newVersion);
      }

      StringBuilder sqlToUse = new StringBuilder();

      // Update if we are already saved.
      sqlToUse.append(" update ").append(this.tableName(t.getClass())).append(" set ");
      for (String columnName : columnNamesAndValues.keySet()){
        sqlToUse.append(" ").append(columnName).append(" = ?, ");
        bindVarstoUse.add(columnNamesAndValues.get(columnName));
      }
      sqlToUse = new StringBuilder(GrouperClientUtils.removeEnd(sqlToUse.toString(), ", "));


      if (primaryKey != null){
        sqlToUse.append(" where ").append(GcPersistableHelper.columnName(primaryKey)).append(" = ? ");
        bindVarstoUse.add(primaryKey.get(t));
      } else if (compoundPrimaryKeys.size() > 0){

        sqlToUse.append(" where ");

        // Get all of the fields that are involved in the compound keys and build the sql and get bind variables.
        for (Field compoundPrimaryKey : compoundPrimaryKeys){
          Object fieldValue = null;
          try {
            fieldValue = compoundPrimaryKey.get(t);
          } catch (Exception e) {
            throw new RuntimeException(e);
          } 
          sqlToUse.append(GcPersistableHelper.columnName(compoundPrimaryKey)).append(" = ? and ");
          bindVarstoUse.add(fieldValue);
        }
        sqlToUse = new StringBuilder( sqlToUse.substring(0, sqlToUse.length() - 4));
      }

      // if versioned, only update the version we loaded
      sqlToUse.append(optimisticLockWhereClause(versionField, t, bindVarstoUse));

      // Execute the insert or update.
      this.sql(sqlToUse.toString());
      this.bindVars(bindVarstoUse);
      int records = this.executeSql();

      // 0 rows with a version check means someone else changed or deleted it
      optimisticLockCheckRecords(records, versionField, t, "update");

      // only move the object to the new version if the row was updated
      if (versionField != null && records > 0) {
        versionField.set(t, newVersion);
      }
      return records;

    } catch (GcStaleObjectException gsoe) {
      // dont wrap so callers can catch it
      throw gsoe;
    } catch (Exception e){
      throw new RuntimeException(e);
    }
  }


  
  /**
   * <pre>Store the given objects to the database in a batch - 
   * the objects should have appropriate annotations from the PersistableX annotations.
   * You cannot have both inserts and updates in the list of objects to store; they MUST all have the 
   * same action (insert or update) being taken against them as jdbc statements supoprt mutliple
   * sqls in a batch but do not support bind variables when using this capability.</pre>
   * @param <T> is the type to store.
   * @see GcPersistableClass - this annotation must be placed at the class level.
   * @see GcPersistableField these annotations may be placed at the method level depending on your needs.
   * @param objects is the list of objects to store to the database.
   * @param batchSize is the size of the batch to insert or update in.
   * @return number of changes
   */
  public <T> int storeBatchToDatabase(final List<T> objects, final int batchSize){
    return storeBatchToDatabase(objects, batchSize, false);
  }

  /**
   * <pre>Store the given objects to the database in a batch - 
   * the objects should have appropriate annotations from the PersistableX annotations.
   * You cannot have both inserts and updates in the list of objects to store; they MUST all have the 
   * same action (insert or update) being taken against them as jdbc statements supoprt mutliple
   * sqls in a batch but do not support bind variables when using this capability.</pre>
   * @param <T> is the type to store.
   * @see GcPersistableClass - this annotation must be placed at the class level.
   * @see GcPersistableField these annotations may be placed at the method level depending on your needs.
   * @param objects is the list of objects to store to the database.
   * @param batchSize is the size of the batch to insert or update in. e.g. GrouperClientConfig.retrieveConfig().propertyValueInt("grouperClient.syncTableDefault.maxBindVarsInSelect", 900)
   * @return number of changes
   */
  public <T> int storeBatchToDatabase(final Collection<T> objects, final int batchSize){
    if (GrouperClientUtils.length(objects) == 0) {
      return 0;
    }
    
    if (objects instanceof List) {
      return storeBatchToDatabase((List<T>)objects, batchSize);
    }
    
    return storeBatchToDatabase(new ArrayList<>(objects), batchSize, false);
  }

  /**
   * <pre>Store the given objects to the database in a batch - 
   * the objects should have appropriate annotations from the PersistableX annotations.
   * You cannot have both inserts and updates in the list of objects to store; they MUST all have the 
   * same action (insert or update) being taken against them as jdbc statements supoprt mutliple
   * sqls in a batch but do not support bind variables when using this capability.</pre>
   * @see GcPersistableClass - this annotation must be placed at the class level.
   * @see GcPersistableField these annotations may be placed at the method level depending on your needs.
   * @param <T> is the type being stored.
   * @param objects is the list of objects to store to the database.
   * @param batchSize is the size of the batch to insert or update in.
   * @param omitPrimaryKeyPopulation if you DON'T need primary keys populated into your objects, you can set this and save some query time since
   * we will just set the primary key population as "some_sequence.nextval" instead of selecting it manually before storing the object.
   * @return number of objects changed
   */
  public <T> int storeBatchToDatabase(List<T> objects, final int batchSize, final boolean omitPrimaryKeyPopulation){

    if (objects == null || objects.size() == 0){
      return 0;
    }

    // batch row counts are not reliable on all drivers (e.g. oracle SUCCESS_NO_INFO) so the per row
    // optimistic locking check cannot be done here.  Store versioned objects one at a time with storeToDatabase()
    for (T t : objects) {
      if (t != null && GcPersistableHelper.optimisticLockVersionField(t.getClass()) != null) {
        throw new RuntimeException("Class " + t.getClass().getName() + " has an optimisticLockVersion field, "
            + "batch store is not supported, use storeToDatabase() for each object");
      }
    }

    // if we are checking db version, check that
    if (GrouperClientUtils.length(objects) > 0) {
      List<T> newList = new ArrayList<T>();
      for (T t : objects) {
        if (t instanceof GcDbVersionable) {
          if (((GcDbVersionable)t).dbVersionDifferent()) {
            newList.add(t);
          }
        } else {
          newList.add(t);
        }
      }
      objects = newList;
    }

    if (objects == null || objects.size() == 0){
      return 0;
    }

    if (objects.iterator().next() instanceof GcSqlAssignPrimaryKey) {
      
      List<T> objectsToInsert = new ArrayList<T>();
      List<T> objectsToUpdate = new ArrayList<T>();
      
      int changes = 0;
      
      Field primaryKey = GcPersistableHelper.primaryKeyField(objects.get(0).getClass());
      for (T t : objects) {
        Object primaryKeyValue = GrouperClientUtils.fieldValue(primaryKey, t);
        boolean isInsert = primaryKeyValue == null || (primaryKeyValue instanceof Long && ((Long)primaryKeyValue).longValue() == -1L);
        if (isInsert) {
          objectsToInsert.add(t);
        } else {
          objectsToUpdate.add(t);
        }
      }
      if (objectsToInsert.size() > 0) {
        changes += this.storeBatchToDatabaseHelper(objectsToInsert, batchSize, omitPrimaryKeyPopulation);
      }
      if (objectsToUpdate.size() > 0) {
        changes += this.storeBatchToDatabaseHelper(objectsToUpdate, batchSize, omitPrimaryKeyPopulation);
      }
      return changes;
    }
    return this.storeBatchToDatabaseHelper(objects, batchSize, omitPrimaryKeyPopulation);
    
  }

  /**
   * <pre>Store the given objects to the database in a batch - 
   * the objects should have appropriate annotations from the PersistableX annotations.
   * You cannot have both inserts and updates in the list of objects to store; they MUST all have the 
   * same action (insert or update) being taken against them as jdbc statements supoprt mutliple
   * sqls in a batch but do not support bind variables when using this capability.</pre>
   * @see GcPersistableClass - this annotation must be placed at the class level.
   * @see GcPersistableField these annotations may be placed at the method level depending on your needs.
   * @param <T> is the type being stored.
   * @param objects is the list of objects to store to the database.
   * @param batchSize is the size of the batch to insert or update in.
   * @param omitPrimaryKeyPopulation if you DON'T need primary keys populated into your objects, you can set this and save some query time since
   * we will just set the primary key population as "some_sequence.nextval" instead of selecting it manually before storing the object.
   * @return number of objects changed
   */
  private <T> int storeBatchToDatabaseHelper(List<T> objects, final int batchSize, final boolean omitPrimaryKeyPopulation){

    final List<T> OBJECTS = objects;
  
    final List<T> objectsToStore = new ArrayList<T>();
    final List<T> objectsToReturn = new ArrayList<T>();
  
    this.callbackTransaction(new GcTransactionCallback<Boolean>() {
  
      @Override
      public Boolean callback(GcDbAccess dbAccessForStorage) {
  
        for (int i=0; i < OBJECTS.size(); i++){
          
          // Add it.
          objectsToStore.add(OBJECTS.get(i));
  
          // If we have one batch or are at the end, store it.
          if (objectsToStore.size() >= batchSize || i == OBJECTS.size() -1){
            dbAccessForStorage.storeBatchToDatabase(objectsToStore, omitPrimaryKeyPopulation);
            objectsToReturn.addAll(objectsToStore);
            objectsToStore.clear();
          }
        }
  
        return null;
      }
    });
  
    int existingLength = objects.size();
    objects.clear();
    objects.addAll(objectsToReturn);
    if (objects.size() != existingLength){
      throw new RuntimeException("There should have been " + existingLength + " objects returned but there are only " + objects.size() + "!");
    }
    return objects.size();
  }

  /**
   * <pre>Store the given objects to the database in a batch - 
   * the objects should have appropriate annotations from the PersistableX annotations.
   * You cannot have both inserts and updates in the list of objects to store; they MUST all have the 
   * same action (insert or update) being taken against them as jdbc statements supoprt mutliple
   * sqls in a batch but do not support bind variables when using this capability.</pre>
   * @param <T> is the type being stored.
   * @see GcPersistableClass - this annotation must be placed at the class level.
   * @see GcPersistableField these annotations may be placed at the method level depending on your needs.
   * @param objects is the list of objects to store to the database.
   */
  private <T> void storeBatchToDatabase(List<T> objects){
    storeBatchToDatabase(objects, false);
  }

  /**
   * <pre>Store the given objects to the database in a batch - 
   * the objects should have appropriate annotations from the PersistableX annotations.
   * You cannot have both inserts and updates in the list of objects to store; they MUST all have the 
   * same action (insert or update) being taken against them as jdbc statements supoprt mutliple
   * sqls in a batch but do not support bind variables when using this capability.</pre>
   * @param <T> is the type being stored.
   * @see GcPersistableClass - this annotation must be placed at the class level.
   * @see GcPersistableField these annotations may be placed at the method level depending on your needs.
   * @param objects is the list of objects to store to the database.
   * @param omitPrimaryKeyPopulation if you DON'T need primary keys populated into your objects, you can set this and save some query time since
   * we will just set the primary key population as "some_sequence.nextval" instead of selecting it manually before storing the object.
   */
  private <T> void storeBatchToDatabase(List<T> objects, boolean omitPrimaryKeyPopulation){
    
    if (objects == null || objects.size() == 0) {
      return;
    }
    
    if ((GrouperClientUtils.length(objects) > 0) && GcPersistableHelper.defaultUpdate(objects.get(0).getClass())) {
      RuntimeException runtimeException = null;
      try {
        
        storeBatchToDatabaseHelper(objects, omitPrimaryKeyPopulation);
        
      } catch (RuntimeException re) {
        for (T object : objects) {
          try {
            storeToDatabase(object);
          } catch (RuntimeException re2 ) {
            LOG.error("error storing objects", re2);
            runtimeException = re2;
          }
        }
        if (runtimeException != null) {
          throw runtimeException;
        }
      }
      
    } else {
      Savepoint savepoint = null;
      if (this.retryBatchStoreFailures) {
        // set savepoint in case we get an error and need to retry
        try {
          savepoint = this.connection.setSavepoint();
        } catch (SQLException e) {
          throw new RuntimeException("Failed to set savepoint", e);
        }
      }
      
      try {
        storeBatchToDatabaseHelper(objects, omitPrimaryKeyPopulation);
      } catch (RuntimeException re) {
        if (!this.retryBatchStoreFailures) {
          throw re;
        }
        
        if (objects.size() == 1) {
          if (this.ignoreRetriedBatchStoreFailures) {
            LOG.warn("Failed to store object: " + objects.get(0), re);
            
            try {
              this.connection.rollback(savepoint);
            } catch (SQLException e) {
              throw new RuntimeException("Failed to rollback to savepoint", e);
            }
            
            return;
          } else {
            throw re;
          }
        }
        
        int newBatchSize = 50;
        if (objects.size() <= 50) {
          newBatchSize = 1;
        }
        
        try {
          this.connection.rollback(savepoint);
        } catch (SQLException e) {
          throw new RuntimeException("Failed to rollback to savepoint", e);
        }
        
        int numberOfBatches = GrouperClientUtils.batchNumberOfBatches(objects, newBatchSize, true);
        for (int batchIndex = 0; batchIndex < numberOfBatches; batchIndex++) {
          this.sql(null);
          this.batchBindVars(null);
          
          List<?> objectsNewBatch = GrouperClientUtils.batchList(objects, newBatchSize, batchIndex);
          storeBatchToDatabase(objectsNewBatch, omitPrimaryKeyPopulation);
        }
      }
    }
    
  }
  
  /**
   * <pre>Store the given objects to the database in a batch - 
   * the objects should have appropriate annotations from the PersistableX annotations.
   * You cannot have both inserts and updates in the list of objects to store; they MUST all have the 
   * same action (insert or update) being taken against them as jdbc statements supoprt mutliple
   * sqls in a batch but do not support bind variables when using this capability.</pre>
   * @param <T> is the type being stored.
   * @see GcPersistableClass - this annotation must be placed at the class level.
   * @see GcPersistableField these annotations may be placed at the method level depending on your needs.
   * @param objects is the list of objects to store to the database.
   * @param omitPrimaryKeyPopulation if you DON'T need primary keys populated into your objects, you can set this and save some query time since
   * we will just set the primary key population as "some_sequence.nextval" instead of selecting it manually before storing the object.
   */
  private <T> void storeBatchToDatabaseHelper(List<T> objects, boolean omitPrimaryKeyPopulation){

    // No data nothing to do.
    if (objects == null || objects.size() == 0){
      return;
    }

    // We only want to formulate insert or update sql one time.
    String insertSql = null;
    String updateSql = null;
    boolean updateSqlInitialized = false;
    boolean insertSqlInitialized = false;

    if (!GrouperClientUtils.isBlank(this.sql)){
      throw new RuntimeException("Cannot use both sql and set objects to store.");
    }

    // Get the primary key or primary keys.
    Field primaryKey = GcPersistableHelper.primaryKeyField(objects.get(0).getClass());

    // Get any compound primary keys
    List<Field> compoundPrimaryKeys =  GcPersistableHelper.compoundPrimaryKeyFields(objects.get(0).getClass());

    // Get a list of all fields in the class.
    List<Field> allFields = GcPersistableHelper.heirarchicalFields(objects.get(0).getClass());
    
    // Create a map indicating which fields are to be included as bind variables.
    Map<Field, Boolean> fieldAndIncludeStatuses = new HashMap<Field, Boolean>();
    
    // Get field and the status of inclusion.
    for (Field field : allFields){
      field.setAccessible(true);
      // We are putting everything in here except the primary key because we may have to go out and get a primary key shortly
      // unless the primary key is manually assigned, in which case it can go in here.
      boolean persistField = GcPersistableHelper.isPersist(field, objects.get(0).getClass());
      boolean primaryKeyNullAndPersistField = primaryKey == null && persistField;
      boolean primaryKeyManuallyAssignedOrNotPrimaryKey = objects.get(0) instanceof GcSqlAssignPrimaryKey 
          || !GcPersistableHelper.isPrimaryKey(field) || GcPersistableHelper.primaryKeyManuallyAssigned(primaryKey);
      if (primaryKeyNullAndPersistField || ( persistField && primaryKeyManuallyAssignedOrNotPrimaryKey)){
        fieldAndIncludeStatuses.put(field, true);
      } else {
        fieldAndIncludeStatuses.put(field, false);
      }
    }
    
    try{


      // List of lists of bind variables.
      List<List<Object>> listsOfBindVars = new ArrayList<List<Object>>();

      // Store the primary keys back to the object after we save successfully.
      Map<Integer, Object> indexOfObjectAndPrimaryKeyToSet = new HashMap<Integer, Object>();
      
      List<Object> objectsToCheckIfPreviouslyPersisted = new ArrayList<>();
      for (Object object : objects){
        if (!(object instanceof GcSqlAssignPrimaryKey) && !this.isInsert) {
          objectsToCheckIfPreviouslyPersisted.add(object);
        }
      }
      
      Map<Object, Boolean> isPreviouslyPersisted = isPreviouslyPersisted(objectsToCheckIfPreviouslyPersisted);
      
      int objectIndex = 0;

      for (Object object : objects){
        
        Map<String, Object> columnNamesAndValues = new HashMap<String, Object>();

        boolean gcSqlAssignPrimaryKey = false;
        
        Boolean isInsert = null;
        
        if (object instanceof GcSqlAssignPrimaryKey) {
          Object primaryKeyValue = primaryKey.get(object);
          isInsert = primaryKeyValue == null || (primaryKeyValue instanceof Long && ((Long)primaryKeyValue).longValue() == -1L);
          if (isInsert) {
            ((GcSqlAssignPrimaryKey)object).gcSqlAssignNewPrimaryKeyForInsert();
            gcSqlAssignPrimaryKey = true;
          }
        }
        
        // Update if we are already saved.
        Boolean isUpdate = null;
        if (isInsert != null) {
          isUpdate = !isInsert;
        } else {
          if (this.isInsert) {
            isUpdate = false;
          } else {
            isUpdate = isPreviouslyPersisted.get(object);
          }
        }

        // let the bean set context id, timestamps, etc before the field values are read
        if (object instanceof GcDbAccessLifecycle) {
          ((GcDbAccessLifecycle)object).dbPreStore(!isUpdate);
        }

        // Get column names and values
        for (Field field : allFields){
          if (fieldAndIncludeStatuses.get(field)){
            // a null byte[] binds as a typed binary null, see GcDbTypedNull
            columnNamesAndValues.put(GcPersistableHelper.columnName(field), GcDbTypedNull.convertNullForBind(field.getType(), field.get(object)));
          }
        }

        // The bind vars for the given object.
        List<Object> bindVarstoUse = new ArrayList<Object>();

        if (isUpdate){

          // Create the sql.
          if (!updateSqlInitialized){
            updateSql =  " update " + this.tableName(object.getClass()) + " set ";
            for (String columnName : columnNamesAndValues.keySet()){
              updateSql += " " + columnName + " = ?, " ;
            }
            updateSql = GrouperClientUtils.removeEnd(updateSql, ", ");
          }

          // Populate the bind vars.
          for (String columnName : columnNamesAndValues.keySet()){
            bindVarstoUse.add(columnNamesAndValues.get(columnName));
          }

          // If there is a primary key add that statement.
          if (primaryKey != null){
            if (!updateSqlInitialized){
              updateSql += " where " + GcPersistableHelper.columnName(primaryKey) + " = ? ";
            }
            bindVarstoUse.add(primaryKey.get(object));
          } else if (compoundPrimaryKeys.size() > 0){

            // There are multiple primary keys.
            if (!updateSqlInitialized){
              updateSql += " where ";
            }

            // Get all of the fields that are involved in the compound keys and build the sql and get bind variables.
            for (Field compoundPrimaryKey : compoundPrimaryKeys){
              Object fieldValue = null;
              try {
                fieldValue = compoundPrimaryKey.get(object);
                bindVarstoUse.add(fieldValue);
              } catch (Exception e) {
                throw new RuntimeException(e);
              } 
              if (!updateSqlInitialized){
                updateSql += GcPersistableHelper.columnName(compoundPrimaryKey) + " = ? and ";
              }
            }
            if (!updateSqlInitialized){
              updateSql = updateSql.substring(0, updateSql.length() - 4);
            }
          }

          // Store the fact that we made the sql and store the bind vars and sql.
          updateSqlInitialized = true;
          listsOfBindVars.add(bindVarstoUse);

        } else {

          // Else insert.
          String bindVarString = "";
          if (!insertSqlInitialized){
            insertSql =  " insert into " + this.tableName(object.getClass()) + " ( ";
            bindVarString = "values (";
            for (String columnName : columnNamesAndValues.keySet()){
              insertSql +=  columnName + "," ;
              bindVarString += "?,";
            }
          }

          for (String columnName : columnNamesAndValues.keySet()){
            bindVarstoUse.add(columnNamesAndValues.get(columnName));
          }

          // Get a primary key from the sequence if it is not manually assigned.
          if (!gcSqlAssignPrimaryKey && primaryKey != null && !GcPersistableHelper.primaryKeyManuallyAssigned(primaryKey) && !GcPersistableHelper.findPersistableClassAnnotation(object.getClass()).hasNoPrimaryKey()){

            // Make the sql.
            if (!insertSqlInitialized){
              insertSql += GcPersistableHelper.columnName(primaryKey);
              insertSql += ") ";
              if (!omitPrimaryKeyPopulation){
                bindVarString += "?) ";
              } else {
                bindVarString += GcPersistableHelper.primaryKeySequenceName(primaryKey) + ".nextval) ";
              }
            }

            // Get the primary key.
            if (!omitPrimaryKeyPopulation){
              Object primaryKeyValue = new GcDbAccess()
                  .connection(this.connection)
                  .sql(" select " + GcPersistableHelper.primaryKeySequenceName(primaryKey) + ".nextval from dual")
                  .select(primaryKey.getType().getClass());
              bindVarstoUse.add(primaryKeyValue);
              indexOfObjectAndPrimaryKeyToSet.put(objectIndex, primaryKeyValue);
            }

          } else {
            if (!insertSqlInitialized){
              insertSql = GrouperClientUtils.removeEnd(insertSql, ",") + ") ";
              bindVarString = GrouperClientUtils.removeEnd(bindVarString, ",") + ") ";
            }
          }

          if (!insertSqlInitialized){
            insertSql += bindVarString;
          }

          // Store the fact that we made the sql and store the bind vars and sql.
          insertSqlInitialized = true;
          listsOfBindVars.add(bindVarstoUse);
        }

        objectIndex++;
      }


      // See which sql we need to send it.
      if (updateSql != null && insertSql != null){
        throw new RuntimeException("It is not possible to mix updates and inserts in one batch; Statement supports it but not with bind variables so we do not support it.");
      } else if (updateSql == null && insertSql == null){
        throw new RuntimeException("No sql was created!");
      } 


      // Execute the sql.
      this.batchBindVars(listsOfBindVars);
      this.sql(updateSql != null ? updateSql : insertSql);
      this.executeBatchSql();
      this.sql(null);
      this.batchBindVars(null);

      // Set the primary keys if there were inserts and we got new ones.
      for (Integer objectIndexInList : indexOfObjectAndPrimaryKeyToSet.keySet()){
        boundDataConversion.setFieldValue(objects.get(objectIndexInList), primaryKey, indexOfObjectAndPrimaryKeyToSet.get(objectIndexInList));
      }

      for (T t : objects) {
        if (t instanceof GcDbVersionable) {
          ((GcDbVersionable)t).dbVersionReset();
        }
      }
      
    } catch (Exception e){
      throw new RuntimeException(e);
    }
  }


  /**
   * <pre>For each row of a given resultset, hydrate an object and pass it to the callback.</pre>
   * @param <T>
   * @param clazz is the type of thing passed to the entity callback.
   * @param entityCallback is the callback object that receives this dbAccess with a session set up. 
   */
  public <T> void callbackEntity(Class<T> clazz, GcEntityCallback<T> entityCallback){
    selectList(clazz, entityCallback);
  }




  /**
   * <pre>Use a transaction for all calls that happen within this callback. Upon success with no exceptions thrown,
   * commit is called automatically. Upon failure, rollback it called. You may also call dbAccess.setTransactionEnd()
   * within the callback block.</pre>
   * @param <T>  is the type of thing being returned.
   * @param transactionCallback is the callback object that receives this dbAccess with a session set up. 
   * @return the thing that you want to return.
   */
  public <T> T callbackTransaction(GcTransactionCallback<T> transactionCallback){
    long startNanos = System.nanoTime();

    ConnectionBean connectionBean = null;
    
    try{

      connectionBean = connection(true, true, this.connectionName, this.connectionProvided, this.connection);
      
      // Make a new connection.
      this.connection = connectionBean.getConnection();

      // Execute sub logic.
      T t = transactionCallback.callback(this);

      ConnectionBean.transactionEnd(connectionBean, GcTransactionEnd.commit, true, true, true);
      
      return t;

    } catch (Exception e){
      ConnectionBean.transactionEnd(connectionBean, GcTransactionEnd.rollback, true, true, true);
      throw new RuntimeException(e);
    } finally {
      ConnectionBean.closeIfStarted(connectionBean);
      GrouperClientUtils.performanceTimingAllDuration(GrouperClientUtils.PERFORMANCE_LOG_LABEL_SQL, System.nanoTime()-startNanos);

    }
    
  }

  /**
   * Select a map of something from the database - set sql() before calling - this will return a map with column name and column value - this should only select one row from the database.
   * @param keyClass is the class of the key.
   * @param valueClass is the class of the value.
   * @param <K> 
   * @param <V> 
   * @return the map or null if nothing is found..
   */
  @SuppressWarnings({ "unchecked", "rawtypes" })
  public <K, V> Map<K,V>  selectMap(Class<K> keyClass, Class<V> valueClass){

    List<Map> list = selectList(Map.class);
    if (list.size() == 0){
      return null;
    }

    if (list.size() > 1){
      throw new RuntimeException("Only one object expected but " + list.size() + " were returned for sql " + this.sql);
    }

    // If it is  a map with a string key, we'll be nice and put it into a case ignore map to make it easier on people.
    if (keyClass.equals(String.class)){
      Map mapToReturn = new GcCaseIgnoreHashMap();
      for (Object key : list.get(0).keySet()){
        mapToReturn.put(String.valueOf(key), boundDataConversion.getFieldValue(valueClass, list.get(0).get(key)));
      }
      return mapToReturn;
    }

    // Else just make sure that the data conversion from the database happens.
    Map mapToReturn = new HashMap<K, V>();
    for (Object key : list.get(0).keySet()){
      mapToReturn.put(key, boundDataConversion.getFieldValue(valueClass, list.get(0).get(key)));
    }
    return mapToReturn;
  }




  /**
   * Select a map of two column values from the database - set sql() before calling - the first column in the sql will be used for  the map keys and the second will be used for the map values.
   * @param keyClass is the class of the key.
   * @param valueClass is the class of the value.
   * @param <K> 
   * @param <V> 
   * @return the map or null if nothing is found..
   */
  @SuppressWarnings({ "unchecked", "rawtypes" })
  public <K, V> Map<K,V>  selectMapMultipleRows(Class<K> keyClass, Class<V> valueClass){

    List<Map> list = selectList(Map.class);
    if (list.size() == 0){
      return null;
    }

    Iterator columnNames = list.get(0).keySet().iterator();
    Object keyName = columnNames.next();
    Object valueName = columnNames.next();


    // Else just make sure that the data conversion from the database happens.
    Map<K, V> mapToReturn = new HashMap<K, V>();
    for (Map theMap : list){
      mapToReturn.put((K)theMap.get(keyName), boundDataConversion.getFieldValue(valueClass, theMap.get(valueName)));
    }
    return mapToReturn;
  }




  /**
   * Select a map of rows from the database with column name as key and valueClass as value (should be Object if types differ)  from the database - set sql() before calling
   * Example: select first_name, last_name, middle_name from person where rownum < 3:
   * 
   * List(0)
   * Map key      Map value
   * first_name   Fred
   * last_name    Jones
   * middle_name  Percival
   * List(1)
   * Map key      Map value
   * first_name   Jeanette
   * last_name    Shawna
   * middle_name  Percival
   * </pre>
   * 
   * @return the map or null if nothing is found..
   */
  @SuppressWarnings({ "unchecked", "rawtypes" })
  public List<GcCaseIgnoreHashMap>  selectListMap(){

    List<Map> list = selectList(Map.class);

    // Be nice and put it into a case ignore map to make it easier on people.
    List<GcCaseIgnoreHashMap> newList = new ArrayList<GcCaseIgnoreHashMap>();
    for (Map map : list){
      GcCaseIgnoreHashMap mapToReturn= new GcCaseIgnoreHashMap();
      mapToReturn.putAll(map);
      newList.add(mapToReturn);
    }

    return newList;
  }


  /**
   * <pre>Select a map of key : column name and value : column value from the database - set sql() before calling.
   * Example: select first_name, last_name, middle_name from person:
   * Map key      Map value
   * first_name   Fred
   * last_name    Jones
   * middle_name  Percival
   * </pre>
   * @return the map or null if nothing is found..
   */
  public GcCaseIgnoreHashMap selectMapMultipleColumnsOneRow(){

    List<GcCaseIgnoreHashMap> caseIgnoreHashMaps = selectListMap();

    if (caseIgnoreHashMaps.size() > 1){
      throw new RuntimeException("More than one row was returned for query " + this.sql);
    }
    if (caseIgnoreHashMaps.size() == 1){
      return caseIgnoreHashMaps.get(0);
    }
    return null;
  }



  /**
   * Select something from the database - either set sql() before calling or primaryKey() 
   * @param <T> is the type of object that will be returned.
   * @param clazz  is the type of object that will be returned.
   * @return anything.
   */
  @SuppressWarnings("unchecked")
  public <T>T  select (Class<T> clazz){

    // See if we are caching and we have it in cache.
    if (this.cacheMinutes != null){
      Object cachedObject = this.selectFromQueryCache(false, clazz);
      if (cachedObject != null){
        return (T)cachedObject;
      }
    }

    List<T> list = selectList(clazz, true);
    if (list.size() == 0){
      return null;
    }

    if (list.size() > 1){
      throw new RuntimeException("Only one object expected but " + list.size() + " were returned for sql " + this.sql);
    }

    // See if we are caching and store it in cache.
    if (this.cacheMinutes != null){
      this.populateQueryCache(clazz, list.get(0), false);
    }

    return list.get(0);
  }


  /**
   * Select something from the database - either set sql() before calling or primaryKey(...) 
   * @param <T> is the type of object that will be returned.
   * @param clazz  is the type of object that will be returned.
   * @return anything.
   */
  public <T> List<T> selectList (final Class<T> clazz){
    return selectList(clazz, false);
  }
  
  

  /**
   * Select something from the database - either set sql() before calling or primaryKey(...) 
   * @param <T> is the type of object that will be returned.
   * @param clazz  is the type of object that will be returned.
   * @param calledFromSelect is whether the calling method is select, just for caching purposes.
   * @return anything.
   */
  @SuppressWarnings("unchecked")
  private <T> List<T> selectList (final Class<T> clazz, boolean calledFromSelect){
    // See if we are caching and we have it in cache if we are not being called from select.
    if (!calledFromSelect){
      if (this.cacheMinutes != null){
        Object cachedObject = this.selectFromQueryCache(true, clazz);
        if (cachedObject != null){
          return (List<T>)cachedObject;
        }
      }
    }


    List<T> resultList = selectList(clazz, null);

    if (!calledFromSelect) {
      // See if we are caching and store it in cache.
      if (this.cacheMinutes != null){
        this.populateQueryCache(clazz, resultList, true);
      }
    }

    return resultList;
  }

  private static final Pattern wherePattern = Pattern.compile(".*\\swhere\\s.*", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
  
  /**
   * pass in a query like select * from table and pass in the selectMultipleColumnName and batchBindVars of all the rows to retrieve
   * @param <T>
   * @param clazz
   * @return
   */
  private <T> List<T> selectListByColumnName(Class<T> clazz) {
    
    List<T> result = new ArrayList<>();
    
    // one bind var in each record to retrieve
    int numberOfBatches = GrouperClientUtils.batchNumberOfBatches(GrouperClientUtils.length(bindVars), 1000, false);
    
    
    String selectMultipleColumnNameTemp = this.selectMultipleColumnName;
    this.selectMultipleColumnName = null; // this will reset the selectMultipleColumnName so that selectList call below 
    // don't call this method again. Otherwise it will go in endless recursive loop where selectListByColumnName calls selectList
    // and selectList calls selectListByColumnName and so on
    for (int batchIndex = 0; batchIndex<numberOfBatches; batchIndex++) {
      
      List<Object> batchOfBindVariables = GrouperClientUtils.batchList(bindVars, 1000, batchIndex);
      
      boolean containsWhere = wherePattern.matcher(sql).matches();
      StringBuilder sqlBuilder = new StringBuilder(sql);
      if (containsWhere) {
        sqlBuilder.append(" and ( ");
      } else {
        sqlBuilder.append(" where ");
      }
      
      GcDbAccess gcDbAccess = this.cloneDbAccess();
      
      for (int i=0; i<batchOfBindVariables.size(); i++) {
        if (i>0) {
          sqlBuilder.append(" or ");
        }
        sqlBuilder.append(selectMultipleColumnNameTemp).append(" = ? ");
      }
      
      if (containsWhere) {
        sqlBuilder.append(" ) ");
      }
      
      List<T> listOfRows = gcDbAccess.sql(sqlBuilder.toString()).bindVars(batchOfBindVariables)
          .selectList(clazz);
      result.addAll(listOfRows);
    }
    return result;
  }
  
  /**
   * Select something from the database - either set sql() before calling or primaryKey(...) 
   * @param <T> is the type of object that will be returned.
   * @param clazz  is the type of object that will be returned.
   * @param entityCallback is a callback made for each row of data hydrated to an entity, may be null if actually returning the list.
   * @return anything.
   */
  private  <T> List<T> selectList (final Class<T> clazz, final GcEntityCallback<T> entityCallback){

    // Can't select by primary key and sql at the same time.
    if ((this.primaryKeys != null && (this.sql != null || this.example != null))
        || (this.sql != null && (this.primaryKeys != null || this.example != null)) 
        || (this.example != null && (this.primaryKeys != null || this.sql != null))){
      throw new RuntimeException("Set sql(), primaryKey(), or example() but not more than one! primaryKey() will formulate sql.");
    }

    
    if (GrouperClientUtils.isNotBlank(this.selectMultipleColumnName)) {
      return selectListByColumnName(clazz);
    }

    // Get a list of the columns that we are selecting.
    List<String> columnNamesList = new ArrayList<String>();
    for (Field field : GcPersistableHelper.heirarchicalFields(clazz)){
      if (GcPersistableHelper.isSelect(field, clazz)){
        String columnName = GcPersistableHelper.columnName(field);
        columnNamesList.add(columnName);
      }
    }
    String columnNames = GrouperClientUtils.join(columnNamesList.iterator(), ",");


    // If we have a primary key or a list of primary keys, select by them.
    if (this.primaryKeys != null){
      if (this.bindVars != null){
        throw new RuntimeException("Set bindVars() or primaryKey() but not both! primaryKey() will formulate sql.");
      }

      // Get the primary key field.
      Field primaryKeyField = GcPersistableHelper.primaryKeyField(clazz);

      String theSql = " select " + columnNames + " from " + this.tableName(clazz) + " where " +   GcPersistableHelper.columnName(primaryKeyField);
      if (this.primaryKeys.size() == 1){
        theSql += " = ? ";
        this.bindVars(this.primaryKeys.get(0));
      } else if (this.primaryKeys.size() > 1) {
        theSql += " in (";
        for (int i = 0; i < this.primaryKeys.size(); i++){
          theSql += "?,";
        }
        theSql = GrouperClientUtils.removeEnd(theSql, ",") + ")";
        this.bindVars(this.primaryKeys);
      } 
      this.sql(theSql);

      // They used no sql and no primary key - that means that we are selecting everything from the table.
    } else if (this.sql == null && this.example == null){
      this.sql(" select " + columnNames + " from " + this.tableName(clazz));
    } else if (this.example != null){

      // Make the sql and bind variables.
      String theSql = " select * from " + this.tableName(clazz) + " where ";
      String whereClauseToUse = "";
      List<Object> bindVarstoUse = new ArrayList<Object>();

      // We are selecting by example, get all values from the example object and put them into the where clause.
      for (Field field: GcPersistableHelper.heirarchicalFields(clazz)){
        field.setAccessible(true);
        try{
          if (GcPersistableHelper.isSelect(field, clazz) && !GcPersistableHelper.isPrimaryKey(field)){

            // Get the value of the field.
            Object fieldValue = field.get(this.example);

            // See if we are omitting null values from the comparison.
            if (this.omitNullValuesForExample && fieldValue == null){
              continue;
            }

            // All strings get wrapped in to_char for comparison by example - this allows us to compare on clobs.
            String columnName = "";
            if (field.getType().equals(String.class)){
              columnName = "to_char(" + GcPersistableHelper.columnName(field) + ")";
              if (fieldValue != null){
                bindVarstoUse.add(fieldValue);
              }
            } else if (field.getType().equals(Date.class)){
              columnName = "to_char(" + GcPersistableHelper.columnName(field) + ", 'MM/DD/YYYY HH24:MI:SS')";
              if (fieldValue != null){
                bindVarstoUse.add(new SimpleDateFormat("MM/dd/yyyy HH:mm:ss").format((Date)fieldValue));
              }
            } else {
              columnName =  GcPersistableHelper.columnName(field);
              if (fieldValue != null){
                bindVarstoUse.add(fieldValue);
              }
            }
            String bindOrEquals = (fieldValue == null ? " is null and " : " = ? and ");
            whereClauseToUse += columnName + bindOrEquals;

          }
        } catch (Exception e){
          throw new RuntimeException("Issues encountered trying to read field " + field.getName() + " in class " + this.example.getClass(), e);
        }
      }
      whereClauseToUse = GrouperClientUtils.removeEnd(whereClauseToUse, "and ");

      theSql += whereClauseToUse;
      this.sql(theSql);
      this.bindVars(bindVarstoUse);
    } 


    // Callback on the resultset and create the list of objects, attempting
    // to assign to class fields if T is a PersistableBase, else assign directly to T.
    Long startTime = System.nanoTime();
    String sqlToRecord = this.sql;
    List<T> list = this.callbackResultSet(new GcResultSetCallback<List<T>>() {

      @Override
      public List<T> callback(ResultSet resultSet) throws Exception {
        List<T> theList = new ArrayList<T>();

        // If we are selecting abig list we don't want to have to check every field on every object
        // to see if we have a value in the resultSet, we just want to do it once, so store that here.
        Map<String, Boolean> fieldIsIncludedInResults = new HashMap<String, Boolean>();

        while (resultSet.next()){

          // This is either an entity callback or we are adding stuff to a list.
          if (entityCallback != null){
            T t = addObjectToList(clazz, fieldIsIncludedInResults, resultSet, null);
            boolean keepScrolling = entityCallback.callback(t);
            if (!keepScrolling){
              break;
            }
          } else {
            addObjectToList(clazz, fieldIsIncludedInResults, resultSet, theList);
          }
        }

        return theList;
      }
    });
    this.addQueryToQueriesAndMillis(sqlToRecord, startTime);

    for (T t : GrouperClientUtils.nonNull(list)) {
      if (t instanceof GcDbVersionable) {
        ((GcDbVersionable)t).dbVersionReset();
      }
    }
    
    return list;
  }

  /**
   * insert into a temp table then delete from real table.  you must set tableName and batchBindVars
   * you can set the schema if there is a different schema for the temp table than the connection default
   * batchSize is ignored, it will be determined by the batchBindVars size
   * @param primaryKeyColumns in the same order as the batchBindVars.  The number of primary key columns must match the number of bind vars in each row
   * @return the executeUpdate count
   */
  public int snowflakeDelete(List<String> primaryKeyColumns) {

    // throw exception if tableName is not set
    if (GrouperClientUtils.isBlank(this.tableName)) {
      throw new RuntimeException("tableName must be set!");
    }
    
    // throw exception if primary keys are not set
    if (primaryKeyColumns == null || primaryKeyColumns.size() == 0) {
      throw new RuntimeException("primaryKeyColumns must be set!");
    }
    
    // batch bind vars must be set
    if (this.batchBindVars == null || this.batchBindVars.size() == 0) {
      throw new RuntimeException("batchBindVars must be set!");
    }
    
    return callbackConnection(new GcConnectionCallback<Integer>() {

      @Override
      public Integer callback(Connection connection) {

        String tempTableName = GrouperClientUtils.isBlank(GcDbAccess.this.schema) ? "" : (GcDbAccess.this.schema + ".");
        tempTableName += "TEMP_TABLE_" + GrouperClientUtils.uniqueId() + "_" + System.currentTimeMillis();
        RuntimeException runtimeException = null;
        
        PreparedStatement preparedStatement = null;

        try {
          
          // create temporary table using select of primary key columns from source table with no data
          try {
            StringBuilder createSql = new StringBuilder("CREATE TEMPORARY TABLE " + tempTableName + " AS SELECT ");
            for (int i = 0; i < primaryKeyColumns.size(); i++) {
              createSql.append(primaryKeyColumns.get(i));
              if (i < primaryKeyColumns.size() - 1) {
                createSql.append(", ");
              }
            }
            createSql.append(" FROM " + GcDbAccess.this.tableName + " WHERE 1 = 0");
            preparedStatement = connection.prepareStatement(createSql.toString());
            preparedStatement.executeUpdate();
          } finally {
            GrouperClientUtils.closeQuietly(preparedStatement);
          }
          
          StringBuilder insertSql = new StringBuilder("insert into " + tempTableName + " (");
          
          // append key columns with a comma after each one except the last
          for (int i=0;i<primaryKeyColumns.size();i++) {
            insertSql.append(primaryKeyColumns.get(i));
            if (i<primaryKeyColumns.size()-1) {
              insertSql.append(", ");
            }
          }
          insertSql.append(") values (");
          
          // append question marks with a comma after each one except the last
          for (int i=0;i<primaryKeyColumns.size();i++) {
            insertSql.append("?");
            if (i<primaryKeyColumns.size()-1) {
              insertSql.append(", ");
            }
          }
          insertSql.append(")");
          
          String sqlToRecord = insertSql.toString();

          try {

            preparedStatement = connection.prepareStatement(sqlToRecord);

            // Set the query timeout if there is one.
            if (GcDbAccess.this.queryTimeoutSeconds != null){
              preparedStatement.setQueryTimeout(GcDbAccess.this.queryTimeoutSeconds);
            }

            // Add batch bind variables if we have them.
            for (List<Object> theBindVars : GcDbAccess.this.batchBindVars){
              int i = 1;
              for (Object bindVar : theBindVars){
                boundDataConversion.addBindVariableToStatement(preparedStatement, bindVar, i);
                i++;
              }
              preparedStatement.addBatch();
            }

            Long startTime = System.nanoTime();
            preparedStatement.executeBatch();
            GcDbAccess.this.addQueryToQueriesAndMillis(sqlToRecord, startTime);
          } finally {
            GrouperClientUtils.closeQuietly(preparedStatement);
          }
          
          // run the delete statement using all primary key columns
          try {
            StringBuilder deleteSql = new StringBuilder("DELETE FROM " + GcDbAccess.this.tableName + " t USING " + tempTableName + " d WHERE ");
            for (int i=0;i<primaryKeyColumns.size();i++) {
              String col = primaryKeyColumns.get(i);
              deleteSql.append("t." + col + " = d." + col);
              if (i < primaryKeyColumns.size() - 1) {
                deleteSql.append(" AND ");
              }
            }
            preparedStatement = connection.prepareStatement(deleteSql.toString());
            return preparedStatement.executeUpdate();
          } finally {
            GrouperClientUtils.closeQuietly(preparedStatement);
          }

        } catch (Exception e) {
          if (runtimeException == null) {
            if (e instanceof RuntimeException) {
              runtimeException = (RuntimeException)e;
            } else {
              runtimeException = new RuntimeException(e);
            }
          } else {
            runtimeException.addSuppressed(e);
          }
        } finally {
          
          // delete the temp table
          try {
            preparedStatement = connection.prepareStatement("DROP TABLE IF EXISTS " + tempTableName);
            preparedStatement.executeUpdate();
            
          } catch (Exception e) {
            if (runtimeException == null) {
              if (e instanceof RuntimeException) {
                runtimeException = (RuntimeException)e;
              } else {
                runtimeException = new RuntimeException(e);
              }
            } else {
              runtimeException.addSuppressed(e);
            }
          } finally {
            GrouperClientUtils.closeQuietly(preparedStatement);
          }

          if (runtimeException != null) {
            throw runtimeException;
          }
        }

        return null;
      }
      
    });
    
  }
  
  /**
   * returned from connection call
   */
  public static class ConnectionBean {
    
    /**
     * If the connection is provided externally
     */
    private boolean connectionProvided;

    /**
     * If the connection is provided externally
     * @return
     */
    public boolean isConnectionProvided() {
      return connectionProvided;
    }

    /**
     * If the connection is provided externally
     * @param connectionProvided
     */
    public void setConnectionProvided(boolean connectionProvided) {
      this.connectionProvided = connectionProvided;
    }

    /**
     * if we are in a transaction
     */
    private boolean inTransaction;
    
    /**
     * if we are in a transaction
     * @return the inTransaction
     */
    public boolean isInTransaction() {
      return this.inTransaction;
    }
    
    /**
     * if we are in a transaction
     * @param inTransaction1 the inTransaction to set
     */
    public void setInTransaction(boolean inTransaction1) {
      this.inTransaction = inTransaction1;
    }

    /**
     * connection
     */
    private Connection connection;
    
    /**
     * @return the connection
     */
    public Connection getConnection() {
      return this.connection;
    }

    /**
     * @param connection1 the connection to set
     */
    public void setConnection(Connection connection1) {
      this.connection = connection1;
    }

    /**
     * if a transaction was started
     */
    private boolean transactionStarted;
    
    /**
     * if a transaction was started
     * @return the transactionStarted
     */
    public boolean isTransactionStarted() {
      return this.transactionStarted;
    }
    
    /**
     * if a transaction was started
     * @param transactionStarted1 the transactionStarted to set
     */
    public void setTransactionStarted(boolean transactionStarted1) {
      this.transactionStarted = transactionStarted1;
    }

    /**
     * if the connection was started or reused from threadlocal
     */
    private boolean connectionStarted;
    
    /**
     * if the connection was started or reused from threadlocal
     * @return the connectionStarted
     */
    public boolean isConnectionStarted() {
      return this.connectionStarted;
    }
    
    /**
     * @param connectionStarted1 the connectionStarted to set
     */
    public void setConnectionStarted(boolean connectionStarted1) {
      this.connectionStarted = connectionStarted1;
    }

    /**
     * end a transaction
     * @param connectionBean
     * @param transactionEnd
     * @param endOnlyIfStarted 
     * only a connection and just end it with commit...
     * @param errorIfNoTransaction 
     * @param endTransaction 
     */
    public static void transactionEnd(ConnectionBean connectionBean, 
        GcTransactionEnd transactionEnd, boolean endOnlyIfStarted, 
        boolean errorIfNoTransaction, boolean endTransaction) {
      
      if (connectionBean == null) {
        return;
      }

      if (connectionBean.isConnectionProvided()) {
        return;
      }
      
      if (!connectionBean.isInTransaction()) {
        if (errorIfNoTransaction) {
          throw new RuntimeException("Cannot end a transaction when not in a transaction!");
        }
        return;
      }
      
      if (endOnlyIfStarted && !connectionBean.isTransactionStarted()) {
        return;
      }
      if (endTransaction) {
        transactionThreadLocal.remove();
      }
      try {
        switch (transactionEnd) {
          case commit:
            connectionBean.connection.commit();
            connectionBean.setInTransaction(false);
            break;
  
          case rollback:
            connectionBean.connection.rollback();
            connectionBean.setInTransaction(false);
            
            break;
          default:
            throw new RuntimeException("Not expecting: " + transactionEnd);
        }
      } catch (SQLException sqle) {
        throw new RuntimeException("Error: " + transactionEnd + ", " + endOnlyIfStarted, sqle);
      }

      if (endTransaction) {
        try {
          connectionBean.connection.setAutoCommit(true);
        } catch (SQLException sqle) {
          throw new RuntimeException(sqle);
        }
      }

    }
    
    
    /**
     * close the connection if started
     * @param connectionBean 
     */
    public static void closeIfStarted(ConnectionBean connectionBean) {
      
      if (connectionBean != null && connectionBean.isConnectionProvided()) {
        return;
      }
      ConnectionBean.transactionEnd(connectionBean, GcTransactionEnd.rollback, true, false, true);

      if (connectionBean != null && connectionBean.isConnectionStarted()) {
        
        connectionThreadLocal.remove();
        GrouperClientUtils.closeQuietly(connectionBean.getConnection());
      }
    }
    
  }

  /**
   *  
   */
  private static final Log LOG = LogFactory.getLog(GcDbAccess.class);
  
  /**
   * keep connection in thread local, based on connection name
   */
  private static ThreadLocal<Map<String,Connection>> connectionThreadLocal = new ThreadLocal<Map<String,Connection>>();

  /**
   * if in transaction, true means readwrite, false means readonly
   */
  private static ThreadLocal<Boolean> transactionThreadLocal = new ThreadLocal<Boolean>();
  
  /**
   * get a connection to the oracle DB
   * @param needsTransaction 
   * @param startIfNotStarted generally you start if not started
   * @param connectionName name of connection in properties file
   * @param isConnectionProvided if this connection is provided externally
   * @param providedConnection the connection that is provided
   * @return a connectionbean which wraps the connection never return null
   */
  private static ConnectionBean connection(boolean needsTransaction, boolean startIfNotStarted, String connectionName, boolean isConnectionProvided, Connection providedConnection) {

    ConnectionBean connectionBean = new ConnectionBean();
    
    if (isConnectionProvided) {
      connectionBean.setConnection(providedConnection);
      try {
        connectionBean.setConnectionStarted(!providedConnection.isClosed());
        connectionBean.setInTransaction(providedConnection.getTransactionIsolation() != Connection.TRANSACTION_NONE);
        connectionBean.setTransactionStarted(providedConnection.getTransactionIsolation() != Connection.TRANSACTION_NONE);
        connectionBean.setConnectionProvided(true);
      } catch (SQLException sqle) {
        throw new RuntimeException("error", sqle);
      }
      return connectionBean;
    }
    
    if (GrouperClientUtils.isBlank(connectionName)) {
      connectionName = GrouperClientUtils.defaultIfBlank(connectionName, GrouperClientConfig.retrieveConfig().propertyValueStringRequired("grouperClient.jdbc.defaultName"));
    }
    
    Map<String,Connection> connectionMapByName = connectionThreadLocal.get();

    //make sure this gets set once and correctly
    if (connectionMapByName == null) {
      synchronized (GcDbAccess.class) {
        connectionMapByName = connectionThreadLocal.get();
        if (connectionMapByName == null) {
          connectionMapByName = new HashMap<String, Connection>();
          connectionThreadLocal.set(connectionMapByName);
        }
      }
    }
    
    Connection connection = connectionMapByName.get(connectionName);

    //if no connection there and not starting if not started, just return
    if (connection == null && !startIfNotStarted) {
      return connectionBean;
    }

    //try to get it from threadlocal
    Boolean transaction = transactionThreadLocal.get();

    connectionBean.setInTransaction(needsTransaction || transaction != null);
    
    if (needsTransaction) {
      if (transaction != null) {
        connectionBean.setTransactionStarted(false);
      } else {

        transactionThreadLocal.set(true);
        
        connectionBean.setTransactionStarted(true);
      }
    }
    
    if (connection != null) {
      connectionBean.setConnectionStarted(false);
      connectionBean.setConnection(connection);

      //init to this
      try {
        if (connectionBean.isTransactionStarted()) {
          connection.setAutoCommit(false);
        }
      } catch (SQLException sqle) {
        throw new RuntimeException(sqle);
      }
      
      return connectionBean;
    }

    if (transaction != null) {
      throw new RuntimeException("How can you have a transaction without a connection???");
    }
    connectionBean.setConnectionStarted(true);
    
    final String[] url = new String[1];
    
    try {
      connection = connectionHelper(connectionName, url);

      connectionMapByName.put(connectionName, connection);
      connectionBean.setConnection(connection);

      if (connectionBean.isTransactionStarted()) {
        connection.setAutoCommit(false);
      } else {
        //init to this
        connection.setAutoCommit(true);
      }

      return connectionBean;

    } catch (Exception e) {
      connectionThreadLocal.remove();
      transactionThreadLocal.remove();
      throw new RuntimeException("Error connecting to: " + url[0], e);
    }
  }

  /**
   * @param connectionName
   * @param url
   * @return the connection
   * @throws ClassNotFoundException
   * @throws SQLException
   */
  public static Connection connectionCreateNew(String connectionName, final String[] url)
      throws ClassNotFoundException, SQLException {
    Connection connection;
    String driver = GrouperClientConfig.retrieveConfig().propertyValueString("grouperClient.jdbc." + connectionName + ".driver");

    url[0] = GrouperClientConfig.retrieveConfig().propertyValueStringRequired("grouperClient.jdbc." + connectionName + ".url");

    if (StringUtils.isBlank(driver)) {
      driver = GrouperClientUtils.convertUrlToDriverClassIfNeeded(url[0], driver);
    }
      
    Class.forName(driver);
 
    String user = GrouperClientConfig.retrieveConfig().propertyValueStringRequired("grouperClient.jdbc." + connectionName + ".user");
    String pass = GrouperClientConfig.retrieveConfig().propertyValueString("grouperClient.jdbc." + connectionName + ".pass");
    pass = Morph.decryptIfFile(pass, "grouper.client.properties grouperClient.jdbc." + connectionName + ".pass");
    connection = DriverManager.getConnection(url[0], user, pass);
    return connection;
  }

  /**
   * keep a static map of connection names and if snowflake
   */
  private static Map<String, Boolean> connectionNameToIsSnowflake = new HashMap<String, Boolean>();

  /**
   * see if this connection is to snowflake
   */
  public static boolean connectionIsSnowflake(String connectionName) {

    if (connectionNameToIsSnowflake.containsKey(connectionName)) {
      return connectionNameToIsSnowflake.get(connectionName);
    }
    
    try {
      GrouperLoaderDb grouperLoaderDb = new GrouperLoaderDb(connectionName);
      grouperLoaderDb.initProperties();
      String url = grouperLoaderDb.getUrl();
      boolean isSnowflake = url.contains(":snowflake:");
      connectionNameToIsSnowflake.put(connectionName, isSnowflake);
      return isSnowflake;
    } catch (Exception e) {
      LOG.debug("Error calling constructor, initProperties, and getUrl on GrouperLoaderDb '" + connectionName + "'", e);
      // lets ignore this
      connectionNameToIsSnowflake.put(connectionName, false);
    }
    return false;
  }
      
  
  /**
   * get a connection from a grouper pool
   * @param connectionName
   * @param url
   * @return the connection
   * @throws ClassNotFoundException
   * @throws SQLException
   */
  public static Connection connectionGetFromPool(String connectionName, final String[] url)
      throws ClassNotFoundException, SQLException {

    GrouperLoaderDb grouperLoaderDb = new GrouperLoaderDb(connectionName);
    grouperLoaderDb.initProperties();
    Connection connection = grouperLoaderDb.connection();
    url[0] = grouperLoaderDb.getUrl();
    return connection;    
  }

  /**
   * the quote or empty string if none
   * @param connectionName
   * @return
   */
  public static String quoteForColumnsInSql(String connectionName) {
    GrouperLoaderDb grouperLoaderDb = new GrouperLoaderDb(connectionName);
    grouperLoaderDb.initProperties();
    return grouperLoaderDb.getQuoteForColumnsInSql();
  }




  /**
   * Callback to get a callableStatement - commit is called if there is no exception thrown, otherwise rollback is called.
   * @param <T> is what you are returning, must be a type but you can return null.
   * @param callableStatementCallback is the callback object.
   * @return whatever you return from the connection callback.
   */
  public  <T> T callbackCallableStatement (GcCallableStatementCallback<T> callableStatementCallback){

    long startNanos = System.nanoTime();

    CallableStatement callableStatement = null;

    ConnectionBean connectionBean = null;

    T t = null;
    boolean previousReadOnly = false;

    try{

      connectionBean = connection(false, true, this.connectionName, this.connectionProvided, this.connection);

      // Make a new connection.
      this.connection = connectionBean.getConnection();

      // set read-only mode if requested
      if (this.readOnly) {
        previousReadOnly = this.connection.isReadOnly();
        this.connection.setReadOnly(true);
      }

      // Create the callable statement.
      callableStatement = this.connection.prepareCall(callableStatementCallback.getQuery());
      callableStatement.setFetchSize(1000);

      // Execute sub logic.
      Long startTime = System.nanoTime();
      t = callableStatementCallback.callback(callableStatement);

      this.addQueryToQueriesAndMillis(callableStatementCallback.getQuery(), startTime);

      return t;

    } catch (Exception e){
      throw new RuntimeException(e);
    } finally{
      if (this.readOnly && this.connection != null) {
        try { this.connection.setReadOnly(previousReadOnly); } catch (Exception e) { /* ignore */ }
      }
      try{
        if (callableStatement != null){
          callableStatement.close();
        }
      } catch (Exception e){
        // Nothing to do here.
      }
      ConnectionBean.closeIfStarted(connectionBean);
      long durationNanos = System.nanoTime()-startNanos;
      GrouperClientUtils.performanceTimingAllDuration(GrouperClientUtils.PERFORMANCE_LOG_LABEL_SQL, durationNanos);
      try {
        SqlProvisioningCommandsLog sqlProvisioningCommandsLog = logCurrent();
        if (sqlProvisioningCommandsLog != null && sqlProvisioningCommandsLog.isDisabled()) {
          threadLocalLog.remove();
          sqlProvisioningCommandsLog = null;
        }
        if (sqlProvisioningCommandsLog != null) {
          StringBuilder theLog = new StringBuilder();

          theLog.append("SQL callable (conn: ").append(this.connectionName).append("): ")
            .append(callableStatementCallback.getQuery()).append("\n");
          theLog.append("Result (").append(durationNanos/1000).append(" micros): ").append(GrouperClientUtils.toStringForLog(t, 5000)).append("\n");

          sqlProvisioningCommandsLog.appendIfRoom(logCleanup(theLog.toString()), 200000000);

        }
      } catch (Exception e) {
        LOG.error("error in sql logging", e);
      }

    }

  }



  /**
   * Callback to get a preparedStatement - commit is called if there is no exception thrown, otherwise rollback is called.
   * @param <T> is what you are returning, must be a type but you can return null.
   * @param preparedStatementCallback is the callback object.
   * @return whatever you return from the connection callback.
   */
  public  <T> T callbackPreparedStatement (GcPreparedStatementCallback<T> preparedStatementCallback){

    long startNanos = System.nanoTime();

    PreparedStatement preparedStatement = null;

    ConnectionBean connectionBean = null;

    T t = null;
    boolean previousReadOnly = false;
    try{

      connectionBean = connection(false, true, this.connectionName, this.connectionProvided, this.connection);

      // Make a new connection.
      this.connection = connectionBean.getConnection();

      // set read-only mode if requested
      if (this.readOnly) {
        previousReadOnly = this.connection.isReadOnly();
        this.connection.setReadOnly(true);
      }

      // Create the callable statement.
      preparedStatement = this.connection.prepareStatement(preparedStatementCallback.getQuery());
      preparedStatement.setFetchSize(1000);

      // Execute sub logic.
      Long startTime = System.nanoTime();
      // Add bind variables if we have them.
      if (this.bindVars != null){
        int i = 1;
        for (Object bindVar : this.bindVars){
          boundDataConversion.addBindVariableToStatement(preparedStatement, bindVar, i);
          i++;
        }
      }
      t = preparedStatementCallback.callback(preparedStatement);
      this.addQueryToQueriesAndMillis(preparedStatementCallback.getQuery(), startTime);

      return t;

    } catch (Exception e){
      throw new RuntimeException(e);
    } finally{
      if (this.readOnly && this.connection != null) {
        try { this.connection.setReadOnly(previousReadOnly); } catch (Exception e) { /* ignore */ }
      }
      try{
        if (preparedStatement != null){
          preparedStatement.close();
        }
      } catch (Exception e){
        // Nothing to do here.
      }
      ConnectionBean.closeIfStarted(connectionBean);
      long durationNanos = System.nanoTime()-startNanos;
      GrouperClientUtils.performanceTimingAllDuration(GrouperClientUtils.PERFORMANCE_LOG_LABEL_SQL, durationNanos);
      try {
        SqlProvisioningCommandsLog sqlProvisioningCommandsLog = logCurrent();
        if (sqlProvisioningCommandsLog != null && sqlProvisioningCommandsLog.isDisabled()) {
          threadLocalLog.remove();
          sqlProvisioningCommandsLog = null;
        }
        if (sqlProvisioningCommandsLog != null) {
          StringBuilder theLog = new StringBuilder();

          theLog.append("SQL prepared (conn: ").append(this.connectionName).append("): ")
            .append(preparedStatementCallback.getQuery()).append("\n");
          // Add bind variables if we have them.
          if (this.bindVars != null){
            theLog.append("Bind vars: ").append(GrouperClientUtils.toStringForLog(this.bindVars, 5000)).append("\n");
          }

          theLog.append("Result (").append(durationNanos/1000).append(" micros): ").append(GrouperClientUtils.toStringForLog(t, 5000)).append("\n");

          sqlProvisioningCommandsLog.appendIfRoom(logCleanup(theLog.toString()), 200000000);


        }
      } catch (Exception e) {
        LOG.error("error in sql logging", e);
      }

    }

  }




  /**
   * Callback to get a connection - commit is called if there is no exception thrown, otherwise rollback is called.
   * @param <T> is what you are returning, must be a type but you can return null.
   * @param connectionCallback is the callback object.
   * @return whatever you return from the connection callback.
   */
  public  <T> T callbackConnection (GcConnectionCallback<T> connectionCallback){

    ConnectionBean connectionBean = null;
    long startNanos = System.nanoTime();
    boolean previousReadOnly = false;

    try{

      connectionBean = connection(false, true, this.connectionName, this.connectionProvided, this.connection);

      // Make a new connection.
      this.connection = connectionBean.getConnection();

      // set read-only mode if requested
      if (this.readOnly) {
        previousReadOnly = this.connection.isReadOnly();
        this.connection.setReadOnly(true);
      }

      //dont worry about autocommit

      // Execute sub logic.
      Long startTime = System.nanoTime();
      T t = connectionCallback.callback(this.connection);
      this.addQueryToQueriesAndMillis("Connection callback, SQL unknown", startTime);

      return t;

    } catch (Exception e){
      throw new RuntimeException(e);
    } finally {
      if (this.readOnly && this.connection != null) {
        try { this.connection.setReadOnly(previousReadOnly); } catch (Exception e) { /* ignore */ }
      }
      ConnectionBean.closeIfStarted(connectionBean);
      GrouperClientUtils.performanceTimingAllDuration(GrouperClientUtils.PERFORMANCE_LOG_LABEL_SQL, System.nanoTime()-startNanos);

    }

  }



  /**
   * Callback a resultSet.
   * @param <T> is the type of object that will be returned.
   * @param resultSetCallback is the object to callback.
   * @return anything return from the callback object.
   */
  public  <T> T callbackResultSet (GcResultSetCallback<T> resultSetCallback){

    threadLocalQueryCountIncrement(1);
    long startNanos = System.nanoTime();
    
    // At very least, we have to have sql and a connection.
    if (this.sql == null){
      throw new RuntimeException("You must set sql!");
    }

    PreparedStatement preparedStatement = null;

    ConnectionBean connectionBean = null;
    
    T t = null;
    boolean previousReadOnly = false;
    boolean autoCommitTurnedOff = false;
    boolean callbackSuccess = false;
    try{

      connectionBean = connection(false, true, this.connectionName, this.connectionProvided, this.connection);

      // Make a new connection.
      this.connection = connectionBean.getConnection();

      // set read-only mode if requested (defense-in-depth for read-only queries)
      if (this.readOnly) {
        previousReadOnly = this.connection.isReadOnly();
        this.connection.setReadOnly(true);
      }

      if (this.streamResults && resultSetCallback != null && !this.connectionProvided && connectionBean.isConnectionStarted()
          && this.connection.getAutoCommit()
          && StringUtils.containsIgnoreCase(this.connection.getMetaData().getDatabaseProductName(), "postgres")) {
        this.connection.setAutoCommit(false);
        autoCommitTurnedOff = true;
      }

      // apply paging to the SQL if requested
      String sqlToUse = this.sql;
      if (this.pageSize != null && this.pageNumber != null) {
        sqlToUse = addPagingSql(this.connection, sqlToUse, this.pageNumber, this.pageSize);
      }

      // Get the statement object that we are going to use.
      preparedStatement = this.connection.prepareStatement(sqlToUse);
      preparedStatement.setFetchSize(1000);
      String sqltoRecord = sqlToUse;


      // Set the query timeout if there is one.
      if (this.queryTimeoutSeconds != null){
        preparedStatement.setQueryTimeout(this.queryTimeoutSeconds);
      }

      // Add bind variables if we have them.
      if (this.bindVars != null){
        int i = 1;
        for (Object bindVar : this.bindVars){
          boundDataConversion.addBindVariableToStatement(preparedStatement, bindVar, i);
          i++;
        }
      }

      // Add batch bind variables if we have them.
      if(this.batchBindVars != null){
        for (List<Object> theBindVars : this.batchBindVars){
          int i = 1;
          for (Object bindVar : theBindVars){
            boundDataConversion.addBindVariableToStatement(preparedStatement, bindVar, i);
            i++;
          }
          preparedStatement.addBatch();
        }
      }

      // Internally, we use this without a resultset callback.
      if (resultSetCallback == null){

        // Add batch bind variables if we have them.
        if(this.batchBindVars != null){
          Long startTime = System.nanoTime();
          this.numberOfBatchRowsAffected = preparedStatement.executeBatch();
          this.addQueryToQueriesAndMillis(sqltoRecord, startTime);
          return null;
        }

        Long startTime = System.nanoTime();
        this.numberOfRowsAffected = preparedStatement.executeUpdate();
        this.addQueryToQueriesAndMillis(sqltoRecord, startTime);
        return null;
      }

      // Externally, it is used as a callback.
      ResultSet rs = preparedStatement.executeQuery();
      this.resultSetMetaData = rs.getMetaData();
      t = resultSetCallback.callback(rs);
      callbackSuccess = true;
      return t;

    } catch (Exception e){
      throw new RuntimeException("sql: " + this.sql + ", " + (GrouperClientUtils.length(this.bindVars) > 1 ? ("args: " + GrouperClientUtils.toStringForLog(this.bindVars)) : ""), e);
    } finally {
      // end the streamed select before restoring read-only, postgres cannot change read-only in a transaction
      if (autoCommitTurnedOff) {
        try {
          if (callbackSuccess) {
            this.connection.commit();
          } else {
            this.connection.rollback();
          }
          this.connection.setAutoCommit(true);
        } catch (Exception e) {
          LOG.error("Error ending streamed select, sql: " + this.sql, e);
        }
      }
      // restore read-only state if we changed it
      if (this.readOnly && this.connection != null) {
        try { this.connection.setReadOnly(previousReadOnly); } catch (Exception e) { /* ignore */ }
      }
      this.resultSetMetaData = null;
      this.resultSetMetadataColumnNameLowerToIndex = null;
      if (preparedStatement != null){
        try {
          preparedStatement.close();
        } catch (Exception e){
          throw new RuntimeException(e);
        }
      }
      ConnectionBean.closeIfStarted(connectionBean);
      long durationNanos = System.nanoTime()-startNanos;
      GrouperClientUtils.performanceTimingAllDuration(GrouperClientUtils.PERFORMANCE_LOG_LABEL_SQL, durationNanos);
      try {
        SqlProvisioningCommandsLog sqlProvisioningCommandsLog = logCurrent();
        if (sqlProvisioningCommandsLog != null && sqlProvisioningCommandsLog.isDisabled()) {
          threadLocalLog.remove();
          sqlProvisioningCommandsLog = null;
        }
        if (sqlProvisioningCommandsLog != null) {
          StringBuilder theLog = new StringBuilder();

          theLog.append("SQL resultset (conn: ").append(this.connectionName).append("): ")
            .append(this.sql).append("\n");

          // Add bind variables if we have them.
          if (this.bindVars != null){
            theLog.append("Bind vars: ").append(GrouperClientUtils.toStringForLog(this.bindVars, 5000)).append("\n");
          }

          // Add batch bind variables if we have them.
          if (this.batchBindVars != null){
            theLog.append("Batch bind vars: ").append(GrouperClientUtils.toStringForLog(this.batchBindVars, 5000)).append("\n");
          }

          theLog.append("Result (").append(durationNanos/1000).append(" micros): ").append(GrouperClientUtils.toStringForLog(t, 5000)).append("\n");

          sqlProvisioningCommandsLog.appendIfRoom(logCleanup(theLog.toString()), 200000000);

        }
      } catch (Exception e) {
        LOG.error("error in sql logging", e);
      }

    }
  }

  private Map<String, Integer> resultSetMetadataColumnNameLowerToIndex = null;
  
  private ResultSetMetaData resultSetMetaData;

  /**
   * Execute some sql.
   * @return anything return from the callback object.
   */
  public int executeSql(){
    if (this.batchBindVars != null){
      throw new RuntimeException("Use executeBatchSql() with batchBindVars!");
    }

    callbackResultSet(null);

    return this.numberOfRowsAffected;
  }


  /**
   * Execute some sql as a batch.
   * @return anything return from the callback object.
   */
  public int[] executeBatchSql(){

    boolean isSnowflake = connectionIsSnowflake(this.connectionName);

    if (isSnowflake || this.batchSize <= 0 || GrouperClientUtils.length(this.batchBindVars) <= this.batchSize) {
      
      if (this.bindVars != null){
        throw new RuntimeException("Use batchBindVars with executeBatchSql(), not bindVars!");
      }
      // if not snowflake or this is an insert, then just do it the normal way
      if (!isSnowflake || this.sql.toLowerCase().trim().startsWith("insert")) {
        callbackResultSet(null);
        return this.numberOfBatchRowsAffected;
      }

      // this is a snowflake update or delete, which snowflake doesnt not support.
      // we need to find the table name from the SQL
      boolean isUpdate = this.sql.toLowerCase().trim().startsWith("update");
      boolean isDelete = this.sql.toLowerCase().trim().startsWith("delete");      
      
      if (isUpdate) {
        int[] batchResult = snowflakeUpdateBatchFromSql();
        return batchResult;
        
      } else if (isDelete) {
        int[] batchResult = snowflakeDeleteBatchFromSql();
        return batchResult;
      } else {
        // if not update or delete, this is a problem
        throw new RuntimeException("Expecting a snowflake update or delete statement! '" + this.sql + "'");
      }
      
    }
    
    // we are batching
    int numberOfBatches = GrouperClientUtils.batchNumberOfBatches(this.batchBindVars, this.batchSize, false);
    int[] result = new int[GrouperClientUtils.length(this.batchBindVars)];
    for (int i=0;i<numberOfBatches;i++) {
      
      List<List<Object>> batchOfBindVars = GrouperClientUtils.batchList(this.batchBindVars, this.batchSize, i);
      GcDbAccess gcDbAccess = this.cloneDbAccess();
      gcDbAccess.batchBindVars(batchOfBindVars);
      gcDbAccess.batchSize(-1);
      int[] batchResult = gcDbAccess.executeBatchSql();
      System.arraycopy(batchResult, 0, result, i*this.batchSize, batchResult.length);
      
    }
    return result;
  }

  /**
   * delete from snowflake in an efficient way
   * @return
   */
  private int[] snowflakeDeleteBatchFromSql() {
    // sample delete statement:
    // delete from my_table where key_col1 = ? and key_col2 = ?
    if (sql == null) {
      throw new RuntimeException("SQL must not be null");
    }
    // Unquoted identifier
    String ident = "[A-Za-z_][A-Za-z0-9_]*";

    // Column identifier: allow quoted or unquoted
    String columnIdent = "(?:\\\"[^\\\"]+\\\"|" + ident + ")";

    // DELETE FROM <schema?.>table [AS? alias] ...
    Pattern tablePattern = Pattern.compile(
        "DELETE\\s+FROM\\s+(?<table>" + ident + "(?:\\." + ident + ")*)"
            + "(?:\\s+(?:AS\\s+)?" + ident + ")?",   // optional alias (not captured)
            Pattern.CASE_INSENSITIVE);

    // WHERE ... (capture tail)
    Pattern whereClausePattern = Pattern.compile(
        "\\bWHERE\\b(.*)$",
        Pattern.CASE_INSENSITIVE);

    // Match "col = ?" or "alias.col = ?" inside where (col may be quoted)
    Pattern eqParamPattern = Pattern.compile(
        "(?:" + ident + "\\.)?(?<col>" + columnIdent + ")\\s*=\\s*\\?",
        Pattern.CASE_INSENSITIVE);

    // --- Table name ---
    Matcher tableMatch = tablePattern.matcher(sql);
    if (!tableMatch.find()) {
      throw new RuntimeException("Could not find table name in DELETE SQL: " + sql);
    }
    String theTableName = tableMatch.group("table");

    // --- WHERE PK columns ---
    Matcher whereMatch = whereClausePattern.matcher(sql);
    if (!whereMatch.find()) {
      throw new RuntimeException("No WHERE clause found in DELETE SQL: " + sql);
    }
    String where = whereMatch.group(1);

    List<String> pkCols = new ArrayList<>();
    Matcher m = eqParamPattern.matcher(where);
    while (m.find()) {
      pkCols.add(m.group("col"));
    }
    if (pkCols.isEmpty()) {
      throw new RuntimeException("No key columns found in WHERE clause: " + sql);
    }
    GcDbAccess gcDbAccess = this.cloneDbAccess();
    gcDbAccess.tableName(theTableName);

    // set batch size as number of rows
    gcDbAccess.batchSize(this.batchBindVars.size());

    int rowsAffected = gcDbAccess.snowflakeDelete(pkCols);
    int[] batchResult = new int[this.batchBindVars.size()];
    // if not then we dont really know what happened
    if (rowsAffected == this.batchBindVars.size()) {
      for (int i=0;i<this.batchBindVars.size();i++) {
        batchResult[i] = 1;
      }
    }
    return batchResult;
  }

  /**
   * update from snowflake in an efficient way
   * assume non complex deletes
   * @return
   */
  private int[] snowflakeUpdateBatchFromSql() {
    // sample update statement:
    // update my_table set col1 = ?, col2 = ? where key_col1 = ? and key_col2 = ?
    // get the table name with regex
    String theTableName = null;
    
    // Simple identifier (unquoted): starts with letter/underscore; then letters/digits/underscores
    String ident = "[A-Za-z_][A-Za-z0-9_]*";
    
    // Column identifier: allow quoted or unquoted
    String columnIdent = "(?:\\\"[^\\\"]+\\\"|" + ident + ")";

    // Qualified name: table, schema.table, or db.schema.table (up to 3 parts)
    String qualified = ident + "(?:\\s*\\.\\s*" + ident + "){0,2}";
    
    // UPDATE <qualifiedTable> [alias] SET
    Pattern tablePattern = Pattern.compile(
        "^\\s*UPDATE\\s+(?<table>" + qualified + ")(?:\\s+" + ident + ")?\\s+SET\\b",
        Pattern.CASE_INSENSITIVE);
    
    Pattern setColPattern = Pattern.compile(
        "(?<col>" + columnIdent + ")\\s*=\\s*\\?",
        Pattern.CASE_INSENSITIVE);
    
    Pattern whereClausePattern = Pattern.compile(
        "\\bWHERE\\b(.*)$",
        Pattern.CASE_INSENSITIVE);
    
    
    Pattern eqParamPattern = Pattern.compile(
        "(?:" + ident + "\\.)?(?<col>" + columnIdent + ")\\s*=\\s*\\?",
        Pattern.CASE_INSENSITIVE);
    
    // --- Table name ---
    Matcher tableMatch = tablePattern.matcher(sql);
    if (!tableMatch.find()) {
        throw new RuntimeException("Could not find table name in SQL: " + sql);
    }
    theTableName = tableMatch.group("table");

    // --- SET columns ---
    String setSection = sql.substring(tableMatch.end());
    int whereIdx = setSection.toLowerCase().indexOf("where");
    if (whereIdx != -1) {
      setSection = setSection.substring(0, whereIdx);
    }
    List<String> setCols = new ArrayList<>();
    Matcher setMatcher = setColPattern.matcher(setSection);
    while (setMatcher.find()) {
      setCols.add(setMatcher.group("col"));
    }

    // --- WHERE PK columns ---
    List<String> pkCols = new ArrayList<>();
    Matcher whereMatch = whereClausePattern.matcher(sql);
    if (whereMatch.find()) {
      String where = whereMatch.group(1);
      Matcher m = eqParamPattern.matcher(where);
      while (m.find()) {
        pkCols.add(m.group("col"));
      }
    }
    if (pkCols.isEmpty()) {
      throw new RuntimeException("No key columns found in WHERE clause: " + sql);
    }

    GcDbAccess gcDbAccess = this.cloneDbAccess();
    // assign the table name
    gcDbAccess.tableName(theTableName);
    // set batch size as number of rows
    gcDbAccess.batchSize(this.batchBindVars.size());
    int rowsAffected = gcDbAccess.snowflakeUpdate(setCols, pkCols);
    int[] batchResult = new int[this.batchBindVars.size()];
    // if not then we dont really know what happened
    if (rowsAffected == this.batchBindVars.size()) {
      for (int i=0;i<this.batchBindVars.size();i++) {
        batchResult[i] = 1;
      }
    }
    return batchResult;
  }


  /**
   * Create the object of type T from the resultSet and add it to the list if the list is not null.
   * @param clazz is the class type to return.
   * @param fieldIsIncludedInResults is a map that allows us to check if the resultset field maps to the object only once for each query.
   * @param resultSet is the row of data.
   * @param theList is the list to add to if not null.
   * @param <T> is the class type to return.
   * @return the object.
   * @throws Exception 
   */
  private <T> T addObjectToList(Class<T> clazz, Map<String, Boolean> fieldIsIncludedInResults, ResultSet resultSet, List<T> theList) throws Exception{
    // We are either setting fields of a class that has at least one persistable annotation.
    if (GcPersistableHelper.hasPersistableAnnotation(clazz)){

      // Make a new instance to assign properties to.
      T t = clazz.newInstance();

      // Check each field of the class for persistability and try to assign if if possible.
      for (Field field : GcPersistableHelper.heirarchicalFields(clazz)){
        if (GcPersistableHelper.isSelect(field, clazz)){
          String columnName = GcPersistableHelper.columnName(field);

          // Make sure that we have the column data.
          Boolean columnInQueryResults = fieldIsIncludedInResults.get(columnName);
          if (columnInQueryResults == null){
            try {
              resultSet.findColumn(columnName);
              fieldIsIncludedInResults.put(columnName, new Boolean(true));
              columnInQueryResults = new Boolean(true);
            } catch (SQLException e){
              fieldIsIncludedInResults.put(columnName, new Boolean(false));
              columnInQueryResults = new Boolean(false);
            }
          }
          if (columnInQueryResults){
            int columnNumberOneIndexed = retrieveColumnNumberOneIndexed(columnName);
            Object value = retrieveObjectFromResultSetByIndex(resultSet, columnNumberOneIndexed);
            boundDataConversion.setFieldValue(t, field, value);
          }
        }
      }
      // Add the hydrated object to the list.
      if (theList != null){
        theList.add(t);
      }
      return t;
    } 


    // If someone is selecting a list of Map then we are just going to put the object and column name in the map.
    if (clazz.isAssignableFrom(Map.class)){
      int columnCount = resultSet.getMetaData().getColumnCount();
      Map<Object, Object> results = new LinkedHashMap<Object, Object>();
      for (int columnNumber = 1; columnNumber <= columnCount; columnNumber++){
        Object value = retrieveObjectFromResultSetByIndex(resultSet, columnNumber);
        results.put(resultSet.getMetaData().getColumnName(columnNumber).toLowerCase(), value);
      }
      @SuppressWarnings("unchecked")
      T t = (T)results;
      if (theList != null){
        theList.add(t);
      }
      return t;
    }

    // If someone is selecting a list of Map then we are just going to put the object and column name in the map.
    if (clazz.isAssignableFrom(Object[].class)){
      int columnCount = resultSet.getMetaData().getColumnCount();
      Object[] results = new Object[columnCount];
      for (int columnNumber = 1; columnNumber <= columnCount; columnNumber++){
        Object value = retrieveObjectFromResultSetByIndex(resultSet, columnNumber);
        results[columnNumber-1] = value;
      }
      @SuppressWarnings("unchecked")
      T t = (T)results;
      if (theList != null){
        theList.add(t);
      }
      return t;
    }
    // If someone is selecting a list of Map then we are just going to put the object and column name in the map.
    if (clazz.isAssignableFrom(String[].class)){
      int columnCount = resultSet.getMetaData().getColumnCount();
      String[] results = new String[columnCount];
      for (int columnNumber = 1; columnNumber <= columnCount; columnNumber++){
        Object value = retrieveObjectFromResultSetByIndex(resultSet, columnNumber);
        results[columnNumber-1] = boundDataConversion.getFieldValue(String.class, value);
      }
      @SuppressWarnings("unchecked")
      T t = (T)results;
      if (theList != null){
        theList.add(t);
      }
      return t;
    }

    // Or we are just returning a primitive or single object such as Long, etc.
    Object value = retrieveObjectFromResultSetByIndex(resultSet, 1);
    T t = boundDataConversion.getFieldValue(clazz, value);
    if (theList != null){
      theList.add(t);
    }
    return t;


  }

  /**
   * get a column index (1 indexed) from columnName
   * @param columnName
   * @return
   * @throws SQLException
   */
  private int retrieveColumnNumberOneIndexed(String columnName) throws SQLException {
    if (this.resultSetMetadataColumnNameLowerToIndex == null) {
      this.resultSetMetadataColumnNameLowerToIndex = new HashMap<String, Integer>();
      for (int columnOneIndex=1;columnOneIndex<=this.resultSetMetaData.getColumnCount();columnOneIndex++) {
        String columnLabel = this.resultSetMetaData.getColumnLabel(columnOneIndex);
        columnLabel = columnLabel.toLowerCase();
        
        if (this.resultSetMetadataColumnNameLowerToIndex.containsKey(columnLabel) && this.resultSetMetadataColumnNameLowerToIndex.get(columnLabel) != columnOneIndex) {
          throw new RuntimeException("Indexing " + columnLabel + " more than once!  Check sql.");
        }
        
        this.resultSetMetadataColumnNameLowerToIndex.put(columnLabel, columnOneIndex);
      }
    }
    columnName = columnName.toLowerCase();
    if (!this.resultSetMetadataColumnNameLowerToIndex.containsKey(columnName)) {
      throw new RuntimeException("Cant find column name '" + columnName + "' ! " + GrouperClientUtils.toStringForLog(this.resultSetMetadataColumnNameLowerToIndex));
    }
    return this.resultSetMetadataColumnNameLowerToIndex.get(columnName);
  }
  
  /**
   * get a cell value from database, will return string, bigdecimal, boolean, timestamp, byte[]
   * @param resultSet
   * @param columnNumberOneIndexed
   * @return
   * @throws SQLException
   */
  private Object retrieveObjectFromResultSetByIndex(ResultSet resultSet, int columnNumberOneIndexed) throws SQLException {
    int type = this.resultSetMetaData.getColumnType(columnNumberOneIndexed);
    switch (type) {
      case Types.BIGINT: 
      case Types.INTEGER:
      case Types.SMALLINT:
      case Types.TINYINT:
        
        BigDecimal bigDecimal = resultSet.getBigDecimal(columnNumberOneIndexed);
        //  if (bigDecimal == null) {
        //    return null;
        //  }
        //  return bigDecimal.longValue();
        return bigDecimal;
        
      case Types.DECIMAL:
      case Types.DOUBLE:
      case Types.FLOAT:
      case Types.NUMERIC:
      case Types.REAL:
       
        bigDecimal = resultSet.getBigDecimal(columnNumberOneIndexed);
        //  if (bigDecimal == null) {
        //    return null;
        //  }
        //  if (this.resultSetMetaData.getScale(columnNumberOneIndexed) == 0) {
        //    return bigDecimal.longValue();
        //  }
        // if we want to go down this path, need to check to see if has decimal and convert to long
        return bigDecimal;
        
      case Types.BIT:
      case Types.BOOLEAN:
        return resultSet.getBoolean(columnNumberOneIndexed);
        
      case Types.CHAR:
      case Types.VARCHAR:
      case Types.LONGVARCHAR:
      case Types.NCHAR:
      case Types.NVARCHAR:
      case Types.LONGNVARCHAR:

        return resultSet.getString(columnNumberOneIndexed);

      case Types.DATE:
      case Types.TIMESTAMP:
        
        return resultSet.getTimestamp(columnNumberOneIndexed);

      case Types.CLOB:
        Clob clob = resultSet.getClob(columnNumberOneIndexed);
        return clob != null ? clob.getSubString(1, (int) clob.length()) : null;
        
      // postgres bytea reports BINARY, mysql (LONG|MEDIUM)BLOB reports LONGVARBINARY, oracle RAW reports VARBINARY.
      // note: oracle stores an empty byte[] as null
      case Types.BINARY:
      case Types.VARBINARY:
      case Types.LONGVARBINARY:

        return resultSet.getBytes(columnNumberOneIndexed);

      // oracle BLOB.  This reads the whole value into memory, which is limited to 2GB (int length)
      case Types.BLOB:
        Blob blob = resultSet.getBlob(columnNumberOneIndexed);
        if (blob == null) {
          return null;
        }
        try {
          return blob.getBytes(1, (int) blob.length());
        } finally {
          // release the locator resources now instead of at the end of the transaction
          try {
            blob.free();
          } catch (Exception e) {
            LOG.debug("error freeing blob", e);
          }
        }

      case Types.OTHER: 

        return resultSet.getObject(columnNumberOneIndexed);

      default:
        throw new RuntimeException("Not expecting column type: " + type);
    }
    
  }
  
  /**
   * Cached queries, exposed mostly for testing, you should not need direct access to this.
   * @return the dbQueryCacheMap
   */
  public static Map<MultiKey, GcDbQueryCache> getGcDbQueryCacheMap() {
    return dbQueryCacheMap;
  }


  /**
   * The map containing reports if they have been turned on.
   * @return the queriesAndMillis
   */
  public static Map<String, GcQueryReport> getQueriesAndMillis() {
    return queriesAndMillis;
  }



  /**
   * Select the objects from the query cache.
   * @param isList is whether a list is being selected or not.
   * @param clazz is the type of thing being selected.
   * @return the cached object if it exists or null.
   */
  private Object selectFromQueryCache(boolean isList, Class<?> clazz){
    if (this.cacheMinutes == null || !GrouperClientUtils.isBlank(this.selectMultipleColumnName)){
      return null;
    }
    MultiKey queryKey = queryCacheKey(isList, clazz);
    GcDbQueryCache dbQueryCache = dbQueryCacheMap.get(queryKey);
    if (dbQueryCache == null){
      return null;
    }
    return dbQueryCache.getThingBeingCached();
  }


  /**
   * Set the object(s) to the query cache.
   * @param isList is whether a list is being selected or not.
   * @param clazz is the type of thing being selected.
   * @param thingBeingCached is the object(s) being cached.
   */
  private void populateQueryCache(Class<?> clazz, Object thingBeingCached, boolean isList){
    if (this.cacheMinutes == null || !GrouperClientUtils.isBlank(this.selectMultipleColumnName)){
      return;
    }
    MultiKey queryKey = this.queryCacheKey(isList, clazz);
    dbQueryCacheMap.put(queryKey, new GcDbQueryCache(this.cacheMinutes, thingBeingCached));
  }


  /**
   * A key unique to the current state of this dbaccess.
   * @param isList is whether a list is being selected or not.
   * @param clazz is the type of thing being selected.
   * @return the key.
   */
  private MultiKey queryCacheKey(boolean isList, Class<?> clazz){
    
    List<Object> key = new ArrayList<Object>();
    key.add(this.sql);
    key.add(clazz.getName());
    key.add(isList);
    //why is this in here?
    //key.add(queryTimeoutSeconds);

    if (this.bindVars != null && this.bindVars.size() > 0){
      for (Object bindVar : this.bindVars){
        key.add(bindVar);
      }
    }
    if (this.batchBindVars != null && this.batchBindVars.size() > 0){
      for (List<Object> bindVarList : this.batchBindVars){
        for (Object bindVar : bindVarList){
          key.add(bindVar);
        }
      }
    }
    if (this.primaryKeys != null){
      for (Object primaryKey : this.primaryKeys){
        key.add(primaryKey);
      }
    }
    return new MultiKey(key.toArray());
  }


  /**
   * Clone the existing dbAccess.
   * @return the cloned baccess.
   */
  public GcDbAccess cloneDbAccess(){
    GcDbAccess dbAccess = new GcDbAccess();
    for (Field field : GcDbAccess.class.getDeclaredFields()){
      if (Modifier.isStatic(field.getModifiers())) {
        continue;
      }
      try {
        field.setAccessible(true);
        field.set(dbAccess, field.get(this));
      } catch (Exception e) {
        throw new RuntimeException("Cannot clone value of field " + field.getName());
      } 
    }
    return dbAccess;
  }

  /**
   * @param connectionName
   * @param url
   * @return the connection
   * @throws ClassNotFoundException
   * @throws SQLException
   */
  public static Connection connectionHelper(String connectionName, final String[] url)
      throws ClassNotFoundException, SQLException {
    if (grouperIsStarted) {
      return connectionGetFromPool(connectionName, url);
    }
    try {
      
      // try anyways?
      return connectionGetFromPool(connectionName, url);
      
    } catch (Exception e) {
      // ignore
    }
    return connectionCreateNew(connectionName, url);
  }

  /**
   * pass in a connection to leverage transactions from caller
   * <pre>
   * HibernateSession.callbackHibernateSession(GrouperTransactionType.READ_WRITE_NEW, AuditControl.WILL_NOT_AUDIT, new HibernateHandler() {
   *  
   *  @Override
   *  public Object callback(HibernateHandlerBean hibernateHandlerBean)
   *      throws GrouperDAOException {
   *
   *    new GroupSave(grouperSession).assignCreateParentStemsIfNotExist(true).assignName("test:testGroup").save();
   *       
   *    Connection connection = ((SessionImpl)hibernateHandlerBean.getHibernateSession().getSession()).connection();
   *        
   *    new GcDbAccess().connection(connection).
   *      sql("insert into grouper_loader_log (id, job_name, status, job_type, started_time) values (?, ?, ?, ?, ?)").
   *      addBindVar(GrouperUuid.getUuid()).addBindVar("OTHER_JOB_attestationDaemon").addBindVar("SUCCESS").
   *      addBindVar("OTHER_JOB").addBindVar(new Timestamp(System.currentTimeMillis())).executeSql();
   *                
   *    return null;
   *  }
   * });
   * </pre>
   * @param connection
   * @return
   */
  public GcDbAccess connection(Connection connection) {
    this.connection = connection;
    
    if (connection != null) {
      this.connectionProvided = true;
    }
    
    return this;
  }

  /**
   * insert into a temp table then delete from real table.  you must set tableName and batchBindVars (first things setting, then primary keys)
   * you can set the schema if there is a different schema for the temp table than the connection default
   * batchSize is ignored, it will be determined by the batchBindVars size
   * @param nonPrimaryKeyColumns is in the same order as the last batchBindVars.  
   * @param primaryKeyColumns in the same order as the first batchBindVars.  
   * The number of primary key columns plus the nonPrimaryKeyColumns must match the number of bind vars in each row
   * @return the executeUpdate result
   */
  public int snowflakeUpdate(List<String> nonPrimaryKeyColumns, List<String> primaryKeyColumns) {
  
    // throw exception if tableName is not set
    if (GrouperClientUtils.isBlank(this.tableName)) {
      throw new RuntimeException("tableName must be set!");
    }
    
    // throw exception if primary keys are not set
    if (primaryKeyColumns == null || primaryKeyColumns.size() == 0) {
      throw new RuntimeException("primaryKeyColumns must be set!");
    }
    
    // throw exception if nonPrimaryKeyColumns are not set
    if (nonPrimaryKeyColumns == null || nonPrimaryKeyColumns.size() == 0) {
      throw new RuntimeException("nonPrimaryKeyColumns must be set!");
    }
    
    // batch bind vars must be set
    if (this.batchBindVars == null || this.batchBindVars.size() == 0) {
      throw new RuntimeException("batchBindVars must be set!");
    }
    
    return callbackConnection(new GcConnectionCallback<Integer>() {
  
      @Override
      public Integer callback(Connection connection) {
  
        String tempTableName = GrouperClientUtils.isBlank(GcDbAccess.this.schema) ? "" : (GcDbAccess.this.schema + ".");
        tempTableName += "TEMP_TABLE_" + GrouperClientUtils.uniqueId() + "_" + System.currentTimeMillis();
        RuntimeException runtimeException = null;
        
        PreparedStatement preparedStatement = null;
  
        try {
          
          // create temporary table
          try {
            preparedStatement = connection.prepareStatement("CREATE TEMPORARY TABLE " + tempTableName + " LIKE " + GcDbAccess.this.tableName);
            preparedStatement.executeUpdate();
          } finally {
            GrouperClientUtils.closeQuietly(preparedStatement);
          }
          
          StringBuilder insertSql = new StringBuilder("insert into " + tempTableName + " (");
          
          // append key columns with a comma after each one except the last
          for (int i=0;i<nonPrimaryKeyColumns.size();i++) {
            insertSql.append(nonPrimaryKeyColumns.get(i));
            insertSql.append(", ");
          }
          // append non key columns with a comma after each one except the last
          for (int i=0;i<primaryKeyColumns.size();i++) {
            insertSql.append(primaryKeyColumns.get(i));
            if (i<primaryKeyColumns.size()-1) {
              insertSql.append(", ");
            }
          }
          insertSql.append(") values (");
          
          // append question marks with a comma after each one except the last
          for (int i=0;i<nonPrimaryKeyColumns.size();i++) {
            insertSql.append("?");
            insertSql.append(", ");
          }
          for (int i=0;i<primaryKeyColumns.size();i++) {
            insertSql.append("?");
            if (i<primaryKeyColumns.size()-1) {
              insertSql.append(", ");
            }
          }
          insertSql.append(")");
          
          String sqlToRecord = insertSql.toString();
  
          try {
  
            preparedStatement = connection.prepareStatement(sqlToRecord);
  
            // Set the query timeout if there is one.
            if (GcDbAccess.this.queryTimeoutSeconds != null){
              preparedStatement.setQueryTimeout(GcDbAccess.this.queryTimeoutSeconds);
            }
  
            // Add batch bind variables if we have them.
            for (List<Object> theBindVars : GcDbAccess.this.batchBindVars){
              int i = 1;
              for (Object bindVar : theBindVars){
                boundDataConversion.addBindVariableToStatement(preparedStatement, bindVar, i);
                i++;
              }
              preparedStatement.addBatch();
            }
  
            // Add batch bind variables if we have them.
            Long startTime = System.nanoTime();
            preparedStatement.executeBatch();
            GcDbAccess.this.addQueryToQueriesAndMillis(sqlToRecord, startTime);
          } finally {
            GrouperClientUtils.closeQuietly(preparedStatement);
          }

          // example merge statement
          //  "MERGE INTO temp_table AS target USING " + tempTableName + " AS source ON target.temp_col1 = source.temp_col1 "
          //  + " WHEN MATCHED THEN UPDATE SET target.temp_col2 = source.temp_col2 "

          StringBuilder mergeSql = new StringBuilder("MERGE INTO " + GcDbAccess.this.tableName + " AS target USING " + tempTableName + " AS source ON ");
          // append key columns with AND after each one except the last
          for (int i=0;i<primaryKeyColumns.size();i++) {
            mergeSql.append("target.").append(primaryKeyColumns.get(i)).append(" = source.").append(primaryKeyColumns.get(i));
            if (i<primaryKeyColumns.size()-1) {
              mergeSql.append(" AND ");
            }
          }
          mergeSql.append(" WHEN MATCHED THEN UPDATE SET ");
          // append non key columns with commans after each one except the last
          for (int i=0;i<nonPrimaryKeyColumns.size();i++) {
            mergeSql.append("target.").append(nonPrimaryKeyColumns.get(i)).append(" = source.").append(nonPrimaryKeyColumns.get(i));
            if (i<nonPrimaryKeyColumns.size()-1) {
              mergeSql.append(", ");
            }
          }
          
          // run the merge statement
          try {
            preparedStatement = connection.prepareStatement(mergeSql.toString());
            return preparedStatement.executeUpdate();
          } finally {
            GrouperClientUtils.closeQuietly(preparedStatement);
          }
  
        } catch (Exception e) {
          if (runtimeException == null) {
            if (e instanceof RuntimeException) {
              runtimeException = (RuntimeException)e;
            } else {
              runtimeException = new RuntimeException(e);
            }
          } else {
            runtimeException.addSuppressed(e);
          }
        } finally {
          
          // delete the temp table
          try {
            preparedStatement = connection.prepareStatement("DROP TABLE IF EXISTS " + tempTableName);
            preparedStatement.executeUpdate();
            
          } catch (Exception e) {
            if (runtimeException == null) {
              if (e instanceof RuntimeException) {
                runtimeException = (RuntimeException)e;
              } else {
                runtimeException = new RuntimeException(e);
              }
            } else {
              runtimeException.addSuppressed(e);
            }
          } finally {
            GrouperClientUtils.closeQuietly(preparedStatement);
          }
  
          if (runtimeException != null) {
            throw runtimeException;
          }
        }
  
        return null;
      }
      
    });

  }

  /**
   * add paging (LIMIT/OFFSET) to a SQL query, vendor-appropriate.
   * Detects the database vendor from the JDBC connection metadata.
   * Page numbers are 1-based (first page is 1).
   * @param connection the JDBC connection (used for vendor detection)
   * @param sql the SQL query
   * @param thePageNumber 1-based page number
   * @param thePageSize number of rows per page
   * @return the SQL with paging appended
   */
  static String addPagingSql(Connection connection, String sql, int thePageNumber, int thePageSize) {
    int offset = (thePageNumber - 1) * thePageSize;
    boolean isOracle = false;
    try {
      String productName = connection.getMetaData().getDatabaseProductName();
      isOracle = productName != null && productName.toLowerCase().contains("oracle");
    } catch (Exception e) {
      // fall through to default (LIMIT/OFFSET)
    }
    if (isOracle) {
      // Oracle 12c+ supports OFFSET/FETCH (SQL:2008 standard)
      return sql + " OFFSET " + offset + " ROWS FETCH NEXT " + thePageSize + " ROWS ONLY";
    }
    // PostgreSQL and MySQL both support LIMIT/OFFSET
    return sql + " LIMIT " + thePageSize + " OFFSET " + offset;
  }
}
