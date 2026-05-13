package org.jetbrains.tfsIntegration.ui;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.tfsIntegration.core.RestTfvcWorkspaceMapping;
import org.jetbrains.tfsIntegration.core.configuration.Credentials;
import org.jetbrains.tfsIntegration.core.configuration.ServerConfiguration;
import org.jetbrains.tfsIntegration.core.tfs.modern.EntraOAuthCredentials;
import org.jetbrains.tfsIntegration.core.tfs.modern.EntraOAuthTokenSet;
import org.jetbrains.tfsIntegration.core.tfs.modern.PluginRestClientSettings;
import org.jetbrains.tfsIntegration.core.tfs.modern.RestTfsServerConfiguration;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerConnectionTestResult;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerManagerRestService;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerUiModel;
import org.jetbrains.tfsIntegration.tfvc.TfvcAuthMode;
import org.jetbrains.tfsIntegration.tfvc.Page;
import org.jetbrains.tfsIntegration.tfvc.PageRequest;
import org.jetbrains.tfsIntegration.tfvc.TfvcBranch;
import org.jetbrains.tfsIntegration.tfvc.TfvcCapabilities;
import org.jetbrains.tfsIntegration.tfvc.TfvcChange;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangeset;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetCreateRequest;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetQuery;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetRef;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;
import org.jetbrains.tfsIntegration.tfvc.TfvcHttpException;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;
import org.jetbrains.tfsIntegration.tfvc.TfvcLabel;
import org.jetbrains.tfsIntegration.tfvc.TfvcShelveset;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;
import org.jetbrains.tfsIntegration.tfvc.TfvcVersionDescriptor;
import org.jetbrains.tfsIntegration.tfvc.TfvcWorkItem;

public final class ManageWorkspacesUiTestRunner {
  private ManageWorkspacesUiTestRunner() {
  }

  public static void main(String[] args) {
    assertRedacted(
        "Authorization: Bearer SECRET_TOKEN",
        "Authorization: <redacted>",
        "authorization header");
    assertRedacted(
        "https://dev.azure.example.invalid/org password=SECRET",
        "https://<redacted> password=<redacted>",
        "url and password");

    String diagnostic =
        TfsWorkspaceManagerUi.diagnostic(new NoClassDefFoundError("example/SecretClass"));
    if (!diagnostic.contains("java.lang.NoClassDefFoundError")) {
      throw new AssertionError("diagnostic should include error class: " + diagnostic);
    }
    if (diagnostic.contains("SECRET_TOKEN")) {
      throw new AssertionError("diagnostic leaked token placeholder");
    }

    RuntimeException withSecretCause = new RuntimeException(
        "Authorization: Bearer SECRET_TOKEN",
        new IllegalStateException("password=SECRET_PASSWORD"));
    String nestedDiagnostic = TfsWorkspaceManagerUi.diagnostic(withSecretCause);
    if (nestedDiagnostic.contains("SECRET_TOKEN") || nestedDiagnostic.contains("SECRET_PASSWORD")) {
      throw new AssertionError("nested diagnostic leaked a secret placeholder: " + nestedDiagnostic);
    }
    if (!nestedDiagnostic.contains("Authorization: <redacted>")
        || !nestedDiagnostic.contains("password=<redacted>")) {
      throw new AssertionError("nested diagnostic should include redacted failure detail: " + nestedDiagnostic);
    }

    assertRestManagerModelsConfiguredServersWithoutSecrets();
    assertSystemPatReportsRestCapableInUiModel();
    assertStoredAlternateCredentialsReportRestCapableInAutoMode();
    assertExpiredEntraCredentialsDoNotReportRestCapableSso();
    assertServerConfigurationValidation();
    assertEntraClientIdValidation();
    assertEntraClientIdValidationIsAppliedByDialogPaths();
    assertExpiredNonRefreshableEntraCannotBeSaved();
    assertDeviceCodePromptGuard();
    assertEntraStoreCredentialsUiSourceGuard();
    assertProjectConfigurableResetCredentialWording();
    assertServerConfigurationServicePersistsRows();
    assertServerConfigurationServiceReplacesRowsAtomically();
    assertRestServerEditUsesAtomicReplaceBeforeMappingRetarget();
    assertServerButtonsAreAvailableOnEmptyManager();
    assertRestConnectionProbeMapsResults();
    assertRestConnectionProbeHandlesRuntimeFailures();
    assertRestConnectionProbeTreatsInterruptAsCancellation();
    assertEntraDialogProbesOrganizationBeforeAcceptingCredentials();
    assertWorkspaceMappingActionsAreAvailableWithoutServerMutation();
    assertCredentialsDoNotPersistPasswordXml();
    assertRemovedServerDoesNotTriggerLegacyLoginSourceGuards();
    assertLegacyDialogDirtyMarkUsesGuardedHelper();
    assertRestManagerClassesAvoidLegacySdk();

    System.out.println("All TFS workspace manager UI tests passed");
  }

  private static void assertRedacted(String input, String expected, String label) {
    String actual = TfsWorkspaceManagerUi.redact(input);
    if (!expected.equals(actual)) {
      throw new AssertionError(label + " redaction mismatch. expected=" + expected + " actual=" + actual);
    }
  }

  private static void assertRestManagerModelsConfiguredServersWithoutSecrets() {
    ServerConfiguration configuration = new ServerConfiguration(
        new Credentials("secret-user", "", "SECRET_PASSWORD", true, Credentials.Type.Alternate));
    configuration.setProxyUri("https://proxy-user:PROXY_PASSWORD@proxy.example.invalid/");
    Map<String, ServerConfiguration> configurations = new LinkedHashMap<String, ServerConfiguration>();
    configurations.put("https://url-user:URL_PASSWORD@dev.azure.example.invalid/org/", configuration);

    TfsServerManagerRestService service = new TfsServerManagerRestService(
        configurations,
        serverUri -> new SuccessfulProbeClient());
    List<TfsServerUiModel> servers = service.listConfiguredServers();
    if (servers.size() != 1) {
      throw new AssertionError("expected one configured server model, got " + servers.size());
    }
    TfsServerUiModel model = servers.get(0);
    String display = model.getPresentableUri()
        + " " + model.getAuthStatus().getDisplayText()
        + " " + model.getProxyStatusText()
        + " " + model.getWorkspaceStatus();
    assertNotContains(display, "SECRET_PASSWORD", "server model");
    assertNotContains(display, "URL_PASSWORD", "server model");
    assertNotContains(display, "PROXY_PASSWORD", "server model");
    assertNotContains(display, "secret-user", "server model");
    assertNotContains(display, "proxy-user", "server model");
    if (!model.getAuthStatus().isStoredCredentialsPresent() || !model.getAuthStatus().isPasswordPresent()) {
      throw new AssertionError("stored credential flags should be present without exposing values");
    }
    if (!TfsServerManagerRestService.WORKSPACE_UNSUPPORTED_MESSAGE.equals(model.getWorkspaceStatus())) {
      throw new AssertionError("workspace status should be explicit unsupported text");
    }
  }

