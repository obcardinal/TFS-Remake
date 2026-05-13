package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.vcs.LocalFilePath;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;

public final class RestTfvcVerifiedLocalVersionStoreTestRunner {
  private RestTfvcVerifiedLocalVersionStoreTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    assertPersistenceFiltersInvalidEntries();
    assertPersistenceDefensivelyCopiesEntries();
    assertSha256IsStable();
    assertCurrentContentMatchRequiresShaWhenAvailable();
    assertStatusContentMatchUsesStampBeforeSha();
    assertExactStatusContentMatchRequiresShaWhenAvailable();
    assertLatestBaseMarkerCanRemainDirty();
    assertSourceWiring();
    assertNoForbiddenMarkers();
    System.out.println("All REST TFVC verified local-version store tests passed");
  }

  private static void assertPersistenceFiltersInvalidEntries() {
    Bean bean = new Bean();
    bean.REST_VERIFIED_LOCAL_VERSIONS.add(entry("$/Project/A.txt", "/workspace/A.txt", 10));
    bean.REST_VERIFIED_LOCAL_VERSIONS.add(entry("/Project/B.txt", "/workspace/B.txt", 11));
    bean.REST_VERIFIED_LOCAL_VERSIONS.add(entry("$/Project/C.txt", "/workspace/C.txt", 0));

    List<RestTfvcVerifiedLocalVersionEntry> loaded = RestTfvcVerifiedLocalVersionStore.loadFromStateObject(bean);
    assertEquals(1, loaded.size(), "only valid verified local-version entries should load");
    assertEquals("$/Project/A.txt", loaded.get(0).getServerPath(), "valid server path retained");
  }

  private static void assertPersistenceDefensivelyCopiesEntries() {
    Bean bean = new Bean();
    RestTfvcVerifiedLocalVersionEntry original = entry("$/Project/A.txt", "/workspace/A.txt", 10);
    List<RestTfvcVerifiedLocalVersionEntry> entries = new ArrayList<RestTfvcVerifiedLocalVersionEntry>();
    entries.add(original);
    assertTrue(RestTfvcVerifiedLocalVersionStore.saveToStateObject(bean, entries), "save to fake bean");

    original.setServerPath("$/Project/Mutated.txt");
    List<RestTfvcVerifiedLocalVersionEntry> loaded = RestTfvcVerifiedLocalVersionStore.loadFromStateObject(bean);
    assertEquals("$/Project/A.txt", loaded.get(0).getServerPath(), "saved entry should be copied");

    loaded.get(0).setServerPath("$/Project/LoadedMutation.txt");
    List<RestTfvcVerifiedLocalVersionEntry> reloaded = RestTfvcVerifiedLocalVersionStore.loadFromStateObject(bean);
    assertEquals("$/Project/A.txt", reloaded.get(0).getServerPath(), "loaded entry should be copied");
  }

  private static void assertSha256IsStable() {
    String hash = RestTfvcVerifiedLocalVersionStore.sha256("abc".getBytes(StandardCharsets.UTF_8));
    assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", hash, "sha256");
  }

  private static void assertCurrentContentMatchRequiresShaWhenAvailable() throws IOException {
    Path file = Files.createTempFile("tfvc-verified-marker", ".txt");
    long fixedModifiedTime = 1700000000000L;
    try {
      Files.write(file, "abc".getBytes(StandardCharsets.UTF_8));
      Files.setLastModifiedTime(file, FileTime.fromMillis(fixedModifiedTime));
      RestTfvcVerifiedLocalVersionEntry shaEntry = verifiedEntry(
          "$/Project/A.txt",
          file.toString(),
          10,
          3,
          RestTfvcVerifiedLocalVersionStore.sha256("abc".getBytes(StandardCharsets.UTF_8)),
          fixedModifiedTime);
      RestTfvcVerifiedLocalVersionEntry metadataOnlyEntry = verifiedEntry(
          "$/Project/A.txt",
          file.toString(),
          10,
          3,
          null,
          fixedModifiedTime);

      Files.write(file, "xyz".getBytes(StandardCharsets.UTF_8));
      Files.setLastModifiedTime(file, FileTime.fromMillis(fixedModifiedTime));

      assertFalse(RestTfvcVerifiedLocalVersionStore.matchesCurrentLocalContent(
              shaEntry, new LocalFilePath(file.toString(), false)),
          "sha-backed marker should not trust same length and mtime after content changed");
      assertTrue(RestTfvcVerifiedLocalVersionStore.matchesCurrentLocalContent(
              metadataOnlyEntry, new LocalFilePath(file.toString(), false)),
          "metadata-only marker keeps old mtime fallback for persisted legacy entries");
    } finally {
      Files.deleteIfExists(file);
    }
  }

  private static void assertStatusContentMatchUsesStampBeforeSha() throws IOException {
    Path file = Files.createTempFile("tfvc-verified-status-marker", ".txt");
    long fixedModifiedTime = 1700000002000L;
    try {
      Files.write(file, "abc".getBytes(StandardCharsets.UTF_8));
      Files.setLastModifiedTime(file, FileTime.fromMillis(fixedModifiedTime));
      RestTfvcVerifiedLocalVersionEntry shaEntry = verifiedEntry(
          "$/Project/A.txt",
          file.toString(),
          10,
          3,
          RestTfvcVerifiedLocalVersionStore.sha256("abc".getBytes(StandardCharsets.UTF_8)),
          fixedModifiedTime);

      Files.write(file, "xyz".getBytes(StandardCharsets.UTF_8));
      Files.setLastModifiedTime(file, FileTime.fromMillis(fixedModifiedTime));

      assertTrue(RestTfvcVerifiedLocalVersionStore.matchesCurrentLocalContentForStatus(
              shaEntry, new LocalFilePath(file.toString(), false)),
          "Local Changes status refresh should trust unchanged length and mtime before hashing");

      Files.setLastModifiedTime(file, FileTime.fromMillis(fixedModifiedTime + 1L));
      assertFalse(RestTfvcVerifiedLocalVersionStore.matchesCurrentLocalContentForStatus(
              shaEntry, new LocalFilePath(file.toString(), false)),
          "Local Changes status refresh should fall back to sha when the cheap stamp changed");
    } finally {
      Files.deleteIfExists(file);
    }
  }

  private static void assertExactStatusContentMatchRequiresShaWhenAvailable() throws IOException {
    Path file = Files.createTempFile("tfvc-verified-exact-status-marker", ".txt");
    long fixedModifiedTime = 1700000003000L;
    try {
      Files.write(file, "abc".getBytes(StandardCharsets.UTF_8));
      Files.setLastModifiedTime(file, FileTime.fromMillis(fixedModifiedTime));
      RestTfvcVerifiedLocalVersionEntry shaEntry = verifiedEntry(
          "$/Project/A.txt",
          file.toString(),
          10,
          3,
          RestTfvcVerifiedLocalVersionStore.sha256("abc".getBytes(StandardCharsets.UTF_8)),
          fixedModifiedTime);
      RestTfvcVerifiedLocalVersionEntry metadataOnlyEntry = verifiedEntry(
          "$/Project/A.txt",
          file.toString(),
          10,
          3,
          null,
          fixedModifiedTime);

      Files.write(file, "xyz".getBytes(StandardCharsets.UTF_8));
      Files.setLastModifiedTime(file, FileTime.fromMillis(fixedModifiedTime));

      assertFalse(RestTfvcVerifiedLocalVersionStore.matchesCurrentLocalContentForExactStatus(
              shaEntry, new LocalFilePath(file.toString(), false)),
          "exact dirty-file status refresh should hash sha-backed markers instead of trusting same length and mtime");
      assertFalse(RestTfvcVerifiedLocalVersionStore.matchesCurrentLocalContentForExactStatus(
              metadataOnlyEntry, new LocalFilePath(file.toString(), false)),
          "exact dirty-file status refresh should not suppress edits with metadata-only markers");

      Files.write(file, "abc".getBytes(StandardCharsets.UTF_8));
      Files.setLastModifiedTime(file, FileTime.fromMillis(fixedModifiedTime));
      assertTrue(RestTfvcVerifiedLocalVersionStore.matchesCurrentLocalContentForExactStatus(
              shaEntry, new LocalFilePath(file.toString(), false)),
          "exact dirty-file status refresh should still suppress files whose current bytes match the marker");
    } finally {
      Files.deleteIfExists(file);
    }
  }

  private static void assertLatestBaseMarkerCanRemainDirty() throws IOException {
    Path file = Files.createTempFile("tfvc-verified-base-marker", ".txt");
    long fixedModifiedTime = 1700000001000L;
    byte[] latestServerContent = "server\n".getBytes(StandardCharsets.UTF_8);
    try {
      Files.write(file, "server\nlocal\n".getBytes(StandardCharsets.UTF_8));
      Files.setLastModifiedTime(file, FileTime.fromMillis(fixedModifiedTime));
      RestTfvcVerifiedLocalVersionEntry baseMarker = verifiedEntry(
          "$/Project/A.txt",
          file.toString(),
          11,
          latestServerContent.length,
          RestTfvcVerifiedLocalVersionStore.sha256(latestServerContent),
          fixedModifiedTime);

      assertFalse(RestTfvcVerifiedLocalVersionStore.matchesCurrentLocalContent(
              baseMarker, new LocalFilePath(file.toString(), false)),
          "latest-base marker should keep dirty merged files modified instead of falsely clean");

      Files.write(file, latestServerContent);
      Files.setLastModifiedTime(file, FileTime.fromMillis(fixedModifiedTime + 1L));
      assertTrue(RestTfvcVerifiedLocalVersionStore.matchesCurrentLocalContent(
              baseMarker, new LocalFilePath(file.toString(), false)),
          "same latest-base marker should become clean when the local file equals latest server content");
    } finally {
      Files.deleteIfExists(file);
    }
  }

  private static void assertSourceWiring() throws IOException {
    String configuration = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSProjectConfiguration.java");
    String environment = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSCheckinEnvironment.java");
    String commit = methodSource(environment, "public List<VcsException> commit");
    String saveHelper = methodSource(environment, "private static VcsException saveAllDocumentsForCheckin");
    String commitRestCheckin = methodSource(environment, "private List<VcsException> commitSourceOwnedRestCheckin");
    String sourceOwnedLocalPaths = methodSource(environment, "private static List<FilePath> sourceOwnedRestCheckinLocalPaths");
    String statusProvider = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/StatusProvider.java");
    String store = source("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcVerifiedLocalVersionStore.java");
    String refresh = source("src/main/java/org/jetbrains/tfsIntegration/core/TfsPostUpdateRefresh.java");
    String guidewireBulkUpdate = source("src/main/java/org/jetbrains/tfsIntegration/core/TfsGuidewireBulkUpdate.java");
    String fileUtil = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/TfsFileUtil.java");

    assertContains(configuration, "REST_VERIFIED_LOCAL_VERSIONS",
        "project configuration should persist verified local-version markers");
    assertContains(environment, "recordVerifiedLocalVersions",
        "REST check-in success should record verified local versions");
    assertContains(environment, "sourceOwnedEditEncoding(pendingEdit)",
        "REST check-in should not hard-code UTF-8 encoding for edited source-owned files");
    assertContains(environment, "localContentHasSameTextInEncodings(pendingEdit.localPath, localEncoding, serverEncoding)",
        "REST check-in should preserve server encoding only when local and server decoders produce the same text");
    assertContains(environment, "TfvcEncoding.decode(content, localEncoding)",
        "REST check-in should compare decoded text, not just whether bytes can be decoded by the server charset");
    assertContains(environment, "pendingEdit.serverEncoding = TfvcEncoding.positiveOrUnknown(latest.item.getEncoding())",
        "REST check-in should capture server encoding metadata during edit preflight");
    assertContains(environment, "sourceOwnedAddEncoding(pendingAdd)",
        "REST check-in should derive encoding metadata for source-owned adds");
    assertContains(environment, "client.getItemContent(serverPath, TfvcVersionDescriptor.changeset(changesetId))",
        "marker write should verify committed server content");
    assertContains(environment, "Arrays.equals(localContent, serverContent)",
        "marker write should compare local and committed server content");
    assertContains(environment, "positiveItemIdOrUnknown(item)",
        "REST check-in marker recording should tolerate Azure DevOps item metadata without itemId after content verification");
    assertContains(environment, "changesetId,\n            item.getEncoding()",
        "REST check-in marker recording should store the created changeset as the local diff base");
    assertContains(environment, "clearVerifiedLocalVersionsForCommittedAddsAndEdits",
        "REST check-in success should remove stale verified markers before trying to record the new committed base");
    assertContains(environment, "invalidateUpdateBaselinesForLocalPaths",
        "check-in success should invalidate local-state baselines that could hide stale marker cleanup");
    assertContains(environment, "RestTfvcVerifiedLocalVersionStore.UNKNOWN_ITEM_ID",
        "REST check-in marker recording should use the verified-marker unknown item id sentinel");
    assertContains(environment, "TfsPostUpdateRefresh.refreshCommittedFiles",
        "REST check-in success should notify IntelliJ committed-cache/status refresh");
    assertOrder(commitRestCheckin, "recordVerifiedLocalVersions", "TfsPostUpdateRefresh.refreshCommittedFiles",
        "post-checkin exact refresh should run after verified markers are written");
    assertOrder(commitRestCheckin, "verifyRestChangesetCreated", "recordVerifiedLocalVersions",
        "markers should be recorded only after created changeset verification");
    assertOrder(commitRestCheckin, "clearVerifiedLocalVersionsForCommittedAddsAndEdits", "recordVerifiedLocalVersions",
        "stale markers should be cleared before post-checkin marker verification can fail");
    assertOrder(commitRestCheckin, "recordVerifiedLocalVersions", "RestTfvcPendingAddStore.remove",
        "markers should be attempted before clearing source-owned pending-add markers");
    assertOrder(commitRestCheckin, "RestTfvcPendingDeleteStore.remove", "invalidateUpdateBaselinesForLocalPaths",
        "baseline invalidation should run after source-owned pending state is cleared");
    assertOrder(commitRestCheckin, "RestTfvcPendingAddStore.remove", "TfsPostUpdateRefresh.refreshCommittedFiles",
        "pending markers should be cleared before committed-cache refresh");
    assertContains(environment, "int committedChangeset = 0",
        "legacy check-in should capture a verified changeset id before committed-file refresh");
    assertContains(environment, "clearLegacySourceOwnedLocalState",
        "legacy check-in success should clear stale plugin-owned pending local-state markers before refresh");
    assertContains(commit, "VcsException saveError = saveAllDocumentsForCheckin(this.myVcs.getProject(), files)",
        "legacy check-in should save selected documents through the EDT-safe helper before reading check-in bytes");
    assertContains(commitRestCheckin, "saveAllDocumentsForCheckin(\n         this.myVcs.getProject(),\n         sourceOwnedRestCheckinLocalPaths(restCheckin))",
        "source-owned REST check-in should save selected documents before reading local bytes");
    assertContains(commit, "return Collections.singletonList(saveError)",
        "check-in should fail closed with a VCS error when document saving fails");
    assertNotContains(commit, "FileDocumentManager.getInstance().saveAllDocuments()",
        "commit must not call saveAllDocuments directly from the VCS worker thread");
    assertContains(saveHelper, "FileDocumentManager.getInstance().saveAllDocuments()",
        "save helper should perform the actual document save");
    assertContains(saveHelper, "ApplicationManager.getApplication().isDispatchThread()",
        "save helper should detect EDT before saving documents");
    assertContains(saveHelper, "saveRunnable.run()",
        "save helper should save directly when commit already runs on EDT");
    assertContains(saveHelper, "ApplicationManager.getApplication().invokeAndWait(saveRunnable, ModalityState.defaultModalityState())",
        "check-in document saving should run synchronously on EDT when commit is delegated to the VCS worker thread");
    assertContains(saveHelper, "catch (ProcessCanceledException e)",
        "save helper should preserve IntelliJ cancellation control flow");
    assertContains(saveHelper, "documentSaveException(e)",
        "save helper should return a VCS-visible document save error");
    assertContains(saveHelper, "verifySelectedDocumentsSaved(localPaths)",
        "save helper should fail closed if selected files remain unsaved after IntelliJ save");
    assertContains(environment, "documentManager.getUnsavedDocuments()",
        "check-in should inspect unsaved documents after saveAllDocuments");
    assertContains(environment, "documentManager.getFile(document)",
        "check-in should map unsaved documents back to selected files");
    assertContains(environment, "selected file is still unsaved",
        "check-in should report selected unsaved files instead of uploading stale disk bytes");
    assertOrder(commitRestCheckin, "if (!gate.shouldExecuteLive())", "saveAllDocumentsForCheckin(",
        "source-owned REST dry-run/refusal should not save local documents");
    assertOrder(commitRestCheckin, "saveAllDocumentsForCheckin(", "PluginTfvcClientFactory",
        "source-owned REST live check-in should save before creating the REST client and reading local bytes");
    assertOrder(commitRestCheckin, "saveAllDocumentsForCheckin(", "preflightSourceOwnedRestCheckin",
        "source-owned REST live check-in should save before preflight can inspect local files");
    assertOrder(commitRestCheckin, "saveAllDocumentsForCheckin(", "buildSourceOwnedRestCheckinRequest",
        "source-owned REST live check-in should save before request construction reads local bytes");
    assertContains(environment, "recordLegacyVerifiedLocalVersions",
        "legacy check-in success should update or clear verified local-version markers");
    assertContains(environment, "downloadLegacyItemContent",
        "legacy check-in marker recording should verify committed server bytes before recording a base");
    assertContains(environment, "RestTfvcPendingRemoveStore.remove",
        "legacy check-in success should clear stale source-owned pending-remove markers");
    assertContains(environment, "TfsPostUpdateRefresh.refreshCommittedFiles(\n\t                                          TFSCheckinEnvironment.this.myVcs.getProject(),\n\t                                          invalidateRoots,\n\t                                          committedChangeset)",
        "legacy check-in success should also run exact committed-file refresh");
    assertOrder(environment, "clearLegacySourceOwnedLocalState", "TfsPostUpdateRefresh.refreshCommittedFiles",
        "legacy source-owned local-state cleanup should run before exact committed-file refresh");
    assertOrder(environment, "committedChangeset = checkinResult.getCset()", "TfsPostUpdateRefresh.refreshCommittedFiles",
        "legacy committed-file refresh should run only after a valid changeset id is known");
    assertOrder(commit, "selectedEditBaseVersions(changes)", "VcsException saveError = saveAllDocumentsForCheckin(this.myVcs.getProject(), files)",
        "generic live legacy check-in should save only after source-owned/dry-run checks finish");
    assertOrder(commit, "sourceOwnedPendingAdds(files)", "VcsException saveError = saveAllDocumentsForCheckin(this.myVcs.getProject(), files)",
        "generic live legacy check-in should not save before source-owned routing");
    assertOrder(commit, "RestTfvcIdeCheckinDryRun.runIfEnabled", "VcsException saveError = saveAllDocumentsForCheckin(this.myVcs.getProject(), files)",
        "generic REST dry-run should not save local documents");
    assertOrder(commit, "VcsException saveError = saveAllDocumentsForCheckin(this.myVcs.getProject(), files)", "WorkstationHelper.processByWorkspaces(files",
        "documents should be saved before legacy check-in can upload local bytes");
    assertContains(sourceOwnedLocalPaths, "restCheckin.pendingAdds",
        "REST committed-file refresh should include committed source-owned adds");
    assertContains(sourceOwnedLocalPaths, "restCheckin.pendingEdits",
        "REST committed-file refresh should include committed source-owned edits");
    assertContains(sourceOwnedLocalPaths, "restCheckin.pendingDeletes",
        "REST committed-file refresh should include committed source-owned deletes");

    assertContains(statusProvider, "localStateSnapshot.findVerified(localPath, expectedServerPath)",
        "status provider should consult verified local-version markers through the refresh snapshot");
    assertContains(statusProvider, ": locallyEditedItem(marker, localPath, item)",
        "dirty verified files should keep the verified marker as the local edit base revision without dropping current server latest metadata");
    assertContains(statusProvider, "RestTfvcVerifiedLocalVersionStore.sha256(content)",
        "status metadata refresh should persist content hashes, not only length and mtime");
    assertContains(statusProvider, "determineServerStatus(null, verifiedItem)",
        "verified marker should suppress stale pending add/edit state only after validation");
    assertContains(statusProvider, "isVerifiedLocalVersionSuppressibleChange",
        "verified marker suppression should use one shared change-mask guard");
    assertContains(statusProvider, "ChangeType_type0.Edit, ChangeType_type0.Add, ChangeType_type0.Merge",
        "verified marker should suppress stale edit/add/merge metadata only after content verification");
    assertContains(statusProvider, "ChangeType_type0.None, ChangeType_type0.Lock, ChangeType_type0.Encoding",
        "verified marker should ignore benign metadata flags only after content verification");
    assertContains(store, "matchesCurrentLocalContent",
        "status marker use should be gated by current local content stamp");
    assertContains(store, "matchesCurrentLocalContentForStatus",
        "Local Changes status refresh should have a metadata-first marker check");
    assertContains(store, "matchesCurrentLocalContentForExactStatus",
        "exact dirty-file Local Changes refresh should have a content-strict marker check");
    assertContains(statusProvider, "matchesCurrentLocalContentForStatus(entry, localPath)",
        "status provider should avoid hashing every clean file during Local Changes refresh");
    assertContains(statusProvider, "matchesCurrentLocalContentForExactStatus(entry, localPath)",
        "status provider should hash exact dirty files so Apply Patch edits cannot be hidden by unchanged stamps");
    assertContains(statusProvider, "UnsavedDocumentIndex.create()",
        "Local Changes refresh should snapshot unsaved editor documents once per refresh");
    assertContains(statusProvider, "FileDocumentManager.getInstance()",
        "Local Changes refresh should consult IntelliJ unsaved document state");
    assertContains(statusProvider, "documentManager.getUnsavedDocuments()",
        "Local Changes refresh should detect edited documents before they are saved to disk");
    assertContains(statusProvider, "this.unsavedDocumentIndex.contains(localPath)",
        "verified local-state status checks should treat unsaved editor content as modified");
    assertOrder(statusProvider, "this.unsavedDocumentIndex.contains(localPath)", "this.verifiedIndex.matchesCurrentLocalContent(marker, localPath, exactDirtyRefresh)",
        "unsaved editor content must bypass clean stamp/hash marker suppression");
    assertContains(statusProvider, "shouldReplayStatusEvent(workspace, localItemExists, serverStatus)",
        "status provider should avoid replaying no-op local-workspace clean events");
    assertContains(store, "public static RestTfvcVerifiedLocalVersionEntry find(@Nullable Project project",
        "dirty local edits should be able to read base markers without deleting them");
    assertContains(store, "metadata.lastModifiedMillis == entry.getFileLastModifiedMillis()",
        "metadata-only legacy marker checks may still use unchanged file length and mtime");
    assertContains(store, "String currentSha256 = sha256(localPath)",
        "sha-backed marker checks should verify current file bytes");
    assertOrder(store, "entry.getLocalContentSha256() == null", "String currentSha256 = sha256(localPath)",
        "mtime fallback should be limited to metadata-only markers before sha comparison");
    assertContains(store, "recordVerifiedContent",
        "marker persistence should keep the already verified local bytes as the marker source");
    assertContains(store, "recordVerifiedBaseContent",
        "post-merge marker persistence should store latest server base even when local edits remain");
    assertContains(store, "Store that base without requiring the current local bytes to equal it",
        "base marker API should document why it differs from clean-content marker persistence");
    assertContains(store, "bytesEqual(localContent, verifiedBaseContent) ? localMetadata.lastModifiedMillis : 0L",
        "dirty base markers should disable the mtime clean shortcut and force hash validation");
    assertContains(store, "!stamp.sha256.equalsIgnoreCase(verifiedSha256)",
        "marker persistence should reject a disk file changed after server-content verification");

    assertContains(refresh, "CommittedChangesCache.getInstanceIfCreated",
        "post-checkin refresh should update incoming/outdated cache when available");
    assertContains(refresh, "cache.processUpdatedFiles",
        "post-checkin refresh should process committed updated files");
    assertContains(refresh, "scheduleLocalChangeFiles",
        "shared refresh helper should coalesce non-checkin local file restores");
    assertContains(refresh, "PENDING_REFRESHES",
        "shared refresh helper should merge repeated post-operation refreshes per project");
    assertContains(refresh, "COALESCE_DELAY_MS",
        "shared refresh helper should debounce repeated refresh requests");
    assertContains(refresh, "refreshAndFindFiles(uniqueLocalPaths, false)",
        "shared refresh helper should batch-refresh exact local files without per-file EDT handoffs");
    assertContains(refresh, "markFilesDirty(project, uniqueLocalPaths)",
        "shared refresh helper should dirty exact local files in one batch");
    assertContains(refresh, "FileStatusManager.getInstance(project).fileStatusesChanged()",
        "post-checkin refresh should invalidate file statuses with one coalesced event");
    assertContains(refresh, "changeListManager.scheduleUpdate()",
        "post-checkin refresh should schedule local changes refresh");
    assertContains(refresh, "refreshLocalChangeFiles(project, localPaths, true)",
        "post-checkin committed-file refresh should wait for exact Local Changes recalculation");
    assertContains(refresh, "refreshLocalChangeFiles(project, localPaths, false)",
        "non-checkin exact refreshes should remain non-blocking");
    assertContains(refresh, "InvokeAfterUpdateMode.SYNCHRONOUS_NOT_CANCELLABLE",
        "post-checkin exact Local Changes refresh should wait for IntelliJ to drop committed files");
    assertContains(refresh, "ApplicationManager.getApplication().isDispatchThread()",
        "post-checkin exact refresh should never block the UI thread while waiting for Local Changes");
    assertContains(refresh, "EditorNotifications.getInstance(project).updateNotifications(file)",
        "post-checkin refresh should repaint outdated editor banners");
    assertContains(refresh, "editorManager.isFileOpen(file)",
        "post-checkin refresh should repaint editor banners only for open files");
    assertContains(refresh, "TfsGuidewireBulkUpdate.begin(project)",
        "coalesced post-operation refresh should suppress duplicate Guidewire codegen tasks during VFS refresh");
    assertContains(refresh, "TfsGuidewireBulkUpdate.end(project, bulkUpdate)",
        "coalesced post-operation refresh should release the Guidewire bulk-update bridge");
    assertContains(fileUtil, "TfsGuidewireBulkUpdate.begin(project)",
        "legacy full-root refresh fallback should also suppress duplicate Guidewire codegen tasks");
    assertContains(fileUtil, "TfsGuidewireBulkUpdate.end(project, bulkUpdate)",
        "legacy full-root refresh fallback should release the Guidewire bulk-update bridge");
    assertContains(guidewireBulkUpdate, "GUIDE_WIRE_STUDIO_PLUGIN_ID = \"com.guidewire.studio\"",
        "Guidewire bridge should locate the Studio plugin explicitly");
    assertContains(guidewireBulkUpdate, "BULK_UPDATE_BEGIN = \"BulkUpdateBegin\"",
        "Guidewire bridge should use Studio's bulk update begin message");
    assertContains(guidewireBulkUpdate, "BULK_UPDATE_END = \"BulkUpdateEnd\"",
        "Guidewire bridge should use Studio's bulk update end message");
    assertContains(guidewireBulkUpdate, "descriptor.getPluginClassLoader()",
        "Guidewire bridge should not require a compile-time dependency on Studio classes");
  }

  private static void assertNoForbiddenMarkers() throws IOException {
    String store = source("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcVerifiedLocalVersionStore.java");
    String entry = source("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcVerifiedLocalVersionEntry.java");
    String refresh = source("src/main/java/org/jetbrains/tfsIntegration/core/TfsPostUpdateRefresh.java");
    String guidewireBulkUpdate = source("src/main/java/org/jetbrains/tfsIntegration/core/TfsGuidewireBulkUpdate.java");
    String combined = store + entry + refresh + guidewireBulkUpdate;
    for (String forbidden : new String[] {
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "com.microsoft.tfs.core",
        "com.microsoft.schemas.teamfoundation",
        "javax.xml.soap",
        "tf.exe"
    }) {
      assertNotContains(combined, forbidden, "new post-checkin local-state helpers must not use SDK/SOAP/tf.exe marker " + forbidden);
    }
  }

  private static RestTfvcVerifiedLocalVersionEntry entry(String serverPath, String localPath, int version) {
    return verifiedEntry(
        serverPath,
        localPath,
        version,
        3,
        RestTfvcVerifiedLocalVersionStore.sha256("abc".getBytes(StandardCharsets.UTF_8)),
        1L);
  }

  private static RestTfvcVerifiedLocalVersionEntry verifiedEntry(String serverPath,
                                                                 String localPath,
                                                                 int version,
                                                                 long fileLength,
                                                                 String sha256,
                                                                 long lastModifiedMillis) {
    return new RestTfvcVerifiedLocalVersionEntry(
        "https://dev.azure.com/org",
        "workspace",
        "owner",
        serverPath,
        localPath,
        version,
        version,
        version,
        65001,
        fileLength,
        sha256,
        "serverHash",
        lastModifiedMillis,
        1L);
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

  private static String methodSource(String text, String signature) {
    int start = text.indexOf(signature);
    if (start < 0) {
      throw new AssertionError("method not found: " + signature);
    }
    int open = text.indexOf('{', start);
    if (open < 0) {
      throw new AssertionError("method body not found: " + signature);
    }
    int depth = 0;
    for (int i = open; i < text.length(); i++) {
      char c = text.charAt(i);
      if (c == '{') {
        depth++;
      } else if (c == '}') {
        depth--;
        if (depth == 0) {
          return text.substring(start, i + 1);
        }
      }
    }
    throw new AssertionError("method body end not found: " + signature);
  }

  private static void assertOrder(String text, String first, String second, String message) {
    int firstIndex = text.indexOf(first);
    int secondIndex = text.indexOf(second);
    if (firstIndex < 0 || secondIndex < 0 || firstIndex > secondIndex) {
      throw new AssertionError(message + ": expected <" + first + "> before <" + second + ">");
    }
  }

  private static void assertEquals(Object expected, Object actual, String message) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      throw new AssertionError(message + ": expected <" + expected + "> but got <" + actual + ">");
    }
  }

  private static void assertTrue(boolean value, String message) {
    if (!value) {
      throw new AssertionError(message);
    }
  }

  private static void assertFalse(boolean value, String message) {
    if (value) {
      throw new AssertionError(message);
    }
  }

  public static final class Bean {
    public List<RestTfvcVerifiedLocalVersionEntry> REST_VERIFIED_LOCAL_VERSIONS =
        new ArrayList<RestTfvcVerifiedLocalVersionEntry>();
  }
}
