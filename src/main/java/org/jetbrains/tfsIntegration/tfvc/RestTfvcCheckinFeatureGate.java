package org.jetbrains.tfsIntegration.tfvc;

public final class RestTfvcCheckinFeatureGate {
  public static final String ENABLED_PROPERTY = "tfvc.rest.checkin.enabled";
  public static final String LIVE_PROPERTY = "tfvc.rest.checkin.live";
  public static final String DRY_RUN_PROPERTY = "tfvc.rest.checkin.dryRun";
  public static final String ENABLED_ENV = "TFVC_REST_CHECKIN_ENABLED";
  public static final String LIVE_ENV = "TFVC_REST_CHECKIN_LIVE";
  public static final String DRY_RUN_ENV = "TFVC_REST_CHECKIN_DRY_RUN";

  private final boolean enabled;
  private final boolean live;
  private final boolean dryRun;

  public RestTfvcCheckinFeatureGate(boolean enabled, boolean live, boolean dryRun) {
    this.enabled = enabled;
    this.live = live;
    this.dryRun = dryRun;
  }

  public static RestTfvcCheckinFeatureGate fromEnvironment() {
    Boolean enabled = configuredBoolean(ENABLED_PROPERTY, ENABLED_ENV);
    Boolean live = configuredBoolean(LIVE_PROPERTY, LIVE_ENV);
    Boolean dryRun = configuredBoolean(DRY_RUN_PROPERTY, DRY_RUN_ENV);
    boolean effectiveEnabled = Boolean.TRUE.equals(enabled);
    boolean effectiveLive = Boolean.TRUE.equals(live);
    boolean effectiveDryRun = dryRun == null ? !effectiveLive : dryRun.booleanValue();
    return new RestTfvcCheckinFeatureGate(effectiveEnabled, effectiveLive, effectiveDryRun);
  }

  public boolean isEnabled() {
    return enabled;
  }

  public boolean isLive() {
    return live;
  }

  public boolean isDryRun() {
    return dryRun;
  }

  public boolean shouldExecuteLive() {
    return enabled && live && !dryRun;
  }

  public RestTfvcCheckinFeatureGate forceDryRun() {
    return new RestTfvcCheckinFeatureGate(enabled, live, true);
  }

  private static Boolean configuredBoolean(String propertyName, String envName) {
    String propertyValue = System.getProperty(propertyName);
    if (propertyValue != null) {
      return parseBoolean(propertyValue);
    }
    return parseBoolean(System.getenv(envName));
  }

  private static Boolean parseBoolean(String value) {
    if (value == null) {
      return null;
    }
    String normalized = value.trim().toLowerCase();
    if ("1".equals(normalized) || "true".equals(normalized) || "yes".equals(normalized) || "on".equals(normalized)) {
      return Boolean.TRUE;
    }
    if ("0".equals(normalized) || "false".equals(normalized) || "no".equals(normalized) || "off".equals(normalized)) {
      return Boolean.FALSE;
    }
    return Boolean.FALSE;
  }
}
