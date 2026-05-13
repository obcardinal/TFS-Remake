package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.fileEditor.impl.LoadTextUtil;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Ref;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.annotate.AnnotationProvider;
import com.intellij.openapi.vcs.annotate.FileAnnotation;
import com.intellij.openapi.vcs.history.VcsFileRevision;
import com.intellij.openapi.vcs.history.VcsRevisionNumber.Int;
import com.intellij.openapi.vfs.VirtualFile;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ExtendedItem;
import java.text.MessageFormat;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.AnnotationBuilder;
import org.jetbrains.tfsIntegration.core.tfs.ModernTfvcVersionControlServer;
import org.jetbrains.tfsIntegration.core.tfs.RestTfvcExplicitWorkspaceMappingProvider;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlServer;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.Workstation;
import org.jetbrains.tfsIntegration.core.tfs.modern.WorkspaceAnnotationVersionResolver;
import org.jetbrains.tfsIntegration.core.tfs.modern.WorkspaceAnnotationVersionResolver.Decision;
import org.jetbrains.tfsIntegration.core.tfs.version.ChangesetVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.version.LatestVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.version.VersionSpecBase;
import org.jetbrains.tfsIntegration.core.tfs.version.WorkspaceVersionSpec;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class TFSAnnotationProvider implements AnnotationProvider {
  private static final Logger LOG = Logger.getInstance(TFSAnnotationProvider.class);
  private static final int CURRENT_CHANGESET = 0;
  @NotNull
  private final TFSVcs myVcs;

  public TFSAnnotationProvider(@NotNull TFSVcs vcs) {
    if (vcs == null) {
      throw new IllegalArgumentException("Argument for @NotNull parameter 'vcs' must not be null");
    }
    this.myVcs = vcs;
  }

  @Nullable
  public FileAnnotation annotate(VirtualFile file) throws VcsException {
    return annotate(file, CURRENT_CHANGESET);
  }

  @Nullable
  public FileAnnotation annotate(VirtualFile file, VcsFileRevision revision) throws VcsException {
    return annotate(file, ((Int) revision.getRevisionNumber()).getValue());
  }

  @Nullable
  private FileAnnotation annotate(VirtualFile file, int changeset) throws VcsException {
    final Ref exception = new Ref();
    final Ref result = new Ref();
    Runnable runnable = new Runnable() {
      @Override
      public void run() {
        long started = TfvcHistoryDiagnostics.start();
        try {
          ProgressIndicator progressIndicator = ProgressManager.getInstance().getProgressIndicator();
          TFSProgressUtil.setIndeterminate(progressIndicator, true);
          FilePath localPath = TfsFileUtil.getFilePath(file);
          Collection workspaces;
          Throwable workspaceLookupException = null;
          try {
            workspaces = Workstation.getInstance().findWorkspaces(localPath, false, myVcs.getProject());
          } catch (ProcessCanceledException e) {
            throw e;
          } catch (TfsException e) {
            workspaces = Collections.emptyList();
            workspaceLookupException = e;
          } catch (RuntimeException e) {
            workspaces = Collections.emptyList();
            workspaceLookupException = e;
          } catch (LinkageError e) {
            workspaces = Collections.emptyList();
            workspaceLookupException = e;
          }
          TFSProgressUtil.checkCanceled(progressIndicator);
          if (workspaces.isEmpty()) {
            RestTfvcExplicitWorkspaceMappingProvider.ExplicitMapping explicitMapping =
                RestTfvcExplicitWorkspaceMappingProvider.findAnnotationMapping(myVcs.getProject(), localPath, false);
            if (explicitMapping != null) {
              WorkspaceInfo workspace = explicitMapping.getWorkspace();
              String serverPath = explicitMapping.getServerPath();
              if (!canUseModernRest(workspace, serverPath)) {
                exception.set(new VcsException(
                    "REST annotation is not available for the explicit TFS local mapping. Check the TFS server credentials and REST feature settings."));
                return;
              }
              VersionSpecBase versionSpec = changeset == CURRENT_CHANGESET
                  ? explicitCurrentVersionSpec(workspace, explicitMapping.getLocalPath(), serverPath)
                  : new ChangesetVersionSpec(changeset);
              List revisionList = TFSHistoryProvider.getRevisions(myVcs.getProject(), explicitMapping.getLocalPath(),
                  serverPath, false, workspace, versionSpec);
              TFSProgressUtil.checkCanceled(progressIndicator);
              if (revisionList.isEmpty()) {
                TfvcHistoryDiagnostics.info(LOG, "TFVC annotation history empty: changeset=" + changeset
                    + " explicitMapping=true"
                    + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started)
                    + " " + TfvcHistoryDiagnostics.pathMarker(serverPath));
                return;
              }
              result.set(annotate(workspace, explicitMapping.getLocalPath(), serverPath, revisionList,
                  changeset == CURRENT_CHANGESET ? file : null));
              TfvcHistoryDiagnostics.info(LOG, "TFVC annotation loaded: revisions=" + revisionList.size()
                  + " changeset=" + changeset
                  + " explicitMapping=true"
                  + " resolvedLocalVersion=false"
                  + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started)
                  + " " + TfvcHistoryDiagnostics.pathMarker(serverPath));
              return;
            }
            if (workspaceLookupException != null) {
              exception.set(new VcsException(workspaceLookupException));
              return;
            }
            exception.set(new VcsException(MessageFormat.format(
                "Mappings not found for file ''{0}''", localPath.getPresentableUrl())));
            return;
          }

          WorkspaceInfo workspace = (WorkspaceInfo) workspaces.iterator().next();
          Map path2item = workspace.getExtendedItems(Collections.singletonList(localPath), myVcs.getProject(),
              TFSBundle.message("loading.item"));
          if (path2item.isEmpty()) {
            exception.set(new VcsException(MessageFormat.format("''{0}'' is unversioned",
                localPath.getPresentableUrl())));
            return;
          }

          ExtendedItem extendedItem = (ExtendedItem) path2item.get(localPath);
          if (extendedItem == null) {
            exception.set(new VcsException(MessageFormat.format("''{0}'' is unversioned",
                localPath.getPresentableUrl())));
            return;
          }

          TFSProgressUtil.checkCanceled(progressIndicator);
          /*
           * Current-file annotation can use the REST history/content bridge only when the
           * workspace local version is known and there is no pending local content state.
           */
          AnnotationVersion annotationVersion = changeset == CURRENT_CHANGESET
              ? resolveCurrentAnnotationVersion(myVcs.getProject(), workspace, localPath, extendedItem,
                  DEFAULT_REST_AVAILABILITY)
              : new AnnotationVersion(extendedItem.getSitem(), new ChangesetVersionSpec(changeset), false);
          VersionSpecBase versionSpec = annotationVersion.getVersionSpec();
          String serverPath = annotationVersion.getServerPath();

          List revisionList = TFSHistoryProvider.getRevisions(myVcs.getProject(), localPath, serverPath, false, workspace,
              versionSpec);
          TFSProgressUtil.checkCanceled(progressIndicator);
          if (revisionList.isEmpty()) {
            TfvcHistoryDiagnostics.info(LOG, "TFVC annotation history empty: changeset=" + changeset
                + " resolvedLocalVersion=" + annotationVersion.isResolvedToLocalVersion()
                + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started)
                + " " + TfvcHistoryDiagnostics.pathMarker(serverPath));
            return;
          }

          result.set(annotate(workspace, localPath, serverPath, revisionList,
              changeset == CURRENT_CHANGESET ? file : null));
          TfvcHistoryDiagnostics.info(LOG, "TFVC annotation loaded: revisions=" + revisionList.size()
              + " changeset=" + changeset
              + " resolvedLocalVersion=" + annotationVersion.isResolvedToLocalVersion()
              + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started)
              + " " + TfvcHistoryDiagnostics.pathMarker(serverPath));
        } catch (TfsException e) {
          TfvcHistoryDiagnostics.info(LOG, "TFVC annotation failed: error=" + e.getClass().getName()
              + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
          exception.set(new VcsException(e));
        } catch (VcsException e) {
          TfvcHistoryDiagnostics.info(LOG, "TFVC annotation failed: error=" + e.getClass().getName()
              + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
          exception.set(e);
        }
      }
    };
    if (ApplicationManager.getApplication().isDispatchThread()) {
      ProgressManager.getInstance().runProcessWithProgressSynchronously(runnable, "Computing Annotations", true,
          myVcs.getProject());
    } else {
      runnable.run();
    }

    if (!exception.isNull()) {
      throw (VcsException) exception.get();
    }
    return (FileAnnotation) result.get();
  }

  static AnnotationVersion resolveCurrentAnnotationVersion(WorkspaceInfo workspace,
                                                           String localPath,
                                                           ExtendedItem extendedItem,
                                                           RestAvailability restAvailability) {
    VersionSpecBase fallback = new WorkspaceVersionSpec(workspace.getName(), workspace.getOwnerName());
    String fallbackServerPath = extendedItem.getSitem();
    Decision decision = WorkspaceAnnotationVersionResolver.resolveCurrentFile(extendedItem, localPath);
    if (decision.isResolved() && restAvailability.canUseModernRest(workspace, decision.getServerPath())) {
      return new AnnotationVersion(decision.getServerPath(), new ChangesetVersionSpec(decision.getChangesetVersion()),
          true);
    }
    return new AnnotationVersion(fallbackServerPath, fallback, false);
  }

  static AnnotationVersion resolveCurrentAnnotationVersion(@Nullable Project project,
                                                           WorkspaceInfo workspace,
                                                           FilePath localPath,
                                                           ExtendedItem extendedItem,
                                                           RestAvailability restAvailability) {
    AnnotationVersion verifiedBaseVersion =
        resolveVerifiedLocalAnnotationVersion(project, workspace, localPath, extendedItem, restAvailability);
    if (verifiedBaseVersion != null) {
      return verifiedBaseVersion;
    }
    return resolveCurrentAnnotationVersion(
        workspace,
        localPath == null ? null : localPath.getPath(),
        extendedItem,
        restAvailability);
  }

  @Nullable
  private static AnnotationVersion resolveVerifiedLocalAnnotationVersion(@Nullable Project project,
                                                                         WorkspaceInfo workspace,
                                                                         FilePath localPath,
                                                                         ExtendedItem extendedItem,
                                                                         RestAvailability restAvailability) {
    if (project == null || workspace == null || localPath == null || extendedItem == null) {
      return null;
    }
    String expectedServerPath = serverPath(extendedItem);
    RestTfvcVerifiedLocalVersionEntry marker =
        RestTfvcVerifiedLocalVersionStore.find(project, workspace, localPath, expectedServerPath);
    if (!canUseVerifiedMarkerForAnnotation(marker, extendedItem)) {
      return null;
    }
    String serverPath = marker.getServerPath();
    if (!restAvailability.canUseModernRest(workspace, serverPath)) {
      return null;
    }
    return new AnnotationVersion(serverPath, new ChangesetVersionSpec(marker.getLocalVersion()), true);
  }

  private static boolean canUseVerifiedMarkerForAnnotation(@Nullable RestTfvcVerifiedLocalVersionEntry marker,
                                                           @Nullable ExtendedItem extendedItem) {
    if (marker == null || marker.getLocalVersion() <= 0) {
      return false;
    }
    if (extendedItem == null) {
      return true;
    }
    if (extendedItem.getItemid() > RestTfvcVerifiedLocalVersionStore.UNKNOWN_ITEM_ID
        && marker.getItemId() > RestTfvcVerifiedLocalVersionStore.UNKNOWN_ITEM_ID
        && extendedItem.getItemid() != marker.getItemId()) {
      return false;
    }
    return extendedItem.getLatest() == Integer.MIN_VALUE || marker.getLocalVersion() <= extendedItem.getLatest();
  }

  private static final RestAvailability DEFAULT_REST_AVAILABILITY = new RestAvailability() {
    @Override
    public boolean canUseModernRest(WorkspaceInfo workspace, String serverPath) {
      return TFSAnnotationProvider.canUseModernRest(workspace, serverPath);
    }
  };

  interface RestAvailability {
    boolean canUseModernRest(WorkspaceInfo workspace, String serverPath);
  }

  static final class AnnotationVersion {
    private final String serverPath;
    private final VersionSpecBase versionSpec;
    private final boolean resolvedToLocalVersion;

    AnnotationVersion(String serverPath, VersionSpecBase versionSpec, boolean resolvedToLocalVersion) {
      this.serverPath = serverPath;
      this.versionSpec = versionSpec;
      this.resolvedToLocalVersion = resolvedToLocalVersion;
    }

    String getServerPath() {
      return serverPath;
    }

    VersionSpecBase getVersionSpec() {
      return versionSpec;
    }

    boolean isResolvedToLocalVersion() {
      return resolvedToLocalVersion;
    }
  }

  private static boolean canUseModernRest(WorkspaceInfo workspace, String serverPath) {
    if (workspace == null || workspace.getServer() == null) {
      return false;
    }
    try {
      VersionControlServer vcs = workspace.getServer().getVCS();
      return vcs instanceof ModernTfvcVersionControlServer &&
          ((ModernTfvcVersionControlServer) vcs).canUseRestForPath(serverPath);
    } catch (Throwable ignored) {
      return false;
    }
  }

  @Nullable
  private static String serverPath(@Nullable ExtendedItem item) {
    if (item == null) {
      return null;
    }
    if (isServerPath(item.getTitem())) {
      return item.getTitem();
    }
    if (isServerPath(item.getSitem())) {
      return item.getSitem();
    }
    return null;
  }

  private static boolean isServerPath(@Nullable String value) {
    return value != null && value.replace('\\', '/').startsWith("$/");
  }

  @Nullable
  private VersionSpecBase explicitCurrentVersionSpec(@NotNull WorkspaceInfo workspace,
                                                     @NotNull FilePath localPath,
                                                     @NotNull String serverPath) {
    RestTfvcVerifiedLocalVersionEntry marker =
        RestTfvcVerifiedLocalVersionStore.find(myVcs.getProject(), workspace, localPath, serverPath);
    if (marker != null && marker.getLocalVersion() > 0) {
      return new ChangesetVersionSpec(marker.getLocalVersion());
    }
    return LatestVersionSpec.INSTANCE;
  }

  @Nullable
  private FileAnnotation annotate(WorkspaceInfo workspace,
                                  final FilePath localPath,
                                  String serverPath,
                                  List revisions,
                                  @Nullable VirtualFile currentFile) throws VcsException {
    final ProgressIndicator progressIndicator = ProgressManager.getInstance().getProgressIndicator();
    AnnotationBuilder annotationBuilder = new AnnotationBuilder(revisions, new AnnotationBuilder.ContentProvider() {
      @Override
      public String getContent(TFSFileRevision revision) throws VcsException {
        TFSProgressUtil.checkCanceled(progressIndicator);
        long started = TfvcHistoryDiagnostics.start();
        int changeset = revision.getRevisionNumber().getValue();
        String content;
        try {
          content = revision.createContentRevision().getContent();
        } catch (VcsException e) {
          TfvcHistoryDiagnostics.info(LOG, "TFVC annotation content failed: changeset=" + changeset
              + " error=" + e.getClass().getName()
              + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
          throw e;
        }
        if (content == null) {
          TfvcHistoryDiagnostics.info(LOG, "TFVC annotation content empty: changeset=" + changeset
              + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
          String errorMessage = MessageFormat.format("Cannot load content for file ''{0}'', rev. {1}",
              localPath.getPresentableUrl(), changeset);
          throw new VcsException(errorMessage);
        }
        TfvcHistoryDiagnostics.verbose(LOG, "TFVC annotation content loaded: changeset=" + changeset
            + " chars=" + content.length()
            + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
        return content;
      }
    });
    AnnotationBuilder.DisplayedContentAlignment displayedAlignment = null;
    if (shouldAlignAnnotationToDisplayedContent(currentFile)) {
      TFSProgressUtil.checkCanceled(progressIndicator);
      displayedAlignment = AnnotationBuilder.alignLineRevisionsToDisplayedContent(
          annotationBuilder.getLineRevisions(),
          annotationBuilder.getAnnotatedContent(),
          loadCurrentAnnotationContentOrThrow(currentFile));
    }
    return new TFSFileAnnotation(myVcs, workspace, serverPath, annotationBuilder.getAnnotatedContent(),
        annotationBuilder.getLineRevisions(),
        displayedAlignment == null ? null : displayedAlignment.getAnnotatedContent(),
        displayedAlignment == null ? null : displayedAlignment.getLineRevisions(),
        currentFile == null ? localPath.getVirtualFile() : currentFile);
  }

  private boolean shouldAlignAnnotationToDisplayedContent(@Nullable VirtualFile currentFile) {
    // Avoid double-shifting annotations: platform line-status tracking already maps current lines to VCS lines.
    return currentFile != null && !TFSFileAnnotation.hasOperationalLineStatusTracker(myVcs.getProject(), currentFile);
  }

  @Nullable
  private String loadCurrentAnnotationContent(@Nullable VirtualFile currentFile) {
    if (currentFile == null || !currentFile.isValid() || currentFile.isDirectory()) {
      return null;
    }
    try {
      Document cachedDocument = FileDocumentManager.getInstance().getCachedDocument(currentFile);
      if (cachedDocument != null) {
        return cachedDocument.getText();
      }
      return LoadTextUtil.loadText(currentFile).toString();
    } catch (Throwable e) {
      TfvcHistoryDiagnostics.info(LOG, "TFVC annotation local content unavailable: error="
          + e.getClass().getName());
      return null;
    }
  }

  private String loadCurrentAnnotationContentOrThrow(@Nullable VirtualFile currentFile) throws VcsException {
    String content = loadCurrentAnnotationContent(currentFile);
    if (content == null) {
      throw new VcsException("Cannot load current file content for TFS annotation line-count alignment.");
    }
    return content;
  }
}
