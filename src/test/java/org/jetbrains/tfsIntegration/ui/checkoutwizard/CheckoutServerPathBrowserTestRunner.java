package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.jetbrains.tfsIntegration.core.configuration.ServerConfiguration;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerManagerRestService;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerUiModel;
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

public final class CheckoutServerPathBrowserTestRunner {
  private CheckoutServerPathBrowserTestRunner() {
  }

  public static void main(String[] args) {
    assertServiceListsChildrenReadOnlyAndSorted();
    assertModelCachesFolderExpansion();
    assertErrorsAreVisibleAndRedacted();
    assertModelStoresSelectedServerPathOnly();
    assertSelectedPathAvoidsLegacySdk();
    assertLegacyLocalAndServerPathBranchUsesRestBrowser();
    System.out.println("All TFS checkout server path browser tests passed");
  }

  private static void assertServiceListsChildrenReadOnlyAndSorted() {
    RecordingClient client = new RecordingClient();
    client.addPage(new Page<TfvcItem>(items(
        item("$/Project", true),
        item("$/Project/z-file.txt", false),
        item("$/Project/Folder", true)), PageRequest.first(200), true));
    client.addPage(new Page<TfvcItem>(items(
        item("$/Project/a-file.txt", false)), new PageRequest(200, 200), false));
    CheckoutServerPathBrowserService service = new CheckoutServerPathBrowserService((uri, path) -> client);
    CheckoutServerPathListResult result = service.listChildren(serverModel(), "$/Project");
    assertKind(result, CheckoutServerPathListResult.Kind.SUCCESS, "service list");
    assertEquals(3, result.getChildren().size(), "children count");
    assertEquals("$/Project/Folder", result.getChildren().get(0).getPath(), "folder sorted first");
    assertEquals("$/Project/a-file.txt", result.getChildren().get(1).getPath(), "file sorted alpha");
    assertEquals("$/Project/z-file.txt", result.getChildren().get(2).getPath(), "file sorted alpha 2");
    assertEquals(2, client.listCalls.get(), "paged list call count");
    assertEquals("$/Project", client.scopePaths.get(0), "first scope path");
    assertEquals("OneLevel", client.recursionLevels.get(0), "recursion level");
    assertEquals(200, client.pageRequests.get(0).getTop(), "page size");
    assertEquals(0, client.pageRequests.get(0).getSkip(), "first page skip");
    assertEquals(200, client.pageRequests.get(1).getSkip(), "second page skip");
  }

  private static void assertModelCachesFolderExpansion() {
    RecordingClient client = new RecordingClient();
    client.addPage(new Page<TfvcItem>(items(item("$/Project/Child", true)), PageRequest.first(200), false));
    CheckoutServerPathBrowserModel model = new CheckoutServerPathBrowserModel(
        serverModel(), new CheckoutServerPathBrowserService((uri, path) -> client));
    model.loadChildren("$/Project");
    model.loadChildren("$/Project");
    assertEquals(1, client.listCalls.get(), "same folder should be cached");
    assertEquals(1, model.getCachedChildren("$/Project").size(), "cached children count");
  }

  private static void assertErrorsAreVisibleAndRedacted() {
    CheckoutServerPathBrowserService authService = new CheckoutServerPathBrowserService((uri, path) ->
        throwingClient(new TfvcHttpException(
            401,
            URI.create("https://user:URI_PASSWORD@dev.azure.example.invalid/org/?pat=SECRET_PAT"),
            "Authorization: Bearer SECRET_TOKEN password=SECRET_PASSWORD")));
    CheckoutServerPathListResult auth = authService.listChildren(serverModel(), "$/Project");
    assertKind(auth, CheckoutServerPathListResult.Kind.AUTH_FAILED, "401");
    assertNotContains(auth.getMessage(), "SECRET", "401 message");
    assertNotContains(auth.getMessage(), "URI_PASSWORD", "401 message");

    CheckoutServerPathListResult permission = new CheckoutServerPathBrowserService((uri, path) ->
        throwingClient(new TfvcHttpException(403, URI.create("https://dev.azure.example.invalid/org/"),
            "password=SECRET_PASSWORD"))).listChildren(serverModel(), "$/Project");
    assertKind(permission, CheckoutServerPathListResult.Kind.PERMISSION_DENIED, "403");

    CheckoutServerPathListResult notFound = new CheckoutServerPathBrowserService((uri, path) ->
        throwingClient(new TfvcHttpException(404, URI.create("https://dev.azure.example.invalid/org/"),
            "not found"))).listChildren(serverModel(), "$/Missing");
    assertKind(notFound, CheckoutServerPathListResult.Kind.NOT_FOUND, "404");

    CheckoutServerPathListResult unsupported = new CheckoutServerPathBrowserService((uri, path) ->
        throwingClient(new TfvcUnsupportedOperationException("TFVC items REST endpoint is not supported by this server.")))
        .listChildren(serverModel(), "$/Project");
    assertKind(unsupported, CheckoutServerPathListResult.Kind.UNSUPPORTED, "unsupported");
  }

