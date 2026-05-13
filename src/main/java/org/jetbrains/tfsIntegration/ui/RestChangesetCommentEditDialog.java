package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import java.awt.BorderLayout;
import java.awt.Dimension;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcChangesetCommentUpdateService;

public final class RestChangesetCommentEditDialog extends DialogWrapper {
  private final int changesetId;
  private final JTextArea commentArea;

  public RestChangesetCommentEditDialog(Project project, int changesetId, String currentComment) {
    super(project, true);
    this.changesetId = changesetId;
    this.commentArea = new JTextArea(8, 72);
    this.commentArea.setLineWrap(true);
    this.commentArea.setWrapStyleWord(true);
    this.commentArea.setText(currentComment == null ? "" : currentComment);
    this.commentArea.setCaretPosition(0);
    setTitle("Edit TFVC Changeset Comment");
    setOKButtonText("Update Comment");
    init();
  }

  public String getComment() {
    return commentArea.getText();
  }

  @Nullable
  @Override
  protected JComponent createCenterPanel() {
    JPanel panel = new JPanel(new BorderLayout(0, 8));
    panel.add(new JLabel(
        "<html>Update comment metadata for changeset "
            + changesetId
            + ". The changeset number cannot be renamed.</html>"),
        BorderLayout.NORTH);
    JScrollPane scrollPane = new JScrollPane(commentArea);
    scrollPane.setPreferredSize(new Dimension(620, 180));
    panel.add(scrollPane, BorderLayout.CENTER);
    panel.add(new JLabel(
        "Maximum supported length: "
            + RestTfvcChangesetCommentUpdateService.MAX_COMMENT_LENGTH
            + " characters. No files or workspace state are changed. REST is tried first; "
            + "legacy TFVC SOAP metadata update is used only when the server has no REST update endpoint."),
        BorderLayout.SOUTH);
    return panel;
  }

  @Nullable
  @Override
  protected String getDimensionServiceKey() {
    return "TFS.RestChangesetCommentEdit";
  }
}
