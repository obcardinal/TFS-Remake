package org.jetbrains.tfsIntegration.core;

import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType_type0;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ExtendedItem;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import com.intellij.openapi.vcs.RepositoryLocation;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.history.VcsFileRevision;
import com.intellij.openapi.vcs.history.VcsRevisionNumber;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.modern.ExtendedItemMetadataMapper;
import org.jetbrains.tfsIntegration.core.tfs.version.ChangesetVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.version.WorkspaceVersionSpec;

public final class TFSAnnotationProviderTestRunner {
  public static void main(String[] args) {
    testCurrentFileDecisionUsesLverWhenCleanAndRestAvailable();
    testCurrentFileDecisionKeepsWorkspaceSpecWhenRestUnavailable();
    testCurrentFileDecisionRejectsPendingEdit();
    testCurrentFileDecisionPrefersVerifiedBaseMarker();
    testAnnotationHistoryPassesLocalPathToRevisions();
    testAnnotationUsesExplicitMappingFallbackBeforeRefusal();
    testAnnotationLoadsDisplayedContentLazilyForLineCountAlignment();
    testFileAnnotationStaysOpenAndAlignsOnDocumentChange();
    testFileAnnotationGetRevisionsFiltersNullLineRevisions();
    testFileAnnotationGetRevisionsDoesNotSortNullLines();
    testHistoryDiagnosticsAreDefaultOffAndRedacted();
    System.out.println("All TFS annotation provider decision tests passed");
  }

  private static void testAnnotationUsesExplicitMappingFallbackBeforeRefusal() {
    String annotationProvider = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSAnnotationProvider.java");
    String explicitProvider = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/RestTfvcExplicitWorkspaceMappingProvider.java");

    assertContains(annotationProvider,
        "RestTfvcExplicitWorkspaceMappingProvider.findAnnotationMapping(myVcs.getProject(), localPath, false)",
        "annotation should use explicit mapping fallback before refusing missing old workspace mappings");
    assertContains(annotationProvider, "LatestVersionSpec.INSTANCE",
        "explicit mapping annotation should use latest server history when no local workspace version is available");
    assertContains(annotationProvider, "explicitMapping=true",
        "annotation diagnostics should identify explicit mapping fallback");
    assertContains(annotationProvider, "canUseModernRest(workspace, serverPath)",
        "explicit mapping annotation should refuse before legacy fallback when REST is unavailable");
    assertContains(annotationProvider, "REST annotation is not available for the explicit TFS local mapping",
        "explicit mapping annotation should return a clear REST-unavailable error");
    assertContains(annotationProvider, "} catch (LinkageError e) {",
        "annotation should tolerate unavailable old workspace cache initialization before explicit fallback");
    assertOrder(annotationProvider,
        "RestTfvcExplicitWorkspaceMappingProvider.findAnnotationMapping",
        "Mappings not found for file",
        "annotation should try explicit mapping before reporting missing mappings");
    assertOrder(annotationProvider,
        "canUseModernRest(workspace, serverPath)",
        "TFSHistoryProvider.getRevisions(myVcs.getProject(), explicitMapping.getLocalPath()",
        "explicit mapping annotation should verify REST availability before loading history");
    assertContains(explicitProvider, "public static ExplicitMapping findAnnotationMapping",
        "explicit mapping provider should expose a single-file mapping context for annotation");
    assertContains(explicitProvider, "EXPLICIT_MAPPING_OWNER",
        "explicit annotation mapping should not require a credentials-derived workspace owner");
    assertContains(explicitProvider, "new ExplicitMapping(group.workspace, match.localPath, match.serverPath)",
        "explicit mapping provider should return workspace, local path, and server path together");
  }

  private static void testCurrentFileDecisionUsesLverWhenCleanAndRestAvailable() {
    TFSAnnotationProvider.AnnotationVersion decision = TFSAnnotationProvider.resolveCurrentAnnotationVersion(
        workspace(), "C:/workspace/File.cs", cleanFile("$/Project/File.cs", 42, 50), alwaysRestAvailable());

    assertTrue(decision.isResolvedToLocalVersion(), "clean current file should resolve to lver");
    assertTrue(decision.getVersionSpec() instanceof ChangesetVersionSpec, "clean current file should use changeset spec");
    assertEquals(42, ((ChangesetVersionSpec) decision.getVersionSpec()).getChangeSetId(), "local changeset version");
    assertEquals("$/Project/File.cs", decision.getServerPath(), "resolved server path");
  }

