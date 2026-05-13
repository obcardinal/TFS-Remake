package org.jetbrains.tfsIntegration.core;

import java.io.IOException;
import java.net.URI;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.jetbrains.tfsIntegration.tfvc.Page;
import org.jetbrains.tfsIntegration.tfvc.PageRequest;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcChange;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangeset;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetQuery;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetRef;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;
import org.jetbrains.tfsIntegration.tfvc.TfvcHttpException;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;
import org.jetbrains.tfsIntegration.tfvc.TfvcVersionDescriptor;

public final class RestTfvcLocalRollbackApplyService {
  private static final int PAGE_SIZE = 100;
  private static final int MAX_ROLLBACK_CHANGES = 500;
  private static final int MAX_INLINE_BYTES = 5 * 1024 * 1024;

  private final TfvcClient client;
  private final List<RestTfvcWorkspaceMapping> mappings;
  private final URI serverUri;

  public RestTfvcLocalRollbackApplyService(TfvcClient client,
                                           List<RestTfvcWorkspaceMapping> mappings,
                                           URI serverUri) {
    this.client = Objects.requireNonNull(client, "client");
    this.mappings = mappings == null
        ? Collections.<RestTfvcWorkspaceMapping>emptyList()
        : Collections.unmodifiableList(new ArrayList<RestTfvcWorkspaceMapping>(mappings));
    this.serverUri = serverUri;
  }

  public RestTfvcLocalRollbackApplyResult apply(int changesetId) {
    if (changesetId <= 0) {
      return RestTfvcLocalRollbackApplyResult.validationError(
          changesetId,
          "TFVC local rollback apply requires a positive changeset id.");
    }

    try {
      List<LocalOperation> operations = plan(changesetId);
      if (operations.isEmpty()) {
        return RestTfvcLocalRollbackApplyResult.validationError(
            changesetId,
            "TFVC local rollback apply cannot apply an empty rollback plan.");
      }
      validateLocalState(changesetId, operations);
      List<Path> applied = applyOperations(changesetId, operations);
      return RestTfvcLocalRollbackApplyResult.success(changesetId, applied);
    } catch (RollbackRefusalException e) {
      return e.toResult(changesetId);
    } catch (TfvcHttpException e) {
      return mapHttp(changesetId, e);
    } catch (TfvcUnsupportedOperationException e) {
      return RestTfvcLocalRollbackApplyResult.unsupported(
          changesetId,
          "TFVC local rollback apply is not supported by this server.",
          e.getMessage());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return RestTfvcLocalRollbackApplyResult.failed(
          changesetId,
          "TFVC local rollback apply was interrupted.",
          e.getMessage());
    } catch (IOException e) {
      return RestTfvcLocalRollbackApplyResult.failed(
          changesetId,
          "TFVC local rollback apply failed while reading or writing local files.",
          e.getMessage());
    } catch (TfvcException e) {
      return RestTfvcLocalRollbackApplyResult.failed(
          changesetId,
          "TFVC local rollback apply failed.",
          e.getMessage());
    }
  }

  private List<LocalOperation> plan(int changesetId)
      throws IOException, InterruptedException, TfvcException, RollbackRefusalException {
    List<TfvcChange> changes = loadChanges(changesetId);
    if (changes.isEmpty()) {
      throw RollbackRefusalException.validation("TFVC local rollback apply found no changed file rows.");
    }

    List<LocalOperation> operations = new ArrayList<LocalOperation>();
    Map<Path, String> seenLocalPaths = new LinkedHashMap<Path, String>();
    for (TfvcChange change : changes) {
      appendOperation(changesetId, change, operations, seenLocalPaths);
    }
    return operations;
  }

  private List<TfvcChange> loadChanges(int changesetId)
      throws IOException, InterruptedException, TfvcException, RollbackRefusalException {
    try {
      return loadPagedChanges(changesetId);
    } catch (TfvcUnsupportedOperationException e) {
      return loadEmbeddedChanges(changesetId);
    }
  }

