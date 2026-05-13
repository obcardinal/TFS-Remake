package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.update.UpdatedFiles;
import com.intellij.vcsUtil.VcsUtil;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.ItemPath;
import org.jetbrains.tfsIntegration.core.tfs.ModernTfvcVersionControlServer;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.core.tfs.TfsRevisionNumber;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlPath;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlServer;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfvcPluginExceptionMapper;
import org.jetbrains.tfsIntegration.core.tfs.version.LatestVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.version.VersionSpecBase;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.tfvc.Page;
import org.jetbrains.tfsIntegration.tfvc.PageRequest;
import org.jetbrains.tfsIntegration.tfvc.TfvcChange;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetQuery;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetRef;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangeset;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;
import org.jetbrains.tfsIntegration.tfvc.TfvcVersionDescriptor;

final class RestTfvcLocalWorkspaceUpdateService {
  private static final int PAGE_SIZE = Math.max(1,
      Integer.getInteger("org.jetbrains.tfsIntegration.update.restPageSize", 5000));
  private static final int BASELINE_CHECK_PAGE_SIZE = 1;
  private static final int CHANGESET_PAGE_SIZE = Math.max(1,
      Integer.getInteger("org.jetbrains.tfsIntegration.update.restChangesetPageSize", 500));
  private static final int CHANGE_PAGE_SIZE = Math.max(1,
      Integer.getInteger("org.jetbrains.tfsIntegration.update.restChangePageSize", 500));
  private static final int DELTA_CHANGE_THREAD_COUNT = Math.max(1, Math.min(6,
      Integer.getInteger("org.jetbrains.tfsIntegration.update.restDeltaChangeThreads", 6)));
  private static final int FILE_DOWNLOAD_THREAD_COUNT = Math.max(1, Math.min(6,
      Integer.getInteger("org.jetbrains.tfsIntegration.update.restFileDownloadThreads", 6)));
  private static final int CHILD_DIRECTORY_METADATA_THREAD_COUNT = Math.max(1, Math.min(6,
      Integer.getInteger("org.jetbrains.tfsIntegration.update.restChildDirectoryMetadataThreads", 6)));
  private static final int CHANGESET_EMBEDDED_CHANGE_LIMIT = Math.max(1,
      Integer.getInteger("org.jetbrains.tfsIntegration.update.restEmbeddedChangeLimit", 1000));
  private static final long DELTA_PROGRESS_WARN_INTERVAL_MS = Math.max(1L,
      Long.getLong("org.jetbrains.tfsIntegration.update.restDeltaProgressWarnIntervalMs", 30000L));
  private static final boolean ALLOW_UNTRUSTED_ITEMS_LIST_FULL_SCAN =
      Boolean.getBoolean("org.jetbrains.tfsIntegration.update.restUnsafeItemsListFullScan");

  private RestTfvcLocalWorkspaceUpdateService() {
  }

  @NotNull
  static Result tryUpdateLatest(@NotNull Project project,
                                @NotNull WorkspaceInfo workspace,
                                @NotNull List paths,
                                @Nullable VersionSpecBase version,
                                boolean updateRecursively,
                                @NotNull UpdatedFiles updatedFiles,
                                @NotNull ProgressIndicator progressIndicator) throws TfsException {
    if (!isLatest(version) || !updateRecursively || paths.isEmpty()) {
      return Result.notHandled();
    }

    VersionControlServer vcs = workspace.getServer().getVCS();
    if (!(vcs instanceof ModernTfvcVersionControlServer)) {
      return Result.notHandled();
    }

    ModernTfvcVersionControlServer modernVcs = (ModernTfvcVersionControlServer)vcs;
    List<RootUpdate> roots = new ArrayList<RootUpdate>(paths.size());
    for (Object pathObject : paths) {
      ProgressManager.checkCanceled();
      if (!(pathObject instanceof ItemPath)) {
        return Result.notHandled();
      }
      ItemPath root = (ItemPath)pathObject;
      String rootServerPath = normalizeServerPath(root.getServerPath());
      if (rootServerPath == null || root.getLocalPath() == null) {
        return Result.notHandled();
      }
      TfvcClient client = modernVcs.getRestClientForPath(rootServerPath);
      if (client == null) {
        return Result.notHandled();
      }
      roots.add(new RootUpdate(root, rootServerPath, client));
    }
    int originalRootCount = roots.size();
    roots = deduplicateRoots(roots);
    RestTfvcLocalVersionBootstrap.Snapshot tfLocalVersionBootstrap =
        RestTfvcLocalVersionBootstrap.loadAndSeed(project, workspace, bootstrapRoots(roots));

    Result result = Result.handled();
    long started = TfvcHistoryDiagnostics.start();
    VerifiedLocalVersionSnapshot verifiedSnapshot =
        VerifiedLocalVersionSnapshot.load(project, workspace, tfLocalVersionBootstrap);
    PendingStoresSnapshot pendingSnapshot = PendingStoresSnapshot.load(project, workspace);
    UpdateBaselineSnapshot baselineSnapshot = UpdateBaselineSnapshot.load(project, workspace);
    for (RootUpdate root : roots) {
      updateRoot(project, workspace, modernVcs, root, updatedFiles, progressIndicator,
          verifiedSnapshot, pendingSnapshot, baselineSnapshot, result);
    }
    if (result.shouldFallbackAfterUnsafeFullScan()) {
      TfvcHistoryDiagnostics.warn(TFSVcs.LOG,
          "TFVC REST Update Project declined unsafe full REST tree scan; falling back to standard update: workspace="
              + workspace.getName()
              + " declinedUnsafeFullScans=" + result.declinedUnsafeFullScans
              + " fullScanRows=" + result.fullScanListRows
              + " scanned=" + result.scanned
              + " skippedUnsupported=" + result.skippedUnsupported
              + " pages=" + result.pages);
      return Result.notHandled();
    }
    if (result.shouldFallbackAfterZeroScan()) {
      TfvcHistoryDiagnostics.warn(TFSVcs.LOG,
          "TFVC REST Update Project full scan refused; listed rows but scanned no files: workspace="
              + workspace.getName()
              + " fullScanRows=" + result.fullScanListRows
              + " scanned=" + result.scanned
              + " skippedUnsupported=" + result.skippedUnsupported
              + " rejectedOutsideRoot=" + result.rejectedOutsideRoot
              + " pages=" + result.pages);
      return Result.notHandled();
    }
    verifiedSnapshot.saveIfDirty();
    pendingSnapshot.saveIfDirty();
    baselineSnapshot.saveIfDirty();
    String completedMessage = "TFVC REST Update Project completed: workspace=" + workspace.getName()
        + " roots=" + roots.size()
        + " originalRoots=" + originalRootCount
        + " scanned=" + result.scanned
        + " downloaded=" + result.downloaded
        + " downloadWorkers=" + result.fileDownloadWorkers
        + " deleted=" + result.deleted
        + " unchanged=" + result.unchanged
        + " stateOnly=" + result.stateOnlyChanges
        + " baselineChecks=" + result.baselineChecks
        + " baselineSkips=" + result.baselineSkips
        + " directoryWatermarkSkips=" + result.directoryWatermarkSkips
        + " directoryWatermarkScans=" + result.directoryWatermarkScans
        + " directoryWatermarkFallbacks=" + result.directoryWatermarkFallbacks
        + " directoryMetadataWorkers=" + result.directoryMetadataWorkers
        + " declinedUnsafeFullScans=" + result.declinedUnsafeFullScans
        + " fullScanRows=" + result.fullScanListRows
        + " deltaChangesets=" + result.deltaChangesets
        + " deltaChangesetPages=" + result.deltaChangesetPages
        + " deltaChangePages=" + result.deltaChangePages
        + " deltaChangeRows=" + result.deltaChangeRows
        + " deltaChangeWorkers=" + result.deltaChangeWorkers
        + " deltaPaths=" + result.deltaPaths
        + " skippedUnverified=" + result.skippedUnverified
        + " skippedLocalChanges=" + result.skippedLocalChanges
        + " skippedUnsupported=" + result.skippedUnsupported
        + " rejectedOutsideRoot=" + result.rejectedOutsideRoot
        + " errors=" + result.errors.size()
        + " pages=" + result.pages;
    TfvcHistoryDiagnostics.info(TFSVcs.LOG, completedMessage
        + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
    TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, started, completedMessage);
    return result;
  }

