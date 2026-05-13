package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.openapi.options.Configurable;
import com.intellij.openapi.options.ConfigurationException;
import com.intellij.openapi.project.Project;
import java.util.Map;
import javax.swing.JComponent;
import org.jetbrains.annotations.Nls;
import org.jetbrains.tfsIntegration.core.TFSProjectConfiguration;
import org.jetbrains.tfsIntegration.ui.UpdateSettingsForm;

public class UpdateConfigurable implements Configurable {
  private final Project myProject;
  private final Map<WorkspaceInfo, UpdateSettingsForm.WorkspaceSettings> myWorkspaceSettings;
  private UpdateSettingsForm myUpdateSettingsForm;

  public UpdateConfigurable(
      Project project, Map<WorkspaceInfo, UpdateSettingsForm.WorkspaceSettings> workspaceSettings) {
    myProject = project;
    myWorkspaceSettings = workspaceSettings;
  }

  @Override
  public void apply() throws ConfigurationException {
    myUpdateSettingsForm.apply(TFSProjectConfiguration.getInstance(myProject));
  }

  @Override
  public void reset() {
    myUpdateSettingsForm.reset(TFSProjectConfiguration.getInstance(myProject));
  }

  @Nls
  @Override
  public String getDisplayName() {
    return "Update Project";
  }

  @Override
  public JComponent createComponent() {
    myUpdateSettingsForm = new UpdateSettingsForm(myProject, getDisplayName(), myWorkspaceSettings);
    return myUpdateSettingsForm.getPanel();
  }

  @Override
  public boolean isModified() {
    return false;
  }

  @Override
  public void disposeUIResources() {
    myUpdateSettingsForm = null;
  }
}
