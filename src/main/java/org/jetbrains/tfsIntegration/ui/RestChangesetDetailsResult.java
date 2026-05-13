package org.jetbrains.tfsIntegration.ui;

import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;

public final class RestChangesetDetailsResult {
  private final Kind kind;
  private final RestChangesetDetailsModel details;
  private final String message;
  private final String diagnosticMessage;

  private RestChangesetDetailsResult(Kind kind,
                                     RestChangesetDetailsModel details,
                                     String message,
                                     String diagnosticMessage) {
    this.kind = kind;
    this.details = details;
    this.message = sanitize(message);
    this.diagnosticMessage = sanitize(diagnosticMessage);
  }

  public static RestChangesetDetailsResult success(RestChangesetDetailsModel details) {
    int count = details == null ? 0 : details.getChangedItems().size();
    String message;
    if (count == 0) {
      message = "Loaded changeset metadata through TFVC REST. No changed files were returned.";
    } else if (details.isTruncated()) {
      message = "Loaded changeset metadata and first " + count
          + " changed item(s) through TFVC REST. Refine or page in another view for more.";
    } else {
      message = "Loaded changeset metadata and " + count + " changed item(s) through TFVC REST.";
    }
    return new RestChangesetDetailsResult(
        Kind.SUCCESS,
        details,
        message,
        "Read-only TFVC REST changeset details query completed.");
  }

  public static RestChangesetDetailsResult invalidInput(String message) {
    return new RestChangesetDetailsResult(Kind.INVALID_INPUT, null, message, message);
  }

  public static RestChangesetDetailsResult authFailed(String message, String diagnosticMessage) {
    return new RestChangesetDetailsResult(Kind.AUTH_FAILED, null, message, diagnosticMessage);
  }

  public static RestChangesetDetailsResult permissionDenied(String message, String diagnosticMessage) {
    return new RestChangesetDetailsResult(Kind.PERMISSION_DENIED, null, message, diagnosticMessage);
  }

  public static RestChangesetDetailsResult notFound(String message, String diagnosticMessage) {
    return new RestChangesetDetailsResult(Kind.NOT_FOUND, null, message, diagnosticMessage);
  }

  public static RestChangesetDetailsResult unsupported(String message, String diagnosticMessage) {
    return new RestChangesetDetailsResult(Kind.UNSUPPORTED, null, message, diagnosticMessage);
  }

  public static RestChangesetDetailsResult failed(String message, String diagnosticMessage) {
    return new RestChangesetDetailsResult(Kind.FAILED, null, message, diagnosticMessage);
  }

  public Kind getKind() {
    return kind;
  }

  public RestChangesetDetailsModel getDetails() {
    return details;
  }

  public String getMessage() {
    return message;
  }

  public String getDiagnosticMessage() {
    return diagnosticMessage;
  }

  public boolean isSuccess() {
    return kind == Kind.SUCCESS;
  }

  public String getTitle() {
    return kind.getTitle();
  }

  private static String sanitize(String value) {
    return value == null ? "" : SecretRedactor.redact(value);
  }

  public enum Kind {
    SUCCESS("TFS REST Changeset Details"),
    INVALID_INPUT("TFS Changeset Details Input"),
    AUTH_FAILED("TFS REST Authentication Failed"),
    PERMISSION_DENIED("TFS REST Permission Denied"),
    NOT_FOUND("TFS Changeset Not Found"),
    UNSUPPORTED("TFS REST Changeset Details Not Available"),
    FAILED("TFS REST Changeset Details Failed");

    private final String title;

    Kind(String title) {
      this.title = title;
    }

    public String getTitle() {
      return title;
    }
  }
}
