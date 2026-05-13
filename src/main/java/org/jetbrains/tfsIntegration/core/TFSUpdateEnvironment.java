package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.options.Configurable;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.util.Ref;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.history.VcsRevisionNumber;
import com.intellij.openapi.vcs.update.UpdateEnvironment;
import com.intellij.openapi.vcs.update.UpdateSession;
import com.intellij.openapi.vcs.update.UpdatedFiles;
import com.intellij.util.concurrency.AppExecutorUtil;
import com.intellij.vcsUtil.VcsUtil;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ExtendedItem;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.GetOperation;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Item;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.RecursionType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.VersionSpec;
import java.io.File;
import java.io.IOException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Collection;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.ItemPath;
import org.jetbrains.tfsIntegration.core.tfs.ModernTfvcVersionControlServer;
import org.jetbrains.tfsIntegration.core.tfs.TfIgnore;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.core.tfs.UpdateConfigurable;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlPath;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlServer;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkstationHelper;
import org.jetbrains.tfsIntegration.core.tfs.conflicts.ConflictsEnvironment;
import org.jetbrains.tfsIntegration.core.tfs.conflicts.ResolveConflictHelper;
import org.jetbrains.tfsIntegration.core.tfs.operations.ApplyGetOperations;
import org.jetbrains.tfsIntegration.core.tfs.operations.ApplyProgress;
import org.jetbrains.tfsIntegration.core.tfs.version.ChangesetVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.version.LatestVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.version.VersionSpecBase;
import org.jetbrains.tfsIntegration.exceptions.ConnectionTimeoutException;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.ui.UpdateSettingsForm;

public class TFSUpdateEnvironment implements UpdateEnvironment {
   private static final Logger LOG = Logger.getInstance(TFSUpdateEnvironment.class);
   private static final int SPLIT_GET_RETRY_BATCH_SIZE = Math.max(1, Integer.getInteger("org.jetbrains.tfsIntegration.update.splitGetBatchSize", 200));
   private static final int SPLIT_GET_PARALLEL_BATCH_SIZE = Math.max(1, Integer.getInteger("org.jetbrains.tfsIntegration.update.parallelSplitGetBatchSize", 50));
   private static final int SPLIT_GET_MAX_IN_FLIGHT_REQUESTS = Math.max(1, Integer.getInteger("org.jetbrains.tfsIntegration.update.splitGetMaxInflightRequests", 300));
   private static final int SPLIT_GET_THREAD_COUNT = Math.max(1, Math.min(6, Integer.getInteger("org.jetbrains.tfsIntegration.update.splitGetThreads", 4)));
   private static final boolean ENABLE_SERVER_SPLIT_EXPANSION = Boolean.getBoolean("org.jetbrains.tfsIntegration.update.enableServerSplitExpansion");
   private static final long UPDATE_WATCHDOG_INITIAL_DELAY_MS = Math.max(1L, Long.getLong("org.jetbrains.tfsIntegration.update.watchdogInitialDelayMs", 10_000L));
   private static final long UPDATE_WATCHDOG_INTERVAL_MS = Math.max(1L, Long.getLong("org.jetbrains.tfsIntegration.update.watchdogIntervalMs", 60_000L));
   @NotNull
   private final TFSVcs myVcs;

   TFSUpdateEnvironment(@NotNull TFSVcs vcs) {
      if (vcs == null) {
         $$$reportNull$$$0(0);
      }

      this.myVcs = vcs;
   }

   public void fillGroups(UpdatedFiles updatedFiles) {
   }

