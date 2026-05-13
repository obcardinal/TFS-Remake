package org.jetbrains.tfsIntegration.core.tfs.modern;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import org.jetbrains.tfsIntegration.core.configuration.Credentials;
import org.jetbrains.tfsIntegration.core.configuration.TFSConfigurationManager;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlPath;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcAuthMode;
import org.jetbrains.tfsIntegration.tfvc.TfvcAuthProvider;

public final class PluginRestClientSettings {
  public static final String PROP_ENABLED = "tfsIntegration.tfvc.rest.enabled";
  public static final String PROP_PROJECT = "tfsIntegration.tfvc.project";
  public static final String PROP_API_VERSION = "tfsIntegration.tfvc.apiVersion";
  public static final String PROP_PAT = "tfsIntegration.tfvc.pat";
  public static final String PROP_BEARER = "tfsIntegration.tfvc.bearerToken";
  public static final String PROP_ENTRA_CLIENT_ID = "tfsIntegration.tfvc.entra.clientId";
  public static final String PROP_ENTRA_TENANT = "tfsIntegration.tfvc.entra.tenant";
  public static final String PROP_ENTRA_SCOPE = "tfsIntegration.tfvc.entra.scope";
  public static final String PROP_TIMEOUT_SECONDS = "tfsIntegration.tfvc.timeoutSeconds";
  public static final String ENV_ENABLED = "TFVC_REST_ENABLED";
  public static final String ENV_PROJECT = "TFVC_PROJECT";
  public static final String ENV_API_VERSION = "TFVC_API_VERSION";
  public static final String ENV_PAT = "TFVC_REST_PAT";
  public static final String ENV_BEARER = "TFVC_REST_BEARER";
  public static final String ENV_ENTRA_CLIENT_ID = "TFVC_ENTRA_CLIENT_ID";
  public static final String ENV_ENTRA_TENANT = "TFVC_ENTRA_TENANT";
  public static final String ENV_ENTRA_SCOPE = "TFVC_ENTRA_SCOPE";

  static final CredentialsLookup CONFIGURATION_CREDENTIALS = new CredentialsLookup() {
    @Override
    public Credentials getCredentials(URI serverUri) {
      return TFSConfigurationManager.getInstance().getCredentials(serverUri);
    }
  };

  private PluginRestClientSettings() {
  }

  static String configuredProject() {
    return value(PROP_PROJECT, ENV_PROJECT, "");
  }

  static String apiVersion() {
    return value(PROP_API_VERSION, ENV_API_VERSION, "7.1");
  }

  static Duration requestTimeout() {
    return Duration.ofSeconds(longValue(PROP_TIMEOUT_SECONDS, 30L));
  }

  static String projectForPath(String serverPath) {
    String configuredProject = configuredProject();
    if (hasText(configuredProject)) {
      return configuredProject.trim();
    }
    if (serverPath == null || !serverPath.startsWith("$/")) {
      return "";
    }
    String teamProject = VersionControlPath.getTeamProject(serverPath);
    if (teamProject == null) {
      return "";
    }
    if (teamProject.startsWith("$/")) {
      return teamProject.substring(2);
    }
    return teamProject;
  }

  static ClientSettings clientSettings(URI serverUri,
                                       String project,
                                       String userAgent,
                                       String noAuthDisabledMessage,
                                       CredentialsLookup credentialsLookup) {
    String enabled = value(PROP_ENABLED, ENV_ENABLED, "auto").trim();
    AuthSelection auth = selectAuth(serverUri, enabled, credentialsLookup);
    DisabledReason disabled = disabledReason(enabled, auth, noAuthDisabledMessage);
    String apiVersion = apiVersion();
    Duration timeout = requestTimeout();
    ClientKey key = new ClientKey(serverUri, project, apiVersion, timeout, userAgent, auth.descriptor);
    return new ClientSettings(project, apiVersion, timeout, userAgent, auth, key, disabled);
  }

  static DisabledReason disabledReason(String enabled, AuthSelection auth, String noAuthDisabledMessage) {
    if ("false".equalsIgnoreCase(enabled) || "0".equals(enabled)) {
      return new DisabledReason("disabled by " + PROP_ENABLED + "/" + ENV_ENABLED);
    }
    boolean forced = isForcedEnabled(enabled);
    if (auth.provider.mode() == TfvcAuthMode.NONE && !forced) {
      return new DisabledReason(noAuthDisabledMessage);
    }
    return null;
  }

