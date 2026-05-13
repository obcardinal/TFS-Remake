package org.jetbrains.tfsIntegration.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class FileHistoryRestDetailsActionTestRunner {
  private FileHistoryRestDetailsActionTestRunner() {
  }

  public static void main(String[] args) {
    assertHistoryProviderDoesNotExposeRestDetailsAction();
    assertTfsFileRevisionRetainsSafeRestContext();
    assertActionUsesSelectedHistoryRowsOnly();
    assertActionBytecodeAvoidsLegacyMarkers();
    System.out.println("All TFS file history REST details action tests passed");
  }

  private static void assertHistoryProviderDoesNotExposeRestDetailsAction() {
    String provider = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSHistoryProvider.java");
    assertContains(provider, "new AnAction[0]", "history provider should not expose the removed REST metadata sidecar action");
    assertNotContains(provider, "RestFileHistoryChangesetDetailsAction", "history provider should remove the REST metadata sidecar action");
    assertContains(provider, "new TFSFileRevision(project, workspace, localPath, item.getItemid(), serverPath,",
        "history provider should retain the safe session server path and local path");
    assertNotContains(provider, "RestChangesetDetailsService", "history provider must not call REST details service directly");
    assertNotContains(provider, "TfvcClient.getChangeset", "history provider must not call REST metadata directly");
    assertNotContains(provider, "TfvcClient.getChangesetChanges", "history provider must not call REST changed-items directly");
  }

  private static void assertTfsFileRevisionRetainsSafeRestContext() {
    String revision = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSFileRevision.java");
    assertContains(revision, "private final String myServerPath", "TFSFileRevision should retain server path");
    assertContains(revision, "this.myServerPath = serverPath", "TFSFileRevision should store safe session server path");
    assertContains(revision, "getRestDetailsServerUri", "TFSFileRevision should expose REST server URI without content");
    assertContains(revision, "getRestDetailsServerPath", "TFSFileRevision should expose REST server path without content");
    assertContains(revision, "getRestDetailsChangesetId", "TFSFileRevision should expose changeset id without content");
    assertContains(revision,
        "TFSContentRevision.create(this.myProject, this.myWorkspace, this.myLocalPath, this.myServerPath, this.myChangeset)",
        "TFSFileRevision should use retained TFVC server paths for content lookup when history rows lack item ids");
  }

  private static void assertActionUsesSelectedHistoryRowsOnly() {
    String action = source("src/main/java/org/jetbrains/tfsIntegration/actions/RestFileHistoryChangesetDetailsAction.java");
    assertContains(action, "VcsDataKeys.VCS_FILE_REVISION", "REST history action should read selected history row");
    assertContains(action, "VcsDataKeys.VCS_FILE_REVISIONS", "REST history action should validate one selected history row");
    assertContains(action, "RestChangesetDetailsDialog", "REST history action should open REST details dialog");
    assertContains(action, "getRestDetailsChangesetId", "REST history action should use safe changeset id accessor");
    assertContains(action, "getRestDetailsServerUri", "REST history action should use safe server URI accessor");
    assertContains(action, "getRestDetailsServerPath", "REST history action should use safe server path accessor");
    assertNotContains(action, "VcsDataKeys.CHANGES", "REST history action must not read selected changes");
    assertNotContains(action, ".getChanges()", "REST history action must not materialize Change objects");
    assertNotContains(action, "loadContent", "REST history action must not download revision content");
    assertNotContains(action, "createContentRevision", "REST history action must not create content revisions");
    assertNotContains(action, "TFSContentRevision", "REST history action must not create content revisions");
    assertNotContains(action, "ContentRevision", "REST history action must not create content revisions");
    assertNotContains(action, "TFSDiffProvider", "REST history action must not use diff provider");
    assertNotContains(action, "queryChangeset", "REST history action must not call old queryChangeset");
    assertNotContains(action, "queryHistory", "REST history action must not call old queryHistory");
    assertNotContains(action, "downloadItem", "REST history action must not download content");
    assertNotContains(action, "getItemContent", "REST history action must not fetch content");
    assertNotContains(action, "tf.exe", "REST history action must not reference tf.exe");
  }

  private static void assertActionBytecodeAvoidsLegacyMarkers() {
    String action = classResource("org/jetbrains/tfsIntegration/actions/RestFileHistoryChangesetDetailsAction.class");
    assertContains(action, "VCS_FILE_REVISION", "REST history action bytecode should read selected history row");
    assertContains(action, "VCS_FILE_REVISIONS", "REST history action bytecode should validate one selected history row");
    assertContains(action, "RestChangesetDetailsDialog", "REST history action bytecode should open REST details dialog");
    assertContains(action, "getRestDetailsChangesetId", "REST history action bytecode should use safe changeset id accessor");
    assertContains(action, "getRestDetailsServerUri", "REST history action bytecode should use safe server URI accessor");
    assertContains(action, "getRestDetailsServerPath", "REST history action bytecode should use safe server path accessor");
    assertNotContains(action, "VcsDataKeys.CHANGES", "REST history action bytecode must not read selected changes");
    assertNotContains(action, "getChanges", "REST history action bytecode must not materialize Change objects");
    assertNotContains(action, "loadContent", "REST history action bytecode must not download revision content");
    assertNotContains(action, "createContentRevision", "REST history action bytecode must not create content revisions");
    assertNotContains(action, "TFSContentRevision", "REST history action bytecode must not create content revisions");
    assertNotContains(action, "ContentRevision", "REST history action bytecode must not create content revisions");
    assertNotContains(action, "TFSDiffProvider", "REST history action bytecode must not use diff provider");
    assertNotContains(action, "VersionControlServer", "REST history action bytecode must not call old VCS server");
    assertNotContains(action, "queryChangeset", "REST history action bytecode must not call old queryChangeset");
    assertNotContains(action, "queryHistory", "REST history action bytecode must not call old queryHistory");
    assertNotContains(action, "TfsRequestManager", "REST history action bytecode must not call old request manager");
    assertNotContains(action, "TfsBeansHolder", "REST history action bytecode must not call old beans holder");
    assertNotContains(action, "WebServiceHelper", "REST history action bytecode must not call old SOAP helper");
    assertNotContains(action, "com/microsoft/tfs/core", "REST history action bytecode must not reference old SDK");
    assertNotContains(action, "com/microsoft/schemas/teamfoundation", "REST history action bytecode must not reference SOAP DTOs");
    assertNotContains(action, "Workstation", "REST history action bytecode must not use old workspace cache");
    assertNotContains(action, "downloadItem", "REST history action bytecode must not download content");
    assertNotContains(action, "getItemContent", "REST history action bytecode must not fetch content");
    assertNotContains(action, "tf.exe", "REST history action bytecode must not reference tf.exe");
  }

  private static String source(String path) {
    try {
      return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new AssertionError("failed to read source file " + path, e);
    }
  }

  private static String classResource(String resource) {
    try (InputStream input = FileHistoryRestDetailsActionTestRunner.class.getClassLoader().getResourceAsStream(resource);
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
