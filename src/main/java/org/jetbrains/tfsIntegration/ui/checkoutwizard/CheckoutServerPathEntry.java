package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import org.jetbrains.tfsIntegration.core.tfs.VersionControlPath;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;

public final class CheckoutServerPathEntry {
  private final String path;
  private final boolean folder;

  public CheckoutServerPathEntry(String path, boolean folder) {
    this.path = normalize(path);
    this.folder = folder;
  }

  public static CheckoutServerPathEntry root() {
    return new CheckoutServerPathEntry("$/", true);
  }

  public static CheckoutServerPathEntry fromItem(TfvcItem item) {
    return new CheckoutServerPathEntry(item == null ? "$/" : item.getPath(), item != null && item.isFolder());
  }

  public String getPath() {
    return path;
  }

  public boolean isFolder() {
    return folder;
  }

  public String getDisplayName() {
    if ("$/".equals(path)) {
      return "$/";
    }
    String name = VersionControlPath.getLastComponent(path);
    return name == null || name.isEmpty() ? path : name;
  }

  @Override
  public String toString() {
    return getDisplayName();
  }

  static String normalize(String path) {
    if (path == null || path.trim().isEmpty() || "$".equals(path.trim())) {
      return "$/";
    }
    String value = path.trim();
    if (!value.startsWith("$/")) {
      return value.startsWith("$") ? value : "$/" + value;
    }
    return value;
  }
}
