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

import java.util.ArrayList;
import java.util.List;

import edu.internet2.middleware.grouper.Field;
import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GroupType;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.MembershipSave;
import edu.internet2.middleware.grouper.SubjectFinder;
import edu.internet2.middleware.grouper.abac.GrouperAbacScriptedGroup;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.exception.InsufficientPrivilegeException;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.helper.SubjectTestHelper;
import edu.internet2.middleware.grouper.membership.MembershipTrace.MembershipTracePath;
import edu.internet2.middleware.grouper.membership.MembershipTrace.MembershipTraceStep;
import edu.internet2.middleware.grouper.misc.CompositeType;
import edu.internet2.middleware.grouper.privs.AccessPrivilege;
import edu.internet2.middleware.grouper.privs.PrivilegeHelper;
import junit.textui.TestRunner;

/**
 * test {@link MembershipTrace}: paths through nested groups and a composite, what a caller who cannot read
 * every group sees, privileges (implied and granted to everyone), and scripted groups
 * @author shilen
 */
public class MembershipTraceTest extends GrouperTest {

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(MembershipTraceTest.class);
  }

  /**
   *
   */
  public MembershipTraceTest() {
    super();
  }

  /**
   * @param name
   */
  public MembershipTraceTest(String name) {
    super(name);
  }

  /** subject 0 is directly in this group */
  private Group staff;

  /** subject 0 is in this group directly, through staff, and through hidden */
  private Group dept;

  /** subject 0 is in this group, which subject 2 cannot read */
  private Group hidden;

  /** right factor of the composite, empty */
  private Group contractors;

  /** dept minus contractors */
  private Group appUsers;

  /** staff is in dept until this time */
  private long staffInDeptUntil;

  /**
   * @see GrouperTest#setUp()
   */
  @Override
  protected void setUp() {
    super.setUp();
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("groups.create.grant.all.read", "false");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("groups.create.grant.all.view", "false");

    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      // the first run of the consumer starts at the end of the change log, so run it before making changes
      runCompositeMembershipChangeLogConsumer();

      this.staff = new GroupSave(grouperSession).assignName("test:trace:staff").assignCreateParentStemsIfNotExist(true).save();
      this.dept = new GroupSave(grouperSession).assignName("test:trace:dept").assignCreateParentStemsIfNotExist(true).save();
      this.hidden = new GroupSave(grouperSession).assignName("test:trace:hidden").assignCreateParentStemsIfNotExist(true).save();
      this.contractors = new GroupSave(grouperSession).assignName("test:trace:contractors").assignCreateParentStemsIfNotExist(true).save();
      this.appUsers = new GroupSave(grouperSession).assignName("test:trace:appUsers").assignCreateParentStemsIfNotExist(true).save();

      this.staff.addMember(SubjectTestHelper.SUBJ0);
      this.hidden.addMember(SubjectTestHelper.SUBJ0);
      this.dept.addMember(SubjectTestHelper.SUBJ0);
      // staff is in dept until a date in the future
      this.staffInDeptUntil = System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000;
      new MembershipSave().assignGroup(this.dept).assignSubject(this.staff.toSubject())
        .assignImmediateMshipDisabledTime(this.staffInDeptUntil).save();
      this.dept.addMember(this.hidden.toSubject());
      this.appUsers.addCompositeMember(CompositeType.COMPLEMENT, this.dept, this.contractors);

      // subject 2 can read the path groups except hidden, and cannot view contractors
      this.appUsers.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);
      this.dept.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);
      this.staff.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);

      // needs an open session
      runCompositeMembershipChangeLogConsumer();
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * every path, as root: direct in dept, through staff, through hidden, each then the composite
   */
  public void testMembershipAsRoot() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(this.appUsers)
          .assignSubject(SubjectTestHelper.SUBJ0).trace();

      assertFalse(membershipTrace.isPrivilegeTrace());
      assertTrue(membershipTrace.isHasMembership());
      assertEquals(0, membershipTrace.getPathsHiddenCount());
      assertEquals(3, membershipTrace.getPaths().size());

      List<String> pathStrings = pathStrings(membershipTrace);
      assertTrue(pathStrings.toString(), pathStrings.contains("test:trace:dept > test:trace:appUsers"));
      assertTrue(pathStrings.toString(), pathStrings.contains("test:trace:staff > test:trace:dept > test:trace:appUsers"));
      assertTrue(pathStrings.toString(), pathStrings.contains("test:trace:hidden > test:trace:dept > test:trace:appUsers"));

      for (MembershipTracePath path : membershipTrace.getPaths()) {
        MembershipTraceStep compositeStep = path.getSteps().get(path.getSteps().size() - 1);
        assertTrue(compositeStep.isComposite());
        assertEquals(CompositeType.COMPLEMENT, compositeStep.getCompositeType());
        assertTrue(compositeStep.isPathThroughLeftFactor());
        assertFalse(compositeStep.isOtherFactorHidden());
        assertEquals("test:trace:contractors", compositeStep.getOtherFactor().getName());
        assertFalse(path.getSteps().get(0).isComposite());
        assertFalse(path.getSteps().get(0).isScriptedGroup());
        assertEquals(0, path.getFields().size());
        assertNull(compositeStep.getDisabledTime());

        // only the staff to dept membership has a date
        if (pathString(path).startsWith("test:trace:staff")) {
          assertNull(path.getSteps().get(0).getDisabledTime());
          assertEquals(this.staffInDeptUntil, path.getSteps().get(1).getDisabledTime().getTime());
        } else {
          assertNull(path.getSteps().get(1).getDisabledTime());
        }
      }
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * a caller who cannot read hidden gets that path counted, and cannot see the other factor
   */
  public void testMembershipAsLimitedCaller() {
    GrouperSession grouperSession = GrouperSession.start(SubjectTestHelper.SUBJ2);
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(this.appUsers)
          .assignSubject(SubjectTestHelper.SUBJ0).trace();

      assertTrue(membershipTrace.isHasMembership());
      assertEquals(1, membershipTrace.getPathsHiddenCount());
      assertEquals(2, membershipTrace.getPaths().size());

      List<String> pathStrings = pathStrings(membershipTrace);
      assertFalse(pathStrings.toString(), pathStrings.toString().contains("test:trace:hidden"));

      for (MembershipTracePath path : membershipTrace.getPaths()) {
        MembershipTraceStep compositeStep = path.getSteps().get(path.getSteps().size() - 1);
        assertTrue(compositeStep.isComposite());
        assertTrue(compositeStep.isOtherFactorHidden());
        assertNull(compositeStep.getOtherFactor());
      }
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * tracing members needs READ, tracing a privilege needs ADMIN
   */
  public void testAccess() {
    GrouperSession grouperSession = GrouperSession.start(SubjectTestHelper.SUBJ3);
    try {
      new MembershipTrace().assignGroup(this.appUsers).assignSubject(SubjectTestHelper.SUBJ0).trace();
      fail("subject 3 cannot read the group");
    } catch (InsufficientPrivilegeException ipe) {
      // good
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

    grouperSession = GrouperSession.start(SubjectTestHelper.SUBJ2);
    try {
      new MembershipTrace().assignGroup(this.appUsers).assignSubject(SubjectTestHelper.SUBJ0)
        .assignField(AccessPrivilege.UPDATE.getField()).trace();
      fail("subject 2 can read but not admin the group");
    } catch (InsufficientPrivilegeException ipe) {
      // good
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * the caller can read the composite but not its factor: the analysis cannot find a path, but the subject is
   * still a member
   */
  public void testMemberThroughUnreadableFactor() {
    Group hiddenApp = null;
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      hiddenApp = new GroupSave(grouperSession).assignName("test:trace:hiddenApp").assignCreateParentStemsIfNotExist(true).save();
      hiddenApp.addCompositeMember(CompositeType.COMPLEMENT, this.hidden, this.contractors);
      hiddenApp.grantPriv(SubjectTestHelper.SUBJ2, AccessPrivilege.READ, false);

      // needs an open session
      runCompositeMembershipChangeLogConsumer();
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

    grouperSession = GrouperSession.start(SubjectTestHelper.SUBJ2);
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(hiddenApp)
          .assignSubject(SubjectTestHelper.SUBJ0).trace();
      assertTrue(membershipTrace.isHasMembership());
      assertEquals(0, membershipTrace.getPaths().size());
      assertTrue(membershipTrace.isPathsNotTraceable());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * a sysadmin has every privilege without a path
   */
  public void testSysadminPrivilegeWithoutPath() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      Group wheel = new GroupSave(grouperSession).assignName("test:trace:wheel").assignCreateParentStemsIfNotExist(true).save();
      wheel.addMember(SubjectTestHelper.SUBJ5);
      GrouperConfig.retrieveConfig().propertiesOverrideMap().put("groups.wheel.use", "true");
      GrouperConfig.retrieveConfig().propertiesOverrideMap().put("groups.wheel.group", wheel.getName());
      // the cache key is the subject, not the wheel group, so an earlier test could have cached not a sysadmin
      PrivilegeHelper.wheelMemberCacheClear();

      // a session reads the wheel config when its access resolver is built, so trace in a new session
      GrouperSession.stopQuietly(grouperSession);
      grouperSession = GrouperSession.startRootSession();

      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(this.appUsers)
          .assignSubject(SubjectTestHelper.SUBJ5).assignField(AccessPrivilege.UPDATE.getField()).trace();
      assertTrue(membershipTrace.isHasMembership());
      assertEquals(0, membershipTrace.getPaths().size());
      assertTrue(membershipTrace.isPathsNotTraceable());
    } finally {
      // do not leave subject 5 cached as a sysadmin for later tests
      GrouperConfig.retrieveConfig().propertiesOverrideMap().remove("groups.wheel.use");
      GrouperConfig.retrieveConfig().propertiesOverrideMap().remove("groups.wheel.group");
      PrivilegeHelper.wheelMemberCacheClear();
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * all paths are counted, only maxPaths are returned
   */
  public void testMaxPaths() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(this.appUsers)
          .assignSubject(SubjectTestHelper.SUBJ0).assignMaxPaths(1).trace();
      assertEquals(3, membershipTrace.getPathsVisibleCount());
      assertEquals(1, membershipTrace.getPaths().size());
      assertFalse(membershipTrace.isPathsNotTraceable());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * not a member: no paths
   */
  public void testNotMember() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(this.appUsers)
          .assignSubject(SubjectTestHelper.SUBJ4).trace();
      assertFalse(membershipTrace.isHasMembership());
      assertFalse(membershipTrace.isPathsNotTraceable());
      assertEquals(0, membershipTrace.getPaths().size());
      assertEquals(0, membershipTrace.getPathsHiddenCount());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * a privilege through a group, implied by a higher one, and one granted to everyone
   */
  public void testPrivilege() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      Group privGroup = new GroupSave(grouperSession).assignName("test:trace:privGroup").assignCreateParentStemsIfNotExist(true).save();
      privGroup.grantPriv(this.staff.toSubject(), AccessPrivilege.ADMIN, false);
      privGroup.grantPriv(SubjectFinder.findAllSubject(), AccessPrivilege.OPTIN, false);

      // update is implied by admin, which staff has
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(privGroup)
          .assignSubject(SubjectTestHelper.SUBJ0).assignField(AccessPrivilege.UPDATE.getField()).trace();
      assertTrue(membershipTrace.isPrivilegeTrace());
      assertTrue(membershipTrace.isHasMembership());
      assertEquals(1, membershipTrace.getPaths().size());
      MembershipTracePath path = membershipTrace.getPaths().get(0);
      assertFalse(path.isEveryEntity());
      assertTrue(path.getFields().contains(AccessPrivilege.ADMIN.getField()));
      assertTrue(path.getFieldsIncludingImplied().contains(AccessPrivilege.UPDATE.getField()));
      assertEquals("test:trace:staff > test:trace:privGroup", pathString(path));
      assertFalse(path.getSteps().get(0).isPrivilege());
      assertTrue(path.getSteps().get(1).isPrivilege());

      // optin is granted to everyone
      membershipTrace = new MembershipTrace().assignGroup(privGroup)
          .assignSubject(SubjectTestHelper.SUBJ4).assignField(AccessPrivilege.OPTIN.getField()).trace();
      assertTrue(membershipTrace.isHasMembership());
      boolean foundEveryEntity = false;
      for (MembershipTracePath tracePath : membershipTrace.getPaths()) {
        if (tracePath.isEveryEntity()) {
          foundEveryEntity = true;
          assertTrue(tracePath.getFields().contains(AccessPrivilege.OPTIN.getField()));
        }
      }
      assertTrue(foundEveryEntity);

      // nothing gives subject 4 update
      membershipTrace = new MembershipTrace().assignGroup(privGroup)
          .assignSubject(SubjectTestHelper.SUBJ4).assignField(AccessPrivilege.UPDATE.getField()).trace();
      assertFalse(membershipTrace.isHasMembership());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * custom lists are not traced, not even by root: their read privilege can be stricter than READ
   */
  public void testCustomListNotTraced() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      GroupType groupType = GroupType.createType(grouperSession, "traceCustomListType");
      Field customList = groupType.addList(grouperSession, "traceCustomList", AccessPrivilege.ADMIN, AccessPrivilege.ADMIN);
      this.staff.addType(groupType);
      this.staff.addMember(SubjectTestHelper.SUBJ0, customList);

      try {
        new MembershipTrace().assignGroup(this.staff).assignSubject(SubjectTestHelper.SUBJ0)
            .assignField(customList).trace();
        fail("custom lists should not be traced");
      } catch (RuntimeException re) {
        assertTrue(re.getMessage(), re.getMessage().contains("members list or a group privilege"));
      }
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * all privileges at once (the UI group privilege trace): the path through staff and the one granted to everyone
   */
  public void testAllPrivileges() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      Group privGroup = new GroupSave(grouperSession).assignName("test:trace:privGroup").assignCreateParentStemsIfNotExist(true).save();
      privGroup.grantPriv(this.staff.toSubject(), AccessPrivilege.ADMIN, false);
      privGroup.grantPriv(SubjectFinder.findAllSubject(), AccessPrivilege.OPTIN, false);

      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(privGroup)
          .assignSubject(SubjectTestHelper.SUBJ0).assignAllPrivileges(true).trace();
      assertTrue(membershipTrace.isPrivilegeTrace());
      assertTrue(membershipTrace.isHasMembership());

      boolean foundStaff = false;
      boolean foundEveryEntity = false;
      for (MembershipTracePath tracePath : membershipTrace.getPaths()) {
        if (tracePath.isEveryEntity()) {
          foundEveryEntity = true;
          assertTrue(tracePath.getFields().contains(AccessPrivilege.OPTIN.getField()));
        } else if (pathString(tracePath).equals("test:trace:staff > test:trace:privGroup")) {
          foundStaff = true;
          assertTrue(tracePath.getFields().contains(AccessPrivilege.ADMIN.getField()));
        }
      }
      assertTrue(foundStaff);
      assertTrue(foundEveryEntity);

      // a field and all privileges together is refused
      try {
        new MembershipTrace().assignGroup(privGroup).assignSubject(SubjectTestHelper.SUBJ0)
            .assignAllPrivileges(true).assignField(AccessPrivilege.UPDATE.getField()).trace();
        fail("field and all privileges");
      } catch (RuntimeException re) {
        assertTrue(re.getMessage(), re.getMessage().contains("not both"));
      }
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

    // all privileges needs ADMIN, like one privilege: subject 2 only has READ
    grouperSession = GrouperSession.start(SubjectTestHelper.SUBJ2);
    try {
      new MembershipTrace().assignGroup(this.appUsers).assignSubject(SubjectTestHelper.SUBJ0)
          .assignAllPrivileges(true).trace();
      fail("needs ADMIN");
    } catch (InsufficientPrivilegeException ipe) {
      // good
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * the group the subject is directly in is marked as scripted, only for a caller who can read its attributes
   */
  public void testScriptedGroup() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      GrouperAbacScriptedGroup.internal_saveScript(this.staff, "entity.memberOf('test:trace:hidden')", null);

      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(this.dept)
          .assignSubject(SubjectTestHelper.SUBJ0).trace();
      boolean foundScripted = false;
      for (MembershipTracePath path : membershipTrace.getPaths()) {
        MembershipTraceStep firstStep = path.getSteps().get(0);
        if (firstStep.getGroup().getName().equals("test:trace:staff")) {
          assertTrue(firstStep.isScriptedGroup());
          foundScripted = true;
        } else {
          assertFalse(firstStep.isScriptedGroup());
        }
      }
      assertTrue(foundScripted);
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

    // subject 2 can read staff but not its attributes
    grouperSession = GrouperSession.start(SubjectTestHelper.SUBJ2);
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignGroup(this.dept)
          .assignSubject(SubjectTestHelper.SUBJ0).trace();
      for (MembershipTracePath path : membershipTrace.getPaths()) {
        assertFalse(path.getSteps().get(0).isScriptedGroup());
      }
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * @param membershipTrace the trace
   * @return each path as group names joined by " > "
   */
  private static List<String> pathStrings(MembershipTrace membershipTrace) {
    List<String> result = new ArrayList<String>();
    for (MembershipTracePath path : membershipTrace.getPaths()) {
      result.add(pathString(path));
    }
    return result;
  }

  /**
   * @param path the path
   * @return group names joined by " > "
   */
  private static String pathString(MembershipTracePath path) {
    StringBuilder result = new StringBuilder();
    for (MembershipTraceStep step : path.getSteps()) {
      if (result.length() > 0) {
        result.append(" > ");
      }
      result.append(step.getGroup().getName());
    }
    return result.toString();
  }
}
