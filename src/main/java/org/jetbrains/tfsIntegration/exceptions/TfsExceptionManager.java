package org.jetbrains.tfsIntegration.exceptions;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.progress.ProcessCanceledException;
import java.net.ConnectException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.HashMap;
import java.util.Map;
import javax.net.ssl.SSLHandshakeException;
import org.apache.axiom.soap.SOAPFaultCode;
import org.apache.axiom.soap.SOAPFaultSubCode;
import org.apache.axiom.soap.SOAPFaultValue;
import org.apache.axiom.soap.SOAPProcessingException;
import org.apache.axis2.AxisFault;
import org.apache.commons.httpclient.ConnectTimeoutException;
import org.apache.commons.httpclient.NoHttpResponseException;
import org.jetbrains.tfsIntegration.core.TFSBundle;

public class TfsExceptionManager {
  private static final Logger LOG = Logger.getInstance(TfsExceptionManager.class);
  private static final String TRANSPORT_ERROR_MESSAGE = "Transport error: ";
  private static final String LOCAL_WORKSPACE_PEND_CHANGES_CODE = "TF400032";
  private static final String LOCAL_WORKSPACE_PEND_CHANGES_MESSAGE =
      "TFVC local workspace pending-change mutation is not available in the standalone REST-only runtime.";
  private static final Map<String, Class<?>> ourExceptionsBySubcodes = new HashMap<String, Class<?>>();

  static {
    ourExceptionsBySubcodes.put(WorkspaceNotFoundException.CODE, WorkspaceNotFoundException.class);
    ourExceptionsBySubcodes.put(IllegalIdentityException.CODE, IllegalIdentityException.class);
    ourExceptionsBySubcodes.put(IdentityNotFoundException.CODE, IdentityNotFoundException.class);
    ourExceptionsBySubcodes.put(ItemNotFoundException.CODE, ItemNotFoundException.class);
    ourExceptionsBySubcodes.put(InvalidPathException.CODE, InvalidPathException.class);
  }

  private static TfsException createTfsExceptionFromThrowable(Throwable throwable) {
    Throwable current = throwable;
    while (current != null) {
      if (current instanceof ConnectException) {
        return new ConnectionFailedException(current);
      }
      if (current instanceof UnknownHostException) {
        return new HostNotFoundException(current);
      }
      if (current instanceof NoHttpResponseException) {
        return new HostNotFoundException(current);
      }
      if (current instanceof SSLHandshakeException) {
        return new SSLConnectionException((SSLHandshakeException)current);
      }
      if (current instanceof SOAPProcessingException) {
        return new ConnectionFailedException(current, TFSBundle.message("invalid.soap.response"));
      }
      if (current instanceof SocketTimeoutException || current instanceof ConnectTimeoutException) {
        return new ConnectionTimeoutException(current);
      }
      if (current instanceof SocketException) {
        return new ConnectionFailedException(current);
      }
      current = current.getCause();
    }
    return null;
  }

  private static TfsException createTfsExceptionFromAxisFault(AxisFault axisFault) {
    TfsException result = createTfsExceptionFromThrowable(axisFault.getCause());
    if (result != null) {
      return result;
    }
    if (isTimeoutFailureMessage(axisFault.getMessage())) {
      return new ConnectionTimeoutException(axisFault);
    }
    if (isTransportFailureMessage(axisFault.getMessage())) {
      return new ConnectionFailedException(axisFault);
    }

    SOAPFaultCode code = axisFault.getFaultCodeElement();
    if (code != null) {
      SOAPFaultSubCode subCode = code.getSubCode();
      if (subCode != null) {
        SOAPFaultValue subcodeValue = subCode.getValue();
        if (subcodeValue != null) {
          String subcodeText = subcodeValue.getText();
          if (subcodeText != null) {
            Class<?> exceptionClass = ourExceptionsBySubcodes.get(subcodeText);
            if (exceptionClass != null) {
              try {
                return (TfsException)exceptionClass.getConstructor(AxisFault.class).newInstance(axisFault);
              }
              catch (Exception ignored) {
              }
            }
          }
        }
      }
    }

    int errorCode = getTransportErrorCode(axisFault);
    if (errorCode != -1) {
      return createHttpTransportErrorException(errorCode, axisFault);
    }
    if (isLocalWorkspacePendChangesFault(axisFault)) {
      return new OperationFailedException(LOCAL_WORKSPACE_PEND_CHANGES_MESSAGE, axisFault);
    }
    return new UnknownException(axisFault);
  }

  private static boolean isTransportFailureMessage(String message) {
    if (message == null) {
      return false;
    }
    String text = message.toLowerCase();
    return isTimeoutFailureMessage(message)
        || text.contains("connection reset")
        || text.contains("stream closed")
        || text.contains("premature eof")
        || text.contains("connection closed")
        || text.contains("nohttpresponse");
  }

  private static boolean isTimeoutFailureMessage(String message) {
    return message != null && message.toLowerCase().contains("read timed out");
  }

  private static boolean isLocalWorkspacePendChangesFault(AxisFault axisFault) {
    String message = axisFault.getMessage();
    return message != null && message.contains(LOCAL_WORKSPACE_PEND_CHANGES_CODE);
  }

  public static int getTransportErrorCode(AxisFault axisFault) {
    if (axisFault.getMessage() != null && axisFault.getMessage().startsWith(TRANSPORT_ERROR_MESSAGE)) {
      try {
        String[] tokens = axisFault.getMessage().substring(TRANSPORT_ERROR_MESSAGE.length()).split(" ");
        if (tokens.length > 0) {
          return Integer.parseInt(tokens[0]);
        }
      }
      catch (NumberFormatException ignored) {
      }
    }
    return -1;
  }

  public static TfsException processException(Exception e) {
    ProcessCanceledException canceled = findProcessCanceled(e);
    if (canceled != null) {
      throw canceled;
    }

    TfsException result;
    if (e instanceof AxisFault) {
      result = createTfsExceptionFromAxisFault((AxisFault)e);
    }
    else {
      result = createTfsExceptionFromThrowable(e);
    }

    if (e instanceof TfsException) {
      result = (TfsException)e;
    }
    if (result == null) {
      LOG.warn("Unknown exception", e);
      result = new UnknownException(e);
    }
    return result;
  }

  private static ProcessCanceledException findProcessCanceled(Throwable throwable) {
    Throwable current = throwable;
    while (current != null) {
      if (current instanceof ProcessCanceledException) {
        return (ProcessCanceledException)current;
      }
      current = current.getCause();
    }
    return null;
  }

  public static TfsException createHttpTransportErrorException(int errorCode, AxisFault axisFault) {
    switch (errorCode) {
      case 401:
        return new UnauthorizedException(axisFault);
      case 502:
        return new HostNotFoundException(axisFault);
      case 404:
        return new HostNotApplicableException(axisFault);
      case 403:
        return new ForbiddenException(axisFault);
      case 407:
        return new TfsException(TFSBundle.message("proxy.auth.failed"));
      default:
        return new ConnectionFailedException(axisFault, errorCode);
    }
  }
}
