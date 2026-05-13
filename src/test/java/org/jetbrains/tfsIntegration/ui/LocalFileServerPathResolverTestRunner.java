package org.jetbrains.tfsIntegration.ui;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import com.intellij.openapi.vcs.LocalFilePath;
import org.jetbrains.tfsIntegration.core.configuration.ServerConfiguration;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkingFolderInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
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
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;
import org.jetbrains.tfsIntegration.tfvc.TfvcLabel;
import org.jetbrains.tfsIntegration.tfvc.TfvcShelveset;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;
import org.jetbrains.tfsIntegration.tfvc.TfvcVersionDescriptor;
import org.jetbrains.tfsIntegration.tfvc.TfvcWorkItem;
import org.jetbrains.tfsIntegration.ui.checkoutwizard.CheckoutWorkspaceMapping;
import org.jetbrains.tfsIntegration.ui.checkoutwizard.CheckoutWorkspaceMappingResolver;
import org.jetbrains.tfsIntegration.ui.checkoutwizard.CheckoutWorkspaceMappingSources;
import org.jetbrains.tfsIntegration.ui.checkoutwizard.LocalFileServerPathResolver;
import org.jetbrains.tfsIntegration.ui.checkoutwizard.LocalFileServerPathResult;
import org.jetbrains.tfsIntegration.ui.checkoutwizard.LocalFileServerPathStatus;

public final class LocalFileServerPathResolverTestRunner {
  private LocalFileServerPathResolverTestRunner() {
  }

  public static void main(String[] args) {
    assertKnownLocalPathMapping();
    assertLongestLocalPrefixWins();
    assertAmbiguousEqualPrefix();
    assertUnknownLocalPath();
    assertCloakedMappingUnsupported();
    assertServerUriFilteringViaMappingSource();
    assertSourceErrorIsRedacted();
    assertPathNormalizationAndCaseBehavior();
    assertNoFakeMapping();
    assertDefaultItemInfoUnsupportedRemainsExplicit();
    assertInjectedMappingCanFeedRestItemInfoService();
    assertSelectedPathAvoidsLegacySdk();
    System.out.println("All TFS local-file server-path resolver tests passed");
  }

  private static void assertKnownLocalPathMapping() {
    LocalFileServerPathResult result = resolver(mapping("ws-main", "$/Project", "/repo/project"))
        .resolve("/repo/project/src/A.java");
    assertStatus(LocalFileServerPathStatus.KNOWN, result, "known mapping");
    assertEquals("$/Project/src/A.java", result.getServerPath(), "known server path");
    assertEquals("ws-main", result.getWorkspaceName(), "known workspace");
  }

  private static void assertLongestLocalPrefixWins() {
    LocalFileServerPathResult result = resolver(
        mapping("ws-project", "$/Project", "/repo/project"),
        mapping("ws-src", "$/Project/src", "/repo/project/src"))
        .resolve("/repo/project/src/A.java");
    assertStatus(LocalFileServerPathStatus.KNOWN, result, "longest prefix");
    assertEquals("$/Project/src/A.java", result.getServerPath(), "longest server path");
    assertEquals("ws-src", result.getWorkspaceName(), "longest workspace");
  }

  private static void assertAmbiguousEqualPrefix() {
    LocalFileServerPathResult result = resolver(
        mapping("ws-one", "$/Project/src", "/repo/project/src"),
        mapping("ws-two", "$/Other/src", "/repo/project/src"))
        .resolve("/repo/project/src/A.java");
    assertStatus(LocalFileServerPathStatus.AMBIGUOUS, result, "ambiguous equal local prefix");
    assertContains(result.getMessage(), "Multiple equally specific", "ambiguous message");
  }

  private static void assertUnknownLocalPath() {
    LocalFileServerPathResult result = resolver(mapping("ws-main", "$/Project", "/repo/project"))
        .resolve("/repo/other/A.java");
    assertStatus(LocalFileServerPathStatus.UNKNOWN, result, "unknown path");
    assertContains(result.getMessage(), "No known TFVC server path", "unknown message");
  }

