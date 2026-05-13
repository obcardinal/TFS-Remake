package org.jetbrains.tfsIntegration.core.tfs.conflicts;

import com.intellij.util.WaitForProgressToShow;
import org.jetbrains.tfsIntegration.ui.ResolveConflictsDialog;

public class DialogConflictsHandler implements ConflictsHandler {
   public DialogConflictsHandler() {
   }

   public void resolveConflicts(ResolveConflictHelper resolveConflictHelper) {
      if (!resolveConflictHelper.getConflicts().isEmpty()) {
         WaitForProgressToShow.runOrInvokeAndWaitAboveProgress(() -> {
            ResolveConflictsDialog d = new ResolveConflictsDialog(resolveConflictHelper);
            d.show();
         });
      }
   }
}
