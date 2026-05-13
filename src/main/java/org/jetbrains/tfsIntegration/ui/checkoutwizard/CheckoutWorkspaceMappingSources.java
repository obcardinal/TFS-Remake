package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkingFolderInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;

public final class CheckoutWorkspaceMappingSources {
  private static final String DEFAULT_UNAVAILABLE_MESSAGE =
      "No source-owned local workspace mapping source is available yet.";

  private CheckoutWorkspaceMappingSources() {
  }

  public static CheckoutWorkspaceMappingResolver forWizardModel(CheckoutWizardModel model) {
    if (model == null) {
      return new CheckoutWorkspaceMappingResolver(
          CheckoutWorkspaceMappingResolver.unsupportedSource(DEFAULT_UNAVAILABLE_MESSAGE));
    }
    ServerInfo selectedServer = model.getServer();
    URI serverUri = selectedServer == null ? null : selectedServer.getUri();
    WorkspaceInfo workspace = model.getWorkspace();
    if (workspace == null) {
      return new CheckoutWorkspaceMappingResolver(
          CheckoutWorkspaceMappingResolver.unsupportedSource(DEFAULT_UNAVAILABLE_MESSAGE));
    }
    return new CheckoutWorkspaceMappingResolver(fromWorkspace(workspace, serverUri, "checkout wizard workspace"));
  }

  public static CheckoutWorkspaceMappingResolver.MappingSource fromWorkspaces(final Collection<WorkspaceInfo> workspaces,
                                                                              final URI selectedServerUri,
                                                                              final String sourceDescription) {
    return new CheckoutWorkspaceMappingResolver.MappingSource() {
      @Override
      public List<CheckoutWorkspaceMapping> loadMappings() {
        if (workspaces == null) {
          return null;
        }
        List<CheckoutWorkspaceMapping> result = new ArrayList<CheckoutWorkspaceMapping>();
        for (WorkspaceInfo workspace : workspaces) {
          addWorkspaceMappings(result, workspace, selectedServerUri);
        }
        return Collections.unmodifiableList(result);
      }

      @Override
      public String describe() {
        return sourceDescription == null || sourceDescription.trim().isEmpty()
            ? "source-owned workspace mappings"
            : sourceDescription;
      }
    };
  }

  public static CheckoutWorkspaceMappingResolver.MappingSource fromWorkspace(final WorkspaceInfo workspace,
                                                                             final URI selectedServerUri,
                                                                             final String sourceDescription) {
    return fromWorkspaces(workspace == null ? null : Collections.singletonList(workspace),
        selectedServerUri,
        sourceDescription);
  }

  public static CheckoutWorkspaceMappingResolver.MappingSource fromWorkingFolders(final String workspaceName,
                                                                                  final List<WorkingFolderInfo> folders,
                                                                                  final String sourceDescription) {
    return new CheckoutWorkspaceMappingResolver.MappingSource() {
      @Override
      public List<CheckoutWorkspaceMapping> loadMappings() {
        if (folders == null) {
          return null;
        }
        List<CheckoutWorkspaceMapping> result = new ArrayList<CheckoutWorkspaceMapping>();
        addWorkingFolderMappings(result, workspaceName, folders);
        return Collections.unmodifiableList(result);
      }

      @Override
      public String describe() {
        return sourceDescription == null || sourceDescription.trim().isEmpty()
            ? "source-owned working folder mappings"
            : sourceDescription;
      }
    };
  }

  private static void addWorkspaceMappings(List<CheckoutWorkspaceMapping> result,
                                           WorkspaceInfo workspace,
                                           URI selectedServerUri) {
    if (workspace == null || !matchesSelectedServer(workspace, selectedServerUri)) {
      return;
    }
    addWorkingFolderMappings(result, workspace.getName(), workspace.getWorkingFoldersCached());
  }

  private static boolean matchesSelectedServer(WorkspaceInfo workspace, URI selectedServerUri) {
    if (selectedServerUri == null) {
      return true;
    }
    ServerInfo server = workspace.getServer();
    URI workspaceUri = server == null ? null : server.getUri();
    if (workspaceUri == null) {
      return false;
    }
    return normalizeUri(workspaceUri).equals(normalizeUri(selectedServerUri));
  }

  private static String normalizeUri(URI uri) {
    String value = uri.normalize().toString();
    while (value.endsWith("/")) {
      value = value.substring(0, value.length() - 1);
    }
    return value.toLowerCase();
  }

  private static void addWorkingFolderMappings(List<CheckoutWorkspaceMapping> result,
                                               String workspaceName,
                                               Collection folders) {
    if (folders == null) {
      return;
    }
    for (Object folderObject : folders) {
      if (!(folderObject instanceof WorkingFolderInfo)) {
        continue;
      }
      WorkingFolderInfo folder = (WorkingFolderInfo)folderObject;
      String serverPath = folder.getServerPath();
      if (serverPath == null || serverPath.trim().isEmpty()) {
        continue;
      }
      result.add(CheckoutWorkspaceMapping.fromWorkingFolderInfo(workspaceName, folder));
    }
  }
}
