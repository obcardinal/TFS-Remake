package org.jetbrains.tfsIntegration.ui;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.text.DateFormat;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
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
import org.jetbrains.tfsIntegration.tfvc.TfvcIdentity;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;
import org.jetbrains.tfsIntegration.tfvc.TfvcLabel;
import org.jetbrains.tfsIntegration.tfvc.TfvcShelveset;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;
import org.jetbrains.tfsIntegration.tfvc.TfvcVersionDescriptor;
import org.jetbrains.tfsIntegration.tfvc.TfvcWorkItem;

public final class ChangesetSelectionRestTestRunner {
  private ChangesetSelectionRestTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    assertServiceUsesRestChangesetListingAndPagination();
    assertDateFiltersAreMapped();
    assertInvalidInputAndErrorsAreVisibleAndRedacted();
    assertUiModelAndTableMapping();
    assertSelectedPathAvoidsLegacySdk();
    System.out.println("All TFS changeset selection REST tests passed");
  }

  private static void assertServiceUsesRestChangesetListingAndPagination() {
    final List<Query> queries = new ArrayList<Query>();
    TfvcClient client = changesetsClient(
        Arrays.asList(
            new Page<TfvcChangesetRef>(
                Collections.singletonList(changeset(101, "First # + %", "Owner One")),
                PageRequest.first(100),
                true),
            new Page<TfvcChangesetRef>(
                Collections.singletonList(changeset(102, "Second", "DOMAIN\\owner")),
                new PageRequest(100, 100),
                false)),
        queries);
    RestChangesetSelectionService service = new RestChangesetSelectionService((uri, clientPath) -> {
      assertEquals(URI.create("https://dev.azure.example.invalid/org/"), uri, "server uri");
      assertEquals("$/Team Project/src", clientPath, "client path");
      return client;
    });

    RestChangesetSelectionResult result = service.search(
        URI.create("https://dev.azure.example.invalid/org/"),
        "$/Team Project/src",
        "$/Team Project/src",
        RestChangesetSelectionService.SearchMode.CHANGESET_RANGE,
        " DOMAIN\\owner ",
        "100",
        "200",
        "",
        "");

    assertKind(RestChangesetSelectionResult.Kind.SUCCESS, result, "changesets success");
    assertEquals(2, result.getChangesets().size(), "changeset count");
    assertEquals(101, result.getChangesets().get(0).getChangesetId(), "first changeset");
    assertEquals(102, result.getChangesets().get(1).getChangesetId(), "second changeset");
    assertEquals(2, queries.size(), "query page count");
    assertQueryValue("$/Team Project/src", queries.get(0).query, "itemPath", "query item path");
    assertQueryValue("DOMAIN\\owner", queries.get(0).query, "author", "query author");
    assertQueryValue(Integer.valueOf(100), queries.get(0).query, "fromId", "query fromId");
    assertQueryValue(Integer.valueOf(200), queries.get(0).query, "toId", "query toId");
    assertEquals(100, queries.get(0).page.getTop(), "first page size");
    assertEquals(0, queries.get(0).page.getSkip(), "first page skip");
    assertEquals(100, queries.get(1).page.getSkip(), "second page skip");
  }

  private static void assertDateFiltersAreMapped() {
    final List<Query> queries = new ArrayList<Query>();
    TfvcClient client = changesetsClient(
        Collections.singletonList(new Page<TfvcChangesetRef>(Collections.<TfvcChangesetRef>emptyList(), PageRequest.first(100), false)),
        queries);
    RestChangesetSelectionService service = new RestChangesetSelectionService((uri, clientPath) -> client);
    String date = DateFormat.getInstance().format(Date.from(Instant.parse("2024-02-03T04:05:06Z")));

    RestChangesetSelectionResult result = service.search(
        URI.create("https://dev.azure.example.invalid/org/"),
        "$/Project",
        "$/Project",
        RestChangesetSelectionService.SearchMode.DATE_RANGE,
        "",
        "",
        "",
        date,
        date);

    assertKind(RestChangesetSelectionResult.Kind.SUCCESS, result, "date filter success");
    assertNotNull(queryValue(queries.get(0).query, "fromDate"), "fromDate");
    assertNotNull(queryValue(queries.get(0).query, "toDate"), "toDate");
    assertQueryValue(null, queries.get(0).query, "fromId", "date query fromId");
    assertQueryValue(null, queries.get(0).query, "toId", "date query toId");
  }

  private static void assertInvalidInputAndErrorsAreVisibleAndRedacted() {
    RestChangesetSelectionResult invalidChangeset = new RestChangesetSelectionService((uri, clientPath) -> {
      throw new AssertionError("client factory must not be called after invalid changeset input");
    }).search(
        URI.create("https://dev.azure.example.invalid/org/"),
        "$/Project",
        "$/Project",
        RestChangesetSelectionService.SearchMode.CHANGESET_RANGE,
        null,
        "abc",
        null,
        null,
        null);
    assertKind(RestChangesetSelectionResult.Kind.INVALID_INPUT, invalidChangeset, "invalid changeset");

    RestChangesetSelectionResult invalidDate = new RestChangesetSelectionService((uri, clientPath) -> {
      throw new AssertionError("client factory must not be called after invalid date input");
    }).search(
        URI.create("https://dev.azure.example.invalid/org/"),
        "$/Project",
        "$/Project",
        RestChangesetSelectionService.SearchMode.DATE_RANGE,
        null,
        null,
        null,
        "not-a-date",
        null);
    assertKind(RestChangesetSelectionResult.Kind.INVALID_INPUT, invalidDate, "invalid date");

    RestChangesetSelectionResult noServer = new RestChangesetSelectionService((uri, clientPath) -> {
      throw new AssertionError("client factory must not be called without a server URI");
    }).search(null, "$/Project", "$/Project", RestChangesetSelectionService.SearchMode.ALL, null, null, null, null, null);
    assertKind(RestChangesetSelectionResult.Kind.UNSUPPORTED, noServer, "missing server");

    RestChangesetSelectionResult noClient = new RestChangesetSelectionService((uri, clientPath) -> null)
        .search(URI.create("https://dev.azure.example.invalid/org/"), "$/Project", "$/Project",
            RestChangesetSelectionService.SearchMode.ALL, null, null, null, null, null);
    assertKind(RestChangesetSelectionResult.Kind.UNSUPPORTED, noClient, "no REST client");

    RestChangesetSelectionResult auth = new RestChangesetSelectionService((uri, clientPath) -> throwingClient(
        new TfvcHttpException(
            401,
            URI.create("https://user:URI_PASSWORD@dev.azure.example.invalid/org/?token=SECRET_TOKEN"),
            "Authorization: Bearer SECRET_BEARER password=SECRET_PASSWORD")))
        .search(URI.create("https://dev.azure.example.invalid/org/"), "$/Project", "$/Project",
            RestChangesetSelectionService.SearchMode.ALL, null, null, null, null, null);
    assertKind(RestChangesetSelectionResult.Kind.AUTH_FAILED, auth, "401");
    assertNotContains(auth.getDiagnosticMessage(), "SECRET", "401 diagnostic redaction");
    assertNotContains(auth.getDiagnosticMessage(), "URI_PASSWORD", "401 uri redaction");

    RestChangesetSelectionResult permission = new RestChangesetSelectionService((uri, clientPath) -> throwingClient(
        new TfvcHttpException(403, URI.create("https://dev.azure.example.invalid/org/"), "password=SECRET_PASSWORD")))
        .search(URI.create("https://dev.azure.example.invalid/org/"), "$/Project", "$/Project",
            RestChangesetSelectionService.SearchMode.ALL, null, null, null, null, null);
    assertKind(RestChangesetSelectionResult.Kind.PERMISSION_DENIED, permission, "403");

    RestChangesetSelectionResult missing = new RestChangesetSelectionService((uri, clientPath) -> throwingClient(
        new TfvcHttpException(404, URI.create("https://dev.azure.example.invalid/org/"), "not found")))
        .search(URI.create("https://dev.azure.example.invalid/org/"), "$/Project", "$/Project",
            RestChangesetSelectionService.SearchMode.ALL, null, null, null, null, null);
    assertKind(RestChangesetSelectionResult.Kind.NOT_FOUND, missing, "404");

    RestChangesetSelectionResult unsupported = new RestChangesetSelectionService((uri, clientPath) -> throwingClient(
        new TfvcUnsupportedOperationException("TFVC changesets endpoint unsupported token=SECRET_TOKEN")))
        .search(URI.create("https://dev.azure.example.invalid/org/"), "$/Project", "$/Project",
            RestChangesetSelectionService.SearchMode.ALL, null, null, null, null, null);
    assertKind(RestChangesetSelectionResult.Kind.UNSUPPORTED, unsupported, "unsupported");
    assertNotContains(unsupported.getMessage(), "SECRET", "unsupported message redaction");
  }

  private static void assertUiModelAndTableMapping() {
    String fullComment =
        "Fixed issue with a long multi-line changeset comment that should remain intact in Repository and Show History.\n"
            + "Second line of the comment must not be replaced by the short REST summary.";
    TfvcChangesetUiModel model = TfvcChangesetUiModel.from(changeset(307899, fullComment, "Owner Display"));
    assertEquals(307899, model.getChangesetId(), "model id");
    assertNotNull(model.getDate(), "model date");
    assertEquals("Owner Display", model.getAuthor(), "model author");
    assertEquals(fullComment, model.getComment(), "model full comment");

    RestChangesetSelectionTableModel table = new RestChangesetSelectionTableModel();
    table.setChangesets(Collections.singletonList(model));
    assertEquals(1, table.getRowCount(), "table row count");
    assertEquals("Changeset", table.getColumnName(0), "table changeset column");
    assertEquals("307899", table.getValueAt(0, 0), "table changeset id");
    assertEquals("Owner Display", table.getValueAt(0, 2), "table user");
    assertEquals(fullComment, table.getValueAt(0, 3), "table full comment");
  }

  private static void assertSelectedPathAvoidsLegacySdk() {
    String[] forbidden = {
        "VersionControlServer",
        "queryHistory",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "com/microsoft/tfs/core",
        "com/microsoft/schemas/teamfoundation",
        "TFSTeamProjectCollection",
        "Workstation",
        "ChangesetsTableModel",
        "getItemContent",
        "getChangesetChanges",
        "createChangeset",
        "tf.exe"};
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestChangesetSelectionService.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestChangesetSelectionResult.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/TfvcChangesetUiModel.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestChangesetSelectionTableModel.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestSelectChangesetDialog.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestSelectChangesetForm.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/SelectRevisionForm.java",
        "new SelectChangesetDialog", "SelectChangesetForm");
    assertSourceContains("src/main/java/org/jetbrains/tfsIntegration/ui/SelectRevisionForm.java",
        "RestSelectChangesetDialog");
    assertSourceContains("src/main/java/org/jetbrains/tfsIntegration/ui/SelectRevisionForm.java",
        "changesetVersionText.setText(String.valueOf(dialog.getChangeset()))");

    assertClassDoesNotContain(RestChangesetSelectionService.class, forbidden);
    assertClassDoesNotContain(RestChangesetSelectionResult.class, forbidden);
    assertClassDoesNotContain(TfvcChangesetUiModel.class, forbidden);
    assertClassDoesNotContain(RestChangesetSelectionTableModel.class, forbidden);
    assertClassDoesNotContain(RestSelectChangesetDialog.class, forbidden);
    assertClassDoesNotContain(RestSelectChangesetForm.class, forbidden);
  }

  private static TfvcChangesetRef changeset(int id, String comment, String owner) {
    TfvcIdentity identity = new TfvcIdentity("identity-" + id, owner, owner);
    return new TfvcChangesetRef(
        id,
        comment,
        Instant.parse("2024-01-02T03:04:05Z"),
        identity,
        identity,
        "https://dev.azure.example.invalid/org/_apis/tfvc/changesets/" + id);
  }

  private static TfvcClient changesetsClient(final List<Page<TfvcChangesetRef>> pages, final List<Query> queries) {
    return (TfvcClient)Proxy.newProxyInstance(
        TfvcClient.class.getClassLoader(),
        new Class<?>[]{TfvcClient.class},
        (proxy, method, args) -> {
          if ("close".equals(method.getName())) {
            return null;
          }
          if (!"listChangesets".equals(method.getName())) {
            throw new AssertionError("Changeset selector should only call listChangesets, not " + method.getName());
          }
          queries.add(new Query((TfvcChangesetQuery)args[0], (PageRequest)args[1]));
          int index = queries.size() - 1;
          return pages.get(Math.min(index, pages.size() - 1));
        });
  }

  private static TfvcClient throwingClient(final Exception failure) {
    return (TfvcClient)Proxy.newProxyInstance(
        TfvcClient.class.getClassLoader(),
        new Class<?>[]{TfvcClient.class},
        (proxy, method, args) -> {
          if ("close".equals(method.getName())) {
            return null;
          }
          if (!"listChangesets".equals(method.getName())) {
            throw new AssertionError("Changeset selector should only call listChangesets, not " + method.getName());
          }
          throw failure;
        });
  }

  private static void assertKind(RestChangesetSelectionResult.Kind expected,
                                 RestChangesetSelectionResult actual,
                                 String label) {
    if (actual.getKind() != expected) {
      throw new AssertionError(label + " kind mismatch: expected=" + expected + " actual=" + actual.getKind()
          + " message=" + actual.getMessage());
    }
  }

  private static void assertQueryValue(Object expected, TfvcChangesetQuery query, String field, String label) {
    Object actual = queryValue(query, field);
    if (expected == null ? actual != null : !expected.equals(actual)) {
      throw new AssertionError(label + ": expected=[" + expected + "] actual=[" + actual + "]");
    }
  }

  private static Object queryValue(TfvcChangesetQuery query, String field) {
    try {
      Field declared = TfvcChangesetQuery.class.getDeclaredField(field);
      declared.setAccessible(true);
      return declared.get(query);
    } catch (ReflectiveOperationException e) {
      throw new AssertionError("failed to inspect query field " + field, e);
    }
  }

  private static void assertEquals(Object expected, Object actual, String label) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      throw new AssertionError(label + ": expected=[" + expected + "] actual=[" + actual + "]");
    }
  }

  private static void assertNotNull(Object value, String label) {
    if (value == null) {
      throw new AssertionError(label + " must not be null");
    }
  }

  private static void assertNotContains(String value, String forbidden, String label) {
    if (value != null && value.contains(forbidden)) {
      throw new AssertionError(label + " leaked forbidden value " + forbidden + ": " + value);
    }
  }

  private static void assertSourceContains(String path, String expected) {
    String text = source(path);
    if (!text.contains(expected)) {
      throw new AssertionError(path + " does not contain expected token: " + expected);
    }
  }

  private static void assertSourceDoesNotContain(String path, String... forbidden) {
    String text = source(path);
    for (String token : forbidden) {
      if (text.contains(token)) {
        throw new AssertionError(path + " contains forbidden token: " + token);
      }
    }
  }

  private static String source(String path) {
    try {
      return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new AssertionError("failed to read source file " + path, e);
    }
  }

  private static void assertClassDoesNotContain(Class<?> type, String... forbidden) {
    String text = classBytes(type);
    for (String token : forbidden) {
      if (text.contains(token)) {
        throw new AssertionError(type.getName() + " contains forbidden token: " + token);
      }
    }
  }

  private static String classBytes(Class<?> type) {
    String resource = "/" + type.getName().replace('.', '/') + ".class";
    try (InputStream input = type.getResourceAsStream(resource);
         ByteArrayOutputStream output = new ByteArrayOutputStream()) {
      if (input == null) {
        throw new AssertionError("class resource missing: " + resource);
      }
      byte[] buffer = new byte[4096];
      int read;
      while ((read = input.read(buffer)) != -1) {
        output.write(buffer, 0, read);
      }
      return new String(output.toByteArray(), StandardCharsets.ISO_8859_1);
    } catch (IOException e) {
      throw new AssertionError("failed to read class bytes for " + type.getName(), e);
    }
  }

  private static final class Query {
    private final TfvcChangesetQuery query;
    private final PageRequest page;

    private Query(TfvcChangesetQuery query, PageRequest page) {
      this.query = query;
      this.page = page;
    }
  }

  @SuppressWarnings("unused")
  private static final class CompileOnlyClient implements TfvcClient {
    @Override
    public TfvcItem getItem(String path, TfvcVersionDescriptor version, boolean includeContent) throws IOException, InterruptedException, TfvcException {
      throw new UnsupportedOperationException();
    }

    @Override
    public byte[] getItemContent(String path, TfvcVersionDescriptor version) throws IOException, InterruptedException, TfvcException {
      throw new UnsupportedOperationException();
    }

    @Override
    public Page<TfvcItem> listItems(String scopePath, String recursionLevel, TfvcVersionDescriptor version, PageRequest page) throws IOException, InterruptedException, TfvcException {
      throw new UnsupportedOperationException();
    }

    @Override
    public List<TfvcItem> getItemsBatch(List<String> paths, TfvcVersionDescriptor version) throws IOException, InterruptedException, TfvcException {
      throw new UnsupportedOperationException();
    }

    @Override
    public Page<TfvcChangesetRef> listChangesets(TfvcChangesetQuery query, PageRequest page) throws IOException, InterruptedException, TfvcException {
      throw new UnsupportedOperationException();
    }

    @Override
    public TfvcChangeset getChangeset(int changesetId, int maxChangeCount, boolean includeWorkItems, boolean includeSourceRename) throws IOException, InterruptedException, TfvcException {
      throw new UnsupportedOperationException();
    }

    @Override
    public Page<TfvcChange> getChangesetChanges(int changesetId, PageRequest page) throws IOException, InterruptedException, TfvcException {
      throw new UnsupportedOperationException();
    }

    @Override
    public TfvcChangeset createChangeset(TfvcChangesetCreateRequest request) throws IOException, InterruptedException, TfvcException {
      throw new UnsupportedOperationException();
    }

    @Override
    public Page<TfvcShelveset> listShelvesets(String name, String owner, PageRequest page) throws IOException, InterruptedException, TfvcException {
      throw new UnsupportedOperationException();
    }

    @Override
    public Page<TfvcLabel> listLabels(String labelScope, String name, String owner, PageRequest page) throws IOException, InterruptedException, TfvcException {
      throw new UnsupportedOperationException();
    }

    @Override
    public Page<TfvcItem> getLabelItems(String labelId, PageRequest page) throws IOException, InterruptedException, TfvcException {
      throw new UnsupportedOperationException();
    }

    @Override
    public List<TfvcBranch> getBranches(String scopePath, boolean includeDeleted) throws IOException, InterruptedException, TfvcException {
      throw new UnsupportedOperationException();
    }

    @Override
    public TfvcShelveset getShelveset(String shelvesetId, boolean includeDetails, boolean includeWorkItems, int maxChangeCount) throws IOException, InterruptedException, TfvcException {
      throw new UnsupportedOperationException();
    }

    @Override
    public Page<TfvcChange> getShelvesetChanges(String shelvesetId, PageRequest page) throws IOException, InterruptedException, TfvcException {
      throw new UnsupportedOperationException();
    }

    @Override
    public List<TfvcWorkItem> getShelvesetWorkItems(String shelvesetId) throws IOException, InterruptedException, TfvcException {
      throw new UnsupportedOperationException();
    }

    @Override
    public TfvcCapabilities getCapabilities() throws IOException, InterruptedException, TfvcException {
      throw new UnsupportedOperationException();
    }
  }
}
