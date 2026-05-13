package org.jetbrains.tfsIntegration.ui;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import org.jetbrains.tfsIntegration.actions.RestCommittedChangesMetadataAction;
import org.jetbrains.tfsIntegration.core.RestCommittedChangesMetadataRow;

public final class RestCommittedChangesMetadataUiTestRunner {
  private RestCommittedChangesMetadataUiTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    assertTableModelMapsMetadataRows();
    assertTableModelAppendsLazyRows();
    assertDateFiltersParseForOlderHistorySearch();
    assertStandaloneActionIsRegistered();
    assertUiPathUsesMetadataFacadeAndDetailsDialog();
    assertUiPathAvoidsCommittedChangeContractsAndLegacySdk();
    System.out.println("All TFS committed changes REST metadata UI tests passed");
  }

  private static void assertTableModelAppendsLazyRows() {
    RestCommittedChangesMetadataTableModel model = new RestCommittedChangesMetadataTableModel();
    model.setRows(Collections.singletonList(new RestCommittedChangesMetadataRow(2001, "date1", "owner1", "one", "")));
    model.addRows(Collections.singletonList(new RestCommittedChangesMetadataRow(2000, "date2", "owner2", "two", "")));

    assertEquals(2, model.getRowCount(), "lazy append row count");
    assertEquals(Integer.valueOf(2001), model.getValueAt(0, 0), "lazy append first row preserved");
    assertEquals(Integer.valueOf(2000), model.getValueAt(1, 0), "lazy append second row");

    model.addRows(null);
    model.addRows(Collections.<RestCommittedChangesMetadataRow>emptyList());
    assertEquals(2, model.getRowCount(), "empty lazy append should not mutate rows");
  }

  private static void assertDateFiltersParseForOlderHistorySearch() throws Exception {
    assertEquals(
        Instant.parse("2026-04-07T00:00:00Z"),
        RestCommittedChangesMetadataForm.parseOptionalDate("2026-04-07", "From date", false),
        "date-only lower bound");
    assertEquals(
        Instant.parse("2026-04-07T23:59:59.999999999Z"),
        RestCommittedChangesMetadataForm.parseOptionalDate("2026-04-07", "To date", true),
        "date-only upper bound");
    assertEquals(
        Instant.parse("2026-04-07T12:30:00Z"),
        RestCommittedChangesMetadataForm.parseOptionalDate("2026-04-07T12:30:00Z", "From date", false),
        "ISO instant date filter");
  }

  private static void assertTableModelMapsMetadataRows() {
    RestCommittedChangesMetadataTableModel model = new RestCommittedChangesMetadataTableModel();
    model.setRows(Arrays.asList(
        new RestCommittedChangesMetadataRow(
            1001,
            "2024-01-02T03:04:05Z",
            "Owner One",
            "Comment one",
            "https://dev.azure.example.invalid/org/_apis/tfvc/changesets/1001"),
        new RestCommittedChangesMetadataRow(
            1002,
            "",
            "",
            "",
            "")));

    assertEquals(2, model.getRowCount(), "row count");
    assertEquals(4, model.getColumnCount(), "column count");
    assertEquals("Changeset", model.getColumnName(0), "changeset column");
    assertEquals("Date", model.getColumnName(1), "date column");
    assertEquals("User", model.getColumnName(2), "user column");
    assertEquals("Comment", model.getColumnName(3), "comment column");
    assertEquals(Integer.valueOf(1001), model.getValueAt(0, 0), "first changeset id");
    assertEquals("2024-01-02T03:04:05Z", model.getValueAt(0, 1), "first date");
    assertEquals("Owner One", model.getValueAt(0, 2), "first owner");
    assertEquals("Comment one", model.getValueAt(0, 3), "first comment");
    assertEquals(Integer.valueOf(1002), model.getValueAt(1, 0), "second changeset id");
    assertEquals("", model.getValueAt(1, 1), "second date");
    assertEquals("", model.getValueAt(1, 2), "second owner");
    assertEquals("", model.getValueAt(1, 3), "second comment");
    assertEquals(1001, model.rowAt(0).getChangesetId(), "row accessor");

    model.setRows(null);
    assertEquals(0, model.getRowCount(), "null rows clear table");
    assertEquals(null, model.rowAt(-1), "negative row accessor");
    assertEquals(null, model.rowAt(0), "empty row accessor");
  }

  private static void assertStandaloneActionIsRegistered() throws Exception {
    assertSourceContains("src/main/resources/META-INF/plugin.xml", "TFS.RestChangesets");
    assertSourceContains(
        "src/main/resources/META-INF/plugin.xml",
        "org.jetbrains.tfsIntegration.actions.RestCommittedChangesMetadataAction");
    assertSourceContains("src/main/resources/META-INF/plugin.xml", "TFVC REST _Changesets...");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/actions/RestCommittedChangesMetadataAction.java",
        "RestCommittedChangesMetadataDialog");
    assertClassDoesNotContain(RestCommittedChangesMetadataAction.class, forbiddenTokens());
  }

  private static void assertUiPathUsesMetadataFacadeAndDetailsDialog() throws Exception {
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataDialog.java",
        "RestCommittedChangesMetadataForm");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "RestCommittedChangesMetadataService");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "RestCommittedChangesMetadataQuery");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "PluginTfvcClientFactory");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "PageRequest.first");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "fromDate(parseOptionalDate");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "toDate(parseOptionalDate");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "orderBy(\"id desc\")");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "RestChangesetDetailsDialog");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "DEFAULT_PAGE_SIZE = 100");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "refreshServers(true)");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "scheduleInitialSearch");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "searchFirstPage();");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "installLazyLoadOnScroll");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "maybeLoadNextPageOnScroll");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "addAdjustmentListener");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "getViewport().addChangeListener");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "loadingPage");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "loadNextPage();");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "scheduleLazyLoadCheck");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "executeOnPooledThread");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "loadPageInBackground");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "applyLoadedPage");
    assertSourceContains(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        "loadGeneration");
    assertClassDoesNotContain(RestCommittedChangesMetadataDialog.class, forbiddenTokens());
    assertClassDoesNotContain(RestCommittedChangesMetadataForm.class, forbiddenTokens());
    assertClassDoesNotContain(RestCommittedChangesMetadataTableModel.class, forbiddenTokens());
  }

  private static void assertUiPathAvoidsCommittedChangeContractsAndLegacySdk() throws Exception {
    String[] forbidden = forbiddenTokens();
    assertSourceDoesNotContain(
        "src/main/java/org/jetbrains/tfsIntegration/actions/RestCommittedChangesMetadataAction.java",
        forbidden);
    assertSourceDoesNotContain(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataDialog.java",
        forbidden);
    assertSourceDoesNotContain(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataForm.java",
        forbidden);
    assertSourceDoesNotContain(
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestCommittedChangesMetadataTableModel.java",
        forbidden);
  }

  private static String[] forbiddenTokens() {
    return new String[]{
        "VcsDataKeys.CHANGES",
        "VcsDataKeys.CHANGE_LISTS",
        "CommittedChangeList",
        "TFSChangeList",
        "TFSContentRevision",
        "ContentRevision",
        "com.intellij.openapi.vcs.changes.Change",
        "com/intellij/openapi/vcs/changes/Change",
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
        "TFSTeamProjectCollection",
        "Workstation",
        "downloadItem",
        "getItemContent",
        "getChangesetChanges",
        "createChangeset",
        "tf.exe"};
  }

  private static void assertClassDoesNotContain(Class<?> clazz, String[] forbidden) throws IOException {
    String path = clazz.getName().replace('.', '/') + ".class";
    String bytes = classResource(path);
    for (String token : forbidden) {
      assertNotContains(bytes, token, clazz.getName() + " bytecode");
    }
  }

  private static String classResource(String path) throws IOException {
    InputStream in = RestCommittedChangesMetadataUiTestRunner.class.getClassLoader().getResourceAsStream(path);
    if (in == null) {
      throw new AssertionError("Missing class resource " + path);
    }
    try {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      byte[] buffer = new byte[4096];
      int read;
      while ((read = in.read(buffer)) != -1) {
        out.write(buffer, 0, read);
      }
      return new String(out.toByteArray(), StandardCharsets.ISO_8859_1);
    } finally {
      in.close();
    }
  }

  private static void assertSourceContains(String path, String expected) throws IOException {
    String text = source(path);
    if (!text.contains(expected)) {
      throw new AssertionError(path + " does not contain " + expected);
    }
  }

  private static void assertSourceDoesNotContain(String path, String[] forbidden) throws IOException {
    String text = source(path);
    for (String token : forbidden) {
      assertNotContains(text, token, path);
    }
  }

  private static String source(String path) throws IOException {
    return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
  }

  private static void assertNotContains(String text, String forbidden, String label) {
    if (text != null && text.contains(forbidden)) {
      throw new AssertionError(label + " contains forbidden token " + forbidden);
    }
  }

  private static void assertEquals(Object expected, Object actual, String label) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      throw new AssertionError(label + ": expected <" + expected + "> but was <" + actual + ">");
    }
  }
}
