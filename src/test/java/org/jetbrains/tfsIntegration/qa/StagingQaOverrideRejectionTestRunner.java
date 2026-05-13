package org.jetbrains.tfsIntegration.qa;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

public final class StagingQaOverrideRejectionTestRunner {
  private StagingQaOverrideRejectionTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    Path projectRoot = Paths.get(System.getProperty("user.dir")).toAbsolutePath().normalize();
    testStagingRunnerRejectsPackagedJarOverride(projectRoot);
    testEvidenceVerifierRejectsPackagedVerificationOverride(projectRoot);
    System.out.println("All staging QA override rejection tests passed");
  }

  private static void testStagingRunnerRejectsPackagedJarOverride(Path projectRoot) throws Exception {
    Map<String, String> env = new HashMap<String, String>();
    env.put("TFVC_QA_LIVE", "0");
    env.put("TFVC_QA_ALLOW_NETWORK", "0");
    env.put("TFVC_QA_PACKAGED_JAR_OVERRIDE_VERIFIED", "1");
    ProcessResult result = runScript(projectRoot, projectRoot.resolve("scripts/run-staging-readonly-qa.sh"), env);
    assertExitCode(1, result, "staging runner packaged jar override");
    assertContains(result.output,
        "TFVC_QA_PACKAGED_JAR_OVERRIDE_VERIFIED is not accepted as packaged jar verification evidence.",
        "staging runner override rejection message");
  }

  private static void testEvidenceVerifierRejectsPackagedVerificationOverride(Path projectRoot) throws Exception {
    Path tempRoot = Files.createTempDirectory("tfvc-staging-evidence-override-test");
    try {
      Path evidence = tempRoot.resolve("evidence");
      Files.createDirectories(evidence);
      Path packagedJar = tempRoot.resolve("packaged.jar");
      write(packagedJar, "packaged jar placeholder\n");
      write(evidence.resolve("packaged-verification-output.txt"), "verification output placeholder\n");
      write(evidence.resolve("summary.txt"),
          "runner_runtime=compiled-source-harness\n"
              + "packaged_runtime_exercised=false\n"
              + "entra_oauth_packaged_runtime_exercised=false\n"
              + "entra_oauth_device_code_exercised=false\n"
              + "entra_oauth_refresh_exercised=false\n"
              + "entra_oauth_persistence_exercised=false\n");
      write(evidence.resolve("environment-redacted.txt"), "url_state=missing\npat_credential_state=missing\n");
      write(evidence.resolve("artifact-status.txt"),
          "packaged_jar_present=true\n"
              + "packaged_jar=" + packagedJar + "\n"
              + "packaged_jar_sha256=" + sha256(packagedJar) + "\n"
              + "packaged_verification_tool=scripts/verify-standalone-plugin.sh --status-only\n"
              + "packaged_verification_status=override\n");
      write(evidence.resolve("tfvc-results-redacted.txt"), "live_mode=skipped\n");
      write(evidence.resolve("wit-results-redacted.txt"), "live_mode=skipped\n");

      Path fakeBin = tempRoot.resolve("bin");
      Files.createDirectories(fakeBin);
      Path fakeRg = fakeBin.resolve("rg");
      write(fakeRg, "#!/usr/bin/env bash\nexit 1\n");
      fakeRg.toFile().setExecutable(true);

      Map<String, String> env = new HashMap<String, String>();
      String path = System.getenv("PATH");
      env.put("PATH", fakeBin.toString() + File.pathSeparator + (path == null ? "" : path));
      ProcessResult result = runScript(
          projectRoot,
          projectRoot.resolve("scripts/verify-staging-readonly-qa-evidence.sh"),
          env,
          evidence.toString());
      assertExitCode(1, result, "staging evidence verifier packaged status override");
      assertContainsAny(result.output, "staging evidence verifier override rejection message",
          "artifact-status.txt must include packaged_verification_status=passed from an explicit verifier.",
          "artifact-status.txt must not use self-attested packaged_verification_status=override.");
    } finally {
      deleteRecursively(tempRoot);
    }
  }

  private static ProcessResult runScript(Path projectRoot,
                                         Path script,
                                         Map<String, String> env,
                                         String... args) throws Exception {
    List<String> command = new ArrayList<String>();
    command.add("bash");
    command.add(script.toString());
    Collections.addAll(command, args);
    ProcessBuilder builder = new ProcessBuilder(command);
    builder.directory(projectRoot.toFile());
    builder.redirectErrorStream(true);
    builder.environment().putAll(env);
    Process process = builder.start();
    boolean finished = process.waitFor(30, TimeUnit.SECONDS);
    if (!finished) {
      process.destroyForcibly();
      throw new AssertionError("script timed out: " + script);
    }
    String output = readAll(process.getInputStream());
    return new ProcessResult(process.exitValue(), output);
  }

  private static String readAll(InputStream stream) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] buffer = new byte[4096];
    int read;
    while ((read = stream.read(buffer)) != -1) {
      out.write(buffer, 0, read);
    }
    return new String(out.toByteArray(), StandardCharsets.UTF_8);
  }

  private static void write(Path path, String text) throws IOException {
    Files.write(path, text.getBytes(StandardCharsets.UTF_8));
  }

  private static String sha256(Path path) throws IOException {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] bytes = digest.digest(Files.readAllBytes(path));
      StringBuilder result = new StringBuilder();
      for (byte value : bytes) {
        result.append(String.format("%02x", value & 0xff));
      }
      return result.toString();
    } catch (NoSuchAlgorithmException e) {
      throw new AssertionError("SHA-256 is unavailable", e);
    }
  }

  private static void assertExitCode(int expected, ProcessResult result, String label) {
    if (result.exitCode != expected) {
      throw new AssertionError(label + " exit code mismatch. expected=" + expected
          + " actual=" + result.exitCode + "\nOutput:\n" + result.output);
    }
  }

  private static void assertContains(String value, String expected, String label) {
    if (value == null || !value.contains(expected)) {
      throw new AssertionError(label + " missing expected text: " + expected + "\nOutput:\n" + value);
    }
  }

  private static void assertContainsAny(String value, String label, String... expectedValues) {
    if (value != null) {
      for (String expected : expectedValues) {
        if (value.contains(expected)) {
          return;
        }
      }
    }
    throw new AssertionError(label + " missing any expected text from " + java.util.Arrays.toString(expectedValues)
        + "\nOutput:\n" + value);
  }

  private static void deleteRecursively(Path root) throws IOException {
    if (root == null || !Files.exists(root)) {
      return;
    }
    IOException[] failure = new IOException[1];
    try (Stream<Path> paths = Files.walk(root)) {
      paths.sorted(Comparator.reverseOrder())
          .forEach(path -> {
            try {
              Files.deleteIfExists(path);
            } catch (IOException e) {
              failure[0] = e;
            }
          });
    }
    if (failure[0] != null) {
      throw failure[0];
    }
  }

  private static final class ProcessResult {
    private final int exitCode;
    private final String output;

    private ProcessResult(int exitCode, String output) {
      this.exitCode = exitCode;
      this.output = output;
    }
  }
}
