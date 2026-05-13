package org.jetbrains.tfsIntegration.core.revision;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.changes.ByteBackedContentRevision;
import com.intellij.openapi.vcs.history.VcsRevisionNumber;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.DeletedState;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Item;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.text.MessageFormat;
import java.util.Collection;
import java.util.Collections;
import org.jetbrains.annotations.NonNls;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.TFSBundle;
import org.jetbrains.tfsIntegration.core.TfvcDiffDiagnostics;
import org.jetbrains.tfsIntegration.core.TFSVcs;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.core.tfs.RestTfvcExplicitWorkspaceMappingProvider;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.core.tfs.TfsRevisionNumber;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.Workstation;
import org.jetbrains.tfsIntegration.core.tfs.version.ChangesetVersionSpec;
import org.jetbrains.tfsIntegration.exceptions.OperationFailedException;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.tfvc.TfvcEncoding;

public abstract class TFSContentRevision implements ByteBackedContentRevision {
   private static final int UNKNOWN_ENCODING = Integer.MIN_VALUE;
   private static final Logger LOG = Logger.getInstance(TFSContentRevision.class);
   private final Project myProject;
   private final ServerInfo myServer;
   @Nullable
   private byte[] myContent;
   private int myContentEncoding = UNKNOWN_ENCODING;

   protected TFSContentRevision(Project project, ServerInfo server) {
      this.myProject = project;
      this.myServer = server;
   }

   @Nullable
   protected abstract Item getItem() throws TfsException;

   protected abstract int getItemId() throws TfsException;

   protected abstract int getChangeset() throws TfsException;

   public static TFSContentRevision create(Project project, @NotNull WorkspaceInfo workspace, final int changeset, final int itemId) throws TfsException {
      if (workspace == null) {
         $$$reportNull$$$0(0);
      }

	      final Item item = workspace.getServer().getVCS().queryItemById(itemId, changeset, true, project, TFSBundle.message("loading.item"));
	      final FilePath localPath;
	      if (item != null) {
	         FilePath cachedLocalPath = workspace.findLocalPathByServerPathCached(item.getItem(), item.getType() == ItemType.Folder);
	         localPath = cachedLocalPath != null
	            ? cachedLocalPath
	            : workspace.findLocalPathByServerPath(item.getItem(), item.getType() == ItemType.Folder, project);
	         if (localPath == null) {
	            throw new TfsException(TFSBundle.message("no.mapping.for.0", item.getItem()));
	         }
      } else {
         localPath = null;
      }

      return new TFSContentRevision(project, workspace.getServer()) {
         @Nullable
         protected Item getItem() {
            return item;
         }

         protected int getItemId() {
            return itemId;
         }

         protected int getChangeset() throws TfsException {
            return changeset;
         }

         @NotNull
         public FilePath getFile() {
            FilePath var10000 = localPath;
            if (localPath == null) {
               reportAnonymousNotNull("org/jetbrains/tfsIntegration/core/revision/TFSContentRevision$1", "getFile");
            }

            return var10000;
         }

         @NotNull
         public VcsRevisionNumber getRevisionNumber() {
            return new TfsRevisionNumber(changeset, itemId);
         }

      };
   }

   public static TFSContentRevision create(final Project project, @NotNull final WorkspaceInfo workspace, @NotNull final FilePath localPath, final int changeset, final int itemId) {
      if (workspace == null) {
         $$$reportNull$$$0(1);
      }

      if (localPath == null) {
         $$$reportNull$$$0(2);
      }

      return new TFSContentRevision(project, workspace.getServer()) {
         @Nullable
         protected Item getItem() throws TfsException {
            return workspace.getServer().getVCS().queryItemById(itemId, changeset, true, project, TFSBundle.message("loading.item"));
         }

         protected int getItemId() {
            return itemId;
         }

         protected int getChangeset() {
            return changeset;
         }

         @NotNull
         public FilePath getFile() {
            FilePath var10000 = localPath;
            if (localPath == null) {
               reportAnonymousNotNull("org/jetbrains/tfsIntegration/core/revision/TFSContentRevision$2", "getFile");
            }

            return var10000;
         }

         @NotNull
         public VcsRevisionNumber getRevisionNumber() {
            return new TfsRevisionNumber(changeset, itemId);
         }

      };
   }

