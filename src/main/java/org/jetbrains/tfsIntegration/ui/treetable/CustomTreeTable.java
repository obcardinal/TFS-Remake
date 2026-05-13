package org.jetbrains.tfsIntegration.ui.treetable;

import com.intellij.ui.treeStructure.treetable.ListTreeTableModelOnColumns;
import com.intellij.ui.treeStructure.treetable.TreeColumnInfo;
import com.intellij.ui.treeStructure.treetable.TreeTable;
import com.intellij.ui.treeStructure.treetable.TreeTableCellRenderer;
import com.intellij.ui.treeStructure.treetable.TreeTableModel;
import com.intellij.util.ui.ColumnInfo;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.JTree;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.TreePath;
import java.awt.Component;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

public class CustomTreeTable<T> extends TreeTable {
  private List<? extends TreeTableColumn<T>> myColumns;
  private ContentProvider<T> myContentProvider;
  private final CellRenderer<T> myRenderer;
  private final boolean myShowCellFocus;
  private final boolean myShowSelection;
  private static final Object HIDDEN_ROOT = new Object();

  public CustomTreeTable(CellRenderer<T> renderer, boolean showCellFocus, boolean showSelection) {
    this(
        Collections.singletonList(new FakeColumn<T>()),
        new FakeContentProvider<T>(),
        renderer,
        showCellFocus,
        showSelection);
  }

  public CustomTreeTable(
      List<? extends TreeTableColumn<T>> columns,
      ContentProvider<T> contentProvider,
      CellRenderer<T> renderer,
      boolean showCellFocus,
      boolean showSelection) {
    super(createModel(columns, contentProvider));
    myColumns = columns;
    myContentProvider = contentProvider;
    myRenderer = renderer;
    myShowCellFocus = showCellFocus;
    myShowSelection = showSelection;
    initialize();
  }

  @Override
  public TreeTableCellRenderer createTableRenderer(TreeTableModel treeTableModel) {
    return new TreeTableCellRenderer(this, getTree()) {
      @Override
      public Component getTableCellRendererComponent(
          JTable table,
          Object value,
          boolean isSelected,
          boolean hasFocus,
          int row,
          int column) {
        return super.getTableCellRendererComponent(
            table, value, myShowSelection && isSelected, myShowCellFocus && hasFocus, row, column);
      }
    };
  }

  private static <T> TreeTableModel createModel(
      Collection<? extends TreeTableColumn<T>> columns, ContentProvider<T> contentProvider) {
    Collection<ColumnInfo> columnInfos = new ArrayList<ColumnInfo>(columns.size());
    boolean first = true;
    for (TreeTableColumn<T> column : columns) {
      if (first) {
        columnInfos.add(new TreeColumnInfo(column.getCaption()));
      } else {
        columnInfos.add(
            new ColumnInfo(column.getCaption()) {
              @Override
              public Object valueOf(Object o) {
                return o;
              }

              @Override
              public Class getColumnClass() {
                return TableColumnMarker.class;
              }
            });
      }
      first = false;
    }

    Collection<? extends T> rootObjects = contentProvider.getRoots();
    DefaultMutableTreeNode root;
    if (!rootObjects.isEmpty()) {
      if (rootObjects.size() == 1) {
        root = new DefaultMutableTreeNode(rootObjects.iterator().next());
        addChildren(root, contentProvider);
      } else {
        root = new DefaultMutableTreeNode(HIDDEN_ROOT);
        for (T rootObject : rootObjects) {
          DefaultMutableTreeNode subRoot = new DefaultMutableTreeNode(rootObject);
          addChildren(subRoot, contentProvider);
          root.add(subRoot);
        }
      }
    } else {
      root = new DefaultMutableTreeNode(HIDDEN_ROOT);
    }

    return new ListTreeTableModelOnColumns(
        root, columnInfos.toArray(new ColumnInfo[columnInfos.size()]));
  }

  private static <T> void addChildren(DefaultMutableTreeNode parentNode, ContentProvider<T> contentProvider) {
    Collection<? extends T> children = contentProvider.getChildren((T)parentNode.getUserObject());
    for (T child : children) {
      DefaultMutableTreeNode childNode = new DefaultMutableTreeNode(child);
      parentNode.add(childNode);
      addChildren(childNode, contentProvider);
    }
  }

  public void expandAll() {
    for (int i = 0; i < getTree().getRowCount(); ++i) {
      getTree().expandRow(i);
    }
  }

  public void initialize(List<TreeTableColumn<T>> columns, ContentProvider<T> contentProvider) {
    myColumns = columns;
    myContentProvider = contentProvider;
    setModel(createModel(columns, contentProvider));
    initialize();
  }

