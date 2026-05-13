package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import java.util.List;
import javax.swing.JComponent;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.RestTfvcWorkspaceMapping;

public final class RestTfsServerManagerDialog extends DialogWrapper {
  private final Project project;
  private final RestTfsServerManagerForm form;

  public RestTfsServerManagerDialog(@Nullable Project project) {
    this(project, null);
  }

  public RestTfsServerManagerDialog(@Nullable Project project, @Nullable List<RestTfvcWorkspaceMapping> mappings) {
    super(project, true);
    this.project = project;
    form = new RestTfsServerManagerForm(project, mappings);
    setTitle("Manage TFS Servers and Workspaces");
    setOKButtonText("Close");
    setResizable(true);
    init();
  }

  @Nullable
  @Override
  protected JComponent createCenterPanel() {
    return form.getContentPane();
  }

  @Override
  protected void doOKAction() {
    RestTfvcWorkspaceMappingValidationResult result = form.validateMappings();
      if (result.isValid()) {
        super.doOKAction();
      } else if (result.isRecoverableDuplicateState() && form.repairDuplicateActiveMappings()) {
        super.doOKAction();
      } else {
        com.intellij.openapi.ui.Messages.showErrorDialog(project, result.getMessage(), "REST Check-In Mappings");
      }
  }

  public List<RestTfvcWorkspaceMapping> getWorkspaceMappings() {
    return form.getWorkspaceMappings();
  }
}
