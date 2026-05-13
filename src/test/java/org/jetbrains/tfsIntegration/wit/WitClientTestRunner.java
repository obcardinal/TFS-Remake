package org.jetbrains.tfsIntegration.wit;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.Authenticator;
import java.net.CookieHandler;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Executor;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import org.jetbrains.tfsIntegration.tfvc.RetryPolicy;
import org.jetbrains.tfsIntegration.tfvc.TfvcAuthProvider;
import org.jetbrains.tfsIntegration.tfvc.TfvcClientConfig;

public final class WitClientTestRunner {
  private final List<String> failures = new ArrayList<String>();

  public static void main(String[] args) throws Exception {
    WitClientTestRunner runner = new WitClientTestRunner();
    runner.run();
  }

  private void run() throws Exception {
    testWiqlBuildsPostApiVersionTopAndPat();
    testBatchBuildsBodyAndParsesWorkItems();
    testBatchRejectsZeroIds();
    testBatchAcceptsOneAndExactly200Ids();
    testBatchRejectsMoreThan200Ids();
    testWiqlOneHopRelationsAreNotFlattened();
    testWiqlRelationMethodParsesOneHopRelations();
    testWiqlRelationMethodParsesTreeRootOrderAndDuplicates();
    testWiqlRelationMethodRejectsFlatResults();
    testWiqlMalformedRelationFailsDeterministically();
    testWiqlRelationFixtureParsesOneHop();
    testWiqlRelationFixtureParsesTreeDuplicates();
    testWiqlRelationFixtureParsesCustomRelationAttributes();
    testWiqlRelationFixtureRejectsFlatResult();
    testWiqlRelationFixtureRejectsRelationsNotArray();
    testWiqlRelationFixtureRejectsMalformedJson();
    testWitBatchFixtureParsesNonAsciiFields();
    testSavedQueryHierarchyBuildsGetAndParsesTree();
    testSavedQueryEndpointMissingMapsToUnsupported();
    testSavedQueryAuthFailureIsNotUnsupportedFallback();
    testWiqlRetriesTransportIOExceptionForIdempotentPost();
    testLinkChangesetBuildsJsonPatchArtifactLink();
    testLinkChangesetDoesNotRetryPatchFailure();
    testLinkChangesetDoesNotRetryTransportIOException();
    testLinkChangesetRejectsInvalidIds();
    testEndpointMissingMapsToUnsupported();
    testAuthFailureIsNotUnsupportedFallback();
    testBatchAuthFailureIsNotUnsupportedFallback();

    if (!failures.isEmpty()) {
      for (String failure : failures) {
        System.err.println(failure);
      }
      throw new AssertionError(failures.size() + " WIT client tests failed");
    }
    System.out.println("All WIT client tests passed");
  }

  private void testWiqlBuildsPostApiVersionTopAndPat() throws Exception {
    String pat = "secret-pat-value";
    try (MockServer server = new MockServer(exchange -> {
      assertEquals("POST", exchange.getRequestMethod(), "wiql method");
      assertEquals("/Team%20Project/_apis/wit/wiql", exchange.getRequestURI().getRawPath(), "wiql path");
      Map<String, String> query = query(exchange);
      assertEquals("7.1", query.get("api-version"), "wiql api-version");
      assertEquals("25", query.get("$top"), "wiql top");
      String expectedAuth = "Basic " + Base64.getEncoder().encodeToString((":" + pat).getBytes(StandardCharsets.UTF_8));
      assertEquals(expectedAuth, exchange.getRequestHeaders().getFirst("Authorization"), "wiql auth");
      String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      assertTrue(body.contains("SELECT [System.Id] FROM WorkItems"), "wiql body query");
      respondJson(exchange, 200, "{\"queryType\":\"flat\",\"workItems\":[{\"id\":101,\"url\":\"u101\"}]}");
    })) {
      RestWitClient client = new RestWitClient(config(server.uri(), "Team Project", TfvcAuthProvider.pat(pat)));
      WitQueryResult result = client.queryByWiql("SELECT [System.Id] FROM WorkItems", 25);
      assertEquals(1, result.getWorkItems().size(), "wiql result count");
      assertEquals(Integer.valueOf(101), result.getWorkItemIds().get(0), "wiql result id");
    }
  }

