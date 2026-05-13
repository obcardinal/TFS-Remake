package org.jetbrains.tfsIntegration.actions;

import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.Presentation;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.vcs.VcsDataKeys;
import com.intellij.openapi.vcs.changes.ChangeList;
import java.net.URI;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.TFSChangeList;
import org.jetbrains.tfsIntegration.core.tfs.LegacySoapTfvcChangesetCommentUpdateService;
import org.jetbrains.tfsIntegration.core.tfs.modern.PluginTfvcClientFactory;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcChangesetCommentUpdateResult;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcChangesetCommentUpdateService;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.ui.RestChangesetCommentEditDialog;

public final class RestEditChangesetCommentAction extends DumbAwareAction {
  public RestEditChangesetCommentAction() {
    super("Edit TFVC Changeset Comment...",
        "Update only the selected TFVC changeset comment metadata; the changeset number is immutable",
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
    final Project project = event.getProject();
    final TFSChangeList selected = getSelectedTfsChangeList(event);
    if (project == null || selected == null) {
      return;
    }

    final int changesetId = selected.getRestDetailsChangesetId();
    final URI serverUri = selected.getRestDetailsServerUri();
    final String clientPath = selected.getRestDetailsClientPath();
    if (changesetId <= 0 || serverUri == null || clientPath == null) {
      return;
    }

    RestChangesetCommentEditDialog dialog =
        new RestChangesetCommentEditDialog(project, changesetId, selected.getComment());
    if (!dialog.showAndGet()) {
      return;
    }

    final String newComment = dialog.getComment();
    if (newComment.equals(selected.getComment())) {
      Messages.showInfoMessage(project, "Changeset comment was not changed.", "TFVC Changeset Comment");
      return;
    }

    ProgressManager.getInstance().run(new Task.Backgroundable(project, "Updating TFVC changeset comment " + changesetId, false) {
      @Override
      public void run(@NotNull ProgressIndicator indicator) {
	        indicator.setIndeterminate(true);
	        indicator.setText("Updating TFVC changeset comment through REST");
	        boolean legacySoapFallbackAllowed =
	            LegacySoapTfvcChangesetCommentUpdateService.canUseLegacySoapFallback(serverUri);
	        TfvcClient client = new PluginTfvcClientFactory(serverUri).clientForPath(clientPath);
	        RestTfvcChangesetCommentUpdateResult result;
	        if (client == null) {
	          if (legacySoapFallbackAllowed) {
	            indicator.setText("Updating TFVC changeset comment through legacy SOAP metadata update");
	            result = new LegacySoapTfvcChangesetCommentUpdateService(serverUri)
	                .updateComment(project, changesetId, newComment);
	          } else {
	            result = entraRestOnlyRefusal(changesetId, "TFVC REST client is unavailable.");
	          }
	        } else {
	          result = new RestTfvcChangesetCommentUpdateService(client).updateComment(changesetId, newComment);
	          if (result.getKind() == RestTfvcChangesetCommentUpdateResult.Kind.UNSUPPORTED) {
	            if (legacySoapFallbackAllowed) {
	              indicator.setText("Updating TFVC changeset comment through legacy SOAP metadata update");
	              result = new LegacySoapTfvcChangesetCommentUpdateService(serverUri)
	                  .updateComment(project, changesetId, newComment);
	            } else {
	              result = entraRestOnlyRefusal(changesetId, result.getDiagnostic());
	            }
	          }
	        }
        final RestTfvcChangesetCommentUpdateResult finalResult = result;
        ApplicationManager.getApplication().invokeLater(new Runnable() {
          @Override
          public void run() {
            showResult(project, selected, finalResult);
          }
        });
      }
    });
  }

	  private static void showResult(Project project, TFSChangeList selected, RestTfvcChangesetCommentUpdateResult result) {
    if (result.isSuccess()) {
      selected.setDescription(result.getUpdatedComment());
      Messages.showInfoMessage(project, result.getMessage(), "TFVC Changeset Comment Updated");
      return;
    }
    String message = result.getMessage();
    if (result.getDiagnostic() != null && !result.getDiagnostic().isEmpty()
        && !result.getDiagnostic().equals(message)) {
      message += "\n\nDetails: " + result.getDiagnostic();
    }
    Messages.showErrorDialog(project, message, "TFVC Changeset Comment Update Refused");
	  }

  private static RestTfvcChangesetCommentUpdateResult entraRestOnlyRefusal(int changesetId, String diagnostic) {
    return RestTfvcChangesetCommentUpdateResult.unsupported(
        changesetId,
        "TFVC changeset comment update could not continue because Microsoft Entra authentication is REST-only and legacy SOAP fallback is disabled.",
        diagnostic);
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
