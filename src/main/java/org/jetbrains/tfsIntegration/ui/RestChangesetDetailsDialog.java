package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import java.net.URI;
import javax.swing.JComponent;
import org.jetbrains.annotations.Nullable;

public final class RestChangesetDetailsDialog extends DialogWrapper {
  private final URI serverUri;
  private final String clientPath;
  private final int changesetId;
  private RestChangesetDetailsForm form;

  public RestChangesetDetailsDialog(Project project, URI serverUri, String clientPath, int changesetId) {
    super(project, true);
    this.serverUri = serverUri;
    this.clientPath = clientPath;
    this.changesetId = changesetId;
    setTitle("Changeset Details");
    setResizable(true);
    init();
  }

  @Nullable
  @Override
  protected JComponent createCenterPanel() {
    form = new RestChangesetDetailsForm(serverUri, clientPath, changesetId);
    return form.getContentPane();
  }

  @Override
  protected String getDimensionServiceKey() {
    return "TFS.RestChangesetDetails";
  }
}
