package org.jetbrains.tfsIntegration.core.tfs.locks;

import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ExtendedItem;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.LockLevel;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlPath;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;

import java.util.Comparator;

public class LockItemModel {
  public static final Comparator<LockItemModel> LOCK_ITEM_PARENT_FIRST = (o1, o2) ->
    VersionControlPath.compareParentToChild(
      o1.getExtendedItem().getSitem(),
      o1.getExtendedItem().getType() == ItemType.Folder,
      o2.getExtendedItem().getSitem(),
      o2.getExtendedItem().getType() == ItemType.Folder);

  private final ExtendedItem myExtendedItem;
  private final WorkspaceInfo myWorkspace;
  private Boolean mySelectionStatus;

  public LockItemModel(@NotNull ExtendedItem item, @NotNull WorkspaceInfo workspace) {
    if (item == null) {
      throw new IllegalArgumentException("Argument for @NotNull parameter 'item' of org/jetbrains/tfsIntegration/core/tfs/locks/LockItemModel.<init> must not be null");
    }
    if (workspace == null) {
      throw new IllegalArgumentException("Argument for @NotNull parameter 'workspace' of org/jetbrains/tfsIntegration/core/tfs/locks/LockItemModel.<init> must not be null");
    }
    myExtendedItem = item;
    myWorkspace = workspace;
    mySelectionStatus = canBeLocked() || canBeUnlocked() ? Boolean.FALSE : null;
  }

  @NotNull
  public ExtendedItem getExtendedItem() {
    return myExtendedItem;
  }

  @NotNull
  public WorkspaceInfo getWorkspace() {
    return myWorkspace;
  }

  @Nullable
  public Boolean getSelectionStatus() {
    return mySelectionStatus;
  }

  public void setSelectionStatus(@NotNull Boolean selectionStatus) {
    if (selectionStatus == null) {
      throw new IllegalArgumentException("Argument for @NotNull parameter 'selectionStatus' of org/jetbrains/tfsIntegration/core/tfs/locks/LockItemModel.setSelectionStatus must not be null");
    }
    if (mySelectionStatus == null) {
      throw new IllegalArgumentException("State of items locked by another user cannot be changed.");
    }
    mySelectionStatus = selectionStatus;
  }

  @Nullable
  public String getLockOwner() {
    String owner = myExtendedItem.getLowner();
    return owner != null ? TfsUtil.getNameWithoutDomain(owner) : null;
  }

  public boolean canBeLocked() {
    LockLevel lock = myExtendedItem.getLock();
    return lock == null || lock == LockLevel.None;
  }

  public boolean canBeUnlocked() {
    return myWorkspace.isWorkspaceOwner(myExtendedItem.getLowner());
  }
}
