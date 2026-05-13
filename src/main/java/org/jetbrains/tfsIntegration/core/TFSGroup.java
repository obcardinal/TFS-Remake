package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.AbstractVcs;
import com.intellij.openapi.vcs.actions.StandardVcsGroup;

public class TFSGroup extends StandardVcsGroup {
  public TFSGroup() {  }

  public AbstractVcs getVcs(Project project) {
    return TFSVcs.getInstance(project);
  }

  public String getVcsName(Project project) {
    return "TFS";
  }
}
