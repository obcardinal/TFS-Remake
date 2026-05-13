package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.openapi.progress.ProcessCanceledException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.jetbrains.tfsIntegration.core.configuration.Credentials;
import org.jetbrains.tfsIntegration.core.tfs.modern.EntraOAuthCredentials;
import org.jetbrains.tfsIntegration.core.tfs.modern.EntraOAuthTokenSet;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcChangesetCommentUpdateResult;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcChangesetCommentUpdateService;

public final class LegacySoapTfvcChangesetCommentUpdateServiceTestRunner {
  private final List<String> failures = new ArrayList<String>();

  public static void main(String[] args) throws Exception {
    LegacySoapTfvcChangesetCommentUpdateServiceTestRunner runner =
        new LegacySoapTfvcChangesetCommentUpdateServiceTestRunner();
    runner.run();
  }

  private void run() throws Exception {
    testSuccessUsesExecutorAndReturnsLegacyMessage();
    testInvalidInputRejectedBeforeExecutor();
    testLongCommentRejectedBeforeExecutor();
    testFailureIsRedacted();
    testCancellationIsRethrown();
    testLegacyFallbackPolicyRejectsEntraCredentialsOnly();
    testSelectedPathMarkers();

    if (!failures.isEmpty()) {
      for (String failure : failures) {
        System.err.println(failure);
      }
      throw new AssertionError(failures.size() + " legacy SOAP changeset comment update tests failed");
    }
    System.out.println("All legacy SOAP changeset comment update tests passed");
  }

  private void testSuccessUsesExecutorAndReturnsLegacyMessage() throws Exception {
    CapturingExecutor executor = new CapturingExecutor();
    RestTfvcChangesetCommentUpdateResult result = service(executor).updateComment(null, 42, "new comment");
    assertEquals(RestTfvcChangesetCommentUpdateResult.Kind.SUCCESS, result.getKind(), "legacy success kind");
    assertEquals("new comment", result.getUpdatedComment(), "legacy success comment");
    assertContains(result.getMessage(), "legacy TFVC SOAP", "legacy success message");
    assertEquals(1, executor.calls, "legacy executor calls");
    assertEquals(42, executor.changesetId, "legacy changeset id");
    assertEquals("new comment", executor.comment, "legacy comment");
  }

  private void testInvalidInputRejectedBeforeExecutor() throws Exception {
    CapturingExecutor executor = new CapturingExecutor();
    RestTfvcChangesetCommentUpdateResult result = service(executor).updateComment(null, 0, "new comment");
    assertEquals(RestTfvcChangesetCommentUpdateResult.Kind.INVALID_INPUT, result.getKind(), "invalid kind");
    assertEquals(0, executor.calls, "invalid executor calls");
  }

  private void testLongCommentRejectedBeforeExecutor() throws Exception {
    CapturingExecutor executor = new CapturingExecutor();
    StringBuilder comment = new StringBuilder();
    for (int i = 0; i < RestTfvcChangesetCommentUpdateService.MAX_COMMENT_LENGTH + 1; i++) {
      comment.append('x');
    }
    RestTfvcChangesetCommentUpdateResult result = service(executor).updateComment(null, 42, comment.toString());
    assertEquals(RestTfvcChangesetCommentUpdateResult.Kind.INVALID_INPUT, result.getKind(), "long kind");
    assertEquals(0, executor.calls, "long executor calls");
  }

  private void testFailureIsRedacted() throws Exception {
    CapturingExecutor executor = new CapturingExecutor();
    executor.failure = new TfsException("failed password=secret-token");
    RestTfvcChangesetCommentUpdateResult result = service(executor).updateComment(null, 42, "new comment");
    assertEquals(RestTfvcChangesetCommentUpdateResult.Kind.FAILED, result.getKind(), "failure kind");
    assertContains(result.getMessage(), "Legacy TFVC SOAP", "failure message");
    assertNotContains(result.getMessage(), "secret-token", "message redaction");
    assertNotContains(String.valueOf(result.getDiagnostic()), "secret-token", "diagnostic redaction");
  }

