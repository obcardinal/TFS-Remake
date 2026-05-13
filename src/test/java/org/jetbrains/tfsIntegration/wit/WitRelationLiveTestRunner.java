package org.jetbrains.tfsIntegration.wit;

import java.net.URI;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import javax.swing.tree.DefaultMutableTreeNode;
import org.jetbrains.tfsIntegration.core.tfs.WorkItemsCheckinParameters;
import org.jetbrains.tfsIntegration.core.tfs.modern.WitRelationQueryHydrator;
import org.jetbrains.tfsIntegration.core.tfs.modern.WitRelationUiMapper;
import org.jetbrains.tfsIntegration.tfvc.TfvcAuthProvider;
import org.jetbrains.tfsIntegration.tfvc.TfvcClientConfig;
import org.jetbrains.tfsIntegration.ui.WorkItemRelationRow;
import org.jetbrains.tfsIntegration.ui.WorkItemsQueryResult;

public final class WitRelationLiveTestRunner {
  private static final String ENABLED = "TFVC_TEST_WIT_RELATION_LIVE";
  private static final String URL = "TFVC_TEST_URL";
  private static final String PROJECT = "TFVC_TEST_PROJECT";
  private static final String PAT = "TFVC_TEST_PAT";
  private static final String WIQL = "TFVC_TEST_WIQL";
  private static final String WIQL_ONEHOP = "TFVC_TEST_WIQL_ONEHOP";
  private static final String WIQL_TREE = "TFVC_TEST_WIQL_TREE";
  private static final String EXPECT = "TFVC_TEST_EXPECT";
  private static final String CAPTURE = "TFVC_TEST_WIT_RELATION_CAPTURE";
  private static final String CAPTURE_NAME = "TFVC_TEST_CAPTURE_NAME";
  private static final String CAPTURE_OUTPUT_DIR = "TFVC_TEST_CAPTURE_OUTPUT_DIR";
  private static final String COMMIT_SANITIZED_FIXTURE = "TFVC_TEST_COMMIT_SANITIZED_FIXTURE";

  public static void main(String[] args) throws Exception {
    if (!enabled()) {
      System.out.println("WIT relation live test skipped; set " + ENABLED + "=1 to enable.");
      return;
    }
    List<String> missing = missingRequired();
    if (!missing.isEmpty()) {
      throw new IllegalArgumentException("WIT relation live test enabled but missing required variables: " + missing);
    }
    List<LiveQuery> queries = configuredQueries();
    if (queries.isEmpty()) {
      System.out.println("WIT relation live test skipped; provide " + WIQL_ONEHOP + ", " + WIQL_TREE +
          ", or legacy " + WIQL + ".");
      return;
    }

    TfvcClientConfig config = TfvcClientConfig.builder(URI.create(env(URL)))
        .project(env(PROJECT))
        .apiVersion("7.1")
        .authProvider(TfvcAuthProvider.pat(env(PAT)))
        .requestTimeout(Duration.ofSeconds(30))
        .userAgent("wit-relation-live-test")
        .build();
    try (RestWitClient client = new RestWitClient(config)) {
      for (LiveQuery query : queries) {
        validateQuery(client, query);
      }
    }
    if (captureEnabled()) {
      WitRelationLiveCapture capture = new WitRelationLiveCapture(config);
      Path outputDir = captureOutputDir();
      boolean commitSanitized = commitSanitizedFixture();
      for (LiveQuery query : queries) {
        WitRelationLiveCapture.CaptureResult result = capture.capture(captureName(), query.getLabel(), query.getWiql(),
            outputDir, commitSanitized);
        System.out.println("WIT relation live capture " + query.getLabel() +
            ": rawDir=" + result.getRawDir() +
            " sanitizedRelation=" + result.getSanitizedRelation() +
            " sanitizedBatch=" + result.getSanitizedBatch() +
            " committed=" + (result.getCommittedRelation() != null));
      }
    }
  }

