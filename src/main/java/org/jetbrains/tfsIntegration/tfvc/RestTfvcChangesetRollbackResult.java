package org.jetbrains.tfsIntegration.tfvc;

public final class RestTfvcChangesetRollbackResult {
  private final Kind kind;
  private final int targetChangesetId;
  private final int createdChangesetId;
  private final int changeCount;
  private final String message;
  private final String diagnostic;

  private RestTfvcChangesetRollbackResult(Kind kind,
                                          int targetChangesetId,
                                          int createdChangesetId,
                                          int changeCount,
                                          String message,
                                          String diagnostic) {
    this.kind = kind;
    this.targetChangesetId = targetChangesetId;
    this.createdChangesetId = createdChangesetId;
    this.changeCount = changeCount;
    this.message = message;
    this.diagnostic = sanitize(diagnostic);
  }

  public static RestTfvcChangesetRollbackResult success(int targetChangesetId, TfvcChangeset changeset, int changeCount) {
    return new RestTfvcChangesetRollbackResult(
        Kind.SUCCESS,
        targetChangesetId,
        changeset.getChangesetId(),
        changeCount,
        "Created rollback changeset " + changeset.getChangesetId()
            + " for changeset " + targetChangesetId + ".",
        null);
  }

  public static RestTfvcChangesetRollbackResult validationError(int targetChangesetId, String message) {
    return new RestTfvcChangesetRollbackResult(Kind.VALIDATION_ERROR, targetChangesetId, 0, 0, message, message);
  }

  public static RestTfvcChangesetRollbackResult unsupported(int targetChangesetId, String message, String diagnostic) {
    return new RestTfvcChangesetRollbackResult(Kind.UNSUPPORTED, targetChangesetId, 0, 0, message, diagnostic);
  }

  public static RestTfvcChangesetRollbackResult staleTarget(int targetChangesetId, String message) {
    return new RestTfvcChangesetRollbackResult(Kind.STALE_TARGET, targetChangesetId, 0, 0, message, message);
  }

  public static RestTfvcChangesetRollbackResult authenticationFailed(int targetChangesetId, String message, String diagnostic) {
    return new RestTfvcChangesetRollbackResult(Kind.AUTHENTICATION_FAILED, targetChangesetId, 0, 0, message, diagnostic);
  }

  public static RestTfvcChangesetRollbackResult permissionDenied(int targetChangesetId, String message, String diagnostic) {
    return new RestTfvcChangesetRollbackResult(Kind.PERMISSION_DENIED, targetChangesetId, 0, 0, message, diagnostic);
  }

  public static RestTfvcChangesetRollbackResult notFound(int targetChangesetId, String message, String diagnostic) {
    return new RestTfvcChangesetRollbackResult(Kind.NOT_FOUND, targetChangesetId, 0, 0, message, diagnostic);
  }

  public static RestTfvcChangesetRollbackResult failed(int targetChangesetId, String message, String diagnostic) {
    return new RestTfvcChangesetRollbackResult(Kind.ERROR, targetChangesetId, 0, 0, message, diagnostic);
  }

  public Kind getKind() {
    return kind;
  }

  public int getTargetChangesetId() {
    return targetChangesetId;
  }

  public int getCreatedChangesetId() {
    return createdChangesetId;
  }

  public int getChangeCount() {
    return changeCount;
  }

  public String getMessage() {
    return message;
  }

  public String getDiagnostic() {
    return diagnostic;
  }

  public boolean isSuccess() {
    return kind == Kind.SUCCESS;
  }

  private static String sanitize(String value) {
    return value == null ? null : SecretRedactor.redact(value);
  }

  public enum Kind {
    SUCCESS,
    VALIDATION_ERROR,
    UNSUPPORTED,
    STALE_TARGET,
    AUTHENTICATION_FAILED,
    PERMISSION_DENIED,
    NOT_FOUND,
    ERROR
  }
}