  private List<TfvcChange> loadPagedChanges(int changesetId)
      throws IOException, InterruptedException, TfvcException, RollbackRefusalException {
    List<TfvcChange> result = new ArrayList<TfvcChange>();
    PageRequest request = PageRequest.first(PAGE_SIZE);
    while (true) {
      Page<TfvcChange> page = client.getChangesetChanges(changesetId, request);
      for (TfvcChange change : page.getValues()) {
        if (result.size() >= MAX_ROLLBACK_CHANGES) {
          throw RollbackRefusalException.validation("TFVC local rollback apply supports at most "
              + MAX_ROLLBACK_CHANGES + " changed file rows per changeset.");
        }
        result.add(change);
      }
      if (!page.hasMore()) {
        return result;
      }
      request = page.nextRequest();
    }
  }

  private List<TfvcChange> loadEmbeddedChanges(int changesetId)
      throws IOException, InterruptedException, TfvcException, RollbackRefusalException {
    TfvcChangeset changeset = client.getChangeset(changesetId, MAX_ROLLBACK_CHANGES + 1, false, true);
    List<TfvcChange> changes = changeset.getChanges();
    if (changeset.hasMoreChanges() || changes.size() > MAX_ROLLBACK_CHANGES) {
      throw RollbackRefusalException.validation("TFVC local rollback apply supports at most "
          + MAX_ROLLBACK_CHANGES + " changed file rows per changeset.");
    }
    return new ArrayList<TfvcChange>(changes);
  }

  private void appendOperation(int changesetId,
                               TfvcChange change,
                               List<LocalOperation> operations,
                               Map<Path, String> seenLocalPaths)
      throws IOException, InterruptedException, TfvcException, RollbackRefusalException {
    TfvcItem item = change.getItem();
    if (item == null || !isServerPath(item.getPath())) {
      throw RollbackRefusalException.validation("TFVC local rollback apply requires a server path for every changed item.");
    }
    if (item.isFolder()) {
      throw RollbackRefusalException.unsupported(
          "TFVC local rollback apply currently supports file changes only; folder changes are blocked.",
          "Folder rollback requested for " + item.getPath());
    }
    if (item.getVersion() <= 0) {
      throw RollbackRefusalException.validation(
          "TFVC local rollback apply requires changed item versions for safety: " + item.getPath());
    }

    ChangeType changeType = ChangeType.parse(change.getChangeType());
    if (changeType.has("branch") || changeType.has("merge") || changeType.has("sourcerename") || changeType.has("targetrename")) {
      throw RollbackRefusalException.unsupported(
          "TFVC local rollback apply currently supports simple add/edit/delete file changes only.",
          "Unsupported rollback change type: " + SecretRedactor.redact(change.getChangeType()));
    }
    if (changeType.has("rename")) {
      throw RollbackRefusalException.unsupported(
          "TFVC local rollback apply currently blocks rename rollback.",
          "Rename rollback requested for " + item.getPath() + " type=" + SecretRedactor.redact(change.getChangeType()));
    }

    Path localPath = resolveLocalPath(item.getPath());
    rememberLocalPath(localPath, item.getPath(), seenLocalPaths);

    if (changeType.has("add") || changeType.has("undelete")) {
      appendInverseAdd(changesetId, item, localPath, operations);
      return;
    }
    if (changeType.has("delete")) {
      appendInverseDelete(changesetId, item, localPath, operations);
      return;
    }
    if (changeType.has("edit") || changeType.has("rollback") || changeType.has("encoding")) {
      appendInverseEdit(changesetId, item, localPath, operations);
      return;
    }

    throw RollbackRefusalException.unsupported(
        "TFVC local rollback apply cannot safely invert change type: " + safeChangeType(change.getChangeType()) + ".",
        "Unsupported rollback change type: " + SecretRedactor.redact(change.getChangeType()));
  }

  private void appendInverseAdd(int changesetId, TfvcItem item, Path localPath, List<LocalOperation> operations)
      throws IOException, InterruptedException, TfvcException, RollbackRefusalException {
    TfvcItem latest = requireLatestExisting(item.getPath());
    if (latest == null) {
      throw RollbackRefusalException.stale(
          "TFVC local rollback apply refused because added item is no longer present: " + item.getPath());
    }
    if (latest.getVersion() != item.getVersion()) {
      throw stale(item.getPath(), item.getVersion(), latest.getVersion());
    }
    byte[] currentContent = loadContent(item.getPath(), TfvcVersionDescriptor.changeset(item.getVersion()));
    operations.add(LocalOperation.delete(localPath, currentContent));
  }

