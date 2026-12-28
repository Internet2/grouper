package edu.internet2.middleware.grouper.abac;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Member;
import edu.internet2.middleware.grouper.MemberFinder;
import edu.internet2.middleware.grouper.SubjectFinder;
import edu.internet2.middleware.grouper.app.loader.GrouperLoader;
import edu.internet2.middleware.grouper.app.loader.db.Hib3GrouperLoaderLog;
import edu.internet2.middleware.grouper.attr.AttributeDefName;
import edu.internet2.middleware.grouper.attr.assign.AttributeAssign;
import edu.internet2.middleware.grouper.attr.assign.AttributeAssignSave;
import edu.internet2.middleware.grouper.attr.finder.AttributeDefNameFinder;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.cfg.dbConfig.GrouperDbConfig;
import edu.internet2.middleware.grouper.cfg.text.GrouperTextContainer;
import edu.internet2.middleware.grouper.dataField.GrouperDataEngine;
import edu.internet2.middleware.grouper.dataField.GrouperDataFieldDao;
import edu.internet2.middleware.grouper.dataField.GrouperDataProviderFullSyncJob;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.subject.Subject;
import junit.textui.TestRunner;

public class GrouperAbacScriptTest extends GrouperTest {

  public static void main(String[] args) {
    TestRunner.run(new GrouperAbacScriptTest("testSimpleAttributeAssignmentBoolean"));
  }

  public GrouperAbacScriptTest(String name) {
    super(name);
  }

  /**
   * max ABAC membership size tiers: highest applicable cap wins; default applies to users in no
   * tier; no config at all means unlimited (null).
   */
  public void testMaxAbacMembershipSizeForSubject() {
    GrouperSession grouperSession = GrouperSession.startRootSession();

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);

    // nothing configured -> unlimited
    GrouperAbac.clearCaches();
    assertNull(GrouperAbac.maxAbacMembershipSizeForSubject(testSubject0));

