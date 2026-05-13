package org.jetbrains.tfsIntegration.ui;

import com.intellij.util.text.DateFormatUtil;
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
import java.util.Date;
import java.util.List;
import org.jetbrains.tfsIntegration.tfvc.Page;
import org.jetbrains.tfsIntegration.tfvc.PageRequest;
import org.jetbrains.tfsIntegration.tfvc.TfvcChange;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangeset;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetRef;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcHttpException;
import org.jetbrains.tfsIntegration.tfvc.TfvcIdentity;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;

public final class ChangesetDetailsRestTestRunner {
  private ChangesetDetailsRestTestRunner() {
  }

  public static void main(String[] args) {
    assertServiceUsesRestDetailsAndChangedItemsPagination();
    assertServiceFallsBackToEmbeddedChangesWhenChangesEndpointIsUnsupported();
    assertModelAndTableMapping();
    assertErrorsAreVisibleAndRedacted();
    assertSelectedDetailsPathAvoidsLegacySdkAndContent();
    System.out.println("All TFS changeset details REST tests passed");
  }

  private static void assertServiceUsesRestDetailsAndChangedItemsPagination() {
    final List<Call> calls = new ArrayList<Call>();
    TfvcClient client = detailsClient(
        changeset(307899, "Fixed # + %", "Owner One"),
        Arrays.asList(
            new Page<TfvcChange>(
                Collections.singletonList(change("edit", "$/Project/src/A.java", false, 10, 307899, "")),
                PageRequest.first(100),
                true),
            new Page<TfvcChange>(
                Collections.singletonList(change("rename", "$/Project/src/B.java", false, 11, 307899, "$/Project/src/OldB.java")),
                new PageRequest(100, 100),
                false)),
        calls);
    RestChangesetDetailsService service = new RestChangesetDetailsService((uri, clientPath) -> {
      assertEquals(URI.create("https://dev.azure.example.invalid/org/"), uri, "server uri");
      assertEquals("$/Team Project/src", clientPath, "client path");
      return client;
    });

    RestChangesetDetailsResult result = service.load(
        URI.create("https://dev.azure.example.invalid/org/"),
        "$/Team Project/src",
        307899);

    assertKind(RestChangesetDetailsResult.Kind.SUCCESS, result, "details success");
    assertNotNull(result.getDetails(), "details model");
    assertEquals(307899, result.getDetails().getChangesetId(), "changeset id");
    assertEquals(2, result.getDetails().getChangedItems().size(), "changed item count");
    assertEquals("edit", result.getDetails().getChangedItems().get(0).getChangeType(), "first change type");
    assertEquals("rename", result.getDetails().getChangedItems().get(1).getChangeType(), "second change type");
    assertEquals(3, calls.size(), "call count");
    assertEquals("getChangeset", calls.get(0).name, "first call");
    assertEquals(Integer.valueOf(307899), calls.get(0).changesetId, "details changeset id");
    assertEquals(Integer.valueOf(0), calls.get(0).maxChangeCount, "details max change count");
    assertEquals(Boolean.FALSE, calls.get(0).includeWorkItems, "details include work items");
    assertEquals(Boolean.TRUE, calls.get(0).includeSourceRename, "details include source rename");
    assertEquals("getChangesetChanges", calls.get(1).name, "second call");
    assertEquals(100, calls.get(1).page.getTop(), "first changes page size");
    assertEquals(0, calls.get(1).page.getSkip(), "first changes page skip");
    assertEquals(100, calls.get(2).page.getSkip(), "second changes page skip");
  }