  private static void updateRoot(Project project,
                                 WorkspaceInfo workspace,
                                 ModernTfvcVersionControlServer modernVcs,
                                 RootUpdate root,
                                 UpdatedFiles updatedFiles,
                                 ProgressIndicator progressIndicator,
                                 VerifiedLocalVersionSnapshot verifiedSnapshot,
                                 PendingStoresSnapshot pendingSnapshot,
                                 UpdateBaselineSnapshot baselineSnapshot,
                                 Result result) throws TfsException {
    TFSProgressUtil.setProgressText(progressIndicator, "TFS: loading latest items through REST");
    try {
      if (root.itemPath.getLocalPath().isDirectory()) {
        if (updateRootIncrementally(project, workspace, modernVcs, root, updatedFiles, progressIndicator,
            verifiedSnapshot, pendingSnapshot, baselineSnapshot, result)) {
          return;
        }
        if (!ALLOW_UNTRUSTED_ITEMS_LIST_FULL_SCAN) {
          result.declineUnsafeFullScan();
          TfvcHistoryDiagnostics.warn(TFSVcs.LOG,
              "TFVC REST Update Project full REST tree scan disabled; falling back to standard update: root="
                  + TfvcHistoryDiagnostics.pathMarker(root.serverPath)
                  + " reason=TFVC REST items/list has no reliable pagination or completeness contract"
                  + " optInProperty=org.jetbrains.tfsIntegration.update.restUnsafeItemsListFullScan");
          return;
        }
        long rootStarted = TfvcHistoryDiagnostics.start();
        int beforeErrors = result.errors.size();
        int beforeSkippedLocalChanges = result.skippedLocalChanges;
        int beforeSkippedUnverified = result.skippedUnverified;
        int beforeSkippedUnsupported = result.skippedUnsupported;
        int fullScanChangeset = requireLatestRootChangeset(root, result);
        updateRootByDirectoryWatermarks(project, workspace, modernVcs, root, updatedFiles, progressIndicator,
            verifiedSnapshot, pendingSnapshot, baselineSnapshot, result, fullScanChangeset);
        if (result.errors.size() == beforeErrors
            && result.skippedLocalChanges == beforeSkippedLocalChanges
            && result.skippedUnverified == beforeSkippedUnverified
            && result.skippedUnsupported == beforeSkippedUnsupported) {
          baselineSnapshot.record(root, fullScanChangeset);
        }
        TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, rootStarted,
            "TFVC REST Update Project root scan slow: root=" + TfvcHistoryDiagnostics.pathMarker(root.serverPath)
                + " pages=" + result.pages
                + " directoryWatermarkSkips=" + result.directoryWatermarkSkips
                + " directoryWatermarkScans=" + result.directoryWatermarkScans
                + " directoryWatermarkFallbacks=" + result.directoryWatermarkFallbacks
                + " directoryMetadataWorkers=" + result.directoryMetadataWorkers
                + " fullScanRows=" + result.fullScanListRows
                + " scanned=" + result.scanned
                + " downloaded=" + result.downloaded
                + " downloadWorkers=" + result.fileDownloadWorkers
                + " skippedUnsupported=" + result.skippedUnsupported
                + " rejectedOutsideRoot=" + result.rejectedOutsideRoot);
      } else {
        result.pages++;
        List<DownloadRequest> downloads = new ArrayList<DownloadRequest>();
        updateItem(project, workspace, modernVcs, root,
            root.client.getItem(root.serverPath, TfvcVersionDescriptor.latest(), false),
            progressIndicator, verifiedSnapshot, pendingSnapshot, result, downloads);
        downloadAndRecordAll(downloads, modernVcs, updatedFiles, verifiedSnapshot, pendingSnapshot, result);
      }
    } catch (ProcessCanceledException e) {
      throw e;
    } catch (TfvcUnsupportedOperationException e) {
      throw new TfsException("TFVC REST Update Project is not supported by this server.", e);
    } catch (Exception e) {
      throw TfvcPluginExceptionMapper.toTfsException("update local workspace from latest TFVC REST items", e);
    }
  }

  private static void updateRootByDirectoryWatermarks(Project project,
                                                      WorkspaceInfo workspace,
                                                      ModernTfvcVersionControlServer modernVcs,
                                                      RootUpdate root,
                                                      UpdatedFiles updatedFiles,
                                                      ProgressIndicator progressIndicator,
                                                      VerifiedLocalVersionSnapshot verifiedSnapshot,
                                                      PendingStoresSnapshot pendingSnapshot,
                                                      UpdateBaselineSnapshot baselineSnapshot,
                                                      Result result,
                                                      int fullScanChangeset)
      throws IOException, InterruptedException, TfvcException {
    TfvcVersionDescriptor fullScanVersion = TfvcVersionDescriptor.changeset(fullScanChangeset);
    Map<String, List<RestTfvcVerifiedLocalVersionEntry>> serverDeleteCandidates =
        verifiedSnapshot.serverDeleteCandidatesUnderRoot(root);
    List<TfvcItem> immediateItems;
    try {
      immediateItems = listImmediateItems(root, fullScanVersion, result);
    } catch (DirectoryWatermarkPaginationException e) {
      warnDirectoryWatermarkFallback(root, e.getMessage(), result);
      scanFullRoot(project, workspace, modernVcs, root, fullScanVersion, updatedFiles, progressIndicator,
          verifiedSnapshot, pendingSnapshot, serverDeleteCandidates, result);
      reconcileServerDeletedVerifiedFiles(root, serverDeleteCandidates, updatedFiles,
          verifiedSnapshot, pendingSnapshot, result);
      return;
    }
    if (!hasAnyImmediateDirectoryBaseline(root, immediateItems, baselineSnapshot)) {
      int beforeErrors = result.errors.size();
      int beforeSkippedLocalChanges = result.skippedLocalChanges;
      int beforeSkippedUnverified = result.skippedUnverified;
      int beforeSkippedUnsupported = result.skippedUnsupported;
      scanFullRoot(project, workspace, modernVcs, root, fullScanVersion, updatedFiles, progressIndicator,
          verifiedSnapshot, pendingSnapshot, serverDeleteCandidates, result);
      reconcileServerDeletedVerifiedFiles(root, serverDeleteCandidates, updatedFiles,
          verifiedSnapshot, pendingSnapshot, result);
      if (result.errors.size() == beforeErrors
          && result.skippedLocalChanges == beforeSkippedLocalChanges
          && result.skippedUnverified == beforeSkippedUnverified
          && result.skippedUnsupported == beforeSkippedUnsupported) {
        recordImmediateDirectoryBaselines(root, immediateItems, baselineSnapshot, verifiedSnapshot, fullScanChangeset);
      }
      return;
    }
    List<DownloadRequest> downloads = new ArrayList<DownloadRequest>();
    List<DirectoryMetadataScanRequest> childScanRequests = new ArrayList<DirectoryMetadataScanRequest>();
    for (TfvcItem item : immediateItems) {
      ProgressManager.checkCanceled();
      String serverPath = item == null ? null : normalizeServerPath(item.getPath());
      if (serverPath == null || !isUnderOrEqual(serverPath, root.serverPath)) {
        continue;
      }
      if (sameServerPath(serverPath, root.serverPath) && item.isFolder()) {
        continue;
      }
      if (item.isFolder()) {
        RootUpdate childRoot = childRoot(root, serverPath);
        if (childRoot == null) {
          result.skippedUnsupported++;
          continue;
        }
        if (baselineSnapshot.isCurrent(childRoot, result)) {
          result.directoryWatermarkSkips++;
          removeDeleteCandidatesUnderRoot(childRoot, serverDeleteCandidates);
          baselineSnapshot.record(childRoot, fullScanChangeset);
          continue;
        }
        Map<String, List<RestTfvcVerifiedLocalVersionEntry>> childDeleteCandidates =
            extractDeleteCandidatesUnderRoot(childRoot, serverDeleteCandidates);
        childScanRequests.add(new DirectoryMetadataScanRequest(childRoot, childDeleteCandidates));
        continue;
      }
      updateFullScanItem(project, workspace, modernVcs, root, item, updatedFiles, progressIndicator,
          verifiedSnapshot, pendingSnapshot, serverDeleteCandidates, result, downloads);
    }
    List<DirectoryMetadataScan> childScans =
        loadChildDirectoryMetadataInParallel(root, childScanRequests, fullScanVersion, result);
    downloadAndRecordAll(downloads, modernVcs, updatedFiles, verifiedSnapshot, pendingSnapshot, result);
    applyChildDirectoryScans(project, workspace, modernVcs, childScanRequests, childScans, updatedFiles, progressIndicator,
        verifiedSnapshot, pendingSnapshot, baselineSnapshot, result, fullScanChangeset);
    reconcileServerDeletedVerifiedFiles(root, serverDeleteCandidates, updatedFiles,
        verifiedSnapshot, pendingSnapshot, result);
  }

  private static boolean hasAnyImmediateDirectoryBaseline(RootUpdate root,
                                                          List<TfvcItem> immediateItems,
                                                          UpdateBaselineSnapshot baselineSnapshot) {
    for (TfvcItem item : immediateItems) {
      String serverPath = item == null || !item.isFolder() ? null : normalizeServerPath(item.getPath());
      if (serverPath == null
          || sameServerPath(serverPath, root.serverPath)
          || !isUnderOrEqual(serverPath, root.serverPath)) {
        continue;
      }
      RootUpdate childRoot = childRoot(root, serverPath);
      if (childRoot != null && baselineSnapshot.findBaseline(childRoot) != null) {
        return true;
      }
    }
    return false;
  }

  private static void recordImmediateDirectoryBaselines(RootUpdate root,
                                                        List<TfvcItem> immediateItems,
                                                        UpdateBaselineSnapshot baselineSnapshot,
                                                        VerifiedLocalVersionSnapshot verifiedSnapshot,
                                                        int fullScanChangeset) {
    for (TfvcItem item : immediateItems) {
      String serverPath = item == null || !item.isFolder() ? null : normalizeServerPath(item.getPath());
      if (serverPath == null
          || sameServerPath(serverPath, root.serverPath)
          || !isUnderOrEqual(serverPath, root.serverPath)) {
        continue;
      }
      RootUpdate childRoot = childRoot(root, serverPath);
      if (childRoot != null && verifiedSnapshot.hasMarkerUnderRoot(childRoot)) {
        baselineSnapshot.record(childRoot, fullScanChangeset);
      }
    }
  }

  private static List<TfvcItem> listImmediateItems(RootUpdate root,
                                                   TfvcVersionDescriptor fullScanVersion,
                                                   Result result)
      throws IOException, InterruptedException, TfvcException {
    List<TfvcItem> items = new ArrayList<TfvcItem>();
    Page<TfvcItem> page = listItems(root, "OneLevel", fullScanVersion, PageRequest.first(PAGE_SIZE));
    String previousFingerprint = null;
    while (true) {
      result.pages++;
      String fingerprint = itemPageFingerprint(page.getValues());
      if (previousFingerprint != null && previousFingerprint.equals(fingerprint)) {
        throw new DirectoryWatermarkPaginationException(
            "one-level pagination did not advance for root "
            + TfvcHistoryDiagnostics.pathMarker(root.serverPath));
      }
      previousFingerprint = fingerprint;
      items.addAll(page.getValues());
      if (!page.hasMore()) {
        return items;
      }
      if (page.getValues().isEmpty()) {
        throw new DirectoryWatermarkPaginationException(
            "one-level pagination returned an empty continuation for root "
            + TfvcHistoryDiagnostics.pathMarker(root.serverPath));
      }
      page = listItems(root, "OneLevel", fullScanVersion, page.nextRequest());
    }
  }

  private static void warnDirectoryWatermarkFallback(RootUpdate root, String reason, Result result) {
    result.directoryWatermarkFallbacks++;
    TfvcHistoryDiagnostics.warn(TFSVcs.LOG,
        "TFVC REST Update Project directory watermarks refused; falling back to full REST scan: root="
            + TfvcHistoryDiagnostics.pathMarker(root.serverPath)
            + " reason=" + reason
            + " pages=" + result.pages
            + " directoryWatermarkSkips=" + result.directoryWatermarkSkips
            + " directoryWatermarkScans=" + result.directoryWatermarkScans
            + " directoryWatermarkFallbacks=" + result.directoryWatermarkFallbacks
            + " skippedUnsupported=" + result.skippedUnsupported);
  }

  private static void scanFullRoot(Project project,
                                   WorkspaceInfo workspace,
                                   ModernTfvcVersionControlServer modernVcs,
                                   RootUpdate root,
                                   TfvcVersionDescriptor fullScanVersion,
                                   UpdatedFiles updatedFiles,
                                   ProgressIndicator progressIndicator,
                                   VerifiedLocalVersionSnapshot verifiedSnapshot,
                                   PendingStoresSnapshot pendingSnapshot,
                                   Map<String, List<RestTfvcVerifiedLocalVersionEntry>> serverDeleteCandidates,
                                   Result result)
      throws IOException, InterruptedException, TfvcException {
    Page<TfvcItem> page = listItems(root, "Full", fullScanVersion, PageRequest.first(PAGE_SIZE));
    String previousListItemsFingerprint = null;
    while (true) {
      result.pages++;
      result.fullScanListRows += page.getValues().size();
      String fingerprint = itemPageFingerprint(page.getValues());
      if (previousListItemsFingerprint != null && previousListItemsFingerprint.equals(fingerprint)) {
        throw new TfvcException("TFVC REST Update Project listItems pagination did not advance for root "
            + TfvcHistoryDiagnostics.pathMarker(root.serverPath));
      }
      previousListItemsFingerprint = fingerprint;
      applyFullScanItems(project, workspace, modernVcs, root, page.getValues(), updatedFiles, progressIndicator,
          verifiedSnapshot, pendingSnapshot, serverDeleteCandidates, result);
      if (!page.hasMore()) {
        break;
      }
      if (page.getValues().isEmpty()) {
        throw new TfvcException("TFVC REST Update Project listItems pagination returned an empty continuation for root "
            + TfvcHistoryDiagnostics.pathMarker(root.serverPath));
      }
      page = listItems(root, "Full", fullScanVersion, page.nextRequest());
    }
  }

  private static void applyChildDirectoryScans(Project project,
                                               WorkspaceInfo workspace,
                                               ModernTfvcVersionControlServer modernVcs,
                                               List<DirectoryMetadataScanRequest> scanRequests,
                                               List<DirectoryMetadataScan> childScans,
                                               UpdatedFiles updatedFiles,
                                               ProgressIndicator progressIndicator,
                                               VerifiedLocalVersionSnapshot verifiedSnapshot,
                                               PendingStoresSnapshot pendingSnapshot,
                                               UpdateBaselineSnapshot baselineSnapshot,
                                               Result result,
                                               int fullScanChangeset) {
    for (DirectoryMetadataScan scan : childScans) {
      ProgressManager.checkCanceled();
      DirectoryMetadataScanRequest request = scanRequests.get(scan.order);
      RootUpdate childRoot = request.root;
      Map<String, List<RestTfvcVerifiedLocalVersionEntry>> childDeleteCandidates = request.deleteCandidates;
      int beforeErrors = result.errors.size();
      int beforeSkippedLocalChanges = result.skippedLocalChanges;
      int beforeSkippedUnverified = result.skippedUnverified;
      int beforeSkippedUnsupported = result.skippedUnsupported;
      applyFullScanItems(project, workspace, modernVcs, childRoot, scan.items, updatedFiles, progressIndicator,
          verifiedSnapshot, pendingSnapshot, childDeleteCandidates, result);
      reconcileServerDeletedVerifiedFiles(childRoot, childDeleteCandidates, updatedFiles,
          verifiedSnapshot, pendingSnapshot, result);
      result.directoryWatermarkScans++;
      if (result.errors.size() == beforeErrors
          && result.skippedLocalChanges == beforeSkippedLocalChanges
          && result.skippedUnverified == beforeSkippedUnverified
          && result.skippedUnsupported == beforeSkippedUnsupported
          && verifiedSnapshot.hasMarkerUnderRoot(childRoot)) {
        baselineSnapshot.record(childRoot, fullScanChangeset);
      }
    }
  }

  private static void applyFullScanItems(Project project,
                                         WorkspaceInfo workspace,
                                         ModernTfvcVersionControlServer modernVcs,
                                         RootUpdate root,
                                         List<TfvcItem> items,
                                         UpdatedFiles updatedFiles,
                                         ProgressIndicator progressIndicator,
                                         VerifiedLocalVersionSnapshot verifiedSnapshot,
                                         PendingStoresSnapshot pendingSnapshot,
                                         Map<String, List<RestTfvcVerifiedLocalVersionEntry>> serverDeleteCandidates,
                                         Result result) {
    List<DownloadRequest> downloads = new ArrayList<DownloadRequest>();
    for (TfvcItem item : items) {
      ProgressManager.checkCanceled();
      updateFullScanItem(project, workspace, modernVcs, root, item, updatedFiles, progressIndicator,
          verifiedSnapshot, pendingSnapshot, serverDeleteCandidates, result, downloads);
    }
    downloadAndRecordAll(downloads, modernVcs, updatedFiles, verifiedSnapshot, pendingSnapshot, result);
  }

  private static void updateFullScanItem(Project project,
                                         WorkspaceInfo workspace,
                                         ModernTfvcVersionControlServer modernVcs,
                                         RootUpdate root,
                                         TfvcItem item,
                                         UpdatedFiles updatedFiles,
                                         ProgressIndicator progressIndicator,
                                         VerifiedLocalVersionSnapshot verifiedSnapshot,
                                         PendingStoresSnapshot pendingSnapshot,
                                         Map<String, List<RestTfvcVerifiedLocalVersionEntry>> serverDeleteCandidates,
                                         Result result,
                                         List<DownloadRequest> downloads) {
    removeCurrentServerPathFromDeleteCandidates(root, item, serverDeleteCandidates);
    if ((result.scanned & 1023) == 0 && result.scanned > 0) {
      progressIndicator.setText("TFS: scanning latest TFVC items");
      progressIndicator.setText2("Scanned " + result.scanned + " item(s), downloaded " + result.downloaded);
    }
    updateItem(project, workspace, modernVcs, root, item, progressIndicator,
        verifiedSnapshot, pendingSnapshot, result, downloads);
  }

  private static Page<TfvcItem> listItems(RootUpdate root,
                                          String recursionLevel,
                                          TfvcVersionDescriptor version,
                                          PageRequest request)
      throws IOException, InterruptedException, TfvcException {
    long started = TfvcHistoryDiagnostics.start();
    try {
      Page<TfvcItem> page = root.client.listItems(root.serverPath, recursionLevel, version, request);
      TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, started,
          "TFVC REST Update Project listItems slow: root=" + TfvcHistoryDiagnostics.pathMarker(root.serverPath)
              + " recursion=" + recursionLevel
              + " skip=" + request.getSkip()
              + " top=" + request.getTop()
              + " items=" + page.getValues().size()
              + " hasMore=" + page.hasMore());
      return page;
    } catch (IOException e) {
      TfvcHistoryDiagnostics.warn(TFSVcs.LOG,
          "TFVC REST Update Project listItems failed: root=" + TfvcHistoryDiagnostics.pathMarker(root.serverPath)
              + " skip=" + request.getSkip()
              + " top=" + request.getTop()
              + " error=" + e.getClass().getSimpleName()
              + " message=" + e.getMessage());
      throw e;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw e;
    } catch (TfvcException e) {
      TfvcHistoryDiagnostics.warn(TFSVcs.LOG,
          "TFVC REST Update Project listItems failed: root=" + TfvcHistoryDiagnostics.pathMarker(root.serverPath)
              + " skip=" + request.getSkip()
              + " top=" + request.getTop()
              + " error=" + e.getClass().getSimpleName()
              + " message=" + e.getMessage());
      throw e;
    }
  }

  private static List<DirectoryMetadataScan> loadChildDirectoryMetadataInParallel(
      RootUpdate parentRoot,
      List<DirectoryMetadataScanRequest> requests,
      TfvcVersionDescriptor fullScanVersion,
      Result result)
      throws IOException, InterruptedException, TfvcException {
    if (requests.isEmpty()) {
      return Collections.emptyList();
    }
    int workerCount = childDirectoryMetadataWorkerCount(requests.size());
    result.directoryMetadataWorkers = Math.max(result.directoryMetadataWorkers, workerCount);
    if (workerCount <= 1) {
      List<DirectoryMetadataScan> scans = new ArrayList<DirectoryMetadataScan>(requests.size());
      for (int i = 0; i < requests.size(); i++) {
        ProgressManager.checkCanceled();
        DirectoryMetadataScan scan = collectChildDirectoryMetadata(requests.get(i).root, fullScanVersion, i);
        scans.add(scan);
      }
      recordDirectoryMetadataScanStats(scans, result, workerCount);
      return scans;
    }

    long started = TfvcHistoryDiagnostics.start();
    ExecutorService executor = newChildDirectoryMetadataExecutor(workerCount);
    CompletionService<DirectoryMetadataScan> completionService =
        new ExecutorCompletionService<DirectoryMetadataScan>(executor);
    List<Future<DirectoryMetadataScan>> futures =
        new ArrayList<Future<DirectoryMetadataScan>>(requests.size());
    try {
      for (int i = 0; i < requests.size(); i++) {
        ProgressManager.checkCanceled();
        final RootUpdate scanRoot = requests.get(i).root;
        final int order = i;
        futures.add(completionService.submit(new Callable<DirectoryMetadataScan>() {
          @Override
          public DirectoryMetadataScan call() throws IOException, InterruptedException, TfvcException {
            ProgressManager.checkCanceled();
            return collectChildDirectoryMetadata(scanRoot, fullScanVersion, order);
          }
        }));
      }

      List<DirectoryMetadataScan> scans =
          new ArrayList<DirectoryMetadataScan>(Collections.<DirectoryMetadataScan>nCopies(futures.size(), null));
      for (int completed = 0; completed < futures.size(); completed++) {
        DirectoryMetadataScan scan = awaitChildDirectoryMetadata(completionService, futures);
        scans.set(scan.order, scan);
      }
      recordDirectoryMetadataScanStats(scans, result, workerCount);
      String message = "TFVC REST Update Project parallel child metadata scans completed: directories="
          + requests.size()
          + " root=" + TfvcHistoryDiagnostics.pathMarker(parentRoot.serverPath)
          + " workers=" + workerCount
          + " pages=" + totalDirectoryMetadataPages(scans)
          + " rows=" + totalDirectoryMetadataRows(scans);
      TfvcHistoryDiagnostics.info(TFSVcs.LOG, message
          + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
      TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, started, message);
      return scans;
    } catch (ProcessCanceledException e) {
      cancelChildDirectoryMetadata(futures);
      throw e;
    } finally {
      executor.shutdownNow();
    }
  }

  private static DirectoryMetadataScan collectChildDirectoryMetadata(RootUpdate root,
                                                                    TfvcVersionDescriptor fullScanVersion,
                                                                    int order)
      throws IOException, InterruptedException, TfvcException {
    DirectoryMetadataScan scan = new DirectoryMetadataScan(root, order);
    Page<TfvcItem> page = listItems(root, "Full", fullScanVersion, PageRequest.first(PAGE_SIZE));
    String previousFingerprint = null;
    while (true) {
      ProgressManager.checkCanceled();
      scan.pageCount++;
      scan.rowCount += page.getValues().size();
      String fingerprint = itemPageFingerprint(page.getValues());
      if (previousFingerprint != null && previousFingerprint.equals(fingerprint)) {
        throw new TfvcException("TFVC REST Update Project child directory metadata pagination did not advance for root "
            + TfvcHistoryDiagnostics.pathMarker(root.serverPath));
      }
      previousFingerprint = fingerprint;
      scan.items.addAll(page.getValues());
      if (!page.hasMore()) {
        return scan;
      }
      if (page.getValues().isEmpty()) {
        throw new TfvcException(
            "TFVC REST Update Project child directory metadata pagination returned an empty continuation for root "
            + TfvcHistoryDiagnostics.pathMarker(root.serverPath));
      }
      page = listItems(root, "Full", fullScanVersion, page.nextRequest());
    }
  }

  private static DirectoryMetadataScan awaitChildDirectoryMetadata(
      CompletionService<DirectoryMetadataScan> completionService,
      List<Future<DirectoryMetadataScan>> allFutures)
      throws IOException, InterruptedException, TfvcException {
    while (true) {
      ProgressManager.checkCanceled();
      try {
        Future<DirectoryMetadataScan> completed = completionService.poll(250L, TimeUnit.MILLISECONDS);
        if (completed == null) {
          continue;
        }
        return completed.get();
      } catch (InterruptedException e) {
        cancelChildDirectoryMetadata(allFutures);
        Thread.currentThread().interrupt();
        throw e;
      } catch (ExecutionException e) {
        cancelChildDirectoryMetadata(allFutures);
        throwChildDirectoryMetadataFailure(e.getCause());
      } catch (CancellationException e) {
        cancelChildDirectoryMetadata(allFutures);
        throw new ProcessCanceledException(e);
      }
    }
  }

  private static void cancelChildDirectoryMetadata(List<Future<DirectoryMetadataScan>> futures) {
    for (Future<DirectoryMetadataScan> future : futures) {
      future.cancel(true);
    }
  }

  private static void throwChildDirectoryMetadataFailure(Throwable cause)
      throws IOException, InterruptedException, TfvcException {
    if (cause instanceof IOException) {
      throw (IOException)cause;
    }
    if (cause instanceof InterruptedException) {
      Thread.currentThread().interrupt();
      throw (InterruptedException)cause;
    }
    if (cause instanceof TfvcException) {
      throw (TfvcException)cause;
    }
    if (cause instanceof RuntimeException) {
      throw (RuntimeException)cause;
    }
    if (cause instanceof Error) {
      throw (Error)cause;
    }
    throw new TfvcException("TFVC REST Update Project child directory metadata scan failed.", cause);
  }

  private static ExecutorService newChildDirectoryMetadataExecutor(final int workerCount) {
    final AtomicInteger threadCounter = new AtomicInteger();
    return Executors.newFixedThreadPool(workerCount, new ThreadFactory() {
      @Override
      public Thread newThread(Runnable runnable) {
        Thread thread = new Thread(runnable,
            "TFVC REST child metadata " + threadCounter.incrementAndGet() + "/" + workerCount);
        thread.setDaemon(true);
        return thread;
      }
    });
  }

  private static int childDirectoryMetadataWorkerCount(int scanCount) {
    return Math.max(1, Math.min(scanCount, CHILD_DIRECTORY_METADATA_THREAD_COUNT));
  }

  private static void recordDirectoryMetadataScanStats(List<DirectoryMetadataScan> scans,
                                                       Result result,
                                                       int workerCount) {
    result.pages += totalDirectoryMetadataPages(scans);
    result.fullScanListRows += totalDirectoryMetadataRows(scans);
    result.directoryMetadataWorkers = Math.max(result.directoryMetadataWorkers, workerCount);
  }

  private static int totalDirectoryMetadataPages(List<DirectoryMetadataScan> scans) {
    int total = 0;
    for (DirectoryMetadataScan scan : scans) {
      if (scan != null) {
        total += scan.pageCount;
      }
    }
    return total;
  }

  private static int totalDirectoryMetadataRows(List<DirectoryMetadataScan> scans) {
    int total = 0;
    for (DirectoryMetadataScan scan : scans) {
      if (scan != null) {
        total += scan.rowCount;
      }
    }
    return total;
  }

  private static boolean updateRootIncrementally(Project project,
                                                 WorkspaceInfo workspace,
                                                 ModernTfvcVersionControlServer modernVcs,
                                                 RootUpdate root,
                                                 UpdatedFiles updatedFiles,
                                                 ProgressIndicator progressIndicator,
                                                 VerifiedLocalVersionSnapshot verifiedSnapshot,
                                                 PendingStoresSnapshot pendingSnapshot,
                                                 UpdateBaselineSnapshot baselineSnapshot,
                                                 Result result)
      throws IOException, InterruptedException, TfvcException {
    RestTfvcUpdateBaselineEntry baseline = baselineSnapshot.findBaseline(root);
    if (baseline == null || baseline.getLatestChangesetId() <= 0) {
      return false;
    }

    long started = TfvcHistoryDiagnostics.start();
    int baselineChangeset = baseline.getLatestChangesetId();
    int maxChangeset = baselineChangeset;
    Map<String, DeltaChange> deltaByServerPath = new LinkedHashMap<String, DeltaChange>();
    int beforeErrors = result.errors.size();
    int beforeSkippedLocalChanges = result.skippedLocalChanges;
    int beforeSkippedUnverified = result.skippedUnverified;
    int beforeSkippedUnsupported = result.skippedUnsupported;

    int latestAtStart = latestRootChangesetAfterBaseline(root, baselineChangeset, result);
    if (latestAtStart <= baselineChangeset) {
      result.baselineSkips++;
      return true;
    }

    TfvcChangesetQuery query = new TfvcChangesetQuery()
        .itemPath(root.serverPath)
        .fromId(Integer.valueOf(baselineChangeset + 1))
        .toId(Integer.valueOf(latestAtStart))
        .followRenames(Boolean.FALSE)
        .orderBy("id asc");

    Page<TfvcChangesetRef> page;
    try {
      page = listChangesets(root, query, PageRequest.first(CHANGESET_PAGE_SIZE), baselineChangeset);
    } catch (TfvcUnsupportedOperationException e) {
      return false;
    }
    result.baselineChecks++;
    List<Integer> changesetIds = new ArrayList<Integer>();
    int estimatedFullScanPages = verifiedSnapshot.estimatedFullScanPages(root, PAGE_SIZE);
    long nextProgressWarnAtMs = DELTA_PROGRESS_WARN_INTERVAL_MS;
    while (true) {
      int maxChangesetBeforePage = maxChangeset;
      result.deltaChangesetPages++;
      for (TfvcChangesetRef changeset : page.getValues()) {
        ProgressManager.checkCanceled();
        if (changeset == null || changeset.getChangesetId() <= baselineChangeset) {
          continue;
        }
        int changesetId = changeset.getChangesetId();
        if (changesetId > maxChangeset) {
          maxChangeset = changesetId;
        }
        changesetIds.add(Integer.valueOf(changesetId));
        result.deltaChangesets++;
        nextProgressWarnAtMs = warnDeltaProgressIfNeeded(
            root, started, nextProgressWarnAtMs, baselineChangeset, maxChangeset, deltaByServerPath, result);
        if ((result.deltaChangesets & 15) == 0) {
          progressIndicator.setText("TFS: loading changed TFVC paths");
          progressIndicator.setText2("Changesets " + result.deltaChangesets
              + ", changed paths " + deltaByServerPath.size());
        }
      }
      int deltaChangeWorkerCount = deltaChangeWorkerCount(changesetIds.size());
      if (shouldPreferFullScanByCallCost(changesetIds.size(), estimatedFullScanPages, deltaChangeWorkerCount)) {
        warnDeltaFullScanByCallCost(root, started, baselineChangeset, latestAtStart, changesetIds.size(),
            estimatedFullScanPages, deltaChangeWorkerCount, result);
        return false;
      }
      if (!page.hasMore()) {
        break;
      }
      if (maxChangeset <= maxChangesetBeforePage) {
        warnDeltaFallback(root, started, baselineChangeset, maxChangeset, deltaByServerPath, result,
            "delta changeset pagination did not advance");
        return false;
      }
      page = listChangesets(root, query, page.nextRequest(), baselineChangeset);
    }

    if (maxChangeset < latestAtStart) {
      warnDeltaFallback(root, started, baselineChangeset, maxChangeset, deltaByServerPath, result,
          "delta changeset pagination ended before latest snapshot changeset " + latestAtStart);
      return false;
    }

    List<LoadedChangesetChanges> loadedChangesets;
    try {
      loadedChangesets = loadDeltaChangesInParallel(root, changesetIds, result);
    } catch (TfvcUnsupportedOperationException e) {
      return false;
    } catch (DeltaPaginationException e) {
      warnDeltaFallback(root, started, baselineChangeset, maxChangeset, deltaByServerPath, result,
          e.getMessage());
      return false;
    }
    for (LoadedChangesetChanges loadedChangeset : loadedChangesets) {
      ProgressManager.checkCanceled();
      collectDeltaChanges(root, loadedChangeset, deltaByServerPath, result);
    }

    if (deltaByServerPath.isEmpty()) {
      if (result.errors.size() == beforeErrors
          && result.skippedLocalChanges == beforeSkippedLocalChanges
          && result.skippedUnverified == beforeSkippedUnverified
          && result.skippedUnsupported == beforeSkippedUnsupported) {
        baselineSnapshot.record(root, latestAtStart);
        result.baselineSkips++;
      } else {
        warnDeltaFallback(root, started, baselineChangeset, maxChangeset, deltaByServerPath, result,
            "delta contained only unsupported or skipped changes");
        return false;
      }
      TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, started,
          "TFVC REST Update Project delta completed: root=" + TfvcHistoryDiagnostics.pathMarker(root.serverPath)
              + " baseline=" + baselineChangeset
              + " latest=" + latestAtStart
              + " changesets=" + result.deltaChangesets
              + " changedPaths=0");
      return true;
    }

    List<DownloadRequest> downloads = new ArrayList<DownloadRequest>();
    for (DeltaChange delta : deltaByServerPath.values()) {
      ProgressManager.checkCanceled();
      applyDeltaChange(project, workspace, modernVcs, root, delta, updatedFiles, progressIndicator,
          verifiedSnapshot, pendingSnapshot, result, downloads);
    }
    downloadAndRecordAll(downloads, modernVcs, updatedFiles, verifiedSnapshot, pendingSnapshot, result);

    if (maxChangeset > baselineChangeset
        && result.errors.size() == beforeErrors
        && result.skippedLocalChanges == beforeSkippedLocalChanges
        && result.skippedUnverified == beforeSkippedUnverified
        && result.skippedUnsupported == beforeSkippedUnsupported) {
      baselineSnapshot.record(root, latestAtStart);
    }

    String message = "TFVC REST Update Project delta completed: root="
        + TfvcHistoryDiagnostics.pathMarker(root.serverPath)
        + " baseline=" + baselineChangeset
        + " latest=" + latestAtStart
        + " changesets=" + result.deltaChangesets
        + " changesetPages=" + result.deltaChangesetPages
        + " changePages=" + result.deltaChangePages
        + " changeRows=" + result.deltaChangeRows
        + " changeWorkers=" + result.deltaChangeWorkers
        + " changedPaths=" + deltaByServerPath.size()
        + " downloaded=" + result.downloaded
        + " downloadWorkers=" + result.fileDownloadWorkers
        + " deleted=" + result.deleted
        + " stateOnly=" + result.stateOnlyChanges
        + " errors=" + (result.errors.size() - beforeErrors)
        + " skippedLocalChanges=" + (result.skippedLocalChanges - beforeSkippedLocalChanges)
        + " skippedUnverified=" + (result.skippedUnverified - beforeSkippedUnverified)
        + " skippedUnsupported=" + (result.skippedUnsupported - beforeSkippedUnsupported);
    TfvcHistoryDiagnostics.info(TFSVcs.LOG, message
        + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
    TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, started, message);
    return true;
  }

  private static Page<TfvcChangesetRef> listChangesets(RootUpdate root,
                                                       TfvcChangesetQuery query,
                                                       PageRequest request,
                                                       int baselineChangeset)
      throws IOException, InterruptedException, TfvcException {
    long started = TfvcHistoryDiagnostics.start();
    try {
      Page<TfvcChangesetRef> page = root.client.listChangesets(query, request);
      TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, started,
          "TFVC REST Update Project listChangesets slow: root=" + TfvcHistoryDiagnostics.pathMarker(root.serverPath)
              + " baseline=" + baselineChangeset
              + " skip=" + request.getSkip()
              + " top=" + request.getTop()
              + " changesets=" + page.getValues().size()
              + " hasMore=" + page.hasMore());
      return page;
    } catch (IOException e) {
      TfvcHistoryDiagnostics.warn(TFSVcs.LOG,
          "TFVC REST Update Project listChangesets failed: root=" + TfvcHistoryDiagnostics.pathMarker(root.serverPath)
              + " baseline=" + baselineChangeset
              + " skip=" + request.getSkip()
              + " top=" + request.getTop()
              + " error=" + e.getClass().getSimpleName()
              + " message=" + e.getMessage());
      throw e;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw e;
    } catch (TfvcException e) {
      TfvcHistoryDiagnostics.warn(TFSVcs.LOG,
          "TFVC REST Update Project listChangesets failed: root=" + TfvcHistoryDiagnostics.pathMarker(root.serverPath)
              + " baseline=" + baselineChangeset
              + " skip=" + request.getSkip()
              + " top=" + request.getTop()
              + " error=" + e.getClass().getSimpleName()
              + " message=" + e.getMessage());
      throw e;
    }
  }

  private static void warnDeltaFallback(RootUpdate root,
                                        long started,
                                        int baselineChangeset,
                                        int maxChangeset,
                                        Map<String, DeltaChange> deltaByServerPath,
                                        Result result,
                                        String reason) {
    TfvcHistoryDiagnostics.warn(TFSVcs.LOG,
        "TFVC REST Update Project delta refused; falling back to full REST scan: root="
            + TfvcHistoryDiagnostics.pathMarker(root.serverPath)
            + " reason=" + reason
            + " baseline=" + baselineChangeset
            + " latestSeen=" + maxChangeset
            + " changesets=" + result.deltaChangesets
            + " changesetPages=" + result.deltaChangesetPages
            + " changePages=" + result.deltaChangePages
            + " changeRows=" + result.deltaChangeRows
            + " changedPaths=" + deltaByServerPath.size()
            + " skippedUnsupported=" + result.skippedUnsupported
            + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
  }

  private static boolean shouldPreferFullScanByCallCost(int changesetCount,
                                                        int estimatedFullScanPages,
                                                        int deltaChangeWorkerCount) {
    int workerCount = Math.max(1, deltaChangeWorkerCount);
    int estimatedDeltaCallWaves = (changesetCount + workerCount - 1) / workerCount;
    return changesetCount > 0 && (estimatedFullScanPages <= 0 || estimatedDeltaCallWaves > estimatedFullScanPages);
  }

  private static void warnDeltaFullScanByCallCost(RootUpdate root,
                                                  long started,
                                                  int baselineChangeset,
                                                  int latestAtStart,
                                                  int changesetCount,
                                                  int estimatedFullScanPages,
                                                  int deltaChangeWorkerCount,
                                                  Result result) {
    int workerCount = Math.max(1, deltaChangeWorkerCount);
    int estimatedDeltaCallWaves = (changesetCount + workerCount - 1) / workerCount;
    TfvcHistoryDiagnostics.warn(TFSVcs.LOG,
        "TFVC REST Update Project delta switched to full REST scan by remote-call estimate: root="
            + TfvcHistoryDiagnostics.pathMarker(root.serverPath)
            + " baseline=" + baselineChangeset
            + " latest=" + latestAtStart
            + " changesets=" + changesetCount
            + " estimatedFullScanPages=" + estimatedFullScanPages
            + " deltaChangeWorkers=" + workerCount
            + " estimatedDeltaCallWaves=" + estimatedDeltaCallWaves
            + " changesetPages=" + result.deltaChangesetPages
            + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
  }

  private static long warnDeltaProgressIfNeeded(RootUpdate root,
                                                long started,
                                                long nextProgressWarnAtMs,
                                                int baselineChangeset,
                                                int maxChangeset,
                                                Map<String, DeltaChange> deltaByServerPath,
                                                Result result) {
    long elapsedMs = TfvcHistoryDiagnostics.elapsedMillis(started);
    if (elapsedMs < nextProgressWarnAtMs) {
      return nextProgressWarnAtMs;
    }
    TfvcHistoryDiagnostics.warn(TFSVcs.LOG,
        "TFVC REST Update Project delta still running: root=" + TfvcHistoryDiagnostics.pathMarker(root.serverPath)
            + " baseline=" + baselineChangeset
            + " latestSeen=" + maxChangeset
            + " changesets=" + result.deltaChangesets
            + " changesetPages=" + result.deltaChangesetPages
            + " changedPaths=" + deltaByServerPath.size()
            + " elapsedMs=" + elapsedMs);
    long next = nextProgressWarnAtMs;
    while (elapsedMs >= next) {
      next += DELTA_PROGRESS_WARN_INTERVAL_MS;
    }
    return next;
  }

  private static void collectDeltaChanges(RootUpdate root,
                                          LoadedChangesetChanges loadedChangeset,
                                          Map<String, DeltaChange> deltaByServerPath,
                                          Result result) {
    int changesetId = loadedChangeset.changesetId;
    for (TfvcChange change : loadedChangeset.changes) {
      ProgressManager.checkCanceled();
      if (change == null) {
        continue;
      }
      TfvcItem item = change.getItem();
      TfvcItem source = change.getSourceServerItem();
      if (isRenameChange(change) && source != null) {
        addDeltaDelete(root, source, changesetId, deltaByServerPath, result);
      }
      if (isDeleteChange(change)) {
        addDeltaDelete(root, item, changesetId, deltaByServerPath, result);
      } else {
        addDeltaUpsert(root, item, changesetId, deltaByServerPath, result);
      }
    }
  }

  private static List<LoadedChangesetChanges> loadDeltaChangesInParallel(RootUpdate root,
                                                                         List<Integer> changesetIds,
                                                                         Result result)
      throws IOException, InterruptedException, TfvcException, DeltaPaginationException {
    if (changesetIds.isEmpty()) {
      return Collections.emptyList();
    }
    int workerCount = deltaChangeWorkerCount(changesetIds.size());
    result.deltaChangeWorkers = Math.max(result.deltaChangeWorkers, workerCount);
    if (workerCount <= 1) {
      List<LoadedChangesetChanges> loaded = new ArrayList<LoadedChangesetChanges>(changesetIds.size());
      for (int i = 0; i < changesetIds.size(); i++) {
        Integer changesetId = changesetIds.get(i);
        ProgressManager.checkCanceled();
        LoadedChangesetChanges changes = loadChangesetChanges(root.client, changesetId.intValue(), i);
        result.deltaChangePages += changes.pageCount;
        result.deltaChangeRows += changes.rowCount;
        loaded.add(changes);
      }
      return loaded;
    }

    long started = TfvcHistoryDiagnostics.start();
    ExecutorService executor = newDeltaChangeExecutor(workerCount);
    CompletionService<LoadedChangesetChanges> completionService =
        new ExecutorCompletionService<LoadedChangesetChanges>(executor);
    List<Future<LoadedChangesetChanges>> futures =
        new ArrayList<Future<LoadedChangesetChanges>>(changesetIds.size());
    try {
      for (int i = 0; i < changesetIds.size(); i++) {
        Integer changesetId = changesetIds.get(i);
        ProgressManager.checkCanceled();
        final int id = changesetId.intValue();
        final int order = i;
        futures.add(completionService.submit(new Callable<LoadedChangesetChanges>() {
          @Override
          public LoadedChangesetChanges call()
              throws IOException, InterruptedException, TfvcException, DeltaPaginationException {
            ProgressManager.checkCanceled();
            return loadChangesetChanges(root.client, id, order);
          }
        }));
      }

      List<LoadedChangesetChanges> loaded =
          new ArrayList<LoadedChangesetChanges>(Collections.<LoadedChangesetChanges>nCopies(futures.size(), null));
      for (int completed = 0; completed < futures.size(); completed++) {
        LoadedChangesetChanges changes = awaitDeltaChanges(completionService, futures);
        result.deltaChangePages += changes.pageCount;
        result.deltaChangeRows += changes.rowCount;
        loaded.set(changes.order, changes);
      }
      String message = "TFVC REST Update Project parallel delta changes loaded: root="
          + TfvcHistoryDiagnostics.pathMarker(root.serverPath)
          + " changesets=" + changesetIds.size()
          + " workers=" + workerCount
          + " changePages=" + result.deltaChangePages
          + " changeRows=" + result.deltaChangeRows;
      TfvcHistoryDiagnostics.info(TFSVcs.LOG, message
          + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
      TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, started, message);
      return loaded;
    } catch (ProcessCanceledException e) {
      cancelDeltaChanges(futures);
      throw e;
    } finally {
      executor.shutdownNow();
    }
  }

  private static LoadedChangesetChanges awaitDeltaChanges(CompletionService<LoadedChangesetChanges> completionService,
                                                          List<Future<LoadedChangesetChanges>> allFutures)
      throws IOException, InterruptedException, TfvcException, DeltaPaginationException {
    while (true) {
      ProgressManager.checkCanceled();
      try {
        Future<LoadedChangesetChanges> completed = completionService.poll(250L, TimeUnit.MILLISECONDS);
        if (completed == null) {
          continue;
        }
        return completed.get();
      } catch (InterruptedException e) {
        cancelDeltaChanges(allFutures);
        Thread.currentThread().interrupt();
        throw e;
      } catch (ExecutionException e) {
        cancelDeltaChanges(allFutures);
        throwDeltaLoadFailure(e.getCause());
      } catch (CancellationException e) {
        cancelDeltaChanges(allFutures);
        throw new ProcessCanceledException(e);
      }
    }
  }

  private static void cancelDeltaChanges(List<Future<LoadedChangesetChanges>> futures) {
    for (Future<LoadedChangesetChanges> future : futures) {
      future.cancel(true);
    }
  }

  private static void throwDeltaLoadFailure(Throwable cause)
      throws IOException, InterruptedException, TfvcException, DeltaPaginationException {
    if (cause instanceof IOException) {
      throw (IOException)cause;
    }
    if (cause instanceof InterruptedException) {
      Thread.currentThread().interrupt();
      throw (InterruptedException)cause;
    }
    if (cause instanceof DeltaPaginationException) {
      throw (DeltaPaginationException)cause;
    }
    if (cause instanceof TfvcException) {
      throw (TfvcException)cause;
    }
    if (cause instanceof RuntimeException) {
      throw (RuntimeException)cause;
    }
    if (cause instanceof Error) {
      throw (Error)cause;
    }
    throw new TfvcException("TFVC REST Update Project delta change loading failed.", cause);
  }

  private static ExecutorService newDeltaChangeExecutor(final int workerCount) {
    final AtomicInteger threadCounter = new AtomicInteger();
    return Executors.newFixedThreadPool(workerCount, new ThreadFactory() {
      @Override
      public Thread newThread(Runnable runnable) {
        Thread thread = new Thread(runnable,
            "TFVC REST delta changes " + threadCounter.incrementAndGet() + "/" + workerCount);
        thread.setDaemon(true);
        return thread;
      }
    });
  }

  private static int deltaChangeWorkerCount(int changesetCount) {
    return Math.max(1, Math.min(changesetCount, DELTA_CHANGE_THREAD_COUNT));
  }

  private static LoadedChangesetChanges loadChangesetChanges(TfvcClient client, int changesetId, int order)
      throws IOException, InterruptedException, TfvcException, DeltaPaginationException {
    LoadedChangesetChanges result = new LoadedChangesetChanges(changesetId, order);
    try {
      PageRequest request = PageRequest.first(CHANGE_PAGE_SIZE);
      Page<TfvcChange> page = getChangesetChanges(client, changesetId, request);
      String previousFingerprint = null;
      while (true) {
        result.pageCount++;
        result.rowCount += page.getValues().size();
        String fingerprint = changePageFingerprint(page.getValues());
        if (previousFingerprint != null && previousFingerprint.equals(fingerprint)) {
          throw new DeltaPaginationException(
              "delta changeset changes pagination did not advance for changeset " + changesetId);
        }
        previousFingerprint = fingerprint;
        result.changes.addAll(page.getValues());
        if (!page.hasMore()) {
          return result;
        }
        page = getChangesetChanges(client, changesetId, page.nextRequest());
      }
    } catch (TfvcUnsupportedOperationException e) {
      TfvcChangeset changeset = client.getChangeset(changesetId, CHANGESET_EMBEDDED_CHANGE_LIMIT, false, true);
      if (changeset.hasMoreChanges()) {
        throw new TfvcUnsupportedOperationException(
            "TFVC changeset changes REST endpoint is required for changeset " + changesetId
                + " because embedded changes were truncated.");
      }
      result.rowCount += changeset.getChanges().size();
      result.changes.addAll(changeset.getChanges());
      return result;
    }
  }

  private static String changePageFingerprint(List<TfvcChange> changes) {
    if (changes == null || changes.isEmpty()) {
      return "empty";
    }
    StringBuilder builder = new StringBuilder();
    for (TfvcChange change : changes) {
      if (change == null) {
        builder.append("null;");
        continue;
      }
      builder.append(change.getChangeType()).append('|');
      appendItemFingerprint(builder, change.getItem());
      builder.append("<-");
      appendItemFingerprint(builder, change.getSourceServerItem());
      builder.append(';');
    }
    return builder.toString();
  }

  private static String itemPageFingerprint(List<TfvcItem> items) {
    if (items == null || items.isEmpty()) {
      return "empty";
    }
    StringBuilder builder = new StringBuilder();
    for (TfvcItem item : items) {
      appendItemFingerprint(builder, item);
      builder.append(';');
    }
    return builder.toString();
  }

  private static void appendItemFingerprint(StringBuilder builder, TfvcItem item) {
    if (item == null) {
      builder.append("null");
      return;
    }
    builder.append(item.getItemId())
        .append('@')
        .append(item.getVersion())
        .append(':')
        .append(normalizeServerPath(item.getPath()));
  }

  private static Page<TfvcChange> getChangesetChanges(TfvcClient client,
                                                      int changesetId,
                                                      PageRequest request)
      throws IOException, InterruptedException, TfvcException {
    long started = TfvcHistoryDiagnostics.start();
    try {
      Page<TfvcChange> page = client.getChangesetChanges(changesetId, request);
      TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, started,
          "TFVC REST Update Project getChangesetChanges slow: changeset=" + changesetId
              + " skip=" + request.getSkip()
              + " top=" + request.getTop()
              + " changes=" + page.getValues().size()
              + " hasMore=" + page.hasMore());
      return page;
    } catch (IOException e) {
      TfvcHistoryDiagnostics.warn(TFSVcs.LOG,
          "TFVC REST Update Project getChangesetChanges failed: changeset=" + changesetId
              + " skip=" + request.getSkip()
              + " top=" + request.getTop()
              + " error=" + e.getClass().getSimpleName()
              + " message=" + e.getMessage());
      throw e;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw e;
    } catch (TfvcException e) {
      TfvcHistoryDiagnostics.warn(TFSVcs.LOG,
          "TFVC REST Update Project getChangesetChanges failed: changeset=" + changesetId
              + " skip=" + request.getSkip()
              + " top=" + request.getTop()
              + " error=" + e.getClass().getSimpleName()
              + " message=" + e.getMessage());
      throw e;
    }
  }

  private static void addDeltaUpsert(RootUpdate root,
                                     TfvcItem item,
                                     int changesetId,
                                     Map<String, DeltaChange> deltaByServerPath,
                                     Result result) {
    String serverPath = item == null ? null : normalizeServerPath(item.getPath());
    if (serverPath == null || !isUnderOrEqual(serverPath, root.serverPath)) {
      return;
    }
    if (item.isFolder()) {
      result.skippedUnsupported++;
      return;
    }
    if (item.getVersion() <= 0) {
      result.skippedUnsupported++;
      return;
    }
    deltaByServerPath.put(serverPath.toLowerCase(Locale.ROOT),
        new DeltaChange(serverPath, item, false, changesetId));
    result.deltaPaths = deltaByServerPath.size();
  }

  private static void addDeltaDelete(RootUpdate root,
                                     TfvcItem item,
                                     int changesetId,
                                     Map<String, DeltaChange> deltaByServerPath,
                                     Result result) {
    String serverPath = item == null ? null : normalizeServerPath(item.getPath());
    if (serverPath == null || !isUnderOrEqual(serverPath, root.serverPath)) {
      return;
    }
    if (item.isFolder()) {
      result.skippedUnsupported++;
      return;
    }
    deltaByServerPath.put(serverPath.toLowerCase(Locale.ROOT),
        new DeltaChange(serverPath, item, true, changesetId));
    result.deltaPaths = deltaByServerPath.size();
  }

  private static void applyDeltaChange(Project project,
                                       WorkspaceInfo workspace,
                                       ModernTfvcVersionControlServer modernVcs,
                                       RootUpdate root,
                                       DeltaChange delta,
                                       UpdatedFiles updatedFiles,
                                       ProgressIndicator progressIndicator,
                                       VerifiedLocalVersionSnapshot verifiedSnapshot,
                                       PendingStoresSnapshot pendingSnapshot,
                                       Result result,
                                       List<DownloadRequest> downloads) {
    if (delta == null) {
      return;
    }
    if (delta.delete) {
      deleteLocalItem(root, delta, updatedFiles, verifiedSnapshot, pendingSnapshot, result);
      return;
    }
    updateItem(project, workspace, modernVcs, root, delta.item, progressIndicator,
        verifiedSnapshot, pendingSnapshot, result, downloads);
  }

  private static void deleteLocalItem(RootUpdate root,
                                      DeltaChange delta,
                                      UpdatedFiles updatedFiles,
                                      VerifiedLocalVersionSnapshot verifiedSnapshot,
                                      PendingStoresSnapshot pendingSnapshot,
                                      Result result) {
    FilePath localPath = localPath(root, delta.serverPath, false);
    File localFile = localPath.getIOFile();
    try {
      if (pendingSnapshot.contains(localPath)) {
        result.skippedLocalChanges++;
        return;
      }
      if (!localFile.exists()) {
        verifiedSnapshot.remove(localPath);
        pendingSnapshot.remove(localPath);
        result.markStateOnly(localPath);
        return;
      }
      if (!localFile.isFile()) {
        result.skippedUnsupported++;
        return;
      }
      RestTfvcVerifiedLocalVersionEntry marker = verifiedSnapshot.findMarker(localPath, delta.serverPath);
      if (marker == null) {
        result.skippedUnverified++;
        return;
      }
      if (!verifiedSnapshot.matchesCurrentLocalContent(marker, localPath)) {
        result.skippedLocalChanges++;
        return;
      }
      if (!localFile.canWrite()) {
        localFile.setWritable(true);
      }
      if (!FileUtil.delete(localFile)) {
        result.errors.add(new VcsException("Cannot delete local TFVC file updated as deleted on server: "
            + localPath.getPath()));
        return;
      }
      verifiedSnapshot.remove(localPath);
      pendingSnapshot.remove(localPath);
      result.deleted++;
      result.refreshPaths.add(localPath);
      addRemovedFile(updatedFiles, localPath, delta.changesetId);
    } catch (ProcessCanceledException e) {
      throw e;
    } catch (Exception e) {
      TfvcHistoryDiagnostics.warn(TFSVcs.LOG, "TFVC REST Update Project delete failed: "
          + TfvcHistoryDiagnostics.pathMarker(delta.serverPath)
          + " local=" + TfvcHistoryDiagnostics.pathMarker(localPath.getPath())
          + " changeset=" + delta.changesetId
          + " error=" + e.getClass().getSimpleName()
          + " message=" + e.getMessage());
      result.errors.add(new VcsException(e));
    }
  }

  private static void reconcileServerDeletedVerifiedFiles(RootUpdate root,
                                                          Map<String, List<RestTfvcVerifiedLocalVersionEntry>> deleteCandidates,
                                                          UpdatedFiles updatedFiles,
                                                          VerifiedLocalVersionSnapshot verifiedSnapshot,
                                                          PendingStoresSnapshot pendingSnapshot,
                                                          Result result) {
    for (List<RestTfvcVerifiedLocalVersionEntry> candidates : deleteCandidates.values()) {
      for (RestTfvcVerifiedLocalVersionEntry marker : candidates) {
        ProgressManager.checkCanceled();
        if (marker == null) {
          continue;
        }
        deleteLocalVerifiedFile(root, marker, updatedFiles, verifiedSnapshot, pendingSnapshot, result);
      }
    }
  }

  private static void deleteLocalVerifiedFile(RootUpdate root,
                                              RestTfvcVerifiedLocalVersionEntry marker,
                                              UpdatedFiles updatedFiles,
                                              VerifiedLocalVersionSnapshot verifiedSnapshot,
                                              PendingStoresSnapshot pendingSnapshot,
                                              Result result) {
    FilePath localPath = VcsUtil.getFilePath(marker.getLocalPath(), false);
    File localFile = localPath.getIOFile();
    try {
      if (pendingSnapshot.contains(localPath)) {
        result.skippedLocalChanges++;
        return;
      }
      if (!localFile.exists()) {
        verifiedSnapshot.remove(localPath);
        pendingSnapshot.remove(localPath);
        result.markStateOnly(localPath);
        return;
      }
      if (!localFile.isFile()) {
        result.skippedUnsupported++;
        return;
      }
      if (!verifiedSnapshot.matchesCurrentLocalContent(marker, localPath)) {
        result.skippedLocalChanges++;
        return;
      }
      if (!localFile.canWrite()) {
        localFile.setWritable(true);
      }
      if (!FileUtil.delete(localFile)) {
        result.errors.add(new VcsException("Cannot delete local TFVC file that no longer exists on server: "
            + localPath.getPath()));
        return;
      }
      verifiedSnapshot.remove(localPath);
      pendingSnapshot.remove(localPath);
      result.deleted++;
      result.refreshPaths.add(localPath);
      addRemovedFile(updatedFiles, localPath, marker.getChangesetId());
    } catch (ProcessCanceledException e) {
      throw e;
    } catch (Exception e) {
      TfvcHistoryDiagnostics.warn(TFSVcs.LOG, "TFVC REST Update Project verified delete reconciliation failed: "
          + TfvcHistoryDiagnostics.pathMarker(marker.getServerPath())
          + " local=" + TfvcHistoryDiagnostics.pathMarker(localPath.getPath())
          + " error=" + e.getClass().getSimpleName()
          + " message=" + e.getMessage());
      result.errors.add(new VcsException(e));
    }
  }

  private static void updateItem(Project project,
                                 WorkspaceInfo workspace,
                                 ModernTfvcVersionControlServer modernVcs,
                                 RootUpdate root,
                                 TfvcItem item,
                                 ProgressIndicator progressIndicator,
                                 VerifiedLocalVersionSnapshot verifiedSnapshot,
                                 PendingStoresSnapshot pendingSnapshot,
                                 Result result,
                                 List<DownloadRequest> downloads) {
    if (item == null || item.isFolder()) {
      return;
    }
    String serverPath = normalizeServerPath(item.getPath());
    if (serverPath == null || !isUnderOrEqual(serverPath, root.serverPath)) {
      result.rejectedOutsideRoot++;
      return;
    }
    if (item.getVersion() <= 0) {
      result.skippedUnsupported++;
      return;
    }

    FilePath localPath = localPath(root, serverPath, false);
    File localFile = localPath.getIOFile();
    boolean existedBefore = localFile.exists();
    result.scanned++;
    if ((result.scanned & 255) == 0) {
      progressIndicator.setText2(localPath.getPresentableUrl());
    }

    try {
      if (pendingSnapshot.contains(localPath)) {
        result.skippedLocalChanges++;
        return;
      }
      if (existedBefore) {
        if (!localFile.isFile()) {
          result.skippedLocalChanges++;
          return;
        }
        RestTfvcVerifiedLocalVersionEntry marker = verifiedSnapshot.findMarker(localPath, serverPath);
        if (marker == null) {
          result.skippedUnverified++;
          return;
        }
        if (sameItem(marker, item) && marker.getLocalVersion() >= item.getVersion()) {
          modernVcs.rememberRestItemPath(item, serverPath);
          result.unchanged++;
          return;
        }
        if (!verifiedSnapshot.matchesCurrentLocalContent(marker, localPath)) {
          result.skippedLocalChanges++;
          return;
        }
        if (tryPromoteSameServerContent(marker, localPath, serverPath, item, verifiedSnapshot, pendingSnapshot)) {
          modernVcs.rememberRestItemPath(item, serverPath);
          result.markStateOnly(localPath);
          result.unchanged++;
          return;
        }
      }

      downloads.add(new DownloadRequest(root.client, serverPath, localPath, item, existedBefore));
    } catch (ProcessCanceledException e) {
      throw e;
    } catch (Exception e) {
      TfvcHistoryDiagnostics.warn(TFSVcs.LOG, "TFVC REST Update Project item failed: "
          + TfvcHistoryDiagnostics.pathMarker(serverPath)
          + " local=" + TfvcHistoryDiagnostics.pathMarker(localPath.getPath())
          + " version=" + item.getVersion()
          + " error=" + e.getClass().getSimpleName()
          + " message=" + e.getMessage());
      result.errors.add(new VcsException(e));
    }
  }

  private static void downloadAndRecordAll(List<DownloadRequest> downloads,
                                           ModernTfvcVersionControlServer modernVcs,
                                           UpdatedFiles updatedFiles,
                                           VerifiedLocalVersionSnapshot verifiedSnapshot,
                                           PendingStoresSnapshot pendingSnapshot,
                                           Result result) {
    if (downloads.isEmpty()) {
      return;
    }
    List<DownloadRequest> uniqueDownloads = uniqueDownloadRequests(downloads);
    List<DownloadedFile> downloadedFiles = loadFileDownloadsInParallel(uniqueDownloads, result);
    recordDownloadedFilesSerially(downloadedFiles, modernVcs, updatedFiles, verifiedSnapshot, pendingSnapshot, result);
  }

  private static List<DownloadRequest> uniqueDownloadRequests(List<DownloadRequest> downloads) {
    if (downloads.size() <= 1) {
      return downloads;
    }
    Map<String, DownloadRequest> byLocalPath = new LinkedHashMap<String, DownloadRequest>();
    for (DownloadRequest request : downloads) {
      byLocalPath.put(localKey(request.localPath.getPath()), request);
    }
    if (byLocalPath.size() == downloads.size()) {
      return downloads;
    }
    return new ArrayList<DownloadRequest>(byLocalPath.values());
  }

  private static List<DownloadedFile> loadFileDownloadsInParallel(List<DownloadRequest> downloads, Result result) {
    int workerCount = fileDownloadWorkerCount(downloads.size());
    result.fileDownloadWorkers = Math.max(result.fileDownloadWorkers, workerCount);
    if (workerCount <= 1) {
      List<DownloadedFile> downloaded = new ArrayList<DownloadedFile>(downloads.size());
      for (int i = 0; i < downloads.size(); i++) {
        ProgressManager.checkCanceled();
        downloaded.add(downloadFile(downloads.get(i), i));
      }
      return downloaded;
    }

    long started = TfvcHistoryDiagnostics.start();
    ExecutorService executor = newFileDownloadExecutor(workerCount);
    CompletionService<DownloadedFile> completionService =
        new ExecutorCompletionService<DownloadedFile>(executor);
    List<Future<DownloadedFile>> futures = new ArrayList<Future<DownloadedFile>>(downloads.size());
    try {
      for (int i = 0; i < downloads.size(); i++) {
        ProgressManager.checkCanceled();
        final DownloadRequest request = downloads.get(i);
        final int order = i;
        futures.add(completionService.submit(new Callable<DownloadedFile>() {
          @Override
          public DownloadedFile call() {
            ProgressManager.checkCanceled();
            return downloadFile(request, order);
          }
        }));
      }

      List<DownloadedFile> downloaded =
          new ArrayList<DownloadedFile>(Collections.<DownloadedFile>nCopies(futures.size(), null));
      for (int completed = 0; completed < futures.size(); completed++) {
        DownloadedFile file = awaitFileDownload(completionService, futures);
        downloaded.set(file.order, file);
      }
      String message = "TFVC REST Update Project parallel file downloads completed: files=" + downloads.size()
          + " workers=" + workerCount
          + " failures=" + failedDownloadCount(downloaded);
      TfvcHistoryDiagnostics.info(TFSVcs.LOG, message
          + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
      TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, started, message);
      return downloaded;
    } catch (ProcessCanceledException e) {
      cancelFileDownloads(futures);
      throw e;
    } finally {
      executor.shutdownNow();
    }
  }

  private static DownloadedFile awaitFileDownload(CompletionService<DownloadedFile> completionService,
                                                  List<Future<DownloadedFile>> allFutures) {
    while (true) {
      ProgressManager.checkCanceled();
      try {
        Future<DownloadedFile> completed = completionService.poll(250L, TimeUnit.MILLISECONDS);
        if (completed == null) {
          continue;
        }
        return completed.get();
      } catch (InterruptedException e) {
        cancelFileDownloads(allFutures);
        Thread.currentThread().interrupt();
        throw new ProcessCanceledException(e);
      } catch (ExecutionException e) {
        cancelFileDownloads(allFutures);
        throwFileDownloadFailure(e.getCause());
      } catch (CancellationException e) {
        cancelFileDownloads(allFutures);
        throw new ProcessCanceledException(e);
      }
    }
  }

  private static void cancelFileDownloads(List<Future<DownloadedFile>> futures) {
    for (Future<DownloadedFile> future : futures) {
      future.cancel(true);
    }
  }

  private static void throwFileDownloadFailure(Throwable cause) {
    if (cause instanceof ProcessCanceledException) {
      throw (ProcessCanceledException)cause;
    }
    if (cause instanceof RuntimeException) {
      throw (RuntimeException)cause;
    }
    if (cause instanceof Error) {
      throw (Error)cause;
    }
    throw new RuntimeException("TFVC REST Update Project file download worker failed.", cause);
  }

  private static int failedDownloadCount(List<DownloadedFile> downloaded) {
    int count = 0;
    for (DownloadedFile file : downloaded) {
      if (file != null && file.failure != null) {
        count++;
      }
    }
    return count;
  }

  private static ExecutorService newFileDownloadExecutor(final int workerCount) {
    final AtomicInteger threadCounter = new AtomicInteger();
    return Executors.newFixedThreadPool(workerCount, new ThreadFactory() {
      @Override
      public Thread newThread(Runnable runnable) {
        Thread thread = new Thread(runnable,
            "TFVC REST file download " + threadCounter.incrementAndGet() + "/" + workerCount);
        thread.setDaemon(true);
        return thread;
      }
    });
  }

  private static int fileDownloadWorkerCount(int downloadCount) {
    return Math.max(1, Math.min(downloadCount, FILE_DOWNLOAD_THREAD_COUNT));
  }

  private static DownloadedFile downloadFile(DownloadRequest request, int order) {
    try {
      File localFile = request.localPath.getIOFile();
      File parent = localFile.getParentFile();
      if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.exists()) {
        throw new IOException("Cannot create folder '" + parent.getPath() + "'");
      }

      DigestingOutputStream digestStream = downloadFileContent(request, localFile);
      localFile.setReadOnly();
      return DownloadedFile.success(order, request, digestStream.getByteCount(), digestStream.sha256());
    } catch (ProcessCanceledException e) {
      throw e;
    } catch (Error e) {
      throw e;
    } catch (Exception e) {
      return DownloadedFile.failure(order, request, e);
    }
  }

  private static DigestingOutputStream downloadFileContent(final DownloadRequest request, File localFile)
      throws IOException, TfsException {
    final DigestingOutputStream[] digestHolder = new DigestingOutputStream[1];
    TfsFileUtil.setFileContent(localFile, new TfsFileUtil.ContentWriter() {
      public void write(OutputStream outputStream) throws TfsException {
        try {
          int changesetId = request.item.getVersion();
          DigestingOutputStream digestStream = new DigestingOutputStream(outputStream);
          digestHolder[0] = digestStream;
          request.client.downloadItemContent(
              request.serverPath,
              TfvcVersionDescriptor.changeset(changesetId),
              digestStream);
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
          throw TfvcPluginExceptionMapper.toTfsException("download TFVC item content", e);
        } catch (IOException e) {
          throw TfvcPluginExceptionMapper.toTfsException("download TFVC item content", e);
        } catch (TfvcException e) {
          throw TfvcPluginExceptionMapper.toTfsException("download TFVC item content", e);
        }
      }
    });

    DigestingOutputStream digestStream = digestHolder[0];
    if (digestStream == null) {
      throw new IOException("TFVC item download did not write content for '" + request.localPath.getPath() + "'");
    }
    return digestStream;
  }

  private static void recordDownloadedFilesSerially(List<DownloadedFile> downloadedFiles,
                                                    ModernTfvcVersionControlServer modernVcs,
                                                    UpdatedFiles updatedFiles,
                                                    VerifiedLocalVersionSnapshot verifiedSnapshot,
                                                    PendingStoresSnapshot pendingSnapshot,
                                                    Result result) {
    for (DownloadedFile downloaded : downloadedFiles) {
      ProgressManager.checkCanceled();
      if (downloaded == null) {
        continue;
      }
      DownloadRequest request = downloaded.request;
      if (downloaded.failure != null) {
        recordDownloadFailure(downloaded, result);
        continue;
      }
      if (verifiedSnapshot.recordCurrentFile(
          request.localPath,
          request.serverPath,
          request.item,
          downloaded.byteCount,
          downloaded.sha256)) {
        pendingSnapshot.remove(request.localPath);
      }
      modernVcs.rememberRestItemPath(request.item, request.serverPath);
      result.downloaded++;
      result.refreshPaths.add(request.localPath);
      addUpdatedFile(updatedFiles, request.localPath, request.item.getVersion(), request.existedBefore);
    }
  }

  private static void recordDownloadFailure(DownloadedFile downloaded, Result result) {
    DownloadRequest request = downloaded.request;
    Throwable failure = downloaded.failure;
    TfvcHistoryDiagnostics.warn(TFSVcs.LOG, "TFVC REST Update Project item failed: "
        + TfvcHistoryDiagnostics.pathMarker(request.serverPath)
        + " local=" + TfvcHistoryDiagnostics.pathMarker(request.localPath.getPath())
        + " version=" + request.item.getVersion()
        + " error=" + failure.getClass().getSimpleName()
        + " message=" + failure.getMessage());
    result.errors.add(failure instanceof VcsException
        ? (VcsException)failure
        : new VcsException(failure));
  }

  private static void addUpdatedFile(UpdatedFiles updatedFiles, FilePath localPath, int revision, boolean existedBefore) {
    updatedFiles.getGroupById(existedBefore ? "UPDATED" : "CREATED").add(
        localPath.getPath(),
        TFSVcs.getKey(),
        new TfsRevisionNumber(revision));
  }

  private static void addRemovedFile(UpdatedFiles updatedFiles, FilePath localPath, int revision) {
    updatedFiles.getGroupById("REMOVED_FROM_REPOSITORY").add(
        localPath.getPath(),
        TFSVcs.getKey(),
        revision > 0 ? new TfsRevisionNumber(revision) : null);
  }

  private static boolean tryPromoteSameServerContent(RestTfvcVerifiedLocalVersionEntry marker,
                                                     FilePath localPath,
                                                     String serverPath,
                                                     TfvcItem item,
                                                     VerifiedLocalVersionSnapshot verifiedSnapshot,
                                                     PendingStoresSnapshot pendingSnapshot) {
    if (!sameItem(marker, item)
        || !sameServerPath(marker.getServerPath(), serverPath)
        || !sameNonBlankText(marker.getServerHashValue(), item.getHashValue())
        || !sameOptionalLength(marker.getFileLength(), item.getSize())
        || !RestTfvcVerifiedLocalVersionStore.matchesCurrentLocalContentStrict(marker, localPath)) {
      return false;
    }
    if (verifiedSnapshot.recordExistingVerifiedFile(localPath, serverPath, item, marker)) {
      pendingSnapshot.remove(localPath);
      return true;
    }
    return false;
  }

  private static boolean sameNonBlankText(String left, String right) {
    return left != null
        && right != null
        && !left.trim().isEmpty()
        && !right.trim().isEmpty()
        && left.trim().equalsIgnoreCase(right.trim());
  }

  private static boolean sameOptionalLength(long markerLength, Long itemLength) {
    return itemLength == null || itemLength.longValue() == markerLength;
  }

  private static void removeCurrentServerPathFromDeleteCandidates(RootUpdate root,
                                                                  TfvcItem item,
                                                                  Map<String, List<RestTfvcVerifiedLocalVersionEntry>> candidates) {
    if (root == null || item == null || item.isFolder() || candidates == null) {
      return;
    }
    String serverPath = normalizeServerPath(item.getPath());
    if (serverPath != null && isUnderOrEqual(serverPath, root.serverPath)) {
      candidates.remove(serverKey(serverPath));
    }
  }

  private static void removeDeleteCandidatesUnderRoot(RootUpdate root,
                                                      Map<String, List<RestTfvcVerifiedLocalVersionEntry>> candidates) {
    if (root == null || candidates == null || candidates.isEmpty()) {
      return;
    }
    String rootKey = serverKey(root.serverPath);
    if (rootKey.length() == 0) {
      return;
    }
    for (Iterator<String> iterator = candidates.keySet().iterator(); iterator.hasNext();) {
      String key = iterator.next();
      if (isServerKeyUnderOrEqual(key, rootKey)) {
        iterator.remove();
      }
    }
  }

  private static Map<String, List<RestTfvcVerifiedLocalVersionEntry>> extractDeleteCandidatesUnderRoot(
      RootUpdate root,
      Map<String, List<RestTfvcVerifiedLocalVersionEntry>> candidates) {
    Map<String, List<RestTfvcVerifiedLocalVersionEntry>> result =
        new LinkedHashMap<String, List<RestTfvcVerifiedLocalVersionEntry>>();
    if (root == null || candidates == null || candidates.isEmpty()) {
      return result;
    }
    String rootKey = serverKey(root.serverPath);
    if (rootKey.length() == 0) {
      return result;
    }
    for (Iterator<Map.Entry<String, List<RestTfvcVerifiedLocalVersionEntry>>> iterator =
         candidates.entrySet().iterator(); iterator.hasNext();) {
      Map.Entry<String, List<RestTfvcVerifiedLocalVersionEntry>> entry = iterator.next();
      String key = entry.getKey();
      if (isServerKeyUnderOrEqual(key, rootKey)) {
        result.put(key, entry.getValue());
        iterator.remove();
      }
    }
    return result;
  }

  private static int requireLatestRootChangeset(RootUpdate root, Result result)
      throws IOException, InterruptedException, TfvcException {
    TfvcChangesetQuery query = new TfvcChangesetQuery()
        .itemPath(root.serverPath)
        .followRenames(Boolean.FALSE)
        .orderBy("id desc");
    Page<TfvcChangesetRef> page = listChangesets(root, query, PageRequest.first(1), 0);
    result.baselineChecks++;
    if (!page.getValues().isEmpty() && page.getValues().get(0) != null
        && page.getValues().get(0).getChangesetId() > 0) {
      return page.getValues().get(0).getChangesetId();
    }
    throw new TfvcException("TFVC REST Update Project cannot start a stable full REST scan because the latest root "
        + "changeset snapshot is unavailable for " + TfvcHistoryDiagnostics.pathMarker(root.serverPath));
  }

  private static int latestRootChangeset(RootUpdate root, int fallbackChangeset, Result result) {
    long started = TfvcHistoryDiagnostics.start();
    try {
      return requireLatestRootChangeset(root, result);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    } catch (Exception e) {
      TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, started,
          "TFVC REST Update Project latest changeset probe failed: root="
              + TfvcHistoryDiagnostics.pathMarker(root.serverPath)
              + " error=" + e.getClass().getSimpleName());
    }
    return fallbackChangeset;
  }

  private static int latestRootChangesetAfterBaseline(RootUpdate root, int baselineChangeset, Result result)
      throws IOException, InterruptedException, TfvcException {
    TfvcChangesetQuery query = new TfvcChangesetQuery()
        .itemPath(root.serverPath)
        .fromId(Integer.valueOf(baselineChangeset + 1))
        .followRenames(Boolean.FALSE)
        .orderBy("id desc");
    Page<TfvcChangesetRef> page = listChangesets(root, query, PageRequest.first(1), baselineChangeset);
    result.baselineChecks++;
    if (page.getValues().isEmpty() || page.getValues().get(0) == null) {
      return baselineChangeset;
    }
    int latest = page.getValues().get(0).getChangesetId();
    return latest > baselineChangeset ? latest : baselineChangeset;
  }

  private static FilePath localPath(RootUpdate root, String serverPath, boolean directory) {
    if (sameServerPath(root.serverPath, serverPath)) {
      return VcsUtil.getFilePath(root.itemPath.getLocalPath().getPath(), directory);
    }
    return VersionControlPath.getCombinedLocalPath(
        root.itemPath.getLocalPath(),
        root.serverPath,
        serverPath,
        directory);
  }

  @Nullable
  private static RootUpdate childRoot(RootUpdate root, String childServerPath) {
    String normalized = normalizeServerPath(childServerPath);
    if (root == null
        || root.itemPath == null
        || root.itemPath.getLocalPath() == null
        || normalized == null
        || sameServerPath(root.serverPath, normalized)
        || !isUnderOrEqual(normalized, root.serverPath)) {
      return null;
    }
    FilePath childLocalPath = localPath(root, normalized, true);
    if (!isLocalUnderOrEqual(childLocalPath, root.itemPath.getLocalPath())) {
      return null;
    }
    return new RootUpdate(new ItemPath(childLocalPath, normalized), normalized, root.client);
  }

  private static boolean isLatest(VersionSpecBase version) {
    return version == null || version instanceof LatestVersionSpec;
  }

  @Nullable
  private static String normalizeServerPath(String serverPath) {
    if (serverPath == null) {
      return null;
    }
    String normalized = serverPath.trim().replace('\\', '/');
    while (normalized.length() > 2 && normalized.endsWith("/")) {
      normalized = normalized.substring(0, normalized.length() - 1);
    }
    return normalized.startsWith("$/") ? normalized : null;
  }

  private static boolean isUnderOrEqual(String path, String rootPath) {
    String normalizedPath = normalizeServerPath(path);
    String normalizedRoot = normalizeServerPath(rootPath);
    if (normalizedPath == null || normalizedRoot == null) {
      return false;
    }
    if (sameServerPath(normalizedPath, normalizedRoot)) {
      return true;
    }
    if ("$/".equals(normalizedRoot)) {
      return normalizedPath.startsWith("$/");
    }
    return normalizedPath.toLowerCase(Locale.ROOT).startsWith(normalizedRoot.toLowerCase(Locale.ROOT) + "/");
  }

  private static boolean sameServerPath(String left, String right) {
    return left != null && right != null && left.equalsIgnoreCase(right);
  }

  private static boolean sameText(String left, String right) {
    return left != null && right != null && left.equalsIgnoreCase(right);
  }

  private static boolean isDeleteChange(TfvcChange change) {
    return hasChangeType(change, "delete");
  }

  private static boolean isRenameChange(TfvcChange change) {
    return hasChangeType(change, "rename");
  }

  private static boolean hasChangeType(TfvcChange change, String expected) {
    if (change == null || change.getChangeType() == null || expected == null) {
      return false;
    }
    return change.getChangeType().toLowerCase(Locale.ROOT).contains(expected.toLowerCase(Locale.ROOT));
  }

  private static String localKey(String localPath) {
    return localPath == null
        ? ""
        : FileUtil.toSystemIndependentName(localPath).toLowerCase(Locale.ROOT);
  }

  private static String serverKey(String serverPath) {
    String normalized = normalizeServerPath(serverPath);
    return normalized == null ? "" : normalized.toLowerCase(Locale.ROOT);
  }

  private static boolean isServerKeyUnderOrEqual(String key, String rootKey) {
    if (key == null || rootKey == null || rootKey.length() == 0) {
      return false;
    }
    if (key.equals(rootKey)) {
      return true;
    }
    if ("$/".equals(rootKey)) {
      return key.startsWith("$/");
    }
    return key.startsWith(rootKey + "/");
  }

  private static boolean sameItem(RestTfvcVerifiedLocalVersionEntry marker, TfvcItem item) {
    if (marker == null || item == null) {
      return false;
    }
    if (marker.getItemId() > RestTfvcVerifiedLocalVersionStore.UNKNOWN_ITEM_ID
        && item.getItemId() != null
        && item.getItemId().intValue() > RestTfvcVerifiedLocalVersionStore.UNKNOWN_ITEM_ID) {
      return marker.getItemId() == item.getItemId().intValue();
    }
    return sameServerPath(marker.getServerPath(), item.getPath())
        && marker.getLocalVersion() == item.getVersion()
        && sameNonBlankText(marker.getServerHashValue(), item.getHashValue());
  }

  private static int itemIdOrUnknown(TfvcItem item) {
    return item != null
        && item.getItemId() != null
        && item.getItemId().intValue() > RestTfvcVerifiedLocalVersionStore.UNKNOWN_ITEM_ID
        ? item.getItemId().intValue()
        : RestTfvcVerifiedLocalVersionStore.UNKNOWN_ITEM_ID;
  }

  private static List<RootUpdate> deduplicateRoots(List<RootUpdate> roots) {
    List<RootUpdate> result = new ArrayList<RootUpdate>(roots.size());
    for (RootUpdate root : roots) {
      if (root == null || isCoveredByExistingRoot(result, root)) {
        continue;
      }
      removeRootsCoveredBy(result, root);
      result.add(root);
    }
    return result;
  }

  private static boolean isCoveredByExistingRoot(List<RootUpdate> roots, RootUpdate candidate) {
    for (RootUpdate root : roots) {
      if (covers(root, candidate)) {
        return true;
      }
    }
    return false;
  }

  private static void removeRootsCoveredBy(List<RootUpdate> roots, RootUpdate candidate) {
    for (Iterator<RootUpdate> iterator = roots.iterator(); iterator.hasNext();) {
      if (covers(candidate, iterator.next())) {
        iterator.remove();
      }
    }
  }

  private static boolean covers(RootUpdate parent, RootUpdate child) {
    return parent != null
        && child != null
        && isUnderOrEqual(child.serverPath, parent.serverPath)
        && isLocalUnderOrEqual(child.itemPath.getLocalPath(), parent.itemPath.getLocalPath());
  }

  private static List<RestTfvcLocalVersionBootstrap.Root> bootstrapRoots(List<RootUpdate> roots) {
    List<RestTfvcLocalVersionBootstrap.Root> result =
        new ArrayList<RestTfvcLocalVersionBootstrap.Root>();
    for (RootUpdate root : roots) {
      if (root != null && root.itemPath != null && root.itemPath.getLocalPath() != null) {
        result.add(new RestTfvcLocalVersionBootstrap.Root(
            root.serverPath,
            root.itemPath.getLocalPath().getPath()));
      }
    }
    return result;
  }

  private static boolean isLocalUnderOrEqual(FilePath child, FilePath parent) {
    if (child == null || parent == null) {
      return false;
    }
    String childPath = FileUtil.toSystemIndependentName(child.getPath()).toLowerCase(Locale.ROOT);
    String parentPath = FileUtil.toSystemIndependentName(parent.getPath()).toLowerCase(Locale.ROOT);
    return childPath.equals(parentPath) || childPath.startsWith(parentPath + "/");
  }

  private static final class DigestingOutputStream extends OutputStream {
    private final OutputStream delegate;
    private final MessageDigest digest;
    private long byteCount;

    private DigestingOutputStream(OutputStream delegate) {
      this.delegate = delegate;
      this.digest = sha256Digest();
    }

    public void write(int b) throws IOException {
      delegate.write(b);
      digest.update((byte)b);
      byteCount++;
    }

    public void write(byte[] b, int off, int len) throws IOException {
      delegate.write(b, off, len);
      digest.update(b, off, len);
      byteCount += len;
    }

    public void flush() throws IOException {
      delegate.flush();
    }

    long getByteCount() {
      return byteCount;
    }

    String sha256() {
      return hex(digest.digest());
    }
  }

  private static MessageDigest sha256Digest() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 digest is not available", e);
    }
  }

  private static String hex(byte[] bytes) {
    StringBuilder builder = new StringBuilder(bytes.length * 2);
    for (byte b : bytes) {
      String value = Integer.toHexString(b & 255);
      if (value.length() == 1) {
        builder.append('0');
      }
      builder.append(value);
    }
    return builder.toString();
  }

  private static final class RootUpdate {
    private final ItemPath itemPath;
    private final String serverPath;
    private final TfvcClient client;

    private RootUpdate(ItemPath itemPath, String serverPath, TfvcClient client) {
      this.itemPath = itemPath;
      this.serverPath = serverPath;
      this.client = client;
    }
  }

  private static final class LoadedChangesetChanges {
    private final int changesetId;
    private final int order;
    private final List<TfvcChange> changes = new ArrayList<TfvcChange>();
    private int pageCount;
    private int rowCount;

    private LoadedChangesetChanges(int changesetId, int order) {
      this.changesetId = changesetId;
      this.order = order;
    }
  }

  private static final class DeltaChange {
    private final String serverPath;
    private final TfvcItem item;
    private final boolean delete;
    private final int changesetId;

    private DeltaChange(String serverPath, TfvcItem item, boolean delete, int changesetId) {
      this.serverPath = serverPath;
      this.item = item;
      this.delete = delete;
      this.changesetId = changesetId;
    }
  }

  private static final class DirectoryMetadataScanRequest {
    private final RootUpdate root;
    private final Map<String, List<RestTfvcVerifiedLocalVersionEntry>> deleteCandidates;

    private DirectoryMetadataScanRequest(
        RootUpdate root,
        Map<String, List<RestTfvcVerifiedLocalVersionEntry>> deleteCandidates) {
      this.root = root;
      this.deleteCandidates = deleteCandidates;
    }
  }

  private static final class DirectoryMetadataScan {
    private final RootUpdate root;
    private final int order;
    private final List<TfvcItem> items = new ArrayList<TfvcItem>();
    private int pageCount;
    private int rowCount;

    private DirectoryMetadataScan(RootUpdate root, int order) {
      this.root = root;
      this.order = order;
    }
  }

  private static final class DownloadRequest {
    private final TfvcClient client;
    private final String serverPath;
    private final FilePath localPath;
    private final TfvcItem item;
    private final boolean existedBefore;

    private DownloadRequest(TfvcClient client,
                            String serverPath,
                            FilePath localPath,
                            TfvcItem item,
                            boolean existedBefore) {
      this.client = client;
      this.serverPath = serverPath;
      this.localPath = localPath;
      this.item = item;
      this.existedBefore = existedBefore;
    }
  }

  private static final class DownloadedFile {
    private final int order;
    private final DownloadRequest request;
    private final long byteCount;
    private final String sha256;
    private final Throwable failure;

    private DownloadedFile(int order, DownloadRequest request, long byteCount, String sha256, Throwable failure) {
      this.order = order;
      this.request = request;
      this.byteCount = byteCount;
      this.sha256 = sha256;
      this.failure = failure;
    }

    private static DownloadedFile success(int order, DownloadRequest request, long byteCount, String sha256) {
      return new DownloadedFile(order, request, byteCount, sha256, null);
    }

    private static DownloadedFile failure(int order, DownloadRequest request, Throwable failure) {
      return new DownloadedFile(order, request, -1L, null, failure);
    }
  }

  private static final class DeltaPaginationException extends Exception {
    private DeltaPaginationException(String message) {
      super(message);
    }
  }

  private static final class DirectoryWatermarkPaginationException extends TfvcException {
    private DirectoryWatermarkPaginationException(String message) {
      super(message);
    }
  }

  private static final class VerifiedLocalVersionSnapshot {
    @Nullable
    private final TFSProjectConfiguration.ConfigurationBean state;
    private final WorkspaceInfo workspace;
    private final RestTfvcLocalVersionBootstrap.Snapshot tfLocalVersionBootstrap;
    private final List<RestTfvcVerifiedLocalVersionEntry> entries;
    private final Map<String, RestTfvcVerifiedLocalVersionEntry> entriesByLocalPath;
    private boolean dirty;

    private VerifiedLocalVersionSnapshot(@Nullable TFSProjectConfiguration.ConfigurationBean state,
                                         WorkspaceInfo workspace,
                                         RestTfvcLocalVersionBootstrap.Snapshot tfLocalVersionBootstrap,
                                         List<RestTfvcVerifiedLocalVersionEntry> entries) {
      this.state = state;
      this.workspace = workspace;
      this.tfLocalVersionBootstrap = tfLocalVersionBootstrap == null
          ? RestTfvcLocalVersionBootstrap.Snapshot.empty()
          : tfLocalVersionBootstrap;
      this.entries = entries;
      this.entriesByLocalPath = new LinkedHashMap<String, RestTfvcVerifiedLocalVersionEntry>();
      for (RestTfvcVerifiedLocalVersionEntry entry : entries) {
        if (matchesWorkspace(entry, workspace)) {
          this.entriesByLocalPath.put(localKey(entry.getLocalPath()), entry);
        }
      }
    }

    static VerifiedLocalVersionSnapshot load(Project project,
                                             WorkspaceInfo workspace,
                                             RestTfvcLocalVersionBootstrap.Snapshot tfLocalVersionBootstrap) {
      TFSProjectConfiguration configuration = TFSProjectConfiguration.getInstance(project);
      TFSProjectConfiguration.ConfigurationBean state = configuration == null ? null : configuration.getState();
      return new VerifiedLocalVersionSnapshot(
          state,
          workspace,
          tfLocalVersionBootstrap,
          RestTfvcVerifiedLocalVersionStore.load(state));
    }

    @Nullable
    RestTfvcVerifiedLocalVersionEntry findMarker(FilePath localPath, String expectedServerPath) {
      RestTfvcVerifiedLocalVersionEntry entry = entriesByLocalPath.get(localKey(localPath.getPath()));
      if (entry != null && sameServerPath(entry.getServerPath(), expectedServerPath)) {
        return entry.copy();
      }
      RestTfvcVerifiedLocalVersionEntry bootstrapEntry =
          tfLocalVersionBootstrap.findVerified(localPath, expectedServerPath);
      if (bootstrapEntry == null) {
        return null;
      }
      return bootstrapEntry;
    }

    boolean matchesCurrentLocalContent(RestTfvcVerifiedLocalVersionEntry entry, FilePath localPath) {
      if (RestTfvcVerifiedLocalVersionStore.matchesCurrentLocalContent(entry, localPath)) {
        return true;
      }
      removeMatching(localPath);
      return false;
    }

    List<RestTfvcVerifiedLocalVersionEntry> markersUnderRoot(RootUpdate root) {
      List<RestTfvcVerifiedLocalVersionEntry> result = new ArrayList<RestTfvcVerifiedLocalVersionEntry>();
      if (root == null || root.itemPath == null || root.itemPath.getLocalPath() == null) {
        return result;
      }
      for (RestTfvcVerifiedLocalVersionEntry entry : entries) {
        if (isMarkerUnderRoot(entry, root)) {
          result.add(entry.copy());
        }
      }
      return result;
    }

    boolean hasMarkerUnderRoot(RootUpdate root) {
      for (RestTfvcVerifiedLocalVersionEntry entry : entries) {
        if (isMarkerUnderRoot(entry, root)) {
          return true;
        }
      }
      return false;
    }

    int estimatedFullScanPages(RootUpdate root, int pageSize) {
      int count = 0;
      for (RestTfvcVerifiedLocalVersionEntry entry : entries) {
        if (isMarkerUnderRoot(entry, root)) {
          count++;
        }
      }
      if (count <= 0) {
        return 0;
      }
      int normalizedPageSize = Math.max(1, pageSize);
      return Math.max(1, (count + normalizedPageSize - 1) / normalizedPageSize);
    }

    Map<String, List<RestTfvcVerifiedLocalVersionEntry>> serverDeleteCandidatesUnderRoot(RootUpdate root) {
      Map<String, List<RestTfvcVerifiedLocalVersionEntry>> result =
          new LinkedHashMap<String, List<RestTfvcVerifiedLocalVersionEntry>>();
      for (RestTfvcVerifiedLocalVersionEntry entry : entries) {
        if (isMarkerUnderRoot(entry, root)) {
          String key = serverKey(entry.getServerPath());
          List<RestTfvcVerifiedLocalVersionEntry> candidates = result.get(key);
          if (candidates == null) {
            candidates = new ArrayList<RestTfvcVerifiedLocalVersionEntry>();
            result.put(key, candidates);
          }
          candidates.add(entry.copy());
        }
      }
      return result;
    }

    boolean recordCurrentFile(FilePath localPath,
                              String serverPath,
                              TfvcItem item,
                              long contentLength,
                              String contentSha256) {
      if (state == null
          || workspace == null
          || workspace.getServer() == null
          || localPath == null
          || item == null
          || item.getVersion() <= 0
          || contentLength < 0
          || contentSha256 == null
          || contentSha256.trim().isEmpty()
          || !RestTfvcVerifiedLocalVersionStore.isValidServerPath(serverPath)) {
        return false;
      }
      removeMatching(localPath);
      RestTfvcVerifiedLocalVersionEntry entry = new RestTfvcVerifiedLocalVersionEntry(
          workspace.getServer().getUri().toString(),
          workspace.getName(),
          workspace.getOwnerName(),
          serverPath,
          localPath.getPath(),
          itemIdOrUnknown(item),
          item.getVersion(),
          item.getVersion(),
          item.getEncoding() == null ? Integer.MIN_VALUE : item.getEncoding().intValue(),
          contentLength,
          contentSha256,
          item.getHashValue(),
          localPath.getIOFile().lastModified(),
          System.currentTimeMillis());
      entries.add(entry);
      entriesByLocalPath.put(localKey(localPath.getPath()), entry);
      dirty = true;
      return true;
    }

    boolean recordExistingVerifiedFile(FilePath localPath,
                                       String serverPath,
                                       TfvcItem item,
                                       RestTfvcVerifiedLocalVersionEntry previous) {
      if (state == null
          || workspace == null
          || workspace.getServer() == null
          || localPath == null
          || item == null
          || item.getVersion() <= 0
          || previous == null
          || previous.getLocalContentSha256() == null
          || previous.getLocalContentSha256().trim().isEmpty()
          || previous.getFileLength() < 0
          || !RestTfvcVerifiedLocalVersionStore.isValidServerPath(serverPath)) {
        return false;
      }
      removeMatching(localPath);
      RestTfvcVerifiedLocalVersionEntry entry = new RestTfvcVerifiedLocalVersionEntry(
          workspace.getServer().getUri().toString(),
          workspace.getName(),
          workspace.getOwnerName(),
          serverPath,
          localPath.getPath(),
          itemIdOrUnknown(item),
          item.getVersion(),
          item.getVersion(),
          item.getEncoding() == null ? Integer.MIN_VALUE : item.getEncoding().intValue(),
          previous.getFileLength(),
          previous.getLocalContentSha256(),
          item.getHashValue(),
          localPath.getIOFile().lastModified(),
          System.currentTimeMillis());
      entries.add(entry);
      entriesByLocalPath.put(localKey(localPath.getPath()), entry);
      dirty = true;
      return true;
    }

    void remove(FilePath localPath) {
      removeMatching(localPath);
    }

    void saveIfDirty() {
      if (dirty && state != null) {
        RestTfvcVerifiedLocalVersionStore.save(state, entries);
      }
    }

    private void removeMatching(FilePath localPath) {
      if (localPath == null) {
        return;
      }
      boolean removed = false;
      for (Iterator<RestTfvcVerifiedLocalVersionEntry> iterator = entries.iterator(); iterator.hasNext();) {
        RestTfvcVerifiedLocalVersionEntry entry = iterator.next();
        if (matchesWorkspace(entry, workspace) && FileUtil.pathsEqual(entry.getLocalPath(), localPath.getPath())) {
          iterator.remove();
          removed = true;
        }
      }
      if (removed) {
        entriesByLocalPath.remove(localKey(localPath.getPath()));
        dirty = true;
      }
    }

    private boolean isMarkerUnderRoot(RestTfvcVerifiedLocalVersionEntry entry, RootUpdate root) {
      return root != null
          && root.itemPath != null
          && root.itemPath.getLocalPath() != null
          && matchesWorkspace(entry, workspace)
          && isUnderOrEqual(entry.getServerPath(), root.serverPath)
          && isLocalUnderOrEqual(VcsUtil.getFilePath(entry.getLocalPath(), false), root.itemPath.getLocalPath());
    }

    private static boolean matchesWorkspace(RestTfvcVerifiedLocalVersionEntry entry, WorkspaceInfo workspace) {
      if (entry == null || workspace == null || workspace.getServer() == null) {
        return false;
      }
      return sameText(entry.getServerUri(), workspace.getServer().getUri().toString())
          && sameText(entry.getWorkspaceName(), workspace.getName())
          && sameText(entry.getWorkspaceOwner(), workspace.getOwnerName());
    }

    private static boolean sameText(String left, String right) {
      return left != null && right != null && left.equalsIgnoreCase(right);
    }

    private static String localKey(String localPath) {
      return localPath == null
          ? ""
          : FileUtil.toSystemIndependentName(localPath).toLowerCase(Locale.ROOT);
    }
  }

  private static final class PendingStoresSnapshot {
    @Nullable
    private final TFSProjectConfiguration.ConfigurationBean state;
    private final WorkspaceInfo workspace;
    private final List<RestTfvcPendingAddEntry> adds;
    private final List<RestTfvcPendingRemoveEntry> removes;
    private final List<RestTfvcPendingDeleteEntry> deletes;
    private final Map<String, Boolean> pendingByLocalPath;
    private boolean addsDirty;
    private boolean removesDirty;
    private boolean deletesDirty;

    private PendingStoresSnapshot(@Nullable TFSProjectConfiguration.ConfigurationBean state,
                                  WorkspaceInfo workspace,
                                  List<RestTfvcPendingAddEntry> adds,
                                  List<RestTfvcPendingRemoveEntry> removes,
                                  List<RestTfvcPendingDeleteEntry> deletes) {
      this.state = state;
      this.workspace = workspace;
      this.adds = adds;
      this.removes = removes;
      this.deletes = deletes;
      this.pendingByLocalPath = new LinkedHashMap<String, Boolean>();
      for (RestTfvcPendingAddEntry entry : adds) {
        if (matchesWorkspace(entry)) {
          pendingByLocalPath.put(localKey(entry.getLocalPath()), Boolean.TRUE);
        }
      }
      for (RestTfvcPendingRemoveEntry entry : removes) {
        if (matchesWorkspace(entry)) {
          pendingByLocalPath.put(localKey(entry.getLocalPath()), Boolean.TRUE);
        }
      }
      for (RestTfvcPendingDeleteEntry entry : deletes) {
        if (matchesWorkspace(entry)) {
          pendingByLocalPath.put(localKey(entry.getLocalPath()), Boolean.TRUE);
        }
      }
    }

    static PendingStoresSnapshot load(Project project, WorkspaceInfo workspace) {
      TFSProjectConfiguration configuration = TFSProjectConfiguration.getInstance(project);
      TFSProjectConfiguration.ConfigurationBean state = configuration == null ? null : configuration.getState();
      return new PendingStoresSnapshot(
          state,
          workspace,
          RestTfvcPendingAddStore.load(state),
          RestTfvcPendingRemoveStore.load(state),
          RestTfvcPendingDeleteStore.load(state));
    }

    boolean contains(FilePath localPath) {
      return localPath != null && pendingByLocalPath.containsKey(localKey(localPath.getPath()));
    }

    void remove(FilePath localPath) {
      if (localPath == null) {
        return;
      }
      String key = localKey(localPath.getPath());
      if (removeAdds(localPath)) {
        addsDirty = true;
      }
      if (removeRemoves(localPath)) {
        removesDirty = true;
      }
      if (removeDeletes(localPath)) {
        deletesDirty = true;
      }
      pendingByLocalPath.remove(key);
    }

    void saveIfDirty() {
      if (state == null) {
        return;
      }
      if (addsDirty) {
        RestTfvcPendingAddStore.save(state, adds);
      }
      if (removesDirty) {
        RestTfvcPendingRemoveStore.save(state, removes);
      }
      if (deletesDirty) {
        RestTfvcPendingDeleteStore.save(state, deletes);
      }
    }

    private boolean removeAdds(FilePath localPath) {
      boolean removed = false;
      for (Iterator<RestTfvcPendingAddEntry> iterator = adds.iterator(); iterator.hasNext();) {
        RestTfvcPendingAddEntry entry = iterator.next();
        if (matchesWorkspace(entry) && FileUtil.pathsEqual(entry.getLocalPath(), localPath.getPath())) {
          iterator.remove();
          removed = true;
        }
      }
      return removed;
    }

    private boolean removeRemoves(FilePath localPath) {
      boolean removed = false;
      for (Iterator<RestTfvcPendingRemoveEntry> iterator = removes.iterator(); iterator.hasNext();) {
        RestTfvcPendingRemoveEntry entry = iterator.next();
        if (matchesWorkspace(entry) && FileUtil.pathsEqual(entry.getLocalPath(), localPath.getPath())) {
          iterator.remove();
          removed = true;
        }
      }
      return removed;
    }

    private boolean removeDeletes(FilePath localPath) {
      boolean removed = false;
      for (Iterator<RestTfvcPendingDeleteEntry> iterator = deletes.iterator(); iterator.hasNext();) {
        RestTfvcPendingDeleteEntry entry = iterator.next();
        if (matchesWorkspace(entry) && FileUtil.pathsEqual(entry.getLocalPath(), localPath.getPath())) {
          iterator.remove();
          removed = true;
        }
      }
      return removed;
    }

    private boolean matchesWorkspace(RestTfvcPendingAddEntry entry) {
      return entry != null && workspace != null && workspace.getServer() != null
          && sameText(entry.getServerUri(), workspace.getServer().getUri().toString())
          && sameText(entry.getWorkspaceName(), workspace.getName())
          && sameText(entry.getWorkspaceOwner(), workspace.getOwnerName());
    }

    private boolean matchesWorkspace(RestTfvcPendingRemoveEntry entry) {
      return entry != null && workspace != null && workspace.getServer() != null
          && sameText(entry.getServerUri(), workspace.getServer().getUri().toString())
          && sameText(entry.getWorkspaceName(), workspace.getName())
          && sameText(entry.getWorkspaceOwner(), workspace.getOwnerName());
    }

    private boolean matchesWorkspace(RestTfvcPendingDeleteEntry entry) {
      return entry != null && workspace != null && workspace.getServer() != null
          && sameText(entry.getServerUri(), workspace.getServer().getUri().toString())
          && sameText(entry.getWorkspaceName(), workspace.getName())
          && sameText(entry.getWorkspaceOwner(), workspace.getOwnerName());
    }
  }

  private static final class UpdateBaselineSnapshot {
    @Nullable
    private final TFSProjectConfiguration.ConfigurationBean state;
    private final WorkspaceInfo workspace;
    private final List<RestTfvcUpdateBaselineEntry> entries;
    private final Map<String, RestTfvcUpdateBaselineEntry> entriesByRoot;
    private boolean dirty;

    private UpdateBaselineSnapshot(@Nullable TFSProjectConfiguration.ConfigurationBean state,
                                   WorkspaceInfo workspace,
                                   List<RestTfvcUpdateBaselineEntry> entries) {
      this.state = state;
      this.workspace = workspace;
      this.entries = entries;
      this.entriesByRoot = new LinkedHashMap<String, RestTfvcUpdateBaselineEntry>();
      for (RestTfvcUpdateBaselineEntry entry : entries) {
        if (matchesWorkspace(entry, workspace)) {
          this.entriesByRoot.put(rootKey(entry.getRootServerPath(), entry.getRootLocalPath()), entry);
        }
      }
    }

    static UpdateBaselineSnapshot load(Project project, WorkspaceInfo workspace) {
      TFSProjectConfiguration configuration = TFSProjectConfiguration.getInstance(project);
      TFSProjectConfiguration.ConfigurationBean state = configuration == null ? null : configuration.getState();
      return new UpdateBaselineSnapshot(
          state,
          workspace,
          RestTfvcUpdateBaselineStore.load(state));
    }

    boolean isCurrent(RootUpdate root, Result result) throws IOException, InterruptedException, TfvcException {
      RestTfvcUpdateBaselineEntry entry = findBaseline(root);
      if (entry == null || entry.getLatestChangesetId() <= 0) {
        return false;
      }
      long started = TfvcHistoryDiagnostics.start();
      TfvcChangesetQuery query = new TfvcChangesetQuery()
          .itemPath(root.serverPath)
          .fromId(Integer.valueOf(entry.getLatestChangesetId() + 1))
          .followRenames(Boolean.FALSE)
          .orderBy("id asc");
      try {
        Page<TfvcChangesetRef> page = root.client.listChangesets(query, PageRequest.first(BASELINE_CHECK_PAGE_SIZE));
        result.baselineChecks++;
        boolean current = page.getValues().isEmpty();
        String message = "TFVC REST Update Project baseline check completed: root="
            + TfvcHistoryDiagnostics.pathMarker(root.serverPath)
            + " baseline=" + entry.getLatestChangesetId()
            + " current=" + current
            + " changesets=" + page.getValues().size();
        TfvcHistoryDiagnostics.info(TFSVcs.LOG, message
            + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
        TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, started, message);
        return current;
      } catch (TfvcUnsupportedOperationException e) {
        return false;
      } catch (IOException e) {
        TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, started,
            "TFVC REST Update Project baseline check failed: root="
                + TfvcHistoryDiagnostics.pathMarker(root.serverPath)
                + " baseline=" + entry.getLatestChangesetId()
                + " error=" + e.getClass().getSimpleName());
        throw e;
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw e;
      } catch (TfvcException e) {
        TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, started,
            "TFVC REST Update Project baseline check failed: root="
                + TfvcHistoryDiagnostics.pathMarker(root.serverPath)
                + " baseline=" + entry.getLatestChangesetId()
                + " error=" + e.getClass().getSimpleName());
        throw e;
      }
    }

    void record(RootUpdate root, int latestChangesetId) {
      if (state == null
          || workspace == null
          || workspace.getServer() == null
          || root == null
          || root.itemPath == null
          || root.itemPath.getLocalPath() == null
          || latestChangesetId <= 0
          || !RestTfvcVerifiedLocalVersionStore.isValidServerPath(root.serverPath)) {
        return;
      }
      removeMatching(root);
      RestTfvcUpdateBaselineEntry entry = new RestTfvcUpdateBaselineEntry(
          workspace.getServer().getUri().toString(),
          workspace.getName(),
          workspace.getOwnerName(),
          root.serverPath,
          root.itemPath.getLocalPath().getPath(),
          latestChangesetId,
          System.currentTimeMillis());
      entries.add(entry);
      entriesByRoot.put(rootKey(root.serverPath, root.itemPath.getLocalPath().getPath()), entry);
      dirty = true;
    }

    void saveIfDirty() {
      if (dirty && state != null) {
        RestTfvcUpdateBaselineStore.save(state, entries);
      }
    }

    @Nullable
    RestTfvcUpdateBaselineEntry findBaseline(RootUpdate root) {
      if (root == null || root.itemPath == null || root.itemPath.getLocalPath() == null) {
        return null;
      }
      RestTfvcUpdateBaselineEntry entry = entriesByRoot.get(
          rootKey(root.serverPath, root.itemPath.getLocalPath().getPath()));
      return entry == null ? null : entry.copy();
    }

    private void removeMatching(RootUpdate root) {
      if (root == null || root.itemPath == null || root.itemPath.getLocalPath() == null) {
        return;
      }
      String key = rootKey(root.serverPath, root.itemPath.getLocalPath().getPath());
      boolean removed = false;
      for (Iterator<RestTfvcUpdateBaselineEntry> iterator = entries.iterator(); iterator.hasNext();) {
        RestTfvcUpdateBaselineEntry entry = iterator.next();
        if (matchesWorkspace(entry, workspace) && key.equals(rootKey(entry.getRootServerPath(), entry.getRootLocalPath()))) {
          iterator.remove();
          removed = true;
        }
      }
      if (removed) {
        entriesByRoot.remove(key);
        dirty = true;
      }
    }

    private static boolean matchesWorkspace(RestTfvcUpdateBaselineEntry entry, WorkspaceInfo workspace) {
      if (entry == null || workspace == null || workspace.getServer() == null) {
        return false;
      }
      return sameText(entry.getServerUri(), workspace.getServer().getUri().toString())
          && sameText(entry.getWorkspaceName(), workspace.getName())
          && sameText(entry.getWorkspaceOwner(), workspace.getOwnerName());
    }

    private static String rootKey(String serverPath, String localPath) {
      return normalizeRootKey(serverPath) + "\n" + localKey(localPath);
    }

    private static String normalizeRootKey(String serverPath) {
      String normalized = normalizeServerPath(serverPath);
      return normalized == null ? "" : normalized.toLowerCase(Locale.ROOT);
    }
  }

  static final class Result {
    private final boolean handled;
    private int scanned;
    private int downloaded;
    private int fileDownloadWorkers;
    private int deleted;
    private int unchanged;
    private int baselineChecks;
    private int baselineSkips;
    private int deltaChangesets;
    private int deltaChangesetPages;
    private int deltaChangePages;
    private int deltaChangeRows;
    private int deltaChangeWorkers;
    private int deltaPaths;
    private int directoryWatermarkSkips;
    private int directoryWatermarkScans;
    private int directoryWatermarkFallbacks;
    private int directoryMetadataWorkers;
    private int declinedUnsafeFullScans;
    private int fullScanListRows;
    private int skippedUnverified;
    private int skippedLocalChanges;
    private int skippedUnsupported;
    private int rejectedOutsideRoot;
    private int pages;
    private int stateOnlyChanges;
    private final List<VcsException> errors = new ArrayList<VcsException>();
    private final Collection<FilePath> refreshPaths = new LinkedHashSet<FilePath>();

    private Result(boolean handled) {
      this.handled = handled;
    }

    static Result notHandled() {
      return new Result(false);
    }

    static Result handled() {
      return new Result(true);
    }

    boolean isHandled() {
      return handled;
    }

    int getChangedCount() {
      return downloaded + deleted + stateOnlyChanges;
    }

    int getSkippedUnsupported() {
      return skippedUnsupported;
    }

    int getFullScanListRows() {
      return fullScanListRows;
    }

    private boolean shouldFallbackAfterZeroScan() {
      return fullScanListRows > 1
          && scanned == 0
          && downloaded == 0
          && deleted == 0
          && stateOnlyChanges == 0
          && errors.isEmpty();
    }

    private boolean shouldFallbackAfterUnsafeFullScan() {
      return declinedUnsafeFullScans > 0;
    }

    private void declineUnsafeFullScan() {
      declinedUnsafeFullScans++;
    }

    void markStateOnly(FilePath localPath) {
      stateOnlyChanges++;
      if (localPath != null) {
        refreshPaths.add(localPath);
      }
    }

    @NotNull
    List<VcsException> getErrors() {
      return Collections.unmodifiableList(errors);
    }

    @NotNull
    Collection<FilePath> getRefreshPaths() {
      return Collections.unmodifiableCollection(refreshPaths);
    }
  }
}
