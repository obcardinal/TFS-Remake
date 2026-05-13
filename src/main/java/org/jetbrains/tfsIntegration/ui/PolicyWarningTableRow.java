package org.jetbrains.tfsIntegration.ui;

import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;

public final class PolicyWarningTableRow {
  private final int payloadIndex;
  private final String message;
  private final String tooltipText;
  private final boolean notInstalledPolicy;

  public PolicyWarningTableRow(int payloadIndex, String message, String tooltipText, boolean notInstalledPolicy) {
    this.payloadIndex = payloadIndex;
    this.message = safe(message);
    this.tooltipText = safe(tooltipText);
    this.notInstalledPolicy = notInstalledPolicy;
  }

  public int getPayloadIndex() {
    return payloadIndex;
  }

  public String getMessage() {
    return message;
  }

  public String getTooltipText() {
    return tooltipText;
  }

  public boolean isNotInstalledPolicy() {
    return notInstalledPolicy;
  }

  private static String safe(String value) {
    return value == null ? "" : SecretRedactor.redact(value);
  }
}