  private void appendInverseDelete(int changesetId, TfvcItem item, Path localPath, List<LocalOperation> operations)
      throws IOException, InterruptedException, TfvcException, RollbackRefusalException {
    TfvcItem latest = loadLatest(item.getPath());
    if (latest != null) {
      throw RollbackRefusalException.stale(
          "TFVC local rollback apply refused because deleted item exists again at latest version: " + item.getPath());
    }
    if (hasLaterHistory(item.getPath(), changesetId)) {
      throw RollbackRefusalException.stale(
          "TFVC local rollback apply refused because deleted item has newer history after changeset "
              + changesetId + ": " + item.getPath());
    }
    byte[] previousContent = loadContent(item.getPath(), TfvcVersionDescriptor.previousChangeset(item.getVersion()));
    operations.add(LocalOperation.write(localPath, null, previousContent));
  }

  private void appendInverseEdit(int changesetId, TfvcItem item, Path localPath, List<LocalOperation> operations)
      throws IOException, InterruptedException, TfvcException, RollbackRefusalException {
    TfvcItem latest = requireLatestExisting(item.getPath());
    if (latest == null) {
      throw RollbackRefusalException.stale(
          "TFVC local rollback apply refused because edited item is not present at latest version: " + item.getPath());
    }
    if (latest.getVersion() != item.getVersion()) {
      throw stale(item.getPath(), item.getVersion(), latest.getVersion());
    }
    byte[] currentContent = loadContent(item.getPath(), TfvcVersionDescriptor.changeset(item.getVersion()));
    byte[] previousContent = loadContent(item.getPath(), TfvcVersionDescriptor.previousChangeset(item.getVersion()));
    operations.add(LocalOperation.write(localPath, currentContent, previousContent));
  }

  private byte[] loadContent(String path, TfvcVersionDescriptor descriptor)
      throws IOException, InterruptedException, TfvcException, RollbackRefusalException {
    byte[] content = client.getItemContent(path, descriptor);
    if (content.length > MAX_INLINE_BYTES) {
      throw RollbackRefusalException.validation(
          "TFVC local rollback apply supports file content up to 5 MiB: " + path + ".");
    }
    return content;
  }

  private TfvcItem requireLatestExisting(String path) throws IOException, InterruptedException, TfvcException {
    TfvcItem latest = loadLatest(path);
    if (latest != null && latest.isFolder()) {
      throw new TfvcException("TFVC local rollback apply supports file items only: " + path + ".");
    }
    return latest;
  }

  private TfvcItem loadLatest(String path) throws IOException, InterruptedException, TfvcException {
    try {
      return client.getItem(path, TfvcVersionDescriptor.latest(), false);
    } catch (TfvcHttpException e) {
      if (e.getStatusCode() == 404) {
        return null;
      }
      throw e;
    }
  }

  private boolean hasLaterHistory(String path, int changesetId) throws IOException, InterruptedException, TfvcException {
    TfvcChangesetQuery query = new TfvcChangesetQuery()
        .itemPath(path)
        .fromId(Integer.valueOf(changesetId + 1))
        .followRenames(Boolean.FALSE)
        .orderBy("id asc");
    Page<TfvcChangesetRef> page = client.listChangesets(query, PageRequest.first(1));
    return !page.getValues().isEmpty();
  }

  private void validateLocalState(int changesetId, List<LocalOperation> operations)
      throws IOException, RollbackRefusalException {
    for (LocalOperation operation : operations) {
      operation.validate(changesetId);
    }
  }

  private List<Path> applyOperations(int changesetId, List<LocalOperation> operations)
      throws IOException, RollbackRefusalException {
    Map<Path, Backup> backups = new LinkedHashMap<Path, Backup>();
    for (LocalOperation operation : operations) {
      backups.put(operation.localPath, Backup.capture(operation.localPath));
    }

    List<Path> applied = new ArrayList<Path>();
    try {
      for (LocalOperation operation : operations) {
        operation.validate(changesetId);
      }
      for (LocalOperation operation : operations) {
        operation.apply();
        applied.add(operation.localPath);
      }
      return applied;
    } catch (IOException e) {
      restoreBackups(backups);
      throw e;
    } catch (RuntimeException e) {
      restoreBackups(backups);
      throw e;
    }
  }

