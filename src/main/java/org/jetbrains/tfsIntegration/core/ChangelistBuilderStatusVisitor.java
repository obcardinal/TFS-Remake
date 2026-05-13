package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.changes.Change;
import com.intellij.openapi.vcs.changes.ChangelistBuilder;
import com.intellij.openapi.vcs.changes.ContentRevision;
import com.intellij.openapi.vcs.changes.CurrentContentRevision;
import com.intellij.openapi.vfs.VirtualFile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.revision.TFSContentRevision;
import org.jetbrains.tfsIntegration.core.tfs.ServerStatus;
import org.jetbrains.tfsIntegration.core.tfs.StatusVisitor;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

class ChangelistBuilderStatusVisitor implements StatusVisitor {
   private static final long IDENTICAL_EDIT_REPAIR_MAX_BYTES = Math.max(0L,
      Long.getLong("org.jetbrains.tfsIntegration.status.identicalEditRepairMaxBytes", 1024L * 1024L));
   @NotNull
   private final Project myProject;
   @NotNull
   private final ChangelistBuilder myChangelistBuilder;
   @NotNull
   private final WorkspaceInfo myWorkspace;

   ChangelistBuilderStatusVisitor(@NotNull Project project, @NotNull ChangelistBuilder changelistBuilder, @NotNull WorkspaceInfo workspace) {
      if (project == null) {
         $$$reportNull$$$0(0);
      }

      if (changelistBuilder == null) {
         $$$reportNull$$$0(1);
      }

      if (workspace == null) {
         $$$reportNull$$$0(2);
      }

      this.myProject = project;
      this.myChangelistBuilder = changelistBuilder;
      this.myWorkspace = workspace;
   }

   public void unversioned(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
      if (localPath == null) {
         $$$reportNull$$$0(3);
      }

      if (serverStatus == null) {
         $$$reportNull$$$0(4);
      }

      if (localItemExists) {
         this.myChangelistBuilder.processUnversionedFile(localPath);
      }

   }

   public void checkedOutForEdit(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
      if (localPath == null) {
         $$$reportNull$$$0(5);
      }

      if (serverStatus == null) {
         $$$reportNull$$$0(6);
      }

      if (localItemExists) {
         TFSContentRevision baseRevision = this.createBaseRevision(localPath, serverStatus);
         if (this.shouldSuppressLocalWorkspaceIdenticalEdit(localPath, serverStatus, baseRevision)) {
            return;
         }
         this.myChangelistBuilder.processChange(new Change(baseRevision, CurrentContentRevision.create(localPath)), TFSVcs.getKey());
      } else {
         this.myChangelistBuilder.processLocallyDeletedFile(localPath);
      }

   }

   public void scheduledForAddition(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
      if (localPath == null) {
         $$$reportNull$$$0(7);
      }

      if (serverStatus == null) {
         $$$reportNull$$$0(8);
      }

      if (localItemExists) {
         this.myChangelistBuilder.processChange(new Change((ContentRevision)null, new CurrentContentRevision(localPath)), TFSVcs.getKey());
      } else {
         this.myChangelistBuilder.processLocallyDeletedFile(localPath);
      }

   }

   public void scheduledForDeletion(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
      if (localPath == null) {
         $$$reportNull$$$0(9);
      }

      if (serverStatus == null) {
         $$$reportNull$$$0(10);
      }

      TFSContentRevision baseRevision = this.createBaseRevision(localPath, serverStatus);
      this.myChangelistBuilder.processChange(new Change(baseRevision, (ContentRevision)null), TFSVcs.getKey());
   }

   public void outOfDate(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatusm) {
      if (localPath == null) {
         $$$reportNull$$$0(11);
      }

      if (serverStatusm == null) {
         $$$reportNull$$$0(12);
      }

      this.upToDate(localPath, localItemExists, serverStatusm);
   }

   public void deleted(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
      if (localPath == null) {
         $$$reportNull$$$0(13);
      }

      if (serverStatus == null) {
         $$$reportNull$$$0(14);
      }

      if (localItemExists) {
         this.myChangelistBuilder.processUnversionedFile(localPath);
      }

   }

   public void upToDate(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
      if (localPath == null) {
         $$$reportNull$$$0(15);
      }

      if (serverStatus == null) {
         $$$reportNull$$$0(16);
      }

      if (localItemExists) {
         if (!this.myWorkspace.isLocal() && TfsFileUtil.isFileWritable(localPath)) {
            this.myChangelistBuilder.processModifiedWithoutCheckout(localPath.getVirtualFile());
         }
      } else {
         this.myChangelistBuilder.processLocallyDeletedFile(localPath);
      }

   }

