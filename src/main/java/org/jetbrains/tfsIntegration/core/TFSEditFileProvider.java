package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.EditFileProvider;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vfs.VirtualFile;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.GetOperation;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import org.jetbrains.tfsIntegration.core.tfs.ItemPath;
import org.jetbrains.tfsIntegration.core.tfs.ResultWithFailures;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlPath;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkstationHelper;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class TFSEditFileProvider implements EditFileProvider {
   private final Project myProject;

   public TFSEditFileProvider(Project project) {
      this.myProject = project;
   }

   public void editFiles(VirtualFile[] files) throws VcsException {
      final ArrayList errors = new ArrayList();
      final List<FilePath> refreshPaths = new ArrayList<FilePath>();

      try {
         Collection<FilePath> orphans = WorkstationHelper.processByWorkspacesWithExplicitMappings(TfsFileUtil.getFilePaths(files), false, this.myProject, new WorkstationHelper.VoidProcessDelegate() {
            public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) throws TfsException {
               if (workspace.isLocal()) {
                  makeLocalWorkspaceFilesWritable(paths, refreshPaths, errors);
                  return;
               }

               ResultWithFailures<GetOperation> processResult = workspace.getServer().getVCS().checkoutForEdit(workspace.getName(), workspace.getOwnerName(), paths, TFSEditFileProvider.this.myProject, TFSBundle.message("checking.out"));
               Collection<VirtualFile> makeWritable = new ArrayList();
               Iterator var5 = processResult.getResult().iterator();

               while(var5.hasNext()) {
                  GetOperation getOperation = (GetOperation)var5.next();
                  TFSVcs.assertTrue(getOperation.getSlocal().equals(getOperation.getTlocal()));
                  VirtualFile file = VersionControlPath.getVirtualFile(getOperation.getSlocal());
                  if (file != null && file.isValid() && !file.isDirectory()) {
                     makeWritable.add(file);
                     refreshPaths.add(VersionControlPath.getFilePath(getOperation.getSlocal(), false));
                  }
               }

               try {
                  TfsFileUtil.setReadOnly((Collection)makeWritable, false);
               } catch (IOException var8) {
                  errors.add(new VcsException(var8));
               }

               errors.addAll(TfsUtil.getVcsExceptions(processResult.getFailures()));
            }
         });
         if (!orphans.isEmpty()) {
            StringBuilder s = new StringBuilder("Mappings not found for files:\n");
            Iterator var5 = orphans.iterator();

            while(var5.hasNext()) {
               FilePath path = (FilePath)var5.next();
               s.append(path.getPresentableUrl()).append("\n");
            }

            throw new VcsException(s.toString());
         }
      } catch (TfsException var7) {
         throw new VcsException(var7);
      }

      if (!errors.isEmpty()) {
         throw TfsUtil.collectExceptions(errors);
      }

      TfsPostUpdateRefresh.refreshLocalChangeFiles(this.myProject, refreshPaths);
   }

   public String getRequestText() {
      return "Make file(s) writable for editing?";
   }

   private static void makeLocalWorkspaceFilesWritable(List<ItemPath> paths, List<FilePath> refreshPaths, ArrayList errors) {
      Collection<VirtualFile> makeWritable = new ArrayList<VirtualFile>();
      Iterator iterator = paths.iterator();

      while(iterator.hasNext()) {
         ItemPath path = (ItemPath)iterator.next();
         FilePath localPath = path.getLocalPath();
         if (localPath.isDirectory()) {
            continue;
         }
         VirtualFile file = localPath.getVirtualFile();
         if (file != null && file.isValid() && !file.isDirectory()) {
            makeWritable.add(file);
            refreshPaths.add(localPath);
         }
      }

      try {
         TfsFileUtil.setReadOnly(makeWritable, false);
      } catch (IOException e) {
         errors.add(new VcsException(e));
      }
   }
}
