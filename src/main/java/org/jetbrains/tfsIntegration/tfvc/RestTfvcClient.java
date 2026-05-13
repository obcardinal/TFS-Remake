package org.jetbrains.tfsIntegration.tfvc;

import java.io.IOException;
import java.io.FilterInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import javax.net.ssl.SSLSession;

public final class RestTfvcClient implements TfvcClient {
  private static final String ACCEPT_JSON = "application/json";
  private static final String ACCEPT_OCTET_STREAM = "application/octet-stream";
  private static final String MAX_COMMENT_LENGTH_PARAM = "maxCommentLength";
  private static final String FULL_CHANGESET_COMMENT_LENGTH =
      Integer.toString(RestTfvcChangesetCommentUpdateService.MAX_COMMENT_LENGTH);

  private final TfvcClientConfig config;
  private final HttpClient httpClient;
  private final UrlBuilder urls;
  private final RestTfvcRequestLimiter limiter;
  private volatile TfvcCapabilities cachedCapabilities;

  public RestTfvcClient(TfvcClientConfig config) {
    this(config, HttpClient.newBuilder()
        .connectTimeout(config.getRequestTimeout())
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build());
  }

  RestTfvcClient(TfvcClientConfig config, HttpClient httpClient) {
    this.config = Objects.requireNonNull(config, "config");
    this.httpClient = Objects.requireNonNull(httpClient, "httpClient");
    this.urls = new UrlBuilder(config);
    this.limiter = RestTfvcRequestLimiter.forServer(config.getServerUri());
  }

  @Override
  public TfvcItem getItem(String path, TfvcVersionDescriptor version, boolean includeContent)
      throws IOException, InterruptedException, TfvcException {
    Map<String, String> query = new LinkedHashMap<String, String>();
    query.put("path", requireTfvcPath(path));
    query.put("includeContent", Boolean.toString(includeContent));
    query.putAll(versionOrLatest(version).toQueryParameters());
    Object json = getJson(urls.tfvc("items", query));
    return TfvcItem.fromJson(json);
  }

  @Override
  public byte[] getItemContent(String path, TfvcVersionDescriptor version)
      throws IOException, InterruptedException, TfvcException {
    Map<String, String> query = new LinkedHashMap<String, String>();
    query.put("path", requireTfvcPath(path));
    query.put("download", "true");
    query.putAll(versionOrLatest(version).toQueryParameters());
    HttpResponse<byte[]> response = send("GET", urls.tfvc("items", query), null, true, true, ACCEPT_OCTET_STREAM);
    byte[] body = response.body();
    if (isTfvcItemMetadataJson(response, body)) {
      throw new TfvcException("TFVC item content endpoint returned JSON metadata instead of raw file content.");
    }
    return body;
  }

  @Override
  public void downloadItemContent(String path, TfvcVersionDescriptor version, OutputStream outputStream)
      throws IOException, InterruptedException, TfvcException {
    Map<String, String> query = new LinkedHashMap<String, String>();
    query.put("path", requireTfvcPath(path));
    query.put("download", "true");
    query.putAll(versionOrLatest(version).toQueryParameters());
    HttpResponse<InputStream> response = sendStream("GET", urls.tfvc("items", query), true, true, ACCEPT_OCTET_STREAM);
    try (InputStream inputStream = response.body()) {
      if (isJsonResponse(response)) {
        byte[] body = inputStream.readAllBytes();
        if (isTfvcItemMetadataJson(response, body)) {
          throw new TfvcException("TFVC item content endpoint returned JSON metadata instead of raw file content.");
        }
        outputStream.write(body);
        return;
      }
      copy(inputStream, outputStream);
    }
  }

  @Override
  public Page<TfvcItem> listItems(String scopePath, String recursionLevel, TfvcVersionDescriptor version, PageRequest page)
      throws IOException, InterruptedException, TfvcException {
    Map<String, String> query = withPage(page);
    query.put("scopePath", requireTfvcPath(scopePath));
    query.put("recursionLevel", recursionLevel == null ? "OneLevel" : recursionLevel);
    query.put("includeContent", "false");
    query.putAll(versionOrLatest(version).toQueryParameters());
    Object json = getJson(urls.tfvc("items", query));
    return page(json, page, TfvcItem::fromJson);
  }

