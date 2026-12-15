/**
 * @author mchyzer
 * $Id$
 */
package edu.internet2.middleware.grouperClient.jdbc.tableSync;

import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;

import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.collections.MultiKey;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.grouperClient.jdbc.GcResultSetCallback;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcTableSyncColumnMetadata.ColumnType;
import edu.internet2.middleware.grouperClient.util.ExpirableCache;
import edu.internet2.middleware.grouperClient.util.GrouperClientCommonUtils;
import edu.internet2.middleware.grouperClient.util.GrouperClientConfig;
import edu.internet2.middleware.grouperClient.util.GrouperClientUtils;


/**
 * metadata for connection name and table name
 */
public class GcTableSyncTableMetadata {

  /**
   * keep this for error handling
   */
  private String metadataQuery = null;
  
  private boolean quotesInitted = false;
  
  /**
   * dont refer to this directly, call method: quoteForColumnsInSql()
   */
  private String quoteForColumnsInSql = "XXX";

  public String quoteForColumnsInSql() {
    if (!quotesInitted) {
      
      quoteForColumnsInSql = GcDbAccess.quoteForColumnsInSql(this.connectionName);
      quotesInitted = true;
    }
    return quoteForColumnsInSql;
  }
  
  /**
   * input: a,b,c
   * output: "a","b","c"
   * @param columns
   * @return
   */
  public String quoteStrings(String columns) {
    if (GrouperClientUtils.isBlank(columns)) {
      return columns;
    }
    StringBuilder result = new StringBuilder();
    boolean first = true;
    for (String column : GrouperClientUtils.splitTrim(columns, ",")) {
      if (!first) {
        result.append(",");
      }
      if (column.startsWith("\"") && column.endsWith("\"")) {
        result.append(column);
      } else {
        result.append(quoteForColumnsInSql()).append(column).append(quoteForColumnsInSql());
      }
      
      first = false;
    }
    return result.toString();
  }
  /**
   * append the primary key where clause
   * @param sql
   */
  public String queryWherePrimaryKey() {
    return queryWherePrimaryKey(null);
  }

  /**
   * append the primary key where clause.  "col = ?" never matches a null, so null values in the primary key
   * are "col is null" and are not bind variables (see GcTableSyncSubtype.primaryKeyNonNullValues())
   * @param primaryKey values in primary key column order, or null for "col = ?" on every column
   * @return the where clause
   */
  public String queryWherePrimaryKey(MultiKey primaryKey) {

    if (GrouperClientUtils.length(this.getPrimaryKey()) == 0) {
      throw new RuntimeException("No primary key for '" + this.tableName + "'!");
    }
    if (primaryKey != null && primaryKey.size() != this.getPrimaryKey().size()) {
      throw new RuntimeException("Expecting " + this.getPrimaryKey().size() + " primary key values for '" + this.tableName + "' but was " + primaryKey.size());
    }
    StringBuilder result = new StringBuilder();
    
    for (int i=0; i<this.getPrimaryKey().size(); i++) {
      
      GcTableSyncColumnMetadata gcTableSyncColumnMetadata = this.getPrimaryKey().get(i);
      
      if (i > 0) {
        result.append(" and ");
      }
      
      result.append(" ").append(quoteForColumnsInSql()).append(gcTableSyncColumnMetadata.getColumnName()).append(quoteForColumnsInSql());
      result.append(primaryKey != null && primaryKey.getKey(i) == null ? " is null " : " = ? ");
    }
    
    return result.toString();
  }

  /**
   * append the nonprimary key update clause
   * @param sql
   */
  public String queryUpdateNonPrimaryKey() {
    
    if (GrouperClientUtils.length(this.getNonPrimaryKey()) == 0) {
      throw new RuntimeException("No non-primary key for '" + this.tableName + "'!");
    }
    boolean first = true;
    StringBuilder result = new StringBuilder();
    
    for (GcTableSyncColumnMetadata gcTableSyncColumnMetadata : this.getNonPrimaryKey()) {
      
      if (!first) {
        result.append(" , ");
      }
      
      result.append(" ").append(quoteForColumnsInSql()).append(gcTableSyncColumnMetadata.getColumnName()).append(quoteForColumnsInSql()).append(" = ? ");
      
      first = false;
    }
    
    return result.toString();
  }