  static AuthSelection selectAuth(URI serverUri, String enabled, CredentialsLookup credentialsLookup) {
    String pat = System.getProperty(PROP_PAT);
    if (hasText(pat)) {
      return new AuthSelection(TfvcAuthProvider.pat(pat), AuthDescriptor.secret(TfvcAuthMode.PAT, "system-property:" + PROP_PAT, pat));
    }
    pat = System.getenv(ENV_PAT);
    if (hasText(pat)) {
      return new AuthSelection(TfvcAuthProvider.pat(pat), AuthDescriptor.secret(TfvcAuthMode.PAT, "environment:" + ENV_PAT, pat));
    }

    String bearer = System.getProperty(PROP_BEARER);
    if (hasText(bearer)) {
      return new AuthSelection(TfvcAuthProvider.bearer(bearer), AuthDescriptor.secret(TfvcAuthMode.BEARER, "system-property:" + PROP_BEARER, bearer));
    }
    bearer = System.getenv(ENV_BEARER);
    if (hasText(bearer)) {
      return new AuthSelection(TfvcAuthProvider.bearer(bearer), AuthDescriptor.secret(TfvcAuthMode.BEARER, "environment:" + ENV_BEARER, bearer));
    }

    return selectStoredCredentialsAuth(serverUri, enabled, credentialsLookup);
  }

  static AuthSelection selectStoredCredentialsAuth(URI serverUri, String enabled, CredentialsLookup credentialsLookup) {
    Credentials credentials = credentialsLookup.getCredentials(serverUri);
    if (EntraOAuthCredentials.isEntraOAuth(credentials)) {
      EntraOAuthTokenSet tokenSet = EntraOAuthCredentials.parse(credentials);
      if (tokenSet != null && (tokenSet.hasUsableAccessToken(Instant.now(), 0L) || tokenSet.canRefresh())) {
        return new AuthSelection(
            new RefreshingEntraAuthProvider(serverUri, credentialsLookup, tokenSet),
            AuthDescriptor.secret(TfvcAuthMode.ENTRA_OAUTH,
                "stored-credentials:" + Credentials.Type.EntraOAuth.name(),
                tokenSet.getTenantId() + "\n" + tokenSet.getClientId() + "\n" +
                    tokenSet.getScope() + "\n" + tokenSet.getAccountCacheKey()));
      }
    }
    if (credentials != null && credentials.getPassword() != null) {
      Credentials.Type type = credentials.getType();
      if (type != Credentials.Type.EntraOAuth && (type == Credentials.Type.Alternate || isForcedEnabled(enabled))) {
        String user = credentials.getQualifiedUsername();
        String password = credentials.getPassword();
        return new AuthSelection(TfvcAuthProvider.basic(user, password),
            AuthDescriptor.secret(TfvcAuthMode.BASIC, "stored-credentials:" + type.name(), user + "\n" + password));
      }
    }
    return new AuthSelection(TfvcAuthProvider.none(), AuthDescriptor.none());
  }

  static boolean isStoredEntraOAuth(URI serverUri, CredentialsLookup credentialsLookup) {
    return EntraOAuthCredentials.isEntraOAuth(credentialsLookup.getCredentials(serverUri));
  }

  private static final class RefreshingEntraAuthProvider implements TfvcAuthProvider {
    private static final long ACCESS_TOKEN_SKEW_SECONDS = 120L;
    private static final Map<String, Object> REFRESH_LOCKS = new ConcurrentHashMap<String, Object>();
    private final URI serverUri;
    private final CredentialsLookup credentialsLookup;
    private final Object refreshLock;
    private final ProviderIdentity providerIdentity;
    private volatile EntraOAuthTokenSet lastTokenSet;

    private RefreshingEntraAuthProvider(URI serverUri,
                                        CredentialsLookup credentialsLookup,
                                        EntraOAuthTokenSet initialTokenSet) {
      this.serverUri = serverUri;
      this.credentialsLookup = credentialsLookup;
      this.providerIdentity = ProviderIdentity.from(initialTokenSet);
      this.refreshLock = refreshLockFor(serverUri, initialTokenSet);
      this.lastTokenSet = initialTokenSet;
    }

    @Override
    public void apply(java.net.http.HttpRequest.Builder builder)
        throws java.io.IOException, InterruptedException, org.jetbrains.tfsIntegration.tfvc.TfvcException {
      applyWithState(builder);
    }

