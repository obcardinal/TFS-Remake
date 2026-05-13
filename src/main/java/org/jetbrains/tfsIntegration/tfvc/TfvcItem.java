package org.jetbrains.tfsIntegration.tfvc;

import java.util.Map;

public final class TfvcItem {
  private final Integer itemId;
  private final int version;
  private final String path;
  private final boolean folder;
  private final Long size;
  private final String hashValue;
  private final Integer encoding;
  private final String content;
  private final String url;

  public TfvcItem(Integer itemId, int version, String path, boolean folder, Long size, String hashValue, String content, String url) {
    this(itemId, version, path, folder, size, hashValue, null, content, url);
  }

  public TfvcItem(Integer itemId,
                  int version,
                  String path,
                  boolean folder,
                  Long size,
                  String hashValue,
                  Integer encoding,
                  String content,
                  String url) {
    this.itemId = itemId;
    this.version = version;
    this.path = path;
    this.folder = folder;
    this.size = size;
    this.hashValue = hashValue;
    this.encoding = encoding;
    this.content = content;
    this.url = url;
  }

  public static TfvcItem fromJson(Object value) {
    Map<String, Object> object = Json.asObject(value);
    Object contentMetadataValue = object.get("contentMetadata");
    Map<String, Object> contentMetadata = contentMetadataValue == null ? null : Json.asObject(contentMetadataValue);
    return new TfvcItem(
        Json.asIntegerOrNull(object.get("itemId")),
        Json.asInteger(object.get("version"), 0),
        Json.asString(object.get("path")),
        Json.asBoolean(object.get("isFolder"), false),
        Json.asLongOrNull(object.get("size")),
        Json.asString(object.get("hashValue")),
        contentMetadata == null
            ? Json.asIntegerOrNull(object.get("encoding"))
            : Json.asIntegerOrNull(contentMetadata.get("encoding")),
        Json.asString(object.get("content")),
        Json.asString(object.get("url"))
    );
  }

  public Integer getItemId() {
    return itemId;
  }

  public int getVersion() {
    return version;
  }

  public String getPath() {
    return path;
  }

  public boolean isFolder() {
    return folder;
  }

  public Long getSize() {
    return size;
  }

  public String getHashValue() {
    return hashValue;
  }

  public Integer getEncoding() {
    return encoding;
  }

  public String getContent() {
    return content;
  }

  public String getUrl() {
    return url;
  }
}
