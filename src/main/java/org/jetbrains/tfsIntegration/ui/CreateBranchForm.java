package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.TextFieldWithBrowseButton.NoPathCompletion;
import com.intellij.ui.DocumentAdapter;
import com.intellij.util.EventDispatcher;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import javax.swing.event.DocumentEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.TFSBundle;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.version.VersionSpecBase;
import org.jetbrains.tfsIntegration.ui.servertree.ServerBrowserDialog;

public class CreateBranchForm {
   private JTextField mySourceField;
   private SelectRevisionForm myRevisionForm;
   private JCheckBox myCreateLocalWorkingCopiesCheckBox;
   private NoPathCompletion myTargetField;
   private JPanel myContentPane;
   private JLabel myTargetLabel;
   private final EventDispatcher<ChangeListener> myEventDispatcher;

   public CreateBranchForm(final Project project, final WorkspaceInfo workspace, String serverPath, boolean isDirectory) {
      this.$$$setupUI$$$();
      this.myEventDispatcher = EventDispatcher.create(ChangeListener.class);
      this.mySourceField.setText(serverPath);
      this.myTargetLabel.setLabelFor(this.myTargetField.getChildComponent());
      this.myTargetField.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            String serverPath = CreateBranchForm.this.myTargetField.getText() != null && CreateBranchForm.this.myTargetField.getText().length() > 0 ? CreateBranchForm.this.myTargetField.getText() : CreateBranchForm.this.mySourceField.getText();
            ServerBrowserDialog d = new ServerBrowserDialog(TFSBundle.message("choose.branch.target.folder.dialog.title"), project, workspace.getServer(), serverPath, true, true);
            if (d.showAndGet()) {
               CreateBranchForm.this.myTargetField.setText(d.getSelectedPath());
            }

         }
      });
      ((JTextField)this.myTargetField.getChildComponent()).getDocument().addDocumentListener(new DocumentAdapter() {
         protected void textChanged(@NotNull DocumentEvent e) {
            if (e == null) {
               $$$reportNull$$$0(0);
            }

            ((ChangeListener)CreateBranchForm.this.myEventDispatcher.getMulticaster()).stateChanged(new ChangeEvent(e));
         }
      });
      this.myRevisionForm.init(project, workspace, serverPath, isDirectory);
   }

   public void addListener(ChangeListener listener) {
      this.myEventDispatcher.addListener(listener);
   }

   @Nullable
   public VersionSpecBase getVersionSpec() {
      return this.myRevisionForm.getVersionSpec();
   }

   public JComponent getContentPane() {
      return this.myContentPane;
   }

   public String getTargetPath() {
      return this.myTargetField.getText();
   }

   public boolean isCreateWorkingCopies() {
      return this.myCreateLocalWorkingCopiesCheckBox.isSelected();
   }

   public JComponent getPreferredFocusedComponent() {
      return this.myTargetField.getChildComponent();
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }

   private void $$$setupUI$$$() {
      org.jetbrains.tfsIntegration.ui.UiDesignerFallback.setup(this);
   }
}
