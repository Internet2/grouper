package edu.internet2.middleware.grouper.abac;

import junit.framework.Test;
import junit.framework.TestSuite;

public class AllAbacTests {
  
  /**
   * suite
   * @return the test
   */
  public static Test suite() {
    TestSuite suite = new TestSuite("Test for edu.internet2.middleware.grouper.app.abac");
    //$JUnit-BEGIN$
    suite.addTestSuite(GrouperAbacScriptedGroupTest.class);
    suite.addTestSuite(GrouperAbacScriptRowRealmTest.class);
    suite.addTestSuite(GrouperAbacScriptTest.class);
    suite.addTestSuite(GrouperJexlScriptHiddenGroupTest.class);
    suite.addTestSuite(GrouperLoaderJexlScriptFullSyncTest.class);
    //$JUnit-END$
    return suite;
  }

}
