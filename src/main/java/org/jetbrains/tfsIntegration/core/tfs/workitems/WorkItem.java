package org.jetbrains.tfsIntegration.core.tfs.workitems;

import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.CheckinWorkItemAction;
import org.jetbrains.annotations.Nullable;

public class WorkItem {
  private final int myId;
  @Nullable
  private final String myAssignedTo;
  private final WorkItemState myState;
  private final String myTitle;
  private final int myRevision;
  private final WorkItemType myType;
  private final String myReason;

  public WorkItem(int id,
                  @Nullable String assignedTo,
                  WorkItemState state,
                  String title,
                  int revision,
                  WorkItemType type,
                  String reason) {
    myAssignedTo = assignedTo;
    myId = id;
    myReason = reason;
    myRevision = revision;
    myState = state;
    myTitle = title;
    myType = type;
  }

  public int getId() {
    return myId;
  }

  @Nullable
  public String getAssignedTo() {
    return myAssignedTo;
  }

  public WorkItemState getState() {
    return myState;
  }

  public String getTitle() {
    return myTitle;
  }

  public int getRevision() {
    return myRevision;
  }

  public WorkItemType getType() {
    return myType;
  }

  public String getReason() {
    return myReason;
  }

  public boolean isActionPossible(CheckinWorkItemAction action) {
    return action == CheckinWorkItemAction.None
        || action == CheckinWorkItemAction.Associate
        || myState == WorkItemState.ACTIVE && (myType == WorkItemType.BUG || myType == WorkItemType.TASK);
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    WorkItem workItem = (WorkItem) o;
    return myId == workItem.myId;
  }

  @Override
  public int hashCode() {
    return myId;
  }

  @Override
  public String toString() {
    return myTitle;
  }
}