   public static TFSContentRevision create(final Project project, @NotNull final WorkspaceInfo workspace, @NotNull final FilePath localPath, @NotNull final String serverPath, final int changeset) {
      if (workspace == null) {
         $$$reportNull$$$0(1);
      }

      if (localPath == null) {
         $$$reportNull$$$0(2);
      }

      if (serverPath == null) {
         $$$reportNull$$$0(4);
      }

      return new TFSContentRevision(project, workspace.getServer()) {
         @Nullable
         private Item myItem;

         @Nullable
         protected Item getItem() throws TfsException {
            if (this.myItem == null) {
               this.myItem = workspace.getServer().getVCS().queryItem(workspace.getName(), workspace.getOwnerName(), serverPath, new ChangesetVersionSpec(changeset), DeletedState.Any, true, project, TFSBundle.message("loading.item"));
            }

            return this.myItem;
         }

         protected int getItemId() throws TfsException {
            return cacheItemId(this.getItem(), serverPath);
         }

         protected int getChangeset() throws TfsException {
            Item item = this.getItem();
            return item != null && item.getCs() > 0 ? item.getCs() : changeset;
         }

         @NotNull
         public FilePath getFile() {
            FilePath var10000 = localPath;
            if (localPath == null) {
               reportAnonymousNotNull("org/jetbrains/tfsIntegration/core/revision/TFSContentRevision$3", "getFile");
            }

            return var10000;
         }

         @NotNull
         public VcsRevisionNumber getRevisionNumber() {
            return new TfsRevisionNumber(changeset, syntheticItemId(serverPath));
         }
      };
   }

   public static TFSContentRevision create(final Project project, @NotNull final FilePath localPath, final int changeset) throws TfsException {
      if (localPath == null) {
         $$$reportNull$$$0(3);
      }

      Collection workspaces;
      TfsException workspaceLookupException = null;
      try {
         workspaces = Workstation.getInstance().findWorkspaces(localPath, false, project);
      } catch (ProcessCanceledException e) {
         throw e;
      } catch (TfsException e) {
         workspaces = Collections.emptyList();
         workspaceLookupException = e;
      } catch (RuntimeException e) {
         workspaces = Collections.emptyList();
      } catch (LinkageError e) {
         workspaces = Collections.emptyList();
      }
      if (workspaces.isEmpty()) {
         RestTfvcExplicitWorkspaceMappingProvider.ExplicitMapping explicitMapping =
             RestTfvcExplicitWorkspaceMappingProvider.findMapping(project, localPath, false);
         if (explicitMapping != null) {
            return create(project, explicitMapping.getWorkspace(), explicitMapping.getLocalPath(), explicitMapping.getServerPath(), changeset);
         }
         if (workspaceLookupException != null) {
            throw workspaceLookupException;
         }
         throw new OperationFailedException("Cannot find mapping for item " + localPath.getPresentableUrl());
      } else {
         final WorkspaceInfo workspace = (WorkspaceInfo)workspaces.iterator().next();
         return new TFSContentRevision(project, workspace.getServer()) {
            @Nullable
            private Item myItem;

            @Nullable
            protected Item getItem() throws TfsException {
               if (this.myItem == null) {
                  String serverPath = findServerPath(workspace, localPath, project);
                  this.myItem = workspace.getServer().getVCS().queryItem(workspace.getName(), workspace.getOwnerName(), serverPath, new ChangesetVersionSpec(changeset), DeletedState.Any, true, project, TFSBundle.message("loading.item"));
               }

               return this.myItem;
            }

            protected int getItemId() throws TfsException {
               Item item = this.getItem();
               return item != null ? item.getItemid() : Integer.MIN_VALUE;
            }

            protected int getChangeset() throws TfsException {
               Item item = this.getItem();
               return item != null ? item.getCs() : Integer.MIN_VALUE;
            }

            @NotNull
            public VcsRevisionNumber getRevisionNumber() {
               return new TfsRevisionNumber(changeset);
            }

            @NotNull
            public FilePath getFile() {
               FilePath var10000 = localPath;
               if (localPath == null) {
                  reportAnonymousNotNull("org/jetbrains/tfsIntegration/core/revision/TFSContentRevision$3", "getFile");
               }

               return var10000;
            }
         };
      }
   }

