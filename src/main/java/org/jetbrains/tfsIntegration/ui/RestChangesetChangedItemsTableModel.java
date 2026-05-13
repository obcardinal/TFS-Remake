package org.jetbrains.tfsIntegration.ui;

import java.util.Collections;
import java.util.List;
import javax.swing.table.AbstractTableModel;

public final class RestChangesetChangedItemsTableModel extends AbstractTableModel {
  private List<RestChangesetChangedItemModel> items = Collections.emptyList();

  public void setItems(List<RestChangesetChangedItemModel> items) {
    this.items = items == null
        ? Collections.<RestChangesetChangedItemModel>emptyList()
        : items;
    fireTableDataChanged();
  }

  public List<RestChangesetChangedItemModel> getItems() {
    return items;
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
    CHANGE("Change") {
      @Override
      String value(RestChangesetChangedItemModel item) {
        return item.getChangeType();
      }
    },
    PATH("Path") {
      @Override
      String value(RestChangesetChangedItemModel item) {
        return item.getPath();
      }
    },
    TYPE("Type") {
      @Override
      String value(RestChangesetChangedItemModel item) {
        return item.getItemType();
      }
    },
    ITEM_ID("Item ID") {
      @Override
      String value(RestChangesetChangedItemModel item) {
        return item.getItemId();
      }
    },
    VERSION("Version") {
      @Override
      String value(RestChangesetChangedItemModel item) {
        return item.getVersion();
      }
    },
    SOURCE_PATH("Source Path") {
      @Override
      String value(RestChangesetChangedItemModel item) {
        return item.getSourcePath();
      }
    };

    private final String caption;

    Column(String caption) {
      this.caption = caption;
    }

    abstract String value(RestChangesetChangedItemModel item);
  }
}
