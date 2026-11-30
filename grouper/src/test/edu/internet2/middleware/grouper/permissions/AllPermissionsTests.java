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
package edu.internet2.middleware.grouper.permissions;

import edu.internet2.middleware.grouper.permissions.limits.AllPermissionsLimitsTests;
import junit.framework.Test;
import junit.framework.TestSuite;
import edu.internet2.middleware.grouper.permissions.role.AllRoleTests;

/**
 * 
 * @author mchyzer
 *
 */
public class AllPermissionsTests {

  /**
   * 
   * @return suite
   */
  public static Test suite() {
    TestSuite suite = new TestSuite("Test for edu.internet2.middleware.grouper.attr");
    //$JUnit-BEGIN$
    suite.addTestSuite(RoleSetTest.class);
    suite.addTestSuite(PermissionEntryTest.class);
    suite.addTestSuite(PermissionHeuristicTest.class);
    suite.addTestSuite(PermissionDisallowTest.class);
    //$JUnit-END$
    suite.addTest(AllPermissionsLimitsTests.suite());
    suite.addTest(AllRoleTests.suite());
    return suite;
  }

}
