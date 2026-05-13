package org.jetbrains.tfsIntegration.actions;

import com.intellij.openapi.fileEditor.FileEditor;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Key;
import com.intellij.openapi.util.Pair;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.vcs.FileStatus;
import com.intellij.openapi.vcs.FileStatusManager;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.changes.committed.CommittedChangesCache;
import com.intellij.openapi.vcs.versionBrowser.CommittedChangeList;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.ui.EditorNotificationPanel;
import com.intellij.ui.EditorNotifications;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.RestTfvcUpdateBaselineEntry;
import org.jetbrains.tfsIntegration.core.RestTfvcUpdateBaselineStore;
import org.jetbrains.tfsIntegration.core.RestTfvcVerifiedLocalVersionEntry;
import org.jetbrains.tfsIntegration.core.RestTfvcVerifiedLocalVersionStore;
import org.jetbrains.tfsIntegration.core.TFSProjectConfiguration;
import org.jetbrains.tfsIntegration.core.tfs.RestTfvcExplicitWorkspaceMappingProvider;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.Workstation;

public class UpdateFileEditorNotificationProvider extends EditorNotifications.Provider<EditorNotificationPanel> implements DumbAware {
  private static final Key<EditorNotificationPanel> KEY = Key.create("TFS.UpdateFileEditorNotification");

  @NotNull
  public Key<EditorNotificationPanel> getKey() {
    return KEY;
  }

  @Nullable
  public EditorNotificationPanel createNotificationPanel(@NotNull final VirtualFile file,
                                                         @NotNull FileEditor fileEditor,
                                                         @NotNull final Project project) {
	    if (!UpdateFileAction.isSupportedUpdateFile(project, file)) {
	      return null;
	    }
	    if (!isOutdated(project, file)) {
	      return null;
	    }

    EditorNotificationPanel panel = new EditorNotificationPanel(fileEditor, EditorNotificationPanel.Status.Info);
    panel.setText("TFS: this file has a newer server version.");
    panel.createActionLabel("Update File from TFS...", new Runnable() {
      public void run() {
        UpdateFileAction.updateSingleFileWithProgress(project, file);
        EditorNotifications.getInstance(project).updateNotifications(file);
      }
    });
	    return panel;
	  }

	  private static boolean isOutdated(@NotNull Project project, @NotNull VirtualFile file) {
	    FileStatus status = FileStatusManager.getInstance(project).getStatus(file);
	    CommittedChangeList incomingChangeList = incomingChangeList(project, file);
	    if (status != FileStatus.OBSOLETE && incomingChangeList == null) {
	      return false;
	    }
	    return !isCurrentByVerifiedLocalState(project, file, incomingChangeList);
	  }

  @Nullable
  private static CommittedChangeList incomingChangeList(@NotNull Project project, @NotNull VirtualFile file) {
    CommittedChangesCache cache = CommittedChangesCache.getInstanceIfCreated(project);
    Pair<CommittedChangeList, ?> incoming = cache == null ? null : cache.getIncomingChangeList(file);
    return incoming == null ? null : incoming.first;
  }

  private static boolean isCurrentByVerifiedLocalState(@NotNull Project project,
                                                       @NotNull VirtualFile file,
                                                       @Nullable CommittedChangeList incomingChangeList) {
    if (incomingChangeList == null) {
      return false;
    }
    RestTfvcVerifiedLocalVersionEntry marker =
        findVerifiedLocalVersionMarker(project, TfsFileUtil.getFilePath(file));
    if (marker == null || marker.getLocalVersion() <= 0) {
      return false;
    }
    long incomingVersion = incomingChangeList.getNumber();
    return incomingVersion > 0
        && (marker.getLocalVersion() >= incomingVersion
            || hasCoveringUpdateBaseline(project, marker, incomingVersion));
  }

  @Nullable
  private static RestTfvcVerifiedLocalVersionEntry findVerifiedLocalVersionMarker(@NotNull Project project,
                                                                                  @NotNull FilePath localPath) {
    RestTfvcVerifiedLocalVersionEntry marker = findExplicitMappingMarker(project, localPath);
    if (marker != null) {
      return marker;
    }
    marker = findCachedWorkspaceMarker(project, localPath);
    return marker != null ? marker : findPersistedLocalPathMarker(project, localPath);
  }

  @Nullable
  private static RestTfvcVerifiedLocalVersionEntry findExplicitMappingMarker(@NotNull Project project,
                                                                             @NotNull FilePath localPath) {
    try {
      RestTfvcExplicitWorkspaceMappingProvider.ExplicitMapping mapping =
          RestTfvcExplicitWorkspaceMappingProvider.findMapping(project, localPath, false);
      if (mapping == null) {
        return null;
      }
      return RestTfvcVerifiedLocalVersionStore.find(
          project,
          mapping.getWorkspace(),
          localPath,
          mapping.getServerPath());
    } catch (RuntimeException ignored) {
      return null;
    }
  }

