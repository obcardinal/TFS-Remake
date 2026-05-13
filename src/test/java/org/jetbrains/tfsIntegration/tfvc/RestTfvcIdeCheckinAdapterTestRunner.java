package org.jetbrains.tfsIntegration.tfvc;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class RestTfvcIdeCheckinAdapterTestRunner {
  private RestTfvcIdeCheckinAdapterTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    testDisabledFeatureGateRefuses();
    testEnabledDryRunBuildsRequestWithoutMutation();
    testDryRunWinsOverLiveGate();
    testFeatureGateForceDryRunBlocksLiveExecution();
    testAdapterForcedDryRunBlocksLiveEquivalentGate();
    testForceDryRunDoesNotEnableDisabledGate();
    testLiveGateCallsCreateOnlyForSupportedInput();
    testAddDryRunBuildsAddRequest();
    testUnsupportedChangeTypesAndMultipleWorkspacesAreRejected();
    testMissingMappingAndOutsideMappingAreRejected();
    testPolicyNotesWorkItemsAndConflictsAreRejected();
    testAllMetadataIsValidatedBeforeContentRead();
    testNonUtf8ContentIsRejectedBeforeMutation();
    testExplicitWindows1252ContentUsesEncodingMetadata();
    testServerPathMappingIsCorrect();
    testSystemPropertyGateParsing();
    testAdapterSourceAvoidsLegacyMarkers();
    System.out.println("All REST TFVC IDE check-in adapter tests passed");
  }

  private static void testDisabledFeatureGateRefuses() throws Exception {
    CapturingClient client = new CapturingClient(success(1));
    RestTfvcIdeCheckinResult result = adapter(false, false, true, client).run(validInput(writeTempFile("x")));
    assertEquals(RestTfvcIdeCheckinResult.Kind.UNSUPPORTED, result.getKind(), "disabled kind");
    assertEquals(RestTfvcIdeCheckinResult.UnsupportedReason.DISABLED_BY_GATE, result.getReason(), "disabled reason");
    assertEquals(0, client.createCalls, "disabled no mutation");
  }

  private static void testEnabledDryRunBuildsRequestWithoutMutation() throws Exception {
    CapturingClient client = new CapturingClient(success(1));
    RestTfvcIdeCheckinResult result = adapter(true, false, true, client).run(validInput(writeTempFile("hello")));
    assertEquals(RestTfvcIdeCheckinResult.Kind.DRY_RUN, result.getKind(), "dry-run kind");
    assertTrue(result.getRequest() != null, "dry-run request built");
    assertEquals(1, result.getRequest().getChanges().size(), "dry-run change count");
    assertEquals(0, client.createCalls, "dry-run no mutation");
  }

  private static void testDryRunWinsOverLiveGate() throws Exception {
    CapturingClient client = new CapturingClient(success(1));
    RestTfvcIdeCheckinResult result = adapter(true, true, true, client).run(validInput(writeTempFile("hello")));
    assertEquals(RestTfvcIdeCheckinResult.Kind.DRY_RUN, result.getKind(), "explicit dry-run kind");
    assertEquals(0, client.createCalls, "explicit dry-run no mutation");
  }

  private static void testFeatureGateForceDryRunBlocksLiveExecution() {
    RestTfvcCheckinFeatureGate gate = new RestTfvcCheckinFeatureGate(true, true, false).forceDryRun();
    assertTrue(gate.isEnabled(), "force dry-run keeps enabled");
    assertTrue(gate.isLive(), "force dry-run keeps live flag visible");
    assertTrue(gate.isDryRun(), "force dry-run sets dry-run");
    assertTrue(!gate.shouldExecuteLive(), "force dry-run blocks live execution");
  }

  private static void testAdapterForcedDryRunBlocksLiveEquivalentGate() throws Exception {
    CapturingClient client = new CapturingClient(success(1));
    RestTfvcIdeCheckinResult result = new RestTfvcIdeCheckinAdapter(
        new RestTfvcCheckinFeatureGate(true, true, false).forceDryRun(),
        new RestTfvcCheckinService(client)).run(validInput(writeTempFile("hello")));
    assertEquals(RestTfvcIdeCheckinResult.Kind.DRY_RUN, result.getKind(), "forced dry-run kind");
    assertEquals(0, client.createCalls, "forced dry-run no mutation");
  }

  private static void testForceDryRunDoesNotEnableDisabledGate() throws Exception {
    CapturingClient client = new CapturingClient(success(1));
    RestTfvcIdeCheckinResult result = new RestTfvcIdeCheckinAdapter(
        new RestTfvcCheckinFeatureGate(false, true, false).forceDryRun(),
        new RestTfvcCheckinService(client)).run(validInput(writeTempFile("hello")));
    assertEquals(RestTfvcIdeCheckinResult.Kind.UNSUPPORTED, result.getKind(), "disabled forced dry-run kind");
    assertEquals(RestTfvcIdeCheckinResult.UnsupportedReason.DISABLED_BY_GATE, result.getReason(), "disabled forced dry-run reason");
    assertEquals(0, client.createCalls, "disabled forced dry-run no mutation");
  }

  private static void testLiveGateCallsCreateOnlyForSupportedInput() throws Exception {
    CapturingClient client = new CapturingClient(success(444));
    RestTfvcIdeCheckinResult result = adapter(true, true, false, client).run(validInput(writeTempFile("hello")));
    assertEquals(RestTfvcIdeCheckinResult.Kind.SUCCESS, result.getKind(), "live success kind");
    assertEquals(444, result.getChangesetId(), "created changeset id");
    assertEquals(1, client.createCalls, "live create calls");
    Map<String, Object> payload = client.lastRequest.toJsonObject();
    List<Object> changes = Json.asList(payload.get("changes"));
    assertEquals("edit", Json.asObject(changes.get(0)).get("changeType"), "payload edit type");
  }

  private static void testUnsupportedChangeTypesAndMultipleWorkspacesAreRejected() throws Exception {
    CapturingClient client = new CapturingClient(success(1));
    Path root = tempRoot();
    RestTfvcIdeCheckinInput multiple = RestTfvcIdeCheckinInput.builder("commit")
        .addMapping(mapping("ws1", "$/P1", root.toString()))
        .addMapping(mapping("ws2", "$/P2", root.resolve("nested").toString()))
        .addChange(RestTfvcIdeCheckinInput.FileChange.edit(writeTempFile("x")))
        .build();
    RestTfvcIdeCheckinResult multipleResult = adapter(true, true, false, client).run(multiple);
    assertEquals(RestTfvcIdeCheckinResult.UnsupportedReason.MULTIPLE_WORKSPACES, multipleResult.getReason(), "multiple workspace rejected");
    assertEquals(0, client.createCalls, "multiple workspace no mutation");

    RestTfvcIdeCheckinInput delete = RestTfvcIdeCheckinInput.builder("commit")
        .addMapping(mapping("ws", "$/Project", root.toString()))
        .addChange(RestTfvcIdeCheckinInput.FileChange.of(RestTfvcIdeCheckinInput.ChangeKind.DELETE, root.resolve("old.txt")))
        .build();
    RestTfvcIdeCheckinResult deleteResult = adapter(true, true, false, client).run(delete);
    assertEquals(RestTfvcIdeCheckinResult.UnsupportedReason.UNSUPPORTED_CHANGE_TYPE, deleteResult.getReason(), "delete rejected");
    assertEquals(0, client.createCalls, "delete no mutation");
  }

  private static void testAddDryRunBuildsAddRequest() throws Exception {
    Path root = tempRoot();
    Path file = root.resolve("new.txt");
    Files.write(file, "new".getBytes(StandardCharsets.UTF_8));
    CapturingClient client = new CapturingClient(success(445));
    RestTfvcIdeCheckinResult result = adapter(true, false, true, client).run(RestTfvcIdeCheckinInput.builder("commit")
        .addMapping(mapping("ws", "$/Project", root.toString()))
        .addChange(RestTfvcIdeCheckinInput.FileChange.of(RestTfvcIdeCheckinInput.ChangeKind.ADD, file))
        .build());
    assertEquals(RestTfvcIdeCheckinResult.Kind.DRY_RUN, result.getKind(), "add dry-run kind");
    assertEquals(RestTfvcCheckinChange.Kind.ADD, result.getRequest().getChanges().get(0).getKind(), "request add kind");
    assertEquals("$/Project/new.txt", result.getRequest().getChanges().get(0).getServerPath(), "add mapped server path");
    assertEquals(0, client.createCalls, "add dry-run no mutation");
  }

  private static void testMissingMappingAndOutsideMappingAreRejected() throws Exception {
    CapturingClient client = new CapturingClient(success(1));
    RestTfvcIdeCheckinInput noMapping = RestTfvcIdeCheckinInput.builder("commit")
        .addChange(RestTfvcIdeCheckinInput.FileChange.edit(writeTempFile("x")))
        .build();
    RestTfvcIdeCheckinResult missing = adapter(true, true, false, client).run(noMapping);
    assertEquals(RestTfvcIdeCheckinResult.UnsupportedReason.NO_SAFE_MAPPING, missing.getReason(), "no mapping rejected");

    Path file = writeTempFile("x");
    RestTfvcIdeCheckinInput outside = RestTfvcIdeCheckinInput.builder("commit")
        .addMapping(mapping("ws", "$/Project", tempRoot().resolve("other").toString()))
        .addChange(RestTfvcIdeCheckinInput.FileChange.edit(file))
        .build();
    RestTfvcIdeCheckinResult outsideResult = adapter(true, true, false, client).run(outside);
    assertEquals(RestTfvcIdeCheckinResult.UnsupportedReason.FILE_OUTSIDE_MAPPING, outsideResult.getReason(), "outside mapping rejected");
    assertEquals(0, client.createCalls, "mapping failures no mutation");
  }

  private static void testPolicyNotesWorkItemsAndConflictsAreRejected() throws Exception {
    assertRejected(validInputBuilder(writeTempFile("x")).policyFailureCount(1).build(),
        RestTfvcIdeCheckinResult.UnsupportedReason.POLICY_FAILURES_PRESENT);
    assertRejected(validInputBuilder(writeTempFile("x")).requiredCheckinNoteCount(1).build(),
        RestTfvcIdeCheckinResult.UnsupportedReason.REQUIRED_CHECKIN_NOTES_PRESENT);
    assertRejected(validInputBuilder(writeTempFile("x")).checkinNoteCount(1).build(),
        RestTfvcIdeCheckinResult.UnsupportedReason.CHECKIN_NOTES_NOT_SUPPORTED);
    assertRejected(validInputBuilder(writeTempFile("x")).workItemActionCount(1).build(),
        RestTfvcIdeCheckinResult.UnsupportedReason.WORK_ITEM_ACTIONS_NOT_SUPPORTED);
    assertRejected(validInputBuilder(writeTempFile("x")).unresolvedConflictCount(1).build(),
        RestTfvcIdeCheckinResult.UnsupportedReason.UNRESOLVED_CONFLICTS_PRESENT);
  }

  private static void testAllMetadataIsValidatedBeforeContentRead() throws Exception {
    Path root = tempRoot();
    Path missingEdit = root.resolve("missing.txt");
    Path delete = root.resolve("delete.txt");
    Files.write(delete, "old".getBytes(StandardCharsets.UTF_8));
    CapturingClient client = new CapturingClient(success(1));
    RestTfvcIdeCheckinResult result = adapter(true, true, false, client).run(RestTfvcIdeCheckinInput.builder("commit")
        .addMapping(mapping("ws", "$/Project", root.toString()))
        .addChange(RestTfvcIdeCheckinInput.FileChange.edit(missingEdit))
        .addChange(RestTfvcIdeCheckinInput.FileChange.of(RestTfvcIdeCheckinInput.ChangeKind.DELETE, delete))
        .build());
    assertEquals(RestTfvcIdeCheckinResult.UnsupportedReason.UNSUPPORTED_CHANGE_TYPE, result.getReason(), "unsupported metadata wins before content read");
    assertEquals(0, client.createCalls, "metadata failure no mutation");
  }

  private static void testNonUtf8ContentIsRejectedBeforeMutation() throws Exception {
    Path root = tempRoot();
    Path file = root.resolve("bad.txt");
    Files.write(file, new byte[] {(byte) 0xc3, (byte) 0x28});
    CapturingClient client = new CapturingClient(success(1));
    RestTfvcIdeCheckinResult result = adapter(true, true, false, client).run(RestTfvcIdeCheckinInput.builder("commit")
        .addMapping(mapping("ws", "$/Project", root.toString()))
        .addChange(RestTfvcIdeCheckinInput.FileChange.edit(file))
        .build());
    assertEquals(RestTfvcIdeCheckinResult.UnsupportedReason.UNSUPPORTED_ENCODING_OR_BINARY, result.getReason(), "non-utf8 rejected");
    assertEquals(0, client.createCalls, "non-utf8 no mutation");
  }

  private static void testExplicitWindows1252ContentUsesEncodingMetadata() throws Exception {
    Path root = tempRoot();
    Path file = root.resolve("ansi.txt");
    Files.write(file, "café".getBytes(Charset.forName("windows-1252")));
    CapturingClient client = new CapturingClient(success(446));
    RestTfvcIdeCheckinResult result = adapter(true, true, false, client).run(RestTfvcIdeCheckinInput.builder("commit")
        .addMapping(mapping("ws", "$/Project", root.toString()))
        .addChange(RestTfvcIdeCheckinInput.FileChange.edit(file, 1252))
        .build());
    assertEquals(RestTfvcIdeCheckinResult.Kind.SUCCESS, result.getKind(), "windows-1252 live success kind");
    assertEquals(1252, result.getRequest().getChanges().get(0).getEncoding(), "windows-1252 request encoding");
    Map<String, Object> payload = client.lastRequest.toJsonObject();
    List<Object> changes = Json.asList(payload.get("changes"));
    Map<String, Object> item = Json.asObject(Json.asObject(changes.get(0)).get("item"));
    assertEquals(Integer.valueOf(1252), Json.asObject(item.get("contentMetadata")).get("encoding"), "windows-1252 payload encoding");
  }

  private static void testServerPathMappingIsCorrect() throws Exception {
    Path root = tempRoot();
    Path file = Files.createDirectories(root.resolve("src")).resolve("A.txt");
    Files.write(file, "hello".getBytes(StandardCharsets.UTF_8));
    CapturingClient client = new CapturingClient(success(22));
    RestTfvcIdeCheckinResult result = adapter(true, false, true, client).run(RestTfvcIdeCheckinInput.builder("commit")
        .addMapping(mapping("ws", "$/Project/Main", root.toString()))
        .addChange(RestTfvcIdeCheckinInput.FileChange.edit(file))
        .build());
    assertEquals(RestTfvcIdeCheckinResult.Kind.DRY_RUN, result.getKind(), "mapping dry-run");
    assertEquals("$/Project/Main/src/A.txt", result.getRequest().getChanges().get(0).getServerPath(), "mapped server path");
  }

  private static void testSystemPropertyGateParsing() {
    String oldEnabled = System.getProperty(RestTfvcCheckinFeatureGate.ENABLED_PROPERTY);
    String oldLive = System.getProperty(RestTfvcCheckinFeatureGate.LIVE_PROPERTY);
    String oldDryRun = System.getProperty(RestTfvcCheckinFeatureGate.DRY_RUN_PROPERTY);
    try {
      System.setProperty(RestTfvcCheckinFeatureGate.ENABLED_PROPERTY, "true");
      System.setProperty(RestTfvcCheckinFeatureGate.LIVE_PROPERTY, "true");
      System.clearProperty(RestTfvcCheckinFeatureGate.DRY_RUN_PROPERTY);
      RestTfvcCheckinFeatureGate gate = RestTfvcCheckinFeatureGate.fromEnvironment();
      assertTrue(gate.isEnabled(), "property enabled");
      assertTrue(gate.isLive(), "property live");
      assertTrue(!gate.isDryRun(), "live without dry-run executes");

      System.setProperty(RestTfvcCheckinFeatureGate.DRY_RUN_PROPERTY, "true");
      RestTfvcCheckinFeatureGate dryRun = RestTfvcCheckinFeatureGate.fromEnvironment();
      assertTrue(dryRun.isDryRun(), "dry-run property wins");
      assertTrue(!dryRun.shouldExecuteLive(), "dry-run blocks live");
    } finally {
      restoreProperty(RestTfvcCheckinFeatureGate.ENABLED_PROPERTY, oldEnabled);
      restoreProperty(RestTfvcCheckinFeatureGate.LIVE_PROPERTY, oldLive);
      restoreProperty(RestTfvcCheckinFeatureGate.DRY_RUN_PROPERTY, oldDryRun);
    }
  }

  private static void testAdapterSourceAvoidsLegacyMarkers() throws Exception {
    String[] files = {
        "src/main/java/org/jetbrains/tfsIntegration/tfvc/RestTfvcIdeCheckinAdapter.java",
        "src/main/java/org/jetbrains/tfsIntegration/tfvc/RestTfvcIdeCheckinInput.java",
        "src/main/java/org/jetbrains/tfsIntegration/tfvc/RestTfvcIdeCheckinResult.java",
        "src/main/java/org/jetbrains/tfsIntegration/tfvc/RestTfvcCheckinFeatureGate.java"
    };
    String[] forbidden = {
        "VersionControlServer.checkIn",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "com.microsoft.tfs.core",
        "com.microsoft.schemas.teamfoundation",
        "tf.exe",
        "Workstation",
        "TFSCheckinEnvironment"
    };
    for (String file : files) {
      String source = new String(Files.readAllBytes(Path.of(file)), StandardCharsets.UTF_8);
      for (String token : forbidden) {
        assertTrue(!source.contains(token), file + " contains forbidden token " + token);
      }
    }
  }

  private static void assertRejected(RestTfvcIdeCheckinInput input, RestTfvcIdeCheckinResult.UnsupportedReason reason) {
    CapturingClient client = new CapturingClient(success(1));
    RestTfvcIdeCheckinResult result = adapter(true, true, false, client).run(input);
    assertEquals(reason, result.getReason(), "unsupported reason");
    assertEquals(0, client.createCalls, "rejected input no mutation");
  }

  private static RestTfvcIdeCheckinAdapter adapter(boolean enabled, boolean live, boolean dryRun, CapturingClient client) {
    return new RestTfvcIdeCheckinAdapter(
        new RestTfvcCheckinFeatureGate(enabled, live, dryRun),
        new RestTfvcCheckinService(client));
  }

  private static RestTfvcIdeCheckinInput validInput(Path file) {
    return validInputBuilder(file).build();
  }

  private static RestTfvcIdeCheckinInput.Builder validInputBuilder(Path file) {
    return RestTfvcIdeCheckinInput.builder("commit")
        .addMapping(mapping("ws", "$/Project", file.getParent().toString()))
        .addChange(RestTfvcIdeCheckinInput.FileChange.edit(file));
  }

  private static RestTfvcIdeCheckinInput.WorkspaceMapping mapping(String workspaceName, String serverPath, String localPath) {
    return new RestTfvcIdeCheckinInput.WorkspaceMapping(workspaceName, serverPath, localPath);
  }

  private static Path tempRoot() throws IOException {
    return Files.createTempDirectory("rest-ide-checkin");
  }

  private static Path writeTempFile(String content) throws IOException {
    Path file = Files.createTempFile("rest-ide-checkin", ".txt");
    Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    return file;
  }

  private static TfvcChangeset success(int changesetId) {
    return new TfvcChangeset(
        new TfvcChangesetRef(changesetId, "commit", Instant.parse("2026-04-24T00:00:00Z"), null, null, null),
        Collections.emptyList(),
        false);
  }

  private static void restoreProperty(String name, String oldValue) {
    if (oldValue == null) {
      System.clearProperty(name);
    } else {
      System.setProperty(name, oldValue);
    }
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

  private static class CapturingClient extends EmptyClient {
    private final TfvcChangeset result;
    private int createCalls;
    private TfvcChangesetCreateRequest lastRequest;

    private CapturingClient(TfvcChangeset result) {
      this.result = result;
    }

    @Override
    public TfvcChangeset createChangeset(TfvcChangesetCreateRequest request) {
      createCalls++;
      lastRequest = request;
      return result;
    }
  }

  private static class EmptyClient implements TfvcClient {
    @Override
    public TfvcItem getItem(String path, TfvcVersionDescriptor version, boolean includeContent) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public byte[] getItemContent(String path, TfvcVersionDescriptor version) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public Page<TfvcItem> listItems(String scopePath, String recursionLevel, TfvcVersionDescriptor version, PageRequest page) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public List<TfvcItem> getItemsBatch(List<String> paths, TfvcVersionDescriptor version) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public Page<TfvcChangesetRef> listChangesets(TfvcChangesetQuery query, PageRequest page) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public TfvcChangeset getChangeset(int changesetId, int maxChangeCount, boolean includeWorkItems, boolean includeSourceRename) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public Page<TfvcChange> getChangesetChanges(int changesetId, PageRequest page) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public TfvcChangeset createChangeset(TfvcChangesetCreateRequest request) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public Page<TfvcShelveset> listShelvesets(String name, String owner, PageRequest page) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public Page<TfvcLabel> listLabels(String labelScope, String name, String owner, PageRequest page) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public Page<TfvcItem> getLabelItems(String labelId, PageRequest page) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public List<TfvcBranch> getBranches(String scopePath, boolean includeDeleted) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public TfvcShelveset getShelveset(String shelvesetId, boolean includeDetails, boolean includeWorkItems, int maxChangeCount) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public Page<TfvcChange> getShelvesetChanges(String shelvesetId, PageRequest page) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public List<TfvcWorkItem> getShelvesetWorkItems(String shelvesetId) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public TfvcCapabilities getCapabilities() {
      return TfvcCapabilities.restDefaults();
    }
  }
}
