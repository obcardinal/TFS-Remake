package org.jetbrains.tfsIntegration.core;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import org.jetbrains.annotations.Nullable;

public final class RestTfvcUpdateBaselineStore {
  private RestTfvcUpdateBaselineStore() {
  }

  public static List<RestTfvcUpdateBaselineEntry> copyEntries(
      @Nullable List<RestTfvcUpdateBaselineEntry> entries) {
    List<RestTfvcUpdateBaselineEntry> result = new ArrayList<RestTfvcUpdateBaselineEntry>();
    if (entries != null) {
      for (RestTfvcUpdateBaselineEntry entry : entries) {
        if (entry != null
            && entry.hasRequiredTuple()
            && RestTfvcPendingAddStore.isValidServerPath(entry.getRootServerPath())) {
          result.add(entry.copy());
        }
      }
    }
    return result;
  }

  public static List<RestTfvcUpdateBaselineEntry> load(
      @Nullable TFSProjectConfiguration.ConfigurationBean state) {
    return loadFromStateObject(state);
  }

  @SuppressWarnings("unchecked")
  public static List<RestTfvcUpdateBaselineEntry> loadFromStateObject(@Nullable Object state) {
    if (state == null) {
      return new ArrayList<RestTfvcUpdateBaselineEntry>();
    }
    try {
      Field field = state.getClass().getField("REST_UPDATE_BASELINES");
      Object value = field.get(state);
      return value instanceof List
          ? copyEntries((List<RestTfvcUpdateBaselineEntry>)value)
          : new ArrayList<RestTfvcUpdateBaselineEntry>();
    } catch (NoSuchFieldException e) {
      return new ArrayList<RestTfvcUpdateBaselineEntry>();
    } catch (IllegalAccessException e) {
      return new ArrayList<RestTfvcUpdateBaselineEntry>();
    } catch (RuntimeException e) {
      return new ArrayList<RestTfvcUpdateBaselineEntry>();
    }
  }

  public static boolean save(@Nullable TFSProjectConfiguration.ConfigurationBean state,
                             @Nullable List<RestTfvcUpdateBaselineEntry> entries) {
    return saveToStateObject(state, entries);
  }

  public static boolean saveToStateObject(@Nullable Object state,
                                          @Nullable List<RestTfvcUpdateBaselineEntry> entries) {
    if (state != null) {
      try {
        Field field = state.getClass().getField("REST_UPDATE_BASELINES");
        field.set(state, copyEntries(entries));
        return true;
      } catch (NoSuchFieldException e) {
        // Older patched-source test classpaths may not expose this field.
      } catch (IllegalAccessException e) {
        // Keep persistence best-effort and non-mutating on inaccessible state.
      } catch (RuntimeException e) {
        // Invalid persisted state should not break Update Project.
      }
    }
    return false;
  }
}
