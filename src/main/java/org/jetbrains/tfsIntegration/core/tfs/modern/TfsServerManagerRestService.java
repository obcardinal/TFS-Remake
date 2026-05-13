package org.jetbrains.tfsIntegration.core.tfs.modern;

import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.tfsIntegration.core.configuration.Credentials;
import org.jetbrains.tfsIntegration.core.configuration.ServerConfiguration;
import org.jetbrains.tfsIntegration.core.configuration.TFSConfigurationManager;
import org.jetbrains.tfsIntegration.tfvc.PageRequest;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcClient;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcAuthMode;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcClientConfig;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;
import org.jetbrains.tfsIntegration.tfvc.TfvcHttpException;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;

public final class TfsServerManagerRestService {
  public static final String WORKSPACE_UNSUPPORTED_MESSAGE =
      "Workspace management is not available in REST-only mode.";
  private static final String PROBE_USER_AGENT = "tfsIntegration-modern-tfvc/193.6911.30";

  private final ConfigSource configSource;
  private final ClientFactory clientFactory;

  public TfsServerManagerRestService() {
    this(new ManagerConfigSource(), new DefaultClientFactory());
  }

  public TfsServerManagerRestService(Map<String, ServerConfiguration> configurations,
                                     ClientFactory clientFactory) {
    this(new StaticConfigSource(configurations), clientFactory);
  }

  TfsServerManagerRestService(ConfigSource configSource, ClientFactory clientFactory) {
    this.configSource = configSource;
    this.clientFactory = clientFactory;
  }

  public List<TfsServerUiModel> listConfiguredServers() {
    List<TfsServerUiModel> result = new ArrayList<TfsServerUiModel>();
    for (Map.Entry<String, ServerConfiguration> entry : configSource.configurations().entrySet()) {
      URI serverUri = parseServerUri(entry.getKey());
      if (serverUri == null) {
        continue;
      }
      ServerConfiguration configuration = entry.getValue();
      result.add(toModel(serverUri, configuration, configSource.isAuthCanceled(serverUri)));
    }
    Collections.sort(result, new Comparator<TfsServerUiModel>() {
      @Override
      public int compare(TfsServerUiModel left, TfsServerUiModel right) {
        return left.getPresentableUri().compareToIgnoreCase(right.getPresentableUri());
      }
    });
    return result;
  }

  public RestTfsServerConfiguration getServerConfiguration(URI serverUri) {
    if (serverUri == null) {
      return null;
    }
    ServerConfiguration configuration = configSource.configurations().get(configKey(serverUri));
    return new RestTfsServerConfiguration(
        serverUri,
        configuration == null ? null : configuration.getCredentials(),
        configuration == null ? null : configuration.getProxyUri());
  }

  public void saveServer(RestTfsServerConfiguration configuration) {
    if (configuration == null) {
      throw new IllegalArgumentException("configuration must not be null");
    }
    configSource.save(configuration.getServerUri(), toServerConfiguration(configuration));
  }

  public void replaceServer(URI oldServerUri, RestTfsServerConfiguration configuration) {
    if (oldServerUri == null) {
      throw new IllegalArgumentException("oldServerUri must not be null");
    }
    if (configuration == null) {
      throw new IllegalArgumentException("configuration must not be null");
    }
    configSource.replace(oldServerUri, configuration.getServerUri(), toServerConfiguration(configuration));
  }

  public void removeServer(URI serverUri) {
    if (serverUri != null) {
      configSource.remove(serverUri);
    }
  }

  public TfsServerConnectionTestResult testConnection(TfsServerUiModel server) {
    if (server == null) {
      return TfsServerConnectionTestResult.failed("Select a configured TFS server first.");
    }
    return testConnection(server.getServerUri());
  }

  public TfsServerConnectionTestResult testConnection(URI serverUri) {
    return testConnection(serverUri, null);
  }

