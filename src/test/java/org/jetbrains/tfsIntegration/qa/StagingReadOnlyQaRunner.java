package org.jetbrains.tfsIntegration.qa;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.jetbrains.tfsIntegration.core.tfs.modern.WitRelationQueryHydrator;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItemField;
import org.jetbrains.tfsIntegration.tfvc.Page;
import org.jetbrains.tfsIntegration.tfvc.PageRequest;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcClient;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcAuthProvider;
import org.jetbrains.tfsIntegration.tfvc.TfvcChange;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangeset;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetQuery;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetRef;
import org.jetbrains.tfsIntegration.tfvc.TfvcClientConfig;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;
import org.jetbrains.tfsIntegration.tfvc.TfvcHttpException;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;
import org.jetbrains.tfsIntegration.tfvc.TfvcLabel;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;
import org.jetbrains.tfsIntegration.tfvc.TfvcVersionDescriptor;
import org.jetbrains.tfsIntegration.wit.RestWitClient;
import org.jetbrains.tfsIntegration.wit.WitException;
import org.jetbrains.tfsIntegration.wit.WitHttpException;
import org.jetbrains.tfsIntegration.wit.WitQueryResult;
import org.jetbrains.tfsIntegration.wit.WitUnsupportedOperationException;
import org.jetbrains.tfsIntegration.wit.WitWorkItem;

public final class StagingReadOnlyQaRunner {
  private static final String LIVE = "TFVC_QA_LIVE";
  private static final String ALLOW_NETWORK = "TFVC_QA_ALLOW_NETWORK";
  private static final String URL = "TFVC_QA_URL";
  private static final String PROJECT = "TFVC_QA_PROJECT";
  private static final String AUTH_MODE = "TFVC_QA_AUTH_MODE";
  private static final String PAT = "TFVC_QA_PAT";
  private static final String BEARER = "TFVC_QA_BEARER";
  private static final String USERNAME = "TFVC_QA_USERNAME";
  private static final String PASSWORD = "TFVC_QA_PASSWORD";
  private static final String SERVER_PATH = "TFVC_QA_SERVER_PATH";
  private static final String FOLDER_PATH = "TFVC_QA_FOLDER_PATH";
  private static final String CHANGESET_ID = "TFVC_QA_CHANGESET_ID";
  private static final String LABEL_NAME = "TFVC_QA_LABEL_NAME";
  private static final String WIQL_FLAT = "TFVC_QA_WIQL_FLAT";
  private static final String WIQL_ONEHOP = "TFVC_QA_WIQL_ONEHOP";
  private static final String WIQL_TREE = "TFVC_QA_WIQL_TREE";
  private static final String OUTPUT_DIR = "TFVC_QA_OUTPUT_DIR";
  private static final String FETCH_CONTENT = "TFVC_QA_FETCH_CONTENT";
  private static final String PLUGIN_DIR = "TFVC_QA_PLUGIN_DIR";
  private static final String IDE_CONTENTS = "TFVC_QA_IDE_CONTENTS";
  private static final String PACKAGED_JAR = "TFVC_QA_PACKAGED_JAR";
  private static final String PACKAGED_VERIFICATION_TOOL = "TFVC_QA_PACKAGED_VERIFICATION_TOOL";
  private static final String PACKAGED_VERIFICATION_STATUS = "TFVC_QA_PACKAGED_VERIFICATION_STATUS";
  private static final String PACKAGED_VERIFICATION_SHA256 = "TFVC_QA_PACKAGED_VERIFICATION_SHA256";
  private static final String PACKAGED_VERIFICATION_OUTPUT = "TFVC_QA_PACKAGED_VERIFICATION_OUTPUT";
  private static final String PACKAGED_VERIFICATION_OUTPUT_SHA256 = "TFVC_QA_PACKAGED_VERIFICATION_OUTPUT_SHA256";

  private static final String DEFAULT_PLUGIN_DIR = "dist/tfsIntegration";
  private static final String DEFAULT_IDE_CONTENTS = "/Applications/IntelliJ IDEA CE_2022_3_3.app/Contents";
  private static final DateTimeFormatter STAMP =
      DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

  private final Path projectRoot;
  private final Path runDir;
  private final List<String> tfvcResults = new ArrayList<String>();
  private final List<String> witResults = new ArrayList<String>();
  private final List<String> failures = new ArrayList<String>();
  private boolean activeLiveMode;

