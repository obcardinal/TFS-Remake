package org.jetbrains.tfsIntegration.actions;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.MessageType;
import com.intellij.openapi.util.Pair;
import com.intellij.openapi.vcs.AbstractVcsHelper;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.FileStatus;
import com.intellij.openapi.vcs.FileStatusManager;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.changes.committed.CommittedChangesCache;
import com.intellij.openapi.vcs.update.FileGroup;
import com.intellij.openapi.vcs.update.UpdatedFiles;
import com.intellij.openapi.vcs.versionBrowser.CommittedChangeList;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.ui.EditorNotifications;
import com.intellij.util.Consumer;
import com.intellij.vcsUtil.VcsUtil;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Conflict;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ExtendedItem;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.GetOperation;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.LocalVersionUpdate;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.RecursionType;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.TFSBundle;
import org.jetbrains.tfsIntegration.core.TFSProgressUtil;
import org.jetbrains.tfsIntegration.core.TFSVcs;
import org.jetbrains.tfsIntegration.core.TfsPostUpdateRefresh;
import org.jetbrains.tfsIntegration.core.RestTfvcVerifiedLocalVersionStore;
import org.jetbrains.tfsIntegration.core.revision.TFSContentRevision;
import org.jetbrains.tfsIntegration.core.tfs.ChangeTypeMask;
import org.jetbrains.tfsIntegration.core.tfs.ItemPath;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.core.tfs.TfsRevisionNumber;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlPath;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlServer;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.conflicts.ConflictsEnvironment;
import org.jetbrains.tfsIntegration.core.tfs.conflicts.DialogContentMerger;
import org.jetbrains.tfsIntegration.core.tfs.conflicts.ResolveConflictHelper;
import org.jetbrains.tfsIntegration.core.tfs.operations.ApplyGetOperations;
import org.jetbrains.tfsIntegration.core.tfs.operations.ApplyProgress;
import org.jetbrains.tfsIntegration.core.tfs.operations.ByteLineThreeWayMerge;
import org.jetbrains.tfsIntegration.core.tfs.version.LatestVersionSpec;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.ui.ContentTriplet;

public class UpdateFileAction extends AnAction implements DumbAware {
  public void actionPerformed(@NotNull AnActionEvent event) {
    Project project = event.getRequiredData(CommonDataKeys.PROJECT);
    VirtualFile file = selectedFile(event);
    if (file == null) {
      return;
    }

    updateSingleFileWithProgress(project, file);
  }

  public static void updateSingleFileWithProgress(@NotNull Project project, @NotNull VirtualFile file) {
    final FilePath localPath = TfsFileUtil.getFilePath(file);
    final UpdateFileResult[] result = new UpdateFileResult[]{null};
    ProgressManager.getInstance().runProcessWithProgressSynchronously(new Runnable() {
      public void run() {
        result[0] = updateSingleFile(project, localPath);
      }
    }, "Updating file from TFS...", true, project);

    UpdateFileResult updateResult = result[0] != null ? result[0] : UpdateFileResult.empty();
    if (!updateResult.errors.isEmpty()) {
      AbstractVcsHelper.getInstance(project).showErrors(updateResult.errors, "TFS Update File");
      return;
    }

    refreshAfterSuccessfulUpdate(project, file, localPath, updateResult.updatedFiles);
    TfsUtil.showBalloon(project, MessageType.INFO, "TFS file update completed.");
  }

  public void update(@NotNull AnActionEvent event) {
    Project project = event.getProject();
    VirtualFile file = selectedFile(event);
    event.getPresentation().setEnabledAndVisible(project != null && file != null && isSupportedUpdateFile(project, file));
  }

