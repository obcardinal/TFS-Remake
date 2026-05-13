package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.application.Application;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.List;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import org.jetbrains.tfsIntegration.core.RestCommittedChangesMetadataQuery;
import org.jetbrains.tfsIntegration.core.RestCommittedChangesMetadataResult;
import org.jetbrains.tfsIntegration.core.RestCommittedChangesMetadataRow;
import org.jetbrains.tfsIntegration.core.RestCommittedChangesMetadataService;
import org.jetbrains.tfsIntegration.core.tfs.modern.PluginTfvcClientFactory;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerManagerRestService;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerUiModel;
import org.jetbrains.tfsIntegration.tfvc.PageRequest;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;

public final class RestCommittedChangesMetadataForm {
  private static final int DEFAULT_PAGE_SIZE = 100;
  private static final int MAX_PAGE_SIZE = 500;
  private static final int LAZY_LOAD_SCROLL_THRESHOLD_PX = 48;

  private final Project project;
  private final TfsServerManagerRestService serverService;
  private final MetadataServiceFactory metadataServiceFactory;
  private final DetailsDialogFactory detailsDialogFactory;
  private final JPanel contentPane;
  private final JComboBox<TfsServerUiModel> serverComboBox;
  private final JTextField pathField;
  private final JTextField authorField;
  private final JTextField fromChangesetField;
  private final JTextField toChangesetField;
  private final JTextField fromDateField;
  private final JTextField toDateField;
  private final JTextField pageSizeField;
  private final JButton refreshServersButton;
  private final JButton searchButton;
  private final JButton loadNextButton;
  private final JButton detailsButton;
  private final JTable rowsTable;
  private final RestCommittedChangesMetadataTableModel tableModel;
  private final JLabel statusLabel;

  private JScrollBar rowsVerticalBar;
  private URI lastServerUri;
  private String lastClientPath;
  private RestCommittedChangesMetadataQuery lastQuery;
  private PageRequest nextPageRequest;
  private boolean loadingPage;
  private boolean initialSearchScheduled;
  private int loadGeneration;

  public RestCommittedChangesMetadataForm(Project project) {
    this(
        project,
        new TfsServerManagerRestService(),
        new DefaultMetadataServiceFactory(),
        new DefaultDetailsDialogFactory());
  }

  RestCommittedChangesMetadataForm(Project project,
                                   TfsServerManagerRestService serverService,
                                   MetadataServiceFactory metadataServiceFactory,
                                   DetailsDialogFactory detailsDialogFactory) {
    this.project = project;
    this.serverService = serverService;
    this.metadataServiceFactory = metadataServiceFactory;
    this.detailsDialogFactory = detailsDialogFactory;
    this.contentPane = new JPanel(new BorderLayout(8, 8));
    this.serverComboBox = new JComboBox<TfsServerUiModel>();
    this.pathField = new JTextField("$/");
    this.authorField = new JTextField();
    this.fromChangesetField = new JTextField();
    this.toChangesetField = new JTextField();
    this.fromDateField = new JTextField();
    this.toDateField = new JTextField();
    this.pageSizeField = new JTextField(String.valueOf(DEFAULT_PAGE_SIZE));
    this.refreshServersButton = new JButton("Refresh servers");
    this.searchButton = new JButton("Search");
    this.loadNextButton = new JButton("Load next");
    this.detailsButton = new JButton("Details");
    this.rowsTable = new JTable();
    this.tableModel = new RestCommittedChangesMetadataTableModel();
    this.statusLabel = new JLabel("Select a configured TFS server and search TFVC changeset metadata.");
    buildUi();
    refreshServers(true);
  }

  public JComponent getContentPane() {
    return contentPane;
  }

