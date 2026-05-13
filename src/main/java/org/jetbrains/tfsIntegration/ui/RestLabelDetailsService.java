package org.jetbrains.tfsIntegration.ui;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jetbrains.tfsIntegration.core.tfs.modern.PluginTfvcClientFactory;
import org.jetbrains.tfsIntegration.tfvc.Page;
import org.jetbrains.tfsIntegration.tfvc.PageRequest;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;
import org.jetbrains.tfsIntegration.tfvc.TfvcHttpException;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;

public final class RestLabelDetailsService {
  private static final int PAGE_SIZE = 100;
  private static final int MAX_ITEMS = 1000;

  private final ClientFactory clientFactory;

  public RestLabelDetailsService() {
    this(new DefaultClientFactory());
  }

  RestLabelDetailsService(ClientFactory clientFactory) {
    this.clientFactory = clientFactory;
  }

  public RestLabelDetailsResult load(URI serverUri, String clientPath, TfvcLabelUiModel label) {
    if (label == null) {
      return RestLabelDetailsResult.invalidInput("No label is selected.");
    }

    if (!hasText(label.getId())) {
      return RestLabelDetailsResult.success(RestLabelDetailsModel.from(label, Collections.<TfvcItem>emptyList(), false, false));
    }

    if (serverUri == null) {
      return RestLabelDetailsResult.unsupported(
          "Configured TFS server is not available for REST label details.",
          "Missing server URI for REST label details.");
    }

    TfvcClient client = clientFactory.create(serverUri, clientPath);
    if (client == null) {
      return RestLabelDetailsResult.unsupported(
          "REST label details are not available because no REST-capable credentials are configured.",
          "No TFVC REST client for label details.");
    }

    try {
      List<TfvcItem> items = new ArrayList<TfvcItem>();
      PageRequest request = PageRequest.first(PAGE_SIZE);
      boolean truncated = false;
      while (true) {
        Page<TfvcItem> page = client.getLabelItems(label.getId(), request);
        for (TfvcItem item : page.getValues()) {
          if (items.size() >= MAX_ITEMS) {
            truncated = true;
            break;
          }
          items.add(item);
        }
        if (truncated || !page.hasMore()) {
          break;
        }
        request = page.nextRequest();
      }
      return RestLabelDetailsResult.success(RestLabelDetailsModel.from(label, items, true, truncated));
    } catch (TfvcHttpException e) {
      if (e.getStatusCode() == 401) {
        return RestLabelDetailsResult.authFailed("REST label details failed with HTTP 401.", e.getMessage());
      }
      if (e.getStatusCode() == 403) {
        return RestLabelDetailsResult.permissionDenied("REST label details failed with HTTP 403.", e.getMessage());
      }
      if (e.getStatusCode() == 404) {
        return RestLabelDetailsResult.notFound("REST label details returned HTTP 404.", e.getMessage());
      }
      return RestLabelDetailsResult.failed("REST label details failed with HTTP " + e.getStatusCode() + ".", e.getMessage());
    } catch (TfvcUnsupportedOperationException e) {
      return RestLabelDetailsResult.unsupported(redactMessage(e.getMessage()), e.getMessage());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return RestLabelDetailsResult.failed("REST label details were interrupted.", e.getMessage());
    } catch (IOException e) {
      return RestLabelDetailsResult.failed("REST label details failed: " + redactMessage(e.getMessage()), e.getMessage());
    } catch (TfvcException e) {
      return RestLabelDetailsResult.failed("REST label details failed: " + redactMessage(e.getMessage()), e.getMessage());
    }
  }

  private static boolean hasText(String value) {
    return value != null && !value.trim().isEmpty();
  }

  private static String redactMessage(String message) {
    return message == null || message.isEmpty() ? "No details available." : SecretRedactor.redact(message);
  }

  interface ClientFactory {
    TfvcClient create(URI serverUri, String clientPath);
  }

  private static final class DefaultClientFactory implements ClientFactory {
    @Override
    public TfvcClient create(URI serverUri, String clientPath) {
      return new PluginTfvcClientFactory(serverUri).clientForPath(clientPath);
    }
  }
}
