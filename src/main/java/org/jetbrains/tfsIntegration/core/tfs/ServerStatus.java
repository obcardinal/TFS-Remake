package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.openapi.vcs.FilePath;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ExtendedItem;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.PendingChange;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public abstract class ServerStatus {
   public final int localVer;
   public final int latestVer;
   public final int itemId;
   public final boolean isDirectory;
   @Nullable
   public final String sourceItem;
   @Nullable
   public final String targetItem;

   protected ServerStatus(int localVer, int latestVer, int itemId, boolean isDirectory, String sourceItem, String targetItem) {
      this.localVer = localVer;
      this.latestVer = latestVer;
      this.itemId = itemId;
      this.isDirectory = isDirectory;
      this.sourceItem = sourceItem;
      this.targetItem = targetItem;
   }

   protected ServerStatus(@NotNull PendingChange pendingChange) {
      this(requirePendingChange(pendingChange).getVer(), pendingChange.getVer(), pendingChange.getItemid(), pendingChange.getType() == ItemType.Folder, pendingChange.getSrcitem(), pendingChange.getItem());
   }

   protected ServerStatus(@NotNull ExtendedItem extendedItem) {
      this(requireExtendedItem(extendedItem).getLver(), extendedItem.getLatest(), extendedItem.getItemid(), extendedItem.getType() == ItemType.Folder, extendedItem.getSitem(), extendedItem.getTitem());
   }

   public abstract void visitBy(@NotNull FilePath var1, boolean var2, @NotNull StatusVisitor var3) throws TfsException;

   public String toString() {
      return this.getClass().getName().substring(this.getClass().getName().lastIndexOf("$") + 1);
   }

   @NotNull
   private static PendingChange requirePendingChange(@NotNull PendingChange pendingChange) {
      if (pendingChange == null) {
         $$$reportNull$$$0(0);
      }

      return pendingChange;
   }

   @NotNull
   private static ExtendedItem requireExtendedItem(@NotNull ExtendedItem extendedItem) {
      if (extendedItem == null) {
         $$$reportNull$$$0(1);
      }

      return extendedItem;
   }

   // $FF: synthetic method
   private static void $$$reportNull$$$0(int var0) {
      Object[] var10001 = new Object[3];
      switch(var0) {
      case 0:
      default:
         var10001[0] = "pendingChange";
         break;
      case 1:
         var10001[0] = "extendedItem";
      }

      var10001[1] = "org/jetbrains/tfsIntegration/core/tfs/ServerStatus";
      var10001[2] = "<init>";
      throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", var10001));
   }

   public static class Undeleted extends ServerStatus {
      protected Undeleted(@NotNull PendingChange pendingChange) {
         super(requirePendingChange(pendingChange));
      }

      public Undeleted(@NotNull ExtendedItem item) {
         super(requireItem(item));
      }

      @NotNull
      private static PendingChange requirePendingChange(@NotNull PendingChange pendingChange) {
         if (pendingChange == null) {
            $$$reportNull$$$0(0);
         }

         return pendingChange;
      }

      @NotNull
      private static ExtendedItem requireItem(@NotNull ExtendedItem item) {
         if (item == null) {
            $$$reportNull$$$0(1);
         }

         return item;
      }

      public void visitBy(@NotNull FilePath localPath, boolean localItemExists, @NotNull StatusVisitor statusVisitor) throws TfsException {
         if (localPath == null) {
            $$$reportNull$$$0(2);
         }

         if (statusVisitor == null) {
            $$$reportNull$$$0(3);
         }

         statusVisitor.undeleted(localPath, localItemExists, this);
      }

      // $FF: synthetic method
      private static void $$$reportNull$$$0(int var0) {
         Object[] var10001 = new Object[3];
         switch(var0) {
         case 0:
         default:
            var10001[0] = "pendingChange";
            break;
         case 1:
            var10001[0] = "item";
            break;
         case 2:
            var10001[0] = "localPath";
            break;
         case 3:
            var10001[0] = "statusVisitor";
         }

         var10001[1] = "org/jetbrains/tfsIntegration/core/tfs/ServerStatus$Undeleted";
         switch(var0) {
         case 0:
         case 1:
         default:
            var10001[2] = "<init>";
            break;
         case 2:
         case 3:
            var10001[2] = "visitBy";
         }

         throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", var10001));
      }
   }

   public static class RenamedCheckedOut extends ServerStatus {
      protected RenamedCheckedOut(@NotNull PendingChange pendingChange) {
         super(requirePendingChange(pendingChange));
      }

      public RenamedCheckedOut(@NotNull ExtendedItem item) {
         super(requireItem(item));
      }

      @NotNull
      private static PendingChange requirePendingChange(@NotNull PendingChange pendingChange) {
         if (pendingChange == null) {
            $$$reportNull$$$0(0);
         }

         return pendingChange;
      }

      @NotNull
      private static ExtendedItem requireItem(@NotNull ExtendedItem item) {
         if (item == null) {
            $$$reportNull$$$0(1);
         }

         return item;
      }

      public void visitBy(@NotNull FilePath localPath, boolean localItemExists, @NotNull StatusVisitor statusVisitor) throws TfsException {
         if (localPath == null) {
            $$$reportNull$$$0(2);
         }

         if (statusVisitor == null) {
            $$$reportNull$$$0(3);
         }

         statusVisitor.renamedCheckedOut(localPath, localItemExists, this);
      }

      // $FF: synthetic method
      private static void $$$reportNull$$$0(int var0) {
         Object[] var10001 = new Object[3];
         switch(var0) {
         case 0:
         default:
            var10001[0] = "pendingChange";
            break;
         case 1:
            var10001[0] = "item";
            break;
         case 2:
            var10001[0] = "localPath";
            break;
         case 3:
            var10001[0] = "statusVisitor";
         }

         var10001[1] = "org/jetbrains/tfsIntegration/core/tfs/ServerStatus$RenamedCheckedOut";
         switch(var0) {
         case 0:
         case 1:
         default:
            var10001[2] = "<init>";
            break;
         case 2:
         case 3:
            var10001[2] = "visitBy";
         }

         throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", var10001));
      }
   }

   public static class Renamed extends ServerStatus {
      protected Renamed(@NotNull PendingChange pendingChange) {
         super(requirePendingChange(pendingChange));
      }

      public Renamed(@NotNull ExtendedItem item) {
         super(requireItem(item));
      }

      @NotNull
      private static PendingChange requirePendingChange(@NotNull PendingChange pendingChange) {
         if (pendingChange == null) {
            $$$reportNull$$$0(0);
         }

         return pendingChange;
      }

      @NotNull
      private static ExtendedItem requireItem(@NotNull ExtendedItem item) {
         if (item == null) {
            $$$reportNull$$$0(1);
         }

         return item;
      }

      public void visitBy(@NotNull FilePath localPath, boolean localItemExists, @NotNull StatusVisitor statusVisitor) throws TfsException {
         if (localPath == null) {
            $$$reportNull$$$0(2);
         }

         if (statusVisitor == null) {
            $$$reportNull$$$0(3);
         }

         statusVisitor.renamed(localPath, localItemExists, this);
      }

      // $FF: synthetic method
      private static void $$$reportNull$$$0(int var0) {
         Object[] var10001 = new Object[3];
         switch(var0) {
         case 0:
         default:
            var10001[0] = "pendingChange";
            break;
         case 1:
            var10001[0] = "item";
            break;
         case 2:
            var10001[0] = "localPath";
            break;
         case 3:
            var10001[0] = "statusVisitor";
         }

         var10001[1] = "org/jetbrains/tfsIntegration/core/tfs/ServerStatus$Renamed";
         switch(var0) {
         case 0:
         case 1:
         default:
            var10001[2] = "<init>";
            break;
         case 2:
         case 3:
            var10001[2] = "visitBy";
         }

         throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", var10001));
      }
   }

   public static class UpToDate extends ServerStatus {
      protected UpToDate(@NotNull ExtendedItem extendedItem) {
         super(requireExtendedItem(extendedItem));
      }

      @NotNull
      private static ExtendedItem requireExtendedItem(@NotNull ExtendedItem extendedItem) {
         if (extendedItem == null) {
            $$$reportNull$$$0(0);
         }

         return extendedItem;
      }

      public void visitBy(@NotNull FilePath localPath, boolean localItemExists, @NotNull StatusVisitor statusVisitor) throws TfsException {
         if (localPath == null) {
            $$$reportNull$$$0(1);
         }

         if (statusVisitor == null) {
            $$$reportNull$$$0(2);
         }

         statusVisitor.upToDate(localPath, localItemExists, this);
      }

      // $FF: synthetic method
      private static void $$$reportNull$$$0(int var0) {
         Object[] var10001 = new Object[3];
         switch(var0) {
         case 0:
         default:
            var10001[0] = "extendedItem";
            break;
         case 1:
            var10001[0] = "localPath";
            break;
         case 2:
            var10001[0] = "statusVisitor";
         }

         var10001[1] = "org/jetbrains/tfsIntegration/core/tfs/ServerStatus$UpToDate";
         switch(var0) {
         case 0:
         default:
            var10001[2] = "<init>";
            break;
         case 1:
         case 2:
            var10001[2] = "visitBy";
         }

         throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", var10001));
      }
   }

   public static class OutOfDate extends ServerStatus {
      protected OutOfDate(@NotNull ExtendedItem extendedItem) {
         super(requireExtendedItem(extendedItem));
      }

      @NotNull
      private static ExtendedItem requireExtendedItem(@NotNull ExtendedItem extendedItem) {
         if (extendedItem == null) {
            $$$reportNull$$$0(0);
         }

         return extendedItem;
      }

      public void visitBy(@NotNull FilePath localPath, boolean localItemExists, @NotNull StatusVisitor statusVisitor) throws TfsException {
         if (localPath == null) {
            $$$reportNull$$$0(1);
         }

         if (statusVisitor == null) {
            $$$reportNull$$$0(2);
         }

         statusVisitor.outOfDate(localPath, localItemExists, this);
      }

      // $FF: synthetic method
      private static void $$$reportNull$$$0(int var0) {
         Object[] var10001 = new Object[3];
         switch(var0) {
         case 0:
         default:
            var10001[0] = "extendedItem";
            break;
         case 1:
            var10001[0] = "localPath";
            break;
         case 2:
            var10001[0] = "statusVisitor";
         }

         var10001[1] = "org/jetbrains/tfsIntegration/core/tfs/ServerStatus$OutOfDate";
         switch(var0) {
         case 0:
         default:
            var10001[2] = "<init>";
            break;
         case 1:
         case 2:
            var10001[2] = "visitBy";
         }

         throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", var10001));
      }
   }

   public static class ScheduledForDeletion extends ServerStatus {
      protected ScheduledForDeletion(@NotNull PendingChange pendingChange) {
         super(requirePendingChange(pendingChange));
      }

      public ScheduledForDeletion(@NotNull ExtendedItem item) {
         super(requireItem(item));
      }

      @NotNull
      private static PendingChange requirePendingChange(@NotNull PendingChange pendingChange) {
         if (pendingChange == null) {
            $$$reportNull$$$0(0);
         }

         return pendingChange;
      }

      @NotNull
      private static ExtendedItem requireItem(@NotNull ExtendedItem item) {
         if (item == null) {
            $$$reportNull$$$0(1);
         }

         return item;
      }

      public void visitBy(@NotNull FilePath localPath, boolean localItemExists, @NotNull StatusVisitor statusVisitor) throws TfsException {
         if (localPath == null) {
            $$$reportNull$$$0(2);
         }

         if (statusVisitor == null) {
            $$$reportNull$$$0(3);
         }

         statusVisitor.scheduledForDeletion(localPath, localItemExists, this);
      }

      // $FF: synthetic method
      private static void $$$reportNull$$$0(int var0) {
         Object[] var10001 = new Object[3];
         switch(var0) {
         case 0:
         default:
            var10001[0] = "pendingChange";
            break;
         case 1:
            var10001[0] = "item";
            break;
         case 2:
            var10001[0] = "localPath";
            break;
         case 3:
            var10001[0] = "statusVisitor";
         }

         var10001[1] = "org/jetbrains/tfsIntegration/core/tfs/ServerStatus$ScheduledForDeletion";
         switch(var0) {
         case 0:
         case 1:
         default:
            var10001[2] = "<init>";
            break;
         case 2:
         case 3:
            var10001[2] = "visitBy";
         }

         throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", var10001));
      }
   }

   public static class ScheduledForAddition extends ServerStatus {
      protected ScheduledForAddition(@NotNull PendingChange pendingChange) {
         super(requirePendingChange(pendingChange));
      }

      protected ScheduledForAddition(@NotNull ExtendedItem extendedItem) {
         super(requireExtendedItem(extendedItem));
      }

      @NotNull
      private static PendingChange requirePendingChange(@NotNull PendingChange pendingChange) {
         if (pendingChange == null) {
            $$$reportNull$$$0(0);
         }

         return pendingChange;
      }

      @NotNull
      private static ExtendedItem requireExtendedItem(@NotNull ExtendedItem extendedItem) {
         if (extendedItem == null) {
            $$$reportNull$$$0(1);
         }

         return extendedItem;
      }

      public void visitBy(@NotNull FilePath localPath, boolean localItemExists, @NotNull StatusVisitor statusVisitor) throws TfsException {
         if (localPath == null) {
            $$$reportNull$$$0(2);
         }

         if (statusVisitor == null) {
            $$$reportNull$$$0(3);
         }

         statusVisitor.scheduledForAddition(localPath, localItemExists, this);
      }

      // $FF: synthetic method
      private static void $$$reportNull$$$0(int var0) {
         Object[] var10001 = new Object[3];
         switch(var0) {
         case 0:
         default:
            var10001[0] = "pendingChange";
            break;
         case 1:
            var10001[0] = "extendedItem";
            break;
         case 2:
            var10001[0] = "localPath";
            break;
         case 3:
            var10001[0] = "statusVisitor";
         }

         var10001[1] = "org/jetbrains/tfsIntegration/core/tfs/ServerStatus$ScheduledForAddition";
         switch(var0) {
         case 0:
         case 1:
         default:
            var10001[2] = "<init>";
            break;
         case 2:
         case 3:
            var10001[2] = "visitBy";
         }

         throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", var10001));
      }
   }

   public static class LocalPendingAdd extends ServerStatus {
      public LocalPendingAdd(@NotNull String targetItem, boolean directory) {
         super(Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, directory, (String)null, requireTargetItem(targetItem));
      }

      @NotNull
      private static String requireTargetItem(@NotNull String targetItem) {
         if (targetItem == null) {
            $$$reportNull$$$0(0);
         }

         return targetItem;
      }

      public void visitBy(@NotNull FilePath localPath, boolean localItemExists, @NotNull StatusVisitor statusVisitor) throws TfsException {
         if (localPath == null) {
            $$$reportNull$$$0(1);
         }

         if (statusVisitor == null) {
            $$$reportNull$$$0(2);
         }

         statusVisitor.scheduledForAddition(localPath, localItemExists, this);
      }

      private static void $$$reportNull$$$0(int var0) {
         Object[] var10001 = new Object[3];
         switch(var0) {
         case 0:
         default:
            var10001[0] = "targetItem";
            break;
         case 1:
            var10001[0] = "localPath";
            break;
         case 2:
            var10001[0] = "statusVisitor";
         }

         var10001[1] = "org/jetbrains/tfsIntegration/core/tfs/ServerStatus$LocalPendingAdd";
         switch(var0) {
         case 0:
         default:
            var10001[2] = "<init>";
            break;
         case 1:
         case 2:
            var10001[2] = "visitBy";
         }

         throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", var10001));
      }
   }

   public static class LocalPendingRemove extends ServerStatus {
      public LocalPendingRemove(@NotNull String targetItem, int localVer, int itemId, boolean directory) {
         super(localVer, localVer, itemId, directory, (String)null, requireTargetItem(targetItem));
      }

      @NotNull
      private static String requireTargetItem(@NotNull String targetItem) {
         if (targetItem == null) {
            $$$reportNull$$$0(0);
         }

         return targetItem;
      }

      public void visitBy(@NotNull FilePath localPath, boolean localItemExists, @NotNull StatusVisitor statusVisitor) throws TfsException {
         if (localPath == null) {
            $$$reportNull$$$0(1);
         }

         if (statusVisitor == null) {
            $$$reportNull$$$0(2);
         }

         statusVisitor.unversioned(localPath, localItemExists, this);
      }

      private static void $$$reportNull$$$0(int var0) {
         Object[] var10001 = new Object[3];
         switch(var0) {
         case 0:
         default:
            var10001[0] = "targetItem";
            break;
         case 1:
            var10001[0] = "localPath";
            break;
         case 2:
            var10001[0] = "statusVisitor";
         }

         var10001[1] = "org/jetbrains/tfsIntegration/core/tfs/ServerStatus$LocalPendingRemove";
         switch(var0) {
         case 0:
         default:
            var10001[2] = "<init>";
            break;
         case 1:
         case 2:
            var10001[2] = "visitBy";
         }

         throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", var10001));
      }
   }

   public static class LocalPendingDelete extends ServerStatus {
      public LocalPendingDelete(@NotNull String targetItem, int localVer, int itemId, boolean directory) {
         super(localVer, localVer, itemId, directory, (String)null, requireTargetItem(targetItem));
      }

      @NotNull
      private static String requireTargetItem(@NotNull String targetItem) {
         if (targetItem == null) {
            $$$reportNull$$$0(0);
         }

         return targetItem;
      }

      public void visitBy(@NotNull FilePath localPath, boolean localItemExists, @NotNull StatusVisitor statusVisitor) throws TfsException {
         if (localPath == null) {
            $$$reportNull$$$0(1);
         }

         if (statusVisitor == null) {
            $$$reportNull$$$0(2);
         }

         statusVisitor.scheduledForDeletion(localPath, localItemExists, this);
      }

      private static void $$$reportNull$$$0(int var0) {
         Object[] var10001 = new Object[3];
         switch(var0) {
         case 0:
         default:
            var10001[0] = "targetItem";
            break;
         case 1:
            var10001[0] = "localPath";
            break;
         case 2:
            var10001[0] = "statusVisitor";
         }

         var10001[1] = "org/jetbrains/tfsIntegration/core/tfs/ServerStatus$LocalPendingDelete";
         switch(var0) {
         case 0:
         default:
            var10001[2] = "<init>";
            break;
         case 1:
         case 2:
            var10001[2] = "visitBy";
         }

         throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", var10001));
      }
   }

   public static class CheckedOutForEdit extends ServerStatus {
      protected CheckedOutForEdit(@NotNull PendingChange pendingChange) {
         super(requirePendingChange(pendingChange));
      }

      public CheckedOutForEdit(@NotNull ExtendedItem item) {
         super(requireItem(item));
      }

      @NotNull
      private static PendingChange requirePendingChange(@NotNull PendingChange pendingChange) {
         if (pendingChange == null) {
            $$$reportNull$$$0(0);
         }

         return pendingChange;
      }

      @NotNull
      private static ExtendedItem requireItem(@NotNull ExtendedItem item) {
         if (item == null) {
            $$$reportNull$$$0(1);
         }

         return item;
      }

      public void visitBy(@NotNull FilePath localPath, boolean localItemExists, @NotNull StatusVisitor statusVisitor) throws TfsException {
         if (localPath == null) {
            $$$reportNull$$$0(2);
         }

         if (statusVisitor == null) {
            $$$reportNull$$$0(3);
         }

         statusVisitor.checkedOutForEdit(localPath, localItemExists, this);
      }

      // $FF: synthetic method
      private static void $$$reportNull$$$0(int var0) {
         Object[] var10001 = new Object[3];
         switch(var0) {
         case 0:
         default:
            var10001[0] = "pendingChange";
            break;
         case 1:
            var10001[0] = "item";
            break;
         case 2:
            var10001[0] = "localPath";
            break;
         case 3:
            var10001[0] = "statusVisitor";
         }

         var10001[1] = "org/jetbrains/tfsIntegration/core/tfs/ServerStatus$CheckedOutForEdit";
         switch(var0) {
         case 0:
         case 1:
         default:
            var10001[2] = "<init>";
            break;
         case 2:
         case 3:
            var10001[2] = "visitBy";
         }

         throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", var10001));
      }
   }

   public static class Unversioned extends ServerStatus {
      public static final ServerStatus INSTANCE = new ServerStatus.Unversioned();

      private Unversioned() {
         super(0, 0, 0, false, (String)null, (String)null);
      }

      public void visitBy(@NotNull FilePath localPath, boolean localItemExists, @NotNull StatusVisitor statusVisitor) throws TfsException {
         if (localPath == null) {
            $$$reportNull$$$0(0);
         }

         if (statusVisitor == null) {
            $$$reportNull$$$0(1);
         }

         statusVisitor.unversioned(localPath, localItemExists, this);
      }

      // $FF: synthetic method
      private static void $$$reportNull$$$0(int var0) {
         Object[] var10001 = new Object[3];
         switch(var0) {
         case 0:
         default:
            var10001[0] = "localPath";
            break;
         case 1:
            var10001[0] = "statusVisitor";
         }

         var10001[1] = "org/jetbrains/tfsIntegration/core/tfs/ServerStatus$Unversioned";
         var10001[2] = "visitBy";
         throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", var10001));
      }
   }
}
