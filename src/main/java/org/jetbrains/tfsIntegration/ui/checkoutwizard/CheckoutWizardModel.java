package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerUiModel;

public class CheckoutWizardModel {
  private ServerInfo myServer;
  private TfsServerUiModel myRestServer;
  private Mode myMode;
  private WorkspaceInfo myWorkspace;
  private String myNewWorkspaceName;
  private String myServerPath;
  private String myDestinationFolder;
  private CheckoutWorkspaceMappingResult myWorkspaceMappingResult;

  public CheckoutWizardModel() {
    myMode = Mode.Auto;
  }

  public ServerInfo getServer() {
    return myServer;
  }

  public TfsServerUiModel getRestServer() {
    return myRestServer;
  }

  public Mode getMode() {
    return myMode;
  }

  public WorkspaceInfo getWorkspace() {
    return myWorkspace;
  }

  public String getNewWorkspaceName() {
    return myNewWorkspaceName;
  }

  public String getServerPath() {
    return myServerPath;
  }

  public String getDestinationFolder() {
    return myDestinationFolder;
  }

  public CheckoutWorkspaceMappingResult getWorkspaceMappingResult() {
    return myWorkspaceMappingResult;
  }

  public void setServer(ServerInfo server) {
    if (myServer != null && !myServer.getUri().equals(server.getUri())) {
      myWorkspace = null;
      myServerPath = null;
    }
    myServer = server;
  }

  public void setRestServer(TfsServerUiModel server) {
    myRestServer = server;
    if (server != null) {
      myServer = null;
      myWorkspace = null;
      myServerPath = null;
      myDestinationFolder = null;
    }
  }

  public void setMode(Mode mode) {
    myMode = mode;
  }

  public void setWorkspace(WorkspaceInfo workspace) {
    if (myMode != Mode.Manual) {
      throw new IllegalStateException("Attempt to set workspace in Auto mode");
    }
    myWorkspace = workspace;
  }

  public void setNewWorkspaceName(String newWorkspaceName) {
    myNewWorkspaceName = newWorkspaceName;
  }

  public void setServerPath(String serverPath) {
    myServerPath = serverPath;
  }

  public void setWorkspaceMappingResult(CheckoutWorkspaceMappingResult workspaceMappingResult) {
    myWorkspaceMappingResult = workspaceMappingResult;
  }

  public void setDestinationFolder(String destinationFolder) {
    if (myMode != Mode.Auto) {
      throw new IllegalStateException("Attempt to set destination path in Manual mode");
    }
    myDestinationFolder = destinationFolder;
  }

  public boolean isComplete() {
    if (myRestServer != null) {
      return getServerPath() != null && getServerPath().length() > 0;
    }
    if (getServer() == null) {
      return false;
    }
    if (getMode() == Mode.Auto) {
      if (getNewWorkspaceName() == null || getNewWorkspaceName().length() == 0) {
        return false;
      }
      if (getDestinationFolder() == null) {
        return false;
      }
    } else if (getWorkspace() == null) {
      return false;
    }
    return true;
  }

  public enum Mode {
    Auto,
    Manual
  }
}
