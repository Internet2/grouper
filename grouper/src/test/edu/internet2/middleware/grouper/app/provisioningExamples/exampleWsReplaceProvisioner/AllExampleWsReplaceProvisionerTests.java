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
package edu.internet2.middleware.grouper.app.provisioningExamples.exampleWsReplaceProvisioner;

import junit.framework.Test;
import junit.framework.TestSuite;

/**
 * tests in edu.internet2.middleware.grouper.app.provisioningExamples.exampleWsReplaceProvisioner (GRP-7638)
 */
public class AllExampleWsReplaceProvisionerTests {

  /**
   * @return the suite of the tests in edu.internet2.middleware.grouper.app.provisioningExamples.exampleWsReplaceProvisioner and the suites of its sub-packages
   */
  public static Test suite() {
    TestSuite suite = new TestSuite("Test for edu.internet2.middleware.grouper.app.provisioningExamples.exampleWsReplaceProvisioner");
    //$JUnit-BEGIN$
    suite.addTestSuite(ExampleWsProvisionerStartWithTest.class);
    suite.addTestSuite(ExampleWsProvisionerTest.class);
    //$JUnit-END$
    return suite;
  }

}
