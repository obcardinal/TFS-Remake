package org.jetbrains.tfsIntegration.core.tfs.workitems;

import com.microsoft.schemas.teamfoundation._2005._06.workitemtracking.clientservices._03.Expression_type0;
import com.microsoft.schemas.teamfoundation._2005._06.workitemtracking.clientservices._03.GroupOperatorType;
import com.microsoft.schemas.teamfoundation._2005._06.workitemtracking.clientservices._03.GroupType;
import com.microsoft.schemas.teamfoundation._2005._06.workitemtracking.clientservices._03.OperatorType;
import com.microsoft.schemas.teamfoundation._2005._06.workitemtracking.clientservices._03.Query_type0E;
import java.util.List;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public enum WorkItemsQuery {
  AllMyActive("All My Active Work Items") {
    @Override
    public List<WorkItem> queryWorkItems(ServerInfo server, Object projectOrComponent, String progressTitle)
        throws TfsException {
      GroupType group = new GroupType();
      group.setGroupOperator(GroupOperatorType.And);
      group.setExpression(new Expression_type0[] {
          assignedToCurrentUserExpression(),
          stateExpression(WorkItemState.ACTIVE.getName())
      });
      Query_type0E query = new Query_type0E();
      query.setGroup(group);
      return queryWorkItems(server, query, projectOrComponent, progressTitle);
    }
  },

  AllMy("All My Work Items") {
    @Override
    public List<WorkItem> queryWorkItems(ServerInfo server, Object projectOrComponent, String progressTitle)
        throws TfsException {
      Query_type0E query = new Query_type0E();
      query.setExpression(assignedToCurrentUserExpression());
      return queryWorkItems(server, query, projectOrComponent, progressTitle);
    }
  },

  AllActive("All Active Work Items") {
    @Override
    public List<WorkItem> queryWorkItems(ServerInfo server, Object projectOrComponent, String progressTitle)
        throws TfsException {
      Query_type0E query = new Query_type0E();
      query.setExpression(stateExpression(WorkItemState.ACTIVE.getName()));
      return queryWorkItems(server, query, projectOrComponent, progressTitle);
    }
  },

  All("All Work Items") {
    @Override
    public List<WorkItem> queryWorkItems(ServerInfo server, Object projectOrComponent, String progressTitle)
        throws TfsException {
      Expression_type0 expression = new Expression_type0();
      expression.setColumn(WorkItemField.ID.getSerialized());
      expression.setOperator(OperatorType.equalsGreater);
      expression.setNumber(0);
      Query_type0E query = new Query_type0E();
      query.setExpression(expression);
      return queryWorkItems(server, query, projectOrComponent, progressTitle);
    }
  };

  public static final String CURRENT_USER_MACRO = "@Me";

  private final String myName;

  WorkItemsQuery(String name) {
    myName = name;
  }

  @Override
  public String toString() {
    return myName;
  }

  public abstract List<WorkItem> queryWorkItems(ServerInfo server, Object projectOrComponent, String progressTitle)
      throws TfsException;

  protected static List<WorkItem> queryWorkItems(ServerInfo server, Query_type0E query, Object projectOrComponent,
                                                String progressTitle) throws TfsException {
    return server.getVCS().queryWorkItems(query, projectOrComponent, progressTitle);
  }

  private static Expression_type0 assignedToCurrentUserExpression() {
    Expression_type0 expression = new Expression_type0();
    expression.setColumn(WorkItemField.ASSIGNED_TO.getSerialized());
    expression.setOperator(OperatorType.equals);
    expression.setString(CURRENT_USER_MACRO);
    return expression;
  }

  private static Expression_type0 stateExpression(String stateName) {
    Expression_type0 expression = new Expression_type0();
    expression.setColumn(WorkItemField.STATE.getSerialized());
    expression.setOperator(OperatorType.equals);
    expression.setString(stateName);
    return expression;
  }
}
