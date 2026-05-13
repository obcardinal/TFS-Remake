package org.jetbrains.tfsIntegration.exceptions;

public class TfsException extends Exception {
  private static final long serialVersionUID = 1L;

  public TfsException(String message, Throwable cause) {
    super(message, cause);
  }

  public TfsException(Throwable cause) {
    super(cause != null ? cause.getMessage() : null, cause);
  }

  public TfsException(String message) {
    super(message);
  }

  public TfsException() {  }
}