  private void testBatchBuildsBodyAndParsesWorkItems() throws Exception {
    try (MockServer server = new MockServer(exchange -> {
      assertEquals("POST", exchange.getRequestMethod(), "batch method");
      assertEquals("/_apis/wit/workitemsbatch", exchange.getRequestURI().getRawPath(), "batch path");
      assertEquals("7.1", query(exchange).get("api-version"), "batch api-version");
      String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      assertTrue(body.contains("\"ids\":[101,102]"), "batch ids");
      assertTrue(body.contains("\"fields\":[\"System.Id\",\"System.Title\"]"), "batch fields");
      assertTrue(body.contains("\"errorPolicy\":\"Omit\""), "batch error policy");
      respondJson(exchange, 200,
          "{\"count\":2,\"value\":[" +
              "{\"id\":101,\"rev\":3,\"fields\":{\"System.Id\":101,\"System.Title\":\"Fix unicode Файл\",\"System.State\":\"Active\",\"System.AssignedTo\":{\"displayName\":\"Owner Display\",\"uniqueName\":\"DOMAIN\\\\owner\"}}}," +
              "{\"id\":102,\"rev\":4,\"fields\":{\"System.Id\":102,\"System.Title\":\"Second\",\"System.State\":\"Closed\"}}" +
              "]}");
    })) {
      RestWitClient client = new RestWitClient(config(server.uri(), "", TfvcAuthProvider.none()));
      List<Integer> ids = new ArrayList<Integer>();
      ids.add(Integer.valueOf(101));
      ids.add(Integer.valueOf(102));
      List<String> fields = new ArrayList<String>();
      fields.add("System.Id");
      fields.add("System.Title");
      List<WitWorkItem> items = client.getWorkItemsBatch(ids, fields, "None", "Omit");
      assertEquals(2, items.size(), "batch result count");
      assertEquals(101, items.get(0).getId(), "batch first id");
      assertEquals("Fix unicode Файл", items.get(0).getField("System.Title"), "batch unicode title");
    }
  }

  private void testBatchRejectsMoreThan200Ids() throws Exception {
    RestWitClient client = new RestWitClient(config(URI.create("https://dev.azure.com/example"), "", TfvcAuthProvider.none()));
    List<Integer> ids = new ArrayList<Integer>();
    for (int i = 0; i < 201; i++) {
      ids.add(Integer.valueOf(i + 1));
    }
    try {
      client.getWorkItemsBatch(ids, new ArrayList<String>(), "None", "Omit");
      fail("batch should reject more than 200 ids");
    } catch (IllegalArgumentException expected) {
      assertTrue(expected.getMessage().contains("200"), "batch limit message");
    }
  }

  private void testBatchRejectsZeroIds() throws Exception {
    RestWitClient client = new RestWitClient(config(URI.create("https://dev.azure.com/example"), "", TfvcAuthProvider.none()));
    try {
      client.getWorkItemsBatch(new ArrayList<Integer>(), new ArrayList<String>(), "None", "Omit");
      fail("batch should reject empty ids");
    } catch (IllegalArgumentException expected) {
      assertTrue(expected.getMessage().contains("ids"), "empty ids message");
    }
  }

  private void testBatchAcceptsOneAndExactly200Ids() throws Exception {
    final int[] requestCount = new int[] { 0 };
    try (MockServer server = new MockServer(exchange -> {
      requestCount[0]++;
      String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      if (requestCount[0] == 1) {
        assertTrue(body.contains("\"ids\":[101]"), "one-id batch body");
        respondJson(exchange, 200, "{\"count\":1,\"value\":[{\"id\":101,\"rev\":1,\"fields\":{\"System.Id\":101}}]}");
      } else {
        assertTrue(body.contains("\"ids\":[1,2,3"), "200-id batch body starts");
        assertTrue(body.contains(",200]"), "200-id batch body ends");
        respondJson(exchange, 200, "{\"count\":0,\"value\":[]}");
      }
    })) {
      RestWitClient client = new RestWitClient(config(server.uri(), "", TfvcAuthProvider.none()));
      List<Integer> oneId = new ArrayList<Integer>();
      oneId.add(Integer.valueOf(101));
      client.getWorkItemsBatch(oneId, new ArrayList<String>(), "None", "Omit");

      List<Integer> twoHundred = new ArrayList<Integer>();
      for (int i = 0; i < 200; i++) {
        twoHundred.add(Integer.valueOf(i + 1));
      }
      client.getWorkItemsBatch(twoHundred, new ArrayList<String>(), "None", "Omit");

      assertEquals(2, requestCount[0], "one and exact-boundary batch request count");
    }
  }

  private void testWiqlOneHopRelationsAreNotFlattened() throws Exception {
    try (MockServer server = new MockServer(exchange -> {
      assertEquals("POST", exchange.getRequestMethod(), "one-hop wiql method");
      assertEquals("/_apis/wit/wiql", exchange.getRequestURI().getRawPath(), "one-hop wiql path");
      assertEquals("7.1", query(exchange).get("api-version"), "one-hop wiql api-version");
      respondJson(exchange, 200,
          "{\"queryType\":\"oneHop\",\"queryResultType\":\"workItemLink\"," +
              "\"workItemRelations\":[" +
              "{\"target\":{\"id\":101,\"url\":\"u101\"}}," +
              "{\"rel\":\"System.LinkTypes.Hierarchy-Forward\",\"source\":{\"id\":101,\"url\":\"u101\"},\"target\":{\"id\":102,\"url\":\"u102\"}}" +
              "]}");
    })) {
      RestWitClient client = new RestWitClient(config(server.uri(), "", TfvcAuthProvider.none()));
      WitQueryResult result = client.queryByWiql(
          "SELECT [System.Id] FROM WorkItemLinks WHERE [Source].[System.Id] >= 0 MODE (Recursive)", 0);
      assertEquals("oneHop", result.getQueryType(), "one-hop query type");
      assertEquals("workItemLink", result.getQueryResultType(), "one-hop result type");
      assertEquals(2, result.getWorkItemRelations().size(), "one-hop relation rows parsed");
      assertEquals(0, result.getWorkItems().size(), "one-hop relations must not be exposed as flat work items");
      assertEquals(0, result.getWorkItemIds().size(), "one-hop relation ids must not be flattened");
      assertEquals(2, result.getRelationWorkItemIds().size(), "one-hop relation ids use separate accessor");
    }
  }

