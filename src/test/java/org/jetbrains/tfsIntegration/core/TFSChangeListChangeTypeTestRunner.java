package org.jetbrains.tfsIntegration.core;

import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType_type0;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.jetbrains.tfsIntegration.core.tfs.ChangeTypeMask;

public final class TFSChangeListChangeTypeTestRunner {
  private TFSChangeListChangeTypeTestRunner() {
  }

  public static void main(String[] args) {
    assertRollbackOnlyDisplaysAsModified();
    assertEditAndMergeStillDisplayAsModified();
    assertStructuralTypesKeepExistingBranches();
    assertCachePreloadStackIsDetected();
    assertCachePreloadCanLazyReloadSelectedDetails();
    assertSelectedRepositoryDetailsUsePathAwareRestAndRetryableEmpty();
    assertSelectedDiffUsesLearnedItemIds();
    assertSelectedDiffUsesRetainedServerPaths();
    assertDiffDiagnosticsAreGatedAndRedacted();
    System.out.println("All TFSChangeList change type tests passed");
  }

  private static void assertRollbackOnlyDisplaysAsModified() {
    assertTrue(TFSChangeList.isModifiedCommittedChange(mask(ChangeType_type0.Rollback)),
        "rollback-only committed changes should render as modified instead of unknown");
  }

  private static void assertEditAndMergeStillDisplayAsModified() {
    assertTrue(TFSChangeList.isModifiedCommittedChange(mask(ChangeType_type0.Edit)),
        "edit committed changes should remain modified");
    assertTrue(TFSChangeList.isModifiedCommittedChange(mask(ChangeType_type0.Merge)),
        "merge committed changes should remain modified");
  }

  private static void assertStructuralTypesKeepExistingBranches() {
    assertFalse(TFSChangeList.isModifiedCommittedChange(mask(ChangeType_type0.Add)),
        "add committed changes should keep the existing add branch");
    assertFalse(TFSChangeList.isModifiedCommittedChange(mask(ChangeType_type0.Delete)),
        "delete committed changes should keep the existing delete branch");
    assertFalse(TFSChangeList.isModifiedCommittedChange(mask(ChangeType_type0.Rename)),
        "rename committed changes should keep the existing move branch");
  }

  private static void assertCachePreloadStackIsDetected() {
    StackTraceElement[] cachePreload = new StackTraceElement[]{
        new StackTraceElement("java.lang.Thread", "getStackTrace", "Thread.java", 1),
        new StackTraceElement(
            "com.intellij.openapi.vcs.changes.committed.CommittedChangesCache",
            "writeChangesInReadAction",
            "CommittedChangesCache.java",
            483),
        new StackTraceElement("org.jetbrains.tfsIntegration.core.TFSChangeList", "getChanges", "TFSChangeList.java", 118)
    };
    assertTrue(TFSChangeList.isCommittedChangesCachePreload(cachePreload),
        "IntelliJ committed-changes cache pre-warm should be detected");

    StackTraceElement[] userDetails = new StackTraceElement[]{
        new StackTraceElement(
            "com.intellij.openapi.vcs.changes.committed.ChangeListDetailsAction",
            "showDetailsPopup",
            "ChangeListDetailsAction.java",
            42),
        new StackTraceElement("org.jetbrains.tfsIntegration.core.TFSChangeList", "getChanges", "TFSChangeList.java", 118)
    };
    assertFalse(TFSChangeList.isCommittedChangesCachePreload(userDetails),
        "normal details expansion should still load changes on demand");
  }

