package org.jetbrains.tfsIntegration.core.tfs.operations;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.update.UpdatedFiles;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Failure;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.GetOperation;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import org.jetbrains.annotations.NonNls;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.core.TFSBundle;
import org.jetbrains.tfsIntegration.core.tfs.ItemPath;
import org.jetbrains.tfsIntegration.core.tfs.ResultWithFailures;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlPath;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class UndoPendingChanges {
   @NonNls
   private static final String STALE_UNLOCK_ERROR = "TF14090";

   public UndoPendingChanges() {
   }

   public static UndoPendingChanges.UndoPendingChangesResult execute(Project project, WorkspaceInfo workspace, Collection<String> serverPaths, boolean forbidDownload, @NotNull ApplyProgress progress, boolean tolerateNoChangesFailure) {
      return execute(project, workspace, serverPaths, forbidDownload, progress, tolerateNoChangesFailure, false);
   }

   public static UndoPendingChanges.UndoPendingChangesResult execute(Project project, WorkspaceInfo workspace, Collection<String> serverPaths, boolean forbidDownload, @NotNull ApplyProgress progress, boolean tolerateNoChangesFailure, boolean tolerateStaleUnlockFailure) {
      if (progress == null) {
         $$$reportNull$$$0(0);
      }

      if (serverPaths.isEmpty()) {
         return new UndoPendingChanges.UndoPendingChangesResult(Collections.emptyMap(), Collections.emptyList());
      } else {
         try {
            ResultWithFailures<GetOperation> result = workspace.getServer().getVCS().undoPendingChanges(workspace.getName(), workspace.getOwnerName(), serverPaths, project, TFSBundle.message("reverting"));
            Collection<Failure> failures = result.getFailures();
            if (tolerateNoChangesFailure) {
               Iterator i = failures.iterator();

               while(i.hasNext()) {
                  if ("ItemNotCheckedOutException".equals(((Failure)i.next()).getCode())) {
                     i.remove();
                  }
               }
            }
            if (tolerateStaleUnlockFailure) {
               Iterator i = failures.iterator();

               while(i.hasNext()) {
                  if (isStaleUnlockFailure((Failure)i.next())) {
                     i.remove();
                  }
               }
            }

            Collection<VcsException> errors = new ArrayList(TfsUtil.getVcsExceptions(failures));
            Map<ItemPath, ItemPath> undonePaths = new HashMap();
            Iterator var10 = result.getResult().iterator();

            while(var10.hasNext()) {
               GetOperation getOperation = (GetOperation)var10.next();
               if (getOperation.getSlocal() != null && getOperation.getTlocal() != null) {
                  FilePath sourcePath = VersionControlPath.getFilePath(getOperation.getSlocal(), getOperation.getType() == ItemType.Folder);
                  FilePath targetPath = VersionControlPath.getFilePath(getOperation.getTlocal(), getOperation.getType() == ItemType.Folder);
                  undonePaths.put(new ItemPath(sourcePath, (String)workspace.findServerPathsByLocalPath(sourcePath, false, project).iterator().next()), new ItemPath(targetPath, (String)workspace.findServerPathsByLocalPath(targetPath, false, project).iterator().next()));
               }
            }

            ApplyGetOperations.DownloadMode downloadMode = forbidDownload ? ApplyGetOperations.DownloadMode.FORBID : ApplyGetOperations.DownloadMode.FORCE;
            Collection<VcsException> applyingErrors = ApplyGetOperations.execute(project, workspace, result.getResult(), progress, (UpdatedFiles)null, downloadMode);
            errors.addAll(applyingErrors);
            return new UndoPendingChanges.UndoPendingChangesResult(undonePaths, errors);
         } catch (TfsException var14) {
            return new UndoPendingChanges.UndoPendingChangesResult(Collections.emptyMap(), Collections.singletonList(new VcsException(var14)));
         }
      }
   }

   static boolean isStaleUnlockFailure(Failure failure) {
      if (failure == null) {
         return false;
      }
      String code = failure.getCode();
      String message = failure.getMessage();
      if (contains(code, STALE_UNLOCK_ERROR) || contains(message, STALE_UNLOCK_ERROR)) {
         return true;
      }
      return contains(message, "Cannot unlock") && contains(message, "not currently locked");
   }

   private static boolean contains(String text, String fragment) {
      return text != null && text.contains(fragment);
   }

   public static class UndoPendingChangesResult {
      public final Collection<VcsException> errors;
      public final Map<ItemPath, ItemPath> undonePaths;

      public UndoPendingChangesResult(Map<ItemPath, ItemPath> undonePaths, Collection<VcsException> errors) {
         this.undonePaths = undonePaths;
         this.errors = errors;
      }
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
