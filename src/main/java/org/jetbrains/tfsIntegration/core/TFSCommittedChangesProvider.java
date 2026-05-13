package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.application.Application;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Pair;
import com.intellij.openapi.vcs.AbstractVcsHelper;
import com.intellij.openapi.vcs.CachingCommittedChangesProvider;
import com.intellij.openapi.vcs.ChangeListColumn;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.RepositoryLocation;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.ChangeListColumn.ChangeListNumberColumn;
import com.intellij.openapi.vcs.actions.VcsContextFactory.SERVICE;
import com.intellij.openapi.vcs.changes.committed.DecoratorManager;
import com.intellij.openapi.vcs.changes.committed.VcsCommittedListsZipper;
import com.intellij.openapi.vcs.changes.committed.VcsCommittedViewAuxiliary;
import com.intellij.openapi.vcs.history.VcsRevisionNumber;
import com.intellij.openapi.vcs.versionBrowser.ChangeBrowserSettings;
import com.intellij.openapi.vcs.versionBrowser.ChangesBrowserSettingsEditor;
import com.intellij.openapi.vcs.versionBrowser.CommittedChangeList;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.util.AsynchConsumer;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Changeset;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ExtendedItem;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemSpec;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.RecursionType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.VersionSpec;
import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.actions.RestEditChangesetCommentAction;
import org.jetbrains.tfsIntegration.core.tfs.TfsRevisionNumber;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;
import org.jetbrains.tfsIntegration.core.tfs.ModernTfvcVersionControlServer;
import org.jetbrains.tfsIntegration.core.tfs.RestTfvcExplicitWorkspaceMappingProvider;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlServer;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkstationHelper;
import org.jetbrains.tfsIntegration.core.tfs.version.ChangesetVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.version.DateVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.version.LatestVersionSpec;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.actions.RestApplyRollbackChangesetLocallyAction;
import org.jetbrains.tfsIntegration.actions.RestRollbackChangesetAction;
import org.jetbrains.tfsIntegration.actions.RestCommittedChangesetDetailsAction;
import org.jetbrains.tfsIntegration.ui.TFSVersionFilterComponent;

public class TFSCommittedChangesProvider implements CachingCommittedChangesProvider {
   private static final Logger LOG = Logger.getInstance(TFSCommittedChangesProvider.class);
   static final int DEFAULT_REPOSITORY_QUERY_LIMIT = 100;
   static final int MAX_REPOSITORY_QUERY_LIMIT = 5000;
   static final String REPOSITORY_QUERY_LIMIT_PROPERTY = "tfvc.repository.history.max";

   private final Project myProject;
   private final TFSVcs myVcs;

   public TFSCommittedChangesProvider(TFSVcs vcs, Project project) {
      this.myProject = project;
      this.myVcs = vcs;
   }

   public TFSCommittedChangesProvider(Project project) {
      this.myProject = project;
      this.myVcs = TFSVcs.getInstance(this.myProject);
   }

   public ChangesBrowserSettingsEditor createFilterUI(boolean showDateFilter) {
      return new TFSVersionFilterComponent(showDateFilter);
   }

   @Nullable
   public VcsCommittedListsZipper getZipper() {
      return null;
   }

   public RepositoryLocation getLocationFor(FilePath root) {
      if (!isRepositoryRefreshSafe()) {
         return null;
      }
      final HashMap pathsByWorkspaces = new HashMap();

      try {
         if (RestTfvcExplicitWorkspaceMappingProvider.intersectsActiveConfiguredMapping(this.myProject, root, true)) {
            RestTfvcExplicitWorkspaceMappingProvider.processProjectMappings(this.myProject, Collections.singletonList(root), true, new WorkstationHelper.VoidProcessDelegate() {
               public void executeRequest(WorkspaceInfo workspace, List paths) {
                  pathsByWorkspaces.put(workspace, TfsUtil.getLocalPaths(paths));
               }
            });
         } else {
            WorkstationHelper.processByCachedWorkspaces(Collections.singletonList(root), true, this.myProject, new WorkstationHelper.VoidProcessDelegate() {
               public void executeRequest(WorkspaceInfo workspace, List paths) {
                  pathsByWorkspaces.put(workspace, TfsUtil.getLocalPaths(paths));
               }
            });
         }
         if (!pathsByWorkspaces.isEmpty()) {
            return new TFSRepositoryLocation(pathsByWorkspaces);
         }
      } catch (TfsException var4) {
         AbstractVcsHelper.getInstance(this.myProject).showError(new VcsException(var4.getMessage(), var4), "TFS");
      } catch (ProcessCanceledException var5) {
         throw var5;
      }

      return null;
   }

