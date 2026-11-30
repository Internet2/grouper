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
package edu.internet2.middleware.grouper.grouperUi.serviceLogic;

import junit.framework.Test;
import junit.framework.TestSuite;

/**
 * tests in edu.internet2.middleware.grouper.grouperUi.serviceLogic (GRP-7638)
 */
public class AllServiceLogicTests {

  /**
   * @return the suite of the tests in edu.internet2.middleware.grouper.grouperUi.serviceLogic and the suites of its sub-packages
   */
  public static Test suite() {
    TestSuite suite = new TestSuite("Test for edu.internet2.middleware.grouper.grouperUi.serviceLogic");
    //$JUnit-BEGIN$
    suite.addTestSuite(AttestationEditAdminBrowserTest.class);
    suite.addTestSuite(AttestationListOfSettingsBrowserTest.class);
    suite.addTestSuite(AttestationListOfSettingsHelperEscapingTest.class);
    suite.addTestSuite(AttributeActionNameBrowserTest.class);
    suite.addTestSuite(AttributeActionNameEscapingTest.class);
    suite.addTestSuite(AuditDescriptionBrowserTest.class);
    suite.addTestSuite(CustomUiGroupJspEscapingTest.class);
    suite.addTestSuite(DaemonCodeAuthorizationHttpTest.class);
    suite.addTestSuite(ExternalInviteSubmitAuthorizationTest.class);
    suite.addTestSuite(ExternalSystemTestErrorBrowserTest.class);
    suite.addTestSuite(ExternalSystemTestErrorHtmlTest.class);
    suite.addTestSuite(GroupContentsSubjectIdBrowserTest.class);
    suite.addTestSuite(GroupContentsSubjectIdEscapingTest.class);
    suite.addTestSuite(GroupEditUserLifecyclePolicyBrowserTest.class);
    suite.addTestSuite(GrouperLoaderDiagnosticsReportHtmlTest.class);
    suite.addTestSuite(GrouperReportJspEscapingTest.class);
    suite.addTestSuite(GrouperUiErrorDisplayHttpTest.class);
    suite.addTestSuite(GroupSummaryLoaderBrowserTest.class);
    suite.addTestSuite(GshTemplateDecorationBrowserTest.class);
    suite.addTestSuite(GshTemplateFileUploadHttpTest.class);
    suite.addTestSuite(GshTemplateFileUploadTest.class);
    suite.addTestSuite(GshTemplateUploadCleanupHttpTest.class);
    suite.addTestSuite(GshTemplateUploadCleanupTest.class);
    suite.addTestSuite(GuiV2LinkScriptTest.class);
    suite.addTestSuite(LoaderDiagnosticsReportBrowserTest.class);
    suite.addTestSuite(LocalEntityWsJwtKeyContentsBrowserTest.class);
    suite.addTestSuite(LocalEntityWsJwtKeyContentsEscapingTest.class);
    suite.addTestSuite(ObjectTypeSettingsViewBrowserTest.class);
    suite.addTestSuite(PermissionLimitValueEditBrowserTest.class);
    suite.addTestSuite(PermissionLimitValueEditJspEscapingTest.class);
    suite.addTestSuite(ProvisionerConfigViewErrorsBrowserTest.class);
    suite.addTestSuite(ProvisionerConfigViewErrorsJspEscapingTest.class);
    suite.addTestSuite(ProvisioningSyncBrowserTest.class);
    suite.addTestSuite(ProvisioningSyncJspEscapingTest.class);
    suite.addTestSuite(SubjectPagesSubjectIdBrowserTest.class);
    suite.addTestSuite(SubjectResolutionBrowserTest.class);
    suite.addTestSuite(SubjectResolutionJspEscapingTest.class);
    suite.addTestSuite(SubjectViewDataFieldConfigContentsBrowserTest.class);
    suite.addTestSuite(SubjectViewDataFieldConfigContentsJspTest.class);
    suite.addTestSuite(UiV2AdminAddDaemonAuthorizationTest.class);
    suite.addTestSuite(UiV2AdminJobHistoryTooltipBrowserTest.class);
    suite.addTestSuite(UiV2AdminJobHistoryTooltipTest.class);
    suite.addTestSuite(UiV2AdminPerformanceChartAuthorizationTest.class);
    suite.addTestSuite(UiV2AdminSubjectApiDiagnosticsComboHttpTest.class);
    suite.addTestSuite(UiV2AttestationEditAdminTest.class);
    suite.addTestSuite(UiV2AttestationReadPathWritesTest.class);
    suite.addTestSuite(UiV2AttestationRejectedSaveTest.class);
    suite.addTestSuite(UiV2AttestationReportConfigurationBindingTest.class);
    suite.addTestSuite(UiV2AttributeDefActionBindingTest.class);
    suite.addTestSuite(UiV2AttributeDefNamesBulkDeleteTest.class);
    suite.addTestSuite(UiV2AttributeValueBindingHttpTest.class);
    suite.addTestSuite(UiV2CustomUiLookupGroupTest.class);
    suite.addTestSuite(UiV2DeprovisioningReportHttpTest.class);
    suite.addTestSuite(UiV2DeprovisionUserHttpTest.class);
    suite.addTestSuite(UiV2DownloadFileTest.class);
    suite.addTestSuite(UiV2DownloadFileVersionHttpTest.class);
    suite.addTestSuite(UiV2DownloadFileVersionTest.class);
    suite.addTestSuite(UiV2ExternalEntitiesInviteHttpTest.class);
    suite.addTestSuite(UiV2ExternalSubjectSelfRegisterMessageEscapingTest.class);
    suite.addTestSuite(UiV2GrouperLoaderRelatedGroupHttpTest.class);
    suite.addTestSuite(UiV2GrouperLoaderTypeAuthorizationHttpTest.class);
    suite.addTestSuite(UiV2GrouperLoaderTypeAuthorizationTest.class);
    suite.addTestSuite(UiV2GroupExportDownloadHttpTest.class);
    suite.addTestSuite(UiV2GroupExportEmailHttpTest.class);
    suite.addTestSuite(UiV2GroupImportDateAuditHttpTest.class);
    suite.addTestSuite(UiV2GroupInheritedPrivilegesGateTest.class);
    suite.addTestSuite(UiV2GroupPermissionLimitHttpTest.class);
    suite.addTestSuite(UiV2GroupRulesRestrictGroupHttpTest.class);
    suite.addTestSuite(UiV2GroupSummaryRelatedGroupsHttpTest.class);
    suite.addTestSuite(UiV2LocalEntityWsJwtAuditHttpTest.class);
    suite.addTestSuite(UiV2MainFolderTreeAuthorizationTest.class);
    suite.addTestSuite(UiV2MembershipTraceFactorHttpTest.class);
    suite.addTestSuite(UiV2ProvisionerDiagnosticsAuthorizationTest.class);
    suite.addTestSuite(UiV2ProvisioningMembershipAuthorizationTest.class);
    suite.addTestSuite(UiV2ProvisioningMembershipReadTest.class);
    suite.addTestSuite(UiV2ProvisioningMetadataAllowedValuesTest.class);
    suite.addTestSuite(UiV2ProvisioningMetadataItemAuthorizationTest.class);
    suite.addTestSuite(UiV2ProvisioningSyncRowBindingHttpTest.class);
    suite.addTestSuite(UiV2ProvisioningSyncRowBindingTest.class);
    suite.addTestSuite(UiV2ServiceTest.class);
    suite.addTestSuite(UiV2StemAuditExportHttpTest.class);
    suite.addTestSuite(UiV2StemHistoryChartHttpTest.class);
    suite.addTestSuite(UiV2StemInheritedPrivilegeOwnerTest.class);
    suite.addTestSuite(UiV2SubjectDataRowPrivacyHttpTest.class);
    suite.addTestSuite(UrlOperationGuardBrowserTest.class);
    suite.addTestSuite(VisualizationAbacPreviewGateTest.class);
    suite.addTestSuite(VisualizationHiddenFolderTest.class);
    suite.addTestSuite(WorkflowConfigAuthorHttpTest.class);
    suite.addTestSuite(WorkflowConfigViewerHttpTest.class);
    suite.addTestSuite(WorkflowHtmlFormSanitizeBrowserTest.class);
    suite.addTestSuite(WorkflowInitiateGroupHttpTest.class);
    suite.addTestSuite(WorkflowJspEscapingBrowserTest.class);
    suite.addTestSuite(WorkflowJspEscapingTest.class);
    //$JUnit-END$
    return suite;
  }

}
