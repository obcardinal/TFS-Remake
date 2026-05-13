package org.jetbrains.tfsIntegration.core.tfs.modern;

import java.io.IOException;
import java.io.InterruptedIOException;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;
import org.jetbrains.tfsIntegration.tfvc.TfvcHttpException;

public final class TfvcPluginExceptionMapper {
  private TfvcPluginExceptionMapper() {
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
    if (exception instanceof TfvcHttpException) {
      TfvcHttpException http = (TfvcHttpException) exception;
      return new TfsException(operation + " failed via TFVC REST: status=" + http.getStatusCode() +
          " uri=" + SecretRedactor.redactUri(http.getUri()), SecretRedactor.redactThrowable(exception));
    }
    if (exception instanceof TfvcException || exception instanceof IOException) {
      return new TfsException(operation + " failed via TFVC REST: " +
          SecretRedactor.redact(exception.getMessage()), SecretRedactor.redactThrowable(exception));
    }
    return new TfsException(operation + " failed via TFVC REST.", SecretRedactor.redactThrowable(exception));
  }
}
