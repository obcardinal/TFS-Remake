package org.jetbrains.tfsIntegration.exceptions;

import org.apache.axis2.AxisFault;

public class ForbiddenException extends TfsException {
  public ForbiddenException(AxisFault cause) {
    super(cause);
  }

  @Override
  public String getMessage() {
    return "Forbidden";
  }
}
