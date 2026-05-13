package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.vcs.FilePath;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;

final class RestTfvcLocalVersionBootstrap {
  private static final int MAX_CACHED_TABLES = Math.max(1,
      Integer.getInteger("org.jetbrains.tfsIntegration.update.tfLocalVersionCacheTables", 4));
  private static final Map<String, CachedTable> TABLE_CACHE = new LinkedHashMap<String, CachedTable>();

  private RestTfvcLocalVersionBootstrap() {
  }

  @NotNull
  static Snapshot loadAndSeed(@Nullable Project project,
                              @NotNull WorkspaceInfo workspace,
                              @NotNull List<Root> roots) {
    if (project == null || workspace.getServer() == null || roots.isEmpty()) {
      return Snapshot.empty();
    }
    TFSProjectConfiguration configuration = TFSProjectConfiguration.getInstance(project);
    Object state = configuration == null ? null : configuration.getState();
    return loadAndSeed(
        state,
        workspace.getServer().getUri().toString(),
        workspace.getName(),
        workspace.getOwnerName(),
        roots);
  }

  @NotNull
  static Snapshot loadAndSeed(@Nullable Object state,
                              @Nullable String serverUri,
                              @Nullable String workspaceName,
                              @Nullable String workspaceOwner,
                              @NotNull List<Root> roots) {
    if (state == null
        || isBlank(serverUri)
        || isBlank(workspaceName)
        || isBlank(workspaceOwner)
        || roots.isEmpty()) {
      return Snapshot.empty();
    }
    List<Root> normalizedRoots = normalizeRoots(roots);
    if (normalizedRoots.isEmpty()) {
      return Snapshot.empty();
    }

    long started = TfvcHistoryDiagnostics.start();
    Map<String, BootstrapEntry> entriesByLocalPath = new LinkedHashMap<String, BootstrapEntry>();
    Map<String, BaselineAccumulator> baselineByRoot = new LinkedHashMap<String, BaselineAccumulator>();
    int tableCount = 0;
    int parsedRows = 0;
    int indexedRows = 0;

    Map<String, TableRoots> tableRoots = groupByLocalVersionTable(normalizedRoots);
    for (TableRoots group : tableRoots.values()) {
      ProgressManager.checkCanceled();
      try {
        List<RestTfvcLocalVersionTableReader.Entry> rows = readCached(group.tableFile);
        tableCount++;
        parsedRows += rows.size();
        for (RestTfvcLocalVersionTableReader.Entry row : rows) {
          ProgressManager.checkCanceled();
          String serverPath = normalizeServerPath(row.getServerPath());
          if (serverPath == null || isBlank(row.getLocalPath())) {
            continue;
          }
          for (Root root : group.roots) {
            if (!isUnderOrEqual(serverPath, root.serverPath)
                || !isLocalUnderOrEqual(row.getLocalPath(), root.localRootPath)) {
              continue;
            }
            BaselineRoot baselineRoot = immediateChildRoot(root, serverPath, row.getLocalPath());
            if (baselineRoot != null) {
              BaselineAccumulator accumulator = baselineByRoot.get(baselineRoot.key);
              if (accumulator == null) {
                accumulator = new BaselineAccumulator(baselineRoot.serverPath, baselineRoot.localPath);
                baselineByRoot.put(baselineRoot.key, accumulator);
              }
              accumulator.observe(row);
            }
            if (row.isFile()
                && !row.hasUnsafeLocalState()
                && row.hasUsableContentHash()
                && row.getLength() >= 0) {
              entriesByLocalPath.put(localKey(row.getLocalPath()),
                  new BootstrapEntry(
                      serverUri,
                      workspaceName,
                      workspaceOwner,
                      serverPath,
                      row.getLocalPath(),
                      row.getItemId(),
                      row.getVersion(),
                      row.getEncoding(),
                      row.getLength(),
                      row.getHashValue()));
              indexedRows++;
            }
          }
        }
      } catch (Exception e) {
        TfvcHistoryDiagnostics.warn(TFSVcs.LOG,
            "TFVC $tf local version bootstrap skipped table: table="
                + TfvcHistoryDiagnostics.pathMarker(group.tableFile.getPath())
                + " error=" + e.getClass().getSimpleName()
                + " message=" + e.getMessage());
      }
    }

    int baselinesSeeded = seedBaselines(
        state, serverUri, workspaceName, workspaceOwner, baselineByRoot.values());
    String message = "TFVC $tf local version bootstrap completed: tables=" + tableCount
        + " roots=" + normalizedRoots.size()
        + " rows=" + parsedRows
        + " indexed=" + indexedRows
        + " baselinesSeeded=" + baselinesSeeded;
    TfvcHistoryDiagnostics.info(TFSVcs.LOG, message
        + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started));
    TfvcHistoryDiagnostics.warnIfSlow(TFSVcs.LOG, started, message);
    return entriesByLocalPath.isEmpty()
        ? Snapshot.empty()
        : new Snapshot(entriesByLocalPath);
  }

  private static List<Root> normalizeRoots(List<Root> roots) {
    List<Root> result = new ArrayList<Root>();
    for (Root root : roots) {
      ProgressManager.checkCanceled();
      if (root == null) {
        continue;
      }
      String serverPath = normalizeServerPath(root.serverPath);
      String localRootPath = normalizeLocalPath(root.localRootPath);
      if (serverPath != null && !isBlank(localRootPath)) {
        result.add(new Root(serverPath, localRootPath));
      }
    }
    return result;
  }

  private static Map<String, TableRoots> groupByLocalVersionTable(List<Root> roots) {
    Map<String, TableRoots> result = new LinkedHashMap<String, TableRoots>();
    for (Root root : roots) {
      ProgressManager.checkCanceled();
      File tableFile = findLocalVersionTable(root.localRootPath);
      if (tableFile == null) {
        continue;
      }
      String key = FileUtil.toSystemIndependentName(tableFile.getPath()).toLowerCase(Locale.ROOT);
      TableRoots group = result.get(key);
      if (group == null) {
        group = new TableRoots(tableFile);
        result.put(key, group);
      }
      group.roots.add(root);
    }
    return result;
  }

  @Nullable
  static File findLocalVersionTable(String localRootPath) {
    if (isBlank(localRootPath)) {
      return null;
    }
    File current = new File(localRootPath);
    if (current.isFile()) {
      current = current.getParentFile();
    }
    while (current != null) {
      File tf = new File(current, "$tf");
      File primary = new File(tf, "localversion.tf1");
      if (primary.isFile()) {
        return primary;
      }
      File backup = new File(tf, "localversion.tfb");
      if (backup.isFile()) {
        return backup;
      }
      current = current.getParentFile();
    }
    return null;
  }

  static void clearCachedTables() {
    synchronized (TABLE_CACHE) {
      TABLE_CACHE.clear();
    }
  }

  private static List<RestTfvcLocalVersionTableReader.Entry> readCached(File tableFile) throws IOException {
    String key = FileUtil.toSystemIndependentName(tableFile.getPath()).toLowerCase(Locale.ROOT);
    long length = tableFile.length();
    long modified = tableFile.lastModified();
    synchronized (TABLE_CACHE) {
      CachedTable cached = TABLE_CACHE.get(key);
      if (cached != null && cached.length == length && cached.modified == modified) {
        return cached.entries;
      }
    }
    final List<RestTfvcLocalVersionTableReader.Entry> entries =
        new ArrayList<RestTfvcLocalVersionTableReader.Entry>();
    RestTfvcLocalVersionTableReader.read(tableFile, new RestTfvcLocalVersionTableReader.EntryConsumer() {
      private int count;

      public void accept(RestTfvcLocalVersionTableReader.Entry entry) {
        if ((++count & 4095) == 0) {
          ProgressManager.checkCanceled();
        }
        entries.add(entry);
      }
    });
    synchronized (TABLE_CACHE) {
      TABLE_CACHE.put(key, new CachedTable(length, modified, entries));
      while (TABLE_CACHE.size() > MAX_CACHED_TABLES) {
        Iterator<String> iterator = TABLE_CACHE.keySet().iterator();
        if (!iterator.hasNext()) {
          break;
        }
        iterator.next();
        iterator.remove();
      }
    }
    return entries;
  }

  private static int seedBaselines(Object state,
                                   String serverUri,
                                   String workspaceName,
                                   String workspaceOwner,
                                   Iterable<BaselineAccumulator> accumulators) {
    List<RestTfvcUpdateBaselineEntry> baselines = RestTfvcUpdateBaselineStore.loadFromStateObject(state);
    int seeded = 0;
    for (BaselineAccumulator accumulator : accumulators) {
      ProgressManager.checkCanceled();
      if (!accumulator.canSeed()) {
        continue;
      }
      if (upsertBaseline(baselines, serverUri, workspaceName, workspaceOwner,
          accumulator.serverPath, accumulator.localPath, accumulator.minVersion)) {
        seeded++;
      }
    }
    if (seeded > 0) {
      RestTfvcUpdateBaselineStore.saveToStateObject(state, baselines);
    }
    return seeded;
  }

  private static boolean upsertBaseline(List<RestTfvcUpdateBaselineEntry> baselines,
                                        String serverUri,
                                        String workspaceName,
                                        String workspaceOwner,
                                        String rootServerPath,
                                        String rootLocalPath,
                                        int changesetId) {
    RestTfvcUpdateBaselineEntry existing = null;
    for (Iterator<RestTfvcUpdateBaselineEntry> iterator = baselines.iterator(); iterator.hasNext();) {
      RestTfvcUpdateBaselineEntry entry = iterator.next();
      if (matchesWorkspace(entry, serverUri, workspaceName, workspaceOwner)
          && sameServerPath(entry.getRootServerPath(), rootServerPath)
          && sameLocalPath(entry.getRootLocalPath(), rootLocalPath)) {
        existing = entry;
        iterator.remove();
      }
    }
    if (existing != null && existing.getLatestChangesetId() >= changesetId) {
      baselines.add(existing);
      return false;
    }
    baselines.add(new RestTfvcUpdateBaselineEntry(
        serverUri,
        workspaceName,
        workspaceOwner,
        rootServerPath,
        rootLocalPath,
        changesetId,
        System.currentTimeMillis()));
    return true;
  }

  @Nullable
  private static BaselineRoot immediateChildRoot(Root root, String serverPath, String localPath) {
    if (sameServerPath(root.serverPath, serverPath)) {
      return null;
    }
    String serverRemainder = serverPath.substring(root.serverPath.length());
    while (serverRemainder.startsWith("/")) {
      serverRemainder = serverRemainder.substring(1);
    }
    if (serverRemainder.length() == 0) {
      return null;
    }
    int serverSlash = serverRemainder.indexOf('/');
    String serverSegment = serverSlash < 0 ? serverRemainder : serverRemainder.substring(0, serverSlash);

    String normalizedRootLocal = FileUtil.toSystemIndependentName(root.localRootPath);
    String normalizedLocal = FileUtil.toSystemIndependentName(localPath);
    if (!normalizedLocal.equalsIgnoreCase(normalizedRootLocal)
        && !normalizedLocal.toLowerCase(Locale.ROOT).startsWith(
            normalizedRootLocal.toLowerCase(Locale.ROOT) + "/")) {
      return null;
    }
    String localRemainder = normalizedLocal.length() == normalizedRootLocal.length()
        ? ""
        : normalizedLocal.substring(normalizedRootLocal.length() + 1);
    String localSegment = serverSegment;
    if (localRemainder.length() > 0) {
      int localSlash = localRemainder.indexOf('/');
      localSegment = localSlash < 0 ? localRemainder : localRemainder.substring(0, localSlash);
    }
    if (localSegment.length() == 0) {
      return null;
    }
    String childServerPath = "$/".equals(root.serverPath)
        ? "$/" + serverSegment
        : root.serverPath + "/" + serverSegment;
    String childLocalPath = new File(root.localRootPath, localSegment).getPath();
    return new BaselineRoot(childServerPath, childLocalPath);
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

  private static String normalizeLocalPath(String localPath) {
    if (localPath == null) {
      return null;
    }
    return FileUtil.toSystemDependentName(localPath.trim());
  }

  private static boolean isUnderOrEqual(String path, String rootPath) {
    String normalizedPath = normalizeServerPath(path);
    String normalizedRoot = normalizeServerPath(rootPath);
    if (normalizedPath == null || normalizedRoot == null) {
      return false;
    }
    if (sameServerPath(normalizedPath, normalizedRoot)) {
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

  private static boolean sameServerPath(String left, String right) {
    return left != null && right != null && left.equalsIgnoreCase(right);
  }

  private static boolean sameLocalPath(String left, String right) {
    return left != null && right != null && FileUtil.pathsEqual(left, right);
  }

  private static boolean matchesWorkspace(RestTfvcUpdateBaselineEntry entry,
                                          String serverUri,
                                          String workspaceName,
                                          String workspaceOwner) {
    return entry != null
        && sameText(entry.getServerUri(), serverUri)
        && sameText(entry.getWorkspaceName(), workspaceName)
        && sameText(entry.getWorkspaceOwner(), workspaceOwner);
  }

  private static boolean sameText(String left, String right) {
    return left != null && right != null && left.equalsIgnoreCase(right);
  }

  private static String localKey(String localPath) {
    return localPath == null
        ? ""
        : FileUtil.toSystemIndependentName(localPath).toLowerCase(Locale.ROOT);
  }

  private static boolean isBlank(String value) {
    return value == null || value.trim().isEmpty();
  }

  private static MessageDigest digest(String algorithm) {
    try {
      return MessageDigest.getInstance(algorithm);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(algorithm + " digest is not available", e);
    }
  }

  private static String hex(byte[] bytes) {
    StringBuilder builder = new StringBuilder(bytes.length * 2);
    for (byte b : bytes) {
      String value = Integer.toHexString(b & 255);
      if (value.length() == 1) {
        builder.append('0');
      }
      builder.append(value);
    }
    return builder.toString();
  }

  static final class Root {
    private final String serverPath;
    private final String localRootPath;

    Root(String serverPath, String localRootPath) {
      this.serverPath = serverPath;
      this.localRootPath = localRootPath;
    }
  }

  static final class Snapshot {
    private static final Snapshot EMPTY = new Snapshot(new LinkedHashMap<String, BootstrapEntry>());

    private final Map<String, BootstrapEntry> entriesByLocalPath;
    private final Map<String, RestTfvcVerifiedLocalVersionEntry> verifiedByLocalPath =
        new HashMap<String, RestTfvcVerifiedLocalVersionEntry>();
    private final Set<String> rejectedLocalPaths = new HashSet<String>();

    private Snapshot(Map<String, BootstrapEntry> entriesByLocalPath) {
      this.entriesByLocalPath = entriesByLocalPath;
    }

    static Snapshot empty() {
      return EMPTY;
    }

    @Nullable
    RestTfvcVerifiedLocalVersionEntry findVerified(FilePath localPath, String expectedServerPath) {
      if (localPath == null || expectedServerPath == null || entriesByLocalPath.isEmpty()) {
        return null;
      }
      String key = localKey(localPath.getPath());
      RestTfvcVerifiedLocalVersionEntry verified = verifiedByLocalPath.get(key);
      if (verified != null) {
        return sameServerPath(verified.getServerPath(), expectedServerPath) ? verified.copy() : null;
      }
      if (rejectedLocalPaths.contains(key)) {
        return null;
      }
      BootstrapEntry entry = entriesByLocalPath.get(key);
      if (entry == null || !sameServerPath(entry.serverPath, expectedServerPath)) {
        return null;
      }
      RestTfvcVerifiedLocalVersionEntry marker = entry.toVerifiedEntry(localPath);
      if (marker == null) {
        rejectedLocalPaths.add(key);
        return null;
      }
      verifiedByLocalPath.put(key, marker);
      return marker.copy();
    }
  }

  private static final class BootstrapEntry {
    private final String serverUri;
    private final String workspaceName;
    private final String workspaceOwner;
    private final String serverPath;
    private final String localPath;
    private final int itemId;
    private final int version;
    private final int encoding;
    private final long length;
    private final byte[] md5;

    private BootstrapEntry(String serverUri,
                           String workspaceName,
                           String workspaceOwner,
                           String serverPath,
                           String localPath,
                           int itemId,
                           int version,
                           int encoding,
                           long length,
                           byte[] md5) {
      this.serverUri = serverUri;
      this.workspaceName = workspaceName;
      this.workspaceOwner = workspaceOwner;
      this.serverPath = serverPath;
      this.localPath = localPath;
      this.itemId = itemId;
      this.version = version;
      this.encoding = encoding;
      this.length = length;
      this.md5 = md5;
    }

    @Nullable
    private RestTfvcVerifiedLocalVersionEntry toVerifiedEntry(FilePath requestedLocalPath) {
      File file = requestedLocalPath.getIOFile();
      if (!file.isFile() || file.length() != length) {
        return null;
      }
      FileDigests digests = fileDigests(file, length);
      if (digests == null || !sameBytes(digests.md5, md5)) {
        return null;
      }
      return new RestTfvcVerifiedLocalVersionEntry(
          serverUri,
          workspaceName,
          workspaceOwner,
          serverPath,
          localPath,
          itemId,
          version,
          version,
          encoding,
          length,
          digests.sha256,
          Base64.getEncoder().encodeToString(md5),
          file.lastModified(),
          System.currentTimeMillis());
    }
  }

  @Nullable
  private static FileDigests fileDigests(File file, long expectedLength) {
    MessageDigest md5 = digest("MD5");
    MessageDigest sha256 = digest("SHA-256");
    long readBytes = 0L;
    byte[] buffer = new byte[64 * 1024];
    try {
      BufferedInputStream input = new BufferedInputStream(new FileInputStream(file), buffer.length);
      try {
        while (true) {
          int read = input.read(buffer);
          if (read < 0) {
            break;
          }
          ProgressManager.checkCanceled();
          md5.update(buffer, 0, read);
          sha256.update(buffer, 0, read);
          readBytes += read;
        }
      } finally {
        input.close();
      }
    } catch (IOException e) {
      return null;
    }
    if (readBytes != expectedLength) {
      return null;
    }
    return new FileDigests(md5.digest(), hex(sha256.digest()));
  }

  private static boolean sameBytes(byte[] left, byte[] right) {
    if (left == null || right == null || left.length != right.length) {
      return false;
    }
    int diff = 0;
    for (int i = 0; i < left.length; i++) {
      diff |= left[i] ^ right[i];
    }
    return diff == 0;
  }

  private static final class FileDigests {
    private final byte[] md5;
    private final String sha256;

    private FileDigests(byte[] md5, String sha256) {
      this.md5 = md5;
      this.sha256 = sha256;
    }
  }

  private static final class BaselineAccumulator {
    private final String serverPath;
    private final String localPath;
    private int minVersion = Integer.MAX_VALUE;
    private int fileRows;
    private boolean unsafe;

    private BaselineAccumulator(String serverPath, String localPath) {
      this.serverPath = serverPath;
      this.localPath = localPath;
    }

    private void observe(RestTfvcLocalVersionTableReader.Entry entry) {
      if (entry.hasUnsafeLocalState()) {
        unsafe = true;
        return;
      }
      if (entry.getVersion() > 0 && entry.getVersion() < minVersion) {
        minVersion = entry.getVersion();
      }
      if (entry.isFile()) {
        fileRows++;
      }
    }

    private boolean canSeed() {
      return !unsafe && fileRows > 0 && minVersion > 0 && minVersion < Integer.MAX_VALUE;
    }
  }

  private static final class BaselineRoot {
    private final String serverPath;
    private final String localPath;
    private final String key;

    private BaselineRoot(String serverPath, String localPath) {
      this.serverPath = serverPath;
      this.localPath = localPath;
      this.key = serverPath.toLowerCase(Locale.ROOT) + "\n" + localKey(localPath);
    }
  }

  private static final class TableRoots {
    private final File tableFile;
    private final List<Root> roots = new ArrayList<Root>();

    private TableRoots(File tableFile) {
      this.tableFile = tableFile;
    }
  }

  private static final class CachedTable {
    private final long length;
    private final long modified;
    private final List<RestTfvcLocalVersionTableReader.Entry> entries;

    private CachedTable(long length,
                        long modified,
                        List<RestTfvcLocalVersionTableReader.Entry> entries) {
      this.length = length;
      this.modified = modified;
      this.entries = entries;
    }
  }
}
