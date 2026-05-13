package org.jetbrains.tfsIntegration.exceptions;

public class UnknownException extends TfsException {
  private static final long serialVersionUID = 1L;

  public UnknownException(Exception cause) {
    super(cause);
  }
}
