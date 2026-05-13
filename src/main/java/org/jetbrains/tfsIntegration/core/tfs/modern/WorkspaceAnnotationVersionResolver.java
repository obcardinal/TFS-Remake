package org.jetbrains.tfsIntegration.core.tfs.modern;

import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ExtendedItem;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;

public final class WorkspaceAnnotationVersionResolver {
  private WorkspaceAnnotationVersionResolver() {
  }

  public static Decision resolveCurrentFile(ExtendedItem item, String localPath) {
    if (item == null) {
      return Decision.fallback("missing-extended-item");
    }
    if (isBlank(localPath)) {
      return Decision.fallback("missing-local-path");
    }
    String serverPath = serverPath(item);
    if (!isServerPath(serverPath)) {
      return Decision.fallback("missing-server-path");
    }
    if (item.getType() != ItemType.File) {
      return Decision.fallback("not-file");
    }
    if (item.getDid() != ExtendedItemMetadataMapper.UNKNOWN_INT) {
      return Decision.fallback("deleted-item");
    }
    int localVersion = item.getLver();
    if (localVersion <= 0 || localVersion == ExtendedItemMetadataMapper.UNKNOWN_INT) {
      return Decision.fallback("missing-local-version");
    }
    if (item.getOchg() || item.getChgEx() != 0 || ExtendedItemMetadataMapper.hasLocalPendingState(item)) {
      return Decision.fallback("pending-local-state");
    }
    return Decision.resolved(serverPath, localVersion);
  }

  private static String serverPath(ExtendedItem item) {
    if (isServerPath(item.getSitem())) {
      return item.getSitem();
    }
    if (isServerPath(item.getTitem())) {
      return item.getTitem();
    }
    return null;
  }

  private static boolean isServerPath(String path) {
    return path != null && path.replace('\\', '/').startsWith("$/");
  }

  private static boolean isBlank(String value) {
    return value == null || value.trim().isEmpty();
  }

  public static final class Decision {
    private final boolean resolved;
    private final String serverPath;
    private final int changesetVersion;
    private final String reason;

    private Decision(boolean resolved, String serverPath, int changesetVersion, String reason) {
      this.resolved = resolved;
      this.serverPath = serverPath;
      this.changesetVersion = changesetVersion;
      this.reason = reason;
    }

    private static Decision resolved(String serverPath, int changesetVersion) {
      return new Decision(true, serverPath, changesetVersion, "resolved-local-version");
    }

    private static Decision fallback(String reason) {
      return new Decision(false, null, 0, reason);
    }

    public boolean isResolved() {
      return resolved;
    }

    public String getServerPath() {
      return serverPath;
    }

    public int getChangesetVersion() {
      return changesetVersion;
    }

    public String getReason() {
      return reason;
    }
  }
}
