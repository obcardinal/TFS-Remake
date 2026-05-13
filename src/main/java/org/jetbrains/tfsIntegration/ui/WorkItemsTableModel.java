package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.ui.treeStructure.treetable.ListTreeTableModelOnColumns;
import com.intellij.ui.treeStructure.treetable.TreeTable;
import com.intellij.util.ui.ColumnInfo;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.CheckinWorkItemAction;
import java.awt.Component;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.DefaultCellEditor;
import javax.swing.JTable;
import javax.swing.table.TableCellEditor;
import javax.swing.table.TableCellRenderer;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreeNode;
import javax.swing.tree.TreePath;
import org.jetbrains.tfsIntegration.core.tfs.WorkItemsCheckinParameters;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItem;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItemState;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItemType;

class WorkItemsTableModel extends ListTreeTableModelOnColumns {
  private static final Logger LOG = Logger.getInstance(WorkItemsTableModel.class);

  private final DefaultMutableTreeNode myRoot;
  private final WorkItemsCheckinParameters myContent;

  static WorkItemFieldColumn<WorkItemType> TYPE = new WorkItemFieldColumn<WorkItemType>("Type", 300) {
    @Override
    public WorkItemType valueOf(WorkItem workItem) {
      return workItem.getType();
    }
  };

  static WorkItemFieldColumn<Integer> ID = new WorkItemFieldColumn<Integer>("Id", 200) {
    @Override
    public Integer valueOf(WorkItem workItem) {
      return Integer.valueOf(workItem.getId());
    }
  };

  static WorkItemFieldColumn<String> TITLE = new WorkItemFieldColumn<String>("Title", 1500) {
    @Override
    public String valueOf(WorkItem workItem) {
      return workItem.getTitle();
    }
  };

  static WorkItemFieldColumn<WorkItemState> STATE = new WorkItemFieldColumn<WorkItemState>("State", 300) {
    @Override
    public WorkItemState valueOf(WorkItem workItem) {
      return workItem.getState();
    }
  };

  WorkItemsTableModel(WorkItemsCheckinParameters content) {
    super(null, new ColumnInfo[] {
        new CheckBoxColumn(content),
        TYPE,
        ID,
        TITLE,
        STATE,
        new CheckInActionColumn(content)
    });
    if (content == null) {
      throw new IllegalArgumentException("content must not be null.");
    }
    myContent = content;
    myRoot = new DefaultMutableTreeNode();
    setRoot(myRoot);
  }

  public CheckinWorkItemAction getAction(WorkItem workItem) {
    if (workItem == null) {
      throw new IllegalArgumentException("workItem must not be null.");
    }
    return myContent.getAction(workItem);
  }

  public void setContent(WorkItemsCheckinParameters content) {
    if (content == null) {
      throw new IllegalArgumentException("content must not be null.");
    }
    myContent.update(content);
    myRoot.removeAllChildren();
    buildModel();
    reload(myRoot);
  }

  private void buildModel() {
    List<WorkItemRelationRow> relationRows = myContent.getRelationRows();
    if (relationRows != null) {
      buildModernTreeModel(relationRows);
      return;
    }
    List<WorkItemRelationRow> links = myContent.getLinks();
    if (links != null && !links.isEmpty()) {
      buildTreeModel(links);
      return;
    }
    buildFlatModel();
  }

  private void buildTreeModel(List<WorkItemRelationRow> links) {
    if (links == null) {
      throw new IllegalArgumentException("links must not be null.");
    }
    validateLinksStructure(links);
    Map<Integer, DefaultMutableTreeNode> nodesById = workItemNodesById();
    nodesById.put(Integer.valueOf(0), myRoot);
    for (WorkItemRelationRow link : links) {
      addRelation(nodesById, link.getSourceId(), link.getTargetId(),
          "Could not resolve work item link " + link.getSourceId() + "-" + link.getTargetId());
    }
  }

  private void buildModernTreeModel(List<WorkItemRelationRow> relationRows) {
    if (relationRows == null) {
      throw new IllegalArgumentException("relationRows must not be null.");
    }
    validateRelationRowsStructure(relationRows);
    Map<Integer, WorkItem> workItemsById = workItemsById();
    Map<Integer, DefaultMutableTreeNode> nodesById = new LinkedHashMap<Integer, DefaultMutableTreeNode>();
    nodesById.put(Integer.valueOf(0), myRoot);
    for (WorkItemRelationRow row : relationRows) {
      addModernRelation(nodesById, workItemsById, row);
    }
  }

  private Map<Integer, DefaultMutableTreeNode> workItemNodesById() {
    Map<Integer, DefaultMutableTreeNode> result = new LinkedHashMap<Integer, DefaultMutableTreeNode>();
    for (Map.Entry<Integer, WorkItem> entry : workItemsById().entrySet()) {
      result.put(entry.getKey(), new DefaultMutableTreeNode(entry.getValue()));
    }
    return result;
  }

