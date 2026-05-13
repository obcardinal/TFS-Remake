package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.ide.BrowserUtil;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.ui.DialogWrapper;
import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.net.URI;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.configuration.Credentials;
import org.jetbrains.tfsIntegration.core.tfs.modern.EntraOAuthCredentials;
import org.jetbrains.tfsIntegration.core.tfs.modern.EntraOAuthTokenClient;
import org.jetbrains.tfsIntegration.core.tfs.modern.EntraOAuthTokenSet;
import org.jetbrains.tfsIntegration.core.tfs.modern.PluginRestClientSettings;
import org.jetbrains.tfsIntegration.core.tfs.modern.RestTfsServerConfiguration;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerConnectionTestResult;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerManagerRestService;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;

final class RestTfsServerConfigurationDialog extends DialogWrapper {
  private static final String AUTH_NONE = "No stored credentials";
  private static final String AUTH_BASIC = "Basic/alternate-compatible";
  private static final String AUTH_ENTRA = "Microsoft Entra SSO/MFA";
  private static final long ENTRA_ACCESS_TOKEN_SAVE_SKEW_SECONDS = 120L;

  private final Project project;
  private final JPanel contentPane = new JPanel(new BorderLayout(8, 8));
  private final JTextField serverUriField = new JTextField();
  private final JComboBox<String> authCombo = new JComboBox<String>(new String[]{AUTH_BASIC, AUTH_ENTRA, AUTH_NONE});
  private final JTextField usernameField = new JTextField();
  private final JPasswordField passwordField = new JPasswordField();
  private final JCheckBox storeCredentialsCheckBox = new JCheckBox("Store PAT in PasswordSafe");
  private final JTextField entraTenantField = new JTextField();
  private final JTextField entraClientIdField = new JTextField();
  private final JTextField entraAccountField = new JTextField();
  private final JButton entraSignInButton = new JButton("Sign in with Microsoft...");
  private final JTextField proxyUriField = new JTextField();
  private final JLabel messageLabel = new JLabel(" ");
  private Credentials entraCredentials;
  private boolean updatingEntraFields;
  private boolean basicStoreCredentialsSelected = true;

  RestTfsServerConfigurationDialog(@Nullable Project project,
                                   @Nullable RestTfsServerConfiguration initialConfiguration,
                                   boolean addMode) {
    super(project, true);
    this.project = project;
    setTitle(addMode ? "Add TFS Server" : "Edit TFS Server");
    setOKButtonText("Save");
    buildUi();
    setConfiguration(initialConfiguration);
    init();
    updateAuthFields();
    updateValidation();
  }

  @Nullable
  @Override
  protected JComponent createCenterPanel() {
    return contentPane;
  }

  @Override
  protected void doOKAction() {
    RestTfsServerConfigurationValidationResult result = validateCurrentInput();
    if (!result.isValid()) {
      setMessage(result.getMessage());
      setOKActionEnabled(false);
      return;
    }
    if (isEntraSelected()) {
      URI serverUri = RestTfsServerConfigurationValidator.normalizeServerUri(serverUriField.getText());
      Credentials credentials = RestTfsServerConfiguration.copyCredentials(entraCredentials);
      TfsServerConnectionTestResult probeResult = verifyEntraOrganizationAccess(serverUri, credentials);
      if (!probeResult.isSuccess()) {
        setMessage(probeResult.getMessage());
        setOKActionEnabled(false);
        return;
      }
    }
    super.doOKAction();
  }

  RestTfsServerConfiguration getConfiguration() {
    Credentials credentials = null;
    if (isBasicCredentialsSelected()) {
      boolean storePassword = storeCredentialsCheckBox.isSelected();
      credentials = new Credentials(
          usernameField.getText(),
          "",
          storePassword ? String.valueOf(passwordField.getPassword()) : null,
          storePassword,
          Credentials.Type.Alternate);
    } else if (isEntraSelected()) {
      credentials = RestTfsServerConfiguration.copyCredentials(entraCredentials);
    }
    return new RestTfsServerConfiguration(
        RestTfsServerConfigurationValidator.normalizeServerUri(serverUriField.getText()),
        credentials,
        RestTfsServerConfigurationValidator.normalizeProxyUri(proxyUriField.getText()));
  }

