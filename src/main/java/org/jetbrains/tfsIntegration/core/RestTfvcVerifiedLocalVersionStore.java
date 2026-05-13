package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.vcs.FilePath;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;

public final class RestTfvcVerifiedLocalVersionStore {
  public static final int UNKNOWN_ITEM_ID = 0;

  private RestTfvcVerifiedLocalVersionStore() {
  }

  public static List<RestTfvcVerifiedLocalVersionEntry> copyEntries(
      @Nullable List<RestTfvcVerifiedLocalVersionEntry> entries) {
    List<RestTfvcVerifiedLocalVersionEntry> result = new ArrayList<RestTfvcVerifiedLocalVersionEntry>();
    if (entries != null) {
      for (RestTfvcVerifiedLocalVersionEntry entry : entries) {
        if (entry != null && entry.hasRequiredTuple() && isValidServerPath(entry.getServerPath())) {
          result.add(entry.copy());
        }
      }
    }
    return result;
  }

  public static List<RestTfvcVerifiedLocalVersionEntry> load(
      @Nullable TFSProjectConfiguration.ConfigurationBean state) {
    return loadFromStateObject(state);
  }

  @SuppressWarnings("unchecked")
  public static List<RestTfvcVerifiedLocalVersionEntry> loadFromStateObject(@Nullable Object state) {
    if (state == null) {
      return new ArrayList<RestTfvcVerifiedLocalVersionEntry>();
    }
    try {
      Field field = state.getClass().getField("REST_VERIFIED_LOCAL_VERSIONS");
      Object value = field.get(state);
      return value instanceof List
          ? copyEntries((List<RestTfvcVerifiedLocalVersionEntry>)value)
          : new ArrayList<RestTfvcVerifiedLocalVersionEntry>();
    } catch (NoSuchFieldException e) {
      return new ArrayList<RestTfvcVerifiedLocalVersionEntry>();
    } catch (IllegalAccessException e) {
      return new ArrayList<RestTfvcVerifiedLocalVersionEntry>();
    } catch (RuntimeException e) {
      return new ArrayList<RestTfvcVerifiedLocalVersionEntry>();
    }
  }

  public static boolean save(@Nullable TFSProjectConfiguration.ConfigurationBean state,
                             @Nullable List<RestTfvcVerifiedLocalVersionEntry> entries) {
    return saveToStateObject(state, entries);
  }

  public static boolean saveToStateObject(@Nullable Object state,
                                          @Nullable List<RestTfvcVerifiedLocalVersionEntry> entries) {
    if (state != null) {
      try {
        Field field = state.getClass().getField("REST_VERIFIED_LOCAL_VERSIONS");
        field.set(state, copyEntries(entries));
        return true;
      } catch (NoSuchFieldException e) {
        // Older patched-source test classpaths may not expose this field.
      } catch (IllegalAccessException e) {
        // Keep persistence best-effort and non-mutating on inaccessible state.
      } catch (RuntimeException e) {
        // Invalid persisted state should not trigger legacy fallback or mapping fabrication.
      }
    }
    return false;
  }

  public static boolean record(@Nullable Project project,
                               WorkspaceInfo workspace,
                               FilePath localPath,
                               String serverPath,
                               int itemId,
                               int localVersion,
                               int encoding,
                               @Nullable String serverHashValue) {
    byte[] localContent;
    try {
      Path path = localPath == null ? null : localPath.getIOFile().toPath();
      if (path == null || !Files.isRegularFile(path)) {
        return false;
      }
      localContent = Files.readAllBytes(path);
    } catch (IOException e) {
      return false;
    }
    return recordVerifiedContent(project, workspace, localPath, serverPath, itemId, localVersion, encoding,
        localContent, serverHashValue);
  }

