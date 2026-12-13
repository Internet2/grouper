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
/*
 * @author mchyzer
 * $Id: AllLoaderDbTests.java,v 1.1 2008-07-21 18:05:44 mchyzer Exp $
 */
package edu.internet2.middleware.grouper.app.provisioning;

import edu.internet2.middleware.grouper.app.azure.AllAzureProvisionerTests;
import edu.internet2.middleware.grouper.app.duo.AllDuoProvisionerTests;
import edu.internet2.middleware.grouper.app.duo.role.AllDuoRoleProvisionerTests;
import edu.internet2.middleware.grouper.app.google.AllGoogleProvisionerTests;
import edu.internet2.middleware.grouper.app.ldapProvisioning.AllLdapProvisioningTests;
import edu.internet2.middleware.grouper.app.messagingProvisioning.AllMessagingProvisioningTests;
import edu.internet2.middleware.grouper.app.scim.AllScimProvisionerTests;
import edu.internet2.middleware.grouper.app.sqlProvisioning.AllSqlProvisioningTests;
import edu.internet2.middleware.grouper.app.usdu.UsduJobProvisionerSyncTest;
import junit.framework.Test;
import junit.framework.TestSuite;
import junit.textui.TestRunner;
import edu.internet2.middleware.grouper.app.adobe.AllAdobeProvisionerTests;
import edu.internet2.middleware.grouper.app.assetSonarProvisioning.AllAssetSonarProvisionerTests;
import edu.internet2.middleware.grouper.app.boxProvisioner.AllBoxProvisionerTests;
import edu.internet2.middleware.grouper.app.ccure.AllCCureProvisionerTests;
import edu.internet2.middleware.grouper.app.datadog.AllDatadogProvisionerTests;
import edu.internet2.middleware.grouper.app.dropbox.AllDropboxProvisionerTests;
import edu.internet2.middleware.grouper.app.emma.AllEmmaProvisionerTests;
import edu.internet2.middleware.grouper.app.freshServiceAgent.AllFreshAgentProvisionerTests;
import edu.internet2.middleware.grouper.app.github.AllGithubProvisionerTests;
import edu.internet2.middleware.grouper.app.interfolio.AllInterfolioProvisionerTests;
import edu.internet2.middleware.grouper.app.jamf.AllJamfProvisionerTests;
import edu.internet2.middleware.grouper.app.libreChat.AllLibreChatProvisionerTests;
import edu.internet2.middleware.grouper.app.midPointProvisioning.AllMidPointProvisioningTests;
import edu.internet2.middleware.grouper.app.okta.AllOktaProvisionerTests;
import edu.internet2.middleware.grouper.app.provisioningExamples.exampleWsReplaceProvisioner.AllExampleWsReplaceProvisionerTests;
import edu.internet2.middleware.grouper.app.remedyV2.AllRemedyProvisionerTests;
import edu.internet2.middleware.grouper.app.smartsheet.AllSmartsheetProvisionerTests;
import edu.internet2.middleware.grouper.app.truefoundry.AllTrueFoundryProvisionerTests;

/**
 * test suite
 */
public class AllProvisioningTestsManual {

  public static void main(String[] args) {
    TestRunner.run(AllProvisioningTestsManual.suite());
  }
  
  /**
   * test
   * @return the test
   */
  public static Test suite() {
    TestSuite suite = new TestSuite("Test for edu.internet2.middleware.grouper.loader.db");
    suite.addTest(AllAdobeProvisionerTests.suite());
    suite.addTest(AllAssetSonarProvisionerTests.suite());
    suite.addTest(AllAzureProvisionerTests.suite());
    suite.addTest(AllBoxProvisionerTests.suite());
    suite.addTest(AllCCureProvisionerTests.suite());
    suite.addTest(AllDatadogProvisionerTests.suite());
    suite.addTest(AllDropboxProvisionerTests.suite());
    suite.addTest(AllDuoProvisionerTests.suite());
    suite.addTest(AllDuoRoleProvisionerTests.suite());
    suite.addTest(AllEmmaProvisionerTests.suite());
    suite.addTest(AllExampleWsReplaceProvisionerTests.suite());
    suite.addTest(AllFreshAgentProvisionerTests.suite());
    suite.addTest(AllGithubProvisionerTests.suite());
    suite.addTest(AllGoogleProvisionerTests.suite());
    suite.addTest(AllInterfolioProvisionerTests.suite());
    suite.addTest(AllJamfProvisionerTests.suite());
    suite.addTest(AllLdapProvisioningTests.suite());
    suite.addTest(AllLibreChatProvisionerTests.suite());
    suite.addTest(AllMessagingProvisioningTests.suite());
    suite.addTest(AllMidPointProvisioningTests.suite());
    suite.addTest(AllOktaProvisionerTests.suite());
    suite.addTest(AllRemedyProvisionerTests.suite());
    suite.addTest(AllScimProvisionerTests.suite());
    suite.addTest(AllSmartsheetProvisionerTests.suite());
    suite.addTest(AllSqlProvisioningTests.suite());
    suite.addTest(AllProvisioningTests.suite());
    suite.addTest(AllTrueFoundryProvisionerTests.suite());

    suite.addTestSuite(UsduJobProvisionerSyncTest.class);

    return suite;
  }

}