  /**
   * non primary key col(s), which is sync'ed columns with primary key removed
   */
  private List<GcTableSyncColumnMetadata> nonPrimaryKey;

  /**
   * column in progress table which increments as integer or timestamp
   */
  private GcTableSyncColumnMetadata incrementalProgressColumn;
  
  /**
   * column in progress table which increments as integer or timestamp
   * @return column
   */
  public GcTableSyncColumnMetadata getIncrementalProgressColumn() {
    return this.incrementalProgressColumn;
  }

  /**
   * column in progress table which increments as integer or timestamp
   * @param incrementalProgressColumn1
   */
  public void setIncrementalProgressColumn(
      GcTableSyncColumnMetadata incrementalProgressColumn1) {
    this.incrementalProgressColumn = incrementalProgressColumn1;
  }

  /**
   * 
   * @param incrementalProgressColumnName
   */
  public void assignIncrementalProgressColumn(String incrementalProgressColumnName) {
    this.incrementalProgressColumn = this.lookupColumn(incrementalProgressColumnName, true);
  }

  /**
   * "primary key" col(s), as assigned by configuration
   */
  private List<GcTableSyncColumnMetadata> primaryKeyColumns;

  /**
   * 
   */
  private Map<String, GcTableSyncColumnMetadata> columnUpperNameToGcColumnMetadata;
  
  /**
   * find metadata for columns
   * @param columnNames
   * @return the list of columns
   */
  public List<GcTableSyncColumnMetadata> lookupColumns(String columnNames) {
    if (GrouperClientUtils.isBlank(columnNames)) {
      throw new RuntimeException("Pass in columns for " + this.getConnectionName() + " -> " + this.getTableName());
    }
    
    List<GcTableSyncColumnMetadata> result = new ArrayList<GcTableSyncColumnMetadata>();
    
    if (GrouperClientUtils.equals(columnNames, "*")) {
      result.addAll(this.getColumnMetadata());
    } else {
      
      for (String columnName : GrouperClientUtils.splitTrim(columnNames, ",")) {
        GcTableSyncColumnMetadata gcTableSyncColumnMetadata = lookupColumn(columnName, true);
        result.add(gcTableSyncColumnMetadata);
      }
    }
    
    return result;
  }
  
  /**
   * lookup a column by name (case insensitive)
   * @param columnName
   * @param exceptionOnNotFound
   * @return the column metadata
   */
  public GcTableSyncColumnMetadata lookupColumn(String columnName, boolean exceptionOnNotFound) {
    
    if (this.columnUpperNameToGcColumnMetadata == null) {
      
      if (GrouperClientUtils.length(this.columnMetadata) == 0) {
        throw new RuntimeException("Cant find table metadata for " + this.connectionName + " -> " + this.tableName + "!");
      }
      
      Map<String, GcTableSyncColumnMetadata> tempColumnUpperNameToGcColumnMetadata = new HashMap<String, GcTableSyncColumnMetadata>();
      
      for (GcTableSyncColumnMetadata gcTableSyncColumnMetadata : this.columnMetadata) {
        tempColumnUpperNameToGcColumnMetadata.put(gcTableSyncColumnMetadata.getColumnName().toUpperCase(), gcTableSyncColumnMetadata);
      }
      
      this.columnUpperNameToGcColumnMetadata = tempColumnUpperNameToGcColumnMetadata;
    }
    
    GcTableSyncColumnMetadata gcTableSyncColumnMetadata = this.columnUpperNameToGcColumnMetadata.get(columnName.toUpperCase());
    
    if (gcTableSyncColumnMetadata == null && exceptionOnNotFound) {
      throw new RuntimeException("Cant find " + this.connectionName + " -> " 
          + (GrouperClientUtils.isBlank(this.tableName) ? ("(" + this.metadataQuery + ")") : this.tableName) + " -> " + columnName);
    }
    
    return gcTableSyncColumnMetadata;
    
  }
  
