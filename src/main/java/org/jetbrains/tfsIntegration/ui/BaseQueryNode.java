package org.jetbrains.tfsIntegration.ui;

import com.intellij.ui.treeStructure.SimpleNode;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.checkin.CheckinParameters;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;

public abstract class BaseQueryNode extends SimpleNode {
  protected final QueriesTreeContext myQueriesTreeContext;

  protected BaseQueryNode(@NotNull QueriesTreeContext context) {
    if (context == null) {
      throw new IllegalArgumentException(
          "Argument for @NotNull parameter 'context' of org/jetbrains/tfsIntegration/ui/BaseQueryNode.<init> must not be null");
    }
    myQueriesTreeContext = context;
  }

  @NotNull
  protected ServerInfo getServer() {
    ServerInfo server = myQueriesTreeContext.getServer();
    if (server == null) {
      throw new IllegalStateException(
          "@NotNull method org/jetbrains/tfsIntegration/ui/BaseQueryNode.getServer must not return null");
    }
    return server;
  }

  @NotNull
  protected CheckinParameters getState() {
    CheckinParameters state = myQueriesTreeContext.getState();
    if (state == null) {
      throw new IllegalStateException(
          "@NotNull method org/jetbrains/tfsIntegration/ui/BaseQueryNode.getState must not return null");
    }
    return state;
  }
}
