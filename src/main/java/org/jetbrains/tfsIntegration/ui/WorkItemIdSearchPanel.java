package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.VcsException;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.CheckinWorkItemAction;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.core.tfs.TfsExecutionUtil;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItem;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public final class WorkItemIdSearchPanel extends JPanel {
  public interface Target {
    Project getProject();

    ServerInfo getServer() throws TfsException;

    void applySearchResult(ServerInfo server, WorkItemsQueryResult result) throws TfsException;

    void selectWorkItem(ServerInfo server, WorkItem workItem) throws TfsException;

    void refreshWorkItems() throws TfsException;
  }

  private final Target myTarget;
  private final JTextField mySearchField;
  private final JButton mySearchButton;
  private final JLabel myStatusLabel;
  private final DefaultListModel<WorkItem> myResultsModel;
  private final JList<WorkItem> myResultsList;
  private boolean mySearchEnabled = true;
  private boolean myApplyingResult;
  private ServerInfo myResultServer;

  public WorkItemIdSearchPanel(String labelText, Target target) {
    super(new BorderLayout(4, 4));
    if (labelText == null) {
      throw new IllegalArgumentException("labelText must not be null.");
    }
    if (target == null) {
      throw new IllegalArgumentException("target must not be null.");
    }
    myTarget = target;
    mySearchField = new JTextField(10);
    mySearchButton = new JButton("Find");
    myStatusLabel = new JLabel(" ");
    myResultsModel = new DefaultListModel<WorkItem>();
    myResultsList = new JList<WorkItem>(myResultsModel);
    myResultsList.setVisibleRowCount(2);
    myResultsList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    myResultsList.setCellRenderer(new WorkItemCellRenderer());
    myResultsList.addListSelectionListener(new ListSelectionListener() {
      @Override
      public void valueChanged(ListSelectionEvent e) {
        if (!e.getValueIsAdjusting()) {
          selectVisibleWorkItem();
        }
      }
    });

    JPanel searchRow = new JPanel(new BorderLayout(4, 0));
    searchRow.add(new JLabel(labelText), BorderLayout.WEST);
    searchRow.add(mySearchField, BorderLayout.CENTER);
    searchRow.add(mySearchButton, BorderLayout.EAST);
    add(searchRow, BorderLayout.NORTH);
    add(new JScrollPane(myResultsList), BorderLayout.CENTER);
    add(myStatusLabel, BorderLayout.SOUTH);

    ActionListener searchAction = new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        search();
      }
    };
    mySearchField.addActionListener(searchAction);
    mySearchButton.addActionListener(searchAction);
  }

  public static CheckinWorkItemAction defaultCheckinAction(WorkItem workItem) {
    if (workItem == null) {
      throw new IllegalArgumentException("workItem must not be null.");
    }
    return workItem.isActionPossible(CheckinWorkItemAction.Resolve)
        ? CheckinWorkItemAction.Resolve
        : CheckinWorkItemAction.Associate;
  }

  public void setSearchEnabled(boolean enabled) {
    mySearchEnabled = enabled;
    mySearchField.setEnabled(enabled);
    mySearchButton.setEnabled(enabled);
    myResultsList.setEnabled(enabled);
    if (!enabled) {
      myStatusLabel.setText("Work item search is available after TFS check-in validation.");
    }
  }

  public void clearResults() {
    myApplyingResult = true;
    try {
      myResultServer = null;
      myResultsModel.clear();
      myStatusLabel.setText(" ");
    } finally {
      myApplyingResult = false;
    }
  }

  private void search() {
    if (!mySearchEnabled) {
      myStatusLabel.setText("Work item search is not available yet.");
      return;
    }
    final Integer id = parseWorkItemId(mySearchField.getText());
    if (id == null) {
      myStatusLabel.setText("Enter a positive numeric work item ID.");
      return;
    }

    final ServerInfo server;
    try {
      server = myTarget.getServer();
    } catch (TfsException e) {
      myStatusLabel.setText(message(e, "Cannot resolve TFS server for work item search."));
      return;
    }

    setBusy(true);
    myStatusLabel.setText("Searching work item #" + id + "...");
    TfsExecutionUtil.ResultWithError<WorkItemsQueryResult> result =
        TfsExecutionUtil.executeInBackground("Find Work Item", myTarget.getProject(),
            new TfsExecutionUtil.Process<WorkItemsQueryResult>() {
              @Override
              public WorkItemsQueryResult run() throws TfsException, VcsException {
                return WorkItemIdSearch.query(server, id.intValue(), myTarget.getProject(), "Find Work Item");
              }
            });
    setBusy(false);
    if (result.cancelled) {
      myStatusLabel.setText("Work item search was cancelled.");
      return;
    }
    if (result.showDialogIfError("Find Work Item")) {
      myStatusLabel.setText("Work item search failed.");
      return;
    }
    WorkItemsQueryResult queryResult = result.result;
    if (queryResult == null || queryResult.getWorkItems().isEmpty()) {
      clearResults();
      myStatusLabel.setText("No work item #" + id + " found.");
      return;
    }
    applySearchResult(server, queryResult);
  }

  private void applySearchResult(ServerInfo server, WorkItemsQueryResult result) {
    myApplyingResult = true;
    try {
      myTarget.applySearchResult(server, result);
      myResultServer = server;
      myResultsModel.clear();
      for (WorkItem workItem : result.getWorkItems()) {
        myResultsModel.addElement(workItem);
      }
      myResultsList.setSelectedIndex(0);
      WorkItem selected = myResultsList.getSelectedValue();
      if (selected != null) {
        myTarget.selectWorkItem(server, selected);
        myStatusLabel.setText("Selected work item #" + selected.getId() + ".");
      }
      myTarget.refreshWorkItems();
    } catch (TfsException e) {
      myStatusLabel.setText(message(e, "Cannot apply work item search result."));
    } finally {
      myApplyingResult = false;
    }
  }

  private void selectVisibleWorkItem() {
    if (myApplyingResult || myResultServer == null) {
      return;
    }
    WorkItem selected = myResultsList.getSelectedValue();
    if (selected == null) {
      return;
    }
    try {
      myTarget.selectWorkItem(myResultServer, selected);
      myTarget.refreshWorkItems();
      myStatusLabel.setText("Selected work item #" + selected.getId() + ".");
    } catch (TfsException e) {
      myStatusLabel.setText(message(e, "Cannot select work item."));
    }
  }

  private void setBusy(boolean busy) {
    boolean enabled = mySearchEnabled && !busy;
    mySearchField.setEnabled(enabled);
    mySearchButton.setEnabled(enabled);
    myResultsList.setEnabled(enabled);
  }

  private static Integer parseWorkItemId(String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.trim();
    if (trimmed.startsWith("#")) {
      trimmed = trimmed.substring(1).trim();
    }
    if (trimmed.length() == 0) {
      return null;
    }
    for (int i = 0; i < trimmed.length(); i++) {
      if (!Character.isDigit(trimmed.charAt(i))) {
        return null;
      }
    }
    try {
      int result = Integer.parseInt(trimmed);
      return result > 0 ? Integer.valueOf(result) : null;
    } catch (NumberFormatException e) {
      return null;
    }
  }

  private static String message(Exception e, String fallback) {
    String message = e.getMessage();
    return message == null || message.trim().length() == 0 ? fallback : message;
  }

  private static String itemDetails(WorkItem item) {
    StringBuilder result = new StringBuilder();
    if (item.getType() != null) {
      result.append(item.getType());
    }
    if (item.getState() != null) {
      if (result.length() > 0) {
        result.append(" / ");
      }
      result.append(item.getState());
    }
    if (item.getAssignedTo() != null && item.getAssignedTo().trim().length() > 0) {
      if (result.length() > 0) {
        result.append(" / ");
      }
      result.append(item.getAssignedTo());
    }
    return result.toString();
  }

  private static String html(String value) {
    if (value == null) {
      return "";
    }
    return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }

  private static final class WorkItemCellRenderer extends DefaultListCellRenderer {
    @Override
    public Component getListCellRendererComponent(JList list,
                                                  Object value,
                                                  int index,
                                                  boolean isSelected,
                                                  boolean cellHasFocus) {
      JLabel label = (JLabel)super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
      if (value instanceof WorkItem) {
        WorkItem item = (WorkItem)value;
        label.setText("<html><b>#" + item.getId() + "</b> " + html(item.getTitle())
            + "<br><span style='color:gray'>" + html(itemDetails(item)) + "</span></html>");
      }
      return label;
    }
  }
}
