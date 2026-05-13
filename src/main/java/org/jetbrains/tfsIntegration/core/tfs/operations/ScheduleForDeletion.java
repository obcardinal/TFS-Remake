package org.jetbrains.tfsIntegration.core.tfs.operations;

import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsException;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType_type0;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.GetOperation;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.PendingChange;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.RecursionType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.core.RestTfvcPendingAddStore;
import org.jetbrains.tfsIntegration.core.RestTfvcPendingDeleteStore;
import org.jetbrains.tfsIntegration.core.RestTfvcPendingRemoveStore;
import org.jetbrains.tfsIntegration.core.TfsPostUpdateRefresh;
import org.jetbrains.tfsIntegration.core.TFSBundle;
import org.jetbrains.tfsIntegration.core.TFSVcs;
import org.jetbrains.tfsIntegration.core.tfs.ChangeTypeMask;
import org.jetbrains.tfsIntegration.core.tfs.ItemPath;
import org.jetbrains.tfsIntegration.core.tfs.RestTfvcExplicitWorkspaceMappingProvider;
import org.jetbrains.tfsIntegration.core.tfs.ResultWithFailures;
import org.jetbrains.tfsIntegration.core.tfs.RootsCollection;
import org.jetbrains.tfsIntegration.core.tfs.ServerStatus;
import org.jetbrains.tfsIntegration.core.tfs.StatusProvider;
import org.jetbrains.tfsIntegration.core.tfs.StatusVisitor;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlPath;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class ScheduleForDeletion {
   private static final String NO_SAFE_SERVER_PATH_MESSAGE =
      "Remove from TFS needs a known TFVC server path for local workspace pending-remove state.";
   private static final String DIRECTORY_UNSUPPORTED_MESSAGE =
      "Remove from TFS for TFVC local workspaces currently supports files only; directory pending-remove is not implemented yet.";
   private static final String LOCAL_FILE_REQUIRED_MESSAGE =
      "Remove from TFS in standalone local-workspace mode keeps the local file; missing-file delete scheduling is not implemented yet.";
   private static final String MISSING_DELETE_NO_SAFE_SERVER_PATH_MESSAGE =
      "Remove from VCS needs a known TFVC server path for local workspace missing-file delete scheduling.";
   private static final String MISSING_DELETE_DIRECTORY_UNSUPPORTED_MESSAGE =
      "Remove from VCS for TFVC local workspaces currently supports files only; directory missing-file delete is not implemented yet.";
   private static final String PENDING_DELETE_STORE_UNAVAILABLE_MESSAGE =
      "Remove from VCS could not persist source-owned local workspace pending-delete state.";
   private static final String PENDING_REMOVE_STORE_UNAVAILABLE_MESSAGE =
      "Remove from TFS could not persist source-owned local workspace pending-remove state.";

   public ScheduleForDeletion() {
   }

   public static Collection<VcsException> execute(Project project, WorkspaceInfo workspace, List<ItemPath> paths) {
      if (workspace.isLocal()) {
         return scheduleLocalWorkspacePendingRemove(project, workspace, paths);
      }

      ArrayList errors = new ArrayList();

      try {
         RootsCollection.ItemPathRootsCollection roots = new RootsCollection.ItemPathRootsCollection(paths);
         Collection<PendingChange> pendingChanges = workspace.getServer().getVCS().queryPendingSetsByLocalPaths(workspace.getName(), workspace.getOwnerName(), roots, RecursionType.Full, project, TFSBundle.message("loading.changes"));
         Collection<String> revert = new ArrayList();
         Iterator var7 = pendingChanges.iterator();

         while(var7.hasNext()) {
            PendingChange pendingChange = (PendingChange)var7.next();
            ChangeTypeMask change = new ChangeTypeMask(pendingChange.getChg());
            if (!change.contains(ChangeType_type0.Delete)) {
               revert.add(pendingChange.getItem());
            }
         }

         UndoPendingChanges.UndoPendingChangesResult undoResult = UndoPendingChanges.execute(project, workspace, revert, true, ApplyProgress.EMPTY, false);
         errors.addAll(undoResult.errors);
         List<ItemPath> undoneRoots = new ArrayList(roots.size());
         Iterator var16 = roots.iterator();

         while(var16.hasNext()) {
            ItemPath originalRoot = (ItemPath)var16.next();
            ItemPath undoneRoot = (ItemPath)undoResult.undonePaths.get(originalRoot);
            undoneRoots.add(undoneRoot != null ? undoneRoot : originalRoot);
         }

         final List<FilePath> scheduleForDeletion = new ArrayList();
         StatusProvider.visitByStatus(workspace, undoneRoots, false, (ProgressIndicator)null, new StatusVisitor() {
            public void unversioned(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
               if (localPath == null) {
                  $$$reportNull$$$0(0);
               }

               if (serverStatus == null) {
                  $$$reportNull$$$0(1);
               }

            }

            public void deleted(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
               if (localPath == null) {
                  $$$reportNull$$$0(2);
               }

               if (serverStatus == null) {
                  $$$reportNull$$$0(3);
               }

            }

            public void checkedOutForEdit(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
               if (localPath == null) {
                  $$$reportNull$$$0(4);
               }

               if (serverStatus == null) {
                  $$$reportNull$$$0(5);
               }

               TFSVcs.error("Unexpected status " + serverStatus.getClass().getName() + " for " + localPath.getPresentableUrl());
            }

            public void scheduledForAddition(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
               if (localPath == null) {
                  $$$reportNull$$$0(6);
               }

               if (serverStatus == null) {
                  $$$reportNull$$$0(7);
               }

               TFSVcs.error("Unexpected status " + serverStatus.getClass().getName() + " for " + localPath.getPresentableUrl());
            }

            public void scheduledForDeletion(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
               if (localPath == null) {
                  $$$reportNull$$$0(8);
               }

               if (serverStatus == null) {
                  $$$reportNull$$$0(9);
               }

               TFSVcs.error("Unexpected status " + serverStatus.getClass().getName() + " for " + localPath.getPresentableUrl());
            }

            public void outOfDate(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
               if (localPath == null) {
                  $$$reportNull$$$0(10);
               }

               if (serverStatus == null) {
                  $$$reportNull$$$0(11);
               }

               scheduleForDeletion.add(localPath);
            }

            public void upToDate(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
               if (localPath == null) {
                  $$$reportNull$$$0(12);
               }

               if (serverStatus == null) {
                  $$$reportNull$$$0(13);
               }

               scheduleForDeletion.add(localPath);
            }

            public void renamed(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
               if (localPath == null) {
                  $$$reportNull$$$0(14);
               }

               if (serverStatus == null) {
                  $$$reportNull$$$0(15);
               }

               TFSVcs.error("Unexpected status " + serverStatus.getClass().getName() + " for " + localPath.getPresentableUrl());
            }

            public void renamedCheckedOut(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
               if (localPath == null) {
                  $$$reportNull$$$0(16);
               }

               if (serverStatus == null) {
                  $$$reportNull$$$0(17);
               }

               TFSVcs.error("Unexpected status " + serverStatus.getClass().getName() + " for " + localPath.getPresentableUrl());
            }

            public void undeleted(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
               if (localPath == null) {
                  $$$reportNull$$$0(18);
               }

               if (serverStatus == null) {
                  $$$reportNull$$$0(19);
               }

               TFSVcs.error("Unexpected status " + serverStatus.getClass().getName() + " for " + localPath.getPresentableUrl());
            }
         }, project);
         ResultWithFailures<GetOperation> schedulingForDeletionResults = workspace.getServer().getVCS().scheduleForDeletionAndUpateLocalVersion(workspace.getName(), workspace.getOwnerName(), scheduleForDeletion, project, TFSBundle.message("scheduling.for.deletion"));
         errors.addAll(TfsUtil.getVcsExceptions(schedulingForDeletionResults.getFailures()));
         Iterator var19 = schedulingForDeletionResults.getResult().iterator();

         while(var19.hasNext()) {
            GetOperation getOperation = (GetOperation)var19.next();
            TfsFileUtil.markFileDirty(project, VersionControlPath.getFilePath(getOperation.getSlocal(), getOperation.getType() == ItemType.Folder));
         }
      } catch (TfsException var13) {
         errors.add(new VcsException(var13));
      }

      return errors;
   }

   public static Collection<VcsException> scheduleMissingFilesForDeletion(Project project, WorkspaceInfo workspace, List<ItemPath> paths) {
      if (workspace.isLocal()) {
         return scheduleLocalWorkspaceMissingFileDeletion(project, workspace, paths);
      }
      return execute(project, workspace, paths);
   }

   private static Collection<VcsException> scheduleLocalWorkspacePendingRemove(Project project,
                                                                               WorkspaceInfo workspace,
                                                                               List<ItemPath> paths) {
      if (paths == null || paths.isEmpty()) {
         return Collections.emptyList();
      }

      List<VcsException> errors = new ArrayList<VcsException>();
      List<ItemPath> pendingRemoves = new ArrayList<ItemPath>();
      for (ItemPath path : paths) {
         if (path == null) {
            continue;
         }
         path = resolveExistingLocalPath(workspace, path);
         if (!RestTfvcPendingRemoveStore.isValidServerPath(path.getServerPath())) {
            errors.add(new VcsException(NO_SAFE_SERVER_PATH_MESSAGE + " " + path.getLocalPath().getPresentableUrl()));
            continue;
         }
         if (!TfsFileUtil.localItemExists(path.getLocalPath())) {
            errors.add(new VcsException(LOCAL_FILE_REQUIRED_MESSAGE + " " + path.getLocalPath().getPresentableUrl()));
            continue;
         }
         if (path.getLocalPath().isDirectory()) {
            errors.add(new VcsException(DIRECTORY_UNSUPPORTED_MESSAGE + " " + path.getLocalPath().getPresentableUrl()));
            continue;
         }
         if (RestTfvcPendingAddStore.find(project, workspace, path.getLocalPath()) != null) {
            RestTfvcPendingAddStore.remove(project, workspace, path.getLocalPath());
            TfsFileUtil.markFileDirty(project, path.getLocalPath());
            continue;
         }
         pendingRemoves.add(path);
      }

      if (!pendingRemoves.isEmpty()) {
         int stored = RestTfvcPendingRemoveStore.add(project, workspace, pendingRemoves);
         if (stored == 0) {
            errors.add(new VcsException(PENDING_REMOVE_STORE_UNAVAILABLE_MESSAGE));
         } else {
            for (ItemPath pendingRemove : pendingRemoves) {
               TfsFileUtil.markFileDirty(project, pendingRemove.getLocalPath());
            }
         }
      }
      return errors;
   }

   private static Collection<VcsException> scheduleLocalWorkspaceMissingFileDeletion(Project project,
                                                                                    WorkspaceInfo workspace,
                                                                                    List<ItemPath> paths) {
      if (paths == null || paths.isEmpty()) {
         return Collections.emptyList();
      }

      List<VcsException> errors = new ArrayList<VcsException>();
      List<FilePath> staleExistingFiles = new ArrayList<FilePath>();
      List<FilePath> cancelledPendingAdds = new ArrayList<FilePath>();
      List<FilePath> scheduledPendingDeletes = new ArrayList<FilePath>();
      List<ItemPath> missingCandidates = new ArrayList<ItemPath>();
      for (ItemPath originalPath : paths) {
         if (originalPath == null) {
            continue;
         }
         ItemPath path = resolveExistingLocalPath(workspace, originalPath);
         if (!RestTfvcPendingRemoveStore.isValidServerPath(path.getServerPath())) {
            errors.add(new VcsException(MISSING_DELETE_NO_SAFE_SERVER_PATH_MESSAGE + " " + path.getLocalPath().getPresentableUrl()));
            continue;
         }
         if (TfsFileUtil.localItemExists(path.getLocalPath())) {
            staleExistingFiles.add(path.getLocalPath());
            continue;
         }
         if (RestTfvcPendingAddStore.find(project, workspace, path.getLocalPath()) != null) {
            RestTfvcPendingAddStore.remove(project, workspace, path.getLocalPath());
            TfsFileUtil.markFileDirty(project, path.getLocalPath());
            cancelledPendingAdds.add(path.getLocalPath());
            continue;
         }
         if (path.getLocalPath().isDirectory()) {
            errors.add(new VcsException(MISSING_DELETE_DIRECTORY_UNSUPPORTED_MESSAGE + " " + path.getLocalPath().getPresentableUrl()));
            continue;
         }
         if (!isAllowedPendingDeleteMapping(project, path)) {
            errors.add(new VcsException("Team Foundation Server mapping not found for: " + path.getLocalPath().getPresentableUrl()));
            continue;
         }
         missingCandidates.add(path);
      }

      if (!missingCandidates.isEmpty()) {
         try {
            StatusProvider.visitByStatus(workspace, missingCandidates, false, (ProgressIndicator)null, new StatusVisitor() {
               public void unversioned(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                  errors.add(new VcsException("Remove from VCS cannot schedule TFVC delete because the server item is not versioned: "
                     + localPath.getPresentableUrl()));
               }

               public void deleted(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                  errors.add(new VcsException("Remove from VCS cannot schedule TFVC delete because the server item is already deleted: "
                     + localPath.getPresentableUrl()));
               }

               public void checkedOutForEdit(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                  addPendingDelete(localPath, serverStatus);
               }

               public void scheduledForAddition(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                  cancelScheduledAddition(localPath, serverStatus);
               }

               public void scheduledForDeletion(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                  addPendingDelete(localPath, serverStatus);
               }

               public void outOfDate(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                  addPendingDelete(localPath, serverStatus);
               }

               public void upToDate(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                  addPendingDelete(localPath, serverStatus);
               }

               public void renamed(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                  errors.add(new VcsException("Remove from VCS cannot schedule source-owned TFVC delete for renamed items: "
                     + localPath.getPresentableUrl()));
               }

               public void renamedCheckedOut(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                  errors.add(new VcsException("Remove from VCS cannot schedule source-owned TFVC delete for renamed edited items: "
                     + localPath.getPresentableUrl()));
               }

               public void undeleted(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                  addPendingDelete(localPath, serverStatus);
               }

               private void addPendingDelete(@NotNull FilePath localPath, @NotNull ServerStatus serverStatus) {
                  if (serverStatus.isDirectory) {
                     errors.add(new VcsException(MISSING_DELETE_DIRECTORY_UNSUPPORTED_MESSAGE + " " + localPath.getPresentableUrl()));
                     return;
                  }
                  if (!RestTfvcPendingDeleteStore.isValidServerPath(serverStatus.targetItem)
                     || serverStatus.localVer <= 0
                     || serverStatus.itemId <= 0) {
                     errors.add(new VcsException(MISSING_DELETE_NO_SAFE_SERVER_PATH_MESSAGE + " " + localPath.getPresentableUrl()));
                     return;
                  }
                  int stored = RestTfvcPendingDeleteStore.add(
                     project,
                     workspace,
                     localPath,
                     serverStatus.targetItem,
                     false,
                     serverStatus.localVer,
                     serverStatus.itemId);
                  if (stored == 0) {
                     errors.add(new VcsException(PENDING_DELETE_STORE_UNAVAILABLE_MESSAGE + " " + localPath.getPresentableUrl()));
                  } else {
                     TfsFileUtil.markFileDirty(project, localPath);
                     scheduledPendingDeletes.add(localPath);
                  }
               }

               private void cancelScheduledAddition(@NotNull FilePath localPath, @NotNull ServerStatus serverStatus) {
                  if (serverStatus.isDirectory) {
                     errors.add(new VcsException(MISSING_DELETE_DIRECTORY_UNSUPPORTED_MESSAGE + " " + localPath.getPresentableUrl()));
                     return;
                  }
                  int removed = RestTfvcPendingAddStore.remove(project, workspace, localPath);
                  if (removed > 0) {
                     TfsFileUtil.markFileDirty(project, localPath);
                     cancelledPendingAdds.add(localPath);
                     return;
                  }
                  if (!RestTfvcPendingAddStore.isValidServerPath(serverStatus.targetItem)) {
                     errors.add(new VcsException(MISSING_DELETE_NO_SAFE_SERVER_PATH_MESSAGE + " " + localPath.getPresentableUrl()));
                     return;
                  }
                  UndoPendingChanges.UndoPendingChangesResult undoResult =
                     UndoPendingChanges.execute(project,
                        workspace,
                        Collections.singletonList(serverStatus.targetItem),
                        true,
                        ApplyProgress.EMPTY,
                        true,
                        true);
                  errors.addAll(undoResult.errors);
                  if (undoResult.errors.isEmpty()) {
                     TfsFileUtil.markFileDirty(project, localPath);
                     cancelledPendingAdds.add(localPath);
                  }
               }
            }, project);
         } catch (TfsException e) {
            errors.add(new VcsException(e));
         }
      }

      staleExistingFiles.addAll(cancelledPendingAdds);
      staleExistingFiles.addAll(scheduledPendingDeletes);
      TfsPostUpdateRefresh.scheduleLocalChangeFiles(project, staleExistingFiles);
      return errors;
   }

   private static boolean isAllowedPendingDeleteMapping(Project project, ItemPath path) {
      if (project == null || !RestTfvcExplicitWorkspaceMappingProvider.hasAnyConfiguredMapping(project)) {
         return true;
      }
      RestTfvcExplicitWorkspaceMappingProvider.ExplicitMapping mapping =
         RestTfvcExplicitWorkspaceMappingProvider.findMapping(project, path.getLocalPath(), false);
      return mapping != null && StringUtil.equalsIgnoreCase(mapping.getServerPath(), path.getServerPath());
   }

   private static ItemPath resolveExistingLocalPath(WorkspaceInfo workspace, ItemPath path) {
      if (path == null || TfsFileUtil.localItemExists(path.getLocalPath())
          || !RestTfvcPendingRemoveStore.isValidServerPath(path.getServerPath())) {
         return path;
      }
      try {
         FilePath mappedLocalPath =
            workspace.findLocalPathByServerPathCached(path.getServerPath(), path.getLocalPath().isDirectory());
         return mappedLocalPath != null && TfsFileUtil.localItemExists(mappedLocalPath)
            ? new ItemPath(mappedLocalPath, path.getServerPath())
            : path;
      } catch (RuntimeException ignored) {
         return path;
      }
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
