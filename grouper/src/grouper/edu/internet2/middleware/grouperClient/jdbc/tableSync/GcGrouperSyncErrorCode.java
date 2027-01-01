package edu.internet2.middleware.grouperClient.jdbc.tableSync;


public enum GcGrouperSyncErrorCode {

  /** error, exception while provisioning */
  ERR,

  /** invalid data, based on script */
  INV,
  
  /** attribute value is more than maxlength */
  LEN,

  /** required field is missing */
  REQ,

  /** object is missing in the target and not able to be inserted */
  DNE,
  
  /** grouper object matches multiple target objects */
  MAT,
  
  /** group has no members, and configured to be not provisionable */
  MEM,
  
  /**
   * object skipped because it already exists in the target and Grouper does not take it over: a pre-existing
   * target group on first encounter (skipIfTargetGroupExists), or a target object the provisioner does not
   * manage that has the same identity as the group or entity Grouper would create (e.g. a Freshservice agent
   * or a Datadog service account with the user's email, or a rule_based requester group with the group's
   * name).  Not an error unless
   * errorHandlingSkipIfTargetGroupExistsIsAnError is true
   */
  SKP;
}
