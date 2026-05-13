package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import com.intellij.ide.wizard.CommitStepException;
import com.intellij.ide.wizard.AbstractWizardStepEx.CommitType;
import com.intellij.openapi.util.text.StringUtil;
import javax.swing.JComponent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class ChooseServerPathStep extends CheckoutWizardStep {
   public static final Object ID = new Object();
   private final CheckoutServerPathBrowserForm myForm;

   public ChooseServerPathStep(CheckoutWizardModel model) {
      super("Choose Source Path", model);
      this.myForm = new CheckoutServerPathBrowserForm(CheckoutWorkspaceMappingSources.forWizardModel(model));
      this.myForm.addListener(new CheckoutServerPathBrowserForm.Listener() {
         public void selectionChanged() {
            String selectedPath = ChooseServerPathStep.this.myForm.getSelectedPath();
            if (!StringUtil.isEmpty(selectedPath)) {
               ChooseServerPathStep.this.myModel.setServerPath(selectedPath);
               ChooseServerPathStep.this.myModel.setWorkspaceMappingResult(ChooseServerPathStep.this.myForm.getMappingResult());
            }
            ChooseServerPathStep.this.fireStateChanged();
         }
      });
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
      return null;
   }

   @Nullable
   public Object getPreviousStepId() {
      return ChooseWorkspaceStep.ID;
   }

   public boolean isComplete() {
      return !StringUtil.isEmpty(this.myForm.getSelectedPath());
   }

   public JComponent getComponent() {
      return this.myForm.getContentPane();
   }

   public void _init() {
      this.myForm.initialize(this.myModel.getRestServer(), this.myModel.getServerPath());
   }

   public void commit(CommitType commitType) throws CommitStepException {
      if (!StringUtil.isEmpty(this.myForm.getSelectedPath())) {
         this.myModel.setServerPath(this.myForm.getSelectedPath());
         this.myModel.setWorkspaceMappingResult(this.myForm.getMappingResult());
      }

   }

   public JComponent getPreferredFocusedComponent() {
      return this.myForm.getPreferredFocusedComponent();
   }

   public String getHelpId() {
      return "reference.checkoutTFS.sourcepath";
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
