package org.jetbrains.tfsIntegration.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.jetbrains.tfsIntegration.tfvc.Page;
import org.jetbrains.tfsIntegration.tfvc.PageRequest;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetRef;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;
import org.jetbrains.tfsIntegration.tfvc.TfvcHttpException;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;

public final class RestCommittedChangesMetadataService {
  private static final int DEFAULT_PAGE_SIZE = 100;

  private final TfvcClient client;

  public RestCommittedChangesMetadataService(TfvcClient client) {
    this.client = client;
  }

  public RestCommittedChangesMetadataResult list(RestCommittedChangesMetadataQuery query, PageRequest pageRequest) {
    if (client == null) {
      return RestCommittedChangesMetadataResult.noClient(
          "REST committed changes metadata listing is not available because no REST-capable client is configured.",
          "No TFVC REST client for committed changes metadata listing.");
    }

    RestCommittedChangesMetadataQuery metadataQuery = query == null
        ? new RestCommittedChangesMetadataQuery()
        : query;
    PageRequest request = pageRequest == null ? PageRequest.first(DEFAULT_PAGE_SIZE) : pageRequest;

    try {
      Page<TfvcChangesetRef> page = client.listChangesets(metadataQuery.toTfvcQuery(), request);
      if (page == null) {
        return RestCommittedChangesMetadataResult.error(
            "REST committed changes metadata listing failed: no response page was returned.",
            "TFVC REST changeset list returned a null page.");
      }
      List<RestCommittedChangesMetadataRow> rows = new ArrayList<RestCommittedChangesMetadataRow>();
      for (TfvcChangesetRef changeset : page.getValues()) {
        rows.add(RestCommittedChangesMetadataRow.from(changeset));
      }
      PageRequest nextPageRequest = nextPageRequest(page, rows.size());
      return RestCommittedChangesMetadataResult.success(
          rows,
          nextPageRequest != null,
          nextPageRequest);
    } catch (TfvcHttpException e) {
      if (e.getStatusCode() == 401) {
        return RestCommittedChangesMetadataResult.authFailed(
            "REST committed changes metadata listing failed with HTTP 401.",
            e.getMessage());
      }
      if (e.getStatusCode() == 403) {
        return RestCommittedChangesMetadataResult.permissionDenied(
            "REST committed changes metadata listing failed with HTTP 403.",
            e.getMessage());
      }
      if (e.getStatusCode() == 404) {
        return RestCommittedChangesMetadataResult.notFound(
            "REST committed changes metadata listing endpoint returned HTTP 404.",
            e.getMessage());
      }
      return RestCommittedChangesMetadataResult.error(
          "REST committed changes metadata listing failed with HTTP " + e.getStatusCode() + ".",
          e.getMessage());
    } catch (TfvcUnsupportedOperationException e) {
      return RestCommittedChangesMetadataResult.unsupported(redactMessage(e.getMessage()), e.getMessage());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return RestCommittedChangesMetadataResult.error("REST committed changes metadata listing was interrupted.", e.getMessage());
    } catch (IOException e) {
      return RestCommittedChangesMetadataResult.error(
          "REST committed changes metadata listing failed: " + redactMessage(e.getMessage()),
          e.getMessage());
    } catch (TfvcException e) {
      return RestCommittedChangesMetadataResult.error(
          "REST committed changes metadata listing failed: " + redactMessage(e.getMessage()),
          e.getMessage());
    }
  }

  private static String redactMessage(String message) {
    return message == null || message.isEmpty() ? "No details available." : SecretRedactor.redact(message);
  }

  private static PageRequest nextPageRequest(Page<?> page, int returnedRowCount) {
    if (returnedRowCount <= 0) {
      return null;
    }
    PageRequest request = page.getRequest();
    return new PageRequest(request.getTop(), request.getSkip() + returnedRowCount);
  }
}
