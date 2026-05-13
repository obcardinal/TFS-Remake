package org.jetbrains.tfsIntegration.ui;

import java.lang.reflect.Method;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

public final class LabelsTableRowMapper {
  private LabelsTableRowMapper() {
  }

  public static List<TfvcLabelUiModel> fromLegacyLabels(List<?> labels) {
    if (labels == null || labels.isEmpty()) {
      return Collections.emptyList();
    }

    List<TfvcLabelUiModel> rows = new ArrayList<TfvcLabelUiModel>(labels.size());
    for (Object label : labels) {
      rows.add(fromLegacyLabel(label));
    }
    return rows;
  }

  public static TfvcLabelUiModel fromLegacyLabel(Object label) {
    if (label == null) {
      return new TfvcLabelUiModel("", "", "", "");
    }
    String ownerDisplay = text(invoke(label, "getOwnerdisp"));
    String owner = ownerDisplay.trim().isEmpty() ? text(invoke(label, "getOwner")) : ownerDisplay;
    return new TfvcLabelUiModel(
        text(invoke(label, "getLid")),
        text(invoke(label, "getName")),
        text(invoke(label, "getScope")),
        owner,
        text(invoke(label, "getComment")),
        dateText(invoke(label, "getDate")),
        "");
  }

  private static Object invoke(Object target, String methodName) {
    try {
      Method method = target.getClass().getMethod(methodName);
      return method.invoke(target);
    } catch (ReflectiveOperationException e) {
      return null;
    }
  }

  private static String text(Object value) {
    return value == null ? "" : String.valueOf(value);
  }

  private static String dateText(Object value) {
    if (value == null) {
      return "";
    }
    if (value instanceof Date) {
      return DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format((Date)value);
    }
    try {
      Method getTime = value.getClass().getMethod("getTime");
      Object date = getTime.invoke(value);
      if (date instanceof Date) {
        return DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format((Date)date);
      }
    } catch (ReflectiveOperationException ignored) {
      // Fall through to a safe string representation for unknown date-like values.
    }
    return String.valueOf(value);
  }
}
