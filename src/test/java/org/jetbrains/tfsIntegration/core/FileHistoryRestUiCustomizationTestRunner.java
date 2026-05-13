package org.jetbrains.tfsIntegration.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class FileHistoryRestUiCustomizationTestRunner {
  private FileHistoryRestUiCustomizationTestRunner() {
  }

  public static void main(String[] args) {
    assertHistoryProviderUsesRestUiCustomization();
    assertCustomizationBuildsChangesOnlyComponents();
    assertChangesPanelUsesSelectedRevisionOnly();
    assertBytecodeAvoidsLegacyMarkers();
    System.out.println("All TFS file history REST UI customization tests passed");
  }

  private static void assertHistoryProviderUsesRestUiCustomization() {
    String provider = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSHistoryProvider.java");
    assertContains(provider, "RestFileHistoryUiCustomization", "history provider REST UI customization");
    assertContains(provider, "createComponents()", "history provider should create dependent history components");
    assertContains(provider, "new AnAction[0]", "history provider should not expose the REST metadata sidecar action");
    assertNotContains(provider, "RestFileHistoryChangesetDetailsAction", "history provider should remove the REST metadata sidecar action");
    assertNotContains(provider, "createOnlyColumns(ColumnInfo.EMPTY_ARRAY)", "history provider should no longer use columns-only customization");
  }

  private static void assertCustomizationBuildsChangesOnlyComponents() {
    String customization = source("src/main/java/org/jetbrains/tfsIntegration/ui/RestFileHistoryUiCustomization.java");
    assertContains(customization, "new VcsDependentHistoryComponents", "history UI customization should return dependent history components");
    assertContains(customization, "ColumnInfo.EMPTY_ARRAY", "history UI customization should keep columns unchanged");
    assertContains(customization, "setSelectedRevision", "history UI customization should update the changes panel from selected revision");
    assertContains(customization, "getContentPane()", "history UI customization should expose a custom details component");
    assertNotContains(customization, "VcsDataKeys.CHANGES", "history UI customization must not read selected changes");
    assertNotContains(customization, "loadContent", "history UI customization must not download content");
    assertNotContains(customization, "createContentRevision", "history UI customization must not create content revisions");
  }

  private static void assertChangesPanelUsesSelectedRevisionOnly() {
    String panel = source("src/main/java/org/jetbrains/tfsIntegration/ui/RestFileHistoryChangesPanel.java");
    String revision = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSFileRevision.java");
    assertNotContains(panel, "RestChangesetDetailsDialog", "file-history changes panel should not open REST metadata details");
    assertNotContains(panel, "JTabbedPane", "file-history changes panel should not expose tabs when only Changes remains");
    assertNotContains(panel, "addTab(\"Metadata\"", "file-history changes panel should remove the Metadata tab");
    assertNotContains(panel, "Open REST Details", "file-history changes panel should remove the REST metadata button");
    assertContains(panel, "CommittedChangesBrowser", "file-history changes panel should embed the standard committed changes browser");
    assertContains(panel, "PreviewDiffSplitterComponent", "file-history changes panel should install an inline diff preview splitter");
    assertContains(panel, "ChangeViewDiffRequestProcessor", "file-history changes panel should drive preview from selected changed file");
    assertContains(panel, "SelectedChangeWrapper", "file-history changes panel should keep selected diff wrappers identity-stable");
    assertContains(panel, "System.identityHashCode(selectedChange)", "file-history selected diff wrapper should not use path-only Change equality");
    assertContains(panel, "selectionIndex", "file-history selected diff wrapper should distinguish multi-selected rows");
    assertContains(panel, "showAllChangesForEmptySelection", "file-history changes panel should avoid previewing all files on empty selection");
    assertContains(panel, "return false", "file-history changes panel should not preview content before a changed file is selected");
    assertContains(panel, "openPreview(false)", "file-history changes panel should open preview on selected changed file");
    assertContains(panel, "closeDiffPreview", "file-history changes panel should clear preview on history row changes");
    assertContains(panel, "createCommittedChangeList", "file-history changes panel should build one committed-change row from selected history metadata");
    assertContains(panel, "setUseCase", "file-history changes panel should configure committed-browser mode");
    assertContains(panel, "setChangesToDisplay", "file-history changes panel should refresh the inline committed changes browser");
    assertContains(panel, "executeOnPooledThread", "file-history changes panel should load changed-file metadata off the UI thread");
    assertContains(panel, "changesLoadGeneration", "file-history changes panel should ignore stale async selected-row loads");
    assertNotContains(panel, "CommittedChangesTreeBrowser", "file-history changes panel should not embed a nested committed-list tree");
    assertNotContains(panel, "loadAndShowCommittedChangesDetails", "file-history changes panel should not open a separate committed-details popup");
    assertNotContains(panel, "VcsDataKeys.CHANGES", "file-history changes panel must not read selected changes");
    assertNotContains(panel, "loadContent", "file-history changes panel must not directly download content");
    assertNotContains(panel, "createContentRevision", "file-history changes panel must not directly create content revisions");
    assertNotContains(panel, "getContent()", "file-history changes panel must not read revision bytes");
    assertNotContains(panel, "TFSContentRevision", "file-history changes panel must not directly create content revisions");
    assertNotContains(panel, "ContentRevision", "file-history changes panel must not directly create content revisions");
    assertNotContains(panel, "TFSDiffProvider", "file-history changes panel must not use diff provider directly");
    assertNotContains(panel, "queryHistory", "file-history changes panel must not call old queryHistory");
    assertNotContains(panel, "queryChangeset", "file-history changes panel must not call old queryChangeset directly");
    assertNotContains(panel, "downloadItem", "file-history changes panel must not directly download content");
    assertNotContains(panel, "getItemContent", "file-history changes panel must not directly fetch content");
    assertNotContains(panel, "tf.exe", "file-history changes panel must not reference tf.exe");
    assertContains(revision, "createCommittedChangeList", "TFSFileRevision should expose a committed-change row factory");
    assertContains(revision, "new TFSChangeList", "TFSFileRevision committed-change factory should build compatibility rows");
  }

  private static void assertBytecodeAvoidsLegacyMarkers() {
    String customization = classResource("org/jetbrains/tfsIntegration/ui/RestFileHistoryUiCustomization.class");
    String panel = classResource("org/jetbrains/tfsIntegration/ui/RestFileHistoryChangesPanel.class");
    String diffProcessor = classResource("org/jetbrains/tfsIntegration/ui/RestFileHistoryChangesPanel$SelectedChangeDiffRequestProcessor.class");
    String selectedWrapper = classResource("org/jetbrains/tfsIntegration/ui/RestFileHistoryChangesPanel$SelectedChangeWrapper.class");
    String text = customization + panel + diffProcessor + selectedWrapper;
    assertContains(text, "VcsDependentHistoryComponents", "history UI customization bytecode should build dependent history components");
    assertNotContains(text, "RestChangesetDetailsDialog", "history UI customization bytecode should not open REST metadata details");
    assertNotContains(text, "JTabbedPane", "history UI customization bytecode should not expose inline tabs when only Changes remains");
    assertNotContains(text, "Open REST Details", "history UI customization bytecode should remove the REST metadata button");
    assertContains(text, "CommittedChangesBrowser", "history UI customization bytecode should embed standard committed changes browser");
    assertContains(text, "PreviewDiffSplitterComponent", "history UI customization bytecode should install inline diff preview splitter");
    assertContains(text, "ChangeViewDiffRequestProcessor", "history UI customization bytecode should drive preview from selected changed file");
    assertContains(text, "SelectedChangeWrapper", "history UI customization bytecode should use identity-stable selected change wrappers");
    assertContains(text, "identityHashCode", "history UI customization bytecode should avoid path-only wrapper equality");
    assertContains(text, "showAllChangesForEmptySelection", "history UI customization bytecode should prevent empty selection preview");
    assertContains(text, "openPreview", "history UI customization bytecode should open preview from changed-file selection");
    assertContains(text, "createCommittedChangeList", "history UI customization bytecode should build one committed-change row from selected history metadata");
    assertContains(text, "setChangesToDisplay", "history UI customization bytecode should refresh the inline committed changes browser");
    assertContains(text, "executeOnPooledThread", "history UI customization bytecode should load changed-file metadata off the UI thread");
    assertNotContains(text, "CommittedChangesTreeBrowser", "history UI customization bytecode should not embed a nested committed-list tree");
    assertNotContains(text, "loadAndShowCommittedChangesDetails", "history UI customization bytecode should not open a separate committed-details popup");
    assertNotContains(text, "VcsDataKeys.CHANGES", "history UI customization bytecode must not read selected changes");
    assertNotContains(text, "loadContent", "history UI customization bytecode must not download revision content");
    assertNotContains(text, "createContentRevision", "history UI customization bytecode must not create content revisions");
    assertNotContains(text, "TFSContentRevision", "history UI customization bytecode must not create content revisions");
    assertNotContains(text, "ContentRevision", "history UI customization bytecode must not create content revisions");
    assertNotContains(text, "TFSDiffProvider", "history UI customization bytecode must not use diff provider");
    assertNotContains(text, "VersionControlServer", "history UI customization bytecode must not call old VCS server");
    assertNotContains(text, "queryHistory", "history UI customization bytecode must not call old queryHistory");
    assertNotContains(text, "queryChangeset", "history UI customization bytecode must not call old queryChangeset");
    assertNotContains(text, "TfsRequestManager", "history UI customization bytecode must not call old request manager");
    assertNotContains(text, "TfsBeansHolder", "history UI customization bytecode must not call old beans holder");
    assertNotContains(text, "WebServiceHelper", "history UI customization bytecode must not call old SOAP helper");
    assertNotContains(text, "Workstation", "history UI customization bytecode must not use old workspace cache");
    assertNotContains(text, "NAVIGATABLE", "history UI customization bytecode must not use navigation/diff data keys");
    assertNotContains(text, "downloadItem", "history UI customization bytecode must not download content");
    assertNotContains(text, "getItemContent", "history UI customization bytecode must not fetch content");
    assertNotContains(text, "tf.exe", "history UI customization bytecode must not reference tf.exe");
  }

  private static String source(String path) {
    try {
      return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new AssertionError("failed to read source file " + path, e);
    }
  }

  private static String classResource(String resource) {
    try (InputStream input = FileHistoryRestUiCustomizationTestRunner.class.getClassLoader().getResourceAsStream(resource);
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

  private static void assertContains(String text, String expected, String label) {
    if (text == null || !text.contains(expected)) {
      throw new AssertionError(label + " missing expected token: " + expected);
    }
  }

  private static void assertNotContains(String text, String forbidden, String label) {
    if (text != null && text.contains(forbidden)) {
      throw new AssertionError(label + " contains forbidden token: " + forbidden);
    }
  }
}
