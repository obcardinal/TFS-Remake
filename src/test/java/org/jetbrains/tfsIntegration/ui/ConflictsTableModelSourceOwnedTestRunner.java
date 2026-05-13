package org.jetbrains.tfsIntegration.ui;

import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Conflict;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ConflictType;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class ConflictsTableModelSourceOwnedTestRunner {
  private ConflictsTableModelSourceOwnedTestRunner() {
  }

  public static void main(String[] args) {
    assertConflictTableUsesSourceOwnedRows();
    assertLegacyRowsAreMappedOutsideTableModel();
    assertPassiveConflictPathAvoidsResolutionMarkers();
    System.out.println("All TFS conflicts table model source-owned tests passed");
  }

  private static void assertConflictTableUsesSourceOwnedRows() {
    ConflictsTableModel model = new ConflictsTableModel();
    model.setRows(null);
    assertEquals(0, model.getRowCount(), "null rows");

    model.setRows(Collections.<ConflictTableRow>emptyList());
    assertEquals(0, model.getRowCount(), "empty rows");

    ConflictTableRow row = new ConflictTableRow("src/A.java");
    model.setRows(Collections.singletonList(row));

    assertEquals(1, model.getRowCount(), "row count");
    assertEquals(1, model.getColumnCount(), "column count");
    assertEquals("Name", model.getColumnName(0), "name column");
    assertEquals("src/A.java", model.getValueAt(0, 0), "name value");
    assertEquals(row, model.getRowAt(0), "source-owned row accessor");
    assertEquals(row, model.getRows().get(0), "stored source-owned row");
  }

  private static void assertLegacyRowsAreMappedOutsideTableModel() {
    Conflict merge = conflict(ConflictType.Merge, "$/Project/src/MergeSource.java", "$/Project/src/MergeTarget.java");
    Conflict get = conflict(ConflictType.Get, "$/Project/src/SourceWins.java", "$/Project/src/TargetFallback.java");
    Conflict fallback = conflict(ConflictType.Checkin, null, "$/Project/src/TargetOnly.java");

    List<Conflict> payload = ConflictsTableRowMapper.sortedPayload(Arrays.asList(fallback, merge, get));
    List<ConflictTableRow> rows = ConflictsTableRowMapper.fromLegacyConflicts(payload);

    assertEquals(merge, payload.get(0), "payload identity sort first");
    assertEquals(get, payload.get(1), "payload identity sort second");
    assertEquals(fallback, payload.get(2), "payload identity sort third");
    assertEquals("$/Project/src/MergeTarget.java", rows.get(0).getName(), "merge target display path");
    assertEquals("$/Project/src/SourceWins.java", rows.get(1).getName(), "source display path");
    assertEquals("$/Project/src/TargetOnly.java", rows.get(2).getName(), "target fallback display path");

    ConflictsTableModel model = new ConflictsTableModel();
    model.setRows(rows);
    assertEquals("$/Project/src/MergeTarget.java", model.getValueAt(0, 0), "mapped table value");
  }

  private static void assertPassiveConflictPathAvoidsResolutionMarkers() {
    String[] tableForbidden = {
        "com.microsoft.schemas.teamfoundation",
        "com/microsoft/schemas/teamfoundation",
        "_2005._06.versioncontrol.clientservices._03.Conflict",
        "_2005/_06/versioncontrol/clientservices/_03/Conflict",
        "ConflictType",
        "Resolution",
        "ResolveResponse",
        "VersionControlServer",
        "ResolveConflictParams",
        "resolveConflict",
        "ResolveConflictHelper",
        "ConflictsEnvironment",
        "TFSContentRevision",
        "ApplyGetOperations",
        "WorkspaceInfo",
        "Workstation",
        "TFSVcs",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "downloadItem",
        "getItemContent",
        "tf.exe"};

    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/ConflictTableRow.java", tableForbidden);
    assertClassDoesNotContain(ConflictTableRow.class, tableForbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/ConflictsTableModel.java", tableForbidden);
    assertClassDoesNotContain(ConflictsTableModel.class, tableForbidden);
    assertClassResourceDoesNotContain("org/jetbrains/tfsIntegration/ui/ConflictsTableModel$Column.class", tableForbidden);
    assertClassResourceDoesNotContain("org/jetbrains/tfsIntegration/ui/ConflictsTableModel$Column$1.class", tableForbidden);

    String[] mapperForbidden = {
        "Resolution",
        "ResolveResponse",
        "VersionControlServer",
        "ResolveConflictParams",
        "resolveConflict",
        "ResolveConflictHelper",
        "ConflictsEnvironment",
        "TFSContentRevision",
        "ApplyGetOperations",
        "WorkspaceInfo",
        "Workstation",
        "TFSVcs",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "downloadItem",
        "getItemContent",
        "tf.exe"};
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/ConflictsTableRowMapper.java", mapperForbidden);
    assertClassDoesNotContain(ConflictsTableRowMapper.class, mapperForbidden);
  }

  private static Conflict conflict(ConflictType type, String source, String target) {
    Conflict conflict = new Conflict();
    conflict.setCtype(type);
    conflict.setSrclitem(source);
    conflict.setTgtlitem(target);
    return conflict;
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
    assertClassResourceDoesNotContain(type.getName().replace('.', '/') + ".class", forbidden);
  }

  private static void assertClassResourceDoesNotContain(String resource, String... forbidden) {
    String text = classResource(resource);
    for (String token : forbidden) {
      assertNotContains(text, token, resource);
    }
  }

  private static String classResource(String resource) {
    try (InputStream input = ConflictsTableModelSourceOwnedTestRunner.class.getClassLoader().getResourceAsStream(resource);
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
