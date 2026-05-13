package org.jetbrains.tfsIntegration.ui;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

final class ChangesetsTableRowMapper {
  private ChangesetsTableRowMapper() {
  }

  static List<TfvcChangesetUiModel> fromLegacyChangesets(List<?> changesets) {
    if (changesets == null || changesets.isEmpty()) {
      return Collections.emptyList();
    }
    List<TfvcChangesetUiModel> rows = new ArrayList<TfvcChangesetUiModel>(changesets.size());
    for (Object changeset : changesets) {
      TfvcChangesetUiModel row = fromLegacyChangeset(changeset);
      if (row != null) {
        rows.add(row);
      }
    }
    return rows;
  }

  static TfvcChangesetUiModel fromLegacyChangeset(Object changeset) {
    if (changeset == null) {
      return null;
    }
    return new TfvcChangesetUiModel(
        ((Number)invoke(changeset, "getCset")).intValue(),
        formatDate((Calendar)invoke(changeset, "getDate")),
        stripDomain((String)invoke(changeset, "getOwner")),
        (String)invoke(changeset, "getComment"));
  }

  private static Object invoke(Object target, String methodName) {
    try {
      Method method = target.getClass().getMethod(methodName);
      return method.invoke(target);
    } catch (NoSuchMethodException e) {
      throw new IllegalArgumentException("Unsupported changeset row object", e);
    } catch (IllegalAccessException e) {
      throw new IllegalArgumentException("Unreadable changeset row object", e);
    } catch (InvocationTargetException e) {
      throw new IllegalArgumentException("Failed to read changeset row object", e);
    }
  }

  private static String formatDate(Calendar date) {
    return date == null ? "" : DateFormat.getDateTimeInstance().format(date.getTime());
  }

  private static String stripDomain(String value) {
    if (value == null) {
      return "";
    }
    int slash = value.indexOf('\\');
    return slash >= 0 && slash + 1 < value.length() ? value.substring(slash + 1) : value;
  }
}
