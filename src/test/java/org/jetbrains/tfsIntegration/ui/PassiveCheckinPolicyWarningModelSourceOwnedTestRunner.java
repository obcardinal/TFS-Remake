package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.project.Project;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.jdom.Element;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.checkin.PolicyBase;
import org.jetbrains.tfsIntegration.checkin.PolicyContext;
import org.jetbrains.tfsIntegration.checkin.PolicyFailure;
import org.jetbrains.tfsIntegration.checkin.PolicyType;

public final class PassiveCheckinPolicyWarningModelSourceOwnedTestRunner {
  private PassiveCheckinPolicyWarningModelSourceOwnedTestRunner() {
  }

  public static void main(String[] args) {
    assertPolicyWarningRowsAreSourceOwned();
    assertPolicyFailuresAreMappedAtBoundaryOnly();
    assertSelectedPolicyWarningPathAvoidsEvaluationAndMutationMarkers();
    System.out.println("All TFS passive check-in policy warning display model tests passed");
  }

  private static void assertPolicyWarningRowsAreSourceOwned() {
    PolicyWarningTableRow row = new PolicyWarningTableRow(
        3,
        "Policy failed; token=abc123",
        "Authorization: Bearer secret-value",
        true);
    assertEquals(3, row.getPayloadIndex(), "payload index");
    assertEquals("Policy failed; token=<redacted>", row.getMessage(), "redacted message");
    assertEquals("Authorization: Bearer <redacted>", row.getTooltipText(), "redacted tooltip");
    assertEquals(true, row.isNotInstalledPolicy(), "not installed style flag");

    PolicyWarningsTableModel model = new PolicyWarningsTableModel();
    model.setRows(null);
    assertEquals(0, model.getRowCount(), "null rows");
    model.setRows(Collections.singletonList(row));
    assertEquals(1, model.getRowCount(), "row count");
    assertEquals(1, model.getColumnCount(), "column count");
    assertEquals("message", model.getColumnName(0), "message column");
    assertEquals(row, model.getValueAt(0, 0), "table value");
  }

  private static void assertPolicyFailuresAreMappedAtBoundaryOnly() {
    PolicyFailure first = new PolicyFailure(new TestPolicy("policy.one", "Policy One"), "First warning", "First tooltip");
    PolicyFailure second = new PolicyFailure(new TestPolicy("policy.two", "Policy Two"), "Second warning");

    List<PolicyWarningTableRow> rows = PolicyWarningTableRowMapper.fromPolicyFailures(Arrays.asList(first, second));
    assertEquals(2, rows.size(), "mapped row count");
    assertEquals(0, rows.get(0).getPayloadIndex(), "first payload index");
    assertEquals("First warning", rows.get(0).getMessage(), "first message");
    assertEquals("First tooltip", rows.get(0).getTooltipText(), "first tooltip");
    assertEquals(false, rows.get(0).isNotInstalledPolicy(), "first not-installed flag");
    assertEquals(1, rows.get(1).getPayloadIndex(), "second payload index");
    assertEquals("Second warning", rows.get(1).getMessage(), "second message");
    assertEquals("", rows.get(1).getTooltipText(), "empty tooltip");

    assertEquals(0, PolicyWarningTableRowMapper.fromPolicyFailures(null).size(), "null failure list");
  }

