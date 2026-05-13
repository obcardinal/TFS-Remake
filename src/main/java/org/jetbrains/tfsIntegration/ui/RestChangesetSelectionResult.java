package org.jetbrains.tfsIntegration.ui;

import java.util.Collections;
import java.util.List;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;

public final class RestChangesetSelectionResult {
  private final Kind kind;
  private final List<TfvcChangesetUiModel> changesets;
  private final String message;
  private final String diagnosticMessage;

  private RestChangesetSelectionResult(Kind kind,
                                       List<TfvcChangesetUiModel> changesets,
                                       String message,
                                       String diagnosticMessage) {
    this.kind = kind;
    this.changesets = changesets == null
        ? Collections.<TfvcChangesetUiModel>emptyList()
        : Collections.unmodifiableList(changesets);
    this.message = sanitize(message);
    this.diagnosticMessage = sanitize(diagnosticMessage);
  }

  public static RestChangesetSelectionResult success(List<TfvcChangesetUiModel> changesets, boolean truncated) {
    int count = changesets == null ? 0 : changesets.size();
    String message;
    if (count == 0) {
      message = "No matching changesets found.";
    } else if (truncated) {
      message = "Loaded first " + count + " changeset(s) through TFVC REST. Refine filters for more.";
    } else {
      message = "Loaded " + count + " changeset(s) through TFVC REST.";
    }
    return new RestChangesetSelectionResult(
        Kind.SUCCESS,
        changesets,
        message,
        "Read-only TFVC REST changeset query completed.");
  }

  public static RestChangesetSelectionResult invalidInput(String message) {
    return new RestChangesetSelectionResult(Kind.INVALID_INPUT, null, message, message);
  }

  public static RestChangesetSelectionResult authFailed(String message, String diagnosticMessage) {
    return new RestChangesetSelectionResult(Kind.AUTH_FAILED, null, message, diagnosticMessage);
  }

  public static RestChangesetSelectionResult permissionDenied(String message, String diagnosticMessage) {
    return new RestChangesetSelectionResult(Kind.PERMISSION_DENIED, null, message, diagnosticMessage);
  }

  public static RestChangesetSelectionResult notFound(String message, String diagnosticMessage) {
    return new RestChangesetSelectionResult(Kind.NOT_FOUND, null, message, diagnosticMessage);
  }

  public static RestChangesetSelectionResult unsupported(String message, String diagnosticMessage) {
    return new RestChangesetSelectionResult(Kind.UNSUPPORTED, null, message, diagnosticMessage);
  }

  public static RestChangesetSelectionResult failed(String message, String diagnosticMessage) {
    return new RestChangesetSelectionResult(Kind.FAILED, null, message, diagnosticMessage);
  }

  public Kind getKind() {
    return kind;
  }

  public List<TfvcChangesetUiModel> getChangesets() {
    return changesets;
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
    SUCCESS("TFS REST Changeset Search"),
    INVALID_INPUT("TFS Changeset Search Input"),
    AUTH_FAILED("TFS REST Authentication Failed"),
    PERMISSION_DENIED("TFS REST Permission Denied"),
    NOT_FOUND("TFS Changeset Search Not Found"),
    UNSUPPORTED("TFS REST Changeset Search Not Available"),
    FAILED("TFS REST Changeset Search Failed");

    private final String title;

    Kind(String title) {
      this.title = title;
    }

    public String getTitle() {
      return title;
    }
  }
}
