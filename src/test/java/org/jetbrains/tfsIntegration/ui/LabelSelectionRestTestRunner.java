package org.jetbrains.tfsIntegration.ui;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.jetbrains.tfsIntegration.core.tfs.version.LabelVersionSpec;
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

public final class LabelSelectionRestTestRunner {
  private LabelSelectionRestTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    assertServiceUsesRestLabelListingAndPagination();
    assertErrorsAreVisibleAndRedacted();
    assertUiModelAndTableMapping();
    assertSelectedPathAvoidsLegacySdk();
    System.out.println("All TFS label selection REST tests passed");
  }

  private static void assertServiceUsesRestLabelListingAndPagination() {
    final List<Query> queries = new ArrayList<Query>();
    TfvcClient client = labelsClient(
        Arrays.asList(
            new Page<TfvcLabel>(
                Collections.singletonList(label("101", "Release #1 + %", "$/", "Owner One")),
                PageRequest.first(100),
                true),
            new Page<TfvcLabel>(
                Collections.singletonList(label("102", "Release Two", "$/Project", "DOMAIN\\owner")),
                new PageRequest(100, 100),
                false)),
        queries);
    RestLabelSelectionService service = new RestLabelSelectionService((uri, clientPath) -> {
      assertEquals(URI.create("https://dev.azure.example.invalid/org/"), uri, "server uri");
      assertEquals("$/Team Project/src", clientPath, "client path");
      return client;
    });

    RestLabelSelectionResult result = service.search(
        URI.create("https://dev.azure.example.invalid/org/"),
        "$/Team Project/src",
        "$/",
        " Release #1 + % ",
        " ");

    assertKind(RestLabelSelectionResult.Kind.SUCCESS, result, "labels success");
    assertEquals(2, result.getLabels().size(), "label count");
    assertEquals("Release #1 + %@$/", result.getLabels().get(0).getVersionSpecString(), "label version string");
    assertEquals("Release Two@$/Project", result.getLabels().get(1).getVersionSpecString(), "second label version string");
    assertEquals(2, queries.size(), "query page count");
    assertEquals("$/", queries.get(0).labelScope, "label scope");
    assertEquals("Release #1 + %", queries.get(0).name, "trimmed label name");
    assertEquals(null, queries.get(0).owner, "blank owner");
    assertEquals(100, queries.get(0).page.getTop(), "first page size");
    assertEquals(0, queries.get(0).page.getSkip(), "first page skip");
    assertEquals(100, queries.get(1).page.getSkip(), "second page skip");
  }

  private static void assertErrorsAreVisibleAndRedacted() {
    RestLabelSelectionResult noServer = new RestLabelSelectionService((uri, clientPath) -> {
      throw new AssertionError("client factory must not be called without a server URI");
    }).search(null, "$/Project", "$/", null, null);
    assertKind(RestLabelSelectionResult.Kind.UNSUPPORTED, noServer, "missing server");

    RestLabelSelectionResult noClient = new RestLabelSelectionService((uri, clientPath) -> null)
        .search(URI.create("https://dev.azure.example.invalid/org/"), "$/Project", "$/", null, null);
    assertKind(RestLabelSelectionResult.Kind.UNSUPPORTED, noClient, "no REST client");

    RestLabelSelectionResult auth = new RestLabelSelectionService((uri, clientPath) -> throwingClient(
        new TfvcHttpException(
            401,
            URI.create("https://user:URI_PASSWORD@dev.azure.example.invalid/org/?token=SECRET_TOKEN"),
            "Authorization: Bearer SECRET_BEARER password=SECRET_PASSWORD")))
        .search(URI.create("https://dev.azure.example.invalid/org/"), "$/Project", "$/", null, null);
    assertKind(RestLabelSelectionResult.Kind.AUTH_FAILED, auth, "401");
    assertNotContains(auth.getDiagnosticMessage(), "SECRET", "401 diagnostic redaction");
    assertNotContains(auth.getDiagnosticMessage(), "URI_PASSWORD", "401 uri redaction");

    RestLabelSelectionResult permission = new RestLabelSelectionService((uri, clientPath) -> throwingClient(
        new TfvcHttpException(403, URI.create("https://dev.azure.example.invalid/org/"), "password=SECRET_PASSWORD")))
        .search(URI.create("https://dev.azure.example.invalid/org/"), "$/Project", "$/", null, null);
    assertKind(RestLabelSelectionResult.Kind.PERMISSION_DENIED, permission, "403");

    RestLabelSelectionResult missing = new RestLabelSelectionService((uri, clientPath) -> throwingClient(
        new TfvcHttpException(404, URI.create("https://dev.azure.example.invalid/org/"), "not found")))
        .search(URI.create("https://dev.azure.example.invalid/org/"), "$/Project", "$/", null, null);
    assertKind(RestLabelSelectionResult.Kind.NOT_FOUND, missing, "404");

    RestLabelSelectionResult unsupported = new RestLabelSelectionService((uri, clientPath) -> throwingClient(
        new TfvcUnsupportedOperationException("TFVC labels endpoint unsupported token=SECRET_TOKEN")))
        .search(URI.create("https://dev.azure.example.invalid/org/"), "$/Project", "$/", null, null);
    assertKind(RestLabelSelectionResult.Kind.UNSUPPORTED, unsupported, "unsupported");
    assertNotContains(unsupported.getMessage(), "SECRET", "unsupported message redaction");
  }

  private static void assertUiModelAndTableMapping() {
    TfvcLabelUiModel model = TfvcLabelUiModel.from(label("201", "Nightly", "$/Project", "Owner Display"));
    assertEquals("201", model.getId(), "model id");
    assertEquals("Nightly", model.getName(), "model name");
    assertEquals("$/Project", model.getScope(), "model scope");
    assertEquals("Owner Display", model.getOwner(), "model owner");
    assertEquals("Nightly@$/Project", model.getVersionSpecString(), "version string");

    LabelVersionSpec spec = LabelVersionSpec.fromStringRepresentation(model.getVersionSpecString());
    assertEquals("Nightly", spec.getLabel(), "label version name");
    assertEquals("$/Project", spec.getScope(), "label version scope");

    RestLabelSelectionTableModel table = new RestLabelSelectionTableModel();
    table.setLabels(Collections.singletonList(model));
    assertEquals(1, table.getRowCount(), "table row count");
    assertEquals("Name", table.getColumnName(0), "table name column");
    assertEquals("Nightly", table.getValueAt(0, 0), "table label name");
    assertEquals("$/Project", table.getValueAt(0, 1), "table label scope");
    assertEquals("Owner Display", table.getValueAt(0, 2), "table label owner");
  }

  private static void assertSelectedPathAvoidsLegacySdk() {
    String[] forbidden = {
        "VersionControlServer",
        "queryLabels",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "com/microsoft/tfs/core",
        "com/microsoft/schemas/teamfoundation",
        "TFSTeamProjectCollection",
        "Workstation",
        "LabelAction",
        "labelItem",
        "ApplyLabel",
        "tf.exe"};
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestLabelSelectionService.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestLabelSelectionResult.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/TfvcLabelUiModel.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestLabelSelectionTableModel.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestSelectLabelDialog.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestSelectLabelForm.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/SelectRevisionForm.java",
        "new SelectLabelDialog", "SelectLabelForm");
    assertSourceContains("src/main/java/org/jetbrains/tfsIntegration/ui/SelectRevisionForm.java",
        "RestSelectLabelDialog");

    assertClassDoesNotContain(RestLabelSelectionService.class, forbidden);
    assertClassDoesNotContain(RestLabelSelectionResult.class, forbidden);
    assertClassDoesNotContain(TfvcLabelUiModel.class, forbidden);
    assertClassDoesNotContain(RestLabelSelectionTableModel.class, forbidden);
    assertClassDoesNotContain(RestSelectLabelDialog.class, forbidden);
    assertClassDoesNotContain(RestSelectLabelForm.class, forbidden);
  }

  private static TfvcLabel label(String id, String name, String scope, String owner) {
    return new TfvcLabel(
        id,
        name,
        "description",
        scope,
        new TfvcIdentity("identity-" + id, owner, owner),
        Instant.parse("2024-01-02T03:04:05Z"),
        "https://dev.azure.example.invalid/org/_apis/tfvc/labels/" + id);
  }

  private static TfvcClient labelsClient(final List<Page<TfvcLabel>> pages, final List<Query> queries) {
    return (TfvcClient)Proxy.newProxyInstance(
        TfvcClient.class.getClassLoader(),
        new Class<?>[]{TfvcClient.class},
        (proxy, method, args) -> {
          if ("close".equals(method.getName())) {
            return null;
          }
          if (!"listLabels".equals(method.getName())) {
            throw new AssertionError("Label selector should only call listLabels, not " + method.getName());
          }
          queries.add(new Query((String)args[0], (String)args[1], (String)args[2], (PageRequest)args[3]));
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
          if (!"listLabels".equals(method.getName())) {
            throw new AssertionError("Label selector should only call listLabels, not " + method.getName());
          }
          throw failure;
        });
  }

  private static void assertKind(RestLabelSelectionResult.Kind expected,
                                 RestLabelSelectionResult actual,
                                 String label) {
    if (actual.getKind() != expected) {
      throw new AssertionError(label + " kind mismatch: expected=" + expected + " actual=" + actual.getKind()
          + " message=" + actual.getMessage());
    }
  }

  private static void assertEquals(Object expected, Object actual, String label) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      throw new AssertionError(label + ": expected=[" + expected + "] actual=[" + actual + "]");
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

  private static void assertClassDoesNotContain(Class<?> type, String... forbidden) {
    String text = classBytes(type);
    for (String token : forbidden) {
      if (text.contains(token)) {
        throw new AssertionError(type.getName() + " contains forbidden token: " + token);
      }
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
    private final String labelScope;
    private final String name;
    private final String owner;
    private final PageRequest page;

    private Query(String labelScope, String name, String owner, PageRequest page) {
      this.labelScope = labelScope;
      this.name = name;
      this.owner = owner;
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