  private void buildUi() {
    JLabel intro = new JLabel("<html>Configured servers are used by the REST manager and REST TFVC operations. "
        + "This dialog stores plugin configuration only; it does not query or create TFVC workspaces.</html>");
    contentPane.add(intro, BorderLayout.NORTH);

    JPanel fields = new JPanel(new GridBagLayout());
    addRow(fields, 0, "Server URI:", serverUriField);
    addRow(fields, 1, "Auth:", authCombo);
    addRow(fields, 2, "Username:", usernameField);
    addRow(fields, 3, "PAT:", passwordField);
    GridBagConstraints storeConstraints = new GridBagConstraints();
    storeConstraints.gridx = 1;
    storeConstraints.gridy = 4;
    storeConstraints.weightx = 1.0;
    storeConstraints.fill = GridBagConstraints.HORIZONTAL;
    storeConstraints.insets = new Insets(4, 4, 4, 4);
    fields.add(storeCredentialsCheckBox, storeConstraints);
    addRow(fields, 5, "Entra tenant:", entraTenantField);
    addRow(fields, 6, "Entra client ID:", entraClientIdField);
    addRow(fields, 7, "Signed in as:", entraAccountField);
    GridBagConstraints signInConstraints = new GridBagConstraints();
    signInConstraints.gridx = 1;
    signInConstraints.gridy = 8;
    signInConstraints.weightx = 1.0;
    signInConstraints.fill = GridBagConstraints.HORIZONTAL;
    signInConstraints.insets = new Insets(4, 4, 4, 4);
    fields.add(entraSignInButton, signInConstraints);
    addRow(fields, 9, "Proxy URI:", proxyUriField);
    contentPane.add(fields, BorderLayout.CENTER);
    contentPane.add(messageLabel, BorderLayout.SOUTH);
    entraTenantField.setText(PluginRestClientSettings.value(
        PluginRestClientSettings.PROP_ENTRA_TENANT,
        PluginRestClientSettings.ENV_ENTRA_TENANT,
        EntraOAuthTokenSet.DEFAULT_TENANT));
    entraClientIdField.setText(PluginRestClientSettings.value(
        PluginRestClientSettings.PROP_ENTRA_CLIENT_ID,
        PluginRestClientSettings.ENV_ENTRA_CLIENT_ID,
        ""));
    entraAccountField.setEditable(false);

    DocumentListener listener = new DocumentListener() {
      public void insertUpdate(DocumentEvent e) {
        updateValidation();
      }

      public void removeUpdate(DocumentEvent e) {
        updateValidation();
      }

      public void changedUpdate(DocumentEvent e) {
        updateValidation();
      }
    };
    DocumentListener entraIdentityListener = new DocumentListener() {
      public void insertUpdate(DocumentEvent e) {
        updateEntraIdentity();
      }

      public void removeUpdate(DocumentEvent e) {
        updateEntraIdentity();
      }

      public void changedUpdate(DocumentEvent e) {
        updateEntraIdentity();
      }

      private void updateEntraIdentity() {
        invalidateEntraCredentialsIfTenantOrClientChanged();
        updateValidation();
      }
    };
    serverUriField.getDocument().addDocumentListener(listener);
    usernameField.getDocument().addDocumentListener(listener);
    passwordField.getDocument().addDocumentListener(listener);
    entraTenantField.getDocument().addDocumentListener(entraIdentityListener);
    entraClientIdField.getDocument().addDocumentListener(entraIdentityListener);
    proxyUriField.getDocument().addDocumentListener(listener);
    authCombo.addActionListener(e -> {
      updateAuthFields();
      updateValidation();
    });
    storeCredentialsCheckBox.addActionListener(e -> {
      if (isBasicCredentialsSelected()) {
        basicStoreCredentialsSelected = storeCredentialsCheckBox.isSelected();
      }
      updateValidation();
    });
    entraSignInButton.addActionListener(e -> signInWithMicrosoft());
  }

