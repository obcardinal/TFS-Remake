package org.jetbrains.tfsIntegration.ui;

import com.intellij.util.EventDispatcher;
import org.jetbrains.annotations.NotNull;

import javax.swing.table.AbstractTableModel;
import java.util.ArrayList;
import java.util.EventListener;
import java.util.List;

public class LockItemsTableModel extends AbstractTableModel {
  private final List<LockItemTableRow> myContent;
  private final EventDispatcher<Listener> myEventDispatcher = EventDispatcher.create(Listener.class);

  public LockItemsTableModel(@NotNull List<LockItemTableRow> content) {
    if (content == null) {
      throw new IllegalArgumentException("Argument for @NotNull parameter 'content' of org/jetbrains/tfsIntegration/ui/LockItemsTableModel.<init> must not be null");
    }
    myContent = content;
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
  public boolean isCellEditable(int rowIndex, int columnIndex) {
    return Column.values()[columnIndex] == Column.Selection && myContent.get(rowIndex).getSelectionStatus() != null;
  }

  @Override
  public Object getValueAt(int rowIndex, int columnIndex) {
    return Column.values()[columnIndex].getValue(myContent.get(rowIndex));
  }

  @Override
  public void setValueAt(Object aValue, int rowIndex, int columnIndex) {
    if (Column.values()[columnIndex] == Column.Selection) {
      myContent.get(rowIndex).setSelectionStatus((Boolean)aValue);
      myEventDispatcher.getMulticaster().selectionChanged();
    }
  }

  public LockItemTableRow getRowAt(int rowIndex) {
    return myContent.get(rowIndex);
  }

  public List<Integer> getSelectedRowIndexes() {
    List<Integer> result = new ArrayList<Integer>();
    for (int i = 0; i < myContent.size(); i++) {
      if (myContent.get(i).getSelectionStatus() == Boolean.TRUE) {
        result.add(Integer.valueOf(i));
      }
    }
    return result;
  }

  public void addListener(Listener listener) {
    myEventDispatcher.addListener(listener);
  }

  public void removeListener(Listener listener) {
    myEventDispatcher.removeListener(listener);
  }

  @Override
  public Class<?> getColumnClass(int columnIndex) {
    if (columnIndex == Column.Selection.ordinal()) {
      return Boolean.class;
    }
    if (columnIndex == Column.Item.ordinal()) {
      return String.class;
    }
    return super.getColumnClass(columnIndex);
  }

  enum Column {
    Selection("", 5) {
      @Override
      public Boolean getValue(LockItemTableRow item) {
        return item.getSelectionStatus();
      }
    },
    Item("Item", 550) {
      @Override
      public String getValue(LockItemTableRow item) {
        return item.getServerPath();
      }
    },
    Lock("Current Lock", 110) {
      @Override
      public String getValue(LockItemTableRow item) {
        return item.getLockText();
      }
    },
    LockOwner("Locked By", 130) {
      @Override
      public String getValue(LockItemTableRow item) {
        return item.getLockOwner();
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

    public abstract Object getValue(LockItemTableRow item);
  }

  public interface Listener extends EventListener {
    void selectionChanged();
  }
}