  private void buildUi() {
    JPanel filters = new JPanel(new GridBagLayout());
    serverComboBox.setRenderer(new ServerRenderer());
    addFilter(filters, "Server:", serverComboBox, 0, 0, 3);
    addFilter(filters, "Path:", pathField, 1, 0, 3);
    addFilter(filters, "Author:", authorField, 2, 0, 3);
    addFilter(filters, "From changeset:", fromChangesetField, 3, 0, 1);
    addFilter(filters, "To changeset:", toChangesetField, 3, 2, 1);
    addFilter(filters, "From date:", fromDateField, 4, 0, 1);
    addFilter(filters, "To date:", toDateField, 4, 2, 1);
    addFilter(filters, "Page size:", pageSizeField, 5, 0, 1);

    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
    buttons.add(refreshServersButton);
    buttons.add(searchButton);
    buttons.add(loadNextButton);
    buttons.add(detailsButton);

    GridBagConstraints buttonConstraints = new GridBagConstraints();
    buttonConstraints.gridx = 0;
    buttonConstraints.gridy = 6;
    buttonConstraints.gridwidth = 4;
    buttonConstraints.insets = new Insets(4, 0, 0, 0);
    buttonConstraints.anchor = GridBagConstraints.WEST;
    filters.add(buttons, buttonConstraints);

    rowsTable.setModel(tableModel);
    rowsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    rowsTable.setAutoCreateRowSorter(true);
    rowsTable.getSelectionModel().addListSelectionListener(e -> updateButtons());

    refreshServersButton.addActionListener(e -> refreshServers(true));
    searchButton.addActionListener(e -> searchFirstPage());
    loadNextButton.addActionListener(e -> loadNextPage());
    detailsButton.addActionListener(e -> showSelectedDetails());
    serverComboBox.addActionListener(e -> updateButtons());

    JScrollPane rowsScrollPane = new JScrollPane(rowsTable);
    installLazyLoadOnScroll(rowsScrollPane);

    contentPane.add(filters, BorderLayout.NORTH);
    contentPane.add(rowsScrollPane, BorderLayout.CENTER);
    contentPane.add(statusLabel, BorderLayout.SOUTH);
    updateButtons();
  }

  private void installLazyLoadOnScroll(JScrollPane scrollPane) {
    final JScrollBar verticalBar = scrollPane.getVerticalScrollBar();
    rowsVerticalBar = verticalBar;
    verticalBar.addAdjustmentListener(e -> maybeLoadNextPageOnScroll(verticalBar));
    scrollPane.getViewport().addChangeListener(e -> maybeLoadNextPageOnScroll(verticalBar));
  }

  private void maybeLoadNextPageOnScroll(JScrollBar verticalBar) {
    if (loadingPage || nextPageRequest == null) {
      return;
    }
    int remainingPixels = verticalBar.getMaximum() - verticalBar.getVisibleAmount() - verticalBar.getValue();
    if (remainingPixels <= LAZY_LOAD_SCROLL_THRESHOLD_PX) {
      loadNextPage();
    }
  }

  private void refreshServers(boolean autoSearch) {
    List<TfsServerUiModel> servers = serverService.listConfiguredServers();
    DefaultComboBoxModel<TfsServerUiModel> model = new DefaultComboBoxModel<TfsServerUiModel>();
    for (TfsServerUiModel server : servers) {
      model.addElement(server);
    }
    serverComboBox.setModel(model);
    tableModel.setRows(null);
    if (model.getSize() > 0) {
      serverComboBox.setSelectedIndex(0);
      statusLabel.setText("Loading latest TFVC changeset metadata...");
    } else {
      statusLabel.setText("No configured TFS servers are available for REST changeset metadata listing.");
    }
    nextPageRequest = null;
    lastServerUri = null;
    lastClientPath = null;
    lastQuery = null;
    updateButtons();
    if (autoSearch && model.getSize() > 0) {
      scheduleInitialSearch();
    }
  }

  private void scheduleInitialSearch() {
    if (initialSearchScheduled) {
      return;
    }
    initialSearchScheduled = true;
    SwingUtilities.invokeLater(new Runnable() {
      @Override
      public void run() {
        initialSearchScheduled = false;
        if (selectedServer() != null && tableModel.getRowCount() == 0 && !loadingPage) {
          searchFirstPage();
        }
      }
    });
  }

  private void searchFirstPage() {
    TfsServerUiModel server = selectedServer();
    if (server == null) {
      Messages.showErrorDialog(project, "Select a configured TFS server first.", "TFVC REST Changesets");
      return;
    }
    try {
      int pageSize = parsePageSize();
      String clientPath = normalizedPath(pathField.getText());
      RestCommittedChangesMetadataQuery query = new RestCommittedChangesMetadataQuery()
          .itemPath(clientPath)
          .author(authorField.getText())
          .fromChangesetId(parseOptionalChangesetId(fromChangesetField.getText(), "From changeset"))
          .toChangesetId(parseOptionalChangesetId(toChangesetField.getText(), "To changeset"))
          .fromDate(parseOptionalDate(fromDateField.getText(), "From date", false))
          .toDate(parseOptionalDate(toDateField.getText(), "To date", true))
          .orderBy("id desc");
      loadPage(server.getServerUri(), clientPath, query, PageRequest.first(pageSize), false);
    } catch (InputException e) {
      Messages.showErrorDialog(project, e.getMessage(), "TFVC REST Changesets");
    }
  }

