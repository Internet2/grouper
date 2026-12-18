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
package edu.internet2.middleware.grouper.membership;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

import edu.internet2.middleware.grouper.FieldFinder;
import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Membership;
import edu.internet2.middleware.grouper.MembershipFinder;
import edu.internet2.middleware.grouper.MemberFinder;
import edu.internet2.middleware.grouper.app.loader.GrouperDaemonEnabledDisabledCheck;
import edu.internet2.middleware.grouper.audit.AuditEntry;
import edu.internet2.middleware.grouper.audit.AuditType;
import edu.internet2.middleware.grouper.audit.AuditTypeBuiltin;
import edu.internet2.middleware.grouper.audit.GrouperEngineBuiltin;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.helper.SubjectTestHelper;
import edu.internet2.middleware.grouper.hibernate.GrouperContext;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.grouper.privs.AccessPrivilege;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;
import edu.internet2.middleware.subject.Subject;
import junit.textui.TestRunner;

/**
 * Membership start (enabled) and end (disabled) dates are recorded in the audit log on every
 * path that sets them, the enabled/disabled daemon is labeled as itself, and the group summary
 * counts skip disabled memberships.
 */
public class MembershipDisabledDateAuditTest extends GrouperTest {

  /**
   *
   */
  public MembershipDisabledDateAuditTest() {
    super();
  }

