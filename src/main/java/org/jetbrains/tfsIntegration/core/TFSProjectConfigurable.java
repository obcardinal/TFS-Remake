package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.options.Configurable;
import com.intellij.openapi.options.ConfigurationException;
import com.intellij.openapi.project.Project;
import java.util.List;
import javax.swing.JComponent;
import org.jetbrains.annotations.Nls;
import org.jetbrains.annotations.NonNls;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.configuration.TFSConfigurationManager;
import org.jetbrains.tfsIntegration.core.configuration.TfsCheckinPoliciesCompatibility;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.ui.ProjectConfigurableForm;
import org.jetbrains.tfsIntegration.ui.RestTfvcWorkspaceMappingValidationResult;
import org.jetbrains.tfsIntegration.ui.RestTfvcWorkspaceMappingValidator;

public class TFSProjectConfigurable implements Configurable {
   private final Project myProject;
   private ProjectConfigurableForm myComponent;

   public TFSProjectConfigurable(Project project) {
      this.myProject = project;
   }

   @Nullable
   @Nls
   public String getDisplayName() {
      return null;
   }

   @NonNls
   public String getHelpTopic() {
      return "project.propVCSSupport.VCSs.TFS";
   }

   public JComponent createComponent() {
      this.myComponent = new ProjectConfigurableForm(this.myProject);
      return this.myComponent.getContentPane();
   }

   public boolean isModified() {
      if (TFSConfigurationManager.getInstance().useIdeaHttpProxy() != this.myComponent.useProxy()) {
         return true;
      } else {
         TfsCheckinPoliciesCompatibility c = TFSConfigurationManager.getInstance().getCheckinPoliciesCompatibility();
         if (c.teamExplorer != this.myComponent.supportTfsCheckinPolicies()) {
            return true;
         } else if (c.teamprise != this.myComponent.supportStatefulCheckinPolicies()) {
            return true;
         } else if (c.nonInstalled != this.myComponent.reportNotInstalledCheckinPolicies()) {
            return true;
         } else {
            return !mappingsEqual(readStoredRestCheckinMappings(), this.myComponent.getRestCheckinMappings());
         }
      }
   }

   public void apply() throws ConfigurationException {
      TFSConfigurationManager.getInstance().setUseIdeaHttpProxy(this.myComponent.useProxy());
      TFSConfigurationManager.getInstance().setSupportTfsCheckinPolicies(this.myComponent.supportTfsCheckinPolicies());
      TFSConfigurationManager.getInstance().setSupportStatefulCheckinPolicies(this.myComponent.supportStatefulCheckinPolicies());
      TFSConfigurationManager.getInstance().setReportNotInstalledCheckinPolicies(this.myComponent.reportNotInstalledCheckinPolicies());
        TFSProjectConfiguration configuration = TFSProjectConfiguration.getInstance(this.myProject);
        if (configuration != null && configuration.getState() != null) {
           List<RestTfvcWorkspaceMapping> mappings = this.myComponent.getRestCheckinMappings();
           RestTfvcWorkspaceMappingValidationResult validationResult =
               RestTfvcWorkspaceMappingValidator.validateMappings(mappings);
           if (!validationResult.isValid()) {
              throw new ConfigurationException(validationResult.getMessage());
           }
           boolean mappingsChanged = !mappingsEqual(readStoredRestCheckinMappings(), mappings);
           RestTfvcWorkspaceMappingStore.save(configuration.getState(), mappings);
           if (mappingsChanged) {
              TfsFileUtil.markEverythingDirty(this.myProject);
           }
      }
   }

   public void reset() {
      this.myComponent.setUserProxy(TFSConfigurationManager.getInstance().useIdeaHttpProxy());
      TfsCheckinPoliciesCompatibility c = TFSConfigurationManager.getInstance().getCheckinPoliciesCompatibility();
      this.myComponent.setSupportTfsCheckinPolicies(c.teamExplorer);
      this.myComponent.setSupportStatefulCheckinPolicies(c.teamprise);
      this.myComponent.setReportNotInstalledCheckinPolicies(c.nonInstalled);
      this.myComponent.setRestCheckinMappings(readStoredRestCheckinMappings());
   }

   public void disposeUIResources() {
      this.myComponent = null;
   }

   private List<RestTfvcWorkspaceMapping> readStoredRestCheckinMappings() {
      TFSProjectConfiguration configuration = TFSProjectConfiguration.getInstance(this.myProject);
      if (configuration == null || configuration.getState() == null) {
         return java.util.Collections.<RestTfvcWorkspaceMapping>emptyList();
      }
      return RestTfvcWorkspaceMappingStore.load(configuration.getState());
   }

   private static boolean mappingsEqual(List<RestTfvcWorkspaceMapping> left, List<RestTfvcWorkspaceMapping> right) {
      if (left == null || left.isEmpty()) {
         return right == null || right.isEmpty();
      }
      if (right == null || left.size() != right.size()) {
         return false;
      }
      for (int i = 0; i < left.size(); i++) {
         RestTfvcWorkspaceMapping a = left.get(i);
         RestTfvcWorkspaceMapping b = right.get(i);
         if (!equals(a.getServerUri(), b.getServerUri())
             || !equals(a.getWorkspaceName(), b.getWorkspaceName())
             || !equals(a.getServerPath(), b.getServerPath())
             || !equals(a.getLocalPath(), b.getLocalPath())
             || a.isActive() != b.isActive()) {
            return false;
         }
      }
      return true;
   }

   private static boolean equals(String left, String right) {
      return left == null ? right == null : left.equals(right);
   }
}
