package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.ui.DialogWrapper;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Conflict;
import java.util.Iterator;
import javax.swing.Action;
import javax.swing.JComponent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.conflicts.ResolveConflictHelper;

public class ResolveConflictsDialog extends DialogWrapper {
   private final ResolveConflictHelper myResolveConflictHelper;

   public ResolveConflictsDialog(ResolveConflictHelper resolveConflictHelper) {
      super(true);
      this.myResolveConflictHelper = resolveConflictHelper;
      this.setTitle("Resolve Conflicts");
      this.setResizable(true);
      this.setOKButtonText("Close");
      this.init();
   }

   protected void doOKAction() {
      Iterator var1 = this.myResolveConflictHelper.getConflicts().iterator();

      while(var1.hasNext()) {
         Conflict conflict = (Conflict)var1.next();
         this.myResolveConflictHelper.skip(conflict);
      }

      super.doOKAction();
   }

   @Nullable
   protected JComponent createCenterPanel() {
      ResolveConflictsForm resolveConflictsForm = new ResolveConflictsForm(this.myResolveConflictHelper);
      resolveConflictsForm.addListener(new ResolveConflictsForm.Listener() {
         public void close() {
            ResolveConflictsDialog.this.close(0);
         }
      });
      return resolveConflictsForm.getPanel();
   }

   @NotNull
   protected Action[] createActions() {
      Action[] var10000 = new Action[]{this.getOKAction()};
      if (var10000 == null) {
         $$$reportNull$$$0(0);
      }

      return var10000;
   }

   protected String getDimensionServiceKey() {
      return "TFS.ResolveConflicts";
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
