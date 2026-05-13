package org.jetbrains.tfsIntegration.core.tfs.modern;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.tfvc.Json;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;

public final class EntraOAuthTokenSet {
  public static final String AZURE_DEVOPS_RESOURCE_ID = "499b84ac-1321-427f-aa17-267ca6975798";
  public static final String AZURE_DEVOPS_RESOURCE_URI = "https://app.vssps.visualstudio.com";
  public static final String DEFAULT_SCOPE = "offline_access " + AZURE_DEVOPS_RESOURCE_ID + "/.default";
  public static final String DEFAULT_TENANT = "organizations";
  private static final String GENERIC_ACCOUNT_NAME = "Microsoft Entra account";
  private static final Pattern VALID_TENANT = Pattern.compile(
      "(?i)(organizations|common|[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}|[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+)");

  private final String tenantId;
  private final String clientId;
  private final String scope;
  private final String accessToken;
  private final String refreshToken;
  private final long expiresAtEpochSeconds;
  private final String accountName;
  private final String accountCacheKey;

  public EntraOAuthTokenSet(String tenantId,
                            String clientId,
                            String scope,
                            String accessToken,
                            @Nullable String refreshToken,
                            long expiresAtEpochSeconds,
                            @Nullable String accountName) {
    this(tenantId, clientId, scope, accessToken, refreshToken, expiresAtEpochSeconds, accountName, null);
  }

  private EntraOAuthTokenSet(String tenantId,
                             String clientId,
                             String scope,
                             String accessToken,
                             @Nullable String refreshToken,
                             long expiresAtEpochSeconds,
                             @Nullable String accountName,
                             @Nullable String accountCacheKey) {
    this.tenantId = normalizeTenant(tenantId);
    this.clientId = clean(clientId);
    this.scope = clean(scope);
    this.accessToken = clean(accessToken);
    this.refreshToken = clean(refreshToken);
    this.expiresAtEpochSeconds = expiresAtEpochSeconds;
    this.accountName = clean(accountName);
    this.accountCacheKey = stableAccountCacheKey(accountCacheKey, this.accessToken, this.refreshToken, this.accountName);
  }

  public static EntraOAuthTokenSet fromTokenResponse(String tenantId,
                                                     String clientId,
                                                     String scope,
                                                     Map<String, Object> json,
                                                     @Nullable String previousRefreshToken) throws TfvcException {
    String accessToken = Json.asString(json.get("access_token"));
    if (!hasText(accessToken)) {
      throw new TfvcException("Microsoft Entra token response did not include an access token.");
    }
    String refreshToken = Json.asString(json.get("refresh_token"));
    if (refreshToken == null || refreshToken.trim().isEmpty()) {
      refreshToken = previousRefreshToken;
    }
    Long expiresIn = Json.asLongOrNull(json.get("expires_in"));
    long expiresAt = Instant.now().getEpochSecond() + (expiresIn == null ? 3600L : Math.max(0L, expiresIn.longValue()));
    String account = accountNameFromToken(accessToken);
    return new EntraOAuthTokenSet(tenantId, clientId, scope, accessToken, refreshToken, expiresAt, account);
  }

  public static EntraOAuthTokenSet parse(String serialized) throws TfvcException {
    Map<String, Object> json = Json.asObject(Json.parse(serialized));
    return new EntraOAuthTokenSet(
        Json.asString(json.get("tenantId")),
        Json.asString(json.get("clientId")),
        Json.asString(json.get("scope")),
        Json.asString(json.get("accessToken")),
        Json.asString(json.get("refreshToken")),
        longValue(json.get("expiresAtEpochSeconds")),
        Json.asString(json.get("accountName")),
        Json.asString(json.get("accountCacheKey")));
  }

  public String serialize() {
    Map<String, Object> json = new LinkedHashMap<String, Object>();
    json.put("tenantId", tenantId);
    json.put("clientId", clientId);
    json.put("scope", scope);
    json.put("accessToken", accessToken);
    json.put("refreshToken", refreshToken);
    json.put("expiresAtEpochSeconds", Long.valueOf(expiresAtEpochSeconds));
    json.put("accountName", accountName);
    json.put("accountCacheKey", accountCacheKey);
    return Json.stringify(json);
  }

  public boolean hasUsableAccessToken(Instant now, long skewSeconds) {
    return hasText(accessToken) && expiresAtEpochSeconds > now.getEpochSecond() + Math.max(0L, skewSeconds);
  }

  public boolean canRefresh() {
    return hasText(refreshToken) && hasText(clientId);
  }

  public String getTenantId() {
    return tenantId;
  }

  public String getClientId() {
    return clientId;
  }

  public String getScope() {
    return scope;
  }

  public String getAccessToken() {
    return accessToken;
  }

  @Nullable
  public String getRefreshToken() {
    return refreshToken;
  }

  public long getExpiresAtEpochSeconds() {
    return expiresAtEpochSeconds;
  }

  public String getAccountName() {
    return hasText(accountName) ? accountName : GENERIC_ACCOUNT_NAME;
  }

  public String getAccountCacheKey() {
    return hasText(accountCacheKey) ? accountCacheKey : "unknown";
  }

  public EntraOAuthTokenSet withAccountName(String accountName) {
    return new EntraOAuthTokenSet(
        tenantId,
        clientId,
        scope,
        accessToken,
        refreshToken,
        expiresAtEpochSeconds,
        accountName,
        accountCacheKey);
  }

