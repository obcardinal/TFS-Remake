package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.LocalFilePath;
import com.intellij.openapi.util.Ref;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.jetbrains.tfsIntegration.core.RestTfvcWorkspaceMapping;

public final class RestTfvcExplicitWorkspaceMappingStatusTestRunner {
  private RestTfvcExplicitWorkspaceMappingStatusTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    assertKnownMappingBuildsWorkspaceStatusInput();
    assertSingleFileExplicitMappingBuildsAnnotationContext();
    assertServerPathExplicitMappingBuildsRepositoryDetailsContext();
    assertUnmappedSiblingOutsideExplicitMappingStaysOrphaned();
    assertMixedDirtyScopeProcessesMappedChildOnly();
    assertLongestPrefixMappingWins();
    assertRecursiveParentUsesChildMappings();
    assertAmbiguousMappingIsRejected();
    assertInactiveMappingIsRejected();
    assertWorkspaceNameIsRequiredForStatus();
    assertSourceWiringUsesExplicitMappingFallback();
    assertSelectedRuntimePathsUseExplicitMappingFallback();
    assertStatusProviderUsesExplicitServerPaths();
    System.out.println("All explicit REST TFVC workspace mapping status tests passed");
  }

  private static void assertSingleFileExplicitMappingBuildsAnnotationContext() throws Exception {
    List<RestTfvcWorkspaceMapping> mappings = Collections.singletonList(
        mapping("https://dev.azure.example.invalid/", "EXAMPLE-WS-90b6",
            "$/ExampleProject/Main", "C:/Example/Workspace/modules/configuration", true));
    RestTfvcExplicitWorkspaceMappingProvider.ExplicitMapping result =
        RestTfvcExplicitWorkspaceMappingProvider.findAnnotationMapping(
            mappings,
            file("C:/Example/Workspace/modules/configuration/gsrc/com/example/configuration/common/RegistrationHelper.gs", false),
            false,
            fixedOwner(null));
    assertNotNull(result, "single-file explicit mapping context");
    assertEquals("EXAMPLE-WS-90b6", result.getWorkspace().getName(), "annotation workspace name");
    assertEquals("explicit-rest-mapping", result.getWorkspace().getOwnerName(), "annotation fallback workspace owner");
    assertEquals("C:/Example/Workspace/modules/configuration/gsrc/com/example/configuration/common/RegistrationHelper.gs",
        result.getLocalPath().getPath(), "annotation local path");
    assertEquals("$/ExampleProject/Main/gsrc/com/example/configuration/common/RegistrationHelper.gs",
        result.getServerPath(), "annotation server path");

    RestTfvcExplicitWorkspaceMappingProvider.ExplicitMapping preferredOwnerResult =
        RestTfvcExplicitWorkspaceMappingProvider.findAnnotationMapping(
            mappings,
            file("C:/Example/Workspace/modules/configuration/gsrc/com/example/configuration/common/RegistrationHelper.gs", false),
            false,
            fixedOwner("DOMAIN\\user"));
    assertNotNull(preferredOwnerResult, "single-file explicit mapping context with known owner");
    assertEquals("DOMAIN\\user", preferredOwnerResult.getWorkspace().getOwnerName(),
        "annotation should keep known workspace owner when one is available");
  }

  private static void assertKnownMappingBuildsWorkspaceStatusInput() throws Exception {
    final Ref<WorkspaceInfo> workspaceRef = Ref.create();
    final Ref<List<ItemPath>> pathsRef = Ref.create();
    List<FilePath> orphans = RestTfvcExplicitWorkspaceMappingProvider.processMappings(
        Collections.singletonList(mapping("https://dev.azure.example.invalid/", "EXAMPLE-WS-62fe",
            "$/ExampleProject/Main/configuration", "C:/Example/Project/modules/configuration", true)),
        Collections.singletonList(file("C:/Example/Project/modules/configuration/config/web/foo.xml", false)),
        true,
        fixedOwner("DOMAIN\\user"),
        new WorkstationHelper.VoidProcessDelegate() {
          public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) {
            workspaceRef.set(workspace);
            pathsRef.set(paths);
          }
        });
    assertEquals(0, orphans.size(), "known mapping orphan count");
    assertEquals("EXAMPLE-WS-62fe", workspaceRef.get().getName(), "workspace name");
    assertEquals("DOMAIN\\user", workspaceRef.get().getOwnerName(), "workspace owner");
    assertEquals("$/ExampleProject/Main/configuration/config/web/foo.xml",
        pathsRef.get().get(0).getServerPath(), "combined server path");
  }

  private static void assertServerPathExplicitMappingBuildsRepositoryDetailsContext() {
    List<RestTfvcWorkspaceMapping> mappings = Collections.singletonList(
        mapping("https://dev.azure.example.invalid/", "EXAMPLE-WS-90b6",
            "$/ExampleProject/Main", "C:/Example/Workspace/modules/configuration", true));

    RestTfvcExplicitWorkspaceMappingProvider.ExplicitMapping result =
        RestTfvcExplicitWorkspaceMappingProvider.findMappingByServerPath(
            mappings,
            java.net.URI.create("https://dev.azure.example.invalid/"),
            "EXAMPLE-WS-90b6",
            "DOMAIN\\user",
            "$/ExampleProject/Main/gsrc/com/example/configuration/common/RegistrationHelper.gs",
            fixedOwner(null));

    assertNotNull(result, "server-path explicit mapping context");
    assertEquals("EXAMPLE-WS-90b6", result.getWorkspace().getName(), "server-path workspace name");
    assertEquals("DOMAIN\\user", result.getWorkspace().getOwnerName(), "server-path workspace owner");
    assertEquals("C:/Example/Workspace/modules/configuration/gsrc/com/example/configuration/common/RegistrationHelper.gs",
        result.getLocalPath().getPath(), "server-path local path");
    assertEquals("$/ExampleProject/Main/gsrc/com/example/configuration/common/RegistrationHelper.gs",
        result.getServerPath(), "server-path retained server path");
    assertEquals(1, result.getWorkspace().getWorkingFoldersCached().size(),
        "server-path explicit workspace should carry source-owned working folder metadata");
  }

  private static void assertUnmappedSiblingOutsideExplicitMappingStaysOrphaned() throws Exception {
    List<RestTfvcWorkspaceMapping> mappings = Collections.singletonList(
        mapping("https://dev.azure.example.invalid/", "EXAMPLE-WS-90b6",
            "$/ExampleProject/Main", "C:/Example/Workspace/modules/configuration", true));
    FilePath outside = file("C:/Example/Workspace/.idea/workspace.xml", false);
    List<FilePath> orphans = RestTfvcExplicitWorkspaceMappingProvider.processMappings(
        mappings,
        Collections.singletonList(outside),
        true,
        fixedOwner("DOMAIN\\user"),
        emptyDelegate());
    assertEquals(1, orphans.size(), "unmapped IDE file should stay outside explicit TFVC mapping");
    assertFalse(RestTfvcExplicitWorkspaceMappingProvider.intersectsActiveConfiguredMapping(mappings, outside, true),
        "unmapped IDE file should not intersect the active explicit mapping");
  }

  private static void assertMixedDirtyScopeProcessesMappedChildOnly() throws Exception {
    final Ref<List<ItemPath>> pathsRef = Ref.create();
    List<RestTfvcWorkspaceMapping> mappings = Collections.singletonList(
        mapping("https://dev.azure.example.invalid/", "EXAMPLE-WS-90b6",
            "$/ExampleProject/Main", "C:/Example/Workspace/modules/configuration", true));
    List<FilePath> orphans = RestTfvcExplicitWorkspaceMappingProvider.processMappings(
        mappings,
        Arrays.asList(
            file("C:/Example/Workspace/modules/configuration/gsrc/A.gs", false),
            file("C:/Example/Workspace/.idea/workspace.xml", false)),
        true,
        fixedOwner("owner"),
        new WorkstationHelper.VoidProcessDelegate() {
          public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) {
            pathsRef.set(paths);
          }
        });
    assertEquals(1, orphans.size(), "mixed dirty scope orphan count");
    assertEquals("C:/Example/Workspace/.idea/workspace.xml", orphans.get(0).getPath(),
        "mixed dirty scope should leave only .idea outside explicit mapping orphaned");
    assertNotNull(pathsRef.get(), "mixed dirty scope should execute delegate for mapped child");
    assertEquals(1, pathsRef.get().size(), "mixed dirty scope mapped child count");
    assertEquals("C:/Example/Workspace/modules/configuration/gsrc/A.gs", pathsRef.get().get(0).getLocalPath().getPath(),
        "mixed dirty scope should process mapped child file");
    assertEquals("$/ExampleProject/Main/gsrc/A.gs", pathsRef.get().get(0).getServerPath(),
        "mixed dirty scope should keep mapped child server path");
    assertTrue(RestTfvcExplicitWorkspaceMappingProvider.intersectsActiveConfiguredMapping(
            mappings, file("C:/Example/Workspace/modules/configuration/gsrc/A.gs", false), true),
        "mapped child should intersect active explicit mapping");
    assertFalse(RestTfvcExplicitWorkspaceMappingProvider.intersectsActiveConfiguredMapping(
            mappings, file("C:/Example/Workspace/.idea/workspace.xml", false), true),
        "unmapped .idea sibling should stay outside active explicit mapping");
  }

  private static void assertLongestPrefixMappingWins() throws Exception {
    final Ref<List<ItemPath>> pathsRef = Ref.create();
    RestTfvcExplicitWorkspaceMappingProvider.processMappings(
        Arrays.asList(
            mapping("https://dev.azure.example.invalid/", "ws", "$/Project", "C:/Project", true),
            mapping("https://dev.azure.example.invalid/", "ws", "$/Project/Child", "C:/Project/Child", true)),
        Collections.singletonList(file("C:/Project/Child/file.txt", false)),
        false,
        fixedOwner("owner"),
        new WorkstationHelper.VoidProcessDelegate() {
          public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) {
            pathsRef.set(paths);
          }
        });
    assertEquals("$/Project/Child/file.txt", pathsRef.get().get(0).getServerPath(), "longest prefix server path");
  }

  private static void assertRecursiveParentUsesChildMappings() throws Exception {
    final Ref<List<ItemPath>> pathsRef = Ref.create();
    List<FilePath> orphans = RestTfvcExplicitWorkspaceMappingProvider.processMappings(
        Collections.singletonList(mapping("https://dev.azure.example.invalid/", "ws",
            "$/ExampleProject/Main/configuration", "C:/Example/Project/modules/configuration", true)),
        Collections.singletonList(file("C:/Example/Project", true)),
        true,
        fixedOwner("owner"),
        new WorkstationHelper.VoidProcessDelegate() {
          public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) {
            pathsRef.set(paths);
          }
        });
    assertEquals(0, orphans.size(), "recursive parent orphan count");
    assertEquals("C:/Example/Project/modules/configuration", pathsRef.get().get(0).getLocalPath().getPath(),
        "recursive parent local child path");
    assertEquals("$/ExampleProject/Main/configuration", pathsRef.get().get(0).getServerPath(),
        "recursive parent server child path");
  }

  private static void assertAmbiguousMappingIsRejected() throws Exception {
    List<RestTfvcWorkspaceMapping> mappings = Arrays.asList(
        mapping("https://dev.azure.example.invalid/", "ws-a", "$/Project/A", "C:/Project", true),
        mapping("https://dev.azure.example.invalid/", "ws-b", "$/Project/B", "C:/Project", true));
    List<FilePath> orphans = RestTfvcExplicitWorkspaceMappingProvider.processMappings(
        mappings,
        Collections.singletonList(file("C:/Project/file.txt", false)),
        false,
        fixedOwner("owner"),
        emptyDelegate());
    assertEquals(1, orphans.size(), "ambiguous mapping should be orphaned");
    assertTrue(RestTfvcExplicitWorkspaceMappingProvider.intersectsActiveConfiguredMapping(
            mappings, file("C:/Project/file.txt", false), false),
        "ambiguous active mappings still intersect the path and must not be treated as outside");
  }

  private static void assertInactiveMappingIsRejected() throws Exception {
    List<FilePath> orphans = RestTfvcExplicitWorkspaceMappingProvider.processMappings(
        Collections.singletonList(mapping("https://dev.azure.example.invalid/", "ws", "$/Project", "C:/Project", false)),
        Collections.singletonList(file("C:/Project/file.txt", false)),
        false,
        fixedOwner("owner"),
        emptyDelegate());
    assertEquals(1, orphans.size(), "inactive mapping should be orphaned");
  }

  private static void assertWorkspaceNameIsRequiredForStatus() throws Exception {
    RestTfvcWorkspaceMapping blankWorkspaceMapping =
        mapping("https://dev.azure.example.invalid/", "", "$/Project", "C:/Project", true);
    List<FilePath> orphans = RestTfvcExplicitWorkspaceMappingProvider.processMappings(
        Collections.singletonList(blankWorkspaceMapping),
        Collections.singletonList(file("C:/Project/file.txt", false)),
        false,
        fixedOwner("owner"),
        emptyDelegate());
    assertEquals(1, orphans.size(), "blank workspace name should be orphaned for status");
    assertNull(RestTfvcExplicitWorkspaceMappingProvider.findAnnotationMapping(
            Collections.singletonList(blankWorkspaceMapping),
            file("C:/Project/file.txt", false),
            false,
            fixedOwner(null)),
        "blank workspace name should be rejected for annotation mapping");
  }

  private static void assertSourceWiringUsesExplicitMappingFallback() throws Exception {
    String changeProvider = read("src/main/java/org/jetbrains/tfsIntegration/core/TFSChangeProvider.java");
    String committedProvider = read("src/main/java/org/jetbrains/tfsIntegration/core/TFSCommittedChangesProvider.java");
    String vcs = read("src/main/java/org/jetbrains/tfsIntegration/core/TFSVcs.java");
    String helper = read("src/main/java/org/jetbrains/tfsIntegration/core/tfs/WorkstationHelper.java");
    String provider = read("src/main/java/org/jetbrains/tfsIntegration/core/tfs/RestTfvcExplicitWorkspaceMappingProvider.java");
    assertContains(changeProvider, "processDirtyRoots(fileRoots, false",
        "change provider should process exact dirty files as non-recursive roots");
    assertContains(changeProvider, "processDirtyRoots(recursiveRoots, true",
        "change provider should keep recursive directory roots recursive");
    assertContains(changeProvider, "removeFileRootsCoveredByRecursiveRoots(fileRoots, recursiveRoots)",
        "change provider should still trim exact roots before recursive fallback bookkeeping");
    assertBefore(changeProvider,
        "processDirtyRoots(fileRoots, false",
        "removeFileRootsCoveredByRecursiveRoots(fileRoots, recursiveRoots)",
        "exact dirty files should be processed before recursive-root trimming can hide Apply Patch edits");
    assertContains(changeProvider, "processByCachedWorkspaces(roots, recursive, TFSChangeProvider.this.myProject",
        "change provider should pass project for explicit mapping fallback");
    assertContains(changeProvider, "final List<FilePath> orphanPaths = new ArrayList<FilePath>()",
        "change provider should classify returned orphan paths instead of silently ignoring mixed dirty scopes");
    assertContains(changeProvider, "shouldIgnoreUnmappedRootsOutsideExplicitMappings",
        "change provider should ignore dirty files outside explicit mappings instead of failing refresh");
    assertContains(changeProvider, "createMappingNotFoundMessage(orphanPaths)",
        "change provider should report unsafe returned orphans with explicit mapping guidance");
    assertBefore(changeProvider,
        "shouldIgnoreUnmappedRootsOutsideExplicitMappings(orphanPaths)",
        "createMappingNotFoundMessage(orphanPaths)",
        "change provider should ignore outside-explicit-mapping orphans before throwing mapping-not-found");
    assertContains(changeProvider, "RestTfvcExplicitWorkspaceMappingProvider.hasAnyConfiguredMapping",
        "change provider should only ignore out-of-mapping files when explicit mappings exist");
    assertContains(changeProvider, "RestTfvcExplicitWorkspaceMappingProvider.intersectsActiveConfiguredMapping(this.myProject, root, true)",
        "change provider should not ignore roots that intersect an active explicit mapping");
    assertContains(committedProvider, "processByCachedWorkspaces(Collections.singletonList(root), true, this.myProject",
        "Repository location discovery should pass project for explicit mapping fallback");
    assertContains(helper, "processByWorkspacesWithExplicitMappings",
        "helper should expose an explicit-mapping-aware grouping path for source-owned local workspace actions");
    assertContains(helper, "List<RestTfvcWorkspaceMapping> mappings = RestTfvcExplicitWorkspaceMappingProvider.loadProjectMappings(project)",
        "explicit-mapping-aware grouping should load configured project mappings once before stale cached aliases");
    assertContains(helper, "RestTfvcExplicitWorkspaceMappingProvider.intersectsActiveConfiguredMapping(mappings, localPath, recursive)",
        "explicit-mapping-aware grouping should reuse the mapping snapshot during classification");
    assertBefore(helper,
        "RestTfvcExplicitWorkspaceMappingProvider.processMappings",
        "processByCachedWorkspaces(cachedPaths, recursive, delegate)",
        "explicit mappings should be processed before old cached workspace aliases");
    assertContains(vcs, "RestTfvcExplicitWorkspaceMappingProvider.hasConfiguredMapping",
        "TFS root checker should recognize explicit mappings");
    assertContains(helper, "RestTfvcExplicitWorkspaceMappingProvider.processMappings",
        "workspace helper should use explicit mapping fallback for orphan cached roots");
    assertContains(provider, "RestTfvcWorkspaceMappingStore.load",
        "explicit status mapping provider should read only project mapping store");
    assertContains(provider, "intersectsActiveConfiguredMapping",
        "explicit status mapping provider should expose raw active mapping intersection checks");
    assertNotContains(provider, "Workstation.getInstance().findWorkspaces",
        "explicit status mapping provider must not use old workspace discovery");
    assertNotContains(provider, "TfsServerConnectionHelper",
        "explicit status mapping provider must not use legacy auth/discovery helper");
    assertNotContains(provider, "tf.exe", "explicit status mapping provider must not use tf.exe");
  }

  private static void assertSelectedRuntimePathsUseExplicitMappingFallback() throws Exception {
    String checkinParameters = read("src/main/java/org/jetbrains/tfsIntegration/checkin/CheckinParameters.java");
    String rollbackEnvironment = read("src/main/java/org/jetbrains/tfsIntegration/core/TFSRollbackEnvironment.java");
    String tfsUtil = read("src/main/java/org/jetbrains/tfsIntegration/core/tfs/TfsUtil.java");
    String contentRevision = read("src/main/java/org/jetbrains/tfsIntegration/core/revision/TFSContentRevision.java");
    String diffProvider = read("src/main/java/org/jetbrains/tfsIntegration/core/TFSDiffProvider.java");
    String modernServer = read("src/main/java/org/jetbrains/tfsIntegration/core/tfs/ModernTfvcVersionControlServer.java");
    String updateEnvironment = read("src/main/java/org/jetbrains/tfsIntegration/core/TFSUpdateEnvironment.java");
    String editProvider = read("src/main/java/org/jetbrains/tfsIntegration/core/TFSEditFileProvider.java");
    String lockAction = read("src/main/java/org/jetbrains/tfsIntegration/actions/LockAction.java");

    assertContains(checkinParameters, "processByWorkspacesWithExplicitMappings(filePaths, false",
        "check-in parameters should derive server/team-project context from explicit mappings on clean machines");
    assertContains(rollbackEnvironment, "processByWorkspacesWithExplicitMappings(missingFiles, false",
        "true missing-file rollback should use explicit mappings when old cache is absent");
    assertContains(rollbackEnvironment, "processByWorkspacesWithExplicitMappings(TfsFileUtil.getFilePaths((Collection)files), false",
        "modified-without-checkout rollback should use explicit mappings when old cache is absent");
    assertContains(rollbackEnvironment, "processByWorkspacesWithExplicitMappings(localPaths, false",
        "Local Changes rollback should remove source-owned markers through explicit mappings on clean machines");
    assertContains(tfsUtil, "RestTfvcExplicitWorkspaceMappingProvider.findMapping((Project)projectOrComponent, localPath, false)",
        "TfsUtil should fall back to explicit mappings for selected content/diff helpers");
    assertContains(contentRevision, "RestTfvcExplicitWorkspaceMappingProvider.findMapping(project, localPath, false)",
        "content revision should not require old cache when an explicit mapping is present");
    assertContains(diffProvider, "RestTfvcExplicitWorkspaceMappingProvider.findMapping(this.myProject, localPath, false)",
        "diff provider should not require old cache for latest revision lookup when an explicit mapping is present");
    assertContains(diffProvider, "TFSContentRevision.create(this.myProject, workspace, path, serverPath",
        "diff provider should preserve selected local path and explicit server path for content revisions");
    assertContains(diffProvider, "serverPath(item)",
        "diff provider should prefer TFVC server paths from REST/extended item metadata before item-id-only fallback");
    assertContains(diffProvider, "expectedChangeset > 0\n              ? RestTfvcVerifiedLocalVersionStore.find",
        "diff provider should keep historical dirty-file marker lookup for explicit base revisions");
    assertContains(diffProvider, ": RestTfvcVerifiedLocalVersionStore.findValid",
        "diff provider current-revision lookup should not trust stale verified markers after check-in");
    assertContains(contentRevision, "findLocalPathByServerPathCached(item.getItem()",
        "item-id-only content revision should try cached explicit mappings before loading workspace from server");
    assertContains(modernServer, "RestTfvcExplicitWorkspaceMappingProvider.findMapping((Project) projectOrComponent, localPath, false)",
        "modern server local-path resolution should fall back to explicit mappings");
    assertContains(modernServer, "isSameWorkspace(workspaceName, ownerName, explicitMapping.getWorkspace())",
        "modern server explicit fallback should stay workspace/server scoped");
    assertContains(modernServer, "TFVC REST local-path workspace lookup failed; trying explicit mappings",
        "modern server should catch unavailable old workspace lookup before explicit fallback");
    assertContains(modernServer, "TFVC REST local-path workspace lookup failed with TFS error; trying explicit mappings",
        "modern server should catch old workspace TFS lookup failures before explicit fallback");
    assertContains(modernServer, "findServerPathsByLocalPathCached(localPath, false)",
        "modern server should resolve explicit/cached mapping server paths without loading workspace from server");
    assertContains(modernServer, "legacyExtendedItemsOrEmpty",
        "modern server should treat legacy local-state metadata merge as optional after REST metadata loads");
    assertContains(modernServer, "continuing with REST metadata only",
        "modern server should keep REST metadata when legacy local-state merge is unavailable");
    assertContains(tfsUtil, "workspaceLookupException",
        "selected content/diff helpers should try explicit mappings before rethrowing old lookup failures");
    assertContains(contentRevision, "workspaceLookupException",
        "content revision should try explicit mappings before rethrowing old lookup failures");

    assertContains(updateEnvironment, "WorkstationHelper.processByWorkspacesWithExplicitMappings(Arrays.asList(contentRoots)",
        "broad Update Project should use explicit/cached mappings before any legacy workspace discovery");
    assertContains(updateEnvironment, "RestTfvcLocalWorkspaceUpdateService.tryUpdateLatest",
        "broad Update Project should try the source-owned REST latest update path before SOAP get");
    assertContains(editProvider, "processByWorkspacesWithExplicitMappings(TfsFileUtil.getFilePaths(files)",
        "checkout/edit should use explicit local mappings on clean machines");
    assertContains(editProvider, "workspace.isLocal()",
        "checkout/edit should detect source-owned local workspaces before legacy server mutation");
    assertContains(editProvider, "makeLocalWorkspaceFilesWritable(paths, refreshPaths, errors)",
        "checkout/edit should make local workspace files writable without server pending edit");
    assertContains(editProvider, "TfsPostUpdateRefresh.refreshLocalChangeFiles",
        "checkout/edit should refresh exact local files immediately after changing read-only status");
    assertNotContains(editProvider, "TfsPostUpdateRefresh.scheduleLocalChangeFiles(this.myProject, refreshPaths)",
        "checkout/edit should not delay exact local file refresh after changing read-only status");
    assertBefore(editProvider,
        "workspace.isLocal()",
        "workspace.getServer().getVCS().checkoutForEdit",
        "local workspace edit guard should run before the SOAP-backed checkoutForEdit fallback");
    assertContains(lockAction, "WorkstationHelper.processByWorkspaces(TfsFileUtil.getFilePaths(files)",
      "lock/unlock remains a legacy/deferred mutation path");
  }

  private static void assertStatusProviderUsesExplicitServerPaths() throws Exception {
    String statusProvider = read("src/main/java/org/jetbrains/tfsIntegration/core/tfs/StatusProvider.java");
    assertContains(statusProvider, "VersionControlServer.createItemSpec(statusQueryPath(root), recursionType)",
        "status provider should query by explicit server path instead of local path");
    assertContains(statusProvider, "isServerPath(serverPath) ? serverPath : VersionControlPath.toTfsRepresentation(root.getLocalPath())",
        "status provider should fall back to local TFVC representation only when no explicit server path is available");
    assertNotContains(statusProvider, "VersionControlServer.createItemSpec(root.getLocalPath(), recursionType)",
        "status provider must not drop explicit ItemPath server paths");
  }

  private static RestTfvcExplicitWorkspaceMappingProvider.WorkspaceOwnerResolver fixedOwner(final String owner) {
    return new RestTfvcExplicitWorkspaceMappingProvider.WorkspaceOwnerResolver() {
      public String ownerFor(RestTfvcWorkspaceMapping mapping) {
        return owner;
      }
    };
  }

  private static WorkstationHelper.VoidProcessDelegate emptyDelegate() {
    return new WorkstationHelper.VoidProcessDelegate() {
      public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) {
        throw new AssertionError("delegate must not run");
      }
    };
  }

  private static RestTfvcWorkspaceMapping mapping(String serverUri,
                                                 String workspaceName,
                                                 String serverPath,
                                                 String localPath,
                                                 boolean active) {
    return new RestTfvcWorkspaceMapping(serverUri, workspaceName, serverPath, localPath, active);
  }

  private static FilePath file(String path, boolean directory) {
    return new LocalFilePath(path, directory);
  }

  private static String read(String path) throws Exception {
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

  private static void assertFalse(boolean condition, String label) {
    if (condition) {
      throw new AssertionError(label);
    }
  }

  private static void assertNotNull(Object value, String label) {
    if (value == null) {
      throw new AssertionError(label + " should not be null");
    }
  }

  private static void assertBefore(String text, String earlier, String later, String label) {
    int earlierIndex = text == null ? -1 : text.indexOf(earlier);
    int laterIndex = text == null ? -1 : text.indexOf(later);
    if (earlierIndex < 0 || laterIndex < 0 || earlierIndex >= laterIndex) {
      throw new AssertionError(label + " expected order: " + earlier + " before " + later);
    }
  }

  private static void assertNull(Object value, String label) {
    if (value != null) {
      throw new AssertionError(label + " should be null but was <" + value + ">");
    }
  }
}
