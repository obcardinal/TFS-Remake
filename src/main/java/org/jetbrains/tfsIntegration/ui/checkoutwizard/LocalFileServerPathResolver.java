package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;

public final class LocalFileServerPathResolver {
  private static final String DEFAULT_UNSUPPORTED_MESSAGE =
      "No source-owned local workspace mapping source is available yet.";

  private final CheckoutWorkspaceMappingResolver.MappingSource source;

  public LocalFileServerPathResolver() {
    this(CheckoutWorkspaceMappingResolver.unsupportedSource(DEFAULT_UNSUPPORTED_MESSAGE));
  }

  public LocalFileServerPathResolver(CheckoutWorkspaceMappingResolver.MappingSource source) {
    this.source = source == null
        ? CheckoutWorkspaceMappingResolver.unsupportedSource(DEFAULT_UNSUPPORTED_MESSAGE)
        : source;
  }

  public static LocalFileServerPathResolver fromMappings(final List<CheckoutWorkspaceMapping> mappings,
                                                         final String sourceDescription) {
    return new LocalFileServerPathResolver(new CheckoutWorkspaceMappingResolver.MappingSource() {
      @Override
      public List<CheckoutWorkspaceMapping> loadMappings() {
        return mappings == null ? null : Collections.unmodifiableList(mappings);
      }

      @Override
      public String describe() {
        return cleanSourceDescription(sourceDescription);
      }
    });
  }

  public LocalFileServerPathResult resolve(String localPath) {
    String normalizedLocalPath = normalizeLocalPath(localPath);
    String sourceDescription = sourceDescription();
    if (normalizedLocalPath == null || normalizedLocalPath.isEmpty()) {
      return LocalFileServerPathResult.error(
          localPath,
          sourceDescription,
          "Selected local path is not available.",
          "Empty local path for local-file server path resolver.");
    }

    List<CheckoutWorkspaceMapping> mappings;
    try {
      mappings = source.loadMappings();
    } catch (RuntimeException e) {
      return LocalFileServerPathResult.error(
          normalizedLocalPath,
          sourceDescription,
          "Local-file mapping lookup failed.",
          SecretRedactor.redact(e.getClass().getName() + ": " + e.getMessage()));
    }
    if (mappings == null) {
      return LocalFileServerPathResult.unsupported(
          normalizedLocalPath,
          sourceDescription,
          DEFAULT_UNSUPPORTED_MESSAGE,
          "No source-owned mapping source: " + sourceDescription);
    }
    if (mappings.isEmpty()) {
      return LocalFileServerPathResult.unknown(normalizedLocalPath, sourceDescription);
    }

    int bestLength = -1;
    List<CheckoutWorkspaceMapping> best = new ArrayList<CheckoutWorkspaceMapping>();
    for (CheckoutWorkspaceMapping mapping : mappings) {
      if (mapping == null || !localPathMatches(mapping.getLocalPath(), normalizedLocalPath)) {
        continue;
      }
      int length = normalizeLocalPath(mapping.getLocalPath()).length();
      if (length > bestLength) {
        bestLength = length;
        best.clear();
      }
      if (length == bestLength) {
        best.add(mapping);
      }
    }

    if (best.isEmpty()) {
      return LocalFileServerPathResult.unknown(normalizedLocalPath, sourceDescription);
    }
    for (CheckoutWorkspaceMapping mapping : best) {
      if (!mapping.isActive()) {
        return LocalFileServerPathResult.unsupported(
            normalizedLocalPath,
            sourceDescription,
            "Selected local file is under a cloaked workspace mapping.",
            "Cloaked mapping matched selected local path from " + sourceDescription);
      }
    }
    if (best.size() > 1) {
      return LocalFileServerPathResult.ambiguous(normalizedLocalPath, sourceDescription);
    }

    CheckoutWorkspaceMapping mapping = best.get(0);
    String serverPath = combineServerPath(mapping.getServerPath(), mapping.getLocalPath(), normalizedLocalPath);
    if (serverPath == null || serverPath.isEmpty()) {
      return LocalFileServerPathResult.error(
          normalizedLocalPath,
          sourceDescription,
          "Known workspace mapping has no TFVC server path.",
          "Empty server path for local-file mapping from " + sourceDescription);
    }
    return LocalFileServerPathResult.known(
        normalizedLocalPath,
        serverPath,
        mapping.getWorkspaceName(),
        sourceDescription);
  }

  private String sourceDescription() {
    try {
      return cleanSourceDescription(source.describe());
    } catch (RuntimeException e) {
      return "unavailable mapping source";
    }
  }

  private static boolean localPathMatches(String mappingLocalPath, String selectedLocalPath) {
    String mapping = normalizeLocalPath(mappingLocalPath);
    String selected = normalizeLocalPath(selectedLocalPath);
    if (mapping == null || selected == null) {
      return false;
    }
    if ("/".equals(mapping)) {
      return selected.startsWith("/");
    }
    return selected.equals(mapping) || selected.startsWith(mapping + "/");
  }

  private static String combineServerPath(String serverBase, String localBase, String selectedLocalPath) {
    String normalizedServerBase = CheckoutServerPathEntry.normalize(serverBase);
    String normalizedLocalBase = normalizeLocalPath(localBase);
    String normalizedSelected = normalizeLocalPath(selectedLocalPath);
    if (normalizedLocalBase == null || normalizedSelected == null) {
      return null;
    }
    String remainder = normalizedSelected.length() > normalizedLocalBase.length()
        ? normalizedSelected.substring(normalizedLocalBase.length())
        : "";
    while (remainder.startsWith("/")) {
      remainder = remainder.substring(1);
    }
    if (remainder.isEmpty()) {
      return normalizedServerBase;
    }
    if ("$/".equals(normalizedServerBase)) {
      return "$/" + remainder;
    }
    return normalizedServerBase + "/" + remainder;
  }

  private static String cleanSourceDescription(String sourceDescription) {
    if (sourceDescription == null || sourceDescription.trim().isEmpty()) {
      return "unspecified source";
    }
    return SecretRedactor.redact(sourceDescription.trim());
  }

  static String normalizeLocalPath(String localPath) {
    if (localPath == null || localPath.trim().isEmpty()) {
      return null;
    }
    String value = localPath.trim().replace('\\', '/');
    while (value.contains("//")) {
      value = value.replace("//", "/");
    }
    while (value.length() > 1 && value.endsWith("/")) {
      value = value.substring(0, value.length() - 1);
    }
    return value;
  }
}
