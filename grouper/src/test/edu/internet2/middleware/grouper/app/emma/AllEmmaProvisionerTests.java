package edu.internet2.middleware.grouper.app.emma;

import junit.framework.Test;
import junit.framework.TestCase;
import junit.framework.TestSuite;

/**
 * all Emma provisioner tests
 */
public class AllEmmaProvisionerTests extends TestCase {

  public static Test suite() {
    TestSuite suite = new TestSuite(AllEmmaProvisionerTests.class.getName());
    //$JUnit-BEGIN$
    suite.addTestSuite(EmmaProvisionerTest.class);
    suite.addTestSuite(EmmaProvisioningTargetNativeSyncTest.class);
    //$JUnit-END$
    return suite;
  }

}