  private static void assertSelectedPolicyWarningPathAvoidsEvaluationAndMutationMarkers() {
    String[] rowForbidden = {
        "PolicyFailure",
        "PolicyBase",
        "CheckinParameters",
        "CheckinPoliciesManager",
        "TFSCheckinHandlerFactory",
        "TFSCheckinEnvironment",
        "PolicyContext",
        "evaluatePolicies",
        "activate(",
        "setOverrideReason",
        "getPolicyOverride",
        "checkIn",
        "updateWorkItemsAfterCheckin",
        "VersionControlServer",
        "Workstation",
        "TFSVcs",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "com.microsoft.schemas.teamfoundation",
        "com/microsoft/schemas/teamfoundation",
        "com.microsoft.tfs.core",
        "com/microsoft/tfs/core",
        "downloadItem",
        "getItemContent",
        "tf.exe"};

    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/PolicyWarningTableRow.java", rowForbidden);
    assertClassDoesNotContain(PolicyWarningTableRow.class, rowForbidden);
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/PolicyWarningsTableModel.java", rowForbidden);
    assertClassDoesNotContain(PolicyWarningsTableModel.class, rowForbidden);
    assertClassResourceDoesNotContain("org/jetbrains/tfsIntegration/ui/PolicyWarningsTableModel$1.class", rowForbidden);
    assertClassResourceDoesNotContain("org/jetbrains/tfsIntegration/ui/PolicyWarningsTableModel$2.class", rowForbidden);

    String[] mapperForbidden = {
        "PolicyBase.evaluate",
        "PolicyContext",
        "CheckinParameters",
        "CheckinPoliciesManager.getInstalledPolicies",
        "CheckinPoliciesManager.find",
        "TFSCheckinHandlerFactory",
        "TFSCheckinEnvironment",
        "evaluatePolicies",
        "setOverrideReason",
        "getPolicyOverride",
        "checkIn",
        "updateWorkItemsAfterCheckin",
        "VersionControlServer",
        "Workstation",
        "TFSVcs",
        "TfsRequestManager",
        "TfsBeansHolder",
        "WebServiceHelper",
        "downloadItem",
        "getItemContent",
        "tf.exe"};
    assertSourceDoesNotContain("src/main/java/org/jetbrains/tfsIntegration/ui/PolicyWarningTableRowMapper.java", mapperForbidden);
    assertClassDoesNotContain(PolicyWarningTableRowMapper.class, mapperForbidden);

    String overrideSource = source("src/main/java/org/jetbrains/tfsIntegration/ui/OverridePolicyWarningsForm.java");
    assertContains(overrideSource, "List<PolicyFailure> myWarningPayloads", "override payload list");
    assertContains(overrideSource, "TableView<PolicyWarningTableRow>", "override source-owned table row");
    assertContains(overrideSource, "PolicyWarningTableRowMapper.fromPolicyFailures", "override boundary mapper");
    assertContains(overrideSource, "getSelectedPayload", "override selected payload mapper");
    assertContains(overrideSource, "failure.activate(project)", "override activation preserved outside display row");

    String parametersSource = source("src/main/java/org/jetbrains/tfsIntegration/ui/CheckinParametersForm.java");
    assertContains(parametersSource, "List<PolicyFailure> myWarningPayloads", "parameters payload list");
    assertContains(parametersSource, "TableView<PolicyWarningTableRow>", "parameters source-owned table row");
    assertContains(parametersSource, "PolicyWarningsTableModel", "parameters source-owned table model");
    assertContains(parametersSource, "PolicyWarningTableRowMapper.fromPolicyFailures", "parameters boundary mapper");
    assertContains(parametersSource, "getSelectedWarningPayload", "parameters selected payload mapper");
    assertContains(parametersSource, "failure.activate(CheckinParametersForm.this.myProject)", "parameters activation preserved outside display row");
  }

  private static String source(String path) {
    try {
      return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new AssertionError("failed to read source file " + path, e);
    }
  }

  private static void assertSourceDoesNotContain(String path, String... forbidden) {
    String text = source(path);
    for (String token : forbidden) {
      assertNotContains(text, token, path);
    }
  }

  private static void assertClassDoesNotContain(Class<?> type, String... forbidden) {
    assertClassResourceDoesNotContain(type.getName().replace('.', '/') + ".class", forbidden);
  }

  private static void assertClassResourceDoesNotContain(String resource, String... forbidden) {
    String text = classResource(resource);
    for (String token : forbidden) {
      assertNotContains(text, token, resource);
    }
  }

  private static String classResource(String resource) {
    try (InputStream input = PassiveCheckinPolicyWarningModelSourceOwnedTestRunner.class.getClassLoader().getResourceAsStream(resource);
         ByteArrayOutputStream output = new ByteArrayOutputStream()) {
      if (input == null) {
        throw new AssertionError("class resource missing: " + resource);
      }
      byte[] buffer = new byte[4096];
      int read;
      while ((read = input.read(buffer)) != -1) {
        output.write(buffer, 0, read);
      }
      return new String(output.toByteArray(), StandardCharsets.ISO_8859_1);
    } catch (IOException e) {
      throw new AssertionError("failed to read class resource " + resource, e);
    }
  }

  private static void assertContains(String text, String expected, String label) {
    if (text == null || !text.contains(expected)) {
      throw new AssertionError(label + " missing expected token: " + expected);
    }
  }

  private static void assertNotContains(String text, String forbidden, String label) {
    if (text != null && text.contains(forbidden)) {
      throw new AssertionError(label + " contains forbidden token: " + forbidden);
    }
  }

  private static void assertEquals(Object expected, Object actual, String label) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      throw new AssertionError(label + " expected <" + expected + "> but was <" + actual + ">");
    }
  }

  private static final class TestPolicy extends PolicyBase {
    private final PolicyType type;

    private TestPolicy(String id, String name) {
      type = new PolicyType(id, name, "description", "install");
    }

    @Override
    public @NotNull PolicyType getPolicyType() {
      return type;
    }

    @Override
    public PolicyFailure[] evaluate(@NotNull PolicyContext context, @NotNull ProgressIndicator progressIndicator) {
      throw new AssertionError("policy evaluation must not run in passive display-row tests");
    }

    @Override
    public boolean canEdit() {
      return false;
    }

    @Override
    public boolean edit(Project project) {
      throw new AssertionError("policy editing must not run in passive display-row tests");
    }

    @Override
    public void loadState(@NotNull Element element) {
      throw new AssertionError("policy state loading must not run in passive display-row tests");
    }

    @Override
    public void saveState(@NotNull Element element) {
      throw new AssertionError("policy state saving must not run in passive display-row tests");
    }
  }
}
