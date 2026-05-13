package org.jetbrains.tfsIntegration.ui;

import javax.swing.table.AbstractTableModel;
import java.util.Collections;
import java.util.List;

public class ChangesetsTableModel extends AbstractTableModel {
  private List<TfvcChangesetUiModel> myChangesets = Collections.emptyList();

  public void setChangesets(List<TfvcChangesetUiModel> changesets) {
    myChangesets = changesets == null ? Collections.<TfvcChangesetUiModel>emptyList() : changesets;
    fireTableDataChanged();
  }

  public List<TfvcChangesetUiModel> getChangesets() {
    return myChangesets;
  }

  public int getChangesetIdAt(int rowIndex) {
    return myChangesets.get(rowIndex).getChangesetId();
  }

  @Override
  public String getColumnName(int column) {
    return Column.values()[column].getCaption();
  }

  @Override
  public int getRowCount() {
    return myChangesets.size();
  }

  @Override
  public int getColumnCount() {
    return Column.values().length;
  }

  @Override
  public Object getValueAt(int rowIndex, int columnIndex) {
    return Column.values()[columnIndex].getValue(myChangesets.get(rowIndex));
  }

  enum Column {
    Changeset("Changeset", 60) {
      @Override
      public String getValue(TfvcChangesetUiModel changeset) {
        return String.valueOf(changeset.getChangesetId());
      }
    },
    Date("Date", 95) {
      @Override
      public String getValue(TfvcChangesetUiModel changeset) {
        return changeset.getDate();
      }
    },
    User("User", 90) {
      @Override
      public String getValue(TfvcChangesetUiModel changeset) {
        return changeset.getAuthor();
      }
    },
    Comment("Comment", 180) {
      @Override
      public String getValue(TfvcChangesetUiModel changeset) {
        return changeset.getComment();
      }
    };

    private final String myCaption;
    private final int myWidth;

    Column(String caption, int width) {
      myCaption = caption;
      myWidth = width;
    }

    public String getCaption() {
      return myCaption;
    }

    public abstract String getValue(TfvcChangesetUiModel changeset);

    public int getWidth() {
      return myWidth;
    }
  }
}
