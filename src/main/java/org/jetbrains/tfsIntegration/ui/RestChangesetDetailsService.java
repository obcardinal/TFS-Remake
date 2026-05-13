package org.jetbrains.tfsIntegration.ui;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.jetbrains.tfsIntegration.core.tfs.modern.PluginTfvcClientFactory;
import org.jetbrains.tfsIntegration.tfvc.Page;
import org.jetbrains.tfsIntegration.tfvc.PageRequest;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcChange;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangeset;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;
import org.jetbrains.tfsIntegration.tfvc.TfvcHttpException;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;

public final class RestChangesetDetailsService {
  private static final int PAGE_SIZE = 100;
  private static final int MAX_CHANGED_ITEMS = 1000;

  private final ClientFactory clientFactory;

  public RestChangesetDetailsService() {
    this(new DefaultClientFactory());
  }

  RestChangesetDetailsService(ClientFactory clientFactory) {
    this.clientFactory = clientFactory;
  }

  public RestChangesetDetailsResult load(URI serverUri, String clientPath, int changesetId) {
    if (changesetId <= 0) {
      return RestChangesetDetailsResult.invalidInput("Invalid changeset number specified.");
    }
    if (serverUri == null) {
      return RestChangesetDetailsResult.unsupported(
          "Configured TFS server is not available for REST changeset details.",
          "Missing server URI for REST changeset details.");
    }

    TfvcClient client = clientFactory.create(serverUri, clientPath);
    if (client == null) {
      return RestChangesetDetailsResult.unsupported(
          "REST changeset details are not available because no REST-capable credentials are configured.",
          "No TFVC REST client for changeset details.");
    }

    try {
      TfvcChangeset metadata = client.getChangeset(changesetId, 0, false, true);
      try {
        ChangedItems changedItems = loadChangedItems(client, changesetId);
        return RestChangesetDetailsResult.success(
            RestChangesetDetailsModel.from(metadata, changedItems.changes, changedItems.truncated));
      } catch (TfvcUnsupportedOperationException e) {
        TfvcChangeset metadataWithEmbeddedChanges = client.getChangeset(changesetId, MAX_CHANGED_ITEMS, false, true);
        List<TfvcChange> changes = boundedChanges(metadataWithEmbeddedChanges.getChanges());
        boolean truncated = metadataWithEmbeddedChanges.hasMoreChanges() || changes.size() >= MAX_CHANGED_ITEMS;
        return RestChangesetDetailsResult.success(
            RestChangesetDetailsModel.from(metadataWithEmbeddedChanges, changes, truncated));
      }
    } catch (TfvcHttpException e) {
      if (e.getStatusCode() == 401) {
        return RestChangesetDetailsResult.authFailed(
            "REST changeset details failed with HTTP 401.",
            e.getMessage());
      }
      if (e.getStatusCode() == 403) {
        return RestChangesetDetailsResult.permissionDenied(
            "REST changeset details failed with HTTP 403.",
            e.getMessage());
      }
      if (e.getStatusCode() == 404) {
        return RestChangesetDetailsResult.notFound(
            "REST changeset details returned HTTP 404.",
            e.getMessage());
      }
      return RestChangesetDetailsResult.failed(
          "REST changeset details failed with HTTP " + e.getStatusCode() + ".",
          e.getMessage());
    } catch (TfvcUnsupportedOperationException e) {
      return RestChangesetDetailsResult.unsupported(redactMessage(e.getMessage()), e.getMessage());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return RestChangesetDetailsResult.failed("REST changeset details were interrupted.", e.getMessage());
    } catch (IOException e) {
      return RestChangesetDetailsResult.failed("REST changeset details failed: " + redactMessage(e.getMessage()), e.getMessage());
    } catch (TfvcException e) {
      return RestChangesetDetailsResult.failed("REST changeset details failed: " + redactMessage(e.getMessage()), e.getMessage());
    }
  }

  private static String redactMessage(String message) {
    return message == null || message.isEmpty() ? "No details available." : SecretRedactor.redact(message);
  }

  private static ChangedItems loadChangedItems(TfvcClient client, int changesetId)
      throws IOException, InterruptedException, TfvcException {
    List<TfvcChange> changes = new ArrayList<TfvcChange>();
    PageRequest request = PageRequest.first(PAGE_SIZE);
    boolean truncated = false;
    while (true) {
      Page<TfvcChange> page = client.getChangesetChanges(changesetId, request);
      for (TfvcChange change : page.getValues()) {
        if (changes.size() >= MAX_CHANGED_ITEMS) {
          truncated = true;
          break;
        }
        changes.add(change);
      }
      if (truncated || !page.hasMore()) {
        break;
      }
      request = page.nextRequest();
    }
    return new ChangedItems(changes, truncated);
  }

  private static List<TfvcChange> boundedChanges(List<TfvcChange> changes) {
    List<TfvcChange> result = new ArrayList<TfvcChange>();
    if (changes == null) {
      return result;
    }
    for (TfvcChange change : changes) {
      if (result.size() >= MAX_CHANGED_ITEMS) {
        break;
      }
      result.add(change);
    }
    return result;
  }

  interface ClientFactory {
    TfvcClient create(URI serverUri, String clientPath);
  }

  private static final class ChangedItems {
    private final List<TfvcChange> changes;
    private final boolean truncated;

    private ChangedItems(List<TfvcChange> changes, boolean truncated) {
      this.changes = changes;
      this.truncated = truncated;
    }
  }

  private static final class DefaultClientFactory implements ClientFactory {
    @Override
    public TfvcClient create(URI serverUri, String clientPath) {
      return new PluginTfvcClientFactory(serverUri).clientForPath(clientPath);
    }
  }
}