  private StagingReadOnlyQaRunner(Path projectRoot, Path runDir) {
    this.projectRoot = projectRoot;
    this.runDir = runDir;
  }

  public static void main(String[] args) throws Exception {
    Path projectRoot = Paths.get(System.getProperty("user.dir")).toAbsolutePath().normalize();
    Path outputRoot = outputRoot(projectRoot);
    validateGeneratedOutputDir(projectRoot, outputRoot);
    Path runDir = outputRoot.resolve(STAMP.format(Instant.now()));
    StagingReadOnlyQaRunner runner = new StagingReadOnlyQaRunner(projectRoot, runDir);
    int status = runner.run();
    System.out.println("Staging read-only QA evidence: " + runDir);
    if (status != 0) {
      System.exit(status);
    }
  }

  private int run() throws Exception {
    Files.createDirectories(runDir);
    activeLiveMode = enabled(LIVE) && enabled(ALLOW_NETWORK);
    writeSummary();
    writeEnvironment();
    writeArtifactStatus();

    if (!activeLiveMode) {
      tfvcResults.add("live_mode=skipped");
      tfvcResults.add("reason=Set " + LIVE + "=1 and " + ALLOW_NETWORK + "=1 to run live read-only checks.");
      witResults.add("live_mode=skipped");
      writeResults();
      return 0;
    }

    List<String> missing = missingLiveRequirements();
    if (!missing.isEmpty()) {
      failures.add("missing_required_variables=" + missing);
      writeResults();
      return 2;
    }

    TfvcClientConfig config = liveConfig();
    try (RestTfvcClient tfvc = new RestTfvcClient(config);
         RestWitClient wit = new RestWitClient(config)) {
      runTfvcChecks(tfvc);
      runWitChecks(wit);
    }
    writeResults();
    return failures.isEmpty() ? 0 : 2;
  }

