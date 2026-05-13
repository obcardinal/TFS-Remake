package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.util.Condition;
import com.intellij.openapi.util.JDOMUtil;
import com.intellij.openapi.util.Ref;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.util.Function;
import com.intellij.util.Functions;
import com.intellij.util.ThrowableRunnable;
import com.intellij.util.containers.ContainerUtil;
import java.io.BufferedReader;
import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import javax.xml.parsers.SAXParserFactory;
import org.apache.axis2.databinding.utils.ConverterUtil;
import org.jdom.Element;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.config.TfsServerConnectionHelper;
import org.jetbrains.tfsIntegration.core.TfsSdkManager;
import org.jetbrains.tfsIntegration.core.configuration.TFSConfigurationManager;
import org.jetbrains.tfsIntegration.core.configuration.TFSConfigurationManagerCompat;
import org.jetbrains.tfsIntegration.exceptions.DuplicateMappingException;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.exceptions.WorkspaceHasNoMappingException;
import org.xml.sax.InputSource;

public class Workstation {
   public static boolean PRESERVE_CONFIG_FILE = false;
   private static final Logger LOG = Logger.getInstance(Workstation.class.getName());
   @NotNull
   private final List<ServerInfo> myServerInfos;
   @Nullable
   private Ref<FilePath> myDuplicateMappedPath;
   private static String ourComputerName;
   private static boolean ourCacheUnavailableLogged;

   private Workstation() {
      this(loadCache());
   }

   private Workstation(@NotNull List<ServerInfo> serverInfos) {
      this.myServerInfos = serverInfos;
   }

   @NotNull
   public static Workstation getInstance() {
      Workstation var10000 = Workstation.WorkstationHolder.ourInstance;
      if (var10000 == null) {
         $$$reportNull$$$0(0);
      }

      return var10000;
   }

   @NotNull
   public List<ServerInfo> getServers() {
      List var10000 = Collections.unmodifiableList(this.myServerInfos);
      if (var10000 == null) {
         $$$reportNull$$$0(1);
      }

      return var10000;
   }

   @Nullable
   public ServerInfo getServer(@NotNull URI uri) {
      if (uri == null) {
         $$$reportNull$$$0(2);
      }

      return (ServerInfo)ContainerUtil.find(this.getServers(), (serverInfo) -> {
         return serverInfo.getUri().equals(uri);
      });
   }

   @Nullable
   public WorkspaceInfo findWorkspaceCached(@NotNull URI serverUri, @NotNull String workspaceName, @Nullable String ownerName) {
      if (serverUri == null) {
         throw new IllegalArgumentException("serverUri must not be null");
      }
      if (workspaceName == null) {
         throw new IllegalArgumentException("workspaceName must not be null");
      }

      ServerInfo server = this.getServer(serverUri);
      if (server == null) {
         return null;
      }

      Iterator iterator = server.getWorkspaces().iterator();
      while(iterator.hasNext()) {
         WorkspaceInfo workspace = (WorkspaceInfo)iterator.next();
         String cachedName = workspace.getName();
         boolean sameWorkspace = cachedName != null && workspaceName.equalsIgnoreCase(cachedName);
         boolean sameOwner = ownerName == null || ownerName.length() == 0 || ownerName.equalsIgnoreCase(workspace.getOwnerName());
         if (sameWorkspace && sameOwner) {
            return workspace;
         }
      }

      return null;
   }

   @NotNull
   private List<WorkspaceInfo> getAllWorkspacesForCurrentOwnerAndComputer(boolean showLoginIfNoCredentials) {
      List<WorkspaceInfo> result = new ArrayList();
      Iterator var3 = this.getServers().iterator();

      while(true) {
         ProgressManager.checkCanceled();
         ServerInfo server;
         while(true) {
            ProgressManager.checkCanceled();
            if (!var3.hasNext()) {
               if (result == null) {
                  $$$reportNull$$$0(3);
               }

               return result;
            }

            server = (ServerInfo)var3.next();
            if (TFSConfigurationManagerCompat.isServerRemoved(TFSConfigurationManager.getInstance(), server.getUri())) {
               continue;
            }
            if (!showLoginIfNoCredentials || server.getQualifiedUsername() != null) {
               break;
            }

            try {
               TfsServerConnectionHelper.ensureAuthenticated((Object)null, server.getUri(), false);
               break;
            } catch (TfsException var6) {
               ;
            }
         }

         result.addAll(server.getWorkspacesForCurrentOwnerAndComputer());
      }
   }