  /**
   * @param name
   */
  public MembershipDisabledDateAuditTest(String name) {
    super(name);
  }

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new MembershipDisabledDateAuditTest("testDaemonDisableAuditedAsDaemonWithDates"));
  }

  /**
   * @param days from now, negative for the past
   * @return the time
   */
  private static Timestamp daysFromNow(int days) {
    return new Timestamp(System.currentTimeMillis() + days * 24L * 60L * 60L * 1000L);
  }

  /**
   * audit entries of this type for this group and subject, oldest first
   * @param auditTypeBuiltin
   * @param group
   * @param subject
   * @return the entries
   */
  private static List<AuditEntry> audits(AuditTypeBuiltin auditTypeBuiltin, Group group, Subject subject) {
    List<String> ids = new GcDbAccess().sql("select gae.id from grouper_audit_entry gae, grouper_audit_type gat "
        + "where gae.audit_type_id = gat.id and gat.audit_category = ? and gat.action_name = ? and gae.description like ? "
        + "order by gae.created_on")
        .addBindVar(auditTypeBuiltin.getAuditCategory()).addBindVar(auditTypeBuiltin.getActionName())
        .addBindVar("%group: " + group.getName() + ", subject: " + subject.getSourceId() + "." + subject.getId() + ",%")
        .selectList(String.class);
    List<AuditEntry> result = new ArrayList<AuditEntry>();
    for (String id : ids) {
      result.add(GrouperDAOFactory.getFactory().getAuditEntry().findById(id, true));
    }
    return result;
  }

  /**
   * the only audit entry of this type for this group and subject
   * @param auditTypeBuiltin
   * @param group
   * @param subject
   * @return the entry
   */
  private static AuditEntry onlyAudit(AuditTypeBuiltin auditTypeBuiltin, Group group, Subject subject) {
    List<AuditEntry> auditEntries = audits(auditTypeBuiltin, group, subject);
    assertEquals(auditTypeBuiltin + " audit entries for " + subject.getId(), 1, auditEntries.size());
    return auditEntries.get(0);
  }

  /**
   * @param timestamp
   * @return millis or null
   */
  private static Long millis(Timestamp timestamp) {
    return timestamp == null ? null : timestamp.getTime();
  }

  /**
   * adding a member with start and end dates (UI add member screen, WS addMember) records the
   * dates on the add audit entry: before the fix the add entry had no dates
   */
  public void testAddWithDatesAudited() {
    GrouperSession.startRootSession();
    Group group = new GroupSave().assignName("test:addWithDates").assignCreateParentStemsIfNotExist(true).save();

    Timestamp startDate = daysFromNow(-1);
    Timestamp endDate = daysFromNow(10);
    assertTrue(group.addOrEditMember(SubjectTestHelper.SUBJ1, false, true, startDate, endDate, false));

    AuditEntry auditEntry = onlyAudit(AuditTypeBuiltin.MEMBERSHIP_GROUP_ADD, group, SubjectTestHelper.SUBJ1);
    assertEquals(millis(startDate), auditEntry.retrieveIntValue(MembershipDateAudit.LABEL_ENABLED_TIME));
    assertEquals(millis(endDate), auditEntry.retrieveIntValue(MembershipDateAudit.LABEL_DISABLED_TIME));
    assertTrue(auditEntry.getDescription(), auditEntry.getDescription().contains(
        "disabledTime: " + MembershipDateAudit.formatTime(endDate)));
  }

  /**
   * a member added without dates gets the same add audit as before, with no dates
   */
  public void testAddWithoutDatesHasNoDates() {
    GrouperSession.startRootSession();
    Group group = new GroupSave().assignName("test:addWithoutDates").assignCreateParentStemsIfNotExist(true).save();
    group.addMember(SubjectTestHelper.SUBJ1);

    AuditEntry auditEntry = onlyAudit(AuditTypeBuiltin.MEMBERSHIP_GROUP_ADD, group, SubjectTestHelper.SUBJ1);
    assertNull(auditEntry.retrieveIntValue(MembershipDateAudit.LABEL_ENABLED_TIME));
    assertNull(auditEntry.retrieveIntValue(MembershipDateAudit.LABEL_DISABLED_TIME));
    assertFalse(auditEntry.getDescription(), auditEntry.getDescription().contains("disabledTime"));
  }

  /**
   * a bulk add with an end date (UI import of new members) writes one add audit entry per member,
   * each with the end date
   */
  public void testEachAddedMemberAuditedWithEndDate() {
    GrouperSession.startRootSession();
    Group group = new GroupSave().assignName("test:importWithEndDate").assignCreateParentStemsIfNotExist(true).save();

    Timestamp endDate = daysFromNow(10);
    Subject[] subjects = new Subject[] {SubjectTestHelper.SUBJ1, SubjectTestHelper.SUBJ2, SubjectTestHelper.SUBJ3};
    for (Subject subject : subjects) {
      // what UiV2GroupImport does for each new member
      group.internal_addMember(subject, Group.getDefaultList(), false, null, null, endDate);
    }

    for (Subject subject : subjects) {
      AuditEntry auditEntry = onlyAudit(AuditTypeBuiltin.MEMBERSHIP_GROUP_ADD, group, subject);
      assertEquals(subject.getId(), millis(endDate), auditEntry.retrieveIntValue(MembershipDateAudit.LABEL_DISABLED_TIME));
    }
  }

  /**
   * changing the end date on an existing member (UI edit membership, UI add member screen for an
   * existing member) records the old and new dates
   */
  public void testEditEndDateAuditedOldAndNew() {
    GrouperSession.startRootSession();
    Group group = new GroupSave().assignName("test:editEndDate").assignCreateParentStemsIfNotExist(true).save();
    group.addMember(SubjectTestHelper.SUBJ1);

    Timestamp endDate = daysFromNow(10);
    assertTrue(group.addOrEditMember(SubjectTestHelper.SUBJ1, false, true, null, endDate, false));

    AuditEntry auditEntry = onlyAudit(AuditTypeBuiltin.MEMBERSHIP_GROUP_UPDATE, group, SubjectTestHelper.SUBJ1);
    assertNull(auditEntry.retrieveIntValue(MembershipDateAudit.LABEL_DISABLED_TIME_OLD));
    assertEquals(millis(endDate), auditEntry.retrieveIntValue(MembershipDateAudit.LABEL_DISABLED_TIME));
    assertTrue(auditEntry.getDescription(), auditEntry.getDescription().contains(
        "disabledTime: null -> " + MembershipDateAudit.formatTime(endDate)));

    // change it again: the date that was set before is the old value
    Timestamp endDate2 = daysFromNow(20);
    assertTrue(group.addOrEditMember(SubjectTestHelper.SUBJ1, false, true, null, endDate2, false));
    List<AuditEntry> auditEntries = audits(AuditTypeBuiltin.MEMBERSHIP_GROUP_UPDATE, group, SubjectTestHelper.SUBJ1);
    assertEquals(2, auditEntries.size());
    assertEquals(millis(endDate), auditEntries.get(1).retrieveIntValue(MembershipDateAudit.LABEL_DISABLED_TIME_OLD));
    assertEquals(millis(endDate2), auditEntries.get(1).retrieveIntValue(MembershipDateAudit.LABEL_DISABLED_TIME));
  }

  /**
   * Membership.update() (UI import of existing members, WS, MembershipSave, rules, SCIM) records
   * the old and new dates
   */
  public void testMembershipUpdateAuditedOldAndNew() {
    GrouperSession rootSession = GrouperSession.startRootSession();
    Group group = new GroupSave().assignName("test:updateEndDate").assignCreateParentStemsIfNotExist(true).save();
    Timestamp endDate = daysFromNow(10);
    group.internal_addMember(SubjectTestHelper.SUBJ1, Group.getDefaultList(), false, null, null, endDate);

    Timestamp endDate2 = daysFromNow(20);
    Membership membership = MembershipFinder.findImmediateMembership(rootSession, group, SubjectTestHelper.SUBJ1, true);
    membership.setDisabledTime(endDate2);
    membership.update();

    AuditEntry auditEntry = onlyAudit(AuditTypeBuiltin.MEMBERSHIP_GROUP_UPDATE, group, SubjectTestHelper.SUBJ1);
    assertEquals(millis(endDate), auditEntry.retrieveIntValue(MembershipDateAudit.LABEL_DISABLED_TIME_OLD));
    assertEquals(millis(endDate2), auditEntry.retrieveIntValue(MembershipDateAudit.LABEL_DISABLED_TIME));
  }

  /**
   * the enabled/disabled daemon disabling a membership whose end date passed writes a delete entry
   * labeled with the daemon engine (not the loader), naming the end date, and puts the previous
   * engine back after it runs
   */
  public void testDaemonDisableAuditedAsDaemonWithDates() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    Group group = new GroupSave().assignName("test:daemonDisable").assignCreateParentStemsIfNotExist(true).save();
    group.addMember(SubjectTestHelper.SUBJ1);

    // end date in the past but still enabled, as if the time just passed
    Timestamp endDate = daysFromNow(-1);
    Membership membership = GrouperDAOFactory.getFactory().getMembership().findByGroupOwnerAndMemberAndFieldAndType(
        group.getUuid(), MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ1, true).getUuid(),
        Group.getDefaultList(), MembershipType.IMMEDIATE.getTypeString(), true, false);
    membership.setDisabledTime(endDate);
    membership.setEnabledDb("T");
    GrouperDAOFactory.getFactory().getMembership().update(membership);

    GrouperDaemonEnabledDisabledCheck.internal_clearCache();
    assertEquals(1, GrouperDaemonEnabledDisabledCheck.fixEnabledDisabled());
    assertFalse(group.hasMember(SubjectTestHelper.SUBJ1));

    AuditEntry auditEntry = onlyAudit(AuditTypeBuiltin.MEMBERSHIP_GROUP_DELETE, group, SubjectTestHelper.SUBJ1);
    assertEquals(GrouperEngineBuiltin.ENABLED_DISABLED.getGrouperEngine(), auditEntry.getGrouperEngine());
    assertEquals(millis(endDate), auditEntry.retrieveIntValue(MembershipDateAudit.LABEL_DISABLED_TIME));
    assertTrue(auditEntry.getDescription(), auditEntry.getDescription().startsWith(
        "Disabled membership by the enabled/disabled daemon, end date reached: group: " + group.getName()));

    assertEquals("previous engine restored", GrouperEngineBuiltin.JUNIT, GrouperContext.retrieveDefaultContext().getGrouperEngine());
  }

  /**
   * the enabled/disabled daemon enabling a membership whose start date was reached writes an add
   * entry labeled with the daemon engine, naming the start date
   */
  public void testDaemonEnableAuditedAsDaemonWithDates() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    Group group = new GroupSave().assignName("test:daemonEnable").assignCreateParentStemsIfNotExist(true).save();
    group.addMember(SubjectTestHelper.SUBJ1);

    // start date in the past but still disabled, as if the time just passed
    Timestamp startDate = daysFromNow(-1);
    Membership membership = GrouperDAOFactory.getFactory().getMembership().findByGroupOwnerAndMemberAndFieldAndType(
        group.getUuid(), MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ1, true).getUuid(),
        Group.getDefaultList(), MembershipType.IMMEDIATE.getTypeString(), true, false);
    membership.setEnabledTime(startDate);
    membership.setEnabledDb("F");
    GrouperDAOFactory.getFactory().getMembership().update(membership);

    GrouperDaemonEnabledDisabledCheck.internal_clearCache();
    assertEquals(1, GrouperDaemonEnabledDisabledCheck.fixEnabledDisabled());
    assertTrue(group.hasMember(SubjectTestHelper.SUBJ1));

    // the first add entry is the original add, the second is the daemon
    List<AuditEntry> auditEntries = audits(AuditTypeBuiltin.MEMBERSHIP_GROUP_ADD, group, SubjectTestHelper.SUBJ1);
    assertEquals(2, auditEntries.size());
    AuditEntry auditEntry = auditEntries.get(1);
    assertEquals(GrouperEngineBuiltin.ENABLED_DISABLED.getGrouperEngine(), auditEntry.getGrouperEngine());
    assertEquals(millis(startDate), auditEntry.retrieveIntValue(MembershipDateAudit.LABEL_ENABLED_TIME));
    assertTrue(auditEntry.getDescription(), auditEntry.getDescription().startsWith(
        "Enabled membership by the enabled/disabled daemon, start date reached: group: " + group.getName()));
  }

  /**
   * the group summary privilege counts skip a disabled privilege
   */
  public void testSummaryPrivilegeCountsSkipDisabled() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    Group group = new GroupSave().assignName("test:summaryCounts").assignCreateParentStemsIfNotExist(true).save();

    int directBefore = MembershipFinder.retrieveDirectPrivilegesCount(group.getId());
    int totalBefore = MembershipFinder.retrieveTotalPrivilegesCount(group.getId());

    group.grantPriv(SubjectTestHelper.SUBJ1, AccessPrivilege.READ, false);
    assertEquals(directBefore + 1, MembershipFinder.retrieveDirectPrivilegesCount(group.getId()));
    assertEquals(totalBefore + 1, MembershipFinder.retrieveTotalPrivilegesCount(group.getId()));

    Membership membership = GrouperDAOFactory.getFactory().getMembership().findByGroupOwnerAndMemberAndFieldAndType(
        group.getUuid(), MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ1, true).getUuid(),
        FieldFinder.find("readers", true), MembershipType.IMMEDIATE.getTypeString(), true, false);
    membership.setDisabledTime(daysFromNow(-1));
    GrouperDAOFactory.getFactory().getMembership().update(membership);
    assertFalse(membership.isEnabled());

    assertEquals(directBefore, MembershipFinder.retrieveDirectPrivilegesCount(group.getId()));
    assertEquals(totalBefore, MembershipFinder.retrieveTotalPrivilegesCount(group.getId()));
  }

  /**
   * AuditType.assignLabelInts() assigns int labels in order, and AuditEntry.assignIntValue() can
   * set the fifth one (it used to throw after setting it)
   */
  public void testAssignIntLabels() {
    AuditType auditType = new AuditType("testCategory", "testAction", null).assignLabelInts("a", "b", "c", "d", "e");
    assertEquals("a", auditType.getLabelInt01());
    assertEquals("e", auditType.getLabelInt05());

    AuditEntry auditEntry = new AuditEntry();
    auditEntry.assignIntValue(auditType, "e", 5L);
    assertEquals(Long.valueOf(5L), auditEntry.getInt05());
    auditEntry.assignIntValue(auditType, "b", 2L);
    assertEquals(Long.valueOf(2L), auditEntry.getInt02());
  }
}