  @Override
  public List<TfvcItem> getItemsBatch(List<String> paths, TfvcVersionDescriptor version)
      throws IOException, InterruptedException, TfvcException {
    List<Object> descriptors = new ArrayList<Object>();
    for (String path : paths) {
      Map<String, Object> descriptor = new LinkedHashMap<String, Object>();
      descriptor.put("path", requireTfvcPath(path));
      descriptor.put("recursionLevel", "None");
      Map<String, String> versionParams = versionOrLatest(version).toQueryParameters();
      descriptor.put("version", versionParams.get("versionDescriptor.version"));
      descriptor.put("versionType", versionParams.get("versionDescriptor.versionType"));
      descriptors.add(descriptor);
    }
    Map<String, Object> body = new LinkedHashMap<String, Object>();
    body.put("itemDescriptors", descriptors);
    body.put("includeContentMetadata", Boolean.TRUE);
    Object json;
    try {
      json = postJson(urls.tfvc("itembatch", emptyQuery()), Json.stringify(body), true);
    } catch (TfvcHttpException e) {
      throw unsupportedIfEndpointMissing(e, "TFVC item batch REST endpoint is not supported by this server.");
    }
    return mapItemsBatchResponse(json);
  }

  @Override
  public Page<TfvcChangesetRef> listChangesets(TfvcChangesetQuery query, PageRequest page)
      throws IOException, InterruptedException, TfvcException {
    Map<String, String> params = withPage(page);
    requestFullChangesetComment(params);
    if (query != null) {
      params.putAll(query.toQueryParameters());
    }
    Object json;
    try {
      json = getJson(urls.tfvc("changesets", params));
    } catch (TfvcHttpException e) {
      throw unsupportedIfEndpointMissing(e, "TFVC changesets REST endpoint is not supported by this server.");
    }
    return page(json, page, TfvcChangesetRef::fromJson);
  }

  @Override
  public TfvcChangeset getChangeset(int changesetId, int maxChangeCount, boolean includeWorkItems, boolean includeSourceRename)
      throws IOException, InterruptedException, TfvcException {
    Map<String, String> query = new LinkedHashMap<String, String>();
    requestFullChangesetComment(query);
    if (maxChangeCount > 0) {
      query.put("maxChangeCount", Integer.toString(maxChangeCount));
    }
    query.put("includeWorkItems", Boolean.toString(includeWorkItems));
    query.put("includeSourceRename", Boolean.toString(includeSourceRename));
    return TfvcChangeset.fromJson(getJson(urls.tfvc("changesets/" + changesetId, query)));
  }

  private static void requestFullChangesetComment(Map<String, String> query) {
    query.put(MAX_COMMENT_LENGTH_PARAM, FULL_CHANGESET_COMMENT_LENGTH);
  }

  @Override
  public Page<TfvcChange> getChangesetChanges(int changesetId, PageRequest page)
      throws IOException, InterruptedException, TfvcException {
    Object json;
    try {
      json = getJson(urls.tfvc("changesets/" + changesetId + "/changes", withPage(page)));
    } catch (TfvcHttpException e) {
      throw unsupportedIfEndpointMissing(e, "TFVC changeset changes REST endpoint is not supported by this server.");
    }
    return page(json, page, TfvcChange::fromJson);
  }

  @Override
  public TfvcChangeset createChangeset(TfvcChangesetCreateRequest request)
      throws IOException, InterruptedException, TfvcException {
    Objects.requireNonNull(request, "request");
    Object json;
    try {
      json = postJson(urls.tfvc("changesets", emptyQuery()), Json.stringify(request.toJsonObject()), false);
    } catch (TfvcHttpException e) {
      throw unsupportedIfEndpointMissing(e, "TFVC changeset create REST endpoint is not supported by this server.");
    }
    return TfvcChangeset.fromJson(json);
  }

