package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.application.Application;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.table.AbstractTableModel;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.RestTfvcWorkspaceMapping;
import org.jetbrains.tfsIntegration.core.RestTfvcWorkspaceMappingStore;
import org.jetbrains.tfsIntegration.core.tfs.modern.RestTfsServerConfiguration;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerConnectionTestResult;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerManagerRestService;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerUiModel;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;

public final class RestTfsServerManagerForm {
  private final Project project;
  private final TfsServerManagerRestService service;
  private final List<RestTfvcWorkspaceMapping> workspaceMappings;
  private final JPanel contentPane;
  private final ServerTableModel tableModel;
  private final JTable serverTable;
  private final JButton addServerButton;
  private final JButton editServerButton;
  private final JButton removeServerButton;
  private final JButton testConnectionButton;
  private final JButton createWorkspaceButton;
  private final JButton editWorkspaceButton;
  private final JButton deleteWorkspaceButton;

  public RestTfsServerManagerForm(@Nullable Project project) {
    this(project, new TfsServerManagerRestService(), null);
  }

  public RestTfsServerManagerForm(@Nullable Project project,
                                  @Nullable List<RestTfvcWorkspaceMapping> mappings) {
    this(project, new TfsServerManagerRestService(), mappings);
  }

  RestTfsServerManagerForm(@Nullable Project project, TfsServerManagerRestService service) {
    this(project, service, null);
  }

  RestTfsServerManagerForm(@Nullable Project project,
                           TfsServerManagerRestService service,
                           @Nullable List<RestTfvcWorkspaceMapping> mappings) {
    this.project = project;
    this.service = service;
    this.workspaceMappings = RestTfvcWorkspaceMappingStore.copyMappings(mappings);
    this.contentPane = new JPanel(new BorderLayout(8, 8));
    this.tableModel = new ServerTableModel(service.listConfiguredServers());
    this.serverTable = new JTable(tableModel);
    this.addServerButton = new JButton("Add server");
    this.editServerButton = new JButton("Edit server");
    this.removeServerButton = new JButton("Remove server");
    this.testConnectionButton = new JButton("Test REST connection");
    this.createWorkspaceButton = new JButton("Add local mapping...");
    this.editWorkspaceButton = new JButton("Edit local mapping...");
    this.deleteWorkspaceButton = new JButton("Remove local mapping");
    buildUi();
  }

  public JPanel getContentPane() {
    return contentPane;
  }

  public List<RestTfvcWorkspaceMapping> getWorkspaceMappings() {
    return RestTfvcWorkspaceMappingStore.copyMappings(workspaceMappings);
  }

  RestTfvcWorkspaceMappingValidationResult validateMappings() {
    return RestTfvcWorkspaceMappingValidator.validateMappings(workspaceMappings);
  }

  boolean repairDuplicateActiveMappings() {
    RestTfvcWorkspaceMappingValidationResult result = validateMappings();
    if (!result.isRecoverableDuplicateState()) {
      return false;
    }
    workspaceMappings.clear();
    workspaceMappings.addAll(RestTfvcWorkspaceMappingValidator.deactivateDuplicateActiveLocalRoots(getWorkspaceMappings()));
    refreshMappings();
    return validateMappings().isValid();
  }

  boolean areWorkspaceMutationActionsEnabled() {
    return false;
  }

  int serverRowCountForTests() {
    return tableModel.getRowCount();
  }

  boolean isAddServerEnabledForTests() {
    return addServerButton.isEnabled();
  }

  boolean isEditServerEnabledForTests() {
    return editServerButton.isEnabled();
  }

  boolean isRemoveServerEnabledForTests() {
    return removeServerButton.isEnabled();
  }

  void setWorkspaceMappingsForTests(@Nullable List<RestTfvcWorkspaceMapping> mappings) {
    workspaceMappings.clear();
    workspaceMappings.addAll(RestTfvcWorkspaceMappingStore.copyMappings(mappings));
    tableModel.fireTableDataChanged();
    updateButtons();
  }

  void selectServerForTests(int row) {
    if (row >= 0 && row < tableModel.getRowCount()) {
      serverTable.setRowSelectionInterval(row, row);
    }
    updateButtons();
  }

