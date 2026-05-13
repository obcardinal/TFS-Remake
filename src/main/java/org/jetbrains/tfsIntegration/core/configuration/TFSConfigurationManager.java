package org.jetbrains.tfsIntegration.core.configuration;

import com.intellij.notification.Notification;
import com.intellij.notification.NotificationListener;
import com.intellij.notification.NotificationType;
import com.intellij.notification.Notifications;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.ServiceManager;
import com.intellij.openapi.components.Storage;
import com.intellij.openapi.project.Project;
import com.intellij.util.xmlb.annotations.OptionTag;
import com.intellij.util.xmlb.annotations.XMap;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.swing.event.HyperlinkEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.config.TfsServerConnectionHelper;
import org.jetbrains.tfsIntegration.core.TFSBundle;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;
import org.jetbrains.tfsIntegration.core.tfs.Workstation;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

@com.intellij.openapi.components.State(
    name = "org.jetbrains.tfsIntegration.core.configuration.TFSConfigurationManager",
    storages = {@Storage("tfs.xml")}
)
public class TFSConfigurationManager implements PersistentStateComponent<TFSConfigurationManager.State> {
  private static final String TFS_NOTIFICATION_GROUP = "TFS";

  private Map<String, ServerConfiguration> myServersConfig = new HashMap<String, ServerConfiguration>();
  private List<String> myRemovedServerUris = new ArrayList<String>();
  private boolean myUseIdeaHttpProxy = true;
  private boolean mySupportTfsCheckinPolicies = true;
  private boolean mySupportStatefulCheckinPolicies = true;
  private boolean myReportNotInstalledCheckinPolicies = true;

  @NotNull
  public static synchronized TFSConfigurationManager getInstance() {
    TFSConfigurationManager manager = ServiceManager.getService(TFSConfigurationManager.class);
    if (manager == null) {
      throw new IllegalStateException("TFSConfigurationManager service is not available");
    }
    return manager;
  }

  @Nullable
  public synchronized Credentials getCredentials(@NotNull URI serverUri) {
    if (serverUri == null) {
      throw new IllegalArgumentException("serverUri must not be null");
    }
    ServerConfiguration serverConfiguration = getConfiguration(serverUri);
    return serverConfiguration != null
        ? TfsCredentialPasswordStore.loadPassword(serverUri, serverConfiguration.getCredentials())
        : null;
  }

  public synchronized boolean isAuthCanceled(URI serverUri) {
    ServerConfiguration serverConfiguration = getConfiguration(serverUri);
    return serverConfiguration != null && serverConfiguration.getAuthCanceledNotification() != null;
  }

  public synchronized void setAuthCanceled(final URI serverUri, @Nullable Object projectOrComponent) {
    if (isServerRemoved(serverUri)) {
      return;
    }
    ServerConfiguration serverConfiguration = getOrCreateServerConfiguration(serverUri);
    if (serverConfiguration.getAuthCanceledNotification() == null) {
      final Project project = projectOrComponent instanceof Project ? (Project)projectOrComponent : null;
      Notification notification = new Notification(
          TFS_NOTIFICATION_GROUP,
          TFSBundle.message("notification.auth.canceled.title", TfsUtil.getPresentableUri(serverUri)),
          TFSBundle.message("notification.auth.canceled.text"),
          NotificationType.ERROR,
          new NotificationListener() {
            public void hyperlinkUpdate(@NotNull Notification notification, @NotNull HyperlinkEvent event) {
              try {
                TfsServerConnectionHelper.ensureAuthenticated(project, serverUri, true);
                notification.expire();
              } catch (TfsException ignored) {
              }
            }
          }
      );
      serverConfiguration.setAuthCanceledNotification(notification);
      Notifications.Bus.notify(notification, null);
    }
  }

  @Nullable
  public URI getProxyUri(@NotNull URI serverUri) {
    if (serverUri == null) {
      throw new IllegalArgumentException("serverUri must not be null");
    }
    ServerConfiguration serverConfiguration = getConfiguration(serverUri);
    try {
      return serverConfiguration != null && serverConfiguration.getProxyUri() != null
          ? new URI(serverConfiguration.getProxyUri())
          : null;
    } catch (URISyntaxException e) {
      throw new RuntimeException(e);
    }
  }