   @NotNull
   public UpdateSession updateDirectories(@NotNull FilePath[] contentRoots, final UpdatedFiles updatedFiles, final ProgressIndicator progressIndicator, @NotNull Ref context) throws ProcessCanceledException {
      if (contentRoots == null) {
         $$$reportNull$$$0(1);
      }

      if (context == null) {
         $$$reportNull$$$0(2);
      }

      final List exceptions = new ArrayList();
      TFSProgressUtil.setProgressText(progressIndicator, "Request update information");
      final long updateStarted = TfvcHistoryDiagnostics.start();
      final UpdateWatchdog updateWatchdog = new UpdateWatchdog(contentRoots.length);
      final Collection<FilePath> exactRefreshPaths = new LinkedHashSet<FilePath>();
      final int[] totalOperations = new int[] {0};

      try {
         updateWatchdog.phase("mapping workspaces");
         try {
            final Map workspace2Conflicts = new HashMap();
            List orphanPaths = WorkstationHelper.processByWorkspacesWithExplicitMappings(Arrays.asList(contentRoots), true, this.myVcs.getProject(), new WorkstationHelper.VoidProcessDelegate() {
               public void executeRequest(WorkspaceInfo workspace, List paths) throws TfsException {
                  long workspaceStarted = TfvcHistoryDiagnostics.start();
                  VersionSpecBase version = LatestVersionSpec.INSTANCE;
                  boolean updateRecursively = true;
                  TFSProjectConfiguration configuration = TFSProjectConfiguration.getInstance(TFSUpdateEnvironment.this.myVcs.getProject());
                  if (configuration != null) {
                     version = configuration.getUpdateWorkspaceInfo(workspace).getVersion();
                     updateRecursively = configuration.getState().UPDATE_RECURSIVELY;
                  }

                  VersionControlServer vcs = workspace.getServer().getVCS();
                  updateWatchdog.phase("building get requests for workspace " + workspace.getName());
                  List requests = buildGetRequests(paths, version, updateRecursively, progressIndicator);
                  updateWatchdog.phase("REST update for workspace " + workspace.getName());
                  RestTfvcLocalWorkspaceUpdateService.Result restUpdate =
                      RestTfvcLocalWorkspaceUpdateService.tryUpdateLatest(
                          TFSUpdateEnvironment.this.myVcs.getProject(),
                          workspace,
                          paths,
                          version,
                          updateRecursively,
                          updatedFiles,
                          progressIndicator);
	                  if (restUpdate.isHandled()) {
	                     exceptions.addAll(restUpdate.getErrors());
	                     if (!restUpdate.getErrors().isEmpty()) {
	                        VcsException firstError = (VcsException)restUpdate.getErrors().get(0);
	                        TfvcHistoryDiagnostics.warn(LOG, "TFVC Update Project REST path returned errors: workspace="
	                            + workspace.getName()
	                            + " errors=" + restUpdate.getErrors().size()
	                            + " firstError=" + errorText(firstError));
	                     }
	                     totalOperations[0] += restUpdate.getChangedCount();
	                     exactRefreshPaths.addAll(restUpdate.getRefreshPaths());
	                     String restPathMessage = "TFVC Update Project REST path completed: workspace=" + workspace.getName()
	                         + " paths=" + paths.size()
	                         + " changed=" + restUpdate.getChangedCount()
                            + " fullScanRows=" + restUpdate.getFullScanListRows()
                            + " skippedUnsupported=" + restUpdate.getSkippedUnsupported()
	                         + " errors=" + restUpdate.getErrors().size();
	                     TfvcHistoryDiagnostics.info(LOG, restPathMessage
	                         + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(workspaceStarted));
	                     TfvcHistoryDiagnostics.warnIfSlow(LOG, workspaceStarted, restPathMessage);
	                     return;
	                  }
                  if (configuration != null) {
                     updateWatchdog.phase("external TF update for workspace " + workspace.getName());
                     ExternalTfvcUpdateService.Result externalUpdate =
                         ExternalTfvcUpdateService.tryUpdateLatest(
                             configuration,
                             TFSUpdateEnvironment.this.myVcs.getProject(),
                             workspace,
                             paths,
                             version,
                             updateRecursively,
                             updatedFiles,
                             progressIndicator);
                     if (externalUpdate.isHandled()) {
                        exceptions.addAll(externalUpdate.getErrors());
                        totalOperations[0] += externalUpdate.getChangedCount();
                        exactRefreshPaths.addAll(externalUpdate.getRefreshPaths());
                        String externalPathMessage = "TFVC Update Project external path completed: workspace=" + workspace.getName()
                            + " paths=" + paths.size()
                            + " changed=" + externalUpdate.getChangedCount()
                            + " errors=" + externalUpdate.getErrors().size();
                        TfvcHistoryDiagnostics.info(LOG, externalPathMessage
                            + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(workspaceStarted));
                        TfvcHistoryDiagnostics.warnIfSlow(LOG, workspaceStarted, externalPathMessage);
                        return;
                     }
                  }
                  List operations;
                  boolean splitGetUsed = false;
                  List splitRequests = null;
                  try {
                     if (shouldUsePrimarySplitRecursiveGet(vcs, paths, version, updateRecursively)) {
                        long splitBuildStarted = TfvcHistoryDiagnostics.start();
                        updateWatchdog.phase("expanding split get requests for workspace " + workspace.getName());
                        splitRequests = buildSplitRecursiveGetRequests(workspace, paths, version, TFSUpdateEnvironment.this.myVcs.getProject(), progressIndicator);
	                     String primarySplitMessage = "TFVC Update Project primary split expansion completed: workspace=" + workspace.getName()
	                         + " paths=" + paths.size()
	                         + " originalRequests=" + requests.size()
	                         + " splitRequests=" + splitRequests.size();
	                     TfvcHistoryDiagnostics.info(LOG, primarySplitMessage
	                         + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(splitBuildStarted));
	                     TfvcHistoryDiagnostics.warnIfSlow(LOG, splitBuildStarted, primarySplitMessage);
                        if (splitRequests.size() > requests.size() || hasRecursiveDirectoryGet(paths, updateRecursively)) {
                           updateWatchdog.phase("executing split get for workspace " + workspace.getName());
                           operations = executeSplitGetRetry(vcs, workspace, splitRequests, SPLIT_GET_RETRY_BATCH_SIZE,
                               TFSUpdateEnvironment.this.myVcs.getProject(), progressIndicator, exceptions);
                           splitGetUsed = true;
                        } else {
                           updateWatchdog.phase("executing initial get for workspace " + workspace.getName());
                           operations = executeInitialGet(vcs, workspace, paths, requests, updateRecursively,
                               TFSUpdateEnvironment.this.myVcs.getProject());
                        }
                     } else {
                        updateWatchdog.phase("executing initial get for workspace " + workspace.getName());
                        operations = executeInitialGet(vcs, workspace, paths, requests, updateRecursively,
                            TFSUpdateEnvironment.this.myVcs.getProject());
                     }
                  } catch (TfsException e) {
                     if (!shouldRetryWithSplitRecursiveGet(e, paths, updateRecursively)) {
                        throw e;
                     }
                     long splitBuildStarted = TfvcHistoryDiagnostics.start();
                     updateWatchdog.phase("expanding split get retry for workspace " + workspace.getName());
                     splitRequests = buildSplitRecursiveGetRequests(workspace, paths, version, TFSUpdateEnvironment.this.myVcs.getProject(), progressIndicator);
	                  String splitExpansionMessage = "TFVC Update Project split expansion completed: workspace=" + workspace.getName()
	                      + " paths=" + paths.size()
	                      + " originalRequests=" + requests.size()
	                      + " splitRequests=" + splitRequests.size();
	                  TfvcHistoryDiagnostics.info(LOG, splitExpansionMessage
	                      + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(splitBuildStarted));
	                  TfvcHistoryDiagnostics.warnIfSlow(LOG, splitBuildStarted, splitExpansionMessage);
                     if (splitRequests.size() <= requests.size()) {
                        throw e;
                     }
                     LOG.warn("TFVC Update Project recursive get failed; retrying with split get requests. workspace="
                         + workspace.getName() + " originalRequests=" + requests.size()
                         + " splitRequests=" + splitRequests.size(), e);
                     updateWatchdog.phase("executing split get retry for workspace " + workspace.getName());
                     operations = executeSplitGetRetry(vcs, workspace, splitRequests, SPLIT_GET_RETRY_BATCH_SIZE,
                         TFSUpdateEnvironment.this.myVcs.getProject(), progressIndicator, exceptions);
                     splitGetUsed = true;
                  }
                  long applyStarted = TfvcHistoryDiagnostics.start();
                  updateWatchdog.phase("applying get operations for workspace " + workspace.getName());
                  Collection applyErrors = ApplyGetOperations.execute(TFSUpdateEnvironment.this.myVcs.getProject(), workspace, operations, new ApplyProgress.ProgressIndicatorWrapper(progressIndicator), updatedFiles, ApplyGetOperations.DownloadMode.ALLOW);
                  exceptions.addAll(applyErrors);
                  totalOperations[0] += operations.size();
                  addOperationRefreshPaths(exactRefreshPaths, operations);
	               String applyMessage = "TFVC Update Project apply completed: workspace=" + workspace.getName()
	                   + " operations=" + operations.size()
	                   + " errors=" + applyErrors.size();
	               TfvcHistoryDiagnostics.info(LOG, applyMessage
	                   + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(applyStarted));
	               TfvcHistoryDiagnostics.warnIfSlow(LOG, applyStarted, applyMessage);
                  long conflictsStarted = TfvcHistoryDiagnostics.start();
                  updateWatchdog.phase("querying conflicts for workspace " + workspace.getName());
                  List conflictPaths = conflictPaths(operations);
                  Collection conflicts = conflictPaths.isEmpty()
                      ? Collections.emptyList()
                      : workspace.getServer().getVCS().queryConflicts(
                          workspace.getName(),
                          workspace.getOwnerName(),
                          conflictPaths,
                          RecursionType.None,
                          TFSUpdateEnvironment.this.myVcs.getProject(),
                          TFSBundle.message("loading.conflicts"));
	               String conflictMessage = "TFVC Update Project conflict query completed: workspace=" + workspace.getName()
	                   + " paths=" + conflictPaths.size()
	                   + " splitGet=" + splitGetUsed
	                   + " conflicts=" + conflicts.size();
	               TfvcHistoryDiagnostics.info(LOG, conflictMessage
	                   + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(conflictsStarted));
	               TfvcHistoryDiagnostics.warnIfSlow(LOG, conflictsStarted, conflictMessage);
                  Collection unresolvedConflicts = ResolveConflictHelper.getUnresolvedConflicts(conflicts);
                  if (!unresolvedConflicts.isEmpty()) {
                     workspace2Conflicts.put(workspace, unresolvedConflicts);
                  }
	               String workspaceMessage = "TFVC Update Project workspace completed: workspace=" + workspace.getName()
	                   + " paths=" + paths.size()
	                   + " requests=" + requests.size()
	                   + " operations=" + operations.size();
	               TfvcHistoryDiagnostics.info(LOG, workspaceMessage
	                   + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(workspaceStarted));
	               TfvcHistoryDiagnostics.warnIfSlow(LOG, workspaceStarted, workspaceMessage);

               }
            });
            if (!workspace2Conflicts.isEmpty()) {
               updateWatchdog.phase("resolving conflicts");
               ResolveConflictHelper resolveConflictHelper = new ResolveConflictHelper(this.myVcs.getProject(), workspace2Conflicts, updatedFiles);
               ConflictsEnvironment.getConflictsHandler().resolveConflicts(resolveConflictHelper);
            }

            Iterator var11 = orphanPaths.iterator();

            while(var11.hasNext()) {
               FilePath orphanPath = (FilePath)var11.next();
               updatedFiles.getGroupById("UNKNOWN").add(orphanPath.getPresentableUrl(), TFSVcs.getKey(), (VcsRevisionNumber)null);
            }
         } catch (TfsException var10) {
            TfvcHistoryDiagnostics.warn(LOG, "TFVC Update Project failed: roots=" + contentRoots.length
                + " phase=" + updateWatchdog.currentPhase()
                + " error=" + var10.getClass().getSimpleName()
                + " message=" + var10.getMessage()
                + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(updateStarted));
            exceptions.add(new VcsException(var10));
         }

         long refreshStarted = TfvcHistoryDiagnostics.start();
         updateWatchdog.phase("refreshing VFS");
         if (!exactRefreshPaths.isEmpty()) {
            TfsPostUpdateRefresh.scheduleLocalChangeFiles(this.myVcs.getProject(), exactRefreshPaths);
         } else if (totalOperations[0] > 0) {
            TfsFileUtil.refreshAndInvalidate(this.myVcs.getProject(), contentRoots, true);
         }
	      String refreshMessage = "TFVC Update Project VFS refresh completed: roots=" + contentRoots.length
	          + " exactPaths=" + exactRefreshPaths.size()
	          + " operations=" + totalOperations[0]
	          + " fullRootFallback=" + (exactRefreshPaths.isEmpty() && totalOperations[0] > 0)
	          + " skippedNoOperations=" + (exactRefreshPaths.isEmpty() && totalOperations[0] == 0);
	      TfvcHistoryDiagnostics.info(LOG, refreshMessage
	          + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(refreshStarted));
	      TfvcHistoryDiagnostics.warnIfSlow(LOG, refreshStarted, refreshMessage);
	      String updateMessage = "TFVC Update Project completed: roots=" + contentRoots.length
	          + " exceptions=" + exceptions.size();
	      TfvcHistoryDiagnostics.info(LOG, updateMessage
	          + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(updateStarted));
	      TfvcHistoryDiagnostics.warnIfSlow(LOG, updateStarted, updateMessage);
         return new UpdateSession() {
            @NotNull
            public List getExceptions() {
               List var10000 = exceptions;
               if (exceptions == null) {
                  reportUpdateSessionExceptionsNull();
               }

               return var10000;
            }

            public void onRefreshFilesCompleted() {
               TFSUpdateEnvironment.this.myVcs.fireRevisionChanged();
            }

            public boolean isCanceled() {
               return false;
            }
         };
      } finally {
         updateWatchdog.close();
      }
   }

