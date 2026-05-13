package org.jetbrains.tfsIntegration.ui;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class LabelItemsTableRowMapper {
  private LabelItemsTableRowMapper() {
  }

  public static List<RestLabelItemUiModel> fromLegacyItems(List<?> items) {
    if (items == null || items.isEmpty()) {
      return Collections.emptyList();
    }

    List<RestLabelItemUiModel> rows = new ArrayList<RestLabelItemUiModel>(items.size());
    for (Object item : items) {
      rows.add(fromLegacyItem(item));
    }
    return rows;
  }

  public static RestLabelItemUiModel fromLegacyItem(Object itemAndVersion) {
    if (itemAndVersion == null) {
      return new RestLabelItemUiModel("", "", "", "", "");
    }
    Object item = invoke(itemAndVersion, "getItem");
    Object versionSpec = invoke(itemAndVersion, "getVersionSpec");
    return new RestLabelItemUiModel(
        text(invoke(item, "getItem")),
        itemTypeText(invoke(item, "getType")),
        text(invoke(item, "getItemid")),
        versionText(versionSpec),
        sizeText(invoke(item, "getLen")));
  }

  private static Object invoke(Object target, String methodName) {
    if (target == null) {
      return null;
    }
    try {
      Method method = target.getClass().getMethod(methodName);
      return method.invoke(target);
    } catch (ReflectiveOperationException e) {
      return null;
    }
  }

  private static String itemTypeText(Object type) {
    if (type == null) {
      return "";
    }
    String value = String.valueOf(invoke(type, "getValue"));
    if ("Folder".equalsIgnoreCase(value)) {
      return "Folder";
    }
    if ("File".equalsIgnoreCase(value)) {
      return "File";
    }
    String text = String.valueOf(type);
    if ("Folder".equalsIgnoreCase(text)) {
      return "Folder";
    }
    if ("File".equalsIgnoreCase(text)) {
      return "File";
    }
    return text;
  }

  private static String versionText(Object versionSpec) {
    Object presentable = invoke(versionSpec, "getPresentableString");
    return text(presentable == null ? versionSpec : presentable);
  }

  private static String sizeText(Object value) {
    if (value == null) {
      return "";
    }
    String text = String.valueOf(value);
    return "0".equals(text) ? "" : text;
  }

  private static String text(Object value) {
    return value == null ? "" : String.valueOf(value);
  }
}
