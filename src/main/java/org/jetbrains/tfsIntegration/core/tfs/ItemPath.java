package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.vcs.FilePath;
import org.jetbrains.annotations.NotNull;

public class ItemPath {
  @NotNull
  private final FilePath myLocalPath;
  private final String myServerPath;

  public ItemPath(@NotNull FilePath localPath, String serverPath) {
    if (localPath == null) {
      throw new IllegalArgumentException("localPath must not be null");
    }
    myLocalPath = localPath;
    myServerPath = serverPath;
  }

  @NotNull
  public FilePath getLocalPath() {
    return myLocalPath;
  }

  public String getServerPath() {
    return myServerPath;
  }

  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    ItemPath itemPath = (ItemPath)o;
    return FileUtil.pathsEqual(getLocalPath().getPath(), itemPath.getLocalPath().getPath());
  }

  public int hashCode() {
    return getLocalPath().hashCode();
  }

  public String toString() {
    return "local: " + getLocalPath() + ", server: " + getServerPath();
  }
}
