package org.jetbrains.tfsIntegration.tfvc;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class TfvcShelveset {
  private final String id;
  private final String name;
  private final TfvcIdentity owner;
  private final Instant createdDate;
  private final String comment;
  private final boolean commentTruncated;
  private final String url;
  private final List<TfvcChange> changes;
  private final List<TfvcWorkItem> workItems;

  public TfvcShelveset(String id, String name, TfvcIdentity owner, Instant createdDate, String comment, String url) {
    this(id, name, owner, createdDate, comment, false, url,
        Collections.<TfvcChange>emptyList(), Collections.<TfvcWorkItem>emptyList());
  }

  public TfvcShelveset(String id, String name, TfvcIdentity owner, Instant createdDate, String comment,
                       boolean commentTruncated, String url, List<TfvcChange> changes, List<TfvcWorkItem> workItems) {
    this.id = id;
    this.name = name;
    this.owner = owner;
    this.createdDate = createdDate;
    this.comment = comment;
    this.commentTruncated = commentTruncated;
    this.url = url;
    this.changes = Collections.unmodifiableList(changes == null
        ? Collections.<TfvcChange>emptyList()
        : changes);
    this.workItems = Collections.unmodifiableList(workItems == null
        ? Collections.<TfvcWorkItem>emptyList()
        : workItems);
  }

  public static TfvcShelveset fromJson(Object value) {
    Map<String, Object> object = Json.asObject(value);
    return new TfvcShelveset(
        Json.asString(object.get("id")),
        Json.asString(object.get("name")),
        object.get("owner") == null ? null : TfvcIdentity.fromJson(object.get("owner")),
        Json.asInstant(object.get("createdDate")),
        Json.asString(object.get("comment")),
        Json.asBoolean(object.get("commentTruncated"), false),
        Json.asString(object.get("url")),
        Json.mapList(object.get("changes"), TfvcChange::fromJson),
        Json.mapList(object.get("workItems"), TfvcWorkItem::fromJson)
    );
  }

  public String getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public TfvcIdentity getOwner() {
    return owner;
  }

  public Instant getCreatedDate() {
    return createdDate;
  }

  public String getComment() {
    return comment;
  }

  public boolean isCommentTruncated() {
    return commentTruncated;
  }

  public String getUrl() {
    return url;
  }

  public List<TfvcChange> getChanges() {
    return changes;
  }

  public List<TfvcWorkItem> getWorkItems() {
    return workItems;
  }
}