  private void testWiqlRelationMethodParsesOneHopRelations() throws Exception {
    try (MockServer server = new MockServer(exchange -> {
      assertEquals("POST", exchange.getRequestMethod(), "one-hop relation method");
      respondJson(exchange, 200,
          "{\"queryType\":\"oneHop\",\"queryResultType\":\"workItemLink\",\"asOf\":\"2024-01-02T03:04:05Z\"," +
              "\"workItemRelations\":[" +
              "{\"target\":{\"id\":101,\"url\":\"u101\"}}," +
              "{\"rel\":\"System.LinkTypes.Hierarchy-Forward\",\"source\":{\"id\":101,\"url\":\"u101\"},\"target\":{\"id\":102,\"url\":\"u102\"}}" +
              "]}");
    })) {
      RestWitClient client = new RestWitClient(config(server.uri(), "", TfvcAuthProvider.none()));
      WitQueryResult result = client.queryRelationsByWiql("SELECT [System.Id] FROM WorkItemLinks", 0);
      assertEquals("oneHop", result.getQueryType(), "one-hop relation query type");
      assertEquals("workItemLink", result.getQueryResultType(), "one-hop relation result type");
      assertEquals("2024-01-02T03:04:05Z", result.getAsOf(), "one-hop asOf");
      assertEquals(2, result.getWorkItemRelations().size(), "one-hop relation count");
      assertTrue(result.getWorkItemRelations().get(0).isRoot(), "first one-hop row is root");
      assertEquals(0, result.getWorkItemRelations().get(0).getSourceIdOrRoot(), "root source id compatibility value");
      assertEquals(Integer.valueOf(101), result.getWorkItemRelations().get(0).getTargetId(), "root target id");
      assertEquals(Integer.valueOf(101), result.getWorkItemRelations().get(1).getSourceId(), "edge source id");
      assertEquals(Integer.valueOf(102), result.getWorkItemRelations().get(1).getTargetId(), "edge target id");
      assertEquals("System.LinkTypes.Hierarchy-Forward", result.getWorkItemRelations().get(1).getRel(), "edge relation type");
    }
  }

  private void testWiqlRelationMethodParsesTreeRootOrderAndDuplicates() throws Exception {
    try (MockServer server = new MockServer(exchange -> respondJson(exchange, 200,
        "{\"queryType\":\"tree\",\"queryResultType\":\"workItemLink\"," +
            "\"workItemRelations\":[" +
            "{\"target\":{\"id\":201,\"url\":\"u201\"}}," +
            "{\"rel\":\"System.LinkTypes.Hierarchy-Forward\",\"source\":{\"id\":201,\"url\":\"u201\"},\"target\":{\"id\":202,\"url\":\"u202\"}}," +
            "{\"rel\":\"System.LinkTypes.Hierarchy-Forward\",\"source\":{\"id\":201,\"url\":\"u201\"},\"target\":{\"id\":202,\"url\":\"u202\"}}," +
            "{\"rel\":\"System.LinkTypes.Hierarchy-Forward\",\"source\":{\"id\":202,\"url\":\"u202\"},\"target\":{\"id\":203,\"url\":\"u203\"}}" +
            "]}"))) {
      RestWitClient client = new RestWitClient(config(server.uri(), "", TfvcAuthProvider.none()));
      WitQueryResult result = client.queryRelationsByWiql(
          "SELECT [System.Id] FROM WorkItemLinks WHERE [Source].[System.Id] >= 0 MODE (Recursive)", 0);

      assertEquals("tree", result.getQueryType(), "tree relation query type");
      assertEquals(4, result.getWorkItemRelations().size(), "tree relation count preserves duplicates");
      assertEquals(0, result.getWorkItemRelations().get(0).getIndex(), "tree first relation index");
      assertEquals(1, result.getWorkItemRelations().get(1).getIndex(), "tree second relation index");
      assertEquals(2, result.getWorkItemRelations().get(2).getIndex(), "tree duplicate relation index");
      assertEquals(Integer.valueOf(202), result.getWorkItemRelations().get(1).getTargetId(), "tree first duplicate target");
      assertEquals(Integer.valueOf(202), result.getWorkItemRelations().get(2).getTargetId(), "tree second duplicate target");
      List<Integer> relationIds = result.getRelationWorkItemIds();
      assertEquals(3, relationIds.size(), "tree relation id accessor dedupes ids only");
      assertEquals(Integer.valueOf(201), relationIds.get(0), "tree first unique id");
      assertEquals(Integer.valueOf(202), relationIds.get(1), "tree second unique id");
      assertEquals(Integer.valueOf(203), relationIds.get(2), "tree third unique id");
      assertEquals(0, result.getWorkItemIds().size(), "tree relation ids are not exposed as flat ids");
    }
  }

