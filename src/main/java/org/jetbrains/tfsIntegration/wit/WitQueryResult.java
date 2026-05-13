package org.jetbrains.tfsIntegration.wit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jetbrains.tfsIntegration.tfvc.Json;

public final class WitQueryResult {
  private final String queryType;
  private final String queryResultType;
  private final String asOf;
  private final List<WitWorkItemReference> workItems;
  private final List<WitWorkItemRelation> workItemRelations;

  public WitQueryResult(String queryType, List<WitWorkItemReference> workItems) {
    this(queryType, null, null, workItems, Collections.<WitWorkItemRelation>emptyList());
  }

  public WitQueryResult(String queryType,
                        String queryResultType,
                        String asOf,
                        List<WitWorkItemReference> workItems,
                        List<WitWorkItemRelation> workItemRelations) {
    this.queryType = queryType;
    this.queryResultType = queryResultType;
    this.asOf = asOf;
    this.workItems = workItems == null
        ? Collections.<WitWorkItemReference>emptyList()
        : Collections.unmodifiableList(new ArrayList<WitWorkItemReference>(workItems));
    this.workItemRelations = workItemRelations == null
        ? Collections.<WitWorkItemRelation>emptyList()
        : Collections.unmodifiableList(new ArrayList<WitWorkItemRelation>(workItemRelations));
  }

  public static WitQueryResult fromJson(Object value) {
    Map<String, Object> object = Json.asObject(value);
    List<WitWorkItemRelation> relations = new ArrayList<WitWorkItemRelation>();
    List<Object> rawRelations = Json.asList(object.get("workItemRelations"));
    for (int i = 0; i < rawRelations.size(); i++) {
      relations.add(WitWorkItemRelation.fromJson(rawRelations.get(i), i));
    }
    return new WitQueryResult(Json.asString(object.get("queryType")),
        Json.asString(object.get("queryResultType")),
        Json.asString(object.get("asOf")),
        Json.mapList(object.get("workItems"), WitWorkItemReference::fromJson),
        relations);
  }

  public String getQueryType() {
    return queryType;
  }

  public String getQueryResultType() {
    return queryResultType;
  }

  public String getAsOf() {
    return asOf;
  }

  public List<WitWorkItemReference> getWorkItems() {
    return workItems;
  }

  public List<WitWorkItemRelation> getWorkItemRelations() {
    return workItemRelations;
  }

  public boolean isRelationQuery() {
    return "workItemLink".equalsIgnoreCase(queryResultType) ||
        "oneHop".equalsIgnoreCase(queryType) ||
        "tree".equalsIgnoreCase(queryType);
  }

  public List<Integer> getWorkItemIds() {
    List<Integer> result = new ArrayList<Integer>();
    for (WitWorkItemReference reference : workItems) {
      result.add(Integer.valueOf(reference.getId()));
    }
    return result;
  }

  public List<Integer> getRelationWorkItemIds() {
    Set<Integer> ids = new LinkedHashSet<Integer>();
    for (WitWorkItemRelation relation : workItemRelations) {
      addPositive(ids, relation.getSourceId());
      addPositive(ids, relation.getTargetId());
    }
    return new ArrayList<Integer>(ids);
  }

  private static void addPositive(Set<Integer> ids, Integer id) {
    if (id != null && id.intValue() > 0) {
      ids.add(id);
    }
  }
}
