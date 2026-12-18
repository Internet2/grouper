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

import edu.internet2.middleware.grouper.Group;
import edu.internet2.middleware.grouper.GroupSave;
import edu.internet2.middleware.grouper.GrouperSession;
import edu.internet2.middleware.grouper.Stem;
import edu.internet2.middleware.grouper.StemSave;
import edu.internet2.middleware.grouper.attr.AttributeDef;
import edu.internet2.middleware.grouper.attr.AttributeDefSave;
import edu.internet2.middleware.grouper.attr.AttributeDefType;
import edu.internet2.middleware.grouper.cfg.GrouperConfig;
import edu.internet2.middleware.grouper.exception.InsufficientPrivilegeException;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.helper.SubjectTestHelper;
import edu.internet2.middleware.grouper.membership.MembershipTrace.MembershipTracePath;
import edu.internet2.middleware.grouper.privs.AccessPrivilege;
import edu.internet2.middleware.grouper.privs.AttributeDefPrivilege;
import edu.internet2.middleware.grouper.privs.NamingPrivilege;
import junit.textui.TestRunner;

/**
 * privilege traces on a folder or an attribute definition
 * @author shilen
 */
public class MembershipTraceStemAttributeDefTest extends GrouperTest {

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new MembershipTraceStemAttributeDefTest("testStemAsRoot"));
  }

  /**
   *
   */
  public MembershipTraceStemAttributeDefTest() {
    super();
  }

  /**
   * @param name
   */
  public MembershipTraceStemAttributeDefTest(String name) {
    super(name);
  }

  /** the traced folder */
  private Stem stem;

  /** the traced attribute definition */
  private AttributeDef attributeDef;

  /** subject 0 is in this group, which has privileges on the folder and attribute definition */
  private Group admins;

  /**
   * subject 0 in admins.  admins has CREATE on the folder and ATTR_READ on the attribute definition.  subject 2
   * has STEM_ADMIN on the folder and ATTR_ADMIN on the attribute definition, and no access to admins
   * @see GrouperTest#setUp()
   */
  @Override
  protected void setUp() {
    super.setUp();
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("groups.create.grant.all.read", "false");
    GrouperConfig.retrieveConfig().propertiesOverrideMap().put("groups.create.grant.all.view", "false");

    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      this.stem = new StemSave(grouperSession).assignName("test:traceStem").assignCreateParentStemsIfNotExist(true).save();
      this.admins = new GroupSave(grouperSession).assignName("test:traceStem:admins").assignCreateParentStemsIfNotExist(true).save();
      this.attributeDef = new AttributeDefSave(grouperSession).assignName("test:traceStem:attrDef")
          .assignAttributeDefType(AttributeDefType.attr).assignCreateParentStemsIfNotExist(true).save();

      this.admins.addMember(SubjectTestHelper.SUBJ0);
      this.stem.grantPriv(this.admins.toSubject(), NamingPrivilege.CREATE, false);
      this.attributeDef.getPrivilegeDelegate().grantPriv(this.admins.toSubject(), AttributeDefPrivilege.ATTR_READ, false);

      this.stem.grantPriv(SubjectTestHelper.SUBJ2, NamingPrivilege.STEM_ADMIN, false);
      this.attributeDef.getPrivilegeDelegate().grantPriv(SubjectTestHelper.SUBJ2, AttributeDefPrivilege.ATTR_ADMIN, false);
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * as root, all privileges: one path, admins then the folder, giving CREATE
   */
  public void testStemAsRoot() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignStem(this.stem)
          .assignSubject(SubjectTestHelper.SUBJ0).trace();

      assertTrue(membershipTrace.isPrivilegeTrace());
      assertTrue(membershipTrace.isHasMembership());
      assertEquals(1, membershipTrace.getPaths().size());

      MembershipTracePath path = membershipTrace.getPaths().get(0);
      assertTrue(path.getFields().contains(NamingPrivilege.CREATE.getField()));

      // CREATE implies folder view, not STEM_ADMIN
      assertEquals(2, path.getFieldsIncludingImplied().size());
      assertTrue(path.getFieldsIncludingImplied().contains(NamingPrivilege.CREATE.getField()));
      assertTrue(path.getFieldsIncludingImplied().contains(NamingPrivilege.STEM_VIEW.getField()));
      assertFalse(path.getFieldsIncludingImplied().contains(NamingPrivilege.STEM_ADMIN.getField()));

      assertEquals(2, path.getSteps().size());
      assertEquals(this.admins.getName(), path.getSteps().get(0).getGroup().getName());
      assertFalse(path.getSteps().get(0).isPrivilege());
      assertNull(path.getSteps().get(1).getGroup());
      assertEquals(this.stem.getName(), path.getSteps().get(1).getStem().getName());
      assertTrue(path.getSteps().get(1).isPrivilege());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * one privilege: CREATE has the path, STEM_ATTR_UPDATE and STEM_ADMIN do not
   */
  public void testStemOnePrivilege() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignStem(this.stem)
          .assignSubject(SubjectTestHelper.SUBJ0).assignField(NamingPrivilege.CREATE.getField()).trace();
      assertTrue(membershipTrace.isHasMembership());
      assertEquals(1, membershipTrace.getPaths().size());

      membershipTrace = new MembershipTrace().assignStem(this.stem)
          .assignSubject(SubjectTestHelper.SUBJ0).assignField(NamingPrivilege.STEM_ATTR_UPDATE.getField()).trace();
      assertFalse(membershipTrace.isHasMembership());
      assertEquals(0, membershipTrace.getPaths().size());

      // CREATE does not give STEM_ADMIN, so the CREATE path is not shown
      membershipTrace = new MembershipTrace().assignStem(this.stem)
          .assignSubject(SubjectTestHelper.SUBJ0).assignField(NamingPrivilege.STEM_ADMIN.getField()).trace();
      assertFalse(membershipTrace.isHasMembership());
      assertEquals(0, membershipTrace.getPaths().size());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * a caller with STEM_ADMIN who cannot READ admins: the path is hidden, only counted
   */
  public void testStemCallerCannotReadGroup() {
    GrouperSession grouperSession = GrouperSession.start(SubjectTestHelper.SUBJ2);
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignStem(this.stem)
          .assignSubject(SubjectTestHelper.SUBJ0).trace();

      assertTrue(membershipTrace.isHasMembership());
      assertEquals(0, membershipTrace.getPaths().size());
      assertEquals(1, membershipTrace.getPathsHiddenCount());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * a caller without STEM_ADMIN on the folder, or ATTR_ADMIN on the attribute definition, cannot trace
   */
  public void testCallerNotAdmin() {
    GrouperSession grouperSession = GrouperSession.start(SubjectTestHelper.SUBJ0);
    try {
      try {
        new MembershipTrace().assignStem(this.stem).assignSubject(SubjectTestHelper.SUBJ1).trace();
        fail("needs STEM_ADMIN");
      } catch (InsufficientPrivilegeException ipe) {
        // good
      }
      try {
        new MembershipTrace().assignAttributeDef(this.attributeDef).assignSubject(SubjectTestHelper.SUBJ1).trace();
        fail("needs ATTR_ADMIN");
      } catch (InsufficientPrivilegeException ipe) {
        // good
      }
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * as root, all privileges: one path, admins then the attribute definition, giving ATTR_READ.  a caller with
   * ATTR_ADMIN who cannot READ admins sees it hidden
   */
  public void testAttributeDef() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignAttributeDef(this.attributeDef)
          .assignSubject(SubjectTestHelper.SUBJ0).trace();

      assertTrue(membershipTrace.isHasMembership());
      assertEquals(1, membershipTrace.getPaths().size());
      MembershipTracePath path = membershipTrace.getPaths().get(0);
      assertTrue(path.getFields().contains(AttributeDefPrivilege.ATTR_READ.getField()));
      assertEquals(2, path.getSteps().size());
      assertEquals(this.admins.getName(), path.getSteps().get(0).getGroup().getName());
      assertEquals(this.attributeDef.getName(), path.getSteps().get(1).getAttributeDef().getName());
      assertTrue(path.getSteps().get(1).isPrivilege());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }

    grouperSession = GrouperSession.start(SubjectTestHelper.SUBJ2);
    try {
      MembershipTrace membershipTrace = new MembershipTrace().assignAttributeDef(this.attributeDef)
          .assignSubject(SubjectTestHelper.SUBJ0).trace();
      assertEquals(0, membershipTrace.getPaths().size());
      assertEquals(1, membershipTrace.getPathsHiddenCount());
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }

  /**
   * a field of the wrong kind, or more than one thing to trace, is refused
   */
  public void testValidation() {
    GrouperSession grouperSession = GrouperSession.startRootSession();
    try {
      try {
        new MembershipTrace().assignStem(this.stem).assignSubject(SubjectTestHelper.SUBJ0)
            .assignField(AccessPrivilege.UPDATE.getField()).trace();
        fail("group privilege on a folder");
      } catch (RuntimeException re) {
        assertTrue(re.getMessage(), re.getMessage().contains("folder privilege"));
      }
      try {
        new MembershipTrace().assignStem(this.stem).assignAttributeDef(this.attributeDef)
            .assignSubject(SubjectTestHelper.SUBJ0).trace();
        fail("two things to trace");
      } catch (RuntimeException re) {
        assertTrue(re.getMessage(), re.getMessage().contains("assign one of"));
      }
    } finally {
      GrouperSession.stopQuietly(grouperSession);
    }
  }
}
