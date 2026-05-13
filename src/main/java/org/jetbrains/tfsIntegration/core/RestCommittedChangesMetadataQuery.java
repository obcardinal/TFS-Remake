package org.jetbrains.tfsIntegration.core;

import java.time.Instant;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetQuery;

public final class RestCommittedChangesMetadataQuery {
  private String itemPath;
  private String author;
  private Integer fromChangesetId;
  private Integer toChangesetId;
  private Instant fromDate;
  private Instant toDate;
  private Boolean followRenames;
  private String orderBy;

  public RestCommittedChangesMetadataQuery itemPath(String itemPath) {
    this.itemPath = trimToNull(itemPath);
    return this;
  }

  public RestCommittedChangesMetadataQuery author(String author) {
    this.author = trimToNull(author);
    return this;
  }

  public RestCommittedChangesMetadataQuery fromChangesetId(Integer fromChangesetId) {
    this.fromChangesetId = fromChangesetId;
    return this;
  }

  public RestCommittedChangesMetadataQuery toChangesetId(Integer toChangesetId) {
    this.toChangesetId = toChangesetId;
    return this;
  }

  public RestCommittedChangesMetadataQuery fromDate(Instant fromDate) {
    this.fromDate = fromDate;
    return this;
  }

  public RestCommittedChangesMetadataQuery toDate(Instant toDate) {
    this.toDate = toDate;
    return this;
  }

  public RestCommittedChangesMetadataQuery followRenames(Boolean followRenames) {
    this.followRenames = followRenames;
    return this;
  }

  public RestCommittedChangesMetadataQuery orderBy(String orderBy) {
    this.orderBy = trimToNull(orderBy);
    return this;
  }

  TfvcChangesetQuery toTfvcQuery() {
    return new TfvcChangesetQuery()
        .itemPath(itemPath)
        .author(author)
        .fromId(fromChangesetId)
        .toId(toChangesetId)
        .fromDate(fromDate)
        .toDate(toDate)
        .followRenames(followRenames)
        .orderBy(orderBy);
  }

  private static String trimToNull(String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }
}