  private static UpdateFileResult updateSingleFile(@NotNull Project project, @NotNull FilePath localPath) {
    List<VcsException> errors = new ArrayList<VcsException>();
    UpdatedFiles updatedFiles = UpdatedFiles.create();
    ProgressIndicator progress = ProgressManager.getInstance().getProgressIndicator();
    try {
      TFSProgressUtil.setProgressText(progress, "Loading selected TFS file");
      Pair<WorkspaceInfo, ExtendedItem> workspaceAndItem =
          TfsUtil.getWorkspaceAndExtendedItem(localPath, project, TFSBundle.message("loading.item"));
      if (workspaceAndItem == null) {
        errors.add(new VcsException("Cannot update from TFS because no workspace mapping was found for "
            + localPath.getPresentableUrl() + "."));
        return new UpdateFileResult(errors, updatedFiles);
      }
      if (workspaceAndItem.second == null) {
        errors.add(new VcsException("Cannot update " + localPath.getPresentableUrl()
            + " because it is not versioned in TFS."));
        return new UpdateFileResult(errors, updatedFiles);
      }

      WorkspaceInfo workspace = workspaceAndItem.first;
      ExtendedItem item = workspaceAndItem.second;
      String serverPath = serverPath(item);
      if (serverPath == null) {
        errors.add(new VcsException("Cannot update " + localPath.getPresentableUrl()
            + " because the TFVC server path is unavailable."));
        return new UpdateFileResult(errors, updatedFiles);
      }

      TFSProgressUtil.setProgressText(progress, "Requesting latest version from TFS");
      List<VersionControlServer.GetRequestParams> requests =
          Collections.singletonList(new VersionControlServer.GetRequestParams(
              serverPath, RecursionType.None, LatestVersionSpec.INSTANCE));
      List<GetOperation> operations = workspace.getServer().getVCS().get(
          workspace.getName(), workspace.getOwnerName(), requests, project, TFSBundle.message("preparing.for.download"));
      SafeMergeResult safeMergeResult = safeMergeOutdatedLocalEdit(project, workspace, item, localPath, serverPath);
      if (safeMergeResult.handled) {
        if (safeMergeResult.error != null) {
          errors.add(safeMergeResult.error);
        } else {
          addUpdatedFile(updatedFiles, localPath, item.getLatest());
        }
        return new UpdateFileResult(errors, updatedFiles);
      }
      Collection<VcsException> applyErrors = ApplyGetOperations.execute(
          project, workspace, operations, new ApplyProgress.ProgressIndicatorWrapper(progress),
          updatedFiles, ApplyGetOperations.DownloadMode.ALLOW);
      errors.addAll(applyErrors);
      if (applyErrors.isEmpty() && updatedFiles.isEmpty()) {
        addUpdatedFile(updatedFiles, localPath, item.getLatest());
      }

      List<ItemPath> paths = Collections.singletonList(new ItemPath(localPath, serverPath));
      Collection<Conflict> conflicts = workspace.getServer().getVCS().queryConflicts(
          workspace.getName(), workspace.getOwnerName(), paths, RecursionType.None, project,
          TFSBundle.message("loading.conflicts"));
      Collection<Conflict> unresolvedConflicts = ResolveConflictHelper.getUnresolvedConflicts(conflicts);
      if (!unresolvedConflicts.isEmpty()) {
        ConflictsEnvironment.getConflictsHandler().resolveConflicts(
            new ResolveConflictHelper(project, Collections.singletonMap(workspace, unresolvedConflicts), updatedFiles));
      }
      if (errors.isEmpty()) {
        recordLatestBaseContent(project, workspace, item, localPath, serverPath, null);
      }
    } catch (TfsException e) {
      errors.add(new VcsException(e));
    } finally {
      TfsPostUpdateRefresh.scheduleLocalChangeFiles(project, Collections.singletonList(localPath));
      TFSVcs vcs = TFSVcs.getInstance(project);
      if (vcs != null) {
        vcs.fireRevisionChanged();
      }
    }
    return new UpdateFileResult(errors, updatedFiles);
  }

  private static void refreshAfterSuccessfulUpdate(@NotNull final Project project,
                                                   @NotNull final VirtualFile file,
                                                   @NotNull final FilePath localPath,
                                                   @NotNull UpdatedFiles updatedFiles) {
    invalidateLocalChangeState(project, file, localPath);

    CommittedChangesCache cache = CommittedChangesCache.getInstanceIfCreated(project);
    if (cache != null && !updatedFiles.isEmpty()) {
      cache.processUpdatedFiles(updatedFiles, new Consumer<List<CommittedChangeList>>() {
        public void consume(List<CommittedChangeList> ignored) {
          invalidateLocalChangeState(project, file, localPath);
        }
      });
    }
    refreshEditorNotifications(project, file);
  }

  private static void invalidateLocalChangeState(@NotNull Project project,
                                                 @NotNull VirtualFile file,
                                                 @NotNull FilePath localPath) {
    TfsPostUpdateRefresh.scheduleLocalChangeFiles(project, Collections.singletonList(localPath));
    refreshEditorNotifications(project, file);
  }

  static void refreshEditorNotifications(@NotNull final Project project, @NotNull final VirtualFile file) {
    Runnable refresh = new Runnable() {
      public void run() {
        if (!project.isDisposed() && file.isValid()) {
          EditorNotifications.getInstance(project).updateNotifications(file);
        }
      }
    };
    if (ApplicationManager.getApplication().isDispatchThread()) {
      refresh.run();
    } else {
      ApplicationManager.getApplication().invokeLater(refresh);
    }
  }

