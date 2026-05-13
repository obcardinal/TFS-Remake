package org.jetbrains.tfsIntegration.ui;

import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;

public final class RestItemInfoResult {
  private final Kind kind;
  private final RestItemInfoModel model;
  private final String localPath;
  private final String message;
  private final String diagnosticMessage;

  private RestItemInfoResult(Kind kind,
                             RestItemInfoModel model,
                             String localPath,
                             String message,
                             String diagnosticMessage) {
    this.kind = kind;
    this.model = model;
    this.localPath = localPath;
    this.message = sanitize(message);
    this.diagnosticMessage = sanitize(diagnosticMessage);
  }

  public static RestItemInfoResult success(RestItemInfoModel model) {
    return new RestItemInfoResult(
        Kind.SUCCESS,
        model,
        model == null ? null : model.getLocalPath(),
        "TFS item metadata loaded through REST.",
        "Read-only TFVC REST item metadata loaded without content download.");
  }

  public static RestItemInfoResult serverPathUnavailable(String localPath) {
    return new RestItemInfoResult(
        Kind.UNSUPPORTED,
        null,
        localPath,
        "TFS server path is not available for the selected file in REST-only mode.",
        "Selected ItemInfo path did not use old workspace/cache lookup and no source-owned server path was available.");
  }

  public static RestItemInfoResult authFailed(String message, String diagnosticMessage) {
    return new RestItemInfoResult(Kind.AUTH_FAILED, null, null, message, diagnosticMessage);
  }

  public static RestItemInfoResult permissionDenied(String message, String diagnosticMessage) {
    return new RestItemInfoResult(Kind.PERMISSION_DENIED, null, null, message, diagnosticMessage);
  }

  public static RestItemInfoResult notFound(String message, String diagnosticMessage) {
    return new RestItemInfoResult(Kind.NOT_FOUND, null, null, message, diagnosticMessage);
  }

  public static RestItemInfoResult unsupported(String message, String diagnosticMessage) {
    return new RestItemInfoResult(Kind.UNSUPPORTED, null, null, message, diagnosticMessage);
  }

  public static RestItemInfoResult failed(String message, String diagnosticMessage) {
    return new RestItemInfoResult(Kind.FAILED, null, null, message, diagnosticMessage);
  }

  public Kind getKind() {
    return kind;
  }

  public RestItemInfoModel getModel() {
    return model;
  }

  public String getLocalPath() {
    return localPath;
  }

  public String getMessage() {
    return message;
  }

  public String getDiagnosticMessage() {
    return diagnosticMessage;
  }

  public boolean isSuccess() {
    return Kind.SUCCESS.equals(kind);
  }

  private static String sanitize(String value) {
    return value == null ? "" : SecretRedactor.redact(value);
  }

  public enum Kind {
    SUCCESS("Loaded"),
    AUTH_FAILED("Authentication failed"),
    PERMISSION_DENIED("Permission denied"),
    NOT_FOUND("Item not found"),
    UNSUPPORTED("Unsupported"),
    FAILED("Failed");

    private final String displayText;

    Kind(String displayText) {
      this.displayText = displayText;
    }

    public String getDisplayText() {
      return displayText;
    }
  }
}
