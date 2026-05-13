package org.jetbrains.tfsIntegration.ui;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.jetbrains.tfsIntegration.core.RestTfvcLocalServerPathMappingProvider;
import org.jetbrains.tfsIntegration.core.RestTfvcLocalServerPathMappingResult;
import org.jetbrains.tfsIntegration.core.RestTfvcWorkspaceMapping;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcIdeCheckinInput;

public final class RestTfvcWorkspaceMappingValidator {
  private RestTfvcWorkspaceMappingValidator() {
  }

  public static RestTfvcWorkspaceMappingValidationResult validateMappings(List<RestTfvcWorkspaceMapping> mappings) {
    if (mappings == null || mappings.isEmpty()) {
      return RestTfvcWorkspaceMappingValidationResult.valid();
    }
    Set<String> activeLocalRoots = new HashSet<String>();
    Set<String> activeTuples = new HashSet<String>();
    for (RestTfvcWorkspaceMapping mapping : mappings) {
      RestTfvcWorkspaceMappingValidationResult rowResult = validateMapping(mapping);
      if (!rowResult.isValid()) {
        return rowResult;
      }
      if (mapping == null || !mapping.isActive()) {
        continue;
      }
      String localRoot = normalizeLocalPath(mapping.getLocalPath()).toLowerCase(Locale.ROOT);
      String tuple = normalize(mapping.getServerUri()) + "\n"
          + normalize(mapping.getWorkspaceName()) + "\n"
          + normalizeServerPath(mapping.getServerPath()).toLowerCase(Locale.ROOT) + "\n"
          + localRoot;
      if (!activeTuples.add(tuple)) {
        return RestTfvcWorkspaceMappingValidationResult.invalid(
            RestTfvcWorkspaceMappingValidationResult.Kind.DUPLICATE_ACTIVE_MAPPING,
            "Duplicate active REST check-in mapping.");
      }
      if (!activeLocalRoots.add(localRoot)) {
        return RestTfvcWorkspaceMappingValidationResult.invalid(
            RestTfvcWorkspaceMappingValidationResult.Kind.AMBIGUOUS_ACTIVE_LOCAL_PATH,
            "Ambiguous active REST check-in mappings use the same local path.");
      }
    }
    return RestTfvcWorkspaceMappingValidationResult.valid();
  }

  public static List<RestTfvcWorkspaceMapping> deactivateActiveLocalRootConflicts(
      List<RestTfvcWorkspaceMapping> mappings,
      RestTfvcWorkspaceMapping preferredMapping) {
    List<RestTfvcWorkspaceMapping> result = new ArrayList<RestTfvcWorkspaceMapping>();
    String preferredLocalRoot = activeLocalRoot(preferredMapping);
    for (RestTfvcWorkspaceMapping mapping : safeList(mappings)) {
      RestTfvcWorkspaceMapping normalized = normalize(mapping);
      if (normalized != null && preferredLocalRoot != null && preferredLocalRoot.equals(activeLocalRoot(normalized))) {
        result.add(copyWithActive(normalized, false));
      } else if (normalized != null) {
        result.add(normalized);
      }
    }
    return result;
  }

  public static List<RestTfvcWorkspaceMapping> deactivateDuplicateActiveLocalRoots(
      List<RestTfvcWorkspaceMapping> mappings) {
    List<RestTfvcWorkspaceMapping> result = new ArrayList<RestTfvcWorkspaceMapping>();
    Set<String> seenActiveLocalRoots = new HashSet<String>();
    for (RestTfvcWorkspaceMapping mapping : safeList(mappings)) {
      RestTfvcWorkspaceMapping normalized = normalize(mapping);
      if (normalized == null) {
        continue;
      }
      String localRoot = activeLocalRoot(normalized);
      if (localRoot != null && !seenActiveLocalRoots.add(localRoot)) {
        result.add(copyWithActive(normalized, false));
      } else {
        result.add(normalized);
      }
    }
    return result;
  }

  public static RestTfvcWorkspaceMappingValidationResult validateMapping(RestTfvcWorkspaceMapping mapping) {
    if (mapping == null) {
      return RestTfvcWorkspaceMappingValidationResult.invalid("Mapping is empty.");
    }
    if (isBlank(mapping.getServerUri())) {
      return RestTfvcWorkspaceMappingValidationResult.invalid("Server URI is required.");
    }
    URI uri = RestTfsServerConfigurationValidator.normalizeServerUri(mapping.getServerUri());
    if (uri == null) {
      return RestTfvcWorkspaceMappingValidationResult.invalid("Server URI must be an absolute http(s) URI.");
    }
    try {
      URI rawUri = new URI(mapping.getServerUri().trim());
      if (rawUri.getUserInfo() != null || rawUri.getRawQuery() != null || rawUri.getRawFragment() != null) {
        return RestTfvcWorkspaceMappingValidationResult.invalid("Server URI must not contain user info, query, or fragment.");
      }
    } catch (URISyntaxException e) {
      return RestTfvcWorkspaceMappingValidationResult.invalid("Server URI is invalid.");
    } catch (IllegalArgumentException e) {
      return RestTfvcWorkspaceMappingValidationResult.invalid("Server URI is invalid.");
    }
    if (isBlank(mapping.getWorkspaceName())) {
      return RestTfvcWorkspaceMappingValidationResult.invalid("Workspace name is required.");
    }
    if (isBlank(mapping.getServerPath())) {
      return RestTfvcWorkspaceMappingValidationResult.invalid("TFVC server path is required.");
    }
    if (!normalizeServerPath(mapping.getServerPath()).startsWith("$/")) {
      return RestTfvcWorkspaceMappingValidationResult.invalid("TFVC server path must start with $/.");
    }
    if (isBlank(mapping.getLocalPath())) {
      return RestTfvcWorkspaceMappingValidationResult.invalid("Local path is required.");
    }
    try {
      Path localPath = Path.of(mapping.getLocalPath()).normalize();
      if (!localPath.isAbsolute()) {
        return RestTfvcWorkspaceMappingValidationResult.invalid("Local path must be absolute.");
      }
    } catch (InvalidPathException e) {
      return RestTfvcWorkspaceMappingValidationResult.invalid("Local path is invalid.");
    }
    return RestTfvcWorkspaceMappingValidationResult.valid();
  }

