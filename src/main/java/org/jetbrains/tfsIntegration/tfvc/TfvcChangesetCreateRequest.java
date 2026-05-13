package org.jetbrains.tfsIntegration.tfvc;

import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class TfvcChangesetCreateRequest {
  private final String comment;
  private final List<Change> changes;
  private final List<Integer> workItemIds;

  private TfvcChangesetCreateRequest(String comment, List<Change> changes, List<Integer> workItemIds) {
    this.comment = comment;
    this.changes = Collections.unmodifiableList(new ArrayList<Change>(changes));
    this.workItemIds = Collections.unmodifiableList(new ArrayList<Integer>(workItemIds));
  }

  public static Builder builder(String comment) {
    return new Builder(comment);
  }

  Map<String, Object> toJsonObject() {
    Map<String, Object> root = new LinkedHashMap<String, Object>();
    root.put("comment", comment);
    List<Object> changeObjects = new ArrayList<Object>();
    for (Change change : changes) {
      changeObjects.add(change.toJsonObject());
    }
    root.put("changes", changeObjects);
    if (!workItemIds.isEmpty()) {
      List<Object> workItems = new ArrayList<Object>();
      for (Integer workItemId : workItemIds) {
        Map<String, Object> workItem = new LinkedHashMap<String, Object>();
        workItem.put("id", workItemId);
        workItems.add(workItem);
      }
      root.put("workItems", workItems);
    }
    return root;
  }

  public static final class Builder {
    private final String comment;
    private final List<Change> changes = new ArrayList<Change>();
    private final List<Integer> workItemIds = new ArrayList<Integer>();

    private Builder(String comment) {
      this.comment = comment;
    }

    public Builder addRawText(String path, String content, int encoding) {
      changes.add(new Change(path, "add", content, "rawText", knownEncodingOrNull(encoding), null));
      return this;
    }

    public Builder addBase64(String path, byte[] content, int encoding) {
      changes.add(new Change(path, "add", Base64.getEncoder().encodeToString(content), "base64Encoded",
          knownEncodingOrNull(encoding), null));
      return this;
    }

    public Builder editRawText(String path, String content, int encoding) {
      changes.add(new Change(path, "edit", content, "rawText", knownEncodingOrNull(encoding), null));
      return this;
    }

    public Builder editRawText(String path, String content, int encoding, int version) {
      changes.add(new Change(path, "edit", content, "rawText", knownEncodingOrNull(encoding),
          requirePositiveVersion(version)));
      return this;
    }

    public Builder editBase64(String path, byte[] content, int encoding) {
      changes.add(new Change(path, "edit", Base64.getEncoder().encodeToString(content), "base64Encoded",
          knownEncodingOrNull(encoding), null));
      return this;
    }

    public Builder editBase64(String path, byte[] content, int encoding, int version) {
      changes.add(new Change(path, "edit", Base64.getEncoder().encodeToString(content), "base64Encoded",
          knownEncodingOrNull(encoding), requirePositiveVersion(version)));
      return this;
    }

    public Builder delete(String path, int version) {
      changes.add(new Change(path, "delete", null, null, null, requirePositiveVersion(version)));
      return this;
    }

    public Builder addWorkItem(int id) {
      if (id <= 0) {
        throw new IllegalArgumentException("work item id must be positive");
      }
      Integer workItemId = Integer.valueOf(id);
      if (!workItemIds.contains(workItemId)) {
        workItemIds.add(workItemId);
      }
      return this;
    }

    public TfvcChangesetCreateRequest build() {
      if (changes.isEmpty()) {
        throw new IllegalStateException("changeset must contain at least one change");
      }
      return new TfvcChangesetCreateRequest(comment, changes, workItemIds);
    }

    private static Integer requirePositiveVersion(int version) {
      if (version <= 0) {
        throw new IllegalArgumentException("TFVC changeset create operation requires a positive item version");
      }
      return Integer.valueOf(version);
    }

    private static Integer knownEncodingOrNull(int encoding) {
      return TfvcEncoding.isKnown(encoding) ? Integer.valueOf(encoding) : null;
    }
  }

  private static final class Change {
    private final String path;
    private final String changeType;
    private final String content;
    private final String contentType;
    private final Integer encoding;
    private final Integer version;

    private Change(String path,
                   String changeType,
                   String content,
                   String contentType,
                   Integer encoding,
                   Integer version) {
      this.path = path;
      this.changeType = changeType;
      this.content = content;
      this.contentType = contentType;
      this.encoding = encoding;
      this.version = version;
    }

    private Map<String, Object> toJsonObject() {
      Map<String, Object> item = new LinkedHashMap<String, Object>();
      item.put("path", path);
      if (version != null) {
        item.put("version", version);
      }
      if (encoding != null) {
        Map<String, Object> contentMetadata = new LinkedHashMap<String, Object>();
        contentMetadata.put("encoding", encoding);
        item.put("contentMetadata", contentMetadata);
      }

      Map<String, Object> root = new LinkedHashMap<String, Object>();
      root.put("item", item);
      root.put("changeType", changeType);
      if (content != null) {
        Map<String, Object> newContent = new LinkedHashMap<String, Object>();
        newContent.put("content", content);
        newContent.put("contentType", contentType);
        root.put("newContent", newContent);
      }
      return root;
    }
  }
}