  private static void assertCloakedMappingUnsupported() {
    LocalFileServerPathResult result = resolver(
        mapping("ws-project", "$/Project", "/repo/project"),
        new CheckoutWorkspaceMapping("ws-cloak", "$/Project/private", "/repo/project/private", false))
        .resolve("/repo/project/private/Secret.java");
    assertStatus(LocalFileServerPathStatus.UNSUPPORTED, result, "cloaked local mapping");
    assertContains(result.getMessage(), "cloaked", "cloaked message");
  }

  private static void assertServerUriFilteringViaMappingSource() {
    WorkspaceInfo matching = workspace("https://dev.azure.example.invalid/org", "ws-match");
    matching.addWorkingFolderInfo(workingFolder("$/Project", "/repo/match", WorkingFolderInfo.Status.Active));
    WorkspaceInfo other = workspace("https://other.example.invalid/org", "ws-other");
    other.addWorkingFolderInfo(workingFolder("$/Project", "/repo/other", WorkingFolderInfo.Status.Active));
    LocalFileServerPathResolver resolver = new LocalFileServerPathResolver(
        CheckoutWorkspaceMappingSources.fromWorkspaces(
            Arrays.asList(matching, other),
            URI.create("https://dev.azure.example.invalid/org/"),
            "filtered local-file workspaces"));

    LocalFileServerPathResult result = resolver.resolve("/repo/match/src/A.java");
    assertStatus(LocalFileServerPathStatus.KNOWN, result, "server URI filtering");
    assertEquals("$/Project/src/A.java", result.getServerPath(), "filtered server path");
    assertEquals("ws-match", result.getWorkspaceName(), "filtered workspace");
  }

  private static void assertSourceErrorIsRedacted() {
    LocalFileServerPathResolver resolver = new LocalFileServerPathResolver(
        new CheckoutWorkspaceMappingResolver.MappingSource() {
          @Override
          public List<CheckoutWorkspaceMapping> loadMappings() {
            throw new IllegalStateException("Authorization: Bearer SECRET_TOKEN password=SECRET_PASSWORD");
          }

          @Override
          public String describe() {
            return "https://user:SECRET_PASSWORD@dev.azure.example.invalid/org/?pat=SECRET_PAT";
          }
        });
    LocalFileServerPathResult result = resolver.resolve("/repo/project/A.java");
    assertStatus(LocalFileServerPathStatus.ERROR, result, "source error");
    assertNotContains(result.getDiagnosticMessage(), "SECRET", "diagnostic redaction");
    assertNotContains(result.getSourceDescription(), "SECRET", "source redaction");
  }

  private static void assertPathNormalizationAndCaseBehavior() {
    LocalFileServerPathResult normalized = resolver(mapping("ws-main", "$/Project With Space/Юникод", "/repo/project space/Юникод/"))
        .resolve("/repo/project space/Юникод/src/A B.java");
    assertStatus(LocalFileServerPathStatus.KNOWN, normalized, "spaces unicode");
    assertEquals("$/Project With Space/Юникод/src/A B.java", normalized.getServerPath(), "spaces unicode path");

    LocalFileServerPathResult caseMismatch = resolver(mapping("ws-main", "$/Project", "/repo/Project"))
        .resolve("/repo/project/A.java");
    assertStatus(LocalFileServerPathStatus.UNKNOWN, caseMismatch, "case-sensitive local behavior");
  }

  private static void assertNoFakeMapping() {
    LocalFileServerPathResult result = resolver(mapping("ws-main", "$/Project", "/repo/project"))
        .resolve("/repo/project-other/A.java");
    assertStatus(LocalFileServerPathStatus.UNKNOWN, result, "no prefix fake mapping");
  }

  private static void assertDefaultItemInfoUnsupportedRemainsExplicit() {
    RestItemInfoResult result = RestItemInfoResult.serverPathUnavailable("/repo/project/A.java");
    assertKind(RestItemInfoResult.Kind.UNSUPPORTED, result, "default item info unsupported");
    assertContains(result.getMessage(), "TFS server path is not available", "default unsupported message");
  }