  @Override
  public TfvcChangeset updateChangesetComment(int changesetId, String comment)
      throws IOException, InterruptedException, TfvcException {
    requirePositive(changesetId, "changesetId");
    Map<String, Object> body = new LinkedHashMap<String, Object>();
    body.put("changesetId", Integer.valueOf(changesetId));
    body.put("comment", comment == null ? "" : comment);

    HttpResponse<byte[]> response;
    try {
      response = send(
          "PATCH",
          urls.tfvc("changesets/" + changesetId, emptyQuery()),
          Json.stringify(body),
          false,
          true);
    } catch (TfvcHttpException e) {
      throw unsupportedIfEndpointMissing(
          e,
          "TFVC changeset comment update REST endpoint is not supported by this server.");
    }

    String responseBody = new String(response.body(), StandardCharsets.UTF_8).trim();
    if (responseBody.isEmpty()) {
      return getChangeset(changesetId, 0, false, true);
    }
    return TfvcChangeset.fromJson(Json.parse(responseBody));
  }

  @Override
  public Page<TfvcShelveset> listShelvesets(String name, String owner, PageRequest page)
      throws IOException, InterruptedException, TfvcException {
    Map<String, String> query = withPage(page);
    put(query, "requestData.name", name);
    put(query, "requestData.owner", owner);
    Object json;
    try {
      json = getJson(urls.tfvc("shelvesets", query));
    } catch (TfvcHttpException e) {
      throw unsupportedIfEndpointMissing(e, "TFVC shelvesets REST endpoint is not supported by this server.");
    }
    return page(json, page, TfvcShelveset::fromJson);
  }

  @Override
  public Page<TfvcLabel> listLabels(String labelScope, String name, String owner, PageRequest page)
      throws IOException, InterruptedException, TfvcException {
    Map<String, String> query = withPage(page);
    put(query, "requestData.labelScope", labelScope);
    put(query, "requestData.name", name);
    put(query, "requestData.owner", owner);
    Object json;
    try {
      json = getJson(urls.tfvc("labels", query));
    } catch (TfvcHttpException e) {
      throw unsupportedIfEndpointMissing(e, "TFVC labels REST endpoint is not supported by this server.");
    }
    return page(json, page, TfvcLabel::fromJson);
  }

  @Override
  public Page<TfvcItem> getLabelItems(String labelId, PageRequest page)
      throws IOException, InterruptedException, TfvcException {
    String id = requireNonBlank(labelId, "labelId");
    Object json;
    try {
      json = getJson(urls.tfvc("labels/" + UrlBuilder.encodePathSegment(id) + "/items", withPage(page)));
    } catch (TfvcHttpException e) {
      throw unsupportedIfEndpointMissing(e, "TFVC label items REST endpoint is not supported by this server.");
    }
    return page(json, page, TfvcItem::fromJson);
  }

  @Override
  public List<TfvcBranch> getBranches(String scopePath, boolean includeDeleted)
      throws IOException, InterruptedException, TfvcException {
    Map<String, String> query = new LinkedHashMap<String, String>();
    query.put("scopePath", requireTfvcPath(scopePath));
    query.put("includeDeleted", Boolean.toString(includeDeleted));
    Object json;
    try {
      json = getJson(urls.tfvc("branches", query));
    } catch (TfvcHttpException e) {
      throw unsupportedIfEndpointMissing(e, "TFVC branches REST endpoint is not supported by this server.");
    }
    Map<String, Object> root = Json.asObject(json);
    return Json.mapList(root.get("value"), TfvcBranch::fromJson);
  }

  @Override
  public TfvcShelveset getShelveset(String shelvesetId, boolean includeDetails, boolean includeWorkItems, int maxChangeCount)
      throws IOException, InterruptedException, TfvcException {
    Map<String, String> query = new LinkedHashMap<String, String>();
    query.put("shelvesetId", requireNonBlank(shelvesetId, "shelvesetId"));
    if (includeDetails) {
      query.put("requestData.includeDetails", "true");
    }
    if (includeWorkItems) {
      query.put("requestData.includeWorkItems", "true");
    }
    if (maxChangeCount > 0) {
      query.put("requestData.maxChangeCount", Integer.toString(maxChangeCount));
    }
    Object json;
    try {
      json = getJson(urls.tfvc("shelvesets", query));
    } catch (TfvcHttpException e) {
      throw unsupportedIfEndpointMissing(e, "TFVC shelveset get REST endpoint is not supported by this server.");
    }
    return TfvcShelveset.fromJson(json);
  }

