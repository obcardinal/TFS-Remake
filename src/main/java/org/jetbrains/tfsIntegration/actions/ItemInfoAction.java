package org.jetbrains.tfsIntegration.actions;

import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.FileStatus;
import com.intellij.openapi.vcs.FileStatusManager;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.vcsUtil.VcsUtil;
import java.text.MessageFormat;
import java.util.Arrays;
import java.util.Collection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.ui.ItemInfoDialog;
import org.jetbrains.tfsIntegration.ui.RestItemInfoResult;

public class ItemInfoAction extends AnAction implements DumbAware {
   private static final Collection<FileStatus> ALLOWED_STATUSES =
       Arrays.asList(FileStatus.HIJACKED, FileStatus.MODIFIED, FileStatus.NOT_CHANGED, FileStatus.OBSOLETE, FileStatus.ADDED);

   public void actionPerformed(@NotNull AnActionEvent e) {
      if (e == null) {
         $$$reportNull$$$0(0);
      }

      Project project = (Project)e.getData(CommonDataKeys.PROJECT);
      VirtualFile file = VcsUtil.getOneVirtualFile(e);
      if (project == null || file == null) {
         return;
      }

      FilePath localPath = TfsFileUtil.getFilePath(file);
      String actionTitle = StringUtil.trimEnd(e.getPresentation().getText(), "...");
      ItemInfoDialog dialog = new ItemInfoDialog(project,
          RestItemInfoResult.serverPathUnavailable(localPath.getPresentableUrl()),
          actionTitle == null || actionTitle.length() == 0 ? getActionTitle(localPath.isDirectory()) : actionTitle);
      dialog.show();
   }

   public void update(@NotNull AnActionEvent e) {
      if (e == null) {
         $$$reportNull$$$0(1);
      }

      e.getPresentation().setEnabled(this.isEnabled(e.getProject(), VcsUtil.getOneVirtualFile(e)));
   }

   private boolean isEnabled(@Nullable Project project, @Nullable VirtualFile file) {
      return project != null && file != null && ALLOWED_STATUSES.contains(FileStatusManager.getInstance(project).getStatus(file));
   }

   private static String getActionTitle(boolean isDirectory) {
      return MessageFormat.format("{0} Information", isDirectory ? "Folder" : "File");
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for parameter must not be null");
   }
}
