package edu.internet2.middleware.grouper.app.freshServiceRequester;

/**
 * GRP-7691: a requester or requester group cannot be created because Freshservice already has an
 * object with the same email or name that Grouper does not manage (an agent, or a rule-based group).
 * {@link FreshRequesterTargetDao} records it on the group or entity as skipped (SKP), which is not an
 * error unless errorHandlingSkipIfTargetGroupExistsIsAnError is true, so the daemon stays green.
 */
public class FreshRequesterTargetObjectNotManagedException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /**
   * @param message what conflicts in the target and why Grouper does not manage it
   */
  public FreshRequesterTargetObjectNotManagedException(String message) {
    super(message);
  }

}
