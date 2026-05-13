package org.jetbrains.tfsIntegration.actions;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class UpdateFileActionTestRunner {
  private UpdateFileActionTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    String pluginXml = source("src/main/resources/META-INF/plugin.xml");
    String action = source("src/main/java/org/jetbrains/tfsIntegration/actions/UpdateFileAction.java");
    String editorNotificationProvider =
        source("src/main/java/org/jetbrains/tfsIntegration/actions/UpdateFileEditorNotificationProvider.java");
    String updateEnvironment = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSUpdateEnvironment.java");
    String versionControlServer = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/VersionControlServer.java");
    String restWorkspaceUpdate =
        source("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcLocalWorkspaceUpdateService.java");
    String externalUpdate = source("src/main/java/org/jetbrains/tfsIntegration/core/ExternalTfvcUpdateService.java");
    String externalSettings = source("src/main/java/org/jetbrains/tfsIntegration/core/ExternalTfvcUpdateSettings.java");
    String updateSettingsForm = source("src/main/java/org/jetbrains/tfsIntegration/ui/UpdateSettingsForm.java");
    String verifiedStore = source("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcVerifiedLocalVersionStore.java");
    String verifiedEntry = source("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcVerifiedLocalVersionEntry.java");
    String statusProvider = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/StatusProvider.java");
    String bootstrap = source("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcLocalVersionBootstrap.java");
    String explicitMappingProvider =
        source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/RestTfvcExplicitWorkspaceMappingProvider.java");
    String ideCheckinAdapter =
        source("src/main/java/org/jetbrains/tfsIntegration/tfvc/RestTfvcIdeCheckinAdapter.java");
    String resolveConflictsForm = source("src/main/java/org/jetbrains/tfsIntegration/ui/ResolveConflictsForm.java");
    String contentTriplet = source("src/main/java/org/jetbrains/tfsIntegration/ui/ContentTriplet.java");
    String dialogContentMerger =
        source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/conflicts/DialogContentMerger.java");
    String resolveConflictHelper =
        source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/conflicts/ResolveConflictHelper.java");
    String checkinEnvironment = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSCheckinEnvironment.java");

    assertContains(pluginXml, "Tfs.UpdateFile", "plugin.xml should register the one-file update action");
    assertContains(pluginXml, "UpdateFileAction", "plugin.xml should point to UpdateFileAction");
    assertContains(pluginXml, "Update File from TFS", "plugin.xml should expose clear user-visible action text");
    assertContains(pluginXml, "editorNotificationProvider", "plugin.xml should register a TFS editor notification provider");
    assertContains(pluginXml, "UpdateFileEditorNotificationProvider",
        "plugin.xml should register the one-file TFS update editor notification provider");
    assertOrder(pluginXml, "<reference id=\"UpdateFiles\"/>", "Tfs.UpdateFile",
        "one-file update action should be placed near the standard update action");

    assertContains(action, "files.length == 1", "action should only enable for exactly one selected file");
    assertContains(action, "file.isDirectory()", "action should reject directory updates");
    assertContains(action, "TFSVcs.isUnderTFS", "action should only enable for TFS-mapped files");
    assertContains(action, "FileStatus.OBSOLETE", "action should be available for outdated files");
    assertContains(action, "FileStatus.MODIFIED", "action should be available for modified files");
    assertContains(action, "VersionControlServer.GetRequestParams", "action should use the TFVC get/apply path");
    assertContains(action, "RecursionType.None", "action should request only the selected file");
    assertContains(action, "LatestVersionSpec.INSTANCE", "action should update to the latest version");
    assertContains(action, "ApplyGetOperations.execute", "action should apply get operations and local version updates");
    assertContains(action, "queryConflicts", "action should query conflicts for the selected file");
    assertContains(action, "TfsPostUpdateRefresh.scheduleLocalChangeFiles(project, Collections.singletonList(localPath))",
        "action should coalesce selected-file refreshes through the shared post-refresh scheduler");
    assertContains(action, "fireRevisionChanged", "action should notify VCS revision state after update");
    assertContains(action, "CommittedChangesCache.getInstanceIfCreated",
        "action should update IntelliJ's incoming changes cache after one-file update");
    assertContains(action, "cache.processUpdatedFiles",
        "action should mark the updated file as processed in the incoming changes cache");
    assertContains(action, "UpdatedFiles.create()",
        "action should build an IntelliJ updated-files payload for the selected file");
    assertContains(action, "FileGroup.UPDATED_ID",
        "action should classify the selected file as updated for incoming-cache invalidation");
    assertContains(action, "TfsPostUpdateRefresh.scheduleLocalChangeFiles(project, Collections.singletonList(localPath))",
        "one-file update should explicitly queue the selected file for Local Changes refresh");
    assertContains(action, "invalidateLocalChangeState(project, file, localPath)",
        "one-file update should reuse one-file Local Changes invalidation before and after incoming-cache processing");
    assertNotContains(action, "ChangeListManager.getInstance(project).scheduleUpdate()",
        "one-file update should not schedule a duplicate changelist refresh outside the shared coalescer");
    assertContains(action, "EditorNotifications.getInstance(project).updateNotifications(file)",
        "action should refresh editor banners after one-file update");
    assertContains(action, "updateSingleFileWithProgress",
        "action should expose the same one-file update path to editor notifications");
    assertContains(action, "isSupportedUpdateFile",
        "action should expose the same enablement guard to editor notifications");
    assertOrder(action, "ApplyGetOperations.execute", "updatedFiles, ApplyGetOperations.DownloadMode.ALLOW",
        "one-file update should feed get/apply results into IntelliJ's UpdatedFiles payload");
    assertOrder(action,
        "TfsPostUpdateRefresh.scheduleLocalChangeFiles(project, Collections.singletonList(localPath))",
        "vcs.fireRevisionChanged()",
        "one-file update should queue selected-path refresh before firing revision-state changes");
    assertContains(action, "public void consume(List<CommittedChangeList> ignored)",
        "one-file update should use an incoming-cache callback");
    assertNotContains(action, "TfsFileUtil.markFileDirty(project, localPath)",
        "one-file update should avoid duplicate direct dirtying outside the shared coalescer");
    assertOrder(action, "SafeMergeResult safeMergeResult", "ApplyGetOperations.execute",
        "one-file update should attempt safe stale-edit merge before applying server get operations");
    assertContains(action, "ByteLineThreeWayMerge.merge",
        "one-file update should auto-merge non-overlapping line edits before showing conflict UI");
    assertContains(action, "ByteLineThreeWayMerge.canAutoMerge",
        "one-file update should guard auto-merge by LCS complexity instead of arbitrary file byte size");
    assertContains(resolveConflictHelper, "ByteLineThreeWayMerge.canAutoMerge",
        "legacy conflict merge should auto-merge non-conflicting current/base/latest content before showing UI");
    assertContains(resolveConflictHelper, "serverContentRevision(conflict)",
        "legacy conflict merge should title the server pane with the revision used for server content");
    assertOrder(resolveConflictHelper,
        "ByteLineThreeWayMerge.canAutoMerge(contentTriplet.baseContent, contentTriplet.localContent, contentTriplet.serverContent)",
        "ConflictsEnvironment.getContentMerger().mergeContent",
        "legacy conflict merge should only open UI after bounded auto-merge cannot resolve the file");
    assertContains(checkinEnvironment, "ByteLineThreeWayMerge.canAutoMerge(baseContent, localContent, latestContent)",
        "stale check-in recovery should auto-merge non-conflicting base/local/latest content before showing UI");
    assertOrder(checkinEnvironment,
        "ByteLineThreeWayMerge.merge(baseContent, localContent, latestContent)",
        "showOutdatedEditMergeDialog",
        "stale check-in recovery should only open UI after auto-merge cannot resolve the file");
    assertContains(action, "showMergeDialog(project, localPath, item.getLatest(), baseContent, localContent, latestContent)",
        "manual merge dialog should receive base, user local, and latest server bytes in that order");
    assertOrder(action, "ByteLineThreeWayMerge.canAutoMerge(baseContent, localContent, latestContent)",
        "ByteLineThreeWayMerge.merge(baseContent, localContent, latestContent)",
        "one-file update should only run the quadratic auto-merge when the line matrix is bounded");
    assertOrder(action, "ByteLineThreeWayMerge.merge(baseContent, localContent, latestContent)",
        "showMergeDialog(project, localPath, item.getLatest(), baseContent, localContent, latestContent)",
        "manual merge fallback must use the same base/local/latest tuple as auto-merge");
    assertNotContains(action, "SAFE_MERGE_MAX_BYTES",
        "one-file update should not reject large XML files using an arbitrary 5 MiB byte limit");
    assertNotContains(action, "locally edited file is larger than",
        "one-file update should not refuse large local files before attempting manual merge");
    assertNotContains(action, "base/latest server content is larger than",
        "one-file update should not refuse large server versions before attempting manual merge");
    assertContains(action, "saveLocalDocumentSnapshot(localPath)",
        "one-file merge should synchronize the editor document before reading local bytes");
    assertContains(action, "FileDocumentManager.getInstance().saveDocument(document)",
        "one-file merge should save the cached editor document before local/server comparison");
    assertOrder(action, "saveLocalDocumentSnapshot(localPath)", "Files.readAllBytes(localFile.toPath())",
        "one-file merge should read local bytes only after the editor document is synchronized");
    assertContains(action, "writeLocalContent(localPath, localContent)",
        "one-file update should restore original local content when merge is cancelled");
    assertContains(action, "updateLocalVersionOnly",
        "one-file stale-edit merge should update local version only after merge succeeds");
    assertContains(action, "recordLatestBaseContent",
        "one-file update should record the latest server base after update or merge");
    assertContains(action, "RestTfvcVerifiedLocalVersionStore.recordVerifiedBaseContent",
        "one-file update should preserve latest-server base markers even when local edits remain after merge");
    assertContains(action, "knownLatestContent != null",
        "one-file safe merge should reuse already downloaded latest bytes instead of downloading them again");
    assertOrder(action, "updateLocalVersionOnly(project, workspace, item, localPath);",
        "recordLatestBaseContent(project, workspace, item, localPath, serverPath, latestContent)",
        "one-file stale-edit merge should advance local version before recording latest base marker");
    assertContains(action, "No server content was applied",
        "one-file stale-edit refusal should tell users that local content was not overwritten");
    assertContains(action, "triplet.baseContent = baseContent",
        "one-file merge dialog base side should use the verified base content");
    assertContains(action, "triplet.localContent = localContent",
        "one-file merge dialog local side should use the user's current local content");
    assertContains(action, "triplet.serverContent = latestContent",
        "one-file merge dialog server side should use the latest TFVC content");
    assertNotContains(action, "triplet.initialResultContent",
        "one-file merge dialog must not replace IntelliJ's base input with local content");

	    assertContains(editorNotificationProvider, "EditorNotifications.Provider<EditorNotificationPanel>",
	        "editor notification provider should use IntelliJ editor notification API");
	    assertContains(editorNotificationProvider, "implements DumbAware",
	        "editor notification provider should be available while IntelliJ is indexing");
	    assertContains(editorNotificationProvider, "FileStatus.OBSOLETE",
	        "editor notification provider should show only for outdated files");
	    assertContains(editorNotificationProvider, "CommittedChangesCache.getInstanceIfCreated",
	        "editor notification provider should use the same incoming-change cache signal as IntelliJ's outdated banner");
	    assertContains(editorNotificationProvider, "getIncomingChangeList(file)",
	        "editor notification provider should appear when the platform outdated-file banner is backed by incoming changes");
	    assertContains(editorNotificationProvider, "UpdateFileAction.isSupportedUpdateFile",
	        "editor notification provider should reuse action enablement");
    assertContains(editorNotificationProvider, "isCurrentByVerifiedLocalState(project, file",
        "editor notification provider should suppress stale update banners using source-owned verified local state");
    assertContains(editorNotificationProvider, "RestTfvcVerifiedLocalVersionStore.find(",
        "editor notification provider should inspect verified local-version markers without remote TFVC lookup");
    assertContains(editorNotificationProvider, "marker.getLocalVersion() >= incomingVersion",
        "editor notification provider should suppress incoming-cache banners already covered by verified local version");
    assertContains(editorNotificationProvider, "RestTfvcUpdateBaselineStore.load",
        "editor notification provider should also suppress stale incoming banners covered by an Update Project baseline");
    assertOrder(editorNotificationProvider,
        "if (!isOutdated(project, file))",
        "new EditorNotificationPanel",
        "verified-current suppression must run before the update banner is created");
    assertNotContains(editorNotificationProvider, "TfsUtil.getWorkspaceAndExtendedItem",
        "editor notification rendering must not perform remote TFVC item lookup");
    assertNotContains(editorNotificationProvider, "RestTfvcVerifiedLocalVersionStore.findValid",
        "editor notification rendering should not delete verified markers while deciding whether to show a banner");
    assertContains(editorNotificationProvider, "UpdateFileAction.updateSingleFileWithProgress",
        "editor notification provider should call one-file update, not Update Project");
    assertContains(editorNotificationProvider, "EditorNotifications.getInstance(project).updateNotifications(file)",
        "editor notification provider should refresh its panel after one-file update");
    assertNotContains(editorNotificationProvider, "Vcs.UpdateProject",
        "editor notification provider must not call the broad Update Project action");

    assertNotContains(action, "TFSUpdateEnvironment", "one-file action should not invoke broad project update");
    assertNotContains(action, "updateDirectories", "one-file action should not invoke broad directory update");
    assertNotContains(action, "createChangeset", "one-file action must not perform check-in");
    assertNotContains(action, "RestTfvcCheckinService", "one-file action must not route through REST check-in");
    assertNotContains(action, "BranchAction", "one-file action must not touch branch");
    assertNotContains(action, "MergeBranchAction", "one-file action must not touch merge");
    assertNotContains(action, "LockAction", "one-file action must not touch lock");
    assertNotContains(action, "tf.exe", "one-file action must not invoke tf.exe");

    assertContains(updateEnvironment, "updateRecursionType(path, updateRecursively)",
        "standard update should choose recursion per selected path");
    assertContains(updateEnvironment, "private static RecursionType updateRecursionType",
        "standard update should have a file-aware update recursion helper");
    assertContains(updateEnvironment, "return RecursionType.None;",
        "standard update should support non-recursive one-file update/conflict scans");
    assertContains(updateEnvironment, "WorkstationHelper.processByWorkspacesWithExplicitMappings(Arrays.asList(contentRoots)",
        "standard update should group through explicit/cached mappings before legacy workspace discovery");
    assertContains(updateEnvironment, "RestTfvcLocalWorkspaceUpdateService.tryUpdateLatest",
        "standard update should try the source-owned REST latest update path before SOAP get");
    assertContains(updateEnvironment, "ExternalTfvcUpdateService.tryUpdateLatest",
        "standard update should expose external command-line update only as an explicit fallback after REST declines");
    assertOrder(updateEnvironment,
        "RestTfvcLocalWorkspaceUpdateService.tryUpdateLatest",
        "ExternalTfvcUpdateService.tryUpdateLatest",
        "external command-line update must not run before the source-owned REST path has declined");
    assertOrder(updateEnvironment,
        "ExternalTfvcUpdateService.tryUpdateLatest",
        "executeInitialGet",
        "external command-line update should still run before the legacy SOAP update fallback");
    assertContains(updateEnvironment, "fullScanRows=",
        "standard update should surface REST full-scan row diagnostics");
    assertContains(updateEnvironment, "skippedUnsupported=",
        "standard update should surface REST unsupported-row diagnostics");
    assertContains(updateSettingsForm,
        "Use external TF command-line update when a real $tf workspace is found",
        "Update Project options should expose the external update mode as an explicit opt-in only");
    assertContains(updateSettingsForm, "ExternalTfvcUpdateSettings.isEnabled",
        "Update Project options should read the opt-in external update setting");
    assertContains(updateSettingsForm, "ExternalTfvcUpdateSettings.setEnabled",
        "Update Project options should persist the opt-in external update setting");
    assertContains(externalSettings, "getBoolean(ENABLED_KEY, false)",
        "external TF update must be disabled by default");
    assertContains(externalUpdate, "!ExternalTfvcUpdateSettings.isEnabled(project)",
        "external TF update must be gated by the explicit project option");
    assertContains(externalUpdate, "workspace.isLocal()",
        "external TF update should run only for real local workspaces");
    assertContains(externalUpdate, "RestTfvcLocalVersionBootstrap.findLocalVersionTable",
        "external TF update should run only when a real $tf local-version table is found");
    assertContains(externalUpdate, "RestTfvcLocalVersionBootstrap.clearCachedTables()",
        "external TF update should invalidate cached $tf tables after a successful command-line update");
    assertContains(externalUpdate, "RestTfvcLocalVersionBootstrap.loadAndSeed(state",
        "external TF update should reseed plugin-owned baselines from the refreshed $tf table");
    assertContains(externalUpdate, "args.add(\"get\")",
        "external TF update should call the command-line update operation only in the opt-in service");
    assertNotContains(externalUpdate, "tf.exe",
        "external TF update must not hard-code a Windows-only command name");
    assertContains(restWorkspaceUpdate, "RestTfvcLocalVersionBootstrap.loadAndSeed(project, workspace, bootstrapRoots(roots))",
        "REST Update Project should bootstrap compact $tf local-version state before loading REST markers");
    assertContains(restWorkspaceUpdate, "VerifiedLocalVersionSnapshot.load(project, workspace, tfLocalVersionBootstrap)",
        "REST Update Project should load verified local-version markers once per update");
    assertOrder(restWorkspaceUpdate,
        "RestTfvcLocalVersionBootstrap.loadAndSeed(project, workspace, bootstrapRoots(roots))",
        "VerifiedLocalVersionSnapshot.load(project, workspace, tfLocalVersionBootstrap)",
        "REST Update Project should load $tf bootstrap before verified local-version markers");
    assertContains(restWorkspaceUpdate, "PendingStoresSnapshot.load(project, workspace)",
        "REST Update Project should load pending source-owned state once per update");
    assertContains(restWorkspaceUpdate, "UpdateBaselineSnapshot.load(project, workspace)",
        "REST Update Project should load root update baselines once per update");
    assertContains(restWorkspaceUpdate, "updateRootIncrementally(project, workspace, modernVcs, root",
        "REST Update Project should try a changeset-delta update before any full recursive scan");
    assertContains(restWorkspaceUpdate, "baselineSnapshot.findBaseline(root)",
        "REST Update Project delta updates should start from the persisted root baseline");
    assertContains(restWorkspaceUpdate, "latestRootChangesetAfterBaseline(root, baselineChangeset, result)",
        "REST Update Project should use the local root baseline/version table to snapshot the server head cheaply");
    assertContains(restWorkspaceUpdate, ".toId(Integer.valueOf(latestAtStart))",
        "REST Update Project delta replay should have a stable server upper changeset bound");
    assertContains(restWorkspaceUpdate, "listChangesets(root, query, PageRequest.first(CHANGESET_PAGE_SIZE), baselineChangeset)",
        "REST Update Project delta updates should query changed changesets instead of listing the whole tree");
    assertContains(restWorkspaceUpdate, "estimatedFullScanPages(root, PAGE_SIZE)",
        "REST Update Project should estimate full-scan REST page cost before replaying many changesets");
    assertContains(restWorkspaceUpdate, "shouldPreferFullScanByCallCost",
        "REST Update Project should switch plans by estimated REST call cost, not arbitrary changeset limits");
    assertContains(restWorkspaceUpdate,
        "TFVC REST Update Project delta switched to full REST scan by remote-call estimate",
        "REST Update Project should diagnose cost-based delta-to-full-scan switches");
    assertContains(restWorkspaceUpdate,
        "Integer.getInteger(\"org.jetbrains.tfsIntegration.update.restDeltaChangeThreads\", 6)",
        "REST Update Project should use bounded configurable parallel changeset-change loading");
    assertContains(restWorkspaceUpdate, "Math.min(6,",
        "REST Update Project should cap parallel changeset-change loading at six workers");
    assertContains(restWorkspaceUpdate,
        "Integer.getInteger(\"org.jetbrains.tfsIntegration.update.restFileDownloadThreads\", 6)",
        "REST Update Project should default parallel file downloads to six workers");
    assertContains(restWorkspaceUpdate,
        "private static final int FILE_DOWNLOAD_THREAD_COUNT = Math.max(1, Math.min(6,",
        "REST Update Project should cap parallel file downloads at six workers");
    assertContains(restWorkspaceUpdate, "newFileDownloadExecutor(workerCount)",
        "REST Update Project should use a bounded worker pool for parallel file downloads");
    assertContains(restWorkspaceUpdate, "CompletionService<DownloadedFile>",
        "REST Update Project should collect parallel file downloads without blocking on submission order");
    assertContains(restWorkspaceUpdate, "Future<DownloadedFile>",
        "REST Update Project should isolate parallel file-download workers from shared update state");
    assertContains(restWorkspaceUpdate,
        "Integer.getInteger(\"org.jetbrains.tfsIntegration.update.restChildDirectoryMetadataThreads\", 6)",
        "REST Update Project should default parallel stale child-directory metadata scans to six workers");
    assertContains(restWorkspaceUpdate,
        "private static final int CHILD_DIRECTORY_METADATA_THREAD_COUNT = Math.max(1, Math.min(6,",
        "REST Update Project should cap stale child-directory metadata scan workers at six");
    assertContains(restWorkspaceUpdate, "loadChildDirectoryMetadataInParallel(",
        "REST Update Project should load stale child-directory metadata through a bounded parallel phase");
    assertContains(restWorkspaceUpdate, "CompletionService<DirectoryMetadataScan>",
        "REST Update Project should collect parallel child-directory metadata scans by completion");
    assertContains(restWorkspaceUpdate, "Future<DirectoryMetadataScan>",
        "REST Update Project should isolate child-directory metadata workers from shared update state");
    assertContains(restWorkspaceUpdate, "newChildDirectoryMetadataExecutor(workerCount)",
        "REST Update Project should use a bounded worker pool for child-directory metadata scans");
    assertContains(restWorkspaceUpdate, "scans.set(scan.order, scan)",
        "REST Update Project should restore deterministic child-directory order before serial apply");
    assertNotContains(restWorkspaceUpdate, "restDeltaMax",
        "REST Update Project must not rely on arbitrary delta size/time limits");
    assertNotContains(restWorkspaceUpdate, "MAX_DELTA",
        "REST Update Project must not rely on arbitrary delta size/time limits");
    assertNotContains(restWorkspaceUpdate, "DeltaBudget",
        "REST Update Project must not rely on arbitrary delta size/time limits");
    assertNotContains(restWorkspaceUpdate, "restDeltaLimit",
        "REST Update Project must not rely on arbitrary delta size/time limits");
    assertNotContains(restWorkspaceUpdate, "delta budget",
        "REST Update Project must not rely on arbitrary delta size/time limits");
    assertContains(restWorkspaceUpdate, "TFVC REST Update Project delta refused; falling back to full REST scan",
        "REST Update Project should visibly fall back only when delta pagination is unsafe");
    assertContains(restWorkspaceUpdate, "delta changeset pagination did not advance",
        "REST Update Project should avoid infinite delta changeset pagination");
    assertContains(restWorkspaceUpdate, "delta changeset changes pagination did not advance",
        "REST Update Project should avoid infinite changeset-change pagination");
    assertContains(restWorkspaceUpdate, "changePageFingerprint",
        "REST Update Project should detect repeated changeset-change pages without arbitrary limits");
    assertContains(restWorkspaceUpdate, "TFVC REST Update Project delta still running",
        "REST Update Project should emit visible progress while loading changeset deltas");
    assertContains(restWorkspaceUpdate, "loadDeltaChangesInParallel(root, changesetIds, result)",
        "REST Update Project delta updates should load per-changeset change details through a bounded parallel phase");
    assertContains(restWorkspaceUpdate, "collectDeltaChanges(root, loadedChangeset, deltaByServerPath, result)",
        "REST Update Project delta updates should merge changed paths from each newer changeset serially");
    assertContains(restWorkspaceUpdate, "Future<LoadedChangesetChanges>",
        "REST Update Project should isolate parallel changeset-change workers from shared update state");
    assertContains(restWorkspaceUpdate, "newDeltaChangeExecutor(workerCount)",
        "REST Update Project should use a bounded worker pool for parallel changeset-change loading");
    assertContains(restWorkspaceUpdate, "CompletionService<LoadedChangesetChanges>",
        "REST Update Project should detect failed parallel changeset-change loads without waiting on submission order");
    assertContains(restWorkspaceUpdate, "loaded.set(changes.order, changes)",
        "REST Update Project should restore original changeset order before serial delta merge");
    assertContains(restWorkspaceUpdate, "result.deltaChangePages += changes.pageCount",
        "REST Update Project should aggregate parallel page counters on the coordinator thread");
    assertContains(restWorkspaceUpdate, "result.deltaChangeRows += changes.rowCount",
        "REST Update Project should aggregate parallel row counters on the coordinator thread");
    assertContains(restWorkspaceUpdate, "catch (ProcessCanceledException e)",
        "REST Update Project should propagate cancellation instead of turning it into VCS errors");
    assertNotContains(restWorkspaceUpdate, "ConcurrentHashMap<String, DeltaChange>",
        "REST Update Project must not coalesce changed paths by parallel completion order");
    assertOrder(restWorkspaceUpdate,
        "shouldPreferFullScanByCallCost",
        "loadDeltaChangesInParallel(root, changesetIds, result)",
        "REST Update Project should choose full-scan-vs-delta before loading per-changeset change details");
    assertOrder(restWorkspaceUpdate,
        "loadDeltaChangesInParallel(root, changesetIds, result)",
        "collectDeltaChanges(root, loadedChangeset, deltaByServerPath, result)",
        "REST Update Project should complete parallel loading before deterministic serial delta merge");
    assertContains(restWorkspaceUpdate, "getChangesetChanges(client, changesetId, request)",
        "REST Update Project delta updates should page changed items for each newer changeset");
    assertContains(restWorkspaceUpdate, "client.getChangeset(changesetId, CHANGESET_EMBEDDED_CHANGE_LIMIT, false, true)",
        "REST Update Project delta updates should fallback to embedded changes when the changes endpoint is missing");
    assertOrder(restWorkspaceUpdate,
        "updateRootIncrementally(project, workspace, modernVcs, root",
        "Page<TfvcItem> page = listItems(root, \"Full\", fullScanVersion",
        "REST Update Project should only run full tree metadata scans after the delta path declines the root");
    assertContains(restWorkspaceUpdate, "requireLatestRootChangeset(root, result)",
        "REST Update Project full scans should require a stable changeset snapshot");
    assertContains(restWorkspaceUpdate, "TfvcVersionDescriptor fullScanVersion = TfvcVersionDescriptor.changeset(fullScanChangeset)",
        "REST Update Project full scans should use a stable changeset snapshot instead of moving Latest pages");
    assertContains(restWorkspaceUpdate, "updateRootByDirectoryWatermarks(project, workspace, modernVcs, root",
        "REST Update Project full scans should route through directory watermark handling");
    assertContains(restWorkspaceUpdate, "listImmediateItems(root, fullScanVersion, result)",
        "REST Update Project directory watermarks should list immediate child folders before scanning");
    assertContains(restWorkspaceUpdate, "listItems(root, \"OneLevel\", fullScanVersion",
        "REST Update Project directory watermarks should use one-level REST listing for child roots");
    assertContains(restWorkspaceUpdate,
        "Page<TfvcItem> page = listItems(root, \"OneLevel\", fullScanVersion, PageRequest.first(PAGE_SIZE))",
        "REST Update Project directory watermark one-level listing should start with bounded metadata paging");
    assertContains(restWorkspaceUpdate,
        "page = listItems(root, \"OneLevel\", fullScanVersion, page.nextRequest())",
        "REST Update Project directory watermark one-level listing should follow continuation pages");
    assertContains(restWorkspaceUpdate, "DirectoryWatermarkPaginationException",
        "REST Update Project directory watermark pagination should have a local non-fatal fallback signal");
    assertContains(restWorkspaceUpdate, "one-level pagination did not advance",
        "REST Update Project directory watermark listing should detect repeated continuation pages");
    assertContains(restWorkspaceUpdate, "one-level pagination returned an empty continuation",
        "REST Update Project directory watermark listing should detect empty continuation pages");
    assertContains(restWorkspaceUpdate,
        "TFVC REST Update Project directory watermarks refused; falling back to full REST scan",
        "REST Update Project should degrade unsafe directory watermark pagination to a full root scan");
    assertContains(restWorkspaceUpdate, "directoryWatermarkFallbacks",
        "REST Update Project diagnostics should expose directory watermark fallbacks");
    assertOrder(restWorkspaceUpdate,
        "catch (DirectoryWatermarkPaginationException e)",
        "scanFullRoot(project, workspace, modernVcs, root, fullScanVersion",
        "REST Update Project should recover unsafe directory watermark pagination by scanning the full root");
    assertOrder(restWorkspaceUpdate,
        "String fingerprint = itemPageFingerprint(page.getValues())",
        "page = listItems(root, \"OneLevel\", fullScanVersion, page.nextRequest())",
        "REST Update Project one-level pagination should fingerprint each page before requesting the next continuation");
    assertOrder(restWorkspaceUpdate,
        "items.addAll(page.getValues())",
        "page = listItems(root, \"OneLevel\", fullScanVersion, page.nextRequest())",
        "REST Update Project one-level pagination should accumulate the current page before advancing");
    assertContains(restWorkspaceUpdate, "hasAnyImmediateDirectoryBaseline(root, immediateItems, baselineSnapshot)",
        "REST Update Project should preserve a single full scan when no child watermarks exist yet");
    assertContains(restWorkspaceUpdate, "recordImmediateDirectoryBaselines(root, immediateItems, baselineSnapshot",
        "REST Update Project should seed child directory watermarks after a clean first full scan");
    assertContains(restWorkspaceUpdate, "baselineSnapshot.isCurrent(childRoot, result)",
        "REST Update Project should skip a child directory when its watermark is current");
    assertContains(restWorkspaceUpdate, "removeDeleteCandidatesUnderRoot(childRoot, serverDeleteCandidates)",
        "REST Update Project should not delete skipped child files during parent reconciliation");
    assertContains(restWorkspaceUpdate, "extractDeleteCandidatesUnderRoot(childRoot, serverDeleteCandidates)",
        "REST Update Project should reconcile scanned child delete candidates before advancing that child watermark");
    assertOrder(restWorkspaceUpdate,
        "loadChildDirectoryMetadataInParallel(root, childScanRequests, fullScanVersion, result)",
        "applyChildDirectoryScans(project, workspace, modernVcs, childScanRequests, childScans",
        "REST Update Project should complete child metadata loading before serial apply");
    assertOrder(restWorkspaceUpdate,
        "applyFullScanItems(project, workspace, modernVcs, childRoot, scan.items",
        "reconcileServerDeletedVerifiedFiles(childRoot, childDeleteCandidates",
        "REST Update Project should reconcile server-deleted files only after serial child apply");
    assertContains(restWorkspaceUpdate, "reconcileServerDeletedVerifiedFiles(childRoot, childDeleteCandidates",
        "REST Update Project should reconcile server-deleted files per scanned child directory");
    assertContains(restWorkspaceUpdate, "verifiedSnapshot.hasMarkerUnderRoot(childRoot)",
        "REST Update Project should not record empty child directory watermarks without verified file state");
    assertContains(restWorkspaceUpdate, "directoryWatermarkSkips=",
        "REST Update Project diagnostics should expose directory watermark skips");
    assertContains(restWorkspaceUpdate, "directoryWatermarkScans=",
        "REST Update Project diagnostics should expose directory watermark scans");
    assertContains(restWorkspaceUpdate, "baselineSnapshot.record(root, fullScanChangeset)",
        "REST Update Project should persist the stable full-scan snapshot as the root baseline");
    assertContains(restWorkspaceUpdate, "reconcileServerDeletedVerifiedFiles",
        "REST Update Project full scans should use the local version table to reconcile server-deleted files");
    assertContains(restWorkspaceUpdate, "serverDeleteCandidatesUnderRoot(root)",
        "REST Update Project should track only verified delete candidates instead of every remote server path");
    assertContains(restWorkspaceUpdate, "removeCurrentServerPathFromDeleteCandidates",
        "REST Update Project full scans should remove seen server paths from delete candidates while paging");
    assertContains(restWorkspaceUpdate, "isMarkerUnderRoot(entry, root)",
        "REST Update Project should enumerate verified local-version markers under the updated root");
    assertContains(restWorkspaceUpdate, "baselineSnapshot.record(root, latestAtStart)",
        "REST Update Project should persist a root baseline after safe successful delta updates");
    assertContains(restWorkspaceUpdate, "baselineSnapshot.saveIfDirty()",
        "REST Update Project should save root baselines once after the update pass");
    assertContains(restWorkspaceUpdate, "entriesByLocalPath",
        "REST Update Project should use an indexed verified-marker snapshot instead of per-file store scans");
    assertContains(restWorkspaceUpdate, "Integer.getInteger(\"org.jetbrains.tfsIntegration.update.restPageSize\", 5000)",
        "REST Update Project should use a larger metadata page to reduce large-tree round trips");
    assertContains(restWorkspaceUpdate, "deduplicateRoots(roots)",
        "REST Update Project should deduplicate overlapping update roots before full recursive scans");
    assertContains(restWorkspaceUpdate, "isCoveredByExistingRoot",
        "REST Update Project should skip nested roots already covered by a parent root");
    assertContains(restWorkspaceUpdate, "originalRootCount",
        "REST Update Project slow diagnostics should show root dedup impact");
    assertContains(restWorkspaceUpdate, "pages=",
        "REST Update Project slow diagnostics should show REST metadata page count");
    assertContains(restWorkspaceUpdate, "TFVC REST Update Project listItems slow",
        "REST Update Project should emit visible per-page slow warnings while a root scan is running");
    assertContains(restWorkspaceUpdate,
        "page = listItems(root, \"Full\", fullScanVersion, page.nextRequest())",
        "REST Update Project full scans should keep a fail-closed continuation path for pageable clients");
    assertContains(restWorkspaceUpdate, "TFVC REST Update Project listItems pagination did not advance",
        "REST Update Project full scans should detect repeated item continuation pages");
    assertContains(restWorkspaceUpdate, "TFVC REST Update Project listItems pagination returned an empty continuation",
        "REST Update Project full scans should detect empty item continuation pages");
    assertContains(restWorkspaceUpdate, "shouldFallbackAfterZeroScan",
        "REST Update Project should fail closed when a full listing returns rows but no files are scanned");
    assertContains(restWorkspaceUpdate, "TFVC REST Update Project full scan refused; listed rows but scanned no files",
        "REST Update Project zero-scan guard should be visible in diagnostics");
    assertContains(restWorkspaceUpdate, "fullScanListRows += page.getValues().size()",
        "REST Update Project should count returned rows independently from scanned file rows");
    assertContains(restWorkspaceUpdate, "skippedUnsupported=",
        "REST Update Project should log unsupported skipped rows in completion and fallback diagnostics");
    assertOrder(restWorkspaceUpdate,
        "String fingerprint = itemPageFingerprint(page.getValues())",
        "page = listItems(root, \"Full\", fullScanVersion, page.nextRequest())",
        "REST Update Project full-scan pagination should fingerprint each page before requesting the next continuation");
    assertContains(restWorkspaceUpdate, "findMarker(localPath, serverPath)",
        "REST Update Project should inspect verified marker metadata before hashing local content");
    assertContains(restWorkspaceUpdate, "marker.getLocalVersion() >= item.getVersion()",
        "REST Update Project should skip already-current verified files without reading local content");
    assertContains(restWorkspaceUpdate,
        "if (sameItem(marker, item) && marker.getLocalVersion() >= item.getVersion())",
        "REST Update Project should skip already-current verified files before local content hashing");
    assertOrder(restWorkspaceUpdate,
        "if (sameItem(marker, item) && marker.getLocalVersion() >= item.getVersion())",
        "downloads.add(new DownloadRequest(root.client, serverPath, localPath, item, existedBefore))",
        "REST Update Project should only queue downloads after the local verified marker was checked");
    assertContains(restWorkspaceUpdate, "tryPromoteSameServerContent",
        "REST Update Project should skip downloads when item identity and server hash prove unchanged content");
    assertContains(restWorkspaceUpdate, "sameItem(marker, item)",
        "REST Update Project should require the same TFVC item before server-hash metadata promotion");
    assertContains(restWorkspaceUpdate, "itemIdOrUnknown(item)",
        "REST Update Project should persist verified markers even when REST items/list omits itemId");
    assertNotContains(restWorkspaceUpdate, "item.getItemId() == null",
        "REST Update Project should not reject item rows just because items/list omitted itemId");
    assertContains(restWorkspaceUpdate,
        "sameServerPath(marker.getServerPath(), item.getPath())",
        "REST Update Project should fallback to server path when itemId is unavailable");
    assertContains(restWorkspaceUpdate,
        "marker.getLocalVersion() == item.getVersion()",
        "REST Update Project fallback identity should include the item version when itemId is unavailable");
    assertContains(restWorkspaceUpdate, "sameNonBlankText(marker.getServerHashValue(), item.getHashValue())",
        "REST Update Project should require the same non-empty server hash before metadata promotion");
    assertContains(verifiedStore, "UNKNOWN_ITEM_ID = 0",
        "verified local-version markers should have a stable unknown-item sentinel");
    assertContains(verifiedEntry, "itemId >= RestTfvcVerifiedLocalVersionStore.UNKNOWN_ITEM_ID",
        "verified local-version marker validation should allow the unknown-item sentinel");
    assertContains(statusProvider, "marker.getItemId() > RestTfvcVerifiedLocalVersionStore.UNKNOWN_ITEM_ID",
        "Local Changes suppression should compare itemId only when the verified marker has one");
    assertContains(restWorkspaceUpdate, "\"$/\".equals(rootKey)",
        "REST Update Project delete-candidate containment should handle TFVC root $/ safely");
    assertContains(bootstrap, "\"$/\".equals(root.serverPath)",
        "$tf bootstrap directory watermarks should build child server paths safely under TFVC root $/");
    assertContains(explicitMappingProvider, "\"$/\".equals(base)",
        "explicit mapping containment should treat TFVC root $/ as the whole server tree");
    assertContains(ideCheckinAdapter, "\"$/\".equals(serverPath)",
        "REST check-in mapping should combine child paths safely under TFVC root $/");
    assertContains(restWorkspaceUpdate, "sameOptionalLength(marker.getFileLength(), item.getSize())",
        "REST Update Project should require compatible metadata length before server-hash promotion");
    assertContains(restWorkspaceUpdate, "matchesCurrentLocalContentStrict(marker, localPath)",
        "REST Update Project should use strict local SHA verification before server-hash metadata promotion");
    assertContains(restWorkspaceUpdate, "recordExistingVerifiedFile",
        "REST Update Project should update verified marker versions without downloading unchanged content");
    assertOrder(restWorkspaceUpdate,
        "sameNonBlankText(marker.getServerHashValue(), item.getHashValue())",
        "verifiedSnapshot.recordExistingVerifiedFile(localPath, serverPath, item, marker)",
        "REST Update Project should check server hash before updating markers without download");
    assertContains(restWorkspaceUpdate, "markStateOnly(localPath)",
        "REST Update Project state-only marker changes should still trigger Local Changes refresh");
    assertContains(restWorkspaceUpdate, "TfvcVersionDescriptor.changeset(changesetId)",
        "REST Update Project should download the exact listed item version instead of floating latest");
    assertContains(restWorkspaceUpdate, "DigestingOutputStream",
        "REST Update Project should compute downloaded content hash while streaming");
    assertContains(restWorkspaceUpdate, "digestStream.getByteCount()",
        "REST Update Project should record downloaded length without reopening the file");
    assertOrder(restWorkspaceUpdate,
        "loadFileDownloadsInParallel(",
        "recordDownloadedFilesSerially(",
        "REST Update Project should finish parallel file downloads before mutating verified/pending marker snapshots");
    assertContains(restWorkspaceUpdate,
        "verifiedSnapshot.recordCurrentFile(\n          request.localPath",
        "REST Update Project should record downloaded verified markers only in the serial coordinator phase");
    assertOrder(restWorkspaceUpdate,
        "verifiedSnapshot.recordCurrentFile(\n          request.localPath",
        "pendingSnapshot.remove(request.localPath)",
        "REST Update Project should clear pending state only after serial verified-marker recording succeeds");
    assertNotContains(restWorkspaceUpdate, "Files.readAllBytes",
        "REST Update Project should stream downloaded bytes/hash/length and must not reread downloaded files for marker recording");
    assertContains(restWorkspaceUpdate, "verifiedSnapshot.saveIfDirty()",
        "REST Update Project should save verified-marker changes once after the update pass");
    assertContains(restWorkspaceUpdate, "pendingSnapshot.saveIfDirty()",
        "REST Update Project should save pending-store cleanup once after the update pass");
    assertNotContains(restWorkspaceUpdate, "RestTfvcVerifiedLocalVersionStore.findValid",
        "REST Update Project must not reload and scan verified markers once per file");
    assertContains(updateEnvironment, "shouldUsePrimarySplitRecursiveGet",
        "standard update should avoid initial broad recursive SOAP when REST expansion can build split requests");
    assertContains(updateEnvironment, "splitRequests.size() > requests.size() || hasRecursiveDirectoryGet(paths, updateRecursively)",
        "standard update should avoid broad recursive SOAP even when split expansion only has exact roots");
    assertContains(updateEnvironment, "executeSplitGetRetry(vcs, workspace, splitRequests, SPLIT_GET_RETRY_BATCH_SIZE",
        "standard update should run primary split updates through bounded batches instead of a broad SOAP request");
    assertContains(updateEnvironment, "operations = executeSplitGetRetry(vcs, workspace, splitRequests, SPLIT_GET_RETRY_BATCH_SIZE",
        "standard update should also run timeout split fallback through bounded batches immediately");
    assertContains(updateEnvironment, "shouldRetryWithSplitRecursiveGet",
        "standard update should retry broken recursive gets through split get requests");
    assertContains(updateEnvironment, "buildSplitRecursiveGetRequests",
        "standard update should have a bounded split-get fallback for large recursive updates");
    assertContains(updateEnvironment, "contains(\"connection reset\")",
        "standard update should detect connection-reset recursive get failures");
    assertContains(updateEnvironment, "contains(\"stream closed\")",
        "standard update should detect interrupted recursive response streams");
    assertContains(updateEnvironment, "contains(\"read timed out\")",
        "standard update should retry timed-out recursive response streams through split get requests");
    assertContains(updateEnvironment, "TFVC Update Project initial get completed",
        "standard update should log timing for the initial get stage");
    assertContains(updateEnvironment, "TFVC Update Project split expansion completed",
        "standard update should log timing for split request expansion");
    assertContains(updateEnvironment, "TFVC Update Project bounded split get completed",
        "standard update should log timing for bounded split get");
    assertContains(updateEnvironment, "TFVC Update Project apply completed",
        "standard update should log timing for local apply stage");
    assertContains(updateEnvironment, "TFVC Update Project conflict query completed",
        "standard update should log timing for conflict query stage");
    assertContains(updateEnvironment, "List conflictPaths = conflictPaths(operations);",
        "standard update should avoid a second broad recursive conflict query after get");
    assertContains(updateEnvironment, "RecursionType.None",
        "standard update conflict query should stay exact-path based");
    assertContains(updateEnvironment, "TFVC Update Project VFS refresh completed",
        "standard update should log timing for final VFS refresh");
    assertContains(updateEnvironment, "TfvcHistoryDiagnostics.warnIfSlow",
        "standard update should emit visible slow warnings even when info diagnostics are disabled");
    assertContains(updateEnvironment, "UpdateWatchdog",
        "standard update should install a watchdog so long-running toolbar updates emit progress before completion");
    assertContains(updateEnvironment, "TFVC Update Project still running",
        "standard update watchdog should emit a visible marker while an update is stuck inside a long stage");
    assertContains(updateEnvironment, "updateWatchdog.phase(\"REST update for workspace \"",
        "standard update watchdog should identify when the REST update path is the long-running stage");
    assertContains(updateEnvironment, "updateWatchdog.phase(\"executing split get for workspace \"",
        "standard update watchdog should identify when split get execution is the long-running stage");
    assertContains(updateEnvironment, "updateWatchdog.close();",
        "standard update watchdog must be closed after updateDirectories exits");
    assertContains(updateEnvironment, "prepareWatchdog.phase(\"preparing update options\")",
        "toolbar Update Project options preparation should be covered by the watchdog too");
    assertContains(updateEnvironment, "prepareWatchdog.phase(\"loading update options for workspace \"",
        "toolbar Update Project options preparation should identify slow workspace metadata loading");
    assertContains(updateEnvironment, "prepareWatchdog.close();",
        "toolbar Update Project options preparation should close its watchdog");
    assertContains(updateEnvironment, "exactRefreshPaths",
        "standard update should collect exact operation paths instead of always refreshing whole roots");
    assertContains(updateEnvironment, "addOperationRefreshPaths(exactRefreshPaths, operations)",
        "standard update should collect exact paths immediately after apply");
    assertContains(updateEnvironment, "TfsPostUpdateRefresh.scheduleLocalChangeFiles(this.myVcs.getProject(), exactRefreshPaths)",
        "standard update should coalesce exact changed path refreshes after broad Update Project");
    assertContains(updateEnvironment, "TfsFileUtil.refreshAndInvalidate(this.myVcs.getProject(), contentRoots, true)",
        "standard update should use async full-root refresh only as a no-operation fallback");
    assertContains(updateEnvironment, "SPLIT_GET_RETRY_BATCH_SIZE",
        "split-get retry should use smaller bounded batches than the generic SOAP request grouping");
    assertContains(updateEnvironment, "Integer.getInteger(\"org.jetbrains.tfsIntegration.update.splitGetBatchSize\", 200)",
        "bounded split-get retry should default to the generic SOAP request grouping ceiling");
    assertContains(updateEnvironment, "SPLIT_GET_PARALLEL_BATCH_SIZE",
        "parallel split-get should have a smaller independent batch ceiling than serial fallback");
    assertContains(updateEnvironment, "Integer.getInteger(\"org.jetbrains.tfsIntegration.update.parallelSplitGetBatchSize\", 50)",
        "parallel split-get should default to a safer per-worker SOAP batch size");
    assertContains(updateEnvironment, "SPLIT_GET_MAX_IN_FLIGHT_REQUESTS",
        "parallel split-get should bound total in-flight SOAP item requests");
    assertContains(updateEnvironment, "Integer.getInteger(\"org.jetbrains.tfsIntegration.update.splitGetMaxInflightRequests\", 300)",
        "parallel split-get should default to a conservative in-flight SOAP item budget");
    assertContains(updateEnvironment, "Math.min(actualBatchSize, SPLIT_GET_PARALLEL_BATCH_SIZE)",
        "parallel split-get should cap worker batch size separately from serial split fallback");
    assertContains(updateEnvironment, "SPLIT_GET_THREAD_COUNT",
        "split-get retry should expose bounded SOAP network parallelism");
    assertContains(updateEnvironment, "Integer.getInteger(\"org.jetbrains.tfsIntegration.update.splitGetThreads\", 4)",
        "split-get retry should default to conservative SOAP network parallelism");
    assertContains(updateEnvironment, "executeSplitGetRetryParallel",
        "split-get retry should parallelize independent SOAP get planning batches");
    assertContains(updateEnvironment, "getWithIndependentClient",
        "parallel split-get batches should use independent SOAP clients instead of shared mutable stubs");
    assertContains(updateEnvironment, "results.set(result.index, result)",
        "parallel split-get should restore deterministic batch order before serial apply");
    assertContains(updateEnvironment, "restartSerially",
        "parallel split-get should stop waiting for unrelated batches after the first retryable transport failure");
    assertContains(updateEnvironment, "shouldRetrySplitGetBatch(result)",
        "parallel split-get should classify retryable batch failures inside the completion loop");
    assertContains(updateEnvironment, "executeSplitGetRetry(vcs, workspace, splitRequests",
        "standard update should execute split get retry through the bounded retry helper");
    assertContains(updateEnvironment, "nextBatchSize",
        "split-get retry should shrink batches again when a split batch still times out");
    assertContains(updateEnvironment, "reason=\" + exceptionSummary(",
        "split-get retry should log retry reasons without attaching retryable timeout stack traces");
    assertContains(versionControlServer, "TfsSoapRequestLimiter.forServer(serverUri).acquire()",
        "parallel split-get independent SOAP clients should share a per-server limiter");
    assertContains(versionControlServer, "permit.close()",
        "parallel split-get SOAP limiter permits should always be released");
    assertContains(updateEnvironment, "ENABLE_SERVER_SPLIT_EXPANSION",
        "split-get expansion should keep broad server tree expansion behind an explicit opt-in flag");
    assertContains(updateEnvironment, "Boolean.getBoolean(\"org.jetbrains.tfsIntegration.update.enableServerSplitExpansion\")",
        "split-get expansion should not run server tree expansion by default");
    assertContains(updateEnvironment, "if (!ENABLE_SERVER_SPLIT_EXPANSION)",
        "split-get expansion should skip server tree expansion unless the opt-in flag is enabled");
    assertOrder(updateEnvironment,
        "addLocalExpandedSplitGetRequests(workspace, rootPath, version, progressIndicator, tfIgnore, requests, requestKeys);",
        "addServerExpandedSplitGetRequests(workspace, rootPath, version, projectOrComponent, progressIndicator, requests, requestKeys);",
        "split-get fallback should build local split requests before optional server expansion");
    assertContains(updateEnvironment, "TfIgnore.Context tfIgnore = TfIgnore.createContext()",
        "split-get local expansion should reuse one refresh-scoped .tfignore context");
    assertContains(updateEnvironment, "tfIgnore.isIgnored(rootPath.getLocalPath())",
        "split-get local expansion should skip ignored recursive roots");
    assertContains(updateEnvironment, "tfIgnore.isIgnored(childPath)",
        "split-get local expansion should not synthesize TFVC get requests for ignored generated files");
    assertContains(updateEnvironment, "isGeneratedSplitExpansionPath(childPath)",
        "split-get local expansion should skip known Guidewire generated directories even when .tfignore is missing");
    assertContains(updateEnvironment, "isGeneratedSplitExpansionPath(serverPath)",
        "split-get optional server expansion should skip known Guidewire generated server paths");
    assertContains(updateEnvironment, "/plugins/gosu/idea-gclasses",
        "split-get local expansion should explicitly skip Guidewire idea-gclasses output");
    assertContains(updateEnvironment, "/plugins/gosu/gclasses",
        "split-get local expansion should explicitly skip Guidewire gclasses output");
    assertContains(updateEnvironment, "TF400959",
        "split-get retry should classify TFVC legacy path-length failures");
    assertContains(updateEnvironment, "recordSkippedPathTooLongGet",
        "split-get retry should isolate and skip a single path-too-long request instead of aborting Update Project");
    assertContains(updateEnvironment, "exceptions.add(new VcsException(message, exception))",
        "split-get retry should report skipped path-too-long requests to the Update Project session");
    assertContains(updateEnvironment, "visitedDirectories",
        "split-get local-tree expansion should guard against filesystem cycles");
    assertContains(updateEnvironment, "directoryTraversalKey(child)",
        "split-get local-tree expansion should deduplicate traversed directories by canonical path");
    assertContains(updateEnvironment, "vcs.queryItems(VersionControlServer.createItemSpec(rootPath.getServerPath(), RecursionType.Full)",
        "split-get fallback should keep REST-backed server tree expansion available only for opt-in diagnostics");
    assertContains(updateEnvironment, "supportsRestServerTreeExpansion(version)",
        "split-get fallback should not re-enter recursive SOAP queryItems for non-REST update versions");
    assertContains(updateEnvironment, "version instanceof LatestVersionSpec || version instanceof ChangesetVersionSpec",
        "split-get fallback server expansion should stay REST-only for supported update versions");
    assertContains(updateEnvironment, "findServerPathsByLocalPathCached",
        "split-get fallback should preserve explicit workspace mappings for local descendants");
    assertContains(updateEnvironment, "vcs.get(workspace.getName(), workspace.getOwnerName(), batch",
        "standard update should execute retry through split get requests");
    assertContains(updateEnvironment, "isTfsMetadataDirectory",
        "split-get local-tree expansion should skip TFVC metadata directories");
    assertNotContains(updateEnvironment,
        "queryConflicts(workspace.getName(), workspace.getOwnerName(), paths, RecursionType.Full",
        "standard update should not force recursive conflict scans for selected files");

    assertContains(resolveConflictsForm, "ensureFallbackLayout",
        "resolve conflicts form should build a source-owned fallback layout");
    assertContains(resolveConflictsForm, "new JBScrollPane(this.myItemsTable)",
        "resolve conflicts form fallback should display the conflicts table");
    assertContains(resolveConflictsForm, "Accept Yours",
        "resolve conflicts form fallback should expose conflict actions");
    assertContains(resolveConflictsForm, "this.enableButtons(new int[0])",
        "resolve conflicts form should not leave conflict buttons enabled with no selection");
    assertNotContains(contentTriplet, "initialResultContent",
        "ContentTriplet should not carry pseudo Result-pane bytes that replace IntelliJ's base input");
    assertNotContains(dialogContentMerger, "initialResultContent",
        "DialogContentMerger should not use local content as IntelliJ's base input");
    assertContains(dialogContentMerger,
        "Arrays.asList(contentTriplet.localContent, contentTriplet.baseContent, contentTriplet.serverContent)",
        "DialogContentMerger should pass IntelliJ merge inputs as current/base/latest");
    assertContains(dialogContentMerger, "DiffRequestFactory expects the standard three-way tuple",
        "DialogContentMerger should document the IntelliJ merge input order");
    assertContains(resolveConflictHelper, "CurrentContentRevision.create(localPath)",
        "legacy conflict merge helper should load the actual current local file for the user's side");
    assertNotContains(resolveConflictHelper, "contentTriplet.initialResultContent",
        "legacy conflict merge helper must not replace IntelliJ's base input with local content");
    assertNotContains(checkinEnvironment, "triplet.initialResultContent",
        "source-owned stale check-in recovery merge must not replace IntelliJ's base input with local content");

    System.out.println("All update-file action source tests passed");
  }

  private static String source(String path) throws IOException {
    return new String(Files.readAllBytes(Path.of(path)), StandardCharsets.UTF_8);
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
      throw new AssertionError(message + ": first=<" + first + "> second=<" + second + ">");
    }
  }
}
