package org.jetbrains.tfsIntegration.tfvc;

import java.io.IOException;
import java.util.Objects;

public final class RestTfvcChangesetCommentUpdateService {
  public static final int MAX_COMMENT_LENGTH = 4000;

  private final TfvcClient client;

  public RestTfvcChangesetCommentUpdateService(TfvcClient client) {
    this.client = Objects.requireNonNull(client, "client");
  }

  public RestTfvcChangesetCommentUpdateResult updateComment(int changesetId, String comment) {
    if (changesetId <= 0) {
      return RestTfvcChangesetCommentUpdateResult.invalidInput(
          changesetId,
          "Invalid TFVC changeset number specified.");
    }
    String safeComment = comment == null ? "" : comment;
    if (safeComment.length() > MAX_COMMENT_LENGTH) {
      return RestTfvcChangesetCommentUpdateResult.invalidInput(
          changesetId,
          "TFVC changeset comment is too long. Maximum supported length is "
              + MAX_COMMENT_LENGTH + " characters.");
    }

    try {
      TfvcChangeset changeset = client.updateChangesetComment(changesetId, safeComment);
      String updatedComment = changeset.getComment() == null ? safeComment : changeset.getComment();
      return RestTfvcChangesetCommentUpdateResult.success(changesetId, updatedComment);
    } catch (TfvcUnsupportedOperationException e) {
      return RestTfvcChangesetCommentUpdateResult.unsupported(
          changesetId,
          e.getMessage(),
          e.getMessage());
    } catch (TfvcHttpException e) {
      if (e.getStatusCode() == 401) {
        return RestTfvcChangesetCommentUpdateResult.authFailed(changesetId, e.getResponseBody());
      }
      if (e.getStatusCode() == 403) {
        return RestTfvcChangesetCommentUpdateResult.permissionDenied(changesetId, e.getResponseBody());
      }
      if (e.getStatusCode() == 404) {
        return RestTfvcChangesetCommentUpdateResult.notFound(changesetId, e.getResponseBody());
      }
      return RestTfvcChangesetCommentUpdateResult.failed(
          changesetId,
          "TFVC changeset comment update failed: " + SecretRedactor.redact(e.getMessage()),
          e.getResponseBody());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return RestTfvcChangesetCommentUpdateResult.failed(
          changesetId,
          "TFVC changeset comment update was interrupted.",
          e.getMessage());
    } catch (IOException | TfvcException | RuntimeException e) {
      return RestTfvcChangesetCommentUpdateResult.failed(
          changesetId,
          "TFVC changeset comment update failed: " + SecretRedactor.redact(e.getMessage()),
          e.getMessage());
    }
  }
}
