package edu.internet2.middleware.grouper.app.freshServiceRequester;

/**
 * GRP-7691: a requester or requester group cannot be created because Freshservice already has an
 * object with the same email or name that Grouper does not manage (an agent, or a rule-based group).
 * {@link FreshRequesterTargetDao} records it as a DNE object error (missing in the target and not
 * able to be inserted), so errorHandlingTargetObjectDoesNotExistIsAnError decides whether it fails
 * the daemon.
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
