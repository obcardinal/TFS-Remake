package org.jetbrains.tfsIntegration.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class TFSCommittedChangesProviderPerformanceTestRunner {
  private TFSCommittedChangesProviderPerformanceTestRunner() {
  }

  public static void main(String[] args) {
    String property = TFSCommittedChangesProvider.REPOSITORY_QUERY_LIMIT_PROPERTY;
    String previous = System.getProperty(property);
    try {
      System.clearProperty(property);
      assertEquals(5, new TFSCommittedChangesProvider((TFSVcs)null, null).getFormatVersion(),
          "Repository committed-changes cache format should invalidate stale pre-optimization, empty-detail, and stale persisted rows");
      assertRepositoryRefreshHasShutdownGuard();
      assertFalse(new TFSCommittedChangesProvider((TFSVcs)null, null).supportsIncomingChanges(),
          "standard IntelliJ Incoming support should be disabled");
      assertEquals(25, TFSCommittedChangesProvider.effectiveCommittedHistoryMaxCount(25),
          "small explicit Repository limit should be preserved");
      assertEquals(TFSCommittedChangesProvider.DEFAULT_REPOSITORY_QUERY_LIMIT,
          TFSCommittedChangesProvider.effectiveCommittedHistoryMaxCount(500),
          "IDEA default Repository cache request should be capped");
      assertEquals(TFSCommittedChangesProvider.DEFAULT_REPOSITORY_QUERY_LIMIT,
          TFSCommittedChangesProvider.effectiveCommittedHistoryMaxCount(0),
          "unbounded Repository refresh should use bounded recent-history default");

      System.setProperty(property, "250");
      assertEquals(250, TFSCommittedChangesProvider.effectiveCommittedHistoryMaxCount(500),
          "configured Repository cap should be honored");

      System.setProperty(property, "999999");
      assertEquals(TFSCommittedChangesProvider.MAX_REPOSITORY_QUERY_LIMIT,
          TFSCommittedChangesProvider.effectiveCommittedHistoryMaxCount(999999),
          "configured Repository cap should stay bounded");

      System.setProperty(property, "0");
      assertEquals(TFSCommittedChangesProvider.DEFAULT_REPOSITORY_QUERY_LIMIT,
          TFSCommittedChangesProvider.effectiveCommittedHistoryMaxCount(500),
          "non-positive configured Repository cap should fall back to default");

      System.setProperty(property, "not-a-number");
      assertEquals(TFSCommittedChangesProvider.DEFAULT_REPOSITORY_QUERY_LIMIT,
          TFSCommittedChangesProvider.effectiveCommittedHistoryMaxCount(500),
          "invalid configured Repository cap should fall back to default");

      System.out.println("All TFS committed changes Repository performance tests passed");
    } finally {
      if (previous == null) {
        System.clearProperty(property);
      } else {
        System.setProperty(property, previous);
      }
    }
  }

  private static void assertFalse(boolean actual, String label) {
    if (actual) {
      throw new AssertionError(label + ": expected false");
    }
  }

  private static void assertEquals(int expected, int actual, String label) {
    if (expected != actual) {
      throw new AssertionError(label + ": expected <" + expected + "> but was <" + actual + ">");
    }
  }

  private static void assertRepositoryRefreshHasShutdownGuard() {
    try {
      String source = new String(
          Files.readAllBytes(Paths.get("src/main/java/org/jetbrains/tfsIntegration/core/TFSCommittedChangesProvider.java")),
          StandardCharsets.UTF_8);
      assertContains(source, "isRepositoryRefreshSafe", "Repository shutdown guard helper");
      assertContains(source, "application.isDisposed()", "Repository application disposed guard");
      assertContains(source, "application.isDisposeInProgress()", "Repository dispose-in-progress guard");
      assertContains(source, "this.myProject == null || !this.myProject.isDisposed()", "Repository project disposed guard");
      assertContains(source, "if (!isRepositoryRefreshSafe()) {\n         return null;", "Repository location guard");
      assertContains(source, "if (!isRepositoryRefreshSafe()) {\n         consumer.finished();", "Repository load guard");
      assertContains(source, "settings.STRICTLY_AFTER", "Repository incremental cache refresh should honor strict-after boundaries");
      assertContains(source, "VersionSpec itemVersionTo = versionTo", "Repository per-root query should not mutate global versionTo");
      assertContains(source, "public boolean supportsIncomingChanges() {\n      return false;", "Incoming support should stay disabled");
      assertNotContains(source, "INCOMING_QUERY_LIMIT_PROPERTY", "Incoming history cap should not remain active");
      assertNotContains(source, "scheduleIncomingRefresh", "Incoming refresh should not be scheduled from provider");
    } catch (IOException e) {
      throw new AssertionError("Unable to read TFSCommittedChangesProvider source", e);
    }
  }

  private static void assertContains(String text, String expected, String label) {
    if (!text.contains(expected)) {
      throw new AssertionError(label + " missing expected text: " + expected);
    }
  }

  private static void assertNotContains(String text, String forbidden, String label) {
    if (text.contains(forbidden)) {
      throw new AssertionError(label + " present: " + forbidden);
    }
  }
}
