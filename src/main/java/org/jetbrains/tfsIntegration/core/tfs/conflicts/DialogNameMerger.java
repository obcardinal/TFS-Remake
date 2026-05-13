package org.jetbrains.tfsIntegration.core.tfs.conflicts;

import com.intellij.openapi.project.Project;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Conflict;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ConflictType;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.ui.MergeNameDialog;

public class DialogNameMerger implements NameMerger {
   public DialogNameMerger() {
   }

   @Nullable
   public String mergeName(WorkspaceInfo workspace, Conflict conflict, Project project) {
      String yoursName;
      String theirsName;
      if (conflict.getCtype() == ConflictType.Merge) {
         yoursName = conflict.getYsitem();
         theirsName = conflict.getYsitemsrc();
      } else {
         yoursName = conflict.getYsitemsrc();
         theirsName = conflict.getTsitem();
      }

      MergeNameDialog d = new MergeNameDialog(workspace, yoursName, theirsName, project);
      return d.showAndGet() ? d.getSelectedPath() : null;
   }
}
