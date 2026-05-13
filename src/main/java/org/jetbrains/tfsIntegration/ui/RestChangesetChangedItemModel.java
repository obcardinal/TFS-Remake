package org.jetbrains.tfsIntegration.ui;

import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcChange;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;

public final class RestChangesetChangedItemModel {
  private final String changeType;
  private final String path;
  private final String itemType;
  private final String itemId;
  private final String version;
  private final String sourcePath;

  public RestChangesetChangedItemModel(String changeType,
                                       String path,
                                       String itemType,
                                       String itemId,
                                       String version,
                                       String sourcePath) {
    this.changeType = safe(changeType);
    this.path = safe(path);
    this.itemType = safe(itemType);
    this.itemId = safe(itemId);
    this.version = safe(version);
    this.sourcePath = safe(sourcePath);
  }

  public static RestChangesetChangedItemModel from(TfvcChange change) {
    if (change == null) {
      return new RestChangesetChangedItemModel("", "", "", "", "", "");
    }
    TfvcItem item = change.getItem();
    TfvcItem source = change.getSourceServerItem();
    return new RestChangesetChangedItemModel(
        change.getChangeType(),
        item == null ? "" : item.getPath(),
        item == null ? "" : item.isFolder() ? "Folder" : "File",
        item == null || item.getItemId() == null ? "" : String.valueOf(item.getItemId()),
        item == null || item.getVersion() <= 0 ? "" : String.valueOf(item.getVersion()),
        source == null ? "" : source.getPath());
  }

  public String getChangeType() {
    return changeType;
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

  public String getSourcePath() {
    return sourcePath;
  }

  private static String safe(String value) {
    return value == null ? "" : SecretRedactor.redact(value);
  }
}