  private static void testCurrentFileDecisionKeepsWorkspaceSpecWhenRestUnavailable() {
    TFSAnnotationProvider.AnnotationVersion decision = TFSAnnotationProvider.resolveCurrentAnnotationVersion(
        workspace(), "C:/workspace/File.cs", cleanFile("$/Project/File.cs", 42, 50), neverRestAvailable());

    assertTrue(!decision.isResolvedToLocalVersion(), "REST-disabled current file should fallback");
    assertTrue(decision.getVersionSpec() instanceof WorkspaceVersionSpec, "REST-disabled current file should keep workspace spec");
    assertEquals("$/Project/File.cs", decision.getServerPath(), "fallback server path");
  }

  private static void testCurrentFileDecisionRejectsPendingEdit() {
    ExtendedItem pending = cleanFile("$/Project/File.cs", 42, 50);
    pending.setChg(change(ChangeType_type0.Edit));

    TFSAnnotationProvider.AnnotationVersion decision = TFSAnnotationProvider.resolveCurrentAnnotationVersion(
        workspace(), "C:/workspace/File.cs", pending, alwaysRestAvailable());

    assertTrue(!decision.isResolvedToLocalVersion(), "pending edit should not resolve");
    assertTrue(decision.getVersionSpec() instanceof WorkspaceVersionSpec, "pending edit should keep workspace spec");
  }

  private static void testCurrentFileDecisionPrefersVerifiedBaseMarker() {
    String annotationProvider = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSAnnotationProvider.java");
    String store = source("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcVerifiedLocalVersionStore.java");

    assertContains(annotationProvider,
        "resolveCurrentAnnotationVersion(myVcs.getProject(), workspace, localPath, extendedItem",
        "current-file annotation should have project/local path context to consult verified base markers");
    assertContains(annotationProvider,
        "RestTfvcVerifiedLocalVersionStore.find(project, workspace, localPath, expectedServerPath)",
        "current-file annotation should use the verified marker as the displayed file base even after local edits");
    assertContains(annotationProvider,
        "new ChangesetVersionSpec(marker.getLocalVersion())",
        "current-file annotation should annotate against the verified update/checkin base changeset");
    assertContains(annotationProvider,
        "canUseVerifiedMarkerForAnnotation(marker, extendedItem)",
        "current-file annotation should guard marker identity before using it as base");
    assertContains(annotationProvider,
        "extendedItem.getItemid() != marker.getItemId()",
        "current-file annotation should reject markers for a different TFVC item");
    assertContains(annotationProvider,
        "marker.getLocalVersion() <= extendedItem.getLatest()",
        "current-file annotation should reject markers newer than the known server latest version");
    assertContains(annotationProvider,
        "explicitCurrentVersionSpec(workspace, explicitMapping.getLocalPath(), serverPath)",
        "explicit-mapping current annotation should prefer verified marker base before latest");
    assertContains(annotationProvider,
        "RestTfvcVerifiedLocalVersionStore.find(myVcs.getProject(), workspace, localPath, serverPath)",
        "explicit-mapping current annotation should use a non-mutating marker lookup");
    assertContains(annotationProvider,
        "currentFile == null ? localPath.getVirtualFile() : currentFile",
        "file annotation should keep the actual editor file for current-file line counts");
    assertOrder(annotationProvider,
        "resolveVerifiedLocalAnnotationVersion(project, workspace, localPath, extendedItem, restAvailability)",
        "return resolveCurrentAnnotationVersion(",
        "verified marker base should be preferred before falling back to legacy ExtendedItem local version");
    assertContains(store,
        "public static RestTfvcVerifiedLocalVersionEntry find(@Nullable Project project",
        "verified store should expose a non-mutating base-marker lookup for dirty local files");
    assertOrder(store,
        "public static RestTfvcVerifiedLocalVersionEntry find(@Nullable Project project",
        "public static RestTfvcVerifiedLocalVersionEntry findValid",
        "non-mutating base lookup should stay separate from strict clean lookup");
  }

