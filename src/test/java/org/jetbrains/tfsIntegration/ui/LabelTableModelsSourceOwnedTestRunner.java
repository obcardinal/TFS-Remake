package org.jetbrains.tfsIntegration.ui;

import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Item;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.VersionControlLabel;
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
import org.jetbrains.tfsIntegration.core.tfs.labels.ItemAndVersion;
import org.jetbrains.tfsIntegration.core.tfs.version.ChangesetVersionSpec;

public final class LabelTableModelsSourceOwnedTestRunner {
  private LabelTableModelsSourceOwnedTestRunner() {
  }

  public static void main(String[] args) {
    assertLabelsTableUsesSourceOwnedRows();
    assertLabelItemsTableUsesSourceOwnedRows();
    assertLegacyRowsAreMappedOutsideTables();
    assertPassiveModelsAvoidLegacySdkMarkers();
    System.out.println("All TFS label table model source-owned tests passed");
  }

  private static void assertLabelsTableUsesSourceOwnedRows() {
    LabelsTableModel model = new LabelsTableModel();
    model.setLabels(null);
    assertEquals(0, model.getRowCount(), "null labels");

    model.setLabels(Collections.<TfvcLabelUiModel>emptyList());
    assertEquals(0, model.getRowCount(), "empty labels");

    TfvcLabelUiModel label = new TfvcLabelUiModel(
        "12",
        "Nightly",
        "$/Project",
        "alice",
        "safe comment",
        "2024-01-02T03:04:05Z",
        "https://example.invalid/_apis/tfvc/labels/12");
    model.setLabels(Collections.singletonList(label));

    assertEquals(1, model.getRowCount(), "label row count");
    assertEquals(3, model.getColumnCount(), "label column count");
    assertEquals("Name", model.getColumnName(0), "label name column");
    assertEquals("Scope", model.getColumnName(1), "label scope column");
    assertEquals("Owner", model.getColumnName(2), "label owner column");
    assertEquals("Nightly", model.getValueAt(0, 0), "label name");
    assertEquals("$/Project", model.getValueAt(0, 1), "label scope");
    assertEquals("alice", model.getValueAt(0, 2), "label owner");
    assertEquals(label, model.getLabels().get(0), "stored source-owned label row");
    assertEquals(label, model.getLabelAt(0), "label accessor");
    assertEquals("Nightly@$/Project", model.getLabelVersionSpecStringAt(0), "label version spec");
  }

  private static void assertLabelItemsTableUsesSourceOwnedRows() {
    LabelItemsTableModel model = new LabelItemsTableModel();
    assertEquals(0, model.getRowCount(), "initial label item rows");
    assertThrowsIllegalArgument(new Runnable() {
      @Override
      public void run() {
        model.setContent(null);
      }
    }, "null label item content");

    RestLabelItemUiModel file = new RestLabelItemUiModel("$/Project/A.java", "File", "99", "307899", "128");
    model.setContent(Collections.singletonList(file));

    assertEquals(1, model.getRowCount(), "label item row count");
    assertEquals(2, model.getColumnCount(), "label item column count");
    assertEquals("Item", model.getColumnName(0), "label item path column");
    assertEquals("Version", model.getColumnName(1), "label item version column");
    assertEquals("$/Project/A.java", model.getValueAt(0, 0), "label item path");
    assertEquals("307899", model.getValueAt(0, 1), "label item version");
    assertEquals(file, model.getItemAt(0), "stored source-owned item row");
    assertEquals("File", model.getItemAt(0).getItemType(), "label item type");
    assertEquals("99", model.getItemAt(0).getItemId(), "label item id");
    assertEquals("128", model.getItemAt(0).getSize(), "label item size");
    assertEquals(300, LabelItemsTableModel.Column.values()[0].getWidth(), "label item width compatibility");
  }