  public static boolean recordVerifiedContent(@Nullable Project project,
                                              WorkspaceInfo workspace,
                                              FilePath localPath,
                                              String serverPath,
                                              int itemId,
                                              int localVersion,
                                              int encoding,
                                              byte[] verifiedLocalContent,
                                              @Nullable String serverHashValue) {
    TFSProjectConfiguration.ConfigurationBean state = state(project);
    if (state == null
        || workspace == null
        || workspace.getServer() == null
        || localPath == null
        || !isValidServerPath(serverPath)
        || itemId < UNKNOWN_ITEM_ID
        || localVersion <= 0
        || verifiedLocalContent == null) {
      return false;
    }

    FileStamp stamp = fileStamp(localPath);
    String verifiedSha256 = sha256(verifiedLocalContent);
    if (stamp == null
        || stamp.length != verifiedLocalContent.length
        || !stamp.sha256.equalsIgnoreCase(verifiedSha256)) {
      return false;
    }
    return recordContentMarker(state, workspace, localPath, serverPath, itemId, localVersion, encoding,
        verifiedLocalContent.length, verifiedSha256, serverHashValue, stamp.lastModifiedMillis);
  }

  public static boolean recordVerifiedBaseContent(@Nullable Project project,
                                                  WorkspaceInfo workspace,
                                                  FilePath localPath,
                                                  String serverPath,
                                                  int itemId,
                                                  int localVersion,
                                                  int encoding,
                                                  byte[] verifiedBaseContent,
                                                  @Nullable String serverHashValue) {
    // Post-merge files can be dirty while their diff base is already the latest server version.
    // Store that base without requiring the current local bytes to equal it.
    TFSProjectConfiguration.ConfigurationBean state = state(project);
    if (state == null
        || workspace == null
        || workspace.getServer() == null
        || localPath == null
        || !isValidServerPath(serverPath)
        || itemId < UNKNOWN_ITEM_ID
        || localVersion <= 0
        || verifiedBaseContent == null) {
      return false;
    }

    FileMetadata localMetadata = fileMetadata(localPath);
    if (localMetadata == null) {
      return false;
    }
    byte[] localContent;
    try {
      Path path = localPath.getIOFile().toPath();
      if (path == null || !Files.isRegularFile(path)) {
        return false;
      }
      localContent = Files.readAllBytes(path);
    } catch (IOException e) {
      return false;
    }
    long cleanShortcutLastModifiedMillis =
        bytesEqual(localContent, verifiedBaseContent) ? localMetadata.lastModifiedMillis : 0L;
    return recordContentMarker(state, workspace, localPath, serverPath, itemId, localVersion, encoding,
        verifiedBaseContent.length, sha256(verifiedBaseContent), serverHashValue, cleanShortcutLastModifiedMillis);
  }

  private static boolean recordContentMarker(TFSProjectConfiguration.ConfigurationBean state,
                                             WorkspaceInfo workspace,
                                             FilePath localPath,
                                             String serverPath,
                                             int itemId,
                                             int localVersion,
                                             int encoding,
                                             long contentLength,
                                             String contentSha256,
                                             @Nullable String serverHashValue,
                                             long fileLastModifiedMillis) {
    List<RestTfvcVerifiedLocalVersionEntry> entries = load(state);
    removeMatching(entries, workspace, localPath);
    entries.add(new RestTfvcVerifiedLocalVersionEntry(
        workspace.getServer().getUri().toString(),
        workspace.getName(),
        workspace.getOwnerName(),
        serverPath,
        localPath.getPath(),
        itemId,
        localVersion,
        localVersion,
        encoding,
        contentLength,
        contentSha256,
        serverHashValue,
        fileLastModifiedMillis,
        System.currentTimeMillis()));
    return save(state, entries);
  }

  @Nullable
  public static RestTfvcVerifiedLocalVersionEntry find(@Nullable Project project,
                                                       WorkspaceInfo workspace,
                                                       FilePath localPath,
                                                       @Nullable String expectedServerPath) {
    TFSProjectConfiguration.ConfigurationBean state = state(project);
    if (state == null || localPath == null) {
      return null;
    }
    List<RestTfvcVerifiedLocalVersionEntry> entries = load(state);
    for (RestTfvcVerifiedLocalVersionEntry entry : entries) {
      if (!matchesWorkspace(entry, workspace) || !samePath(entry.getLocalPath(), localPath.getPath())) {
        continue;
      }
      if (expectedServerPath != null && !sameServerPath(entry.getServerPath(), expectedServerPath)) {
        continue;
      }
      return entry.copy();
    }
    return null;
  }

