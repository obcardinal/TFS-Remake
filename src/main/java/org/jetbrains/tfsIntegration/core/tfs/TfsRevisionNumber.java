package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.openapi.vcs.history.VcsRevisionNumber;
import com.intellij.openapi.vcs.history.VcsRevisionNumber.Int;
import org.jetbrains.annotations.NotNull;

public class TfsRevisionNumber extends Int {
   public static final int UNDEFINED_ID = Integer.MIN_VALUE;
   private final int myItemId;

   public TfsRevisionNumber(int value, int itemId) {
      super(value);
      this.myItemId = itemId;
   }

   @NotNull
   public String asString() {
      String var10000;
      if (this.myItemId != Integer.MIN_VALUE) {
         var10000 = this.getValue() + ":" + this.myItemId;
         if (var10000 == null) {
            $$$reportNull$$$0(0);
         }

         return var10000;
      } else {
         var10000 = String.valueOf(this.getValue());
         if (var10000 == null) {
            $$$reportNull$$$0(1);
         }

         return var10000;
      }
   }

   public TfsRevisionNumber(int value) {
      this(value, Integer.MIN_VALUE);
   }

   public int getItemId() {
      return this.myItemId;
   }

   public static VcsRevisionNumber tryParse(String s) {
      try {
         int i = s.indexOf(":");
         if (i != -1) {
            String revisionNumberString = s.substring(0, i);
            String itemIdString = s.substring(i + 1);
            int revisionNumber = Integer.parseInt(revisionNumberString);
            int changeset = Integer.parseInt(itemIdString);
            return new TfsRevisionNumber(revisionNumber, changeset);
         } else {
            int revisionNumber = Integer.parseInt(s);
            return new TfsRevisionNumber(revisionNumber);
         }
      } catch (NumberFormatException var6) {
         return null;
      }
   }

   public String getChangesetString() {
      return String.valueOf(this.getValue());
   }

   // $FF: synthetic method
   private static void $$$reportNull$$$0(int var0) {
      throw new IllegalStateException(String.format("@NotNull method %s.%s must not return null", "org/jetbrains/tfsIntegration/core/tfs/TfsRevisionNumber", "asString"));
   }
}
