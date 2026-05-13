package org.jetbrains.tfsIntegration.ui;

import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;

public final class RestTfvcWorkspaceMappingValidationResult {
  public enum Kind {
    VALID,
    DUPLICATE_ACTIVE_MAPPING,
    AMBIGUOUS_ACTIVE_LOCAL_PATH,
    INVALID
  }

  private static final RestTfvcWorkspaceMappingValidationResult VALID =
      new RestTfvcWorkspaceMappingValidationResult(Kind.VALID, null);

  private final Kind kind;
  private final String message;

  private RestTfvcWorkspaceMappingValidationResult(Kind kind, @Nullable String message) {
    this.kind = kind;
    this.message = SecretRedactor.redact(message);
  }

  public static RestTfvcWorkspaceMappingValidationResult valid() {
    return VALID;
  }

  public static RestTfvcWorkspaceMappingValidationResult invalid(String message) {
    return new RestTfvcWorkspaceMappingValidationResult(Kind.INVALID, message);
  }

  public static RestTfvcWorkspaceMappingValidationResult invalid(Kind kind, String message) {
    if (kind == null || Kind.VALID.equals(kind)) {
      return invalid(message);
    }
    return new RestTfvcWorkspaceMappingValidationResult(kind, message);
  }

  public boolean isValid() {
    return Kind.VALID.equals(kind);
  }

  public boolean isRecoverableDuplicateState() {
    return Kind.DUPLICATE_ACTIVE_MAPPING.equals(kind) || Kind.AMBIGUOUS_ACTIVE_LOCAL_PATH.equals(kind);
  }

  public Kind getKind() {
    return kind;
  }

  @Nullable
  public String getMessage() {
    return message;
  }
}
