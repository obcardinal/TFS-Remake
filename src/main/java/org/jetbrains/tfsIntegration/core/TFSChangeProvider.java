package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.application.Application;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Ref;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.changes.ChangeListManager;
import com.intellij.openapi.vcs.changes.ChangeListManagerGate;
import com.intellij.openapi.vcs.changes.ChangeProvider;
import com.intellij.openapi.vcs.changes.ChangelistBuilder;
import com.intellij.openapi.vcs.changes.VcsDirtyScope;
import com.intellij.openapi.vfs.VirtualFile;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.core.tfs.RootsCollection;
import org.jetbrains.tfsIntegration.core.tfs.RestTfvcExplicitWorkspaceMappingProvider;
import org.jetbrains.tfsIntegration.core.tfs.StatusProvider;
import org.jetbrains.tfsIntegration.core.tfs.TfIgnore;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkstationHelper;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class TFSChangeProvider implements ChangeProvider {
   private final Project myProject;

   public TFSChangeProvider(Project project) {
      this.myProject = project;
   }

   public boolean isModifiedDocumentTrackingRequired() {
      return true;
   }

   public void getChanges(@NotNull VcsDirtyScope dirtyScope, @NotNull final ChangelistBuilder builder, @NotNull final ProgressIndicator progress, @NotNull ChangeListManagerGate addGate) throws VcsException {
      if (dirtyScope == null) {
         $$$reportNull$$$0(0);
      }

      if (builder == null) {
         $$$reportNull$$$0(1);
      }

      if (progress == null) {
         $$$reportNull$$$0(2);
      }

      if (addGate == null) {
         $$$reportNull$$$0(3);
      }

      if (!isRefreshSafe()) {
         return;
      }

      if (!this.myProject.isDisposed()) {
         if (builder != null) {
            TFSProgressUtil.checkCanceled(progress);
	            progress.setText("Processing changes");
	            RootsCollection.FilePathRootsCollection recursiveRoots = new RootsCollection.FilePathRootsCollection();
	            RootsCollection.FilePathRootsCollection fileRoots = new RootsCollection.FilePathRootsCollection();
	            ChangeListManager changeListManager = ChangeListManager.getInstance(this.myProject);
	            final TfIgnore.Context tfIgnore = TfIgnore.createContext();
	            Iterator dirtyDirectoryIterator = dirtyScope.getRecursivelyDirtyDirectories().iterator();
	            while (dirtyDirectoryIterator.hasNext()) {
	               TFSProgressUtil.checkCanceled(progress);
	               FilePath dirtyDirectory = (FilePath)dirtyDirectoryIterator.next();
	               if (!isIgnored(dirtyDirectory, changeListManager, tfIgnore)) {
	                  recursiveRoots.add(dirtyDirectory);
	               }
	            }
	            Iterator var7 = dirtyScope.getDirtyFiles().iterator();

	            while(true) {
               TFSProgressUtil.checkCanceled(progress);
               if (!isRefreshSafe()) {
                  return;
               }
               FilePath dirtyFile;
	               while (true) {
		                  if (!var7.hasNext()) {
		                     if (recursiveRoots.isEmpty() && fileRoots.isEmpty()) {
		                        return;
		                     }

		                     try {
		                        final Ref mappingFound = Ref.create(false);
		                        final List<FilePath> orphanPaths = new ArrayList<FilePath>();
		                        processDirtyRoots(fileRoots, false, builder, progress, tfIgnore, mappingFound, orphanPaths);
		                        // Apply Patch may dirty both a file and its parent. Keep the exact file
		                        // pass first so local edits cannot be hidden by a later recursive refresh.
		                        removeFileRootsCoveredByRecursiveRoots(fileRoots, recursiveRoots);
		                        processDirtyRoots(recursiveRoots, true, builder, progress, tfIgnore, mappingFound, orphanPaths);
	                        if (!orphanPaths.isEmpty()) {
	                           if (shouldIgnoreUnmappedRootsOutsideExplicitMappings(orphanPaths)) {
	                              return;
                           }
                           String message = createMappingNotFoundMessage(orphanPaths);
                           throw new VcsException(message);
	                        }
	                        if (!(Boolean)mappingFound.get()) {
	                           List<FilePath> roots = new ArrayList<FilePath>();
	                           roots.addAll(fileRoots);
	                           roots.addAll(recursiveRoots);
	                           if (shouldIgnoreUnmappedRootsOutsideExplicitMappings(roots)) {
	                              return;
	                           }
	                           throw new VcsException(createMappingNotFoundMessage(roots));
                        }

                        return;
                     } catch (TfsException var10) {
                        throw new VcsException(var10.getMessage(), var10);
                     }
                  }

                  dirtyFile = (FilePath)var7.next();
                  if (!isIgnored(dirtyFile, changeListManager, tfIgnore)) {
                     break;
                  }
	               }

	               fileRoots.add(dirtyFile);
	            }
	         }
	      }
	   }

	   private void processDirtyRoots(RootsCollection.FilePathRootsCollection roots,
	                                  final boolean recursive,
	                                  final ChangelistBuilder builder,
	                                  final ProgressIndicator progress,
	                                  final TfIgnore.Context tfIgnore,
	                                  final Ref mappingFound,
	                                  List<FilePath> orphanPaths) throws TfsException {
	      if (roots.isEmpty()) {
	         return;
	      }
	      long started = TfvcHistoryDiagnostics.start();
	      List<FilePath> rootsOrphans = WorkstationHelper.processByCachedWorkspaces(roots, recursive, TFSChangeProvider.this.myProject, new WorkstationHelper.VoidProcessDelegate() {
	         public void executeRequest(WorkspaceInfo workspace, List paths) throws TfsException {
	            TFSProgressUtil.checkCanceled(progress);
	            if (!TFSChangeProvider.this.isRefreshSafe()) {
	               return;
	            }
	            StatusProvider.visitByStatus(workspace, paths, recursive, progress, new ChangelistBuilderStatusVisitor(TFSChangeProvider.this.myProject, builder, workspace), TFSChangeProvider.this.myProject, tfIgnore);
	            mappingFound.set(true);
	         }
	      });
	      orphanPaths.addAll(rootsOrphans);
	      TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, started,
	          "TFVC Local Changes refresh slow: recursive=" + recursive
	              + " roots=" + roots.size()
	              + " orphanPaths=" + rootsOrphans.size());
	   }

   private static void removeFileRootsCoveredByRecursiveRoots(RootsCollection.FilePathRootsCollection fileRoots,
                                                              RootsCollection.FilePathRootsCollection recursiveRoots) {
      if (fileRoots.isEmpty() || recursiveRoots.isEmpty()) {
         return;
      }
      for (Iterator<FilePath> fileIterator = fileRoots.iterator(); fileIterator.hasNext();) {
         FilePath fileRoot = fileIterator.next();
         for (Iterator<FilePath> recursiveIterator = recursiveRoots.iterator(); recursiveIterator.hasNext();) {
            FilePath recursiveRoot = recursiveIterator.next();
            if (fileRoot != null && recursiveRoot != null && fileRoot.isUnder(recursiveRoot, false)) {
               fileIterator.remove();
               break;
            }
         }
      }
   }

   private boolean isRefreshSafe() {
      Application application = ApplicationManager.getApplication();
      return application != null
          && !application.isDisposed()
          && !application.isDisposeInProgress()
          && !this.myProject.isDisposed();
   }

   private VirtualFile getSafeVirtualFile(FilePath filePath) {
      if (filePath == null || !isRefreshSafe()) {
         return null;
      }
      try {
         VirtualFile file = filePath.getVirtualFile();
         return file != null && file.isValid() ? file : null;
      } catch (RuntimeException ignored) {
         return null;
      }
   }

   private boolean isIgnored(FilePath filePath, ChangeListManager changeListManager, TfIgnore.Context tfIgnore) {
      VirtualFile dirtyVirtualFile = getSafeVirtualFile(filePath);
      return dirtyVirtualFile != null && changeListManager.isIgnoredFile(dirtyVirtualFile) || tfIgnore.isIgnored(filePath);
   }

   private String createMappingNotFoundMessage(Iterable<FilePath> orphanPaths) {
      Iterator<FilePath> iterator = orphanPaths.iterator();
      if (!iterator.hasNext()) {
         return "Team Foundation Server mappings not found";
      }
      FilePath first = iterator.next();
      if (iterator.hasNext()) {
         return "Team Foundation Server mappings not found";
      }
      return MessageFormat.format(
          "Team Foundation Server mappings not found for ''{0}''. Open TFS -> Manage... and use Add local mapping to add an explicit local mapping with server URI, workspace name, TFVC server path, and local path.",
          first.getPresentableUrl());
   }

   private boolean shouldIgnoreUnmappedRootsOutsideExplicitMappings(Iterable<FilePath> roots) {
      if (!RestTfvcExplicitWorkspaceMappingProvider.hasAnyConfiguredMapping(this.myProject)) {
         return false;
      }
      Iterator<FilePath> iterator = roots.iterator();
      boolean hasRoot = false;
      while (iterator.hasNext()) {
         TFSProgressUtil.checkCanceled(null);
         hasRoot = true;
         FilePath root = iterator.next();
         if (RestTfvcExplicitWorkspaceMappingProvider.intersectsActiveConfiguredMapping(this.myProject, root, true)) {
            return false;
         }
      }
      return hasRoot;
   }

   // $FF: synthetic method
   private static void $$$reportNull$$$0(int var0) {
      Object[] var10001 = new Object[3];
      switch(var0) {
      case 0:
      default:
         var10001[0] = "dirtyScope";
         break;
      case 1:
         var10001[0] = "builder";
         break;
      case 2:
         var10001[0] = "progress";
         break;
      case 3:
         var10001[0] = "addGate";
      }

      var10001[1] = "org/jetbrains/tfsIntegration/core/TFSChangeProvider";
      var10001[2] = "getChanges";
      throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", var10001));
   }
}
