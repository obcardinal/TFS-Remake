package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Pair;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.openapi.vcs.CheckinProjectPanel;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.ProjectLevelVcsManager;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.changes.Change;
import com.intellij.openapi.vcs.changes.CommitContext;
import com.intellij.openapi.vcs.changes.ContentRevision;
import com.intellij.openapi.vcs.changes.LocalChangeList;
import com.intellij.openapi.vcs.checkin.CheckinChangeListSpecificComponent;
import com.intellij.openapi.vcs.checkin.CheckinEnvironment;
import com.intellij.openapi.vcs.history.VcsRevisionNumber;
import com.intellij.openapi.vcs.ui.RefreshableOnComponent;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.ui.MultiLineTooltipUI;
import com.intellij.ui.components.labels.BoldLabel;
import com.intellij.util.ui.UIUtil;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType_type0;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.CheckinResult;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.CheckinWorkItemAction;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.DeletedState;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Failure;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Item;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.PendingChange;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.RecursionType;
import java.awt.BorderLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JToolTip;
import org.jetbrains.annotations.NonNls;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.checkin.CheckinParameters;
import org.jetbrains.tfsIntegration.core.tfs.ChangeTypeMask;
import org.jetbrains.tfsIntegration.core.tfs.ItemPath;
import org.jetbrains.tfsIntegration.core.tfs.ResultWithFailures;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.core.tfs.TfsRevisionNumber;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlPath;
import org.jetbrains.tfsIntegration.core.tfs.WorkItemsCheckinParameters;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkstationHelper;
import org.jetbrains.tfsIntegration.core.tfs.conflicts.DialogContentMerger;
import org.jetbrains.tfsIntegration.core.tfs.modern.PluginTfvcClientFactory;
import org.jetbrains.tfsIntegration.core.tfs.modern.PluginWitClientFactory;
import org.jetbrains.tfsIntegration.core.tfs.operations.ByteLineThreeWayMerge;
import org.jetbrains.tfsIntegration.core.tfs.operations.ScheduleForAddition;
import org.jetbrains.tfsIntegration.core.tfs.operations.ScheduleForDeletion;
import org.jetbrains.tfsIntegration.core.tfs.version.ChangesetVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItem;
import org.jetbrains.tfsIntegration.exceptions.OperationFailedException;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcCheckinChange;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcCheckinFeatureGate;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcCheckinRequest;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcCheckinResult;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcCheckinService;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangeset;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;
import org.jetbrains.tfsIntegration.tfvc.TfvcHttpException;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;
import org.jetbrains.tfsIntegration.tfvc.TfvcEncoding;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;
import org.jetbrains.tfsIntegration.tfvc.TfvcVersionDescriptor;
import org.jetbrains.tfsIntegration.ui.CheckinParametersDialog;
import org.jetbrains.tfsIntegration.ui.ContentTriplet;
import org.jetbrains.tfsIntegration.wit.WitClient;
import org.jetbrains.tfsIntegration.wit.WitException;
import org.jetbrains.tfsIntegration.wit.WitHttpException;

public class TFSCheckinEnvironment implements CheckinEnvironment {
   private static final Logger LOG = Logger.getInstance(TFSCheckinEnvironment.class);
   private static final long SOURCE_OWNED_ENCODING_PROBE_MAX_BYTES = 1024L * 1024L;
   private static final Map<String, Integer> SOURCE_OWNED_MERGED_EDIT_BASES =
      Collections.synchronizedMap(new HashMap<String, Integer>());
   private static final String OUTDATED_SERVER_CONTENT_MERGED_MESSAGE =
      "REST TFVC check-in was not created because some edited files were out of date compared with the server.\n\n"
         + "The plugin downloaded the latest server content and tried to merge it into your local files. "
         + "If a non-trivial merge was needed, IntelliJ's merge dialog was opened so you could resolve it.\n\n"
         + "Please review the updated files and run Check-in again.";

   @NotNull
   private final TFSVcs myVcs;

   public TFSCheckinEnvironment(@NotNull TFSVcs vcs) {
      if (vcs == null) {
         $$$reportNull$$$0(0);
      }      this.myVcs = vcs;
   }

