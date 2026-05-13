package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import java.util.List;
import javax.swing.JComponent;
import org.jetbrains.tfsIntegration.checkin.PolicyBase;

public class ChooseCheckinPolicyDialog extends DialogWrapper {
  private ChooseCheckinPolicyForm myForm;
  private final List<PolicyBase> myPolicies;

  public ChooseCheckinPolicyDialog(Project project, List<PolicyBase> policies) {
    super(project, false);
    myPolicies = policies;
    setTitle("Add Checkin Policy");
    init();
    setSize(450, 500);
    getOKAction().setEnabled(false);
  }

  @Override
  protected JComponent createCenterPanel() {
    myForm = new ChooseCheckinPolicyForm(myPolicies);
    myForm.addListener(
        new ChooseCheckinPolicyForm.Listener() {
          @Override
          public void stateChanged() {
            getOKAction().setEnabled(myForm.getSelectedPolicy() != null);
          }

          @Override
          public void close() {
            doOKAction();
          }
        });
    return myForm.getContentPane();
  }

  @Override
  protected String getDimensionServiceKey() {
    return "TFS.ChooseCheckInPolicy";
  }

  public PolicyBase getSelectedPolicy() {
    return myForm.getSelectedPolicy();
  }
}