   public void renamed(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
      if (localPath == null) {
         $$$reportNull$$$0(17);
      }

      if (serverStatus == null) {
         $$$reportNull$$$0(18);
      }

      if (localItemExists) {
         FilePath beforePath = this.myWorkspace.findLocalPathByServerPath(serverStatus.sourceItem, serverStatus.isDirectory, this.myProject);
         TFSContentRevision before = this.createBaseRevision(beforePath, serverStatus);
         ContentRevision after = CurrentContentRevision.create(localPath);
         this.myChangelistBuilder.processChange(new Change(before, after), TFSVcs.getKey());
      } else {
         this.myChangelistBuilder.processLocallyDeletedFile(localPath);
      }

   }

   public void renamedCheckedOut(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
      if (localPath == null) {
         $$$reportNull$$$0(19);
      }

      if (serverStatus == null) {
         $$$reportNull$$$0(20);
      }

      if (localItemExists) {
         FilePath beforePath = this.myWorkspace.findLocalPathByServerPath(serverStatus.sourceItem, serverStatus.isDirectory, this.myProject);
         TFSContentRevision before = this.createBaseRevision(beforePath, serverStatus);
         ContentRevision after = CurrentContentRevision.create(localPath);
         this.myChangelistBuilder.processChange(new Change(before, after), TFSVcs.getKey());
      } else {
         this.myChangelistBuilder.processLocallyDeletedFile(localPath);
      }

   }

   public void undeleted(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) throws TfsException {
      if (localPath == null) {
         $$$reportNull$$$0(21);
      }

      if (serverStatus == null) {
         $$$reportNull$$$0(22);
      }

      this.checkedOutForEdit(localPath, localItemExists, serverStatus);
   }

   @NotNull
   private TFSContentRevision createBaseRevision(@NotNull FilePath localPath,
                                                 @NotNull ServerStatus serverStatus) {
      String serverPath = firstServerPath(serverStatus.sourceItem, serverStatus.targetItem, this.findCachedServerPath(localPath));
      if (isServerPath(serverPath) && serverStatus.localVer > 0) {
         return TFSContentRevision.create(this.myProject, this.myWorkspace, localPath, serverPath, serverStatus.localVer);
      }
      return TFSContentRevision.create(this.myProject, this.myWorkspace, localPath, serverStatus.localVer, serverStatus.itemId);
   }

   private boolean shouldSuppressLocalWorkspaceIdenticalEdit(@NotNull FilePath localPath,
                                                             @NotNull ServerStatus serverStatus,
                                                             @NotNull TFSContentRevision baseRevision) {
      if (!this.myWorkspace.isLocal() || serverStatus.isDirectory || serverStatus.localVer <= 0 || serverStatus.itemId <= 0) {
         return false;
      }
      if (hasUnsavedDocument(localPath)) {
         return false;
      }
      byte[] localContent = readLocalContent(localPath);
      if (localContent == null) {
         return false;
      }
      byte[] baseContent = baseRevision.getCachedContentAsBytes();
      if (baseContent == null) {
         baseContent = baseRevision.getCachedOrSmallContentAsBytes(IDENTICAL_EDIT_REPAIR_MAX_BYTES);
      }
      if (baseContent != null && Arrays.equals(localContent, baseContent)) {
         this.recordVerifiedCleanLocalVersion(localPath, serverStatus, serverStatus.localVer, localContent);
         return true;
      }
      return this.shouldSuppressLocalWorkspaceStaleBaseEditAtLatest(localPath, serverStatus, localContent);
   }

   private boolean shouldSuppressLocalWorkspaceStaleBaseEditAtLatest(@NotNull FilePath localPath,
                                                                     @NotNull ServerStatus serverStatus,
                                                                     @NotNull byte[] localContent) {
      if (serverStatus.latestVer <= serverStatus.localVer || serverStatus.latestVer <= 0) {
         return false;
      }
      String serverPath = firstServerPath(serverStatus.targetItem, serverStatus.sourceItem, this.findCachedServerPath(localPath));
      if (serverPath == null) {
         return false;
      }
      TFSContentRevision latestRevision = TFSContentRevision.create(
         this.myProject,
         this.myWorkspace,
         localPath,
         serverPath,
         serverStatus.latestVer);
      byte[] latestContent = latestRevision.getCachedOrSmallContentAsBytes(IDENTICAL_EDIT_REPAIR_MAX_BYTES);
      if (latestContent == null || !Arrays.equals(localContent, latestContent)) {
         return false;
      }
      this.recordVerifiedCleanLocalVersion(localPath, serverStatus, serverStatus.latestVer, localContent);
      return true;
   }

