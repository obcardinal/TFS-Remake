package org.jetbrains.tfsIntegration.actions;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.util.Pair;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.FileStatus;
import com.intellij.openapi.vcs.FileStatusManager;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.vcsUtil.VcsUtil;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ExtendedItem;
import java.text.MessageFormat;
import java.util.Arrays;
import java.util.Collection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.TFSBundle;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public abstract class SingleItemAction extends AnAction {
   private static final Collection<FileStatus> ALLOWED_STATUSES;

   public SingleItemAction() {
   }

   protected abstract void execute(@NotNull Project var1, @NotNull WorkspaceInfo var2, @NotNull FilePath var3, @NotNull ExtendedItem var4) throws TfsException;

   protected Collection<FileStatus> getAllowedStatuses() {
      return ALLOWED_STATUSES;
   }

   public void actionPerformed(@NotNull AnActionEvent e) {
      if (e == null) {
         $$$reportNull$$$0(0);
      }

      final Project project = (Project)e.getData(CommonDataKeys.PROJECT);
      final VirtualFile file = VcsUtil.getOneVirtualFile(e);
      final FilePath localPath = TfsFileUtil.getFilePath(file);
      final String actionTitle = StringUtil.trimEnd(e.getPresentation().getText(), "...");
      if (project == null || localPath == null) {
         return;
      }

      new Task.Backgroundable(project, TFSBundle.message("loading.item"), true) {
         private Pair<WorkspaceInfo, ExtendedItem> workspaceAndItem;
         private TfsException error;

         public void run(@NotNull ProgressIndicator indicator) {
            try {
               workspaceAndItem = TfsUtil.getWorkspaceAndExtendedItem(localPath, project, TFSBundle.message("loading.item"));
            } catch (TfsException e) {
               error = e;
            }
         }

         public void onSuccess() {
            ApplicationManager.getApplication().invokeLater(new Runnable() {
               public void run() {
                  handleLoadedItem(project, localPath, actionTitle, workspaceAndItem, error);
               }
            });
         }
      }.queue();

   }

   private void handleLoadedItem(Project project,
                                 FilePath localPath,
                                 String actionTitle,
                                 Pair<WorkspaceInfo, ExtendedItem> workspaceAndItem,
                                 TfsException error) {
      if (project.isDisposed()) {
         return;
      }
      if (error != null) {
         Messages.showErrorDialog(project, error.getMessage(), actionTitle);
         return;
      }
      String itemType;
      String message;
      if (workspaceAndItem == null) {
         itemType = localPath.isDirectory() ? "folder" : "file";
         message = MessageFormat.format("No mapping found for {0} ''{1}''", itemType, localPath.getPresentableUrl());
         Messages.showErrorDialog(project, message, actionTitle);
         return;
      }

      if (workspaceAndItem.second == null) {
         itemType = localPath.isDirectory() ? "Folder" : "File";
         message = MessageFormat.format("{0} ''{1}'' is unversioned", itemType, localPath.getPresentableUrl());
         Messages.showErrorDialog(project, message, actionTitle);
         return;
      }

      try {
         this.execute(project, workspaceAndItem.first, localPath, workspaceAndItem.second);
      } catch (TfsException e) {
         Messages.showErrorDialog(project, e.getMessage(), actionTitle);
      }
   }

   public void update(@NotNull AnActionEvent e) {
      if (e == null) {
         $$$reportNull$$$0(1);
      }

      e.getPresentation().setEnabled(this.isEnabled(e.getProject(), VcsUtil.getOneVirtualFile(e)));
   }

   protected final boolean isEnabled(@Nullable Project project, @Nullable VirtualFile file) {
      return project != null && file != null && this.getAllowedStatuses().contains(FileStatusManager.getInstance(project).getStatus(file));
   }

   static {
      ALLOWED_STATUSES = Arrays.asList(FileStatus.HIJACKED, FileStatus.MODIFIED, FileStatus.NOT_CHANGED, FileStatus.OBSOLETE);
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