  private void testWiqlRelationMethodRejectsFlatResults() throws Exception {
    try (MockServer server = new MockServer(exchange ->
        respondJson(exchange, 200, "{\"queryType\":\"flat\",\"queryResultType\":\"workItem\",\"workItems\":[{\"id\":101,\"url\":\"u101\"}]}"))) {
      RestWitClient client = new RestWitClient(config(server.uri(), "", TfvcAuthProvider.none()));
      try {
        client.queryRelationsByWiql("SELECT [System.Id] FROM WorkItems", 0);
        fail("relation-only method should reject flat result");
      } catch (WitUnsupportedOperationException expected) {
        assertTrue(expected.getMessage().contains("link"), "flat rejection reason");
      }
    }
  }

  private void testWiqlMalformedRelationFailsDeterministically() throws Exception {
    try (MockServer server = new MockServer(exchange ->
        respondJson(exchange, 200,
            "{\"queryType\":\"tree\",\"queryResultType\":\"workItemLink\",\"workItemRelations\":[{\"source\":{\"id\":101,\"url\":\"u101\"}}]}"))) {
      RestWitClient client = new RestWitClient(config(server.uri(), "", TfvcAuthProvider.none()));
      try {
        client.queryRelationsByWiql("SELECT [System.Id] FROM WorkItemLinks", 0);
        fail("malformed relation without target should fail");
      } catch (WitException expected) {
        assertTrue(expected.getMessage().contains("parse"), "malformed relation parse error");
      }
    }
  }

  private void testWiqlRelationFixtureParsesOneHop() throws Exception {
    try (MockServer server = new MockServer(exchange ->
        respondJson(exchange, 200, WitRelationFixtureSupport.text("one-hop/basic-root-edge.json")))) {
      RestWitClient client = new RestWitClient(config(server.uri(), "", TfvcAuthProvider.none()));
      WitQueryResult result = client.queryRelationsByWiql("SELECT [System.Id] FROM WorkItemLinks", 0);

      assertEquals("oneHop", result.getQueryType(), "fixture one-hop query type");
      assertEquals(4, result.getWorkItemRelations().size(), "fixture one-hop relation rows");
      assertEquals(0, result.getWorkItemIds().size(), "fixture one-hop must not expose flat ids");
      assertEquals(Integer.valueOf(200), result.getWorkItemRelations().get(0).getSourceId(),
          "fixture one-hop first source");
      assertEquals(Integer.valueOf(201), result.getWorkItemRelations().get(0).getTargetId(),
          "fixture one-hop first target");
    }
  }

  private void testWiqlRelationFixtureParsesTreeDuplicates() throws Exception {
    try (MockServer server = new MockServer(exchange ->
        respondJson(exchange, 200, WitRelationFixtureSupport.text("tree/root-duplicates.json")))) {
      RestWitClient client = new RestWitClient(config(server.uri(), "", TfvcAuthProvider.none()));
      WitQueryResult result = client.queryRelationsByWiql(
          "SELECT [System.Id] FROM WorkItemLinks WHERE [Source].[System.Id] >= 0 MODE (Recursive)", 0);

      assertEquals("tree", result.getQueryType(), "fixture tree query type");
      assertEquals(4, result.getWorkItemRelations().size(), "fixture tree preserves duplicate rows");
      assertTrue(result.getWorkItemRelations().get(0).isRoot(), "fixture tree first row root");
      assertEquals(Integer.valueOf(302), result.getWorkItemRelations().get(1).getTargetId(),
          "fixture tree first duplicate target");
      assertEquals(Integer.valueOf(302), result.getWorkItemRelations().get(2).getTargetId(),
          "fixture tree second duplicate target");
      assertEquals(3, result.getRelationWorkItemIds().size(), "fixture tree relation ids deduped only for hydration");
      assertEquals(0, result.getWorkItemIds().size(), "fixture tree must not expose flat ids");
    }
  }

