package org.jetbrains.tfsIntegration.core.tfs;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class StatusProviderLocalExistenceTestRunner {
  private StatusProviderLocalExistenceTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    String tfsFileUtil = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/TfsFileUtil.java");
    String statusProvider = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/StatusProvider.java");
    String statusMetadataIndex = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/StatusMetadataIndex.java");
    String serverStatus = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/ServerStatus.java");
    String changeListBuilder = source("src/main/java/org/jetbrains/tfsIntegration/core/ChangelistBuilderStatusVisitor.java");
    String tfsContentRevision = source("src/main/java/org/jetbrains/tfsIntegration/core/revision/TFSContentRevision.java");
    String checkedOutForEdit = methodSource(changeListBuilder, "public void checkedOutForEdit");
    String identicalSuppressor = methodSource(changeListBuilder, "private boolean shouldSuppressLocalWorkspaceIdenticalEdit");

    assertContains(tfsFileUtil, "isVirtualFileRefreshable(file) && file.exists()",
        "local existence should still prefer a valid IntelliJ VFS file");
    assertContains(tfsFileUtil, "localPath.getIOFile().exists()",
        "local existence should fall back to direct disk state when VFS is stale");
    assertOrder(tfsFileUtil, "isVirtualFileRefreshable(file) && file.exists()",
        "localPath.getIOFile().exists()", "direct disk fallback should run after VFS lookup");

    assertContains(statusProvider, "boolean localItemExists = TfsFileUtil.localItemExists(localPath);",
        "recursive residual status items should compute actual local existence");
    assertContains(statusProvider, "new StatusEvent(localPath, localItemExists, serverStatus)",
        "recursive residual status items should preserve actual local existence for serial replay");
    assertNotContains(statusProvider, "serverStatus.visitBy(localPath, false, statusVisitor)",
        "recursive residual status items must not hard-code remote status files as missing");
    assertContains(statusMetadataIndex, "extendedItemsByServerPath",
        "status metadata index should keep a server-path index for stale local metadata");
    assertContains(statusMetadataIndex, "removeExtendedItemByServerPath",
        "status metadata index should remove REST/legacy items by mapped server path");
    assertContains(statusProvider, "expectedServerPathForLocalItem(workspace, root, localItem)",
        "status provider should derive server paths from the current mapped root before falling back to cached mapping scans");
    assertContains(statusProvider, "return cachedServerPathForLocalItem(workspace, localPath)",
        "status provider should keep cached mapping fallback for ambiguous server-path derivation");
    assertContains(statusProvider, "localPathForRemainingExtendedItem(workspace, pendingChange, extendedItem)",
        "recursive residual status rows should prefer current mapped local paths over stale local metadata");
    assertContains(statusProvider, "workspace.findLocalPathByServerPathCached",
        "status provider should use cached mappings to avoid false locally deleted rows");
    assertContains(statusProvider, "LocalStateSnapshot localStateSnapshot = LocalStateSnapshot.create(project, workspace)",
        "status provider should create one refresh-scoped local state snapshot per workspace refresh");
    assertContains(statusProvider, "tryVisitByVerifiedLocalState",
        "status provider should have a baseline-guarded local-state fast path for recursive local workspace refresh");
    assertContains(statusProvider, "hasPersistedUpdateBaselineForAllRoots(project, workspace, roots)",
        "local-state fast path should prefer complete persisted REST update baselines");
    assertContains(statusProvider, "localStateSnapshot.hasUpdateBaselineForAllRoots(workspace, roots)",
        "local-state fast path should require complete persisted REST update baselines");
    assertContains(statusProvider, "tryVisitByExactLocalState",
        "exact-file Local Changes refresh should try verified local state before slow remote status");
    assertContains(statusProvider, "hasExactLocalStateForAllRoots",
        "exact-file Local Changes refresh should use local state only when every exact root is known");
    assertOrder(statusProvider,
        "tryVisitByExactLocalState(workspace, roots, recursive, progress, statusVisitor, project, tfIgnore, \"exact\")",
        "getExtendedItemsAndPendingChanges",
        "exact-file local-state refresh should run before SOAP remote status");
    assertContains(statusProvider, "catch (ConnectionTimeoutException e)",
        "remote status timeout should be classified before falling back or rethrowing");
    assertContains(statusProvider, "tryVisitByExactLocalState(workspace, roots, recursive, progress, statusVisitor, project, tfIgnore, \"timeout-exact\")",
        "remote status timeout should retry through exact verified local state when possible");
    assertContains(statusProvider, "TFVC Local Changes remote status timed out; verified local-state fallback completed",
        "remote status timeout fallback should emit a visible diagnostic");
    assertNotContains(statusProvider, "VERIFIED_STATE_WITHOUT_BASELINE_MIN_MARKERS",
        "local-state fast path must not trust marker count without a complete update baseline");
    assertNotContains(statusProvider, "hasVerifiedEntriesForAllRoots",
        "recursive Local Changes must not enable full-project local-only refresh from marker count alone");
    assertContains(statusProvider, "TFVC Local Changes verified-state refresh completed: mode=",
        "local-state fast path should say when baseline mode completes");
    assertContains(statusProvider, "\"baseline\"",
        "local-state fast path should only report baseline mode");
    assertContains(statusProvider, "RestTfvcUpdateBaselineStore.load(state)",
        "local-state fast path should load persisted REST update baselines from the refresh snapshot");
    assertContains(statusProvider, "collectRootByVerifiedLocalState",
        "local-state fast path should enumerate local files before avoiding remote status");
    assertContains(statusProvider, "localStateSnapshot.isVerifiedContentCurrent(marker, localPath,",
        "local-state fast path must validate current file content before suppressing clean files");
    assertContains(statusProvider, "locallyEditedItem(marker, localPath)",
        "local-state fast path should report changed verified files as local edits");
    assertContains(statusProvider, "localStateSnapshot.verifiedEntriesUnder(rootLocalPath)",
        "local-state fast path should detect locally deleted verified files");
    assertContains(statusProvider, "localStateSnapshot.pendingDeletesUnder(rootLocalPath)",
        "local-state fast path should emit missing source-owned pending deletes even after their verified marker was removed");
    assertContains(statusProvider, "new ServerStatus.LocalPendingDelete",
        "local-state fast path should render stored pending deletes without falling back to remote status");
    assertContains(statusProvider, "TFVC Local Changes verified-state refresh completed",
        "local-state fast path should emit visible timing diagnostics");
    assertContains(statusProvider, "TFVC Local Changes remote status completed",
        "status provider should emit visible timing diagnostics for slow remote status fallback");
    assertContains(statusProvider, "TFVC Local Changes local VFS walk completed",
        "status provider should emit visible timing diagnostics for slow local recursive walk fallback");
    assertContains(statusProvider, "TFVC Local Changes remote-status processing completed",
        "status provider should log the post-VFS local classification phase");
    assertContains(statusProvider, "TFVC Local Changes local state flush completed",
        "status provider should log the final local state flush phase");
    assertContains(statusProvider, "LOCAL_CHANGES_THREAD_COUNT = Math.max(1,",
        "status provider should use a bounded configurable worker count for parallel Local Changes refresh");
    assertContains(statusProvider, "Math.min(6, Integer.getInteger(\"org.jetbrains.tfsIntegration.status.localChangesThreads\", 6))",
        "parallel Local Changes refresh should default to six workers and cap at six");
    assertContains(statusProvider, "PARALLEL_LOCAL_STATUS_MIN_ITEMS = Math.max(1,",
        "parallel verified classification should keep a configurable minimum item threshold");
    assertContains(statusProvider, "Integer.getInteger(\"org.jetbrains.tfsIntegration.status.parallelLocalStatusMinItems\", 1024)",
        "parallel verified classification should default to 1024 items");
    assertContains(statusProvider, "localItems.size() < PARALLEL_LOCAL_STATUS_MIN_ITEMS",
        "small Local Changes batches should stay serial");
    assertContains(statusProvider, "newLocalChangesExecutor(workerCount)",
        "parallel Local Changes refresh should use a bounded named worker pool");
    assertContains(statusProvider, "ExecutorCompletionService completionService",
        "parallel Local Changes refresh should collect worker results by completion");
    assertContains(statusProvider, "private static final class StatusEvent",
        "status provider should collect immutable status events before serial replay");
    assertContains(statusProvider, "replayStatusEvents(statusEvents, statusVisitor)",
        "remote fallback should replay collected status events serially");
    assertContains(statusProvider, "replayStatusEvents(result.events, statusVisitor)",
        "verified-state fast path should replay worker-collected events serially");
    assertContains(statusProvider, "workerResults.set(workerResult.order, workerResult)",
        "parallel Local Changes refresh should restore deterministic worker result order before merge");
    assertContains(statusProvider, "TfIgnore.Context workerTfIgnore = TfIgnore.createContext()",
        "parallel Local Changes workers should use isolated .tfignore contexts");
    assertContains(statusProvider, "addExistingFilesRecursively(workerItems, child, progress, workerTfIgnore, changeListManager)",
        "parallel VFS scan should pass the per-worker .tfignore context into subtree scans");
    assertContains(statusProvider, "isIgnoredByIde(changeListManager, file) || tfIgnore.isIgnored(filePath)",
        "recursive VFS scan should prune IntelliJ ignored descendants as well as .tfignore descendants");
    assertNotContains(statusProvider, "List futures = new ArrayList(children.length)",
        "parallel VFS scan must not allocate one task per child");
    assertContains(statusProvider, "int chunkSize = Math.max(1, (children.length + workerCount - 1) / workerCount)",
        "parallel VFS scan should chunk child roots by bounded worker count");
    assertContains(statusProvider, "recursiveLocalItemsExist || TfsFileUtil.localItemExists(localItem)",
        "remote fallback should not recheck existence for files just found by recursive VFS walk");
    assertContains(statusProvider, "shouldReplayStatusEvent(workspace, localItemExists, serverStatus)",
        "remote fallback should avoid replaying no-op clean local-workspace events");
    assertContains(statusProvider, "TFVC Local Changes parallel local VFS scan completed",
        "parallel VFS scan should emit timing diagnostics");
    assertContains(statusProvider, "TFVC Local Changes parallel verified-state classification completed",
        "parallel verified-state classification should emit timing diagnostics");
    assertNotContains(statusProvider, "ChangelistBuilder",
        "status provider workers must not depend directly on IntelliJ ChangelistBuilder");
    assertNotContains(statusProvider, "ChangelistBuilderStatusVisitor",
        "status provider workers must not construct ChangelistBuilderStatusVisitor directly");
    assertContains(statusProvider, "STATUS_PROGRESS_CHECK_INTERVAL",
        "status provider should poll cancellation during large post-VFS loops");
    assertContains(statusProvider, "RECURSIVE_REMOTE_METADATA_RECORD_LIMIT",
        "recursive remote fallback should not bulk-write metadata markers for huge mapped roots");
    assertContains(statusProvider, "VerifiedLocalVersionIndex",
        "status provider should index verified local-version markers per refresh");
    assertContains(statusProvider, "LocalPendingIndex.create(state, serverUri, workspace)",
        "status provider should build pending add/remove/delete indexes from the refresh snapshot state");
    assertContains(statusProvider, "localStateSnapshot.findVerified(localPath, expectedServerPath)",
        "status provider should read verified local-version markers from the per-refresh snapshot");
    assertContains(statusProvider, "? verifiedLocalVersionItem(marker, localPath, item)",
        "remote fallback should suppress clean verified files only when marker content still matches");
    assertContains(statusProvider, "matchesCurrentLocalContentForStatus(entry, localPath)",
        "recursive Local Changes marker checks should keep metadata-first verification before expensive file hashes");
    assertContains(statusProvider, "matchesCurrentLocalContentForExactStatus(entry, localPath)",
        "exact dirty-file Local Changes marker checks should use content verification for Apply Patch/editor edits");
    assertContains(statusProvider, ": locallyEditedItem(marker, localPath, item)",
        "remote fallback should keep the current server latest version while using the verified marker as the dirty edit base");
    assertContains(statusProvider, "(verified.getEnc() <= 0 || verified.getEnc() == Integer.MIN_VALUE)",
        "verified marker replay should not overwrite fresh remote encoding metadata");
    assertContains(statusProvider, "&& marker.getEncoding() != Integer.MIN_VALUE",
        "verified marker replay should ignore unknown marker encodings");
    assertContains(statusProvider, "verified.setEnc(marker.getEncoding())",
        "verified marker replay should still restore encoding when remote metadata is missing");
    assertContains(statusProvider, "localStateSnapshot.flush();",
        "status provider should persist stale snapshot marker removals once after refresh");
    assertContains(statusProvider, "removeExactAdds(currentAdds, removedAdds)",
        "pending-add cleanup should remove only captured stale snapshot entries from the current store");
    assertContains(statusProvider, "removeExactRemoves(currentRemoves, removedRemoves)",
        "pending-remove cleanup should remove only captured stale snapshot entries from the current store");
    assertContains(statusProvider, "removeExactDeletes(currentDeletes, removedDeletes)",
        "pending-delete cleanup should remove only captured stale snapshot entries from the current store");
    assertContains(statusProvider, "removeExactVerifiedEntries(currentEntries, removedKeys, replacementKeys)",
        "verified-marker cleanup should remove only captured stale snapshot entries from the current store");
    assertContains(statusMetadataIndex, "pendingChangesByLocalFile.isEmpty()",
        "status metadata index should avoid local key creation when no pending changes exist");
    assertContains(statusMetadataIndex, "new HashMap(hashMapCapacity(extendedItemsByItemId.size()))",
        "status metadata index should pre-size large local and server maps");
    assertContains(statusMetadataIndex, "if (!sameRawServerPath(item.getTitem(), item.getSitem()))",
        "status metadata index should avoid duplicate server-path normalization for clean rows");
    assertContains(statusMetadataIndex, "FileUtil.toSystemIndependentName(localPath).toLowerCase",
        "status metadata index should use normalized string local keys instead of per-lookup File objects");
    assertContains(statusProvider, "recordVerifiedMetadataIfClean",
        "remote fallback should still be able to seed trusted length/mtime metadata markers for small refreshes");
    assertContains(statusProvider, "STATUS_METADATA_HASH_MAX_BYTES",
        "remote fallback metadata marker recording should bound full-file hashing");
    assertContains(statusProvider, "fileLength <= STATUS_METADATA_HASH_MAX_BYTES",
        "remote fallback metadata marker recording should hash only bounded-size files");
    assertContains(statusProvider, "String contentSha256 = null",
        "remote fallback metadata marker recording should use mtime-only metadata for large files");
    assertContains(statusProvider, "shouldRecordRemoteMetadata(recursive, localItems.size()",
        "remote fallback should gate metadata marker recording by recursive refresh size");
    assertContains(statusProvider, "if (recordRemoteMetadata",
        "large recursive remote fallback should guard metadata marker writes");
    assertContains(statusProvider, "&& recordVerifiedMetadataIfClean",
        "large recursive remote fallback should skip bulk metadata marker writes");
    assertContains(statusProvider, "localStateSnapshot.recordVerifiedMetadata",
        "small remote fallback should batch metadata marker writes through the per-refresh snapshot");
    assertContains(statusProvider, "recordedEntries.add(entry.copy())",
        "metadata marker writes should be persisted once at refresh end");
    assertContains(statusProvider, "HashSet<String> removedKeys = exactVerifiedEntryKeys(removedEntries)",
        "verified-marker flush should build keyed removal sets instead of nested list scans");
    assertContains(statusProvider, "HashSet<String> replacementKeys = workspaceLocalKeys(recordedEntries)",
        "verified-marker flush should remove replacements in one current-entry pass");
    assertNotContains(statusProvider, "removeCurrentByWorkspaceAndLocalPath",
        "verified-marker flush must not scan the current store once per recorded entry");
    assertNotContains(statusProvider, "RestTfvcPendingAddStore.save(state, addEntries)",
        "pending-add cleanup must not overwrite concurrent store additions with the stale refresh snapshot");
    assertNotContains(statusProvider, "RestTfvcPendingRemoveStore.save(state, removeEntries)",
        "pending-remove cleanup must not overwrite concurrent store additions with the stale refresh snapshot");
    assertNotContains(statusProvider, "RestTfvcPendingDeleteStore.save(state, deleteEntries)",
        "pending-delete cleanup must not overwrite concurrent store additions with the stale refresh snapshot");
    assertNotContains(statusProvider, "RestTfvcVerifiedLocalVersionStore.save(state, entries)",
        "verified-marker cleanup must not overwrite concurrent store additions with the stale refresh snapshot");
    assertNotContains(statusProvider, "RestTfvcVerifiedLocalVersionStore.findValid(project, workspace",
        "status provider must not reload verified local-version state for every file");

    assertContainsNear(serverStatus, "class LocalPendingRemove",
        "statusVisitor.unversioned(localPath, localItemExists, this)", 1600,
        "source-owned Remove from TFS keep-local rows should render as unversioned, not deleted");
    assertContains(serverStatus, "public final int latestVer",
        "status visitor should preserve server latest changeset for stale-marker repair after check-in");
    assertContains(serverStatus, "extendedItem.getLatest()",
        "server status created from remote metadata should carry the latest server changeset");
    assertContains(changeListBuilder, "processLocallyDeletedFile(localPath)",
        "status visitor should still support true locally deleted files");
    assertContains(changeListBuilder, "scheduledForDeletion",
        "status visitor should still support explicit TFVC scheduled deletions");
    assertOrder(checkedOutForEdit, "TFSContentRevision baseRevision",
        "shouldSuppressLocalWorkspaceIdenticalEdit(localPath, serverStatus, baseRevision)",
        "checked-out edits should test cached base/local content before adding a Local Changes row");
    assertOrder(checkedOutForEdit, "shouldSuppressLocalWorkspaceIdenticalEdit(localPath, serverStatus, baseRevision)",
        "this.myChangelistBuilder.processChange",
        "content-identical local workspace edits must be suppressed before processChange");
    assertContains(identicalSuppressor, "this.myWorkspace.isLocal()",
        "content-identical suppression should be limited to local workspaces");
    assertContains(identicalSuppressor, "baseRevision.getCachedContentAsBytes()",
        "content-identical suppression must use cached base content instead of forcing REST/SOAP download during refresh");
    assertContains(identicalSuppressor, "Arrays.equals(localContent, baseContent)",
        "content-identical suppression should compare exact bytes");
    assertContains(identicalSuppressor, "recordVerifiedCleanLocalVersion",
        "suppressed identical edits should record a verified local version marker for later refreshes");
    assertContains(changeListBuilder, "shouldSuppressLocalWorkspaceStaleBaseEditAtLatest",
        "status visitor should repair already-persisted stale markers when local bytes match the latest server version");
    assertContains(changeListBuilder, "serverStatus.latestVer <= serverStatus.localVer",
        "stale-marker repair should run only when the server latest version is newer than the marker base");
    assertContains(changeListBuilder, "serverStatus.latestVer",
        "stale-marker repair should record the latest committed changeset, not the stale base changeset");
    assertContains(changeListBuilder, "RestTfvcVerifiedLocalVersionStore.recordVerifiedContent",
        "status visitor should persist verified local version markers when a stale edit is proven clean");
    assertContains(tfsContentRevision, "public byte[] getCachedContentAsBytes()",
        "TFS content revisions should expose non-downloading cached bytes for stale identical edit suppression");
    assertContains(tfsContentRevision, "TFSContentStoreFactory.find",
        "cached content lookup should use the existing TFVC tmp content store");
    assertNotContains(identicalSuppressor, "getContentAsBytes()",
        "content-identical suppression must not download base content during Local Changes refresh");

    System.out.println("All status-provider local existence tests passed");
  }

  private static String source(String path) throws IOException {
    return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
  }

  private static void assertContains(String text, String expected, String message) {
    if (!text.contains(expected)) {
      throw new AssertionError(message + ": missing <" + expected + ">");
    }
  }

  private static void assertNotContains(String text, String expected, String message) {
    if (text.contains(expected)) {
      throw new AssertionError(message + ": unexpected <" + expected + ">");
    }
  }

  private static void assertOrder(String text, String first, String second, String message) {
    int firstIndex = text.indexOf(first);
    int secondIndex = text.indexOf(second);
    if (firstIndex < 0 || secondIndex < 0 || firstIndex > secondIndex) {
      throw new AssertionError(message + ": expected <" + first + "> before <" + second + ">");
    }
  }

  private static void assertContainsNear(String text, String anchor, String expected, int maxDistance, String message) {
    int anchorIndex = text.indexOf(anchor);
    int expectedIndex = anchorIndex >= 0 ? text.indexOf(expected, anchorIndex) : -1;
    if (anchorIndex < 0 || expectedIndex < 0 || expectedIndex - anchorIndex > maxDistance) {
      throw new AssertionError(message + ": expected <" + expected + "> near <" + anchor + ">");
    }
  }

  private static String methodSource(String text, String signature) {
    int start = text.indexOf(signature);
    if (start < 0) {
      throw new AssertionError("method not found: " + signature);
    }
    int nextMethod = text.indexOf("\n   private ", start + signature.length());
    if (nextMethod < 0) {
      nextMethod = text.indexOf("\n   public ", start + signature.length());
    }
    return nextMethod < 0 ? text.substring(start) : text.substring(start, nextMethod);
  }
}
