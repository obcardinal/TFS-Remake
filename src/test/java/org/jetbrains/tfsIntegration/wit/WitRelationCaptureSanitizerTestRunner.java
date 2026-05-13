package org.jetbrains.tfsIntegration.wit;

import java.net.URI;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jetbrains.tfsIntegration.tfvc.Json;
import org.jetbrains.tfsIntegration.tfvc.TfvcAuthProvider;
import org.jetbrains.tfsIntegration.tfvc.TfvcClientConfig;

public final class WitRelationCaptureSanitizerTestRunner {
  private final List<String> failures = new ArrayList<String>();

  public static void main(String[] args) throws Exception {
    WitRelationCaptureSanitizerTestRunner runner = new WitRelationCaptureSanitizerTestRunner();
    runner.run();
  }

  private void run() throws Exception {
    testSanitizerRemapsIdsAndPreservesRelationShape();
    testSanitizerRejectsCredentialLikePayloads();
    testSecretScannerAllowsPlaceholders();
    testSecretScannerRejectsPrivateValues();
    testExistingFixtureTreeHasNoSecrets();
    testLiveCaptureRejectsCommittableRawOutputDirectory();

    if (!failures.isEmpty()) {
      for (String failure : failures) {
        System.err.println(failure);
      }
      throw new AssertionError(failures.size() + " WIT relation sanitizer tests failed");
    }
    System.out.println("All WIT relation sanitizer tests passed");
  }

  private void testSanitizerRemapsIdsAndPreservesRelationShape() throws Exception {
    WitRelationCaptureSanitizer sanitizer = new WitRelationCaptureSanitizer();
    WitRelationCaptureSanitizer.SanitizedCapture capture = sanitizer.sanitizeBundle(rawRelationJson(), rawBatchJson());

    String relationText = capture.getRelationJson();
    String batchText = capture.getWorkItemsBatchJson();
    WitRelationFixtureSecretScanner.assertClean("sanitized relation", relationText);
    WitRelationFixtureSecretScanner.assertClean("sanitized batch", batchText);

    assertTrue(!relationText.contains("private-org"), "sanitized relation org removed");
    assertTrue(!relationText.contains("Real Project"), "sanitized relation project removed");
    assertTrue(!relationText.contains("98765"), "sanitized relation original source id removed");
    assertTrue(!batchText.contains("jane.private"), "sanitized batch email local-part removed");
    assertTrue(!batchText.contains("corp.example.com"), "sanitized batch private email domain removed");
    assertTrue(!batchText.contains("Private title Приват"), "sanitized batch private non-ASCII title removed");
    assertTrue(!batchText.contains("Secret Feature"), "sanitized batch private work item type removed");

    WitQueryResult result = WitQueryResult.fromJson(Json.parse(relationText));
    assertEquals("tree", result.getQueryType(), "sanitized query type");
    assertEquals("workItemLink", result.getQueryResultType(), "sanitized query result type");
    assertEquals(3, result.getWorkItemRelations().size(), "sanitized duplicate relation rows preserved");
    assertTrue(result.getWorkItemRelations().get(0).isRoot(), "sanitized root row preserved");
    assertEquals(Integer.valueOf(101), result.getWorkItemRelations().get(0).getTargetId(),
        "sanitized root target remapped");
    assertEquals(Integer.valueOf(101), result.getWorkItemRelations().get(1).getSourceId(),
        "sanitized edge source remapped consistently");
    assertEquals(Integer.valueOf(102), result.getWorkItemRelations().get(1).getTargetId(),
        "sanitized edge target remapped consistently");
    assertEquals(Integer.valueOf(102), result.getWorkItemRelations().get(2).getTargetId(),
        "sanitized duplicate edge target preserved");
    assertEquals("Custom.LinkTypes.Blocked-Forward", result.getWorkItemRelations().get(1).getRel(),
        "sanitized custom rel preserved");
    assertEquals("https://dev.azure.example.invalid/_apis/wit/workItems/101",
        result.getWorkItemRelations().get(0).getTarget().getUrl(), "sanitized target URL placeholder");

    Map<String, Object> batch = Json.asObject(Json.parse(batchText));
    List<Object> values = Json.asList(batch.get("value"));
    assertEquals(2, values.size(), "sanitized batch item count");
    Map<String, Object> firstItem = Json.asObject(values.get(0));
    assertEquals(Integer.valueOf(101), Json.asIntegerOrNull(firstItem.get("id")), "sanitized batch first id");
    Map<String, Object> firstFields = Json.asObject(firstItem.get("fields"));
    assertEquals("Work item 101", Json.asString(firstFields.get("System.Title")), "sanitized title");
    assertEquals("Active", Json.asString(firstFields.get("System.State")), "sanitized state");
    assertEquals("Task", Json.asString(firstFields.get("System.WorkItemType")), "sanitized type");
    assertEquals("New", Json.asString(firstFields.get("System.Reason")), "sanitized reason");
    Map<String, Object> assignedTo = Json.asObject(firstFields.get("System.AssignedTo"));
    assertEquals("Sample User", Json.asString(assignedTo.get("displayName")), "sanitized assigned display name");
    assertEquals("user@example.invalid", Json.asString(assignedTo.get("uniqueName")), "sanitized assigned email");
    assertTrue(!firstFields.containsKey("Custom.PrivateField"), "sanitized custom/private fields dropped");
  }