   @NotNull
   private static List<ServerInfo> loadCache() {
      Path cacheFile = getCacheFile(true);
      if (cacheFile != null) {
         List var10000;
         try {
            WorkstationCacheReader reader = new WorkstationCacheReader();
            BufferedReader stream = Files.newBufferedReader(cacheFile);
            Throwable var3 = null;

            try {
               TfsUtil.forcePluginClassLoader(() -> {
                  createSecureSaxParserFactory().newSAXParser().parse(new InputSource(stream), reader);
               });
            } catch (Throwable var13) {
               var3 = var13;
               throw var13;
            } finally {
               if (stream != null) {
                  if (var3 != null) {
                     try {
                        stream.close();
                     } catch (Throwable var12) {
                        var3.addSuppressed(var12);
                     }
                  } else {
                     stream.close();
                  }
               }

            }

            var10000 = reader.getServers();
         } catch (Throwable var15) {
            LOG.debug("Cannot read source-owned workspace cache", var15);
            return new ArrayList();
         }

         if (var10000 == null) {
            $$$reportNull$$$0(4);
         }

         return var10000;
      } else {
         return new ArrayList();
      }
   }

   @Nullable
   private static Path getCacheFile(boolean existingOnly) {
      if (PRESERVE_CONFIG_FILE) {
         return null;
      } else {
         Path cacheFile;
         try {
            cacheFile = TfsSdkManager.getInstance().getCacheFile();
         } catch (RuntimeException | LinkageError var3) {
            logCacheUnavailable();
            return null;
         }

         return !Files.exists(cacheFile, new LinkOption[0]) && existingOnly ? null : cacheFile;
      }
   }

   private static void logCacheUnavailable() {
      if (!ourCacheUnavailableLogged) {
         ourCacheUnavailableLogged = true;
         LOG.debug("Source-owned TFS workspace cache is unavailable in standalone runtime; cache-backed workspace mappings are disabled.");
      }
   }