  private static void assertSystemPatReportsRestCapableInUiModel() {
    String previousPat = System.getProperty(PluginRestClientSettings.PROP_PAT);
    try {
      System.setProperty(PluginRestClientSettings.PROP_PAT, "PAT_STATUS_TEST_VALUE");
      Map<String, ServerConfiguration> configurations = new LinkedHashMap<String, ServerConfiguration>();
      configurations.put("https://dev.azure.example.invalid/org/", new ServerConfiguration());

      TfsServerManagerRestService service = new TfsServerManagerRestService(
          configurations,
          serverUri -> null);
      TfsServerUiModel model = service.listConfiguredServers().get(0);
      if (model.getAuthStatus().getRestMode() != TfvcAuthMode.PAT || !model.getAuthStatus().isRestCapable()) {
        throw new AssertionError("PAT configured through REST settings should show as REST-capable in the UI model");
      }
      if (!"PAT".equals(model.getAuthStatus().getDisplayText())) {
        throw new AssertionError("PAT UI status text mismatch: " + model.getAuthStatus().getDisplayText());
      }
      if (model.getAuthStatus().isStoredCredentialsPresent() || model.getAuthStatus().isPasswordPresent()) {
        throw new AssertionError("system PAT UI status must not pretend a server row has stored credentials");
      }
    } finally {
      if (previousPat == null) {
        System.clearProperty(PluginRestClientSettings.PROP_PAT);
      } else {
        System.setProperty(PluginRestClientSettings.PROP_PAT, previousPat);
      }
    }
  }

  private static void assertStoredAlternateCredentialsReportRestCapableInAutoMode() {
    String previousEnabled = System.getProperty(PluginRestClientSettings.PROP_ENABLED);
    try {
      System.setProperty(PluginRestClientSettings.PROP_ENABLED, "auto");
      ServerConfiguration configuration = new ServerConfiguration(
          new Credentials("user", "", "SECRET_PAT", true, Credentials.Type.Alternate));
      Map<String, ServerConfiguration> configurations = new LinkedHashMap<String, ServerConfiguration>();
      configurations.put("https://dev.azure.example.invalid/org/", configuration);

      TfsServerManagerRestService service = new TfsServerManagerRestService(
          configurations,
          serverUri -> null);
      TfsServerUiModel model = service.listConfiguredServers().get(0);
      if (model.getAuthStatus().getRestMode() != TfvcAuthMode.BASIC || !model.getAuthStatus().isRestCapable()) {
        throw new AssertionError("stored Alternate/PAT credentials should be REST-capable in auto mode");
      }
    } finally {
      if (previousEnabled == null) {
        System.clearProperty(PluginRestClientSettings.PROP_ENABLED);
      } else {
        System.setProperty(PluginRestClientSettings.PROP_ENABLED, previousEnabled);
      }
    }
  }

  private static void assertExpiredEntraCredentialsDoNotReportRestCapableSso() {
    ServerConfiguration configuration = new ServerConfiguration();
    configuration.setCredentials(EntraOAuthCredentials.create(new EntraOAuthTokenSet(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "CLIENT_ID_TEST_VALUE",
        EntraOAuthTokenSet.DEFAULT_SCOPE,
        "ACCESS_TOKEN_EXPIRED_TEST_VALUE",
        null,
        Instant.now().minusSeconds(60).getEpochSecond(),
        "expired@example.invalid")));
    Map<String, ServerConfiguration> configurations = new LinkedHashMap<String, ServerConfiguration>();
    configurations.put("https://dev.azure.example.invalid/org/", configuration);

    TfsServerManagerRestService service = new TfsServerManagerRestService(
        configurations,
        serverUri -> null);
    TfsServerUiModel model = service.listConfiguredServers().get(0);
    if (model.getAuthStatus().getRestMode() != TfvcAuthMode.NONE || model.getAuthStatus().isRestCapable()) {
      throw new AssertionError("expired non-refreshable Entra credentials should require sign-in again");
    }
  }

  private static void assertServerConfigurationValidation() {
    assertInvalidServerConfiguration("", true, "user", true, "password", null, "empty server URI");
    assertInvalidServerConfiguration("ftp://dev.azure.example.invalid/org", true, "user", true, "password", null, "unsupported scheme");
    assertInvalidServerConfiguration("https://user:secret@dev.azure.example.invalid/org", true, "user", true, "password", null, "server URI user info");
    assertInvalidServerConfiguration("https://dev.azure.example.invalid/org?pat=SECRET", true, "user", true, "password", null, "server URI query");
    assertInvalidServerConfiguration("https://dev.azure.example.invalid/org#access_token=SECRET", true, "user", true, "password", null, "server URI fragment");
    assertInvalidServerConfiguration("https://dev.azure.com", false, "", false, "", null, "missing Azure DevOps organization");
    assertInvalidServerConfiguration("https://dev.azure.com/org/project", false, "", false, "", null, "project-scoped Azure DevOps root");
    assertInvalidServerConfiguration("https://dev.azure.com/org%2Fproject", false, "", false, "", null, "encoded project-scoped Azure DevOps root");
    assertInvalidServerConfiguration("https://dev.azure.com/%5Fapis", false, "", false, "", null, "encoded Azure DevOps API root");
    assertInvalidServerConfiguration("https://org.visualstudio.com/project", false, "", false, "", null, "project-scoped visualstudio root");
    assertInvalidServerConfiguration("https://dev.azure.example.invalid/org", true, "", true, "password", null, "missing username");
    assertInvalidServerConfiguration("https://dev.azure.example.invalid/org", true, "user", true, "", null, "missing password");
    assertInvalidServerConfiguration("http://dev.azure.example.invalid/org", true, "user", true, "password", null, "HTTP server URI with stored PAT");
    assertInvalidServerConfiguration("https://dev.azure.example.invalid/org", true, "user", true, "password", "https://user:secret@proxy.example.invalid", "proxy user info");
    RestTfsServerConfigurationValidationResult result = RestTfsServerConfigurationValidator.validate(
        "https://dev.azure.example.invalid/org",
        true,
        "user",
        true,
        "password",
        "https://proxy.example.invalid");
    if (!result.isValid()) {
      throw new AssertionError("valid server configuration rejected: " + result.getMessage());
    }
    if (!"https://dev.azure.example.invalid/org/".equals(
        RestTfsServerConfigurationValidator.normalizeServerUri("https://dev.azure.example.invalid/org").toString())) {
      throw new AssertionError("server URI should be normalized with trailing slash");
    }
    RestTfsServerConfigurationValidationResult azureResult = RestTfsServerConfigurationValidator.validate(
        "https://dev.azure.com/org",
        false,
        "",
        false,
        "",
        null);
    if (!azureResult.isValid()) {
      throw new AssertionError("valid Azure DevOps Services root rejected: " + azureResult.getMessage());
    }
  }

