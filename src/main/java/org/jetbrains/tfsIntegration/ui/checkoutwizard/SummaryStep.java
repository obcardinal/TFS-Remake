package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import com.intellij.ide.wizard.CommitStepException;
import com.intellij.ide.wizard.AbstractWizardStepEx.CommitType;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.vcsUtil.VcsUtil;
import javax.swing.JComponent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.TFSVcs;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerUiModel;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class SummaryStep extends CheckoutWizardStep {
   public static final Object ID = new Object();
   private final SummaryForm mySummaryForm = new SummaryForm();

   public SummaryStep(CheckoutWizardModel model) {
      super("Summary", model);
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
      return this.myModel.getMode() == CheckoutWizardModel.Mode.Manual ? ChooseServerPathStep.ID : ChooseLocalAndServerPathsStep.ID;
   }

   public boolean isComplete() {
      return true;
   }

   public void commit(CommitType commitType) throws CommitStepException {
   }

   public JComponent getComponent() {
      return this.mySummaryForm.getContentPanel();
   }

   public void _init() {
      TfsServerUiModel restServer = this.myModel.getRestServer();
      if (restServer != null) {
         this.mySummaryForm.setServerText(restServer.getPresentableUri());
         this.mySummaryForm.setServerPath(this.myModel.getServerPath());
         CheckoutWorkspaceMappingResult mappingResult = this.myModel.getWorkspaceMappingResult();
         if (mappingResult != null && mappingResult.isKnown()) {
            this.mySummaryForm.setWorkspaceText(mappingResult.getWorkspaceName(), "Known workspace mapping:");
            this.mySummaryForm.setLocalPath(mappingResult.getMappedLocalPath());
         } else {
            this.mySummaryForm.setWorkspaceText("REST-only mode", "Workspace:");
            this.mySummaryForm.setLocalPath(mappingResult != null
                ? mappingResult.getMessage()
                : CheckoutRestUnsupportedMessages.WORKSPACE_MAPPING_UNAVAILABLE);
         }
         return;
      }
      this.mySummaryForm.setServer(this.myModel.getServer());
      this.mySummaryForm.setServerPath(this.myModel.getServerPath());
      if (this.myModel.getMode() == CheckoutWizardModel.Mode.Auto) {
         this.mySummaryForm.setNewWorkspaceName(this.myModel.getNewWorkspaceName());
         this.mySummaryForm.setLocalPath(VcsUtil.getFilePath(this.myModel.getDestinationFolder()).getPresentableUrl());
      } else {
         this.mySummaryForm.setWorkspace(this.myModel.getWorkspace());

         try {
            FilePath localPath = this.myModel.getWorkspace().findLocalPathByServerPath(this.myModel.getServerPath(), true, (Object)null);
            this.mySummaryForm.setLocalPath(localPath.getPresentableUrl());
         } catch (TfsException var2) {
            TFSVcs.error(var2.getMessage());
         }
      }

   }

   public JComponent getPreferredFocusedComponent() {
      return null;
   }

   public String getHelpId() {
      return "reference.checkoutTFS.summary";
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
