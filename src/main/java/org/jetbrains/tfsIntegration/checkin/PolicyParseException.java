package org.jetbrains.tfsIntegration.checkin;

public class PolicyParseException extends Exception {
  PolicyParseException(Throwable cause) {
    super(cause.getMessage(), cause);
  }

  PolicyParseException(String message) {
    super(message);
  }
}
