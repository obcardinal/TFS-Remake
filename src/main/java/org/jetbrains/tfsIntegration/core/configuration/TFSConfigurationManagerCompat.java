package org.jetbrains.tfsIntegration.core.configuration;

import java.lang.reflect.Method;
import java.net.URI;

public final class TFSConfigurationManagerCompat {
  private TFSConfigurationManagerCompat() {
  }

  public static boolean isServerRemoved(TFSConfigurationManager manager, URI serverUri) {
    if (manager == null || serverUri == null) {
      return false;
    }
    try {
      Method method = manager.getClass().getMethod("isServerRemoved", URI.class);
      Object result = method.invoke(manager, serverUri);
      return Boolean.TRUE.equals(result);
    } catch (ReflectiveOperationException e) {
      return false;
    } catch (RuntimeException e) {
      return false;
    }
  }
}
