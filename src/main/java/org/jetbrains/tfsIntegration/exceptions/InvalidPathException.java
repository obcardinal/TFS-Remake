package org.jetbrains.tfsIntegration.exceptions;

import org.apache.axis2.AxisFault;

public class InvalidPathException extends TfsException {
  private static final long serialVersionUID = 1L;
  public static final String CODE = "InvalidPathException";

  private final String myPath;

  public InvalidPathException(AxisFault cause) {
    super(cause);
    myPath = cause.getMessage();
  }

  @Override
  public String getMessage() {
    return "Invalid path:" + myPath;
  }
}
