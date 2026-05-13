package org.jetbrains.tfsIntegration.core.revision;

import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.util.io.StreamUtil;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class TFSTmpFileStore implements TFSContentStore {
  private static final String TMP_FILE_NAME = "idea_tfs";

  private static String myTfsTmpDir;

  private final File myTmpFile;

  public static TFSContentStore find(String serverUri, int itemId, int changeset) throws IOException {
    File tmpFile = new File(createTmpFileName(serverUri, itemId, changeset));
    return tmpFile.exists() ? new TFSTmpFileStore(tmpFile) : null;
  }

  TFSTmpFileStore(String serverUri, int itemId, int changeset) throws IOException {
    myTmpFile = new File(createTmpFileName(serverUri, itemId, changeset));
    myTmpFile.deleteOnExit();
  }

  TFSTmpFileStore(File tmpFile) {
    myTmpFile = tmpFile;
  }

  private static String createTmpFileName(String serverUri, int itemId, int changeset) throws IOException {
    return getTfsTmpDir() + File.separator + serverUri.hashCode() + "_" + itemId + "." + changeset;
  }

  private static String getTfsTmpDir() throws IOException {
    if (myTfsTmpDir == null) {
      File tmpDir = FileUtil.createTempFile(TMP_FILE_NAME, "");
      tmpDir.delete();
      tmpDir.mkdir();
      tmpDir.deleteOnExit();
      myTfsTmpDir = tmpDir.getAbsolutePath();
    }
    return myTfsTmpDir;
  }

  public void saveContent(TfsFileUtil.ContentWriter contentWriter) throws TfsException, IOException {
    File parent = myTmpFile.getParentFile();
    File tmpFile = File.createTempFile(myTmpFile.getName(), ".download", parent);
    boolean moved = false;
    try {
      TfsFileUtil.setFileContent(tmpFile, contentWriter);
      try {
        Files.move(tmpFile.toPath(), myTmpFile.toPath(),
            StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (AtomicMoveNotSupportedException ignored) {
        Files.move(tmpFile.toPath(), myTmpFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
      }
      moved = true;
    } finally {
      if (!moved) {
        tmpFile.delete();
      }
    }
  }

  public byte[] loadContent() throws IOException {
    InputStream inputStream = null;
    try {
      inputStream = new FileInputStream(myTmpFile);
      byte[] content = StreamUtil.loadFromStream(inputStream);
      if (content == null) {
        reportNullLoadContent();
      }
      return content;
    } finally {
      if (inputStream != null) {
        inputStream.close();
      }
    }
  }

  private static void reportNullLoadContent() {
    throw new IllegalStateException(
        String.format("@NotNull method %s.%s must not return null",
            "org/jetbrains/tfsIntegration/core/revision/TFSTmpFileStore",
            "loadContent"));
  }
}
