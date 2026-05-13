package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.ui.DocumentAdapter;
import com.intellij.util.EventDispatcher;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.LabelItemSpec;
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EventListener;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import javax.swing.table.DefaultTableCellRenderer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.labels.ItemAndVersion;
import org.jetbrains.tfsIntegration.core.tfs.labels.LabelItemSpecWithItems;
import org.jetbrains.tfsIntegration.core.tfs.labels.LabelModel;

public class ApplyLabelForm {
   private final Project myProject;
   private final WorkspaceInfo myWorkspace;
   private final String mySourcePath;
   private JPanel myContentPane;
   private JTextField myLabelNameTextField;
   private JTextArea myLabelCommentTextArea;
   private JTable myTable;
   private JButton myAddButton;
   private JButton myRemoveButton;
   private LabelItemsTableModel myTableModel;
   private final LabelModel myLabelModel;
   private List<ItemAndVersion> myDisplayedItems = Collections.emptyList();
   private final EventDispatcher<ApplyLabelForm.Listener> myEventDispatcher;

   public ApplyLabelForm(Project project, WorkspaceInfo workspace, String sourcePath) {
      this.$$$setupUI$$$();
      this.myEventDispatcher = EventDispatcher.create(ApplyLabelForm.Listener.class);
      this.myProject = project;
      this.myWorkspace = workspace;
      this.mySourcePath = sourcePath;
      this.myLabelModel = new LabelModel();
      this.myLabelNameTextField.getDocument().addDocumentListener(new DocumentAdapter() {
         protected void textChanged(@NotNull DocumentEvent e) {
            if (e == null) {
               $$$reportNull$$$0(0);
            }

            ((ApplyLabelForm.Listener)ApplyLabelForm.this.myEventDispatcher.getMulticaster()).dataChanged(ApplyLabelForm.this.getLabelName(), ApplyLabelForm.this.myTableModel.getRowCount());
         }
      });
      this.myAddButton.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            ApplyLabelForm.this.addItems();
         }
      });
      this.myRemoveButton.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            ApplyLabelForm.this.removeItems();
         }
      });
      this.initTable();
      this.updateButtons();
   }

   private void initTable() {
      this.myTableModel = new LabelItemsTableModel();
      this.myTable.setModel(this.myTableModel);

      for(int i = 0; i < LabelItemsTableModel.Column.values().length; ++i) {
         this.myTable.getColumnModel().getColumn(i).setPreferredWidth(LabelItemsTableModel.Column.values()[i].getWidth());
      }

      this.myTable.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
         public void valueChanged(ListSelectionEvent e) {
            ApplyLabelForm.this.updateButtons();
         }
      });
      this.myTable.getColumnModel().getColumn(LabelItemsTableModel.Column.Item.ordinal()).setCellRenderer(new DefaultTableCellRenderer() {
         public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
            super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            RestLabelItemUiModel item = ApplyLabelForm.this.myTableModel.getItemAt(table.convertRowIndexToModel(row));
            this.setIcon("Folder".equals(item.getItemType()) ? UiConstants.ICON_FOLDER : UiConstants.ICON_FILE);
            this.setValue(item.getPath());
            return this;
         }
      });
   }

   private void removeItems() {
      List<LabelItemSpecWithItems> removalSpecs = new ArrayList(this.myTable.getSelectedRows().length);
      int[] var2 = this.myTable.getSelectedRows();
      int var3 = var2.length;

      for(int var4 = 0; var4 < var3; ++var4) {
         int selectedRow = var2[var4];
         int modelRow = this.myTable.convertRowIndexToModel(selectedRow);
         removalSpecs.add(LabelItemSpecWithItems.createForRemove(this.myDisplayedItems.get(modelRow)));
      }

      this.myLabelModel.addAll(removalSpecs);
      this.reloadItems();
   }

   private void reloadItems() {
      this.myDisplayedItems = this.myLabelModel.calculateItemsToDisplay();
      this.myTableModel.setContent(LabelItemsTableRowMapper.fromLegacyItems(this.myDisplayedItems));
      ((ApplyLabelForm.Listener)this.myEventDispatcher.getMulticaster()).dataChanged(this.getLabelName(), this.myTableModel.getRowCount());
   }

   public void addItems() {
      AddItemDialog d = new AddItemDialog(this.myProject, this.myWorkspace, this.mySourcePath);
      if (d.showAndGet()) {
         this.myLabelModel.add(d.getLabelSpec());
         this.reloadItems();
      }

   }

   private void updateButtons() {
      this.myRemoveButton.setEnabled(this.myTable.getSelectedRowCount() > 0);
   }

   public JPanel getContentPane() {
      return this.myContentPane;
   }

   public String getLabelName() {
      return this.myLabelNameTextField.getText().trim();
   }

   public String getLabelComment() {
      return this.myLabelCommentTextArea.getText();
   }

   public List<LabelItemSpec> getLabelItemSpecs() {
      return this.myLabelModel.getLabelItemSpecs();
   }

   public void addListener(ApplyLabelForm.Listener listener) {
      this.myEventDispatcher.addListener(listener);
   }

   public void removeListener(ApplyLabelForm.Listener listener) {
      this.myEventDispatcher.addListener(listener);
   }

   public interface Listener extends EventListener {
      void dataChanged(String var1, int var2);
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }

   private void $$$setupUI$$$() {
      org.jetbrains.tfsIntegration.ui.UiDesignerFallback.setup(this);
   }
}
