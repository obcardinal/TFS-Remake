package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.application.Application;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.ui.Messages;
import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.net.URI;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

public final class RestLabelDetailsForm {
  private final URI serverUri;
  private final String clientPath;
  private final TfvcLabelUiModel label;
  private final RestLabelDetailsService service;
  private final RestLabelItemsTableModel itemsTableModel;
  private int loadGeneration;

  private JPanel contentPane;
  private JLabel idLabel;
  private JLabel nameLabel;
  private JLabel scopeLabel;
  private JLabel ownerLabel;
  private JLabel modifiedDateLabel;
  private JLabel urlLabel;
  private JTextArea descriptionArea;
  private JTable itemsTable;
  private JLabel statusLabel;

  public RestLabelDetailsForm(URI serverUri, String clientPath, TfvcLabelUiModel label) {
    this(serverUri, clientPath, label, new RestLabelDetailsService());
  }

  RestLabelDetailsForm(URI serverUri,
                       String clientPath,
                       TfvcLabelUiModel label,
                       RestLabelDetailsService service) {
    this.serverUri = serverUri;
    this.clientPath = clientPath;
    this.label = label;
    this.service = service;
    this.itemsTableModel = new RestLabelItemsTableModel();
    setupUi();
    itemsTable.setModel(itemsTableModel);
    showDetails(RestLabelDetailsModel.from(label, null, false, false));
    loadDetailsAsync();
  }

  public JPanel getContentPane() {
    return contentPane;
  }

  private void loadDetailsAsync() {
    final int generation = ++loadGeneration;
    Runnable loader = new Runnable() {
      @Override
      public void run() {
        RestLabelDetailsResult result = loadDetailsInBackground();
        SwingUtilities.invokeLater(new Runnable() {
          @Override
          public void run() {
            applyDetailsResult(generation, result);
          }
        });
      }
    };
    Application application = ApplicationManager.getApplication();
    if (application == null || application.isDisposed() || application.isDisposeInProgress()) {
      loader.run();
    } else {
      application.executeOnPooledThread(loader);
    }
  }

  private RestLabelDetailsResult loadDetailsInBackground() {
    try {
      return service.load(serverUri, clientPath, label);
    } catch (RuntimeException e) {
      String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
      return RestLabelDetailsResult.failed("REST label details failed: " + message, message);
    }
  }

  private void applyDetailsResult(int generation, RestLabelDetailsResult result) {
    if (generation != loadGeneration) {
      return;
    }
    statusLabel.setText(result.getMessage());
    if (result.isSuccess()) {
      showDetails(result.getDetails());
      return;
    }
    itemsTableModel.setItems(null);
    Messages.showErrorDialog(contentPane, result.getMessage(), result.getTitle());
  }

  private void showDetails(RestLabelDetailsModel details) {
    if (details == null) {
      itemsTableModel.setItems(null);
      return;
    }
    idLabel.setText(details.getId());
    nameLabel.setText(details.getName());
    scopeLabel.setText(details.getScope());
    ownerLabel.setText(details.getOwner());
    modifiedDateLabel.setText(details.getModifiedDate());
    urlLabel.setText(details.getUrl());
    descriptionArea.setText(details.getDescription());
    descriptionArea.setCaretPosition(0);
    itemsTableModel.setItems(details.getItems());
  }

  private void setupUi() {
    contentPane = new JPanel(new BorderLayout(0, 8));

    JPanel metadata = new JPanel(new GridBagLayout());
    idLabel = new JLabel("");
    nameLabel = new JLabel("");
    scopeLabel = new JLabel("");
    ownerLabel = new JLabel("");
    modifiedDateLabel = new JLabel("");
    urlLabel = new JLabel("");
    descriptionArea = new JTextArea(4, 64);
    descriptionArea.setEditable(false);
    descriptionArea.setLineWrap(true);
    descriptionArea.setWrapStyleWord(true);
    itemsTable = new JTable();
    statusLabel = new JLabel("Loading label details through TFVC REST.");

    addMetadata(metadata, "ID:", idLabel, 0);
    addMetadata(metadata, "Name:", nameLabel, 1);
    addMetadata(metadata, "Scope:", scopeLabel, 2);
    addMetadata(metadata, "Owner:", ownerLabel, 3);
    addMetadata(metadata, "Modified:", modifiedDateLabel, 4);
    addMetadata(metadata, "URL:", urlLabel, 5);

    GridBagConstraints labelConstraints = new GridBagConstraints();
    labelConstraints.gridx = 0;
    labelConstraints.gridy = 6;
    labelConstraints.insets = new Insets(0, 0, 4, 8);
    labelConstraints.anchor = GridBagConstraints.NORTHWEST;
    metadata.add(new JLabel("Description:"), labelConstraints);

    GridBagConstraints descriptionConstraints = new GridBagConstraints();
    descriptionConstraints.gridx = 1;
    descriptionConstraints.gridy = 6;
    descriptionConstraints.insets = new Insets(0, 0, 4, 0);
    descriptionConstraints.fill = GridBagConstraints.BOTH;
    descriptionConstraints.weightx = 1.0;
    descriptionConstraints.weighty = 1.0;
    metadata.add(new JScrollPane(descriptionArea), descriptionConstraints);

    contentPane.add(metadata, BorderLayout.NORTH);
    contentPane.add(new JScrollPane(itemsTable), BorderLayout.CENTER);
    contentPane.add(statusLabel, BorderLayout.SOUTH);
  }

  private static void addMetadata(JPanel panel, String label, JLabel value, int row) {
    GridBagConstraints labelConstraints = new GridBagConstraints();
    labelConstraints.gridx = 0;
    labelConstraints.gridy = row;
    labelConstraints.insets = new Insets(0, 0, 4, 8);
    labelConstraints.anchor = GridBagConstraints.WEST;
    panel.add(new JLabel(label), labelConstraints);

    GridBagConstraints valueConstraints = new GridBagConstraints();
    valueConstraints.gridx = 1;
    valueConstraints.gridy = row;
    valueConstraints.insets = new Insets(0, 0, 4, 0);
    valueConstraints.anchor = GridBagConstraints.WEST;
    valueConstraints.fill = GridBagConstraints.HORIZONTAL;
    valueConstraints.weightx = 1.0;
    panel.add(value, valueConstraints);
  }
}
