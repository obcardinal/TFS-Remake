package org.jetbrains.tfsIntegration.core;

public final class RestTfvcPendingRemoveEntry {
  private String serverUri;
  private String workspaceName;
  private String workspaceOwner;
  private String serverPath;
  private String localPath;
  private boolean directory;
  private long createdAtMillis;

  public RestTfvcPendingRemoveEntry() {
  }

  public RestTfvcPendingRemoveEntry(String serverUri,
                                    String workspaceName,
                                    String workspaceOwner,
                                    String serverPath,
                                    String localPath,
                                    boolean directory,
                                    long createdAtMillis) {
    this.serverUri = clean(serverUri);
    this.workspaceName = clean(workspaceName);
    this.workspaceOwner = clean(workspaceOwner);
    this.serverPath = clean(serverPath);
    this.localPath = clean(localPath);
    this.directory = directory;
    this.createdAtMillis = createdAtMillis;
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

  public String getWorkspaceOwner() {
    return workspaceOwner;
  }

  public void setWorkspaceOwner(String workspaceOwner) {
    this.workspaceOwner = clean(workspaceOwner);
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

  public boolean isDirectory() {
    return directory;
  }

  public void setDirectory(boolean directory) {
    this.directory = directory;
  }

  public long getCreatedAtMillis() {
    return createdAtMillis;
  }

  public void setCreatedAtMillis(long createdAtMillis) {
    this.createdAtMillis = createdAtMillis;
  }

  RestTfvcPendingRemoveEntry copy() {
    return new RestTfvcPendingRemoveEntry(
        serverUri,
        workspaceName,
        workspaceOwner,
        serverPath,
        localPath,
        directory,
        createdAtMillis);
  }

  boolean hasRequiredTuple() {
    return notBlank(serverUri)
        && notBlank(workspaceName)
        && notBlank(workspaceOwner)
        && notBlank(serverPath)
        && notBlank(localPath);
  }

  private static boolean notBlank(String value) {
    return value != null && !value.trim().isEmpty();
  }

  private static String clean(String value) {
    return value == null ? null : value.trim();
  }
}
