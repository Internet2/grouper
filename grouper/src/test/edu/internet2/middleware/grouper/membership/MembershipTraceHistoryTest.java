/*******************************************************************************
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
 ******************************************************************************/
package edu.internet2.middleware.grouper.membership;

import java.sql.Timestamp;
import java.util.List;
import java.util.Set;

import edu.internet2.middleware.grouper.Field;
import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupFinder;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GroupType;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Member;
import edu.internet2.middleware.grouper.MemberFinder;
import edu.internet2.middleware.grouper.app.loader.GrouperLoaderConfig;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningSettings;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.changeLog.ChangeLogTempToEntity;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.helper.SubjectTestHelper;
import edu.internet2.middleware.grouper.membership.MembershipTraceHistory.MembershipTraceFormerStep;
import edu.internet2.middleware.grouper.membership.MembershipTraceHistory.MembershipTraceTimelineEvent;
import edu.internet2.middleware.grouper.membership.MembershipTraceHistory.MembershipTraceTimelineEventType;
import edu.internet2.middleware.grouper.membership.MembershipTraceHistory.MembershipTraceTimelineMoment;
import edu.internet2.middleware.grouper.membership.MembershipTraceHistory.MembershipTraceTimelineState;
import edu.internet2.middleware.grouper.misc.GrouperDAOFactory;
import edu.internet2.middleware.grouper.pit.PITField;
import edu.internet2.middleware.grouper.pit.PITGroup;
import edu.internet2.middleware.grouper.pit.PITMember;
import edu.internet2.middleware.grouper.pit.PITMembershipView;
import edu.internet2.middleware.grouper.privs.AccessPrivilege;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSync;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncDao;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSyncMembership;
import junit.textui.TestRunner;

/**
 * the history part of a membership trace (moved from the UI trace screen): former membership and timeline
 * @author shilen
 */
