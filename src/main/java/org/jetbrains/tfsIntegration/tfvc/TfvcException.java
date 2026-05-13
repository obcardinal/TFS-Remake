package org.jetbrains.tfsIntegration.tfvc;

public class TfvcException extends Exception {
  public TfvcException(String message) {
    super(message);
  }

  public TfvcException(String message, Throwable cause) {
    super(message, cause);
  }
}
