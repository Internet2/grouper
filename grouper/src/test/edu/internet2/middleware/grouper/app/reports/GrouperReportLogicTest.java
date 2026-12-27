package edu.internet2.middleware.grouper.app.reports;

import static edu.internet2.middleware.grouper.app.reports.GrouperReportSettings.reportConfigStemName;
import static org.apache.commons.lang3.BooleanUtils.toStringTrueFalse;

import java.io.File;
import java.nio.file.Files;
import java.util.Base64;

import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.StemSave;
import edu.internet2.middleware.grouper.attr.AttributeDefName;
import edu.internet2.middleware.grouper.attr.assign.AttributeAssign;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefNameFinder;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.file.GrouperFile;
import edu.internet2.middleware.grouper.app.morphString.MorphStringReencrypt;
import edu.internet2.middleware.grouper.file.GrouperFileDao;
import edu.internet2.middleware.grouper.file.GrouperFileEncryption;
import edu.internet2.middleware.grouper.file.GrouperFileEncryptionTest;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.misc.GrouperCheckConfig;
import edu.internet2.middleware.grouper.session.GrouperSessionResult;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.morphString.Morph;
import junit.textui.TestRunner;

public class GrouperReportLogicTest extends GrouperTest {
  
  public static void main(String[] args) {
    TestRunner.run(new GrouperReportLogicTest("testSaveReportInDatabase"));
  }
  
  
  
  public GrouperReportLogicTest() {
    super();
  }



  public GrouperReportLogicTest(String name) {
    super(name);
  }



  @Override
  protected void setUp() {
    super.setUp();
    GrouperCheckConfig.checkGroups();
    GrouperCheckConfig.waitUntilDoneWithExtraConfig();
  }

  public void testRunReport() throws Exception {
    //Given
    GrouperSessionResult grouperSessionResult = GrouperSession.startRootSessionIfNotStarted();
    GrouperSession grouperSession = grouperSessionResult.getGrouperSession();
    
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("grouperReporting.enable", "true");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("reporting.storage.option", "fileSystem");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("reporting.file.system.path", GrouperUtil.tmpDir(true) + "grouperReports");

    Stem stem0 = new StemSave(grouperSession).assignCreateParentStemsIfNotExist(true).assignName("test").save();
    
    AttributeAssign configAttributeAssign = saveReportConfigAttributeMetadata(stem0, "test config");
    GrouperReportConfigurationBean reportConfigBean = GrouperReportConfigService.getGrouperReportConfigBean(configAttributeAssign.getId());
    
    GrouperReportInstance newReportInstance = new GrouperReportInstance();
    newReportInstance.setGrouperReportConfigurationBean(reportConfigBean);
    newReportInstance.setReportInstanceConfigMarkerAssignmentId(reportConfigBean.getAttributeAssignmentMarkerId());
    newReportInstance.setReportInstanceMillisSince1970(System.currentTimeMillis());
    newReportInstance.setReportInstanceDownloadCount(0L);
    
    //When
    GrouperReportLogic.runReport(reportConfigBean, newReportInstance, stem0);
    
    //Then
    assertEquals(GrouperReportInstance.STATUS_SUCCESS, newReportInstance.getReportInstanceStatus());
    assertNotNull(newReportInstance.getAttributeAssignId());
    assertNotNull(newReportInstance.getReportDateMillis());
    assertNotNull(newReportInstance.getReportInstanceEncryptionKey());
    assertNotNull(newReportInstance.getReportInstanceRows());

    // GRP-7676: the file on the file system is encrypted (AES-GCM) and reads back
    byte[] fileBytes = Files.readAllBytes(new File(newReportInstance.getReportInstanceFilePointer()).toPath());
    assertTrue(new String(fileBytes, 0, 13).equals("grouperFile2:"));
    String contents = GrouperReportLogic.getReportContent(newReportInstance);
    assertTrue(contents, GrouperUtil.length(contents) > 0);
   
  }
  
