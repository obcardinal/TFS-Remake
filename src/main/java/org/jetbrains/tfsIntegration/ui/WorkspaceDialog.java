package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.util.text.StringUtil;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.TFSBundle;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkingFolderInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;

public class WorkspaceDialog extends DialogWrapper {
   private final WorkspaceForm myForm;

   public WorkspaceDialog(Project project, @NotNull ServerInfo server) {
      super(project, true);
      this.myForm = new WorkspaceForm(project, server);
      this.myForm.addListener(new ChangeListener() {
         public void stateChanged(ChangeEvent e) {
            WorkspaceDialog.this.revalidate();
         }
      });
      this.init();
      this.setTitle(TFSBundle.message("create.workspace.dialog.title"));
      this.setOKButtonText(TFSBundle.message("create.workspace.dialog.ok.button.text"));
      this.revalidate();
   }

   public WorkspaceDialog(Project project, @NotNull WorkspaceInfo workspace) {
      super(project, true);
      this.myForm = new WorkspaceForm(project, workspace);
      this.myForm.addListener(new ChangeListener() {
         public void stateChanged(ChangeEvent e) {
            WorkspaceDialog.this.revalidate();
         }
      });
      this.init();
      this.setTitle(TFSBundle.message("edit.workspace.dialog.title"));
      this.setOKButtonText(TFSBundle.message("create.workspace.dialog.ok.button.text"));
      this.revalidate();
   }

   private void revalidate() {
      String errorMessage = this.getErrorMessage();
      this.setOKActionEnabled(errorMessage == null);
      this.myForm.setErrorMessage(errorMessage);
   }

   private String getErrorMessage() {
      String message = validate(this.myForm.getWorkspaceName());
      if (message == null) {
         message = this.myForm.validateWorkingFolders();
      }

      return message;
   }

   public JComponent getPreferredFocusedComponent() {
      return this.myForm.getPreferredFocusedComponent();
   }

   protected String getDimensionServiceKey() {
      return "TFS.ManageWorkspace";
   }

   protected JComponent createCenterPanel() {
      return this.myForm.getContentPane();
   }

   @Nullable
   private static String validate(String workspaceName) {
      if (StringUtil.isEmptyOrSpaces(workspaceName)) {
         return TFSBundle.message("workspace.name.empty");
      } else {
         return !WorkspaceInfo.isValidName(workspaceName) ? TFSBundle.message("workspace.name.invalid") : null;
      }
   }

   public String getWorkspaceName() {
      return this.myForm.getWorkspaceName();
   }

   @NotNull
   public WorkspaceInfo.Location getWorkspaceLocation() {
      WorkspaceInfo.Location var10000 = this.myForm.getWorkspaceLocation();
      if (var10000 == null) {
         $$$reportNull$$$0(2);
      }

      return var10000;
   }

   public String getWorkspaceComment() {
      return this.myForm.getWorkspaceComment();
   }

   public List<WorkingFolderInfo> getWorkingFolders() {
      return this.myForm.getWorkingFolders();
   }

   protected String getHelpId() {
      return "project.propVCSSupport.VCSs.TFS.manage.connect.createWorkspace";
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
