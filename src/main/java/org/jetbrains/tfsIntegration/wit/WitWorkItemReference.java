package org.jetbrains.tfsIntegration.wit;

import java.util.Map;
import org.jetbrains.tfsIntegration.tfvc.Json;

public final class WitWorkItemReference {
  private final int id;
  private final String url;

  public WitWorkItemReference(int id, String url) {
    this.id = id;
    this.url = url;
  }

  public static WitWorkItemReference fromJson(Object value) {
    Map<String, Object> object = Json.asObject(value);
    return new WitWorkItemReference(Json.asInteger(object.get("id"), 0), Json.asString(object.get("url")));
  }

  public int getId() {
    return id;
  }

  public String getUrl() {
    return url;
  }
}
