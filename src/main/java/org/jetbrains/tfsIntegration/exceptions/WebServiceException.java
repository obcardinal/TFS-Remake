package org.jetbrains.tfsIntegration.exceptions;

import java.net.UnknownHostException;
import java.rmi.RemoteException;

public class WebServiceException extends Exception {
  public WebServiceException(String message) {
    super(message);
  }

  public WebServiceException(Exception cause) {
    super(cause);
  }

  public WebServiceException(RemoteException cause) {
    super(cause);
  }

  public WebServiceException(String message, UnknownHostException cause) {
    super(message, cause);
  }
}