  public void testSaveReportInDatabase() {
    //Given
    GrouperSessionResult grouperSessionResult = GrouperSession.startRootSessionIfNotStarted();
    GrouperSession grouperSession = grouperSessionResult.getGrouperSession();
    
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("grouperReporting.enable", "true");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("reporting.storage.option", "database");
    
    Stem stem0 = new StemSave(grouperSession).assignCreateParentStemsIfNotExist(true).assignName("test").save();
    
    AttributeAssign configAttributeAssign = saveReportConfigAttributeMetadata(stem0, "test config");
    GrouperReportConfigurationBean reportConfigBean = GrouperReportConfigService.getGrouperReportConfigBean(configAttributeAssign.getId());
    
    GrouperReportInstance newReportInstance = new GrouperReportInstance();
    newReportInstance.setGrouperReportConfigurationBean(reportConfigBean);
    newReportInstance.setReportInstanceConfigMarkerAssignmentId(reportConfigBean.getAttributeAssignmentMarkerId());
    newReportInstance.setReportInstanceMillisSince1970(System.currentTimeMillis());
    newReportInstance.setReportInstanceDownloadCount(0L);
    
    //When
    GrouperReportLogic.runReport(reportConfigBean, newReportInstance, stem0);
    
    //Then
    assertEquals(GrouperReportInstance.STATUS_SUCCESS, newReportInstance.getReportInstanceStatus());
    assertNotNull(newReportInstance.getAttributeAssignId());
    assertNotNull(newReportInstance.getReportDateMillis());
    // GRP-7676: files in the Grouper database are plain text, the instance has no key
    assertNull(newReportInstance.getReportInstanceEncryptionKey());
    assertNotNull(newReportInstance.getReportInstanceRows());
    
    GrouperFile grouperFile = GrouperFileDao.findById(newReportInstance.getReportInstanceFilePointer(), false);
    assertNotNull(grouperFile);
    assertEquals("report", grouperFile.getSystemName());
    assertNotNull(grouperFile.getFileName());
    assertNotNull(grouperFile.getFilePath());
    assertTrue(grouperFile.getFilePath().startsWith("/grouperReports/"));
    assertNotNull(grouperFile.getFileContentsBytes());
    assertTrue(grouperFile.retrieveValue().startsWith(GrouperFileEncryption.DATABASE_PLAIN_PREFIX));
    assertEquals(grouperFile.retrieveValue().substring(GrouperFileEncryption.DATABASE_PLAIN_PREFIX.length()),
        GrouperReportLogic.getReportContent(newReportInstance));
  }

  /**
   * GRP-7676: a report file in grouper_file in the original format still reads, and the morphString re-encrypt
   * daemon saves it as plain text (a dry run only counts it)
   * @throws Exception
   */
  public void testConvertOriginalDatabaseFile() throws Exception {
    convertOriginalDatabaseFile(false);
  }

  /**
   * GRP-7676: with grouperFile.database.encrypt the daemon saves a file in the original format encrypted instead
   * @throws Exception
   */
  public void testConvertOriginalDatabaseFileEncrypt() throws Exception {
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put(GrouperFileEncryption.DATABASE_ENCRYPT_CONFIG, "true");
    try {
      convertOriginalDatabaseFile(true);
    } finally {
      GrouperConfig.retrieveConfig().propertiesOverrideMap().remove(GrouperFileEncryption.DATABASE_ENCRYPT_CONFIG);
    }
  }

  /**
   * GRP-7676: with grouperFile.database.encrypt a report in the database is encrypted and has a key.  It still opens, and
   * the daemon leaves it, after the setting is turned off
   */
  public void testSaveReportInDatabaseEncrypted() {
    GrouperSession grouperSession = GrouperSession.startRootSessionIfNotStarted().getGrouperSession();
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("grouperReporting.enable", "true");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("reporting.storage.option", "database");
    Stem stem0 = new StemSave(grouperSession).assignCreateParentStemsIfNotExist(true).assignName("test").save();
    AttributeAssign configAttributeAssign = saveReportConfigAttributeMetadata(stem0, "test config");
    GrouperReportConfigurationBean reportConfigBean = GrouperReportConfigService.getGrouperReportConfigBean(configAttributeAssign.getId());
    GrouperReportInstance reportInstance = new GrouperReportInstance();
    reportInstance.setGrouperReportConfigurationBean(reportConfigBean);
    reportInstance.setReportInstanceConfigMarkerAssignmentId(reportConfigBean.getAttributeAssignmentMarkerId());
    reportInstance.setReportInstanceMillisSince1970(System.currentTimeMillis());
    reportInstance.setReportInstanceDownloadCount(0L);

    GrouperConfig.retrieveConfig().propertiesOverrideMap().put(GrouperFileEncryption.DATABASE_ENCRYPT_CONFIG, "true");
    try {
      GrouperReportLogic.runReport(reportConfigBean, reportInstance, stem0);
    } finally {
      GrouperConfig.retrieveConfig().propertiesOverrideMap().remove(GrouperFileEncryption.DATABASE_ENCRYPT_CONFIG);
    }
    assertEquals(GrouperReportInstance.STATUS_SUCCESS, reportInstance.getReportInstanceStatus());
    assertNotNull(reportInstance.getReportInstanceEncryptionKey());
    String stored = GrouperFileDao.findById(reportInstance.getReportInstanceFilePointer(), true).retrieveValue();
    assertTrue(stored, stored.startsWith(GrouperFileEncryption.DATABASE_ENCRYPTED_PREFIX));
    String contents = GrouperReportLogic.getReportContent(reportInstance);
    assertTrue(contents, GrouperUtil.length(contents) > 0);

    MorphStringReencrypt morphStringReencrypt = new MorphStringReencrypt();
    morphStringReencrypt.reencrypt();
    assertEquals(0, morphStringReencrypt.count("databaseFilesConverted"));
    assertEquals(stored, GrouperFileDao.findById(reportInstance.getReportInstanceFilePointer(), true).retrieveValue());
  }

