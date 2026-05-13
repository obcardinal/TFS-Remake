package org.jetbrains.tfsIntegration.core.tfs.labels;

import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Item;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.VersionSpec;
import org.jetbrains.annotations.NotNull;

public class ItemAndVersion {
  private final Item myItem;
  private final VersionSpec myVersionSpec;

  public ItemAndVersion(@NotNull Item item, @NotNull VersionSpec versionSpec) {
    if (item == null) {
      throw new IllegalArgumentException(
          "Argument for @NotNull parameter 'item' of org/jetbrains/tfsIntegration/core/tfs/labels/ItemAndVersion.<init> must not be null");
    }
    if (versionSpec == null) {
      throw new IllegalArgumentException(
          "Argument for @NotNull parameter 'versionSpec' of org/jetbrains/tfsIntegration/core/tfs/labels/ItemAndVersion.<init> must not be null");
    }
    myItem = item;
    myVersionSpec = versionSpec;
  }

  public Item getItem() {
    return myItem;
  }

  public VersionSpec getVersionSpec() {
    return myVersionSpec;
  }

  public String getServerPath() {
    return myItem.getItem();
  }

  public boolean isDirectory() {
    return myItem.getType() == ItemType.Folder;
  }
}
