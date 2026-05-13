package org.jetbrains.tfsIntegration.wit;

import java.net.URI;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;

public final class WitHttpException extends WitException {
  private final int statusCode;
  private final URI uri;
  private final String responseBody;

  public WitHttpException(int statusCode, URI uri, String responseBody) {
    super("WIT REST request failed: status=" + statusCode + " uri=" + SecretRedactor.redactUri(uri));
    this.statusCode = statusCode;
    this.uri = uri;
    this.responseBody = SecretRedactor.redact(responseBody);
  }

  public int getStatusCode() {
    return statusCode;
  }

  public URI getUri() {
    return uri;
  }

  public String getResponseBody() {
    return responseBody;
  }
}
