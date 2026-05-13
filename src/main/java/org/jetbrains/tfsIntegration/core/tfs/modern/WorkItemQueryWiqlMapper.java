package org.jetbrains.tfsIntegration.core.tfs.modern;

import com.microsoft.schemas.teamfoundation._2005._06.workitemtracking.clientservices._03.Expression_type0;
import com.microsoft.schemas.teamfoundation._2005._06.workitemtracking.clientservices._03.GroupOperatorType;
import com.microsoft.schemas.teamfoundation._2005._06.workitemtracking.clientservices._03.GroupType;
import com.microsoft.schemas.teamfoundation._2005._06.workitemtracking.clientservices._03.OperatorType;
import com.microsoft.schemas.teamfoundation._2005._06.workitemtracking.clientservices._03.Query_type0E;
import java.util.HashSet;
import java.util.Set;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItemField;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItemsQuery;

public final class WorkItemQueryWiqlMapper {
  private static final Set<String> SUPPORTED_COLUMNS = supportedColumns();

  private WorkItemQueryWiqlMapper() {
  }

  public static Decision map(Query_type0E query) {
    if (query == null) {
      return Decision.unsupported("query is null");
    }
    String where;
    if (query.getExpression() != null && query.getGroup() == null) {
      Part part = expression(query.getExpression());
      if (!part.supported) {
        return Decision.unsupported(part.reason);
      }
      where = part.wiql;
    } else if (query.getGroup() != null && query.getExpression() == null) {
      Part part = group(query.getGroup());
      if (!part.supported) {
        return Decision.unsupported(part.reason);
      }
      where = part.wiql;
    } else {
      return Decision.unsupported("query must contain exactly one expression or one group");
    }
    if (!hasText(where)) {
      return Decision.unsupported("query does not contain a supported predicate");
    }
    return Decision.supported("SELECT [System.Id] FROM WorkItems WHERE " + where + " ORDER BY [System.Id]");
  }

  public static String toWiql(Query_type0E query) {
    Decision decision = map(query);
    return decision.isSupported() ? decision.getWiql() : null;
  }

  private static Part group(GroupType group) {
    if (group == null) {
      return Part.unsupported("group is null");
    }
    if (!GroupOperatorType.And.equals(group.getGroupOperator())) {
      return Part.unsupported("unsupported group operator");
    }
    GroupType[] groups = group.getGroup();
    if (groups != null && groups.length > 0) {
      return Part.unsupported("nested groups are not supported for legacy WIT query mapping");
    }

    StringBuilder result = new StringBuilder();
    Expression_type0[] expressions = group.getExpression();
    if (expressions != null) {
      for (int i = 0; i < expressions.length; i++) {
        Part part = expression(expressions[i]);
        if (!part.supported) {
          return part;
        }
        appendPart(result, part.wiql, " AND ");
      }
    }
    return result.length() == 0
        ? Part.unsupported("group does not contain a supported predicate")
        : Part.supported(result.toString());
  }

  private static void appendPart(StringBuilder result, String part, String joiner) {
    if (!hasText(part)) {
      return;
    }
    if (result.length() > 0) {
      result.append(joiner);
    }
    result.append(part);
  }

  private static Part expression(Expression_type0 expression) {
    if (expression == null) {
      return Part.unsupported("expression is null");
    }
    if (!SUPPORTED_COLUMNS.contains(expression.getColumn())) {
      return Part.unsupported("unsupported field: " + expression.getColumn());
    }
    if (WorkItemField.ID.getSerialized().equals(expression.getColumn())) {
      return idExpression(expression);
    }
    if (WorkItemField.ASSIGNED_TO.getSerialized().equals(expression.getColumn()) ||
        WorkItemField.STATE.getSerialized().equals(expression.getColumn())) {
      return stringEqualsExpression(expression);
    }
    return Part.unsupported("unsupported field: " + expression.getColumn());
  }

  private static Part stringEqualsExpression(Expression_type0 expression) {
    if (!OperatorType.equals.equals(expression.getOperator())) {
      return Part.unsupported("unsupported operator for field " + expression.getColumn());
    }
    String text = expression.getString();
    if (text == null) {
      return Part.unsupported("unsupported literal for field " + expression.getColumn());
    }
    if (WorkItemField.ASSIGNED_TO.getSerialized().equals(expression.getColumn()) &&
        WorkItemsQuery.CURRENT_USER_MACRO.equals(text)) {
      return Part.supported("[" + expression.getColumn() + "] = " + WorkItemsQuery.CURRENT_USER_MACRO);
    }
    return Part.supported("[" + expression.getColumn() + "] = '" + text.replace("'", "''") + "'");
  }

  private static Part idExpression(Expression_type0 expression) {
    if (!OperatorType.equalsGreater.equals(expression.getOperator())) {
      return Part.unsupported("unsupported operator for field " + expression.getColumn());
    }
    if (expression.getString() != null || expression.getDateTime() != null) {
      return Part.unsupported("unsupported literal for field " + expression.getColumn());
    }
    if (expression.getNumber() != 0) {
      return Part.unsupported("unsupported id lower bound");
    }
    return Part.supported("[" + expression.getColumn() + "] >= 0");
  }

  private static Set<String> supportedColumns() {
    Set<String> result = new HashSet<String>();
    result.add(WorkItemField.ASSIGNED_TO.getSerialized());
    result.add(WorkItemField.STATE.getSerialized());
    result.add(WorkItemField.ID.getSerialized());
    return result;
  }

  private static boolean hasText(String value) {
    return value != null && !value.trim().isEmpty();
  }

  public static final class Decision {
    private final boolean supported;
    private final String wiql;
    private final String reason;

    private Decision(boolean supported, String wiql, String reason) {
      this.supported = supported;
      this.wiql = wiql;
      this.reason = reason;
    }

    private static Decision supported(String wiql) {
      return new Decision(true, wiql, null);
    }

    private static Decision unsupported(String reason) {
      return new Decision(false, null, reason);
    }

    public boolean isSupported() {
      return supported;
    }

    public String getWiql() {
      return wiql;
    }

    public String getReason() {
      return reason;
    }
  }

  private static final class Part {
    private final boolean supported;
    private final String wiql;
    private final String reason;

    private Part(boolean supported, String wiql, String reason) {
      this.supported = supported;
      this.wiql = wiql;
      this.reason = reason;
    }

    private static Part supported(String wiql) {
      return new Part(true, wiql, null);
    }

    private static Part unsupported(String reason) {
      return new Part(false, null, reason);
    }
  }
}
