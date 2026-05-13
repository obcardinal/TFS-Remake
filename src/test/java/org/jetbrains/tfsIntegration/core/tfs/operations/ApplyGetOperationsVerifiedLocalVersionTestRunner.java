package org.jetbrains.tfsIntegration.core.tfs.operations;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ApplyGetOperationsVerifiedLocalVersionTestRunner {
  private ApplyGetOperationsVerifiedLocalVersionTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    String source = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/operations/ApplyGetOperations.java");
    String executeMethod = methodSource(source, "private void execute()");
    String createFileMethod = methodSource(source, "private void processCreateFile");
    String fileChangeMethod = methodSource(source, "private void processFileChange");
    String queueMethod = methodSource(source, "private void queueVerifiedLocalVersion");
    String recordMethod = methodSource(source, "private void recordVerifiedLocalVersions");
    String deleteClearMethod = methodSource(source, "private void clearDeletedLocalState");
    String refreshMethod = methodSource(source, "private void refreshRecordedLocalState");
    String canDeleteFolderMethod = methodSource(source, "private boolean canDeleteFolder");

    assertContains(source, "myVerifiedLocalVersionCandidates",
        "Apply get should keep successful file get candidates for clean-state marker recording");
    assertContains(source, "myDeletedLocalStatePaths",
        "Apply get should remember deleted local paths for stale marker cleanup");
    assertOrder(executeMethod,
        "updateLocalVersions",
        "recordVerifiedLocalVersions",
        "verified local-version markers must be recorded only after legacy local-version update succeeds");
    assertOrder(executeMethod,
        "recordVerifiedLocalVersions",
        "clearDeletedLocalState",
        "downloaded clean markers should be persisted before stale delete state is cleared");
    assertOrder(executeMethod,
        "clearDeletedLocalState",
        "refreshRecordedLocalState",
        "local changes refresh should run after marker and pending-state updates");

    assertOrder(createFileMethod,
        "downloadFile(operation)",
        "updateLocalVersion(operation)",
        "created files should only queue local-version updates after the server download succeeds");
    assertOrder(createFileMethod,
        "updateLocalVersion(operation)",
        "queueVerifiedLocalVersion(operation, target)",
        "new server files from Update Project should be marked as clean tracked files after local-version update is queued");
    assertOrder(createFileMethod,
        "queueVerifiedLocalVersion(operation, target)",
        "addToGroup(\"CREATED\"",
        "new server files should have source-owned clean-state proof before UI update grouping");

    assertContains(fileChangeMethod, "boolean downloadedServerContent = !change.contains(ChangeType_type0.Add)",
        "file updates should not mark local Add operations as clean server downloads");
    assertContains(fileChangeMethod, "queueVerifiedLocalVersion(operation, target)",
        "downloaded file updates should queue verified local-version markers");
    assertContains(fileChangeMethod, "queueDeletedLocalStateClear(operation, source)",
        "server deletes or renames should clear stale source-owned local state for the old path");

    assertContains(queueMethod, "this.myDownloadMode == ApplyGetOperations.DownloadMode.FORBID",
        "forbid-download operations must not record clean local-version markers");
    assertContains(queueMethod, "this.myDownloadMode == ApplyGetOperations.DownloadMode.MERGE",
        "merge operations must not record clean markers for user-merged content");
    assertContains(queueMethod, "operation.getType() != ItemType.File",
        "only files should receive verified local-version content markers");
    assertContains(queueMethod, "RestTfvcVerifiedLocalVersionStore.isValidServerPath(serverPath)",
        "marker candidates must require a TFVC server path");
    assertContains(queueMethod, "localVersion <= 0",
        "marker candidates must require a positive server/local version");
    assertContains(queueMethod, "itemId <= 0",
        "marker candidates must require a positive item id");
    assertContains(queueMethod, "VcsUtil.getFilePath(target, false)",
        "marker candidates should persist the exact downloaded local file path");

    assertOrder(recordMethod,
        "RestTfvcVerifiedLocalVersionStore.record(",
        "RestTfvcPendingAddStore.remove",
        "source-owned pending state should be cleared only after marker recording succeeds");
    assertContains(recordMethod, "RestTfvcPendingRemoveStore.remove",
        "successful clean marker recording should clear stale source-owned remove state");
    assertContains(recordMethod, "RestTfvcPendingDeleteStore.remove",
        "successful clean marker recording should clear stale source-owned delete state");

    assertContains(deleteClearMethod, "RestTfvcVerifiedLocalVersionStore.remove",
        "server deletes should remove stale verified clean markers");
    assertContains(deleteClearMethod, "RestTfvcPendingAddStore.remove",
        "server deletes should remove stale source-owned pending adds");
    assertContains(deleteClearMethod, "RestTfvcPendingRemoveStore.remove",
        "server deletes should remove stale source-owned pending removes");
    assertContains(deleteClearMethod, "RestTfvcPendingDeleteStore.remove",
        "server deletes should remove stale source-owned pending deletes");

    assertContains(refreshMethod, "TfsPostUpdateRefresh.scheduleLocalChangeFiles",
        "Update Project should queue exact changed paths through the coalesced post-refresh helper");
    assertContains(source, "mySourceDeletePathKeys",
        "folder delete checks should cache source delete operations instead of rescanning all operations per child");
    assertContains(source, "private Set<String> sourceDeletePathKeys()",
        "folder delete checks should build a reusable source delete set");
    assertContains(canDeleteFolderMethod, "sourceDeletePathKeys().contains(fileKey(child))",
        "folder delete checks should use O(1) delete membership checks");
    System.out.println("All apply-get verified local-version source tests passed");
  }

  private static String source(String path) throws IOException {
    return new String(Files.readAllBytes(Path.of(path)), StandardCharsets.UTF_8);
  }

  private static String methodSource(String source, String signature) {
    int start = source.indexOf(signature);
    if (start < 0) {
      throw new AssertionError("Missing method signature: " + signature);
    }
    int brace = source.indexOf('{', start);
    if (brace < 0) {
      throw new AssertionError("Missing method body for: " + signature);
    }
    int depth = 0;
    for (int i = brace; i < source.length(); i++) {
      char c = source.charAt(i);
      if (c == '{') {
        depth++;
      } else if (c == '}') {
        depth--;
        if (depth == 0) {
          return source.substring(start, i + 1);
        }
      }
    }
    throw new AssertionError("Unterminated method body for: " + signature);
  }

  private static void assertContains(String text, String expected, String message) {
    if (!text.contains(expected)) {
      throw new AssertionError(message + ": missing <" + expected + ">");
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
