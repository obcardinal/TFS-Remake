package org.jetbrains.tfsIntegration.tfvc;

import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class TfvcChangeset extends TfvcChangesetRef {
  private final List<TfvcChange> changes;
  private final boolean hasMoreChanges;

  public TfvcChangeset(TfvcChangesetRef ref, List<TfvcChange> changes, boolean hasMoreChanges) {
    super(ref.getChangesetId(), ref.getComment(), ref.isCommentTruncated(), ref.getCreatedDate(), ref.getAuthor(),
        ref.getCheckedInBy(), ref.getUrl());
    this.changes = Collections.unmodifiableList(changes);
    this.hasMoreChanges = hasMoreChanges;
  }

  public static TfvcChangeset fromJson(Object value) {
    Map<String, Object> object = Json.asObject(value);
    return new TfvcChangeset(
        TfvcChangesetRef.fromJson(value),
        Json.mapList(object.get("changes"), TfvcChange::fromJson),
        Json.asBoolean(object.get("hasMoreChanges"), false)
    );
  }

  public List<TfvcChange> getChanges() {
    return changes;
  }

  public boolean hasMoreChanges() {
    return hasMoreChanges;
  }
}
