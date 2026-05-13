package org.jetbrains.tfsIntegration.core;

import java.util.Collections;
import java.util.List;
import org.jetbrains.tfsIntegration.tfvc.PageRequest;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;

public final class RestCommittedChangesMetadataResult {
  private final Kind kind;
  private final List<RestCommittedChangesMetadataRow> rows;
  private final boolean hasMore;
  private final PageRequest nextPageRequest;
  private final String message;
  private final String diagnosticMessage;

  private RestCommittedChangesMetadataResult(Kind kind,
                                             List<RestCommittedChangesMetadataRow> rows,
                                             boolean hasMore,
                                             PageRequest nextPageRequest,
                                             String message,
                                             String diagnosticMessage) {
    this.kind = kind;
    this.rows = rows == null
        ? Collections.<RestCommittedChangesMetadataRow>emptyList()
        : Collections.unmodifiableList(rows);
    this.hasMore = hasMore;
    this.nextPageRequest = nextPageRequest;
    this.message = sanitize(message);
    this.diagnosticMessage = sanitize(diagnosticMessage);
  }

  public static RestCommittedChangesMetadataResult success(List<RestCommittedChangesMetadataRow> rows,
                                                           boolean hasMore,
                                                           PageRequest nextPageRequest) {
    int count = rows == null ? 0 : rows.size();
    if (count == 0) {
      return new RestCommittedChangesMetadataResult(
          Kind.EMPTY,
          rows,
          hasMore,
          nextPageRequest,
          "No committed changes metadata rows were returned by TFVC REST.",
          "Read-only TFVC REST committed changes metadata query returned no rows.");
    }
    String message = hasMore
        ? "Loaded " + count + " committed changes metadata row(s) through TFVC REST; another page can be requested."
        : "Loaded " + count + " committed changes metadata row(s) through TFVC REST.";
    return new RestCommittedChangesMetadataResult(
        Kind.SUCCESS,
        rows,
        hasMore,
        nextPageRequest,
        message,
        "Read-only TFVC REST committed changes metadata query completed.");
  }

  public static RestCommittedChangesMetadataResult noClient(String message, String diagnosticMessage) {
    return new RestCommittedChangesMetadataResult(Kind.NO_CLIENT, null, false, null, message, diagnosticMessage);
  }

  public static RestCommittedChangesMetadataResult authFailed(String message, String diagnosticMessage) {
    return new RestCommittedChangesMetadataResult(Kind.AUTHENTICATION_FAILED, null, false, null, message, diagnosticMessage);
  }

  public static RestCommittedChangesMetadataResult permissionDenied(String message, String diagnosticMessage) {
    return new RestCommittedChangesMetadataResult(Kind.PERMISSION_DENIED, null, false, null, message, diagnosticMessage);
  }

  public static RestCommittedChangesMetadataResult notFound(String message, String diagnosticMessage) {
    return new RestCommittedChangesMetadataResult(Kind.NOT_FOUND, null, false, null, message, diagnosticMessage);
  }

  public static RestCommittedChangesMetadataResult unsupported(String message, String diagnosticMessage) {
    return new RestCommittedChangesMetadataResult(Kind.UNSUPPORTED, null, false, null, message, diagnosticMessage);
  }

  public static RestCommittedChangesMetadataResult error(String message, String diagnosticMessage) {
    return new RestCommittedChangesMetadataResult(Kind.ERROR, null, false, null, message, diagnosticMessage);
  }

  public Kind getKind() {
    return kind;
  }

  public List<RestCommittedChangesMetadataRow> getRows() {
    return rows;
  }

  public boolean hasMore() {
    return hasMore;
  }

  public PageRequest getNextPageRequest() {
    return nextPageRequest;
  }

  public String getMessage() {
    return message;
  }

  public String getDiagnosticMessage() {
    return diagnosticMessage;
  }

  public boolean isSuccess() {
    return kind == Kind.SUCCESS || kind == Kind.EMPTY;
  }

  private static String sanitize(String value) {
    return value == null ? "" : SecretRedactor.redact(value);
  }

  public enum Kind {
    SUCCESS,
    EMPTY,
    NO_CLIENT,
    AUTHENTICATION_FAILED,
    PERMISSION_DENIED,
    NOT_FOUND,
    UNSUPPORTED,
    ERROR
  }
}