  private static void validateQuery(RestWitClient client, LiveQuery query) throws Exception {
    WitQueryResult result = client.queryRelationsByWiql(query.getWiql(), 0);
    if (hasText(query.getExpectedType()) && !query.getExpectedType().equalsIgnoreCase(result.getQueryType())) {
      throw new AssertionError("Expected relation queryType " + query.getExpectedType() + " but got " +
          result.getQueryType() + " for " + query.getLabel());
    }
    if (!result.isRelationQuery()) {
      throw new AssertionError("Live WIQL did not return a relation query for " + query.getLabel());
    }
    if (result.getWorkItemRelations().isEmpty()) {
      throw new AssertionError("Live relation WIQL returned no relation rows for " + query.getLabel());
    }
    WitRelationQueryHydrator.HydratedResult hydrated = WitRelationQueryHydrator.hydrate(client, result);
    List<WorkItemRelationRow> rows = WitRelationUiMapper.toUiRows(result);
    if (rows.isEmpty()) {
      throw new AssertionError("Live relation WIQL produced no UI relation rows for " + query.getLabel());
    }
    if (!result.getWorkItemIds().isEmpty()) {
      throw new AssertionError("Live relation WIQL was flattened into work item ids for " + query.getLabel());
    }
    if (!hydrated.getMissingIds().isEmpty()) {
      throw new AssertionError("Live relation WIQL hydration missed endpoint ids for " + query.getLabel() + ": " +
          hydrated.getMissingIds());
    }
    int renderedRoots = renderTableRootCount(hydrated, rows);
    int uniqueIds = hydrated.getRequestedIds().size();
    int batchCalls = uniqueIds == 0 ? 0 : ((uniqueIds + 199) / 200);
    System.out.println("WIT relation live test passed: label=" + query.getLabel()
        + " queryType=" + result.getQueryType()
        + " relationRows=" + result.getWorkItemRelations().size()
        + " uniqueEndpointIds=" + uniqueIds
        + " batchCalls=" + batchCalls
        + " uiRows=" + rows.size()
        + " renderedRoots=" + renderedRoots);
  }

  private static int renderTableRootCount(WitRelationQueryHydrator.HydratedResult hydrated,
                                          List<WorkItemRelationRow> rows) throws Exception {
    WorkItemsCheckinParameters parameters = new WorkItemsCheckinParameters();
    parameters.update(WorkItemsQueryResult.withRelationRows(hydrated.getWorkItems(), rows));
    Class<?> modelClass = Class.forName("org.jetbrains.tfsIntegration.ui.WorkItemsTableModel");
    java.lang.reflect.Constructor<?> constructor = modelClass.getDeclaredConstructor(WorkItemsCheckinParameters.class);
    constructor.setAccessible(true);
    Object model = constructor.newInstance(parameters);
    java.lang.reflect.Method setContent = modelClass.getDeclaredMethod("setContent", WorkItemsCheckinParameters.class);
    setContent.setAccessible(true);
    setContent.invoke(model, parameters);
    java.lang.reflect.Method getRoot = modelClass.getMethod("getRoot");
    DefaultMutableTreeNode root = (DefaultMutableTreeNode) getRoot.invoke(model);
    return root.getChildCount();
  }

  private static boolean enabled() {
    String value = env(ENABLED);
    return "1".equals(value) || "true".equalsIgnoreCase(value);
  }

  private static List<String> missingRequired() {
    List<String> missing = new ArrayList<String>();
    require(missing, URL);
    require(missing, PROJECT);
    require(missing, PAT);
    return missing;
  }

  private static List<LiveQuery> configuredQueries() {
    List<LiveQuery> result = new ArrayList<LiveQuery>();
    if (hasText(env(WIQL_ONEHOP))) {
      result.add(new LiveQuery("one-hop", env(WIQL_ONEHOP), "oneHop"));
    }
    if (hasText(env(WIQL_TREE))) {
      result.add(new LiveQuery("tree", env(WIQL_TREE), "tree"));
    }
    if (hasText(env(WIQL))) {
      result.add(new LiveQuery("compat", env(WIQL), env(EXPECT)));
    }
    return result;
  }

  private static boolean captureEnabled() {
    String value = env(CAPTURE);
    return "1".equals(value) || "true".equalsIgnoreCase(value);
  }

  private static boolean commitSanitizedFixture() {
    String value = env(COMMIT_SANITIZED_FIXTURE);
    return "1".equals(value) || "true".equalsIgnoreCase(value);
  }

  private static String captureName() {
    String value = env(CAPTURE_NAME);
    return hasText(value) ? value : "live-wit-relations";
  }

  private static Path captureOutputDir() {
    String value = env(CAPTURE_OUTPUT_DIR);
    if (hasText(value)) {
      return Paths.get(value);
    }
    return Paths.get(System.getProperty("user.dir"), "build", "live-wit-relation-captures");
  }

  private static void require(List<String> missing, String name) {
    if (!hasText(env(name))) {
      missing.add(name);
    }
  }

  private static String env(String name) {
    return System.getenv(name);
  }

  private static boolean hasText(String value) {
    return value != null && !value.trim().isEmpty();
  }

  private static final class LiveQuery {
    private final String label;
    private final String wiql;
    private final String expectedType;

    private LiveQuery(String label, String wiql, String expectedType) {
      this.label = label;
      this.wiql = wiql;
      this.expectedType = expectedType;
    }

    private String getLabel() {
      return label;
    }

    private String getWiql() {
      return wiql;
    }

    private String getExpectedType() {
      return expectedType;
    }
  }
}
