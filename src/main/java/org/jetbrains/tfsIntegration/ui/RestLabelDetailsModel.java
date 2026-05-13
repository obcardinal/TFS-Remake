package org.jetbrains.tfsIntegration.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;

public final class RestLabelDetailsModel {
  private final String id;
  private final String name;
  private final String scope;
  private final String owner;
  private final String description;
  private final String modifiedDate;
  private final String url;
  private final List<RestLabelItemUiModel> items;
  private final boolean itemsLoaded;
  private final boolean itemsTruncated;

  public RestLabelDetailsModel(String id,
                               String name,
                               String scope,
                               String owner,
                               String description,
                               String modifiedDate,
                               String url,
                               List<RestLabelItemUiModel> items,
                               boolean itemsLoaded,
                               boolean itemsTruncated) {
    this.id = safe(id);
    this.name = safe(name);
    this.scope = safe(scope);
    this.owner = safe(owner);
    this.description = safe(description);
    this.modifiedDate = safe(modifiedDate);
    this.url = safe(url);
    this.items = items == null
        ? Collections.<RestLabelItemUiModel>emptyList()
        : Collections.unmodifiableList(new ArrayList<RestLabelItemUiModel>(items));
    this.itemsLoaded = itemsLoaded;
    this.itemsTruncated = itemsTruncated;
  }

  public static RestLabelDetailsModel from(TfvcLabelUiModel label,
                                           List<TfvcItem> items,
                                           boolean itemsLoaded,
                                           boolean itemsTruncated) {
    List<RestLabelItemUiModel> mappedItems = new ArrayList<RestLabelItemUiModel>();
    if (items != null) {
      for (TfvcItem item : items) {
        mappedItems.add(RestLabelItemUiModel.from(item));
      }
    }
    if (label == null) {
      return new RestLabelDetailsModel("", "", "", "", "", "", "", mappedItems, itemsLoaded, itemsTruncated);
    }
    return new RestLabelDetailsModel(
        label.getId(),
        label.getName(),
        label.getScope(),
        label.getOwner(),
        label.getDescription(),
        label.getModifiedDate(),
        label.getUrl(),
        mappedItems,
        itemsLoaded,
        itemsTruncated);
  }

  public String getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public String getScope() {
    return scope;
  }

  public String getOwner() {
    return owner;
  }

  public String getDescription() {
    return description;
  }

  public String getModifiedDate() {
    return modifiedDate;
  }

  public String getUrl() {
    return url;
  }

  public List<RestLabelItemUiModel> getItems() {
    return items;
  }

  public boolean isItemsLoaded() {
    return itemsLoaded;
  }

  public boolean isItemsTruncated() {
    return itemsTruncated;
  }

  private static String safe(String value) {
    return value == null ? "" : SecretRedactor.redact(value);
  }
}
