package org.jetbrains.tfsIntegration.actions;

import com.intellij.openapi.fileChooser.FileChooser;
import com.intellij.openapi.fileChooser.FileChooserDescriptor;
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.util.Pair;
import com.intellij.openapi.util.Ref;
import com.intellij.openapi.vcs.AbstractVcsHelper;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.update.UpdatedFiles;
import com.intellij.openapi.vfs.VirtualFile;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType_type0;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.CheckinResult;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ExtendedItem;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Failure;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.GetOperation;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.PendingChange;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.RecursionType;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.core.TFSBundle;
import org.jetbrains.tfsIntegration.core.tfs.ChangeTypeMask;
import org.jetbrains.tfsIntegration.core.tfs.ResultWithFailures;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;
import org.jetbrains.tfsIntegration.core.tfs.WorkingFolderInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.operations.ApplyGetOperations;
import org.jetbrains.tfsIntegration.core.tfs.operations.ApplyProgress;
import org.jetbrains.tfsIntegration.core.tfs.version.VersionSpecBase;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.ui.CreateBranchDialog;

public class BranchAction extends SingleItemAction implements DumbAware {
   public BranchAction() {
   }

   protected void execute(@NotNull Project project, @NotNull WorkspaceInfo workspace, @NotNull FilePath sourceLocalPath, @NotNull ExtendedItem sourceExtendedItem) {
      if (project == null) {
         $$$reportNull$$$0(0);
      }

      if (workspace == null) {
         $$$reportNull$$$0(1);
      }

      if (sourceLocalPath == null) {
         $$$reportNull$$$0(2);
      }

      if (sourceExtendedItem == null) {
         $$$reportNull$$$0(3);
      }

      try {
         String sourceServerPath = sourceExtendedItem.getSitem();
         CreateBranchDialog d = new CreateBranchDialog(project, workspace, sourceServerPath, sourceExtendedItem.getType() == ItemType.Folder);
         if (!d.showAndGet()) {
            return;
         }

         VersionSpecBase version = d.getVersionSpec();
         if (version == null) {
            Messages.showErrorDialog(project, "Incorrect version specified", "Create Branch");
            return;
         }

         String targetServerPath = d.getTargetPath();
         if (d.isCreateWorkingCopies()) {
            FilePath targetLocalPath = workspace.findLocalPathByServerPath(targetServerPath, true, project);
            if (targetLocalPath == null) {
               FileChooserDescriptor descriptor = FileChooserDescriptorFactory.createSingleFolderDescriptor();
               descriptor.setTitle("Select Local Folder");
               descriptor.setShowFileSystemRoots(true);
               String message = MessageFormat.format("Branch target folder ''{0}'' is not mapped. Select a local folder to create a mapping in workspace ''{1}''", targetServerPath, workspace.getName());
               descriptor.setDescription(message);
               VirtualFile selectedFile = FileChooser.chooseFile(descriptor, project, (VirtualFile)null);
               if (selectedFile == null) {
                  return;
               }

               workspace.addWorkingFolderInfo(new WorkingFolderInfo(WorkingFolderInfo.Status.Active, TfsFileUtil.getFilePath(selectedFile), targetServerPath));
               workspace.saveToServer(project, workspace);
            }
         }

         ResultWithFailures<GetOperation> createBranchResult = workspace.getServer().getVCS().createBranch(workspace.getName(), workspace.getOwnerName(), sourceServerPath, version, targetServerPath, project, TFSBundle.message("creating.branch"));
         if (!createBranchResult.getFailures().isEmpty()) {
            StringBuilder s = new StringBuilder("Failed to create branch:\n");
            Iterator var23 = createBranchResult.getFailures().iterator();

            while(var23.hasNext()) {
               Failure failure = (Failure)var23.next();
               s.append(failure.getMessage()).append("\n");
            }

            Messages.showErrorDialog(project, s.toString(), "Create Branch");
            return;
         }

         if (d.isCreateWorkingCopies()) {
            Ref<Collection<VcsException>> downloadErrors = new Ref(Collections.emptyList());
            ProgressManager.getInstance().runProcessWithProgressSynchronously(() -> {
               downloadErrors.set(ApplyGetOperations.execute(project, workspace, createBranchResult.getResult(), new ApplyProgress.ProgressIndicatorWrapper(ProgressManager.getInstance().getProgressIndicator()), (UpdatedFiles)null, ApplyGetOperations.DownloadMode.ALLOW));
            }, "Creating target working copies", false, project);
            if (!((Collection)downloadErrors.get()).isEmpty()) {
               AbstractVcsHelper.getInstance(project).showErrors(new ArrayList((Collection)downloadErrors.get()), "Create Branch");
            }
         }

         Collection<PendingChange> pendingChanges = workspace.getServer().getVCS().queryPendingSetsByServerItems(workspace.getName(), workspace.getOwnerName(), Collections.singletonList(targetServerPath), RecursionType.Full, project, TFSBundle.message("loading.changes"));
         Collection<String> checkin = new ArrayList();
         Iterator var24 = pendingChanges.iterator();

         while(var24.hasNext()) {
            PendingChange change = (PendingChange)var24.next();
            if ((new ChangeTypeMask(change.getChg())).contains(ChangeType_type0.Branch)) {
               checkin.add(change.getItem());
            }
         }

         String comment = MessageFormat.format("Branched from {0}", sourceServerPath);
         ResultWithFailures<CheckinResult> checkinResult = workspace.getServer().getVCS().checkIn(workspace.getName(), workspace.getOwnerName(), checkin, comment, Collections.emptyMap(), Collections.emptyList(), (Pair)null, project, TFSBundle.message("checking.in"));
         if (!checkinResult.getFailures().isEmpty()) {
            List<VcsException> checkinErrors = TfsUtil.getVcsExceptions(checkinResult.getFailures());
            AbstractVcsHelper.getInstance(project).showErrors(checkinErrors, "Create Branch");
         }

         FilePath targetLocalPath = workspace.findLocalPathByServerPath(targetServerPath, true, project);
         if (targetLocalPath != null) {
            TfsFileUtil.markDirtyRecursively(project, targetLocalPath);
         }

         String message = MessageFormat.format("''{0}'' branched successfully to ''{1}''.", sourceServerPath, targetServerPath);
         Messages.showInfoMessage(project, message, "Create Branch");
      } catch (TfsException var16) {
         String message = "Failed to create branch: " + var16.getMessage();
         Messages.showErrorDialog(project, message, "Create Branch");
      }

   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