  public TfsServerConnectionTestResult testConnection(URI serverUri, Credentials probeCredentials) {
    if (serverUri == null) {
      return TfsServerConnectionTestResult.failed("Configured TFS server URI is invalid.");
    }
    try {
      TfvcClient client = probeCredentials == null ? clientFactory.create(serverUri) : createProbeClient(serverUri, probeCredentials);
      if (client == null) {
        return TfsServerConnectionTestResult.unsupported(
            "REST connection test is not available because no REST-capable credentials are configured.");
      }
      client.listChangesets(null, PageRequest.first(1));
      return TfsServerConnectionTestResult.success("REST connection test succeeded.");
    } catch (TfvcHttpException e) {
      if (e.getStatusCode() == 401) {
        return TfsServerConnectionTestResult.authFailed("REST connection test failed with HTTP 401.");
      }
      if (e.getStatusCode() == 403) {
        return TfsServerConnectionTestResult.permissionDenied("REST connection test failed with HTTP 403.");
      }
      return TfsServerConnectionTestResult.failed(
          "REST connection test failed with HTTP " + e.getStatusCode() + ".");
    } catch (TfvcUnsupportedOperationException e) {
      return TfsServerConnectionTestResult.unsupported(redactMessage(e.getMessage()));
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return TfsServerConnectionTestResult.canceled("REST connection test was canceled.");
    } catch (IOException e) {
      return TfsServerConnectionTestResult.failed("REST connection test failed: " + redactMessage(e.getMessage()));
    } catch (TfvcException e) {
      return TfsServerConnectionTestResult.failed("REST connection test failed: " + redactMessage(e.getMessage()));
    } catch (RuntimeException e) {
      return TfsServerConnectionTestResult.failed("REST connection test failed: " + redactMessage(e.getMessage()));
    }
  }

  private static ServerConfiguration toServerConfiguration(RestTfsServerConfiguration configuration) {
    ServerConfiguration serverConfiguration = new ServerConfiguration();
    Credentials credentials = configuration.getCredentials();
    if (credentials != null) {
      serverConfiguration.setCredentials(credentials);
    }
    serverConfiguration.setProxyUri(configuration.getProxyUri());
    return serverConfiguration;
  }

  private static TfvcClient createProbeClient(final URI serverUri, final Credentials credentials) {
    PluginRestClientSettings.CredentialsLookup credentialsLookup = new PluginRestClientSettings.CredentialsLookup() {
      @Override
      public Credentials getCredentials(URI ignored) {
        return credentials;
      }
    };
    PluginRestClientSettings.AuthSelection auth =
        PluginRestClientSettings.selectStoredCredentialsAuth(serverUri, "true", credentialsLookup);
    if (auth.provider.mode() == TfvcAuthMode.NONE) {
      return null;
    }
    TfvcClientConfig config = TfvcClientConfig.builder(serverUri)
        .project("")
        .apiVersion(PluginRestClientSettings.apiVersion())
        .authProvider(auth.provider)
        .requestTimeout(PluginRestClientSettings.requestTimeout())
        .userAgent(PROBE_USER_AGENT)
        .build();
    return new RestTfvcClient(config);
  }

  private TfsServerUiModel toModel(URI serverUri,
                                   ServerConfiguration configuration,
                                   boolean authCanceled) {
    Credentials credentials = configuration != null ? configuration.getCredentials() : null;
    TfsServerAuthStatus authStatus = authStatus(serverUri, credentials, authCanceled);
    boolean proxyConfigured = configuration != null && hasText(configuration.getProxyUri());
    boolean proxyInaccessible = configuration != null && configuration.isProxyInaccessible();
    return new TfsServerUiModel(
        serverUri,
        SecretRedactor.redactUri(serverUri),
        authStatus,
        proxyConfigured,
        proxyInaccessible,
        WORKSPACE_UNSUPPORTED_MESSAGE);
  }