    @Override
    public TfvcAuthProvider.AuthState applyWithState(java.net.http.HttpRequest.Builder builder)
        throws java.io.IOException, InterruptedException, org.jetbrains.tfsIntegration.tfvc.TfvcException {
      EntraOAuthTokenSet stored = EntraOAuthCredentials.parse(credentialsLookup.getCredentials(serverUri));
      EntraOAuthTokenSet tokenSet = preferredTokenSet(stored);
      if (needsRefresh(tokenSet)) {
        synchronized (refreshLock) {
          Credentials credentials = credentialsLookup.getCredentials(serverUri);
          stored = EntraOAuthCredentials.parse(credentials);
          tokenSet = preferredTokenSet(stored);
          if (needsRefresh(tokenSet)) {
            if (tokenSet != null && tokenSet.hasUsableAccessToken(Instant.now(), 0L) && !tokenSet.canRefresh()) {
              builder.header("Authorization", "Bearer " + tokenSet.getAccessToken());
              return TfvcAuthProvider.AuthState.accessTokenFingerprint(accessTokenFingerprint(tokenSet));
            }
            if (stored == null || !sameIdentity(providerIdentity, stored) || !sameTokenMaterial(tokenSet, stored)) {
              tokenSet = null;
            } else {
              tokenSet = EntraOAuthCredentials.freshTokenSetOrThrow(serverUri, credentials);
              if (tokenSet != null && !sameIdentity(providerIdentity, tokenSet)) {
                tokenSet = null;
              }
            }
          }
          lastTokenSet = tokenSet;
        }
      }
      if (tokenSet == null || !tokenSet.hasUsableAccessToken(Instant.now(), 0L)) {
        throw new org.jetbrains.tfsIntegration.tfvc.TfvcException(
            "Microsoft Entra credentials are unavailable. Sign in again.");
      }
      builder.header("Authorization", "Bearer " + tokenSet.getAccessToken());
      return TfvcAuthProvider.AuthState.accessTokenFingerprint(accessTokenFingerprint(tokenSet));
    }

    @Override
    public TfvcAuthMode mode() {
      return TfvcAuthMode.ENTRA_OAUTH;
    }

    @Override
    public boolean refreshAfterUnauthorized()
        throws java.io.IOException, InterruptedException, org.jetbrains.tfsIntegration.tfvc.TfvcException {
      return refreshAfterUnauthorized(TfvcAuthProvider.AuthState.none());
    }

    @Override
    public boolean refreshAfterUnauthorized(TfvcAuthProvider.AuthState failedState)
        throws java.io.IOException, InterruptedException, org.jetbrains.tfsIntegration.tfvc.TfvcException {
      synchronized (refreshLock) {
        EntraOAuthTokenSet stored = EntraOAuthCredentials.parse(credentialsLookup.getCredentials(serverUri));
        boolean storedMatchesProvider = stored != null && sameIdentity(providerIdentity, stored);
        EntraOAuthTokenSet current = preferredTokenSet(stored);
        if (current != null &&
            current.hasUsableAccessToken(Instant.now(), 0L) &&
            failedState != null &&
            failedState.hasAccessTokenFingerprint() &&
            !Objects.equals(failedState.getAccessTokenFingerprint(), accessTokenFingerprint(current))) {
          lastTokenSet = current;
          return true;
        }
        if (!storedMatchesProvider || current == null || !sameIdentity(providerIdentity, current) || !current.canRefresh()) {
          return false;
        }
        EntraOAuthTokenSet tokenSet = EntraOAuthCredentials.refreshTokenSetOrThrow(
            serverUri,
            EntraOAuthCredentials.create(current));
        if (tokenSet == null || !sameIdentity(providerIdentity, tokenSet)) {
          return false;
        }
        lastTokenSet = tokenSet;
        return true;
      }
    }

    private EntraOAuthTokenSet preferredTokenSet(EntraOAuthTokenSet stored) {
      if (stored == null || !sameIdentity(providerIdentity, stored)) {
        lastTokenSet = null;
        return null;
      }
      EntraOAuthTokenSet cached = lastTokenSet;
      if (cached == null || !sameIdentity(cached, stored) || !sameTokenMaterial(cached, stored)) {
        lastTokenSet = stored;
        return stored;
      }
      return cached;
    }

    private static boolean needsRefresh(EntraOAuthTokenSet tokenSet) {
      return tokenSet == null ||
          (tokenSet.canRefresh() && !tokenSet.hasUsableAccessToken(Instant.now(), ACCESS_TOKEN_SKEW_SECONDS)) ||
          (!tokenSet.canRefresh() && !tokenSet.hasUsableAccessToken(Instant.now(), 0L));
    }

