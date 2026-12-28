package edu.internet2.middleware.grouper.app.sqlProvisioning;

import java.util.ArrayList;
import java.util.List;

import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioner;
import edu.internet2.middleware.grouper.app.provisioning.GrouperProvisioningType;
import edu.internet2.middleware.grouper.app.provisioning.ProvisioningMembership;
import edu.internet2.middleware.grouper.helper.GrouperTest;
import edu.internet2.middleware.grouper.util.GrouperUtil;
import junit.textui.TestRunner;

/**
 * Target membership rows repeat the same group and entity id on many rows, and each row read from the database has
 * its own copy of the value.  The SQL provisioner keeps one copy of each group and entity id value, the other columns
 * (e.g. the membership uuid) are kept as read.  Needs the database for the provisioner config only.
 */
public class SqlProvisioningDaoSharedValuesTest extends GrouperTest {

  /**
   * run from the IDE
   * @param args
   */
  public static void main(String[] args) {
    TestRunner.run(new SqlProvisioningDaoSharedValuesTest("testGroupAndEntityIdValuesShared"));
  }

  /**
   * @param name
   */
  public SqlProvisioningDaoSharedValuesTest(String name) {
    super(name);
  }

  /**
   * @return the SQL provisioning dao of a configured provisioner with memberships in testgrouper_prov_mship2
   */
  private static SqlProvisioningDao sqlProvisioningDao() {
    SqlProvisionerTestUtils.configureSqlProvisioner(new SqlProvisionerTestConfigInput()
        .assignMembershipDeleteType("deleteMembershipsIfNotExistInGrouper")
        .assignMembershipTableName("testgrouper_prov_mship2")
        .assignMembershipTableIdColumn("uuid")
        .assignMembershipGroupForeignKeyColumn("group_uuid")
        .assignMembershipEntityForeignKeyColumn("entity_uuid")
        .assignMembershipAttributeCount(3));

    GrouperProvisioner grouperProvisioner = GrouperProvisioner.retrieveProvisioner("sqlProvTest");
    grouperProvisioner.initialize(GrouperProvisioningType.fullProvisionFull);

    SqlProvisioningDao sqlProvisioningDao = new SqlProvisioningDao();
    sqlProvisioningDao.setGrouperProvisioner(grouperProvisioner);
    return sqlProvisioningDao;
  }

  /**
   * equal group and entity ids on different rows are the same object, the uuid column is not changed, and the values
   * are still equal to what was read
   */
  public void testGroupAndEntityIdValuesShared() {
    SqlProvisioningDao sqlProvisioningDao = sqlProvisioningDao();

    List<Object[]> rows = new ArrayList<Object[]>();
    rows.add(new Object[] {new String("m1"), new String("group1"), new String("entity1")});
    rows.add(new Object[] {new String("m2"), new String("group1"), new String("entity2")});
    rows.add(new Object[] {new String("m3"), new String("group2"), new String("entity1")});
    rows.add(new Object[] {new String("m4"), null, Long.valueOf(123456789L)});
    rows.add(new Object[] {new String("m5"), null, Long.valueOf(123456789L)});
    assertNotSame(rows.get(3)[2], rows.get(4)[2]);
    Object m1 = rows.get(0)[0];

    List<ProvisioningMembership> memberships = new ArrayList<ProvisioningMembership>();
    sqlProvisioningDao.retrieveMembershipsAddRecord(memberships, rows, GrouperUtil.toList("uuid", "group_uuid", "entity_uuid"));

    assertEquals(5, memberships.size());

    assertEquals("group1", memberships.get(0).retrieveAttributeValue("group_uuid"));
    assertSame(memberships.get(0).retrieveAttributeValue("group_uuid"), memberships.get(1).retrieveAttributeValue("group_uuid"));
    assertEquals("group2", memberships.get(2).retrieveAttributeValue("group_uuid"));

    assertEquals("entity1", memberships.get(0).retrieveAttributeValue("entity_uuid"));
    assertSame(memberships.get(0).retrieveAttributeValue("entity_uuid"), memberships.get(2).retrieveAttributeValue("entity_uuid"));
    assertEquals("entity2", memberships.get(1).retrieveAttributeValue("entity_uuid"));

    assertNull(memberships.get(3).retrieveAttributeValue("group_uuid"));
    assertSame(memberships.get(3).retrieveAttributeValue("entity_uuid"), memberships.get(4).retrieveAttributeValue("entity_uuid"));

    assertSame(m1, memberships.get(0).retrieveAttributeValue("uuid"));
    assertEquals("m2", memberships.get(1).retrieveAttributeValue("uuid"));
  }

}
