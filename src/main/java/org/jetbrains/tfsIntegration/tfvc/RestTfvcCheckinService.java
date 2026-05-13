package org.jetbrains.tfsIntegration.tfvc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

public final class RestTfvcCheckinService {
  private static final long MAX_INLINE_TEXT_BYTES = 1024L * 1024L;

  private final TfvcClient client;

  public RestTfvcCheckinService(TfvcClient client) {
    this.client = Objects.requireNonNull(client, "client");
  }

  public RestTfvcCheckinResult checkin(RestTfvcCheckinRequest request) {
    if (request == null) {
      return RestTfvcCheckinResult.validationError("REST TFVC check-in request is missing.");
    }
    if (request.getChanges().isEmpty()) {
      return RestTfvcCheckinResult.empty("REST TFVC check-in requires at least one file change.");
    }

    TfvcChangesetCreateRequest.Builder builder = TfvcChangesetCreateRequest.builder(request.getComment());
    for (Integer workItemId : request.getWorkItemIds()) {
      builder.addWorkItem(workItemId.intValue());
    }
    for (RestTfvcCheckinChange change : request.getChanges()) {
      RestTfvcCheckinResult validation = appendChange(builder, change);
      if (validation != null) {
        return validation;
      }
    }

    try {
      TfvcChangeset changeset = client.createChangeset(builder.build());
      if (changeset.getChangesetId() <= 0) {
        return RestTfvcCheckinResult.failed(
            "REST TFVC changeset create returned no changeset id.",
            "REST create response did not contain a positive changeset id.");
      }
      return RestTfvcCheckinResult.success(changeset);
    } catch (TfvcHttpException e) {
      if (e.getStatusCode() == 401) {
        return RestTfvcCheckinResult.authenticationFailed("REST TFVC check-in failed with HTTP 401.", e.getMessage());
      }
      if (e.getStatusCode() == 403) {
        return RestTfvcCheckinResult.permissionDenied("REST TFVC check-in failed with HTTP 403.", e.getMessage());
      }
      if (e.getStatusCode() == 404) {
        return RestTfvcCheckinResult.notFound("REST TFVC check-in returned HTTP 404.", e.getMessage());
      }
      return RestTfvcCheckinResult.failed("REST TFVC check-in failed with HTTP " + e.getStatusCode() + ".", e.getMessage());
    } catch (TfvcUnsupportedOperationException e) {
      return RestTfvcCheckinResult.unsupported("REST TFVC changeset create is not supported by this server.", e.getMessage());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return RestTfvcCheckinResult.failed("REST TFVC check-in was interrupted.", e.getMessage());
    } catch (IOException e) {
      return RestTfvcCheckinResult.failed("REST TFVC check-in failed while contacting the server.", e.getMessage());
    } catch (TfvcException e) {
      return RestTfvcCheckinResult.failed("REST TFVC check-in failed.", e.getMessage());
    }
  }

  private RestTfvcCheckinResult appendChange(TfvcChangesetCreateRequest.Builder builder, RestTfvcCheckinChange change) {
    if (change.getKind() != RestTfvcCheckinChange.Kind.EDIT
        && change.getKind() != RestTfvcCheckinChange.Kind.ADD
        && change.getKind() != RestTfvcCheckinChange.Kind.DELETE) {
      return RestTfvcCheckinResult.unsupportedChangeType(
          "REST TFVC check-in v1 supports edited, added, and deleted files only; " + change.getKind().name().toLowerCase() + " is not supported.");
    }
    String serverPath = normalizeServerPath(change.getServerPath());
    if (serverPath == null) {
      return RestTfvcCheckinResult.validationError("REST TFVC check-in requires a TFVC server path for every file change.");
    }
    if (change.getKind() == RestTfvcCheckinChange.Kind.DELETE) {
      if (change.getBaseVersion() <= 0) {
        return RestTfvcCheckinResult.validationError("REST TFVC check-in requires a positive base version for every deleted file.");
      }
      builder.delete(serverPath, change.getBaseVersion());
      return null;
    }
    Path localPath = change.getLocalPath();
    if (localPath == null) {
      return RestTfvcCheckinResult.validationError("REST TFVC check-in requires a local file path for every file change.");
    }
    if (!TfvcEncoding.isKnown(change.getEncoding())) {
      return RestTfvcCheckinResult.unsupportedChangeType(
          "REST TFVC check-in v1 does not know how to serialize TFVC encoding " + change.getEncoding() + ".");
    }
    byte[] bytes;
    try {
      if (!Files.isRegularFile(localPath)) {
        return RestTfvcCheckinResult.localContentUnavailable(
            "REST TFVC check-in can only read regular files.",
            "Local path is not a regular file.");
      }
      long size = Files.size(localPath);
      if (size > MAX_INLINE_TEXT_BYTES) {
        return RestTfvcCheckinResult.unsupportedChangeType("REST TFVC check-in v1 supports text files up to 1 MiB.");
      }
      bytes = Files.readAllBytes(localPath);
    } catch (IOException e) {
      return RestTfvcCheckinResult.localContentUnavailable(
          "REST TFVC check-in could not read local file content.",
          e.getMessage());
    }
    if (!TfvcEncoding.canDecode(bytes, change.getEncoding())) {
      return RestTfvcCheckinResult.unsupportedChangeType(
          "REST TFVC check-in v1 refused local file content that does not match TFVC encoding "
              + change.getEncoding() + ".");
    }
    if (change.getKind() == RestTfvcCheckinChange.Kind.ADD) {
      builder.addBase64(serverPath, bytes, change.getEncoding());
    } else if (change.getBaseVersion() > 0) {
      builder.editBase64(serverPath, bytes, change.getEncoding(), change.getBaseVersion());
    } else {
      builder.editBase64(serverPath, bytes, change.getEncoding());
    }
    return null;
  }

  private static String normalizeServerPath(String serverPath) {
    if (serverPath == null) {
      return null;
    }
    String normalized = serverPath.trim().replace('\\', '/');
    return normalized.startsWith("$/") ? normalized : null;
  }
}
