package org.jetbrains.tfsIntegration.exceptions;

import java.net.URI;
import java.text.MessageFormat;

public class DuplicateServerInstanceIdException extends TfsException {
  private final URI myExistingServerUri;

  public DuplicateServerInstanceIdException(URI existingServerUri) {
    myExistingServerUri = existingServerUri;
  }

  @Override
  public String getMessage() {
    return MessageFormat.format(
        "Duplicate server instance. You are probably using an alias to the server ''{0}''",
        myExistingServerUri);
  }
}
