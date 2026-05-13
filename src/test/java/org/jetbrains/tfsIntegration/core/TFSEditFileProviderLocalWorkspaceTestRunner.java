package org.jetbrains.tfsIntegration.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class TFSEditFileProviderLocalWorkspaceTestRunner {
  private TFSEditFileProviderLocalWorkspaceTestRunner() {
  }

  public static void main(String[] args) throws IOException {
    String editProvider = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSEditFileProvider.java");
    String localBranch = substring(editProvider, "if (workspace.isLocal())", "ResultWithFailures<GetOperation> processResult");

    assertContains(editProvider, "processByWorkspacesWithExplicitMappings(TfsFileUtil.getFilePaths(files), false",
        "edit provider should use explicit local mappings on clean machines");
    assertContains(editProvider, "workspace.isLocal()",
        "edit provider should detect local workspaces before legacy checkout");
    assertContains(editProvider, "makeLocalWorkspaceFilesWritable(paths, refreshPaths, errors)",
        "local workspace edit should use the local writable branch");
    assertContains(editProvider, "TfsFileUtil.setReadOnly(makeWritable, false)",
        "local workspace edit should clear the read-only attribute locally");
    assertContains(editProvider, "TfsPostUpdateRefresh.refreshLocalChangeFiles(this.myProject, refreshPaths)",
        "interactive edit provider should trigger exact Local Changes refresh immediately after changing file attributes");
    assertNotContains(editProvider, "TfsPostUpdateRefresh.scheduleLocalChangeFiles(this.myProject, refreshPaths)",
        "interactive edit provider should not delay Local Changes refresh through the coalesced scheduler");
    assertContains(editProvider, "Make file(s) writable for editing?",
        "read-only integration prompt should not promise server checkout for local workspaces");
    assertNotContains(editProvider, "Perform a checkout?",
        "read-only integration prompt should not use checkout-only wording");
    assertOrder(editProvider,
        "workspace.isLocal()",
        "workspace.getServer().getVCS().checkoutForEdit",
        "local workspace guard must run before SOAP-backed checkoutForEdit");

    assertNotContains(localBranch, "checkoutForEdit",
        "local workspace branch must not call SOAP checkoutForEdit");
    assertNotContains(localBranch, "pendChanges",
        "local workspace branch must not call SOAP pendChanges");
    assertNotContains(localBranch, "RequestType.Edit",
        "local workspace branch must not create legacy pending-edit requests");
    assertNotContains(localBranch, "tf.exe",
        "local workspace branch must not depend on command-line tf.exe");

    System.out.println("All TFS edit provider local workspace tests passed");
  }

  private static String source(String path) throws IOException {
    return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
  }

  private static String substring(String text, String start, String end) {
    int startIndex = text.indexOf(start);
    int endIndex = text.indexOf(end);
    if (startIndex < 0 || endIndex < 0 || startIndex >= endIndex) {
      throw new AssertionError("Unable to isolate expected source slice from <" + start + "> to <" + end + ">");
    }
    return text.substring(startIndex, endIndex);
  }

  private static void assertContains(String text, String expected, String message) {
    if (!text.contains(expected)) {
      throw new AssertionError(message + ": missing <" + expected + ">");
    }
  }

  private static void assertNotContains(String text, String forbidden, String message) {
    if (text.contains(forbidden)) {
      throw new AssertionError(message + ": unexpected <" + forbidden + ">");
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
