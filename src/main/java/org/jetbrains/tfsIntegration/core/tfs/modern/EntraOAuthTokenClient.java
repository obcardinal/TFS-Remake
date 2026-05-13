package org.jetbrains.tfsIntegration.core.tfs.modern;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jetbrains.tfsIntegration.tfvc.Json;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;

public final class EntraOAuthTokenClient {
  private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
  private static final String DEVICE_CODE_GRANT = "urn:ietf:params:oauth:grant-type:device_code";

  private final HttpClient httpClient;

  public EntraOAuthTokenClient() {
    this(HttpClient.newBuilder()
        .connectTimeout(REQUEST_TIMEOUT)
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build());
  }

  EntraOAuthTokenClient(HttpClient httpClient) {
    this.httpClient = httpClient;
  }

  public DeviceCodeChallenge requestDeviceCode(String tenantId, String clientId, String scope)
      throws IOException, InterruptedException, TfvcException {
    Map<String, String> form = new LinkedHashMap<String, String>();
    form.put("client_id", requireText(clientId, "Microsoft Entra client ID"));
    form.put("scope", requireText(scope, "Microsoft Entra scope"));
    Map<String, Object> json = postForm(deviceCodeUri(tenantId), form, true);
    return new DeviceCodeChallenge(
        requireText(Json.asString(json.get("device_code")), "Microsoft Entra device code"),
        requireText(Json.asString(json.get("user_code")), "Microsoft Entra user code"),
        requireText(Json.asString(json.get("verification_uri")), "Microsoft Entra verification URI"),
        Json.asString(json.get("verification_uri_complete")),
        Json.asString(json.get("message")),
        positiveIntValue(json.get("expires_in"), 900, "Microsoft Entra device-code expiration"),
        boundedIntValue(json.get("interval"), 5, 1, 30, "Microsoft Entra polling interval"));
  }

  public EntraOAuthTokenSet pollDeviceCode(String tenantId,
                                           String clientId,
                                           String scope,
                                           DeviceCodeChallenge challenge,
                                           PollController controller)
      throws IOException, InterruptedException, TfvcException {
    long deadline = System.currentTimeMillis() + challenge.getExpiresInSeconds() * 1000L;
    int intervalSeconds = Math.max(1, challenge.getIntervalSeconds());
    while (System.currentTimeMillis() < deadline) {
      if (controller != null) {
        controller.onPoll("Waiting for Microsoft Entra sign-in...");
      }
      Map<String, String> form = new LinkedHashMap<String, String>();
      form.put("grant_type", DEVICE_CODE_GRANT);
      form.put("client_id", requireText(clientId, "Microsoft Entra client ID"));
      form.put("device_code", requireText(challenge.getDeviceCode(), "Microsoft Entra device code"));
      TokenResponse response = postTokenForm(tokenUri(tenantId), form);
      if (response.success) {
        return EntraOAuthTokenSet.fromTokenResponse(tenantId, clientId, scope, response.body, null);
      }
      String error = Json.asString(response.body.get("error"));
      if ("authorization_pending".equals(error)) {
        sleep(controller, intervalSeconds);
        continue;
      }
      if ("slow_down".equals(error)) {
        intervalSeconds += 5;
        sleep(controller, intervalSeconds);
        continue;
      }
      throw oauthError("Microsoft Entra sign-in failed", response);
    }
    throw new TfvcException("Microsoft Entra sign-in expired before authorization completed.");
  }

  public EntraOAuthTokenSet refresh(EntraOAuthTokenSet tokens)
      throws IOException, InterruptedException, TfvcException {
    Map<String, String> form = new LinkedHashMap<String, String>();
    form.put("grant_type", "refresh_token");
    form.put("client_id", requireText(tokens.getClientId(), "Microsoft Entra client ID"));
    form.put("refresh_token", requireText(tokens.getRefreshToken(), "Microsoft Entra refresh token"));
    form.put("scope", requireText(tokens.getScope(), "Microsoft Entra scope"));
    TokenResponse response = postTokenForm(tokenUri(tokens.getTenantId()), form);
    if (!response.success) {
      throw oauthError("Microsoft Entra token refresh failed", response);
    }
    EntraOAuthTokenSet refreshed = EntraOAuthTokenSet.fromTokenResponse(
        tokens.getTenantId(),
        tokens.getClientId(),
        tokens.getScope(),
        response.body,
        tokens.getRefreshToken())
        .withAccountCacheKeyFrom(tokens);
    if ("Microsoft Entra account".equals(refreshed.getAccountName()) && tokens.getAccountName() != null) {
      return refreshed.withAccountName(tokens.getAccountName());
    }
    return refreshed;
  }

  private static void sleep(PollController controller, int intervalSeconds) throws InterruptedException {
    long millis = Math.max(1, intervalSeconds) * 1000L;
    if (controller != null) {
      controller.sleep(millis);
    } else {
      Thread.sleep(millis);
    }
  }

  private Map<String, Object> postForm(URI uri, Map<String, String> form, boolean expectSuccess)
      throws IOException, InterruptedException, TfvcException {
    TokenResponse response = postTokenForm(uri, form);
    if (expectSuccess && !response.success) {
      throw oauthError("Microsoft Entra request failed", response);
    }
    return response.body;
  }

