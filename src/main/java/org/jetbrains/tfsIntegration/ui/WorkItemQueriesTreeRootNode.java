package org.jetbrains.tfsIntegration.ui;

import com.intellij.ui.treeStructure.SimpleNode;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.jetbrains.annotations.NotNull;

public class WorkItemQueriesTreeRootNode extends BaseQueryNode {
   @NotNull
   private final PredefinedQueriesGroupNode myPredefinedQueriesGroupNode;

   public WorkItemQueriesTreeRootNode(@NotNull QueriesTreeContext context) {
      super(context);
      this.myPredefinedQueriesGroupNode = new PredefinedQueriesGroupNode(this.myQueriesTreeContext);
   }

   @NotNull
   public PredefinedQueriesGroupNode getPredefinedQueriesGroupNode() {
      PredefinedQueriesGroupNode var10000 = this.myPredefinedQueriesGroupNode;
      if (this.myPredefinedQueriesGroupNode == null) {
         $$$reportNull$$$0(1);
      }

      return var10000;
   }

   @NotNull
   public Object[] getEqualityObjects() {
      Object[] var10000 = new Object[]{this.getServer().getUri()};
      if (var10000 == null) {
         $$$reportNull$$$0(2);
      }

      return var10000;
   }

   @NotNull
   public SimpleNode[] getChildren() {
      List<SimpleNode> result = new ArrayList();
      result.add(this.myPredefinedQueriesGroupNode);
      Iterator var2 = this.getState().getProjectPaths(this.getServer()).iterator();

      while(var2.hasNext()) {
         String projectPath = (String)var2.next();
         result.add(new SavedQueryFolderNode(this.myQueriesTreeContext, projectPath));
      }

      SimpleNode[] var10000 = (SimpleNode[])result.toArray(new SimpleNode[0]);
      if (var10000 == null) {
         $$$reportNull$$$0(3);
      }

      return var10000;
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
