package org.jetbrains.tfsIntegration.exceptions;

public class OperationFailedException extends TfsException {
  private static final long serialVersionUID = 1L;

  public OperationFailedException(String message) {
    super(message);
  }

  public OperationFailedException(String message, Throwable cause) {
    super(message, cause);
  }
}
