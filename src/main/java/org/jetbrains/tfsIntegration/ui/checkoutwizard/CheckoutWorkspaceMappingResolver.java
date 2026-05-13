package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;

public final class CheckoutWorkspaceMappingResolver {
  private static final String DEFAULT_UNSUPPORTED_MESSAGE =
      "No source-owned local workspace mapping source is available yet.";

  private final MappingSource source;

  public CheckoutWorkspaceMappingResolver() {
    this(unsupportedSource(DEFAULT_UNSUPPORTED_MESSAGE));
  }

  public CheckoutWorkspaceMappingResolver(MappingSource source) {
    this.source = source == null ? unsupportedSource(DEFAULT_UNSUPPORTED_MESSAGE) : source;
  }

  public static CheckoutWorkspaceMappingResolver fromMappings(final List<CheckoutWorkspaceMapping> mappings,
                                                              final String sourceDescription) {
    return new CheckoutWorkspaceMappingResolver(new MappingSource() {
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

  public static MappingSource unsupportedSource(final String description) {
    return new MappingSource() {
      @Override
      public List<CheckoutWorkspaceMapping> loadMappings() {
        return null;
      }

      @Override
      public String describe() {
        return cleanSourceDescription(description);
      }
    };
  }

  public CheckoutWorkspaceMappingResult resolve(String selectedServerPath) {
    String normalizedPath;
    try {
      normalizedPath = CheckoutServerPathEntry.normalize(selectedServerPath);
    } catch (RuntimeException e) {
      return CheckoutWorkspaceMappingResult.error(
          selectedServerPath,
          sourceDescription(),
          "Invalid TFVC server path.",
          SecretRedactor.redact(e.getClass().getName() + ": " + e.getMessage()));
    }

    String sourceDescription = sourceDescription();
    List<CheckoutWorkspaceMapping> mappings;
    try {
      mappings = source.loadMappings();
    } catch (RuntimeException e) {
      return CheckoutWorkspaceMappingResult.error(
          normalizedPath,
          sourceDescription,
          "Workspace mapping lookup failed.",
          SecretRedactor.redact(e.getClass().getName() + ": " + e.getMessage()));
    }
    if (mappings == null) {
      return CheckoutWorkspaceMappingResult.unsupported(
          normalizedPath,
          sourceDescription,
          DEFAULT_UNSUPPORTED_MESSAGE,
          "No source-owned mapping source: " + sourceDescription);
    }
    if (mappings.isEmpty()) {
      return CheckoutWorkspaceMappingResult.unknown(normalizedPath, sourceDescription);
    }

    int bestLength = -1;
    List<CheckoutWorkspaceMapping> best = new ArrayList<CheckoutWorkspaceMapping>();
    for (CheckoutWorkspaceMapping mapping : mappings) {
      if (mapping == null || !serverPathMatches(mapping.getServerPath(), normalizedPath)) {
        continue;
      }
      int length = mapping.getServerPath().length();
      if (length > bestLength) {
        bestLength = length;
        best.clear();
      }
      if (length == bestLength) {
        best.add(mapping);
      }
    }

    if (best.isEmpty()) {
      return CheckoutWorkspaceMappingResult.unknown(normalizedPath, sourceDescription);
    }
    for (CheckoutWorkspaceMapping mapping : best) {
      if (!mapping.isActive()) {
        return CheckoutWorkspaceMappingResult.unsupported(
            normalizedPath,
            sourceDescription,
            "Selected server path is under a cloaked workspace mapping.",
            "Cloaked mapping matched selected path from " + sourceDescription);
      }
    }
    if (best.size() > 1) {
      return CheckoutWorkspaceMappingResult.ambiguous(normalizedPath, sourceDescription);
    }

    CheckoutWorkspaceMapping mapping = best.get(0);
    String localPath = combineLocalPath(mapping.getLocalPath(), mapping.getServerPath(), normalizedPath);
    if (localPath == null || localPath.isEmpty()) {
      return CheckoutWorkspaceMappingResult.error(
          normalizedPath,
          sourceDescription,
          "Known workspace mapping has no local path.",
          "Empty local path for mapping from " + sourceDescription);
    }
    return CheckoutWorkspaceMappingResult.known(
        normalizedPath,
        localPath,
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

  private static String cleanSourceDescription(String sourceDescription) {
    if (sourceDescription == null || sourceDescription.trim().isEmpty()) {
      return "unspecified source";
    }
    return SecretRedactor.redact(sourceDescription.trim());
  }

  private static boolean serverPathMatches(String mappingServerPath, String selectedServerPath) {
    String mapping = CheckoutServerPathEntry.normalize(mappingServerPath);
    String selected = CheckoutServerPathEntry.normalize(selectedServerPath);
    if ("$/".equals(mapping)) {
      return selected.startsWith("$/");
    }
    return selected.equalsIgnoreCase(mapping)
        || selected.toLowerCase(Locale.ROOT).startsWith((mapping + "/").toLowerCase(Locale.ROOT));
  }

  private static String combineLocalPath(String localBase, String serverBase, String selectedServerPath) {
    if (localBase == null || localBase.trim().isEmpty()) {
      return null;
    }
    String normalizedBase = CheckoutServerPathEntry.normalize(serverBase);
    String normalizedSelected = CheckoutServerPathEntry.normalize(selectedServerPath);
    String remainder = normalizedSelected.length() > normalizedBase.length()
        ? normalizedSelected.substring(normalizedBase.length())
        : "";
    while (remainder.startsWith("/")) {
      remainder = remainder.substring(1);
    }
    if (remainder.isEmpty()) {
      return localBase;
    }
    return new File(localBase, remainder.replace("/", File.separator)).getPath();
  }

  public interface MappingSource {
    List<CheckoutWorkspaceMapping> loadMappings();

    String describe();
  }
}