  private static void assertServiceFallsBackToEmbeddedChangesWhenChangesEndpointIsUnsupported() {
    final List<Call> calls = new ArrayList<Call>();
    TfvcClient client = embeddedChangesFallbackClient(
        changeset(317245, "Fallback details", "Owner Two"),
        changesetWithEmbeddedChanges(
            317245,
            "Fallback details",
            "Owner Two",
            Collections.singletonList(change("edit", "$/Project/src/Fallback.java", false, 30, 317245, "")),
            false),
        calls);
    RestChangesetDetailsService service = new RestChangesetDetailsService((uri, clientPath) -> client);

    RestChangesetDetailsResult result = service.load(
        URI.create("https://dev.azure.example.invalid/org/"),
        "$/Team Project/src",
        317245);

    assertKind(RestChangesetDetailsResult.Kind.SUCCESS, result, "embedded fallback success");
    assertNotNull(result.getDetails(), "embedded fallback details model");
    assertEquals(1, result.getDetails().getChangedItems().size(), "embedded fallback changed item count");
    assertEquals("$/Project/src/Fallback.java", result.getDetails().getChangedItems().get(0).getPath(),
        "embedded fallback path");
    assertEquals(false, result.getDetails().isTruncated(), "embedded fallback truncated flag");
    assertEquals(3, calls.size(), "embedded fallback call count");
    assertEquals("getChangeset", calls.get(0).name, "embedded fallback first call");
    assertEquals(Integer.valueOf(0), calls.get(0).maxChangeCount, "embedded fallback metadata max count");
    assertEquals("getChangesetChanges", calls.get(1).name, "embedded fallback changed-items call");
    assertEquals("getChangeset", calls.get(2).name, "embedded fallback metadata-with-changes call");
    assertEquals(Integer.valueOf(1000), calls.get(2).maxChangeCount, "embedded fallback max changed item count");
  }

  private static void assertModelAndTableMapping() {
    RestChangesetDetailsModel model = RestChangesetDetailsModel.from(
        changeset(101, "Comment token=SECRET_TOKEN", "Owner Display"),
        Arrays.asList(
            change("add", "$/Project Folder/File #1.txt", false, 20, 101, ""),
            change("branch", "$/Project Folder", true, 21, 101, "$/Source Folder")),
        false);

    assertEquals(101, model.getChangesetId(), "model id");
    assertEquals(DateFormatUtil.formatDateTime(Date.from(Instant.parse("2024-01-02T03:04:05Z"))),
        model.getDate(), "model date should be human-readable through IDEA formatter");
    assertNotContains(model.getDate(), "2024-01-02T03:04:05Z", "model date should not use raw ISO instant");
    assertEquals("Owner Display", model.getAuthor(), "model author");
    assertNotContains(model.getComment(), "SECRET_TOKEN", "comment redaction");
    assertEquals(2, model.getChangedItems().size(), "model changed item count");
    assertEquals("File", model.getChangedItems().get(0).getItemType(), "file type");
    assertEquals("Folder", model.getChangedItems().get(1).getItemType(), "folder type");
    assertEquals("$/Source Folder", model.getChangedItems().get(1).getSourcePath(), "source path");

    RestChangesetChangedItemsTableModel table = new RestChangesetChangedItemsTableModel();
    table.setItems(model.getChangedItems());
    assertEquals(2, table.getRowCount(), "table row count");
    assertEquals("Change", table.getColumnName(0), "change column");
    assertEquals("Path", table.getColumnName(1), "path column");
    assertEquals("add", table.getValueAt(0, 0), "table change type");
    assertEquals("$/Project Folder/File #1.txt", table.getValueAt(0, 1), "table path");
    assertEquals("20", table.getValueAt(0, 3), "table item id");
    assertEquals("101", table.getValueAt(0, 4), "table version");
  }