  private static void restoreBackups(Map<Path, Backup> backups) throws IOException {
    IOException failure = null;
    List<Backup> ordered = new ArrayList<Backup>(backups.values());
    Collections.reverse(ordered);
    for (Backup backup : ordered) {
      try {
        backup.restore();
      } catch (IOException e) {
        if (failure == null) {
          failure = e;
        }
      }
    }
    if (failure != null) {
      throw failure;
    }
  }

  private Path resolveLocalPath(String serverPath) throws RollbackRefusalException {
    String normalizedServerPath = normalizeServerPath(serverPath);
    List<RestTfvcWorkspaceMapping> best = new ArrayList<RestTfvcWorkspaceMapping>();
    int bestLength = -1;
    for (RestTfvcWorkspaceMapping mapping : mappings) {
      if (mapping == null || !serverUriMatches(mapping.getServerUri())) {
        continue;
      }
      String mappingServerPath;
      try {
        mappingServerPath = normalizeServerPath(mapping.getServerPath());
      } catch (RollbackRefusalException ignored) {
        continue;
      }
      if (!serverPathMatches(mappingServerPath, normalizedServerPath)) {
        continue;
      }
      int length = mappingServerPath.length();
      if (length > bestLength) {
        bestLength = length;
        best.clear();
      }
      if (length == bestLength) {
        best.add(mapping);
      }
    }
    if (best.isEmpty()) {
      throw RollbackRefusalException.validation(
          "No explicit REST check-in mapping covers rollback item: " + normalizedServerPath);
    }
    for (RestTfvcWorkspaceMapping mapping : best) {
      if (!mapping.isActive()) {
        throw RollbackRefusalException.unsupported(
            "Rollback item is under an inactive REST check-in mapping: " + normalizedServerPath,
            "Inactive mapping matched rollback item.");
      }
    }
    if (best.size() > 1) {
      throw RollbackRefusalException.validation(
          "Multiple equally specific REST check-in mappings match rollback item: " + normalizedServerPath);
    }
    return combineLocalPath(best.get(0), normalizedServerPath);
  }

  private Path combineLocalPath(RestTfvcWorkspaceMapping mapping, String selectedServerPath)
      throws RollbackRefusalException {
    String localBaseValue = mapping.getLocalPath();
    if (localBaseValue == null || localBaseValue.trim().isEmpty()) {
      throw RollbackRefusalException.validation("REST check-in mapping has no local path.");
    }
    Path configuredLocalBase = Paths.get(localBaseValue.trim());
    if (!configuredLocalBase.isAbsolute()) {
      throw RollbackRefusalException.validation("REST check-in mapping local path must be absolute: " + localBaseValue);
    }
    Path localBase = configuredLocalBase.normalize();
    if (!localBase.isAbsolute()) {
      throw RollbackRefusalException.validation("REST check-in mapping local path must be absolute: " + localBaseValue);
    }
    String mappingServerPath = normalizeServerPath(mapping.getServerPath());
    String remainder = selectedServerPath.length() > mappingServerPath.length()
        ? selectedServerPath.substring(mappingServerPath.length())
        : "";
    while (remainder.startsWith("/")) {
      remainder = remainder.substring(1);
    }
    Path localPath = localBase;
    if (!remainder.isEmpty()) {
      String[] segments = remainder.split("/");
      for (String segment : segments) {
        if (segment.length() == 0 || ".".equals(segment) || "..".equals(segment)) {
          throw RollbackRefusalException.validation("Unsafe rollback server path segment: " + selectedServerPath);
        }
        localPath = localPath.resolve(segment);
      }
    }
    Path normalized = localPath.normalize();
    if (!normalized.startsWith(localBase)) {
      throw RollbackRefusalException.validation("Rollback local path escapes configured mapping root: " + selectedServerPath);
    }
    return normalized;
  }

  private boolean serverUriMatches(String mappingServerUri) {
    if (mappingServerUri == null || mappingServerUri.trim().isEmpty() || serverUri == null) {
      return true;
    }
    return stripTrailingSlash(mappingServerUri).equalsIgnoreCase(stripTrailingSlash(serverUri.toString()));
  }

