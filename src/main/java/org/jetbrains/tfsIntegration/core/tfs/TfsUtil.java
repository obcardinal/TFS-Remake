package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.notification.NotificationGroup;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.MessageType;
import com.intellij.openapi.util.ClassLoaderUtil;
import com.intellij.openapi.util.Pair;
import com.intellij.openapi.util.ThrowableComputable;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.history.VcsRevisionNumber;
import com.intellij.openapi.wm.ToolWindowId;
import com.intellij.util.ArrayUtilRt;
import com.intellij.util.ThrowableConsumer;
import com.intellij.util.ThrowableRunnable;
import com.intellij.util.UriUtil;
import com.intellij.util.io.URLUtil;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ArrayOfString;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.DeletedState;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ExtendedItem;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Failure;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.RecursionType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.SeverityType;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collection;
import java.util.GregorianCalendar;
import java.util.Iterator;
import java.util.List;
import java.util.TimeZone;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.revision.TFSContentRevision;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class TfsUtil {
   private static final NotificationGroup NOTIFICATION_GROUP;

   @Nullable
   public static Pair getWorkspaceAndExtendedItem(FilePath localPath, Object projectOrComponent, String progressTitle) throws TfsException {
      Collection workspaces;
      TfsException workspaceLookupException = null;
      try {
         workspaces = Workstation.getInstance().findWorkspaces(localPath, false, projectOrComponent);
      } catch (ProcessCanceledException e) {
         throw e;
      } catch (TfsException e) {
         workspaces = java.util.Collections.emptyList();
         workspaceLookupException = e;
      } catch (RuntimeException e) {
         workspaces = java.util.Collections.emptyList();
      } catch (LinkageError e) {
         workspaces = java.util.Collections.emptyList();
      }
      if (workspaces.isEmpty()) {
         if (projectOrComponent instanceof Project) {
            RestTfvcExplicitWorkspaceMappingProvider.ExplicitMapping explicitMapping =
                RestTfvcExplicitWorkspaceMappingProvider.findMapping((Project)projectOrComponent, localPath, false);
            if (explicitMapping != null) {
               WorkspaceInfo workspace = explicitMapping.getWorkspace();
               ExtendedItem item = workspace.getServer().getVCS().getExtendedItem(
                   workspace.getName(),
                   workspace.getOwnerName(),
                   explicitMapping.getLocalPath(),
                   RecursionType.None,
                   DeletedState.Any,
                   projectOrComponent,
                   progressTitle);
               return Pair.create(workspace, item);
            }
         }
         if (workspaceLookupException != null) {
            throw workspaceLookupException;
         }
         return null;
      } else {
         WorkspaceInfo workspace = (WorkspaceInfo)workspaces.iterator().next();
         ExtendedItem item = workspace.getServer().getVCS().getExtendedItem(workspace.getName(), workspace.getOwnerName(), localPath, RecursionType.None, DeletedState.Any, projectOrComponent, progressTitle);
         return Pair.create(workspace, item);
      }
   }

   public static VcsRevisionNumber getCurrentRevisionNumber(FilePath path, Object projectOrComponent, String progressTitle) {
      try {
         Pair workspaceAndItem = getWorkspaceAndExtendedItem(path, projectOrComponent, progressTitle);
         return workspaceAndItem != null && workspaceAndItem.second != null ? getCurrentRevisionNumber((ExtendedItem)workspaceAndItem.second) : VcsRevisionNumber.NULL;
      } catch (TfsException var4) {
         return VcsRevisionNumber.NULL;
      }
   }

   @Nullable
   public static TFSContentRevision getCurrentRevision(Project project, FilePath path, String progressTitle) throws TfsException {
      Pair workspaceAndItem = getWorkspaceAndExtendedItem(path, project, progressTitle);
      return workspaceAndItem != null && workspaceAndItem.second != null ? TFSContentRevision.create(project, (WorkspaceInfo)workspaceAndItem.first, ((ExtendedItem)workspaceAndItem.second).getLver(), ((ExtendedItem)workspaceAndItem.second).getItemid()) : null;
   }

   public static VcsRevisionNumber getCurrentRevisionNumber(@NotNull ExtendedItem item) {
      if (item == null) {
         $$$reportNull$$$0(0);
      }

      return (VcsRevisionNumber)(item.getLver() != Integer.MIN_VALUE ? new TfsRevisionNumber(item.getLver(), item.getItemid()) : VcsRevisionNumber.NULL);
   }

   public static VcsException collectExceptions(Collection exceptions) {
      if (exceptions.isEmpty()) {
         throw new IllegalArgumentException("No exceptions to collect");
      } else if (exceptions.size() == 1) {
         return (VcsException)exceptions.iterator().next();
      } else {
         StringBuilder s = new StringBuilder();

         VcsException exception;
         for(Iterator var2 = exceptions.iterator(); var2.hasNext(); s.append(exception.getMessage())) {
            exception = (VcsException)var2.next();
            if (s.length() > 0) {
               s.append("\n");
            }
         }

         return new VcsException(s.toString());
      }
   }

   public static List getLocalPaths(List paths) {
      List localPaths = new ArrayList(paths.size());
      Iterator var2 = paths.iterator();

      while(var2.hasNext()) {
         ItemPath path = (ItemPath)var2.next();
         localPaths.add(path.getLocalPath());
      }

      return localPaths;
   }

   public static Calendar getZeroCalendar() {
      Calendar calendar = new GregorianCalendar(TimeZone.getTimeZone("GMT"));
      calendar.clear();
      calendar.set(1, 0, 1, 0, 0, 0);
      return calendar;
   }

   public static List getVcsExceptions(Collection failures) {
      List exceptions = new ArrayList();
      Iterator var2 = failures.iterator();

      while(var2.hasNext()) {
         Failure failure = (Failure)var2.next();
         if (failure.getSev() != SeverityType.Warning) {
            exceptions.add(new VcsException(failure.getMessage()));
         }
      }

      return exceptions;
   }

   public static String getNameWithoutDomain(String qualifiedName) {
      int slashIndex = qualifiedName.indexOf(92);
      return slashIndex > -1 && slashIndex < qualifiedName.length() - 1 ? qualifiedName.substring(slashIndex + 1) : qualifiedName;
   }

   @Nullable
	   public static URI getUrl(String uriText, boolean complainOnPath, boolean trimPath) {
	      try {
	         String text = uriText == null ? "" : uriText.trim();
	         int i = text.indexOf("://");
	         URI uri = (i == -1 ? new URI("http://" + text) : new URI(text)).normalize();

	         if (StringUtil.isEmpty(uri.getHost())) {
	            return null;
         } else if (uri.getUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            return null;
         } else {
            int port = uri.getPort();
            if (port > 65535) {
               return null;
            } else if (complainOnPath && uri.getPath() != null && !uri.getPath().isEmpty() && !"/".equals(uri.getPath())) {
               return null;
            } else {
               return trimPath ? new URI(uri.getScheme(), (String)null, uri.getHost(), uri.getPort(), "/", (String)null, (String)null) : uri;
            }
         }
      } catch (URISyntaxException var6) {
         return null;
      }
   }

   public static void showBalloon(Project project, MessageType messageType, String messageHtml) {
      NOTIFICATION_GROUP.createNotification(messageHtml, messageType).notify(project);
   }

   public static String getPresentableUri(URI uri) {
      return URLUtil.decode(uri.toString());
   }

   public static String getQualifiedUsername(String domain, String userName) {
      return domain + "\\" + userName;
   }

   public static void consumeInParts(List items, int maxPartSize, ThrowableConsumer consumer) throws Throwable {
      for(int group = 0; group <= items.size() / maxPartSize; ++group) {
         List subList = items.subList(group * maxPartSize, Math.min((group + 1) * maxPartSize, items.size()));
         if (!subList.isEmpty()) {
            consumer.consume(subList);
         }
      }

   }

   public static String appendPath(URI serverUri, String path) {
      path = StringUtil.trimStart(path, "/");
      return UriUtil.trimTrailingSlashes(serverUri.toString()) + "/" + path.replace(" ", "%20");
   }

   public static Object forcePluginClassLoader(@NotNull ThrowableComputable computable) throws Throwable {
      if (computable == null) {
         $$$reportNull$$$0(1);
      }

      return ClassLoaderUtil.computeWithClassLoader((ClassLoader)null, computable);
   }

   public static void forcePluginClassLoader(@NotNull ThrowableRunnable runnable) throws Throwable {
      if (runnable == null) {
         $$$reportNull$$$0(2);
      }

      ClassLoaderUtil.runWithClassLoader((ClassLoader)null, runnable);
   }

   @Contract(
      pure = true,
      value = "null -> null; !null -> !null"
   )
   public static ArrayOfString toArrayOfString(@Nullable Collection values) {
      ArrayOfString result = null;
      if (values != null) {
         result = new ArrayOfString();
         result.setString(ArrayUtilRt.toStringArray(values));
      }

      return result;
   }

   static {
      NOTIFICATION_GROUP = NotificationGroup.toolWindowGroup("TFS", ToolWindowId.VCS);
   }

   // $FF: synthetic method
   private static void $$$reportNull$$$0(int var0) {
      Object[] var10001 = new Object[3];
      switch(var0) {
      case 0:
      default:
         var10001[0] = "item";
         break;
      case 1:
         var10001[0] = "computable";
         break;
      case 2:
         var10001[0] = "runnable";
      }

      var10001[1] = "org/jetbrains/tfsIntegration/core/tfs/TfsUtil";
      switch(var0) {
      case 0:
      default:
         var10001[2] = "getCurrentRevisionNumber";
         break;
      case 1:
      case 2:
         var10001[2] = "forcePluginClassLoader";
      }

      throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", var10001));
   }
}