  private static void testAnnotationHistoryPassesLocalPathToRevisions() {
    String annotationProvider = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSAnnotationProvider.java");
    String historyProvider = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSHistoryProvider.java");
    String fileRevision = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSFileRevision.java");

    assertContains(annotationProvider,
        "TFSHistoryProvider.getRevisions(myVcs.getProject(), localPath, serverPath",
        "annotation should keep the selected local file path when creating history revisions");
    assertContains(historyProvider,
        "new TFSFileRevision(project, workspace, localPath",
        "history revisions should preserve the local path for content lookup");
    assertContains(fileRevision, "private final FilePath myLocalPath",
        "file revision should retain a local path when one is known");
    assertContains(fileRevision,
        "if (this.myItemId > 0)",
        "file revision should use item-id content lookup only when the REST history row supplied a real item id");
    assertContains(fileRevision,
        "TFSContentRevision.create(this.myProject, this.myWorkspace, this.myLocalPath, this.myServerPath, this.myChangeset)",
        "file revision should use retained server path lookup instead of remapping local paths when REST history does not expose item ids");
    assertContains(fileRevision,
        "Cannot get revision content without a valid TFVC workspace for server path lookup.",
        "file revision should refuse server-path content lookup when no workspace context is available");
    assertContains(fileRevision,
        "Cannot get revision content without a valid TFVC item id or server path",
        "file revision should refuse unsupported content rows instead of falling into an invalid item-id request");
    assertContains(fileRevision,
        "TFSContentRevision.create(this.myProject, this.myWorkspace, this.myLocalPath, this.myChangeset, this.myItemId",
        "file revision should use local-path-aware content revision creation");
   }

  private static void testHistoryDiagnosticsAreDefaultOffAndRedacted() {
    String diagnostics = source("src/main/java/org/jetbrains/tfsIntegration/core/TfvcHistoryDiagnostics.java");
    String annotationProvider = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSAnnotationProvider.java");
    String historyProvider = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSHistoryProvider.java");
    String modernServer = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/ModernTfvcVersionControlServer.java");
    String committedProvider = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSCommittedChangesProvider.java");

    assertContains(diagnostics, "tfvc.history.diagnostics",
        "history diagnostics should expose a system-property gate");
    assertContains(diagnostics, "TFVC_HISTORY_DIAGNOSTICS",
        "history diagnostics should expose an environment-variable gate");
    assertContains(diagnostics, "tfvc.history.diagnostics.verbose",
        "history diagnostics should expose a verbose system-property gate");
    assertContains(diagnostics, "TFVC_HISTORY_DIAGNOSTICS_VERBOSE",
        "history diagnostics should expose a verbose environment-variable gate");
    assertContains(diagnostics, "return false;",
        "history diagnostics should be disabled by default");
    assertNotContains(diagnostics, "return true;",
        "history diagnostics must not emit idea.log entries by default");
    assertContains(diagnostics, "SecretRedactor.redact",
        "history diagnostics should redact messages before idea.log");
    assertContains(diagnostics, "pathHash",
        "history diagnostics should avoid raw path logging");
    assertContains(annotationProvider, "TfvcHistoryDiagnostics.info",
        "annotation should emit history timing diagnostics");
    assertContains(annotationProvider, "TfvcHistoryDiagnostics.verbose",
        "per-revision annotation content diagnostics should be verbose-only");
    assertContains(historyProvider, "TfvcHistoryDiagnostics.info",
        "file history should emit timing diagnostics");
    assertContains(modernServer, "TFVC REST queryHistory completed",
        "REST queryHistory should emit timing diagnostics");
    assertContains(committedProvider, "TFVC committed history completed",
        "Repository history refresh should emit timing diagnostics");
  }

  private static void testAnnotationLoadsDisplayedContentLazilyForLineCountAlignment() {
    String annotationProvider = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSAnnotationProvider.java");
    String annotationBuilder = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/AnnotationBuilder.java");

    assertContains(annotationProvider, "AnnotationBuilder.alignLineRevisionsToDisplayedContent",
        "annotation should build a displayed fallback line model from the canonical base annotation model");
    assertOrder(annotationProvider,
        "new AnnotationBuilder(revisions",
        "AnnotationBuilder.alignLineRevisionsToDisplayedContent",
        "annotation should load revision contents before computing the displayed fallback line model");
    assertContains(annotationProvider, "shouldAlignAnnotationToDisplayedContent(currentFile)",
        "annotation should not double-apply local line mapping when IntelliJ already tracks edited lines");
    assertContains(annotationProvider, "!TFSFileAnnotation.hasOperationalLineStatusTracker",
        "annotation should align to displayed content only when platform line tracking is unavailable");
    assertContains(annotationProvider, "loadCurrentAnnotationContentOrThrow(currentFile)",
        "current-file annotation should refuse if the local text cannot be loaded for line-count alignment");
    assertContains(annotationBuilder, "String displayedContent = displayedContentProvider == null ? null : displayedContentProvider.getContent()",
        "annotation builder should read displayed content after revision contents are loaded");
  }