  private void runTfvcChecks(RestTfvcClient client) {
    tfvcResults.add("auth_preflight=created_client");
    tfvcResults.add("auth_mode=" + normalizedAuthMode());
    check("tfvc.item_metadata", tfvcResults, new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        String path = env(SERVER_PATH);
        if (!hasText(path)) {
          skipped(tfvcResults, "tfvc.item_metadata", SERVER_PATH + " not supplied");
          return;
        }
        TfvcItem item = client.getItem(path, TfvcVersionDescriptor.latest(), false);
        tfvcResults.add("tfvc.item_metadata.status=passed");
        tfvcResults.add("tfvc.item_metadata.item_id_present=" + (item.getItemId() != null));
        tfvcResults.add("tfvc.item_metadata.version=" + item.getVersion());
        tfvcResults.add("tfvc.item_metadata.folder=" + item.isFolder());
        tfvcResults.add("tfvc.item_metadata.size_present=" + (item.getSize() != null));
      }
    });
    check("tfvc.item_content", tfvcResults, new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        String path = env(SERVER_PATH);
        if (!enabled(FETCH_CONTENT)) {
          skipped(tfvcResults, "tfvc.item_content", FETCH_CONTENT + " not enabled");
          return;
        }
        if (!hasText(path)) {
          skipped(tfvcResults, "tfvc.item_content", SERVER_PATH + " not supplied");
          return;
        }
        TfvcItem metadata = client.getItem(path, TfvcVersionDescriptor.latest(), false);
        Long size = metadata.getSize();
        if (size != null && size.longValue() > 65536L) {
          skipped(tfvcResults, "tfvc.item_content", "item larger than 65536 bytes");
          return;
        }
        byte[] content = client.getItemContent(path, TfvcVersionDescriptor.latest());
        tfvcResults.add("tfvc.item_content.status=passed");
        tfvcResults.add("tfvc.item_content.byte_count=" + content.length);
      }
    });
    check("tfvc.history", tfvcResults, new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        String path = env(SERVER_PATH);
        if (!hasText(path)) {
          skipped(tfvcResults, "tfvc.history", SERVER_PATH + " not supplied");
          return;
        }
        Page<TfvcChangesetRef> page =
            client.listChangesets(new TfvcChangesetQuery().itemPath(path), PageRequest.first(20));
        tfvcResults.add("tfvc.history.status=passed");
        tfvcResults.add("tfvc.history.page_count=1");
        tfvcResults.add("tfvc.history.result_count=" + page.getValues().size());
        tfvcResults.add("tfvc.history.has_more=" + page.hasMore());
      }
    });
    check("tfvc.changeset_details", tfvcResults, new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        Integer id = intEnv(CHANGESET_ID);
        if (id == null) {
          skipped(tfvcResults, "tfvc.changeset_details", CHANGESET_ID + " not supplied");
          return;
        }
        TfvcChangeset changeset = client.getChangeset(id.intValue(), 1, false, false);
        Page<TfvcChange> changes = client.getChangesetChanges(id.intValue(), PageRequest.first(100));
        tfvcResults.add("tfvc.changeset_details.status=passed");
        tfvcResults.add("tfvc.changeset_details.metadata_change_count=" + changeset.getChanges().size());
        tfvcResults.add("tfvc.changeset_details.page_change_count=" + changes.getValues().size());
        tfvcResults.add("tfvc.changeset_details.has_more=" + changes.hasMore());
      }
    });
    check("tfvc.folder_children", tfvcResults, new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        String path = env(FOLDER_PATH);
        if (!hasText(path)) {
          skipped(tfvcResults, "tfvc.folder_children", FOLDER_PATH + " not supplied");
          return;
        }
        Page<TfvcItem> page = client.listItems(path, "OneLevel", TfvcVersionDescriptor.latest(), PageRequest.first(100));
        tfvcResults.add("tfvc.folder_children.status=passed");
        tfvcResults.add("tfvc.folder_children.result_count=" + page.getValues().size());
        tfvcResults.add("tfvc.folder_children.has_more=" + page.hasMore());
      }
    });
    check("tfvc.labels", tfvcResults, new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        String label = env(LABEL_NAME);
        if (!hasText(label)) {
          skipped(tfvcResults, "tfvc.labels", LABEL_NAME + " not supplied");
          return;
        }
        Page<TfvcLabel> page = client.listLabels("$/", label, null, PageRequest.first(50));
        tfvcResults.add("tfvc.labels.status=passed");
        tfvcResults.add("tfvc.labels.result_count=" + page.getValues().size());
        tfvcResults.add("tfvc.labels.has_more=" + page.hasMore());
      }
    });
  }

  private void runWitChecks(RestWitClient client) {
    check("wit.flat_wiql", witResults, new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        String wiql = env(WIQL_FLAT);
        if (!hasText(wiql)) {
          skipped(witResults, "wit.flat_wiql", WIQL_FLAT + " not supplied");
          return;
        }
        WitQueryResult result = client.queryByWiql(wiql, 0);
        List<Integer> ids = result.getWorkItemIds();
        int hydrated = hydrateIds(client, ids);
        witResults.add("wit.flat_wiql.status=passed");
        witResults.add("wit.flat_wiql.id_count=" + ids.size());
        witResults.add("wit.flat_wiql.batch_count=" + batchCount(ids.size()));
        witResults.add("wit.flat_wiql.hydrated_count=" + hydrated);
      }
    });
    runRelationCheck(client, "wit.onehop_wiql", WIQL_ONEHOP);
    runRelationCheck(client, "wit.tree_wiql", WIQL_TREE);
  }

  private void runRelationCheck(final RestWitClient client, final String label, final String variable) {
    check(label, witResults, new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        String wiql = env(variable);
        if (!hasText(wiql)) {
          skipped(witResults, label, variable + " not supplied");
          return;
        }
        WitQueryResult result = client.queryRelationsByWiql(wiql, 0);
        List<Integer> ids = WitRelationQueryHydrator.collectUniqueRelationIds(result);
        int hydrated = hydrateIds(client, ids);
        witResults.add(label + ".status=passed");
        witResults.add(label + ".relation_count=" + result.getWorkItemRelations().size());
        witResults.add(label + ".unique_endpoint_count=" + ids.size());
        witResults.add(label + ".batch_count=" + batchCount(ids.size()));
        witResults.add(label + ".hydrated_count=" + hydrated);
      }
    });
  }

  private int hydrateIds(RestWitClient client, List<Integer> ids) throws IOException, InterruptedException, WitException {
    int hydrated = 0;
    List<String> fields = Arrays.asList(WorkItemField.ID.getSerialized());
    for (int start = 0; start < ids.size(); start += 200) {
      int end = Math.min(start + 200, ids.size());
      List<WitWorkItem> batch = client.getWorkItemsBatch(ids.subList(start, end), fields, "None", "Omit");
      hydrated += batch.size();
    }
    return hydrated;
  }

  private void check(String label, List<String> results, ThrowingRunnable runnable) {
    try {
      runnable.run();
    } catch (TfvcUnsupportedOperationException | WitUnsupportedOperationException e) {
      results.add(label + ".status=unsupported");
      results.add(label + ".message=" + safeMessage(e));
    } catch (Throwable t) {
      results.add(label + ".status=failed");
      String failure = label + "=" + safeFailure(t);
      results.add(label + ".failure=" + safeFailure(t));
      failures.add(failure);
    }
  }

  private void writeSummary() throws IOException {
    List<String> lines = new ArrayList<String>();
    lines.add("run_timestamp_utc=" + Instant.now());
    lines.add("live_requested=" + enabled(LIVE));
    lines.add("network_allowed=" + enabled(ALLOW_NETWORK));
    lines.add("live_checks_active=" + activeLiveMode);
    lines.add("scope=read-only");
    lines.add("runner_runtime=compiled-source-harness");
    lines.add("packaged_runtime_exercised=false");
    lines.add("entra_oauth_packaged_runtime_exercised=false");
    lines.add("entra_oauth_device_code_exercised=false");
    lines.add("entra_oauth_refresh_exercised=false");
    lines.add("entra_oauth_persistence_exercised=false");
    lines.add("mutation_checks=not_run");
    lines.add("checkin_checks=not_run");
    lines.add("install_or_rollback=not_run");
    write("summary.txt", lines);
  }

  private void writeEnvironment() throws IOException {
    List<String> lines = new ArrayList<String>();
    lines.add("java.version=" + System.getProperty("java.version"));
    lines.add("os.name=" + System.getProperty("os.name"));
    lines.add("os.arch=" + System.getProperty("os.arch"));
    lines.add("ide_contents=" + envOrDefault(IDE_CONTENTS, DEFAULT_IDE_CONTENTS));
    lines.add("url_state=" + state(URL));
    lines.add("url_redacted=" + safeUri(env(URL)));
    lines.add("project_state=" + state(PROJECT));
    lines.add("project_redacted=" + redactedValue(PROJECT));
    lines.add("auth_mode=" + normalizedAuthMode());
    lines.add("auth_runtime_scope=" + authRuntimeScope());
    lines.add("pat_credential_state=" + state(PAT));
    lines.add("bearer_credential_state=" + state(BEARER));
    lines.add("username_state=" + state(USERNAME));
    lines.add("password_credential_state=" + state(PASSWORD));
    lines.add("server_path_state=" + state(SERVER_PATH));
    lines.add("folder_path_state=" + state(FOLDER_PATH));
    lines.add("changeset_id_state=" + state(CHANGESET_ID));
    lines.add("label_name_state=" + state(LABEL_NAME));
    lines.add("wiql_flat_state=" + state(WIQL_FLAT));
    lines.add("wiql_onehop_state=" + state(WIQL_ONEHOP));
    lines.add("wiql_tree_state=" + state(WIQL_TREE));
    write("environment-redacted.txt", lines);
  }

  private void writeArtifactStatus() throws IOException {
    Path pluginDir = Paths.get(envOrDefault(PLUGIN_DIR, DEFAULT_PLUGIN_DIR));
    Path installedJar = pluginDir.resolve(Paths.get("lib", "tfsIntegration.jar"));
    Path packagedJar = Paths.get(envOrDefault(PACKAGED_JAR,
        projectRoot.resolve(Paths.get("dist", "tfsIntegration", "lib", "tfsIntegration.jar")).toString()));
    String installedSha = sha256IfExists(installedJar);
    String packagedSha = sha256IfExists(packagedJar);
    Path packagedVerificationOutput = copyPackagedVerificationOutput();
    String packagedVerificationOutputFile =
        packagedVerificationOutput == null ? "missing" : packagedVerificationOutput.getFileName().toString();
    String packagedVerificationOutputSha =
        packagedVerificationOutput == null ? "missing" : sha256IfExists(packagedVerificationOutput);
    List<String> lines = new ArrayList<String>();
    lines.add("installed_plugin_dir=" + pluginDir);
    lines.add("installed_jar_present=" + Files.isRegularFile(installedJar));
    lines.add("installed_jar_sha256=" + installedSha);
    lines.add("packaged_jar=" + packagedJar);
    lines.add("packaged_jar_present=" + Files.isRegularFile(packagedJar));
    lines.add("packaged_jar_sha256=" + packagedSha);
    lines.add("installed_equals_packaged=" + (hasText(installedSha) && installedSha.equals(packagedSha)));
    lines.add("runner_runtime=compiled-source-harness");
    lines.add("packaged_runtime_exercised=false");
    lines.add("entra_oauth_packaged_runtime_exercised=false");
    lines.add("entra_oauth_device_code_exercised=false");
    lines.add("entra_oauth_refresh_exercised=false");
    lines.add("entra_oauth_persistence_exercised=false");
    lines.add("packaged_verification_tool=" + envOrDefault(PACKAGED_VERIFICATION_TOOL, "missing"));
    lines.add("packaged_verification_status=" + envOrDefault(PACKAGED_VERIFICATION_STATUS, "missing"));
    lines.add("packaged_verification_sha256=" + envOrDefault(PACKAGED_VERIFICATION_SHA256, "missing"));
    lines.add("packaged_verification_matches_packaged_sha=" +
        (isSha256(packagedSha) && packagedSha.equals(env(PACKAGED_VERIFICATION_SHA256))));
    lines.add("packaged_verification_output_file=" + packagedVerificationOutputFile);
    lines.add("packaged_verification_output_sha256=" + packagedVerificationOutputSha);
    lines.add("packaged_verification_output_matches_sha=" +
        (isSha256(packagedVerificationOutputSha) &&
            packagedVerificationOutputSha.equals(env(PACKAGED_VERIFICATION_OUTPUT_SHA256))));
    write("artifact-status.txt", lines);
  }

  private Path copyPackagedVerificationOutput() throws IOException {
    String outputPath = env(PACKAGED_VERIFICATION_OUTPUT);
    if (!hasText(outputPath)) {
      return null;
    }
    Path source = Paths.get(outputPath).toAbsolutePath().normalize();
    if (!Files.isRegularFile(source)) {
      throw new IOException("Packaged verification output not found: " + source);
    }
    Path target = runDir.resolve("packaged-verification-output.txt");
    Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
    return target;
  }

  private void writeResults() throws IOException {
    write("tfvc-results-redacted.txt", tfvcResults);
    write("wit-results-redacted.txt", witResults);
    if (!failures.isEmpty()) {
      write("failures-redacted.txt", failures);
    }
  }

  private TfvcClientConfig liveConfig() {
    return TfvcClientConfig.builder(URI.create(env(URL)))
        .project(env(PROJECT))
        .apiVersion("7.1")
        .authProvider(authProvider())
        .requestTimeout(Duration.ofSeconds(30))
        .userAgent("tfsIntegration-staging-readonly-qa")
        .build();
  }

  private TfvcAuthProvider authProvider() {
    String mode = normalizedAuthMode();
    if ("PAT".equals(mode)) {
      return TfvcAuthProvider.pat(env(PAT));
    }
    if ("BEARER".equals(mode)) {
      return TfvcAuthProvider.bearer(env(BEARER));
    }
    if ("BASIC".equals(mode)) {
      return TfvcAuthProvider.basic(env(USERNAME), env(PASSWORD));
    }
    throw new IllegalArgumentException("Unsupported " + AUTH_MODE + ". Expected PAT, BEARER, or BASIC.");
  }

  private List<String> missingLiveRequirements() {
    List<String> missing = new ArrayList<String>();
    require(missing, URL);
    require(missing, PROJECT);
    require(missing, AUTH_MODE);
    String mode = normalizedAuthMode();
    if ("PAT".equals(mode)) {
      require(missing, PAT);
    } else if ("BEARER".equals(mode)) {
      require(missing, BEARER);
    } else if ("BASIC".equals(mode)) {
      require(missing, USERNAME);
      require(missing, PASSWORD);
    } else if (hasText(env(AUTH_MODE))) {
      missing.add(AUTH_MODE + "(expected PAT|BEARER|BASIC; ENTRA_OAUTH is not covered by this compiled-source bearer/PAT/BASIC QA harness)");
    }
    return missing;
  }

  private static void require(List<String> missing, String name) {
    if (!hasText(env(name))) {
      missing.add(name);
    }
  }

  private static void skipped(List<String> results, String label, String reason) {
    results.add(label + ".status=skipped");
    results.add(label + ".reason=" + reason);
  }

  private static int batchCount(int size) {
    return size == 0 ? 0 : ((size + 199) / 200);
  }

  private static Integer intEnv(String name) {
    String value = env(name);
    if (!hasText(value)) {
      return null;
    }
    return Integer.valueOf(value.trim());
  }

  private static String normalizedAuthMode() {
    String mode = env(AUTH_MODE);
    return hasText(mode) ? mode.trim().toUpperCase() : "unset";
  }

  private static String authRuntimeScope() {
    String mode = normalizedAuthMode();
    if ("BEARER".equals(mode)) {
      return "preissued_bearer_compiled_source_rest_only";
    }
    if ("ENTRA".equals(mode) || "ENTRA_OAUTH".equals(mode)) {
      return "unsupported_not_packaged_oauth_device_code_refresh_or_persistence";
    }
    return "compiled_source_rest_only";
  }

  private static String safeFailure(Throwable t) {
    if (t instanceof TfvcHttpException) {
      return t.getClass().getSimpleName() + "(status=" + ((TfvcHttpException) t).getStatusCode() + ")";
    }
    if (t instanceof WitHttpException) {
      return t.getClass().getSimpleName() + "(status=" + ((WitHttpException) t).getStatusCode() + ")";
    }
    return t.getClass().getSimpleName() + "(" + safeMessage(t) + ")";
  }

  private static String safeMessage(Throwable t) {
    String message = t.getMessage();
    if (!hasText(message)) {
      return "no-message";
    }
    return SecretRedactor.redact(message)
        .replaceAll("https?://[^\\s]+", "https://<redacted-url>")
        .replaceAll("\\$/[^\\s]+", "<redacted-tfvc-path>");
  }

  private static String safeUri(String value) {
    if (!hasText(value)) {
      return "unset";
    }
    try {
      URI uri = URI.create(value);
      String scheme = uri.getScheme() == null ? "unknown" : uri.getScheme();
      return scheme + "://<redacted-host>/<redacted-path>";
    } catch (IllegalArgumentException e) {
      return "invalid-redacted";
    }
  }

  private static String redactedValue(String variable) {
    String value = env(variable);
    if (!hasText(value)) {
      return "unset";
    }
    return "<redacted:" + value.trim().length() + "-chars>";
  }

  private static String state(String variable) {
    return hasText(env(variable)) ? "present-redacted" : "missing";
  }

  private static boolean enabled(String variable) {
    String value = env(variable);
    return "1".equals(value);
  }

  private static Path outputRoot(Path projectRoot) {
    String configured = env(OUTPUT_DIR);
    if (hasText(configured)) {
      return Paths.get(configured).toAbsolutePath().normalize();
    }
    return projectRoot.resolve(Paths.get("build", "staging-readonly-qa")).toAbsolutePath().normalize();
  }

  private static void validateGeneratedOutputDir(Path projectRoot, Path outputRoot) {
    Path buildRoot = projectRoot.resolve("build").normalize();
    if (outputRoot.startsWith(projectRoot) && !outputRoot.startsWith(buildRoot)) {
      throw new IllegalArgumentException("QA evidence inside the workspace must be written under build/: " + outputRoot);
    }
  }

  private static String sha256IfExists(Path path) throws IOException {
    if (!Files.isRegularFile(path)) {
      return "missing";
    }
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] bytes = Files.readAllBytes(path);
      byte[] hash = digest.digest(bytes);
      StringBuilder result = new StringBuilder(hash.length * 2);
      for (byte value : hash) {
        String hex = Integer.toHexString(value & 0xff);
        if (hex.length() == 1) {
          result.append('0');
        }
        result.append(hex);
      }
      return result.toString();
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 digest is unavailable", e);
    }
  }

  private void write(String fileName, List<String> lines) throws IOException {
    Files.createDirectories(runDir);
    Files.write(runDir.resolve(fileName), lines, StandardCharsets.UTF_8);
  }

  private static String envOrDefault(String name, String defaultValue) {
    String value = env(name);
    return hasText(value) ? value : defaultValue;
  }

  private static String env(String name) {
    return System.getenv(name);
  }

  private static boolean hasText(String value) {
    return value != null && !value.trim().isEmpty();
  }

  private static boolean isSha256(String value) {
    return value != null && value.matches("[0-9a-f]{64}");
  }

  private interface ThrowingRunnable {
    void run() throws Exception;
  }
}
