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
package edu.internet2.middleware.grouper.ui;

import junit.framework.Test;
import junit.framework.TestSuite;
import edu.internet2.middleware.grouper.ui.customUi.AllCustomUiUiTests;
import edu.internet2.middleware.grouper.ui.tags.AllUiTagsTests;
import edu.internet2.middleware.grouper.ui.util.AllUiUtilTests;

/**
 * tests in edu.internet2.middleware.grouper.ui (GRP-7638)
 */
public class AllUiTests {

  /**
   * @return the suite of the tests in edu.internet2.middleware.grouper.ui and the suites of its sub-packages
   */
  public static Test suite() {
    TestSuite suite = new TestSuite("Test for edu.internet2.middleware.grouper.ui");
    //$JUnit-BEGIN$
    suite.addTestSuite(GrouperUiAntiFramingFilterTest.class);
    suite.addTestSuite(GrouperUiOidcPendingLoginTest.class);
    suite.addTestSuite(GrouperUiOidcRouteHttpTest.class);
    suite.addTestSuite(GrouperUiOidcRouteSelectorTest.class);
    suite.addTestSuite(GrouperUiOidcSubjectResolverTest.class);
    suite.addTestSuite(GrouperUiRouteAdmissionHttpTest.class);
    suite.addTestSuite(GrouperUiRouteSectionTest.class);
    suite.addTestSuite(UiAntiFramingHeadersHttpTest.class);
    //$JUnit-END$
    suite.addTest(AllCustomUiUiTests.suite());
    suite.addTest(AllUiTagsTests.suite());
    suite.addTest(AllUiUtilTests.suite());
    return suite;
  }

}
