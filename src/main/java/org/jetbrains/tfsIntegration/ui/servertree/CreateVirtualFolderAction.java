package org.jetbrains.tfsIntegration.ui.servertree;

import com.intellij.openapi.actionSystem.ActionPlaces;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.util.text.StringUtil;
import javax.swing.Icon;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.core.TFSBundle;

public class CreateVirtualFolderAction extends DumbAwareAction {
   public CreateVirtualFolderAction() {
   }

   public void update(@NotNull AnActionEvent e) {
      if (e == null) {
         $$$reportNull$$$0(0);
      }

      boolean isEnabled = isEnabled(e);
      if (ActionPlaces.isPopupPlace(e.getPlace())) {
         e.getPresentation().setVisible(isEnabled);
      } else {
         e.getPresentation().setEnabled(isEnabled);
      }

   }

   private static boolean isEnabled(AnActionEvent e) {
      TfsTreeForm form = (TfsTreeForm)e.getData(TfsTreeForm.KEY);
      return form != null && form.getSelectedItem() != null && form.canCreateVirtualFolders();
   }

   public void actionPerformed(@NotNull AnActionEvent e) {
      if (e == null) {
         $$$reportNull$$$0(1);
      }

      TfsTreeForm form = (TfsTreeForm)e.getData(TfsTreeForm.KEY);
      String folderName = Messages.showInputDialog(form.getContentPane(), TFSBundle.message("create.subfolder.prompt"), TFSBundle.message("create.subfolder.title"), (Icon)null);
      if (!StringUtil.isEmpty(folderName)) {
         form.createVirtualFolder(folderName);
      }
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
