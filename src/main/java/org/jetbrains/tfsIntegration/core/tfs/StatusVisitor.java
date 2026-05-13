package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.openapi.vcs.FilePath;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public interface StatusVisitor {
  void unversioned(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus)
      throws TfsException;

  void deleted(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus);

  void checkedOutForEdit(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus)
      throws TfsException;

  void scheduledForAddition(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus);

  void scheduledForDeletion(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus);

  void outOfDate(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus)
      throws TfsException;

  void upToDate(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus)
      throws TfsException;

  void renamed(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus)
      throws TfsException;

  void renamedCheckedOut(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus)
      throws TfsException;

  void undeleted(@NotNull FilePath localPath, boolean localItemExists, @NotNull ServerStatus serverStatus)
      throws TfsException;
}
