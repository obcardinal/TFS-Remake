package org.jetbrains.tfsIntegration.ui;

import org.jetbrains.tfsIntegration.checkin.CheckinParameters;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.core.tfs.TfsExecutionUtil;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.wit.WitSavedQuery;

public interface QueriesTreeContext {
  CheckinParameters getState();

  ServerInfo getServer();

  WitSavedQuery getSavedQueryHierarchy(String projectName) throws TfsException;

  WitSavedQuery getSavedQuery(String projectName, String queryPathOrId) throws TfsException;

  void queryWorkItems(TfsExecutionUtil.Process<WorkItemsQueryResult> query);
}
