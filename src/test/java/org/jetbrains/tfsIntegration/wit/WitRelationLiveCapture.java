package org.jetbrains.tfsIntegration.wit;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItemField;
import org.jetbrains.tfsIntegration.tfvc.Json;
import org.jetbrains.tfsIntegration.tfvc.TfvcClientConfig;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;

public final class WitRelationLiveCapture {
  private static final int BATCH_SIZE = 200;

  private final TfvcClientConfig config;
  private final HttpClient httpClient;
  private final WitRelationCaptureSanitizer sanitizer = new WitRelationCaptureSanitizer();

  public WitRelationLiveCapture(TfvcClientConfig config) {
    this.config = config;
    this.httpClient = HttpClient.newBuilder()
        .connectTimeout(config.getRequestTimeout())
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build();
  }

  public CaptureResult capture(String captureName,
                               String label,
                               String wiql,
                               Path outputDir,
                               boolean commitSanitized)
      throws IOException, InterruptedException, WitException, TfvcException {
    validateGeneratedOutputDir(outputDir);
    String safeName = safeName(captureName);
    String safeLabel = safeName(label);
    Path rawDir = outputDir.resolve("raw");
    Path sanitizedDir = outputDir.resolve("sanitized");
    Files.createDirectories(rawDir);
    Files.createDirectories(sanitizedDir);

    String relationJson = postJson(wit("wiql"), Json.stringify(queryBody(wiql)));
    write(rawDir.resolve(safeName + "-" + safeLabel + "-relations.json"), relationJson);
    WitQueryResult relationResult = WitQueryResult.fromJson(Json.parse(relationJson));

    String batchJson = captureBatch(rawDir, safeName, safeLabel, relationResult.getRelationWorkItemIds());
    WitRelationCaptureSanitizer.SanitizedCapture sanitized = sanitizer.sanitizeBundle(relationJson, batchJson);
    Path sanitizedRelation = sanitizedDir.resolve(safeName + "-" + safeLabel + "-relations.json");
    Path sanitizedBatch = sanitizedDir.resolve(safeName + "-" + safeLabel + "-workitemsbatch.json");
    write(sanitizedRelation, sanitized.getRelationJson());
    write(sanitizedBatch, sanitized.getWorkItemsBatchJson());

    Path committedRelation = null;
    Path committedBatch = null;
    if (commitSanitized) {
      Path capturedDir = Paths.get(System.getProperty("user.dir"))
          .resolve(Paths.get("src", "test", "fixtures", "wit", "relations", "captured"));
      Files.createDirectories(capturedDir);
      committedRelation = capturedDir.resolve(safeName + "-" + safeLabel + "-relations.json");
      committedBatch = capturedDir.resolve(safeName + "-" + safeLabel + "-workitemsbatch.json");
      WitRelationFixtureSecretScanner.assertClean(committedRelation.toString(), sanitized.getRelationJson());
      WitRelationFixtureSecretScanner.assertClean(committedBatch.toString(), sanitized.getWorkItemsBatchJson());
      write(committedRelation, sanitized.getRelationJson());
      write(committedBatch, sanitized.getWorkItemsBatchJson());
    }

    return new CaptureResult(rawDir, sanitizedDir, sanitizedRelation, sanitizedBatch, committedRelation, committedBatch);
  }

  private String captureBatch(Path rawDir, String safeName, String safeLabel, List<Integer> ids)
      throws IOException, InterruptedException, WitException, TfvcException {
    List<Object> values = new ArrayList<Object>();
    for (int start = 0; start < ids.size(); start += BATCH_SIZE) {
      int end = Math.min(start + BATCH_SIZE, ids.size());
      String body = postJson(wit("workitemsbatch"), Json.stringify(batchBody(ids.subList(start, end))));
      write(rawDir.resolve(safeName + "-" + safeLabel + "-workitemsbatch-" + ((start / BATCH_SIZE) + 1) + ".json"),
          body);
      Map<String, Object> parsed = Json.asObject(Json.parse(body));
      values.addAll(Json.asList(parsed.get("value")));
    }
    Map<String, Object> combined = new LinkedHashMap<String, Object>();
    combined.put("count", Integer.valueOf(values.size()));
    combined.put("value", values);
    return Json.stringify(combined);
  }

  private String postJson(URI uri, String body) throws IOException, InterruptedException, WitException {
    HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
        .timeout(config.getRequestTimeout())
        .header("Accept", "application/json")
        .header("User-Agent", config.getUserAgent())
        .header("Content-Type", "application/json");
    try {
      config.getAuthProvider().apply(builder);
    } catch (TfvcException e) {
      throw new WitException("Cannot apply WIT REST authentication: " + e.getMessage(), e);
    }
    HttpResponse<byte[]> response = httpClient.send(
        builder.POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build(),
        HttpResponse.BodyHandlers.ofByteArray());
    int status = response.statusCode();
    if (status < 200 || status >= 300) {
      throw new WitHttpException(status, uri, new String(response.body(), StandardCharsets.UTF_8));
    }
    return new String(response.body(), StandardCharsets.UTF_8);
  }

