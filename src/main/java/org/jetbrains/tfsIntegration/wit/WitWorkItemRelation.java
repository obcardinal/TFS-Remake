package org.jetbrains.tfsIntegration.wit;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jetbrains.tfsIntegration.tfvc.Json;

public final class WitWorkItemRelation {
  private final int index;
  private final String rel;
  private final WitWorkItemReference source;
  private final WitWorkItemReference target;
  private final String url;
  private final Map<String, Object> attributes;

  public WitWorkItemRelation(int index,
                             String rel,
                             WitWorkItemReference source,
                             WitWorkItemReference target,
                             String url,
                             Map<String, Object> attributes) {
    if (target == null) {
      throw new IllegalArgumentException("WIT relation target is required.");
    }
    this.index = index;
    this.rel = rel;
    this.source = source;
    this.target = target;
    this.url = url;
    this.attributes = attributes == null
        ? Collections.<String, Object>emptyMap()
        : Collections.unmodifiableMap(new LinkedHashMap<String, Object>(attributes));
  }

  public static WitWorkItemRelation fromJson(Object value, int index) {
    Map<String, Object> object = Json.asObject(value);
    WitWorkItemReference source = object.get("source") == null ? null : strictReference(object.get("source"));
    WitWorkItemReference target = object.get("target") == null ? null : strictReference(object.get("target"));
    if (target == null) {
      throw new IllegalArgumentException("WIT relation target is required.");
    }
    Map<String, Object> attributes = object.get("attributes") == null
        ? Collections.<String, Object>emptyMap()
        : Json.asObject(object.get("attributes"));
    return new WitWorkItemRelation(index,
        Json.asString(object.get("rel")),
        source,
        target,
        Json.asString(object.get("url")),
        attributes);
  }

  public int getIndex() {
    return index;
  }

  public String getRel() {
    return rel;
  }

  public WitWorkItemReference getSource() {
    return source;
  }

  public WitWorkItemReference getTarget() {
    return target;
  }

  public String getUrl() {
    return url;
  }

  public Map<String, Object> getAttributes() {
    return attributes;
  }

  public boolean isRoot() {
    return source == null;
  }

  public Integer getSourceId() {
    return source == null ? null : Integer.valueOf(source.getId());
  }

  public int getSourceIdOrRoot() {
    return source == null ? 0 : source.getId();
  }

  public Integer getTargetId() {
    return Integer.valueOf(target.getId());
  }

  private static WitWorkItemReference strictReference(Object value) {
    Map<String, Object> object = Json.asObject(value);
    Integer id = Json.asIntegerOrNull(object.get("id"));
    if (id == null) {
      throw new IllegalArgumentException("WIT relation endpoint id is required.");
    }
    return new WitWorkItemReference(id.intValue(), Json.asString(object.get("url")));
  }
}