  private static void assertModelStoresSelectedServerPathOnly() {
    CheckoutServerPathBrowserModel browserModel = new CheckoutServerPathBrowserModel(
        serverModel(), new CheckoutServerPathBrowserService((uri, path) -> new RecordingClient()));
    browserModel.setSelectedPath("$/Project/Folder");
    assertEquals("$/Project/Folder", browserModel.getSelectedPath(), "selected server path");
    String wizardModelSource = source("src/main/java/org/jetbrains/tfsIntegration/ui/checkoutwizard/CheckoutWizardModel.java");
    if (!wizardModelSource.contains("private TfsServerUiModel myRestServer")) {
      throw new AssertionError("checkout wizard source should store selected REST server");
    }
    if (!wizardModelSource.contains("return getServerPath() != null && getServerPath().length() > 0")) {
      throw new AssertionError("checkout wizard source should require server path for REST completion");
    }
    if (!CheckoutRestUnsupportedMessages.WORKSPACE_MAPPING_UNAVAILABLE.contains("Workspace mapping")) {
      throw new AssertionError("workspace mapping unsupported message should be explicit");
    }
    if (!CheckoutRestUnsupportedMessages.CHECKOUT_UNAVAILABLE.contains("Checkout/get latest")) {
      throw new AssertionError("checkout unsupported message should stay explicit");
    }
  }

  private static void assertSelectedPathAvoidsLegacySdk() {
    String[] browserForbidden = {
        "TfsTreeForm",
        "TfsTreeNode",
        "TfsTreeContext",
        "ServerBrowserDialog",
        "VersionControlServer.getChildItems",
        "TfsServerConnectionHelper",
        "Workstation",
        "TfsBeansHolder",
        "TfsRequestManager",
        "WebServiceHelper",
        "com/microsoft/tfs/core",
        "tf.exe"};
    assertSourceDoesNotContain(
        "src/main/java/org/jetbrains/tfsIntegration/ui/checkoutwizard/ChooseServerPathStep.java",
        browserForbidden);
    assertSourceDoesNotContain(
        "src/main/java/org/jetbrains/tfsIntegration/ui/checkoutwizard/CheckoutServerPathBrowserForm.java",
        browserForbidden);
    assertSourceDoesNotContain(
        "src/main/java/org/jetbrains/tfsIntegration/ui/checkoutwizard/CheckoutServerPathBrowserService.java",
        browserForbidden);
    assertSourceDoesNotContain(
        "src/main/java/org/jetbrains/tfsIntegration/core/TFSCheckoutProvider.java",
        "ApplyGetOperations",
        "VersionControlServer",
        "WorkspaceInfo",
        "TfsServerConnectionHelper",
        "TfsTreeForm",
        "tf.exe");
    assertClassDoesNotContain(CheckoutServerPathBrowserForm.class, browserForbidden);
    assertClassDoesNotContain(CheckoutServerPathBrowserService.class, browserForbidden);
  }

  private static void assertLegacyLocalAndServerPathBranchUsesRestBrowser() {
    String[] forbidden = {
        "TfsTreeForm",
        "TfsTreeNode",
        "TfsTreeContext",
        "ServerBrowserDialog",
        "VersionControlServer",
        "TfsServerConnectionHelper",
        "Workstation",
        "TfsBeansHolder",
        "TfsRequestManager",
        "WebServiceHelper",
        "com/microsoft/tfs/core",
        "tf.exe"};
    assertSourceDoesNotContain(
        "src/main/java/org/jetbrains/tfsIntegration/ui/checkoutwizard/LocalAndServerPathsForm.java",
        forbidden);
    assertSourceDoesNotContain(
        "src/main/java/org/jetbrains/tfsIntegration/ui/checkoutwizard/ChooseLocalAndServerPathsStep.java",
        forbidden);
    String chooseLocal = source(
        "src/main/java/org/jetbrains/tfsIntegration/ui/checkoutwizard/ChooseLocalAndServerPathsStep.java");
    if (!chooseLocal.contains("this.myModel.getRestServer()")) {
      throw new AssertionError("legacy local/server path branch should initialize the REST server-path browser");
    }
    if (chooseLocal.contains("mapping.will.be.created")) {
      throw new AssertionError("REST-only checkout branch must not claim workspace mappings will be created");
    }
    String summary = source("src/main/java/org/jetbrains/tfsIntegration/ui/checkoutwizard/SummaryStep.java");
    if (!summary.contains("TfsServerUiModel restServer = this.myModel.getRestServer()")) {
      throw new AssertionError("summary must handle REST-only checkout state before legacy workspace mapping");
    }
    if (!summary.contains("CheckoutRestUnsupportedMessages.WORKSPACE_MAPPING_UNAVAILABLE")) {
      throw new AssertionError("REST-only summary must show explicit workspace mapping unsupported state");
    }
  }

