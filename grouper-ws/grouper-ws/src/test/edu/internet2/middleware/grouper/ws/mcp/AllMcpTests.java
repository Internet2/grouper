/*******************************************************************************
 * Copyright 2024 Internet2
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
 ******************************************************************************/
package edu.internet2.middleware.grouper.ws.mcp;

import junit.framework.Test;
import junit.framework.TestSuite;
import junit.textui.TestRunner;

/**
 * test suite for MCP tool tests
 *
 * @author mchyzer
 */
public class AllMcpTests {

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(AllMcpTests.suite());
  }

  /**
   * @return suite
   */
  public static Test suite() {
    TestSuite suite = new TestSuite("Test for edu.internet2.middleware.grouper.ws.mcp");
    //$JUnit-BEGIN$
    suite.addTestSuite(GrouperMcpAlternateNameScopeTest.class);
    suite.addTestSuite(GrouperMcpAssignAttributesScopeGateTest.class);
    suite.addTestSuite(GrouperMcpConfigSearchSecretMaskTest.class);
    suite.addTestSuite(GrouperMcpGetAuditEntriesSelfAuditTest.class);
    suite.addTestSuite(GrouperMcpInstitutionalToolsOwnerScopeTest.class);
    suite.addTestSuite(GrouperMcpLdapFilterExpressionTest.class);
    suite.addTestSuite(GrouperMcpMembershipTraceTest.class);
    suite.addTestSuite(GrouperMcpReplaceAllSubjectScopeTest.class);
    suite.addTestSuite(GrouperMcpSubjectAttributesTest.class);
    suite.addTestSuite(GrouperMcpSubjectSourceScopeTest.class);
    suite.addTestSuite(GrouperMcpToolNamesTest.class);
    suite.addTestSuite(GrouperMcpRecipeToolTest.class);
    suite.addTestSuite(GrouperMcpDocSearchTest.class);
    suite.addTestSuite(GrouperMcpDocSearchWikiTest.class);
    suite.addTestSuite(GrouperMcpGetSubjectsTest.class);
    suite.addTestSuite(GrouperMcpHasMemberTest.class);
    suite.addTestSuite(GrouperMcpGetMembersLiteTest.class);
    suite.addTestSuite(GrouperMcpScopeTest.class);
    suite.addTestSuite(GrouperMcpFindGroupsTest.class);
    suite.addTestSuite(GrouperMcpGetAttributeAssignmentsLiteTest.class);
    suite.addTestSuite(GrouperMcpFindStemsTest.class);
    suite.addTestSuite(GrouperMcpFolderDeleteTest.class);
    suite.addTestSuite(GrouperMcpFolderSaveTest.class);
    suite.addTestSuite(GrouperMcpGroupDeleteTest.class);
    suite.addTestSuite(GrouperMcpGroupSaveTest.class);
    suite.addTestSuite(GrouperMcpAssignAttributesTest.class);
    suite.addTestSuite(GrouperMcpFindAttributeDefsTest.class);
    suite.addTestSuite(GrouperMcpAttributeDefSaveTest.class);
    suite.addTestSuite(GrouperMcpAttributeDefNameSaveTest.class);
    suite.addTestSuite(GrouperMcpAttributeDefDeleteTest.class);
    suite.addTestSuite(GrouperMcpAttributeDefNameDeleteTest.class);
    suite.addTestSuite(GrouperMcpAttributeDefPrivilegesTest.class);
    suite.addTestSuite(GrouperMcpAttributeDefConfigToolsTest.class);
    suite.addTestSuite(GrouperMcpAdminDaemonStatusTest.class);
    suite.addTestSuite(GrouperMcpAdminExternalSystemGetTest.class);
    suite.addTestSuite(GrouperMcpAdminSearchConfigsTest.class);
    suite.addTestSuite(GrouperMcpGetAuditEntriesTest.class);
    suite.addTestSuite(GrouperMcpSqlSelectTest.class);
    suite.addTestSuite(GrouperMcpSqlGetSchemaTest.class);
    suite.addTestSuite(GrouperMcpLdapSearchTest.class);
    suite.addTestSuite(GrouperMcpInstitutionalToolsTest.class);
    suite.addTestSuite(GrouperMcpServlet20260728Test.class);
    suite.addTestSuite(GrouperMcpErrorUtilsTest.class);
    suite.addTestSuite(GrouperMcpProtectedFoldersTest.class);
    suite.addTestSuite(GrouperMcpLimitedAccessTest.class);
    suite.addTestSuite(GrouperMcpEntityWhoamiTest.class);
    //$JUnit-END$
    return suite;
  }
}
