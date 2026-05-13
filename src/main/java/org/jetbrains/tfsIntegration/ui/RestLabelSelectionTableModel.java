package org.jetbrains.tfsIntegration.ui;

import java.util.Collections;
import java.util.List;
import javax.swing.table.AbstractTableModel;

public final class RestLabelSelectionTableModel extends AbstractTableModel {
  private List<TfvcLabelUiModel> labels = Collections.emptyList();

  public void setLabels(List<TfvcLabelUiModel> labels) {
    this.labels = labels == null ? Collections.<TfvcLabelUiModel>emptyList() : labels;
    fireTableDataChanged();
  }

  public List<TfvcLabelUiModel> getLabels() {
    return labels;
  }

  @Override
  public String getColumnName(int column) {
    return Column.values()[column].caption;
  }

  @Override
  public int getRowCount() {
    return labels.size();
  }

  @Override
  public int getColumnCount() {
    return Column.values().length;
  }

  @Override
  public Object getValueAt(int rowIndex, int columnIndex) {
    return Column.values()[columnIndex].value(labels.get(rowIndex));
  }

  private enum Column {
    NAME("Name") {
      @Override
      String value(TfvcLabelUiModel label) {
        return label.getName();
      }
    },
    SCOPE("Scope") {
      @Override
      String value(TfvcLabelUiModel label) {
        return label.getScope();
      }
    },
    OWNER("Owner") {
      @Override
      String value(TfvcLabelUiModel label) {
        return label.getOwner();
      }
    };

    private final String caption;

    Column(String caption) {
      this.caption = caption;
    }

    abstract String value(TfvcLabelUiModel label);
  }
}
