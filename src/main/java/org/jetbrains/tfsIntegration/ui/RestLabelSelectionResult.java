package org.jetbrains.tfsIntegration.ui;

import java.util.Collections;
import java.util.List;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;

public final class RestLabelSelectionResult {
  private final Kind kind;
  private final List<TfvcLabelUiModel> labels;
  private final String message;
  private final String diagnosticMessage;

  private RestLabelSelectionResult(Kind kind,
                                   List<TfvcLabelUiModel> labels,
                                   String message,
                                   String diagnosticMessage) {
    this.kind = kind;
    this.labels = labels == null
        ? Collections.<TfvcLabelUiModel>emptyList()
        : Collections.unmodifiableList(labels);
    this.message = sanitize(message);
    this.diagnosticMessage = sanitize(diagnosticMessage);
  }

  public static RestLabelSelectionResult success(List<TfvcLabelUiModel> labels) {
    int count = labels == null ? 0 : labels.size();
    return new RestLabelSelectionResult(
        Kind.SUCCESS,
        labels,
        count == 0 ? "No labels found." : "Loaded " + count + " label(s) through TFVC REST.",
        "Read-only TFVC REST label query completed.");
  }

  public static RestLabelSelectionResult authFailed(String message, String diagnosticMessage) {
    return new RestLabelSelectionResult(Kind.AUTH_FAILED, null, message, diagnosticMessage);
  }

  public static RestLabelSelectionResult permissionDenied(String message, String diagnosticMessage) {
    return new RestLabelSelectionResult(Kind.PERMISSION_DENIED, null, message, diagnosticMessage);
  }

  public static RestLabelSelectionResult notFound(String message, String diagnosticMessage) {
    return new RestLabelSelectionResult(Kind.NOT_FOUND, null, message, diagnosticMessage);
  }

  public static RestLabelSelectionResult unsupported(String message, String diagnosticMessage) {
    return new RestLabelSelectionResult(Kind.UNSUPPORTED, null, message, diagnosticMessage);
  }

  public static RestLabelSelectionResult failed(String message, String diagnosticMessage) {
    return new RestLabelSelectionResult(Kind.FAILED, null, message, diagnosticMessage);
  }

  public Kind getKind() {
    return kind;
  }

  public List<TfvcLabelUiModel> getLabels() {
    return labels;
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
    SUCCESS("TFS REST Label Search"),
    AUTH_FAILED("TFS REST Authentication Failed"),
    PERMISSION_DENIED("TFS REST Permission Denied"),
    NOT_FOUND("TFS Label Not Found"),
    UNSUPPORTED("TFS REST Label Search Not Available"),
    FAILED("TFS REST Label Search Failed");

    private final String title;

    Kind(String title) {
      this.title = title;
    }

    public String getTitle() {
      return title;
    }
  }
}
