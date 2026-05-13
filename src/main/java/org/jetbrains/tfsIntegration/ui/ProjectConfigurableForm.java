package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import org.jetbrains.tfsIntegration.core.configuration.TFSConfigurationManager;
import org.jetbrains.tfsIntegration.core.RestTfvcWorkspaceMapping;
import org.jetbrains.tfsIntegration.core.RestTfvcWorkspaceMappingStore;
import org.jetbrains.tfsIntegration.core.TFSProjectConfiguration;

public class ProjectConfigurableForm {
   private JButton myManageButton;
   private JButton myResetPasswordsButton;
   private JButton myRestCheckinMappingsButton;
   private final Project myProject;
   private JComponent myContentPane;
   private JCheckBox myUseIdeaHttpProxyCheckBox;
   private JCheckBox myTFSCheckBox;
   private JCheckBox myStatefulCheckBox;
   private JCheckBox myReportNotInstalledPoliciesCheckBox;
   private List<RestTfvcWorkspaceMapping> myRestCheckinMappings;

   public ProjectConfigurableForm(Project project) {
      this.myProject = project;
      this.$$$setupUI$$$();
      this.buildUi();
      this.myRestCheckinMappings = readRestCheckinMappings(project);
      this.myManageButton.addActionListener(new ProjectConfigurableForm$1(this));
      this.myRestCheckinMappingsButton.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            RestTfvcWorkspaceMappingDialog dialog =
                new RestTfvcWorkspaceMappingDialog(ProjectConfigurableForm.this.myProject,
                    ProjectConfigurableForm.this.myRestCheckinMappings);
            if (dialog.showAndGet()) {
               ProjectConfigurableForm.this.myRestCheckinMappings =
                   RestTfvcWorkspaceMappingStore.copyMappings(dialog.getMappings());
            }
         }
      });
      this.myUseIdeaHttpProxyCheckBox.setSelected(TFSConfigurationManager.getInstance().useIdeaHttpProxy());
	      this.myResetPasswordsButton.addActionListener(new ActionListener() {
	         public void actionPerformed(ActionEvent e) {
	            String title = "Reset Stored Credentials";
	            if (Messages.showYesNoDialog(
	                ProjectConfigurableForm.this.myProject,
	                "Do you want to reset all stored credentials, including passwords, PATs, and Microsoft Entra tokens?",
	                title,
	                Messages.getQuestionIcon()) == 0) {
	               try {
	                  TFSConfigurationManager.getInstance().resetStoredPasswords();
	                  Messages.showInfoMessage(ProjectConfigurableForm.this.myProject, "Stored credentials reset successfully.", title);
	               } catch (RuntimeException ex) {
	                  Messages.showErrorDialog(ProjectConfigurableForm.this.myProject,
	                      ex.getMessage() == null ? "Cannot reset stored credentials." : ex.getMessage(),
	                      title);
	               }
	            }

         }
      });
      ActionListener l = new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            ProjectConfigurableForm.this.updateNonInstalledCheckbox();
         }
      };
      this.myStatefulCheckBox.addActionListener(l);
      this.myTFSCheckBox.addActionListener(l);
   }

   private void updateNonInstalledCheckbox() {
      if (!this.myStatefulCheckBox.isSelected() && !this.myTFSCheckBox.isSelected()) {
         this.myReportNotInstalledPoliciesCheckBox.setSelected(false);
         this.myReportNotInstalledPoliciesCheckBox.setEnabled(false);
      } else {
         this.myReportNotInstalledPoliciesCheckBox.setEnabled(true);
      }

   }

   public JComponent getContentPane() {
      return this.myContentPane;
   }

   public boolean useProxy() {
      return this.myUseIdeaHttpProxyCheckBox.isSelected();
   }

   public void setUserProxy(boolean value) {
      this.myUseIdeaHttpProxyCheckBox.setSelected(value);
   }

   public boolean supportTfsCheckinPolicies() {
      return this.myTFSCheckBox.isSelected();
   }

   public boolean supportStatefulCheckinPolicies() {
      return this.myStatefulCheckBox.isSelected();
   }

   public boolean reportNotInstalledCheckinPolicies() {
      return this.myReportNotInstalledPoliciesCheckBox.isSelected();
   }

   public void setSupportTfsCheckinPolicies(boolean supportTfsCheckinPolicies) {
      this.myTFSCheckBox.setSelected(supportTfsCheckinPolicies);
      this.updateNonInstalledCheckbox();
   }

   public void setSupportStatefulCheckinPolicies(boolean supportStatefulCheckinPolicies) {
      this.myStatefulCheckBox.setSelected(supportStatefulCheckinPolicies);
      this.updateNonInstalledCheckbox();
   }

   public void setReportNotInstalledCheckinPolicies(boolean reportNotInstalledCheckinPolicies) {
      this.myReportNotInstalledPoliciesCheckBox.setSelected(reportNotInstalledCheckinPolicies);
   }

   public List<RestTfvcWorkspaceMapping> getRestCheckinMappings() {
      return RestTfvcWorkspaceMappingStore.copyMappings(this.myRestCheckinMappings);
   }

   public void setRestCheckinMappings(List<RestTfvcWorkspaceMapping> mappings) {
      this.myRestCheckinMappings = RestTfvcWorkspaceMappingStore.copyMappings(mappings);
   }

	   private void buildUi() {
	      this.myManageButton.setText("Manage...");
	      this.myResetPasswordsButton.setText("Reset stored credentials");
      this.myRestCheckinMappingsButton.setText("REST check-in mappings...");
      this.myUseIdeaHttpProxyCheckBox.setText("Use IntelliJ IDEA HTTP proxy settings");
      this.myTFSCheckBox.setText("Support Team Explorer check-in policies");
      this.myStatefulCheckBox.setText("Support stateful check-in policies");
      this.myReportNotInstalledPoliciesCheckBox.setText("Report not installed check-in policies");

      JPanel root = this.myContentPane instanceof JPanel ? (JPanel)this.myContentPane : new JPanel(new BorderLayout(8, 8));
      root.removeAll();
      root.setLayout(new BorderLayout(8, 8));

      JPanel center = new JPanel(new java.awt.GridLayout(0, 1, 4, 4));
      center.add(new JLabel("Servers and workspaces"));
      JPanel managerButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
      managerButtons.add(this.myManageButton);
      managerButtons.add(this.myRestCheckinMappingsButton);
      center.add(managerButtons);
      center.add(new JLabel(
          "REST mappings are explicit local-to-server mappings used by Local Changes, Repository, and REST check-in paths."));
      center.add(this.myUseIdeaHttpProxyCheckBox);
      center.add(new JLabel("Check-in policies"));
      center.add(this.myTFSCheckBox);
      center.add(this.myStatefulCheckBox);
      center.add(this.myReportNotInstalledPoliciesCheckBox);

      JPanel south = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
      south.add(this.myResetPasswordsButton);
      center.add(south);
      root.add(center, BorderLayout.NORTH);
      this.myContentPane = root;
   }

   private void $$$setupUI$$$() {
      org.jetbrains.tfsIntegration.ui.UiDesignerFallback.setup(this);
   }

   private static List<RestTfvcWorkspaceMapping> readRestCheckinMappings(Project project) {
      if (project == null) {
         return RestTfvcWorkspaceMappingStore.copyMappings(null);
      }
      TFSProjectConfiguration configuration = TFSProjectConfiguration.getInstance(project);
      if (configuration == null || configuration.getState() == null) {
         return RestTfvcWorkspaceMappingStore.copyMappings(null);
      }
      return RestTfvcWorkspaceMappingStore.load(configuration.getState());
   }
}
