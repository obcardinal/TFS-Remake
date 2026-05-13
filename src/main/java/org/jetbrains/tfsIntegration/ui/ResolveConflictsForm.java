package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.util.EventDispatcher;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Conflict;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EventListener;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import javax.swing.event.TableModelEvent;
import javax.swing.event.TableModelListener;
import org.jetbrains.tfsIntegration.core.tfs.conflicts.ResolveConflictHelper;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class ResolveConflictsForm {
   private JTable myItemsTable;
   private JPanel myContentPanel;
   private JButton myAcceptYoursButton;
   private JButton myAcceptTheirsButton;
   private JButton myMergeButton;
   private final ConflictsTableModel myItemsTableModel;
   private final ResolveConflictHelper myResolveConflictHelper;
   private final EventDispatcher<ResolveConflictsForm.Listener> myEventDispatcher;
   private List<Conflict> myConflicts = new ArrayList<Conflict>();

	   public ResolveConflictsForm(ResolveConflictHelper resolveConflictHelper) {
	      this.$$$setupUI$$$();
	      this.ensureFallbackLayout();
	      this.myEventDispatcher = EventDispatcher.create(ResolveConflictsForm.Listener.class);
	      this.myResolveConflictHelper = resolveConflictHelper;
	      this.myItemsTableModel = new ConflictsTableModel();
	      this.myItemsTable.setModel(this.myItemsTableModel);
	      this.myItemsTable.setSelectionMode(2);
	      this.addListeners();
	      this.updateConflictsTable();
	      this.enableButtons(new int[0]);
	   }

	   private void ensureFallbackLayout() {
	      if (this.myContentPanel.getComponentCount() > 0) {
	         return;
	      }
	      this.myAcceptYoursButton.setText("Accept Yours");
	      this.myAcceptTheirsButton.setText("Accept Theirs");
	      this.myMergeButton.setText("Merge...");
	      this.myItemsTable.setFillsViewportHeight(true);
	      this.myContentPanel.setLayout(new BorderLayout(8, 8));
	      this.myContentPanel.add(new JBScrollPane(this.myItemsTable), BorderLayout.CENTER);
	      JPanel actionsPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
	      actionsPanel.add(this.myAcceptYoursButton);
	      actionsPanel.add(this.myAcceptTheirsButton);
	      actionsPanel.add(this.myMergeButton);
	      this.myContentPanel.add(actionsPanel, BorderLayout.SOUTH);
	   }

   private void updateConflictsTable() {
      this.myConflicts = ConflictsTableRowMapper.sortedPayload(this.myResolveConflictHelper.getConflicts());
      this.myItemsTableModel.setRows(ConflictsTableRowMapper.fromLegacyConflicts(this.myConflicts));
   }

   private void addListeners() {
      this.myItemsTableModel.addTableModelListener(new TableModelListener() {
         public void tableChanged(TableModelEvent e) {
            if (ResolveConflictsForm.this.myItemsTableModel.getRowCount() == 0) {
               ((ResolveConflictsForm.Listener)ResolveConflictsForm.this.myEventDispatcher.getMulticaster()).close();
            }

         }
      });
      this.myItemsTable.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
         public void valueChanged(ListSelectionEvent se) {
            int[] selectedIndices = ResolveConflictsForm.this.myItemsTable.getSelectedRows();
            ResolveConflictsForm.this.enableButtons(selectedIndices);
         }
      });
      this.myAcceptYoursButton.addActionListener(new ResolveConflictsForm.MergeActionListener() {
         protected void execute(Conflict conflict) throws TfsException, VcsException {
            ResolveConflictsForm.this.myResolveConflictHelper.acceptYours(conflict);
         }
      });
      this.myAcceptTheirsButton.addActionListener(new ResolveConflictsForm.MergeActionListener() {
         protected void execute(Conflict conflict) throws TfsException, IOException, VcsException {
            ResolveConflictsForm.this.myResolveConflictHelper.acceptTheirs(conflict);
         }
      });
      this.myMergeButton.addActionListener(new ResolveConflictsForm.MergeActionListener() {
         protected void execute(Conflict conflict) throws TfsException, VcsException {
            ResolveConflictsForm.this.myResolveConflictHelper.acceptMerge(conflict);
         }
      });
   }

   public JComponent getPanel() {
      return this.myContentPanel;
   }

   public void addListener(ResolveConflictsForm.Listener listener) {
      this.myEventDispatcher.addListener(listener);
   }

   public void removeListener(ResolveConflictsForm.Listener listener) {
      this.myEventDispatcher.removeListener(listener);
   }

   private void enableButtons(int[] selectedIndices) {
      this.myAcceptYoursButton.setEnabled(selectedIndices.length > 0);
      this.myAcceptTheirsButton.setEnabled(selectedIndices.length > 0);
      boolean mergeEnabled = selectedIndices.length > 0;
      int[] var3 = selectedIndices;
      int var4 = selectedIndices.length;

      for(int var5 = 0; var5 < var4; ++var5) {
         int index = var3[var5];
         Conflict conflict = this.conflictAtSelectedRow(index);
         if (!ResolveConflictHelper.canMerge(conflict)) {
            mergeEnabled = false;
            break;
         }
      }

      this.myMergeButton.setEnabled(mergeEnabled);
   }

   private abstract class MergeActionListener implements ActionListener {
      private MergeActionListener() {
      }

      public void actionPerformed(ActionEvent ae) {
         String message;
         try {
            List<Conflict> selectedConflicts = ResolveConflictsForm.this.getSelectedConflicts();
            int var11 = selectedConflicts.size();

            for(int var5 = 0; var5 < var11; ++var5) {
               Conflict conflict = selectedConflicts.get(var5);
               this.execute(conflict);
            }

            ResolveConflictsForm.this.updateConflictsTable();
         } catch (TfsException var8) {
            message = "Failed to resolve conlict.\n" + var8.getMessage();
            Messages.showErrorDialog(ResolveConflictsForm.this.myContentPanel, message, "Resolve Conflicts");
         } catch (IOException var9) {
            message = "Failed to resolve conlict.\n" + var9.getMessage();
            Messages.showErrorDialog(ResolveConflictsForm.this.myContentPanel, message, "Resolve Conflicts");
         } catch (VcsException var10) {
            message = "Failed to resolve conlict.\n" + var10.getMessage();
            Messages.showErrorDialog(ResolveConflictsForm.this.myContentPanel, message, "Resolve Conflicts");
         }

      }

      protected abstract void execute(Conflict var1) throws TfsException, IOException, VcsException;
   }

   private List<Conflict> getSelectedConflicts() {
      int[] selectedRows = this.myItemsTable.getSelectedRows();
      List<Conflict> result = new ArrayList<Conflict>(selectedRows.length);
      for (int row : selectedRows) {
         result.add(this.conflictAtSelectedRow(row));
      }
      return result;
   }

   private Conflict conflictAtSelectedRow(int selectedRow) {
      int modelRow = this.myItemsTable.convertRowIndexToModel(selectedRow);
      return this.myConflicts.get(modelRow);
   }

   public interface Listener extends EventListener {
      void close();
   }

   private void $$$setupUI$$$() {
      org.jetbrains.tfsIntegration.ui.UiDesignerFallback.setup(this);
   }
}
