package org.jetbrains.tfsIntegration.tfvc;

import java.time.Instant;
import java.util.Map;

public final class TfvcLabel {
  private final String id;
  private final String name;
  private final String description;
  private final String labelScope;
  private final TfvcIdentity owner;
  private final Instant modifiedDate;
  private final String url;

  public TfvcLabel(String id, String name, String labelScope, TfvcIdentity owner, Instant modifiedDate, String url) {
    this(id, name, null, labelScope, owner, modifiedDate, url);
  }

  public TfvcLabel(String id, String name, String description, String labelScope, TfvcIdentity owner, Instant modifiedDate, String url) {
    this.id = id;
    this.name = name;
    this.description = description;
    this.labelScope = labelScope;
    this.owner = owner;
    this.modifiedDate = modifiedDate;
    this.url = url;
  }

  public static TfvcLabel fromJson(Object value) {
    Map<String, Object> object = Json.asObject(value);
    return new TfvcLabel(
        Json.asString(object.get("id")),
        Json.asString(object.get("name")),
        Json.asString(object.get("description")),
        Json.asString(object.get("labelScope")),
        object.get("owner") == null ? null : TfvcIdentity.fromJson(object.get("owner")),
        Json.asInstant(object.get("modifiedDate")),
        Json.asString(object.get("url"))
    );
  }

  public String getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public String getDescription() {
    return description;
  }

  public String getLabelScope() {
    return labelScope;
  }

  public TfvcIdentity getOwner() {
    return owner;
  }

  public Instant getModifiedDate() {
    return modifiedDate;
  }

  public String getUrl() {
    return url;
  }
}
