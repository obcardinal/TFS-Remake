package org.jetbrains.tfsIntegration.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class RestTfvcPendingAddCheckinEnvironmentSourceTestRunner {
  private RestTfvcPendingAddCheckinEnvironmentSourceTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    String environment = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSCheckinEnvironment.java");
    String service = source("src/main/java/org/jetbrains/tfsIntegration/tfvc/RestTfvcCheckinService.java");
    String change = source("src/main/java/org/jetbrains/tfsIntegration/tfvc/RestTfvcCheckinChange.java");
    String witClient = source("src/main/java/org/jetbrains/tfsIntegration/wit/WitClient.java");
    String restWitClient = source("src/main/java/org/jetbrains/tfsIntegration/wit/RestWitClient.java");

    assertContains(environment, "sourceOwnedPendingAdds(files)",
        "environment should detect source-owned pending-add rows before check-in");
    assertContains(environment, "commitSourceOwnedPendingAdds",
        "environment should have a dedicated REST pending-add check-in path");
    assertContains(environment, "RestTfvcPendingAddStore.find",
        "pending-add detection should use workspace-qualified marker lookup");
    assertContains(environment, "WorkstationHelper.processByWorkspacesWithExplicitMappings(files, false, this.myVcs.getProject()",
        "source-owned REST check-in should group selected files through explicit mappings on clean machines");
    assertContains(environment, "final List<FilePath> orphanPaths = WorkstationHelper.processByWorkspacesWithExplicitMappings",
        "source-owned REST check-in should preserve unmapped selected files as unsupported");
    assertContains(environment, "orphanCheckin.unsupportedSelectedFiles.add(orphanPath.getPresentableUrl())",
        "source-owned REST check-in should refuse files outside explicit mappings instead of falling through silently");
    assertContains(environment, "RestTfvcCheckinChange.add",
        "environment should build REST add changes from stored pending-add server paths");
    assertContains(environment, "RestTfvcCheckinChange.edit",
        "environment should build REST edit changes for mixed source-owned add/edit check-in");
    assertContains(environment, "sourceOwnedAddEncoding(pendingAdd)",
        "environment should pass local file encoding metadata for REST pending-add check-in");
    assertContains(environment, "sourceOwnedEditEncoding(pendingEdit)",
        "environment should preserve or derive encoding metadata for REST edit check-in");
    assertContains(environment, "localContentHasSameTextInEncodings",
        "environment should not preserve stale server encoding merely because local bytes can decode with it");
    assertContains(environment, "pendingEdit.serverEncoding = TfvcEncoding.positiveOrUnknown(latest.item.getEncoding())",
        "environment should capture latest server encoding during REST edit preflight");
    assertContains(environment, "localPath.getCharset(this.myVcs.getProject())",
        "environment should use IntelliJ file charset metadata for new REST adds");
    assertContains(environment, "pendingChange.getVer()",
        "environment should require the pending edit base version before REST mutation");
    assertContains(environment, "selectedEditBaseVersions(changes)",
        "environment should extract trusted base versions from selected IntelliJ edit changes");
    assertContains(environment, "commitSourceOwnedEditOnly",
        "environment should route edit-only local-workspace commits through source-owned REST when base versions are available");
    assertContains(environment, "tfsRevisionValue(beforeRevision.getRevisionNumber())",
        "environment should use the selected TFS before revision as edit base version");
    assertContains(environment, "selectedEditBaseVersions.get(localPathKey(path.getLocalPath()))",
        "environment should use selected edit base versions when no legacy pending change exists");
    assertNotContains(environment, "requires at least one source-owned local-workspace pending-add file",
        "source-owned REST check-in should no longer require pending-add when safe edit-only candidates exist");
    assertContains(environment, "preflightSourceOwnedRestCheckin",
        "environment should preflight source-owned REST add/edit check-in before mutation");
    assertContains(environment, "TfvcVersionDescriptor.latest()",
        "environment should query latest server item versions during preflight");
    assertContains(environment, "latest.item.getVersion() != pendingEdit.baseVersion",
        "environment should detect stale edited files before REST mutation");
    assertContains(environment, "recoverOutdatedEdit",
        "environment should attempt REST-only stale edit recovery before refusing the current check-in");
    assertContains(environment, "client.getItemContent(serverPath, TfvcVersionDescriptor.changeset(version))",
        "environment should download concrete base/latest TFVC content versions for stale edit recovery");
    assertContains(environment, "ByteLineThreeWayMerge.canAutoMerge(baseContent, localContent, latestContent)",
        "environment should auto-merge non-conflicting stale edit changes before opening manual merge UI");
    assertOrder(environment,
        "ByteLineThreeWayMerge.merge(baseContent, localContent, latestContent)",
        "showOutdatedEditMergeDialog",
        "environment should use manual stale edit merge UI only after auto-merge cannot resolve the file");
    assertContains(environment, "new DialogContentMerger().mergeContent",
        "environment should open IntelliJ merge UI for non-trivial stale edit merges");
    assertNotContains(environment, "triplet.initialResultContent",
        "environment stale edit merge UI should not replace IntelliJ's base input with local content");
    assertOrder(environment,
        "VcsException restoreError = writeRecoveredLocalContent(pendingEdit, localContent)",
        "return mergeError",
        "environment stale edit merge UI should restore original local bytes before returning cancel/error");
    assertContains(environment, "SOURCE_OWNED_MERGED_EDIT_BASES",
        "environment should remember the latest merged base version for the next check-in attempt");
    assertContains(environment, "recordSourceOwnedMergedEditBaseContent",
        "environment should persist latest-base marker after stale edit recovery merge");
    assertContains(environment, "RestTfvcVerifiedLocalVersionStore.recordVerifiedBaseContent",
        "environment should keep server-merged lines out of local diff after stale edit recovery merge");
    assertContains(environment, "OUTDATED_SERVER_CONTENT_MERGED_MESSAGE",
        "environment should stop the current check-in after stale edit recovery with a user-visible retry message");
    assertContains(environment, "builder.addWorkItemId",
        "environment should associate selected work items through the REST changeset payload");
    assertContains(environment, "validateRestAssociatedWorkItems",
        "environment should validate REST-associated work item ids before mutation");
    assertContains(environment, "parameters.getServers().contains(server)",
        "environment should verify check-in validation state belongs to the target server before mutation");
    assertContains(environment, "does not include the target server",
        "environment should refuse source-owned check-in when validation state is for another server");
    assertContains(environment, "linkRestWorkItemsAfterSourceOwnedCheckin",
        "environment should link selected work items after REST changeset creation");
    assertContains(environment, "verifyRestChangesetCreated",
        "environment should verify a REST-created changeset before reporting source-owned check-in success");
    assertContains(environment, "client.getChangeset",
        "environment should read back the REST-created changeset id before clearing local markers");
    assertContains(environment, "formatRestCheckinSuccess",
        "environment should report the verified changeset target to the user");
    assertContains(environment, "REST TFVC check-in created and verified",
        "environment should write safe redacted diagnostics for successful REST check-in");
    assertContains(environment, "PluginWitClientFactory",
        "environment should use source-owned WIT REST client creation for work item links");
    assertContains(environment, "witClient.linkChangeset",
        "environment should create WIT ArtifactLink relations after REST changeset creation");
    assertContains(environment, "Work Item links were not created",
        "environment should report honest link failures after successful changeset creation");
    assertContains(environment, "RestTfvcPendingAddStore.remove",
        "environment should clear pending-add markers only after REST success");
    assertContains(environment, "feedback.add(linkError.getMessage())",
        "environment should report post-create WIT link failures without turning an already-created changeset into fake check-in failure");
    assertNotContains(environment, "errors.addAll(linkErrors)",
        "environment should not report a verified changeset as commit failure only because post-create WIT linking failed");
    assertContains(environment, "PluginTfvcClientFactory",
        "environment should use source-owned REST client creation for pending-add check-in");
    assertContains(environment, "if (!gate.shouldExecuteLive())",
        "source-owned REST check-in should fail closed unless the live feature gate allows mutation");
    assertContains(environment, "REST TFVC source-owned add/edit check-in is disabled",
        "source-owned REST check-in should report disabled-gate refusal without creating a changeset");
    assertContains(environment, "No pending TFS changes were found for the selected files",
        "legacy check-in path should not silently report success when no pending server changes were found");
    assertContains(environment, "TFS check-in completed without server failures, but no changeset id was returned",
        "legacy check-in path should not report success without a server changeset id");
    assertNotContains(environment, "pending-add files is intentionally blocked",
        "source-owned pending-add check-in should no longer be hard-blocked");
    assertNotContains(environment, "Commit added files separately from edits",
        "source-owned pending-add check-in should no longer require add-only commits");
    assertNotContains(environment, "pending-add check-in does not support work item actions yet",
        "source-owned pending-add check-in should no longer reject selected work items before REST create");
    assertNotContains(environment, "createChangeset",
        "environment should not call REST createChangeset directly");

    assertOrder(environment, "sourceOwnedPendingAdds(files)", "RestTfvcIdeCheckinDryRun.runIfEnabled",
        "source-owned pending-add path should run before generic dry-run interception");
    assertOrder(environment, "sourceOwnedPendingRemoves(files)", "RestTfvcIdeCheckinDryRun.runIfEnabled",
        "source-owned pending-remove refusal should run before generic dry-run interception");
    assertOrder(environment, "commitSourceOwnedEditOnly", "RestTfvcIdeCheckinDryRun.runIfEnabled",
        "source-owned edit-only REST path should run before generic dry-run interception");
    assertOrder(environment, "RestTfvcIdeCheckinDryRun.runIfEnabled", "WorkstationHelper.processByWorkspaces(files",
        "generic REST dry-run should still run before legacy check-in");
    assertOrder(environment, "if (!gate.shouldExecuteLive())",
        "VcsException saveError = saveAllDocumentsForCheckin(\n         this.myVcs.getProject(),\n         sourceOwnedRestCheckinLocalPaths(restCheckin))",
        "source-owned REST gate refusal should not save local documents or read check-in bytes");
    assertOrder(environment, "preflightSourceOwnedRestCheckin(restCheckin, client, progressIndicator)",
        "RestTfvcCheckinRequest request = buildSourceOwnedRestCheckinRequest",
        "REST check-in request should be built only after stale recovery preflight completes");
    assertOrder(environment, "validateSourceOwnedPendingAddCheckinState", "RestTfvcCheckinService(client).checkin",
        "target-server and validation-state checks should run before REST mutation");
    assertOrder(environment, "RestTfvcCheckinService(client).checkin", "RestTfvcPendingAddStore.remove",
        "pending-add markers should be removed only after REST service returns success");
    assertOrder(environment, "RestTfvcCheckinService(client).checkin", "verifyRestChangesetCreated",
        "REST changeset verification should run immediately after create success");
    assertOrder(environment, "verifyRestChangesetCreated", "RestTfvcPendingAddStore.remove",
        "pending-add markers should be removed only after created changeset read-back succeeds");
    assertOrder(environment, "RestTfvcPendingAddStore.remove", "linkRestWorkItemsAfterSourceOwnedCheckin",
        "created changesets should clear local pending-add markers before optional WIT link failures are reported");

    assertContains(service, "builder.addBase64",
        "REST check-in service should map added files to byte-safe TFVC add changes");
    assertContains(service, "TfvcEncoding.canDecode(bytes, change.getEncoding())",
        "REST check-in service should validate bytes against the selected TFVC encoding instead of UTF-8 only");
    assertNotContains(service, "supports UTF-8 text files only",
        "REST check-in service should not hard-code UTF-8-only payload validation");
    assertContains(change, "RestTfvcCheckinChange add",
        "REST check-in change should expose a supported add factory");
    assertContains(witClient, "linkChangeset",
        "WIT client should expose source-owned changeset linking");
    assertContains(restWitClient, "application/json-patch+json",
        "REST WIT client should use JSON Patch for work item relation updates");
    assertContains(restWitClient, "vstfs:///VersionControl/Changeset/",
        "REST WIT client should link the TFVC changeset artifact URI");
    assertContains(restWitClient, "\"ArtifactLink\"",
        "REST WIT client should add an ArtifactLink relation");
    assertNotContains(restWitClient, "updateWorkItemsAfterCheckin",
        "REST WIT client must not call legacy work item update mutation");
    assertNotContains(restWitClient, "TfsRequestManager",
        "REST WIT client must not use SOAP request manager");

    System.out.println("All REST TFVC pending-add check-in environment source tests passed");
  }

  private static String source(String path) throws IOException {
    return new String(Files.readAllBytes(Path.of(path)), StandardCharsets.UTF_8);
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
