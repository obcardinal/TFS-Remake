package org.jetbrains.tfsIntegration.checkin;

import com.intellij.openapi.extensions.ExtensionPointName;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import java.text.MessageFormat;
import org.jdom.Element;
import org.jetbrains.annotations.NotNull;

public abstract class PolicyBase {
  public static final ExtensionPointName<PolicyBase> EP_NAME = new ExtensionPointName<>("TFS.checkinPolicy");
  protected static final PolicyFailure[] NO_FAILURES = new PolicyFailure[0];

  @NotNull
  public abstract PolicyType getPolicyType();

  public abstract PolicyFailure[] evaluate(@NotNull PolicyContext context, @NotNull ProgressIndicator progressIndicator);

  public abstract boolean canEdit();

  public abstract boolean edit(Project project);

  public abstract void loadState(@NotNull Element element);

  public abstract void saveState(@NotNull Element element);

  public void activate(@NotNull Project project, @NotNull PolicyFailure policyFailure) {
    checkNotNullParameter(project, "project");
    checkNotNullParameter(policyFailure, "policyFailure");

    String message;
    if (policyFailure.getTooltipText() != null) {
      message = MessageFormat.format("{0}\n\n{1}", policyFailure.getMessage(), policyFailure.getTooltipText());
    }
    else {
      message = policyFailure.getMessage();
    }
    Messages.showWarningDialog(project, message, "Checkin Policy Warning");
  }

  private static <T> T checkNotNullParameter(T value, String parameterName) {
    if (value == null) {
      throw new IllegalArgumentException(String.format(
          "Argument for @NotNull parameter '%s' of %s.%s must not be null",
          parameterName,
          "org/jetbrains/tfsIntegration/checkin/PolicyBase",
          "activate"
      ));
    }
    return value;
  }
}