  private void testWiqlRelationFixtureParsesCustomRelationAttributes() throws Exception {
    try (MockServer server = new MockServer(exchange ->
        respondJson(exchange, 200, WitRelationFixtureSupport.text("one-hop/custom-link-non-ascii.json")))) {
      RestWitClient client = new RestWitClient(config(server.uri(), "", TfvcAuthProvider.none()));
      WitQueryResult result = client.queryRelationsByWiql("SELECT [System.Id] FROM WorkItemLinks", 0);

      assertEquals("one-hop", result.getQueryType(), "fixture custom relation query type alias");
      assertEquals(1, result.getWorkItemRelations().size(), "fixture custom relation count");
      WitWorkItemRelation relation = result.getWorkItemRelations().get(0);
      assertEquals("Custom.LinkTypes.Blocked-Forward", relation.getRel(), "fixture custom relation rel");
      assertEquals("https://example.invalid/_apis/wit/workItems/401/relations/402", relation.getUrl(),
          "fixture custom relation url");
      assertEquals("Блокирует", relation.getAttributes().get("name"), "fixture custom relation unicode attribute");
      assertEquals("Причина #1 + 50%", relation.getAttributes().get("comment"),
          "fixture custom relation attribute punctuation");
    }
  }

  private void testWiqlRelationFixtureRejectsFlatResult() throws Exception {
    try (MockServer server = new MockServer(exchange ->
        respondJson(exchange, 200, WitRelationFixtureSupport.text("flat/flat-result.json")))) {
      RestWitClient client = new RestWitClient(config(server.uri(), "", TfvcAuthProvider.none()));
      try {
        client.queryRelationsByWiql("SELECT [System.Id] FROM WorkItems", 0);
        fail("fixture flat result should be rejected by relation method");
      } catch (WitUnsupportedOperationException expected) {
        assertTrue(expected.getMessage().contains("link"), "fixture flat rejection reason");
      }
    }
  }

  private void testWiqlRelationFixtureRejectsRelationsNotArray() throws Exception {
    try (MockServer server = new MockServer(exchange ->
        respondJson(exchange, 200, WitRelationFixtureSupport.text("malformed/relations-not-array.json")))) {
      RestWitClient client = new RestWitClient(config(server.uri(), "", TfvcAuthProvider.none()));
      try {
        client.queryRelationsByWiql("SELECT [System.Id] FROM WorkItemLinks", 0);
        fail("fixture object workItemRelations should fail deterministically");
      } catch (WitException expected) {
        assertTrue(expected.getMessage().contains("parse"), "fixture schema failure parse message");
      }
    }
  }

  private void testWiqlRelationFixtureRejectsMalformedJson() throws Exception {
    try (MockServer server = new MockServer(exchange ->
        respondJson(exchange, 200, WitRelationFixtureSupport.text("malformed/malformed-json.json")))) {
      RestWitClient client = new RestWitClient(config(server.uri(), "", TfvcAuthProvider.none()));
      try {
        client.queryRelationsByWiql("SELECT [System.Id] FROM WorkItemLinks", 0);
        fail("fixture malformed JSON should fail deterministically");
      } catch (WitException expected) {
        assertTrue(expected.getMessage().contains("JSON"), "fixture syntax failure JSON message");
      }
    }
  }

  private void testWitBatchFixtureParsesNonAsciiFields() throws Exception {
    List<WitWorkItem> items = WitRelationFixtureSupport.workItemsBatch("hydration/workitemsbatch-non-ascii.json");

    assertEquals(12, items.size(), "fixture hydration item count");
    assertEquals(101, items.get(0).getId(), "fixture hydration first id");
    assertEquals("Источник 101", items.get(0).getField("System.Title"), "fixture hydration unicode title");
    assertEquals("Блокер 401", items.get(8).getField("System.Title"), "fixture hydration custom unicode title");
  }

