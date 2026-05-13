package org.jetbrains.tfsIntegration.ui;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

public final class ItemInfoRestTestRunner {
  private ItemInfoRestTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    assertModelMapsMetadataAndRedactsUrl();
    assertServiceLoadsReadOnlyLatestMetadata();
    assertErrorsAreVisibleAndRedacted();
    assertMissingServerPathIsExplicit();
    assertSelectedPathAvoidsLegacySdk();
    System.out.println("All TFS ItemInfo REST tests passed");
  }

  private static void assertModelMapsMetadataAndRedactsUrl() {
    RestItemInfoModel model = RestItemInfoModel.fromTfvcItem(
        new TfvcItem(123, 456, "$/Project/File.cs", false, 789L, "HASH", 65001, null,
            "https://user:SECRET_PASSWORD@dev.azure.example.invalid/org/_apis/tfvc/items?token=SECRET_TOKEN"),
        "/local/Project/File.cs");
    assertEquals("$/Project/File.cs", model.getServerPath(), "server path");
    assertEquals("/local/Project/File.cs", model.getLocalPath(), "local path");
    assertEquals("123", model.getItemIdText(), "item id");
    assertEquals("456", model.getVersionText(), "version");
    assertEquals("File", model.getItemTypeText(), "type");
    assertEquals("789", model.getContentLengthText(), "size");
    assertEquals("65001", model.getEncodingText(), "encoding");
    assertEquals("HASH", model.getHashText(), "hash");
    assertContains(model.getDeletionText(), "Not provided", "deleted marker");
    assertNotContains(model.getRedactedUrlText(), "SECRET", "redacted url");
  }

  private static void assertServiceLoadsReadOnlyLatestMetadata() {
    RecordingClient client = new RecordingClient(new TfvcItem(1, 9, "$/Project Folder/#%+Юникод.txt",
        false, 10L, null, null, null));
    RestItemInfoService service = new RestItemInfoService((uri, path) -> client);
    RestItemInfoResult result = service.load(serverModel(), "$/Project Folder/#%+Юникод.txt", "/local/file.txt");
    assertKind(RestItemInfoResult.Kind.SUCCESS, result, "success");
    assertEquals("$/Project Folder/#%+Юникод.txt", client.path, "requested path");
    assertTrue(!client.includeContent, "item metadata must not request content");
    assertEquals("Latest", client.version.toQueryParameters().get("versionDescriptor.versionType"), "version");
    assertEquals("$/Project Folder/#%+Юникод.txt", result.getModel().getServerPath(), "model path");
  }

  private static void assertErrorsAreVisibleAndRedacted() {
    RestItemInfoResult auth = new RestItemInfoService((uri, path) -> throwingClient(new TfvcHttpException(
        401,
        URI.create("https://user:URI_PASSWORD@dev.azure.example.invalid/org/?token=SECRET_TOKEN"),
        "Authorization: Bearer SECRET_BEARER password=SECRET_PASSWORD")))
        .load(serverModel(), "$/Project/File.cs", "/local/file.cs");
    assertKind(RestItemInfoResult.Kind.AUTH_FAILED, auth, "401");
    assertNotContains(auth.getDiagnosticMessage(), "SECRET", "401 diagnostic");
    assertNotContains(auth.getDiagnosticMessage(), "URI_PASSWORD", "401 diagnostic");

    RestItemInfoResult permission = new RestItemInfoService((uri, path) ->
        throwingClient(new TfvcHttpException(403, URI.create("https://dev.azure.example.invalid/org/"),
            "password=SECRET_PASSWORD"))).load(serverModel(), "$/Project/File.cs", "/local/file.cs");
    assertKind(RestItemInfoResult.Kind.PERMISSION_DENIED, permission, "403");

    RestItemInfoResult missing = new RestItemInfoService((uri, path) ->
        throwingClient(new TfvcHttpException(404, URI.create("https://dev.azure.example.invalid/org/"),
            "not found"))).load(serverModel(), "$/Missing.cs", "/local/file.cs");
    assertKind(RestItemInfoResult.Kind.NOT_FOUND, missing, "404");

    RestItemInfoResult unsupported = new RestItemInfoService((uri, path) ->
        throwingClient(new TfvcUnsupportedOperationException("TFVC items endpoint unsupported token=SECRET_TOKEN")))
        .load(serverModel(), "$/Project/File.cs", "/local/file.cs");
    assertKind(RestItemInfoResult.Kind.UNSUPPORTED, unsupported, "unsupported");
    assertNotContains(unsupported.getMessage(), "SECRET", "unsupported message");
  }

  private static void assertMissingServerPathIsExplicit() {
    RestItemInfoResult result = new RestItemInfoService((uri, path) -> {
      throw new AssertionError("client factory must not be called without a safe server path");
    }).load(serverModel(), null, "/local/Project/File.cs");
    assertKind(RestItemInfoResult.Kind.UNSUPPORTED, result, "missing server path");
    assertContains(result.getMessage(), "TFS server path is not available", "missing server path message");
  }

  private static void assertSelectedPathAvoidsLegacySdk() {
    String[] forbidden = {
        "SingleItemAction",
        "ExtendedItem",
        "BranchRelative",
        "VersionControlServer",
        "WorkspaceInfo",
        "Workstation",
        "TfsServerConnectionHelper",
        "TfsBeansHolder",
        "TfsRequestManager",
        "WebServiceHelper",
        "com/microsoft/tfs/core",
        "tf.exe"};
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/actions/ItemInfoAction.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/ItemInfoDialog.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/ItemInfoForm.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestItemInfoModel.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestItemInfoResult.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestItemInfoService.java", forbidden);
    assertClassDoesNotContain(org.jetbrains.tfsIntegration.actions.ItemInfoAction.class, forbidden);
    assertClassDoesNotContain(ItemInfoDialog.class, forbidden);
    assertClassDoesNotContain(ItemInfoForm.class, forbidden);
    assertClassDoesNotContain(RestItemInfoModel.class, forbidden);
    assertClassDoesNotContain(RestItemInfoResult.class, forbidden);
    assertClassDoesNotContain(RestItemInfoService.class, forbidden);
  }

  private static TfsServerUiModel serverModel() {
    Map<String, ServerConfiguration> configurations = new LinkedHashMap<String, ServerConfiguration>();
    configurations.put("https://dev.azure.example.invalid/org/", new ServerConfiguration());
    return new TfsServerManagerRestService(configurations, ignored -> null).listConfiguredServers().get(0);
  }

  private static TfvcClient throwingClient(final Exception failure) {
    return (TfvcClient)Proxy.newProxyInstance(
        TfvcClient.class.getClassLoader(),
        new Class<?>[]{TfvcClient.class},
        (proxy, method, args) -> {
          if ("close".equals(method.getName())) {
            return null;
          }
          if (!"getItem".equals(method.getName())) {
            throw new AssertionError("ItemInfo should only use getItem, not " + method.getName());
          }
          throw failure;
        });
  }

  private static void assertKind(RestItemInfoResult.Kind expected, RestItemInfoResult actual, String label) {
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

  private static void assertTrue(boolean value, String label) {
    if (!value) {
      throw new AssertionError(label);
    }
  }

  private static void assertContains(String value, String expected, String label) {
    if (value == null || !value.contains(expected)) {
      throw new AssertionError(label + " missing expected value " + expected + ": " + value);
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
    private final TfvcItem item;
    private String path;
    private TfvcVersionDescriptor version;
    private boolean includeContent;

    private RecordingClient(TfvcItem item) {
      this.item = item;
    }

    @Override
    public TfvcItem getItem(String path, TfvcVersionDescriptor version, boolean includeContent) {
      this.path = path;
      this.version = version;
      this.includeContent = includeContent;
      return item;
    }

    @Override
    public byte[] getItemContent(String path, TfvcVersionDescriptor version) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public Page<TfvcItem> listItems(String scopePath, String recursionLevel, TfvcVersionDescriptor version, PageRequest page)
        throws TfvcException {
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