   @Nullable
   public Configurable createConfigurable(Collection files) {
      Map workspacesSettings = new HashMap();
      Ref error = new Ref();
      final UpdateWatchdog prepareWatchdog = new UpdateWatchdog(files != null ? files.size() : 0);
      prepareWatchdog.phase("preparing update options");
      Runnable r = () -> {
         try {
            WorkstationHelper.processByWorkspaces(files, true, this.myVcs.getProject(), new WorkstationHelper.VoidProcessDelegate() {
               public void executeRequest(WorkspaceInfo workspace, List paths) throws TfsException {
                  prepareWatchdog.phase("loading update options for workspace " + workspace.getName());
                  Map result = workspace.getExtendedItems2(paths, TFSUpdateEnvironment.this.myVcs.getProject(), TFSBundle.message("loading.items"));
                  Collection items = new ArrayList(result.values());
                  Iterator i = items.iterator();

                  while(true) {
                     ExtendedItem extendedItem;
                     do {
                        if (!i.hasNext()) {
                           if (items.isEmpty()) {
                              return;
                           }

                           ExtendedItem someExtendedItem = (ExtendedItem)items.iterator().next();
                           UpdateSettingsForm.WorkspaceSettings workspaceSettings = new UpdateSettingsForm.WorkspaceSettings(someExtendedItem.getSitem(), someExtendedItem.getType() == ItemType.Folder);
                           Iterator var7 = items.iterator();

                           while(var7.hasNext()) {
                              ExtendedItem extendedItemx = (ExtendedItem)var7.next();
                              String path1 = workspaceSettings.serverPath;
                              String path2 = extendedItemx.getSitem();
                              if (VersionControlPath.isUnder(path2, path1)) {
                                 workspaceSettings = new UpdateSettingsForm.WorkspaceSettings(path2, extendedItemx.getType() == ItemType.Folder);
                              } else if (!VersionControlPath.isUnder(path1, path2)) {
                                 workspaceSettings = new UpdateSettingsForm.WorkspaceSettings(VersionControlPath.getCommonAncestor(path1, path2), true);
                              }
                           }

                           workspacesSettings.put(workspace, workspaceSettings);
                           return;
                        }

                        extendedItem = (ExtendedItem)i.next();
                     } while(extendedItem != null && extendedItem.getSitem() != null);

                     i.remove();
                  }
               }
            });
         } catch (TfsException var5) {
            error.set(var5);
         }

      };
      try {
         ProgressManager.getInstance().runProcessWithProgressSynchronously(r, "TFS: preparing for update...", false, this.myVcs.getProject());
      } finally {
         prepareWatchdog.close();
      }
      if (!error.isNull()) {
         return null;
      } else {
         return workspacesSettings.isEmpty() ? null : new UpdateConfigurable(this.myVcs.getProject(), workspacesSettings);
      }
   }

