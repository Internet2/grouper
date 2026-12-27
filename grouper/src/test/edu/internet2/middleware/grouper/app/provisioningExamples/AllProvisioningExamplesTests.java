package edu.internet2.middleware.grouper.app.provisioningExamples;

import junit.framework.Test;
import junit.framework.TestSuite;

/**
 * tests in edu.internet2.middleware.grouper.app.provisioningExamples
 */
public class AllProvisioningExamplesTests {

  /**
   * @return the suite
   */
  public static Test suite() {
    TestSuite suite = new TestSuite("Test for edu.internet2.middleware.grouper.app.provisioningExamples");
    //$JUnit-BEGIN$
    suite.addTestSuite(LogicGateRecordsCleanupTest.class);
    //$JUnit-END$
    // needs the mock service Tomcat, run from AllProvisioningTestsManual
    //suite.addTest(AllExampleWsReplaceProvisionerTests.suite());
    return suite;
  }

}