  private void setConfiguration(@Nullable RestTfsServerConfiguration configuration) {
    if (configuration == null) {
      authCombo.setSelectedItem(AUTH_BASIC);
      basicStoreCredentialsSelected = true;
      storeCredentialsCheckBox.setSelected(true);
      return;
    }
    serverUriField.setText(configuration.getServerUri().toString());
    Credentials credentials = configuration.getCredentials();
    if (credentials == null) {
      authCombo.setSelectedItem(AUTH_NONE);
      basicStoreCredentialsSelected = false;
      storeCredentialsCheckBox.setSelected(false);
    } else {
      if (credentials.getType() == Credentials.Type.EntraOAuth) {
        authCombo.setSelectedItem(AUTH_ENTRA);
        entraCredentials = RestTfsServerConfiguration.copyCredentials(credentials);
        EntraOAuthTokenSet tokenSet = EntraOAuthCredentials.parse(entraCredentials);
        if (tokenSet != null) {
          setEntraFields(tokenSet);
        } else {
          entraAccountField.setText(credentials.getUserName());
        }
        basicStoreCredentialsSelected = false;
        storeCredentialsCheckBox.setSelected(false);
      } else {
        authCombo.setSelectedItem(AUTH_BASIC);
        usernameField.setText(credentials.getUserName());
        passwordField.setText(credentials.getPassword());
        basicStoreCredentialsSelected = credentials.isStorePassword();
        storeCredentialsCheckBox.setSelected(basicStoreCredentialsSelected);
      }
    }
    proxyUriField.setText(configuration.getProxyUri());
  }

  private void updateAuthFields() {
    boolean basic = isBasicCredentialsSelected();
    boolean entra = isEntraSelected();
    usernameField.setEnabled(basic);
    passwordField.setEnabled(basic);
    storeCredentialsCheckBox.setText("Store PAT in PasswordSafe");
    storeCredentialsCheckBox.setVisible(basic);
    storeCredentialsCheckBox.setSelected(basic && basicStoreCredentialsSelected);
    storeCredentialsCheckBox.setEnabled(basic);
    entraTenantField.setEnabled(entra);
    entraClientIdField.setEnabled(entra);
    entraAccountField.setEnabled(entra);
    entraSignInButton.setEnabled(entra);
  }

  private RestTfsServerConfigurationValidationResult validateCurrentInput() {
    RestTfsServerConfigurationValidationResult base = RestTfsServerConfigurationValidator.validate(
        serverUriField.getText(),
        isBasicCredentialsSelected(),
        usernameField.getText(),
        storeCredentialsCheckBox.isSelected(),
        String.valueOf(passwordField.getPassword()),
        proxyUriField.getText());
    if (!base.isValid()) {
      return base;
    }
    if (isEntraSelected()) {
      URI serverUri = RestTfsServerConfigurationValidator.normalizeServerUri(serverUriField.getText());
      if (serverUri != null && !RestTfsServerConfigurationValidator.isValidAzureDevOpsServicesRoot(serverUri)) {
        return RestTfsServerConfigurationValidationResult.invalid(
            "Microsoft Entra sign-in is only available for Azure DevOps Services organization URLs.");
      }
      if (isBlank(entraTenantField.getText())) {
        return RestTfsServerConfigurationValidationResult.invalid("Microsoft Entra tenant is required.");
      }
      return validateEntraSaveInput(
          serverUri,
          entraTenantField.getText(),
          entraClientIdField.getText(),
          entraCredentials,
          Instant.now());
    }
    return base;
  }

  static RestTfsServerConfigurationValidationResult validateEntraSaveInput(URI serverUri,
                                                                           String tenantText,
                                                                           String clientIdText,
                                                                           @Nullable Credentials credentials,
                                                                           Instant now) {
    if (serverUri != null && !RestTfsServerConfigurationValidator.isValidAzureDevOpsServicesRoot(serverUri)) {
      return RestTfsServerConfigurationValidationResult.invalid(
          "Microsoft Entra sign-in is only available for Azure DevOps Services organization URLs.");
    }
    String tenant;
    try {
      tenant = EntraOAuthTokenSet.requireValidTenant(tenantText);
    } catch (TfvcException e) {
      return RestTfsServerConfigurationValidationResult.invalid(e.getMessage());
    }
    RestTfsServerConfigurationValidationResult clientIdResult =
        RestTfsServerConfigurationValidator.validateEntraClientId(clientIdText);
    if (!clientIdResult.isValid()) {
      return clientIdResult;
    }
    EntraOAuthTokenSet tokenSet = EntraOAuthCredentials.parse(credentials);
    if (tokenSet == null) {
      return RestTfsServerConfigurationValidationResult.invalid("Use Sign in with Microsoft before saving this server.");
    }
    String clientId = RestTfsServerConfigurationValidator.normalizeEntraClientId(clientIdText);
    String tokenClientId = RestTfsServerConfigurationValidator.normalizeEntraClientId(tokenSet.getClientId());
    if (!tenant.equals(EntraOAuthTokenSet.normalizeTenant(tokenSet.getTenantId())) ||
        !clientId.equals(tokenClientId)) {
      return RestTfsServerConfigurationValidationResult.invalid(
          "Microsoft Entra tenant or client ID changed. Sign in again before saving this server.");
    }
    return validateEntraTokenCanBeSaved(tokenSet, now);
  }