  private Map<Integer, WorkItem> workItemsById() {
    Map<Integer, WorkItem> result = new LinkedHashMap<Integer, WorkItem>();
    for (WorkItem workItem : myContent.getWorkItems()) {
      result.put(Integer.valueOf(workItem.getId()), workItem);
    }
    return result;
  }

  private static void addRelation(Map<Integer, DefaultMutableTreeNode> nodesById,
                                  int sourceId,
                                  int targetId,
                                  String unresolvedMessage) {
    DefaultMutableTreeNode source = nodesById.get(Integer.valueOf(sourceId));
    DefaultMutableTreeNode target = nodesById.get(Integer.valueOf(targetId));
    if (source != null && target != null) {
      source.add(target);
    } else {
      LOG.debug(unresolvedMessage);
    }
  }

  private static void addModernRelation(Map<Integer, DefaultMutableTreeNode> nodesById,
                                        Map<Integer, WorkItem> workItemsById,
                                        WorkItemRelationRow row) {
    DefaultMutableTreeNode source = nodesById.get(Integer.valueOf(row.getSourceId()));
    WorkItem targetItem = workItemsById.get(Integer.valueOf(row.getTargetId()));
    if (source != null && targetItem != null) {
      DefaultMutableTreeNode target = new DefaultMutableTreeNode(targetItem);
      source.add(target);
      if (!nodesById.containsKey(Integer.valueOf(row.getTargetId()))) {
        nodesById.put(Integer.valueOf(row.getTargetId()), target);
      }
    } else {
      LOG.debug("Could not resolve modern work item relation " + row.getSourceId() + "-" + row.getTargetId());
    }
  }

  private void validateLinksStructure(List<WorkItemRelationRow> links) {
    if (links == null) {
      throw new IllegalArgumentException("links must not be null.");
    }
    if (links.size() != myContent.getWorkItems().size()) {
      LOG.error("Unknown work item links structure\nLinks:" + legacyLinksText(links)
          + "\nWork Items:" + workItemsText());
    }
  }

  private void validateRelationRowsStructure(List<WorkItemRelationRow> relationRows) {
    if (relationRows == null) {
      throw new IllegalArgumentException("relationRows must not be null.");
    }
    Map<Integer, WorkItem> workItemsById = workItemsById();
    for (WorkItemRelationRow row : relationRows) {
      if (row.getSourceId() != 0 && !workItemsById.containsKey(Integer.valueOf(row.getSourceId()))) {
        LOG.debug("Modern work item relation has unresolved source id " + row.getSourceId());
      }
      if (!workItemsById.containsKey(Integer.valueOf(row.getTargetId()))) {
        LOG.debug("Modern work item relation has unresolved target id " + row.getTargetId());
      }
    }
  }

  private void buildFlatModel() {
    for (WorkItem workItem : myContent.getWorkItems()) {
      myRoot.add(new DefaultMutableTreeNode(workItem));
    }
  }

  @Override
  public void setValueAt(Object aValue, Object node, int column) {
    super.setValueAt(aValue, node, column);
    nodeChanged((TreeNode) node);
  }

  private static String legacyLinksText(List<WorkItemRelationRow> links) {
    StringBuilder result = new StringBuilder();
    for (int i = 0; i < links.size(); i++) {
      if (i > 0) {
        result.append(',');
      }
      WorkItemRelationRow link = links.get(i);
      result.append(link.getSourceId()).append(" -").append(link.getTargetId());
    }
    return result.toString();
  }

  private String workItemsText() {
    StringBuilder result = new StringBuilder();
    List<WorkItem> workItems = myContent.getWorkItems();
    for (int i = 0; i < workItems.size(); i++) {
      if (i > 0) {
        result.append(',');
      }
      result.append(workItems.get(i).getId());
    }
    return result.toString();
  }

  static abstract class WorkItemFieldColumn<Aspect> extends ColumnInfo<DefaultMutableTreeNode, Aspect> {
    private final int myWidth;

    WorkItemFieldColumn(String name, int width) {
      super(name);
      if (name == null) {
        throw new IllegalArgumentException("name must not be null.");
      }
      myWidth = width;
    }

    @Override
    public String getPreferredStringValue() {
      return "";
    }

    @Override
    public int getAdditionalWidth() {
      return myWidth;
    }

    @Override
    public Aspect valueOf(DefaultMutableTreeNode node) {
      if (node == null) {
        throw new IllegalArgumentException("node must not be null.");
      }
      Object object = node.getUserObject();
      return object instanceof WorkItem ? valueOf((WorkItem) object) : null;
    }

    @Override
    public void setValue(DefaultMutableTreeNode node, Aspect value) {
      if (node == null) {
        throw new IllegalArgumentException("node must not be null.");
      }
      if (value == null) {
        throw new IllegalArgumentException("value must not be null.");
      }
      Object object = node.getUserObject();
      if (object instanceof WorkItem) {
        setValue((WorkItem) object, value);
      }
    }

