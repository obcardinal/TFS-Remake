package org.jetbrains.tfsIntegration.actions;

import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.Presentation;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.VcsDataKeys;
import com.intellij.openapi.vcs.history.VcsFileRevision;
import java.net.URI;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.TFSFileRevision;
import org.jetbrains.tfsIntegration.ui.RestChangesetDetailsDialog;

public final class RestFileHistoryChangesetDetailsAction extends DumbAwareAction {
  public RestFileHistoryChangesetDetailsAction() {
    super("TFVC REST Changeset Details...",
        "Show selected TFVC file-history row metadata and changed paths through REST",
        null);
  }

  @NotNull
  @Override
  public ActionUpdateThread getActionUpdateThread() {
    return ActionUpdateThread.EDT;
  }

  @Override
  public void update(@NotNull AnActionEvent event) {
    Presentation presentation = event.getPresentation();
    TFSFileRevision selected = getSelectedRevision(event);
    presentation.setEnabledAndVisible(event.getProject() != null
        && selected != null
        && selected.getRestDetailsChangesetId() > 0
        && selected.getRestDetailsServerPath() != null
        && !selected.getRestDetailsServerPath().trim().isEmpty());
  }

  @Override
  public void actionPerformed(@NotNull AnActionEvent event) {
    Project project = event.getProject();
    TFSFileRevision selected = getSelectedRevision(event);
    if (project == null || selected == null || selected.getRestDetailsChangesetId() <= 0) {
      return;
    }

    URI serverUri = selected.getRestDetailsServerUri();
    String serverPath = selected.getRestDetailsServerPath();
    if (serverPath == null || serverPath.trim().isEmpty()) {
      return;
    }

    new RestChangesetDetailsDialog(project, serverUri, serverPath, selected.getRestDetailsChangesetId()).show();
  }

  @Nullable
  private static TFSFileRevision getSelectedRevision(@NotNull AnActionEvent event) {
    VcsFileRevision revision = event.getData(VcsDataKeys.VCS_FILE_REVISION);
    if (revision instanceof TFSFileRevision) {
      return (TFSFileRevision) revision;
    }

    VcsFileRevision[] revisions = event.getData(VcsDataKeys.VCS_FILE_REVISIONS);
    if (revisions == null || revisions.length != 1 || !(revisions[0] instanceof TFSFileRevision)) {
      return null;
    }
    return (TFSFileRevision) revisions[0];
  }
}
