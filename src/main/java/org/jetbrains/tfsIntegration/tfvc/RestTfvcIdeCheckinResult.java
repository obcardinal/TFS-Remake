package org.jetbrains.tfsIntegration.tfvc;

public final class RestTfvcIdeCheckinResult {
  private final Kind kind;
  private final UnsupportedReason reason;
  private final String message;
  private final String diagnostic;
  private final RestTfvcCheckinRequest request;
  private final RestTfvcCheckinResult serviceResult;

  private RestTfvcIdeCheckinResult(Kind kind,
                                   UnsupportedReason reason,
                                   String message,
                                   String diagnostic,
                                   RestTfvcCheckinRequest request,
                                   RestTfvcCheckinResult serviceResult) {
    this.kind = kind;
    this.reason = reason;
    this.message = message;
    this.diagnostic = diagnostic == null ? null : SecretRedactor.redact(diagnostic);
    this.request = request;
    this.serviceResult = serviceResult;
  }

  public static RestTfvcIdeCheckinResult unsupported(UnsupportedReason reason, String message, String diagnostic) {
    return new RestTfvcIdeCheckinResult(Kind.UNSUPPORTED, reason, message, diagnostic, null, null);
  }

  static RestTfvcIdeCheckinResult dryRun(RestTfvcCheckinRequest request) {
    return new RestTfvcIdeCheckinResult(
        Kind.DRY_RUN,
        null,
        "REST TFVC check-in dry-run passed. No live changeset was created.",
        null,
        request,
        null);
  }

  static RestTfvcIdeCheckinResult success(RestTfvcCheckinRequest request, RestTfvcCheckinResult serviceResult) {
    return new RestTfvcIdeCheckinResult(
        Kind.SUCCESS,
        null,
        serviceResult.getMessage(),
        serviceResult.getDiagnostic(),
        request,
        serviceResult);
  }

  static RestTfvcIdeCheckinResult failed(UnsupportedReason reason, String message, String diagnostic, RestTfvcCheckinRequest request, RestTfvcCheckinResult serviceResult) {
    return new RestTfvcIdeCheckinResult(Kind.ERROR, reason, message, diagnostic, request, serviceResult);
  }

  public Kind getKind() {
    return kind;
  }

  public UnsupportedReason getReason() {
    return reason;
  }

  public String getMessage() {
    return message;
  }

  public String getDiagnostic() {
    return diagnostic;
  }

  public RestTfvcCheckinRequest getRequest() {
    return request;
  }

  public RestTfvcCheckinResult getServiceResult() {
    return serviceResult;
  }

  public int getChangesetId() {
    return serviceResult == null ? 0 : serviceResult.getChangesetId();
  }

  public enum Kind {
    UNSUPPORTED,
    DRY_RUN,
    SUCCESS,
    ERROR
  }

  public enum UnsupportedReason {
    DISABLED_BY_GATE,
    NO_REST_CLIENT,
    MISSING_COMMIT_MESSAGE,
    EMPTY_CHANGESET,
    MULTIPLE_WORKSPACES,
    NO_SAFE_MAPPING,
    AMBIGUOUS_MAPPING,
    CLOAKED_MAPPING,
    FILE_OUTSIDE_MAPPING,
    UNSUPPORTED_CHANGE_TYPE,
    LOCAL_CONTENT_UNAVAILABLE,
    UNSUPPORTED_ENCODING_OR_BINARY,
    FILE_TOO_LARGE,
    CHECKIN_STATE_UNAVAILABLE,
    POLICY_EVALUATION_UNAVAILABLE,
    POLICY_LOAD_ERROR,
    POLICY_FAILURES_PRESENT,
    CHECKIN_NOTES_NOT_SUPPORTED,
    REQUIRED_CHECKIN_NOTES_PRESENT,
    WORK_ITEM_ACTIONS_NOT_SUPPORTED,
    UNRESOLVED_CONFLICTS_PRESENT,
    REST_CREATE_UNSUPPORTED,
    AUTHENTICATION_FAILED,
    PERMISSION_DENIED,
    REST_ENDPOINT_NOT_FOUND,
    REST_CREATE_FAILED
  }
}
