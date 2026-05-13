package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.ui.Messages;
import com.intellij.ui.DoubleClickListener;
import com.intellij.util.EventDispatcher;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.VersionControlLabel;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.VersionSpec;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.util.Collections;
import java.util.EventListener;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.core.TFSBundle;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class SelectLabelForm {
   private JTextField myNameField;
   private JTextField myOwnerField;
   private JButton myFindButton;
   private JTable myLabelsTable;
   private JPanel myContentPane;
   private final LabelsTableModel myLabelsTableModel;
   private final EventDispatcher<SelectLabelForm.Listener> myEventDispatcher;

   public SelectLabelForm(final SelectLabelDialog dialog, final WorkspaceInfo workspace) {
      this.$$$setupUI$$$();
      this.myEventDispatcher = EventDispatcher.create(SelectLabelForm.Listener.class);
      this.myLabelsTableModel = new LabelsTableModel();
      this.myLabelsTable.setModel(this.myLabelsTableModel);
      this.myLabelsTable.setSelectionMode(0);
      this.myLabelsTable.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
         public void valueChanged(ListSelectionEvent e) {
            ((SelectLabelForm.Listener)SelectLabelForm.this.myEventDispatcher.getMulticaster()).selectionChanged();
         }
      });
      (new DoubleClickListener() {
         protected boolean onDoubleClick(MouseEvent e) {
            if (SelectLabelForm.this.isLabelSelected()) {
               dialog.close(0);
               return true;
            } else {
               return false;
            }
         }
      }).installOn(this.myLabelsTable);
      this.myFindButton.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            try {
               String owner = SelectLabelForm.this.myOwnerField.getText().trim();
               if ("".equals(owner)) {
                  owner = null;
               }

               String name = SelectLabelForm.this.myNameField.getText().trim();
               if ("".equals(name)) {
                  name = null;
               }

               List<VersionControlLabel> labels = workspace.getServer().getVCS().queryLabels(name, "$/", owner, false, (String)null, (VersionSpec)null, false, SelectLabelForm.this.getContentPane(), TFSBundle.message("searching.for.label"));
               SelectLabelForm.this.myLabelsTableModel.setLabels(LabelsTableRowMapper.fromLegacyLabels(labels));
            } catch (TfsException var8) {
               SelectLabelForm.this.myLabelsTableModel.setLabels(Collections.<TfvcLabelUiModel>emptyList());
               Messages.showErrorDialog(SelectLabelForm.this.myContentPane, var8.getMessage(), "Find Label");
            } finally {
               ((SelectLabelForm.Listener)SelectLabelForm.this.myEventDispatcher.getMulticaster()).selectionChanged();
            }

         }
      });
   }

   public JPanel getContentPane() {
      return this.myContentPane;
   }

   public void addListener(SelectLabelForm.Listener listener) {
      this.myEventDispatcher.addListener(listener);
   }

   public void removeListener(SelectLabelForm.Listener listener) {
      this.myEventDispatcher.removeListener(listener);
   }

   public boolean isLabelSelected() {
      return this.myLabelsTable.getSelectedRowCount() == 1;
   }

   @NotNull
   public TfvcLabelUiModel getLabel() {
      TfvcLabelUiModel var10000 = this.myLabelsTableModel.getLabelAt(this.myLabelsTable.getSelectedRow());
      if (var10000 == null) {
         $$$reportNull$$$0(0);
      }

      return var10000;
   }

   public interface Listener extends EventListener {
      void selectionChanged();
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }

   private void $$$setupUI$$$() {
      org.jetbrains.tfsIntegration.ui.UiDesignerFallback.setup(this);
   }
}
