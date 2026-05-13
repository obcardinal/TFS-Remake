package org.jetbrains.tfsIntegration.ui.servertree;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class TfsTreeBuilderAsyncTestRunner {
  private TfsTreeBuilderAsyncTestRunner() {
  }

  public static void main(String[] args) throws IOException {
    String builder = source("src/main/java/org/jetbrains/tfsIntegration/ui/servertree/TfsTreeBuilder.java");
    String form = source("src/main/java/org/jetbrains/tfsIntegration/ui/servertree/TfsTreeForm.java");
    String node = source("src/main/java/org/jetbrains/tfsIntegration/ui/servertree/TfsTreeNode.java");

    assertContains(builder, "isToBuildChildrenInBackground",
        "TfsTreeBuilder should request background child loading for the legacy server tree");
    assertContains(builder, "runBackgroundLoading",
        "TfsTreeBuilder should own legacy server-tree background scheduling");
    assertContains(builder, "application.executeOnPooledThread(runnable);",
        "TfsTreeBuilder should schedule legacy server-tree child loading off the UI thread");
    assertContains(builder, "application == null || application.isDisposed() || application.isDisposeInProgress()",
        "TfsTreeBuilder should detect unavailable application state before scheduling background loading");
    assertNotContains(builder, "runnable.run();",
        "TfsTreeBuilder must not run server-tree loading inline as a disposed-application fallback");
    assertContains(form, "queueUpdateFrom(treeNode, true).doWhenDone",
        "TfsTreeForm should wait for async refresh before selecting created virtual folders");
    assertContains(node, "getVirtualChildrenSnapshot",
        "TfsTreeNode should snapshot virtual children for background reads");
    assertContains(node, "synchronized(this.myVirtualChildren)",
        "TfsTreeNode should guard virtual children while legacy server tree loads in background");

    System.out.println("All TFS server tree async tests passed");
  }

  private static String source(String path) throws IOException {
    return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
  }

  private static void assertContains(String text, String expected, String message) {
    if (!text.contains(expected)) {
      throw new AssertionError(message + ": missing <" + expected + ">");
    }
  }

  private static void assertNotContains(String text, String expected, String message) {
    if (text.contains(expected)) {
      throw new AssertionError(message + ": unexpected <" + expected + ">");
    }
  }
}
