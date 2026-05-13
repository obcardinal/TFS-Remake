package org.jetbrains.tfsIntegration.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcIdeCheckinInput;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcIdeCheckinResult;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;

public final class RestTfvcLocalServerPathMappingResult {
  public enum Kind {
    KNOWN,
    NO_SAFE_MAPPING,
    FILE_OUTSIDE_MAPPING,
    AMBIGUOUS,
    CLOAKED,
    ERROR
  }

  private final Kind kind;
  private final List<RestTfvcIdeCheckinInput.WorkspaceMapping> mappings;
  private final String message;
  private final String diagnostic;

  private RestTfvcLocalServerPathMappingResult(Kind kind,
                                               List<RestTfvcIdeCheckinInput.WorkspaceMapping> mappings,
                                               String message,
                                               String diagnostic) {
    this.kind = kind;
    this.mappings = mappings == null
        ? Collections.<RestTfvcIdeCheckinInput.WorkspaceMapping>emptyList()
        : Collections.unmodifiableList(new ArrayList<RestTfvcIdeCheckinInput.WorkspaceMapping>(mappings));
    this.message = redact(message);
    this.diagnostic = redact(diagnostic);
  }

  static RestTfvcLocalServerPathMappingResult known(List<RestTfvcIdeCheckinInput.WorkspaceMapping> mappings) {
    return new RestTfvcLocalServerPathMappingResult(
        Kind.KNOWN,
        mappings,
        "REST TFVC check-in mapping source resolved selected files.",
        "Known source-owned REST check-in mappings.");
  }

  static RestTfvcLocalServerPathMappingResult refused(Kind kind, String message, String diagnostic) {
    return new RestTfvcLocalServerPathMappingResult(kind, null, message, diagnostic);
  }

  public Kind getKind() {
    return kind;
  }

  public List<RestTfvcIdeCheckinInput.WorkspaceMapping> getMappings() {
    return mappings;
  }

  public String getMessage() {
    return message;
  }

  public String getDiagnostic() {
    return diagnostic;
  }

  public boolean isKnown() {
    return Kind.KNOWN.equals(kind);
  }

  RestTfvcIdeCheckinResult toUnsupportedResult() {
    RestTfvcIdeCheckinResult.UnsupportedReason reason;
    switch (kind) {
      case FILE_OUTSIDE_MAPPING:
        reason = RestTfvcIdeCheckinResult.UnsupportedReason.FILE_OUTSIDE_MAPPING;
        break;
      case AMBIGUOUS:
        reason = RestTfvcIdeCheckinResult.UnsupportedReason.AMBIGUOUS_MAPPING;
        break;
      case CLOAKED:
        reason = RestTfvcIdeCheckinResult.UnsupportedReason.CLOAKED_MAPPING;
        break;
      case ERROR:
      case NO_SAFE_MAPPING:
      default:
        reason = RestTfvcIdeCheckinResult.UnsupportedReason.NO_SAFE_MAPPING;
    }
    return RestTfvcIdeCheckinResult.unsupported(reason, message, diagnostic);
  }

  private static String redact(String value) {
    return value == null ? null : SecretRedactor.redact(value);
  }
}
