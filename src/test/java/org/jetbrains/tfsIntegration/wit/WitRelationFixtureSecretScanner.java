package org.jetbrains.tfsIntegration.wit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public final class WitRelationFixtureSecretScanner {
  private static final Pattern URL_PATTERN = Pattern.compile("https?://([^/\"'\\s]+)", Pattern.CASE_INSENSITIVE);
  private static final Pattern EMAIL_PATTERN = Pattern.compile(
      "[A-Z0-9._%+-]+@([A-Z0-9.-]+\\.[A-Z]{2,})", Pattern.CASE_INSENSITIVE);
  private static final Pattern JWT_PATTERN = Pattern.compile(
      "eyJ[A-Za-z0-9_-]*\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+", Pattern.CASE_INSENSITIVE);
  private static final Pattern TOKEN_PATTERN = Pattern.compile(
      "\"?(authorization|access_token|refresh_token|id_token|pat|token|password|passwd|pwd|secret|client_secret|cookie|set-cookie|fedauth|vssps\\.token)\"?\\s*[=:]\\s*\"?[^\\s\"',;}{]{4,}",
      Pattern.CASE_INSENSITIVE);
  private static final Pattern AUTH_SCHEME_PATTERN = Pattern.compile(
      "\\b(Basic|Bearer|NTLM|Negotiate)\\s+[A-Za-z0-9._~+/=-]{8,}", Pattern.CASE_INSENSITIVE);
  private static final Pattern BASIC_AUTH_URL_PATTERN = Pattern.compile(
      "https?://[^/\\s\"']+:[^/\\s\"']+@", Pattern.CASE_INSENSITIVE);

  private WitRelationFixtureSecretScanner() {
  }

  public static void assertClean(String name, String text) {
    List<String> findings = scanText(name, text);
    if (!findings.isEmpty()) {
      throw new IllegalArgumentException("Secret scan failed for " + name + ": " + findings);
    }
  }

  public static List<String> scanText(String name, String text) {
    List<String> findings = new ArrayList<String>();
    if (text == null) {
      return findings;
    }
    addIf(findings, text.toLowerCase(Locale.ROOT).contains("authorization"), name + ": Authorization");
    addIf(findings, TOKEN_PATTERN.matcher(text).find(), name + ": token-like key/value");
    addIf(findings, AUTH_SCHEME_PATTERN.matcher(text).find(), name + ": auth scheme token");
    addIf(findings, JWT_PATTERN.matcher(text).find(), name + ": JWT-like token");
    addIf(findings, BASIC_AUTH_URL_PATTERN.matcher(text).find(), name + ": basic-auth URL");
    addForbiddenUrls(name, text, findings);
    addForbiddenEmails(name, text, findings);
    addEnvironmentLeaks(name, text, findings);
    return findings;
  }

  public static List<String> scanFixtureTree(Path root) throws IOException {
    List<String> findings = new ArrayList<String>();
    if (!Files.exists(root)) {
      return findings;
    }
    try (Stream<Path> paths = Files.walk(root)) {
      paths.filter(Files::isRegularFile)
          .filter(path -> path.getFileName().toString().endsWith(".json"))
          .forEach(path -> {
            try {
              findings.addAll(scanText(root.relativize(path).toString(),
                  Files.readString(path, StandardCharsets.UTF_8)));
            } catch (IOException e) {
              findings.add(path + ": " + e.getMessage());
            }
          });
    }
    return findings;
  }

  private static void addForbiddenUrls(String name, String text, List<String> findings) {
    Matcher matcher = URL_PATTERN.matcher(text);
    while (matcher.find()) {
      String host = matcher.group(1).toLowerCase(Locale.ROOT);
      if (host.equals("example.invalid") || host.equals("dev.azure.example.invalid")) {
        continue;
      }
      findings.add(name + ": forbidden URL host " + host);
    }
  }

  private static void addForbiddenEmails(String name, String text, List<String> findings) {
    Matcher matcher = EMAIL_PATTERN.matcher(text);
    while (matcher.find()) {
      String domain = matcher.group(1).toLowerCase(Locale.ROOT);
      if ("example.invalid".equals(domain)) {
        continue;
      }
      findings.add(name + ": forbidden email domain " + domain);
    }
  }

  private static void addEnvironmentLeaks(String name, String text, List<String> findings) {
    String project = System.getenv("TFVC_TEST_PROJECT");
    if (hasSensitiveLength(project) && containsIgnoreCase(text, project)) {
      findings.add(name + ": contains TFVC_TEST_PROJECT value");
    }
    String url = System.getenv("TFVC_TEST_URL");
    if (!hasSensitiveLength(url)) {
      return;
    }
    Matcher matcher = URL_PATTERN.matcher(url);
    if (matcher.find()) {
      String host = matcher.group(1).toLowerCase(Locale.ROOT);
      if (!host.equals("example.invalid") && !host.equals("dev.azure.example.invalid") &&
          containsIgnoreCase(text, host)) {
        findings.add(name + ": contains TFVC_TEST_URL host");
      }
    }
  }

  private static void addIf(List<String> findings, boolean condition, String message) {
    if (condition) {
      findings.add(message);
    }
  }

  private static boolean hasSensitiveLength(String value) {
    return value != null && value.trim().length() >= 4;
  }

  private static boolean containsIgnoreCase(String text, String value) {
    return text.toLowerCase(Locale.ROOT).contains(value.toLowerCase(Locale.ROOT));
  }
}