  /**
   * cache database metadata for a little while
   */
  private static ExpirableCache<MultiKey, GcTableSyncTableMetadata> metadataCache = null;

  /**
   * cache metadata for tables for a little while
   * @return the cache
   */
  private static ExpirableCache<MultiKey, GcTableSyncTableMetadata> metadataCache() {
    if (metadataCache == null) {
      metadataCache = new ExpirableCache(GrouperClientConfig.retrieveConfig().propertyValueInt("tableSyncMetadataCacheMinutes", 10));
    }
    return metadataCache;
  }

  /**
   * get metadata for table
   * @param connectionName
   * @param tableName
   * @return the metadata for a connection, table, and query
   */
  public static GcTableSyncTableMetadata retrieveTableMetadataFromCacheOrDatabase(String connectionName, String tableName) {
    
    MultiKey multiKey = new MultiKey(connectionName, tableName);
    GcTableSyncTableMetadata gcTableSyncTableMetadata = metadataCache().get(multiKey);
    if (gcTableSyncTableMetadata != null) {
      return gcTableSyncTableMetadata;
    }
    
    gcTableSyncTableMetadata = retrieveTableMetadataFromDatabase(connectionName, tableName);
    metadataCache().put(multiKey, gcTableSyncTableMetadata);
    return gcTableSyncTableMetadata;
  }

  /**
   * get metadata for table
   * @param connectionName
   * @param query
   * @return the metadata for a connection, table, and query
   */
  public static GcTableSyncTableMetadata retrieveQueryMetadataFromCacheOrDatabase(String connectionName, String query) {
    
    MultiKey multiKey = new MultiKey(connectionName, query);
    GcTableSyncTableMetadata gcTableSyncTableMetadata = metadataCache().get(multiKey);
    if (gcTableSyncTableMetadata != null) {
      return gcTableSyncTableMetadata;
    }
    
    gcTableSyncTableMetadata = retrieveQueryMetadataFromDatabase(connectionName, query);
    metadataCache().put(multiKey, gcTableSyncTableMetadata);
    return gcTableSyncTableMetadata;
  }

  /**
   * get metadata for table
   * @param theConnectionName
   * @param tableName
   * @return the metadata for a connection, table, and query
   */
  public static GcTableSyncTableMetadata retrieveTableMetadataFromDatabase(String theConnectionName, String tableName) {
    
    if (GrouperClientUtils.isBlank(tableName)) {
      throw new RuntimeException("tableName cannot be blank");
    }
    
    String sql = "select * from " + tableName;
    GcTableSyncTableMetadata gcTableSyncTableMetadata = retrieveQueryMetadataFromDatabase(theConnectionName, sql);
    if (GrouperClientUtils.isBlank(gcTableSyncTableMetadata.getTableName())) {
      gcTableSyncTableMetadata.setTableName(tableName);
    }
    return gcTableSyncTableMetadata;
  }

  /**
   * get metadata for table
   * @param theConnectionName
   * @param tableName
   * @return the metadata for a connection, table, and query
   */
  public static GcTableSyncTableMetadata retrieveQueryMetadataFromDatabase(String theConnectionName, String query) {
    return retrieveQueryMetadataFromDatabase(theConnectionName, query, null);
  }

