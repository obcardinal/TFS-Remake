package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Pair;
import com.intellij.openapi.vcs.AbstractVcsHelper;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.changes.ContentRevision;
import com.intellij.openapi.vcs.diff.DiffProvider;
import com.intellij.openapi.vcs.diff.ItemLatestState;
import com.intellij.openapi.vcs.history.VcsRevisionNumber;
import com.intellij.openapi.vcs.history.VcsRevisionNumber.Int;
import com.intellij.openapi.vfs.VirtualFile;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.DeletedState;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ExtendedItem;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Item;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.RecursionType;
import java.util.Collection;
import java.util.Collections;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.revision.TFSContentRevision;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.core.tfs.TfsRevisionNumber;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;
import org.jetbrains.tfsIntegration.core.tfs.RestTfvcExplicitWorkspaceMappingProvider;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.Workstation;
import org.jetbrains.tfsIntegration.core.tfs.version.LatestVersionSpec;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class TFSDiffProvider implements DiffProvider {
   @NotNull
   private final Project myProject;

   public TFSDiffProvider(@NotNull Project project) {
      if (project == null) {
         $$$reportNull$$$0(0);
      }

      this.myProject = project;
   }

   @Nullable
   public ItemLatestState getLastRevision(VirtualFile virtualFile) {
      FilePath localPath = TfsFileUtil.getFilePath(virtualFile);
      return this.getLastRevision(localPath);
   }

   @Nullable
   public ContentRevision createFileContent(VcsRevisionNumber vcsRevisionNumber, VirtualFile virtualFile) {
      if (VcsRevisionNumber.NULL.equals(vcsRevisionNumber)) {
         return null;
      } else {
         FilePath path = TfsFileUtil.getFilePath(virtualFile);

         try {
               TfsRevisionNumber revisionNumber = (TfsRevisionNumber)vcsRevisionNumber;
               MarkerRevisionContext markerContext = this.findMarkerRevisionContext(path, revisionNumber.getValue());
               if (markerContext != null) {
                  return TFSContentRevision.create(
                     this.myProject,
                     markerContext.workspace,
                     path,
                     markerContext.marker.getServerPath(),
                     markerContext.marker.getLocalVersion());
               }
	            Pair workspaceAndItem = TfsUtil.getWorkspaceAndExtendedItem(path, this.myProject, TFSBundle.message("loading.item"));
	            if (workspaceAndItem != null && workspaceAndItem.second != null) {
	               WorkspaceInfo workspace = (WorkspaceInfo)workspaceAndItem.first;
	               ExtendedItem item = (ExtendedItem)workspaceAndItem.second;
	               String serverPath = serverPath(item);
	               if (serverPath != null) {
	                  return TFSContentRevision.create(this.myProject, workspace, path, serverPath, revisionNumber.getValue());
	               }
	               int itemId = revisionNumber.getItemId() != Integer.MIN_VALUE ? revisionNumber.getItemId() : item.getItemid();
	               return TFSContentRevision.create(this.myProject, workspace, revisionNumber.getValue(), itemId);
	            } else {
	               return null;
	            }
         } catch (TfsException var7) {
            AbstractVcsHelper.getInstance(this.myProject).showError(new VcsException(var7), "TFS");
            return null;
         }
	      }
	   }

	   private static String serverPath(ExtendedItem item) {
	      if (item == null) {
	         return null;
	      }
	      if (isServerPath(item.getSitem())) {
	         return item.getSitem();
	      }
	      if (isServerPath(item.getTitem())) {
	         return item.getTitem();
	      }
	      return null;
	   }

	   private static boolean isServerPath(String value) {
	      return value != null && value.replace('\\', '/').startsWith("$/");
	   }
	
	   @Nullable
	   public VcsRevisionNumber getCurrentRevision(VirtualFile virtualFile) {
      FilePath localPath = TfsFileUtil.getFilePath(virtualFile);
      MarkerRevisionContext markerContext = this.findMarkerRevisionContext(localPath, Integer.MIN_VALUE);
      if (markerContext != null && markerContext.marker.getLocalVersion() > 0) {
         int itemId = markerContext.marker.getItemId() > RestTfvcVerifiedLocalVersionStore.UNKNOWN_ITEM_ID
            ? markerContext.marker.getItemId()
            : Integer.MIN_VALUE;
         return new TfsRevisionNumber(markerContext.marker.getLocalVersion(), itemId);
      }
      return TfsUtil.getCurrentRevisionNumber(localPath, this.myProject, TFSBundle.message("loading.item"));
   }

   public ItemLatestState getLastRevision(FilePath localPath) {
      try {
         Collection workspaces;
         try {
            workspaces = Workstation.getInstance().findWorkspaces(localPath, false, this.myProject);
         } catch (ProcessCanceledException e) {
            throw e;
         } catch (TfsException e) {
            workspaces = Collections.emptyList();
         } catch (RuntimeException e) {
            workspaces = Collections.emptyList();
         } catch (LinkageError e) {
            workspaces = Collections.emptyList();
         }
         if (workspaces.isEmpty()) {
            RestTfvcExplicitWorkspaceMappingProvider.ExplicitMapping explicitMapping =
                RestTfvcExplicitWorkspaceMappingProvider.findMapping(this.myProject, localPath, false);
            if (explicitMapping == null) {
               return new ItemLatestState(VcsRevisionNumber.NULL, false, false);
            }
            WorkspaceInfo workspace = explicitMapping.getWorkspace();
            Item item = workspace.getServer().getVCS().queryItem(
                workspace.getName(),
                workspace.getOwnerName(),
                explicitMapping.getServerPath(),
                LatestVersionSpec.INSTANCE,
                DeletedState.Any,
                false,
                this.myProject,
                TFSBundle.message("loading.item"));
            if (item != null) {
               Int revisionNumber = new TfsRevisionNumber(item.getCs(), item.getItemid());
               return new ItemLatestState(revisionNumber, item.getDid() == Integer.MIN_VALUE, false);
            }
            return new ItemLatestState(VcsRevisionNumber.NULL, false, false);
         } else {
            WorkspaceInfo workspace = (WorkspaceInfo)workspaces.iterator().next();
            ExtendedItem extendedItem = workspace.getServer().getVCS().getExtendedItem(workspace.getName(), workspace.getOwnerName(), localPath, RecursionType.None, DeletedState.Any, this.myProject, TFSBundle.message("loading.item"));
            if (extendedItem == null) {
               return new ItemLatestState(VcsRevisionNumber.NULL, false, false);
            } else {
               Item item = workspace.getServer().getVCS().queryItem(workspace.getName(), workspace.getOwnerName(), extendedItem.getSitem(), LatestVersionSpec.INSTANCE, DeletedState.Any, false, this.myProject, TFSBundle.message("loading.item"));
               if (item != null) {
                  Int revisionNumber = new TfsRevisionNumber(item.getCs(), item.getItemid());
                  return new ItemLatestState(revisionNumber, item.getDid() == Integer.MIN_VALUE, false);
               } else {
                  return new ItemLatestState(VcsRevisionNumber.NULL, false, false);
               }
            }
         }
      } catch (TfsException var7) {
         AbstractVcsHelper.getInstance(this.myProject).showError(new VcsException(var7.getMessage(), var7), "TFS");
         return new ItemLatestState(VcsRevisionNumber.NULL, false, false);
      }
   }

   public VcsRevisionNumber getLatestCommittedRevision(VirtualFile vcsRoot) {
      return null;
   }

   @Nullable
   private MarkerRevisionContext findMarkerRevisionContext(FilePath localPath, int expectedChangeset) {
      if (localPath == null) {
         return null;
      }
      RestTfvcExplicitWorkspaceMappingProvider.ExplicitMapping explicitMapping =
          RestTfvcExplicitWorkspaceMappingProvider.findMapping(this.myProject, localPath, false);
      if (explicitMapping != null) {
         MarkerRevisionContext context =
             findMarkerRevisionContext(explicitMapping.getWorkspace(), localPath, explicitMapping.getServerPath(), expectedChangeset);
         if (context != null) {
            return context;
         }
      }

      Collection workspaces;
      try {
         workspaces = Workstation.getInstance().findWorkspaces(localPath, false, this.myProject);
      } catch (ProcessCanceledException e) {
         throw e;
      } catch (TfsException e) {
         workspaces = Collections.emptyList();
      } catch (RuntimeException e) {
         workspaces = Collections.emptyList();
      } catch (LinkageError e) {
         workspaces = Collections.emptyList();
      }
      if (workspaces.isEmpty()) {
         return null;
      }
      WorkspaceInfo workspace = (WorkspaceInfo)workspaces.iterator().next();
      return findMarkerRevisionContext(workspace, localPath, null, expectedChangeset);
   }

   @Nullable
   private MarkerRevisionContext findMarkerRevisionContext(WorkspaceInfo workspace,
                                                           FilePath localPath,
                                                           @Nullable String expectedServerPath,
                                                           int expectedChangeset) {
      RestTfvcVerifiedLocalVersionEntry marker =
          expectedChangeset > 0
              ? RestTfvcVerifiedLocalVersionStore.find(this.myProject, workspace, localPath, expectedServerPath)
              : RestTfvcVerifiedLocalVersionStore.findValid(this.myProject, workspace, localPath, expectedServerPath);
      if (marker == null || marker.getLocalVersion() <= 0 || !isServerPath(marker.getServerPath())) {
         return null;
      }
      if (expectedChangeset > 0 && marker.getLocalVersion() != expectedChangeset) {
         return null;
      }
      return new MarkerRevisionContext(workspace, marker);
   }

   private static final class MarkerRevisionContext {
      private final WorkspaceInfo workspace;
      private final RestTfvcVerifiedLocalVersionEntry marker;

      private MarkerRevisionContext(WorkspaceInfo workspace, RestTfvcVerifiedLocalVersionEntry marker) {
         this.workspace = workspace;
         this.marker = marker;
      }
   }

   // $FF: synthetic method
   private static void $$$reportNull$$$0(int var0) {
      throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", "project", "org/jetbrains/tfsIntegration/core/TFSDiffProvider", "<init>"));
   }
}