   private static String findServerPath(WorkspaceInfo workspace, FilePath localPath, Project project) throws TfsException {
      Collection serverPaths = workspace.findServerPathsByLocalPath(localPath, false, project);
      String serverPath = firstValue(serverPaths);
      if (!isServerPath(serverPath)) {
         throw new OperationFailedException("Cannot find mapping for item " + localPath.getPresentableUrl());
      }
      return serverPath;
   }

   private static String firstValue(Collection values) {
      if (values == null || values.isEmpty()) {
         return null;
      }
      Object value = values.iterator().next();
      return value == null ? null : value.toString();
   }

   private static boolean isServerPath(String path) {
      return path != null && path.replace('\\', '/').startsWith("$/");
   }

   private static int cacheItemId(@Nullable Item item, String serverPath) {
      return item != null && item.getItemid() > 0 ? item.getItemid() : syntheticItemId(serverPath);
   }

   private static int syntheticItemId(String serverPath) {
      int hash = serverPath == null ? 1 : serverPath.hashCode();
      if (hash == Integer.MIN_VALUE) {
         hash = 1;
      }
      hash = Math.abs(hash);
      if (hash == 0) {
         hash = 1;
      }
      return -hash;
   }

   @Nullable
   public String getContent() throws VcsException {
      return new String(this.getContentAsBytes(), this.getContentCharset());
   }

   @Nullable
   public byte[] getContentAsBytes() throws VcsException {
      if (this.myContent == null) {
         try {
            this.myContent = this.loadContent();
         } catch (TfsException var2) {
            throw new VcsException(var2);
         } catch (IOException var3) {
            throw new VcsException(var3);
         }
      }

      return this.myContent;
   }

   @Nullable
   public byte[] getCachedContentAsBytes() {
      if (this.myContent != null) {
         return this.myContent;
      }
      try {
         int itemId = this.getItemId();
         int changeset = this.getChangeset();
         TFSContentStore store = TFSContentStoreFactory.find(this.myServer.getUri().toASCIIString(), itemId, changeset);
         if (store == null) {
            return null;
         }
         this.myContent = store.loadContent();
         return this.myContent;
      } catch (ProcessCanceledException e) {
         throw e;
      } catch (TfsException e) {
         return null;
      } catch (IOException e) {
         return null;
      } catch (RuntimeException e) {
         return null;
      }
   }

   @Nullable
   public byte[] getCachedOrSmallContentAsBytes(long maxDownloadBytes) {
      byte[] cached = this.getCachedContentAsBytes();
      if (cached != null) {
         return cached;
      }
      if (maxDownloadBytes < 0L) {
         return null;
      }
      try {
         int itemId = this.getItemId();
         int changeset = this.getChangeset();
         Item item = this.getItem();
         if (item == null || item.getType() == ItemType.Folder || item.getLen() > maxDownloadBytes) {
            return null;
         }
         this.rememberContentEncoding(item);
         TFSContentStore store = TFSContentStoreFactory.create(this.myServer.getUri().toASCIIString(), itemId, changeset);
         this.saveItemContent(store, item);
         this.myContent = store.loadContent();
         return this.myContent;
      } catch (ProcessCanceledException e) {
         throw e;
      } catch (TfsException e) {
         return null;
      } catch (IOException e) {
         return null;
      } catch (RuntimeException e) {
         return null;
      }
   }

