package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.util.Disposer;
import javax.swing.JComponent;
import org.jetbrains.tfsIntegration.checkin.CheckinParameters;

public class CheckinParametersDialog extends DialogWrapper {
   private final CheckinParameters myParameters;
   private CheckinParametersForm myForm;
   private final Project myProject;

   public CheckinParametersDialog(Project project, CheckinParameters parameters) {
      super(project, true);
      this.myProject = project;
      this.myParameters = parameters;
      this.setTitle("Configure Checkin Parameters");
      this.init();
      this.setSize(700, 500);
   }

   protected JComponent createCenterPanel() {
      this.myForm = new CheckinParametersForm(this.myParameters, this.myProject);
      Disposer.register(this.getDisposable(), this.myForm);
      return this.myForm.getContentPane();
   }

   protected String getDimensionServiceKey() {
      return "TFS.CheckIn.Parameters";
   }
}
