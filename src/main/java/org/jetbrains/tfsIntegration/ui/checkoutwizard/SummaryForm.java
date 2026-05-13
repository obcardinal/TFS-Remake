package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import java.awt.Dimension;
import java.awt.Insets;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;

public class SummaryForm {
  private JLabel myServerLabel;
  private JLabel myWorkspaceLabel;
  private JLabel mySourceLabel;
  private JLabel myDestinationLabel;
  private JPanel myContentPanel;
  private JLabel myWorkspaceTypeLabel;

  public SummaryForm() {
    $$$setupUI$$$();
  }

  public void setServer(ServerInfo server) {
    myServerLabel.setText(server.getPresentableUri());
  }

  public void setServerText(@NotNull String serverText) {
    if (serverText == null) {
      throw new IllegalArgumentException(
          "Argument for @NotNull parameter 'serverText' of "
              + "org/jetbrains/tfsIntegration/ui/checkoutwizard/SummaryForm.setServerText must not be null");
    }
    myServerLabel.setText(serverText);
  }

  public void setWorkspace(WorkspaceInfo workspace) {
    myWorkspaceLabel.setText(workspace.getName());
    myWorkspaceTypeLabel.setText("Existing workspace to be used:");
  }

  public void setNewWorkspaceName(String newWorkspaceName) {
    myWorkspaceLabel.setText(newWorkspaceName);
    myWorkspaceTypeLabel.setText("Workspace to be created:");
  }

  public void setWorkspaceText(@NotNull String workspaceText, @NotNull String workspaceTypeText) {
    if (workspaceText == null || workspaceTypeText == null) {
      throw new IllegalArgumentException(
          "Arguments for SummaryForm.setWorkspaceText must not be null");
    }
    myWorkspaceLabel.setText(workspaceText);
    myWorkspaceTypeLabel.setText(workspaceTypeText);
  }

  public void setServerPath(String path) {
    mySourceLabel.setText(path);
  }

  public void setLocalPath(@NotNull String path) {
    if (path == null) {
      throw new IllegalArgumentException(
          "Argument for @NotNull parameter 'path' of "
              + "org/jetbrains/tfsIntegration/ui/checkoutwizard/SummaryForm.setLocalPath must not be null");
    }
    myDestinationLabel.setText(path);
  }

  public JPanel getContentPanel() {
    return myContentPanel;
  }

  private void $$$setupUI$$$() {
    myContentPanel = new JPanel();
    myContentPanel.setLayout(
        new GridLayoutManager(5, 3, new Insets(0, 0, 0, 0), -1, -1, false, false));

    JLabel serverCaption = new JLabel();
    serverCaption.setText("Server:");
    myContentPanel.add(
        serverCaption,
        new GridConstraints(
            0, 0, 1, 1, 9, 0, 0, 0, (Dimension) null, (Dimension) null, (Dimension) null));

    myServerLabel = new JLabel();
    myServerLabel.setText("Label");
    myContentPanel.add(
        myServerLabel,
        new GridConstraints(
            0, 1, 1, 1, 8, 0, 0, 0, (Dimension) null, (Dimension) null, (Dimension) null));

    myContentPanel.add(
        new Spacer(),
        new GridConstraints(
            0, 2, 1, 1, 0, 1, 6, 1, (Dimension) null, (Dimension) null, (Dimension) null));

    myWorkspaceTypeLabel = new JLabel();
    myWorkspaceTypeLabel.setText("Workspace:");
    myContentPanel.add(
        myWorkspaceTypeLabel,
        new GridConstraints(
            1, 0, 1, 1, 9, 0, 0, 0, (Dimension) null, (Dimension) null, (Dimension) null));

    JLabel sourceCaption = new JLabel();
    sourceCaption.setText("Source path:");
    myContentPanel.add(
        sourceCaption,
        new GridConstraints(
            2, 0, 1, 1, 9, 0, 0, 0, (Dimension) null, (Dimension) null, (Dimension) null));

    JLabel destinationCaption = new JLabel();
    destinationCaption.setText("Destination:");
    myContentPanel.add(
        destinationCaption,
        new GridConstraints(
            3, 0, 1, 1, 9, 0, 0, 0, (Dimension) null, (Dimension) null, (Dimension) null));

    myContentPanel.add(
        new Spacer(),
        new GridConstraints(
            4, 2, 1, 1, 0, 2, 1, 6, (Dimension) null, (Dimension) null, (Dimension) null));

    myWorkspaceLabel = new JLabel();
    myWorkspaceLabel.setText("Label");
    myContentPanel.add(
        myWorkspaceLabel,
        new GridConstraints(
            1, 1, 1, 1, 8, 0, 0, 0, (Dimension) null, (Dimension) null, (Dimension) null));

    mySourceLabel = new JLabel();
    mySourceLabel.setText("Label");
    myContentPanel.add(
        mySourceLabel,
        new GridConstraints(
            2, 1, 1, 1, 8, 0, 0, 0, (Dimension) null, (Dimension) null, (Dimension) null));

    myDestinationLabel = new JLabel();
    myDestinationLabel.setText("Label");
    myContentPanel.add(
        myDestinationLabel,
        new GridConstraints(
            3, 1, 1, 1, 8, 0, 0, 0, (Dimension) null, (Dimension) null, (Dimension) null));
  }

  public JComponent $$$getRootComponent$$$() {
    return myContentPanel;
  }
}