   public boolean validateOptions(Collection roots) {
      return true;
   }

   private static RecursionType updateRecursionType(ItemPath path, boolean updateRecursively) {
      if (path != null && path.getLocalPath() != null && !path.getLocalPath().isDirectory()) {
         return RecursionType.None;
      }
      return updateRecursively ? RecursionType.Full : RecursionType.None;
   }

   private static List buildGetRequests(List paths, VersionSpecBase version, boolean updateRecursively, ProgressIndicator progressIndicator) {
      List requests = new ArrayList(paths.size());
      Iterator iterator = paths.iterator();
      while(iterator.hasNext()) {
         ItemPath path = (ItemPath)iterator.next();
         requests.add(new VersionControlServer.GetRequestParams(path.getServerPath(), updateRecursionType(path, updateRecursively), (VersionSpec)version));
         TFSProgressUtil.checkCanceled(progressIndicator);
      }
      return requests;
   }

   private static List executeInitialGet(VersionControlServer vcs,
                                         WorkspaceInfo workspace,
                                         List paths,
                                         List requests,
                                         boolean updateRecursively,
                                         Object projectOrComponent) throws TfsException {
      long initialGetStarted = TfvcHistoryDiagnostics.start();
      List operations = vcs.get(workspace.getName(), workspace.getOwnerName(), requests, projectOrComponent, TFSBundle.message("preparing.for.download"));
	      String initialMessage = "TFVC Update Project initial get completed: workspace=" + workspace.getName()
	          + " paths=" + paths.size()
	          + " requests=" + requests.size()
	          + " recursive=" + updateRecursively
	          + " operations=" + operations.size();
	      TfvcHistoryDiagnostics.info(LOG, initialMessage
	          + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(initialGetStarted));
	      TfvcHistoryDiagnostics.warnIfSlow(LOG, initialGetStarted, initialMessage);
      return operations;
   }

   private static boolean shouldUsePrimarySplitRecursiveGet(VersionControlServer vcs,
                                                            List paths,
                                                            VersionSpecBase version,
                                                            boolean updateRecursively) {
      return updateRecursively
          && supportsRestServerTreeExpansion(version)
          && hasRecursiveDirectoryGet(paths, updateRecursively);
   }

   private static boolean shouldRetryWithSplitRecursiveGet(TfsException exception, List paths, boolean updateRecursively) {
      return updateRecursively && isLargeGetTransportReset(exception) && hasRecursiveDirectoryGet(paths, updateRecursively);
   }

   private static boolean hasRecursiveDirectoryGet(List paths, boolean updateRecursively) {
      Iterator iterator = paths.iterator();
      while(iterator.hasNext()) {
         ItemPath path = (ItemPath)iterator.next();
         if (updateRecursionType(path, updateRecursively) == RecursionType.Full) {
            return true;
         }
      }
      return false;
   }

   private static boolean isLargeGetTransportReset(TfsException exception) {
      Throwable current = exception;
      while (current != null) {
         if (current instanceof ConnectionTimeoutException || current instanceof SocketTimeoutException) {
            return true;
         }
         if (current instanceof SocketException && containsInterruptedResponseText(current.getMessage())) {
            return true;
         }
         if (containsInterruptedResponseText(current.getMessage())) {
            return true;
         }
         current = current.getCause();
      }
      return false;
   }

   private static boolean containsInterruptedResponseText(String message) {
      if (message == null) {
         return false;
      }
      String text = message.toLowerCase();
      return text.contains("connection reset")
          || text.contains("stream closed")
          || text.contains("read timed out")
          || text.contains("premature eof")
          || text.contains("connection closed")
          || text.contains("nohttpresponse");
   }

   private static List executeSplitGetRetry(VersionControlServer vcs,
                                            WorkspaceInfo workspace,
                                            List requests,
                                            int batchSize,
                                            Object projectOrComponent,
                                            ProgressIndicator progressIndicator,
                                            Collection exceptions) throws TfsException {
      int actualBatchSize = Math.max(1, batchSize);
      int parallelBatchSize = Math.min(actualBatchSize, SPLIT_GET_PARALLEL_BATCH_SIZE);
      int workerCount = splitGetWorkerCount(requests.size(), parallelBatchSize);
      if (workerCount > 1) {
         return executeSplitGetRetryParallel(vcs, workspace, requests, parallelBatchSize, workerCount, projectOrComponent, progressIndicator, exceptions);
      }
      return executeSplitGetRetrySerial(vcs, workspace, requests, actualBatchSize, projectOrComponent, progressIndicator, exceptions);
   }

