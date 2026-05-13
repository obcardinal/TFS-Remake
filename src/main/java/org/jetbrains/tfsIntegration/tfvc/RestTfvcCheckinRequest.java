package org.jetbrains.tfsIntegration.tfvc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public final class RestTfvcCheckinRequest {
  private final String comment;
  private final List<RestTfvcCheckinChange> changes;
  private final List<Integer> workItemIds;

  private RestTfvcCheckinRequest(String comment, List<RestTfvcCheckinChange> changes, List<Integer> workItemIds) {
    this.comment = comment == null ? "" : comment;
    this.changes = Collections.unmodifiableList(new ArrayList<RestTfvcCheckinChange>(changes));
    this.workItemIds = Collections.unmodifiableList(new ArrayList<Integer>(workItemIds));
  }

  public static Builder builder(String comment) {
    return new Builder(comment);
  }

  public String getComment() {
    return comment;
  }

  public List<RestTfvcCheckinChange> getChanges() {
    return changes;
  }

  public List<Integer> getWorkItemIds() {
    return workItemIds;
  }

  public static final class Builder {
    private final String comment;
    private final List<RestTfvcCheckinChange> changes = new ArrayList<RestTfvcCheckinChange>();
    private final List<Integer> workItemIds = new ArrayList<Integer>();

    private Builder(String comment) {
      this.comment = comment;
    }

    public Builder addChange(RestTfvcCheckinChange change) {
      changes.add(Objects.requireNonNull(change, "change"));
      return this;
    }

    public Builder addWorkItemId(int id) {
      if (id <= 0) {
        throw new IllegalArgumentException("work item id must be positive");
      }
      Integer workItemId = Integer.valueOf(id);
      if (!workItemIds.contains(workItemId)) {
        workItemIds.add(workItemId);
      }
      return this;
    }

    public RestTfvcCheckinRequest build() {
      return new RestTfvcCheckinRequest(comment, changes, workItemIds);
    }
  }
}
