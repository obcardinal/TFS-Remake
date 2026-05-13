package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import com.intellij.openapi.vcs.LocalFilePath;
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
import java.util.Collections;
import java.util.List;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkingFolderInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public final class CheckoutWorkspaceMappingTestRunner {
  private CheckoutWorkspaceMappingTestRunner() {
  }

  public static void main(String[] args) {
    assertKnownDirectMapping();
    assertLongestPrefixWins();
    assertAmbiguousMapping();
    assertUnknownMapping();
    assertUnsupportedSource();
    assertErrorAndRedaction();
    assertDescribeFailureIsRedactedUnsupported();
    assertWorkingFolderInfoCanBeAdaptedReadOnly();
    assertWorkspaceInfoCachedMappingsCanBeAdaptedReadOnly();
    assertWorkspaceInfoAdapterDoesNotCallLoadingMethods();
    assertWorkspaceInfoAdapterFiltersByServerUri();
    assertWorkspaceInfoAdapterReportsUnsupportedWithoutSource();
    assertWorkspaceInfoAdapterHandlesCloakedMapping();
    assertSelectedPathAvoidsLegacySdk();
    assertCheckoutStillUnsupported();
    System.out.println("All TFS checkout workspace mapping tests passed");
  }

  private static void assertKnownDirectMapping() {
    CheckoutWorkspaceMappingResult result = resolver(mapping("ws-main", "$/Project", "/local/project"))
        .resolve("$/Project/src/A.java");
    assertStatus(CheckoutWorkspaceMappingStatus.KNOWN, result, "direct mapping");
    assertEquals("/local/project/src/A.java", normalizeLocal(result.getMappedLocalPath()), "direct local path");
    assertEquals("ws-main", result.getWorkspaceName(), "workspace name");
  }

  private static void assertLongestPrefixWins() {
    CheckoutWorkspaceMappingResult result = resolver(
        mapping("ws-main", "$/Project", "/local/project"),
        mapping("ws-src", "$/Project/src", "/local/src"))
        .resolve("$/Project/src/A.java");
    assertStatus(CheckoutWorkspaceMappingStatus.KNOWN, result, "longest prefix");
    assertEquals("/local/src/A.java", normalizeLocal(result.getMappedLocalPath()), "longest local path");
    assertEquals("ws-src", result.getWorkspaceName(), "longest workspace");
  }

  private static void assertAmbiguousMapping() {
    CheckoutWorkspaceMappingResult result = resolver(
        mapping("ws-one", "$/Project/src", "/local/one"),
        mapping("ws-two", "$/Project/src", "/local/two"))
        .resolve("$/Project/src/A.java");
    assertStatus(CheckoutWorkspaceMappingStatus.AMBIGUOUS, result, "ambiguous mapping");
    assertContains(result.getMessage(), "Multiple equally specific", "ambiguous message");
  }

  private static void assertUnknownMapping() {
    CheckoutWorkspaceMappingResult result = resolver(mapping("ws-main", "$/Other", "/local/other"))
        .resolve("$/Project/src/A.java");
    assertStatus(CheckoutWorkspaceMappingStatus.UNKNOWN, result, "unknown mapping");
    assertContains(result.getMessage(), "No known local mapping", "unknown message");
  }

  private static void assertUnsupportedSource() {
    CheckoutWorkspaceMappingResult result = new CheckoutWorkspaceMappingResolver().resolve("$/Project/src/A.java");
    assertStatus(CheckoutWorkspaceMappingStatus.UNSUPPORTED, result, "unsupported source");
    assertContains(result.getMessage(), "No source-owned local workspace mapping source", "unsupported message");
  }

  private static void assertErrorAndRedaction() {
    CheckoutWorkspaceMappingResolver resolver = new CheckoutWorkspaceMappingResolver(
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
    CheckoutWorkspaceMappingResult result = resolver.resolve("$/Project");
    assertStatus(CheckoutWorkspaceMappingStatus.ERROR, result, "error source");
    assertNotContains(result.getDiagnosticMessage(), "SECRET", "diagnostic redaction");
    assertNotContains(result.getSourceDescription(), "SECRET", "source redaction");
  }

  private static void assertDescribeFailureIsRedactedUnsupported() {
    CheckoutWorkspaceMappingResolver resolver = new CheckoutWorkspaceMappingResolver(
        new CheckoutWorkspaceMappingResolver.MappingSource() {
          @Override
          public List<CheckoutWorkspaceMapping> loadMappings() {
            return null;
          }

          @Override
          public String describe() {
            throw new IllegalStateException("password=SECRET_PASSWORD");
          }
        });
    CheckoutWorkspaceMappingResult result = resolver.resolve("$/Project");
    assertStatus(CheckoutWorkspaceMappingStatus.UNSUPPORTED, result, "describe failure source");
    assertNotContains(result.getSourceDescription(), "SECRET", "describe failure redaction");
  }

  private static void assertWorkingFolderInfoCanBeAdaptedReadOnly() {
    WorkingFolderInfo folder = new WorkingFolderInfo(
        WorkingFolderInfo.Status.Active,
        new LocalFilePath("/local/project", true),
        "$/Project");
    CheckoutWorkspaceMappingResult result = resolver(CheckoutWorkspaceMapping.fromWorkingFolderInfo("ws-cache", folder))
        .resolve("$/Project/src/A.java");
    assertStatus(CheckoutWorkspaceMappingStatus.KNOWN, result, "working folder adapter");
    assertEquals("/local/project/src/A.java", normalizeLocal(result.getMappedLocalPath()), "working folder local path");
  }

  private static void assertWorkspaceInfoCachedMappingsCanBeAdaptedReadOnly() {
    WorkspaceInfo workspace = workspace("https://dev.azure.example.invalid/org", "ws-cache");
    workspace.addWorkingFolderInfo(workingFolder("$/Project", "/local/project", WorkingFolderInfo.Status.Active));
    CheckoutWorkspaceMappingResolver resolver = new CheckoutWorkspaceMappingResolver(
        CheckoutWorkspaceMappingSources.fromWorkspace(
            workspace,
            URI.create("https://dev.azure.example.invalid/org/"),
            "cached workspace"));

    CheckoutWorkspaceMappingResult result = resolver.resolve("$/Project/src/A.java");
    assertStatus(CheckoutWorkspaceMappingStatus.KNOWN, result, "cached workspace mapping");
    assertEquals("/local/project/src/A.java", normalizeLocal(result.getMappedLocalPath()), "cached workspace local path");
    assertEquals("ws-cache", result.getWorkspaceName(), "cached workspace name");
  }

  private static void assertWorkspaceInfoAdapterDoesNotCallLoadingMethods() {
    WorkspaceInfo workspace = new ThrowingLoadWorkspaceInfo(
        server("https://dev.azure.example.invalid/org"),
        "ws-no-load");
    workspace.addWorkingFolderInfo(workingFolder("$/Project", "/local/project", WorkingFolderInfo.Status.Active));
    CheckoutWorkspaceMappingResolver resolver = new CheckoutWorkspaceMappingResolver(
        CheckoutWorkspaceMappingSources.fromWorkspace(workspace, null, "cached no-load workspace"));

    CheckoutWorkspaceMappingResult result = resolver.resolve("$/Project/src/A.java");
    assertStatus(CheckoutWorkspaceMappingStatus.KNOWN, result, "no loading methods");
    assertEquals("/local/project/src/A.java", normalizeLocal(result.getMappedLocalPath()), "no-load local path");
  }

  private static void assertWorkspaceInfoAdapterFiltersByServerUri() {
    WorkspaceInfo matching = workspace("https://dev.azure.example.invalid/org", "ws-match");
    matching.addWorkingFolderInfo(workingFolder("$/Project", "/local/match", WorkingFolderInfo.Status.Active));
    WorkspaceInfo other = workspace("https://other.example.invalid/org", "ws-other");
    other.addWorkingFolderInfo(workingFolder("$/Project", "/local/other", WorkingFolderInfo.Status.Active));
    CheckoutWorkspaceMappingResolver resolver = new CheckoutWorkspaceMappingResolver(
        CheckoutWorkspaceMappingSources.fromWorkspaces(
            Arrays.asList(matching, other),
            URI.create("https://dev.azure.example.invalid/org/"),
            "filtered workspaces"));

    CheckoutWorkspaceMappingResult result = resolver.resolve("$/Project/src/A.java");
    assertStatus(CheckoutWorkspaceMappingStatus.KNOWN, result, "server URI filtering");
    assertEquals("/local/match/src/A.java", normalizeLocal(result.getMappedLocalPath()), "filtered local path");
    assertEquals("ws-match", result.getWorkspaceName(), "filtered workspace name");
  }

  private static void assertWorkspaceInfoAdapterReportsUnsupportedWithoutSource() {
    CheckoutWorkspaceMappingResult result = CheckoutWorkspaceMappingSources.forWizardModel(new CheckoutWizardModel())
        .resolve("$/Project/src/A.java");
    assertStatus(CheckoutWorkspaceMappingStatus.UNSUPPORTED, result, "wizard model without mapping source");
    assertContains(result.getMessage(), "No source-owned local workspace mapping source", "wizard unsupported message");

    CheckoutWorkspaceMappingResult nullSourceResult = new CheckoutWorkspaceMappingResolver(
        CheckoutWorkspaceMappingSources.fromWorkspaces(null, null, "missing workspace collection"))
        .resolve("$/Project/src/A.java");
    assertStatus(CheckoutWorkspaceMappingStatus.UNSUPPORTED, nullSourceResult, "missing workspace collection");
  }

  private static void assertWorkspaceInfoAdapterHandlesCloakedMapping() {
    CheckoutWorkspaceMappingResolver resolver = new CheckoutWorkspaceMappingResolver(
        CheckoutWorkspaceMappingSources.fromWorkingFolders(
            "ws-cloaked",
            Collections.singletonList(workingFolder("$/Project", "/local/project", WorkingFolderInfo.Status.Cloaked)),
            "cloaked folders"));
    CheckoutWorkspaceMappingResult result = resolver.resolve("$/Project/src/A.java");
    assertStatus(CheckoutWorkspaceMappingStatus.UNSUPPORTED, result, "cloaked mapping");
    assertContains(result.getMessage(), "cloaked", "cloaked message");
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
        "src/main/java/org/jetbrains/tfsIntegration/ui/checkoutwizard/CheckoutWorkspaceMappingResolver.java",
        forbidden);
    assertSourceDoesNotContain(
        "src/main/java/org/jetbrains/tfsIntegration/ui/checkoutwizard/CheckoutWorkspaceMappingResult.java",
        forbidden);
    assertSourceDoesNotContain(
        "src/main/java/org/jetbrains/tfsIntegration/ui/checkoutwizard/CheckoutWorkspaceMappingStatus.java",
        forbidden);
    assertSourceDoesNotContain(
        "src/main/java/org/jetbrains/tfsIntegration/ui/checkoutwizard/CheckoutWorkspaceMappingSources.java",
        forbidden);
    assertClassDoesNotContain(CheckoutWorkspaceMappingResolver.class, forbidden);
    assertClassDoesNotContain(CheckoutWorkspaceMappingResult.class, forbidden);
    assertClassDoesNotContain(CheckoutWorkspaceMappingSources.class, forbidden);
  }

  private static void assertCheckoutStillUnsupported() {
    String providerSource = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSCheckoutProvider.java");
    assertContains(providerSource, "CheckoutRestUnsupportedMessages.CHECKOUT_UNAVAILABLE", "checkout unsupported");
    assertNotContains(providerSource, "ApplyGetOperations", "checkout should not apply get operations");
    assertNotContains(providerSource, "VersionControlServer.get", "checkout should not call get latest");
    String modelSource = source("src/main/java/org/jetbrains/tfsIntegration/ui/checkoutwizard/CheckoutWizardModel.java");
    assertContains(modelSource, "CheckoutWorkspaceMappingResult", "model should store mapping result");
  }

  private static CheckoutWorkspaceMappingResolver resolver(CheckoutWorkspaceMapping... mappings) {
    return CheckoutWorkspaceMappingResolver.fromMappings(new ArrayList<CheckoutWorkspaceMapping>(Arrays.asList(mappings)),
        "source-owned test mappings");
  }

  private static CheckoutWorkspaceMapping mapping(String workspaceName, String serverPath, String localPath) {
    return new CheckoutWorkspaceMapping(workspaceName, serverPath, localPath);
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

  private static String normalizeLocal(String path) {
    return path == null ? null : path.replace('\\', '/');
  }

  private static void assertStatus(CheckoutWorkspaceMappingStatus expected,
                                   CheckoutWorkspaceMappingResult result,
                                   String label) {
    if (result.getStatus() != expected) {
      throw new AssertionError(label + ": expected status " + expected + " but got " + result.getStatus()
          + " message=" + result.getMessage());
    }
  }

  private static void assertEquals(Object expected, Object actual, String label) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      throw new AssertionError(label + ": expected=[" + expected + "] actual=[" + actual + "]");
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

  private static final class ThrowingLoadWorkspaceInfo extends WorkspaceInfo {
    private ThrowingLoadWorkspaceInfo(ServerInfo serverInfo, String name) {
      super(serverInfo, name, "owner", "computer", "", Calendar.getInstance(), false, null, null, 0);
    }

    @Override
    public List getWorkingFolders(Object projectOrComponent) throws TfsException {
      throw new AssertionError("adapter must use cached working folders only");
    }

    @Override
    public void loadFromServer(Object projectOrComponent, boolean force) throws TfsException {
      throw new AssertionError("adapter must not load workspace data");
    }
  }
}
