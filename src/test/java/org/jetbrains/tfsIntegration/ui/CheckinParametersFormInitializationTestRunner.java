package org.jetbrains.tfsIntegration.ui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class CheckinParametersFormInitializationTestRunner {
  private CheckinParametersFormInitializationTestRunner() {
  }

  public static void main(String[] args) throws IOException {
    String checkinForm = source("src/main/java/org/jetbrains/tfsIntegration/ui/CheckinParametersForm.java");
    String workItemsPanel = source("src/main/java/org/jetbrains/tfsIntegration/ui/WorkItemsPanel.java");
    String workItemQueriesTreeBuilder = source("src/main/java/org/jetbrains/tfsIntegration/ui/WorkItemQueriesTreeBuilder.java");

    assertContains(checkinForm, "this.createUIComponents();",
        "CheckinParametersForm should explicitly create UI-designer custom components before fallback setup");
    assertContains(checkinForm, "ensureStandaloneLayout",
        "CheckinParametersForm should install a source-owned fallback layout");
    assertContains(checkinForm, "updateSelectedServerState",
        "CheckinParametersForm should centralize selected-server UI updates");
    assertOrder(checkinForm,
        "this.myServersCombo.setSelectedItem(pair.first);",
        "this.myServersCombo.addActionListener",
        "server combo listener should be attached after initial setSelectedItem to avoid constructor-time action events");
    assertContains(checkinForm, "if (this.myWorkItemsPanel != null)",
        "selected-server update should tolerate missing work item UI during initialization");
    assertNotContains(checkinForm, "CheckinParametersForm.this.myWorkItemsPanel.update();",
        "server combo listener should not directly dereference myWorkItemsPanel");

    assertContains(workItemsPanel, "this.createUIComponents();",
        "WorkItemsPanel should explicitly create UI-designer custom components before fallback setup");
    assertContains(workItemsPanel, "new WorkItemsTableModel",
        "WorkItemsPanel should initialize its table model before update() can run");
    assertContains(workItemsPanel, "getContentPane",
        "WorkItemsPanel should expose content for the source-owned fallback layout");
    assertContains(workItemsPanel, "new WorkItemQueriesTreeBuilder",
        "WorkItemsPanel should use the source-owned work item query tree builder");
    assertNotContains(workItemsPanel, "AbstractTreeBuilder",
        "WorkItemsPanel should not reference IntelliJ's deprecated tree builder API");

    assertContains(workItemQueriesTreeBuilder, "implements Disposable",
        "WorkItemQueriesTreeBuilder should be a source-owned disposable wrapper");
    assertContains(workItemQueriesTreeBuilder, "TreeSelectionListener",
        "WorkItemQueriesTreeBuilder should handle query selection without IntelliJ tree-builder wrappers");
    assertContains(workItemQueriesTreeBuilder, "TreeExpansionListener",
        "WorkItemQueriesTreeBuilder should lazy-load saved query folders without IntelliJ tree-builder wrappers");
    assertContains(workItemQueriesTreeBuilder, "public ActionCallback queueUpdate()",
        "WorkItemQueriesTreeBuilder should keep WorkItemsPanel queueUpdate API compatibility");
    assertNotContains(workItemQueriesTreeBuilder, "return ActionCallback.DONE;",
        "WorkItemQueriesTreeBuilder queueUpdate must not report done before UI reload completes");
    assertContains(workItemQueriesTreeBuilder, "callback.setDone();",
        "WorkItemQueriesTreeBuilder should complete queueUpdate after the tree reload");
    assertContains(workItemQueriesTreeBuilder, "executeOnPooledThread",
        "WorkItemQueriesTreeBuilder should load expandable query folders off the UI thread");
    assertContains(workItemQueriesTreeBuilder, "SwingUtilities.invokeLater",
        "WorkItemQueriesTreeBuilder should apply loaded query folders on the UI thread");
    assertContains(workItemQueriesTreeBuilder, "LoadingState",
        "WorkItemQueriesTreeBuilder should deduplicate in-flight async query folder loads");
    assertContains(workItemQueriesTreeBuilder, "myGeneration",
        "WorkItemQueriesTreeBuilder should reject stale async folder loads after tree replacement");
    assertContains(workItemQueriesTreeBuilder, "isNodeInModel",
        "WorkItemQueriesTreeBuilder should reject async folder loads for detached nodes");
    assertContains(workItemQueriesTreeBuilder, "event.isAddedPath(path)",
        "WorkItemQueriesTreeBuilder should ignore deselection events while dispatching queries");
    assertContains(workItemQueriesTreeBuilder, "handleSelection((SimpleTree)",
        "WorkItemQueriesTreeBuilder should preserve query node selection behavior");
    assertNotContains(workItemQueriesTreeBuilder, "SimpleTreeBuilder",
        "WorkItemQueriesTreeBuilder must not extend the deprecated SimpleTreeBuilder");
    assertNotContains(workItemQueriesTreeBuilder, "AbstractTreeBuilder",
        "WorkItemQueriesTreeBuilder must not transitively use AbstractTreeBuilder");
    assertContains(workItemsPanel, "queueUpdate().doWhenDone",
        "WorkItemsPanel should expand predefined queries only after query tree loading completes");
    assertOrder(workItemsPanel,
        "queueUpdate().doWhenDone",
        "expand(newTreeStructure.getPredefinedQueriesGroupNode()",
        "predefined query expansion should remain chained after queueUpdate completion");

    System.out.println("All check-in parameters form initialization tests passed");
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

  private static void assertOrder(String text, String first, String second, String message) {
    int firstIndex = text.indexOf(first);
    int secondIndex = text.indexOf(second);
    if (firstIndex < 0 || secondIndex < 0 || firstIndex > secondIndex) {
      throw new AssertionError(message + ": expected <" + first + "> before <" + second + ">");
    }
  }
}
