package org.jetbrains.tfsIntegration.ui;

import com.intellij.ui.SimpleTextAttributes;
import com.intellij.ui.treeStructure.SimpleNode;
import java.util.ArrayList;
import java.util.List;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItemsQuery;

public class PredefinedQueriesGroupNode extends BaseQueryNode {
  public PredefinedQueriesGroupNode(QueriesTreeContext context) {
    super(context);
  }

  @Override
  protected void doUpdate() {
    getPresentation().addText("Predefined Queries", SimpleTextAttributes.REGULAR_ATTRIBUTES);
  }

  @Override
  public Object[] getEqualityObjects() {
    return new Object[] {getServer().getUri(), WorkItemsQuery.class};
  }

  @Override
  public SimpleNode[] getChildren() {
    List<SimpleNode> result = new ArrayList<SimpleNode>();
    for (WorkItemsQuery query : WorkItemsQuery.values()) {
      result.add(new PredefinedQueryNode(myQueriesTreeContext, query));
    }
    return result.toArray(new SimpleNode[result.size()]);
  }
}
