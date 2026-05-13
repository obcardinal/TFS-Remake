package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.application.Application;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.project.Project;
import com.intellij.ui.DoubleClickListener;
import com.intellij.util.EventDispatcher;
import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.net.URI;
import java.text.DateFormat;
import java.util.Date;
import java.util.EventListener;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;

public final class RestSelectChangesetForm {
  private final Project project;
  private final URI serverUri;
  private final String clientPath;
  private final boolean recursive;
  private final RestChangesetSelectionService service;
  private final RestChangesetSelectionTableModel changesetsTableModel;
  private final EventDispatcher<Listener> eventDispatcher;
  private int searchGeneration;

  private JPanel contentPane;
  private JTextField pathField;
  private JTextField userField;
  private JRadioButton allChangesRadioButton;
  private JRadioButton changeNumberRadioButton;
  private JTextField fromChangesetField;
  private JTextField toChangesetField;
  private JRadioButton createdDateRadioButton;
  private JTextField fromDateField;
  private JTextField toDateField;
  private JButton findButton;
  private JButton detailsButton;
  private JTable changesetsTable;
  private JLabel statusLabel;

  public RestSelectChangesetForm(final RestSelectChangesetDialog dialog,
                                 Project project,
                                 URI serverUri,
                                 String clientPath,
                                 String itemPath,
                                 boolean recursive) {
    this(dialog, project, serverUri, clientPath, itemPath, recursive, new RestChangesetSelectionService());
  }

