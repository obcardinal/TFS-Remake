package org.jetbrains.tfsIntegration.wit;

public class WitException extends Exception {
  public WitException(String message) {
    super(message);
  }

  public WitException(String message, Throwable cause) {
    super(message, cause);
  }
}
