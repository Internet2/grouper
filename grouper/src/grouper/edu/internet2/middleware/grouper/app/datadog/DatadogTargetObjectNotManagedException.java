package edu.internet2.middleware.grouper.app.datadog;

/**
 * GRP-7710: a user cannot be created because Datadog already has an object with the same email that
 * Grouper does not manage (a service account).  {@link DatadogTargetDao} records it on the entity as
 * skipped (SKP), which is not an error unless errorHandlingSkipIfTargetGroupExistsIsAnError is true,
 * so the daemon stays green.
 */
public class DatadogTargetObjectNotManagedException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /**
   * @param message what conflicts in the target and why Grouper does not manage it
   */
  public DatadogTargetObjectNotManagedException(String message) {
    super(message);
  }

}