  private static void assertExpiredNonRefreshableEntraCannotBeSaved() {
    Instant now = Instant.now();
    EntraOAuthTokenSet expiredWithoutRefresh = new EntraOAuthTokenSet(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "CLIENT_ID_TEST_VALUE",
        EntraOAuthTokenSet.DEFAULT_SCOPE,
        "ACCESS_TOKEN_EXPIRED_TEST_VALUE",
        null,
        now.minusSeconds(60).getEpochSecond(),
        "expired@example.invalid");
    RestTfsServerConfigurationValidationResult expiredResult =
        RestTfsServerConfigurationDialog.validateEntraTokenCanBeSaved(expiredWithoutRefresh, now);
    if (expiredResult.isValid()) {
      throw new AssertionError("expired non-refreshable Entra credentials should not be saveable");
    }

    EntraOAuthTokenSet expiredWithRefresh = new EntraOAuthTokenSet(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "CLIENT_ID_TEST_VALUE",
        EntraOAuthTokenSet.DEFAULT_SCOPE,
        "ACCESS_TOKEN_EXPIRED_TEST_VALUE",
        "REFRESH_TOKEN_TEST_VALUE",
        now.minusSeconds(60).getEpochSecond(),
        "refreshable@example.invalid");
    if (!RestTfsServerConfigurationDialog.validateEntraTokenCanBeSaved(expiredWithRefresh, now).isValid()) {
      throw new AssertionError("expired refreshable Entra credentials should be saveable");
    }
  }

  private static void assertEntraClientIdValidation() {
    String uppercaseClientId = "11111111-2222-3333-ABCD-555555555555";
    RestTfsServerConfigurationValidationResult valid =
        RestTfsServerConfigurationValidator.validateEntraClientId(uppercaseClientId);
    if (!valid.isValid()) {
      throw new AssertionError("valid Entra client GUID rejected: " + valid.getMessage());
    }
    String normalized = RestTfsServerConfigurationValidator.normalizeEntraClientId(uppercaseClientId);
    if (!"11111111-2222-3333-abcd-555555555555".equals(normalized)) {
      throw new AssertionError("Entra client ID should be normalized to lowercase GUID: " + normalized);
    }
    assertInvalidEntraClientId("", "empty client ID");
    assertInvalidEntraClientId("CLIENT_ID_TEST_VALUE", "placeholder client ID");
    assertInvalidEntraClientId("11111111-2222-3333-abcd-555555555555/oauth2/token", "path-injected client ID");
    assertInvalidEntraClientId("11111111-2222-3333-abcd-55555555555z", "non-hex client ID");
  }

  private static void assertInvalidEntraClientId(String clientId, String label) {
    RestTfsServerConfigurationValidationResult result =
        RestTfsServerConfigurationValidator.validateEntraClientId(clientId);
    if (result.isValid()) {
      throw new AssertionError("invalid Entra client ID accepted: " + label);
    }
    if (RestTfsServerConfigurationValidator.normalizeEntraClientId(clientId) != null) {
      throw new AssertionError("invalid Entra client ID normalized: " + label);
    }
  }

  private static void assertEntraClientIdValidationIsAppliedByDialogPaths() {
    String dialogSource = source("src/main/java/org/jetbrains/tfsIntegration/ui/RestTfsServerConfigurationDialog.java");
    assertContains(dialogSource, "return validateEntraSaveInput(", "dialog save path Entra preflight");
    assertContains(dialogSource, "SignInInput signInInput = validateEntraSignInInput(",
        "dialog sign-in path Entra preflight");
    assertContains(dialogSource, "RestTfsServerConfigurationValidator.validateEntraClientId(clientIdText)",
        "dialog Entra client ID validation");
    assertContains(dialogSource, "RestTfsServerConfigurationValidator.normalizeEntraClientId(clientIdText)",
        "dialog Entra client ID normalization");

    URI serverUri = URI.create("https://dev.azure.com/org/");
    String uppercaseClientId = "11111111-2222-3333-ABCD-555555555555";
    String normalizedClientId = "11111111-2222-3333-abcd-555555555555";
    Credentials credentials = EntraOAuthCredentials.create(new EntraOAuthTokenSet(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        normalizedClientId,
        EntraOAuthTokenSet.DEFAULT_SCOPE,
        "ACCESS_TOKEN_TEST_VALUE",
        "REFRESH_TOKEN_TEST_VALUE",
        Instant.now().plusSeconds(600).getEpochSecond(),
        "dialog-save@example.invalid"));

    RestTfsServerConfigurationValidationResult saveResult =
        RestTfsServerConfigurationDialog.validateEntraSaveInput(
            serverUri,
            EntraOAuthTokenSet.DEFAULT_TENANT,
            uppercaseClientId,
            credentials,
            Instant.now());
    if (!saveResult.isValid()) {
      throw new AssertionError("dialog save path should normalize uppercase Entra client ID before token match: "
          + saveResult.getMessage());
    }

    RestTfsServerConfigurationValidationResult invalidSaveResult =
        RestTfsServerConfigurationDialog.validateEntraSaveInput(
            serverUri,
            EntraOAuthTokenSet.DEFAULT_TENANT,
            normalizedClientId + "/oauth2/token",
            credentials,
            Instant.now());
    if (invalidSaveResult.isValid()) {
      throw new AssertionError("dialog save path accepted path-injected Entra client ID");
    }
    if (!invalidSaveResult.getMessage().contains("application/client GUID")) {
      throw new AssertionError("dialog save path did not surface Entra client ID validator message: "
          + invalidSaveResult.getMessage());
    }

    RestTfsServerConfigurationDialog.SignInInput signInInput =
        RestTfsServerConfigurationDialog.validateEntraSignInInput(
            serverUri,
            uppercaseClientId);
    if (!signInInput.isValid()) {
      throw new AssertionError("dialog sign-in path should accept uppercase Entra client GUID: "
          + signInInput.getMessage());
    }
    if (!normalizedClientId.equals(signInInput.getClientId())) {
      throw new AssertionError("dialog sign-in path should normalize Entra client ID before OAuth request: "
          + signInInput.getClientId());
    }

    RestTfsServerConfigurationDialog.SignInInput invalidSignInInput =
        RestTfsServerConfigurationDialog.validateEntraSignInInput(
            serverUri,
            "CLIENT_ID_TEST_VALUE");
    if (invalidSignInInput.isValid()) {
      throw new AssertionError("dialog sign-in path accepted placeholder Entra client ID");
    }
    if (!invalidSignInInput.getMessage().contains("application/client GUID")) {
      throw new AssertionError("dialog sign-in path did not surface Entra client ID validator message: "
          + invalidSignInInput.getMessage());
    }
  }

