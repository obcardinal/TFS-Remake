package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.changes.Change;
import com.intellij.openapi.vcs.changes.ByteBackedContentRevision;
import com.intellij.openapi.vcs.changes.ContentRevision;
import com.intellij.openapi.vcs.changes.Change.Type;
import com.intellij.openapi.vcs.rollback.DefaultRollbackEnvironment;
import com.intellij.openapi.vcs.rollback.RollbackProgressListener;
import com.intellij.openapi.vcs.update.UpdatedFiles;
import com.intellij.openapi.vfs.VirtualFile;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.GetOperation;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.RecursionType;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.core.revision.TFSContentRevision;
import org.jetbrains.tfsIntegration.core.tfs.ItemPath;
import org.jetbrains.tfsIntegration.core.tfs.ServerStatus;
import org.jetbrains.tfsIntegration.core.tfs.StatusProvider;
import org.jetbrains.tfsIntegration.core.tfs.StatusVisitor;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlServer;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkstationHelper;
import org.jetbrains.tfsIntegration.core.tfs.operations.ApplyGetOperations;
import org.jetbrains.tfsIntegration.core.tfs.operations.ApplyProgress;
import org.jetbrains.tfsIntegration.core.tfs.operations.UndoPendingChanges;
import org.jetbrains.tfsIntegration.core.tfs.version.ChangesetVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.version.WorkspaceVersionSpec;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class TFSRollbackEnvironment extends DefaultRollbackEnvironment {
   @NotNull
   private final Project myProject;

   public TFSRollbackEnvironment(Project project) {
      this.myProject = project;
   }

   public void rollbackChanges(List<? extends Change> changes, List<VcsException> vcsExceptions, @NotNull RollbackProgressListener listener) {
      if (listener == null) {
         $$$reportNull$$$0(0);
      }

	      List<FilePath> localPaths = new ArrayList();
	      List<FilePath> modifiedLocalPaths = new ArrayList();
	      Map<FilePath, ContentRevision> modifiedBaseRevisions = new LinkedHashMap<FilePath, ContentRevision>();
	      listener.determinate();
	      Iterator var5 = changes.iterator();

	      while(var5.hasNext()) {
	         Change change = (Change)var5.next();
	         ContentRevision revision = change.getType() == Type.DELETED ? change.getBeforeRevision() : change.getAfterRevision();
	         if (change.getType() == Type.MODIFICATION
	             && change.getBeforeRevision() != null
	             && change.getAfterRevision() != null
	             && !change.getAfterRevision().getFile().isDirectory()) {
	            FilePath file = change.getAfterRevision().getFile();
	            modifiedLocalPaths.add(file);
	            modifiedBaseRevisions.put(file, change.getBeforeRevision());
	         } else if (revision != null) {
	            localPaths.add(revision.getFile());
	         }
	      }

	      if (!localPaths.isEmpty()) {
	         this.undoPendingChanges(localPaths, vcsExceptions, listener, false);
	      }
	      if (!modifiedLocalPaths.isEmpty()) {
	         this.undoPendingChanges(modifiedLocalPaths, vcsExceptions, listener, true);
	      }
	      this.restoreModifiedContentFromBaseRevision(modifiedBaseRevisions, vcsExceptions, listener);
   }

   public void rollbackMissingFileDeletion(List<? extends FilePath> files, final List<? super VcsException> errors, final RollbackProgressListener listener) {
      List<FilePath> missingFiles = new ArrayList<FilePath>();
      List<FilePath> staleExistingFiles = new ArrayList<FilePath>();
      for (FilePath file : files) {
         if (file == null) {
            continue;
         }
         if (TfsFileUtil.localItemExists(file)) {
            staleExistingFiles.add(file);
         } else {
            missingFiles.add(file);
         }
      }
      TfsPostUpdateRefresh.scheduleLocalChangeFiles(this.myProject, staleExistingFiles);
      if (missingFiles.isEmpty()) {
         return;
      }
      try {
         WorkstationHelper.processByWorkspacesWithExplicitMappings(missingFiles, false, this.myProject, new WorkstationHelper.VoidProcessDelegate() {
            public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) throws TfsException {
               final List<VersionControlServer.GetRequestParams> download = new ArrayList();
               final Collection<String> undo = new ArrayList();
               StatusProvider.visitByStatus(workspace, paths, false, (ProgressIndicator)null, new StatusVisitor() {
                  public void unversioned(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(0);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(1);
                     }

                     TFSVcs.error("Server returned status Unversioned when rolling back missing file deletion: " + localPath.getPresentableUrl());
                  }

                  public void checkedOutForEdit(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                     if (localPath == null) {
                        $$$reportNull$$$0(2);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(3);
                     }

                     undo.add(serverStatus.targetItem);
                  }

                  public void scheduledForAddition(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                     if (localPath == null) {
                        $$$reportNull$$$0(4);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(5);
                     }

                     undo.add(serverStatus.targetItem);
                  }

                  public void scheduledForDeletion(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                     if (localPath == null) {
                        $$$reportNull$$$0(6);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(7);
                     }

                     TFSVcs.error("Server returned status ScheduledForDeletion when rolling back missing file deletion: " + localPath.getPresentableUrl());
                  }

                  public void outOfDate(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(8);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(9);
                     }

                     this.addForDownload(serverStatus);
                  }

                  public void deleted(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
                     if (localPath == null) {
                        $$$reportNull$$$0(10);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(11);
                     }

                     TFSVcs.error("Server returned status Deleted when rolling back missing file deletion: " + localPath.getPath());
                  }

                  public void upToDate(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(12);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(13);
                     }

                     this.addForDownload(serverStatus);
                  }

                  public void renamed(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(14);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(15);
                     }

                     undo.add(serverStatus.targetItem);
                  }

                  public void renamedCheckedOut(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(16);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(17);
                     }

                     undo.add(serverStatus.targetItem);
                  }

                  public void undeleted(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
                     if (localPath == null) {
                        $$$reportNull$$$0(18);
                     }

                     if (serverStatus == null) {
                        $$$reportNull$$$0(19);
                     }

                     this.addForDownload(serverStatus);
                  }

                  private void addForDownload(@NotNull ServerStatus serverStatus) {
                     if (serverStatus == null) {
                        $$$reportNull$$$0(20);
                     }

                     download.add(new VersionControlServer.GetRequestParams(serverStatus.targetItem, RecursionType.None, new ChangesetVersionSpec(serverStatus.localVer)));
                  }
               }, TFSRollbackEnvironment.this.myProject);
               List<GetOperation> operations = workspace.getServer().getVCS().get(workspace.getName(), workspace.getOwnerName(), download, TFSRollbackEnvironment.this.myProject, TFSBundle.message("preparing.for.download"));
               Collection<VcsException> downloadErrors = ApplyGetOperations.execute(TFSRollbackEnvironment.this.myProject, workspace, operations, ApplyProgress.EMPTY, (UpdatedFiles)null, ApplyGetOperations.DownloadMode.FORCE);
               errors.addAll(downloadErrors);
               UndoPendingChanges.UndoPendingChangesResult undoResult = UndoPendingChanges.execute(TFSRollbackEnvironment.this.myProject, workspace, undo, false, new ApplyProgress.RollbackProgressWrapper(listener), false, true);
               errors.addAll(undoResult.errors);
            }
         });
      } catch (TfsException var5) {
         errors.add(new VcsException(var5.getMessage(), var5));
      }

   }

   public void rollbackModifiedWithoutCheckout(List<? extends VirtualFile> files, final List<? super VcsException> errors, final RollbackProgressListener listener) {
      try {
         WorkstationHelper.processByWorkspacesWithExplicitMappings(TfsFileUtil.getFilePaths((Collection)files), false, this.myProject, new WorkstationHelper.VoidProcessDelegate() {
            public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) throws TfsException {
               List<VersionControlServer.GetRequestParams> requests = new ArrayList(paths.size());
               WorkspaceVersionSpec versionSpec = new WorkspaceVersionSpec(workspace.getName(), workspace.getOwnerName());
               Iterator var5 = paths.iterator();

               while(var5.hasNext()) {
                  ItemPath e = (ItemPath)var5.next();
                  requests.add(new VersionControlServer.GetRequestParams(e.getServerPath(), RecursionType.None, versionSpec));
               }

               List<GetOperation> operations = workspace.getServer().getVCS().get(workspace.getName(), workspace.getOwnerName(), requests, TFSRollbackEnvironment.this.myProject, TFSBundle.message("preparing.for.download"));
               Collection<VcsException> applyingErrors = ApplyGetOperations.execute(TFSRollbackEnvironment.this.myProject, workspace, operations, new ApplyProgress.RollbackProgressWrapper(listener), (UpdatedFiles)null, ApplyGetOperations.DownloadMode.FORCE);
               errors.addAll(applyingErrors);
            }
         });
      } catch (TfsException var5) {
         errors.add(new VcsException("Cannot undo pending changes", var5));
      }

   }

   private void undoPendingChanges(List<FilePath> localPaths, final List<VcsException> errors, @NotNull final RollbackProgressListener listener, final boolean tolerateNoChangesFailure) {
      if (listener == null) {
         $$$reportNull$$$0(1);
      }

      try {
         WorkstationHelper.processByWorkspacesWithExplicitMappings(localPaths, false, this.myProject, new WorkstationHelper.VoidProcessDelegate() {
            public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) throws TfsException {
               Collection<String> serverPaths = new ArrayList(paths.size());
               List<ItemPath> sourceOwnedPendingAdds = new ArrayList();
               List<ItemPath> sourceOwnedPendingRemoves = new ArrayList();
               List<ItemPath> sourceOwnedPendingDeletes = new ArrayList();
               Iterator var4 = paths.iterator();

               while(var4.hasNext()) {
                  ItemPath itemPath = (ItemPath)var4.next();
                  if (RestTfvcPendingAddStore.find(TFSRollbackEnvironment.this.myProject, workspace, itemPath.getLocalPath()) != null) {
                     sourceOwnedPendingAdds.add(itemPath);
                  } else if (RestTfvcPendingDeleteStore.find(TFSRollbackEnvironment.this.myProject, workspace, itemPath.getLocalPath()) != null) {
                     sourceOwnedPendingDeletes.add(itemPath);
                  } else if (RestTfvcPendingRemoveStore.find(TFSRollbackEnvironment.this.myProject, workspace, itemPath.getLocalPath()) != null) {
                     sourceOwnedPendingRemoves.add(itemPath);
                  } else {
                     serverPaths.add(itemPath.getServerPath());
                  }
               }

               TFSRollbackEnvironment.this.rollbackSourceOwnedPendingAdds(sourceOwnedPendingAdds, workspace, errors, listener);
               TFSRollbackEnvironment.this.rollbackSourceOwnedPendingRemoves(sourceOwnedPendingRemoves, workspace, errors, listener);
               TFSRollbackEnvironment.this.rollbackSourceOwnedPendingDeletes(sourceOwnedPendingDeletes, workspace, errors, listener);
               UndoPendingChanges.UndoPendingChangesResult undoResult = null;
               if (!serverPaths.isEmpty()) {
                  undoResult = UndoPendingChanges.execute(TFSRollbackEnvironment.this.myProject, workspace, serverPaths, false, new ApplyProgress.RollbackProgressWrapper(listener), tolerateNoChangesFailure, true);
                  errors.addAll(undoResult.errors);
               }
	               List<FilePath> refresh = new ArrayList(paths.size());
	               Iterator var6 = paths.iterator();

               while(var6.hasNext()) {
                  ItemPath path = (ItemPath)var6.next();
                  if (sourceOwnedPendingAdds.contains(path) || sourceOwnedPendingRemoves.contains(path) || sourceOwnedPendingDeletes.contains(path)) {
                     continue;
                  }
	                  listener.accept(path.getLocalPath());
	                  ItemPath undone = undoResult != null ? (ItemPath)undoResult.undonePaths.get(path) : null;
	                  FilePath subject = (undone != null ? undone : path).getLocalPath();
	                  refresh.add(subject);
	               }

	               TfsPostUpdateRefresh.scheduleLocalChangeFiles(TFSRollbackEnvironment.this.myProject, refresh);
	            }
         });
      } catch (TfsException var6) {
         errors.add(new VcsException("Cannot undo pending changes", var6));
      }

   }

   private void rollbackSourceOwnedPendingAdds(List<ItemPath> localPaths,
                                               WorkspaceInfo workspace,
                                               List<VcsException> errors,
                                               @NotNull RollbackProgressListener listener) {
      if (listener == null) {
         $$$reportNull$$$0(1);
      }

      List<FilePath> refreshedPaths = new ArrayList<FilePath>();
      for (ItemPath localPath : localPaths) {
         int removed = RestTfvcPendingAddStore.remove(this.myProject, workspace, localPath.getLocalPath());
         if (removed == 0) {
            errors.add(new VcsException("Cannot remove source-owned TFVC pending-add marker for " + localPath.getLocalPath().getPresentableUrl()));
            continue;
         }
         listener.accept(localPath.getLocalPath());
         refreshedPaths.add(localPath.getLocalPath());
      }
      TfsPostUpdateRefresh.scheduleLocalChangeFiles(this.myProject, refreshedPaths);
   }

   private void rollbackSourceOwnedPendingRemoves(List<ItemPath> localPaths,
                                                  WorkspaceInfo workspace,
                                                  List<VcsException> errors,
                                                  @NotNull RollbackProgressListener listener) {
      if (listener == null) {
         $$$reportNull$$$0(1);
      }

      List<FilePath> refreshedPaths = new ArrayList<FilePath>();
      for (ItemPath localPath : localPaths) {
         int removed = RestTfvcPendingRemoveStore.remove(this.myProject, workspace, localPath.getLocalPath());
         if (removed == 0) {
            errors.add(new VcsException("Cannot remove source-owned TFVC pending-remove marker for " + localPath.getLocalPath().getPresentableUrl()));
            continue;
         }
         listener.accept(localPath.getLocalPath());
         refreshedPaths.add(localPath.getLocalPath());
      }
      TfsPostUpdateRefresh.scheduleLocalChangeFiles(this.myProject, refreshedPaths);
   }

   private void rollbackSourceOwnedPendingDeletes(List<ItemPath> localPaths,
                                                  WorkspaceInfo workspace,
                                                  List<VcsException> errors,
                                                  @NotNull RollbackProgressListener listener) {
      if (listener == null) {
         $$$reportNull$$$0(1);
      }
      if (localPaths.isEmpty()) {
         return;
      }

      List<FilePath> refreshedPaths = new ArrayList<FilePath>();
      for (ItemPath localPath : localPaths) {
         RestTfvcPendingDeleteEntry marker =
            RestTfvcPendingDeleteStore.find(this.myProject, workspace, localPath.getLocalPath());
         if (marker == null) {
            errors.add(new VcsException("Cannot find source-owned TFVC pending-delete marker for " + localPath.getLocalPath().getPresentableUrl()));
            continue;
         }
         try {
            if (!TfsFileUtil.localItemExists(localPath.getLocalPath())) {
               ContentRevision baseRevision = TFSContentRevision.create(
                  this.myProject,
                  workspace,
                  localPath.getLocalPath(),
                  marker.getBaseVersion(),
                  marker.getItemId());
               byte[] content = contentBytes(baseRevision);
               if (content == null) {
                  errors.add(new VcsException("Cannot restore source-owned TFVC pending-delete file content: "
                     + localPath.getLocalPath().getPresentableUrl()));
                  continue;
               }
               final byte[] restoredContent = content;
               final File target = localPath.getLocalPath().getIOFile();
               File parent = target.getParentFile();
               if (parent != null && !parent.exists() && !parent.mkdirs()) {
                  errors.add(new VcsException("Cannot create parent folder for rollback: " + parent.getPath()));
                  continue;
               }
               if (!currentContentMatches(target, content)) {
                  TfsFileUtil.setFileContent(target, new TfsFileUtil.ContentWriter() {
                     public void write(OutputStream outputStream) throws TfsException {
                        try {
                           outputStream.write(restoredContent);
                        } catch (IOException e) {
                           throw new TfsException(e);
                        }
                     }
                  });
               }
            }
            int removed = RestTfvcPendingDeleteStore.remove(this.myProject, workspace, localPath.getLocalPath());
            if (removed == 0) {
               errors.add(new VcsException("Cannot remove source-owned TFVC pending-delete marker for " + localPath.getLocalPath().getPresentableUrl()));
               continue;
            }
            listener.accept(localPath.getLocalPath());
            refreshedPaths.add(localPath.getLocalPath());
         } catch (VcsException e) {
            errors.add(e);
         } catch (IOException e) {
            errors.add(new VcsException("Cannot restore source-owned TFVC pending-delete file "
               + localPath.getLocalPath().getPresentableUrl() + ": " + e.getMessage(), e));
         } catch (TfsException e) {
            errors.add(new VcsException("Cannot restore source-owned TFVC pending-delete file "
               + localPath.getLocalPath().getPresentableUrl() + ": " + e.getMessage(), e));
         }
      }
      TfsPostUpdateRefresh.scheduleLocalChangeFiles(this.myProject, refreshedPaths);
   }

   private void restoreModifiedContentFromBaseRevision(Map<FilePath, ContentRevision> baseRevisions,
                                                       List<VcsException> errors,
                                                       @NotNull RollbackProgressListener listener) {
      if (baseRevisions.isEmpty()) {
         return;
      }
      List<FilePath> restoredPaths = new ArrayList<FilePath>();
      for (Map.Entry<FilePath, ContentRevision> entry : baseRevisions.entrySet()) {
         FilePath localPath = entry.getKey();
         ContentRevision baseRevision = entry.getValue();
         try {
            final byte[] content = contentBytes(baseRevision);
            if (content == null) {
               continue;
            }
            final File target = localPath.getIOFile();
            File parent = target.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
               errors.add(new VcsException("Cannot create parent folder for rollback: " + parent.getPath()));
               continue;
            }
            if (!currentContentMatches(target, content)) {
               TfsFileUtil.setFileContent(target, new TfsFileUtil.ContentWriter() {
                  public void write(OutputStream outputStream) throws TfsException {
                     try {
                        outputStream.write(content);
                     } catch (IOException e) {
                        throw new TfsException(e);
                     }
                  }
               });
            }
            listener.accept(localPath);
            restoredPaths.add(localPath);
         } catch (VcsException e) {
            errors.add(e);
         } catch (IOException e) {
            errors.add(new VcsException("Cannot restore rolled back file " + localPath.getPresentableUrl() + ": " + e.getMessage(), e));
         } catch (TfsException e) {
            errors.add(new VcsException("Cannot restore rolled back file " + localPath.getPresentableUrl() + ": " + e.getMessage(), e));
         }
      }
      TfsPostUpdateRefresh.scheduleLocalChangeFiles(this.myProject, restoredPaths);
   }

   private boolean currentContentMatches(File target, byte[] content) throws IOException {
      return target.isFile() && Arrays.equals(Files.readAllBytes(target.toPath()), content);
   }

   private byte[] contentBytes(ContentRevision revision) throws VcsException {
      if (revision instanceof ByteBackedContentRevision) {
         return ((ByteBackedContentRevision)revision).getContentAsBytes();
      }
      String content = revision.getContent();
      return content == null ? null : content.getBytes(revision.getFile().getCharset(this.myProject));
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
