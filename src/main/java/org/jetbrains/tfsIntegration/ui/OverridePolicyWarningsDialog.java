package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.util.text.StringUtil;
import java.util.List;
import javax.swing.JComponent;
import org.jetbrains.tfsIntegration.checkin.PolicyFailure;

public class OverridePolicyWarningsDialog extends DialogWrapper {
   private OverridePolicyWarningsForm myForm;
   private final Project myProject;
   private final List<PolicyFailure> myFailures;

   public OverridePolicyWarningsDialog(Project project, List<PolicyFailure> failures) {
      super(project, false);
      this.myProject = project;
      this.myFailures = failures;
      this.setTitle("Checkin: Policy Warnings");
      this.init();
      this.getOKAction().setEnabled(false);
      this.setSize(500, 500);
   }

   protected JComponent createCenterPanel() {
      this.myForm = new OverridePolicyWarningsForm(this.myProject, this.myFailures);
      this.myForm.addListener(new OverridePolicyWarningsForm.Listener() {
         public void stateChanged() {
            OverridePolicyWarningsDialog.this.getOKAction().setEnabled(StringUtil.isNotEmpty(OverridePolicyWarningsDialog.this.myForm.getReason()));
         }
      });
      return this.myForm.getContentPane();
   }

   protected String getDimensionServiceKey() {
      return "TFS.CheckIn.OverridePolicyWarnings";
   }

   public String getReason() {
      return this.myForm.getReason();
   }
}