  boolean isCreateWorkspaceEnabledForTests() {
    return createWorkspaceButton.isEnabled();
  }

  boolean isEditWorkspaceEnabledForTests() {
    return editWorkspaceButton.isEnabled();
  }

  boolean isDeleteWorkspaceEnabledForTests() {
    return deleteWorkspaceButton.isEnabled();
  }

  String workspaceStatusForTests(int row) {
    TfsServerUiModel server = tableModel.serverAt(row);
    return server == null ? "" : workspaceStatus(server);
  }

  private void buildUi() {
    JLabel intro = new JLabel(
        "<html>Configured TFS servers are read from plugin configuration. "
            + "Local mapping buttons manage explicit project-local REST mappings used by Local Changes, Repository, "
            + "and REST check-in paths; they do not create, update, or delete TFVC server workspaces.</html>");
    contentPane.add(intro, BorderLayout.NORTH);

    serverTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    serverTable.setFillsViewportHeight(true);
    serverTable.setPreferredScrollableViewportSize(new Dimension(760, 220));
    serverTable.getSelectionModel().addListSelectionListener(e -> updateButtons());
    contentPane.add(new JScrollPane(serverTable), BorderLayout.CENTER);

    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
    addServerButton.addActionListener(e -> addServer());
    editServerButton.addActionListener(e -> editServer());
    removeServerButton.addActionListener(e -> removeServer());
    buttons.add(addServerButton);
    buttons.add(editServerButton);
    buttons.add(removeServerButton);
    testConnectionButton.addActionListener(e -> testSelectedConnection());
    buttons.add(testConnectionButton);
    configureMappingButton(createWorkspaceButton);
    configureMappingButton(editWorkspaceButton);
    configureMappingButton(deleteWorkspaceButton);
    createWorkspaceButton.addActionListener(e -> addExplicitMapping());
    editWorkspaceButton.addActionListener(e -> editExplicitMapping());
    deleteWorkspaceButton.addActionListener(e -> removeExplicitMapping());
    buttons.add(createWorkspaceButton);
    buttons.add(editWorkspaceButton);
    buttons.add(deleteWorkspaceButton);
    contentPane.add(buttons, BorderLayout.SOUTH);
    updateButtons();
  }

  private void configureMappingButton(JButton button) {
    button.setToolTipText(
        "Manages explicit project-local REST mappings only; no TFVC server workspace mutation is performed.");
  }

  private void updateButtons() {
    TfsServerUiModel server = selectedServer();
    boolean selected = server != null;
    boolean hasMappings = selected && !mappingIndexesForServer(server).isEmpty();
    addServerButton.setEnabled(true);
    editServerButton.setEnabled(selected);
    removeServerButton.setEnabled(selected);
    testConnectionButton.setEnabled(selected);
    createWorkspaceButton.setEnabled(selected);
    editWorkspaceButton.setEnabled(hasMappings);
    deleteWorkspaceButton.setEnabled(hasMappings);
  }

  private TfsServerUiModel selectedServer() {
    int viewRow = serverTable.getSelectedRow();
    if (viewRow < 0) {
      return null;
    }
    int modelRow = serverTable.convertRowIndexToModel(viewRow);
    return tableModel.serverAt(modelRow);
  }