  private void testSavedQueryHierarchyBuildsGetAndParsesTree() throws Exception {
    final int[] requestCount = new int[] { 0 };
    try (MockServer server = new MockServer(exchange -> {
      requestCount[0]++;
      assertEquals("GET", exchange.getRequestMethod(), "saved queries method");
      Map<String, String> query = query(exchange);
      assertEquals("7.1", query.get("api-version"), "saved queries api-version");
      assertEquals("all", query.get("$expand"), "saved queries expand");
      if (requestCount[0] == 1) {
        assertEquals("/Team%20Project/_apis/wit/queries", exchange.getRequestURI().getRawPath(),
            "saved query hierarchy path");
        assertEquals("2", query.get("$depth"), "saved query hierarchy depth");
        respondJson(exchange, 200,
            "{\"id\":\"root\",\"name\":\"Shared Queries\",\"path\":\"Shared Queries\",\"isFolder\":true,\"hasChildren\":true," +
                "\"children\":[" +
                "{\"id\":\"folder1\",\"name\":\"Team\",\"path\":\"Shared Queries/Team\",\"isFolder\":true,\"children\":[" +
                "{\"id\":\"flat1\",\"name\":\"Active Bugs\",\"path\":\"Shared Queries/Team/Active Bugs\",\"isFolder\":false,\"queryType\":\"flat\",\"wiql\":\"SELECT [System.Id] FROM WorkItems\"}" +
                "]}," +
                "{\"id\":\"tree1\",\"name\":\"Hierarchy\",\"path\":\"Shared Queries/Hierarchy\",\"isFolder\":false,\"queryType\":\"tree\",\"wiql\":\"SELECT [System.Id] FROM WorkItemLinks\"}" +
                "]}");
      } else {
        assertEquals("/Team%20Project/_apis/wit/queries/Shared%20Queries/Team",
            exchange.getRequestURI().getRawPath(), "saved query folder path");
        assertEquals("1", query.get("$depth"), "saved query folder depth");
        respondJson(exchange, 200,
            "{\"id\":\"folder1\",\"name\":\"Team\",\"path\":\"Shared Queries/Team\",\"isFolder\":true,\"children\":[]}");
      }
    })) {
      RestWitClient client = new RestWitClient(config(server.uri(), "Team Project", TfvcAuthProvider.none()));

      WitSavedQuery root = client.getSavedQueryHierarchy(2);
      assertEquals(WitSavedQueryKind.FOLDER, root.getKind(), "saved query root kind");
      assertEquals("Shared Queries", root.getName(), "saved query root name");
      assertEquals(2, root.getChildren().size(), "saved query root child count");
      WitSavedQuery folder = root.getChildren().get(0);
      assertEquals(WitSavedQueryKind.FOLDER, folder.getKind(), "saved query folder kind");
      assertEquals(1, folder.getChildren().size(), "saved query nested child count");
      assertEquals(WitSavedQueryKind.FLAT, folder.getChildren().get(0).getKind(), "saved query flat kind");
      assertEquals("SELECT [System.Id] FROM WorkItems", folder.getChildren().get(0).getQueryText(),
          "saved query flat wiql");
      assertEquals(WitSavedQueryKind.TREE, root.getChildren().get(1).getKind(), "saved query tree kind");

      WitSavedQuery loadedFolder = client.getSavedQuery("Shared Queries/Team", 1);
      assertEquals(WitSavedQueryKind.FOLDER, loadedFolder.getKind(), "saved query explicit folder kind");
      assertEquals(2, requestCount[0], "saved query request count");
    }
  }

  private void testSavedQueryEndpointMissingMapsToUnsupported() throws Exception {
    try (MockServer server = new MockServer(exchange ->
        respondJson(exchange, 404, "{\"message\":\"route not found\"}"))) {
      RestWitClient client = new RestWitClient(config(server.uri(), "", TfvcAuthProvider.none()));
      try {
        client.getSavedQueryHierarchy(2);
        fail("missing saved queries endpoint should be unsupported");
      } catch (WitUnsupportedOperationException expected) {
        assertTrue(expected.getMessage().contains("saved queries"), "unsupported saved queries message");
      }
    }
  }

  private void testSavedQueryAuthFailureIsNotUnsupportedFallback() throws Exception {
    try (MockServer server = new MockServer(exchange ->
        respondJson(exchange, 401, "{\"message\":\"Authorization: Bearer abc token=secret\"}"))) {
      RestWitClient client = new RestWitClient(config(server.uri(), "", TfvcAuthProvider.none()));
      try {
        client.getSavedQueryHierarchy(2);
        fail("401 saved queries failure should not become unsupported fallback");
      } catch (WitHttpException expected) {
        assertEquals(401, expected.getStatusCode(), "401 saved queries status");
        assertTrue(!expected.getResponseBody().contains("abc"), "saved queries auth token redacted");
        assertTrue(!expected.getResponseBody().contains("secret"), "saved queries token value redacted");
      }
    }
  }

  private void testLinkChangesetBuildsJsonPatchArtifactLink() throws Exception {
    final int[] requestCount = new int[] { 0 };
    try (MockServer server = new MockServer(exchange -> {
      requestCount[0]++;
      assertEquals("PATCH", exchange.getRequestMethod(), "link changeset method");
      assertEquals("/Team%20Project/_apis/wit/workitems/456", exchange.getRequestURI().getRawPath(),
          "link changeset path");
      assertEquals("7.1", query(exchange).get("api-version"), "link changeset api-version");
      assertEquals("application/json-patch+json", exchange.getRequestHeaders().getFirst("Content-Type"),
          "link changeset content type");
      String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      assertTrue(body.contains("\"op\":\"add\""), "link changeset add op");
      assertTrue(body.contains("\"path\":\"/relations/-\""), "link changeset relation append path");
      assertTrue(body.contains("\"rel\":\"ArtifactLink\""), "link changeset artifact relation");
      assertTrue(body.contains("\"url\":\"vstfs:///VersionControl/Changeset/321\""), "link changeset artifact url");
      assertTrue(body.contains("\"name\":\"Fixed in Changeset\""), "link changeset relation name");
      respondJson(exchange, 200, "{\"id\":456}");
    })) {
      RestWitClient client = new RestWitClient(config(server.uri(), "Team Project", TfvcAuthProvider.none()));
      client.linkChangeset(456, 321);
      assertEquals(1, requestCount[0], "link changeset request count");
    }
  }

