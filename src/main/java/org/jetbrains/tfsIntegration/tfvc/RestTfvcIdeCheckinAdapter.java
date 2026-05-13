package org.jetbrains.tfsIntegration.tfvc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

public final class RestTfvcIdeCheckinAdapter {
  private static final long MAX_INLINE_TEXT_BYTES = 1024L * 1024L;

  private final RestTfvcCheckinFeatureGate gate;
  private final RestTfvcCheckinService service;

  public RestTfvcIdeCheckinAdapter(RestTfvcCheckinFeatureGate gate, RestTfvcCheckinService service) {
    this.gate = gate == null ? RestTfvcCheckinFeatureGate.fromEnvironment() : gate;
    this.service = service;
  }

  public RestTfvcIdeCheckinResult run(RestTfvcIdeCheckinInput input) {
    if (!gate.isEnabled()) {
      return RestTfvcIdeCheckinResult.unsupported(
          RestTfvcIdeCheckinResult.UnsupportedReason.DISABLED_BY_GATE,
          "REST TFVC IDE check-in prototype is disabled.",
          "Enable " + RestTfvcCheckinFeatureGate.ENABLED_PROPERTY + " or " + RestTfvcCheckinFeatureGate.ENABLED_ENV + " to run validation.");
    }
    RestTfvcIdeCheckinResult validation = validateInput(input);
    if (validation != null) {
      return validation;
    }

    RestTfvcCheckinRequest request = buildRequest(input);
    if (request == null) {
      return RestTfvcIdeCheckinResult.unsupported(
          RestTfvcIdeCheckinResult.UnsupportedReason.NO_SAFE_MAPPING,
          "REST TFVC check-in could not build a safe request.",
          "Request builder returned null after validation.");
    }
    if (!gate.shouldExecuteLive()) {
      return RestTfvcIdeCheckinResult.dryRun(request);
    }
    if (service == null) {
      return RestTfvcIdeCheckinResult.unsupported(
          RestTfvcIdeCheckinResult.UnsupportedReason.NO_REST_CLIENT,
          "REST TFVC check-in is unavailable because no REST client is configured.",
          "RestTfvcCheckinService is not available.");
    }

    RestTfvcCheckinResult serviceResult = service.checkin(request);
    if (serviceResult.isSuccess()) {
      return RestTfvcIdeCheckinResult.success(request, serviceResult);
    }
    return mapServiceFailure(request, serviceResult);
  }

  private RestTfvcIdeCheckinResult validateInput(RestTfvcIdeCheckinInput input) {
    if (input == null) {
      return unsupported(RestTfvcIdeCheckinResult.UnsupportedReason.EMPTY_CHANGESET, "REST TFVC check-in input is missing.");
    }
    if (input.getComment().trim().isEmpty()) {
      return unsupported(RestTfvcIdeCheckinResult.UnsupportedReason.MISSING_COMMIT_MESSAGE, "REST TFVC check-in requires a commit message.");
    }
    if (input.getChanges().isEmpty()) {
      return unsupported(RestTfvcIdeCheckinResult.UnsupportedReason.EMPTY_CHANGESET, "REST TFVC check-in requires at least one edited or added file.");
    }
    if (input.getPolicyFailureCount() > 0) {
      return unsupported(RestTfvcIdeCheckinResult.UnsupportedReason.POLICY_FAILURES_PRESENT, "REST TFVC check-in v1 refuses policy failures.");
    }
    if (input.getRequiredCheckinNoteCount() > 0) {
      return unsupported(RestTfvcIdeCheckinResult.UnsupportedReason.REQUIRED_CHECKIN_NOTES_PRESENT, "REST TFVC check-in v1 refuses required check-in notes.");
    }
    if (input.getCheckinNoteCount() > 0) {
      return unsupported(RestTfvcIdeCheckinResult.UnsupportedReason.CHECKIN_NOTES_NOT_SUPPORTED, "REST TFVC check-in v1 does not support check-in notes.");
    }
    if (input.getWorkItemActionCount() > 0) {
      return unsupported(RestTfvcIdeCheckinResult.UnsupportedReason.WORK_ITEM_ACTIONS_NOT_SUPPORTED, "REST TFVC check-in v1 does not support work item actions.");
    }
    if (input.getUnresolvedConflictCount() > 0) {
      return unsupported(RestTfvcIdeCheckinResult.UnsupportedReason.UNRESOLVED_CONFLICTS_PRESENT, "REST TFVC check-in v1 refuses unresolved conflicts.");
    }
    RestTfvcIdeCheckinResult workspaceValidation = validateOneWorkspace(input);
    if (workspaceValidation != null) {
      return workspaceValidation;
    }
    for (RestTfvcIdeCheckinInput.FileChange change : input.getChanges()) {
      RestTfvcIdeCheckinResult changeValidation = validateChangeMetadata(input, change);
      if (changeValidation != null) {
        return changeValidation;
      }
    }
    for (RestTfvcIdeCheckinInput.FileChange change : input.getChanges()) {
      RestTfvcIdeCheckinResult contentValidation = validateChangeContent(change);
      if (contentValidation != null) {
        return contentValidation;
      }
    }
    return null;
  }

