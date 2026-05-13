package org.jetbrains.tfsIntegration.ui;

import java.util.ArrayList;
import java.util.List;
import javax.swing.table.AbstractTableModel;
import org.jetbrains.tfsIntegration.core.RestCommittedChangesMetadataRow;

public final class RestCommittedChangesMetadataTableModel extends AbstractTableModel {
  private static final String[] COLUMNS = {
      "Changeset",
      "Date",
      "User",
      "Comment"
  };

  private final List<RestCommittedChangesMetadataRow> rows = new ArrayList<RestCommittedChangesMetadataRow>();

  public void setRows(List<RestCommittedChangesMetadataRow> newRows) {
    rows.clear();
    if (newRows != null) {
      rows.addAll(newRows);
    }
    fireTableDataChanged();
  }

  public void addRows(List<RestCommittedChangesMetadataRow> newRows) {
    if (newRows == null || newRows.isEmpty()) {
      return;
    }
    int first = rows.size();
    rows.addAll(newRows);
    fireTableRowsInserted(first, rows.size() - 1);
  }

  RestCommittedChangesMetadataRow rowAt(int row) {
    if (row < 0 || row >= rows.size()) {
      return null;
    }
    return rows.get(row);
  }

  @Override
  public int getRowCount() {
    return rows.size();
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
    RestCommittedChangesMetadataRow row = rows.get(rowIndex);
    switch (columnIndex) {
      case 0:
        return Integer.valueOf(row.getChangesetId());
      case 1:
        return row.getDate();
      case 2:
        return row.getAuthor();
      case 3:
        return row.getComment();
      default:
        return "";
    }
  }

  @Override
  public boolean isCellEditable(int rowIndex, int columnIndex) {
    return false;
  }
}