   @Nullable
   private byte[] loadContent() throws TfsException, IOException {
      int itemId = this.getItemId();
      int changeset = this.getChangeset();
      TFSContentStore store = TFSContentStoreFactory.find(this.myServer.getUri().toASCIIString(), itemId, changeset);
      if (store == null) {
         Item item = this.getItem();
         if (item == null) {
            TfvcDiffDiagnostics.info(LOG, "TFVC diff content item not found: changeset=" + changeset
               + " itemId=" + itemId
               + " file=" + TfvcDiffDiagnostics.safe(this.getFile().getPresentableUrl()));
            return null;
         }
         this.rememberContentEncoding(item);

         store = TFSContentStoreFactory.create(this.myServer.getUri().toASCIIString(), itemId, changeset);
         this.saveItemContent(store, item);
      } else {
         byte[] cached = store.loadContent();
         if (cached.length != 0) {
            TfvcDiffDiagnostics.info(LOG, "TFVC diff content cache hit: changeset=" + changeset
               + " itemId=" + itemId + " bytes=" + cached.length);
            return cached;
         }
         Item item = this.getItem();
         if (!expectsNonEmptyContent(item)) {
            TfvcDiffDiagnostics.info(LOG, "TFVC diff content cache hit empty: changeset=" + changeset
               + " itemId=" + itemId);
            return cached;
         }
         TfvcDiffDiagnostics.info(LOG, "TFVC diff content cache was empty for non-empty item; retrying download: changeset="
            + changeset + " itemId=" + itemId + " expectedBytes=" + item.getLen());
         this.rememberContentEncoding(item);
         this.saveItemContent(store, item);
      }

      return store.loadContent();
   }

   private Charset getContentCharset() throws VcsException {
      int encoding = this.myContentEncoding;
      if (encoding == UNKNOWN_ENCODING) {
         try {
            Item item = this.getItem();
            if (item != null) {
               encoding = item.getEnc();
               this.rememberContentEncoding(item);
            }
         } catch (TfsException e) {
            throw new VcsException(e);
         }
      }
      Charset charset = charsetForTfvcEncoding(encoding);
      return charset == null ? this.getFile().getCharset(this.myProject) : charset;
   }

   private void rememberContentEncoding(@Nullable Item item) {
      if (item != null && item.getEnc() > 0) {
         this.myContentEncoding = item.getEnc();
      }
   }

   static Charset charsetForTfvcEncoding(int encoding) {
      return TfvcEncoding.charsetForCodePage(encoding);
   }

   private void saveItemContent(TFSContentStore store, Item item) throws TfsException, IOException {
      final String downloadUrl;
      if (item.getType() == ItemType.Folder) {
         downloadUrl = MessageFormat.format("''{0}'' refers to a folder", this.getFile().getPresentableUrl());
         throw new OperationFailedException(downloadUrl);
      }

      downloadUrl = item.getDurl();
      TFSVcs.assertTrue(downloadUrl != null, "Item without download URL: " + item.getItem());
      store.saveContent(new TfsFileUtil.ContentWriter() {
         public void write(OutputStream outputStream) throws TfsException {
            TFSContentRevision.this.myServer.getVCS().downloadItem(TFSContentRevision.this.myProject, downloadUrl, outputStream, TFSBundle.message("downloading.0", TFSContentRevision.this.getFile().getName()));
         }
      });
   }

   private static boolean expectsNonEmptyContent(@Nullable Item item) {
      return item != null && item.getType() != ItemType.Folder && item.getLen() > 0;
   }

   @NonNls
   public String toString() {
      return "TFSContentRevision [file=" + this.getFile() + ", revision=" + ((TfsRevisionNumber)this.getRevisionNumber()).getValue() + "]";
   }

   private static void reportAnonymousNotNull(String className, String methodName) {
      throw new IllegalStateException(String.format("@NotNull method %s.%s must not return null", className, methodName));
   }

   // $FF: synthetic method
   private static void $$$reportNull$$$0(int var0) {
      Object[] var10001 = new Object[3];
      switch(var0) {
      case 0:
      case 1:
      default:
         var10001[0] = "workspace";
         break;
      case 2:
      case 3:
         var10001[0] = "localPath";
         break;
      case 4:
         var10001[0] = "serverPath";
      }

      var10001[1] = "org/jetbrains/tfsIntegration/core/revision/TFSContentRevision";
      var10001[2] = "create";
      throw new IllegalArgumentException(String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null", var10001));
   }
}
