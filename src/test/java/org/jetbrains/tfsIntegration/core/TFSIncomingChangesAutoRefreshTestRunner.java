package org.jetbrains.tfsIntegration.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class TFSIncomingChangesAutoRefreshTestRunner {
  private TFSIncomingChangesAutoRefreshTestRunner() {
  }

  public static void main(String[] args) throws IOException {
    String providerSource = read("src/main/java/org/jetbrains/tfsIntegration/core/TFSCommittedChangesProvider.java");
    String autoLoaderSource = read("src/main/java/org/jetbrains/tfsIntegration/core/RepositoryCommittedChangesAutoLoader.java");
    String supportsIncomingMethod = methodSource(providerSource, "public boolean supportsIncomingChanges()");

    assertContains(providerSource, "public boolean supportsIncomingChanges()",
        "provider still implements the IntelliJ Incoming capability hook");
    assertContains(supportsIncomingMethod, "return false;",
        "provider should disable the standard IntelliJ Incoming tab");
    assertDoesNotContain(supportsIncomingMethod, "RepositoryCommittedChangesAutoLoader",
        "Incoming capability hook must not schedule background cache work");
    assertDoesNotContain(providerSource, "INCOMING_QUERY_LIMIT_PROPERTY",
        "provider should not expose a now-unused Incoming history window");
    assertDoesNotContain(providerSource, "DEFAULT_INCOMING_QUERY_LIMIT",
        "provider should not keep a misleading Incoming default");

    assertDoesNotContain(autoLoaderSource, "scheduleIncomingRefresh",
        "Repository auto-loader should not expose an Incoming scheduler");
    assertDoesNotContain(autoLoaderSource, "refreshCommittedAndIncomingCaches",
        "Repository auto-loader should not run committed/incoming refreshes");
    assertDoesNotContain(autoLoaderSource, "refreshIncomingChangesAsync",
        "Repository auto-loader should not refresh IntelliJ Incoming changes");
    assertDoesNotContain(autoLoaderSource, "markIncomingRefreshContext",
        "Repository auto-loader should not mark a widened Incoming context");
    assertDoesNotContain(autoLoaderSource, "isIncomingRefreshContext",
        "Repository auto-loader should not retain Incoming context state");
    assertDoesNotContain(autoLoaderSource, "isRefreshingIncomingChanges",
        "Repository auto-loader should not depend on IntelliJ Incoming refresh state");
    assertContains(autoLoaderSource, "refreshCommittedCachesIgnoringExistingTfsCache(project)",
        "Repository scheduling should keep the committed-cache-only helper");
    assertContains(autoLoaderSource, "refreshCommittedCachesIgnoringExistingTfsCache(project)",
        "Repository scheduling uses a separate committed-cache-only helper that ignores stale TFS cache");
    assertContains(autoLoaderSource, "refreshAllCachesAsync(true, false)",
        "Repository scheduling still initializes committed changes caches");
    assertContains(autoLoaderSource, "isProjectSafe(project)",
        "Repository scheduling is guarded by project/application disposal checks");

    for (String forbidden : forbiddenTokens()) {
      assertDoesNotContain(supportsIncomingMethod, forbidden, "Incoming provider hook forbidden token");
      assertDoesNotContain(autoLoaderSource, forbidden, "Repository cache refresh helper forbidden token");
    }

    System.out.println("All Incoming changes disabled tests passed");
  }

  private static String read(String path) throws IOException {
    return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
  }

  private static String[] forbiddenTokens() {
    return new String[]{
        "RefreshIncomingChangesAction",
        "CacheSettingsDialog",
        "VersionControlServer.checkIn",
        "createChangeset",
        "downloadItem",
        "getItemContent",
        "TFSContentRevision",
        "ApplyGetOperations",
        "TFSUpdateEnvironment",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "com.microsoft.tfs.core",
        "com.microsoft.schemas.teamfoundation",
        "tf.exe",
        "getLatest",
        "checkout",
        "branch",
        "merge",
        "lock"
    };
  }

  private static String methodSource(String source, String signature) {
    int start = source.indexOf(signature);
    if (start < 0) {
      throw new AssertionError("Missing method signature: " + signature);
    }
    int brace = source.indexOf('{', start);
    int depth = 0;
    for (int i = brace; i < source.length(); i++) {
      char c = source.charAt(i);
      if (c == '{') {
        depth++;
      } else if (c == '}') {
        depth--;
        if (depth == 0) {
          return source.substring(start, i + 1);
        }
      }
    }
    throw new AssertionError("Could not extract method: " + signature);
  }

  private static void assertContains(String text, String expected, String label) {
    if (!text.contains(expected)) {
      throw new AssertionError(label + " missing expected text: " + expected);
    }
  }

  private static void assertDoesNotContain(String text, String forbidden, String label) {
    if (text.contains(forbidden)) {
      throw new AssertionError(label + " present: " + forbidden);
    }
  }

  private static void assertOrder(String text, String before, String after, String message) {
    int beforeIndex = text.indexOf(before);
    int afterIndex = text.indexOf(after);
    if (beforeIndex < 0 || afterIndex < 0 || beforeIndex >= afterIndex) {
      throw new AssertionError(message + ": before=<" + before + "> after=<" + after + ">");
    }
  }
}
