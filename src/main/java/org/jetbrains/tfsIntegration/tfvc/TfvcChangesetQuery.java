package org.jetbrains.tfsIntegration.tfvc;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

public final class TfvcChangesetQuery {
  private String itemPath;
  private Integer fromId;
  private Integer toId;
  private Instant fromDate;
  private Instant toDate;
  private String author;
  private Boolean followRenames;
  private String orderBy;

  public TfvcChangesetQuery itemPath(String itemPath) {
    this.itemPath = itemPath;
    return this;
  }

  public TfvcChangesetQuery fromId(Integer fromId) {
    this.fromId = fromId;
    return this;
  }

  public TfvcChangesetQuery toId(Integer toId) {
    this.toId = toId;
    return this;
  }

  public TfvcChangesetQuery fromDate(Instant fromDate) {
    this.fromDate = fromDate;
    return this;
  }

  public TfvcChangesetQuery toDate(Instant toDate) {
    this.toDate = toDate;
    return this;
  }

  public TfvcChangesetQuery author(String author) {
    this.author = author;
    return this;
  }

  public TfvcChangesetQuery followRenames(Boolean followRenames) {
    this.followRenames = followRenames;
    return this;
  }

  public TfvcChangesetQuery orderBy(String orderBy) {
    this.orderBy = orderBy;
    return this;
  }

  Map<String, String> toQueryParameters() {
    Map<String, String> params = new LinkedHashMap<String, String>();
    put(params, "searchCriteria.itemPath", itemPath);
    put(params, "searchCriteria.fromId", fromId);
    put(params, "searchCriteria.toId", toId);
    put(params, "searchCriteria.fromDate", fromDate);
    put(params, "searchCriteria.toDate", toDate);
    put(params, "searchCriteria.author", author);
    put(params, "searchCriteria.followRenames", followRenames);
    put(params, "$orderby", orderBy);
    return params;
  }

  private static void put(Map<String, String> params, String key, Object value) {
    if (value != null) {
      params.put(key, value.toString());
    }
  }
}