  static RestTfsServerConfigurationValidationResult validateEntraTokenCanBeSaved(EntraOAuthTokenSet tokenSet,
                                                                                Instant now) {
    if (!tokenSet.hasUsableAccessToken(now, ENTRA_ACCESS_TOKEN_SAVE_SKEW_SECONDS) && !tokenSet.canRefresh()) {
      return RestTfsServerConfigurationValidationResult.invalid(
          "Microsoft Entra access token expired and no refresh token is available. Sign in again before saving this server.");
    }
    return RestTfsServerConfigurationValidationResult.valid();
  }

  static boolean shouldApplyDeviceCodePrompt(boolean signInActive,
                                             @Nullable EntraOAuthTokenSet tokenSet,
                                             @Nullable Throwable failure) {
    return signInActive && tokenSet == null && failure == null;
  }

  private void updateValidation() {
    if (getPeer() == null) {
      return;
    }
    RestTfsServerConfigurationValidationResult result = validateCurrentInput();
    setOKActionEnabled(result.isValid());
    setMessage(result.isValid() ? " " : result.getMessage());
  }

  private boolean isBasicCredentialsSelected() {
    return AUTH_BASIC.equals(authCombo.getSelectedItem());
  }

  private boolean isEntraSelected() {
    return AUTH_ENTRA.equals(authCombo.getSelectedItem());
  }

