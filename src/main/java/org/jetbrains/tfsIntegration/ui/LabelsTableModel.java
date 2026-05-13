package org.jetbrains.tfsIntegration.ui;

import javax.swing.table.AbstractTableModel;
import java.util.Collections;
import java.util.List;

public class LabelsTableModel extends AbstractTableModel {
  private List<TfvcLabelUiModel> myLabels = Collections.emptyList();

  public void setLabels(List<TfvcLabelUiModel> labels) {
    myLabels = labels == null ? Collections.<TfvcLabelUiModel>emptyList() : labels;
    fireTableDataChanged();
  }

  public List<TfvcLabelUiModel> getLabels() {
    return myLabels;
  }

  public TfvcLabelUiModel getLabelAt(int rowIndex) {
    return myLabels.get(rowIndex);
  }

  public String getLabelVersionSpecStringAt(int rowIndex) {
    return getLabelAt(rowIndex).getVersionSpecString();
  }

  @Override
  public String getColumnName(int column) {
    return Column.values()[column].getCaption();
  }

  @Override
  public int getRowCount() {
    return myLabels.size();
  }

  @Override
  public int getColumnCount() {
    return Column.values().length;
  }

  @Override
  public Object getValueAt(int rowIndex, int columnIndex) {
    return Column.values()[columnIndex].getValue(myLabels.get(rowIndex));
  }

  private enum Column {
    Name("Name") {
      @Override
      public String getValue(TfvcLabelUiModel label) {
        return label.getName();
      }
    },
    Scope("Scope") {
      @Override
      public String getValue(TfvcLabelUiModel label) {
        return label.getScope();
      }
    },
    Owner("Owner") {
      @Override
      public String getValue(TfvcLabelUiModel label) {
        return label.getOwner();
      }
    };

    private final String myCaption;

    Column(String caption) {
      myCaption = caption;
    }

    public String getCaption() {
      return myCaption;
    }

    public abstract String getValue(TfvcLabelUiModel label);
  }
}
