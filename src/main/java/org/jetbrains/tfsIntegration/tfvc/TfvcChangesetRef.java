package org.jetbrains.tfsIntegration.tfvc;

import java.time.Instant;
import java.util.Map;

public class TfvcChangesetRef {
  private final int changesetId;
  private final String comment;
  private final boolean commentTruncated;
  private final Instant createdDate;
  private final TfvcIdentity author;
  private final TfvcIdentity checkedInBy;
  private final String url;

  public TfvcChangesetRef(int changesetId, String comment, Instant createdDate, TfvcIdentity author, TfvcIdentity checkedInBy, String url) {
    this(changesetId, comment, false, createdDate, author, checkedInBy, url);
  }

  public TfvcChangesetRef(int changesetId,
                          String comment,
                          boolean commentTruncated,
                          Instant createdDate,
                          TfvcIdentity author,
                          TfvcIdentity checkedInBy,
                          String url) {
    this.changesetId = changesetId;
    this.comment = comment;
    this.commentTruncated = commentTruncated;
    this.createdDate = createdDate;
    this.author = author;
    this.checkedInBy = checkedInBy;
    this.url = url;
  }

  public static TfvcChangesetRef fromJson(Object value) {
    Map<String, Object> object = Json.asObject(value);
    return new TfvcChangesetRef(
        Json.asInteger(object.get("changesetId"), 0),
        Json.asString(object.get("comment")),
        Json.asBoolean(object.get("commentTruncated"), false),
        Json.asInstant(object.get("createdDate")),
        object.get("author") == null ? null : TfvcIdentity.fromJson(object.get("author")),
        object.get("checkedInBy") == null ? null : TfvcIdentity.fromJson(object.get("checkedInBy")),
        Json.asString(object.get("url"))
    );
  }

  public int getChangesetId() {
    return changesetId;
  }

  public String getComment() {
    return comment;
  }

  public boolean isCommentTruncated() {
    return commentTruncated;
  }

  public Instant getCreatedDate() {
    return createdDate;
  }

  public TfvcIdentity getAuthor() {
    return author;
  }

  public TfvcIdentity getCheckedInBy() {
    return checkedInBy;
  }

  public String getUrl() {
    return url;
  }
}