  private void signInWithMicrosoft() {
    URI serverUri = RestTfsServerConfigurationValidator.normalizeServerUri(serverUriField.getText());
    if (serverUri == null) {
      setMessage("Server URI must be valid before Microsoft sign-in.");
      return;
    }
    if (!RestTfsServerConfigurationValidator.isValidAzureDevOpsServicesRoot(serverUri)) {
      setMessage("Microsoft Entra sign-in is only available for Azure DevOps Services organization URLs.");
      return;
    }
    final String tenant;
    try {
      tenant = EntraOAuthTokenSet.requireValidTenant(entraTenantField.getText());
    } catch (TfvcException e) {
      setMessage(EntraOAuthCredentials.safeFailureMessage(e));
      return;
    }
    SignInInput signInInput = validateEntraSignInInput(
        serverUri,
        entraClientIdField.getText());
    if (!signInInput.isValid()) {
      setMessage(signInInput.getMessage());
      return;
    }
    final String clientId = signInInput.getClientId();
    final String scope = EntraOAuthTokenSet.defaultScope();
    final EntraOAuthTokenClient client = new EntraOAuthTokenClient();
    try {
      final AtomicReference<EntraOAuthTokenSet> tokenSet = new AtomicReference<EntraOAuthTokenSet>();
      final AtomicReference<TfsServerConnectionTestResult> probeResult =
          new AtomicReference<TfsServerConnectionTestResult>();
      final AtomicReference<Throwable> failure = new AtomicReference<Throwable>();
      final AtomicBoolean signInActive = new AtomicBoolean(true);
      boolean completed;
      try {
        completed = ProgressManager.getInstance().runProcessWithProgressSynchronously(new Runnable() {
          @Override
          public void run() {
            try {
              final EntraOAuthTokenClient.DeviceCodeChallenge challenge = client.requestDeviceCode(tenant, clientId, scope);
              final String browserUri = challenge.getVerificationUriComplete() != null &&
                  !challenge.getVerificationUriComplete().trim().isEmpty()
                  ? challenge.getVerificationUriComplete()
                  : challenge.getVerificationUri();
              SwingUtilities.invokeLater(new Runnable() {
                @Override
                public void run() {
                  if (!shouldApplyDeviceCodePrompt(signInActive.get(), tokenSet.get(), failure.get())) {
                    return;
                  }
                  if (browserUri != null && !browserUri.trim().isEmpty()) {
                    BrowserUtil.browse(browserUri);
                  }
                  if (shouldApplyDeviceCodePrompt(signInActive.get(), tokenSet.get(), failure.get())) {
                    setMessage(challenge.getMessage());
                  }
                }
              });
              EntraOAuthTokenSet signedInTokenSet =
                  client.pollDeviceCode(tenant, clientId, scope, challenge, new EntraOAuthTokenClient.PollController() {
                @Override
                public void onPoll(String text) {
                  ProgressIndicator indicator = ProgressManager.getInstance().getProgressIndicator();
                  if (indicator != null) {
                    indicator.setText(text);
                    indicator.checkCanceled();
                  }
                }

                @Override
                public void sleep(long millis) throws InterruptedException {
                  long remaining = millis;
                  while (remaining > 0) {
                    ProgressIndicator indicator = ProgressManager.getInstance().getProgressIndicator();
                    if (indicator != null) {
                      indicator.checkCanceled();
                    }
                    long chunk = Math.min(250L, remaining);
                    Thread.sleep(chunk);
                    remaining -= chunk;
                  }
                }
              });
              probeResult.set(testEntraOrganizationAccess(serverUri, EntraOAuthCredentials.create(signedInTokenSet)));
              if (probeResult.get().isSuccess()) {
                tokenSet.set(signedInTokenSet);
              }
            } catch (ProcessCanceledException e) {
              failure.set(e);
            } catch (InterruptedException e) {
              Thread.currentThread().interrupt();
              failure.set(new ProcessCanceledException(e));
            } catch (Throwable e) {
              failure.set(e);
            }
          }
        }, "Waiting for Microsoft Entra Sign-In", true, project);
      } finally {
        signInActive.set(false);
      }
      if (!completed) {
        setMessage("Microsoft Entra sign-in was canceled.");
        return;
      }
      Throwable signInFailure = failure.get();
      if (signInFailure != null) {
        if (signInFailure instanceof ProcessCanceledException) {
          setMessage("Microsoft Entra sign-in was canceled.");
          return;
        }
        setMessage(EntraOAuthCredentials.safeFailureMessage(signInFailure));
        return;
      }
      EntraOAuthTokenSet signedInTokenSet = tokenSet.get();
      if (signedInTokenSet == null) {
        TfsServerConnectionTestResult accessProbe = probeResult.get();
        if (accessProbe != null && !accessProbe.isSuccess()) {
          setMessage(accessProbe.getMessage());
          return;
        }
        setMessage("Microsoft Entra sign-in did not return credentials.");
        return;
      }
      entraCredentials = EntraOAuthCredentials.create(signedInTokenSet);
      setEntraFields(signedInTokenSet);
      setMessage("Signed in with Microsoft Entra as " + SecretRedactor.redact(signedInTokenSet.getAccountName()) + ".");
      updateValidation();
    } catch (ProcessCanceledException e) {
      setMessage("Microsoft Entra sign-in was canceled.");
    } catch (RuntimeException e) {
      setMessage(EntraOAuthCredentials.safeFailureMessage(e));
    }
  }

  private TfsServerConnectionTestResult verifyEntraOrganizationAccess(URI serverUri, Credentials credentials) {
    final AtomicReference<TfsServerConnectionTestResult> result = new AtomicReference<TfsServerConnectionTestResult>();
    try {
      boolean completed = ProgressManager.getInstance().runProcessWithProgressSynchronously(new Runnable() {
        @Override
        public void run() {
          result.set(testEntraOrganizationAccess(serverUri, credentials));
        }
      }, "Verifying Azure DevOps Organization Access", true, project);
      if (!completed) {
        return TfsServerConnectionTestResult.canceled("Microsoft Entra sign-in was canceled.");
      }
    } catch (ProcessCanceledException e) {
      return TfsServerConnectionTestResult.canceled("Microsoft Entra sign-in was canceled.");
    } catch (RuntimeException e) {
      return TfsServerConnectionTestResult.failed(EntraOAuthCredentials.safeFailureMessage(e));
    }
    TfsServerConnectionTestResult probeResult = result.get();
    return probeResult == null
        ? TfsServerConnectionTestResult.failed("Azure DevOps organization access probe did not return a result.")
        : probeResult;
  }

