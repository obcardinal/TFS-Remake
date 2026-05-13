package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import com.intellij.ide.wizard.AbstractWizardEx;
import com.intellij.ide.wizard.AbstractWizardStepEx;
import com.intellij.openapi.project.Project;
import java.util.List;

public class CheckoutWizard extends AbstractWizardEx {
  private final CheckoutWizardModel myModel;

  public CheckoutWizard(Project project, List<CheckoutWizardStep> steps, CheckoutWizardModel model) {
    super("Checkout From TFS", project, steps);
    myModel = model;
  }

  @Override
  protected boolean canFinish() {
    return myModel != null
        && myModel.isComplete()
        && ((AbstractWizardStepEx) getCurrentStepObject()).getNextStepId() == null;
  }

  @Override
  protected String getDimensionServiceKey() {
    return "TFS.CheckoutWizard";
  }
}
