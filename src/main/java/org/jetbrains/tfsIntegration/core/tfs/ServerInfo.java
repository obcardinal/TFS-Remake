package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.openapi.diagnostic.Logger;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Workspace;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.TfsBeansHolder;
import org.jetbrains.tfsIntegration.core.configuration.Credentials;
import org.jetbrains.tfsIntegration.core.configuration.TFSConfigurationManager;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.exceptions.WorkspaceNotFoundException;

public class ServerInfo {
  private static final Logger LOG = Logger.getInstance(ServerInfo.class.getName());

  private final URI myUri;
  private final String myGuid;
  private VersionControlServer myServer;
  private final List myWorkspaceInfos;
  private final TfsBeansHolder myBeans;

  public ServerInfo(URI uri, String guid, TfsBeansHolder beans) {
    this.myWorkspaceInfos = new ArrayList();
    this.myUri = uri;
    this.myGuid = guid;
    this.myBeans = beans;
  }

  public ServerInfo(URI uri, String guid, @Nullable Workspace[] workspaces, String authorizedUsername, TfsBeansHolder beans) {
    this(uri, guid, beans);
    if (workspaces != null) {
      for (Workspace workspace : workspaces) {
        WorkspaceInfo workspaceInfo = new WorkspaceInfo(this, authorizedUsername, Workstation.getComputerName());
        WorkspaceInfo.fromBean(workspace, workspaceInfo);
        addWorkspaceInfo(workspaceInfo);
      }
    }
  }

  public void addWorkspaceInfo(@NotNull WorkspaceInfo workspaceInfo) {
    if (workspaceInfo == null) {
      throw new IllegalArgumentException("Argument for @NotNull parameter 'workspaceInfo' of org/jetbrains/tfsIntegration/core/tfs/ServerInfo.addWorkspaceInfo must not be null");
    }
    myWorkspaceInfos.add(workspaceInfo);
  }

  public URI getUri() {
    return myUri;
  }

  public String getPresentableUri() {
    return TfsUtil.getPresentableUri(myUri);
  }

  public String getGuid() {
    return myGuid;
  }

  @Nullable
  public String getQualifiedUsername() {
    Credentials credentials = TFSConfigurationManager.getInstance().getCredentials(getUri());
    return credentials != null ? credentials.getQualifiedUsername() : null;
  }

  public List getWorkspacesForCurrentOwnerAndComputer() {
    List result = new ArrayList();
    List workspaces = getWorkspaces();
    for (Object workspace : workspaces) {
      WorkspaceInfo workspaceInfo = (WorkspaceInfo) workspace;
      if (workspaceInfo.hasCurrentOwnerAndComputer()) {
        result.add(workspaceInfo);
      }
    }
    return Collections.unmodifiableList(result);
  }

  public List getWorkspaces() {
    return Collections.unmodifiableList(myWorkspaceInfos);
  }

  public void deleteWorkspace(WorkspaceInfo workspaceInfo, Object projectOrComponent, boolean force) throws TfsException {
    try {
      getVCS().deleteWorkspace(workspaceInfo.getName(), workspaceInfo.getOwnerName(), projectOrComponent, force);
    } catch (WorkspaceNotFoundException ignored) {
    }
    myWorkspaceInfos.remove(workspaceInfo);
    Workstation.getInstance().update();
  }

  @NotNull
  public VersionControlServer getVCS() {
    if (myServer == null) {
      myServer = new ModernTfvcVersionControlServer(myUri, myBeans, myGuid);
    }
    if (myServer == null) {
      throw new IllegalStateException("@NotNull method org/jetbrains/tfsIntegration/core/tfs/ServerInfo.getVCS must not return null");
    }
    return myServer;
  }

  public void refreshWorkspacesForCurrentOwnerAndComputer(Object projectOrComponent, boolean force) throws TfsException {
    Workspace[] newWorkspaces = getVCS().queryWorkspaces(Workstation.getComputerName(), projectOrComponent, force);
    String owner = getQualifiedUsername();
    LOG.assertTrue(owner != null);
    Iterator i = myWorkspaceInfos.iterator();
    while (i.hasNext()) {
      WorkspaceInfo workspaceInfo = (WorkspaceInfo) i.next();
      if (workspaceInfo.hasCurrentOwnerAndComputer()) {
        i.remove();
      }
    }
    for (Workspace workspace : newWorkspaces) {
      WorkspaceInfo workspaceInfo = new WorkspaceInfo(this, owner, Workstation.getComputerName());
      WorkspaceInfo.fromBean(workspace, workspaceInfo);
      addWorkspaceInfo(workspaceInfo);
    }
    Workstation.getInstance().update();
  }

  public void replaceWorkspace(@NotNull WorkspaceInfo existingWorkspace, @NotNull WorkspaceInfo newWorkspace) {
    if (existingWorkspace == null) {
      throw new IllegalArgumentException("Argument for @NotNull parameter 'existingWorkspace' of org/jetbrains/tfsIntegration/core/tfs/ServerInfo.replaceWorkspace must not be null");
    }
    if (newWorkspace == null) {
      throw new IllegalArgumentException("Argument for @NotNull parameter 'newWorkspace' of org/jetbrains/tfsIntegration/core/tfs/ServerInfo.replaceWorkspace must not be null");
    }
    myWorkspaceInfos.set(myWorkspaceInfos.indexOf(existingWorkspace), newWorkspace);
  }

  public String toString() {
    return "ServerInfo[uri=" + getUri() + ",guid=" + getGuid() + "," + getWorkspaces().size() + " workspaces]";
  }

  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    ServerInfo that = (ServerInfo) o;
    return myGuid.equals(that.myGuid);
  }

  public int hashCode() {
    return myGuid.hashCode();
  }
}
