package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.Messages;
import java.text.MessageFormat;
import javax.swing.JComponent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class MergeNameDialog extends DialogWrapper {
   private MergeNameForm myMergeNameForm;
   private final WorkspaceInfo myWorkspace;
   private final String myLocalName;
   private final String myServerName;
   private final Project myProject;

   public MergeNameDialog(WorkspaceInfo workspace, String yourName, String theirsName, Project project) {
      super(project, false);
      this.myWorkspace = workspace;
      this.myLocalName = yourName;
      this.myServerName = theirsName;
      this.myProject = project;
      this.setTitle("Resolve Conflicting Names");
      this.setResizable(true);
      this.init();
   }

   @Nullable
   protected JComponent createCenterPanel() {
      this.myMergeNameForm = new MergeNameForm(this.myLocalName, this.myServerName);
      this.myMergeNameForm.addListener(new MergeNameForm.Listener() {
         public void selectedPathChanged() {
            String errorMessage = MergeNameDialog.this.validate(MergeNameDialog.this.myMergeNameForm.getSelectedPath());
            MergeNameDialog.this.myMergeNameForm.setErrorText(errorMessage);
            MergeNameDialog.this.setOKActionEnabled(errorMessage == null);
         }
      });
      return this.myMergeNameForm.getPanel();
   }

   @NotNull
   public String getSelectedPath() {
      String var10000 = this.myMergeNameForm.getSelectedPath();
      if (var10000 == null) {
         $$$reportNull$$$0(0);
      }

      return var10000;
   }

   @Nullable
   private String validate(String path) {
      if (path != null && path.length() != 0) {
         try {
            if (!this.myWorkspace.hasLocalPathForServerPath(path, this.myProject)) {
               return MessageFormat.format("No mapping found for ''{0}'' in workspace ''{1}''", path, this.myWorkspace.getName());
            }
         } catch (TfsException var3) {
            Messages.showErrorDialog(var3.getMessage(), "Merge");
            this.close(1);
         }

         return null;
      } else {
         return "Path is empty";
      }
   }

   protected String getDimensionServiceKey() {
      return "TFS.MergeName";
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
