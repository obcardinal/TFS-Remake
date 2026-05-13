package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import java.util.Collections;
import java.util.List;

public final class CheckoutServerPathListResult {
  public enum Kind {
    SUCCESS,
    AUTH_FAILED,
    PERMISSION_DENIED,
    NOT_FOUND,
    UNSUPPORTED,
    FAILED
  }

  private final Kind kind;
  private final String message;
  private final List<CheckoutServerPathEntry> children;

  private CheckoutServerPathListResult(Kind kind, String message, List<CheckoutServerPathEntry> children) {
    this.kind = kind;
    this.message = message;
    this.children = children == null
        ? Collections.<CheckoutServerPathEntry>emptyList()
        : Collections.unmodifiableList(children);
  }

  public static CheckoutServerPathListResult success(List<CheckoutServerPathEntry> children) {
    return new CheckoutServerPathListResult(Kind.SUCCESS, "Server path loaded.", children);
  }

  public static CheckoutServerPathListResult authFailed(String message) {
    return new CheckoutServerPathListResult(Kind.AUTH_FAILED, message, null);
  }

  public static CheckoutServerPathListResult permissionDenied(String message) {
    return new CheckoutServerPathListResult(Kind.PERMISSION_DENIED, message, null);
  }

  public static CheckoutServerPathListResult notFound(String message) {
    return new CheckoutServerPathListResult(Kind.NOT_FOUND, message, null);
  }

  public static CheckoutServerPathListResult unsupported(String message) {
    return new CheckoutServerPathListResult(Kind.UNSUPPORTED, message, null);
  }

  public static CheckoutServerPathListResult failed(String message) {
    return new CheckoutServerPathListResult(Kind.FAILED, message, null);
  }

  public Kind getKind() {
    return kind;
  }

  public String getMessage() {
    return message;
  }

  public List<CheckoutServerPathEntry> getChildren() {
    return children;
  }

  public boolean isSuccess() {
    return kind == Kind.SUCCESS;
  }
}