  private RestTfvcIdeCheckinResult validateOneWorkspace(RestTfvcIdeCheckinInput input) {
    if (input.getMappings().isEmpty()) {
      return unsupported(RestTfvcIdeCheckinResult.UnsupportedReason.NO_SAFE_MAPPING, "REST TFVC check-in requires a source-owned workspace mapping.");
    }
    Set<String> workspaces = new HashSet<String>();
    for (RestTfvcIdeCheckinInput.WorkspaceMapping mapping : input.getMappings()) {
      if (mapping.getWorkspaceName() != null) {
        workspaces.add(mapping.getWorkspaceName());
      }
    }
    if (workspaces.size() > 1) {
      return unsupported(RestTfvcIdeCheckinResult.UnsupportedReason.MULTIPLE_WORKSPACES, "REST TFVC check-in v1 supports exactly one workspace.");
    }
    return null;
  }

  private RestTfvcIdeCheckinResult validateChangeMetadata(RestTfvcIdeCheckinInput input, RestTfvcIdeCheckinInput.FileChange change) {
    if (change.getKind() != RestTfvcIdeCheckinInput.ChangeKind.EDIT
        && change.getKind() != RestTfvcIdeCheckinInput.ChangeKind.ADD) {
      return unsupported(RestTfvcIdeCheckinResult.UnsupportedReason.UNSUPPORTED_CHANGE_TYPE, "REST TFVC check-in v1 supports edited and added files only.");
    }
    Path localPath = change.getLocalPath();
    if (localPath == null) {
      return unsupported(RestTfvcIdeCheckinResult.UnsupportedReason.LOCAL_CONTENT_UNAVAILABLE, "REST TFVC check-in requires a local file path.");
    }
    MappingResult mapping = resolveMapping(input, localPath);
    if (!mapping.isKnown()) {
      return RestTfvcIdeCheckinResult.unsupported(mapping.reason, mapping.message, mapping.diagnostic);
    }
    return null;
  }

  private RestTfvcIdeCheckinResult validateChangeContent(RestTfvcIdeCheckinInput.FileChange change) {
    Path localPath = change.getLocalPath();
    try {
      if (!Files.isRegularFile(localPath)) {
        return unsupported(RestTfvcIdeCheckinResult.UnsupportedReason.LOCAL_CONTENT_UNAVAILABLE, "REST TFVC check-in can only read regular files.");
      }
      long size = Files.size(localPath);
      if (size > MAX_INLINE_TEXT_BYTES) {
        return unsupported(RestTfvcIdeCheckinResult.UnsupportedReason.FILE_TOO_LARGE, "REST TFVC check-in v1 supports edited text files up to 1 MiB.");
      }
      byte[] bytes = Files.readAllBytes(localPath);
      int encoding = encodingForChange(change, bytes);
      if (!TfvcEncoding.isKnown(encoding)) {
        return unsupported(RestTfvcIdeCheckinResult.UnsupportedReason.UNSUPPORTED_ENCODING_OR_BINARY,
            "REST TFVC check-in v1 could not determine a safe TFVC text encoding.");
      }
    } catch (IOException e) {
      return RestTfvcIdeCheckinResult.unsupported(
          RestTfvcIdeCheckinResult.UnsupportedReason.LOCAL_CONTENT_UNAVAILABLE,
          "REST TFVC check-in could not read local file content.",
          e.getMessage());
    }
    return null;
  }

