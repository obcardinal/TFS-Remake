package org.jetbrains.tfsIntegration.checkin;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.FilePath;
import java.util.Collection;
import java.util.Map;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItem;

public interface PolicyContext {
  Collection<FilePath> getFiles();

  Project getProject();

  String getCommitMessage();

  Map<WorkItem, WorkItemAction> getWorkItems();

  enum WorkItemAction {
    Associate,
    Resolve
  }
}
