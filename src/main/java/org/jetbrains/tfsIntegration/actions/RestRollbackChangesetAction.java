package org.jetbrains.tfsIntegration.actions;

import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.Presentation;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.vcs.VcsDataKeys;
import com.intellij.openapi.vcs.changes.ChangeList;
import java.net.URI;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.TFSChangeList;
import org.jetbrains.tfsIntegration.core.tfs.modern.PluginTfvcClientFactory;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcChangesetRollbackResult;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcChangesetRollbackService;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;

public final class RestRollbackChangesetAction extends DumbAwareAction {
  public RestRollbackChangesetAction() {
    super("Rollback TFVC Changeset via REST...",
        "Create a new TFVC changeset that safely inverts the selected changeset through REST",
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
        && selected.getRestDetailsChangesetId() > 0
        && selected.getRestDetailsServerUri() != null
        && selected.getRestDetailsClientPath() != null);
  }

  @Override
  public void actionPerformed(@NotNull AnActionEvent event) {
    Project project = event.getProject();
    TFSChangeList selected = getSelectedTfsChangeList(event);
    if (project == null || selected == null) {
      return;
    }

    int changesetId = selected.getRestDetailsChangesetId();
    URI serverUri = selected.getRestDetailsServerUri();
    String clientPath = selected.getRestDetailsClientPath();
    if (changesetId <= 0 || serverUri == null || clientPath == null) {
      return;
    }

    int answer = Messages.showYesNoDialog(
        project,
        "Create a new TFVC changeset that rolls back changeset " + changesetId + " via REST?\n\n"
            + "This is a server mutation. It will be refused if the changeset is not safe to invert.",
        "Rollback TFVC Changeset",
        "Rollback",
        "Cancel",
        Messages.getWarningIcon());
    if (answer != Messages.YES) {
      return;
    }

    ProgressManager.getInstance().run(new Task.Backgroundable(project, "Rolling back TFVC changeset " + changesetId, false) {
      @Override
      public void run(@NotNull ProgressIndicator indicator) {
        indicator.setIndeterminate(true);
        indicator.setText("Preparing TFVC REST rollback for changeset " + changesetId);
        TfvcClient client = new PluginTfvcClientFactory(serverUri).clientForPath(clientPath);
        final RestTfvcChangesetRollbackResult result;
        if (client == null) {
          result = RestTfvcChangesetRollbackResult.unsupported(
              changesetId,
              "TFVC REST rollback is unavailable because no REST-capable client is configured.",
              "No TFVC REST client for " + clientPath + ".");
        } else {
          result = new RestTfvcChangesetRollbackService(client).rollback(changesetId, null);
        }
        ApplicationManager.getApplication().invokeLater(new Runnable() {
          @Override
          public void run() {
            showResult(project, result);
          }
        });
      }
    });
  }

  private static void showResult(Project project, RestTfvcChangesetRollbackResult result) {
    if (result.isSuccess()) {
      Messages.showInfoMessage(
          project,
          result.getMessage() + "\n\n"
              + "Changed file rows inverted: " + result.getChangeCount() + ".\n"
              + "Refresh / Get Latest may be needed before local workspace state matches the server.",
          "TFVC REST Rollback Created");
      return;
    }
    String message = result.getMessage();
    if (result.getDiagnostic() != null && !result.getDiagnostic().isEmpty()
        && !result.getDiagnostic().equals(message)) {
      message += "\n\nDetails: " + result.getDiagnostic();
    }
    Messages.showErrorDialog(project, message, "TFVC REST Rollback Refused");
  }

  @Nullable
  private static TFSChangeList getSelectedTfsChangeList(@NotNull AnActionEvent event) {
    ChangeList[] selectedLists = event.getData(VcsDataKeys.CHANGE_LISTS);
    if (selectedLists == null || selectedLists.length != 1) {
      return null;
    }
    return selectedLists[0] instanceof TFSChangeList ? (TFSChangeList) selectedLists[0] : null;
  }
}