   private static List executeSplitGetRetrySerial(VersionControlServer vcs,
                                                  WorkspaceInfo workspace,
                                                  List requests,
                                                  int batchSize,
                                                  Object projectOrComponent,
                                                  ProgressIndicator progressIndicator,
                                                  Collection exceptions) throws TfsException {
      List operations = new ArrayList();
      int actualBatchSize = Math.max(1, batchSize);
      int batchCount = (requests.size() + actualBatchSize - 1) / actualBatchSize;
      long boundedStarted = TfvcHistoryDiagnostics.start();
      int batchIndex = 0;
      for (int start = 0; start < requests.size(); start += actualBatchSize) {
         int end = Math.min(start + actualBatchSize, requests.size());
         List batch = new ArrayList(requests.subList(start, end));
         TFSProgressUtil.checkCanceled(progressIndicator);
         try {
            long batchStarted = TfvcHistoryDiagnostics.start();
            TFSProgressUtil.setProgressText2(progressIndicator, "TFS split get batch " + (batchIndex + 1) + "/" + batchCount + " (" + batch.size() + " requests)");
            List batchOperations = vcs.get(workspace.getName(), workspace.getOwnerName(), batch, projectOrComponent, TFSBundle.message("preparing.for.download"));
            operations.addAll(batchOperations);
            String batchMessage = "TFVC Update Project split get batch completed: workspace=" + workspace.getName()
                + " batchIndex=" + batchIndex
                + " batches=" + batchCount
                + " batchRequests=" + batch.size()
                + " operations=" + batchOperations.size()
                + " batchSize=" + actualBatchSize;
            TfvcHistoryDiagnostics.verbose(LOG, batchMessage
                + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(batchStarted));
            TfvcHistoryDiagnostics.warnIfSlow(LOG, batchStarted, batchMessage);
         } catch (TfsException e) {
            if (isPathTooLongGetFailure(e)) {
               if (batch.size() <= 1) {
                  recordSkippedPathTooLongGet(workspace, batch, e, exceptions);
                  batchIndex++;
                  continue;
               }
            } else if (batch.size() <= 1 || !isLargeGetTransportReset(e)) {
               throw e;
            }
            int nextBatchSize = Math.max(1, batch.size() / 2);
            LOG.warn("TFVC Update Project split get batch failed; retrying with smaller batches. workspace="
                + workspace.getName() + " batchRequests=" + batch.size()
                + " nextBatchSize=" + nextBatchSize
                + " reason=" + exceptionSummary(e));
            operations.addAll(executeSplitGetRetrySerial(vcs, workspace, batch, nextBatchSize, projectOrComponent, progressIndicator, exceptions));
         }
         batchIndex++;
      }
	      String boundedSplitMessage = "TFVC Update Project bounded split get completed: workspace=" + workspace.getName()
	          + " requests=" + requests.size()
	          + " batches=" + batchCount
	          + " batchSize=" + actualBatchSize
             + " workers=1"
	          + " operations=" + operations.size();
	      TfvcHistoryDiagnostics.info(LOG, boundedSplitMessage
	          + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(boundedStarted));
	      TfvcHistoryDiagnostics.warnIfSlow(LOG, boundedStarted, boundedSplitMessage);
      return operations;
   }

