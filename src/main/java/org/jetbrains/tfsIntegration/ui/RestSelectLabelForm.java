package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.application.Application;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.ui.DoubleClickListener;
import com.intellij.util.EventDispatcher;
import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.net.URI;
import java.util.EventListener;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;

public final class RestSelectLabelForm {
  private final Project project;
  private final URI serverUri;
  private final String clientPath;
  private final String labelScope;
  private final RestLabelSelectionService service;
  private final DetailsDialogFactory detailsDialogFactory;
  private final RestLabelSelectionTableModel labelsTableModel;
  private final EventDispatcher<Listener> eventDispatcher;
  private int searchGeneration;

  private JPanel contentPane;
  private JTextField nameField;
  private JTextField ownerField;
  private JButton findButton;
  private JButton detailsButton;
  private JTable labelsTable;
  private JLabel statusLabel;

  public RestSelectLabelForm(final RestSelectLabelDialog dialog,
                             Project project,
                             URI serverUri,
                             String clientPath,
                             String labelScope) {
    this(dialog, project, serverUri, clientPath, labelScope, new RestLabelSelectionService(), new DefaultDetailsDialogFactory());
  }

  RestSelectLabelForm(final RestSelectLabelDialog dialog,
                      Project project,
                      URI serverUri,
                      String clientPath,
                      String labelScope,
                      RestLabelSelectionService service,
                      DetailsDialogFactory detailsDialogFactory) {
    this.project = project;
    this.serverUri = serverUri;
    this.clientPath = clientPath;
    this.labelScope = labelScope;
    this.service = service;
    this.detailsDialogFactory = detailsDialogFactory;
    this.eventDispatcher = EventDispatcher.create(Listener.class);
    this.labelsTableModel = new RestLabelSelectionTableModel();
    setupUi();
    labelsTable.setModel(labelsTableModel);
    labelsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    labelsTable.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
      @Override
      public void valueChanged(ListSelectionEvent e) {
        updateDetailsButton();
        eventDispatcher.getMulticaster().selectionChanged();
      }
    });
    new DoubleClickListener() {
      @Override
      protected boolean onDoubleClick(MouseEvent e) {
        if (isLabelSelected()) {
          dialog.close(0);
          return true;
        }
        return false;
      }
    }.installOn(labelsTable);
    findButton.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        findLabels();
      }
    });
    detailsButton.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        showDetails();
      }
    });
    updateDetailsButton();
  }

  public JPanel getContentPane() {
    return contentPane;
  }

  public void addListener(Listener listener) {
    eventDispatcher.addListener(listener);
  }

  public void removeListener(Listener listener) {
    eventDispatcher.removeListener(listener);
  }

  public boolean isLabelSelected() {
    return labelsTable.getSelectedRowCount() == 1;
  }

  public TfvcLabelUiModel getLabel() {
    int row = labelsTable.getSelectedRow();
    if (row < 0) {
      throw new IllegalStateException("No label is selected");
    }
    return labelsTableModel.getLabels().get(labelsTable.convertRowIndexToModel(row));
  }

  private void findLabels() {
    final int generation = ++searchGeneration;
    final String name = nameField.getText();
    final String owner = ownerField.getText();
    setSearching(true);
    Runnable loader = new Runnable() {
      @Override
      public void run() {
        RestLabelSelectionResult result = searchLabelsInBackground(name, owner);
        SwingUtilities.invokeLater(new Runnable() {
          @Override
          public void run() {
            applyLabelSearchResult(generation, result);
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

  private RestLabelSelectionResult searchLabelsInBackground(String name, String owner) {
    try {
      return service.search(
          serverUri,
          clientPath,
          labelScope,
          name,
          owner);
    } catch (RuntimeException e) {
      String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
      return RestLabelSelectionResult.failed("REST label search failed: " + message, message);
    }
  }

  private void applyLabelSearchResult(int generation, RestLabelSelectionResult result) {
    if (generation != searchGeneration) {
      return;
    }
    setSearching(false);
    labelsTableModel.setLabels(result.getLabels());
    statusLabel.setText(result.getMessage());
    eventDispatcher.getMulticaster().selectionChanged();
    if (!result.isSuccess()) {
      Messages.showErrorDialog(contentPane, result.getMessage(), result.getTitle());
    }
    updateDetailsButton();
  }

  private void setSearching(boolean searching) {
    findButton.setEnabled(!searching);
    detailsButton.setEnabled(!searching && isLabelSelected());
    if (searching) {
      statusLabel.setText("Searching labels through TFVC REST...");
    }
  }

  private void showDetails() {
    if (!isLabelSelected()) {
      return;
    }
    detailsDialogFactory.show(project, serverUri, clientPath, getLabel());
  }

  private void updateDetailsButton() {
    if (detailsButton != null) {
      detailsButton.setEnabled(isLabelSelected());
    }
  }

  private void setupUi() {
    contentPane = new JPanel(new BorderLayout(0, 8));
    JPanel filters = new JPanel(new GridBagLayout());
    nameField = new JTextField();
    ownerField = new JTextField();
    findButton = new JButton("Find");
    detailsButton = new JButton("Details");
    labelsTable = new JTable();
    statusLabel = new JLabel("Enter optional label name and owner, then click Find.");

    addFilter(filters, "Name:", nameField, 0);
    addFilter(filters, "Owner:", ownerField, 1);
    GridBagConstraints buttonConstraints = new GridBagConstraints();
    buttonConstraints.gridx = 2;
    buttonConstraints.gridy = 0;
    buttonConstraints.insets = new Insets(0, 8, 0, 0);
    buttonConstraints.anchor = GridBagConstraints.NORTHWEST;
    filters.add(findButton, buttonConstraints);

    GridBagConstraints detailsConstraints = new GridBagConstraints();
    detailsConstraints.gridx = 2;
    detailsConstraints.gridy = 1;
    detailsConstraints.insets = new Insets(4, 8, 0, 0);
    detailsConstraints.anchor = GridBagConstraints.NORTHWEST;
    filters.add(detailsButton, detailsConstraints);

    contentPane.add(filters, BorderLayout.NORTH);
    contentPane.add(new JScrollPane(labelsTable), BorderLayout.CENTER);
    contentPane.add(statusLabel, BorderLayout.SOUTH);
  }

  private static void addFilter(JPanel panel, String label, JTextField field, int row) {
    GridBagConstraints labelConstraints = new GridBagConstraints();
    labelConstraints.gridx = 0;
    labelConstraints.gridy = row;
    labelConstraints.insets = new Insets(0, 0, 4, 8);
    labelConstraints.anchor = GridBagConstraints.WEST;
    panel.add(new JLabel(label), labelConstraints);

    GridBagConstraints fieldConstraints = new GridBagConstraints();
    fieldConstraints.gridx = 1;
    fieldConstraints.gridy = row;
    fieldConstraints.insets = new Insets(0, 0, 4, 0);
    fieldConstraints.fill = GridBagConstraints.HORIZONTAL;
    fieldConstraints.weightx = 1.0;
    panel.add(field, fieldConstraints);
  }

  public interface Listener extends EventListener {
    void selectionChanged();
  }

  interface DetailsDialogFactory {
    void show(Project project, URI serverUri, String clientPath, TfvcLabelUiModel label);
  }

  private static final class DefaultDetailsDialogFactory implements DetailsDialogFactory {
    @Override
    public void show(Project project, URI serverUri, String clientPath, TfvcLabelUiModel label) {
      new RestLabelDetailsDialog(project, serverUri, clientPath, label).show();
    }
  }
}
