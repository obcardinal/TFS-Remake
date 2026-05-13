package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import com.intellij.ide.wizard.CommitStepException;
import com.intellij.ide.wizard.AbstractWizardStepEx.CommitType;
import com.intellij.openapi.project.Project;
import javax.swing.JComponent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerConnectionTestResult;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerUiModel;

public class ChooseWorkspaceStep extends CheckoutWizardStep {
   public static final Object ID = new Object();
   private final CheckoutServerSelectionForm myServerSelectionForm;

   public ChooseWorkspaceStep(Project project, CheckoutWizardModel model) {
      super("Source Workspace", model);
      this.myServerSelectionForm = new CheckoutServerSelectionForm();
      this.myServerSelectionForm.addListener(() -> ChooseWorkspaceStep.this.fireStateChanged());
   }

   @NotNull
   public Object getStepId() {
      Object var10000 = ID;
      if (ID == null) {
         $$$reportNull$$$0(0);
      }

      return var10000;
   }

   @Nullable
   public Object getNextStepId() {
      return ChooseServerPathStep.ID;
   }

   @Nullable
   public Object getPreviousStepId() {
      return null;
   }

   public boolean isComplete() {
      return this.myServerSelectionForm.getSelectedServer() != null;
   }

   public void _init() {
      this.setTitle("Source Server");
   }

   public void commit(CommitType commitType) throws CommitStepException {
      TfsServerUiModel server = this.myServerSelectionForm.getSelectedServer();
      this.myModel.setRestServer(server);
      if ((commitType == CommitType.Next || commitType == CommitType.Finish) && server != null) {
         TfsServerConnectionTestResult result = this.myServerSelectionForm.testSelectedConnection();
         if (!result.isSuccess()) {
            throw new CommitStepException(result.getMessage());
         }
      }

   }

   public JComponent getComponent() {
      return this.myServerSelectionForm.getContentPane();
   }

   public JComponent getPreferredFocusedComponent() {
      return this.myServerSelectionForm.getPreferredFocusedComponent();
   }

   public String getHelpId() {
      return "reference.checkoutTFS.sourceserver";
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
