package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import org.jetbrains.annotations.Nullable;

public class TFSProgressUtil {
  public static void checkCanceled(@Nullable ProgressIndicator progressIndicator) throws ProcessCanceledException {
    ProgressManager.checkCanceled();
    if (progressIndicator != null && progressIndicator.isCanceled()) {
      throw new ProcessCanceledException();
    }
  }

  public static boolean isCanceled(@Nullable ProgressIndicator progressIndicator) {
    return progressIndicator != null && progressIndicator.isCanceled();
  }

  public static void setProgressText(@Nullable ProgressIndicator progressIndicator, @Nullable String text) {
    if (progressIndicator != null && text != null) {
      progressIndicator.setText(text);
    }
  }

  public static void setProgressText2(@Nullable ProgressIndicator progressIndicator, @Nullable String text) {
    if (progressIndicator != null && text != null) {
      progressIndicator.setText2(text);
    }
  }

  public static void setIndeterminate(@Nullable ProgressIndicator progressIndicator, boolean indeterminate) {
    if (progressIndicator != null) {
      progressIndicator.setIndeterminate(indeterminate);
    }
  }
}
