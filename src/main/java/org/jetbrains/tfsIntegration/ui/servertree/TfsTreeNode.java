package org.jetbrains.tfsIntegration.ui.servertree;

import com.intellij.ide.projectView.PresentationData;
import com.intellij.openapi.fileTypes.FileTypeManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Condition;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.ui.SimpleTextAttributes;
import com.intellij.ui.treeStructure.SimpleNode;
import com.intellij.util.PlatformIcons;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Item;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlPath;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.ui.UiConstants;

public class TfsTreeNode extends SimpleNode {
   private static final SimpleTextAttributes VIRTUAL_ATTRS;
   private final TfsTreeContext myTreeContext;
   private final String myPath;
   private final boolean myIsDirectory;
   private final boolean myVirtual;
   private final Collection<TfsTreeNode> myVirtualChildren;

   public TfsTreeNode(@NotNull Object projectOrComponent, ServerInfo server, boolean foldersOnly, @Nullable Condition<String> pathFilter) {
      super(projectOrComponent instanceof Project ? (Project)projectOrComponent : null);
      this.myVirtualChildren = new ArrayList();
      this.myTreeContext = new TfsTreeContext(server, foldersOnly, projectOrComponent, pathFilter);
      this.myPath = "$/";
      this.myIsDirectory = true;
      this.myVirtual = false;
   }

   private TfsTreeNode(TfsTreeNode parent, String path, boolean isDirectory, boolean virtual) {
      super(parent);
      this.myVirtualChildren = new ArrayList();
      this.myPath = path;
      this.myIsDirectory = isDirectory;
      this.myVirtual = virtual;
      this.myTreeContext = parent.myTreeContext;
   }

   @NotNull
   public SimpleNode[] getChildren() {
      SimpleNode[] var10000;
      if (!this.myIsDirectory) {
         var10000 = NO_CHILDREN;
         if (NO_CHILDREN == null) {
            $$$reportNull$$$0(1);
         }

         return var10000;
      } else {
         List children;
         try {
            children = this.myTreeContext.getChildItems(this.myPath);
         } catch (TfsException var5) {
            var10000 = new SimpleNode[]{new TfsErrorTreeNode(this, var5.getMessage())};
            if (var10000 == null) {
               $$$reportNull$$$0(2);
            }

            return var10000;
         }

         List<TfsTreeNode> result = new ArrayList(this.getVirtualChildrenSnapshot());
         for (Object child : children) {
            Item childItem = (Item)child;
            result.add(new TfsTreeNode(this, childItem.getItem(), childItem.getType() == ItemType.Folder, false));
         }

         var10000 = (SimpleNode[])result.toArray(new SimpleNode[0]);
         if (var10000 == null) {
            $$$reportNull$$$0(3);
         }

         return var10000;
      }
   }

   protected void update(@NotNull PresentationData presentation) {
      if (presentation == null) {
         $$$reportNull$$$0(4);
      }

      if (this.isRoot()) {
         presentation.addText(this.myTreeContext.myServer.getPresentableUri(), this.getPlainAttributes());
         presentation.setIcon(UiConstants.ICON_SERVER);
      } else {
         if (this.isDirectory()) {
            presentation.setIcon(PlatformIcons.FOLDER_ICON);
         } else {
            presentation.setIcon(FileTypeManager.getInstance().getFileTypeByFileName(this.getFileName()).getIcon());
         }

         SimpleTextAttributes attrs;
         if (this.myVirtual) {
            attrs = VIRTUAL_ATTRS;
         } else if (this.myTreeContext.isAccepted(this.myPath)) {
            attrs = this.getPlainAttributes();
         } else {
            attrs = SimpleTextAttributes.GRAYED_ATTRIBUTES;
         }

         presentation.addText(this.getFileName(), attrs);
      }

   }

   public String getFileName() {
      return VersionControlPath.getLastComponent(this.myPath);
   }

   public boolean isDirectory() {
      return this.myIsDirectory;
   }

   public boolean isRoot() {
      return "$/".equals(this.myPath);
   }

   @NotNull
   public String getPath() {
      String var10000 = this.myPath;
      if (this.myPath == null) {
         $$$reportNull$$$0(5);
      }

      return var10000;
   }

   private TfsTreeNode createFakeChild(String name) {
      String childPath = VersionControlPath.getCombinedServerPath(this.myPath, name);
      return new TfsTreeNode(this, childPath, false, false);
   }

   @NotNull
   public Object[] getEqualityObjects() {
      Object[] var10000 = new Object[]{this.myPath};
      if (var10000 == null) {
         $$$reportNull$$$0(6);
      }

      return var10000;
   }

   @Nullable
   public TfsTreeNode createForSelection(String serverPath) {
      if (!StringUtil.isEmpty(serverPath) && !"$/".equals(serverPath)) {
         TfsTreeNode result = this;
         String[] components = VersionControlPath.getPathComponents(serverPath);

         for(int i = 1; i < components.length; ++i) {
            result = result.createFakeChild(components[i]);
         }

         return result;
      } else {
         return this;
      }
   }

   public TfsTreeNode createVirtualSubfolder(String folderName) {
      String childPath = VersionControlPath.getCombinedServerPath(this.myPath, folderName);
      TfsTreeNode child = new TfsTreeNode(this, childPath, true, true);
      synchronized(this.myVirtualChildren) {
         this.myVirtualChildren.add(child);
      }
      return child;
   }

   private Collection<TfsTreeNode> getVirtualChildrenSnapshot() {
      synchronized(this.myVirtualChildren) {
         return new ArrayList(this.myVirtualChildren);
      }
   }

   static {
      VIRTUAL_ATTRS = SimpleTextAttributes.SYNTHETIC_ATTRIBUTES;
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