   private static List executeSplitGetRetryParallel(final VersionControlServer vcs,
                                                    final WorkspaceInfo workspace,
                                                    List requests,
                                                    final int batchSize,
                                                    int workerCount,
                                                    final Object projectOrComponent,
                                                    final ProgressIndicator progressIndicator,
                                                    final Collection exceptions) throws TfsException {
      final List batches = splitGetBatches(requests, batchSize);
      final int batchCount = batches.size();
      long started = TfvcHistoryDiagnostics.start();
      ExecutorService executor = newSplitGetExecutor(workerCount);
      CompletionService completion = new ExecutorCompletionService(executor);
      List futures = new ArrayList(batchCount);
      List results = new ArrayList(Collections.nCopies(batchCount, (Object)null));
      SplitGetBatchResult restartSerially = null;
      try {
         for (int i = 0; i < batchCount; i++) {
            TFSProgressUtil.checkCanceled(progressIndicator);
            final SplitGetBatch batch = (SplitGetBatch)batches.get(i);
            futures.add(completion.submit(new Callable() {
               public Object call() {
                  long batchStarted = TfvcHistoryDiagnostics.start();
                  try {
                     List batchOperations = vcs.getWithIndependentClient(
                         workspace.getName(),
                         workspace.getOwnerName(),
                         batch.requests,
                         projectOrComponent,
                         TFSBundle.message("preparing.for.download"));
                     String batchMessage = "TFVC Update Project parallel split get batch completed: workspace=" + workspace.getName()
                         + " batchIndex=" + batch.index
                         + " batches=" + batchCount
                         + " batchRequests=" + batch.requests.size()
                         + " operations=" + batchOperations.size()
                         + " batchSize=" + batchSize;
                     TfvcHistoryDiagnostics.verbose(LOG, batchMessage
                         + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(batchStarted));
                     TfvcHistoryDiagnostics.warnIfSlow(LOG, batchStarted, batchMessage);
                     return SplitGetBatchResult.success(batch.index, batch.requests, batchOperations);
                  } catch (TfsException e) {
                     return SplitGetBatchResult.failure(batch.index, batch.requests, e);
                  }
               }
            }));
         }

         int completed = 0;
         while (completed < batchCount) {
            TFSProgressUtil.checkCanceled(progressIndicator);
            Future future;
            try {
               future = completion.poll(200L, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
               Thread.currentThread().interrupt();
               throw new TfsException("TFVC Update Project parallel split get interrupted.", e);
            }
            if (future == null) {
               continue;
            }

            SplitGetBatchResult result;
            try {
               result = (SplitGetBatchResult)future.get();
            } catch (InterruptedException e) {
               Thread.currentThread().interrupt();
               throw new TfsException("TFVC Update Project parallel split get interrupted.", e);
            } catch (CancellationException e) {
               throw new TfsException("TFVC Update Project parallel split get canceled.", e);
            } catch (ExecutionException e) {
               throw new TfsException("TFVC Update Project parallel split get failed.", e.getCause());
            }

            if (result.error != null) {
               if (isPathTooLongGetFailure(result.error) && result.requests.size() <= 1) {
                  results.set(result.index, result);
                  completed++;
                  TFSProgressUtil.setProgressText2(progressIndicator, "TFS split get batches " + completed + "/" + batchCount + " completed");
                  continue;
               }
               if (shouldRetrySplitGetBatch(result)) {
                  restartSerially = result;
                  cancelSplitGetFutures(futures);
                  break;
               }

               cancelSplitGetFutures(futures);
               throw result.error;
            }

            results.set(result.index, result);
            completed++;
            TFSProgressUtil.setProgressText2(progressIndicator, "TFS split get batches " + completed + "/" + batchCount + " completed");
         }
      } catch (ProcessCanceledException e) {
         cancelSplitGetFutures(futures);
         throw e;
      } catch (TfsException e) {
         cancelSplitGetFutures(futures);
         throw e;
      } finally {
         executor.shutdownNow();
      }

      if (restartSerially != null) {
         int nextBatchSize = Math.max(1, restartSerially.requests.size() / 2);
         LOG.warn("TFVC Update Project parallel split get batch failed; restarting serially with smaller batches before local apply. workspace="
             + workspace.getName() + " batchRequests=" + restartSerially.requests.size()
             + " nextBatchSize=" + nextBatchSize
             + " reason=" + exceptionSummary(restartSerially.error));
         return executeSplitGetRetrySerial(vcs, workspace, requests, nextBatchSize, projectOrComponent, progressIndicator, exceptions);
      }

      List operations = new ArrayList();
      for (int i = 0; i < results.size(); i++) {
         SplitGetBatchResult result = (SplitGetBatchResult)results.get(i);
         if (result == null) {
            throw new TfsException("TFVC Update Project parallel split get missing batch result at index " + i + ".");
         }
         if (result.error == null) {
            operations.addAll(result.operations);
            continue;
         }

         if (isPathTooLongGetFailure(result.error)) {
            if (result.requests.size() <= 1) {
               recordSkippedPathTooLongGet(workspace, result.requests, result.error, exceptions);
               continue;
            }
         } else if (result.requests.size() <= 1 || !isLargeGetTransportReset(result.error)) {
            throw result.error;
         }

         int nextBatchSize = Math.max(1, result.requests.size() / 2);
         LOG.warn("TFVC Update Project parallel split get batch failed; retrying serially with smaller batches. workspace="
             + workspace.getName() + " batchRequests=" + result.requests.size()
             + " nextBatchSize=" + nextBatchSize, result.error);
         operations.addAll(executeSplitGetRetrySerial(vcs, workspace, result.requests, nextBatchSize, projectOrComponent, progressIndicator, exceptions));
      }

      String message = "TFVC Update Project bounded split get completed: workspace=" + workspace.getName()
          + " requests=" + requests.size()
          + " batches=" + batchCount
          + " batchSize=" + batchSize
          + " workers=" + workerCount
          + " operations=" + operations.size();
      TfvcHistoryDiagnostics.info(LOG, message
          + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
      TfvcHistoryDiagnostics.warnIfSlow(LOG, started, message);
      return operations;
   }

   private static List splitGetBatches(List requests, int batchSize) {
      List batches = new ArrayList();
      int actualBatchSize = Math.max(1, batchSize);
      int batchIndex = 0;
      for (int start = 0; start < requests.size(); start += actualBatchSize) {
         int end = Math.min(start + actualBatchSize, requests.size());
         batches.add(new SplitGetBatch(batchIndex++, new ArrayList(requests.subList(start, end))));
      }
      return batches;
   }

   private static int splitGetWorkerCount(int requestCount, int batchSize) {
      int actualBatchSize = Math.max(1, batchSize);
      int batchCount = (requestCount + actualBatchSize - 1) / actualBatchSize;
      int inFlightWorkerCap = Math.max(1, SPLIT_GET_MAX_IN_FLIGHT_REQUESTS / actualBatchSize);
      return Math.max(1, Math.min(Math.min(batchCount, SPLIT_GET_THREAD_COUNT), inFlightWorkerCap));
   }

   private static ExecutorService newSplitGetExecutor(final int workerCount) {
      final AtomicInteger threadCounter = new AtomicInteger();
      return Executors.newFixedThreadPool(workerCount, new ThreadFactory() {
         public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, "TFVC SOAP split get " + threadCounter.incrementAndGet() + "/" + workerCount);
            thread.setDaemon(true);
            return thread;
         }
      });
   }

   private static void cancelSplitGetFutures(List futures) {
      Iterator iterator = futures.iterator();
      while(iterator.hasNext()) {
         Future future = (Future)iterator.next();
         future.cancel(true);
      }
   }

   private static boolean shouldRetrySplitGetBatch(SplitGetBatchResult result) {
      if (result == null || result.error == null || result.requests.size() <= 1) {
         return false;
      }
      return isPathTooLongGetFailure(result.error) || isLargeGetTransportReset(result.error);
   }

   private static String exceptionSummary(Throwable error) {
      if (error == null) {
         return "unknown";
      }
      String message = error.getMessage();
      if (message == null || message.trim().length() == 0) {
         return error.getClass().getSimpleName();
      }
      return error.getClass().getSimpleName() + ": " + message;
   }

   private static final class SplitGetBatch {
      private final int index;
      private final List requests;

      private SplitGetBatch(int index, List requests) {
         this.index = index;
         this.requests = requests;
      }
   }

   private static final class SplitGetBatchResult {
      private final int index;
      private final List requests;
      private final List operations;
      private final TfsException error;

      private SplitGetBatchResult(int index, List requests, List operations, TfsException error) {
         this.index = index;
         this.requests = requests;
         this.operations = operations;
         this.error = error;
      }

      private static SplitGetBatchResult success(int index, List requests, List operations) {
         return new SplitGetBatchResult(index, requests, operations, null);
      }

      private static SplitGetBatchResult failure(int index, List requests, TfsException error) {
         return new SplitGetBatchResult(index, requests, Collections.emptyList(), error);
      }
   }

   private static List buildSplitRecursiveGetRequests(WorkspaceInfo workspace,
                                                      List paths,
                                                      VersionSpecBase version,
                                                      Object projectOrComponent,
                                                      ProgressIndicator progressIndicator) {
      List requests = new ArrayList();
      Set requestKeys = new HashSet();
      TfIgnore.Context tfIgnore = TfIgnore.createContext();
      Iterator iterator = paths.iterator();
      while(iterator.hasNext()) {
         ItemPath path = (ItemPath)iterator.next();
         if (updateRecursionType(path, true) == RecursionType.Full) {
            addSplitRecursiveGetRequests(workspace, path, version, projectOrComponent, progressIndicator, tfIgnore, requests, requestKeys);
         } else {
            addGetRequest(requests, requestKeys, path.getServerPath(), updateRecursionType(path, false), version);
         }
         TFSProgressUtil.checkCanceled(progressIndicator);
      }
      return requests;
   }

