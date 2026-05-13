package org.jetbrains.tfsIntegration.exceptions;

import org.apache.axis2.AxisFault;

public class WorkspaceNotFoundException extends TfsException {
  private static final long serialVersionUID = 1L;
  public static final String CODE = "WorkspaceNotFoundException";

  public WorkspaceNotFoundException(String message) {
    super(message);
  }

  public WorkspaceNotFoundException(AxisFault cause) {
    super(cause);
  }
}
