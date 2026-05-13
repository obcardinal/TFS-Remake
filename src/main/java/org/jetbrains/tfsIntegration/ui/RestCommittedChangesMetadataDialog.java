package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import javax.swing.Action;
import javax.swing.JComponent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class RestCommittedChangesMetadataDialog extends DialogWrapper {
  private final Project project;
  private RestCommittedChangesMetadataForm form;

  public RestCommittedChangesMetadataDialog(Project project) {
    super(project, true);
    this.project = project;
    setTitle("TFVC REST Changesets");
    setOKButtonText("Close");
    setResizable(true);
    init();
  }

  @NotNull
  @Override
  protected Action[] createActions() {
    return new Action[]{getOKAction()};
  }

  @Nullable
  @Override
  protected JComponent createCenterPanel() {
    form = new RestCommittedChangesMetadataForm(project);
    return form.getContentPane();
  }

  @Override
  protected String getDimensionServiceKey() {
    return "TFS.RestCommittedChangesMetadata";
  }
}
