package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.AbstractVcsHelper;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.VcsVFSListener;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.vcsUtil.VcsUtil;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType_type0;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.GetOperation;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.PendingChange;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.RecursionType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.core.tfs.ChangeTypeMask;
import org.jetbrains.tfsIntegration.core.tfs.ItemPath;
import org.jetbrains.tfsIntegration.core.tfs.ResultWithFailures;
import org.jetbrains.tfsIntegration.core.tfs.RootsCollection;
import org.jetbrains.tfsIntegration.core.tfs.ServerStatus;
import org.jetbrains.tfsIntegration.core.tfs.StatusProvider;
import org.jetbrains.tfsIntegration.core.tfs.StatusVisitor;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlPath;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkstationHelper;
import org.jetbrains.tfsIntegration.core.tfs.operations.ApplyProgress;
import org.jetbrains.tfsIntegration.core.tfs.operations.ScheduleForAddition;
import org.jetbrains.tfsIntegration.core.tfs.operations.ScheduleForDeletion;
import org.jetbrains.tfsIntegration.core.tfs.operations.UndoPendingChanges;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class TFSFileListener extends VcsVFSListener {
   public TFSFileListener(Project project, TFSVcs vcs) {
      super(project, vcs);
   }

   @NotNull
   protected String getAddTitle() {
      String var10000 = TFSBundle.message("add.items");
      if (var10000 == null) {
         $$$reportNull$$$0(0);
      }

      return var10000;
   }

   @NotNull
   protected String getSingleFileAddTitle() {
      String var10000 = TFSBundle.message("add.item");
      if (var10000 == null) {
         $$$reportNull$$$0(1);
      }

      return var10000;
   }

   @NotNull
   protected String getSingleFileAddPromptTemplate() {
      String var10000 = TFSBundle.message("add.item.prompt");
      if (var10000 == null) {
         $$$reportNull$$$0(2);
      }

      return var10000;
   }

   protected void executeAdd() {
      final List addedFiles = this.myProcessor.acquireAddedFiles();

      try {
         WorkstationHelper.processByWorkspacesWithExplicitMappings(TfsFileUtil.getFilePaths((Collection)addedFiles), false, this.myProject, new WorkstationHelper.VoidProcessDelegate() {
            public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) throws TfsException {
               StatusProvider.visitByStatus(workspace, paths, false, (ProgressIndicator)null, new StatusVisitor() {
                  public void unversioned(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(0);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(1);
                     }

                  }

                  public void checkedOutForEdit(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                     if (localPath == null) {
                        $$$reportNull$$$0(2);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(3);
                     }

                  }

                  public void scheduledForAddition(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                     if (localPath == null) {
                        $$$reportNull$$$0(4);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(5);
                     }

                     addedFiles.remove(localPath.getVirtualFile());
                  }

                  public void scheduledForDeletion(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                     if (localPath == null) {
                        $$$reportNull$$$0(6);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(7);
                     }

                  }

                  public void outOfDate(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(8);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(9);
                     }

                  }

                  public void deleted(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                     if (localPath == null) {
                        $$$reportNull$$$0(10);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(11);
                     }

                  }

                  public void upToDate(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatusm) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(12);
                     }

                     if (serverStatusm == null) {
                        $$$reportNull$$$0(13);
                     }

                  }

                  public void renamed(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(14);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(15);
                     }

                  }

                  public void renamedCheckedOut(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(16);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(17);
                     }

                  }

                  public void undeleted(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(18);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(19);
                     }

                  }
               }, TFSFileListener.this.myProject);
            }
         });
      } catch (TfsException var3) {
         AbstractVcsHelper.getInstance(this.myProject).showError(new VcsException(var3), "TFS");
      }

      if (!addedFiles.isEmpty()) {
         super.executeAdd();
      }

   }

   protected void executeDelete() {
      AllDeletedFiles files = this.myProcessor.acquireAllDeletedFiles();
      final List<FilePath> deletedFiles = files.deletedFiles;
      deletedFiles.addAll(files.deletedWithoutConfirmFiles);

      try {
         WorkstationHelper.processByWorkspaces(deletedFiles, false, this.myProject, new WorkstationHelper.VoidProcessDelegate() {
            public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) throws TfsException {
               if (workspace.isLocal()) {
                  return;
               }
               RootsCollection.ItemPathRootsCollection roots = new RootsCollection.ItemPathRootsCollection(paths);
               Collection<PendingChange> pendingChanges = workspace.getServer().getVCS().queryPendingSetsByLocalPaths(workspace.getName(), workspace.getOwnerName(), roots, RecursionType.Full, TFSFileListener.this.myProject, TFSBundle.message("loading.changes"));
               List<String> revertImmediately = new ArrayList();
               List<ItemPath> pathsToProcess = new ArrayList(paths);
               Iterator var7 = pendingChanges.iterator();

               while(var7.hasNext()) {
                  PendingChange pendingChange = (PendingChange)var7.next();
                  ChangeTypeMask changeType = new ChangeTypeMask(pendingChange.getChg());
                  if (changeType.containsAny(ChangeType_type0.Add, ChangeType_type0.Undelete)) {
                     revertImmediately.add(pendingChange.getItem());
                     FilePath localPath = VersionControlPath.getFilePath(pendingChange.getLocal(), pendingChange.getType() == ItemType.Folder);
                     deletedFiles.remove(localPath);
                     ItemPath itemPath = new ItemPath(localPath, pendingChange.getItem());
                     pathsToProcess.remove(itemPath);
                  }
               }

               UndoPendingChanges.UndoPendingChangesResult undoResult = UndoPendingChanges.execute(TFSFileListener.this.myProject, workspace, revertImmediately, true, ApplyProgress.EMPTY, false);
               if (!undoResult.errors.isEmpty()) {
                  AbstractVcsHelper.getInstance(TFSFileListener.this.myProject).showErrors(new ArrayList(undoResult.errors), "TFS");
               }

               StatusProvider.visitByStatus(workspace, pathsToProcess, false, (ProgressIndicator)null, new StatusVisitor() {
                  public void scheduledForAddition(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                     if (localPath == null) {
                        $$$reportNull$$$0(0);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(1);
                     }

                     TFSVcs.error("Cannot revert an item scheduled for addition: " + localPath.getPresentableUrl());
                  }

                  public void unversioned(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                     if (localPath == null) {
                        $$$reportNull$$$0(2);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(3);
                     }

                     deletedFiles.remove(localPath);
                  }

                  public void deleted(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                     if (localPath == null) {
                        $$$reportNull$$$0(4);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(5);
                     }

                     deletedFiles.remove(localPath);
                  }

                  public void scheduledForDeletion(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                     if (localPath == null) {
                        $$$reportNull$$$0(6);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(7);
                     }

                     deletedFiles.remove(localPath);
                  }

                  public void checkedOutForEdit(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                     if (localPath == null) {
                        $$$reportNull$$$0(8);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(9);
                     }

                  }

                  public void outOfDate(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(10);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(11);
                     }

                  }

                  public void upToDate(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(12);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(13);
                     }

                  }

                  public void renamed(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(14);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(15);
                     }

                  }

                  public void renamedCheckedOut(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(16);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(17);
                     }

                  }

                  public void undeleted(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(18);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(19);
                     }

                     TFSVcs.error("Cannot revert undeleted: " + localPath.getPresentableUrl());
                  }
               }, TFSFileListener.this.myProject);
            }
         });
      } catch (TfsException var4) {
         AbstractVcsHelper.getInstance(this.myProject).showError(new VcsException(var4), "TFS");
      }

      if (!deletedFiles.isEmpty()) {
         this.performDeletion(deletedFiles);
      }

   }

   protected void performDeletion(@NotNull List<FilePath> filesToDelete) {
      if (filesToDelete == null) {
         $$$reportNull$$$0(3);
      }

      final ArrayList errors = new ArrayList();

      try {
         List<FilePath> orphanPaths = WorkstationHelper.processByWorkspacesWithExplicitMappings(filesToDelete, false, this.myProject, new WorkstationHelper.VoidProcessDelegate() {
            public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) {
               Collection<VcsException> scheduleErrors =
                  ScheduleForDeletion.scheduleMissingFilesForDeletion(TFSFileListener.this.myProject, workspace, paths);
               errors.addAll(scheduleErrors);
            }
         });
         for (FilePath orphanPath : orphanPaths) {
            errors.add(new VcsException("Team Foundation Server mapping not found for: " + orphanPath.getPresentableUrl()));
         }
      } catch (TfsException var4) {
         errors.add(new VcsException(var4));
      }

      if (!errors.isEmpty()) {
         AbstractVcsHelper.getInstance(this.myProject).showErrors(errors, "TFS");
      }

   }

   protected void performAdding(@NotNull Collection<VirtualFile> addedFiles, @NotNull Map<VirtualFile, VirtualFile> copyFromMap) {
      if (addedFiles == null) {
         $$$reportNull$$$0(4);
      }

      if (copyFromMap == null) {
         $$$reportNull$$$0(5);
      }

      final ArrayList errors = new ArrayList();

      try {
         List<FilePath> addableFiles = ScheduleForAddition.collectAddableFilePaths(TfsFileUtil.getFilePaths(addedFiles));
         List<FilePath> orphans = WorkstationHelper.processByWorkspacesWithExplicitMappings(addableFiles, false, this.myProject, new WorkstationHelper.VoidProcessDelegate() {
            public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) {
               Collection<VcsException> schedulingErrors = ScheduleForAddition.execute(TFSFileListener.this.myProject, workspace, paths);
               errors.addAll(schedulingErrors);
            }
         });
         if (!orphans.isEmpty()) {
            StringBuilder s = new StringBuilder();

            FilePath orpan;
            for(Iterator var6 = orphans.iterator(); var6.hasNext(); s.append(orpan.getPresentableUrl())) {
               orpan = (FilePath)var6.next();
               if (s.length() > 0) {
                  s.append("\n");
               }
            }

            errors.add(new VcsException("Team Foundation Server mappings not found for: " + s.toString()));
         }
      } catch (TfsException var8) {
         errors.add(new VcsException(var8));
      }

      if (!errors.isEmpty()) {
         AbstractVcsHelper.getInstance(this.myProject).showErrors(errors, "TFS");
      }

   }

   @NotNull
   protected String getDeleteTitle() {
      return "Do you want to schedule these items for deletion from TFS?";
   }

   protected String getSingleFileDeleteTitle() {
      return null;
   }

   protected String getSingleFileDeletePromptTemplate() {
      return null;
   }

   protected void performMoveRename(@NotNull List<MovedFileInfo> movedFiles) {
      if (movedFiles == null) {
         $$$reportNull$$$0(6);
      }

      final Map<FilePath, FilePath> movedPaths = new HashMap(movedFiles.size());
      Iterator var3 = movedFiles.iterator();

      while(var3.hasNext()) {
         MovedFileInfo movedFileInfo = (MovedFileInfo)var3.next();
         movedPaths.put(VcsUtil.getFilePath(movedFileInfo.myOldPath), VcsUtil.getFilePath(movedFileInfo.myNewPath));
      }

      final List<VcsException> errors = new ArrayList();
      final HashMap scheduleMove = new HashMap();

      try {
         WorkstationHelper.processByWorkspaces(movedPaths.keySet(), false, this.myProject, new WorkstationHelper.VoidProcessDelegate() {
            public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) throws TfsException {
               StatusProvider.visitByStatus(workspace, paths, false, (ProgressIndicator)null, new StatusVisitor() {
                  public void unversioned(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(0);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(1);
                     }

                  }

                  public void checkedOutForEdit(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                     if (localPath == null) {
                        $$$reportNull$$$0(2);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(3);
                     }

                     scheduleMove.put(localPath, movedPaths.get(localPath));
                  }

                  public void scheduledForAddition(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                     if (localPath == null) {
                        $$$reportNull$$$0(4);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(5);
                     }

                     scheduleMove.put(localPath, movedPaths.get(localPath));
                  }

                  public void scheduledForDeletion(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                     if (localPath == null) {
                        $$$reportNull$$$0(6);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(7);
                     }

                     TFSVcs.error("Cannot rename a file that does not exist on local machine: " + localPath.getPresentableUrl());
                  }

                  public void outOfDate(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(8);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(9);
                     }

                     scheduleMove.put(localPath, movedPaths.get(localPath));
                  }

                  public void deleted(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                     if (localPath == null) {
                        $$$reportNull$$$0(10);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(11);
                     }

                  }

                  public void upToDate(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(12);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(13);
                     }

                     scheduleMove.put(localPath, movedPaths.get(localPath));
                  }

                  public void renamed(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(14);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(15);
                     }

                     scheduleMove.put(localPath, movedPaths.get(localPath));
                  }

                  public void renamedCheckedOut(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(16);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(17);
                     }

                     scheduleMove.put(localPath, movedPaths.get(localPath));
                  }

                  public void undeleted(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(18);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(19);
                     }

                     scheduleMove.put(localPath, movedPaths.get(localPath));
                  }
               }, TFSFileListener.this.myProject);
               ResultWithFailures<GetOperation> renameResult = workspace.getServer().getVCS().renameAndUpdateLocalVersion(workspace.getName(), workspace.getOwnerName(), scheduleMove, TFSFileListener.this.myProject, TFSBundle.message("renaming"));
               errors.addAll(TfsUtil.getVcsExceptions(renameResult.getFailures()));
               Collection<FilePath> invalidate = new ArrayList(renameResult.getResult().size());
               Iterator var5 = renameResult.getResult().iterator();

               while(var5.hasNext()) {
                  GetOperation getOperation = (GetOperation)var5.next();
                  invalidate.add(VersionControlPath.getFilePath(getOperation.getTlocal(), getOperation.getType() == ItemType.Folder));
               }

               TfsFileUtil.markDirtyRecursively(TFSFileListener.this.myProject, (Collection)invalidate);
            }
         });
      } catch (TfsException var6) {
         errors.add(new VcsException(var6));
      }

      if (!errors.isEmpty()) {
         AbstractVcsHelper.getInstance(this.myProject).showErrors(errors, "TFS");
      }

   }

   protected boolean isDirectoryVersioningSupported() {
      return true;
   }

   protected boolean isFileCopyingFromTrackingSupported() {
      return false;
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