  private static void assertDeviceCodePromptGuard() {
    if (!RestTfsServerConfigurationDialog.shouldApplyDeviceCodePrompt(true, null, null)) {
      throw new AssertionError("active Entra device-code prompt should be allowed before completion");
    }
    if (RestTfsServerConfigurationDialog.shouldApplyDeviceCodePrompt(false, null, null)) {
      throw new AssertionError("inactive Entra device-code prompt must not overwrite final status");
    }
    EntraOAuthTokenSet tokenSet = new EntraOAuthTokenSet(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "11111111-2222-3333-abcd-555555555555",
        EntraOAuthTokenSet.DEFAULT_SCOPE,
        "ACCESS_TOKEN_TEST_VALUE",
        "REFRESH_TOKEN_TEST_VALUE",
        Instant.now().plusSeconds(600).getEpochSecond(),
        "prompt@example.invalid");
    if (RestTfsServerConfigurationDialog.shouldApplyDeviceCodePrompt(true, tokenSet, null)) {
      throw new AssertionError("Entra device-code prompt must not overwrite successful sign-in status");
    }
    if (RestTfsServerConfigurationDialog.shouldApplyDeviceCodePrompt(
        true,
        null,
        new RuntimeException("Microsoft Entra failed"))) {
      throw new AssertionError("Entra device-code prompt must not overwrite failure status");
    }
  }

  private static void assertEntraStoreCredentialsUiSourceGuard() {
    String source = source("src/main/java/org/jetbrains/tfsIntegration/ui/RestTfsServerConfigurationDialog.java");
    assertContains(source, "new JCheckBox(\"Store PAT in PasswordSafe\")", "Basic-only store checkbox wording");
    assertContains(source, "storeCredentialsCheckBox.setVisible(basic)", "store checkbox hidden outside Basic auth");
    assertContains(source, "storeCredentialsCheckBox.setSelected(basic && basicStoreCredentialsSelected)",
        "store checkbox selected only for Basic auth");
    assertContains(source, "basicStoreCredentialsSelected = storeCredentialsCheckBox.isSelected()",
        "Basic store checkbox state preservation");
    assertNotContains(source, "new JCheckBox(\"Store credentials\")", "old generic store checkbox wording");
  }

  private static void assertProjectConfigurableResetCredentialWording() {
    String source = source("src/main/java/org/jetbrains/tfsIntegration/ui/ProjectConfigurableForm.java");
    assertContains(source, "Reset Stored Credentials", "reset credentials title");
    assertContains(source, "Reset stored credentials", "reset credentials button");
    assertContains(source, "passwords, PATs, and Microsoft Entra tokens", "reset credentials confirmation");
    assertContains(source, "Stored credentials reset successfully.", "reset credentials success");
    assertContains(source, "Cannot reset stored credentials.", "reset credentials fallback error");
    assertNotContains(source, "Reset Stored Passwords", "old reset password title");
    assertNotContains(source, "Reset stored passwords", "old reset password button");
  }

  private static void assertServerConfigurationServicePersistsRows() {
    TfsServerManagerRestService service = new TfsServerManagerRestService(
        Collections.<String, ServerConfiguration>emptyMap(),
        ignored -> null);
    URI serverUri = URI.create("https://dev.azure.example.invalid/org/");
    service.saveServer(new RestTfsServerConfiguration(
        serverUri,
        new Credentials("user", "", "SECRET_PASSWORD", true, Credentials.Type.Alternate),
        "https://proxy.example.invalid"));

    List<TfsServerUiModel> servers = service.listConfiguredServers();
    if (servers.size() != 1) {
      throw new AssertionError("expected saved server row, got " + servers.size());
    }
    TfsServerUiModel row = servers.get(0);
    if (!serverUri.equals(row.getServerUri())) {
      throw new AssertionError("saved server URI mismatch: " + row.getServerUri());
    }
    if (!row.getAuthStatus().isStoredCredentialsPresent() || !row.getAuthStatus().isPasswordPresent()) {
      throw new AssertionError("saved server should report stored credentials without exposing them");
    }
    if (!"Configured".equals(row.getProxyStatusText())) {
      throw new AssertionError("saved proxy status mismatch: " + row.getProxyStatusText());
    }
    RestTfsServerConfiguration loaded = service.getServerConfiguration(serverUri);
    if (loaded == null || loaded.getCredentials() == null) {
      throw new AssertionError("saved server configuration should be loadable");
    }
    assertNotContains(row.getPresentableUri(), "SECRET_PASSWORD", "server row URI");
    service.removeServer(serverUri);
    if (!service.listConfiguredServers().isEmpty()) {
      throw new AssertionError("server row should be removed from source-owned configuration");
    }
  }

