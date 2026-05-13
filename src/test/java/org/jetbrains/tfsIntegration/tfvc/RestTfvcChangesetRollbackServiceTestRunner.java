package org.jetbrains.tfsIntegration.tfvc;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class RestTfvcChangesetRollbackServiceTestRunner {
  private RestTfvcChangesetRollbackServiceTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    testEditRollbackBuildsBase64EditPayload();
    testAddRollbackBuildsDeletePayload();
    testDeleteRollbackBuildsAddPayload();
    testRenameRollbackIsUnsupportedBeforeCreate();
    testDeleteRollbackRefusesWhenDeletedPathHasLaterHistory();
    testLargeChangesetIsRefusedBeforeCreate();
    testPagedChangesAreLoaded();
    testEmbeddedChangesFallbackWhenChangesEndpointUnsupported();
    testTruncatedEmbeddedChangesFallbackIsRefusedBeforeCreate();
    testRollbackBuilderRequiresPositiveVersions();
    testStaleLatestVersionRefusesBeforeCreate();
    testUnsupportedFolderAndBranchRefuseBeforeCreate();
    testHttpDiagnosticsAreRedacted();
    testSourceServerItemStringIsParsed();
    testSelectedPathAvoidsLegacyMarkers();
    System.out.println("All REST TFVC changeset rollback service tests passed");
  }

  private static void testEditRollbackBuildsBase64EditPayload() throws Exception {
    CapturingClient client = new CapturingClient();
    client.changes.add(change("edit", item("$/P/A.txt", 10, false, 1252), null));
    client.latest.put("$/P/A.txt", item("$/P/A.txt", 10, false, 1252));
    client.previous.put("$/P/A.txt@10", item("$/P/A.txt", 9, false, 1252));
    client.previousContent.put("$/P/A.txt@10", "old text".getBytes(StandardCharsets.UTF_8));

    RestTfvcChangesetRollbackResult result = new RestTfvcChangesetRollbackService(client).rollback(10, null);

    assertEquals(RestTfvcChangesetRollbackResult.Kind.SUCCESS, result.getKind(), "edit rollback kind");
    assertEquals(1, client.createCalls, "edit create calls");
    Map<String, Object> payload = client.lastRequest.toJsonObject();
    assertEquals("Rollback changeset 10 via TFS Remake", payload.get("comment"), "default rollback comment");
    Map<String, Object> rollbackChange = firstChange(payload);
    assertEquals("edit", rollbackChange.get("changeType"), "edit rollback change type");
    Map<String, Object> item = Json.asObject(rollbackChange.get("item"));
    assertEquals("$/P/A.txt", item.get("path"), "edit path");
    assertEquals(Integer.valueOf(10), item.get("version"), "edit version");
    assertEquals(Integer.valueOf(1252), Json.asObject(item.get("contentMetadata")).get("encoding"), "edit encoding");
    assertEquals("base64Encoded", Json.asObject(rollbackChange.get("newContent")).get("contentType"), "edit content type");
    assertEquals("b2xkIHRleHQ=", Json.asObject(rollbackChange.get("newContent")).get("content"), "edit base64 content");
  }

  private static void testAddRollbackBuildsDeletePayload() {
    CapturingClient client = new CapturingClient();
    client.changes.add(change("add, edit, encoding", item("$/P/New.txt", 11, false, 65001), null));
    client.latest.put("$/P/New.txt", item("$/P/New.txt", 11, false, 65001));

    RestTfvcChangesetRollbackResult result = new RestTfvcChangesetRollbackService(client).rollback(11, "Undo add");

    assertEquals(RestTfvcChangesetRollbackResult.Kind.SUCCESS, result.getKind(), "add rollback kind");
    Map<String, Object> rollbackChange = firstChange(client.lastRequest.toJsonObject());
    assertEquals("delete", rollbackChange.get("changeType"), "add inverse delete type");
    assertEquals("$/P/New.txt", Json.asObject(rollbackChange.get("item")).get("path"), "delete path");
    assertEquals(Integer.valueOf(11), Json.asObject(rollbackChange.get("item")).get("version"), "delete version");
    assertTrue(!rollbackChange.containsKey("newContent"), "delete rollback must not include content");
  }

  private static void testDeleteRollbackBuildsAddPayload() {
    CapturingClient client = new CapturingClient();
    client.changes.add(change("delete", item("$/P/Deleted.txt", 12, false, 65001), null));
    client.previous.put("$/P/Deleted.txt@12", item("$/P/Deleted.txt", 11, false, 65001));
    client.previousContent.put("$/P/Deleted.txt@12", "restored".getBytes(StandardCharsets.UTF_8));

    RestTfvcChangesetRollbackResult result = new RestTfvcChangesetRollbackService(client).rollback(12, "Undo delete");

    assertEquals(RestTfvcChangesetRollbackResult.Kind.SUCCESS, result.getKind(), "delete rollback kind");
    Map<String, Object> rollbackChange = firstChange(client.lastRequest.toJsonObject());
    assertEquals("add", rollbackChange.get("changeType"), "delete inverse add type");
    assertEquals("$/P/Deleted.txt", Json.asObject(rollbackChange.get("item")).get("path"), "add path");
    assertEquals("cmVzdG9yZWQ=", Json.asObject(rollbackChange.get("newContent")).get("content"), "add base64 content");
    assertEquals("base64Encoded", Json.asObject(rollbackChange.get("newContent")).get("contentType"), "add content type");
  }

  private static void testRenameRollbackIsUnsupportedBeforeCreate() {
    CapturingClient client = new CapturingClient();
    client.changes.add(change("rename", item("$/P/NewName.txt", 13, false, 65001), item("$/P/OldName.txt", 12, false, 65001)));
    client.latest.put("$/P/NewName.txt", item("$/P/NewName.txt", 13, false, 65001));

    RestTfvcChangesetRollbackResult result = new RestTfvcChangesetRollbackService(client).rollback(13, "Undo rename");

    assertEquals(RestTfvcChangesetRollbackResult.Kind.UNSUPPORTED, result.getKind(), "rename rollback kind");
    assertEquals(0, client.createCalls, "rename create calls");
    assertContains(result.getMessage(), "blocks rename rollback", "rename unsupported message");
  }

  private static void testDeleteRollbackRefusesWhenDeletedPathHasLaterHistory() {
    CapturingClient client = new CapturingClient();
    client.changes.add(change("delete", item("$/P/DeletedAgain.txt", 30, false, 65001), null));
    client.laterHistory.add(new TfvcChangesetRef(
        31,
        "newer delete",
        Instant.parse("2026-04-28T01:00:00Z"),
        null,
        null,
        null));
    client.previous.put("$/P/DeletedAgain.txt@30", item("$/P/DeletedAgain.txt", 29, false, 65001));
    client.previousContent.put("$/P/DeletedAgain.txt@30", "old".getBytes(StandardCharsets.UTF_8));

    RestTfvcChangesetRollbackResult result = new RestTfvcChangesetRollbackService(client).rollback(30, "Undo delete");

    assertEquals(RestTfvcChangesetRollbackResult.Kind.STALE_TARGET, result.getKind(), "later history stale kind");
    assertEquals(0, client.createCalls, "later history create calls");
    assertEquals(1, client.listChangesetsCalls, "later history check calls");
    assertContains(result.getMessage(), "newer history", "later history message");
  }

  private static void testLargeChangesetIsRefusedBeforeCreate() {
    CapturingClient client = new CapturingClient();
    for (int i = 0; i < 501; i++) {
      client.changes.add(change("add", item("$/P/Large" + i + ".txt", 40, false, 65001), null));
    }

    RestTfvcChangesetRollbackResult result = new RestTfvcChangesetRollbackService(client).rollback(40, "Too large");

    assertEquals(RestTfvcChangesetRollbackResult.Kind.VALIDATION_ERROR, result.getKind(), "large changeset kind");
    assertEquals(0, client.createCalls, "large changeset create calls");
    assertContains(result.getMessage(), "at most 500", "large changeset message");
  }

  private static void testPagedChangesAreLoaded() {
    CapturingClient client = new CapturingClient();
    for (int i = 0; i < 101; i++) {
      String path = "$/P/Paged" + i + ".txt";
      client.changes.add(change("add", item(path, 41, false, 65001), null));
      client.latest.put(path, item(path, 41, false, 65001));
    }

    RestTfvcChangesetRollbackResult result = new RestTfvcChangesetRollbackService(client).rollback(41, "Undo paged add");

    assertEquals(RestTfvcChangesetRollbackResult.Kind.SUCCESS, result.getKind(), "paged rollback kind");
    assertEquals(1, client.createCalls, "paged create calls");
    assertEquals(101, Json.asList(client.lastRequest.toJsonObject().get("changes")).size(), "paged inverse change count");
    assertEquals(2, client.getChangesetChangesCalls, "paged source load calls");
  }

  private static void testEmbeddedChangesFallbackWhenChangesEndpointUnsupported() {
    CapturingClient client = new CapturingClient();
    client.changesEndpointUnsupported = true;
    client.embeddedChanges.add(change("add", item("$/P/Embedded.txt", 42, false, 65001), null));
    client.latest.put("$/P/Embedded.txt", item("$/P/Embedded.txt", 42, false, 65001));

    RestTfvcChangesetRollbackResult result = new RestTfvcChangesetRollbackService(client).rollback(42, "Undo embedded add");

    assertEquals(RestTfvcChangesetRollbackResult.Kind.SUCCESS, result.getKind(), "embedded fallback rollback kind");
    assertEquals(1, client.getChangesetChangesCalls, "embedded fallback tries changed-items endpoint first");
    assertEquals(1, client.getChangesetCalls, "embedded fallback metadata call count");
    assertEquals(Integer.valueOf(501), client.lastMaxChangeCount, "embedded fallback max change count");
    assertEquals(Boolean.TRUE, client.lastIncludeSourceRename, "embedded fallback includes rename source metadata");
    assertEquals(1, client.createCalls, "embedded fallback create calls");
    Map<String, Object> rollbackChange = firstChange(client.lastRequest.toJsonObject());
    assertEquals("delete", rollbackChange.get("changeType"), "embedded add inverse delete type");
  }

  private static void testTruncatedEmbeddedChangesFallbackIsRefusedBeforeCreate() {
    CapturingClient client = new CapturingClient();
    client.changesEndpointUnsupported = true;
    client.embeddedHasMoreChanges = true;
    client.embeddedChanges.add(change("add", item("$/P/Truncated.txt", 43, false, 65001), null));

    RestTfvcChangesetRollbackResult result = new RestTfvcChangesetRollbackService(client).rollback(43, "Undo truncated");

    assertEquals(RestTfvcChangesetRollbackResult.Kind.VALIDATION_ERROR, result.getKind(), "truncated embedded kind");
    assertEquals(1, client.getChangesetChangesCalls, "truncated embedded changed-items attempt");
    assertEquals(1, client.getChangesetCalls, "truncated embedded metadata call");
    assertEquals(0, client.createCalls, "truncated embedded create calls");
    assertContains(result.getMessage(), "at most 500", "truncated embedded message");
  }

  private static void testRollbackBuilderRequiresPositiveVersions() {
    boolean deleteRejected = false;
    try {
      TfvcChangesetCreateRequest.builder("rollback").delete("$/P/A.txt", 0);
    } catch (IllegalArgumentException e) {
      deleteRejected = true;
    }
    assertTrue(deleteRejected, "delete rollback builder must reject missing item version");

    boolean editRejected = false;
    try {
      TfvcChangesetCreateRequest.builder("rollback").editBase64("$/P/A.txt", new byte[] {1}, 65001, 0);
    } catch (IllegalArgumentException e) {
      editRejected = true;
    }
    assertTrue(editRejected, "edit rollback builder must reject missing item version");
  }

  private static void testStaleLatestVersionRefusesBeforeCreate() {
    CapturingClient client = new CapturingClient();
    client.changes.add(change("edit", item("$/P/A.txt", 10, false, 65001), null));
    client.latest.put("$/P/A.txt", item("$/P/A.txt", 14, false, 65001));

    RestTfvcChangesetRollbackResult result = new RestTfvcChangesetRollbackService(client).rollback(10, null);

    assertEquals(RestTfvcChangesetRollbackResult.Kind.STALE_TARGET, result.getKind(), "stale result");
    assertEquals(0, client.createCalls, "stale create calls");
    assertContains(result.getMessage(), "newer changes", "stale message");
  }

  private static void testUnsupportedFolderAndBranchRefuseBeforeCreate() {
    CapturingClient folderClient = new CapturingClient();
    folderClient.changes.add(change("edit", item("$/P/Folder", 20, true, null), null));
    RestTfvcChangesetRollbackResult folder = new RestTfvcChangesetRollbackService(folderClient).rollback(20, null);
    assertEquals(RestTfvcChangesetRollbackResult.Kind.UNSUPPORTED, folder.getKind(), "folder unsupported");
    assertEquals(0, folderClient.createCalls, "folder create calls");

    CapturingClient branchClient = new CapturingClient();
    branchClient.changes.add(change("branch", item("$/P/Branched.txt", 21, false, 65001), null));
    RestTfvcChangesetRollbackResult branch = new RestTfvcChangesetRollbackService(branchClient).rollback(21, null);
    assertEquals(RestTfvcChangesetRollbackResult.Kind.UNSUPPORTED, branch.getKind(), "branch unsupported");
    assertEquals(0, branchClient.createCalls, "branch create calls");
  }

  private static void testHttpDiagnosticsAreRedacted() {
    CapturingClient client = new CapturingClient();
    client.failure = new TfvcHttpException(401, URI.create("https://dev.azure.com/org/_apis/tfvc/changesets?token=secret"),
        "{\"Authorization\":\"Bearer abc\",\"password\":\"hunter2\"}");

    RestTfvcChangesetRollbackResult result = new RestTfvcChangesetRollbackService(client).rollback(22, null);

    assertEquals(RestTfvcChangesetRollbackResult.Kind.AUTHENTICATION_FAILED, result.getKind(), "auth kind");
    assertTrue(!result.getDiagnostic().contains("abc"), "bearer token redacted");
    assertTrue(!result.getDiagnostic().contains("hunter2"), "password redacted");
  }

  private static void testSourceServerItemStringIsParsed() {
    Map<String, Object> source = new HashMap<String, Object>();
    source.put("changeType", "rename");
    source.put("sourceServerItem", "$/P/Old.txt");
    Map<String, Object> item = new HashMap<String, Object>();
    item.put("path", "$/P/New.txt");
    source.put("item", item);

    TfvcChange change = TfvcChange.fromJson(source);

    assertEquals("$/P/Old.txt", change.getSourceServerItem().getPath(), "string sourceServerItem path");
  }

  private static void testSelectedPathAvoidsLegacyMarkers() throws Exception {
    String[] classes = {
        "src/main/java/org/jetbrains/tfsIntegration/tfvc/RestTfvcChangesetRollbackService.java",
        "src/main/java/org/jetbrains/tfsIntegration/tfvc/RestTfvcChangesetRollbackResult.java",
        "src/main/java/org/jetbrains/tfsIntegration/tfvc/TfvcChangesetCreateRequest.java",
        "src/main/java/org/jetbrains/tfsIntegration/tfvc/TfvcChange.java",
        "src/main/java/org/jetbrains/tfsIntegration/actions/RestRollbackChangesetAction.java"
    };
    String[] forbidden = {
        "com.microsoft.tfs",
        "com.microsoft.schemas.teamfoundation",
        "VersionControlServer",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "Workstation",
        "tf.exe"
    };
    for (String path : classes) {
      String source = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(path)), StandardCharsets.UTF_8);
      for (String token : forbidden) {
        assertTrue(!source.contains(token), path + " contains forbidden token " + token);
      }
    }
  }

  private static Map<String, Object> firstChange(Map<String, Object> payload) {
    return Json.asObject(Json.asList(payload.get("changes")).get(0));
  }

  private static TfvcChange change(String changeType, TfvcItem item, TfvcItem source) {
    return new TfvcChange(item, changeType, source);
  }

  private static TfvcItem item(String path, int version, boolean folder, Integer encoding) {
    return new TfvcItem(null, version, path, folder, null, null, encoding, null, null);
  }

  private static TfvcChangeset success(int changesetId, String comment) {
    return new TfvcChangeset(
        new TfvcChangesetRef(changesetId, comment, Instant.parse("2026-04-28T00:00:00Z"), null, null, null),
        Collections.<TfvcChange>emptyList(),
        false);
  }

  private static TfvcChangeset changeset(int changesetId, List<TfvcChange> changes, boolean hasMoreChanges) {
    return new TfvcChangeset(
        new TfvcChangesetRef(changesetId, "metadata", Instant.parse("2026-04-28T00:00:00Z"), null, null, null),
        changes,
        hasMoreChanges);
  }

  private static String key(String path, TfvcVersionDescriptor version) {
    Map<String, String> params = version == null
        ? Collections.<String, String>emptyMap()
        : version.toQueryParameters();
    String id = params.get("versionDescriptor.version");
    String option = params.get("versionDescriptor.versionOption");
    if ("Previous".equals(option)) {
      return path + "@" + id;
    }
    return path;
  }

  private static final class CapturingClient implements TfvcClient {
    private final List<TfvcChange> changes = new ArrayList<TfvcChange>();
    private final List<TfvcChange> embeddedChanges = new ArrayList<TfvcChange>();
    private final List<TfvcChangesetRef> laterHistory = new ArrayList<TfvcChangesetRef>();
    private final Map<String, TfvcItem> latest = new HashMap<String, TfvcItem>();
    private final Map<String, TfvcItem> previous = new HashMap<String, TfvcItem>();
    private final Map<String, byte[]> previousContent = new HashMap<String, byte[]>();
    private TfvcException failure;
    private boolean changesEndpointUnsupported;
    private boolean embeddedHasMoreChanges;
    private TfvcChangesetCreateRequest lastRequest;
    private int createCalls;
    private int getChangesetChangesCalls;
    private int getChangesetCalls;
    private int listChangesetsCalls;
    private Integer lastMaxChangeCount;
    private Boolean lastIncludeSourceRename;

    @Override
    public TfvcItem getItem(String path, TfvcVersionDescriptor version, boolean includeContent) throws TfvcException {
      if (failure != null) {
        throw failure;
      }
      String key = key(path, version);
      TfvcItem item = previous.containsKey(key) ? previous.get(key) : latest.get(path);
      if (item == null) {
        throw new TfvcHttpException(404, URI.create("https://dev.azure.com/org/_apis/tfvc/items"), "not found");
      }
      return item;
    }

    @Override
    public byte[] getItemContent(String path, TfvcVersionDescriptor version) throws TfvcException {
      byte[] content = previousContent.get(key(path, version));
      if (content == null) {
        throw new TfvcHttpException(404, URI.create("https://dev.azure.com/org/_apis/tfvc/items"), "not found");
      }
      return content;
    }

    @Override
    public Page<TfvcChange> getChangesetChanges(int changesetId, PageRequest page) throws TfvcException {
      if (failure != null) {
        throw failure;
      }
      getChangesetChangesCalls++;
      if (changesEndpointUnsupported) {
        throw new TfvcUnsupportedOperationException("TFVC changeset changes REST endpoint is not supported by this server.");
      }
      return page(changes, page);
    }

    @Override
    public TfvcChangeset createChangeset(TfvcChangesetCreateRequest request) throws TfvcException {
      if (failure != null) {
        throw failure;
      }
      createCalls++;
      lastRequest = request;
      return success(9000 + createCalls, "rollback");
    }

    @Override
    public Page<TfvcItem> listItems(String scopePath, String recursionLevel, TfvcVersionDescriptor version, PageRequest page) {
      throw new UnsupportedOperationException();
    }

    @Override
    public List<TfvcItem> getItemsBatch(List<String> paths, TfvcVersionDescriptor version) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Page<TfvcChangesetRef> listChangesets(TfvcChangesetQuery query, PageRequest page) {
      listChangesetsCalls++;
      return page(laterHistory, page);
    }

    @Override
    public TfvcChangeset getChangeset(int changesetId, int maxChangeCount, boolean includeWorkItems, boolean includeSourceRename)
        throws TfvcException {
      if (failure != null) {
        throw failure;
      }
      getChangesetCalls++;
      lastMaxChangeCount = Integer.valueOf(maxChangeCount);
      lastIncludeSourceRename = Boolean.valueOf(includeSourceRename);
      return changeset(changesetId, embeddedChanges, embeddedHasMoreChanges);
    }

    @Override
    public Page<TfvcShelveset> listShelvesets(String name, String owner, PageRequest page) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Page<TfvcLabel> listLabels(String labelScope, String name, String owner, PageRequest page) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Page<TfvcItem> getLabelItems(String labelId, PageRequest page) {
      throw new UnsupportedOperationException();
    }

    @Override
    public List<TfvcBranch> getBranches(String scopePath, boolean includeDeleted) {
      throw new UnsupportedOperationException();
    }

    @Override
    public TfvcShelveset getShelveset(String shelvesetId, boolean includeDetails, boolean includeWorkItems, int maxChangeCount) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Page<TfvcChange> getShelvesetChanges(String shelvesetId, PageRequest page) {
      throw new UnsupportedOperationException();
    }

    @Override
    public List<TfvcWorkItem> getShelvesetWorkItems(String shelvesetId) {
      throw new UnsupportedOperationException();
    }

    @Override
    public TfvcCapabilities getCapabilities() {
      return TfvcCapabilities.restDefaults();
    }

    private static <T> Page<T> page(List<T> rows, PageRequest request) {
      int start = Math.min(request.getSkip(), rows.size());
      int end = Math.min(start + request.getTop(), rows.size());
      return new Page<T>(new ArrayList<T>(rows.subList(start, end)), request, end < rows.size());
    }
  }

  private static void assertContains(String value, String expected, String message) {
    if (value == null || !value.contains(expected)) {
      throw new AssertionError(message + " missing expected text: " + expected + " in " + value);
    }
  }

  private static void assertEquals(Object expected, Object actual, String message) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      throw new AssertionError(message + " expected " + expected + " but was " + actual);
    }
  }

  private static void assertTrue(boolean value, String message) {
    if (!value) {
      throw new AssertionError(message);
    }
  }
}
