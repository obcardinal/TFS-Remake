package org.jetbrains.tfsIntegration.tfvc;

public final class RestTfvcChangesetCommentUpdateResult {
  private final Kind kind;
  private final int changesetId;
  private final String updatedComment;
  private final String message;
  private final String diagnostic;

  private RestTfvcChangesetCommentUpdateResult(Kind kind,
                                               int changesetId,
                                               String updatedComment,
                                               String message,
                                               String diagnostic) {
    this.kind = kind;
    this.changesetId = changesetId;
    this.updatedComment = updatedComment == null ? "" : updatedComment;
    this.message = SecretRedactor.redact(message == null ? "" : message);
    this.diagnostic = diagnostic == null ? null : SecretRedactor.redact(diagnostic);
  }

  public static RestTfvcChangesetCommentUpdateResult success(int changesetId, String updatedComment) {
    return new RestTfvcChangesetCommentUpdateResult(
        Kind.SUCCESS,
        changesetId,
        updatedComment,
        "Changeset " + changesetId + " comment was updated through TFVC REST.",
        null);
  }

  public static RestTfvcChangesetCommentUpdateResult legacySoapSuccess(int changesetId, String updatedComment) {
    return new RestTfvcChangesetCommentUpdateResult(
        Kind.SUCCESS,
        changesetId,
        updatedComment,
        "Changeset " + changesetId + " comment was updated through legacy TFVC SOAP metadata update.",
        null);
  }

  public static RestTfvcChangesetCommentUpdateResult invalidInput(int changesetId, String message) {
    return new RestTfvcChangesetCommentUpdateResult(Kind.INVALID_INPUT, changesetId, null, message, message);
  }

  public static RestTfvcChangesetCommentUpdateResult unsupported(int changesetId, String message, String diagnostic) {
    return new RestTfvcChangesetCommentUpdateResult(Kind.UNSUPPORTED, changesetId, null, message, diagnostic);
  }

  public static RestTfvcChangesetCommentUpdateResult authFailed(int changesetId, String diagnostic) {
    return new RestTfvcChangesetCommentUpdateResult(
        Kind.AUTHENTICATION_FAILED,
        changesetId,
        null,
        "TFVC REST rejected the changeset comment update because authentication failed.",
        diagnostic);
  }

  public static RestTfvcChangesetCommentUpdateResult permissionDenied(int changesetId, String diagnostic) {
    return new RestTfvcChangesetCommentUpdateResult(
        Kind.PERMISSION_DENIED,
        changesetId,
        null,
        "TFVC REST rejected the changeset comment update because the current user does not have permission.",
        diagnostic);
  }

  public static RestTfvcChangesetCommentUpdateResult notFound(int changesetId, String diagnostic) {
    return new RestTfvcChangesetCommentUpdateResult(
        Kind.NOT_FOUND,
        changesetId,
        null,
        "TFVC changeset " + changesetId + " was not found.",
        diagnostic);
  }

  public static RestTfvcChangesetCommentUpdateResult failed(int changesetId, String message, String diagnostic) {
    return new RestTfvcChangesetCommentUpdateResult(Kind.FAILED, changesetId, null, message, diagnostic);
  }

  public boolean isSuccess() {
    return kind == Kind.SUCCESS;
  }

  public Kind getKind() {
    return kind;
  }

  public int getChangesetId() {
    return changesetId;
  }

  public String getUpdatedComment() {
    return updatedComment;
  }

  public String getMessage() {
    return message;
  }

  public String getDiagnostic() {
    return diagnostic;
  }

  public enum Kind {
    SUCCESS,
    INVALID_INPUT,
    UNSUPPORTED,
    AUTHENTICATION_FAILED,
    PERMISSION_DENIED,
    NOT_FOUND,
    FAILED
  }
}