  private void testSanitizerRejectsCredentialLikePayloads() throws Exception {
    WitRelationCaptureSanitizer sanitizer = new WitRelationCaptureSanitizer();
    String withAuthHeader = rawRelationJson().replace("\"queryType\"", "\"Authorization\":\"Bearer abcdefghijk\", \"queryType\"");
    try {
      sanitizer.sanitizeBundle(withAuthHeader, rawBatchJson());
      fail("sanitizer should reject authorization-like captured payloads");
    } catch (IllegalArgumentException expected) {
      assertTrue(expected.getMessage().contains("credential-like"), "authorization rejection message");
    }

    String withBasicUrl = rawRelationJson().replace("https://dev.azure.com/private-org",
        "https://user:password@dev.azure.com/private-org");
    try {
      sanitizer.sanitizeBundle(withBasicUrl, rawBatchJson());
      fail("sanitizer should reject basic-auth URLs");
    } catch (IllegalArgumentException expected) {
      assertTrue(expected.getMessage().contains("credential-like"), "basic URL rejection message");
    }
  }

  private void testSecretScannerAllowsPlaceholders() {
    WitRelationFixtureSecretScanner.assertClean("placeholders",
        "{\"url\":\"https://dev.azure.example.invalid/_apis/wit/workItems/101\"," +
            "\"mail\":\"user@example.invalid\"}");
  }

  private void testSecretScannerRejectsPrivateValues() {
    assertFinding("real email", "{\"mail\":\"person@corp.example.com\"}", "email");
    assertFinding("real Azure URL", "{\"url\":\"https://dev.azure.com/private-org/_apis/wit\"}", "URL");
    assertFinding("auth scheme", "{\"header\":\"Bearer abcdefghijklmnop\"}", "auth scheme");
    assertFinding("token key", "{\"access_token\":\"abcdef123456\"}", "token-like");
  }

  private void testExistingFixtureTreeHasNoSecrets() throws Exception {
    Path root = Paths.get(System.getProperty("user.dir"), "src", "test", "fixtures", "wit", "relations");
    List<String> findings = WitRelationFixtureSecretScanner.scanFixtureTree(root);
    assertTrue(findings.isEmpty(), "fixture secret scan findings: " + findings);
  }

