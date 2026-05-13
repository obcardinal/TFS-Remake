package org.jetbrains.tfsIntegration.actions;

import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.MessageType;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.openapi.vcs.AbstractVcsHelper;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsException;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ExtendedItem;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.LabelResult;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Iterator;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.core.TFSBundle;
import org.jetbrains.tfsIntegration.core.tfs.ResultWithFailures;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.ui.ApplyLabelDialog;

public class LabelAction extends SingleItemAction implements DumbAware {
   public LabelAction() {
   }

   protected void execute(@NotNull Project project, @NotNull WorkspaceInfo workspace, @NotNull FilePath localPath, @NotNull ExtendedItem extendedItem) {
      if (project == null) {
         $$$reportNull$$$0(0);
      }

      if (workspace == null) {
         $$$reportNull$$$0(1);
      }

      if (localPath == null) {
         $$$reportNull$$$0(2);
      }

      if (extendedItem == null) {
         $$$reportNull$$$0(3);
      }

      ApplyLabelDialog d = new ApplyLabelDialog(project, workspace, extendedItem.getSitem());
      if (d.showAndGet()) {
         ArrayList errors = new ArrayList();

         try {
            ResultWithFailures<LabelResult> resultWithFailures = workspace.getServer().getVCS().labelItem(d.getLabelName(), d.getLabelComment(), d.getLabelItemSpecs(), project, TFSBundle.message("creating.label"));
            errors.addAll(TfsUtil.getVcsExceptions(resultWithFailures.getFailures()));
            StringBuilder buffer = new StringBuilder();
            Iterator var9 = resultWithFailures.getResult().iterator();

            while(var9.hasNext()) {
               LabelResult labelResult = (LabelResult)var9.next();
               if (buffer.length() > 0) {
                  buffer.append("\n");
               }

               String message = MessageFormat.format("Label ''{0}@{1}'' {2}", labelResult.getLabel(), labelResult.getScope(), StringUtil.toLowerCase(labelResult.getStatus().getValue()));
               buffer.append(message);
            }

            if (buffer.length() > 0) {
               TfsUtil.showBalloon(project, MessageType.INFO, buffer.toString());
            }
         } catch (TfsException var12) {
            errors.add(new VcsException(var12));
         }

         if (!errors.isEmpty()) {
            AbstractVcsHelper.getInstance(project).showErrors(errors, "TFS: Apply Label");
         }

      }
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