  private static void assertCachePreloadCanLazyReloadSelectedDetails() {
    String changeList = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSChangeList.java");
    String provider = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSCommittedChangesProvider.java");
    String workstation = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/Workstation.java");

    assertContains(changeList, "myChangesSkippedForCachePreload = true",
        "cache prewarm should mark details as skipped instead of making an empty result authoritative");
    assertContains(changeList, "if (isCommittedChangesCachePreload())",
        "cache prewarm should be checked before selected details are hydrated");
    assertContains(changeList, "return Collections.emptyList();",
        "cache prewarm should never hand transient selected details back to the durable cache");
    assertOrder(changeList, "if (isCommittedChangesCachePreload())", "this.loadChanges()",
        "cache prewarm guard should dominate selected-row detail hydration");
    assertOrder(changeList, "if (isCommittedChangesCachePreload())", "this.createContentRevision",
        "cache prewarm guard should dominate content-revision creation");
    assertContains(changeList, "restoreWorkspaceFromCache",
        "selected cached rows should be able to restore workspace context lazily");
    assertContains(changeList, "findWorkspaceCached",
        "selected cached rows should use cached workspace metadata only");
    assertContains(changeList, "hasNoChangePathData",
        "selected details hydration should only run when no path maps are serialized");
    assertContains(changeList, "stream.writeBoolean(this.myChangesSkippedForCachePreload",
        "cache serialization should preserve skipped-details state");
    assertContains(changeList, "this.myChangesSkippedForCachePreload = stream.readBoolean()",
        "cache deserialization should restore skipped-details state");
    assertContains(changeList, "stream.writeUTF(this.myWorkspaceOwner",
        "cache serialization should retain workspace owner for safe workspace lookup");
    assertContains(changeList, "this.myWorkspaceOwner = stream.readUTF()",
        "cache deserialization should restore workspace owner");
    assertContains(changeList, "stream.writeUTF(this.myClientPath",
        "cache serialization should retain client/server path for REST details actions");
    assertContains(changeList, "this.myClientPath = stream.readUTF()",
        "cache deserialization should restore client/server path");
    assertContains(changeList, "myTransientSelectedDetailsLoaded",
        "selected-row details should be marked as transient");
    assertContains(changeList, "releaseTransientDetailsCache",
        "selected-row details should be explicitly releasable after unselect");
    assertContains(changeList, "this.myModifiedPaths.clear()",
        "transient selected details release should clear loaded modified paths");
    assertContains(changeList, "this.myCachedChanges = null",
        "transient selected details release should drop cached Change objects");
    assertContains(changeList, "writePathsInts(stream, Collections.emptyMap())",
        "transient selected details should not be serialized into durable committed-changes cache");
    assertContains(provider, "return 5;",
        "Repository cache format should invalidate rows serialized with empty details");
    assertContains(workstation, "findWorkspaceCached(@NotNull URI serverUri",
        "Workstation should expose a cached workspace lookup for selected-row details");
    assertNotContains(changeList, "stream.writeInt(this.myRevisionNumber);\n      stream.writeInt(this.myRevisionNumber);",
        "Repository cache serialization should not duplicate the changeset number");
  }

  private static void assertSelectedRepositoryDetailsUsePathAwareRestAndRetryableEmpty() {
    String changeList = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSChangeList.java");
    String modernServer = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/ModernTfvcVersionControlServer.java");
    String explicitProvider = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/RestTfvcExplicitWorkspaceMappingProvider.java");
    String getChanges = methodSource(changeList, "public Collection getChanges()");

    assertContains(changeList, "RestTfvcExplicitWorkspaceMappingProvider.findMappingByServerPath",
        "selected cached Repository rows should restore workspace context from explicit mappings");
    assertContains(explicitProvider, "findMappingByServerPath",
        "explicit mapping provider should support server-path based Repository detail restoration");
    assertContains(getChanges, "DetailLoadResult detailLoadResult",
        "selected Repository details should track whether hydration actually loaded");
    assertContains(getChanges, "detailLoadResult.changedCount > 0 && detailLoadResult.mappedCount == 0",
        "selected Repository details must not cache an authoritative empty result after failed path mapping");
    assertContains(getChanges, "TFVC Repository selected details retryable empty",
        "selected Repository retryable empty details should be diagnosable");
    assertContains(getChanges, "TFVC Repository selected details workspace missing",
        "selected Repository missing workspace should stay retryable");
    assertOrder(getChanges, "if (isCommittedChangesCachePreload())", "if (this.myCachedChanges == null)",
        "cache prewarm guard should run before selected details hydration");
    assertOrder(getChanges, "this.loadChanges();", "this.myCachedChanges = new ArrayList()",
        "selected details should hydrate before building cached Change objects");
    assertNotContains(getChanges, "this.myCachedChanges = Collections.emptyList()",
        "selected details must not store prewarm/no-workspace empty list as authoritative");
    assertContains(changeList, "((ModernTfvcVersionControlServer)server).queryChangeset(this.myRevisionNumber, this.myClientPath",
        "selected Repository details should pass retained server path into REST changeset loading");
    assertContains(changeList, "findLocalPathByServerPathCached(changeItem.getItem()",
        "selected Repository details should prefer cached/explicit server-path mapping");
    assertContains(modernServer, "queryChangeset(int changesetId,\n                                  String serverPath",
        "modern server should expose path-aware changeset detail loading");
    assertContains(modernServer, "clientFactory.clientForPath(serverPath)",
        "modern server should select REST credentials by retained server path");
    assertContains(modernServer, "loadChangesetChangesWithEmbeddedFallback",
        "modern server should use the same embedded-changes fallback as REST details UI");
  }

