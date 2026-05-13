package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import java.net.URI;
import javax.swing.JComponent;
import org.jetbrains.annotations.Nullable;

public final class RestSelectChangesetDialog extends DialogWrapper {
  private final Project project;
  private final URI serverUri;
  private final String clientPath;
  private final String itemPath;
  private final boolean recursive;
  private RestSelectChangesetForm form;

  public RestSelectChangesetDialog(Project project,
                                   URI serverUri,
                                   String clientPath,
                                   String itemPath,
                                   boolean recursive) {
    super(project, true);
    this.project = project;
    this.serverUri = serverUri;
    this.clientPath = clientPath;
    this.itemPath = itemPath;
    this.recursive = recursive;
    setTitle("Find Changeset");
    setOKButtonText("Choose");
    setResizable(true);
    init();
    updateButtons();
  }

  @Nullable
  @Override
  protected JComponent createCenterPanel() {
    form = new RestSelectChangesetForm(this, project, serverUri, clientPath, itemPath, recursive);
    form.addListener(new RestSelectChangesetForm.Listener() {
      @Override
      public void selectionChanged() {
        updateButtons();
      }
    });
    return form.getContentPane();
  }

  @Nullable
  public Integer getChangeset() {
    return form == null || !form.isChangesetSelected() ? null : Integer.valueOf(form.getChangeset().getChangesetId());
  }

  @Override
  protected String getDimensionServiceKey() {
    return "TFS.RestSelectChangeset";
  }

  private void updateButtons() {
    setOKActionEnabled(form != null && form.isChangesetSelected());
  }
}
