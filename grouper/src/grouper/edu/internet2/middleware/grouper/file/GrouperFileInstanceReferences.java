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
package edu.internet2.middleware.grouper.file;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;

import edu.internet2.middleware.grouper.app.reports.GrouperReportInstanceAttributeNames;
import edu.internet2.middleware.grouper.app.reports.GrouperReportSettings;
import edu.internet2.middleware.grouper.app.workflow.GrouperWorkflowInstanceAttributeNames;
import edu.internet2.middleware.grouper.app.workflow.GrouperWorkflowInstanceFileInfo;
import edu.internet2.middleware.grouper.app.workflow.GrouperWorkflowInstanceFilesInfo;
import edu.internet2.middleware.grouper.app.workflow.GrouperWorkflowSettings;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefNameFinder;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;

/**
 * Which grouper_file rows report and workflow instances point to, and each instance's key (GRP-7676, GRP-7677).
 * Read with SQL, so it is the same whoever runs it.  The file pointer and the key are values on the same
 * instance assignment (an assignment on the instance marker assignment).
 */
public class GrouperFileInstanceReferences {

  /** logger */
  private static final Log LOG = GrouperUtil.getLog(GrouperFileInstanceReferences.class);

  /**
   * no instances
   */
  private GrouperFileInstanceReferences() {
  }

  /**
   * @return true if the report instance attributes exist, so the report file ids can be known
   */
  public static boolean reportAttributesExist() {
    return AttributeDefNameFinder.findByName(reportFilePointerName(), false) != null;
  }

  /**
   * @return true if the workflow instance attributes exist, so the workflow file ids can be known
   */
  public static boolean workflowAttributesExist() {
    return AttributeDefNameFinder.findByName(workflowFileInfoName(), false) != null;
  }

  /**
   * @return report file pointer attribute name
   */
  private static String reportFilePointerName() {
    return GrouperReportSettings.reportConfigStemName() + ":" + GrouperReportInstanceAttributeNames.GROUPER_REPORT_INSTANCE_FILE_POINTER;
  }

  /**
   * @return workflow file info attribute name
   */
  private static String workflowFileInfoName() {
    return GrouperWorkflowSettings.workflowStemName() + ":" + GrouperWorkflowInstanceAttributeNames.GROUPER_WORKFLOW_INSTANCE_FILE_INFO;
  }

  /**
   * @return for every file a report instance points to (a grouper_file id, or a path or S3 url): the instance
   * key as saved (encrypted with morphString), or null if the instance has no key (files in the Grouper database,
   * v7.11.0+)
   */
  public static Map<String, String> reportFileKeys() {
    Map<String, String> result = new HashMap<String, String>();
    Map<String, String> keyByOwner = valueByOwnerAssign(
        GrouperReportSettings.reportConfigStemName() + ":" + GrouperReportInstanceAttributeNames.GROUPER_REPORT_INSTANCE_ENCRYPTION_KEY);
    for (String[] ownerAndValue : ownerAssignAndValues(reportFilePointerName())) {
      result.put(ownerAndValue[1], keyByOwner.get(ownerAndValue[0]));
    }
    return result;
  }

  /**
   * @return for every file a workflow instance points to (in its file info json): the instance key as saved
   * (encrypted with morphString), or null if the instance has none
   */
  public static Map<String, String> workflowFileKeys() {
    Map<String, String> result = new HashMap<String, String>();
    Map<String, String> keyByOwner = valueByOwnerAssign(
        GrouperWorkflowSettings.workflowStemName() + ":" + GrouperWorkflowInstanceAttributeNames.GROUPER_WORKFLOW_INSTANCE_ENCRYPTION_KEY);
    for (String[] ownerAndValue : ownerAssignAndValues(workflowFileInfoName())) {
      String fileInfoJson = ownerAndValue[1];
      GrouperWorkflowInstanceFilesInfo filesInfo = null;
      try {
        filesInfo = GrouperUtil.objectMapper.readValue(fileInfoJson, GrouperWorkflowInstanceFilesInfo.class);
      } catch (Exception e) {
        // a file of an instance whose json does not parse is not known: callers must not delete what they cannot see
        throw new RuntimeException("Cannot parse workflow instance file info, owner assignment " + ownerAndValue[0], e);
      }
      for (GrouperWorkflowInstanceFileInfo fileInfo : GrouperUtil.nonNull(filesInfo.getFileNamesAndPointers())) {
        if (fileInfo != null && !StringUtils.isBlank(fileInfo.getFilePointer())) {
          result.put(fileInfo.getFilePointer(), keyByOwner.get(ownerAndValue[0]));
        }
      }
    }
    return result;
  }

  /**
   * @param attributeDefNameName
   * @return the value of that attribute on each instance, by the instance (owner) assignment id
   */
  private static Map<String, String> valueByOwnerAssign(String attributeDefNameName) {
    Map<String, String> result = new HashMap<String, String>();
    for (String[] ownerAndValue : ownerAssignAndValues(attributeDefNameName)) {
      result.put(ownerAndValue[0], ownerAndValue[1]);
    }
    return result;
  }

  /**
   * @param attributeDefNameName
   * @return owner assignment id and value string, for every non null value of that attribute
   */
  private static List<String[]> ownerAssignAndValues(String attributeDefNameName) {
    List<Object[]> rows = new GcDbAccess().sql("select a.owner_attribute_assign_id, v.value_string "
        + "from grouper_attribute_assign_value v, grouper_attribute_assign a, grouper_attribute_def_name n "
        + "where v.attribute_assign_id = a.id and a.attribute_def_name_id = n.id and n.name = ? "
        + "and v.value_string is not null")
        .addBindVar(attributeDefNameName).selectList(Object[].class);
    List<String[]> result = new ArrayList<String[]>();
    for (Object[] row : GrouperUtil.nonNull(rows)) {
      result.add(new String[] {(String)row[0], (String)row[1]});
    }
    if (LOG.isDebugEnabled()) {
      LOG.debug(attributeDefNameName + ": " + result.size() + " values");
    }
    return result;
  }
}
