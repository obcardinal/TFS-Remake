package org.jetbrains.tfsIntegration.checkin;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.project.Project;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jdom.Element;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class CheckinPoliciesManager {
  private static final Logger LOG = Logger.getInstance(CheckinPoliciesManager.class);

  private static List<PolicyBase> ourInstalledPolicies;

  public static final PolicyBase DUMMY_POLICY = new PolicyBase() {
    final PolicyType DUMMY = new PolicyType("DUMMY_POLICY", "", "", "");

    @Override
    @NotNull
    public PolicyType getPolicyType() {
      return DUMMY;
    }

    @Override
    public PolicyFailure[] evaluate(@NotNull PolicyContext context, @NotNull ProgressIndicator progressIndicator) {
      checkDummyParameter(context, "policycontext", "evaluate");
      checkDummyParameter(progressIndicator, "progressIndicator", "evaluate");
      return new PolicyFailure[0];
    }

    @Override
    public boolean canEdit() {
      return false;
    }

    @Override
    public boolean edit(Project project) {
      return false;
    }

    @Override
    public void loadState(@NotNull Element element) {
      checkDummyParameter(element, "element", "loadState");
    }

    @Override
    public void saveState(@NotNull Element element) {
      checkDummyParameter(element, "element", "saveState");
    }
  };

  public static List<PolicyBase> getInstalledPolicies() throws DuplicatePolicyIdException {
    if (ourInstalledPolicies == null) {
      List<PolicyBase> installedPolicies = PolicyBase.EP_NAME.getExtensionList();
      Set<PolicyType> types = new HashSet<>(installedPolicies.size());
      for (PolicyBase policy : installedPolicies) {
        if (!types.add(policy.getPolicyType())) {
          LOG.warn("Duplicate checkin policy type:" + policy.getPolicyType().getId());
          throw new DuplicatePolicyIdException(policy.getPolicyType().getId());
        }
      }
      ourInstalledPolicies = installedPolicies;
    }
    return ourInstalledPolicies;
  }

  @Nullable
  public static PolicyBase find(PolicyType type) throws DuplicatePolicyIdException {
    PolicyBase result = null;
    for (PolicyBase p : getInstalledPolicies()) {
      if (p.getPolicyType().equals(type)) {
        result = p;
        break;
      }
    }
    return result;
  }

  private static <T> T checkDummyParameter(T value, String parameterName, String methodName) {
    if (value == null) {
      throw new IllegalArgumentException(String.format(
          "Argument for @NotNull parameter '%s' of %s.%s must not be null",
          parameterName,
          "org/jetbrains/tfsIntegration/checkin/CheckinPoliciesManager$1",
          methodName
      ));
    }
    return value;
  }
}
