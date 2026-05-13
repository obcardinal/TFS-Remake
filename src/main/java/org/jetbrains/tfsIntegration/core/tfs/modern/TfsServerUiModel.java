package org.jetbrains.tfsIntegration.core.tfs.modern;

import java.net.URI;

public final class TfsServerUiModel {
  private final URI serverUri;
  private final String presentableUri;
  private final TfsServerAuthStatus authStatus;
  private final boolean proxyConfigured;
  private final boolean proxyInaccessible;
  private final String workspaceStatus;

  TfsServerUiModel(URI serverUri,
                   String presentableUri,
                   TfsServerAuthStatus authStatus,
                   boolean proxyConfigured,
                   boolean proxyInaccessible,
                   String workspaceStatus) {
    this.serverUri = serverUri;
    this.presentableUri = presentableUri;
    this.authStatus = authStatus;
    this.proxyConfigured = proxyConfigured;
    this.proxyInaccessible = proxyInaccessible;
    this.workspaceStatus = workspaceStatus;
  }

  public URI getServerUri() {
    return serverUri;
  }

  public String getPresentableUri() {
    return presentableUri;
  }

  public TfsServerAuthStatus getAuthStatus() {
    return authStatus;
  }

  public boolean isProxyConfigured() {
    return proxyConfigured;
  }

  public boolean isProxyInaccessible() {
    return proxyInaccessible;
  }

  public String getProxyStatusText() {
    if (!proxyConfigured) {
      return "Not configured";
    }
    return proxyInaccessible ? "Configured, currently inaccessible" : "Configured";
  }

  public String getWorkspaceStatus() {
    return workspaceStatus;
  }
}
