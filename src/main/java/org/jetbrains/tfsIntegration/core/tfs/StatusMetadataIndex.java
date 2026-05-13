package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.util.text.StringUtil;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ExtendedItem;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.PendingChange;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

final class StatusMetadataIndex {
  private final Map pendingChangesByLocalFile;
  private final Map extendedItemsByLocalFile;
  private final Map extendedItemsByServerPath;
  private final Map remainingExtendedItemsByItemId;

  StatusMetadataIndex(Map pendingChangesByItemId, Map extendedItemsByItemId) {
    this.remainingExtendedItemsByItemId = extendedItemsByItemId;
    this.pendingChangesByLocalFile = new HashMap(hashMapCapacity(pendingChangesByItemId.size()));
    this.extendedItemsByLocalFile = new HashMap(hashMapCapacity(extendedItemsByItemId.size()));
    this.extendedItemsByServerPath = new HashMap(hashMapCapacity(extendedItemsByItemId.size()));
    indexPendingChanges(pendingChangesByItemId);
    indexExtendedItems(extendedItemsByItemId);
  }

  PendingChange findPendingChange(FilePath localPath) {
    if (pendingChangesByLocalFile.isEmpty()) {
      return null;
    }
    return (PendingChange) pendingChangesByLocalFile.get(localFileKey(localPath));
  }

  ExtendedItem removeExtendedItemFor(PendingChange pendingChange) {
    ExtendedItem item = (ExtendedItem) remainingExtendedItemsByItemId.remove(pendingChange.getItemid());
    removeFromLocalIndex(item);
    return item;
  }

  ExtendedItem removeExtendedItem(FilePath localPath) {
    ExtendedItem item = (ExtendedItem) extendedItemsByLocalFile.remove(localFileKey(localPath));
    if (item != null) {
      remainingExtendedItemsByItemId.remove(item.getItemid());
      removeFromServerIndex(item);
    }
    return item;
  }

  ExtendedItem removeExtendedItemByServerPath(String serverPath) {
    String key = serverPathKey(serverPath);
    if (key == null) {
      return null;
    }
    ExtendedItem item = (ExtendedItem) extendedItemsByServerPath.remove(key);
    if (item != null) {
      remainingExtendedItemsByItemId.remove(item.getItemid());
      removeFromLocalIndex(item);
    }
    return item;
  }

  Collection remainingExtendedItems() {
    return remainingExtendedItemsByItemId.values();
  }

  private void indexPendingChanges(Map pendingChangesByItemId) {
    for (Object value : pendingChangesByItemId.values()) {
      PendingChange pendingChange = (PendingChange) value;
      String localKey = localFileKey(pendingChange.getLocal());
      if (localKey != null && !pendingChangesByLocalFile.containsKey(localKey)) {
        pendingChangesByLocalFile.put(localKey, pendingChange);
      }
    }
  }

  private void indexExtendedItems(Map extendedItemsByItemId) {
    for (Object value : extendedItemsByItemId.values()) {
      ExtendedItem item = (ExtendedItem) value;
      String localKey = localFileKey(item.getLocal());
      if (localKey != null && !extendedItemsByLocalFile.containsKey(localKey)) {
        extendedItemsByLocalFile.put(localKey, item);
      }
      indexServerPath(item.getTitem(), item);
      if (!sameRawServerPath(item.getTitem(), item.getSitem())) {
        indexServerPath(item.getSitem(), item);
      }
    }
  }

  private void removeFromLocalIndex(ExtendedItem item) {
    if (item == null) {
      return;
    }
    String localKey = localFileKey(item.getLocal());
    if (localKey != null && extendedItemsByLocalFile.get(localKey) == item) {
      extendedItemsByLocalFile.remove(localKey);
    }
  }

  private void removeFromServerIndex(ExtendedItem item) {
    if (item == null) {
      return;
    }
    removeFromServerIndex(item.getTitem(), item);
    if (!sameRawServerPath(item.getTitem(), item.getSitem())) {
      removeFromServerIndex(item.getSitem(), item);
    }
  }

  private void removeFromServerIndex(String serverPath, ExtendedItem item) {
    String key = serverPathKey(serverPath);
    if (key != null && extendedItemsByServerPath.get(key) == item) {
      extendedItemsByServerPath.remove(key);
    }
  }

  private void indexServerPath(String serverPath, ExtendedItem item) {
    String key = serverPathKey(serverPath);
    if (key != null && !extendedItemsByServerPath.containsKey(key)) {
      extendedItemsByServerPath.put(key, item);
    }
  }

  private static String localFileKey(FilePath localPath) {
    if (localPath == null) {
      return null;
    }
    return localPathKey(localPath.getPath());
  }

  private static String localFileKey(String tfsLocalPath) {
    String localPath = VersionControlPath.localPathFromTfsRepresentation(tfsLocalPath);
    return localPath == null ? null : localPathKey(localPath);
  }

  private static String localPathKey(String localPath) {
    return FileUtil.toSystemIndependentName(localPath).toLowerCase(java.util.Locale.ROOT);
  }

  private static boolean sameRawServerPath(String left, String right) {
    return left == null ? right == null : right != null && left.equalsIgnoreCase(right);
  }

  private static int hashMapCapacity(int expectedSize) {
    return Math.max(16, expectedSize < 3 ? expectedSize + 1 : expectedSize * 4 / 3 + 1);
  }

  private static String serverPathKey(String serverPath) {
    if (StringUtil.isEmptyOrSpaces(serverPath)) {
      return null;
    }
    String normalized = serverPath.trim().replace('\\', '/');
    while (normalized.length() > 2 && normalized.endsWith("/")) {
      normalized = normalized.substring(0, normalized.length() - 1);
    }
    return normalized.startsWith("$/") ? normalized.toLowerCase(java.util.Locale.ROOT) : null;
  }
}
