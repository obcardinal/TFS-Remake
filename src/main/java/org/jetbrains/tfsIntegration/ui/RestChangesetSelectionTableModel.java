package org.jetbrains.tfsIntegration.ui;

import java.util.Collections;
import java.util.List;
import javax.swing.table.AbstractTableModel;

public final class RestChangesetSelectionTableModel extends AbstractTableModel {
  private List<TfvcChangesetUiModel> changesets = Collections.emptyList();

  public void setChangesets(List<TfvcChangesetUiModel> changesets) {
    this.changesets = changesets == null
        ? Collections.<TfvcChangesetUiModel>emptyList()
        : changesets;
    fireTableDataChanged();
  }

  public List<TfvcChangesetUiModel> getChangesets() {
    return changesets;
  }

  @Override
  public String getColumnName(int column) {
    return Column.values()[column].caption;
  }

  @Override
  public int getRowCount() {
    return changesets.size();
  }

  @Override
  public int getColumnCount() {
    return Column.values().length;
  }

  @Override
  public Object getValueAt(int rowIndex, int columnIndex) {
    return Column.values()[columnIndex].value(changesets.get(rowIndex));
  }

  private enum Column {
    CHANGESET("Changeset", 60) {
      @Override
      String value(TfvcChangesetUiModel changeset) {
        return String.valueOf(changeset.getChangesetId());
      }
    },
    DATE("Date", 95) {
      @Override
      String value(TfvcChangesetUiModel changeset) {
        return changeset.getDate();
      }
    },
    USER("User", 90) {
      @Override
      String value(TfvcChangesetUiModel changeset) {
        return changeset.getAuthor();
      }
    },
    COMMENT("Comment", 180) {
      @Override
      String value(TfvcChangesetUiModel changeset) {
        return changeset.getComment();
      }
    };

    private final String caption;
    @SuppressWarnings("unused")
    private final int width;

    Column(String caption, int width) {
      this.caption = caption;
      this.width = width;
    }

    abstract String value(TfvcChangesetUiModel changeset);
  }
}
