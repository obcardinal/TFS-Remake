package org.jetbrains.tfsIntegration.ui;

import org.jetbrains.annotations.NotNull;

import javax.swing.table.AbstractTableModel;
import java.util.Collections;
import java.util.List;

public class LabelItemsTableModel extends AbstractTableModel {
  private List<RestLabelItemUiModel> myContent = Collections.emptyList();

  public void setContent(@NotNull List<RestLabelItemUiModel> newContent) {
    if (newContent == null) {
      throw new IllegalArgumentException(
          "Argument for @NotNull parameter 'newContent' of org/jetbrains/tfsIntegration/ui/LabelItemsTableModel.setContent must not be null");
    }
    myContent = newContent;
    fireTableDataChanged();
  }

  @Override
  public int getRowCount() {
    return myContent.size();
  }

  @Override
  public int getColumnCount() {
    return Column.values().length;
  }

  @Override
  public String getColumnName(int column) {
    return Column.values()[column].getName();
  }

  @Override
  public Object getValueAt(int rowIndex, int columnIndex) {
    return Column.values()[columnIndex].getValue(getItemAt(rowIndex));
  }

  public RestLabelItemUiModel getItemAt(int rowIndex) {
    return myContent.get(rowIndex);
  }

  enum Column {
    Item("Item", 300) {
      @Override
      public String getValue(RestLabelItemUiModel item) {
        return item.getPath();
      }
    },
    Version("Version", 100) {
      @Override
      public String getValue(RestLabelItemUiModel item) {
        return item.getVersion();
      }
    };

    private final String myName;
    private final int myWidth;

    Column(String name, int width) {
      myName = name;
      myWidth = width;
    }

    public String getName() {
      return myName;
    }

    public int getWidth() {
      return myWidth;
    }

    public abstract String getValue(RestLabelItemUiModel item);
  }
}