  @Override
  public Page<TfvcChange> getShelvesetChanges(String shelvesetId, PageRequest page)
      throws IOException, InterruptedException, TfvcException {
    Map<String, String> query = withPage(page);
    query.put("shelvesetId", requireNonBlank(shelvesetId, "shelvesetId"));
    Object json;
    try {
      json = getJson(urls.tfvc("shelvesets/changes", query));
    } catch (TfvcHttpException e) {
      throw unsupportedIfEndpointMissing(e, "TFVC shelveset changes REST endpoint is not supported by this server.");
    }
    return page(json, page, TfvcChange::fromJson);
  }

  @Override
  public List<TfvcWorkItem> getShelvesetWorkItems(String shelvesetId)
      throws IOException, InterruptedException, TfvcException {
    Map<String, String> query = new LinkedHashMap<String, String>();
    query.put("shelvesetId", requireNonBlank(shelvesetId, "shelvesetId"));
    Object json;
    try {
      json = getJson(urls.tfvc("shelvesets/workitems", query));
    } catch (TfvcHttpException e) {
      throw unsupportedIfEndpointMissing(e, "TFVC shelveset work items REST endpoint is not supported by this server.");
    }
    Map<String, Object> root = Json.asObject(json);
    return Json.mapList(root.get("value"), TfvcWorkItem::fromJson);
  }

  @Override
  public TfvcCapabilities getCapabilities() {
    TfvcCapabilities capabilities = cachedCapabilities;
    if (capabilities == null) {
      capabilities = TfvcCapabilities.restDefaults();
      cachedCapabilities = capabilities;
    }
    return capabilities;
  }

  private Object getJson(URI uri) throws IOException, InterruptedException, TfvcException {
    byte[] body = send("GET", uri, null, true, true).body();
    return Json.parse(new String(body, StandardCharsets.UTF_8));
  }

  private Object postJson(URI uri, String requestBody, boolean retryIdempotent)
      throws IOException, InterruptedException, TfvcException {
    byte[] body = send("POST", uri, requestBody, retryIdempotent, true).body();
    return Json.parse(new String(body, StandardCharsets.UTF_8));
  }

  private HttpResponse<byte[]> send(String method, URI uri, String body, boolean retryAllowed, boolean expectSuccess)
      throws IOException, InterruptedException, TfvcException {
    return send(method, uri, body, retryAllowed, expectSuccess, ACCEPT_JSON);
  }

