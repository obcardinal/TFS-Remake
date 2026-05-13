package org.jetbrains.tfsIntegration.ui;

import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;

public final class RestItemInfoModel {
  private static final String NOT_AVAILABLE = "Not available";

  private final String serverPath;
  private final String localPath;
  private final String itemIdText;
  private final String versionText;
  private final String itemTypeText;
  private final String contentLengthText;
  private final String encodingText;
  private final String hashText;
  private final String deletionText;
  private final String redactedUrlText;
  private final String branchMetadataText;

  private RestItemInfoModel(String serverPath,
                            String localPath,
                            String itemIdText,
                            String versionText,
                            String itemTypeText,
                            String contentLengthText,
                            String encodingText,
                            String hashText,
                            String deletionText,
                            String redactedUrlText,
                            String branchMetadataText) {
    this.serverPath = text(serverPath);
    this.localPath = text(localPath);
    this.itemIdText = text(itemIdText);
    this.versionText = text(versionText);
    this.itemTypeText = text(itemTypeText);
    this.contentLengthText = text(contentLengthText);
    this.encodingText = text(encodingText);
    this.hashText = text(hashText);
    this.deletionText = text(deletionText);
    this.redactedUrlText = text(redactedUrlText);
    this.branchMetadataText = text(branchMetadataText);
  }

  public static RestItemInfoModel fromTfvcItem(TfvcItem item, String localPath) {
    if (item == null) {
      throw new IllegalArgumentException("item must not be null");
    }
    return new RestItemInfoModel(
        item.getPath(),
        localPath,
        item.getItemId() == null ? NOT_AVAILABLE : String.valueOf(item.getItemId()),
        item.getVersion() <= 0 ? NOT_AVAILABLE : String.valueOf(item.getVersion()),
        item.isFolder() ? "Folder" : "File",
        item.getSize() == null ? NOT_AVAILABLE : String.valueOf(item.getSize()),
        item.getEncoding() == null ? NOT_AVAILABLE : String.valueOf(item.getEncoding()),
        item.getHashValue(),
        "Not provided by TFVC REST item metadata.",
        item.getUrl() == null ? NOT_AVAILABLE : SecretRedactor.redact(item.getUrl()),
        "Branch relationship metadata is not available in REST-only ItemInfo.");
  }

  public String getServerPath() {
    return serverPath;
  }

  public String getLocalPath() {
    return localPath;
  }

  public String getItemIdText() {
    return itemIdText;
  }

  public String getVersionText() {
    return versionText;
  }

  public String getItemTypeText() {
    return itemTypeText;
  }

  public String getContentLengthText() {
    return contentLengthText;
  }

  public String getEncodingText() {
    return encodingText;
  }

  public String getHashText() {
    return hashText;
  }

  public String getDeletionText() {
    return deletionText;
  }

  public String getRedactedUrlText() {
    return redactedUrlText;
  }

  public String getBranchMetadataText() {
    return branchMetadataText;
  }

  private static String text(String value) {
    return value == null || value.trim().isEmpty() ? NOT_AVAILABLE : value.trim();
  }
}
