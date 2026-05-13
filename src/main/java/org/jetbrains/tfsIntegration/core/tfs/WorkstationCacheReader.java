package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.openapi.vcs.LocalFilePath;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import org.apache.axis2.databinding.utils.ConverterUtil;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.core.TfsBeansHolder;
import org.xml.sax.Attributes;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

class WorkstationCacheReader extends DefaultHandler {
   @NotNull
   private final List<ServerInfo> myServerInfos = new ArrayList();
   private ServerInfo myCurrentServerInfo;
   private WorkspaceInfo myCurrentWorkspaceInfo;
   private boolean myInWorkingFolders;

   WorkstationCacheReader() {
   }

   public void error(SAXParseException e) throws SAXException {
      throw e;
   }

   public void fatalError(SAXParseException e) throws SAXException {
      throw e;
   }

   public void startElement(String uri, String localName, String qName, Attributes attributes) throws SAXException {
      if ("ServerInfo".equals(qName)) {
         try {
            URI serverUri = new URI(attributes.getValue("uri"));
            this.myCurrentServerInfo = new ServerInfo(serverUri, attributes.getValue("repositoryGuid"), new TfsBeansHolder(serverUri));
         } catch (URISyntaxException var14) {
            throw new SAXException(var14);
         }
      } else if ("WorkspaceInfo".equals(qName)) {
         String name = attributes.getValue("name");
         String owner = attributes.getValue("ownerName");
         String computer = attributes.getValue("computer");
         String comment = attributes.getValue("comment");
         Calendar timestamp = ConverterUtil.convertToDateTime(attributes.getValue("LastSavedCheckinTimeStamp"));
         String localWorkspace = attributes.getValue("isLocalWorkspace");
         String ownerDisplayName = attributes.getValue("ownerDisplayName");
         String securityToken = attributes.getValue("securityToken");
         int options = ConverterUtil.convertToInt(attributes.getValue("options"));
         this.myCurrentWorkspaceInfo = new WorkspaceInfo(this.myCurrentServerInfo, name, owner, computer, comment, timestamp, Boolean.parseBoolean(localWorkspace), ownerDisplayName, securityToken, options);
      } else if ("MappedPath".equals(qName)) {
         String localPath = attributes.getValue("path");
         if (localPath != null && this.myCurrentWorkspaceInfo != null) {
            this.myCurrentWorkspaceInfo.addWorkingFolderInfo(new WorkingFolderInfo(new LocalFilePath(localPath, true)));
         }
      } else if ("WorkingFolders".equals(qName)) {
         this.myInWorkingFolders = true;
      } else if (this.myInWorkingFolders && "Map".equals(qName)) {
         String localPath = attributes.getValue("local");
         if (localPath != null && this.myCurrentWorkspaceInfo != null) {
            this.myCurrentWorkspaceInfo.addWorkingFolderInfo(new WorkingFolderInfo(
               getWorkingFolderStatus(attributes),
               new LocalFilePath(localPath, true),
               getStringValue(attributes.getValue("path"))));
         }
      } else if ("OwnerAlias".equals(qName)) {
         this.myCurrentWorkspaceInfo.addOwnerAlias(attributes.getValue("OwnerAlias"));
      }

   }

   public void endElement(String uri, String localName, String qName) throws SAXException {
      if ("ServerInfo".equals(qName)) {
         this.myServerInfos.add(this.myCurrentServerInfo);
         this.myCurrentServerInfo = null;
      } else if ("WorkspaceInfo".equals(qName)) {
         this.myCurrentServerInfo.addWorkspaceInfo(this.myCurrentWorkspaceInfo);
         this.myCurrentWorkspaceInfo = null;
      } else if ("WorkingFolders".equals(qName)) {
         this.myInWorkingFolders = false;
      }

   }

   @NotNull
   public List<ServerInfo> getServers() {
      List var10000 = this.myServerInfos;
      if (this.myServerInfos == null) {
         $$$reportNull$$$0(0);
      }

      return var10000;
   }

   @NotNull
   private static WorkingFolderInfo.Status getWorkingFolderStatus(@NotNull Attributes attributes) {
      String status = attributes.getValue("status");
      if (status == null) {
         status = attributes.getValue("type");
      }
      return "Cloak".equalsIgnoreCase(status) || "Cloaked".equalsIgnoreCase(status)
         ? WorkingFolderInfo.Status.Cloaked
         : WorkingFolderInfo.Status.Active;
   }

   @NotNull
   private static String getStringValue(String value) {
      return value == null ? "" : value;
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
