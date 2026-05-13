package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.Application;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Ref;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.actions.VcsContextFactory;
import com.intellij.openapi.vcs.changes.VcsDirtyScopeManager;
import com.intellij.openapi.vfs.VfsUtilCore;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.newvfs.RefreshQueue;
import com.intellij.ui.GuiUtils;
import com.intellij.util.io.DigestUtil;
import com.intellij.util.io.ReadOnlyAttributeUtil;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.InvocationTargetException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.core.TFSVcs;
import org.jetbrains.tfsIntegration.core.TfsGuidewireBulkUpdate;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class TfsFileUtil {
  public static List<FilePath> getFilePaths(@NotNull VirtualFile[] files) {
    return getFilePaths(Arrays.asList(files));
  }

  public static List<FilePath> getFilePaths(@NotNull Collection<? extends VirtualFile> files) {
    List<FilePath> paths = new ArrayList<FilePath>(files.size());
    for (VirtualFile file : files) {
      paths.add(getFilePath(file));
    }
    return paths;
  }

  public static FilePath getFilePath(@NotNull VirtualFile file) {
    return VcsContextFactory.SERVICE.getInstance().createFilePathOn(file);
  }

  public static void setReadOnly(VirtualFile file, boolean status) throws IOException {
    setReadOnly(Collections.singletonList(file), status);
  }

  public static void setReadOnly(final Collection<? extends VirtualFile> files, final boolean status)
      throws IOException {
    if (!isVfsRefreshSafe(null)) {
      return;
    }
    final Ref<IOException> exception = new Ref<IOException>();
    try {
      GuiUtils.runOrInvokeAndWait(new Runnable() {
        @Override
        public void run() {
          if (!isVfsRefreshSafe(null)) {
            return;
          }
          ApplicationManager.getApplication().runWriteAction(new Runnable() {
            @Override
            public void run() {
              if (!isVfsRefreshSafe(null)) {
                return;
              }
              try {
                for (VirtualFile file : files) {
                  if (isVirtualFileRefreshable(file)) {
                    ReadOnlyAttributeUtil.setReadOnlyAttribute(file, status);
                  }
                }
              } catch (IOException e) {
                exception.set(e);
              }
            }
          });
        }
      });
    } catch (InvocationTargetException ignored) {
    } catch (InterruptedException ignored) {
    }

    if (!exception.isNull()) {
      throw exception.get();
    }
  }

  private static void setReadOnly(final String path, final boolean status) throws IOException {
    if (!isVfsRefreshSafe(null)) {
      return;
    }
    final Ref<IOException> exception = new Ref<IOException>();
    try {
      GuiUtils.runOrInvokeAndWait(new Runnable() {
        @Override
        public void run() {
          if (!isVfsRefreshSafe(null)) {
            return;
          }
          try {
            ReadOnlyAttributeUtil.setReadOnlyAttribute(path, status);
          } catch (IOException e) {
            exception.set(e);
          }
        }
      });
    } catch (InvocationTargetException ignored) {
    } catch (InterruptedException ignored) {
    }

    if (!exception.isNull()) {
      throw exception.get();
    }
  }

  public static void markFileDirty(final Project project, @NotNull final FilePath file) {
    if (!isVfsRefreshSafe(project)) {
      return;
    }
    ApplicationManager.getApplication().runReadAction(new Runnable() {
      @Override
      public void run() {
        if (!isVfsRefreshSafe(project)) {
          return;
        }
        VcsDirtyScopeManager.getInstance(project).fileDirty(file);
      }
    });
  }

  public static void markFilesDirty(final Project project, @NotNull Collection<? extends FilePath> files) {
    if (!isVfsRefreshSafe(project) || files.isEmpty()) {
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
        if (!isVfsRefreshSafe(project)) {
          return;
        }
        VcsDirtyScopeManager.getInstance(project).filePathsDirty(
            Collections.<FilePath>emptyList(),
            safeFiles);
      }
    });
  }

  public static void markEverythingDirty(final Project project) {
    if (!isVfsRefreshSafe(project)) {
      return;
    }
    ApplicationManager.getApplication().runReadAction(new Runnable() {
      @Override
      public void run() {
        if (!isVfsRefreshSafe(project)) {
          return;
        }
        VcsDirtyScopeManager.getInstance(project).markEverythingDirty();
      }
    });
  }

  public static void markDirtyRecursively(final Project project, final Collection<? extends FilePath> roots) {
    if (roots.isEmpty() || !isVfsRefreshSafe(project)) {
      return;
    }
    ApplicationManager.getApplication().runReadAction(new Runnable() {
      @Override
      public void run() {
        if (!isVfsRefreshSafe(project)) {
          return;
        }
        for (FilePath root : roots) {
          VcsDirtyScopeManager.getInstance(project).dirDirtyRecursively(root);
        }
      }
    });
  }

  public static void markDirty(final Project project,
                               final Collection<? extends FilePath> roots,
                               final Collection<? extends FilePath> files) {
    if (roots.isEmpty() && files.isEmpty() || !isVfsRefreshSafe(project)) {
      return;
    }
    ApplicationManager.getApplication().runReadAction(new Runnable() {
      @Override
      public void run() {
        if (!isVfsRefreshSafe(project)) {
          return;
        }
        for (FilePath root : roots) {
          VcsDirtyScopeManager.getInstance(project).dirDirtyRecursively(root);
        }
        for (FilePath file : files) {
          VcsDirtyScopeManager.getInstance(project).fileDirty(file);
        }
      }
    });
  }

  public static void markDirtyRecursively(final Project project, final FilePath rootDir) {
    if (!isVfsRefreshSafe(project)) {
      return;
    }
    ApplicationManager.getApplication().runReadAction(new Runnable() {
      @Override
      public void run() {
        if (!isVfsRefreshSafe(project)) {
          return;
        }
        VcsDirtyScopeManager.getInstance(project).dirDirtyRecursively(rootDir);
      }
    });
  }

  public static void markFileDirty(final Project project, @NotNull final VirtualFile file) {
    if (!isVfsRefreshSafe(project)) {
      return;
    }
    ApplicationManager.getApplication().runReadAction(new Runnable() {
      @Override
      public void run() {
        if (!isVfsRefreshSafe(project)) {
          return;
        }
        VcsDirtyScopeManager.getInstance(project).fileDirty(file);
      }
    });
  }

  public static void refreshAndMarkDirty(Project project, Collection<? extends VirtualFile> roots, boolean async) {
    refreshAndMarkDirty(project, VfsUtilCore.toVirtualFileArray(roots), async);
  }

  public static void refreshAndInvalidate(Project project, FilePath[] roots, boolean async) {
    if (!isVfsRefreshSafe(project) || roots == null || roots.length == 0) {
      return;
    }
    List<VirtualFile> files = new ArrayList<VirtualFile>(roots.length);
    for (FilePath root : roots) {
      if (!isVfsRefreshSafe(project)) {
        return;
      }
      if (root == null) {
        continue;
      }
      try {
        VirtualFile file = root.getVirtualFile();
        if (isVirtualFileRefreshable(file)) {
          files.add(file);
        }
      } catch (RuntimeException ignored) {
      }
    }
    refreshAndMarkDirty(project, VfsUtilCore.toVirtualFileArray(files), async);
  }

  public static void refreshAndMarkDirty(final Project project, final VirtualFile[] roots, boolean async) {
    if (!isVfsRefreshSafe(project)) {
      return;
    }
    final VirtualFile[] validRoots = validRefreshRoots(roots);
    if (validRoots.length == 0) {
      return;
    }
    final boolean bulkUpdate = TfsGuidewireBulkUpdate.begin(project);
    try {
      RefreshQueue.getInstance().refresh(async, true, new Runnable() {
        @Override
        public void run() {
          try {
            if (!isVfsRefreshSafe(project)) {
              return;
            }
            for (VirtualFile root : validRoots) {
              try {
                if (!isVirtualFileRefreshable(root)) {
                  continue;
                }
                VcsDirtyScopeManager.getInstance(project).dirDirtyRecursively(root);
              } catch (RuntimeException e) {
                if (isVfsRefreshSafe(project)) {
                  TFSVcs.LOG.warn("Error in refresh delegate", e);
                }
              }
            }
          } finally {
            TfsGuidewireBulkUpdate.end(project, bulkUpdate);
          }
        }
      }, validRoots);
    } catch (RuntimeException e) {
      TfsGuidewireBulkUpdate.end(project, bulkUpdate);
      throw e;
    }
  }

  public static void refreshAndFindFile(final FilePath path) {
    refreshAndFindFile(null, path);
  }

  public static List<VirtualFile> refreshAndFindFiles(final Project project,
                                                      @NotNull Collection<? extends FilePath> paths,
                                                      boolean async) {
    List<VirtualFile> result = new ArrayList<VirtualFile>();
    if (!isVfsRefreshSafe(project) || paths.isEmpty()) {
      return result;
    }

    final Map<String, File> filesToRefresh = new LinkedHashMap<String, File>();
    final List<File> requestedFiles = new ArrayList<File>(paths.size());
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
      if (!isVfsRefreshSafe(project)) {
        return result;
      }
      try {
        VirtualFile virtualFile = fileSystem.findFileByIoFile(requestedFile);
        if (isVirtualFileRefreshable(virtualFile)) {
          result.add(virtualFile);
        }
      } catch (RuntimeException ignored) {
      }
    }
    return result;
  }

  public static void refreshAndFindFile(final Project project, final FilePath path) {
    if (!isVfsRefreshSafe(project) || path == null) {
      return;
    }
    try {
      GuiUtils.runOrInvokeAndWait(new Runnable() {
        @Override
        public void run() {
          if (!isVfsRefreshSafe(project)) {
            return;
          }
          ApplicationManager.getApplication().runWriteAction(new Runnable() {
            @Override
            public void run() {
              if (isVfsRefreshSafe(project)) {
                VirtualFile refreshed = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(path.getIOFile());
                if (refreshed == null) {
                  File parent = path.getIOFile().getParentFile();
                  if (parent != null) {
                    LocalFileSystem.getInstance().refreshAndFindFileByIoFile(parent);
                  }
                }
              }
            }
          });
        }
      });
    } catch (InvocationTargetException ignored) {
    } catch (InterruptedException ignored) {
    }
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

  private static boolean isVfsRefreshSafe(Project project) {
    Application application = ApplicationManager.getApplication();
    if (application == null || application.isDisposed() || application.isDisposeInProgress()) {
      return false;
    }
    return project == null || !project.isDisposed();
  }

  private static VirtualFile[] validRefreshRoots(VirtualFile[] roots) {
    if (roots == null || roots.length == 0) {
      return VirtualFile.EMPTY_ARRAY;
    }
    List<VirtualFile> result = new ArrayList<VirtualFile>(roots.length);
    for (VirtualFile root : roots) {
      if (isVirtualFileRefreshable(root)) {
        result.add(root);
      }
    }
    return VfsUtilCore.toVirtualFileArray(result);
  }

  private static boolean isVirtualFileRefreshable(VirtualFile root) {
    try {
      return root != null && root.isValid();
    } catch (RuntimeException ignored) {
      return false;
    }
  }

  public static void setFileContent(@NotNull File destination, @NotNull ContentWriter contentWriter)
      throws TfsException, IOException {
    TFSVcs.assertTrue(!destination.isDirectory(), destination + " expected to be a file");
    OutputStream fileStream = null;
    try {
      if (destination.exists() && !destination.canWrite()) {
        setReadOnly(destination.getPath(), false);
      }
      fileStream = new FileOutputStream(destination);
      contentWriter.write(fileStream);
    } finally {
      if (fileStream != null) {
        try {
          fileStream.close();
        } catch (IOException ignored) {
        }
      }
    }
  }

  public static boolean hasWritableChildFile(File file) {
    File[] files = file.listFiles();
    if (files != null) {
      for (File child : files) {
        if (child.isFile() && child.canWrite() || hasWritableChildFile(child)) {
          return true;
        }
      }
    }
    return false;
  }

  public static boolean isFileWritable(FilePath localPath) {
    try {
      VirtualFile file = localPath.getVirtualFile();
      return isVirtualFileRefreshable(file) && file.isWritable() && !file.isDirectory();
    } catch (RuntimeException ignored) {
      return false;
    }
  }

  public static boolean localItemExists(FilePath localPath) {
    try {
      VirtualFile file = localPath.getVirtualFile();
      if (isVirtualFileRefreshable(file) && file.exists()) {
        return true;
      }
    } catch (RuntimeException ignored) {
    }
    try {
      return localPath.getIOFile().exists();
    } catch (RuntimeException ignored) {
      return false;
    }
  }

  public static byte[] calculateMD5(File file) throws IOException {
    MessageDigest digest = DigestUtil.md5();
    InputStream input = null;
    try {
      input = new BufferedInputStream(new FileInputStream(file));
      byte[] buffer = new byte[8192];
      int read;
      while ((read = input.read(buffer)) > 0) {
        digest.update(buffer, 0, read);
      }
      return digest.digest();
    } finally {
      if (input != null) {
        try {
          input.close();
        } catch (IOException ignored) {
        }
      }
    }
  }

  public interface ContentWriter {
    void write(OutputStream outputStream) throws TfsException;
  }
}