  private static void assertServerConfigurationServiceReplacesRowsAtomically() {
    TfsServerManagerRestService service = new TfsServerManagerRestService(
        Collections.<String, ServerConfiguration>emptyMap(),
        ignored -> null);
    URI oldUri = URI.create("https://dev.azure.example.invalid/old/");
    URI newUri = URI.create("https://dev.azure.example.invalid/new/");
    service.saveServer(new RestTfsServerConfiguration(
        oldUri,
        new Credentials("old-user", "", "old-password", true, Credentials.Type.Alternate),
        null));
    service.replaceServer(oldUri, new RestTfsServerConfiguration(
        newUri,
        new Credentials("new-user", "", "new-password", true, Credentials.Type.Alternate),
        "https://proxy.example.invalid"));

    List<TfsServerUiModel> servers = service.listConfiguredServers();
    if (servers.size() != 1 || !newUri.equals(servers.get(0).getServerUri())) {
      throw new AssertionError("replaceServer should leave exactly the new URI configured: " + servers.size());
    }
    RestTfsServerConfiguration loaded = service.getServerConfiguration(newUri);
    if (loaded == null || loaded.getCredentials() == null || !"new-user".equals(loaded.getCredentials().getUserName())) {
      throw new AssertionError("replaceServer should persist the replacement credentials");
    }
  }

  private static void assertRestServerEditUsesAtomicReplaceBeforeMappingRetarget() {
    String source = source("src/main/java/org/jetbrains/tfsIntegration/ui/RestTfsServerManagerForm.java");
    String service = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/modern/TfsServerManagerRestService.java");
    String manager = source("src/main/java/org/jetbrains/tfsIntegration/core/configuration/TFSConfigurationManager.java");
    int editStart = source.indexOf("private void editServer()");
    int removeStart = source.indexOf("private void removeServer()", editStart);
    if (editStart < 0 || removeStart < 0) {
      throw new AssertionError("RestTfsServerManagerForm editServer/removeServer source markers missing");
    }
    String editSource = source.substring(editStart, removeStart);
    assertContains(editSource,
        "service.replaceServer(selected.getServerUri(), configuration);",
        "edit server atomic replace operation");
    assertNotContains(editSource,
        "service.removeServer(selected.getServerUri());",
        "edit server must not split URI replacement into save/remove");
    assertSourceOrder(
        editSource,
        "service.replaceServer(selected.getServerUri(), configuration);",
        "retargetMappings(selected.getServerUri(), configuration.getServerUri());",
        "edit server must not retarget mappings until server replacement succeeds");
    assertContains(service, "void replace(URI oldServerUri, URI newServerUri, ServerConfiguration configuration)",
        "REST server manager service should expose atomic replace through config source");
    assertContains(manager, "public synchronized void replaceConfiguration",
        "TFSConfigurationManager should centralize URI replacement");
  }

  private static void assertServerButtonsAreAvailableOnEmptyManager() {
    RestTfsServerManagerForm form = new RestTfsServerManagerForm(
        null,
        new TfsServerManagerRestService(Collections.<String, ServerConfiguration>emptyMap(), ignored -> null),
        Collections.<RestTfvcWorkspaceMapping>emptyList());
    if (form.serverRowCountForTests() != 0) {
      throw new AssertionError("empty manager should have no configured server rows");
    }
    if (!form.isAddServerEnabledForTests()) {
      throw new AssertionError("empty manager must allow adding the first TFS server");
    }
    if (form.isEditServerEnabledForTests()
        || form.isRemoveServerEnabledForTests()
        || form.isCreateWorkspaceEnabledForTests()
        || form.isEditWorkspaceEnabledForTests()
        || form.isDeleteWorkspaceEnabledForTests()) {
      throw new AssertionError("empty manager should not enable selected-row actions");
    }
  }

  private static void assertRestConnectionProbeMapsResults() {
    URI serverUri = URI.create("https://dev.azure.example.invalid/org/");
    TfsServerManagerRestService success = new TfsServerManagerRestService(
        Collections.<String, ServerConfiguration>emptyMap(),
        ignored -> new SuccessfulProbeClient());
    assertKind(success.testConnection(serverUri), TfsServerConnectionTestResult.Kind.SUCCESS, "success probe");

    TfsServerManagerRestService authFailed = new TfsServerManagerRestService(
        Collections.<String, ServerConfiguration>emptyMap(),
        ignored -> new ThrowingProbeClient(new TfvcHttpException(
            401,
            URI.create("https://user:URI_PASSWORD@dev.azure.example.invalid/org/?pat=SECRET_PAT"),
            "Authorization: Bearer SECRET_TOKEN password=SECRET_PASSWORD")));
    TfsServerConnectionTestResult authResult = authFailed.testConnection(serverUri);
    assertKind(authResult, TfsServerConnectionTestResult.Kind.AUTH_FAILED, "401 probe");
    assertNotContains(authResult.getMessage(), "SECRET", "401 probe message");
    assertNotContains(authResult.getMessage(), "URI_PASSWORD", "401 probe message");

    TfsServerManagerRestService permissionDenied = new TfsServerManagerRestService(
        Collections.<String, ServerConfiguration>emptyMap(),
        ignored -> new ThrowingProbeClient(new TfvcHttpException(403, serverUri, "password=SECRET")));
    assertKind(permissionDenied.testConnection(serverUri), TfsServerConnectionTestResult.Kind.PERMISSION_DENIED, "403 probe");

    TfsServerManagerRestService unsupported = new TfsServerManagerRestService(
        Collections.<String, ServerConfiguration>emptyMap(),
        ignored -> new ThrowingProbeClient(new TfvcUnsupportedOperationException(
            "TFVC changesets REST endpoint is not supported by this server.")));
    assertKind(unsupported.testConnection(serverUri), TfsServerConnectionTestResult.Kind.UNSUPPORTED, "unsupported probe");

    TfsServerManagerRestService unavailable = new TfsServerManagerRestService(
        Collections.<String, ServerConfiguration>emptyMap(),
        ignored -> null);
    assertKind(unavailable.testConnection(serverUri), TfsServerConnectionTestResult.Kind.UNSUPPORTED, "no client probe");
  }

  private static void assertRestConnectionProbeHandlesRuntimeFailures() {
    URI serverUri = URI.create("https://dev.azure.example.invalid/org/");
    TfsServerManagerRestService runtimeFailure = new TfsServerManagerRestService(
        Collections.<String, ServerConfiguration>emptyMap(),
        ignored -> {
          throw new IllegalStateException("Authorization: Bearer SECRET_TOKEN");
        });
    TfsServerConnectionTestResult result = runtimeFailure.testConnection(serverUri);
    assertKind(result, TfsServerConnectionTestResult.Kind.FAILED, "runtime failure probe");
    assertNotContains(result.getMessage(), "SECRET_TOKEN", "runtime failure probe message");

    String formSource = source("src/main/java/org/jetbrains/tfsIntegration/ui/RestTfsServerManagerForm.java");
    assertContains(formSource, "final TfsServerConnectionTestResult result = runConnectionTest(selected);",
        "connection test worker should use guarded result creation");
    assertContains(formSource, "catch (RuntimeException e)",
        "connection test worker should convert unchecked failures to visible results");
  }

