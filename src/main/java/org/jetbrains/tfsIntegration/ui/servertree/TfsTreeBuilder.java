package org.jetbrains.tfsIntegration.ui.servertree;

import com.intellij.ide.util.treeView.AbstractTreeBuilder;
import com.intellij.ide.util.treeView.AbstractTreeStructure;
import com.intellij.ide.util.treeView.NodeDescriptor;
import com.intellij.openapi.application.Application;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.ui.treeStructure.SimpleTreeStructure.Impl;
import java.util.Comparator;
import javax.swing.JTree;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import org.jetbrains.annotations.NotNull;

public class TfsTreeBuilder extends AbstractTreeBuilder {
   private static final Logger LOG = Logger.getInstance(TfsTreeBuilder.class.getName());
   private static final Comparator<NodeDescriptor> COMPARATOR = (o1, o2) -> {
      if (o1 instanceof TfsErrorTreeNode) {
         return o2 instanceof TfsErrorTreeNode ? ((TfsErrorTreeNode)o1).getMessage().compareTo(((TfsErrorTreeNode)o2).getMessage()) : -1;
      } else if (o2 instanceof TfsErrorTreeNode) {
         return 1;
      } else {
         TfsTreeNode n1 = (TfsTreeNode)o1;
         TfsTreeNode n2 = (TfsTreeNode)o2;
         if (n1.isDirectory() && !n2.isDirectory()) {
            return -1;
         } else {
            return !n1.isDirectory() && n2.isDirectory() ? 1 : n1.getFileName().compareToIgnoreCase(n2.getFileName());
         }
      }
   };

   public static TfsTreeBuilder createInstance(@NotNull TfsTreeNode root, @NotNull JTree tree) {
      if (root == null) {
         $$$reportNull$$$0(0);
      }

      if (tree == null) {
         $$$reportNull$$$0(1);
      }

      DefaultTreeModel treeModel = new DefaultTreeModel(new DefaultMutableTreeNode(root));
      tree.setModel(treeModel);
      return new TfsTreeBuilder(tree, treeModel, new Impl(root) {
         public boolean isToBuildChildrenInBackground(@NotNull Object element) {
            if (element == null) {
               $$$reportNull$$$0(0);
            }

            return true;
         }

         public boolean isAlwaysLeaf(@NotNull Object element) {
            if (element == null) {
               $$$reportNull$$$0(1);
            }

            if (element instanceof TfsTreeNode) {
               return !((TfsTreeNode)element).isDirectory();
            } else {
               TfsTreeBuilder.LOG.assertTrue(element instanceof TfsErrorTreeNode);
               return true;
            }
         }
      });
   }

   public TfsTreeBuilder(JTree tree, DefaultTreeModel treeModel, AbstractTreeStructure treeStructure) {
      super(tree, treeModel, treeStructure, COMPARATOR);
   }

   protected void runBackgroundLoading(@NotNull Runnable runnable) {
      if (runnable == null) {
         $$$reportNull$$$0(2);
      }

      if (this.isDisposed()) {
         return;
      }
      Application application = ApplicationManager.getApplication();
      if (application == null || application.isDisposed() || application.isDisposeInProgress()) {
         return;
      }
      application.executeOnPooledThread(runnable);
   }

   protected boolean isAutoExpandNode(NodeDescriptor nodeDescriptor) {
      if (nodeDescriptor instanceof TfsErrorTreeNode) {
         return true;
      } else if (!(nodeDescriptor instanceof TfsTreeNode)) {
         return false;
      } else {
         return !((TfsTreeNode)nodeDescriptor).isDirectory() || ((TfsTreeNode)nodeDescriptor).isRoot();
      }
   }

   protected boolean isAlwaysShowPlus(NodeDescriptor descriptor) {
      if (descriptor instanceof TfsTreeNode) {
         return ((TfsTreeNode)descriptor).isDirectory();
      } else {
         LOG.assertTrue(descriptor instanceof TfsErrorTreeNode);
         return false;
      }
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
