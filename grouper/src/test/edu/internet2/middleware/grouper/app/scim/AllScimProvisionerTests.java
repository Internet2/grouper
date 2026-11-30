package edu.internet2.middleware.grouper.app.scim;

import junit.framework.Test;
import junit.framework.TestCase;
import junit.framework.TestSuite;

public class AllScimProvisionerTests extends TestCase {
  
  public static Test suite() {
    TestSuite suite = new TestSuite(AllScimProvisionerTests.class.getName());
    //$JUnit-BEGIN$
    suite.addTestSuite(GrouperAwsProvisionerTest.class);
    suite.addTestSuite(GrouperAwsProvisionerTest2.class);
    suite.addTestSuite(GrouperAwsProvisionerScimSettingsTest.class);
    suite.addTestSuite(GrouperProvisioningEntityLinkGuardTest.class);
    suite.addTestSuite(GrouperScim2ConflictAnchorTest.class);
    suite.addTestSuite(GrouperScim2UserGroupsTest.class);
    suite.addTestSuite(GrouperGithubProvisionerTest.class);
    suite.addTestSuite(GrouperScim2ProvisioningTargetNativeSyncTest.class);
    suite.addTestSuite(ScimProvisionerGenericTableTest.class);
    //$JUnit-END$
    return suite;
  }

}
