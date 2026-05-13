package org.jetbrains.tfsIntegration.core.tfs;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import javax.xml.parsers.SAXParserFactory;
import org.jetbrains.tfsIntegration.core.TfsSdkManager;
import org.xml.sax.InputSource;

public final class WorkstationSourceOwnedCacheTestRunner {
  private WorkstationSourceOwnedCacheTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    assertCachePathResolutionMatchesDeprecatedProfileLayout();
    assertCacheReaderLoadsDeprecatedWorkspaceCacheShape();
    assertSourceOwnedCachePathAvoidsRemovedSdk();
    assertVcsRefreshDiscoveryUsesCachedCancelableMappings();
    System.out.println("All source-owned Workstation cache tests passed");
  }

  private static void assertCachePathResolutionMatchesDeprecatedProfileLayout() {
    assertEquals(
        Paths.get("/Users/test/Library/Application Support/Microsoft/Team Foundation/4.0/Cache/VersionControl.config"),
        TfsSdkManager.resolveCacheFilePath(null, "Mac OS X", "/Users/test", null, null, null),
        "macOS cache path");
    assertEquals(
        Paths.get("/home/test/.microsoft/Team Foundation/4.0/Cache/VersionControl.config"),
        TfsSdkManager.resolveCacheFilePath(null, "Linux", "/home/test", null, null, null),
        "Linux cache path");
    assertEquals(
        Paths.get("/LocalAppData/Microsoft/Team Foundation/4.0/Cache/VersionControl.config"),
        TfsSdkManager.resolveCacheFilePath(null, "Windows 11", "/Users/test", "/LocalAppData", "/AppData", "/ProgramData"),
        "Windows cache path");
    assertEquals(
        Paths.get("/explicit-tee-profile/Cache/VersionControl.config"),
        TfsSdkManager.resolveCacheFilePath(" /explicit-tee-profile ", "Mac OS X", "/Users/test", null, null, null),
        "TEE_PROFILE_DIRECTORY cache path");
    assertEquals(
        Paths.get("/Users/test/Library/Application Support/Microsoft/Team Foundation/4.0/Cache/VersionControl.config"),
        TfsSdkManager.resolveCacheFilePath("relative-profile", "Mac OS X", "/Users/test", null, null, null),
        "relative TEE_PROFILE_DIRECTORY should be ignored");
  }

  private static void assertCacheReaderLoadsDeprecatedWorkspaceCacheShape() throws Exception {
    String xml = ""
        + "<VersionControlServer>"
        + "  <Servers>"
        + "    <ServerInfo uri=\"https://dev.azure.com/example\" repositoryGuid=\"collection-guid\">"
        + "      <WorkspaceInfo name=\"workspace-one\" ownerName=\"DOMAIN\\user\" computer=\"HOST\""
        + "          comment=\"comment\" ownerDisplayName=\"User\" isLocalWorkspace=\"true\""
        + "          LastSavedCheckinTimeStamp=\"2024-01-01T00:00:00Z\" options=\"0\" securityToken=\"token-redacted\">"
        + "        <MappedPaths>"
        + "          <MappedPath path=\"/Users/test/legacy-local-only\"/>"
        + "        </MappedPaths>"
        + "        <WorkingFolders>"
        + "          <Map path=\"$/Project\" local=\"/Users/test/project\" status=\"Active\"/>"
        + "          <Map path=\"$/Project/Cloaked\" local=\"/Users/test/project/cloaked\" status=\"Cloaked\"/>"
        + "        </WorkingFolders>"
        + "        <OwnerAliases>"
        + "          <OwnerAlias OwnerAlias=\"user@example.com\"/>"
        + "        </OwnerAliases>"
        + "      </WorkspaceInfo>"
        + "    </ServerInfo>"
        + "  </Servers>"
        + "</VersionControlServer>";

    WorkstationCacheReader reader = new WorkstationCacheReader();
    SAXParserFactory.newInstance().newSAXParser().parse(new InputSource(new StringReader(xml)), reader);

    List<ServerInfo> servers = reader.getServers();
    assertEquals(1, servers.size(), "server count");
    ServerInfo server = servers.get(0);
    assertEquals("https://dev.azure.com/example", server.getUri().toString(), "server URI");
    assertEquals("collection-guid", server.getGuid(), "repository guid");

    List workspaces = server.getWorkspaces();
    assertEquals(1, workspaces.size(), "workspace count");
    WorkspaceInfo workspace = (WorkspaceInfo)workspaces.get(0);
    assertEquals("workspace-one", workspace.getName(), "workspace name");
    assertEquals("DOMAIN\\user", workspace.getOwnerName(), "workspace owner");
    assertTrue(workspace.isLocal(), "workspace local flag");
    assertTrue(workspace.getOwnerAliases().contains("user@example.com"), "owner alias");

    List folders = workspace.getWorkingFoldersCached();
    assertEquals(3, folders.size(), "working folder count");
    WorkingFolderInfo legacyLocalOnly = (WorkingFolderInfo)folders.get(0);
    assertEquals("/Users/test/legacy-local-only", legacyLocalOnly.getLocalPath().getPath(), "legacy local-only path");
    assertEquals("", legacyLocalOnly.getServerPath(), "legacy local-only server path remains unknown");

    WorkingFolderInfo active = (WorkingFolderInfo)folders.get(1);
    assertEquals("/Users/test/project", active.getLocalPath().getPath(), "active local path");
    assertEquals("$/Project", active.getServerPath(), "active server path");
    assertEquals(WorkingFolderInfo.Status.Active, active.getStatus(), "active mapping status");

    WorkingFolderInfo cloaked = (WorkingFolderInfo)folders.get(2);
    assertEquals("/Users/test/project/cloaked", cloaked.getLocalPath().getPath(), "cloaked local path");
    assertEquals("$/Project/Cloaked", cloaked.getServerPath(), "cloaked server path");
    assertEquals(WorkingFolderInfo.Status.Cloaked, cloaked.getStatus(), "cloaked mapping status");
  }

  private static void assertSourceOwnedCachePathAvoidsRemovedSdk() throws IOException {
    String sdkManager = read("src/main/java/org/jetbrains/tfsIntegration/core/TfsSdkManager.java");
    String workstation = read("src/main/java/org/jetbrains/tfsIntegration/core/tfs/Workstation.java");
    String cacheReader = read("src/main/java/org/jetbrains/tfsIntegration/core/tfs/WorkstationCacheReader.java");

    assertContains(sdkManager, "TEE_PROFILE_DIRECTORY", "cache path should honor deprecated TEE profile override");
    assertContains(sdkManager, "VersionControl.config", "cache path should point to deprecated cache file name");
    assertContains(workstation, "createSecureSaxParserFactory", "workspace cache reader should use hardened XML parser");
    assertContains(workstation, "Files.createDirectories", "cache update should create only the local cache directory");
    assertContains(workstation, "addWorkingFolders", "cache update should persist source-owned server/local mapping tuples when known");
    assertContains(cacheReader, "\"WorkingFolders\"", "cache reader should understand server/local working-folder tuples");
    assertContains(cacheReader, "\"Map\"", "cache reader should understand deprecated working-folder map elements");

    assertNotContains(sdkManager, "UnsupportedOperationException", "cache path must not be disabled");
    assertNotContains(sdkManager, "DefaultPersistenceStoreProvider", "cache path must not use removed Microsoft SDK persistence provider");
    assertNotContains(sdkManager, "com.microsoft.tfs.core", "cache path must not import removed Microsoft SDK classes");
    assertNotContains(cacheReader, "DefaultPersistenceStoreProvider", "cache reader must not use removed Microsoft SDK persistence provider");
    assertNotContains(cacheReader, "Workstation.getInstance()", "cache reader must not initialize workstation while parsing");
    assertNotContains(workstation, "Legacy TFS SDK workspace cache is not available", "workstation should no longer expose disabled SDK cache message");
    assertNotContains(workstation, "tf.exe", "workstation cache must not use tf.exe");
  }

  private static void assertVcsRefreshDiscoveryUsesCachedCancelableMappings() throws IOException {
    String vcs = read("src/main/java/org/jetbrains/tfsIntegration/core/TFSVcs.java");
    String changeProvider = read("src/main/java/org/jetbrains/tfsIntegration/core/TFSChangeProvider.java");
    String committedChangesProvider = read("src/main/java/org/jetbrains/tfsIntegration/core/TFSCommittedChangesProvider.java");
    String workstationHelper = read("src/main/java/org/jetbrains/tfsIntegration/core/tfs/WorkstationHelper.java");
    String workspaceInfo = read("src/main/java/org/jetbrains/tfsIntegration/core/tfs/WorkspaceInfo.java");
    String statusProvider = read("src/main/java/org/jetbrains/tfsIntegration/core/tfs/StatusProvider.java");

    assertContains(vcs, "ProgressManager.checkCanceled();", "root checker should honor IDE cancellation");
    assertContains(vcs, "findWorkspacesCached", "root checker should stay cached-only");
    assertContains(changeProvider, "processByCachedWorkspaces(roots, recursive",
        "VCS refresh discovery should not call live workspace lookup");
    assertContains(changeProvider, "removeFileRootsCoveredByRecursiveRoots",
        "VCS refresh should not process exact dirty files twice when a recursive dirty root covers them");
    assertNotContains(changeProvider, "processByWorkspaces(roots, true",
        "VCS refresh discovery must avoid live workspace lookup before status scan");
    assertContains(changeProvider, "TFSProgressUtil.checkCanceled(progress)",
        "VCS refresh should re-check cancellation while discovering roots");
    assertContains(committedChangesProvider, "processByCachedWorkspaces(Collections.singletonList(root), true",
        "Repository location discovery should not call live workspace lookup");
    assertNotContains(committedChangesProvider, "processByWorkspaces(Collections.singletonList(root), true",
        "Repository location discovery must avoid live workspace lookup under IntelliJ Discovering location progress");
    assertContains(committedChangesProvider, "throw var5;",
        "Repository location discovery should rethrow ProcessCanceledException as control flow");
    assertContains(workstationHelper, "processByCachedWorkspaces",
        "helper should expose cached-only grouping for refresh/discovery");
    assertContains(workstationHelper, "findWorkspacesCached(localPath, recursive)",
        "cached helper should use cached workspace lookup only");
    assertContains(workstationHelper, "findServerPathsByLocalPathCached",
        "cached helper should derive server paths from cached mapping tuples only");
    assertContains(workstationHelper, "ProgressManager.checkCanceled()",
        "workspace grouping helper should honor IDE cancellation");
    assertContains(workspaceInfo, "findServerPathsByLocalPathCached",
        "workspace should expose cached server-path derivation for refresh");
    assertContains(workspaceInfo, "findLocalPathByServerPathCached",
        "workspace should expose cached local-path derivation for refresh");
    assertContains(statusProvider, "TFSProgressUtil.checkCanceled(progress);",
        "status provider should honor cancellation during status refresh");
    assertContains(statusProvider, "addExistingFilesRecursivelyMaybeParallel(localItems, rootFile, progress, tfIgnore, project)",
        "recursive VFS traversal should receive the refresh progress indicator, .tfignore context, and project ignored-file context");
    assertContains(statusProvider, "tryVisitByVerifiedLocalState",
        "recursive refresh should have a baseline-guarded local-state path before remote status");
    assertContains(statusProvider, "localStateSnapshot.hasUpdateBaselineForAllRoots",
        "local-state recursive refresh should require persisted complete update baselines before skipping remote status");
    assertContains(statusProvider, "VersionControlServer.ExtendedItemsAndPendingChanges",
        "status provider should check cancellation immediately before REST status query");
  }

  private static String read(String path) throws IOException {
    return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
  }

  private static void assertContains(String text, String expected, String label) {
    if (text == null || !text.contains(expected)) {
      throw new AssertionError(label + " missing expected token: " + expected);
    }
  }

  private static void assertNotContains(String text, String forbidden, String label) {
    if (text != null && text.contains(forbidden)) {
      throw new AssertionError(label + " contains forbidden token: " + forbidden);
    }
  }

  private static void assertEquals(Object expected, Object actual, String label) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      throw new AssertionError(label + " expected <" + expected + "> but was <" + actual + ">");
    }
  }

  private static void assertTrue(boolean condition, String label) {
    if (!condition) {
      throw new AssertionError(label);
    }
  }
}