  private static void addUpdatedFile(@NotNull UpdatedFiles updatedFiles, @NotNull FilePath localPath, int revision) {
    if (revision == Integer.MIN_VALUE) {
      return;
    }
    updatedFiles.getGroupById(FileGroup.UPDATED_ID).add(
        localPath.getPath(),
        TFSVcs.getKey(),
        new TfsRevisionNumber(revision));
  }

  @NotNull
  private static SafeMergeResult safeMergeOutdatedLocalEdit(@NotNull Project project,
	                                                           @NotNull WorkspaceInfo workspace,
	                                                           @NotNull ExtendedItem item,
	                                                           @NotNull FilePath localPath,
	                                                           @NotNull String serverPath)
      throws TfsException {
    if (!isSafeMergeCandidate(item, localPath)) {
      return SafeMergeResult.notHandled();
    }

    File localFile = new File(localPath.getPath());
    if (!localFile.isFile()) {
      return SafeMergeResult.notHandled();
    }

    byte[] baseContent;
    byte[] localContent;
    byte[] latestContent;
    try {
      baseContent = loadVersionContent(project, workspace, localPath, serverPath, item.getLver());
      latestContent = loadVersionContent(project, workspace, localPath, serverPath, item.getLatest());
      VcsException saveError = saveLocalDocumentSnapshot(localPath);
      if (saveError != null) {
        return SafeMergeResult.error(saveError);
      }
      localContent = Files.readAllBytes(localFile.toPath());
    } catch (VcsException e) {
      return SafeMergeResult.error(e);
    } catch (IOException e) {
      return SafeMergeResult.error("Cannot safely update " + localPath.getPresentableUrl()
          + " because local content could not be read: " + e.getMessage() + ". No server content was applied.");
    }
    if (baseContent == null || latestContent == null) {
      return SafeMergeResult.error("Cannot safely update " + localPath.getPresentableUrl()
          + " because base or latest server content is unavailable. No server content was applied.");
    }

    if (Arrays.equals(localContent, latestContent) || Arrays.equals(baseContent, latestContent)) {
      updateLocalVersionOnly(project, workspace, item, localPath);
      recordLatestBaseContent(project, workspace, item, localPath, serverPath, latestContent);
      return SafeMergeResult.handled();
    }
    if (Arrays.equals(localContent, baseContent)) {
      VcsException writeError = writeLocalContent(localPath, latestContent);
      if (writeError != null) {
        return SafeMergeResult.error(writeError);
      }
      updateLocalVersionOnly(project, workspace, item, localPath);
      recordLatestBaseContent(project, workspace, item, localPath, serverPath, latestContent);
      return SafeMergeResult.handled();
    }

    if (ByteLineThreeWayMerge.canAutoMerge(baseContent, localContent, latestContent)) {
      ByteLineThreeWayMerge.Result autoMerge = ByteLineThreeWayMerge.merge(baseContent, localContent, latestContent);
      if (!autoMerge.hasConflict()) {
        VcsException writeError = writeLocalContent(localPath, autoMerge.getContent());
        if (writeError != null) {
          return SafeMergeResult.error(writeError);
        }
        updateLocalVersionOnly(project, workspace, item, localPath);
        recordLatestBaseContent(project, workspace, item, localPath, serverPath, latestContent);
        return SafeMergeResult.handled();
      }
    }

    VcsException mergeError = showMergeDialog(project, localPath, item.getLatest(), baseContent, localContent, latestContent);
    if (mergeError != null) {
      VcsException restoreError = writeLocalContent(localPath, localContent);
      if (restoreError != null) {
        return SafeMergeResult.error("TFS file update was cancelled, but restoring the original local content failed: "
            + restoreError.getMessage());
      }
      return SafeMergeResult.error(mergeError);
    }
    updateLocalVersionOnly(project, workspace, item, localPath);
    recordLatestBaseContent(project, workspace, item, localPath, serverPath, latestContent);
    return SafeMergeResult.handled();
  }

