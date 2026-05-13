package org.jetbrains.tfsIntegration.exceptions;

import java.text.MessageFormat;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;

public class WorkspaceHasNoMappingException extends TfsException {
  private final WorkspaceInfo myWorkspace;

  public WorkspaceHasNoMappingException(@NotNull WorkspaceInfo workspace) {
    if (workspace == null) {
      throw new IllegalArgumentException(
          String.format("Argument for @NotNull parameter '%s' of %s.%s must not be null",
              "workspace",
              "org/jetbrains/tfsIntegration/exceptions/WorkspaceHasNoMappingException",
              "<init>"));
    }
    myWorkspace = workspace;
  }

  @Override
  public String getMessage() {
    return MessageFormat.format(
        "Mappings for workspace ''{0}'' were modified on server. Please review your mapping settings before you continue working.",
        myWorkspace.getName());
  }
}