  private RestTfvcCheckinRequest buildRequest(RestTfvcIdeCheckinInput input) {
    RestTfvcCheckinRequest.Builder builder = RestTfvcCheckinRequest.builder(input.getComment());
    for (RestTfvcIdeCheckinInput.FileChange change : input.getChanges()) {
      MappingResult mapping = resolveMapping(input, change.getLocalPath());
      if (!mapping.isKnown()) {
        return null;
      }
      if (change.getKind() == RestTfvcIdeCheckinInput.ChangeKind.ADD) {
        builder.addChange(RestTfvcCheckinChange.add(mapping.serverPath, change.getLocalPath(), encodingForChange(change)));
      } else {
        builder.addChange(RestTfvcCheckinChange.edit(mapping.serverPath, change.getLocalPath(), encodingForChange(change)));
      }
    }
    return builder.build();
  }

  private MappingResult resolveMapping(RestTfvcIdeCheckinInput input, Path localPath) {
    String selected = normalizePath(localPath);
    int bestLength = -1;
    RestTfvcIdeCheckinInput.WorkspaceMapping best = null;
    boolean ambiguous = false;
    for (RestTfvcIdeCheckinInput.WorkspaceMapping mapping : input.getMappings()) {
      String mappingLocalPath = RestTfvcIdeCheckinInput.normalizeLocalPath(mapping.getLocalPath());
      if (mappingLocalPath == null || !matches(mappingLocalPath, selected)) {
        continue;
      }
      if (!mapping.isActive()) {
        return MappingResult.failed(
            RestTfvcIdeCheckinResult.UnsupportedReason.CLOAKED_MAPPING,
            "REST TFVC check-in refuses files under cloaked workspace mappings.",
            "Cloaked mapping matched local path.");
      }
      int length = mappingLocalPath.length();
      if (length > bestLength) {
        bestLength = length;
        best = mapping;
        ambiguous = false;
      } else if (length == bestLength) {
        ambiguous = true;
      }
    }
    if (best == null) {
      return MappingResult.failed(
          RestTfvcIdeCheckinResult.UnsupportedReason.FILE_OUTSIDE_MAPPING,
          "REST TFVC check-in requires every file to be under a safe workspace mapping.",
          "No mapping matched local path.");
    }
    if (ambiguous) {
      return MappingResult.failed(
          RestTfvcIdeCheckinResult.UnsupportedReason.AMBIGUOUS_MAPPING,
          "REST TFVC check-in refuses ambiguous workspace mappings.",
          "Multiple equally specific mappings matched local path.");
    }
    String serverPath = combineServerPath(best, selected);
    if (serverPath == null || !serverPath.startsWith("$/")) {
      return MappingResult.failed(
          RestTfvcIdeCheckinResult.UnsupportedReason.NO_SAFE_MAPPING,
          "REST TFVC check-in could not derive a valid TFVC server path.",
          "Invalid server path after mapping.");
    }
    return MappingResult.known(serverPath);
  }

