package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.util.Pair;
import com.intellij.openapi.vcs.AbstractVcs;
import com.intellij.openapi.vcs.AbstractVcsHelper;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.changes.Change;
import com.intellij.openapi.vcs.changes.ContentRevision;
import com.intellij.openapi.vcs.versionBrowser.CommittedChangeList;
import com.intellij.vcsUtil.VcsUtil;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType_type0;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Changeset;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Item;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemSpec;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.RecursionType;
import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.revision.TFSContentRevision;
import org.jetbrains.tfsIntegration.core.tfs.ChangeTypeMask;
import org.jetbrains.tfsIntegration.core.tfs.ModernTfvcVersionControlServer;
import org.jetbrains.tfsIntegration.core.tfs.RestTfvcExplicitWorkspaceMappingProvider;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlServer;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.Workstation;
import org.jetbrains.tfsIntegration.core.tfs.version.ChangesetVersionSpec;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class TFSChangeList implements CommittedChangeList {
   private static final Logger LOG = Logger.getInstance(TFSChangeList.class);
   public static final boolean IDEADEV_29451_WORKAROUND = true;
   private WorkspaceInfo myWorkspace;
   private final TFSVcs myVcs;
   private int myRevisionNumber;
   private String myAuthor;
   private Date myDate;
   @NotNull
   private String myComment;
   private List myCachedChanges;
   private final Map myModifiedPaths = new HashMap();
   private final Set myAddedPaths = new HashSet();
   private final Map myDeletedPaths = new HashMap();
   private final Map myMovedPaths = new HashMap();
   private final Map myItemIds = new HashMap();
   private final Map myServerPaths = new HashMap();
   private URI myServerUri;
   private String myWorkspaceName;
   private String myWorkspaceOwner;
   private String myClientPath;
   private boolean myChangesSkippedForCachePreload;
   private boolean myTransientSelectedDetailsLoaded;

   public TFSChangeList(TFSVcs vcs, DataInput stream) {
      this.myVcs = vcs;
      this.readFromStream(stream);
   }

   public TFSChangeList(WorkspaceInfo workspace, int revisionNumber, String author, Date date, String comment, TFSVcs vcs) {
      this(workspace, null, revisionNumber, author, date, comment, vcs);
   }

   public TFSChangeList(WorkspaceInfo workspace, String clientPath, int revisionNumber, String author, Date date, String comment, TFSVcs vcs) {
      this.myWorkspace = workspace;
      this.myRevisionNumber = revisionNumber;
      this.myAuthor = author;
      this.myDate = date;
      this.myComment = comment != null ? comment : "";
      this.myVcs = vcs;
      this.myWorkspaceName = this.myWorkspace.getName();
      this.myWorkspaceOwner = this.myWorkspace.getOwnerName();
      this.myServerUri = this.myWorkspace.getServer().getUri();
      this.myClientPath = clientPath;
   }

   public String getCommitterName() {
      return this.myAuthor;
   }

   public Date getCommitDate() {
      return this.myDate;
   }

   public long getNumber() {
      return (long)this.myRevisionNumber;
   }

   @Nullable
   public URI getRestDetailsServerUri() {
      return this.myServerUri;
   }

   @Nullable
   public String getRestDetailsClientPath() {
      return this.myClientPath;
   }

   public int getRestDetailsChangesetId() {
      return this.myRevisionNumber;
   }

   @Nullable
   public String getBranch() {
      return null;
   }

   public AbstractVcs getVcs() {
      return this.myVcs;
   }

   public Collection getChanges() {
      if (isCommittedChangesCachePreload()) {
         if (this.myCachedChanges == null) {
            this.myChangesSkippedForCachePreload = true;
         }
         return Collections.emptyList();
      }
      if (this.myCachedChanges == null) {
         try {
            boolean hadNoChangePathData = this.hasNoChangePathData();
            if (this.myWorkspace == null && (this.myChangesSkippedForCachePreload || this.hasNoChangePathData())) {
               this.restoreWorkspaceFromCache();
            }

            DetailLoadResult detailLoadResult = DetailLoadResult.notAttempted();
            if (this.myWorkspace != null && this.hasNoChangePathData()) {
               detailLoadResult = this.loadChanges();
               if (!detailLoadResult.loaded || detailLoadResult.changedCount > 0 && detailLoadResult.mappedCount == 0) {
                  this.clearChangePathData();
                  this.myChangesSkippedForCachePreload = true;
                  TfvcHistoryDiagnostics.info(LOG, "TFVC Repository selected details retryable empty: changeset="
                     + this.myRevisionNumber
                     + " loaded=" + detailLoadResult.loaded
                     + " totalChanges=" + detailLoadResult.changedCount
                     + " mappedChanges=" + detailLoadResult.mappedCount
                     + " workspaceRestored=" + (this.myWorkspace != null)
                     + " " + TfvcHistoryDiagnostics.pathMarker(this.myClientPath));
                  return Collections.emptyList();
               }
               this.myTransientSelectedDetailsLoaded = hadNoChangePathData;
            } else if (this.myWorkspace == null && this.hasNoChangePathData()) {
               this.myChangesSkippedForCachePreload = true;
               TfvcHistoryDiagnostics.info(LOG, "TFVC Repository selected details workspace missing: changeset="
                  + this.myRevisionNumber + " " + TfvcHistoryDiagnostics.pathMarker(this.myClientPath));
               return Collections.emptyList();
            }
            if (!this.hasNoChangePathData()) {
               this.myChangesSkippedForCachePreload = false;
            }

            this.myCachedChanges = new ArrayList();
            Iterator var1 = this.myAddedPaths.iterator();

            while(var1.hasNext()) {
               FilePath path = (FilePath)var1.next();
               this.myCachedChanges.add(new Change((ContentRevision)null, this.createContentRevision(path, this.myRevisionNumber)));
            }

            var1 = this.myDeletedPaths.entrySet().iterator();

            Entry entry;
            while(var1.hasNext()) {
               entry = (Entry)var1.next();
               this.myCachedChanges.add(new Change(this.createContentRevision((FilePath)entry.getKey(), (Integer)entry.getValue()), (ContentRevision)null));
            }

            var1 = this.myModifiedPaths.entrySet().iterator();

            TFSContentRevision beforeRevision;
            TFSContentRevision afterRevision;
            while(var1.hasNext()) {
               entry = (Entry)var1.next();
               beforeRevision = this.createContentRevision((FilePath)entry.getKey(), (Integer)entry.getValue());
               afterRevision = this.createContentRevision((FilePath)entry.getKey(), this.myRevisionNumber);
               this.myCachedChanges.add(new Change(beforeRevision, afterRevision));
            }

            var1 = this.myMovedPaths.entrySet().iterator();

            while(var1.hasNext()) {
               entry = (Entry)var1.next();
               beforeRevision = this.createContentRevision((FilePath)entry.getKey(), (Integer)((Pair)entry.getValue()).second);
               afterRevision = this.createContentRevision((FilePath)((Pair)entry.getValue()).first, this.myRevisionNumber);
               this.myCachedChanges.add(new Change(beforeRevision, (ContentRevision)null));
               this.myCachedChanges.add(new Change((ContentRevision)null, afterRevision));
            }
         } catch (TfsException var5) {
            AbstractVcsHelper.getInstance(this.myVcs.getProject()).showError(new VcsException(var5.getMessage(), var5), "TFS");
         }
      }

      return this.myCachedChanges;
   }

   void releaseTransientDetailsCache() {
      this.myCachedChanges = null;
      if (this.myTransientSelectedDetailsLoaded) {
         this.clearChangePathData();
         this.myChangesSkippedForCachePreload = true;
         this.myTransientSelectedDetailsLoaded = false;
      }
   }

   static boolean isCommittedChangesCachePreload() {
      return isCommittedChangesCachePreload(Thread.currentThread().getStackTrace());
   }

   static boolean isCommittedChangesCachePreload(StackTraceElement[] trace) {
      if (trace == null) {
         return false;
      }
      for (int i = 0; i < trace.length; ++i) {
         StackTraceElement element = trace[i];
         if ("com.intellij.openapi.vcs.changes.committed.CommittedChangesCache".equals(element.getClassName())
            && "writeChangesInReadAction".equals(element.getMethodName())) {
            return true;
         }
      }
      return false;
   }

   public boolean isModifiable() {
      return true;
   }

   public void setDescription(String newMessage) {
      this.myComment = newMessage;
   }

   @NotNull
   public String getName() {
      String var10000 = this.myComment;
      if (this.myComment == null) {
         $$$reportNull$$$0(0);
      }

      return var10000;
   }

   @NotNull
   public String getComment() {
      String var10000 = this.myComment;
      if (this.myComment == null) {
         $$$reportNull$$$0(1);
      }

      return var10000;
   }

   void writeToStream(DataOutput stream) throws IOException {
      stream.writeUTF(this.myServerUri.toString());
      stream.writeUTF(this.myWorkspaceName);
      stream.writeUTF(this.myWorkspaceOwner != null ? this.myWorkspaceOwner : "");
      stream.writeUTF(this.myClientPath != null ? this.myClientPath : "");
      stream.writeInt(this.myRevisionNumber);
      stream.writeUTF(this.myAuthor);
      stream.writeLong(this.myDate.getTime());
      stream.writeUTF(this.myComment);
      if (this.myTransientSelectedDetailsLoaded) {
         writePathsInts(stream, Collections.emptyMap());
         writePaths(stream, Collections.emptySet());
         writePathsInts(stream, Collections.emptyMap());
         writeMoved(stream, Collections.emptyMap());
         stream.writeBoolean(true);
      } else {
         writePathsInts(stream, this.myModifiedPaths);
         writePaths(stream, this.myAddedPaths);
         writePathsInts(stream, this.myDeletedPaths);
         writeMoved(stream, this.myMovedPaths);
         stream.writeBoolean(this.myChangesSkippedForCachePreload && this.hasNoChangePathData());
      }
   }

   private DetailLoadResult loadChanges() {
      try {
         Changeset changeset = this.queryChangeset();
         com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Change[] var2 = changeset.getChanges().getChange();
         int var3 = var2.length;
         int mappedChanges = 0;

         for(int var4 = 0; var4 < var3; ++var4) {
            com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Change change = var2[var4];
            if (this.processChange(changeset.getCset(), change)) {
               mappedChanges++;
            }
         }
         TfvcHistoryDiagnostics.info(LOG, "TFVC Repository selected details loaded: changeset="
            + this.myRevisionNumber
            + " totalChanges=" + var3
            + " mappedChanges=" + mappedChanges
            + " " + TfvcHistoryDiagnostics.pathMarker(this.myClientPath));
         return DetailLoadResult.loaded(var3, mappedChanges);
      } catch (TfsException var6) {
         AbstractVcsHelper.getInstance(this.myVcs.getProject()).showError(new VcsException(var6.getMessage(), var6), "TFS");
         TfvcHistoryDiagnostics.info(LOG, "TFVC Repository selected details failed: changeset="
            + this.myRevisionNumber
            + " error=" + var6.getClass().getName()
            + " " + TfvcHistoryDiagnostics.pathMarker(this.myClientPath));
         return DetailLoadResult.failed();
      }

   }

   private Changeset queryChangeset() throws TfsException {
      VersionControlServer server = this.myWorkspace.getServer().getVCS();
      if (server instanceof ModernTfvcVersionControlServer && isServerPath(this.myClientPath)) {
         return ((ModernTfvcVersionControlServer)server).queryChangeset(this.myRevisionNumber, this.myClientPath,
            this.myVcs.getProject(), TFSBundle.message("loading.changes"));
      }
      return server.queryChangeset(this.myRevisionNumber, this.myVcs.getProject(), TFSBundle.message("loading.changes"));
   }

   private boolean hasNoChangePathData() {
      return this.myAddedPaths.isEmpty() && this.myDeletedPaths.isEmpty() && this.myModifiedPaths.isEmpty() && this.myMovedPaths.isEmpty();
   }

   private void clearChangePathData() {
      this.myModifiedPaths.clear();
      this.myAddedPaths.clear();
      this.myDeletedPaths.clear();
      this.myMovedPaths.clear();
      this.myItemIds.clear();
      this.myServerPaths.clear();
   }

   private void restoreWorkspaceFromCache() {
      if (this.myWorkspace != null || this.myServerUri == null || this.myWorkspaceName == null) {
         return;
      }

      try {
         this.myWorkspace = Workstation.getInstance().findWorkspaceCached(this.myServerUri, this.myWorkspaceName, this.myWorkspaceOwner);
      } catch (RuntimeException | LinkageError ignored) {
      }
      if (this.myWorkspace == null && isServerPath(this.myClientPath)) {
         RestTfvcExplicitWorkspaceMappingProvider.ExplicitMapping explicitMapping =
            RestTfvcExplicitWorkspaceMappingProvider.findMappingByServerPath(
               this.myVcs.getProject(), this.myServerUri, this.myWorkspaceName, this.myWorkspaceOwner, this.myClientPath);
         if (explicitMapping != null) {
            this.myWorkspace = explicitMapping.getWorkspace();
            TfvcHistoryDiagnostics.info(LOG, "TFVC Repository selected details restored explicit mapping workspace: changeset="
               + this.myRevisionNumber + " " + TfvcHistoryDiagnostics.pathMarker(this.myClientPath));
         }
      }
   }

   private boolean processChange(int changeset, com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Change change) throws TfsException {
      ChangeTypeMask changeType = new ChangeTypeMask(change.getType());
      Item changeItem = change.getItem();
      FilePath localPath = this.myWorkspace.findLocalPathByServerPathCached(changeItem.getItem(), changeItem.getType() == ItemType.Folder);
      if (localPath == null) {
         localPath = this.myWorkspace.findLocalPathByServerPath(changeItem.getItem(), changeItem.getType() == ItemType.Folder, this.getVcs().getProject());
      }
      if (localPath != null) {
         this.recordItemMetadata(localPath, changeItem);
         if (changeType.containsAny(ChangeType_type0.Add, ChangeType_type0.Undelete, ChangeType_type0.Branch)) {
            if (changeType.contains(ChangeType_type0.Add)) {
               TFSVcs.assertTrue(changeType.contains(ChangeType_type0.Encoding));
               if (changeItem.getType() == ItemType.File) {
                  TFSVcs.assertTrue(changeType.contains(ChangeType_type0.Edit));
               } else {
                  TFSVcs.assertTrue(!changeType.contains(ChangeType_type0.Edit));
               }
            }

            TFSVcs.assertTrue(!changeType.contains(ChangeType_type0.Delete));
            this.myAddedPaths.add(localPath);
         } else {
            int previousCs;
            if (changeType.contains(ChangeType_type0.Delete)) {
               TFSVcs.assertTrue(changeType.size() <= 3, "Unexpected change type: " + changeType);
               previousCs = changeItem.getCs() - 1;
               this.myDeletedPaths.put(localPath, previousCs);
            } else if (changeType.contains(ChangeType_type0.Rename)) {
               if (changeItem.getDid() == Integer.MIN_VALUE) {
                  Item item = this.getPreviousVersion(changeItem, changeset);
                  FilePath originalPath = this.myWorkspace.findLocalPathByServerPathCached(item.getItem(), item.getType() == ItemType.Folder);
                  if (originalPath == null) {
                     originalPath = this.myWorkspace.findLocalPathByServerPath(item.getItem(), item.getType() == ItemType.Folder, this.getVcs().getProject());
                  }
                  if (originalPath != null) {
                     this.recordItemMetadata(originalPath, item);
                     this.myMovedPaths.put(originalPath, Pair.create(localPath, item.getCs()));
                  }
               }
            } else if (isModifiedCommittedChange(changeType)) {
               previousCs = changeItem.getCs() - 1;
               this.myModifiedPaths.put(localPath, previousCs);
            } else {
               TFSVcs.error("Unknown change: " + changeType + " for item " + changeItem.getItem());
            }
         }
         return true;
      }
      return false;
   }

   static boolean isModifiedCommittedChange(ChangeTypeMask changeType) {
      return changeType.containsAny(ChangeType_type0.Edit, ChangeType_type0.Merge, ChangeType_type0.Rollback);
   }

   private TFSContentRevision createContentRevision(FilePath path, int changeset) throws TfsException {
      String serverPath = (String)this.myServerPaths.get(path);
      if (serverPath != null && this.myWorkspace != null) {
         TfvcDiffDiagnostics.verbose(LOG, "TFVC diff content revision uses retained server path: changeset=" + changeset
            + " path=" + TfvcDiffDiagnostics.safe(path == null ? null : path.getPresentableUrl()));
         return TFSContentRevision.create(this.myVcs.getProject(), this.myWorkspace, path, serverPath, changeset);
      }
      Integer itemId = (Integer)this.myItemIds.get(path);
      if (itemId != null && this.myWorkspace != null && itemId.intValue() > 0) {
         TfvcDiffDiagnostics.verbose(LOG, "TFVC diff content revision uses item id: changeset=" + changeset
            + " itemId=" + itemId + " path=" + TfvcDiffDiagnostics.safe(path == null ? null : path.getPresentableUrl()));
         return TFSContentRevision.create(this.myVcs.getProject(), this.myWorkspace, path, changeset, itemId.intValue());
      }
      TfvcDiffDiagnostics.verbose(LOG, "TFVC diff content revision uses path mapping: changeset=" + changeset
         + " path=" + TfvcDiffDiagnostics.safe(path == null ? null : path.getPresentableUrl()));
      return TFSContentRevision.create(this.myVcs.getProject(), path, changeset);
   }

   private void recordItemMetadata(FilePath path, Item item) {
      this.recordServerPath(path, item);
      this.recordItemId(path, item);
   }

   private void recordItemId(FilePath path, Item item) {
      if (path == null || item == null || item.getItemid() <= 0) {
         return;
      }
      this.myItemIds.put(path, item.getItemid());
      TfvcDiffDiagnostics.verbose(LOG, "TFVC diff learned item id: itemId=" + item.getItemid()
         + " itemCs=" + item.getCs()
         + " path=" + TfvcDiffDiagnostics.safe(path.getPresentableUrl()));
   }

   private void recordServerPath(FilePath path, Item item) {
      if (path == null || item == null || !isServerPath(item.getItem())) {
         return;
      }
      this.myServerPaths.put(path, item.getItem());
   }

   private static boolean isServerPath(String path) {
      return path != null && path.replace('\\', '/').startsWith("$/");
   }

   private static final class DetailLoadResult {
      private final boolean loaded;
      private final int changedCount;
      private final int mappedCount;

      private DetailLoadResult(boolean loaded, int changedCount, int mappedCount) {
         this.loaded = loaded;
         this.changedCount = changedCount;
         this.mappedCount = mappedCount;
      }

      private static DetailLoadResult loaded(int changedCount, int mappedCount) {
         return new DetailLoadResult(true, changedCount, mappedCount);
      }

      private static DetailLoadResult failed() {
         return new DetailLoadResult(false, 0, 0);
      }

      private static DetailLoadResult notAttempted() {
         return new DetailLoadResult(false, 0, 0);
      }
   }

   private void readFromStream(DataInput stream) {
      try {
         this.myServerUri = new URI(stream.readUTF());
         this.myWorkspaceName = stream.readUTF();
         this.myWorkspaceOwner = stream.readUTF();
         this.myClientPath = stream.readUTF();
         this.myRevisionNumber = stream.readInt();
         this.myAuthor = stream.readUTF();
         this.myDate = new Date(stream.readLong());
         this.myComment = stream.readUTF();
         readPathsInts(stream, this.myModifiedPaths);
         readPaths(stream, this.myAddedPaths);
         readPathsInts(stream, this.myDeletedPaths);
         readMoved(stream, this.myMovedPaths);
         this.myChangesSkippedForCachePreload = stream.readBoolean();
      } catch (IOException var3) {
         AbstractVcsHelper.getInstance(this.myVcs.getProject()).showError(new VcsException(var3), "TFS");
      } catch (URISyntaxException var4) {
         AbstractVcsHelper.getInstance(this.myVcs.getProject()).showError(new VcsException(var4), "TFS");
      }

   }

   private static void writePaths(DataOutput stream, Collection paths) throws IOException {
      stream.writeInt(paths.size());
      Iterator var2 = paths.iterator();

      while(var2.hasNext()) {
         FilePath path = (FilePath)var2.next();
         writePath(stream, path);
      }

   }

   private static void writePathsInts(DataOutput stream, Map paths) throws IOException {
      stream.writeInt(paths.size());
      Iterator var2 = paths.entrySet().iterator();

      while(var2.hasNext()) {
         Entry e = (Entry)var2.next();
         writePath(stream, (FilePath)e.getKey());
         stream.writeInt((Integer)e.getValue());
      }

   }

   private static void writeMoved(DataOutput stream, Map paths) throws IOException {
      stream.writeInt(paths.size());
      Iterator var2 = paths.entrySet().iterator();

      while(var2.hasNext()) {
         Entry e = (Entry)var2.next();
         writePath(stream, (FilePath)e.getKey());
         writePath(stream, (FilePath)((Pair)e.getValue()).first);
         stream.writeInt((Integer)((Pair)e.getValue()).second);
      }

   }

   private static void writePath(DataOutput stream, FilePath path) throws IOException {
      stream.writeUTF(path.getPath());
      stream.writeBoolean(path.isDirectory());
   }

   private static void readPaths(DataInput stream, Collection paths) throws IOException {
      int count = stream.readInt();

      for(int i = 0; i < count; ++i) {
         paths.add(readPath(stream));
      }

   }

   private static void readPathsInts(DataInput stream, Map paths) throws IOException {
      int count = stream.readInt();

      for(int i = 0; i < count; ++i) {
         paths.put(readPath(stream), stream.readInt());
      }

   }

   private static void readMoved(DataInput stream, Map paths) throws IOException {
      int count = stream.readInt();

      for(int i = 0; i < count; ++i) {
         paths.put(readPath(stream), Pair.create(readPath(stream), stream.readInt()));
      }

   }

   private static FilePath readPath(DataInput stream) throws IOException {
      return VcsUtil.getFilePath(stream.readUTF(), stream.readBoolean());
   }

   private Item getPreviousVersion(Item item, int changeset) throws TfsException {
      ItemSpec itemSpec = VersionControlServer.createItemSpec(item.getItem(), item.getDid(), RecursionType.None);
      List shortHistory = this.myWorkspace.getServer().getVCS().queryHistory(this.myWorkspace.getName(), this.myWorkspace.getOwnerName(), itemSpec, (String)null, new ChangesetVersionSpec(changeset), new ChangesetVersionSpec(1), new ChangesetVersionSpec(item.getCs()), 2, this.myVcs.getProject(), TFSBundle.message("loading.history"));
      TFSVcs.assertTrue(shortHistory.size() == 2);
      return ((Changeset)shortHistory.get(1)).getChanges().getChange()[0].getItem();
   }

   public String toString() {
      return this.myComment;
   }

   public boolean equals(Object o) {
      if (this == o) {
         return true;
      } else if (o != null && this.getClass() == o.getClass()) {
         TFSChangeList that = (TFSChangeList)o;
         if (this.myRevisionNumber != that.myRevisionNumber) {
            return false;
         } else {
            label60: {
               if (this.myAuthor != null) {
                  if (this.myAuthor.equals(that.myAuthor)) {
                     break label60;
                  }
               } else if (that.myAuthor == null) {
                  break label60;
               }

               return false;
            }

            if (this.myDate != null) {
               if (!this.myDate.equals(that.myDate)) {
                  return false;
               }
            } else if (that.myDate != null) {
               return false;
            }

            if (this.myServerUri != null) {
               if (!this.myServerUri.equals(that.myServerUri)) {
                  return false;
               }
            } else if (that.myServerUri != null) {
               return false;
            }

            if (this.myWorkspaceName != null) {
               if (!this.myWorkspaceName.equals(that.myWorkspaceName)) {
                  return false;
               }
            } else if (that.myWorkspaceName != null) {
               return false;
            }

            return true;
         }
      } else {
         return false;
      }
   }

   public int hashCode() {
      int result = this.myRevisionNumber;
      result = 31 * result + (this.myAuthor != null ? this.myAuthor.hashCode() : 0);
      result = 31 * result + (this.myDate != null ? this.myDate.hashCode() : 0);
      result = 31 * result + (this.myServerUri != null ? this.myServerUri.hashCode() : 0);
      result = 31 * result + (this.myWorkspaceName != null ? this.myWorkspaceName.hashCode() : 0);
      return result;
   }

   // $FF: synthetic method
   private static void $$$reportNull$$$0(int var0) {
      Object[] var10001 = new Object[]{"org/jetbrains/tfsIntegration/core/TFSChangeList", null};
      switch(var0) {
      case 0:
      default:
         var10001[1] = "getName";
         break;
      case 1:
         var10001[1] = "getComment";
      }

      throw new IllegalStateException(String.format("@NotNull method %s.%s must not return null", var10001));
   }
}
