package org.jetbrains.tfsIntegration.core.tfs;

import org.jetbrains.tfsIntegration.core.tfs.version.VersionSpecBase;

public class UpdateWorkspaceInfo {
  private VersionSpecBase myVersion;

  public UpdateWorkspaceInfo(VersionSpecBase version) {
    myVersion = version;
  }

  public VersionSpecBase getVersion() {
    return myVersion;
  }

  public void setVersion(VersionSpecBase version) {
    myVersion = version;
  }
}
