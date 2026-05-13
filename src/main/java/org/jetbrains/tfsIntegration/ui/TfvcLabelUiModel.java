package org.jetbrains.tfsIntegration.ui;

import java.time.format.DateTimeFormatter;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcIdentity;
import org.jetbrains.tfsIntegration.tfvc.TfvcLabel;

public final class TfvcLabelUiModel {
  private final String id;
  private final String name;
  private final String scope;
  private final String owner;
  private final String description;
  private final String modifiedDate;
  private final String url;

  public TfvcLabelUiModel(String id, String name, String scope, String owner) {
    this(id, name, scope, owner, "", "", "");
  }

  public TfvcLabelUiModel(String id,
                          String name,
                          String scope,
                          String owner,
                          String description,
                          String modifiedDate,
                          String url) {
    this.id = safe(id);
    this.name = safe(name);
    this.scope = safe(scope);
    this.owner = safe(owner);
    this.description = safe(description);
    this.modifiedDate = safe(modifiedDate);
    this.url = safe(url);
  }

  public static TfvcLabelUiModel from(TfvcLabel label) {
    if (label == null) {
      return new TfvcLabelUiModel("", "", "", "");
    }
    return new TfvcLabelUiModel(
        label.getId(),
        label.getName(),
        label.getLabelScope(),
        ownerText(label.getOwner()),
        label.getDescription(),
        label.getModifiedDate() == null ? "" : DateTimeFormatter.ISO_INSTANT.format(label.getModifiedDate()),
        label.getUrl());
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

  public String getVersionSpecString() {
    return hasText(scope) ? name + "@" + scope : name;
  }

  private static String ownerText(TfvcIdentity owner) {
    if (owner == null) {
      return "";
    }
    if (hasText(owner.getDisplayName())) {
      return owner.getDisplayName();
    }
    return owner.getUniqueName();
  }

  private static String safe(String value) {
    return value == null ? "" : SecretRedactor.redact(value);
  }

  private static boolean hasText(String value) {
    return value != null && !value.trim().isEmpty();
  }
}
