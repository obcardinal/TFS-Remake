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

public final class RestTfvcCheckinMappingSourceTestRunner {
  private RestTfvcCheckinMappingSourceTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    testKnownMappingReachesDryRun();
    testChildModuleMappingReachesDryRun();
    testOutsideChildModuleMappingRejectedBeforeContentRead();
    testLongestPrefixMappingWins();
    testAmbiguousMappingRejected();
    testInactiveMappingIgnored();
    testUnknownMappingRejected();
    testMissingMappingRejectsBeforeContentRead();
    testMappingProviderSourceAvoidsOldSdkMarkers();
    System.out.println("All REST TFVC check-in mapping source tests passed");
  }

  private static void testKnownMappingReachesDryRun() throws Exception {
    Path root = Files.createTempDirectory("tfvc-rest-map");
    Path file = root.resolve("A.txt");
    Files.write(file, "hello".getBytes(StandardCharsets.UTF_8));
    RestTfvcIdeCheckinResult result = run(
        Collections.singletonList(RestTfvcIdeCheckinInput.FileChange.edit(file)),
        Collections.singletonList(mapping("https://dev.azure.test/tfs", "ws", "$/Project", root, true)));
    assertEquals(RestTfvcIdeCheckinResult.Kind.DRY_RUN, result.getKind(), "known mapping dry-run");
    assertEquals("$/Project/A.txt", result.getRequest().getChanges().get(0).getServerPath(), "known mapped server path");
  }

  private static void testChildModuleMappingReachesDryRun() throws Exception {
    Path projectRoot = Files.createTempDirectory("tfvc-rest-map-project");
    Path moduleRoot = Files.createDirectories(projectRoot.resolve("modules").resolve("configuration"));
    Path file = moduleRoot.resolve("gsrc").resolve("A.gs");
    Files.createDirectories(file.getParent());
    Files.write(file, "hello".getBytes(StandardCharsets.UTF_8));
    RestTfvcIdeCheckinResult result = run(
        Collections.singletonList(RestTfvcIdeCheckinInput.FileChange.edit(file)),
        Collections.singletonList(mapping("https://dev.azure.test/tfs", "ws",
            "$/ExampleProject/Main/Config", moduleRoot, true)));
    assertEquals(RestTfvcIdeCheckinResult.Kind.DRY_RUN, result.getKind(), "child module explicit mapping dry-run");
    assertEquals("$/ExampleProject/Main/Config/gsrc/A.gs",
        result.getRequest().getChanges().get(0).getServerPath(),
        "child module mapped server path");
  }

  private static void testOutsideChildModuleMappingRejectedBeforeContentRead() throws Exception {
    Path projectRoot = Files.createTempDirectory("tfvc-rest-map-project");
    Path moduleRoot = Files.createDirectories(projectRoot.resolve("modules").resolve("configuration"));
    Path outside = projectRoot.resolve(".idea").resolve("workspace.xml");
    RestTfvcIdeCheckinResult result = run(
        Collections.singletonList(RestTfvcIdeCheckinInput.FileChange.edit(outside)),
        Collections.singletonList(mapping("https://dev.azure.test/tfs", "ws",
            "$/ExampleProject/Main/Config", moduleRoot, true)));
    assertEquals(RestTfvcIdeCheckinResult.Kind.UNSUPPORTED, result.getKind(), "outside child module mapping kind");
    assertEquals(RestTfvcIdeCheckinResult.UnsupportedReason.FILE_OUTSIDE_MAPPING, result.getReason(),
        "outside child module mapping reason");
  }

  private static void testLongestPrefixMappingWins() throws Exception {
    Path root = Files.createTempDirectory("tfvc-rest-map");
    Path child = Files.createDirectories(root.resolve("child"));
    Path file = child.resolve("A.txt");
    Files.write(file, "hello".getBytes(StandardCharsets.UTF_8));
    RestTfvcIdeCheckinResult result = run(
        Collections.singletonList(RestTfvcIdeCheckinInput.FileChange.edit(file)),
        Arrays.asList(
            mapping(null, "ws", "$/Project", root, true),
            mapping(null, "ws", "$/Project/Child", child, true)));
    assertEquals(RestTfvcIdeCheckinResult.Kind.DRY_RUN, result.getKind(), "longest-prefix dry-run");
    assertEquals("$/Project/Child/A.txt", result.getRequest().getChanges().get(0).getServerPath(), "longest-prefix server path");
  }

  private static void testAmbiguousMappingRejected() throws Exception {
    Path root = Files.createTempDirectory("tfvc-rest-map");
    Path file = root.resolve("A.txt");
    Files.write(file, "hello".getBytes(StandardCharsets.UTF_8));
    RestTfvcIdeCheckinResult result = run(
        Collections.singletonList(RestTfvcIdeCheckinInput.FileChange.edit(file)),
        Arrays.asList(
            mapping(null, "ws", "$/ProjectA", root, true),
            mapping(null, "ws", "$/ProjectB", root, true)));
    assertEquals(RestTfvcIdeCheckinResult.Kind.UNSUPPORTED, result.getKind(), "ambiguous kind");
    assertEquals(RestTfvcIdeCheckinResult.UnsupportedReason.AMBIGUOUS_MAPPING, result.getReason(), "ambiguous reason");
  }

  private static void testInactiveMappingIgnored() throws Exception {
    Path root = Files.createTempDirectory("tfvc-rest-map");
    Path file = root.resolve("A.txt");
    Files.write(file, "hello".getBytes(StandardCharsets.UTF_8));
    RestTfvcIdeCheckinResult result = run(
        Collections.singletonList(RestTfvcIdeCheckinInput.FileChange.edit(file)),
        Collections.singletonList(mapping(null, "ws", "$/Project", root, false)));
    assertEquals(RestTfvcIdeCheckinResult.Kind.UNSUPPORTED, result.getKind(), "inactive kind");
    assertEquals(RestTfvcIdeCheckinResult.UnsupportedReason.NO_SAFE_MAPPING, result.getReason(), "inactive reason");
  }

  private static void testUnknownMappingRejected() throws Exception {
    Path root = Files.createTempDirectory("tfvc-rest-map");
    Path file = root.resolve("A.txt");
    Files.write(file, "hello".getBytes(StandardCharsets.UTF_8));
    RestTfvcIdeCheckinResult result = run(
        Collections.singletonList(RestTfvcIdeCheckinInput.FileChange.edit(file)),
        Collections.<RestTfvcWorkspaceMapping>emptyList());
    assertEquals(RestTfvcIdeCheckinResult.Kind.UNSUPPORTED, result.getKind(), "unknown kind");
    assertEquals(RestTfvcIdeCheckinResult.UnsupportedReason.NO_SAFE_MAPPING, result.getReason(), "unknown reason");
  }

  private static void testMissingMappingRejectsBeforeContentRead() throws Exception {
    Path missing = Files.createTempDirectory("tfvc-rest-map").resolve("missing.txt");
    RestTfvcIdeCheckinResult result = run(
        Collections.singletonList(RestTfvcIdeCheckinInput.FileChange.edit(missing)),
        Collections.<RestTfvcWorkspaceMapping>emptyList());
    assertEquals(RestTfvcIdeCheckinResult.Kind.UNSUPPORTED, result.getKind(), "missing mapping kind");
    assertEquals(RestTfvcIdeCheckinResult.UnsupportedReason.NO_SAFE_MAPPING, result.getReason(), "missing mapping reason");
  }

  private static void testMappingProviderSourceAvoidsOldSdkMarkers() throws Exception {
    Path source = Path.of("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcLocalServerPathMappingProvider.java");
    Path row = Path.of("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcWorkspaceMapping.java");
    Path dryRun = Path.of("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcIdeCheckinDryRun.java");
    String combined = new String(Files.readAllBytes(source), StandardCharsets.UTF_8)
        + "\n" + new String(Files.readAllBytes(row), StandardCharsets.UTF_8)
        + "\n" + new String(Files.readAllBytes(dryRun), StandardCharsets.UTF_8);
    for (String forbidden : Arrays.asList(
        "Workstation.getInstance",
        "WorkstationCacheReader",
        "TfsSdkManager",
        "TfsServerConnectionHelper",
        "VersionControlServer",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "com.microsoft.tfs.core",
        "com.microsoft.schemas.teamfoundation",
        "tf.exe",
        "createChangeset",
        "RestTfvcCheckinService.checkin")) {
      assertFalse(combined.contains(forbidden), "forbidden marker present: " + forbidden);
    }
    assertTrue(combined.contains("LocalFileServerPathResolver"), "provider reuses local file resolver");
    assertTrue(combined.contains("REST_CHECKIN_MAPPINGS"), "provider uses explicit project mapping store");
    assertTrue(combined.contains("!mapping.isActive()"), "provider ignores inactive explicit mappings");
  }

  private static RestTfvcIdeCheckinResult run(List<RestTfvcIdeCheckinInput.FileChange> changes,
                                              List<RestTfvcWorkspaceMapping> mappings) {
    return RestTfvcIdeCheckinDryRun.runDryRun(
        "commit",
        changes,
        RestTfvcLocalServerPathMappingProvider.fromMappings(mappings, "test mappings"),
        RestTfvcIdeCheckinDryRun.CheckinStateSnapshot.available(0, 0, 0, 0),
        new RestTfvcCheckinFeatureGate(true, true, false));
  }

  private static RestTfvcWorkspaceMapping mapping(String serverUri,
                                                  String workspaceName,
                                                  String serverPath,
                                                  Path localPath,
                                                  boolean active) {
    return new RestTfvcWorkspaceMapping(serverUri, workspaceName, serverPath, localPath.toString(), active);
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

  private static void assertEquals(Object expected, Object actual, String message) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      throw new AssertionError(message + ": expected " + expected + " but got " + actual);
    }
  }
}