  @Nullable
  private static RestTfvcVerifiedLocalVersionEntry findCachedWorkspaceMarker(@NotNull Project project,
                                                                             @NotNull FilePath localPath) {
    try {
      Collection<WorkspaceInfo> workspaces = Workstation.getInstance().findWorkspacesCached(localPath, false);
      for (WorkspaceInfo workspace : workspaces) {
        Collection serverPaths = workspace.findServerPathsByLocalPathCached(localPath, false);
        for (Object serverPath : serverPaths) {
          RestTfvcVerifiedLocalVersionEntry marker = RestTfvcVerifiedLocalVersionStore.find(
              project,
              workspace,
              localPath,
              serverPath == null ? null : serverPath.toString());
          if (marker != null) {
            return marker;
          }
        }
        RestTfvcVerifiedLocalVersionEntry marker =
            RestTfvcVerifiedLocalVersionStore.find(project, workspace, localPath, null);
        if (marker != null) {
          return marker;
        }
      }
    } catch (RuntimeException ignored) {
    }
    return null;
  }

  @Nullable
  private static RestTfvcVerifiedLocalVersionEntry findPersistedLocalPathMarker(@NotNull Project project,
                                                                                @NotNull FilePath localPath) {
    TFSProjectConfiguration configuration = TFSProjectConfiguration.getInstance(project);
    TFSProjectConfiguration.ConfigurationBean state = configuration == null ? null : configuration.getState();
    List<RestTfvcVerifiedLocalVersionEntry> entries = RestTfvcVerifiedLocalVersionStore.load(state);
    RestTfvcVerifiedLocalVersionEntry best = null;
    for (RestTfvcVerifiedLocalVersionEntry entry : entries) {
      if (entry != null && FileUtil.pathsEqual(entry.getLocalPath(), localPath.getPath())
          && (best == null || entry.getVerifiedAtMillis() > best.getVerifiedAtMillis())) {
        best = entry;
      }
    }
    return best == null ? null : best.copy();
  }

  private static boolean hasCoveringUpdateBaseline(@NotNull Project project,
                                                   @NotNull RestTfvcVerifiedLocalVersionEntry marker,
                                                   long incomingVersion) {
    TFSProjectConfiguration configuration = TFSProjectConfiguration.getInstance(project);
    TFSProjectConfiguration.ConfigurationBean state = configuration == null ? null : configuration.getState();
    List<RestTfvcUpdateBaselineEntry> baselines = RestTfvcUpdateBaselineStore.load(state);
    for (RestTfvcUpdateBaselineEntry baseline : baselines) {
      if (baseline != null
          && baseline.getLatestChangesetId() >= incomingVersion
          && sameText(marker.getServerUri(), baseline.getServerUri())
          && sameText(marker.getWorkspaceName(), baseline.getWorkspaceName())
          && sameText(marker.getWorkspaceOwner(), baseline.getWorkspaceOwner())
          && isServerPathUnderOrEqual(marker.getServerPath(), baseline.getRootServerPath())
          && isLocalPathUnderOrEqual(marker.getLocalPath(), baseline.getRootLocalPath())) {
        return true;
      }
    }
    return false;
  }

  private static boolean sameText(String left, String right) {
    return left != null && right != null && left.equalsIgnoreCase(right);
  }

  private static boolean isServerPathUnderOrEqual(String path, String rootPath) {
    String normalizedPath = normalizeServerPath(path);
    String normalizedRoot = normalizeServerPath(rootPath);
    if (normalizedPath == null || normalizedRoot == null) {
      return false;
    }
    return normalizedPath.equals(normalizedRoot)
        || "$/".equals(normalizedRoot)
        || normalizedPath.startsWith(normalizedRoot + "/");
  }

  private static String normalizeServerPath(String path) {
    if (path == null) {
      return null;
    }
    String result = path.trim().replace('\\', '/');
    while (result.contains("//")) {
      result = result.replace("//", "/");
    }
    while (result.length() > 2 && result.endsWith("/")) {
      result = result.substring(0, result.length() - 1);
    }
    return result.startsWith("$/") ? result.toLowerCase(Locale.ROOT) : null;
  }

  private static boolean isLocalPathUnderOrEqual(String path, String rootPath) {
    String normalizedPath = normalizeLocalPath(path);
    String normalizedRoot = normalizeLocalPath(rootPath);
    return normalizedPath != null
        && normalizedRoot != null
        && (normalizedPath.equals(normalizedRoot) || normalizedPath.startsWith(normalizedRoot + "/"));
  }

  private static String normalizeLocalPath(String path) {
    if (path == null) {
      return null;
    }
    String result = FileUtil.toSystemIndependentName(path.trim());
    while (result.contains("//")) {
      result = result.replace("//", "/");
    }
    while (result.length() > 1 && result.endsWith("/")) {
      result = result.substring(0, result.length() - 1);
    }
    return hasWindowsDrivePrefix(result) ? result.toLowerCase(Locale.ROOT) : result;
  }

  private static boolean hasWindowsDrivePrefix(String value) {
    return value.length() > 2
        && Character.isLetter(value.charAt(0))
        && value.charAt(1) == ':'
        && value.charAt(2) == '/';
  }
	}
