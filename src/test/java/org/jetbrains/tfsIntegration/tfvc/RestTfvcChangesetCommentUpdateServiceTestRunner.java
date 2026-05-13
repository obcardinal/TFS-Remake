package org.jetbrains.tfsIntegration.tfvc;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public final class RestTfvcChangesetCommentUpdateServiceTestRunner {
  private final List<String> failures = new ArrayList<String>();

  public static void main(String[] args) throws Exception {
    RestTfvcChangesetCommentUpdateServiceTestRunner runner =
        new RestTfvcChangesetCommentUpdateServiceTestRunner();
    runner.run();
  }

  private void run() throws Exception {
    testSuccessUpdatesCommentThroughClientOnly();
    testEmptyCommentIsAllowed();
    testLongCommentIsRejectedBeforeMutation();
    testUnsupportedEndpointIsReported();
    testAuthAndPermissionFailuresAreMappedAndRedacted();
    testCompositeClientDoesNotFallbackForCommentUpdate();
    testSelectedPathHasNoSdkSoapOrContentMarkers();

    if (!failures.isEmpty()) {
      for (String failure : failures) {
        System.err.println(failure);
      }
      throw new AssertionError(failures.size() + " changeset comment update tests failed");
    }
    System.out.println("All REST changeset comment update tests passed");
  }

  private void testSuccessUpdatesCommentThroughClientOnly() {
    CapturingClient client = new CapturingClient(success(42, "new comment"));
    RestTfvcChangesetCommentUpdateResult result =
        new RestTfvcChangesetCommentUpdateService(client).updateComment(42, "new comment");
    assertEquals(RestTfvcChangesetCommentUpdateResult.Kind.SUCCESS, result.getKind(), "success kind");
    assertEquals("new comment", result.getUpdatedComment(), "success comment");
    assertEquals(1, client.updateCalls, "update calls");
    assertEquals(42, client.lastChangesetId, "update changeset id");
    assertEquals("new comment", client.lastComment, "update comment");
    assertEquals(0, client.createCalls, "createChangeset must not be called");
  }

  private void testEmptyCommentIsAllowed() {
    CapturingClient client = new CapturingClient(success(43, ""));
    RestTfvcChangesetCommentUpdateResult result =
        new RestTfvcChangesetCommentUpdateService(client).updateComment(43, "");
    assertEquals(RestTfvcChangesetCommentUpdateResult.Kind.SUCCESS, result.getKind(), "empty kind");
    assertEquals("", result.getUpdatedComment(), "empty comment");
    assertEquals(1, client.updateCalls, "empty update call");
  }

  private void testLongCommentIsRejectedBeforeMutation() {
    CapturingClient client = new CapturingClient(success(44, "unused"));
    StringBuilder builder = new StringBuilder();
    for (int i = 0; i < RestTfvcChangesetCommentUpdateService.MAX_COMMENT_LENGTH + 1; i++) {
      builder.append('x');
    }
    RestTfvcChangesetCommentUpdateResult result =
        new RestTfvcChangesetCommentUpdateService(client).updateComment(44, builder.toString());
    assertEquals(RestTfvcChangesetCommentUpdateResult.Kind.INVALID_INPUT, result.getKind(), "long comment kind");
    assertEquals(0, client.updateCalls, "long comment update calls");
  }

  private void testUnsupportedEndpointIsReported() {
    CapturingClient client = new CapturingClient(null);
    client.failure = new TfvcUnsupportedOperationException(
        "TFVC changeset comment update REST endpoint is not supported by this server.");
    RestTfvcChangesetCommentUpdateResult result =
        new RestTfvcChangesetCommentUpdateService(client).updateComment(45, "new comment");
    assertEquals(RestTfvcChangesetCommentUpdateResult.Kind.UNSUPPORTED, result.getKind(), "unsupported kind");
    assertContains(result.getMessage(), "not supported", "unsupported message");
  }

  private void testAuthAndPermissionFailuresAreMappedAndRedacted() {
    CapturingClient auth = new CapturingClient(null);
    auth.failure = new TfvcHttpException(
        401,
        URI.create("https://user:secret@example.invalid/_apis/tfvc/changesets/46?token=secret"),
        "{\"message\":\"Authorization: Bearer abc password=hunter2\"}");
    RestTfvcChangesetCommentUpdateResult authResult =
        new RestTfvcChangesetCommentUpdateService(auth).updateComment(46, "new comment");
    assertEquals(RestTfvcChangesetCommentUpdateResult.Kind.AUTHENTICATION_FAILED, authResult.getKind(), "auth kind");
    assertTrue(!authResult.getDiagnostic().contains("abc"), "auth diagnostic redacts bearer token");
    assertTrue(!authResult.getDiagnostic().contains("hunter2"), "auth diagnostic redacts password");

    CapturingClient permission = new CapturingClient(null);
    permission.failure = new TfvcHttpException(
        403,
        URI.create("https://example.invalid/_apis/tfvc/changesets/47"),
        "{\"message\":\"denied token=secret\"}");
    RestTfvcChangesetCommentUpdateResult permissionResult =
        new RestTfvcChangesetCommentUpdateService(permission).updateComment(47, "new comment");
    assertEquals(RestTfvcChangesetCommentUpdateResult.Kind.PERMISSION_DENIED, permissionResult.getKind(),
        "permission kind");
    assertTrue(!permissionResult.getDiagnostic().contains("secret"), "permission diagnostic redacts token");
  }

  private void testCompositeClientDoesNotFallbackForCommentUpdate() {
    CapturingClient primary = new CapturingClient(success(48, "primary"));
    FailingFallbackClient fallback = new FailingFallbackClient();
    CompositeTfvcClient composite = new CompositeTfvcClient(primary, fallback);
    RestTfvcChangesetCommentUpdateResult result =
        new RestTfvcChangesetCommentUpdateService(composite).updateComment(48, "primary");
    assertEquals(RestTfvcChangesetCommentUpdateResult.Kind.SUCCESS, result.getKind(), "composite kind");
    assertEquals(1, primary.updateCalls, "primary update calls");
    assertEquals(0, fallback.fallbackCalls, "fallback update calls");
  }

  private void testSelectedPathHasNoSdkSoapOrContentMarkers() throws IOException {
    String[] paths = new String[] {
        "src/main/java/org/jetbrains/tfsIntegration/actions/RestEditChangesetCommentAction.java",
        "src/main/java/org/jetbrains/tfsIntegration/tfvc/RestTfvcChangesetCommentUpdateService.java",
        "src/main/java/org/jetbrains/tfsIntegration/tfvc/RestTfvcChangesetCommentUpdateResult.java",
        "src/main/java/org/jetbrains/tfsIntegration/ui/RestChangesetCommentEditDialog.java"
    };
    String[] forbidden = new String[] {
        "com.microsoft.tfs",
        "com.microsoft.schemas.teamfoundation",
        "VersionControlServer",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "Workstation",
        "WorkstationHelper",
        "tf.exe",
        "createChangeset",
        "getItemContent",
        "downloadItem",
        "TFSContentRevision",
        "UndoPendingChanges",
        "TFSRollbackEnvironment",
        "TFSCheckinEnvironment"
    };
    for (String pathText : paths) {
      String text = Files.readString(Path.of(pathText));
      for (String marker : forbidden) {
        assertTrue(!text.contains(marker), pathText + " contains forbidden marker " + marker);
      }
    }
  }

  private static TfvcChangeset success(int changesetId, String comment) {
    return new TfvcChangeset(
        new TfvcChangesetRef(changesetId, comment, Instant.parse("2026-04-28T00:00:00Z"), null, null, null),
        new ArrayList<TfvcChange>(),
        false);
  }

  private void assertContains(String value, String expected, String message) {
    if (value == null || !value.contains(expected)) {
      failures.add(message + ": expected substring [" + expected + "] in [" + value + "]");
    }
  }

  private void assertEquals(Object expected, Object actual, String message) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      failures.add(message + ": expected=[" + expected + "] actual=[" + actual + "]");
    }
  }

  private void assertTrue(boolean condition, String message) {
    if (!condition) {
      failures.add(message);
    }
  }

  private static class EmptyClient implements TfvcClient {
    @Override
    public TfvcItem getItem(String path, TfvcVersionDescriptor version, boolean includeContent) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public byte[] getItemContent(String path, TfvcVersionDescriptor version) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public Page<TfvcItem> listItems(String scopePath, String recursionLevel, TfvcVersionDescriptor version, PageRequest page)
        throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public List<TfvcItem> getItemsBatch(List<String> paths, TfvcVersionDescriptor version) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public Page<TfvcChangesetRef> listChangesets(TfvcChangesetQuery query, PageRequest page) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public TfvcChangeset getChangeset(int changesetId, int maxChangeCount, boolean includeWorkItems,
                                      boolean includeSourceRename) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public Page<TfvcChange> getChangesetChanges(int changesetId, PageRequest page) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public TfvcChangeset createChangeset(TfvcChangesetCreateRequest request) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public Page<TfvcShelveset> listShelvesets(String name, String owner, PageRequest page) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public Page<TfvcLabel> listLabels(String labelScope, String name, String owner, PageRequest page)
        throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public Page<TfvcItem> getLabelItems(String labelId, PageRequest page) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public List<TfvcBranch> getBranches(String scopePath, boolean includeDeleted) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public TfvcShelveset getShelveset(String shelvesetId, boolean includeDetails, boolean includeWorkItems,
                                      int maxChangeCount) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public Page<TfvcChange> getShelvesetChanges(String shelvesetId, PageRequest page) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public List<TfvcWorkItem> getShelvesetWorkItems(String shelvesetId) throws TfvcException {
      throw new TfvcUnsupportedOperationException("unsupported");
    }

    @Override
    public TfvcCapabilities getCapabilities() {
      return TfvcCapabilities.restDefaults();
    }
  }

  private static final class CapturingClient extends EmptyClient {
    private final TfvcChangeset result;
    private Exception failure;
    private int updateCalls;
    private int createCalls;
    private int lastChangesetId;
    private String lastComment;

    private CapturingClient(TfvcChangeset result) {
      this.result = result;
    }

    @Override
    public TfvcChangeset updateChangesetComment(int changesetId, String comment)
        throws IOException, InterruptedException, TfvcException {
      updateCalls++;
      lastChangesetId = changesetId;
      lastComment = comment;
      if (failure instanceof IOException) {
        throw (IOException)failure;
      }
      if (failure instanceof InterruptedException) {
        throw (InterruptedException)failure;
      }
      if (failure instanceof TfvcException) {
        throw (TfvcException)failure;
      }
      return result;
    }

    @Override
    public TfvcChangeset createChangeset(TfvcChangesetCreateRequest request) {
      createCalls++;
      throw new AssertionError("createChangeset must not be called for comment update");
    }
  }

  private static final class FailingFallbackClient extends EmptyClient implements LegacyTfvcFallbackAdapter {
    private int fallbackCalls;

    @Override
    public TfvcItem getItem(String path, TfvcVersionDescriptor version, boolean includeContent) {
      fallbackCalls++;
      throw new AssertionError("fallback must not be used for comment update");
    }

    @Override
    public String fallbackReason() {
      return "legacy fallback disabled";
    }
  }
}
