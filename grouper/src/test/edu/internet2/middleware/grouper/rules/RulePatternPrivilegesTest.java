package edu.internet2.middleware.grouper.rules;

import java.util.ArrayList;
import java.util.List;

import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.privs.PrivilegeType;
import junit.textui.TestRunner;

/**
 * the privilege rule patterns on the rules screen accept the privileges their help text lists, the
 * same ones the rule engine accepts, in any case, and refuse a privilege of the wrong kind
 *
 * @author shilen
 */
public class RulePatternPrivilegesTest extends GrouperTest {

  /**
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new RulePatternPrivilegesTest("testPrivileges"));
  }

  /**
   * @param name
   */
  public RulePatternPrivilegesTest(String name) {
    super(name);
  }

  /**
   *
   */
  public RulePatternPrivilegesTest() {
    super();
  }

  /**
   * group, folder and attribute definition patterns
   */
  public void testPrivileges() {

    // inherited privileges on groups and add self privileges to new groups
    assertValid(PrivilegeType.ACCESS, "read, admin, update, view, optin, optout, groupAttrRead, groupAttrUpdate");
    assertValid(PrivilegeType.ACCESS, "optIn, GROUPATTRUPDATE");
    assertInvalid(PrivilegeType.ACCESS, "system");
    assertInvalid(PrivilegeType.ACCESS, "stemAdmin");

    // inherited privileges on folders
    assertValid(PrivilegeType.NAMING, "stemView, create, stemAdmin, stemAttrRead, stemAttrUpdate, stem");
    assertInvalid(PrivilegeType.NAMING, "read");

    // inherited privileges on attribute definitions: these were all refused before, since the check
    // lowercased the name and compared it with mixed case names
    assertValid(PrivilegeType.ATTRIBUTE_DEF, "attrAdmin, attrOptin, attrOptout, attrRead, attrUpdate, attrView, attrDefAttrRead, attrDefAttrUpdate");
    assertInvalid(PrivilegeType.ATTRIBUTE_DEF, "admin");

    // a name which is not a privilege at all
    assertInvalid(PrivilegeType.ACCESS, "notAPrivilege");

    // one error per invalid privilege, and the valid ones next to it are fine
    List<String> errorMessages = new ArrayList<String>();
    RulePattern.validatePrivileges("read, system, view, stemAdmin", PrivilegeType.ACCESS, errorMessages);
    assertEquals(errorMessages.toString(), 2, errorMessages.size());
    assertTrue(errorMessages.toString(), errorMessages.get(0).contains("system"));
    assertTrue(errorMessages.toString(), errorMessages.get(1).contains("stemAdmin"));

    // the rule is saved with the standard names, so the rules screen can show their labels
    assertEquals("read,optin,groupAttrUpdate", RulePattern.standardPrivilegeNames("read, optIn, GROUPATTRUPDATE"));
    assertEquals("stemAdmin,stemView", RulePattern.standardPrivilegeNames("STEMADMIN,stemview"));
    assertEquals("attrRead,attrDefAttrRead", RulePattern.standardPrivilegeNames("attrread, ATTRDEFATTRREAD"));
  }

  /**
   * every privilege is accepted
   * @param privilegeType
   * @param privileges
   */
  private static void assertValid(PrivilegeType privilegeType, String privileges) {
    List<String> errorMessages = new ArrayList<String>();
    RulePattern.validatePrivileges(privileges, privilegeType, errorMessages);
    assertEquals(privileges + ": " + errorMessages, 0, errorMessages.size());
  }

  /**
   * the privilege is refused
   * @param privilegeType
   * @param privilege
   */
  private static void assertInvalid(PrivilegeType privilegeType, String privilege) {
    List<String> errorMessages = new ArrayList<String>();
    RulePattern.validatePrivileges(privilege, privilegeType, errorMessages);
    assertEquals(privilege + ": " + errorMessages, 1, errorMessages.size());
  }
}