  private void testLinkChangesetDoesNotRetryPatchFailure() throws Exception {
    final int[] requestCount = new int[] { 0 };
    try (MockServer server = new MockServer(exchange -> {
      requestCount[0]++;
      assertEquals("PATCH", exchange.getRequestMethod(), "link failure method");
      respondJson(exchange, 503, "{\"message\":\"temporary\"}");
    })) {
      RestWitClient client = new RestWitClient(config(server.uri(), "", TfvcAuthProvider.none()));
      try {
        client.linkChangeset(456, 321);
        fail("link changeset PATCH failure should throw");
      } catch (WitHttpException expected) {
        assertEquals(503, expected.getStatusCode(), "link failure status");
      }
      assertEquals(1, requestCount[0], "link changeset PATCH must not retry");
    }
  }

  private void testLinkChangesetRejectsInvalidIds() throws Exception {
    RestWitClient client = new RestWitClient(config(URI.create("https://dev.azure.com/example"), "", TfvcAuthProvider.none()));
    try {
      client.linkChangeset(0, 321);
      fail("zero work item id should be rejected");
    } catch (IllegalArgumentException expected) {
      assertTrue(expected.getMessage().contains("workItemId"), "invalid work item id message");
    }
    try {
      client.linkChangeset(456, 0);
      fail("zero changeset id should be rejected");
    } catch (IllegalArgumentException expected) {
      assertTrue(expected.getMessage().contains("changesetId"), "invalid changeset id message");
    }
  }

  private void testWiqlRetriesTransportIOExceptionForIdempotentPost() throws Exception {
    FlakyHttpClient httpClient = new FlakyHttpClient(
        1,
        200,
        "{\"queryType\":\"flat\",\"workItems\":[{\"id\":101,\"url\":\"u101\"}]}");
    RestWitClient client = new RestWitClient(
        config(URI.create("https://dev.azure.example.invalid/org"), "", TfvcAuthProvider.none()),
        httpClient);
    WitQueryResult result = client.queryByWiql("SELECT [System.Id] FROM WorkItems", 0);
    assertEquals(1, result.getWorkItemIds().size(), "transport-retried WIQL result count");
    assertEquals(2, httpClient.sendCount, "WIQL transport retry count");
  }

  private void testLinkChangesetDoesNotRetryTransportIOException() throws Exception {
    FlakyHttpClient httpClient = new FlakyHttpClient(1, 200, "{}");
    RestWitClient client = new RestWitClient(
        config(URI.create("https://dev.azure.example.invalid/org"), "", TfvcAuthProvider.none()),
        httpClient);
    try {
      client.linkChangeset(123, 456);
      fail("PATCH transport failure should not be retried");
    } catch (IOException expected) {
      assertEquals(1, httpClient.sendCount, "PATCH transport retry count");
    }
  }

  private void testEndpointMissingMapsToUnsupported() throws Exception {
    try (MockServer server = new MockServer(exchange ->
        respondJson(exchange, 404, "{\"message\":\"route not found\"}"))) {
      RestWitClient client = new RestWitClient(config(server.uri(), "", TfvcAuthProvider.none()));
      try {
        client.queryByWiql("SELECT [System.Id] FROM WorkItems", 0);
        fail("missing WIQL endpoint should be unsupported");
      } catch (WitUnsupportedOperationException expected) {
        assertTrue(expected.getMessage().contains("WIQL"), "unsupported WIQL message");
      }
    }
  }

  private void testBatchAuthFailureIsNotUnsupportedFallback() throws Exception {
    try (MockServer server = new MockServer(exchange ->
        respondJson(exchange, 401, "{\"message\":\"Authorization: Bearer abc token=secret\"}"))) {
      RestWitClient client = new RestWitClient(config(server.uri(), "", TfvcAuthProvider.none()));
      List<Integer> ids = new ArrayList<Integer>();
      ids.add(Integer.valueOf(101));
      try {
        client.getWorkItemsBatch(ids, new ArrayList<String>(), "None", "Omit");
        fail("401 batch failure should not become unsupported fallback");
      } catch (WitHttpException expected) {
        assertEquals(401, expected.getStatusCode(), "401 batch status");
        assertTrue(!expected.getResponseBody().contains("abc"), "batch auth token redacted");
        assertTrue(!expected.getResponseBody().contains("secret"), "batch token value redacted");
      }
    }
  }

  private void testAuthFailureIsNotUnsupportedFallback() throws Exception {
    try (MockServer server = new MockServer(exchange ->
        respondJson(exchange, 403, "{\"message\":\"Authorization: Bearer abc token=secret\"}"))) {
      RestWitClient client = new RestWitClient(config(server.uri(), "", TfvcAuthProvider.none()));
      try {
        client.queryByWiql("SELECT [System.Id] FROM WorkItems", 0);
        fail("403 WIQL failure should not become unsupported fallback");
      } catch (WitHttpException expected) {
        assertEquals(403, expected.getStatusCode(), "403 status");
        assertTrue(!expected.getResponseBody().contains("abc"), "auth token redacted");
        assertTrue(!expected.getResponseBody().contains("secret"), "token value redacted");
      }
    }
  }

