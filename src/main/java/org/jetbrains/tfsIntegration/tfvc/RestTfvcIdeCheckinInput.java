package org.jetbrains.tfsIntegration.tfvc;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public final class RestTfvcIdeCheckinInput {
  private final String comment;
  private final List<FileChange> changes;
  private final List<WorkspaceMapping> mappings;
  private final int policyFailureCount;
  private final int requiredCheckinNoteCount;
  private final int checkinNoteCount;
  private final int workItemActionCount;
  private final int unresolvedConflictCount;

  private RestTfvcIdeCheckinInput(Builder builder) {
    this.comment = builder.comment == null ? "" : builder.comment;
    this.changes = Collections.unmodifiableList(new ArrayList<FileChange>(builder.changes));
    this.mappings = Collections.unmodifiableList(new ArrayList<WorkspaceMapping>(builder.mappings));
    this.policyFailureCount = builder.policyFailureCount;
    this.requiredCheckinNoteCount = builder.requiredCheckinNoteCount;
    this.checkinNoteCount = builder.checkinNoteCount;
    this.workItemActionCount = builder.workItemActionCount;
    this.unresolvedConflictCount = builder.unresolvedConflictCount;
  }

  public static Builder builder(String comment) {
    return new Builder(comment);
  }

  public String getComment() {
    return comment;
  }

  public List<FileChange> getChanges() {
    return changes;
  }

  public List<WorkspaceMapping> getMappings() {
    return mappings;
  }

  public int getPolicyFailureCount() {
    return policyFailureCount;
  }

  public int getRequiredCheckinNoteCount() {
    return requiredCheckinNoteCount;
  }

  public int getCheckinNoteCount() {
    return checkinNoteCount;
  }

  public int getWorkItemActionCount() {
    return workItemActionCount;
  }

  public int getUnresolvedConflictCount() {
    return unresolvedConflictCount;
  }

  public static final class Builder {
    private final String comment;
    private final List<FileChange> changes = new ArrayList<FileChange>();
    private final List<WorkspaceMapping> mappings = new ArrayList<WorkspaceMapping>();
    private int policyFailureCount;
    private int requiredCheckinNoteCount;
    private int checkinNoteCount;
    private int workItemActionCount;
    private int unresolvedConflictCount;

    private Builder(String comment) {
      this.comment = comment;
    }

    public Builder addChange(FileChange change) {
      changes.add(Objects.requireNonNull(change, "change"));
      return this;
    }

    public Builder addMapping(WorkspaceMapping mapping) {
      mappings.add(Objects.requireNonNull(mapping, "mapping"));
      return this;
    }

    public Builder policyFailureCount(int policyFailureCount) {
      this.policyFailureCount = Math.max(0, policyFailureCount);
      return this;
    }

    public Builder requiredCheckinNoteCount(int requiredCheckinNoteCount) {
      this.requiredCheckinNoteCount = Math.max(0, requiredCheckinNoteCount);
      return this;
    }

    public Builder checkinNoteCount(int checkinNoteCount) {
      this.checkinNoteCount = Math.max(0, checkinNoteCount);
      return this;
    }

    public Builder workItemActionCount(int workItemActionCount) {
      this.workItemActionCount = Math.max(0, workItemActionCount);
      return this;
    }

    public Builder unresolvedConflictCount(int unresolvedConflictCount) {
      this.unresolvedConflictCount = Math.max(0, unresolvedConflictCount);
      return this;
    }

    public RestTfvcIdeCheckinInput build() {
      return new RestTfvcIdeCheckinInput(this);
    }
  }

  public static final class FileChange {
    private final ChangeKind kind;
    private final Path localPath;
    private final int encoding;

    private FileChange(ChangeKind kind, Path localPath) {
      this(kind, localPath, TfvcEncoding.UNKNOWN_ENCODING);
    }

    private FileChange(ChangeKind kind, Path localPath, int encoding) {
      this.kind = Objects.requireNonNull(kind, "kind");
      this.localPath = localPath;
      this.encoding = encoding;
    }

    public static FileChange edit(Path localPath) {
      return new FileChange(ChangeKind.EDIT, localPath);
    }

    public static FileChange edit(Path localPath, int encoding) {
      return new FileChange(ChangeKind.EDIT, localPath, encoding);
    }

    public static FileChange of(ChangeKind kind, Path localPath) {
      return new FileChange(kind, localPath);
    }

    public static FileChange of(ChangeKind kind, Path localPath, int encoding) {
      return new FileChange(kind, localPath, encoding);
    }

    public ChangeKind getKind() {
      return kind;
    }

    public Path getLocalPath() {
      return localPath;
    }

    public int getEncoding() {
      return encoding;
    }
  }

  public static final class WorkspaceMapping {
    private final String workspaceName;
    private final String serverPath;
    private final String localPath;
    private final boolean active;

    public WorkspaceMapping(String workspaceName, String serverPath, String localPath) {
      this(workspaceName, serverPath, localPath, true);
    }

    public WorkspaceMapping(String workspaceName, String serverPath, String localPath, boolean active) {
      this.workspaceName = normalizeWorkspaceName(workspaceName);
      this.serverPath = normalizeServerPath(serverPath);
      this.localPath = normalizeLocalPath(localPath);
      this.active = active;
    }

    public String getWorkspaceName() {
      return workspaceName;
    }

    public String getServerPath() {
      return serverPath;
    }

    public String getLocalPath() {
      return localPath;
    }

    public boolean isActive() {
      return active;
    }
  }

  public enum ChangeKind {
    EDIT,
    ADD,
    DELETE,
    RENAME,
    DIRECTORY,
    UNKNOWN
  }

  static String normalizeLocalPath(String path) {
    return path == null ? null : path.trim().replace('\\', '/');
  }

  static String normalizeServerPath(String path) {
    if (path == null) {
      return null;
    }
    String normalized = path.trim().replace('\\', '/');
    while (normalized.endsWith("/") && normalized.length() > 2) {
      normalized = normalized.substring(0, normalized.length() - 1);
    }
    return normalized;
  }

  private static String normalizeWorkspaceName(String workspaceName) {
    return workspaceName == null || workspaceName.trim().isEmpty() ? "unknown workspace" : workspaceName.trim();
  }
}
