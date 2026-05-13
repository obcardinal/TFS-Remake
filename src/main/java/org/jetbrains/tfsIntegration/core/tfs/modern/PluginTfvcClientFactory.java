package org.jetbrains.tfsIntegration.core.tfs.modern;

import com.intellij.openapi.diagnostic.Logger;
import java.net.URI;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcClientConfig;
import org.jetbrains.tfsIntegration.tfvc.TfvcAuthMode;

public final class PluginTfvcClientFactory implements TfvcClientProvider {
  private static final Logger LOG = Logger.getInstance(PluginTfvcClientFactory.class);
  private static final String USER_AGENT = "tfsIntegration-modern-tfvc/193.6911.30";

  private final URI serverUri;
  private final PluginRestClientSettings.CredentialsLookup credentialsLookup;
  private final Map<PluginRestClientSettings.ClientKey, TfvcClient> clientsBySettings =
      new ConcurrentHashMap<PluginRestClientSettings.ClientKey, TfvcClient>();

  public PluginTfvcClientFactory(URI serverUri) {
    this(serverUri, PluginRestClientSettings.CONFIGURATION_CREDENTIALS);
  }

  PluginTfvcClientFactory(URI serverUri, PluginRestClientSettings.CredentialsLookup credentialsLookup) {
    this.serverUri = serverUri;
    this.credentialsLookup = credentialsLookup;
  }

  @Override
  public TfvcClient clientForPath(String serverPath) {
    String project = PluginRestClientSettings.projectForPath(serverPath);
    PluginRestClientSettings.ClientSettings settings = settings(project);
    if (settings.disabled != null) {
      if (LOG.isDebugEnabled()) {
        LOG.debug("Modern TFVC REST client disabled: " + settings.disabled.message);
      }
      return null;
    }
    return clientsBySettings.computeIfAbsent(settings.key, key -> createClient(settings));
  }

  public boolean isEnabledForPath(String serverPath) {
    return clientForPath(serverPath) != null;
  }

  @Override
  public TfvcAuthMode authModeForPath(String serverPath) {
    return settings(PluginRestClientSettings.projectForPath(serverPath)).auth.descriptor.mode();
  }

  @Override
  public String legacyFallbackBlockedReason(String serverPath) {
    if (PluginRestClientSettings.isStoredEntraOAuth(serverUri, credentialsLookup) ||
        authModeForPath(serverPath) == TfvcAuthMode.ENTRA_OAUTH) {
      return "Microsoft Entra credentials are REST-only.";
    }
    return null;
  }

  private TfvcClient createClient(PluginRestClientSettings.ClientSettings settings) {
    TfvcClientConfig config = TfvcClientConfig.builder(serverUri)
        .project(settings.project)
        .apiVersion(settings.apiVersion)
        .authProvider(settings.auth.provider)
        .requestTimeout(settings.requestTimeout)
        .userAgent(settings.userAgent)
        .build();
    if (LOG.isDebugEnabled()) {
      LOG.debug("Modern TFVC REST client created: projectSet=" + !settings.project.isEmpty() +
          " authMode=" + settings.auth.descriptor.mode().name().toLowerCase());
    }
    return new RestTfvcClient(config);
  }

  private PluginRestClientSettings.ClientSettings settings(String project) {
    return PluginRestClientSettings.clientSettings(serverUri, project, USER_AGENT,
        "no REST-capable auth found; legacy SDK remains active", credentialsLookup);
  }
}
