package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;

public final class LocalFileServerPathResult {
  private final LocalFileServerPathStatus status;
  private final String localPath;
  private final String serverPath;
  private final String workspaceName;
  private final String sourceDescription;
  private final String message;
  private final String diagnosticMessage;

  private LocalFileServerPathResult(LocalFileServerPathStatus status,
                                    String localPath,
                                    String serverPath,
                                    String workspaceName,
                                    String sourceDescription,
                                    String message,
                                    String diagnosticMessage) {
    this.status = status;
    this.localPath = redact(localPath);
    this.serverPath = serverPath;
    this.workspaceName = redact(workspaceName);
    this.sourceDescription = redact(sourceDescription);
    this.message = redact(message);
    this.diagnosticMessage = redact(diagnosticMessage);
  }

  static LocalFileServerPathResult known(String localPath,
                                         String serverPath,
                                         String workspaceName,
                                         String sourceDescription) {
    return new LocalFileServerPathResult(
        LocalFileServerPathStatus.KNOWN,
        localPath,
        serverPath,
        workspaceName,
        sourceDescription,
        "Known TFVC server path: " + serverPath,
        "Known local-file mapping from " + sourceDescription + " workspace=" + workspaceName);
  }

  static LocalFileServerPathResult unknown(String localPath, String sourceDescription) {
    return new LocalFileServerPathResult(
        LocalFileServerPathStatus.UNKNOWN,
        localPath,
        null,
        null,
        sourceDescription,
        "No known TFVC server path for the selected local file.",
        "No local mapping matched selected path from " + sourceDescription);
  }

  static LocalFileServerPathResult ambiguous(String localPath, String sourceDescription) {
    return new LocalFileServerPathResult(
        LocalFileServerPathStatus.AMBIGUOUS,
        localPath,
        null,
        null,
        sourceDescription,
        "Multiple equally specific TFVC mappings match the selected local file.",
        "Ambiguous local-file mapping from " + sourceDescription);
  }

  static LocalFileServerPathResult unsupported(String localPath,
                                               String sourceDescription,
                                               String message,
                                               String diagnosticMessage) {
    return new LocalFileServerPathResult(
        LocalFileServerPathStatus.UNSUPPORTED,
        localPath,
        null,
        null,
        sourceDescription,
        message,
        diagnosticMessage);
  }

  static LocalFileServerPathResult error(String localPath,
                                         String sourceDescription,
                                         String message,
                                         String diagnosticMessage) {
    return new LocalFileServerPathResult(
        LocalFileServerPathStatus.ERROR,
        localPath,
        null,
        null,
        sourceDescription,
        message,
        diagnosticMessage);
  }

  public LocalFileServerPathStatus getStatus() {
    return status;
  }

  public String getLocalPath() {
    return localPath;
  }

  public String getServerPath() {
    return serverPath;
  }

  public String getWorkspaceName() {
    return workspaceName;
  }

  public String getSourceDescription() {
    return sourceDescription;
  }

  public String getMessage() {
    return message;
  }

  public String getDiagnosticMessage() {
    return diagnosticMessage;
  }

  public boolean isKnown() {
    return LocalFileServerPathStatus.KNOWN.equals(status);
  }

  private static String redact(String value) {
    return value == null ? null : SecretRedactor.redact(value);
  }
}
