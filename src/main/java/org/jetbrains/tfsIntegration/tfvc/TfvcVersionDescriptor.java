package org.jetbrains.tfsIntegration.tfvc;

import java.util.LinkedHashMap;
import java.util.Map;

public final class TfvcVersionDescriptor {
  public enum VersionType {
    CHANGESET("Changeset"),
    LATEST("Latest"),
    DATE("Date"),
    LABEL("Label"),
    WORKSPACE("Workspace");

    private final String wireName;

    VersionType(String wireName) {
      this.wireName = wireName;
    }

    public String getWireName() {
      return wireName;
    }
  }

  public enum VersionOption {
    NONE("None"),
    PREVIOUS("Previous"),
    USE_RENAME("UseRename");

    private final String wireName;

    VersionOption(String wireName) {
      this.wireName = wireName;
    }

    public String getWireName() {
      return wireName;
    }
  }

  private final String version;
  private final VersionType type;
  private final VersionOption option;

  private TfvcVersionDescriptor(String version, VersionType type, VersionOption option) {
    this.version = version;
    this.type = type;
    this.option = option;
  }

  public static TfvcVersionDescriptor latest() {
    return new TfvcVersionDescriptor(null, VersionType.LATEST, VersionOption.NONE);
  }

  public static TfvcVersionDescriptor changeset(int changesetId) {
    return new TfvcVersionDescriptor(Integer.toString(changesetId), VersionType.CHANGESET, VersionOption.NONE);
  }

  public static TfvcVersionDescriptor previousChangeset(int changesetId) {
    return new TfvcVersionDescriptor(Integer.toString(changesetId), VersionType.CHANGESET, VersionOption.PREVIOUS);
  }

  public Map<String, String> toQueryParameters() {
    Map<String, String> params = new LinkedHashMap<String, String>();
    if (version != null) {
      params.put("versionDescriptor.version", version);
    }
    params.put("versionDescriptor.versionType", type.getWireName());
    if (option != VersionOption.NONE) {
      params.put("versionDescriptor.versionOption", option.getWireName());
    }
    return params;
  }
}