    // two tier groups; subj0 in both, subj1 in medium only, subj2 in neither
    Group largeEditors = new GroupSave().assignName("test:largeEditors").assignCreateParentStemsIfNotExist(true).save();
    Group mediumEditors = new GroupSave().assignName("test:mediumEditors").assignCreateParentStemsIfNotExist(true).save();
    largeEditors.addMember(testSubject0);
    mediumEditors.addMember(testSubject0);
    mediumEditors.addMember(testSubject1);

    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouper.abac.maxMembershipSizeLimit.0.groupName").value("test:largeEditors").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouper.abac.maxMembershipSizeLimit.0.maxSize").value("200000").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouper.abac.maxMembershipSizeLimit.1.groupName").value("test:mediumEditors").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouper.abac.maxMembershipSizeLimit.1.maxSize").value("20000").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouper.abac.defaultMaxMembershipSizeLimit").value("2000").store();
    GrouperAbac.clearCaches();

    // subj0 is in both tiers -> highest wins
    assertEquals(Integer.valueOf(200000), GrouperAbac.maxAbacMembershipSizeForSubject(testSubject0));
    // subj1 is in the medium tier only
    assertEquals(Integer.valueOf(20000), GrouperAbac.maxAbacMembershipSizeForSubject(testSubject1));
    // subj2 is in no tier -> base default
    assertEquals(Integer.valueOf(2000), GrouperAbac.maxAbacMembershipSizeForSubject(testSubject2));

    // remove the base default -> users in no tier are unlimited again
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouper.abac.defaultMaxMembershipSizeLimit").value("").store();
    GrouperAbac.clearCaches();
    assertNull(GrouperAbac.maxAbacMembershipSizeForSubject(testSubject2));
    // but a tier member still gets their tier cap
    assertEquals(Integer.valueOf(20000), GrouperAbac.maxAbacMembershipSizeForSubject(testSubject1));
  }

  public void testSimpleAttributeAssignmentBoolean() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasAttribute('active')");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(2, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member2));

  }

  public void testSimpleAttributeAssignmentString() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasAttribute('org', '123')");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(2, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member1));

  }

  public void testSimpleAttributeGreaterThan() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasAttributeGreaterThan('jobNumber', 300)");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject3 = SubjectFinder.findByIdAndSource("test.subject.3", "jdbc", true);
    Member member3 = MemberFinder.findBySubject(grouperSession, testSubject3, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(2, members.size());

    assertTrue(members.contains(member1));
    assertTrue(members.contains(member3));

  }

  public void testSimpleAttributeLessThan() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasAttributeLessThan('jobNumber', 300)");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(3, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member1));
    assertTrue(members.contains(member2));

  }

  public void testSimpleAttributeLessThanOrEqual() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasAttributeLessThanOrEqual('jobNumber', 234)");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(3, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member1));
    assertTrue(members.contains(member2));

  }

  public void testSimpleAttributeGreaterThanOrEqual() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasAttributeGreaterThanOrEqual('jobNumber', 456)");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject3 = SubjectFinder.findByIdAndSource("test.subject.3", "jdbc", true);
    Member member3 = MemberFinder.findBySubject(grouperSession, testSubject3, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(2, members.size());

    assertTrue(members.contains(member1));
    assertTrue(members.contains(member3));

  }

  public void testSimpleHasAttributeAssignmentString() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasAttribute('org')");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);
    Subject testSubject3 = SubjectFinder.findByIdAndSource("test.subject.3", "jdbc", true);
    Member member3 = MemberFinder.findBySubject(grouperSession, testSubject3, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(4, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member1));

  }

  public void testSimpleAttributeAssignmentStringArrayAny() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasAttributeAny('org', ['123', '234'])");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(3, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member1));
    assertTrue(members.contains(member2));

  }

  public void testSimpleAttributeAssignmentStringLike() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasAttributeLike(org, '%2%')");

    //  test.subject.0
    //  test.subject.2
    //  test.subject.1
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(3, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member1));
    assertTrue(members.contains(member2));

  }

  public void testSimpleAttributeAssignmentNumberArrayAny() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasAttributeAny('jobNumber', [123, 234])");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(3, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member1));
    assertTrue(members.contains(member2));

  }

  public void testSimpleAttributeAssignmentStringRegex() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasAttributeRegex(org, '^.*2.*$')");

    //  test.subject.0
    //  test.subject.2
    //  test.subject.1
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(3, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member1));
    assertTrue(members.contains(member2));

  }

  public void testSimpleAttributeAssignmentStringIdentifier() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasAttribute(org, '123')");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(2, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member1));

  }

  public void testRowAttributeAssignmentString() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasRow('affiliation', 'affiliationCode == staff')");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(2, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member2));

    int exists = new GcDbAccess().sql("""
        select count(1)
        from grouper_data_row_field_asgn_v gdrfav1,
        grouper_data_row_field_asgn_v gdrfav2
        where gdrfav1.data_row_assign_internal_id = gdrfav2.data_row_assign_internal_id
        and gdrfav1.data_field_config_id = 'affiliationCode'
        and gdrfav1.value_text = 'emer'
        and gdrfav2.data_field_config_id = 'affiliationOrg'
        and gdrfav2.value_text is null
        """).select(Integer.class);

    assertEquals(0, exists);


  }

  public void testRowAttributeLessThan() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasRow('affiliation', 'affiliationDeptNumber<300')");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject3 = SubjectFinder.findByIdAndSource("test.subject.3", "jdbc", true);
    Member member3 = MemberFinder.findBySubject(grouperSession, testSubject3, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(2, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member3));

  }

  public void testRowAttributeLessThanOrEqual() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasRow('affiliation', 'affiliationDeptNumber<=468')");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject3 = SubjectFinder.findByIdAndSource("test.subject.3", "jdbc", true);
    Member member3 = MemberFinder.findBySubject(grouperSession, testSubject3, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(3, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member1));
    assertTrue(members.contains(member3));

  }

  public void testRowAttributeGreaterThanOrEqual() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasRow('affiliation', 'affiliationDeptNumber>=468')");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(2, members.size());

    assertTrue(members.contains(member1));
    assertTrue(members.contains(member2));

  }

  public void testRowAttributeGreaterThanOrEqualNegative() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasRow('affiliation', 'affiliationDeptNumber>=-468')");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);
    Subject testSubject3 = SubjectFinder.findByIdAndSource("test.subject.3", "jdbc", true);
    Member member3 = MemberFinder.findBySubject(grouperSession, testSubject3, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(4, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member1));
    assertTrue(members.contains(member2));
    assertTrue(members.contains(member3));

  }

  public void testRowAttributeGreaterThan() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasRow('affiliation', 'affiliationDeptNumber>468')");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(1, members.size());

    assertTrue(members.contains(member2));

  }

  public void testRowAttributeEqualNumber() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasRow('affiliation', 'affiliationDeptNumber == 468')");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(1, members.size());

    assertTrue(members.contains(member1));

  }

  public void testRowAttributeNotEqualNumber() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasRow('affiliation', ' affiliationDeptNumber != null && affiliationDeptNumber != 468')");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);
    Subject testSubject3 = SubjectFinder.findByIdAndSource("test.subject.3", "jdbc", true);
    Member member3 = MemberFinder.findBySubject(grouperSession, testSubject3, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(3, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member2));
    assertTrue(members.contains(member3));

  }

  public void testRowAttributeNotEqualNegativeNumber() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasRow('affiliation', ' affiliationDeptNumber != null && affiliationDeptNumber != -468')");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);
    Subject testSubject3 = SubjectFinder.findByIdAndSource("test.subject.3", "jdbc", true);
    Member member3 = MemberFinder.findBySubject(grouperSession, testSubject3, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(4, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member1));
    assertTrue(members.contains(member2));
    assertTrue(members.contains(member3));

  }

  /**
   * "field == null" and "field != null" inside hasRow, for every field data type (integer, string,
   * boolean, timestamp). The data provider never stores a null: a null source value means the row
   * simply has no grouper_data_row_field_assign entry for that field. So "== null" must mean
   * "the row has no value for the field" and "!= null" must mean "the row has a value".
   * Previously "== null" generated "exists ... is null", which could never match anyone.
   *
   * Affiliation rows used (see GrouperAbacTestHelper), with the overrides made in this test:
   * <pre>
   * subject  code   active  org   deptNumber  deptDate
   * s0       staff  T       engl  135         set
   * s0       alum   T       math  246         set
   * s1       stu    F       comp  null        null
   * s1       contr  T       phys  468         set
   * s2       staff  null    span  579         set
   * s3       fac    T       engl  135         set
   * s3       emer   T       null  246         set
   * </pre>
   */
  public void testRowAttributeNullCheckAllDataTypes() {
    GrouperAbacTestHelper.setupDataFields();

    // add a timestamp row column (affiliationDeptDate, set only where dept_number_primary is set) and make
    // test.subject.2's only row have a null boolean (active), so every data type has a missing value.
    // The test table's active column is not null, so null it out in the provider query instead.
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationDeptDate.fieldAliases").value("affiliationDeptDate").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationDeptDate.fieldDataType").value("timestamp").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationDeptDate.fieldDataStructure").value("rowColumn").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationDeptDate.fieldPrivacyRealm").value("public").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationDeptDate.descriptionHtml").value("<b>dept date</b>").store();

    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation.rowNumberOfDataFields").value("7").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation.rowDataField.6.colDataFieldConfigId").value("affiliationDeptDate").store();

    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQuerySqlQuery")
      .value("select subject_id, affiliation_code, case when subject_id = 'test.subject.2' then null else active end as active, "
          + "org, dept_number, affiliation_code_primary, dept_number_primary, "
          // timestamp column: a fixed date string (GrouperUtil.TIMESTAMP_FORMAT) when dept_number_primary is set,
          // else null. A string converts on every database; a BIGINT may come back from JDBC as a type
          // the timestamp field type does not accept
          + "case when dept_number_primary is null then null else '2026/01/15 00:00:00.000' end as dept_date "
          + "from testgrouper_field_row_affil").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryNumberOfDataFields").value("7").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryDataField.6.providerDataFieldConfigId").value("affiliationDeptDate").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryDataField.6.providerDataFieldMappingType").value("attribute").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryDataField.6.providerDataFieldAttribute").value("dept_date").store();

    // reload the data with the new column and the null boolean
    GrouperDataProviderFullSyncJob.runDaemonStandalone("OTHER_JOB_dataProvider1");

    GrouperSession grouperSession = GrouperSession.startRootSession();

    // script -> expected subject ids (sorted), all evaluated in one full sync
    Map<String, String> groupExtensionToScript = new LinkedHashMap<String, String>();
    Map<String, Set<String>> groupExtensionToExpected = new LinkedHashMap<String, Set<String>>();

    // integer
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "intEqNull",
        "affiliationDeptNumber == null", "test.subject.1");
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "intNotNull",
        "affiliationDeptNumber != null", "test.subject.0", "test.subject.1", "test.subject.2", "test.subject.3");
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "intNotNotNull",
        "!(affiliationDeptNumber != null)", "test.subject.1");
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "intNotEqNull",
        "!(affiliationDeptNumber == null)", "test.subject.0", "test.subject.1", "test.subject.2", "test.subject.3");
    // the null and the value must be on the SAME row: contr has a dept number, stu does not
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "intEqNullSameRow",
        "affiliationCode == 'contr' && affiliationDeptNumber == null");
    // the common "in range or not set" pattern
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "intOrNull",
        "affiliationDeptNumber > 400 || affiliationDeptNumber == null", "test.subject.1", "test.subject.2");

    // string
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "strEqNull",
        "affiliationOrg == null", "test.subject.3");
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "strNotNull",
        "affiliationOrg != null", "test.subject.0", "test.subject.1", "test.subject.2", "test.subject.3");
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "strNotNullSameRow",
        "affiliationCode == 'emer' && affiliationOrg != null");

    // boolean
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "boolEqNull",
        "affiliationActive == null", "test.subject.2");
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "boolNotNullSameRow",
        "affiliationCode == 'staff' && affiliationActive != null", "test.subject.0");

    // timestamp
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "tsEqNull",
        "affiliationDeptDate == null", "test.subject.1");
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "tsNotNull",
        "affiliationDeptDate != null", "test.subject.0", "test.subject.1", "test.subject.2", "test.subject.3");
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "tsNotNullSameRow",
        "affiliationCode == 'stu' && affiliationDeptDate != null");
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "tsOrNull",
        "affiliationCode == 'staff' || affiliationDeptDate == null", "test.subject.0", "test.subject.1", "test.subject.2");

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    Map<String, Group> groupExtensionToGroup = new LinkedHashMap<String, Group>();
    for (String groupExtension : groupExtensionToScript.keySet()) {
      Group group = new GroupSave().assignName("test:" + groupExtension).assignCreateParentStemsIfNotExist(true).save();
      AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(group)
          .assignAttributeDefName(attributeDefNameMarker).save();
      attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(),
          "entity.hasRow('affiliation', \"" + groupExtensionToScript.get(groupExtension) + "\")");
      groupExtensionToGroup.put(groupExtension, group);
    }

    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    // compare every group, collect all mismatches so one run shows every failing case
    StringBuilder failures = new StringBuilder();
    for (String groupExtension : groupExtensionToGroup.keySet()) {
      Set<String> actual = new TreeSet<String>();
      for (Member member : groupExtensionToGroup.get(groupExtension).getMembers()) {
        actual.add(member.getSubjectId());
      }
      Set<String> expected = groupExtensionToExpected.get(groupExtension);
      if (!expected.equals(actual)) {
        failures.append(groupExtension).append(" [").append(groupExtensionToScript.get(groupExtension))
          .append("] expected ").append(expected).append(" but was ").append(actual).append("\n");
      }
    }
    assertTrue("null check mismatches:\n" + failures, failures.length() == 0);
  }

  /**
   * GRP-7682: a data field which exists but is not in the data row.  "field == null" would select
   * everybody with the row, so the analysis and the save refuse the script, and the full and
   * incremental syncs leave the members of a group which already has one alone, and still sync the
   * other groups
   */
  public void testRowAttributeNotInRow() {
    GrouperAbacTestHelper.setupDataFields();

    // a row column field which is not in the affiliation row
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.otherRowOrg.fieldAliases").value("otherRowOrg").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.otherRowOrg.fieldDataType").value("string").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.otherRowOrg.fieldDataStructure").value("rowColumn").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.otherRowOrg.fieldPrivacyRealm").value("public").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.otherRowOrg.descriptionHtml").value("<b>other org</b>").store();
    GrouperDataFieldDao.findOrAdd("otherRowOrg");

    GrouperDataProviderFullSyncJob.runDaemonStandalone("OTHER_JOB_dataProvider1");

    GrouperSession grouperSession = GrouperSession.startRootSession();

    GrouperDataEngine grouperDataEngine = new GrouperDataEngine();
    grouperDataEngine.loadFieldsAndRows(GrouperConfig.retrieveConfig());

    // script -> if the sync should leave the members alone
    Map<String, Boolean> scriptToStopsSync = new LinkedHashMap<String, Boolean>();
    scriptToStopsSync.put("entity.hasRow('affiliation', \"otherRowOrg == null\")", true);
    scriptToStopsSync.put("entity.hasRow('affiliation', \"otherRowOrg != null\")", true);
    scriptToStopsSync.put("entity.hasRow('affiliation', \"otherRowOrg != 'math'\")", true);
    scriptToStopsSync.put("entity.hasRow('affiliation', \"otherRowOrg !~ ['math', 'engl']\")", true);
    scriptToStopsSync.put("entity.hasRow('affiliation', \"!(otherRowOrg == 'math')\")", true);
    scriptToStopsSync.put("entity.hasRow('affiliation', \"affiliationCode == 'staff' && otherRowOrg == null\")", true);
    scriptToStopsSync.put("!entity.hasRow('affiliation', \"otherRowOrg == 'math'\")", true);
    // these select nobody, as before
    scriptToStopsSync.put("entity.hasRow('affiliation', \"otherRowOrg == 'math'\")", false);
    scriptToStopsSync.put("entity.hasRow('affiliation', \"otherRowOrg =~ ['math', 'engl']\")", false);
    scriptToStopsSync.put("entity.hasRow('affiliation', \"hasAttributeLike(otherRowOrg, 'ma%')\")", false);
    scriptToStopsSync.put("entity.hasRow('affiliation', 'attributeCompare(affiliationOrg != otherRowOrg)')", false);
    // the not is on a field which is in the row
    scriptToStopsSync.put("entity.hasRow('affiliation', \"otherRowOrg == 'math' || affiliationOrg == null\")", false);

    String expectedMessage = "Data field 'otherRowOrg' is not in data row 'affiliation'";

    for (String script : scriptToStopsSync.keySet()) {
      for (boolean readOnly : new boolean[] {true, false}) {
        GrouperJexlScriptAnalysis analysis = GrouperLoaderJexlScriptFullSync.analyzeJexlScriptHtml(grouperDataEngine,
            script, null, grouperSession.getSubject(), readOnly);
        assertEquals(script + ", readOnly: " + readOnly, expectedMessage, GrouperAbacScriptedGroup.plainText(analysis.getErrorMessage()));
      }
      GrouperJexlScriptAnalysis analysis = GrouperLoaderJexlScriptFullSync.analyzeJexlScript(grouperDataEngine, script);
      assertEquals(script, 1, analysis.getDataFieldsNotInRow().size());
      assertEquals(script, scriptToStopsSync.get(script).booleanValue(), analysis.getDataFieldsNotInRowNullOrNegated().size() == 1);
    }

    // aliases are not case sensitive, and fields in the row are ok
    String okScript = "entity.hasRow('AFFILIATION', \"AffiliationOrg == null || affiliationcode != 'math'\")";
    assertNull(GrouperLoaderJexlScriptFullSync.analyzeJexlScriptHtml(grouperDataEngine, okScript, null,
        grouperSession.getSubject(), false).getErrorMessage());

    // groups which already have a script.  the members of the first should not change
    Subject testSubject9 = SubjectFinder.findByIdAndSource("test.subject.9", "jdbc", true);
    AttributeAssign stoppedAssign = scriptedGroup(grouperSession, "test:notInRowStopped", "entity.hasRow('affiliation', \"otherRowOrg == null\")");
    AttributeAssign emptyAssign = scriptedGroup(grouperSession, "test:notInRowEmpty", "entity.hasRow('affiliation', \"otherRowOrg == 'math'\")");
    AttributeAssign goodAssign = scriptedGroup(grouperSession, "test:notInRowGood", "entity.hasRow('affiliation', \"affiliationOrg == null\")");
    Group stoppedGroup = stoppedAssign.getOwnerGroup();
    stoppedGroup.addMember(testSubject9);
    emptyAssign.getOwnerGroup().addMember(testSubject9);
    goodAssign.getOwnerGroup().addMember(testSubject9);

    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");

    try {
      GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");
    } catch (RuntimeException runtimeException) {
      // the job has an error, which is checked in its log
    }
    Hib3GrouperLoaderLog hib3GrouperLoaderLog = Hib3GrouperLoaderLog.retrieveMostRecentLog("OTHER_JOB_grouperLoaderJexlScriptFullSync");
    assertEquals("ERROR", hib3GrouperLoaderLog.getStatus());
    assertTrue(hib3GrouperLoaderLog.getJobMessage(), hib3GrouperLoaderLog.getJobMessage().contains("test:notInRowStopped"));
    assertFalse(hib3GrouperLoaderLog.getJobMessage(), hib3GrouperLoaderLog.getJobMessage().contains("scripted group 'test:notInRowEmpty'"));

    assertEquals("test.subject.9", memberSubjectIds(stoppedGroup));
    assertEquals("", memberSubjectIds(emptyAssign.getOwnerGroup()));
    assertEquals("test.subject.3", memberSubjectIds(goodAssign.getOwnerGroup()));

    // the incremental sync of everybody who has a row, and the member who does not
    Set<Long> memberInternalIds = new TreeSet<Long>();
    for (String subjectId : new String[] {"test.subject.0", "test.subject.1", "test.subject.2", "test.subject.3", "test.subject.9"}) {
      memberInternalIds.add(MemberFinder.findBySubject(grouperSession, SubjectFinder.findByIdAndSource(subjectId, "jdbc", true), true).getInternalId());
    }
    Map<String, Object> debugMap = new LinkedHashMap<String, Object>();
    GrouperLoaderJexlScriptIncremental.syncIncrementalGroup(debugMap, null, grouperDataEngine, stoppedAssign, stoppedGroup, memberInternalIds, false);
    assertEquals(1, GrouperUtil.intValue(debugMap.get("errors"), 0));
    assertEquals("test.subject.9", memberSubjectIds(stoppedGroup));
  }

  /**
   * a group with a script which is not checked, like one saved before a check was added
   * @param grouperSession
   * @param groupName
   * @param script
   * @return the marker assignment, whose owner is the group
   */
  private static AttributeAssign scriptedGroup(GrouperSession grouperSession, String groupName, String script) {
    Group group = new GroupSave().assignName(groupName).assignCreateParentStemsIfNotExist(true).save();
    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);
    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(group)
        .assignAttributeDefName(attributeDefNameMarker).save();
    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), script);
    return attributeAssign;
  }

  /**
   * @param group
   * @return sorted subject ids of the members, comma separated
   */
  private static String memberSubjectIds(Group group) {
    Set<String> subjectIds = new TreeSet<String>();
    for (Member member : group.getMembers()) {
      subjectIds.add(member.getSubjectId());
    }
    return GrouperUtil.join(subjectIds.iterator(), ",");
  }

  /**
   * ABAC JEXL hasRow queries against a multi-valued data row field populated via
   * providerDataFieldMultiValuedDelimiter: verifies single-value match, multi-value match on the
   * same row, row correlation across rows of the same subject, negation (!=), and null/empty checks.
   */
  public void testRowAttributeMultiValuedDelimiter() {
    GrouperAbacTestHelper.setupDataFields();

    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationCohort.fieldAliases").value("affiliationCohort").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationCohort.fieldDataType").value("string").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationCohort.fieldDataStructure").value("rowColumn").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationCohort.fieldMultiValued").value("true").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationCohort.fieldPrivacyRealm").value("public").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationCohort.descriptionHtml").value("<b>cohort</b>").store();

    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation.rowNumberOfDataFields").value("7").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataRow.affiliation.rowDataField.6.colDataFieldConfigId").value("affiliationCohort").store();

    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQuerySqlQuery")
      .value("select subject_id, affiliation_code, active, org, dept_number, affiliation_code_primary, dept_number_primary, "
          + "case "
          + "when subject_id = 'test.subject.0' and affiliation_code = 'staff' then 'HONORS, ATHLETE' "
          + "when subject_id = 'test.subject.0' and affiliation_code = 'alum' then 'FIRSTGEN' "
          + "when subject_id = 'test.subject.1' and affiliation_code = 'contr' then 'HONORS, FIRSTGEN' "
          + "when subject_id = 'test.subject.2' and affiliation_code = 'staff' then 'ATHLETE' "
          + "when subject_id = 'test.subject.3' and affiliation_code = 'fac' then '' "
          + "else null end as cohorts "
          + "from testgrouper_field_row_affil").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryNumberOfDataFields").value("7").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryDataField.6.providerDataFieldConfigId").value("affiliationCohort").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryDataField.6.providerDataFieldMappingType").value("attribute").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryDataField.6.providerDataFieldAttribute").value("cohorts").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryDataField.6.providerDataFieldMultiValuedDelimiter").value(",").store();

    GrouperDataProviderFullSyncJob.runDaemonStandalone("OTHER_JOB_dataProvider1");

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Map<String, String> groupExtensionToScript = new LinkedHashMap<String, String>();
    Map<String, Set<String>> groupExtensionToExpected = new LinkedHashMap<String, Set<String>>();

    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "mvCohortSingle",
        "affiliationCohort == 'HONORS'", "test.subject.0", "test.subject.1");
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "mvCohortBothSameRow",
        "affiliationCohort == 'HONORS' && affiliationCohort == 'ATHLETE'", "test.subject.0");
    // test.subject.0 has HONORS on staff and FIRSTGEN on alum, so only test.subject.1 matches on the same row
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "mvCohortRowCorrelation",
        "affiliationCohort == 'HONORS' && affiliationCohort == 'FIRSTGEN'", "test.subject.1");
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "mvCohortWithCode",
        "affiliationCode == 'staff' && affiliationCohort == 'ATHLETE'", "test.subject.0", "test.subject.2");
    // negated match excludes test.subject.0 even though its staff row also has ATHLETE
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "mvCohortNotEquals",
        "affiliationCode == 'staff' && affiliationCohort != 'HONORS'", "test.subject.2");
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "mvCohortIsNull",
        "affiliationCohort == null", "test.subject.1", "test.subject.3");
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "mvCohortEmptyStringStoresNone",
        "affiliationCode == 'fac' && affiliationCohort != null");

    assertRowScripts(grouperSession, groupExtensionToScript, groupExtensionToExpected);
  }

  /**
   * make a scripted group for each hasRow predicate, run the full sync, and check the members
   * @param grouperSession
   * @param groupExtensionToScript inner hasRow predicate for each group
   * @param groupExtensionToExpected subject ids expected in each group
   */
  private static void assertRowScripts(GrouperSession grouperSession, Map<String, String> groupExtensionToScript,
      Map<String, Set<String>> groupExtensionToExpected) {
    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    Map<String, Group> groupExtensionToGroup = new LinkedHashMap<String, Group>();
    for (String groupExtension : groupExtensionToScript.keySet()) {
      Group group = new GroupSave().assignName("test:" + groupExtension).assignCreateParentStemsIfNotExist(true).save();
      AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(group)
          .assignAttributeDefName(attributeDefNameMarker).save();
      attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(),
          "entity.hasRow('affiliation', \"" + groupExtensionToScript.get(groupExtension) + "\")");
      groupExtensionToGroup.put(groupExtension, group);
    }

    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    StringBuilder failures = new StringBuilder();
    for (String groupExtension : groupExtensionToGroup.keySet()) {
      Set<String> actual = new TreeSet<String>();
      for (Member member : groupExtensionToGroup.get(groupExtension).getMembers()) {
        actual.add(member.getSubjectId());
      }
      Set<String> expected = groupExtensionToExpected.get(groupExtension);
      if (!expected.equals(actual)) {
        failures.append(groupExtension).append(" [").append(groupExtensionToScript.get(groupExtension))
          .append("] expected ").append(expected).append(" but was ").append(actual).append("\n");
      }
    }
    assertTrue("hasRow ABAC mismatches:\n" + failures, failures.length() == 0);
  }

  /**
   * attributeCompare when a field has more than one value in the row, on the right and on the left:
   * ==, < and > match if any pair of values does, != if both fields have a value and none are equal.
   * Also math on the right side and on both sides.
   */
  public void testAttributeCompareMultiValued() {
    GrouperAbacTestHelper.setupDataFields();

    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationCodePrimary.fieldMultiValued").value("true").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataField.affiliationDeptNumberPrimary.fieldMultiValued").value("true").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryDataField.4.providerDataFieldMultiValuedDelimiter").value(",").store();
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQueryDataField.5.providerDataFieldMultiValuedDelimiter").value(",").store();

    // dept_number:  sub0 staff 135, alum 246.  sub1 stu null, contr 468.  sub2 staff 579.  sub3 fac 135, emer 246
    new GrouperDbConfig().configFileName("grouper.properties").propertyName("grouperDataProviderQuery.idmAffiliations.providerQuerySqlQuery")
      .value("select subject_id, affiliation_code, active, org, dept_number, "
          + "case "
          + "when subject_id = 'test.subject.0' and affiliation_code = 'staff' then 'staff,alum' "
          + "when subject_id = 'test.subject.0' and affiliation_code = 'alum' then 'stu,fac' "
          + "when subject_id = 'test.subject.1' and affiliation_code = 'stu' then 'stu' "
          + "when subject_id = 'test.subject.1' and affiliation_code = 'contr' then 'staff,stu' "
          + "when subject_id = 'test.subject.2' and affiliation_code = 'staff' then 'fac,stu' "
          + "when subject_id = 'test.subject.3' and affiliation_code = 'emer' then 'emer,fac' "
          + "else null end as affiliation_code_primary, "
          + "case "
          + "when subject_id = 'test.subject.0' and affiliation_code = 'staff' then '135,200' "
          + "when subject_id = 'test.subject.0' and affiliation_code = 'alum' then '200,300' "
          + "when subject_id = 'test.subject.1' and affiliation_code = 'contr' then '100,200' "
          + "when subject_id = 'test.subject.2' and affiliation_code = 'staff' then '580,700' "
          + "when subject_id = 'test.subject.3' and affiliation_code = 'fac' then '135' "
          + "when subject_id = 'test.subject.3' and affiliation_code = 'emer' then '10,20' "
          + "else null end as dept_number_primary "
          + "from testgrouper_field_row_affil").store();

    GrouperDataProviderFullSyncJob.runDaemonStandalone("OTHER_JOB_dataProvider1");

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Map<String, String> groupExtensionToScript = new LinkedHashMap<String, String>();
    Map<String, Set<String>> groupExtensionToExpected = new LinkedHashMap<String, Set<String>>();

    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "cmpStringEquals",
        "attributeCompare(affiliationCode == affiliationCodePrimary)", "test.subject.0", "test.subject.1", "test.subject.3");
    // not test.subject.3: the fac row has no primary code, and the emer row has emer as one of two
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "cmpStringNotEquals",
        "attributeCompare(affiliationCode != affiliationCodePrimary)", "test.subject.0", "test.subject.1", "test.subject.2");
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "cmpStringNotEqualsMultiOnLeft",
        "attributeCompare(affiliationCodePrimary != affiliationCode)", "test.subject.0", "test.subject.1", "test.subject.2");
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "cmpStringGreaterThan",
        "attributeCompare(affiliationCode > affiliationCodePrimary)", "test.subject.0", "test.subject.2");
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "cmpIntegerEquals",
        "attributeCompare(affiliationDeptNumber == affiliationDeptNumberPrimary)", "test.subject.0", "test.subject.3");
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "cmpIntegerLessThan",
        "attributeCompare(affiliationDeptNumber < affiliationDeptNumberPrimary)", "test.subject.0", "test.subject.2");
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "cmpMathOnRight",
        "attributeCompare(affiliationDeptNumber < affiliationDeptNumberPrimary + 1)", "test.subject.0", "test.subject.2", "test.subject.3");
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "cmpMathOnBothSides",
        "attributeCompare(affiliationDeptNumber - 1 == affiliationDeptNumberPrimary - 2)", "test.subject.2");
    addNullCheckCase(groupExtensionToScript, groupExtensionToExpected, "cmpMathNotEquals",
        "attributeCompare(affiliationDeptNumber + 1 != affiliationDeptNumberPrimary)", "test.subject.0", "test.subject.1", "test.subject.3");

    assertRowScripts(grouperSession, groupExtensionToScript, groupExtensionToExpected);
  }

  /**
   * register one hasRow null-check case for testRowAttributeNullCheckAllDataTypes
   * @param groupExtensionToScript
   * @param groupExtensionToExpected
   * @param groupExtension
   * @param rowScript inner hasRow predicate
   * @param expectedSubjectIds subject ids expected in the group
   */
  private static void addNullCheckCase(Map<String, String> groupExtensionToScript, Map<String, Set<String>> groupExtensionToExpected,
      String groupExtension, String rowScript, String... expectedSubjectIds) {
    groupExtensionToScript.put(groupExtension, rowScript);
    groupExtensionToExpected.put(groupExtension, new TreeSet<String>(Arrays.asList(expectedSubjectIds)));
  }

  public void testRowAttributeEqualNegativeNumber() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasRow('affiliation', ' affiliationDeptNumber != null && affiliationDeptNumber == -468')");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Set<Member> members = testGroup.getMembers();
    assertEquals(0, members.size());


  }

  public void testRowAttributeAssignmentStringOneEquals() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasRow('affiliation', 'affiliationCode==staff')");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(2, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member2));

  }

  public void testRowAttributeAssignmentStringAny() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasRow('affiliation', 'affiliationCode =~ [staff, fac, alum]')");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);
    Subject testSubject3 = SubjectFinder.findByIdAndSource("test.subject.3", "jdbc", true);
    Member member3 = MemberFinder.findBySubject(grouperSession, testSubject3, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(3, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member2));
    assertTrue(members.contains(member3));

  }

  /**
   * affiliationCode !~ [staff, fac, alum] -- "not in list". Per-row semantics, mirroring !=:
   * matches a member who has an affiliation row whose code is NOT in the list.
   * sub0 rows staff,alum (both in list) -> no; sub1 rows stu,contr (neither in list) -> yes;
   * sub2 row staff (in list) -> no; sub3 rows fac,emer (emer not in list) -> yes.
   */
  public void testRowAttributeAssignmentStringNotAny() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasRow('affiliation', 'affiliationCode !~ [staff, fac, alum]')");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject3 = SubjectFinder.findByIdAndSource("test.subject.3", "jdbc", true);
    Member member3 = MemberFinder.findBySubject(grouperSession, testSubject3, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(2, members.size());

    assertTrue(members.contains(member1));
    assertTrue(members.contains(member3));

  }

  public void testRowAttributeAssignmentStringLike() {
    GrouperAbacTestHelper.setupDataFields();
    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasRow('affiliation', \"hasAttributeLike(affiliationCode, '%f%')\")");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);
    Subject testSubject3 = SubjectFinder.findByIdAndSource("test.subject.3", "jdbc", true);
    Member member3 = MemberFinder.findBySubject(grouperSession, testSubject3, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(3, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member2));
    assertTrue(members.contains(member3));

  }

  public void testRowAttributeAssignmentStringRegex() {
    GrouperAbacTestHelper.setupDataFields();
    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasRow('affiliation', \"hasAttributeRegex(affiliationCode, '^.*f.*$')\")");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);
    Subject testSubject3 = SubjectFinder.findByIdAndSource("test.subject.3", "jdbc", true);
    Member member3 = MemberFinder.findBySubject(grouperSession, testSubject3, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(3, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member2));
    assertTrue(members.contains(member3));

  }

  /**
   * GRP-7659: an ordering comparison on a string row field compares the text
   * affiliationOrg > 'math': phys (sub1), span (sub2) => subjects 1,2
   */
  public void testRowAttributeStringGreaterThan() {
    GrouperAbacTestHelper.setupDataFields();
    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    String script = "entity.hasRow('affiliation', \"affiliationOrg > 'math'\")";
    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), script);
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    // the analysis says the string field is compared as text
    GrouperDataEngine grouperDataEngine = new GrouperDataEngine();
    grouperDataEngine.loadFieldsAndRows(GrouperConfig.retrieveConfig());
    GrouperJexlScriptAnalysis analysis = GrouperLoaderJexlScriptFullSync.analyzeJexlScriptHtml(
        grouperDataEngine, script, null, grouperSession.getSubject(), true);
    assertNull(analysis.getErrorMessage());
    String comparedAsText = GrouperTextContainer.textOrNull("jexlAnalysisComparedAsText");
    boolean foundComparedAsText = false;
    for (GrouperJexlScriptPart grouperJexlScriptPart : analysis.getGrouperJexlScriptParts()) {
      if (grouperJexlScriptPart.getDisplayDescription().toString().contains(comparedAsText)) {
        foundComparedAsText = true;
      }
    }
    assertTrue(foundComparedAsText);

    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(2, members.size());

    assertTrue(members.contains(member1));
    assertTrue(members.contains(member2));
  }

  /**
   * GRP-7659: an ordering comparison on a string entity field compares the text
   * org: sub0 {123,234}, sub1 {123,456}, sub2 {234}, sub3 {789,456}.  org > '234' => subjects 1,3
   */
  public void testSimpleAttributeStringGreaterThan() {
    GrouperAbacTestHelper.setupDataFields();
    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasAttributeGreaterThan('org', '234')");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject3 = SubjectFinder.findByIdAndSource("test.subject.3", "jdbc", true);
    Member member3 = MemberFinder.findBySubject(grouperSession, testSubject3, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(2, members.size());

    assertTrue(members.contains(member1));
    assertTrue(members.contains(member3));
  }

  /**
   * GRP-6828: test hasAttributeBetween on string field in hasRow (inclusive both ends)
   * 'engl' <= affiliationOrg, affiliationOrg <= 'math' matches engl, math => subjects 0,3
   */
  public void testRowAttributeStringBetween() {
    GrouperAbacTestHelper.setupDataFields();
    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasRow('affiliation', \"hasAttributeBetween('engl' <= affiliationOrg, affiliationOrg <= 'math')\")");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject3 = SubjectFinder.findByIdAndSource("test.subject.3", "jdbc", true);
    Member member3 = MemberFinder.findBySubject(grouperSession, testSubject3, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(2, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member3));
  }

  /**
   * GRP-6828: test hasAttributeBetween on string field with exclusive lower bound
   * 'comp' < affiliationOrg, affiliationOrg <= 'math' matches engl, math (not comp) => subjects 0,3
   */
  public void testRowAttributeStringBetweenExclusiveLower() {
    GrouperAbacTestHelper.setupDataFields();
    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasRow('affiliation', \"hasAttributeBetween('comp' < affiliationOrg, affiliationOrg <= 'math')\")");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject3 = SubjectFinder.findByIdAndSource("test.subject.3", "jdbc", true);
    Member member3 = MemberFinder.findBySubject(grouperSession, testSubject3, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(2, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member3));
  }

  /**
   * GRP-6828: test hasAttributeBetween on integer field in hasRow (inclusive both ends)
   * 200 <= affiliationDeptNumber, affiliationDeptNumber <= 468 => rows with 246(subj0), 468(subj1), 246(subj3) => subjects 0,1,3
   */
  public void testRowAttributeIntegerBetween() {
    GrouperAbacTestHelper.setupDataFields();
    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), "entity.hasRow('affiliation', 'hasAttributeBetween(200 <= affiliationDeptNumber, affiliationDeptNumber <= 468)')");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject3 = SubjectFinder.findByIdAndSource("test.subject.3", "jdbc", true);
    Member member3 = MemberFinder.findBySubject(grouperSession, testSubject3, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(3, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member1));
    assertTrue(members.contains(member3));
  }

  /**
   * attributeCompare(affiliationCode == affiliationCodePrimary)
   * sub0: staff==staff match, sub1: stu==stu match, sub2: staff!=fac no, sub3: fac==fac match
   */
  public void testAttributeCompareStringEquals() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    String script = "entity.hasRow('affiliation', 'attributeCompare(affiliationCode == affiliationCodePrimary)')";
    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), script);
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    // test analyze
    GrouperDataEngine grouperDataEngine = new GrouperDataEngine();
    grouperDataEngine.loadFieldsAndRows(GrouperConfig.retrieveConfig());
    GrouperJexlScriptAnalysis analysis = GrouperLoaderJexlScriptFullSync.analyzeJexlScriptHtml(
        grouperDataEngine, script, null, grouperSession.getSubject(), true);
    assertNull(analysis.getErrorMessage());

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject3 = SubjectFinder.findByIdAndSource("test.subject.3", "jdbc", true);
    Member member3 = MemberFinder.findBySubject(grouperSession, testSubject3, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(3, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member1));
    assertTrue(members.contains(member3));
  }

  /**
   * attributeCompare(affiliationCode != affiliationCodePrimary)
   * all subjects have at least one row where code != codePrimary
   */
  public void testAttributeCompareStringNotEquals() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    String script = "entity.hasRow('affiliation', 'attributeCompare(affiliationCode != affiliationCodePrimary)')";
    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), script);
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    // test analyze
    GrouperDataEngine grouperDataEngine = new GrouperDataEngine();
    grouperDataEngine.loadFieldsAndRows(GrouperConfig.retrieveConfig());
    GrouperJexlScriptAnalysis analysis = GrouperLoaderJexlScriptFullSync.analyzeJexlScriptHtml(
        grouperDataEngine, script, null, grouperSession.getSubject(), true);
    assertNull(analysis.getErrorMessage());

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);
    Subject testSubject3 = SubjectFinder.findByIdAndSource("test.subject.3", "jdbc", true);
    Member member3 = MemberFinder.findBySubject(grouperSession, testSubject3, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(4, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member1));
    assertTrue(members.contains(member2));
    assertTrue(members.contains(member3));
  }

  /**
   * attributeCompare(affiliationDeptNumber == affiliationDeptNumberPrimary)
   * sub0: 135==135 yes, sub1: 468==468 yes (null==null is false in SQL), sub2: 579!=580 no, sub3: 135==135 yes
   */
  public void testAttributeCompareIntegerEquals() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    String script = "entity.hasRow('affiliation', 'attributeCompare(affiliationDeptNumber == affiliationDeptNumberPrimary)')";
    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), script);
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    // test analyze
    GrouperDataEngine grouperDataEngine = new GrouperDataEngine();
    grouperDataEngine.loadFieldsAndRows(GrouperConfig.retrieveConfig());
    GrouperJexlScriptAnalysis analysis = GrouperLoaderJexlScriptFullSync.analyzeJexlScriptHtml(
        grouperDataEngine, script, null, grouperSession.getSubject(), true);
    assertNull(analysis.getErrorMessage());

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject3 = SubjectFinder.findByIdAndSource("test.subject.3", "jdbc", true);
    Member member3 = MemberFinder.findBySubject(grouperSession, testSubject3, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(3, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member1));
    assertTrue(members.contains(member3));
  }

  /**
   * attributeCompare(affiliationDeptNumber < affiliationDeptNumberPrimary)
   * sub0: 135<135 no, 246<200 no; sub1: null no, 468<468 no; sub2: 579<580 yes; sub3: 135<135 no, 246<100 no
   */
  public void testAttributeCompareIntegerLessThan() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    String script = "entity.hasRow('affiliation', 'attributeCompare(affiliationDeptNumber < affiliationDeptNumberPrimary)')";
    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), script);
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    // test analyze
    GrouperDataEngine grouperDataEngine = new GrouperDataEngine();
    grouperDataEngine.loadFieldsAndRows(GrouperConfig.retrieveConfig());
    GrouperJexlScriptAnalysis analysis = GrouperLoaderJexlScriptFullSync.analyzeJexlScriptHtml(
        grouperDataEngine, script, null, grouperSession.getSubject(), true);
    assertNull(analysis.getErrorMessage());

    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(1, members.size());

    assertTrue(members.contains(member2));
  }

  /**
   * GRP-7659: attributeCompare(affiliationCode < affiliationCodePrimary) compares the text
   * sub0: staff<staff no, alum<staff yes; sub1: stu<stu no, contr<staff yes; sub2: staff<fac no; sub3: fac<fac no, emer<staff yes
   */
  public void testAttributeCompareStringLessThan() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    String script = "entity.hasRow('affiliation', 'attributeCompare(affiliationCode < affiliationCodePrimary)')";
    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), script);
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    // test analyze
    GrouperDataEngine grouperDataEngine = new GrouperDataEngine();
    grouperDataEngine.loadFieldsAndRows(GrouperConfig.retrieveConfig());
    GrouperJexlScriptAnalysis analysis = GrouperLoaderJexlScriptFullSync.analyzeJexlScriptHtml(
        grouperDataEngine, script, null, grouperSession.getSubject(), true);
    assertNull(analysis.getErrorMessage());

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject3 = SubjectFinder.findByIdAndSource("test.subject.3", "jdbc", true);
    Member member3 = MemberFinder.findBySubject(grouperSession, testSubject3, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(3, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member1));
    assertTrue(members.contains(member3));
  }

  /**
   * GRP-7659: attributeCompare(affiliationCode > affiliationCodePrimary) compares the text
   * only sub2 has a row where the code is after the primary code: staff > fac
   */
  public void testAttributeCompareStringGreaterThan() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(),
        "entity.hasRow('affiliation', 'attributeCompare(affiliationCode > affiliationCodePrimary)')");
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(1, members.size());

    assertTrue(members.contains(member2));
  }

  /**
   * attributeCompare(affiliationDeptNumber - 1 <= affiliationDeptNumberPrimary)
   * sub0: 134<=135 yes; sub1: 467<=468 yes; sub2: 578<=580 yes; sub3: 134<=135 yes
   */
  public void testAttributeCompareIntegerWithMath() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    String script = "entity.hasRow('affiliation', 'attributeCompare(affiliationDeptNumber - 1 <= affiliationDeptNumberPrimary)')";
    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), script);
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    // test analyze
    GrouperDataEngine grouperDataEngine = new GrouperDataEngine();
    grouperDataEngine.loadFieldsAndRows(GrouperConfig.retrieveConfig());
    GrouperJexlScriptAnalysis analysis = GrouperLoaderJexlScriptFullSync.analyzeJexlScriptHtml(
        grouperDataEngine, script, null, grouperSession.getSubject(), true);
    assertNull(analysis.getErrorMessage());

    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    Subject testSubject1 = SubjectFinder.findByIdAndSource("test.subject.1", "jdbc", true);
    Member member1 = MemberFinder.findBySubject(grouperSession, testSubject1, true);
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);
    Subject testSubject3 = SubjectFinder.findByIdAndSource("test.subject.3", "jdbc", true);
    Member member3 = MemberFinder.findBySubject(grouperSession, testSubject3, true);

    Set<Member> members = testGroup.getMembers();
    assertEquals(4, members.size());

    assertTrue(members.contains(member0));
    assertTrue(members.contains(member1));
    assertTrue(members.contains(member2));
    assertTrue(members.contains(member3));
  }

  /**
   * test that analysis warns about unresolvable/deleted subjects matching the script
   */
  public void testAnalysisUnresolvableSubjectsWarning() {
    GrouperAbacTestHelper.setupDataFields();

    GrouperSession grouperSession = GrouperSession.startRootSession();

    Group testGroup = new GroupSave().assignName("test:testGroup").assignCreateParentStemsIfNotExist(true).save();

    AttributeDefName attributeDefNameMarker = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptMarker", true);
    AttributeDefName attributeDefNameScript = AttributeDefNameFinder.findByName("etc:attribute:abacJexlScript:grouperJexlScriptJexlScript", true);

    AttributeAssign attributeAssign = new AttributeAssignSave(grouperSession).assignOwnerGroup(testGroup)
        .assignAttributeDefName(attributeDefNameMarker).save();

    // this script matches test.subject.0 and test.subject.2 (the ones with active=true)
    String script = "entity.hasAttribute('active')";
    attributeAssign.getAttributeValueDelegate().assignValueString(attributeDefNameScript.getName(), script);
    GrouperLoader.runOnceByJobName(grouperSession, "CHANGE_LOG_changeLogTempToChangeLog");
    GrouperLoader.runOnceByJobName(GrouperSession.staticGrouperSession(), "OTHER_JOB_grouperLoaderJexlScriptFullSync");

    // first, analyze with all subjects resolvable - no warning expected
    GrouperDataEngine grouperDataEngine = new GrouperDataEngine();
    grouperDataEngine.loadFieldsAndRows(GrouperConfig.retrieveConfig());
    Subject loggedInSubject = grouperSession.getSubject();
    GrouperJexlScriptAnalysis analysis = GrouperLoaderJexlScriptFullSync.analyzeJexlScriptHtml(
        grouperDataEngine, script, null, loggedInSubject, true);
    assertNull(analysis.getErrorMessage());
    assertNull(analysis.getWarningMessage());

    // mark test.subject.0 as unresolvable in grouper_members
    Subject testSubject0 = SubjectFinder.findByIdAndSource("test.subject.0", "jdbc", true);
    Member member0 = MemberFinder.findBySubject(grouperSession, testSubject0, true);
    new GcDbAccess().sql("update grouper_members set subject_resolution_resolvable = 'F' where id = ?")
        .addBindVar(member0.getId()).executeSql();

    // analyze again - should now warn about 1 unresolvable subject
    analysis = GrouperLoaderJexlScriptFullSync.analyzeJexlScriptHtml(
        grouperDataEngine, script, null, loggedInSubject, true);
    assertNull(analysis.getErrorMessage());
    assertNotNull(analysis.getWarningMessage());
    assertTrue(analysis.getWarningMessage(), analysis.getWarningMessage().contains("1"));
    assertTrue(analysis.getWarningMessage(), analysis.getWarningMessage().contains("test.subject.0"));

    // also mark test.subject.2 as deleted
    Subject testSubject2 = SubjectFinder.findByIdAndSource("test.subject.2", "jdbc", true);
    Member member2 = MemberFinder.findBySubject(grouperSession, testSubject2, true);
    new GcDbAccess().sql("update grouper_members set subject_resolution_deleted = 'T' where id = ?")
        .addBindVar(member2.getId()).executeSql();

    // analyze again - should now warn about 2 unresolvable/deleted subjects
    analysis = GrouperLoaderJexlScriptFullSync.analyzeJexlScriptHtml(
        grouperDataEngine, script, null, loggedInSubject, true);
    assertNull(analysis.getErrorMessage());
    assertNotNull(analysis.getWarningMessage());
    assertTrue(analysis.getWarningMessage(), analysis.getWarningMessage().contains("2"));
    assertTrue(analysis.getWarningMessage(), analysis.getWarningMessage().contains("test.subject.0"));
    assertTrue(analysis.getWarningMessage(), analysis.getWarningMessage().contains("test.subject.2"));
  }

}
