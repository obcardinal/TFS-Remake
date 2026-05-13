package org.jetbrains.tfsIntegration.core;

import org.jetbrains.tfsIntegration.tfvc.RestTfvcIdeCheckinInput;
import org.jetbrains.tfsIntegration.ui.checkoutwizard.CheckoutWorkspaceMapping;

public final class RestTfvcWorkspaceMapping {
  private String serverUri;
  private String workspaceName;
  private String serverPath;
  private String localPath;
  private boolean active = true;

  public RestTfvcWorkspaceMapping() {
  }

  public RestTfvcWorkspaceMapping(String serverUri,
                                  String workspaceName,
                                  String serverPath,
                                  String localPath,
                                  boolean active) {
    this.serverUri = clean(serverUri);
    this.workspaceName = clean(workspaceName);
    this.serverPath = clean(serverPath);
    this.localPath = clean(localPath);
    this.active = active;
  }

  public String getServerUri() {
    return serverUri;
  }

  public void setServerUri(String serverUri) {
    this.serverUri = clean(serverUri);
  }

  public String getWorkspaceName() {
    return workspaceName;
  }

  public void setWorkspaceName(String workspaceName) {
    this.workspaceName = clean(workspaceName);
  }

  public String getServerPath() {
    return serverPath;
  }

  public void setServerPath(String serverPath) {
    this.serverPath = clean(serverPath);
  }

  public String getLocalPath() {
    return localPath;
  }

  public void setLocalPath(String localPath) {
    this.localPath = clean(localPath);
  }

  public boolean isActive() {
    return active;
  }

  public void setActive(boolean active) {
    this.active = active;
  }

  public boolean hasRequiredTuple() {
    return notBlank(serverPath) && notBlank(localPath);
  }

  CheckoutWorkspaceMapping toCheckoutMapping() {
    return new CheckoutWorkspaceMapping(workspaceName, serverPath, localPath, active);
  }

  RestTfvcIdeCheckinInput.WorkspaceMapping toIdeMapping() {
    return new RestTfvcIdeCheckinInput.WorkspaceMapping(workspaceName, serverPath, localPath, active);
  }

  private static boolean notBlank(String value) {
    return value != null && !value.trim().isEmpty();
  }

  private static String clean(String value) {
    return value == null ? null : value.trim();
  }
}
