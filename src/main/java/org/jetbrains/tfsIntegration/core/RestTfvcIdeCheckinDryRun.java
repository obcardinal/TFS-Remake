package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.changes.Change;
import com.intellij.openapi.vcs.changes.ContentRevision;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.checkin.CheckinParameters;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkItemsCheckinParameters;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcCheckinFeatureGate;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcIdeCheckinAdapter;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcIdeCheckinInput;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcIdeCheckinResult;
import org.jetbrains.tfsIntegration.tfvc.TfvcEncoding;

final class RestTfvcIdeCheckinDryRun {
  private RestTfvcIdeCheckinDryRun() {
  }

  @Nullable
  static List<VcsException> runIfEnabled(@NotNull TFSVcs vcs,
                                         @NotNull List<? extends Change> changes,
                                         @NotNull String commitMessage,
                                         @NotNull Set<? super String> feedback) {
    RestTfvcCheckinFeatureGate gate = RestTfvcCheckinFeatureGate.fromEnvironment();
    if (!gate.isEnabled()) {
      return null;
    }
    List<RestTfvcIdeCheckinInput.FileChange> fileChanges = fileChangesFromIdeChanges(vcs.getProject(), changes);
    RestTfvcIdeCheckinResult result = runDryRun(
        commitMessage,
        fileChanges,
        RestTfvcLocalServerPathMappingProvider.fromProject(vcs.getProject()),
        CheckinStateSnapshot.from(vcs.getCheckinData().parameters),
        gate);
    String message = formatMessage(result);
    feedback.add(message);
    return Collections.<VcsException>singletonList(new VcsException(message));
  }

  static RestTfvcIdeCheckinResult runDryRun(@NotNull String commitMessage,
                                            @NotNull List<RestTfvcIdeCheckinInput.FileChange> changes,
                                            @NotNull List<RestTfvcIdeCheckinInput.WorkspaceMapping> mappings,
                                            @NotNull CheckinStateSnapshot snapshot,
                                            @NotNull RestTfvcCheckinFeatureGate gate) {
    RestTfvcIdeCheckinResult stateValidation = validateCheckinState(snapshot);
    if (stateValidation != null) {
      return stateValidation;
    }

    RestTfvcIdeCheckinInput.Builder builder = RestTfvcIdeCheckinInput.builder(commitMessage)
        .policyFailureCount(snapshot.policyFailureCount)
        .requiredCheckinNoteCount(snapshot.requiredCheckinNoteCount)
        .checkinNoteCount(snapshot.checkinNoteCount)
        .workItemActionCount(snapshot.workItemActionCount)
        .unresolvedConflictCount(snapshot.unresolvedConflictCount);
    for (RestTfvcIdeCheckinInput.FileChange change : changes) {
      builder.addChange(change);
    }
    for (RestTfvcIdeCheckinInput.WorkspaceMapping mapping : mappings) {
      builder.addMapping(mapping);
    }

    return new RestTfvcIdeCheckinAdapter(gate.forceDryRun(), null).run(builder.build());
  }

  static RestTfvcIdeCheckinResult runDryRun(@NotNull String commitMessage,
                                            @NotNull List<RestTfvcIdeCheckinInput.FileChange> changes,
                                            @NotNull RestTfvcLocalServerPathMappingProvider mappingProvider,
                                            @NotNull CheckinStateSnapshot snapshot,
                                            @NotNull RestTfvcCheckinFeatureGate gate) {
    RestTfvcIdeCheckinResult stateValidation = validateCheckinState(snapshot);
    if (stateValidation != null) {
      return stateValidation;
    }
    RestTfvcLocalServerPathMappingResult mappingResult = mappingProvider.resolveMappingsForChanges(changes);
    if (!mappingResult.isKnown()) {
      return mappingResult.toUnsupportedResult();
    }
    return runDryRun(commitMessage, changes, mappingResult.getMappings(), snapshot, gate);
  }

