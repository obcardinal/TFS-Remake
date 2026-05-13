package org.jetbrains.tfsIntegration.actions;

import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.ui.RestCommittedChangesMetadataDialog;

public final class RestCommittedChangesMetadataAction extends DumbAwareAction {
  public RestCommittedChangesMetadataAction() {
    super("TFVC REST Changesets...", "List TFVC changeset metadata through REST", null);
  }

  @Override
  public void actionPerformed(@NotNull AnActionEvent e) {
    Project project = e.getProject();
    if (project == null) {
      return;
    }
    new RestCommittedChangesMetadataDialog(project).show();
  }

  @Override
  public void update(@NotNull AnActionEvent e) {
    e.getPresentation().setEnabled(e.getProject() != null);
  }

  @NotNull
  @Override
  public ActionUpdateThread getActionUpdateThread() {
    return ActionUpdateThread.EDT;
  }
}
