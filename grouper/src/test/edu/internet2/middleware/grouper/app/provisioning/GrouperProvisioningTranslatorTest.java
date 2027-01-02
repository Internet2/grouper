package edu.internet2.middleware.grouper.app.provisioning;

import java.util.HashSet;
import java.util.Set;

import edu.internet2.middleware.grouper.FieldFinder;
import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.MemberFinder;
import edu.internet2.middleware.grouper.app.sqlProvisioning.SqlProvisioner;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.helper.SubjectTestHelper;
import edu.internet2.middleware.grouperClient.collections.MultiKey;
import edu.internet2.middleware.grouperClient.jdbc.tableSync.GcGrouperSync;
import edu.internet2.middleware.subject.Subject;
import junit.textui.TestRunner;

/**
 * Entity translations can use memberships in other groups (e.g. a role from being in an admins group).  An
 * incremental looks up those memberships only for the members in the incremental, in batches of groups and
 * batches of members.  The member batches used the size and index of the group batches, so members were missed.
 *
 * <p>Runs against the database only, no Tomcat.</p>
 */
public class GrouperProvisioningTranslatorTest extends GrouperTest {

  /**
   * run from the IDE
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new GrouperProvisioningTranslatorTest("testIncrementalManyMembers"));
  }

  /**
   * @param name
   */
  public GrouperProvisioningTranslatorTest(String name) {
    super(name);
  }

  private GrouperSession grouperSession = null;

  /** group which translations depend on */
  private Group group = null;

  /** member ids of the subjects who are in the group */
  private Set<String> memberIdsInGroup = null;

  /** member id of a subject who is not in the group */
  private String memberIdNotInGroup = null;

  @Override
  protected void setUp() {
    super.setUp();
    this.grouperSession = GrouperSession.startRootSession();
    this.group = new GroupSave(this.grouperSession).assignName("test:translatorAdmins").assignCreateParentStemsIfNotExist(true).save();
    this.memberIdsInGroup = new HashSet<String>();
    Subject[] subjectsInGroup = new Subject[] {
        SubjectTestHelper.SUBJ0, SubjectTestHelper.SUBJ1, SubjectTestHelper.SUBJ2, SubjectTestHelper.SUBJ3, SubjectTestHelper.SUBJ4,
        SubjectTestHelper.SUBJ5, SubjectTestHelper.SUBJ6, SubjectTestHelper.SUBJ7, SubjectTestHelper.SUBJ8};
    for (Subject subject : subjectsInGroup) {
      this.group.addMember(subject);
      this.memberIdsInGroup.add(MemberFinder.findBySubject(this.grouperSession, subject, true).getId());
    }
    this.memberIdNotInGroup = MemberFinder.findBySubject(this.grouperSession, SubjectTestHelper.SUBJ9, true).getId();
  }

  @Override
  protected void tearDown() {
    GrouperSession.stopQuietly(this.grouperSession);
    super.tearDown();
  }

  /**
   * every member in the group is found, and the one who is not in the group is not
   * @param otherMemberCount number of other members in the incremental, who are not in any group
   * @param otherGroupCount number of other groups which translations depend on, which have no members
   */
  private void assertMembersFound(int otherMemberCount, int otherGroupCount) {
    GrouperProvisioner grouperProvisioner = new SqlProvisioner();
    grouperProvisioner.retrieveGrouperProvisioningBehavior().setGrouperProvisioningType(GrouperProvisioningType.incrementalProvisionChangeLog);
    // only the id is used, in a left join
    GcGrouperSync gcGrouperSync = new GcGrouperSync();
    gcGrouperSync.setId("translatorTestSync");
    grouperProvisioner.setGcGrouperSync(gcGrouperSync);

    Set<String> memberIds = new HashSet<String>(this.memberIdsInGroup);
    memberIds.add(this.memberIdNotInGroup);
    for (int i=0; i<otherMemberCount; i++) {
      memberIds.add("otherMember" + i);
    }
    for (String memberId : memberIds) {
      ProvisioningEntityWrapper provisioningEntityWrapper = new ProvisioningEntityWrapper();
      provisioningEntityWrapper.setGrouperProvisioner(grouperProvisioner);
      provisioningEntityWrapper.setMemberId(memberId);
      grouperProvisioner.retrieveGrouperProvisioningData().addAndIndexEntityWrapper(provisioningEntityWrapper);
    }

    // the incremental registers the dependencies as not looked up yet
    String membersFieldId = FieldFinder.find("members", true).getId();
    GrouperProvisioningTranslator grouperProvisioningTranslator = grouperProvisioner.retrieveGrouperProvisioningTranslator();
    grouperProvisioningTranslator.getGroupIdFieldIdLookedUpForGroupUserDependencies().put(new MultiKey(this.group.getId(), membersFieldId), false);
    for (int i=0; i<otherGroupCount; i++) {
      grouperProvisioningTranslator.getGroupIdFieldIdLookedUpForGroupUserDependencies().put(new MultiKey("otherGroup" + i, membersFieldId), false);
    }

    Set<String> memberIdsFound = new HashSet<String>();
    for (String memberId : memberIds) {
      if (grouperProvisioningTranslator.isHasPrivilege(this.group.getName(), "members", memberId)) {
        memberIdsFound.add(memberId);
      }
    }
    assertEquals(this.memberIdsInGroup, memberIdsFound);
  }

  /**
   * everything fits in one batch of groups and one batch of members
   */
  public void testIncrementalOneBatch() {
    assertMembersFound(0, 0);
  }

  /**
   * three batches of members (600 each) and one batch of groups.  Only the first 200 members were looked up, so the
   * others looked like they were not in the group.  The order of the members is arbitrary, so there are
   * enough members that some of the ones in the group are not in the first 200.
   */
  public void testIncrementalManyMembers() {
    assertMembersFound(1500, 0);
  }

  /**
   * two batches of groups (200 each) and one batch of members.  The second batch of groups had an empty batch of
   * members and ran the invalid sql: member_id in (  )
   */
  public void testIncrementalManyGroups() {
    assertMembersFound(0, 250);
  }

  /**
   * more than one batch of groups and more than one batch of members
   */
  public void testIncrementalManyGroupsAndMembers() {
    assertMembersFound(1500, 250);
  }

}
