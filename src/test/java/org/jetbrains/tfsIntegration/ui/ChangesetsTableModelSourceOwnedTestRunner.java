package org.jetbrains.tfsIntegration.ui;

import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Changeset;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

public final class ChangesetsTableModelSourceOwnedTestRunner {
  private ChangesetsTableModelSourceOwnedTestRunner() {
  }

  public static void main(String[] args) {
    assertSourceOwnedRowsBackTableModel();
    assertLegacyRowsAreMappedOutsideTableModel();
    assertSelectedPassiveModelAvoidsLegacySdkMarkers();
    System.out.println("All TFS changesets table model source-owned tests passed");
  }

  private static void assertSourceOwnedRowsBackTableModel() {
    ChangesetsTableModel model = new ChangesetsTableModel();
    model.setChangesets(null);
    assertEquals(0, model.getRowCount(), "null rows");

    model.setChangesets(Collections.<TfvcChangesetUiModel>emptyList());
    assertEquals(0, model.getRowCount(), "empty rows");

    TfvcChangesetUiModel row = new TfvcChangesetUiModel(
        42,
        "2024-01-02T03:04:05Z",
        "alice",
        "safe comment");
    model.setChangesets(Collections.singletonList(row));

    assertEquals(1, model.getRowCount(), "row count");
    assertEquals(4, model.getColumnCount(), "column count");
    assertEquals("Changeset", model.getColumnName(0), "changeset column");
    assertEquals("Date", model.getColumnName(1), "date column");
    assertEquals("User", model.getColumnName(2), "user column");
    assertEquals("Comment", model.getColumnName(3), "comment column");
    assertEquals("42", model.getValueAt(0, 0), "changeset value");
    assertEquals("2024-01-02T03:04:05Z", model.getValueAt(0, 1), "date value");
    assertEquals("alice", model.getValueAt(0, 2), "user value");
    assertEquals("safe comment", model.getValueAt(0, 3), "comment value");
    assertEquals(42, model.getChangesetIdAt(0), "selected id");
    assertEquals(row, model.getChangesets().get(0), "stored source-owned row");
    assertEquals(60, ChangesetsTableModel.Column.values()[0].getWidth(), "column width compatibility");
  }

  private static void assertLegacyRowsAreMappedOutsideTableModel() {
    Changeset legacy = new Changeset();
    legacy.setCset(307899);
    legacy.setDate(calendar());
    legacy.setOwner("DOMAIN\\bob");
    legacy.setComment("legacy metadata only");

    List<TfvcChangesetUiModel> mapped = ChangesetsTableRowMapper.fromLegacyChangesets(Collections.singletonList(legacy));
    assertEquals(1, mapped.size(), "mapped count");
    assertEquals(307899, mapped.get(0).getChangesetId(), "mapped id");
    assertEquals("bob", mapped.get(0).getAuthor(), "mapped owner");
    assertEquals("legacy metadata only", mapped.get(0).getComment(), "mapped comment");
    if (mapped.get(0).getDate().trim().isEmpty()) {
      throw new AssertionError("mapped date should be visible");
    }

    ChangesetsTableModel model = new ChangesetsTableModel();
    model.setChangesets(mapped);
    assertEquals("307899", model.getValueAt(0, 0), "mapped table id");
  }

  private static void assertSelectedPassiveModelAvoidsLegacySdkMarkers() {
    String[] forbidden = {
        "com.microsoft.schemas.teamfoundation",
        "com/microsoft/schemas/teamfoundation",
        "_2005._06.versioncontrol.clientservices._03.Changeset",
        "_2005/_06/versioncontrol/clientservices/_03/Changeset",
        "com.microsoft.tfs.core",
        "com/microsoft/tfs/core",
        "VersionControlServer",
        "queryHistory",
        "WorkspaceInfo",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "TFSTeamProjectCollection",
        "Workstation",
        "ItemSpec",
        "RecursionType",
        "LatestVersionSpec",
        "DateVersionSpec",
        "getCset",
        "getOwner",
        "downloadItem",
        "getItemContent",
        "tf.exe"};

    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/ChangesetsTableModel.java", forbidden);
    assertClassDoesNotContain(ChangesetsTableModel.class, forbidden);
    assertClassResourceDoesNotContain("org/jetbrains/tfsIntegration/ui/ChangesetsTableModel$Column.class", forbidden);
    assertClassResourceDoesNotContain("org/jetbrains/tfsIntegration/ui/ChangesetsTableModel$Column$1.class", forbidden);
    assertClassResourceDoesNotContain("org/jetbrains/tfsIntegration/ui/ChangesetsTableModel$Column$2.class", forbidden);
    assertClassResourceDoesNotContain("org/jetbrains/tfsIntegration/ui/ChangesetsTableModel$Column$3.class", forbidden);
    assertClassResourceDoesNotContain("org/jetbrains/tfsIntegration/ui/ChangesetsTableModel$Column$4.class", forbidden);

    String[] mapperForbidden = {
        "com.microsoft.schemas.teamfoundation",
        "com/microsoft/schemas/teamfoundation",
        "_2005._06.versioncontrol.clientservices._03.Changeset",
        "_2005/_06/versioncontrol/clientservices/_03/Changeset",
        "com.microsoft.tfs.core",
        "com/microsoft/tfs/core",
        "VersionControlServer",
        "queryHistory",
        "WorkspaceInfo",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "Workstation",
        "downloadItem",
        "getItemContent",
        "tf.exe"};
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/ChangesetsTableRowMapper.java", mapperForbidden);
    assertClassDoesNotContain(ChangesetsTableRowMapper.class, mapperForbidden);
  }

  private static Calendar calendar() {
    Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
    calendar.clear();
    calendar.set(2024, Calendar.JANUARY, 2, 3, 4, 5);
    return calendar;
  }

  private static String source(String path) {
    try {
      return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new AssertionError("failed to read source file " + path, e);
    }
  }

  private static void assertSourceDoesNotContain(String path, String... forbidden) {
    String text = source(path);
    for (String token : forbidden) {
      assertNotContains(text, token, path);
    }
  }

  private static void assertClassDoesNotContain(Class<?> type, String... forbidden) {
    String resource = type.getName().replace('.', '/') + ".class";
    assertClassResourceDoesNotContain(resource, forbidden);
  }

  private static void assertClassResourceDoesNotContain(String resource, String... forbidden) {
    String text = classResource(resource);
    for (String token : forbidden) {
      assertNotContains(text, token, resource);
    }
  }

  private static String classResource(String resource) {
    try (InputStream input = ChangesetsTableModelSourceOwnedTestRunner.class.getClassLoader().getResourceAsStream(resource);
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

  private static void assertNotContains(String text, String forbidden, String label) {
    if (text != null && text.contains(forbidden)) {
      throw new AssertionError(label + " contains forbidden token: " + forbidden);
    }
  }
}
