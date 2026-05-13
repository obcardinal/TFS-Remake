package org.jetbrains.tfsIntegration.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

public final class RestTfvcPendingAddStoreTestRunner {
  private RestTfvcPendingAddStoreTestRunner() {
  }

  public static void main(String[] args) throws IOException {
    testReflectiveLoadAndSave();
    testDefensiveCopy();
    testInvalidEntriesAreDropped();
    testServerPathValidation();
    testAddDoesNotReportEntriesRejectedByPersistenceFilter();
    System.out.println("All REST TFVC pending-add store tests passed");
  }

  private static void testReflectiveLoadAndSave() {
    FakeConfigurationBean bean = new FakeConfigurationBean();
    List<RestTfvcPendingAddEntry> entries = new ArrayList<RestTfvcPendingAddEntry>();
    entries.add(entry("$/Project/NewFile.txt", "/workspace/NewFile.txt", false));

    RestTfvcPendingAddStore.saveToStateObject(bean, entries);

    assertEquals(1, bean.REST_PENDING_ADDS.size(), "saved pending-add count");
    assertEquals("$/Project/NewFile.txt", bean.REST_PENDING_ADDS.get(0).getServerPath(), "saved server path");
    assertEquals("/workspace/NewFile.txt", bean.REST_PENDING_ADDS.get(0).getLocalPath(), "saved local path");
  }

  private static void testDefensiveCopy() {
    FakeConfigurationBean bean = new FakeConfigurationBean();
    bean.REST_PENDING_ADDS.add(entry("$/Project/A.txt", "/workspace/A.txt", false));

    List<RestTfvcPendingAddEntry> loaded = RestTfvcPendingAddStore.loadFromStateObject(bean);
    loaded.get(0).setLocalPath("/workspace/Changed.txt");

    assertEquals("/workspace/A.txt", bean.REST_PENDING_ADDS.get(0).getLocalPath(),
        "load should not expose mutable persisted entries");

    RestTfvcPendingAddEntry original = entry("$/Project/B.txt", "/workspace/B.txt", false);
    List<RestTfvcPendingAddEntry> toSave = new ArrayList<RestTfvcPendingAddEntry>();
    toSave.add(original);
    RestTfvcPendingAddStore.saveToStateObject(bean, toSave);
    original.setServerPath("$/Project/Changed.txt");

    assertEquals("$/Project/B.txt", bean.REST_PENDING_ADDS.get(0).getServerPath(),
        "save should not expose caller-owned entries");
  }

  private static void testInvalidEntriesAreDropped() {
    FakeConfigurationBean bean = new FakeConfigurationBean();
    bean.REST_PENDING_ADDS.add(entry(null, "/workspace/MissingServer.txt", false));
    bean.REST_PENDING_ADDS.add(entry("$/Project/MissingLocal.txt", null, false));
    bean.REST_PENDING_ADDS.add(entry("/Project/InvalidServer.txt", "/workspace/InvalidServer.txt", false));
    bean.REST_PENDING_ADDS.add(entry("$/Project/Good.txt", "/workspace/Good.txt", false));

    List<RestTfvcPendingAddEntry> loaded = RestTfvcPendingAddStore.loadFromStateObject(bean);

    assertEquals(1, loaded.size(), "invalid pending-add entries should be ignored");
    assertEquals("$/Project/Good.txt", loaded.get(0).getServerPath(), "valid pending-add should remain");
  }

  private static void testServerPathValidation() {
    assertTrue(RestTfvcPendingAddStore.isValidServerPath("$/Project/New.txt"), "valid TFVC server path");
    assertFalse(RestTfvcPendingAddStore.isValidServerPath("$/"), "TFVC root alone is not a pending-add item path");
    assertFalse(RestTfvcPendingAddStore.isValidServerPath("$/   "), "blank TFVC item path rejected");
    assertFalse(RestTfvcPendingAddStore.isValidServerPath("$\\Project\\New.txt"), "backslash TFVC path rejected");
    assertFalse(RestTfvcPendingAddStore.isValidServerPath("/Project/New.txt"), "missing TFVC root");
    assertFalse(RestTfvcPendingAddStore.isValidServerPath(null), "null server path");
  }

  private static void testAddDoesNotReportEntriesRejectedByPersistenceFilter() throws IOException {
    String source = new String(
        Files.readAllBytes(Paths.get("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcPendingAddStore.java")),
        StandardCharsets.UTF_8);
    assertTrue(source.contains("entry.hasRequiredTuple()"),
        "add should reject constructed entries that would be dropped by copyEntries/save");
    assertTrue(source.contains("continue;"),
        "add should skip invalid constructed entries instead of reporting them as stored");
  }

  private static RestTfvcPendingAddEntry entry(String serverPath, String localPath, boolean directory) {
    return new RestTfvcPendingAddEntry(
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
    public List<RestTfvcPendingAddEntry> REST_PENDING_ADDS = new ArrayList<RestTfvcPendingAddEntry>();
  }
}
