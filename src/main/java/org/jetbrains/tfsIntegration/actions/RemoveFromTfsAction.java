package org.jetbrains.tfsIntegration.actions;

import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.MessageType;
import com.intellij.openapi.vcs.AbstractVcsHelper;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.FileStatus;
import com.intellij.openapi.vcs.FileStatusManager;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.vcsUtil.VcsUtil;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.core.TFSVcs;
import org.jetbrains.tfsIntegration.core.tfs.ItemPath;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkstationHelper;
import org.jetbrains.tfsIntegration.core.tfs.operations.ScheduleForDeletion;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class RemoveFromTfsAction extends AnAction implements DumbAware {
  public void actionPerformed(@NotNull AnActionEvent event) {
    if (event == null) {
      $$$reportNull$$$0(0);
    }

    Project project = event.getRequiredData(CommonDataKeys.PROJECT);
    VirtualFile[] files = VcsUtil.getVirtualFiles(event);
    if (!areVersionedFiles(project, files)) {
      return;
    }
    final List<VcsException> errors = new ArrayList<VcsException>();
    final int[] scheduled = new int[] {0};
    ProgressManager.getInstance().runProcessWithProgressSynchronously(new Runnable() {
      public void run() {
        try {
          List<FilePath> orphans =
              WorkstationHelper.processByWorkspacesWithExplicitMappings(TfsFileUtil.getFilePaths(files), false, project, new WorkstationHelper.VoidProcessDelegate() {
                public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) {
                  if (!workspace.isLocal()) {
                    for (ItemPath path : paths) {
                      errors.add(new VcsException(
                          "Remove from TFS (keep local) is available only for TFVC local workspaces in the standalone runtime: "
                              + path.getLocalPath().getPresentableUrl()));
                    }
                    return;
                  }
                  Collection<VcsException> schedulingErrors = ScheduleForDeletion.execute(project, workspace, paths);
                  errors.addAll(schedulingErrors);
                  scheduled[0] += Math.max(0, paths.size() - schedulingErrors.size());
                }
              });
          for (FilePath orphan : orphans) {
            errors.add(new VcsException("Team Foundation Server mapping not found for: " + orphan.getPresentableUrl()));
          }
        } catch (TfsException e) {
          errors.add(new VcsException(e));
        }
      }
    }, "Removing files from TFS...", false, project);

    if (!errors.isEmpty()) {
      AbstractVcsHelper.getInstance(project).showErrors(errors, "TFS");
    } else if (scheduled[0] > 0) {
      TfsUtil.showBalloon(project, MessageType.INFO,
          scheduled[0] == 1 ? "File marked as unversioned for TFS." : scheduled[0] + " files marked as unversioned for TFS.");
    }
  }

  public void update(@NotNull AnActionEvent event) {
    if (event == null) {
      $$$reportNull$$$0(1);
    }

    Project project = event.getProject();
    VirtualFile[] files = VcsUtil.getVirtualFiles(event);
    event.getPresentation().setEnabled(project != null && files.length > 0 && areVersionedFiles(project, files));
  }

  private static boolean areVersionedFiles(@NotNull Project project, @NotNull VirtualFile[] files) {
    if (project == null) {
      $$$reportNull$$$0(2);
    }

    if (files == null) {
      $$$reportNull$$$0(3);
    }

    FileStatusManager fileStatusManager = FileStatusManager.getInstance(project);
    for (VirtualFile file : files) {
      if (file == null || file.isDirectory()) {
        return false;
      }
      if (!TFSVcs.isUnderTFS(TfsFileUtil.getFilePath(file), project)) {
        return false;
      }
      FileStatus status = fileStatusManager.getStatus(file);
      if (status != FileStatus.NOT_CHANGED
          && status != FileStatus.MODIFIED
          && status != FileStatus.ADDED
          && status != FileStatus.HIJACKED
          && status != FileStatus.OBSOLETE) {
        return false;
      }
    }
    return true;
  }

  private static void $$$reportNull$$$0(int index) {
    throw new IllegalArgumentException("Argument for parameter must not be null");
  }
}
