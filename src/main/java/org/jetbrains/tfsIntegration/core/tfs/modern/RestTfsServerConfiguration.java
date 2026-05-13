package org.jetbrains.tfsIntegration.core.tfs.modern;

import java.net.URI;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.configuration.Credentials;

public final class RestTfsServerConfiguration {
  private final URI serverUri;
  private final Credentials credentials;
  private final String proxyUri;

  public RestTfsServerConfiguration(URI serverUri,
                                    @Nullable Credentials credentials,
                                    @Nullable String proxyUri) {
    if (serverUri == null) {
      throw new IllegalArgumentException("serverUri must not be null");
    }
    this.serverUri = serverUri;
    this.credentials = copyCredentials(credentials);
    this.proxyUri = clean(proxyUri);
  }

  public URI getServerUri() {
    return serverUri;
  }

  @Nullable
  public Credentials getCredentials() {
    return copyCredentials(credentials);
  }

  @Nullable
  public String getProxyUri() {
    return proxyUri;
  }

  public static Credentials copyCredentials(@Nullable Credentials credentials) {
    if (credentials == null) {
      return null;
    }
    return new Credentials(
        credentials.getUserName(),
        credentials.getDomain(),
        credentials.getPassword(),
        credentials.isStorePassword(),
        credentials.getType());
  }

  private static String clean(String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }
}