  private static TfvcClientConfig config(URI serverUri, String project, TfvcAuthProvider authProvider) {
    return TfvcClientConfig.builder(serverUri)
        .project(project)
        .apiVersion("7.1")
        .authProvider(authProvider)
        .requestTimeout(Duration.ofSeconds(5))
        .retryPolicy(new RetryPolicy(2, Duration.ZERO, Duration.ZERO))
        .userAgent("wit-test")
        .build();
  }

  private static Map<String, String> query(HttpExchange exchange) {
    Map<String, String> result = new LinkedHashMap<String, String>();
    String raw = exchange.getRequestURI().getRawQuery();
    if (raw == null || raw.isEmpty()) {
      return result;
    }
    String[] pairs = raw.split("&");
    for (String pair : pairs) {
      int index = pair.indexOf('=');
      String key = index < 0 ? pair : pair.substring(0, index);
      String value = index < 0 ? "" : pair.substring(index + 1);
      result.put(decode(key), decode(value));
    }
    return result;
  }

  private static String decode(String value) {
    return URLDecoder.decode(value, StandardCharsets.UTF_8);
  }

  private static void respondJson(HttpExchange exchange, int status, String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "application/json");
    exchange.sendResponseHeaders(status, bytes.length);
    try (OutputStream out = exchange.getResponseBody()) {
      out.write(bytes);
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
    private final ExecutorService executor = Executors.newCachedThreadPool();

    private MockServer(final Handler handler) throws IOException {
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

  private static final class FlakyHttpClient extends HttpClient {
    private final int failureCount;
    private final int statusCode;
    private final byte[] responseBody;
    private int sendCount;

    private FlakyHttpClient(int failureCount, int statusCode, String responseBody) {
      this.failureCount = failureCount;
      this.statusCode = statusCode;
      this.responseBody = responseBody.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public Optional<CookieHandler> cookieHandler() {
      return Optional.empty();
    }

    @Override
    public Optional<Duration> connectTimeout() {
      return Optional.of(Duration.ofSeconds(5));
    }

    @Override
    public Redirect followRedirects() {
      return Redirect.NEVER;
    }

    @Override
    public Optional<ProxySelector> proxy() {
      return Optional.empty();
    }

    @Override
    public SSLContext sslContext() {
      try {
        return SSLContext.getDefault();
      } catch (Exception e) {
        throw new IllegalStateException(e);
      }
    }

    @Override
    public SSLParameters sslParameters() {
      return new SSLParameters();
    }

    @Override
    public Optional<Authenticator> authenticator() {
      return Optional.empty();
    }

    @Override
    public Version version() {
      return Version.HTTP_1_1;
    }

    @Override
    public Optional<Executor> executor() {
      return Optional.empty();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> responseBodyHandler)
        throws IOException {
      sendCount++;
      if (sendCount <= failureCount) {
        throw new IOException("transient WIT transport failure");
      }
      return new StaticHttpResponse<T>(request, statusCode, (T) responseBody);
    }

    @Override
    public <T> CompletableFuture<HttpResponse<T>> sendAsync(HttpRequest request,
                                                            HttpResponse.BodyHandler<T> responseBodyHandler) {
      CompletableFuture<HttpResponse<T>> future = new CompletableFuture<HttpResponse<T>>();
      future.completeExceptionally(new UnsupportedOperationException("sendAsync is not used by these tests"));
      return future;
    }

    @Override
    public <T> CompletableFuture<HttpResponse<T>> sendAsync(
        HttpRequest request,
        HttpResponse.BodyHandler<T> responseBodyHandler,
        HttpResponse.PushPromiseHandler<T> pushPromiseHandler) {
      CompletableFuture<HttpResponse<T>> future = new CompletableFuture<HttpResponse<T>>();
      future.completeExceptionally(new UnsupportedOperationException("sendAsync is not used by these tests"));
      return future;
    }
  }

  private static final class StaticHttpResponse<T> implements HttpResponse<T> {
    private final HttpRequest request;
    private final int statusCode;
    private final T body;

    private StaticHttpResponse(HttpRequest request, int statusCode, T body) {
      this.request = request;
      this.statusCode = statusCode;
      this.body = body;
    }

    @Override
    public int statusCode() {
      return statusCode;
    }

    @Override
    public HttpRequest request() {
      return request;
    }

    @Override
    public Optional<HttpResponse<T>> previousResponse() {
      return Optional.empty();
    }

    @Override
    public HttpHeaders headers() {
      return HttpHeaders.of(new LinkedHashMap<String, List<String>>(), (name, value) -> true);
    }

    @Override
    public T body() {
      return body;
    }

    @Override
    public Optional<javax.net.ssl.SSLSession> sslSession() {
      return Optional.empty();
    }

    @Override
    public URI uri() {
      return request.uri();
    }

    @Override
    public HttpClient.Version version() {
      return HttpClient.Version.HTTP_1_1;
    }
  }
}