  private HttpResponse<byte[]> send(String method, URI uri, String body, boolean retryAllowed, boolean expectSuccess,
                                    String accept)
      throws IOException, InterruptedException, TfvcException {
    int attempt = 1;
    boolean unauthorizedRefreshAttempted = false;
    while (true) {
      HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
          .timeout(config.getRequestTimeout())
          .header("Accept", accept)
          .header("User-Agent", config.getUserAgent());
      TfvcAuthProvider.AuthState authState = config.getAuthProvider().applyWithState(builder);

      if (body == null) {
        builder.method(method, HttpRequest.BodyPublishers.noBody());
      } else {
        builder.header("Content-Type", "application/json");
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
      if (!expectSuccess || isSuccess(response.statusCode())) {
        return response;
      }
      if (response.statusCode() == 401 && !unauthorizedRefreshAttempted) {
        unauthorizedRefreshAttempted = true;
        if (config.getAuthProvider().refreshAfterUnauthorized(authState)) {
          continue;
        }
      }
      Duration retryDelay = retryAfterPauseDelay(attempt + 1, response);
      boolean canRetry = retryAllowed &&
          attempt < config.getRetryPolicy().getMaxAttempts() &&
          config.getRetryPolicy().isTransientStatus(response.statusCode());
      if (!canRetry) {
        throw new TfvcHttpException(response.statusCode(), uri, new String(response.body(), StandardCharsets.UTF_8));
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

  private HttpResponse<InputStream> sendStream(String method, URI uri, boolean retryAllowed, boolean expectSuccess,
                                               String accept)
      throws IOException, InterruptedException, TfvcException {
    int attempt = 1;
    boolean unauthorizedRefreshAttempted = false;
    while (true) {
      HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
          .timeout(config.getRequestTimeout())
          .header("Accept", accept)
          .header("User-Agent", config.getUserAgent());
      TfvcAuthProvider.AuthState authState = config.getAuthProvider().applyWithState(builder);
      builder.method(method, HttpRequest.BodyPublishers.noBody());

      HttpResponse<InputStream> response;
      try {
        response = sendInputStream(builder.build());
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
      if (!expectSuccess || isSuccess(response.statusCode())) {
        return response;
      }
      if (response.statusCode() == 401 && !unauthorizedRefreshAttempted) {
        unauthorizedRefreshAttempted = true;
        boolean refreshed;
        try {
          refreshed = config.getAuthProvider().refreshAfterUnauthorized(authState);
        } catch (IOException e) {
          closeQuietly(response.body());
          throw e;
        } catch (InterruptedException e) {
          closeQuietly(response.body());
          throw e;
        } catch (TfvcException e) {
          closeQuietly(response.body());
          throw e;
        }
        if (refreshed) {
          closeQuietly(response.body());
          continue;
        }
      }
      Duration retryDelay = retryAfterPauseDelay(attempt + 1, response);
      boolean canRetry = retryAllowed &&
          attempt < config.getRetryPolicy().getMaxAttempts() &&
          config.getRetryPolicy().isTransientStatus(response.statusCode());
      if (canRetry) {
        closeQuietly(response.body());
        attempt++;
        if (retryDelay == null) {
          retryDelay = retryDelay(attempt, response);
        }
        if (!retryDelay.isZero()) {
          Thread.sleep(retryDelay.toMillis());
        }
        continue;
      }
      try (InputStream errorBody = response.body()) {
        byte[] body = errorBody.readAllBytes();
        throw new TfvcHttpException(response.statusCode(), uri, new String(body, StandardCharsets.UTF_8));
      }
    }
  }

  private boolean canRetryTransportFailure(boolean retryAllowed, int attempt) {
    return retryAllowed && attempt < config.getRetryPolicy().getMaxAttempts();
  }

  private HttpResponse<byte[]> sendByteArray(HttpRequest request) throws IOException, InterruptedException {
    RestTfvcRequestLimiter.Permit permit = limiter.acquire();
    try {
      return httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
    } finally {
      permit.close();
    }
  }

  private HttpResponse<InputStream> sendInputStream(HttpRequest request) throws IOException, InterruptedException {
    RestTfvcRequestLimiter.Permit permit = limiter.acquire();
    boolean releasePermit = true;
    try {
      HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
      releasePermit = false;
      return withBody(response, new PermitReleasingInputStream(response.body(), permit));
    } finally {
      if (releasePermit) {
        permit.close();
      }
    }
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

  private static boolean isSuccess(int statusCode) {
    return statusCode >= 200 && statusCode < 300;
  }

  private static boolean isTfvcItemMetadataJson(HttpResponse<?> response, byte[] body) {
    if (!isJsonResponse(response)) {
      return false;
    }
    try {
      Object parsed = Json.parse(new String(body, StandardCharsets.UTF_8));
      if (!(parsed instanceof Map)) {
        return false;
      }
      Map<?, ?> object = (Map<?, ?>) parsed;
      return object.containsKey("path") &&
          (object.containsKey("contentMetadata") || object.containsKey("_links")) &&
          (object.containsKey("version") || object.containsKey("url"));
    } catch (Exception ignored) {
      return false;
    }
  }

  private static boolean isJsonResponse(HttpResponse<?> response) {
    String contentType = response.headers().firstValue("Content-Type").orElse("");
    return contentType.toLowerCase().contains("json");
  }

  private static void copy(InputStream inputStream, OutputStream outputStream) throws IOException {
    byte[] buffer = new byte[64 * 1024];
    while (true) {
      int read = inputStream.read(buffer);
      if (read < 0) {
        return;
      }
      outputStream.write(buffer, 0, read);
    }
  }

  private static void closeQuietly(InputStream inputStream) {
    try {
      if (inputStream != null) {
        inputStream.close();
      }
    } catch (IOException ignored) {
    }
  }

  private static TfvcException unsupportedIfEndpointMissing(TfvcHttpException exception, String message) {
    int status = exception.getStatusCode();
    if (status == 404 || status == 405 || status == 501) {
      return new TfvcUnsupportedOperationException(message);
    }
    return exception;
  }

  private static TfvcVersionDescriptor versionOrLatest(TfvcVersionDescriptor version) {
    return version == null ? TfvcVersionDescriptor.latest() : version;
  }

  private static String requireTfvcPath(String path) {
    if (path == null || path.trim().isEmpty()) {
      throw new IllegalArgumentException("TFVC path must not be blank");
    }
    String normalized = path.trim().replace('\\', '/');
    if (!normalized.startsWith("$/")) {
      throw new IllegalArgumentException("TFVC server path must start with $/: " + normalized);
    }
    return normalized;
  }

  private static String requireNonBlank(String value, String name) {
    if (value == null || value.trim().isEmpty()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return value.trim();
  }

  private static int requirePositive(int value, String name) {
    if (value <= 0) {
      throw new IllegalArgumentException(name + " must be positive");
    }
    return value;
  }

  private static Map<String, String> emptyQuery() {
    return new LinkedHashMap<String, String>();
  }

  private static Map<String, String> withPage(PageRequest page) {
    PageRequest safePage = page == null ? PageRequest.first(100) : page;
    Map<String, String> query = new LinkedHashMap<String, String>();
    query.put("$top", Integer.toString(safePage.getTop()));
    query.put("$skip", Integer.toString(safePage.getSkip()));
    return query;
  }

  private static void put(Map<String, String> query, String key, String value) {
    if (value != null && !value.trim().isEmpty()) {
      query.put(key, value);
    }
  }

  private static <T> Page<T> page(Object json, PageRequest pageRequest, java.util.function.Function<Object, T> mapper) {
    Map<String, Object> root = Json.asObject(json);
    PageRequest safePage = pageRequest == null ? PageRequest.first(100) : pageRequest;
    List<T> values = Json.mapList(root.get("value"), mapper);
    Integer count = Json.asIntegerOrNull(root.get("count"));
    int returnedCount = count == null ? values.size() : count.intValue();
    boolean hasMore = Json.asBoolean(root.get("hasMore"), returnedCount >= safePage.getTop());
    return new Page<T>(values, safePage, hasMore);
  }

  private static List<TfvcItem> mapItemsBatchResponse(Object json) {
    Object items = json;
    if (json instanceof Map) {
      Map<String, Object> root = Json.asObject(json);
      items = root.get("value");
    }
    return mapItemsBatchValues(items);
  }

  private static List<TfvcItem> mapItemsBatchValues(Object value) {
    List<TfvcItem> result = new ArrayList<TfvcItem>();
    for (Object element : Json.asList(value)) {
      if (element instanceof List) {
        result.addAll(Json.mapList(element, TfvcItem::fromJson));
      } else {
        result.add(TfvcItem.fromJson(element));
      }
    }
    return result;
  }

  private static HttpResponse<InputStream> withBody(final HttpResponse<InputStream> response,
                                                    final InputStream body) {
    return new HttpResponse<InputStream>() {
      @Override
      public int statusCode() {
        return response.statusCode();
      }

      @Override
      public HttpRequest request() {
        return response.request();
      }

      @Override
      public Optional<HttpResponse<InputStream>> previousResponse() {
        return response.previousResponse();
      }

      @Override
      public HttpHeaders headers() {
        return response.headers();
      }

      @Override
      public InputStream body() {
        return body;
      }

      @Override
      public Optional<SSLSession> sslSession() {
        return response.sslSession();
      }

      @Override
      public URI uri() {
        return response.uri();
      }

      @Override
      public HttpClient.Version version() {
        return response.version();
      }
    };
  }

  private static final class PermitReleasingInputStream extends FilterInputStream {
    private final RestTfvcRequestLimiter.Permit permit;
    private boolean closed;

    private PermitReleasingInputStream(InputStream inputStream, RestTfvcRequestLimiter.Permit permit) {
      super(inputStream);
      this.permit = permit;
    }

    @Override
    public void close() throws IOException {
      if (closed) {
        return;
      }
      closed = true;
      try {
        super.close();
      } finally {
        permit.close();
      }
    }
  }
}
