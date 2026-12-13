package edu.internet2.middleware.grouper.app.emma;

import java.sql.Types;

import edu.internet2.middleware.grouper.app.provisioning.ProvisioningMembership;
import edu.internet2.middleware.grouper.ddl.DdlVersionBean;
import edu.internet2.middleware.grouper.ddl.GrouperDdlUtils;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.Database;
import edu.internet2.middleware.grouper.ext.org.apache.ddlutils.model.Table;
import edu.internet2.middleware.grouperClient.jdbc.GcDbAccess;

/**
 * Hibernate bean for the mock table mock_emma_membership (a member in an Emma group).
 * Emma itself has no membership object, memberships are listed per group.
 */
public class EmmaMembership {

  /**
   * create the mock table for unit tests if it is not there
   * @param ddlVersionBean
   * @param database
   */
  public static void createTableEmmaMembership(DdlVersionBean ddlVersionBean, Database database) {

    final String tableName = "mock_emma_membership";

    try {
      new GcDbAccess().sql("select count(*) from " + tableName).select(int.class);
    } catch (Exception e) {

      Table loaderTable = GrouperDdlUtils.ddlutilsFindOrCreateTable(database, tableName);

      GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "group_id", Types.BIGINT, "20", false, true);
      GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "user_id", Types.BIGINT, "20", false, true);
      GrouperDdlUtils.ddlutilsFindOrCreateColumn(loaderTable, "id", Types.BIGINT, "20", true, true);

      GrouperDdlUtils.ddlutilsFindOrCreateIndex(database, tableName, "mock_emma_mship_gid_idx", false, "group_id");
      GrouperDdlUtils.ddlutilsFindOrCreateIndex(database, tableName, "mock_emma_mship_uid_idx", false, "user_id");
      GrouperDdlUtils.ddlutilsFindOrCreateIndex(database, tableName, "mock_emma_mship_gid_uid_idx", true, "group_id", "user_id");

      GrouperDdlUtils.ddlutilsFindOrCreateForeignKey(database, tableName, "mock_emma_mship_gid_fkey", "mock_emma_group", "group_id", "id");
      GrouperDdlUtils.ddlutilsFindOrCreateForeignKey(database, tableName, "mock_emma_mship_uid_fkey", "mock_emma_user", "user_id", "id");
    }

  }

  /**
   * Emma member_id
   */
  private long userId;

  /**
   * Emma member_group_id
   */
  private long groupId;

  /**
   * mock surrogate id
   */
  private long id;

  public long getUserId() {
    return userId;
  }

  public void setUserId(long userId) {
    this.userId = userId;
  }

  public long getGroupId() {
    return groupId;
  }

  public void setGroupId(long groupId) {
    this.groupId = groupId;
  }

  public long getId() {
    return id;
  }

  public void setId(long id) {
    this.id = id;
  }

  /**
   * convert to provisioning membership
   * @return the membership
   */
  public ProvisioningMembership toProvisioningMembership() {
    ProvisioningMembership targetMembership = new ProvisioningMembership(false);

    targetMembership.setProvisioningGroupId(Long.toString(this.groupId));
    targetMembership.setProvisioningEntityId(Long.toString(this.userId));
    targetMembership.setId(Long.toString(this.id));

    return targetMembership;
  }

}
