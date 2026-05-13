package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.RepositoryLocation;
import com.intellij.openapi.vcs.VcsException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;

public class TFSRepositoryLocation implements RepositoryLocation {
  private final Map<WorkspaceInfo, List<FilePath>> myPathsByWorkspaces;

  public TFSRepositoryLocation(Map<WorkspaceInfo, List<FilePath>> pathsByWorkspaces) {
    myPathsByWorkspaces = pathsByWorkspaces;
  }

  public Map<WorkspaceInfo, List<FilePath>> getPathsByWorkspaces() {
    return myPathsByWorkspaces;
  }

  @Override
  public String getKey() {
    return toString();
  }

  @Override
  public void onBeforeBatch() throws VcsException {
  }

  @Override
  public void onAfterBatch() {
  }

  @Override
  public String toPresentableString() {
    if (myPathsByWorkspaces.size() == 1) {
      List<FilePath> paths = myPathsByWorkspaces.values().iterator().next();
      if (paths.size() == 1) {
        return paths.iterator().next().getPresentableUrl();
      }
    }
    return "Multiple paths";
  }

  @Override
  public String toString() {
    StringBuilder result = new StringBuilder();
    for (Collection<FilePath> paths : myPathsByWorkspaces.values()) {
      for (FilePath path : paths) {
        result.append(path.getPath());
      }
    }
    return result.toString();
  }
}