  private void testSelectedConnection() {
    final TfsServerUiModel selected = selectedServer();
    if (selected == null) {
      return;
    }
    testConnectionButton.setEnabled(false);
      Runnable tester = new Runnable() {
        @Override
        public void run() {
          final TfsServerConnectionTestResult result = runConnectionTest(selected);
          SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
            showConnectionTestResult(result);
          }
        });
      }
    };
    Application application = ApplicationManager.getApplication();
    if (application == null || application.isDisposed() || application.isDisposeInProgress()) {
      tester.run();
    } else {
      application.executeOnPooledThread(tester);
    }
  }

  TfsServerConnectionTestResult runConnectionTestForTests(TfsServerUiModel selected) {
    return runConnectionTest(selected);
  }

  private TfsServerConnectionTestResult runConnectionTest(TfsServerUiModel selected) {
    try {
      return service.testConnection(selected);
    } catch (RuntimeException e) {
      return TfsServerConnectionTestResult.failed("REST connection test failed: " + safeFailureMessage(e));
    }
  }

  private void showConnectionTestResult(TfsServerConnectionTestResult result) {
    updateButtons();
    if (result.isSuccess()) {
      Messages.showInfoMessage(project, result.getMessage(), result.getTitle());
    } else {
      Messages.showErrorDialog(project, result.getMessage(), result.getTitle());
    }
  }

  private void addServer() {
    RestTfsServerConfigurationDialog dialog = new RestTfsServerConfigurationDialog(project, null, true);
    if (!dialog.showAndGet()) {
      return;
    }
    RestTfsServerConfiguration configuration = dialog.getConfiguration();
    if (tableModel.indexOfServer(configuration.getServerUri()) >= 0) {
      Messages.showErrorDialog(project, "A TFS server with this URI is already configured.", "Add TFS Server");
      return;
    }
    try {
      service.saveServer(configuration);
    } catch (RuntimeException e) {
      Messages.showErrorDialog(project, safeFailureMessage(e), "Add TFS Server");
      return;
    }
    refreshServers(configuration.getServerUri());
  }

  private void editServer() {
    TfsServerUiModel selected = selectedServer();
    if (selected == null) {
      return;
    }
    RestTfsServerConfiguration initial = service.getServerConfiguration(selected.getServerUri());
    RestTfsServerConfigurationDialog dialog = new RestTfsServerConfigurationDialog(project, initial, false);
    if (!dialog.showAndGet()) {
      return;
    }
    RestTfsServerConfiguration configuration = dialog.getConfiguration();
    int existing = tableModel.indexOfServer(configuration.getServerUri());
    if (existing >= 0 && !sameServer(selected.getServerUri(), configuration.getServerUri())) {
      Messages.showErrorDialog(project, "A TFS server with this URI is already configured.", "Edit TFS Server");
      return;
    }
    boolean uriChanged = !sameServer(selected.getServerUri(), configuration.getServerUri());
    try {
      if (uriChanged) {
        service.replaceServer(selected.getServerUri(), configuration);
      } else {
        service.saveServer(configuration);
      }
    } catch (RuntimeException e) {
      Messages.showErrorDialog(project, safeFailureMessage(e), "Edit TFS Server");
      return;
    }
    if (uriChanged) {
      retargetMappings(selected.getServerUri(), configuration.getServerUri());
    }
    refreshServers(configuration.getServerUri());
  }

  private void removeServer() {
    TfsServerUiModel selected = selectedServer();
    if (selected == null) {
      return;
    }
    if (Messages.showYesNoDialog(
        project,
        "Remove the selected TFS server configuration? This also removes explicit local REST mappings for that server. No TFVC server workspace will be changed.",
        "Remove TFS Server",
        Messages.getQuestionIcon()) != Messages.YES) {
      return;
    }
    URI serverUri = selected.getServerUri();
    try {
      service.removeServer(serverUri);
    } catch (RuntimeException e) {
      Messages.showErrorDialog(project, safeFailureMessage(e), "Remove TFS Server");
      return;
    }
    removeMappingsForServer(serverUri);
    refreshServers(null);
  }

  private void addExplicitMapping() {
    TfsServerUiModel server = selectedServer();
    if (server == null) {
      return;
    }
    RestTfvcWorkspaceMapping initial = new RestTfvcWorkspaceMapping(
        server.getServerUri().toString(),
        "",
        "",
        defaultLocalPath(),
        true);
    RestTfvcWorkspaceMappingEditorDialog dialog = new RestTfvcWorkspaceMappingEditorDialog(project, initial);
    if (dialog.showAndGet()) {
      RestTfvcWorkspaceMapping mapping = RestTfvcWorkspaceMappingValidator.normalize(dialog.getMapping());
      List<RestTfvcWorkspaceMapping> candidate =
          RestTfvcWorkspaceMappingValidator.deactivateActiveLocalRootConflicts(getWorkspaceMappings(), mapping);
      candidate.add(mapping);
      if (replaceMappingsIfValid(candidate, "Add REST Mapping")) {
        refreshMappings();
      }
    }
  }

  private void editExplicitMapping() {
    TfsServerUiModel server = selectedServer();
    if (server == null) {
      return;
    }
    List<Integer> indexes = mappingIndexesForServer(server);
    if (indexes.size() == 1) {
      int index = indexes.get(0);
      RestTfvcWorkspaceMappingEditorDialog dialog =
          new RestTfvcWorkspaceMappingEditorDialog(project, workspaceMappings.get(index));
      if (dialog.showAndGet()) {
        RestTfvcWorkspaceMapping mapping = RestTfvcWorkspaceMappingValidator.normalize(dialog.getMapping());
        List<RestTfvcWorkspaceMapping> candidate = getWorkspaceMappings();
        candidate.remove(index);
        candidate = RestTfvcWorkspaceMappingValidator.deactivateActiveLocalRootConflicts(candidate, mapping);
        candidate.add(Math.min(index, candidate.size()), mapping);
        if (replaceMappingsIfValid(candidate, "Edit REST Mapping")) {
          refreshMappings();
        }
      }
    } else if (!indexes.isEmpty()) {
      editAllMappings();
    }
  }

  private void removeExplicitMapping() {
    TfsServerUiModel server = selectedServer();
    if (server == null) {
      return;
    }
    List<Integer> indexes = mappingIndexesForServer(server);
    if (indexes.size() == 1) {
      int index = indexes.get(0);
      if (Messages.showYesNoDialog(
          project,
          "Remove the selected explicit local REST mapping? No TFVC server workspace will be changed.",
          "Remove REST Mapping",
          Messages.getQuestionIcon()) == Messages.YES) {
        workspaceMappings.remove(index);
        refreshMappings();
      }
    } else if (!indexes.isEmpty()) {
      editAllMappings();
    }
  }

  private void editAllMappings() {
    RestTfvcWorkspaceMappingDialog dialog = new RestTfvcWorkspaceMappingDialog(project, workspaceMappings);
    if (dialog.showAndGet()) {
      workspaceMappings.clear();
      workspaceMappings.addAll(RestTfvcWorkspaceMappingStore.copyMappings(dialog.getMappings()));
      refreshMappings();
    }
  }

  private boolean replaceMappingsIfValid(List<RestTfvcWorkspaceMapping> candidate, String title) {
    RestTfvcWorkspaceMappingValidationResult result =
        RestTfvcWorkspaceMappingValidator.validateMappings(candidate);
    if (!result.isValid() && result.isRecoverableDuplicateState()) {
      candidate = RestTfvcWorkspaceMappingValidator.deactivateDuplicateActiveLocalRoots(candidate);
      result = RestTfvcWorkspaceMappingValidator.validateMappings(candidate);
    }
    if (!result.isValid()) {
      Messages.showErrorDialog(project, result.getMessage(), title);
      return false;
    }
    workspaceMappings.clear();
    workspaceMappings.addAll(RestTfvcWorkspaceMappingStore.copyMappings(candidate));
    return true;
  }

  private void refreshMappings() {
    tableModel.fireTableDataChanged();
    updateButtons();
  }

  private void refreshServers(@Nullable URI selectUri) {
    tableModel.setServers(service.listConfiguredServers());
    if (selectUri != null) {
      int row = tableModel.indexOfServer(selectUri);
      if (row >= 0) {
        int viewRow = serverTable.convertRowIndexToView(row);
        serverTable.setRowSelectionInterval(viewRow, viewRow);
      }
    }
    updateButtons();
  }

  private void retargetMappings(URI oldUri, URI newUri) {
    String oldKey = normalizeServerUri(oldUri.toString());
    for (RestTfvcWorkspaceMapping mapping : workspaceMappings) {
      if (mapping != null && oldKey.equals(normalizeServerUri(mapping.getServerUri()))) {
        mapping.setServerUri(newUri.toString());
      }
    }
  }

  private void removeMappingsForServer(URI serverUri) {
    String serverKey = normalizeServerUri(serverUri.toString());
    for (int i = workspaceMappings.size() - 1; i >= 0; i--) {
      RestTfvcWorkspaceMapping mapping = workspaceMappings.get(i);
      if (mapping != null && serverKey.equals(normalizeServerUri(mapping.getServerUri()))) {
        workspaceMappings.remove(i);
      }
    }
  }

  private List<Integer> mappingIndexesForServer(TfsServerUiModel server) {
    List<Integer> result = new ArrayList<Integer>();
    if (server == null) {
      return result;
    }
    String selectedUri = normalizeServerUri(server.getServerUri().toString());
    for (int i = 0; i < workspaceMappings.size(); i++) {
      RestTfvcWorkspaceMapping mapping = workspaceMappings.get(i);
      if (mapping != null && selectedUri.equals(normalizeServerUri(mapping.getServerUri()))) {
        result.add(i);
      }
    }
    return result;
  }

  private String workspaceStatus(TfsServerUiModel server) {
    List<Integer> indexes = mappingIndexesForServer(server);
    if (indexes.isEmpty()) {
      return "No explicit local mappings configured. Use Add local mapping to fix Local Changes/Repository mapping.";
    }
    int active = 0;
    for (Integer index : indexes) {
      RestTfvcWorkspaceMapping mapping = workspaceMappings.get(index);
      if (mapping != null && mapping.isActive()) {
        active++;
      }
    }
    if (indexes.size() == 1) {
      return active == 1
          ? "1 explicit local mapping configured."
          : "1 explicit local mapping configured (inactive).";
    }
    return indexes.size() + " explicit local mappings configured (" + active + " active).";
  }

  private String defaultLocalPath() {
    return project == null || project.getBasePath() == null ? "" : project.getBasePath();
  }

  private static String normalizeServerUri(String value) {
    if (value == null) {
      return "";
    }
    String result = value.trim();
    while (result.endsWith("/") && result.length() > "https://x".length()) {
      result = result.substring(0, result.length() - 1);
    }
    return result.toLowerCase(java.util.Locale.ROOT);
  }

  private static boolean sameServer(URI left, URI right) {
    return left != null && right != null && normalizeServerUri(left.toString()).equals(normalizeServerUri(right.toString()));
  }

  private static String safeFailureMessage(RuntimeException error) {
    if (error == null || error.getMessage() == null || error.getMessage().trim().isEmpty()) {
      return "Unexpected failure.";
    }
    return SecretRedactor.redact(error.getMessage());
  }

  private final class ServerTableModel extends AbstractTableModel {
    private final String[] columns = {
        "Server",
        "Auth",
        "Stored credentials",
        "Proxy",
        "Workspaces"
    };

    private final List<TfsServerUiModel> servers;

    private ServerTableModel(List<TfsServerUiModel> servers) {
      this.servers = servers == null
          ? new ArrayList<TfsServerUiModel>()
          : new ArrayList<TfsServerUiModel>(servers);
    }

    private void setServers(List<TfsServerUiModel> values) {
      servers.clear();
      if (values != null) {
        servers.addAll(values);
      }
      fireTableDataChanged();
    }

    @Override
    public int getRowCount() {
      return servers.size();
    }

    @Override
    public int getColumnCount() {
      return columns.length;
    }

    @Override
    public String getColumnName(int column) {
      return columns[column];
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
      TfsServerUiModel server = servers.get(rowIndex);
      switch (columnIndex) {
        case 0:
          return server.getPresentableUri();
        case 1:
          return server.getAuthStatus().getDisplayText();
        case 2:
          return server.getAuthStatus().isStoredCredentialsPresent()
              ? (server.getAuthStatus().isPasswordPresent() ? "Configured" : "Configured without stored password")
              : "None";
        case 3:
          return server.getProxyStatusText();
        case 4:
          return RestTfsServerManagerForm.this.workspaceStatus(server);
        default:
          return "";
      }
    }

    @Override
    public boolean isCellEditable(int rowIndex, int columnIndex) {
      return false;
    }

    TfsServerUiModel serverAt(int row) {
      if (row < 0 || row >= servers.size()) {
        return null;
      }
      return servers.get(row);
    }

    int indexOfServer(URI serverUri) {
      if (serverUri == null) {
        return -1;
      }
      String serverKey = normalizeServerUri(serverUri.toString());
      for (int i = 0; i < servers.size(); i++) {
        if (serverKey.equals(normalizeServerUri(servers.get(i).getServerUri().toString()))) {
          return i;
        }
      }
      return -1;
    }
  }
}
