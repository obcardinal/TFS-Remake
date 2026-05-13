package org.jetbrains.tfsIntegration.core.tfs.modern;

public final class TfsServerConnectionTestResult {
  public enum Kind {
    SUCCESS,
    CANCELED,
    AUTH_FAILED,
    PERMISSION_DENIED,
    UNSUPPORTED,
    FAILED
  }

  private final Kind kind;
  private final String title;
  private final String message;

  private TfsServerConnectionTestResult(Kind kind, String title, String message) {
    this.kind = kind;
    this.title = title;
    this.message = message;
  }

  static TfsServerConnectionTestResult success(String message) {
    return new TfsServerConnectionTestResult(Kind.SUCCESS, "TFS REST Connection", message);
  }

  static TfsServerConnectionTestResult authFailed(String message) {
    return new TfsServerConnectionTestResult(Kind.AUTH_FAILED, "TFS REST Authentication Failed", message);
  }

  public static TfsServerConnectionTestResult canceled(String message) {
    return new TfsServerConnectionTestResult(Kind.CANCELED, "TFS REST Connection Canceled", message);
  }

  static TfsServerConnectionTestResult permissionDenied(String message) {
    return new TfsServerConnectionTestResult(Kind.PERMISSION_DENIED, "TFS REST Permission Denied", message);
  }

  static TfsServerConnectionTestResult unsupported(String message) {
    return new TfsServerConnectionTestResult(Kind.UNSUPPORTED, "TFS REST Not Available", message);
  }

  public static TfsServerConnectionTestResult failed(String message) {
    return new TfsServerConnectionTestResult(Kind.FAILED, "TFS REST Connection Failed", message);
  }

  public Kind getKind() {
    return kind;
  }

  public String getTitle() {
    return title;
  }

  public String getMessage() {
    return message;
  }

  public boolean isSuccess() {
    return kind == Kind.SUCCESS;
  }
}
