package org.jetbrains.tfsIntegration.ui;

import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;

public final class LockItemTableRow {
  private Boolean selectionStatus;
  private final String serverPath;
  private final boolean folder;
  private final String lockText;
  private final String lockOwner;

  public LockItemTableRow(Boolean selectionStatus, String serverPath, boolean folder, String lockText, String lockOwner) {
    this.selectionStatus = selectionStatus;
    this.serverPath = safe(serverPath);
    this.folder = folder;
    this.lockText = safe(lockText);
    this.lockOwner = safe(lockOwner);
  }

  public Boolean getSelectionStatus() {
    return selectionStatus;
  }

  public void setSelectionStatus(Boolean selectionStatus) {
    if (this.selectionStatus == null) {
      throw new IllegalArgumentException("State of items locked by another user cannot be changed.");
    }
    if (selectionStatus == null) {
      throw new IllegalArgumentException("Selection status must not be null.");
    }
    this.selectionStatus = selectionStatus;
  }

  public String getServerPath() {
    return serverPath;
  }

  public boolean isFolder() {
    return folder;
  }

  public String getLockText() {
    return lockText;
  }

  public String getLockOwner() {
    return lockOwner;
  }

  private static String safe(String value) {
    return value == null ? "" : SecretRedactor.redact(value);
  }
}
