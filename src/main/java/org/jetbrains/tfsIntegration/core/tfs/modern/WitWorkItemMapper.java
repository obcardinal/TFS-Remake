package org.jetbrains.tfsIntegration.core.tfs.modern;

import java.util.Map;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItem;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItemField;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItemState;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItemType;
import org.jetbrains.tfsIntegration.tfvc.Json;
import org.jetbrains.tfsIntegration.wit.WitWorkItem;

public final class WitWorkItemMapper {
  private WitWorkItemMapper() {
  }

  public static WorkItem toLegacy(WitWorkItem item) {
    return new WorkItem(
        item.getId(),
        fieldText(item, WorkItemField.ASSIGNED_TO),
        WorkItemState.from(fieldText(item, WorkItemField.STATE)),
        fieldText(item, WorkItemField.TITLE),
        revision(item),
        WorkItemType.from(fieldText(item, WorkItemField.TYPE)),
        fieldText(item, WorkItemField.REASON)
    );
  }

  private static int revision(WitWorkItem item) {
    Object value = item.getField(WorkItemField.REVISION.getSerialized());
    Integer revision = Json.asIntegerOrNull(value);
    return revision == null || revision.intValue() == 0 ? item.getRevision() : revision.intValue();
  }

  private static String fieldText(WitWorkItem item, WorkItemField field) {
    return valueText(item.getField(field.getSerialized()));
  }

  @SuppressWarnings("unchecked")
  private static String valueText(Object value) {
    if (value == null) {
      return "";
    }
    if (value instanceof Map) {
      Map<String, Object> object = (Map<String, Object>) value;
      String displayName = Json.asString(object.get("displayName"));
      if (hasText(displayName)) {
        return displayName;
      }
      String uniqueName = Json.asString(object.get("uniqueName"));
      return uniqueName == null ? "" : uniqueName;
    }
    return value.toString();
  }

  private static boolean hasText(String value) {
    return value != null && !value.trim().isEmpty();
  }
}