  RestSelectChangesetForm(final RestSelectChangesetDialog dialog,
                          Project project,
                          URI serverUri,
                          String clientPath,
                          String itemPath,
                          boolean recursive,
                          RestChangesetSelectionService service) {
    this.project = project;
    this.serverUri = serverUri;
    this.clientPath = clientPath;
    this.recursive = recursive;
    this.service = service;
    this.eventDispatcher = EventDispatcher.create(Listener.class);
    this.changesetsTableModel = new RestChangesetSelectionTableModel();
    setupUi();
    pathField.setText(RestChangesetSelectionService.normalizeServerPath(itemPath));
    allChangesRadioButton.setSelected(true);
    updateControls();
    changesetsTable.setModel(changesetsTableModel);
    changesetsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    changesetsTable.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
      @Override
      public void valueChanged(ListSelectionEvent e) {
        updateDetailsButton();
        eventDispatcher.getMulticaster().selectionChanged();
      }
    });
    new DoubleClickListener() {
      @Override
      protected boolean onDoubleClick(MouseEvent e) {
        if (isChangesetSelected()) {
          dialog.close(0);
          return true;
        }
        return false;
      }
    }.installOn(changesetsTable);
    findButton.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        findChangesets();
      }
    });
    detailsButton.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        showSelectedChangesetDetails();
      }
    });
    ActionListener modeListener = new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        updateControls();
      }
    };
    allChangesRadioButton.addActionListener(modeListener);
    changeNumberRadioButton.addActionListener(modeListener);
    createdDateRadioButton.addActionListener(modeListener);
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

  public boolean isChangesetSelected() {
    return changesetsTable.getSelectedRowCount() == 1;
  }

  public TfvcChangesetUiModel getChangeset() {
    int row = changesetsTable.getSelectedRow();
    if (row < 0) {
      throw new IllegalStateException("No changeset is selected");
    }
    return changesetsTableModel.getChangesets().get(changesetsTable.convertRowIndexToModel(row));
  }

  private void findChangesets() {
    final int generation = ++searchGeneration;
    final String path = pathField.getText();
    final RestChangesetSelectionService.SearchMode mode = selectedSearchMode();
    final String user = userField.getText();
    final String fromChangeset = fromChangesetField.getText();
    final String toChangeset = toChangesetField.getText();
    final String fromDate = fromDateField.getText();
    final String toDate = toDateField.getText();
    setSearching(true);
    Runnable loader = new Runnable() {
      @Override
      public void run() {
        RestChangesetSelectionResult result = searchChangesetsInBackground(
            path,
            mode,
            user,
            fromChangeset,
            toChangeset,
            fromDate,
            toDate);
        SwingUtilities.invokeLater(new Runnable() {
          @Override
          public void run() {
            applyChangesetSearchResult(generation, result);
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

  private RestChangesetSelectionResult searchChangesetsInBackground(String path,
                                                                    RestChangesetSelectionService.SearchMode mode,
                                                                    String user,
                                                                    String fromChangeset,
                                                                    String toChangeset,
                                                                    String fromDate,
                                                                    String toDate) {
    try {
      return service.search(
          serverUri,
          clientPath,
          path,
          mode,
          user,
          fromChangeset,
          toChangeset,
          fromDate,
          toDate);
    } catch (RuntimeException e) {
      String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
      return RestChangesetSelectionResult.failed("REST changeset search failed: " + message, message);
    }
  }

  private void applyChangesetSearchResult(int generation, RestChangesetSelectionResult result) {
    if (generation != searchGeneration) {
      return;
    }
    setSearching(false);
    changesetsTableModel.setChangesets(result.getChangesets());
    statusLabel.setText(result.getMessage() + (recursive ? " Directory scope uses TFVC REST item-path search." : ""));
    updateDetailsButton();
    eventDispatcher.getMulticaster().selectionChanged();
    if (!result.isSuccess()) {
      Messages.showErrorDialog(contentPane, result.getMessage(), result.getTitle());
    }
  }

  private void setSearching(boolean searching) {
    findButton.setEnabled(!searching);
    detailsButton.setEnabled(!searching && isChangesetSelected());
    if (searching) {
      statusLabel.setText("Searching changesets through TFVC REST...");
    }
  }

  private RestChangesetSelectionService.SearchMode selectedSearchMode() {
    if (changeNumberRadioButton.isSelected()) {
      return RestChangesetSelectionService.SearchMode.CHANGESET_RANGE;
    }
    if (createdDateRadioButton.isSelected()) {
      return RestChangesetSelectionService.SearchMode.DATE_RANGE;
    }
    return RestChangesetSelectionService.SearchMode.ALL;
  }

  private void showSelectedChangesetDetails() {
    if (!isChangesetSelected()) {
      return;
    }
    new RestChangesetDetailsDialog(project, serverUri, clientPath, getChangeset().getChangesetId()).show();
  }

  private void updateDetailsButton() {
    if (detailsButton != null) {
      detailsButton.setEnabled(isChangesetSelected());
    }
  }

  private void updateControls() {
    boolean changesetRange = changeNumberRadioButton.isSelected();
    fromChangesetField.setEnabled(changesetRange);
    toChangesetField.setEnabled(changesetRange);
    if (!changesetRange) {
      fromChangesetField.setText("");
      toChangesetField.setText("");
    }

    boolean dateRange = createdDateRadioButton.isSelected();
    fromDateField.setEnabled(dateRange);
    toDateField.setEnabled(dateRange);
    if (!dateRange) {
      fromDateField.setText("");
      toDateField.setText("");
    } else if (fromDateField.getText().isEmpty() && toDateField.getText().isEmpty()) {
      String today = DateFormat.getInstance().format(new Date());
      fromDateField.setText(today);
      toDateField.setText(today);
    }
  }

  private void setupUi() {
    contentPane = new JPanel(new BorderLayout(0, 8));
    JPanel filters = new JPanel(new GridBagLayout());

    pathField = new JTextField();
    userField = new JTextField();
    allChangesRadioButton = new JRadioButton("All changes");
    changeNumberRadioButton = new JRadioButton("Changeset range");
    fromChangesetField = new JTextField();
    toChangesetField = new JTextField();
    createdDateRadioButton = new JRadioButton("Created date");
    fromDateField = new JTextField();
    toDateField = new JTextField();
    findButton = new JButton("Find");
    detailsButton = new JButton("Details");
    detailsButton.setEnabled(false);
    changesetsTable = new JTable();
    statusLabel = new JLabel("Enter optional filters, then click Find.");

    ButtonGroup modeGroup = new ButtonGroup();
    modeGroup.add(allChangesRadioButton);
    modeGroup.add(changeNumberRadioButton);
    modeGroup.add(createdDateRadioButton);

    addFilter(filters, "Path:", pathField, 0, 0, 3);
    addFilter(filters, "User:", userField, 1, 0, 3);
    addRadio(filters, allChangesRadioButton, 2);
    addRadio(filters, changeNumberRadioButton, 3);
    addRange(filters, fromChangesetField, toChangesetField, 3);
    addRadio(filters, createdDateRadioButton, 4);
    addRange(filters, fromDateField, toDateField, 4);

    GridBagConstraints buttonConstraints = new GridBagConstraints();
    buttonConstraints.gridx = 3;
    buttonConstraints.gridy = 0;
    buttonConstraints.gridheight = 2;
    buttonConstraints.insets = new Insets(0, 8, 0, 0);
    buttonConstraints.anchor = GridBagConstraints.NORTHWEST;
    JPanel buttons = new JPanel(new GridLayout(0, 1, 0, 4));
    buttons.add(findButton);
    buttons.add(detailsButton);
    filters.add(buttons, buttonConstraints);

    contentPane.add(filters, BorderLayout.NORTH);
    contentPane.add(new JScrollPane(changesetsTable), BorderLayout.CENTER);
    contentPane.add(statusLabel, BorderLayout.SOUTH);
  }

  private static void addFilter(JPanel panel, String label, JTextField field, int row, int column, int width) {
    GridBagConstraints labelConstraints = new GridBagConstraints();
    labelConstraints.gridx = column;
    labelConstraints.gridy = row;
    labelConstraints.insets = new Insets(0, 0, 4, 8);
    labelConstraints.anchor = GridBagConstraints.WEST;
    panel.add(new JLabel(label), labelConstraints);

    GridBagConstraints fieldConstraints = new GridBagConstraints();
    fieldConstraints.gridx = column + 1;
    fieldConstraints.gridy = row;
    fieldConstraints.gridwidth = width;
    fieldConstraints.insets = new Insets(0, 0, 4, 0);
    fieldConstraints.fill = GridBagConstraints.HORIZONTAL;
    fieldConstraints.weightx = 1.0;
    panel.add(field, fieldConstraints);
  }

  private static void addRadio(JPanel panel, JRadioButton radioButton, int row) {
    GridBagConstraints constraints = new GridBagConstraints();
    constraints.gridx = 0;
    constraints.gridy = row;
    constraints.insets = new Insets(0, 0, 4, 8);
    constraints.anchor = GridBagConstraints.WEST;
    panel.add(radioButton, constraints);
  }

  private static void addRange(JPanel panel, JTextField fromField, JTextField toField, int row) {
    addFilter(panel, "From:", fromField, row, 1, 1);
    addFilter(panel, "To:", toField, row, 3, 1);
  }

  public interface Listener extends EventListener {
    void selectionChanged();
  }
}