  private static void testFileAnnotationStaysOpenAndAlignsOnDocumentChange() {
    String annotation = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSFileAnnotation.java");

    assertContains(annotation, "FileDocumentManager.getInstance().getCachedDocument(file)",
        "file annotation should attach only to the already displayed editor document");
    assertContains(annotation, "new DocumentListener()",
        "file annotation should listen for local editor changes");
    assertContains(annotation, "public void documentChanged(DocumentEvent event)",
        "file annotation should react to document edits");
    assertContains(annotation, "!hasOperationalLineStatusTracker(myVcs.getProject(), myDocument)",
        "file annotation should let IntelliJ line-status tracker map edited lines when it is available");
    assertContains(annotation, "alignDisplayedToCurrentDocument();",
        "file annotation should keep a displayed fallback model for local document edits");
    assertNotContains(annotation, "public void documentChanged(DocumentEvent event) {\n        close();",
        "file annotation must not close visible annotations after local editor edits");
    assertContains(annotation, "AnnotationBuilder.alignLineRevisionsToDisplayedContent",
        "file annotation should reuse annotation line-alignment logic for live local edits");
    assertContains(annotation, "myBaseLineRevisions",
        "file annotation should preserve immutable base line revisions for IntelliJ line-status mapping");
    assertContains(annotation, "myDisplayedAnnotatedContent = alignment.getAnnotatedContent();",
        "file annotation should update the displayed content snapshot after local edits");
    assertContains(annotation, "myDisplayedLineRevisions = alignment.getLineRevisions();",
        "file annotation should shift only the fallback displayed line revisions after local edits");
    assertContains(annotation, "myDocument.removeDocumentListener(myDocumentListener)",
        "file annotation should remove document listener on dispose");
    assertContains(annotation, "return activeLineRevisions().length;",
        "file annotation line count should follow the currently selected coordinate model");
    assertContains(annotation, "useDisplayedLineCoordinates() ? myDisplayedLineRevisions : myBaseLineRevisions",
        "file annotation should switch between displayed fallback and base VCS coordinates without mutating the base model");
    assertOrder(annotation,
        "myDocument.addDocumentListener(myDocumentListener)",
        "public void dispose()",
        "document listener should be registered during construction before disposal removes it");
  }

  private static void testFileAnnotationGetRevisionsFiltersNullLineRevisions() {
    String annotation = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSFileAnnotation.java");

    assertContains(annotation, "isListableRevision(revision)",
        "annotation getRevisions should filter nullable line revisions before sorting");
    assertContains(annotation, "revision != null && revision.getRevisionNumber() != null",
        "annotation getRevisions should exclude revisions without revision numbers");
    assertContains(annotation, "if (left == null)",
        "annotation revision comparator should tolerate null left revisions");
    assertContains(annotation, "if (right == null)",
        "annotation revision comparator should tolerate null right revisions");
    assertContains(annotation, "VcsRevisionNumber leftNumber = left.getRevisionNumber()",
        "annotation revision comparator should inspect revision numbers safely");
    assertNotContains(annotation, "Collections.addAll(set, myBaseLineRevisions)",
        "annotation getRevisions must not add null line revisions into the sorted revision list");
    assertOrder(annotation,
        "if (isListableRevision(revision))",
        "Collections.sort(result, REVISION_COMPARATOR)",
        "annotation getRevisions should filter line revisions before sorting");
  }

  private static void testFileAnnotationGetRevisionsDoesNotSortNullLines() {
    VcsFileRevision revision10 = revision(10);
    TFSFileAnnotation annotation = allocateAnnotationWithLineRevisions(
        new VcsFileRevision[] {
            revision10,
            null,
            revision(20),
            null,
            revision10,
            revision(null)
        });

    List<VcsFileRevision> revisions = annotation.getRevisions();
    assertEquals(2, revisions.size(), "annotation revision list should exclude null and no-number revisions");
    assertEquals("20", revisions.get(0).getRevisionNumber().asString(), "annotation revision list first revision");
    assertEquals("10", revisions.get(1).getRevisionNumber().asString(), "annotation revision list second revision");
  }

