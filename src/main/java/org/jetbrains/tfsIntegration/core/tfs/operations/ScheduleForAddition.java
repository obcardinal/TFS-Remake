package org.jetbrains.tfsIntegration.core.tfs.operations;

import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.LocalFilePath;
import com.intellij.openapi.vfs.VirtualFile;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.GetOperation;
import java.io.File;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import org.jetbrains.tfsIntegration.core.RestTfvcPendingAddStore;
import org.jetbrains.tfsIntegration.core.RestTfvcPendingRemoveStore;
import org.jetbrains.tfsIntegration.core.TFSBundle;
import org.jetbrains.tfsIntegration.core.tfs.ItemPath;
import org.jetbrains.tfsIntegration.core.tfs.ResultWithFailures;
import org.jetbrains.tfsIntegration.core.tfs.TfIgnore;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlPath;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class ScheduleForAddition {
   private static final String NO_SAFE_SERVER_PATH_MESSAGE =
      "Add to VCS needs a known TFVC server path for local workspace pending-add state.";
   private static final String IGNORED_FILE_MESSAGE =
      "Add to VCS skipped an ignored file. Remove the matching .tfignore rule before adding it.";
   private static final String PENDING_ADD_STORE_UNAVAILABLE_MESSAGE =
      "Add to VCS could not persist source-owned local workspace pending-add state.";

   public ScheduleForAddition() {
   }

   public static Collection<VcsException> execute(Project project, WorkspaceInfo workspace, List<ItemPath> paths) {
      if (workspace.isLocal()) {
         return scheduleLocalWorkspacePendingAdd(project, workspace, paths);
      }

      try {
         ResultWithFailures<GetOperation> serverResults = workspace.getServer().getVCS().scheduleForAddition(workspace.getName(), workspace.getOwnerName(), paths, project, TFSBundle.message("scheduling.for.addition"));
         Iterator var4 = serverResults.getResult().iterator();

         while(var4.hasNext()) {
            GetOperation getOp = (GetOperation)var4.next();
            VirtualFile file = VersionControlPath.getVirtualFile(getOp.getTlocal());
            if (file != null && file.isValid()) {
               TfsFileUtil.markFileDirty(project, file);
            }
         }

         return TfsUtil.getVcsExceptions(serverResults.getFailures());
      } catch (TfsException var7) {
         return Collections.singletonList(new VcsException(var7));
      }
   }

   public static List<FilePath> collectAddableFilePaths(Collection<? extends FilePath> paths) {
      List<FilePath> result = new ArrayList<FilePath>();
      if (paths == null || paths.isEmpty()) {
         return result;
      }
      TfIgnore.Context tfIgnore = TfIgnore.createContext();
      for (FilePath path : paths) {
         ProgressManager.checkCanceled();
         if (path == null) {
            continue;
         }
         if (path.isDirectory()) {
            collectAddableFilePaths(path.getIOFile(), result, tfIgnore);
         } else if (!result.contains(path)) {
            result.add(path);
         }
      }
      return result;
   }

   private static void collectAddableFilePaths(File directory, List<FilePath> result, TfIgnore.Context tfIgnore) {
      ProgressManager.checkCanceled();
      FilePath directoryPath = new LocalFilePath(directory.getPath(), true);
      if (tfIgnore.isIgnored(directoryPath)) {
         return;
      }
      File[] children = directory.listFiles();
      if (children == null || children.length == 0) {
         return;
      }
      Arrays.sort(children);
      for (File child : children) {
         ProgressManager.checkCanceled();
         FilePath childPath = new LocalFilePath(child.getPath(), child.isDirectory());
         if (tfIgnore.isIgnored(childPath)) {
            continue;
         }
         if (child.isDirectory()) {
            collectAddableFilePaths(child, result, tfIgnore);
         } else if (child.isFile() && !result.contains(childPath)) {
            result.add(childPath);
         }
      }
   }

   private static Collection<VcsException> scheduleLocalWorkspacePendingAdd(Project project,
                                                                            WorkspaceInfo workspace,
                                                                            List<ItemPath> paths) {
      if (paths == null || paths.isEmpty()) {
         return Collections.emptyList();
      }

      List<VcsException> errors = new ArrayList<VcsException>();
      List<ItemPath> pendingAdds = new ArrayList<ItemPath>();
      List<FilePath> dirtyRoots = new ArrayList<FilePath>();
      TfIgnore.Context tfIgnore = TfIgnore.createContext();
      for (ItemPath path : paths) {
         ProgressManager.checkCanceled();
         if (path == null) {
            continue;
         }
         if (!RestTfvcPendingAddStore.isValidServerPath(path.getServerPath())) {
            errors.add(new VcsException(NO_SAFE_SERVER_PATH_MESSAGE + " " + path.getLocalPath().getPresentableUrl()));
            continue;
         }
         if (path.getLocalPath().isDirectory()) {
            dirtyRoots.add(path.getLocalPath());
            collectDirectoryPendingAdds(project, workspace, path, pendingAdds, errors, tfIgnore);
            continue;
         }
         collectFilePendingAdd(project, workspace, path, pendingAdds, errors, tfIgnore, true);
      }

      if (!pendingAdds.isEmpty()) {
         int stored = RestTfvcPendingAddStore.add(project, workspace, pendingAdds);
         if (stored == 0) {
            errors.add(new VcsException(PENDING_ADD_STORE_UNAVAILABLE_MESSAGE));
         } else {
            for (ItemPath pendingAdd : pendingAdds) {
               TfsFileUtil.markFileDirty(project, pendingAdd.getLocalPath());
            }
            for (FilePath dirtyRoot : dirtyRoots) {
               TfsFileUtil.markDirtyRecursively(project, dirtyRoot);
            }
         }
      }
      return errors;
   }

   private static void collectDirectoryPendingAdds(Project project,
                                                   WorkspaceInfo workspace,
                                                   ItemPath root,
                                                   List<ItemPath> pendingAdds,
                                                   List<VcsException> errors,
                                                   TfIgnore.Context tfIgnore) {
      if (tfIgnore.isIgnored(root.getLocalPath())) {
         errors.add(new VcsException(IGNORED_FILE_MESSAGE + " " + root.getLocalPath().getPresentableUrl()));
         return;
      }
      File rootFile = root.getLocalPath().getIOFile();
      collectDirectoryPendingAdds(project, workspace, root, rootFile, pendingAdds, errors, tfIgnore);
   }

   private static void collectDirectoryPendingAdds(Project project,
                                                   WorkspaceInfo workspace,
                                                   ItemPath root,
                                                   File directory,
                                                   List<ItemPath> pendingAdds,
                                                   List<VcsException> errors,
                                                   TfIgnore.Context tfIgnore) {
      ProgressManager.checkCanceled();
      File[] children = directory.listFiles();
      if (children == null || children.length == 0) {
         return;
      }
      Arrays.sort(children);
      for (File child : children) {
         ProgressManager.checkCanceled();
         FilePath childPath = new LocalFilePath(child.getPath(), child.isDirectory());
         if (tfIgnore.isIgnored(childPath)) {
            continue;
         }
         if (child.isDirectory()) {
            collectDirectoryPendingAdds(project, workspace, root, child, pendingAdds, errors, tfIgnore);
            continue;
         }
         if (child.isFile()) {
            String serverPath = resolveChildServerPath(workspace, root, childPath);
            collectFilePendingAdd(project, workspace, new ItemPath(childPath, serverPath), pendingAdds, errors, tfIgnore, false);
         }
      }
   }

   private static String resolveChildServerPath(WorkspaceInfo workspace, ItemPath root, FilePath childPath) {
      Collection serverPaths = workspace.findServerPathsByLocalPathCached(childPath, false);
      for (Object serverPathObject : serverPaths) {
         ProgressManager.checkCanceled();
         String serverPath = (String) serverPathObject;
         if (RestTfvcPendingAddStore.isValidServerPath(serverPath)) {
            return serverPath;
         }
      }
      return VersionControlPath.getCombinedServerPath(root.getLocalPath(), root.getServerPath(), childPath);
   }

   private static void collectFilePendingAdd(Project project,
                                             WorkspaceInfo workspace,
                                             ItemPath path,
                                             List<ItemPath> pendingAdds,
                                             List<VcsException> errors,
                                             TfIgnore.Context tfIgnore,
                                             boolean reportIgnored) {
      if (!RestTfvcPendingAddStore.isValidServerPath(path.getServerPath())) {
         errors.add(new VcsException(NO_SAFE_SERVER_PATH_MESSAGE + " " + path.getLocalPath().getPresentableUrl()));
         return;
      }
      if (tfIgnore.isIgnored(path.getLocalPath())) {
         if (reportIgnored) {
            errors.add(new VcsException(IGNORED_FILE_MESSAGE + " " + path.getLocalPath().getPresentableUrl()));
         }
         return;
      }
      if (RestTfvcPendingRemoveStore.find(project, workspace, path.getLocalPath()) != null) {
         RestTfvcPendingRemoveStore.remove(project, workspace, path.getLocalPath());
         TfsFileUtil.markFileDirty(project, path.getLocalPath());
         return;
      }
      if (!pendingAdds.contains(path)) {
         pendingAdds.add(path);
      }
   }
}
