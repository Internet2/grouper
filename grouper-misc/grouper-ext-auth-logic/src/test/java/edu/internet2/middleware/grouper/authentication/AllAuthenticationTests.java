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
package edu.internet2.middleware.grouper.authentication;

import junit.framework.Test;
import junit.framework.TestSuite;
import junit.framework.JUnit4TestAdapter;

/**
 * tests in edu.internet2.middleware.grouper.authentication (GRP-7638)
 */
public class AllAuthenticationTests {

  /**
   * @return the suite of the tests in edu.internet2.middleware.grouper.authentication and the suites of its sub-packages
   */
  public static Test suite() {
    TestSuite suite = new TestSuite("Test for edu.internet2.middleware.grouper.authentication");
    //$JUnit-BEGIN$
    suite.addTest(new JUnit4TestAdapter(FilterDecoratorUtilsTest.class));
    suite.addTest(new JUnit4TestAdapter(Pac4JConfigFactoryTest.class));
    //$JUnit-END$
    return suite;
  }

}