  /**
   * @param encrypt true if grouperFile.database.encrypt is set
   * @throws Exception
   */
  private void convertOriginalDatabaseFile(boolean encrypt) throws Exception {
    GrouperSession grouperSession = GrouperSession.startRootSessionIfNotStarted().getGrouperSession();

    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("grouperReporting.enable", "true");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("reporting.storage.option", "database");

    Stem stem0 = new StemSave(grouperSession).assignCreateParentStemsIfNotExist(true).assignName("test").save();
    AttributeAssign configAttributeAssign = saveReportConfigAttributeMetadata(stem0, "test config");
    GrouperReportConfigurationBean reportConfigBean = GrouperReportConfigService.getGrouperReportConfigBean(configAttributeAssign.getId());

    GrouperReportInstance reportInstance = new GrouperReportInstance();
    reportInstance.setGrouperReportConfigurationBean(reportConfigBean);
    reportInstance.setReportInstanceConfigMarkerAssignmentId(reportConfigBean.getAttributeAssignmentMarkerId());
    reportInstance.setReportInstanceMillisSince1970(System.currentTimeMillis());
    reportInstance.setReportInstanceDownloadCount(0L);
    GrouperReportLogic.runReport(reportConfigBean, reportInstance, stem0);
    String contents = GrouperReportLogic.getReportContent(reportInstance);

    // make it look like a report saved before v7.11.0: a 16 character key and the file in the original format
    String originalKey = "abcdEFGH12345678";
    reportInstance.setReportInstanceEncryptionKey(Morph.encrypt(originalKey));
    GrouperReportInstanceService.saveReportInstanceAttributes(reportInstance, stem0);
    GrouperFile grouperFile = GrouperFileDao.findById(reportInstance.getReportInstanceFilePointer(), true);
    String original = Base64.getEncoder().encodeToString(GrouperFileEncryptionTest.encryptOriginal(contents, originalKey));
    grouperFile.setValueToSave(original);
    GrouperFileDao.store(grouperFile);
    assertEquals(contents, GrouperReportLogic.getReportContent(reportInstance));

    MorphStringReencrypt morphStringReencrypt = new MorphStringReencrypt().assignDryRun(true);
    morphStringReencrypt.reencrypt();
    assertTrue(morphStringReencrypt.count("databaseFilesConverted") >= 1);
    assertEquals(original, GrouperFileDao.findById(reportInstance.getReportInstanceFilePointer(), true).retrieveValue());

    morphStringReencrypt = new MorphStringReencrypt();
    String report = morphStringReencrypt.reencrypt();
    assertTrue(morphStringReencrypt.count("databaseFilesConverted") >= 1);
    assertFalse(report, report.contains(contents));
    String stored = GrouperFileDao.findById(reportInstance.getReportInstanceFilePointer(), true).retrieveValue();
    if (encrypt) {
      assertTrue(stored, stored.startsWith(GrouperFileEncryption.DATABASE_ENCRYPTED_PREFIX));
    } else {
      assertEquals(GrouperFileEncryption.DATABASE_PLAIN_PREFIX + contents, stored);
    }
    assertEquals(contents, GrouperReportLogic.getReportContent(reportInstance));

    // nothing left to convert
    morphStringReencrypt = new MorphStringReencrypt();
    morphStringReencrypt.reencrypt();
    assertEquals(0, morphStringReencrypt.count("databaseFilesConverted"));
  }
  
