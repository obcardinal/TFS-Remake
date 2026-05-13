package org.jetbrains.tfsIntegration.core;

import java.util.ArrayList;
import java.lang.reflect.Field;
import java.util.List;
import org.jetbrains.annotations.Nullable;

public final class RestTfvcWorkspaceMappingStore {
  private RestTfvcWorkspaceMappingStore() {
  }

  public static List<RestTfvcWorkspaceMapping> copyMappings(@Nullable List<RestTfvcWorkspaceMapping> mappings) {
    List<RestTfvcWorkspaceMapping> result = new ArrayList<RestTfvcWorkspaceMapping>();
    if (mappings != null) {
      for (RestTfvcWorkspaceMapping mapping : mappings) {
        if (mapping != null) {
          result.add(new RestTfvcWorkspaceMapping(
              mapping.getServerUri(),
              mapping.getWorkspaceName(),
              mapping.getServerPath(),
              mapping.getLocalPath(),
              mapping.isActive()));
        }
      }
    }
    return result;
  }

  public static List<RestTfvcWorkspaceMapping> load(@Nullable TFSProjectConfiguration.ConfigurationBean state) {
    return loadFromStateObject(state);
  }

  @SuppressWarnings("unchecked")
  public static List<RestTfvcWorkspaceMapping> loadFromStateObject(@Nullable Object state) {
    if (state == null) {
      return new ArrayList<RestTfvcWorkspaceMapping>();
    }
    try {
      Field field = state.getClass().getField("REST_CHECKIN_MAPPINGS");
      Object value = field.get(state);
      return value instanceof List
          ? copyMappings((List<RestTfvcWorkspaceMapping>)value)
          : new ArrayList<RestTfvcWorkspaceMapping>();
    } catch (NoSuchFieldException e) {
      return new ArrayList<RestTfvcWorkspaceMapping>();
    } catch (IllegalAccessException e) {
      return new ArrayList<RestTfvcWorkspaceMapping>();
    } catch (RuntimeException e) {
      return new ArrayList<RestTfvcWorkspaceMapping>();
    }
  }

  public static void save(@Nullable TFSProjectConfiguration.ConfigurationBean state,
                          @Nullable List<RestTfvcWorkspaceMapping> mappings) {
    saveToStateObject(state, mappings);
  }

  public static void saveToStateObject(@Nullable Object state, @Nullable List<RestTfvcWorkspaceMapping> mappings) {
    if (state != null) {
      try {
        Field field = state.getClass().getField("REST_CHECKIN_MAPPINGS");
        field.set(state, copyMappings(mappings));
      } catch (NoSuchFieldException e) {
        // Older patched-source test classpaths may not expose this field.
      } catch (IllegalAccessException e) {
        // Keep persistence best-effort and non-mutating on inaccessible state.
      } catch (RuntimeException e) {
        // Invalid persisted state should not trigger legacy fallback or mapping fabrication.
      }
    }
  }
}
