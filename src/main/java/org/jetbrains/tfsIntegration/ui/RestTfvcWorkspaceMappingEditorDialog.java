package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.RestTfvcWorkspaceMapping;

final class RestTfvcWorkspaceMappingEditorDialog extends DialogWrapper {
  private final JPanel contentPane = new JPanel(new BorderLayout(8, 8));
  private final JTextField serverUriField = new JTextField();
  private final JTextField workspaceNameField = new JTextField();
  private final JTextField serverPathField = new JTextField();
  private final JTextField localPathField = new JTextField();
  private final JCheckBox activeCheckBox = new JCheckBox("Active mapping");
  private final JLabel messageLabel = new JLabel(" ");

  RestTfvcWorkspaceMappingEditorDialog(@Nullable Project project, @Nullable RestTfvcWorkspaceMapping initialMapping) {
    super(project, true);
    setTitle(initialMapping == null ? "Add REST Check-In Mapping" : "Edit REST Check-In Mapping");
    setOKButtonText("Save");
    buildUi();
    setMapping(initialMapping);
    init();
    updateValidation();
  }

  @Nullable
  @Override
  protected JComponent createCenterPanel() {
    return contentPane;
  }

  @Override
  protected void doOKAction() {
    RestTfvcWorkspaceMappingValidationResult result =
        RestTfvcWorkspaceMappingValidator.validateMapping(getMapping());
    if (result.isValid()) {
      super.doOKAction();
    } else {
      setMessage(result.getMessage());
      setOKActionEnabled(false);
    }
  }

  RestTfvcWorkspaceMapping getMapping() {
    return RestTfvcWorkspaceMappingValidator.normalize(new RestTfvcWorkspaceMapping(
        serverUriField.getText(),
        workspaceNameField.getText(),
        serverPathField.getText(),
        localPathField.getText(),
        activeCheckBox.isSelected()));
  }

  private void buildUi() {
    JPanel fields = new JPanel(new GridBagLayout());
    addRow(fields, 0, "Server URI:", serverUriField);
    addRow(fields, 1, "Workspace name:", workspaceNameField);
    addRow(fields, 2, "TFVC server path:", serverPathField);
    addRow(fields, 3, "Local path:", localPathField);
    GridBagConstraints checkboxConstraints = new GridBagConstraints();
    checkboxConstraints.gridx = 1;
    checkboxConstraints.gridy = 4;
    checkboxConstraints.weightx = 1.0;
    checkboxConstraints.fill = GridBagConstraints.HORIZONTAL;
    checkboxConstraints.insets = new Insets(4, 4, 4, 4);
    fields.add(activeCheckBox, checkboxConstraints);
    contentPane.add(fields, BorderLayout.CENTER);
    contentPane.add(messageLabel, BorderLayout.SOUTH);
    javax.swing.event.DocumentListener listener = new javax.swing.event.DocumentListener() {
      public void insertUpdate(javax.swing.event.DocumentEvent e) {
        updateValidation();
      }

      public void removeUpdate(javax.swing.event.DocumentEvent e) {
        updateValidation();
      }

      public void changedUpdate(javax.swing.event.DocumentEvent e) {
        updateValidation();
      }
    };
    serverUriField.getDocument().addDocumentListener(listener);
    workspaceNameField.getDocument().addDocumentListener(listener);
    serverPathField.getDocument().addDocumentListener(listener);
    localPathField.getDocument().addDocumentListener(listener);
    activeCheckBox.addActionListener(e -> updateValidation());
  }

  private static void addRow(JPanel panel, int row, String labelText, JTextField field) {
    GridBagConstraints labelConstraints = new GridBagConstraints();
    labelConstraints.gridx = 0;
    labelConstraints.gridy = row;
    labelConstraints.anchor = GridBagConstraints.WEST;
    labelConstraints.insets = new Insets(4, 4, 4, 4);
    panel.add(new JLabel(labelText), labelConstraints);

    GridBagConstraints fieldConstraints = new GridBagConstraints();
    fieldConstraints.gridx = 1;
    fieldConstraints.gridy = row;
    fieldConstraints.weightx = 1.0;
    fieldConstraints.fill = GridBagConstraints.HORIZONTAL;
    fieldConstraints.insets = new Insets(4, 4, 4, 4);
    panel.add(field, fieldConstraints);
  }

  private void setMapping(@Nullable RestTfvcWorkspaceMapping mapping) {
    if (mapping == null) {
      activeCheckBox.setSelected(true);
      return;
    }
    serverUriField.setText(mapping.getServerUri());
    workspaceNameField.setText(mapping.getWorkspaceName());
    serverPathField.setText(mapping.getServerPath());
    localPathField.setText(mapping.getLocalPath());
    activeCheckBox.setSelected(mapping.isActive());
  }

  private void updateValidation() {
    if (getPeer() == null) {
      return;
    }
    RestTfvcWorkspaceMappingValidationResult result =
        RestTfvcWorkspaceMappingValidator.validateMapping(getMapping());
    setOKActionEnabled(result.isValid());
    setMessage(result.isValid() ? " " : result.getMessage());
  }

  private void setMessage(String message) {
    messageLabel.setText(message == null ? " " : message);
  }

  @Override
  protected String getDimensionServiceKey() {
    return "TFS.RestCheckinMappingEditor";
  }
}