   private static SAXParserFactory createSecureSaxParserFactory() {
      SAXParserFactory factory = SAXParserFactory.newInstance();
      factory.setNamespaceAware(false);
      trySetFeature(factory, "http://apache.org/xml/features/disallow-doctype-decl", true);
      trySetFeature(factory, "http://xml.org/sax/features/external-general-entities", false);
      trySetFeature(factory, "http://xml.org/sax/features/external-parameter-entities", false);
      trySetFeature(factory, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
      trySetFeature(factory, "http://javax.xml.XMLConstants/feature/secure-processing", true);
      return factory;
   }

   private static void trySetFeature(SAXParserFactory factory, String feature, boolean value) {
      try {
         factory.setFeature(feature, value);
      } catch (Exception ignored) {
      }
   }

   @NotNull
   private static Workstation createInstance() {
      try {
         return new Workstation();
      } catch (RuntimeException | LinkageError var1) {
         logCacheUnavailable();
         return new Workstation(new ArrayList<ServerInfo>());
      }
   }

   void update() {
      this.invalidateDuplicateMappedPath();
      Path cacheFile = getCacheFile(false);
      if (cacheFile != null) {
         try {
            if (cacheFile.getParent() != null) {
               Files.createDirectories(cacheFile.getParent());
            }
            Element serversElement = new Element("Servers");
            Iterator var3 = this.getServers().iterator();

            while(var3.hasNext()) {
               ServerInfo serverInfo = (ServerInfo)var3.next();
               Element serverInfoElement = (new Element("ServerInfo")).setAttribute("uri", serverInfo.getUri().toString()).setAttribute("repositoryGuid", serverInfo.getGuid());
               serversElement.addContent(serverInfoElement);
               Iterator var6 = serverInfo.getWorkspaces().iterator();

               while(var6.hasNext()) {
                  WorkspaceInfo workspaceInfo = (WorkspaceInfo)var6.next();
                  Element workspaceInfoElement = (new Element("WorkspaceInfo")).setAttribute("computer", workspaceInfo.getComputer()).setAttribute("ownerName", workspaceInfo.getOwnerName()).setAttribute("LastSavedCheckinTimeStamp", ConverterUtil.convertToString(workspaceInfo.getTimestamp())).setAttribute("name", workspaceInfo.getName()).setAttribute("isLocalWorkspace", String.valueOf(workspaceInfo.isLocal())).setAttribute("options", String.valueOf(workspaceInfo.getOptions())).setAttribute("comment", StringUtil.notNullize(workspaceInfo.getComment())).setAttribute("ownerDisplayName", StringUtil.notNullize(workspaceInfo.getOwnerDisplayName()));
                  setIfNotNull(workspaceInfoElement, "securityToken", workspaceInfo.getSecurityToken());
                  addItems(workspaceInfoElement, "MappedPaths", "MappedPath", "path", workspaceInfo.getWorkingFoldersCached(), (WorkingFolderInfo folderInfo) -> {
                     return folderInfo.getLocalPath().getPresentableUrl();
                  });
                  addWorkingFolders(workspaceInfoElement, workspaceInfo.getWorkingFoldersCached());
                  addItems(workspaceInfoElement, "OwnerAliases", "OwnerAlias", "OwnerAlias", workspaceInfo.getOwnerAliases(), Functions.TO_STRING());
                  serverInfoElement.addContent(workspaceInfoElement);
               }
            }

            JDOMUtil.write((new Element("VersionControlServer")).addContent(serversElement), cacheFile);
         } catch (IOException var9) {
            LOG.debug("Cannot update workspace cache", var9);
         }
      }

   }

   private static void addWorkingFolders(@NotNull Element workspaceInfoElement, @NotNull List<WorkingFolderInfo> folders) {
      Element workingFoldersElement = new Element("WorkingFolders");
      workspaceInfoElement.addContent(workingFoldersElement);
      Iterator<WorkingFolderInfo> iterator = folders.iterator();

      while(iterator.hasNext()) {
         WorkingFolderInfo folderInfo = iterator.next();
         if (StringUtil.isEmpty(folderInfo.getServerPath())) {
            continue;
         }
         workingFoldersElement.addContent((new Element("Map"))
            .setAttribute("path", folderInfo.getServerPath())
            .setAttribute("local", folderInfo.getLocalPath().getPresentableUrl())
            .setAttribute("status", folderInfo.getStatus().name()));
      }
   }

   private static <T> void addItems(@NotNull Element parentElement, @NotNull String elementName, @NotNull String itemElementName, @NotNull String itemAttributeName, @NotNull List<T> items, @NotNull Function<T, String> valueProvider) {
      if (parentElement == null) {
         $$$reportNull$$$0(5);
      }

      if (elementName == null) {
         $$$reportNull$$$0(6);
      }

      if (itemElementName == null) {
         $$$reportNull$$$0(7);
      }

      if (itemAttributeName == null) {
         $$$reportNull$$$0(8);
      }

      if (items == null) {
         $$$reportNull$$$0(9);
      }

      if (valueProvider == null) {
         $$$reportNull$$$0(10);
      }

      Element element = new Element(elementName);
      parentElement.addContent(element);
      Iterator<T> var7 = items.iterator();

      while(var7.hasNext()) {
         T item = var7.next();
         element.addContent((new Element(itemElementName)).setAttribute(itemAttributeName, StringUtil.notNullize((String)valueProvider.fun(item))));
      }

   }

   private static void setIfNotNull(@NotNull Element element, @NotNull String attributeName, @Nullable String value) {
      if (element == null) {
         $$$reportNull$$$0(11);
      }

      if (attributeName == null) {
         $$$reportNull$$$0(12);
      }

      if (value != null) {
         element.setAttribute(attributeName, value);
      }

   }

   public void addServer(ServerInfo serverInfo) {
      this.myServerInfos.add(serverInfo);
      this.update();
   }

   public void removeServer(ServerInfo serverInfo) {
      this.myServerInfos.remove(serverInfo);
      TFSConfigurationManager.getInstance().remove(serverInfo.getUri());
      this.update();
   }

   public static synchronized String getComputerName() {
      if (ourComputerName == null) {
         ourComputerName = resolveComputerName(
            System.getenv("COMPUTERNAME"),
            System.getenv("HOSTNAME"),
            () -> InetAddress.getLocalHost().getHostName());
      }

      return ourComputerName;
   }

   static String resolveComputerName(@Nullable String computerName,
                                     @Nullable String hostName,
                                     @NotNull HostNameResolver resolver) {
      String result = normalizeComputerName(computerName);
      if (result != null) {
         return result;
      }

      result = normalizeComputerName(hostName);
      if (result != null) {
         return result;
      }

      try {
         result = normalizeComputerName(resolver.resolveHostName());
         if (result != null) {
            return result;
         }
      } catch (UnknownHostException ignored) {
      }

      return "localhost";
   }

   @Nullable
   private static String normalizeComputerName(@Nullable String hostName) {
      if (hostName == null) {
         return null;
      }

      String trimmed = hostName.trim();
      if (trimmed.length() == 0) {
         return null;
      }

      int i = trimmed.indexOf(46);
      if (i != -1) {
         trimmed = trimmed.substring(0, i);
      }

      return trimmed.length() == 0 ? null : trimmed;
   }

   @NotNull
   public Collection<WorkspaceInfo> findWorkspacesCached(@NotNull FilePath localPath, boolean considerChildMappings) {
      if (localPath == null) {
         $$$reportNull$$$0(13);
      }

      ProgressManager.checkCanceled();
      Collection<WorkspaceInfo> result = new ArrayList();
      Iterator var4 = this.getAllWorkspacesForCurrentOwnerAndComputer(false).iterator();

      while(var4.hasNext()) {
         ProgressManager.checkCanceled();
         WorkspaceInfo workspace = (WorkspaceInfo)var4.next();
         if (workspace.hasMappingCached(localPath, considerChildMappings)) {
            result.add(workspace);
            if (!considerChildMappings) {
               break;
            }
         }
      }

      if (result == null) {
         $$$reportNull$$$0(14);
      }

      return result;
   }

   @NotNull
   public Collection<WorkspaceInfo> findWorkspaces(@NotNull FilePath localPath, boolean considerChildMappings, Object projectOrComponent) throws TfsException {
      if (localPath == null) {
         $$$reportNull$$$0(15);
      }

      ProgressManager.checkCanceled();
      this.checkDuplicateMappings();
      Collection<WorkspaceInfo> resultCached = this.findWorkspacesCached(localPath, considerChildMappings);
      if (!resultCached.isEmpty()) {
         Iterator var11 = resultCached.iterator();

         WorkspaceInfo workspace;
         do {
            ProgressManager.checkCanceled();
            if (!var11.hasNext()) {
               if (resultCached == null) {
                  $$$reportNull$$$0(16);
               }

               return resultCached;
            }

            workspace = (WorkspaceInfo)var11.next();
         } while(workspace.hasMapping(localPath, considerChildMappings, projectOrComponent));

         throw new WorkspaceHasNoMappingException(workspace);
      } else {
         Collection<WorkspaceInfo> result = new ArrayList();
         Collection<ServerInfo> serversToSkip = new ArrayList();
         Iterator var7 = this.getAllWorkspacesForCurrentOwnerAndComputer(true).iterator();

         Collection<WorkspaceInfo> var10000;
         while(true) {
            ProgressManager.checkCanceled();
            WorkspaceInfo workspace;
            do {
               ProgressManager.checkCanceled();
               if (!var7.hasNext()) {
                  if (result == null) {
                     $$$reportNull$$$0(18);
                  }

                  return result;
               }

               workspace = (WorkspaceInfo)var7.next();
            } while(serversToSkip.contains(workspace.getServer()));

            try {
               if (workspace.hasMapping(localPath, considerChildMappings, projectOrComponent)) {
                  result.add(workspace);
                  if (!considerChildMappings) {
                     var10000 = result;
                     break;
                  }
               }
            } catch (TfsException var10) {
               serversToSkip.add(workspace.getServer());
            }
         }

         if (var10000 == null) {
            $$$reportNull$$$0(17);
         }

         return var10000;
      }
   }

   public void checkDuplicateMappings() throws DuplicateMappingException {
      if (this.myDuplicateMappedPath == null) {
         this.myDuplicateMappedPath = Ref.create(this.findDuplicateMappedPath());
      }

      if (!this.myDuplicateMappedPath.isNull()) {
         throw new DuplicateMappingException((FilePath)this.myDuplicateMappedPath.get());
      }
   }

   private void invalidateDuplicateMappedPath() {
      this.myDuplicateMappedPath = null;
   }

   @Nullable
   private FilePath findDuplicateMappedPath() {
      Collection<FilePath> otherServersPaths = new ArrayList();
      Iterator var2 = this.getServers().iterator();

      while(var2.hasNext()) {
         ProgressManager.checkCanceled();
         ServerInfo server = (ServerInfo)var2.next();
         if (TFSConfigurationManagerCompat.isServerRemoved(TFSConfigurationManager.getInstance(), server.getUri())) {
            continue;
         }
         Collection<FilePath> currentServerPaths = new ArrayList();
         Iterator var5 = server.getWorkspacesForCurrentOwnerAndComputer().iterator();

         while(var5.hasNext()) {
            ProgressManager.checkCanceled();
            WorkspaceInfo workspace = (WorkspaceInfo)var5.next();
            Iterator var7 = workspace.getWorkingFoldersCached().iterator();

            while(var7.hasNext()) {
               ProgressManager.checkCanceled();
               WorkingFolderInfo workingFolder = (WorkingFolderInfo)var7.next();
               FilePath currentServerPath = workingFolder.getLocalPath();
               Iterator var10 = otherServersPaths.iterator();

               while(var10.hasNext()) {
                  ProgressManager.checkCanceled();
                  FilePath otherServerPath = (FilePath)var10.next();
                  if (currentServerPath.isUnder(otherServerPath, false)) {
                     return currentServerPath;
                  }

                  if (otherServerPath.isUnder(currentServerPath, false)) {
                     return otherServerPath;
                  }
               }

               currentServerPaths.add(currentServerPath);
            }
         }

         otherServersPaths.addAll(currentServerPaths);
      }

      return null;
   }

   private static class WorkstationHolder {
      private static final Workstation ourInstance = Workstation.createInstance();

      private WorkstationHolder() {
      }
   }

   interface HostNameResolver {
      String resolveHostName() throws UnknownHostException;
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