  private static String stripTrailingSlash(String value) {
    String result = value == null ? "" : value.trim();
    while (result.endsWith("/") && result.length() > 1) {
      result = result.substring(0, result.length() - 1);
    }
    return result;
  }

  private static String normalizeServerPath(String path) throws RollbackRefusalException {
    if (path == null || path.trim().isEmpty()) {
      throw RollbackRefusalException.validation("TFVC server path is empty.");
    }
    String value = path.trim().replace('\\', '/');
    if ("$".equals(value)) {
      value = "$/";
    } else if (!value.startsWith("$/")) {
      value = value.startsWith("$") ? value : "$/" + value;
    }
    String[] segments = value.substring(2).split("/");
    for (String segment : segments) {
      if (".".equals(segment) || "..".equals(segment)) {
        throw RollbackRefusalException.validation("Unsafe TFVC server path: " + value);
      }
    }
    return value;
  }

  private static boolean serverPathMatches(String mappingServerPath, String selectedServerPath) {
    if ("$/".equals(mappingServerPath)) {
      return selectedServerPath.startsWith("$/");
    }
    String mapping = mappingServerPath.toLowerCase(Locale.ROOT);
    String selected = selectedServerPath.toLowerCase(Locale.ROOT);
    return selected.equals(mapping) || selected.startsWith(mapping + "/");
  }

  private static void rememberLocalPath(Path localPath, String serverPath, Map<Path, String> seenLocalPaths)
      throws RollbackRefusalException {
    String previous = seenLocalPaths.put(localPath, serverPath);
    if (previous != null && !previous.equals(serverPath)) {
      throw RollbackRefusalException.validation(
          "Multiple rollback items resolve to the same local path: " + localPath);
    }
  }

  private static RollbackRefusalException stale(String path, int targetVersion, int latestVersion) {
    return RollbackRefusalException.stale(
        "TFVC local rollback apply refused because " + path + " has newer changes. "
            + "Target item version is " + targetVersion + ", latest is " + latestVersion + ".");
  }

  private static RestTfvcLocalRollbackApplyResult mapHttp(int changesetId, TfvcHttpException e) {
    if (e.getStatusCode() == 401) {
      return RestTfvcLocalRollbackApplyResult.authenticationFailed(
          changesetId,
          "TFVC local rollback apply failed with HTTP 401.",
          e.getResponseBody());
    }
    if (e.getStatusCode() == 403) {
      return RestTfvcLocalRollbackApplyResult.permissionDenied(
          changesetId,
          "TFVC local rollback apply failed with HTTP 403.",
          e.getResponseBody());
    }
    if (e.getStatusCode() == 404) {
      return RestTfvcLocalRollbackApplyResult.notFound(
          changesetId,
          "TFVC local rollback apply returned HTTP 404.",
          e.getResponseBody());
    }
    return RestTfvcLocalRollbackApplyResult.failed(
        changesetId,
        "TFVC local rollback apply failed with HTTP " + e.getStatusCode() + ".",
        e.getResponseBody());
  }

  private static boolean isServerPath(String path) {
    return path != null && path.replace('\\', '/').startsWith("$/");
  }

  private static String safeChangeType(String changeType) {
    return changeType == null || changeType.trim().isEmpty() ? "(empty)" : SecretRedactor.redact(changeType);
  }

  private static final class LocalOperation {
    private final Path localPath;
    private final byte[] expectedContent;
    private final byte[] targetContent;
    private final boolean delete;

    private LocalOperation(Path localPath, byte[] expectedContent, byte[] targetContent, boolean delete) {
      this.localPath = localPath;
      this.expectedContent = expectedContent;
      this.targetContent = targetContent;
      this.delete = delete;
    }

    static LocalOperation write(Path localPath, byte[] expectedContent, byte[] targetContent) {
      return new LocalOperation(localPath, expectedContent, targetContent, false);
    }

    static LocalOperation delete(Path localPath, byte[] expectedContent) {
      return new LocalOperation(localPath, expectedContent, null, true);
    }

