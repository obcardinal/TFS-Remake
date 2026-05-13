package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Pair;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsConfiguration;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.history.DiffFromHistoryHandler;
import com.intellij.openapi.vcs.history.HistoryAsTreeProvider;
import com.intellij.openapi.vcs.history.VcsAbstractHistorySession;
import com.intellij.openapi.vcs.history.VcsAppendableHistorySessionPartner;
import com.intellij.openapi.vcs.history.VcsDependentHistoryComponents;
import com.intellij.openapi.vcs.history.VcsFileRevision;
import com.intellij.openapi.vcs.history.VcsHistoryProvider;
import com.intellij.openapi.vcs.history.VcsHistorySession;
import com.intellij.openapi.vcs.history.VcsRevisionNumber;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.util.ui.ColumnInfo;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType_type0;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Changeset;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.DeletedState;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ExtendedItem;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Item;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.LockLevel;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import javax.swing.JComponent;
import org.jetbrains.annotations.NonNls;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.ModernTfvcVersionControlServer;
import org.jetbrains.tfsIntegration.core.tfs.RestTfvcExplicitWorkspaceMappingProvider;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlPath;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlServer;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.version.ChangesetVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.version.LatestVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.version.VersionSpecBase;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.ui.RestFileHistoryUiCustomization;

public class TFSHistoryProvider implements VcsHistoryProvider {
   private static final Logger LOG = Logger.getInstance(TFSHistoryProvider.class);
   static final int DEFAULT_HISTORY_QUERY_LIMIT = 100;
   static final int MAX_FILE_HISTORY_QUERY_LIMIT = 1000;
   static final int MAX_DIRECTORY_HISTORY_QUERY_LIMIT = 250;
   @NotNull
   private final Project myProject;

   public TFSHistoryProvider(@NotNull Project project) {
      if (project == null) {
         $$$reportNull$$$0(0);
      }

      this.myProject = project;
   }

   public VcsDependentHistoryComponents getUICustomization(VcsHistorySession session, JComponent forShortcutRegistration) {
      return new RestFileHistoryUiCustomization(this.myProject).createComponents();
   }

   public AnAction[] getAdditionalActions(Runnable refresher) {
      return new AnAction[0];
   }

   public boolean isDateOmittable() {
      return false;
   }

   @Nullable
   @NonNls
   public String getHelpId() {
      return null;
   }

   @Nullable
   public VcsHistorySession createSessionFor(FilePath filePath) throws VcsException {
      long started = TfvcHistoryDiagnostics.start();
      try {
         VcsHistorySession explicitMappingSession = createExplicitMappingSessionFor(filePath, started);
         if (explicitMappingSession != null) {
            return explicitMappingSession;
         }
         Pair workspaceAndItem = TfsUtil.getWorkspaceAndExtendedItem(filePath, this.myProject, TFSBundle.message("loading.item"));
         if (workspaceAndItem != null && workspaceAndItem.second != null) {
            List revisions = getRevisions(this.myProject, filePath, ((ExtendedItem)workspaceAndItem.second).getSitem(), filePath.isDirectory(), (WorkspaceInfo)workspaceAndItem.first, LatestVersionSpec.INSTANCE);
            TfvcHistoryDiagnostics.info(LOG, "TFVC file history session loaded: revisions=" + revisions.size()
               + " directory=" + filePath.isDirectory()
               + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started)
               + " " + TfvcHistoryDiagnostics.pathMarker(((ExtendedItem)workspaceAndItem.second).getSitem()));
            return revisions.isEmpty() ? createEmptySession() : createSession(workspaceAndItem, revisions);
         } else {
            TfvcHistoryDiagnostics.info(LOG, "TFVC file history session skipped: missing workspace item elapsedMs="
               + TfvcHistoryDiagnostics.elapsedMillis(started));
            return createEmptySession();
         }
      } catch (TfsException var4) {
         TfvcHistoryDiagnostics.info(LOG, "TFVC file history session failed: error=" + var4.getClass().getName()
            + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
         throw new VcsException(var4);
      }
   }

