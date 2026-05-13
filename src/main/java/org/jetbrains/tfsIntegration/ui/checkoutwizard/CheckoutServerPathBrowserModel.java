package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerUiModel;

public final class CheckoutServerPathBrowserModel {
  private final TfsServerUiModel server;
  private final CheckoutServerPathBrowserService service;
  private final Map<String, CheckoutServerPathListResult> cache =
      new HashMap<String, CheckoutServerPathListResult>();
  private String selectedPath;
  private CheckoutServerPathListResult lastResult;

  public CheckoutServerPathBrowserModel(TfsServerUiModel server, CheckoutServerPathBrowserService service) {
    this.server = server;
    this.service = service;
  }

  public synchronized CheckoutServerPathListResult loadChildren(String serverPath) {
    String normalizedPath = CheckoutServerPathEntry.normalize(serverPath);
    CheckoutServerPathListResult cached = cache.get(normalizedPath);
    if (cached != null) {
      lastResult = cached;
      return cached;
    }
    CheckoutServerPathListResult result = service.listChildren(server, normalizedPath);
    if (result.isSuccess()) {
      cache.put(normalizedPath, result);
    }
    lastResult = result;
    return result;
  }

  public synchronized List<CheckoutServerPathEntry> getCachedChildren(String serverPath) {
    CheckoutServerPathListResult result = cache.get(CheckoutServerPathEntry.normalize(serverPath));
    return result == null ? Collections.<CheckoutServerPathEntry>emptyList() : result.getChildren();
  }

  public synchronized void setSelectedPath(String selectedPath) {
    this.selectedPath = CheckoutServerPathEntry.normalize(selectedPath);
  }

  public synchronized String getSelectedPath() {
    return selectedPath;
  }

  public synchronized CheckoutServerPathListResult getLastResult() {
    return lastResult;
  }
}
