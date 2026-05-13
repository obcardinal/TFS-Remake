package org.jetbrains.tfsIntegration.exceptions;

import org.apache.axis2.AxisFault;

public class HostNotApplicableException extends TfsException {
  private static final long serialVersionUID = 1L;

  public HostNotApplicableException(AxisFault cause) {
    super(cause);
  }

  @Override
  public String getMessage() {
    return "Host contacted, but no TFS service found";
  }
}
