package org.jetbrains.tfsIntegration.ui;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.jetbrains.tfsIntegration.core.tfs.modern.PluginTfvcClientFactory;
import org.jetbrains.tfsIntegration.tfvc.Page;
import org.jetbrains.tfsIntegration.tfvc.PageRequest;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;
import org.jetbrains.tfsIntegration.tfvc.TfvcHttpException;
import org.jetbrains.tfsIntegration.tfvc.TfvcLabel;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;

public final class RestLabelSelectionService {
  private static final int PAGE_SIZE = 100;

  private final ClientFactory clientFactory;

  public RestLabelSelectionService() {
    this(new DefaultClientFactory());
  }

  RestLabelSelectionService(ClientFactory clientFactory) {
    this.clientFactory = clientFactory;
  }

  public RestLabelSelectionResult search(URI serverUri,
                                         String clientPath,
                                         String labelScope,
                                         String name,
                                         String owner) {
    if (serverUri == null) {
      return RestLabelSelectionResult.unsupported(
          "Configured TFS server is not available for REST label search.",
          "Missing server URI for REST label selector.");
    }

    String normalizedClientPath = normalizeServerPath(hasText(clientPath) ? clientPath : labelScope);
    String normalizedScope = normalizeServerPath(hasText(labelScope) ? labelScope : "$/");
    TfvcClient client = clientFactory.create(serverUri, normalizedClientPath);
    if (client == null) {
      return RestLabelSelectionResult.unsupported(
          "REST label search is not available because no REST-capable credentials are configured.",
          "No TFVC REST client for label selector.");
    }

    try {
      List<TfvcLabelUiModel> models = new ArrayList<TfvcLabelUiModel>();
      PageRequest request = PageRequest.first(PAGE_SIZE);
      while (true) {
        Page<TfvcLabel> page = client.listLabels(
            normalizedScope,
            emptyToNull(name),
            emptyToNull(owner),
            request);
        for (TfvcLabel label : page.getValues()) {
          models.add(TfvcLabelUiModel.from(label));
        }
        if (!page.hasMore()) {
          break;
        }
        request = page.nextRequest();
      }
      return RestLabelSelectionResult.success(models);
    } catch (TfvcHttpException e) {
      if (e.getStatusCode() == 401) {
        return RestLabelSelectionResult.authFailed(
            "REST label search failed with HTTP 401.",
            e.getMessage());
      }
      if (e.getStatusCode() == 403) {
        return RestLabelSelectionResult.permissionDenied(
            "REST label search failed with HTTP 403.",
            e.getMessage());
      }
      if (e.getStatusCode() == 404) {
        return RestLabelSelectionResult.notFound(
            "REST label search endpoint returned HTTP 404.",
            e.getMessage());
      }
      return RestLabelSelectionResult.failed(
          "REST label search failed with HTTP " + e.getStatusCode() + ".",
          e.getMessage());
    } catch (TfvcUnsupportedOperationException e) {
      return RestLabelSelectionResult.unsupported(redactMessage(e.getMessage()), e.getMessage());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return RestLabelSelectionResult.failed("REST label search was interrupted.", e.getMessage());
    } catch (IOException e) {
      return RestLabelSelectionResult.failed("REST label search failed: " + redactMessage(e.getMessage()), e.getMessage());
    } catch (TfvcException e) {
      return RestLabelSelectionResult.failed("REST label search failed: " + redactMessage(e.getMessage()), e.getMessage());
    }
  }

  private static String normalizeServerPath(String path) {
    String value = path == null ? "" : path.trim();
    if (value.isEmpty()) {
      return "$/";
    }
    if (value.startsWith("$/")) {
      return value;
    }
    return value.startsWith("$") ? "$/" + value.substring(1) : value;
  }

  private static String emptyToNull(String value) {
    if (!hasText(value)) {
      return null;
    }
    return value.trim();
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
