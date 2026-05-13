package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.update.UpdatedFiles;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.ItemPath;
import org.jetbrains.tfsIntegration.core.tfs.TfsRevisionNumber;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.version.LatestVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.version.VersionSpecBase;

final class ExternalTfvcUpdateService {
  private static final long TIMEOUT_MS = Math.max(1L,
      Long.getLong("org.jetbrains.tfsIntegration.update.externalTfTimeoutMs", 300_000L));

  private ExternalTfvcUpdateService() {
  }

  @NotNull
  static Result tryUpdateLatest(@NotNull TFSProjectConfiguration configuration,
                                @NotNull Project project,
                                @NotNull WorkspaceInfo workspace,
                                @NotNull List paths,
                                @Nullable VersionSpecBase version,
                                boolean updateRecursively,
                                @NotNull UpdatedFiles updatedFiles,
                                @NotNull ProgressIndicator progressIndicator) {
    TFSProjectConfiguration.ConfigurationBean state = configuration.getState();
    if (state == null || !ExternalTfvcUpdateSettings.isEnabled(project) || !isLatest(version) || !workspace.isLocal()) {
      return Result.notHandled();
    }
    List<Root> roots = roots(paths);
    if (roots.isEmpty()) {
      return Result.notHandled();
    }
    for (Root root : roots) {
      if (root.localVersionRoot == null) {
        return Result.notHandled();
      }
    }

    Result result = Result.handled();
    String command = command(ExternalTfvcUpdateSettings.getCommand(project));
    long started = TfvcHistoryDiagnostics.start();
    try {
      for (Root root : roots) {
        ProgressManager.checkCanceled();
        runExternalGet(command, root, updateRecursively, progressIndicator);
        updatedFiles.getGroupById("UPDATED").add(root.localPath.getPath(), TFSVcs.getKey(), (TfsRevisionNumber)null);
        result.changed++;
        result.refreshPaths.add(root.localPath);
      }
      refreshPluginLocalState(state, workspace, roots);
      String message = "TFVC external Update Project completed: workspace=" + workspace.getName()
          + " roots=" + roots.size()
          + " changed=" + result.changed;
      TfvcHistoryDiagnostics.info(TFSVcs.LOG, message
          + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
      TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, started, message);
    } catch (Exception e) {
      result.errors.add(e instanceof VcsException ? (VcsException)e : new VcsException(e));
      TfvcHistoryDiagnostics.warn(TFSVcs.LOG,
          "TFVC external Update Project failed: workspace=" + workspace.getName()
              + " roots=" + roots.size()
              + " error=" + e.getClass().getSimpleName()
              + " message=" + e.getMessage()
              + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
    }
    return result;
  }

  private static void runExternalGet(String command,
                                     Root root,
                                     boolean updateRecursively,
                                     ProgressIndicator progressIndicator)
      throws IOException, InterruptedException, VcsException {
    File output = FileUtil.createTempFile("tfvc-update-", ".log", true);
    List<String> args = new ArrayList<String>();
    args.add(command);
    args.add("get");
    args.add(root.localPath.getIOFile().getPath());
    if (updateRecursively && root.localPath.isDirectory()) {
      args.add("/recursive");
    }
    args.add("/noprompt");

    ProcessBuilder builder = new ProcessBuilder(args);
    builder.directory(root.localVersionRoot);
    builder.redirectErrorStream(true);
    builder.redirectOutput(output);
    Process process = builder.start();
    long deadline = System.currentTimeMillis() + TIMEOUT_MS;
    while (true) {
      ProgressManager.checkCanceled();
      if (process.waitFor(250L, TimeUnit.MILLISECONDS)) {
        break;
      }
      if (System.currentTimeMillis() > deadline) {
        process.destroyForcibly();
        throw new VcsException("External TF update timed out after " + TIMEOUT_MS + " ms.");
      }
      progressIndicator.setText("TFS: running external TF update");
      progressIndicator.setText2(root.localPath.getPresentableUrl());
    }
    if (process.exitValue() != 0) {
      throw new VcsException("External TF update failed with exit code " + process.exitValue()
          + outputSuffix(output));
    }
  }

  private static String outputSuffix(File output) {
    try {
      byte[] bytes = Files.readAllBytes(output.toPath());
      if (bytes.length == 0) {
        return ".";
      }
      String text = new String(bytes, StandardCharsets.UTF_8).trim();
      if (text.length() > 1000) {
        text = text.substring(text.length() - 1000);
      }
      return ": " + text;
    } catch (Exception e) {
      return ".";
    }
  }

  private static void refreshPluginLocalState(TFSProjectConfiguration.ConfigurationBean state,
                                              WorkspaceInfo workspace,
                                              List<Root> roots) {
    removeVerifiedMarkers(state, workspace, roots);
    removeBaselines(state, workspace, roots);
    RestTfvcLocalVersionBootstrap.clearCachedTables();
    RestTfvcLocalVersionBootstrap.loadAndSeed(state,
        workspace.getServer().getUri().toString(),
        workspace.getName(),
        workspace.getOwnerName(),
        bootstrapRoots(roots));
  }

  private static void removeVerifiedMarkers(TFSProjectConfiguration.ConfigurationBean state,
                                            WorkspaceInfo workspace,
                                            List<Root> roots) {
    List<RestTfvcVerifiedLocalVersionEntry> entries = RestTfvcVerifiedLocalVersionStore.load(state);
    boolean removed = false;
    for (Iterator<RestTfvcVerifiedLocalVersionEntry> iterator = entries.iterator(); iterator.hasNext();) {
      RestTfvcVerifiedLocalVersionEntry entry = iterator.next();
      if (matchesWorkspace(entry, workspace) && isUnderAnyRoot(entry.getServerPath(), entry.getLocalPath(), roots)) {
        iterator.remove();
        removed = true;
      }
    }
    if (removed) {
      RestTfvcVerifiedLocalVersionStore.save(state, entries);
    }
  }

  private static void removeBaselines(TFSProjectConfiguration.ConfigurationBean state,
                                      WorkspaceInfo workspace,
                                      List<Root> roots) {
    List<RestTfvcUpdateBaselineEntry> entries = RestTfvcUpdateBaselineStore.load(state);
    boolean removed = false;
    for (Iterator<RestTfvcUpdateBaselineEntry> iterator = entries.iterator(); iterator.hasNext();) {
      RestTfvcUpdateBaselineEntry entry = iterator.next();
      if (matchesWorkspace(entry, workspace)
          && isUnderAnyRoot(entry.getRootServerPath(), entry.getRootLocalPath(), roots)) {
        iterator.remove();
        removed = true;
      }
    }
    if (removed) {
      RestTfvcUpdateBaselineStore.save(state, entries);
    }
  }

  private static boolean isUnderAnyRoot(String serverPath, String localPath, List<Root> roots) {
    for (Root root : roots) {
      if (isUnderOrEqual(serverPath, root.serverPath) && isLocalUnderOrEqual(localPath, root.localPath.getPath())) {
        return true;
      }
    }
    return false;
  }

  private static List<RestTfvcLocalVersionBootstrap.Root> bootstrapRoots(List<Root> roots) {
    List<RestTfvcLocalVersionBootstrap.Root> result = new ArrayList<RestTfvcLocalVersionBootstrap.Root>();
    for (Root root : roots) {
      result.add(new RestTfvcLocalVersionBootstrap.Root(root.serverPath, root.localPath.getPath()));
    }
    return result;
  }

  private static List<Root> roots(List paths) {
    List<Root> result = new ArrayList<Root>();
    Collection<String> seen = new LinkedHashSet<String>();
    for (Object value : paths) {
      if (!(value instanceof ItemPath)) {
        continue;
      }
      ItemPath itemPath = (ItemPath)value;
      FilePath localPath = itemPath.getLocalPath();
      String serverPath = normalizeServerPath(itemPath.getServerPath());
      if (localPath == null || serverPath == null) {
        continue;
      }
      File localVersionRoot = findLocalVersionRoot(localPath.getIOFile());
      String key = serverPath.toLowerCase(Locale.ROOT) + "\n"
          + FileUtil.toSystemIndependentName(localPath.getPath()).toLowerCase(Locale.ROOT);
      if (seen.add(key)) {
        result.add(new Root(serverPath, localPath, localVersionRoot));
      }
    }
    return result;
  }

  @Nullable
  private static File findLocalVersionRoot(File localPath) {
    File current = localPath == null ? null : localPath;
    if (current != null && current.isFile()) {
      current = current.getParentFile();
    }
    while (current != null) {
      if (RestTfvcLocalVersionBootstrap.findLocalVersionTable(current.getPath()) != null) {
        return current;
      }
      current = current.getParentFile();
    }
    return null;
  }

  private static boolean isLatest(VersionSpecBase version) {
    return version == null || version instanceof LatestVersionSpec;
  }

  private static String command(String configured) {
    return configured == null || configured.trim().isEmpty() ? "tf" : configured.trim();
  }

  @Nullable
  private static String normalizeServerPath(String serverPath) {
    if (serverPath == null) {
      return null;
    }
    String normalized = serverPath.trim().replace('\\', '/');
    while (normalized.length() > 2 && normalized.endsWith("/")) {
      normalized = normalized.substring(0, normalized.length() - 1);
    }
    return normalized.startsWith("$/") ? normalized : null;
  }

  private static boolean isUnderOrEqual(String path, String rootPath) {
    String normalizedPath = normalizeServerPath(path);
    String normalizedRoot = normalizeServerPath(rootPath);
    if (normalizedPath == null || normalizedRoot == null) {
      return false;
    }
    if (normalizedPath.equalsIgnoreCase(normalizedRoot)) {
      return true;
    }
    if ("$/".equals(normalizedRoot)) {
      return normalizedPath.startsWith("$/");
    }
    return normalizedPath.toLowerCase(Locale.ROOT).startsWith(normalizedRoot.toLowerCase(Locale.ROOT) + "/");
  }

  private static boolean isLocalUnderOrEqual(String child, String parent) {
    if (child == null || parent == null) {
      return false;
    }
    String childPath = FileUtil.toSystemIndependentName(child).toLowerCase(Locale.ROOT);
    String parentPath = FileUtil.toSystemIndependentName(parent).toLowerCase(Locale.ROOT);
    return childPath.equals(parentPath) || childPath.startsWith(parentPath + "/");
  }

  private static boolean matchesWorkspace(RestTfvcVerifiedLocalVersionEntry entry, WorkspaceInfo workspace) {
    return entry != null
        && workspace != null
        && workspace.getServer() != null
        && sameText(entry.getServerUri(), workspace.getServer().getUri().toString())
        && sameText(entry.getWorkspaceName(), workspace.getName())
        && sameText(entry.getWorkspaceOwner(), workspace.getOwnerName());
  }

  private static boolean matchesWorkspace(RestTfvcUpdateBaselineEntry entry, WorkspaceInfo workspace) {
    return entry != null
        && workspace != null
        && workspace.getServer() != null
        && sameText(entry.getServerUri(), workspace.getServer().getUri().toString())
        && sameText(entry.getWorkspaceName(), workspace.getName())
        && sameText(entry.getWorkspaceOwner(), workspace.getOwnerName());
  }

  private static boolean sameText(String left, String right) {
    return left != null && right != null && left.equalsIgnoreCase(right);
  }

  private static final class Root {
    private final String serverPath;
    private final FilePath localPath;
    @Nullable private final File localVersionRoot;

    private Root(String serverPath, FilePath localPath, @Nullable File localVersionRoot) {
      this.serverPath = serverPath;
      this.localPath = localPath;
      this.localVersionRoot = localVersionRoot;
    }
  }

  static final class Result {
    private final boolean handled;
    private int changed;
    private final List<VcsException> errors = new ArrayList<VcsException>();
    private final Collection<FilePath> refreshPaths = new LinkedHashSet<FilePath>();

    private Result(boolean handled) {
      this.handled = handled;
    }

    static Result handled() {
      return new Result(true);
    }

    static Result notHandled() {
      return new Result(false);
    }

    boolean isHandled() {
      return handled;
    }

    int getChangedCount() {
      return changed;
    }

    @NotNull
    List<VcsException> getErrors() {
      return errors;
    }

    @NotNull
    Collection<FilePath> getRefreshPaths() {
      return refreshPaths;
    }
  }
}
