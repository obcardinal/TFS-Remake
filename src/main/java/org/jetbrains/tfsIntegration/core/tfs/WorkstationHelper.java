package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.openapi.vcs.FilePath;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.jetbrains.tfsIntegration.core.RestTfvcWorkspaceMapping;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class WorkstationHelper {
  private WorkstationHelper() {
  }

  public static List<FilePath> processByWorkspaces(Collection<? extends FilePath> localPaths,
                                                   boolean recursive,
                                                   Object projectOrComponent,
                                                   VoidProcessDelegate delegate) throws TfsException {
    List<FilePath> orphanPaths = new ArrayList<FilePath>();
    Map<WorkspaceInfo, List<FilePath>> pathsByWorkspace = new HashMap<WorkspaceInfo, List<FilePath>>();

    for (FilePath localPath : localPaths) {
      ProgressManager.checkCanceled();
      Collection<WorkspaceInfo> workspaces =
          Workstation.getInstance().findWorkspaces(localPath, recursive, projectOrComponent);
      if (workspaces.isEmpty()) {
        orphanPaths.add(localPath);
        continue;
      }

      for (WorkspaceInfo workspace : workspaces) {
        ProgressManager.checkCanceled();
        List<FilePath> workspacePaths = pathsByWorkspace.get(workspace);
        if (workspacePaths == null) {
          workspacePaths = new ArrayList<FilePath>();
          pathsByWorkspace.put(workspace, workspacePaths);
        }
        workspacePaths.add(localPath);
      }
    }

    for (WorkspaceInfo workspace : pathsByWorkspace.keySet()) {
      ProgressManager.checkCanceled();
      List<FilePath> workspacePaths = pathsByWorkspace.get(workspace);
      List<ItemPath> itemPaths = new ArrayList<ItemPath>(workspacePaths.size());
      for (FilePath localPath : workspacePaths) {
        ProgressManager.checkCanceled();
        Collection serverPaths =
            workspace.findServerPathsByLocalPath(localPath, recursive, projectOrComponent);
        if (!recursive) {
          Iterator iterator = serverPaths.iterator();
          itemPaths.add(new ItemPath(localPath, (String) iterator.next()));
        } else {
          for (Object serverPathObject : serverPaths) {
            ProgressManager.checkCanceled();
            String serverPath = (String) serverPathObject;
            itemPaths.add(new ItemPath(
                workspace.findLocalPathByServerPath(serverPath, localPath.isDirectory(), projectOrComponent),
                serverPath));
          }
        }
      }

      delegate.executeRequest(workspace, itemPaths);
    }

    return orphanPaths;
  }

  public static List<FilePath> processByWorkspacesWithExplicitMappings(Collection<? extends FilePath> localPaths,
                                                                       boolean recursive,
                                                                       Project project,
                                                                       VoidProcessDelegate delegate) throws TfsException {
    return processByCachedWorkspaces(localPaths, recursive, project, delegate);
  }

  public static List<FilePath> processByCachedWorkspaces(Collection<? extends FilePath> localPaths,
                                                         boolean recursive,
                                                         VoidProcessDelegate delegate) throws TfsException {
    List<FilePath> orphanPaths = new ArrayList<FilePath>();
    Map<WorkspaceInfo, List<ItemPath>> pathsByWorkspace = new HashMap<WorkspaceInfo, List<ItemPath>>();

    for (FilePath localPath : localPaths) {
      ProgressManager.checkCanceled();
      Collection<WorkspaceInfo> workspaces =
          Workstation.getInstance().findWorkspacesCached(localPath, recursive);
      boolean mapped = false;
      for (WorkspaceInfo workspace : workspaces) {
        ProgressManager.checkCanceled();
        Collection serverPaths = workspace.findServerPathsByLocalPathCached(localPath, recursive);
        for (Object serverPathObject : serverPaths) {
          ProgressManager.checkCanceled();
          String serverPath = (String) serverPathObject;
          if (StringUtil.isEmpty(serverPath)) {
            continue;
          }
          FilePath mappedLocalPath = localPath;
          if (recursive) {
            mappedLocalPath = workspace.findLocalPathByServerPathCached(serverPath, localPath.isDirectory());
          }
          if (mappedLocalPath == null) {
            continue;
          }
          List<ItemPath> workspacePaths = pathsByWorkspace.get(workspace);
          if (workspacePaths == null) {
            workspacePaths = new ArrayList<ItemPath>();
            pathsByWorkspace.put(workspace, workspacePaths);
          }
          workspacePaths.add(new ItemPath(mappedLocalPath, serverPath));
          mapped = true;
        }
      }
      if (!mapped) {
        orphanPaths.add(localPath);
      }
    }

    for (WorkspaceInfo workspace : pathsByWorkspace.keySet()) {
      ProgressManager.checkCanceled();
      delegate.executeRequest(workspace, pathsByWorkspace.get(workspace));
    }

    return orphanPaths;
  }

  public static List<FilePath> processByCachedWorkspaces(Collection<? extends FilePath> localPaths,
                                                         boolean recursive,
                                                         Project project,
                                                         VoidProcessDelegate delegate) throws TfsException {
    if (project == null || localPaths.isEmpty()) {
      return processByCachedWorkspaces(localPaths, recursive, delegate);
    }
    List<FilePath> explicitPaths = new ArrayList<FilePath>();
    List<FilePath> cachedPaths = new ArrayList<FilePath>();
    List<RestTfvcWorkspaceMapping> mappings = RestTfvcExplicitWorkspaceMappingProvider.loadProjectMappings(project);
    for (FilePath localPath : localPaths) {
      ProgressManager.checkCanceled();
      if (RestTfvcExplicitWorkspaceMappingProvider.intersectsActiveConfiguredMapping(mappings, localPath, recursive)) {
        explicitPaths.add(localPath);
      } else {
        cachedPaths.add(localPath);
      }
    }
    List<FilePath> orphanPaths = new ArrayList<FilePath>();
    if (!explicitPaths.isEmpty()) {
      orphanPaths.addAll(RestTfvcExplicitWorkspaceMappingProvider.processMappings(
          mappings, explicitPaths, recursive, new RestTfvcExplicitWorkspaceMappingProvider.ProjectOwnerResolver(), delegate));
    }
    if (!cachedPaths.isEmpty()) {
      orphanPaths.addAll(processByCachedWorkspaces(cachedPaths, recursive, delegate));
    }
    return orphanPaths;
  }

  public interface VoidProcessDelegate {
    void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) throws TfsException;
  }
}
