package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import com.intellij.ide.wizard.CommitStepException;
import com.intellij.ide.wizard.AbstractWizardStepEx.CommitType;
import com.intellij.openapi.application.WriteAction;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.util.ThrowableComputable;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import javax.swing.JComponent;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.TFSBundle;

public class ChooseLocalAndServerPathsStep extends CheckoutWizardStep {
   public static final Object ID = new Object();
   private final LocalAndServerPathsForm myPathsForm;

   public ChooseLocalAndServerPathsStep(CheckoutWizardModel model) {
      super("Choose Source and Destination Paths", model);
      this.myPathsForm = new LocalAndServerPathsForm(CheckoutWorkspaceMappingSources.forWizardModel(model));
      Disposer.register(this, this.myPathsForm);
      this.myPathsForm.addListener(new ChangeListener() {
         public void stateChanged(ChangeEvent e) {
            ChooseLocalAndServerPathsStep.this.updateMessage();
            ChooseLocalAndServerPathsStep.this.fireStateChanged();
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
      return SummaryStep.ID;
   }

   @Nullable
   public Object getPreviousStepId() {
      return ChooseWorkspaceStep.ID;
   }

   public boolean isComplete() {
      if (validateLocalPath(this.myPathsForm.getLocalPath()) != null) {
         return false;
      } else {
         return validateServerPath(this.myPathsForm.getServerPath()) == null;
      }
   }

   public JComponent getComponent() {
      return this.myPathsForm.getContentPanel();
   }

   public void _init() {
      this.myPathsForm.initialize(this.myModel.getRestServer(), this.myModel.getServerPath());
      this.updateMessage();
   }

   public void commit(CommitType commitType) throws CommitStepException {
      if (validateLocalPath(this.myPathsForm.getLocalPath()) == null) {
         this.myModel.setDestinationFolder(this.myPathsForm.getLocalPath());
      }

      if (validateServerPath(this.myPathsForm.getServerPath()) == null) {
         this.myModel.setServerPath(this.myPathsForm.getServerPath());
      }

   }

   @Nullable
   private static String validateLocalPath(String path) {
      if (StringUtil.isEmpty(path)) {
         return TFSBundle.message("destination.path.not.specified");
      } else {
         VirtualFile file = (VirtualFile)WriteAction.compute(() -> {
            return LocalFileSystem.getInstance().refreshAndFindFileByPath(path);
         });
         return file != null && file.exists() && !file.isDirectory() ? TFSBundle.message("destination.path.is.not.a.file") : null;
      }
   }

   @Nullable
   private static String validateServerPath(String path) {
      return StringUtil.isEmpty(path) ? TFSBundle.message("source.path.is.empty") : null;
   }

   private void updateMessage() {
      String errorMessage = validateServerPath(this.myPathsForm.getServerPath());
      if (errorMessage == null) {
         errorMessage = validateLocalPath(this.myPathsForm.getLocalPath());
      }

      if (errorMessage != null) {
         this.myPathsForm.setMessage(errorMessage, true);
      } else {
         this.myPathsForm.setMessage(CheckoutRestUnsupportedMessages.CHECKOUT_UNAVAILABLE, true);
      }

   }

   public JComponent getPreferredFocusedComponent() {
      return this.myPathsForm.getPreferredFocusedComponent();
   }

   public String getHelpId() {
      return "reference.checkoutTFS.choosepaths";
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
