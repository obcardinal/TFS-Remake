package org.jetbrains.tfsIntegration.tfvc;

import java.util.Map;

public final class TfvcIdentity {
  private final String id;
  private final String displayName;
  private final String uniqueName;

  public TfvcIdentity(String id, String displayName, String uniqueName) {
    this.id = id;
    this.displayName = displayName;
    this.uniqueName = uniqueName;
  }

  public static TfvcIdentity fromJson(Object value) {
    Map<String, Object> object = Json.asObject(value);
    return new TfvcIdentity(Json.asString(object.get("id")), Json.asString(object.get("displayName")), Json.asString(object.get("uniqueName")));
  }

  public String getId() {
    return id;
  }

  public String getDisplayName() {
    return displayName;
  }

  public String getUniqueName() {
    return uniqueName;
  }
}
