package org.jetbrains.tfsIntegration.exceptions;

public class HostNotFoundException extends TfsException {
  private static final long serialVersionUID = 1L;

  public HostNotFoundException(Throwable cause) {
    super(cause);
  }

  @Override
  public String getMessage() {
    return "Specified host not found";
  }
}