  public boolean shouldTryProxy(@NotNull URI serverUri) {
    if (serverUri == null) {
      throw new IllegalArgumentException("serverUri must not be null");
    }
    ServerConfiguration serverConfiguration = getConfiguration(serverUri);
    return serverConfiguration != null &&
        serverConfiguration.getProxyUri() != null &&
        !serverConfiguration.isProxyInaccessible();
  }

  public void setProxyInaccessible(@NotNull URI serverUri) {
    if (serverUri == null) {
      throw new IllegalArgumentException("serverUri must not be null");
    }
    getConfiguration(serverUri).setProxyInaccessible();
  }

  public void setProxyUri(@NotNull URI serverUri, @Nullable URI proxyUri) {
    if (serverUri == null) {
      throw new IllegalArgumentException("serverUri must not be null");
    }
    clearRemovedServer(serverUri);
    getOrCreateServerConfiguration(serverUri).setProxyUri(proxyUri != null ? proxyUri.toString() : null);
  }

  public synchronized void storeCredentials(@NotNull URI serverUri, @NotNull Credentials credentials) {
    if (serverUri == null) {
      throw new IllegalArgumentException("serverUri must not be null");
    }
    if (credentials == null) {
      throw new IllegalArgumentException("credentials must not be null");
    }
    clearRemovedServer(serverUri);
    ServerConfiguration serverConfiguration = getOrCreateServerConfiguration(serverUri);
    Credentials previousCredentials = serverConfiguration.getCredentials();
    if (shouldClearPreviousCredentials(serverUri, previousCredentials, credentials)) {
      clearStoredCredentialsOrThrow(serverUri, previousCredentials);
    }
    Credentials safeCredentials = TfsCredentialPasswordStore.persistAndStrip(serverUri, credentials);
    serverConfiguration.setCredentials(safeCredentials);
    final Notification notification = serverConfiguration.getAuthCanceledNotification();
    if (notification != null) {
      expireNotification(notification);
    }
    serverConfiguration.setAuthCanceledNotification(null);
  }

  public synchronized boolean storeCredentialsIfCurrent(@NotNull URI serverUri,
                                                        @Nullable Credentials expected,
                                                        @NotNull Credentials credentials) {
    if (serverUri == null) {
      throw new IllegalArgumentException("serverUri must not be null");
    }
    if (credentials == null) {
      throw new IllegalArgumentException("credentials must not be null");
    }
    if (isServerRemoved(serverUri)) {
      return false;
    }
    Credentials current = getCredentials(serverUri);
    if (!sameCredentials(expected, current)) {
      return false;
    }
    storeCredentials(serverUri, credentials);
    return true;
  }

  public synchronized void storeConfiguration(@NotNull URI serverUri,
                                              @NotNull ServerConfiguration configuration) {
    if (serverUri == null) {
      throw new IllegalArgumentException("serverUri must not be null");
    }
    if (configuration == null) {
      throw new IllegalArgumentException("configuration must not be null");
    }
    clearRemovedServer(serverUri);
    final ServerConfiguration previous = myServersConfig.get(getConfigKey(serverUri));
    if (previous != null && previous.getAuthCanceledNotification() != null) {
      expireNotification(previous.getAuthCanceledNotification());
    }
    ServerConfiguration safeConfiguration = configuration.copy();
    Credentials previousCredentials = previous != null ? previous.getCredentials() : null;
    if (shouldClearPreviousCredentials(serverUri, previousCredentials, safeConfiguration.getCredentials())) {
      clearStoredCredentialsOrThrow(serverUri, previousCredentials);
    }
    if (safeConfiguration.getCredentials() != null) {
      safeConfiguration.setCredentials(TfsCredentialPasswordStore.persistAndStrip(serverUri, safeConfiguration.getCredentials()));
    }
    safeConfiguration.setAuthCanceledNotification(null);
    myServersConfig.put(getConfigKey(serverUri), safeConfiguration);
  }

