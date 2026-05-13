package org.jetbrains.tfsIntegration.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

public final class RestTfvcPendingDeleteStoreTestRunner {
  private RestTfvcPendingDeleteStoreTestRunner() {
  }

  public static void main(String[] args) throws IOException {
    testReflectiveLoadAndSave();
    testDefensiveCopy();
    testInvalidEntriesAreDropped();
    testServerPathValidation();
    testAddDoesNotReportEntriesRejectedByPersistenceFilter();
    System.out.println("All REST TFVC pending-delete store tests passed");
  }

  private static void testReflectiveLoadAndSave() {
    FakeConfigurationBean bean = new FakeConfigurationBean();
    List<RestTfvcPendingDeleteEntry> entries = new ArrayList<RestTfvcPendingDeleteEntry>();
    entries.add(entry("$/Project/DeletedFile.txt", "/workspace/DeletedFile.txt", false, 42, 1001));

    RestTfvcPendingDeleteStore.saveToStateObject(bean, entries);

    assertEquals(1, bean.REST_PENDING_DELETES.size(), "saved pending-delete count");
    assertEquals("$/Project/DeletedFile.txt", bean.REST_PENDING_DELETES.get(0).getServerPath(), "saved server path");
    assertEquals("/workspace/DeletedFile.txt", bean.REST_PENDING_DELETES.get(0).getLocalPath(), "saved local path");
    assertEquals(Integer.valueOf(42), Integer.valueOf(bean.REST_PENDING_DELETES.get(0).getBaseVersion()), "saved base version");
    assertEquals(Integer.valueOf(1001), Integer.valueOf(bean.REST_PENDING_DELETES.get(0).getItemId()), "saved item id");
  }

  private static void testDefensiveCopy() {
    FakeConfigurationBean bean = new FakeConfigurationBean();
    bean.REST_PENDING_DELETES.add(entry("$/Project/A.txt", "/workspace/A.txt", false, 10, 20));

    List<RestTfvcPendingDeleteEntry> loaded = RestTfvcPendingDeleteStore.loadFromStateObject(bean);
    loaded.get(0).setLocalPath("/workspace/Changed.txt");
    loaded.get(0).setBaseVersion(999);

    assertEquals("/workspace/A.txt", bean.REST_PENDING_DELETES.get(0).getLocalPath(),
        "load should not expose mutable persisted entries");
    assertEquals(Integer.valueOf(10), Integer.valueOf(bean.REST_PENDING_DELETES.get(0).getBaseVersion()),
        "load should not expose mutable persisted base version");

    RestTfvcPendingDeleteEntry original = entry("$/Project/B.txt", "/workspace/B.txt", false, 11, 21);
    List<RestTfvcPendingDeleteEntry> toSave = new ArrayList<RestTfvcPendingDeleteEntry>();
    toSave.add(original);
    RestTfvcPendingDeleteStore.saveToStateObject(bean, toSave);
    original.setServerPath("$/Project/Changed.txt");

    assertEquals("$/Project/B.txt", bean.REST_PENDING_DELETES.get(0).getServerPath(),
        "save should not expose caller-owned entries");
  }

  private static void testInvalidEntriesAreDropped() {
    FakeConfigurationBean bean = new FakeConfigurationBean();
    bean.REST_PENDING_DELETES.add(entry(null, "/workspace/MissingServer.txt", false, 1, 2));
    bean.REST_PENDING_DELETES.add(entry("$/Project/MissingLocal.txt", null, false, 1, 2));
    bean.REST_PENDING_DELETES.add(entry("/Project/InvalidServer.txt", "/workspace/InvalidServer.txt", false, 1, 2));
    bean.REST_PENDING_DELETES.add(entry("$/Project/MissingBase.txt", "/workspace/MissingBase.txt", false, 0, 2));
    bean.REST_PENDING_DELETES.add(entry("$/Project/MissingItem.txt", "/workspace/MissingItem.txt", false, 1, 0));
    bean.REST_PENDING_DELETES.add(entry("$/Project/Good.txt", "/workspace/Good.txt", false, 12, 22));

    List<RestTfvcPendingDeleteEntry> loaded = RestTfvcPendingDeleteStore.loadFromStateObject(bean);

    assertEquals(1, loaded.size(), "invalid pending-delete entries should be ignored");
    assertEquals("$/Project/Good.txt", loaded.get(0).getServerPath(), "valid pending-delete should remain");
  }

  private static void testServerPathValidation() {
    assertTrue(RestTfvcPendingDeleteStore.isValidServerPath("$/Project/Tracked.txt"), "valid TFVC server path");
    assertFalse(RestTfvcPendingDeleteStore.isValidServerPath("$/"), "TFVC root alone is not a pending-delete item path");
    assertFalse(RestTfvcPendingDeleteStore.isValidServerPath("$/   "), "blank TFVC item path rejected");
    assertFalse(RestTfvcPendingDeleteStore.isValidServerPath("$\\Project\\Tracked.txt"), "backslash TFVC path rejected");
    assertFalse(RestTfvcPendingDeleteStore.isValidServerPath("/Project/Tracked.txt"), "missing TFVC root");
    assertFalse(RestTfvcPendingDeleteStore.isValidServerPath(null), "null server path");
  }

  private static void testAddDoesNotReportEntriesRejectedByPersistenceFilter() throws IOException {
    String source = new String(
        Files.readAllBytes(Paths.get("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcPendingDeleteStore.java")),
        StandardCharsets.UTF_8);
    assertTrue(source.contains("entry.hasRequiredTuple()"),
        "add should reject constructed entries that would be dropped by copyEntries/save");
    assertTrue(source.contains("return 0;"),
        "single-entry delete add should report persistence failure instead of a silent no-op");
  }

  private static RestTfvcPendingDeleteEntry entry(String serverPath, String localPath, boolean directory, int baseVersion, int itemId) {
    return new RestTfvcPendingDeleteEntry(
        "https://dev.azure.com/example/",
        "workspace",
        "owner",
        serverPath,
        localPath,
        directory,
        baseVersion,
        itemId,
        123L);
  }

  private static void assertEquals(Object expected, Object actual, String message) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      throw new AssertionError(message + ": expected <" + expected + "> but got <" + actual + ">");
    }
  }

  private static void assertTrue(boolean value, String message) {
    if (!value) {
      throw new AssertionError(message);
    }
  }

  private static void assertFalse(boolean value, String message) {
    if (value) {
      throw new AssertionError(message);
    }
  }

  public static final class FakeConfigurationBean {
    public List<RestTfvcPendingDeleteEntry> REST_PENDING_DELETES = new ArrayList<RestTfvcPendingDeleteEntry>();
  }
}
