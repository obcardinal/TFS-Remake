package org.jetbrains.tfsIntegration.ui;

import com.intellij.ide.projectView.PresentationData;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.ui.SimpleTextAttributes;
import com.intellij.ui.treeStructure.SimpleNode;
import com.intellij.util.ObjectUtils;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlPath;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.ui.servertree.TfsErrorTreeNode;
import org.jetbrains.tfsIntegration.wit.WitSavedQuery;

public class SavedQueryFolderNode extends BaseQueryNode {
   @Nullable
   private final WitSavedQuery myQueryFolder;
   @Nullable
   private final String myProjectName;

   public SavedQueryFolderNode(@NotNull QueriesTreeContext context, @NotNull String projectName, @NotNull WitSavedQuery folder) {
      super(context);
      if (context == null) {
         $$$reportNull$$$0(0);
      }
      this.myQueryFolder = folder;
      this.myProjectName = projectName;
   }

   public SavedQueryFolderNode(@NotNull QueriesTreeContext context, @NotNull String projectPath) {
      super(context);
      if (context == null) {
         $$$reportNull$$$0(2);
      }
      this.myQueryFolder = null;
      this.myProjectName = VersionControlPath.getTeamProject(projectPath);
   }

   protected void doUpdate() {
      PresentationData presentation = this.getPresentation();
      presentation.addText(this.getQueryFolderName(), SimpleTextAttributes.REGULAR_ATTRIBUTES);
   }

   public boolean isAlwaysShowPlus() {
      return true;
   }

   @NotNull
   public Object[] getEqualityObjects() {
      Object[] var10000 = new Object[]{this.getQueryFolderName()};
      if (var10000 == null) {
         $$$reportNull$$$0(4);
      }

      return var10000;
   }

   public boolean isProject() {
      return this.myQueryFolder == null;
   }

   @NotNull
   public SimpleNode[] getChildren() {
      ArrayList result = new ArrayList();

      try {
         result.addAll((Collection)TfsUtil.forcePluginClassLoader(() -> {
            return this.getChildren(this.getQueryFolder());
         }));
      } catch (VcsException var3) {
         result.add(this.buildErrorNode(var3));
      } catch (TfsException var4) {
         result.add(this.buildErrorNode(new VcsException(var4)));
      } catch (Throwable var5) {
         if (var5 instanceof RuntimeException) {
            throw (RuntimeException)var5;
         }
         if (var5 instanceof Error) {
            throw (Error)var5;
         }
         result.add(this.buildErrorNode(new VcsException(var5)));
      }

      SimpleNode[] var10000 = (SimpleNode[])result.toArray(new SimpleNode[0]);
      if (var10000 == null) {
         $$$reportNull$$$0(5);
      }

      return var10000;
   }

   @NotNull
   private List<SimpleNode> getChildren(@NotNull WitSavedQuery folder) {
      if (folder == null) {
         $$$reportNull$$$0(6);
      }

      List<SimpleNode> result = new ArrayList();
      for(WitSavedQuery item : folder.getChildren()) {
         SimpleNode child;
         if (item.getKind().isFolder()) {
            child = new SavedQueryFolderNode(this.myQueriesTreeContext, this.myProjectName, item);
         } else {
            child = new SavedQueryDefinitionNode(this.myQueriesTreeContext, this.myProjectName, item);
         }

         result.add(child);
      }

      if (result == null) {
         $$$reportNull$$$0(7);
      }

      return result;
   }

   @NotNull
   private SimpleNode buildErrorNode(@NotNull Exception e) {
      if (e == null) {
         $$$reportNull$$$0(8);
      }

      return new TfsErrorTreeNode(this, e.getMessage());
   }

   @NotNull
   private String getQueryFolderName() {
      String var10000 = (String)ObjectUtils.assertNotNull(this.myQueryFolder != null ? this.myQueryFolder.getName() : this.myProjectName);
      if (var10000 == null) {
         $$$reportNull$$$0(9);
      }

      return var10000;
   }

   @NotNull
   private WitSavedQuery getQueryFolder() throws VcsException, TfsException {
      WitSavedQuery result;
      if (this.myQueryFolder != null) {
         if (this.myQueryFolder.hasChildren() && !this.myQueryFolder.hasLoadedChildren() && this.myQueryFolder.getPath() != null) {
            result = this.myQueriesTreeContext.getSavedQuery(this.myProjectName, this.myQueryFolder.getPath());
         } else {
            result = this.myQueryFolder;
         }
      } else {
         result = this.myQueriesTreeContext.getSavedQueryHierarchy(this.myProjectName);
      }

      if (result == null) {
         $$$reportNull$$$0(10);
      }

      return result;
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
