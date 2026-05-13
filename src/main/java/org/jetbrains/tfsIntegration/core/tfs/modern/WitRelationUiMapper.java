package org.jetbrains.tfsIntegration.core.tfs.modern;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import org.jetbrains.tfsIntegration.ui.WorkItemRelationRow;
import org.jetbrains.tfsIntegration.wit.WitQueryResult;
import org.jetbrains.tfsIntegration.wit.WitUnsupportedOperationException;
import org.jetbrains.tfsIntegration.wit.WitWorkItemRelation;

public final class WitRelationUiMapper {
  private WitRelationUiMapper() {
  }

  public static List<WorkItemRelationRow> toUiRows(WitQueryResult queryResult)
      throws WitUnsupportedOperationException {
    if (queryResult == null || !queryResult.isRelationQuery()) {
      throw new WitUnsupportedOperationException("Only WIT relation query results can be mapped to relation rows.");
    }
    if (isTree(queryResult.getQueryType())) {
      return treeRows(queryResult.getWorkItemRelations());
    }
    if (isOneHop(queryResult.getQueryType())) {
      return oneHopRows(queryResult.getWorkItemRelations());
    }
    throw new WitUnsupportedOperationException("Unsupported WIT relation query type: " + queryResult.getQueryType());
  }

  private static List<WorkItemRelationRow> treeRows(List<WitWorkItemRelation> relations)
      throws WitUnsupportedOperationException {
    List<WorkItemRelationRow> result = new ArrayList<WorkItemRelationRow>();
    for (WitWorkItemRelation relation : relations) {
      int sourceId = sourceIdOrRoot(relation);
      int targetId = targetId(relation, false);
      result.add(new WorkItemRelationRow(sourceId, targetId, relation.getRel(), relation.getIndex(),
          false, relation.isRoot(), relation.getUrl()));
    }
    return result;
  }

  private static List<WorkItemRelationRow> oneHopRows(List<WitWorkItemRelation> relations)
      throws WitUnsupportedOperationException {
    List<WorkItemRelationRow> edges = new ArrayList<WorkItemRelationRow>();
    for (WitWorkItemRelation relation : relations) {
      int sourceId = sourceIdOrRoot(relation);
      int targetId = targetId(relation, true);
      if (targetId == 0) {
        continue;
      }
      edges.add(new WorkItemRelationRow(sourceId, targetId, relation.getRel(), relation.getIndex(),
          false, relation.isRoot(), relation.getUrl()));
    }
    Collections.sort(edges, new Comparator<WorkItemRelationRow>() {
      @Override
      public int compare(WorkItemRelationRow left, WorkItemRelationRow right) {
        int sourceDiff = left.getSourceId() - right.getSourceId();
        if (sourceDiff != 0) {
          return sourceDiff;
        }
        return left.getTargetId() - right.getTargetId();
      }
    });
    List<WorkItemRelationRow> result = new ArrayList<WorkItemRelationRow>();
    int lastPositiveSource = -1;
    for (WorkItemRelationRow edge : edges) {
      int sourceId = edge.getSourceId();
      if (sourceId > 0 && sourceId != lastPositiveSource) {
        result.add(WorkItemRelationRow.root(sourceId, edge.getIndex(), edge.isRawSourceWasNull()));
        lastPositiveSource = sourceId;
      }
      result.add(edge);
    }
    return result;
  }

  private static int sourceIdOrRoot(WitWorkItemRelation relation) throws WitUnsupportedOperationException {
    if (relation == null) {
      throw new WitUnsupportedOperationException("WIT relation row is missing.");
    }
    int sourceId = relation.getSourceIdOrRoot();
    if (sourceId < 0) {
      throw new WitUnsupportedOperationException("WIT relation source id is negative.");
    }
    return sourceId;
  }

  private static int targetId(WitWorkItemRelation relation, boolean allowZeroTarget)
      throws WitUnsupportedOperationException {
    Integer target = relation.getTargetId();
    if (target == null) {
      throw new WitUnsupportedOperationException("WIT relation target id is missing.");
    }
    int targetId = target.intValue();
    if (targetId < 0 || (!allowZeroTarget && targetId == 0)) {
      throw new WitUnsupportedOperationException("WIT relation target id is invalid: " + targetId);
    }
    return targetId;
  }

  private static boolean isTree(String queryType) {
    return "tree".equalsIgnoreCase(queryType);
  }

  private static boolean isOneHop(String queryType) {
    return "oneHop".equalsIgnoreCase(queryType) || "one-hop".equalsIgnoreCase(queryType);
  }
}
