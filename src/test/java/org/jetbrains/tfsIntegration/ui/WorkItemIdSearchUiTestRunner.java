package org.jetbrains.tfsIntegration.ui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class WorkItemIdSearchUiTestRunner {
  private WorkItemIdSearchUiTestRunner() {
  }

  public static void main(String[] args) throws IOException {
    String search = source("src/main/java/org/jetbrains/tfsIntegration/ui/WorkItemIdSearch.java");
    String searchPanel = source("src/main/java/org/jetbrains/tfsIntegration/ui/WorkItemIdSearchPanel.java");
    String workItemsPanel = source("src/main/java/org/jetbrains/tfsIntegration/ui/WorkItemsPanel.java");
    String checkinEnvironment = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSCheckinEnvironment.java");

    assertContains(search, "queryWorkItemsByWiql",
        "Work item ID lookup should use the modern REST WIT WIQL bridge");
    assertContains(search, "WHERE [System.Id] = ",
        "Work item ID lookup should build an exact numeric ID WIQL query");
    assertContains(search, "ModernTfvcVersionControlServer",
        "Work item ID lookup should require the modern REST server implementation");
    assertNotContains(search, "super.queryWorkItems",
        "Work item ID lookup must not fall back to legacy SOAP query execution");

    assertContains(searchPanel, "mySearchField.addActionListener(searchAction)",
        "Work item ID search should run when Enter is pressed in the search field");
    assertContains(searchPanel, "mySearchButton.addActionListener(searchAction)",
        "Work item ID search should run from the Find button");
    assertContains(searchPanel, "setVisibleRowCount(2)",
        "Work item ID search results should stay compact with a two-row list");
    assertContains(searchPanel, "TfsExecutionUtil.executeInBackground",
        "Work item ID search should run through the existing cancellable background utility");
    assertContains(searchPanel, "defaultCheckinAction",
        "Search result selection should use the same Resolve/Associate default as the table checkbox");

    assertContains(workItemsPanel, "new WorkItemIdSearchPanel(\"Find work item by ID:\"",
        "Configure dialog Work Items tab should expose the ID search field");
    assertContains(workItemsPanel, "this.myMainPanel.add(this.myWorkItemIdSearchPanel, BorderLayout.NORTH)",
        "Configure dialog Work Items search should be placed above the table");
    assertContains(workItemsPanel, "setAction(workItem, WorkItemIdSearchPanel.defaultCheckinAction(workItem))",
        "Configure dialog Work Items search should select found work items for commit");

    assertNotContains(checkinEnvironment, "WorkItemIdSearchPanel",
        "Commit Changes options should not expose the inline work item ID search");
    assertNotContains(checkinEnvironment, "Work item ID:",
        "Commit Changes options should not expose the inline Work Item ID label");
    assertNotContains(checkinEnvironment, "getSingleCheckinServer",
        "Inline-only multi-server search guard should be removed with the inline field");

    assertNoMutationMarkers("WorkItemIdSearch.java", search);
    assertNoMutationMarkers("WorkItemIdSearchPanel.java", searchPanel);

    System.out.println("All work item ID search UI tests passed");
  }

  private static String source(String path) throws IOException {
    return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
  }

  private static void assertContains(String text, String expected, String message) {
    if (!text.contains(expected)) {
      throw new AssertionError(message + ": missing <" + expected + ">");
    }
  }

  private static void assertNotContains(String text, String unexpected, String message) {
    if (text.contains(unexpected)) {
      throw new AssertionError(message + ": unexpected <" + unexpected + ">");
    }
  }

  private static void assertNoMutationMarkers(String label, String text) {
    String[] markers = new String[] {
        "checkIn(",
        "updateWorkItemsAfterCheckin",
        "createChangeset",
        "uploadItem",
        "pendChanges",
        "scheduleForAddition",
        "scheduleMissingFileForDeletion",
        "Workstation.getInstance",
        "TfsRequestManager",
        "WebServiceHelper",
        "tf.exe"
    };
    for (String marker : markers) {
      assertNotContains(text, marker, label + " should remain read-only");
    }
  }
}
