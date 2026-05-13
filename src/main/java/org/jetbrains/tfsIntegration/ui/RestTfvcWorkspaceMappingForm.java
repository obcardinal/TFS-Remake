package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.RestTfvcWorkspaceMapping;

public final class RestTfvcWorkspaceMappingForm {
  private final Project project;
  private final JPanel contentPane = new JPanel(new BorderLayout(8, 8));
  private final RestTfvcWorkspaceMappingTableModel tableModel = new RestTfvcWorkspaceMappingTableModel();
  private final JTable mappingsTable = new JTable(tableModel);
  private final JButton addButton = new JButton("Add");
  private final JButton editButton = new JButton("Edit");
  private final JButton removeButton = new JButton("Remove");
  private final JButton repairButton = new JButton("Deactivate duplicates");
  private final JButton validateButton = new JButton("Validate locally");
  private final JLabel messageLabel = new JLabel(" ");

  public RestTfvcWorkspaceMappingForm(@Nullable Project project, List<RestTfvcWorkspaceMapping> mappings) {
    this.project = project;
    tableModel.setMappings(mappings);
    buildUi();
    updateButtons();
  }

  public JPanel getContentPane() {
    return contentPane;
  }

  public List<RestTfvcWorkspaceMapping> getMappings() {
    return tableModel.getMappings();
  }

  RestTfvcWorkspaceMappingTableModel getTableModel() {
    return tableModel;
  }

  RestTfvcWorkspaceMappingValidationResult validateMappings() {
    return RestTfvcWorkspaceMappingValidator.validateMappings(getMappings());
  }

  void addMappingForTests(RestTfvcWorkspaceMapping mapping) {
    tableModel.addMapping(RestTfvcWorkspaceMappingValidator.normalize(mapping));
  }

  void updateMappingForTests(int row, RestTfvcWorkspaceMapping mapping) {
    tableModel.updateMapping(row, RestTfvcWorkspaceMappingValidator.normalize(mapping));
  }

  void removeMappingForTests(int row) {
    tableModel.removeMapping(row);
  }

  boolean repairDuplicateActiveMappings() {
    return doRepairDuplicateActiveMappings();
  }

  private void buildUi() {
    JLabel intro = new JLabel("<html>Explicit REST mappings are used by Local Changes, Repository, and REST check-in "
        + "paths. They do not create or update TFVC workspaces.</html>");
    contentPane.add(intro, BorderLayout.NORTH);

    mappingsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    mappingsTable.setFillsViewportHeight(true);
    mappingsTable.setPreferredScrollableViewportSize(new Dimension(840, 240));
    mappingsTable.getSelectionModel().addListSelectionListener(e -> updateButtons());
    contentPane.add(new JScrollPane(mappingsTable), BorderLayout.CENTER);

    JPanel south = new JPanel(new BorderLayout(8, 8));
    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
    addButton.addActionListener(e -> addMapping());
    editButton.addActionListener(e -> editSelectedMapping());
    removeButton.addActionListener(e -> removeSelectedMapping());
    repairButton.addActionListener(e -> doRepairDuplicateActiveMappings());
    validateButton.addActionListener(e -> validateSelectedMapping());
    buttons.add(addButton);
    buttons.add(editButton);
    buttons.add(removeButton);
    buttons.add(repairButton);
    buttons.add(validateButton);
    south.add(buttons, BorderLayout.NORTH);
    south.add(messageLabel, BorderLayout.SOUTH);
    contentPane.add(south, BorderLayout.SOUTH);
  }

  private void addMapping() {
    RestTfvcWorkspaceMappingEditorDialog dialog = new RestTfvcWorkspaceMappingEditorDialog(project, null);
    if (dialog.showAndGet()) {
      tableModel.addMapping(dialog.getMapping());
      setMessage("Mapping added.");
    }
  }

  private void editSelectedMapping() {
    int row = selectedModelRow();
    if (row < 0) {
      return;
    }
    RestTfvcWorkspaceMappingEditorDialog dialog =
        new RestTfvcWorkspaceMappingEditorDialog(project, tableModel.mappingAt(row));
    if (dialog.showAndGet()) {
      tableModel.updateMapping(row, dialog.getMapping());
      setMessage("Mapping updated.");
    }
  }

  private void removeSelectedMapping() {
    int row = selectedModelRow();
    if (row < 0) {
      return;
    }
    tableModel.removeMapping(row);
    setMessage("Mapping removed.");
  }

  private void validateSelectedMapping() {
    RestTfvcWorkspaceMapping selected = selectedModelRow() < 0 ? null : tableModel.mappingAt(selectedModelRow());
    RestTfvcWorkspaceMappingValidationResult result =
        RestTfvcWorkspaceMappingValidator.validateLocally(getMappings(), selected);
    if (result.isValid()) {
      setMessage("Selected mapping is locally valid.");
      Messages.showInfoMessage(project, "Selected REST check-in mapping is locally valid.", "REST Check-In Mappings");
    } else {
      setMessage(result.getMessage());
      Messages.showErrorDialog(project, result.getMessage(), "REST Check-In Mappings");
    }
  }

  private void updateButtons() {
    boolean selected = selectedModelRow() >= 0;
    editButton.setEnabled(selected);
    removeButton.setEnabled(selected);
    repairButton.setEnabled(validateMappings().isRecoverableDuplicateState());
    validateButton.setEnabled(selected);
  }

  private int selectedModelRow() {
    int row = mappingsTable.getSelectedRow();
    return row < 0 ? -1 : mappingsTable.convertRowIndexToModel(row);
  }

  private void setMessage(String message) {
    messageLabel.setText(message == null ? " " : message);
  }

  private boolean doRepairDuplicateActiveMappings() {
    RestTfvcWorkspaceMappingValidationResult result = validateMappings();
    if (!result.isRecoverableDuplicateState()) {
      setMessage(result.isValid() ? "No duplicate active mappings to repair." : result.getMessage());
      return false;
    }
    tableModel.setMappings(RestTfvcWorkspaceMappingValidator.deactivateDuplicateActiveLocalRoots(getMappings()));
    setMessage("Duplicate active mappings were deactivated.");
    updateButtons();
    return true;
  }
}