  public static RestTfvcWorkspaceMapping normalize(RestTfvcWorkspaceMapping mapping) {
    if (mapping == null) {
      return null;
    }
    return new RestTfvcWorkspaceMapping(
        normalizeServerUri(mapping.getServerUri()),
        trim(mapping.getWorkspaceName()),
        normalizeServerPath(mapping.getServerPath()),
        normalizeLocalPath(mapping.getLocalPath()),
        mapping.isActive());
  }

  public static RestTfvcWorkspaceMappingValidationResult validateLocally(List<RestTfvcWorkspaceMapping> mappings,
                                                                         RestTfvcWorkspaceMapping selectedMapping) {
    RestTfvcWorkspaceMappingValidationResult result = validateMappings(mappings);
    if (!result.isValid()) {
      return result;
    }
    if (selectedMapping == null || isBlank(selectedMapping.getLocalPath())) {
      return RestTfvcWorkspaceMappingValidationResult.invalid("Select a mapping to validate locally.");
    }
    try {
      Path selectedRoot = Path.of(selectedMapping.getLocalPath()).normalize();
      if (!Files.exists(selectedRoot)) {
        return RestTfvcWorkspaceMappingValidationResult.invalid("Local path does not exist.");
      }
      if (!Files.isDirectory(selectedRoot)) {
        return RestTfvcWorkspaceMappingValidationResult.invalid("Local path must be a directory.");
      }
    } catch (InvalidPathException e) {
      return RestTfvcWorkspaceMappingValidationResult.invalid("Local path is invalid.");
    }
    RestTfvcLocalServerPathMappingResult mappingResult =
        RestTfvcLocalServerPathMappingProvider.fromMappings(mappings, "REST check-in mapping configuration")
            .resolveMappingsForChanges(java.util.Collections.singletonList(
                RestTfvcIdeCheckinInput.FileChange.edit(Path.of(selectedMapping.getLocalPath()))));
    if (!mappingResult.isKnown()) {
      return RestTfvcWorkspaceMappingValidationResult.invalid(mappingResult.getMessage());
    }
    return RestTfvcWorkspaceMappingValidationResult.valid();
  }

  static String normalizeLocalPath(String localPath) {
    if (localPath == null) {
      return "";
    }
    try {
      return Path.of(localPath.trim()).normalize().toString();
    } catch (InvalidPathException e) {
      return localPath.trim();
    }
  }

  private static String normalizeServerPath(String serverPath) {
    if (serverPath == null) {
      return "";
    }
    String path = serverPath.trim().replace('\\', '/');
    while (path.endsWith("/") && path.length() > 2) {
      path = path.substring(0, path.length() - 1);
    }
    return path;
  }

  private static String trim(String value) {
    return value == null ? null : value.trim();
  }

  private static List<RestTfvcWorkspaceMapping> safeList(List<RestTfvcWorkspaceMapping> mappings) {
    return mappings == null ? java.util.Collections.<RestTfvcWorkspaceMapping>emptyList() : mappings;
  }

  private static String activeLocalRoot(RestTfvcWorkspaceMapping mapping) {
    if (mapping == null || !mapping.isActive()) {
      return null;
    }
    return normalizeLocalPath(mapping.getLocalPath()).toLowerCase(Locale.ROOT);
  }

  private static RestTfvcWorkspaceMapping copyWithActive(RestTfvcWorkspaceMapping mapping, boolean active) {
    return new RestTfvcWorkspaceMapping(
        mapping.getServerUri(),
        mapping.getWorkspaceName(),
        mapping.getServerPath(),
        mapping.getLocalPath(),
        active);
  }

  private static String normalizeServerUri(String value) {
    URI uri = RestTfsServerConfigurationValidator.normalizeServerUri(value);
    return uri == null ? trim(value) : uri.toString();
  }

  private static String normalize(String value) {
    return value == null ? "" : value.trim();
  }

  private static boolean isBlank(String value) {
    return value == null || value.trim().isEmpty();
  }
}
