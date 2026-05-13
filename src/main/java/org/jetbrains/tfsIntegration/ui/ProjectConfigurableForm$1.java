package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.diagnostic.Logger;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

final class ProjectConfigurableForm$1 implements ActionListener {
  private static final Logger LOG = Logger.getInstance(ProjectConfigurableForm$1.class);

  private final ProjectConfigurableForm form;

  ProjectConfigurableForm$1(ProjectConfigurableForm form) {
    this.form = form;
  }

  @Override
  public void actionPerformed(ActionEvent event) {
    LOG.debug("TFS settings Manage button clicked: source=project-configurable");
    TfsWorkspaceManagerUi.open(form, "project-configurable-manage-button");
  }
}