  @Nullable
  private static VcsException saveLocalDocumentSnapshot(@NotNull final FilePath localPath) {
    TfsFileUtil.refreshAndFindFile(localPath);
    final VirtualFile file = localPath.getVirtualFile();
    if (file == null || !file.isValid() || file.isDirectory()) {
      return null;
    }

    final VcsException[] error = new VcsException[]{null};
    Runnable saveRunnable = new Runnable() {
      public void run() {
        try {
          Document document = FileDocumentManager.getInstance().getCachedDocument(file);
          if (document != null) {
            FileDocumentManager.getInstance().saveDocument(document);
          }
        } catch (RuntimeException e) {
          error[0] = new VcsException("Cannot save the current editor content for "
              + localPath.getPresentableUrl() + " before TFS merge: " + e.getMessage());
        }
      }
    };

    try {
      if (ApplicationManager.getApplication().isDispatchThread()) {
        saveRunnable.run();
      } else {
        ApplicationManager.getApplication().invokeAndWait(saveRunnable);
      }
    } catch (RuntimeException e) {
      return new VcsException("Cannot save the current editor content for "
          + localPath.getPresentableUrl() + " before TFS merge: " + e.getMessage());
    }
    return error[0];
  }

  private static boolean isSafeMergeCandidate(@NotNull ExtendedItem item, @NotNull FilePath localPath) {
    if (item.getLver() == Integer.MIN_VALUE || item.getLatest() == Integer.MIN_VALUE || item.getLatest() <= item.getLver()) {
      return false;
    }
    ChangeTypeMask change = new ChangeTypeMask(item.getChg());
    File localFile = new File(localPath.getPath());
    return change.contains(com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType_type0.Edit)
        || change.contains(com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType_type0.Merge)
        || localFile.canWrite();
  }

  @Nullable
  private static byte[] loadVersionContent(@NotNull Project project,
                                           @NotNull WorkspaceInfo workspace,
                                           @NotNull FilePath localPath,
                                           @NotNull String serverPath,
                                           int version) throws VcsException {
    return TFSContentRevision.create(project, workspace, localPath, serverPath, version).getContentAsBytes();
  }

  private static void updateLocalVersionOnly(@NotNull Project project,
                                             @NotNull WorkspaceInfo workspace,
                                             @NotNull ExtendedItem item,
                                             @NotNull FilePath localPath) throws TfsException {
    LocalVersionUpdate update = new LocalVersionUpdate();
    update.setItemid(item.getItemid());
    update.setTlocal(VersionControlPath.toTfsRepresentation(localPath));
    update.setLver(item.getLatest());
    workspace.getServer().getVCS().updateLocalVersions(
        workspace.getName(),
        workspace.getOwnerName(),
        Collections.singletonList(update),
        project,
        TFSBundle.message("updating.local.version"));
  }

  private static boolean recordLatestBaseContent(@NotNull Project project,
                                                 @NotNull WorkspaceInfo workspace,
                                                 @NotNull ExtendedItem item,
                                                 @NotNull FilePath localPath,
                                                 @NotNull String serverPath,
                                                 @Nullable byte[] knownLatestContent) {
    if (item.getItemid() <= 0 || item.getLatest() <= 0) {
      RestTfvcVerifiedLocalVersionStore.remove(project, workspace, localPath);
      return false;
    }
    try {
      byte[] latestContent = knownLatestContent != null
          ? knownLatestContent
          : loadVersionContent(project, workspace, localPath, serverPath, item.getLatest());
      if (latestContent == null) {
        RestTfvcVerifiedLocalVersionStore.remove(project, workspace, localPath);
        return false;
      }
      if (!RestTfvcVerifiedLocalVersionStore.recordVerifiedBaseContent(
          project,
          workspace,
          localPath,
          serverPath,
          item.getItemid(),
          item.getLatest(),
          item.getEnc(),
          latestContent,
          null)) {
        RestTfvcVerifiedLocalVersionStore.remove(project, workspace, localPath);
        return false;
      }
      return true;
    } catch (VcsException e) {
      RestTfvcVerifiedLocalVersionStore.remove(project, workspace, localPath);
      return false;
    } catch (RuntimeException e) {
      RestTfvcVerifiedLocalVersionStore.remove(project, workspace, localPath);
      return false;
    }
  }

  @Nullable
  private static VcsException writeLocalContent(@NotNull FilePath localPath, @NotNull byte[] content) {
    Path path = new File(localPath.getPath()).toPath();
    try {
      File file = path.toFile();
      if (!file.canWrite()) {
        file.setWritable(true);
      }
      Path parent = path.getParent();
      Path tmp = parent != null
          ? Files.createTempFile(parent, ".tfs-update-file-", ".tmp")
          : Files.createTempFile(".tfs-update-file-", ".tmp");
      try {
        Files.write(tmp, content);
        try {
          Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
          Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
        }
      } finally {
        Files.deleteIfExists(tmp);
      }
      return null;
    } catch (IOException e) {
      return new VcsException("Cannot write merged TFS content to " + localPath.getPresentableUrl()
          + ": " + e.getMessage());
    }
  }

