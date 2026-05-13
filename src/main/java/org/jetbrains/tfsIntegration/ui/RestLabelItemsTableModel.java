package org.jetbrains.tfsIntegration.ui;

import java.util.Collections;
import java.util.List;
import javax.swing.table.AbstractTableModel;

public final class RestLabelItemsTableModel extends AbstractTableModel {
  private List<RestLabelItemUiModel> items = Collections.emptyList();

  public void setItems(List<RestLabelItemUiModel> items) {
    this.items = items == null ? Collections.<RestLabelItemUiModel>emptyList() : items;
    fireTableDataChanged();
  }

  @Override
  public String getColumnName(int column) {
    return Column.values()[column].caption;
  }

  @Override
  public int getRowCount() {
    return items.size();
  }

  @Override
  public int getColumnCount() {
    return Column.values().length;
  }

  @Override
  public Object getValueAt(int rowIndex, int columnIndex) {
    return Column.values()[columnIndex].value(items.get(rowIndex));
  }

  private enum Column {
    PATH("Path") {
      @Override
      String value(RestLabelItemUiModel item) {
        return item.getPath();
      }
    },
    TYPE("Type") {
      @Override
      String value(RestLabelItemUiModel item) {
        return item.getItemType();
      }
    },
    ITEM_ID("Item ID") {
      @Override
      String value(RestLabelItemUiModel item) {
        return item.getItemId();
      }
    },
    VERSION("Version") {
      @Override
      String value(RestLabelItemUiModel item) {
        return item.getVersion();
      }
    },
    SIZE("Size") {
      @Override
      String value(RestLabelItemUiModel item) {
        return item.getSize();
      }
    };

    private final String caption;

    Column(String caption) {
      this.caption = caption;
    }

    abstract String value(RestLabelItemUiModel item);
  }
}
