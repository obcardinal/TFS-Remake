package org.jetbrains.tfsIntegration.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class TFSHistoryProviderExplicitMappingTestRunner {
  private TFSHistoryProviderExplicitMappingTestRunner() {
  }

  public static void main(String[] args) {
    String historyProvider = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSHistoryProvider.java");
    String modernServer = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/ModernTfvcVersionControlServer.java");

    assertContains(historyProvider,
        "RestTfvcExplicitWorkspaceMappingProvider.findAnnotationMapping(this.myProject, filePath, false)",
        "Show History should try explicit project-local mappings before old workspace/item lookup");
    assertOrder(historyProvider,
        "createExplicitMappingSessionFor(filePath, started)",
        "TfsUtil.getWorkspaceAndExtendedItem(filePath",
        "explicit mapping Show History path should run before TfsUtil can enter old workspace lookup");
    assertContains(historyProvider, "canUseModernRest(workspace, serverPath)",
        "explicit mapping Show History should refuse REST-unavailable mappings before legacy fallback");
    assertContains(historyProvider,
        "workspace.getServer().getVCS().queryItem(workspace.getName(), workspace.getOwnerName(), serverPath",
        "explicit mapping Show History should query REST item metadata by TFVC server path, not local path");
    assertContains(historyProvider,
        "getRevisions(this.myProject, explicitMapping.getLocalPath(), serverPath",
        "explicit mapping Show History should keep the local path for revision content lookup");
    assertContains(historyProvider, "explicitMapping=true",
        "explicit mapping Show History should identify the fallback in diagnostics");
    assertContains(historyProvider, "VersionControlPath.toTfsRepresentation(localPath)",
        "explicit mapping Show History should build a local ExtendedItem without inventing server paths");
    assertContains(historyProvider, "createEmptySession()",
        "Show History should return a finished empty session for empty/missing history instead of leaving UI loading");
    assertContains(historyProvider, "effectiveHistoryMaxCount(isDirectory, requestedMaxCount)",
        "Show History should cap file and directory history requests instead of using an unbounded server query");
    assertContains(historyProvider, "MAX_DIRECTORY_HISTORY_QUERY_LIMIT = 250",
        "directory Show History should have a stricter plugin-side query cap");
    assertContains(historyProvider, "MAX_FILE_HISTORY_QUERY_LIMIT = 1000",
        "file Show History should have a bounded plugin-side query cap");
    assertContains(historyProvider, "DEFAULT_HISTORY_QUERY_LIMIT = 100",
        "disabled IntelliJ history limit should fall back to a safe plugin default");
    assertContains(historyProvider, "partner.reportException(e)",
        "appendable Show History should report failures to IntelliJ instead of leaving the partner loading");
    assertContains(historyProvider, "partner.finished()",
        "appendable Show History should always finish the partner");
    assertContains(modernServer, "ProgressManager.checkCanceled()",
        "REST Show History pagination should honor IntelliJ cancellation while loading large history");
    assertContains(modernServer, "while (remaining > 0) {\n        ProgressManager.checkCanceled();",
        "REST Show History should check cancellation inside the pagination loop");
    assertContains(modernServer, "CHANGESET_CHANGE_LIMIT = 1000",
        "REST changeset details should cap selected-row changed-item paging");
    assertContains(modernServer, "TFVC REST queryChangeset changes truncated",
        "REST changeset details should log when changed-item paging is truncated");

    System.out.println("All TFS history provider explicit mapping tests passed");
  }

  private static void assertContains(String source, String needle, String message) {
    if (!source.contains(needle)) {
      throw new AssertionError(message + ": missing `" + needle + "`");
    }
  }

  private static void assertOrder(String source, String first, String second, String message) {
    int firstIndex = source.indexOf(first);
    int secondIndex = source.indexOf(second);
    if (firstIndex < 0 || secondIndex < 0 || firstIndex >= secondIndex) {
      throw new AssertionError(message + ": expected `" + first + "` before `" + second + "`");
    }
  }

  private static String source(String relativePath) {
    try {
      return new String(Files.readAllBytes(Paths.get(relativePath)), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new AssertionError("Cannot read " + relativePath, e);
    }
  }
}