  private static TfsServerUiModel serverModel() {
    Map<String, ServerConfiguration> configurations = new LinkedHashMap<String, ServerConfiguration>();
    configurations.put("https://dev.azure.example.invalid/org/", new ServerConfiguration());
    List<TfsServerUiModel> servers =
        new TfsServerManagerRestService(configurations, ignored -> null).listConfiguredServers();
    if (servers.isEmpty()) {
      throw new AssertionError("expected configured server model");
    }
    return servers.get(0);
  }

  private static TfvcItem item(String path, boolean folder) {
    return new TfvcItem(null, 0, path, folder, null, null, null, null);
  }

  private static List<TfvcItem> items(TfvcItem... values) {
    List<TfvcItem> result = new ArrayList<TfvcItem>();
    Collections.addAll(result, values);
    return result;
  }

  private static TfvcClient throwingClient(final Exception failure) {
    return (TfvcClient)Proxy.newProxyInstance(
        TfvcClient.class.getClassLoader(),
        new Class<?>[]{TfvcClient.class},
        (proxy, method, args) -> {
          if ("close".equals(method.getName())) {
            return null;
          }
          if (!"listItems".equals(method.getName())) {
            throw new AssertionError("server path browser should only use listItems, not " + method.getName());
          }
          throw failure;
        });
  }

  private static void assertKind(CheckoutServerPathListResult result,
                                 CheckoutServerPathListResult.Kind expected,
                                 String label) {
    if (result.getKind() != expected) {
      throw new AssertionError(label + " result mismatch. expected=" + expected
          + " actual=" + result.getKind() + " message=" + result.getMessage());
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
    InputStream in = type.getResourceAsStream(resource);
    if (in == null) {
      throw new AssertionError("missing class resource: " + resource);
    }
    try {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      byte[] buffer = new byte[4096];
      int read;
      while ((read = in.read(buffer)) != -1) {
        out.write(buffer, 0, read);
      }
      return new String(out.toByteArray(), StandardCharsets.ISO_8859_1);
    } catch (IOException e) {
      throw new AssertionError("failed to read class resource " + resource, e);
    } finally {
      try {
        in.close();
      } catch (IOException ignored) {
      }
    }
  }

  private static final class RecordingClient implements TfvcClient {
    private final AtomicInteger listCalls = new AtomicInteger();
    private final List<Page<TfvcItem>> pages = new ArrayList<Page<TfvcItem>>();
    private final List<String> scopePaths = new ArrayList<String>();
    private final List<String> recursionLevels = new ArrayList<String>();
    private final List<PageRequest> pageRequests = new ArrayList<PageRequest>();

    void addPage(Page<TfvcItem> page) {
      pages.add(page);
    }

    @Override
    public Page<TfvcItem> listItems(String scopePath,
                                    String recursionLevel,
                                    TfvcVersionDescriptor version,
                                    PageRequest page) {
      int index = listCalls.getAndIncrement();
      scopePaths.add(scopePath);
      recursionLevels.add(recursionLevel);
      pageRequests.add(page);
      return pages.get(index);
    }

    @Override
    public TfvcItem getItem(String path, TfvcVersionDescriptor version, boolean includeContent) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public byte[] getItemContent(String path, TfvcVersionDescriptor version) throws TfvcException {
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
    public TfvcChangeset getChangeset(int changesetId,
                                      int maxChangeCount,
                                      boolean includeWorkItems,
                                      boolean includeSourceRename) throws TfvcException {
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
    public Page<TfvcLabel> listLabels(String labelScope,
                                      String name,
                                      String owner,
                                      PageRequest page) throws TfvcException {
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
    public TfvcShelveset getShelveset(String shelvesetId,
                                      boolean includeDetails,
                                      boolean includeWorkItems,
                                      int maxChangeCount) throws TfvcException {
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
    public TfvcCapabilities getCapabilities() throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }
  }
}
