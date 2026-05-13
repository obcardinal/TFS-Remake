package org.jetbrains.tfsIntegration.checkin;

import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class PolicyFailure {
  @NotNull
  private final PolicyBase myPolicy;
  @NotNull
  private final String myMessage;
  @Nullable
  private final String myTooltipText;

  public PolicyFailure(@NotNull PolicyBase policy, @NotNull String message) {
    this(checkNotNullParameter(policy, "policy", "<init>"),
        checkNotNullParameter(message, "message", "<init>"),
        null);
  }

  public PolicyFailure(@NotNull PolicyBase policy, @NotNull String message, @Nullable String tooltipText) {
    myPolicy = checkNotNullParameter(policy, "policy", "<init>");
    myMessage = checkNotNullParameter(message, "message", "<init>");
    myTooltipText = tooltipText;
  }

  @NotNull
  public String getMessage() {
    if (myMessage == null) {
      reportNullReturn("getMessage");
    }
    return myMessage;
  }

  @Nullable
  public String getTooltipText() {
    return myTooltipText;
  }

  public void activate(@NotNull Project project) {
    myPolicy.activate(checkNotNullParameter(project, "project", "activate"), this);
  }

  public String getPolicyName() {
    return myPolicy.getPolicyType().getName();
  }

  private static <T> T checkNotNullParameter(T value, String parameterName, String methodName) {
    if (value == null) {
      throw new IllegalArgumentException(String.format(
          "Argument for @NotNull parameter '%s' of %s.%s must not be null",
          parameterName,
          "org/jetbrains/tfsIntegration/checkin/PolicyFailure",
          methodName
      ));
    }
    return value;
  }

  private static void reportNullReturn(String methodName) {
    throw new IllegalStateException(String.format(
        "@NotNull method %s.%s must not return null",
        "org/jetbrains/tfsIntegration/checkin/PolicyFailure",
        methodName
    ));
  }
}
