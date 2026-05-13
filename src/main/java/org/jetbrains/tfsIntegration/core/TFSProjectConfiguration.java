package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.ServiceManager;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import com.intellij.openapi.project.Project;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.UpdateWorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.version.LatestVersionSpec;

@State(
    name = "TFS",
    storages = {@Storage("$WORKSPACE_FILE$")}
)
public class TFSProjectConfiguration implements PersistentStateComponent<TFSProjectConfiguration.ConfigurationBean> {
  private ConfigurationBean myConfigurationBean = new ConfigurationBean();
  private final Map<WorkspaceInfo, UpdateWorkspaceInfo> myUpdateWorkspaceInfos =
      new HashMap<WorkspaceInfo, UpdateWorkspaceInfo>();

  @Nullable
  public static TFSProjectConfiguration getInstance(@NotNull Project project) {
    if (project == null) {
      throw new IllegalArgumentException("project must not be null");
    }
    return ServiceManager.getService(project, TFSProjectConfiguration.class);
  }

  @NotNull
  @Override
  public ConfigurationBean getState() {
    return myConfigurationBean;
  }

  @Override
  public void loadState(@NotNull ConfigurationBean state) {
    if (state == null) {
      throw new IllegalArgumentException("state must not be null");
    }
    myConfigurationBean = state;
  }

  public UpdateWorkspaceInfo getUpdateWorkspaceInfo(WorkspaceInfo workspace) {
    UpdateWorkspaceInfo info = myUpdateWorkspaceInfos.get(workspace);
    if (info == null) {
      info = new UpdateWorkspaceInfo(LatestVersionSpec.INSTANCE);
      myUpdateWorkspaceInfos.put(workspace, info);
    }
    return info;
  }

  public static class ConfigurationBean {
    public boolean UPDATE_RECURSIVELY = true;
    public List<RestTfvcWorkspaceMapping> REST_CHECKIN_MAPPINGS = new ArrayList<RestTfvcWorkspaceMapping>();
    public List<RestTfvcPendingAddEntry> REST_PENDING_ADDS = new ArrayList<RestTfvcPendingAddEntry>();
    public List<RestTfvcPendingRemoveEntry> REST_PENDING_REMOVES = new ArrayList<RestTfvcPendingRemoveEntry>();
    public List<RestTfvcPendingDeleteEntry> REST_PENDING_DELETES = new ArrayList<RestTfvcPendingDeleteEntry>();
    public List<RestTfvcVerifiedLocalVersionEntry> REST_VERIFIED_LOCAL_VERSIONS = new ArrayList<RestTfvcVerifiedLocalVersionEntry>();
    public List<RestTfvcUpdateBaselineEntry> REST_UPDATE_BASELINES = new ArrayList<RestTfvcUpdateBaselineEntry>();
  }
}
