package org.jetbrains.tfsIntegration.tfvc;

import java.util.Map;

public final class TfvcChange {
  private final TfvcItem item;
  private final String changeType;
  private final TfvcItem sourceServerItem;

  public TfvcChange(TfvcItem item, String changeType, TfvcItem sourceServerItem) {
    this.item = item;
    this.changeType = changeType;
    this.sourceServerItem = sourceServerItem;
  }

  public static TfvcChange fromJson(Object value) {
    Map<String, Object> object = Json.asObject(value);
    Object source = object.containsKey("sourceServerItem") ? object.get("sourceServerItem") : object.get("sourceItem");
    return new TfvcChange(
        object.containsKey("item") ? TfvcItem.fromJson(object.get("item")) : null,
        Json.asString(object.get("changeType")),
        source == null ? null : sourceItem(source)
    );
  }

  private static TfvcItem sourceItem(Object source) {
    if (source instanceof String) {
      return new TfvcItem(null, 0, (String) source, false, null, null, null, null);
    }
    return TfvcItem.fromJson(source);
  }

  public TfvcItem getItem() {
    return item;
  }

  public String getChangeType() {
    return changeType;
  }

  public TfvcItem getSourceServerItem() {
    return sourceServerItem;
  }
}
