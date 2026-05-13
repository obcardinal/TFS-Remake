package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.FileStatusManager;
import com.intellij.openapi.vcs.changes.ChangeListManager;
import com.intellij.openapi.vcs.changes.InvokeAfterUpdateMode;
import com.intellij.openapi.vcs.changes.VcsDirtyScopeManager;
import com.intellij.openapi.vcs.changes.committed.CommittedChangesCache;
import com.intellij.openapi.vcs.update.FileGroup;
import com.intellij.openapi.vcs.update.UpdatedFiles;
import com.intellij.openapi.vcs.versionBrowser.CommittedChangeList;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.ui.EditorNotifications;
import com.intellij.util.Consumer;
import com.intellij.util.concurrency.AppExecutorUtil;
import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.core.tfs.TfsRevisionNumber;

public final class TfsPostUpdateRefresh {
  private static final long COALESCE_DELAY_MS = Math.max(0L,
      Long.getLong("org.jetbrains.tfsIntegration.postUpdateRefreshCoalesceMs", 750L));
  private static final Object PENDING_LOCK = new Object();
  private static final Map<Project, PendingRefresh> PENDING_REFRESHES =
      new LinkedHashMap<Project, PendingRefresh>();

  private TfsPostUpdateRefresh() {
  }

  public static void refreshCommittedFiles(@NotNull final Project project,
                                           @NotNull Collection<? extends FilePath> localPaths,
                                           final int revision) {
    if (project.isDisposed() || localPaths.isEmpty()) {
      return;
    }

    final UpdatedFiles updatedFiles = UpdatedFiles.create();
    final List<VirtualFile> virtualFiles = refreshLocalChangeFiles(project, localPaths, true);
    for (FilePath localPath : localPaths) {
      if (localPath != null) {
        addUpdatedFile(updatedFiles, localPath, revision);
      }
    }

    CommittedChangesCache cache = CommittedChangesCache.getInstanceIfCreated(project);
    if (cache != null && !updatedFiles.isEmpty()) {
      cache.processUpdatedFiles(updatedFiles, new Consumer<List<CommittedChangeList>>() {
        public void consume(List<CommittedChangeList> ignored) {
          refreshEditorNotifications(project, virtualFiles);
        }
      });
    }
  }

  public static void scheduleLocalChangeFiles(@NotNull final Project project,
                                              @NotNull Collection<? extends FilePath> localPaths) {
    if (project.isDisposed() || localPaths.isEmpty()) {
      return;
    }
    List<FilePath> uniqueLocalPaths = uniqueLocalPaths(localPaths);
    if (uniqueLocalPaths.isEmpty()) {
      return;
    }
    if (COALESCE_DELAY_MS == 0L) {
      refreshLocalChangeFiles(project, uniqueLocalPaths);
      return;
    }
    synchronized (PENDING_LOCK) {
      PendingRefresh pending = PENDING_REFRESHES.get(project);
      if (pending == null) {
        pending = new PendingRefresh();
        PENDING_REFRESHES.put(project, pending);
      }
      pending.add(uniqueLocalPaths);
      if (pending.future == null || pending.future.isDone()) {
        pending.future = AppExecutorUtil.getAppScheduledExecutorService().schedule(new Runnable() {
          @Override
          public void run() {
            flushScheduledLocalChangeFiles(project);
          }
        }, COALESCE_DELAY_MS, TimeUnit.MILLISECONDS);
      }
    }
  }

  public static List<VirtualFile> refreshLocalChangeFiles(@NotNull final Project project,
                                                          @NotNull Collection<? extends FilePath> localPaths) {
    return refreshLocalChangeFiles(project, localPaths, false);
  }

  private static List<VirtualFile> refreshLocalChangeFiles(@NotNull final Project project,
                                                           @NotNull Collection<? extends FilePath> localPaths,
                                                           boolean waitForRefresh) {
    final List<VirtualFile> virtualFiles = new ArrayList<VirtualFile>();
    if (project.isDisposed() || localPaths.isEmpty()) {
      return virtualFiles;
    }
    List<FilePath> uniqueLocalPaths = uniqueLocalPaths(localPaths);
    if (uniqueLocalPaths.isEmpty()) {
      return virtualFiles;
    }
    return refreshLocalChangeFilesNow(project, uniqueLocalPaths, waitForRefresh);
  }

  private static void flushScheduledLocalChangeFiles(@NotNull Project project) {
    PendingRefresh pending;
    synchronized (PENDING_LOCK) {
      pending = PENDING_REFRESHES.remove(project);
    }
    if (pending == null || project.isDisposed()) {
      return;
    }
    refreshLocalChangeFiles(project, pending.paths.values());
  }

  private static List<VirtualFile> refreshLocalChangeFilesNow(@NotNull final Project project,
                                                              @NotNull List<FilePath> uniqueLocalPaths,
                                                              boolean waitForRefresh) {
    final List<VirtualFile> virtualFiles = new ArrayList<VirtualFile>();
    if (project.isDisposed() || uniqueLocalPaths.isEmpty()) {
      return virtualFiles;
    }
    boolean bulkUpdate = TfsGuidewireBulkUpdate.begin(project);
    try {
      virtualFiles.addAll(refreshAndFindFiles(uniqueLocalPaths, false));
      markFilesDirty(project, uniqueLocalPaths);
      FileStatusManager.getInstance(project).fileStatusesChanged();
      refreshChangeLists(project, waitForRefresh);
      refreshEditorNotifications(project, virtualFiles);
    } finally {
      TfsGuidewireBulkUpdate.end(project, bulkUpdate);
    }
    return virtualFiles;
  }