  private static void assertRestConnectionProbeTreatsInterruptAsCancellation() {
    URI serverUri = URI.create("https://dev.azure.example.invalid/org/");
    TfsServerManagerRestService interrupted = new TfsServerManagerRestService(
        Collections.<String, ServerConfiguration>emptyMap(),
        ignored -> new ThrowingProbeClient(new InterruptedException("cancel")));
    boolean wasInterrupted = Thread.currentThread().isInterrupted();
    try {
      TfsServerConnectionTestResult result = interrupted.testConnection(serverUri);
      assertKind(result, TfsServerConnectionTestResult.Kind.CANCELED, "interrupted probe");
      if (!Thread.currentThread().isInterrupted()) {
        throw new AssertionError("interrupted probe should restore the current thread interrupt flag");
      }
    } finally {
      if (!wasInterrupted) {
        Thread.interrupted();
      }
    }
  }

  private static void assertEntraDialogProbesOrganizationBeforeAcceptingCredentials() {
    String source = source("src/main/java/org/jetbrains/tfsIntegration/ui/RestTfsServerConfigurationDialog.java");
    String serviceSource = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/modern/TfsServerManagerRestService.java");
    assertContains(source, "verifyEntraOrganizationAccess(serverUri, credentials)",
        "dialog save path should probe selected organization before accepting Entra credentials");
    assertContains(source, "testEntraOrganizationAccess(serverUri, EntraOAuthCredentials.create(signedInTokenSet))",
        "dialog sign-in path should probe selected organization before accepting Entra credentials");
    assertContains(source, "failure.set(new ProcessCanceledException(e))",
        "dialog sign-in should treat InterruptedException as cancellation");
    assertContains(source, "Thread.currentThread().interrupt();",
        "dialog sign-in should restore interrupt status after InterruptedException");
    assertContains(serviceSource, "selectStoredCredentialsAuth(serverUri, \"true\", credentialsLookup)",
        "temporary Entra organization probe must use the passed credentials, not global PAT/Bearer overrides");
    assertNotContains(serviceSource, "new PluginTfvcClientFactory(serverUri, new PluginRestClientSettings.CredentialsLookup()",
        "temporary Entra organization probe must not use the normal plugin factory auth priority");
  }

  private static void assertWorkspaceMappingActionsAreAvailableWithoutServerMutation() {
    ServerConfiguration configuration = new ServerConfiguration(
        new Credentials("user", "", "password", true, Credentials.Type.Alternate));
    Map<String, ServerConfiguration> configurations = new LinkedHashMap<String, ServerConfiguration>();
    configurations.put("https://dev.azure.example.invalid/org/", configuration);
    RestTfsServerManagerForm form = new RestTfsServerManagerForm(
        null,
        new TfsServerManagerRestService(configurations, ignored -> null),
        Collections.<RestTfvcWorkspaceMapping>emptyList());
    if (form.areWorkspaceMutationActionsEnabled()) {
      throw new AssertionError("REST-only manager must not enable workspace mutation actions");
    }
    form.selectServerForTests(0);
    if (!form.isCreateWorkspaceEnabledForTests()) {
      throw new AssertionError("REST manager should allow creating an explicit local mapping for a selected server");
    }
    if (form.isEditWorkspaceEnabledForTests() || form.isDeleteWorkspaceEnabledForTests()) {
      throw new AssertionError("REST manager should not enable edit/delete when the selected server has no mappings");
    }
    String emptyMappingStatus = form.workspaceStatusForTests(0);
    if (!emptyMappingStatus.contains("No explicit local mappings")
        || !emptyMappingStatus.contains("Add local mapping")
        || !emptyMappingStatus.contains("Local Changes/Repository")) {
      throw new AssertionError("empty mapping status should explain the local mapping setup path");
    }

    form.setWorkspaceMappingsForTests(Collections.singletonList(new RestTfvcWorkspaceMapping(
        "https://dev.azure.example.invalid/org/",
        "local-workspace",
        "$/Project",
        absoluteTestPath(),
        true)));
    form.selectServerForTests(0);
    if (!form.isCreateWorkspaceEnabledForTests()
        || !form.isEditWorkspaceEnabledForTests()
        || !form.isDeleteWorkspaceEnabledForTests()) {
      throw new AssertionError("selected server with explicit mappings should enable local mapping management actions");
    }
    if (!form.workspaceStatusForTests(0).contains("1 explicit local mapping")) {
      throw new AssertionError("mapping status should summarize explicit local mappings: " + form.workspaceStatusForTests(0));
    }
    if (form.getWorkspaceMappings().size() != 1) {
      throw new AssertionError("form should retain explicit local mappings");
    }
  }

  private static void assertCredentialsDoNotPersistPasswordXml() {
    String credentials = source("src/main/java/org/jetbrains/tfsIntegration/core/configuration/Credentials.java");
    String manager = source("src/main/java/org/jetbrains/tfsIntegration/core/configuration/TFSConfigurationManager.java");
    String store = source("src/main/java/org/jetbrains/tfsIntegration/core/configuration/TfsCredentialPasswordStore.java");
    assertContains(credentials, "return null;", "encoded password getter must not serialize password/PAT to XML");
    assertNotContains(credentials, "PasswordUtil.encodePassword", "credentials must not encode and persist passwords/PATs to XML");
    assertContains(credentials, "@Attribute(\"stored\")", "credential XML should keep only a non-secret stored marker");
    assertContains(store, "PasswordSafe.getInstance().set", "stored passwords should be written to IntelliJ PasswordSafe");
    assertContains(store, "PasswordSafe.getInstance().get", "stored passwords should be read from IntelliJ PasswordSafe");
    assertContains(manager, "persistAndStrip", "configuration manager should strip passwords before XML state persistence");
    assertContains(manager, "getRuntimeConfigurations", "runtime configuration view should hydrate PasswordSafe credentials");
    assertNotContains(manager, "state.config = myServersConfig", "getState must not expose raw in-memory credentials");
    assertContains(manager, "private static void clearStoredCredentialsOrThrow", "PasswordSafe clear failures should fail closed");
    assertContains(manager,
        "throw new IllegalStateException(\"Cannot clear stored credentials from IntelliJ PasswordSafe.\");",
        "PasswordSafe clear failures should report a hard failure");
    assertContains(manager, "shouldClearPreviousCredentials", "store/replace should explicitly decide when old credentials must be cleared");
    assertContains(manager,
        "clearStoredCredentialsOrThrow(serverUri, config.getCredentials());",
        "remove should fail closed when old credentials cannot be cleared");
    assertSourceOrder(manager,
        "clearStoredCredentialsOrThrow(serverUri, previousCredentials);",
        "Credentials safeCredentials = TfsCredentialPasswordStore.persistAndStrip(serverUri, credentials);",
        "storeCredentials must clear old PasswordSafe entry before storing replacement credentials");
    assertNotContains(manager,
        "TfsCredentialPasswordStore.clear(serverUri, previousCredentials);",
        "storeCredentials must not silently ignore old PasswordSafe clear failures");
    assertNotContains(manager,
        "TfsCredentialPasswordStore.clear(serverUri, previous.getCredentials());",
        "storeConfiguration must not silently ignore old PasswordSafe clear failures");
    assertNotContains(manager,
        "TfsCredentialPasswordStore.clear(serverUri, config.getCredentials());",
        "remove must not silently ignore old PasswordSafe clear failures");
  }

