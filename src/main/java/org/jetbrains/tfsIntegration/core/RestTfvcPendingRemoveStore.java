package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.vcs.FilePath;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.ItemPath;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;

public final class RestTfvcPendingRemoveStore {
  private RestTfvcPendingRemoveStore() {
  }

  public static List<RestTfvcPendingRemoveEntry> copyEntries(@Nullable List<RestTfvcPendingRemoveEntry> entries) {
    List<RestTfvcPendingRemoveEntry> result = new ArrayList<RestTfvcPendingRemoveEntry>();
    if (entries != null) {
      for (RestTfvcPendingRemoveEntry entry : entries) {
        if (entry != null && entry.hasRequiredTuple() && isValidServerPath(entry.getServerPath())) {
          result.add(entry.copy());
        }
      }
    }
    return result;
  }

  public static List<RestTfvcPendingRemoveEntry> load(@Nullable TFSProjectConfiguration.ConfigurationBean state) {
    return loadFromStateObject(state);
  }

  @SuppressWarnings("unchecked")
  public static List<RestTfvcPendingRemoveEntry> loadFromStateObject(@Nullable Object state) {
    if (state == null) {
      return new ArrayList<RestTfvcPendingRemoveEntry>();
    }
    try {
      Field field = state.getClass().getField("REST_PENDING_REMOVES");
      Object value = field.get(state);
      return value instanceof List
          ? copyEntries((List<RestTfvcPendingRemoveEntry>)value)
          : new ArrayList<RestTfvcPendingRemoveEntry>();
    } catch (NoSuchFieldException e) {
      return new ArrayList<RestTfvcPendingRemoveEntry>();
    } catch (IllegalAccessException e) {
      return new ArrayList<RestTfvcPendingRemoveEntry>();
    } catch (RuntimeException e) {
      return new ArrayList<RestTfvcPendingRemoveEntry>();
    }
  }

  public static boolean save(@Nullable TFSProjectConfiguration.ConfigurationBean state,
                             @Nullable List<RestTfvcPendingRemoveEntry> entries) {
    return saveToStateObject(state, entries);
  }

  public static boolean saveToStateObject(@Nullable Object state,
                                          @Nullable List<RestTfvcPendingRemoveEntry> entries) {
    if (state != null) {
      try {
        Field field = state.getClass().getField("REST_PENDING_REMOVES");
        field.set(state, copyEntries(entries));
        return true;
      } catch (NoSuchFieldException e) {
        // Older patched-source test classpaths may not expose this field.
      } catch (IllegalAccessException e) {
        // Keep persistence best-effort and non-mutating on inaccessible state.
      } catch (RuntimeException e) {
        // Invalid persisted state should not trigger legacy fallback or mapping fabrication.
      }
    }
    return false;
  }

  public static int add(@Nullable Project project,
                        WorkspaceInfo workspace,
                        List<ItemPath> paths) {
    TFSProjectConfiguration.ConfigurationBean state = state(project);
    if (state == null || workspace == null || paths == null || paths.isEmpty()) {
      return 0;
    }

    List<RestTfvcPendingRemoveEntry> entries = load(state);
    int added = 0;
    for (ItemPath path : paths) {
      if (path == null || !isValidServerPath(path.getServerPath())) {
        continue;
      }
      RestTfvcVerifiedLocalVersionStore.remove(project, workspace, path.getLocalPath());
      RestTfvcPendingAddStore.remove(project, workspace, path.getLocalPath());
      removeMatching(entries, workspace, path.getLocalPath());
      RestTfvcPendingRemoveEntry entry = new RestTfvcPendingRemoveEntry(
          workspace.getServer().getUri().toString(),
          workspace.getName(),
          workspace.getOwnerName(),
          path.getServerPath(),
          path.getLocalPath().getPath(),
          path.getLocalPath().isDirectory(),
          System.currentTimeMillis());
      if (!entry.hasRequiredTuple() || !isValidServerPath(entry.getServerPath())) {
        continue;
      }
      entries.add(entry);
      added++;
    }
    return save(state, entries) ? added : 0;
  }

  @Nullable
  public static RestTfvcPendingRemoveEntry find(@Nullable Project project,
                                                WorkspaceInfo workspace,
                                                FilePath localPath) {
    TFSProjectConfiguration.ConfigurationBean state = state(project);
    if (state == null || localPath == null) {
      return null;
    }
    for (RestTfvcPendingRemoveEntry entry : load(state)) {
      if (matchesWorkspace(entry, workspace) && samePath(entry.getLocalPath(), localPath.getPath())) {
        return entry.copy();
      }
    }
    return null;
  }

  public static int remove(@Nullable Project project, WorkspaceInfo workspace, FilePath localPath) {
    TFSProjectConfiguration.ConfigurationBean state = state(project);
    if (state == null || localPath == null) {
      return 0;
    }
    List<RestTfvcPendingRemoveEntry> entries = load(state);
    int removed = removeMatching(entries, workspace, localPath);
    if (removed > 0) {
      save(state, entries);
    }
    return removed;
  }

  public static boolean isValidServerPath(String serverPath) {
    return RestTfvcPendingAddStore.isValidServerPath(serverPath);
  }

  private static int removeMatching(List<RestTfvcPendingRemoveEntry> entries,
                                    WorkspaceInfo workspace,
                                    FilePath localPath) {
    int removed = 0;
    for (Iterator<RestTfvcPendingRemoveEntry> iterator = entries.iterator(); iterator.hasNext();) {
      RestTfvcPendingRemoveEntry entry = iterator.next();
      if (matchesWorkspace(entry, workspace) && localPath != null && samePath(entry.getLocalPath(), localPath.getPath())) {
        iterator.remove();
        removed++;
      }
    }
    return removed;
  }

  private static boolean matchesWorkspace(RestTfvcPendingRemoveEntry entry, WorkspaceInfo workspace) {
    if (entry == null || workspace == null || workspace.getServer() == null) {
      return false;
    }
    return matches(entry.getServerUri(), workspace.getServer().getUri().toString())
        && matches(entry.getWorkspaceName(), workspace.getName())
        && matches(entry.getWorkspaceOwner(), workspace.getOwnerName());
  }

  private static boolean matches(String entryValue, String workspaceValue) {
    return entryValue != null
        && !entryValue.trim().isEmpty()
        && workspaceValue != null
        && entryValue.equalsIgnoreCase(workspaceValue);
  }

  private static boolean samePath(String left, String right) {
    return left != null && right != null && FileUtil.pathsEqual(left, right);
  }

  @Nullable
  private static TFSProjectConfiguration.ConfigurationBean state(@Nullable Project project) {
    TFSProjectConfiguration configuration = project == null ? null : TFSProjectConfiguration.getInstance(project);
    return configuration == null ? null : configuration.getState();
  }
}
