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
package edu.internet2.middleware.grouper.ws.scim;

import junit.framework.Test;
import junit.framework.TestSuite;
import junit.framework.JUnit4TestAdapter;

/**
 * tests in edu.internet2.middleware.grouper.ws.scim (GRP-7638)
 */
public class AllWsScimTests {

  /**
   * @return the suite of the tests in edu.internet2.middleware.grouper.ws.scim and the suites of its sub-packages
   */
  public static Test suite() {
    TestSuite suite = new TestSuite("Test for edu.internet2.middleware.grouper.ws.scim");
    //$JUnit-BEGIN$
    suite.addTestSuite(ScimAdmissionFilterScanTest.class);
    suite.addTestSuite(ScimAdmissionHttpTest.class);
    suite.addTestSuite(ScimAdmissionTest.class);
    suite.addTest(new JUnit4TestAdapter(TierGroupProviderIntegrationTest.class));
    suite.addTestSuite(TierMembershipProviderAuthorizationHttpTest.class);
    suite.addTest(new JUnit4TestAdapter(TierMembershipProviderIntegrationTest.class));
    suite.addTest(new JUnit4TestAdapter(TierResourceTypesProviderIntegrationTest.class));
    suite.addTestSuite(TierScimPagingTest.class);
    suite.addTestSuite(TierScimUserGroupsPrivilegeTest.class);
    suite.addTestSuite(TierScimUtilSubjectPrivacyTest.class);
    suite.addTest(new JUnit4TestAdapter(TierServiceProviderProviderIntegrationTest.class));
    suite.addTest(new JUnit4TestAdapter(TierUserProviderIntegrationTest.class));
    //$JUnit-END$
    return suite;
  }

}
