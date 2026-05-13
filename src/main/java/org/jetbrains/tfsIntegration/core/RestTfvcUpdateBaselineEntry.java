package org.jetbrains.tfsIntegration.core;

public final class RestTfvcUpdateBaselineEntry {
  private String serverUri;
  private String workspaceName;
  private String workspaceOwner;
  private String rootServerPath;
  private String rootLocalPath;
  private int latestChangesetId;
  private long updatedAtMillis;

  public RestTfvcUpdateBaselineEntry() {
  }

  public RestTfvcUpdateBaselineEntry(String serverUri,
                                     String workspaceName,
                                     String workspaceOwner,
                                     String rootServerPath,
                                     String rootLocalPath,
                                     int latestChangesetId,
                                     long updatedAtMillis) {
    this.serverUri = clean(serverUri);
    this.workspaceName = clean(workspaceName);
    this.workspaceOwner = clean(workspaceOwner);
    this.rootServerPath = clean(rootServerPath);
    this.rootLocalPath = clean(rootLocalPath);
    this.latestChangesetId = latestChangesetId;
    this.updatedAtMillis = updatedAtMillis;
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

  public String getRootServerPath() {
    return rootServerPath;
  }

  public void setRootServerPath(String rootServerPath) {
    this.rootServerPath = clean(rootServerPath);
  }

  public String getRootLocalPath() {
    return rootLocalPath;
  }

  public void setRootLocalPath(String rootLocalPath) {
    this.rootLocalPath = clean(rootLocalPath);
  }

  public int getLatestChangesetId() {
    return latestChangesetId;
  }

  public void setLatestChangesetId(int latestChangesetId) {
    this.latestChangesetId = latestChangesetId;
  }

  public long getUpdatedAtMillis() {
    return updatedAtMillis;
  }

  public void setUpdatedAtMillis(long updatedAtMillis) {
    this.updatedAtMillis = updatedAtMillis;
  }

  RestTfvcUpdateBaselineEntry copy() {
    return new RestTfvcUpdateBaselineEntry(
        serverUri,
        workspaceName,
        workspaceOwner,
        rootServerPath,
        rootLocalPath,
        latestChangesetId,
        updatedAtMillis);
  }

  boolean hasRequiredTuple() {
    return notBlank(serverUri)
        && notBlank(workspaceName)
        && notBlank(workspaceOwner)
        && notBlank(rootServerPath)
        && notBlank(rootLocalPath)
        && latestChangesetId > 0;
  }

  private static boolean notBlank(String value) {
    return value != null && !value.trim().isEmpty();
  }

  private static String clean(String value) {
    return value == null ? null : value.trim();
  }
}