   private static void addSplitRecursiveGetRequests(WorkspaceInfo workspace,
                                                    ItemPath rootPath,
                                                    VersionSpecBase version,
                                                    Object projectOrComponent,
                                                    ProgressIndicator progressIndicator,
                                                    TfIgnore.Context tfIgnore,
                                                    List requests,
                                                    Set requestKeys) {
      addGetRequest(requests, requestKeys, rootPath.getServerPath(), RecursionType.None, version);
      addLocalExpandedSplitGetRequests(workspace, rootPath, version, progressIndicator, tfIgnore, requests, requestKeys);
      addServerExpandedSplitGetRequests(workspace, rootPath, version, projectOrComponent, progressIndicator, requests, requestKeys);
   }

   private static void addServerExpandedSplitGetRequests(WorkspaceInfo workspace,
                                                        ItemPath rootPath,
                                                        VersionSpecBase version,
                                                        Object projectOrComponent,
                                                        ProgressIndicator progressIndicator,
                                                        List requests,
                                                        Set requestKeys) {
      VersionControlServer vcs = workspace.getServer().getVCS();
      if (!(vcs instanceof ModernTfvcVersionControlServer) || !((ModernTfvcVersionControlServer)vcs).canUseRestForPath(rootPath.getServerPath())) {
         return;
      }
      if (!supportsRestServerTreeExpansion(version)) {
         TfvcHistoryDiagnostics.verbose(LOG, "TFVC Update Project split retry skipped server tree expansion for non-REST update version");
         return;
      }
      if (!ENABLE_SERVER_SPLIT_EXPANSION) {
         TfvcHistoryDiagnostics.verbose(LOG, "TFVC Update Project split retry skipped server tree expansion by default; using local tree only");
         return;
      }
      TFSProgressUtil.checkCanceled(progressIndicator);
      try {
         List items = vcs.queryItems(VersionControlServer.createItemSpec(rootPath.getServerPath(), RecursionType.Full), (VersionSpec)version, projectOrComponent, TFSBundle.message("preparing.for.download"));
         TFSProgressUtil.checkCanceled(progressIndicator);
         Iterator iterator = items.iterator();
         while(iterator.hasNext()) {
            Item item = (Item)iterator.next();
            String serverPath = item != null ? item.getItem() : null;
            if (isServerPath(serverPath) && !isGeneratedSplitExpansionPath(serverPath)) {
               addGetRequest(requests, requestKeys, serverPath, RecursionType.None, version);
            }
            TFSProgressUtil.checkCanceled(progressIndicator);
         }
      } catch (TfsException e) {
         TfvcHistoryDiagnostics.verbose(LOG, "TFVC Update Project split retry could not expand server tree through REST; using local tree only: " + e.getMessage());
      }
   }

   private static boolean supportsRestServerTreeExpansion(VersionSpecBase version) {
      return version == null || version instanceof LatestVersionSpec || version instanceof ChangesetVersionSpec;
   }

   private static void addLocalExpandedSplitGetRequests(WorkspaceInfo workspace,
                                                       ItemPath rootPath,
                                                       VersionSpecBase version,
                                                       ProgressIndicator progressIndicator,
                                                       TfIgnore.Context tfIgnore,
                                                       List requests,
                                                       Set requestKeys) {
      File root = rootPath.getLocalPath().getIOFile();
      if (!root.isDirectory()) {
         return;
      }
      if (tfIgnore.isIgnored(rootPath.getLocalPath())) {
         return;
      }

      List stack = new ArrayList();
      Set visitedDirectories = new HashSet();
      stack.add(root);
      visitedDirectories.add(directoryTraversalKey(root));
      while(!stack.isEmpty()) {
         TFSProgressUtil.checkCanceled(progressIndicator);
         File directory = (File)stack.remove(stack.size() - 1);
         File[] children = directory.listFiles();
         if (children == null) {
            continue;
         }
         for (int i = 0; i < children.length; i++) {
            File child = children[i];
            if (isTfsMetadataDirectory(child)) {
               continue;
            }
            boolean isDirectory = child.isDirectory();
            FilePath childPath = VcsUtil.getFilePath(child, isDirectory);
            if (tfIgnore.isIgnored(childPath) || isGeneratedSplitExpansionPath(childPath)) {
               continue;
            }
            String serverPath = findServerPath(workspace, rootPath, childPath);
            if (isServerPath(serverPath)) {
               addGetRequest(requests, requestKeys, serverPath, RecursionType.None, version);
            }
            if (isDirectory) {
               String traversalKey = directoryTraversalKey(child);
               if (visitedDirectories.add(traversalKey)) {
                  stack.add(child);
               }
            }
            TFSProgressUtil.checkCanceled(progressIndicator);
         }
      }
   }

   private static String findServerPath(WorkspaceInfo workspace, ItemPath rootPath, FilePath localPath) {
      Collection serverPaths = workspace.findServerPathsByLocalPathCached(localPath, false);
      if (!serverPaths.isEmpty()) {
         Object serverPath = serverPaths.iterator().next();
         if (serverPath instanceof String && isServerPath((String)serverPath)) {
            return (String)serverPath;
         }
      }
      try {
         return VersionControlPath.getCombinedServerPath(rootPath.getLocalPath(), rootPath.getServerPath(), localPath);
      } catch (RuntimeException ignored) {
         return null;
      }
   }

   private static void addGetRequest(List requests, Set requestKeys, String serverPath, RecursionType recursionType, VersionSpecBase version) {
      if (!isServerPath(serverPath)) {
         return;
      }
      String key = serverPath.toLowerCase() + "\n" + recursionType;
      if (requestKeys.add(key)) {
         requests.add(new VersionControlServer.GetRequestParams(serverPath, recursionType, (VersionSpec)version));
      }
   }

   private static boolean isServerPath(String serverPath) {
      return serverPath != null && serverPath.startsWith("$/");
   }

   private static boolean isGeneratedSplitExpansionPath(FilePath path) {
      return path != null && isGeneratedSplitExpansionPath(path.getPath());
   }

   private static boolean isGeneratedSplitExpansionPath(String path) {
      if (path == null) {
         return false;
      }
      String normalized = path.replace('\\', '/').replaceAll("/+", "/").toLowerCase(Locale.ROOT);
      return isGeneratedSplitExpansionDirectory(normalized, "/plugins/gosu/idea-gclasses")
          || isGeneratedSplitExpansionDirectory(normalized, "/plugins/gosu/gclasses")
          || isGeneratedSplitExpansionDirectory(normalized, "/plugins/gosu/gresources")
          || isGeneratedSplitExpansionDirectory(normalized, "/generated_classes")
          || isGeneratedSplitExpansionDirectory(normalized, "/generated");
   }