   @NotNull
   public RefreshableOnComponent createCommitOptions(@NotNull final CheckinProjectPanel commitPanel, @NotNull CommitContext commitContext) {
      if (commitPanel == null) {
         $$$reportNull$$$0(1);
      }

      if (commitContext == null) {
         $$$reportNull$$$0(2);
      }

      JPanel panel = new JPanel(new BorderLayout(5, 4));
      JPanel statusPanel = new JPanel(new BorderLayout(5, 0));
      this.myVcs.getCheckinData().messageLabel = new BoldLabel() {
         public JToolTip createToolTip() {
            JToolTip toolTip = new JToolTip() {
               {
                  this.setUI(new MultiLineTooltipUI());
               }
            };
            toolTip.setComponent(this);
            return toolTip;
         }
      };
      statusPanel.add(this.myVcs.getCheckinData().messageLabel, BorderLayout.WEST);
      JButton configureButton = new JButton("Configure...");
      configureButton.setEnabled(false);
      statusPanel.add(configureButton, BorderLayout.EAST);
      configureButton.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent event) {
            CheckinParameters copy = TFSCheckinEnvironment.this.myVcs.getCheckinData().parameters.createCopy();
            CheckinParametersDialog d = new CheckinParametersDialog(commitPanel.getProject(), copy);
            if (d.showAndGet()) {
               TFSCheckinEnvironment.this.myVcs.getCheckinData().parameters = copy;
               TFSCheckinEnvironment.updateMessage(TFSCheckinEnvironment.this.myVcs.getCheckinData());
            }

         }
      });
      panel.add(statusPanel, BorderLayout.NORTH);
      return new TFSCheckinEnvironment.TFSAdditionalOptionsPanel(panel, commitPanel, configureButton);
   }

   public static void updateMessage(TFSVcs.CheckinData checkinData) {
      if (checkinData.parameters != null) {
         Pair<String, CheckinParameters.Severity> message = checkinData.parameters.getValidationMessage(CheckinParameters.Severity.BOTH);
         if (message == null) {
            checkinData.messageLabel.setText("<html>Ready to commit</html>");
            checkinData.messageLabel.setIcon((Icon)null);
            checkinData.messageLabel.setToolTipText((String)null);
         } else {
            checkinData.messageLabel.setToolTipText((String)message.first);
            if (message.second == CheckinParameters.Severity.ERROR) {
               checkinData.messageLabel.setText("Errors found");
               checkinData.messageLabel.setIcon(UIUtil.getBalloonErrorIcon());
            } else {
               checkinData.messageLabel.setText("Warnings found");
               checkinData.messageLabel.setIcon(UIUtil.getBalloonWarningIcon());
            }
         }

      }
   }

   @Nullable
   @NonNls
   public String getHelpId() {
      return null;
   }

   public String getCheckinOperationName() {
      return "Checkin";
   }

   @NotNull
   public List<VcsException> commit(@NotNull List<? extends Change> changes, @NotNull final String commitMessage, @NotNull CommitContext commitContext, @NotNull Set<? super String> feedback) {
      if (changes == null) {
         $$$reportNull$$$0(3);
      }

      if (commitMessage == null) {
         $$$reportNull$$$0(4);
      }

      if (commitContext == null) {
         $$$reportNull$$$0(5);
      }

      if (feedback == null) {
         $$$reportNull$$$0(6);
      }

      this.myVcs.getCheckinData().messageLabel = null;
      final ProgressIndicator progressIndicator = ProgressManager.getInstance().getProgressIndicator();
      List<FilePath> files = new ArrayList();
      Iterator var7 = changes.iterator();

      while(var7.hasNext()) {
         Change change = (Change)var7.next();
         FilePath path = null;
         ContentRevision beforeRevision = change.getBeforeRevision();
         ContentRevision afterRevision = change.getAfterRevision();
         if (afterRevision != null) {
            path = afterRevision.getFile();
         } else if (beforeRevision != null) {
            path = beforeRevision.getFile();
         }

         if (path != null) {
            files.add(path);
         }
      }

      final Map<String, Integer> selectedEditBaseVersions = selectedEditBaseVersions(changes);
      final ArrayList errors = new ArrayList();
      List<SourceOwnedPendingAdd> sourceOwnedPendingAdds;
      try {
         sourceOwnedPendingAdds = sourceOwnedPendingAdds(files);
      } catch (TfsException e) {
         errors.add(new VcsException(e));
         return errors;
      }
      if (!sourceOwnedPendingAdds.isEmpty()) {
         errors.addAll(commitSourceOwnedPendingAdds(sourceOwnedPendingAdds, files, selectedEditBaseVersions, commitMessage, feedback, progressIndicator));
         this.myVcs.getCheckinData().parameters = null;
         this.myVcs.fireRevisionChanged();
         return errors;
      }
      List<SourceOwnedPendingDelete> sourceOwnedPendingDeletes;
      try {
         sourceOwnedPendingDeletes = sourceOwnedPendingDeletes(files);
      } catch (TfsException e) {
         errors.add(new VcsException(e));
         return errors;
      }
      if (!sourceOwnedPendingDeletes.isEmpty()) {
         errors.addAll(commitSourceOwnedPendingDeletes(sourceOwnedPendingDeletes, files, selectedEditBaseVersions, commitMessage, feedback, progressIndicator));
         this.myVcs.getCheckinData().parameters = null;
         this.myVcs.fireRevisionChanged();
         return errors;
      }
      List<FilePath> sourceOwnedPendingRemoves;
      try {
         sourceOwnedPendingRemoves = sourceOwnedPendingRemoves(files);
      } catch (TfsException e) {
         errors.add(new VcsException(e));
         return errors;
      }
      if (!sourceOwnedPendingRemoves.isEmpty()) {
         errors.add(new VcsException(
            "Check-in of source-owned TFVC local-workspace pending-remove files is intentionally blocked. "
               + "The files remain marked as removed from TFS locally; REST check-in remove support must be enabled in a separate slice."));
         return errors;
      }
      List<VcsException> sourceOwnedEditErrors = commitSourceOwnedEditOnly(files, selectedEditBaseVersions, commitMessage, feedback, progressIndicator);
      if (sourceOwnedEditErrors != null) {
         errors.addAll(sourceOwnedEditErrors);
         this.myVcs.getCheckinData().parameters = null;
         this.myVcs.fireRevisionChanged();
         return errors;
      }
      List<VcsException> restDryRunErrors = RestTfvcIdeCheckinDryRun.runIfEnabled(this.myVcs, changes, commitMessage, feedback);
      if (restDryRunErrors != null) {
         errors.addAll(restDryRunErrors);
         return errors;
      }

      VcsException saveError = saveAllDocumentsForCheckin(this.myVcs.getProject(), files);
      if (saveError != null) {
         return Collections.singletonList(saveError);
      }

      try {
         WorkstationHelper.processByWorkspaces(files, false, this.myVcs.getProject(), new WorkstationHelper.VoidProcessDelegate() {
            public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) throws TfsException {
               try {
                  TFSProgressUtil.setProgressText(progressIndicator, TFSBundle.message("loading.pending.changes"));
                  Collection<PendingChange> pendingChanges = workspace.getServer().getVCS().queryPendingSetsByLocalPaths(workspace.getName(), workspace.getOwnerName(), paths, RecursionType.None, TFSCheckinEnvironment.this.myVcs.getProject(), TFSBundle.message("loading.pending.changes"));
                  if (pendingChanges.isEmpty()) {
                     errors.add(new VcsException("No pending TFS changes were found for the selected files in "
                        + formatLegacyCheckinTarget(workspace)
                        + ". No changeset was created. For TFVC local workspaces, source-owned edit-only REST check-in is used only when the selected IntelliJ change carries a trusted TFS base revision."));
                     return;
                  }

                  if (!pendingChanges.isEmpty()) {
                     Collection<String> checkIn = new ArrayList();
                     TFSProgressUtil.setProgressText(progressIndicator, TFSBundle.message("uploading.files"));

                     PendingChange pendingChange;
                     for(Iterator var5 = pendingChanges.iterator(); var5.hasNext(); checkIn.add(pendingChange.getItem())) {
                        pendingChange = (PendingChange)var5.next();
                        if (pendingChange.getType() == ItemType.File) {
                           ChangeTypeMask changeType = new ChangeTypeMask(pendingChange.getChg());
                           if (changeType.contains(ChangeType_type0.Edit) || changeType.contains(ChangeType_type0.Add)) {
                              TFSProgressUtil.setProgressText2(progressIndicator, VersionControlPath.localPathFromTfsRepresentation(pendingChange.getLocal()));
                              workspace.getServer().getVCS().uploadItem(workspace, pendingChange, TFSCheckinEnvironment.this.myVcs.getProject(), (String)null);
                           }
                        }
                     }

                     TFSProgressUtil.setProgressText2(progressIndicator, "");
                     WorkItemsCheckinParameters state = TFSCheckinEnvironment.this.myVcs.getCheckinData().parameters.getWorkItems(workspace.getServer());
                     Map<WorkItem, CheckinWorkItemAction> workItemActions = state != null ? state.getWorkItemsActions() : Collections.emptyMap();
                     List<Pair<String, String>> checkinNotes = new ArrayList(TFSCheckinEnvironment.this.myVcs.getCheckinData().parameters.getCheckinNotes(workspace.getServer()).size());
                     Iterator var8 = TFSCheckinEnvironment.this.myVcs.getCheckinData().parameters.getCheckinNotes(workspace.getServer()).iterator();

                     while(var8.hasNext()) {
                        CheckinParameters.CheckinNote checkinNote = (CheckinParameters.CheckinNote)var8.next();
                        checkinNotes.add(Pair.create(checkinNote.name, StringUtil.notNullize(checkinNote.value)));
                     }

                     TFSProgressUtil.setProgressText(progressIndicator, TFSBundle.message("checking.in"));
                     ResultWithFailures<CheckinResult> result = workspace.getServer().getVCS().checkIn(workspace.getName(), workspace.getOwnerName(), checkIn, commitMessage, workItemActions, checkinNotes, TFSCheckinEnvironment.this.myVcs.getCheckinData().parameters.getPolicyOverride(workspace.getServer()), TFSCheckinEnvironment.this.myVcs.getProject(), (String)null);
                     errors.addAll(TfsUtil.getVcsExceptions(result.getFailures()));
                     Collection<String> commitFailed = new ArrayList(result.getFailures().size());
                     Iterator var10 = result.getFailures().iterator();

                     while(var10.hasNext()) {
                        Failure failure = (Failure)var10.next();
                        TFSVcs.assertTrue(failure.getItem() != null);
                        commitFailed.add(failure.getItem());
                     }

                     Collection<FilePath> invalidateRoots = new ArrayList(pendingChanges.size());
                     Collection<FilePath> invalidateFiles = new ArrayList();
                     Collection<VirtualFile> makeReadOnly = new ArrayList();
                     Iterator var13 = pendingChanges.iterator();

                     while(true) {
                        VirtualFile vcsRoot;
                        FilePath path;
                        do {
                           ChangeTypeMask changeTypex;
                           do {
                              PendingChange pendingChangex;
                              do {
	                                 if (!var13.hasNext()) {
	                                    TfsFileUtil.setReadOnly((Collection)makeReadOnly, true);
	                                    TFSProgressUtil.setProgressText(progressIndicator, TFSBundle.message("updating.work.items"));
	                                    int committedChangeset = 0;
	                                    if (commitFailed.isEmpty()) {
	                                       if (result.getResult().isEmpty()) {
	                                          errors.add(new VcsException("TFS check-in completed without server failures, but no changeset id was returned from "
	                                             + formatLegacyCheckinTarget(workspace)
	                                             + ". No successful check-in is reported; verify the server before retrying."));
                                          return;
                                       }
                                       CheckinResult checkinResult = (CheckinResult)result.getResult().iterator().next();
                                       if (checkinResult.getCset() <= 0) {
	                                          errors.add(new VcsException("TFS check-in returned an invalid changeset id from "
	                                             + formatLegacyCheckinTarget(workspace)
	                                             + ". No successful check-in is reported; verify the server before retrying."));
	                                          return;
	                                       }
	                                       committedChangeset = checkinResult.getCset();
	                                       feedback.add("TFS changeset " + checkinResult.getCset()
	                                          + " was created on " + formatLegacyCheckinTarget(workspace) + ".");
	                                       workspace.getServer().getVCS().updateWorkItemsAfterCheckin(workspace.getOwnerName(), workItemActions, checkinResult.getCset(), TFSCheckinEnvironment.this.myVcs.getProject(), (String)null);
	                                    }

	                                    if (committedChangeset > 0) {
	                                       TFSCheckinEnvironment.this.recordLegacyVerifiedLocalVersions(
	                                          workspace,
	                                          pendingChanges,
	                                          commitFailed,
	                                          committedChangeset);
	                                       TFSCheckinEnvironment.this.clearLegacySourceOwnedLocalState(
	                                          workspace,
	                                          pendingChanges,
	                                          commitFailed);
	                                       TFSCheckinEnvironment.this.invalidateUpdateBaselinesForLocalPaths(
	                                          workspace,
	                                          invalidateRoots);
	                                       TfsPostUpdateRefresh.refreshCommittedFiles(
	                                          TFSCheckinEnvironment.this.myVcs.getProject(),
	                                          invalidateRoots,
	                                          committedChangeset);
	                                       TfsFileUtil.markDirty(
	                                          TFSCheckinEnvironment.this.myVcs.getProject(),
	                                          Collections.<FilePath>emptyList(),
	                                          invalidateFiles);
	                                    } else {
	                                       TfsFileUtil.markDirty(TFSCheckinEnvironment.this.myVcs.getProject(), invalidateRoots, invalidateFiles);
	                                    }
	                                    return;
	                                 }

                                 pendingChangex = (PendingChange)var13.next();
                                 TFSVcs.assertTrue(pendingChangex.getItem() != null);
                              } while(commitFailed.contains(pendingChangex.getItem()));

                              changeTypex = new ChangeTypeMask(pendingChangex.getChg());
                              if (pendingChangex.getType() == ItemType.File && (changeTypex.contains(ChangeType_type0.Edit) || changeTypex.contains(ChangeType_type0.Add) || changeTypex.contains(ChangeType_type0.Rename))) {
                                 VirtualFile file = VersionControlPath.getVirtualFile(pendingChangex.getLocal());
                                 if (file != null && file.isValid()) {
                                    makeReadOnly.add(file);
                                 }
                              }

                              path = VersionControlPath.getFilePath(pendingChangex.getLocal(), pendingChangex.getType() == ItemType.Folder);
                              invalidateRoots.add(path);
                           } while(!changeTypex.contains(ChangeType_type0.Add) && !changeTypex.contains(ChangeType_type0.Rename));

                           vcsRoot = ProjectLevelVcsManager.getInstance(TFSCheckinEnvironment.this.myVcs.getProject()).getVcsRootFor(path);
                        } while(vcsRoot == null);

                        FilePath vcsRootPath = TfsFileUtil.getFilePath(vcsRoot);

                        for(FilePath parent = path.getParentPath(); parent != null && parent.isUnder(vcsRootPath, false); parent = parent.getParentPath()) {
                           invalidateFiles.add(parent);
                        }
                     }
                  }
               } catch (IOException var20) {
                  errors.add(new VcsException(var20));
               }
            }
         });
      } catch (TfsException var12) {
         errors.add(new VcsException(var12));
      }

      this.myVcs.getCheckinData().parameters = null;
      this.myVcs.fireRevisionChanged();
      if (errors == null) {
         $$$reportNull$$$0(7);
      }

	      return errors;
	   }

   @Nullable
   private static VcsException saveAllDocumentsForCheckin(@NotNull Project project,
                                                          @NotNull Collection<? extends FilePath> localPaths) {
      if (ApplicationManager.getApplication().isDisposed()
         || ApplicationManager.getApplication().isDisposeInProgress()
         || project.isDisposed()) {
         return new VcsException("Cannot save documents before TFS check-in because the IDE or project is disposing.");
      }
      final VcsException[] error = new VcsException[]{null};
      Runnable saveRunnable = new Runnable() {
         public void run() {
            try {
               FileDocumentManager.getInstance().saveAllDocuments();
               error[0] = verifySelectedDocumentsSaved(localPaths);
            } catch (ProcessCanceledException e) {
               throw e;
            } catch (RuntimeException e) {
               error[0] = documentSaveException(e);
            }
         }
      };

      try {
         if (ApplicationManager.getApplication().isDispatchThread()) {
            saveRunnable.run();
         } else {
            if (ApplicationManager.getApplication().isReadAccessAllowed()) {
               return new VcsException("Cannot save documents before TFS check-in from inside a read action.");
            }
            ApplicationManager.getApplication().invokeAndWait(saveRunnable, ModalityState.defaultModalityState());
         }
      } catch (ProcessCanceledException e) {
         throw e;
      } catch (RuntimeException e) {
         return documentSaveException(e);
      }
      return error[0];
   }

   @Nullable
   private static VcsException verifySelectedDocumentsSaved(@NotNull Collection<? extends FilePath> localPaths) {
      Set<String> selectedPaths = new LinkedHashSet<String>();
      for (FilePath localPath : localPaths) {
         if (localPath != null && !localPath.isDirectory()) {
            selectedPaths.add(FileUtil.toSystemIndependentName(localPath.getPath()));
         }
      }
      if (selectedPaths.isEmpty()) {
         return null;
      }

      FileDocumentManager documentManager = FileDocumentManager.getInstance();
      Document[] unsavedDocuments = documentManager.getUnsavedDocuments();
      for (Document document : unsavedDocuments) {
         if (document == null) {
            continue;
         }
         VirtualFile file = documentManager.getFile(document);
         if (file != null && selectedPaths.contains(FileUtil.toSystemIndependentName(file.getPath()))) {
            return new VcsException("Cannot save documents before TFS check-in because selected file is still unsaved: "
               + file.getPresentableUrl() + ".");
         }
      }
      return null;
   }

   private static VcsException documentSaveException(RuntimeException e) {
      return new VcsException("Cannot save documents before TFS check-in: "
         + StringUtil.notNullize(e.getMessage(), e.getClass().getSimpleName()), e);
   }

	   @Nullable
	   public List<VcsException> scheduleMissingFileForDeletion(@NotNull List<? extends FilePath> files) {
      if (files == null) {
         $$$reportNull$$$0(8);
      }

      final ArrayList errors = new ArrayList();

      try {
         List<FilePath> orphanPaths = WorkstationHelper.processByWorkspacesWithExplicitMappings(files, false, this.myVcs.getProject(), new WorkstationHelper.VoidProcessDelegate() {
            public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) {
               Collection<VcsException> schedulingErrors =
                  ScheduleForDeletion.scheduleMissingFilesForDeletion(TFSCheckinEnvironment.this.myVcs.getProject(), workspace, paths);
               errors.addAll(schedulingErrors);
            }
         });
         for (FilePath orphanPath : orphanPaths) {
            errors.add(new VcsException("Team Foundation Server mapping not found for: " + orphanPath.getPresentableUrl()));
         }
      } catch (TfsException var4) {
         errors.add(new VcsException(var4));
      }

      return errors;
   }

   @Nullable
   public List<VcsException> scheduleUnversionedFilesForAddition(@NotNull List<? extends VirtualFile> files) {
      if (files == null) {
         $$$reportNull$$$0(9);
      }

      final ArrayList exceptions = new ArrayList();

      try {
         List<FilePath> addableFiles = ScheduleForAddition.collectAddableFilePaths(TfsFileUtil.getFilePaths((Collection)files));
         List<FilePath> orphans = WorkstationHelper.processByWorkspacesWithExplicitMappings(addableFiles, false, this.myVcs.getProject(), new WorkstationHelper.VoidProcessDelegate() {
            public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) {
               Collection<VcsException> schedulingErrors = ScheduleForAddition.execute(TFSCheckinEnvironment.this.myVcs.getProject(), workspace, paths);
               exceptions.addAll(schedulingErrors);
            }
         });
         if (!orphans.isEmpty()) {
            StringBuilder s = new StringBuilder();

            FilePath orpan;
            for(Iterator var5 = orphans.iterator(); var5.hasNext(); s.append(orpan.getPresentableUrl())) {
               orpan = (FilePath)var5.next();
               if (s.length() > 0) {
                  s.append("\n");
               }
            }

            exceptions.add(new VcsException("Team Foundation Server mapping not found for: " + s.toString()));
         }
      } catch (TfsException var7) {
         exceptions.add(new VcsException(var7));
      }

      return exceptions;
   }

   private List<SourceOwnedPendingAdd> sourceOwnedPendingAdds(List<FilePath> files) throws TfsException {
      final List<SourceOwnedPendingAdd> result = new ArrayList<SourceOwnedPendingAdd>();
      WorkstationHelper.processByWorkspacesWithExplicitMappings(files, false, this.myVcs.getProject(), new WorkstationHelper.VoidProcessDelegate() {
         public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) {
            for (ItemPath path : paths) {
               RestTfvcPendingAddEntry entry = RestTfvcPendingAddStore.find(TFSCheckinEnvironment.this.myVcs.getProject(), workspace, path.getLocalPath());
               if (entry != null) {
                  result.add(new SourceOwnedPendingAdd(workspace, path.getLocalPath(), entry));
               }
            }
         }
      });
      return result;
   }

   private List<VcsException> commitSourceOwnedPendingAdds(List<SourceOwnedPendingAdd> pendingAdds,
                                                           List<FilePath> files,
                                                           Map<String, Integer> selectedEditBaseVersions,
                                                           String commitMessage,
                                                           Set<? super String> feedback,
                                                           ProgressIndicator progressIndicator) {
      List<VcsException> errors = new ArrayList<VcsException>();
      SourceOwnedRestCheckin restCheckin;
      try {
         restCheckin = buildSourceOwnedRestCheckin(files, selectedEditBaseVersions);
      } catch (TfsException e) {
         errors.add(new VcsException(e));
         return errors;
      }

      return commitSourceOwnedRestCheckin(restCheckin, pendingAdds, commitMessage, feedback, progressIndicator);
   }

   private List<VcsException> commitSourceOwnedPendingDeletes(List<SourceOwnedPendingDelete> pendingDeletes,
                                                              List<FilePath> files,
                                                              Map<String, Integer> selectedEditBaseVersions,
                                                              String commitMessage,
                                                              Set<? super String> feedback,
                                                              ProgressIndicator progressIndicator) {
      List<VcsException> errors = new ArrayList<VcsException>();
      SourceOwnedRestCheckin restCheckin;
      try {
         restCheckin = buildSourceOwnedRestCheckin(files, selectedEditBaseVersions);
      } catch (TfsException e) {
         errors.add(new VcsException(e));
         return errors;
      }

      return commitSourceOwnedRestCheckin(restCheckin, Collections.<SourceOwnedPendingAdd>emptyList(), commitMessage, feedback, progressIndicator);
   }

   @Nullable
   private List<VcsException> commitSourceOwnedEditOnly(List<FilePath> files,
                                                        Map<String, Integer> selectedEditBaseVersions,
                                                        String commitMessage,
                                                        Set<? super String> feedback,
                                                        ProgressIndicator progressIndicator) {
      if (!hasSelectedEditCandidate(files, selectedEditBaseVersions)) {
         return null;
      }
      List<VcsException> errors = new ArrayList<VcsException>();
      SourceOwnedRestCheckin restCheckin;
      try {
         restCheckin = buildSourceOwnedRestCheckin(files, selectedEditBaseVersions);
      } catch (TfsException e) {
         errors.add(new VcsException(e));
         return errors;
      }
      if (restCheckin.pendingAdds.isEmpty()
         && restCheckin.pendingEdits.isEmpty()
         && restCheckin.pendingDeletes.isEmpty()
         && restCheckin.unsupportedSelectedFiles.isEmpty()) {
         return null;
      }
      return commitSourceOwnedRestCheckin(restCheckin, Collections.<SourceOwnedPendingAdd>emptyList(), commitMessage, feedback, progressIndicator);
   }

   private List<VcsException> commitSourceOwnedRestCheckin(SourceOwnedRestCheckin restCheckin,
                                                          List<SourceOwnedPendingAdd> pendingAdds,
                                                          String commitMessage,
                                                          Set<? super String> feedback,
                                                          ProgressIndicator progressIndicator) {
      List<VcsException> errors = new ArrayList<VcsException>();
      VcsException validationError = validateSourceOwnedRestCheckin(restCheckin, pendingAdds);
      if (validationError != null) {
         errors.add(validationError);
         return errors;
      }

      validationError = validateSourceOwnedPendingAddCheckinState(restCheckin.workspace.getServer());
      if (validationError != null) {
         errors.add(validationError);
         return errors;
      }

      RestTfvcCheckinFeatureGate gate = RestTfvcCheckinFeatureGate.fromEnvironment();
      if (!gate.shouldExecuteLive()) {
         String message = gate.isEnabled()
            ? "REST TFVC source-owned add/edit check-in dry-run completed. No changeset was created."
            : "REST TFVC source-owned add/edit check-in is disabled. Enable "
               + RestTfvcCheckinFeatureGate.ENABLED_PROPERTY + " and "
               + RestTfvcCheckinFeatureGate.LIVE_PROPERTY + " to create a changeset.";
         feedback.add(message);
         errors.add(new VcsException(message));
         return errors;
      }

      VcsException saveError = saveAllDocumentsForCheckin(
         this.myVcs.getProject(),
         sourceOwnedRestCheckinLocalPaths(restCheckin));
      if (saveError != null) {
         errors.add(saveError);
         return errors;
      }

      TfvcClient client = new PluginTfvcClientFactory(restCheckin.workspace.getServer().getUri()).clientForPath(restCheckin.firstServerPath());
      if (client == null) {
         errors.add(new VcsException("REST TFVC source-owned add/edit check-in is unavailable because no REST client is configured for "
            + restCheckin.firstServerPath() + "."));
         return errors;
      }

      validationError = preflightSourceOwnedRestCheckin(restCheckin, client, progressIndicator);
      if (validationError != null) {
         errors.add(validationError);
         return errors;
      }

      RestTfvcCheckinRequest request = buildSourceOwnedRestCheckinRequest(restCheckin, commitMessage, restCheckin.workspace.getServer());
      TFSProgressUtil.setProgressText(progressIndicator, "Checking in source-owned TFVC add/edit files via REST");
      RestTfvcCheckinResult result = new RestTfvcCheckinService(client).checkin(request);
      if (!result.isSuccess()) {
         errors.add(new VcsException(formatRestCheckinFailure(result)));
         return errors;
      }
      validationError = verifyRestChangesetCreated(client, restCheckin, request, result);
      if (validationError != null) {
         errors.add(validationError);
         return errors;
      }

      clearVerifiedLocalVersionsForCommittedAddsAndEdits(restCheckin);
      int verifiedLocalVersions = recordVerifiedLocalVersions(client, restCheckin, result.getChangesetId(), feedback);
      for (SourceOwnedPendingAdd pendingAdd : restCheckin.pendingAdds) {
         RestTfvcPendingAddStore.remove(this.myVcs.getProject(), pendingAdd.workspace, pendingAdd.localPath);
         TfsFileUtil.markFileDirty(this.myVcs.getProject(), pendingAdd.localPath);
      }
      for (SourceOwnedPendingEdit pendingEdit : restCheckin.pendingEdits) {
         forgetSourceOwnedMergedEditBase(pendingEdit);
         TfsFileUtil.markFileDirty(this.myVcs.getProject(), pendingEdit.localPath);
      }
      for (SourceOwnedPendingDelete pendingDelete : restCheckin.pendingDeletes) {
         RestTfvcPendingDeleteStore.remove(this.myVcs.getProject(), pendingDelete.workspace, pendingDelete.localPath);
         TfsFileUtil.markFileDirty(this.myVcs.getProject(), pendingDelete.localPath);
      }
      invalidateUpdateBaselinesForLocalPaths(restCheckin.workspace, sourceOwnedRestCheckinLocalPaths(restCheckin));
      TfsPostUpdateRefresh.refreshCommittedFiles(
         this.myVcs.getProject(),
         sourceOwnedRestCheckinLocalPaths(restCheckin),
         result.getChangesetId());
      int expectedVerifiedLocalVersions = restCheckin.pendingAdds.size() + restCheckin.pendingEdits.size();
      if (verifiedLocalVersions < expectedVerifiedLocalVersions) {
         feedback.add("REST TFVC changeset " + result.getChangesetId()
            + " was created, but local clean-state verification succeeded for only "
            + verifiedLocalVersions + " of " + expectedVerifiedLocalVersions
            + " file(s). If Local Changes still shows a committed file, refresh TFS status and verify the file before retrying.");
      }
      String message = formatRestCheckinSuccess(restCheckin, request, result);
      feedback.add(message);
      logRestCheckinSuccess(restCheckin, request, result);
      if (!request.getWorkItemIds().isEmpty()) {
         TFSProgressUtil.setProgressText(progressIndicator, "Linking Work Items to REST TFVC changeset");
         List<VcsException> linkErrors = linkRestWorkItemsAfterSourceOwnedCheckin(
            restCheckin.workspace.getServer(),
            restCheckin.firstServerPath(),
            request,
            result);
         if (linkErrors.isEmpty()) {
            feedback.add("Linked " + request.getWorkItemIds().size()
               + " work item(s) to changeset " + result.getChangesetId()
               + ". Work Item state updates are not performed by the REST pending-add path.");
         } else {
            for (VcsException linkError : linkErrors) {
               feedback.add(linkError.getMessage());
               LOG.warn(linkError);
            }
         }
      }
      TFSProgressUtil.setProgressText2(progressIndicator, "");
      return errors;
   }

   @Nullable
   private VcsException verifyRestChangesetCreated(TfvcClient client,
                                                   SourceOwnedRestCheckin restCheckin,
                                                   RestTfvcCheckinRequest request,
                                                   RestTfvcCheckinResult result) {
      int changesetId = result.getChangesetId();
      try {
         TfvcChangeset verified = client.getChangeset(
            changesetId,
            Math.max(1, Math.min(100, request.getChanges().size())),
            false,
            true);
         if (verified.getChangesetId() != changesetId) {
            return restCheckinVerificationFailed(restCheckin, changesetId,
               "server returned changeset id " + verified.getChangesetId() + " during read-back");
         }
         return null;
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();
         return restCheckinVerificationFailed(restCheckin, changesetId, "verification was interrupted");
      } catch (TfvcHttpException e) {
         return restCheckinVerificationFailed(restCheckin, changesetId,
            "TFVC REST read-back returned HTTP " + e.getStatusCode() + "." + responseDetails(e.getResponseBody()));
      } catch (IOException e) {
         return restCheckinVerificationFailed(restCheckin, changesetId,
            "TFVC REST read-back I/O failed: " + safeExceptionMessage(e));
      } catch (TfvcException e) {
         return restCheckinVerificationFailed(restCheckin, changesetId,
            "TFVC REST read-back failed: " + safeExceptionMessage(e));
      }
   }

   private static VcsException restCheckinVerificationFailed(SourceOwnedRestCheckin restCheckin,
                                                            int changesetId,
                                                            String reason) {
      return new VcsException("REST TFVC changeset " + changesetId
         + " was returned by create, but the plugin could not verify it in "
         + formatRestCheckinTarget(restCheckin)
         + ": " + SecretRedactor.redact(StringUtil.notNullize(reason))
         + ". Do not retry blindly; search for changeset " + changesetId + " in Azure DevOps/Visual Studio first.");
   }

   private int recordVerifiedLocalVersions(TfvcClient client,
                                           SourceOwnedRestCheckin restCheckin,
                                           int changesetId,
                                           Set<? super String> feedback) {
      int recorded = 0;
      for (SourceOwnedPendingAdd pendingAdd : restCheckin.pendingAdds) {
         if (recordVerifiedLocalVersion(client, pendingAdd.workspace, pendingAdd.localPath,
            pendingAdd.entry.getServerPath(), changesetId)) {
            recorded++;
         }
      }
      for (SourceOwnedPendingEdit pendingEdit : restCheckin.pendingEdits) {
         if (recordVerifiedLocalVersion(client, pendingEdit.workspace, pendingEdit.localPath,
            pendingEdit.serverPath, changesetId)) {
            recorded++;
         }
      }
      if (recorded > 0) {
         feedback.add("Recorded verified local TFVC version " + changesetId
            + " for " + recorded + " REST-committed file(s).");
      }
      return recorded;
   }

   private void clearVerifiedLocalVersionsForCommittedAddsAndEdits(SourceOwnedRestCheckin restCheckin) {
      for (SourceOwnedPendingAdd pendingAdd : restCheckin.pendingAdds) {
         RestTfvcVerifiedLocalVersionStore.remove(this.myVcs.getProject(), pendingAdd.workspace, pendingAdd.localPath);
      }
      for (SourceOwnedPendingEdit pendingEdit : restCheckin.pendingEdits) {
         RestTfvcVerifiedLocalVersionStore.remove(this.myVcs.getProject(), pendingEdit.workspace, pendingEdit.localPath);
      }
      for (SourceOwnedPendingDelete pendingDelete : restCheckin.pendingDeletes) {
         RestTfvcVerifiedLocalVersionStore.remove(this.myVcs.getProject(), pendingDelete.workspace, pendingDelete.localPath);
      }
   }

   private boolean recordVerifiedLocalVersion(TfvcClient client,
                                              WorkspaceInfo workspace,
                                              FilePath localPath,
                                              String serverPath,
                                              int changesetId) {
      try {
         TfvcItem item = client.getItem(serverPath, TfvcVersionDescriptor.changeset(changesetId), false);
         if (item == null
            || item.isFolder()
            || item.getVersion() < 0) {
            logVerifiedLocalVersionSkipped(localPath, serverPath, changesetId, "REST item metadata did not prove the committed file version");
            return false;
         }
         byte[] localContent = Files.readAllBytes(Paths.get(localPath.getPath()));
         byte[] serverContent = client.getItemContent(serverPath, TfvcVersionDescriptor.changeset(changesetId));
         if (!Arrays.equals(localContent, serverContent)) {
            logVerifiedLocalVersionSkipped(localPath, serverPath, changesetId, "local content no longer matches the verified changeset content");
            return false;
         }
         return RestTfvcVerifiedLocalVersionStore.recordVerifiedContent(
            this.myVcs.getProject(),
            workspace,
            localPath,
            serverPath,
            positiveItemIdOrUnknown(item),
            changesetId,
            item.getEncoding() == null ? Integer.MIN_VALUE : item.getEncoding().intValue(),
            localContent,
            item.getHashValue());
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();
         logVerifiedLocalVersionSkipped(localPath, serverPath, changesetId, "verification was interrupted");
         return false;
      } catch (IOException e) {
         logVerifiedLocalVersionSkipped(localPath, serverPath, changesetId, "content verification I/O failed");
         return false;
      } catch (TfvcException e) {
         logVerifiedLocalVersionSkipped(localPath, serverPath, changesetId, "REST content verification failed");
         return false;
      } catch (RuntimeException e) {
         logVerifiedLocalVersionSkipped(localPath, serverPath, changesetId, "local marker persistence failed");
         return false;
      }
   }

   private void clearLegacySourceOwnedLocalState(@NotNull WorkspaceInfo workspace,
                                                 @NotNull Collection<PendingChange> pendingChanges,
                                                 @NotNull Collection<String> commitFailed) {
      for (PendingChange pendingChange : pendingChanges) {
         if (pendingChange == null || pendingChange.getItem() == null || commitFailed.contains(pendingChange.getItem())) {
            continue;
         }
         String local = pendingChange.getLocal();
         if (local == null || local.trim().isEmpty()) {
            continue;
         }
         FilePath localPath = VersionControlPath.getFilePath(local, pendingChange.getType() == ItemType.Folder);
         RestTfvcPendingAddStore.remove(this.myVcs.getProject(), workspace, localPath);
         RestTfvcPendingRemoveStore.remove(this.myVcs.getProject(), workspace, localPath);
         RestTfvcPendingDeleteStore.remove(this.myVcs.getProject(), workspace, localPath);
      }
   }

   private void recordLegacyVerifiedLocalVersions(@NotNull WorkspaceInfo workspace,
                                                  @NotNull Collection<PendingChange> pendingChanges,
                                                  @NotNull Collection<String> commitFailed,
                                                  int changesetId) {
      if (changesetId <= 0) {
         return;
      }
      for (PendingChange pendingChange : pendingChanges) {
         if (pendingChange == null || pendingChange.getItem() == null || commitFailed.contains(pendingChange.getItem())) {
            continue;
         }
         String local = pendingChange.getLocal();
         if (StringUtil.isEmptyOrSpaces(local)) {
            continue;
         }
         FilePath localPath = VersionControlPath.getFilePath(local, pendingChange.getType() == ItemType.Folder);
         RestTfvcVerifiedLocalVersionStore.remove(this.myVcs.getProject(), workspace, localPath);
         if (isLegacyVerifiedMarkerCandidate(pendingChange)) {
            recordLegacyVerifiedLocalVersion(workspace, pendingChange, localPath, changesetId);
         }
      }
   }

   private void recordLegacyVerifiedLocalVersion(@NotNull WorkspaceInfo workspace,
                                                 @NotNull PendingChange pendingChange,
                                                 @NotNull FilePath localPath,
                                                 int changesetId) {
      String serverPath = pendingChange.getItem();
      if (!RestTfvcPendingAddStore.isValidServerPath(serverPath)) {
         return;
      }
      try {
         Item item = workspace.getServer().getVCS().queryItem(
            workspace.getName(),
            workspace.getOwnerName(),
            serverPath,
            new ChangesetVersionSpec(changesetId),
            DeletedState.Any,
            true,
            this.myVcs.getProject(),
            TFSBundle.message("loading.item"));
         if (item == null || item.getType() == ItemType.Folder) {
            return;
         }
         byte[] localContent = Files.readAllBytes(Paths.get(localPath.getPath()));
         byte[] serverContent = downloadLegacyItemContent(workspace, item);
         if (!Arrays.equals(localContent, serverContent)) {
            return;
         }
         RestTfvcVerifiedLocalVersionStore.recordVerifiedContent(
            this.myVcs.getProject(),
            workspace,
            localPath,
            serverPath,
            positiveItemIdOrUnknown(item),
            changesetId,
            item.getEnc(),
            localContent,
            null);
      } catch (IOException e) {
         debugSkippedLegacyMarker(localPath, e);
      } catch (TfsException e) {
         debugSkippedLegacyMarker(localPath, e);
      } catch (RuntimeException e) {
         debugSkippedLegacyMarker(localPath, e);
      }
   }

   private static void debugSkippedLegacyMarker(@NotNull FilePath localPath, @NotNull Throwable error) {
      if (LOG.isDebugEnabled()) {
         LOG.debug("Legacy TFVC verified local-version marker skipped after check-in: " + localPath.getPresentableUrl(), error);
      }
   }

   private byte[] downloadLegacyItemContent(@NotNull WorkspaceInfo workspace, @NotNull Item item) throws TfsException, IOException {
      if (item.getType() == ItemType.Folder || StringUtil.isEmptyOrSpaces(item.getDurl())) {
         return new byte[0];
      }
      ByteArrayOutputStream output = new ByteArrayOutputStream((int)Math.min(Integer.MAX_VALUE, Math.max(0L, item.getLen())));
      workspace.getServer().getVCS().downloadItem(
         this.myVcs.getProject(),
         item.getDurl(),
         output,
         TFSBundle.message("downloading.0", item.getItem()));
      return output.toByteArray();
   }

   private static boolean isLegacyVerifiedMarkerCandidate(@NotNull PendingChange pendingChange) {
      if (pendingChange.getType() != ItemType.File) {
         return false;
      }
      ChangeTypeMask changeType = new ChangeTypeMask(pendingChange.getChg());
      return changeType.containsAny(ChangeType_type0.Edit, ChangeType_type0.Add, ChangeType_type0.Rename)
         && !changeType.contains(ChangeType_type0.Delete);
   }

   private void invalidateUpdateBaselinesForLocalPaths(@NotNull WorkspaceInfo workspace,
                                                       @NotNull Collection<FilePath> localPaths) {
      TFSProjectConfiguration configuration = TFSProjectConfiguration.getInstance(this.myVcs.getProject());
      TFSProjectConfiguration.ConfigurationBean state = configuration == null ? null : configuration.getState();
      if (state == null || localPaths.isEmpty()) {
         return;
      }
      List<RestTfvcUpdateBaselineEntry> entries = RestTfvcUpdateBaselineStore.load(state);
      boolean removed = false;
      for (Iterator<RestTfvcUpdateBaselineEntry> iterator = entries.iterator(); iterator.hasNext();) {
         RestTfvcUpdateBaselineEntry entry = iterator.next();
         if (matchesBaselineWorkspace(entry, workspace) && containsPathUnderBaseline(entry, localPaths)) {
            iterator.remove();
            removed = true;
         }
      }
      if (removed) {
         RestTfvcUpdateBaselineStore.save(state, entries);
      }
   }

   private static boolean containsPathUnderBaseline(@NotNull RestTfvcUpdateBaselineEntry entry,
                                                    @NotNull Collection<FilePath> localPaths) {
      for (FilePath localPath : localPaths) {
         if (localPath != null && isLocalUnderOrEqual(localPath.getPath(), entry.getRootLocalPath())) {
            return true;
         }
      }
      return false;
   }

   private static boolean matchesBaselineWorkspace(@NotNull RestTfvcUpdateBaselineEntry entry,
                                                   @NotNull WorkspaceInfo workspace) {
      return workspace.getServer() != null
         && equalsIgnoreCase(entry.getServerUri(), workspace.getServer().getUri().toString())
         && equalsIgnoreCase(entry.getWorkspaceName(), workspace.getName())
         && equalsIgnoreCase(entry.getWorkspaceOwner(), workspace.getOwnerName());
   }

   private static boolean isLocalUnderOrEqual(String localPath, String rootLocalPath) {
      if (StringUtil.isEmptyOrSpaces(localPath) || StringUtil.isEmptyOrSpaces(rootLocalPath)) {
         return false;
      }
      String local = normalizeLocalPath(localPath);
      String root = normalizeLocalPath(rootLocalPath);
      return local.equals(root) || local.startsWith(root.endsWith("/") ? root : root + "/");
   }

   private static String normalizeLocalPath(String path) {
      return FileUtil.toSystemIndependentName(path).toLowerCase(Locale.ROOT);
   }

   private static boolean equalsIgnoreCase(String left, String right) {
      return left == null ? right == null : right != null && left.equalsIgnoreCase(right);
   }

   private static int positiveItemIdOrUnknown(@NotNull TfvcItem item) {
      Integer itemId = item.getItemId();
      return itemId != null && itemId.intValue() > RestTfvcVerifiedLocalVersionStore.UNKNOWN_ITEM_ID
         ? itemId.intValue()
         : RestTfvcVerifiedLocalVersionStore.UNKNOWN_ITEM_ID;
   }

   private static int positiveItemIdOrUnknown(@NotNull Item item) {
      return item.getItemid() > RestTfvcVerifiedLocalVersionStore.UNKNOWN_ITEM_ID
         ? item.getItemid()
         : RestTfvcVerifiedLocalVersionStore.UNKNOWN_ITEM_ID;
   }

   private static List<FilePath> sourceOwnedRestCheckinLocalPaths(SourceOwnedRestCheckin restCheckin) {
      List<FilePath> result = new ArrayList<FilePath>();
      for (SourceOwnedPendingAdd pendingAdd : restCheckin.pendingAdds) {
         result.add(pendingAdd.localPath);
      }
      for (SourceOwnedPendingEdit pendingEdit : restCheckin.pendingEdits) {
         result.add(pendingEdit.localPath);
      }
      for (SourceOwnedPendingDelete pendingDelete : restCheckin.pendingDeletes) {
         result.add(pendingDelete.localPath);
      }
      return result;
   }

   private static void logVerifiedLocalVersionSkipped(FilePath localPath,
                                                      String serverPath,
                                                      int changesetId,
                                                      String reason) {
      String safeReason = SecretRedactor.redact(StringUtil.notNullize(reason));
      String localMarker = localPath == null ? "<unknown>" : Integer.toHexString(localPath.getPath().hashCode());
      String serverMarker = serverPath == null ? "<unknown>" : Integer.toHexString(serverPath.hashCode());
      TfvcHistoryDiagnostics.info(LOG, "REST TFVC verified local-version marker skipped: changeset=" + changesetId
         + " localPathHash=" + localMarker
         + " serverPathHash=" + serverMarker
         + " reason=" + safeReason);
   }

   private SourceOwnedRestCheckin buildSourceOwnedRestCheckin(List<FilePath> files,
                                                              final Map<String, Integer> selectedEditBaseVersions) throws TfsException {
      final List<SourceOwnedRestCheckin> checkins = new ArrayList<SourceOwnedRestCheckin>();
      final List<FilePath> orphanPaths = WorkstationHelper.processByWorkspacesWithExplicitMappings(files, false, this.myVcs.getProject(), new WorkstationHelper.VoidProcessDelegate() {
         public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) throws TfsException {
            SourceOwnedRestCheckin checkin = new SourceOwnedRestCheckin(workspace);
            List<ItemPath> pathsNeedingPendingChanges = new ArrayList<ItemPath>();
            for (ItemPath path : paths) {
               RestTfvcPendingAddEntry pendingAdd = RestTfvcPendingAddStore.find(
                  TFSCheckinEnvironment.this.myVcs.getProject(),
                  workspace,
                  path.getLocalPath());
               if (pendingAdd != null) {
                  checkin.pendingAdds.add(new SourceOwnedPendingAdd(workspace, path.getLocalPath(), pendingAdd));
                  continue;
               }
               RestTfvcPendingDeleteEntry pendingDelete = RestTfvcPendingDeleteStore.find(
                  TFSCheckinEnvironment.this.myVcs.getProject(),
                  workspace,
                  path.getLocalPath());
               if (pendingDelete != null) {
                  checkin.pendingDeletes.add(new SourceOwnedPendingDelete(workspace, path.getLocalPath(), pendingDelete));
                  continue;
               }
               pathsNeedingPendingChanges.add(path);
            }
            Collection<PendingChange> pendingChanges = pathsNeedingPendingChanges.isEmpty()
               ? Collections.<PendingChange>emptyList()
               : workspace.getServer().getVCS().queryPendingSetsByLocalPaths(
                  workspace.getName(),
                  workspace.getOwnerName(),
                  pathsNeedingPendingChanges,
                  RecursionType.None,
                  TFSCheckinEnvironment.this.myVcs.getProject(),
                  TFSBundle.message("loading.pending.changes"));
            Map<String, PendingChange> pendingChangeIndex = indexPendingChanges(pendingChanges);
            for (ItemPath path : pathsNeedingPendingChanges) {
               if (RestTfvcPendingRemoveStore.find(TFSCheckinEnvironment.this.myVcs.getProject(), workspace, path.getLocalPath()) != null) {
                  checkin.unsupportedSelectedFiles.add(path.getLocalPath().getPresentableUrl());
                  continue;
               }
               PendingChange pendingChange = findPendingChange(pendingChangeIndex, path);
               if (pendingChange == null) {
                  SourceOwnedPendingEdit selectedEdit = sourceOwnedPendingEdit(
                     workspace,
                     path,
                     selectedEditBaseVersions.get(localPathKey(path.getLocalPath())));
                  if (selectedEdit != null) {
                     checkin.pendingEdits.add(selectedEdit);
                  } else {
                     checkin.unsupportedSelectedFiles.add(path.getLocalPath().getPresentableUrl());
                  }
                  continue;
               }
               SourceOwnedPendingEdit edit = sourceOwnedPendingEdit(workspace, path, pendingChange);
               if (edit != null) {
                  checkin.pendingEdits.add(edit);
               } else {
                  checkin.unsupportedSelectedFiles.add(path.getLocalPath().getPresentableUrl());
               }
            }
            checkins.add(checkin);
         }
      });

      if (!orphanPaths.isEmpty()) {
         SourceOwnedRestCheckin orphanCheckin = new SourceOwnedRestCheckin(null);
         for (FilePath orphanPath : orphanPaths) {
            orphanCheckin.unsupportedSelectedFiles.add(orphanPath.getPresentableUrl());
         }
         checkins.add(orphanCheckin);
      }
      if (checkins.size() == 1) {
         return checkins.get(0);
      }
      SourceOwnedRestCheckin merged = new SourceOwnedRestCheckin(null);
      if (checkins.isEmpty()) {
         merged.unsupportedSelectedFiles.add("No mapped TFVC files were selected.");
      } else {
         merged.multipleWorkspaces = true;
      }
      return merged;
   }

   @Nullable
   private static PendingChange findPendingChange(Map<String, PendingChange> pendingChanges, ItemPath path) {
      PendingChange serverMatch = pendingChanges.get(pendingServerKey(path.getServerPath()));
      if (serverMatch != null) {
         return serverMatch;
      }
      return pendingChanges.get(pendingLocalKey(path.getLocalPath().getPath()));
   }

   private static Map<String, PendingChange> indexPendingChanges(Collection<PendingChange> pendingChanges) {
      Map<String, PendingChange> result = new LinkedHashMap<String, PendingChange>();
      for (PendingChange pendingChange : pendingChanges) {
         String serverPath = pendingChange.getItem();
         if (!StringUtil.isEmptyOrSpaces(serverPath)) {
            result.put(pendingServerKey(serverPath), pendingChange);
         }
         String local = pendingChange.getLocal();
         if (!StringUtil.isEmptyOrSpaces(local)) {
            result.put(pendingLocalKey(VersionControlPath.localPathFromTfsRepresentation(local)), pendingChange);
         }
      }
      return result;
   }

   private static String pendingServerKey(String serverPath) {
      return "S:" + pendingPathKey(serverPath);
   }

   private static String pendingLocalKey(String localPath) {
      return "L:" + pendingPathKey(localPath);
   }

   private static String pendingPathKey(String path) {
      return StringUtil.notNullize(path).replace('\\', '/').toLowerCase(Locale.ROOT);
   }

   @Nullable
   private static SourceOwnedPendingEdit sourceOwnedPendingEdit(WorkspaceInfo workspace, ItemPath path, PendingChange pendingChange) {
      if (pendingChange.getType() != ItemType.File) {
         return null;
      }
      ChangeTypeMask changeType = new ChangeTypeMask(pendingChange.getChg());
      if (!changeType.contains(ChangeType_type0.Edit)
         || changeType.containsAny(
            ChangeType_type0.Add,
            ChangeType_type0.Delete,
            ChangeType_type0.Rename,
            ChangeType_type0.SourceRename,
            ChangeType_type0.Branch,
            ChangeType_type0.Merge,
            ChangeType_type0.Rollback,
            ChangeType_type0.Undelete,
            ChangeType_type0.Property,
            ChangeType_type0.Encoding)) {
         return null;
      }
      String serverPath = pendingChange.getItem();
      if (!RestTfvcPendingAddStore.isValidServerPath(serverPath)) {
         serverPath = path.getServerPath();
      }
      if (!RestTfvcPendingAddStore.isValidServerPath(serverPath) || pendingChange.getVer() <= 0) {
         return null;
      }
      int baseVersion = sourceOwnedPendingEditBaseVersion(workspace, path.getLocalPath(), serverPath, pendingChange.getVer());
      return new SourceOwnedPendingEdit(workspace, path.getLocalPath(), serverPath, baseVersion);
   }

   @Nullable
   private static SourceOwnedPendingEdit sourceOwnedPendingEdit(WorkspaceInfo workspace, ItemPath path, Integer selectedBaseVersion) {
      if (selectedBaseVersion == null || selectedBaseVersion.intValue() <= 0) {
         return null;
      }
      if (path.getLocalPath().isDirectory()) {
         return null;
      }
      String serverPath = path.getServerPath();
      if (!RestTfvcPendingAddStore.isValidServerPath(serverPath)) {
         return null;
      }
      int baseVersion = sourceOwnedPendingEditBaseVersion(workspace, path.getLocalPath(), serverPath, selectedBaseVersion.intValue());
      return new SourceOwnedPendingEdit(workspace, path.getLocalPath(), serverPath, baseVersion);
   }

   private static Map<String, Integer> selectedEditBaseVersions(Collection<? extends Change> changes) {
      Map<String, Integer> result = new HashMap<String, Integer>();
      for (Change change : changes) {
         ContentRevision beforeRevision = change.getBeforeRevision();
         ContentRevision afterRevision = change.getAfterRevision();
         if (beforeRevision == null || afterRevision == null) {
            continue;
         }
         FilePath beforeFile = beforeRevision.getFile();
         FilePath afterFile = afterRevision.getFile();
         if (beforeFile == null || afterFile == null) {
            continue;
         }
         if (!StringUtil.equalsIgnoreCase(beforeFile.getPath(), afterFile.getPath())) {
            continue;
         }
         int baseVersion = tfsRevisionValue(beforeRevision.getRevisionNumber());
         if (baseVersion > 0) {
            result.put(localPathKey(afterFile), Integer.valueOf(baseVersion));
         }
      }
      return result;
   }

   private static int tfsRevisionValue(VcsRevisionNumber revisionNumber) {
      if (revisionNumber instanceof TfsRevisionNumber) {
         return ((TfsRevisionNumber)revisionNumber).getValue();
      }
      if (revisionNumber == null) {
         return Integer.MIN_VALUE;
      }
      String value = revisionNumber.asString();
      if (StringUtil.isEmptyOrSpaces(value)) {
         return Integer.MIN_VALUE;
      }
      int separator = value.indexOf(':');
      if (separator >= 0) {
         value = value.substring(0, separator);
      }
      try {
         return Integer.parseInt(value);
      } catch (NumberFormatException e) {
         return Integer.MIN_VALUE;
      }
   }

   private static boolean hasSelectedEditCandidate(List<FilePath> files, Map<String, Integer> selectedEditBaseVersions) {
      if (selectedEditBaseVersions.isEmpty()) {
         return false;
      }
      for (FilePath file : files) {
         Integer baseVersion = selectedEditBaseVersions.get(localPathKey(file));
         if (baseVersion != null && baseVersion.intValue() > 0) {
            return true;
         }
      }
      return false;
   }

   private static String localPathKey(FilePath path) {
      return StringUtil.toLowerCase(path.getPath());
   }

   private static int sourceOwnedPendingEditBaseVersion(WorkspaceInfo workspace,
                                                        FilePath localPath,
                                                        String serverPath,
                                                        int pendingBaseVersion) {
      Integer mergedBaseVersion = SOURCE_OWNED_MERGED_EDIT_BASES.get(sourceOwnedMergedEditBaseKey(workspace, localPath, serverPath));
      return mergedBaseVersion != null && mergedBaseVersion.intValue() > pendingBaseVersion
         ? mergedBaseVersion.intValue()
         : pendingBaseVersion;
   }

   private static void rememberSourceOwnedMergedEditBase(SourceOwnedPendingEdit pendingEdit, int mergedBaseVersion) {
      SOURCE_OWNED_MERGED_EDIT_BASES.put(
         sourceOwnedMergedEditBaseKey(pendingEdit.workspace, pendingEdit.localPath, pendingEdit.serverPath),
         Integer.valueOf(mergedBaseVersion));
   }

   private static void forgetSourceOwnedMergedEditBase(SourceOwnedPendingEdit pendingEdit) {
      SOURCE_OWNED_MERGED_EDIT_BASES.remove(
         sourceOwnedMergedEditBaseKey(pendingEdit.workspace, pendingEdit.localPath, pendingEdit.serverPath));
   }

   private static String sourceOwnedMergedEditBaseKey(WorkspaceInfo workspace, FilePath localPath, String serverPath) {
      ServerInfo server = workspace.getServer();
      return server.getUri()
         + "|"
         + StringUtil.notNullize(workspace.getName())
         + "|"
         + StringUtil.notNullize(workspace.getOwnerName())
         + "|"
         + StringUtil.toLowerCase(localPath.getPath())
         + "|"
         + StringUtil.toLowerCase(serverPath);
   }

   private VcsException validateSourceOwnedRestCheckin(SourceOwnedRestCheckin checkin, List<SourceOwnedPendingAdd> originallyDetectedAdds) {
      if (checkin.workspace == null) {
         return new VcsException(checkin.multipleWorkspaces
            ? "REST TFVC source-owned add/edit/delete check-in supports one workspace at a time."
            : "REST TFVC source-owned add/edit/delete check-in requires all selected files to be mapped in a TFVC workspace.");
      }
      if (!checkin.unsupportedSelectedFiles.isEmpty()) {
         return new VcsException("REST TFVC source-owned add/edit/delete check-in supports only source-owned pending-add, source-owned pending-delete, and existing edited files. "
            + "Unsupported selected file: " + checkin.unsupportedSelectedFiles.get(0));
      }
      if (checkin.pendingAdds.isEmpty() && checkin.pendingEdits.isEmpty() && checkin.pendingDeletes.isEmpty()) {
         return new VcsException("REST TFVC source-owned add/edit/delete check-in requires at least one file change.");
      }
      String firstServerPath = checkin.firstServerPath();
      String firstProject = VersionControlPath.getPathToProject(firstServerPath);
      for (SourceOwnedPendingAdd pendingAdd : checkin.pendingAdds) {
         if (!sameWorkspace(checkin.workspace, pendingAdd)) {
            return new VcsException("REST TFVC source-owned add/edit/delete check-in supports one workspace at a time.");
         }
         if (pendingAdd.entry.isDirectory() || pendingAdd.localPath.isDirectory()) {
            return new VcsException("REST TFVC source-owned add/edit/delete check-in supports files only; directory add is not implemented yet.");
         }
         if (!RestTfvcPendingAddStore.isValidServerPath(pendingAdd.entry.getServerPath())) {
            return new VcsException("REST TFVC source-owned add/edit/delete check-in requires a known TFVC server path for every added file.");
         }
         String project = VersionControlPath.getPathToProject(pendingAdd.entry.getServerPath());
         if (firstProject == null || project == null || !firstProject.equalsIgnoreCase(project)) {
            return new VcsException("REST TFVC source-owned add/edit/delete check-in supports one TFVC team project at a time.");
         }
      }
      for (SourceOwnedPendingEdit pendingEdit : checkin.pendingEdits) {
         if (!sameWorkspace(checkin.workspace, pendingEdit)) {
            return new VcsException("REST TFVC source-owned add/edit/delete check-in supports one workspace at a time.");
         }
         if (pendingEdit.localPath.isDirectory()) {
            return new VcsException("REST TFVC source-owned add/edit/delete check-in supports files only; directory edits are not implemented yet.");
         }
         String project = VersionControlPath.getPathToProject(pendingEdit.serverPath);
         if (firstProject == null || project == null || !firstProject.equalsIgnoreCase(project)) {
            return new VcsException("REST TFVC source-owned add/edit/delete check-in supports one TFVC team project at a time.");
         }
         if (pendingEdit.baseVersion <= 0) {
            return new VcsException("REST TFVC source-owned add/edit/delete check-in requires a positive base version for every edited file.");
         }
      }
      for (SourceOwnedPendingDelete pendingDelete : checkin.pendingDeletes) {
         if (!sameWorkspace(checkin.workspace, pendingDelete)) {
            return new VcsException("REST TFVC source-owned add/edit/delete check-in supports one workspace at a time.");
         }
         if (pendingDelete.entry.isDirectory() || pendingDelete.localPath.isDirectory()) {
            return new VcsException("REST TFVC source-owned add/edit/delete check-in supports files only; directory delete is not implemented yet.");
         }
         if (!RestTfvcPendingDeleteStore.isValidServerPath(pendingDelete.entry.getServerPath())) {
            return new VcsException("REST TFVC source-owned add/edit/delete check-in requires a known TFVC server path for every deleted file.");
         }
         String project = VersionControlPath.getPathToProject(pendingDelete.entry.getServerPath());
         if (firstProject == null || project == null || !firstProject.equalsIgnoreCase(project)) {
            return new VcsException("REST TFVC source-owned add/edit/delete check-in supports one TFVC team project at a time.");
         }
         if (pendingDelete.entry.getBaseVersion() <= 0) {
            return new VcsException("REST TFVC source-owned add/edit/delete check-in requires a positive base version for every deleted file.");
         }
      }
      return null;
   }

   private VcsException preflightSourceOwnedRestCheckin(SourceOwnedRestCheckin checkin,
                                                        TfvcClient client,
                                                        ProgressIndicator progressIndicator) {
      TFSProgressUtil.setProgressText(progressIndicator, "Preflighting source-owned TFVC add/edit/delete check-in via REST");
      int recoveredOutdatedEdits = 0;
      Map<String, LatestItemResult> latestItems = loadLatestItems(client, sourceOwnedServerPaths(checkin));
      for (SourceOwnedPendingAdd pendingAdd : checkin.pendingAdds) {
         LatestItemResult latest = latestItems.get(pendingPathKey(pendingAdd.entry.getServerPath()));
         if (latest.error != null) {
            return latest.error;
         }
         if (latest.item != null) {
            return new VcsException("REST TFVC source-owned add/edit check-in refused because added path already exists on the server: "
               + pendingAdd.entry.getServerPath() + ".");
         }
      }
      for (SourceOwnedPendingEdit pendingEdit : checkin.pendingEdits) {
         LatestItemResult latest = latestItems.get(pendingPathKey(pendingEdit.serverPath));
         if (latest.error != null) {
            return latest.error;
         }
         if (latest.item == null) {
            return new VcsException("REST TFVC source-owned add/edit check-in refused because edited path does not exist on the server: "
               + pendingEdit.serverPath + ".");
         }
         if (latest.item.isFolder()) {
            return new VcsException("REST TFVC source-owned add/edit check-in refused because edited path is a folder on the server: "
               + pendingEdit.serverPath + ".");
         }
         pendingEdit.serverEncoding = TfvcEncoding.positiveOrUnknown(latest.item.getEncoding());
         if (latest.item.getVersion() != pendingEdit.baseVersion) {
            VcsException recoveryError = recoverOutdatedEdit(client, pendingEdit, latest.item, progressIndicator);
            if (recoveryError != null) {
               return recoveryError;
            }
            recoveredOutdatedEdits++;
         }
      }
      for (SourceOwnedPendingDelete pendingDelete : checkin.pendingDeletes) {
         LatestItemResult latest = latestItems.get(pendingPathKey(pendingDelete.entry.getServerPath()));
         if (latest.error != null) {
            return latest.error;
         }
         if (latest.item == null) {
            return new VcsException("REST TFVC source-owned add/edit/delete check-in refused because deleted path does not exist on the server: "
               + pendingDelete.entry.getServerPath() + ".");
         }
         if (latest.item.isFolder()) {
            return new VcsException("REST TFVC source-owned add/edit/delete check-in refused because deleted path is a folder on the server: "
               + pendingDelete.entry.getServerPath() + ".");
         }
         if (latest.item.getVersion() != pendingDelete.entry.getBaseVersion()) {
            return new VcsException("REST TFVC source-owned add/edit/delete check-in refused because deleted path has a newer server version. "
               + "Update the file from TFS and delete it again before checking in: " + pendingDelete.entry.getServerPath() + ".");
         }
      }
      if (recoveredOutdatedEdits > 0) {
         return new VcsException(OUTDATED_SERVER_CONTENT_MERGED_MESSAGE);
      }
      return null;
   }

   private static Collection<String> sourceOwnedServerPaths(SourceOwnedRestCheckin checkin) {
      Set<String> paths = new LinkedHashSet<String>();
      for (SourceOwnedPendingAdd pendingAdd : checkin.pendingAdds) {
         paths.add(pendingAdd.entry.getServerPath());
      }
      for (SourceOwnedPendingEdit pendingEdit : checkin.pendingEdits) {
         paths.add(pendingEdit.serverPath);
      }
      for (SourceOwnedPendingDelete pendingDelete : checkin.pendingDeletes) {
         paths.add(pendingDelete.entry.getServerPath());
      }
      return paths;
   }

   @Nullable
   private VcsException recoverOutdatedEdit(TfvcClient client,
                                            SourceOwnedPendingEdit pendingEdit,
                                            TfvcItem latestItem,
                                            ProgressIndicator progressIndicator) {
      TFSProgressUtil.setProgressText(progressIndicator, "Merging latest TFVC content for " + pendingEdit.serverPath);
      byte[] baseContent;
      byte[] latestContent;
      byte[] localContent;
      try {
         baseContent = loadSourceOwnedEditContent(client, pendingEdit.serverPath, pendingEdit.baseVersion, "base");
         latestContent = loadSourceOwnedEditContent(client, pendingEdit.serverPath, latestItem.getVersion(), "latest");
         localContent = Files.readAllBytes(Paths.get(pendingEdit.localPath.getPath()));
      } catch (VcsException e) {
         return e;
      } catch (IOException e) {
         return new VcsException("REST TFVC source-owned add/edit check-in could not read local file for stale merge: "
            + pendingEdit.localPath.getPresentableUrl() + ": " + StringUtil.notNullize(e.getMessage(), e.getClass().getSimpleName()));
      }

      if (Arrays.equals(localContent, latestContent) || Arrays.equals(baseContent, latestContent)) {
         rememberRecoveredSourceOwnedEditBase(pendingEdit, latestItem, latestContent);
         return null;
      }

      if (Arrays.equals(localContent, baseContent)) {
         VcsException writeError = writeRecoveredLocalContent(pendingEdit, latestContent);
         if (writeError != null) {
            return writeError;
         }
         rememberRecoveredSourceOwnedEditBase(pendingEdit, latestItem, latestContent);
         return null;
      }

      if (ByteLineThreeWayMerge.canAutoMerge(baseContent, localContent, latestContent)) {
         ByteLineThreeWayMerge.Result autoMerge = ByteLineThreeWayMerge.merge(baseContent, localContent, latestContent);
         if (!autoMerge.hasConflict()) {
            VcsException writeError = writeRecoveredLocalContent(pendingEdit, autoMerge.getContent());
            if (writeError != null) {
               return writeError;
            }
            rememberRecoveredSourceOwnedEditBase(pendingEdit, latestItem, latestContent);
            return null;
         }
      }

      VcsException mergeError = showOutdatedEditMergeDialog(pendingEdit, baseContent, localContent, latestContent, latestItem.getVersion());
      if (mergeError != null) {
         VcsException restoreError = writeRecoveredLocalContent(pendingEdit, localContent);
         if (restoreError != null) {
            return new VcsException("REST TFVC source-owned add/edit stale merge failed, and restoring the original local content failed: "
               + restoreError.getMessage(), mergeError);
         }
         return mergeError;
      }
      rememberRecoveredSourceOwnedEditBase(pendingEdit, latestItem, latestContent);
      return null;
   }

   private void rememberRecoveredSourceOwnedEditBase(SourceOwnedPendingEdit pendingEdit,
                                                     TfvcItem latestItem,
                                                     byte[] latestContent) {
      rememberSourceOwnedMergedEditBase(pendingEdit, latestItem.getVersion());
      recordSourceOwnedMergedEditBaseContent(pendingEdit, latestItem, latestContent);
      TfsFileUtil.refreshAndFindFile(this.myVcs.getProject(), pendingEdit.localPath);
      TfsFileUtil.markFileDirty(this.myVcs.getProject(), pendingEdit.localPath);
   }

   private void recordSourceOwnedMergedEditBaseContent(SourceOwnedPendingEdit pendingEdit,
                                                       TfvcItem latestItem,
                                                       byte[] latestContent) {
      if (latestItem == null || latestContent == null || latestItem.getVersion() <= 0) {
         return;
      }
      RestTfvcVerifiedLocalVersionStore.recordVerifiedBaseContent(
         this.myVcs.getProject(),
         pendingEdit.workspace,
         pendingEdit.localPath,
         pendingEdit.serverPath,
         latestItem.getItemId() == null
            ? RestTfvcVerifiedLocalVersionStore.UNKNOWN_ITEM_ID
            : latestItem.getItemId().intValue(),
         latestItem.getVersion(),
         latestItem.getEncoding() == null ? Integer.MIN_VALUE : latestItem.getEncoding().intValue(),
         latestContent,
         latestItem.getHashValue());
   }

   private byte[] loadSourceOwnedEditContent(TfvcClient client,
                                             String serverPath,
                                             int version,
                                             String versionName) throws VcsException {
      try {
         byte[] content = client.getItemContent(serverPath, TfvcVersionDescriptor.changeset(version));
         return content;
      } catch (TfvcHttpException e) {
         throw new VcsException("REST TFVC source-owned add/edit stale merge failed with HTTP "
            + e.getStatusCode() + " while downloading " + versionName + " version " + version
            + " for " + serverPath + "." + responseDetails(e.getResponseBody()));
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();
         throw new VcsException("REST TFVC source-owned add/edit stale merge was interrupted while downloading "
            + versionName + " version " + version + " for " + serverPath + ".");
      } catch (IOException e) {
         throw new VcsException("REST TFVC source-owned add/edit stale merge could not download "
            + versionName + " version " + version + " for " + serverPath + ": "
            + StringUtil.notNullize(e.getMessage(), e.getClass().getSimpleName()));
      } catch (TfvcException e) {
         throw new VcsException("REST TFVC source-owned add/edit stale merge failed while downloading "
            + versionName + " version " + version + " for " + serverPath + ": "
            + StringUtil.notNullize(e.getMessage(), e.getClass().getSimpleName()));
      }
   }

   @Nullable
   private VcsException writeRecoveredLocalContent(SourceOwnedPendingEdit pendingEdit, byte[] content) {
      Path localPath = Paths.get(pendingEdit.localPath.getPath());
      try {
         if (!Files.isRegularFile(localPath)) {
            return new VcsException("REST TFVC source-owned add/edit stale merge refused because local file is missing or not regular: "
               + pendingEdit.localPath.getPresentableUrl() + ".");
         }
         File localFile = localPath.toFile();
         if (!localFile.canWrite()) {
            localFile.setWritable(true);
         }
         Path parent = localPath.getParent();
         Path tmp = Files.createTempFile(parent == null ? Paths.get(".") : parent, ".tfs-stale-merge-", ".tmp");
         try {
            Files.write(tmp, content);
            try {
               Files.move(tmp, localPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
               Files.move(tmp, localPath, StandardCopyOption.REPLACE_EXISTING);
            }
         } finally {
            Files.deleteIfExists(tmp);
         }
         TfsFileUtil.refreshAndFindFile(this.myVcs.getProject(), pendingEdit.localPath);
         TfsFileUtil.markFileDirty(this.myVcs.getProject(), pendingEdit.localPath);
         return null;
      } catch (IOException e) {
         return new VcsException("REST TFVC source-owned add/edit stale merge could not update local file "
            + pendingEdit.localPath.getPresentableUrl() + ": "
            + StringUtil.notNullize(e.getMessage(), e.getClass().getSimpleName()));
      }
   }

   @Nullable
   private VcsException showOutdatedEditMergeDialog(SourceOwnedPendingEdit pendingEdit,
                                                    byte[] baseContent,
                                                    byte[] localContent,
                                                    byte[] latestContent,
                                                    int latestVersion) {
      TfsFileUtil.refreshAndFindFile(this.myVcs.getProject(), pendingEdit.localPath);
      VirtualFile localFile = pendingEdit.localPath.getVirtualFile();
      if (localFile == null || !localFile.isValid() || localFile.isDirectory()) {
         return new VcsException("REST TFVC source-owned add/edit stale merge could not open local file for merge: "
            + pendingEdit.localPath.getPresentableUrl() + ".");
      }
      try {
         TfsFileUtil.setReadOnly(localFile, false);
      } catch (IOException e) {
         return new VcsException("REST TFVC source-owned add/edit stale merge could not make local file writable: "
            + pendingEdit.localPath.getPresentableUrl() + ": "
            + StringUtil.notNullize(e.getMessage(), e.getClass().getSimpleName()));
      }
      if (!localFile.isWritable()) {
         return new VcsException("REST TFVC source-owned add/edit stale merge refused because local file is read-only: "
            + pendingEdit.localPath.getPresentableUrl() + ".");
      }

      final VirtualFile mergeFile = localFile;
      final ContentTriplet triplet = new ContentTriplet();
      triplet.baseContent = baseContent;
      triplet.localContent = localContent;
      triplet.serverContent = latestContent;
      final boolean[] merged = new boolean[]{false};
      final VcsException[] mergeError = new VcsException[]{null};
      Runnable mergeRunnable = new Runnable() {
         public void run() {
            try {
               merged[0] = new DialogContentMerger().mergeContent(
                  null,
                  triplet,
                  TFSCheckinEnvironment.this.myVcs.getProject(),
                  mergeFile,
                  pendingEdit.localPath.getPath(),
                  new TfsRevisionNumber(latestVersion));
            } catch (VcsException e) {
               mergeError[0] = e;
            } catch (RuntimeException e) {
               mergeError[0] = new VcsException("REST TFVC source-owned add/edit stale merge failed for "
                  + pendingEdit.localPath.getPresentableUrl() + ": "
                  + StringUtil.notNullize(e.getMessage(), e.getClass().getSimpleName()));
            }
         }
      };
      try {
         if (ApplicationManager.getApplication().isDispatchThread()) {
            mergeRunnable.run();
         } else {
            ApplicationManager.getApplication().invokeAndWait(mergeRunnable);
         }
      } catch (RuntimeException e) {
         return new VcsException("REST TFVC source-owned add/edit stale merge UI failed for "
            + pendingEdit.localPath.getPresentableUrl() + ": "
            + StringUtil.notNullize(e.getMessage(), e.getClass().getSimpleName()));
      }
      if (mergeError[0] != null) {
         return mergeError[0];
      }
      if (!merged[0]) {
         return new VcsException("REST TFVC source-owned add/edit check-in was stopped because stale merge was cancelled for "
            + pendingEdit.serverPath + ".");
      }
      TfsFileUtil.refreshAndFindFile(this.myVcs.getProject(), pendingEdit.localPath);
      TfsFileUtil.markFileDirty(this.myVcs.getProject(), pendingEdit.localPath);
      return null;
   }

   private LatestItemResult loadLatestItem(TfvcClient client, String serverPath) {
      try {
         return LatestItemResult.item(client.getItem(serverPath, TfvcVersionDescriptor.latest(), false));
      } catch (TfvcHttpException e) {
         if (e.getStatusCode() == 404) {
            return LatestItemResult.item(null);
         }
         return LatestItemResult.error(new VcsException("REST TFVC source-owned add/edit preflight failed with HTTP "
            + e.getStatusCode() + " for " + serverPath + "." + responseDetails(e.getResponseBody())));
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();
         return LatestItemResult.error(new VcsException("REST TFVC source-owned add/edit preflight was interrupted for " + serverPath + "."));
      } catch (IOException e) {
         return LatestItemResult.error(new VcsException("REST TFVC source-owned add/edit preflight could not query " + serverPath + ": "
            + StringUtil.notNullize(e.getMessage(), e.getClass().getSimpleName())));
      } catch (TfvcException e) {
         return LatestItemResult.error(new VcsException("REST TFVC source-owned add/edit preflight failed for " + serverPath + ": "
            + StringUtil.notNullize(e.getMessage(), e.getClass().getSimpleName())));
      }
   }

   private Map<String, LatestItemResult> loadLatestItems(TfvcClient client, Collection<String> serverPaths) {
      Map<String, LatestItemResult> result = new LinkedHashMap<String, LatestItemResult>();
      List<String> uniquePaths = new ArrayList<String>();
      for (String serverPath : serverPaths) {
         String key = pendingPathKey(serverPath);
         if (result.containsKey(key)) {
            continue;
         }
         result.put(key, LatestItemResult.item(null));
         uniquePaths.add(serverPath);
      }
      if (uniquePaths.isEmpty()) {
         return result;
      }
      try {
         List<TfvcItem> items = client.getItemsBatch(uniquePaths, TfvcVersionDescriptor.latest());
         for (TfvcItem item : items) {
            if (item != null && !StringUtil.isEmptyOrSpaces(item.getPath())) {
               result.put(pendingPathKey(item.getPath()), LatestItemResult.item(item));
            }
         }
         return result;
      } catch (TfvcUnsupportedOperationException e) {
         for (String serverPath : uniquePaths) {
            result.put(pendingPathKey(serverPath), loadLatestItem(client, serverPath));
         }
         return result;
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();
         return latestItemsBatchError(uniquePaths, "REST TFVC source-owned add/edit preflight was interrupted.");
      } catch (IOException e) {
         return latestItemsBatchError(uniquePaths, "REST TFVC source-owned add/edit preflight batch query failed: "
            + StringUtil.notNullize(e.getMessage(), e.getClass().getSimpleName()));
      } catch (TfvcException e) {
         return latestItemsBatchError(uniquePaths, "REST TFVC source-owned add/edit preflight batch query failed: "
            + StringUtil.notNullize(e.getMessage(), e.getClass().getSimpleName()));
      }
   }

   private static Map<String, LatestItemResult> latestItemsBatchError(Collection<String> serverPaths, String message) {
      Map<String, LatestItemResult> result = new LinkedHashMap<String, LatestItemResult>();
      VcsException error = new VcsException(message);
      for (String serverPath : serverPaths) {
         result.put(pendingPathKey(serverPath), LatestItemResult.error(error));
      }
      return result;
   }

   private VcsException validateSourceOwnedPendingAddCheckinState(ServerInfo server) {
      CheckinParameters parameters = this.myVcs.getCheckinData().parameters;
      if (parameters == null) {
         return new VcsException("REST TFVC pending-add check-in refused because check-in validation state is unavailable.");
      }
      if (!parameters.getServers().contains(server)) {
         return new VcsException("REST TFVC pending-add check-in refused because check-in validation state does not include the target server.");
      }
      if (parameters.getPoliciesLoadError() != null) {
         return new VcsException("REST TFVC pending-add check-in refused because policy definitions could not be loaded.");
      }
      if (parameters.evaluationEnabled() && !parameters.policiesEvaluated()) {
         return new VcsException("REST TFVC pending-add check-in refused because configured policies were not evaluated.");
      }
      if (!parameters.getAllFailures().isEmpty()) {
         return new VcsException("REST TFVC pending-add check-in refused because policy failures are present.");
      }
      for (CheckinParameters.CheckinNote note : parameters.getCheckinNotes(server)) {
         if (note.required || !StringUtil.isEmptyOrSpaces(note.value)) {
            return new VcsException("REST TFVC pending-add check-in does not support check-in notes yet.");
         }
      }
      WorkItemsCheckinParameters workItems = parameters.getWorkItems(server);
      VcsException workItemValidation = validateRestAssociatedWorkItems(workItems);
      if (workItemValidation != null) {
         return workItemValidation;
      }
      if (parameters.getPolicyOverride(server) != null) {
         return new VcsException("REST TFVC pending-add check-in does not support policy override state yet.");
      }
      return null;
   }

   private static VcsException validateRestAssociatedWorkItems(WorkItemsCheckinParameters workItems) {
      if (workItems == null) {
         return null;
      }
      for (Entry<WorkItem, CheckinWorkItemAction> entry : workItems.getWorkItemsActions().entrySet()) {
         CheckinWorkItemAction action = entry.getValue();
         if (action != null && action != CheckinWorkItemAction.None) {
            WorkItem workItem = entry.getKey();
            if (workItem == null || workItem.getId() <= 0) {
               return new VcsException("REST TFVC pending-add check-in requires a positive Work Item ID for every associated work item.");
            }
         }
      }
      return null;
   }

   private int sourceOwnedAddEncoding(SourceOwnedPendingAdd pendingAdd) {
      return localTfvcEncoding(pendingAdd.localPath, TfvcEncoding.UTF8_CODE_PAGE);
   }

   private int sourceOwnedEditEncoding(SourceOwnedPendingEdit pendingEdit) {
      int localEncoding = localTfvcEncoding(pendingEdit.localPath, TfvcEncoding.UNKNOWN_ENCODING);
      int serverEncoding = pendingEdit.serverEncoding;
      if (TfvcEncoding.isKnown(serverEncoding)) {
         if (localEncoding == serverEncoding || !TfvcEncoding.isKnown(localEncoding)) {
            return serverEncoding;
         }
         if (localContentHasSameTextInEncodings(pendingEdit.localPath, localEncoding, serverEncoding)) {
            return serverEncoding;
         }
         return localEncoding;
      }
      return TfvcEncoding.isKnown(localEncoding) ? localEncoding : TfvcEncoding.UTF8_CODE_PAGE;
   }

   private int localTfvcEncoding(FilePath localPath, int fallback) {
      try {
         Charset charset = localPath.getCharset(this.myVcs.getProject());
         int encoding = TfvcEncoding.codePageForCharset(charset);
         return TfvcEncoding.isKnown(encoding) ? encoding : fallback;
      } catch (RuntimeException e) {
         return fallback;
      }
   }

   private static boolean localContentHasSameTextInEncodings(FilePath localPath, int localEncoding, int serverEncoding) {
      try {
         Path local = Paths.get(localPath.getPath());
         if (!Files.isRegularFile(local) || Files.size(local) > SOURCE_OWNED_ENCODING_PROBE_MAX_BYTES) {
            return false;
         }
         byte[] content = Files.readAllBytes(local);
         String localText = TfvcEncoding.decode(content, localEncoding);
         String serverText = TfvcEncoding.decode(content, serverEncoding);
         return localText != null && localText.equals(serverText);
      } catch (IOException e) {
         return false;
      } catch (RuntimeException e) {
         return false;
      }
   }

   private RestTfvcCheckinRequest buildSourceOwnedRestCheckinRequest(SourceOwnedRestCheckin checkin,
                                                                     String commitMessage,
                                                                     ServerInfo server) {
      RestTfvcCheckinRequest.Builder builder = RestTfvcCheckinRequest.builder(commitMessage);
      for (SourceOwnedPendingAdd pendingAdd : checkin.pendingAdds) {
         Path localPath = Paths.get(pendingAdd.entry.getLocalPath());
         builder.addChange(RestTfvcCheckinChange.add(
            pendingAdd.entry.getServerPath(),
            localPath,
            sourceOwnedAddEncoding(pendingAdd)));
      }
      for (SourceOwnedPendingEdit pendingEdit : checkin.pendingEdits) {
         builder.addChange(RestTfvcCheckinChange.edit(
            pendingEdit.serverPath,
            Paths.get(pendingEdit.localPath.getPath()),
            sourceOwnedEditEncoding(pendingEdit),
            pendingEdit.baseVersion));
      }
      for (SourceOwnedPendingDelete pendingDelete : checkin.pendingDeletes) {
         builder.addChange(RestTfvcCheckinChange.delete(
            pendingDelete.entry.getServerPath(),
            Paths.get(pendingDelete.localPath.getPath()),
            pendingDelete.entry.getBaseVersion()));
      }
      CheckinParameters parameters = this.myVcs.getCheckinData().parameters;
      if (parameters != null) {
         WorkItemsCheckinParameters workItems = parameters.getWorkItems(server);
         if (workItems != null) {
            for (Entry<WorkItem, CheckinWorkItemAction> entry : workItems.getWorkItemsActions().entrySet()) {
               CheckinWorkItemAction action = entry.getValue();
               if (action != null && action != CheckinWorkItemAction.None) {
                  builder.addWorkItemId(entry.getKey().getId());
               }
            }
         }
      }
      return builder.build();
   }

   private List<VcsException> linkRestWorkItemsAfterSourceOwnedCheckin(ServerInfo server,
                                                                       String serverPath,
                                                                       RestTfvcCheckinRequest request,
                                                                       RestTfvcCheckinResult result) {
      List<VcsException> errors = new ArrayList<VcsException>();
      String teamProject = VersionControlPath.getTeamProject(serverPath);
      WitClient witClient = new PluginWitClientFactory(server.getUri()).clientForProject(teamProject);
      if (witClient == null) {
         errors.add(new VcsException("REST TFVC pending-add check-in created changeset "
            + result.getChangesetId()
            + ", but Work Item links were not created because no WIT REST client is configured."));
         return errors;
      }

      for (Integer workItemId : request.getWorkItemIds()) {
         try {
            witClient.linkChangeset(workItemId.intValue(), result.getChangesetId());
         } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            errors.add(new VcsException("REST TFVC pending-add check-in created changeset "
               + result.getChangesetId()
               + ", but linking Work Item #" + workItemId + " was interrupted."));
            break;
         } catch (WitHttpException e) {
            errors.add(new VcsException("REST TFVC pending-add check-in created changeset "
               + result.getChangesetId()
               + ", but Work Item #" + workItemId + " could not be linked: WIT REST returned HTTP "
               + e.getStatusCode() + "." + responseDetails(e.getResponseBody())));
         } catch (IOException e) {
            errors.add(new VcsException("REST TFVC pending-add check-in created changeset "
               + result.getChangesetId()
               + ", but Work Item #" + workItemId + " could not be linked because WIT REST I/O failed: "
               + safeExceptionMessage(e)));
         } catch (WitException e) {
            errors.add(new VcsException("REST TFVC pending-add check-in created changeset "
               + result.getChangesetId()
               + ", but Work Item #" + workItemId + " could not be linked: "
               + safeExceptionMessage(e)));
         }
      }
      return errors;
   }

   private static String formatRestCheckinSuccess(SourceOwnedRestCheckin restCheckin,
                                                  RestTfvcCheckinRequest request,
                                                  RestTfvcCheckinResult result) {
      return "REST TFVC changeset " + result.getChangesetId()
         + " was created and verified in " + formatRestCheckinTarget(restCheckin)
         + " (" + request.getChanges().size() + " file change(s)).";
   }

   private static void logRestCheckinSuccess(SourceOwnedRestCheckin restCheckin,
                                             RestTfvcCheckinRequest request,
                                             RestTfvcCheckinResult result) {
      String firstServerPath = restCheckin.firstServerPath();
      TfvcHistoryDiagnostics.info(LOG, "REST TFVC check-in created and verified: changeset=" + result.getChangesetId()
         + " server=" + SecretRedactor.redactUri(restCheckin.workspace.getServer().getUri())
         + " teamProject=" + teamProjectLabel(firstServerPath)
         + " changes=" + request.getChanges().size()
         + " workItems=" + request.getWorkItemIds().size()
         + " firstServerPathHash=" + Integer.toHexString(firstServerPath.hashCode())
         + " firstServerPathLength=" + firstServerPath.length());
   }

   private static String formatRestCheckinTarget(SourceOwnedRestCheckin restCheckin) {
      return SecretRedactor.redactUri(restCheckin.workspace.getServer().getUri())
         + " / team project " + teamProjectLabel(restCheckin.firstServerPath());
   }

   private static String formatLegacyCheckinTarget(WorkspaceInfo workspace) {
      return SecretRedactor.redactUri(workspace.getServer().getUri())
         + " / workspace " + StringUtil.notNullize(workspace.getName(), "<unknown>");
   }

   private static String teamProjectLabel(String serverPath) {
      String teamProject = VersionControlPath.getTeamProject(serverPath);
      if (StringUtil.isEmptyOrSpaces(teamProject)) {
         return "<unknown>";
      }
      return teamProject.startsWith("$/") ? teamProject.substring(2) : teamProject;
   }

   private static String responseDetails(String responseBody) {
      return StringUtil.isEmptyOrSpaces(responseBody) ? "" : " " + SecretRedactor.redact(responseBody);
   }

   private static String safeExceptionMessage(Throwable throwable) {
      return SecretRedactor.redact(StringUtil.notNullize(throwable.getMessage(), throwable.getClass().getSimpleName()));
   }

   private static boolean sameWorkspace(WorkspaceInfo workspace, SourceOwnedPendingAdd pendingAdd) {
      return workspace.getServer().getUri().equals(pendingAdd.workspace.getServer().getUri())
         && StringUtil.equalsIgnoreCase(workspace.getName(), pendingAdd.workspace.getName())
         && StringUtil.equalsIgnoreCase(workspace.getOwnerName(), pendingAdd.workspace.getOwnerName());
   }

   private static boolean sameWorkspace(WorkspaceInfo workspace, SourceOwnedPendingEdit pendingEdit) {
      return workspace.getServer().getUri().equals(pendingEdit.workspace.getServer().getUri())
         && StringUtil.equalsIgnoreCase(workspace.getName(), pendingEdit.workspace.getName())
         && StringUtil.equalsIgnoreCase(workspace.getOwnerName(), pendingEdit.workspace.getOwnerName());
   }

   private static boolean sameWorkspace(WorkspaceInfo workspace, SourceOwnedPendingDelete pendingDelete) {
      return workspace.getServer().getUri().equals(pendingDelete.workspace.getServer().getUri())
         && StringUtil.equalsIgnoreCase(workspace.getName(), pendingDelete.workspace.getName())
         && StringUtil.equalsIgnoreCase(workspace.getOwnerName(), pendingDelete.workspace.getOwnerName());
   }

   private static String formatRestCheckinFailure(RestTfvcCheckinResult result) {
      String message = result.getMessage();
      String diagnostic = result.getDiagnostic();
      if (StringUtil.isEmptyOrSpaces(diagnostic) || diagnostic.equals(message)) {
         return message;
      }
      return message + " " + diagnostic;
   }

   private List<FilePath> sourceOwnedPendingRemoves(List<FilePath> files) throws TfsException {
      final List<FilePath> result = new ArrayList();
      WorkstationHelper.processByWorkspacesWithExplicitMappings(files, false, this.myVcs.getProject(), new WorkstationHelper.VoidProcessDelegate() {
         public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) {
            for (ItemPath path : paths) {
               if (RestTfvcPendingRemoveStore.find(TFSCheckinEnvironment.this.myVcs.getProject(), workspace, path.getLocalPath()) != null) {
                  result.add(path.getLocalPath());
               }
            }
         }
      });
      return result;
   }

   private List<SourceOwnedPendingDelete> sourceOwnedPendingDeletes(List<FilePath> files) throws TfsException {
      final List<SourceOwnedPendingDelete> result = new ArrayList<SourceOwnedPendingDelete>();
      WorkstationHelper.processByWorkspacesWithExplicitMappings(files, false, this.myVcs.getProject(), new WorkstationHelper.VoidProcessDelegate() {
         public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) {
            for (ItemPath path : paths) {
               RestTfvcPendingDeleteEntry entry =
                  RestTfvcPendingDeleteStore.find(TFSCheckinEnvironment.this.myVcs.getProject(), workspace, path.getLocalPath());
               if (entry != null) {
                  result.add(new SourceOwnedPendingDelete(workspace, path.getLocalPath(), entry));
               }
            }
         }
      });
      return result;
   }

   public boolean isRefreshAfterCommitNeeded() {
      return true;
   }

   private static final class SourceOwnedPendingAdd {
      private final WorkspaceInfo workspace;
      private final FilePath localPath;
      private final RestTfvcPendingAddEntry entry;

      private SourceOwnedPendingAdd(WorkspaceInfo workspace, FilePath localPath, RestTfvcPendingAddEntry entry) {
         this.workspace = workspace;
         this.localPath = localPath;
         this.entry = entry;
      }
   }

   private static final class SourceOwnedPendingEdit {
      private final WorkspaceInfo workspace;
      private final FilePath localPath;
      private final String serverPath;
      private final int baseVersion;
      private int serverEncoding = TfvcEncoding.UNKNOWN_ENCODING;

      private SourceOwnedPendingEdit(WorkspaceInfo workspace, FilePath localPath, String serverPath, int baseVersion) {
         this.workspace = workspace;
         this.localPath = localPath;
         this.serverPath = serverPath;
         this.baseVersion = baseVersion;
      }
   }

   private static final class SourceOwnedPendingDelete {
      private final WorkspaceInfo workspace;
      private final FilePath localPath;
      private final RestTfvcPendingDeleteEntry entry;

      private SourceOwnedPendingDelete(WorkspaceInfo workspace, FilePath localPath, RestTfvcPendingDeleteEntry entry) {
         this.workspace = workspace;
         this.localPath = localPath;
         this.entry = entry;
      }
   }

   private static final class SourceOwnedRestCheckin {
      private final WorkspaceInfo workspace;
      private final List<SourceOwnedPendingAdd> pendingAdds = new ArrayList<SourceOwnedPendingAdd>();
      private final List<SourceOwnedPendingEdit> pendingEdits = new ArrayList<SourceOwnedPendingEdit>();
      private final List<SourceOwnedPendingDelete> pendingDeletes = new ArrayList<SourceOwnedPendingDelete>();
      private final List<String> unsupportedSelectedFiles = new ArrayList<String>();
      private boolean multipleWorkspaces;

      private SourceOwnedRestCheckin(WorkspaceInfo workspace) {
         this.workspace = workspace;
      }

      private String firstServerPath() {
         if (!pendingAdds.isEmpty()) {
            return pendingAdds.get(0).entry.getServerPath();
         }
         if (!pendingEdits.isEmpty()) {
            return pendingEdits.get(0).serverPath;
         }
         return pendingDeletes.get(0).entry.getServerPath();
      }
   }

   private static final class LatestItemResult {
      private final TfvcItem item;
      private final VcsException error;

      private LatestItemResult(TfvcItem item, VcsException error) {
         this.item = item;
         this.error = error;
      }

      private static LatestItemResult item(TfvcItem item) {
         return new LatestItemResult(item, null);
      }

      private static LatestItemResult error(VcsException error) {
         return new LatestItemResult(null, error);
      }
   }

   private class TFSAdditionalOptionsPanel implements CheckinChangeListSpecificComponent {
      private final JComponent myPanel;
      private final CheckinProjectPanel myCheckinProjectPanel;
      private final JButton myConfigureButton;
      private LocalChangeList myCurrentList;

      TFSAdditionalOptionsPanel(JComponent panel,
                                CheckinProjectPanel checkinProjectPanel,
                                JButton configureButton) {
         this.myPanel = panel;
         this.myCheckinProjectPanel = checkinProjectPanel;
         this.myConfigureButton = configureButton;
      }

      public JComponent getComponent() {
         return this.myPanel;
      }

      public void refresh() {
      }

      public void saveState() {
      }

      public void restoreState() {
      }

      public void onChangeListSelected(LocalChangeList list) {
         if (this.myCurrentList != list) {
            this.myCurrentList = list;
            if (!this.myCheckinProjectPanel.hasDiffs()) {
               this.myPanel.setVisible(false);
               this.myConfigureButton.setEnabled(false);
            } else {
               this.myPanel.setVisible(true);

               try {
                  TFSCheckinEnvironment.this.myVcs.getCheckinData().parameters = new CheckinParameters(this.myCheckinProjectPanel, true);
                  this.myConfigureButton.setEnabled(true);
                  TFSCheckinEnvironment.updateMessage(TFSCheckinEnvironment.this.myVcs.getCheckinData());
               } catch (OperationFailedException var3) {
                  TFSCheckinEnvironment.this.myVcs.getCheckinData().parameters = null;
                  this.myConfigureButton.setEnabled(false);
                  TFSCheckinEnvironment.this.myVcs.getCheckinData().messageLabel.setIcon(UIUtil.getBalloonErrorIcon());
                  TFSCheckinEnvironment.this.myVcs.getCheckinData().messageLabel.setText("Validation failed");
                  TFSCheckinEnvironment.this.myVcs.getCheckinData().messageLabel.setToolTipText(var3.getMessage());
               }

            }
         }
      }
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
