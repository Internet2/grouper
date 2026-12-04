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
package edu.internet2.middleware.grouper.app.gsh.template;

import junit.framework.Test;
import junit.framework.TestSuite;

/**
 * tests in edu.internet2.middleware.grouper.app.gsh.template (GRP-7638)
 */
public class AllTemplateTests {

  /**
   * @return the suite of the tests in edu.internet2.middleware.grouper.app.gsh.template and the suites of its sub-packages
   */
  public static Test suite() {
    TestSuite suite = new TestSuite("Test for edu.internet2.middleware.grouper.app.gsh.template");
    //$JUnit-BEGIN$
    suite.addTestSuite(GrouperTemplateFrameworkTest.class);
    suite.addTestSuite(GshTemplateActAsAuthorizationTest.class);
    suite.addTestSuite(GshTemplateClassLoaderRegistryTest.class);
    suite.addTestSuite(GshTemplateCompiledDispatchTest.class);
    suite.addTestSuite(GshTemplateCompileStatusTest.class);
    suite.addTestSuite(GshTemplateConfigurationCompileTest.class);
    suite.addTestSuite(GshTemplateDaemonTest.class);
    suite.addTestSuite(GshTemplateDecorationAuthorizationTest.class);
    suite.addTestSuite(GshTemplateDownloadFileTest.class);
    suite.addTestSuite(GshTemplateExecTest.class);
    suite.addTestSuite(GshTemplateFailedRunAuditTest.class);
    suite.addTestSuite(GshTemplateJavaCompilerTest.class);
    suite.addTestSuite(GshTemplateLibraryTest.class);
    suite.addTestSuite(GshTemplateNoOwnerTest.class);
    suite.addTestSuite(GshTemplatePasswordInputMaskTest.class);
    suite.addTestSuite(GshTemplateProvisionerWsAuthorizationTest.class);
    //$JUnit-END$
    return suite;
  }

}
