package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.openapi.application.Application;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.changes.ChangeListManager;
import com.intellij.openapi.vfs.VfsUtilCore;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileVisitor;
import com.intellij.openapi.vfs.VirtualFileVisitor.Option;
import com.intellij.vcsUtil.VcsUtil;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType_type0;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ExtendedItem;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.LockLevel;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.PendingChange;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.RecursionType;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.RestTfvcPendingAddEntry;
import org.jetbrains.tfsIntegration.core.RestTfvcPendingAddStore;
import org.jetbrains.tfsIntegration.core.RestTfvcPendingDeleteEntry;
import org.jetbrains.tfsIntegration.core.RestTfvcPendingDeleteStore;
import org.jetbrains.tfsIntegration.core.RestTfvcPendingRemoveEntry;
import org.jetbrains.tfsIntegration.core.RestTfvcPendingRemoveStore;
import org.jetbrains.tfsIntegration.core.RestTfvcUpdateBaselineEntry;
import org.jetbrains.tfsIntegration.core.RestTfvcUpdateBaselineStore;
import org.jetbrains.tfsIntegration.core.RestTfvcVerifiedLocalVersionEntry;
import org.jetbrains.tfsIntegration.core.RestTfvcVerifiedLocalVersionStore;
import org.jetbrains.tfsIntegration.core.TFSBundle;
import org.jetbrains.tfsIntegration.core.TFSProgressUtil;
import org.jetbrains.tfsIntegration.core.TFSProjectConfiguration;
import org.jetbrains.tfsIntegration.core.TFSVcs;
import org.jetbrains.tfsIntegration.core.TfvcHistoryDiagnostics;
import org.jetbrains.tfsIntegration.exceptions.ConnectionTimeoutException;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class StatusProvider {
   private static final long STATUS_METADATA_HASH_MAX_BYTES = Math.max(0L,
      Long.getLong("org.jetbrains.tfsIntegration.status.metadataHashMaxBytes", 5L * 1024L * 1024L));
   private static final int RECURSIVE_REMOTE_METADATA_RECORD_LIMIT = Math.max(0,
      Integer.getInteger("org.jetbrains.tfsIntegration.status.recursiveRemoteMetadataRecordLimit", 1000));
   private static final int STATUS_PROGRESS_CHECK_INTERVAL = Math.max(1,
      Integer.getInteger("org.jetbrains.tfsIntegration.status.progressCheckInterval", 512));
   private static final int LOCAL_CHANGES_THREAD_COUNT = Math.max(1,
      Math.min(6, Integer.getInteger("org.jetbrains.tfsIntegration.status.localChangesThreads", 6)));
   private static final int PARALLEL_LOCAL_STATUS_MIN_ITEMS = Math.max(1,
      Integer.getInteger("org.jetbrains.tfsIntegration.status.parallelLocalStatusMinItems", 1024));

   private static final Comparator FILE_PATH_COMPARATOR = new Comparator() {
      public int compare(Object left, Object right) {
         FilePath leftPath = (FilePath)left;
         FilePath rightPath = (FilePath)right;
         return localPathKey(leftPath == null ? null : leftPath.getPath()).compareTo(
            localPathKey(rightPath == null ? null : rightPath.getPath()));
      }
   };

   public static void visitByStatus(@NotNull WorkspaceInfo workspace, List roots, boolean recursive, @Nullable ProgressIndicator progress, @NotNull StatusVisitor statusVisitor, Object projectOrComponent) throws TfsException {
      visitByStatus(workspace, roots, recursive, progress, statusVisitor, projectOrComponent, TfIgnore.createContext());
   }

   public static void visitByStatus(@NotNull WorkspaceInfo workspace,
                                    List roots,
                                    boolean recursive,
                                    @Nullable ProgressIndicator progress,
                                    @NotNull StatusVisitor statusVisitor,
                                    Object projectOrComponent,
                                    @NotNull TfIgnore.Context tfIgnore) throws TfsException {
      if (workspace == null) {
         $$$reportNull$$$0(0);
      }

      if (statusVisitor == null) {
         $$$reportNull$$$0(1);
      }

      if (tfIgnore == null) {
         tfIgnore = TfIgnore.createContext();
      }

      if (!roots.isEmpty()) {
         if (!isVfsAccessSafe()) {
            return;
         }
         Project project = projectOrComponent instanceof Project ? (Project)projectOrComponent : null;
         if (tryVisitByVerifiedLocalState(workspace, roots, recursive, progress, statusVisitor, project, tfIgnore)) {
            return;
         }
         if (tryVisitByExactLocalState(workspace, roots, recursive, progress, statusVisitor, project, tfIgnore, "exact")) {
            return;
         }
         List itemSpecs = new ArrayList(roots.size());
         Iterator var7 = roots.iterator();

         while(var7.hasNext()) {
            if (!isVfsAccessSafe()) {
               return;
            }
            ItemPath root = (ItemPath)var7.next();
            VirtualFile file = getSafeVirtualFile(root.getLocalPath());
            RecursionType recursionType = !recursive || file != null && file.exists() && !file.isDirectory() ? RecursionType.None : RecursionType.Full;
            itemSpecs.add(VersionControlServer.createItemSpec(statusQueryPath(root), recursionType));
         }

         TFSProgressUtil.checkCanceled(progress);
         long remoteStatusStarted = TfvcHistoryDiagnostics.start();
         VersionControlServer.ExtendedItemsAndPendingChanges extendedItemsAndPendingChanges;
         try {
            extendedItemsAndPendingChanges = workspace.getServer().getVCS().getExtendedItemsAndPendingChanges(workspace.getName(), workspace.getOwnerName(), itemSpecs, ItemType.Any, projectOrComponent, TFSBundle.message("loading.changes"));
         } catch (ConnectionTimeoutException e) {
            if (tryVisitByExactLocalState(workspace, roots, recursive, progress, statusVisitor, project, tfIgnore, "timeout-exact")) {
               String timeoutFallbackMessage = "TFVC Local Changes remote status timed out; verified local-state fallback completed: recursive=" + recursive
                  + " roots=" + roots.size()
                  + " itemSpecs=" + itemSpecs.size()
                  + " reason=" + e.getMessage();
               TfvcHistoryDiagnostics.info(TFSVcs.LOG, timeoutFallbackMessage
                  + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(remoteStatusStarted));
               TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, remoteStatusStarted, timeoutFallbackMessage);
               return;
            }
            throw e;
         }
         String remoteStatusMessage = "TFVC Local Changes remote status completed: recursive=" + recursive
            + " roots=" + roots.size()
            + " itemSpecs=" + itemSpecs.size()
            + " pending=" + extendedItemsAndPendingChanges.pendingChanges.size()
            + " extended=" + extendedItemsAndPendingChanges.extendedItems.size();
         TfvcHistoryDiagnostics.info(TFSVcs.LOG, remoteStatusMessage
            + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(remoteStatusStarted));
         TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, remoteStatusStarted, remoteStatusMessage);
         Map pendingChanges = new HashMap(Math.max(16, extendedItemsAndPendingChanges.pendingChanges.size() * 4 / 3 + 1));
         Iterator var21 = extendedItemsAndPendingChanges.pendingChanges.iterator();

         while(var21.hasNext()) {
            PendingChange pendingChange = (PendingChange)var21.next();
            pendingChanges.put(pendingChange.getItemid(), pendingChange);
         }

	         Map extendedItems = new HashMap(Math.max(16, extendedItemsAndPendingChanges.extendedItems.size() * 4 / 3 + 1));
	         Iterator var24 = extendedItemsAndPendingChanges.extendedItems.iterator();

	         ExtendedItem extendedItem;
	         while(var24.hasNext()) {
	            extendedItem = (ExtendedItem)var24.next();
	            extendedItems.put(extendedItem.getItemid(), extendedItem);
	         }

         TFSProgressUtil.checkCanceled(progress);
         StatusMetadataIndex statusIndex = new StatusMetadataIndex(pendingChanges, extendedItems);
         LocalStateSnapshot localStateSnapshot = LocalStateSnapshot.create(project, workspace);
         RemoteStatusRefreshStats refreshStats = new RemoteStatusRefreshStats();
         List statusEvents = new ArrayList();
         long localStatusStarted = TfvcHistoryDiagnostics.start();
         try {
            var24 = roots.iterator();

            while(var24.hasNext()) {
               if (!isVfsAccessSafe()) {
                  return;
               }
            ItemPath root = (ItemPath)var24.next();
            if (tfIgnore.isIgnored(root.getLocalPath())) {
               localStateSnapshot.removeAdd(root.getLocalPath());
               localStateSnapshot.removeRemove(root.getLocalPath());
               localStateSnapshot.removeDelete(root.getLocalPath());
               continue;
            }
            Collection localItems = new HashSet();
            localItems.add(root.getLocalPath());
            boolean recursiveLocalItemsExist = false;
            if (recursive) {
               long localWalkStarted = TfvcHistoryDiagnostics.start();
               int beforeLocalWalk = localItems.size();
               VirtualFile rootFile = getSafeVirtualFile(root.getLocalPath());
               recursiveLocalItemsExist = isVirtualFileAccessible(rootFile) && rootFile.exists();
               addExistingFilesRecursivelyMaybeParallel(localItems, rootFile, progress, tfIgnore, project);
               String localWalkMessage = "TFVC Local Changes local VFS walk completed: root="
                  + TfvcHistoryDiagnostics.pathMarker(root.getLocalPath().getPath())
                  + " before=" + beforeLocalWalk
                  + " after=" + localItems.size();
               TfvcHistoryDiagnostics.info(TFSVcs.LOG, localWalkMessage
                  + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(localWalkStarted));
               TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, localWalkStarted, localWalkMessage);
            }

            boolean recordRemoteMetadata = shouldRecordRemoteMetadata(recursive, localItems.size(),
               extendedItemsAndPendingChanges.extendedItems.size());
            if (!recordRemoteMetadata) {
               refreshStats.metadataSkippedRoots++;
            }
            FilePath localItem;
            ExtendedItem localExtendedItem;
            PendingChange pendingChange;
            boolean localItemExists;
            int processedLocalItems = 0;
            for(Iterator var13 = localItems.iterator(); var13.hasNext();) {
                  if (++processedLocalItems % STATUS_PROGRESS_CHECK_INTERVAL == 0) {
                     TFSProgressUtil.checkCanceled(progress);
                  }
	               localItem = (FilePath)var13.next();
                  refreshStats.localItems++;
	               localExtendedItem = null;
	               pendingChange = statusIndex.findPendingChange(localItem);

	               if (pendingChange != null) {
	                  localExtendedItem = statusIndex.removeExtendedItemFor(pendingChange);
	               }

	               if (localExtendedItem == null) {
	                  localExtendedItem = statusIndex.removeExtendedItem(localItem);
               }
               if (localExtendedItem == null) {
                  localExtendedItem = statusIndex.removeExtendedItemByServerPath(
                     expectedServerPathForLocalItem(workspace, root, localItem));
               }

	               localItemExists = recursiveLocalItemsExist || TfsFileUtil.localItemExists(localItem);
               if (!localItemExists && localExtendedItem != null) {
                  localItem = VcsUtil.getFilePath(localItem.getPath(), localExtendedItem.getType() == ItemType.Folder);
               }
               ServerStatus serverStatus = determineServerStatus(pendingChange, localExtendedItem);
               RestTfvcPendingAddEntry localPendingAdd =
                   localStateSnapshot.findAdd(localItem);
               RestTfvcPendingRemoveEntry localPendingRemove =
                   localStateSnapshot.findRemove(localItem);
               RestTfvcPendingDeleteEntry localPendingDelete =
                   localStateSnapshot.findDelete(localItem);
               if (localPendingAdd != null && serverStatus == ServerStatus.Unversioned.INSTANCE) {
                  if (localItemExists) {
                     statusEvents.add(new StatusEvent(
                        localItem,
                        true,
                        new ServerStatus.LocalPendingAdd(
                         localPendingAdd.getServerPath(),
                         localPendingAdd.isDirectory())));
                  } else {
                     localStateSnapshot.removeAdd(localItem);
                  }
                  continue;
               }
               if (localPendingRemove != null && serverStatus != ServerStatus.Unversioned.INSTANCE) {
                  if (localItemExists) {
                     statusEvents.add(new StatusEvent(
                        localItem,
                        true,
                        new ServerStatus.LocalPendingRemove(
                         localPendingRemove.getServerPath(),
                         serverStatus.localVer,
                         serverStatus.itemId,
                         localPendingRemove.isDirectory())));
                  } else {
                     localStateSnapshot.removeRemove(localItem);
                  }
                  continue;
               }
               if (localPendingDelete != null) {
                  if (!localItemExists && (serverStatus != ServerStatus.Unversioned.INSTANCE || localExtendedItem != null || pendingChange != null)) {
                     int localVer = serverStatus.localVer > 0 ? serverStatus.localVer : localPendingDelete.getBaseVersion();
                     int itemId = serverStatus.itemId > 0 ? serverStatus.itemId : localPendingDelete.getItemId();
                     statusEvents.add(new StatusEvent(
                        localItem,
                        localItemExists,
                        new ServerStatus.LocalPendingDelete(
                         localPendingDelete.getServerPath(),
                         localVer,
                         itemId,
                         localPendingDelete.isDirectory())));
                  } else {
                     localStateSnapshot.removeDelete(localItem);
                  }
                  continue;
               }
               if (localPendingAdd != null) {
                  localStateSnapshot.removeAdd(localItem);
               }
               if (localPendingRemove != null) {
                  localStateSnapshot.removeRemove(localItem);
               }
               if (localPendingDelete != null) {
                  localStateSnapshot.removeDelete(localItem);
               }
               serverStatus = applyVerifiedLocalVersionIfKnown(
                  localStateSnapshot,
	                  localItem,
	                  pendingChange,
	                  localExtendedItem,
	                  serverStatus,
	                  !recursive);
               if (shouldTreatExactLocalWorkspaceDirtyFileAsLocalEdit(
                  workspace,
                  recursive,
                  localStateSnapshot,
                  localItem,
                  localItemExists,
                  localExtendedItem,
                  serverStatus)) {
                  serverStatus = determineServerStatus(null, locallyEditedItem(localExtendedItem, localItem));
               }
               if (recordRemoteMetadata
                  && recordVerifiedMetadataIfClean(localStateSnapshot, workspace, localItem, localItemExists, localExtendedItem, serverStatus)) {
                  refreshStats.recordedMetadata++;
               }
               if (shouldReplayStatusEvent(workspace, localItemExists, serverStatus)) {
                  statusEvents.add(new StatusEvent(localItem, localItemExists, serverStatus));
               }
            }

            TFSProgressUtil.checkCanceled(progress);
	         }

	         if (recursive) {
	            var24 = statusIndex.remainingExtendedItems().iterator();
               boolean recordRemainingMetadata = shouldRecordRemoteMetadata(true, 0,
                  extendedItemsAndPendingChanges.extendedItems.size());
               int processedRemainingItems = 0;

            while(var24.hasNext()) {
               PendingChange pendingChange;
               if (++processedRemainingItems % STATUS_PROGRESS_CHECK_INTERVAL == 0) {
                  TFSProgressUtil.checkCanceled(progress);
               }
               extendedItem = (ExtendedItem)var24.next();
               refreshStats.remainingItems++;
               pendingChange = (PendingChange)pendingChanges.get(extendedItem.getItemid());
               if (pendingChange == null && extendedItem.getLocal() == null) {
                  continue;
               }

               FilePath localPath = localPathForRemainingExtendedItem(workspace, pendingChange, extendedItem);
               if (localPath == null) {
                  continue;
               }
               boolean localItemExists = TfsFileUtil.localItemExists(localPath);
               ServerStatus serverStatus = determineServerStatus(pendingChange, extendedItem);
               RestTfvcPendingDeleteEntry localPendingDelete =
                  localStateSnapshot.findDelete(localPath);
               if (localPendingDelete != null) {
                  if (!localItemExists) {
                     int localVer = serverStatus.localVer > 0 ? serverStatus.localVer : localPendingDelete.getBaseVersion();
                     int itemId = serverStatus.itemId > 0 ? serverStatus.itemId : localPendingDelete.getItemId();
                     statusEvents.add(new StatusEvent(
                        localPath,
                        localItemExists,
                        new ServerStatus.LocalPendingDelete(
                        localPendingDelete.getServerPath(),
                        localVer,
                        itemId,
                        localPendingDelete.isDirectory())));
                  } else {
                     localStateSnapshot.removeDelete(localPath);
                  }
                  continue;
               }
               serverStatus = applyVerifiedLocalVersionIfKnown(
                  localStateSnapshot,
	                  localPath,
	                  pendingChange,
	                  extendedItem,
	                  serverStatus,
	                  !recursive);
               if (recordRemainingMetadata
                  && recordVerifiedMetadataIfClean(localStateSnapshot, workspace, localPath, localItemExists, extendedItem, serverStatus)) {
                  refreshStats.recordedMetadata++;
               }
               if (shouldReplayStatusEvent(workspace, localItemExists, serverStatus)) {
                  statusEvents.add(new StatusEvent(localPath, localItemExists, serverStatus));
               }
            }
         }
            replayStatusEvents(statusEvents, statusVisitor);
            String localStatusMessage = "TFVC Local Changes remote-status processing completed: recursive=" + recursive
               + " roots=" + roots.size()
               + " localItems=" + refreshStats.localItems
               + " remainingItems=" + refreshStats.remainingItems
               + " recordedMetadata=" + refreshStats.recordedMetadata
               + " metadataSkippedRoots=" + refreshStats.metadataSkippedRoots;
            TfvcHistoryDiagnostics.info(TFSVcs.LOG, localStatusMessage
               + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(localStatusStarted));
            TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, localStatusStarted, localStatusMessage);
         } finally {
            long flushStarted = TfvcHistoryDiagnostics.start();
            localStateSnapshot.flush();
            String flushMessage = "TFVC Local Changes local state flush completed";
            TfvcHistoryDiagnostics.info(TFSVcs.LOG, flushMessage
               + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(flushStarted));
            TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, flushStarted, flushMessage);
         }
      }
   }

   private static boolean tryVisitByVerifiedLocalState(@NotNull WorkspaceInfo workspace,
                                                       @NotNull List roots,
                                                       boolean recursive,
                                                       @Nullable ProgressIndicator progress,
                                                       @NotNull StatusVisitor statusVisitor,
                                                       @Nullable Project project,
                                                       @NotNull TfIgnore.Context tfIgnore) throws TfsException {
      if (!recursive || project == null || !workspace.isLocal()) {
         return false;
      }
      LocalStateSnapshot localStateSnapshot = LocalStateSnapshot.create(project, workspace);
      boolean hasBaseline = hasPersistedUpdateBaselineForAllRoots(project, workspace, roots)
         && localStateSnapshot.hasUpdateBaselineForAllRoots(workspace, roots);
      if (!hasBaseline) {
         return false;
      }

      return visitByVerifiedLocalState(workspace, roots, progress, statusVisitor, project, localStateSnapshot, "baseline");
   }

   private static boolean tryVisitByExactLocalState(@NotNull WorkspaceInfo workspace,
                                                    @NotNull List roots,
                                                    boolean recursive,
                                                    @Nullable ProgressIndicator progress,
                                                    @NotNull StatusVisitor statusVisitor,
                                                    @Nullable Project project,
                                                    @NotNull TfIgnore.Context tfIgnore,
                                                    @NotNull String mode) throws TfsException {
      if (recursive || project == null || !workspace.isLocal()) {
         return false;
      }
      LocalStateSnapshot localStateSnapshot = LocalStateSnapshot.create(project, workspace);
      if (!hasExactLocalStateForAllRoots(workspace, roots, localStateSnapshot, tfIgnore)) {
         return false;
      }
      return visitByVerifiedLocalState(workspace, roots, progress, statusVisitor, project, localStateSnapshot, mode);
   }

   private static boolean visitByVerifiedLocalState(@NotNull WorkspaceInfo workspace,
                                                    @NotNull List roots,
                                                    @Nullable ProgressIndicator progress,
                                                    @NotNull StatusVisitor statusVisitor,
                                                    @NotNull Project project,
                                                    @NotNull LocalStateSnapshot localStateSnapshot,
                                                    @NotNull String mode) throws TfsException {
      long started = TfvcHistoryDiagnostics.start();
      LocalVerifiedRefreshStats stats = new LocalVerifiedRefreshStats();
      try {
         Iterator iterator = roots.iterator();
         while(iterator.hasNext()) {
            TFSProgressUtil.checkCanceled(progress);
            if (!isVfsAccessSafe()) {
               return true;
            }
	            VerifiedRootResult rootResult = collectRootByVerifiedLocalState(
	               workspace,
	               (ItemPath)iterator.next(),
	               progress,
	               localStateSnapshot,
	               project,
	               "exact".equals(mode));
            applyVerifiedRootResult(rootResult, localStateSnapshot, stats, statusVisitor);
         }
         String message = "TFVC Local Changes verified-state refresh completed: mode="
            + mode
            + " roots=" + roots.size()
            + " scanned=" + stats.scanned
            + " verifiedClean=" + stats.verifiedClean
            + " modified=" + stats.modified
            + " unversioned=" + stats.unversioned
            + " locallyDeleted=" + stats.locallyDeleted
            + " pending=" + stats.pending;
         TfvcHistoryDiagnostics.info(TFSVcs.LOG, message
            + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
         TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, started, message);
         return true;
      } finally {
         localStateSnapshot.flush();
      }
   }

   private static boolean hasExactLocalStateForAllRoots(@NotNull WorkspaceInfo workspace,
                                                        @NotNull List roots,
                                                        @NotNull LocalStateSnapshot localStateSnapshot,
                                                        @NotNull TfIgnore.Context tfIgnore) {
      if (roots.isEmpty()) {
         return false;
      }
      Iterator iterator = roots.iterator();
      while(iterator.hasNext()) {
         Object value = iterator.next();
         if (!(value instanceof ItemPath)) {
            return false;
         }
         ItemPath root = (ItemPath)value;
         FilePath localPath = root.getLocalPath();
         if (localPath == null || localPath.isDirectory() || tfIgnore.isIgnored(localPath)) {
            return false;
         }
         if (localStateSnapshot.findAdd(localPath) != null
            || localStateSnapshot.findRemove(localPath) != null
            || localStateSnapshot.findDelete(localPath) != null) {
            continue;
         }
         String expectedServerPath = expectedServerPathForLocalItem(workspace, root, localPath);
         if (localStateSnapshot.findVerified(localPath, expectedServerPath) == null) {
            return false;
         }
      }
      return true;
   }

   private static boolean hasPersistedUpdateBaselineForAllRoots(@NotNull Project project,
                                                                @NotNull WorkspaceInfo workspace,
                                                                @NotNull List roots) {
      TFSProjectConfiguration configuration = TFSProjectConfiguration.getInstance(project);
      TFSProjectConfiguration.ConfigurationBean state = configuration == null ? null : configuration.getState();
      String serverUri = workspace.getServer() == null ? null : workspace.getServer().getUri().toString();
      return UpdateBaselineIndex.create(state, serverUri, workspace).hasBaselineForAllRoots(workspace, roots);
   }

   private static VerifiedRootResult collectRootByVerifiedLocalState(@NotNull WorkspaceInfo workspace,
	                                                                     @NotNull ItemPath root,
	                                                                     @Nullable ProgressIndicator progress,
	                                                                     @NotNull LocalStateSnapshot localStateSnapshot,
	                                                                     @NotNull Project project,
	                                                                     boolean exactDirtyRefresh) throws TfsException {
      VerifiedRootResult result = new VerifiedRootResult();
      TfIgnore.Context tfIgnore = TfIgnore.createContext();
      FilePath rootLocalPath = root.getLocalPath();
      if (rootLocalPath == null || tfIgnore.isIgnored(rootLocalPath)) {
         return result;
      }

      Collection localItems = new HashSet();
      VirtualFile rootFile = getSafeVirtualFile(rootLocalPath);
      if (rootFile != null && rootFile.exists() && !rootFile.isDirectory()) {
         localItems.add(rootLocalPath);
      } else {
         localItems.add(rootLocalPath);
         addExistingFilesRecursivelyMaybeParallel(localItems, rootFile, progress, tfIgnore, project);
      }

	      List sortedLocalItems = sortedFilePaths(localItems);
	      VerifiedClassificationResult classification = classifyVerifiedLocalItemsMaybeParallel(
	         workspace, root, sortedLocalItems, progress, localStateSnapshot, project, exactDirtyRefresh);
      result.add(classification);
      HashSet seenLocalKeys = classification.seenLocalKeys;

      Iterator markerIterator = localStateSnapshot.verifiedEntriesUnder(rootLocalPath).iterator();
      while(markerIterator.hasNext()) {
         TFSProgressUtil.checkCanceled(progress);
         RestTfvcVerifiedLocalVersionEntry marker = (RestTfvcVerifiedLocalVersionEntry)markerIterator.next();
         if (marker == null || seenLocalKeys.contains(localPathKey(marker.getLocalPath()))) {
            continue;
         }
         FilePath localPath = VcsUtil.getFilePath(marker.getLocalPath(), false);
         if (localPath != null && !TfsFileUtil.localItemExists(localPath)) {
            result.stats.locallyDeleted++;
            boolean deletedExists = false;
            result.events.add(new StatusEvent(
               localPath,
               deletedExists,
               determineServerStatus(null, verifiedLocalVersionItem(marker, localPath, null))));
         }
      }

      Iterator pendingDeleteIterator = localStateSnapshot.pendingDeletesUnder(rootLocalPath).iterator();
      while(pendingDeleteIterator.hasNext()) {
         TFSProgressUtil.checkCanceled(progress);
         RestTfvcPendingDeleteEntry pendingDelete = (RestTfvcPendingDeleteEntry)pendingDeleteIterator.next();
         if (pendingDelete == null || seenLocalKeys.contains(localPathKey(pendingDelete.getLocalPath()))) {
            continue;
         }
         FilePath localPath = VcsUtil.getFilePath(pendingDelete.getLocalPath(), pendingDelete.isDirectory());
         if (localPath == null) {
            continue;
         }
         if (!TfsFileUtil.localItemExists(localPath)) {
            result.stats.pending++;
            result.events.add(new StatusEvent(
               localPath,
               false,
               new ServerStatus.LocalPendingDelete(
               pendingDelete.getServerPath(),
               pendingDelete.getBaseVersion(),
               pendingDelete.getItemId(),
               pendingDelete.isDirectory())));
         } else {
            result.delta.removeDelete(localPath);
         }
      }
      return result;
   }

   private static void applyVerifiedRootResult(@NotNull VerifiedRootResult result,
                                               @NotNull LocalStateSnapshot localStateSnapshot,
                                               @NotNull LocalVerifiedRefreshStats stats,
                                               @NotNull StatusVisitor statusVisitor) throws TfsException {
      result.delta.apply(localStateSnapshot);
      stats.add(result.stats);
      replayStatusEvents(result.events, statusVisitor);
   }

   private static VerifiedClassificationResult classifyVerifiedLocalItemsMaybeParallel(@NotNull final WorkspaceInfo workspace,
                                                                                       @NotNull final ItemPath root,
	                                                                                       @NotNull final List localItems,
	                                                                                       @Nullable final ProgressIndicator progress,
	                                                                                       @NotNull LocalStateSnapshot localStateSnapshot,
	                                                                                       @NotNull final Project project,
	                                                                                       final boolean exactDirtyRefresh) throws TfsException {
      int workerCount = localChangesWorkerCount(localItems.size());
	      if (workerCount <= 1 || localItems.size() < PARALLEL_LOCAL_STATUS_MIN_ITEMS) {
	         return classifyVerifiedLocalItems(workspace, root, localItems, 0, localItems.size(), progress,
	            localStateSnapshot, TfIgnore.createContext(), 0, exactDirtyRefresh);
      }

      long started = TfvcHistoryDiagnostics.start();
      ExecutorService executor = newLocalChangesExecutor(workerCount);
      ExecutorCompletionService completionService = new ExecutorCompletionService(executor);
      List futures = new ArrayList(workerCount);
      List workerResults = new ArrayList(workerCount);
      for (int i = 0; i < workerCount; i++) {
         workerResults.add(null);
      }
      int chunkSize = Math.max(1, (localItems.size() + workerCount - 1) / workerCount);
      try {
         for (int workerOrder = 0; workerOrder < workerCount; workerOrder++) {
            TFSProgressUtil.checkCanceled(progress);
            final int order = workerOrder;
            final int from = workerOrder * chunkSize;
            final int to = Math.min(localItems.size(), from + chunkSize);
            if (from >= to) {
               break;
            }
            futures.add(completionService.submit(new Callable() {
               public Object call() throws Exception {
                  TFSProgressUtil.checkCanceled(progress);
	                  LocalStateSnapshot workerSnapshot = LocalStateSnapshot.create(project, workspace);
	                  TfIgnore.Context workerTfIgnore = TfIgnore.createContext();
	                  return classifyVerifiedLocalItems(workspace, root, localItems, from, to, progress,
	                     workerSnapshot, workerTfIgnore, order, exactDirtyRefresh);
               }
            }));
         }

         for (int completed = 0; completed < futures.size(); completed++) {
            TFSProgressUtil.checkCanceled(progress);
            Future future = completionService.take();
            VerifiedClassificationResult workerResult = (VerifiedClassificationResult)future.get();
            workerResults.set(workerResult.order, workerResult);
         }
      } catch (ProcessCanceledException e) {
         cancelLocalChanges(futures);
         throw e;
      } catch (InterruptedException e) {
         cancelLocalChanges(futures);
         Thread.currentThread().interrupt();
         throw new ProcessCanceledException(e);
      } catch (ExecutionException e) {
         cancelLocalChanges(futures);
         throwLocalChangesFailure(e.getCause());
      } finally {
         executor.shutdownNow();
      }

      VerifiedClassificationResult result = new VerifiedClassificationResult(0);
      Iterator iterator = workerResults.iterator();
      while (iterator.hasNext()) {
         VerifiedClassificationResult workerResult = (VerifiedClassificationResult)iterator.next();
         if (workerResult != null) {
            result.add(workerResult);
            result.seenLocalKeys.addAll(workerResult.seenLocalKeys);
         }
      }
      String message = "TFVC Local Changes parallel verified-state classification completed: items="
         + localItems.size()
         + " workers=" + workerCount
         + " events=" + result.events.size();
      TfvcHistoryDiagnostics.info(TFSVcs.LOG, message
         + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
      TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, started, message);
      return result;
   }

   private static VerifiedClassificationResult classifyVerifiedLocalItems(@NotNull WorkspaceInfo workspace,
                                                                          @NotNull ItemPath root,
                                                                          @NotNull List localItems,
                                                                          int from,
                                                                          int to,
	                                                                          @Nullable ProgressIndicator progress,
	                                                                          @NotNull LocalStateSnapshot localStateSnapshot,
	                                                                          @NotNull TfIgnore.Context tfIgnore,
	                                                                          int order,
	                                                                          boolean exactDirtyRefresh) {
      VerifiedClassificationResult result = new VerifiedClassificationResult(order);
      int processedLocalItems = 0;
      for (int i = from; i < to; i++) {
         if (++processedLocalItems % STATUS_PROGRESS_CHECK_INTERVAL == 0) {
            TFSProgressUtil.checkCanceled(progress);
         }
         FilePath localPath = (FilePath)localItems.get(i);
         if (localPath == null || tfIgnore.isIgnored(localPath)) {
            continue;
         }
         result.seenLocalKeys.add(localPathKey(localPath.getPath()));
         boolean localItemExists = TfsFileUtil.localItemExists(localPath);
         RestTfvcPendingAddEntry localPendingAdd = localStateSnapshot.findAdd(localPath);
         RestTfvcPendingRemoveEntry localPendingRemove = localStateSnapshot.findRemove(localPath);
         RestTfvcPendingDeleteEntry localPendingDelete = localStateSnapshot.findDelete(localPath);
         if (localPendingAdd != null) {
            if (localItemExists) {
               result.stats.pending++;
               result.events.add(new StatusEvent(
                  localPath,
                  true,
                  new ServerStatus.LocalPendingAdd(
                     localPendingAdd.getServerPath(),
                     localPendingAdd.isDirectory())));
            } else {
               result.delta.removeAdd(localPath);
            }
            continue;
         }

         String expectedServerPath = expectedServerPathForLocalItem(workspace, root, localPath);
         RestTfvcVerifiedLocalVersionEntry marker = localStateSnapshot.findVerified(localPath, expectedServerPath);
         if (localPendingRemove != null) {
            if (localItemExists) {
               result.stats.pending++;
               int localVer = marker == null ? Integer.MIN_VALUE : marker.getLocalVersion();
               int itemId = marker == null ? Integer.MIN_VALUE : marker.getItemId();
               result.events.add(new StatusEvent(
                  localPath,
                  true,
                  new ServerStatus.LocalPendingRemove(
                     localPendingRemove.getServerPath(),
                     localVer,
                     itemId,
                     localPendingRemove.isDirectory())));
            } else {
               result.delta.removeRemove(localPath);
            }
            continue;
         }
         if (localPendingDelete != null) {
            if (!localItemExists) {
               result.stats.pending++;
               boolean deletedExists = false;
               result.events.add(new StatusEvent(
                  localPath,
                  deletedExists,
                  new ServerStatus.LocalPendingDelete(
                     localPendingDelete.getServerPath(),
                     localPendingDelete.getBaseVersion(),
                     localPendingDelete.getItemId(),
                     localPendingDelete.isDirectory())));
            } else {
               result.delta.removeDelete(localPath);
            }
            continue;
         }

         if (localPath.isDirectory()) {
            continue;
         }
         result.stats.scanned++;
         if (marker == null) {
            if (localItemExists) {
               result.stats.unversioned++;
               result.events.add(new StatusEvent(localPath, true, ServerStatus.Unversioned.INSTANCE));
            }
            continue;
         }
	         if (localStateSnapshot.isVerifiedContentCurrent(marker, localPath, exactDirtyRefresh)) {
            result.stats.verifiedClean++;
            continue;
         }
         result.stats.modified++;
         result.events.add(new StatusEvent(
            localPath,
            localItemExists,
            determineServerStatus(null, locallyEditedItem(marker, localPath))));
      }
      return result;
   }

   @Nullable
   private static String expectedServerPathForLocalItem(@NotNull WorkspaceInfo workspace,
                                                       @NotNull ItemPath root,
                                                       @NotNull FilePath localPath) {
      try {
         String combined = VersionControlPath.getCombinedServerPath(root.getLocalPath(), root.getServerPath(), localPath);
         if (isServerPath(combined)) {
            return combined;
         }
      } catch (RuntimeException ignored) {
      }
      return cachedServerPathForLocalItem(workspace, localPath);
   }

   @NotNull
   private static ExtendedItem locallyEditedItem(@NotNull RestTfvcVerifiedLocalVersionEntry marker,
                                                 @NotNull FilePath localPath) {
      return locallyEditedItem(marker, localPath, null);
   }

   @NotNull
   private static ExtendedItem locallyEditedItem(@NotNull RestTfvcVerifiedLocalVersionEntry marker,
                                                @NotNull FilePath localPath,
                                                @Nullable ExtendedItem currentItem) {
      ExtendedItem item = verifiedLocalVersionItem(marker, localPath, currentItem);
      item.setChg(editChange());
      return item;
   }

   @NotNull
   private static ExtendedItem locallyEditedItem(@NotNull ExtendedItem source,
                                                @NotNull FilePath localPath) {
      ExtendedItem item = new ExtendedItem();
      item.setItemid(source.getItemid());
      item.setLver(source.getLver());
      item.setLatest(source.getLatest());
      item.setType(source.getType());
      item.setEnc(source.getEnc());
      item.setLocal(source.getLocal() != null ? source.getLocal() : VersionControlPath.toTfsRepresentation(localPath));
      item.setSitem(source.getSitem());
      item.setTitem(source.getTitem());
      item.setChg(editChange());
      return item;
   }

   private static boolean shouldTreatExactLocalWorkspaceDirtyFileAsLocalEdit(@NotNull WorkspaceInfo workspace,
                                                                              boolean recursive,
                                                                              @NotNull LocalStateSnapshot localStateSnapshot,
                                                                              @NotNull FilePath localPath,
                                                                              boolean localItemExists,
                                                                              @Nullable ExtendedItem item,
                                                                              @NotNull ServerStatus serverStatus) {
      if (!workspace.isLocal()
         || recursive
         || !localItemExists
         || localPath.isDirectory()
         || item == null
         || serverStatus.isDirectory
         || !(serverStatus instanceof ServerStatus.UpToDate || serverStatus instanceof ServerStatus.OutOfDate)) {
         return false;
      }
      String expectedServerPath = serverPath(null, item);
      return localStateSnapshot.findVerified(localPath, expectedServerPath) == null;
   }

   private static ChangeType editChange() {
      ChangeType changeType = new ChangeType();
      changeType.setChangeType_type0(new ChangeType_type0[] {ChangeType_type0.Edit});
      return changeType;
   }

   private static final class LocalVerifiedRefreshStats {
      private int scanned;
      private int verifiedClean;
      private int modified;
      private int unversioned;
      private int locallyDeleted;
      private int pending;

      private void add(@NotNull LocalVerifiedRefreshStats other) {
         this.scanned += other.scanned;
         this.verifiedClean += other.verifiedClean;
         this.modified += other.modified;
         this.unversioned += other.unversioned;
         this.locallyDeleted += other.locallyDeleted;
         this.pending += other.pending;
      }
   }

   private static final class StatusEvent {
      @NotNull
      private final FilePath localPath;
      private final boolean localItemExists;
      @NotNull
      private final ServerStatus serverStatus;

      private StatusEvent(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus) {
         this.localPath = localPath;
         this.localItemExists = localItemExists;
         this.serverStatus = serverStatus;
      }

      private void replay(@NotNull StatusVisitor statusVisitor) throws TfsException {
         this.serverStatus.visitBy(this.localPath, this.localItemExists, statusVisitor);
      }
   }

   private static final class LocalStateDelta {
      private final List removeAdds = new ArrayList();
      private final List removeRemoves = new ArrayList();
      private final List removeDeletes = new ArrayList();

      private void removeAdd(@NotNull FilePath localPath) {
         this.removeAdds.add(localPath);
      }

      private void removeRemove(@NotNull FilePath localPath) {
         this.removeRemoves.add(localPath);
      }

      private void removeDelete(@NotNull FilePath localPath) {
         this.removeDeletes.add(localPath);
      }

      private void add(@NotNull LocalStateDelta other) {
         this.removeAdds.addAll(other.removeAdds);
         this.removeRemoves.addAll(other.removeRemoves);
         this.removeDeletes.addAll(other.removeDeletes);
      }

      private void apply(@NotNull LocalStateSnapshot snapshot) {
         Iterator iterator = this.removeAdds.iterator();
         while (iterator.hasNext()) {
            snapshot.removeAdd((FilePath)iterator.next());
         }
         iterator = this.removeRemoves.iterator();
         while (iterator.hasNext()) {
            snapshot.removeRemove((FilePath)iterator.next());
         }
         iterator = this.removeDeletes.iterator();
         while (iterator.hasNext()) {
            snapshot.removeDelete((FilePath)iterator.next());
         }
      }
   }

   private static class VerifiedRootResult {
      protected final List events = new ArrayList();
      protected final LocalStateDelta delta = new LocalStateDelta();
      protected final LocalVerifiedRefreshStats stats = new LocalVerifiedRefreshStats();

      protected void add(@NotNull VerifiedRootResult other) {
         this.events.addAll(other.events);
         this.delta.add(other.delta);
         this.stats.add(other.stats);
      }
   }

   private static final class VerifiedClassificationResult extends VerifiedRootResult {
      private final int order;
      private final HashSet seenLocalKeys = new HashSet();

      private VerifiedClassificationResult(int order) {
         this.order = order;
      }
   }

   private static final class LocalFilesScan {
      private final int order;
      private final Collection localItems;

      private LocalFilesScan(int order, @NotNull Collection localItems) {
         this.order = order;
         this.localItems = localItems;
      }
   }

   private static final class LocalStateSnapshot {
      private final LocalPendingIndex pendingIndex;
      private final VerifiedLocalVersionIndex verifiedIndex;
      private final UpdateBaselineIndex updateBaselineIndex;
      private final UnsavedDocumentIndex unsavedDocumentIndex;

      private LocalStateSnapshot(@NotNull LocalPendingIndex pendingIndex,
                                 @NotNull VerifiedLocalVersionIndex verifiedIndex,
                                 @NotNull UpdateBaselineIndex updateBaselineIndex,
                                 @NotNull UnsavedDocumentIndex unsavedDocumentIndex) {
         this.pendingIndex = pendingIndex;
         this.verifiedIndex = verifiedIndex;
         this.updateBaselineIndex = updateBaselineIndex;
         this.unsavedDocumentIndex = unsavedDocumentIndex;
      }

      private static LocalStateSnapshot create(@Nullable Project project, @NotNull WorkspaceInfo workspace) {
         TFSProjectConfiguration configuration = project == null ? null : TFSProjectConfiguration.getInstance(project);
         TFSProjectConfiguration.ConfigurationBean state = configuration == null ? null : configuration.getState();
         String serverUri = workspace.getServer() == null ? null : workspace.getServer().getUri().toString();
         return new LocalStateSnapshot(
            LocalPendingIndex.create(state, serverUri, workspace),
            VerifiedLocalVersionIndex.create(state, serverUri, workspace),
            UpdateBaselineIndex.create(state, serverUri, workspace),
            UnsavedDocumentIndex.create());
      }

      @Nullable
      private RestTfvcPendingAddEntry findAdd(@NotNull FilePath localPath) {
         return this.pendingIndex.findAdd(localPath);
      }

      @Nullable
      private RestTfvcPendingRemoveEntry findRemove(@NotNull FilePath localPath) {
         return this.pendingIndex.findRemove(localPath);
      }

      @Nullable
      private RestTfvcPendingDeleteEntry findDelete(@NotNull FilePath localPath) {
         return this.pendingIndex.findDelete(localPath);
      }

      private void removeAdd(@NotNull FilePath localPath) {
         this.pendingIndex.removeAdd(localPath);
      }

      private void removeRemove(@NotNull FilePath localPath) {
         this.pendingIndex.removeRemove(localPath);
      }

      private void removeDelete(@NotNull FilePath localPath) {
         this.pendingIndex.removeDelete(localPath);
      }

      @Nullable
      private RestTfvcVerifiedLocalVersionEntry findVerifiedValid(@NotNull FilePath localPath,
                                                                 @Nullable String expectedServerPath) {
         return this.verifiedIndex.findValid(localPath, expectedServerPath);
      }

      @Nullable
      private RestTfvcVerifiedLocalVersionEntry findVerified(@NotNull FilePath localPath,
                                                            @Nullable String expectedServerPath) {
         return this.verifiedIndex.find(localPath, expectedServerPath);
      }

	      private boolean isVerifiedContentCurrent(@NotNull RestTfvcVerifiedLocalVersionEntry marker,
	                                               @NotNull FilePath localPath,
	                                               boolean exactDirtyRefresh) {
	         if (this.unsavedDocumentIndex.contains(localPath)) {
	            return false;
	         }
	         return this.verifiedIndex.matchesCurrentLocalContent(marker, localPath, exactDirtyRefresh);
      }

      @NotNull
      private List<RestTfvcVerifiedLocalVersionEntry> verifiedEntriesUnder(@NotNull FilePath root) {
         return this.verifiedIndex.entriesUnder(root);
      }

      @NotNull
      private List<RestTfvcPendingDeleteEntry> pendingDeletesUnder(@NotNull FilePath root) {
         return this.pendingIndex.deletesUnder(root);
      }

      private boolean hasUpdateBaselineForAllRoots(@NotNull WorkspaceInfo workspace, @NotNull List roots) {
         return this.updateBaselineIndex.hasBaselineForAllRoots(workspace, roots);
      }

      private boolean recordVerifiedMetadata(@NotNull WorkspaceInfo workspace,
                                          @NotNull FilePath localPath,
                                          @NotNull String serverPath,
                                          int itemId,
                                          int localVersion,
                                          int encoding) {
         return this.verifiedIndex.recordMetadata(workspace, localPath, serverPath, itemId, localVersion, encoding);
      }

      private void flush() {
         this.pendingIndex.flush();
         this.verifiedIndex.flush();
      }
   }

   private static final class UnsavedDocumentIndex {
      private final HashSet localPathKeys = new HashSet();

      @NotNull
      private static UnsavedDocumentIndex create() {
         UnsavedDocumentIndex result = new UnsavedDocumentIndex();
         FileDocumentManager documentManager = FileDocumentManager.getInstance();
         if (documentManager == null) {
            return result;
         }
         Document[] unsavedDocuments;
         try {
            unsavedDocuments = documentManager.getUnsavedDocuments();
         } catch (RuntimeException e) {
            return result;
         }
         for (int i = 0; i < unsavedDocuments.length; i++) {
            Document document = unsavedDocuments[i];
            if (document == null) {
               continue;
            }
            VirtualFile file;
            try {
               file = documentManager.getFile(document);
            } catch (RuntimeException e) {
               continue;
            }
            if (file != null && file.isValid() && !file.isDirectory()) {
               result.localPathKeys.add(localPathKey(file.getPath()));
            }
         }
         return result;
      }

      private boolean contains(@NotNull FilePath localPath) {
         return localPathKeys.contains(localPathKey(localPath.getPath()));
      }
   }

   private static final class LocalPendingIndex {
      @Nullable
      private final TFSProjectConfiguration.ConfigurationBean state;
      private final List<RestTfvcPendingAddEntry> addEntries;
      private final List<RestTfvcPendingRemoveEntry> removeEntries;
      private final List<RestTfvcPendingDeleteEntry> deleteEntries;
      private final Map<String, RestTfvcPendingAddEntry> adds = new HashMap<String, RestTfvcPendingAddEntry>();
      private final Map<String, RestTfvcPendingRemoveEntry> removes = new HashMap<String, RestTfvcPendingRemoveEntry>();
      private final Map<String, RestTfvcPendingDeleteEntry> deletes = new HashMap<String, RestTfvcPendingDeleteEntry>();
      private final List<RestTfvcPendingAddEntry> removedAdds = new ArrayList<RestTfvcPendingAddEntry>();
      private final List<RestTfvcPendingRemoveEntry> removedRemoves = new ArrayList<RestTfvcPendingRemoveEntry>();
      private final List<RestTfvcPendingDeleteEntry> removedDeletes = new ArrayList<RestTfvcPendingDeleteEntry>();

      private LocalPendingIndex(@Nullable TFSProjectConfiguration.ConfigurationBean state,
                                @NotNull List<RestTfvcPendingAddEntry> addEntries,
                                @NotNull List<RestTfvcPendingRemoveEntry> removeEntries,
                                @NotNull List<RestTfvcPendingDeleteEntry> deleteEntries) {
         this.state = state;
         this.addEntries = addEntries;
         this.removeEntries = removeEntries;
         this.deleteEntries = deleteEntries;
      }

      private static LocalPendingIndex create(@Nullable TFSProjectConfiguration.ConfigurationBean state,
                                              @Nullable String serverUri,
                                              @NotNull WorkspaceInfo workspace) {
         LocalPendingIndex index = new LocalPendingIndex(
            state,
            state == null ? new ArrayList<RestTfvcPendingAddEntry>() : RestTfvcPendingAddStore.load(state),
            state == null ? new ArrayList<RestTfvcPendingRemoveEntry>() : RestTfvcPendingRemoveStore.load(state),
            state == null ? new ArrayList<RestTfvcPendingDeleteEntry>() : RestTfvcPendingDeleteStore.load(state));
         if (state == null || serverUri == null) {
            return index;
         }
         for (RestTfvcPendingAddEntry entry : index.addEntries) {
            if (matchesWorkspace(entry.getServerUri(), entry.getWorkspaceName(), entry.getWorkspaceOwner(), serverUri, workspace)) {
               index.adds.put(localPathKey(entry.getLocalPath()), entry);
            }
         }
         for (RestTfvcPendingRemoveEntry entry : index.removeEntries) {
            if (matchesWorkspace(entry.getServerUri(), entry.getWorkspaceName(), entry.getWorkspaceOwner(), serverUri, workspace)) {
               index.removes.put(localPathKey(entry.getLocalPath()), entry);
            }
         }
         for (RestTfvcPendingDeleteEntry entry : index.deleteEntries) {
            if (matchesWorkspace(entry.getServerUri(), entry.getWorkspaceName(), entry.getWorkspaceOwner(), serverUri, workspace)) {
               index.deletes.put(localPathKey(entry.getLocalPath()), entry);
            }
         }
         return index;
      }

      @Nullable
      private RestTfvcPendingAddEntry findAdd(@NotNull FilePath localPath) {
         return adds.get(localPathKey(localPath.getPath()));
      }

      @Nullable
      private RestTfvcPendingRemoveEntry findRemove(@NotNull FilePath localPath) {
         return removes.get(localPathKey(localPath.getPath()));
      }

      @Nullable
      private RestTfvcPendingDeleteEntry findDelete(@NotNull FilePath localPath) {
         return deletes.get(localPathKey(localPath.getPath()));
      }

      @NotNull
      private List<RestTfvcPendingDeleteEntry> deletesUnder(@NotNull FilePath root) {
         List<RestTfvcPendingDeleteEntry> result = new ArrayList<RestTfvcPendingDeleteEntry>();
         for (RestTfvcPendingDeleteEntry entry : deletes.values()) {
            if (entry != null && isLocalUnderOrEqual(entry.getLocalPath(), root.getPath())) {
               result.add(entry);
            }
         }
         return result;
      }

      private void removeAdd(@NotNull FilePath localPath) {
         RestTfvcPendingAddEntry removed = adds.remove(localPathKey(localPath.getPath()));
         if (removed != null) {
            removedAdds.addAll(removeMatchingAdd(localPath, removed));
         }
      }

      private void removeRemove(@NotNull FilePath localPath) {
         RestTfvcPendingRemoveEntry removed = removes.remove(localPathKey(localPath.getPath()));
         if (removed != null) {
            removedRemoves.addAll(removeMatchingRemove(localPath, removed));
         }
      }

      private void removeDelete(@NotNull FilePath localPath) {
         RestTfvcPendingDeleteEntry removed = deletes.remove(localPathKey(localPath.getPath()));
         if (removed != null) {
            removedDeletes.addAll(removeMatchingDelete(localPath, removed));
         }
      }

      private List<RestTfvcPendingAddEntry> removeMatchingAdd(@NotNull FilePath localPath,
                                                              @NotNull RestTfvcPendingAddEntry removedEntry) {
         List<RestTfvcPendingAddEntry> removed = new ArrayList<RestTfvcPendingAddEntry>();
         for (Iterator<RestTfvcPendingAddEntry> iterator = addEntries.iterator(); iterator.hasNext();) {
            RestTfvcPendingAddEntry entry = iterator.next();
            if (samePendingAddEntry(entry, removedEntry) && FileUtil.pathsEqual(entry.getLocalPath(), localPath.getPath())) {
               iterator.remove();
               removed.add(entry);
            }
         }
         return removed;
      }

      private List<RestTfvcPendingRemoveEntry> removeMatchingRemove(@NotNull FilePath localPath,
                                                                    @NotNull RestTfvcPendingRemoveEntry removedEntry) {
         List<RestTfvcPendingRemoveEntry> removed = new ArrayList<RestTfvcPendingRemoveEntry>();
         for (Iterator<RestTfvcPendingRemoveEntry> iterator = removeEntries.iterator(); iterator.hasNext();) {
            RestTfvcPendingRemoveEntry entry = iterator.next();
            if (samePendingRemoveEntry(entry, removedEntry) && FileUtil.pathsEqual(entry.getLocalPath(), localPath.getPath())) {
               iterator.remove();
               removed.add(entry);
            }
         }
         return removed;
      }

      private List<RestTfvcPendingDeleteEntry> removeMatchingDelete(@NotNull FilePath localPath,
                                                                    @NotNull RestTfvcPendingDeleteEntry removedEntry) {
         List<RestTfvcPendingDeleteEntry> removed = new ArrayList<RestTfvcPendingDeleteEntry>();
         for (Iterator<RestTfvcPendingDeleteEntry> iterator = deleteEntries.iterator(); iterator.hasNext();) {
            RestTfvcPendingDeleteEntry entry = iterator.next();
            if (samePendingDeleteEntry(entry, removedEntry) && FileUtil.pathsEqual(entry.getLocalPath(), localPath.getPath())) {
               iterator.remove();
               removed.add(entry);
            }
         }
         return removed;
      }

      private void flush() {
         if (state == null) {
            return;
         }
         if (!removedAdds.isEmpty()) {
            List<RestTfvcPendingAddEntry> currentAdds = RestTfvcPendingAddStore.load(state);
            if (removeExactAdds(currentAdds, removedAdds) > 0) {
               RestTfvcPendingAddStore.save(state, currentAdds);
            }
         }
         if (!removedRemoves.isEmpty()) {
            List<RestTfvcPendingRemoveEntry> currentRemoves = RestTfvcPendingRemoveStore.load(state);
            if (removeExactRemoves(currentRemoves, removedRemoves) > 0) {
               RestTfvcPendingRemoveStore.save(state, currentRemoves);
            }
         }
         if (!removedDeletes.isEmpty()) {
            List<RestTfvcPendingDeleteEntry> currentDeletes = RestTfvcPendingDeleteStore.load(state);
            if (removeExactDeletes(currentDeletes, removedDeletes) > 0) {
               RestTfvcPendingDeleteStore.save(state, currentDeletes);
            }
         }
      }

      private static int removeExactAdds(@NotNull List<RestTfvcPendingAddEntry> current,
                                         @NotNull List<RestTfvcPendingAddEntry> staleEntries) {
         int removed = 0;
         for (Iterator<RestTfvcPendingAddEntry> iterator = current.iterator(); iterator.hasNext();) {
            RestTfvcPendingAddEntry entry = iterator.next();
            if (containsExactAdd(staleEntries, entry)) {
               iterator.remove();
               removed++;
            }
         }
         return removed;
      }

      private static int removeExactRemoves(@NotNull List<RestTfvcPendingRemoveEntry> current,
                                            @NotNull List<RestTfvcPendingRemoveEntry> staleEntries) {
         int removed = 0;
         for (Iterator<RestTfvcPendingRemoveEntry> iterator = current.iterator(); iterator.hasNext();) {
            RestTfvcPendingRemoveEntry entry = iterator.next();
            if (containsExactRemove(staleEntries, entry)) {
               iterator.remove();
               removed++;
            }
         }
         return removed;
      }

      private static int removeExactDeletes(@NotNull List<RestTfvcPendingDeleteEntry> current,
                                            @NotNull List<RestTfvcPendingDeleteEntry> staleEntries) {
         int removed = 0;
         for (Iterator<RestTfvcPendingDeleteEntry> iterator = current.iterator(); iterator.hasNext();) {
            RestTfvcPendingDeleteEntry entry = iterator.next();
            if (containsExactDelete(staleEntries, entry)) {
               iterator.remove();
               removed++;
            }
         }
         return removed;
      }

      private static boolean containsExactAdd(@NotNull List<RestTfvcPendingAddEntry> staleEntries,
                                              @NotNull RestTfvcPendingAddEntry current) {
         for (RestTfvcPendingAddEntry stale : staleEntries) {
            if (exactPendingAddEntry(stale, current)) {
               return true;
            }
         }
         return false;
      }

      private static boolean containsExactRemove(@NotNull List<RestTfvcPendingRemoveEntry> staleEntries,
                                                 @NotNull RestTfvcPendingRemoveEntry current) {
         for (RestTfvcPendingRemoveEntry stale : staleEntries) {
            if (exactPendingRemoveEntry(stale, current)) {
               return true;
            }
         }
         return false;
      }

      private static boolean containsExactDelete(@NotNull List<RestTfvcPendingDeleteEntry> staleEntries,
                                                 @NotNull RestTfvcPendingDeleteEntry current) {
         for (RestTfvcPendingDeleteEntry stale : staleEntries) {
            if (exactPendingDeleteEntry(stale, current)) {
               return true;
            }
         }
         return false;
      }

      private static boolean samePendingAddEntry(RestTfvcPendingAddEntry entry, RestTfvcPendingAddEntry removedEntry) {
         return equalsIgnoreCase(entry.getServerUri(), removedEntry.getServerUri())
            && equalsIgnoreCase(entry.getWorkspaceName(), removedEntry.getWorkspaceName())
            && equalsIgnoreCase(entry.getWorkspaceOwner(), removedEntry.getWorkspaceOwner());
      }

      private static boolean exactPendingAddEntry(RestTfvcPendingAddEntry left, RestTfvcPendingAddEntry right) {
         return samePendingAddEntry(left, right)
            && equalsIgnoreCase(left.getServerPath(), right.getServerPath())
            && FileUtil.pathsEqual(left.getLocalPath(), right.getLocalPath())
            && left.isDirectory() == right.isDirectory()
            && left.getCreatedAtMillis() == right.getCreatedAtMillis();
      }

      private static boolean samePendingRemoveEntry(RestTfvcPendingRemoveEntry entry, RestTfvcPendingRemoveEntry removedEntry) {
         return equalsIgnoreCase(entry.getServerUri(), removedEntry.getServerUri())
            && equalsIgnoreCase(entry.getWorkspaceName(), removedEntry.getWorkspaceName())
            && equalsIgnoreCase(entry.getWorkspaceOwner(), removedEntry.getWorkspaceOwner());
      }

      private static boolean exactPendingRemoveEntry(RestTfvcPendingRemoveEntry left, RestTfvcPendingRemoveEntry right) {
         return samePendingRemoveEntry(left, right)
            && equalsIgnoreCase(left.getServerPath(), right.getServerPath())
            && FileUtil.pathsEqual(left.getLocalPath(), right.getLocalPath())
            && left.isDirectory() == right.isDirectory()
            && left.getCreatedAtMillis() == right.getCreatedAtMillis();
      }

      private static boolean samePendingDeleteEntry(RestTfvcPendingDeleteEntry entry, RestTfvcPendingDeleteEntry removedEntry) {
         return equalsIgnoreCase(entry.getServerUri(), removedEntry.getServerUri())
            && equalsIgnoreCase(entry.getWorkspaceName(), removedEntry.getWorkspaceName())
            && equalsIgnoreCase(entry.getWorkspaceOwner(), removedEntry.getWorkspaceOwner());
      }

      private static boolean exactPendingDeleteEntry(RestTfvcPendingDeleteEntry left, RestTfvcPendingDeleteEntry right) {
         return samePendingDeleteEntry(left, right)
            && equalsIgnoreCase(left.getServerPath(), right.getServerPath())
            && FileUtil.pathsEqual(left.getLocalPath(), right.getLocalPath())
            && left.isDirectory() == right.isDirectory()
            && left.getBaseVersion() == right.getBaseVersion()
            && left.getItemId() == right.getItemId()
            && left.getCreatedAtMillis() == right.getCreatedAtMillis();
      }

      private static boolean matchesWorkspace(String entryServerUri,
                                              String entryWorkspaceName,
                                              String entryWorkspaceOwner,
                                              String workspaceServerUri,
                                              WorkspaceInfo workspace) {
         return equalsIgnoreCase(entryServerUri, workspaceServerUri)
            && equalsIgnoreCase(entryWorkspaceName, workspace.getName())
            && equalsIgnoreCase(entryWorkspaceOwner, workspace.getOwnerName());
      }

      private static boolean equalsIgnoreCase(String left, String right) {
         return left == null ? right == null : right != null && left.equalsIgnoreCase(right);
      }

      private static String localPathKey(String path) {
         return FileUtil.toSystemIndependentName(path == null ? "" : path).toLowerCase(Locale.ROOT);
      }
   }

   private static final class VerifiedLocalVersionIndex {
      @Nullable
      private final TFSProjectConfiguration.ConfigurationBean state;
      private final List<RestTfvcVerifiedLocalVersionEntry> entries;
      private final Map<String, RestTfvcVerifiedLocalVersionEntry> entriesByLocalPath =
         new HashMap<String, RestTfvcVerifiedLocalVersionEntry>();
      private final List<RestTfvcVerifiedLocalVersionEntry> removedEntries =
         new ArrayList<RestTfvcVerifiedLocalVersionEntry>();
      private final List<RestTfvcVerifiedLocalVersionEntry> recordedEntries =
         new ArrayList<RestTfvcVerifiedLocalVersionEntry>();

      private VerifiedLocalVersionIndex(@Nullable TFSProjectConfiguration.ConfigurationBean state,
                                        @NotNull List<RestTfvcVerifiedLocalVersionEntry> entries) {
         this.state = state;
         this.entries = entries;
      }

      private static VerifiedLocalVersionIndex create(@Nullable TFSProjectConfiguration.ConfigurationBean state,
                                                      @Nullable String serverUri,
                                                      @NotNull WorkspaceInfo workspace) {
         VerifiedLocalVersionIndex index = new VerifiedLocalVersionIndex(
            state,
            state == null
               ? new ArrayList<RestTfvcVerifiedLocalVersionEntry>()
               : RestTfvcVerifiedLocalVersionStore.load(state));
         if (state == null || serverUri == null) {
            return index;
         }
         for (RestTfvcVerifiedLocalVersionEntry entry : index.entries) {
            if (matchesWorkspace(entry.getServerUri(), entry.getWorkspaceName(), entry.getWorkspaceOwner(), serverUri, workspace)) {
               index.entriesByLocalPath.put(localPathKey(entry.getLocalPath()), entry);
            }
         }
         return index;
      }

      @Nullable
      private RestTfvcVerifiedLocalVersionEntry find(@NotNull FilePath localPath,
                                                     @Nullable String expectedServerPath) {
         RestTfvcVerifiedLocalVersionEntry entry = entriesByLocalPath.get(localPathKey(localPath.getPath()));
         if (entry == null) {
            return null;
         }
         if (expectedServerPath != null && !sameServerPath(entry.getServerPath(), expectedServerPath)) {
            return null;
         }
         return entry.copy();
      }

	      private boolean matchesCurrentLocalContent(@NotNull RestTfvcVerifiedLocalVersionEntry entry,
	                                                 @NotNull FilePath localPath,
	                                                 boolean exactDirtyRefresh) {
	         return exactDirtyRefresh
	            ? RestTfvcVerifiedLocalVersionStore.matchesCurrentLocalContentForExactStatus(entry, localPath)
	            : RestTfvcVerifiedLocalVersionStore.matchesCurrentLocalContentForStatus(entry, localPath);
	      }

      @NotNull
      private List<RestTfvcVerifiedLocalVersionEntry> entriesUnder(@NotNull FilePath root) {
         List<RestTfvcVerifiedLocalVersionEntry> result = new ArrayList<RestTfvcVerifiedLocalVersionEntry>();
         for (RestTfvcVerifiedLocalVersionEntry entry : entriesByLocalPath.values()) {
            if (entry != null && isLocalUnderOrEqual(entry.getLocalPath(), root.getPath())) {
               result.add(entry.copy());
            }
         }
         return result;
      }

      @Nullable
      private RestTfvcVerifiedLocalVersionEntry findValid(@NotNull FilePath localPath,
                                                         @Nullable String expectedServerPath) {
         RestTfvcVerifiedLocalVersionEntry entry = entriesByLocalPath.get(localPathKey(localPath.getPath()));
         if (entry == null) {
            return null;
         }
         if (expectedServerPath != null && !sameServerPath(entry.getServerPath(), expectedServerPath)) {
            return null;
         }
         if (RestTfvcVerifiedLocalVersionStore.matchesCurrentLocalContentForStatus(entry, localPath)) {
            return entry.copy();
         }
         remove(localPath);
         return null;
      }

      private void remove(@NotNull FilePath localPath) {
         RestTfvcVerifiedLocalVersionEntry removed = entriesByLocalPath.remove(localPathKey(localPath.getPath()));
         if (removed != null) {
            removedEntries.addAll(removeMatching(localPath, removed));
         }
      }

      private boolean recordMetadata(@NotNull WorkspaceInfo workspace,
                                  @NotNull FilePath localPath,
                                  @NotNull String serverPath,
                                  int itemId,
                                  int localVersion,
                                  int encoding) {
         if (state == null
            || workspace.getServer() == null
            || !RestTfvcVerifiedLocalVersionStore.isValidServerPath(serverPath)
            || itemId <= 0
            || localVersion <= 0
            || localPath.isDirectory()) {
            return false;
         }
         java.io.File file = localPath.getIOFile();
         long lastModified = file.lastModified();
         if (!file.isFile() || lastModified <= 0L) {
            return false;
         }
         long fileLength = file.length();
         if (fileLength < 0L) {
            return false;
         }
         String contentSha256 = null;
         if (fileLength <= STATUS_METADATA_HASH_MAX_BYTES) {
            byte[] content;
            try {
               content = Files.readAllBytes(file.toPath());
            } catch (IOException e) {
               return false;
            } catch (RuntimeException e) {
               return false;
            }
            fileLength = content.length;
            contentSha256 = RestTfvcVerifiedLocalVersionStore.sha256(content);
         }
         RestTfvcVerifiedLocalVersionEntry entry = new RestTfvcVerifiedLocalVersionEntry(
            workspace.getServer().getUri().toString(),
            workspace.getName(),
            workspace.getOwnerName(),
            serverPath,
            localPath.getPath(),
            itemId,
            localVersion,
            localVersion,
            encoding,
            fileLength,
            contentSha256,
            null,
            lastModified,
            System.currentTimeMillis());
         RestTfvcVerifiedLocalVersionEntry previous = entriesByLocalPath.put(localPathKey(localPath.getPath()), entry);
         if (previous != null) {
            removedEntries.add(previous.copy());
         }
         entries.add(entry);
         recordedEntries.add(entry.copy());
         return true;
      }

      private List<RestTfvcVerifiedLocalVersionEntry> removeMatching(@NotNull FilePath localPath,
                                                                     @NotNull RestTfvcVerifiedLocalVersionEntry removedEntry) {
         List<RestTfvcVerifiedLocalVersionEntry> removed = new ArrayList<RestTfvcVerifiedLocalVersionEntry>();
         for (Iterator<RestTfvcVerifiedLocalVersionEntry> iterator = entries.iterator(); iterator.hasNext();) {
            RestTfvcVerifiedLocalVersionEntry entry = iterator.next();
            if (sameVerifiedEntry(entry, removedEntry) && FileUtil.pathsEqual(entry.getLocalPath(), localPath.getPath())) {
               iterator.remove();
               removed.add(entry);
            }
         }
         return removed;
      }

      private void flush() {
         if (state == null || removedEntries.isEmpty() && recordedEntries.isEmpty()) {
            return;
         }
         List<RestTfvcVerifiedLocalVersionEntry> currentEntries = RestTfvcVerifiedLocalVersionStore.load(state);
         HashSet<String> removedKeys = exactVerifiedEntryKeys(removedEntries);
         HashSet<String> replacementKeys = workspaceLocalKeys(recordedEntries);
         int removed = removeExactVerifiedEntries(currentEntries, removedKeys, replacementKeys);
         boolean changed = removed > 0;
         for (RestTfvcVerifiedLocalVersionEntry recordedEntry : recordedEntries) {
            if (recordedEntry == null) {
               continue;
            }
            currentEntries.add(recordedEntry.copy());
            changed = true;
         }
         if (changed) {
            RestTfvcVerifiedLocalVersionStore.save(state, currentEntries);
         }
      }

      private static int removeExactVerifiedEntries(@NotNull List<RestTfvcVerifiedLocalVersionEntry> current,
                                                    @NotNull HashSet<String> removedKeys,
                                                    @NotNull HashSet<String> replacementKeys) {
         int removed = 0;
         for (Iterator<RestTfvcVerifiedLocalVersionEntry> iterator = current.iterator(); iterator.hasNext();) {
            RestTfvcVerifiedLocalVersionEntry entry = iterator.next();
            if (removedKeys.contains(exactVerifiedEntryKey(entry))
               || replacementKeys.contains(workspaceLocalKey(entry))) {
               iterator.remove();
               removed++;
            }
         }
         return removed;
      }

      @NotNull
      private static HashSet<String> exactVerifiedEntryKeys(@NotNull List<RestTfvcVerifiedLocalVersionEntry> entries) {
         HashSet<String> result = new HashSet<String>();
         for (RestTfvcVerifiedLocalVersionEntry entry : entries) {
            if (entry != null) {
               result.add(exactVerifiedEntryKey(entry));
            }
         }
         return result;
      }

      @NotNull
      private static HashSet<String> workspaceLocalKeys(@NotNull List<RestTfvcVerifiedLocalVersionEntry> entries) {
         HashSet<String> result = new HashSet<String>();
         for (RestTfvcVerifiedLocalVersionEntry entry : entries) {
            if (entry != null) {
               result.add(workspaceLocalKey(entry));
            }
         }
         return result;
      }

      private static boolean sameVerifiedEntry(RestTfvcVerifiedLocalVersionEntry entry,
                                               RestTfvcVerifiedLocalVersionEntry removedEntry) {
         return equalsIgnoreCase(entry.getServerUri(), removedEntry.getServerUri())
            && equalsIgnoreCase(entry.getWorkspaceName(), removedEntry.getWorkspaceName())
            && equalsIgnoreCase(entry.getWorkspaceOwner(), removedEntry.getWorkspaceOwner());
      }

      private static String exactVerifiedEntryKey(RestTfvcVerifiedLocalVersionEntry entry) {
         return workspaceLocalKey(entry)
            + "\n" + serverPathKey(entry.getServerPath())
            + "\n" + entry.getItemId()
            + "\n" + entry.getLocalVersion()
            + "\n" + entry.getChangesetId()
            + "\n" + entry.getEncoding()
            + "\n" + entry.getFileLength()
            + "\n" + stringKey(entry.getLocalContentSha256())
            + "\n" + stringKey(entry.getServerHashValue())
            + "\n" + entry.getFileLastModifiedMillis()
            + "\n" + entry.getVerifiedAtMillis();
      }

      private static String workspaceLocalKey(RestTfvcVerifiedLocalVersionEntry entry) {
         return stringKey(entry.getServerUri())
            + "\n" + stringKey(entry.getWorkspaceName())
            + "\n" + stringKey(entry.getWorkspaceOwner())
            + "\n" + localPathKey(entry.getLocalPath());
      }

      private static boolean matchesWorkspace(String entryServerUri,
                                              String entryWorkspaceName,
                                              String entryWorkspaceOwner,
                                              String workspaceServerUri,
                                              WorkspaceInfo workspace) {
         return equalsIgnoreCase(entryServerUri, workspaceServerUri)
            && equalsIgnoreCase(entryWorkspaceName, workspace.getName())
            && equalsIgnoreCase(entryWorkspaceOwner, workspace.getOwnerName());
      }

      private static boolean equalsIgnoreCase(String left, String right) {
         return left == null ? right == null : right != null && left.equalsIgnoreCase(right);
      }

      private static String localPathKey(String path) {
         return FileUtil.toSystemIndependentName(path == null ? "" : path).toLowerCase(Locale.ROOT);
      }

      private static String serverPathKey(String path) {
         return path == null ? "" : path.replace('\\', '/').toLowerCase(Locale.ROOT);
      }

      private static String stringKey(String value) {
         return value == null ? "" : value.toLowerCase(Locale.ROOT);
      }

      private static boolean sameServerPath(String left, String right) {
         return left != null && right != null && left.replace('\\', '/').equalsIgnoreCase(right.replace('\\', '/'));
      }
   }

   private static final class UpdateBaselineIndex {
      private final Map<String, RestTfvcUpdateBaselineEntry> baselinesByRoot =
         new HashMap<String, RestTfvcUpdateBaselineEntry>();

      private static UpdateBaselineIndex create(@Nullable TFSProjectConfiguration.ConfigurationBean state,
                                                @Nullable String serverUri,
                                                @NotNull WorkspaceInfo workspace) {
         UpdateBaselineIndex index = new UpdateBaselineIndex();
         if (state == null || serverUri == null) {
            return index;
         }
         for (RestTfvcUpdateBaselineEntry entry : RestTfvcUpdateBaselineStore.load(state)) {
            if (entry != null
               && matchesWorkspace(entry.getServerUri(), entry.getWorkspaceName(), entry.getWorkspaceOwner(), serverUri, workspace)) {
               index.baselinesByRoot.put(rootKey(entry.getRootServerPath(), entry.getRootLocalPath()), entry);
            }
         }
         return index;
      }

      private boolean hasBaselineForAllRoots(@NotNull WorkspaceInfo workspace, @NotNull List roots) {
         if (workspace.getServer() == null || roots.isEmpty()) {
            return false;
         }
         Iterator iterator = roots.iterator();
         while (iterator.hasNext()) {
            Object value = iterator.next();
            if (!(value instanceof ItemPath)) {
               return false;
            }
            ItemPath root = (ItemPath)value;
            if (root.getServerPath() == null || root.getLocalPath() == null) {
               return false;
            }
            if (!baselinesByRoot.containsKey(rootKey(root.getServerPath(), root.getLocalPath().getPath()))) {
               return false;
            }
         }
         return true;
      }

      private static boolean matchesWorkspace(String entryServerUri,
                                              String entryWorkspaceName,
                                              String entryWorkspaceOwner,
                                              String workspaceServerUri,
                                              WorkspaceInfo workspace) {
         return equalsIgnoreCase(entryServerUri, workspaceServerUri)
            && equalsIgnoreCase(entryWorkspaceName, workspace.getName())
            && equalsIgnoreCase(entryWorkspaceOwner, workspace.getOwnerName());
      }

      private static boolean equalsIgnoreCase(String left, String right) {
         return left != null && right != null && left.equalsIgnoreCase(right);
      }

      private static String rootKey(String serverPath, String localPath) {
         return serverPathKey(serverPath) + "\n" + localPathKey(localPath);
      }

      private static String serverPathKey(String path) {
         return path == null ? "" : path.replace('\\', '/').toLowerCase(Locale.ROOT);
      }
   }

   private static ServerStatus applyVerifiedLocalVersionIfKnown(@NotNull LocalStateSnapshot localStateSnapshot,
	                                                                @NotNull FilePath localPath,
	                                                                @Nullable PendingChange pendingChange,
	                                                                @Nullable ExtendedItem item,
	                                                                @NotNull ServerStatus currentStatus,
	                                                                boolean exactDirtyRefresh) {
      if (currentStatus == ServerStatus.Unversioned.INSTANCE && item == null && pendingChange != null) {
         return currentStatus;
      }
      String expectedServerPath = serverPath(pendingChange, item);
      RestTfvcVerifiedLocalVersionEntry marker =
         localStateSnapshot.findVerified(localPath, expectedServerPath);
      if (marker == null || !canApplyVerifiedLocalVersion(marker, pendingChange, item)) {
         return currentStatus;
      }
	      ExtendedItem verifiedItem = localStateSnapshot.isVerifiedContentCurrent(marker, localPath, exactDirtyRefresh)
	         ? verifiedLocalVersionItem(marker, localPath, item)
	         : locallyEditedItem(marker, localPath, item);
      return determineServerStatus(null, verifiedItem);
   }

   private static boolean recordVerifiedMetadataIfClean(@NotNull LocalStateSnapshot localStateSnapshot,
	                                                     @NotNull WorkspaceInfo workspace,
	                                                     @NotNull FilePath localPath,
	                                                     boolean localItemExists,
	                                                     @Nullable ExtendedItem item,
	                                                     @NotNull ServerStatus serverStatus) {
      if (!localItemExists
         || item == null
         || serverStatus.isDirectory
         || serverStatus.itemId <= 0
	         || serverStatus.localVer <= 0
	         || !(serverStatus instanceof ServerStatus.UpToDate || serverStatus instanceof ServerStatus.OutOfDate)) {
	         return false;
	      }
	      String serverPath = serverPath(null, item);
	      if (serverPath == null) {
	         serverPath = cachedServerPathForLocalItem(workspace, localPath);
	      }
	      if (serverPath == null) {
	         return false;
	      }
      return localStateSnapshot.recordVerifiedMetadata(
	         workspace,
	         localPath,
	         serverPath,
	         serverStatus.itemId,
         serverStatus.localVer,
         item.getEnc());
   }

   private static boolean shouldRecordRemoteMetadata(boolean recursive, int localItemsCount, int extendedItemsCount) {
      if (!recursive) {
         return true;
      }
      int candidateCount = Math.max(localItemsCount, extendedItemsCount);
      return candidateCount > 0 && candidateCount <= RECURSIVE_REMOTE_METADATA_RECORD_LIMIT;
   }

   private static boolean shouldReplayStatusEvent(@NotNull WorkspaceInfo workspace,
                                                  boolean localItemExists,
                                                  @NotNull ServerStatus serverStatus) {
      return !workspace.isLocal()
         || !localItemExists
         || !(serverStatus instanceof ServerStatus.UpToDate || serverStatus instanceof ServerStatus.OutOfDate);
   }

   private static final class RemoteStatusRefreshStats {
      private int localItems;
      private int remainingItems;
      private int recordedMetadata;
      private int metadataSkippedRoots;
   }

   private static boolean canApplyVerifiedLocalVersion(@NotNull RestTfvcVerifiedLocalVersionEntry marker,
                                                       @Nullable PendingChange pendingChange,
                                                       @Nullable ExtendedItem item) {
      if (pendingChange != null) {
         if (pendingChange.getType() != ItemType.File) {
            return false;
         }
         ChangeTypeMask pendingChangeType = new ChangeTypeMask(pendingChange.getChg());
         if (!isVerifiedLocalVersionSuppressibleChange(pendingChangeType)) {
            return false;
         }
         if (marker.getItemId() > RestTfvcVerifiedLocalVersionStore.UNKNOWN_ITEM_ID
            && pendingChange.getItemid() > 0
            && pendingChange.getItemid() != marker.getItemId()) {
            return false;
         }
      }
      if (item != null) {
         if (item.getType() == ItemType.Folder) {
            return false;
         }
         if (marker.getItemId() > RestTfvcVerifiedLocalVersionStore.UNKNOWN_ITEM_ID
            && item.getItemid() > 0
            && item.getItemid() != marker.getItemId()) {
            return false;
         }
         ChangeTypeMask itemChangeType = new ChangeTypeMask(item.getChg());
         if (!isVerifiedLocalVersionSuppressibleChange(itemChangeType)) {
            return false;
         }
      }
      return true;
   }

   private static boolean isVerifiedLocalVersionSuppressibleChange(@NotNull ChangeTypeMask changeType) {
      changeType.remove(ChangeType_type0.None, ChangeType_type0.Lock, ChangeType_type0.Encoding);
      return changeType.isEmpty()
         || changeType.containsAny(ChangeType_type0.Edit, ChangeType_type0.Add, ChangeType_type0.Merge)
         && !changeType.containsAny(
            ChangeType_type0.Delete,
            ChangeType_type0.Rename,
            ChangeType_type0.SourceRename,
            ChangeType_type0.Branch,
            ChangeType_type0.Rollback,
            ChangeType_type0.Undelete,
            ChangeType_type0.Property);
   }

   @NotNull
   private static ExtendedItem verifiedLocalVersionItem(@NotNull RestTfvcVerifiedLocalVersionEntry marker,
                                                        @NotNull FilePath localPath,
                                                        @Nullable ExtendedItem item) {
      ExtendedItem verified = item == null ? new ExtendedItem() : item;
      verified.setLocal(VersionControlPath.toTfsRepresentation(localPath));
      verified.setLver(marker.getLocalVersion());
      if (verified.getLatest() == Integer.MIN_VALUE || verified.getLatest() < marker.getLocalVersion()) {
         verified.setLatest(marker.getLocalVersion());
      }
      verified.setItemid(marker.getItemId());
      verified.setType(ItemType.File);
      verified.setSitem(marker.getServerPath());
      verified.setTitem(marker.getServerPath());
      verified.setChg(noneChange());
      verified.setLock(LockLevel.None);
      if ((verified.getEnc() <= 0 || verified.getEnc() == Integer.MIN_VALUE)
         && marker.getEncoding() != Integer.MIN_VALUE) {
         verified.setEnc(marker.getEncoding());
      }
      return verified;
   }

   @Nullable
   private static String serverPath(@Nullable PendingChange pendingChange, @Nullable ExtendedItem item) {
      if (pendingChange != null && isServerPath(pendingChange.getItem())) {
         return pendingChange.getItem();
      }
      if (item != null) {
         if (isServerPath(item.getTitem())) {
            return item.getTitem();
         }
         if (isServerPath(item.getSitem())) {
            return item.getSitem();
         }
      }
      return null;
   }

   @Nullable
   private static String cachedServerPathForLocalItem(@NotNull WorkspaceInfo workspace, @NotNull FilePath localPath) {
      try {
         Collection serverPaths = workspace.findServerPathsByLocalPathCached(localPath, false);
         if (serverPaths == null || serverPaths.isEmpty()) {
            return null;
         }
         Object serverPath = serverPaths.iterator().next();
         return serverPath == null ? null : serverPath.toString();
      } catch (RuntimeException ignored) {
         return null;
      }
   }

   @Nullable
   private static FilePath localPathForRemainingExtendedItem(@NotNull WorkspaceInfo workspace,
                                                            @Nullable PendingChange pendingChange,
                                                            @NotNull ExtendedItem extendedItem) {
      FilePath mappedLocalPath = null;
      String serverPath = serverPath(pendingChange, extendedItem);
      if (serverPath != null) {
         try {
            mappedLocalPath = workspace.findLocalPathByServerPathCached(
               serverPath,
               extendedItem.getType() == ItemType.Folder);
         } catch (RuntimeException ignored) {
            mappedLocalPath = null;
         }
         if (mappedLocalPath != null && TfsFileUtil.localItemExists(mappedLocalPath)) {
            return mappedLocalPath;
         }
      }
      String local = pendingChange != null ? pendingChange.getLocal() : extendedItem.getLocal();
      FilePath localPath = VersionControlPath.getFilePath(local, extendedItem.getType() == ItemType.Folder);
      return localPath != null ? localPath : mappedLocalPath;
   }

   private static boolean isServerPath(String path) {
      return path != null && path.replace('\\', '/').startsWith("$/");
   }

   private static boolean isLocalUnderOrEqual(String childPath, String parentPath) {
      if (childPath == null || parentPath == null) {
         return false;
      }
      String child = localPathKey(childPath);
      String parent = localPathKey(parentPath);
      return child.equals(parent) || child.startsWith(parent + "/");
   }

   private static String localPathKey(String path) {
      return FileUtil.toSystemIndependentName(path == null ? "" : path).toLowerCase(Locale.ROOT);
   }

   private static String statusQueryPath(@NotNull ItemPath root) {
      String serverPath = root.getServerPath();
      return isServerPath(serverPath) ? serverPath : VersionControlPath.toTfsRepresentation(root.getLocalPath());
   }

   private static ChangeType noneChange() {
      ChangeType changeType = new ChangeType();
      changeType.setChangeType_type0(new ChangeType_type0[] {ChangeType_type0.None});
      return changeType;
   }

   private static void replayStatusEvents(@NotNull List events, @NotNull StatusVisitor statusVisitor) throws TfsException {
      Iterator iterator = events.iterator();
      while (iterator.hasNext()) {
         ((StatusEvent)iterator.next()).replay(statusVisitor);
      }
   }

   @NotNull
   private static List sortedFilePaths(@NotNull Collection localItems) {
      List result = new ArrayList(localItems);
      Collections.sort(result, FILE_PATH_COMPARATOR);
      return result;
   }

   private static void addExistingFilesRecursivelyMaybeParallel(@NotNull Collection result,
                                                                @Nullable VirtualFile root,
                                                                @Nullable ProgressIndicator progress,
                                                                @NotNull TfIgnore.Context tfIgnore,
                                                                @Nullable Project project) throws TfsException {
      TFSProgressUtil.checkCanceled(progress);
      if (!isVirtualFileAccessible(root) || !root.exists()) {
         return;
      }
      ChangeListManager changeListManager = changeListManager(project);
      if (!root.isDirectory() || LOCAL_CHANGES_THREAD_COUNT <= 1) {
         addExistingFilesRecursively(result, root, progress, tfIgnore, changeListManager);
         return;
      }
      VirtualFile[] children;
      try {
         children = root.getChildren();
      } catch (RuntimeException e) {
         addExistingFilesRecursively(result, root, progress, tfIgnore, changeListManager);
         return;
      }
      int workerCount = localChangesWorkerCount(children.length);
      if (workerCount <= 1) {
         addExistingFilesRecursively(result, root, progress, tfIgnore, changeListManager);
         return;
      }

      long started = TfvcHistoryDiagnostics.start();
      ExecutorService executor = newLocalChangesExecutor(workerCount);
      ExecutorCompletionService completionService = new ExecutorCompletionService(executor);
      List futures = new ArrayList(workerCount);
      List scans = new ArrayList(workerCount);
      int chunkSize = Math.max(1, (children.length + workerCount - 1) / workerCount);
      try {
         for (int workerOrder = 0; workerOrder < workerCount; workerOrder++) {
            TFSProgressUtil.checkCanceled(progress);
            final int order = workerOrder;
            final int from = workerOrder * chunkSize;
            final int to = Math.min(children.length, from + chunkSize);
            if (from >= to) {
               break;
            }
            futures.add(completionService.submit(new Callable() {
               public Object call() {
                  TFSProgressUtil.checkCanceled(progress);
                  TfIgnore.Context workerTfIgnore = TfIgnore.createContext();
                  Collection workerItems = new HashSet();
                  for (int childIndex = from; childIndex < to; childIndex++) {
                     VirtualFile child = children[childIndex];
                     addExistingFilesRecursively(workerItems, child, progress, workerTfIgnore, changeListManager);
                  }
                  return new LocalFilesScan(order, workerItems);
               }
            }));
         }
         for (int completed = 0; completed < futures.size(); completed++) {
            TFSProgressUtil.checkCanceled(progress);
            Future future = completionService.take();
            scans.add(future.get());
         }
      } catch (ProcessCanceledException e) {
         cancelLocalChanges(futures);
         throw e;
      } catch (InterruptedException e) {
         cancelLocalChanges(futures);
         Thread.currentThread().interrupt();
         throw new ProcessCanceledException(e);
      } catch (ExecutionException e) {
         cancelLocalChanges(futures);
         throwLocalChangesFailure(e.getCause());
      } finally {
         executor.shutdownNow();
      }

      Collections.sort(scans, new Comparator() {
         public int compare(Object left, Object right) {
            return ((LocalFilesScan)left).order - ((LocalFilesScan)right).order;
         }
      });
      Iterator iterator = scans.iterator();
      while (iterator.hasNext()) {
         result.addAll(((LocalFilesScan)iterator.next()).localItems);
      }
      String message = "TFVC Local Changes parallel local VFS scan completed: children="
         + children.length
         + " workers=" + workerCount
         + " items=" + result.size();
      TfvcHistoryDiagnostics.info(TFSVcs.LOG, message
         + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
      TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, started, message);
   }

   private static ExecutorService newLocalChangesExecutor(final int workerCount) {
      final AtomicInteger threadCounter = new AtomicInteger();
      return Executors.newFixedThreadPool(workerCount, new ThreadFactory() {
         public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable,
               "TFVC Local Changes " + threadCounter.incrementAndGet() + "/" + workerCount);
            thread.setDaemon(true);
            return thread;
         }
      });
   }

   private static int localChangesWorkerCount(int workCount) {
      return Math.max(1, Math.min(workCount, LOCAL_CHANGES_THREAD_COUNT));
   }

   private static void cancelLocalChanges(@NotNull List futures) {
      Iterator iterator = futures.iterator();
      while (iterator.hasNext()) {
         ((Future)iterator.next()).cancel(true);
      }
   }

   private static void throwLocalChangesFailure(Throwable cause) throws TfsException {
      if (cause instanceof ProcessCanceledException) {
         throw (ProcessCanceledException)cause;
      }
      if (cause instanceof TfsException) {
         throw (TfsException)cause;
      }
      if (cause instanceof RuntimeException) {
         throw (RuntimeException)cause;
      }
      if (cause instanceof Error) {
         throw (Error)cause;
      }
      throw new TfsException("TFVC Local Changes parallel refresh failed.", cause);
   }

   private static void addExistingFilesRecursively(@NotNull final Collection result,
                                                   @Nullable VirtualFile root,
                                                   @Nullable final ProgressIndicator progress,
                                                   @NotNull final TfIgnore.Context tfIgnore,
                                                   @Nullable final ChangeListManager changeListManager) {
      if (result == null) {
         $$$reportNull$$$0(2);
      }

      TFSProgressUtil.checkCanceled(progress);
      if (isVirtualFileAccessible(root) && root.exists()) {
         VfsUtilCore.visitChildrenRecursively(root, new VirtualFileVisitor(new Option[0]) {
            public boolean visitFile(@NotNull VirtualFile file) {
               if (file == null) {
                  reportVisitorFileNull();
               }

               if (!isVfsAccessSafe()) {
                  return false;
               }
               TFSProgressUtil.checkCanceled(progress);
               FilePath filePath = TfsFileUtil.getFilePath(file);
               if (isIgnoredByIde(changeListManager, file) || tfIgnore.isIgnored(filePath)) {
                  return false;
               }
               result.add(filePath);
               return true;
            }
         });
      }

   }

   @Nullable
   private static ChangeListManager changeListManager(@Nullable Project project) {
      if (project == null || project.isDisposed()) {
         return null;
      }
      try {
         return ChangeListManager.getInstance(project);
      } catch (RuntimeException ignored) {
         return null;
      }
   }

   private static boolean isIgnoredByIde(@Nullable ChangeListManager changeListManager, @Nullable VirtualFile file) {
      if (changeListManager == null || file == null) {
         return false;
      }
      try {
         return changeListManager.isIgnoredFile(file);
      } catch (RuntimeException ignored) {
         return false;
      }
   }

   @Nullable
   private static VirtualFile getSafeVirtualFile(@Nullable FilePath path) {
      if (path == null || !isVfsAccessSafe()) {
         return null;
      }
      try {
         VirtualFile file = path.getVirtualFile();
         return isVirtualFileAccessible(file) ? file : null;
      } catch (RuntimeException ignored) {
         return null;
      }
   }

   private static boolean isVirtualFileAccessible(@Nullable VirtualFile file) {
      try {
         return file != null && file.isValid();
      } catch (RuntimeException ignored) {
         return false;
      }
   }

   private static boolean isVfsAccessSafe() {
      Application application = ApplicationManager.getApplication();
      return application != null && !application.isDisposed() && !application.isDisposeInProgress();
   }

   private static ServerStatus determineServerStatus(@Nullable PendingChange pendingChange, @Nullable ExtendedItem item) {
      if (item == null) {
         return ServerStatus.Unversioned.INSTANCE;
      } else {
         ChangeTypeMask change = new ChangeTypeMask(item.getChg());
         change.remove(ChangeType_type0.None, ChangeType_type0.Lock);
         if (item.getLocal() == null && change.isEmpty()) {
            return ServerStatus.Unversioned.INSTANCE;
         } else if (change.isEmpty()) {
            TFSVcs.assertTrue(item.getLver() != Integer.MIN_VALUE);
            return (ServerStatus)(item.getLver() < item.getLatest() ? new ServerStatus.OutOfDate(item) : new ServerStatus.UpToDate(item));
         } else if (!change.containsAny(ChangeType_type0.Add) && (!change.containsAny(ChangeType_type0.Merge, ChangeType_type0.Branch) || item.getLatest() != Integer.MIN_VALUE)) {
            if (change.contains(ChangeType_type0.Delete)) {
               return pendingChange != null ? new ServerStatus.ScheduledForDeletion(pendingChange) : new ServerStatus.ScheduledForDeletion(item);
            } else if (change.containsAny(ChangeType_type0.Edit, ChangeType_type0.Merge) && !change.contains(ChangeType_type0.Rename)) {
               TFSVcs.assertTrue(item.getLatest() != Integer.MIN_VALUE);
               if (item.getLver() != Integer.MIN_VALUE) {
                  TFSVcs.assertTrue(item.getLocal() != null);
                  return pendingChange != null ? new ServerStatus.CheckedOutForEdit(pendingChange) : new ServerStatus.CheckedOutForEdit(item);
               } else {
                  return new ServerStatus.ScheduledForAddition(item);
               }
            } else if (change.containsAny(ChangeType_type0.Merge, ChangeType_type0.Rename) && !change.contains(ChangeType_type0.Edit)) {
               return pendingChange != null ? new ServerStatus.Renamed(pendingChange) : new ServerStatus.Renamed(item);
            } else if (change.containsAll(ChangeType_type0.Rename, ChangeType_type0.Edit)) {
               TFSVcs.assertTrue(item.getLatest() != Integer.MIN_VALUE);
               TFSVcs.assertTrue(item.getLver() != Integer.MIN_VALUE);
               TFSVcs.assertTrue(item.getLocal() != null);
               return pendingChange != null ? new ServerStatus.RenamedCheckedOut(pendingChange) : new ServerStatus.RenamedCheckedOut(item);
            } else if (change.contains(ChangeType_type0.Undelete)) {
               return pendingChange != null ? new ServerStatus.Undeleted(pendingChange) : new ServerStatus.Undeleted(item);
            } else {
               TFSVcs.LOG.error("Uncovered case for item " + (item.getLocal() != null ? VersionControlPath.localPathFromTfsRepresentation(item.getLocal()) : item.getTitem()));
               return null;
            }
         } else {
            TFSVcs.assertTrue(change.containsAny(ChangeType_type0.Encoding));
            TFSVcs.assertTrue(item.getLatest() == Integer.MIN_VALUE);
            TFSVcs.assertTrue(item.getLver() == Integer.MIN_VALUE);
            return pendingChange != null ? new ServerStatus.ScheduledForAddition(pendingChange) : new ServerStatus.ScheduledForAddition(item);
         }
      }
   }

	// $FF: synthetic method
	private static void $$$reportNull$$$0(int var0) {
      Object[] var10001 = new Object[3];
      switch(var0) {
      case 0:
      default:
         var10001[0] = "workspace";
         break;
      case 1:
         var10001[0] = "statusVisitor";
         break;
      case 2:
         var10001[0] = "result";
      }

      var10001[1] = "org/jetbrains/tfsIntegration/core/tfs/StatusProvider";
      switch(var0) {
      case 0:
      case 1:
      default:
         var10001[2] = "visitByStatus";
         break;
      case 2:
         var10001[2] = "addExistingFilesRecursively";
      }

      throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", var10001));
   }

   private static void reportVisitorFileNull() {
      throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", "file", "org/jetbrains/tfsIntegration/core/tfs/StatusProvider$1", "visitFile"));
   }
}