    void validate(int changesetId) throws IOException, RollbackRefusalException {
      if (Files.isDirectory(localPath)) {
        throw RollbackRefusalException.validation(
            "TFVC local rollback apply refused because target is a directory: " + localPath);
      }
      if (expectedContent == null) {
        if (Files.exists(localPath)) {
          throw RollbackRefusalException.stale(
              "TFVC local rollback apply refused because local file already exists: " + localPath);
        }
        return;
      }
      if (!Files.isRegularFile(localPath)) {
        throw RollbackRefusalException.stale(
            "TFVC local rollback apply refused because local file is missing or not a regular file: " + localPath);
      }
      byte[] actual = Files.readAllBytes(localPath);
      if (!Arrays.equals(expectedContent, actual)) {
        throw RollbackRefusalException.stale(
            "TFVC local rollback apply refused because local file differs from changeset "
                + changesetId + ": " + localPath);
      }
    }

    void apply() throws IOException {
      if (delete) {
        if (Files.exists(localPath)) {
          localPath.toFile().setWritable(true);
        }
        Files.deleteIfExists(localPath);
        return;
      }
      Path parent = localPath.getParent();
      if (parent != null) {
        Files.createDirectories(parent);
      }
      if (Files.exists(localPath)) {
        localPath.toFile().setWritable(true);
      }
      Path tmp = Files.createTempFile(parent == null ? Paths.get(".") : parent, ".tfs-rollback-", ".tmp");
      try {
        Files.write(tmp, targetContent);
        try {
          Files.move(tmp, localPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
          Files.move(tmp, localPath, StandardCopyOption.REPLACE_EXISTING);
        }
      } finally {
        Files.deleteIfExists(tmp);
      }
    }
  }

  private static final class Backup {
    private final Path path;
    private final boolean existed;
    private final byte[] content;

    private Backup(Path path, boolean existed, byte[] content) {
      this.path = path;
      this.existed = existed;
      this.content = content;
    }

    static Backup capture(Path path) throws IOException {
      return Files.isRegularFile(path)
          ? new Backup(path, true, Files.readAllBytes(path))
          : new Backup(path, false, null);
    }

    void restore() throws IOException {
      if (!existed) {
        if (Files.exists(path)) {
          path.toFile().setWritable(true);
        }
        Files.deleteIfExists(path);
        return;
      }
      Path parent = path.getParent();
      if (parent != null) {
        Files.createDirectories(parent);
      }
      Files.write(path, content);
    }
  }

  private static final class RollbackRefusalException extends Exception {
    private final RestTfvcLocalRollbackApplyResult.Kind kind;
    private final String message;
    private final String diagnostic;

    private RollbackRefusalException(RestTfvcLocalRollbackApplyResult.Kind kind, String message, String diagnostic) {
      super(message);
      this.kind = kind;
      this.message = message;
      this.diagnostic = diagnostic;
    }

    static RollbackRefusalException validation(String message) {
      return new RollbackRefusalException(RestTfvcLocalRollbackApplyResult.Kind.VALIDATION_ERROR, message, message);
    }

    static RollbackRefusalException unsupported(String message, String diagnostic) {
      return new RollbackRefusalException(RestTfvcLocalRollbackApplyResult.Kind.UNSUPPORTED, message, diagnostic);
    }

    static RollbackRefusalException stale(String message) {
      return new RollbackRefusalException(RestTfvcLocalRollbackApplyResult.Kind.STALE_TARGET, message, message);
    }

    RestTfvcLocalRollbackApplyResult toResult(int changesetId) {
      if (RestTfvcLocalRollbackApplyResult.Kind.UNSUPPORTED.equals(kind)) {
        return RestTfvcLocalRollbackApplyResult.unsupported(changesetId, message, diagnostic);
      }
      if (RestTfvcLocalRollbackApplyResult.Kind.STALE_TARGET.equals(kind)) {
        return RestTfvcLocalRollbackApplyResult.staleTarget(changesetId, message);
      }
      return RestTfvcLocalRollbackApplyResult.validationError(changesetId, message);
    }
  }

  private static final class ChangeType {
    private final String normalized;

    private ChangeType(String normalized) {
      this.normalized = normalized;
    }

    static ChangeType parse(String text) {
      return new ChangeType(text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", ""));
    }

    boolean has(String token) {
      return normalized.contains(token.toLowerCase(Locale.ROOT));
    }
  }
}
