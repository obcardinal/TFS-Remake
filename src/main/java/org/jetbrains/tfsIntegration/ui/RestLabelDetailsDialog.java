package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import java.net.URI;
import javax.swing.JComponent;
import org.jetbrains.annotations.Nullable;

public final class RestLabelDetailsDialog extends DialogWrapper {
  private final URI serverUri;
  private final String clientPath;
  private final TfvcLabelUiModel label;
  private RestLabelDetailsForm form;

  public RestLabelDetailsDialog(Project project, URI serverUri, String clientPath, TfvcLabelUiModel label) {
    super(project, true);
    this.serverUri = serverUri;
    this.clientPath = clientPath;
    this.label = label;
    setTitle("TFVC REST Label Details");
    init();
  }

  @Nullable
  @Override
  protected JComponent createCenterPanel() {
    form = new RestLabelDetailsForm(serverUri, clientPath, label);
    return form.getContentPane();
  }

  @Override
  protected String getDimensionServiceKey() {
    return "TFS.RestLabelDetails";
  }
}
