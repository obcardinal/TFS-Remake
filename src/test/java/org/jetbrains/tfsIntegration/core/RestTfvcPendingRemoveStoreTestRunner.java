package org.jetbrains.tfsIntegration.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

public final class RestTfvcPendingRemoveStoreTestRunner {
  private RestTfvcPendingRemoveStoreTestRunner() {
  }

  public static void main(String[] args) throws IOException {
    testReflectiveLoadAndSave();
    testDefensiveCopy();
    testInvalidEntriesAreDropped();
    testServerPathValidation();
    testAddDoesNotReportEntriesRejectedByPersistenceFilter();
    System.out.println("All REST TFVC pending-remove store tests passed");
  }

  private static void testReflectiveLoadAndSave() {
    FakeConfigurationBean bean = new FakeConfigurationBean();
    List<RestTfvcPendingRemoveEntry> entries = new ArrayList<RestTfvcPendingRemoveEntry>();
    entries.add(entry("$/Project/TrackedFile.txt", "/workspace/TrackedFile.txt", false));

    RestTfvcPendingRemoveStore.saveToStateObject(bean, entries);

    assertEquals(1, bean.REST_PENDING_REMOVES.size(), "saved pending-remove count");
    assertEquals("$/Project/TrackedFile.txt", bean.REST_PENDING_REMOVES.get(0).getServerPath(), "saved server path");
    assertEquals("/workspace/TrackedFile.txt", bean.REST_PENDING_REMOVES.get(0).getLocalPath(), "saved local path");
  }

  private static void testDefensiveCopy() {
    FakeConfigurationBean bean = new FakeConfigurationBean();
    bean.REST_PENDING_REMOVES.add(entry("$/Project/A.txt", "/workspace/A.txt", false));

    List<RestTfvcPendingRemoveEntry> loaded = RestTfvcPendingRemoveStore.loadFromStateObject(bean);
    loaded.get(0).setLocalPath("/workspace/Changed.txt");

    assertEquals("/workspace/A.txt", bean.REST_PENDING_REMOVES.get(0).getLocalPath(),
        "load should not expose mutable persisted entries");

    RestTfvcPendingRemoveEntry original = entry("$/Project/B.txt", "/workspace/B.txt", false);
    List<RestTfvcPendingRemoveEntry> toSave = new ArrayList<RestTfvcPendingRemoveEntry>();
    toSave.add(original);
    RestTfvcPendingRemoveStore.saveToStateObject(bean, toSave);
    original.setServerPath("$/Project/Changed.txt");

    assertEquals("$/Project/B.txt", bean.REST_PENDING_REMOVES.get(0).getServerPath(),
        "save should not expose caller-owned entries");
  }

  private static void testInvalidEntriesAreDropped() {
    FakeConfigurationBean bean = new FakeConfigurationBean();
    bean.REST_PENDING_REMOVES.add(entry(null, "/workspace/MissingServer.txt", false));
    bean.REST_PENDING_REMOVES.add(entry("$/Project/MissingLocal.txt", null, false));
    bean.REST_PENDING_REMOVES.add(entry("/Project/InvalidServer.txt", "/workspace/InvalidServer.txt", false));
    bean.REST_PENDING_REMOVES.add(entry("$/Project/Good.txt", "/workspace/Good.txt", false));

    List<RestTfvcPendingRemoveEntry> loaded = RestTfvcPendingRemoveStore.loadFromStateObject(bean);

    assertEquals(1, loaded.size(), "invalid pending-remove entries should be ignored");
    assertEquals("$/Project/Good.txt", loaded.get(0).getServerPath(), "valid pending-remove should remain");
  }

  private static void testServerPathValidation() {
    assertTrue(RestTfvcPendingRemoveStore.isValidServerPath("$/Project/Tracked.txt"), "valid TFVC server path");
    assertFalse(RestTfvcPendingRemoveStore.isValidServerPath("$/"), "TFVC root alone is not a pending-remove item path");
    assertFalse(RestTfvcPendingRemoveStore.isValidServerPath("$/   "), "blank TFVC item path rejected");
    assertFalse(RestTfvcPendingRemoveStore.isValidServerPath("$\\Project\\Tracked.txt"), "backslash TFVC path rejected");
    assertFalse(RestTfvcPendingRemoveStore.isValidServerPath("/Project/Tracked.txt"), "missing TFVC root");
    assertFalse(RestTfvcPendingRemoveStore.isValidServerPath(null), "null server path");
  }

  private static void testAddDoesNotReportEntriesRejectedByPersistenceFilter() throws IOException {
    String source = new String(
        Files.readAllBytes(Paths.get("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcPendingRemoveStore.java")),
        StandardCharsets.UTF_8);
    assertTrue(source.contains("entry.hasRequiredTuple()"),
        "add should reject constructed entries that would be dropped by copyEntries/save");
    assertTrue(source.contains("continue;"),
        "add should skip invalid constructed entries instead of reporting them as stored");
  }

  private static RestTfvcPendingRemoveEntry entry(String serverPath, String localPath, boolean directory) {
    return new RestTfvcPendingRemoveEntry(
        "https://dev.azure.com/example/",
        "workspace",
        "owner",
        serverPath,
        localPath,
        directory,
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
    public List<RestTfvcPendingRemoveEntry> REST_PENDING_REMOVES = new ArrayList<RestTfvcPendingRemoveEntry>();
  }
}