  public synchronized void replaceConfiguration(@NotNull URI oldServerUri,
                                                @NotNull URI newServerUri,
                                                @NotNull ServerConfiguration configuration) {
    if (oldServerUri == null) {
      throw new IllegalArgumentException("oldServerUri must not be null");
    }
    if (newServerUri == null) {
      throw new IllegalArgumentException("newServerUri must not be null");
    }
    if (configuration == null) {
      throw new IllegalArgumentException("configuration must not be null");
    }
    String oldKey = getConfigKey(oldServerUri);
    String newKey = getConfigKey(newServerUri);
    if (oldKey.equals(newKey)) {
      storeConfiguration(newServerUri, configuration);
      return;
    }
    if (myServersConfig.containsKey(newKey)) {
      throw new IllegalStateException("A TFS server with this URI is already configured.");
    }

    ServerConfiguration oldConfiguration = myServersConfig.get(oldKey);
    if (oldConfiguration == null) {
      storeConfiguration(newServerUri, configuration);
      return;
    }

    ServerConfiguration safeConfiguration = configuration.copy();
    if (safeConfiguration.getCredentials() != null) {
      safeConfiguration.setCredentials(TfsCredentialPasswordStore.persistAndStrip(newServerUri, safeConfiguration.getCredentials()));
    }
    Credentials oldCredentials = oldConfiguration.getCredentials();
    if (oldCredentials != null) {
      clearStoredCredentialsOrThrow(oldServerUri, oldCredentials);
    }

    if (oldConfiguration.getAuthCanceledNotification() != null) {
      expireNotification(oldConfiguration.getAuthCanceledNotification());
    }
    safeConfiguration.setAuthCanceledNotification(null);
    myServersConfig.remove(oldKey);
    myServersConfig.put(newKey, safeConfiguration);
    markServerRemoved(oldServerUri);
    clearRemovedServer(newServerUri);
  }

  public synchronized void resetStoredPasswords() {
    for (Map.Entry<String, ServerConfiguration> entry : myServersConfig.entrySet()) {
      URI serverUri = parseStoredUri(entry.getKey());
      ServerConfiguration serverConfiguration = entry.getValue();
      Credentials credentials = serverConfiguration.getCredentials();
      if (credentials != null) {
        clearStoredCredentialsOrThrow(serverUri, credentials);
        credentials.resetPassword();
      }
    }
  }

  public void loadState(@NotNull State state) {
    if (state == null) {
      throw new IllegalArgumentException("state must not be null");
    }
    myServersConfig = sanitizeLoadedConfigurations(state.config);
    myRemovedServerUris = sanitizeRemovedServerUris(state.removedServerUris);
    myUseIdeaHttpProxy = state.useIdeaHttpProxy;
    mySupportTfsCheckinPolicies = state.supportTfsCheckinPolicies;
    mySupportStatefulCheckinPolicies = state.supportStatefulCheckinPolicies;
    myReportNotInstalledCheckinPolicies = state.reportNotInstalledCheckinPolicies;
  }

  public State getState() {
    State state = new State();
    state.config = sanitizedConfigurationsForState();
    state.removedServerUris = sanitizeRemovedServerUris(myRemovedServerUris);
    state.supportStatefulCheckinPolicies = mySupportStatefulCheckinPolicies;
    state.supportTfsCheckinPolicies = mySupportTfsCheckinPolicies;
    state.useIdeaHttpProxy = myUseIdeaHttpProxy;
    state.reportNotInstalledCheckinPolicies = myReportNotInstalledCheckinPolicies;
    return state;
  }

  public synchronized Map<String, ServerConfiguration> getRuntimeConfigurations() {
    Map<String, ServerConfiguration> result = new HashMap<String, ServerConfiguration>();
    for (Map.Entry<String, ServerConfiguration> entry : myServersConfig.entrySet()) {
      URI serverUri = parseStoredUri(entry.getKey());
      ServerConfiguration configuration = copyConfiguration(entry.getValue());
      if (serverUri != null && configuration.getCredentials() != null) {
        configuration.setCredentials(TfsCredentialPasswordStore.loadPassword(serverUri, configuration.getCredentials()));
      }
      result.put(entry.getKey(), configuration);
    }
    return result;
  }

  private static String getConfigKey(URI serverUri) {
    String uriString = storageSafeServerUri(serverUri).toString();
    return uriString.endsWith("/") ? uriString : uriString + "/";
  }

