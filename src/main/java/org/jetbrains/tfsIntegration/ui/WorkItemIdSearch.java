package org.jetbrains.tfsIntegration.ui;

import java.util.List;
import org.jetbrains.tfsIntegration.core.tfs.ModernTfvcVersionControlServer;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlServer;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItem;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.wit.WitUnsupportedOperationException;

public final class WorkItemIdSearch {
  private WorkItemIdSearch() {
  }

  public static WorkItemsQueryResult query(ServerInfo server,
                                           int workItemId,
                                           Object projectOrComponent,
                                           String progressTitle) throws TfsException {
    if (server == null) {
      throw new IllegalArgumentException("server must not be null.");
    }
    if (workItemId <= 0) {
      throw new TfsException("Work item ID must be a positive number.");
    }
    VersionControlServer vcs = server.getVCS();
    if (!(vcs instanceof ModernTfvcVersionControlServer)) {
      throw new TfsException("Work item ID search requires the modern REST WIT client.");
    }
    try {
      List<WorkItem> workItems = ((ModernTfvcVersionControlServer)vcs)
          .queryWorkItemsByWiql(wiqlForId(workItemId), projectOrComponent, progressTitle);
      return new WorkItemsQueryResult(workItems);
    } catch (WitUnsupportedOperationException e) {
      throw new TfsException("Work item ID search is not supported by WIT REST: " + e.getMessage(), e);
    }
  }

  static String wiqlForId(int workItemId) throws TfsException {
    if (workItemId <= 0) {
      throw new TfsException("Work item ID must be a positive number.");
    }
    return "SELECT [System.Id] FROM WorkItems WHERE [System.Id] = " + workItemId;
  }
}