  private static void assertInvalidServerConfiguration(String serverUri,
                                                       boolean basicCredentials,
                                                       String username,
                                                       boolean storePassword,
                                                       String password,
                                                       String proxyUri,
                                                       String label) {
    RestTfsServerConfigurationValidationResult result = RestTfsServerConfigurationValidator.validate(
        serverUri,
        basicCredentials,
        username,
        storePassword,
        password,
        proxyUri);
    if (result.isValid()) {
      throw new AssertionError("invalid server configuration accepted: " + label);
    }
    if (result.getMessage() != null && result.getMessage().contains("SECRET")) {
      throw new AssertionError("validation message leaked secret marker: " + result.getMessage());
    }
  }

  private static void assertLegacyDialogDirtyMarkUsesGuardedHelper() {
    String source = source("src/main/java/org/jetbrains/tfsIntegration/ui/ManageWorkspacesDialog.java");
    if (!source.contains("TfsFileUtil.markEverythingDirty(this.myProject)")) {
      throw new AssertionError("ManageWorkspacesDialog should route dirty marking through guarded TfsFileUtil helper");
    }
    if (source.contains("VcsDirtyScopeManager.getInstance(this.myProject).markEverythingDirty()")) {
      throw new AssertionError("ManageWorkspacesDialog bypasses guarded dirty marking helper");
    }
  }

  private static void assertRemovedServerDoesNotTriggerLegacyLoginSourceGuards() {
    String configurationSource = source("src/main/java/org/jetbrains/tfsIntegration/core/configuration/TFSConfigurationManager.java");
    assertContains(configurationSource, "removedServerUris", "TFSConfigurationManager removed-server persistence");
    assertContains(configurationSource, "isServerRemoved", "TFSConfigurationManager removed-server lookup");
    assertContains(configurationSource, "markServerRemoved(serverUri)", "TFSConfigurationManager remove tombstone");
    assertContains(configurationSource, "clearRemovedServer(serverUri)", "TFSConfigurationManager re-add clears tombstone");
    assertContains(configurationSource, "expireNotification", "TFSConfigurationManager auth notification cleanup");
    assertContains(configurationSource, "public synchronized void remove", "TFSConfigurationManager remove synchronization");
    String compatSource = source("src/main/java/org/jetbrains/tfsIntegration/core/configuration/TFSConfigurationManagerCompat.java");
    assertContains(compatSource, "getMethod(\"isServerRemoved\"", "TFSConfigurationManagerCompat reflective tombstone lookup");

    String workstationSource = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/Workstation.java");
    int removedCheck = workstationSource.indexOf("TFSConfigurationManagerCompat.isServerRemoved(TFSConfigurationManager.getInstance(), server.getUri())");
    int legacyLogin = workstationSource.indexOf("TfsServerConnectionHelper.ensureAuthenticated((Object)null, server.getUri(), false)");
    if (removedCheck < 0 || legacyLogin < 0 || removedCheck > legacyLogin) {
      throw new AssertionError("Workstation must skip removed server URIs before legacy ensureAuthenticated login");
    }

    String requestManagerSource = source("src/main/java/org/jetbrains/tfsIntegration/webservice/TfsRequestManager.java");
    int shouldShowDialog = requestManagerSource.indexOf("private boolean shouldShowDialog");
    int removedPromptCheck = requestManagerSource.indexOf(
        "TFSConfigurationManagerCompat.isServerRemoved(TFSConfigurationManager.getInstance(), this.myServerUri)",
        shouldShowDialog);
    int authCanceledCheck = requestManagerSource.indexOf("isAuthCanceled(this.myServerUri)", shouldShowDialog);
    if (shouldShowDialog < 0 || removedPromptCheck < 0 || authCanceledCheck < 0 || removedPromptCheck > authCanceledCheck) {
      throw new AssertionError("TfsRequestManager must refuse removed server URIs before auth/login prompt decisions");
    }
  }

  private static void assertRestManagerClassesAvoidLegacySdk() {
    assertClassDoesNotContain(
        TfsWorkspaceManagerUi.class,
        "ManageWorkspacesDialog",
        "ManageWorkspacesForm",
        "WorkspaceDialog",
        "WorkspaceForm",
        "TfsLoginDialog",
        "TfsLoginForm",
        "logindialog.title.login",
        "TfsServerConnectionHelper",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "com/microsoft/tfs/core");
    assertClassDoesNotContain(
        RestTfsServerManagerForm.class,
        "ManageWorkspacesForm",
        "WorkspaceDialog",
        "WorkspaceForm",
        "TfsLoginDialog",
        "TfsLoginForm",
        "logindialog.title.login",
        "TfsServerConnectionHelper",
        "Workstation",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "com/microsoft/tfs/core");
    assertClassDoesNotContain(
        RestTfsServerConfigurationDialog.class,
        "ManageWorkspacesForm",
        "WorkspaceDialog",
        "WorkspaceForm",
        "TfsLoginDialog",
        "TfsLoginForm",
        "logindialog.title.login",
        "TfsServerConnectionHelper",
        "Workstation",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "com/microsoft/tfs/core");
    assertClassDoesNotContain(
        RestTfsServerConfigurationValidator.class,
        "ManageWorkspacesForm",
        "WorkspaceDialog",
        "WorkspaceForm",
        "TfsLoginDialog",
        "TfsLoginForm",
        "logindialog.title.login",
        "TfsServerConnectionHelper",
        "Workstation",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "com/microsoft/tfs/core");
    assertClassDoesNotContain(
        TfsServerManagerRestService.class,
        "ManageWorkspacesForm",
        "WorkspaceDialog",
        "WorkspaceForm",
        "TfsLoginDialog",
        "TfsLoginForm",
        "logindialog.title.login",
        "TfsServerConnectionHelper",
        "Workstation",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "com/microsoft/tfs/core");
  }

