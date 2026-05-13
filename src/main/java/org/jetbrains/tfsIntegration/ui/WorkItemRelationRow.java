package org.jetbrains.tfsIntegration.ui;

public final class WorkItemRelationRow {
  private final int sourceId;
  private final int targetId;
  private final String rel;
  private final int index;
  private final boolean syntheticRoot;
  private final boolean rawSourceWasNull;
  private final String url;

  public WorkItemRelationRow(int sourceId,
                             int targetId,
                             String rel,
                             int index,
                             boolean syntheticRoot,
                             boolean rawSourceWasNull,
                             String url) {
    if (sourceId < 0) {
      throw new IllegalArgumentException("sourceId must not be negative.");
    }
    if (targetId <= 0) {
      throw new IllegalArgumentException("targetId must be positive.");
    }
    this.sourceId = sourceId;
    this.targetId = targetId;
    this.rel = rel;
    this.index = index;
    this.syntheticRoot = syntheticRoot;
    this.rawSourceWasNull = rawSourceWasNull;
    this.url = url;
  }

  public static WorkItemRelationRow root(int targetId, int index, boolean rawSourceWasNull) {
    return new WorkItemRelationRow(0, targetId, null, index, true, rawSourceWasNull, null);
  }

  public int getSourceId() {
    return sourceId;
  }

  public int getTargetId() {
    return targetId;
  }

  public String getRel() {
    return rel;
  }

  public int getIndex() {
    return index;
  }

  public boolean isSyntheticRoot() {
    return syntheticRoot;
  }

  public boolean isRawSourceWasNull() {
    return rawSourceWasNull;
  }

  public String getUrl() {
    return url;
  }
}
