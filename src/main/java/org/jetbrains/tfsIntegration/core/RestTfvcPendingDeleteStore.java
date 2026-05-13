package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.vcs.FilePath;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;

public final class RestTfvcPendingDeleteStore {
  private RestTfvcPendingDeleteStore() {
  }

  public static List<RestTfvcPendingDeleteEntry> copyEntries(@Nullable List<RestTfvcPendingDeleteEntry> entries) {
    List<RestTfvcPendingDeleteEntry> result = new ArrayList<RestTfvcPendingDeleteEntry>();
    if (entries != null) {
      for (RestTfvcPendingDeleteEntry entry : entries) {
        if (entry != null && entry.hasRequiredTuple() && isValidServerPath(entry.getServerPath())) {
          result.add(entry.copy());
        }
      }
    }
    return result;
  }

  public static List<RestTfvcPendingDeleteEntry> load(@Nullable TFSProjectConfiguration.ConfigurationBean state) {
    return loadFromStateObject(state);
  }

  @SuppressWarnings("unchecked")
  public static List<RestTfvcPendingDeleteEntry> loadFromStateObject(@Nullable Object state) {
    if (state == null) {
      return new ArrayList<RestTfvcPendingDeleteEntry>();
    }
    try {
      Field field = state.getClass().getField("REST_PENDING_DELETES");
      Object value = field.get(state);
      return value instanceof List
          ? copyEntries((List<RestTfvcPendingDeleteEntry>)value)
          : new ArrayList<RestTfvcPendingDeleteEntry>();
    } catch (NoSuchFieldException e) {
      return new ArrayList<RestTfvcPendingDeleteEntry>();
    } catch (IllegalAccessException e) {
      return new ArrayList<RestTfvcPendingDeleteEntry>();
    } catch (RuntimeException e) {
      return new ArrayList<RestTfvcPendingDeleteEntry>();
    }
  }

  public static boolean save(@Nullable TFSProjectConfiguration.ConfigurationBean state,
                             @Nullable List<RestTfvcPendingDeleteEntry> entries) {
    return saveToStateObject(state, entries);
  }

  public static boolean saveToStateObject(@Nullable Object state,
                                          @Nullable List<RestTfvcPendingDeleteEntry> entries) {
    if (state != null) {
      try {
        Field field = state.getClass().getField("REST_PENDING_DELETES");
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
                        FilePath localPath,
                        String serverPath,
                        boolean directory,
                        int baseVersion,
                        int itemId) {
    TFSProjectConfiguration.ConfigurationBean state = state(project);
    if (state == null || workspace == null || localPath == null || !isValidServerPath(serverPath)
        || baseVersion <= 0 || itemId <= 0) {
      return 0;
    }

    List<RestTfvcPendingDeleteEntry> entries = load(state);
    RestTfvcVerifiedLocalVersionStore.remove(project, workspace, localPath);
    RestTfvcPendingAddStore.remove(project, workspace, localPath);
    RestTfvcPendingRemoveStore.remove(project, workspace, localPath);
    removeMatching(entries, workspace, localPath);
    RestTfvcPendingDeleteEntry entry = new RestTfvcPendingDeleteEntry(
        workspace.getServer().getUri().toString(),
        workspace.getName(),
        workspace.getOwnerName(),
        serverPath,
        localPath.getPath(),
        directory,
        baseVersion,
        itemId,
        System.currentTimeMillis());
    if (!entry.hasRequiredTuple() || !isValidServerPath(entry.getServerPath())) {
      return 0;
    }
    entries.add(entry);
    return save(state, entries) ? 1 : 0;
  }

  @Nullable
  public static RestTfvcPendingDeleteEntry find(@Nullable Project project,
                                                WorkspaceInfo workspace,
                                                FilePath localPath) {
    TFSProjectConfiguration.ConfigurationBean state = state(project);
    if (state == null || localPath == null) {
      return null;
    }
    for (RestTfvcPendingDeleteEntry entry : load(state)) {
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
    List<RestTfvcPendingDeleteEntry> entries = load(state);
    int removed = removeMatching(entries, workspace, localPath);
    if (removed > 0) {
      save(state, entries);
    }
    return removed;
  }

  public static boolean isValidServerPath(String serverPath) {
    return RestTfvcPendingAddStore.isValidServerPath(serverPath);
  }

  private static int removeMatching(List<RestTfvcPendingDeleteEntry> entries,
                                    WorkspaceInfo workspace,
                                    FilePath localPath) {
    int removed = 0;
    for (Iterator<RestTfvcPendingDeleteEntry> iterator = entries.iterator(); iterator.hasNext();) {
      RestTfvcPendingDeleteEntry entry = iterator.next();
      if (matchesWorkspace(entry, workspace) && localPath != null && samePath(entry.getLocalPath(), localPath.getPath())) {
        iterator.remove();
        removed++;
      }
    }
    return removed;
  }

  private static boolean matchesWorkspace(RestTfvcPendingDeleteEntry entry, WorkspaceInfo workspace) {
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
