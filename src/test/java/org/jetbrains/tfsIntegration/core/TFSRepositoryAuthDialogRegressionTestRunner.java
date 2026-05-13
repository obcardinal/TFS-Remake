package org.jetbrains.tfsIntegration.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class TFSRepositoryAuthDialogRegressionTestRunner {
  private TFSRepositoryAuthDialogRegressionTestRunner() {
  }

  public static void main(String[] args) throws IOException {
    String provider = read("src/main/java/org/jetbrains/tfsIntegration/core/TFSCommittedChangesProvider.java");
    String modernVcs = read("src/main/java/org/jetbrains/tfsIntegration/core/tfs/ModernTfvcVersionControlServer.java");
    String legacyMergeMethod = methodSource(modernVcs, "private Map legacyExtendedItemsOrEmpty(");

    assertContains(provider, "RestTfvcExplicitWorkspaceMappingProvider.intersectsActiveConfiguredMapping",
        "Repository location discovery should detect project-local explicit mappings before cached workspace aliases");
    assertContains(provider, "RestTfvcExplicitWorkspaceMappingProvider.processProjectMappings",
        "Repository location discovery should use explicit mappings directly when they cover the root");
    assertBefore(provider,
        "RestTfvcExplicitWorkspaceMappingProvider.intersectsActiveConfiguredMapping",
        "WorkstationHelper.processByCachedWorkspaces(Collections.singletonList(root), true, this.myProject",
        "Repository explicit mapping should win over old cached workspace aliases");
    assertContains(provider, "restHistoryCapablePaths(workspace",
        "Repository history should filter paths before old metadata/history calls");
    assertContains(provider, "isRestHistoryAvailable(workspace, extendedItem.getSitem())",
        "Repository history should re-check REST availability for the exact TFVC item path");
    assertContains(provider, "ModernTfvcVersionControlServer",
        "Repository history should require the source-owned modern REST VCS bridge");
    assertContains(provider, "canUseRestForPath(serverPath)",
        "Repository history should refuse before legacy auth/SOAP fallback when no REST client is available");
    assertBefore(provider,
        "List localPaths = restHistoryCapablePaths(workspace, (List)entry.getValue());",
        "Map extendedItems = workspace.getExtendedItems(localPaths",
        "Repository should not load metadata for no-REST cached workspace aliases");
    assertBefore(provider,
        "if (!isRestHistoryAvailable(workspace, extendedItem.getSitem()))",
        "workspace.getServer().getVCS().queryHistory",
        "Repository should not query history through a no-REST legacy fallback");
    assertNotContains(provider, "TfsLoginDialog",
        "Repository committed provider must not open the legacy login dialog");
    assertNotContains(provider, "TfsRequestManager",
        "Repository committed provider must not call the legacy request manager");
    assertNotContains(provider, "TfsServerConnectionHelper",
        "Repository committed provider must not trigger legacy server/auth discovery");

    assertContains(modernVcs, "WorkspaceInfo explicitWorkspace = explicitWorkspace(workspaceName, ownerName, localPath, projectOrComponent)",
        "Modern REST VCS should try explicit project mapping before live workspace lookup");
    assertBefore(modernVcs,
        "WorkspaceInfo explicitWorkspace = explicitWorkspace(workspaceName, ownerName, localPath, projectOrComponent)",
        "Workstation.getInstance().findWorkspaces(localPath, false, projectOrComponent)",
        "Modern REST VCS should not open old workspace/auth discovery before explicit mapping");
    assertContains(modernVcs, "canAttemptLegacyLocalStateMerge(workspaceName, ownerName, paths)",
        "Optional legacy local-state merge should be guarded before SOAP/request-manager entry");
    assertContains(modernVcs, "TfsRequestManager.shouldShowLoginDialog(serverUri)",
        "Optional legacy local-state merge should refuse when it would show login UI");
    assertContains(modernVcs, "findWorkspacesCached(localPath, false)",
        "Optional legacy local-state merge should use cached-only workspace lookup");
    assertBefore(legacyMergeMethod,
        "if (!canAttemptLegacyLocalStateMerge(workspaceName, ownerName, paths))",
        "return super.getExtendedItems(workspaceName, ownerName, paths",
        "Optional legacy metadata merge should not call legacy request path before no-prompt guard");

    System.out.println("All Repository auth-dialog regression tests passed");
  }

  private static String read(String path) throws IOException {
    return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
  }

  private static void assertContains(String text, String expected, String label) {
    if (!text.contains(expected)) {
      throw new AssertionError(label + " missing expected text: " + expected);
    }
  }

  private static void assertNotContains(String text, String forbidden, String label) {
    if (text.contains(forbidden)) {
      throw new AssertionError(label + " present: " + forbidden);
    }
  }

  private static void assertBefore(String text, String before, String after, String label) {
    int beforeIndex = text.indexOf(before);
    int afterIndex = text.indexOf(after);
    if (beforeIndex < 0 || afterIndex < 0 || beforeIndex >= afterIndex) {
      throw new AssertionError(label + ": before=<" + before + "> after=<" + after + ">");
    }
  }

  private static String methodSource(String source, String signature) {
    int start = source.indexOf(signature);
    if (start < 0) {
      throw new AssertionError("Missing method signature: " + signature);
    }
    int brace = source.indexOf('{', start);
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
    throw new AssertionError("Could not extract method: " + signature);
  }
}
