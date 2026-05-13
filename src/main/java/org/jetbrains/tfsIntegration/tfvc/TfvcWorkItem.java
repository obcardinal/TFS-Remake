package org.jetbrains.tfsIntegration.tfvc;

import java.util.Map;

public final class TfvcWorkItem {
  private final Integer id;
  private final String title;
  private final String workItemType;
  private final String state;
  private final String assignedTo;
  private final String url;
  private final String webUrl;

  public TfvcWorkItem(Integer id, String title, String workItemType, String state,
                      String assignedTo, String url, String webUrl) {
    this.id = id;
    this.title = title;
    this.workItemType = workItemType;
    this.state = state;
    this.assignedTo = assignedTo;
    this.url = url;
    this.webUrl = webUrl;
  }

  public static TfvcWorkItem fromJson(Object value) {
    Map<String, Object> object = Json.asObject(value);
    return new TfvcWorkItem(
        object.get("id") == null ? null : Integer.valueOf(Json.asInteger(object.get("id"), 0)),
        Json.asString(object.get("title")),
        Json.asString(object.get("workItemType")),
        Json.asString(object.get("state")),
        Json.asString(object.get("assignedTo")),
        Json.asString(object.get("url")),
        Json.asString(object.get("webUrl"))
    );
  }

  public Integer getId() {
    return id;
  }

  public String getTitle() {
    return title;
  }

  public String getWorkItemType() {
    return workItemType;
  }

  public String getState() {
    return state;
  }

  public String getAssignedTo() {
    return assignedTo;
  }

  public String getUrl() {
    return url;
  }

  public String getWebUrl() {
    return webUrl;
  }
}
