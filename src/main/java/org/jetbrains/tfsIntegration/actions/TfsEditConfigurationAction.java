package org.jetbrains.tfsIntegration.actions;

import com.intellij.openapi.actionSystem.ActionPlaces;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.Presentation;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.ui.TfsWorkspaceManagerUi;

public class TfsEditConfigurationAction extends DumbAwareAction {
  private static final Logger LOG = Logger.getInstance(TfsEditConfigurationAction.class);

  @Override
  public void update(@NotNull AnActionEvent event) {
    Project project = event.getProject();
    Presentation presentation = event.getPresentation();
    if (ActionPlaces.isPopupPlace(event.getPlace())) {
      presentation.setVisible(project != null);
    } else {
      presentation.setEnabled(project != null);
    }
  }

  @Override
  public void actionPerformed(@NotNull AnActionEvent event) {
    LOG.debug("TFS manage workspaces action invoked: source=vcs-action");
    TfsWorkspaceManagerUi.open(event.getProject(), "vcs-action");
  }
}
