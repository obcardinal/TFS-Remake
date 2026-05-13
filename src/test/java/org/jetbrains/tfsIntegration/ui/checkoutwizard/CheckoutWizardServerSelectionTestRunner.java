package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jetbrains.tfsIntegration.core.TFSCheckoutProvider;
import org.jetbrains.tfsIntegration.core.configuration.Credentials;
import org.jetbrains.tfsIntegration.core.configuration.ServerConfiguration;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerConnectionTestResult;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerManagerRestService;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerUiModel;
import org.jetbrains.tfsIntegration.tfvc.Page;
import org.jetbrains.tfsIntegration.tfvc.PageRequest;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetRef;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcHttpException;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;

public final class CheckoutWizardServerSelectionTestRunner {
  private CheckoutWizardServerSelectionTestRunner() {
  }

  public static void main(String[] args) {
    assertServerSelectionUsesConfiguredServersWithoutSecrets();
    assertConnectionProbeResultMapping();
    assertUnsupportedBoundariesAreExplicit();
    assertSelectedCheckoutPathAvoidsLegacySdk();
    System.out.println("All TFS checkout wizard server selection tests passed");
  }

  private static void assertServerSelectionUsesConfiguredServersWithoutSecrets() {
    Map<String, ServerConfiguration> configurations = new LinkedHashMap<String, ServerConfiguration>();
    configurations.put(
        "https://url-user:URL_PASSWORD@dev.azure.example.invalid/org/",
        new ServerConfiguration(new Credentials("secret-user", "", "SECRET_PASSWORD", true, Credentials.Type.Alternate)));
    CheckoutServerSelectionForm form = new CheckoutServerSelectionForm(
        new TfsServerManagerRestService(configurations, ignored -> successfulClient()));
    TfsServerUiModel selected = form.getSelectedServer();
    if (selected == null) {
      throw new AssertionError("expected first configured server to be selected");
    }
    String display = selected.getPresentableUri()
        + " " + selected.getAuthStatus().getDisplayText()
        + " " + form.getMessageText();
    assertNotContains(display, "URL_PASSWORD", "checkout server selection display");
    assertNotContains(display, "SECRET_PASSWORD", "checkout server selection display");
    assertNotContains(display, "secret-user", "checkout server selection display");
    if (!form.getMessageText().contains(CheckoutRestUnsupportedMessages.WORKSPACE_SELECTION_UNAVAILABLE)) {
      throw new AssertionError("workspace unsupported message should be visible: " + form.getMessageText());
    }
    if (form.getMessageText().contains(CheckoutRestUnsupportedMessages.SERVER_PATH_BROWSING_UNAVAILABLE)) {
      throw new AssertionError("server path browsing should no longer be marked unavailable: " + form.getMessageText());
    }
    if (!form.getMessageText().contains("read-only REST step")) {
      throw new AssertionError("server path browser next-step message should be visible: " + form.getMessageText());
    }
  }

  private static void assertConnectionProbeResultMapping() {
    Map<String, ServerConfiguration> configurations = new LinkedHashMap<String, ServerConfiguration>();
    configurations.put("https://dev.azure.example.invalid/org/", new ServerConfiguration());

    CheckoutServerSelectionForm success = new CheckoutServerSelectionForm(
        new TfsServerManagerRestService(configurations, ignored -> successfulClient()));
    assertKind(success.testSelectedConnection(), TfsServerConnectionTestResult.Kind.SUCCESS, "success");

    CheckoutServerSelectionForm authFailure = new CheckoutServerSelectionForm(
        new TfsServerManagerRestService(configurations, ignored -> throwingClient(new TfvcHttpException(
            401,
            URI.create("https://user:URI_PASSWORD@dev.azure.example.invalid/org/?pat=SECRET_PAT"),
            "Authorization: Bearer SECRET_TOKEN password=SECRET_PASSWORD"))));
    TfsServerConnectionTestResult authResult = authFailure.testSelectedConnection();
    assertKind(authResult, TfsServerConnectionTestResult.Kind.AUTH_FAILED, "401");
    assertNotContains(authResult.getMessage(), "SECRET", "401 message");
    assertNotContains(authResult.getMessage(), "URI_PASSWORD", "401 message");

    CheckoutServerSelectionForm permissionFailure = new CheckoutServerSelectionForm(
        new TfsServerManagerRestService(configurations, ignored -> throwingClient(new TfvcHttpException(
            403,
            URI.create("https://dev.azure.example.invalid/org/"),
            "password=SECRET_PASSWORD"))));
    assertKind(permissionFailure.testSelectedConnection(), TfsServerConnectionTestResult.Kind.PERMISSION_DENIED, "403");

    CheckoutServerSelectionForm unsupported = new CheckoutServerSelectionForm(
        new TfsServerManagerRestService(configurations, ignored -> throwingClient(
            new TfvcUnsupportedOperationException("TFVC changesets REST endpoint is not supported by this server."))));
    assertKind(unsupported.testSelectedConnection(), TfsServerConnectionTestResult.Kind.UNSUPPORTED, "unsupported");
  }