  EntraOAuthTokenSet withAccountCacheKeyFrom(@Nullable EntraOAuthTokenSet source) {
    if (source == null) {
      return this;
    }
    String sourceAccessTokenIdentity = accessTokenIdentity(source.accessToken);
    String refreshedAccessTokenIdentity = accessTokenIdentity(accessToken);
    if (hasText(sourceAccessTokenIdentity)) {
      if (!hasText(refreshedAccessTokenIdentity) ||
          !sourceAccessTokenIdentity.equals(refreshedAccessTokenIdentity)) {
        return this;
      }
    }
    if (!hasText(sourceAccessTokenIdentity) && hasText(refreshedAccessTokenIdentity) &&
        !sameNonGenericAccountName(source.accountName, accountName)) {
      return this;
    }
    return new EntraOAuthTokenSet(
        tenantId,
        clientId,
        scope,
        accessToken,
        refreshToken,
        expiresAtEpochSeconds,
        accountName,
        source.getAccountCacheKey());
  }

  private static boolean sameNonGenericAccountName(@Nullable String left, @Nullable String right) {
    String cleanLeft = clean(left);
    String cleanRight = clean(right);
    return hasText(cleanLeft) &&
        hasText(cleanRight) &&
        !GENERIC_ACCOUNT_NAME.equals(cleanLeft) &&
        !GENERIC_ACCOUNT_NAME.equals(cleanRight) &&
        cleanLeft.equals(cleanRight);
  }

  public static String normalizeTenant(String value) {
    String tenant = clean(value);
    return hasText(tenant) ? tenant : DEFAULT_TENANT;
  }

  public static String requireValidTenant(String value) throws TfvcException {
    String tenant = normalizeTenant(value);
    if (!VALID_TENANT.matcher(tenant).matches()) {
      throw new TfvcException("Microsoft Entra tenant is malformed.");
    }
    return tenant;
  }

  public static String defaultScope() {
    return PluginRestClientSettings.value(
        PluginRestClientSettings.PROP_ENTRA_SCOPE,
        PluginRestClientSettings.ENV_ENTRA_SCOPE,
        DEFAULT_SCOPE);
  }

  static String accountNameFromToken(String accessToken) {
    Map<String, Object> claims = claimsFromToken(accessToken);
    String value = firstText(claims, "preferred_username", "upn", "unique_name", "email", "name", "appid");
    return value == null ? "" : value;
  }

  private static String stableAccountCacheKey(@Nullable String configuredAccountCacheKey,
                                              String accessToken,
                                              @Nullable String refreshToken,
                                              @Nullable String accountName) {
    String configured = clean(configuredAccountCacheKey);
    if (hasText(configured)) {
      return configured;
    }
    String accessTokenIdentity = accessTokenIdentity(accessToken);
    if (hasText(accessTokenIdentity)) {
      return accessTokenIdentity;
    }
    String account = clean(accountName);
    if (hasText(account) && !GENERIC_ACCOUNT_NAME.equals(account)) {
      return "account:" + account;
    }
    if (hasText(refreshToken)) {
      return "refresh:" + secretFingerprint(refreshToken);
    }
    if (hasText(accessToken)) {
      return "access:" + secretFingerprint(accessToken);
    }
    return "unknown";
  }

  private static String accessTokenIdentity(String accessToken) {
    Map<String, Object> claims = claimsFromToken(accessToken);
    String tenant = firstText(claims, "tid");
    String objectId = firstText(claims, "oid", "sub");
    if (hasText(tenant) && hasText(objectId)) {
      return tenant + "/" + objectId;
    }
    if (hasText(objectId)) {
      return objectId;
    }
    String value = firstText(claims, "preferred_username", "upn", "unique_name", "email", "name", "appid");
    return hasText(value) ? "account:" + value : "";
  }

  private static Map<String, Object> claimsFromToken(String accessToken) {
    if (!hasText(accessToken)) {
      return new LinkedHashMap<String, Object>();
    }
    String[] parts = accessToken.split("\\.");
    if (parts.length < 2) {
      return new LinkedHashMap<String, Object>();
    }
    try {
      byte[] payload = Base64.getUrlDecoder().decode(pad(parts[1]));
      return Json.asObject(Json.parse(new String(payload, StandardCharsets.UTF_8)));
    } catch (RuntimeException ignored) {
      return new LinkedHashMap<String, Object>();
    } catch (TfvcException ignored) {
      return new LinkedHashMap<String, Object>();
    }
  }

  private static String firstText(Map<String, Object> map, String... keys) {
    for (String key : keys) {
      String value = Json.asString(map.get(key));
      if (hasText(value)) {
        return value;
      }
    }
    return null;
  }

  private static String pad(String value) {
    int remainder = value.length() % 4;
    if (remainder == 0) {
      return value;
    }
    StringBuilder result = new StringBuilder(value);
    for (int i = remainder; i < 4; i++) {
      result.append('=');
    }
    return result.toString();
  }

  private static long longValue(Object value) {
    Long result = Json.asLongOrNull(value);
    return result == null ? 0L : result.longValue();
  }

  private static boolean hasText(String value) {
    return value != null && !value.trim().isEmpty();
  }

  private static String clean(String value) {
    return value == null ? "" : value.trim();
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
}
