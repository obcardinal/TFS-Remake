package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.project.Project;
import java.lang.reflect.Field;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcIdeCheckinInput;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.ui.checkoutwizard.CheckoutWorkspaceMapping;
import org.jetbrains.tfsIntegration.ui.checkoutwizard.LocalFileServerPathResolver;
import org.jetbrains.tfsIntegration.ui.checkoutwizard.LocalFileServerPathResult;
import org.jetbrains.tfsIntegration.ui.checkoutwizard.LocalFileServerPathStatus;

public final class RestTfvcLocalServerPathMappingProvider {
  private static final String SOURCE_DESCRIPTION = "REST check-in explicit project mappings";
  private static final String NO_SOURCE_MESSAGE =
      "No explicit source-owned REST check-in workspace mappings are configured.";

  private final List<RestTfvcWorkspaceMapping> mappings;
  private final String sourceDescription;

  private RestTfvcLocalServerPathMappingProvider(List<RestTfvcWorkspaceMapping> mappings, String sourceDescription) {
    this.mappings = mappings == null
        ? null
        : Collections.unmodifiableList(new ArrayList<RestTfvcWorkspaceMapping>(mappings));
    this.sourceDescription = sourceDescription == null || sourceDescription.trim().isEmpty()
        ? SOURCE_DESCRIPTION
        : SecretRedactor.redact(sourceDescription.trim());
  }

  public static RestTfvcLocalServerPathMappingProvider fromProject(@Nullable Project project) {
    TFSProjectConfiguration configuration = project == null ? null : TFSProjectConfiguration.getInstance(project);
    if (configuration == null || configuration.getState() == null) {
      return unsupported("REST check-in project configuration unavailable");
    }
    return fromMappings(readConfiguredMappings(configuration.getState()), SOURCE_DESCRIPTION);
  }

  public static RestTfvcLocalServerPathMappingProvider fromMappings(@Nullable List<RestTfvcWorkspaceMapping> mappings,
                                                                    @Nullable String sourceDescription) {
    return new RestTfvcLocalServerPathMappingProvider(mappings, sourceDescription);
  }

  public static RestTfvcLocalServerPathMappingProvider unsupported(@Nullable String sourceDescription) {
    return new RestTfvcLocalServerPathMappingProvider(null, sourceDescription);
  }

  @NotNull
  public RestTfvcLocalServerPathMappingResult resolveMappingsForChanges(
      @NotNull List<RestTfvcIdeCheckinInput.FileChange> changes) {
    if (mappings == null) {
      return RestTfvcLocalServerPathMappingResult.refused(
          RestTfvcLocalServerPathMappingResult.Kind.NO_SAFE_MAPPING,
          NO_SOURCE_MESSAGE,
          "No explicit REST check-in mapping source: " + sourceDescription);
    }

    List<RestTfvcWorkspaceMapping> usableMappings = usableMappings();
    if (usableMappings.isEmpty()) {
      return RestTfvcLocalServerPathMappingResult.refused(
          RestTfvcLocalServerPathMappingResult.Kind.NO_SAFE_MAPPING,
          NO_SOURCE_MESSAGE,
          "No complete REST check-in mapping tuples in " + sourceDescription);
    }

    List<CheckoutWorkspaceMapping> checkoutMappings = new ArrayList<CheckoutWorkspaceMapping>(usableMappings.size());
    for (RestTfvcWorkspaceMapping mapping : usableMappings) {
      checkoutMappings.add(mapping.toCheckoutMapping());
    }
    LocalFileServerPathResolver resolver = LocalFileServerPathResolver.fromMappings(checkoutMappings, sourceDescription);
    for (RestTfvcIdeCheckinInput.FileChange change : changes) {
      if (change.getLocalPath() == null) {
        continue;
      }
      LocalFileServerPathResult result = resolver.resolve(change.getLocalPath().toString());
      if (!result.isKnown()) {
        return refusedFrom(result);
      }
    }

    List<RestTfvcIdeCheckinInput.WorkspaceMapping> ideMappings =
        new ArrayList<RestTfvcIdeCheckinInput.WorkspaceMapping>(usableMappings.size());
    for (RestTfvcWorkspaceMapping mapping : usableMappings) {
      ideMappings.add(mapping.toIdeMapping());
    }
    return RestTfvcLocalServerPathMappingResult.known(ideMappings);
  }

  private List<RestTfvcWorkspaceMapping> usableMappings() {
    List<RestTfvcWorkspaceMapping> result = new ArrayList<RestTfvcWorkspaceMapping>();
    for (RestTfvcWorkspaceMapping mapping : mappings) {
      if (mapping == null || !mapping.isActive() || !mapping.hasRequiredTuple()) {
        continue;
      }
      if (!isSupportedServerUri(mapping.getServerUri())) {
        continue;
      }
      result.add(mapping);
    }
    return result;
  }

  @SuppressWarnings("unchecked")
  private static List<RestTfvcWorkspaceMapping> readConfiguredMappings(Object state) {
    try {
      Field field = state.getClass().getField("REST_CHECKIN_MAPPINGS");
      Object value = field.get(state);
      if (value instanceof List) {
        return (List<RestTfvcWorkspaceMapping>)value;
      }
    } catch (NoSuchFieldException e) {
      return Collections.<RestTfvcWorkspaceMapping>emptyList();
    } catch (IllegalAccessException e) {
      return Collections.<RestTfvcWorkspaceMapping>emptyList();
    } catch (RuntimeException e) {
      return Collections.<RestTfvcWorkspaceMapping>emptyList();
    }
    return Collections.<RestTfvcWorkspaceMapping>emptyList();
  }

  private RestTfvcLocalServerPathMappingResult refusedFrom(LocalFileServerPathResult result) {
    RestTfvcLocalServerPathMappingResult.Kind kind;
    if (LocalFileServerPathStatus.AMBIGUOUS.equals(result.getStatus())) {
      kind = RestTfvcLocalServerPathMappingResult.Kind.AMBIGUOUS;
    } else if (LocalFileServerPathStatus.UNSUPPORTED.equals(result.getStatus())) {
      kind = result.getMessage() != null && result.getMessage().contains("cloaked")
          ? RestTfvcLocalServerPathMappingResult.Kind.CLOAKED
          : RestTfvcLocalServerPathMappingResult.Kind.NO_SAFE_MAPPING;
    } else if (LocalFileServerPathStatus.ERROR.equals(result.getStatus())) {
      kind = RestTfvcLocalServerPathMappingResult.Kind.ERROR;
    } else {
      kind = RestTfvcLocalServerPathMappingResult.Kind.FILE_OUTSIDE_MAPPING;
    }
    return RestTfvcLocalServerPathMappingResult.refused(kind, result.getMessage(), result.getDiagnosticMessage());
  }

  private static boolean isSupportedServerUri(String serverUri) {
    if (serverUri == null || serverUri.trim().isEmpty()) {
      return true;
    }
    try {
      new URI(serverUri.trim());
      return true;
    } catch (URISyntaxException e) {
      return false;
    }
  }
}
