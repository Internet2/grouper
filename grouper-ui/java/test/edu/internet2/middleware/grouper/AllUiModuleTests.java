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
package edu.internet2.middleware.grouper;

import junit.framework.Test;
import junit.framework.TestSuite;
import edu.internet2.middleware.grouper.grouperUi.beans.api.AllBeansApiTests;
import edu.internet2.middleware.grouper.grouperUi.beans.dojo.AllBeansDojoTests;
import edu.internet2.middleware.grouper.grouperUi.beans.ui.AllBeansUiTests;
import edu.internet2.middleware.grouper.grouperUi.serviceLogic.AllServiceLogicTests;
import edu.internet2.middleware.grouper.j2ee.AllJ2eeUiTests;
import edu.internet2.middleware.grouper.ui.AllUiTests;

/**
 * top suite of the grouper-ui module tests (GRP-7638)
 */
public class AllUiModuleTests {

  /**
   * @return the suite of the tests in edu.internet2.middleware.grouper and the suites of its sub-packages
   */
  public static Test suite() {
    TestSuite suite = new TestSuite("Test for edu.internet2.middleware.grouper");
    //$JUnit-BEGIN$
    //$JUnit-END$
    suite.addTest(AllBeansApiTests.suite());
    suite.addTest(AllBeansDojoTests.suite());
    suite.addTest(AllBeansUiTests.suite());
    suite.addTest(AllJ2eeUiTests.suite());
    suite.addTest(AllServiceLogicTests.suite());
    suite.addTest(AllUiTests.suite());
    return suite;
  }

}