  static URI storageSafeServerUri(URI serverUri) {
    if (serverUri == null) {
      throw new IllegalArgumentException("serverUri must not be null");
    }
    try {
      return new URI(
          serverUri.getScheme(),
          null,
          serverUri.getHost(),
          serverUri.getPort(),
          serverUri.getPath(),
          null,
          null);
    } catch (URISyntaxException e) {
      throw new IllegalArgumentException("serverUri is malformed", e);
    }
  }

  @Nullable
  private ServerConfiguration getConfiguration(URI serverUri) {
    if (isServerRemoved(serverUri)) {
      return null;
    }
    return myServersConfig.get(getConfigKey(serverUri));
  }

  @NotNull
  private ServerConfiguration getOrCreateServerConfiguration(@NotNull URI serverUri) {
    if (serverUri == null) {
      throw new IllegalArgumentException("serverUri must not be null");
    }
    ServerConfiguration config = myServersConfig.get(getConfigKey(serverUri));
    if (config == null) {
      config = new ServerConfiguration();
      myServersConfig.put(getConfigKey(serverUri), config);
    }
    return config;
  }

  public boolean serverKnown(@NotNull String instanceId) {
    if (instanceId == null) {
      throw new IllegalArgumentException("instanceId must not be null");
    }
    for (ServerInfo server : Workstation.getInstance().getServers()) {
      if (server.getGuid().equalsIgnoreCase(instanceId)) {
        return true;
      }
    }
    return false;
  }

  public synchronized void remove(@NotNull URI serverUri) {
    if (serverUri == null) {
      throw new IllegalArgumentException("serverUri must not be null");
    }
    final ServerConfiguration config = myServersConfig.get(getConfigKey(serverUri));
    if (config != null && config.getAuthCanceledNotification() != null) {
      expireNotification(config.getAuthCanceledNotification());
      config.setAuthCanceledNotification(null);
    }
    if (config != null && config.getCredentials() != null) {
      clearStoredCredentialsOrThrow(serverUri, config.getCredentials());
    }
    myServersConfig.remove(getConfigKey(serverUri));
    markServerRemoved(serverUri);
  }

  public synchronized boolean isServerRemoved(@NotNull URI serverUri) {
    if (serverUri == null) {
      throw new IllegalArgumentException("serverUri must not be null");
    }
    return myRemovedServerUris.contains(getConfigKey(serverUri));
  }

  private void clearRemovedServer(@NotNull URI serverUri) {
    myRemovedServerUris.remove(getConfigKey(serverUri));
  }

  private void markServerRemoved(@NotNull URI serverUri) {
    String key = getConfigKey(serverUri);
    if (!myRemovedServerUris.contains(key)) {
      myRemovedServerUris.add(key);
    }
  }

  static boolean sameCredentials(@Nullable Credentials left, @Nullable Credentials right) {
    if (left == right) {
      return true;
    }
    if (left == null || right == null) {
      return false;
    }
    return left.getType() == right.getType() &&
        Objects.equals(left.getUserName(), right.getUserName()) &&
        Objects.equals(left.getDomain(), right.getDomain()) &&
        Objects.equals(left.getPassword(), right.getPassword()) &&
        left.isStorePassword() == right.isStorePassword();
  }

  private static boolean shouldClearPreviousCredentials(@NotNull URI serverUri,
                                                        @Nullable Credentials previousCredentials,
                                                        @Nullable Credentials newCredentials) {
    if (previousCredentials == null) {
      return false;
    }
    return newCredentials == null ||
        !newCredentials.isStorePassword() ||
        !TfsCredentialPasswordStore.sameEntry(serverUri, previousCredentials, newCredentials);
  }

  private static void clearStoredCredentialsOrThrow(@Nullable URI serverUri, @Nullable Credentials credentials) {
    if (serverUri != null && credentials != null && !TfsCredentialPasswordStore.clear(serverUri, credentials)) {
      throw new IllegalStateException("Cannot clear stored credentials from IntelliJ PasswordSafe.");
    }
  }

  private static void expireNotification(final Notification notification) {
    Runnable expire = new Runnable() {
      public void run() {
        notification.expire();
      }
    };
    if (ApplicationManager.getApplication().isDispatchThread()) {
      expire.run();
    } else {
      ApplicationManager.getApplication().invokeLater(expire);
    }
  }

