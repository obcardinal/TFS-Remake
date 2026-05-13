package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.Disposable;
import com.intellij.ui.treeStructure.SimpleTreeStructure;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.checkin.CheckinParameters;
import org.jetbrains.tfsIntegration.core.tfs.ModernTfvcVersionControlServer;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.core.tfs.TfsExecutionUtil;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlServer;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.wit.WitSavedQuery;

public class WorkItemQueriesTreeStructure extends SimpleTreeStructure implements QueriesTreeContext, Disposable {
   @NotNull
   private final WorkItemQueriesTreeRootNode myRootNode;
   @NotNull
   private final CheckinParameters myState;
   @NotNull
   private final ServerInfo myServer;
   @NotNull
   private final WorkItemsPanel myPanel;

   public WorkItemQueriesTreeStructure(@NotNull WorkItemsPanel panel) {
      if (panel == null) {
         $$$reportNull$$$0(0);
      }      this.myPanel = panel;
      this.myState = panel.getState();
      this.myServer = panel.getServer();
      this.myRootNode = new WorkItemQueriesTreeRootNode(this);
   }

   @NotNull
   public PredefinedQueriesGroupNode getPredefinedQueriesGroupNode() {
      PredefinedQueriesGroupNode var10000 = this.myRootNode.getPredefinedQueriesGroupNode();
      if (var10000 == null) {
         $$$reportNull$$$0(1);
      }

      return var10000;
   }

   @NotNull
   public Object getRootElement() {
      WorkItemQueriesTreeRootNode var10000 = this.myRootNode;
      if (this.myRootNode == null) {
         $$$reportNull$$$0(2);
      }

      return var10000;
   }

   public boolean isToBuildChildrenInBackground(@NotNull Object element) {
      if (element == null) {
         $$$reportNull$$$0(3);
      }

      return element instanceof SavedQueryFolderNode;
   }

   @NotNull
   public CheckinParameters getState() {
      CheckinParameters var10000 = this.myState;
      if (this.myState == null) {
         $$$reportNull$$$0(4);
      }

      return var10000;
   }

   @NotNull
   public ServerInfo getServer() {
      ServerInfo var10000 = this.myServer;
      if (this.myServer == null) {
         $$$reportNull$$$0(5);
      }

      return var10000;
   }

   public void queryWorkItems(@NotNull TfsExecutionUtil.Process<WorkItemsQueryResult> query) {
      if (query == null) {
         $$$reportNull$$$0(7);
      }

      this.myPanel.queryWorkItems(query);
   }

   public WitSavedQuery getSavedQueryHierarchy(String projectName) throws TfsException {
      return getModernVcs().getSavedQueryHierarchy(projectName, this.myPanel.getProject(), "Load Saved Work Item Queries");
   }

   public WitSavedQuery getSavedQuery(String projectName, String queryPathOrId) throws TfsException {
      return getModernVcs().getSavedQuery(projectName, queryPathOrId, this.myPanel.getProject(), "Load Saved Work Item Query Folder");
   }

   private ModernTfvcVersionControlServer getModernVcs() throws TfsException {
      VersionControlServer vcs = this.myServer.getVCS();
      if (vcs instanceof ModernTfvcVersionControlServer) {
         return (ModernTfvcVersionControlServer)vcs;
      }
      throw new TfsException("Saved WIT queries require the modern REST client.");
   }

   public void dispose() {
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