  @Nullable
  public static RestTfvcVerifiedLocalVersionEntry findValid(@Nullable Project project,
                                                            WorkspaceInfo workspace,
                                                            FilePath localPath,
                                                            @Nullable String expectedServerPath) {
    TFSProjectConfiguration.ConfigurationBean state = state(project);
    if (state == null || localPath == null) {
      return null;
    }
    List<RestTfvcVerifiedLocalVersionEntry> entries = load(state);
    RestTfvcVerifiedLocalVersionEntry found = null;
    boolean removed = false;
    for (Iterator<RestTfvcVerifiedLocalVersionEntry> iterator = entries.iterator(); iterator.hasNext();) {
      RestTfvcVerifiedLocalVersionEntry entry = iterator.next();
      if (!matchesWorkspace(entry, workspace) || !samePath(entry.getLocalPath(), localPath.getPath())) {
        continue;
      }
      if (expectedServerPath != null && !sameServerPath(entry.getServerPath(), expectedServerPath)) {
        continue;
      }
      if (matchesCurrentLocalContent(entry, localPath)) {
        found = entry.copy();
      } else {
        iterator.remove();
        removed = true;
      }
      break;
    }
    if (removed) {
      save(state, entries);
    }
    return found;
  }

  public static int remove(@Nullable Project project, WorkspaceInfo workspace, FilePath localPath) {
    TFSProjectConfiguration.ConfigurationBean state = state(project);
    if (state == null || localPath == null) {
      return 0;
    }
    List<RestTfvcVerifiedLocalVersionEntry> entries = load(state);
    int removed = removeMatching(entries, workspace, localPath);
    if (removed > 0) {
      save(state, entries);
    }
    return removed;
  }

  public static boolean isValidServerPath(String serverPath) {
    return RestTfvcPendingAddStore.isValidServerPath(serverPath);
  }

  public static boolean matchesCurrentLocalContent(RestTfvcVerifiedLocalVersionEntry entry, FilePath localPath) {
    FileMetadata metadata = fileMetadata(localPath);
    if (metadata == null || metadata.length != entry.getFileLength()) {
      return false;
    }
    if (entry.getLocalContentSha256() == null || entry.getLocalContentSha256().trim().isEmpty()) {
      return entry.getFileLastModifiedMillis() > 0
          && metadata.lastModifiedMillis == entry.getFileLastModifiedMillis();
    }
    String currentSha256 = sha256(localPath);
    return currentSha256 != null && currentSha256.equalsIgnoreCase(entry.getLocalContentSha256());
  }

  public static boolean matchesCurrentLocalContentForStatus(RestTfvcVerifiedLocalVersionEntry entry, FilePath localPath) {
    FileMetadata metadata = fileMetadata(localPath);
    if (metadata == null || metadata.length != entry.getFileLength()) {
      return false;
    }
    if (entry.getFileLastModifiedMillis() > 0
        && metadata.lastModifiedMillis == entry.getFileLastModifiedMillis()) {
      return true;
    }
    if (entry.getLocalContentSha256() == null || entry.getLocalContentSha256().trim().isEmpty()) {
      return false;
    }
    String currentSha256 = sha256(localPath);
    return currentSha256 != null && currentSha256.equalsIgnoreCase(entry.getLocalContentSha256());
  }

  public static boolean matchesCurrentLocalContentForExactStatus(RestTfvcVerifiedLocalVersionEntry entry, FilePath localPath) {
    return matchesCurrentLocalContentStrict(entry, localPath);
  }

  public static boolean matchesCurrentLocalContentStrict(RestTfvcVerifiedLocalVersionEntry entry, FilePath localPath) {
    if (entry == null
        || entry.getLocalContentSha256() == null
        || entry.getLocalContentSha256().trim().isEmpty()) {
      return false;
    }
    FileMetadata metadata = fileMetadata(localPath);
    if (metadata == null || metadata.length != entry.getFileLength()) {
      return false;
    }
    String currentSha256 = sha256(localPath);
    return currentSha256 != null && currentSha256.equalsIgnoreCase(entry.getLocalContentSha256());
  }

