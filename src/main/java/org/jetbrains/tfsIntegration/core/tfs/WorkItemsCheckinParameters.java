package org.jetbrains.tfsIntegration.core.tfs;

import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.CheckinWorkItemAction;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItem;
import org.jetbrains.tfsIntegration.ui.WorkItemRelationRow;
import org.jetbrains.tfsIntegration.ui.WorkItemsQueryResult;

public class WorkItemsCheckinParameters {
  private List<WorkItem> myWorkItems;
  private Map<WorkItem, CheckinWorkItemAction> myActions;
  private List<WorkItemRelationRow> myLinks;
  private List<WorkItemRelationRow> myRelationRows;

  private WorkItemsCheckinParameters(List<WorkItem> workItems,
                                     Map<WorkItem, CheckinWorkItemAction> actions,
                                     List<WorkItemRelationRow> links,
                                     List<WorkItemRelationRow> relationRows) {
    if (workItems == null) {
      throw new IllegalArgumentException("workItems must not be null.");
    }
    if (actions == null) {
      throw new IllegalArgumentException("actions must not be null.");
    }
    myWorkItems = workItems;
    myActions = actions;
    myLinks = links;
    myRelationRows = relationRows;
  }

  public WorkItemsCheckinParameters() {
    this(Collections.<WorkItem>emptyList(), new HashMap<WorkItem, CheckinWorkItemAction>(), null, null);
  }

  public CheckinWorkItemAction getAction(WorkItem workItem) {
    if (workItem == null) {
      throw new IllegalArgumentException("workItem must not be null.");
    }
    return myActions.get(workItem);
  }

  public void setAction(WorkItem workItem, CheckinWorkItemAction action) {
    if (workItem == null) {
      throw new IllegalArgumentException("workItem must not be null.");
    }
    if (action == null) {
      throw new IllegalArgumentException("action must not be null.");
    }
    myActions.put(workItem, action);
  }

  public void removeAction(WorkItem workItem) {
    if (workItem == null) {
      throw new IllegalArgumentException("workItem must not be null.");
    }
    myActions.remove(workItem);
  }

  public List<WorkItem> getWorkItems() {
    return Collections.unmodifiableList(myWorkItems);
  }

  public List<WorkItemRelationRow> getLinks() {
    return myLinks == null ? null : Collections.unmodifiableList(myLinks);
  }

  public List<WorkItemRelationRow> getRelationRows() {
    return myRelationRows == null ? null : Collections.unmodifiableList(myRelationRows);
  }

  public boolean hasRelationRows() {
    return myRelationRows != null;
  }

  public WorkItemsCheckinParameters createCopy() {
    return new WorkItemsCheckinParameters(new ArrayList<WorkItem>(myWorkItems),
        new HashMap<WorkItem, CheckinWorkItemAction>(myActions),
        myLinks == null ? null : new ArrayList<WorkItemRelationRow>(myLinks),
        myRelationRows == null ? null : new ArrayList<WorkItemRelationRow>(myRelationRows));
  }

  public void update(WorkItemsQueryResult queryResult) {
    if (queryResult == null) {
      throw new IllegalArgumentException("queryResult must not be null.");
    }
    myWorkItems = queryResult.getWorkItems();
    myLinks = queryResult.getLinks();
    myRelationRows = queryResult.getRelationRows();
    myActions.clear();
  }

  public void update(WorkItemsCheckinParameters parameters) {
    if (parameters == null) {
      throw new IllegalArgumentException("parameters must not be null.");
    }
    myWorkItems = parameters.myWorkItems;
    myLinks = parameters.myLinks;
    myRelationRows = parameters.myRelationRows;
    myActions = parameters.myActions;
  }

  public Map<WorkItem, CheckinWorkItemAction> getWorkItemsActions() {
    return Collections.unmodifiableMap(myActions);
  }
}
