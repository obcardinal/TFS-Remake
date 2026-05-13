package org.jetbrains.tfsIntegration.core.revision;

import java.io.IOException;

public class TFSContentStoreFactory {
  public static TFSContentStore create(String serverUri, int itemId, int changeset) throws IOException {
    return new TFSTmpFileStore(serverUri, itemId, changeset);
  }

  public static TFSContentStore find(String serverUri, int itemId, int changeset) throws IOException {
    return TFSTmpFileStore.find(serverUri, itemId, changeset);
  }
}
