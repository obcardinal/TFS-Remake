package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import com.intellij.ide.wizard.AbstractWizardStepEx;

public abstract class CheckoutWizardStep extends AbstractWizardStepEx {
  protected final CheckoutWizardModel myModel;

  public CheckoutWizardStep(String title, CheckoutWizardModel model) {
    super(title);
    myModel = model;
  }
}
