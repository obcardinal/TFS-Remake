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

public final class RestTfvcPendingAddStore {
  private RestTfvcPendingAddStore() {
  }

  public static List<RestTfvcPendingAddEntry> copyEntries(@Nullable List<RestTfvcPendingAddEntry> entries) {
    List<RestTfvcPendingAddEntry> result = new ArrayList<RestTfvcPendingAddEntry>();
    if (entries != null) {
      for (RestTfvcPendingAddEntry entry : entries) {
        if (entry != null && entry.hasRequiredTuple() && isValidServerPath(entry.getServerPath())) {
          result.add(entry.copy());
        }
      }
    }
    return result;
  }

  public static List<RestTfvcPendingAddEntry> load(@Nullable TFSProjectConfiguration.ConfigurationBean state) {
    return loadFromStateObject(state);
  }

  @SuppressWarnings("unchecked")
  public static List<RestTfvcPendingAddEntry> loadFromStateObject(@Nullable Object state) {
    if (state == null) {
      return new ArrayList<RestTfvcPendingAddEntry>();
    }
    try {
      Field field = state.getClass().getField("REST_PENDING_ADDS");
      Object value = field.get(state);
      return value instanceof List
          ? copyEntries((List<RestTfvcPendingAddEntry>)value)
          : new ArrayList<RestTfvcPendingAddEntry>();
    } catch (NoSuchFieldException e) {
      return new ArrayList<RestTfvcPendingAddEntry>();
    } catch (IllegalAccessException e) {
      return new ArrayList<RestTfvcPendingAddEntry>();
    } catch (RuntimeException e) {
      return new ArrayList<RestTfvcPendingAddEntry>();
    }
  }

  public static boolean save(@Nullable TFSProjectConfiguration.ConfigurationBean state,
                             @Nullable List<RestTfvcPendingAddEntry> entries) {
    return saveToStateObject(state, entries);
  }

  public static boolean saveToStateObject(@Nullable Object state,
                                          @Nullable List<RestTfvcPendingAddEntry> entries) {
    if (state != null) {
      try {
        Field field = state.getClass().getField("REST_PENDING_ADDS");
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

    List<RestTfvcPendingAddEntry> entries = load(state);
    int added = 0;
    for (ItemPath path : paths) {
      if (path == null || !isValidServerPath(path.getServerPath())) {
        continue;
      }
      if (path.getLocalPath().isDirectory()) {
        continue;
      }
      RestTfvcVerifiedLocalVersionStore.remove(project, workspace, path.getLocalPath());
      RestTfvcPendingRemoveStore.remove(project, workspace, path.getLocalPath());
      removeMatching(entries, workspace, path.getLocalPath());
      RestTfvcPendingAddEntry entry = new RestTfvcPendingAddEntry(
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
  public static RestTfvcPendingAddEntry find(@Nullable Project project,
                                            WorkspaceInfo workspace,
                                            FilePath localPath) {
    TFSProjectConfiguration.ConfigurationBean state = state(project);
    if (state == null || localPath == null) {
      return null;
    }
    for (RestTfvcPendingAddEntry entry : load(state)) {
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
    List<RestTfvcPendingAddEntry> entries = load(state);
    int removed = removeMatching(entries, workspace, localPath);
    if (removed > 0) {
      save(state, entries);
    }
    return removed;
  }

  public static boolean isValidServerPath(String serverPath) {
    if (serverPath == null) {
      return false;
    }
    String value = serverPath.trim();
    if (!value.startsWith("$/") || value.length() <= 2 || value.indexOf('\\') >= 0) {
      return false;
    }
    for (int i = 0; i < value.length(); i++) {
      if (Character.isISOControl(value.charAt(i))) {
        return false;
      }
    }
    return true;
  }

  private static int removeMatching(List<RestTfvcPendingAddEntry> entries,
                                    WorkspaceInfo workspace,
                                    FilePath localPath) {
    int removed = 0;
    for (Iterator<RestTfvcPendingAddEntry> iterator = entries.iterator(); iterator.hasNext();) {
      RestTfvcPendingAddEntry entry = iterator.next();
      if (matchesWorkspace(entry, workspace) && localPath != null && samePath(entry.getLocalPath(), localPath.getPath())) {
        iterator.remove();
        removed++;
      }
    }
    return removed;
  }

  private static boolean matchesWorkspace(RestTfvcPendingAddEntry entry, WorkspaceInfo workspace) {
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
