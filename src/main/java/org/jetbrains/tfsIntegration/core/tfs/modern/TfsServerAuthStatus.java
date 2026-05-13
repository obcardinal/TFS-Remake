package org.jetbrains.tfsIntegration.core.tfs.modern;

import org.jetbrains.tfsIntegration.tfvc.TfvcAuthMode;

public final class TfsServerAuthStatus {
  private final TfvcAuthMode restMode;
  private final String displayText;
  private final boolean restCapable;
  private final boolean storedCredentialsPresent;
  private final boolean passwordPresent;
  private final boolean authCanceled;

  TfsServerAuthStatus(TfvcAuthMode restMode,
                      String displayText,
                      boolean restCapable,
                      boolean storedCredentialsPresent,
                      boolean passwordPresent,
                      boolean authCanceled) {
    this.restMode = restMode;
    this.displayText = displayText;
    this.restCapable = restCapable;
    this.storedCredentialsPresent = storedCredentialsPresent;
    this.passwordPresent = passwordPresent;
    this.authCanceled = authCanceled;
  }

  public TfvcAuthMode getRestMode() {
    return restMode;
  }

  public String getDisplayText() {
    return displayText;
  }

  public boolean isRestCapable() {
    return restCapable;
  }

  public boolean isStoredCredentialsPresent() {
    return storedCredentialsPresent;
  }

  public boolean isPasswordPresent() {
    return passwordPresent;
  }

  public boolean isAuthCanceled() {
    return authCanceled;
  }
}
