package org.jetbrains.tfsIntegration.tfvc;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class RestTfvcCheckinServiceTestRunner {
  private RestTfvcCheckinServiceTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    testEditedFilePayloadConstruction();
    testAddedFilePayloadConstruction();
    testWindows1252PayloadConstruction();
    testWindows1252AddPayloadConstruction();
    testDeletedFilePayloadConstruction();
    testUnifiedEditAddAndDeletePayloadConstruction();
    testWorkItemAssociationPayloadConstruction();
    testServerPathAndLocalPathAreRequired();
    testNonUtf8ContentDoesNotCallClient();
    testUnsupportedChangeTypesDoNotCallClient();
    testAuthAndUnsupportedErrorsAreMapped();
    testMissingChangesetIdIsNotSuccess();
    testCreateDoesNotFallbackToLegacyClient();
    testDiagnosticsDoNotExposeFileContentOrSecrets();
    testSelectedPathAvoidsLegacyMarkers();
    System.out.println("All REST TFVC check-in service tests passed");
  }

  private static void testEditedFilePayloadConstruction() throws Exception {
    Path file = writeTempFile("hello\n");
    CapturingClient client = new CapturingClient(success(123, "commit"));
    RestTfvcCheckinResult result = new RestTfvcCheckinService(client).checkin(
        RestTfvcCheckinRequest.builder("commit")
            .addChange(RestTfvcCheckinChange.edit("$/Project/A.txt", file, RestTfvcCheckinChange.UTF8_CODE_PAGE, 42))
            .build());

    assertEquals(RestTfvcCheckinResult.Kind.SUCCESS, result.getKind(), "result kind");
    assertEquals(123, result.getChangesetId(), "created changeset id");
    assertEquals(1, client.createCalls, "createChangeset calls");

    Map<String, Object> payload = client.lastRequest.toJsonObject();
    assertEquals("commit", payload.get("comment"), "comment");
    List<Object> changes = Json.asList(payload.get("changes"));
    assertEquals(1, changes.size(), "change count");
    Map<String, Object> change = Json.asObject(changes.get(0));
    assertEquals("edit", change.get("changeType"), "change type");
    assertEquals("$/Project/A.txt", Json.asObject(change.get("item")).get("path"), "server path");
    assertEquals(Integer.valueOf(42), Json.asObject(change.get("item")).get("version"), "edit base version");
    assertEquals(Integer.valueOf(RestTfvcCheckinChange.UTF8_CODE_PAGE),
        Json.asObject(Json.asObject(change.get("item")).get("contentMetadata")).get("encoding"),
        "encoding");
    assertEquals(base64("hello\n"), Json.asObject(change.get("newContent")).get("content"), "content");
    assertEquals("base64Encoded", Json.asObject(change.get("newContent")).get("contentType"), "content type");
  }

  private static void testAddedFilePayloadConstruction() throws Exception {
    Path file = writeTempFile("new file\n");
    CapturingClient client = new CapturingClient(success(124, "add"));
    RestTfvcCheckinResult result = new RestTfvcCheckinService(client).checkin(
        RestTfvcCheckinRequest.builder("add")
            .addChange(RestTfvcCheckinChange.add("$/Project/New.txt", file))
            .build());

    assertEquals(RestTfvcCheckinResult.Kind.SUCCESS, result.getKind(), "add result kind");
    assertEquals(124, result.getChangesetId(), "created add changeset id");
    assertEquals(1, client.createCalls, "add createChangeset calls");

    Map<String, Object> payload = client.lastRequest.toJsonObject();
    List<Object> changes = Json.asList(payload.get("changes"));
    assertEquals(1, changes.size(), "add change count");
    Map<String, Object> change = Json.asObject(changes.get(0));
    assertEquals("add", change.get("changeType"), "add change type");
    assertEquals("$/Project/New.txt", Json.asObject(change.get("item")).get("path"), "add server path");
    assertEquals(Integer.valueOf(RestTfvcCheckinChange.UTF8_CODE_PAGE),
        Json.asObject(Json.asObject(change.get("item")).get("contentMetadata")).get("encoding"),
        "add encoding");
    assertEquals(base64("new file\n"), Json.asObject(change.get("newContent")).get("content"), "add content");
    assertEquals("base64Encoded", Json.asObject(change.get("newContent")).get("contentType"), "add content type");
  }

  private static void testWindows1252PayloadConstruction() throws Exception {
    byte[] bytes = "caf\u00e9\n".getBytes(Charset.forName("windows-1252"));
    Path file = Files.createTempFile("rest-checkin-windows-1252", ".txt");
    Files.write(file, bytes);
    CapturingClient client = new CapturingClient(success(129, "windows-1252"));
    RestTfvcCheckinResult result = new RestTfvcCheckinService(client).checkin(
        RestTfvcCheckinRequest.builder("windows-1252")
            .addChange(RestTfvcCheckinChange.edit("$/Project/Ansi.txt", file, 1252, 44))
            .build());

    assertEquals(RestTfvcCheckinResult.Kind.SUCCESS, result.getKind(), "windows-1252 result kind");
    assertEquals(1, client.createCalls, "windows-1252 createChangeset calls");

    Map<String, Object> payload = client.lastRequest.toJsonObject();
    List<Object> changes = Json.asList(payload.get("changes"));
    assertEquals(1, changes.size(), "windows-1252 change count");
    Map<String, Object> change = Json.asObject(changes.get(0));
    assertEquals("edit", change.get("changeType"), "windows-1252 change type");
    assertEquals(Integer.valueOf(44), Json.asObject(change.get("item")).get("version"), "windows-1252 base version");
    assertEquals(Integer.valueOf(1252),
        Json.asObject(Json.asObject(change.get("item")).get("contentMetadata")).get("encoding"),
        "windows-1252 encoding");
    assertEquals(base64(bytes), Json.asObject(change.get("newContent")).get("content"), "windows-1252 content");
    assertEquals("base64Encoded", Json.asObject(change.get("newContent")).get("contentType"), "windows-1252 content type");
  }

  private static void testWindows1252AddPayloadConstruction() throws Exception {
    byte[] bytes = "nouveau caf\u00e9\n".getBytes(Charset.forName("windows-1252"));
    Path file = Files.createTempFile("rest-checkin-windows-1252-add", ".txt");
    Files.write(file, bytes);
    CapturingClient client = new CapturingClient(success(130, "windows-1252-add"));
    RestTfvcCheckinResult result = new RestTfvcCheckinService(client).checkin(
        RestTfvcCheckinRequest.builder("windows-1252-add")
            .addChange(RestTfvcCheckinChange.add("$/Project/AnsiAdd.txt", file, 1252))
            .build());

    assertEquals(RestTfvcCheckinResult.Kind.SUCCESS, result.getKind(), "windows-1252 add result kind");
    assertEquals(1, client.createCalls, "windows-1252 add createChangeset calls");

    Map<String, Object> payload = client.lastRequest.toJsonObject();
    List<Object> changes = Json.asList(payload.get("changes"));
    assertEquals(1, changes.size(), "windows-1252 add change count");
    Map<String, Object> change = Json.asObject(changes.get(0));
    assertEquals("add", change.get("changeType"), "windows-1252 add change type");
    assertEquals(Integer.valueOf(1252),
        Json.asObject(Json.asObject(change.get("item")).get("contentMetadata")).get("encoding"),
        "windows-1252 add encoding");
    assertEquals(base64(bytes), Json.asObject(change.get("newContent")).get("content"), "windows-1252 add content");
    assertEquals("base64Encoded", Json.asObject(change.get("newContent")).get("contentType"), "windows-1252 add content type");
  }

  private static void testDeletedFilePayloadConstruction() throws Exception {
    CapturingClient client = new CapturingClient(success(127, "delete"));
    RestTfvcCheckinResult result = new RestTfvcCheckinService(client).checkin(
        RestTfvcCheckinRequest.builder("delete")
            .addChange(RestTfvcCheckinChange.delete("$/Project/Delete.txt", 88))
            .build());

    assertEquals(RestTfvcCheckinResult.Kind.SUCCESS, result.getKind(), "delete result kind");
    assertEquals(127, result.getChangesetId(), "created delete changeset id");
    assertEquals(1, client.createCalls, "delete createChangeset calls");

    Map<String, Object> payload = client.lastRequest.toJsonObject();
    List<Object> changes = Json.asList(payload.get("changes"));
    assertEquals(1, changes.size(), "delete change count");
    Map<String, Object> change = Json.asObject(changes.get(0));
    assertEquals("delete", change.get("changeType"), "delete change type");
    assertEquals("$/Project/Delete.txt", Json.asObject(change.get("item")).get("path"), "delete server path");
    assertEquals(Integer.valueOf(88), Json.asObject(change.get("item")).get("version"), "delete base version");
    assertTrue(!change.containsKey("newContent"), "delete should not send content");
  }

  private static void testUnifiedEditAddAndDeletePayloadConstruction() throws Exception {
    Path edited = writeTempFile("edited\n");
    Path added = writeTempFile("added\n");
    CapturingClient client = new CapturingClient(success(126, "mixed"));
    RestTfvcCheckinResult result = new RestTfvcCheckinService(client).checkin(
        RestTfvcCheckinRequest.builder("mixed")
            .addWorkItemId(34567)
            .addChange(RestTfvcCheckinChange.edit("$/Project/Edit.txt", edited, RestTfvcCheckinChange.UTF8_CODE_PAGE, 77))
            .addChange(RestTfvcCheckinChange.add("$/Project/Add.txt", added))
            .addChange(RestTfvcCheckinChange.delete("$/Project/Delete.txt", 78))
            .build());

    assertEquals(RestTfvcCheckinResult.Kind.SUCCESS, result.getKind(), "mixed result kind");
    assertEquals(1, client.createCalls, "mixed createChangeset calls");

    Map<String, Object> payload = client.lastRequest.toJsonObject();
    List<Object> changes = Json.asList(payload.get("changes"));
    assertEquals(3, changes.size(), "mixed change count");
    Map<String, Object> edit = Json.asObject(changes.get(0));
    Map<String, Object> add = Json.asObject(changes.get(1));
    Map<String, Object> delete = Json.asObject(changes.get(2));
    assertEquals("edit", edit.get("changeType"), "mixed edit type");
    assertEquals("$/Project/Edit.txt", Json.asObject(edit.get("item")).get("path"), "mixed edit path");
    assertEquals(Integer.valueOf(77), Json.asObject(edit.get("item")).get("version"), "mixed edit base version");
    assertEquals(base64("edited\n"), Json.asObject(edit.get("newContent")).get("content"), "mixed edit content");
    assertEquals("add", add.get("changeType"), "mixed add type");
    assertEquals("$/Project/Add.txt", Json.asObject(add.get("item")).get("path"), "mixed add path");
    assertEquals(base64("added\n"), Json.asObject(add.get("newContent")).get("content"), "mixed add content");
    assertEquals("delete", delete.get("changeType"), "mixed delete type");
    assertEquals("$/Project/Delete.txt", Json.asObject(delete.get("item")).get("path"), "mixed delete path");
    assertEquals(Integer.valueOf(78), Json.asObject(delete.get("item")).get("version"), "mixed delete base version");
    assertTrue(!delete.containsKey("newContent"), "mixed delete should not send content");
    List<Object> workItems = Json.asList(payload.get("workItems"));
    assertEquals(1, workItems.size(), "mixed associated work item count");
    assertEquals(Integer.valueOf(34567), Json.asObject(workItems.get(0)).get("id"), "mixed associated work item id");
  }

  private static void testWorkItemAssociationPayloadConstruction() throws Exception {
    Path file = writeTempFile("new file\n");
    CapturingClient client = new CapturingClient(success(125, "add with work item"));
    RestTfvcCheckinResult result = new RestTfvcCheckinService(client).checkin(
        RestTfvcCheckinRequest.builder("add with work item")
            .addWorkItemId(12345)
            .addWorkItemId(12345)
            .addWorkItemId(23456)
            .addChange(RestTfvcCheckinChange.add("$/Project/NewWithWorkItem.txt", file))
            .build());

    assertEquals(RestTfvcCheckinResult.Kind.SUCCESS, result.getKind(), "work item association result kind");
    assertEquals(1, client.createCalls, "work item association createChangeset calls");

    Map<String, Object> payload = client.lastRequest.toJsonObject();
    List<Object> workItems = Json.asList(payload.get("workItems"));
    assertEquals(2, workItems.size(), "deduplicated work item count");
    assertEquals(Integer.valueOf(12345), Json.asObject(workItems.get(0)).get("id"), "first associated work item id");
    assertEquals(Integer.valueOf(23456), Json.asObject(workItems.get(1)).get("id"), "second associated work item id");
  }

  private static void testServerPathAndLocalPathAreRequired() throws Exception {
    CapturingClient client = new CapturingClient(success(1, "unused"));
    RestTfvcCheckinService service = new RestTfvcCheckinService(client);
    RestTfvcCheckinResult missingServer = service.checkin(
        RestTfvcCheckinRequest.builder("commit")
            .addChange(RestTfvcCheckinChange.edit("", writeTempFile("x")))
            .build());
    assertEquals(RestTfvcCheckinResult.Kind.VALIDATION_ERROR, missingServer.getKind(), "missing server path");
    assertEquals(0, client.createCalls, "no call for missing server path");

    RestTfvcCheckinResult missingLocal = service.checkin(
        RestTfvcCheckinRequest.builder("commit")
            .addChange(RestTfvcCheckinChange.edit("$/Project/A.txt", null))
            .build());
    assertEquals(RestTfvcCheckinResult.Kind.VALIDATION_ERROR, missingLocal.getKind(), "missing local path");
    assertEquals(0, client.createCalls, "no call for missing local path");
  }

  private static void testUnsupportedChangeTypesDoNotCallClient() throws Exception {
    CapturingClient client = new CapturingClient(success(1, "unused"));
    RestTfvcCheckinResult result = new RestTfvcCheckinService(client).checkin(
        RestTfvcCheckinRequest.builder("commit")
            .addChange(RestTfvcCheckinChange.unsupported(RestTfvcCheckinChange.Kind.RENAME, "$/Project/A.txt", writeTempFile("x")))
            .build());
    assertEquals(RestTfvcCheckinResult.Kind.UNSUPPORTED_CHANGE_TYPE, result.getKind(), "rename unsupported");
    assertContains(result.getMessage(), "edited, added, and deleted files only", "unsupported message");
    assertEquals(0, client.createCalls, "no call for unsupported change type");
  }

  private static void testNonUtf8ContentDoesNotCallClient() throws Exception {
    Path file = Files.createTempFile("rest-checkin-binary", ".bin");
    Files.write(file, new byte[] {(byte) 0xc3, (byte) 0x28});
    CapturingClient client = new CapturingClient(success(1, "unused"));
    RestTfvcCheckinResult result = new RestTfvcCheckinService(client).checkin(
        RestTfvcCheckinRequest.builder("commit")
            .addChange(RestTfvcCheckinChange.add("$/Project/Binary.txt", file))
            .build());
    assertEquals(RestTfvcCheckinResult.Kind.UNSUPPORTED_CHANGE_TYPE, result.getKind(), "non-utf8 unsupported");
    assertEquals(0, client.createCalls, "non-utf8 no create");
  }

  private static void testAuthAndUnsupportedErrorsAreMapped() throws Exception {
    CapturingClient authClient = new CapturingClient(new TfvcHttpException(401, URI.create("https://dev.azure.com/org/_apis/tfvc/changesets?token=secret"), "{\"token\":\"secret\"}"));
    RestTfvcCheckinResult auth = new RestTfvcCheckinService(authClient).checkin(
        RestTfvcCheckinRequest.builder("commit")
            .addChange(RestTfvcCheckinChange.edit("$/Project/A.txt", writeTempFile("x")))
            .build());
    assertEquals(RestTfvcCheckinResult.Kind.AUTHENTICATION_FAILED, auth.getKind(), "auth result");
    assertTrue(!auth.getDiagnostic().contains("secret"), "auth diagnostic redacted");

    CapturingClient unsupportedClient = new CapturingClient(new TfvcUnsupportedOperationException("no create endpoint"));
    RestTfvcCheckinResult unsupported = new RestTfvcCheckinService(unsupportedClient).checkin(
        RestTfvcCheckinRequest.builder("commit")
            .addChange(RestTfvcCheckinChange.edit("$/Project/A.txt", writeTempFile("x")))
            .build());
    assertEquals(RestTfvcCheckinResult.Kind.UNSUPPORTED, unsupported.getKind(), "unsupported result");
  }

  private static void testMissingChangesetIdIsNotSuccess() throws Exception {
    Path file = writeTempFile("hello\n");
    CapturingClient client = new CapturingClient(success(0, "missing id"));
    RestTfvcCheckinResult result = new RestTfvcCheckinService(client).checkin(
        RestTfvcCheckinRequest.builder("missing id")
            .addChange(RestTfvcCheckinChange.edit("$/Project/A.txt", file, RestTfvcCheckinChange.UTF8_CODE_PAGE, 42))
            .build());
    assertEquals(RestTfvcCheckinResult.Kind.ERROR, result.getKind(), "zero changeset id is not success");
    assertContains(result.getMessage(), "no changeset id", "missing changeset id message");
    assertEquals(1, client.createCalls, "create call still happened");
  }

  private static void testCreateDoesNotFallbackToLegacyClient() throws Exception {
    CapturingClient primary = new CapturingClient(new TfvcUnsupportedOperationException("primary unsupported"));
    LegacyCapturingClient fallback = new LegacyCapturingClient();
    CompositeTfvcClient client = new CompositeTfvcClient(primary, fallback);
    try {
      client.createChangeset(TfvcChangesetCreateRequest.builder("commit")
          .editRawText("$/Project/A.txt", "x", RestTfvcCheckinChange.UTF8_CODE_PAGE)
          .build());
      fail("createChangeset should not use legacy fallback");
    } catch (TfvcUnsupportedOperationException expected) {
      assertEquals(0, fallback.createCalls, "legacy fallback create calls");
    }
  }

  private static void testDiagnosticsDoNotExposeFileContentOrSecrets() throws Exception {
    Path directory = Files.createTempDirectory("rest-checkin-secret");
    RestTfvcCheckinResult result = new RestTfvcCheckinService(new CapturingClient(success(1, "unused"))).checkin(
        RestTfvcCheckinRequest.builder("commit")
            .addChange(RestTfvcCheckinChange.edit("$/Project/A.txt", directory))
            .build());
    assertEquals(RestTfvcCheckinResult.Kind.LOCAL_CONTENT_UNAVAILABLE, result.getKind(), "directory content");
    assertTrue(result.getDiagnostic() == null || !result.getDiagnostic().contains("password"), "diagnostic does not expose secrets");

    Path secretFile = writeTempFile("Authorization: Bearer abc password=hunter2");
    CapturingClient failure = new CapturingClient(new TfvcException("token=secret password=hunter2"));
    RestTfvcCheckinResult failureResult = new RestTfvcCheckinService(failure).checkin(
        RestTfvcCheckinRequest.builder("commit")
            .addChange(RestTfvcCheckinChange.edit("$/Project/A.txt", secretFile))
            .build());
    assertTrue(!failureResult.getDiagnostic().contains("secret"), "token redacted");
    assertTrue(!failureResult.getDiagnostic().contains("hunter2"), "password redacted");
  }

  private static void testSelectedPathAvoidsLegacyMarkers() throws Exception {
    String[] classes = {
        "src/main/java/org/jetbrains/tfsIntegration/tfvc/RestTfvcCheckinService.java",
        "src/main/java/org/jetbrains/tfsIntegration/tfvc/RestTfvcCheckinRequest.java",
        "src/main/java/org/jetbrains/tfsIntegration/tfvc/RestTfvcCheckinChange.java",
        "src/main/java/org/jetbrains/tfsIntegration/tfvc/RestTfvcCheckinResult.java"
    };
    String[] forbidden = {
        "com.microsoft.tfs",
        "com.microsoft.schemas.teamfoundation",
        "VersionControlServer",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "Workstation",
        "TFSCheckinEnvironment",
        "TFSCheckinHandlerFactory",
        "CheckinParameters",
        "WorkItemsCheckinParameters",
        "PolicyBase",
        "CheckinPoliciesManager",
        "ContentRevision",
        "getItemContent",
        "tf.exe"
    };
    for (String path : classes) {
      String source = new String(Files.readAllBytes(Path.of(path)), StandardCharsets.UTF_8);
      for (String token : forbidden) {
        assertTrue(!source.contains(token), path + " contains forbidden token " + token);
      }
    }
  }

  private static Path writeTempFile(String content) throws IOException {
    Path file = Files.createTempFile("rest-checkin", ".txt");
    Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    return file;
  }

  private static String base64(String content) {
    return Base64.getEncoder().encodeToString(content.getBytes(StandardCharsets.UTF_8));
  }

  private static String base64(byte[] content) {
    return Base64.getEncoder().encodeToString(content);
  }

  private static TfvcChangeset success(int changesetId, String comment) {
    return new TfvcChangeset(
        new TfvcChangesetRef(changesetId, comment, Instant.parse("2026-04-24T00:00:00Z"), null, null, null),
        Collections.emptyList(),
        false);
  }

  private static void assertContains(String value, String expected, String message) {
    assertTrue(value != null && value.contains(expected), message + ": expected " + expected + " in " + value);
  }

  private static void assertEquals(Object expected, Object actual, String message) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      fail(message + ": expected <" + expected + "> but was <" + actual + ">");
    }
  }

  private static void assertTrue(boolean condition, String message) {
    if (!condition) {
      fail(message);
    }
  }

  private static void fail(String message) {
    throw new AssertionError(message);
  }

  private static class CapturingClient extends EmptyClient {
    private final TfvcChangeset result;
    private final TfvcException failure;
    private int createCalls;
    private TfvcChangesetCreateRequest lastRequest;

    private CapturingClient(TfvcChangeset result) {
      this.result = result;
      this.failure = null;
    }

    private CapturingClient(TfvcException failure) {
      this.result = null;
      this.failure = failure;
    }

    @Override
    public TfvcChangeset createChangeset(TfvcChangesetCreateRequest request) throws TfvcException {
      createCalls++;
      lastRequest = request;
      if (failure != null) {
        throw failure;
      }
      return result;
    }
  }

  private static final class LegacyCapturingClient extends EmptyClient implements LegacyTfvcFallbackAdapter {
    private int createCalls;

    @Override
    public TfvcChangeset createChangeset(TfvcChangesetCreateRequest request) {
      createCalls++;
      return success(999, "legacy");
    }

    @Override
    public String fallbackReason() {
      return "legacy";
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