    private static Object refreshLockFor(URI serverUri, EntraOAuthTokenSet tokenSet) {
      StringBuilder key = new StringBuilder();
      key.append("server:").append(refreshLockServerKey(serverUri));
      if (tokenSet != null) {
        key.append('\n').append(tokenSet.getTenantId())
            .append('\n').append(tokenSet.getClientId())
            .append('\n').append(tokenSet.getScope());
      }
      return REFRESH_LOCKS.computeIfAbsent(key.toString(), value -> new Object());
    }

    private static String refreshLockServerKey(URI serverUri) {
      return serverUri == null ? "" : secretFingerprint(normalizedCredentialServerUri(serverUri));
    }

    private static String normalizedCredentialServerUri(URI serverUri) {
      try {
        URI safeUri = new URI(
            serverUri.getScheme(),
            null,
            serverUri.getHost(),
            serverUri.getPort(),
            serverUri.getPath(),
            null,
            null);
        return withTrailingSlash(safeUri.toString());
      } catch (URISyntaxException ignored) {
        return fallbackCredentialServerUri(serverUri);
      }
    }

    private static String fallbackCredentialServerUri(URI serverUri) {
      StringBuilder result = new StringBuilder();
      if (hasText(serverUri.getScheme())) {
        result.append(serverUri.getScheme()).append("://");
      }
      if (hasText(serverUri.getHost())) {
        result.append(serverUri.getHost());
      }
      if (serverUri.getPort() >= 0) {
        result.append(':').append(serverUri.getPort());
      }
      if (hasText(serverUri.getPath())) {
        result.append(serverUri.getPath());
      }
      return withTrailingSlash(result.toString());
    }

    private static String withTrailingSlash(String value) {
      return value.endsWith("/") ? value : value + "/";
    }

    private static boolean sameIdentity(ProviderIdentity left, EntraOAuthTokenSet right) {
      return left != null && right != null &&
          Objects.equals(left.tenantId, right.getTenantId()) &&
          Objects.equals(left.clientId, right.getClientId()) &&
          Objects.equals(left.scope, right.getScope()) &&
          Objects.equals(left.accountCacheKey, right.getAccountCacheKey());
    }

    private static boolean sameIdentity(EntraOAuthTokenSet left, EntraOAuthTokenSet right) {
      return EntraOAuthCredentials.sameIdentity(left, right);
    }

    private static boolean sameTokenMaterial(EntraOAuthTokenSet left, EntraOAuthTokenSet right) {
      return left != null && right != null &&
          Objects.equals(left.getAccessToken(), right.getAccessToken()) &&
          Objects.equals(left.getRefreshToken(), right.getRefreshToken()) &&
          left.getExpiresAtEpochSeconds() == right.getExpiresAtEpochSeconds();
    }

    private static String accessTokenFingerprint(EntraOAuthTokenSet tokenSet) {
      return tokenSet == null ? "" : secretFingerprint(tokenSet.getAccessToken());
    }

    private static final class ProviderIdentity {
      private final String tenantId;
      private final String clientId;
      private final String scope;
      private final String accountCacheKey;

      private ProviderIdentity(String tenantId, String clientId, String scope, String accountCacheKey) {
        this.tenantId = tenantId;
        this.clientId = clientId;
        this.scope = scope;
        this.accountCacheKey = accountCacheKey;
      }

      private static ProviderIdentity from(EntraOAuthTokenSet tokenSet) {
        return new ProviderIdentity(
            tokenSet.getTenantId(),
            tokenSet.getClientId(),
            tokenSet.getScope(),
            tokenSet.getAccountCacheKey());
      }
    }
  }

  public static String value(String property, String env, String defaultValue) {
    String sys = System.getProperty(property);
    if (hasText(sys)) {
      return sys;
    }
    String envValue = System.getenv(env);
    if (hasText(envValue)) {
      return envValue;
    }
    return defaultValue;
  }

  static boolean hasText(String value) {
    return value != null && !value.trim().isEmpty();
  }

  private static boolean isForcedEnabled(String enabled) {
    return "true".equalsIgnoreCase(enabled) || "1".equals(enabled);
  }

  private static long longValue(String property, long defaultValue) {
    String value = System.getProperty(property);
    if (!hasText(value)) {
      return defaultValue;
    }
    try {
      return Long.parseLong(value);
    } catch (NumberFormatException ignored) {
      return defaultValue;
    }
  }

