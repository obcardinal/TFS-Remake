package org.jetbrains.tfsIntegration.ui;

import com.intellij.ide.util.treeView.AbstractTreeStructure;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import com.intellij.ui.TreeTableSpeedSearch;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.dualView.TreeTableView;
import com.intellij.ui.treeStructure.NullNode;
import com.intellij.ui.treeStructure.SimpleTree;
import com.intellij.ui.treeStructure.SimpleTreeStructure.Impl;
import com.intellij.util.ObjectUtils;
import com.intellij.util.ui.UIUtil;
import com.intellij.util.ui.tree.TreeUtil;
import java.awt.BorderLayout;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.event.TableModelEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.checkin.CheckinParameters;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.core.tfs.TfsExecutionUtil;
import org.jetbrains.tfsIntegration.core.tfs.WorkItemsCheckinParameters;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItem;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class WorkItemsPanel implements Disposable {
   private JPanel myMainPanel;
   private TreeTableView myWorkItemsTable;
   private SimpleTree myWorkItemQueriesTree;
   private WorkItemQueriesTreeBuilder myTreeBuilder;
   private WorkItemsTableModel myWorkItemsTableModel;
   private WorkItemIdSearchPanel myWorkItemIdSearchPanel;
   private final CheckinParametersForm myForm;

   public WorkItemsPanel(CheckinParametersForm form) {
      this.myForm = form;
      this.createUIComponents();
      this.$$$setupUI$$$();
      this.ensureStandaloneLayout();
      this.myWorkItemsTable.setSelectionMode(0);
      this.myWorkItemsTable.getTree().setRootVisible(false);
      this.myWorkItemsTable.setShowGrid(true);
      this.myWorkItemsTable.setGridColor(UIUtil.getTableGridColor());
      this.myWorkItemsTable.setMaxItemsForSizeCalculation(1);
      new TreeTableSpeedSearch(this.myWorkItemsTable);
      this.setupWorkItemQueries();
   }

   private void setupWorkItemQueries() {
      this.myTreeBuilder = new WorkItemQueriesTreeBuilder(this.myWorkItemQueriesTree, new Impl(new NullNode()));
      Disposer.register(this, this.myTreeBuilder);
   }

   public void queryWorkItems(@NotNull TfsExecutionUtil.Process<WorkItemsQueryResult> query) {
      if (query == null) {
         $$$reportNull$$$0(0);
      }

      TfsExecutionUtil.ResultWithError<WorkItemsQueryResult> result = TfsExecutionUtil.executeInBackground("Performing Query", this.getProject(), query);
      String title = "Query Work Items";
      if (!result.cancelled && !result.showDialogIfError("Query Work Items")) {
         this.getState().getWorkItems(this.myForm.getSelectedServer()).update((WorkItemsQueryResult)ObjectUtils.assertNotNull(result.result));
         this.updateWorkItemsTable();
      }
   }

   private void updateWorkItemsTable() {
      this.myWorkItemsTableModel.setContent(this.getState().getWorkItems(this.myForm.getSelectedServer()));
      TreeUtil.expandAll(this.myWorkItemsTable.getTree());
   }

   public void update() {
      this.updateWorkItemsTable();
      this.updateWorkItemQueries();
   }

   private void updateWorkItemQueries() {
      this.clearOldTreeStructure();
      this.setNewTreeStructure();
   }

   private void clearOldTreeStructure() {
      AbstractTreeStructure oldTreeStructure = this.myTreeBuilder.getTreeStructure();
      if (oldTreeStructure instanceof Disposable) {
         Disposer.dispose((Disposable)oldTreeStructure);
      }

      this.myTreeBuilder.cleanUp();
   }

   private void setNewTreeStructure() {
      WorkItemQueriesTreeStructure newTreeStructure = new WorkItemQueriesTreeStructure(this);
      this.myTreeBuilder.setTreeStructure(newTreeStructure);
      Disposer.register(this.myTreeBuilder, newTreeStructure);
      this.myTreeBuilder.queueUpdate().doWhenDone(() -> {
         this.myTreeBuilder.expand(newTreeStructure.getPredefinedQueriesGroupNode(), (Runnable)null);
      });
   }

   @NotNull
   public CheckinParameters getState() {
      CheckinParameters var10000 = this.myForm.getState();
      if (var10000 == null) {
         $$$reportNull$$$0(1);
      }

      return var10000;
   }

   @NotNull
   public ServerInfo getServer() {
      ServerInfo var10000 = this.myForm.getSelectedServer();
      if (var10000 == null) {
         $$$reportNull$$$0(2);
      }

      return var10000;
   }

   @NotNull
   public Project getProject() {
      Project var10000 = this.myForm.getProject();
      if (var10000 == null) {
         $$$reportNull$$$0(3);
      }

      return var10000;
   }

   public void dispose() {
   }

   public JPanel getContentPane() {
      return this.myMainPanel;
   }

   private void createUIComponents() {
      this.myMainPanel = new JPanel(new BorderLayout());
      this.myWorkItemQueriesTree = new SimpleTree();
      this.myWorkItemsTableModel = new WorkItemsTableModel(new WorkItemsCheckinParameters());
      this.myWorkItemIdSearchPanel = new WorkItemIdSearchPanel("Find work item by ID:", new WorkItemIdSearchPanel.Target() {
         public Project getProject() {
            return WorkItemsPanel.this.getProject();
         }

         public ServerInfo getServer() {
            return WorkItemsPanel.this.getServer();
         }

         public void applySearchResult(ServerInfo server, WorkItemsQueryResult result) {
            WorkItemsPanel.this.getState().getWorkItems(server).update(result);
         }

         public void selectWorkItem(ServerInfo server, WorkItem workItem) {
            WorkItemsPanel.this.getState().getWorkItems(server).setAction(workItem, WorkItemIdSearchPanel.defaultCheckinAction(workItem));
         }

         public void refreshWorkItems() throws TfsException {
            WorkItemsPanel.this.updateWorkItemsTable();
         }
      });
      this.myWorkItemsTable = new TreeTableView(this.myWorkItemsTableModel) {
         protected void onTableChanged(@NotNull TableModelEvent e) {
            if (e == null) {
               $$$reportNull$$$0(0);
            }

            super.onTableChanged(e);
            this.getTree().setRowHeight(this.calculateRowHeight());
         }
      };
   }

   private void ensureStandaloneLayout() {
      if (this.myMainPanel.getComponentCount() > 0) {
         return;
      }

      JSplitPane splitPane = new JSplitPane(
         JSplitPane.HORIZONTAL_SPLIT,
         new JBScrollPane(this.myWorkItemQueriesTree),
         new JBScrollPane(this.myWorkItemsTable)
      );
      splitPane.setResizeWeight(0.35D);
      this.myMainPanel.add(this.myWorkItemIdSearchPanel, BorderLayout.NORTH);
      this.myMainPanel.add(splitPane, BorderLayout.CENTER);
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }

   private void $$$setupUI$$$() {
      org.jetbrains.tfsIntegration.ui.UiDesignerFallback.setup(this);
   }
}
