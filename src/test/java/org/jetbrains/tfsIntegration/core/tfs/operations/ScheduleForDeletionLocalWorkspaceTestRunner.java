package org.jetbrains.tfsIntegration.core.tfs.operations;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class ScheduleForDeletionLocalWorkspaceTestRunner {
  private ScheduleForDeletionLocalWorkspaceTestRunner() {
  }

  public static void main(String[] args) throws IOException {
    String scheduleForDeletion = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/operations/ScheduleForDeletion.java");
    String projectConfiguration = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSProjectConfiguration.java");
    String statusProvider = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/StatusProvider.java");
    String serverStatus = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/ServerStatus.java");
    String rollbackEnvironment = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSRollbackEnvironment.java");
    String checkinEnvironment = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSCheckinEnvironment.java");
    String versionControlServer = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/VersionControlServer.java");
    String removeFromTfsAction = source("src/main/java/org/jetbrains/tfsIntegration/actions/RemoveFromTfsAction.java");
    String pluginXml = source("src/main/resources/META-INF/plugin.xml");

    assertContains(scheduleForDeletion, "workspace.isLocal()",
        "Remove from TFS should inspect source-owned local workspace flag before legacy deletion scheduling");
    assertContains(scheduleForDeletion, "scheduleLocalWorkspacePendingRemove",
        "local workspace Remove from TFS should use the source-owned pending-remove branch");
    assertContains(scheduleForDeletion, "RestTfvcPendingRemoveStore.add",
        "local workspace Remove from TFS should persist explicit pending-remove state");
    assertContains(scheduleForDeletion, "RestTfvcPendingAddStore.find",
        "local workspace Remove from TFS should detect source-owned pending-add markers");
    assertContains(scheduleForDeletion, "RestTfvcPendingAddStore.remove",
        "local workspace Remove from TFS should cancel source-owned pending-add markers instead of creating conflicting state");
    assertContains(scheduleForDeletion, "NO_SAFE_SERVER_PATH_MESSAGE",
        "local workspace Remove from TFS should refuse missing safe server paths");
    assertContains(scheduleForDeletion, "RestTfvcPendingRemoveStore.isValidServerPath",
        "local workspace Remove from TFS should validate TFVC server paths before storing markers");
    assertContains(scheduleForDeletion, "resolveExistingLocalPath",
        "local workspace Remove from TFS should recover from stale locally-deleted rows before refusing keep-local remove");
    assertContains(scheduleForDeletion, "workspace.findLocalPathByServerPathCached",
        "local workspace Remove from TFS should use cached explicit mappings to remap stale local paths");
    assertOrder(scheduleForDeletion,
        "path = resolveExistingLocalPath(workspace, path);",
        "errors.add(new VcsException(LOCAL_FILE_REQUIRED_MESSAGE",
        "stale local paths should be remapped before missing-file delete is refused");
    assertContains(scheduleForDeletion, "TfsFileUtil.markFileDirty",
        "local workspace Remove from TFS should refresh the status overlay after marker creation");
    assertOrder(scheduleForDeletion,
        "workspace.isLocal()",
        "workspace.getServer().getVCS().queryPendingSetsByLocalPaths",
        "local workspace guard must run before legacy pending-change queries");
    assertOrder(scheduleForDeletion,
        "workspace.isLocal()",
        "workspace.getServer().getVCS().scheduleForDeletionAndUpateLocalVersion",
        "local workspace guard must run before SOAP-backed scheduleForDeletion");
    assertNotContains(scheduleForDeletion, "tf.exe",
        "Remove from TFS guard must not introduce command-line fallback");
    assertNotContains(scheduleForDeletion, "TF400032",
        "local workspace Remove from TFS should not depend on the legacy TF400032 fault");

    String pendingRemoveEntry = source("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcPendingRemoveEntry.java");
    String pendingRemoveStore = source("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcPendingRemoveStore.java");

    assertContains(projectConfiguration, "REST_PENDING_REMOVES",
        "project configuration should persist source-owned pending-remove entries");
    assertContains(pendingRemoveEntry, "RestTfvcPendingRemoveEntry",
        "source-owned pending-remove entry model should exist");
    assertContains(pendingRemoveEntry, "serverUri",
        "pending-remove entry should carry server identity");
    assertContains(pendingRemoveEntry, "workspaceName",
        "pending-remove entry should carry workspace name identity");
    assertContains(pendingRemoveEntry, "workspaceOwner",
        "pending-remove entry should carry workspace owner identity");
    assertContains(pendingRemoveEntry, "serverPath",
        "pending-remove entry should carry TFVC server path");
    assertContains(pendingRemoveEntry, "localPath",
        "pending-remove entry should carry local path");
    assertContains(pendingRemoveEntry, "directory",
        "pending-remove entry should preserve file/folder type for status overlay");
    assertContains(pendingRemoveStore, "REST_PENDING_REMOVES",
        "source-owned pending-remove store should read/write the project state field");
    assertContains(pendingRemoveStore, "copyEntries",
        "source-owned pending-remove store should defensively copy persisted entries");
    assertContains(pendingRemoveStore, "isValidServerPath",
        "source-owned pending-remove store should validate TFVC server paths");
    assertContains(pendingRemoveStore, "RestTfvcPendingAddStore.remove",
        "source-owned pending-remove store should enforce add/remove marker exclusivity");
    assertContains(pendingRemoveStore, "matchesWorkspace",
        "source-owned pending-remove store should scope entries by workspace identity");
    assertContains(pendingRemoveStore, "getServerUri",
        "source-owned pending-remove store should store server URI identity");
    assertContains(pendingRemoveStore, "getWorkspaceName",
        "source-owned pending-remove store should store workspace name identity");
    assertContains(pendingRemoveStore, "getWorkspaceOwner",
        "source-owned pending-remove store should store workspace owner identity");
    assertContains(statusProvider, "LocalPendingIndex.create",
        "status provider should build a per-refresh source-owned pending marker index");
    assertContains(statusProvider, "localStateSnapshot.findRemove",
        "status provider should overlay source-owned pending removes into Local Changes");
    assertContains(statusProvider, "ServerStatus.LocalPendingRemove",
        "status provider should use a source-owned status row for local pending removes");
    assertContains(serverStatus, "class LocalPendingRemove",
        "ServerStatus should expose a source-owned pending-remove status");
    assertContainsNear(serverStatus, "class LocalPendingRemove",
        "statusVisitor.unversioned(localPath, localItemExists, this)", 1600,
        "LocalPendingRemove should render through the existing unversioned visitor path when local content remains");
    assertContains(rollbackEnvironment, "RestTfvcPendingRemoveStore.find",
        "rollback should identify source-owned pending-remove markers with workspace-qualified lookup");
    assertContains(rollbackEnvironment, "RestTfvcPendingRemoveStore.remove",
        "rollback should remove source-owned pending-remove state without legacy undo");
    assertContains(checkinEnvironment, "sourceOwnedPendingRemoves",
        "check-in should guard source-owned pending removes from fake legacy success");
    assertContains(checkinEnvironment, "RestTfvcPendingRemoveStore.find",
        "check-in pending-remove guard should use workspace-qualified store lookup");
    assertNotContains(checkinEnvironment, "RestTfvcPendingRemoveStore.contains",
        "check-in pending-remove guard must not use unscoped local-path matching");
    assertContains(checkinEnvironment, "pending-remove files is intentionally blocked",
        "check-in should clearly refuse source-owned pending-remove files until REST remove commit is implemented");
    assertContains(removeFromTfsAction, "TFSVcs.isUnderTFS",
        "Remove from TFS action should enable only for files under TFS roots");
    assertContains(removeFromTfsAction, "getStatus(file)",
        "Remove from TFS action should gate selected files by IDE file status");
    assertContains(removeFromTfsAction, "if (!areVersionedFiles(project, files))",
        "Remove from TFS action should revalidate stale action data before scheduling");
    assertContains(removeFromTfsAction, "FileStatus.ADDED",
        "Remove from TFS action should be enabled for source-owned pending-add rows shown as added files");
    assertContains(removeFromTfsAction, "ScheduleForDeletion.execute",
        "Remove from TFS action should route through the guarded deletion scheduler");
    assertContains(pluginXml, "Tfs.RemoveFromTfs",
        "Remove from TFS keep-local action should be registered in plugin.xml");
    assertContains(pluginXml, "RemoveFromTfsAction",
        "Remove from TFS keep-local action should be wired to the source-owned action class");
    assertContains(pluginXml, "group-id=\"ChangesViewPopupMenu\" relative-to-action=\"$Delete\" anchor=\"before\"",
        "Remove from TFS keep-local action should appear above Delete in the Local Changes context menu");
    assertContains(pluginXml, "group-id=\"ProjectViewPopupMenuModifyGroup\" relative-to-action=\"$Delete\" anchor=\"before\"",
        "Remove from TFS keep-local action should appear above Delete in the project-view context menu");
    assertNotContains(removeFromTfsAction, "createChangeset",
        "Remove from TFS action must not create REST changesets");
    assertNotContains(removeFromTfsAction, "checkIn(",
        "Remove from TFS action must not call legacy check-in");
    assertNotContains(pendingRemoveStore, "public static boolean contains",
        "pending-remove store should not expose unscoped contains(project, localPath)");
    assertNotContains(pendingRemoveStore, "public static int remove(@Nullable Project project, FilePath localPath)",
        "pending-remove store should not expose unscoped remove(project, localPath)");

    assertForbiddenPendingRemoveMarkers(pendingRemoveEntry, "pending-remove entry");
    assertForbiddenPendingRemoveMarkers(pendingRemoveStore, "pending-remove store");

    assertContains(versionControlServer, "public ResultWithFailures<GetOperation> scheduleForDeletionAndUpateLocalVersion",
        "legacy scheduleForDeletion endpoint still exists for deferred paths");
    assertContains(versionControlServer, "pendChanges(workspaceName, workspaceOwner",
        "legacy scheduleForDeletion still routes to SOAP pendChanges, so the preflight guard is required");
    assertContains(versionControlServer, "RequestType.Delete",
        "legacy scheduleForDeletion still uses SOAP delete requests, so marker store must avoid this path");

    System.out.println("All schedule-for-deletion local workspace tests passed");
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

  private static void assertForbiddenPendingRemoveMarkers(String text, String label) {
    assertNotContains(text, "pendChanges", label + " must not call SOAP pendChanges");
    assertNotContains(text, "RequestType.Delete", label + " must not use legacy delete request type");
    assertNotContains(text, "scheduleForDeletionAndUpateLocalVersion", label + " must not call legacy deletion scheduling");
    assertNotContains(text, "VersionControlServer", label + " must not call legacy version-control server");
    assertNotContains(text, "Workstation", label + " must not use legacy workstation cache");
    assertNotContains(text, "WorkstationHelper", label + " must not group through legacy workstation helper");
    assertNotContains(text, "createChangeset", label + " must not create REST changesets during Remove from TFS scheduling");
    assertNotContains(text, "RestTfvcCheckinService", label + " must not call REST check-in during Remove from TFS scheduling");
    assertNotContains(text, "uploadItem", label + " must not upload content during Remove from TFS scheduling");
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
