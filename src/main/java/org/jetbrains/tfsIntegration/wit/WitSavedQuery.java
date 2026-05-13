package org.jetbrains.tfsIntegration.wit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.jetbrains.tfsIntegration.tfvc.Json;

public final class WitSavedQuery {
  private final String id;
  private final String name;
  private final String path;
  private final String queryText;
  private final String queryType;
  private final boolean hasChildren;
  private final WitSavedQueryKind kind;
  private final List<WitSavedQuery> children;

  public WitSavedQuery(String id,
                       String name,
                       String path,
                       String queryText,
                       String queryType,
                       boolean hasChildren,
                       WitSavedQueryKind kind,
                       List<WitSavedQuery> children) {
    this.id = id;
    this.name = name == null ? "" : name;
    this.path = path;
    this.queryText = queryText;
    this.queryType = queryType;
    this.hasChildren = hasChildren;
    this.kind = kind == null ? WitSavedQueryKind.UNKNOWN : kind;
    this.children = children == null
        ? Collections.<WitSavedQuery>emptyList()
        : Collections.unmodifiableList(new ArrayList<WitSavedQuery>(children));
  }

  public static WitSavedQuery fromJson(Object value) {
    Map<String, Object> object = Json.asObject(value);
    boolean folder = Json.asBoolean(object.get("isFolder"), false);
    List<WitSavedQuery> children = childQueries(object);
    String queryType = Json.asString(object.get("queryType"));
    return new WitSavedQuery(
        Json.asString(object.get("id")),
        Json.asString(object.get("name")),
        Json.asString(object.get("path")),
        firstText(object.get("wiql"), object.get("queryText")),
        queryType,
        Json.asBoolean(object.get("hasChildren"), !children.isEmpty()),
        WitSavedQueryKind.fromRest(queryType, folder),
        children);
  }

  private static List<WitSavedQuery> childQueries(Map<String, Object> object) {
    Object rawChildren = object.get("children");
    if (rawChildren == null) {
      rawChildren = object.get("value");
    }
    List<WitSavedQuery> result = new ArrayList<WitSavedQuery>();
    for (Object child : Json.asList(rawChildren)) {
      result.add(fromJson(child));
    }
    return result;
  }

  private static String firstText(Object first, Object second) {
    String result = Json.asString(first);
    return result != null ? result : Json.asString(second);
  }

  public String getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public String getPath() {
    return path;
  }

  public String getQueryText() {
    return queryText;
  }

  public String getQueryType() {
    return queryType;
  }

  public boolean hasChildren() {
    return hasChildren;
  }

  public WitSavedQueryKind getKind() {
    return kind;
  }

  public List<WitSavedQuery> getChildren() {
    return children;
  }

  public boolean hasLoadedChildren() {
    return !children.isEmpty();
  }
}
