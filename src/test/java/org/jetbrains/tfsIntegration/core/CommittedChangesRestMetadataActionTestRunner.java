package org.jetbrains.tfsIntegration.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class CommittedChangesRestMetadataActionTestRunner {
  private CommittedChangesRestMetadataActionTestRunner() {
  }

  public static void main(String[] args) {
    assertCommittedChangesProviderAddsRestMetadataAction();
    assertTfsChangeListExposesRestMetadataContext();
    assertActionUsesSelectedCommittedListsOnly();
    assertActionBytecodeAvoidsLegacyMarkers();
    System.out.println("All TFS committed changes REST metadata action tests passed");
  }

  private static void assertCommittedChangesProviderAddsRestMetadataAction() {
    String provider = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSCommittedChangesProvider.java");
    assertContains(provider, "RestCommittedChangesetDetailsAction", "committed changes provider REST metadata action");
    assertContains(provider, "RestRollbackChangesetAction", "committed changes provider REST rollback action");
    assertContains(provider, "new VcsCommittedViewAuxiliary", "committed changes provider auxiliary action hook");
    assertContains(provider, "new ArrayList<AnAction>", "committed changes provider should return bounded action lists");
    assertContains(provider, "autoLoader::dispose", "committed changes provider should pass a non-null dispose callback");
    assertNotContains(provider, "Collections.singletonList(action), null,", "committed changes provider must not pass null dispose callback");
    assertContains(provider, "extendedItem.getSitem()", "committed changes provider should retain safe server path context");
    assertNotContains(provider, "RestChangesetDetailsService", "provider must not call REST details service directly");
    assertNotContains(provider, "TfvcClient.getChangeset", "provider must not call REST metadata directly");
    assertNotContains(provider, "TfvcClient.getChangesetChanges", "provider must not call REST changed-items directly");
  }

  private static void assertTfsChangeListExposesRestMetadataContext() {
    String changeList = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSChangeList.java");
    assertContains(changeList, "myClientPath", "TFSChangeList should retain REST client path context");
    assertContains(changeList, "getRestDetailsServerUri", "TFSChangeList should expose REST server URI without getChanges");
    assertContains(changeList, "getRestDetailsClientPath", "TFSChangeList should expose REST client path without getChanges");
    assertContains(changeList, "getRestDetailsChangesetId", "TFSChangeList should expose changeset id without getChanges");
    assertContains(changeList, "this.myClientPath = clientPath", "TFSChangeList should store retained client path");
  }

  private static void assertActionUsesSelectedCommittedListsOnly() {
    String action = source("src/main/java/org/jetbrains/tfsIntegration/actions/RestCommittedChangesetDetailsAction.java");
    assertContains(action, "VcsDataKeys.CHANGE_LISTS", "REST metadata action should read selected committed lists");
    assertContains(action, "RestChangesetDetailsDialog", "REST metadata action should open REST details dialog");
    assertContains(action, "getRestDetailsChangesetId", "REST metadata action should use safe changeset id accessor");
    assertContains(action, "getRestDetailsServerUri", "REST metadata action should use safe server URI accessor");
    assertContains(action, "getRestDetailsClientPath", "REST metadata action should use safe client path accessor");
    assertNotContains(action, "VcsDataKeys.CHANGES", "REST metadata action must not read selected changes");
    assertNotContains(action, ".getChanges()", "REST metadata action must not materialize Change objects");
    assertNotContains(action, "TFSContentRevision", "REST metadata action must not create content revisions");
    assertNotContains(action, "ContentRevision", "REST metadata action must not create content revisions");
    assertNotContains(action, "TFSDiffProvider", "REST metadata action must not use diff provider");
    assertNotContains(action, "queryChangeset", "REST metadata action must not call old queryChangeset");
    assertNotContains(action, "queryHistory", "REST metadata action must not call old queryHistory");
    assertNotContains(action, "downloadItem", "REST metadata action must not download content");
    assertNotContains(action, "getItemContent", "REST metadata action must not fetch content");
    assertNotContains(action, "tf.exe", "REST metadata action must not reference tf.exe");
  }

  private static void assertActionBytecodeAvoidsLegacyMarkers() {
    String action = classResource("org/jetbrains/tfsIntegration/actions/RestCommittedChangesetDetailsAction.class");
    assertContains(action, "RestChangesetDetailsDialog", "REST metadata action bytecode should open REST details dialog");
    assertContains(action, "CHANGE_LISTS", "REST metadata action bytecode should read selected committed lists");
    assertContains(action, "getRestDetailsChangesetId", "REST metadata action bytecode should use safe changeset id accessor");
    assertNotContains(action, "VcsDataKeys.CHANGES", "REST metadata action bytecode must not read selected changes");
    assertNotContains(action, "getChanges", "REST metadata action bytecode must not materialize Change objects");
    assertNotContains(action, "TFSContentRevision", "REST metadata action bytecode must not create content revisions");
    assertNotContains(action, "ContentRevision", "REST metadata action bytecode must not create content revisions");
    assertNotContains(action, "TFSDiffProvider", "REST metadata action bytecode must not use diff provider");
    assertNotContains(action, "VersionControlServer", "REST metadata action bytecode must not call old VCS server");
    assertNotContains(action, "queryChangeset", "REST metadata action bytecode must not call old queryChangeset");
    assertNotContains(action, "queryHistory", "REST metadata action bytecode must not call old queryHistory");
    assertNotContains(action, "TfsRequestManager", "REST metadata action bytecode must not call old request manager");
    assertNotContains(action, "TfsBeansHolder", "REST metadata action bytecode must not call old beans holder");
    assertNotContains(action, "WebServiceHelper", "REST metadata action bytecode must not call old SOAP helper");
    assertNotContains(action, "com/microsoft/tfs/core", "REST metadata action bytecode must not reference old SDK");
    assertNotContains(action, "com/microsoft/schemas/teamfoundation", "REST metadata action bytecode must not reference SOAP DTOs");
    assertNotContains(action, "Workstation", "REST metadata action bytecode must not use old workspace cache");
    assertNotContains(action, "downloadItem", "REST metadata action bytecode must not download content");
    assertNotContains(action, "getItemContent", "REST metadata action bytecode must not fetch content");
    assertNotContains(action, "tf.exe", "REST metadata action bytecode must not reference tf.exe");
  }

  private static String source(String path) {
    try {
      return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new AssertionError("failed to read source file " + path, e);
    }
  }

  private static String classResource(String resource) {
    try (InputStream input = CommittedChangesRestMetadataActionTestRunner.class.getClassLoader().getResourceAsStream(resource);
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
