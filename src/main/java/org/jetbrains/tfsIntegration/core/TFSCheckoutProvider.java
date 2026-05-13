package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.vcs.CheckoutProvider;
import com.intellij.openapi.vcs.CheckoutProvider.Listener;
import java.util.Arrays;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.ui.checkoutwizard.CheckoutWizard;
import org.jetbrains.tfsIntegration.ui.checkoutwizard.CheckoutWizardModel;
import org.jetbrains.tfsIntegration.ui.checkoutwizard.CheckoutWizardStep;
import org.jetbrains.tfsIntegration.ui.checkoutwizard.CheckoutRestUnsupportedMessages;
import org.jetbrains.tfsIntegration.ui.checkoutwizard.ChooseServerPathStep;
import org.jetbrains.tfsIntegration.ui.checkoutwizard.ChooseWorkspaceStep;

public class TFSCheckoutProvider implements CheckoutProvider {
   public TFSCheckoutProvider() {
   }

   public void doCheckout(@NotNull Project project, @Nullable Listener listener) {
      if (project == null) {
         $$$reportNull$$$0(0);
      }

      CheckoutWizardModel model = new CheckoutWizardModel();
      List<CheckoutWizardStep> steps = Arrays.<CheckoutWizardStep>asList(
          new ChooseWorkspaceStep(project, model),
          new ChooseServerPathStep(model));
      CheckoutWizard w = new CheckoutWizard(project, steps, model);
      if (w.showAndGet()) {
         doCheckout(project, model, listener);
      }

   }

   private static void doCheckout(Project project, CheckoutWizardModel model, Listener listener) {
      Messages.showErrorDialog(project,
          CheckoutRestUnsupportedMessages.CHECKOUT_UNAVAILABLE,
          TFSBundle.message("checkout.from.tfs.error.dialog.title"));
   }

   public String getVcsName() {
      return "_TFS";
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
