package org.jetbrains.tfsIntegration.tfvc;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class RestTfvcChangesetRollbackService {
  private static final int PAGE_SIZE = 100;
  private static final int MAX_ROLLBACK_CHANGES = 500;
  private static final int MAX_INLINE_BYTES = 5 * 1024 * 1024;

  private final TfvcClient client;

  public RestTfvcChangesetRollbackService(TfvcClient client) {
    this.client = Objects.requireNonNull(client, "client");
  }

  public RestTfvcChangesetRollbackResult rollback(int changesetId, String comment) {
    if (changesetId <= 0) {
      return RestTfvcChangesetRollbackResult.validationError(changesetId, "TFVC rollback requires a positive changeset id.");
    }

    try {
      List<TfvcChange> changes = loadChanges(changesetId);
      if (changes.isEmpty()) {
        return RestTfvcChangesetRollbackResult.validationError(
            changesetId,
            "TFVC rollback cannot create an empty rollback changeset.");
      }

      TfvcChangesetCreateRequest.Builder builder = TfvcChangesetCreateRequest.builder(defaultComment(changesetId, comment));
      for (TfvcChange change : changes) {
        RestTfvcChangesetRollbackResult validation = appendInverseChange(changesetId, builder, change);
        if (validation != null) {
          return validation;
        }
      }

      TfvcChangeset created = client.createChangeset(builder.build());
      if (created.getChangesetId() <= 0) {
        return RestTfvcChangesetRollbackResult.failed(
            changesetId,
            "TFVC REST rollback create returned no changeset id.",
            "REST create response did not contain a positive changeset id.");
      }
      return RestTfvcChangesetRollbackResult.success(changesetId, created, changes.size());
    } catch (RollbackValidationException e) {
      return RestTfvcChangesetRollbackResult.validationError(changesetId, e.getMessage());
    } catch (TfvcHttpException e) {
      return mapHttp(changesetId, e);
    } catch (TfvcUnsupportedOperationException e) {
      return RestTfvcChangesetRollbackResult.unsupported(
          changesetId,
          "TFVC REST rollback is not supported by this server.",
          e.getMessage());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return RestTfvcChangesetRollbackResult.failed(changesetId, "TFVC REST rollback was interrupted.", e.getMessage());
    } catch (IOException e) {
      return RestTfvcChangesetRollbackResult.failed(
          changesetId,
          "TFVC REST rollback failed while contacting the server.",
          e.getMessage());
    } catch (TfvcException e) {
      return RestTfvcChangesetRollbackResult.failed(changesetId, "TFVC REST rollback failed.", e.getMessage());
    }
  }

  private List<TfvcChange> loadChanges(int changesetId) throws IOException, InterruptedException, TfvcException {
    try {
      return loadPagedChanges(changesetId);
    } catch (TfvcUnsupportedOperationException e) {
      return loadEmbeddedChanges(changesetId);
    }
  }

  private List<TfvcChange> loadPagedChanges(int changesetId) throws IOException, InterruptedException, TfvcException {
    List<TfvcChange> result = new ArrayList<TfvcChange>();
    PageRequest request = PageRequest.first(PAGE_SIZE);
    while (true) {
      Page<TfvcChange> page = client.getChangesetChanges(changesetId, request);
      for (TfvcChange change : page.getValues()) {
        if (result.size() >= MAX_ROLLBACK_CHANGES) {
          throw new RollbackValidationException("TFVC REST rollback supports at most " + MAX_ROLLBACK_CHANGES
              + " changed file rows per changeset.");
        }
        result.add(change);
      }
      if (!page.hasMore()) {
        return result;
      }
      request = page.nextRequest();
    }
  }

  private List<TfvcChange> loadEmbeddedChanges(int changesetId) throws IOException, InterruptedException, TfvcException {
    TfvcChangeset changeset = client.getChangeset(changesetId, MAX_ROLLBACK_CHANGES + 1, false, true);
    List<TfvcChange> changes = changeset.getChanges();
    if (changeset.hasMoreChanges() || changes.size() > MAX_ROLLBACK_CHANGES) {
      throw new RollbackValidationException("TFVC REST rollback supports at most " + MAX_ROLLBACK_CHANGES
          + " changed file rows per changeset.");
    }
    return new ArrayList<TfvcChange>(changes);
  }

  private RestTfvcChangesetRollbackResult appendInverseChange(int changesetId,
                                                              TfvcChangesetCreateRequest.Builder builder,
                                                              TfvcChange change)
      throws IOException, InterruptedException, TfvcException {
    TfvcItem item = change.getItem();
    if (item == null || !isServerPath(item.getPath())) {
      return RestTfvcChangesetRollbackResult.validationError(
          changesetId,
          "TFVC rollback requires a server path for every changed item.");
    }
    if (item.isFolder()) {
      return RestTfvcChangesetRollbackResult.unsupported(
          changesetId,
          "TFVC REST rollback currently supports file changes only; folder changes are blocked.",
          "Folder rollback requested for " + item.getPath());
    }

    ChangeType changeType = ChangeType.parse(change.getChangeType());
    if (changeType.has("branch") || changeType.has("merge") || changeType.has("sourceRename") || changeType.has("targetRename")) {
      return RestTfvcChangesetRollbackResult.unsupported(
          changesetId,
          "TFVC REST rollback currently supports simple add/edit/delete/rename file changes only.",
          "Unsupported rollback change type: " + change.getChangeType());
    }
    if (changeType.has("rename")) {
      return RestTfvcChangesetRollbackResult.unsupported(
          changesetId,
          "TFVC REST rollback currently blocks rename rollback until server-side version guards are implemented.",
          "Rename rollback requested for " + item.getPath() + " type=" + change.getChangeType());
    }
    if (changeType.has("add") || changeType.has("undelete")) {
      return appendInverseAdd(changesetId, builder, item);
    }
    if (changeType.has("delete")) {
      return appendInverseDelete(changesetId, builder, item);
    }
    if (changeType.has("edit") || changeType.has("rollback") || changeType.has("encoding")) {
      return appendInverseEdit(changesetId, builder, item);
    }

    return RestTfvcChangesetRollbackResult.unsupported(
        changesetId,
        "TFVC REST rollback cannot safely invert change type: " + safeChangeType(change.getChangeType()) + ".",
        "Unsupported rollback change type: " + change.getChangeType());
  }

  private RestTfvcChangesetRollbackResult appendInverseAdd(int changesetId,
                                                           TfvcChangesetCreateRequest.Builder builder,
                                                           TfvcItem item)
      throws IOException, InterruptedException, TfvcException {
    TfvcItem latest = requireLatestExisting(changesetId, item.getPath());
    if (latest == null) {
      return RestTfvcChangesetRollbackResult.staleTarget(
          changesetId,
          "TFVC REST rollback refused because added item is no longer present: " + item.getPath());
    }
    if (latest.getVersion() != item.getVersion()) {
      return stale(changesetId, item.getPath(), item.getVersion(), latest.getVersion());
    }
    builder.delete(item.getPath(), latest.getVersion());
    return null;
  }

  private RestTfvcChangesetRollbackResult appendInverseDelete(int changesetId,
                                                              TfvcChangesetCreateRequest.Builder builder,
                                                              TfvcItem item)
      throws IOException, InterruptedException, TfvcException {
    TfvcItem latest = loadLatest(item.getPath());
    if (latest != null) {
      return RestTfvcChangesetRollbackResult.staleTarget(
          changesetId,
          "TFVC REST rollback refused because deleted item exists again at latest version: " + item.getPath());
    }
    if (hasLaterHistory(item.getPath(), changesetId)) {
      return RestTfvcChangesetRollbackResult.staleTarget(
          changesetId,
          "TFVC REST rollback refused because deleted item has newer history after changeset "
              + changesetId + ": " + item.getPath());
    }
    VersionedContent previous = loadPreviousContent(changesetId, item.getPath(), item.getVersion());
    builder.addBase64(item.getPath(), previous.content, previous.encoding);
    return null;
  }

  private RestTfvcChangesetRollbackResult appendInverseEdit(int changesetId,
                                                            TfvcChangesetCreateRequest.Builder builder,
                                                            TfvcItem item)
      throws IOException, InterruptedException, TfvcException {
    TfvcItem latest = requireLatestExisting(changesetId, item.getPath());
    if (latest == null) {
      return RestTfvcChangesetRollbackResult.staleTarget(
          changesetId,
          "TFVC REST rollback refused because edited item is not present at latest version: " + item.getPath());
    }
    if (latest.getVersion() != item.getVersion()) {
      return stale(changesetId, item.getPath(), item.getVersion(), latest.getVersion());
    }
    VersionedContent previous = loadPreviousContent(changesetId, item.getPath(), item.getVersion());
    builder.editBase64(item.getPath(), previous.content, previous.encoding, latest.getVersion());
    return null;
  }

  private VersionedContent loadPreviousContent(int changesetId, String path, int itemVersion)
      throws IOException, InterruptedException, TfvcException {
    int version = itemVersion > 0 ? itemVersion : changesetId;
    TfvcVersionDescriptor descriptor = TfvcVersionDescriptor.previousChangeset(version);
    TfvcItem previous = client.getItem(path, descriptor, false);
    if (previous == null || previous.isFolder()) {
      throw new TfvcException("Previous file content is unavailable for " + path + ".");
    }
    byte[] content = client.getItemContent(path, descriptor);
    if (content.length > MAX_INLINE_BYTES) {
      throw new TfvcException("TFVC REST rollback supports inline file content up to 5 MiB: " + path + ".");
    }
    Integer encoding = previous.getEncoding();
    return new VersionedContent(content, encoding == null ? -1 : encoding.intValue());
  }

  private TfvcItem requireLatestExisting(int changesetId, String path)
      throws IOException, InterruptedException, TfvcException {
    TfvcItem latest = loadLatest(path);
    if (latest != null && latest.isFolder()) {
      throw new TfvcException("TFVC REST rollback supports file items only: " + path + ".");
    }
    return latest;
  }

  private TfvcItem loadLatest(String path) throws IOException, InterruptedException, TfvcException {
    try {
      return client.getItem(path, TfvcVersionDescriptor.latest(), false);
    } catch (TfvcHttpException e) {
      if (e.getStatusCode() == 404) {
        return null;
      }
      throw e;
    }
  }

  private boolean hasLaterHistory(String path, int changesetId) throws IOException, InterruptedException, TfvcException {
    TfvcChangesetQuery query = new TfvcChangesetQuery()
        .itemPath(path)
        .fromId(Integer.valueOf(changesetId + 1))
        .followRenames(Boolean.FALSE)
        .orderBy("id asc");
    Page<TfvcChangesetRef> page = client.listChangesets(query, PageRequest.first(1));
    return !page.getValues().isEmpty();
  }

  private static RestTfvcChangesetRollbackResult stale(int changesetId, String path, int targetVersion, int latestVersion) {
    return RestTfvcChangesetRollbackResult.staleTarget(
        changesetId,
        "TFVC REST rollback refused because " + path + " has newer changes. "
            + "Target item version is " + targetVersion + ", latest is " + latestVersion + ".");
  }

  private static RestTfvcChangesetRollbackResult mapHttp(int changesetId, TfvcHttpException e) {
    if (e.getStatusCode() == 401) {
      return RestTfvcChangesetRollbackResult.authenticationFailed(
          changesetId,
          "TFVC REST rollback failed with HTTP 401.",
          e.getResponseBody());
    }
    if (e.getStatusCode() == 403) {
      return RestTfvcChangesetRollbackResult.permissionDenied(
          changesetId,
          "TFVC REST rollback failed with HTTP 403.",
          e.getResponseBody());
    }
    if (e.getStatusCode() == 404) {
      return RestTfvcChangesetRollbackResult.notFound(
          changesetId,
          "TFVC REST rollback returned HTTP 404.",
          e.getResponseBody());
    }
    return RestTfvcChangesetRollbackResult.failed(
        changesetId,
        "TFVC REST rollback failed with HTTP " + e.getStatusCode() + ".",
        e.getResponseBody());
  }

  private static boolean isServerPath(String path) {
    return path != null && path.replace('\\', '/').startsWith("$/");
  }

  private static String defaultComment(int changesetId, String comment) {
    if (comment != null && !comment.trim().isEmpty()) {
      return comment.trim();
    }
    return "Rollback changeset " + changesetId + " via TFS Remake";
  }

  private static String safeChangeType(String changeType) {
    return changeType == null || changeType.trim().isEmpty() ? "(empty)" : SecretRedactor.redact(changeType);
  }

  private static final class VersionedContent {
    private final byte[] content;
    private final int encoding;

    private VersionedContent(byte[] content, int encoding) {
      this.content = content;
      this.encoding = encoding;
    }
  }

  private static final class RollbackValidationException extends TfvcException {
    private RollbackValidationException(String message) {
      super(message);
    }
  }

  private static final class ChangeType {
    private final String normalized;

    private ChangeType(String normalized) {
      this.normalized = normalized;
    }

    static ChangeType parse(String text) {
      return new ChangeType(text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", ""));
    }

    boolean has(String token) {
      return normalized.contains(token.toLowerCase(Locale.ROOT));
    }
  }
}
