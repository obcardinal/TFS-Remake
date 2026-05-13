package org.jetbrains.tfsIntegration.tfvc;

public interface LegacyTfvcFallbackAdapter extends TfvcClient {
  String fallbackReason();
}
