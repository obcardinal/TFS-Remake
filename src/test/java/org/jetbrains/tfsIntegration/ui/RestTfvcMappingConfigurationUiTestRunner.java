package org.jetbrains.tfsIntegration.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.jetbrains.tfsIntegration.core.RestTfvcLocalServerPathMappingProvider;
import org.jetbrains.tfsIntegration.core.RestTfvcLocalServerPathMappingResult;
import org.jetbrains.tfsIntegration.core.RestTfvcWorkspaceMapping;
import org.jetbrains.tfsIntegration.core.RestTfvcWorkspaceMappingStore;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcIdeCheckinInput;

public final class RestTfvcMappingConfigurationUiTestRunner {
  private RestTfvcMappingConfigurationUiTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    testLoadMappingsFromConfigurationBean();
    testAddEditRemovePersistThroughStore();
    testActiveInactivePersist();
    testInvalidUriRejected();
    testSecretBearingServerUriRejected();
    testMappingServerUriNormalized();
    testEmptyWorkspaceNameRejected();
    testInvalidServerPathRejected();
    testEmptyLocalPathRejected();
    testAmbiguousActiveMappingsRejected();
    testRecoverableDuplicateMappingRepair();
    testInactiveMappingAllowed();
    testInactiveMappingsDoNotParticipateInLocalServerPathResolution();
    testLocalValidationUsesProvider();
    testLocalValidationRejectsMissingAndFileRoots();
    testUiSourceAvoidsOldSdkMarkers();
    testManagerUiValidatesAndRefreshesAfterMappingSave();
    testProjectConfigurableUsesCompactTopAlignedLayout();
    System.out.println("All REST TFVC mapping configuration UI tests passed");
  }

  private static void testLoadMappingsFromConfigurationBean() {
    FakeConfigurationBean bean = new FakeConfigurationBean();
    RestTfvcWorkspaceMapping mapping = mapping("https://dev.azure.test/org", "ws", "$/Project", "/tmp/project", true);
    RestTfvcWorkspaceMappingStore.saveToStateObject(bean, Collections.singletonList(mapping));
    List<RestTfvcWorkspaceMapping> loaded = RestTfvcWorkspaceMappingStore.loadFromStateObject(bean);
    assertEquals(1, loaded.size(), "loaded mapping count");
    assertEquals("$/Project", loaded.get(0).getServerPath(), "loaded server path");
  }

  private static void testAddEditRemovePersistThroughStore() {
    FakeConfigurationBean bean = new FakeConfigurationBean();
    RestTfvcWorkspaceMappingForm form =
        new RestTfvcWorkspaceMappingForm(null, RestTfvcWorkspaceMappingStore.loadFromStateObject(bean));
    form.addMappingForTests(mapping("https://dev.azure.test/org", "ws", "$/Project", "/tmp/project", true));
    RestTfvcWorkspaceMappingStore.saveToStateObject(bean, form.getMappings());
    assertEquals(1, bean.REST_CHECKIN_MAPPINGS.size(), "added mapping persisted");

    form = new RestTfvcWorkspaceMappingForm(null, RestTfvcWorkspaceMappingStore.loadFromStateObject(bean));
    form.updateMappingForTests(0, mapping("https://dev.azure.test/org", "ws2", "$/Project2", "/tmp/project2", true));
    RestTfvcWorkspaceMappingStore.saveToStateObject(bean, form.getMappings());
    assertEquals("ws2", bean.REST_CHECKIN_MAPPINGS.get(0).getWorkspaceName(), "edited workspace persisted");

    form = new RestTfvcWorkspaceMappingForm(null, RestTfvcWorkspaceMappingStore.loadFromStateObject(bean));
    form.removeMappingForTests(0);
    RestTfvcWorkspaceMappingStore.saveToStateObject(bean, form.getMappings());
    assertEquals(0, bean.REST_CHECKIN_MAPPINGS.size(), "removed mapping persisted");
  }

  private static void testActiveInactivePersist() {
    FakeConfigurationBean bean = new FakeConfigurationBean();
    RestTfvcWorkspaceMapping inactive =
        mapping("https://dev.azure.test/org", "ws", "$/Project", "/tmp/project", false);
    RestTfvcWorkspaceMappingStore.saveToStateObject(bean, Collections.singletonList(inactive));
    assertFalse(bean.REST_CHECKIN_MAPPINGS.get(0).isActive(), "inactive state persisted");
  }

  private static void testInvalidUriRejected() {
    RestTfvcWorkspaceMappingValidationResult result =
        RestTfvcWorkspaceMappingValidator.validateMapping(mapping("://bad uri", "ws", "$/Project", "/tmp/project", true));
    assertFalse(result.isValid(), "invalid URI rejected");
  }

  private static void testSecretBearingServerUriRejected() {
    for (String uri : Arrays.asList(
        "https://user:SECRET@dev.azure.test/org",
        "https://dev.azure.test/org?pat=SECRET",
        "https://dev.azure.test/org#SECRET")) {
      RestTfvcWorkspaceMappingValidationResult result =
          RestTfvcWorkspaceMappingValidator.validateMapping(mapping(uri, "ws", "$/Project", "/tmp/project", true));
      assertFalse(result.isValid(), "secret-bearing URI rejected: " + uri);
      assertFalse(result.getMessage() != null && result.getMessage().contains("SECRET"),
          "validation message must not echo secret-bearing URI");
    }
  }

  private static void testMappingServerUriNormalized() {
    RestTfvcWorkspaceMapping normalized = RestTfvcWorkspaceMappingValidator.normalize(
        mapping("https://dev.azure.test/org", "ws", "$/Project", "/tmp/project", true));
    assertEquals("https://dev.azure.test/org/", normalized.getServerUri(), "mapping server URI normalized");
  }

  private static void testEmptyWorkspaceNameRejected() {
    RestTfvcWorkspaceMappingValidationResult result =
        RestTfvcWorkspaceMappingValidator.validateMapping(
            mapping("https://dev.azure.test/org", " ", "$/Project", "/tmp/project", true));
    assertFalse(result.isValid(), "empty workspace name rejected");
  }

  private static void testInvalidServerPathRejected() {
    RestTfvcWorkspaceMappingValidationResult result =
        RestTfvcWorkspaceMappingValidator.validateMapping(
            mapping("https://dev.azure.test/org", "ws", "/Project", "/tmp/project", true));
    assertFalse(result.isValid(), "invalid server path rejected");
  }

  private static void testEmptyLocalPathRejected() {
    RestTfvcWorkspaceMappingValidationResult result =
        RestTfvcWorkspaceMappingValidator.validateMapping(
            mapping("https://dev.azure.test/org", "ws", "$/Project", " ", true));
    assertFalse(result.isValid(), "empty local path rejected");
  }

  private static void testAmbiguousActiveMappingsRejected() {
    RestTfvcWorkspaceMappingValidationResult result =
        RestTfvcWorkspaceMappingValidator.validateMappings(Arrays.asList(
            mapping("https://dev.azure.test/org", "ws", "$/ProjectA", "/tmp/project", true),
            mapping("https://dev.azure.test/org", "ws", "$/ProjectB", "/tmp/project", true)));
    assertFalse(result.isValid(), "ambiguous active mappings rejected");
    assertEquals(RestTfvcWorkspaceMappingValidationResult.Kind.AMBIGUOUS_ACTIVE_LOCAL_PATH,
        result.getKind(),
        "ambiguous active mapping kind");
  }

  private static void testRecoverableDuplicateMappingRepair() {
    RestTfvcWorkspaceMapping duplicate = mapping("https://dev.azure.test/org", "ws", "$/Project", "/tmp/project", true);
    RestTfvcWorkspaceMappingValidationResult duplicateResult =
        RestTfvcWorkspaceMappingValidator.validateMappings(Arrays.asList(duplicate, duplicate));
    assertEquals(RestTfvcWorkspaceMappingValidationResult.Kind.DUPLICATE_ACTIVE_MAPPING,
        duplicateResult.getKind(),
        "duplicate active mapping kind");

    List<RestTfvcWorkspaceMapping> repaired =
        RestTfvcWorkspaceMappingValidator.deactivateDuplicateActiveLocalRoots(Arrays.asList(
            mapping("https://dev.azure.test/org", "ws", "$/ProjectA", "/tmp/project", true),
            mapping("https://dev.azure.test/org", "ws", "$/ProjectB", "/tmp/project", true)));
    assertEquals(2, repaired.size(), "repaired mapping count");
    assertTrue(repaired.get(0).isActive(), "first mapping remains active");
    assertFalse(repaired.get(1).isActive(), "duplicate local root is deactivated");
    assertTrue(RestTfvcWorkspaceMappingValidator.validateMappings(repaired).isValid(), "repaired mappings are valid");
  }

  private static void testInactiveMappingAllowed() {
    RestTfvcWorkspaceMappingValidationResult result =
        RestTfvcWorkspaceMappingValidator.validateMappings(Collections.singletonList(
            mapping("https://dev.azure.test/org", "ws", "$/Project", "/tmp/project", false)));
    assertTrue(result.isValid(), "inactive mapping allowed");
  }

  private static void testInactiveMappingsDoNotParticipateInLocalServerPathResolution() {
    String localRoot = Path.of(System.getProperty("java.io.tmpdir"), "tfvc-rest-active-map").toAbsolutePath().toString();
    RestTfvcLocalServerPathMappingResult result =
        RestTfvcLocalServerPathMappingProvider.fromMappings(Arrays.asList(
            mapping("https://dev.azure.test/org", "ws", "$/ActiveProject", localRoot, true),
            mapping("https://dev.azure.test/org", "ws", "$/InactiveProject", localRoot, false)),
            "test mappings")
            .resolveMappingsForChanges(Collections.singletonList(
                RestTfvcIdeCheckinInput.FileChange.edit(Path.of(localRoot, "file.txt"))));
    assertTrue(result.isKnown(), "active mapping should resolve when inactive sibling shares local root");
    assertEquals(1, result.getMappings().size(), "only active mapping should be returned");
    assertEquals("$/ActiveProject", result.getMappings().get(0).getServerPath(), "active mapping server path");
  }

  private static void testLocalValidationUsesProvider() throws Exception {
    Path root = Files.createTempDirectory("tfvc-rest-map-ui");
    RestTfvcWorkspaceMapping mapping =
        mapping("https://dev.azure.test/org", "ws", "$/Project", root.toString(), true);
    RestTfvcWorkspaceMappingValidationResult result =
        RestTfvcWorkspaceMappingValidator.validateLocally(Collections.singletonList(mapping), mapping);
    assertTrue(result.isValid(), "local validation succeeds through provider");
  }

  private static void testLocalValidationRejectsMissingAndFileRoots() throws Exception {
    Path root = Files.createTempDirectory("tfvc-rest-map-ui-missing");
    Path missing = root.resolve("missing");
    RestTfvcWorkspaceMapping missingMapping =
        mapping("https://dev.azure.test/org", "ws", "$/Project", missing.toString(), true);
    RestTfvcWorkspaceMappingValidationResult missingResult =
        RestTfvcWorkspaceMappingValidator.validateLocally(Collections.singletonList(missingMapping), missingMapping);
    assertFalse(missingResult.isValid(), "local validation rejects missing root");

    Path fileRoot = Files.createTempFile("tfvc-rest-map-ui-file", ".txt");
    RestTfvcWorkspaceMapping fileMapping =
        mapping("https://dev.azure.test/org", "ws", "$/Project", fileRoot.toString(), true);
    RestTfvcWorkspaceMappingValidationResult fileResult =
        RestTfvcWorkspaceMappingValidator.validateLocally(Collections.singletonList(fileMapping), fileMapping);
    assertFalse(fileResult.isValid(), "local validation rejects file root");
  }

  private static void testUiSourceAvoidsOldSdkMarkers() throws Exception {
    String combined = read("src/main/java/org/jetbrains/tfsIntegration/ui/RestTfvcWorkspaceMappingDialog.java")
        + read("src/main/java/org/jetbrains/tfsIntegration/ui/RestTfvcWorkspaceMappingForm.java")
        + read("src/main/java/org/jetbrains/tfsIntegration/ui/RestTfvcWorkspaceMappingEditorDialog.java")
        + read("src/main/java/org/jetbrains/tfsIntegration/ui/RestTfvcWorkspaceMappingTableModel.java")
        + read("src/main/java/org/jetbrains/tfsIntegration/ui/RestTfvcWorkspaceMappingValidator.java")
        + read("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcWorkspaceMappingStore.java");
    for (String forbidden : Arrays.asList(
        "Workstation",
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
        "createChangeset")) {
      assertFalse(combined.contains(forbidden), "forbidden marker present: " + forbidden);
    }
    assertTrue(combined.contains("RestTfvcLocalServerPathMappingProvider"), "local validation uses provider");
  }

  private static void testManagerUiValidatesAndRefreshesAfterMappingSave() throws Exception {
    String managerDialog = read("src/main/java/org/jetbrains/tfsIntegration/ui/RestTfsServerManagerDialog.java");
    assertTrue(managerDialog.contains("form.validateMappings()"),
        "TFS server manager dialog should validate all explicit mappings before saving");
    String managerForm = read("src/main/java/org/jetbrains/tfsIntegration/ui/RestTfsServerManagerForm.java");
      assertTrue(managerForm.contains("RestTfvcWorkspaceMappingValidator.validateMappings(candidate)"),
          "TFS server manager add/edit path should reject duplicate or ambiguous active mappings");
      assertTrue(managerForm.contains("deactivateActiveLocalRootConflicts"),
          "TFS server manager add/edit path should repair stale active local-root conflicts before saving");
      String managerUi = read("src/main/java/org/jetbrains/tfsIntegration/ui/TfsWorkspaceManagerUi.java");
    assertTrue(managerUi.contains("getMethod(\"markEverythingDirty\""),
        "saving mappings from Manage should try guarded TfsFileUtil refresh when available");
    assertTrue(managerUi.contains("VcsDirtyScopeManager.getInstance(project).markEverythingDirty()"),
        "saving mappings from Manage should refresh Local Changes mapping state");
      String configurable = read("src/main/java/org/jetbrains/tfsIntegration/core/TFSProjectConfigurable.java");
      assertTrue(configurable.contains("RestTfvcWorkspaceMappingValidator.validateMappings(mappings)"),
          "Settings apply should reject invalid explicit mappings before saving");
      assertTrue(configurable.contains("TfsFileUtil.markEverythingDirty(this.myProject)"),
          "saving mappings from Settings should refresh Local Changes mapping state");
    assertTrue(configurable.contains("mappingsChanged"),
        "Settings should mark dirty only when explicit mappings changed");
  }

  private static void testProjectConfigurableUsesCompactTopAlignedLayout() throws Exception {
    String source = read("src/main/java/org/jetbrains/tfsIntegration/ui/ProjectConfigurableForm.java");
    assertTrue(source.contains("root.add(center, BorderLayout.NORTH)"),
        "TFS settings form should be compact and top-aligned like other VCS settings pages");
    assertTrue(source.contains("center.add(south)"),
        "reset-password button should stay in the compact vertical settings stack");
    assertFalse(source.contains("root.add(center, BorderLayout.CENTER)"),
        "TFS settings form must not stretch GridLayout rows across the whole settings panel");
    assertTrue(source.contains("Local Changes, Repository, and REST check-in paths"),
        "settings copy should explain the current explicit mapping consumers");
    assertFalse(source.contains("used only for REST dry-run"),
        "settings copy must not hide Local Changes/Repository mapping fallback usage");
      String mappingFormSource = read("src/main/java/org/jetbrains/tfsIntegration/ui/RestTfvcWorkspaceMappingForm.java");
      assertTrue(mappingFormSource.contains("Local Changes, Repository, and REST check-in"),
          "mapping form copy should explain the current explicit mapping consumers");
      assertTrue(mappingFormSource.contains("Deactivate duplicates"),
          "mapping form should expose stale duplicate repair");
      assertFalse(mappingFormSource.contains("used only for REST dry-run"),
        "mapping form copy must not hide Local Changes/Repository mapping fallback usage");
  }

  private static RestTfvcWorkspaceMapping mapping(String serverUri,
                                                  String workspaceName,
                                                  String serverPath,
                                                  String localPath,
                                                  boolean active) {
    return new RestTfvcWorkspaceMapping(serverUri, workspaceName, serverPath, localPath, active);
  }

  public static final class FakeConfigurationBean {
    public List<RestTfvcWorkspaceMapping> REST_CHECKIN_MAPPINGS =
        new java.util.ArrayList<RestTfvcWorkspaceMapping>();
  }

  private static String read(String path) throws Exception {
    return new String(Files.readAllBytes(Path.of(path)), StandardCharsets.UTF_8);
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
