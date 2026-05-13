package org.jetbrains.tfsIntegration.tfvc;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public final class TfvcClientTestRunner {
  private final List<String> failures = new ArrayList<String>();

  public static void main(String[] args) throws Exception {
    TfvcClientTestRunner runner = new TfvcClientTestRunner();
    runner.run();
  }

  private void run() throws Exception {
    testGetItemBuildsEncodedVersionedRequestAndPatAuth();
    testGetItemContentRequestsRawDownloadStream();
    testGetItemContentRejectsTfvcItemJsonMetadata();
    testListItemsBuildsReadOnlyEncodedRequest();
    testListItemsPaginationUsesTopSkipAndContinuation();
    testListItemsHonorsExplicitHasMore();
    testChangesetPaginationUsesTopSkipAndApiVersion();
    testChangesetDetailsAndChangesUseReadOnlyEndpoints();
    testCreateChangesetBuildsPostPayload();
    testUpdateChangesetCommentBuildsPatchPayload();
    testGetRetriesTransientFailure();
    testCreateChangesetDoesNotRetryNonIdempotentPost();
    testUpdateChangesetCommentDoesNotRetryNonIdempotentPatch();
    testUpdateChangesetCommentEndpointMissingMapsToUnsupported();
    testErrorBodyIsRedacted();
    testSecretRedactorHandlesJsonAndUriSecrets();
    testAuthModesAreExplicit();
    testItemsBatchUsesPostAndExplicitApiVersion();
    testItemsBatchParsesBareArrayResponse();
    testItemsBatchParsesNestedValueResponse();
    testEndpointMissingMapsToUnsupportedForFallback();
    testChangesetChangesEndpointMissingMapsToUnsupportedForFallback();
    testCompositeClientUsesDocumentedFallbackOnlyForUnsupportedOperation();
    testListLabelsBuildsRequestDataQueryAndParsesPage();
    testGetLabelItemsBuildsEncodedPathAndParsesPage();
    testListShelvesetsBuildsRequestDataQueryAndParsesPage();
    testGetShelvesetBuildsDetailsQueryAndParsesDeepFields();
    testGetShelvesetChangesUsesShelvesetIdAndPagination();
    testGetShelvesetWorkItemsParsesAssociatedWorkItems();
    testGetBranchesBuildsScopeAndIncludeDeletedQuery();
    testReadOnlyEndpointAuthFailuresAreNotUnsupportedFallback();

    if (!failures.isEmpty()) {
      for (String failure : failures) {
        System.err.println(failure);
      }
      throw new AssertionError(failures.size() + " TFVC client tests failed");
    }
    System.out.println("All TFVC client tests passed");
  }

  private void testGetItemBuildsEncodedVersionedRequestAndPatAuth() throws Exception {
    String pat = "secret-pat-value";
    try (MockServer server = new MockServer(exchange -> {
      assertEquals("/Team%20Project/_apis/tfvc/items", exchange.getRequestURI().getRawPath(), "encoded project path");
      Map<String, String> query = query(exchange);
      assertEquals("7.1", query.get("api-version"), "api-version");
      assertEquals("$/Project Folder/File #1.cs", query.get("path"), "tfvc path");
      assertEquals("42", query.get("versionDescriptor.version"), "changeset version");
      assertEquals("Changeset", query.get("versionDescriptor.versionType"), "version type");
      assertEquals("true", query.get("includeContent"), "includeContent");
      assertEquals("application/json", exchange.getRequestHeaders().getFirst("Accept"), "metadata accept header");
      String expectedAuth = "Basic " + Base64.getEncoder().encodeToString((":" + pat).getBytes(StandardCharsets.UTF_8));
      assertEquals(expectedAuth, exchange.getRequestHeaders().getFirst("Authorization"), "PAT auth header");
      respondJson(exchange, 200, "{\"version\":42,\"path\":\"$/Project Folder/File #1.cs\",\"content\":\"ok\"}");
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "Team Project", TfvcAuthProvider.pat(pat)));
      TfvcItem item = client.getItem("$/Project Folder/File #1.cs", TfvcVersionDescriptor.changeset(42), true);
      assertEquals("$/Project Folder/File #1.cs", item.getPath(), "item path");
      assertEquals("ok", item.getContent(), "item content");
    }
  }

  private void testGetItemContentRequestsRawDownloadStream() throws Exception {
    byte[] rawContent = "actual file\ncontent\n".getBytes(StandardCharsets.UTF_8);
    try (MockServer server = new MockServer(exchange -> {
      assertEquals("GET", exchange.getRequestMethod(), "content method");
      assertEquals("/Team%20Project/_apis/tfvc/items", exchange.getRequestURI().getRawPath(), "content path");
      Map<String, String> query = query(exchange);
      assertEquals("7.1", query.get("api-version"), "content api-version");
      assertEquals("$/Project Folder/File #1.cs", query.get("path"), "content tfvc path");
      assertEquals("42", query.get("versionDescriptor.version"), "content changeset version");
      assertEquals("Changeset", query.get("versionDescriptor.versionType"), "content version type");
      assertEquals("true", query.get("download"), "content download flag");
      assertEquals("application/octet-stream", exchange.getRequestHeaders().getFirst("Accept"),
          "content accept header must request raw bytes, not JSON metadata");
      respondBytes(exchange, 200, "application/octet-stream", rawContent);
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "Team Project", TfvcAuthProvider.none()));
      byte[] content = client.getItemContent("$/Project Folder/File #1.cs", TfvcVersionDescriptor.changeset(42));
      assertEquals("actual file\ncontent\n", new String(content, StandardCharsets.UTF_8), "raw content bytes");
    }
  }

  private void testGetItemContentRejectsTfvcItemJsonMetadata() throws Exception {
    try (MockServer server = new MockServer(exchange -> {
      assertEquals("application/octet-stream", exchange.getRequestHeaders().getFirst("Accept"),
          "content request should ask for raw bytes");
      respondJson(exchange, 200,
          "{\"version\":42,\"path\":\"$/Project/File.cs\",\"contentMetadata\":{\"encoding\":65001},"
              + "\"url\":\"https://example.invalid/_apis/tfvc/items/$/Project/File.cs\"}");
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "", TfvcAuthProvider.none()));
      try {
        client.getItemContent("$/Project/File.cs", TfvcVersionDescriptor.changeset(42));
        fail("TFVC item metadata JSON must not be returned as file content");
      } catch (TfvcException expected) {
        assertContains(expected.getMessage(), "JSON metadata", "metadata JSON rejection message");
      }
    }
  }

  private void testListItemsBuildsReadOnlyEncodedRequest() throws Exception {
    try (MockServer server = new MockServer(exchange -> {
      assertEquals("/Team%20Project/_apis/tfvc/items", exchange.getRequestURI().getRawPath(), "list items path");
      Map<String, String> query = query(exchange);
      assertEquals("7.1", query.get("api-version"), "list items api-version");
      assertEquals("$/Project Folder/#%+Юникод", query.get("scopePath"), "list items scope path");
      assertEquals("OneLevel", query.get("recursionLevel"), "list items recursion");
      assertEquals("false", query.get("includeContent"), "list items includeContent");
      assertEquals("2", query.get("$top"), "list items top");
      assertEquals("4", query.get("$skip"), "list items skip");
      respondJson(exchange, 200,
          "{\"count\":2,\"hasMore\":true,\"value\":[{\"version\":1,\"path\":\"$/Project Folder/#%+Юникод\",\"isFolder\":true},"
              + "{\"version\":1,\"path\":\"$/Project Folder/#%+Юникод/File + #.txt\",\"isFolder\":false}]}");
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "Team Project", TfvcAuthProvider.none()));
      Page<TfvcItem> page = client.listItems("$/Project Folder/#%+Юникод", "OneLevel",
          TfvcVersionDescriptor.latest(), new PageRequest(2, 4));
      assertEquals(2, page.getValues().size(), "list item count");
      assertEquals("$/Project Folder/#%+Юникод/File + #.txt", page.getValues().get(1).getPath(),
          "list item child path");
      assertTrue(!page.getValues().get(1).isFolder(), "list item file child");
      assertTrue(page.hasMore(), "list items should expose REST continuation");
    }
  }

  private void testListItemsPaginationUsesTopSkipAndContinuation() throws Exception {
    AtomicInteger calls = new AtomicInteger();
    try (MockServer server = new MockServer(exchange -> {
      Map<String, String> query = query(exchange);
      assertEquals("2", query.get("$top"), "list item pagination top");
      int call = calls.incrementAndGet();
      if (call == 1) {
        assertEquals("0", query.get("$skip"), "first list item pagination skip");
        respondJson(exchange, 200,
            "{\"count\":2,\"value\":[{\"version\":1,\"path\":\"$/P/A.txt\"},"
                + "{\"version\":1,\"path\":\"$/P/B.txt\"}]}");
      } else if (call == 2) {
        assertEquals("2", query.get("$skip"), "second list item pagination skip");
        respondJson(exchange, 200,
            "{\"count\":1,\"value\":[{\"version\":1,\"path\":\"$/P/C.txt\"}]}");
      } else {
        respondJson(exchange, 400, "{\"message\":\"unexpected list item page\"}");
      }
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "", TfvcAuthProvider.none()));
      Page<TfvcItem> first = client.listItems("$/P", "OneLevel", TfvcVersionDescriptor.latest(), PageRequest.first(2));
      Page<TfvcItem> second = client.listItems("$/P", "OneLevel", TfvcVersionDescriptor.latest(), first.nextRequest());
      assertEquals(2, first.getValues().size(), "first list item page size");
      assertTrue(first.hasMore(), "first list item page has more");
      assertEquals(1, second.getValues().size(), "second list item page size");
      assertTrue(!second.hasMore(), "second list item page has no more");
      assertEquals("$/P/C.txt", second.getValues().get(0).getPath(), "second list item page path");
    }
  }

  private void testListItemsHonorsExplicitHasMore() throws Exception {
    AtomicInteger calls = new AtomicInteger();
    try (MockServer server = new MockServer(exchange -> {
      int call = calls.incrementAndGet();
      if (call == 1) {
        respondJson(exchange, 200,
            "{\"count\":2,\"hasMore\":false,\"value\":[{\"version\":1,\"path\":\"$/P/A.txt\"},"
                + "{\"version\":1,\"path\":\"$/P/B.txt\"}]}");
      } else if (call == 2) {
        respondJson(exchange, 200,
            "{\"count\":1,\"hasMore\":true,\"value\":[{\"version\":1,\"path\":\"$/P/C.txt\"}]}");
      } else {
        respondJson(exchange, 400, "{\"message\":\"unexpected list item hasMore probe\"}");
      }
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "", TfvcAuthProvider.none()));
      Page<TfvcItem> fullButFinal =
          client.listItems("$/P", "OneLevel", TfvcVersionDescriptor.latest(), PageRequest.first(2));
      Page<TfvcItem> shortButContinued =
          client.listItems("$/P", "OneLevel", TfvcVersionDescriptor.latest(), PageRequest.first(2));
      assertTrue(!fullButFinal.hasMore(), "explicit list item hasMore=false should win over full page");
      assertTrue(shortButContinued.hasMore(), "explicit list item hasMore=true should win over short page");
    }
  }

  private void testChangesetPaginationUsesTopSkipAndApiVersion() throws Exception {
    try (MockServer server = new MockServer(exchange -> {
      Map<String, String> query = query(exchange);
      assertEquals("7.1", query.get("api-version"), "api-version");
      assertEquals("2", query.get("$top"), "top");
      assertEquals(Integer.toString(RestTfvcChangesetCommentUpdateService.MAX_COMMENT_LENGTH),
          query.get("maxCommentLength"), "changeset list should request full comments");
      if ("0".equals(query.get("$skip"))) {
        respondJson(exchange, 200,
            "{\"count\":2,\"value\":[{\"changesetId\":10,\"comment\":\"Full changeset comment with more than eighty characters for Repository and Show History.\",\"commentTruncated\":false},{\"changesetId\":11}]}");
      } else if ("2".equals(query.get("$skip"))) {
        respondJson(exchange, 200,
            "{\"count\":1,\"value\":[{\"changesetId\":12,\"comment\":\"Server says this comment is still truncated\",\"commentTruncated\":true}]}");
      } else {
        respondJson(exchange, 400, "{\"message\":\"unexpected skip\"}");
      }
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "", TfvcAuthProvider.none()));
      Page<TfvcChangesetRef> first = client.listChangesets(new TfvcChangesetQuery().itemPath("$/P/A.txt"), PageRequest.first(2));
      Page<TfvcChangesetRef> second = client.listChangesets(new TfvcChangesetQuery().itemPath("$/P/A.txt"), first.nextRequest());
      assertEquals(2, first.getValues().size(), "first page size");
      assertTrue(first.hasMore(), "first page has more");
      assertEquals(1, second.getValues().size(), "second page size");
      assertTrue(!second.hasMore(), "second page has no more");
      assertEquals(12, second.getValues().get(0).getChangesetId(), "second page changeset");
      assertEquals("Full changeset comment with more than eighty characters for Repository and Show History.",
          first.getValues().get(0).getComment(), "first page full comment");
      assertTrue(!first.getValues().get(0).isCommentTruncated(), "first page full comment flag");
      assertTrue(second.getValues().get(0).isCommentTruncated(), "second page truncated flag is preserved");
    }
  }

  private void testChangesetDetailsAndChangesUseReadOnlyEndpoints() throws Exception {
    try (MockServer server = new MockServer(exchange -> {
      Map<String, String> query = query(exchange);
      assertEquals("GET", exchange.getRequestMethod(), "changeset detail method");
      assertEquals("7.1", query.get("api-version"), "api-version");
      if ("/_apis/tfvc/changesets/42".equals(exchange.getRequestURI().getRawPath())) {
        assertEquals("false", query.get("includeWorkItems"), "detail includeWorkItems");
        assertEquals("true", query.get("includeSourceRename"), "detail includeSourceRename");
        assertEquals(Integer.toString(RestTfvcChangesetCommentUpdateService.MAX_COMMENT_LENGTH),
            query.get("maxCommentLength"), "changeset details should request full comments");
        assertTrue(!query.containsKey("maxChangeCount"), "detail omits maxChangeCount when zero");
        respondJson(exchange, 200,
            "{\"changesetId\":42,\"comment\":\"metadata only\",\"commentTruncated\":true,\"changes\":[],\"hasMoreChanges\":false}");
      } else if ("/_apis/tfvc/changesets/42/changes".equals(exchange.getRequestURI().getRawPath())) {
        assertEquals("3", query.get("$top"), "changes top");
        assertEquals("6", query.get("$skip"), "changes skip");
        respondJson(exchange, 200,
            "{\"count\":1,\"value\":[{\"changeType\":\"edit\","
                + "\"item\":{\"itemId\":100,\"version\":42,\"path\":\"$/P/File #+.txt\",\"isFolder\":false},"
                + "\"sourceServerItem\":{\"itemId\":99,\"version\":41,\"path\":\"$/P/Old File.txt\",\"isFolder\":false}}]}");
      } else {
        respondJson(exchange, 404, "{\"message\":\"unexpected path\"}");
      }
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "", TfvcAuthProvider.none()));
      TfvcChangeset changeset = client.getChangeset(42, 0, false, true);
      assertEquals(42, changeset.getChangesetId(), "changeset detail id");
      assertTrue(changeset.isCommentTruncated(), "changeset detail truncated flag is preserved");
      Page<TfvcChange> changes = client.getChangesetChanges(42, new PageRequest(3, 6));
      assertEquals(1, changes.getValues().size(), "changes count");
      assertEquals("edit", changes.getValues().get(0).getChangeType(), "change type");
      assertEquals("$/P/File #+.txt", changes.getValues().get(0).getItem().getPath(), "change path");
      assertEquals("$/P/Old File.txt", changes.getValues().get(0).getSourceServerItem().getPath(), "source path");
    }
  }

  private void testGetRetriesTransientFailure() throws Exception {
    AtomicInteger calls = new AtomicInteger();
    try (MockServer server = new MockServer(exchange -> {
      if (calls.incrementAndGet() == 1) {
        respondJson(exchange, 503, "{\"message\":\"temporary\"}");
      } else {
        respondJson(exchange, 200, "{\"version\":1,\"path\":\"$/P/A.txt\"}");
      }
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "", TfvcAuthProvider.none()));
      client.getItem("$/P/A.txt", TfvcVersionDescriptor.latest(), false);
      assertEquals(2, calls.get(), "GET retry count");
    }
  }

  private void testCreateChangesetDoesNotRetryNonIdempotentPost() throws Exception {
    AtomicInteger calls = new AtomicInteger();
    try (MockServer server = new MockServer(exchange -> {
      calls.incrementAndGet();
      assertEquals("POST", exchange.getRequestMethod(), "create method");
      respondJson(exchange, 503, "{\"message\":\"temporary\"}");
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "", TfvcAuthProvider.none()));
      try {
        client.createChangeset(TfvcChangesetCreateRequest.builder("comment").addRawText("$/P/A.txt", "content", 65001).build());
        fail("createChangeset should fail on 503");
      } catch (TfvcHttpException expected) {
        assertEquals(503, expected.getStatusCode(), "create status");
      }
      assertEquals(1, calls.get(), "POST is not retried");
    }
  }

  private void testCreateChangesetBuildsPostPayload() throws Exception {
    try (MockServer server = new MockServer(exchange -> {
      assertEquals("POST", exchange.getRequestMethod(), "create method");
      assertEquals("/Team%20Project/_apis/tfvc/changesets", exchange.getRequestURI().getRawPath(), "create path");
      Map<String, String> query = query(exchange);
      assertEquals("7.1", query.get("api-version"), "create api-version");
      String body = readBody(exchange);
      assertContains(body, "\"comment\":\"commit message\"", "create comment");
      assertContains(body, "\"changeType\":\"edit\"", "create edit type");
      assertContains(body, "\"path\":\"$/Project/A.txt\"", "create server path");
      assertContains(body, "\"version\":12", "create edit base version");
      assertContains(body, "\"content\":\"hello\"", "create content");
      assertContains(body, "\"contentType\":\"rawText\"", "create content type");
      assertContains(body, "\"encoding\":65001", "create encoding");
      assertContains(body, "\"workItems\":[{\"id\":456}]", "create associated work item id");
      respondJson(exchange, 201, "{\"changesetId\":321,\"comment\":\"commit message\"}");
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "Team Project", TfvcAuthProvider.none()));
      TfvcChangeset changeset = client.createChangeset(TfvcChangesetCreateRequest.builder("commit message")
          .editRawText("$/Project/A.txt", "hello", 65001, 12)
          .addWorkItem(456)
          .build());
      assertEquals(321, changeset.getChangesetId(), "created changeset id");
      assertEquals("commit message", changeset.getComment(), "created comment");
    }
  }

  private void testUpdateChangesetCommentBuildsPatchPayload() throws Exception {
    try (MockServer server = new MockServer(exchange -> {
      assertEquals("PATCH", exchange.getRequestMethod(), "comment update method");
      assertEquals("/Team%20Project/_apis/tfvc/changesets/42", exchange.getRequestURI().getRawPath(),
          "comment update path");
      Map<String, String> query = query(exchange);
      assertEquals("7.1", query.get("api-version"), "comment update api-version");
      String body = readBody(exchange);
      assertContains(body, "\"changesetId\":42", "comment update changeset id");
      assertContains(body, "\"comment\":\"new comment\"", "comment update body");
      respondJson(exchange, 200, "{\"changesetId\":42,\"comment\":\"new comment\"}");
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "Team Project", TfvcAuthProvider.none()));
      TfvcChangeset changeset = client.updateChangesetComment(42, "new comment");
      assertEquals(42, changeset.getChangesetId(), "updated changeset id");
      assertEquals("new comment", changeset.getComment(), "updated comment");
    }
  }

  private void testUpdateChangesetCommentDoesNotRetryNonIdempotentPatch() throws Exception {
    AtomicInteger calls = new AtomicInteger();
    try (MockServer server = new MockServer(exchange -> {
      calls.incrementAndGet();
      assertEquals("PATCH", exchange.getRequestMethod(), "comment update method");
      respondJson(exchange, 503, "{\"message\":\"temporary\"}");
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "", TfvcAuthProvider.none()));
      try {
        client.updateChangesetComment(42, "new comment");
        fail("updateChangesetComment should fail on 503");
      } catch (TfvcHttpException expected) {
        assertEquals(503, expected.getStatusCode(), "comment update status");
      }
      assertEquals(1, calls.get(), "PATCH is not retried");
    }
  }

  private void testUpdateChangesetCommentEndpointMissingMapsToUnsupported() throws Exception {
    try (MockServer server = new MockServer(exchange ->
        respondJson(exchange, 405, "{\"message\":\"method not allowed\"}"))) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "", TfvcAuthProvider.none()));
      try {
        client.updateChangesetComment(42, "new comment");
        fail("missing comment update endpoint should be unsupported");
      } catch (TfvcUnsupportedOperationException expected) {
        assertTrue(expected.getMessage().contains("comment update"), "unsupported comment update message");
      }
    }
  }

  private void testErrorBodyIsRedacted() throws Exception {
    try (MockServer server = new MockServer(exchange ->
        respondJson(exchange, 401, "{\"message\":\"Authorization: Bearer abc token=secret password=hunter2\"}"))) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "", TfvcAuthProvider.none()));
      try {
        client.getItem("$/P/A.txt", TfvcVersionDescriptor.latest(), false);
        fail("getItem should fail on 401");
      } catch (TfvcHttpException expected) {
        assertTrue(!expected.getResponseBody().contains("abc"), "bearer token redacted");
        assertTrue(!expected.getResponseBody().contains("secret"), "token field redacted");
        assertTrue(!expected.getResponseBody().contains("hunter2"), "password field redacted");
      }
    }
  }

  private void testSecretRedactorHandlesJsonAndUriSecrets() {
    String body = "{\"access_token\":\"ACCESS_TOKEN_TEST_VALUE\",\"accessToken\":\"ACCESS_TOKEN_CAMEL_TEST_VALUE\"," +
        "\"refresh_token\":\"REFRESH_TOKEN_TEST_VALUE\",\"refreshToken\":\"REFRESH_TOKEN_CAMEL_TEST_VALUE\"," +
        "\"id_token\":\"ID_TOKEN_TEST_VALUE\",\"client_secret\":\"CLIENT_SECRET_TEST_VALUE\"," +
        "\"device_code\":\"DEVICE_CODE_TEST_VALUE\",\"password\":\"PASSWORD_TEST_VALUE\"," +
        "\"Authorization\":\"Basic BASIC_TEST_VALUE\",\"Set-Cookie\":\"COOKIE_TEST_VALUE\"}";
    String redacted = SecretRedactor.redact(body);
    assertTrue(!redacted.contains("ACCESS_TOKEN_TEST_VALUE"), "JSON access token redacted");
    assertTrue(!redacted.contains("ACCESS_TOKEN_CAMEL_TEST_VALUE"), "JSON camel access token redacted");
    assertTrue(!redacted.contains("REFRESH_TOKEN_TEST_VALUE"), "JSON refresh token redacted");
    assertTrue(!redacted.contains("REFRESH_TOKEN_CAMEL_TEST_VALUE"), "JSON camel refresh token redacted");
    assertTrue(!redacted.contains("ID_TOKEN_TEST_VALUE"), "JSON id token redacted");
    assertTrue(!redacted.contains("CLIENT_SECRET_TEST_VALUE"), "JSON client secret redacted");
    assertTrue(!redacted.contains("DEVICE_CODE_TEST_VALUE"), "JSON device code redacted");
    assertTrue(!redacted.contains("PASSWORD_TEST_VALUE"), "JSON password redacted");
    assertTrue(!redacted.contains("BASIC_TEST_VALUE"), "JSON authorization redacted");
    assertTrue(!redacted.contains("COOKIE_TEST_VALUE"), "JSON cookie redacted");
    String multiCookie = SecretRedactor.redact(
        "Cookie: innocuous=ok; FedAuth=FEDAUTH_TEST_VALUE; VssSessionToken=VSS_SESSION_TEST_VALUE");
    assertTrue(!multiCookie.contains("FEDAUTH_TEST_VALUE"), "FedAuth cookie redacted");
    assertTrue(!multiCookie.contains("VSS_SESSION_TEST_VALUE"), "VssSessionToken cookie redacted");

    URI uri = URI.create("https://USER_TEST_VALUE:PASSWORD_TEST_VALUE@dev.azure.example.invalid/tfs/DefaultCollection?pat=PAT_TEST_VALUE&api-version=7.1#token=TOKEN_TEST_VALUE");
    String safeUri = SecretRedactor.redactUri(uri);
    assertTrue(!safeUri.contains("USER_TEST_VALUE"), "URI user redacted");
    assertTrue(!safeUri.contains("PASSWORD_TEST_VALUE"), "URI password redacted");
    assertTrue(!safeUri.contains("PAT_TEST_VALUE"), "URI PAT query value redacted");
    assertTrue(!safeUri.contains("TOKEN_TEST_VALUE"), "URI token fragment value redacted");

    TfvcHttpException exception = new TfvcHttpException(401, uri, body);
    assertTrue(!exception.getMessage().contains("USER_TEST_VALUE"), "TFVC exception URI user redacted");
    assertTrue(!exception.getMessage().contains("PASSWORD_TEST_VALUE"), "TFVC exception URI password redacted");
    assertTrue(!exception.getMessage().contains("PAT_TEST_VALUE"), "TFVC exception URI PAT redacted");
    assertTrue(!exception.getResponseBody().contains("ACCESS_TOKEN_TEST_VALUE"), "TFVC exception JSON token redacted");
  }

  private void testAuthModesAreExplicit() {
    assertEquals(TfvcAuthMode.NONE, TfvcAuthProvider.none().mode(), "none auth mode");
    assertEquals(TfvcAuthMode.PAT, TfvcAuthProvider.pat("secret-pat-value").mode(), "pat auth mode");
    assertEquals(TfvcAuthMode.BEARER, TfvcAuthProvider.bearer("secret-token-value").mode(), "bearer auth mode");
    assertEquals(TfvcAuthMode.ENTRA_OAUTH, TfvcAuthProvider.entraOAuth("secret-token-value").mode(), "Entra OAuth auth mode");
    assertEquals(TfvcAuthMode.BASIC, TfvcAuthProvider.basic("user", "password").mode(), "basic auth mode");
  }

  private void testItemsBatchUsesPostAndExplicitApiVersion() throws Exception {
    try (MockServer server = new MockServer(exchange -> {
      assertEquals("POST", exchange.getRequestMethod(), "batch method");
      assertEquals("7.1", query(exchange).get("api-version"), "api-version");
      String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      assertTrue(body.contains("$/P/A.txt"), "batch body contains path");
      respondJson(exchange, 200,
          "{\"count\":1,\"value\":[{\"itemId\":99,\"version\":5,\"path\":\"$/P/A.txt\",\"contentMetadata\":{\"encoding\":65001}}]}");
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "", TfvcAuthProvider.none()));
      List<String> paths = new ArrayList<String>();
      paths.add("$/P/A.txt");
      List<TfvcItem> items = client.getItemsBatch(paths, TfvcVersionDescriptor.changeset(5));
      assertEquals(1, items.size(), "batch item count");
      assertEquals("$/P/A.txt", items.get(0).getPath(), "batch item path");
      assertEquals(Integer.valueOf(99), items.get(0).getItemId(), "batch item id");
      assertEquals(Integer.valueOf(65001), items.get(0).getEncoding(), "batch item encoding");
    }
  }

  private void testItemsBatchParsesBareArrayResponse() throws Exception {
    try (MockServer server = new MockServer(exchange -> {
      assertEquals("POST", exchange.getRequestMethod(), "batch array method");
      assertEquals("/_apis/tfvc/itembatch", exchange.getRequestURI().getRawPath(), "batch array path");
      assertEquals("7.1", query(exchange).get("api-version"), "batch array api-version");
      String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      assertTrue(body.contains("$/Project/configuration.iml"), "batch array body contains first path");
      assertTrue(body.contains("$/Project/Second.cs"), "batch array body contains second path");
      assertTrue(body.contains("\"recursionLevel\":\"None\""), "batch array body contains none recursion");
      assertTrue(body.contains("\"includeContentMetadata\":true"), "batch array body requests content metadata");
      respondJson(exchange, 200,
          "[{\"version\":311342,\"path\":\"$/Project/configuration.iml\",\"contentMetadata\":{\"encoding\":1252},\"url\":\"https://example.invalid/item\"},"
              + "{\"itemId\":100,\"version\":7,\"path\":\"$/Project/Second.cs\",\"hashValue\":\"abc\"}]");
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "", TfvcAuthProvider.none()));
      List<String> paths = new ArrayList<String>();
      paths.add("$/Project/configuration.iml");
      paths.add("$/Project/Second.cs");
      List<TfvcItem> items = client.getItemsBatch(paths, TfvcVersionDescriptor.latest());
      assertEquals(2, items.size(), "bare array batch item count");
      assertEquals("$/Project/configuration.iml", items.get(0).getPath(), "bare array item path");
      assertEquals(311342, items.get(0).getVersion(), "bare array item version");
      assertEquals(Integer.valueOf(1252), items.get(0).getEncoding(), "bare array item encoding");
      assertEquals("$/Project/Second.cs", items.get(1).getPath(), "bare array second item path");
      assertEquals(Integer.valueOf(100), items.get(1).getItemId(), "bare array second item id");
      assertEquals("abc", items.get(1).getHashValue(), "bare array second item hash");
    }
  }

  private void testItemsBatchParsesNestedValueResponse() throws Exception {
    try (MockServer server = new MockServer(exchange -> {
      assertEquals("POST", exchange.getRequestMethod(), "nested batch method");
      respondJson(exchange, 200,
          "{\"count\":2,\"value\":["
              + "[{\"itemId\":99,\"version\":5,\"path\":\"$/P/A.txt\",\"contentMetadata\":{\"encoding\":65001}}],"
              + "[{\"itemId\":100,\"version\":6,\"path\":\"$/P/B.txt\",\"hashValue\":\"abc\"},"
              + "{\"itemId\":101,\"version\":7,\"path\":\"$/P/C.txt\",\"isFolder\":true}]"
              + "]}");
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "", TfvcAuthProvider.none()));
      List<String> paths = new ArrayList<String>();
      paths.add("$/P/A.txt");
      paths.add("$/P");
      List<TfvcItem> items = client.getItemsBatch(paths, TfvcVersionDescriptor.latest());
      assertEquals(3, items.size(), "nested batch flattened item count");
      assertEquals("$/P/A.txt", items.get(0).getPath(), "nested first item path");
      assertEquals(Integer.valueOf(65001), items.get(0).getEncoding(), "nested first item encoding");
      assertEquals("$/P/B.txt", items.get(1).getPath(), "nested second item path");
      assertEquals("abc", items.get(1).getHashValue(), "nested second item hash");
      assertEquals("$/P/C.txt", items.get(2).getPath(), "nested third item path");
      assertTrue(items.get(2).isFolder(), "nested third item folder flag");
    }
  }

  private void testEndpointMissingMapsToUnsupportedForFallback() throws Exception {
    try (MockServer server = new MockServer(exchange ->
        respondJson(exchange, 404, "{\"message\":\"route not found\"}"))) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "", TfvcAuthProvider.none()));
      try {
        List<String> paths = new ArrayList<String>();
        paths.add("$/P/A.txt");
        client.getItemsBatch(paths, TfvcVersionDescriptor.latest());
        fail("missing itembatch endpoint should be unsupported");
      } catch (TfvcUnsupportedOperationException expected) {
        assertTrue(expected.getMessage().contains("item batch"), "unsupported endpoint message");
      }
    }
  }

  private void testChangesetChangesEndpointMissingMapsToUnsupportedForFallback() throws Exception {
    for (int status : new int[] {404, 405, 501}) {
      try (MockServer server = new MockServer(exchange -> {
        assertEquals("/_apis/tfvc/changesets/42/changes", exchange.getRequestURI().getRawPath(),
            "changeset changes endpoint path");
        respondJson(exchange, status, "{\"message\":\"route not found\"}");
      })) {
        RestTfvcClient client = new RestTfvcClient(config(server.uri(), "", TfvcAuthProvider.none()));
        try {
          client.getChangesetChanges(42, PageRequest.first(10));
          fail(status + " changeset changes failure should be unsupported");
        } catch (TfvcUnsupportedOperationException expected) {
          assertTrue(expected.getMessage().contains("changeset changes"), "unsupported changeset changes message");
        }
      }
    }
  }

  private void testCompositeClientUsesDocumentedFallbackOnlyForUnsupportedOperation() throws Exception {
    TfvcClient primary = new UnsupportedClient();
    LegacyTfvcFallbackAdapter fallback = new FallbackClient();
    CompositeTfvcClient composite = new CompositeTfvcClient(primary, fallback);
    TfvcItem item = composite.getItem("$/P/A.txt", TfvcVersionDescriptor.latest(), false);
    assertEquals("$/fallback", item.getPath(), "fallback item path");
    assertEquals("legacy workspace operation not available in REST", fallback.fallbackReason(), "fallback reason");
  }

  private void testListLabelsBuildsRequestDataQueryAndParsesPage() throws Exception {
    try (MockServer server = new MockServer(exchange -> {
      assertEquals("/Team%20Project/_apis/tfvc/labels", exchange.getRequestURI().getRawPath(), "labels path");
      Map<String, String> query = query(exchange);
      assertEquals("7.1", query.get("api-version"), "labels api-version");
      assertEquals("2", query.get("$top"), "labels top");
      assertEquals("4", query.get("$skip"), "labels skip");
      assertEquals("$/Project Folder", query.get("requestData.labelScope"), "labels scope");
      assertEquals("Release #1 + %", query.get("requestData.name"), "labels name");
      assertEquals("DOMAIN\\owner", query.get("requestData.owner"), "labels owner");
      respondJson(exchange, 200,
          "{\"count\":1,\"value\":[{\"id\":2882,\"name\":\"Release #1 + %\",\"description\":\"desc\",\"labelScope\":\"$/Project Folder\",\"modifiedDate\":\"2024-01-02T03:04:05Z\",\"owner\":{\"displayName\":\"Owner Display\",\"uniqueName\":\"DOMAIN\\\\owner\"},\"url\":\"u\"}]}");
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "Team Project", TfvcAuthProvider.none()));
      Page<TfvcLabel> page = client.listLabels("$/Project Folder", "Release #1 + %", "DOMAIN\\owner", new PageRequest(2, 4));
      assertEquals(1, page.getValues().size(), "labels count");
      assertEquals("Release #1 + %", page.getValues().get(0).getName(), "label name");
      assertEquals("desc", page.getValues().get(0).getDescription(), "label description");
      assertEquals("DOMAIN\\owner", page.getValues().get(0).getOwner().getUniqueName(), "label owner");
    }
  }

  private void testGetLabelItemsBuildsEncodedPathAndParsesPage() throws Exception {
    try (MockServer server = new MockServer(exchange -> {
      assertEquals("/_apis/tfvc/labels/Label%20%231%20%2B%20%25/items", exchange.getRequestURI().getRawPath(),
          "label items path");
      Map<String, String> query = query(exchange);
      assertEquals("7.1", query.get("api-version"), "label items api-version");
      assertEquals("2", query.get("$top"), "label items top");
      assertEquals("2", query.get("$skip"), "label items skip");
      respondJson(exchange, 200,
          "{\"count\":2,\"value\":[{\"version\":12,\"path\":\"$/Project Folder/File #1.cs\",\"isFolder\":false},{\"version\":12,\"path\":\"$/Проект/Папка\",\"isFolder\":true}]}");
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "", TfvcAuthProvider.none()));
      Page<TfvcItem> page = client.getLabelItems("Label #1 + %", new PageRequest(2, 2));
      assertEquals(2, page.getValues().size(), "label item count");
      assertEquals("$/Project Folder/File #1.cs", page.getValues().get(0).getPath(), "label item path");
      assertTrue(page.getValues().get(1).isFolder(), "label folder item");
    }
  }

  private void testListShelvesetsBuildsRequestDataQueryAndParsesPage() throws Exception {
    try (MockServer server = new MockServer(exchange -> {
      assertEquals("/_apis/tfvc/shelvesets", exchange.getRequestURI().getRawPath(), "shelvesets path");
      Map<String, String> query = query(exchange);
      assertEquals("7.1", query.get("api-version"), "shelvesets api-version");
      assertEquals("3", query.get("$top"), "shelvesets top");
      assertEquals("6", query.get("$skip"), "shelvesets skip");
      assertEquals("My first shelveset", query.get("requestData.name"), "shelvesets name");
      assertEquals("DOMAIN\\owner", query.get("requestData.owner"), "shelvesets owner");
      respondJson(exchange, 200,
          "{\"count\":1,\"value\":[{\"id\":\"My first shelveset;DOMAIN\\\\owner\",\"name\":\"My first shelveset\",\"owner\":{\"displayName\":\"Owner\",\"uniqueName\":\"DOMAIN\\\\owner\"},\"createdDate\":\"2024-01-02T03:04:05Z\",\"comment\":\"comment\"}]}");
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "", TfvcAuthProvider.none()));
      Page<TfvcShelveset> page = client.listShelvesets("My first shelveset", "DOMAIN\\owner", new PageRequest(3, 6));
      assertEquals(1, page.getValues().size(), "shelveset count");
      assertEquals("My first shelveset;DOMAIN\\owner", page.getValues().get(0).getId(), "shelveset id");
    }
  }

  private void testGetShelvesetChangesUsesShelvesetIdAndPagination() throws Exception {
    String shelvesetId = "My first shelveset;DOMAIN\\owner";
    try (MockServer server = new MockServer(exchange -> {
      assertEquals("/_apis/tfvc/shelvesets/changes", exchange.getRequestURI().getRawPath(), "shelveset changes path");
      Map<String, String> query = query(exchange);
      assertEquals("7.1", query.get("api-version"), "shelveset changes api-version");
      assertEquals(shelvesetId, query.get("shelvesetId"), "shelveset id");
      assertEquals("2", query.get("$top"), "shelveset changes top");
      assertEquals("2", query.get("$skip"), "shelveset changes skip");
      respondJson(exchange, 200,
          "{\"count\":2,\"value\":[{\"changeType\":\"add, edit, encoding\",\"item\":{\"path\":\"$/Project/Plus+File.cs\"}},{\"changeType\":\"delete\",\"item\":{\"version\":9,\"path\":\"$/Проект/Файл.cs\"}}]}");
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "", TfvcAuthProvider.none()));
      Page<TfvcChange> page = client.getShelvesetChanges(shelvesetId, new PageRequest(2, 2));
      assertEquals(2, page.getValues().size(), "shelveset changes count");
      assertEquals("add, edit, encoding", page.getValues().get(0).getChangeType(), "shelveset change type");
      assertEquals("$/Проект/Файл.cs", page.getValues().get(1).getItem().getPath(), "shelveset change unicode path");
    }
  }

  private void testGetShelvesetBuildsDetailsQueryAndParsesDeepFields() throws Exception {
    String shelvesetId = "My first shelveset;DOMAIN\\owner";
    try (MockServer server = new MockServer(exchange -> {
      assertEquals("/_apis/tfvc/shelvesets", exchange.getRequestURI().getRawPath(), "shelveset get path");
      Map<String, String> query = query(exchange);
      assertEquals("7.1", query.get("api-version"), "shelveset get api-version");
      assertEquals(shelvesetId, query.get("shelvesetId"), "shelveset get id");
      assertEquals("true", query.get("requestData.includeDetails"), "shelveset include details");
      assertEquals("true", query.get("requestData.includeWorkItems"), "shelveset include work items");
      assertEquals("5", query.get("requestData.maxChangeCount"), "shelveset max changes");
      respondJson(exchange, 200,
          "{\"id\":\"My first shelveset;DOMAIN\\\\owner\",\"name\":\"My first shelveset\",\"comment\":\"comment\",\"commentTruncated\":true,\"owner\":{\"displayName\":\"Owner\",\"uniqueName\":\"DOMAIN\\\\owner\"},\"createdDate\":\"2024-01-02T03:04:05Z\",\"changes\":[{\"changeType\":\"edit\",\"item\":{\"path\":\"$/Project/File.cs\"}}],\"workItems\":[{\"id\":22,\"title\":\"Bug\"}]}");
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "", TfvcAuthProvider.none()));
      TfvcShelveset shelveset = client.getShelveset(shelvesetId, true, true, 5);
      assertEquals("My first shelveset", shelveset.getName(), "shelveset get name");
      assertTrue(shelveset.isCommentTruncated(), "shelveset comment truncated");
      assertEquals(1, shelveset.getChanges().size(), "shelveset get changes");
      assertEquals("$/Project/File.cs", shelveset.getChanges().get(0).getItem().getPath(), "shelveset get change path");
      assertEquals(1, shelveset.getWorkItems().size(), "shelveset get work items");
      assertEquals(Integer.valueOf(22), shelveset.getWorkItems().get(0).getId(), "shelveset get work item id");
    }
  }

  private void testGetShelvesetWorkItemsParsesAssociatedWorkItems() throws Exception {
    try (MockServer server = new MockServer(exchange -> {
      assertEquals("/_apis/tfvc/shelvesets/workitems", exchange.getRequestURI().getRawPath(), "shelveset workitems path");
      assertEquals("My first shelveset;owner", query(exchange).get("shelvesetId"), "shelveset workitems id");
      respondJson(exchange, 200,
          "{\"count\":1,\"value\":[{\"id\":22,\"title\":\"Wrong output\",\"workItemType\":\"Bug\",\"state\":\"Done\",\"assignedTo\":\"Tester\",\"url\":\"u\",\"webUrl\":\"w\"}]}");
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "", TfvcAuthProvider.none()));
      List<TfvcWorkItem> items = client.getShelvesetWorkItems("My first shelveset;owner");
      assertEquals(1, items.size(), "work item count");
      assertEquals(Integer.valueOf(22), items.get(0).getId(), "work item id");
      assertEquals("Bug", items.get(0).getWorkItemType(), "work item type");
    }
  }

  private void testGetBranchesBuildsScopeAndIncludeDeletedQuery() throws Exception {
    try (MockServer server = new MockServer(exchange -> {
      assertEquals("/Team%20Project/_apis/tfvc/branches", exchange.getRequestURI().getRawPath(), "branches path");
      Map<String, String> query = query(exchange);
      assertEquals("7.1", query.get("api-version"), "branches api-version");
      assertEquals("$/Project Folder/Branch #1 + %", query.get("scopePath"), "branches scope path");
      assertEquals("true", query.get("includeDeleted"), "branches includeDeleted");
      respondJson(exchange, 200,
          "{\"count\":1,\"value\":[{\"path\":\"$/Project Folder/Branch #1 + %\",\"description\":\"Sample Branch\",\"url\":\"u\"}]}");
    })) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "Team Project", TfvcAuthProvider.none()));
      List<TfvcBranch> branches = client.getBranches("$/Project Folder/Branch #1 + %", true);
      assertEquals(1, branches.size(), "branches count");
      assertEquals("$/Project Folder/Branch #1 + %", branches.get(0).getPath(), "branch path");
    }
  }

  private void testReadOnlyEndpointAuthFailuresAreNotUnsupportedFallback() throws Exception {
    try (MockServer server = new MockServer(exchange ->
        respondJson(exchange, 403, "{\"message\":\"denied token=secret\"}"))) {
      RestTfvcClient client = new RestTfvcClient(config(server.uri(), "", TfvcAuthProvider.none()));
      try {
        client.listLabels("$/Project", "Release", "owner", PageRequest.first(1));
        fail("403 labels failure should not be unsupported fallback");
      } catch (TfvcHttpException expected) {
        assertEquals(403, expected.getStatusCode(), "labels auth status");
      }
      try {
        client.getShelvesetChanges("shelveset;owner", PageRequest.first(1));
        fail("403 shelveset changes failure should not be unsupported fallback");
      } catch (TfvcHttpException expected) {
        assertEquals(403, expected.getStatusCode(), "shelveset auth status");
      }
    }
  }

  private TfvcClientConfig config(URI uri, String project, TfvcAuthProvider authProvider) {
    return TfvcClientConfig.builder(uri)
        .project(project)
        .authProvider(authProvider)
        .requestTimeout(Duration.ofSeconds(5))
        .retryPolicy(new RetryPolicy(2, Duration.ZERO, Duration.ZERO))
        .build();
  }

  private static Map<String, String> query(HttpExchange exchange) {
    Map<String, String> values = new LinkedHashMap<String, String>();
    String rawQuery = exchange.getRequestURI().getRawQuery();
    if (rawQuery == null || rawQuery.isEmpty()) {
      return values;
    }
    for (String pair : rawQuery.split("&")) {
      String[] parts = pair.split("=", 2);
      values.put(decode(parts[0]), parts.length == 2 ? decode(parts[1]) : "");
    }
    return values;
  }

  private static String decode(String value) {
    return URLDecoder.decode(value, StandardCharsets.UTF_8);
  }

  private static void respondJson(HttpExchange exchange, int statusCode, String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    respondBytes(exchange, statusCode, "application/json", bytes);
  }

  private static void respondBytes(HttpExchange exchange, int statusCode, String contentType, byte[] bytes)
      throws IOException {
    exchange.getResponseHeaders().add("Content-Type", "application/json");
    if (contentType != null) {
      exchange.getResponseHeaders().set("Content-Type", contentType);
    }
    exchange.sendResponseHeaders(statusCode, bytes.length);
    try (OutputStream out = exchange.getResponseBody()) {
      out.write(bytes);
    }
  }

  private static String readBody(HttpExchange exchange) throws IOException {
    try (InputStream in = exchange.getRequestBody()) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  private void assertContains(String value, String expected, String message) {
    if (value == null || !value.contains(expected)) {
      failures.add(message + ": expected substring [" + expected + "] in [" + value + "]");
    }
  }

  private void assertEquals(Object expected, Object actual, String message) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      failures.add(message + ": expected=[" + expected + "] actual=[" + actual + "]");
    }
  }

  private void assertTrue(boolean condition, String message) {
    if (!condition) {
      failures.add(message);
    }
  }

  private void fail(String message) {
    failures.add(message);
  }

  private interface Handler {
    void handle(HttpExchange exchange) throws Exception;
  }

  private static final class MockServer implements AutoCloseable {
    private final HttpServer server;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private MockServer(Handler handler) throws IOException {
      server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      server.createContext("/", exchange -> {
        try {
          handler.handle(exchange);
        } catch (Throwable t) {
          byte[] bytes = ("{\"message\":\"" + t.getMessage() + "\"}").getBytes(StandardCharsets.UTF_8);
          exchange.sendResponseHeaders(500, bytes.length);
          try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
          }
        }
      });
      server.setExecutor(executor);
      server.start();
    }

    private URI uri() {
      return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    }

    @Override
    public void close() {
      server.stop(0);
      executor.shutdownNow();
    }
  }

  private static class UnsupportedClient extends EmptyClient {
    @Override
    public TfvcItem getItem(String path, TfvcVersionDescriptor version, boolean includeContent) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }
  }

  private static final class FallbackClient extends EmptyClient implements LegacyTfvcFallbackAdapter {
    @Override
    public TfvcItem getItem(String path, TfvcVersionDescriptor version, boolean includeContent) {
      return new TfvcItem(null, 0, "$/fallback", false, null, null, null, null);
    }

    @Override
    public String fallbackReason() {
      return "legacy workspace operation not available in REST";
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