  private TfsServerAuthStatus authStatus(URI serverUri, final Credentials credentials, boolean authCanceled) {
    TfvcAuthMode mode = nonRefreshingAuthMode(credentials);
    boolean storedCredentialsPresent = credentials != null;
    boolean passwordPresent = credentials != null && credentials.getPassword() != null;
    return new TfsServerAuthStatus(
        mode,
        displayText(mode, credentials),
        mode != TfvcAuthMode.NONE,
        storedCredentialsPresent,
        passwordPresent,
        authCanceled);
  }

  private static TfvcAuthMode nonRefreshingAuthMode(Credentials credentials) {
    if (hasText(System.getProperty(PluginRestClientSettings.PROP_PAT)) ||
        hasText(System.getenv(PluginRestClientSettings.ENV_PAT))) {
      return TfvcAuthMode.PAT;
    }
    if (hasText(System.getProperty(PluginRestClientSettings.PROP_BEARER)) ||
        hasText(System.getenv(PluginRestClientSettings.ENV_BEARER))) {
      return TfvcAuthMode.BEARER;
    }
    EntraOAuthTokenSet tokenSet = EntraOAuthCredentials.parse(credentials);
    if (tokenSet != null && (tokenSet.hasUsableAccessToken(Instant.now(), 0L) || tokenSet.canRefresh())) {
      return TfvcAuthMode.ENTRA_OAUTH;
    }
    String enabled = PluginRestClientSettings.value(
        PluginRestClientSettings.PROP_ENABLED,
        PluginRestClientSettings.ENV_ENABLED,
        "auto").trim();
    if (credentials != null &&
        credentials.getPassword() != null &&
        credentials.getType() == Credentials.Type.Alternate &&
        ("auto".equalsIgnoreCase(enabled) || "true".equalsIgnoreCase(enabled) || "1".equals(enabled))) {
      return TfvcAuthMode.BASIC;
    }
    return TfvcAuthMode.NONE;
  }

  private static String displayText(TfvcAuthMode mode, Credentials credentials) {
    if (mode == TfvcAuthMode.PAT) {
      return "PAT";
    }
    if (mode == TfvcAuthMode.BEARER) {
      return "Bearer";
    }
    if (mode == TfvcAuthMode.ENTRA_OAUTH) {
      return "Microsoft Entra SSO";
    }
    if (mode == TfvcAuthMode.BASIC) {
      return "Basic/alternate-compatible";
    }
    if (credentials != null && credentials.getType() == Credentials.Type.EntraOAuth) {
      return "Microsoft Entra SSO configured; sign in again if REST connection is unavailable.";
    }
    if (credentials == null) {
      return "None";
    }
    if (credentials.getType() == Credentials.Type.NtlmNative) {
      return "Native/NTLM credentials configured; REST test requires PAT, Bearer, or forced Basic.";
    }
    if (credentials.getType() == Credentials.Type.NtlmExplicit) {
      return "Explicit NTLM credentials configured; REST test requires PAT, Bearer, or forced Basic.";
    }
    if (credentials.getType() == Credentials.Type.Alternate && credentials.getPassword() == null) {
      return "Alternate credentials configured without stored password.";
    }
    return "No REST-capable credentials";
  }

  private static URI parseServerUri(String value) {
    if (!hasText(value)) {
      return null;
    }
    try {
      return URI.create(value.trim());
    } catch (IllegalArgumentException ignored) {
      return null;
    }
  }

  private static String configKey(URI serverUri) {
    String uriString = serverUri.toString();
    return uriString.endsWith("/") ? uriString : uriString + "/";
  }

  private static boolean hasText(String value) {
    return value != null && !value.trim().isEmpty();
  }

  private static String redactMessage(String message) {
    if (message == null || message.isEmpty()) {
      return "No details available.";
    }
    return SecretRedactor.redact(message);
  }

  interface ConfigSource {
    Map<String, ServerConfiguration> configurations();

    boolean isAuthCanceled(URI serverUri);

    void save(URI serverUri, ServerConfiguration configuration);