  /**
   * get metadata for table
   * @param theConnectionName
   * @param tableName
   * @return the metadata for a connection, table, and query
   */
  public static GcTableSyncTableMetadata retrieveQueryMetadataFromDatabase(String theConnectionName, String query, List<Object> bindVars) {
    
    if (GrouperClientUtils.isBlank(query)) {
      throw new RuntimeException("query cannot be blank");
    }
    if (GrouperClientUtils.isBlank(theConnectionName)) {
      throw new RuntimeException("connectionName cannot be blank");
    }
    
    if (StringUtils.endsWith(query, ";")) {
      query = query.substring(0, query.length() - 1);
    }
    
    //  + " where 1 != 1"
    // does it already have no records?
    // this isnt going to be perfect and is meant for simple queries without weird whitespace etc
    if (!query.contains("1!=1") && !query.contains("1 != 1")
        && !query.contains("0 = 1") && !query.contains("0=1") && !query.contains("1 = 0") && !query.contains("1=0")) {
      // if union just run query
      if (!query.toLowerCase().contains(" union ")) {
        // does it have a where?
        if (query.contains(" where ") || query.contains(" WHERE ")) {
          // replace like this so it works with order by, group by, etc
          // note this wont work with union
          query = GrouperClientUtils.replace(query, " where ", " where 1!=1 and ");
          query = GrouperClientUtils.replace(query, " WHERE ", " where 1!=1 and ");
        } else {
          if (!query.toLowerCase().contains("where") && !query.toLowerCase().contains(" order ")
              && !query.toLowerCase().contains(" group ")) {
            query += " where 1!=1";
          }
        }
      }
    }
    
    GcTableSyncTableMetadata gcTableSyncTableMetadata = new GcTableSyncTableMetadata();
    gcTableSyncTableMetadata.metadataQuery = query;
    gcTableSyncTableMetadata.setConnectionName(theConnectionName);
    
    final ArrayList<GcTableSyncColumnMetadata> gcTableSyncColumnMetadatas = new ArrayList<GcTableSyncColumnMetadata>();
    gcTableSyncTableMetadata.setColumnMetadata(gcTableSyncColumnMetadatas);
    
    try {
      // go to database from and look up metadata
      GcDbAccess gcDbAccess = new GcDbAccess().connectionName(theConnectionName).sql(query);
      
      if (bindVars != null) {
        gcDbAccess.bindVars(bindVars);
      }
      
      gcDbAccess.callbackResultSet(new GcResultSetCallback() {
  
        @Override
        public Object callback(ResultSet resultSet) throws Exception {
          
          ResultSetMetaData resultSetMetaData = resultSet.getMetaData();
  
//          if (resultSetMetaData.getColumnCount() > 0) {
//            gcTableSyncTableMetadata.setTableName(resultSetMetaData.getTableName(1));
//          }
          
          for (int i=0;i<resultSetMetaData.getColumnCount();i++) {
            GcTableSyncColumnMetadata gcTableSyncColumnMetadata = new GcTableSyncColumnMetadata();
            // label is the alias and column name is the column name
            String columnName = GrouperClientUtils.defaultIfBlank(resultSetMetaData.getColumnLabel(i+1), resultSetMetaData.getColumnName(i+1));
            int dataType = resultSetMetaData.getColumnType(i+1);
            String typeName = resultSetMetaData.getColumnTypeName(i+1);
  
            gcTableSyncColumnMetadata.setColumnIndexZeroIndexed(i);
            
            gcTableSyncColumnMetadata.setColumnName(columnName);
            // dont add to set until the column name is set since it orders by that
            gcTableSyncColumnMetadatas.add(gcTableSyncColumnMetadata);

            switch (dataType) {
              case Types.BIGINT: 
              case Types.DECIMAL:
              case Types.DOUBLE:
              case Types.FLOAT:
              case Types.INTEGER:
              case Types.NUMERIC:
              case Types.REAL:
              case Types.SMALLINT:
              case Types.TINYINT:
                
                gcTableSyncColumnMetadata.setColumnType(ColumnType.NUMERIC);
                {
                  int precision = resultSetMetaData.getPrecision(i+1);
                  gcTableSyncColumnMetadata.setPrecision(precision);
                }
  
                {
                  int scale = resultSetMetaData.getScale(i+1);
                  gcTableSyncColumnMetadata.setScale(scale);
                }
                break;
                
              case Types.BIT:
              case Types.BOOLEAN:
  
                gcTableSyncColumnMetadata.setColumnType(ColumnType.BOOLEAN);
                {
                  int columnDisplaySize = resultSetMetaData.getColumnDisplaySize(i+1);
                  gcTableSyncColumnMetadata.setColumnDisplaySize(columnDisplaySize);
                }
                break;
              case Types.CHAR:
              case Types.VARCHAR:
              case Types.LONGVARCHAR:
              case Types.NCHAR:
              case Types.NVARCHAR:
              case Types.LONGNVARCHAR:
  
                gcTableSyncColumnMetadata.setColumnType(ColumnType.STRING);
                {
                  int columnDisplaySize = resultSetMetaData.getColumnDisplaySize(i+1);
                  gcTableSyncColumnMetadata.setColumnDisplaySize(columnDisplaySize);
                }
                break;
  
              case Types.DATE:
                
                gcTableSyncColumnMetadata.setColumnType(ColumnType.TIMESTAMP);
                // a DATE column has no time part, so the time part must not be part of the compare
                gcTableSyncColumnMetadata.setDateOnly(true);
                break;

              case Types.TIMESTAMP:
                
                gcTableSyncColumnMetadata.setColumnType(ColumnType.TIMESTAMP);
                break; 
                
              case Types.OTHER: 

                gcTableSyncColumnMetadata.setColumnType(ColumnType.UUID);
                break; 
              
              default:
                throw new RuntimeException("Type not supported: " + dataType + ", " + typeName);
                
  
            }
          }
          
          Collections.sort(gcTableSyncColumnMetadatas, new Comparator<GcTableSyncColumnMetadata>() {
  
            @Override
            public int compare(GcTableSyncColumnMetadata o1, GcTableSyncColumnMetadata o2) {
              
              if (o1 == o2) {
                return 0;
              }
              if (o1 == null) {
                return -1;
              }
              if (o2 == null) {
                return 1;
              }
              return o1.getColumnName().toLowerCase().compareTo(o2.getColumnName().toLowerCase());
            }
          });
          
          return null;
        }
        
      });
    } catch (RuntimeException e) {      
      RuntimeException e2 = GrouperClientCommonUtils.createRuntimeExceptionWithMessage(e, "Error finding metadata for '" + query + "' in database: '" + theConnectionName + "'");
      throw e2;
    }

    if (gcTableSyncColumnMetadatas.size() == 0) {
      throw new RuntimeException("Cant find table metadata for '" + query + "' in database: '" + theConnectionName + "'");
    }

    return gcTableSyncTableMetadata;
  }


  
  public String getMetadataQuery() {
    return metadataQuery;
  }