  private void testCancellationIsRethrown() throws Exception {
    CapturingExecutor executor = new CapturingExecutor();
    executor.runtime = new ProcessCanceledException();
    try {
      service(executor).updateComment(null, 42, "new comment");
      fail("ProcessCanceledException should be rethrown");
    } catch (ProcessCanceledException expected) {
      // expected
    }
  }

  private void testLegacyFallbackPolicyRejectsEntraCredentialsOnly() {
    assertTrue(LegacySoapTfvcChangesetCommentUpdateService.canUseLegacySoapFallback((Credentials)null),
        "null credentials should keep legacy fallback available");
    assertTrue(LegacySoapTfvcChangesetCommentUpdateService.canUseLegacySoapFallback(
            new Credentials("DOMAIN\\user", "PAT_TEST_VALUE", true, Credentials.Type.Alternate)),
        "alternate/PAT credentials should keep legacy fallback available");
    assertTrue(!LegacySoapTfvcChangesetCommentUpdateService.canUseLegacySoapFallback(
            EntraOAuthCredentials.create(new EntraOAuthTokenSet(
                EntraOAuthTokenSet.DEFAULT_TENANT,
                "CLIENT_ID_TEST_VALUE",
                EntraOAuthTokenSet.DEFAULT_SCOPE,
                "ENTRA_ACCESS_TOKEN_TEST_VALUE",
                "ENTRA_REFRESH_TOKEN_TEST_VALUE",
                System.currentTimeMillis() / 1000L + 3600L,
                "user@example.invalid"))),
        "Microsoft Entra credentials should block legacy SOAP fallback");
  }

  private void testSelectedPathMarkers() throws Exception {
    Path source = Path.of("src/main/java/org/jetbrains/tfsIntegration/core/tfs/LegacySoapTfvcChangesetCommentUpdateService.java");
    String text = Files.readString(source);
    assertContains(text, "UpdateChangeset", "legacy service should use the generated UpdateChangeset operation");
    assertContains(text, "updateChangeset", "legacy service should call the SOAP updateChangeset operation");
    assertContains(text, "TfsRequestManager.executeRequest", "legacy service should use existing credential/request flow");
    assertNotContains(text, "com.microsoft.tfs.core", "no Microsoft TFS SDK core import");
    assertNotContains(text, "tf.exe", "no tf.exe");
    assertNotContains(text, "createChangeset", "no changeset create");
    assertNotContains(text, "downloadItem", "no content download");
    assertNotContains(text, "TFSRollbackEnvironment", "no rollback environment");
    assertNotContains(text, "TFSCheckinEnvironment", "no check-in environment");
    assertNotContains(text, "Workstation.getInstance", "no workstation lookup");
  }

  private static LegacySoapTfvcChangesetCommentUpdateService service(CapturingExecutor executor) throws Exception {
    return new LegacySoapTfvcChangesetCommentUpdateService(new URI("https://dev.azure.com/example/"), executor);
  }

  private void assertEquals(Object expected, Object actual, String label) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      failures.add(label + ": expected <" + expected + "> but was <" + actual + ">");
    }
  }

  private void assertContains(String text, String expected, String label) {
    if (text == null || !text.contains(expected)) {
      failures.add(label + ": expected to contain <" + expected + "> in <" + text + ">");
    }
  }

  private void assertNotContains(String text, String forbidden, String label) {
    if (text != null && text.contains(forbidden)) {
      failures.add(label + ": expected not to contain <" + forbidden + "> in <" + text + ">");
    }
  }

  private void assertTrue(boolean condition, String label) {
    if (!condition) {
      failures.add(label);
    }
  }

  private void fail(String message) {
    failures.add(message);
  }

  private static final class CapturingExecutor implements LegacySoapTfvcChangesetCommentUpdateService.Executor {
    private int calls;
    private int changesetId;
    private String comment;
    private TfsException failure;
    private RuntimeException runtime;

    @Override
    public void updateComment(URI serverUri, Object projectOrComponent, int changesetId, String comment)
        throws TfsException {
      calls++;
      this.changesetId = changesetId;
      this.comment = comment;
      if (runtime != null) {
        throw runtime;
      }
      if (failure != null) {
        throw failure;
      }
    }
  }
}