  private static void addUpdatedFile(@NotNull UpdatedFiles updatedFiles,
                                     @NotNull FilePath localPath,
                                     int revision) {
    if (revision <= 0) {
      return;
    }
    updatedFiles.getGroupById(FileGroup.UPDATED_ID).add(
        localPath.getPath(),
        TFSVcs.getKey(),
        new TfsRevisionNumber(revision));
  }

  private static void refreshEditorNotifications(@NotNull final Project project,
                                                 @NotNull final List<VirtualFile> files) {
    if (files.isEmpty()) {
      return;
    }
    Runnable refresh = new Runnable() {
      public void run() {
        if (project.isDisposed()) {
          return;
        }
        FileEditorManager editorManager = FileEditorManager.getInstance(project);
        for (VirtualFile file : files) {
          if (file != null && file.isValid() && editorManager.isFileOpen(file)) {
            EditorNotifications.getInstance(project).updateNotifications(file);
          }
        }
      }
    };
    if (ApplicationManager.getApplication().isDispatchThread()) {
      refresh.run();
    } else {
      ApplicationManager.getApplication().invokeLater(refresh);
    }
  }

  private static void refreshChangeLists(@NotNull Project project, boolean waitForRefresh) {
    ChangeListManager changeListManager = ChangeListManager.getInstance(project);
    changeListManager.scheduleUpdate();
    if (!waitForRefresh || project.isDisposed() || ApplicationManager.getApplication().isDispatchThread()) {
      return;
    }
    try {
      changeListManager.invokeAfterUpdate(
          new Runnable() {
            public void run() {
            }
          },
          InvokeAfterUpdateMode.SYNCHRONOUS_NOT_CANCELLABLE,
          "Refreshing TFS local changes",
          null);
    } catch (RuntimeException ignored) {
    }
  }

  private static List<FilePath> uniqueLocalPaths(@NotNull Collection<? extends FilePath> localPaths) {
    Map<String, FilePath> result = new LinkedHashMap<String, FilePath>();
    for (FilePath localPath : localPaths) {
      if (localPath != null && localPath.getPath() != null) {
        result.put(localPath.getPath(), localPath);
      }
    }
    return new ArrayList<FilePath>(result.values());
  }

  private static List<VirtualFile> refreshAndFindFiles(@NotNull Collection<? extends FilePath> paths, boolean async) {
    List<VirtualFile> result = new ArrayList<VirtualFile>();
    Map<String, File> filesToRefresh = new LinkedHashMap<String, File>();
    List<File> requestedFiles = new ArrayList<File>(paths.size());
    for (FilePath path : paths) {
      if (path == null) {
        continue;
      }
      File file;
      try {
        file = path.getIOFile();
      } catch (RuntimeException ignored) {
        continue;
      }
      requestedFiles.add(file);
      addRefreshFile(filesToRefresh, file);
      File parent = file.getParentFile();
      if (parent != null) {
        addRefreshFile(filesToRefresh, parent);
      }
    }
    if (filesToRefresh.isEmpty()) {
      return result;
    }
    LocalFileSystem fileSystem = LocalFileSystem.getInstance();
    try {
      fileSystem.refreshIoFiles(filesToRefresh.values(), async, false, (Runnable)null);
    } catch (RuntimeException ignored) {
    }
    for (File requestedFile : requestedFiles) {
      try {
        VirtualFile virtualFile = fileSystem.findFileByIoFile(requestedFile);
        if (virtualFile != null && virtualFile.isValid()) {
          result.add(virtualFile);
        }
      } catch (RuntimeException ignored) {
      }
    }
    return result;
  }

  private static void markFilesDirty(@NotNull final Project project, @NotNull Collection<? extends FilePath> files) {
    if (files.isEmpty()) {
      return;
    }
    final List<FilePath> safeFiles = new ArrayList<FilePath>(files.size());
    for (FilePath file : files) {
      if (file != null) {
        safeFiles.add(file);
      }
    }
    if (safeFiles.isEmpty()) {
      return;
    }
    ApplicationManager.getApplication().runReadAction(new Runnable() {
      @Override
      public void run() {
        if (!project.isDisposed()) {
          VcsDirtyScopeManager.getInstance(project).filePathsDirty(
              Collections.<FilePath>emptyList(),
              safeFiles);
        }
      }
    });
  }

  private static void addRefreshFile(Map<String, File> files, File file) {
    if (file == null) {
      return;
    }
    try {
      files.put(file.getAbsolutePath(), file);
    } catch (RuntimeException ignored) {
    }
  }

  private static final class PendingRefresh {
    private final Map<String, FilePath> paths = new LinkedHashMap<String, FilePath>();
    private ScheduledFuture<?> future;

    private void add(@NotNull Collection<? extends FilePath> localPaths) {
      for (FilePath localPath : localPaths) {
        if (localPath != null && localPath.getPath() != null) {
          paths.put(localPath.getPath(), localPath);
        }
      }
    }
  }
}