  private static RestTfvcIdeCheckinResult validateCheckinState(CheckinStateSnapshot snapshot) {
    if (!snapshot.available) {
      return RestTfvcIdeCheckinResult.unsupported(
          RestTfvcIdeCheckinResult.UnsupportedReason.CHECKIN_STATE_UNAVAILABLE,
          "REST TFVC check-in dry-run refused because check-in validation state is unavailable.",
          "CheckinParameters snapshot is missing.");
    }
    if (snapshot.policyLoadErrorPresent) {
      return RestTfvcIdeCheckinResult.unsupported(
          RestTfvcIdeCheckinResult.UnsupportedReason.POLICY_LOAD_ERROR,
          "REST TFVC check-in dry-run refused because policy definitions could not be loaded.",
          snapshot.policyLoadDiagnostic);
    }
    if (snapshot.policyEvaluationRequired && !snapshot.policiesEvaluated) {
      return RestTfvcIdeCheckinResult.unsupported(
          RestTfvcIdeCheckinResult.UnsupportedReason.POLICY_EVALUATION_UNAVAILABLE,
          "REST TFVC check-in dry-run refused because configured policies were not evaluated.",
          "Policy evaluation is required before REST dry-run check-in.");
    }
    return null;
  }

  static String formatMessage(@NotNull RestTfvcIdeCheckinResult result) {
    StringBuilder message = new StringBuilder("REST TFVC check-in ");
    if (result.getKind() == RestTfvcIdeCheckinResult.Kind.DRY_RUN) {
      message.append("dry-run completed. No changeset was created.");
    } else {
      message.append("refused: ").append(result.getMessage());
    }
    if (result.getReason() != null) {
      message.append(" [").append(result.getReason().name()).append("]");
    }
    return message.toString();
  }

  private static List<RestTfvcIdeCheckinInput.FileChange> fileChangesFromIdeChanges(Project project, List<? extends Change> changes) {
    List<RestTfvcIdeCheckinInput.FileChange> result = new ArrayList<RestTfvcIdeCheckinInput.FileChange>(changes.size());
    for (Change change : changes) {
      result.add(fileChangeFromIdeChange(project, change));
    }
    return result;
  }

  private static RestTfvcIdeCheckinInput.FileChange fileChangeFromIdeChange(Project project, Change change) {
    ContentRevision beforeRevision = change.getBeforeRevision();
    ContentRevision afterRevision = change.getAfterRevision();
    FilePath beforeFile = beforeRevision == null ? null : beforeRevision.getFile();
    FilePath afterFile = afterRevision == null ? null : afterRevision.getFile();
    FilePath selectedFile = afterFile != null ? afterFile : beforeFile;
    Path localPath = selectedFile == null ? null : selectedFile.getIOFile().toPath();
    int encoding = tfvcEncoding(project, selectedFile);
    if (selectedFile != null && selectedFile.isDirectory()) {
      return RestTfvcIdeCheckinInput.FileChange.of(RestTfvcIdeCheckinInput.ChangeKind.DIRECTORY, localPath);
    }
    if (beforeFile != null && afterFile != null) {
      if (!beforeFile.getPath().equals(afterFile.getPath())) {
        return RestTfvcIdeCheckinInput.FileChange.of(RestTfvcIdeCheckinInput.ChangeKind.RENAME, localPath, encoding);
      }
      return RestTfvcIdeCheckinInput.FileChange.edit(localPath, encoding);
    }
    if (beforeFile == null && afterFile != null) {
      return RestTfvcIdeCheckinInput.FileChange.of(RestTfvcIdeCheckinInput.ChangeKind.ADD, localPath, encoding);
    }
    if (beforeFile != null) {
      return RestTfvcIdeCheckinInput.FileChange.of(RestTfvcIdeCheckinInput.ChangeKind.DELETE, localPath, encoding);
    }
    return RestTfvcIdeCheckinInput.FileChange.of(RestTfvcIdeCheckinInput.ChangeKind.UNKNOWN, null);
  }

