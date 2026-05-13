package org.jetbrains.tfsIntegration.ui;

import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;

public final class RestLabelDetailsResult {
  private final Kind kind;
  private final RestLabelDetailsModel details;
  private final String message;
  private final String diagnosticMessage;

  private RestLabelDetailsResult(Kind kind,
                                 RestLabelDetailsModel details,
                                 String message,
                                 String diagnosticMessage) {
    this.kind = kind;
    this.details = details;
    this.message = sanitize(message);
    this.diagnosticMessage = sanitize(diagnosticMessage);
  }

  public static RestLabelDetailsResult success(RestLabelDetailsModel details) {
    int count = details == null ? 0 : details.getItems().size();
    String message;
    if (details == null || !details.isItemsLoaded()) {
      message = "Loaded label metadata only through TFVC REST. Label item listing is not available for this label.";
    } else if (count == 0) {
      message = "Loaded label metadata through TFVC REST. No label items were returned.";
    } else if (details.isItemsTruncated()) {
      message = "Loaded label metadata and first " + count + " item(s) through TFVC REST.";
    } else {
      message = "Loaded label metadata and " + count + " item(s) through TFVC REST.";
    }
    return new RestLabelDetailsResult(Kind.SUCCESS, details, message, "Read-only TFVC REST label details query completed.");
  }

  public static RestLabelDetailsResult invalidInput(String message) {
    return new RestLabelDetailsResult(Kind.INVALID_INPUT, null, message, message);
  }

  public static RestLabelDetailsResult authFailed(String message, String diagnosticMessage) {
    return new RestLabelDetailsResult(Kind.AUTH_FAILED, null, message, diagnosticMessage);
  }

  public static RestLabelDetailsResult permissionDenied(String message, String diagnosticMessage) {
    return new RestLabelDetailsResult(Kind.PERMISSION_DENIED, null, message, diagnosticMessage);
  }

  public static RestLabelDetailsResult notFound(String message, String diagnosticMessage) {
    return new RestLabelDetailsResult(Kind.NOT_FOUND, null, message, diagnosticMessage);
  }

  public static RestLabelDetailsResult unsupported(String message, String diagnosticMessage) {
    return new RestLabelDetailsResult(Kind.UNSUPPORTED, null, message, diagnosticMessage);
  }

  public static RestLabelDetailsResult failed(String message, String diagnosticMessage) {
    return new RestLabelDetailsResult(Kind.FAILED, null, message, diagnosticMessage);
  }

  public Kind getKind() {
    return kind;
  }

  public RestLabelDetailsModel getDetails() {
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
    SUCCESS("TFS REST Label Details"),
    INVALID_INPUT("TFS Label Details Input"),
    AUTH_FAILED("TFS REST Authentication Failed"),
    PERMISSION_DENIED("TFS REST Permission Denied"),
    NOT_FOUND("TFS Label Not Found"),
    UNSUPPORTED("TFS REST Label Details Not Available"),
    FAILED("TFS REST Label Details Failed");

    private final String title;

    Kind(String title) {
      this.title = title;
    }

    public String getTitle() {
      return title;
    }
  }
}
