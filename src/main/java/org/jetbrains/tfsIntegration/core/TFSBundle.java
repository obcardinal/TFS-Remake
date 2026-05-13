package org.jetbrains.tfsIntegration.core;

import com.intellij.CommonBundle;
import java.lang.ref.Reference;
import java.lang.ref.SoftReference;
import java.util.ResourceBundle;

public class TFSBundle {
  private static Reference<ResourceBundle> ourBundle;
  private static final String BUNDLE = "org.jetbrains.tfsIntegration.core.TFSBundle";

  public static String message(String key, Object... params) {
    if (key == null) {
      throw new IllegalArgumentException("Argument for @NotNull parameter 'key' of org/jetbrains/tfsIntegration/core/TFSBundle.message must not be null");
    }
    if (params == null) {
      throw new IllegalArgumentException("Argument for @NotNull parameter 'params' of org/jetbrains/tfsIntegration/core/TFSBundle.message must not be null");
    }
    return CommonBundle.message(getBundle(), key, params);
  }

  private TFSBundle() {
  }

  private static ResourceBundle getBundle() {
    ResourceBundle bundle = ourBundle == null ? null : ourBundle.get();
    if (bundle == null) {
      bundle = ResourceBundle.getBundle(BUNDLE);
      ourBundle = new SoftReference<ResourceBundle>(bundle);
    }
    return bundle;
  }
}
