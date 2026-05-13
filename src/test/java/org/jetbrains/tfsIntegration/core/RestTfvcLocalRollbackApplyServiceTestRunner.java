package org.jetbrains.tfsIntegration.core;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.tfsIntegration.tfvc.Page;
import org.jetbrains.tfsIntegration.tfvc.PageRequest;
import org.jetbrains.tfsIntegration.tfvc.TfvcBranch;
import org.jetbrains.tfsIntegration.tfvc.TfvcCapabilities;
import org.jetbrains.tfsIntegration.tfvc.TfvcChange;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangeset;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetCreateRequest;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetQuery;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetRef;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;
import org.jetbrains.tfsIntegration.tfvc.TfvcHttpException;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;
import org.jetbrains.tfsIntegration.tfvc.TfvcLabel;
import org.jetbrains.tfsIntegration.tfvc.TfvcShelveset;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;
import org.jetbrains.tfsIntegration.tfvc.TfvcVersionDescriptor;
import org.jetbrains.tfsIntegration.tfvc.TfvcWorkItem;

public final class RestTfvcLocalRollbackApplyServiceTestRunner {
  private RestTfvcLocalRollbackApplyServiceTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    testEditWritesPreviousContentToMappedLocalFile();
    testAddRollbackDeletesMappedLocalFile();
    testEmbeddedChangesFallbackWhenChangesEndpointUnsupported();
    testTruncatedEmbeddedChangesFallbackIsRefusedWithoutMutation();
    testDeleteRollbackRecreatesMissingLocalFile();
    testUnmappedServerPathIsRefusedWithoutFileMutation();
    testRelativeMappingPathIsRefused();
    testLocalContentMismatchRefusesWithoutMutation();
    testPathTraversalIsRefused();
    testRenameRollbackIsUnsupported();
    testSelectedPathAvoidsLegacyMarkers();
    System.out.println("All REST TFVC local rollback apply tests passed");
  }

  private static void testEditWritesPreviousContentToMappedLocalFile() throws Exception {
    Path root = Files.createTempDirectory("tfvc-local-rollback-edit");
    Path file = root.resolve("A.txt");
    Files.write(file, bytes("new"));
    CapturingClient client = new CapturingClient();
    client.changes.add(change("edit", item("$/P/A.txt", 10, false), null));
    client.latest.put("$/P/A.txt", item("$/P/A.txt", 10, false));
    client.content.put(key("$/P/A.txt", TfvcVersionDescriptor.changeset(10)), bytes("new"));
    client.content.put(key("$/P/A.txt", TfvcVersionDescriptor.previousChangeset(10)), bytes("old"));

    RestTfvcLocalRollbackApplyResult result = service(client, root).apply(10);

    assertEquals(RestTfvcLocalRollbackApplyResult.Kind.SUCCESS, result.getKind(), "edit apply kind");
    assertEquals("old", text(file), "edit local content");
    assertEquals(0, client.createCalls, "edit must not create server changeset");
  }

  private static void testAddRollbackDeletesMappedLocalFile() throws Exception {
    Path root = Files.createTempDirectory("tfvc-local-rollback-add");
    Path file = root.resolve("New.txt");
    Files.write(file, bytes("new"));
    CapturingClient client = new CapturingClient();
    client.changes.add(change("add", item("$/P/New.txt", 11, false), null));
    client.latest.put("$/P/New.txt", item("$/P/New.txt", 11, false));
    client.content.put(key("$/P/New.txt", TfvcVersionDescriptor.changeset(11)), bytes("new"));

    RestTfvcLocalRollbackApplyResult result = service(client, root).apply(11);

    assertEquals(RestTfvcLocalRollbackApplyResult.Kind.SUCCESS, result.getKind(), "add apply kind");
    assertTrue(!Files.exists(file), "add rollback deletes local file");
    assertEquals(0, client.createCalls, "add rollback must not create server changeset");
  }

  private static void testEmbeddedChangesFallbackWhenChangesEndpointUnsupported() throws Exception {
    Path root = Files.createTempDirectory("tfvc-local-rollback-embedded");
    Path file = root.resolve("Embedded.txt");
    Files.write(file, bytes("new"));
    CapturingClient client = new CapturingClient();
    client.changesEndpointUnsupported = true;
    client.embeddedChanges.add(change("add", item("$/P/Embedded.txt", 41, false), null));
    client.latest.put("$/P/Embedded.txt", item("$/P/Embedded.txt", 41, false));
    client.content.put(key("$/P/Embedded.txt", TfvcVersionDescriptor.changeset(41)), bytes("new"));

    RestTfvcLocalRollbackApplyResult result = service(client, root).apply(41);

    assertEquals(RestTfvcLocalRollbackApplyResult.Kind.SUCCESS, result.getKind(), "embedded fallback local apply kind");
    assertTrue(!Files.exists(file), "embedded fallback local delete");
    assertEquals(1, client.getChangesetChangesCalls, "embedded fallback tries changed-items endpoint first");
    assertEquals(1, client.getChangesetCalls, "embedded fallback metadata call count");
    assertEquals(Integer.valueOf(501), client.lastMaxChangeCount, "embedded fallback max change count");
    assertEquals(Boolean.TRUE, client.lastIncludeSourceRename, "embedded fallback includes rename source metadata");
    assertEquals(0, client.createCalls, "embedded fallback local apply must not create server changeset");
  }

  private static void testTruncatedEmbeddedChangesFallbackIsRefusedWithoutMutation() throws Exception {
    Path root = Files.createTempDirectory("tfvc-local-rollback-truncated");
    Path file = root.resolve("Truncated.txt");
    Files.write(file, bytes("new"));
    CapturingClient client = new CapturingClient();
    client.changesEndpointUnsupported = true;
    client.embeddedHasMoreChanges = true;
    client.embeddedChanges.add(change("add", item("$/P/Truncated.txt", 42, false), null));

    RestTfvcLocalRollbackApplyResult result = service(client, root).apply(42);

    assertEquals(RestTfvcLocalRollbackApplyResult.Kind.VALIDATION_ERROR, result.getKind(), "truncated embedded local apply kind");
    assertEquals("new", text(file), "truncated embedded must not mutate local file");
    assertEquals(1, client.getChangesetChangesCalls, "truncated embedded changed-items attempt");
    assertEquals(1, client.getChangesetCalls, "truncated embedded metadata call");
    assertEquals(0, client.createCalls, "truncated embedded must not create server changeset");
  }

  private static void testDeleteRollbackRecreatesMissingLocalFile() throws Exception {
    Path root = Files.createTempDirectory("tfvc-local-rollback-delete");
    Path file = root.resolve("dir").resolve("Deleted.txt");
    CapturingClient client = new CapturingClient();
    client.changes.add(change("delete", item("$/P/dir/Deleted.txt", 12, false), null));
    client.content.put(key("$/P/dir/Deleted.txt", TfvcVersionDescriptor.previousChangeset(12)), bytes("restored"));

    RestTfvcLocalRollbackApplyResult result = service(client, root).apply(12);

    assertEquals(RestTfvcLocalRollbackApplyResult.Kind.SUCCESS, result.getKind(), "delete apply kind");
    assertEquals("restored", text(file), "delete rollback restores local content");
    assertEquals(0, client.createCalls, "delete rollback must not create server changeset");
  }

  private static void testUnmappedServerPathIsRefusedWithoutFileMutation() throws Exception {
    Path root = Files.createTempDirectory("tfvc-local-rollback-unmapped");
    Path file = root.resolve("A.txt");
    Files.write(file, bytes("new"));
    CapturingClient client = new CapturingClient();
    client.changes.add(change("edit", item("$/Other/A.txt", 13, false), null));
    client.latest.put("$/Other/A.txt", item("$/Other/A.txt", 13, false));

    RestTfvcLocalRollbackApplyResult result = service(client, root).apply(13);

    assertEquals(RestTfvcLocalRollbackApplyResult.Kind.VALIDATION_ERROR, result.getKind(), "unmapped kind");
    assertEquals("new", text(file), "unmapped must not mutate local file");
    assertEquals(0, client.createCalls, "unmapped must not create server changeset");
  }

  private static void testRelativeMappingPathIsRefused() throws Exception {
    CapturingClient client = new CapturingClient();
    client.changes.add(change("edit", item("$/P/A.txt", 14, false), null));

    RestTfvcLocalRollbackApplyResult result = new RestTfvcLocalRollbackApplyService(
        client,
        Collections.singletonList(
            new RestTfvcWorkspaceMapping("https://dev.azure.com/org", "ws", "$/P", "relative-root", true)),
        URI.create("https://dev.azure.com/org")).apply(14);

    assertEquals(RestTfvcLocalRollbackApplyResult.Kind.VALIDATION_ERROR, result.getKind(), "relative mapping kind");
    assertEquals(0, client.createCalls, "relative mapping must not create server changeset");
  }

  private static void testLocalContentMismatchRefusesWithoutMutation() throws Exception {
    Path root = Files.createTempDirectory("tfvc-local-rollback-stale");
    Path file = root.resolve("A.txt");
    Files.write(file, bytes("local edit"));
    CapturingClient client = new CapturingClient();
    client.changes.add(change("edit", item("$/P/A.txt", 14, false), null));
    client.latest.put("$/P/A.txt", item("$/P/A.txt", 14, false));
    client.content.put(key("$/P/A.txt", TfvcVersionDescriptor.changeset(14)), bytes("server current"));
    client.content.put(key("$/P/A.txt", TfvcVersionDescriptor.previousChangeset(14)), bytes("previous"));

    RestTfvcLocalRollbackApplyResult result = service(client, root).apply(14);

    assertEquals(RestTfvcLocalRollbackApplyResult.Kind.STALE_TARGET, result.getKind(), "stale local kind");
    assertEquals("local edit", text(file), "stale local file must remain unchanged");
    assertEquals(0, client.createCalls, "stale local must not create server changeset");
  }

  private static void testPathTraversalIsRefused() throws Exception {
    Path root = Files.createTempDirectory("tfvc-local-rollback-traversal");
    Path outside = root.getParent().resolve("outside.txt");
    Files.deleteIfExists(outside);
    CapturingClient client = new CapturingClient();
    client.changes.add(change("delete", item("$/P/../outside.txt", 15, false), null));

    RestTfvcLocalRollbackApplyResult result = service(client, root).apply(15);

    assertEquals(RestTfvcLocalRollbackApplyResult.Kind.VALIDATION_ERROR, result.getKind(), "traversal kind");
    assertTrue(!Files.exists(outside), "traversal must not create outside file");
  }

  private static void testRenameRollbackIsUnsupported() throws Exception {
    Path root = Files.createTempDirectory("tfvc-local-rollback-rename");
    CapturingClient client = new CapturingClient();
    client.changes.add(change("rename", item("$/P/New.txt", 16, false), item("$/P/Old.txt", 15, false)));

    RestTfvcLocalRollbackApplyResult result = service(client, root).apply(16);

    assertEquals(RestTfvcLocalRollbackApplyResult.Kind.UNSUPPORTED, result.getKind(), "rename local unsupported");
    assertEquals(0, client.createCalls, "rename local must not create server changeset");
  }

  private static void testSelectedPathAvoidsLegacyMarkers() throws Exception {
    String[] classes = {
        "src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcLocalRollbackApplyService.java",
        "src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcLocalRollbackApplyResult.java",
        "src/main/java/org/jetbrains/tfsIntegration/actions/RestApplyRollbackChangesetLocallyAction.java"
    };
    String[] forbidden = {
        "com.microsoft.tfs",
        "com.microsoft.schemas.teamfoundation",
        "VersionControlServer",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "Workstation",
        "UndoPendingChanges",
        "TFSRollbackEnvironment",
        "tf.exe"
    };
    for (String path : classes) {
      String source = new String(Files.readAllBytes(java.nio.file.Paths.get(path)), StandardCharsets.UTF_8);
      for (String token : forbidden) {
        assertTrue(!source.contains(token), path + " contains forbidden token " + token);
      }
    }
  }

  private static RestTfvcLocalRollbackApplyService service(CapturingClient client, Path root) {
    List<RestTfvcWorkspaceMapping> mappings = Collections.singletonList(
        new RestTfvcWorkspaceMapping("https://dev.azure.com/org", "ws", "$/P", root.toString(), true));
    return new RestTfvcLocalRollbackApplyService(client, mappings, URI.create("https://dev.azure.com/org"));
  }

  private static TfvcChange change(String changeType, TfvcItem item, TfvcItem source) {
    return new TfvcChange(item, changeType, source);
  }

  private static TfvcItem item(String path, int version, boolean folder) {
    return new TfvcItem(null, version, path, folder, null, null, 65001, null, null);
  }

  private static TfvcChangeset changeset(int changesetId, List<TfvcChange> changes, boolean hasMoreChanges) {
    return new TfvcChangeset(
        new TfvcChangesetRef(changesetId, "metadata", Instant.parse("2026-04-28T00:00:00Z"), null, null, null),
        changes,
        hasMoreChanges);
  }

  private static byte[] bytes(String text) {
    return text.getBytes(StandardCharsets.UTF_8);
  }

  private static String text(Path file) throws IOException {
    return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
  }

  private static String key(String path, TfvcVersionDescriptor version) {
    Map<String, String> params = version.toQueryParameters();
    String id = params.get("versionDescriptor.version");
    String option = params.get("versionDescriptor.versionOption");
    String type = params.get("versionDescriptor.versionType");
    if ("Previous".equals(option)) {
      return path + "@previous:" + id;
    }
    if ("Changeset".equals(type)) {
      return path + "@changeset:" + id;
    }
    return path + "@latest";
  }

  private static <T> Page<T> page(List<T> rows, PageRequest request) {
    int start = Math.min(request.getSkip(), rows.size());
    int end = Math.min(start + request.getTop(), rows.size());
    return new Page<T>(new ArrayList<T>(rows.subList(start, end)), request, end < rows.size());
  }

  private static final class CapturingClient implements TfvcClient {
    private final List<TfvcChange> changes = new ArrayList<TfvcChange>();
    private final List<TfvcChange> embeddedChanges = new ArrayList<TfvcChange>();
    private final List<TfvcChangesetRef> laterHistory = new ArrayList<TfvcChangesetRef>();
    private final Map<String, TfvcItem> latest = new HashMap<String, TfvcItem>();
    private final Map<String, byte[]> content = new HashMap<String, byte[]>();
    private boolean changesEndpointUnsupported;
    private boolean embeddedHasMoreChanges;
    private int createCalls;
    private int getChangesetChangesCalls;
    private int getChangesetCalls;
    private Integer lastMaxChangeCount;
    private Boolean lastIncludeSourceRename;

    @Override
    public TfvcItem getItem(String path, TfvcVersionDescriptor version, boolean includeContent) throws TfvcException {
      TfvcItem item = latest.get(path);
      if (item == null) {
        throw new TfvcHttpException(404, URI.create("https://dev.azure.com/org/_apis/tfvc/items"), "not found");
      }
      return item;
    }

    @Override
    public byte[] getItemContent(String path, TfvcVersionDescriptor version) throws TfvcException {
      byte[] bytes = content.get(key(path, version));
      if (bytes == null) {
        throw new TfvcHttpException(404, URI.create("https://dev.azure.com/org/_apis/tfvc/items"), "not found");
      }
      return bytes;
    }

    @Override
    public Page<TfvcChange> getChangesetChanges(int changesetId, PageRequest page) throws TfvcException {
      getChangesetChangesCalls++;
      if (changesEndpointUnsupported) {
        throw new TfvcUnsupportedOperationException("TFVC changeset changes REST endpoint is not supported by this server.");
      }
      return page(changes, page);
    }

    @Override
    public Page<TfvcChangesetRef> listChangesets(TfvcChangesetQuery query, PageRequest page) {
      return page(laterHistory, page);
    }

    @Override
    public TfvcChangeset createChangeset(TfvcChangesetCreateRequest request) {
      createCalls++;
      throw new AssertionError("Local rollback apply must not create a server changeset");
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
    public TfvcChangeset getChangeset(int changesetId, int maxChangeCount, boolean includeWorkItems, boolean includeSourceRename) {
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