  private void loadNextPage() {
    if (loadingPage || nextPageRequest == null || lastServerUri == null || lastClientPath == null || lastQuery == null) {
      return;
    }
    loadPage(lastServerUri, lastClientPath, lastQuery, nextPageRequest, true);
  }

  private void loadPage(URI serverUri,
                        String clientPath,
                        RestCommittedChangesMetadataQuery query,
                        PageRequest pageRequest,
                        boolean appendRows) {
    if (loadingPage) {
      return;
    }
    loadingPage = true;
    statusLabel.setText(appendRows ? "Loading next TFVC changeset metadata page..." : "Loading latest TFVC changeset metadata...");
    updateButtons();
    final int generation = ++loadGeneration;
    Runnable loader = new Runnable() {
      @Override
      public void run() {
        RestCommittedChangesMetadataResult result = loadPageInBackground(serverUri, clientPath, query, pageRequest);
        SwingUtilities.invokeLater(new Runnable() {
          @Override
          public void run() {
            applyLoadedPage(generation, serverUri, clientPath, query, result, appendRows);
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

  private RestCommittedChangesMetadataResult loadPageInBackground(URI serverUri,
                                                                  String clientPath,
                                                                  RestCommittedChangesMetadataQuery query,
                                                                  PageRequest pageRequest) {
    try {
      RestCommittedChangesMetadataService service = metadataServiceFactory.create(serverUri, clientPath);
      return service.list(query, pageRequest);
    } catch (RuntimeException e) {
      String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
      return RestCommittedChangesMetadataResult.error(
          "TFVC REST changeset metadata loading failed: " + message,
          message);
    }
  }

  private void applyLoadedPage(int generation,
                               URI serverUri,
                               String clientPath,
                               RestCommittedChangesMetadataQuery query,
                               RestCommittedChangesMetadataResult result,
                               boolean appendRows) {
    if (generation != loadGeneration) {
      return;
    }
    try {
      if (appendRows) {
        tableModel.addRows(result.getRows());
      } else {
        tableModel.setRows(result.getRows());
      }
      lastServerUri = serverUri;
      lastClientPath = clientPath;
      lastQuery = query;
      nextPageRequest = result.hasMore() ? result.getNextPageRequest() : null;
      statusLabel.setText(result.getMessage());
      if (!result.isSuccess()) {
        Messages.showErrorDialog(project, result.getMessage(), titleFor(result.getKind()));
      }
    } finally {
      loadingPage = false;
      updateButtons();
      scheduleLazyLoadCheck();
    }
  }

  private void scheduleLazyLoadCheck() {
    if (rowsVerticalBar == null || nextPageRequest == null) {
      return;
    }
    SwingUtilities.invokeLater(new Runnable() {
      @Override
      public void run() {
        maybeLoadNextPageOnScroll(rowsVerticalBar);
      }
    });
  }

  private void showSelectedDetails() {
    RestCommittedChangesMetadataRow row = selectedRow();
    if (row == null || lastServerUri == null || lastClientPath == null || row.getChangesetId() <= 0) {
      return;
    }
    detailsDialogFactory.show(project, lastServerUri, lastClientPath, row.getChangesetId());
  }

  private RestCommittedChangesMetadataRow selectedRow() {
    int row = rowsTable.getSelectedRow();
    if (row < 0) {
      return null;
    }
    return tableModel.rowAt(rowsTable.convertRowIndexToModel(row));
  }

  private TfsServerUiModel selectedServer() {
    Object item = serverComboBox.getSelectedItem();
    return item instanceof TfsServerUiModel ? (TfsServerUiModel)item : null;
  }

  private int parsePageSize() throws InputException {
    String text = pageSizeField.getText() == null ? "" : pageSizeField.getText().trim();
    if (text.isEmpty()) {
      return DEFAULT_PAGE_SIZE;
    }
    try {
      int value = Integer.parseInt(text);
      if (value < 1 || value > MAX_PAGE_SIZE) {
        throw new InputException("Page size must be between 1 and " + MAX_PAGE_SIZE + ".");
      }
      return value;
    } catch (NumberFormatException e) {
      throw new InputException("Page size must be a number.");
    }
  }

  private static Integer parseOptionalChangesetId(String text, String label) throws InputException {
    String value = text == null ? "" : text.trim();
    if (value.isEmpty()) {
      return null;
    }
    try {
      int id = Integer.parseInt(value);
      if (id <= 0) {
        throw new InputException(label + " must be a positive changeset id.");
      }
      return Integer.valueOf(id);
    } catch (NumberFormatException e) {
      throw new InputException(label + " must be a number.");
    }
  }

  private static String normalizedPath(String text) {
    String value = text == null ? "" : text.trim();
    return value.isEmpty() ? "$/" : value;
  }

  static Instant parseOptionalDate(String text, String label, boolean endOfDay) throws InputException {
    String value = text == null ? "" : text.trim();
    if (value.isEmpty()) {
      return null;
    }
    try {
      if (value.indexOf('T') >= 0) {
        return Instant.parse(value);
      }
      LocalDate date = LocalDate.parse(value);
      if (endOfDay) {
        return date.plusDays(1).atStartOfDay(ZoneOffset.UTC).minusNanos(1).toInstant();
      }
      return date.atStartOfDay(ZoneOffset.UTC).toInstant();
    } catch (DateTimeParseException e) {
      throw new InputException(label + " must use yyyy-mm-dd or an ISO-8601 instant.");
    }
  }

  private void updateButtons() {
    boolean hasServer = selectedServer() != null;
    searchButton.setEnabled(hasServer && !loadingPage);
    loadNextButton.setEnabled(hasServer && !loadingPage && nextPageRequest != null);
    RestCommittedChangesMetadataRow row = selectedRow();
    detailsButton.setEnabled(hasServer && lastServerUri != null && row != null && row.getChangesetId() > 0);
  }

  private static String titleFor(RestCommittedChangesMetadataResult.Kind kind) {
    if (kind == RestCommittedChangesMetadataResult.Kind.AUTHENTICATION_FAILED) {
      return "Authentication Failed";
    }
    if (kind == RestCommittedChangesMetadataResult.Kind.PERMISSION_DENIED) {
      return "Permission Denied";
    }
    if (kind == RestCommittedChangesMetadataResult.Kind.NOT_FOUND) {
      return "Changesets Not Found";
    }
    if (kind == RestCommittedChangesMetadataResult.Kind.UNSUPPORTED ||
        kind == RestCommittedChangesMetadataResult.Kind.NO_CLIENT) {
      return "Unsupported REST Changesets";
    }
    return "TFVC REST Changesets";
  }

  private static void addFilter(JPanel panel, String label, JComponent field, int row, int column, int width) {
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
    fieldConstraints.insets = new Insets(0, 0, 4, 8);
    fieldConstraints.fill = GridBagConstraints.HORIZONTAL;
    fieldConstraints.weightx = 1.0;
    panel.add(field, fieldConstraints);
  }

  interface MetadataServiceFactory {
    RestCommittedChangesMetadataService create(URI serverUri, String clientPath);
  }

  interface DetailsDialogFactory {
    void show(Project project, URI serverUri, String clientPath, int changesetId);
  }

  private static final class DefaultMetadataServiceFactory implements MetadataServiceFactory {
    @Override
    public RestCommittedChangesMetadataService create(URI serverUri, String clientPath) {
      TfvcClient client = serverUri == null ? null : new PluginTfvcClientFactory(serverUri).clientForPath(clientPath);
      return new RestCommittedChangesMetadataService(client);
    }
  }

  private static final class DefaultDetailsDialogFactory implements DetailsDialogFactory {
    @Override
    public void show(Project project, URI serverUri, String clientPath, int changesetId) {
      new RestChangesetDetailsDialog(project, serverUri, clientPath, changesetId).show();
    }
  }

  private static final class ServerRenderer extends DefaultListCellRenderer {
    @Override
    public Component getListCellRendererComponent(JList<?> list,
                                                  Object value,
                                                  int index,
                                                  boolean isSelected,
                                                  boolean cellHasFocus) {
      Component component = super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
      if (value instanceof TfsServerUiModel) {
        TfsServerUiModel server = (TfsServerUiModel)value;
        setText(server.getPresentableUri() + " (" + server.getAuthStatus().getDisplayText() + ")");
      }
      return component;
    }
  }

  static final class InputException extends Exception {
    private InputException(String message) {
      super(message);
    }
  }
}
