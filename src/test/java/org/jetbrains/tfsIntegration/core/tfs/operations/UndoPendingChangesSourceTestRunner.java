package org.jetbrains.tfsIntegration.core.tfs.operations;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class UndoPendingChangesSourceTestRunner {
  private UndoPendingChangesSourceTestRunner() {
  }

  public static void main(String[] args) throws IOException {
    String undo = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/operations/UndoPendingChanges.java");
    String rollback = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSRollbackEnvironment.java");
    String restoreModified = methodSource(rollback, "private void restoreModifiedContentFromBaseRevision");
    String rollbackPendingAdds = methodSource(rollback, "private void rollbackSourceOwnedPendingAdds");
    String rollbackPendingRemoves = methodSource(rollback, "private void rollbackSourceOwnedPendingRemoves");

    assertContains(undo, "tolerateStaleUnlockFailure",
        "UndoPendingChanges should expose rollback-scoped stale unlock tolerance");
    assertContains(undo, "TF14090",
        "UndoPendingChanges should match the exact stale unlock TF14090 code");
    assertContains(undo, "Cannot unlock",
        "UndoPendingChanges should match stale unlock text when code is unavailable");
    assertContains(undo, "not currently locked",
        "UndoPendingChanges should not suppress unrelated unlock failures");
    assertContains(undo, "return execute(project, workspace, serverPaths, forbidDownload, progress, tolerateNoChangesFailure, false)",
        "existing callers should keep stale unlock tolerance disabled");
    assertContains(rollback, "tolerateNoChangesFailure, true",
        "normal rollback should enable stale unlock tolerance without changing other callers");
    assertContains(rollback, "new ApplyProgress.RollbackProgressWrapper(listener), false, true",
        "missing-file rollback should enable stale unlock tolerance");
    assertContains(rollback, "List<FilePath> staleExistingFiles",
        "missing-file rollback should detect stale Locally Deleted rows that now exist on disk");
    assertContains(rollback, "TfsFileUtil.localItemExists(file)",
        "missing-file rollback should re-check disk existence before downloading missing content");
    assertOrder(rollback, "TfsPostUpdateRefresh.scheduleLocalChangeFiles(this.myProject, staleExistingFiles)",
        "WorkstationHelper.processByWorkspacesWithExplicitMappings(missingFiles",
        "stale existing Locally Deleted rows should be refreshed before true missing-file rollback work");
    assertContains(rollback, "restoreModifiedContentFromBaseRevision",
        "Local Changes rollback should restore edited file bytes from the before revision");
    assertContains(rollback, "modifiedLocalPaths",
        "edited-file rollback should isolate modification paths from add/delete rollback paths");
    assertContains(rollback, "this.undoPendingChanges(modifiedLocalPaths, vcsExceptions, listener, true)",
        "edited-file rollback should tolerate no legacy pending checkout before byte restore");
    assertContains(rollback, "this.undoPendingChanges(localPaths, vcsExceptions, listener, false)",
        "non-edit rollback should keep strict no-pending-change handling");
    assertContains(rollback, "ByteBackedContentRevision",
        "edited-file rollback should preserve binary bytes where IntelliJ exposes byte-backed content");
    assertContains(rollback, "TfsFileUtil.setFileContent",
        "edited-file rollback should write restored content locally");
    assertContains(rollback, "currentContentMatches(target, content)",
        "edited-file rollback should avoid rewriting a file already restored by undo");
    assertContains(rollback, "Arrays.equals(Files.readAllBytes(target.toPath()), content)",
        "edited-file rollback should compare current bytes before fallback write");
    assertContains(rollback, "TfsPostUpdateRefresh.scheduleLocalChangeFiles",
        "edited-file rollback should coalesce Local Changes invalidation after restoring content");
    assertContains(rollback, "restoredPaths.add(localPath)",
        "edited-file rollback should refresh only successfully restored files");
    assertContains(rollbackPendingAdds, "List<FilePath> refreshedPaths",
        "source-owned pending-add rollback should collect changed paths for targeted refresh");
    assertContains(rollbackPendingAdds, "refreshedPaths.add(localPath.getLocalPath())",
        "source-owned pending-add rollback should refresh successfully removed marker paths");
    assertContains(rollbackPendingAdds, "TfsPostUpdateRefresh.scheduleLocalChangeFiles(this.myProject, refreshedPaths)",
        "source-owned pending-add rollback should invalidate Local Changes through the shared coalesced refresh helper");
    assertContains(rollbackPendingRemoves, "List<FilePath> refreshedPaths",
        "source-owned pending-remove rollback should collect changed paths for targeted refresh");
    assertContains(rollbackPendingRemoves, "refreshedPaths.add(localPath.getLocalPath())",
        "source-owned pending-remove rollback should refresh successfully removed marker paths");
    assertContains(rollbackPendingRemoves, "TfsPostUpdateRefresh.scheduleLocalChangeFiles(this.myProject, refreshedPaths)",
        "source-owned pending-remove rollback should invalidate Local Changes through the shared coalesced refresh helper");
    assertOrder(rollback, "this.undoPendingChanges(localPaths", "this.restoreModifiedContentFromBaseRevision",
        "edited-file content restore should run after legacy/source-owned pending rollback");
    assertOrder(rollback, "if (!currentContentMatches(target, content))", "TfsFileUtil.setFileContent",
        "edited-file rollback should skip fallback write when undo already restored exact bytes");
    assertOrder(restoreModified, "TfsFileUtil.setFileContent", "TfsPostUpdateRefresh.scheduleLocalChangeFiles",
        "edited-file rollback should queue Local Changes refresh after content write");
    System.out.println("All undo pending changes source tests passed");
  }

  private static String source(String path) throws IOException {
    return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
  }

  private static void assertContains(String text, String expected, String message) {
    if (!text.contains(expected)) {
      throw new AssertionError(message + ": missing <" + expected + ">");
    }
  }

  private static void assertOrder(String text, String first, String second, String message) {
    int firstIndex = text.indexOf(first);
    int secondIndex = text.indexOf(second);
    if (firstIndex < 0 || secondIndex < 0 || firstIndex >= secondIndex) {
      throw new AssertionError(message + ": expected <" + first + "> before <" + second + ">");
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
