package org.jetbrains.tfsIntegration.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.swing.table.AbstractTableModel;
import org.jetbrains.tfsIntegration.core.RestTfvcWorkspaceMapping;

public final class RestTfvcWorkspaceMappingTableModel extends AbstractTableModel {
  private final List<RestTfvcWorkspaceMapping> mappings = new ArrayList<RestTfvcWorkspaceMapping>();

  public void setMappings(List<RestTfvcWorkspaceMapping> values) {
    mappings.clear();
    if (values != null) {
      for (RestTfvcWorkspaceMapping mapping : values) {
        mappings.add(copy(mapping));
      }
    }
    fireTableDataChanged();
  }

  public List<RestTfvcWorkspaceMapping> getMappings() {
    List<RestTfvcWorkspaceMapping> result = new ArrayList<RestTfvcWorkspaceMapping>(mappings.size());
    for (RestTfvcWorkspaceMapping mapping : mappings) {
      result.add(copy(mapping));
    }
    return result;
  }

  public RestTfvcWorkspaceMapping mappingAt(int row) {
    if (row < 0 || row >= mappings.size()) {
      return null;
    }
    return copy(mappings.get(row));
  }

  public void addMapping(RestTfvcWorkspaceMapping mapping) {
    mappings.add(copy(mapping));
    int row = mappings.size() - 1;
    fireTableRowsInserted(row, row);
  }

  public void updateMapping(int row, RestTfvcWorkspaceMapping mapping) {
    mappings.set(row, copy(mapping));
    fireTableRowsUpdated(row, row);
  }

  public void removeMapping(int row) {
    mappings.remove(row);
    fireTableRowsDeleted(row, row);
  }

  @Override
  public int getRowCount() {
    return mappings.size();
  }

  @Override
  public int getColumnCount() {
    return Column.values().length;
  }

  @Override
  public String getColumnName(int column) {
    return Column.values()[column].caption;
  }

  @Override
  public Object getValueAt(int rowIndex, int columnIndex) {
    RestTfvcWorkspaceMapping mapping = mappings.get(rowIndex);
    switch (Column.values()[columnIndex]) {
      case ACTIVE:
        return mapping.isActive() ? "Yes" : "No";
      case SERVER_URI:
        return mapping.getServerUri();
      case WORKSPACE:
        return mapping.getWorkspaceName();
      case SERVER_PATH:
        return mapping.getServerPath();
      case LOCAL_PATH:
        return mapping.getLocalPath();
      default:
        return "";
    }
  }

  @Override
  public boolean isCellEditable(int rowIndex, int columnIndex) {
    return false;
  }

  private static RestTfvcWorkspaceMapping copy(RestTfvcWorkspaceMapping mapping) {
    if (mapping == null) {
      return null;
    }
    return new RestTfvcWorkspaceMapping(
        mapping.getServerUri(),
        mapping.getWorkspaceName(),
        mapping.getServerPath(),
        mapping.getLocalPath(),
        mapping.isActive());
  }

  private enum Column {
    ACTIVE("Active"),
    SERVER_URI("Server URI"),
    WORKSPACE("Workspace"),
    SERVER_PATH("TFVC server path"),
    LOCAL_PATH("Local path");

    private final String caption;

    Column(String caption) {
      this.caption = caption;
    }
  }
}
