package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.vcs.VcsException;
import com.intellij.ui.SimpleTextAttributes;
import com.intellij.ui.treeStructure.SimpleNode;
import com.intellij.ui.treeStructure.SimpleTree;
import org.jetbrains.tfsIntegration.core.tfs.TfsExecutionUtil;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItemsQuery;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class PredefinedQueryNode extends BaseQueryNode {
  private final WorkItemsQuery myQuery;

  public PredefinedQueryNode(QueriesTreeContext context, WorkItemsQuery query) {
    super(context);
    if (query == null) {
      throw new IllegalArgumentException(
          "Argument for @NotNull parameter 'query' of org/jetbrains/tfsIntegration/ui/PredefinedQueryNode.<init> must not be null");
    }
    myQuery = query;
  }

  @Override
  protected void doUpdate() {
    getPresentation().addText(myQuery.toString(), SimpleTextAttributes.REGULAR_ATTRIBUTES);
  }

  @Override
  public Object[] getEqualityObjects() {
    return new Object[] {myQuery};
  }

  @Override
  public SimpleNode[] getChildren() {
    return NO_CHILDREN;
  }

  @Override
  public boolean isAlwaysLeaf() {
    return true;
  }

  @Override
  public void handleSelection(final SimpleTree tree) {
    if (tree == null) {
      throw new IllegalArgumentException(
          "Argument for @NotNull parameter 'tree' of org/jetbrains/tfsIntegration/ui/PredefinedQueryNode.handleSelection must not be null");
    }
    myQueriesTreeContext.queryWorkItems(new TfsExecutionUtil.Process<WorkItemsQueryResult>() {
      @Override
      public WorkItemsQueryResult run() throws TfsException, VcsException {
        return new WorkItemsQueryResult(myQuery.queryWorkItems(getServer(), tree, null));
      }
    });
  }
}
