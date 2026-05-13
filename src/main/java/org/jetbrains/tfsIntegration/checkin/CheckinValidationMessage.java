package org.jetbrains.tfsIntegration.checkin;

public class CheckinValidationMessage {
  private final Severity mySeverity;
  private final String myMessage;

  public CheckinValidationMessage(Severity severity, String message) {
    if (severity == null) {
      throw new IllegalArgumentException("severity must not be null");
    }
    if (message == null) {
      throw new IllegalArgumentException("message must not be null");
    }
    mySeverity = severity;
    myMessage = message;
  }

  public Severity getSeverity() {
    return mySeverity;
  }

  public String getMessage() {
    return myMessage;
  }

  public enum Severity {
    Error,
    PolicyWarning
  }
}