public class MembershipTraceHistoryTest extends GrouperTest {

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new MembershipTraceHistoryTest("testTimelineFormerAsRoot"));
  }

  /**
   *
   */
  public MembershipTraceHistoryTest() {
    super();
  }

  /**
   * @param name
   */
  public MembershipTraceHistoryTest(String name) {
    super(name);
  }

  /** subject 0 was directly in this group */
  private Group inner;

  /** inner is in this group */
  private Group outer;

  /** outer is in this group, the traced group */
  private Group app;

  /** subject 0 is in this group, which is not on the path */
  private Group other;

  /**
   * subject 0 in inner, inner in outer, outer in app, then subject 0 removed from inner.  subject 1 is
   * still directly in app.  subject 0 is also in other, not on the path
   * @see GrouperTest#setUp()
   */
  @Override
  protected void setUp() {
    super.setUp();
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("groups.create.grant.all.read", "false");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("groups.create.grant.all.view", "false");

    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      this.inner = new GroupSave(grouperSession).assignName("test:traceHistory:inner").assignCreateParentStemsIfNotExist(true).save();
      this.outer = new GroupSave(grouperSession).assignName("test:traceHistory:outer").assignCreateParentStemsIfNotExist(true).save();
      this.app = new GroupSave(grouperSession).assignName("test:traceHistory:app").assignCreateParentStemsIfNotExist(true).save();
      this.other = new GroupSave(grouperSession).assignName("test:traceHistory:other").assignCreateParentStemsIfNotExist(true).save();

      this.other.addMember(SubjectTestHelper.SUBJ0);
      this.inner.addMember(SubjectTestHelper.SUBJ0);
      this.outer.addMember(this.inner.toSubject());
      this.app.addMember(this.outer.toSubject());
      this.app.addMember(SubjectTestHelper.SUBJ1);
      ChangeLogTempToEntity.convertRecords();

      this.inner.deleteMember(SubjectTestHelper.SUBJ0);
      ChangeLogTempToEntity.convertRecords();
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * as root: the former path is inner (ended), outer, app (both still current)
   */
  public void testFormerAsRoot() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(this.app)
          .assignSubject(SubjectTestHelper.SUBJ0).assignIncludeFormer(true).trace();

      assertFalse(membershipTrace.isHasMembership());
      assertEquals(0, membershipTrace.getPaths().size());
      assertFalse(membershipTrace.isFormerPathNotTraceable());

      List<MembershipTraceFormerStep> formerSteps = membershipTrace.getFormerSteps();
      assertNotNull(formerSteps);
      assertEquals(3, formerSteps.size());

      assertEquals(this.inner.getName(), formerSteps.get(0).getPitGroup().getName());
      assertNotNull("subject 0 left inner", formerSteps.get(0).getEndTime());

      assertEquals(this.outer.getName(), formerSteps.get(1).getPitGroup().getName());
      assertNull("inner is still in outer", formerSteps.get(1).getEndTime());

      assertEquals(this.app.getName(), formerSteps.get(2).getPitGroup().getName());
      assertNull("outer is still in app", formerSteps.get(2).getEndTime());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * subject 2 joins and leaves early, and only after that early joins late.  the point in time view still joins
   * the two (the membership ends before the group set starts), but subject 2 was never in late, so there is no
   * former path and no timeline
   */
  public void testFormerMembershipEndedBeforeGroupSetStarted() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      Group early = new GroupSave(grouperSession).assignName("test:traceHistory:early").assignCreateParentStemsIfNotExist(true).save();
      Group late = new GroupSave(grouperSession).assignName("test:traceHistory:late").assignCreateParentStemsIfNotExist(true).save();

      early.addMember(SubjectTestHelper.SUBJ2);
      ChangeLogTempToEntity.convertRecords();
      GrouperUtil.sleep(100);

      early.deleteMember(SubjectTestHelper.SUBJ2);
      ChangeLogTempToEntity.convertRecords();
      GrouperUtil.sleep(100);

      late.addMember(early.toSubject());
      ChangeLogTempToEntity.convertRecords();

      // the point in time view has the row, with its start after its end
      Member member = MemberFinder.findBySubject(grouperSession, SubjectTestHelper.SUBJ2, true);
      PITGroup latePITGroup = GrouperDAOFactory.getFactory().getPITGroup().findBySourceIdActive(late.getId(), true);
      PITMember pitMember = GrouperDAOFactory.getFactory().getPITMember().findBySourceIdActive(member.getId(), true);
      PITField pitField = GrouperDAOFactory.getFactory().getPITField().findBySourceIdActive(Group.getDefaultList().getId(), true);
      Set<PITMembershipView> pitMemberships = GrouperDAOFactory.getFactory().getPITMembershipView()
          .findAllByPITOwnerAndPITMemberAndPITField(latePITGroup.getId(), pitMember.getId(), pitField.getId(), null, null, null);
      boolean foundNonOverlapping = false;
      for (PITMembershipView pitMembership : pitMemberships) {
        if (pitMembership.getEndTime() != null && pitMembership.getStartTime().getTime() > pitMembership.getEndTime().getTime()) {
          foundNonOverlapping = true;
        }
      }
      assertTrue("the view should join the ended membership with the later group set", foundNonOverlapping);

      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(late)
          .assignSubject(SubjectTestHelper.SUBJ2).assignIncludeFormer(true).assignIncludeTimeline(true).trace();

      assertFalse(membershipTrace.isHasMembership());
      assertEquals(0, membershipTrace.getPaths().size());
      assertFalse(membershipTrace.isFormerPathNotTraceable());
      assertEquals(0, GrouperUtil.length(membershipTrace.getFormerSteps()));
      assertEquals(0, GrouperUtil.length(membershipTrace.getTimelineMoments()));
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * subject 4 joins stepA (in stepB), leaves stepA, then stepA leaves stepB, then subject 4 rejoins stepA.  the
   * former path in stepB shows the records of that path: subject 4 left stepA first, not the current membership
   */
  public void testFormerStepsAreThePathRecords() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      Group stepA = new GroupSave(grouperSession).assignName("test:traceHistory:stepA").assignCreateParentStemsIfNotExist(true).save();
      Group stepB = new GroupSave(grouperSession).assignName("test:traceHistory:stepB").assignCreateParentStemsIfNotExist(true).save();
      stepB.addMember(stepA.toSubject());
      stepA.addMember(SubjectTestHelper.SUBJ4);
      ChangeLogTempToEntity.convertRecords();
      GrouperUtil.sleep(100);

      // subject 4 loses stepB here
      stepA.deleteMember(SubjectTestHelper.SUBJ4);
      ChangeLogTempToEntity.convertRecords();
      GrouperUtil.sleep(100);

      stepB.deleteMember(stepA.toSubject());
      ChangeLogTempToEntity.convertRecords();
      GrouperUtil.sleep(100);

      stepA.addMember(SubjectTestHelper.SUBJ4);
      ChangeLogTempToEntity.convertRecords();

      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(stepB)
          .assignSubject(SubjectTestHelper.SUBJ4).assignIncludeFormer(true).trace();
      assertFalse(membershipTrace.isHasMembership());
      assertFalse(membershipTrace.isFormerPathNotTraceable());

      List<MembershipTraceFormerStep> formerSteps = membershipTrace.getFormerSteps();
      assertEquals(2, GrouperUtil.length(formerSteps));
      assertEquals(stepA.getName(), formerSteps.get(0).getPitGroup().getName());
      assertEquals(stepB.getName(), formerSteps.get(1).getPitGroup().getName());

      // the first membership in stepA ended, the current one is not part of this path
      assertNotNull("subject 4 left stepA", formerSteps.get(0).getEndTime());
      assertNotNull("stepA left stepB", formerSteps.get(1).getEndTime());
      assertTrue("subject 4 left stepA before stepA left stepB",
          formerSteps.get(0).getEndTime().getTime() < formerSteps.get(1).getEndTime().getTime());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * a deleted group recreated with the same id: READ on the new group does not show the old group's history, not
   * in a former path through it and not as timeline events.  root still sees it
   */
  public void testDeletedGroupRecreatedWithSameId() {
    String goneName = "test:traceHistory:gone";
    String goneId = null;
    long goneRecreatedTime = 0;
    Group parent = null;
    Group visible = null;
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      // subject 3 is in gone, gone is in parent, and subject 3 is also directly in visible
      Group gone = new GroupSave(grouperSession).assignName(goneName).assignCreateParentStemsIfNotExist(true).save();
      goneId = gone.getId();
      parent = new GroupSave(grouperSession).assignName("test:traceHistory:parent").assignCreateParentStemsIfNotExist(true).save();
      visible = new GroupSave(grouperSession).assignName("test:traceHistory:visible").assignCreateParentStemsIfNotExist(true).save();
      gone.addMember(SubjectTestHelper.SUBJ3);
      parent.addMember(gone.toSubject());
      visible.addMember(SubjectTestHelper.SUBJ3);
      ChangeLogTempToEntity.convertRecords();
      GrouperUtil.sleep(100);

      gone.delete();
      ChangeLogTempToEntity.convertRecords();
      GrouperUtil.sleep(100);

      // same id, new group, and subject 2 can read it, parent and visible
      Group recreated = new GroupSave(grouperSession).assignUuid(goneId).assignName(goneName).save();
      assertEquals(goneId, recreated.getId());
      goneRecreatedTime = recreated.getCreateTimeLong();
      ChangeLogTempToEntity.convertRecords();
      recreated.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);
      parent.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);
      visible.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);

      // root: the former path in parent goes through the old gone, and its events are in the timeline
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(parent)
          .assignSubject(SubjectTestHelper.SUBJ3).assignIncludeFormer(true).trace();
      assertEquals(2, GrouperUtil.length(membershipTrace.getFormerSteps()));
      assertFalse(membershipTrace.getFormerSteps().get(0).getPitGroup().isActive());

      membershipTrace = new MembershipTrace().assignGroup(visible)
          .assignSubject(SubjectTestHelper.SUBJ3).assignIncludeTimeline(true).trace();
      assertTrue("root sees the old group's events", hasOldGroupEvent(membershipTrace, goneId, goneRecreatedTime));
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

    grouperSession = GrouperSession.start(SubjectTestHelper.SUBJ2);
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(parent)
          .assignSubject(SubjectTestHelper.SUBJ3).assignIncludeFormer(true).trace();
      assertNull(membershipTrace.getFormerSteps());
      assertTrue("READ on the new gone does not open the old one", membershipTrace.isFormerPathNotTraceable());

      membershipTrace = new MembershipTrace().assignGroup(visible)
          .assignSubject(SubjectTestHelper.SUBJ3).assignIncludeTimeline(true).trace();
      assertTrue(GrouperUtil.length(membershipTrace.getTimelineMoments()) > 0);
      assertFalse("a reader of the new group does not see the old group's events",
          hasOldGroupEvent(membershipTrace, goneId, goneRecreatedTime));
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * @param membershipTrace
   * @param groupId
   * @param groupCreatedTime when the group with this id now was created
   * @return true if the timeline has a point in time event in the inactive group with this id, or a user audit
   * about this id from before the group was created
   */
  private static boolean hasOldGroupEvent(MembershipTrace membershipTrace, String groupId, long groupCreatedTime) {
    for (MembershipTraceTimelineMoment moment : GrouperUtil.nonNull(membershipTrace.getTimelineMoments())) {
      for (MembershipTraceTimelineEvent event : moment.getEvents()) {
        if (event.getPitGroup() != null && groupId.equals(event.getPitGroup().getSourceId()) && !event.getPitGroup().isActive()) {
          return true;
        }
        if (event.getAuditEntry() != null && groupId.equals(event.getAuditEntry().retrieveStringValue("groupId"))
            && event.getTime().getTime() < groupCreatedTime) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * a deleted group recreated with the same id before the change log runs: the old point in time group is still
   * active, but READ on the new group does not open it.  root still sees it
   */
  public void testRecreatedGroupBeforeChangeLog() {
    String goneId = null;
    Group visible = null;
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      Group gone = new GroupSave(grouperSession).assignName("test:traceHistory:gone").assignCreateParentStemsIfNotExist(true).save();
      goneId = gone.getId();
      visible = new GroupSave(grouperSession).assignName("test:traceHistory:visible").assignCreateParentStemsIfNotExist(true).save();
      gone.addMember(SubjectTestHelper.SUBJ3);
      visible.addMember(SubjectTestHelper.SUBJ3);
      ChangeLogTempToEntity.convertRecords();
      GrouperUtil.sleep(100);

      // deleted and recreated, and the change log has not run
      gone.delete();
      GrouperUtil.sleep(100);
      Group recreated = new GroupSave(grouperSession).assignUuid(goneId).assignName("test:traceHistory:gone").save();
      // subject 3 is in the new group too, so it is a current path when tracing it
      recreated.addMember(SubjectTestHelper.SUBJ3);
      recreated.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);
      visible.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);

      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(visible)
          .assignSubject(SubjectTestHelper.SUBJ3).assignIncludeTimeline(true).trace();
      assertTrue("root sees the old group, its point in time group is still active", hasPITGroupInTimeline(membershipTrace, goneId));

      membershipTrace = new MembershipTrace().assignGroup(recreated)
          .assignSubject(SubjectTestHelper.SUBJ3).assignIncludeTimeline(true).trace();
      assertTrue("root: the current path starts the timeline from the old group", hasPITGroupInTimeline(membershipTrace, goneId));
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

    grouperSession = GrouperSession.start(SubjectTestHelper.SUBJ2);
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(visible)
          .assignSubject(SubjectTestHelper.SUBJ3).assignIncludeTimeline(true).trace();
      assertTrue(GrouperUtil.length(membershipTrace.getTimelineMoments()) > 0);
      assertFalse("the new group has no point in time group yet, so any for its id is the old group's",
          hasPITGroupInTimeline(membershipTrace, goneId));

      // the recreated group itself: its current path does not start the timeline from the old group
      Group recreated = GroupFinder.findByUuid(goneId, true);
      membershipTrace = new MembershipTrace().assignGroup(recreated)
          .assignSubject(SubjectTestHelper.SUBJ3).assignIncludeTimeline(true).trace();
      assertTrue(membershipTrace.isHasMembership());
      assertFalse("no moment or state from the old group", hasPITGroupInTimeline(membershipTrace, goneId));
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * a deleted group recreated with the same id, and the change log has run for the delete but not for the new
   * group: an event in the new group does not show the state of the old group
   */
  public void testRecreatedGroupStateFallback() {
    String goneId = null;
    Group visible = null;
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      Group gone = new GroupSave(grouperSession).assignName("test:traceHistory:gone").assignCreateParentStemsIfNotExist(true).save();
      goneId = gone.getId();
      visible = new GroupSave(grouperSession).assignName("test:traceHistory:visible").assignCreateParentStemsIfNotExist(true).save();
      visible.addMember(SubjectTestHelper.SUBJ3);
      ChangeLogTempToEntity.convertRecords();

      gone.delete();
      ChangeLogTempToEntity.convertRecords();
      GrouperUtil.sleep(100);

      // the new group and an audited membership in it, and the change log has not run for them
      Group recreated = new GroupSave(grouperSession).assignUuid(goneId).assignName("test:traceHistory:gone").save();
      recreated.addMember(SubjectTestHelper.SUBJ3);
      recreated.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);
      visible.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);

      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(visible)
          .assignSubject(SubjectTestHelper.SUBJ3).assignIncludeTimeline(true)
          .assignTimelinePointInTime(false).assignTimelineProvisioning(false).trace();
      assertTrue("root gets the old group's state", hasPITGroupInTimeline(membershipTrace, goneId));
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

    grouperSession = GrouperSession.start(SubjectTestHelper.SUBJ2);
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(visible)
          .assignSubject(SubjectTestHelper.SUBJ3).assignIncludeTimeline(true)
          .assignTimelinePointInTime(false).assignTimelineProvisioning(false).trace();
      assertTrue(GrouperUtil.length(membershipTrace.getTimelineMoments()) > 0);
      assertFalse("no state for the old group", hasPITGroupInTimeline(membershipTrace, goneId));
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * @param membershipTrace
   * @param groupId
   * @return true if an event or a state in the timeline is about a point in time group with this source id
   */
  private static boolean hasPITGroupInTimeline(MembershipTrace membershipTrace, String groupId) {
    for (MembershipTraceTimelineMoment moment : GrouperUtil.nonNull(membershipTrace.getTimelineMoments())) {
      for (MembershipTraceTimelineEvent event : moment.getEvents()) {
        if (event.getPitGroup() != null && groupId.equals(event.getPitGroup().getSourceId())) {
          return true;
        }
      }
      for (MembershipTraceTimelineState state : moment.getStates()) {
        if (groupId.equals(state.getPitGroup().getSourceId())) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * the former path is only looked for when asked
   */
  public void testFormerNotAsked() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(this.app)
          .assignSubject(SubjectTestHelper.SUBJ0).trace();

      assertNull(membershipTrace.getFormerSteps());
      assertFalse(membershipTrace.isFormerPathNotTraceable());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * a current member has no former path, and a privilege trace never has one
   */
  public void testFormerOnlyWithoutCurrentPath() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(this.app)
          .assignSubject(SubjectTestHelper.SUBJ1).assignIncludeFormer(true).trace();
      assertTrue(membershipTrace.isHasMembership());
      assertNull(membershipTrace.getFormerSteps());
      assertFalse(membershipTrace.isFormerPathNotTraceable());

      membershipTrace = new MembershipTrace().assignGroup(this.app)
          .assignSubject(SubjectTestHelper.SUBJ0).assignField(AccessPrivilege.UPDATE.getField())
          .assignIncludeFormer(true).trace();
      assertNull(membershipTrace.getFormerSteps());
      assertFalse(membershipTrace.isFormerPathNotTraceable());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * a caller who can read every group on the former path sees it
   */
  public void testFormerCallerCanReadPath() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      this.app.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);
      this.outer.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);
      this.inner.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

    grouperSession = GrouperSession.start(SubjectTestHelper.SUBJ2);
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(this.app)
          .assignSubject(SubjectTestHelper.SUBJ0).assignIncludeFormer(true).trace();

      assertFalse(membershipTrace.isFormerPathNotTraceable());
      assertNotNull(membershipTrace.getFormerSteps());
      assertEquals(3, membershipTrace.getFormerSteps().size());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * a caller who cannot read one group on the former path sees none of it, and is told it is not shown
   */
  public void testFormerCallerCannotReadOneGroup() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      // not inner
      this.app.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);
      this.outer.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

    grouperSession = GrouperSession.start(SubjectTestHelper.SUBJ2);
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(this.app)
          .assignSubject(SubjectTestHelper.SUBJ0).assignIncludeFormer(true).trace();

      assertFalse(membershipTrace.isHasMembership());
      assertNull("nothing of the path is shown", membershipTrace.getFormerSteps());
      assertTrue(membershipTrace.isFormerPathNotTraceable());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * as root, the timeline of the former path: everything happened within seconds, so one moment.  it has the
   * point in time starts and ends of subject 0's memberships, including other (not on the path), and the states
   */
  public void testTimelineFormerAsRoot() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(this.app)
          .assignSubject(SubjectTestHelper.SUBJ0).assignIncludeFormer(true).assignIncludeTimeline(true).trace();

      List<MembershipTraceTimelineMoment> moments = membershipTrace.getTimelineMoments();
      assertNotNull(moments);
      assertEquals(1, moments.size());
      MembershipTraceTimelineMoment moment = moments.get(0);

      assertTrue(hasEvent(moment, MembershipTraceTimelineEventType.POINT_IN_TIME_MEMBERSHIP_START, this.inner));
      assertTrue(hasEvent(moment, MembershipTraceTimelineEventType.POINT_IN_TIME_MEMBERSHIP_END, this.inner));
      assertTrue(hasEvent(moment, MembershipTraceTimelineEventType.POINT_IN_TIME_MEMBERSHIP_START, this.app));
      assertTrue(hasEvent(moment, MembershipTraceTimelineEventType.POINT_IN_TIME_MEMBERSHIP_END, this.app));
      assertTrue("root sees groups off the path", hasEvent(moment, MembershipTraceTimelineEventType.POINT_IN_TIME_MEMBERSHIP_START, this.other));

      // events by time
      for (int i = 1; i < moment.getEvents().size(); i++) {
        assertTrue(moment.getEvents().get(i - 1).getTime().getTime() <= moment.getEvents().get(i).getTime().getTime());
      }

      // after the moment subject 0 is in other, not in the path groups
      assertEquals(Boolean.FALSE, state(moment, this.inner));
      assertEquals(Boolean.FALSE, state(moment, this.outer));
      assertEquals(Boolean.FALSE, state(moment, this.app));
      assertEquals("a group an event names gets a state", Boolean.TRUE, state(moment, this.other));
      assertFalse(membershipTrace.isTimelineOlderMomentsNotShown());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * subject 0 added to and removed from inner in 12 different seconds: the timeline stops at 11 moments and says
   * older ones were left out
   */
  public void testTimelineOlderMomentsNotShown() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      // moments are by the second
      for (int i = 0; i < 6; i++) {
        GrouperUtil.sleep(1100);
        this.inner.addMember(SubjectTestHelper.SUBJ0);
        ChangeLogTempToEntity.convertRecords();
        GrouperUtil.sleep(1100);
        this.inner.deleteMember(SubjectTestHelper.SUBJ0);
        ChangeLogTempToEntity.convertRecords();
      }

      // no event range, so moments a second apart are not combined
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(this.app)
          .assignSubject(SubjectTestHelper.SUBJ0).assignIncludeFormer(true).assignIncludeTimeline(true)
          .assignTimelineEventsTimeRangeInSeconds(0).trace();

      assertEquals(11, membershipTrace.getTimelineMoments().size());
      assertTrue(membershipTrace.isTimelineOlderMomentsNotShown());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * the user audit events are for the members list only: a custom list can need more than READ to read, so its
   * membership changes are not in the timeline, not even for root
   */
  public void testTimelineUserAuditMembersListOnly() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      // subject 0 is added to a custom list of inner (read needs ADMIN), near the moment subject 0 left inner
      GroupType groupType = GroupType.createType(grouperSession, "traceHistoryType");
      Field customList = groupType.addList(grouperSession, "traceHistoryList", AccessPrivilege.ADMIN, AccessPrivilege.ADMIN);
      this.inner.addType(groupType);
      this.inner.addMember(SubjectTestHelper.SUBJ0, customList);

      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(this.app)
          .assignSubject(SubjectTestHelper.SUBJ0).assignIncludeFormer(true).assignIncludeTimeline(true)
          .assignTimelinePointInTime(false).assignTimelineProvisioning(false).trace();

      List<MembershipTraceTimelineMoment> moments = membershipTrace.getTimelineMoments();
      assertEquals(1, GrouperUtil.length(moments));

      boolean foundMembersListAudit = false;
      for (MembershipTraceTimelineEvent event : moments.get(0).getEvents()) {
        assertNotNull(event.getAuditEntry());
        String fieldId = event.getAuditEntry().retrieveStringValue("fieldId");
        assertFalse("custom list audit in the timeline", customList.getId().equals(fieldId));
        if (Group.getDefaultList().getId().equals(fieldId)) {
          foundMembersListAudit = true;
        }
      }
      assertTrue("the members list add and delete are still there", foundMembersListAudit);
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * the timeline is only built when asked, and its event types can be turned off
   */
  public void testTimelineOptions() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(this.app)
          .assignSubject(SubjectTestHelper.SUBJ0).assignIncludeFormer(true).trace();
      assertNull(membershipTrace.getTimelineMoments());

      membershipTrace = new MembershipTrace().assignGroup(this.app)
          .assignSubject(SubjectTestHelper.SUBJ0).assignIncludeFormer(true).assignIncludeTimeline(true)
          .assignTimelinePointInTime(false).assignTimelineUserAudit(false).assignTimelineProvisioning(false).trace();
      assertEquals(1, membershipTrace.getTimelineMoments().size());
      MembershipTraceTimelineMoment moment = membershipTrace.getTimelineMoments().get(0);
      assertEquals(0, moment.getEvents().size());
      assertNull("no events, so no groups off the path", state(moment, this.other));
      assertEquals(Boolean.FALSE, state(moment, this.app));

      // a privilege trace has no timeline
      membershipTrace = new MembershipTrace().assignGroup(this.app)
          .assignSubject(SubjectTestHelper.SUBJ0).assignField(AccessPrivilege.UPDATE.getField())
          .assignIncludeTimeline(true).trace();
      assertNull(membershipTrace.getTimelineMoments());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * the timeline of a current path: subject 1 is directly in app
   */
  public void testTimelineCurrentPath() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(this.app)
          .assignSubject(SubjectTestHelper.SUBJ1).assignIncludeTimeline(true).trace();

      assertEquals(1, membershipTrace.getPaths().size());
      List<MembershipTraceTimelineMoment> moments = membershipTrace.getTimelineMoments();
      assertEquals(1, moments.size());
      assertTrue(hasEvent(moments.get(0), MembershipTraceTimelineEventType.POINT_IN_TIME_MEMBERSHIP_START, this.app));
      assertEquals(Boolean.TRUE, state(moments.get(0), this.app));
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * a caller who can read the path groups but not other: other's events and state are left out, the rest is there
   */
  public void testTimelineCallerCannotReadEventGroup() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      this.app.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);
      this.outer.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);
      this.inner.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

    grouperSession = GrouperSession.start(SubjectTestHelper.SUBJ2);
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(this.app)
          .assignSubject(SubjectTestHelper.SUBJ0).assignIncludeFormer(true).assignIncludeTimeline(true).trace();

      List<MembershipTraceTimelineMoment> moments = membershipTrace.getTimelineMoments();
      assertEquals(1, moments.size());
      MembershipTraceTimelineMoment moment = moments.get(0);

      assertTrue(hasEvent(moment, MembershipTraceTimelineEventType.POINT_IN_TIME_MEMBERSHIP_START, this.inner));
      assertFalse(hasEvent(moment, MembershipTraceTimelineEventType.POINT_IN_TIME_MEMBERSHIP_START, this.other));
      assertNull(state(moment, this.other));
      assertEquals(Boolean.FALSE, state(moment, this.inner));

      // the user audits too: subject 0 added to and removed from inner, but not added to other
      assertTrue(hasAuditEvent(moment, MembershipTraceTimelineEventType.USER_AUDIT_DELETE_MEMBERSHIP, this.inner));
      assertFalse(hasAuditEvent(moment, MembershipTraceTimelineEventType.USER_AUDIT_ADD_MEMBERSHIP, this.other));
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * provisioning events: a caller sees them only for a target they can view, in a group they can READ, and not for
   * a sync membership that started before the group was created (a deleted group with the same id).  root sees all
   */
  public void testTimelineProvisioning() {
    try {
      timelineProvisioning();
    } finally {
      // the targets are cached for minutes: don't leave these test targets for the next tests
      GrouperProvisioningSettings.clearTargetsCache();
    }
  }

  /**
   * the body of testTimelineProvisioning
   */
  private void timelineProvisioning() {
    // two targets: subject 2 can view one (through a viewers group), not the other
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("provisioner.traceVisible.class",
        "edu.internet2.middleware.grouper.app.sqlProvisioning.SqlProvisioner");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("provisioner.traceVisible.groupAllowedToView",
        "test:traceHistory:provisioningViewers");
    GrouperLoaderConfig.retrieveConfig().propertiesOverrideMap().put("provisioner.traceHidden.class",
        "edu.internet2.middleware.grouper.app.sqlProvisioning.SqlProvisioner");
    GrouperProvisioningSettings.clearTargetsCache();

    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      Group viewers = new GroupSave(grouperSession).assignName("test:traceHistory:provisioningViewers").assignCreateParentStemsIfNotExist(true).save();
      viewers.addMember(SubjectTestHelper.SUBJ2);
      this.other.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);
      this.outer.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);

      // in the window of the moment subject 0 joined other (setUp, seconds ago), and after the groups were created
      // (setUp may have run less than a second ago)
      long now = System.currentTimeMillis();
      Timestamp start = new Timestamp(now + 1000);
      Timestamp end = new Timestamp(now + 2000);

      // shown to subject 2: viewable target, other is readable
      addSyncMembership("traceVisible", this.other, start, end);
      // not shown: subject 2 cannot READ inner
      addSyncMembership("traceVisible", this.inner, start, end);
      // not shown: subject 2 cannot view the target
      addSyncMembership("traceHidden", this.other, start, end);
      // not shown: provisioned before outer was created, so it is about an older group with the same id
      addSyncMembership("traceVisible", this.outer, new Timestamp(this.outer.getCreateTimeLong() - 1000), end);

      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(this.other).assignSubject(SubjectTestHelper.SUBJ0)
          .assignIncludeTimeline(true).assignTimelineUserAudit(false).assignTimelinePointInTime(false).trace();
      assertTrue(hasProvisioningEvent(membershipTrace, MembershipTraceTimelineEventType.PROVISIONING_IN_TARGET_START, "traceVisible", this.other));
      assertTrue(hasProvisioningEvent(membershipTrace, MembershipTraceTimelineEventType.PROVISIONING_IN_TARGET_END, "traceVisible", this.other));
      assertTrue("root sees every row", hasProvisioningEvent(membershipTrace, MembershipTraceTimelineEventType.PROVISIONING_IN_TARGET_END, "traceVisible", this.inner));
      assertTrue(hasProvisioningEvent(membershipTrace, MembershipTraceTimelineEventType.PROVISIONING_IN_TARGET_END, "traceHidden", this.other));
      assertTrue(hasProvisioningEvent(membershipTrace, MembershipTraceTimelineEventType.PROVISIONING_IN_TARGET_END, "traceVisible", this.outer));
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

    grouperSession = GrouperSession.start(SubjectTestHelper.SUBJ2);
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(this.other).assignSubject(SubjectTestHelper.SUBJ0)
          .assignIncludeTimeline(true).assignTimelineUserAudit(false).assignTimelinePointInTime(false).trace();
      assertTrue(hasProvisioningEvent(membershipTrace, MembershipTraceTimelineEventType.PROVISIONING_IN_TARGET_START, "traceVisible", this.other));
      assertTrue(hasProvisioningEvent(membershipTrace, MembershipTraceTimelineEventType.PROVISIONING_IN_TARGET_END, "traceVisible", this.other));
      assertFalse("cannot READ inner", hasProvisioningEvent(membershipTrace, null, "traceVisible", this.inner));
      assertFalse("cannot view the target", hasProvisioningEvent(membershipTrace, null, "traceHidden", this.other));
      assertFalse("before outer was created", hasProvisioningEvent(membershipTrace, null, "traceVisible", this.outer));
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * store a sync membership of subject 0 in a group for a provisioner
   * @param provisionerName
   * @param group
   * @param inTargetStart
   * @param inTargetEnd
   */
  private static void addSyncMembership(String provisionerName, Group group, Timestamp inTargetStart, Timestamp inTargetEnd) {
    Member member = MemberFinder.findBySubject(GrouperSession.staticGrouperSession(), SubjectTestHelper.SUBJ0, true);
    GcGrouperSync gcGrouperSync = GcGrouperSyncDao.retrieveOrCreateByProvisionerName(null, provisionerName);
    gcGrouperSync.getGcGrouperSyncGroupDao().groupRetrieveOrCreateByGroupId(group.getId());
    gcGrouperSync.getGcGrouperSyncMemberDao().memberRetrieveOrCreateByMemberId(member.getId());
    GcGrouperSyncMembership gcGrouperSyncMembership = gcGrouperSync.getGcGrouperSyncMembershipDao()
        .membershipRetrieveOrCreateByGroupIdAndMemberId(group.getId(), member.getId());
    gcGrouperSyncMembership.setInTarget(false);
    gcGrouperSyncMembership.setInTargetStart(inTargetStart);
    gcGrouperSyncMembership.setInTargetEnd(inTargetEnd);
    gcGrouperSync.getGcGrouperSyncDao().storeAllObjects();
  }

  /**
   * @param membershipTrace
   * @param type the event type, or null for either provisioning type
   * @param provisionerName
   * @param group
   * @return true if the timeline has a provisioning event of this type for this provisioner and group
   */
  private static boolean hasProvisioningEvent(MembershipTrace membershipTrace, MembershipTraceTimelineEventType type,
      String provisionerName, Group group) {
    for (MembershipTraceTimelineMoment moment : GrouperUtil.nonNull(membershipTrace.getTimelineMoments())) {
      for (MembershipTraceTimelineEvent event : moment.getEvents()) {
        GcGrouperSyncMembership gcGrouperSyncMembership = event.getGcGrouperSyncMembership();
        if (gcGrouperSyncMembership == null || (type != null && event.getType() != type)) {
          continue;
        }
        if (provisionerName.equals(gcGrouperSyncMembership.getGrouperSync().getProvisionerName())
            && group.getId().equals(gcGrouperSyncMembership.getGrouperSyncGroup().getGroupId())) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * @param moment
   * @param type
   * @param group
   * @return true if the moment has a user audit event of this type about this group
   */
  private static boolean hasAuditEvent(MembershipTraceTimelineMoment moment, MembershipTraceTimelineEventType type, Group group) {
    for (MembershipTraceTimelineEvent event : moment.getEvents()) {
      if (event.getType() == type && event.getAuditEntry() != null
          && group.getId().equals(event.getAuditEntry().retrieveStringValue("groupId"))) {
        return true;
      }
    }
    return false;
  }

  /**
   * a caller who cannot read a group on the former path gets no timeline moments: there are no groups to build
   * them from
   */
  public void testTimelineFormerNotTraceable() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      this.app.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);
      this.outer.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

    grouperSession = GrouperSession.start(SubjectTestHelper.SUBJ2);
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(this.app)
          .assignSubject(SubjectTestHelper.SUBJ0).assignIncludeFormer(true).assignIncludeTimeline(true).trace();

      assertTrue(membershipTrace.isFormerPathNotTraceable());
      assertNotNull(membershipTrace.getTimelineMoments());
      assertEquals(0, membershipTrace.getTimelineMoments().size());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * @param moment
   * @param type
   * @param group
   * @return true if the moment has a point in time event of this type for the group
   */
  private static boolean hasEvent(MembershipTraceTimelineMoment moment, MembershipTraceTimelineEventType type, Group group) {
    for (MembershipTraceTimelineEvent event : moment.getEvents()) {
      if (event.getType() == type && event.getPitGroup() != null && event.getPitGroup().getName().equals(group.getName())) {
        return true;
      }
    }
    return false;
  }

  /**
   * @param moment
   * @param group
   * @return whether the subject was in the group at the end of the moment, null if the group has no state
   */
  private static Boolean state(MembershipTraceTimelineMoment moment, Group group) {
    for (MembershipTraceTimelineState state : moment.getStates()) {
      if (state.getPitGroup().getName().equals(group.getName())) {
        return state.isMember();
      }
    }
    return null;
  }
}
