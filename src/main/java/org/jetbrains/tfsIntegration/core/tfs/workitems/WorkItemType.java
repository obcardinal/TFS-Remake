package org.jetbrains.tfsIntegration.core.tfs.workitems;

import java.util.HashMap;
import java.util.Map;
import org.jetbrains.annotations.NonNls;
import org.jetbrains.annotations.NotNull;

public class WorkItemType {
  private static final Map<String, WorkItemType> ourAllTypes = new HashMap<String, WorkItemType>();

  public static final WorkItemType BUG = register("Bug");
  public static final WorkItemType TASK = register("Task");

  @NonNls
  @NotNull
  private final String myName;

  private WorkItemType(@NonNls @NotNull String name) {
    myName = name;
  }

  @NotNull
  public String getName() {
    return myName;
  }

  @NotNull
  public static WorkItemType from(@NotNull String typeName) {
    return register(typeName);
  }

  @NotNull
  private static synchronized WorkItemType register(@NotNull String typeName) {
    WorkItemType result = ourAllTypes.get(typeName);
    if (result == null) {
      result = new WorkItemType(typeName);
      ourAllTypes.put(typeName, result);
    }
    return result;
  }

  @Override
  public String toString() {
    return myName;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof WorkItemType)) {
      return false;
    }
    WorkItemType type = (WorkItemType) o;
    return myName.equals(type.myName);
  }

  @Override
  public int hashCode() {
    return myName.hashCode();
  }
}
