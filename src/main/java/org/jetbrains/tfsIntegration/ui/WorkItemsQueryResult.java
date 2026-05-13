package org.jetbrains.tfsIntegration.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItem;

public class WorkItemsQueryResult {
  private final List<WorkItem> myWorkItems;
  private final List<WorkItemRelationRow> myLinks;
  private final List<WorkItemRelationRow> myRelationRows;

  public WorkItemsQueryResult(List<WorkItem> workItems) {
    this(workItems, null, null);
  }

  public WorkItemsQueryResult(List<WorkItem> workItems, List<WorkItemRelationRow> links) {
    this(workItems, links, null);
  }

  public static WorkItemsQueryResult withRelationRows(List<WorkItem> workItems,
                                                      List<WorkItemRelationRow> relationRows) {
    if (relationRows == null) {
      throw new IllegalArgumentException("relationRows must not be null.");
    }
    return new WorkItemsQueryResult(workItems, null, relationRows);
  }

  private WorkItemsQueryResult(List<WorkItem> workItems,
                               List<WorkItemRelationRow> links,
                               List<WorkItemRelationRow> relationRows) {
    if (workItems == null) {
      throw new IllegalArgumentException("workItems must not be null.");
    }
    myWorkItems = Collections.unmodifiableList(new ArrayList<WorkItem>(workItems));
    myLinks = links == null ? null : Collections.unmodifiableList(new ArrayList<WorkItemRelationRow>(links));
    myRelationRows = relationRows == null
        ? null
        : Collections.unmodifiableList(new ArrayList<WorkItemRelationRow>(relationRows));
  }

  public List<WorkItem> getWorkItems() {
    return myWorkItems;
  }

  public List<WorkItemRelationRow> getLinks() {
    return myLinks;
  }

  public List<WorkItemRelationRow> getRelationRows() {
    return myRelationRows;
  }

  public boolean hasRelationRows() {
    return myRelationRows != null;
  }
}
