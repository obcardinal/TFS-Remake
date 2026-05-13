package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import javax.swing.Action;
import javax.swing.JComponent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;

public class ManageWorkspacesDialog extends DialogWrapper {
   private final Project myProject;

   public ManageWorkspacesDialog(Project project) {
      super(project, true);
      this.myProject = project;
      this.setTitle("Manage TFS Servers and Workspaces");
      this.setOKButtonText("Close");
      this.init();
   }

   @NotNull
   protected Action[] createActions() {
      Action[] var10000 = new Action[]{this.getOKAction(), this.getHelpAction()};
      if (var10000 == null) {
         $$$reportNull$$$0(0);
      }

      return var10000;
   }

   @Nullable
   protected JComponent createCenterPanel() {
      ManageWorkspacesForm f = new ManageWorkspacesForm(this.myProject, true);
      f.setShowWorkspaces(true);
      return f.getContentPane();
   }

   protected String getDimensionServiceKey() {
      return "TFS.ManageWorkspaces";
   }

   protected String getHelpId() {
      return "project.propVCSSupport.VCSs.TFS.manage";
   }

   protected void doOKAction() {
      super.doOKAction();
      TfsFileUtil.markEverythingDirty(this.myProject);
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
