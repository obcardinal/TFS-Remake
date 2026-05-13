package org.jetbrains.tfsIntegration.ui;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jetbrains.tfsIntegration.core.tfs.locks.LockItemModel;

public final class LockItemTableRowMapper {
  private LockItemTableRowMapper() {
  }

  public static List<LockItemModel> sortedPayload(List<LockItemModel> items) {
    if (items == null || items.isEmpty()) {
      return Collections.emptyList();
    }
    List<LockItemModel> result = new ArrayList<LockItemModel>(items);
    Collections.sort(result, LockItemModel.LOCK_ITEM_PARENT_FIRST);
    return result;
  }

  public static List<LockItemTableRow> fromLockItems(List<LockItemModel> items) {
    if (items == null || items.isEmpty()) {
      return Collections.emptyList();
    }
    List<LockItemTableRow> rows = new ArrayList<LockItemTableRow>(items.size());
    for (LockItemModel item : items) {
      rows.add(fromLockItem(item));
    }
    return rows;
  }

  public static LockItemTableRow fromLockItem(LockItemModel item) {
    if (item == null) {
      return new LockItemTableRow(null, "", false, "", "");
    }
    Object extended = invoke(item, "getExtendedItem");
    Object lock = invoke(extended, "getLock");
    Object type = invoke(extended, "getType");
    String lockOwner = item.getLockOwner();
    return new LockItemTableRow(
        item.getSelectionStatus(),
        text(invoke(extended, "getSitem")),
        "Folder".equalsIgnoreCase(text(type)),
        lock == null ? "" : text(invoke(lock, "getValue")),
        lockOwner == null ? "" : lockOwner);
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

  private static String text(Object value) {
    return value == null ? "" : String.valueOf(value);
  }
}