  /**
   * @return the connectionName
   */
  public String getConnectionName() {
    return this.connectionName;
  }

  
  /**
   * @param connectionName the connectionName to set
   */
  public void setConnectionName(String connectionName) {
    this.connectionName = connectionName;
  }

  
  /**
   * @return the tableName
   */
  public String getTableName() {
    return this.tableName;
  }

  
  /**
   * @param tableName the tableName to set
   */
  public void setTableName(String tableName) {
    this.tableName = tableName;
  }

  /** 
   * database connection name
   */
  private String connectionName;
  
  /**
   * database connection name or readonly
   */
  private String connectionNameOrReadonly;
  
  /**
   * database connection name or readonly
   * @return connection name
   */
  public String getConnectionNameOrReadonly() {
    return this.connectionNameOrReadonly;
  }

  /**
   * database connection name or readonly
   * @param connectionNameOrReadonly1
   */
  public void setConnectionNameOrReadonly(String connectionNameOrReadonly1) {
    this.connectionNameOrReadonly = connectionNameOrReadonly1;
  }

  /**
   * table name (could include schema at front)
   */
  private String tableName;
  
  /**
   * 
   */
  public GcTableSyncTableMetadata() {
  }
  
  /**
   * columns in table
   */
  private List<GcTableSyncColumnMetadata> columnMetadata;

  /**
   * all columns to sync that we care about
   */
  private List<GcTableSyncColumnMetadata> columns;

