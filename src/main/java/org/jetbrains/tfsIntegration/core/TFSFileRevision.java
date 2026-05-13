package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.RepositoryLocation;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.history.VcsFileRevision;
import com.intellij.openapi.vcs.history.VcsRevisionNumber.Int;
import java.io.IOException;
import java.net.URI;
import java.util.Date;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.revision.TFSContentRevision;
import org.jetbrains.tfsIntegration.core.tfs.TfsRevisionNumber;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class TFSFileRevision implements VcsFileRevision {
   private final Project myProject;
   private final Date myDate;
   @Nullable
   private byte[] myContent;
   private final String myCommitMessage;
   private final String myAuthor;
   private final int myItemId;
   private final int myChangeset;
   @Nullable
   private final String myServerPath;
   @Nullable
   private final FilePath myLocalPath;
   private final WorkspaceInfo myWorkspace;

   public TFSFileRevision(Project project, WorkspaceInfo workspace, int itemId, @Nullable String serverPath, Date date, String commitMessage, String author, int changeset) {
      this(project, workspace, null, itemId, serverPath, date, commitMessage, author, changeset);
   }

   public TFSFileRevision(Project project, WorkspaceInfo workspace, @Nullable FilePath localPath, int itemId, @Nullable String serverPath, Date date, String commitMessage, String author, int changeset) {
      this.myProject = project;
      this.myWorkspace = workspace;
      this.myLocalPath = localPath;
      this.myDate = date;
      this.myCommitMessage = commitMessage;
      this.myAuthor = author;
      this.myChangeset = changeset;
      this.myItemId = itemId;
      this.myServerPath = serverPath;
   }

   @NotNull
   public Int getRevisionNumber() {
      return new TfsRevisionNumber(this.myChangeset, this.myItemId);
   }

   public String getBranchName() {
      return null;
   }

   public Date getRevisionDate() {
      return this.myDate;
   }

   @Nullable
   public RepositoryLocation getChangedRepositoryPath() {
      return null;
   }

   public String getAuthor() {
      return this.myAuthor;
   }

   public String getCommitMessage() {
      return this.myCommitMessage;
   }

   @Nullable
   public URI getRestDetailsServerUri() {
      return this.myWorkspace != null && this.myWorkspace.getServer() != null ? this.myWorkspace.getServer().getUri() : null;
   }

   @Nullable
   public String getRestDetailsServerPath() {
      return this.myServerPath;
   }

   public int getRestDetailsChangesetId() {
      return this.myChangeset;
   }

   @Nullable
   public FilePath getRestDetailsLocalPath() {
      return this.myLocalPath;
   }

   @Nullable
   public TFSChangeList createCommittedChangeList(TFSVcs vcs) {
      if (this.myWorkspace == null || this.myChangeset <= 0 || vcs == null) {
         return null;
      }
      return new TFSChangeList(
          this.myWorkspace,
          this.myServerPath,
          this.myChangeset,
          this.myAuthor,
          this.myDate,
          this.myCommitMessage,
          vcs);
   }

   public byte[] loadContent() throws IOException, VcsException {
      return this.myContent = this.createContentRevision().getContentAsBytes();
   }

   @Nullable
   public byte[] getContent() throws IOException, VcsException {
      return this.myContent;
   }

   public TFSContentRevision createContentRevision() throws VcsException {
      try {
         if (this.myLocalPath != null) {
            if (this.myItemId > 0) {
               return TFSContentRevision.create(this.myProject, this.myWorkspace, this.myLocalPath, this.myChangeset, this.myItemId);
            }
            if (this.myServerPath != null) {
               if (this.myWorkspace == null) {
                  throw new TfsException("Cannot get revision content without a valid TFVC workspace for server path lookup.");
               }
               return TFSContentRevision.create(this.myProject, this.myWorkspace, this.myLocalPath, this.myServerPath, this.myChangeset);
            }
         }
         if (this.myItemId > 0) {
            return TFSContentRevision.create(this.myProject, this.myWorkspace, this.myChangeset, this.myItemId);
         }
         throw new TfsException("Cannot get revision content without a valid TFVC item id or server path.");
      } catch (TfsException var2) {
         throw new VcsException("Cannot get revision content", var2);
      }
   }
}
