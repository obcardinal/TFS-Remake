package org.jetbrains.tfsIntegration.actions;

import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.Presentation;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.VcsDataKeys;
import com.intellij.openapi.vcs.changes.ChangeList;
import java.net.URI;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.TFSChangeList;
import org.jetbrains.tfsIntegration.ui.RestChangesetDetailsDialog;

public final class RestCommittedChangesetDetailsAction extends DumbAwareAction {
  public RestCommittedChangesetDetailsAction() {
    super("TFVC REST Changeset Details...",
        "Show selected TFVC changeset metadata and changed paths through REST",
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
    TFSChangeList selected = getSelectedTfsChangeList(event);
    presentation.setEnabledAndVisible(event.getProject() != null
        && selected != null
        && selected.getRestDetailsChangesetId() > 0);
  }

  @Override
  public void actionPerformed(@NotNull AnActionEvent event) {
    Project project = event.getProject();
    TFSChangeList selected = getSelectedTfsChangeList(event);
    if (project == null || selected == null || selected.getRestDetailsChangesetId() <= 0) {
      return;
    }

    URI serverUri = selected.getRestDetailsServerUri();
    String clientPath = selected.getRestDetailsClientPath();
    new RestChangesetDetailsDialog(project, serverUri, clientPath, selected.getRestDetailsChangesetId()).show();
  }

  @Nullable
  private static TFSChangeList getSelectedTfsChangeList(@NotNull AnActionEvent event) {
    ChangeList[] selectedLists = event.getData(VcsDataKeys.CHANGE_LISTS);
    if (selectedLists == null || selectedLists.length != 1) {
      return null;
    }
    return selectedLists[0] instanceof TFSChangeList ? (TFSChangeList)selectedLists[0] : null;
  }
}
