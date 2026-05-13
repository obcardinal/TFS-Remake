package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import java.net.URI;
import javax.swing.JComponent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class RestSelectLabelDialog extends DialogWrapper {
  private final Project project;
  private final URI serverUri;
  private final String clientPath;
  private RestSelectLabelForm form;

  public RestSelectLabelDialog(Project project, URI serverUri, String clientPath) {
    super(project, true);
    this.project = project;
    this.serverUri = serverUri;
    this.clientPath = clientPath;
    setTitle("Choose Label");
    setOKButtonText("Choose");
    init();
    updateButtons();
  }

  @Nullable
  @Override
  protected JComponent createCenterPanel() {
    form = new RestSelectLabelForm(this, project, serverUri, clientPath, "$/");
    form.addListener(new RestSelectLabelForm.Listener() {
      @Override
      public void selectionChanged() {
        updateButtons();
      }
    });
    return form.getContentPane();
  }

  @NotNull
  public String getLabelString() {
    if (form == null) {
      throw new IllegalStateException("Label form is not initialized");
    }
    String value = form.getLabel().getVersionSpecString();
    if (value == null) {
      throw new IllegalArgumentException("Argument for @NotNull parameter must not be null");
    }
    return value;
  }

  @Override
  protected String getDimensionServiceKey() {
    return "TFS.RestSelectLabel";
  }

  private void updateButtons() {
    setOKActionEnabled(form != null && form.isLabelSelected());
  }
}
