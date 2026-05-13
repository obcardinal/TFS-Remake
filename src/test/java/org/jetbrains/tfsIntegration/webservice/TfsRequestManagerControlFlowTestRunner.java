package org.jetbrains.tfsIntegration.webservice;

import com.intellij.openapi.progress.ProcessCanceledException;
import java.io.IOException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.apache.axis2.AxisFault;
import org.jetbrains.tfsIntegration.exceptions.ConnectionFailedException;
import org.jetbrains.tfsIntegration.exceptions.ConnectionTimeoutException;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.exceptions.TfsExceptionManager;

public final class TfsRequestManagerControlFlowTestRunner {
  private TfsRequestManagerControlFlowTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    assertTfsExceptionManagerRethrowsProcessCanceledException();
    assertTfsExceptionManagerFindsWrappedProcessCanceledException();
    assertTfsExceptionManagerFindsNestedTransportException();
    assertTfsExceptionManagerFindsReadTimeout();
    assertTfsRequestManagerDoesNotLogProcessCanceledExceptionAsUnknown();
    assertLegacyWebServiceTimeoutsAreBoundedByDefault();
    assertEntraOAuthCannotUseLegacySoapHelpers();
    assertLegacyRequestManagerDoesNotPromptOrDowngradeEntraCredentials();
    System.out.println("All TFS request control-flow tests passed");
  }

  private static void assertTfsExceptionManagerRethrowsProcessCanceledException() {
    ProcessCanceledException canceled = new ProcessCanceledException();
    try {
      TfsExceptionManager.processException(canceled);
      throw new AssertionError("ProcessCanceledException should be rethrown directly");
    } catch (ProcessCanceledException expected) {
      assertSame(canceled, expected, "direct canceled instance");
    }
  }

  private static void assertTfsExceptionManagerFindsWrappedProcessCanceledException() {
    ProcessCanceledException canceled = new ProcessCanceledException();
    try {
      TfsExceptionManager.processException(new Exception("wrapped cancellation", canceled));
      throw new AssertionError("Wrapped ProcessCanceledException should be rethrown directly");
    } catch (ProcessCanceledException expected) {
      assertSame(canceled, expected, "wrapped canceled instance");
    }
  }

  private static void assertTfsExceptionManagerFindsNestedTransportException() {
    SocketException reset = new SocketException("Connection reset");
    TfsException mapped = TfsExceptionManager.processException(AxisFault.makeFault(new RuntimeException("wrapper", reset)));
    if (!(mapped instanceof ConnectionFailedException)) {
      throw new AssertionError("Nested SOAP transport reset should map to ConnectionFailedException but was "
          + mapped.getClass().getName());
    }
    assertSame(reset, mapped.getCause(), "nested transport cause");

    TfsException messageOnly = TfsExceptionManager.processException(new AxisFault("Connection reset"));
    if (!(messageOnly instanceof ConnectionFailedException)) {
      throw new AssertionError("SOAP transport reset message should map to ConnectionFailedException but was "
          + messageOnly.getClass().getName());
    }
  }

  private static void assertTfsExceptionManagerFindsReadTimeout() {
    SocketTimeoutException timeout = new SocketTimeoutException("Read timed out");
    TfsException mapped = TfsExceptionManager.processException(AxisFault.makeFault(new RuntimeException("wrapper", timeout)));
    if (!(mapped instanceof ConnectionTimeoutException)) {
      throw new AssertionError("Nested SOAP read timeout should map to ConnectionTimeoutException but was "
          + mapped.getClass().getName());
    }
    assertSame(timeout, mapped.getCause(), "nested timeout cause");

    TfsException messageOnly = TfsExceptionManager.processException(new AxisFault("Read timed out"));
    if (!(messageOnly instanceof ConnectionTimeoutException)) {
      throw new AssertionError("SOAP read timeout message should map to ConnectionTimeoutException but was "
          + messageOnly.getClass().getName());
    }
  }

  private static void assertTfsRequestManagerDoesNotLogProcessCanceledExceptionAsUnknown() throws IOException {
    String source = source("src/main/java/org/jetbrains/tfsIntegration/webservice/TfsRequestManager.java");
    assertContains(source, "catch (ProcessCanceledException var18)", "background cancellation catch");
    assertContains(source, "throw var18;", "background cancellation rethrow");
    assertContains(source, "logRequestException(tfsException)", "background request exception logging helper");
    assertContains(source, "TfsRequestManager.logRequestException(this.myError)", "foreground request exception logging helper");
    assertNotContains(source, "TfsRequestManager.LOG.warn(var7)", "foreground transport failures should not log raw scary stacks");
    assertContains(source, "TFS request transport failure", "transport failures should be logged without scary retryable WARN stack traces");
    assertContains(source, "ConnectionTimeoutException", "timeout failures should be logged through the quiet transport path");
    assertContains(source, "private ProcessCanceledException myCanceled;", "foreground cancellation field");
    assertContains(source, "private volatile boolean myWaitCanceled;", "foreground wait cancellation field");
    assertContains(source, "catch (ProcessCanceledException var7)", "foreground cancellation catch");
    assertContains(source, "this.myCanceled = var7;", "foreground cancellation storage");
    assertContains(source, "this.myWaitCanceled = true;", "foreground wait cancellation storage");
    assertContains(source, "return completed && !this.myWaitCanceled;", "foreground cancellation execute result");
    assertContains(source, "getCanceled()", "foreground cancellation accessor");
    assertContains(source, "shouldSerializeWithServer()", "request-level serialization policy");
    assertContains(source, "if (request.shouldSerializeWithServer())", "background request serialization should be opt-out for independent clients");
    assertContains(source, "if (this.myRequest.shouldSerializeWithServer())", "foreground request serialization should be opt-out for independent clients");
    assertContains(source, "expectedStoredCredentials", "request manager should keep a credential snapshot for guarded persistence");
    assertContains(source, "storeRequestCredentials", "request manager should route persistence through a stale-write guard");
    assertContains(source, "storeCredentialsIfCurrent", "Entra request persistence should be guarded against stale snapshots");
    assertNotContains(source, "storeCredentials(this.myServerUri", "request manager should not blindly store request credentials");

    int backgroundCanceledCatch = source.indexOf("catch (ProcessCanceledException var18)");
    int backgroundBroadCatch = source.indexOf("catch (Exception var18)");
    assertBefore(backgroundCanceledCatch, backgroundBroadCatch, "background cancellation catch order");

    int foregroundCanceledCatch = source.indexOf("catch (ProcessCanceledException var7)");
    int foregroundBroadCatch = source.indexOf("catch (Exception var7)");
    assertBefore(foregroundCanceledCatch, foregroundBroadCatch, "foreground cancellation catch order");
  }

  private static void assertLegacyWebServiceTimeoutsAreBoundedByDefault() throws IOException {
    String source = source("src/main/java/org/jetbrains/tfsIntegration/webservice/WebServiceHelper.java");
    assertContains(source, "setConnectionTimeout(SOCKET_TIMEOUT)",
        "legacy HTTP client should always set a bounded connect timeout");
    assertContains(source, "setSoTimeout(SOCKET_TIMEOUT)",
        "legacy HTTP client should always set a bounded socket timeout");
    assertContains(source, "private static final int DEFAULT_SOCKET_TIMEOUT = 30000",
        "legacy SOAP timeout should keep a bounded 30s default");
    assertContains(source, "configuredTimeout > 0 ? configuredTimeout : DEFAULT_SOCKET_TIMEOUT",
        "legacy SOAP timeout override must not allow an unbounded zero or negative timeout");
    assertContains(source, "options.setProperty(\"CONNECTION_TIMEOUT\", SOCKET_TIMEOUT)",
        "legacy Axis stubs should always set a bounded connect timeout");
    assertContains(source, "options.setProperty(\"SO_TIMEOUT\", SOCKET_TIMEOUT)",
        "legacy Axis stubs should always set a bounded socket timeout");
    if (source.contains("Registry.is(\"tfs.set.connection.timeout\"")) {
      throw new AssertionError("legacy connect timeout must not depend on an opt-in registry flag");
    }
  }

  private static void assertEntraOAuthCannotUseLegacySoapHelpers() throws IOException {
    String webServiceHelper = source("src/main/java/org/jetbrains/tfsIntegration/webservice/WebServiceHelper.java");
    assertContains(webServiceHelper, "credentials.getType() == Credentials.Type.EntraOAuth",
        "legacy SOAP stub setup should reject Entra OAuth credentials");
    assertContains(webServiceHelper, "Microsoft Entra OAuth is REST-only",
        "legacy SOAP Entra rejection should explain REST-only mode");
    assertContains(webServiceHelper, "guardEntraOAuthLegacyHttp(credentials);",
        "legacy raw HTTP helpers should reject Entra OAuth credentials");
    assertContains(webServiceHelper, "cannot configure legacy raw HTTP helpers",
        "legacy raw HTTP Entra rejection should explain REST-only mode");
    assertBefore(
        webServiceHelper.indexOf("credentials.getType() == Credentials.Type.EntraOAuth"),
        webServiceHelper.indexOf("Authenticator auth = new Authenticator()"),
        "Entra OAuth guard must run before NTLM/Basic SOAP configuration");
    assertBefore(
        webServiceHelper.indexOf("setupHttpClient(credentials, serverUri, httpClient);\n      GetMethod method = new GetMethod(downloadUrl);"),
        webServiceHelper.indexOf("GetMethod method = new GetMethod(downloadUrl);"),
        "raw HTTP GET must configure/reject credentials before opening the GET method");
    assertBefore(
        webServiceHelper.indexOf("setupHttpClient(credentials, serverUri, httpClient);\n      PostMethod method = new PostMethod(uploadUrl);"),
        webServiceHelper.indexOf("PostMethod method = new PostMethod(uploadUrl);"),
        "raw HTTP POST must configure/reject credentials before opening the POST method");
    assertBefore(
        webServiceHelper.indexOf("guardEntraOAuthLegacyHttp(credentials);\n      setCredentials(httpClient, credentials, serverUri);"),
        webServiceHelper.indexOf("setProxy(httpClient);"),
        "setupHttpClient must reject Entra OAuth before proxy/auth side effects");
    int rawHttpCredentialsGuard = webServiceHelper.indexOf(
        "guardEntraOAuthLegacyHttp(credentials);\n\n      if (credentials.getType() == Credentials.Type.Alternate)");
    assertBefore(
        rawHttpCredentialsGuard,
        webServiceHelper.indexOf("BasicScheme.authenticate(new UsernamePasswordCredentials(credentials.getUserName(), credentials.getPassword()), \"UTF-8\")",
            rawHttpCredentialsGuard),
        "raw HTTP Entra guard must run before Basic authentication configuration");
    assertBefore(
        rawHttpCredentialsGuard,
        webServiceHelper.indexOf("NTCredentials ntCreds = new NTCredentials", rawHttpCredentialsGuard),
        "raw HTTP Entra guard must run before NTLM authentication configuration");

    String connectionHelper = source("src/main/java/org/jetbrains/tfsIntegration/config/TfsServerConnectionHelper.java");
    assertContains(connectionHelper, "guardEntraOAuthLegacySoap(credentials, \"server connection\")",
        "legacy server connection helper should reject Entra before SOAP connect");
    assertContains(connectionHelper, "guardEntraOAuthLegacySoap(authorizedCredentials, \"workspace discovery\")",
        "legacy workspace discovery helper should reject Entra before SOAP queryWorkspaces");
    assertBefore(
        connectionHelper.indexOf("guardEntraOAuthLegacySoap(credentials, \"server connection\")"),
        connectionHelper.indexOf("WebServiceHelper.getStubConfigurationContext()"),
        "Entra OAuth server connection guard must run before SOAP stub setup");
    assertBefore(
        connectionHelper.indexOf("guardEntraOAuthLegacySoap(authorizedCredentials, \"workspace discovery\")"),
        connectionHelper.indexOf("beans.getRepositoryStub(authorizedCredentials, pi).queryWorkspaces"),
        "Entra OAuth workspace discovery guard must run before SOAP queryWorkspaces");
  }

  private static void assertLegacyRequestManagerDoesNotPromptOrDowngradeEntraCredentials() throws IOException {
    String source = source("src/main/java/org/jetbrains/tfsIntegration/webservice/TfsRequestManager.java");
    String shouldShowLoginDialog = methodBody(source, "public static boolean shouldShowLoginDialog(URI serverUri)");
    assertOrderedContains(shouldShowLoginDialog, "stored Entra credentials should not open the legacy login dialog",
        "Credentials credentials = TFSConfigurationManager.getInstance().getCredentials(serverUri);",
        "if (credentials == null)",
        "if (isEntraCredentials(credentials))",
        "return false;",
        "credentials.shouldShowLoginDialog() || TfsLoginDialog.shouldPromptForProxyPassword(true)");
    assertNotContains(shouldShowLoginDialog, "getLegacyLoginDialogCredentials",
        "stored Entra credentials must not be converted to legacy dialog credentials");

    String shouldShowLoginDialogForCredentials = methodBody(source,
        "private boolean shouldShowLoginDialogForCredentials(@Nullable Credentials overrideCredentials, boolean force)");
    assertContains(shouldShowLoginDialogForCredentials,
        "return overrideCredentials == null && this.shouldShowDialog(force);",
        "foreground override credentials should run directly instead of opening the legacy login dialog");
    assertNotContains(shouldShowLoginDialogForCredentials, "getLegacyLoginDialogCredentials",
        "foreground override credentials must not be converted to legacy dialog credentials");

    String background = methodBody(source,
        "public <T> T executeRequestInBackground(Object projectOrComponent, boolean force, TfsRequestManager.Request<T> request)");
    assertContains(background, "Ref<TfsException> retryError = new Ref();",
        "background unauthorized retry should retain the original error");
    assertOrderedContains(background, "background legacy dialog skip should refresh stale credential snapshots",
        "Credentials storedCredentials = TFSConfigurationManager.getInstance().getCredentials(this.myServerUri);",
        "credentials.set(storedCredentials);",
        "expectedStoredCredentials.set(storedCredentials);");
    assertOrderedContains(background, "background unauthorized retry should recheck stored Entra before opening the legacy dialog",
        "if (!message.isNull())",
        "Credentials storedCredentials = TFSConfigurationManager.getInstance().getCredentials(this.myServerUri);",
        "if (isEntraCredentials(storedCredentials))",
        "credentials.set(storedCredentials);",
        "expectedStoredCredentials.set(storedCredentials);",
        "throw retryError.isNull() ? new AuthCancelledException(this.myServerUri) : (TfsException)retryError.get();",
        "TfsLoginDialog d;");
    String backgroundUnauthorized = slice(background,
        "if (!(tfsException instanceof UnauthorizedException))",
        "message.set(getMessage(tfsException, ((Credentials)credentials.get()).getType()));");
    assertOrderedContains(backgroundUnauthorized,
        "background Entra unauthorized responses should fail closed instead of opening the legacy login dialog",
        "if (isEntraCredentials((Credentials)credentials.get()))",
        "throw tfsException;",
        "retryError.set(tfsException);",
        "message.set(getMessage(tfsException, ((Credentials)credentials.get()).getType()))");
    assertNotContains(backgroundUnauthorized, "TfsLoginDialog",
        "background Entra unauthorized response must not construct the legacy login dialog");
    assertNotContains(backgroundUnauthorized, "getLegacyLoginDialogCredentials",
        "background Entra unauthorized response must not convert credentials for the legacy dialog");

    String foreground = methodBody(source,
        "private <T> T executeRequestInForeground(Object projectOrComponent, TfsRequestManager.Request<T> request");
    assertOrderedContains(foreground,
        "foreground unauthorized retry should not open the legacy dialog after stored credentials become Entra",
        "Ref<Credentials> credentials = new Ref(overrideCredentials != null ? overrideCredentials : (this.myServerUri != null ? TFSConfigurationManager.getInstance().getCredentials(this.myServerUri) : null));",
        "if (errorMessage != null && overrideCredentials == null && isEntraCredentials((Credentials)credentials.get()))",
        "throw retryError != null ? retryError : new AuthCancelledException(this.myServerUri);",
        "TfsLoginDialog d;");
    assertOrderedContains(foreground,
        "foreground dialog retry should close instead of continuing legacy prompts after stored credentials become Entra",
        "if (error instanceof UnauthorizedException || this.myServerUri == null || reportErrorsInDialog)",
        "if (error instanceof UnauthorizedException && this.myServerUri != null &&",
        "isEntraCredentials(TFSConfigurationManager.getInstance().getCredentials(this.myServerUri)))",
        "fatalError.set(error);",
        "return true;",
        "dialog.setMessage(getMessage(error, dialog.getCredentials().getType()));");
    String foregroundDirectUnauthorized = slice(foreground,
        "if (error instanceof UnauthorizedException && credentials != null",
        "storeRequestCredentials(this.myServerUri, expectedStoredCredentials, session.getCredentials());");
    assertOrderedContains(foregroundDirectUnauthorized,
        "foreground Entra unauthorized responses should not recurse into the legacy login dialog",
        "error instanceof UnauthorizedException && credentials != null && !isEntraCredentials(credentials)",
        "Credentials storedCredentials = overrideCredentials != null ? null : TFSConfigurationManager.getInstance().getCredentials(this.myServerUri);",
        "if (isEntraCredentials(storedCredentials))",
        "throw error;",
        "return this.executeRequestInForeground(projectOrComponent, request, getMessage(error, credentials.getType()), error, reportErrorsInDialog, overrideCredentials, force);");
    assertNotContains(foregroundDirectUnauthorized, "TfsLoginDialog",
        "foreground direct unauthorized Entra response must not construct the legacy login dialog");
    assertNotContains(foregroundDirectUnauthorized, "getLegacyLoginDialogCredentials",
        "foreground direct unauthorized Entra response must not convert credentials for the legacy dialog");

    String storeRequestCredentials = methodBody(source, "private static void storeRequestCredentials(URI serverUri");
    assertOrderedContains(storeRequestCredentials,
        "legacy request persistence must not downgrade stored Entra credentials",
        "if (serverUri == null || credentials == null)",
        "if (isEntraCredentials(expectedStoredCredentials) && !isEntraCredentials(credentials))",
        "return;",
        "storeCredentialsIfCurrent(serverUri, expectedStoredCredentials, credentials)");
    assertNotContains(storeRequestCredentials, "getLegacyLoginDialogCredentials",
        "guarded credential persistence must not convert Entra credentials to legacy dialog credentials");
  }

  private static String source(String path) throws IOException {
    return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
  }

  private static String methodBody(String source, String signaturePrefix) {
    int signature = source.indexOf(signaturePrefix);
    if (signature < 0) {
      throw new AssertionError("missing method signature: " + signaturePrefix);
    }
    int openBrace = source.indexOf('{', signature);
    if (openBrace < 0) {
      throw new AssertionError("missing method body for: " + signaturePrefix);
    }
    int depth = 0;
    for (int i = openBrace; i < source.length(); i++) {
      char c = source.charAt(i);
      if (c == '{') {
        depth++;
      } else if (c == '}') {
        depth--;
        if (depth == 0) {
          return source.substring(openBrace + 1, i);
        }
      }
    }
    throw new AssertionError("unterminated method body for: " + signaturePrefix);
  }

  private static String slice(String source, String start, String end) {
    int startIndex = source.indexOf(start);
    if (startIndex < 0) {
      throw new AssertionError("missing slice start: " + start);
    }
    int endIndex = source.indexOf(end, startIndex);
    if (endIndex < 0) {
      throw new AssertionError("missing slice end after " + start + ": " + end);
    }
    return source.substring(startIndex, endIndex + end.length());
  }

  private static void assertContains(String text, String expected, String label) {
    if (!text.contains(expected)) {
      throw new AssertionError(label + " missing expected text: " + expected);
    }
  }

  private static void assertNotContains(String text, String unexpected, String label) {
    if (text.contains(unexpected)) {
      throw new AssertionError(label + " contains unexpected text: " + unexpected);
    }
  }

  private static void assertBefore(int first, int second, String label) {
    if (first < 0 || second < 0 || first >= second) {
      throw new AssertionError(label + ": expected first index < second index but was " + first + " and " + second);
    }
  }

  private static void assertOrderedContains(String text, String label, String... expectedParts) {
    int from = 0;
    for (String expectedPart : expectedParts) {
      int index = text.indexOf(expectedPart, from);
      if (index < 0) {
        throw new AssertionError(label + " missing expected ordered text after index " + from + ": " + expectedPart);
      }
      from = index + expectedPart.length();
    }
  }

  private static void assertSame(Object expected, Object actual, String label) {
    if (expected != actual) {
      throw new AssertionError(label + ": expected same instance");
    }
  }
}
