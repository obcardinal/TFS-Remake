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

public final class RestChangesetDetailsForm {
  private final URI serverUri;
  private final String clientPath;
  private final int changesetId;
  private final RestChangesetDetailsService service;
  private final RestChangesetChangedItemsTableModel changedItemsTableModel;
  private int loadGeneration;

  private JPanel contentPane;
  private JLabel changesetLabel;
  private JLabel dateLabel;
  private JLabel authorLabel;
  private JLabel checkedInByLabel;
  private JTextArea commentArea;
  private JTable changedItemsTable;
  private JLabel statusLabel;

  public RestChangesetDetailsForm(URI serverUri, String clientPath, int changesetId) {
    this(serverUri, clientPath, changesetId, new RestChangesetDetailsService());
  }

  RestChangesetDetailsForm(URI serverUri,
                           String clientPath,
                           int changesetId,
                           RestChangesetDetailsService service) {
    this.serverUri = serverUri;
    this.clientPath = clientPath;
    this.changesetId = changesetId;
    this.service = service;
    this.changedItemsTableModel = new RestChangesetChangedItemsTableModel();
    setupUi();
    changedItemsTable.setModel(changedItemsTableModel);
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
        RestChangesetDetailsResult result = loadDetailsInBackground();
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

  private RestChangesetDetailsResult loadDetailsInBackground() {
    try {
      return service.load(serverUri, clientPath, changesetId);
    } catch (RuntimeException e) {
      String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
      return RestChangesetDetailsResult.failed("REST changeset details failed: " + message, message);
    }
  }

  private void applyDetailsResult(int generation, RestChangesetDetailsResult result) {
    if (generation != loadGeneration) {
      return;
    }
    statusLabel.setText(result.getMessage());
    if (result.isSuccess()) {
      showDetails(result.getDetails());
      return;
    }
    changedItemsTableModel.setItems(null);
    Messages.showErrorDialog(contentPane, result.getMessage(), result.getTitle());
  }

  private void showDetails(RestChangesetDetailsModel details) {
    if (details == null) {
      changedItemsTableModel.setItems(null);
      return;
    }
    changesetLabel.setText(String.valueOf(details.getChangesetId()));
    dateLabel.setText(details.getDate());
    authorLabel.setText(details.getAuthor());
    checkedInByLabel.setText(details.getCheckedInBy());
    commentArea.setText(details.getComment());
    commentArea.setCaretPosition(0);
    changedItemsTableModel.setItems(details.getChangedItems());
  }

  private void setupUi() {
    contentPane = new JPanel(new BorderLayout(0, 8));

    JPanel metadata = new JPanel(new GridBagLayout());
    changesetLabel = new JLabel(String.valueOf(changesetId));
    dateLabel = new JLabel("");
    authorLabel = new JLabel("");
    checkedInByLabel = new JLabel("");
    commentArea = new JTextArea(4, 64);
    commentArea.setEditable(false);
    commentArea.setLineWrap(true);
    commentArea.setWrapStyleWord(true);
    changedItemsTable = new JTable();
    statusLabel = new JLabel("Loading changeset details through TFVC REST.");

    addMetadata(metadata, "Changeset:", changesetLabel, 0);
    addMetadata(metadata, "Date:", dateLabel, 1);
    addMetadata(metadata, "Author:", authorLabel, 2);
    addMetadata(metadata, "Checked in by:", checkedInByLabel, 3);

    GridBagConstraints labelConstraints = new GridBagConstraints();
    labelConstraints.gridx = 0;
    labelConstraints.gridy = 4;
    labelConstraints.insets = new Insets(0, 0, 4, 8);
    labelConstraints.anchor = GridBagConstraints.NORTHWEST;
    metadata.add(new JLabel("Comment:"), labelConstraints);

    GridBagConstraints commentConstraints = new GridBagConstraints();
    commentConstraints.gridx = 1;
    commentConstraints.gridy = 4;
    commentConstraints.insets = new Insets(0, 0, 4, 0);
    commentConstraints.fill = GridBagConstraints.BOTH;
    commentConstraints.weightx = 1.0;
    commentConstraints.weighty = 1.0;
    metadata.add(new JScrollPane(commentArea), commentConstraints);

    contentPane.add(metadata, BorderLayout.NORTH);
    contentPane.add(new JScrollPane(changedItemsTable), BorderLayout.CENTER);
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
