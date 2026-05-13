package org.jetbrains.tfsIntegration.tfvc;

import java.util.Map;

public final class TfvcBranch {
  private final String path;
  private final String description;
  private final String url;

  public TfvcBranch(String path, String description, String url) {
    this.path = path;
    this.description = description;
    this.url = url;
  }

  public static TfvcBranch fromJson(Object value) {
    Map<String, Object> object = Json.asObject(value);
    return new TfvcBranch(Json.asString(object.get("path")), Json.asString(object.get("description")), Json.asString(object.get("url")));
  }

  public String getPath() {
    return path;
  }

  public String getDescription() {
    return description;
  }

  public String getUrl() {
    return url;
  }
}
