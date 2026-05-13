package org.jetbrains.tfsIntegration.core.revision;

import java.io.IOException;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public interface TFSContentStore {
  void saveContent(TfsFileUtil.ContentWriter contentWriter) throws TfsException, IOException;

  byte[] loadContent() throws TfsException, IOException;
}
