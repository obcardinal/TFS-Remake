package org.jetbrains.tfsIntegration.ui;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.regex.Pattern;
import org.jetbrains.annotations.Nullable;

public final class RestTfsServerConfigurationValidator {
  private static final Pattern ENTRA_CLIENT_ID = Pattern.compile(
      "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

  private RestTfsServerConfigurationValidator() {
  }

  public static RestTfsServerConfigurationValidationResult validate(String serverUri,
                                                                    boolean basicCredentials,
                                                                    String username,
                                                                    boolean storePassword,
                                                                    String password,
                                                                    @Nullable String proxyUri) {
    URI parsedServerUri = parseServerUri(serverUri);
    if (parsedServerUri == null) {
      return RestTfsServerConfigurationValidationResult.invalid("Server URI must be an absolute http(s) URI.");
    }
    if (parsedServerUri.getUserInfo() != null || parsedServerUri.getRawQuery() != null || parsedServerUri.getRawFragment() != null) {
      return RestTfsServerConfigurationValidationResult.invalid("Server URI must not contain user info, query, or fragment.");
    }
    String servicesRootError = azureDevOpsServicesRootError(parsedServerUri);
    if (servicesRootError != null) {
      return RestTfsServerConfigurationValidationResult.invalid(servicesRootError);
    }
    if (basicCredentials && storePassword && "http".equalsIgnoreCase(parsedServerUri.getScheme())) {
      return RestTfsServerConfigurationValidationResult.invalid(
          "Stored PAT/Basic credentials require an HTTPS server URI.");
    }
    if (basicCredentials && isBlank(username)) {
      return RestTfsServerConfigurationValidationResult.invalid("Username is required for stored Basic/alternate-compatible credentials.");
    }
    if (basicCredentials && storePassword && isBlank(password)) {
      return RestTfsServerConfigurationValidationResult.invalid("PAT is required when Store PAT in PasswordSafe is selected.");
    }
    if (!isBlank(proxyUri) && parseProxyUri(proxyUri) == null) {
      return RestTfsServerConfigurationValidationResult.invalid("Proxy URI must be an absolute URI without user info, query, or fragment.");
    }
    return RestTfsServerConfigurationValidationResult.valid();
  }

  public static URI normalizeServerUri(String serverUri) {
    URI uri = parseServerUri(serverUri);
    if (uri == null) {
      return null;
    }
    String value = uri.toString();
    if (!value.endsWith("/")) {
      value = value + "/";
    }
    return URI.create(value);
  }

  public static String normalizeProxyUri(@Nullable String proxyUri) {
    URI uri = parseProxyUri(proxyUri);
    return uri == null ? null : uri.toString();
  }

  @Nullable
  public static String normalizeEntraClientId(@Nullable String clientId) {
    if (isBlank(clientId)) {
      return null;
    }
    String trimmed = clientId.trim();
    if (!ENTRA_CLIENT_ID.matcher(trimmed).matches()) {
      return null;
    }
    return trimmed.toLowerCase(Locale.US);
  }

  public static RestTfsServerConfigurationValidationResult validateEntraClientId(@Nullable String clientId) {
    if (isBlank(clientId)) {
      return RestTfsServerConfigurationValidationResult.invalid("Microsoft Entra client ID is required.");
    }
    if (normalizeEntraClientId(clientId) == null) {
      return RestTfsServerConfigurationValidationResult.invalid(
          "Microsoft Entra client ID must be an application/client GUID.");
    }
    return RestTfsServerConfigurationValidationResult.valid();
  }

  public static boolean isAzureDevOpsServicesUri(URI serverUri) {
    return isAzureDevOpsServicesHost(serverUri);
  }

  public static boolean isValidAzureDevOpsServicesRoot(URI serverUri) {
    return isAzureDevOpsServicesHost(serverUri) && azureDevOpsServicesRootError(serverUri) == null;
  }

  @Nullable
  private static String azureDevOpsServicesRootError(URI serverUri) {
    if (!isAzureDevOpsServicesHost(serverUri)) {
      return null;
    }
    if (!"https".equalsIgnoreCase(serverUri.getScheme())) {
      return "Azure DevOps Services server URI must use HTTPS.";
    }
    String host = serverUri.getHost().toLowerCase(java.util.Locale.US);
    String path = serverUri.getPath() == null ? "" : serverUri.getPath();
    if ("dev.azure.com".equals(host)) {
      if (servicePathSegmentCount(path) != 1) {
        return "Azure DevOps Services URI must be https://dev.azure.com/{organization}.";
      }
      String segment = pathSegment(path);
      if (segment.startsWith("_")) {
        return "Azure DevOps Services URI must point to an organization root, not an API or project path.";
      }
      return null;
    }
    if (host.endsWith(".visualstudio.com")) {
      if (path.length() > 0 && !"/".equals(path)) {
        return "Azure DevOps Services URI must be https://{organization}.visualstudio.com/.";
      }
      return null;
    }
    return null;
  }

  private static URI parseServerUri(String value) {
    if (isBlank(value)) {
      return null;
    }
    try {
      URI uri = new URI(value.trim());
      String scheme = uri.getScheme();
      if (scheme == null || uri.getHost() == null) {
        return null;
      }
      if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
        return null;
      }
      return uri;
    } catch (URISyntaxException e) {
      return null;
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  private static boolean isAzureDevOpsServicesHost(URI serverUri) {
    String host = serverUri == null || serverUri.getHost() == null
        ? ""
        : serverUri.getHost().toLowerCase(java.util.Locale.US);
    return "dev.azure.com".equals(host) ||
        (host.endsWith(".visualstudio.com") && !"visualstudio.com".equals(host));
  }

  private static int servicePathSegmentCount(String path) {
    if (path == null || path.isEmpty() || "/".equals(path)) {
      return 0;
    }
    int count = 0;
    String[] parts = path.split("/");
    for (String part : parts) {
      if (!part.isEmpty()) {
        count++;
      }
    }
    return count;
  }

  private static String pathSegment(String path) {
    String[] parts = path == null ? new String[0] : path.split("/");
    for (String part : parts) {
      if (!part.isEmpty()) {
        return part;
      }
    }
    return "";
  }

  private static URI parseProxyUri(String value) {
    if (isBlank(value)) {
      return null;
    }
    try {
      URI uri = new URI(value.trim());
      if (uri.getScheme() == null || uri.getHost() == null) {
        return null;
      }
      if (uri.getUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
        return null;
      }
      return uri;
    } catch (URISyntaxException e) {
      return null;
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  private static boolean isBlank(String value) {
    return value == null || value.trim().isEmpty();
  }
}