  /**
   * 
   */
  private static Log LOG = GrouperUtil.getLog(GcTableSyncTableMetadata.class);

  /**
   * if group this is the group column
   */
  private GcTableSyncColumnMetadata groupColumn;

  /**
   * if full sync with change flag this is the column
   */
  private GcTableSyncColumnMetadata changeFlagColumn;

  /**
   * column in FROM table which has incrementing timestamp or integer
   */
  private GcTableSyncColumnMetadata incrementalAllCoumnsColumn;

  /**
   * column in FROM table which has incrementing timestamp or integer
   * @return metadata
   */
  public GcTableSyncColumnMetadata getIncrementalAllCoumnsColumn() {
    return this.incrementalAllCoumnsColumn;
  }

  /**
   * column in FROM table which has incrementing timestamp or integer
   * @param incrementalAllCoumnsColumn1
   */
  public void setIncrementalAllCoumnsColumn(
      GcTableSyncColumnMetadata incrementalAllCoumnsColumn1) {
    this.incrementalAllCoumnsColumn = incrementalAllCoumnsColumn1;
  }

  /**
   * if full sync with change flag this is the column
   * @return change flag
   */
  public GcTableSyncColumnMetadata getChangeFlagColumn() {
    return this.changeFlagColumn;
  }

  /**
   * if full sync with change flag this is the column
   * @param changeFlagColumn1
   */
  public void setChangeFlagColumn(GcTableSyncColumnMetadata changeFlagColumn1) {
    this.changeFlagColumn = changeFlagColumn1;
  }

  /**
   * columns in table
   * @return the columnMetadata
   */
  public List<GcTableSyncColumnMetadata> getColumnMetadata() {
    return this.columnMetadata;
  }

  /**
   * columns in table
   * @return the columnMetadata
   */
  public List<GcTableSyncColumnMetadata> retrieveColumnMetadataOrdered() {
    if (this.columnMetadata == null) {
      return null;
    }
    List<GcTableSyncColumnMetadata> result = new ArrayList<>(this.columnMetadata);
    for (GcTableSyncColumnMetadata gcTableSyncColumnMetadata : this.columnMetadata) {
      result.set(gcTableSyncColumnMetadata.getColumnIndexZeroIndexed(), gcTableSyncColumnMetadata);
    }
    return result;
  }

  
  /**
   * columns in table
   * @param columnMetadata1 the columnMetadata to set
   */
  public void setColumnMetadata(List<GcTableSyncColumnMetadata> columnMetadata1) {
    this.columnMetadata = columnMetadata1;
  }

  /**
   * @param theColumns could be * or list of columns
   */
  public void assignPrimaryKeyColumns(String theColumns) {
    this.primaryKeyColumns = this.lookupColumns(theColumns);
  }

  /**
   * mtadata for columns synced
   * @return the columns
   */
  public List<GcTableSyncColumnMetadata> getColumns() {
    return this.columns;
  }

  /**
   * non primary key col(s), lazy loaded
   * @return the primary key
   */
  public List<GcTableSyncColumnMetadata> getNonPrimaryKey() {
    if (this.nonPrimaryKey == null) {
      
      List<GcTableSyncColumnMetadata> result = new ArrayList();
      result.addAll(this.getColumns());
      result.removeAll(this.getPrimaryKey());
      this.nonPrimaryKey = result;
    }
    
    return this.nonPrimaryKey;
  }

  /**
   * primary key col(s), lazy loaded
   * @return the primary key
   */
  public List<GcTableSyncColumnMetadata> getPrimaryKey() {
    return this.primaryKeyColumns;
  }

  /**
   * @param theColumns could be * or list of columns
   */
  public void assignColumns(String theColumns) {
    this.columns = this.lookupColumns(theColumns);
  }

  /**
   * get comma separated list of all columns
   * @return the columns
   */
  public String columnListAll() {
    StringBuilder result = new StringBuilder();
    boolean first = true;
    for (GcTableSyncColumnMetadata gcTableSyncColumnMetadata : GrouperClientUtils.nonNull(this.columns)) {
      if (!first) {
        result.append(", ");
      }
      result.append(gcTableSyncColumnMetadata.getColumnName());
      
      first = false;
    }
    return result.toString();
  }
  