    public void setValue(WorkItem workItem, Aspect value) {
      if (workItem == null) {
        throw new IllegalArgumentException("workItem must not be null.");
      }
      if (value == null) {
        throw new IllegalArgumentException("value must not be null.");
      }
    }

    public abstract Aspect valueOf(WorkItem workItem);
  }

  private static final class CheckBoxColumn extends WorkItemFieldColumn<Boolean> {
    private final WorkItemsCheckinParameters myContent;
    private final TableCellRenderer myRenderer = new NoBackgroundBooleanTableCellRenderer();

    CheckBoxColumn(WorkItemsCheckinParameters content) {
      super("", 50);
      if (content == null) {
        throw new IllegalArgumentException("content must not be null.");
      }
      myContent = content;
    }

    @Override
    public Boolean valueOf(WorkItem workItem) {
      if (workItem == null) {
        throw new IllegalArgumentException("workItem must not be null.");
      }
      CheckinWorkItemAction action = myContent.getAction(workItem);
      return Boolean.valueOf(action != null && action != CheckinWorkItemAction.None);
    }

    @Override
    public Class<?> getColumnClass() {
      return Boolean.class;
    }

    @Override
    public boolean isCellEditable(DefaultMutableTreeNode node) {
      if (node == null) {
        throw new IllegalArgumentException("node must not be null.");
      }
      return true;
    }

    @Override
    public TableCellRenderer getRenderer(DefaultMutableTreeNode node) {
      if (node == null) {
        throw new IllegalArgumentException("node must not be null.");
      }
      return myRenderer;
    }

    @Override
    public void setValue(WorkItem workItem, Boolean value) {
      if (workItem == null) {
        throw new IllegalArgumentException("workItem must not be null.");
      }
      if (value == null) {
        throw new IllegalArgumentException("value must not be null.");
      }
      if (Boolean.TRUE.equals(value)) {
        CheckinWorkItemAction action = workItem.isActionPossible(CheckinWorkItemAction.Resolve)
            ? CheckinWorkItemAction.Resolve
            : CheckinWorkItemAction.Associate;
        myContent.setAction(workItem, action);
      } else {
        myContent.removeAction(workItem);
      }
    }
  }

  private static final class CheckInActionColumn extends WorkItemFieldColumn<CheckinWorkItemAction> {
    private final ComboBox myComboBox;
    private final TableCellEditor myCellEditor;
    private final WorkItemsCheckinParameters myContent;

    CheckInActionColumn(WorkItemsCheckinParameters content) {
      super("Checkin Action", 400);
      if (content == null) {
        throw new IllegalArgumentException("content must not be null.");
      }
      myComboBox = new ComboBox(new Object[] {CheckinWorkItemAction.Resolve, CheckinWorkItemAction.Associate});
      myCellEditor = new DefaultCellEditor(myComboBox) {
        @Override
        public Component getTableCellEditorComponent(JTable table,
                                                     Object value,
                                                     boolean isSelected,
                                                     int row,
                                                     int column) {
          TreeTable treeTable = (TreeTable) table;
          TreePath path = treeTable.getTree().getPathForRow(row);
          if (path == null) {
            return null;
          }
          Object node = path.getLastPathComponent();
          Object userObject = node instanceof DefaultMutableTreeNode
              ? ((DefaultMutableTreeNode) node).getUserObject()
              : null;
          if (!(userObject instanceof WorkItem)) {
            return null;
          }
          WorkItem workItem = (WorkItem) userObject;
          CheckinWorkItemAction action = ((WorkItemsTableModel) treeTable.getTableModel()).getAction(workItem);
          if (action != null && workItem.isActionPossible(CheckinWorkItemAction.Resolve)) {
            myComboBox.setSelectedItem(action);
            return super.getTableCellEditorComponent(table, value, isSelected, row, column);
          }
          return null;
        }
      };
      myContent = content;
    }

    @Override
    public CheckinWorkItemAction valueOf(WorkItem workItem) {
      if (workItem == null) {
        throw new IllegalArgumentException("workItem must not be null.");
      }
      CheckinWorkItemAction action = myContent.getAction(workItem);
      return CheckinWorkItemAction.None.equals(action) ? null : action;
    }

    @Override
    public boolean isCellEditable(DefaultMutableTreeNode node) {
      if (node == null) {
        throw new IllegalArgumentException("node must not be null.");
      }
      return true;
    }

    @Override
    public TableCellEditor getEditor(DefaultMutableTreeNode node) {
      if (node == null) {
        throw new IllegalArgumentException("node must not be null.");
      }
      return myCellEditor;
    }

    @Override
    public void setValue(WorkItem workItem, CheckinWorkItemAction value) {
      if (workItem == null) {
        throw new IllegalArgumentException("workItem must not be null.");
      }
      if (value == null) {
        throw new IllegalArgumentException("value must not be null.");
      }
      myContent.setAction(workItem, value);
    }
  }
}
