package org.jetbrains.tfsIntegration.ui;

import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;

public final class ConflictTableRow {
  private final String name;

  public ConflictTableRow(String name) {
    this.name = name == null ? "" : SecretRedactor.redact(name);
  }

  public String getName() {
    return name;
  }
}