  private void testLiveCaptureRejectsCommittableRawOutputDirectory() throws Exception {
    TfvcClientConfig config = TfvcClientConfig.builder(URI.create("https://dev.azure.example.invalid/org"))
        .project("Sample")
        .apiVersion("7.1")
        .authProvider(TfvcAuthProvider.none())
        .requestTimeout(Duration.ofSeconds(1))
        .userAgent("wit-relation-sanitizer-test")
        .build();
    WitRelationLiveCapture capture = new WitRelationLiveCapture(config);
    try {
      capture.capture("unsafe", "tree", "SELECT [System.Id] FROM WorkItemLinks",
          Paths.get(System.getProperty("user.dir"), "src", "test", "fixtures", "wit", "relations"),
          false);
      fail("live capture should reject raw output under fixture directories");
    } catch (IllegalArgumentException expected) {
      assertTrue(expected.getMessage().contains("under build"), "unsafe output directory rejection message");
    }
  }

  private static String rawRelationJson() {
    return "{" +
        "\"queryType\":\"tree\"," +
        "\"queryResultType\":\"workItemLink\"," +
        "\"asOf\":\"2026-04-20T10:15:30Z\"," +
        "\"workItemRelations\":[" +
        "{\"target\":{\"id\":98765,\"url\":\"https://dev.azure.com/private-org/Real%20Project/_apis/wit/workItems/98765\"}}," +
        "{\"rel\":\"Custom.LinkTypes.Blocked-Forward\"," +
        "\"source\":{\"id\":98765,\"url\":\"https://dev.azure.com/private-org/Real%20Project/_apis/wit/workItems/98765\"}," +
        "\"target\":{\"id\":98766,\"url\":\"https://dev.azure.com/private-org/Real%20Project/_apis/wit/workItems/98766\"}," +
        "\"url\":\"https://dev.azure.com/private-org/Real%20Project/_apis/wit/workItems/98765/relations/98766\"," +
        "\"attributes\":{\"comment\":\"Private текст\",\"isLocked\":false}}," +
        "{\"rel\":\"Custom.LinkTypes.Blocked-Forward\"," +
        "\"source\":{\"id\":98765,\"url\":\"https://dev.azure.com/private-org/Real%20Project/_apis/wit/workItems/98765\"}," +
        "\"target\":{\"id\":98766,\"url\":\"https://dev.azure.com/private-org/Real%20Project/_apis/wit/workItems/98766\"}}" +
        "]}";
  }

  private static String rawBatchJson() {
    return "{" +
        "\"count\":2," +
        "\"value\":[" +
        "{\"id\":98765,\"rev\":8,\"url\":\"https://dev.azure.com/private-org/Real%20Project/_apis/wit/workItems/98765\"," +
        "\"fields\":{\"System.Id\":98765,\"System.Title\":\"Private title Приват\",\"System.State\":\"Live Private State\"," +
        "\"System.WorkItemType\":\"Secret Feature\",\"System.Reason\":\"Private reason\",\"System.Rev\":8," +
        "\"System.AssignedTo\":{\"displayName\":\"Jane Private\",\"uniqueName\":\"jane.private@corp.example.com\",\"descriptor\":\"aad.private\"}," +
        "\"Custom.PrivateField\":\"Do not keep\"}}," +
        "{\"id\":98766,\"rev\":3,\"url\":\"https://dev.azure.com/private-org/Real%20Project/_apis/wit/workItems/98766\"," +
        "\"fields\":{\"System.Id\":98766,\"System.Title\":\"Second private title\",\"System.State\":\"Closed\"," +
        "\"System.WorkItemType\":\"Secret Bug\",\"System.Reason\":\"Done\",\"System.Rev\":3}}" +
        "]}";
  }

  private void assertFinding(String name, String text, String expected) {
    List<String> findings = WitRelationFixtureSecretScanner.scanText(name, text);
    boolean found = false;
    for (String finding : findings) {
      if (finding.contains(expected)) {
        found = true;
      }
    }
    assertTrue(found, name + " should produce finding containing " + expected + ": " + findings);
  }

  private void assertEquals(Object expected, Object actual, String message) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      failures.add(message + ": expected <" + expected + "> but got <" + actual + ">");
    }
  }

  private void assertTrue(boolean condition, String message) {
    if (!condition) {
      failures.add(message);
    }
  }

  private void fail(String message) {
    failures.add(message);
  }
}
