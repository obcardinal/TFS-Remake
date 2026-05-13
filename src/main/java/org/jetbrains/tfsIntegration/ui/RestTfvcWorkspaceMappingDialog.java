package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import java.util.List;
import javax.swing.JComponent;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.RestTfvcWorkspaceMapping;

public final class RestTfvcWorkspaceMappingDialog extends DialogWrapper {
  private final Project project;
  private final RestTfvcWorkspaceMappingForm form;

  public RestTfvcWorkspaceMappingDialog(@Nullable Project project, List<RestTfvcWorkspaceMapping> mappings) {
    super(project, true);
    this.project = project;
    form = new RestTfvcWorkspaceMappingForm(project, mappings);
    setTitle("REST Check-In Mappings");
    setOKButtonText("Save");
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

  public List<RestTfvcWorkspaceMapping> getMappings() {
    return form.getMappings();
  }

  @Override
  protected String getDimensionServiceKey() {
    return "TFS.RestCheckinMappings";
  }
}
