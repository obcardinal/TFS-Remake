package org.jetbrains.tfsIntegration.tfvc;

public final class RestTfvcCheckinResult {
  private final Kind kind;
  private final int changesetId;
  private final String message;
  private final String diagnostic;

  private RestTfvcCheckinResult(Kind kind, int changesetId, String message, String diagnostic) {
    this.kind = kind;
    this.changesetId = changesetId;
    this.message = message;
    this.diagnostic = diagnostic;
  }

  public static RestTfvcCheckinResult success(TfvcChangeset changeset) {
    return new RestTfvcCheckinResult(
        Kind.SUCCESS,
        changeset.getChangesetId(),
        "REST TFVC changeset " + changeset.getChangesetId() + " was created.",
        null);
  }

  public static RestTfvcCheckinResult empty(String message) {
    return new RestTfvcCheckinResult(Kind.EMPTY, 0, message, null);
  }

  public static RestTfvcCheckinResult validationError(String message) {
    return new RestTfvcCheckinResult(Kind.VALIDATION_ERROR, 0, message, null);
  }

  public static RestTfvcCheckinResult unsupportedChangeType(String message) {
    return new RestTfvcCheckinResult(Kind.UNSUPPORTED_CHANGE_TYPE, 0, message, null);
  }

  public static RestTfvcCheckinResult localContentUnavailable(String message, String diagnostic) {
    return new RestTfvcCheckinResult(Kind.LOCAL_CONTENT_UNAVAILABLE, 0, message, sanitize(diagnostic));
  }

  public static RestTfvcCheckinResult authenticationFailed(String message, String diagnostic) {
    return new RestTfvcCheckinResult(Kind.AUTHENTICATION_FAILED, 0, message, sanitize(diagnostic));
  }

  public static RestTfvcCheckinResult permissionDenied(String message, String diagnostic) {
    return new RestTfvcCheckinResult(Kind.PERMISSION_DENIED, 0, message, sanitize(diagnostic));
  }

  public static RestTfvcCheckinResult notFound(String message, String diagnostic) {
    return new RestTfvcCheckinResult(Kind.NOT_FOUND, 0, message, sanitize(diagnostic));
  }

  public static RestTfvcCheckinResult unsupported(String message, String diagnostic) {
    return new RestTfvcCheckinResult(Kind.UNSUPPORTED, 0, message, sanitize(diagnostic));
  }

  public static RestTfvcCheckinResult failed(String message, String diagnostic) {
    return new RestTfvcCheckinResult(Kind.ERROR, 0, message, sanitize(diagnostic));
  }

  public Kind getKind() {
    return kind;
  }

  public int getChangesetId() {
    return changesetId;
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
    EMPTY,
    VALIDATION_ERROR,
    UNSUPPORTED_CHANGE_TYPE,
    LOCAL_CONTENT_UNAVAILABLE,
    AUTHENTICATION_FAILED,
    PERMISSION_DENIED,
    NOT_FOUND,
    UNSUPPORTED,
    ERROR
  }
}
