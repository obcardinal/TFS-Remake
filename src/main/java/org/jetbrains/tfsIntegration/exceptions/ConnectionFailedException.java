package org.jetbrains.tfsIntegration.exceptions;

import org.apache.commons.httpclient.HttpStatus;

public class ConnectionFailedException extends TfsException {
  private static final long serialVersionUID = 1L;
  private static final int CODE_UNDEFINED = 0;

  private final int myHttpStatusCode;
  private final String myMessage;

  public ConnectionFailedException(Throwable cause, int httpStatusCode) {
    super(cause);
    myHttpStatusCode = httpStatusCode;
    myMessage = null;
  }

  public ConnectionFailedException(Throwable cause) {
    this(cause, CODE_UNDEFINED);
  }

  public ConnectionFailedException(Throwable cause, String message) {
    super(cause);
    myHttpStatusCode = CODE_UNDEFINED;
    myMessage = message;
  }

  @Override
  public String getMessage() {
    if (myMessage != null) {
      return myMessage;
    }
    String message = super.getMessage();
    if (message != null) {
      return message;
    }
    if (myHttpStatusCode != CODE_UNDEFINED) {
      return HttpStatus.getStatusText(myHttpStatusCode);
    }
    return null;
  }

  public int getHttpStatusCode() {
    return myHttpStatusCode;
  }
}
