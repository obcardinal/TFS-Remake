package org.jetbrains.tfsIntegration.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class TFSRepositoryAutoLoadAndLazyPagingTestRunner {
  private TFSRepositoryAutoLoadAndLazyPagingTestRunner() {
  }

  public static void main(String[] args) throws IOException {
    String providerSource = read("src/main/java/org/jetbrains/tfsIntegration/core/TFSCommittedChangesProvider.java");
    String autoLoaderSource = read("src/main/java/org/jetbrains/tfsIntegration/core/RepositoryCommittedChangesAutoLoader.java");

    assertContains(providerSource, "RepositoryCommittedChangesAutoLoader.install",
        "Repository provider installs the standard-tab auto-loader");
    assertContains(providerSource, "autoLoader::dispose",
        "Repository provider disposes standard-tab listeners");

    assertContains(autoLoaderSource, "location != null",
        "auto-loader is only active for the standard Repository tab");
    assertContains(autoLoaderSource, "CommittedChangesTreeBrowser",
        "auto-loader targets the IntelliJ committed changes tree browser");
    assertContains(autoLoaderSource, "refreshAllCachesAsync(true, false)",
        "auto-loader initializes the standard Repository cache on tab open");
    assertContains(autoLoaderSource, "hidePersistedRepositoryRows",
        "Repository tab auto-load should hide stale persisted rows before refresh");
    assertContains(autoLoaderSource, "hidePersistedRepositoryRowsIfPossibleNow",
        "Repository tab auto-load should clear visible persisted rows immediately when installed on the UI thread");
    assertContains(autoLoaderSource, "refreshCommittedCachesIgnoringExistingTfsCache(project)",
        "Repository tab auto-load should initialize only the Repository cache after clearing stale TFS cache");
    assertContains(autoLoaderSource, "clearTfsCommittedCaches",
        "Repository tab auto-load should clear only persisted TFS committed cache rows");
    assertContains(autoLoaderSource, "cacheFile.getProvider() instanceof TFSCommittedChangesProvider",
        "Repository cache clearing must be limited to TFS committed cache files");
    assertContains(autoLoaderSource, "cacheFile.delete()",
        "Repository cache clearing must delete stale TFS cache files before refresh");
    assertContains(autoLoaderSource, "resetTfsCommittedCache",
        "Repository cache clearing must reset IntelliJ in-memory committed-cache headers");
    assertContains(autoLoaderSource, "ChangesCacheFile.class.getDeclaredMethod(\"reset\")",
        "Repository cache clearing should reset stale in-memory ChangesCacheFile state after delete");
    assertOrder(autoLoaderSource, "cacheFile.delete()", "resetTfsCommittedCache(cacheFile)",
        "Repository cache clearing should reset cache header after deleting files");
    assertContains(autoLoaderSource, "REPOSITORY_REFRESH_COOLDOWN_MILLIS",
        "Repository tab auto-load should throttle duplicate startup refreshes");
    assertContains(autoLoaderSource, "private static final long REPOSITORY_REFRESH_COOLDOWN_MILLIS = 900_000L",
        "Repository tab auto-load cooldown must be 15 minutes");
    assertContains(autoLoaderSource, "markRepositoryRefreshScheduled",
        "Repository tab auto-load should avoid repeated history refresh loops");
    assertDoesNotContain(autoLoaderSource, "refreshCommittedAndIncomingCaches",
        "Repository auto-loader should not retain Incoming recomputation");
    assertDoesNotContain(autoLoaderSource, "refreshIncomingChangesAsync",
        "Repository tab auto-load should not trigger the expensive Incoming details scan");
    assertDoesNotContain(methodSource(autoLoaderSource, "private void scheduleInitialRefresh()"), "refreshIncomingChangesAsync",
        "Repository tab auto-load should not trigger the expensive Incoming details scan");
    assertContains(autoLoaderSource, "getChangesTree()",
        "auto-loader locates the Repository changes tree");
    assertContains(autoLoaderSource, "SwingUtilities.getAncestorOfClass(JScrollPane.class, tree)",
        "auto-loader locates the tree scroll pane");
    assertContains(autoLoaderSource, "addAdjustmentListener",
        "auto-loader observes scrollbar movement");
    assertContains(autoLoaderSource, "getViewport().addChangeListener",
        "auto-loader observes viewport movement");
    assertContains(autoLoaderSource, "addTreeSelectionListener",
        "auto-loader observes selected Repository rows");
    assertContains(autoLoaderSource, "removeTreeSelectionListener",
        "auto-loader removes selected-row listener on dispose");
    assertContains(autoLoaderSource, "releaseUnselectedDetailsCache",
        "auto-loader releases details for unselected Repository rows");
    assertContains(autoLoaderSource, "releaseTransientDetailsCache",
        "auto-loader clears transient TFSChangeList details after unselect");
    assertContains(autoLoaderSource, "selectedDetailsCache",
        "auto-loader tracks only currently selected details cache rows");
    assertContains(autoLoaderSource, "SCROLL_THRESHOLD_PIXELS",
        "auto-loader has a bottom-scroll threshold");
    assertContains(autoLoaderSource, "executeOnPooledThread",
        "older Repository pages load off the UI thread");
    assertContains(autoLoaderSource, "getFirstCachedChangelist",
        "older-page cursor starts from the oldest cached changeset");
    assertContains(autoLoaderSource, "USE_CHANGE_BEFORE_FILTER",
        "older-page query uses an id-before filter");
    assertContains(autoLoaderSource, "CHANGE_BEFORE",
        "older-page query passes the cursor to the provider");
    assertContains(autoLoaderSource, "getCommittedChanges(settings, cacheLocation",
        "older-page query uses the existing read-only committed changes provider");
    assertContains(autoLoaderSource, "browser.append",
        "older Repository pages append to the visible browser");
    assertContains(autoLoaderSource, "scheduleLazyLoadCheck",
        "auto-loader rechecks after appending a short page");
    assertContains(autoLoaderSource, "seenChangesets",
        "auto-loader deduplicates appended rows");
    assertContains(autoLoaderSource, "setLoading(true)",
        "auto-loader marks the Repository browser as loading");
    assertContains(autoLoaderSource, "setLoading(false)",
        "auto-loader clears the Repository browser loading state");

    for (String forbidden : forbiddenTokens()) {
      assertDoesNotContain(autoLoaderSource, forbidden, "Repository auto-loader forbidden token");
    }

    System.out.println("All standard Repository auto-load and lazy paging tests passed");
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

  private static void assertOrder(String text, String before, String after, String message) {
    int beforeIndex = text.indexOf(before);
    int afterIndex = text.indexOf(after);
    if (beforeIndex < 0 || afterIndex < 0 || beforeIndex >= afterIndex) {
      throw new AssertionError(message + ": before=<" + before + "> after=<" + after + ">");
    }
  }
}