  private static TFSFileAnnotation allocateAnnotationWithLineRevisions(VcsFileRevision[] revisions) {
    try {
      Object unsafe = unsafe();
      TFSFileAnnotation annotation = (TFSFileAnnotation) unsafe.getClass().getMethod("allocateInstance", Class.class)
          .invoke(unsafe, TFSFileAnnotation.class);
      Field field = TFSFileAnnotation.class.getDeclaredField("myBaseLineRevisions");
      field.setAccessible(true);
      field.set(annotation, revisions);
      return annotation;
    } catch (Exception e) {
      throw new AssertionError("Unable to allocate TFSFileAnnotation for null-safe getRevisions test", e);
    }
  }

  private static VcsFileRevision revision(final Integer value) {
    return new VcsFileRevision() {
      public VcsRevisionNumber getRevisionNumber() {
        return value == null ? null : new VcsRevisionNumber.Int(value.intValue());
      }

      public Date getRevisionDate() {
        return new Date(0);
      }

      public String getAuthor() {
        return "author";
      }

      public String getCommitMessage() {
        return "message";
      }

      public byte[] loadContent() throws IOException, VcsException {
        return new byte[0];
      }

      public byte[] getContent() throws IOException, VcsException {
        return new byte[0];
      }

      public String getBranchName() {
        return null;
      }

      public RepositoryLocation getChangedRepositoryPath() {
        return null;
      }
    };
  }

  private static TFSAnnotationProvider.RestAvailability alwaysRestAvailable() {
    return new TFSAnnotationProvider.RestAvailability() {
      @Override
      public boolean canUseModernRest(WorkspaceInfo workspace, String serverPath) {
        return true;
      }
    };
  }

  private static TFSAnnotationProvider.RestAvailability neverRestAvailable() {
    return new TFSAnnotationProvider.RestAvailability() {
      @Override
      public boolean canUseModernRest(WorkspaceInfo workspace, String serverPath) {
        return false;
      }
    };
  }

  private static ExtendedItem cleanFile(String serverPath, int localVersion, int latestVersion) {
    ExtendedItem item = new ExtendedItem();
    item.setItemid(42);
    item.setLver(localVersion);
    item.setLatest(latestVersion);
    item.setDid(ExtendedItemMetadataMapper.UNKNOWN_INT);
    item.setType(ItemType.File);
    item.setSitem(serverPath);
    item.setTitem(serverPath);
    item.setLocal("C:/workspace/File.cs");
    item.setChg(change(ChangeType_type0.None));
    return item;
  }

  private static ChangeType change(ChangeType_type0 value) {
    ChangeType change = new ChangeType();
    change.setChangeType_type0(new ChangeType_type0[] { value });
    return change;
  }

  private static WorkspaceInfo workspace() {
    ServerInfo serverInfo = new ServerInfo(URI.create("https://dev.azure.com/example"), "server-guid", beans());
    return new WorkspaceInfo(serverInfo, "workspace", "owner", "computer", "", Calendar.getInstance(),
        false, "owner", null, 0);
  }

  private static TfsBeansHolder beans() {
    try {
      Object unsafe = unsafe();
      return (TfsBeansHolder) unsafe.getClass().getMethod("allocateInstance", Class.class)
          .invoke(unsafe, TfsBeansHolder.class);
    } catch (Exception e) {
      throw new IllegalStateException("Cannot allocate test TfsBeansHolder without legacy HTTP dependencies", e);
    }
  }

  private static Object unsafe() throws Exception {
    Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
    Field field = unsafeClass.getDeclaredField("theUnsafe");
    field.setAccessible(true);
    return field.get(null);
  }

  private static String source(String path) {
    try {
      return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
    } catch (Exception e) {
      throw new AssertionError("Unable to read " + path, e);
    }
  }

  private static void assertContains(String text, String expected, String label) {
    if (!text.contains(expected)) {
      throw new AssertionError(label + ": missing " + expected);
    }
  }

  private static void assertNotContains(String text, String forbidden, String label) {
    if (text.contains(forbidden)) {
      throw new AssertionError(label + ": contains " + forbidden);
    }
  }

  private static void assertEquals(Object expected, Object actual, String label) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      throw new AssertionError(label + ": expected=" + expected + " actual=" + actual);
    }
  }

  private static void assertOrder(String text, String first, String second, String label) {
    int firstIndex = text.indexOf(first);
    int secondIndex = text.indexOf(second);
    if (firstIndex < 0 || secondIndex < 0 || firstIndex >= secondIndex) {
      throw new AssertionError(label + ": expected " + first + " before " + second);
    }
  }

  private static void assertTrue(boolean value, String label) {
    if (!value) {
      throw new AssertionError(label);
    }
  }
}
