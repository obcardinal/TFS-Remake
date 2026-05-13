package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import javax.swing.Action;
import javax.swing.JComponent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class ItemInfoDialog extends DialogWrapper {
   private final RestItemInfoResult result;

   public ItemInfoDialog(Project project, RestItemInfoResult result, String title) {
      super(project, false);
      this.result = result;
      this.setTitle(title);
      this.setResizable(true);
      this.init();
      this.setOKButtonText("Close");
   }

   @NotNull
   protected Action[] createActions() {
      Action[] actions = new Action[]{this.getOKAction()};
      if (actions == null) {
         $$$reportNull$$$0(0);
      }

      return actions;
   }

   @Nullable
   protected JComponent createCenterPanel() {
      return new ItemInfoForm(this.result).getPanel();
   }

   protected String getDimensionServiceKey() {
      return "TFS.ItemInfo";
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for parameter must not be null");
   }
}
