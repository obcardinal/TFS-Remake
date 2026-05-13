package org.jetbrains.tfsIntegration.core.tfs.modern;

import com.intellij.openapi.diagnostic.Logger;
import java.net.URI;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jetbrains.tfsIntegration.tfvc.TfvcAuthMode;
import org.jetbrains.tfsIntegration.tfvc.TfvcClientConfig;
import org.jetbrains.tfsIntegration.wit.RestWitClient;
import org.jetbrains.tfsIntegration.wit.WitClient;

public final class PluginWitClientFactory implements WitClientProvider {
  private static final Logger LOG = Logger.getInstance(PluginWitClientFactory.class);
  private static final String USER_AGENT = "tfsIntegration-modern-wit/193.6911.30";

  private final URI serverUri;
  private final PluginRestClientSettings.CredentialsLookup credentialsLookup;
  private final Map<PluginRestClientSettings.ClientKey, WitClient> clientsBySettings =
      new ConcurrentHashMap<PluginRestClientSettings.ClientKey, WitClient>();

  public PluginWitClientFactory(URI serverUri) {
    this(serverUri, PluginRestClientSettings.CONFIGURATION_CREDENTIALS);
  }

  PluginWitClientFactory(URI serverUri, PluginRestClientSettings.CredentialsLookup credentialsLookup) {
    this.serverUri = serverUri;
    this.credentialsLookup = credentialsLookup;
  }

  @Override
  public WitClient client() {
    PluginRestClientSettings.ClientSettings settings = settings(PluginRestClientSettings.configuredProject());
    return client(settings);
  }

  @Override
  public WitClient clientForProject(String project) {
    String configuredProject = PluginRestClientSettings.configuredProject();
    PluginRestClientSettings.ClientSettings settings =
        settings(PluginRestClientSettings.hasText(configuredProject) ? configuredProject : project);
    return client(settings);
  }

  @Override
  public TfvcAuthMode authMode() {
    PluginRestClientSettings.ClientSettings settings = settings(PluginRestClientSettings.configuredProject());
    return settings.auth.descriptor.mode();
  }

  @Override
  public String legacyFallbackBlockedReason() {
    if (PluginRestClientSettings.isStoredEntraOAuth(serverUri, credentialsLookup) ||
        authMode() == TfvcAuthMode.ENTRA_OAUTH) {
      return "Microsoft Entra credentials are REST-only.";
    }
    return null;
  }

  private WitClient client(PluginRestClientSettings.ClientSettings settings) {
    if (settings.disabled != null) {
      if (LOG.isDebugEnabled()) {
        LOG.debug("Modern WIT REST client disabled: " + settings.disabled.message);
      }
      return null;
    }
    return clientsBySettings.computeIfAbsent(settings.key, key -> createClient(settings));
  }

  private WitClient createClient(PluginRestClientSettings.ClientSettings settings) {
    TfvcClientConfig config = TfvcClientConfig.builder(serverUri)
        .project(settings.project)
        .apiVersion(settings.apiVersion)
        .authProvider(settings.auth.provider)
        .requestTimeout(settings.requestTimeout)
        .userAgent(settings.userAgent)
        .build();
    if (LOG.isDebugEnabled()) {
      LOG.debug("Modern WIT REST client created: projectSet=" + !config.getProject().isEmpty() +
          " authMode=" + settings.auth.descriptor.mode().name().toLowerCase());
    }
    return new RestWitClient(config);
  }

  private PluginRestClientSettings.ClientSettings settings(String project) {
    return PluginRestClientSettings.clientSettings(serverUri, project, USER_AGENT,
        "no REST-capable auth found; legacy work item SOAP remains active", credentialsLookup);
  }
}
