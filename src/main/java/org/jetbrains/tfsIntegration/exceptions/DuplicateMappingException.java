package org.jetbrains.tfsIntegration.exceptions;

import com.intellij.openapi.vcs.FilePath;
import java.text.MessageFormat;

public class DuplicateMappingException extends TfsException {
  private final FilePath myLocalPath;

  public DuplicateMappingException(FilePath localPath) {
    myLocalPath = localPath;
  }

  @Override
  public String getMessage() {
    return MessageFormat.format(
        "Local path ''{0}'' is mapped in different workspaces. Please review your mappings.",
        myLocalPath.getPresentableUrl());
  }
}
