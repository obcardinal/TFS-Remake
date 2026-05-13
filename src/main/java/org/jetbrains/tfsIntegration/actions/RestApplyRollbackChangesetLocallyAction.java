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
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsDataKeys;
import com.intellij.openapi.vcs.changes.ChangeList;
import com.intellij.vcsUtil.VcsUtil;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.RestTfvcLocalRollbackApplyResult;
import org.jetbrains.tfsIntegration.core.RestTfvcLocalRollbackApplyService;
import org.jetbrains.tfsIntegration.core.RestTfvcWorkspaceMapping;
import org.jetbrains.tfsIntegration.core.RestTfvcWorkspaceMappingStore;
import org.jetbrains.tfsIntegration.core.TFSChangeList;
import org.jetbrains.tfsIntegration.core.TFSProjectConfiguration;
import org.jetbrains.tfsIntegration.core.TfsPostUpdateRefresh;
import org.jetbrains.tfsIntegration.core.tfs.modern.PluginTfvcClientFactory;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;

public final class RestApplyRollbackChangesetLocallyAction extends DumbAwareAction {
  public RestApplyRollbackChangesetLocallyAction() {
    super("Rollback Locally TFVC Changeset via REST...",
        "Apply inverse file changes from the selected TFVC changeset to local files without creating a changeset",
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
    TFSChangeList selected = getSelectedTfsChangeList(event);
    if (project == null || selected == null) {
      return;
    }

    final int changesetId = selected.getRestDetailsChangesetId();
    final URI serverUri = selected.getRestDetailsServerUri();
    final String clientPath = selected.getRestDetailsClientPath();
    if (changesetId <= 0 || serverUri == null || clientPath == null) {
      return;
    }

    int answer = Messages.showYesNoDialog(
        project,
        "Rollback TFVC changeset " + changesetId + " locally via REST?\n\n"
            + "This will modify local files only. It will not create a server changeset. "
            + "It requires explicit REST check-in mappings and refuses stale or unsupported paths.",
        "Rollback Locally TFVC Changeset",
        "Rollback Locally",
        "Cancel",
        Messages.getWarningIcon());
    if (answer != Messages.YES) {
      return;
    }

    ProgressManager.getInstance().run(new Task.Backgroundable(project, "Applying TFVC rollback locally " + changesetId, false) {
      @Override
      public void run(@NotNull ProgressIndicator indicator) {
        indicator.setIndeterminate(true);
        indicator.setText("Preparing local TFVC REST rollback for changeset " + changesetId);
        TfvcClient client = new PluginTfvcClientFactory(serverUri).clientForPath(clientPath);
        final RestTfvcLocalRollbackApplyResult result;
        if (client == null) {
          result = RestTfvcLocalRollbackApplyResult.unsupported(
              changesetId,
              "TFVC local rollback apply is unavailable because no REST-capable client is configured.",
              "No TFVC REST client for " + clientPath + ".");
        } else {
          result = new RestTfvcLocalRollbackApplyService(client, loadMappings(project), serverUri).apply(changesetId);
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

  private static List<RestTfvcWorkspaceMapping> loadMappings(Project project) {
    TFSProjectConfiguration configuration = TFSProjectConfiguration.getInstance(project);
    if (configuration == null || configuration.getState() == null) {
      return new ArrayList<RestTfvcWorkspaceMapping>();
    }
    return RestTfvcWorkspaceMappingStore.load(configuration.getState());
  }

  private static void showResult(Project project, RestTfvcLocalRollbackApplyResult result) {
    if (result.isSuccess()) {
      refresh(project, result.getLocalPaths());
      Messages.showInfoMessage(
          project,
          result.getMessage() + "\n\n"
              + "No server changeset was created. Review Local Changes before check-in.",
          "TFVC Rollback Applied Locally");
      return;
    }
    String message = result.getMessage();
    if (result.getDiagnostic() != null && !result.getDiagnostic().isEmpty()
        && !result.getDiagnostic().equals(message)) {
      message += "\n\nDetails: " + result.getDiagnostic();
    }
    Messages.showErrorDialog(project, message, "TFVC Local Rollback Refused");
  }

  private static void refresh(Project project, List<Path> paths) {
    List<FilePath> filePaths = new ArrayList<FilePath>();
    for (Path path : paths) {
      if (path != null) {
        filePaths.add(VcsUtil.getFilePath(path.toFile(), false));
      }
    }
    TfsPostUpdateRefresh.scheduleLocalChangeFiles(project, filePaths);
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
