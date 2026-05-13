package org.jetbrains.tfsIntegration.checkin;

import org.jdom.Element;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class StatefulPolicyDescriptor extends PolicyDescriptor {
  public static final String DEFAULT_PRIORITY = "0";

  @NotNull
  private Element myConfiguration;
  private final List<String> myScope;
  @NotNull
  private final String myPriority;
  @Nullable
  private final String myLongDescription;

  public StatefulPolicyDescriptor(@NotNull PolicyType type,
                                  boolean enabled,
                                  @NotNull Element configuration,
                                  List<String> scope,
                                  @NotNull String priority,
                                  @Nullable String longDescription) {
    super(checkNotNullParameter(type, "type", "<init>"), enabled);
    myConfiguration = checkNotNullParameter(configuration, "configuration", "<init>");
    myScope = scope;
    myPriority = checkNotNullParameter(priority, "priority", "<init>");
    myLongDescription = longDescription;
  }

  @NotNull
  public Element getConfiguration() {
    if (myConfiguration == null) {
      reportNullReturn("getConfiguration");
    }
    return myConfiguration;
  }

  public List<String> getScope() {
    return myScope;
  }

  @NotNull
  public String getPriority() {
    if (myPriority == null) {
      reportNullReturn("getPriority");
    }
    return myPriority;
  }

  @NotNull
  public String getLongDescription() {
    return myLongDescription != null ? myLongDescription : PolicyType.DEFAULT_DESCRIPTION;
  }

  public void setConfiguration(@NotNull Element configuration) {
    myConfiguration = checkNotNullParameter(configuration, "configuration", "setConfiguration");
  }

  private static <T> T checkNotNullParameter(T value, String parameterName, String methodName) {
    if (value == null) {
      throw new IllegalArgumentException(String.format(
        "Argument for @NotNull parameter '%s' of %s.%s must not be null",
        parameterName,
        "org/jetbrains/tfsIntegration/checkin/StatefulPolicyDescriptor",
        methodName
      ));
    }
    return value;
  }

  private static void reportNullReturn(String methodName) {
    throw new IllegalStateException(String.format(
      "@NotNull method %s.%s must not return null",
      "org/jetbrains/tfsIntegration/checkin/StatefulPolicyDescriptor",
      methodName
    ));
  }
}
