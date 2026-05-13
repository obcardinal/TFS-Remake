package org.jetbrains.tfsIntegration.core.tfs.operations;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class ScheduleForAdditionLocalWorkspaceTestRunner {
  private ScheduleForAdditionLocalWorkspaceTestRunner() {
  }

  public static void main(String[] args) throws IOException {
    String scheduleForAddition = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/operations/ScheduleForAddition.java");
    String pendingAddEntry = source("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcPendingAddEntry.java");
    String pendingAddStore = source("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcPendingAddStore.java");
    String projectConfiguration = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSProjectConfiguration.java");
    String statusProvider = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/StatusProvider.java");
    String serverStatus = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/ServerStatus.java");
    String rollbackEnvironment = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSRollbackEnvironment.java");
    String checkinEnvironment = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSCheckinEnvironment.java");
    String fileListener = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSFileListener.java");
    String versionControlServer = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/VersionControlServer.java");
    String exceptionManager = source("src/main/java/org/jetbrains/tfsIntegration/exceptions/TfsExceptionManager.java");

    assertContains(scheduleForAddition, "workspace.isLocal()",
        "Add to VCS should inspect source-owned local workspace flag before legacy scheduling");
    assertContains(scheduleForAddition, "scheduleLocalWorkspacePendingAdd",
        "local workspace Add to VCS should use the source-owned pending-add branch");
    assertContains(scheduleForAddition, "RestTfvcPendingAddStore.add",
        "local workspace Add to VCS should persist explicit pending-add state");
    assertContains(scheduleForAddition, "RestTfvcPendingRemoveStore.find",
        "local workspace Add to VCS should detect source-owned keep-local remove markers");
    assertContains(scheduleForAddition, "RestTfvcPendingRemoveStore.remove",
        "local workspace Add to VCS should re-track a keep-local removed file by clearing the pending-remove marker");
    assertContains(scheduleForAddition, "NO_SAFE_SERVER_PATH_MESSAGE",
        "local workspace Add to VCS should refuse missing safe server paths");
    assertContains(scheduleForAddition, "TfIgnore.Context tfIgnore = TfIgnore.createContext()",
        "local workspace Add to VCS should create per-operation .tfignore contexts");
    assertContains(scheduleForAddition, "tfIgnore.isIgnored",
        "local workspace Add to VCS should respect .tfignore before storing pending-add state");
    assertContains(scheduleForAddition, "collectDirectoryPendingAdds",
        "local workspace Add to VCS should expand selected directories into source-owned file pending-add markers");
    assertContains(scheduleForAddition, "public static List<FilePath> collectAddableFilePaths",
        "Add to VCS callers should be able to expand selected directories before workspace mapping");
    assertContains(scheduleForAddition, "VersionControlPath.getCombinedServerPath",
        "local workspace Add to VCS should derive child TFVC paths from the selected directory mapping");
    assertContains(scheduleForAddition, "workspace.findServerPathsByLocalPathCached(childPath, false)",
        "local workspace Add to VCS should prefer workspace child mappings before directory-path fallback");
    assertContains(scheduleForAddition, "new LocalFilePath(child.getPath(), child.isDirectory())",
        "local workspace Add to VCS should preserve child file/directory identity while traversing selected directories");
    assertContains(scheduleForAddition, "TfsFileUtil.markDirtyRecursively(project, dirtyRoot)",
        "local workspace Add to VCS should refresh selected directory roots after recursive pending-add scheduling");
    assertNotContains(scheduleForAddition, "directory pending-add is not implemented yet",
        "local workspace Add to VCS should no longer reject selected directories before recursing child files");
    assertOrder(scheduleForAddition,
        "workspace.isLocal()",
        "workspace.getServer().getVCS().scheduleForAddition",
        "local workspace guard must run before the SOAP-backed scheduleForAddition call");
    assertNotContains(scheduleForAddition, "tf.exe",
        "Add to VCS guard must not introduce command-line fallback");
    assertNotContains(scheduleForAddition, "pending-add state is not implemented yet",
        "local workspace Add to VCS should no longer advertise pending-add as unimplemented");
    assertNotContains(scheduleForAddition, "TF400032",
        "local workspace Add to VCS should not depend on the legacy TF400032 fault");

    assertContains(projectConfiguration, "REST_PENDING_ADDS",
        "project configuration should persist source-owned pending-add entries");
    assertContains(pendingAddEntry, "RestTfvcPendingAddEntry",
        "source-owned pending-add entry model should exist");
    assertContains(pendingAddStore, "REST_PENDING_ADDS",
        "source-owned pending-add store should read/write the project state field");
    assertContains(pendingAddStore, "copyEntries",
        "source-owned pending-add store should defensively copy persisted entries");
    assertContains(pendingAddStore, "isValidServerPath",
        "source-owned pending-add store should validate TFVC server paths");
    assertContains(pendingAddStore, "RestTfvcPendingRemoveStore.remove",
        "source-owned pending-add store should enforce add/remove marker exclusivity");
    assertContains(pendingAddStore, "path.getLocalPath().isDirectory()",
        "source-owned pending-add store should defensively refuse directory markers");
    assertContains(statusProvider, "LocalPendingIndex.create",
        "status provider should build a per-refresh source-owned pending marker index");
    assertContains(statusProvider, "localStateSnapshot.findAdd",
        "status provider should overlay source-owned pending adds into Local Changes");
    assertContains(statusProvider, "ServerStatus.LocalPendingAdd",
        "status provider should use a source-owned status row for local pending adds");
    assertContains(serverStatus, "class LocalPendingAdd",
        "ServerStatus should expose a source-owned scheduled-for-addition status");
    assertContains(rollbackEnvironment, "RestTfvcPendingAddStore.remove",
        "rollback should remove source-owned pending-add state without legacy undo");
    assertContains(checkinEnvironment, "sourceOwnedPendingAdds",
        "check-in should guard source-owned pending adds from fake legacy success");
    assertContains(checkinEnvironment, "RestTfvcPendingAddStore.find",
        "check-in pending-add guard should use workspace-qualified store lookup");
    assertContains(checkinEnvironment, "ScheduleForAddition.collectAddableFilePaths(TfsFileUtil.getFilePaths((Collection)files))",
        "Add to VCS should expand selected directories before explicit local mapping on clean machines");
    assertContains(checkinEnvironment, "processByWorkspacesWithExplicitMappings(addableFiles, false",
        "Add to VCS should route expanded child files through explicit local mappings on clean machines");
    assertContains(fileListener, "ScheduleForAddition.collectAddableFilePaths(TfsFileUtil.getFilePaths(addedFiles))",
        "interactive Add to VCS should expand selected directories before explicit local mapping");
    assertContains(fileListener, "processByWorkspacesWithExplicitMappings(addableFiles, false",
        "interactive Add to VCS should map expanded child files rather than selected directory roots");
    assertContains(checkinEnvironment, "processByWorkspacesWithExplicitMappings(files, false",
        "source-owned pending-add check-in detection should use explicit local mappings on clean machines");
    assertNotContains(checkinEnvironment, "RestTfvcPendingAddStore.contains",
        "check-in pending-add guard must not use unscoped local-path matching");
    assertContains(checkinEnvironment, "commitSourceOwnedPendingAdds",
        "check-in should route source-owned pending-add files through a dedicated REST add path");
    assertContains(checkinEnvironment, "RestTfvcCheckinChange.add",
        "check-in should build REST add changes from source-owned pending-add markers");
    assertContains(checkinEnvironment, "RestTfvcPendingAddStore.remove",
        "successful REST add check-in should clear committed source-owned pending-add markers");
    assertNotContains(pendingAddStore, "public static boolean contains",
        "pending-add store should not expose unscoped contains(project, localPath)");
    assertNotContains(pendingAddStore, "public static int remove(@Nullable Project project, FilePath localPath)",
        "pending-add store should not expose unscoped remove(project, localPath)");

    assertForbiddenPendingAddMarkers(pendingAddEntry, "pending-add entry");
    assertForbiddenPendingAddMarkers(pendingAddStore, "pending-add store");

    assertContains(versionControlServer, "public ResultWithFailures<GetOperation> scheduleForAddition",
        "legacy scheduleForAddition endpoint still exists for deferred paths");
    assertContains(versionControlServer, "pendChanges(workspaceName, workspaceOwner",
        "legacy scheduleForAddition still routes to SOAP pendChanges, so the preflight guard is required");
    assertContains(versionControlServer, "tfvcEncodingForLocalPath(itemPath.getLocalPath(), projectOrComponent)",
        "legacy SOAP add scheduling should use the local IntelliJ charset instead of a hard-coded code page");
    assertContains(versionControlServer, "TfvcEncoding.codePageForCharset(localPath.getCharset((Project)projectOrComponent))",
        "legacy SOAP add scheduling helper should map IntelliJ charsets to TFVC code pages");
    assertContains(versionControlServer, "return TfvcEncoding.UTF8_CODE_PAGE",
        "legacy SOAP add scheduling helper should fall back to UTF-8 only when no local charset mapping is available");
    assertNotContains(versionControlServer, "changeRequest.setEnc(1251)",
        "legacy SOAP add scheduling must not force Cyrillic code page 1251 for every added file");

    assertContains(exceptionManager, "TF400032",
        "remaining legacy SOAP paths should map local-workspace pending-change faults clearly");
    assertContains(exceptionManager, "OperationFailedException",
        "TF400032 fallback should not be reported as UnknownException");

    System.out.println("All schedule-for-addition local workspace tests passed");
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

  private static void assertForbiddenPendingAddMarkers(String text, String label) {
    assertNotContains(text, "pendChanges", label + " must not call SOAP pendChanges");
    assertNotContains(text, "RequestType.Add", label + " must not use legacy add request type");
    assertNotContains(text, "VersionControlServer", label + " must not call legacy version-control server");
    assertNotContains(text, "Workstation", label + " must not use legacy workstation cache");
    assertNotContains(text, "WorkstationHelper", label + " must not group through legacy workstation helper");
    assertNotContains(text, "createChangeset", label + " must not create REST changesets during Add to VCS scheduling");
    assertNotContains(text, "RestTfvcCheckinService", label + " must not call REST check-in during Add to VCS scheduling");
    assertNotContains(text, "uploadItem", label + " must not upload content during Add to VCS scheduling");
    assertNotContains(text, "queryPendingSetsByLocalPaths", label + " must not query legacy pending sets");
    assertNotContains(text, "GetOperation", label + " must not apply get operations");
    assertNotContains(text, "TfsRequestManager", label + " must not call legacy request manager");
    assertNotContains(text, "TfsBeansHolder", label + " must not use legacy bean holder");
    assertNotContains(text, "WebServiceHelper", label + " must not use SOAP helper");
    assertNotContains(text, "com.microsoft.tfs.core", label + " must not import the old TFS SDK");
    assertNotContains(text, "com.microsoft.schemas.teamfoundation", label + " must not import generated SOAP DTOs");
    assertNotContains(text, "tf.exe", label + " must not shell out");
  }
}