  private TokenResponse postTokenForm(URI uri, Map<String, String> form)
      throws IOException, InterruptedException, TfvcException {
    HttpRequest request = HttpRequest.newBuilder(uri)
        .timeout(REQUEST_TIMEOUT)
        .header("Accept", "application/json")
        .header("Content-Type", "application/x-www-form-urlencoded")
        .POST(HttpRequest.BodyPublishers.ofString(form(form), StandardCharsets.UTF_8))
        .build();
    HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    Map<String, Object> json;
    try {
      Object parsed = Json.parse(response.body());
      json = Json.asObject(parsed);
    } catch (TfvcException e) {
      throw new TfvcException(SecretRedactor.redact(
          "Microsoft Entra response was not a valid JSON object with HTTP " + response.statusCode() + "."), e);
    } catch (RuntimeException e) {
      throw new TfvcException(SecretRedactor.redact(
          "Microsoft Entra response was not a valid JSON object with HTTP " + response.statusCode() + "."), e);
    }
    return new TokenResponse(response.statusCode() >= 200 && response.statusCode() < 300, response.statusCode(), json);
  }

  private static TfvcException oauthError(String prefix, TokenResponse response) {
    String error = Json.asString(response.body.get("error"));
    String description = Json.asString(response.body.get("error_description"));
    String details = error == null ? "" : ": " + error;
    if (description != null && !description.trim().isEmpty()) {
      details += " - " + description;
    }
    return new TfvcException(SecretRedactor.redact(prefix + " with HTTP " + response.statusCode + details));
  }

  private static URI deviceCodeUri(String tenantId) throws TfvcException {
    return oauthUri(tenantId, "devicecode");
  }

  private static URI tokenUri(String tenantId) throws TfvcException {
    return oauthUri(tenantId, "token");
  }

  private static URI oauthUri(String tenantId, String endpoint) throws TfvcException {
    String tenant = EntraOAuthTokenSet.requireValidTenant(tenantId);
    try {
      return new URI("https", "login.microsoftonline.com", "/" + tenant + "/oauth2/v2.0/" + endpoint, null);
    } catch (URISyntaxException e) {
      throw new TfvcException("Microsoft Entra tenant is malformed.", e);
    }
  }

  private static String form(Map<String, String> form) {
    StringBuilder result = new StringBuilder();
    boolean first = true;
    for (Map.Entry<String, String> entry : form.entrySet()) {
      if (!first) {
        result.append('&');
      }
      result.append(urlEncode(entry.getKey())).append('=').append(urlEncode(entry.getValue()));
      first = false;
    }
    return result.toString();
  }

  private static String urlEncode(String value) {
    try {
      return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8.name());
    } catch (java.io.UnsupportedEncodingException e) {
      throw new IllegalStateException("UTF-8 is unavailable", e);
    }
  }

  private static String requireText(String value, String label) throws TfvcException {
    if (value == null || value.trim().isEmpty()) {
      throw new TfvcException(label + " is required.");
    }
    return value.trim();
  }

  private static int positiveIntValue(Object value, int defaultValue, String label) throws TfvcException {
    int result = intValue(value, defaultValue, label);
    if (result <= 0) {
      throw new TfvcException(label + " must be positive.");
    }
    return result;
  }

  private static int boundedIntValue(Object value, int defaultValue, int min, int max, String label) throws TfvcException {
    int result = positiveIntValue(value, defaultValue, label);
    if (result < min) {
      return min;
    }
    if (result > max) {
      return max;
    }
    return result;
  }

  private static int intValue(Object value, int defaultValue, String label) throws TfvcException {
    try {
      Integer result = Json.asIntegerOrNull(value);
      return result == null ? defaultValue : result.intValue();
    } catch (RuntimeException e) {
      throw new TfvcException(label + " is malformed.", e);
    }
  }

  public interface PollController {
    void onPoll(String text);

    void sleep(long millis) throws InterruptedException;
  }

  public static final class DeviceCodeChallenge {
    private final String deviceCode;
    private final String userCode;
    private final String verificationUri;
    private final String verificationUriComplete;
    private final String message;
    private final int expiresInSeconds;
    private final int intervalSeconds;

    private DeviceCodeChallenge(String deviceCode,
                                String userCode,
                                String verificationUri,
                                String verificationUriComplete,
                                String message,
                                int expiresInSeconds,
                                int intervalSeconds) {
      this.deviceCode = deviceCode;
      this.userCode = userCode;
      this.verificationUri = verificationUri;
      this.verificationUriComplete = verificationUriComplete;
      this.message = message;
      this.expiresInSeconds = expiresInSeconds;
      this.intervalSeconds = intervalSeconds;
    }

    public String getDeviceCode() {
      return deviceCode;
    }

    public String getUserCode() {
      return userCode;
    }

    public String getVerificationUri() {
      return verificationUri;
    }

    public String getVerificationUriComplete() {
      return verificationUriComplete;
    }

    public String getMessage() {
      return message == null || message.trim().isEmpty()
          ? "Open " + verificationUri + " and enter code " + userCode + "."
          : message;
    }

    public int getExpiresInSeconds() {
      return expiresInSeconds;
    }

    public int getIntervalSeconds() {
      return intervalSeconds;
    }
  }

  private static final class TokenResponse {
    private final boolean success;
    private final int statusCode;
    private final Map<String, Object> body;

    private TokenResponse(boolean success, int statusCode, Map<String, Object> body) {
      this.success = success;
      this.statusCode = statusCode;
      this.body = body;
    }
  }
}