  private static AttributeAssign saveReportConfigAttributeMetadata(Stem stem, String reportConfigName) {
    
    AttributeAssign attributeAssign = stem.getAttributeDelegate().addAttribute(GrouperReportConfigAttributeNames.retrieveAttributeDefNameBase()).getAttributeAssign();
    
    AttributeDefName attributeDefName = AttributeDefNameFinder.findByName(reportConfigStemName()+":"+GrouperReportConfigAttributeNames.GROUPER_REPORT_CONFIG_DESCRIPTION, true);
    attributeAssign.getAttributeValueDelegate().assignValue(attributeDefName.getName(), "test description");
    
    attributeDefName = AttributeDefNameFinder.findByName(reportConfigStemName()+":"+GrouperReportConfigAttributeNames.GROUPER_REPORT_CONFIG_EMAIL_BODY, true);
    attributeAssign.getAttributeValueDelegate().assignValue(attributeDefName.getName(), "test email body");
    
    attributeDefName = AttributeDefNameFinder.findByName(reportConfigStemName()+":"+GrouperReportConfigAttributeNames.GROUPER_REPORT_CONFIG_EMAIL_SUBJECT, true);
    attributeAssign.getAttributeValueDelegate().assignValue(attributeDefName.getName(), "email subject");
    
    attributeDefName = AttributeDefNameFinder.findByName(reportConfigStemName()+":"+GrouperReportConfigAttributeNames.GROUPER_REPORT_CONFIG_ENABLED, true);
    attributeAssign.getAttributeValueDelegate().assignValue(attributeDefName.getName(), toStringTrueFalse(true));
    
    attributeDefName = AttributeDefNameFinder.findByName(reportConfigStemName()+":"+GrouperReportConfigAttributeNames.GROUPER_REPORT_CONFIG_FILE_NAME, true);
    attributeAssign.getAttributeValueDelegate().assignValue(attributeDefName.getName(), "file name");
    
    attributeDefName = AttributeDefNameFinder.findByName(reportConfigStemName()+":"+GrouperReportConfigAttributeNames.GROUPER_REPORT_CONFIG_FORMAT, true);
    attributeAssign.getAttributeValueDelegate().assignValue(attributeDefName.getName(), "CSV");
    
    attributeDefName = AttributeDefNameFinder.findByName(reportConfigStemName()+":"+GrouperReportConfigAttributeNames.GROUPER_REPORT_CONFIG_NAME, true);
    attributeAssign.getAttributeValueDelegate().assignValue(attributeDefName.getName(), reportConfigName);
    
    attributeDefName = AttributeDefNameFinder.findByName(reportConfigStemName()+":"+GrouperReportConfigAttributeNames.GROUPER_REPORT_CONFIG_QUARTZ_CRON, true);
    attributeAssign.getAttributeValueDelegate().assignValue(attributeDefName.getName(), "0 */2 * ? * *");
    
    attributeDefName = AttributeDefNameFinder.findByName(reportConfigStemName()+":"+GrouperReportConfigAttributeNames.GROUPER_REPORT_CONFIG_QUERY, true);
    attributeAssign.getAttributeValueDelegate().assignValue(attributeDefName.getName(), "select name from grouper_members");
    
    attributeDefName = AttributeDefNameFinder.findByName(reportConfigStemName()+":"+GrouperReportConfigAttributeNames.GROUPER_REPORT_CONFIG_SEND_EMAIL, true);
    attributeAssign.getAttributeValueDelegate().assignValue(attributeDefName.getName(), toStringTrueFalse(true));
    
    attributeDefName = AttributeDefNameFinder.findByName(reportConfigStemName()+":"+GrouperReportConfigAttributeNames.GROUPER_REPORT_CONFIG_SEND_EMAIL_TO_GROUP_ID, true);
    attributeAssign.getAttributeValueDelegate().assignValue(attributeDefName.getName(), null);
    
    attributeDefName = AttributeDefNameFinder.findByName(reportConfigStemName()+":"+GrouperReportConfigAttributeNames.GROUPER_REPORT_CONFIG_SEND_EMAIL_TO_VIEWERS, true);
    attributeAssign.getAttributeValueDelegate().assignValue(attributeDefName.getName(), toStringTrueFalse(true));
    
    attributeDefName = AttributeDefNameFinder.findByName(reportConfigStemName()+":"+GrouperReportConfigAttributeNames.GROUPER_REPORT_CONFIG_TYPE, true);
    attributeAssign.getAttributeValueDelegate().assignValue(attributeDefName.getName(), "SQL");
    
    attributeDefName = AttributeDefNameFinder.findByName(reportConfigStemName()+":"+GrouperReportConfigAttributeNames.GROUPER_REPORT_CONFIG_VIEWERS_GROUP_ID, true);
    attributeAssign.getAttributeValueDelegate().assignValue(attributeDefName.getName(), "abcdef");
    
    attributeAssign.saveOrUpdate();
    
    return attributeAssign;
  }
  
}
