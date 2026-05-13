package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import javax.swing.JComponent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;

public class SelectLabelDialog extends DialogWrapper {
   private final WorkspaceInfo myWorkspace;
   private SelectLabelForm mySelectLabelForm;

   public SelectLabelDialog(Project project, WorkspaceInfo workspace) {
      super(project, true);
      this.myWorkspace = workspace;
      this.setTitle("Choose Label");
      this.setOKButtonText("Choose");
      this.init();
      this.updateButtons();
   }

   @Nullable
   protected JComponent createCenterPanel() {
      this.mySelectLabelForm = new SelectLabelForm(this, this.myWorkspace);
      this.mySelectLabelForm.addListener(new SelectLabelForm.Listener() {
         public void selectionChanged() {
            SelectLabelDialog.this.updateButtons();
         }
      });
      return this.mySelectLabelForm.getContentPane();
   }

   private void updateButtons() {
      this.setOKActionEnabled(this.mySelectLabelForm.isLabelSelected());
   }

   @NotNull
   public String getLabelString() {
      TfvcLabelUiModel label = this.mySelectLabelForm.getLabel();
      String var10000 = label.getVersionSpecString();
      if (var10000 == null) {
         $$$reportNull$$$0(0);
      }

      return var10000;
   }

   protected String getDimensionServiceKey() {
      return "TFS.SelectLabel";
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