  private static RestTfvcIdeCheckinResult mapServiceFailure(RestTfvcCheckinRequest request, RestTfvcCheckinResult serviceResult) {
    RestTfvcIdeCheckinResult.UnsupportedReason reason;
    switch (serviceResult.getKind()) {
      case AUTHENTICATION_FAILED:
        reason = RestTfvcIdeCheckinResult.UnsupportedReason.AUTHENTICATION_FAILED;
        break;
      case PERMISSION_DENIED:
        reason = RestTfvcIdeCheckinResult.UnsupportedReason.PERMISSION_DENIED;
        break;
      case NOT_FOUND:
        reason = RestTfvcIdeCheckinResult.UnsupportedReason.REST_ENDPOINT_NOT_FOUND;
        break;
      case UNSUPPORTED:
      case UNSUPPORTED_CHANGE_TYPE:
        reason = RestTfvcIdeCheckinResult.UnsupportedReason.REST_CREATE_UNSUPPORTED;
        break;
      default:
        reason = RestTfvcIdeCheckinResult.UnsupportedReason.REST_CREATE_FAILED;
    }
    return RestTfvcIdeCheckinResult.failed(reason, serviceResult.getMessage(), serviceResult.getDiagnostic(), request, serviceResult);
  }

  private static RestTfvcIdeCheckinResult unsupported(RestTfvcIdeCheckinResult.UnsupportedReason reason, String message) {
    return RestTfvcIdeCheckinResult.unsupported(reason, message, message);
  }

  private static int encodingForChange(RestTfvcIdeCheckinInput.FileChange change) {
    try {
      return encodingForChange(change, Files.readAllBytes(change.getLocalPath()));
    } catch (IOException e) {
      return TfvcEncoding.UNKNOWN_ENCODING;
    } catch (RuntimeException e) {
      return TfvcEncoding.UNKNOWN_ENCODING;
    }
  }

  private static int encodingForChange(RestTfvcIdeCheckinInput.FileChange change, byte[] bytes) {
    int encoding = change.getEncoding();
    if (TfvcEncoding.isKnown(encoding)) {
      return TfvcEncoding.canDecode(bytes, encoding) ? encoding : TfvcEncoding.UNKNOWN_ENCODING;
    }
    return TfvcEncoding.canDecode(bytes, TfvcEncoding.UTF8_CODE_PAGE)
        ? TfvcEncoding.UTF8_CODE_PAGE
        : TfvcEncoding.UNKNOWN_ENCODING;
  }

  private static boolean matches(String mappingLocalPath, String selectedLocalPath) {
    return selectedLocalPath.equals(mappingLocalPath) || selectedLocalPath.startsWith(mappingLocalPath + "/");
  }

  private static String combineServerPath(RestTfvcIdeCheckinInput.WorkspaceMapping mapping, String selectedLocalPath) {
    String mappingLocalPath = RestTfvcIdeCheckinInput.normalizeLocalPath(mapping.getLocalPath());
    String serverPath = RestTfvcIdeCheckinInput.normalizeServerPath(mapping.getServerPath());
    if (mappingLocalPath == null || serverPath == null || selectedLocalPath == null) {
      return null;
    }
    String relative = selectedLocalPath.length() == mappingLocalPath.length()
        ? ""
        : selectedLocalPath.substring(mappingLocalPath.length());
    if (relative.startsWith("/")) {
      relative = relative.substring(1);
    }
    if (relative.isEmpty()) {
      return serverPath;
    }
    return "$/".equals(serverPath) ? "$/" + relative : serverPath + "/" + relative;
  }

  private static String normalizePath(Path path) {
    return path.toAbsolutePath().normalize().toString().replace('\\', '/');
  }

  private static final class MappingResult {
    private final RestTfvcIdeCheckinResult.UnsupportedReason reason;
    private final String serverPath;
    private final String message;
    private final String diagnostic;

    private MappingResult(RestTfvcIdeCheckinResult.UnsupportedReason reason, String serverPath, String message, String diagnostic) {
      this.reason = reason;
      this.serverPath = serverPath;
      this.message = message;
      this.diagnostic = diagnostic;
    }

    private static MappingResult known(String serverPath) {
      return new MappingResult(null, serverPath, null, null);
    }

    private static MappingResult failed(RestTfvcIdeCheckinResult.UnsupportedReason reason, String message, String diagnostic) {
      return new MappingResult(reason, null, message, diagnostic);
    }

    private boolean isKnown() {
      return serverPath != null;
    }
  }
}
