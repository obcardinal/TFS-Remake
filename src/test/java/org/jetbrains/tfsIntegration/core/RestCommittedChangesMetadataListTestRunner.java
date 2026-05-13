package org.jetbrains.tfsIntegration.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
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
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetQuery;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetRef;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;
import org.jetbrains.tfsIntegration.tfvc.TfvcHttpException;
import org.jetbrains.tfsIntegration.tfvc.TfvcIdentity;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;

public final class RestCommittedChangesMetadataListTestRunner {
  private RestCommittedChangesMetadataListTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    assertFacadeUsesRestChangesetListingOnly();
    assertFacadeMapsFiltersAndPaging();
    assertFacadeCarriesNextPageRequestWithoutDetailHydration();
    assertFacadeMapsErrorsAndRedactsDiagnostics();
    assertFacadeMapsRowsAndEmptyResults();
    assertFacadeAvoidsCommittedChangeContractsAndLegacySdk();
    System.out.println("All TFS committed changes REST metadata list tests passed");
  }

  private static void assertFacadeUsesRestChangesetListingOnly() {
    final List<QueryCall> calls = new ArrayList<QueryCall>();
    String fullComment = "Repository metadata keeps the complete changeset comment instead of the Azure DevOps default short summary.";
    TfvcClient client = changesetsClient(
        Collections.singletonList(new Page<TfvcChangesetRef>(
            Arrays.asList(
                changeset(301, fullComment, "Owner One", "https://dev.azure.example.invalid/org/_apis/tfvc/changesets/301"),
                changeset(302, "Second", "DOMAIN\\owner", "https://dev.azure.example.invalid/org/_apis/tfvc/changesets/302")),
            PageRequest.first(2),
            true)),
        calls);
    RestCommittedChangesMetadataService service = new RestCommittedChangesMetadataService(client);

    RestCommittedChangesMetadataResult result = service.list(
        new RestCommittedChangesMetadataQuery()
            .itemPath("$/Team Project/src")
            .author(" DOMAIN\\owner ")
            .fromChangesetId(300)
            .toChangesetId(400)
            .followRenames(Boolean.TRUE)
            .orderBy("id desc"),
        PageRequest.first(2));

    assertKind(RestCommittedChangesMetadataResult.Kind.SUCCESS, result, "metadata list success");
    assertEquals(2, result.getRows().size(), "row count");
    assertEquals(301, result.getRows().get(0).getChangesetId(), "first changeset id");
    assertEquals(fullComment, result.getRows().get(0).getComment(), "first full comment");
    assertEquals(302, result.getRows().get(1).getChangesetId(), "second changeset id");
    assertEquals(true, result.hasMore(), "has more");
    assertEquals(2, result.getNextPageRequest().getSkip(), "next skip");
    assertEquals(1, calls.size(), "listChangesets call count");
    assertQueryValue("$/Team Project/src", calls.get(0).query, "itemPath", "item path");
    assertQueryValue("DOMAIN\\owner", calls.get(0).query, "author", "author");
    assertQueryValue(Integer.valueOf(300), calls.get(0).query, "fromId", "from id");
    assertQueryValue(Integer.valueOf(400), calls.get(0).query, "toId", "to id");
    assertQueryValue(Boolean.TRUE, calls.get(0).query, "followRenames", "follow renames");
    assertQueryValue("id desc", calls.get(0).query, "orderBy", "order by");
    assertEquals(2, calls.get(0).page.getTop(), "page top");
    assertEquals(0, calls.get(0).page.getSkip(), "page skip");
  }

  private static void assertFacadeMapsFiltersAndPaging() {
    final List<QueryCall> calls = new ArrayList<QueryCall>();
    TfvcClient client = changesetsClient(
        Collections.singletonList(new Page<TfvcChangesetRef>(
            Collections.singletonList(changeset(501, "Date range", "Owner", null)),
            new PageRequest(25, 50),
            false)),
        calls);
    RestCommittedChangesMetadataService service = new RestCommittedChangesMetadataService(client);
    Instant from = Instant.parse("2024-01-02T03:04:05Z");
    Instant to = Instant.parse("2024-02-03T04:05:06Z");

    RestCommittedChangesMetadataResult result = service.list(
        new RestCommittedChangesMetadataQuery()
            .itemPath("$/Project")
            .fromDate(from)
            .toDate(to),
        new PageRequest(25, 50));

    assertKind(RestCommittedChangesMetadataResult.Kind.SUCCESS, result, "date list success");
    assertEquals(true, result.hasMore(), "date has next probe");
    assertEquals(25, result.getNextPageRequest().getTop(), "date next request top");
    assertEquals(51, result.getNextPageRequest().getSkip(), "date next request skip");
    assertQueryValue(from, calls.get(0).query, "fromDate", "from date");
    assertQueryValue(to, calls.get(0).query, "toDate", "to date");
    assertQueryValue(null, calls.get(0).query, "fromId", "date from id");
    assertQueryValue(null, calls.get(0).query, "toId", "date to id");
    assertEquals(25, calls.get(0).page.getTop(), "date page top");
    assertEquals(50, calls.get(0).page.getSkip(), "date page skip");
  }

  private static void assertFacadeCarriesNextPageRequestWithoutDetailHydration() {
    final List<QueryCall> calls = new ArrayList<QueryCall>();
    TfvcClient client = changesetsClient(
        Arrays.asList(
            new Page<TfvcChangesetRef>(
                Arrays.asList(
                    changeset(801, "Page one", "Owner", null),
                    changeset(800, "Page one second", "Owner", null)),
                PageRequest.first(2),
                true),
            new Page<TfvcChangesetRef>(
                Collections.singletonList(changeset(799, "Page two", "Owner", null)),
                new PageRequest(2, 2),
                false),
            new Page<TfvcChangesetRef>(
                Collections.<TfvcChangesetRef>emptyList(),
                new PageRequest(2, 3),
                false)),
        calls);
    RestCommittedChangesMetadataService service = new RestCommittedChangesMetadataService(client);
    RestCommittedChangesMetadataQuery query = new RestCommittedChangesMetadataQuery().itemPath("$/Project");

    RestCommittedChangesMetadataResult first = service.list(query, PageRequest.first(2));
    assertKind(RestCommittedChangesMetadataResult.Kind.SUCCESS, first, "first lazy metadata page");
    assertEquals(true, first.hasMore(), "first lazy page has more");
    assertEquals(2, first.getNextPageRequest().getTop(), "first lazy next top");
    assertEquals(2, first.getNextPageRequest().getSkip(), "first lazy next skip");

    RestCommittedChangesMetadataResult second = service.list(query, first.getNextPageRequest());
    assertKind(RestCommittedChangesMetadataResult.Kind.SUCCESS, second, "second lazy metadata page");
    assertEquals(true, second.hasMore(), "second partial lazy page keeps next probe");
    assertEquals(2, second.getNextPageRequest().getTop(), "second lazy next top");
    assertEquals(3, second.getNextPageRequest().getSkip(), "second lazy next skip");

    RestCommittedChangesMetadataResult third = service.list(query, second.getNextPageRequest());
    assertKind(RestCommittedChangesMetadataResult.Kind.EMPTY, third, "third lazy metadata page is terminal");
    assertEquals(false, third.hasMore(), "third lazy page has no more");
    assertEquals(null, third.getNextPageRequest(), "third lazy page next request");
    assertEquals(3, calls.size(), "lazy metadata page call count");
    assertEquals(2, calls.get(0).page.getTop(), "first lazy call top");
    assertEquals(0, calls.get(0).page.getSkip(), "first lazy call skip");
    assertEquals(2, calls.get(1).page.getTop(), "second lazy call top");
    assertEquals(2, calls.get(1).page.getSkip(), "second lazy call skip");
    assertEquals(2, calls.get(2).page.getTop(), "third lazy call top");
    assertEquals(3, calls.get(2).page.getSkip(), "third lazy call skip");
  }

  private static void assertFacadeMapsErrorsAndRedactsDiagnostics() {
    RestCommittedChangesMetadataResult noClient = new RestCommittedChangesMetadataService(null)
        .list(new RestCommittedChangesMetadataQuery().itemPath("$/Project"), PageRequest.first(10));
    assertKind(RestCommittedChangesMetadataResult.Kind.NO_CLIENT, noClient, "no client");

    RestCommittedChangesMetadataResult auth = new RestCommittedChangesMetadataService(throwingClient(
        new TfvcHttpException(
            401,
            URI.create("https://user:URI_PASSWORD@dev.azure.example.invalid/org/?token=SECRET_TOKEN"),
            "Authorization: Bearer SECRET_BEARER password=SECRET_PASSWORD")))
        .list(new RestCommittedChangesMetadataQuery().itemPath("$/Project"), PageRequest.first(10));
    assertKind(RestCommittedChangesMetadataResult.Kind.AUTHENTICATION_FAILED, auth, "401");
    assertNotContains(auth.getDiagnosticMessage(), "SECRET", "401 diagnostic redaction");
    assertNotContains(auth.getDiagnosticMessage(), "URI_PASSWORD", "401 uri redaction");

    RestCommittedChangesMetadataResult permission = new RestCommittedChangesMetadataService(throwingClient(
        new TfvcHttpException(403, URI.create("https://dev.azure.example.invalid/org/"), "password=SECRET_PASSWORD")))
        .list(new RestCommittedChangesMetadataQuery().itemPath("$/Project"), PageRequest.first(10));
    assertKind(RestCommittedChangesMetadataResult.Kind.PERMISSION_DENIED, permission, "403");
    assertNotContains(permission.getDiagnosticMessage(), "SECRET", "403 diagnostic redaction");

    RestCommittedChangesMetadataResult missing = new RestCommittedChangesMetadataService(throwingClient(
        new TfvcHttpException(404, URI.create("https://dev.azure.example.invalid/org/"), "not found")))
        .list(new RestCommittedChangesMetadataQuery().itemPath("$/Project"), PageRequest.first(10));
    assertKind(RestCommittedChangesMetadataResult.Kind.NOT_FOUND, missing, "404");

    RestCommittedChangesMetadataResult unsupported = new RestCommittedChangesMetadataService(throwingClient(
        new TfvcUnsupportedOperationException("changesets endpoint unsupported token=SECRET_TOKEN")))
        .list(new RestCommittedChangesMetadataQuery().itemPath("$/Project"), PageRequest.first(10));
    assertKind(RestCommittedChangesMetadataResult.Kind.UNSUPPORTED, unsupported, "unsupported");
    assertNotContains(unsupported.getMessage(), "SECRET", "unsupported message redaction");

    RestCommittedChangesMetadataResult failed = new RestCommittedChangesMetadataService(throwingClient(
        new TfvcException("metadata list failed access_token=SECRET_TOKEN")))
        .list(new RestCommittedChangesMetadataQuery().itemPath("$/Project"), PageRequest.first(10));
    assertKind(RestCommittedChangesMetadataResult.Kind.ERROR, failed, "generic failure");
    assertNotContains(failed.getMessage(), "SECRET", "generic failure message redaction");
  }

  private static void assertFacadeMapsRowsAndEmptyResults() {
    RestCommittedChangesMetadataRow row = RestCommittedChangesMetadataRow.from(changeset(
        701,
        "Fixed token=SECRET_TOKEN",
        "DOMAIN\\display",
        "https://user:URI_PASSWORD@dev.azure.example.invalid/org/_apis/tfvc/changesets/701?token=SECRET_TOKEN"));
    assertEquals(701, row.getChangesetId(), "row id");
    assertEquals("DOMAIN\\display", row.getAuthor(), "row author");
    assertEquals("2024-01-02T03:04:05Z", row.getDate(), "row date");
    assertNotContains(row.getComment(), "SECRET", "row comment redaction");
    assertNotContains(row.getUrl(), "SECRET", "row url token redaction");
    assertNotContains(row.getUrl(), "URI_PASSWORD", "row url user-info redaction");

    RestCommittedChangesMetadataResult empty = new RestCommittedChangesMetadataService(changesetsClient(
        Collections.singletonList(new Page<TfvcChangesetRef>(Collections.<TfvcChangesetRef>emptyList(), PageRequest.first(10), false)),
        new ArrayList<QueryCall>()))
        .list(new RestCommittedChangesMetadataQuery().itemPath("$/Project"), PageRequest.first(10));
    assertKind(RestCommittedChangesMetadataResult.Kind.EMPTY, empty, "empty result");
    assertEquals(0, empty.getRows().size(), "empty row count");
  }

  private static void assertFacadeAvoidsCommittedChangeContractsAndLegacySdk() {
    String[] sourceForbidden = {
        "CommittedChangeList",
        "TFSChangeList",
        "TFSContentRevision",
        "ContentRevision",
        "com.intellij.openapi.vcs.changes.Change",
        "new Change",
        "TFSDiffProvider",
        "showChangesListBrowser",
        "VersionControlServer",
        "queryHistory",
        "queryChangeset",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "com.microsoft.tfs.core",
        "com/microsoft/tfs/core",
        "com.microsoft.schemas.teamfoundation",
        "com/microsoft/schemas/teamfoundation",
        "Workstation",
        "downloadItem",
        "getItemContent",
        "getChangesetChanges",
        "createChangeset",
        "tf.exe"};
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/core/RestCommittedChangesMetadataService.java", sourceForbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/core/RestCommittedChangesMetadataQuery.java", sourceForbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/core/RestCommittedChangesMetadataResult.java", sourceForbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/core/RestCommittedChangesMetadataRow.java", sourceForbidden);
    assertSourceContains("src/main/java/org/jetbrains/tfsIntegration/core/RestCommittedChangesMetadataService.java", "client.listChangesets");
    assertSourceContains("src/main/java/org/jetbrains/tfsIntegration/core/RestCommittedChangesMetadataService.java", "PageRequest.first");
    assertSourceContains("src/main/java/org/jetbrains/tfsIntegration/core/RestCommittedChangesMetadataService.java", "DEFAULT_PAGE_SIZE = 100");

    String[] bytecodeForbidden = {
        "CommittedChangeList",
        "TFSChangeList",
        "TFSContentRevision",
        "ContentRevision",
        "com/intellij/openapi/vcs/changes/Change",
        "TFSDiffProvider",
        "showChangesListBrowser",
        "VersionControlServer",
        "queryHistory",
        "queryChangeset",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "com/microsoft/tfs/core",
        "com/microsoft/schemas/teamfoundation",
        "Workstation",
        "downloadItem",
        "getItemContent",
        "getChangesetChanges",
        "createChangeset",
        "tf.exe"};
    String serviceBytes = classResource("org/jetbrains/tfsIntegration/core/RestCommittedChangesMetadataService.class");
    assertContains(serviceBytes, "listChangesets", "facade bytecode should call listChangesets");
    assertContains(serviceBytes, "PageRequest", "facade bytecode should default to a page request");
    assertContains(serviceBytes, "first", "facade bytecode should call the first page helper");
    assertClassDoesNotContain(RestCommittedChangesMetadataService.class, bytecodeForbidden);
    assertClassDoesNotContain(RestCommittedChangesMetadataQuery.class, bytecodeForbidden);
    assertClassDoesNotContain(RestCommittedChangesMetadataResult.class, bytecodeForbidden);
    assertClassDoesNotContain(RestCommittedChangesMetadataRow.class, bytecodeForbidden);
  }

  private static TfvcChangesetRef changeset(int id, String comment, String owner, String url) {
    TfvcIdentity identity = new TfvcIdentity("identity-" + id, owner, owner);
    return new TfvcChangesetRef(
        id,
        comment,
        Instant.parse("2024-01-02T03:04:05Z"),
        identity,
        identity,
        url);
  }

  private static TfvcClient changesetsClient(final List<Page<TfvcChangesetRef>> pages, final List<QueryCall> calls) {
    return (TfvcClient)Proxy.newProxyInstance(
        TfvcClient.class.getClassLoader(),
        new Class<?>[]{TfvcClient.class},
        (proxy, method, args) -> {
          if ("close".equals(method.getName())) {
            return null;
          }
          if (method.getDeclaringClass() == Object.class) {
            return method.invoke(RestCommittedChangesMetadataListTestRunner.class, args);
          }
          if (!"listChangesets".equals(method.getName())) {
            throw new AssertionError("metadata facade should only call listChangesets, not " + method.getName());
          }
          calls.add(new QueryCall((TfvcChangesetQuery)args[0], (PageRequest)args[1]));
          int index = calls.size() - 1;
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
          if (method.getDeclaringClass() == Object.class) {
            return method.invoke(RestCommittedChangesMetadataListTestRunner.class, args);
          }
          if (!"listChangesets".equals(method.getName())) {
            throw new AssertionError("metadata facade should only call listChangesets, not " + method.getName());
          }
          throw failure;
        });
  }

  private static void assertKind(RestCommittedChangesMetadataResult.Kind expected,
                                 RestCommittedChangesMetadataResult actual,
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
    return classResource(type.getName().replace('.', '/') + ".class");
  }

  private static String classResource(String resource) {
    try (InputStream input = RestCommittedChangesMetadataListTestRunner.class.getClassLoader().getResourceAsStream(resource);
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

  private static void assertContains(String text, String expected, String label) {
    if (text == null || !text.contains(expected)) {
      throw new AssertionError(label + " missing expected token: " + expected);
    }
  }

  private static final class QueryCall {
    private final TfvcChangesetQuery query;
    private final PageRequest page;

    private QueryCall(TfvcChangesetQuery query, PageRequest page) {
      this.query = query;
      this.page = page;
    }
  }
}
