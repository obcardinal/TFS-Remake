package org.jetbrains.tfsIntegration.ui.checkoutwizard;

public final class CheckoutWorkspaceMappingResult {
  private final CheckoutWorkspaceMappingStatus status;
  private final String selectedServerPath;
  private final String mappedLocalPath;
  private final String workspaceName;
  private final String sourceDescription;
  private final String message;
  private final String diagnosticMessage;

  private CheckoutWorkspaceMappingResult(CheckoutWorkspaceMappingStatus status,
                                         String selectedServerPath,
                                         String mappedLocalPath,
                                         String workspaceName,
                                         String sourceDescription,
                                         String message,
                                         String diagnosticMessage) {
    this.status = status;
    this.selectedServerPath = selectedServerPath;
    this.mappedLocalPath = mappedLocalPath;
    this.workspaceName = workspaceName;
    this.sourceDescription = sourceDescription;
    this.message = message;
    this.diagnosticMessage = diagnosticMessage;
  }

  static CheckoutWorkspaceMappingResult known(String selectedServerPath,
                                              String mappedLocalPath,
                                              String workspaceName,
                                              String sourceDescription) {
    return new CheckoutWorkspaceMappingResult(
        CheckoutWorkspaceMappingStatus.KNOWN,
        selectedServerPath,
        mappedLocalPath,
        workspaceName,
        sourceDescription,
        "Known local mapping: " + mappedLocalPath,
        "Known mapping from " + sourceDescription + " workspace=" + workspaceName);
  }

  static CheckoutWorkspaceMappingResult unknown(String selectedServerPath, String sourceDescription) {
    return new CheckoutWorkspaceMappingResult(
        CheckoutWorkspaceMappingStatus.UNKNOWN,
        selectedServerPath,
        null,
        null,
        sourceDescription,
        "No known local mapping for the selected server path.",
        "No mapping matched selected path from " + sourceDescription);
  }

  static CheckoutWorkspaceMappingResult ambiguous(String selectedServerPath, String sourceDescription) {
    return new CheckoutWorkspaceMappingResult(
        CheckoutWorkspaceMappingStatus.AMBIGUOUS,
        selectedServerPath,
        null,
        null,
        sourceDescription,
        "Multiple equally specific local mappings match the selected server path.",
        "Ambiguous mapping from " + sourceDescription);
  }

  static CheckoutWorkspaceMappingResult unsupported(String selectedServerPath,
                                                    String sourceDescription,
                                                    String message,
                                                    String diagnosticMessage) {
    return new CheckoutWorkspaceMappingResult(
        CheckoutWorkspaceMappingStatus.UNSUPPORTED,
        selectedServerPath,
        null,
        null,
        sourceDescription,
        message,
        diagnosticMessage);
  }

  static CheckoutWorkspaceMappingResult error(String selectedServerPath,
                                              String sourceDescription,
                                              String message,
                                              String diagnosticMessage) {
    return new CheckoutWorkspaceMappingResult(
        CheckoutWorkspaceMappingStatus.ERROR,
        selectedServerPath,
        null,
        null,
        sourceDescription,
        message,
        diagnosticMessage);
  }

  public CheckoutWorkspaceMappingStatus getStatus() {
    return status;
  }

  public String getSelectedServerPath() {
    return selectedServerPath;
  }

  public String getMappedLocalPath() {
    return mappedLocalPath;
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
    return CheckoutWorkspaceMappingStatus.KNOWN.equals(status);
  }
}
