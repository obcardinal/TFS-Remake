package org.jetbrains.tfsIntegration.core.tfs.operations;

import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.vcs.rollback.RollbackProgressListener;
import java.io.File;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public interface ApplyProgress {
   ApplyProgress EMPTY = new ApplyProgress() {
      public void setText(String text) {
      }

      public boolean isCancelled() {
         return false;
      }

      public void setFraction(double fraction) {
      }
   };

   void setText(String var1);

   boolean isCancelled();

   void setFraction(double var1);

   public static class RollbackProgressWrapper implements ApplyProgress {
      @NotNull
      private final RollbackProgressListener myListener;

      public RollbackProgressWrapper(@NotNull RollbackProgressListener listener) {
         if (listener == null) {
            $$$reportNull$$$0(0);
         }         this.myListener = listener;
      }

      public void setText(String text) {
         this.myListener.accept(new File(text));
      }

      public boolean isCancelled() {
         return false;
      }

      public void setFraction(double fraction) {
      }
   }

   public static class ProgressIndicatorWrapper implements ApplyProgress {
      @Nullable
      private final ProgressIndicator myProgressIndicator;

      public ProgressIndicatorWrapper(@Nullable ProgressIndicator progressIndicator) {
         this.myProgressIndicator = progressIndicator;
      }

      public void setText(String text) {
         if (this.myProgressIndicator != null) {
            this.myProgressIndicator.setText(text);
         }

      }

      public boolean isCancelled() {
         return this.myProgressIndicator != null && this.myProgressIndicator.isCanceled();
      }

      public void setFraction(double fraction) {
         if (this.myProgressIndicator != null) {
            this.myProgressIndicator.setFraction(fraction);
         }

      }
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