  private static int tfvcEncoding(Project project, FilePath filePath) {
    if (project == null || filePath == null) {
      return TfvcEncoding.UNKNOWN_ENCODING;
    }
    try {
      int encoding = TfvcEncoding.codePageForCharset(filePath.getCharset(project));
      return TfvcEncoding.isKnown(encoding) ? encoding : TfvcEncoding.UNKNOWN_ENCODING;
    } catch (RuntimeException e) {
      return TfvcEncoding.UNKNOWN_ENCODING;
    }
  }

  static final class CheckinStateSnapshot {
    private final boolean available;
    private final boolean policyEvaluationRequired;
    private final boolean policiesEvaluated;
    private final boolean policyLoadErrorPresent;
    private final String policyLoadDiagnostic;
    private final int policyFailureCount;
    private final int requiredCheckinNoteCount;
    private final int checkinNoteCount;
    private final int workItemActionCount;
    private final int unresolvedConflictCount;

    private CheckinStateSnapshot(boolean available,
                                 boolean policyEvaluationRequired,
                                 boolean policiesEvaluated,
                                 boolean policyLoadErrorPresent,
                                 String policyLoadDiagnostic,
                                 int policyFailureCount,
                                 int requiredCheckinNoteCount,
                                 int checkinNoteCount,
                                 int workItemActionCount,
                                 int unresolvedConflictCount) {
      this.available = available;
      this.policyEvaluationRequired = policyEvaluationRequired;
      this.policiesEvaluated = policiesEvaluated;
      this.policyLoadErrorPresent = policyLoadErrorPresent;
      this.policyLoadDiagnostic = policyLoadDiagnostic;
      this.policyFailureCount = policyFailureCount;
      this.requiredCheckinNoteCount = requiredCheckinNoteCount;
      this.checkinNoteCount = checkinNoteCount;
      this.workItemActionCount = workItemActionCount;
      this.unresolvedConflictCount = unresolvedConflictCount;
    }

    static CheckinStateSnapshot available(int policyFailureCount,
                                          int requiredCheckinNoteCount,
                                          int checkinNoteCount,
                                          int workItemActionCount) {
      return new CheckinStateSnapshot(true, false, true, false, null,
          policyFailureCount, requiredCheckinNoteCount, checkinNoteCount, workItemActionCount, 0);
    }

    static CheckinStateSnapshot unavailable() {
      return new CheckinStateSnapshot(false, false, false, false, null, 0, 0, 0, 0, 0);
    }

    static CheckinStateSnapshot policyEvaluationRequired() {
      return new CheckinStateSnapshot(true, true, false, false, null, 0, 0, 0, 0, 0);
    }

    static CheckinStateSnapshot policyLoadError(String diagnostic) {
      return new CheckinStateSnapshot(true, false, false, true, diagnostic, 0, 0, 0, 0, 0);
    }

    private static CheckinStateSnapshot from(CheckinParameters parameters) {
      if (parameters == null) {
        return unavailable();
      }
      if (parameters.getPoliciesLoadError() != null) {
        return policyLoadError(parameters.getPoliciesLoadError());
      }
      if (parameters.evaluationEnabled() && !parameters.policiesEvaluated()) {
        return policyEvaluationRequired();
      }
      int policyFailures = parameters.policiesEvaluated() ? parameters.getAllFailures().size() : 0;
      int noteCount = 0;
      int requiredNoteCount = 0;
      int workItemActions = 0;
      for (ServerInfo server : parameters.getServers()) {
        for (CheckinParameters.CheckinNote note : parameters.getCheckinNotes(server)) {
          noteCount++;
          if (note.required) {
            requiredNoteCount++;
          }
        }
        WorkItemsCheckinParameters workItems = parameters.getWorkItems(server);
        if (workItems != null) {
          workItemActions += workItems.getWorkItemsActions().size();
        }
      }
      return available(policyFailures, requiredNoteCount, noteCount, workItemActions);
    }
  }
}