  private static String secretFingerprint(String secret) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] bytes = digest.digest(secret.getBytes(StandardCharsets.UTF_8));
      StringBuilder result = new StringBuilder(bytes.length * 2);
      for (byte value : bytes) {
        String hex = Integer.toHexString(value & 0xff);
        if (hex.length() == 1) {
          result.append('0');
        }
        result.append(hex);
      }
      return result.toString();
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 digest is unavailable", e);
    }
  }

  interface CredentialsLookup {
    Credentials getCredentials(URI serverUri);
  }

  static final class ClientSettings {
    final String project;
    final String apiVersion;
    final Duration requestTimeout;
    final String userAgent;
    final AuthSelection auth;
    final ClientKey key;
    final DisabledReason disabled;

    private ClientSettings(String project,
                           String apiVersion,
                           Duration requestTimeout,
                           String userAgent,
                           AuthSelection auth,
                           ClientKey key,
                           DisabledReason disabled) {
      this.project = project;
      this.apiVersion = apiVersion;
      this.requestTimeout = requestTimeout;
      this.userAgent = userAgent;
      this.auth = auth;
      this.key = key;
      this.disabled = disabled;
    }
  }

  static final class AuthSelection {
    final TfvcAuthProvider provider;
    final AuthDescriptor descriptor;

    private AuthSelection(TfvcAuthProvider provider, AuthDescriptor descriptor) {
      this.provider = provider;
      this.descriptor = descriptor;
    }
  }

  static final class AuthDescriptor {
    private final TfvcAuthMode mode;
    private final String source;
    private final String secretFingerprint;

    private AuthDescriptor(TfvcAuthMode mode, String source, String secretFingerprint) {
      this.mode = mode;
      this.source = source;
      this.secretFingerprint = secretFingerprint;
    }

    static AuthDescriptor none() {
      return new AuthDescriptor(TfvcAuthMode.NONE, "none", "");
    }

    static AuthDescriptor secret(TfvcAuthMode mode, String source, String secret) {
      return new AuthDescriptor(mode, source, secretFingerprint(secret));
    }

    TfvcAuthMode mode() {
      return mode;
    }

    @Override
    public boolean equals(Object o) {
      if (this == o) {
        return true;
      }
      if (!(o instanceof AuthDescriptor)) {
        return false;
      }
      AuthDescriptor that = (AuthDescriptor) o;
      return mode == that.mode &&
          Objects.equals(source, that.source) &&
          Objects.equals(secretFingerprint, that.secretFingerprint);
    }

    @Override
    public int hashCode() {
      return Objects.hash(mode, source, secretFingerprint);
    }

    @Override
    public String toString() {
      return "AuthDescriptor{" +
          "mode=" + mode.name().toLowerCase() +
          ", source='" + source + '\'' +
          ", secretPresent=" + !secretFingerprint.isEmpty() +
          '}';
    }
  }

  static final class ClientKey {
    private final URI serverUri;
    private final String project;
    private final String apiVersion;
    private final Duration requestTimeout;
    private final String userAgent;
    private final AuthDescriptor auth;

    private ClientKey(URI serverUri,
                      String project,
                      String apiVersion,
                      Duration requestTimeout,
                      String userAgent,
                      AuthDescriptor auth) {
      this.serverUri = serverUri;
      this.project = project;
      this.apiVersion = apiVersion;
      this.requestTimeout = requestTimeout;
      this.userAgent = userAgent;
      this.auth = auth;
    }

    AuthDescriptor auth() {
      return auth;
    }

    @Override
    public boolean equals(Object o) {
      if (this == o) {
        return true;
      }
      if (!(o instanceof ClientKey)) {
        return false;
      }
      ClientKey clientKey = (ClientKey) o;
      return Objects.equals(serverUri, clientKey.serverUri) &&
          Objects.equals(project, clientKey.project) &&
          Objects.equals(apiVersion, clientKey.apiVersion) &&
          Objects.equals(requestTimeout, clientKey.requestTimeout) &&
          Objects.equals(userAgent, clientKey.userAgent) &&
          Objects.equals(auth, clientKey.auth);
    }

    @Override
    public int hashCode() {
      return Objects.hash(serverUri, project, apiVersion, requestTimeout, userAgent, auth);
    }

    @Override
    public String toString() {
      return "ClientKey{" +
          "serverUri=" + SecretRedactor.redactUri(serverUri) +
          ", projectSet=" + hasText(project) +
          ", apiVersion='" + apiVersion + '\'' +
          ", timeoutSeconds=" + requestTimeout.getSeconds() +
          ", userAgent='" + userAgent + '\'' +
          ", auth=" + auth +
          '}';
    }
  }

  static final class DisabledReason {
    final String message;

    private DisabledReason(String message) {
      this.message = message;
    }
  }
}