  private static void assertUnsupportedBoundariesAreExplicit() {
    if (!CheckoutRestUnsupportedMessages.CHECKOUT_UNAVAILABLE.contains("Checkout/get latest")) {
      throw new AssertionError("checkout unsupported message should name checkout/get latest");
    }
    if (!CheckoutRestUnsupportedMessages.WORKSPACE_SELECTION_UNAVAILABLE.contains("Workspace selection")) {
      throw new AssertionError("workspace unsupported message should name workspace selection");
    }
    if (!CheckoutRestUnsupportedMessages.WORKSPACE_MAPPING_UNAVAILABLE.contains("Workspace mapping")) {
      throw new AssertionError("workspace mapping unsupported message should name workspace mapping");
    }
  }

  private static void assertSelectedCheckoutPathAvoidsLegacySdk() {
    assertSourceDoesNotContain(
        "src/main/java/org/jetbrains/tfsIntegration/ui/checkoutwizard/ChooseWorkspaceStep.java",
        "TfsServerConnectionHelper",
        "TFSTeamProjectCollection",
        "Workstation",
        "TfsBeansHolder",
        "TfsRequestManager",
        "WebServiceHelper",
        "com/microsoft/tfs/core",
        "ManageWorkspacesForm",
        "WorkspaceInfo");
    assertClassDoesNotContain(
        CheckoutServerSelectionForm.class,
        "TfsServerConnectionHelper",
        "TFSTeamProjectCollection",
        "Workstation",
        "TfsBeansHolder",
        "TfsRequestManager",
        "WebServiceHelper",
        "com/microsoft/tfs/core",
        "ManageWorkspacesForm",
        "WorkspaceInfo");
    assertSourceDoesNotContain(
        "src/main/java/org/jetbrains/tfsIntegration/core/TFSCheckoutProvider.java",
        "ApplyGetOperations",
        "Workstation",
        "WorkspaceInfo",
        "VersionControlServer",
        "TfsServerConnectionHelper",
        "TFSTeamProjectCollection",
        "tf.exe");
  }

  private static TfvcClient successfulClient() {
    return throwingClient(null);
  }

  private static TfvcClient throwingClient(final Exception failure) {
    return (TfvcClient)Proxy.newProxyInstance(
        TfvcClient.class.getClassLoader(),
        new Class<?>[]{TfvcClient.class},
        (proxy, method, args) -> {
          if ("close".equals(method.getName())) {
            return null;
          }
          if (!"listChangesets".equals(method.getName())) {
            throw new AssertionError("checkout server selection should only use listChangesets, not " + method.getName());
          }
          if (args[0] != null) {
            throw new AssertionError("checkout server selection should not send a changeset query");
          }
          PageRequest page = (PageRequest)args[1];
          if (page.getTop() != 1 || page.getSkip() != 0) {
            throw new AssertionError("checkout server selection should request exactly one changeset");
          }
          if (failure != null) {
            throw failure;
          }
          return new Page<TfvcChangesetRef>(Collections.<TfvcChangesetRef>emptyList(), page, false);
        });
  }

  private static void assertKind(TfsServerConnectionTestResult result,
                                 TfsServerConnectionTestResult.Kind expected,
                                 String label) {
    if (result.getKind() != expected) {
      throw new AssertionError(label + " result mismatch. expected=" + expected
          + " actual=" + result.getKind() + " message=" + result.getMessage());
    }
  }

  private static void assertNotContains(String value, String forbidden, String label) {
    if (value != null && value.contains(forbidden)) {
      throw new AssertionError(label + " leaked forbidden value " + forbidden + ": " + value);
    }
  }

  private static void assertClassDoesNotContain(Class<?> type, String... forbidden) {
    String text = classBytes(type);
    for (String token : forbidden) {
      if (text.contains(token)) {
        throw new AssertionError(type.getName() + " contains forbidden token: " + token);
      }
    }
  }

  private static void assertSourceDoesNotContain(String path, String... forbidden) {
    String text;
    try {
      text = new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new AssertionError("failed to read source file " + path, e);
    }
    for (String token : forbidden) {
      if (text.contains(token)) {
        throw new AssertionError(path + " contains forbidden token: " + token);
      }
    }
  }

  private static String classBytes(Class<?> type) {
    String resource = "/" + type.getName().replace('.', '/') + ".class";
    InputStream in = type.getResourceAsStream(resource);
    if (in == null) {
      throw new AssertionError("missing class resource: " + resource);
    }
    try {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      byte[] buffer = new byte[4096];
      int read;
      while ((read = in.read(buffer)) != -1) {
        out.write(buffer, 0, read);
      }
      return new String(out.toByteArray(), StandardCharsets.ISO_8859_1);
    } catch (IOException e) {
      throw new AssertionError("failed to read class resource " + resource, e);
    } finally {
      try {
        in.close();
      } catch (IOException ignored) {
      }
    }
  }
}
