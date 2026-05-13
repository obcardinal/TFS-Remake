package org.jetbrains.tfsIntegration.wit;

public enum WitSavedQueryKind {
  FOLDER,
  FLAT,
  ONE_HOP,
  TREE,
  UNKNOWN;

  public boolean isFolder() {
    return this == FOLDER;
  }

  public boolean isFlat() {
    return this == FLAT;
  }

  public boolean isRelation() {
    return this == ONE_HOP || this == TREE;
  }

  static WitSavedQueryKind fromRest(String queryType, boolean folder) {
    if (folder) {
      return FOLDER;
    }
    if (queryType == null || queryType.trim().isEmpty()) {
      return UNKNOWN;
    }
    if ("flat".equalsIgnoreCase(queryType) || "list".equalsIgnoreCase(queryType)) {
      return FLAT;
    }
    if ("oneHop".equalsIgnoreCase(queryType) || "one-hop".equalsIgnoreCase(queryType)) {
      return ONE_HOP;
    }
    if ("tree".equalsIgnoreCase(queryType)) {
      return TREE;
    }
    return UNKNOWN;
  }
}
