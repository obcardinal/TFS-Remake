package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.vcs.VcsException;
import com.intellij.ui.SimpleTextAttributes;
import com.intellij.ui.treeStructure.SimpleNode;
import com.intellij.ui.treeStructure.SimpleTree;
import java.util.List;
import org.jetbrains.tfsIntegration.core.tfs.ModernTfvcVersionControlServer;
import org.jetbrains.tfsIntegration.core.tfs.TfsExecutionUtil;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlServer;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItem;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.wit.WitSavedQuery;
import org.jetbrains.tfsIntegration.wit.WitUnsupportedOperationException;

public class SavedQueryDefinitionNode extends BaseQueryNode {
  private final WitSavedQuery myQueryDefinition;
  private final String myProjectName;

  public SavedQueryDefinitionNode(QueriesTreeContext context, WitSavedQuery definition) {
    this(context, null, definition);
  }

  public SavedQueryDefinitionNode(QueriesTreeContext context, String projectName, WitSavedQuery definition) {
    super(context);
    if (definition == null) {
      throw new IllegalArgumentException("definition must not be null");
    }
    myQueryDefinition = definition;
    myProjectName = projectName;
  }

  @Override
  protected void doUpdate() {
    getPresentation().addText(myQueryDefinition.getName(), SimpleTextAttributes.REGULAR_ATTRIBUTES);
  }

  @Override
  public Object[] getEqualityObjects() {
    return new Object[] { myQueryDefinition.getId() };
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
  public void handleSelection(SimpleTree tree) {
    final boolean isList = isListQuery();
    myQueriesTreeContext.queryWorkItems(new TfsExecutionUtil.Process<WorkItemsQueryResult>() {
      @Override
      public WorkItemsQueryResult run() throws TfsException, VcsException {
        return isList ? runListQuery() : runLinkQuery();
      }
    });
  }

  private boolean isListQuery() {
    return myQueryDefinition.getKind().isFlat();
  }

  private WorkItemsQueryResult runListQuery() throws TfsException {
    VersionControlServer vcs = getServer().getVCS();
    if (vcs instanceof ModernTfvcVersionControlServer) {
      try {
        List<WorkItem> items = ((ModernTfvcVersionControlServer) vcs)
            .queryWorkItemsByWiql(myQueryDefinition.getQueryText(), myProjectName, "Query Work Items");
        return new WorkItemsQueryResult(items);
      } catch (WitUnsupportedOperationException e) {
        throw new TfsException("Saved WIT query is not supported by REST: " + e.getMessage(), e);
      }
    }
    throw new TfsException("Saved WIT queries require the modern REST client.");
  }

  private WorkItemsQueryResult runLinkQuery() throws TfsException {
    VersionControlServer vcs = getServer().getVCS();
    if (vcs instanceof ModernTfvcVersionControlServer) {
      try {
        return ((ModernTfvcVersionControlServer) vcs)
            .queryWorkItemRelationsByWiql(myQueryDefinition.getQueryText(), myProjectName, "Query Linked Work Items");
      } catch (WitUnsupportedOperationException e) {
        throw new TfsException("Saved WIT relation query is not supported by REST: " + e.getMessage(), e);
      }
    }
    throw new TfsException("Saved WIT relation queries require the modern REST client.");
  }
}