  private static void assertSelectedDiffUsesLearnedItemIds() {
    String changeList = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSChangeList.java");
    String contentRevision = source("src/main/java/org/jetbrains/tfsIntegration/core/revision/TFSContentRevision.java");
    String tmpStore = source("src/main/java/org/jetbrains/tfsIntegration/core/revision/TFSTmpFileStore.java");

    assertContains(changeList, "myItemIds", "selected changeset diff should remember learned item ids");
    assertContains(changeList, "recordItemMetadata(localPath, changeItem)",
        "selected changeset details should record item metadata while processing REST/SOAP changes");
    assertContains(changeList, "TFSContentRevision.create(this.myVcs.getProject(), this.myWorkspace, path, changeset, itemId.intValue())",
        "selected diff revisions should retain item-id lookup as a fallback when explicit server path is unavailable");
    assertContains(contentRevision, "cache was empty for non-empty item; retrying download",
        "content cache should retry poisoned empty files when item metadata says content is non-empty");
    assertContains(tmpStore, "StandardCopyOption.ATOMIC_MOVE",
        "temporary diff content cache should be committed atomically after successful download");
  }

  private static void assertSelectedDiffUsesRetainedServerPaths() {
    String changeList = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSChangeList.java");

    assertContains(changeList, "myServerPaths",
        "selected changeset diff should remember the exact server path for each changed file");
    assertContains(changeList, "recordServerPath(path, item)",
        "selected changeset item metadata should retain explicit TFVC server paths");
    assertContains(changeList, "recordItemMetadata(originalPath, item)",
        "renamed selected changes should retain the original TFVC server path");
    assertContains(changeList, "TFSContentRevision.create(this.myVcs.getProject(), this.myWorkspace, path, serverPath, changeset)",
        "selected diff revisions should use retained server paths instead of remapping the source file path");
    assertOrder(changeList, "String serverPath = (String)this.myServerPaths.get(path)", "Integer itemId = (Integer)this.myItemIds.get(path)",
        "retained server path lookup should run before item-id fallback for selected file-history diff");
    assertContains(changeList, "this.myServerPaths.clear()",
        "transient selected-row server paths should be released with selected details");
    assertContains(changeList, "path.replace('\\\\', '/').startsWith(\"$/\")",
        "retained server paths should be accepted only when they are explicit TFVC server paths");
  }

  private static void assertDiffDiagnosticsAreGatedAndRedacted() {
    String diagnostics = source("src/main/java/org/jetbrains/tfsIntegration/core/TfvcDiffDiagnostics.java");
    String changeList = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSChangeList.java");
    String contentRevision = source("src/main/java/org/jetbrains/tfsIntegration/core/revision/TFSContentRevision.java");

    assertContains(diagnostics, "tfvc.diff.diagnostics",
        "diff diagnostics should be controlled through a system property");
    assertContains(diagnostics, "TFVC_DIFF_DIAGNOSTICS",
        "diff diagnostics should be controlled through an environment variable");
    assertContains(diagnostics, "tfvc.diff.diagnostics.verbose",
        "per-file diff diagnostics should expose a separate verbose system property");
    assertContains(diagnostics, "TFVC_DIFF_DIAGNOSTICS_VERBOSE",
        "per-file diff diagnostics should expose a separate verbose environment variable");
    assertContains(diagnostics, "return false;",
        "diff diagnostics should be disabled by default when no property or environment override exists");
    assertNotContains(diagnostics, "return true;",
        "diff diagnostics must not emit idea.log entries by default");
    assertContains(diagnostics, "SecretRedactor.redact",
        "diff diagnostics should redact diagnostic text before idea.log");
    assertContains(changeList, "TfvcDiffDiagnostics.verbose",
        "change list diff construction should emit only verbose per-file diagnostics");
    assertContains(contentRevision, "TfvcDiffDiagnostics.info",
        "content revision loading should emit gated diagnostics");
  }

  private static ChangeTypeMask mask(ChangeType_type0... values) {
    ChangeType changeType = new ChangeType();
    changeType.setChangeType_type0(values);
    return new ChangeTypeMask(changeType);
  }

  private static String source(String path) {
    try {
      return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new AssertionError("Unable to read " + path, e);
    }
  }

  private static void assertContains(String text, String expected, String message) {
    if (!text.contains(expected)) {
      throw new AssertionError(message + ": missing <" + expected + ">");
    }
  }

  private static void assertNotContains(String text, String forbidden, String message) {
    if (text.contains(forbidden)) {
      throw new AssertionError(message + ": found <" + forbidden + ">");
    }
  }

  private static void assertOrder(String text, String before, String after, String message) {
    int beforeIndex = text.indexOf(before);
    int afterIndex = text.indexOf(after);
    if (beforeIndex < 0 || afterIndex < 0 || beforeIndex >= afterIndex) {
      throw new AssertionError(message + ": before=<" + before + "> after=<" + after + ">");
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

  private static void assertTrue(boolean condition, String message) {
    if (!condition) {
      throw new AssertionError(message);
    }
  }

  private static void assertFalse(boolean condition, String message) {
    if (condition) {
      throw new AssertionError(message);
    }
  }
}
