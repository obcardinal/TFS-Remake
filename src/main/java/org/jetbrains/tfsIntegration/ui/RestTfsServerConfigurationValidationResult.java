package org.jetbrains.tfsIntegration.ui;

import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;

public final class RestTfsServerConfigurationValidationResult {
  private static final RestTfsServerConfigurationValidationResult VALID =
      new RestTfsServerConfigurationValidationResult(true, null);

  private final boolean valid;
  private final String message;

  private RestTfsServerConfigurationValidationResult(boolean valid, @Nullable String message) {
    this.valid = valid;
    this.message = SecretRedactor.redact(message);
  }

  public static RestTfsServerConfigurationValidationResult valid() {
    return VALID;
  }

  public static RestTfsServerConfigurationValidationResult invalid(String message) {
    return new RestTfsServerConfigurationValidationResult(false, message);
  }

  public boolean isValid() {
    return valid;
  }

  @Nullable
  public String getMessage() {
    return message;
  }
}