   private static boolean isGeneratedSplitExpansionDirectory(String normalizedPath, String directory) {
      return normalizedPath.endsWith(directory) || normalizedPath.contains(directory + "/");
   }

   private static boolean isPathTooLongGetFailure(Throwable throwable) {
      Throwable current = throwable;
      while (current != null) {
         String message = current.getMessage();
         if (message != null && message.contains("TF400959")) {
            return true;
         }
         current = current.getCause();
      }
      return false;
   }

   private static void recordSkippedPathTooLongGet(WorkspaceInfo workspace,
                                                   List batch,
                                                   TfsException exception,
                                                   Collection exceptions) {
      String serverPath = batch == null || batch.isEmpty()
          ? null
          : ((VersionControlServer.GetRequestParams)batch.get(0)).serverPath;
      String message = "Skipped TFVC get request because TFS rejected a path longer than its legacy limit"
          + (isServerPath(serverPath) ? ": " + serverPath : "")
          + ". Add the generated path to .tfignore or shorten the workspace path.";
      LOG.warn("TFVC Update Project skipped path-too-long split get request. workspace="
          + workspace.getName()
          + " path=" + TfvcHistoryDiagnostics.pathMarker(serverPath), exception);
      if (exceptions != null) {
         exceptions.add(new VcsException(message, exception));
      }
   }

   private static boolean isTfsMetadataDirectory(File file) {
      return file != null && file.isDirectory() && "$tf".equalsIgnoreCase(file.getName());
   }

   private static String directoryTraversalKey(File directory) {
      try {
         return directory.getCanonicalPath().toLowerCase();
      } catch (IOException ignored) {
         return directory.getAbsolutePath().toLowerCase();
      }
   }

   private static void addOperationRefreshPaths(Collection<FilePath> target, Collection operations) {
      if (target == null || operations == null || operations.isEmpty()) {
         return;
      }
      Iterator iterator = operations.iterator();
      while(iterator.hasNext()) {
         GetOperation operation = (GetOperation)iterator.next();
         if (operation == null) {
            continue;
         }
         boolean directory = operation.getType() == ItemType.Folder;
         addOperationRefreshPath(target, operation.getSlocal(), directory);
         addOperationRefreshPath(target, operation.getTlocal(), directory);
      }
   }

   private static void addOperationRefreshPath(Collection<FilePath> target, String tfsLocalPath, boolean directory) {
      String localPath = VersionControlPath.localPathFromTfsRepresentation(tfsLocalPath);
      if (localPath != null) {
         target.add(VcsUtil.getFilePath(localPath, directory));
      }
   }

   private static List conflictPaths(Collection operations) {
      if (operations == null || operations.isEmpty()) {
         return Collections.emptyList();
      }
      List result = new ArrayList();
      Set keys = new HashSet();
      Iterator iterator = operations.iterator();
      while(iterator.hasNext()) {
         GetOperation operation = (GetOperation)iterator.next();
         if (operation == null) {
            continue;
         }
         String serverPath = isServerPath(operation.getTitem()) ? operation.getTitem() : operation.getSitem();
         String localPath = operation.getTlocal() != null ? operation.getTlocal() : operation.getSlocal();
         if (!isServerPath(serverPath) || localPath == null) {
            continue;
         }
         boolean directory = operation.getType() == ItemType.Folder;
         FilePath filePath = VersionControlPath.getFilePath(localPath, directory);
         if (filePath == null) {
            continue;
         }
         String key = serverPath.toLowerCase();
         if (keys.add(key)) {
            result.add(new ItemPath(filePath, serverPath));
         }
      }
      return result;
   }

   private static final class UpdateWatchdog implements AutoCloseable {
      private final int rootCount;
      private final long startedNanos;
      private final AtomicBoolean closed = new AtomicBoolean(false);
      private final AtomicReference<String> phase = new AtomicReference<String>("starting");
      private final ScheduledFuture<?> future;

      private UpdateWatchdog(int rootCount) {
         this.rootCount = rootCount;
         this.startedNanos = TfvcHistoryDiagnostics.start();
         this.future = AppExecutorUtil.getAppScheduledExecutorService().scheduleWithFixedDelay(new Runnable() {
            public void run() {
               if (closed.get()) {
                  return;
               }
               TfvcHistoryDiagnostics.warn(LOG, "TFVC Update Project still running: roots="
                   + UpdateWatchdog.this.rootCount
                   + " phase=" + UpdateWatchdog.this.phase.get()
                   + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(UpdateWatchdog.this.startedNanos));
            }
         }, UPDATE_WATCHDOG_INITIAL_DELAY_MS, UPDATE_WATCHDOG_INTERVAL_MS, TimeUnit.MILLISECONDS);
      }

      private void phase(String phase) {
         if (phase != null) {
            this.phase.set(phase);
         }
      }

      public void close() {
         if (this.closed.compareAndSet(false, true)) {
            this.future.cancel(false);
         }
      }

      private String currentPhase() {
         return this.phase.get();
      }
   }

   private static String errorText(@Nullable Throwable error) {
      if (error == null) {
         return "<null>";
      }
      String message = error.getMessage();
      return error.getClass().getSimpleName() + (message == null ? "" : ": " + message);
   }

   // $FF: synthetic method
   private static void $$$reportNull$$$0(int var0) {
      Object[] var10001 = new Object[3];
      switch(var0) {
      case 0:
      default:
         var10001[0] = "vcs";
         break;
      case 1:
         var10001[0] = "contentRoots";
         break;
      case 2:
         var10001[0] = "context";
      }

      var10001[1] = "org/jetbrains/tfsIntegration/core/TFSUpdateEnvironment";
      switch(var0) {
      case 0:
      default:
         var10001[2] = "<init>";
         break;
      case 1:
      case 2:
         var10001[2] = "updateDirectories";
      }

      throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", var10001));
   }

   private static void reportUpdateSessionExceptionsNull() {
      throw new IllegalStateException(String.format("@NotNull method %s.%s must not return null", "org/jetbrains/tfsIntegration/core/TFSUpdateEnvironment$2", "getExceptions"));
   }
}