  private Map<String, ServerConfiguration> sanitizeLoadedConfigurations(Map<String, ServerConfiguration> configurations) {
    Map<String, ServerConfiguration> result = new HashMap<String, ServerConfiguration>();
    if (configurations == null) {
      return result;
    }
    for (Map.Entry<String, ServerConfiguration> entry : configurations.entrySet()) {
      URI serverUri = parseStoredUri(entry.getKey());
      ServerConfiguration configuration = copyConfiguration(entry.getValue());
      if (serverUri != null && configuration.getCredentials() != null) {
        configuration.setCredentials(TfsCredentialPasswordStore.persistAndStrip(serverUri, configuration.getCredentials()));
      }
      result.put(serverUri == null ? entry.getKey() : getConfigKey(serverUri), configuration);
    }
    return result;
  }

  private Map<String, ServerConfiguration> sanitizedConfigurationsForState() {
    Map<String, ServerConfiguration> result = new HashMap<String, ServerConfiguration>();
    for (Map.Entry<String, ServerConfiguration> entry : myServersConfig.entrySet()) {
      URI serverUri = parseStoredUri(entry.getKey());
      ServerConfiguration configuration = copyConfiguration(entry.getValue());
      if (serverUri != null && configuration.getCredentials() != null) {
        configuration.setCredentials(TfsCredentialPasswordStore.persistAndStrip(serverUri, configuration.getCredentials()));
      }
      result.put(serverUri == null ? entry.getKey() : getConfigKey(serverUri), configuration);
    }
    return result;
  }

  private List<String> sanitizeRemovedServerUris(List<String> serverUris) {
    List<String> result = new ArrayList<String>();
    if (serverUris == null) {
      return result;
    }
    for (String value : serverUris) {
      URI serverUri = parseStoredUri(value);
      if (serverUri == null || serverUri.getHost() == null || !isSafeRemovedServerUri(serverUri)) {
        continue;
      }
      String key = getConfigKey(serverUri);
      if (!result.contains(key)) {
        result.add(key);
      }
    }
    return result;
  }

  private static boolean isSafeRemovedServerUri(URI serverUri) {
    String path = serverUri.getPath();
    return serverUri.getUserInfo() == null &&
        serverUri.getRawQuery() == null &&
        serverUri.getRawFragment() == null &&
        (path == null || (path.indexOf('#') < 0 && path.indexOf('?') < 0));
  }

  private static ServerConfiguration copyConfiguration(ServerConfiguration configuration) {
    return configuration == null ? new ServerConfiguration() : configuration.copy();
  }

  @Nullable
  private static URI parseStoredUri(String value) {
    if (value == null) {
      return null;
    }
    try {
      return new URI(value);
    } catch (URISyntaxException e) {
      return null;
    }
  }

  public void setUseIdeaHttpProxy(boolean useIdeaHttpProxy) {
    myUseIdeaHttpProxy = useIdeaHttpProxy;
  }

  public boolean useIdeaHttpProxy() {
    return myUseIdeaHttpProxy;
  }

  public TfsCheckinPoliciesCompatibility getCheckinPoliciesCompatibility() {
    return new TfsCheckinPoliciesCompatibility(
        mySupportStatefulCheckinPolicies,
        mySupportTfsCheckinPolicies,
        myReportNotInstalledCheckinPolicies
    );
  }

  public void setSupportTfsCheckinPolicies(boolean supportTfsCheckinPolicies) {
    mySupportTfsCheckinPolicies = supportTfsCheckinPolicies;
  }

  public void setSupportStatefulCheckinPolicies(boolean supportStatefulCheckinPolicies) {
    mySupportStatefulCheckinPolicies = supportStatefulCheckinPolicies;
  }

  public void setReportNotInstalledCheckinPolicies(boolean reportNotInstalledCheckinPolicies) {
    myReportNotInstalledCheckinPolicies = reportNotInstalledCheckinPolicies;
  }

  public static class State {
    @OptionTag
    @XMap(entryTagName = "server", keyAttributeName = "uri")
    public Map<String, ServerConfiguration> config = new HashMap<String, ServerConfiguration>();
    public List<String> removedServerUris = new ArrayList<String>();
    public boolean useIdeaHttpProxy = true;
    public boolean supportTfsCheckinPolicies = true;
    public boolean supportStatefulCheckinPolicies = true;
    public boolean reportNotInstalledCheckinPolicies = true;
  }
}
