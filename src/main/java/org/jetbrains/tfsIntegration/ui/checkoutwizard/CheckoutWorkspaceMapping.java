package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import org.jetbrains.tfsIntegration.core.tfs.WorkingFolderInfo;

public final class CheckoutWorkspaceMapping {
  private final String workspaceName;
  private final String serverPath;
  private final String localPath;
  private final boolean active;

  public CheckoutWorkspaceMapping(String workspaceName, String serverPath, String localPath) {
    this(workspaceName, serverPath, localPath, true);
  }

  public CheckoutWorkspaceMapping(String workspaceName, String serverPath, String localPath, boolean active) {
    this.workspaceName = workspaceName == null || workspaceName.trim().isEmpty()
        ? "unknown workspace"
        : workspaceName.trim();
    this.serverPath = CheckoutServerPathEntry.normalize(serverPath);
    this.localPath = localPath == null ? null : localPath.trim();
    this.active = active;
  }

  public static CheckoutWorkspaceMapping fromWorkingFolderInfo(String workspaceName, WorkingFolderInfo workingFolder) {
    if (workingFolder == null) {
      throw new IllegalArgumentException("workingFolder must not be null");
    }
    return new CheckoutWorkspaceMapping(
        workspaceName,
        workingFolder.getServerPath(),
        workingFolder.getLocalPath().getPath(),
        WorkingFolderInfo.Status.Active.equals(workingFolder.getStatus()));
  }

  public String getWorkspaceName() {
    return workspaceName;
  }

  public String getServerPath() {
    return serverPath;
  }

  public String getLocalPath() {
    return localPath;
  }

  public boolean isActive() {
    return active;
  }
}
