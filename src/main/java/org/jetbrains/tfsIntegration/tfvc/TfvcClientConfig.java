package org.jetbrains.tfsIntegration.tfvc;

import java.net.URI;
import java.time.Duration;
import java.util.Objects;

public final class TfvcClientConfig {
  private final URI serverUri;
  private final String project;
  private final String apiVersion;
  private final TfvcAuthProvider authProvider;
  private final Duration requestTimeout;
  private final RetryPolicy retryPolicy;
  private final String userAgent;

  private TfvcClientConfig(Builder builder) {
    this.serverUri = normalizeServerUri(builder.serverUri);
    this.project = normalizeProject(builder.project);
    this.apiVersion = requireNonBlank(builder.apiVersion, "apiVersion");
    this.authProvider = Objects.requireNonNull(builder.authProvider, "authProvider");
    this.requestTimeout = Objects.requireNonNull(builder.requestTimeout, "requestTimeout");
    this.retryPolicy = Objects.requireNonNull(builder.retryPolicy, "retryPolicy");
    this.userAgent = requireNonBlank(builder.userAgent, "userAgent");
  }

  public static Builder builder(URI serverUri) {
    return new Builder(serverUri);
  }

  public URI getServerUri() {
    return serverUri;
  }

  public String getProject() {
    return project;
  }

  public String getApiVersion() {
    return apiVersion;
  }

  public TfvcAuthProvider getAuthProvider() {
    return authProvider;
  }

  public Duration getRequestTimeout() {
    return requestTimeout;
  }

  public RetryPolicy getRetryPolicy() {
    return retryPolicy;
  }

  public String getUserAgent() {
    return userAgent;
  }

  private static URI normalizeServerUri(URI uri) {
    Objects.requireNonNull(uri, "serverUri");
    if (uri.getScheme() == null || uri.getHost() == null) {
      throw new IllegalArgumentException("serverUri must be absolute HTTP(S) URI: " + uri);
    }
    String value = uri.toString();
    while (value.endsWith("/")) {
      value = value.substring(0, value.length() - 1);
    }
    return URI.create(value);
  }

  private static String normalizeProject(String project) {
    if (project == null) {
      return "";
    }
    return project.trim();
  }

  private static String requireNonBlank(String value, String name) {
    if (value == null || value.trim().isEmpty()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value.trim();
  }

  public static final class Builder {
    private final URI serverUri;
    private String project = "";
    private String apiVersion = "7.1";
    private TfvcAuthProvider authProvider = TfvcAuthProvider.none();
    private Duration requestTimeout = Duration.ofSeconds(30);
    private RetryPolicy retryPolicy = RetryPolicy.standard();
    private String userAgent = "tfsIntegration-modern-tfvc/1.0";

    private Builder(URI serverUri) {
      this.serverUri = serverUri;
    }

    public Builder project(String project) {
      this.project = project;
      return this;
    }

    public Builder apiVersion(String apiVersion) {
      this.apiVersion = apiVersion;
      return this;
    }

    public Builder authProvider(TfvcAuthProvider authProvider) {
      this.authProvider = authProvider;
      return this;
    }

    public Builder requestTimeout(Duration requestTimeout) {
      this.requestTimeout = requestTimeout;
      return this;
    }

    public Builder retryPolicy(RetryPolicy retryPolicy) {
      this.retryPolicy = retryPolicy;
      return this;
    }

    public Builder userAgent(String userAgent) {
      this.userAgent = userAgent;
      return this;
    }

    public TfvcClientConfig build() {
      return new TfvcClientConfig(this);
    }
  }
}
