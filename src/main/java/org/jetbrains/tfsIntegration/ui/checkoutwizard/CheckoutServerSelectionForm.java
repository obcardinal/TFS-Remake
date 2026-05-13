package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import com.intellij.util.EventDispatcher;
import com.intellij.util.ui.UIUtil;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.EventListener;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.event.ChangeEvent;
import javax.swing.table.AbstractTableModel;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerConnectionTestResult;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerManagerRestService;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerUiModel;

public final class CheckoutServerSelectionForm {
  private final TfsServerManagerRestService service;
  private final EventDispatcher<Listener> dispatcher;
  private final JPanel contentPane;
  private final ServerTableModel tableModel;
  private final JTable serverTable;
  private final JLabel messageLabel;
  private final JButton testConnectionButton;

  public CheckoutServerSelectionForm() {
    this(new TfsServerManagerRestService());
  }

  CheckoutServerSelectionForm(TfsServerManagerRestService service) {
    this.service = service;
    this.dispatcher = EventDispatcher.create(Listener.class);
    this.contentPane = new JPanel(new BorderLayout(8, 8));
    this.tableModel = new ServerTableModel(service.listConfiguredServers());
    this.serverTable = new JTable(tableModel);
    this.messageLabel = new JLabel();
    this.testConnectionButton = new JButton("Test REST connection");
    buildUi();
  }

  public JComponent getContentPane() {
    return contentPane;
  }

  public JComponent getPreferredFocusedComponent() {
    return serverTable;
  }

  public void addListener(Listener listener) {
    dispatcher.addListener(listener);
  }

  public TfsServerUiModel getSelectedServer() {
    int row = serverTable.getSelectedRow();
    if (row < 0) {
      return null;
    }
    return tableModel.serverAt(serverTable.convertRowIndexToModel(row));
  }

  public TfsServerConnectionTestResult testSelectedConnection() {
    TfsServerConnectionTestResult result = service.testConnection(getSelectedServer());
    setMessage(result.getMessage(), !result.isSuccess());
    return result;
  }

  String getMessageText() {
    return messageLabel.getText();
  }

  private void buildUi() {
    JLabel intro = new JLabel(
        "<html>Select a configured TFS server. This REST-only checkout flow validates the server "
            + "with a read-only REST probe and does not create workspaces or run get latest.</html>");
    contentPane.add(intro, BorderLayout.NORTH);

    serverTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    serverTable.setFillsViewportHeight(true);
    serverTable.setPreferredScrollableViewportSize(new Dimension(740, 180));
    serverTable.getSelectionModel().addListSelectionListener(e -> {
      updateButtons();
      dispatcher.getMulticaster().selectionChanged();
    });
    contentPane.add(new JScrollPane(serverTable), BorderLayout.CENTER);

    JPanel south = new JPanel(new BorderLayout(8, 8));
    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
    testConnectionButton.addActionListener(e -> testSelectedConnection());
    buttons.add(testConnectionButton);
    south.add(buttons, BorderLayout.NORTH);
    messageLabel.setIcon(UIUtil.getBalloonWarningIcon());
    south.add(messageLabel, BorderLayout.CENTER);
    contentPane.add(south, BorderLayout.SOUTH);

    if (tableModel.getRowCount() > 0) {
      serverTable.setRowSelectionInterval(0, 0);
    }
    setMessage(CheckoutRestUnsupportedMessages.WORKSPACE_SELECTION_UNAVAILABLE
        + " Server path browsing is available in the next read-only REST step.", true);
    updateButtons();
  }

  private void setMessage(String text, boolean error) {
    messageLabel.setText(text);
    messageLabel.setVisible(text != null && !text.isEmpty());
    messageLabel.setIcon(error ? UIUtil.getBalloonWarningIcon() : TfsTreeMessageIcons.EMPTY_ICON);
  }

  private void updateButtons() {
    testConnectionButton.setEnabled(getSelectedServer() != null);
  }

  public interface Listener extends EventListener {
    void selectionChanged();
  }

  private static final class TfsTreeMessageIcons {
    private static final javax.swing.Icon EMPTY_ICON =
        com.intellij.util.ui.EmptyIcon.create(0, UIUtil.getBalloonWarningIcon().getIconHeight());

    private TfsTreeMessageIcons() {
    }
  }

  private static final class ServerTableModel extends AbstractTableModel {
    private static final String[] COLUMNS = {"Server", "Auth", "Stored credentials", "Workspaces"};
    private final List<TfsServerUiModel> servers;

    private ServerTableModel(List<TfsServerUiModel> servers) {
      this.servers = servers == null
          ? new ArrayList<TfsServerUiModel>()
          : new ArrayList<TfsServerUiModel>(servers);
    }

    @Override
    public int getRowCount() {
      return servers.size();
    }

    @Override
    public int getColumnCount() {
      return COLUMNS.length;
    }

    @Override
    public String getColumnName(int column) {
      return COLUMNS[column];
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
          return CheckoutRestUnsupportedMessages.WORKSPACE_SELECTION_UNAVAILABLE;
        default:
          return "";
      }
    }

    @Override
    public boolean isCellEditable(int rowIndex, int columnIndex) {
      return false;
    }

    private TfsServerUiModel serverAt(int row) {
      return row >= 0 && row < servers.size() ? servers.get(row) : null;
    }
  }
}
