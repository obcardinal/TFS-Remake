package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import org.jetbrains.tfsIntegration.core.tfs.modern.PluginTfvcClientFactory;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerUiModel;
import org.jetbrains.tfsIntegration.tfvc.Page;
import org.jetbrains.tfsIntegration.tfvc.PageRequest;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;
import org.jetbrains.tfsIntegration.tfvc.TfvcHttpException;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;
import org.jetbrains.tfsIntegration.tfvc.TfvcVersionDescriptor;

public class CheckoutServerPathBrowserService {
  private static final int PAGE_SIZE = 200;

  private final ClientFactory clientFactory;

  public CheckoutServerPathBrowserService() {
    this(new DefaultClientFactory());
  }

  CheckoutServerPathBrowserService(ClientFactory clientFactory) {
    this.clientFactory = clientFactory;
  }

  public CheckoutServerPathListResult listChildren(TfsServerUiModel server, String serverPath) {
    if (server == null) {
      return CheckoutServerPathListResult.failed("Select a configured TFS server first.");
    }
    String normalizedPath = CheckoutServerPathEntry.normalize(serverPath);
    TfvcClient client = clientFactory.create(server.getServerUri(), normalizedPath);
    if (client == null) {
      return CheckoutServerPathListResult.unsupported(
          "REST server path browsing is not available because no REST-capable credentials are configured.");
    }
    try {
      List<CheckoutServerPathEntry> children = new ArrayList<CheckoutServerPathEntry>();
      Page<TfvcItem> page = client.listItems(normalizedPath, "OneLevel", TfvcVersionDescriptor.latest(),
          PageRequest.first(PAGE_SIZE));
      while (true) {
        for (TfvcItem item : page.getValues()) {
          if (item == null || item.getPath() == null) {
            continue;
          }
          if (samePath(normalizedPath, item.getPath())) {
            continue;
          }
          children.add(CheckoutServerPathEntry.fromItem(item));
        }
        if (!page.hasMore()) {
          break;
        }
        page = client.listItems(normalizedPath, "OneLevel", TfvcVersionDescriptor.latest(), page.nextRequest());
      }
      Collections.sort(children, new Comparator<CheckoutServerPathEntry>() {
        @Override
        public int compare(CheckoutServerPathEntry left, CheckoutServerPathEntry right) {
          if (left.isFolder() && !right.isFolder()) {
            return -1;
          }
          if (!left.isFolder() && right.isFolder()) {
            return 1;
          }
          return left.getDisplayName().compareToIgnoreCase(right.getDisplayName());
        }
      });
      return CheckoutServerPathListResult.success(children);
    } catch (TfvcHttpException e) {
      if (e.getStatusCode() == 401) {
        return CheckoutServerPathListResult.authFailed("REST server path browse failed with HTTP 401.");
      }
      if (e.getStatusCode() == 403) {
        return CheckoutServerPathListResult.permissionDenied("REST server path browse failed with HTTP 403.");
      }
      if (e.getStatusCode() == 404) {
        return CheckoutServerPathListResult.notFound("REST server path was not found.");
      }
      return CheckoutServerPathListResult.failed(
          "REST server path browse failed with HTTP " + e.getStatusCode() + ".");
    } catch (TfvcUnsupportedOperationException e) {
      return CheckoutServerPathListResult.unsupported(redactMessage(e.getMessage()));
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return CheckoutServerPathListResult.failed("REST server path browse was interrupted.");
    } catch (IOException e) {
      return CheckoutServerPathListResult.failed("REST server path browse failed: " + redactMessage(e.getMessage()));
    } catch (TfvcException e) {
      return CheckoutServerPathListResult.failed("REST server path browse failed: " + redactMessage(e.getMessage()));
    }
  }

  private static boolean samePath(String left, String right) {
    return CheckoutServerPathEntry.normalize(left).equalsIgnoreCase(CheckoutServerPathEntry.normalize(right));
  }

  private static String redactMessage(String message) {
    if (message == null || message.isEmpty()) {
      return "No details available.";
    }
    return SecretRedactor.redact(message);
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
