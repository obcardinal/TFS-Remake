package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.diagnostic.Logger;
import java.util.concurrent.TimeUnit;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;

public final class TfvcHistoryDiagnostics {
  public static final String PROPERTY = "tfvc.history.diagnostics";
  public static final String ENVIRONMENT = "TFVC_HISTORY_DIAGNOSTICS";
  public static final String VERBOSE_PROPERTY = "tfvc.history.diagnostics.verbose";
  public static final String VERBOSE_ENVIRONMENT = "TFVC_HISTORY_DIAGNOSTICS_VERBOSE";
  public static final String SLOW_THRESHOLD_PROPERTY = "tfvc.history.diagnostics.slowThresholdMs";
  public static final String SLOW_THRESHOLD_ENVIRONMENT = "TFVC_HISTORY_DIAGNOSTICS_SLOW_THRESHOLD_MS";
  private static final long DEFAULT_SLOW_THRESHOLD_MS = 10_000L;

  private TfvcHistoryDiagnostics() {
  }

  public static long start() {
    return System.nanoTime();
  }

  public static long elapsedMillis(long startedNanos) {
    return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos);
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

  public static void warn(Logger logger, String message) {
    logger.warn(SecretRedactor.redact(message));
  }

  public static void warnIfSlow(Logger logger, long startedNanos, String message) {
    long elapsedMs = elapsedMillis(startedNanos);
    if (elapsedMs >= slowThresholdMillis()) {
      warn(logger, message + " elapsedMs=" + elapsedMs);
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
    String propertyValue = System.getProperty(VERBOSE_PROPERTY);
    if (propertyValue != null) {
      return isEnabledValue(propertyValue);
    }
    String environmentValue = System.getenv(VERBOSE_ENVIRONMENT);
    if (environmentValue != null) {
      return isEnabledValue(environmentValue);
    }
    return false;
  }

  public static String pathMarker(String path) {
    if (path == null) {
      return "path=<null>";
    }
    String normalized = SecretRedactor.redact(path).replace('\\', '/');
    return "pathHash=" + Integer.toHexString(normalized.hashCode())
        + " pathLength=" + normalized.length()
        + " serverPath=" + normalized.startsWith("$/");
  }

  private static boolean isEnabledValue(String value) {
    if (value == null) {
      return false;
    }
    String normalized = value.trim();
    return "1".equals(normalized) || "true".equalsIgnoreCase(normalized) || "yes".equalsIgnoreCase(normalized);
  }

  private static long slowThresholdMillis() {
    String propertyValue = System.getProperty(SLOW_THRESHOLD_PROPERTY);
    if (propertyValue != null) {
      return positiveLong(propertyValue, DEFAULT_SLOW_THRESHOLD_MS);
    }
    String environmentValue = System.getenv(SLOW_THRESHOLD_ENVIRONMENT);
    if (environmentValue != null) {
      return positiveLong(environmentValue, DEFAULT_SLOW_THRESHOLD_MS);
    }
    return DEFAULT_SLOW_THRESHOLD_MS;
  }

  private static long positiveLong(String value, long defaultValue) {
    if (value == null) {
      return defaultValue;
    }
    try {
      long parsed = Long.parseLong(value.trim());
      return parsed > 0L ? parsed : defaultValue;
    } catch (RuntimeException ignored) {
      return defaultValue;
    }
  }
}