  /**
   * get comma separated list of all columns
   * @return the columns
   */
  public String columnListAllQuoted() {
    StringBuilder result = new StringBuilder();
    boolean first = true;
    for (GcTableSyncColumnMetadata gcTableSyncColumnMetadata : GrouperClientUtils.nonNull(this.columns)) {
      if (!first) {
        result.append(", ");
      }
      result.append(quoteForColumnsInSql()).append(gcTableSyncColumnMetadata.getColumnName()).append(quoteForColumnsInSql());
      
      first = false;
    }
    return result.toString();
  }
  
  /**
   * get comma separated list of primary key and change flag, and optional incremental change column
   * @return the columns
   */
  public String columnListPrimaryKeyAndChangeFlagAndOptionalIncrementalProgress() {
    StringBuilder result = new StringBuilder();

    Set<String> columnNames = new HashSet<String>();
    boolean first = true;
    for (GcTableSyncColumnMetadata gcTableSyncColumnMetadata : GrouperClientUtils.nonNull(this.columns)) {

      if (!first) {
        result.append(", ");
      }

      result.append(gcTableSyncColumnMetadata.getColumnName());
      columnNames.add(gcTableSyncColumnMetadata.getColumnName());
      first = false;
    }
    if (!columnNames.contains(this.getChangeFlagColumn().getColumnName())) {
      result.append(", ");
      result.append(this.getChangeFlagColumn().getColumnName());
      columnNames.add(this.getChangeFlagColumn().getColumnName());
    }
    if (this.getIncrementalAllCoumnsColumn() != null) {
      if (!columnNames.contains(this.getIncrementalAllCoumnsColumn().getColumnName())) {
        result.append(", ");
        result.append(this.getIncrementalAllCoumnsColumn().getColumnName());
        columnNames.add(this.getChangeFlagColumn().getColumnName());
      }
    }
    return result.toString();
  }
  
  /**
   * get comma separated list of primary key and change flag
   * @return the columns
   */
  public String columnListInputtedColumnsAndIncrementalProgressColumn(List<GcTableSyncColumnMetadata> otherTablePrimaryKey) {
    StringBuilder result = new StringBuilder();

    for (GcTableSyncColumnMetadata gcTableSyncColumnMetadataOther : otherTablePrimaryKey) {

      GcTableSyncColumnMetadata gcTableSyncColumnMetadataThis = this.lookupColumn(gcTableSyncColumnMetadataOther.getColumnName(), true);
      result.append(gcTableSyncColumnMetadataThis.getColumnName());
      
      result.append(", ");
    }
    result.append(this.getIncrementalProgressColumn().getColumnName());
    return result.toString();
  }
  
  /**
   * mtadata for columns synced
   * @param columns1 the columns to set
   */
  public void setColumns(List<GcTableSyncColumnMetadata> columns1) {
    this.columns = columns1;
  }

  /**
   * 
   * @param groupColumnName
   */
  public void assignGroupColumn(String groupColumnName) {
    this.groupColumn = this.lookupColumn(groupColumnName, true);
  }

  /**
   * 
   * @param changeFlagColumnName
   */
  public void assignChangeFlagColumn(String changeFlagColumnName) {
    this.changeFlagColumn = this.lookupColumn(changeFlagColumnName, true);
  }

  /**
   * get group column metadata
   * @return the metadata
   */
  public GcTableSyncColumnMetadata getGroupColumnMetadata() {
    return this.groupColumn;
  }

  /**
   * 
   * @param incrementalAllColumnsColumnName
   */
  public void assignIncrementalAllCoumnsColumn(String incrementalAllColumnsColumnName) {
    this.incrementalAllCoumnsColumn = this.lookupColumn(incrementalAllColumnsColumnName, true);
  }
  
}
