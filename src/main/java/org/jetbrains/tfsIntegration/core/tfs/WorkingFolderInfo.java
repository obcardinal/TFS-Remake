package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.openapi.util.text.StringUtil;
import com.intellij.openapi.vcs.FilePath;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class WorkingFolderInfo {
   @NotNull
   private FilePath myLocalPath;
   @NotNull
   private String myServerPath;
   @NotNull
   private WorkingFolderInfo.Status myStatus;

   public WorkingFolderInfo(FilePath localPath) {
      this(WorkingFolderInfo.Status.Active, localPath, "");
   }

   public WorkingFolderInfo(@NotNull WorkingFolderInfo.Status status, @NotNull FilePath localPath, @NotNull String serverPath) {
      if (status == null) {
         $$$reportNull$$$0(0);
      }

      if (localPath == null) {
         $$$reportNull$$$0(1);
      }

      if (serverPath == null) {
         $$$reportNull$$$0(2);
      }

      this.myStatus = status;
      this.myLocalPath = localPath;
      this.myServerPath = serverPath;
   }

   @NotNull
   public FilePath getLocalPath() {
      FilePath var10000 = this.myLocalPath;
      if (this.myLocalPath == null) {
         $$$reportNull$$$0(3);
      }

      return var10000;
   }

   @NotNull
   public String getServerPath() {
      String var10000 = this.myServerPath;
      if (this.myServerPath == null) {
         $$$reportNull$$$0(4);
      }

      return var10000;
   }

   @NotNull
   public WorkingFolderInfo.Status getStatus() {
      WorkingFolderInfo.Status var10000 = this.myStatus;
      if (this.myStatus == null) {
         $$$reportNull$$$0(5);
      }

      return var10000;
   }

   public void setStatus(@NotNull WorkingFolderInfo.Status status) {
      if (status == null) {
         $$$reportNull$$$0(6);
      }

      this.myStatus = status;
   }

   public void setServerPath(@NotNull String serverPath) {
      if (serverPath == null) {
         $$$reportNull$$$0(7);
      }

      this.myServerPath = serverPath;
   }

   public void setLocalPath(@NotNull FilePath localPath) {
      if (localPath == null) {
         $$$reportNull$$$0(8);
      }

      this.myLocalPath = localPath;
   }

   public WorkingFolderInfo getCopy() {
      return new WorkingFolderInfo(this.myStatus, this.myLocalPath, this.myServerPath);
   }

   @Nullable
   String getServerPathByLocalPath(@NotNull FilePath localPath) {
      if (localPath == null) {
         $$$reportNull$$$0(9);
      }

      return !StringUtil.isEmpty(this.getServerPath()) && localPath.isUnder(this.getLocalPath(), false) ? VersionControlPath.getCombinedServerPath(this.getLocalPath(), this.getServerPath(), localPath) : null;
   }

   @Nullable
   public FilePath getLocalPathByServerPath(String serverPath, boolean isDirectory) {
      return !StringUtil.isEmpty(this.getServerPath()) && VersionControlPath.isUnder(this.getServerPath(), serverPath) ? VersionControlPath.getCombinedLocalPath(this.getLocalPath(), this.getServerPath(), serverPath, isDirectory) : null;
   }

   // $FF: synthetic method
   private static void $$$reportNull$$$0(int var0) {
      String var10000;
      switch(var0) {
      case 0:
      case 1:
      case 2:
      case 6:
      case 7:
      case 8:
      case 9:
      default:
         var10000 = "Argument for @NotNull parameter '%s' of %s.%s must not be null";
         break;
      case 3:
      case 4:
      case 5:
         var10000 = "@NotNull method %s.%s must not return null";
      }

      byte var10001;
      switch(var0) {
      case 0:
      case 1:
      case 2:
      case 6:
      case 7:
      case 8:
      case 9:
      default:
         var10001 = 3;
         break;
      case 3:
      case 4:
      case 5:
         var10001 = 2;
      }

      Object[] var2 = new Object[var10001];
      switch(var0) {
      case 0:
      case 6:
      default:
         var2[0] = "status";
         break;
      case 1:
      case 8:
      case 9:
         var2[0] = "localPath";
         break;
      case 2:
      case 7:
         var2[0] = "serverPath";
         break;
      case 3:
      case 4:
      case 5:
         var2[0] = "org/jetbrains/tfsIntegration/core/tfs/WorkingFolderInfo";
      }

      switch(var0) {
      case 0:
      case 1:
      case 2:
      case 6:
      case 7:
      case 8:
      case 9:
      default:
         var2[1] = "org/jetbrains/tfsIntegration/core/tfs/WorkingFolderInfo";
         break;
      case 3:
         var2[1] = "getLocalPath";
         break;
      case 4:
         var2[1] = "getServerPath";
         break;
      case 5:
         var2[1] = "getStatus";
      }

      switch(var0) {
      case 0:
      case 1:
      case 2:
      default:
         var2[2] = "<init>";
      case 3:
      case 4:
      case 5:
         break;
      case 6:
         var2[2] = "setStatus";
         break;
      case 7:
         var2[2] = "setServerPath";
         break;
      case 8:
         var2[2] = "setLocalPath";
         break;
      case 9:
         var2[2] = "getServerPathByLocalPath";
      }

      var10000 = String.format(var10000, var2);
      RuntimeException var1;
      switch(var0) {
      case 0:
      case 1:
      case 2:
      case 6:
      case 7:
      case 8:
      case 9:
      default:
         var1 = new IllegalArgumentException(var10000);
         break;
      case 3:
      case 4:
      case 5:
         var1 = new IllegalStateException(var10000);
      }

      throw var1;
   }

   public static enum Status {
      Active,
      Cloaked;
   }
}
