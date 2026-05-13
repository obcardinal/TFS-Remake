package org.jetbrains.tfsIntegration.core.tfs.modern;

import java.io.IOException;
import java.io.InterruptedIOException;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.wit.WitException;
import org.jetbrains.tfsIntegration.wit.WitHttpException;

public final class WitPluginExceptionMapper {
  private WitPluginExceptionMapper() {
  }

  public static TfsException toTfsException(String operation, Exception exception) {
    if (exception instanceof InterruptedException) {
      Thread.currentThread().interrupt();
      return new TfsException(operation + " was interrupted.", SecretRedactor.redactThrowable(exception));
    }
    if (exception instanceof InterruptedIOException) {
      Thread.currentThread().interrupt();
      return new TfsException(operation + " was interrupted.", SecretRedactor.redactThrowable(exception));
    }
    if (exception instanceof WitHttpException) {
      WitHttpException http = (WitHttpException) exception;
      return new TfsException(operation + " failed via WIT REST: status=" + http.getStatusCode() +
          " uri=" + SecretRedactor.redactUri(http.getUri()), SecretRedactor.redactThrowable(exception));
    }
    if (exception instanceof WitException || exception instanceof IOException) {
      return new TfsException(operation + " failed via WIT REST: " +
          SecretRedactor.redact(exception.getMessage()), SecretRedactor.redactThrowable(exception));
    }
    return new TfsException(operation + " failed via WIT REST.", SecretRedactor.redactThrowable(exception));
  }
}