  @Nullable
  private static FileStamp fileStamp(FilePath localPath) {
    try {
      Path path = localPath.getIOFile().toPath();
      if (!Files.isRegularFile(path)) {
        return null;
      }
      byte[] bytes = Files.readAllBytes(path);
      return new FileStamp(bytes.length, sha256(bytes), Files.getLastModifiedTime(path).toMillis());
    } catch (IOException e) {
      return null;
    }
  }

  @Nullable
  private static FileMetadata fileMetadata(FilePath localPath) {
    try {
      Path path = localPath.getIOFile().toPath();
      if (!Files.isRegularFile(path)) {
        return null;
      }
      return new FileMetadata(Files.size(path), Files.getLastModifiedTime(path).toMillis());
    } catch (IOException e) {
      return null;
    } catch (RuntimeException e) {
      return null;
    }
  }

  @Nullable
  private static String sha256(FilePath localPath) {
    try {
      Path path = localPath.getIOFile().toPath();
      return Files.isRegularFile(path) ? sha256(Files.readAllBytes(path)) : null;
    } catch (IOException e) {
      return null;
    } catch (RuntimeException e) {
      return null;
    }
  }

  public static String sha256(byte[] bytes) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] hash = digest.digest(bytes);
      StringBuilder result = new StringBuilder(hash.length * 2);
      for (byte value : hash) {
        result.append(String.format("%02x", value & 0xff));
      }
      return result.toString();
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is not available", e);
    }
  }

  private static int removeMatching(List<RestTfvcVerifiedLocalVersionEntry> entries,
                                    WorkspaceInfo workspace,
                                    FilePath localPath) {
    int removed = 0;
    for (Iterator<RestTfvcVerifiedLocalVersionEntry> iterator = entries.iterator(); iterator.hasNext();) {
      RestTfvcVerifiedLocalVersionEntry entry = iterator.next();
      if (matchesWorkspace(entry, workspace) && localPath != null && samePath(entry.getLocalPath(), localPath.getPath())) {
        iterator.remove();
        removed++;
      }
    }
    return removed;
  }

  private static boolean matchesWorkspace(RestTfvcVerifiedLocalVersionEntry entry, WorkspaceInfo workspace) {
    if (entry == null || workspace == null || workspace.getServer() == null) {
      return false;
    }
    return matches(entry.getServerUri(), workspace.getServer().getUri().toString())
        && matches(entry.getWorkspaceName(), workspace.getName())
        && matches(entry.getWorkspaceOwner(), workspace.getOwnerName());
  }

  private static boolean matches(String entryValue, String workspaceValue) {
    return entryValue != null
        && !entryValue.trim().isEmpty()
        && workspaceValue != null
        && entryValue.equalsIgnoreCase(workspaceValue);
  }

  private static boolean samePath(String left, String right) {
    return left != null && right != null && FileUtil.pathsEqual(left, right);
  }

  private static boolean sameServerPath(String left, String right) {
    return left != null && right != null && left.replace('\\', '/').equalsIgnoreCase(right.replace('\\', '/'));
  }

  private static boolean bytesEqual(byte[] left, byte[] right) {
    if (left == right) {
      return true;
    }
    if (left == null || right == null || left.length != right.length) {
      return false;
    }
    for (int i = 0; i < left.length; i++) {
      if (left[i] != right[i]) {
        return false;
      }
    }
    return true;
  }

  @Nullable
  private static TFSProjectConfiguration.ConfigurationBean state(@Nullable Project project) {
    TFSProjectConfiguration configuration = project == null ? null : TFSProjectConfiguration.getInstance(project);
    return configuration == null ? null : configuration.getState();
  }

  private static final class FileStamp {
    private final long length;
    private final String sha256;
    private final long lastModifiedMillis;

    private FileStamp(long length, String sha256, long lastModifiedMillis) {
      this.length = length;
      this.sha256 = sha256;
      this.lastModifiedMillis = lastModifiedMillis;
    }
  }

  private static final class FileMetadata {
    private final long length;
    private final long lastModifiedMillis;

    private FileMetadata(long length, long lastModifiedMillis) {
      this.length = length;
      this.lastModifiedMillis = lastModifiedMillis;
    }
  }
}