    void replace(URI oldServerUri, URI newServerUri, ServerConfiguration configuration);

    void remove(URI serverUri);
  }

  public interface ClientFactory {
    TfvcClient create(URI serverUri);
  }

  private static final class ManagerConfigSource implements ConfigSource {
    @Override
    public Map<String, ServerConfiguration> configurations() {
      return TFSConfigurationManager.getInstance().getRuntimeConfigurations();
    }

    @Override
    public boolean isAuthCanceled(URI serverUri) {
      return TFSConfigurationManager.getInstance().isAuthCanceled(serverUri);
    }

    @Override
    public void save(URI serverUri, ServerConfiguration configuration) {
      TFSConfigurationManager manager = TFSConfigurationManager.getInstance();
      if (tryStoreConfiguration(manager, serverUri, configuration)) {
        return;
      }
      throw new IllegalStateException("Cannot store TFS server configuration in this runtime.");
    }

    @Override
    public void replace(URI oldServerUri, URI newServerUri, ServerConfiguration configuration) {
      TFSConfigurationManager manager = TFSConfigurationManager.getInstance();
      if (tryReplaceConfiguration(manager, oldServerUri, newServerUri, configuration)) {
        return;
      }
      throw new IllegalStateException("Cannot replace TFS server configuration in this runtime.");
    }

    @Override
    public void remove(URI serverUri) {
      TFSConfigurationManager.getInstance().remove(serverUri);
    }

    private boolean tryStoreConfiguration(TFSConfigurationManager manager,
                                          URI serverUri,
                                          ServerConfiguration configuration) {
      try {
        Method method = manager.getClass().getMethod("storeConfiguration", URI.class, ServerConfiguration.class);
        method.invoke(manager, serverUri, configuration);
        return true;
      } catch (ReflectiveOperationException e) {
        Throwable cause = e.getCause();
        if (cause instanceof RuntimeException) {
          throw (RuntimeException) cause;
        }
        return false;
      } catch (RuntimeException e) {
        throw e;
      }
    }

    private boolean tryReplaceConfiguration(TFSConfigurationManager manager,
                                            URI oldServerUri,
                                            URI newServerUri,
                                            ServerConfiguration configuration) {
      try {
        Method method = manager.getClass().getMethod(
            "replaceConfiguration",
            URI.class,
            URI.class,
            ServerConfiguration.class);
        method.invoke(manager, oldServerUri, newServerUri, configuration);
        return true;
      } catch (ReflectiveOperationException e) {
        Throwable cause = e.getCause();
        if (cause instanceof RuntimeException) {
          throw (RuntimeException) cause;
        }
        return false;
      } catch (RuntimeException e) {
        throw e;
      }
    }
  }

  private static final class StaticConfigSource implements ConfigSource {
    private final Map<String, ServerConfiguration> configurations;

    private StaticConfigSource(Map<String, ServerConfiguration> configurations) {
      this.configurations = configurations == null
          ? Collections.<String, ServerConfiguration>emptyMap()
          : new LinkedHashMap<String, ServerConfiguration>(configurations);
    }

    @Override
    public Map<String, ServerConfiguration> configurations() {
      return configurations;
    }

    @Override
    public boolean isAuthCanceled(URI serverUri) {
      return false;
    }

    @Override
    public void save(URI serverUri, ServerConfiguration configuration) {
      configurations.put(configKey(serverUri), configuration);
    }

    @Override
    public void replace(URI oldServerUri, URI newServerUri, ServerConfiguration configuration) {
      configurations.remove(configKey(oldServerUri));
      configurations.put(configKey(newServerUri), configuration);
    }

    @Override
    public void remove(URI serverUri) {
      configurations.remove(configKey(serverUri));
    }
  }

  private static final class DefaultClientFactory implements ClientFactory {
    @Override
    public TfvcClient create(URI serverUri) {
      return new PluginTfvcClientFactory(serverUri).clientForPath("$/");
    }
  }
}
