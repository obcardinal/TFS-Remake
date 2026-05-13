package org.jetbrains.tfsIntegration.wit;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jetbrains.tfsIntegration.tfvc.Json;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcRequestLimiter;
import org.jetbrains.tfsIntegration.tfvc.TfvcAuthProvider;
import org.jetbrains.tfsIntegration.tfvc.TfvcClientConfig;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;

public final class RestWitClient implements WitClient {
  private static final int MAX_BATCH_SIZE = 200;
  private static final String JSON_CONTENT_TYPE = "application/json";
  private static final String JSON_PATCH_CONTENT_TYPE = "application/json-patch+json";
  private static final String CHANGESET_ARTIFACT_LINK_PREFIX = "vstfs:///VersionControl/Changeset/";
  private static final String CHANGESET_ARTIFACT_LINK_NAME = "Fixed in Changeset";

  private final TfvcClientConfig config;
  private final HttpClient httpClient;
  private final RestTfvcRequestLimiter limiter;

  public RestWitClient(TfvcClientConfig config) {
    this(config, HttpClient.newBuilder()
        .connectTimeout(config.getRequestTimeout())
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build());
  }

  RestWitClient(TfvcClientConfig config, HttpClient httpClient) {
    this.config = Objects.requireNonNull(config, "config");
    this.httpClient = Objects.requireNonNull(httpClient, "httpClient");
    this.limiter = RestTfvcRequestLimiter.forServer(config.getServerUri());
  }

  @Override
  public WitQueryResult queryByWiql(String wiql, int top)
      throws IOException, InterruptedException, WitException {
    Map<String, String> query = new LinkedHashMap<String, String>();
    if (top > 0) {
      query.put("$top", Integer.toString(top));
    }
    Map<String, Object> body = new LinkedHashMap<String, Object>();
    body.put("query", requireNonBlank(wiql, "wiql"));
    Object json;
    try {
      json = postJson(wit("wiql", query), Json.stringify(body), true);
    } catch (WitHttpException e) {
      throw unsupportedIfEndpointMissing(e, "WIT WIQL REST endpoint is not supported by this server.");
    }
    return parseQueryResult(json);
  }

  @Override
  public WitQueryResult queryRelationsByWiql(String wiql, int top)
      throws IOException, InterruptedException, WitException {
    WitQueryResult result = queryByWiql(wiql, top);
    if (!result.isRelationQuery()) {
      throw new WitUnsupportedOperationException("Only WIT link query results are supported by this method.");
    }
    return result;
  }

  @Override
  public List<WitWorkItem> getWorkItemsBatch(List<Integer> ids,
                                             List<String> fields,
                                             String expand,
                                             String errorPolicy)
      throws IOException, InterruptedException, WitException {
    if (ids == null || ids.isEmpty()) {
      throw new IllegalArgumentException("ids must not be empty");
    }
    if (ids.size() > MAX_BATCH_SIZE) {
      throw new IllegalArgumentException("WIT workitemsbatch accepts at most " + MAX_BATCH_SIZE + " ids.");
    }
    Map<String, Object> body = new LinkedHashMap<String, Object>();
    body.put("ids", ids);
    if (fields != null && !fields.isEmpty()) {
      body.put("fields", fields);
    }
    if (hasText(expand)) {
      body.put("$expand", expand.trim());
    }
    if (hasText(errorPolicy)) {
      body.put("errorPolicy", errorPolicy.trim());
    }
    Object json;
    try {
      json = postJson(wit("workitemsbatch", emptyQuery()), Json.stringify(body), true);
    } catch (WitHttpException e) {
      throw unsupportedIfEndpointMissing(e, "WIT workitemsbatch REST endpoint is not supported by this server.");
    }
    Map<String, Object> root = Json.asObject(json);
    return Json.mapList(root.get("value"), WitWorkItem::fromJson);
  }

  @Override
  public WitSavedQuery getSavedQueryHierarchy(int depth)
      throws IOException, InterruptedException, WitException {
    return getSavedQuery(null, depth);
  }

  @Override
  public WitSavedQuery getSavedQuery(String queryPathOrId, int depth)
      throws IOException, InterruptedException, WitException {
    Map<String, String> query = new LinkedHashMap<String, String>();
    if (depth >= 0) {
      query.put("$depth", Integer.toString(depth));
    }
    query.put("$expand", "all");
    Object json;
    try {
      json = getJson(wit(queryResource(queryPathOrId), query));
    } catch (WitHttpException e) {
      throw unsupportedIfEndpointMissing(e, "WIT saved queries REST endpoint is not supported by this server.");
    }
    try {
      return WitSavedQuery.fromJson(json);
    } catch (IllegalArgumentException e) {
      throw new WitException("Cannot parse WIT saved queries REST response.", e);
    }
  }

