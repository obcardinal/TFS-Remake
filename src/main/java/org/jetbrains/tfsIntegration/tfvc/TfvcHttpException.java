package org.jetbrains.tfsIntegration.tfvc;

import java.net.URI;
import java.util.Objects;

public final class TfvcHttpException extends TfvcException {
  private final int statusCode;
  private final URI uri;
  private final String responseBody;

  public TfvcHttpException(int statusCode, URI uri, String responseBody) {
    super("TFVC REST request failed: status=" + statusCode + " uri=" + SecretRedactor.redactUri(uri));
    this.statusCode = statusCode;
    this.uri = Objects.requireNonNull(uri, "uri");
    this.responseBody = responseBody == null ? "" : SecretRedactor.redact(responseBody);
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