   @Nullable
   private static byte[] readLocalContent(@NotNull FilePath localPath) {
      try {
         Path path = localPath.getIOFile().toPath();
         return Files.isRegularFile(path) ? Files.readAllBytes(path) : null;
      } catch (IOException e) {
         return null;
      } catch (ProcessCanceledException e) {
         throw e;
      } catch (RuntimeException e) {
         return null;
      }
   }

   private void recordVerifiedCleanLocalVersion(@NotNull FilePath localPath,
                                                @NotNull ServerStatus serverStatus,
                                                int localVersion,
                                                @NotNull byte[] localContent) {
      String serverPath = firstServerPath(serverStatus.targetItem, serverStatus.sourceItem, this.findCachedServerPath(localPath));
      if (serverPath == null) {
         return;
      }
      RestTfvcVerifiedLocalVersionStore.recordVerifiedContent(
         this.myProject,
         this.myWorkspace,
         localPath,
         serverPath,
         serverStatus.itemId,
         localVersion,
         Integer.MIN_VALUE,
         localContent,
         null);
   }

   private static boolean hasUnsavedDocument(@NotNull FilePath localPath) {
      try {
         VirtualFile file = localPath.getVirtualFile();
         return file != null && FileDocumentManager.getInstance().isFileModified(file);
      } catch (RuntimeException e) {
         return false;
      }
   }

   @Nullable
   private String findCachedServerPath(@NotNull FilePath localPath) {
      Collection serverPaths = this.myWorkspace.findServerPathsByLocalPathCached(localPath, false);
      if (serverPaths == null || serverPaths.isEmpty()) {
         return null;
      }
      Object first = serverPaths.iterator().next();
      return first == null ? null : first.toString();
   }

   @Nullable
   private static String firstServerPath(String first, String second, String third) {
      if (isServerPath(first)) {
         return first;
      }
      if (isServerPath(second)) {
         return second;
      }
      return isServerPath(third) ? third : null;
   }

   private static boolean isServerPath(@Nullable String value) {
      return value != null && value.replace('\\', '/').startsWith("$/");
   }

   // $FF: synthetic method
   private static void $$$reportNull$$$0(int var0) {
      Object[] var10001 = new Object[3];
      switch(var0) {
      case 0:
      default:
         var10001[0] = "project";
         break;
      case 1:
         var10001[0] = "changelistBuilder";
         break;
      case 2:
         var10001[0] = "workspace";
         break;
      case 3:
      case 5:
      case 7:
      case 9:
      case 11:
      case 13:
      case 15:
      case 17:
      case 19:
      case 21:
         var10001[0] = "localPath";
         break;
      case 4:
      case 6:
      case 8:
      case 10:
      case 14:
      case 16:
      case 18:
      case 20:
      case 22:
         var10001[0] = "serverStatus";
         break;
      case 12:
         var10001[0] = "serverStatusm";
      }

      var10001[1] = "org/jetbrains/tfsIntegration/core/ChangelistBuilderStatusVisitor";
      switch(var0) {
      case 0:
      case 1:
      case 2:
      default:
         var10001[2] = "<init>";
         break;
      case 3:
      case 4:
         var10001[2] = "unversioned";
         break;
      case 5:
      case 6:
         var10001[2] = "checkedOutForEdit";
         break;
      case 7:
      case 8:
         var10001[2] = "scheduledForAddition";
         break;
      case 9:
      case 10:
         var10001[2] = "scheduledForDeletion";
         break;
      case 11:
      case 12:
         var10001[2] = "outOfDate";
         break;
      case 13:
      case 14:
         var10001[2] = "deleted";
         break;
      case 15:
      case 16:
         var10001[2] = "upToDate";
         break;
      case 17:
      case 18:
         var10001[2] = "renamed";
         break;
      case 19:
      case 20:
         var10001[2] = "renamedCheckedOut";
         break;
      case 21:
      case 22:
         var10001[2] = "undeleted";
      }

      throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", var10001));
   }
}