  private URI wit(String resource) {
    StringBuilder uri = new StringBuilder(config.getServerUri().toString());
    if (!config.getProject().isEmpty()) {
      uri.append('/').append(encodePathSegment(config.getProject()));
    }
    uri.append("/_apis/wit/").append(resource).append("?api-version=").append(encodeQuery(config.getApiVersion()));
    return URI.create(uri.toString());
  }

  private static Map<String, Object> queryBody(String wiql) {
    Map<String, Object> body = new LinkedHashMap<String, Object>();
    body.put("query", wiql);
    return body;
  }

  private static Map<String, Object> batchBody(List<Integer> ids) {
    Map<String, Object> body = new LinkedHashMap<String, Object>();
    body.put("ids", ids);
    body.put("fields", workItemFields());
    body.put("$expand", "None");
    body.put("errorPolicy", "Omit");
    return body;
  }

  private static List<String> workItemFields() {
    List<String> fields = new ArrayList<String>();
    fields.add(WorkItemField.ID.getSerialized());
    fields.add(WorkItemField.STATE.getSerialized());
    fields.add(WorkItemField.TITLE.getSerialized());
    fields.add(WorkItemField.TYPE.getSerialized());
    fields.add(WorkItemField.REASON.getSerialized());
    fields.add(WorkItemField.REVISION.getSerialized());
    fields.add(WorkItemField.ASSIGNED_TO.getSerialized());
    return fields;
  }

  private static void write(Path path, String text) throws IOException {
    Files.createDirectories(path.getParent());
    Files.writeString(path, text, StandardCharsets.UTF_8);
  }

  private static void validateGeneratedOutputDir(Path outputDir) {
    if (outputDir == null) {
      throw new IllegalArgumentException("capture output directory must not be null.");
    }
    Path projectRoot = Paths.get(System.getProperty("user.dir")).toAbsolutePath().normalize();
    Path normalized = outputDir.toAbsolutePath().normalize();
    Path buildRoot = projectRoot.resolve("build").normalize();
    if (normalized.startsWith(projectRoot) && !normalized.startsWith(buildRoot)) {
      throw new IllegalArgumentException("raw WIT relation captures inside the workspace must be written under build/: " +
          normalized);
    }
  }

  private static String safeName(String value) {
    String text = value == null ? "capture" : value.trim();
    if (text.isEmpty()) {
      text = "capture";
    }
    return text.replaceAll("[^A-Za-z0-9_.-]", "-");
  }

  private static String encodePathSegment(String value) {
    return encode(value, false).replace("%2F", "/");
  }

  private static String encodeQuery(String value) {
    return encode(value, true);
  }

  private static String encode(String value, boolean query) {
    StringBuilder out = new StringBuilder();
    byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
    for (byte raw : bytes) {
      int ch = raw & 0xff;
      if ((ch >= 'A' && ch <= 'Z') ||
          (ch >= 'a' && ch <= 'z') ||
          (ch >= '0' && ch <= '9') ||
          ch == '-' || ch == '.' || ch == '_' || ch == '~' ||
          (query && ch == '$')) {
        out.append((char) ch);
      } else {
        out.append('%');
        String hex = Integer.toHexString(ch).toUpperCase();
        if (hex.length() == 1) {
          out.append('0');
        }
        out.append(hex);
      }
    }
    return out.toString();
  }

  public static final class CaptureResult {
    private final Path rawDir;
    private final Path sanitizedDir;
    private final Path sanitizedRelation;
    private final Path sanitizedBatch;
    private final Path committedRelation;
    private final Path committedBatch;

    private CaptureResult(Path rawDir,
                          Path sanitizedDir,
                          Path sanitizedRelation,
                          Path sanitizedBatch,
                          Path committedRelation,
                          Path committedBatch) {
      this.rawDir = rawDir;
      this.sanitizedDir = sanitizedDir;
      this.sanitizedRelation = sanitizedRelation;
      this.sanitizedBatch = sanitizedBatch;
      this.committedRelation = committedRelation;
      this.committedBatch = committedBatch;
    }

    public Path getRawDir() {
      return rawDir;
    }

    public Path getSanitizedDir() {
      return sanitizedDir;
    }

    public Path getSanitizedRelation() {
      return sanitizedRelation;
    }

    public Path getSanitizedBatch() {
      return sanitizedBatch;
    }

    public Path getCommittedRelation() {
      return committedRelation;
    }

    public Path getCommittedBatch() {
      return committedBatch;
    }
  }
}
