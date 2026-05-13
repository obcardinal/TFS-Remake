package org.jetbrains.tfsIntegration.ui;

import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.BranchRelative;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Item;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

public final class PassiveBranchOrGetOperationModelSourceOwnedTestRunner {
  private PassiveBranchOrGetOperationModelSourceOwnedTestRunner() {
  }

  public static void main(String[] args) {
    assertBranchRelationshipRowsAreSourceOwned();
    assertLegacyBranchPayloadsAreMappedOutsideDisplayRows();
    assertSelectedPassiveBranchPathAvoidsExecutionMarkers();
    System.out.println("All TFS passive branch relationship display model tests passed");
  }

  private static void assertBranchRelationshipRowsAreSourceOwned() {
    BranchRelationshipTableRow row = new BranchRelationshipTableRow("$/Project/Main");
    assertEquals("$/Project/Main", row.getTargetPath(), "target path");
    assertEquals("$/Project/Main", row.toString(), "target path text");

    BranchRelationshipTableRow nullRow = new BranchRelationshipTableRow(null);
    assertEquals("", nullRow.getTargetPath(), "null target path");
  }

  private static void assertLegacyBranchPayloadsAreMappedOutsideDisplayRows() {
    BranchRelative subject = relative(true, 10, 20, item("$/Project/Feature", Integer.MIN_VALUE));
    BranchRelative target = relative(false, 30, 10, item("$/Project/Main", Integer.MIN_VALUE));
    BranchRelative deleted = relative(false, 20, 40, item("$/Project/Deleted", 123));
    BranchRelative unrelated = relative(false, 50, 60, item("$/Project/Other", Integer.MIN_VALUE));

    List<Item> payload = BranchRelationshipTableRowMapper.selectMergeTargetPayloads(
        Arrays.asList(unrelated, deleted, target, subject));
    assertEquals(1, payload.size(), "target payload count");
    assertEquals(target.getBranchToItem(), payload.get(0), "target payload identity");

    List<BranchRelationshipTableRow> rows = BranchRelationshipTableRowMapper.fromLegacyTargetItems(payload);
    assertEquals(1, rows.size(), "display row count");
    assertEquals("$/Project/Main", rows.get(0).getTargetPath(), "display target path");
  }

  private static void assertSelectedPassiveBranchPathAvoidsExecutionMarkers() {
    String[] rowForbidden = {
        "BranchRelative",
        "BranchObject",
        "Item",
        "MergeCandidate",
        "com.microsoft.schemas.teamfoundation",
        "com/microsoft/schemas/teamfoundation",
        "com.microsoft.tfs.core",
        "com/microsoft/tfs/core",
        "VersionControlServer",
        "queryBranches",
        "queryMergeCandidates",
        "createBranch",
        "merge(",
        "ApplyGetOperations",
        "ApplyProgress",
        "GetOperation",
        "Failure",
        "WorkspaceInfo",
        "Workstation",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "downloadItem",
        "getItemContent",
        "tf.exe"};

    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/BranchRelationshipTableRow.java", rowForbidden);
    assertClassDoesNotContain(BranchRelationshipTableRow.class, rowForbidden);

    String[] mapperForbidden = {
        "BranchAction",
        "MergeBranchAction",
        "VersionControlServer",
        "queryBranches",
        "queryMergeCandidates",
        "createBranch",
        "merge(",
        "ApplyGetOperations",
        "ApplyProgress",
        "GetOperation",
        "Failure",
        "WorkspaceInfo",
        "Workstation",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "downloadItem",
        "getItemContent",
        "tf.exe"};
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/BranchRelationshipTableRowMapper.java", mapperForbidden);
    assertClassDoesNotContain(BranchRelationshipTableRowMapper.class, mapperForbidden);

    String formSource = source("src/main/java/org/jetbrains/tfsIntegration/ui/MergeBranchForm.java");
    assertContains(formSource, "List<Item> myTargetBranchPayloads", "payload kept outside combo rows");
    assertContains(formSource, "BranchRelationshipTableRowMapper.selectMergeTargetPayloads", "target payload boundary mapper");
    assertContains(formSource, "BranchRelationshipTableRowMapper.fromLegacyTargetItems", "source-owned branch display rows");
    assertContains(formSource, "myTargetBranchPayloads.get(selectedIndex)", "selected display row maps back to payload");

    String applySource = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/operations/ApplyGetOperations.java");
    assertContains(applySource, "FileUtil.delete", "get-operation execution remains deferred");
    assertContains(applySource, "downloadFile", "get-operation download/file-write path remains deferred");
  }

  private static BranchRelative relative(boolean requested, int fromId, int toId, Item target) {
    BranchRelative relative = new BranchRelative();
    relative.setReqstd(requested);
    relative.setRelfromid(fromId);
    relative.setReltoid(toId);
    relative.setBranchToItem(target);
    return relative;
  }

  private static Item item(String path, int deletionId) {
    Item item = new Item();
    item.setItem(path);
    item.setDid(deletionId);
    return item;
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
    try (InputStream input = PassiveBranchOrGetOperationModelSourceOwnedTestRunner.class.getClassLoader().getResourceAsStream(resource);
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

  private static void assertNotContains(String text, String forbidden, String label) {
    if (text != null && text.contains(forbidden)) {
      throw new AssertionError(label + " contains forbidden token: " + forbidden);
    }
  }

  private static void assertEquals(Object expected, Object actual, String label) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      throw new AssertionError(label + " expected <" + expected + "> but was <" + actual + ">");
    }
  }
}