  public void updateContent() {
    setModel(createModel(myColumns, myContentProvider));
    initialize();
  }

  private void initialize() {
    setTreeCellRenderer(new TreeColumnRenderer());
    setDefaultRenderer(TableColumnMarker.class, new TableColumnRenderer());

    for (int i = 0; i < getColumnModel().getColumnCount(); ++i) {
      getColumnModel().getColumn(i).setPreferredWidth(myColumns.get(i).getWidth());
    }

    DefaultMutableTreeNode rootNode = (DefaultMutableTreeNode)getTableModel().getRoot();
    setRootVisible(rootNode == null || rootNode.getUserObject() != HIDDEN_ROOT);
  }

  public Collection<T> getSelectedItems() {
    int[] selectedRows = getSelectedRows();
    Collection<T> result = new ArrayList<T>(selectedRows.length);
    for (int row : selectedRows) {
      DefaultMutableTreeNode treeNode =
          (DefaultMutableTreeNode)getTree().getPathForRow(row).getLastPathComponent();
      Object userObject = treeNode.getUserObject();
      if (userObject != HIDDEN_ROOT) {
        result.add((T)userObject);
      }
    }
    return result;
  }

  public void select(T userObject) {
    if (userObject != null) {
      DefaultMutableTreeNode rootNode = (DefaultMutableTreeNode)getTableModel().getRoot();
      if (rootNode == null) {
        return;
      }

      DefaultMutableTreeNode node = find(rootNode, userObject);
      if (node != null) {
        int row = getTree().getRowForPath(new TreePath(node.getPath()));
        getSelectionModel().setSelectionInterval(row, row);
      }
    } else {
      getSelectionModel().clearSelection();
    }
  }

  @Nullable
  private DefaultMutableTreeNode find(DefaultMutableTreeNode root, @NotNull T userObject) {
    if (userObject == null) {
      throw new IllegalArgumentException(
          "Argument for @NotNull parameter 'userObject' of org/jetbrains/tfsIntegration/ui/treetable/CustomTreeTable.find must not be null");
    }
    if (userObject.equals(root.getUserObject())) {
      return root;
    }
    for (int i = 0; i < root.getChildCount(); ++i) {
      DefaultMutableTreeNode result = find((DefaultMutableTreeNode)root.getChildAt(i), userObject);
      if (result != null) {
        return result;
      }
    }
    return null;
  }

  private static final class TableColumnMarker {
  }

  private class TableColumnRenderer extends DefaultTableCellRenderer {
    @Override
    public Component getTableCellRendererComponent(
        JTable table,
        Object value,
        boolean isSelected,
        boolean hasFocus,
        int row,
        int column) {
      Component component =
          super.getTableCellRendererComponent(
              table, value, myShowSelection && isSelected, myShowCellFocus && hasFocus, row, column);
      JLabel label = (JLabel)component;
      DefaultMutableTreeNode treeNode = (DefaultMutableTreeNode)value;
      if (treeNode != null && HIDDEN_ROOT != treeNode.getUserObject()) {
        T typedValue = (T)treeNode.getUserObject();
        myRenderer.render(CustomTreeTable.this, myColumns.get(column), typedValue, label);
      }
      return component;
    }
  }

  private class TreeColumnRenderer extends DefaultTreeCellRenderer {
    @Override
    public Component getTreeCellRendererComponent(
        JTree tree,
        Object value,
        boolean selected,
        boolean expanded,
        boolean leaf,
        int row,
        boolean hasFocus) {
      Component component =
          super.getTreeCellRendererComponent(
              tree, value, myShowSelection && selected, expanded, leaf, row, myShowCellFocus && hasFocus);
      JLabel label = (JLabel)component;
      DefaultMutableTreeNode treeNode = (DefaultMutableTreeNode)value;
      if (HIDDEN_ROOT != treeNode.getUserObject()) {
        T typedValue = (T)treeNode.getUserObject();
        myRenderer.render(CustomTreeTable.this, myColumns.get(0), typedValue, label);
      }
      return component;
    }
  }

  private static final class FakeContentProvider<T> implements ContentProvider<T> {
    @Override
    public Collection<? extends T> getRoots() {
      return Collections.emptyList();
    }

    @Override
    public Collection<? extends T> getChildren(T parent) {
      if (parent == null) {
        throw new IllegalArgumentException(
            "Argument for @NotNull parameter 'parent' of org/jetbrains/tfsIntegration/ui/treetable/CustomTreeTable$FakeContentProvider.getChildren must not be null");
      }
      return Collections.emptyList();
    }
  }

  private static final class FakeColumn<T> extends TreeTableColumn<T> {
    private FakeColumn() {
      super(null, 0);
    }

    @Override
    public String getPresentableString(T value) {
      return "";
    }
  }
}
