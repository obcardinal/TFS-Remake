package org.jetbrains.tfsIntegration.ui;

import java.io.IOException;
import java.net.URI;
import java.text.DateFormat;
import java.text.ParseException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import org.jetbrains.tfsIntegration.core.tfs.modern.PluginTfvcClientFactory;
import org.jetbrains.tfsIntegration.tfvc.Page;
import org.jetbrains.tfsIntegration.tfvc.PageRequest;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetQuery;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetRef;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;
import org.jetbrains.tfsIntegration.tfvc.TfvcHttpException;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;

public final class RestChangesetSelectionService {
  private static final int PAGE_SIZE = 100;
  private static final int MAX_RESULTS = 500;

  private final ClientFactory clientFactory;

  public RestChangesetSelectionService() {
    this(new DefaultClientFactory());
  }

  RestChangesetSelectionService(ClientFactory clientFactory) {
    this.clientFactory = clientFactory;
  }

  public RestChangesetSelectionResult search(URI serverUri,
                                             String clientPath,
                                             String itemPath,
                                             SearchMode mode,
                                             String user,
                                             String fromChangeset,
                                             String toChangeset,
                                             String fromDate,
                                             String toDate) {
    if (serverUri == null) {
      return RestChangesetSelectionResult.unsupported(
          "Configured TFS server is not available for REST changeset search.",
          "Missing server URI for REST changeset selector.");
    }

    String normalizedItemPath = normalizeServerPath(hasText(itemPath) ? itemPath : clientPath);
    TfvcChangesetQuery query = new TfvcChangesetQuery()
        .itemPath(normalizedItemPath)
        .author(emptyToNull(user));
    RestChangesetSelectionResult invalid = applyFilters(query, mode, fromChangeset, toChangeset, fromDate, toDate);
    if (invalid != null) {
      return invalid;
    }

    TfvcClient client = clientFactory.create(serverUri, normalizedItemPath);
    if (client == null) {
      return RestChangesetSelectionResult.unsupported(
          "REST changeset search is not available because no REST-capable credentials are configured.",
          "No TFVC REST client for changeset selector.");
    }

    try {
      List<TfvcChangesetUiModel> models = new ArrayList<TfvcChangesetUiModel>();
      PageRequest request = PageRequest.first(PAGE_SIZE);
      boolean truncated = false;
      while (true) {
        Page<TfvcChangesetRef> page = client.listChangesets(query, request);
        for (TfvcChangesetRef changeset : page.getValues()) {
          if (models.size() >= MAX_RESULTS) {
            truncated = true;
            break;
          }
          models.add(TfvcChangesetUiModel.from(changeset));
        }
        if (truncated || !page.hasMore()) {
          break;
        }
        request = page.nextRequest();
      }
      return RestChangesetSelectionResult.success(models, truncated);
    } catch (TfvcHttpException e) {
      if (e.getStatusCode() == 401) {
        return RestChangesetSelectionResult.authFailed(
            "REST changeset search failed with HTTP 401.",
            e.getMessage());
      }
      if (e.getStatusCode() == 403) {
        return RestChangesetSelectionResult.permissionDenied(
            "REST changeset search failed with HTTP 403.",
            e.getMessage());
      }
      if (e.getStatusCode() == 404) {
        return RestChangesetSelectionResult.notFound(
            "REST changeset search endpoint returned HTTP 404.",
            e.getMessage());
      }
      return RestChangesetSelectionResult.failed(
          "REST changeset search failed with HTTP " + e.getStatusCode() + ".",
          e.getMessage());
    } catch (TfvcUnsupportedOperationException e) {
      return RestChangesetSelectionResult.unsupported(redactMessage(e.getMessage()), e.getMessage());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return RestChangesetSelectionResult.failed("REST changeset search was interrupted.", e.getMessage());
    } catch (IOException e) {
      return RestChangesetSelectionResult.failed("REST changeset search failed: " + redactMessage(e.getMessage()), e.getMessage());
    } catch (TfvcException e) {
      return RestChangesetSelectionResult.failed("REST changeset search failed: " + redactMessage(e.getMessage()), e.getMessage());
    }
  }

  private static RestChangesetSelectionResult applyFilters(TfvcChangesetQuery query,
                                                           SearchMode mode,
                                                           String fromChangeset,
                                                           String toChangeset,
                                                           String fromDate,
                                                           String toDate) {
    SearchMode selectedMode = mode == null ? SearchMode.ALL : mode;
    if (selectedMode == SearchMode.CHANGESET_RANGE) {
      Integer from = parseChangeset(fromChangeset);
      Integer to = parseChangeset(toChangeset);
      if ((hasText(fromChangeset) && from == null) || (hasText(toChangeset) && to == null)) {
        return RestChangesetSelectionResult.invalidInput("Invalid changeset number specified.");
      }
      query.fromId(from).toId(to);
    } else if (selectedMode == SearchMode.DATE_RANGE) {
      Instant from = parseDate(fromDate);
      Instant to = parseDate(toDate);
      if ((hasText(fromDate) && from == null) || (hasText(toDate) && to == null)) {
        return RestChangesetSelectionResult.invalidInput("Invalid date specified.");
      }
      query.fromDate(from).toDate(to);
    }
    return null;
  }

  private static Integer parseChangeset(String value) {
    if (!hasText(value)) {
      return null;
    }
    try {
      return Integer.valueOf(value.trim());
    } catch (NumberFormatException e) {
      return null;
    }
  }

  private static Instant parseDate(String value) {
    if (!hasText(value)) {
      return null;
    }
    try {
      Date parsed = DateFormat.getInstance().parse(value.trim());
      return parsed.toInstant();
    } catch (ParseException e) {
      return null;
    }
  }

  static String normalizeServerPath(String path) {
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

  public enum SearchMode {
    ALL,
    CHANGESET_RANGE,
    DATE_RANGE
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