  private static void assertLegacyRowsAreMappedOutsideTables() {
    VersionControlLabel legacyLabel = new VersionControlLabel();
    legacyLabel.setLid(44);
    legacyLabel.setName("Release");
    legacyLabel.setScope("$/Project");
    legacyLabel.setOwner("DOMAIN\\bob");
    legacyLabel.setOwnerdisp("Bob Smith");
    legacyLabel.setComment("legacy label comment");
    legacyLabel.setDate(calendar());

    List<TfvcLabelUiModel> labels = LabelsTableRowMapper.fromLegacyLabels(Collections.singletonList(legacyLabel));
    assertEquals(1, labels.size(), "mapped label count");
    assertEquals("44", labels.get(0).getId(), "mapped label id");
    assertEquals("Release", labels.get(0).getName(), "mapped label name");
    assertEquals("$/Project", labels.get(0).getScope(), "mapped label scope");
    assertEquals("Bob Smith", labels.get(0).getOwner(), "mapped label owner");
    assertEquals("legacy label comment", labels.get(0).getDescription(), "mapped label comment");
    if (labels.get(0).getModifiedDate().trim().isEmpty()) {
      throw new AssertionError("mapped label date should be visible");
    }

    Item item = new Item();
    item.setItem("$/Project/src/A.java");
    item.setType(ItemType.File);
    item.setItemid(9988);
    item.setLen(2048L);
    ItemAndVersion itemAndVersion = new ItemAndVersion(item, new ChangesetVersionSpec(307899));

    List<RestLabelItemUiModel> items = LabelItemsTableRowMapper.fromLegacyItems(Collections.singletonList(itemAndVersion));
    assertEquals(1, items.size(), "mapped item count");
    assertEquals("$/Project/src/A.java", items.get(0).getPath(), "mapped item path");
    assertEquals("File", items.get(0).getItemType(), "mapped item type");
    assertEquals("9988", items.get(0).getItemId(), "mapped item id");
    assertEquals("307899", items.get(0).getVersion(), "mapped item version");
    assertEquals("2048", items.get(0).getSize(), "mapped item size");
  }

  private static void assertPassiveModelsAvoidLegacySdkMarkers() {
    String[] tableForbidden = {
        "VersionControlLabel",
        "com.microsoft.schemas.teamfoundation",
        "com/microsoft/schemas/teamfoundation",
        "com.microsoft.tfs.core",
        "com/microsoft/tfs/core",
        "VersionControlServer",
        "queryLabels",
        "labelItem",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "TFSTeamProjectCollection",
        "Workstation",
        "LabelAction",
        "ApplyLabel",
        "downloadItem",
        "getItemContent",
        "tf.exe"};

    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/LabelsTableModel.java", tableForbidden);
    assertClassDoesNotContain(LabelsTableModel.class, tableForbidden);
    assertClassResourceDoesNotContain("org/jetbrains/tfsIntegration/ui/LabelsTableModel$Column.class", tableForbidden);
    assertClassResourceDoesNotContain("org/jetbrains/tfsIntegration/ui/LabelsTableModel$Column$1.class", tableForbidden);
    assertClassResourceDoesNotContain("org/jetbrains/tfsIntegration/ui/LabelsTableModel$Column$2.class", tableForbidden);
    assertClassResourceDoesNotContain("org/jetbrains/tfsIntegration/ui/LabelsTableModel$Column$3.class", tableForbidden);

    String[] itemTableForbidden = concat(tableForbidden, new String[] {
        "ItemAndVersion",
        "VersionSpecBase",
        "CreateLabel",
        "EditLabel",
        "DeleteLabel"});
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/LabelItemsTableModel.java", itemTableForbidden);
    assertClassDoesNotContain(LabelItemsTableModel.class, itemTableForbidden);
    assertClassResourceDoesNotContain("org/jetbrains/tfsIntegration/ui/LabelItemsTableModel$Column.class", itemTableForbidden);
    assertClassResourceDoesNotContain("org/jetbrains/tfsIntegration/ui/LabelItemsTableModel$Column$1.class", itemTableForbidden);
    assertClassResourceDoesNotContain("org/jetbrains/tfsIntegration/ui/LabelItemsTableModel$Column$2.class", itemTableForbidden);

    String[] mapperForbidden = {
        "com.microsoft.schemas.teamfoundation",
        "com/microsoft/schemas/teamfoundation",
        "com.microsoft.tfs.core",
        "com/microsoft/tfs/core",
        "VersionControlServer",
        "queryLabels",
        "labelItem",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "TFSTeamProjectCollection",
        "Workstation",
        "downloadItem",
        "getItemContent",
        "tf.exe"};
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/LabelsTableRowMapper.java", mapperForbidden);
    assertClassDoesNotContain(LabelsTableRowMapper.class, mapperForbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/LabelItemsTableRowMapper.java", mapperForbidden);
    assertClassDoesNotContain(LabelItemsTableRowMapper.class, mapperForbidden);
  }

  private static Calendar calendar() {
    Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
    calendar.clear();
    calendar.set(2024, Calendar.JANUARY, 2, 3, 4, 5);
    return calendar;
  }

  private static void assertThrowsIllegalArgument(Runnable runnable, String label) {
    try {
      runnable.run();
      throw new AssertionError(label + " expected IllegalArgumentException");
    } catch (IllegalArgumentException expected) {
      // expected
    }
  }

  private static String[] concat(String[] first, String[] second) {
    String[] result = Arrays.copyOf(first, first.length + second.length);
    System.arraycopy(second, 0, result, first.length, second.length);
    return result;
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
    try (InputStream input = LabelTableModelsSourceOwnedTestRunner.class.getClassLoader().getResourceAsStream(resource);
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