  @Nullable
  private static VcsException showMergeDialog(@NotNull final Project project,
                                              @NotNull final FilePath localPath,
                                              final int latestVersion,
                                              @NotNull final byte[] baseContent,
                                              @NotNull final byte[] localContent,
                                              @NotNull final byte[] latestContent) {
    TfsFileUtil.refreshAndFindFile(localPath);
    final VirtualFile localFile = localPath.getVirtualFile();
    if (localFile == null || !localFile.isValid() || localFile.isDirectory()) {
      return new VcsException("Cannot safely update " + localPath.getPresentableUrl()
          + " because the local file is unavailable. No server content was applied.");
    }
    try {
      TfsFileUtil.setReadOnly(localFile, false);
    } catch (IOException e) {
      return new VcsException("Cannot make " + localPath.getPresentableUrl()
          + " writable for TFS merge: " + e.getMessage());
    }

    final VcsException[] error = new VcsException[]{null};
    final boolean[] merged = new boolean[]{false};
    Runnable mergeRunnable = new Runnable() {
      public void run() {
        ContentTriplet triplet = new ContentTriplet();
        triplet.baseContent = baseContent;
        triplet.localContent = localContent;
        triplet.serverContent = latestContent;
        try {
          merged[0] = new DialogContentMerger().mergeContent(
              null, triplet, project, localFile, localPath.getPath(), new TfsRevisionNumber(latestVersion));
        } catch (VcsException e) {
          error[0] = e;
        } catch (RuntimeException e) {
          error[0] = new VcsException("TFS merge UI failed for " + localPath.getPresentableUrl()
              + ": " + e.getMessage());
        }
      }
    };
    try {
      if (ApplicationManager.getApplication().isDispatchThread()) {
        mergeRunnable.run();
      } else {
        ApplicationManager.getApplication().invokeAndWait(mergeRunnable);
      }
    } catch (RuntimeException e) {
      return new VcsException("TFS merge UI failed for " + localPath.getPresentableUrl()
          + ": " + e.getMessage());
    }
    if (error[0] != null) {
      return error[0];
    }
    return merged[0] ? null : new VcsException("TFS file update was cancelled. Local content was left unchanged.");
  }

  private static String serverPath(@NotNull ExtendedItem item) {
    if (isServerPath(item.getSitem())) {
      return item.getSitem();
    }
    if (isServerPath(item.getTitem())) {
      return item.getTitem();
    }
    return null;
  }

  private static boolean isServerPath(String path) {
    return path != null && path.replace('\\', '/').startsWith("$/");
  }

  private static VirtualFile selectedFile(@NotNull AnActionEvent event) {
    VirtualFile[] files = VcsUtil.getVirtualFiles(event);
    return files.length == 1 ? files[0] : null;
  }

  public static boolean isSupportedUpdateFile(@NotNull Project project, @NotNull VirtualFile file) {
    if (file.isDirectory()) {
      return false;
    }
    if (!TFSVcs.isUnderTFS(TfsFileUtil.getFilePath(file), project)) {
      return false;
    }
    FileStatus status = FileStatusManager.getInstance(project).getStatus(file);
    return status == FileStatus.NOT_CHANGED
        || status == FileStatus.MODIFIED
        || status == FileStatus.HIJACKED
        || status == FileStatus.OBSOLETE;
  }

  private static final class UpdateFileResult {
    private final List<VcsException> errors;
    private final UpdatedFiles updatedFiles;

    private UpdateFileResult(@NotNull List<VcsException> errors, @NotNull UpdatedFiles updatedFiles) {
      this.errors = errors;
      this.updatedFiles = updatedFiles;
    }

    @NotNull
    private static UpdateFileResult empty() {
      return new UpdateFileResult(new ArrayList<VcsException>(), UpdatedFiles.create());
    }
  }

  private static final class SafeMergeResult {
    private final boolean handled;
    private final VcsException error;

    private SafeMergeResult(boolean handled, VcsException error) {
      this.handled = handled;
      this.error = error;
    }

    @NotNull
    private static SafeMergeResult notHandled() {
      return new SafeMergeResult(false, null);
    }

    @NotNull
    private static SafeMergeResult handled() {
      return new SafeMergeResult(true, null);
    }

    @NotNull
    private static SafeMergeResult error(@NotNull String message) {
      return error(new VcsException(message));
    }

    @NotNull
    private static SafeMergeResult error(@NotNull VcsException error) {
      return new SafeMergeResult(true, error);
    }
  }
}
