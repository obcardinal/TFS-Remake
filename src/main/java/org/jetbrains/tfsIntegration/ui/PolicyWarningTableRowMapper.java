package org.jetbrains.tfsIntegration.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jetbrains.tfsIntegration.checkin.NotInstalledPolicyFailure;
import org.jetbrains.tfsIntegration.checkin.PolicyFailure;

public final class PolicyWarningTableRowMapper {
  private PolicyWarningTableRowMapper() {
  }

  public static List<PolicyWarningTableRow> fromPolicyFailures(List<PolicyFailure> failures) {
    if (failures == null || failures.isEmpty()) {
      return Collections.emptyList();
    }
    List<PolicyWarningTableRow> rows = new ArrayList<PolicyWarningTableRow>(failures.size());
    for (int i = 0; i < failures.size(); i++) {
      rows.add(fromPolicyFailure(failures.get(i), i));
    }
    return rows;
  }

  public static PolicyWarningTableRow fromPolicyFailure(PolicyFailure failure, int payloadIndex) {
    if (failure == null) {
      return new PolicyWarningTableRow(payloadIndex, "", "", false);
    }
    return new PolicyWarningTableRow(
        payloadIndex,
        failure.getMessage(),
        failure.getTooltipText(),
        failure instanceof NotInstalledPolicyFailure);
  }
}
