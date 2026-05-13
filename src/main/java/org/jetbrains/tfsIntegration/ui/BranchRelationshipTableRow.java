package org.jetbrains.tfsIntegration.ui;

import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;

public final class BranchRelationshipTableRow {
  private final String targetPath;

  public BranchRelationshipTableRow(String targetPath) {
    this.targetPath = targetPath == null ? "" : SecretRedactor.redact(targetPath);
  }

  public String getTargetPath() {
    return targetPath;
  }

  @Override
  public String toString() {
    return targetPath;
  }
}
