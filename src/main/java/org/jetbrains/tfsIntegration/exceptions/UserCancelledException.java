package org.jetbrains.tfsIntegration.exceptions;

import org.jetbrains.tfsIntegration.core.TFSBundle;

public class UserCancelledException extends TfsException {
  private static final long serialVersionUID = 1L;

  @Override
  public String getMessage() {
    return TFSBundle.message("operation.canceled");
  }
}
