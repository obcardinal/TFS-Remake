package org.jetbrains.tfsIntegration.tfvc;

import java.nio.file.Path;
import java.util.Objects;

public final class RestTfvcCheckinChange {
  public static final int UTF8_CODE_PAGE = TfvcEncoding.UTF8_CODE_PAGE;
  public static final int UNKNOWN_BASE_VERSION = -1;

  private final Kind kind;
  private final String serverPath;
  private final Path localPath;
  private final int encoding;
  private final int baseVersion;

  private RestTfvcCheckinChange(Kind kind, String serverPath, Path localPath, int encoding, int baseVersion) {
    this.kind = Objects.requireNonNull(kind, "kind");
    this.serverPath = serverPath;
    this.localPath = localPath;
    this.encoding = encoding;
    this.baseVersion = baseVersion;
  }

  public static RestTfvcCheckinChange edit(String serverPath, Path localPath) {
    return edit(serverPath, localPath, UTF8_CODE_PAGE);
  }

  public static RestTfvcCheckinChange edit(String serverPath, Path localPath, int encoding) {
    return new RestTfvcCheckinChange(Kind.EDIT, serverPath, localPath, encoding, UNKNOWN_BASE_VERSION);
  }

  public static RestTfvcCheckinChange edit(String serverPath, Path localPath, int encoding, int baseVersion) {
    if (baseVersion <= 0) {
      throw new IllegalArgumentException("edited TFVC changes require a positive base version");
    }
    return new RestTfvcCheckinChange(Kind.EDIT, serverPath, localPath, encoding, baseVersion);
  }

  public static RestTfvcCheckinChange add(String serverPath, Path localPath) {
    return add(serverPath, localPath, UTF8_CODE_PAGE);
  }

  public static RestTfvcCheckinChange add(String serverPath, Path localPath, int encoding) {
    return new RestTfvcCheckinChange(Kind.ADD, serverPath, localPath, encoding, UNKNOWN_BASE_VERSION);
  }

  public static RestTfvcCheckinChange delete(String serverPath, int baseVersion) {
    return delete(serverPath, null, baseVersion);
  }

  public static RestTfvcCheckinChange delete(String serverPath, Path localPath, int baseVersion) {
    if (baseVersion <= 0) {
      throw new IllegalArgumentException("deleted TFVC changes require a positive base version");
    }
    return new RestTfvcCheckinChange(Kind.DELETE, serverPath, localPath, UTF8_CODE_PAGE, baseVersion);
  }

  public static RestTfvcCheckinChange unsupported(Kind kind, String serverPath, Path localPath) {
    if (kind == Kind.EDIT || kind == Kind.ADD || kind == Kind.DELETE) {
      throw new IllegalArgumentException("Use edit(...), add(...), or delete(...) for supported file changes.");
    }
    return new RestTfvcCheckinChange(kind, serverPath, localPath, UTF8_CODE_PAGE, UNKNOWN_BASE_VERSION);
  }

  public Kind getKind() {
    return kind;
  }

  public String getServerPath() {
    return serverPath;
  }

  public Path getLocalPath() {
    return localPath;
  }

  public int getEncoding() {
    return encoding;
  }

  public int getBaseVersion() {
    return baseVersion;
  }

  public enum Kind {
    EDIT,
    ADD,
    DELETE,
    RENAME
  }
}
