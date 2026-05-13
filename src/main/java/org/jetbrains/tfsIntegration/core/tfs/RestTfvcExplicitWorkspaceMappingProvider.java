package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.LocalFilePath;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.RestTfvcWorkspaceMapping;
import org.jetbrains.tfsIntegration.core.RestTfvcWorkspaceMappingStore;
import org.jetbrains.tfsIntegration.core.TFSProjectConfiguration;
import org.jetbrains.tfsIntegration.core.TfsBeansHolder;
import org.jetbrains.tfsIntegration.core.configuration.Credentials;
import org.jetbrains.tfsIntegration.core.configuration.TFSConfigurationManager;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public final class RestTfvcExplicitWorkspaceMappingProvider {
  private static final String EXPLICIT_MAPPING_OWNER = "explicit-rest-mapping";

  private RestTfvcExplicitWorkspaceMappingProvider() {
  }

  public static boolean hasConfiguredMapping(@Nullable Project project,
                                             @NotNull FilePath localPath,
                                             boolean recursive) {
    if (project == null || project.isDisposed()) {
      return false;
    }
    return !findMatches(loadProjectMappings(project), localPath, recursive).isEmpty();
  }

  public static boolean hasAnyConfiguredMapping(@Nullable Project project) {
    if (project == null || project.isDisposed()) {
      return false;
    }
    List<RestTfvcWorkspaceMapping> mappings = loadProjectMappings(project);
    for (RestTfvcWorkspaceMapping mapping : mappings) {
      ProgressManager.checkCanceled();
      if (isUsableForStatus(mapping) && mapping.isActive()) {
        return true;
      }
    }
    return false;
  }

  public static boolean intersectsActiveConfiguredMapping(@Nullable Project project,
                                                          @NotNull FilePath localPath,
                                                          boolean recursive) {
    if (project == null || project.isDisposed()) {
      return false;
    }
    return intersectsActiveConfiguredMapping(loadProjectMappings(project), localPath, recursive);
  }

  @Nullable
  public static ExplicitMapping findMapping(@Nullable Project project,
                                            @NotNull FilePath localPath,
                                            boolean recursive) {
    if (project == null || project.isDisposed()) {
      return null;
    }
    return findMapping(loadProjectMappings(project), localPath, recursive, new ProjectOwnerResolver());
  }

  @Nullable
  public static ExplicitMapping findAnnotationMapping(@Nullable Project project,
                                                      @NotNull FilePath localPath,
                                                      boolean recursive) {
    if (project == null || project.isDisposed()) {
      return null;
    }
    return findAnnotationMapping(loadProjectMappings(project), localPath, recursive, new ProjectOwnerResolver());
  }

  @Nullable
  public static ExplicitMapping findMappingByServerPath(@Nullable Project project,
                                                        @Nullable URI serverUri,
                                                        @Nullable String workspaceName,
                                                        @Nullable String ownerName,
                                                        @Nullable String serverPath) {
    if (project == null || project.isDisposed() || serverUri == null || StringUtil.isEmptyOrSpaces(serverPath)) {
      return null;
    }
    return findMappingByServerPath(loadProjectMappings(project), serverUri, workspaceName, ownerName, serverPath,
        new ProjectOwnerResolver());
  }

  @Nullable
  static ExplicitMapping findAnnotationMapping(@Nullable List<RestTfvcWorkspaceMapping> mappings,
                                               @NotNull FilePath localPath,
                                               boolean recursive,
                                               @NotNull WorkspaceOwnerResolver preferredOwnerResolver) {
    return findMapping(mappings, localPath, recursive, new AnnotationOwnerResolver(preferredOwnerResolver));
  }

  @Nullable
  static ExplicitMapping findMapping(@Nullable List<RestTfvcWorkspaceMapping> mappings,
                                     @NotNull FilePath localPath,
                                     boolean recursive,
                                     @NotNull WorkspaceOwnerResolver ownerResolver) {
    List<MappingMatch> matches = findMatches(mappings, localPath, recursive);
    if (matches.size() != 1) {
      return null;
    }
    MappingMatch match = matches.get(0);
    String owner = ownerResolver.ownerFor(match.mapping);
    if (StringUtil.isEmptyOrSpaces(owner)) {
      return null;
    }
    WorkspaceKey key = WorkspaceKey.from(match.mapping, owner);
    if (key == null) {
      return null;
    }
    WorkspaceGroup group = new WorkspaceGroup(key);
    group.addWorkingFolder(match.mapping);
    group.addPath(match.localPath, match.serverPath);
    return new ExplicitMapping(group.workspace, match.localPath, match.serverPath);
  }

  public static List<FilePath> processProjectMappings(@Nullable Project project,
                                                      @NotNull Collection<? extends FilePath> localPaths,
                                                      boolean recursive,
                                                      @NotNull WorkstationHelper.VoidProcessDelegate delegate)
      throws TfsException {
    if (project == null || project.isDisposed()) {
      return new ArrayList<FilePath>(localPaths);
    }
    return processMappings(loadProjectMappings(project), localPaths, recursive, new ProjectOwnerResolver(), delegate);
  }

  static List<FilePath> processMappings(@Nullable List<RestTfvcWorkspaceMapping> mappings,
                                        @NotNull Collection<? extends FilePath> localPaths,
                                        boolean recursive,
                                        @NotNull WorkspaceOwnerResolver ownerResolver,
                                        @NotNull WorkstationHelper.VoidProcessDelegate delegate)
      throws TfsException {
    List<FilePath> orphanPaths = new ArrayList<FilePath>();
    if (localPaths.isEmpty()) {
      return orphanPaths;
    }
    Map<WorkspaceKey, WorkspaceGroup> groups = new LinkedHashMap<WorkspaceKey, WorkspaceGroup>();
    for (FilePath localPath : localPaths) {
      ProgressManager.checkCanceled();
      List<MappingMatch> matches = findMatches(mappings, localPath, recursive);
      if (matches.isEmpty()) {
        orphanPaths.add(localPath);
        continue;
      }
      boolean accepted = false;
      for (MappingMatch match : matches) {
        ProgressManager.checkCanceled();
        String owner = ownerResolver.ownerFor(match.mapping);
        if (StringUtil.isEmptyOrSpaces(owner)) {
          continue;
        }
        WorkspaceKey key = WorkspaceKey.from(match.mapping, owner);
        if (key == null) {
          continue;
        }
        WorkspaceGroup group = groups.get(key);
        if (group == null) {
          group = new WorkspaceGroup(key);
          groups.put(key, group);
        }
        group.addWorkingFolder(match.mapping);
        group.addPath(match.localPath, match.serverPath);
        accepted = true;
      }
      if (!accepted) {
        orphanPaths.add(localPath);
      }
    }
    for (WorkspaceGroup group : groups.values()) {
      ProgressManager.checkCanceled();
      delegate.executeRequest(group.workspace, group.paths);
    }
    return orphanPaths;
  }

  static List<RestTfvcWorkspaceMapping> loadProjectMappings(Project project) {
    TFSProjectConfiguration configuration = TFSProjectConfiguration.getInstance(project);
    return configuration == null
        ? new ArrayList<RestTfvcWorkspaceMapping>()
        : RestTfvcWorkspaceMappingStore.load(configuration.getState());
  }

  private static List<MappingMatch> findMatches(@Nullable List<RestTfvcWorkspaceMapping> mappings,
                                                @NotNull FilePath localPath,
                                                boolean recursive) {
    List<MappingCandidate> parentMatches = new ArrayList<MappingCandidate>();
    List<MappingCandidate> childMatches = new ArrayList<MappingCandidate>();
    String selectedPath = localPath.getPath();
    if (mappings != null) {
      for (RestTfvcWorkspaceMapping mapping : mappings) {
        ProgressManager.checkCanceled();
        if (!isUsableForStatus(mapping)) {
          continue;
        }
        String mappingLocalPath = mapping.getLocalPath();
        if (isUnderOrEqual(selectedPath, mappingLocalPath)) {
          parentMatches.add(new MappingCandidate(mapping, normalizedLength(mappingLocalPath), false));
        } else if (recursive && isUnderOrEqual(mappingLocalPath, selectedPath)) {
          childMatches.add(new MappingCandidate(mapping, normalizedLength(mappingLocalPath), true));
        }
      }
    }
    if (!parentMatches.isEmpty()) {
      int bestLength = -1;
      for (MappingCandidate candidate : parentMatches) {
        bestLength = Math.max(bestLength, candidate.mappingLocalPathLength);
      }
      List<MappingCandidate> best = new ArrayList<MappingCandidate>();
      for (MappingCandidate candidate : parentMatches) {
        if (candidate.mappingLocalPathLength == bestLength) {
          best.add(candidate);
        }
      }
      if (best.size() != 1 || !best.get(0).mapping.isActive()) {
        return new ArrayList<MappingMatch>();
      }
      MappingCandidate candidate = best.get(0);
      String serverPath = combineServerPath(candidate.mapping.getServerPath(), candidate.mapping.getLocalPath(), selectedPath);
      if (StringUtil.isEmptyOrSpaces(serverPath)) {
        return new ArrayList<MappingMatch>();
      }
      List<MappingMatch> result = new ArrayList<MappingMatch>();
      result.add(new MappingMatch(candidate.mapping, localPath, serverPath));
      return result;
    }
    List<MappingMatch> result = new ArrayList<MappingMatch>();
    for (MappingCandidate candidate : childMatches) {
      if (!candidate.mapping.isActive()) {
        continue;
      }
      result.add(new MappingMatch(
          candidate.mapping,
          new LocalFilePath(candidate.mapping.getLocalPath(), true),
          candidate.mapping.getServerPath()));
    }
    return result;
  }

  static boolean intersectsActiveConfiguredMapping(@Nullable List<RestTfvcWorkspaceMapping> mappings,
                                                   @NotNull FilePath localPath,
                                                   boolean recursive) {
    String selectedPath = localPath.getPath();
    if (mappings == null) {
      return false;
    }
    for (RestTfvcWorkspaceMapping mapping : mappings) {
      ProgressManager.checkCanceled();
      if (!isUsableForStatus(mapping) || !mapping.isActive()) {
        continue;
      }
      String mappingLocalPath = mapping.getLocalPath();
      if (isUnderOrEqual(selectedPath, mappingLocalPath)) {
        return true;
      }
      if (recursive && isUnderOrEqual(mappingLocalPath, selectedPath)) {
        return true;
      }
    }
    return false;
  }

  @Nullable
  static ExplicitMapping findMappingByServerPath(@Nullable List<RestTfvcWorkspaceMapping> mappings,
                                                 @NotNull URI serverUri,
                                                 @Nullable String workspaceName,
                                                 @Nullable String ownerName,
                                                 @NotNull String serverPath,
                                                 @NotNull WorkspaceOwnerResolver ownerResolver) {
    String normalizedServerPath = normalizeServerPath(serverPath);
    if (mappings == null || normalizedServerPath == null) {
      return null;
    }
    List<RestTfvcWorkspaceMapping> matches = new ArrayList<RestTfvcWorkspaceMapping>();
    int bestLength = -1;
    for (RestTfvcWorkspaceMapping mapping : mappings) {
      ProgressManager.checkCanceled();
      if (!isUsableForStatus(mapping) || !mapping.isActive()) {
        continue;
      }
      URI mappingUri = uri(mapping.getServerUri());
      String mappingServerPath = normalizeServerPath(mapping.getServerPath());
      if (!sameUri(serverUri, mappingUri)
          || !sameText(workspaceName, mapping.getWorkspaceName())
          || mappingServerPath == null
          || !isServerPathUnderOrEqual(normalizedServerPath, mappingServerPath)) {
        continue;
      }
      int length = mappingServerPath.length();
      if (length > bestLength) {
        matches.clear();
        bestLength = length;
      }
      if (length == bestLength) {
        matches.add(mapping);
      }
    }
    if (matches.size() != 1) {
      return null;
    }

    RestTfvcWorkspaceMapping match = matches.get(0);
    String owner = StringUtil.isEmptyOrSpaces(ownerName) ? ownerResolver.ownerFor(match) : ownerName;
    if (StringUtil.isEmptyOrSpaces(owner)) {
      return null;
    }
    WorkspaceKey key = WorkspaceKey.from(match, owner);
    if (key == null) {
      return null;
    }
    WorkspaceGroup group = new WorkspaceGroup(key);
    group.addWorkingFolder(match);
    FilePath localPath = new LocalFilePath(localPathByServerPath(match.getLocalPath(), match.getServerPath(), normalizedServerPath), false);
    group.addPath(localPath, normalizedServerPath);
    return new ExplicitMapping(group.workspace, localPath, normalizedServerPath);
  }

  private static boolean isUsableForStatus(@Nullable RestTfvcWorkspaceMapping mapping) {
    return mapping != null
        && mapping.hasRequiredTuple()
        && !StringUtil.isEmptyOrSpaces(mapping.getServerUri())
        && !StringUtil.isEmptyOrSpaces(mapping.getWorkspaceName())
        && mapping.getServerPath() != null
        && mapping.getServerPath().startsWith("$/")
        && uri(mapping.getServerUri()) != null;
  }

  private static String combineServerPath(String serverBase, String localBase, String selectedLocalPath) {
    String normalizedServerBase = normalizeServerPath(serverBase);
    String normalizedLocalBase = normalizeLocalPath(localBase);
    String normalizedSelected = normalizeLocalPath(selectedLocalPath);
    if (normalizedServerBase == null || normalizedLocalBase == null || normalizedSelected == null) {
      return null;
    }
    String remainder = normalizedSelected.length() > normalizedLocalBase.length()
        ? normalizedSelected.substring(normalizedLocalBase.length())
        : "";
    while (remainder.startsWith("/")) {
      remainder = remainder.substring(1);
    }
    if (remainder.length() == 0) {
      return normalizedServerBase;
    }
    return "$/".equals(normalizedServerBase)
        ? "$/" + remainder
        : normalizedServerBase + "/" + remainder;
  }

  private static String localPathByServerPath(String localBase, String serverBase, String selectedServerPath) {
    String normalizedLocalBase = normalizeLocalPath(localBase);
    String normalizedServerBase = normalizeServerPath(serverBase);
    String normalizedSelected = normalizeServerPath(selectedServerPath);
    if (normalizedLocalBase == null || normalizedServerBase == null || normalizedSelected == null) {
      return localBase;
    }
    String remainder = normalizedSelected.length() > normalizedServerBase.length()
        ? normalizedSelected.substring(normalizedServerBase.length())
        : "";
    while (remainder.startsWith("/")) {
      remainder = remainder.substring(1);
    }
    return remainder.length() == 0 ? normalizedLocalBase : normalizedLocalBase + "/" + remainder;
  }

  private static String normalizeServerPath(String value) {
    if (StringUtil.isEmptyOrSpaces(value)) {
      return null;
    }
    String result = value.trim().replace('\\', '/');
    while (result.contains("//")) {
      result = result.replace("//", "/");
    }
    while (result.length() > 2 && result.endsWith("/")) {
      result = result.substring(0, result.length() - 1);
    }
    return result.startsWith("$/") ? result : null;
  }

  private static boolean isServerPathUnderOrEqual(String path, String basePath) {
    String selected = normalizeServerPath(path);
    String base = normalizeServerPath(basePath);
    if (selected == null || base == null) {
      return false;
    }
    if (selected.equalsIgnoreCase(base)) {
      return true;
    }
    if ("$/".equals(base)) {
      return selected.startsWith("$/");
    }
    return selected.regionMatches(true, 0, base + "/", 0, base.length() + 1);
  }

  private static boolean sameUri(URI expected, URI actual) {
    if (expected == null || actual == null) {
      return false;
    }
    return normalizeUriText(expected).equalsIgnoreCase(normalizeUriText(actual));
  }

  private static String normalizeUriText(URI uri) {
    String value = uri.toString().trim();
    while (value.endsWith("/") && value.length() > "https://x".length()) {
      value = value.substring(0, value.length() - 1);
    }
    return value;
  }

  private static boolean sameText(String expected, String actual) {
    return StringUtil.isEmptyOrSpaces(expected)
        || (!StringUtil.isEmptyOrSpaces(actual) && expected.trim().equalsIgnoreCase(actual.trim()));
  }

  private static boolean isUnderOrEqual(String path, String basePath) {
    String selected = normalizeLocalPathForComparison(path);
    String base = normalizeLocalPathForComparison(basePath);
    if (selected == null || base == null) {
      return false;
    }
    return selected.equals(base) || selected.startsWith(base + "/");
  }

  private static int normalizedLength(String path) {
    String normalized = normalizeLocalPathForComparison(path);
    return normalized == null ? -1 : normalized.length();
  }

  private static String normalizeLocalPathForComparison(String value) {
    String normalized = normalizeLocalPath(value);
    if (normalized == null) {
      return null;
    }
    return hasWindowsDrivePrefix(normalized) ? normalized.toLowerCase(java.util.Locale.ROOT) : normalized;
  }

  private static String normalizeLocalPath(String value) {
    if (StringUtil.isEmptyOrSpaces(value)) {
      return null;
    }
    String result = value.trim().replace('\\', '/');
    while (result.contains("//")) {
      result = result.replace("//", "/");
    }
    while (result.length() > 1 && result.endsWith("/")) {
      result = result.substring(0, result.length() - 1);
    }
    return result;
  }

  private static boolean hasWindowsDrivePrefix(String value) {
    return value.length() > 2
        && Character.isLetter(value.charAt(0))
        && value.charAt(1) == ':'
        && value.charAt(2) == '/';
  }

  @Nullable
  private static URI uri(String value) {
    try {
      return StringUtil.isEmptyOrSpaces(value) ? null : new URI(value.trim());
    } catch (URISyntaxException e) {
      return null;
    } catch (RuntimeException e) {
      return null;
    }
  }

  interface WorkspaceOwnerResolver {
    @Nullable
    String ownerFor(@NotNull RestTfvcWorkspaceMapping mapping);
  }

  public static final class ExplicitMapping {
    private final WorkspaceInfo workspace;
    private final FilePath localPath;
    private final String serverPath;

    private ExplicitMapping(@NotNull WorkspaceInfo workspace,
                            @NotNull FilePath localPath,
                            @NotNull String serverPath) {
      this.workspace = workspace;
      this.localPath = localPath;
      this.serverPath = serverPath;
    }

    @NotNull
    public WorkspaceInfo getWorkspace() {
      return workspace;
    }

    @NotNull
    public FilePath getLocalPath() {
      return localPath;
    }

    @NotNull
    public String getServerPath() {
      return serverPath;
    }
  }

  static final class ProjectOwnerResolver implements WorkspaceOwnerResolver {
    @Nullable
    public String ownerFor(@NotNull RestTfvcWorkspaceMapping mapping) {
      URI uri = uri(mapping.getServerUri());
      if (uri == null) {
        return null;
      }
      Credentials credentials = TFSConfigurationManager.getInstance().getCredentials(uri);
      return credentials == null ? null : credentials.getQualifiedUsername();
    }
  }

  private static final class AnnotationOwnerResolver implements WorkspaceOwnerResolver {
    private final WorkspaceOwnerResolver preferredOwnerResolver;

    private AnnotationOwnerResolver(@NotNull WorkspaceOwnerResolver preferredOwnerResolver) {
      this.preferredOwnerResolver = preferredOwnerResolver;
    }

    @NotNull
    public String ownerFor(@NotNull RestTfvcWorkspaceMapping mapping) {
      String owner = preferredOwnerResolver.ownerFor(mapping);
      return StringUtil.isEmptyOrSpaces(owner) ? EXPLICIT_MAPPING_OWNER : owner;
    }
  }

  private static final class MappingCandidate {
    private final RestTfvcWorkspaceMapping mapping;
    private final int mappingLocalPathLength;

    private MappingCandidate(RestTfvcWorkspaceMapping mapping, int mappingLocalPathLength, boolean childMapping) {
      this.mapping = mapping;
      this.mappingLocalPathLength = mappingLocalPathLength;
    }
  }

  private static final class MappingMatch {
    private final RestTfvcWorkspaceMapping mapping;
    private final FilePath localPath;
    private final String serverPath;

    private MappingMatch(RestTfvcWorkspaceMapping mapping, FilePath localPath, String serverPath) {
      this.mapping = mapping;
      this.localPath = localPath;
      this.serverPath = serverPath;
    }
  }

  private static final class WorkspaceKey {
    private final URI serverUri;
    private final String workspaceName;
    private final String owner;

    @Nullable
    private static WorkspaceKey from(RestTfvcWorkspaceMapping mapping, String owner) {
      URI serverUri = uri(mapping.getServerUri());
      return serverUri == null || StringUtil.isEmptyOrSpaces(mapping.getWorkspaceName())
          ? null
          : new WorkspaceKey(serverUri, mapping.getWorkspaceName().trim(), owner);
    }

    private WorkspaceKey(URI serverUri, String workspaceName, String owner) {
      this.serverUri = serverUri;
      this.workspaceName = workspaceName;
      this.owner = owner;
    }

    public boolean equals(Object o) {
      if (this == o) {
        return true;
      }
      if (!(o instanceof WorkspaceKey)) {
        return false;
      }
      WorkspaceKey that = (WorkspaceKey)o;
      return serverUri.equals(that.serverUri)
          && workspaceName.equalsIgnoreCase(that.workspaceName)
          && owner.equalsIgnoreCase(that.owner);
    }

    public int hashCode() {
      int result = serverUri.hashCode();
      result = 31 * result + workspaceName.toLowerCase(java.util.Locale.ROOT).hashCode();
      result = 31 * result + owner.toLowerCase(java.util.Locale.ROOT).hashCode();
      return result;
    }
  }

  private static final class WorkspaceGroup {
    private final WorkspaceInfo workspace;
    private final List<ItemPath> paths = new ArrayList<ItemPath>();
    private final Map<String, Boolean> workingFolders = new HashMap<String, Boolean>();

    private WorkspaceGroup(WorkspaceKey key) {
      ServerInfo server = new ServerInfo(key.serverUri, "explicit-rest-mapping:" + key.serverUri, new TfsBeansHolder(key.serverUri));
      workspace = new WorkspaceInfo(
          server,
          key.workspaceName,
          key.owner,
          Workstation.getComputerName(),
          "Explicit REST local mapping",
          java.util.Calendar.getInstance(),
          true,
          null,
          null,
          0);
    }

    private void addWorkingFolder(RestTfvcWorkspaceMapping mapping) {
      String localPath = normalizeLocalPathForComparison(mapping.getLocalPath());
      String serverPath = normalizeServerPath(mapping.getServerPath());
      if (localPath == null || serverPath == null || workingFolders.containsKey(localPath + "\n" + serverPath)) {
        return;
      }
      workspace.addWorkingFolderInfo(new WorkingFolderInfo(
          WorkingFolderInfo.Status.Active,
          new LocalFilePath(mapping.getLocalPath(), true),
          serverPath));
      workingFolders.put(localPath + "\n" + serverPath, Boolean.TRUE);
    }

    private void addPath(FilePath localPath, String serverPath) {
      paths.add(new ItemPath(localPath, serverPath));
    }
  }
}