   @Nullable
   private VcsHistorySession createExplicitMappingSessionFor(FilePath filePath, long started) throws TfsException {
      RestTfvcExplicitWorkspaceMappingProvider.ExplicitMapping explicitMapping =
         RestTfvcExplicitWorkspaceMappingProvider.findAnnotationMapping(this.myProject, filePath, false);
      if (explicitMapping == null) {
         return null;
      }
      WorkspaceInfo workspace = explicitMapping.getWorkspace();
      String serverPath = explicitMapping.getServerPath();
      if (!canUseModernRest(workspace, serverPath)) {
         TfvcHistoryDiagnostics.info(LOG, "TFVC file history explicit mapping skipped: REST unavailable elapsedMs="
            + TfvcHistoryDiagnostics.elapsedMillis(started)
            + " " + TfvcHistoryDiagnostics.pathMarker(serverPath));
         return null;
      }
      ExtendedItem currentItem = queryExplicitMappingItem(workspace, explicitMapping.getLocalPath(), serverPath);
      if (currentItem == null) {
         TfvcHistoryDiagnostics.info(LOG, "TFVC file history explicit mapping skipped: missing REST item elapsedMs="
            + TfvcHistoryDiagnostics.elapsedMillis(started)
            + " " + TfvcHistoryDiagnostics.pathMarker(serverPath));
         return createEmptySession();
      }
      List revisions = getRevisions(this.myProject, explicitMapping.getLocalPath(), serverPath, filePath.isDirectory(),
         workspace, LatestVersionSpec.INSTANCE);
      TfvcHistoryDiagnostics.info(LOG, "TFVC file history session loaded: revisions=" + revisions.size()
         + " directory=" + filePath.isDirectory()
         + " explicitMapping=true"
         + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started)
         + " " + TfvcHistoryDiagnostics.pathMarker(serverPath));
      return revisions.isEmpty() ? createEmptySession() : createSession(Pair.create(workspace, currentItem), revisions);
   }

   private static boolean canUseModernRest(WorkspaceInfo workspace, String serverPath) {
      VersionControlServer vcs = workspace == null || workspace.getServer() == null ? null : workspace.getServer().getVCS();
      return vcs instanceof ModernTfvcVersionControlServer
         && ((ModernTfvcVersionControlServer)vcs).canUseRestForPath(serverPath);
   }

   @Nullable
   private ExtendedItem queryExplicitMappingItem(WorkspaceInfo workspace, FilePath localPath, String serverPath) throws TfsException {
      Item item = workspace.getServer().getVCS().queryItem(workspace.getName(), workspace.getOwnerName(), serverPath,
         LatestVersionSpec.INSTANCE, DeletedState.Any, false, this.myProject, TFSBundle.message("loading.item"));
      return item == null ? null : toExtendedItem(item, localPath, serverPath);
   }

   private static ExtendedItem toExtendedItem(Item source, FilePath localPath, String fallbackServerPath) {
      ExtendedItem result = new ExtendedItem();
      int version = source.getCs();
      result.setLver(version > 0 ? version : Integer.MIN_VALUE);
      result.setLatest(version > 0 ? version : Integer.MIN_VALUE);
      result.setDid(source.getDid());
      result.setType(source.getType());
      result.setEnc(source.getEnc());
      result.setItemid(source.getItemid());
      result.setLocal(VersionControlPath.toTfsRepresentation(localPath));
      String serverPath = source.getItem() != null ? source.getItem() : fallbackServerPath;
      result.setSitem(serverPath);
      result.setTitem(serverPath);
      result.setChg(noneChange());
      result.setLock(LockLevel.None);
      result.setDate(source.getDate());
      return result;
   }

   private static ChangeType noneChange() {
      ChangeType changeType = new ChangeType();
      changeType.setChangeType_type0(new ChangeType_type0[] { ChangeType_type0.None });
      return changeType;
   }

   private static VcsAbstractHistorySession createSession(final Pair workspaceAndItem, List revisions) {
      return new VcsAbstractHistorySession(revisions) {
         public VcsRevisionNumber calcCurrentRevisionNumber() {
            return TfsUtil.getCurrentRevisionNumber((ExtendedItem)workspaceAndItem.second);
         }

         public HistoryAsTreeProvider getHistoryAsTreeProvider() {
            return null;
         }

         public VcsHistorySession copy() {
            return TFSHistoryProvider.createSession(workspaceAndItem, this.getRevisionList());
         }

         public boolean isContentAvailable(VcsFileRevision revision) {
            return ((ExtendedItem)workspaceAndItem.second).getType() == ItemType.File;
         }
      };
   }

   private static VcsAbstractHistorySession createEmptySession() {
      return new VcsAbstractHistorySession(new ArrayList()) {
         public VcsRevisionNumber calcCurrentRevisionNumber() {
            return VcsRevisionNumber.NULL;
         }

         public HistoryAsTreeProvider getHistoryAsTreeProvider() {
            return null;
         }

         public VcsHistorySession copy() {
            return createEmptySession();
         }

         public boolean isContentAvailable(VcsFileRevision revision) {
            return false;
         }
      };
   }

   public void reportAppendableHistory(FilePath path, VcsAppendableHistorySessionPartner partner) throws VcsException {
      try {
         VcsHistorySession session = this.createSessionFor(path);
         partner.reportCreatedEmptySession(session instanceof VcsAbstractHistorySession
            ? (VcsAbstractHistorySession)session
            : createEmptySession());
      } catch (VcsException e) {
         partner.reportException(e);
      } finally {
         partner.finished();
      }
   }

   public static List getRevisions(Project project, String serverPath, boolean isDirectory, WorkspaceInfo workspace, VersionSpecBase versionTo) throws TfsException {
      return getRevisions(project, null, serverPath, isDirectory, workspace, versionTo);
   }

   public static List getRevisions(Project project, @Nullable FilePath localPath, String serverPath, boolean isDirectory, WorkspaceInfo workspace, VersionSpecBase versionTo) throws TfsException {
      long started = TfvcHistoryDiagnostics.start();
      VcsConfiguration vcsConfiguration = VcsConfiguration.getInstance(project);
      int requestedMaxCount = vcsConfiguration.LIMIT_HISTORY ? vcsConfiguration.MAXIMUM_HISTORY_ROWS : DEFAULT_HISTORY_QUERY_LIMIT;
      int maxCount = effectiveHistoryMaxCount(isDirectory, requestedMaxCount);
      long queryStarted = TfvcHistoryDiagnostics.start();
      List changesets = workspace.getServer().getVCS().queryHistory(workspace, serverPath, isDirectory, (String)null, new ChangesetVersionSpec(1), versionTo, project, TFSBundle.message("loading.item"), maxCount);
      long queryMs = TfvcHistoryDiagnostics.elapsedMillis(queryStarted);
      List revisions = new ArrayList(changesets.size());
      Iterator var9 = changesets.iterator();

      while(var9.hasNext()) {
         Changeset changeset = (Changeset)var9.next();
         Item item = changeset.getChanges().getChange()[0].getItem();
         revisions.add(new TFSFileRevision(project, workspace, localPath, item.getItemid(), serverPath, changeset.getDate().getTime(), changeset.getComment(), changeset.getOwner(), changeset.getCset()));
      }

      TfvcHistoryDiagnostics.info(LOG, "TFVC history revisions loaded: changesets=" + changesets.size()
         + " revisions=" + revisions.size()
         + " directory=" + isDirectory
         + " maxCount=" + maxCount
         + " queryMs=" + queryMs
         + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started)
         + " " + TfvcHistoryDiagnostics.pathMarker(serverPath));
      return revisions;
   }

   static int effectiveHistoryMaxCount(boolean isDirectory, int requestedMaxCount) {
      int defaultLimit = DEFAULT_HISTORY_QUERY_LIMIT;
      int maxLimit = isDirectory ? MAX_DIRECTORY_HISTORY_QUERY_LIMIT : MAX_FILE_HISTORY_QUERY_LIMIT;
      int requested = requestedMaxCount > 0 ? requestedMaxCount : defaultLimit;
      return Math.min(requested, maxLimit);
   }

   public boolean supportsHistoryForDirectories() {
      return true;
   }

   public DiffFromHistoryHandler getHistoryDiffHandler() {
      return null;
   }

   public boolean canShowHistoryFor(@NotNull VirtualFile file) {
      if (file == null) {
         $$$reportNull$$$0(1);
      }

      return true;
   }

   // $FF: synthetic method
   private static void $$$reportNull$$$0(int var0) {
      Object[] var10001 = new Object[3];
      switch(var0) {
      case 0:
      default:
         var10001[0] = "project";
         break;
      case 1:
         var10001[0] = "file";
      }

      var10001[1] = "org/jetbrains/tfsIntegration/core/TFSHistoryProvider";
      switch(var0) {
      case 0:
      default:
         var10001[2] = "<init>";
         break;
      case 1:
         var10001[2] = "canShowHistoryFor";
      }

      throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", var10001));
   }
}
