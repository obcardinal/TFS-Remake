package org.jetbrains.tfsIntegration.core.tfs.modern;

import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcAuthMode;

public interface TfvcClientProvider {
  TfvcClient clientForPath(String serverPath);

  default TfvcAuthMode authModeForPath(String serverPath) {
    return TfvcAuthMode.NONE;
  }

  default String legacyFallbackBlockedReason(String serverPath) {
    return authModeForPath(serverPath) == TfvcAuthMode.ENTRA_OAUTH
        ? "Microsoft Entra credentials are REST-only."
        : null;
  }
}
