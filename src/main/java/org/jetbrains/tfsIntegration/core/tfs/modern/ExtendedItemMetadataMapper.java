package org.jetbrains.tfsIntegration.core.tfs.modern;

import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType_type0;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ExtendedItem;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.LockLevel;
import java.util.Locale;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;

public final class ExtendedItemMetadataMapper {
  public static final int UNKNOWN_INT = Integer.MIN_VALUE;

  private ExtendedItemMetadataMapper() {
  }

  public static ExtendedItem toExtendedItem(TfvcItem source, String localTfsPath, int localVersion) {
    if (source == null) {
      return null;
    }
    ExtendedItem item = new ExtendedItem();
    item.setLocal(localTfsPath);
    item.setLver(localVersion);
    item.setChg(noneChange());
    item.setLock(LockLevel.None);
    applyServerMetadata(item, source, true);
    return item;
  }

  public static ExtendedItem mergeServerMetadata(ExtendedItem target, TfvcItem source) {
    if (target == null) {
      return toExtendedItem(source, null, UNKNOWN_INT);
    }
    if (source == null) {
      return target;
    }
    applyServerMetadata(target, source, false);
    return target;
  }

  public static String key(String serverPath) {
    return serverPath == null ? null : serverPath.replace('\\', '/').toLowerCase(Locale.ROOT);
  }

  public static boolean hasLocalPendingState(ExtendedItem item) {
    if (item == null || item.getChg() == null || item.getChg().getChangeType_type0() == null) {
      return false;
    }
    ChangeType_type0[] values = item.getChg().getChangeType_type0();
    for (int i = 0; i < values.length; i++) {
      ChangeType_type0 value = values[i];
      if (value != null && value != ChangeType_type0.None && value != ChangeType_type0.Lock) {
        return true;
      }
    }
    return false;
  }

  private static void applyServerMetadata(ExtendedItem target, TfvcItem source, boolean replacePaths) {
    if (source.getItemId() != null) {
      target.setItemid(source.getItemId().intValue());
    } else if (target.getItemid() == 0) {
      target.setItemid(UNKNOWN_INT);
    }
    if (replacePaths) {
      target.setDid(UNKNOWN_INT);
    }
    if (replacePaths || source.getVersion() > 0) {
      target.setLatest(source.getVersion() > 0 ? source.getVersion() : UNKNOWN_INT);
    }
    target.setType(source.isFolder() ? ItemType.Folder : ItemType.File);
    if (replacePaths || source.getEncoding() != null) {
      target.setEnc(source.getEncoding() == null ? UNKNOWN_INT : source.getEncoding().intValue());
    }

    if (replacePaths || target.getSitem() == null) {
      target.setSitem(source.getPath());
    }
    if (replacePaths || target.getTitem() == null) {
      target.setTitem(source.getPath());
    }
  }

  private static ChangeType noneChange() {
    ChangeType changeType = new ChangeType();
    changeType.setChangeType_type0(new ChangeType_type0[] { ChangeType_type0.None });
    return changeType;
  }
}