  private static TfsServerConnectionTestResult testEntraOrganizationAccess(URI serverUri, Credentials credentials) {
    TfsServerConnectionTestResult result = new TfsServerManagerRestService().testConnection(serverUri, credentials);
    if (result.isSuccess() || result.getKind() == TfsServerConnectionTestResult.Kind.CANCELED) {
      return result;
    }
    return TfsServerConnectionTestResult.failed(
        "Microsoft Entra sign-in could not access the selected Azure DevOps organization: " + result.getMessage());
  }

  static SignInInput validateEntraSignInInput(URI serverUri, String clientIdText) {
    if (serverUri == null) {
      return SignInInput.invalid("Server URI must be valid before Microsoft sign-in.");
    }
    if (!RestTfsServerConfigurationValidator.isValidAzureDevOpsServicesRoot(serverUri)) {
      return SignInInput.invalid(
          "Microsoft Entra sign-in is only available for Azure DevOps Services organization URLs.");
    }
    RestTfsServerConfigurationValidationResult clientIdResult =
        RestTfsServerConfigurationValidator.validateEntraClientId(clientIdText);
    if (!clientIdResult.isValid()) {
      return SignInInput.invalid(clientIdResult.getMessage());
    }
    return SignInInput.valid(RestTfsServerConfigurationValidator.normalizeEntraClientId(clientIdText));
  }

  static final class SignInInput {
    private final String clientId;
    private final String message;

    private SignInInput(@Nullable String clientId, @Nullable String message) {
      this.clientId = clientId;
      this.message = message;
    }

    static SignInInput valid(String clientId) {
      return new SignInInput(clientId, null);
    }

    static SignInInput invalid(String message) {
      return new SignInInput(null, message);
    }

    boolean isValid() {
      return message == null;
    }

    String getClientId() {
      return clientId;
    }

    String getMessage() {
      return message;
    }
  }

  private void setMessage(String message) {
    messageLabel.setText(message == null ? " " : message);
  }

  private void setEntraFields(EntraOAuthTokenSet tokenSet) {
    updatingEntraFields = true;
    try {
      entraTenantField.setText(tokenSet.getTenantId());
      entraClientIdField.setText(tokenSet.getClientId());
      entraAccountField.setText(tokenSet.getAccountName());
    } finally {
      updatingEntraFields = false;
    }
  }

  private void invalidateEntraCredentialsIfTenantOrClientChanged() {
    if (updatingEntraFields) {
      return;
    }
    EntraOAuthTokenSet tokenSet = EntraOAuthCredentials.parse(entraCredentials);
    if (tokenSet == null) {
      return;
    }
    String tenant = EntraOAuthTokenSet.normalizeTenant(entraTenantField.getText());
    String clientId = RestTfsServerConfigurationValidator.normalizeEntraClientId(entraClientIdField.getText());
    String tokenClientId = RestTfsServerConfigurationValidator.normalizeEntraClientId(tokenSet.getClientId());
    if (!tenant.equals(EntraOAuthTokenSet.normalizeTenant(tokenSet.getTenantId())) ||
        clientId == null ||
        !clientId.equals(tokenClientId)) {
      entraCredentials = null;
      entraAccountField.setText("");
    }
  }

  private static boolean isBlank(String value) {
    return value == null || value.trim().isEmpty();
  }

  private static void addRow(JPanel panel, int row, String labelText, JComponent field) {
    GridBagConstraints labelConstraints = new GridBagConstraints();
    labelConstraints.gridx = 0;
    labelConstraints.gridy = row;
    labelConstraints.anchor = GridBagConstraints.WEST;
    labelConstraints.insets = new Insets(4, 4, 4, 4);
    panel.add(new JLabel(labelText), labelConstraints);

    GridBagConstraints fieldConstraints = new GridBagConstraints();
    fieldConstraints.gridx = 1;
    fieldConstraints.gridy = row;
    fieldConstraints.weightx = 1.0;
    fieldConstraints.fill = GridBagConstraints.HORIZONTAL;
    fieldConstraints.insets = new Insets(4, 4, 4, 4);
    panel.add(field, fieldConstraints);
  }

  @Override
  protected String getDimensionServiceKey() {
    return "TFS.RestServerConfiguration";
  }
}
