package org.jetbrains.tfsIntegration.ui;

import java.io.IOException;
import java.net.URI;
import org.jetbrains.tfsIntegration.core.tfs.modern.PluginTfvcClientFactory;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerUiModel;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;
import org.jetbrains.tfsIntegration.tfvc.TfvcHttpException;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;
import org.jetbrains.tfsIntegration.tfvc.TfvcVersionDescriptor;

public final class RestItemInfoService {
  private final ClientFactory clientFactory;

  public RestItemInfoService() {
    this(new DefaultClientFactory());
  }

  RestItemInfoService(ClientFactory clientFactory) {
    this.clientFactory = clientFactory;
  }

  public RestItemInfoResult load(TfsServerUiModel server, String serverPath, String localPath) {
    if (serverPath == null || serverPath.trim().isEmpty()) {
      return RestItemInfoResult.serverPathUnavailable(localPath);
    }
    if (server == null || server.getServerUri() == null) {
      return RestItemInfoResult.unsupported(
          "Configured TFS server is not available for REST-only ItemInfo.",
          "Missing REST server model for ItemInfo.");
    }

    String normalizedPath = normalizeServerPath(serverPath);
    TfvcClient client = clientFactory.create(server.getServerUri(), normalizedPath);
    if (client == null) {
      return RestItemInfoResult.unsupported(
          "REST item metadata is not available because no REST-capable credentials are configured.",
          "No TFVC REST client for ItemInfo.");
    }

    try {
      TfvcItem item = client.getItem(normalizedPath, TfvcVersionDescriptor.latest(), false);
      return RestItemInfoResult.success(RestItemInfoModel.fromTfvcItem(item, localPath));
    } catch (TfvcHttpException e) {
      if (e.getStatusCode() == 401) {
        return RestItemInfoResult.authFailed(
            "REST item metadata request failed with HTTP 401.",
            e.getMessage());
      }
      if (e.getStatusCode() == 403) {
        return RestItemInfoResult.permissionDenied(
            "REST item metadata request failed with HTTP 403.",
            e.getMessage());
      }
      if (e.getStatusCode() == 404) {
        return RestItemInfoResult.notFound(
            "TFS item was not found by the REST metadata endpoint.",
            e.getMessage());
      }
      return RestItemInfoResult.failed(
          "REST item metadata request failed with HTTP " + e.getStatusCode() + ".",
          e.getMessage());
    } catch (TfvcUnsupportedOperationException e) {
      return RestItemInfoResult.unsupported(redactMessage(e.getMessage()), e.getMessage());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return RestItemInfoResult.failed("REST item metadata request was interrupted.", e.getMessage());
    } catch (IOException e) {
      return RestItemInfoResult.failed("REST item metadata request failed: " + redactMessage(e.getMessage()), e.getMessage());
    } catch (TfvcException e) {
      return RestItemInfoResult.failed("REST item metadata request failed: " + redactMessage(e.getMessage()), e.getMessage());
    }
  }

  private static String normalizeServerPath(String serverPath) {
    String value = serverPath == null ? "" : serverPath.trim();
    if (value.startsWith("$/")) {
      return value;
    }
    return value.startsWith("$") ? "$/" + value.substring(1) : value;
  }

  private static String redactMessage(String message) {
    return message == null || message.isEmpty() ? "No details available." : SecretRedactor.redact(message);
  }

  interface ClientFactory {
    TfvcClient create(URI serverUri, String serverPath);
  }

  private static final class DefaultClientFactory implements ClientFactory {
    @Override
    public TfvcClient create(URI serverUri, String serverPath) {
      return new PluginTfvcClientFactory(serverUri).clientForPath(serverPath);
    }
  }
}