  @Override
  public void linkChangeset(int workItemId, int changesetId)
      throws IOException, InterruptedException, WitException {
    if (workItemId <= 0) {
      throw new IllegalArgumentException("workItemId must be positive.");
    }
    if (changesetId <= 0) {
      throw new IllegalArgumentException("changesetId must be positive.");
    }

    List<Object> operations = new ArrayList<Object>();
    Map<String, Object> operation = new LinkedHashMap<String, Object>();
    operation.put("op", "add");
    operation.put("path", "/relations/-");

    Map<String, Object> value = new LinkedHashMap<String, Object>();
    value.put("rel", "ArtifactLink");
    value.put("url", CHANGESET_ARTIFACT_LINK_PREFIX + changesetId);
    Map<String, Object> attributes = new LinkedHashMap<String, Object>();
    attributes.put("name", CHANGESET_ARTIFACT_LINK_NAME);
    value.put("attributes", attributes);

    operation.put("value", value);
    operations.add(operation);

    patchJson(wit("workitems/" + workItemId, emptyQuery()), Json.stringify(operations));
  }

  @Override
  public void close() {
  }

  private Object getJson(URI uri) throws IOException, InterruptedException, WitException {
    byte[] body = send("GET", uri, null, true).body();
    try {
      return Json.parse(new String(body, StandardCharsets.UTF_8));
    } catch (TfvcException e) {
      throw new WitException("Cannot parse WIT REST JSON response.", e);
    }
  }

  private Object postJson(URI uri, String requestBody, boolean retryIdempotent)
      throws IOException, InterruptedException, WitException {
    byte[] body = send("POST", uri, requestBody, retryIdempotent).body();
    try {
      return Json.parse(new String(body, StandardCharsets.UTF_8));
    } catch (TfvcException e) {
      throw new WitException("Cannot parse WIT REST JSON response.", e);
    }
  }

  private void patchJson(URI uri, String requestBody)
      throws IOException, InterruptedException, WitException {
    send("PATCH", uri, requestBody, false, JSON_PATCH_CONTENT_TYPE);
  }

  private static WitQueryResult parseQueryResult(Object json) throws WitException {
    try {
      return WitQueryResult.fromJson(json);
    } catch (IllegalArgumentException e) {
      throw new WitException("Cannot parse WIT WIQL REST response.", e);
    }
  }

  private HttpResponse<byte[]> send(String method, URI uri, String body, boolean retryAllowed)
      throws IOException, InterruptedException, WitException {
    return send(method, uri, body, retryAllowed, JSON_CONTENT_TYPE);
  }