  private static void assertKind(TfsServerConnectionTestResult result,
                                 TfsServerConnectionTestResult.Kind expected,
                                 String label) {
    if (result.getKind() != expected) {
      throw new AssertionError(label + " kind mismatch. expected=" + expected + " actual=" + result.getKind()
          + " message=" + result.getMessage());
    }
  }

  private static void assertNotContains(String value, String forbidden, String label) {
    if (value != null && value.contains(forbidden)) {
      throw new AssertionError(label + " leaked forbidden value " + forbidden + ": " + value);
    }
  }

  private static void assertContains(String value, String expected, String label) {
    if (value == null || !value.contains(expected)) {
      throw new AssertionError(label + " missing expected marker: " + expected);
    }
  }

  private static void assertSourceOrder(String source, String earlier, String later, String label) {
    int earlierIndex = source.indexOf(earlier);
    int laterIndex = source.indexOf(later);
    if (earlierIndex < 0 || laterIndex < 0 || earlierIndex > laterIndex) {
      throw new AssertionError(label + ". earlier=" + earlier + " later=" + later);
    }
  }

  private static void assertClassDoesNotContain(Class<?> type, String... forbidden) {
    String text = classBytes(type);
    for (String token : forbidden) {
      if (text.contains(token)) {
        throw new AssertionError(type.getName() + " contains forbidden legacy token: " + token);
      }
    }
  }

  private static String absoluteTestPath() {
    return Paths.get(System.getProperty("java.io.tmpdir"), "tfvc-rest-mapping-test").toAbsolutePath().normalize().toString();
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

  private static String source(String path) {
    try {
      return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new AssertionError("failed to read source " + path, e);
    }
  }

  private static class SuccessfulProbeClient extends ThrowingProbeClient {
    private SuccessfulProbeClient() {
      super(null);
    }
  }

  private static class ThrowingProbeClient implements TfvcClient {
    private final Exception failure;

    private ThrowingProbeClient(Exception failure) {
      this.failure = failure;
    }

    @Override
    public Page<TfvcChangesetRef> listChangesets(TfvcChangesetQuery query, PageRequest page)
        throws IOException, InterruptedException, TfvcException {
      if (query != null) {
        throw new AssertionError("server manager probe should not send a changeset search body");
      }
      if (page.getTop() != 1 || page.getSkip() != 0) {
        throw new AssertionError("server manager probe should request exactly one changeset");
      }
      if (failure instanceof IOException) {
        throw (IOException)failure;
      }
      if (failure instanceof InterruptedException) {
        throw (InterruptedException)failure;
      }
      if (failure instanceof TfvcException) {
        throw (TfvcException)failure;
      }
      return new Page<TfvcChangesetRef>(Collections.<TfvcChangesetRef>emptyList(), page, false);
    }

    @Override
    public TfvcItem getItem(String path, TfvcVersionDescriptor version, boolean includeContent)
        throws IOException, InterruptedException, TfvcException {
      throw unsupported();
    }

    @Override
    public byte[] getItemContent(String path, TfvcVersionDescriptor version)
        throws IOException, InterruptedException, TfvcException {
      throw unsupported();
    }

    @Override
    public Page<TfvcItem> listItems(String scopePath, String recursionLevel, TfvcVersionDescriptor version, PageRequest page)
        throws IOException, InterruptedException, TfvcException {
      throw unsupported();
    }

    @Override
    public List<TfvcItem> getItemsBatch(List<String> paths, TfvcVersionDescriptor version)
        throws IOException, InterruptedException, TfvcException {
      throw unsupported();
    }

    @Override
    public TfvcChangeset getChangeset(int changesetId, int maxChangeCount, boolean includeWorkItems, boolean includeSourceRename)
        throws IOException, InterruptedException, TfvcException {
      throw unsupported();
    }

    @Override
    public Page<TfvcChange> getChangesetChanges(int changesetId, PageRequest page)
        throws IOException, InterruptedException, TfvcException {
      throw unsupported();
    }

    @Override
    public TfvcChangeset createChangeset(TfvcChangesetCreateRequest request)
        throws IOException, InterruptedException, TfvcException {
      throw unsupported();
    }

    @Override
    public Page<TfvcShelveset> listShelvesets(String name, String owner, PageRequest page)
        throws IOException, InterruptedException, TfvcException {
      throw unsupported();
    }

    @Override
    public Page<TfvcLabel> listLabels(String labelScope, String name, String owner, PageRequest page)
        throws IOException, InterruptedException, TfvcException {
      throw unsupported();
    }

    @Override
    public Page<TfvcItem> getLabelItems(String labelId, PageRequest page)
        throws IOException, InterruptedException, TfvcException {
      throw unsupported();
    }

    @Override
    public List<TfvcBranch> getBranches(String scopePath, boolean includeDeleted)
        throws IOException, InterruptedException, TfvcException {
      throw unsupported();
    }

    @Override
    public TfvcShelveset getShelveset(String shelvesetId,
                                      boolean includeDetails,
                                      boolean includeWorkItems,
                                      int maxChangeCount)
        throws IOException, InterruptedException, TfvcException {
      throw unsupported();
    }

    @Override
    public Page<TfvcChange> getShelvesetChanges(String shelvesetId, PageRequest page)
        throws IOException, InterruptedException, TfvcException {
      throw unsupported();
    }

    @Override
    public List<TfvcWorkItem> getShelvesetWorkItems(String shelvesetId)
        throws IOException, InterruptedException, TfvcException {
      throw unsupported();
    }

    @Override
    public TfvcCapabilities getCapabilities() throws IOException, InterruptedException, TfvcException {
      throw unsupported();
    }

    private TfvcUnsupportedOperationException unsupported() {
      return new TfvcUnsupportedOperationException("not used by server manager test");
    }
  }
}
