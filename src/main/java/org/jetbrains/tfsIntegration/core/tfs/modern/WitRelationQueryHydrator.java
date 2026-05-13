package org.jetbrains.tfsIntegration.core.tfs.modern;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItem;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItemField;
import org.jetbrains.tfsIntegration.wit.WitClient;
import org.jetbrains.tfsIntegration.wit.WitException;
import org.jetbrains.tfsIntegration.wit.WitQueryResult;
import org.jetbrains.tfsIntegration.wit.WitUnsupportedOperationException;
import org.jetbrains.tfsIntegration.wit.WitWorkItem;

public final class WitRelationQueryHydrator {
  private static final int WORK_ITEM_BATCH_SIZE = 200;

  private WitRelationQueryHydrator() {
  }

  public static HydratedResult hydrate(WitClient client, WitQueryResult queryResult)
      throws IOException, InterruptedException, WitException {
    if (queryResult == null || !queryResult.isRelationQuery()) {
      throw new WitUnsupportedOperationException("Only WIT relation query results can be hydrated.");
    }
    List<Integer> requestedIds = collectUniqueRelationIds(queryResult);
    Map<Integer, WorkItem> itemsById = new LinkedHashMap<Integer, WorkItem>();
    if (!requestedIds.isEmpty()) {
      List<String> fields = workItemFields();
      for (int start = 0; start < requestedIds.size(); start += WORK_ITEM_BATCH_SIZE) {
        int end = Math.min(start + WORK_ITEM_BATCH_SIZE, requestedIds.size());
        List<WitWorkItem> items = client.getWorkItemsBatch(requestedIds.subList(start, end), fields, "None", "Omit");
        for (WitWorkItem item : items) {
          itemsById.put(Integer.valueOf(item.getId()), WitWorkItemMapper.toLegacy(item));
        }
      }
    }
    return new HydratedResult(queryResult, requestedIds, itemsById);
  }

  public static List<Integer> collectUniqueRelationIds(WitQueryResult queryResult) {
    Set<Integer> ids = new LinkedHashSet<Integer>();
    if (queryResult == null) {
      return new ArrayList<Integer>();
    }
    ids.addAll(queryResult.getRelationWorkItemIds());
    return new ArrayList<Integer>(ids);
  }

  private static List<String> workItemFields() {
    List<String> result = new ArrayList<String>();
    result.add(WorkItemField.ID.getSerialized());
    result.add(WorkItemField.STATE.getSerialized());
    result.add(WorkItemField.TITLE.getSerialized());
    result.add(WorkItemField.TYPE.getSerialized());
    result.add(WorkItemField.REASON.getSerialized());
    result.add(WorkItemField.REVISION.getSerialized());
    result.add(WorkItemField.ASSIGNED_TO.getSerialized());
    return result;
  }

  public static final class HydratedResult {
    private final WitQueryResult queryResult;
    private final List<Integer> requestedIds;
    private final Map<Integer, WorkItem> itemsById;
    private final List<Integer> missingIds;

    private HydratedResult(WitQueryResult queryResult, List<Integer> requestedIds, Map<Integer, WorkItem> itemsById) {
      this.queryResult = queryResult;
      this.requestedIds = Collections.unmodifiableList(new ArrayList<Integer>(requestedIds));
      this.itemsById = Collections.unmodifiableMap(new LinkedHashMap<Integer, WorkItem>(itemsById));
      this.missingIds = Collections.unmodifiableList(missingIds(requestedIds, itemsById));
    }

    public WitQueryResult getQueryResult() {
      return queryResult;
    }

    public List<Integer> getRequestedIds() {
      return requestedIds;
    }

    public Map<Integer, WorkItem> getItemsById() {
      return itemsById;
    }

    public List<Integer> getMissingIds() {
      return missingIds;
    }

    public List<WorkItem> getWorkItems() {
      return new ArrayList<WorkItem>(itemsById.values());
    }

    private static List<Integer> missingIds(List<Integer> requestedIds, Map<Integer, WorkItem> itemsById) {
      List<Integer> missing = new ArrayList<Integer>();
      for (Integer id : requestedIds) {
        if (!itemsById.containsKey(id)) {
          missing.add(id);
        }
      }
      return missing;
    }
  }
}