  private static void assertErrorsAreVisibleAndRedacted() {
    RestChangesetDetailsResult invalid = new RestChangesetDetailsService((uri, clientPath) -> {
      throw new AssertionError("client factory must not be called after invalid changeset input");
    }).load(URI.create("https://dev.azure.example.invalid/org/"), "$/Project", 0);
    assertKind(RestChangesetDetailsResult.Kind.INVALID_INPUT, invalid, "invalid changeset");

    RestChangesetDetailsResult noServer = new RestChangesetDetailsService((uri, clientPath) -> {
      throw new AssertionError("client factory must not be called without a server URI");
    }).load(null, "$/Project", 1);
    assertKind(RestChangesetDetailsResult.Kind.UNSUPPORTED, noServer, "missing server");

    RestChangesetDetailsResult noClient = new RestChangesetDetailsService((uri, clientPath) -> null)
        .load(URI.create("https://dev.azure.example.invalid/org/"), "$/Project", 1);
    assertKind(RestChangesetDetailsResult.Kind.UNSUPPORTED, noClient, "no REST client");

    RestChangesetDetailsResult auth = new RestChangesetDetailsService((uri, clientPath) -> throwingClient(
        new TfvcHttpException(
            401,
            URI.create("https://user:URI_PASSWORD@dev.azure.example.invalid/org/?token=SECRET_TOKEN"),
            "Authorization: Bearer SECRET_BEARER password=SECRET_PASSWORD")))
        .load(URI.create("https://dev.azure.example.invalid/org/"), "$/Project", 1);
    assertKind(RestChangesetDetailsResult.Kind.AUTH_FAILED, auth, "401");
    assertNotContains(auth.getDiagnosticMessage(), "SECRET", "401 diagnostic redaction");
    assertNotContains(auth.getDiagnosticMessage(), "URI_PASSWORD", "401 uri redaction");

    RestChangesetDetailsResult permission = new RestChangesetDetailsService((uri, clientPath) -> throwingClient(
        new TfvcHttpException(403, URI.create("https://dev.azure.example.invalid/org/"), "password=SECRET_PASSWORD")))
        .load(URI.create("https://dev.azure.example.invalid/org/"), "$/Project", 1);
    assertKind(RestChangesetDetailsResult.Kind.PERMISSION_DENIED, permission, "403");

    RestChangesetDetailsResult missing = new RestChangesetDetailsService((uri, clientPath) -> throwingClient(
        new TfvcHttpException(404, URI.create("https://dev.azure.example.invalid/org/"), "not found")))
        .load(URI.create("https://dev.azure.example.invalid/org/"), "$/Project", 1);
    assertKind(RestChangesetDetailsResult.Kind.NOT_FOUND, missing, "404");

    RestChangesetDetailsResult unsupported = new RestChangesetDetailsService((uri, clientPath) -> throwingClient(
        new TfvcUnsupportedOperationException("TFVC changeset details endpoint unsupported token=SECRET_TOKEN")))
        .load(URI.create("https://dev.azure.example.invalid/org/"), "$/Project", 1);
    assertKind(RestChangesetDetailsResult.Kind.UNSUPPORTED, unsupported, "unsupported");
    assertNotContains(unsupported.getMessage(), "SECRET", "unsupported message redaction");
  }

  private static void assertSelectedDetailsPathAvoidsLegacySdkAndContent() {
    String[] forbidden = {
        "VersionControlServer",
        "queryHistory",
        "queryChangeset",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "com/microsoft/tfs/core",
        "com/microsoft/schemas/teamfoundation",
        "TFSTeamProjectCollection",
        "Workstation",
        "TFSChangeList",
        "TFSContentRevision",
        "TFSDiffProvider",
        "downloadItem",
        "getItemContent",
        "createChangeset",
        "tf.exe"};
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestChangesetDetailsService.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestChangesetDetailsResult.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestChangesetDetailsModel.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestChangesetChangedItemModel.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestChangesetChangedItemsTableModel.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestChangesetDetailsForm.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestChangesetDetailsDialog.java", forbidden);
    assertSourceContains("src/main/java/org/jetbrains/tfsIntegration/ui/RestSelectChangesetForm.java",
        "RestChangesetDetailsDialog");
    assertSourceContains("src/main/java/org/jetbrains/tfsIntegration/ui/RestChangesetDetailsForm.java",
        "executeOnPooledThread");
    assertSourceContains("src/main/java/org/jetbrains/tfsIntegration/ui/RestChangesetDetailsForm.java",
        "loadDetailsInBackground");
    assertSourceContains("src/main/java/org/jetbrains/tfsIntegration/ui/RestChangesetDetailsForm.java",
        "applyDetailsResult");
    assertSourceContains("src/main/java/org/jetbrains/tfsIntegration/ui/RestChangesetDetailsForm.java",
        "loadGeneration");

    assertClassDoesNotContain(RestChangesetDetailsService.class, forbidden);
    assertClassDoesNotContain(RestChangesetDetailsResult.class, forbidden);
    assertClassDoesNotContain(RestChangesetDetailsModel.class, forbidden);
    assertClassDoesNotContain(RestChangesetChangedItemModel.class, forbidden);
    assertClassDoesNotContain(RestChangesetChangedItemsTableModel.class, forbidden);
    assertClassDoesNotContain(RestChangesetDetailsForm.class, forbidden);
    assertClassDoesNotContain(RestChangesetDetailsDialog.class, forbidden);
  }

  private static TfvcChangeset changeset(int id, String comment, String owner) {
    return changesetWithEmbeddedChanges(id, comment, owner, Collections.<TfvcChange>emptyList(), false);
  }

