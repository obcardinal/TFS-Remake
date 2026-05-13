package org.jetbrains.tfsIntegration.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class TFSStandardRemoveFromVcsSourceTestRunner {
  private TFSStandardRemoveFromVcsSourceTestRunner() {
  }

  public static void main(String[] args) throws IOException {
    String checkinEnvironment = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSCheckinEnvironment.java");
    String fileListener = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSFileListener.java");
    String scheduleForDeletion = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/operations/ScheduleForDeletion.java");

    String scheduleMissing = methodSource(checkinEnvironment, "public List<VcsException> scheduleMissingFileForDeletion");
    assertContains(scheduleMissing, "WorkstationHelper.processByWorkspacesWithExplicitMappings(files, false, this.myVcs.getProject()",
        "standard Remove from VCS should use explicit project mappings on clean machines");
    assertContains(scheduleMissing, "ScheduleForDeletion.scheduleMissingFilesForDeletion",
        "standard Remove from VCS should call the missing-file scheduler, not the keep-local scheduler");
    assertContains(scheduleMissing, "List<FilePath> orphanPaths",
        "standard Remove from VCS should report unmapped paths");
    assertContains(scheduleMissing, "Team Foundation Server mapping not found for:",
        "standard Remove from VCS should preserve visible mapping errors");
    assertNotContains(scheduleMissing, "ScheduleForDeletion.execute",
        "standard Remove from VCS must not call the keep-local deletion scheduler directly");
    assertForbiddenMutationTokens(scheduleMissing, "standard Remove from VCS environment method");

    String executeDelete = methodSource(fileListener, "protected void executeDelete");
    String performDeletion = methodSource(fileListener, "protected void performDeletion");
    assertContains(executeDelete, "if (workspace.isLocal())",
        "Project View delete should not run legacy pending-change pre-cleanup for local workspaces");
    assertOrder(executeDelete, "if (workspace.isLocal())", "queryPendingSetsByLocalPaths",
        "local-workspace delete guard should run before SOAP pending-change lookup");
    assertContains(performDeletion, "WorkstationHelper.processByWorkspacesWithExplicitMappings(filesToDelete, false, this.myProject",
        "Project View delete should use explicit mappings before scheduling deletion");
    assertContains(performDeletion, "ScheduleForDeletion.scheduleMissingFilesForDeletion",
        "Project View delete should use the same missing-file scheduler as standard Remove from VCS");
    assertContains(performDeletion, "Team Foundation Server mapping not found for:",
        "Project View delete should preserve visible mapping errors");
    assertNotContains(performDeletion, "ScheduleForDeletion.execute",
        "Project View delete must not call the keep-local deletion scheduler directly");
    assertForbiddenMutationTokens(performDeletion, "Project View delete final scheduling method");

    assertContains(scheduleForDeletion, "scheduleMissingFilesForDeletion",
        "ScheduleForDeletion should expose a standard missing-file entry point");
    assertContains(scheduleForDeletion, "scheduleLocalWorkspaceMissingFileDeletion",
        "ScheduleForDeletion should keep local-workspace missing-file behavior separate from keep-local remove");
    String missingScheduler = methodSource(scheduleForDeletion, "private static Collection<VcsException> scheduleLocalWorkspaceMissingFileDeletion");
    assertContains(missingScheduler, "path = resolveExistingLocalPath(workspace, originalPath)",
        "missing-file scheduler should remap stale deleted rows before deciding the row is truly missing");
    assertOrder(missingScheduler, "path = resolveExistingLocalPath(workspace, originalPath)", "TfsFileUtil.localItemExists(path.getLocalPath())",
        "stale local paths should be remapped before the existence decision");
    assertContains(missingScheduler, "TfsPostUpdateRefresh.scheduleLocalChangeFiles(project, staleExistingFiles)",
        "stale existing Locally Deleted rows should be coalesced for refresh instead of being marked for keep-local remove");
    assertContains(missingScheduler, "RestTfvcPendingAddStore.remove",
        "standard missing-file remove should clear source-owned pending-add markers for deleted added files");
    assertContains(missingScheduler, "cancelScheduledAddition",
        "standard missing-file remove should cancel scheduled additions instead of reporting a delete error");
    assertContains(missingScheduler, "UndoPendingChanges.execute",
        "legacy/local-workspace pending-add rows should be undone instead of converted to pending-delete");
    assertContains(missingScheduler, "cancelledPendingAdds",
        "cancelled pending-add rows should be refreshed after scheduling");
    assertNotContains(missingScheduler, "cannot schedule TFVC delete for a server-side pending-add item",
        "pending-add rows should no longer produce a user-visible Remove from VCS delete error");
    assertContains(missingScheduler, "StatusProvider.visitByStatus",
        "true missing-file delete should load authoritative TFVC status before creating a source-owned marker");
    assertContains(missingScheduler, "RestTfvcPendingDeleteStore.add",
        "true missing-file delete should create source-owned pending-delete markers");
    assertContains(missingScheduler, "scheduledPendingDeletes.add(localPath)",
        "true missing-file delete should track successfully scheduled rows for targeted Local Changes refresh");
    assertContains(missingScheduler, "staleExistingFiles.addAll(scheduledPendingDeletes)",
        "true missing-file delete should refresh the scheduled missing files, not only stale/cancelled rows");
    assertOrder(missingScheduler, "scheduledPendingDeletes.add(localPath)", "TfsPostUpdateRefresh.scheduleLocalChangeFiles(project, staleExistingFiles)",
        "successful pending-delete scheduling should request a coalesced Local Changes refresh before returning");
    assertContains(missingScheduler, "serverStatus.localVer",
        "true missing-file delete should preserve the server base version");
    assertContains(missingScheduler, "serverStatus.itemId",
        "true missing-file delete should preserve the TFVC item id for rollback/diff content");
    assertContains(missingScheduler, "isAllowedPendingDeleteMapping",
        "true missing-file delete should not trust cached workspace fallback when explicit mappings are configured");
    assertNotContains(missingScheduler, "RestTfvcPendingRemoveStore.add",
        "standard missing-file delete must not create keep-local pending-remove markers");
    assertForbiddenMutationTokens(missingScheduler, "local-workspace missing-file scheduler");

    System.out.println("All standard Remove from VCS source tests passed");
  }

  private static String source(String path) throws IOException {
    return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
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

  private static void assertForbiddenMutationTokens(String text, String label) {
    assertNotContains(text, "scheduleForDeletionAndUpateLocalVersion", label + " must not call legacy delete scheduling directly");
    assertNotContains(text, "pendChanges", label + " must not call SOAP pending-change mutation directly");
    assertNotContains(text, "RequestType.Delete", label + " must not use SOAP delete request type directly");
    assertNotContains(text, "createChangeset", label + " must not create REST changesets during scheduling");
    assertNotContains(text, "tf.exe", label + " must not shell out");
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
    if (firstIndex < 0 || secondIndex < 0 || firstIndex >= secondIndex) {
      throw new AssertionError(message + ": expected <" + first + "> before <" + second + ">");
    }
  }
}
