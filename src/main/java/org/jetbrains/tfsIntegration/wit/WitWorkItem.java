package org.jetbrains.tfsIntegration.wit;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jetbrains.tfsIntegration.tfvc.Json;

public final class WitWorkItem {
  private final int id;
  private final int revision;
  private final Map<String, Object> fields;
  private final String url;

  public WitWorkItem(int id, int revision, Map<String, Object> fields, String url) {
    this.id = id;
    this.revision = revision;
    this.fields = fields == null
        ? Collections.<String, Object>emptyMap()
        : Collections.unmodifiableMap(new LinkedHashMap<String, Object>(fields));
    this.url = url;
  }

  public static WitWorkItem fromJson(Object value) {
    Map<String, Object> object = Json.asObject(value);
    Map<String, Object> fields = Json.asObject(object.get("fields"));
    return new WitWorkItem(Json.asInteger(object.get("id"), 0),
        Json.asInteger(object.get("rev"), Json.asInteger(fields.get("System.Rev"), 0)),
        fields,
        Json.asString(object.get("url")));
  }

  public int getId() {
    return id;
  }

  public int getRevision() {
    return revision;
  }

  public Map<String, Object> getFields() {
    return fields;
  }

  public Object getField(String referenceName) {
    return fields.get(referenceName);
  }

  public String getUrl() {
    return url;
  }
}
