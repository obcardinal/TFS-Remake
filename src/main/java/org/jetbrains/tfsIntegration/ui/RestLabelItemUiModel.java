package org.jetbrains.tfsIntegration.ui;

import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;

public final class RestLabelItemUiModel {
  private final String path;
  private final String itemType;
  private final String itemId;
  private final String version;
  private final String size;

  public RestLabelItemUiModel(String path, String itemType, String itemId, String version, String size) {
    this.path = safe(path);
    this.itemType = safe(itemType);
    this.itemId = safe(itemId);
    this.version = safe(version);
    this.size = safe(size);
  }

  public static RestLabelItemUiModel from(TfvcItem item) {
    if (item == null) {
      return new RestLabelItemUiModel("", "", "", "", "");
    }
    return new RestLabelItemUiModel(
        item.getPath(),
        item.isFolder() ? "Folder" : "File",
        item.getItemId() == null ? "" : String.valueOf(item.getItemId()),
        item.getVersion() <= 0 ? "" : String.valueOf(item.getVersion()),
        item.getSize() == null ? "" : String.valueOf(item.getSize()));
  }

  public String getPath() {
    return path;
  }

  public String getItemType() {
    return itemType;
  }

  public String getItemId() {
    return itemId;
  }

  public String getVersion() {
    return version;
  }

  public String getSize() {
    return size;
  }

  private static String safe(String value) {
    return value == null ? "" : SecretRedactor.redact(value);
  }
}