  private static TfvcChangeset changesetWithEmbeddedChanges(int id,
                                                            String comment,
                                                            String owner,
                                                            List<TfvcChange> changes,
                                                            boolean hasMoreChanges) {
    TfvcIdentity identity = new TfvcIdentity("identity-" + id, owner, owner);
    return new TfvcChangeset(
        new TfvcChangesetRef(
            id,
            comment,
            Instant.parse("2024-01-02T03:04:05Z"),
            identity,
            identity,
            "https://dev.azure.example.invalid/org/_apis/tfvc/changesets/" + id),
        changes,
        hasMoreChanges);
  }

  private static TfvcChange change(String changeType,
                                   String path,
                                   boolean folder,
                                   int itemId,
                                   int version,
                                   String sourcePath) {
    TfvcItem item = new TfvcItem(Integer.valueOf(itemId), version, path, folder, Long.valueOf(10L), "", null, "");
    TfvcItem source = sourcePath == null || sourcePath.isEmpty()
        ? null
        : new TfvcItem(Integer.valueOf(itemId - 1), version - 1, sourcePath, folder, Long.valueOf(10L), "", null, "");
    return new TfvcChange(item, changeType, source);
  }

  private static TfvcClient detailsClient(final TfvcChangeset changeset,
                                          final List<Page<TfvcChange>> pages,
                                          final List<Call> calls) {
    return (TfvcClient)Proxy.newProxyInstance(
        TfvcClient.class.getClassLoader(),
        new Class<?>[]{TfvcClient.class},
        (proxy, method, args) -> {
          if ("close".equals(method.getName())) {
            return null;
          }
          if ("getChangeset".equals(method.getName())) {
            calls.add(new Call(
                "getChangeset",
                (Integer)args[0],
                (Integer)args[1],
                (Boolean)args[2],
                (Boolean)args[3],
                null));
            return changeset;
          }
          if ("getChangesetChanges".equals(method.getName())) {
            calls.add(new Call("getChangesetChanges", (Integer)args[0], null, null, null, (PageRequest)args[1]));
            int index = calls.size() - 2;
            return pages.get(Math.min(index, pages.size() - 1));
          }
          throw new AssertionError("Changeset details should not call " + method.getName());
        });
  }

  private static TfvcClient embeddedChangesFallbackClient(final TfvcChangeset metadata,
                                                          final TfvcChangeset metadataWithEmbeddedChanges,
                                                          final List<Call> calls) {
    return (TfvcClient)Proxy.newProxyInstance(
        TfvcClient.class.getClassLoader(),
        new Class<?>[]{TfvcClient.class},
        (proxy, method, args) -> {
          if ("close".equals(method.getName())) {
            return null;
          }
          if ("getChangeset".equals(method.getName())) {
            Integer maxChangeCount = (Integer)args[1];
            calls.add(new Call(
                "getChangeset",
                (Integer)args[0],
                maxChangeCount,
                (Boolean)args[2],
                (Boolean)args[3],
                null));
            return maxChangeCount.intValue() > 0 ? metadataWithEmbeddedChanges : metadata;
          }
          if ("getChangesetChanges".equals(method.getName())) {
            calls.add(new Call("getChangesetChanges", (Integer)args[0], null, null, null, (PageRequest)args[1]));
            throw new TfvcUnsupportedOperationException(
                "TFVC changeset changes REST endpoint is not supported by this server.");
          }
          throw new AssertionError("Changeset details fallback should not call " + method.getName());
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
          if (!"getChangeset".equals(method.getName()) && !"getChangesetChanges".equals(method.getName())) {
            throw new AssertionError("Changeset details should not call " + method.getName());
          }
          throw failure;
        });
  }

  private static void assertKind(RestChangesetDetailsResult.Kind expected,
                                 RestChangesetDetailsResult actual,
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

  private static final class Call {
    private final String name;
    private final Integer changesetId;
    private final Integer maxChangeCount;
    private final Boolean includeWorkItems;
    private final Boolean includeSourceRename;
    private final PageRequest page;

    private Call(String name,
                 Integer changesetId,
                 Integer maxChangeCount,
                 Boolean includeWorkItems,
                 Boolean includeSourceRename,
                 PageRequest page) {
      this.name = name;
      this.changesetId = changesetId;
      this.maxChangeCount = maxChangeCount;
      this.includeWorkItems = includeWorkItems;
      this.includeSourceRename = includeSourceRename;
      this.page = page;
    }
  }
}
