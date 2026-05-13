package org.jetbrains.tfsIntegration.core.tfs.modern;

import java.io.IOException;
import java.net.Authenticator;
import java.net.CookieHandler;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import org.jetbrains.tfsIntegration.core.configuration.Credentials;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;

public final class EntraOAuthTokenClientTestRunner {
  private EntraOAuthTokenClientTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    testDeviceCodePollingHandlesPendingSlowDownAndSuccess();
    testDeviceCodePollingPropagatesCancellation();
    testDeviceCodeChallengeRequiresRequiredFields();
    testMalformedTokenJsonFailsWithStatusContext();
    testRefreshUsesRefreshTokenAndPreservesFallback();
    testRefreshPreservesStableOpaqueAccountDuringRotatedRefresh();
    testRefreshPreservesOpaqueAccountWhenJwtNamesSameAccount();
    testRefreshDoesNotPreserveOpaqueAccountWhenJwtNamesDifferentAccount();
    testRefreshDoesNotMaskChangedJwtIdentityWhenJwtNamesSameAccount();
    testRefreshDoesNotPreserveKnownJwtIdentityForUnknownResponse();
    testCredentialsRefreshRejectsUnknownIdentityBeforePersistence();
    testOAuthErrorRedactsTokenLikeErrorDescription();
    System.out.println("All Entra OAuth token client tests passed");
  }

  private static void testDeviceCodePollingHandlesPendingSlowDownAndSuccess() throws Exception {
    SequencedHttpClient httpClient = new SequencedHttpClient(
        "{\"device_code\":\"DEVICE_CODE_TEST_VALUE\",\"user_code\":\"USER_CODE_TEST_VALUE\"," +
            "\"verification_uri\":\"https://microsoft.com/devicelogin\",\"message\":\"message\"," +
            "\"expires_in\":900,\"interval\":2}",
        "{\"error\":\"authorization_pending\"}",
        "{\"error\":\"slow_down\"}",
        "{\"access_token\":\"ACCESS_TOKEN_TEST_VALUE\",\"refresh_token\":\"REFRESH_TOKEN_TEST_VALUE\",\"expires_in\":3600}");
    EntraOAuthTokenClient client = new EntraOAuthTokenClient(httpClient);
    EntraOAuthTokenClient.DeviceCodeChallenge challenge = client.requestDeviceCode(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "CLIENT_ID_TEST_VALUE",
        EntraOAuthTokenSet.DEFAULT_SCOPE);
    RecordingPollController controller = new RecordingPollController(false);
    EntraOAuthTokenSet tokenSet = client.pollDeviceCode(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "CLIENT_ID_TEST_VALUE",
        EntraOAuthTokenSet.DEFAULT_SCOPE,
        challenge,
        controller);
    assertEquals("ACCESS_TOKEN_TEST_VALUE", tokenSet.getAccessToken(), "access token");
    assertEquals("REFRESH_TOKEN_TEST_VALUE", tokenSet.getRefreshToken(), "refresh token");
    assertEquals(4, httpClient.sendCount, "device-code HTTP request count");
    assertEquals(Long.valueOf(2000L), controller.sleeps.get(0), "authorization_pending sleep");
    assertEquals(Long.valueOf(7000L), controller.sleeps.get(1), "slow_down sleep");
  }

  private static void testDeviceCodePollingPropagatesCancellation() throws Exception {
    SequencedHttpClient httpClient = new SequencedHttpClient(
        "{\"device_code\":\"DEVICE_CODE_TEST_VALUE\",\"user_code\":\"USER_CODE_TEST_VALUE\"," +
            "\"verification_uri\":\"https://microsoft.com/devicelogin\",\"expires_in\":900,\"interval\":1}",
        "{\"error\":\"authorization_pending\"}");
    EntraOAuthTokenClient client = new EntraOAuthTokenClient(httpClient);
    EntraOAuthTokenClient.DeviceCodeChallenge challenge = client.requestDeviceCode(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "CLIENT_ID_TEST_VALUE",
        EntraOAuthTokenSet.DEFAULT_SCOPE);
    try {
      client.pollDeviceCode(
          EntraOAuthTokenSet.DEFAULT_TENANT,
          "CLIENT_ID_TEST_VALUE",
          EntraOAuthTokenSet.DEFAULT_SCOPE,
          challenge,
          new RecordingPollController(true));
      throw new AssertionError("device-code cancellation should propagate");
    } catch (InterruptedException expected) {
      assertEquals(2, httpClient.sendCount, "canceled device-code HTTP request count");
    }
  }

  private static void testDeviceCodeChallengeRequiresRequiredFields() throws Exception {
    SequencedHttpClient httpClient = new SequencedHttpClient(
        "{\"user_code\":\"USER_CODE_TEST_VALUE\",\"verification_uri\":\"https://microsoft.com/devicelogin\","
            + "\"expires_in\":900,\"interval\":1}");
    EntraOAuthTokenClient client = new EntraOAuthTokenClient(httpClient);
    assertThrowsTfvcException(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        client.requestDeviceCode(
            EntraOAuthTokenSet.DEFAULT_TENANT,
            "CLIENT_ID_TEST_VALUE",
            EntraOAuthTokenSet.DEFAULT_SCOPE);
      }
    }, "missing device-code field");
  }

  private static void testMalformedTokenJsonFailsWithStatusContext() throws Exception {
    SequencedHttpClient httpClient = new SequencedHttpClient(
        "{\"device_code\":\"DEVICE_CODE_TEST_VALUE\",\"user_code\":\"USER_CODE_TEST_VALUE\","
            + "\"verification_uri\":\"https://microsoft.com/devicelogin\",\"expires_in\":900,\"interval\":1}",
        "<html>not json</html>");
    EntraOAuthTokenClient client = new EntraOAuthTokenClient(httpClient);
    EntraOAuthTokenClient.DeviceCodeChallenge challenge = client.requestDeviceCode(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "CLIENT_ID_TEST_VALUE",
        EntraOAuthTokenSet.DEFAULT_SCOPE);
    try {
      client.pollDeviceCode(
          EntraOAuthTokenSet.DEFAULT_TENANT,
          "CLIENT_ID_TEST_VALUE",
          EntraOAuthTokenSet.DEFAULT_SCOPE,
          challenge,
          null);
      throw new AssertionError("malformed token JSON should fail");
    } catch (TfvcException expected) {
      assertContains(expected.getMessage(), "HTTP 200", "malformed token JSON status");
    }
  }

  private static void testRefreshUsesRefreshTokenAndPreservesFallback() throws Exception {
    SequencedHttpClient httpClient = new SequencedHttpClient(
        "{\"access_token\":\"ACCESS_TOKEN_REFRESHED_TEST_VALUE\",\"expires_in\":3600}");
    EntraOAuthTokenClient client = new EntraOAuthTokenClient(httpClient);
    EntraOAuthTokenSet refreshed = client.refresh(new EntraOAuthTokenSet(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "CLIENT_ID_TEST_VALUE",
        EntraOAuthTokenSet.DEFAULT_SCOPE,
        "ACCESS_TOKEN_OLD_TEST_VALUE",
        "REFRESH_TOKEN_OLD_TEST_VALUE",
        0L,
        "user@example.invalid"));
    assertEquals("ACCESS_TOKEN_REFRESHED_TEST_VALUE", refreshed.getAccessToken(), "refreshed access token");
    assertEquals("REFRESH_TOKEN_OLD_TEST_VALUE", refreshed.getRefreshToken(), "refresh token fallback");
    assertContains(httpClient.requestBodies.get(0), "grant_type=refresh_token", "refresh grant type");
    assertContains(httpClient.requestBodies.get(0), "client_id=CLIENT_ID_TEST_VALUE", "refresh client id");
    assertContains(httpClient.requestBodies.get(0), "refresh_token=REFRESH_TOKEN_OLD_TEST_VALUE", "refresh token form");
  }

  private static void testRefreshPreservesStableOpaqueAccountDuringRotatedRefresh() throws Exception {
    SequencedHttpClient httpClient = new SequencedHttpClient(
        "{\"access_token\":\"OPAQUE_ACCESS_ROTATED_TEST_VALUE\"," +
            "\"refresh_token\":\"OPAQUE_REFRESH_ROTATED_TEST_VALUE\",\"expires_in\":3600}");
    EntraOAuthTokenClient client = new EntraOAuthTokenClient(httpClient);
    EntraOAuthTokenSet initial = new EntraOAuthTokenSet(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "CLIENT_ID_TEST_VALUE",
        EntraOAuthTokenSet.DEFAULT_SCOPE,
        "OPAQUE_ACCESS_INITIAL_TEST_VALUE",
        "OPAQUE_REFRESH_INITIAL_TEST_VALUE",
        0L,
        "stable-account@example.invalid");

    EntraOAuthTokenSet refreshed = client.refresh(initial);

    assertEquals("OPAQUE_ACCESS_ROTATED_TEST_VALUE", refreshed.getAccessToken(), "rotated opaque access token");
    assertEquals("OPAQUE_REFRESH_ROTATED_TEST_VALUE", refreshed.getRefreshToken(), "rotated opaque refresh token");
    assertEquals("stable-account@example.invalid", refreshed.getAccountName(), "stable opaque account name");
    assertTrue(EntraOAuthCredentials.sameIdentity(initial, refreshed),
        "rotated opaque refresh should retain enough stable account identity to be accepted");
  }

  private static void testRefreshPreservesOpaqueAccountWhenJwtNamesSameAccount() throws Exception {
    String accountName = "stable-account@example.invalid";
    String accessToken = jwt(
        "{\"tid\":\"TENANT_ID_TEST_VALUE\",\"oid\":\"OBJECT_ID_TEST_VALUE\"," +
            "\"preferred_username\":\"" + accountName + "\"}");
    SequencedHttpClient httpClient = new SequencedHttpClient(
        "{\"access_token\":\"" + accessToken + "\",\"refresh_token\":\"OPAQUE_REFRESH_ROTATED_TEST_VALUE\"," +
            "\"expires_in\":3600}");
    EntraOAuthTokenClient client = new EntraOAuthTokenClient(httpClient);
    EntraOAuthTokenSet initial = new EntraOAuthTokenSet(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "CLIENT_ID_TEST_VALUE",
        EntraOAuthTokenSet.DEFAULT_SCOPE,
        "OPAQUE_ACCESS_INITIAL_TEST_VALUE",
        "OPAQUE_REFRESH_INITIAL_TEST_VALUE",
        0L,
        accountName);

    EntraOAuthTokenSet refreshed = client.refresh(initial);

    assertEquals(accessToken, refreshed.getAccessToken(), "JWT access token");
    assertEquals(accountName, refreshed.getAccountName(), "JWT account name");
    assertTrue(EntraOAuthCredentials.sameIdentity(initial, refreshed),
        "opaque-to-JWT refresh should be accepted when the JWT names the same account");
  }

  private static void testRefreshDoesNotPreserveOpaqueAccountWhenJwtNamesDifferentAccount() throws Exception {
    String accessToken = jwt(
        "{\"tid\":\"TENANT_ID_TEST_VALUE\",\"oid\":\"OBJECT_ID_TEST_VALUE\"," +
            "\"preferred_username\":\"other-account@example.invalid\"}");
    SequencedHttpClient httpClient = new SequencedHttpClient(
        "{\"access_token\":\"" + accessToken + "\",\"refresh_token\":\"OPAQUE_REFRESH_ROTATED_TEST_VALUE\"," +
            "\"expires_in\":3600}");
    EntraOAuthTokenClient client = new EntraOAuthTokenClient(httpClient);
    EntraOAuthTokenSet initial = new EntraOAuthTokenSet(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "CLIENT_ID_TEST_VALUE",
        EntraOAuthTokenSet.DEFAULT_SCOPE,
        "OPAQUE_ACCESS_INITIAL_TEST_VALUE",
        "OPAQUE_REFRESH_INITIAL_TEST_VALUE",
        0L,
        "stable-account@example.invalid");

    EntraOAuthTokenSet refreshed = client.refresh(initial);

    assertTrue(!EntraOAuthCredentials.sameIdentity(initial, refreshed),
        "opaque-to-JWT refresh must still reject a JWT that names a different account");
  }

  private static void testRefreshDoesNotMaskChangedJwtIdentityWhenJwtNamesSameAccount() throws Exception {
    String accountName = "stable-account@example.invalid";
    String initialAccessToken = jwt(
        "{\"tid\":\"TENANT_ID_INITIAL_TEST_VALUE\",\"oid\":\"OBJECT_ID_INITIAL_TEST_VALUE\"," +
            "\"preferred_username\":\"" + accountName + "\"}");
    String refreshedAccessToken = jwt(
        "{\"tid\":\"TENANT_ID_REFRESHED_TEST_VALUE\",\"oid\":\"OBJECT_ID_REFRESHED_TEST_VALUE\"," +
            "\"preferred_username\":\"" + accountName + "\"}");
    SequencedHttpClient httpClient = new SequencedHttpClient(
        "{\"access_token\":\"" + refreshedAccessToken + "\",\"refresh_token\":\"JWT_REFRESH_ROTATED_TEST_VALUE\"," +
            "\"expires_in\":3600}");
    EntraOAuthTokenClient client = new EntraOAuthTokenClient(httpClient);
    EntraOAuthTokenSet initial = new EntraOAuthTokenSet(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "CLIENT_ID_TEST_VALUE",
        EntraOAuthTokenSet.DEFAULT_SCOPE,
        initialAccessToken,
        "JWT_REFRESH_INITIAL_TEST_VALUE",
        0L,
        accountName);

    EntraOAuthTokenSet refreshed = client.refresh(initial);

    assertEquals(refreshedAccessToken, refreshed.getAccessToken(), "refreshed JWT access token");
    assertTrue(!EntraOAuthCredentials.sameIdentity(initial, refreshed),
        "JWT-to-JWT refresh must reject changed tid/oid identity even when preferred_username matches");
  }

  private static void testRefreshDoesNotPreserveKnownJwtIdentityForUnknownResponse() throws Exception {
    String accountName = "stable-account@example.invalid";
    String initialAccessToken = jwt(
        "{\"tid\":\"TENANT_ID_TEST_VALUE\",\"oid\":\"OBJECT_ID_TEST_VALUE\"," +
            "\"preferred_username\":\"" + accountName + "\"}");
    SequencedHttpClient httpClient = new SequencedHttpClient(
        "{\"access_token\":\"OPAQUE_ACCESS_REFRESHED_TEST_VALUE\"," +
            "\"refresh_token\":\"JWT_REFRESH_ROTATED_TEST_VALUE\",\"expires_in\":3600}");
    EntraOAuthTokenClient client = new EntraOAuthTokenClient(httpClient);
    EntraOAuthTokenSet initial = new EntraOAuthTokenSet(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "CLIENT_ID_TEST_VALUE",
        EntraOAuthTokenSet.DEFAULT_SCOPE,
        initialAccessToken,
        "JWT_REFRESH_INITIAL_TEST_VALUE",
        0L,
        accountName);

    EntraOAuthTokenSet refreshed = client.refresh(initial);

    assertEquals("OPAQUE_ACCESS_REFRESHED_TEST_VALUE", refreshed.getAccessToken(), "refreshed opaque access token");
    assertEquals(accountName, refreshed.getAccountName(), "fallback account name");
    assertTrue(!EntraOAuthCredentials.sameIdentity(initial, refreshed),
        "JWT-to-opaque refresh must reject unknown refreshed identity when the previous JWT identity was known");
  }

  private static void testCredentialsRefreshRejectsUnknownIdentityBeforePersistence() throws Exception {
    String accountName = "stable-account@example.invalid";
    String initialAccessToken = jwt(
        "{\"tid\":\"TENANT_ID_TEST_VALUE\",\"oid\":\"OBJECT_ID_TEST_VALUE\"," +
            "\"preferred_username\":\"" + accountName + "\"}");
    final EntraOAuthTokenSet initial = new EntraOAuthTokenSet(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "CLIENT_ID_TEST_VALUE",
        EntraOAuthTokenSet.DEFAULT_SCOPE,
        initialAccessToken,
        "JWT_REFRESH_INITIAL_TEST_VALUE",
        0L,
        accountName);
    Credentials initialCredentials = EntraOAuthCredentials.create(initial);
    final boolean[] refreshCalled = new boolean[] {false};

    try {
      EntraOAuthCredentials.refreshTokenSetOrThrow(
          new URI("https://dev.azure.com/example"),
          initialCredentials,
          new EntraOAuthCredentials.TokenRefresher() {
            @Override
            public EntraOAuthTokenSet refresh(EntraOAuthTokenSet tokens) {
              refreshCalled[0] = true;
              assertTrue(EntraOAuthCredentials.sameIdentity(initial, tokens),
                  "credentials refresh should pass the parsed token set to the refresher");
              assertEquals(initial.getRefreshToken(), tokens.getRefreshToken(), "parsed refresh token");
              return new EntraOAuthTokenSet(
                  tokens.getTenantId(),
                  tokens.getClientId(),
                  tokens.getScope(),
                  "OPAQUE_ACCESS_REFRESHED_TEST_VALUE",
                  "JWT_REFRESH_ROTATED_TEST_VALUE",
                  (System.currentTimeMillis() / 1000L) + 3600L,
                  "Microsoft Entra account");
            }
          });
      throw new AssertionError("unknown refreshed Entra identity should be rejected");
    } catch (TfvcException expected) {
      assertContains(
          expected.getMessage(),
          "different account",
          "credentials refresh should reject unknown refreshed identity before persistence");
      assertTrue(refreshCalled[0], "credentials refresh should exercise the EntraOAuthCredentials refresh path");
    }
  }

  private static void testOAuthErrorRedactsTokenLikeErrorDescription() throws Exception {
    String tokenLikeValue =
        "eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9.eyJ0aWQiOiJ0ZW5hbnQiLCJvaWQiOiJ1c2VyIn0.signature";
    SequencedHttpClient httpClient = new SequencedHttpClient(
        "{\"error\":\"invalid_grant\",\"error_description\":\"Refresh token " + tokenLikeValue +
            " is invalid. token=TOKEN_FIELD_TEST_VALUE access_token=ACCESS_FIELD_TEST_VALUE\"}");
    EntraOAuthTokenClient client = new EntraOAuthTokenClient(httpClient);

    try {
      client.refresh(new EntraOAuthTokenSet(
          EntraOAuthTokenSet.DEFAULT_TENANT,
          "CLIENT_ID_TEST_VALUE",
          EntraOAuthTokenSet.DEFAULT_SCOPE,
          "ACCESS_TOKEN_OLD_TEST_VALUE",
          "REFRESH_TOKEN_OLD_TEST_VALUE",
          0L,
          "user@example.invalid"));
      throw new AssertionError("OAuth error response should fail refresh");
    } catch (TfvcException expected) {
      String message = expected.getMessage();
      assertContains(message, "invalid_grant", "OAuth error code should remain visible");
      assertNotContains(message, tokenLikeValue, "OAuth token-like error_description should be redacted");
      assertNotContains(message, "TOKEN_FIELD_TEST_VALUE", "OAuth token field in error_description should be redacted");
      assertNotContains(message, "ACCESS_FIELD_TEST_VALUE", "OAuth access token field in error_description should be redacted");
    }
  }

  private static void assertEquals(Object expected, Object actual, String label) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      throw new AssertionError(label + ": expected=" + expected + " actual=" + actual);
    }
  }

  private static void assertTrue(boolean condition, String label) {
    if (!condition) {
      throw new AssertionError(label);
    }
  }

  private static void assertContains(String value, String expected, String label) {
    if (value == null || !value.contains(expected)) {
      throw new AssertionError(label + ": expected to contain " + expected + " in " + value);
    }
  }

  private static void assertNotContains(String value, String unexpected, String label) {
    if (value != null && value.contains(unexpected)) {
      throw new AssertionError(label + ": did not expect " + unexpected + " in " + value);
    }
  }

  private static void assertThrowsTfvcException(ThrowingRunnable runnable, String label) throws Exception {
    try {
      runnable.run();
      throw new AssertionError(label + " should throw TfvcException");
    } catch (TfvcException expected) {
    }
  }

  private static String jwt(String payloadJson) {
    return base64Url("{\"alg\":\"none\"}") + "." + base64Url(payloadJson) + ".signature";
  }

  private static String base64Url(String value) {
    return Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString(value.getBytes(StandardCharsets.UTF_8));
  }

  private interface ThrowingRunnable {
    void run() throws Exception;
  }

  private static final class RecordingPollController implements EntraOAuthTokenClient.PollController {
    private final boolean cancelOnSleep;
    private final List<Long> sleeps = new ArrayList<Long>();

    private RecordingPollController(boolean cancelOnSleep) {
      this.cancelOnSleep = cancelOnSleep;
    }

    @Override
    public void onPoll(String text) {
    }

    @Override
    public void sleep(long millis) throws InterruptedException {
      sleeps.add(Long.valueOf(millis));
      if (cancelOnSleep) {
        throw new InterruptedException("canceled");
      }
    }
  }

  private static final class SequencedHttpClient extends HttpClient {
    private final List<byte[]> responses = new ArrayList<byte[]>();
    private final List<String> requestBodies = new ArrayList<String>();
    private int sendCount;

    private SequencedHttpClient(String... responses) {
      for (String response : responses) {
        this.responses.add(response.getBytes(StandardCharsets.UTF_8));
      }
    }

    @Override
    public Optional<CookieHandler> cookieHandler() {
      return Optional.empty();
    }

    @Override
    public Optional<Duration> connectTimeout() {
      return Optional.of(Duration.ofSeconds(5));
    }

    @Override
    public Redirect followRedirects() {
      return Redirect.NEVER;
    }

    @Override
    public Optional<ProxySelector> proxy() {
      return Optional.empty();
    }

    @Override
    public SSLContext sslContext() {
      try {
        return SSLContext.getDefault();
      } catch (Exception e) {
        throw new IllegalStateException(e);
      }
    }

    @Override
    public SSLParameters sslParameters() {
      return new SSLParameters();
    }

    @Override
    public Optional<Authenticator> authenticator() {
      return Optional.empty();
    }

    @Override
    public Version version() {
      return Version.HTTP_1_1;
    }

    @Override
    public Optional<Executor> executor() {
      return Optional.empty();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> responseBodyHandler)
        throws IOException, InterruptedException {
      if (sendCount >= responses.size()) {
        throw new IOException("No fake Entra OAuth response for request " + request.uri());
      }
      requestBodies.add(requestBody(request));
      byte[] body = responses.get(sendCount++);
      String json = new String(body, StandardCharsets.UTF_8);
      int statusCode = json.contains("\"error\"") ? 400 : 200;
      return new StaticHttpResponse<T>(request, statusCode, (T) json);
    }

    @Override
    public <T> CompletableFuture<HttpResponse<T>> sendAsync(HttpRequest request,
                                                            HttpResponse.BodyHandler<T> responseBodyHandler) {
      CompletableFuture<HttpResponse<T>> future = new CompletableFuture<HttpResponse<T>>();
      future.completeExceptionally(new UnsupportedOperationException("sendAsync is not used by these tests"));
      return future;
    }

    @Override
    public <T> CompletableFuture<HttpResponse<T>> sendAsync(
        HttpRequest request,
        HttpResponse.BodyHandler<T> responseBodyHandler,
        HttpResponse.PushPromiseHandler<T> pushPromiseHandler) {
      CompletableFuture<HttpResponse<T>> future = new CompletableFuture<HttpResponse<T>>();
      future.completeExceptionally(new UnsupportedOperationException("sendAsync is not used by these tests"));
      return future;
    }
  }

  private static String requestBody(HttpRequest request) throws IOException, InterruptedException {
    Optional<HttpRequest.BodyPublisher> publisher = request.bodyPublisher();
    if (!publisher.isPresent()) {
      return "";
    }
    final java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
    final CompletableFuture<Void> done = new CompletableFuture<Void>();
    publisher.get().subscribe(new java.util.concurrent.Flow.Subscriber<java.nio.ByteBuffer>() {
      @Override
      public void onSubscribe(java.util.concurrent.Flow.Subscription subscription) {
        subscription.request(Long.MAX_VALUE);
      }

      @Override
      public void onNext(java.nio.ByteBuffer item) {
        byte[] bytes = new byte[item.remaining()];
        item.get(bytes);
        out.write(bytes, 0, bytes.length);
      }

      @Override
      public void onError(Throwable throwable) {
        done.completeExceptionally(throwable);
      }

      @Override
      public void onComplete() {
        done.complete(null);
      }
    });
    try {
      done.get();
    } catch (java.util.concurrent.ExecutionException e) {
      throw new IOException("Cannot read request body", e.getCause());
    }
    return new String(out.toByteArray(), StandardCharsets.UTF_8);
  }

  private static final class StaticHttpResponse<T> implements HttpResponse<T> {
    private final HttpRequest request;
    private final int statusCode;
    private final T body;

    private StaticHttpResponse(HttpRequest request, int statusCode, T body) {
      this.request = request;
      this.statusCode = statusCode;
      this.body = body;
    }

    @Override
    public int statusCode() {
      return statusCode;
    }

    @Override
    public HttpRequest request() {
      return request;
    }

    @Override
    public Optional<HttpResponse<T>> previousResponse() {
      return Optional.empty();
    }

    @Override
    public HttpHeaders headers() {
      return HttpHeaders.of(new LinkedHashMap<String, List<String>>(), (name, value) -> true);
    }

    @Override
    public T body() {
      return body;
    }

    @Override
    public Optional<javax.net.ssl.SSLSession> sslSession() {
      return Optional.empty();
    }

    @Override
    public URI uri() {
      return request.uri();
    }

    @Override
    public HttpClient.Version version() {
      return HttpClient.Version.HTTP_1_1;
    }
  }
}