   public Pair getOneList(VirtualFile file, VcsRevisionNumber number) throws VcsException {
      ChangeBrowserSettings settings = this.createDefaultSettings();
      settings.USE_CHANGE_AFTER_FILTER = true;
      settings.USE_CHANGE_BEFORE_FILTER = true;
      settings.CHANGE_BEFORE = settings.CHANGE_AFTER = String.valueOf(((TfsRevisionNumber)number).getValue());
      FilePath filePath = SERVICE.getInstance().createFilePathOn(file);
      List list = this.getCommittedChanges(settings, this.getLocationFor(filePath), 1);
      return list.size() == 1 ? Pair.create(list.get(0), filePath) : null;
   }

   public RepositoryLocation getForNonLocal(VirtualFile file) {
      return null;
   }

   public boolean supportsIncomingChanges() {
      return false;
   }

   public void loadCommittedChanges(ChangeBrowserSettings settings, RepositoryLocation location, int maxCount, AsynchConsumer consumer) throws VcsException {
      long started = TfvcHistoryDiagnostics.start();
      int workspaceCount = 0;
      int rootCount = 0;
      int extendedItemCount = 0;
      int historyQueryCount = 0;
      int consumedCount = 0;
      int effectiveLimit = effectiveCommittedHistoryMaxCount(maxCount);
      if (!isRepositoryRefreshSafe()) {
         consumer.finished();
         TfvcHistoryDiagnostics.info(LOG, "TFVC committed history skipped: reason=projectNotSafe elapsedMs="
            + TfvcHistoryDiagnostics.elapsedMillis(started));
         return;
      }

      VersionSpec versionFrom = new ChangesetVersionSpec(1);
      if (settings.getChangeAfterFilter() != null) {
         int changesetFrom = settings.getChangeAfterFilter().intValue();
         if (settings.STRICTLY_AFTER && changesetFrom < Integer.MAX_VALUE) {
            changesetFrom++;
         }
         versionFrom = new ChangesetVersionSpec(changesetFrom);
      }

      if (settings.getDateAfterFilter() != null) {
         versionFrom = new DateVersionSpec(settings.getDateAfterFilter());
      }

      VersionSpec versionTo = LatestVersionSpec.INSTANCE;
      if (settings.getChangeBeforeFilter() != null) {
         versionTo = new ChangesetVersionSpec(settings.getChangeBeforeFilter().intValue());
      }

      if (settings.getDateBeforeFilter() != null) {
         versionTo = new DateVersionSpec(settings.getDateBeforeFilter());
      }

      TFSRepositoryLocation tfsRepositoryLocation = (TFSRepositoryLocation)location;

      try {
         int remainingChanges = effectiveLimit;
         Iterator var8 = tfsRepositoryLocation.getPathsByWorkspaces().entrySet().iterator();

         label148:
         while(var8.hasNext()) {
            if (!isRepositoryRefreshSafe()) {
               break;
            }
            Entry entry = (Entry)var8.next();
            WorkspaceInfo workspace = (WorkspaceInfo)entry.getKey();
            List localPaths = restHistoryCapablePaths(workspace, (List)entry.getValue());
            if (localPaths.isEmpty()) {
               continue;
            }
            workspaceCount++;
            rootCount += localPaths.size();
            Map extendedItems = workspace.getExtendedItems(localPaths, this.myProject, TFSBundle.message("loading.items"));
            extendedItemCount += extendedItems.size();
            Iterator var12 = extendedItems.entrySet().iterator();

            while(true) {
               if (!isRepositoryRefreshSafe()) {
                  break label148;
               }
               Entry localPath2ExtendedItem;
               ExtendedItem extendedItem;
               Integer itemLatestVersion;
               ChangesetVersionSpec changesetVersionTo;
               do {
                  do {
                     if (!var12.hasNext()) {
                        continue label148;
                     }

                     localPath2ExtendedItem = (Entry)var12.next();
                     extendedItem = (ExtendedItem)localPath2ExtendedItem.getValue();
                  } while(extendedItem == null);

                  itemLatestVersion = this.getLatestChangesetBound(workspace, settings.getUserFilter(), versionFrom, versionTo, extendedItem);
                  if (itemLatestVersion == null || !(versionFrom instanceof ChangesetVersionSpec)) {
                     break;
                  }

                  changesetVersionTo = (ChangesetVersionSpec)versionFrom;
               } while(changesetVersionTo.getChangeSetId() > itemLatestVersion.intValue());

               VersionSpec itemVersionTo = versionTo;
               if (itemLatestVersion != null && itemVersionTo instanceof ChangesetVersionSpec) {
                  changesetVersionTo = (ChangesetVersionSpec)itemVersionTo;
                  if (changesetVersionTo.getChangeSetId() > itemLatestVersion.intValue()) {
                     itemVersionTo = new ChangesetVersionSpec(itemLatestVersion.intValue());
                  }
               }

               VersionSpec itemVersion = LatestVersionSpec.INSTANCE;
               RecursionType recursionType = ((FilePath)localPath2ExtendedItem.getKey()).isDirectory() ? RecursionType.Full : null;
               ItemSpec itemSpec = VersionControlServer.createItemSpec(extendedItem.getSitem(), recursionType);
               if (!isRestHistoryAvailable(workspace, extendedItem.getSitem())) {
                  continue;
               }
               historyQueryCount++;
               List changeSets = workspace.getServer().getVCS().queryHistory(workspace.getName(), workspace.getOwnerName(), itemSpec, settings.getUserFilter(), itemVersion, (VersionSpec)versionFrom, (VersionSpec)itemVersionTo, remainingChanges, this.myProject, TFSBundle.message("loading.history"));
               Iterator var20 = changeSets.iterator();

               while(var20.hasNext()) {
                  if (!isRepositoryRefreshSafe()) {
                     break label148;
                  }
                  Changeset changeset = (Changeset)var20.next();
                  TFSChangeList newList = new TFSChangeList(workspace, extendedItem.getSitem(), changeset.getCset(), changeset.getOwner(), changeset.getDate().getTime(), changeset.getComment(), this.myVcs);
                  consumer.consume(newList);
                  consumedCount++;
                  --remainingChanges;
                  if (remainingChanges <= 0) {
                     break label148;
                  }
               }
            }
         }
      } catch (TfsException var26) {
         TfvcHistoryDiagnostics.info(LOG, "TFVC committed history failed: error=" + var26.getClass().getName()
            + " workspaces=" + workspaceCount
            + " roots=" + rootCount
            + " extendedItems=" + extendedItemCount
            + " historyQueries=" + historyQueryCount
            + " consumed=" + consumedCount
            + " limit=" + effectiveLimit
            + " incomingRefresh=false"
            + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
         throw new VcsException(var26);
      } finally {
         TfvcHistoryDiagnostics.info(LOG, "TFVC committed history completed: workspaces=" + workspaceCount
            + " roots=" + rootCount
            + " extendedItems=" + extendedItemCount
            + " historyQueries=" + historyQueryCount
            + " consumed=" + consumedCount
            + " limit=" + effectiveLimit
            + " incomingRefresh=false"
            + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
         consumer.finished();
      }

   }

   private List restHistoryCapablePaths(WorkspaceInfo workspace, List localPaths) {
      if (workspace == null || localPaths == null || localPaths.isEmpty()) {
         return Collections.emptyList();
      }
      List result = new ArrayList();
      for (Object pathObject : localPaths) {
         if (!(pathObject instanceof FilePath)) {
            continue;
         }
         FilePath localPath = (FilePath)pathObject;
         if (isRestHistoryAvailableForLocalPath(workspace, localPath)) {
            result.add(localPath);
         }
      }
      return result;
   }

   private boolean isRestHistoryAvailableForLocalPath(WorkspaceInfo workspace, FilePath localPath) {
      if (workspace == null || localPath == null) {
         return false;
      }
      Collection serverPaths = workspace.findServerPathsByLocalPathCached(localPath, true);
      for (Object serverPathObject : serverPaths) {
         if (isRestHistoryAvailable(workspace, serverPathObject == null ? null : serverPathObject.toString())) {
            return true;
         }
      }
      return false;
   }

   private boolean isRestHistoryAvailable(WorkspaceInfo workspace, String serverPath) {
      if (workspace == null || workspace.getServer() == null || serverPath == null || !serverPath.replace('\\', '/').startsWith("$/")) {
         return false;
      }
      VersionControlServer vcs = workspace.getServer().getVCS();
      return vcs instanceof ModernTfvcVersionControlServer
          && ((ModernTfvcVersionControlServer)vcs).canUseRestForPath(serverPath);
   }

   static int effectiveCommittedHistoryMaxCount(int maxCount) {
      return effectiveHistoryMaxCount(maxCount, configuredRepositoryHistoryLimit());
   }

   private static int effectiveHistoryMaxCount(int maxCount, int configured) {
      if (maxCount > 0) {
         return Math.min(maxCount, configured);
      }
      return configured;
   }

   private static int configuredRepositoryHistoryLimit() {
      int configured = Integer.getInteger(REPOSITORY_QUERY_LIMIT_PROPERTY, DEFAULT_REPOSITORY_QUERY_LIMIT);
      if (configured <= 0) {
         return DEFAULT_REPOSITORY_QUERY_LIMIT;
      }
      return Math.min(configured, MAX_REPOSITORY_QUERY_LIMIT);
   }

   public List getCommittedChanges(ChangeBrowserSettings settings, RepositoryLocation location, int maxCount) throws VcsException {
      final List result = new ArrayList();
      this.loadCommittedChanges(settings, location, maxCount, new AsynchConsumer() {
         public void finished() {
         }

         public void consume(Object committedChangeList) {
            result.add((TFSChangeList)committedChangeList);
         }
      });
      return result;
   }

   @Nullable
   private Integer getLatestChangesetBound(WorkspaceInfo workspace,
                                           String user,
                                           VersionSpec versionFrom,
                                           VersionSpec versionTo,
                                           ExtendedItem extendedItem) throws TfsException {
      if (!needsLatestChangesetBound(versionFrom, versionTo)) {
         return null;
      }
      return Integer.valueOf(getLatestChangesetId(workspace, user, extendedItem));
   }

   private static boolean needsLatestChangesetBound(VersionSpec versionFrom, VersionSpec versionTo) {
      if (versionFrom instanceof ChangesetVersionSpec
          && ((ChangesetVersionSpec)versionFrom).getChangeSetId() > 1) {
         return true;
      }
      return versionTo instanceof ChangesetVersionSpec;
   }

   private int getLatestChangesetId(WorkspaceInfo workspace, String user, ExtendedItem extendedItem) throws TfsException {
      if (extendedItem.getType() == ItemType.File) {
         return extendedItem.getLatest();
      } else {
         VersionSpec itemVersion = LatestVersionSpec.INSTANCE;
         VersionSpec versionFrom = new ChangesetVersionSpec(1);
         VersionSpec versionTo = LatestVersionSpec.INSTANCE;
         ItemSpec itemSpec = VersionControlServer.createItemSpec(extendedItem.getSitem(), RecursionType.Full);
         List changeSets = workspace.getServer().getVCS().queryHistory(workspace.getName(), workspace.getOwnerName(), itemSpec, user, itemVersion, versionFrom, versionTo, 1, this.myProject, TFSBundle.message("loading.history"));
         return ((Changeset)changeSets.get(0)).getCset();
      }
   }

   public ChangeListColumn[] getColumns() {
      return new ChangeListColumn[]{new ChangeListNumberColumn("Revision"), ChangeListColumn.NAME, ChangeListColumn.DATE, ChangeListColumn.DESCRIPTION};
   }

   public int getFormatVersion() {
      return 5;
   }

   public void writeChangeList(DataOutput stream, CommittedChangeList list) throws IOException {
      ((TFSChangeList)list).writeToStream(stream);
   }

   public TFSChangeList readChangeList(RepositoryLocation location, DataInput stream) {
      return new TFSChangeList(this.myVcs, stream);
   }

   public boolean isMaxCountSupported() {
      return true;
   }

   public Collection getIncomingFiles(RepositoryLocation location) {
      return null;
   }

   public boolean refreshCacheByNumber() {
      return true;
   }

   public String getChangelistTitle() {
      return "Changelist";
   }

   public boolean isChangeLocallyAvailable(FilePath filePath, @Nullable VcsRevisionNumber localRevision, VcsRevisionNumber changeRevision, TFSChangeList changeList) {
      return localRevision != null && localRevision.compareTo(changeRevision) >= 0;
   }

   public boolean refreshIncomingWithCommitted() {
      return false;
   }

   private boolean isRepositoryRefreshSafe() {
      Application application = ApplicationManager.getApplication();
      return application != null
          && !application.isDisposed()
          && !application.isDisposeInProgress()
          && (this.myProject == null || !this.myProject.isDisposed());
   }

   public int getUnlimitedCountValue() {
      return 0;
   }

   @Nullable
	   public VcsCommittedViewAuxiliary createActions(DecoratorManager manager, RepositoryLocation location) {
	      List<AnAction> actions = new ArrayList<AnAction>();
	      actions.add(new RestCommittedChangesetDetailsAction());
	      actions.add(new RestEditChangesetCommentAction());
	      actions.add(new RestApplyRollbackChangesetLocallyAction());
	      actions.add(new RestRollbackChangesetAction());
	      RepositoryCommittedChangesAutoLoader autoLoader = RepositoryCommittedChangesAutoLoader.install(this.myProject, this, manager, location);
      return new VcsCommittedViewAuxiliary(actions, autoLoader::dispose, actions);
   }
}
