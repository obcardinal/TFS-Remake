package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.history.VcsDependentHistoryComponents;
import com.intellij.openapi.vcs.history.VcsFileRevision;
import com.intellij.util.Consumer;
import com.intellij.util.ui.ColumnInfo;
import org.jetbrains.tfsIntegration.core.TFSFileRevision;

public final class RestFileHistoryUiCustomization {
  private final RestFileHistoryChangesPanel changesPanel;

  public RestFileHistoryUiCustomization(Project project) {
    this.changesPanel = new RestFileHistoryChangesPanel(project);
  }

  public VcsDependentHistoryComponents createComponents() {
    return new VcsDependentHistoryComponents(
        ColumnInfo.EMPTY_ARRAY,
        new Consumer<VcsFileRevision>() {
          @Override
          public void consume(VcsFileRevision revision) {
            changesPanel.setSelectedRevision(revision instanceof TFSFileRevision ? (TFSFileRevision) revision : null);
          }
        },
        changesPanel.getContentPane());
  }
}