  private static void assertInjectedMappingCanFeedRestItemInfoService() {
    LocalFileServerPathResult path = resolver(mapping("ws-main", "$/Project", "/repo/project"))
        .resolve("/repo/project/src/A.java");
    assertStatus(LocalFileServerPathStatus.KNOWN, path, "injected mapping");

    RecordingClient client = new RecordingClient(new TfvcItem(7, 99, path.getServerPath(), false, 11L, null, null, null));
    RestItemInfoResult result = new RestItemInfoService((uri, serverPath) -> client)
        .load(serverModel(), path.getServerPath(), path.getLocalPath());
    assertKind(RestItemInfoResult.Kind.SUCCESS, result, "item info service from resolver");
    assertEquals("$/Project/src/A.java", client.path, "service server path");
    assertTrue(!client.includeContent, "service must not request content");
    assertEquals("$/Project/src/A.java", result.getModel().getServerPath(), "model server path");
  }

  private static void assertSelectedPathAvoidsLegacySdk() {
    String[] forbidden = {
        "Workstation",
        "WorkstationCacheReader",
        "TfsSdkManager",
        "TfsServerConnectionHelper",
        "TfsBeansHolder",
        "TfsRequestManager",
        "VersionControlServer",
        "com.microsoft.tfs.core",
        "com/microsoft/tfs/core",
        "tf.exe"};
    assertSourceDoesNotContain(
        "src/main/java/org/jetbrains/tfsIntegration/ui/checkoutwizard/LocalFileServerPathResolver.java",
        forbidden);
    assertSourceDoesNotContain(
        "src/main/java/org/jetbrains/tfsIntegration/ui/checkoutwizard/LocalFileServerPathResult.java",
        forbidden);
    assertSourceDoesNotContain(
        "src/main/java/org/jetbrains/tfsIntegration/ui/checkoutwizard/LocalFileServerPathStatus.java",
        forbidden);
    assertClassDoesNotContain(LocalFileServerPathResolver.class, forbidden);
    assertClassDoesNotContain(LocalFileServerPathResult.class, forbidden);
    assertClassDoesNotContain(LocalFileServerPathStatus.class, forbidden);
  }

  private static LocalFileServerPathResolver resolver(CheckoutWorkspaceMapping... mappings) {
    return LocalFileServerPathResolver.fromMappings(new ArrayList<CheckoutWorkspaceMapping>(Arrays.asList(mappings)),
        "source-owned local-file test mappings");
  }

  private static CheckoutWorkspaceMapping mapping(String workspaceName, String serverPath, String localPath) {
    return new CheckoutWorkspaceMapping(workspaceName, serverPath, localPath);
  }

  private static TfsServerUiModel serverModel() {
    java.util.Map<String, ServerConfiguration> configurations = new java.util.LinkedHashMap<String, ServerConfiguration>();
    configurations.put("https://dev.azure.example.invalid/org/", new ServerConfiguration());
    return new TfsServerManagerRestService(configurations, ignored -> null).listConfiguredServers().get(0);
  }

  private static WorkspaceInfo workspace(String serverUri, String name) {
    return new WorkspaceInfo(server(serverUri), name, "owner", "computer", "", Calendar.getInstance(),
        false, null, null, 0);
  }

  private static ServerInfo server(String serverUri) {
    return new ServerInfo(URI.create(serverUri), serverUri, null);
  }

  private static WorkingFolderInfo workingFolder(String serverPath,
                                                 String localPath,
                                                 WorkingFolderInfo.Status status) {
    return new WorkingFolderInfo(status, new LocalFilePath(localPath, true), serverPath);
  }

  private static void assertStatus(LocalFileServerPathStatus expected,
                                   LocalFileServerPathResult result,
                                   String label) {
    if (result.getStatus() != expected) {
      throw new AssertionError(label + ": expected status " + expected + " but got " + result.getStatus()
          + " message=" + result.getMessage());
    }
  }

  private static void assertKind(RestItemInfoResult.Kind expected, RestItemInfoResult actual, String label) {
    if (actual.getKind() != expected) {
      throw new AssertionError(label + ": expected kind " + expected + " but got " + actual.getKind()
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
      throw new AssertionError(label + " should contain " + expected + ": " + value);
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
      throw new AssertionError("failed to read class bytes for " + type.getName(), e);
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
    private boolean includeContent;

    private RecordingClient(TfvcItem item) {
      this.item = item;
    }

    @Override
    public TfvcItem getItem(String path, TfvcVersionDescriptor version, boolean includeContent) {
      this.path = path;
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
    public Page<TfvcLabel> listLabels(String labelScope, String name, String owner, PageRequest page)
        throws TfvcException {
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
