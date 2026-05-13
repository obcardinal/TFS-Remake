package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.diagnostic.Logger;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;

public final class TfvcDiffDiagnostics {
  public static final String PROPERTY = "tfvc.diff.diagnostics";
  public static final String ENVIRONMENT = "TFVC_DIFF_DIAGNOSTICS";
  public static final String VERBOSE_PROPERTY = "tfvc.diff.diagnostics.verbose";
  public static final String VERBOSE_ENVIRONMENT = "TFVC_DIFF_DIAGNOSTICS_VERBOSE";

  private TfvcDiffDiagnostics() {
  }

  public static void info(Logger logger, String message) {
    if (isEnabled()) {
      logger.info(SecretRedactor.redact(message));
    }
  }

  public static void verbose(Logger logger, String message) {
    if (isVerboseEnabled()) {
      logger.info(SecretRedactor.redact(message));
    }
  }

  public static boolean isEnabled() {
    String propertyValue = System.getProperty(PROPERTY);
    if (propertyValue != null) {
      return isEnabledValue(propertyValue);
    }
    String environmentValue = System.getenv(ENVIRONMENT);
    if (environmentValue != null) {
      return isEnabledValue(environmentValue);
    }
    return false;
  }

  public static boolean isVerboseEnabled() {
    if (!isEnabled()) {
      return false;
    }
    String propertyValue = System.getProperty(VERBOSE_PROPERTY);
    if (propertyValue != null) {
      return isEnabledValue(propertyValue);
    }
    String environmentValue = System.getenv(VERBOSE_ENVIRONMENT);
    return environmentValue != null && isEnabledValue(environmentValue);
  }

  public static String safe(Object value) {
    if (value == null) {
      return "<null>";
    }
    String redacted = SecretRedactor.redact(String.valueOf(value)).replace('\\', '/');
    return "valueHash=" + Integer.toHexString(redacted.hashCode())
        + " valueLength=" + redacted.length()
        + " serverPath=" + redacted.startsWith("$/");
  }

  private static boolean isEnabledValue(String value) {
    if (value == null) {
      return false;
    }
    String normalized = value.trim();
    return "1".equals(normalized) || "true".equalsIgnoreCase(normalized) || "yes".equalsIgnoreCase(normalized);
  }
}
