package org.jetbrains.tfsIntegration.core.tfs.modern;

import org.jetbrains.tfsIntegration.wit.WitClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcAuthMode;

public interface WitClientProvider {
  WitClient client();

  default WitClient clientForProject(String project) {
    return client();
  }

  default TfvcAuthMode authMode() {
    return TfvcAuthMode.NONE;
  }

  default String legacyFallbackBlockedReason() {
    return authMode() == TfvcAuthMode.ENTRA_OAUTH
        ? "Microsoft Entra credentials are REST-only."
        : null;
  }
}
