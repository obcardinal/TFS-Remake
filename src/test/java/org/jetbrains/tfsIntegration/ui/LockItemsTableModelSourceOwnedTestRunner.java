package org.jetbrains.tfsIntegration.ui;

import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ExtendedItem;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.LockLevel;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.locks.LockItemModel;

public final class LockItemsTableModelSourceOwnedTestRunner {
  private LockItemsTableModelSourceOwnedTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    assertLockTableUsesSourceOwnedRows();
    assertLockRowsMapLegacyPayloadOutsideTable();
    assertLockTableSelectionIsLocalOnly();
    assertSelectedPassiveLockPathAvoidsMutationMarkers();
    System.out.println("All TFS lock items table model source-owned tests passed");
  }

  private static void assertLockTableUsesSourceOwnedRows() {
    LockItemTableRow file = new LockItemTableRow(
        Boolean.FALSE,
        "$/Project/src/A.java",
        false,
        "CheckOut",
        "alice");
    LockItemsTableModel model = new LockItemsTableModel(Collections.singletonList(file));

    assertEquals(1, model.getRowCount(), "row count");
    assertEquals(4, model.getColumnCount(), "column count");
    assertEquals("", model.getColumnName(0), "selection column");
    assertEquals("Item", model.getColumnName(1), "item column");
    assertEquals("Current Lock", model.getColumnName(2), "lock column");
    assertEquals("Locked By", model.getColumnName(3), "owner column");
    assertEquals(Boolean.FALSE, model.getValueAt(0, 0), "selection value");
    assertEquals("$/Project/src/A.java", model.getValueAt(0, 1), "item path");
    assertEquals("CheckOut", model.getValueAt(0, 2), "lock value");
    assertEquals("alice", model.getValueAt(0, 3), "owner value");
    assertEquals(file, model.getRowAt(0), "source-owned row accessor");
    assertEquals(String.class, model.getColumnClass(1), "item column class");
    assertEquals(550, LockItemsTableModel.Column.values()[1].getWidth(), "item width compatibility");
  }

  private static void assertLockRowsMapLegacyPayloadOutsideTable() throws Exception {
    LockItemModel parent = lockItem("$/Project", true, LockLevel.None, null, "owner");
    LockItemModel child = lockItem("$/Project/src/A.java", false, LockLevel.Checkin, "DOMAIN\\alice", "owner");
    List<LockItemModel> payload = LockItemTableRowMapper.sortedPayload(Arrays.asList(child, parent));
    List<LockItemTableRow> rows = LockItemTableRowMapper.fromLockItems(payload);

    assertEquals(parent, payload.get(0), "parent-first payload sort");
    assertEquals("$/Project", rows.get(0).getServerPath(), "parent row path");
    assertEquals(true, rows.get(0).isFolder(), "parent row type");
    assertEquals("None", rows.get(0).getLockText(), "parent lock text");
    assertEquals("", rows.get(0).getLockOwner(), "parent owner text");
    assertEquals("$/Project/src/A.java", rows.get(1).getServerPath(), "child row path");
    assertEquals(false, rows.get(1).isFolder(), "child row type");
    assertEquals("Checkin", rows.get(1).getLockText(), "child lock text");
    assertEquals("alice", rows.get(1).getLockOwner(), "child owner text");
  }

  private static void assertLockTableSelectionIsLocalOnly() {
    LockItemTableRow row = new LockItemTableRow(Boolean.FALSE, "$/Project/A.java", false, "", "");
    LockItemsTableModel model = new LockItemsTableModel(Collections.singletonList(row));
    final int[] events = {0};
    LockItemsTableModel.Listener listener = new LockItemsTableModel.Listener() {
      @Override
      public void selectionChanged() {
        events[0]++;
      }
    };
    model.addListener(listener);

    assertEquals(true, model.isCellEditable(0, 0), "editable selected row");
    model.setValueAt(Boolean.TRUE, 0, 0);
    assertEquals(Boolean.TRUE, row.getSelectionStatus(), "row selection");
    assertEquals(1, events[0], "listener notification");
    assertEquals(1, model.getSelectedRowIndexes().size(), "selected row indexes");
    assertEquals(Integer.valueOf(0), model.getSelectedRowIndexes().get(0), "selected row index");

    model.removeListener(listener);
    model.setValueAt(Boolean.FALSE, 0, 0);
    assertEquals(1, events[0], "listener removed");

    LockItemsTableModel disabled = new LockItemsTableModel(Collections.singletonList(
        new LockItemTableRow(null, "$/Project/B.java", false, "Checkin", "bob")));
    assertEquals(false, disabled.isCellEditable(0, 0), "not editable row");
  }

  private static void assertSelectedPassiveLockPathAvoidsMutationMarkers() {
    String[] tableForbidden = {
        "ExtendedItem",
        "LockLevel",
        "WorkspaceInfo",
        "com.microsoft.schemas.teamfoundation",
        "com/microsoft/schemas/teamfoundation",
        "com.microsoft.tfs.core",
        "com/microsoft/tfs/core",
        "VersionControlServer",
        "lockOrUnlockItems",
        "LockAction",
        "TFSVcs",
        "Workstation",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "checkoutForEdit",
        "scheduleForAddition",
        "scheduleForDeletion",
        "renameAndUpdateLocalVersion",
        "checkIn",
        "merge",
        "downloadItem",
        "getItemContent",
        "tf.exe"};

    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/LockItemTableRow.java", tableForbidden);
    assertClassDoesNotContain(LockItemTableRow.class, tableForbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/LockItemsTableModel.java", tableForbidden);
    assertClassDoesNotContain(LockItemsTableModel.class, tableForbidden);
    assertClassResourceDoesNotContain("org/jetbrains/tfsIntegration/ui/LockItemsTableModel$Column.class", tableForbidden);
    assertClassResourceDoesNotContain("org/jetbrains/tfsIntegration/ui/LockItemsTableModel$Column$1.class", tableForbidden);
    assertClassResourceDoesNotContain("org/jetbrains/tfsIntegration/ui/LockItemsTableModel$Column$2.class", tableForbidden);
    assertClassResourceDoesNotContain("org/jetbrains/tfsIntegration/ui/LockItemsTableModel$Column$3.class", tableForbidden);
    assertClassResourceDoesNotContain("org/jetbrains/tfsIntegration/ui/LockItemsTableModel$Column$4.class", tableForbidden);

    String[] mapperForbidden = {
        "com.microsoft.schemas.teamfoundation",
        "com/microsoft/schemas/teamfoundation",
        "com.microsoft.tfs.core",
        "com/microsoft/tfs/core",
        "VersionControlServer",
        "lockOrUnlockItems",
        "LockAction",
        "TFSVcs",
        "Workstation",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "checkoutForEdit",
        "scheduleForAddition",
        "scheduleForDeletion",
        "renameAndUpdateLocalVersion",
        "checkIn",
        "merge",
        "downloadItem",
        "getItemContent",
        "tf.exe"};
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/LockItemTableRowMapper.java", mapperForbidden);
    assertClassDoesNotContain(LockItemTableRowMapper.class, mapperForbidden);
  }

  private static LockItemModel lockItem(String path, boolean folder, LockLevel lock, String owner, String workspaceOwner)
      throws Exception {
    ExtendedItem item = new ExtendedItem();
    item.setSitem(path);
    item.setType(folder ? ItemType.Folder : ItemType.File);
    item.setLock(lock);
    item.setLowner(owner);
    return new LockItemModel(item, workspace(workspaceOwner));
  }

  private static WorkspaceInfo workspace(String owner) throws Exception {
    ServerInfo server = new ServerInfo(new URI("https://example.invalid/tfs/DefaultCollection"), "server-guid", null);
    return new WorkspaceInfo(server, "workspace", owner, "computer", "", Calendar.getInstance(),
        false, owner, null, 0);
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
    try (InputStream input = LockItemsTableModelSourceOwnedTestRunner.class.getClassLoader().getResourceAsStream(resource);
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
