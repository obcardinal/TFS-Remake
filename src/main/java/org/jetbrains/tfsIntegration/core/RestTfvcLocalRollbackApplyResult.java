package org.jetbrains.tfsIntegration.core;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;

public final class RestTfvcLocalRollbackApplyResult {
  private final Kind kind;
  private final int changesetId;
  private final int appliedCount;
  private final List<Path> localPaths;
  private final String message;
  private final String diagnostic;

  private RestTfvcLocalRollbackApplyResult(Kind kind,
                                           int changesetId,
                                           int appliedCount,
                                           List<Path> localPaths,
                                           String message,
                                           String diagnostic) {
    this.kind = kind;
    this.changesetId = changesetId;
    this.appliedCount = appliedCount;
    this.localPaths = localPaths == null
        ? Collections.<Path>emptyList()
        : Collections.unmodifiableList(new ArrayList<Path>(localPaths));
    this.message = redact(message);
    this.diagnostic = redact(diagnostic);
  }

  public static RestTfvcLocalRollbackApplyResult success(int changesetId, List<Path> localPaths) {
    int count = localPaths == null ? 0 : localPaths.size();
    return new RestTfvcLocalRollbackApplyResult(
        Kind.SUCCESS,
        changesetId,
        count,
        localPaths,
        "Applied rollback of TFVC changeset " + changesetId + " to " + count + " local file(s).",
        null);
  }

  public static RestTfvcLocalRollbackApplyResult validationError(int changesetId, String message) {
    return new RestTfvcLocalRollbackApplyResult(Kind.VALIDATION_ERROR, changesetId, 0, null, message, message);
  }

  public static RestTfvcLocalRollbackApplyResult unsupported(int changesetId, String message, String diagnostic) {
    return new RestTfvcLocalRollbackApplyResult(Kind.UNSUPPORTED, changesetId, 0, null, message, diagnostic);
  }

  public static RestTfvcLocalRollbackApplyResult staleTarget(int changesetId, String message) {
    return new RestTfvcLocalRollbackApplyResult(Kind.STALE_TARGET, changesetId, 0, null, message, message);
  }

  public static RestTfvcLocalRollbackApplyResult authenticationFailed(int changesetId, String message, String diagnostic) {
    return new RestTfvcLocalRollbackApplyResult(Kind.AUTHENTICATION_FAILED, changesetId, 0, null, message, diagnostic);
  }

  public static RestTfvcLocalRollbackApplyResult permissionDenied(int changesetId, String message, String diagnostic) {
    return new RestTfvcLocalRollbackApplyResult(Kind.PERMISSION_DENIED, changesetId, 0, null, message, diagnostic);
  }

  public static RestTfvcLocalRollbackApplyResult notFound(int changesetId, String message, String diagnostic) {
    return new RestTfvcLocalRollbackApplyResult(Kind.NOT_FOUND, changesetId, 0, null, message, diagnostic);
  }

  public static RestTfvcLocalRollbackApplyResult failed(int changesetId, String message, String diagnostic) {
    return new RestTfvcLocalRollbackApplyResult(Kind.ERROR, changesetId, 0, null, message, diagnostic);
  }

  public Kind getKind() {
    return kind;
  }

  public int getChangesetId() {
    return changesetId;
  }

  public int getAppliedCount() {
    return appliedCount;
  }

  public List<Path> getLocalPaths() {
    return localPaths;
  }

  public String getMessage() {
    return message;
  }

  public String getDiagnostic() {
    return diagnostic;
  }

  public boolean isSuccess() {
    return Kind.SUCCESS.equals(kind);
  }

  private static String redact(String value) {
    return value == null ? null : SecretRedactor.redact(value);
  }

  public enum Kind {
    SUCCESS,
    VALIDATION_ERROR,
    UNSUPPORTED,
    STALE_TARGET,
    AUTHENTICATION_FAILED,
    PERMISSION_DENIED,
    NOT_FOUND,
    ERROR
  }
}
