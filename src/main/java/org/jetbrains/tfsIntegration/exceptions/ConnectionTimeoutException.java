package org.jetbrains.tfsIntegration.exceptions;

public class ConnectionTimeoutException extends TfsException {
  public ConnectionTimeoutException(Throwable cause) {
    super(cause);
  }
}
