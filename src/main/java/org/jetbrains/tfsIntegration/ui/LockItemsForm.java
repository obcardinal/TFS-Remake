package org.jetbrains.tfsIntegration.ui;

import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.table.JBTable;
import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.LockLevel;
import org.jetbrains.tfsIntegration.core.tfs.locks.LockItemModel;

import javax.swing.ButtonGroup;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JTable;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Component;
import java.util.ArrayList;
import java.util.List;

public class LockItemsForm {
  private JPanel myContentPane;
  private JTable myLockItemsTable;
  private JRadioButton myLockCheckOutRadioButton;
  private JRadioButton myLockCheckInRadioButton;
  private final LockItemsTableModel myLockItemsTableModel;
  private final List<LockItemModel> myLockItems;

  public LockItemsForm(List<LockItemModel> items) {
    $$$setupUI$$$();
    myLockCheckOutRadioButton.setSelected(true);

    myLockItems = LockItemTableRowMapper.sortedPayload(items);
    myLockItemsTableModel = new LockItemsTableModel(LockItemTableRowMapper.fromLockItems(myLockItems));
    myLockItemsTable.setModel(myLockItemsTableModel);
    for (LockItemsTableModel.Column column : LockItemsTableModel.Column.values()) {
      myLockItemsTable.getColumnModel().getColumn(column.ordinal()).setPreferredWidth(column.getWidth());
    }
    myLockItemsTable.setSelectionMode(0);
    myLockItemsTable.setDefaultRenderer(Boolean.class, new NoBackgroundBooleanTableCellRenderer());
    myLockItemsTable.getColumnModel().getColumn(LockItemsTableModel.Column.Item.ordinal()).setCellRenderer(new DefaultTableCellRenderer() {
      @Override
      public Component getTableCellRendererComponent(
          JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
        super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
        LockItemTableRow item = myLockItemsTableModel.getRowAt(table.convertRowIndexToModel(row));
        setIcon(item.isFolder() ? UiConstants.ICON_FOLDER : UiConstants.ICON_FILE);
        setValue(item.getServerPath());
        return this;
      }
    });
  }

  public JPanel getContentPane() {
    return myContentPane;
  }

  public void setRadioButtonsEnabled(boolean enabled) {
    myLockCheckInRadioButton.setEnabled(enabled);
    myLockCheckOutRadioButton.setEnabled(enabled);
  }

  public List<LockItemModel> getSelectedItems() {
    List<LockItemModel> result = new ArrayList<LockItemModel>();
    for (Integer rowIndex : myLockItemsTableModel.getSelectedRowIndexes()) {
      result.add(myLockItems.get(rowIndex.intValue()));
    }
    return result;
  }

  public LockLevel getLockLevel() {
    if (myLockCheckInRadioButton.isEnabled() && myLockCheckInRadioButton.isSelected()) {
      return LockLevel.Checkin;
    }
    if (myLockCheckOutRadioButton.isEnabled() && myLockCheckOutRadioButton.isSelected()) {
      return LockLevel.CheckOut;
    }
    return LockLevel.None;
  }

  public void addListener(LockItemsTableModel.Listener listener) {
    myLockItemsTableModel.addListener(listener);
  }

  public void removeListener(LockItemsTableModel.Listener listener) {
    myLockItemsTableModel.removeListener(listener);
  }

  private void $$$setupUI$$$() {
    myContentPane = new JPanel();
    myContentPane.setLayout(new BorderLayout(0, 0));

    JPanel lockPanel = new JPanel();
    lockPanel.setLayout(new GridLayoutManager(2, 1, new Insets(0, 0, 0, 0), -1, -1, false, false));
    lockPanel.setBorder(
        com.intellij.ui.IdeBorderFactory.PlainSmallWithIndent.createTitledBorder(
            null, "Lock", 0, 0, null, null));
    myContentPane.add(lockPanel, BorderLayout.SOUTH);

    myLockCheckOutRadioButton = new JRadioButton();
    myLockCheckOutRadioButton.setText("Check Out - Prevent other users from checking out and checking in");
    myLockCheckOutRadioButton.setMnemonic('O');
    myLockCheckOutRadioButton.setDisplayedMnemonicIndex(6);
    lockPanel.add(
        myLockCheckOutRadioButton,
        new GridConstraints(
            0, 0, 1, 1, 8, 0, 3, 0, (Dimension)null, (Dimension)null, (Dimension)null));

    myLockCheckInRadioButton = new JRadioButton();
    myLockCheckInRadioButton.setText("Check In - Allow other users to check out but prevent them from checking in");
    myLockCheckInRadioButton.setMnemonic('I');
    myLockCheckInRadioButton.setDisplayedMnemonicIndex(6);
    lockPanel.add(
        myLockCheckInRadioButton,
        new GridConstraints(
            1, 0, 1, 1, 8, 0, 3, 0, (Dimension)null, (Dimension)null, (Dimension)null));

    JPanel itemsPanel = new JPanel();
    itemsPanel.setLayout(new BorderLayout(0, 0));
    itemsPanel.setBorder(
        com.intellij.ui.IdeBorderFactory.PlainSmallWithoutIndent.createTitledBorder(
            null, "Items", 0, 0, null, null));
    myContentPane.add(itemsPanel, BorderLayout.CENTER);

    JBScrollPane scrollPane = new JBScrollPane();
    itemsPanel.add(scrollPane, BorderLayout.CENTER);

    myLockItemsTable = new JBTable();
    myLockItemsTable.setEnabled(true);
    myLockItemsTable.setPreferredScrollableViewportSize(new Dimension(500, 200));
    scrollPane.setViewportView(myLockItemsTable);

    ButtonGroup buttonGroup = new ButtonGroup();
    buttonGroup.add(myLockCheckInRadioButton);
    buttonGroup.add(myLockCheckOutRadioButton);
  }

  public JComponent $$$getRootComponent$$$() {
    return myContentPane;
  }
}
