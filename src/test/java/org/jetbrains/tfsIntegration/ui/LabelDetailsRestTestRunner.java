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
import org.jetbrains.tfsIntegration.tfvc.Page;
import org.jetbrains.tfsIntegration.tfvc.PageRequest;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcHttpException;
import org.jetbrains.tfsIntegration.tfvc.TfvcIdentity;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;
import org.jetbrains.tfsIntegration.tfvc.TfvcLabel;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;

public final class LabelDetailsRestTestRunner {
  private LabelDetailsRestTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    assertDetailsServiceLoadsMetadataAndPagedItems();
    assertMetadataOnlyWhenItemListingIsNotSafe();
    assertErrorsAreVisibleAndRedacted();
    assertDetailsModelsAndTableMapping();
    assertSelectedPathAvoidsLegacySdkAndMutation();
    System.out.println("All TFS label details REST tests passed");
  }

  private static void assertDetailsServiceLoadsMetadataAndPagedItems() {
    TfvcLabelUiModel label = TfvcLabelUiModel.from(label("301", "Release", "$/Project", "Owner Display"));
    List<PageRequest> requests = new ArrayList<PageRequest>();
    RestLabelDetailsService service = new RestLabelDetailsService((uri, clientPath) -> {
      assertEquals(URI.create("https://dev.azure.example.invalid/org/"), uri, "server uri");
      assertEquals("$/Project/src", clientPath, "client path");
      return labelItemsClient(
          Arrays.asList(
              new Page<TfvcItem>(
                  Collections.singletonList(item(11, 7, "$/Project/src/A.java", false, 123L)),
                  PageRequest.first(100),
                  true),
              new Page<TfvcItem>(
                  Collections.singletonList(item(12, 8, "$/Project/src/Folder", true, null)),
                  new PageRequest(100, 100),
                  false)),
          requests);
    });

    RestLabelDetailsResult result = service.load(
        URI.create("https://dev.azure.example.invalid/org/"),
        "$/Project/src",
        label);

    assertKind(RestLabelDetailsResult.Kind.SUCCESS, result, "label details success");
    assertEquals("301", result.getDetails().getId(), "details id");
    assertEquals("Release", result.getDetails().getName(), "details name");
    assertEquals("$/Project", result.getDetails().getScope(), "details scope");
    assertEquals("Owner Display", result.getDetails().getOwner(), "details owner");
    assertEquals("description", result.getDetails().getDescription(), "details description");
    assertEquals("2024-01-02T03:04:05Z", result.getDetails().getModifiedDate(), "details modified date");
    assertEquals(2, result.getDetails().getItems().size(), "label item count");
    assertEquals("$/Project/src/A.java", result.getDetails().getItems().get(0).getPath(), "first item path");
    assertEquals("File", result.getDetails().getItems().get(0).getItemType(), "first item type");
    assertEquals("Folder", result.getDetails().getItems().get(1).getItemType(), "second item type");
    assertEquals(2, requests.size(), "label item page count");
    assertEquals(100, requests.get(0).getTop(), "first page size");
    assertEquals(0, requests.get(0).getSkip(), "first page skip");
    assertEquals(100, requests.get(1).getSkip(), "second page skip");
  }

  private static void assertMetadataOnlyWhenItemListingIsNotSafe() {
    TfvcLabelUiModel label = new TfvcLabelUiModel("", "Name", "$/", "Owner");
    RestLabelDetailsService service = new RestLabelDetailsService((uri, clientPath) -> {
      throw new AssertionError("client factory must not be called when label id is missing");
    });

    RestLabelDetailsResult result = service.load(null, "$/", label);

    assertKind(RestLabelDetailsResult.Kind.SUCCESS, result, "metadata-only details");
    assertEquals(0, result.getDetails().getItems().size(), "metadata-only item count");
    assertEquals(false, result.getDetails().isItemsLoaded(), "metadata-only item load flag");
    assertContains(result.getMessage(), "metadata only", "metadata-only visible message");
  }

  private static void assertErrorsAreVisibleAndRedacted() {
    TfvcLabelUiModel label = new TfvcLabelUiModel("401", "Name", "$/", "Owner");

    RestLabelDetailsResult noServer = new RestLabelDetailsService((uri, clientPath) -> {
      throw new AssertionError("client factory must not be called without a server URI");
    }).load(null, "$/", label);
    assertKind(RestLabelDetailsResult.Kind.UNSUPPORTED, noServer, "missing server");

    RestLabelDetailsResult noClient = new RestLabelDetailsService((uri, clientPath) -> null)
        .load(URI.create("https://dev.azure.example.invalid/org/"), "$/", label);
    assertKind(RestLabelDetailsResult.Kind.UNSUPPORTED, noClient, "no REST client");

    RestLabelDetailsResult auth = new RestLabelDetailsService((uri, clientPath) -> throwingClient(
        new TfvcHttpException(
            401,
            URI.create("https://user:URI_PASSWORD@dev.azure.example.invalid/org/?token=SECRET_TOKEN"),
            "Authorization: Bearer SECRET_BEARER password=SECRET_PASSWORD")))
        .load(URI.create("https://dev.azure.example.invalid/org/"), "$/", label);
    assertKind(RestLabelDetailsResult.Kind.AUTH_FAILED, auth, "401");
    assertNotContains(auth.getDiagnosticMessage(), "SECRET", "401 diagnostic redaction");
    assertNotContains(auth.getDiagnosticMessage(), "URI_PASSWORD", "401 URI redaction");

    RestLabelDetailsResult permission = new RestLabelDetailsService((uri, clientPath) -> throwingClient(
        new TfvcHttpException(403, URI.create("https://dev.azure.example.invalid/org/"), "password=SECRET_PASSWORD")))
        .load(URI.create("https://dev.azure.example.invalid/org/"), "$/", label);
    assertKind(RestLabelDetailsResult.Kind.PERMISSION_DENIED, permission, "403");

    RestLabelDetailsResult missing = new RestLabelDetailsService((uri, clientPath) -> throwingClient(
        new TfvcHttpException(404, URI.create("https://dev.azure.example.invalid/org/"), "not found")))
        .load(URI.create("https://dev.azure.example.invalid/org/"), "$/", label);
    assertKind(RestLabelDetailsResult.Kind.NOT_FOUND, missing, "404");

    RestLabelDetailsResult unsupported = new RestLabelDetailsService((uri, clientPath) -> throwingClient(
        new TfvcUnsupportedOperationException("TFVC label items endpoint unsupported token=SECRET_TOKEN")))
        .load(URI.create("https://dev.azure.example.invalid/org/"), "$/", label);
    assertKind(RestLabelDetailsResult.Kind.UNSUPPORTED, unsupported, "unsupported");
    assertNotContains(unsupported.getMessage(), "SECRET", "unsupported message redaction");
  }

  private static void assertDetailsModelsAndTableMapping() {
    TfvcLabelUiModel label = TfvcLabelUiModel.from(label("501", "Nightly", "$/Project", "Owner Display"));
    RestLabelDetailsModel details = RestLabelDetailsModel.from(
        label,
        Collections.singletonList(item(31, 9, "$/Project/src/B.java", false, 456L)),
        true,
        false);

    assertEquals("501", details.getId(), "model id");
    assertEquals("Nightly", details.getName(), "model name");
    assertEquals("$/Project", details.getScope(), "model scope");
    assertEquals("Owner Display", details.getOwner(), "model owner");
    assertEquals("description", details.getDescription(), "model description");
    assertEquals("2024-01-02T03:04:05Z", details.getModifiedDate(), "model modified date");
    assertEquals(true, details.isItemsLoaded(), "model items loaded");
    assertEquals(false, details.isItemsTruncated(), "model items truncated");
    assertEquals(1, details.getItems().size(), "model item count");

    RestLabelItemsTableModel table = new RestLabelItemsTableModel();
    table.setItems(details.getItems());
    assertEquals(1, table.getRowCount(), "table row count");
    assertEquals("Path", table.getColumnName(0), "table path column");
    assertEquals("$/Project/src/B.java", table.getValueAt(0, 0), "table path value");
    assertEquals("File", table.getValueAt(0, 1), "table type value");
    assertEquals("31", table.getValueAt(0, 2), "table item id value");
    assertEquals("9", table.getValueAt(0, 3), "table version value");
    assertEquals("456", table.getValueAt(0, 4), "table size value");
  }

  private static void assertSelectedPathAvoidsLegacySdkAndMutation() {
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
        "CreateLabel",
        "EditLabel",
        "DeleteLabel",
        "downloadItem",
        "getItemContent",
        "tf.exe"};

    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestLabelDetailsDialog.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestLabelDetailsForm.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestLabelDetailsService.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestLabelDetailsResult.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestLabelDetailsModel.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestLabelItemUiModel.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestLabelItemsTableModel.java", forbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/RestSelectLabelForm.java", forbidden);
    assertSourceContains("src/main/java/org/jetbrains/tfsIntegration/ui/RestSelectLabelForm.java", "RestLabelDetailsDialog");
    assertSourceContains("src/main/java/org/jetbrains/tfsIntegration/ui/RestSelectLabelForm.java", "detailsButton");

    assertClassDoesNotContain(RestLabelDetailsDialog.class, forbidden);
    assertClassDoesNotContain(RestLabelDetailsForm.class, forbidden);
    assertClassDoesNotContain(RestLabelDetailsService.class, forbidden);
    assertClassDoesNotContain(RestLabelDetailsResult.class, forbidden);
    assertClassDoesNotContain(RestLabelDetailsModel.class, forbidden);
    assertClassDoesNotContain(RestLabelItemUiModel.class, forbidden);
    assertClassDoesNotContain(RestLabelItemsTableModel.class, forbidden);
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
        "https://dev.azure.example.invalid/org/_apis/tfvc/labels/" + id + "?token=SECRET_TOKEN");
  }

  private static TfvcItem item(int id, int version, String path, boolean folder, Long size) {
    return new TfvcItem(id, version, path, folder, size, "hash", null, "https://dev.azure.example.invalid/item/" + id);
  }

  private static TfvcClient labelItemsClient(final List<Page<TfvcItem>> pages, final List<PageRequest> requests) {
    return (TfvcClient)Proxy.newProxyInstance(
        TfvcClient.class.getClassLoader(),
        new Class<?>[]{TfvcClient.class},
        (proxy, method, args) -> {
          if ("close".equals(method.getName())) {
            return null;
          }
          if (!"getLabelItems".equals(method.getName())) {
            throw new AssertionError("Label details should only call getLabelItems, not " + method.getName());
          }
          assertEquals("301", args[0], "label item id");
          requests.add((PageRequest)args[1]);
          int index = requests.size() - 1;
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
          if (!"getLabelItems".equals(method.getName())) {
            throw new AssertionError("Label details should only call getLabelItems, not " + method.getName());
          }
          throw failure;
        });
  }

  private static void assertKind(RestLabelDetailsResult.Kind expected,
                                 RestLabelDetailsResult actual,
                                 String label) {
    assertEquals(expected, actual.getKind(), label + " kind");
    if (actual.getMessage() == null || actual.getMessage().trim().isEmpty()) {
      throw new AssertionError(label + " should have a visible message");
    }
  }

  private static String source(String path) {
    try {
      return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new AssertionError("failed to read source file " + path, e);
    }
  }

  private static void assertSourceContains(String path, String expected) {
    assertContains(source(path), expected, path);
  }

  private static void assertSourceDoesNotContain(String path, String... forbidden) {
    String text = source(path);
    for (String token : forbidden) {
      assertNotContains(text, token, path);
    }
  }

  private static void assertClassDoesNotContain(Class<?> type, String... forbidden) {
    String text = classResource(type.getName().replace('.', '/') + ".class");
    for (String token : forbidden) {
      assertNotContains(text, token, type.getName());
    }
  }

  private static String classResource(String resource) {
    try (InputStream input = LabelDetailsRestTestRunner.class.getClassLoader().getResourceAsStream(resource);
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
      throw new AssertionError("failed to read class resource " + resource, e);
    }
  }

  private static void assertEquals(Object expected, Object actual, String label) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      throw new AssertionError(label + " expected <" + expected + "> but was <" + actual + ">");
    }
  }

  private static void assertContains(String text, String expected, String label) {
    if (text == null || !text.contains(expected)) {
      throw new AssertionError(label + " missing expected token: " + expected);
    }
  }

  private static void assertNotContains(String text, String forbidden, String label) {
    if (text != null && text.contains(forbidden)) {
      throw new AssertionError(label + " contains forbidden token: " + forbidden);
    }
  }

}
