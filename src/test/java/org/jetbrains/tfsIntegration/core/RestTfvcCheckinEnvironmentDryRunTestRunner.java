package org.jetbrains.tfsIntegration.core;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcCheckinFeatureGate;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcIdeCheckinInput;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcIdeCheckinResult;

public final class RestTfvcCheckinEnvironmentDryRunTestRunner {
  private RestTfvcCheckinEnvironmentDryRunTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    testSuccessfulSupportedEditProducesDryRunOnly();
    testSuccessfulSupportedAddProducesDryRunOnly();
    testNoSafeMappingRejected();
    testUnsupportedChangeTypesRejected();
    testPolicyNotesAndWorkItemsRejected();
    testMissingAndUnevaluatedCheckinStateRejected();
    testLiveGateStillForcedToDryRun();
    testWiringSourcePreventsLegacyFallthroughWhenEnabled();
    testDryRunSourceAvoidsOldSdkMarkers();
    System.out.println("All REST TFVC check-in environment dry-run tests passed");
  }

  private static void testSuccessfulSupportedEditProducesDryRunOnly() throws Exception {
    Path root = tempRoot();
    Path file = root.resolve("A.txt");
    Files.write(file, "hello".getBytes(StandardCharsets.UTF_8));
    RestTfvcIdeCheckinResult result = run(
        Collections.singletonList(RestTfvcIdeCheckinInput.FileChange.edit(file)),
        Collections.singletonList(mapping(root)),
        snapshot());
    assertEquals(RestTfvcIdeCheckinResult.Kind.DRY_RUN, result.getKind(), "supported edit dry-run");
    assertTrue(result.getRequest() != null, "dry-run request built");
    assertEquals("$/Project/A.txt", result.getRequest().getChanges().get(0).getServerPath(), "mapped server path");
  }

  private static void testNoSafeMappingRejected() throws Exception {
    Path file = writeTempFile("hello");
    RestTfvcIdeCheckinResult result = RestTfvcIdeCheckinDryRun.runDryRun(
        "commit",
        Collections.singletonList(RestTfvcIdeCheckinInput.FileChange.edit(file)),
        Collections.<RestTfvcIdeCheckinInput.WorkspaceMapping>emptyList(),
        snapshot(),
        new RestTfvcCheckinFeatureGate(true, false, true));
    assertEquals(RestTfvcIdeCheckinResult.Kind.UNSUPPORTED, result.getKind(), "no mapping kind");
    assertEquals(RestTfvcIdeCheckinResult.UnsupportedReason.NO_SAFE_MAPPING, result.getReason(), "no mapping reason");
  }

  private static void testSuccessfulSupportedAddProducesDryRunOnly() throws Exception {
    Path root = tempRoot();
    Path file = root.resolve("New.txt");
    Files.write(file, "hello".getBytes(StandardCharsets.UTF_8));
    RestTfvcIdeCheckinResult result = run(
        Collections.singletonList(RestTfvcIdeCheckinInput.FileChange.of(RestTfvcIdeCheckinInput.ChangeKind.ADD, file)),
        Collections.singletonList(mapping(root)),
        snapshot());
    assertEquals(RestTfvcIdeCheckinResult.Kind.DRY_RUN, result.getKind(), "supported add dry-run");
    assertTrue(result.getRequest() != null, "add dry-run request built");
    assertEquals("$/Project/New.txt", result.getRequest().getChanges().get(0).getServerPath(), "add mapped server path");
  }

  private static void testUnsupportedChangeTypesRejected() throws Exception {
    Path root = tempRoot();
    Path file = root.resolve("new.txt");
    Files.write(file, "hello".getBytes(StandardCharsets.UTF_8));
    RestTfvcIdeCheckinInput.WorkspaceMapping mapping = mapping(root);
    assertUnsupported(RestTfvcIdeCheckinInput.FileChange.of(RestTfvcIdeCheckinInput.ChangeKind.DELETE, file), mapping,
        RestTfvcIdeCheckinResult.UnsupportedReason.UNSUPPORTED_CHANGE_TYPE);
    assertUnsupported(RestTfvcIdeCheckinInput.FileChange.of(RestTfvcIdeCheckinInput.ChangeKind.RENAME, file), mapping,
        RestTfvcIdeCheckinResult.UnsupportedReason.UNSUPPORTED_CHANGE_TYPE);
  }

  private static void testPolicyNotesAndWorkItemsRejected() throws Exception {
    Path root = tempRoot();
    Path file = root.resolve("A.txt");
    Files.write(file, "hello".getBytes(StandardCharsets.UTF_8));
    RestTfvcIdeCheckinInput.WorkspaceMapping mapping = mapping(root);
    assertEquals(RestTfvcIdeCheckinResult.UnsupportedReason.POLICY_FAILURES_PRESENT,
        run(Collections.singletonList(RestTfvcIdeCheckinInput.FileChange.edit(file)), Collections.singletonList(mapping),
            RestTfvcIdeCheckinDryRun.CheckinStateSnapshot.available(1, 0, 0, 0)).getReason(),
        "policy failure rejected");
    assertEquals(RestTfvcIdeCheckinResult.UnsupportedReason.REQUIRED_CHECKIN_NOTES_PRESENT,
        run(Collections.singletonList(RestTfvcIdeCheckinInput.FileChange.edit(file)), Collections.singletonList(mapping),
            RestTfvcIdeCheckinDryRun.CheckinStateSnapshot.available(0, 1, 1, 0)).getReason(),
        "required note rejected");
    assertEquals(RestTfvcIdeCheckinResult.UnsupportedReason.CHECKIN_NOTES_NOT_SUPPORTED,
        run(Collections.singletonList(RestTfvcIdeCheckinInput.FileChange.edit(file)), Collections.singletonList(mapping),
            RestTfvcIdeCheckinDryRun.CheckinStateSnapshot.available(0, 0, 1, 0)).getReason(),
        "note rejected");
    assertEquals(RestTfvcIdeCheckinResult.UnsupportedReason.WORK_ITEM_ACTIONS_NOT_SUPPORTED,
        run(Collections.singletonList(RestTfvcIdeCheckinInput.FileChange.edit(file)), Collections.singletonList(mapping),
            RestTfvcIdeCheckinDryRun.CheckinStateSnapshot.available(0, 0, 0, 1)).getReason(),
        "work item action rejected");
  }

  private static void testMissingAndUnevaluatedCheckinStateRejected() {
    RestTfvcIdeCheckinResult missing = RestTfvcIdeCheckinDryRun.runDryRun(
        "commit",
        Collections.<RestTfvcIdeCheckinInput.FileChange>emptyList(),
        Collections.<RestTfvcIdeCheckinInput.WorkspaceMapping>emptyList(),
        RestTfvcIdeCheckinDryRun.CheckinStateSnapshot.unavailable(),
        new RestTfvcCheckinFeatureGate(true, false, true));
    assertEquals(RestTfvcIdeCheckinResult.UnsupportedReason.CHECKIN_STATE_UNAVAILABLE, missing.getReason(), "missing state rejected");

    RestTfvcIdeCheckinResult unevaluated = RestTfvcIdeCheckinDryRun.runDryRun(
        "commit",
        Collections.<RestTfvcIdeCheckinInput.FileChange>emptyList(),
        Collections.<RestTfvcIdeCheckinInput.WorkspaceMapping>emptyList(),
        RestTfvcIdeCheckinDryRun.CheckinStateSnapshot.policyEvaluationRequired(),
        new RestTfvcCheckinFeatureGate(true, false, true));
    assertEquals(RestTfvcIdeCheckinResult.UnsupportedReason.POLICY_EVALUATION_UNAVAILABLE, unevaluated.getReason(), "unevaluated policy rejected");

    RestTfvcIdeCheckinResult loadError = RestTfvcIdeCheckinDryRun.runDryRun(
        "commit",
        Collections.<RestTfvcIdeCheckinInput.FileChange>emptyList(),
        Collections.<RestTfvcIdeCheckinInput.WorkspaceMapping>emptyList(),
        RestTfvcIdeCheckinDryRun.CheckinStateSnapshot.policyLoadError("https://user:password@example.invalid"),
        new RestTfvcCheckinFeatureGate(true, false, true));
    assertEquals(RestTfvcIdeCheckinResult.UnsupportedReason.POLICY_LOAD_ERROR, loadError.getReason(), "policy load error rejected");
    assertTrue(loadError.getDiagnostic() == null || !loadError.getDiagnostic().contains("password"), "policy diagnostic redacted");
  }

  private static void testLiveGateStillForcedToDryRun() throws Exception {
    Path root = tempRoot();
    Path file = root.resolve("A.txt");
    Files.write(file, "hello".getBytes(StandardCharsets.UTF_8));
    RestTfvcIdeCheckinResult result = RestTfvcIdeCheckinDryRun.runDryRun(
        "commit",
        Collections.singletonList(RestTfvcIdeCheckinInput.FileChange.edit(file)),
        Collections.singletonList(mapping(root)),
        snapshot(),
        new RestTfvcCheckinFeatureGate(true, true, false));
    assertEquals(RestTfvcIdeCheckinResult.Kind.DRY_RUN, result.getKind(), "IDE dry-run wiring blocks live gate");
  }

  private static void testWiringSourcePreventsLegacyFallthroughWhenEnabled() throws Exception {
    String source = new String(Files.readAllBytes(Path.of("src/main/java/org/jetbrains/tfsIntegration/core/TFSCheckinEnvironment.java")), StandardCharsets.UTF_8);
    int pendingAddIndex = source.indexOf("sourceOwnedPendingAdds(files)");
    int dryRunIndex = source.indexOf("RestTfvcIdeCheckinDryRun.runIfEnabled");
    int legacyIndex = source.indexOf("WorkstationHelper.processByWorkspaces(files");
    int saveIndex = source.indexOf("VcsException saveError = saveAllDocumentsForCheckin(this.myVcs.getProject(), files)");
    int invokeAndWaitIndex = source.indexOf("ApplicationManager.getApplication().invokeAndWait(saveRunnable, ModalityState.defaultModalityState())");
    assertTrue(saveIndex >= 0, "document save helper runs before live legacy check-in");
    assertTrue(invokeAndWaitIndex >= 0, "document save helper synchronously switches to EDT");
    assertTrue(pendingAddIndex >= 0, "source-owned pending-add branch present");
    assertTrue(dryRunIndex >= 0, "environment dry-run branch present");
    assertTrue(dryRunIndex < saveIndex, "generic dry-run runs before local document save");
    assertTrue(saveIndex < legacyIndex, "documents are saved before legacy check-in can upload/read local bytes");
    assertTrue(dryRunIndex > pendingAddIndex, "source-owned pending-add branch runs before generic dry-run interception");
    assertTrue(legacyIndex > dryRunIndex, "dry-run branch is before legacy workspace processing");
    assertTrue(!source.contains("createChangeset"), "environment does not call REST create directly");
    assertTrue(source.contains("commitSourceOwnedPendingAdds"), "environment has a dedicated pending-add REST path");
  }

  private static void testDryRunSourceAvoidsOldSdkMarkers() throws Exception {
    String source = new String(Files.readAllBytes(Path.of("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcIdeCheckinDryRun.java")), StandardCharsets.UTF_8);
    assertTrue(source.contains("filePath.getCharset(project)"), "dry-run source should derive encoding from IntelliJ FilePath charset");
    assertTrue(source.contains("TfvcEncoding.codePageForCharset"), "dry-run source should convert IntelliJ charset to TFVC encoding metadata");
    assertTrue(source.contains("FileChange.edit(localPath, encoding)"), "dry-run edit changes should carry detected encoding into adapter input");
    assertTrue(source.contains("FileChange.of(RestTfvcIdeCheckinInput.ChangeKind.ADD, localPath, encoding)"),
        "dry-run add changes should carry detected encoding into adapter input");
    for (String token : Arrays.asList(
        "VersionControlServer",
        "WorkstationHelper",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "com.microsoft.tfs.core",
        "com.microsoft.schemas.teamfoundation",
        "tf.exe",
        "RestTfvcCheckinService")) {
      assertTrue(!source.contains(token), "dry-run source contains forbidden token " + token);
    }
  }

  private static RestTfvcIdeCheckinResult run(List<RestTfvcIdeCheckinInput.FileChange> changes,
                                              List<RestTfvcIdeCheckinInput.WorkspaceMapping> mappings,
                                              RestTfvcIdeCheckinDryRun.CheckinStateSnapshot snapshot) {
    return RestTfvcIdeCheckinDryRun.runDryRun("commit", changes, mappings, snapshot, new RestTfvcCheckinFeatureGate(true, false, true));
  }

  private static void assertUnsupported(RestTfvcIdeCheckinInput.FileChange change,
                                        RestTfvcIdeCheckinInput.WorkspaceMapping mapping,
                                        RestTfvcIdeCheckinResult.UnsupportedReason reason) {
    RestTfvcIdeCheckinResult result = run(Collections.singletonList(change), Collections.singletonList(mapping), snapshot());
    assertEquals(reason, result.getReason(), "unsupported reason");
  }

  private static RestTfvcIdeCheckinDryRun.CheckinStateSnapshot snapshot() {
    return RestTfvcIdeCheckinDryRun.CheckinStateSnapshot.available(0, 0, 0, 0);
  }

  private static RestTfvcIdeCheckinInput.WorkspaceMapping mapping(Path root) {
    return new RestTfvcIdeCheckinInput.WorkspaceMapping("ws", "$/Project", root.toString());
  }

  private static Path tempRoot() throws Exception {
    return Files.createTempDirectory("rest-env-checkin");
  }

  private static Path writeTempFile(String content) throws Exception {
    Path file = Files.createTempFile("rest-env-checkin", ".txt");
    Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    return file;
  }

  private static void assertEquals(Object expected, Object actual, String message) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      throw new AssertionError(message + ": expected <" + expected + "> but was <" + actual + ">");
    }
  }

  private static void assertTrue(boolean condition, String message) {
    if (!condition) {
      throw new AssertionError(message);
    }
  }
}