  private HttpResponse<byte[]> send(String method, URI uri, String body, boolean retryAllowed, String contentType)
      throws IOException, InterruptedException, WitException {
    int attempt = 1;
    boolean unauthorizedRefreshAttempted = false;
    while (true) {
      HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
          .timeout(config.getRequestTimeout())
          .header("Accept", "application/json")
          .header("User-Agent", config.getUserAgent());
      TfvcAuthProvider.AuthState authState;
      try {
        authState = config.getAuthProvider().applyWithState(builder);
      } catch (TfvcException e) {
        throw new WitException("Cannot apply WIT REST authentication: " + e.getMessage(), e);
      }

      if (body == null) {
        builder.method(method, HttpRequest.BodyPublishers.noBody());
      } else {
        builder.header("Content-Type", contentType);
        builder.method(method, HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
      }

      HttpResponse<byte[]> response;
      try {
        response = sendByteArray(builder.build());
      } catch (IOException e) {
        if (!canRetryTransportFailure(retryAllowed, attempt)) {
          throw e;
        }
        Duration delay = config.getRetryPolicy().delayForAttempt(++attempt, null);
        if (!delay.isZero()) {
          Thread.sleep(delay.toMillis());
        }
        continue;
      }
      if (isSuccess(response.statusCode())) {
        return response;
      }
      if (response.statusCode() == 401 && !unauthorizedRefreshAttempted) {
        unauthorizedRefreshAttempted = true;
        try {
          if (config.getAuthProvider().refreshAfterUnauthorized(authState)) {
            continue;
          }
        } catch (TfvcException e) {
          throw new WitException("Cannot refresh WIT REST authentication: " + e.getMessage(), e);
        }
      }
      Duration retryDelay = retryAfterPauseDelay(attempt + 1, response);
      boolean canRetry = retryAllowed &&
          attempt < config.getRetryPolicy().getMaxAttempts() &&
          config.getRetryPolicy().isTransientStatus(response.statusCode());
      if (!canRetry) {
        throw new WitHttpException(response.statusCode(), uri, new String(response.body(), StandardCharsets.UTF_8));
      }
      attempt++;
      if (retryDelay == null) {
        retryDelay = retryDelay(attempt, response);
      }
      if (!retryDelay.isZero()) {
        Thread.sleep(retryDelay.toMillis());
      }
    }
  }

  private HttpResponse<byte[]> sendByteArray(HttpRequest request) throws IOException, InterruptedException {
    RestTfvcRequestLimiter.Permit permit = limiter.acquire();
    try {
      return httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
    } finally {
      permit.close();
    }
  }

  private boolean canRetryTransportFailure(boolean retryAllowed, int attempt) {
    return retryAllowed && attempt < config.getRetryPolicy().getMaxAttempts();
  }

  private Duration retryDelay(int attempt, HttpResponse<?> response) {
    String retryAfter = response.headers().firstValue("Retry-After").orElse(null);
    Duration delay = config.getRetryPolicy().delayForAttempt(attempt, retryAfter);
    if (shouldPauseSharedLimiter(response.statusCode(), retryAfter)) {
      limiter.pauseFor(delay);
    }
    return delay;
  }

  private Duration retryAfterPauseDelay(int attempt, HttpResponse<?> response) {
    String retryAfter = response.headers().firstValue("Retry-After").orElse(null);
    if (!shouldPauseSharedLimiter(response.statusCode(), retryAfter)) {
      return null;
    }
    Duration delay = config.getRetryPolicy().delayForAttempt(attempt, retryAfter);
    limiter.pauseFor(delay);
    return delay;
  }

  private static boolean shouldPauseSharedLimiter(int statusCode, String retryAfter) {
    return (statusCode == 429 || statusCode == 503) && retryAfter != null && !retryAfter.trim().isEmpty();
  }

  private URI wit(String resource, Map<String, String> query) {
    StringBuilder uri = new StringBuilder(config.getServerUri().toString());
    if (!config.getProject().isEmpty()) {
      uri.append('/').append(encodePathSegment(config.getProject()));
    }
    uri.append("/_apis/wit/");
    uri.append(resource);

    Map<String, String> merged = new LinkedHashMap<String, String>();
    if (query != null) {
      merged.putAll(query);
    }
    merged.put("api-version", config.getApiVersion());
    appendQuery(uri, merged);
    return URI.create(uri.toString());
  }

  private static String queryResource(String queryPathOrId) {
    if (!hasText(queryPathOrId)) {
      return "queries";
    }
    return "queries/" + encodePathSegment(queryPathOrId);
  }

  private static void appendQuery(StringBuilder uri, Map<String, String> query) {
    if (query.isEmpty()) {
      return;
    }
    boolean first = true;
    for (Map.Entry<String, String> entry : query.entrySet()) {
      if (entry.getValue() == null) {
        continue;
      }
      uri.append(first ? '?' : '&');
      uri.append(encodeQueryComponent(entry.getKey()));
      uri.append('=');
      uri.append(encodeQueryComponent(entry.getValue()));
      first = false;
    }
  }

  private static String encodePathSegment(String value) {
    return encode(value, false).replace("%2F", "/");
  }

  private static String encodeQueryComponent(String value) {
    return encode(value, true);
  }

  private static String encode(String value, boolean query) {
    StringBuilder out = new StringBuilder();
    byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
    for (byte raw : bytes) {
      int ch = raw & 0xff;
      if (isUnreserved(ch) || (query && ch == '$')) {
        out.append((char) ch);
      } else {
        out.append('%');
        String hex = Integer.toHexString(ch).toUpperCase();
        if (hex.length() == 1) {
          out.append('0');
        }
        out.append(hex);
      }
    }
    return out.toString();
  }

  private static boolean isUnreserved(int ch) {
    return (ch >= 'A' && ch <= 'Z') ||
        (ch >= 'a' && ch <= 'z') ||
        (ch >= '0' && ch <= '9') ||
        ch == '-' || ch == '.' || ch == '_' || ch == '~';
  }

  private static boolean isSuccess(int statusCode) {
    return statusCode >= 200 && statusCode < 300;
  }

  private static WitException unsupportedIfEndpointMissing(WitHttpException exception, String message) {
    int status = exception.getStatusCode();
    if (status == 404 || status == 405 || status == 501) {
      return new WitUnsupportedOperationException(message);
    }
    return exception;
  }

  private static Map<String, String> emptyQuery() {
    return new LinkedHashMap<String, String>();
  }

  private static String requireNonBlank(String value, String name) {
    if (value == null || value.trim().isEmpty()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value.trim();
  }

  private static boolean hasText(String value) {
    return value != null && !value.trim().isEmpty();
  }
}
